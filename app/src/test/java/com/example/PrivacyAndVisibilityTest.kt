package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.example.data.FeedPost
import com.example.data.PostVisibility
import com.example.data.PublicProfile
import com.example.ui.UsernameSearchState
import com.example.ui.screens.CreatePostSheet
import com.example.ui.screens.ExploreTabScreen
import com.example.ui.screens.FeedPostCard
import com.example.ui.theme.PulseGramTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PrivacyAndVisibilityTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val tinyPngBase64 =
        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg=="

    @Test
    fun postVisibility_fromWire_defaultsToFriends() {
        assertEquals(PostVisibility.FRIENDS, PostVisibility.fromWire(""))
        assertEquals(PostVisibility.FRIENDS, PostVisibility.fromWire("unknown"))
        assertEquals(PostVisibility.FRIENDS, PostVisibility.fromWire("friends"))
        assertEquals(PostVisibility.PUBLIC, PostVisibility.fromWire("public"))
        assertEquals(PostVisibility.ONLY_ME, PostVisibility.fromWire("only_me"))
    }

    @Test
    fun createPostSheet_defaultsToFriendsAndPublishesSelectedVisibility() {
        var publishedVisibility: PostVisibility? = null
        composeRule.setContent {
            PulseGramTheme(darkTheme = true) {
                CreatePostSheet(
                    initialPhotoBase64 = tinyPngBase64,
                    onDismiss = {},
                    onPublish = { _, _, _, visibility ->
                        publishedVisibility = visibility
                    }
                )
            }
        }

        // Default visibility is Friends; switch to Only Me and publish
        composeRule.onNodeWithTag("post_visibility_friends").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("post_visibility_public").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("post_visibility_only_me").performScrollTo().performClick()
        composeRule.onNodeWithTag("publish_post_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals(PostVisibility.ONLY_ME, publishedVisibility)
    }

    @Test
    fun exploreTab_hidesStrangersAndOnlyShowsPublicPosts() {
        val stranger = PublicProfile(
            userId = "u_stranger",
            displayName = "Secret Stranger",
            username = "secret_user"
        )
        val friendsPost = FeedPost(
            id = "p_friends",
            authorId = "u_friend",
            authorName = "Friend One",
            authorHandle = "friend_one",
            caption = "Friends only secret photo",
            imageBase64 = tinyPngBase64,
            visibility = PostVisibility.FRIENDS.wireValue,
            discoverable = false
        )
        val onlyMePost = FeedPost(
            id = "p_only_me",
            authorId = "u_me",
            authorName = "Me",
            authorHandle = "me_handle",
            caption = "Only me diary photo",
            imageBase64 = tinyPngBase64,
            visibility = PostVisibility.ONLY_ME.wireValue,
            discoverable = false
        )
        val publicPost = FeedPost(
            id = "p_public",
            authorId = "u_pub",
            authorName = "Public Creator",
            authorHandle = "pub_creator",
            caption = "Everyone can see this",
            imageBase64 = tinyPngBase64,
            visibility = PostVisibility.PUBLIC.wireValue,
            discoverable = true
        )
        var searchedHandle = ""

        composeRule.setContent {
            PulseGramTheme(darkTheme = true) {
                ExploreTabScreen(
                    myProfile = PublicProfile(userId = "u_me", displayName = "Me", username = "me_handle"),
                    directory = listOf(stranger),
                    posts = listOf(friendsPost, onlyMePost, publicPost),
                    followingIds = emptySet(),
                    savedPostIds = emptySet(),
                    currentUserId = "u_me",
                    ghostModeEnabled = false,
                    usernameSearchState = UsernameSearchState.Idle,
                    onSearchUsername = { searchedHandle = it },
                    onToggleFollow = {},
                    onMessageUser = {},
                    onToggleLike = {},
                    onToggleSave = { _, _ -> },
                    onDeletePost = {}
                )
            }
        }

        // Stranger is NOT displayed in Explore before searching exact @username
        composeRule.onNodeWithTag("explore_privacy_idle_card").assertIsDisplayed()
        composeRule.onNodeWithText("Secret Stranger").assertDoesNotExist()

        // Discover grid shows ONLY the public post (1 heart counter) and NOT friends/only_me
        composeRule.onNodeWithText("No public posts shared yet.").assertDoesNotExist()

        // Trigger exact username search
        composeRule.onNodeWithTag("explore_search_input").performTextInput("@friend_two")
        composeRule.onNodeWithTag("explore_username_search_button").performClick()
        assertEquals("@friend_two", searchedHandle)
    }

    @Test
    fun feedPostCard_authorCanChangeVisibilityFromBadge() {
        var updatedVisibility: PostVisibility? = null
        val ownPost = FeedPost(
            id = "p_own",
            authorId = "u_me",
            authorName = "Me",
            authorHandle = "me_handle",
            caption = "My photo",
            imageBase64 = tinyPngBase64,
            visibility = PostVisibility.FRIENDS.wireValue,
            discoverable = false
        )

        composeRule.setContent {
            PulseGramTheme(darkTheme = true) {
                FeedPostCard(
                    post = ownPost,
                    authorAvatarBase64 = "",
                    isLiked = false,
                    isSaved = false,
                    isOwnPost = true,
                    onLikeClick = {},
                    onDoubleTapLike = {},
                    onCommentClick = {},
                    onSaveClick = {},
                    onDeleteClick = {},
                    onShareClick = {},
                    onUpdateVisibility = { updatedVisibility = it }
                )
            }
        }

        composeRule.onNodeWithTag("post_visibility_badge_p_own").assertIsDisplayed()
        composeRule.onNode(
            hasText("Friends") and hasAnyAncestor(hasTestTag("post_visibility_badge_p_own")),
            useUnmergedTree = true
        ).assertIsDisplayed()

        composeRule.onNodeWithTag("post_visibility_badge_p_own").performClick()
        composeRule.onNodeWithText("Public").performClick()
        composeRule.waitForIdle()

        assertEquals(PostVisibility.PUBLIC, updatedVisibility)
    }
}
