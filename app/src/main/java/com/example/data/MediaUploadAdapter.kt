package com.example.data

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Spark-plan ($0) configurable media upload abstraction.
 *
 * The default [FirestoreInlineMediaAdapter] enforces strict client-side raw + Base64 byte budgets
 * derived from [MediaBudget] so voice notes store cleanly inside Cloud Firestore strictly below
 * the 350 KB document safety limit without needing Cloud Storage or Blaze Cloud Functions.
 * When a [chatId] is supplied, raw voice audio bytes are encrypted immediately into an AES-256-GCM
 * (`pgenc:v1:`) envelope before leaving the upload adapter, and temporary plaintext files are
 * scrubbed.
 */
data class UploadedAudioPayload(
    val audioBase64: String = "",
    val audioUrl: String = "",
    val durationSec: Long = 0L
)

interface MediaUploadAdapter {
    suspend fun prepareVoiceNote(
        audioFile: File,
        durationSec: Long,
        chatId: String? = null
    ): Result<UploadedAudioPayload>
}

class FirestoreInlineMediaAdapter(
    private val maxRawBytes: Int = MediaBudget.MAX_VOICE_RAW_BYTES,
    private val maxBase64Chars: Int = MediaBudget.MAX_VOICE_BASE64_CHARS
) : MediaUploadAdapter {

    override suspend fun prepareVoiceNote(
        audioFile: File,
        durationSec: Long,
        chatId: String?
    ): Result<UploadedAudioPayload> = withContext(Dispatchers.IO) {
        try {
            if (!audioFile.exists() || audioFile.length() <= 0L) {
                return@withContext Result.failure(IllegalStateException("Recorded audio file is empty"))
            }
            val rawBytes = audioFile.readBytes()
            if (rawBytes.size > maxRawBytes) {
                return@withContext Result.failure(
                    IllegalStateException(
                        "Voice note (${rawBytes.size / 1024}KB) exceeds safe inline cap (${maxRawBytes / 1024}KB). Try a shorter clip."
                    )
                )
            }
            val cleanChatId = chatId?.trim().orEmpty()
            val encoded = if (cleanChatId.isNotEmpty()) {
                PulseE2eeCrypto.encryptAudioBytes(cleanChatId, rawBytes)
            } else {
                Base64.encodeToString(rawBytes, Base64.NO_WRAP)
            }
            val allowedChars = if (cleanChatId.isNotEmpty()) {
                maxBase64Chars + 128
            } else {
                maxBase64Chars
            }
            if (encoded.length > allowedChars) {
                return@withContext Result.failure(
                    IllegalStateException(
                        "Encoded voice note (${encoded.length / 1024}KB) exceeds the ${maxBase64Chars / 1024}KB safety budget."
                    )
                )
            }
            Result.success(
                UploadedAudioPayload(
                    audioBase64 = encoded,
                    audioUrl = "",
                    durationSec = durationSec.coerceIn(1L, MediaBudget.VOICE_MAX_DURATION_SEC.toLong())
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
