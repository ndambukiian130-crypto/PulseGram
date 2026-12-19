package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Visibility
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.ImageUtils
import com.example.data.StatusStory
import com.example.data.UserProfile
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

@Composable
fun StatusTabScreen(
    profile: UserProfile?,
    statuses: List<StatusStory>,
    currentUserId: String,
    onCreateStatusClick: () -> Unit,
    onOpenAuthorStatuses: (String) -> Unit
) {
    val myStatuses = remember(statuses, currentUserId) {
        statuses.filter { it.authorId == currentUserId }
    }
    val peerGroups = remember(statuses, currentUserId) {
        statuses.filter { it.authorId != currentUserId }.groupBy { it.authorId }
    }
    val recentGroups = peerGroups.filterValues { list -> list.any { !it.viewedByMe } }
    val viewedGroups = peerGroups.filterValues { list -> list.all { it.viewedByMe } }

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
                    Column {
                        Text(
                            text = "24h Status",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Stories disappear after 24 hours",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = onCreateStatusClick,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("create_status_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("New Status")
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
                            name = profile?.displayName ?: "You",
                            avatarKey = "teal",
                            avatarBase64 = profile?.avatarBase64 ?: "",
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
                                text = if (myStatuses.isEmpty()) "Tap to add a text or photo status"
                                else "${myStatuses.size} active • ${myStatuses.sumOf { it.viewerNames.size }} views",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = onCreateStatusClick) {
                            Icon(Icons.Filled.Edit, contentDescription = "Add status", tint = MaterialTheme.colorScheme.primary)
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
                    StatusAuthorRow(
                        statuses = list,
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
                    StatusAuthorRow(
                        statuses = list,
                        unseen = false,
                        onClick = { onOpenAuthorStatuses(authorId) }
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusAuthorRow(
    statuses: List<StatusStory>,
    unseen: Boolean,
    onClick: () -> Unit
) {
    val latest = statuses.first()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PulseAvatar(
            name = latest.authorName,
            avatarKey = latest.authorAvatarKey,
            size = 54.dp,
            ringState = if (unseen) StoryRingState.UNSEEN else StoryRingState.VIEWED
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = latest.authorName,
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
                photoBase64 = ImageUtils.compressUriToBase64(context, uri, maxDimension = 840, quality = 72)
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
                    drawableKey = "",
                    contentDescription = "Selected photo status",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Top bar controls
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

            // Center Editor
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

            // Bottom Controls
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullScreenStatusViewer(
    statuses: List<StatusStory>,
    initialAuthorId: String,
    currentUserId: String,
    myDisplayName: String,
    onDismiss: () -> Unit,
    onMarkViewed: (StatusStory, String) -> Unit,
    onReplyToStatus: (StatusStory, String) -> Unit
) {
    BackHandler { onDismiss() }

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

    val currentGroup = orderedGroups.getOrNull(authorGroupIndex)?.value.orEmpty()
    val currentStory = currentGroup.getOrNull(storyIndex)

    if (currentStory == null) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }

    LaunchedEffect(currentStory.id) {
        progress = 0f
        if (!currentStory.viewedByMe) {
            onMarkViewed(currentStory, myDisplayName)
        }
        while (progress < 1f) {
            delay(50)
            if (!isPaused && !showViewersSheet) {
                progress += 0.01f // 5 seconds total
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
                    drawableKey = currentStory.drawableKey,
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

            // Segmented progress + Header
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
                        avatarKey = currentStory.authorAvatarKey,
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
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close story", tint = Color.White)
                    }
                }
            }

            // Bottom Caption + Owner Viewers / Quick Reply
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

                if (currentStory.authorId == currentUserId) {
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
                            Icon(Icons.Filled.Visibility, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Text(
                                text = "${currentStory.viewerNames.size} views",
                                color = Color.White,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                } else {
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
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "Viewed by ${currentStory.viewerNames.size}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                if (currentStory.viewerNames.isEmpty()) {
                    Text(
                        text = "No views yet — check back soon!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                } else {
                    currentStory.viewerNames.forEach { viewer ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PulseAvatar(name = viewer, size = 40.dp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = viewer,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }
}
