package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PeopleOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.FeedPost
import com.example.data.PostVisibility
import com.example.data.PrivacyVisibilityResolver
import com.example.data.PublicProfile
import com.example.ui.UsernameSearchState
import com.example.ui.components.PulseAvatar
import com.example.ui.components.PulseMediaImage

@Composable
fun ExploreTabScreen(
    myProfile: PublicProfile?,
    directory: List<PublicProfile>,
    posts: List<FeedPost>,
    followingIds: Set<String>,
    savedPostIds: Set<String>,
    currentUserId: String,
    ghostModeEnabled: Boolean,
    usernameSearchState: UsernameSearchState = UsernameSearchState.Idle,
    onSearchUsername: (String) -> Unit = {},
    onClearUsernameSearch: () -> Unit = {},
    onToggleFollow: (PublicProfile) -> Unit,
    onMessageUser: (PublicProfile) -> Unit,
    onToggleLike: (FeedPost) -> Unit,
    onToggleSave: (FeedPost, Boolean) -> Unit,
    onDeletePost: (String) -> Unit,
    onUpdatePostVisibility: (FeedPost, PostVisibility) -> Unit = { _, _ -> },
    onOpenUserProfile: (PublicProfile) -> Unit = {},
    onOpenComments: (FeedPost) -> Unit = {},
    hasMorePosts: Boolean = false,
    isLoadingMorePosts: Boolean = false,
    onLoadMorePosts: () -> Unit = {}
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val listState = rememberLazyListState()
    var searchQuery by remember { mutableStateOf("") }
    var selectedPost by remember { mutableStateOf<FeedPost?>(null) }

    val directoryById = remember(directory, myProfile, currentUserId) {
        buildMap {
            directory.forEach { put(it.userId, it) }
            if (myProfile != null) put(currentUserId, myProfile)
        }
    }

    val followingUsers = remember(directory, followingIds, currentUserId) {
        directory.filter { it.userId in followingIds && it.userId != currentUserId }
    }

    val publicPosts = remember(posts) {
        posts.filter { it.postVisibility == PostVisibility.PUBLIC }
    }

    val filteredPosts = remember(publicPosts, searchQuery) {
        val q = searchQuery.trim().removePrefix("@").lowercase()
        publicPosts.filter {
            q.isEmpty() ||
                it.caption.lowercase().contains(q) ||
                it.authorName.lowercase().contains(q) ||
                it.authorHandle.lowercase().contains(q) ||
                it.location.lowercase().contains(q)
        }
    }

    val postRows = remember(filteredPosts) { filteredPosts.chunked(3) }

    fun shareInviteLink() {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(
                Intent.EXTRA_TEXT,
                "Join me on PulseGram! Download the app, sign in with Google, and search for @${myProfile?.username ?: "pulse_user"}."
            )
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share Invite Link"))
    }

    val shouldPrefetchMorePosts by remember(hasMorePosts, isLoadingMorePosts, searchQuery, posts.size) {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            hasMorePosts &&
                !isLoadingMorePosts &&
                searchQuery.isBlank() &&
                posts.isNotEmpty() &&
                total > 3 &&
                lastVisible >= total - 2
        }
    }
    LaunchedEffect(shouldPrefetchMorePosts) {
        if (shouldPrefetchMorePosts) {
            onLoadMorePosts()
        }
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(bottom = 88.dp)
        ) {
            item(key = "explore_header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Explore & People",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        OutlinedButton(
                            onClick = { shareInviteLink() },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("share_invite_link_button")
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Share Invite Link", style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = {
                                searchQuery = it
                                if (it.isBlank()) onClearUsernameSearch()
                            },
                            placeholder = { Text(stringResource(R.string.privacy_search_placeholder)) },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search username") },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = {
                                        searchQuery = ""
                                        onClearUsernameSearch()
                                    }) {
                                        Icon(Icons.Filled.Close, contentDescription = "Clear search")
                                    }
                                }
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    focusManager.clearFocus()
                                    if (searchQuery.isNotBlank()) onSearchUsername(searchQuery)
                                }
                            ),
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("explore_search_input")
                        )
                        Button(
                            onClick = {
                                focusManager.clearFocus()
                                if (searchQuery.isNotBlank()) onSearchUsername(searchQuery)
                            },
                            enabled = searchQuery.isNotBlank(),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 52.dp)
                                .testTag("explore_username_search_button")
                        ) {
                            Text(stringResource(R.string.privacy_search_button))
                        }
                    }
                }
            }

            item(key = "people_section_title") {
                Text(
                    text = stringResource(R.string.privacy_search_title).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }

            item(key = "username_search_result") {
                when (usernameSearchState) {
                    UsernameSearchState.Idle -> {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                                .testTag("explore_privacy_idle_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(30.dp)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = stringResource(R.string.privacy_search_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                OutlinedButton(
                                    onClick = { shareInviteLink() },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.privacy_share_username))
                                }
                            }
                        }
                    }

                    is UsernameSearchState.Searching -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 18.dp)
                                .testTag("explore_username_searching"),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    is UsernameSearchState.Found -> {
                        val found = usernameSearchState.profile
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                        ) {
                            UserDirectoryCard(
                                user = found,
                                isFollowing = found.userId in followingIds,
                                showOnline = PrivacyVisibilityResolver.shouldShowOnlineDot(
                                    target = found,
                                    viewerUid = currentUserId,
                                    viewerFollowingIds = followingIds,
                                    viewerGhostMode = ghostModeEnabled
                                ),
                                viewerUid = currentUserId,
                                followingIds = followingIds,
                                onCardClick = { onOpenUserProfile(found) },
                                onToggleFollow = { onToggleFollow(found) },
                                onMessageClick = { onMessageUser(found) }
                            )
                        }
                    }

                    is UsernameSearchState.NotFound -> {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                                .testTag("explore_username_not_found")
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PeopleOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(28.dp)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = stringResource(R.string.privacy_search_empty, usernameSearchState.query),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    is UsernameSearchState.Error -> {
                        Text(
                            text = usernameSearchState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }
                }
            }

            if (followingUsers.isNotEmpty()) {
                item(key = "following_section_title") {
                    Text(
                        text = stringResource(R.string.privacy_following_section, followingUsers.size),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp)
                    )
                }
                item(key = "following_carousel") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(followingUsers, key = { it.userId }) { user ->
                            UserDirectoryCard(
                                user = user,
                                isFollowing = true,
                                showOnline = PrivacyVisibilityResolver.shouldShowOnlineDot(
                                    target = user,
                                    viewerUid = currentUserId,
                                    viewerFollowingIds = followingIds,
                                    viewerGhostMode = ghostModeEnabled
                                ),
                                viewerUid = currentUserId,
                                followingIds = followingIds,
                                onCardClick = { onOpenUserProfile(user) },
                                onToggleFollow = { onToggleFollow(user) },
                                onMessageClick = { onMessageUser(user) }
                            )
                        }
                    }
                }
            }

            item(key = "grid_title") {
                Text(
                    text = "DISCOVER POSTS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)
                )
            }

            if (postRows.isEmpty()) {
                item(key = "empty_explore_posts") {
                    Text(
                        text = if (publicPosts.isEmpty()) "No public posts shared yet." else "No public posts match your search.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 20.dp)
                    )
                }
            } else {
                items(postRows.size) { rowIndex ->
                    val rowPosts = postRows[rowIndex]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp, vertical = 1.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        rowPosts.forEach { post ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clickable { selectedPost = post }
                            ) {
                                PulseMediaImage(
                                    imageBase64 = post.imageBase64,
                                    contentDescription = post.caption,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(6.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color.Black.copy(alpha = 0.55f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Favorite,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = post.likesCount.toString(),
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                        repeat(3 - rowPosts.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
                if ((hasMorePosts && searchQuery.isBlank()) || isLoadingMorePosts) {
                    item(key = "explore_load_more_posts") {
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
                                        .testTag("explore_loading_more_indicator")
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
                                        .testTag("explore_load_more_posts_button")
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

    selectedPost?.let { post ->
        val latest = posts.firstOrNull { it.id == post.id }
        if (latest == null) {
            selectedPost = null
        } else {
            val isLiked = currentUserId in latest.likedByUids
            val isSaved = latest.id in savedPostIds
            Dialog(
                onDismissRequest = { selectedPost = null },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "@${latest.authorHandle}",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            IconButton(onClick = { selectedPost = null }) {
                                Icon(Icons.Filled.Close, contentDescription = "Close post")
                            }
                        }
                        FeedPostCard(
                            post = latest,
                            authorAvatarBase64 = directoryById[latest.authorId]?.avatarBase64 ?: latest.authorAvatarBase64,
                            isLiked = isLiked,
                            isSaved = isSaved,
                            isOwnPost = latest.authorId == currentUserId,
                            onLikeClick = { onToggleLike(latest) },
                            onDoubleTapLike = { if (!isLiked) onToggleLike(latest) },
                            onCommentClick = {
                                selectedPost = null
                                onOpenComments(latest)
                            },
                            onSaveClick = { onToggleSave(latest, isSaved) },
                            onDeleteClick = {
                                onDeletePost(latest.id)
                                selectedPost = null
                            },
                            onUpdateVisibility = if (latest.authorId == currentUserId) {
                                { newVis -> onUpdatePostVisibility(latest, newVis) }
                            } else null,
                            onShareClick = {
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, "@${latest.authorHandle} on PulseGram: ${latest.caption}")
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Share post"))
                            },
                            onAuthorClick = {
                                if (latest.authorId != currentUserId) {
                                    val target = directoryById[latest.authorId] ?: PublicProfile(
                                        userId = latest.authorId,
                                        displayName = latest.authorName,
                                        username = latest.authorHandle,
                                        avatarBase64 = latest.authorAvatarBase64
                                    )
                                    selectedPost = null
                                    onOpenUserProfile(target)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UserDirectoryCard(
    user: PublicProfile,
    isFollowing: Boolean,
    showOnline: Boolean,
    viewerUid: String,
    followingIds: Set<String>,
    onCardClick: () -> Unit,
    onToggleFollow: () -> Unit,
    onMessageClick: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        modifier = Modifier
            .width(210.dp)
            .clickable(onClick = onCardClick)
            .testTag("directory_user_card_${user.userId}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            PulseAvatar(
                name = user.displayName,
                colorSeed = user.userId,
                avatarBase64 = PrivacyVisibilityResolver.visibleAvatarBase64(
                    target = user,
                    viewerUid = viewerUid,
                    viewerFollowingIds = followingIds
                ),
                size = 56.dp,
                online = showOnline
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = user.displayName,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "@${user.username}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(6.dp))
            val visibleAbout = PrivacyVisibilityResolver.visibleAbout(
                target = user,
                viewerUid = viewerUid,
                viewerFollowingIds = followingIds
            )
            Text(
                text = user.bio.ifBlank { visibleAbout },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                minLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (isFollowing) {
                    OutlinedButton(
                        onClick = onToggleFollow,
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text("Following", maxLines = 1, style = MaterialTheme.typography.labelSmall)
                    }
                } else {
                    Button(
                        onClick = onToggleFollow,
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text("Follow", maxLines = 1, style = MaterialTheme.typography.labelSmall)
                    }
                }
                Button(
                    onClick = onMessageClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("message_user_${user.userId}")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Chat,
                        contentDescription = "Message ${user.displayName}",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
