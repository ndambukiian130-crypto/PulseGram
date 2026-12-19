package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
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
import com.example.data.ImagePreset
import com.example.data.ImageUtils
import com.example.data.PublicProfile
import com.example.data.StatusStory
import com.example.ui.components.GhostToggleChip
import com.example.ui.components.PulseAvatar
import com.example.ui.components.PulseMediaImage
import com.example.ui.components.StoryRingState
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
    val myStatuses = remember(statuses, currentUserId) {
        statuses.filter { it.authorId == currentUserId }
    }
    val peerGroups = remember(statuses, currentUserId) {
        statuses.filter { it.authorId != currentUserId }.groupBy { it.authorId }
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
                            else "Disappears after 24 hours",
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "My Status",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = when {
                                    myStatuses.isEmpty() -> "Tap to add a text or photo status"
                                    ghostModeEnabled -> "${myStatuses.size} active • Viewer list hidden (Ghost ON)"
                                    else -> "${myStatuses.size} active • ${myStatuses.sumOf { it.viewerNames.size }} views"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (myStatuses.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    selectedAnalyticsIdx = 0
                                    showAnalyticsSheet = true
                                },
                                modifier = Modifier.testTag("open_story_analytics_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.BarChart,
                                    contentDescription = "Story viewer analytics",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        IconButton(onClick = onCreateStatusClick) {
                            Icon(Icons.Filled.Edit, contentDescription = "Add status", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            if (peerGroups.isEmpty()) {
                item(key = "empty_peer_statuses") {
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
                            text = "Live 24-hour statuses shared by registered users will appear here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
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
        val totalViewsAll = myStatuses.sumOf { it.viewerIds.size }
        val totalReactionsAll = myStatuses.sumOf { it.reactions.size }

        ModalBottomSheet(
            onDismissRequest = { showAnalyticsSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp)
            ) {
                Text(
                    text = "Story Viewer Analytics",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (ghostModeEnabled) "Views hidden while Ghost Mode is enabled"
                    else "Live stats across your active 24h stories",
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
                        label = "Total views",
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
            Text(
                text = "${formatRelativeTimestamp(latest.createdAt)} • ${statuses.size} ${if (statuses.size == 1) "update" else "updates"}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun CreateStatusModal(
    onDismiss: () -> Unit,
    onPublish: (
        textStatus: Boolean,
        textContent: String,
        gradientIndex: Int,
        fontStyleIndex: Int,
        imageBase64: String?,
        caption: String
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isTextMode by remember { mutableStateOf(true) }
    var textContent by remember { mutableStateOf("") }
    var gradientIdx by remember { mutableIntStateOf(1) }
    var fontIdx by remember { mutableIntStateOf(0) }
    var photoBase64 by remember { mutableStateOf<String?>(null) }
    var photoCaption by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                photoBase64 = ImageUtils.compressUriToBase64(context, uri, ImagePreset.STATUS_PHOTO)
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
            if (!isTextMode && !photoBase64.isNullOrBlank()) {
                PulseMediaImage(
                    imageBase64 = photoBase64 ?: "",
                    contentDescription = "Selected photo status",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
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
                            if (photoBase64 == null) {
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
                        .padding(horizontal = 28.dp, vertical = 100.dp),
                    contentAlignment = Alignment.Center
                ) {
                    OutlinedTextField(
                        value = textContent,
                        onValueChange = { if (it.length <= 280) textContent = it },
                        placeholder = {
                            Text(
                                "Type a status update...",
                                color = Color.White.copy(alpha = 0.65f),
                                fontSize = 24.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        },
                        textStyle = MaterialTheme.typography.headlineSmall.copy(
                            color = Color.White,
                            fontFamily = chosenFamily,
                            fontStyle = if (fontIdx == 2) FontStyle.Italic else FontStyle.Normal,
                            textAlign = TextAlign.Center,
                            fontSize = 26.sp,
                            lineHeight = 34.sp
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
                }
            } else if (photoBase64 == null) {
                OutlinedButton(
                    onClick = {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.6f)),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Icon(Icons.Filled.Image, contentDescription = null, tint = Color.White)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Pick Photo from Gallery", color = Color.White)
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

                val canPublish = if (isTextMode) textContent.isNotBlank() else !photoBase64.isNullOrBlank()
                Button(
                    onClick = {
                        onPublish(isTextMode, textContent, gradientIdx, fontIdx, photoBase64, photoCaption)
                    },
                    enabled = canPublish,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("publish_status_button")
                ) {
                    Text("Share Status", fontWeight = FontWeight.Bold)
                }
            }
        }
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
    var isPaused by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var replyText by remember { mutableStateOf("") }
    var showViewersSheet by remember { mutableStateOf(false) }
    var burstEmoji by remember { mutableStateOf("") }
    var burstTrigger by remember { mutableLongStateOf(0L) }
    val burstProgress = remember { Animatable(0f) }

    val currentGroup = orderedGroups.getOrNull(authorGroupIndex)?.value.orEmpty()
    val currentStory = currentGroup.getOrNull(storyIndex)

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

    LaunchedEffect(currentStory.id, ghostModeEnabled) {
        progress = 0f
        if (!ghostModeEnabled && currentStory.authorId != currentUserId && currentUserId !in currentStory.viewerIds) {
            onMarkViewed(currentStory)
        }
        while (progress < 1f) {
            delay(50)
            if (!isPaused && !showViewersSheet) {
                progress += 0.01f
            }
        }
        if (storyIndex < currentGroup.lastIndex) {
            storyIndex++
        } else if (authorGroupIndex < orderedGroups.lastIndex) {
            authorGroupIndex++
            storyIndex = 0
        } else {
            onDismiss()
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
                    if (currentStory.textStatus) Brush.linearGradient(gradientForIndex(currentStory.gradientIndex))
                    else Brush.verticalGradient(listOf(Color.Black, Color(0xFF101820)))
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .pointerInput(currentStory.id) {
                    detectTapGestures(
                        onPress = {
                            isPaused = true
                            tryAwaitRelease()
                            isPaused = false
                        },
                        onTap = { offset ->
                            if (offset.x < size.width * 0.35f) {
                                if (storyIndex > 0) {
                                    storyIndex--
                                } else if (authorGroupIndex > 0) {
                                    authorGroupIndex--
                                    storyIndex = 0
                                }
                            } else {
                                if (storyIndex < currentGroup.lastIndex) {
                                    storyIndex++
                                } else if (authorGroupIndex < orderedGroups.lastIndex) {
                                    authorGroupIndex++
                                    storyIndex = 0
                                } else {
                                    onDismiss()
                                }
                            }
                        }
                    )
                }
        ) {
            if (!currentStory.textStatus) {
                PulseMediaImage(
                    imageBase64 = currentStory.imageBase64,
                    contentDescription = currentStory.caption.ifBlank { "Status photo" },
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                val family = when (currentStory.fontStyleIndex.toInt()) {
                    1 -> SpaceGroteskFamily
                    2 -> FontFamily.Serif
                    else -> PlusJakartaSansFamily
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = currentStory.textContent,
                        color = Color.White,
                        fontFamily = family,
                        fontStyle = if (currentStory.fontStyleIndex == 2L) FontStyle.Italic else FontStyle.Normal,
                        fontSize = 26.sp,
                        lineHeight = 35.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent))
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    currentGroup.forEachIndexed { idx, _ ->
                        val segProgress = when {
                            idx < storyIndex -> 1f
                            idx == storyIndex -> progress
                            else -> 0f
                        }
                        LinearProgressIndicator(
                            progress = { segProgress },
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.35f),
                            modifier = Modifier
                                .weight(1f)
                                .height(3.dp)
                                .clip(CircleShape)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PulseAvatar(
                        name = currentStory.authorName,
                        colorSeed = currentStory.authorId,
                        avatarBase64 = currentStory.authorAvatarBase64,
                        size = 38.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = currentStory.authorName,
                            color = Color.White,
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = formatRelativeTimestamp(currentStory.createdAt),
                            color = Color.White.copy(alpha = 0.78f),
                            style = MaterialTheme.typography.labelSmall
                        )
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
                if (currentStory.caption.isNotBlank()) {
                    Text(
                        text = currentStory.caption,
                        color = Color.White,
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                    )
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
                    val viewsPillLabel = when {
                        ghostModeEnabled && reactionCount > 0 ->
                            "Views hidden • $reactionCount ${if (reactionCount == 1) "reaction" else "reactions"}"
                        ghostModeEnabled -> "Views hidden (Ghost Mode)"
                        reactionCount > 0 ->
                            "${currentStory.viewerNames.size} views • $reactionCount ${if (reactionCount == 1) "reaction" else "reactions"}"
                        else -> "${currentStory.viewerNames.size} views"
                    }

                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.16f),
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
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
                        }
                    }
                } else {
                    val myReaction = currentStory.reactions[currentUserId]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        STATUS_QUICK_REACTIONS.forEachIndexed { idx, emoji ->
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
                                        fontSize = if (isSelected) 24.sp else 21.sp
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = replyText,
                            onValueChange = { replyText = it },
                            placeholder = { Text("Reply to ${currentStory.authorName.substringBefore(" ")}...", color = Color.White.copy(alpha = 0.7f)) },
                            singleLine = true,
                            shape = CircleShape,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = Color.White.copy(alpha = 0.7f),
                                unfocusedBorderColor = Color.White.copy(alpha = 0.4f),
                                focusedContainerColor = Color.Black.copy(alpha = 0.3f),
                                unfocusedContainerColor = Color.Black.copy(alpha = 0.3f)
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        IconButton(
                            onClick = {
                                if (replyText.isNotBlank()) {
                                    onReplyToStatus(currentStory, replyText)
                                    replyText = ""
                                }
                            },
                            enabled = replyText.isNotBlank()
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send status reply", tint = Color.White)
                        }
                    }
                }
            }
        }
    }

    if (showViewersSheet) {
        ModalBottomSheet(
            onDismissRequest = { showViewersSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp)
            ) {
                Text(
                    text = "Story Insights",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StoryAnalyticsContent(
    story: StatusStory,
    directoryById: Map<String, PublicProfile>,
    potentialAudienceCount: Int,
    ghostModeEnabled: Boolean
) {
    val viewerNameById = remember(story.viewerIds, story.viewerNames) {
        story.viewerIds.mapIndexedNotNull { idx, id ->
            story.viewerNames.getOrNull(idx)?.let { id to it }
        }.toMap()
    }
    val reactionEntries = remember(story.reactions) {
        story.reactions.entries.toList()
    }
    val groupedReactions = remember(story.reactions) {
        story.reactions.values.groupingBy { it }.eachCount()
            .entries
            .sortedByDescending { it.value }
    }
    val totalViews = story.viewerIds.size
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
            label = "Views",
            value = if (ghostModeEnabled) "Hidden" else totalViews.toString(),
            modifier = Modifier.weight(1f)
        )
        AnalyticsStatCard(
            label = "Engagement",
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
        Text(
            text = "Viewed by ${story.viewerNames.size}",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(8.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
        if (story.viewerNames.isEmpty()) {
            Text(
                text = "No views yet — check back soon!",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 18.dp)
            )
        } else {
            story.viewerNames.forEachIndexed { idx, viewer ->
                val viewerId = story.viewerIds.getOrNull(idx)
                val viewerEmoji = viewerId?.let { story.reactions[it] }
                val viewedAtMs = viewerId?.let { story.viewerTimestamps[it] }
                val viewedLabel = viewedAtMs?.let {
                    formatRelativeTimestamp(com.google.firebase.Timestamp(java.util.Date(it)))
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PulseAvatar(
                        name = viewer,
                        colorSeed = viewerId ?: viewer,
                        avatarBase64 = viewerId?.let { directoryById[it]?.avatarBase64 }.orEmpty(),
                        size = 38.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = viewer,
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
                    if (!viewerEmoji.isNullOrBlank()) {
                        Text(text = viewerEmoji, fontSize = 20.sp)
                    }
                }
            }
        }
    }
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
