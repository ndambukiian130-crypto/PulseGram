package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddReaction
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Poll
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import kotlin.math.abs
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.CustomPhotoFilterStore
import com.example.data.HashtagDiscovery
import com.example.data.ImagePreset
import com.example.data.ImageUtils
import com.example.data.PhotoAdjustments
import com.example.data.PhotoFilter
import com.example.data.PublicProfile
import com.example.data.StatusStory
import com.example.data.buildCombinedColorMatrix
import com.example.data.buildCombinedComposeColorFilter
import com.example.data.formatFilterBadgeLabel
import com.example.data.hasActivePhotoEdits
import com.example.ui.components.ActiveFilterBadgePill
import com.example.ui.components.GhostToggleChip
import com.example.ui.components.MediaPreSendPreviewDialog
import com.example.ui.components.PhotoVignetteOverlay
import com.example.ui.components.PreSendPreviewTarget
import com.example.ui.components.PulseAvatar
import com.example.ui.components.PulseMediaImage
import com.example.ui.components.QuickHashtagSuggestionRow
import com.example.ui.components.QuickPhotoFilterStrip
import com.example.ui.components.StoryRingState
import com.example.ui.components.TopicCountMode
import com.example.ui.components.TrendingTopicBar
import com.example.ui.components.buildHashtagAnnotatedString
import com.example.ui.components.formatRelativeTimestamp
import com.example.ui.components.gradientForIndex
import com.example.ui.theme.PlusJakartaSansFamily
import com.example.ui.theme.SpaceGroteskFamily
import com.example.ui.theme.StatusGradients
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatusTabScreen(
    myProfile: PublicProfile?,
    statuses: List<StatusStory>,
    directory: List<PublicProfile>,
    currentUserId: String,
    ghostModeEnabled: Boolean,
    onToggleGhostMode: (Boolean) -> Unit,
    onCreateStatusClick: () -> Unit,
    onOpenAuthorStatuses: (String) -> Unit
) {
    val directoryById = remember(directory) { directory.associateBy { it.userId } }
    var selectedHashtag by rememberSaveable { mutableStateOf<String?>(null) }
    var hashtagQuery by rememberSaveable { mutableStateOf("") }
    val trendingTopics = remember(statuses) {
        HashtagDiscovery.computeTrendingTopics(statuses = statuses)
    }
    val hasActiveFilter = !selectedHashtag.isNullOrBlank() || hashtagQuery.isNotBlank()
    val filteredStatuses = remember(statuses, selectedHashtag, hashtagQuery) {
        if (!hasActiveFilter) statuses
        else statuses.filter { HashtagDiscovery.matchesStoryFilter(it, selectedHashtag, hashtagQuery) }
    }
    val myStatuses = remember(statuses, currentUserId) {
        statuses.filter { it.authorId == currentUserId }
    }
    val peerGroups = remember(filteredStatuses, currentUserId) {
        filteredStatuses.filter { it.authorId != currentUserId }.groupBy { it.authorId }
    }
    val recentGroups = peerGroups.filterValues { list -> list.any { currentUserId !in it.viewerIds } }
    val viewedGroups = peerGroups.filterValues { list -> list.all { currentUserId in it.viewerIds } }
    var showAnalyticsSheet by remember { mutableStateOf(false) }
    var selectedAnalyticsIdx by remember { mutableIntStateOf(0) }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(bottom = 88.dp)
        ) {
            item(key = "header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "24h Status",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = if (ghostModeEnabled) "Ghost Mode ON — view stealthily"
                            else "24h • Visible only to mutual friends",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (ghostModeEnabled) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GhostToggleChip(
                            ghostModeEnabled = ghostModeEnabled,
                            onToggle = onToggleGhostMode
                        )
                        Button(
                            onClick = onCreateStatusClick,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("create_status_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("New")
                        }
                    }
                }
            }

            item(key = "my_status_card") {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .clickable {
                            if (myStatuses.isNotEmpty()) onOpenAuthorStatuses(currentUserId)
                            else onCreateStatusClick()
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PulseAvatar(
                            name = myProfile?.displayName ?: "You",
                            colorSeed = currentUserId,
                            avatarBase64 = myProfile?.avatarBase64 ?: "",
                            size = 56.dp,
                            ringState = if (myStatuses.isNotEmpty()) StoryRingState.UNSEEN else StoryRingState.NONE
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        val totalMyViews = myStatuses.sumOf { countUniqueStoryViewers(it) }
                        val totalMyImpressions = myStatuses.sumOf { countStoryImpressions(it) }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "My Status",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = when {
                                    myStatuses.isEmpty() -> "Tap to add a status • Mutual friends only"
                                    ghostModeEnabled -> "${myStatuses.size} active • Impressions & viewers hidden (Ghost ON)"
                                    else -> {
                                        val impWord = if (totalMyImpressions == 1) "impression" else "impressions"
                                        val viewWord = if (totalMyViews == 1) "viewer" else "viewers"
                                        "${myStatuses.size} active • $totalMyImpressions $impWord • $totalMyViews $viewWord"
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (myStatuses.isNotEmpty()) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                                border = BorderStroke(
                                    0.8.dp,
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .clickable {
                                        selectedAnalyticsIdx = 0
                                        showAnalyticsSheet = true
                                    }
                                    .semantics {
                                        contentDescription = if (ghostModeEnabled) {
                                            "Open story viewer analytics (hidden in Ghost Mode)"
                                        } else {
                                            "View story viewers ($totalMyViews)"
                                        }
                                    }
                                    .testTag("open_story_analytics_button")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (ghostModeEnabled) Icons.Filled.VisibilityOff
                                        else Icons.Filled.Visibility,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    if (!ghostModeEnabled) {
                                        Text(
                                            text = totalMyViews.toString(),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                        IconButton(onClick = onCreateStatusClick) {
                            Icon(Icons.Filled.Edit, contentDescription = "Add status", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            item(key = "trending_topics") {
                TrendingTopicBar(
                    topics = trendingTopics,
                    selectedHashtag = selectedHashtag,
                    searchQuery = hashtagQuery,
                    totalItemCount = statuses.size,
                    filteredItemCount = filteredStatuses.size,
                    countMode = TopicCountMode.STORIES_ONLY,
                    testTagPrefix = "status",
                    onSelectHashtag = { tag ->
                        selectedHashtag = if (selectedHashtag == tag) null else tag
                    },
                    onSearchQueryChange = { hashtagQuery = it },
                    onClearAll = {
                        selectedHashtag = null
                        hashtagQuery = ""
                    }
                )
            }

            if (peerGroups.isEmpty()) {
                item(key = "empty_peer_statuses") {
                    if (hasActiveFilter) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp)
                                .testTag("status_empty_filtered_state"),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "No peer stories match this filter",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = selectedHashtag?.let { "Try clearing #$it or switching trending topics." }
                                    ?: "Try adjusting your #hashtag search.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Button(
                                onClick = {
                                    selectedHashtag = null
                                    hashtagQuery = ""
                                },
                                modifier = Modifier.testTag("status_reset_filter_button")
                            ) {
                                Text("Show all stories")
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "No recent updates from others",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Statuses are private to mutual friends. Search a friend's exact @username in Explore and follow each other to view 24h updates.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            if (recentGroups.isNotEmpty()) {
                item(key = "recent_label") {
                    Text(
                        text = "RECENT UPDATES",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                }
                items(recentGroups.entries.toList(), key = { "recent_${it.key}" }) { (authorId, list) ->
                    val live = directoryById[authorId]
                    StatusAuthorRow(
                        statuses = list,
                        liveName = live?.displayName,
                        liveAvatarBase64 = live?.avatarBase64,
                        unseen = true,
                        onClick = { onOpenAuthorStatuses(authorId) }
                    )
                }
            }

            if (viewedGroups.isNotEmpty()) {
                item(key = "viewed_label") {
                    Text(
                        text = "VIEWED UPDATES",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                }
                items(viewedGroups.entries.toList(), key = { "viewed_${it.key}" }) { (authorId, list) ->
                    val live = directoryById[authorId]
                    StatusAuthorRow(
                        statuses = list,
                        liveName = live?.displayName,
                        liveAvatarBase64 = live?.avatarBase64,
                        unseen = false,
                        onClick = { onOpenAuthorStatuses(authorId) }
                    )
                }
            }
        }
    }

    if (showAnalyticsSheet && myStatuses.isNotEmpty()) {
        val safeIdx = selectedAnalyticsIdx.coerceIn(0, myStatuses.lastIndex)
        val activeStory = myStatuses[safeIdx]
        val totalViewsAll = myStatuses.sumOf { countUniqueStoryViewers(it) }
        val totalImpressionsAll = myStatuses.sumOf { countStoryImpressions(it) }
        val totalReactionsAll = myStatuses.sumOf { it.reactions.size }

        ModalBottomSheet(
            onDismissRequest = { showAnalyticsSheet = false },
            containerColor = MaterialTheme.colorScheme.surface,
            modifier = Modifier.testTag("story_analytics_drawer")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp)
            ) {
                Text(
                    text = "Story Impressions & Viewers",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (ghostModeEnabled) "Views & impressions hidden while Ghost Mode is enabled"
                    else "Live impressions and viewer drawer for your 24h stories",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AnalyticsStatCard(
                        label = "Active",
                        value = myStatuses.size.toString(),
                        modifier = Modifier.weight(1f)
                    )
                    AnalyticsStatCard(
                        label = "Impressions",
                        value = if (ghostModeEnabled) "Hidden" else totalImpressionsAll.toString(),
                        modifier = Modifier.weight(1f)
                    )
                    AnalyticsStatCard(
                        label = "Viewers",
                        value = if (ghostModeEnabled) "Hidden" else totalViewsAll.toString(),
                        modifier = Modifier.weight(1f)
                    )
                    AnalyticsStatCard(
                        label = "Reactions",
                        value = totalReactionsAll.toString(),
                        modifier = Modifier.weight(1f)
                    )
                }
                if (myStatuses.size > 1) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        myStatuses.forEachIndexed { idx, story ->
                            val label = if (story.textStatus) {
                                "Story ${idx + 1}"
                            } else {
                                "Photo ${idx + 1}"
                            }
                            FilterChip(
                                selected = idx == safeIdx,
                                onClick = { selectedAnalyticsIdx = idx },
                                label = { Text(label) }
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                Spacer(modifier = Modifier.height(12.dp))
                StoryAnalyticsContent(
                    story = activeStory,
                    directoryById = directoryById,
                    potentialAudienceCount = (directory.size - 1).coerceAtLeast(0),
                    ghostModeEnabled = ghostModeEnabled
                )
            }
        }
    }
}

@Composable
private fun StatusAuthorRow(
    statuses: List<StatusStory>,
    liveName: String?,
    liveAvatarBase64: String?,
    unseen: Boolean,
    onClick: () -> Unit
) {
    val latest = statuses.first()
    val displayName = liveName?.ifBlank { latest.authorName } ?: latest.authorName
    val avatar = liveAvatarBase64?.ifBlank { latest.authorAvatarBase64 } ?: latest.authorAvatarBase64
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PulseAvatar(
            name = displayName,
            colorSeed = latest.authorId,
            avatarBase64 = avatar,
            size = 54.dp,
            ringState = if (unseen) StoryRingState.UNSEEN else StoryRingState.VIEWED
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = displayName,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            val hasPollStory = statuses.any { it.hasPoll }
            val storyTags = remember(statuses) {
                statuses.flatMap { HashtagDiscovery.hashtagsForStory(it) }.distinct().take(2)
            }
            Text(
                text = buildString {
                    append(formatRelativeTimestamp(latest.createdAt))
                    append(" • ")
                    append(statuses.size)
                    append(if (statuses.size == 1) " update" else " updates")
                    if (hasPollStory) append(" • Poll")
                    if (storyTags.isNotEmpty()) {
                        append(" • ")
                        append(storyTags.joinToString(" ") { "#$it" })
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (storyTags.isNotEmpty()) MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun CreateStatusModal(
    suggestedTags: List<String> = HashtagDiscovery.STARTER_TAGS,
    initialPhotoBase64: String? = null,
    onDismiss: () -> Unit,
    onPublish: (
        textStatus: Boolean,
        textContent: String,
        gradientIndex: Int,
        fontStyleIndex: Int,
        imageBase64: String?,
        caption: String,
        pollQuestion: String,
        pollOptions: List<String>
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isTextMode by remember { mutableStateOf(initialPhotoBase64.isNullOrBlank()) }
    var textContent by remember { mutableStateOf("") }
    var gradientIdx by remember { mutableIntStateOf(1) }
    var fontIdx by remember { mutableIntStateOf(0) }
    var originalPhotoBase64 by remember { mutableStateOf(initialPhotoBase64) }
    var bakedPhotoBase64 by remember { mutableStateOf(initialPhotoBase64) }
    var bakedUpToDate by remember { mutableStateOf(true) }
    var appliedFilter by remember { mutableStateOf(PhotoFilter.ORIGINAL) }
    var appliedIntensity by remember { mutableFloatStateOf(1f) }
    var appliedAdjustments by remember { mutableStateOf(PhotoAdjustments.NEUTRAL) }
    var customFilters by remember { mutableStateOf(CustomPhotoFilterStore.loadAll(context)) }
    var activeCustomFilterId by remember { mutableStateOf<String?>(null) }
    var activeCustomFilterName by remember { mutableStateOf<String?>(null) }
    var showFilterEditor by remember { mutableStateOf(false) }
    var showFullZoomPreview by remember { mutableStateOf(false) }
    var isBakingForPublish by remember { mutableStateOf(false) }
    var photoCaption by remember { mutableStateOf("") }
    var showPollEditor by remember { mutableStateOf(false) }
    var pollQuestion by remember { mutableStateOf("") }
    val pollOptions = remember { mutableStateListOf("", "") }

    val hasPhotoEdits = hasActivePhotoEdits(appliedFilter, appliedIntensity, appliedAdjustments)
    val previewColorFilter = remember(appliedFilter, appliedIntensity, appliedAdjustments) {
        buildCombinedComposeColorFilter(appliedFilter, appliedIntensity, appliedAdjustments)
    }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val compressed = ImageUtils.compressUriToBase64(context, uri, ImagePreset.STATUS_PHOTO)
                if (compressed != null) {
                    originalPhotoBase64 = compressed
                    bakedPhotoBase64 = compressed
                    bakedUpToDate = true
                    appliedFilter = PhotoFilter.ORIGINAL
                    appliedIntensity = 1f
                    appliedAdjustments = PhotoAdjustments.NEUTRAL
                    activeCustomFilterId = null
                    activeCustomFilterName = null
                    isTextMode = false
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    if (isTextMode) Brush.linearGradient(StatusGradients[gradientIdx])
                    else Brush.verticalGradient(listOf(Color(0xFF0B141A), Color(0xFF1F2C34)))
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            if (!isTextMode && !originalPhotoBase64.isNullOrBlank()) {
                PulseMediaImage(
                    imageBase64 = originalPhotoBase64 ?: "",
                    contentDescription = "Selected photo status — tap to zoom and preview",
                    contentScale = ContentScale.Fit,
                    colorFilter = previewColorFilter,
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable { showFullZoomPreview = true }
                        .testTag("story_photo_preview_canvas")
                )
                PhotoVignetteOverlay(
                    strength = appliedAdjustments.vignette,
                    modifier = Modifier.fillMaxSize()
                )
                if (hasPhotoEdits) {
                    ActiveFilterBadgePill(
                        label = formatFilterBadgeLabel(
                            appliedFilter,
                            appliedIntensity,
                            appliedAdjustments,
                            activeCustomFilterName
                        ),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 72.dp)
                            .testTag("story_active_filter_badge")
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = isTextMode,
                        onClick = { isTextMode = true },
                        label = { Text("Text") },
                        leadingIcon = { Icon(Icons.Filled.TextFields, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                    FilterChip(
                        selected = !isTextMode,
                        onClick = {
                            isTextMode = false
                            if (originalPhotoBase64 == null) {
                                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                        },
                        label = { Text("Photo") },
                        leadingIcon = { Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                }
            }

            if (isTextMode) {
                val chosenFamily = when (fontIdx) {
                    1 -> SpaceGroteskFamily
                    2 -> FontFamily.Serif
                    else -> PlusJakartaSansFamily
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp)
                        .padding(top = 80.dp, bottom = 210.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                    ) {
                        OutlinedTextField(
                            value = textContent,
                            onValueChange = { if (it.length <= 280) textContent = it },
                            placeholder = {
                                Text(
                                    if (showPollEditor) "Optional status note..." else "Type a status update...",
                                    color = Color.White.copy(alpha = 0.65f),
                                    fontSize = if (showPollEditor) 18.sp else 24.sp,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            },
                            textStyle = MaterialTheme.typography.headlineSmall.copy(
                                color = Color.White,
                                fontFamily = chosenFamily,
                                fontStyle = if (fontIdx == 2) FontStyle.Italic else FontStyle.Normal,
                                textAlign = TextAlign.Center,
                                fontSize = if (showPollEditor) 20.sp else 26.sp,
                                lineHeight = if (showPollEditor) 26.sp else 34.sp
                            ),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color.Transparent,
                                unfocusedBorderColor = Color.Transparent,
                                cursorColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("status_text_input")
                        )
                        if (showPollEditor) {
                            PollStickerEditorCard(
                                question = pollQuestion,
                                onQuestionChange = { if (it.length <= 140) pollQuestion = it },
                                options = pollOptions,
                                onOptionChange = { idx, value ->
                                    if (value.length <= 60 && idx in pollOptions.indices) {
                                        pollOptions[idx] = value
                                    }
                                },
                                onAddOption = {
                                    if (pollOptions.size < 4) pollOptions.add("")
                                },
                                onRemoveOption = { idx ->
                                    if (pollOptions.size > 2 && idx in pollOptions.indices) {
                                        pollOptions.removeAt(idx)
                                    }
                                },
                                onRemovePoll = {
                                    showPollEditor = false
                                    pollQuestion = ""
                                    pollOptions.clear()
                                    pollOptions.add("")
                                    pollOptions.add("")
                                }
                            )
                        }
                    }
                }
            } else if (originalPhotoBase64 == null) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.6f))
                    ) {
                        Icon(Icons.Filled.Image, contentDescription = null, tint = Color.White)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Pick Photo from Gallery", color = Color.White)
                    }
                    if (showPollEditor) {
                        PollStickerEditorCard(
                            question = pollQuestion,
                            onQuestionChange = { if (it.length <= 140) pollQuestion = it },
                            options = pollOptions,
                            onOptionChange = { idx, value ->
                                if (value.length <= 60 && idx in pollOptions.indices) {
                                    pollOptions[idx] = value
                                }
                            },
                            onAddOption = {
                                if (pollOptions.size < 4) pollOptions.add("")
                            },
                            onRemoveOption = { idx ->
                                if (pollOptions.size > 2 && idx in pollOptions.indices) {
                                    pollOptions.removeAt(idx)
                                }
                            },
                            onRemovePoll = {
                                showPollEditor = false
                                pollQuestion = ""
                                pollOptions.clear()
                                pollOptions.add("")
                                pollOptions.add("")
                            }
                        )
                    }
                }
            } else if (showPollEditor) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp)
                        .padding(top = 80.dp, bottom = 210.dp),
                    contentAlignment = Alignment.Center
                ) {
                    PollStickerEditorCard(
                        question = pollQuestion,
                        onQuestionChange = { if (it.length <= 140) pollQuestion = it },
                        options = pollOptions,
                        onOptionChange = { idx, value ->
                            if (value.length <= 60 && idx in pollOptions.indices) {
                                pollOptions[idx] = value
                            }
                        },
                        onAddOption = {
                            if (pollOptions.size < 4) pollOptions.add("")
                        },
                        onRemoveOption = { idx ->
                            if (pollOptions.size > 2 && idx in pollOptions.indices) {
                                pollOptions.removeAt(idx)
                            }
                        },
                        onRemovePoll = {
                            showPollEditor = false
                            pollQuestion = ""
                            pollOptions.clear()
                            pollOptions.add("")
                            pollOptions.add("")
                        },
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    )
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.35f))
                    .padding(16.dp)
            ) {
                if (isTextMode) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusGradients.forEachIndexed { index, colors ->
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(Brush.linearGradient(colors))
                                        .border(
                                            width = if (gradientIdx == index) 2.5.dp else 1.dp,
                                            color = if (gradientIdx == index) Color.White else Color.White.copy(alpha = 0.4f),
                                            shape = CircleShape
                                        )
                                        .clickable { gradientIdx = index }
                                )
                            }
                        }
                        IconButton(onClick = { fontIdx = (fontIdx + 1) % 3 }) {
                            Icon(Icons.Filled.Palette, contentDescription = "Cycle font style", tint = Color.White)
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                } else {
                    originalPhotoBase64?.let { photo ->
                        QuickPhotoFilterStrip(
                            sourceBase64 = photo,
                            selectedFilter = appliedFilter,
                            selectedCustomFilterId = activeCustomFilterId,
                            customFilters = customFilters,
                            darkSurface = true,
                            testTagPrefix = "create_story",
                            onSelectFilter = { filter ->
                                appliedFilter = filter
                                appliedIntensity = 1f
                                appliedAdjustments = PhotoAdjustments.NEUTRAL
                                activeCustomFilterId = null
                                activeCustomFilterName = null
                                bakedUpToDate = (filter == PhotoFilter.ORIGINAL)
                                if (filter == PhotoFilter.ORIGINAL) bakedPhotoBase64 = photo
                            },
                            onSelectCustomFilter = { saved ->
                                appliedFilter = saved.baseFilter
                                appliedIntensity = saved.intensity
                                appliedAdjustments = saved.adjustments
                                activeCustomFilterId = saved.id
                                activeCustomFilterName = saved.name
                                bakedUpToDate = false
                            },
                            onOpenStudio = { showFilterEditor = true },
                            modifier = Modifier.padding(bottom = 10.dp)
                        )
                    }
                    OutlinedTextField(
                        value = photoCaption,
                        onValueChange = { photoCaption = it },
                        placeholder = { Text("Add a caption overlay...", color = Color.White.copy(alpha = 0.7f)) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color.White.copy(alpha = 0.6f),
                            unfocusedBorderColor = Color.White.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }

                QuickHashtagSuggestionRow(
                    suggestedTags = suggestedTags,
                    currentText = if (isTextMode) textContent else photoCaption,
                    darkSurface = true,
                    testTagPrefix = "create_status",
                    onTagTap = { tag ->
                        if (isTextMode) {
                            val next = HashtagDiscovery.appendHashtagToText(textContent, tag)
                            if (next.length <= 280) textContent = next
                        } else {
                            photoCaption = HashtagDiscovery.appendHashtagToText(photoCaption, tag)
                        }
                    },
                    modifier = Modifier.padding(bottom = 10.dp)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (showPollEditor) MaterialTheme.colorScheme.primary
                        else Color.White.copy(alpha = 0.18f),
                        border = BorderStroke(
                            1.dp,
                            if (showPollEditor) Color.White else Color.White.copy(alpha = 0.4f)
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .clickable { showPollEditor = !showPollEditor }
                            .testTag("status_poll_toggle_chip")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Poll,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (showPollEditor) "Poll On" else "Add Poll",
                                color = Color.White,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                    if (!isTextMode && !originalPhotoBase64.isNullOrBlank()) {
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .clickable { showFullZoomPreview = true }
                                .testTag("story_preview_zoom_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ZoomIn,
                                    contentDescription = stringResource(R.string.story_preview_zoom_desc),
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(R.string.story_preview_zoom),
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .clickable { showFilterEditor = true }
                                .testTag("story_open_studio_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(R.string.filter_add_or_edit_studio),
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .clickable {
                                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }
                                .testTag("story_change_photo_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Image,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(R.string.filter_change_photo),
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                val cleanPollOptions = pollOptions.map { it.trim() }.filter { it.isNotBlank() }
                val isPollValid = !showPollEditor || (pollQuestion.trim().isNotBlank() && cleanPollOptions.size >= 2)
                val hasPrimaryContent = if (isTextMode) {
                    textContent.isNotBlank() || (showPollEditor && isPollValid)
                } else {
                    !originalPhotoBase64.isNullOrBlank()
                }
                val canPublish = hasPrimaryContent && isPollValid && !isBakingForPublish
                Button(
                    onClick = {
                        val finalPollQ = if (showPollEditor && isPollValid) pollQuestion.trim() else ""
                        val finalPollOpts = if (showPollEditor && isPollValid) cleanPollOptions else emptyList()
                        if (isTextMode || originalPhotoBase64.isNullOrBlank()) {
                            onPublish(
                                isTextMode,
                                textContent,
                                gradientIdx,
                                fontIdx,
                                originalPhotoBase64,
                                photoCaption,
                                finalPollQ,
                                finalPollOpts
                            )
                        } else {
                            val src = originalPhotoBase64 ?: return@Button
                            if (!hasPhotoEdits) {
                                onPublish(false, textContent, gradientIdx, fontIdx, src, photoCaption, finalPollQ, finalPollOpts)
                            } else if (bakedUpToDate && !bakedPhotoBase64.isNullOrBlank()) {
                                onPublish(false, textContent, gradientIdx, fontIdx, bakedPhotoBase64, photoCaption, finalPollQ, finalPollOpts)
                            } else {
                                isBakingForPublish = true
                                scope.launch {
                                    val baked = ImageUtils.applyColorMatrixAndVignetteToBase64(
                                        sourceBase64 = src,
                                        matrixValues = buildCombinedColorMatrix(appliedFilter, appliedIntensity, appliedAdjustments),
                                        vignetteStrength = appliedAdjustments.vignette,
                                        preset = ImagePreset.STATUS_PHOTO
                                    ) ?: src
                                    bakedPhotoBase64 = baked
                                    bakedUpToDate = true
                                    isBakingForPublish = false
                                    onPublish(false, textContent, gradientIdx, fontIdx, baked, photoCaption, finalPollQ, finalPollOpts)
                                }
                            }
                        }
                    },
                    enabled = canPublish,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("publish_status_button")
                ) {
                    Text(
                        text = if (isBakingForPublish) "Applying Filter..." else "Share Status",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    val studioSource = originalPhotoBase64
    if (showFullZoomPreview && !showFilterEditor && !isTextMode && studioSource != null) {
        val cleanPollOptionsPreview = pollOptions.map { it.trim() }.filter { it.isNotBlank() }
        val isPollValidPreview = !showPollEditor || (pollQuestion.trim().isNotBlank() && cleanPollOptionsPreview.size >= 2)
        MediaPreSendPreviewDialog(
            target = PreSendPreviewTarget.ImagePreview(
                imageBase64 = studioSource,
                title = stringResource(R.string.preview_story_title),
                sendLabel = stringResource(R.string.preview_share_status_action),
                showFilters = true,
                initialCaption = photoCaption,
                captionPlaceholder = "Add a caption overlay...",
                selectedFilter = appliedFilter,
                selectedIntensity = appliedIntensity,
                selectedAdjustments = appliedAdjustments,
                selectedCustomFilterId = activeCustomFilterId,
                selectedCustomFilterName = activeCustomFilterName,
                customFilters = customFilters,
                onSelectFilter = { filter ->
                    appliedFilter = filter
                    appliedIntensity = 1f
                    appliedAdjustments = PhotoAdjustments.NEUTRAL
                    activeCustomFilterId = null
                    activeCustomFilterName = null
                    bakedUpToDate = (filter == PhotoFilter.ORIGINAL)
                    if (filter == PhotoFilter.ORIGINAL) bakedPhotoBase64 = studioSource
                },
                onSelectCustomFilter = { saved ->
                    appliedFilter = saved.baseFilter
                    appliedIntensity = saved.intensity
                    appliedAdjustments = saved.adjustments
                    activeCustomFilterId = saved.id
                    activeCustomFilterName = saved.name
                    bakedUpToDate = false
                },
                onOpenStudio = {
                    showFullZoomPreview = false
                    showFilterEditor = true
                },
                isSending = isBakingForPublish
            ),
            onDismiss = { showFullZoomPreview = false },
            onCaptionChange = { photoCaption = it },
            onSend = { finalCaption ->
                photoCaption = finalCaption
                val finalPollQ = if (showPollEditor && isPollValidPreview) pollQuestion.trim() else ""
                val finalPollOpts = if (showPollEditor && isPollValidPreview) cleanPollOptionsPreview else emptyList()
                if (!hasPhotoEdits) {
                    showFullZoomPreview = false
                    onPublish(false, textContent, gradientIdx, fontIdx, studioSource, finalCaption, finalPollQ, finalPollOpts)
                } else if (bakedUpToDate && !bakedPhotoBase64.isNullOrBlank()) {
                    showFullZoomPreview = false
                    onPublish(false, textContent, gradientIdx, fontIdx, bakedPhotoBase64, finalCaption, finalPollQ, finalPollOpts)
                } else {
                    isBakingForPublish = true
                    scope.launch {
                        val baked = ImageUtils.applyColorMatrixAndVignetteToBase64(
                            sourceBase64 = studioSource,
                            matrixValues = buildCombinedColorMatrix(appliedFilter, appliedIntensity, appliedAdjustments),
                            vignetteStrength = appliedAdjustments.vignette,
                            preset = ImagePreset.STATUS_PHOTO
                        ) ?: studioSource
                        bakedPhotoBase64 = baked
                        bakedUpToDate = true
                        isBakingForPublish = false
                        showFullZoomPreview = false
                        onPublish(false, textContent, gradientIdx, fontIdx, baked, finalCaption, finalPollQ, finalPollOpts)
                    }
                }
            }
        )
    }

    if (showFilterEditor && !isTextMode && studioSource != null) {
        PhotoFilterEditorScreen(
            sourceBase64 = studioSource,
            initialFilter = appliedFilter,
            initialIntensity = appliedIntensity,
            initialAdjustments = appliedAdjustments,
            initialCustomFilterName = activeCustomFilterName,
            preset = ImagePreset.STATUS_PHOTO,
            previewAspectRatio = 9f / 16f,
            title = stringResource(R.string.story_studio_title),
            onCancel = { showFilterEditor = false },
            onCustomFiltersChanged = { customFilters = it },
            onApplyFilter = { nextBase64, filter, intensity, adjustments, customName ->
                bakedPhotoBase64 = nextBase64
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

private val STATUS_QUICK_REACTIONS = listOf("❤️", "🔥", "😂", "😮", "😢", "👍")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FullScreenStatusViewer(
    statuses: List<StatusStory>,
    initialAuthorId: String,
    currentUserId: String,
    ghostModeEnabled: Boolean,
    directory: List<PublicProfile> = emptyList(),
    onDismiss: () -> Unit,
    onMarkViewed: (StatusStory) -> Unit,
    onToggleReaction: (StatusStory, String) -> Unit,
    onVotePoll: (StatusStory, Int) -> Unit = { _, _ -> },
    onDeleteStatus: (String, () -> Unit) -> Unit,
    onReplyToStatus: (StatusStory, String) -> Unit
) {
    BackHandler { onDismiss() }

    val haptics = LocalHapticFeedback.current
    val orderedGroups = remember(statuses) {
        statuses.groupBy { it.authorId }.entries.toList()
    }
    var authorGroupIndex by remember(initialAuthorId, orderedGroups.size) {
        mutableIntStateOf(
            orderedGroups.indexOfFirst { it.key == initialAuthorId }.coerceAtLeast(0)
        )
    }
    var storyIndex by remember { mutableIntStateOf(0) }
    var navDirection by remember { mutableIntStateOf(1) }
    var isAuthorTransition by remember { mutableStateOf(false) }
    var isPaused by remember { mutableStateOf(false) }
    var isReplyFocused by remember { mutableStateOf(false) }
    val progressAnim = remember { Animatable(0f) }
    val dragOffsetX = remember { Animatable(0f) }
    val coroutineScope = rememberCoroutineScope()
    var replyText by remember { mutableStateOf("") }
    var showViewersSheet by remember { mutableStateOf(false) }
    var showReactionsSheet by remember { mutableStateOf(false) }
    var showReplySheet by remember { mutableStateOf(false) }
    var verticalDragTotal by remember { mutableFloatStateOf(0f) }
    var burstEmoji by remember { mutableStateOf("") }
    var burstTrigger by remember { mutableLongStateOf(0L) }
    val burstProgress = remember { Animatable(0f) }

    val currentGroup = orderedGroups.getOrNull(authorGroupIndex)?.value.orEmpty()
    val currentStory = currentGroup.getOrNull(storyIndex)

    fun goNext() {
        navDirection = 1
        if (storyIndex < currentGroup.lastIndex) {
            isAuthorTransition = false
            storyIndex++
        } else if (authorGroupIndex < orderedGroups.lastIndex) {
            isAuthorTransition = true
            authorGroupIndex++
            storyIndex = 0
        } else {
            onDismiss()
        }
    }

    fun goPrev() {
        navDirection = -1
        if (storyIndex > 0) {
            isAuthorTransition = false
            storyIndex--
        } else if (authorGroupIndex > 0) {
            isAuthorTransition = true
            val prevGroupSize = orderedGroups.getOrNull(authorGroupIndex - 1)?.value?.size ?: 1
            authorGroupIndex--
            storyIndex = (prevGroupSize - 1).coerceAtLeast(0)
        }
    }

    fun goNextAuthor() {
        if (authorGroupIndex < orderedGroups.lastIndex) {
            navDirection = 1
            isAuthorTransition = true
            authorGroupIndex++
            storyIndex = 0
        } else {
            onDismiss()
        }
    }

    fun goPrevAuthor() {
        if (authorGroupIndex > 0) {
            navDirection = -1
            isAuthorTransition = true
            val prevGroupSize = orderedGroups.getOrNull(authorGroupIndex - 1)?.value?.size ?: 1
            authorGroupIndex--
            storyIndex = (prevGroupSize - 1).coerceAtLeast(0)
        }
    }

    LaunchedEffect(burstTrigger) {
        if (burstTrigger > 0L && burstEmoji.isNotEmpty()) {
            burstProgress.snapTo(0f)
            burstProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 680, easing = FastOutSlowInEasing)
            )
            burstEmoji = ""
        }
    }

    val directoryById = remember(directory) {
        directory.associateBy { it.userId }
    }

    if (currentStory == null) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }

    // Reset smooth progress bar and record view whenever story changes
    LaunchedEffect(currentStory.id, ghostModeEnabled) {
        progressAnim.snapTo(0f)
        dragOffsetX.snapTo(0f)
        if (!ghostModeEnabled && currentStory.authorId != currentUserId && currentUserId !in currentStory.viewerIds) {
            onMarkViewed(currentStory)
        }
    }

    // Smooth 60fps progress animation that pauses cleanly on hold, sheets, or reply input
    val effectivelyPaused = isPaused || showViewersSheet || showReactionsSheet || showReplySheet || isReplyFocused || replyText.isNotBlank()
    LaunchedEffect(currentStory.id, effectivelyPaused) {
        if (!effectivelyPaused) {
            val remainingFraction = (1f - progressAnim.value).coerceIn(0f, 1f)
            val durationMs = (remainingFraction * 5200f).toInt().coerceAtLeast(16)
            if (remainingFraction > 0.001f) {
                progressAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = durationMs,
                        easing = androidx.compose.animation.core.LinearEasing
                    )
                )
            }
            if (progressAnim.value >= 0.999f) {
                goNext()
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .pointerInput(currentStory.id, authorGroupIndex, storyIndex) {
                    detectHorizontalDragGestures(
                        onDragStart = { isPaused = true },
                        onDragCancel = {
                            isPaused = false
                            coroutineScope.launch {
                                dragOffsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                            }
                        },
                        onDragEnd = {
                            val finalDrag = dragOffsetX.value
                            val threshold = size.width * 0.22f
                            isPaused = false
                            coroutineScope.launch {
                                when {
                                    finalDrag <= -threshold -> {
                                        dragOffsetX.snapTo(0f)
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        goNextAuthor()
                                    }
                                    finalDrag >= threshold -> {
                                        dragOffsetX.snapTo(0f)
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        goPrevAuthor()
                                    }
                                    else -> {
                                        dragOffsetX.animateTo(
                                            0f,
                                            spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium)
                                        )
                                    }
                                }
                            }
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            coroutineScope.launch {
                                val next = (dragOffsetX.value + dragAmount)
                                    .coerceIn(-size.width * 0.5f, size.width * 0.5f)
                                dragOffsetX.snapTo(next)
                            }
                        }
                    )
                }
                .pointerInput(currentStory.id, currentStory.authorId == currentUserId) {
                    detectVerticalDragGestures(
                        onDragStart = { verticalDragTotal = 0f },
                        onDragCancel = { verticalDragTotal = 0f },
                        onDragEnd = {
                            if (verticalDragTotal < -90f) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (currentStory.authorId == currentUserId) {
                                    showViewersSheet = true
                                } else {
                                    showReplySheet = true
                                }
                            }
                            verticalDragTotal = 0f
                        },
                        onVerticalDrag = { _, dragAmount ->
                            verticalDragTotal += dragAmount
                        }
                    )
                }
                .pointerInput(currentStory.id, authorGroupIndex, storyIndex) {
                    detectTapGestures(
                        onPress = {
                            isPaused = true
                            tryAwaitRelease()
                            isPaused = false
                        },
                        onTap = { offset ->
                            if (offset.x < size.width * 0.35f) {
                                goPrev()
                            } else {
                                goNext()
                            }
                        }
                    )
                }
        ) {
            // Animated slide & scale story surface
            AnimatedContent(
                targetState = currentStory,
                contentKey = { it.id },
                transitionSpec = {
                    val dir = if (navDirection >= 0) 1 else -1
                    val enterSlide = if (isAuthorTransition) {
                        slideInHorizontally(
                            animationSpec = tween(320, easing = FastOutSlowInEasing),
                            initialOffsetX = { fullWidth -> dir * fullWidth }
                        ) + fadeIn(tween(240)) + scaleIn(
                            initialScale = 0.94f,
                            animationSpec = tween(320, easing = FastOutSlowInEasing)
                        )
                    } else {
                        slideInHorizontally(
                            animationSpec = tween(260, easing = FastOutSlowInEasing),
                            initialOffsetX = { fullWidth -> dir * (fullWidth / 3) }
                        ) + fadeIn(tween(200)) + scaleIn(
                            initialScale = 0.97f,
                            animationSpec = tween(260, easing = FastOutSlowInEasing)
                        )
                    }
                    val exitSlide = if (isAuthorTransition) {
                        slideOutHorizontally(
                            animationSpec = tween(320, easing = FastOutSlowInEasing),
                            targetOffsetX = { fullWidth -> -dir * fullWidth }
                        ) + fadeOut(tween(220)) + scaleOut(
                            targetScale = 0.92f,
                            animationSpec = tween(320, easing = FastOutSlowInEasing)
                        )
                    } else {
                        slideOutHorizontally(
                            animationSpec = tween(240, easing = FastOutSlowInEasing),
                            targetOffsetX = { fullWidth -> -dir * (fullWidth / 3) }
                        ) + fadeOut(tween(180)) + scaleOut(
                            targetScale = 0.97f,
                            animationSpec = tween(240, easing = FastOutSlowInEasing)
                        )
                    }
                    enterSlide togetherWith exitSlide
                },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val tx = dragOffsetX.value
                        translationX = tx
                        val progressFrac = (abs(tx) / 900f).coerceIn(0f, 1f)
                        scaleX = 1f - progressFrac * 0.05f
                        scaleY = 1f - progressFrac * 0.05f
                        alpha = 1f - progressFrac * 0.22f
                    },
                label = "story_slide_transition"
            ) { story ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            if (story.textStatus) Brush.linearGradient(gradientForIndex(story.gradientIndex))
                            else Brush.verticalGradient(listOf(Color.Black, Color(0xFF101820)))
                        )
                ) {
                    if (!story.textStatus) {
                        PulseMediaImage(
                            imageBase64 = story.imageBase64,
                            contentDescription = story.caption.ifBlank { "Status photo" },
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (story.hasPoll) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 24.dp)
                                    .padding(top = 84.dp, bottom = 180.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                StoryPollStickerCard(
                                    story = story,
                                    currentUserId = currentUserId,
                                    isAuthor = story.authorId == currentUserId,
                                    onVote = { optionIdx ->
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onVotePoll(story, optionIdx)
                                    }
                                )
                            }
                        }
                    } else {
                        val family = when (story.fontStyleIndex.toInt()) {
                            1 -> SpaceGroteskFamily
                            2 -> FontFamily.Serif
                            else -> PlusJakartaSansFamily
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 24.dp)
                                .padding(top = 84.dp, bottom = 180.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(20.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (story.textContent.isNotBlank()) {
                                    Text(
                                        text = buildHashtagAnnotatedString(
                                            text = story.textContent,
                                            baseColor = Color.White,
                                            hashtagColor = Color(0xFF80F5FF)
                                        ),
                                        color = Color.White,
                                        fontFamily = family,
                                        fontStyle = if (story.fontStyleIndex == 2L) FontStyle.Italic else FontStyle.Normal,
                                        fontSize = if (story.hasPoll) 22.sp else 26.sp,
                                        lineHeight = if (story.hasPoll) 30.sp else 35.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = TextAlign.Center
                                    )
                                }
                                if (story.hasPoll) {
                                    StoryPollStickerCard(
                                        story = story,
                                        currentUserId = currentUserId,
                                        isAuthor = story.authorId == currentUserId,
                                        onVote = { optionIdx ->
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onVotePoll(story, optionIdx)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent))
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                // Smooth 60fps segmented progress bar with active-segment expansion
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    currentGroup.forEachIndexed { idx, _ ->
                        val isActive = idx == storyIndex
                        val targetBarHeight = if (isActive) 3.5.dp else 2.5.dp
                        val barHeight by animateDpAsState(
                            targetValue = targetBarHeight,
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            label = "story_bar_height"
                        )
                        val animatedSegmentFraction by animateFloatAsState(
                            targetValue = when {
                                idx < storyIndex -> 1f
                                idx > storyIndex -> 0f
                                else -> 0f
                            },
                            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                            label = "story_completed_seg"
                        )
                        val fillFraction = if (isActive) progressAnim.value else animatedSegmentFraction
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(barHeight)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = if (isActive) 0.36f else 0.28f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(fillFraction.coerceIn(0f, 1f))
                                    .height(barHeight)
                                    .clip(CircleShape)
                                    .background(
                                        if (isActive) {
                                            Brush.horizontalGradient(
                                                listOf(
                                                    Color.White.copy(alpha = 0.9f),
                                                    Color.White
                                                )
                                            )
                                        } else {
                                            Brush.horizontalGradient(listOf(Color.White, Color.White))
                                        }
                                    )
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AnimatedContent(
                        targetState = currentStory,
                        contentKey = { "${it.authorId}_${it.id}" },
                        transitionSpec = {
                            (fadeIn(tween(220)) + slideInHorizontally(tween(220)) { if (navDirection >= 0) 24 else -24 }) togetherWith
                                (fadeOut(tween(150)) + slideOutHorizontally(tween(150)) { if (navDirection >= 0) -24 else 24 })
                        },
                        modifier = Modifier.weight(1f),
                        label = "story_header_transition"
                    ) { story ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PulseAvatar(
                                name = story.authorName,
                                colorSeed = story.authorId,
                                avatarBase64 = story.authorAvatarBase64,
                                size = 38.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = story.authorName,
                                    color = Color.White,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = formatRelativeTimestamp(story.createdAt),
                                    color = Color.White.copy(alpha = 0.78f),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                    if (currentStory.authorId == currentUserId) {
                        IconButton(
                            onClick = {
                                onDeleteStatus(currentStory.id) {
                                    if (currentGroup.size <= 1) onDismiss()
                                }
                            }
                        ) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete status", tint = Color.White)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close story", tint = Color.White)
                    }
                }
            }

            if (burstEmoji.isNotEmpty()) {
                val p = burstProgress.value
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 148.dp)
                        .graphicsLayer {
                            translationY = -p * 180.dp.toPx()
                            val scale = if (p < 0.25f) 0.6f + (p / 0.25f) * 0.7f else 1.3f - (p - 0.25f) * 0.25f
                            scaleX = scale
                            scaleY = scale
                            alpha = (1f - (p * p)).coerceIn(0f, 1f)
                        }
                ) {
                    Text(text = burstEmoji, fontSize = 52.sp)
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)))
                    )
                    .padding(16.dp)
            ) {
                AnimatedContent(
                    targetState = currentStory.caption,
                    transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(140)) },
                    label = "story_caption_transition"
                ) { cap ->
                    if (cap.isNotBlank()) {
                        Text(
                            text = buildHashtagAnnotatedString(
                                text = cap,
                                baseColor = Color.White,
                                hashtagColor = Color(0xFF80F5FF)
                            ),
                            color = Color.White,
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp)
                        )
                    } else {
                        Spacer(modifier = Modifier.height(0.dp))
                    }
                }

                val reactionCounts = remember(currentStory.reactions) {
                    currentStory.reactions.values.groupingBy { it }.eachCount()
                        .entries
                        .sortedByDescending { it.value }
                }

                if (currentStory.authorId == currentUserId) {
                    if (reactionCounts.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp)
                        ) {
                            reactionCounts.forEach { (emoji, count) ->
                                Surface(
                                    shape = CircleShape,
                                    color = Color.White.copy(alpha = 0.18f),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                                    modifier = Modifier.clickable { showViewersSheet = true }
                                ) {
                                    Text(
                                        text = if (count > 1) "$emoji $count" else emoji,
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }

                    val reactionCount = currentStory.reactions.size
                    val viewCount = countUniqueStoryViewers(currentStory)
                    val impressionCount = countStoryImpressions(currentStory)
                    val viewWord = if (viewCount == 1) "viewer" else "viewers"
                    val impWord = if (impressionCount == 1) "impression" else "impressions"
                    val viewsPillLabel = when {
                        ghostModeEnabled && reactionCount > 0 ->
                            "Views hidden • $reactionCount ${if (reactionCount == 1) "reaction" else "reactions"}"
                        ghostModeEnabled -> "Views hidden (Ghost Mode)"
                        else -> "$impressionCount $impWord • $viewCount $viewWord"
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.16f),
                            border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.28f)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .clickable { showViewersSheet = true }
                                .testTag("status_viewers_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (ghostModeEnabled) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = viewsPillLabel,
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Icon(
                                    imageVector = Icons.Filled.KeyboardArrowUp,
                                    contentDescription = "Open viewer list drawer",
                                    tint = Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Swipe up or tap for viewer list",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.68f)
                        )
                    }
                } else {
                    val myReaction = currentStory.reactions[currentUserId]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        STATUS_QUICK_REACTIONS.take(5).forEachIndexed { idx, emoji ->
                            val isSelected = myReaction == emoji
                            Surface(
                                shape = CircleShape,
                                color = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                                else Color.Black.copy(alpha = 0.35f),
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) Color.White
                                    else Color.White.copy(alpha = 0.28f)
                                ),
                                modifier = Modifier
                                    .size(48.dp)
                                    .semantics {
                                        contentDescription = if (isSelected) {
                                            "Remove $emoji reaction"
                                        } else {
                                            "React with $emoji"
                                        }
                                    }
                                    .clickable {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (!isSelected) {
                                            burstEmoji = emoji
                                            burstTrigger = System.currentTimeMillis()
                                        }
                                        onToggleReaction(currentStory, emoji)
                                    }
                                    .testTag("status_react_$idx")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = emoji,
                                        fontSize = if (isSelected) 24.sp else 20.sp
                                    )
                                }
                            }
                        }

                        // Opens full sliding quick emoji reactions sheet
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .size(48.dp)
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showReactionsSheet = true
                                }
                                .testTag("status_react_more")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.AddReaction,
                                    contentDescription = "More story reactions",
                                    tint = Color.White,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.36f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(CircleShape)
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showReplySheet = true
                                }
                                .testTag("status_reply_trigger")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (replyText.isNotBlank()) {
                                        replyText
                                    } else {
                                        "Reply to ${currentStory.authorName.substringBefore(" ")}..."
                                    },
                                    color = if (replyText.isNotBlank()) Color.White else Color.White.copy(alpha = 0.78f),
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1
                                )
                                Icon(
                                    imageVector = Icons.Filled.KeyboardArrowUp,
                                    contentDescription = "Slide up to reply",
                                    tint = Color.White.copy(alpha = 0.8f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                            modifier = Modifier.size(48.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showReplySheet = true
                                },
                                modifier = Modifier.testTag("status_reply_open_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = "Reply to story",
                                    tint = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showViewersSheet) {
        ModalBottomSheet(
            onDismissRequest = { showViewersSheet = false },
            containerColor = MaterialTheme.colorScheme.surface,
            modifier = Modifier.testTag("story_viewer_drawer")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Story Impressions & Viewers",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(
                        onClick = { showViewersSheet = false },
                        modifier = Modifier.testTag("story_viewer_drawer_close")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close viewer drawer",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                StoryAnalyticsContent(
                    story = currentStory,
                    directoryById = directoryById,
                    potentialAudienceCount = (directory.size - 1).coerceAtLeast(0),
                    ghostModeEnabled = ghostModeEnabled
                )
            }
        }
    }

    if (showReactionsSheet && currentStory.authorId != currentUserId) {
        val myReaction = currentStory.reactions[currentUserId]
        StoryQuickReactionsSheet(
            story = currentStory,
            myReaction = myReaction,
            onDismiss = { showReactionsSheet = false },
            onSelectEmoji = { emoji ->
                showReactionsSheet = false
                if (myReaction != emoji) {
                    burstEmoji = emoji
                    burstTrigger = System.currentTimeMillis()
                }
                onToggleReaction(currentStory, emoji)
            },
            onSwitchToReply = {
                showReactionsSheet = false
                showReplySheet = true
            }
        )
    }

    if (showReplySheet && currentStory.authorId != currentUserId) {
        StoryDirectReplySheet(
            story = currentStory,
            initialDraft = replyText,
            onDismiss = { showReplySheet = false },
            onSendReply = { message ->
                showReplySheet = false
                replyText = ""
                onReplyToStatus(currentStory, message)
            },
            onSwitchToReactions = {
                showReplySheet = false
                showReactionsSheet = true
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StoryAnalyticsContent(
    story: StatusStory,
    directoryById: Map<String, PublicProfile>,
    potentialAudienceCount: Int,
    ghostModeEnabled: Boolean
) {
    val resolvedViewers = remember(
        story.viewerIds,
        story.viewerNames,
        story.viewerTimestamps,
        story.reactions,
        directoryById
    ) {
        resolveStoryViewers(story, directoryById)
    }
    val viewerNameById = remember(resolvedViewers) {
        resolvedViewers.associate { it.key to it.displayName }
    }
    val reactionEntries = remember(story.reactions) {
        story.reactions.entries.toList()
    }
    val groupedReactions = remember(story.reactions) {
        story.reactions.values.groupingBy { it }.eachCount()
            .entries
            .sortedByDescending { it.value }
    }
    val totalViews = resolvedViewers.size
    val totalImpressions = countStoryImpressions(story)
    val totalReactions = reactionEntries.size
    val engagementPct = if (!ghostModeEnabled && totalViews > 0) {
        ((totalReactions * 100f) / totalViews).toInt().coerceAtMost(999)
    } else 0
    val topEmoji = groupedReactions.firstOrNull()?.key ?: "—"

    val nowMs = System.currentTimeMillis()
    val expiresAtMs = story.expiresAtMs.takeIf { it > 0L }
        ?: ((story.createdAt?.toDate()?.time ?: nowMs) + 24L * 60L * 60L * 1000L)
    val remainingMs = (expiresAtMs - nowMs).coerceAtLeast(0L)
    val remainingHours = remainingMs / (1000L * 60L * 60L)
    val remainingMins = (remainingMs / (1000L * 60L)) % 60L
    val lifeElapsedFraction = (1f - (remainingMs.toFloat() / (24f * 60f * 60f * 1000f))).coerceIn(0f, 1f)

    // KPI summary row
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AnalyticsStatCard(
            label = "Impressions",
            value = if (ghostModeEnabled) "Hidden" else totalImpressions.toString(),
            modifier = Modifier
                .weight(1f)
                .testTag("story_impressions_card")
        )
        AnalyticsStatCard(
            label = "Viewers",
            value = if (ghostModeEnabled) "Hidden" else totalViews.toString(),
            modifier = Modifier
                .weight(1f)
                .testTag("story_viewers_card")
        )
        AnalyticsStatCard(
            label = "Engage",
            value = if (ghostModeEnabled || totalViews == 0) "—" else "$engagementPct%",
            modifier = Modifier.weight(1f)
        )
        AnalyticsStatCard(
            label = "Top emoji",
            value = topEmoji,
            modifier = Modifier.weight(1f)
        )
    }

    Spacer(modifier = Modifier.height(14.dp))

    // Reach progress card (respects Ghost Mode)
    if (!ghostModeEnabled && potentialAudienceCount > 0) {
        val reachFraction = (totalViews.toFloat() / potentialAudienceCount.toFloat()).coerceIn(0f, 1f)
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Audience reach",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "$totalViews of $potentialAudienceCount users",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { reachFraction },
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
    }

    // Time remaining bar
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "24h window",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = if (remainingMs > 0L) "${remainingHours}h ${remainingMins}m left" else "Expired",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { lifeElapsedFraction },
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.78f),
                trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(CircleShape)
            )
        }
    }

    // Poll results breakdown (if story has a poll sticker)
    if (story.hasPoll) {
        val totalPollVotes = remember(story.pollVotes, story.pollOptions) {
            story.pollVotes.values.count { it.toInt() in story.pollOptions.indices }
        }
        val countsByOption = remember(story.pollVotes, story.pollOptions) {
            story.pollOptions.indices.map { idx ->
                story.pollVotes.values.count { it.toInt() == idx }
            }
        }
        val maxVotes = countsByOption.maxOrNull() ?: 0
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Poll results ($totalPollVotes ${if (totalPollVotes == 1) "vote" else "votes"})",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.testTag("story_analytics_poll_header")
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = story.pollQuestion,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            story.pollOptions.forEachIndexed { idx, optionLabel ->
                val count = countsByOption.getOrElse(idx) { 0 }
                val share = if (totalPollVotes > 0) count.toFloat() / totalPollVotes.toFloat() else 0f
                val pct = (share * 100f).toInt()
                val isLeading = totalPollVotes > 0 && count == maxVotes
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = optionLabel,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = if (isLeading) FontWeight.Bold else FontWeight.Normal,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "$pct% ($count)",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isLeading) FontWeight.Bold else FontWeight.Normal,
                            color = if (isLeading) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    LinearProgressIndicator(
                        progress = { share },
                        color = if (isLeading) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                        trackColor = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(CircleShape)
                    )
                }
            }
        }
    }

    // Reaction breakdown bars
    if (groupedReactions.isNotEmpty()) {
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Reaction breakdown ($totalReactions)",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            groupedReactions.forEach { (emoji, count) ->
                val share = (count.toFloat() / totalReactions.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                val pct = (share * 100f).toInt()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(text = emoji, fontSize = 18.sp)
                    LinearProgressIndicator(
                        progress = { share },
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .weight(1f)
                            .height(8.dp)
                            .clip(CircleShape)
                    )
                    Text(
                        text = "$count ($pct%)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
        reactionEntries.forEach { (reactorId, emoji) ->
            val profile = directoryById[reactorId]
            val displayName = profile?.displayName?.takeIf { it.isNotBlank() }
                ?: viewerNameById[reactorId]?.takeIf { it.isNotBlank() }
                ?: "Pulse User"
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PulseAvatar(
                    name = displayName,
                    colorSeed = reactorId,
                    avatarBase64 = profile?.avatarBase64.orEmpty(),
                    size = 38.dp
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(text = emoji, fontSize = 20.sp)
            }
        }
    }

    Spacer(modifier = Modifier.height(14.dp))

    if (ghostModeEnabled) {
        Text(
            text = "Viewer List Hidden",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Because Ghost Mode is enabled, your own status viewer list and reach metrics are hidden while you browse other statuses privately. Turn off Ghost Mode to restore mutual view tracking.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 6.dp)
        )
    } else {
        var viewerSearch by remember(story.id) { mutableStateOf("") }
        var reactedOnly by remember(story.id) { mutableStateOf(false) }
        val filteredViewers = remember(resolvedViewers, viewerSearch, reactedOnly) {
            val q = viewerSearch.trim().lowercase()
            resolvedViewers.filter { entry ->
                val matchesSearch = q.isEmpty() || entry.displayName.lowercase().contains(q)
                val matchesReaction = !reactedOnly || !entry.reactionEmoji.isNullOrBlank()
                matchesSearch && matchesReaction
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Viewed by ${resolvedViewers.size}",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag("story_viewer_count_header")
            )
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
            ) {
                Text(
                    text = "$totalImpressions impressions",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        if (resolvedViewers.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = viewerSearch,
                    onValueChange = { viewerSearch = it },
                    placeholder = { Text("Search viewers...", maxLines = 1) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = {
                        if (viewerSearch.isNotEmpty()) {
                            IconButton(onClick = { viewerSearch = "" }) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Clear viewer search",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("story_viewer_search_input")
                )
                FilterChip(
                    selected = reactedOnly,
                    onClick = { reactedOnly = !reactedOnly },
                    label = { Text("Reacted") },
                    modifier = Modifier.testTag("story_viewer_reacted_filter")
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
        if (resolvedViewers.isEmpty()) {
            Text(
                text = "No views yet — check back soon!",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 18.dp)
            )
        } else if (filteredViewers.isEmpty()) {
            Text(
                text = "No viewers match your filter.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 18.dp)
            )
        } else {
            filteredViewers.forEach { viewerEntry ->
                val viewedLabel = viewerEntry.viewedAtMs?.let {
                    formatRelativeTimestamp(com.google.firebase.Timestamp(java.util.Date(it)))
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 9.dp)
                        .testTag("story_viewer_row_${viewerEntry.key}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PulseAvatar(
                        name = viewerEntry.displayName,
                        colorSeed = viewerEntry.key,
                        avatarBase64 = viewerEntry.avatarBase64,
                        size = 38.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = viewerEntry.displayName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!viewedLabel.isNullOrBlank()) {
                            Text(
                                text = "Viewed $viewedLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (!viewerEntry.reactionEmoji.isNullOrBlank()) {
                        Text(text = viewerEntry.reactionEmoji, fontSize = 20.sp)
                    }
                }
            }
        }
    }
}

private data class StoryViewerEntry(
    val key: String,
    val displayName: String,
    val avatarBase64: String,
    val viewedAtMs: Long?,
    val reactionEmoji: String?
)

private fun countUniqueStoryViewers(story: StatusStory): Int {
    val distinctIds = story.viewerIds.asSequence().filter { it.isNotBlank() }.toSet().size
    return maxOf(distinctIds, story.viewerNames.size)
}

private fun countStoryImpressions(story: StatusStory): Int {
    val uniqueViewers = countUniqueStoryViewers(story)
    val pollVotes = story.pollVotes.values.count { it.toInt() in story.pollOptions.indices }
    return uniqueViewers + story.reactions.size + pollVotes
}

private fun resolveStoryViewers(
    story: StatusStory,
    directoryById: Map<String, PublicProfile>
): List<StoryViewerEntry> {
    val entries = LinkedHashMap<String, StoryViewerEntry>()
    story.viewerIds.forEachIndexed { idx, rawId ->
        val id = rawId.trim()
        if (id.isEmpty() || entries.containsKey(id)) return@forEachIndexed
        val profile = directoryById[id]
        val fallbackName = story.viewerNames.getOrNull(idx)?.takeIf { it.isNotBlank() }
        val displayName = profile?.displayName?.takeIf { it.isNotBlank() }
            ?: fallbackName
            ?: "Pulse User"
        entries[id] = StoryViewerEntry(
            key = id,
            displayName = displayName,
            avatarBase64 = profile?.avatarBase64.orEmpty(),
            viewedAtMs = story.viewerTimestamps[id],
            reactionEmoji = story.reactions[id]
        )
    }
    if (story.viewerNames.size > story.viewerIds.size) {
        for (idx in story.viewerIds.size until story.viewerNames.size) {
            val name = story.viewerNames[idx].trim()
            if (name.isEmpty()) continue
            val fallbackKey = "legacy_${idx}_$name"
            entries[fallbackKey] = StoryViewerEntry(
                key = fallbackKey,
                displayName = name,
                avatarBase64 = "",
                viewedAtMs = null,
                reactionEmoji = null
            )
        }
    }
    return entries.values.sortedWith(
        compareByDescending<StoryViewerEntry> { it.viewedAtMs ?: 0L }
            .thenBy { it.displayName.lowercase() }
    )
}

@Composable
private fun AnalyticsStatCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PollStickerEditorCard(
    question: String,
    onQuestionChange: (String) -> Unit,
    options: List<String>,
    onOptionChange: (Int, String) -> Unit,
    onAddOption: () -> Unit,
    onRemoveOption: (Int) -> Unit,
    onRemovePoll: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color.White.copy(alpha = 0.96f),
        shadowElevation = 8.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("poll_sticker_editor_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Poll,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "POLL STICKER",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(
                    onClick = onRemovePoll,
                    modifier = Modifier.testTag("remove_poll_sticker_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Remove poll sticker",
                        tint = Color(0xFF475569)
                    )
                }
            }

            OutlinedTextField(
                value = question,
                onValueChange = onQuestionChange,
                placeholder = { Text("Ask a question...", color = Color(0xFF64748B)) },
                singleLine = false,
                maxLines = 2,
                textStyle = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF0F172A)
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = Color(0xFFCBD5E1),
                    focusedContainerColor = Color(0xFFF8FAFC),
                    unfocusedContainerColor = Color(0xFFF8FAFC)
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("poll_question_input")
            )

            options.forEachIndexed { idx, value ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = value,
                        onValueChange = { onOptionChange(idx, it) },
                        placeholder = {
                            Text("Option ${idx + 1}", color = Color(0xFF64748B))
                        },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = Color(0xFF0F172A)),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = Color(0xFFCBD5E1),
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("poll_option_input_$idx")
                    )
                    if (options.size > 2) {
                        IconButton(
                            onClick = { onRemoveOption(idx) },
                            modifier = Modifier.testTag("poll_remove_option_$idx")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Remove option ${idx + 1}",
                                tint = Color(0xFF64748B)
                            )
                        }
                    }
                }
            }

            if (options.size < 4) {
                OutlinedButton(
                    onClick = onAddOption,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("poll_add_option_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add option")
                }
            }
        }
    }
}

@Composable
private fun StoryPollStickerCard(
    story: StatusStory,
    currentUserId: String,
    isAuthor: Boolean,
    onVote: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val myVoteIndex = story.pollVotes[currentUserId]?.toInt()?.takeIf { it in story.pollOptions.indices }
    val validVoteCounts = remember(story.pollVotes, story.pollOptions) {
        story.pollOptions.indices.map { idx ->
            story.pollVotes.values.count { it.toInt() == idx }
        }
    }
    val totalVotes = remember(validVoteCounts) { validVoteCounts.sum() }
    val maxVotes = remember(validVoteCounts) { validVoteCounts.maxOrNull() ?: 0 }
    val showResults = myVoteIndex != null || isAuthor

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color.White.copy(alpha = 0.95f),
        shadowElevation = 10.dp,
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(story.id) {
                detectTapGestures { /* Consume taps inside the poll sticker so story does not advance */ }
            }
            .testTag("story_poll_sticker_${story.id}")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Poll,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "POLL",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Text(
                    text = when {
                        totalVotes == 0 && !showResults -> "Tap to vote"
                        totalVotes == 1 -> "1 vote"
                        else -> "$totalVotes votes"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF475569),
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.testTag("poll_total_votes_label")
                )
            }

            Text(
                text = story.pollQuestion,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF0F172A),
                lineHeight = 22.sp
            )

            story.pollOptions.forEachIndexed { idx, optionLabel ->
                val count = validVoteCounts.getOrElse(idx) { 0 }
                val targetFraction = if (showResults && totalVotes > 0) {
                    (count.toFloat() / totalVotes.toFloat()).coerceIn(0f, 1f)
                } else 0f
                val animatedFraction by animateFloatAsState(
                    targetValue = targetFraction,
                    animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
                    label = "poll_bar_$idx"
                )
                val pct = if (totalVotes > 0) ((count * 100f) / totalVotes).toInt() else 0
                val isSelected = myVoteIndex == idx
                val isWinner = showResults && totalVotes > 0 && count == maxVotes
                val barColor = when {
                    isSelected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
                    isWinner -> MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                    else -> Color(0xFFE2E8F0)
                }
                val borderColor = when {
                    isSelected -> MaterialTheme.colorScheme.primary
                    isWinner -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                    else -> Color(0xFFCBD5E1)
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFF8FAFC),
                    border = BorderStroke(if (isSelected) 1.8.dp else 1.dp, borderColor),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(14.dp))
                        .semantics {
                            contentDescription = if (showResults) {
                                "$optionLabel, $pct percent, $count votes${if (isSelected) ", selected" else ""}"
                            } else {
                                "Vote for $optionLabel"
                            }
                        }
                        .clickable { onVote(idx) }
                        .testTag("poll_option_button_$idx")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        if (showResults && animatedFraction > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(animatedFraction)
                                    .fillMaxSize()
                                    .background(barColor)
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = "Your vote",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Text(
                                    text = optionLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isSelected || isWinner) FontWeight.Bold else FontWeight.Medium,
                                    color = Color(0xFF0F172A),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (showResults) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "$pct%",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected || isWinner) MaterialTheme.colorScheme.primary
                                    else Color(0xFF334155),
                                    modifier = Modifier.testTag("poll_option_pct_$idx")
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

