package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.FeedPost
import com.example.data.PostComment
import com.example.data.PublicProfile
import com.example.ui.components.PulseAvatar
import com.example.ui.components.formatRelativeTimestamp

private enum class CommentSortOrder(val label: String) {
    TOP("Top"),
    NEWEST("Newest"),
    OLDEST("Oldest")
}

private data class FlattenedReply(
    val comment: PostComment,
    val visualDepth: Int,
    val hasNextSibling: Boolean
)

private data class CommentThread(
    val root: PostComment,
    val replies: List<FlattenedReply>
)

private fun resolveRootCommentId(
    target: PostComment,
    commentsById: Map<String, PostComment>
): String {
    if (target.rootCommentId.isNotBlank()) return target.rootCommentId
    var current = target
    val visited = mutableSetOf(current.id)
    while (current.replyToCommentId.isNotBlank()) {
        val parent = commentsById[current.replyToCommentId] ?: return current.replyToCommentId
        if (!visited.add(parent.id)) break
        if (parent.rootCommentId.isNotBlank()) return parent.rootCommentId
        current = parent
    }
    return current.id
}

private fun buildCommentThreads(
    comments: List<PostComment>,
    sortOrder: CommentSortOrder
): List<CommentThread> {
    if (comments.isEmpty()) return emptyList()
    val byId = comments.associateBy { it.id }
    val childrenByParent = comments
        .filter { it.replyToCommentId.isNotBlank() }
        .groupBy { it.replyToCommentId }
        .mapValues { (_, list) ->
            list.sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
        }

    val roots = comments.filter { comment ->
        comment.replyToCommentId.isBlank() || comment.replyToCommentId !in byId
    }

    val sortedRoots = when (sortOrder) {
        CommentSortOrder.TOP -> roots.sortedWith(
            compareByDescending<PostComment> { it.likesCount - it.dislikesCount }
                .thenByDescending { childrenByParent[it.id]?.size ?: 0 }
                .thenByDescending { it.createdAt?.toDate()?.time ?: 0L }
        )
        CommentSortOrder.NEWEST -> roots.sortedByDescending { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
        CommentSortOrder.OLDEST -> roots.sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
    }

    val emitted = mutableSetOf<String>()
    fun collectReplies(parentId: String, depth: Int, out: MutableList<FlattenedReply>) {
        val children = childrenByParent[parentId].orEmpty()
        children.forEachIndexed { idx, child ->
            if (!emitted.add(child.id)) return@forEachIndexed
            val visualDepth = depth.coerceAtMost(2)
            out.add(
                FlattenedReply(
                    comment = child,
                    visualDepth = visualDepth,
                    hasNextSibling = idx < children.lastIndex || !childrenByParent[child.id].isNullOrEmpty()
                )
            )
            collectReplies(child.id, depth + 1, out)
        }
    }

    val threads = mutableListOf<CommentThread>()
    sortedRoots.forEach { root ->
        if (!emitted.add(root.id)) return@forEach
        val replies = mutableListOf<FlattenedReply>()
        collectReplies(root.id, 1, replies)
        // Fix trailing spine line on last reply in thread
        val normalizedReplies = replies.mapIndexed { idx, item ->
            item.copy(hasNextSibling = idx < replies.lastIndex)
        }
        threads.add(CommentThread(root = root, replies = normalizedReplies))
    }

    // Safety net for any cycle/orphan
    comments.forEach { comment ->
        if (emitted.add(comment.id)) {
            threads.add(CommentThread(root = comment, replies = emptyList()))
        }
    }
    return threads
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThreadedCommentsSheet(
    post: FeedPost,
    comments: List<PostComment>,
    directoryById: Map<String, PublicProfile>,
    currentUserId: String,
    onDismiss: () -> Unit,
    onSubmitComment: (post: FeedPost, text: String, replyToCommentId: String, replyToAuthorName: String, rootCommentId: String, onDone: () -> Unit) -> Unit,
    onVoteComment: (post: FeedPost, comment: PostComment, isLike: Boolean) -> Unit,
    onOpenUserProfile: (PublicProfile) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptics = LocalHapticFeedback.current
    var commentInput by remember { mutableStateOf("") }
    var replyingToComment by remember { mutableStateOf<PostComment?>(null) }
    var sortOrder by remember { mutableStateOf(CommentSortOrder.TOP) }
    val expandedThreadIds = remember(post.id) { mutableStateMapOf<String, Boolean>() }
    val quickEmojis = remember { listOf("❤️", "🙌", "🔥", "👏", "😍", "😮", "😂", "😢") }

    val commentsById = remember(comments) { comments.associateBy { it.id } }
    val threads = remember(comments, sortOrder) { buildCommentThreads(comments, sortOrder) }
    val totalCommentsCount = comments.size
    val activeThreadsCount = threads.count { it.replies.isNotEmpty() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Comments",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = when {
                            totalCommentsCount == 0 -> "Start the conversation"
                            activeThreadsCount > 0 -> "$totalCommentsCount comments • $activeThreadsCount ${if (activeThreadsCount == 1) "thread" else "threads"}"
                            else -> "$totalCommentsCount ${if (totalCommentsCount == 1) "comment" else "comments"}"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (post.caption.isNotBlank()) {
                val authorAvatar = directoryById[post.authorId]?.avatarBase64?.ifBlank { post.authorAvatarBase64 }
                    ?: post.authorAvatarBase64
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .testTag("comment_sheet_caption_preview")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PulseAvatar(
                            name = post.authorName.ifBlank { post.authorHandle },
                            colorSeed = post.authorId,
                            avatarBase64 = authorAvatar,
                            size = 28.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "@${post.authorHandle}",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = post.caption,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (comments.size >= 2) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CommentSortOrder.entries.forEach { order ->
                        val selected = sortOrder == order
                        FilterChip(
                            selected = selected,
                            onClick = { sortOrder = order },
                            label = {
                                Text(
                                    text = order.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier.testTag("comment_sort_${order.name.lowercase()}")
                        )
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(8.dp))
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 200.dp, max = 420.dp),
                contentPadding = PaddingValues(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (threads.isEmpty()) {
                    item(key = "no_comments") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 36.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Forum,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier.size(34.dp)
                            )
                            Text(
                                text = "Be the first to leave a comment.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    items(threads, key = { it.root.id }) { thread ->
                        // Default small threads (<= 2 replies) expanded, larger threads collapsed until tapped
                        val defaultExpanded = thread.replies.size <= 2
                        val isExpanded = expandedThreadIds[thread.root.id] ?: defaultExpanded

                        Column(modifier = Modifier.fillMaxWidth()) {
                            CommentNodeRow(
                                comment = thread.root,
                                postAuthorId = post.authorId,
                                currentUserId = currentUserId,
                                directoryById = directoryById,
                                isReply = false,
                                visualDepth = 0,
                                hasNextSibling = thread.replies.isNotEmpty() && isExpanded,
                                onVote = { isLike -> onVoteComment(post, thread.root, isLike) },
                                onReply = { replyingToComment = thread.root },
                                onOpenProfile = { profile ->
                                    onDismiss()
                                    onOpenUserProfile(profile)
                                }
                            )

                            if (thread.replies.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .padding(start = 46.dp, top = 2.dp, bottom = 2.dp)
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            expandedThreadIds[thread.root.id] = !isExpanded
                                        }
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                        .testTag("thread_toggle_${thread.root.id}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(18.dp)
                                            .height(1.5.dp)
                                            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                                    )
                                    Text(
                                        text = if (isExpanded) {
                                            "Hide ${if (thread.replies.size == 1) "reply" else "${thread.replies.size} replies"}"
                                        } else {
                                            "View ${thread.replies.size} ${if (thread.replies.size == 1) "reply" else "replies"}"
                                        },
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Icon(
                                        imageVector = if (isExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                        contentDescription = if (isExpanded) "Collapse replies" else "Expand replies",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }

                                AnimatedVisibility(
                                    visible = isExpanded,
                                    enter = expandVertically(
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioLowBouncy,
                                            stiffness = Spring.StiffnessMedium
                                        )
                                    ) + fadeIn(tween(180)),
                                    exit = shrinkVertically(tween(160)) + fadeOut(tween(120))
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        thread.replies.forEach { replyItem ->
                                            CommentNodeRow(
                                                comment = replyItem.comment,
                                                postAuthorId = post.authorId,
                                                currentUserId = currentUserId,
                                                directoryById = directoryById,
                                                isReply = true,
                                                visualDepth = replyItem.visualDepth,
                                                hasNextSibling = replyItem.hasNextSibling,
                                                onVote = { isLike -> onVoteComment(post, replyItem.comment, isLike) },
                                                onReply = { replyingToComment = replyItem.comment },
                                                onOpenProfile = { profile ->
                                                    onDismiss()
                                                    onOpenUserProfile(profile)
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = replyingToComment != null,
                enter = expandVertically(tween(180)) + fadeIn(tween(150)),
                exit = shrinkVertically(tween(140)) + fadeOut(tween(110))
            ) {
                replyingToComment?.let { replyTarget ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Replying to @${replyTarget.authorHandle}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = replyTarget.text,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { replyingToComment = null },
                                modifier = Modifier.testTag("cancel_reply_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Cancel reply",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.18f))

            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("comment_quick_emoji_bar"),
                horizontalArrangement = Arrangement.SpaceBetween,
                contentPadding = PaddingValues(vertical = 2.dp)
            ) {
                items(quickEmojis, key = { it }) { emoji ->
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (commentInput.length + emoji.length <= 500) {
                                    commentInput += emoji
                                }
                            }
                            .padding(horizontal = 4.dp, vertical = 6.dp)
                            .testTag("comment_quick_emoji_$emoji")
                    ) {
                        Text(
                            text = emoji,
                            fontSize = 22.sp
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = commentInput,
                    onValueChange = { if (it.length <= 500) commentInput = it },
                    placeholder = {
                        Text(
                            if (replyingToComment != null) "Reply to @${replyingToComment?.authorHandle}..."
                            else "Add a comment...",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("comment_input")
                )
                Spacer(modifier = Modifier.width(6.dp))
                IconButton(
                    onClick = {
                        val trimmed = commentInput.trim()
                        if (trimmed.isNotEmpty()) {
                            val target = replyingToComment
                            val rootId = if (target != null) {
                                resolveRootCommentId(target, commentsById)
                            } else {
                                ""
                            }
                            onSubmitComment(
                                post,
                                trimmed,
                                target?.id.orEmpty(),
                                target?.authorHandle.orEmpty(),
                                rootId
                            ) {
                                if (rootId.isNotBlank()) {
                                    expandedThreadIds[rootId] = true
                                }
                                commentInput = ""
                                replyingToComment = null
                            }
                        }
                    },
                    enabled = commentInput.isNotBlank(),
                    modifier = Modifier.testTag("submit_comment_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Post comment",
                        tint = if (commentInput.isNotBlank()) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                    )
                }
            }
        }
    }
}

@Composable
private fun CommentNodeRow(
    comment: PostComment,
    postAuthorId: String,
    currentUserId: String,
    directoryById: Map<String, PublicProfile>,
    isReply: Boolean,
    visualDepth: Int,
    hasNextSibling: Boolean,
    onVote: (Boolean) -> Unit,
    onReply: () -> Unit,
    onOpenProfile: (PublicProfile) -> Unit
) {
    val isLiked = currentUserId in comment.likedByUids
    val isDisliked = currentUserId in comment.dislikedByUids
    val isPostAuthor = comment.authorId == postAuthorId
    val lineColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.38f)

    val commenterProfile = directoryById[comment.authorId] ?: PublicProfile(
        userId = comment.authorId,
        displayName = comment.authorName,
        username = comment.authorHandle,
        avatarBase64 = comment.authorAvatarBase64
    )

    val leadingIndent = when {
        !isReply -> 0.dp
        visualDepth >= 2 -> 56.dp
        else -> 32.dp
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .padding(start = leadingIndent),
        verticalAlignment = Alignment.Top
    ) {
        if (isReply) {
            Canvas(
                modifier = Modifier
                    .width(20.dp)
                    .fillMaxHeight()
            ) {
                val stemX = size.width * 0.25f
                val branchY = 16.dp.toPx().coerceAtMost(size.height * 0.5f)
                val path = Path().apply {
                    moveTo(stemX, 0f)
                    lineTo(stemX, branchY - 6.dp.toPx())
                    quadraticTo(stemX, branchY, stemX + 6.dp.toPx(), branchY)
                    lineTo(size.width - 2.dp.toPx(), branchY)
                }
                drawPath(
                    path = path,
                    color = lineColor,
                    style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
                )
                if (hasNextSibling) {
                    drawLine(
                        color = lineColor,
                        start = Offset(stemX, branchY - 6.dp.toPx()),
                        end = Offset(stemX, size.height),
                        strokeWidth = 1.6.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                PulseAvatar(
                    name = comment.authorName,
                    colorSeed = comment.authorId,
                    avatarBase64 = directoryById[comment.authorId]?.avatarBase64 ?: comment.authorAvatarBase64,
                    size = if (isReply) 28.dp else 36.dp,
                    modifier = Modifier.clickable { onOpenProfile(commenterProfile) }
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "@${comment.authorHandle}",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.clickable { onOpenProfile(commenterProfile) }
                            )
                            if (isPostAuthor) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = CircleShape
                                ) {
                                    Text(
                                        text = "Author",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = formatRelativeTimestamp(comment.createdAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (comment.replyToAuthorName.isNotBlank()) {
                        Text(
                            text = "↪ @${comment.replyToAuthorName}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 1.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = comment.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onVote(true) }
                                .padding(horizontal = 8.dp, vertical = 8.dp)
                                .testTag("comment_like_${comment.id}")
                        ) {
                            Icon(
                                imageVector = if (isLiked) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp,
                                contentDescription = "Like comment",
                                tint = if (isLiked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                            if (comment.likesCount > 0) {
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "${comment.likesCount}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isLiked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onVote(false) }
                                .padding(horizontal = 8.dp, vertical = 8.dp)
                                .testTag("comment_dislike_${comment.id}")
                        ) {
                            Icon(
                                imageVector = if (isDisliked) Icons.Filled.ThumbDown else Icons.Outlined.ThumbDown,
                                contentDescription = "Dislike comment",
                                tint = if (isDisliked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                            if (comment.dislikesCount > 0) {
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "${comment.dislikesCount}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isDisliked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onReply() }
                                .padding(horizontal = 8.dp, vertical = 8.dp)
                                .testTag("comment_reply_${comment.id}")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Reply,
                                contentDescription = "Reply to comment",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Reply",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
