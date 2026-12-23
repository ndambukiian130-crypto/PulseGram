package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.CustomPhotoFilterStore
import com.example.data.ImagePreset
import com.example.data.PhotoAdjustmentTool
import com.example.data.PhotoAdjustments
import com.example.data.PhotoFilter
import com.example.data.SavedCustomFilter
import com.example.data.buildCombinedColorMatrix
import com.example.data.formatFilterBadgeLabel
import com.example.data.hasActivePhotoEdits
import com.example.ui.screens.CreatePostSheet
import com.example.ui.screens.CreateStatusModal
import com.example.ui.screens.PhotoFilterEditorScreen
import com.example.ui.theme.PulseGramTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp")
class PhotoFiltersTest {

    @get:Rule
    val composeRule = createComposeRule()

    // Tiny valid 1x1 PNG encoded as Base64 for lightweight preview rendering in Robolectric
    private val tinyPngBase64 =
        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg=="

    @Test
    fun allPhotoFilterPresets_produceFiniteTwentyElementMatrices() {
        assertTrue(PhotoFilter.entries.size >= 14)
        PhotoFilter.entries.forEach { filter ->
            val full = filter.matrixValues(1f)
            val half = filter.matrixValues(0.5f)
            val zero = filter.matrixValues(0f)
            assertEquals("Matrix size for $filter", 20, full.size)
            assertTrue("Finite values for $filter", full.all { it.isFinite() })
            assertTrue("Half finite values for $filter", half.all { it.isFinite() })
            // Zero intensity always matches identity
            assertEquals(1f, zero[0], 0.0001f)
            assertEquals(1f, zero[6], 0.0001f)
            assertEquals(1f, zero[12], 0.0001f)
            assertEquals(1f, zero[18], 0.0001f)
            assertEquals(0f, zero[4], 0.0001f)
        }
    }

    @Test
    fun combinedMatrixAndLabels_reflectAdjustmentsCorrectly() {
        val neutral = PhotoAdjustments.NEUTRAL
        assertTrue(neutral.isNeutral)
        assertFalse(hasActivePhotoEdits(PhotoFilter.ORIGINAL, 1f, neutral))
        assertEquals("Original", formatFilterBadgeLabel(PhotoFilter.ORIGINAL, 1f, neutral))

        val tweaked = neutral
            .withValue(PhotoAdjustmentTool.BRIGHTNESS, 0.25f)
            .withValue(PhotoAdjustmentTool.VIGNETTE, 0.5f)
        assertFalse(tweaked.isNeutral)
        assertTrue(hasActivePhotoEdits(PhotoFilter.ORIGINAL, 1f, tweaked))
        assertEquals("Custom", formatFilterBadgeLabel(PhotoFilter.ORIGINAL, 1f, tweaked))
        assertEquals("Juno +", formatFilterBadgeLabel(PhotoFilter.JUNO, 1f, tweaked))
        assertEquals("Cafe Glow", formatFilterBadgeLabel(PhotoFilter.JUNO, 1f, tweaked, "Cafe Glow"))

        val combined = buildCombinedColorMatrix(PhotoFilter.CINEMA, 0.8f, tweaked)
        assertEquals(20, combined.size)
        assertTrue(combined.all { it.isFinite() })
    }

    @Test
    fun customPhotoFilterStore_persistsUpdatesAndDeletesPresets() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        CustomPhotoFilterStore.loadAll(context).forEach {
            CustomPhotoFilterStore.delete(context, it.id)
        }

        val saved = SavedCustomFilter(
            name = "Morning Espresso",
            baseFilterName = PhotoFilter.WARM.name,
            intensity = 0.75f,
            adjustments = PhotoAdjustments(brightness = 0.12f, contrast = 0.18f, vignette = 0.35f)
        )
        val afterSave = CustomPhotoFilterStore.save(context, saved)
        assertEquals(1, afterSave.size)
        assertEquals("Morning Espresso", afterSave.first().name)
        assertEquals(PhotoFilter.WARM, afterSave.first().baseFilter)
        assertEquals(0.35f, afterSave.first().adjustments.vignette, 0.001f)

        // Updating by same name replaces without duplicating
        val afterUpdate = CustomPhotoFilterStore.save(
            context,
            saved.copy(baseFilterName = PhotoFilter.JUNO.name, intensity = 0.9f)
        )
        assertEquals(1, afterUpdate.size)
        assertEquals(PhotoFilter.JUNO, afterUpdate.first().baseFilter)

        val afterDelete = CustomPhotoFilterStore.delete(context, afterUpdate.first().id)
        assertTrue(afterDelete.isEmpty())
    }

    @Test
    fun studioEditor_switchesTabsSavesCustomPresetAndApplies() {
        var appliedFilter: PhotoFilter? = null
        var appliedCustomName: String? = null

        composeRule.setContent {
            PulseGramTheme(darkTheme = true) {
                PhotoFilterEditorScreen(
                    sourceBase64 = tinyPngBase64,
                    preset = ImagePreset.POST_PHOTO,
                    onCancel = {},
                    onApplyFilter = { _, filter, _, _, customName ->
                        appliedFilter = filter
                        appliedCustomName = customName
                    }
                )
            }
        }

        composeRule.onNodeWithTag("photo_filter_editor_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("filter_preset_clarity").performClick()

        // Switch to Adjust tab and verify tools are displayed
        composeRule.onNodeWithTag("studio_tab_adjust").performClick()
        composeRule.onNodeWithTag("photo_adjust_tool_strip").assertIsDisplayed()
        composeRule.onNodeWithTag("adjust_tool_warmth").performClick()
        composeRule.onNodeWithTag("adjust_value_slider").assertIsDisplayed()

        // Save current look as a custom filter preset
        composeRule.onNodeWithTag("save_custom_filter_button").performClick()
        composeRule.onNodeWithTag("save_custom_filter_name_input").performTextClearance()
        composeRule.onNodeWithTag("save_custom_filter_name_input").performTextInput("Golden Film")
        composeRule.onNodeWithTag("confirm_save_custom_filter_button").performClick()

        composeRule.onNodeWithTag("apply_photo_filter_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) { appliedFilter != null }

        assertEquals(PhotoFilter.CLARITY, appliedFilter)
        assertEquals("Golden Film", appliedCustomName)
    }

    @Test
    fun createStatusModal_showsQuickFilterStripAndOpensStoryStudio() {
        composeRule.setContent {
            PulseGramTheme(darkTheme = true) {
                CreateStatusModal(
                    initialPhotoBase64 = tinyPngBase64,
                    onDismiss = {},
                    onPublish = { _, _, _, _, _, _, _, _ -> }
                )
            }
        }

        composeRule.onNodeWithTag("create_story_quick_filter_strip").assertIsDisplayed()
        composeRule.onNodeWithTag("create_story_filter_juno").performClick()
        composeRule.onNodeWithTag("story_active_filter_badge").assertIsDisplayed()
        composeRule.onNode(
            androidx.compose.ui.test.hasText("Juno") and
                androidx.compose.ui.test.hasAnyAncestor(androidx.compose.ui.test.hasTestTag("story_active_filter_badge")),
            useUnmergedTree = true
        ).assertIsDisplayed()

        composeRule.onNodeWithTag("story_open_studio_button").performClick()
        composeRule.onNodeWithTag("photo_filter_editor_screen").assertIsDisplayed()
        composeRule.onNodeWithText("Story Filters").assertIsDisplayed()
    }

    @Test
    fun createPostSheet_showsQuickFilterStripAndOpensPhotoStudio() {
        composeRule.setContent {
            PulseGramTheme(darkTheme = true) {
                CreatePostSheet(
                    initialPhotoBase64 = tinyPngBase64,
                    onDismiss = {},
                    onPublish = { _, _, _, _ -> }
                )
            }
        }

        composeRule.onNodeWithTag("create_post_quick_filter_strip").assertIsDisplayed()
        composeRule.onNodeWithTag("create_post_quick_filter_strip")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("create_post_filter_sunset"))
        composeRule.onNodeWithTag("create_post_filter_sunset").performClick()
        composeRule.onNodeWithTag("post_active_filter_badge").assertIsDisplayed()
        composeRule.onNode(
            androidx.compose.ui.test.hasText("Sunset") and
                androidx.compose.ui.test.hasAnyAncestor(androidx.compose.ui.test.hasTestTag("post_active_filter_badge")),
            useUnmergedTree = true
        ).assertIsDisplayed()

        composeRule.onNodeWithTag("create_post_quick_filter_strip")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("create_post_open_studio_tile"))
        composeRule.onNodeWithTag("create_post_open_studio_tile").performClick()
        composeRule.onNodeWithTag("photo_filter_editor_screen").assertIsDisplayed()
        composeRule.onNodeWithText("Photo Studio").assertIsDisplayed()
    }
}
