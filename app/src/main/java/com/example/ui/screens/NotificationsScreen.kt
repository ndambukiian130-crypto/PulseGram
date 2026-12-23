package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ActivityNotification
import com.example.data.ActivityNotificationType
import com.example.data.FeedPost
import com.example.data.PublicProfile
import com.example.ui.components.PulseAvatar
import com.example.ui.components.PulseMediaImage
import com.example.ui.components.formatRelativeTimestamp
import com.example.ui.theme.PulseCoral

enum class ActivityFilter(val labelRes: Int, val tagKey: String) {
    ALL(R.string.notifications_filter_all, "all"),
    LIKES(R.string.notifications_filter_likes, "likes"),
    COMMENTS(R.string.notifications_filter_comments, "comments"),
    FOLLOWS(R.string.notifications_filter_follows, "follows")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(
    notifications: List<ActivityNotification>,
    posts: List<FeedPost>,
    directory: List<PublicProfile>,
    followingIds: Set<String>,
    onBack: () -> Unit,
    onMarkRead: (ActivityNotification) -> Unit,
    onMarkAllRead: () -> Unit,
    onDelete: (ActivityNotification) -> Unit,
    onToggleFollow: (PublicProfile) -> Unit,
    onOpenNotification: (ActivityNotification) -> Unit
) {
    BackHandler(onBack = onBack)

    var selectedFilter by rememberSaveable { mutableStateOf(ActivityFilter.ALL) }

    val postsById = remember(posts) { posts.associateBy { it.id } }
    val directoryById = remember(directory) { directory.associateBy { it.userId } }

    val filtered = remember(notifications, selectedFilter) {
        when (selectedFilter) {
            ActivityFilter.ALL -> notifications
            ActivityFilter.LIKES -> notifications.filter {
                it.notificationType == ActivityNotificationType.LIKE ||
                    it.notificationType == ActivityNotificationType.STORY_REACTION
            }
            ActivityFilter.COMMENTS -> notifications.filter {
                it.notificationType == ActivityNotificationType.COMMENT ||
                    it.notificationType == ActivityNotificationType.REPLY
            }
            ActivityFilter.FOLLOWS -> notifications.filter {
                it.notificationType == ActivityNotificationType.FOLLOW
            }
        }
    }

    val unreadCount = remember(notifications) { notifications.count { !it.read } }
    val newHighlights = remember(filtered) { filtered.filter { !it.read } }
    val earlierHighlights = remember(filtered) { filtered.filter { it.read } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("notifications_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.notifications_title),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        AnimatedVisibility(visible = unreadCount > 0) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = stringResource(R.string.notifications_unread_count, unreadCount),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                },
                actions = {
                    if (unreadCount > 0) {
                        TextButton(
                            onClick = onMarkAllRead,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("notifications_mark_all_read_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DoneAll,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.notifications_mark_all_read),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
            ) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(ActivityFilter.entries) { filter ->
                        val selected = selectedFilter == filter
                        FilterChip(
                            selected = selected,
                            onClick = { selectedFilter = filter },
                            label = { Text(stringResource(filter.labelRes)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("notifications_filter_${filter.tagKey}")
                        )
                    }
                }

                if (filtered.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.size(72.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.NotificationsNone,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                            }
                            Text(
                                text = stringResource(R.string.notifications_empty_title),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onBackground,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = stringResource(R.string.notifications_empty_body),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("notifications_list"),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (newHighlights.isNotEmpty()) {
                            item(key = "section_new") {
                                SectionHeader(
                                    title = stringResource(R.string.notifications_section_new),
                                    accent = MaterialTheme.colorScheme.primary
                                )
                            }
                            items(newHighlights, key = { "new_${it.id}" }) { item ->
                                val actorProfile = directoryById[item.actorUid] ?: PublicProfile(
                                    userId = item.actorUid,
                                    displayName = item.actorName.ifBlank { "Pulse User" },
                                    username = item.actorHandle,
                                    avatarBase64 = item.actorAvatarBase64
                                )
                                ActivityHighlightCard(
                                    item = item,
                                    actorAvatarBase64 = actorProfile.avatarBase64.ifBlank { item.actorAvatarBase64 },
                                    linkedPost = postsById[item.targetId],
                                    isFollowingActor = item.actorUid in followingIds,
                                    onClick = {
                                        onMarkRead(item)
                                        onOpenNotification(item)
                                    },
                                    onToggleFollow = { onToggleFollow(actorProfile) },
                                    onDelete = { onDelete(item) }
                                )
                            }
                        }

                        if (earlierHighlights.isNotEmpty()) {
                            item(key = "section_earlier") {
                                Spacer(modifier = Modifier.height(if (newHighlights.isNotEmpty()) 6.dp else 0.dp))
                                SectionHeader(
                                    title = stringResource(R.string.notifications_section_earlier),
                                    accent = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            items(earlierHighlights, key = { "earlier_${it.id}" }) { item ->
                                val actorProfile = directoryById[item.actorUid] ?: PublicProfile(
                                    userId = item.actorUid,
                                    displayName = item.actorName.ifBlank { "Pulse User" },
                                    username = item.actorHandle,
                                    avatarBase64 = item.actorAvatarBase64
                                )
                                ActivityHighlightCard(
                                    item = item,
                                    actorAvatarBase64 = actorProfile.avatarBase64.ifBlank { item.actorAvatarBase64 },
                                    linkedPost = postsById[item.targetId],
                                    isFollowingActor = item.actorUid in followingIds,
                                    onClick = { onOpenNotification(item) },
                                    onToggleFollow = { onToggleFollow(actorProfile) },
                                    onDelete = { onDelete(item) }
                                )
                            }
                        }

                        item(key = "bottom_spacer") {
                            Spacer(modifier = Modifier.height(24.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    accent: Color
) {
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
        color = accent,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
    )
}

@Composable
private fun ActivityHighlightCard(
    item: ActivityNotification,
    actorAvatarBase64: String,
    linkedPost: FeedPost?,
    isFollowingActor: Boolean,
    onClick: () -> Unit,
    onToggleFollow: () -> Unit,
    onDelete: () -> Unit
) {
    val type = item.notificationType
    val badgeSpec = when (type) {
        ActivityNotificationType.LIKE -> BadgeSpec(
            icon = Icons.Filled.Favorite,
            bg = PulseCoral,
            tint = Color.White,
            actionPhrase = " liked your post"
        )
        ActivityNotificationType.COMMENT -> BadgeSpec(
            icon = Icons.Filled.ChatBubble,
            bg = MaterialTheme.colorScheme.primary,
            tint = MaterialTheme.colorScheme.onPrimary,
            actionPhrase = " commented on your post"
        )
        ActivityNotificationType.REPLY -> BadgeSpec(
            icon = Icons.AutoMirrored.Filled.Reply,
            bg = MaterialTheme.colorScheme.secondary,
            tint = MaterialTheme.colorScheme.onSecondary,
            actionPhrase = " replied on your post"
        )
        ActivityNotificationType.FOLLOW -> BadgeSpec(
            icon = Icons.Filled.PersonAdd,
            bg = MaterialTheme.colorScheme.tertiary,
            tint = MaterialTheme.colorScheme.onTertiary,
            actionPhrase = " started following you"
        )
        ActivityNotificationType.STORY_REACTION -> BadgeSpec(
            icon = Icons.Filled.AutoAwesome,
            bg = MaterialTheme.colorScheme.secondary,
            tint = MaterialTheme.colorScheme.onSecondary,
            actionPhrase = " reacted to your story"
        )
    }

    val cardColor = if (!item.read) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.24f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val cardBorder = if (!item.read) {
        BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cardColor,
        border = cardBorder,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("notification_card_${item.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.size(50.dp)) {
                PulseAvatar(
                    name = item.actorName.ifBlank { "Pulse User" },
                    avatarBase64 = actorAvatarBase64,
                    size = 46.dp
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(22.dp)
                        .background(badgeSpec.bg, CircleShape)
                        .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
                ) {
                    Icon(
                        imageVector = badgeSpec.icon,
                        contentDescription = null,
                        tint = badgeSpec.tint,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                            append(item.actorName.ifBlank { "Pulse User" })
                        }
                        append(badgeSpec.actionPhrase)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                val snippet = item.targetSnippet.trim()
                if (snippet.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    val displaySnippet = when (type) {
                        ActivityNotificationType.COMMENT, ActivityNotificationType.REPLY -> "\"$snippet\""
                        ActivityNotificationType.STORY_REACTION -> snippet
                        else -> snippet
                    }
                    Text(
                        text = displaySnippet,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (!item.read) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(MaterialTheme.colorScheme.primary, CircleShape)
                        )
                    }
                    Text(
                        text = formatRelativeTimestamp(item.createdAt ?: item.updatedAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            when {
                type == ActivityNotificationType.FOLLOW -> {
                    if (isFollowingActor) {
                        OutlinedButton(
                            onClick = onToggleFollow,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("notification_follow_btn_${item.actorUid}")
                        ) {
                            Text(
                                text = stringResource(R.string.notifications_following),
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    } else {
                        Button(
                            onClick = onToggleFollow,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("notification_follow_btn_${item.actorUid}")
                        ) {
                            Text(
                                text = stringResource(R.string.notifications_follow_back),
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
                linkedPost != null && linkedPost.imageBase64.isNotBlank() -> {
                    PulseMediaImage(
                        imageBase64 = linkedPost.imageBase64,
                        contentDescription = "Referenced post thumbnail",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                }
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("notification_delete_${item.id}")
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.notifications_delete_desc),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

private data class BadgeSpec(
    val icon: ImageVector,
    val bg: Color,
    val tint: Color,
    val actionPhrase: String
)

@Composable
fun NotificationsBellButton(
    unreadCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    androidx.compose.material3.BadgedBox(
        badge = {
            if (unreadCount > 0) {
                androidx.compose.material3.Badge(
                    containerColor = PulseCoral,
                    contentColor = Color.White
                ) {
                    Text(
                        text = if (unreadCount > 99) "99+" else "$unreadCount",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        },
        modifier = modifier
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier.testTag("open_notifications_button")
        ) {
            Icon(
                imageVector = if (unreadCount > 0) {
                    androidx.compose.material.icons.Icons.Filled.Notifications
                } else {
                    Icons.Filled.NotificationsNone
                },
                contentDescription = stringResource(R.string.notifications_open_desc),
                tint = if (unreadCount > 0) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

