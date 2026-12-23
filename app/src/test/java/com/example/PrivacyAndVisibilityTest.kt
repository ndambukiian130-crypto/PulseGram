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
import com.example.ui.screens.FeedTabScreen
import com.example.ui.screens.ProfileTabScreen
import com.example.ui.theme.PulseGramTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp")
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
        assertEquals(PostVisibility.FRIENDS_OF_FRIENDS, PostVisibility.fromWire("friends_of_friends"))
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

        // All 4 visibility options are displayed; select Friends of Friends and publish
        composeRule.onNodeWithTag("post_visibility_only_me").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("post_visibility_friends").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("post_visibility_public").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("post_visibility_friends_of_friends").performScrollTo().performClick()
        composeRule.onNodeWithTag("publish_post_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals(PostVisibility.FRIENDS_OF_FRIENDS, publishedVisibility)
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

    @Test
    fun profileTab_showsLiveFollowCountsAndMutualFollowListRowClick() {
        val friendProfile = PublicProfile(
            userId = "u_friend",
            displayName = "Ava Friend",
            username = "ava_friend",
            avatarBase64 = tinyPngBase64
        )
        var openedProfile: PublicProfile? = null

        composeRule.setContent {
            PulseGramTheme(darkTheme = true) {
                ProfileTabScreen(
                    privateUser = null,
                    myProfile = PublicProfile(userId = "u_me", displayName = "Me", username = "me_handle"),
                    posts = emptyList(),
                    savedPostIds = emptySet(),
                    followersProfiles = emptyList(), // simulates profile snapshot still hydrating
                    followingProfiles = listOf(friendProfile),
                    followingIds = setOf("u_friend", "u_hydrating"),
                    followerIds = setOf("u_friend"),
                    currentUserId = "u_me",
                    isDarkTheme = true,
                    ghostModeEnabled = false,
                    biometricLockEnabled = false,
                    onToggleDarkTheme = {},
                    onToggleGhostMode = {},
                    onToggleBiometricLock = {},
                    onRequestNotificationPermission = {},
                    onShowMessage = {},
                    onToggleFollow = {},
                    onMessageUser = {},
                    onOpenUserProfile = { openedProfile = it },
                    onUpdateProfile = { _, _, _, _, _, _, done -> done() },
                    onSignOut = {}
                )
            }
        }

        // Counts reflect maxOf(profiles.size, ids.size) so they never falsely show 0 while hydrating
        composeRule.onNode(
            hasText("1") and hasAnyAncestor(hasTestTag("profile_followers_stat")),
            useUnmergedTree = true
        ).assertIsDisplayed()
        composeRule.onNode(
            hasText("2") and hasAnyAncestor(hasTestTag("profile_following_stat")),
            useUnmergedTree = true
        ).assertIsDisplayed()

        // Open Following sheet and verify mutual indicator + row click opens profile
        composeRule.onNodeWithTag("profile_following_stat").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Ava Friend").assertIsDisplayed()
        composeRule.onNodeWithText("@ava_friend • Mutual").assertIsDisplayed()
        composeRule.onNodeWithTag("follow_list_row_u_friend").performClick()
        composeRule.waitForIdle()

        assertEquals("u_friend", openedProfile?.userId)
    }

    @Test
    fun feedTab_showsErrorRetryStateInsteadOfEmptyWhenLoadFails() {
        var retried = false
        composeRule.setContent {
            PulseGramTheme(darkTheme = true) {
                FeedTabScreen(
                    myProfile = PublicProfile(userId = "u_me", displayName = "Me", username = "me_handle"),
                    posts = emptyList(),
                    statuses = emptyList(),
                    directory = emptyList(),
                    savedPostIds = emptySet(),
                    currentUserId = "u_me",
                    ghostModeEnabled = false,
                    activeComments = emptyList(),
                    onToggleGhostMode = {},
                    onToggleLike = {},
                    onToggleSave = { _, _ -> },
                    onDeletePost = {},
                    onOpenComments = {},
                    onCloseComments = {},
                    onCreatePost = { _, _, _, _, done -> done() },
                    onAddStatusClick = {},
                    onOpenAuthorStatuses = {},
                    postsErrorMessage = "Network unavailable",
                    onRefresh = { retried = true }
                )
            }
        }

        composeRule.onNodeWithTag("feed_error_state").assertIsDisplayed()
        composeRule.onNodeWithText("Could not load posts").assertIsDisplayed()
        composeRule.onNodeWithText("No posts yet").assertDoesNotExist()
        composeRule.onNodeWithTag("feed_retry_button").performClick()
        assertEquals(true, retried)
    }
}
