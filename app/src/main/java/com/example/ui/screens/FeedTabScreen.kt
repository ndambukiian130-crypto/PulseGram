package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.CustomPhotoFilterStore
import com.example.data.FeedPost
import com.example.data.HashtagDiscovery
import com.example.data.ImagePreset
import com.example.data.ImageUtils
import com.example.data.PhotoAdjustments
import com.example.data.PhotoFilter
import com.example.data.PostComment
import com.example.data.PostVisibility
import com.example.data.PublicProfile
import com.example.data.StatusStory
import com.example.data.buildCombinedColorMatrix
import com.example.data.buildCombinedComposeColorFilter
import com.example.data.formatFilterBadgeLabel
import com.example.data.hasActivePhotoEdits
import com.example.ui.components.ActiveFilterBadgePill
import com.example.ui.components.DoubleTapHeartBurstOverlay
import com.example.ui.components.GhostToggleChip
import com.example.ui.components.HeartBurstEvent
import com.example.ui.components.PhotoVignetteOverlay
import com.example.ui.components.PulseAvatar
import com.example.ui.components.PulseMediaImage
import com.example.ui.components.QuickHashtagSuggestionRow
import com.example.ui.components.QuickPhotoFilterStrip
import com.example.ui.components.StatusStrip
import com.example.ui.components.TopicCountMode
import com.example.ui.components.TrendingTopicBar
import com.example.ui.components.buildHashtagAnnotatedString
import com.example.ui.components.formatRelativeTimestamp
import com.example.ui.theme.PulseCoral
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedTabScreen(
    myProfile: PublicProfile?,
    posts: List<FeedPost>,
    statuses: List<StatusStory>,
    directory: List<PublicProfile>,
    savedPostIds: Set<String>,
    savedPosts: List<FeedPost> = emptyList(),
    savedPostTags: Map<String, List<String>> = emptyMap(),
    currentUserId: String,
    ghostModeEnabled: Boolean,
    activeComments: List<PostComment>,
    onToggleGhostMode: (Boolean) -> Unit,
    onToggleLike: (FeedPost) -> Unit,
    onToggleSave: (FeedPost, Boolean) -> Unit,
    onDeletePost: (String) -> Unit,
    onOpenComments: (FeedPost) -> Unit,
    onCloseComments: () -> Unit,
    onSubmitComment: (post: FeedPost, text: String, replyToCommentId: String, replyToAuthorName: String, rootCommentId: String, onDone: () -> Unit) -> Unit = { _, _, _, _, _, _ -> },
    onVoteComment: (post: FeedPost, comment: PostComment, isLike: Boolean) -> Unit = { _, _, _ -> },
    onCreatePost: (caption: String, location: String, imageBase64: String?, visibility: PostVisibility, onDone: () -> Unit) -> Unit,
    onUpdatePostVisibility: (FeedPost, PostVisibility) -> Unit = { _, _ -> },
    onAddStatusClick: () -> Unit,
    onOpenAuthorStatuses: (String) -> Unit,
    onOpenUserProfile: (PublicProfile) -> Unit = {},
    onOpenSavedPost: (FeedPost) -> Unit = {},
    onUpdateSavedPostTags: (postId: String, tags: List<String>) -> Unit = { _, _ -> },
    hasMorePosts: Boolean = false,
    isLoadingMorePosts: Boolean = false,
    onLoadMorePosts: () -> Unit = {},
    unreadActivityCount: Int = 0,
    onOpenNotifications: () -> Unit = {},
    postsErrorMessage: String? = null,
    onRefresh: () -> Unit
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    var showCreatePostSheet by remember { mutableStateOf(false) }
    var showSavedSheet by remember { mutableStateOf(false) }
    var activeCommentPost by remember { mutableStateOf<FeedPost?>(null) }
    var selectedHashtag by rememberSaveable { mutableStateOf<String?>(null) }
    var hashtagQuery by rememberSaveable { mutableStateOf("") }
    val resolvedSavedPosts = remember(savedPosts, posts, savedPostIds) {
        if (savedPosts.isNotEmpty()) savedPosts else posts.filter { it.id in savedPostIds }
    }
    val directoryById = remember(directory, myProfile, currentUserId) {
        buildMap {
            directory.forEach { put(it.userId, it) }
            if (myProfile != null) put(currentUserId, myProfile)
        }
    }

    val trendingTopics = remember(posts, statuses) {
        HashtagDiscovery.computeTrendingTopics(posts = posts, statuses = statuses)
    }
    val suggestedComposerTags = remember(posts, statuses) {
        HashtagDiscovery.suggestedComposerTags(posts = posts, statuses = statuses)
    }
    val hasActiveFilter = !selectedHashtag.isNullOrBlank() || hashtagQuery.isNotBlank()
    val filteredStatuses = remember(statuses, selectedHashtag, hashtagQuery) {
        if (!hasActiveFilter) statuses
        else statuses.filter { HashtagDiscovery.matchesStoryFilter(it, selectedHashtag, hashtagQuery) }
    }
    val filteredPosts = remember(posts, selectedHashtag, hashtagQuery) {
        if (!hasActiveFilter) posts
        else posts.filter { HashtagDiscovery.matchesPostFilter(it, selectedHashtag, hashtagQuery) }
    }

    val shouldPrefetchMorePosts by remember(hasMorePosts, isLoadingMorePosts, filteredPosts.size, hasActiveFilter) {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            hasMorePosts &&
                !isLoadingMorePosts &&
                !hasActiveFilter &&
                filteredPosts.isNotEmpty() &&
                total > 3 &&
                lastVisible >= total - 3
        }
    }
    LaunchedEffect(shouldPrefetchMorePosts) {
        if (shouldPrefetchMorePosts) {
            onLoadMorePosts()
        }
    }

    var activeFeedTab by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(enabled = activeFeedTab == 1) { activeFeedTab = 0 }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            if (activeFeedTab == 0) {
                FloatingActionButton(
                    onClick = { showCreatePostSheet = true },
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary,
                    modifier = Modifier.testTag("create_post_fab")
                ) {
                    Icon(Icons.Filled.AddPhotoAlternate, contentDescription = "Create photo post")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "PulseFeed",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = if (activeFeedTab == 1) {
                            "Private Collection • ${resolvedSavedPosts.size} saved"
                        } else if (hasActiveFilter) {
                            "${filteredPosts.size} of ${posts.size} posts"
                        } else {
                            "${posts.size} ${if (posts.size == 1) "post" else "posts"}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = if (activeFeedTab == 1) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .clickable { activeFeedTab = if (activeFeedTab == 0) 1 else 0 }
                            .testTag("open_saved_collection_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = if (resolvedSavedPosts.isNotEmpty() || activeFeedTab == 1) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                                contentDescription = "Open saved posts collection",
                                tint = if (activeFeedTab == 1) MaterialTheme.colorScheme.onPrimaryContainer
                                else if (resolvedSavedPosts.isNotEmpty()) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "${resolvedSavedPosts.size}",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = if (activeFeedTab == 1) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    NotificationsBellButton(
                        unreadCount = unreadActivityCount,
                        onClick = onOpenNotifications
                    )
                    GhostToggleChip(
                        ghostModeEnabled = ghostModeEnabled,
                        onToggle = onToggleGhostMode
                    )
                }
            }

            TabRow(
                selectedTabIndex = activeFeedTab,
                containerColor = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("feed_tabs_row")
            ) {
                Tab(
                    selected = activeFeedTab == 0,
                    onClick = { activeFeedTab = 0 },
                    text = { Text("Feed") },
                    modifier = Modifier.testTag("feed_subtab_all")
                )
                Tab(
                    selected = activeFeedTab == 1,
                    onClick = { activeFeedTab = 1 },
                    text = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                            Text("Private (${resolvedSavedPosts.size})")
                        }
                    },
                    modifier = Modifier.testTag("feed_subtab_private")
                )
            }

            AnimatedContent(
                targetState = activeFeedTab,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                label = "feed_subtab_content",
                modifier = Modifier.weight(1f)
            ) { tabIndex ->
                if (tabIndex == 0) {
                    var isRefreshing by remember { mutableStateOf(false) }
                    val coroutineScope = rememberCoroutineScope()
                    PullToRefreshBox(
                        isRefreshing = isRefreshing,
                        onRefresh = {
                            coroutineScope.launch {
                                isRefreshing = true
                                onRefresh()
                                delay(600L)
                                isRefreshing = false
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    ) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 88.dp)
                        ) {

            item(key = "feed_status_strip") {
                StatusStrip(
                    myName = myProfile?.displayName ?: "You",
                    myAvatarBase64 = myProfile?.avatarBase64 ?: "",
                    statuses = filteredStatuses,
                    directoryById = directoryById,
                    currentUserId = currentUserId,
                    onAddStatusClick = onAddStatusClick,
                    onOpenAuthorStatuses = onOpenAuthorStatuses
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            }

            item(key = "feed_trending_topics") {
                TrendingTopicBar(
                    topics = trendingTopics,
                    selectedHashtag = selectedHashtag,
                    searchQuery = hashtagQuery,
                    totalItemCount = posts.size,
                    filteredItemCount = filteredPosts.size,
                    countMode = TopicCountMode.COMBINED,
                    testTagPrefix = "feed",
                    onSelectHashtag = { tag ->
                        selectedHashtag = tag
                    },
                    onSearchQueryChange = { q -> hashtagQuery = q },
                    onClearAll = {
                        selectedHashtag = null
                        hashtagQuery = ""
                    }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            }

            if (posts.isEmpty() && !postsErrorMessage.isNullOrBlank()) {
                item(key = "error_feed") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(36.dp)
                            .testTag("feed_error_state"),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PhotoCamera,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = stringResource(R.string.feed_load_error_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = postsErrorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = onRefresh,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("feed_retry_button")
                        ) {
                            Text(stringResource(R.string.feed_retry_button))
                        }
                    }
                }
            } else if (posts.isEmpty()) {
                item(key = "empty_feed") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PhotoCamera,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "No posts yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Share your first photo or invite friends to see live community posts here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = { showCreatePostSheet = true },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Share First Photo")
                        }
                    }
                }
            } else if (filteredPosts.isEmpty()) {
                item(key = "empty_filtered_feed") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp)
                            .testTag("feed_empty_filtered_state"),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PhotoCamera,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = if (!selectedHashtag.isNullOrBlank()) {
                                "No photo posts tagged #$selectedHashtag"
                            } else {
                                "No matching photo posts"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (filteredStatuses.isNotEmpty()) {
                                "${filteredStatuses.size} matching ${if (filteredStatuses.size == 1) "story is" else "stories are"} in the strip above."
                            } else {
                                "Try another trending topic or clear the active hashtag filter."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        OutlinedButton(
                            onClick = {
                                selectedHashtag = null
                                hashtagQuery = ""
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("feed_reset_filter_button")
                        ) {
                            Text("Show all posts")
                        }
                    }
                }
            } else {
                items(filteredPosts, key = { it.id }) { post ->
                    val liveAuthor = directoryById[post.authorId]
                    val isLiked = currentUserId in post.likedByUids
                    val isSaved = post.id in savedPostIds
                    FeedPostCard(
                        post = post,
                        authorAvatarBase64 = liveAuthor?.avatarBase64?.ifBlank { post.authorAvatarBase64 } ?: post.authorAvatarBase64,
                        isLiked = isLiked,
                        isSaved = isSaved,
                        isOwnPost = post.authorId == currentUserId,
                        onLikeClick = { onToggleLike(post) },
                        onDoubleTapLike = { if (!isLiked) onToggleLike(post) },
                        onCommentClick = {
                            activeCommentPost = post
                            onOpenComments(post)
                        },
                        onSaveClick = { onToggleSave(post, isSaved) },
                        onDeleteClick = { onDeletePost(post.id) },
                        onUpdateVisibility = if (post.authorId == currentUserId) {
                            { newVis -> onUpdatePostVisibility(post, newVis) }
                        } else null,
                        onShareClick = {
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(
                                    Intent.EXTRA_TEXT,
                                    "@${post.authorHandle} on PulseGram: ${post.caption}"
                                )
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Share post"))
                        },
                        onAuthorClick = {
                            if (post.authorId != currentUserId) {
                                val target = liveAuthor ?: PublicProfile(
                                    userId = post.authorId,
                                    displayName = post.authorName,
                                    username = post.authorHandle,
                                    avatarBase64 = post.authorAvatarBase64
                                )
                                onOpenUserProfile(target)
                            }
                        },
                        onHashtagClick = { tag ->
                            selectedHashtag = if (selectedHashtag == tag) null else tag
                            coroutineScope.launch {
                                listState.animateScrollToItem(0)
                            }
                        }
                    )
                }
                if (hasMorePosts || isLoadingMorePosts) {
                    item(key = "load_more_posts") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isLoadingMorePosts) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .padding(vertical = 10.dp)
                                        .testTag("feed_loading_more_indicator")
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "Loading more posts...",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            } else {
                                OutlinedButton(
                                    onClick = onLoadMorePosts,
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("load_more_posts_button")
                                ) {
                                    Text("Load more posts")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
} else {
    Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                PrivateSavedCollectionBody(
                    savedPosts = resolvedSavedPosts,
                    savedPostTags = savedPostTags,
                    fullHeightTab = true,
                    onOpenPost = { post ->
                        activeCommentPost = post
                        onOpenComments(post)
                    },
                    onRemoveBookmark = { post ->
                        onToggleSave(post, true)
                    },
                    onUpdatePostTags = onUpdateSavedPostTags,
                    onBrowseFeed = { activeFeedTab = 0 }
                )
            }
        }
    }
    }
}

    if (showCreatePostSheet) {
        CreatePostSheet(
            suggestedTags = suggestedComposerTags,
            onDismiss = { showCreatePostSheet = false },
            onPublish = { caption, location, b64, visibility ->
                onCreatePost(caption, location, b64, visibility) {
                    showCreatePostSheet = false
                }
            }
        )
    }

    activeCommentPost?.let { post ->
        ThreadedCommentsSheet(
            post = post,
            comments = activeComments,
            directoryById = directoryById,
            currentUserId = currentUserId,
            onDismiss = {
                activeCommentPost = null
                onCloseComments()
            },
            onSubmitComment = onSubmitComment,
            onVoteComment = onVoteComment,
            onOpenUserProfile = onOpenUserProfile
        )
    }

    if (showSavedSheet) {
        SavedPostsCollectionSheet(
            savedPosts = resolvedSavedPosts,
            savedPostTags = savedPostTags,
            onDismiss = { showSavedSheet = false },
            onOpenPost = onOpenSavedPost,
            onRemoveBookmark = { post -> onToggleSave(post, true) },
            onUpdatePostTags = onUpdateSavedPostTags
        )
    }
}

@Composable
fun FeedPostCard(
    post: FeedPost,
    authorAvatarBase64: String,
    isLiked: Boolean,
    isSaved: Boolean,
    isOwnPost: Boolean,
    onLikeClick: () -> Unit,
    onDoubleTapLike: () -> Unit,
    onCommentClick: () -> Unit,
    onSaveClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onShareClick: () -> Unit,
    onAuthorClick: () -> Unit = {},
    onHashtagClick: ((String) -> Unit)? = null,
    onUpdateVisibility: ((PostVisibility) -> Unit)? = null
) {
    val haptics = LocalHapticFeedback.current
    val latestOnDoubleTapLike by rememberUpdatedState(onDoubleTapLike)
    val heartBursts = remember(post.id) { mutableStateListOf<HeartBurstEvent>() }
    var photoContainerSize by remember(post.id) { mutableStateOf(IntSize.Zero) }
    var nextBurstId by remember(post.id) { mutableLongStateOf(0L) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onAuthorClick)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PulseAvatar(
                name = post.authorName,
                colorSeed = post.authorId,
                avatarBase64 = authorAvatarBase64,
                size = 40.dp
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = post.authorName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "@${post.authorHandle}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (post.location.isNotBlank()) {
                        Text(
                            text = " • ${post.location}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            val vis = post.postVisibility
            val visIcon = when (vis) {
                PostVisibility.PUBLIC -> Icons.Filled.Public
                PostVisibility.FRIENDS_OF_FRIENDS -> Icons.Filled.Groups
                PostVisibility.FRIENDS -> Icons.Filled.People
                PostVisibility.ONLY_ME -> Icons.Filled.Lock
            }
            val visLabel = when (vis) {
                PostVisibility.PUBLIC -> stringResource(R.string.post_visibility_public)
                PostVisibility.FRIENDS_OF_FRIENDS -> stringResource(R.string.post_visibility_fof_short)
                PostVisibility.FRIENDS -> stringResource(R.string.post_visibility_friends)
                PostVisibility.ONLY_ME -> stringResource(R.string.post_visibility_only_me)
            }
            var showVisMenu by remember(post.id) { mutableStateOf(false) }
            Box {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .then(
                            if (isOwnPost && onUpdateVisibility != null) {
                                Modifier
                                    .clickable { showVisMenu = true }
                                    .testTag("post_visibility_badge_${post.id}")
                            } else {
                                Modifier.testTag("post_visibility_badge_${post.id}")
                            }
                        )
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    ) {
                        Icon(
                            imageVector = visIcon,
                            contentDescription = visLabel,
                            tint = if (vis == PostVisibility.ONLY_ME) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = visLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (isOwnPost && onUpdateVisibility != null) {
                    DropdownMenu(
                        expanded = showVisMenu,
                        onDismissRequest = { showVisMenu = false }
                    ) {
                        listOf(
                            Triple(PostVisibility.ONLY_ME, R.string.post_visibility_only_me, Icons.Filled.Lock),
                            Triple(PostVisibility.FRIENDS, R.string.post_visibility_friends, Icons.Filled.People),
                            Triple(PostVisibility.FRIENDS_OF_FRIENDS, R.string.post_visibility_friends_of_friends, Icons.Filled.Groups),
                            Triple(PostVisibility.PUBLIC, R.string.post_visibility_public, Icons.Filled.Public)
                        ).forEach { (option, labelRes, icon) ->
                            DropdownMenuItem(
                                text = { Text(stringResource(labelRes)) },
                                leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                onClick = {
                                    showVisMenu = false
                                    if (option != vis) {
                                        onUpdateVisibility(option)
                                    }
                                }
                            )
                        }
                    }
                }
            }
            Text(
                text = formatRelativeTimestamp(post.createdAt),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (isOwnPost) {
                IconButton(onClick = onDeleteClick) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Delete post",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(300.dp)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .onSizeChanged { photoContainerSize = it }
                .pointerInput(post.id) {
                    detectTapGestures(
                        onDoubleTap = { tapOffset ->
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            val id = nextBurstId++
                            val tilt = if (id % 2L == 0L) -12f else 12f
                            heartBursts.add(HeartBurstEvent(id = id, offset = tapOffset, tiltDeg = tilt))
                            latestOnDoubleTapLike()
                        }
                    )
                }
                .testTag("feed_post_photo_${post.id}"),
            contentAlignment = Alignment.Center
        ) {
            PulseMediaImage(
                imageBase64 = post.imageBase64,
                contentDescription = post.caption.ifBlank { "Shared post photo" },
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            DoubleTapHeartBurstOverlay(
                bursts = heartBursts.toList(),
                containerSize = photoContainerSize,
                onBurstFinished = { finishedId ->
                    heartBursts.removeAll { it.id == finishedId }
                }
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val likeIconScale by animateFloatAsState(
                targetValue = if (isLiked) 1.16f else 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                ),
                label = "like_icon_scale"
            )
            val likeIconColor by animateColorAsState(
                targetValue = if (isLiked) PulseCoral else MaterialTheme.colorScheme.onBackground,
                animationSpec = tween(durationMillis = 200),
                label = "like_icon_color"
            )
            IconButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onLikeClick()
                },
                modifier = Modifier.testTag("like_post_${post.id}")
            ) {
                Icon(
                    imageVector = if (isLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = if (isLiked) "Unlike post" else "Like post",
                    tint = likeIconColor,
                    modifier = Modifier.graphicsLayer {
                        scaleX = likeIconScale
                        scaleY = likeIconScale
                    }
                )
            }
            Text(
                text = post.likesCount.toString(),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.width(6.dp))
            IconButton(
                onClick = onCommentClick,
                modifier = Modifier.testTag("comment_post_${post.id}")
            ) {
                Icon(
                    imageVector = Icons.Filled.ChatBubbleOutline,
                    contentDescription = "Comments",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Text(
                text = post.commentsCount.toString(),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            IconButton(
                onClick = onShareClick,
                modifier = Modifier.testTag("share_post_${post.id}")
            ) {
                Icon(
                    imageVector = Icons.Filled.Share,
                    contentDescription = "Share post",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            val bookmarkScale by animateFloatAsState(
                targetValue = if (isSaved) 1.16f else 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                ),
                label = "bookmark_bounce"
            )
            IconButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSaveClick()
                },
                modifier = Modifier.testTag("bookmark_post_${post.id}")
            ) {
                Icon(
                    imageVector = if (isSaved) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                    contentDescription = if (isSaved) "Remove bookmark" else "Save post",
                    tint = if (isSaved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.graphicsLayer {
                        scaleX = bookmarkScale
                        scaleY = bookmarkScale
                    }
                )
            }
        }

        if (post.likesCount > 0L) {
            val likesSummary = when {
                isLiked && post.likesCount <= 1L -> stringResource(R.string.feed_liked_by_you)
                isLiked && post.likesCount == 2L -> stringResource(R.string.feed_liked_by_you_and_one)
                isLiked -> stringResource(R.string.feed_liked_by_you_and_others, post.likesCount - 1L)
                post.likesCount == 1L -> stringResource(R.string.feed_one_like)
                else -> stringResource(R.string.feed_many_likes, post.likesCount)
            }
            Text(
                text = likesSummary,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 2.dp)
                    .testTag("likes_summary_post_${post.id}")
            )
        }

        if (post.caption.isNotBlank()) {
            Text(
                text = buildHashtagAnnotatedString(
                    authorPrefix = "@${post.authorHandle}",
                    text = post.caption,
                    baseColor = MaterialTheme.colorScheme.onBackground,
                    hashtagColor = MaterialTheme.colorScheme.primary,
                    onHashtagClick = onHashtagClick
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
            )
        }

        val commentsPrompt = when {
            post.commentsCount <= 0L -> stringResource(R.string.feed_add_comment_prompt)
            post.commentsCount == 1L -> stringResource(R.string.feed_view_one_comment)
            else -> stringResource(R.string.feed_view_all_comments, post.commentsCount)
        }
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .clickable(onClick = onCommentClick)
                .padding(horizontal = 16.dp)
                .testTag("view_comments_post_${post.id}")
        ) {
            Text(
                text = commentsPrompt,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CreatePostSheet(
    suggestedTags: List<String> = HashtagDiscovery.STARTER_TAGS,
    initialPhotoBase64: String? = null,
    onDismiss: () -> Unit,
    onPublish: (caption: String, location: String, imageBase64: String?, visibility: PostVisibility) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var caption by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var selectedVisibility by remember { mutableStateOf(PostVisibility.FRIENDS) }
    var originalBase64 by remember { mutableStateOf(initialPhotoBase64) }
    var bakedBase64 by remember { mutableStateOf(initialPhotoBase64) }
    var bakedUpToDate by remember { mutableStateOf(true) }
    var appliedFilter by remember { mutableStateOf(PhotoFilter.ORIGINAL) }
    var appliedIntensity by remember { mutableFloatStateOf(1f) }
    var appliedAdjustments by remember { mutableStateOf(PhotoAdjustments.NEUTRAL) }
    var customFilters by remember { mutableStateOf(CustomPhotoFilterStore.loadAll(context)) }
    var activeCustomFilterId by remember { mutableStateOf<String?>(null) }
    var activeCustomFilterName by remember { mutableStateOf<String?>(null) }
    var showFilterEditor by remember { mutableStateOf(false) }
    var isBakingForPublish by remember { mutableStateOf(false) }

    val hasEdits = hasActivePhotoEdits(appliedFilter, appliedIntensity, appliedAdjustments)
    val previewColorFilter = remember(appliedFilter, appliedIntensity, appliedAdjustments) {
        buildCombinedComposeColorFilter(appliedFilter, appliedIntensity, appliedAdjustments)
    }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val compressed = ImageUtils.compressUriToBase64(context, uri, ImagePreset.POST_PHOTO)
                if (compressed != null) {
                    originalBase64 = compressed
                    bakedBase64 = compressed
                    bakedUpToDate = true
                    appliedFilter = PhotoFilter.ORIGINAL
                    appliedIntensity = 1f
                    appliedAdjustments = PhotoAdjustments.NEUTRAL
                    activeCustomFilterId = null
                    activeCustomFilterName = null
                    showFilterEditor = true
                }
            }
        }
    }

    val sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text(
                text = "Create Feed Post",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(12.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(14.dp))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable {
                            if (originalBase64 != null) {
                                showFilterEditor = true
                            } else {
                                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                        }
                ) {
                    PulseMediaImage(
                        imageBase64 = originalBase64 ?: "",
                        contentDescription = "Selected post photo",
                        contentScale = ContentScale.Crop,
                        colorFilter = previewColorFilter,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (originalBase64 != null) {
                        PhotoVignetteOverlay(
                            strength = appliedAdjustments.vignette,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                if (originalBase64 != null && hasEdits) {
                    ActiveFilterBadgePill(
                        label = formatFilterBadgeLabel(
                            appliedFilter,
                            appliedIntensity,
                            appliedAdjustments,
                            activeCustomFilterName
                        ),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                            .testTag("post_active_filter_badge")
                    )
                }
            }

            originalBase64?.let { photo ->
                Spacer(modifier = Modifier.height(10.dp))
                QuickPhotoFilterStrip(
                    sourceBase64 = photo,
                    selectedFilter = appliedFilter,
                    selectedCustomFilterId = activeCustomFilterId,
                    customFilters = customFilters,
                    darkSurface = false,
                    testTagPrefix = "create_post",
                    onSelectFilter = { filter ->
                        appliedFilter = filter
                        appliedIntensity = 1f
                        appliedAdjustments = PhotoAdjustments.NEUTRAL
                        activeCustomFilterId = null
                        activeCustomFilterName = null
                        bakedUpToDate = (filter == PhotoFilter.ORIGINAL)
                        if (filter == PhotoFilter.ORIGINAL) bakedBase64 = photo
                    },
                    onSelectCustomFilter = { saved ->
                        appliedFilter = saved.baseFilter
                        appliedIntensity = saved.intensity
                        appliedAdjustments = saved.adjustments
                        activeCustomFilterId = saved.id
                        activeCustomFilterName = saved.name
                        bakedUpToDate = false
                    },
                    onOpenStudio = { showFilterEditor = true }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("pick_post_photo_button")
                ) {
                    Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (originalBase64 == null) "Choose Photo" else "Change Photo", maxLines = 1)
                }

                if (originalBase64 != null) {
                    OutlinedButton(
                        onClick = { showFilterEditor = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("edit_post_filter_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (!hasEdits) "Add Filter" else "Edit Filter",
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = caption,
                onValueChange = { caption = it },
                placeholder = { Text("Write a caption (use #hashtags for discovery)...") },
                maxLines = 3,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("post_caption_input")
            )
            Spacer(modifier = Modifier.height(8.dp))
            QuickHashtagSuggestionRow(
                suggestedTags = suggestedTags,
                currentText = caption,
                darkSurface = false,
                testTagPrefix = "create_post",
                onTagTap = { tag ->
                    caption = HashtagDiscovery.appendHashtagToText(caption, tag)
                }
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = location,
                onValueChange = { location = it },
                placeholder = { Text("Add location (optional)") },
                leadingIcon = { Icon(Icons.Filled.LocationOn, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.post_visibility_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val options = listOf(
                    Triple(PostVisibility.ONLY_ME, R.string.post_visibility_only_me, Icons.Filled.Lock),
                    Triple(PostVisibility.FRIENDS, R.string.post_visibility_friends, Icons.Filled.People),
                    Triple(PostVisibility.FRIENDS_OF_FRIENDS, R.string.post_visibility_friends_of_friends, Icons.Filled.Groups),
                    Triple(PostVisibility.PUBLIC, R.string.post_visibility_public, Icons.Filled.Public)
                )
                options.chunked(2).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowItems.forEach { (option, labelRes, icon) ->
                            val isSelected = selectedVisibility == option
                            val tagSuffix = option.wireValue
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainer
                                },
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                    }
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { selectedVisibility = option }
                                    .testTag("post_visibility_$tagSuffix")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = if (isSelected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(labelRes),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Button(
                onClick = {
                    val src = originalBase64 ?: return@Button
                    if (isBakingForPublish) return@Button
                    if (!hasEdits) {
                        onPublish(caption, location, src, selectedVisibility)
                    } else if (bakedUpToDate && !bakedBase64.isNullOrBlank()) {
                        onPublish(caption, location, bakedBase64, selectedVisibility)
                    } else {
                        isBakingForPublish = true
                        scope.launch {
                            val baked = ImageUtils.applyColorMatrixAndVignetteToBase64(
                                sourceBase64 = src,
                                matrixValues = buildCombinedColorMatrix(appliedFilter, appliedIntensity, appliedAdjustments),
                                vignetteStrength = appliedAdjustments.vignette,
                                preset = ImagePreset.POST_PHOTO
                            ) ?: src
                            bakedBase64 = baked
                            bakedUpToDate = true
                            isBakingForPublish = false
                            onPublish(caption, location, baked, selectedVisibility)
                        }
                    }
                },
                enabled = !originalBase64.isNullOrBlank() && !isBakingForPublish,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("publish_post_button")
            ) {
                Text(if (isBakingForPublish) "Applying Filter..." else "Share Post", fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }

    val sourceForFilter = originalBase64
    if (showFilterEditor && sourceForFilter != null) {
        PhotoFilterEditorScreen(
            sourceBase64 = sourceForFilter,
            initialFilter = appliedFilter,
            initialIntensity = appliedIntensity,
            initialAdjustments = appliedAdjustments,
            initialCustomFilterName = activeCustomFilterName,
            preset = ImagePreset.POST_PHOTO,
            previewAspectRatio = 4f / 5f,
            title = stringResource(R.string.photo_studio_title),
            onCancel = { showFilterEditor = false },
            onCustomFiltersChanged = { customFilters = it },
            onApplyFilter = { nextBase64, filter, intensity, adjustments, customName ->
                bakedBase64 = nextBase64
                bakedUpToDate = true
                appliedFilter = filter
                appliedIntensity = intensity
                appliedAdjustments = adjustments
                activeCustomFilterName = customName
                activeCustomFilterId = customFilters.firstOrNull { it.name == customName }?.id
                showFilterEditor = false
            }
        )
    }
}
