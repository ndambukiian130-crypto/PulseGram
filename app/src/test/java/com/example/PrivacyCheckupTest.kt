package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.data.AudiencePrivacy
import com.example.data.OnlinePrivacy
import com.example.data.PrivacyCheckupSettings
import com.example.data.PrivacyVisibilityResolver
import com.example.data.PublicProfile
import com.example.ui.screens.PrivacyCheckupScreen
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
class PrivacyCheckupTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun samplePeer(
        lastSeen: String = "everyone",
        online: String = "everyone",
        photo: String = "everyone",
        about: String = "everyone",
        isOnline: Boolean = true,
        ghostMode: Boolean = false
    ) = PublicProfile(
        userId = "peer_1",
        displayName = "Alex Rivera",
        username = "alexr",
        about = "Building cool things",
        avatarBase64 = "aW1hZ2U=",
        ghostMode = ghostMode,
        online = isOnline,
        lastSeenLabel = "Last seen today at 14:20",
        lastSeenVisibility = lastSeen,
        onlineVisibility = online,
        profilePhotoVisibility = photo,
        aboutVisibility = about
    )

    @Test
    fun resolver_enforcesFollowersAndNobodyForPersonalInfo() {
        val followersOnly = samplePeer(
            lastSeen = "followers",
            online = "same_as_last_seen",
            photo = "followers",
            about = "nobody"
        )

        // Stranger (does not follow peer_1)
        assertFalse(PrivacyVisibilityResolver.canSeeLastSeen(followersOnly, "me", emptySet(), false))
        assertFalse(PrivacyVisibilityResolver.shouldShowOnlineDot(followersOnly, "me", emptySet(), false))
        assertEquals("", PrivacyVisibilityResolver.visibleAvatarBase64(followersOnly, "me", emptySet()))
        assertEquals("", PrivacyVisibilityResolver.visibleAbout(followersOnly, "me", emptySet()))
        assertEquals(
            "End-to-end encrypted",
            PrivacyVisibilityResolver.visiblePresenceSubtitle(followersOnly, "me", emptySet(), false)
        )

        // Follower (follows peer_1)
        assertTrue(PrivacyVisibilityResolver.canSeeLastSeen(followersOnly, "me", setOf("peer_1"), false))
        assertTrue(PrivacyVisibilityResolver.shouldShowOnlineDot(followersOnly, "me", setOf("peer_1"), false))
        assertEquals("aW1hZ2U=", PrivacyVisibilityResolver.visibleAvatarBase64(followersOnly, "me", setOf("peer_1")))
        assertEquals("", PrivacyVisibilityResolver.visibleAbout(followersOnly, "me", setOf("peer_1")))
        assertEquals(
            "Online",
            PrivacyVisibilityResolver.visiblePresenceSubtitle(followersOnly, "me", setOf("peer_1"), false)
        )

        // Self always sees own info
        assertEquals("Building cool things", PrivacyVisibilityResolver.visibleAbout(followersOnly, "peer_1", emptySet()))
    }

    @Test
    fun resolver_onlineEveryoneOverridesLastSeenNobodyUnlessGhostMode() {
        val peer = samplePeer(lastSeen = "nobody", online = "everyone", isOnline = true)

        assertFalse(PrivacyVisibilityResolver.canSeeLastSeen(peer, "me", setOf("peer_1"), false))
        assertTrue(PrivacyVisibilityResolver.shouldShowOnlineDot(peer, "me", setOf("peer_1"), false))
        assertEquals(
            "Online",
            PrivacyVisibilityResolver.visiblePresenceSubtitle(peer, "me", setOf("peer_1"), false)
        )

        // Ghost mode hides presence unconditionally
        assertFalse(PrivacyVisibilityResolver.shouldShowOnlineDot(peer, "me", setOf("peer_1"), true))
        assertEquals(
            "Private mode",
            PrivacyVisibilityResolver.visiblePresenceSubtitle(peer, "me", setOf("peer_1"), true)
        )
    }

    @Test
    fun presets_andLevelLabels_reportAccurateCounts() {
        assertEquals("Open", PrivacyCheckupSettings.OPEN_PRESET.levelLabel)
        assertEquals(0, PrivacyCheckupSettings.OPEN_PRESET.restrictedCount)

        assertEquals("Balanced", PrivacyCheckupSettings.FOLLOWERS_PRESET.levelLabel)
        assertEquals(4, PrivacyCheckupSettings.FOLLOWERS_PRESET.restrictedCount)
        assertEquals(AudiencePrivacy.FOLLOWERS, PrivacyCheckupSettings.FOLLOWERS_PRESET.effectiveOnlineAudience)

        assertEquals("Strict", PrivacyCheckupSettings.STRICT_PRESET.levelLabel)
        assertEquals(AudiencePrivacy.NOBODY, PrivacyCheckupSettings.STRICT_PRESET.effectiveOnlineAudience)
    }

    @Test
    fun privacyCheckupScreen_updatesPresetsAndIndividualPickers() {
        var latest = PrivacyCheckupSettings.OPEN_PRESET
        var ghostState = false

        composeTestRule.setContent {
            var current by remember { mutableStateOf(PrivacyCheckupSettings.OPEN_PRESET) }
            var ghost by remember { mutableStateOf(false) }
            PulseGramTheme {
                PrivacyCheckupScreen(
                    settings = current,
                    ghostModeEnabled = ghost,
                    blockedUsersCount = 2,
                    onBack = {},
                    onUpdateSettings = {
                        current = it
                        latest = it
                    },
                    onToggleGhostMode = {
                        ghost = it
                        ghostState = it
                    }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("privacy_checkup_level_label")
            .assertIsDisplayed()
            .assertTextEquals("Open")

        // Apply Strict preset
        composeTestRule.onNodeWithTag("privacy_preset_strict").performClick()
        composeTestRule.waitForIdle()
        assertEquals(PrivacyCheckupSettings.STRICT_PRESET, latest)
        composeTestRule.onNodeWithTag("privacy_checkup_summary_card").assertIsDisplayed()

        // Change Last seen to My Followers via picker sheet
        composeTestRule.onNodeWithTag("privacy_row_last_seen").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("privacy_option_last_seen_followers").performClick()
        composeTestRule.waitForIdle()
        assertEquals(AudiencePrivacy.FOLLOWERS, latest.lastSeenVisibility)

        // Change Online to Everyone via picker sheet
        composeTestRule.onNodeWithTag("privacy_row_online").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("privacy_option_online_everyone").performClick()
        composeTestRule.waitForIdle()
        assertEquals(OnlinePrivacy.EVERYONE, latest.onlineVisibility)

        // Change About to My Followers via picker sheet
        composeTestRule.onNodeWithTag("privacy_row_about").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("privacy_option_about_followers").performClick()
        composeTestRule.waitForIdle()
        assertEquals(AudiencePrivacy.FOLLOWERS, latest.aboutVisibility)

        // Toggle Ghost mode switch
        composeTestRule.onNodeWithTag("privacy_checkup_ghost_switch")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        assertTrue(ghostState)
    }
}
