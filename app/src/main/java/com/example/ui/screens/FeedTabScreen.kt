package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.data.FeedPost
import com.example.data.ImagePreset
import com.example.data.ImageUtils
import com.example.data.PhotoFilter
import com.example.data.PostComment
import com.example.data.PublicProfile
import com.example.data.StatusStory
import com.example.ui.components.GhostToggleChip
import com.example.ui.components.PulseAvatar
import com.example.ui.components.PulseMediaImage
import com.example.ui.components.StatusStrip
import com.example.ui.components.formatRelativeTimestamp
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
    onCreatePost: (caption: String, location: String, imageBase64: String?, onDone: () -> Unit) -> Unit,
    onAddStatusClick: () -> Unit,
    onOpenAuthorStatuses: (String) -> Unit,
    onOpenUserProfile: (PublicProfile) -> Unit = {},
    onOpenSavedPost: (FeedPost) -> Unit = {},
    onUpdateSavedPostTags: (postId: String, tags: List<String>) -> Unit = { _, _ -> },
    hasMorePosts: Boolean = false,
    isLoadingMorePosts: Boolean = false,
    onLoadMorePosts: () -> Unit = {},
    onRefresh: () -> Unit
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    var showCreatePostSheet by remember { mutableStateOf(false) }
    var showSavedSheet by remember { mutableStateOf(false) }
    var activeCommentPost by remember { mutableStateOf<FeedPost?>(null) }
    val resolvedSavedPosts = remember(savedPosts, posts, savedPostIds) {
        if (savedPosts.isNotEmpty()) savedPosts else posts.filter { it.id in savedPostIds }
    }
    val directoryById = remember(directory, myProfile, currentUserId) {
        buildMap {
            directory.forEach { put(it.userId, it) }
            if (myProfile != null) put(currentUserId, myProfile)
        }
    }

    val shouldPrefetchMorePosts by remember(hasMorePosts, isLoadingMorePosts, posts.size) {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            hasMorePosts && !isLoadingMorePosts && posts.isNotEmpty() && total > 3 && lastVisible >= total - 3
        }
    }
    LaunchedEffect(shouldPrefetchMorePosts) {
        if (shouldPrefetchMorePosts) {
            onLoadMorePosts()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreatePostSheet = true },
                containerColor = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary,
                modifier = Modifier.testTag("create_post_fab")
            ) {
                Icon(Icons.Filled.AddPhotoAlternate, contentDescription = "Create photo post")
            }
        }
    ) { innerPadding ->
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
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 88.dp)
            ) {
            item(key = "feed_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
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
                            text = "${posts.size} ${if (posts.size == 1) "post" else "posts"}",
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
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .clickable { showSavedSheet = true }
                                .testTag("open_saved_collection_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    imageVector = if (resolvedSavedPosts.isNotEmpty()) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                                    contentDescription = "Open saved posts collection",
                                    tint = if (resolvedSavedPosts.isNotEmpty()) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "${resolvedSavedPosts.size}",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        GhostToggleChip(
                            ghostModeEnabled = ghostModeEnabled,
                            onToggle = onToggleGhostMode
                        )
                    }
                }
            }

            item(key = "feed_status_strip") {
                StatusStrip(
                    myName = myProfile?.displayName ?: "You",
                    myAvatarBase64 = myProfile?.avatarBase64 ?: "",
                    statuses = statuses,
                    directoryById = directoryById,
                    currentUserId = currentUserId,
                    onAddStatusClick = onAddStatusClick,
                    onOpenAuthorStatuses = onOpenAuthorStatuses
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            }

            if (posts.isEmpty()) {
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
            } else {
                items(posts, key = { it.id }) { post ->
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
    }

    if (showCreatePostSheet) {
        CreatePostSheet(
            onDismiss = { showCreatePostSheet = false },
            onPublish = { caption, location, b64 ->
                onCreatePost(caption, location, b64) {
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
    onAuthorClick: () -> Unit = {}
) {
    var showBurstHeart by remember { mutableStateOf(false) }

    LaunchedEffect(showBurstHeart) {
        if (showBurstHeart) {
            delay(750)
            showBurstHeart = false
        }
    }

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
                .pointerInput(post.id) {
                    detectTapGestures(
                        onDoubleTap = {
                            showBurstHeart = true
                            onDoubleTapLike()
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            PulseMediaImage(
                imageBase64 = post.imageBase64,
                contentDescription = post.caption.ifBlank { "Shared post photo" },
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            androidx.compose.animation.AnimatedVisibility(
                visible = showBurstHeart,
                enter = scaleIn(animationSpec = spring()) + fadeIn(),
                exit = scaleOut() + fadeOut()
            ) {
                Icon(
                    imageVector = Icons.Filled.Favorite,
                    contentDescription = null,
                    tint = Color(0xFFFF3067),
                    modifier = Modifier.size(92.dp)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onLikeClick,
                modifier = Modifier.testTag("like_post_${post.id}")
            ) {
                Icon(
                    imageVector = if (isLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = "Like post",
                    tint = if (isLiked) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onBackground
                )
            }
            Text(
                text = post.likesCount.toString(),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.width(6.dp))
            IconButton(onClick = onCommentClick) {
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
            IconButton(onClick = onShareClick) {
                Icon(
                    imageVector = Icons.Filled.Share,
                    contentDescription = "Share post",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            val bookmarkScale by animateFloatAsState(
                targetValue = if (isSaved) 1.15f else 1f,
                animationSpec = spring(dampingRatio = 0.5f, stiffness = 500f),
                label = "bookmark_bounce"
            )
            IconButton(
                onClick = onSaveClick,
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

        if (post.caption.isNotBlank()) {
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append("@${post.authorHandle} ")
                    }
                    append(post.caption)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreatePostSheet(
    onDismiss: () -> Unit,
    onPublish: (caption: String, location: String, imageBase64: String?) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var caption by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var originalBase64 by remember { mutableStateOf<String?>(null) }
    var filteredBase64 by remember { mutableStateOf<String?>(null) }
    var appliedFilter by remember { mutableStateOf(PhotoFilter.ORIGINAL) }
    var appliedIntensity by remember { mutableFloatStateOf(1f) }
    var showFilterEditor by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val compressed = ImageUtils.compressUriToBase64(context, uri, ImagePreset.POST_PHOTO)
                if (compressed != null) {
                    originalBase64 = compressed
                    filteredBase64 = compressed
                    appliedFilter = PhotoFilter.ORIGINAL
                    appliedIntensity = 1f
                    showFilterEditor = true
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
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
                    .clickable {
                        if (originalBase64 != null) {
                            showFilterEditor = true
                        } else {
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                    }
            ) {
                PulseMediaImage(
                    imageBase64 = filteredBase64 ?: "",
                    contentDescription = "Selected post photo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                if (originalBase64 != null && appliedFilter != PhotoFilter.ORIGINAL) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.6f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = appliedFilter.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White
                            )
                        }
                    }
                }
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
                            text = if (appliedFilter == PhotoFilter.ORIGINAL) "Add Filter" else "Edit Filter",
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = caption,
                onValueChange = { caption = it },
                placeholder = { Text("Write a caption...") },
                maxLines = 3,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("post_caption_input")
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
            Spacer(modifier = Modifier.height(14.dp))
            Button(
                onClick = { onPublish(caption, location, filteredBase64) },
                enabled = !filteredBase64.isNullOrBlank(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("publish_post_button")
            ) {
                Text("Share Post", fontWeight = FontWeight.Bold)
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
            onCancel = { showFilterEditor = false },
            onApplyFilter = { nextBase64, filter, intensity ->
                filteredBase64 = nextBase64
                appliedFilter = filter
                appliedIntensity = intensity
                showFilterEditor = false
            }
        )
    }
}
