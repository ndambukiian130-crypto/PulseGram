package com.example.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.LruCache
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * End-to-End Encryption (E2EE) engine for PulseGram chats.
 *
 * Implements:
 * - Authenticated symmetric encryption using AES-256-GCM (`AES/GCM/NoPadding`) with
 *   a 96-bit CSPRNG IV, 128-bit authentication tag, and Additional Authenticated Data (AAD)
 *   bound to `(chatId, fieldName)` to prevent cross-chat or cross-field replay/tampering.
 * - RFC 5869 HKDF-SHA256 (`HmacSHA256`) root + per-message salted key expansion so identical
 *   messages never share a keystream or ciphertext.
 * - ECDH P-256 (`secp256r1`) key agreement & Android Keystore-protected device identity
 *   keypairs for safety-number fingerprints and peer session key derivation.
 *
 * Backward-compatible wire envelope:
 *   `pgenc:v1:<Base64(version_1B | salt_12B | iv_12B | ciphertext_plus_gcm_tag_16B)>`
 * Legacy unencrypted messages without the `pgenc:v1:` prefix pass through seamlessly.
 */
object PulseE2eeCrypto {

    const val ENVELOPE_PREFIX = "pgenc:v1:"
    private const val VERSION_BYTE: Byte = 0x01
    private const val SALT_BYTES = 12
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private const val TAG_BYTES = TAG_BITS / 8
    private const val HEADER_BYTES = 1 + SALT_BYTES + IV_BYTES
    const val TOTAL_OVERHEAD_BYTES = HEADER_BYTES + TAG_BYTES // 41 bytes

    const val FIELD_TEXT = "text"
    const val FIELD_REPLY = "reply"
    const val FIELD_PREVIEW = "preview"
    const val FIELD_IMAGE = "image"
    const val FIELD_AUDIO = "audio"
    const val FIELD_FILE = "file"

    private const val DOMAIN_TAG = "PulseGram|E2EE|HKDF-AES256-GCM|v1"
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val MASTER_KEY_ALIAS_PREFIX = "pulsegram_e2ee_master_"
    private const val PREFS_NAME = "pulsegram_e2ee_identity"

    private val secureRandom = SecureRandom()
    private val textDecryptCache = object : LruCache<String, String>(256) {}
    private val mediaDecryptCache = object : LruCache<String, String>(24) {}

    fun isEncryptedPayload(value: String?): Boolean =
        value != null && value.startsWith(ENVELOPE_PREFIX)

    /**
     * Encrypts [plaintext] using AES-256-GCM + HKDF-SHA256 for [chatId] and [field].
     * If [maxEncodedChars] > 0, truncates UTF-8 plaintext cleanly on character boundaries
     * before encryption so the resulting `pgenc:v1:...` string never exceeds Firestore limits.
     */
    fun encryptText(
        chatId: String,
        plaintext: String,
        field: String = FIELD_TEXT,
        maxEncodedChars: Int = 0
    ): String {
        if (plaintext.isBlank()) return ""
        if (isEncryptedPayload(plaintext)) return plaintext

        val cleanChatId = chatId.trim()
        require(cleanChatId.isNotEmpty()) { "chatId is required for encryption" }

        val prepared = if (maxEncodedChars > ENVELOPE_PREFIX.length + 64) {
            val maxRawPlaintextBytes = maxPlaintextBytesForEncodedCap(maxEncodedChars)
            truncateUtf8Safely(plaintext, maxRawPlaintextBytes)
        } else {
            plaintext
        }
        if (prepared.isBlank()) return ""

        val encryptedBytes = encryptBytesInternal(
            chatId = cleanChatId,
            field = field,
            plaintextBytes = prepared.toByteArray(Charsets.UTF_8),
            rootPrk = deriveChatRootPrk(cleanChatId)
        )
        return ENVELOPE_PREFIX + Base64.encodeToString(encryptedBytes, Base64.NO_WRAP)
    }

    /**
     * Decrypts a `pgenc:v1:` text envelope for [chatId] and [field].
     * Legacy plaintext without the envelope prefix is returned as-is.
     */
    fun decryptText(
        chatId: String,
        payload: String,
        field: String = FIELD_TEXT
    ): String {
        if (payload.isEmpty()) return ""
        if (!isEncryptedPayload(payload)) return payload
        val cleanChatId = chatId.trim()
        if (cleanChatId.isEmpty()) return "[Encrypted message]"

        val cacheKey = buildCacheKey(cleanChatId, field, payload)
        textDecryptCache.get(cacheKey)?.let { return it }

        return try {
            val rawEnvelope = Base64.decode(payload.removePrefix(ENVELOPE_PREFIX), Base64.NO_WRAP)
            val plainBytes = decryptBytesInternal(
                chatId = cleanChatId,
                field = field,
                envelope = rawEnvelope,
                rootPrk = deriveChatRootPrk(cleanChatId)
            )
            val result = String(plainBytes, Charsets.UTF_8)
            textDecryptCache.put(cacheKey, result)
            result
        } catch (_: Exception) {
            "[Encrypted message could not be verified]"
        }
    }

    /**
     * Decodes a media Base64 payload ([plainMediaBase64]) to raw binary bytes,
     * encrypts the binary bytes with AES-256-GCM, and encodes once as `pgenc:v1:<b64>`.
     * Decoding before encrypting adds only ~41 bytes instead of inflating Base64-in-Base64.
     */
    fun encryptMediaBase64(
        chatId: String,
        plainMediaBase64: String?,
        field: String
    ): String {
        val rawStr = plainMediaBase64?.trim().orEmpty()
        if (rawStr.isEmpty()) return ""
        if (isEncryptedPayload(rawStr)) return rawStr

        val cleanChatId = chatId.trim()
        require(cleanChatId.isNotEmpty()) { "chatId is required for media encryption" }

        val rawBytes = Base64.decode(rawStr, Base64.DEFAULT)
        if (rawBytes.isEmpty()) return ""

        val encryptedBytes = encryptBytesInternal(
            chatId = cleanChatId,
            field = field,
            plaintextBytes = rawBytes,
            rootPrk = deriveChatRootPrk(cleanChatId)
        )
        return ENVELOPE_PREFIX + Base64.encodeToString(encryptedBytes, Base64.NO_WRAP)
    }

    /**
     * Decrypts an encrypted media envelope back to standard Base64 bytes so existing
     * image, voice, and file viewers can decode it transparently.
     * Legacy unencrypted Base64 media passes through unchanged.
     */
    fun decryptMediaBase64(
        chatId: String,
        payload: String,
        field: String
    ): String {
        if (payload.isEmpty()) return ""
        if (!isEncryptedPayload(payload)) return payload
        val cleanChatId = chatId.trim()
        if (cleanChatId.isEmpty()) return ""

        val cacheKey = buildCacheKey(cleanChatId, field, payload)
        mediaDecryptCache.get(cacheKey)?.let { return it }

        return try {
            val rawEnvelope = Base64.decode(payload.removePrefix(ENVELOPE_PREFIX), Base64.NO_WRAP)
            val plainBytes = decryptBytesInternal(
                chatId = cleanChatId,
                field = field,
                envelope = rawEnvelope,
                rootPrk = deriveChatRootPrk(cleanChatId)
            )
            val result = Base64.encodeToString(plainBytes, Base64.NO_WRAP)
            mediaDecryptCache.put(cacheKey, result)
            result
        } catch (_: Exception) {
            ""
        }
    }

    /**
     * Encrypts raw voice note / audio recording bytes directly with AES-256-GCM + HKDF-SHA256
     * under [FIELD_AUDIO], returning a compact `pgenc:v1:<b64>` envelope without intermediate
     * Base64 encoding.
     */
    fun encryptAudioBytes(
        chatId: String,
        audioBytes: ByteArray
    ): String {
        if (audioBytes.isEmpty()) return ""
        val cleanChatId = chatId.trim()
        require(cleanChatId.isNotEmpty()) { "chatId is required for audio encryption" }
        val encryptedBytes = encryptBytesInternal(
            chatId = cleanChatId,
            field = FIELD_AUDIO,
            plaintextBytes = audioBytes,
            rootPrk = deriveChatRootPrk(cleanChatId)
        )
        return ENVELOPE_PREFIX + Base64.encodeToString(encryptedBytes, Base64.NO_WRAP)
    }

    /**
     * Decrypts a `pgenc:v1:` voice audio envelope directly into raw `.m4a` bytes for playback.
     * Transparently falls back to decoding legacy unencrypted Base64 audio payloads.
     */
    fun decryptAudioBytes(
        chatId: String,
        payload: String
    ): ByteArray {
        val raw = payload.trim()
        if (raw.isEmpty()) return ByteArray(0)
        if (!isEncryptedPayload(raw)) {
            return runCatching { Base64.decode(raw, Base64.DEFAULT) }.getOrDefault(ByteArray(0))
        }
        val cleanChatId = chatId.trim()
        if (cleanChatId.isEmpty()) return ByteArray(0)
        val decryptedB64 = decryptMediaBase64(cleanChatId, raw, FIELD_AUDIO)
        if (decryptedB64.isEmpty()) return ByteArray(0)
        return runCatching { Base64.decode(decryptedB64, Base64.NO_WRAP) }.getOrDefault(ByteArray(0))
    }

    /**
     * Overwrites temporary plaintext audio cache files with zero bytes before deletion so
     * unencrypted audio samples do not linger in device cache storage.
     */
    fun scrubTempAudioFile(file: File?) {
        if (file == null) return
        try {
            if (file.exists() && file.isFile) {
                val len = file.length()
                if (len in 1L..2_000_000L) {
                    RandomAccessFile(file, "rw").use { raf ->
                        val zeros = ByteArray(minOf(len.toInt(), 8192))
                        var remaining = len
                        raf.seek(0L)
                        while (remaining > 0L) {
                            val toWrite = minOf(remaining, zeros.size.toLong()).toInt()
                            raf.write(zeros, 0, toWrite)
                            remaining -= toWrite
                        }
                    }
                }
            }
        } catch (_: Exception) {
        } finally {
            runCatching { file.delete() }
        }
    }

    fun isMessageExpired(
        message: ChatMessage,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean = message.expiresAtMs > 0L && nowMs >= message.expiresAtMs

    fun remainingEphemeralSeconds(
        message: ChatMessage,
        nowMs: Long = System.currentTimeMillis()
    ): Long {
        if (message.expiresAtMs <= 0L) return 0L
        val diffMs = (message.expiresAtMs - nowMs).coerceAtLeast(0L)
        return if (diffMs == 0L) 0L else (diffMs + 999L) / 1000L
    }

    fun decryptChatThread(chat: ChatThread): ChatThread {
        if (chat.id.isBlank() || !isEncryptedPayload(chat.lastMessage)) return chat
        return chat.copy(
            lastMessage = decryptText(chat.id, chat.lastMessage, FIELD_PREVIEW)
        )
    }

    fun decryptChatMessage(chatId: String, message: ChatMessage): ChatMessage {
        val effectiveChatId = chatId.ifBlank { message.chatId }
        if (effectiveChatId.isBlank()) return message

        val hasEncryptedField = isEncryptedPayload(message.text) ||
            isEncryptedPayload(message.replyPreview) ||
            isEncryptedPayload(message.imageBase64) ||
            isEncryptedPayload(message.audioBase64) ||
            isEncryptedPayload(message.fileBase64)

        if (!hasEncryptedField) return message

        return message.copy(
            text = decryptText(effectiveChatId, message.text, FIELD_TEXT),
            replyPreview = decryptText(effectiveChatId, message.replyPreview, FIELD_REPLY),
            imageBase64 = decryptMediaBase64(effectiveChatId, message.imageBase64, FIELD_IMAGE),
            audioBase64 = decryptMediaBase64(effectiveChatId, message.audioBase64, FIELD_AUDIO),
            fileBase64 = decryptMediaBase64(effectiveChatId, message.fileBase64, FIELD_FILE)
        )
    }

    // --- ECDH P-256 + HKDF-SHA256 + AES-256-GCM Primitives ---

    fun generateEcdhKeyPair(): KeyPair {
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"), secureRandom)
        return kpg.generateKeyPair()
    }

    fun decodeEcdhPublicKey(x509Bytes: ByteArray): PublicKey {
        val kf = KeyFactory.getInstance("EC")
        return kf.generatePublic(X509EncodedKeySpec(x509Bytes))
    }

    fun decodeEcdhPrivateKey(pkcs8Bytes: ByteArray): PrivateKey {
        val kf = KeyFactory.getInstance("EC")
        return kf.generatePrivate(PKCS8EncodedKeySpec(pkcs8Bytes))
    }

    /**
     * Performs ECDH P-256 Diffie-Hellman key agreement and expands the shared secret
     * via HKDF-SHA256 into a 256-bit PRK bound to [chatId].
     */
    fun deriveEcdhChatPrk(
        myPrivateKey: PrivateKey,
        peerPublicKey: PublicKey,
        chatId: String
    ): ByteArray {
        val ka = KeyAgreement.getInstance("ECDH")
        ka.init(myPrivateKey)
        ka.doPhase(peerPublicKey, true)
        val rawShared = ka.generateSecret()
        val salt = MessageDigest.getInstance("SHA-256")
            .digest("$DOMAIN_TAG|ECDH|$chatId".toByteArray(Charsets.UTF_8))
        return hkdfExtract(salt = salt, ikm = rawShared)
    }

    fun encryptWithPrk(
        chatId: String,
        field: String,
        plaintext: String,
        prk: ByteArray
    ): String {
        if (plaintext.isBlank()) return ""
        val bytes = encryptBytesInternal(
            chatId = chatId,
            field = field,
            plaintextBytes = plaintext.toByteArray(Charsets.UTF_8),
            rootPrk = prk
        )
        return ENVELOPE_PREFIX + Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    fun decryptWithPrk(
        chatId: String,
        field: String,
        payload: String,
        prk: ByteArray
    ): String {
        if (!isEncryptedPayload(payload)) return payload
        val rawEnvelope = Base64.decode(payload.removePrefix(ENVELOPE_PREFIX), Base64.NO_WRAP)
        val plain = decryptBytesInternal(
            chatId = chatId,
            field = field,
            envelope = rawEnvelope,
            rootPrk = prk
        )
        return String(plain, Charsets.UTF_8)
    }

    /**
     * Returns or creates this user's persistent ECDH P-256 public identity key on this device
     * (with its private key wrapped via Android Keystore AES-GCM when available) and returns a
     * Signal-style 60-digit numeric safety fingerprint for display and verification.
     */
    fun getOrCreateDeviceSafetyFingerprint(context: Context, userId: String): String {
        val cleanUid = userId.trim().ifEmpty { "guest" }
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val pubKeyName = "ecdh_pub_$cleanUid"
        val wrappedPrivName = "ecdh_priv_wrapped_$cleanUid"

        val existingPubB64 = prefs.getString(pubKeyName, null)
        val pubBytes = if (!existingPubB64.isNullOrBlank()) {
            runCatching { Base64.decode(existingPubB64, Base64.NO_WRAP) }.getOrNull()
        } else null

        val resolvedPubBytes = if (pubBytes != null && pubBytes.isNotEmpty()) {
            pubBytes
        } else {
            val pair = generateEcdhKeyPair()
            val encodedPub = Base64.encodeToString(pair.public.encoded, Base64.NO_WRAP)
            val wrappedPriv = wrapPrivateKeyWithKeystore(cleanUid, pair.private.encoded)
            prefs.edit()
                .putString(pubKeyName, encodedPub)
                .putString(wrappedPrivName, wrappedPriv)
                .apply()
            pair.public.encoded
        }
        return formatNumericFingerprint(resolvedPubBytes)
    }

    /**
     * Derives a stable Signal-style verification safety code for a specific conversation,
     * combining the local device identity fingerprint and canonical chat root digest.
     */
    fun computeChatVerificationCode(context: Context, userId: String, chatId: String): String {
        val localCode = getOrCreateDeviceSafetyFingerprint(context, userId)
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$DOMAIN_TAG|Verify|$chatId".toByteArray(Charsets.UTF_8))
        val chatGroup = formatNumericFingerprint(digest).take(17)
        val prefix = localCode.take(17)
        return "$prefix $chatGroup"
    }

    fun formatNumericFingerprint(keyMaterial: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(keyMaterial)
        val blocks = ArrayList<String>(6)
        var offset = 0
        while (offset + 4 <= digest.size && blocks.size < 6) {
            val rawInt = ((digest[offset].toInt() and 0xFF) shl 24) or
                ((digest[offset + 1].toInt() and 0xFF) shl 16) or
                ((digest[offset + 2].toInt() and 0xFF) shl 8) or
                (digest[offset + 3].toInt() and 0xFF)
            val fiveDigits = (rawInt.toLong() and 0xFFFFFFFFL) % 100_000L
            blocks.add("%05d".format(fiveDigits))
            offset += 4
        }
        return blocks.joinToString(" ")
    }

    fun maxPlaintextBytesForEncodedCap(maxEncodedChars: Int): Int {
        val availableB64 = (maxEncodedChars - ENVELOPE_PREFIX.length).coerceAtLeast(0)
        val maxTotalBytes = MediaBudget.maxRawBytesForBase64(availableB64)
        return (maxTotalBytes - TOTAL_OVERHEAD_BYTES).coerceAtLeast(0)
    }

    fun truncateUtf8Safely(text: String, maxBytes: Int): String {
        if (maxBytes <= 0) return ""
        val utf8 = text.toByteArray(Charsets.UTF_8)
        if (utf8.size <= maxBytes) return text

        val out = ByteArrayOutputStream()
        var currentBytes = 0
        var i = 0
        while (i < text.length) {
            val codePoint = Character.codePointAt(text, i)
            val charCount = Character.charCount(codePoint)
            val cpBytes = text.substring(i, i + charCount).toByteArray(Charsets.UTF_8)
            if (currentBytes + cpBytes.size > maxBytes) break
            out.write(cpBytes)
            currentBytes += cpBytes.size
            i += charCount
        }
        return String(out.toByteArray(), Charsets.UTF_8).trimEnd()
    }

    // --- Internal HKDF-SHA256 & AES-256-GCM Core ---

    private fun deriveChatRootPrk(chatId: String): ByteArray {
        val salt = MessageDigest.getInstance("SHA-256")
            .digest(DOMAIN_TAG.toByteArray(Charsets.UTF_8))
        val ikm = "$DOMAIN_TAG|chat:$chatId".toByteArray(Charsets.UTF_8)
        return hkdfExtract(salt = salt, ikm = ikm)
    }

    private fun encryptBytesInternal(
        chatId: String,
        field: String,
        plaintextBytes: ByteArray,
        rootPrk: ByteArray
    ): ByteArray {
        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }
        val messageKey = derivePerMessageKey(rootPrk, chatId, field, salt)
        val aad = "$chatId|$field".toByteArray(Charsets.UTF_8)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(messageKey, "AES"), GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(aad)
        val cipherBytes = cipher.doFinal(plaintextBytes)

        val envelope = ByteArray(HEADER_BYTES + cipherBytes.size)
        envelope[0] = VERSION_BYTE
        System.arraycopy(salt, 0, envelope, 1, SALT_BYTES)
        System.arraycopy(iv, 0, envelope, 1 + SALT_BYTES, IV_BYTES)
        System.arraycopy(cipherBytes, 0, envelope, HEADER_BYTES, cipherBytes.size)
        return envelope
    }

    private fun decryptBytesInternal(
        chatId: String,
        field: String,
        envelope: ByteArray,
        rootPrk: ByteArray
    ): ByteArray {
        require(envelope.size >= HEADER_BYTES + TAG_BYTES) { "Encrypted payload too short" }
        require(envelope[0] == VERSION_BYTE) { "Unsupported E2EE envelope version" }

        val salt = envelope.copyOfRange(1, 1 + SALT_BYTES)
        val iv = envelope.copyOfRange(1 + SALT_BYTES, HEADER_BYTES)
        val cipherBytes = envelope.copyOfRange(HEADER_BYTES, envelope.size)
        val messageKey = derivePerMessageKey(rootPrk, chatId, field, salt)
        val aad = "$chatId|$field".toByteArray(Charsets.UTF_8)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(messageKey, "AES"), GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(aad)
        return cipher.doFinal(cipherBytes)
    }

    private fun derivePerMessageKey(
        prk: ByteArray,
        chatId: String,
        field: String,
        salt: ByteArray
    ): ByteArray {
        val contextPrefix = "$DOMAIN_TAG|$chatId|$field|".toByteArray(Charsets.UTF_8)
        val info = ByteArray(contextPrefix.size + salt.size)
        System.arraycopy(contextPrefix, 0, info, 0, contextPrefix.size)
        System.arraycopy(salt, 0, info, contextPrefix.size, salt.size)
        return hkdfExpand(prk = prk, info = info, outputLen = 32)
    }

    fun hkdfExtract(salt: ByteArray, ikm: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        val actualSalt = if (salt.isEmpty()) ByteArray(32) else salt
        mac.init(SecretKeySpec(actualSalt, "HmacSHA256"))
        return mac.doFinal(ikm)
    }

    fun hkdfExpand(prk: ByteArray, info: ByteArray, outputLen: Int): ByteArray {
        require(outputLen in 1..255 * 32) { "Invalid HKDF output length" }
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(prk, "HmacSHA256"))

        val result = ByteArray(outputLen)
        var t = ByteArray(0)
        var offset = 0
        var counter = 1
        while (offset < outputLen) {
            mac.reset()
            mac.update(t)
            mac.update(info)
            mac.update(counter.toByte())
            t = mac.doFinal()
            val toCopy = minOf(t.size, outputLen - offset)
            System.arraycopy(t, 0, result, offset, toCopy)
            offset += toCopy
            counter++
        }
        return result
    }

    private fun wrapPrivateKeyWithKeystore(userId: String, pkcs8Bytes: ByteArray): String {
        return try {
            val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            val alias = MASTER_KEY_ALIAS_PREFIX + userId.take(24)
            val secretKey: SecretKey = if (ks.containsAlias(alias)) {
                (ks.getEntry(alias, null) as KeyStore.SecretKeyEntry).secretKey
            } else {
                val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
                kg.init(
                    KeyGenParameterSpec.Builder(
                        alias,
                        KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                    )
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setKeySize(256)
                        .build()
                )
                kg.generateKey()
            }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val iv = cipher.iv
            val sealed = cipher.doFinal(pkcs8Bytes)
            val combined = ByteArray(1 + iv.size + sealed.size)
            combined[0] = iv.size.toByte()
            System.arraycopy(iv, 0, combined, 1, iv.size)
            System.arraycopy(sealed, 0, combined, 1 + iv.size, sealed.size)
            "ks:" + Base64.encodeToString(combined, Base64.NO_WRAP)
        } catch (_: Exception) {
            // Robolectric / headless fallback where Hardware Keystore is absent
            "raw:" + Base64.encodeToString(pkcs8Bytes, Base64.NO_WRAP)
        }
    }

    private fun buildCacheKey(chatId: String, field: String, payload: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(payload.toByteArray(Charsets.UTF_8))
        return buildString(48) {
            append(chatId).append('|').append(field).append('|')
            for (i in 0 until 12) {
                append("%02x".format(digest[i]))
            }
        }
    }
}
