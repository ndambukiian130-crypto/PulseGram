package com.example.data

/**
 * Single source of truth for PulseGram's Spark-plan ($0) inline Firestore media budgets.
 *
 * Firestore stores UTF-8 Base64 strings verbatim (`ceil(rawBytes / 3) * 4` chars ≈ 1.333× raw size).
 * All per-attachment caps below reserve generous metadata headroom so combined document payloads
 * remain strictly under [FIRESTORE_DOC_SAFETY_LIMIT_BYTES] (350 KB).
 */
object MediaBudget {
    /** Hard client-side Firestore document safety ceiling (bytes). */
    const val FIRESTORE_DOC_SAFETY_LIMIT_BYTES = 350_000

    /** Safety reserve for document metadata, text, timestamps, reactions, and participant arrays. */
    const val DOC_METADATA_RESERVE_BYTES = 24_000

    /** Avatars appear inside user docs, group docs, posts, statuses, and call docs. */
    const val MAX_AVATAR_BASE64_CHARS = 48_000
    val MAX_AVATAR_RAW_BYTES = maxRawBytesForBase64(MAX_AVATAR_BASE64_CHARS) // 36,000 B

    /** Profile banner shares a document with avatarBase64 (48 KB + 160 KB = 208 KB <= 350 KB). */
    const val MAX_BANNER_BASE64_CHARS = 160_000
    val MAX_BANNER_RAW_BYTES = maxRawBytesForBase64(MAX_BANNER_BASE64_CHARS) // 120,000 B

    /** Chat photos leave ~110 KB headroom for text, reply previews, reactions, and seenBy. */
    const val MAX_CHAT_IMAGE_BASE64_CHARS = 240_000
    val MAX_CHAT_IMAGE_RAW_BYTES = maxRawBytesForBase64(MAX_CHAT_IMAGE_BASE64_CHARS) // 180,000 B

    /** Post/status photos share a doc with authorAvatarBase64 (48 KB + 240 KB = 288 KB <= 350 KB). */
    const val MAX_POST_IMAGE_BASE64_CHARS = 240_000
    val MAX_POST_IMAGE_RAW_BYTES = maxRawBytesForBase64(MAX_POST_IMAGE_BASE64_CHARS) // 180,000 B

    /** Inline files (video clips, documents, generic files, small APKs) capped strictly below 350 KB. */
    const val MAX_FILE_BASE64_CHARS = 240_000
    val MAX_FILE_RAW_BYTES = maxRawBytesForBase64(MAX_FILE_BASE64_CHARS) // 180,000 B

    /** Voice notes use AAC-LC 16 kHz mono @ 22 kbps (~2.75 KB/s -> full 60s ≈ 168 KB raw ≈ 224 KB Base64). */
    const val MAX_VOICE_BASE64_CHARS = 240_000
    val MAX_VOICE_RAW_BYTES = maxRawBytesForBase64(MAX_VOICE_BASE64_CHARS) // 180,000 B
    const val VOICE_SAMPLE_RATE_HZ = 16_000
    const val VOICE_BITRATE_BPS = 22_000
    const val VOICE_MAX_DURATION_SEC = 60

    /** Leave 6 KB for MP4 moov atom flush in MediaRecorder, and 14 KB margin for ticker polling. */
    const val VOICE_RECORDER_MAX_FILE_BYTES = 174_000L
    const val VOICE_TICKER_STOP_BYTES = 166_000L

    /** Exact Base64 (NO_WRAP) character count for a raw byte array of length [rawBytes]. */
    fun base64LengthFor(rawBytes: Int): Int {
        if (rawBytes <= 0) return 0
        return ((rawBytes + 2) / 3) * 4
    }

    /** Maximum raw binary bytes whose Base64 (NO_WRAP) encoding stays <= [maxBase64Chars]. */
    fun maxRawBytesForBase64(maxBase64Chars: Int): Int {
        if (maxBase64Chars <= 0) return 0
        return (maxBase64Chars / 4) * 3
    }

    /**
     * Conservative UTF-8 byte estimate for an attachment-bearing Firestore document.
     * Adds [DOC_METADATA_RESERVE_BYTES] on top of explicitly supplied text and Base64 strings.
     */
    fun estimateDocumentBytes(
        mediaFields: List<String?>,
        textFields: List<String?> = emptyList(),
        extraReserveBytes: Int = DOC_METADATA_RESERVE_BYTES
    ): Int {
        val mediaBytes = mediaFields.sumOf { it?.length ?: 0 }
        val textBytes = textFields.sumOf { it?.toByteArray(Charsets.UTF_8)?.size ?: 0 }
        return mediaBytes + textBytes + extraReserveBytes
    }

    /**
     * Ensures the estimated Firestore document size fits strictly under [FIRESTORE_DOC_SAFETY_LIMIT_BYTES].
     */
    fun assertWithinDocumentSafetyLimit(
        label: String,
        mediaFields: List<String?>,
        textFields: List<String?> = emptyList(),
        extraReserveBytes: Int = DOC_METADATA_RESERVE_BYTES
    ) {
        val estimated = estimateDocumentBytes(mediaFields, textFields, extraReserveBytes)
        require(estimated <= FIRESTORE_DOC_SAFETY_LIMIT_BYTES) {
            "$label (${estimated / 1024}KB) exceeds the ${FIRESTORE_DOC_SAFETY_LIMIT_BYTES / 1024}KB safety limit."
        }
    }
}

/**
 * Resolution, quality, and Base64 byte-budget presets tailored for each attachment slot.
 */
enum class ImagePreset(
    val maxDimension: Int,
    val initialQuality: Int,
    val minQuality: Int,
    val minDimension: Int,
    val maxBase64Chars: Int
) {
    AVATAR(
        maxDimension = 360,
        initialQuality = 86,
        minQuality = 40,
        minDimension = 128,
        maxBase64Chars = MediaBudget.MAX_AVATAR_BASE64_CHARS
    ),
    GROUP_AVATAR(
        maxDimension = 360,
        initialQuality = 86,
        minQuality = 40,
        minDimension = 128,
        maxBase64Chars = MediaBudget.MAX_AVATAR_BASE64_CHARS
    ),
    BANNER(
        maxDimension = 1080,
        initialQuality = 84,
        minQuality = 36,
        minDimension = 420,
        maxBase64Chars = MediaBudget.MAX_BANNER_BASE64_CHARS
    ),
    CHAT_PHOTO(
        maxDimension = 1080,
        initialQuality = 86,
        minQuality = 36,
        minDimension = 320,
        maxBase64Chars = MediaBudget.MAX_CHAT_IMAGE_BASE64_CHARS
    ),
    POST_PHOTO(
        maxDimension = 1080,
        initialQuality = 86,
        minQuality = 36,
        minDimension = 320,
        maxBase64Chars = MediaBudget.MAX_POST_IMAGE_BASE64_CHARS
    ),
    STATUS_PHOTO(
        maxDimension = 1080,
        initialQuality = 86,
        minQuality = 36,
        minDimension = 320,
        maxBase64Chars = MediaBudget.MAX_POST_IMAGE_BASE64_CHARS
    );

    val maxRawBytes: Int
        get() = MediaBudget.maxRawBytesForBase64(maxBase64Chars)
}
