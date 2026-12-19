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
 * Swap in a custom HTTP/S3/R2 uploader implementing [MediaUploadAdapter] to store external URLs
 * (`audioUrl`) with zero changes to chat or repository logic.
 */
data class UploadedAudioPayload(
    val audioBase64: String = "",
    val audioUrl: String = "",
    val durationSec: Long = 0L
)

interface MediaUploadAdapter {
    suspend fun prepareVoiceNote(audioFile: File, durationSec: Long): Result<UploadedAudioPayload>
}

class FirestoreInlineMediaAdapter(
    private val maxRawBytes: Int = MediaBudget.MAX_VOICE_RAW_BYTES,
    private val maxBase64Chars: Int = MediaBudget.MAX_VOICE_BASE64_CHARS
) : MediaUploadAdapter {

    override suspend fun prepareVoiceNote(
        audioFile: File,
        durationSec: Long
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
            val encoded = Base64.encodeToString(rawBytes, Base64.NO_WRAP)
            if (encoded.length > maxBase64Chars) {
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
