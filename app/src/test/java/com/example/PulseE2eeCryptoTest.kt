package com.example

import android.content.Context
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import com.example.data.ChatMessage
import com.example.data.ChatThread
import com.example.data.MediaBudget
import com.example.data.PulseE2eeCrypto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import javax.crypto.AEADBadTagException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PulseE2eeCryptoTest {

    @Test
    fun textEncryption_roundtripsUnicodeAndHidesPlaintext() {
        val chatId = "dm_alice_bob"
        val secret = "Meet at 9pm ☕🚀 secret key: alpha-42\nLine two!"

        val ciphertext = PulseE2eeCrypto.encryptText(chatId, secret, PulseE2eeCrypto.FIELD_TEXT)
        assertTrue(PulseE2eeCrypto.isEncryptedPayload(ciphertext))
        assertFalse(ciphertext.contains("alpha-42"))
        assertFalse(ciphertext.contains("Meet at 9pm"))

        val decrypted = PulseE2eeCrypto.decryptText(chatId, ciphertext, PulseE2eeCrypto.FIELD_TEXT)
        assertEquals(secret, decrypted)
    }

    @Test
    fun identicalPlaintext_producesUniqueCiphertextsViaPerMessageSaltAndIv() {
        val chatId = "grp_team_sync"
        val text = "Same plaintext twice"

        val c1 = PulseE2eeCrypto.encryptText(chatId, text, PulseE2eeCrypto.FIELD_TEXT)
        val c2 = PulseE2eeCrypto.encryptText(chatId, text, PulseE2eeCrypto.FIELD_TEXT)

        assertNotEquals(c1, c2)
        assertEquals(text, PulseE2eeCrypto.decryptText(chatId, c1, PulseE2eeCrypto.FIELD_TEXT))
        assertEquals(text, PulseE2eeCrypto.decryptText(chatId, c2, PulseE2eeCrypto.FIELD_TEXT))
    }

    @Test
    fun crossChatCrossFieldAndTampering_failGcmAuthentication() {
        val chatId = "dm_user1_user2"
        val secret = "Top secret contract"
        val encrypted = PulseE2eeCrypto.encryptText(chatId, secret, PulseE2eeCrypto.FIELD_TEXT)

        // Wrong chat ID must not decrypt
        val wrongChatResult = PulseE2eeCrypto.decryptText("dm_other_chat", encrypted, PulseE2eeCrypto.FIELD_TEXT)
        assertNotEquals(secret, wrongChatResult)

        // Wrong field AAD must not decrypt
        val wrongFieldResult = PulseE2eeCrypto.decryptText(chatId, encrypted, PulseE2eeCrypto.FIELD_REPLY)
        assertNotEquals(secret, wrongFieldResult)

        // Bit-flipped ciphertext must fail AEAD authentication
        val raw = Base64.decode(encrypted.removePrefix(PulseE2eeCrypto.ENVELOPE_PREFIX), Base64.NO_WRAP)
        raw[raw.lastIndex] = (raw[raw.lastIndex].toInt() xor 0xFF).toByte()
        val tampered = PulseE2eeCrypto.ENVELOPE_PREFIX + Base64.encodeToString(raw, Base64.NO_WRAP)
        val tamperedResult = PulseE2eeCrypto.decryptText(chatId, tampered, PulseE2eeCrypto.FIELD_TEXT)
        assertNotEquals(secret, tamperedResult)
    }

    @Test
    fun mediaEncryption_roundtripsBinaryBytesWithinFirestoreDocumentBudget() {
        val chatId = "dm_media_test"
        val rawMedia = ByteArray(MediaBudget.MAX_CHAT_IMAGE_RAW_BYTES) { idx -> (idx * 31).toByte() }
        val plainB64 = Base64.encodeToString(rawMedia, Base64.NO_WRAP)

        val encryptedImage = PulseE2eeCrypto.encryptMediaBase64(chatId, plainB64, PulseE2eeCrypto.FIELD_IMAGE)
        assertTrue(PulseE2eeCrypto.isEncryptedPayload(encryptedImage))
        // Must stay under 350 KB Firestore limit with minimal overhead
        assertTrue("Encrypted image length=${encryptedImage.length}", encryptedImage.length <= 240_100)
        MediaBudget.assertWithinDocumentSafetyLimit(
            label = "EncryptedChatPhoto",
            mediaFields = listOf(encryptedImage),
            textFields = listOf("a".repeat(2000), "r".repeat(240))
        )

        val decryptedB64 = PulseE2eeCrypto.decryptMediaBase64(chatId, encryptedImage, PulseE2eeCrypto.FIELD_IMAGE)
        assertEquals(plainB64, decryptedB64)
    }

    @Test
    fun boundedFieldCaps_respectFirestoreRulesEvenWithMultiByteEmojis() {
        val chatId = "dm_caps_test"
        val longEmojiMsg = "🔥🚀✨🎉💬".repeat(500)

        val encText = PulseE2eeCrypto.encryptText(chatId, longEmojiMsg, PulseE2eeCrypto.FIELD_TEXT, maxEncodedChars = 2000)
        val encPreview = PulseE2eeCrypto.encryptText(chatId, longEmojiMsg, PulseE2eeCrypto.FIELD_PREVIEW, maxEncodedChars = 500)
        val encReply = PulseE2eeCrypto.encryptText(chatId, longEmojiMsg, PulseE2eeCrypto.FIELD_REPLY, maxEncodedChars = 240)

        assertTrue("text len=${encText.length}", encText.length <= 2000)
        assertTrue("preview len=${encPreview.length}", encPreview.length <= 500)
        assertTrue("reply len=${encReply.length}", encReply.length <= 240)

        val decText = PulseE2eeCrypto.decryptText(chatId, encText, PulseE2eeCrypto.FIELD_TEXT)
        assertTrue(decText.startsWith("🔥🚀"))
        assertFalse(decText.contains('\uFFFD'))
    }

    @Test
    fun legacyUnencryptedMessages_passThroughUnmodified() {
        val chatId = "dm_legacy"
        val legacyThread = ChatThread(id = chatId, lastMessage = "Plain legacy preview")
        val legacyMsg = ChatMessage(
            id = "m1",
            chatId = chatId,
            text = "Legacy message before E2EE",
            replyPreview = "Legacy reply",
            imageBase64 = "AQIDBA=="
        )

        assertEquals(legacyThread, PulseE2eeCrypto.decryptChatThread(legacyThread))
        assertEquals(legacyMsg, PulseE2eeCrypto.decryptChatMessage(chatId, legacyMsg))
    }

    @Test
    fun decryptChatMessage_decryptsAllEncryptedTextAndMediaFieldsTogether() {
        val chatId = "grp_full_msg"
        val imgB64 = Base64.encodeToString(byteArrayOf(1, 2, 3, 4, 5), Base64.NO_WRAP)
        val audB64 = Base64.encodeToString(byteArrayOf(9, 8, 7, 6), Base64.NO_WRAP)
        val fileB64 = Base64.encodeToString("hello file".toByteArray(), Base64.NO_WRAP)

        val wireMsg = ChatMessage(
            id = "m_enc",
            chatId = chatId,
            text = PulseE2eeCrypto.encryptText(chatId, "Look at this file!", PulseE2eeCrypto.FIELD_TEXT),
            replyPreview = PulseE2eeCrypto.encryptText(chatId, "Prior msg", PulseE2eeCrypto.FIELD_REPLY),
            imageBase64 = PulseE2eeCrypto.encryptMediaBase64(chatId, imgB64, PulseE2eeCrypto.FIELD_IMAGE),
            audioBase64 = PulseE2eeCrypto.encryptMediaBase64(chatId, audB64, PulseE2eeCrypto.FIELD_AUDIO),
            fileBase64 = PulseE2eeCrypto.encryptMediaBase64(chatId, fileB64, PulseE2eeCrypto.FIELD_FILE)
        )

        val decrypted = PulseE2eeCrypto.decryptChatMessage(chatId, wireMsg)
        assertEquals("Look at this file!", decrypted.text)
        assertEquals("Prior msg", decrypted.replyPreview)
        assertEquals(imgB64, decrypted.imageBase64)
        assertEquals(audB64, decrypted.audioBase64)
        assertEquals(fileB64, decrypted.fileBase64)
    }

    @Test
    fun ecdhP256AndSafetyFingerprint_deriveSymmetricSessionAndConsistentCode() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val chatId = "dm_alice_bob"

        val aliceKeys = PulseE2eeCrypto.generateEcdhKeyPair()
        val bobKeys = PulseE2eeCrypto.generateEcdhKeyPair()

        val alicePrk = PulseE2eeCrypto.deriveEcdhChatPrk(aliceKeys.private, bobKeys.public, chatId)
        val bobPrk = PulseE2eeCrypto.deriveEcdhChatPrk(bobKeys.private, aliceKeys.public, chatId)
        assertTrue(alicePrk.contentEquals(bobPrk))

        val sealed = PulseE2eeCrypto.encryptWithPrk(chatId, PulseE2eeCrypto.FIELD_TEXT, "Zero-knowledge payload", alicePrk)
        val opened = PulseE2eeCrypto.decryptWithPrk(chatId, PulseE2eeCrypto.FIELD_TEXT, sealed, bobPrk)
        assertEquals("Zero-knowledge payload", opened)

        // Wrong key must throw AEADBadTagException
        val eveKeys = PulseE2eeCrypto.generateEcdhKeyPair()
        val evePrk = PulseE2eeCrypto.deriveEcdhChatPrk(eveKeys.private, aliceKeys.public, chatId)
        try {
            PulseE2eeCrypto.decryptWithPrk(chatId, PulseE2eeCrypto.FIELD_TEXT, sealed, evePrk)
            fail("Expected AEADBadTagException with wrong peer ECDH key")
        } catch (_: AEADBadTagException) {
            // Expected
        }

        val code1 = PulseE2eeCrypto.computeChatVerificationCode(context, "uid_alice", chatId)
        val code2 = PulseE2eeCrypto.computeChatVerificationCode(context, "uid_alice", chatId)
        assertEquals(code1, code2)
        assertTrue(code1.length >= 20)
    }

    @Test
    fun voiceAudioBytesEncryption_roundtripsAndRejectsWrongChat() {
        val chatId = "dm_voice_e2ee"
        val rawAudioBytes = ByteArray(16_384) { idx -> ((idx * 17) xor 0x5A).toByte() }

        val encryptedEnvelope = PulseE2eeCrypto.encryptAudioBytes(chatId, rawAudioBytes)
        assertTrue(PulseE2eeCrypto.isEncryptedPayload(encryptedEnvelope))

        val decryptedBytes = PulseE2eeCrypto.decryptAudioBytes(chatId, encryptedEnvelope)
        assertTrue(rawAudioBytes.contentEquals(decryptedBytes))

        val wrongChatBytes = PulseE2eeCrypto.decryptAudioBytes("dm_wrong_chat", encryptedEnvelope)
        assertTrue(wrongChatBytes.isEmpty())

        // Legacy unencrypted Base64 audio decodes cleanly
        val legacyB64 = Base64.encodeToString(byteArrayOf(10, 20, 30, 40), Base64.NO_WRAP)
        assertTrue(byteArrayOf(10, 20, 30, 40).contentEquals(PulseE2eeCrypto.decryptAudioBytes(chatId, legacyB64)))
    }

    @Test
    fun scrubTempAudioFile_deletesTempRecordingFile() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tempFile = java.io.File(context.cacheDir, "test_voice_scrub.m4a")
        tempFile.writeBytes(ByteArray(1024) { 0x42.toByte() })
        assertTrue(tempFile.exists())

        PulseE2eeCrypto.scrubTempAudioFile(tempFile)
        assertFalse(tempFile.exists())
    }

    @Test
    fun ephemeralExpirationHelpers_trackActiveAndExpiredMessages() {
        val baseNow = 1_700_000_000_000L
        val nonExpiring = ChatMessage(id = "m_perm", expiresAtMs = 0L)
        val activeEphemeral = ChatMessage(id = "m_active", disappearAfterSec = 30L, expiresAtMs = baseNow + 25_200L)
        val expiredEphemeral = ChatMessage(id = "m_exp", disappearAfterSec = 30L, expiresAtMs = baseNow - 1L)

        assertFalse(PulseE2eeCrypto.isMessageExpired(nonExpiring, baseNow))
        assertEquals(0L, PulseE2eeCrypto.remainingEphemeralSeconds(nonExpiring, baseNow))

        assertFalse(PulseE2eeCrypto.isMessageExpired(activeEphemeral, baseNow))
        assertEquals(26L, PulseE2eeCrypto.remainingEphemeralSeconds(activeEphemeral, baseNow))

        assertTrue(PulseE2eeCrypto.isMessageExpired(expiredEphemeral, baseNow))
        assertEquals(0L, PulseE2eeCrypto.remainingEphemeralSeconds(expiredEphemeral, baseNow))
    }
}
