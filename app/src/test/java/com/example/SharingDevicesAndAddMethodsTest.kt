package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.example.data.AddMeSettings
import com.example.data.DeviceSession
import com.example.data.ProfileLinkHelper
import com.example.ui.components.ProfileShareQrSheet
import com.example.ui.screens.AddMethodsSettingsScreen
import com.example.ui.screens.ManageDevicesScreen
import com.example.ui.theme.PulseGramTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp")
class SharingDevicesAndAddMethodsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun extractUsernameFromLink_parsesSupportedFormatsAndRejectsInvalid() {
        assertEquals("alex.dev", ProfileLinkHelper.extractUsernameFromLink("pulsegram://u/Alex.Dev"))
        assertEquals("maya_99", ProfileLinkHelper.extractUsernameFromLink("https://pulsegram.app/u/maya_99?ref=qr"))
        assertEquals("maya_99", ProfileLinkHelper.extractUsernameFromLink("pulsegram.app/u/maya_99"))
        assertEquals("sam_k", ProfileLinkHelper.extractUsernameFromLink("@sam_k"))
        assertNull(ProfileLinkHelper.extractUsernameFromLink("https://evil.example.com/u/alex"))
        assertNull(ProfileLinkHelper.extractUsernameFromLink("a"))
        assertNull(ProfileLinkHelper.extractUsernameFromLink("   "))
    }

    @Test
    fun generateAndDecodeQrBitmap_roundTripsProfileDeepLink() {
        val payload = ProfileLinkHelper.buildQrPayload("pulse_tester")
        assertEquals("pulsegram://u/pulse_tester", payload)
        val bitmap = ProfileLinkHelper.generateQrBitmap(payload, sizePx = 320)
        assertNotNull(bitmap)
        val decoded = ProfileLinkHelper.decodeQrFromBitmap(bitmap!!)
        assertEquals(payload, decoded)
        assertEquals("pulse_tester", ProfileLinkHelper.extractUsernameFromLink(decoded))
        bitmap.recycle()
    }

    @Test
    fun manageDevicesScreen_showsCurrentBadgeAndConfirmsRemoval() {
        var removedId: String? = null
        val devices = listOf(
            DeviceSession(
                id = "dev_current",
                deviceId = "dev_current",
                deviceName = "Google Pixel 9",
                osVersion = "Android 15",
                appVersion = "25.0",
                platform = "android"
            ),
            DeviceSession(
                id = "dev_other",
                deviceId = "dev_other",
                deviceName = "Samsung Galaxy S24",
                osVersion = "Android 14",
                appVersion = "24.8",
                platform = "android"
            )
        )

        composeRule.setContent {
            PulseGramTheme(darkTheme = false) {
                ManageDevicesScreen(
                    devices = devices,
                    currentDeviceId = "dev_current",
                    onBack = {},
                    onRemoveDevice = { removedId = it }
                )
            }
        }

        composeRule.onNodeWithText("This device").assertIsDisplayed()
        composeRule.onNodeWithText("Samsung Galaxy S24").assertIsDisplayed()
        composeRule.onNodeWithTag("remove_device_button_dev_other").performClick()
        composeRule.onNodeWithTag("confirm_remove_device_button").performClick()
        assertEquals("dev_other", removedId)
    }

    @Test
    fun addMethodsSettingsScreen_togglesAllThreeMethods() {
        var updated = AddMeSettings()
        var openedQr = false

        composeRule.setContent {
            PulseGramTheme(darkTheme = false) {
                AddMethodsSettingsScreen(
                    settings = updated,
                    onBack = {},
                    onUpdateSettings = { updated = it },
                    onOpenMyQrCode = { openedQr = true }
                )
            }
        }

        composeRule.onNodeWithTag("add_methods_summary_label")
            .assertTextEquals("3 of 3 adding methods enabled")

        composeRule.onNodeWithTag("add_method_email_switch").performClick()
        assertEquals(false, updated.allowByEmail)

        composeRule.onNodeWithTag("add_method_qr_switch").performClick()
        assertEquals(false, updated.allowByQr)

        composeRule.onNodeWithTag("add_method_group_switch").performClick()
        assertEquals(false, updated.allowByGroup)

        composeRule.onNodeWithTag("add_methods_view_qr_button")
            .performScrollTo()
            .performClick()
        assertTrue(openedQr)
    }

    @Test
    fun profileShareQrSheet_showsMyCodeAndOpensPastedProfileLink() {
        var openedLink: Pair<String, Boolean>? = null

        composeRule.setContent {
            PulseGramTheme(darkTheme = false) {
                ProfileShareQrSheet(
                    displayName = "Taylor Reed",
                    username = "taylor_r",
                    allowAddByQr = true,
                    initialTab = 0,
                    onDismiss = {},
                    onOpenProfileByLink = { raw, viaQr -> openedLink = raw to viaQr }
                )
            }
        }

        composeRule.onNodeWithTag("profile_qr_bitmap").assertIsDisplayed()
        composeRule.onNodeWithTag("share_profile_link_text")
            .assertTextEquals("pulsegram://u/taylor_r")

        composeRule.onNodeWithTag("share_qr_tab_scan").performClick()
        composeRule.onNodeWithTag("share_qr_link_input")
            .performScrollTo()
            .performTextInput("pulsegram://u/jordan_lee")
        composeRule.onNodeWithTag("share_qr_open_profile_button")
            .performScrollTo()
            .performClick()

        assertEquals("pulsegram://u/jordan_lee" to true, openedLink)
    }
}
