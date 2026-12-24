package com.example

import android.graphics.Bitmap
import android.graphics.Color
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.example.data.PhotoFilter
import com.example.data.PreparedFileAttachment
import com.example.ui.components.MediaPreSendPreviewDialog
import com.example.ui.components.PreSendPreviewTarget
import com.example.ui.screens.CreateStatusModal
import com.example.ui.theme.PulseGramTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp")
class MediaPreSendPreviewTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun samplePngBase64(): String {
        val bmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.rgb(90, 140, 210))
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        bmp.recycle()
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    @Test
    fun imagePreview_allowsFilterSelectionAndCaptionSend() {
        val img = samplePngBase64()
        var sentCaption: String? = null
        var chosenFilter = PhotoFilter.ORIGINAL
        var dismissed = false

        composeTestRule.setContent {
            var activeFilter by remember { mutableStateOf(PhotoFilter.ORIGINAL) }
            PulseGramTheme {
                MediaPreSendPreviewDialog(
                    target = PreSendPreviewTarget.ImagePreview(
                        imageBase64 = img,
                        title = "Preview Photo",
                        sendLabel = "Send",
                        showFilters = true,
                        selectedFilter = activeFilter,
                        onSelectFilter = {
                            activeFilter = it
                            chosenFilter = it
                        }
                    ),
                    onDismiss = { dismissed = true },
                    onSend = { sentCaption = it }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("media_presend_preview_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("zoomable_media_surface").assertIsDisplayed()
        composeTestRule.onNodeWithTag("preview_quick_filter_strip").assertIsDisplayed()

        // Toggle filter bar closed then back open
        composeTestRule.onNodeWithTag("preview_filter_toggle_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("preview_filter_toggle_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("preview_filter_clarity").performClick()
        composeTestRule.waitForIdle()
        assertEquals(PhotoFilter.CLARITY, chosenFilter)
        composeTestRule.onNodeWithTag("preview_active_filter_badge").assertIsDisplayed()

        composeTestRule.onNodeWithTag("preview_caption_input").performTextInput("Nice view!")
        composeTestRule.onNodeWithTag("preview_send_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals("Nice view!", sentCaption)
        assertFalse(dismissed)
    }

    @Test
    fun textDocumentPreview_displaysContentAndSupportsSendAndDiscard() {
        val sampleText = "Quarterly Notes\n- Ship zoomable preview\n- Verify filters"
        val encoded = Base64.encodeToString(sampleText.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val attachment = PreparedFileAttachment(
            fileBase64 = encoded,
            fileName = "notes.txt",
            mimeType = "text/plain",
            fileSize = sampleText.toByteArray(Charsets.UTF_8).size.toLong(),
            messageType = "document"
        )

        var sentCaption: String? = null
        var dismissed = false

        composeTestRule.setContent {
            PulseGramTheme {
                MediaPreSendPreviewDialog(
                    target = PreSendPreviewTarget.DocumentPreview(
                        attachment = attachment,
                        sendLabel = "Send"
                    ),
                    onDismiss = { dismissed = true },
                    onSend = { sentCaption = it }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("zoomable_media_surface").assertIsDisplayed()
        composeTestRule.onNodeWithTag("preview_text_content").assertIsDisplayed()
        composeTestRule.onNodeWithText("Quarterly Notes", substring = true).assertIsDisplayed()

        composeTestRule.onNodeWithTag("preview_caption_input").performTextInput("Please review")
        composeTestRule.onNodeWithTag("preview_send_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals("Please review", sentCaption)

        composeTestRule.onNodeWithTag("preview_cancel_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(dismissed)
    }

    @Test
    fun invalidPdfStub_fallsBackGracefullyToDocumentCard() {
        val stubPdf = Base64.encodeToString("not-a-real-pdf".toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val attachment = PreparedFileAttachment(
            fileBase64 = stubPdf,
            fileName = "agenda.pdf",
            mimeType = "application/pdf",
            fileSize = 14L,
            messageType = "document"
        )

        var sendClicked = false
        composeTestRule.setContent {
            PulseGramTheme {
                MediaPreSendPreviewDialog(
                    target = PreSendPreviewTarget.DocumentPreview(
                        attachment = attachment,
                        sendLabel = "Send"
                    ),
                    onDismiss = {},
                    onSend = { sendClicked = true }
                )
            }
        }

        composeTestRule.waitForIdle()
        // Wait for background PdfRenderer attempt to resolve to fallback card
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            runCatching {
                composeTestRule.onNodeWithTag("preview_document_card").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
        composeTestRule.onNodeWithTag("preview_send_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(sendClicked)
    }

    @Test
    fun createStatusModal_opensZoomablePreviewWithFiltersAndPublishes() {
        val img = samplePngBase64()
        var published = false
        var publishedCaption = ""
        var publishedImage: String? = null

        composeTestRule.setContent {
            PulseGramTheme {
                CreateStatusModal(
                    initialPhotoBase64 = img,
                    onDismiss = {},
                    onPublish = { textStatus, _, _, _, imageBase64, caption, _, _ ->
                        assertFalse(textStatus)
                        published = true
                        publishedCaption = caption
                        publishedImage = imageBase64
                    }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("create_story_quick_filter_strip").assertIsDisplayed()
        composeTestRule.onNodeWithTag("story_preview_zoom_button").assertIsDisplayed()

        // Open full-screen zoomable preview with filters from status creator
        composeTestRule.onNodeWithTag("story_preview_zoom_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("media_presend_preview_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("preview_quick_filter_strip").assertIsDisplayed()

        // Pick a filter and share directly from zoomable preview
        composeTestRule.onNodeWithTag("preview_filter_juno").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("preview_active_filter_badge").assertIsDisplayed()
        composeTestRule.onNodeWithTag("preview_caption_input").performTextInput("Evening vibe")
        composeTestRule.onNodeWithTag("preview_send_button").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000L) { published }
        assertEquals("Evening vibe", publishedCaption)
        assertTrue(!publishedImage.isNullOrBlank())
    }
}
