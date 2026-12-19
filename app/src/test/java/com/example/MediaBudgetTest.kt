package com.example

import com.example.data.ImagePreset
import com.example.data.MediaBudget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaBudgetTest {

    @Test
    fun base64Math_matchesExactNoWrapPadding() {
        assertEquals(0, MediaBudget.base64LengthFor(0))
        assertEquals(4, MediaBudget.base64LengthFor(1))
        assertEquals(4, MediaBudget.base64LengthFor(2))
        assertEquals(4, MediaBudget.base64LengthFor(3))
        assertEquals(8, MediaBudget.base64LengthFor(4))
        assertEquals(48_000, MediaBudget.base64LengthFor(MediaBudget.MAX_AVATAR_RAW_BYTES))
        assertEquals(160_000, MediaBudget.base64LengthFor(MediaBudget.MAX_BANNER_RAW_BYTES))
        assertEquals(240_000, MediaBudget.base64LengthFor(MediaBudget.MAX_CHAT_IMAGE_RAW_BYTES))
        assertEquals(240_000, MediaBudget.base64LengthFor(MediaBudget.MAX_VOICE_RAW_BYTES))
    }

    @Test
    fun allImagePresets_stayStrictlyWithinBase64AndSafetyLimits() {
        for (preset in ImagePreset.entries) {
            val encodedLen = MediaBudget.base64LengthFor(preset.maxRawBytes)
            assertTrue(
                "${preset.name} encodedLen=$encodedLen > maxBase64Chars=${preset.maxBase64Chars}",
                encodedLen <= preset.maxBase64Chars
            )
            val estDoc = MediaBudget.estimateDocumentBytes(mediaFields = listOf("a".repeat(encodedLen)))
            assertTrue(
                "${preset.name} estDoc=$estDoc > safetyLimit=${MediaBudget.FIRESTORE_DOC_SAFETY_LIMIT_BYTES}",
                estDoc <= MediaBudget.FIRESTORE_DOC_SAFETY_LIMIT_BYTES
            )
        }
    }

    @Test
    fun combinedDocuments_stayStrictlyUnder350KbLimit() {
        val maxAvatar = "a".repeat(ImagePreset.AVATAR.maxBase64Chars)
        val maxBanner = "b".repeat(ImagePreset.BANNER.maxBase64Chars)
        val maxPostPhoto = "p".repeat(ImagePreset.POST_PHOTO.maxBase64Chars)
        val maxVoice = "v".repeat(MediaBudget.MAX_VOICE_BASE64_CHARS)

        // User profile: avatar + banner + max name/handle/bio/about
        MediaBudget.assertWithinDocumentSafetyLimit(
            label = "Profile",
            mediaFields = listOf(maxAvatar, maxBanner),
            textFields = listOf("x".repeat(80), "u".repeat(40), "b".repeat(300), "a".repeat(140))
        )

        // Feed post: authorAvatar + photo + max caption + location
        MediaBudget.assertWithinDocumentSafetyLimit(
            label = "FeedPost",
            mediaFields = listOf(maxAvatar, maxPostPhoto),
            textFields = listOf("c".repeat(1000), "l".repeat(100))
        )

        // Status story: authorAvatar + photo + max textContent + caption
        MediaBudget.assertWithinDocumentSafetyLimit(
            label = "StatusStory",
            mediaFields = listOf(maxAvatar, maxPostPhoto),
            textFields = listOf("t".repeat(350), "c".repeat(240))
        )

        // Chat voice message: audioBase64 + max reply preview + status ref
        MediaBudget.assertWithinDocumentSafetyLimit(
            label = "ChatVoiceMessage",
            mediaFields = listOf(maxVoice),
            textFields = listOf("r".repeat(240), "s".repeat(140))
        )

        // Chat photo message: imageBase64 + max text + reply preview
        MediaBudget.assertWithinDocumentSafetyLimit(
            label = "ChatPhotoMessage",
            mediaFields = listOf(maxPostPhoto),
            textFields = listOf("t".repeat(2000), "r".repeat(240))
        )
    }

    @Test
    fun full60SecondVoiceNote_fitsInsideSafetyMargin() {
        val estimatedAudioBytes =
            (MediaBudget.VOICE_BITRATE_BPS / 8) * MediaBudget.VOICE_MAX_DURATION_SEC
        val containerOverheadBytes = 6_000
        val totalRawBytes = estimatedAudioBytes + containerOverheadBytes
        assertTrue(
            "60s raw ($totalRawBytes B) should stay under ticker stop (${MediaBudget.VOICE_TICKER_STOP_BYTES} B) or recorder cap (${MediaBudget.VOICE_RECORDER_MAX_FILE_BYTES} B)",
            totalRawBytes <= MediaBudget.VOICE_RECORDER_MAX_FILE_BYTES
        )
        assertTrue(
            "60s encoded should stay <= MAX_VOICE_BASE64_CHARS",
            MediaBudget.base64LengthFor(totalRawBytes) <= MediaBudget.MAX_VOICE_BASE64_CHARS
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun assertWithinDocumentSafetyLimit_rejectsOversizedPayload() {
        MediaBudget.assertWithinDocumentSafetyLimit(
            label = "TooLarge",
            mediaFields = listOf("x".repeat(MediaBudget.FIRESTORE_DOC_SAFETY_LIMIT_BYTES))
        )
    }
}
