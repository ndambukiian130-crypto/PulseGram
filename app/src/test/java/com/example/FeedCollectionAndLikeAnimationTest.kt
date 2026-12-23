package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import com.example.data.FeedPost
import com.example.data.PostComment
import com.example.data.PublicProfile
import com.example.ui.screens.FeedPostCard
import com.example.ui.screens.FeedTabScreen
import com.example.ui.theme.PulseGramTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp")
class FeedCollectionAndLikeAnimationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun bookmarkingFeedPost_savesToPrivateCollectionTab() {
        val samplePost = FeedPost(
            id = "post1",
            authorId = "u_other",
            authorName = "Maya Lin",
            authorHandle = "maya_l",
            caption = "Evening harbor lights #travel",
            likesCount = 3L,
            likedByUids = listOf("u_a", "u_b", "u_c")
        )
        var savedIds by mutableStateOf(emptySet<String>())

        composeRule.setContent {
            PulseGramTheme(darkTheme = true) {
                FeedTabScreen(
                    myProfile = PublicProfile(userId = "u_me", displayName = "Me", username = "me"),
                    posts = listOf(samplePost),
                    statuses = emptyList(),
                    directory = emptyList(),
                    savedPostIds = savedIds,
                    savedPosts = listOf(samplePost).filter { it.id in savedIds },
                    currentUserId = "u_me",
                    ghostModeEnabled = false,
                    activeComments = emptyList(),
                    onToggleGhostMode = {},
                    onToggleLike = {},
                    onToggleSave = { post, currentlySaved ->
                        savedIds = if (currentlySaved) savedIds - post.id else savedIds + post.id
                    },
                    onDeletePost = {},
                    onOpenComments = {},
                    onCloseComments = {},
                    onCreatePost = { _, _, _, _, onDone -> onDone() },
                    onAddStatusClick = {},
                    onOpenAuthorStatuses = {},
                    onRefresh = {}
                )
            }
        }

        // Scroll to and bookmark the post on the main photo feed
        composeRule.onNodeWithTag("bookmark_post_post1").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(setOf("post1"), savedIds)

        // Switch to Private Collection tab
        composeRule.onNodeWithTag("feed_subtab_private").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("private_saved_collection_body").assertIsDisplayed()
        composeRule.onNodeWithText("Private — visible only to you • 1 saved post").assertIsDisplayed()
        composeRule.onNodeWithTag("saved_grid_item_post1").assertIsDisplayed()

        // Removing bookmark updates collection cleanly
        composeRule.onNodeWithTag("unbookmark_grid_post1").performClick()
        composeRule.waitForIdle()
        assertTrue(savedIds.isEmpty())
    }

    @Test
    fun doubleTapFeedPhoto_spawnsHeartBurstAndLikesOnce() {
        val samplePost = FeedPost(
            id = "post_heart",
            authorId = "u_other",
            authorName = "Leo Park",
            authorHandle = "leo_p",
            caption = "Street coffee #daily",
            likesCount = 1L,
            likedByUids = listOf("u_other")
        )
        var likeToggleCount = 0
        var postState by mutableStateOf(samplePost)

        composeRule.mainClock.autoAdvance = false

        composeRule.setContent {
            PulseGramTheme(darkTheme = true) {
                val isLiked = "u_me" in postState.likedByUids
                FeedPostCard(
                    post = postState,
                    authorAvatarBase64 = "",
                    isLiked = isLiked,
                    isSaved = false,
                    isOwnPost = false,
                    onLikeClick = {},
                    onDoubleTapLike = {
                        if (!isLiked) {
                            likeToggleCount++
                            val nextUids = (postState.likedByUids + "u_me").distinct()
                            postState = postState.copy(likedByUids = nextUids, likesCount = nextUids.size.toLong())
                        }
                    },
                    onCommentClick = {},
                    onSaveClick = {},
                    onDeleteClick = {},
                    onShareClick = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("feed_post_photo_post_heart").performTouchInput {
            down(center)
            advanceEventTime(16L)
            up()
            advanceEventTime(120L)
            down(center)
            advanceEventTime(16L)
            up()
        }
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(80L)
        composeRule.waitForIdle()
        assertEquals(1, likeToggleCount)
        assertTrue(
            "Expected double-tap heart burst overlay to appear",
            composeRule.onAllNodesWithTag("double_tap_heart_burst", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        )

        // Second double-tap when already liked replays animation without unliking
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.onNodeWithTag("feed_post_photo_post_heart").performTouchInput {
            down(center)
            advanceEventTime(16L)
            up()
            advanceEventTime(120L)
            down(center)
            advanceEventTime(16L)
            up()
        }
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(80L)
        composeRule.waitForIdle()
        assertEquals(1, likeToggleCount)
        assertTrue(
            "Expected double-tap heart burst overlay to still be active",
            composeRule.onAllNodesWithTag("double_tap_heart_burst", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        )

        // Advance past animation lifecycle (e.g. 2.5s) and confirm cleanup
        composeRule.mainClock.advanceTimeBy(2500L)
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.waitForIdle()
        assertTrue(
            composeRule.onAllNodesWithTag("double_tap_heart_burst", useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty()
        )
    }

    @Test
    fun feedPost_opensCommentSheetAndSubmitsQuickEmoji() {
        val samplePost = FeedPost(
            id = "post_comments",
            authorId = "u_other",
            authorName = "Maya Lin",
            authorHandle = "maya_l",
            caption = "Golden hour rooftop #sunset",
            likesCount = 2L,
            likedByUids = listOf("u_me", "u_other"),
            commentsCount = 2L
        )
        val comments = listOf(
            PostComment(
                id = "c1",
                postId = "post_comments",
                authorId = "u_other",
                authorName = "Maya Lin",
                authorHandle = "maya_l",
                text = "Love this lighting!"
            ),
            PostComment(
                id = "c2",
                postId = "post_comments",
                authorId = "u_friend",
                authorName = "Sam",
                authorHandle = "sam_k",
                text = "Where was this taken?"
            )
        )
        var submittedText = ""

        composeRule.setContent {
            PulseGramTheme(darkTheme = true) {
                FeedTabScreen(
                    myProfile = PublicProfile(userId = "u_me", displayName = "Me", username = "me"),
                    posts = listOf(samplePost),
                    statuses = emptyList(),
                    directory = emptyList(),
                    savedPostIds = emptySet(),
                    currentUserId = "u_me",
                    ghostModeEnabled = false,
                    activeComments = comments,
                    onToggleGhostMode = {},
                    onToggleLike = {},
                    onToggleSave = { _, _ -> },
                    onDeletePost = {},
                    onOpenComments = {},
                    onCloseComments = {},
                    onSubmitComment = { _, text, _, _, _, onDone ->
                        submittedText = text
                        onDone()
                    },
                    onCreatePost = { _, _, _, _, onDone -> onDone() },
                    onAddStatusClick = {},
                    onOpenAuthorStatuses = {},
                    onRefresh = {}
                )
            }
        }

        // Verify Instagram-style likes summary and clickable comments prompt
        composeRule.onNodeWithTag("likes_summary_post_post_comments").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Liked by you and 1 other").assertIsDisplayed()
        composeRule.onNodeWithTag("view_comments_post_post_comments").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("View all 2 comments").assertIsDisplayed()

        // Open comment sheet from the prompt
        composeRule.onNodeWithTag("view_comments_post_post_comments").performClick()
        composeRule.waitForIdle()

        // Verify caption preview and quick emoji bar are rendered
        composeRule.onNodeWithTag("comment_sheet_caption_preview").assertIsDisplayed()
        composeRule.onNodeWithTag("comment_quick_emoji_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("comment_quick_emoji_🔥").performClick()
        composeRule.waitForIdle()

        // Submit emoji comment
        composeRule.onNodeWithTag("submit_comment_button").performClick()
        composeRule.waitForIdle()
        assertEquals("🔥", submittedText)
    }
}
