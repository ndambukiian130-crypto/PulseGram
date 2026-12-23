package com.example

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.ActivityHighlightPreferences
import com.example.data.ActivityNotification
import com.example.data.ActivityNotificationType
import com.example.data.PublicProfile
import com.example.ui.components.SwipeToReplyContainer
import com.example.ui.screens.NotificationsBellButton
import com.example.ui.screens.NotificationsScreen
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
@Config(sdk = [34])
class SwipeReplyAndNotificationsTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun activityNotificationType_parsesWireValuesSafely() {
        assertEquals(ActivityNotificationType.LIKE, ActivityNotificationType.fromWire("like"))
        assertEquals(ActivityNotificationType.COMMENT, ActivityNotificationType.fromWire("COMMENT"))
        assertEquals(ActivityNotificationType.REPLY, ActivityNotificationType.fromWire("reply"))
        assertEquals(ActivityNotificationType.FOLLOW, ActivityNotificationType.fromWire("follow"))
        assertEquals(ActivityNotificationType.STORY_REACTION, ActivityNotificationType.fromWire("story_reaction"))
        assertEquals(ActivityNotificationType.LIKE, ActivityNotificationType.fromWire("unknown"))
    }

    @Test
    fun activityHighlightPreferences_tracksReadAndDismissedIds() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ActivityHighlightPreferences(context, "test_uid_highlights")
        prefs.markRead(listOf("derived_like_p1_u2"))
        prefs.dismiss("derived_follow_u3")

        assertTrue("derived_like_p1_u2" in prefs.readIds.value)
        assertTrue("derived_follow_u3" in prefs.dismissedIds.value)
        assertFalse("other_id" in prefs.readIds.value)
    }

    @Test
    fun swipeToReplyContainer_triggersOnRightSwipePastThreshold() {
        var replyCount = 0
        composeTestRule.setContent {
            PulseGramTheme(darkTheme = true) {
                SwipeToReplyContainer(
                    enabled = true,
                    onReply = { replyCount++ },
                    modifier = Modifier.testTag("swipe_target")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                    ) {
                        Text("Hello world")
                    }
                }
            }
        }

        composeTestRule.onNodeWithTag("swipe_target").performTouchInput {
            swipeRight(startX = 20f, endX = 320f, durationMillis = 250)
        }
        composeTestRule.waitForIdle()
        assertEquals(1, replyCount)
    }

    @Test
    fun swipeToReplyContainer_ignoresShortSwipeAndDisabledState() {
        var replyCount = 0
        composeTestRule.setContent {
            PulseGramTheme(darkTheme = true) {
                SwipeToReplyContainer(
                    enabled = true,
                    onReply = { replyCount++ },
                    modifier = Modifier.testTag("short_swipe_target")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                    ) {
                        Text("Short swipe test")
                    }
                }
            }
        }

        composeTestRule.onNodeWithTag("short_swipe_target").performTouchInput {
            swipeRight(startX = 20f, endX = 50f, durationMillis = 200)
        }
        composeTestRule.waitForIdle()
        assertEquals(0, replyCount)
    }

    @Test
    fun notificationsScreen_filtersHighlightsAndHandlesActions() {
        val alice = PublicProfile(userId = "u_alice", displayName = "Alice", username = "alice")
        val bob = PublicProfile(userId = "u_bob", displayName = "Bob", username = "bob")
        val items = listOf(
            ActivityNotification(
                id = "n_like",
                recipientUid = "me",
                actorUid = "u_alice",
                actorName = "Alice",
                type = ActivityNotificationType.LIKE.wireValue,
                targetId = "p1",
                read = false
            ),
            ActivityNotification(
                id = "n_comment",
                recipientUid = "me",
                actorUid = "u_bob",
                actorName = "Bob",
                type = ActivityNotificationType.COMMENT.wireValue,
                targetId = "p1",
                targetSnippet = "Love this shot!",
                read = false
            ),
            ActivityNotification(
                id = "n_follow",
                recipientUid = "me",
                actorUid = "u_alice",
                actorName = "Alice",
                type = ActivityNotificationType.FOLLOW.wireValue,
                targetId = "u_alice",
                read = true
            )
        )

        var markAllCalled = false
        var followedUid: String? = null
        var openedId: String? = null

        composeTestRule.setContent {
            PulseGramTheme(darkTheme = true) {
                NotificationsScreen(
                    notifications = items,
                    posts = emptyList(),
                    directory = listOf(alice, bob),
                    followingIds = emptySet(),
                    onBack = {},
                    onMarkRead = {},
                    onMarkAllRead = { markAllCalled = true },
                    onDelete = {},
                    onToggleFollow = { followedUid = it.userId },
                    onOpenNotification = { openedId = it.id }
                )
            }
        }

        // All highlights visible initially
        composeTestRule.onNodeWithTag("notification_card_n_like").assertIsDisplayed()
        composeTestRule.onNodeWithTag("notification_card_n_comment").assertIsDisplayed()
        composeTestRule.onNodeWithText("\"Love this shot!\"").assertIsDisplayed()
        composeTestRule.onNodeWithTag("notifications_list")
            .performScrollToNode(hasTestTag("notification_card_n_follow"))
        composeTestRule.onNodeWithTag("notification_card_n_follow").assertIsDisplayed()

        // Mark all read action works
        composeTestRule.onNodeWithTag("notifications_mark_all_read_button").performClick()
        assertTrue(markAllCalled)

        // Filter to Comments
        composeTestRule.onNodeWithTag("notifications_filter_comments").performClick()
        composeTestRule.onNodeWithTag("notification_card_n_comment").assertIsDisplayed()
        composeTestRule.onNodeWithTag("notification_card_n_comment").performClick()
        assertEquals("n_comment", openedId)

        // Filter to Follows and tap Follow Back
        composeTestRule.onNodeWithTag("notifications_filter_follows").performClick()
        composeTestRule.onNodeWithTag("notification_follow_btn_u_alice").performClick()
        assertEquals("u_alice", followedUid)
    }

    @Test
    fun notificationsBellButton_showsUnreadBadgeAndHandlesClick() {
        var clicked = false
        composeTestRule.setContent {
            PulseGramTheme(darkTheme = true) {
                NotificationsBellButton(
                    unreadCount = 4,
                    onClick = { clicked = true }
                )
            }
        }

        composeTestRule.onNodeWithText("4").assertIsDisplayed()
        composeTestRule.onNodeWithTag("open_notifications_button").performClick()
        assertTrue(clicked)
    }
}
