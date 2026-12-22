package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.FeedPost
import com.example.ui.components.PulseMediaImage
import com.example.ui.components.formatRelativeTimestamp

private val PRESET_SAVED_TAGS = listOf("favorites", "inspiration", "travel", "food", "work", "later")
private val HASHTAG_REGEX = Regex("#([A-Za-z0-9_]{1,24})")
private const val FILTER_ALL = "__all__"
private const val FILTER_UNTAGGED = "__untagged__"

private fun extractHashtags(caption: String): List<String> {
    if (caption.isBlank()) return emptyList()
    return HASHTAG_REGEX.findAll(caption)
        .map { it.groupValues[1].lowercase() }
        .distinct()
        .toList()
}

private fun tagsForPost(post: FeedPost, customTagsMap: Map<String, List<String>>): List<String> {
    val custom = customTagsMap[post.id].orEmpty()
    val captionTags = extractHashtags(post.caption)
    return (custom + captionTags).distinct()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedPostsCollectionSheet(
    savedPosts: List<FeedPost>,
    savedPostTags: Map<String, List<String>> = emptyMap(),
    onDismiss: () -> Unit,
    onOpenPost: (FeedPost) -> Unit,
    onRemoveBookmark: (FeedPost) -> Unit,
    onUpdatePostTags: (postId: String, tags: List<String>) -> Unit = { _, _ -> }
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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
                .padding(bottom = 16.dp)
        ) {
            PrivateSavedCollectionBody(
                savedPosts = savedPosts,
                savedPostTags = savedPostTags,
                fullHeightTab = false,
                onOpenPost = { post ->
                    onDismiss()
                    onOpenPost(post)
                },
                onRemoveBookmark = onRemoveBookmark,
                onUpdatePostTags = onUpdatePostTags,
                onCloseSheet = onDismiss
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PrivateSavedCollectionBody(
    savedPosts: List<FeedPost>,
    savedPostTags: Map<String, List<String>> = emptyMap(),
    fullHeightTab: Boolean = false,
    onOpenPost: (FeedPost) -> Unit,
    onRemoveBookmark: (FeedPost) -> Unit,
    onUpdatePostTags: (postId: String, tags: List<String>) -> Unit = { _, _ -> },
    onCloseSheet: (() -> Unit)? = null,
    onBrowseFeed: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var isGridView by remember { mutableStateOf(true) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedTagFilter by remember { mutableStateOf(FILTER_ALL) }
    var taggingPost by remember { mutableStateOf<FeedPost?>(null) }

    val availableTagCounts = remember(savedPosts, savedPostTags) {
        val counts = linkedMapOf<String, Int>()
        savedPosts.forEach { post ->
            tagsForPost(post, savedPostTags).forEach { tag ->
                counts[tag] = (counts[tag] ?: 0) + 1
            }
        }
        counts.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
    }

    val untaggedCount = remember(savedPosts, savedPostTags) {
        savedPosts.count { post -> tagsForPost(post, savedPostTags).isEmpty() }
    }

    val filteredPosts = remember(savedPosts, savedPostTags, searchQuery, selectedTagFilter) {
        val q = searchQuery.trim().lowercase()
        savedPosts.filter { post ->
            val postTags = tagsForPost(post, savedPostTags)
            val matchesTag = when (selectedTagFilter) {
                FILTER_ALL -> true
                FILTER_UNTAGGED -> postTags.isEmpty()
                else -> selectedTagFilter in postTags
            }
            val matchesQuery = q.isEmpty() ||
                post.caption.lowercase().contains(q) ||
                post.authorHandle.lowercase().contains(q.removePrefix("@")) ||
                post.authorName.lowercase().contains(q) ||
                post.location.lowercase().contains(q) ||
                postTags.any { it.contains(q.removePrefix("#")) }
            matchesTag && matchesQuery
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("private_saved_collection_body")
    ) {
        val listModifier = if (fullHeightTab) {
            Modifier.fillMaxWidth().weight(1f, fill = false)
        } else {
            Modifier.fillMaxWidth().heightIn(min = 180.dp, max = 430.dp)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .padding(8.dp)
                            .size(20.dp)
                    )
                }
                Column {
                    Text(
                        text = "Private Collection",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val countLabel = if (filteredPosts.size == savedPosts.size) {
                        "Private — visible only to you • ${savedPosts.size} ${if (savedPosts.size == 1) "saved post" else "saved posts"}"
                    } else {
                        "${filteredPosts.size} of ${savedPosts.size} shown"
                    }
                    Text(
                        text = countLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (savedPosts.isNotEmpty()) {
                    IconButton(
                        onClick = { isGridView = true },
                        modifier = Modifier.testTag("saved_view_grid")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.GridView,
                            contentDescription = "Grid view",
                            tint = if (isGridView) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = { isGridView = false },
                        modifier = Modifier.testTag("saved_view_list")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ViewList,
                            contentDescription = "List view",
                            tint = if (!isGridView) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (onCloseSheet != null) {
                    IconButton(
                        onClick = onCloseSheet,
                        modifier = Modifier.testTag("saved_sheet_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close sheet"
                        )
                    }
                }
            }
        }

        if (savedPosts.isNotEmpty()) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text(
                        text = "Search caption, @user, location, or #tag...",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.testTag("saved_search_clear")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Clear search"
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .testTag("saved_search_input")
            )

            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item(key = FILTER_ALL) {
                    FilterChip(
                        selected = selectedTagFilter == FILTER_ALL,
                        onClick = { selectedTagFilter = FILTER_ALL },
                        label = { Text("All (${savedPosts.size})") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.testTag("saved_filter_all")
                    )
                }
                items(availableTagCounts, key = { it.key }) { (tag, count) ->
                    FilterChip(
                        selected = selectedTagFilter == tag,
                        onClick = {
                            selectedTagFilter = if (selectedTagFilter == tag) FILTER_ALL else tag
                        },
                        label = { Text("#$tag ($count)") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Tag,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.testTag("saved_filter_tag_$tag")
                    )
                }
                if (untaggedCount > 0 && availableTagCounts.isNotEmpty()) {
                    item(key = FILTER_UNTAGGED) {
                        FilterChip(
                            selected = selectedTagFilter == FILTER_UNTAGGED,
                            onClick = {
                                selectedTagFilter = if (selectedTagFilter == FILTER_UNTAGGED) FILTER_ALL else FILTER_UNTAGGED
                            },
                            label = { Text("Untagged ($untaggedCount)") },
                            modifier = Modifier.testTag("saved_filter_untagged")
                        )
                    }
                }
            }
        } else {
            Spacer(modifier = Modifier.height(10.dp))
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

        if (savedPosts.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = if (fullHeightTab) 56.dp else 40.dp, horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .padding(16.dp)
                            .size(36.dp)
                    )
                }
                Text(
                    text = "Your private collection is empty",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Tap the bookmark icon on any photo post to save it here. Private collections are visible only to you.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                if (onBrowseFeed != null) {
                    OutlinedButton(
                        onClick = onBrowseFeed,
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .testTag("saved_browse_feed_button")
                    ) {
                        Text("Browse Photo Feed")
                    }
                }
            }
        } else if (filteredPosts.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 36.dp, horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.size(40.dp)
                )
                Text(
                    text = "No matching saved posts",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Try a different keyword or clear the active tag filter.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                OutlinedButton(
                    onClick = {
                        searchQuery = ""
                        selectedTagFilter = FILTER_ALL
                    },
                    modifier = Modifier.testTag("saved_clear_filters_button")
                ) {
                    Text("Clear filters")
                }
            }
        } else if (isGridView) {
            val rows = remember(filteredPosts) { filteredPosts.chunked(3) }
            LazyColumn(
                modifier = listModifier,
                contentPadding = PaddingValues(vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(rows.size) { rowIdx ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        rows[rowIdx].forEach { post ->
                            val customTags = savedPostTags[post.id].orEmpty()
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        onOpenPost(post)
                                    }
                                    .testTag("saved_grid_item_${post.id}")
                            ) {
                                PulseMediaImage(
                                    imageBase64 = post.imageBase64,
                                    contentDescription = post.caption.ifBlank { "Saved post by @${post.authorHandle}" },
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.matchParentSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.48f))
                                ) {
                                    IconButton(
                                        onClick = { onRemoveBookmark(post) },
                                        modifier = Modifier.testTag("unbookmark_grid_${post.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Bookmark,
                                            contentDescription = "Remove bookmark",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(4.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.55f))
                                ) {
                                    IconButton(
                                        onClick = { taggingPost = post },
                                        modifier = Modifier.testTag("manage_tags_grid_${post.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Label,
                                            contentDescription = "Organize tags",
                                            tint = if (customTags.isNotEmpty()) MaterialTheme.colorScheme.primary else Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                        repeat(3 - rows[rowIdx].size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = listModifier,
                contentPadding = PaddingValues(vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filteredPosts, key = { it.id }) { post ->
                    val allTags = tagsForPost(post, savedPostTags)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                onOpenPost(post)
                            }
                            .testTag("saved_list_item_${post.id}")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                PulseMediaImage(
                                    imageBase64 = post.imageBase64,
                                    contentDescription = post.caption.ifBlank { "Saved post" },
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "@${post.authorHandle}",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = post.caption.ifBlank { "Photo post" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val metaText = if (post.location.isNotBlank()) {
                                        "${post.location} • ${formatRelativeTimestamp(post.createdAt)}"
                                    } else {
                                        formatRelativeTimestamp(post.createdAt)
                                    }
                                    Text(
                                        text = metaText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    IconButton(
                                        onClick = { taggingPost = post },
                                        modifier = Modifier.testTag("manage_tags_list_${post.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Label,
                                            contentDescription = "Organize tags",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(
                                        onClick = { onRemoveBookmark(post) },
                                        modifier = Modifier.testTag("unbookmark_list_${post.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Bookmark,
                                            contentDescription = "Remove bookmark",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                            if (allTags.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    allTags.take(4).forEach { tag ->
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .clickable {
                                                    selectedTagFilter = tag
                                                }
                                        ) {
                                            Surface(
                                                shape = CircleShape,
                                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                            ) {
                                                Text(
                                                    text = "#$tag",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                    }
                                    if (allTags.size > 4) {
                                        Text(
                                            text = "+${allTags.size - 4}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.align(Alignment.CenterVertically)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    taggingPost?.let { post ->
        ManageSavedPostTagsDialog(
            post = post,
            initialTags = savedPostTags[post.id].orEmpty(),
            onDismiss = { taggingPost = null },
            onSaveTags = { nextTags ->
                onUpdatePostTags(post.id, nextTags)
                taggingPost = null
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ManageSavedPostTagsDialog(
    post: FeedPost,
    initialTags: List<String>,
    onDismiss: () -> Unit,
    onSaveTags: (List<String>) -> Unit
) {
    val selectedTags = remember(post.id) { mutableStateListOf<String>().apply { addAll(initialTags) } }
    var customInput by remember { mutableStateOf("") }

    fun addTag(raw: String) {
        val clean = raw.trim().removePrefix("#").lowercase().replace(" ", "_").take(24)
        if (clean.isNotEmpty() && clean !in selectedTags && selectedTags.size < 10) {
            selectedTags.add(clean)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Organize Tags",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Add up to 10 tags to organize @${post.authorHandle}'s post in your collection.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = customInput,
                        onValueChange = { if (it.length <= 24) customInput = it },
                        placeholder = { Text("New tag...") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("custom_saved_tag_input")
                    )
                    IconButton(
                        onClick = {
                            addTag(customInput)
                            customInput = ""
                        },
                        enabled = customInput.isNotBlank() && selectedTags.size < 10,
                        modifier = Modifier.testTag("add_custom_saved_tag_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "Add tag",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                if (selectedTags.isNotEmpty()) {
                    Text(
                        text = "Selected (${selectedTags.size}/10)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        selectedTags.forEach { tag ->
                            InputChip(
                                selected = true,
                                onClick = { selectedTags.remove(tag) },
                                label = { Text("#$tag") },
                                trailingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Remove $tag",
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            )
                        }
                    }
                }

                Text(
                    text = "Quick tags",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    PRESET_SAVED_TAGS.forEach { preset ->
                        val active = preset in selectedTags
                        FilterChip(
                            selected = active,
                            onClick = {
                                if (active) selectedTags.remove(preset) else addTag(preset)
                            },
                            label = { Text("#$preset") },
                            modifier = Modifier.testTag("preset_tag_$preset")
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (customInput.isNotBlank()) addTag(customInput)
                    onSaveTags(selectedTags.toList())
                },
                modifier = Modifier.testTag("save_post_tags_button")
            ) {
                Text("Save Tags")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
