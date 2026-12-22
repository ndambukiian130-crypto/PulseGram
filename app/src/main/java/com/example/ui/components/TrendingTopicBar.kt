package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.HashtagDiscovery
import com.example.data.TrendingTopic
import com.example.ui.theme.PulseCoral

enum class TopicCountMode {
    COMBINED,
    POSTS_ONLY,
    STORIES_ONLY
}

@Composable
fun TrendingTopicBar(
    topics: List<TrendingTopic>,
    selectedHashtag: String?,
    searchQuery: String,
    totalItemCount: Int,
    filteredItemCount: Int,
    countMode: TopicCountMode,
    testTagPrefix: String,
    onSelectHashtag: (String?) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    var searchExpanded by rememberSaveable(testTagPrefix) { mutableStateOf(false) }
    val normalizedSelected = selectedHashtag?.let(HashtagDiscovery::normalizeTag)?.takeIf { it.isNotEmpty() }
    val hasActiveFilter = normalizedSelected != null || searchQuery.isNotBlank()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("${testTagPrefix}_trending_topic_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.trending_topics_title),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
                if (hasActiveFilter) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = "$filteredItemCount/$totalItemCount",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (hasActiveFilter) {
                    TextButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            searchExpanded = false
                            onClearAll()
                        },
                        modifier = Modifier.testTag("${testTagPrefix}_clear_hashtag_filter")
                    ) {
                        Text(stringResource(R.string.clear_filter_label))
                    }
                }
                IconButton(
                    onClick = {
                        searchExpanded = !searchExpanded
                        if (!searchExpanded && searchQuery.isNotEmpty()) {
                            onSearchQueryChange("")
                        }
                    },
                    modifier = Modifier.testTag("${testTagPrefix}_hashtag_search_toggle")
                ) {
                    Icon(
                        imageVector = if (searchExpanded) Icons.Filled.Close else Icons.Filled.Search,
                        contentDescription = if (searchExpanded) "Close hashtag search" else "Search hashtags",
                        tint = if (searchExpanded || searchQuery.isNotBlank()) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = searchExpanded || searchQuery.isNotBlank(),
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = {
                    Text(
                        text = stringResource(R.string.hashtag_search_placeholder),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Tag,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { onSearchQueryChange("") },
                            modifier = Modifier.testTag("${testTagPrefix}_hashtag_search_clear")
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear hashtag filter")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .testTag("${testTagPrefix}_hashtag_search_input")
            )
        }

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item(key = "topic_all") {
                val allSelected = normalizedSelected == null && searchQuery.isBlank()
                TopicFilterPill(
                    label = stringResource(R.string.all_topics_pill),
                    count = totalItemCount,
                    selected = allSelected,
                    isHot = false,
                    showLeadingTag = false,
                    testTag = "${testTagPrefix}_topic_pill_all",
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onClearAll()
                    }
                )
            }

            if (normalizedSelected != null && topics.none { it.tag == normalizedSelected }) {
                item(key = "topic_custom_$normalizedSelected") {
                    TopicFilterPill(
                        label = normalizedSelected,
                        count = filteredItemCount,
                        selected = true,
                        isHot = false,
                        showLeadingTag = true,
                        testTag = "${testTagPrefix}_topic_pill_$normalizedSelected",
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectHashtag(null)
                        }
                    )
                }
            }

            items(topics, key = { it.tag }) { topic ->
                val isSelected = normalizedSelected == topic.tag
                val pillCount = when (countMode) {
                    TopicCountMode.COMBINED -> topic.totalCount
                    TopicCountMode.POSTS_ONLY -> topic.postCount
                    TopicCountMode.STORIES_ONLY -> topic.storyCount
                }
                TopicFilterPill(
                    label = topic.tag,
                    count = pillCount,
                    selected = isSelected,
                    isHot = topic.isHot,
                    showLeadingTag = true,
                    testTag = "${testTagPrefix}_topic_pill_${topic.tag}",
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectHashtag(if (isSelected) null else topic.tag)
                    }
                )
            }

            if (topics.isEmpty() && normalizedSelected == null && !searchExpanded) {
                item(key = "topic_empty_hint") {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .clickable { searchExpanded = true }
                            .testTag("${testTagPrefix}_empty_topics_search_pill")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Tag,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = stringResource(R.string.no_hashtags_yet_hint),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopicFilterPill(
    label: String,
    count: Int,
    selected: Boolean,
    isHot: Boolean,
    showLeadingTag: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val containerBrush = if (selected) {
        Brush.horizontalGradient(
            listOf(
                MaterialTheme.colorScheme.primary,
                MaterialTheme.colorScheme.secondary
            )
        )
    } else {
        Brush.horizontalGradient(
            listOf(
                MaterialTheme.colorScheme.surfaceContainer,
                MaterialTheme.colorScheme.surfaceContainerHigh
            )
        )
    }

    val contentColor = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
    val borderColor = if (selected) {
        Color.Transparent
    } else if (isHot) {
        PulseCoral.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    }

    Surface(
        shape = CircleShape,
        color = Color.Transparent,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = if (selected) 3.dp else 0.dp,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .background(containerBrush, CircleShape)
            .clickable(onClick = onClick)
            .semantics {
                contentDescription = if (showLeadingTag) "Filter by #$label ($count)" else "$label ($count)"
            }
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            if (isHot) {
                Icon(
                    imageVector = Icons.Filled.LocalFireDepartment,
                    contentDescription = null,
                    tint = if (selected) Color.White else PulseCoral,
                    modifier = Modifier.size(15.dp)
                )
            } else if (showLeadingTag) {
                Icon(
                    imageVector = Icons.Filled.Tag,
                    contentDescription = null,
                    tint = if (selected) Color.White else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp)
                )
            }

            Text(
                text = if (showLeadingTag) "#$label" else label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected || isHot) FontWeight.Bold else FontWeight.Medium
                ),
                color = contentColor,
                maxLines = 1
            )

            if (count > 0) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (selected) Color.White.copy(alpha = 0.22f)
                            else MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                        )
                        .padding(horizontal = 6.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = count.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (selected) Color.White else MaterialTheme.colorScheme.primary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun QuickHashtagSuggestionRow(
    suggestedTags: List<String>,
    currentText: String,
    darkSurface: Boolean = false,
    testTagPrefix: String,
    onTagTap: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeTags = HashtagDiscovery.extractHashtags(currentText)
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items(suggestedTags, key = { it }) { tag ->
            val alreadyAdded = tag in activeTags
            Surface(
                shape = CircleShape,
                color = when {
                    alreadyAdded && darkSurface -> MaterialTheme.colorScheme.primary
                    alreadyAdded -> MaterialTheme.colorScheme.primaryContainer
                    darkSurface -> Color.White.copy(alpha = 0.16f)
                    else -> MaterialTheme.colorScheme.surfaceContainer
                },
                border = BorderStroke(
                    1.dp,
                    when {
                        alreadyAdded -> MaterialTheme.colorScheme.primary
                        darkSurface -> Color.White.copy(alpha = 0.35f)
                        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                    }
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .clickable(enabled = !alreadyAdded) { onTagTap(tag) }
                    .testTag("${testTagPrefix}_tag_chip_$tag")
            ) {
                Text(
                    text = "#$tag",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (alreadyAdded) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = when {
                        alreadyAdded && darkSurface -> Color.White
                        alreadyAdded -> MaterialTheme.colorScheme.onPrimaryContainer
                        darkSurface -> Color.White
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                    maxLines = 1
                )
            }
        }
    }
}

fun buildHashtagAnnotatedString(
    authorPrefix: String? = null,
    text: String,
    baseColor: Color,
    hashtagColor: Color,
    onHashtagClick: ((String) -> Unit)? = null
): AnnotatedString {
    val regex = Regex("(?<![A-Za-z0-9_])#([A-Za-z][A-Za-z0-9_]{0,27})")
    return buildAnnotatedString {
        if (!authorPrefix.isNullOrBlank()) {
            withStyle(SpanStyle(color = baseColor, fontWeight = FontWeight.Bold)) {
                append("$authorPrefix ")
            }
        }
        var cursor = 0
        regex.findAll(text).forEach { match ->
            if (match.range.first > cursor) {
                withStyle(SpanStyle(color = baseColor)) {
                    append(text.substring(cursor, match.range.first))
                }
            }
            val rawMatch = match.value
            val normalizedTag = match.groupValues[1].lowercase()
            if (onHashtagClick != null) {
                withLink(
                    LinkAnnotation.Clickable(
                        tag = "hashtag:$normalizedTag",
                        styles = TextLinkStyles(
                            style = SpanStyle(
                                color = hashtagColor,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    ) {
                        onHashtagClick(normalizedTag)
                    }
                ) {
                    append(rawMatch)
                }
            } else {
                withStyle(
                    SpanStyle(
                        color = hashtagColor,
                        fontWeight = FontWeight.SemiBold
                    )
                ) {
                    append(rawMatch)
                }
            }
            cursor = match.range.last + 1
        }
        if (cursor < text.length) {
            withStyle(SpanStyle(color = baseColor)) {
                append(text.substring(cursor))
            }
        }
    }
}
