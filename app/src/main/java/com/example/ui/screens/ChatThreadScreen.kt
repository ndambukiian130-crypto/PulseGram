package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallMissedOutgoing
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.launch
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.AttachmentReadResult
import com.example.data.ChatMessage
import com.example.data.ChatThemeConfig
import com.example.data.ChatThread
import com.example.data.CursorPaginationMerger
import com.example.data.EphemeralTimerOption
import com.example.data.FileAttachmentUtils
import com.example.data.ImagePreset
import com.example.data.ImageUtils
import com.example.data.MediaBudget
import com.example.data.PendingMessage
import com.example.data.reconcilePendingMessages
import com.example.data.PublicProfile
import com.example.data.PulseE2eeCrypto
import com.example.data.VoicePlaybackState
import com.example.data.VoiceRecordingState
import com.example.ui.components.FullScreenImageLightbox
import com.example.ui.components.GhostIcon
import com.example.ui.components.MessageStatusCheckmarks
import com.example.ui.components.PulseAvatar
import com.example.ui.components.PulseMediaImage
import com.example.ui.components.formatTimeHHMM
import com.example.ui.theme.LocalPulseColors
import com.example.ui.theme.PulseCoral
import com.example.ui.theme.PulseViolet
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private val QUICK_REACTIONS = listOf("❤️", "😂", "😮", "😢", "🙏", "👍")
private val COMPOSER_EMOJIS = listOf("🔥", "✨", "❤️", "😂", "🙌", "😍", "🚀", "☕", "🎶", "👀", "💯", "🥳")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatThreadScreen(
    chat: ChatThread,
    messages: List<ChatMessage>,
    pendingMessages: List<PendingMessage> = emptyList(),
    hasMoreMessages: Boolean = false,
    isLoadingMoreMessages: Boolean = false,
    directory: List<PublicProfile>,
    myProfile: PublicProfile?,
    currentUserId: String,
    ghostModeEnabled: Boolean,
    recordingState: VoiceRecordingState,
    playbackState: VoicePlaybackState,
    onBack: () -> Unit,
    onLoadMoreMessages: () -> Unit = {},
    onTextChanged: (String) -> Unit,
    onSendMessage: (text: String, imageBase64: String?, replyToId: String?, replyPreview: String?) -> Unit,
    onSendFileMessage: (
        fileBase64: String,
        fileName: String,
        fileMimeType: String,
        fileSize: Long,
        messageType: String,
        caption: String,
        replyToId: String?,
        replyPreview: String?
    ) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onRetryPendingMessage: (PendingMessage) -> Unit = {},
    onDismissPendingMessage: (String) -> Unit = {},
    onStartVoiceRecording: (replyToId: String?, replyPreview: String?) -> Unit,
    onStopAndSendVoiceNote: (replyToId: String?, replyPreview: String?) -> Unit,
    onCancelVoiceRecording: () -> Unit,
    onToggleVoicePlayback: (ChatMessage) -> Unit,
    onCycleVoiceSpeed: () -> Unit = {},
    onCycleVoiceFilter: () -> Unit = {},
    onStartCall: (peer: PublicProfile, isVideo: Boolean) -> Unit,
    onToggleReaction: (ChatMessage, String) -> Unit,
    onToggleStarMessage: (ChatMessage) -> Unit = {},
    onDeleteMessage: (String) -> Unit,
    onSetEphemeralTimer: (Long) -> Unit = {},
    onPurgeExpiredMessages: (List<String>) -> Unit = {},
    onOpenUserProfile: (PublicProfile) -> Unit = {},
    allChats: List<ChatThread> = emptyList(),
    onForwardMessage: (ChatMessage, List<ChatThread>, () -> Unit) -> Unit = { _, _, _ -> },
    onAddGroupMembers: (List<PublicProfile>, () -> Unit) -> Unit,
    onRemoveGroupMember: (String) -> Unit,
    onRenameGroup: (String, () -> Unit) -> Unit,
    onLeaveGroup: () -> Unit,
    chatThemeConfig: ChatThemeConfig = ChatThemeConfig(),
    isDarkTheme: Boolean = true,
    onUpdateChatTheme: (ChatThemeConfig?) -> Unit = {},
    targetJumpMessageId: String? = null,
    onTargetJumpMessageConsumed: () -> Unit = {},
    onToast: (String) -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var inputText by remember { mutableStateOf("") }
    var pendingImageBase64 by remember { mutableStateOf<String?>(null) }
    var isCompressingPhoto by remember { mutableStateOf(false) }
    var previewPendingPhoto by remember { mutableStateOf(false) }
    var showThemeSheet by remember { mutableStateOf(false) }
    var wallpaperPhotoRevision by remember { mutableStateOf(0) }
    val chatAccent = remember(chatThemeConfig.accentIndex) { chatAccentColor(chatThemeConfig.accentIndex) }
    val customOutgoingBubble = remember(chatThemeConfig.accentIndex, isDarkTheme) {
        chatOutgoingBubbleColor(chatThemeConfig.accentIndex, isDarkTheme)
    }
    var replyTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var selectedMessageForActions by remember { mutableStateOf<ChatMessage?>(null) }
    var forwardTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var showEmojiDrawer by remember { mutableStateOf(false) }
    var lightboxMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var showGroupInfoSheet by remember { mutableStateOf(false) }
    var showSearchBar by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showSharedMediaSheet by remember { mutableStateOf(false) }
    var showAttachmentSheet by remember { mutableStateOf(false) }
    var showE2eeInfoDialog by remember { mutableStateOf(false) }
    var showEphemeralTimerDialog by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var lastSendClickMs by remember { mutableLongStateOf(0L) }
    var lastSendFingerprint by remember { mutableStateOf("") }
    var highlightedMessageId by remember { mutableStateOf<String?>(null) }
    var oversizedAttachment by remember { mutableStateOf<Triple<Uri, String, Long>?>(null) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    val hasEphemeralMessages = remember(messages) {
        messages.any { it.expiresAtMs > 0L }
    }
    LaunchedEffect(chat.id, hasEphemeralMessages, messages.size) {
        nowMs = System.currentTimeMillis()
        val initialExpired = messages
            .filter { PulseE2eeCrypto.isMessageExpired(it, nowMs) }
            .map { it.id }
        if (initialExpired.isNotEmpty()) {
            onPurgeExpiredMessages(initialExpired)
        }
        if (!hasEphemeralMessages) return@LaunchedEffect
        while (true) {
            delay(1000L)
            val tickNow = System.currentTimeMillis()
            nowMs = tickNow
            val expiredIds = messages
                .filter { PulseE2eeCrypto.isMessageExpired(it, tickNow) }
                .map { it.id }
            if (expiredIds.isNotEmpty()) {
                onPurgeExpiredMessages(expiredIds)
            }
        }
    }

    val filteredMessages = remember(messages, searchQuery, nowMs) {
        val deduplicated = CursorPaginationMerger.deduplicateCallMessages(messages)
            .filterNot { PulseE2eeCrypto.isMessageExpired(it, nowMs) }
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) deduplicated
        else deduplicated.filter {
            !it.deleted && (
                it.text.lowercase().contains(q) ||
                    it.senderName.lowercase().contains(q) ||
                    it.fileName.lowercase().contains(q)
                )
        }
    }
    val lastOutgoingMessageId = remember(filteredMessages, currentUserId) {
        filteredMessages.lastOrNull {
            it.senderId == currentUserId && !it.deleted && it.messageType != "call"
        }?.id
    }
    val chatPending = remember(pendingMessages, chat.id, filteredMessages) {
        reconcilePendingMessages(
            pending = pendingMessages,
            confirmedMessages = filteredMessages,
            chatIdFilter = chat.id
        )
    }
    val canLoadMore = hasMoreMessages && searchQuery.isBlank()
    val sharedMedia = remember(messages) {
        messages.filter {
            !it.deleted && (
                it.imageBase64.isNotBlank() ||
                    it.audioBase64.isNotBlank() ||
                    it.audioUrl.isNotBlank() ||
                    it.fileBase64.isNotBlank()
                )
        }
    }
    val showJumpToBottom by remember {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 6 && lastVisible < total - 3
        }
    }

    val directoryById = remember(directory, myProfile, currentUserId) {
        buildMap {
            directory.forEach { put(it.userId, it) }
            if (myProfile != null) put(currentUserId, myProfile)
        }
    }

    val peerId = if (!chat.groupChat) chat.participantIds.firstOrNull { it != currentUserId } else null
    val peerProfile = peerId?.let { directoryById[it] }
    val chatTitle = if (chat.groupChat) {
        chat.groupName.ifBlank { "Group Chat" }
    } else {
        peerProfile?.displayName?.ifBlank { null }
            ?: peerId?.let { chat.participantNames[it] }
            ?: "Pulse User"
    }

    val activeTypers = if (ghostModeEnabled) {
        emptyList()
    } else {
        chat.typingUids.filter { uid ->
            uid != currentUserId && directoryById[uid]?.ghostMode != true
        }
    }

    val headerSubtitle = when {
        activeTypers.isNotEmpty() -> {
            if (!chat.groupChat) "typing..."
            else if (activeTypers.size == 1) {
                val typer = directoryById[activeTypers.first()]?.displayName
                    ?: chat.participantNames[activeTypers.first()]
                    ?: "Someone"
                "${typer.substringBefore(" ")} is typing..."
            } else "${activeTypers.size} people typing..."
        }
        chat.groupChat -> "${chat.participantIds.size} members • Tap info to manage"
        ghostModeEnabled || peerProfile?.ghostMode == true -> "Private mode"
        peerProfile?.online == true -> "Online"
        else -> peerProfile?.lastSeenLabel?.ifBlank { "Offline" } ?: "Offline"
    }

    var pendingCallVideo by remember { mutableStateOf<Boolean?>(null) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onStartVoiceRecording(
                replyTarget?.id,
                replyTarget?.text?.ifBlank { if (replyTarget?.audioBase64?.isNotBlank() == true) "Voice note" else "Photo" }
            )
        } else {
            onToast("Microphone permission is needed to record voice notes.")
        }
    }

    val callPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val videoRequested = pendingCallVideo ?: false
        pendingCallVideo = null
        val audioGranted = results[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val cameraGranted = !videoRequested ||
            results[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (audioGranted && cameraGranted) {
            val target = peerProfile ?: peerId?.let {
                PublicProfile(
                    userId = it,
                    displayName = chat.participantNames[it] ?: "Pulse User",
                    username = chat.participantHandles[it] ?: "user"
                )
            }
            if (target != null) {
                onStartCall(target, videoRequested)
            }
        } else {
            onToast("Audio/Camera permission is required for WebRTC calls.")
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isCompressingPhoto = true
                val compressed = try {
                    ImageUtils.compressUriToBase64(context, uri, ImagePreset.CHAT_PHOTO)
                } finally {
                    isCompressingPhoto = false
                }
                if (compressed != null) {
                    pendingImageBase64 = compressed
                } else {
                    onToast("Could not compress selected image")
                }
            }
        }
    }

    fun handlePickedFileUri(uri: Uri?) {
        if (uri == null) return
        scope.launch {
            isCompressingPhoto = true
            val result = try {
                FileAttachmentUtils.readAndValidateAttachment(context, uri)
            } finally {
                isCompressingPhoto = false
            }
            when (result) {
                is AttachmentReadResult.Ready -> {
                    val att = result.attachment
                    onSendFileMessage(
                        att.fileBase64,
                        att.fileName,
                        att.mimeType,
                        att.fileSize,
                        att.messageType,
                        inputText,
                        replyTarget?.id,
                        replyTarget?.text?.ifBlank { att.fileName }
                    )
                    inputText = ""
                    replyTarget = null
                    showEmojiDrawer = false
                }
                is AttachmentReadResult.TooLarge -> {
                    oversizedAttachment = Triple(uri, result.fileName, result.sizeBytes)
                    onToast("File too large (${FileAttachmentUtils.formatFileSize(result.sizeBytes)}). Inline cap is ${FileAttachmentUtils.formatFileSize(result.maxBytes.toLong())}.")
                }
                is AttachmentReadResult.Error -> {
                    onToast(result.message)
                }
            }
        }
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> handlePickedFileUri(uri) }

    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> handlePickedFileUri(uri) }

    val anyFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> handlePickedFileUri(uri) }

    var previousChatId by remember { mutableStateOf<String?>(null) }
    var previousNewestMessageId by remember { mutableStateOf<String?>(null) }
    var previousMessageCount by remember { mutableIntStateOf(0) }
    var previousPendingCount by remember { mutableIntStateOf(0) }
    var initialScrollDone by remember { mutableStateOf(false) }

    LaunchedEffect(
        chat.id,
        filteredMessages.size,
        filteredMessages.lastOrNull()?.id,
        chatPending.size,
        showSearchBar
    ) {
        val totalItems = filteredMessages.size + chatPending.size
        val newestId = filteredMessages.lastOrNull()?.id
        if (previousChatId != chat.id) {
            previousChatId = chat.id
            previousNewestMessageId = newestId
            previousMessageCount = filteredMessages.size
            previousPendingCount = chatPending.size
            initialScrollDone = false
        }
        if (totalItems == 0 || showSearchBar) {
            previousNewestMessageId = newestId
            previousMessageCount = filteredMessages.size
            previousPendingCount = chatPending.size
            return@LaunchedEffect
        }

        val expectedTotalItems = totalItems + if (canLoadMore || isLoadingMoreMessages) 1 else 0
        if (!initialScrollDone) {
            listState.scrollToItem((expectedTotalItems - 1).coerceAtLeast(0))
            initialScrollDone = true
        } else {
            val newestChanged = newestId != null && newestId != previousNewestMessageId
            val pendingAdded = chatPending.size > previousPendingCount
            val prependedCount = if (!newestChanged && filteredMessages.size > previousMessageCount) {
                filteredMessages.size - previousMessageCount
            } else {
                0
            }

            when {
                newestChanged || pendingAdded -> {
                    val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                    val nearBottom = expectedTotalItems <= 4 || lastVisible >= expectedTotalItems - 5
                    val latestIsMine = pendingAdded || filteredMessages.lastOrNull()?.senderId == currentUserId
                    if (nearBottom || latestIsMine) {
                        listState.animateScrollToItem((expectedTotalItems - 1).coerceAtLeast(0))
                    }
                }
                prependedCount > 0 -> {
                    val anchorIdx = (listState.firstVisibleItemIndex + prependedCount)
                        .coerceIn(0, (expectedTotalItems - 1).coerceAtLeast(0))
                    listState.scrollToItem(anchorIdx, listState.firstVisibleItemScrollOffset)
                }
            }
        }

        previousNewestMessageId = newestId
        previousMessageCount = filteredMessages.size
        previousPendingCount = chatPending.size
    }

    LaunchedEffect(targetJumpMessageId, filteredMessages) {
        val targetId = targetJumpMessageId?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        val idx = filteredMessages.indexOfFirst { it.id == targetId }
        if (idx >= 0) {
            val offset = if (canLoadMore || isLoadingMoreMessages) 1 else 0
            initialScrollDone = true
            listState.animateScrollToItem((idx + offset).coerceAtLeast(0))
            highlightedMessageId = targetId
            onTargetJumpMessageConsumed()
            delay(2_200L)
            if (highlightedMessageId == targetId) {
                highlightedMessageId = null
            }
        }
    }

    val shouldPrefetchOlder by remember(canLoadMore, isLoadingMoreMessages, initialScrollDone) {
        derivedStateOf {
            initialScrollDone &&
                canLoadMore &&
                !isLoadingMoreMessages &&
                filteredMessages.isNotEmpty() &&
                listState.firstVisibleItemIndex <= 1
        }
    }
    LaunchedEffect(shouldPrefetchOlder) {
        if (shouldPrefetchOlder) {
            onLoadMoreMessages()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 4.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("chat_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to chats")
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                if (chat.groupChat) showGroupInfoSheet = true
                                else peerProfile?.let(onOpenUserProfile)
                            }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PulseAvatar(
                            name = chatTitle,
                            colorSeed = if (chat.groupChat) chat.id else (peerId ?: chat.id),
                            avatarBase64 = if (chat.groupChat) chat.groupAvatarBase64 else (peerProfile?.avatarBase64 ?: ""),
                            size = 40.dp,
                            online = !ghostModeEnabled && !chat.groupChat && peerProfile != null && !peerProfile.ghostMode && peerProfile.online,
                            isGroup = chat.groupChat
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = chatTitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = "End-to-end encrypted",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(11.dp)
                                )
                                Text(
                                    text = headerSubtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (activeTypers.isNotEmpty() || (!ghostModeEnabled && !chat.groupChat && peerProfile?.ghostMode != true && peerProfile?.online == true)) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    fontWeight = if (activeTypers.isNotEmpty()) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    if (!chat.groupChat && peerId != null) {
                        val callTarget = peerProfile ?: PublicProfile(
                            userId = peerId,
                            displayName = chat.participantNames[peerId] ?: "Pulse User",
                            username = chat.participantHandles[peerId] ?: "user"
                        )
                        IconButton(
                            onClick = {
                                val audioOk = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                if (audioOk) {
                                    onStartCall(callTarget, false)
                                } else {
                                    pendingCallVideo = false
                                    callPermissionsLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                                }
                            },
                            modifier = Modifier.testTag("chat_voice_call_button")
                        ) {
                            Icon(Icons.Filled.Call, contentDescription = "Voice call")
                        }
                        IconButton(
                            onClick = {
                                val audioOk = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                val camOk = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                                if (audioOk && camOk) {
                                    onStartCall(callTarget, true)
                                } else {
                                    pendingCallVideo = true
                                    callPermissionsLauncher.launch(
                                        arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
                                    )
                                }
                            },
                            modifier = Modifier.testTag("chat_video_call_button")
                        ) {
                            Icon(Icons.Filled.Videocam, contentDescription = "Video call")
                        }
                    }
                    Box {
                        IconButton(
                            onClick = { showOverflowMenu = true },
                            modifier = Modifier.testTag("chat_overflow_menu_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = "More chat options"
                            )
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(if (showSearchBar) "Close search" else "Search messages") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (showSearchBar) Icons.Filled.Close else Icons.Filled.Search,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    showSearchBar = !showSearchBar
                                    if (!showSearchBar) searchQuery = ""
                                },
                                modifier = Modifier.testTag("chat_search_toggle_button")
                            )
                            DropdownMenuItem(
                                text = { Text("Chat wallpaper & theme") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Palette,
                                        contentDescription = null,
                                        tint = if (chatThemeConfig.accentIndex != 0 || chatThemeConfig.wallpaperIndex != 0 || chatThemeConfig.useCustomPhoto) {
                                            chatAccent
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    showThemeSheet = true
                                },
                                modifier = Modifier.testTag("chat_theme_button")
                            )
                            DropdownMenuItem(
                                text = { Text("Encryption details") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Lock,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    showE2eeInfoDialog = true
                                },
                                modifier = Modifier.testTag("chat_e2ee_badge")
                            )
                            DropdownMenuItem(
                                text = { Text("Disappearing messages") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Timer,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    showEphemeralTimerDialog = true
                                },
                                modifier = Modifier.testTag("chat_overflow_ephemeral_button")
                            )
                            DropdownMenuItem(
                                text = { Text(if (chat.groupChat) "Group info & media" else "Shared media") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Info,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    if (chat.groupChat) showGroupInfoSheet = true else showSharedMediaSheet = true
                                },
                                modifier = Modifier.testTag("group_info_button")
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Export chat history") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Description,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    val transcript = buildString {
                                        appendLine("=== PulseGram Chat Transcript ===")
                                        appendLine("Chat: $chatTitle")
                                        appendLine("Exported: ${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault()).format(java.util.Date())}")
                                        appendLine("=================================")
                                        appendLine()
                                        filteredMessages.forEach { msg ->
                                            val time = msg.createdAt?.toDate()?.let { java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(it) } ?: "00:00"
                                            val sender = msg.senderName.ifBlank { "User" }
                                            val content = when {
                                                msg.deleted -> "[Message unsent]"
                                                msg.messageType == "call" -> "[Call: ${msg.text}]"
                                                msg.audioBase64.isNotBlank() || msg.audioUrl.isNotBlank() -> "[Voice note (${msg.audioDurationSec}s)]"
                                                msg.imageBase64.isNotBlank() -> "[Photo attachment] ${msg.text}"
                                                else -> msg.text
                                            }
                                            append("[$time] $sender: $content\n")
                                        }
                                    }
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, "Chat Transcript - $chatTitle")
                                        putExtra(Intent.EXTRA_TEXT, transcript)
                                    }
                                    context.startActivity(Intent.createChooser(intent, "Export chat history as text"))
                                },
                                modifier = Modifier.testTag("export_chat_history_button")
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showE2eeInfoDialog = true }
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                            .testTag("chat_e2ee_privacy_strip")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "AES-256-GCM encrypted",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (ghostModeEnabled) {
                            Spacer(modifier = Modifier.width(6.dp))
                            GhostIcon(
                                tint = PulseViolet,
                                modifier = Modifier.size(14.dp),
                                contentDescription = "Ghost Mode active"
                            )
                        }
                    }
                    val ephemeralOption = EphemeralTimerOption.fromSeconds(chat.ephemeralTtlSec)
                    val ephemeralActive = chat.ephemeralTtlSec > 0L
                    Surface(
                        shape = CircleShape,
                        color = if (ephemeralActive) chatAccent.copy(alpha = 0.16f)
                        else MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(
                            0.8.dp,
                            if (ephemeralActive) chatAccent.copy(alpha = 0.55f)
                            else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .clickable { showEphemeralTimerDialog = true }
                            .testTag("chat_ephemeral_timer_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Timer,
                                contentDescription = "Disappearing messages timer",
                                tint = if (ephemeralActive) chatAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (ephemeralActive) "Disappear: ${ephemeralOption.shortLabel}" else "Timer: Off",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (ephemeralActive) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (ephemeralActive) chatAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
                AnimatedVisibility(visible = showSearchBar) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search messages in this chat...") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .testTag("chat_search_input")
                    )
                }
            }
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

                AnimatedVisibility(visible = replyTarget != null) {
                    replyTarget?.let { target ->
                        val targetSender = if (target.senderId == currentUserId) {
                            "yourself"
                        } else {
                            directoryById[target.senderId]?.displayName ?: target.senderName.ifBlank { chatTitle }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(30.dp)
                                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp))
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Replying to $targetSender",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = target.text.ifBlank { "Photo" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { replyTarget = null }) {
                                Icon(Icons.Filled.Close, contentDescription = "Cancel reply")
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = isCompressingPhoto) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Compressing photo for fast chat delivery...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                AnimatedVisibility(visible = pendingImageBase64 != null && !isCompressingPhoto) {
                    pendingImageBase64?.let { b64 ->
                        val estimatedKb = remember(b64) {
                            ((b64.length * 3L) / 4L / 1024L).coerceAtLeast(1L)
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(68.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { previewPendingPhoto = true }
                                        .testTag("pending_photo_preview")
                                ) {
                                    PulseMediaImage(
                                        imageBase64 = b64,
                                        contentDescription = "Preview selected photo attachment",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Photo ready to send",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "${estimatedKb} KB • Compressed under 350 KB • Tap to preview",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { pendingImageBase64 = null },
                                    modifier = Modifier.testTag("remove_pending_photo_button")
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "Remove photo")
                                }
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = showEmojiDrawer) {
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceContainer),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(COMPOSER_EMOJIS) { emoji ->
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clickable {
                                        inputText += emoji
                                        onTextChanged(inputText)
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(text = emoji, fontSize = 22.sp)
                                }
                            }
                        }
                    }
                }

                if (recordingState.isRecording) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onCancelVoiceRecording,
                            modifier = Modifier.testTag("voice_cancel_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "Discard voice note",
                                tint = PulseCoral
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = PulseCoral.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, PulseCoral.copy(alpha = 0.45f)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.GraphicEq,
                                    contentDescription = null,
                                    tint = PulseCoral,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = String.format(
                                        Locale.getDefault(),
                                        "%02d:%02d",
                                        recordingState.elapsedSec / 60,
                                        recordingState.elapsedSec % 60
                                    ),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = PulseCoral,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.testTag("recording_e2ee_badge")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Lock,
                                        contentDescription = "AES-256-GCM encrypted voice recording",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = "E2EE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Spacer(modifier = Modifier.weight(1f))
                                val recFilter = playbackState.voiceFilter
                                Surface(
                                    shape = CircleShape,
                                    color = if (recFilter != "Normal") PulseCoral.copy(alpha = 0.28f)
                                    else MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                                    border = BorderStroke(
                                        0.8.dp,
                                        if (recFilter != "Normal") PulseCoral.copy(alpha = 0.6f)
                                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                    ),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(CircleShape)
                                        .clickable { onCycleVoiceFilter() }
                                        .testTag("recording_voice_filter_chip")
                                ) {
                                    Text(
                                        text = when (recFilter) {
                                            "Robot" -> "🤖 Robot"
                                            "Chipmunk" -> "🐿️ High"
                                            "Monster" -> "👾 Deep"
                                            else -> "🎙️ Normal"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = PulseCoral,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable {
                                    onStopAndSendVoiceNote(
                                        replyTarget?.id,
                                        replyTarget?.text?.ifBlank { "Photo" }
                                    )
                                    replyTarget = null
                                }
                                .testTag("voice_send_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = "Send voice note",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { showEmojiDrawer = !showEmojiDrawer }) {
                            Icon(
                                imageVector = Icons.Filled.EmojiEmotions,
                                contentDescription = "Toggle emoji picker",
                                tint = if (showEmojiDrawer) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { showAttachmentSheet = true },
                            modifier = Modifier.testTag("chat_attach_photo_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AttachFile,
                                contentDescription = "Attach photo, video, document, or file",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedTextField(
                            value = inputText,
                            onValueChange = { next ->
                                if (next.length <= 1400) {
                                    inputText = next
                                    onTextChanged(next)
                                } else {
                                    val clipped = next.take(1400)
                                    inputText = clipped
                                    onTextChanged(clipped)
                                }
                            },
                            placeholder = {
                                Text(if (pendingImageBase64 != null) "Add a caption..." else "Encrypted message...")
                            },
                            supportingText = if (inputText.length >= 1200) {
                                {
                                    Text(
                                        text = "${inputText.length}/1400 E2EE limit",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (inputText.length >= 1380) MaterialTheme.colorScheme.error
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            } else null,
                            maxLines = 4,
                            shape = RoundedCornerShape(24.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                                unfocusedBorderColor = Color.Transparent
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("chat_message_input")
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        val canSend = inputText.isNotBlank() || pendingImageBase64 != null
                        if (canSend) {
                            Surface(
                                shape = CircleShape,
                                color = chatAccent,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        val now = android.os.SystemClock.elapsedRealtime()
                                        val textSnap = inputText
                                        val imageSnap = pendingImageBase64
                                        val replyIdSnap = replyTarget?.id
                                        val replyPreviewSnap = replyTarget?.text?.ifBlank { "Photo" }
                                        val fingerprint = "${chat.id}|${textSnap.trim()}|${imageSnap?.hashCode() ?: 0}"
                                        if (now - lastSendClickMs < 400L && fingerprint == lastSendFingerprint) {
                                            return@clickable
                                        }
                                        lastSendClickMs = now
                                        lastSendFingerprint = fingerprint
                                        inputText = ""
                                        pendingImageBase64 = null
                                        replyTarget = null
                                        showEmojiDrawer = false
                                        onSendMessage(
                                            textSnap,
                                            imageSnap,
                                            replyIdSnap,
                                            replyPreviewSnap
                                        )
                                    }
                                    .testTag("chat_send_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Send,
                                        contentDescription = "Send message",
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        } else {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        val micOk = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.RECORD_AUDIO
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (micOk) {
                                            onStartVoiceRecording(
                                                replyTarget?.id,
                                                replyTarget?.text?.ifBlank { "Photo" }
                                            )
                                        } else {
                                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    }
                                    .testTag("chat_record_voice_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.Mic,
                                        contentDescription = "Record voice note",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            ChatWallpaperBackground(
                chatId = chat.id,
                config = chatThemeConfig,
                isDark = isDarkTheme,
                photoRevision = wallpaperPhotoRevision,
                modifier = Modifier.fillMaxSize()
            )
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (canLoadMore || isLoadingMoreMessages) {
                    item(key = "load_earlier_btn") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isLoadingMoreMessages) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .padding(vertical = 10.dp)
                                        .testTag("chat_loading_more_indicator")
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = chatAccent
                                    )
                                    Text(
                                        text = "Loading earlier messages...",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            } else {
                                OutlinedButton(
                                    onClick = onLoadMoreMessages,
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("load_earlier_messages_button")
                                ) {
                                    Text("Load earlier messages", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }

                if (filteredMessages.isEmpty() && chatPending.isEmpty()) {
                    item(key = "empty_thread") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp, horizontal = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = when {
                                    searchQuery.isNotBlank() -> "No messages match \"$searchQuery\""
                                    chat.groupChat -> "Welcome to $chatTitle"
                                    else -> "Say hello to $chatTitle"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (searchQuery.isNotBlank()) "Try a different keyword or clear the search."
                                else "Messages sync in real time with Firebase Firestore.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    items(filteredMessages, key = { it.id }) { msg ->
                        val senderProfile = directoryById[msg.senderId]
                        val senderDisplayName = senderProfile?.displayName?.ifBlank { msg.senderName } ?: msg.senderName
                        if (msg.messageType == "call") {
                            CallEventBubble(
                                message = msg,
                                isMe = msg.senderId == currentUserId,
                                canCallBack = !chat.groupChat && peerId != null,
                                onCallBack = { isVideo ->
                                    val required = if (isVideo) {
                                        arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
                                    } else {
                                        arrayOf(Manifest.permission.RECORD_AUDIO)
                                    }
                                    val allGranted = required.all {
                                        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
                                    }
                                    if (allGranted) {
                                        val target = peerProfile ?: peerId?.let {
                                            PublicProfile(
                                                userId = it,
                                                displayName = chat.participantNames[it] ?: "Pulse User",
                                                username = chat.participantHandles[it] ?: "user"
                                            )
                                        }
                                        if (target != null) {
                                            onStartCall(target, isVideo)
                                        }
                                    } else {
                                        pendingCallVideo = isVideo
                                        callPermissionsLauncher.launch(required)
                                    }
                                }
                            )
                        } else {
                            MessageBubble(
                                message = msg,
                                isMe = msg.senderId == currentUserId,
                                isGroup = chat.groupChat,
                                isStarred = currentUserId in msg.starredBy,
                                nowMs = nowMs,
                                senderDisplayName = senderDisplayName,
                                senderAvatarBase64 = senderProfile?.avatarBase64 ?: "",
                                forceSentOnly = ghostModeEnabled,
                                isLastOutgoing = msg.id == lastOutgoingMessageId && chatPending.isEmpty(),
                                isSearchHighlighted = msg.id == highlightedMessageId,
                                outgoingBubbleColor = customOutgoingBubble,
                                accentColor = chatAccent,
                                playbackState = playbackState,
                                onToggleVoicePlayback = { onToggleVoicePlayback(msg) },
                                onCycleVoiceSpeed = onCycleVoiceSpeed,
                                onCycleVoiceFilter = onCycleVoiceFilter,
                                onLongOrTapActions = { selectedMessageForActions = msg },
                                onImageClick = { lightboxMessage = msg },
                                onFileClick = {
                                    FileAttachmentUtils.openOrShareFileMessage(context, msg)
                                        .onFailure { onToast(it.localizedMessage ?: "Unable to open attachment") }
                                },
                                onSenderAvatarClick = {
                                    if (msg.senderId != currentUserId) {
                                        senderProfile?.let(onOpenUserProfile)
                                    }
                                }
                            )
                        }
                    }

                    if (searchQuery.isBlank()) {
                        items(chatPending, key = { it.localId }) { pending ->
                            PendingMessageBubble(
                                pending = pending,
                                outgoingBubbleColor = customOutgoingBubble,
                                onRetry = { onRetryPendingMessage(pending) },
                                onDiscard = { onDismissPendingMessage(pending.localId) }
                            )
                        }
                    }
                }

                if (activeTypers.isNotEmpty()) {
                    item(key = "typing_bubble") {
                        val label = if (activeTypers.size == 1) {
                            val name = directoryById[activeTypers.first()]?.displayName
                                ?: chat.participantNames[activeTypers.first()]
                                ?: "Someone"
                            "${name.substringBefore(" ")} is typing..."
                        } else {
                            "${activeTypers.size} people are typing..."
                        }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = LocalPulseColors.current.incomingBubble,
                            modifier = Modifier.padding(vertical = 2.dp)
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontStyle = FontStyle.Italic,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            if (showJumpToBottom) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shadowElevation = 4.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 14.dp, bottom = 12.dp)
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable {
                            scope.launch {
                                val target = (filteredMessages.size + chatPending.size - 1).coerceAtLeast(0)
                                listState.animateScrollToItem(target)
                            }
                        }
                        .testTag("jump_to_bottom_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowDown,
                            contentDescription = "Jump to latest message",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }

    selectedMessageForActions?.let { msg ->
        val myReaction = msg.reactions[currentUserId] ?: ""
        ModalBottomSheet(
            onDismissRequest = { selectedMessageForActions = null },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    QUICK_REACTIONS.forEach { emoji ->
                        val selected = myReaction == emoji
                        Surface(
                            shape = CircleShape,
                            color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                            else MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .size(48.dp)
                                .clickable {
                                    onToggleReaction(msg, emoji)
                                    selectedMessageForActions = null
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(text = emoji, fontSize = 22.sp)
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                ListItem(
                    headlineContent = { Text("Reply") },
                    leadingContent = { Icon(Icons.AutoMirrored.Filled.Reply, contentDescription = null) },
                    modifier = Modifier.clickable {
                        replyTarget = msg
                        selectedMessageForActions = null
                    }
                )
                if (!msg.deleted) {
                    val isStarred = currentUserId in msg.starredBy
                    ListItem(
                        headlineContent = { Text(if (isStarred) "Unstar message" else "Star message") },
                        leadingContent = {
                            Icon(
                                imageVector = if (isStarred) Icons.Filled.Star else Icons.Filled.StarBorder,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        },
                        modifier = Modifier
                            .clickable {
                                onToggleStarMessage(msg)
                                selectedMessageForActions = null
                            }
                            .testTag("star_message_action")
                    )
                    ListItem(
                        headlineContent = { Text("Forward") },
                        leadingContent = { Icon(Icons.AutoMirrored.Filled.Forward, contentDescription = null) },
                        modifier = Modifier
                            .clickable {
                                forwardTarget = msg
                                selectedMessageForActions = null
                            }
                            .testTag("forward_message_action")
                    )
                }
                if (msg.text.isNotBlank() && !msg.deleted) {
                    ListItem(
                        headlineContent = { Text("Copy text") },
                        leadingContent = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                        modifier = Modifier.clickable {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("PulseGram Message", msg.text))
                            onToast("Copied to clipboard")
                            selectedMessageForActions = null
                        }
                    )
                }
                if (msg.senderId == currentUserId && !msg.deleted) {
                    ListItem(
                        headlineContent = {
                            Text("Unsend message", color = MaterialTheme.colorScheme.error)
                        },
                        leadingContent = {
                            Icon(
                                Icons.Filled.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                        },
                        modifier = Modifier.clickable {
                            onDeleteMessage(msg.id)
                            selectedMessageForActions = null
                        }
                    )
                }
                if (!ghostModeEnabled && msg.seenBy.isNotEmpty() && !msg.deleted) {
                    val readerEntries = msg.seenBy.entries
                        .filter { it.key != currentUserId }
                        .sortedByDescending { it.value }
                    if (readerEntries.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DoneAll,
                                contentDescription = null,
                                tint = LocalPulseColors.current.seenBlue,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Read receipts (${readerEntries.size})",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        readerEntries.forEach { (uid, readAtMs) ->
                            val readerProfile = directoryById[uid]
                            val readerName = readerProfile?.displayName?.ifBlank { null }
                                ?: chat.participantNames[uid]
                                ?: "Member"
                            val readTimeLabel = remember(readAtMs) {
                                formatTimeHHMM(com.google.firebase.Timestamp(java.util.Date(readAtMs)))
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PulseAvatar(
                                    name = readerName,
                                    colorSeed = uid,
                                    avatarBase64 = readerProfile?.avatarBase64.orEmpty(),
                                    size = 32.dp
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = readerName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = readTimeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    forwardTarget?.let { msgToForward ->
        ForwardMessageSheet(
            message = msgToForward,
            currentChatId = chat.id,
            allChats = allChats,
            directoryById = directoryById,
            currentUserId = currentUserId,
            onDismiss = { forwardTarget = null },
            onConfirmForward = { targetChats, onComplete ->
                onForwardMessage(msgToForward, targetChats, onComplete)
            }
        )
    }

    if (showGroupInfoSheet && chat.groupChat) {
        GroupManagementSheet(
            chat = chat,
            directory = directory,
            directoryById = directoryById,
            currentUserId = currentUserId,
            sharedMediaCount = sharedMedia.size,
            onOpenSharedMedia = {
                showGroupInfoSheet = false
                showSharedMediaSheet = true
            },
            onOpenMemberProfile = { profile ->
                showGroupInfoSheet = false
                onOpenUserProfile(profile)
            },
            onDismiss = { showGroupInfoSheet = false },
            onRenameGroup = { newName, onDone -> onRenameGroup(newName, onDone) },
            onAddMembers = { members, onDone -> onAddGroupMembers(members, onDone) },
            onRemoveMember = { memberId -> onRemoveGroupMember(memberId) },
            onLeaveGroup = {
                showGroupInfoSheet = false
                onLeaveGroup()
            }
        )
    }

    if (showThemeSheet) {
        ChatThemeSheet(
            chatId = chat.id,
            chatTitle = chatTitle,
            currentConfig = chatThemeConfig,
            isDark = isDarkTheme,
            onDismiss = { showThemeSheet = false },
            onApplyTheme = { cfg, bumpPhoto ->
                onUpdateChatTheme(cfg)
                if (bumpPhoto) wallpaperPhotoRevision++
            },
            onToast = onToast
        )
    }

    if (showSharedMediaSheet) {
        SharedMediaBottomSheet(
            title = chatTitle,
            mediaMessages = sharedMedia,
            playbackState = playbackState,
            onToggleVoicePlayback = onToggleVoicePlayback,
            onCycleVoiceSpeed = onCycleVoiceSpeed,
            onCycleVoiceFilter = onCycleVoiceFilter,
            onImageClick = { msg ->
                showSharedMediaSheet = false
                lightboxMessage = msg
            },
            onDismiss = { showSharedMediaSheet = false }
        )
    }

    lightboxMessage?.let { msg ->
        FullScreenImageLightbox(
            imageBase64 = msg.imageBase64,
            caption = msg.text,
            onDismiss = { lightboxMessage = null }
        )
    }

    if (previewPendingPhoto && pendingImageBase64 != null) {
        FullScreenImageLightbox(
            imageBase64 = pendingImageBase64.orEmpty(),
            caption = inputText.ifBlank { "Photo preview (compressed)" },
            onDismiss = { previewPendingPhoto = false }
        )
    }

    if (showAttachmentSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAttachmentSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "Share Attachment",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Inline photos auto-compress. Videos, docs, files & APKs must stay under ${FileAttachmentUtils.formatFileSize(MediaBudget.MAX_FILE_RAW_BYTES.toLong())} (350 KB Firestore cap).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp, bottom = 10.dp)
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                ListItem(
                    headlineContent = { Text("Photo") },
                    supportingContent = { Text("Auto-compressed image from gallery") },
                    leadingContent = { Icon(Icons.Filled.Image, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                    modifier = Modifier
                        .clickable {
                            showAttachmentSheet = false
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                        .testTag("attach_option_photo")
                )
                ListItem(
                    headlineContent = { Text("Video") },
                    supportingContent = { Text("Short clip under 180 KB inline") },
                    leadingContent = { Icon(Icons.Filled.Videocam, contentDescription = null, tint = MaterialTheme.colorScheme.secondary) },
                    modifier = Modifier
                        .clickable {
                            showAttachmentSheet = false
                            videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                        }
                        .testTag("attach_option_video")
                )
                ListItem(
                    headlineContent = { Text("Document") },
                    supportingContent = { Text("PDF, Word, TXT, CSV, spreadsheets & slides") },
                    leadingContent = { Icon(Icons.Filled.Description, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary) },
                    modifier = Modifier
                        .clickable {
                            showAttachmentSheet = false
                            documentPicker.launch(
                                arrayOf(
                                    "application/pdf",
                                    "text/*",
                                    "application/msword",
                                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                    "application/vnd.ms-excel",
                                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                    "application/vnd.ms-powerpoint",
                                    "application/vnd.openxmlformats-officedocument.presentationml.presentation"
                                )
                            )
                        }
                        .testTag("attach_option_document")
                )
                ListItem(
                    headlineContent = { Text("File / APK") },
                    supportingContent = { Text("Any file type including .apk packages") },
                    leadingContent = { Icon(Icons.Filled.Android, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                    modifier = Modifier
                        .clickable {
                            showAttachmentSheet = false
                            anyFilePicker.launch(arrayOf("*/*"))
                        }
                        .testTag("attach_option_file_apk")
                )
                Spacer(modifier = Modifier.height(18.dp))
            }
        }
    }

    oversizedAttachment?.let { (uri, fileName, sizeBytes) ->
        AlertDialog(
            onDismissRequest = { oversizedAttachment = null },
            title = { Text("File Exceeds Inline Limit") },
            text = {
                Text(
                    "\"$fileName\" (${FileAttachmentUtils.formatFileSize(sizeBytes)}) exceeds PulseGram's ${FileAttachmentUtils.formatFileSize(MediaBudget.MAX_FILE_RAW_BYTES.toLong())} inline attachment cap (to keep Firestore documents strictly under 350 KB).\n\nYou can share this file directly via another app instead."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        oversizedAttachment = null
                        FileAttachmentUtils.shareExternalUri(context, uri, fileName)
                    }
                ) {
                    Text("Share Externally")
                }
            },
            dismissButton = {
                TextButton(onClick = { oversizedAttachment = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showE2eeInfoDialog) {
        val safetyCode = remember(chat.id, currentUserId) {
            PulseE2eeCrypto.computeChatVerificationCode(context, currentUserId, chat.id)
        }
        AlertDialog(
            onDismissRequest = { showE2eeInfoDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text("End-to-End Encrypted") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Messages, reply previews, photos, voice notes, and shared files in this chat are sealed with AES-256-GCM authenticated encryption and per-message HKDF-SHA256 derived keys.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "Verification Safety Number",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = safetyCode,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Cipher: AES-256-GCM • Key Exchange: ECDH P-256 / HKDF-SHA256",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showE2eeInfoDialog = false },
                    modifier = Modifier.testTag("e2ee_dialog_close_button")
                ) {
                    Text("Got it")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showE2eeInfoDialog = false
                        showEphemeralTimerDialog = true
                    },
                    modifier = Modifier.testTag("e2ee_open_ephemeral_button")
                ) {
                    Text("Disappearing Timer")
                }
            }
        )
    }

    if (showEphemeralTimerDialog) {
        AlertDialog(
            onDismissRequest = { showEphemeralTimerDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Filled.Timer,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text("Disappearing Messages") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "New encrypted text, photos, voice notes, and files sent in this chat will automatically expire and delete after the chosen timer.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    EphemeralTimerOption.entries.forEach { option ->
                        val selected = chat.ephemeralTtlSec == option.seconds
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                            else MaterialTheme.colorScheme.surfaceContainer,
                            border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                            else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    onSetEphemeralTimer(option.seconds)
                                    showEphemeralTimerDialog = false
                                }
                                .testTag("ephemeral_option_${option.seconds}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = option.displayLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface
                                )
                                if (selected) {
                                    Text(
                                        text = "Active",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showEphemeralTimerDialog = false },
                    modifier = Modifier.testTag("ephemeral_dialog_close_button")
                ) {
                    Text("Close")
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GroupManagementSheet(
    chat: ChatThread,
    directory: List<PublicProfile>,
    directoryById: Map<String, PublicProfile>,
    currentUserId: String,
    sharedMediaCount: Int,
    onOpenSharedMedia: () -> Unit,
    onOpenMemberProfile: (PublicProfile) -> Unit,
    onDismiss: () -> Unit,
    onRenameGroup: (String, () -> Unit) -> Unit,
    onAddMembers: (List<PublicProfile>, () -> Unit) -> Unit,
    onRemoveMember: (String) -> Unit,
    onLeaveGroup: () -> Unit
) {
    val isAdmin = currentUserId in chat.adminIds
    var isEditingName by remember { mutableStateOf(false) }
    var draftName by remember(chat.groupName) { mutableStateOf(chat.groupName) }
    var isAddingMembers by remember { mutableStateOf(false) }
    val selectedNewIds = remember { mutableStateListOf<String>() }

    val nonMembers = remember(directory, chat.participantIds) {
        directory.filter { it.userId !in chat.participantIds }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(horizontal = 18.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PulseAvatar(
                    name = chat.groupName.ifBlank { "Group" },
                    colorSeed = chat.id,
                    avatarBase64 = chat.groupAvatarBase64,
                    size = 52.dp,
                    isGroup = true
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = chat.groupName.ifBlank { "Group Chat" },
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${chat.participantIds.size} members",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (isAdmin) {
                    IconButton(onClick = { isEditingName = !isEditingName }) {
                        Icon(Icons.Filled.Edit, contentDescription = "Rename group")
                    }
                }
            }

            if (isAdmin && isEditingName) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = draftName,
                        onValueChange = { draftName = it },
                        label = { Text("New Group Name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            onRenameGroup(draftName) { isEditingName = false }
                        },
                        enabled = draftName.isNotBlank()
                    ) {
                        Text("Save")
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
            Spacer(modifier = Modifier.height(10.dp))

            if (isAdmin && isAddingMembers) {
                Text(
                    text = "Add Members",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))
                if (nonMembers.isEmpty()) {
                    Text(
                        text = "Everyone in the directory is already in this group.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    LazyColumn(modifier = Modifier.height(200.dp)) {
                        items(nonMembers, key = { it.userId }) { user ->
                            val checked = user.userId in selectedNewIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (checked) selectedNewIds.remove(user.userId)
                                        else selectedNewIds.add(user.userId)
                                    }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { c ->
                                        if (c && !checked) selectedNewIds.add(user.userId)
                                        else if (!c) selectedNewIds.remove(user.userId)
                                    }
                                )
                                PulseAvatar(
                                    name = user.displayName,
                                    colorSeed = user.userId,
                                    avatarBase64 = user.avatarBase64,
                                    size = 38.dp
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "${user.displayName} (@${user.username})",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            selectedNewIds.clear()
                            isAddingMembers = false
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            val toAdd = nonMembers.filter { it.userId in selectedNewIds }
                            onAddMembers(toAdd) {
                                selectedNewIds.clear()
                                isAddingMembers = false
                            }
                        },
                        enabled = selectedNewIds.isNotEmpty(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Add (${selectedNewIds.size})")
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Members",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (isAdmin) {
                        OutlinedButton(onClick = { isAddingMembers = true }) {
                            Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Add")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                LazyColumn(modifier = Modifier.height(220.dp)) {
                    items(chat.participantIds, key = { it }) { memberId ->
                        val profile = directoryById[memberId]
                        val name = profile?.displayName ?: chat.participantNames[memberId] ?: "Pulse User"
                        val handle = profile?.username ?: chat.participantHandles[memberId] ?: ""
                        val isMemberAdmin = memberId in chat.adminIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = profile != null && memberId != currentUserId) {
                                    profile?.let(onOpenMemberProfile)
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PulseAvatar(
                                name = name,
                                colorSeed = memberId,
                                avatarBase64 = profile?.avatarBase64 ?: "",
                                size = 40.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (memberId == currentUserId) "$name (You)" else name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (handle.isNotBlank()) {
                                    Text(
                                        text = "@$handle",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (isMemberAdmin) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = "Admin",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            if (isAdmin && memberId != currentUserId) {
                                IconButton(onClick = { onRemoveMember(memberId) }) {
                                    Icon(
                                        Icons.Filled.PersonRemove,
                                        contentDescription = "Remove $name",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = onOpenSharedMedia,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Shared Media & Voice Notes ($sharedMediaCount)")
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = onLeaveGroup,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("leave_group_button")
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ExitToApp,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Leave Group", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun CallEventBubble(
    message: ChatMessage,
    isMe: Boolean,
    canCallBack: Boolean,
    onCallBack: (isVideo: Boolean) -> Unit
) {
    val isVideo = message.callType == "video"
    val isAlert = message.callStatus in setOf("missed", "declined", "failed")
    val accentColor = if (isAlert) PulseCoral else MaterialTheme.colorScheme.primary
    val title = when (message.callStatus) {
        "missed" -> if (isMe) {
            if (isVideo) "No answer • Video call" else "No answer • Voice call"
        } else {
            if (isVideo) "Missed video call" else "Missed voice call"
        }
        "declined" -> if (isVideo) "Declined video call" else "Declined voice call"
        "failed" -> if (isVideo) "Call failed • Video" else "Call failed • Voice"
        else -> if (isVideo) "Video call" else "Voice call"
    }
    val iconVector = when {
        message.callStatus == "missed" && isMe -> Icons.AutoMirrored.Filled.CallMissedOutgoing
        message.callStatus == "missed" -> Icons.AutoMirrored.Filled.CallMissed
        isVideo && isAlert -> Icons.Filled.VideocamOff
        isVideo -> Icons.Filled.Videocam
        isAlert -> Icons.Filled.ErrorOutline
        else -> Icons.Filled.Call
    }

    val density = LocalDensity.current
    val initialOffsetPx = remember(isMe) {
        with(density) { if (isMe) 36.dp.toPx() else (-36).dp.toPx() }
    }
    val slideAnim = remember { Animatable(initialOffsetPx) }
    val alphaAnim = remember { Animatable(0f) }

    LaunchedEffect(message.id) {
        launch {
            slideAnim.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
        launch {
            alphaAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
            )
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .graphicsLayer {
                translationX = slideAnim.value
                alpha = alphaAnim.value
            },
        horizontalArrangement = if (isMe) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (isAlert) accentColor.copy(alpha = 0.12f)
            else MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(
                width = 0.8.dp,
                color = if (isAlert) accentColor.copy(alpha = 0.45f)
                else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
            ),
            modifier = Modifier
                .widthIn(max = 285.dp)
                .testTag("call_event_bubble_${message.id}")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = accentColor.copy(alpha = 0.18f),
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = iconVector,
                            contentDescription = title,
                            tint = accentColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f, fill = false)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isAlert) accentColor else MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = formatTimeHHMM(message.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (canCallBack) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable { onCallBack(isVideo) }
                            .testTag("call_back_button_${message.id}")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isVideo) Icons.Filled.Videocam else Icons.Filled.Call,
                                contentDescription = if (isVideo) "Call back with video" else "Call back",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun MessageBubble(
    message: ChatMessage,
    isMe: Boolean,
    isGroup: Boolean,
    isStarred: Boolean = false,
    nowMs: Long = System.currentTimeMillis(),
    senderDisplayName: String,
    senderAvatarBase64: String,
    forceSentOnly: Boolean,
    isLastOutgoing: Boolean = false,
    isSearchHighlighted: Boolean = false,
    outgoingBubbleColor: Color? = null,
    accentColor: Color? = null,
    playbackState: VoicePlaybackState,
    onToggleVoicePlayback: () -> Unit,
    onCycleVoiceSpeed: () -> Unit = {},
    onCycleVoiceFilter: () -> Unit = {},
    onLongOrTapActions: () -> Unit,
    onImageClick: () -> Unit,
    onFileClick: () -> Unit = {},
    onSenderAvatarClick: () -> Unit = {}
) {
    val pulseColors = LocalPulseColors.current
    val bubbleColor = if (isMe) (outgoingBubbleColor ?: pulseColors.outgoingBubble) else pulseColors.incomingBubble
    val resolvedAccent = accentColor ?: MaterialTheme.colorScheme.primary
    val hasMedia = !message.deleted && message.imageBase64.isNotBlank()
    val hasAudio = !message.deleted && (message.audioBase64.isNotBlank() || message.audioUrl.isNotBlank())
    val hasFile = !message.deleted && message.fileBase64.isNotBlank()

    val density = LocalDensity.current
    val initialOffsetPx = remember(isMe) {
        with(density) { if (isMe) 52.dp.toPx() else (-52).dp.toPx() }
    }
    val slideAnim = remember { Animatable(initialOffsetPx) }
    val alphaAnim = remember { Animatable(0f) }

    LaunchedEffect(message.id) {
        launch {
            slideAnim.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
        launch {
            alphaAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
            )
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                translationX = slideAnim.value
                alpha = alphaAnim.value
            },
        horizontalArrangement = if (isMe) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom
    ) {
        if (!isMe && isGroup) {
            PulseAvatar(
                name = senderDisplayName,
                colorSeed = message.senderId,
                avatarBase64 = senderAvatarBase64,
                size = 28.dp,
                modifier = Modifier
                    .padding(end = 6.dp, bottom = 2.dp)
                    .clickable { onSenderAvatarClick() }
            )
        }

        Column(
            horizontalAlignment = if (isMe) Alignment.End else Alignment.Start
        ) {
            Surface(
                shape = RoundedCornerShape(
                    topStart = 18.dp,
                    topEnd = 18.dp,
                    bottomStart = if (isMe) 18.dp else 4.dp,
                    bottomEnd = if (isMe) 4.dp else 18.dp
                ),
                color = bubbleColor,
                border = if (isSearchHighlighted) {
                    BorderStroke(2.dp, resolvedAccent)
                } else {
                    BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                },
                modifier = Modifier
                    .widthIn(max = 285.dp)
                    .combinedClickable(
                        onClick = { onLongOrTapActions() },
                        onLongClick = { onLongOrTapActions() }
                    )
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    if (!isMe && isGroup) {
                        Text(
                            text = senderDisplayName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(bottom = 3.dp)
                        )
                    }
                    if (message.forwarded && !message.deleted) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(bottom = 3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Forward,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Forwarded",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontStyle = FontStyle.Italic
                            )
                        }
                    }
                    if (message.statusReplyRef.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.background.copy(alpha = 0.28f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp)
                        ) {
                            Text(
                                text = message.statusReplyRef,
                                style = MaterialTheme.typography.labelSmall,
                                color = resolvedAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                        }
                    }
                    if (message.replyPreview.isNotBlank()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.background.copy(alpha = 0.25f))
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(20.dp)
                                    .background(resolvedAccent)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = message.replyPreview,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (hasMedia) {
                        PulseMediaImage(
                            imageBase64 = message.imageBase64,
                            contentDescription = "Shared photo in chat",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onImageClick() }
                        )
                        if (message.text.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                    }
                    if (hasFile) {
                        val fileTypeIcon = when (message.messageType) {
                            "video" -> Icons.Filled.Videocam
                            "apk" -> Icons.Filled.Android
                            "document" -> Icons.Filled.Description
                            else -> Icons.Filled.InsertDriveFile
                        }
                        val typeBadge = when (message.messageType) {
                            "video" -> "VIDEO"
                            "apk" -> "APK"
                            "document" -> "DOC"
                            else -> "FILE"
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.background.copy(alpha = 0.28f),
                            border = BorderStroke(1.dp, resolvedAccent.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(min = 210.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onFileClick() }
                                .testTag("file_attachment_${message.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = resolvedAccent.copy(alpha = 0.2f),
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = fileTypeIcon,
                                            contentDescription = typeBadge,
                                            tint = resolvedAccent,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = message.fileName.ifBlank { "Attachment" },
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "$typeBadge • ${FileAttachmentUtils.formatFileSize(message.fileSize)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.Filled.OpenInNew,
                                    contentDescription = "Open or share attachment",
                                    tint = resolvedAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        if (message.text.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                    }
                    if (hasAudio) {
                        val isThisActive = playbackState.activeMessageId == message.id
                        val isPlaying = isThisActive && playbackState.isPlaying
                        val progress = if (isThisActive) playbackState.progressFraction else 0f
                        val displaySec = if (isThisActive && playbackState.currentSec > 0) {
                            playbackState.currentSec
                        } else {
                            message.audioDurationSec.toInt().coerceAtLeast(1)
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .widthIn(min = 210.dp, max = 280.dp)
                                .padding(vertical = 2.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = resolvedAccent,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable { onToggleVoicePlayback() }
                                    .testTag("voice_play_button_${message.id}")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                        contentDescription = if (isPlaying) "Pause voice note" else "Play voice note",
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                LinearProgressIndicator(
                                    progress = { progress },
                                    color = resolvedAccent,
                                    trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(CircleShape)
                                )
                                Spacer(modifier = Modifier.height(5.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Lock,
                                            contentDescription = "Encrypted voice note",
                                            tint = resolvedAccent,
                                            modifier = Modifier
                                                .size(11.dp)
                                                .testTag("voice_e2ee_badge_${message.id}")
                                        )
                                        Text(
                                            text = String.format(Locale.getDefault(), "%d:%02d", displaySec / 60, displaySec % 60),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        val filterName = playbackState.voiceFilter
                                        val isFiltered = filterName != "Normal"
                                        val filterIcon = when (filterName) {
                                            "Robot" -> "🤖"
                                            "Chipmunk" -> "🐿️"
                                            "Monster" -> "👾"
                                            else -> "🎙️"
                                        }
                                        Surface(
                                            shape = CircleShape,
                                            color = if (isFiltered) resolvedAccent.copy(alpha = 0.22f)
                                            else MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                                            border = BorderStroke(
                                                0.8.dp,
                                                if (isFiltered) resolvedAccent.copy(alpha = 0.6f)
                                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                            ),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .clip(CircleShape)
                                                .semantics {
                                                    contentDescription = "Voice filter $filterName. Tap to change"
                                                }
                                                .clickable { onCycleVoiceFilter() }
                                                .testTag("voice_filter_toggle_${message.id}")
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                            ) {
                                                Text(
                                                    text = filterIcon,
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                                Spacer(modifier = Modifier.width(3.dp))
                                                Text(
                                                    text = filterName,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (isFiltered) resolvedAccent
                                                    else MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }

                                        val speedLabel = String.format(Locale.US, "%.1fx", playbackState.speed)
                                        val isBoosted = playbackState.speed > 1.0f
                                        Surface(
                                            shape = CircleShape,
                                            color = if (isBoosted) resolvedAccent.copy(alpha = 0.22f)
                                            else MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                                            border = BorderStroke(
                                                0.8.dp,
                                                if (isBoosted) resolvedAccent.copy(alpha = 0.6f)
                                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                            ),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .clip(CircleShape)
                                                .semantics {
                                                    contentDescription = "Playback speed $speedLabel. Tap to change"
                                                }
                                                .clickable { onCycleVoiceSpeed() }
                                                .testTag("voice_speed_toggle_${message.id}")
                                        ) {
                                            Text(
                                                text = speedLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (isBoosted) resolvedAccent
                                                else MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (message.text.isNotBlank()) {
                        Text(
                            text = message.text,
                            style = MaterialTheme.typography.bodyLarge,
                            fontStyle = if (message.deleted) FontStyle.Italic else FontStyle.Normal,
                            color = if (message.deleted) MaterialTheme.colorScheme.onSurfaceVariant
                            else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Row(
                        modifier = Modifier.align(Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (message.expiresAtMs > 0L && !message.deleted) {
                            val remainingSec = PulseE2eeCrypto.remainingEphemeralSeconds(message, nowMs)
                            Icon(
                                imageVector = Icons.Filled.Timer,
                                contentDescription = "Disappearing message",
                                tint = resolvedAccent,
                                modifier = Modifier.size(11.dp)
                            )
                            Text(
                                text = EphemeralTimerOption.formatShortDuration(remainingSec),
                                style = MaterialTheme.typography.labelSmall,
                                color = resolvedAccent,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.testTag("ephemeral_countdown_${message.id}")
                            )
                        }
                        if (isStarred && !message.deleted) {
                            Icon(
                                imageVector = Icons.Filled.Star,
                                contentDescription = "Starred message",
                                tint = resolvedAccent,
                                modifier = Modifier
                                    .size(12.dp)
                                    .testTag("starred_badge_${message.id}")
                            )
                        }
                        Text(
                            text = formatTimeHHMM(message.createdAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (isMe && !message.deleted) {
                            MessageStatusCheckmarks(
                                status = message.status,
                                forceSentOnly = forceSentOnly
                            )
                        }
                    }
                }
            }

            if (message.reactions.isNotEmpty() && !message.deleted) {
                val grouped = message.reactions.values.groupingBy { it }.eachCount()
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(top = 2.dp, start = 6.dp, end = 6.dp)
                ) {
                    grouped.forEach { (emoji, count) ->
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                        ) {
                            Text(
                                text = if (count > 1) "$emoji $count" else emoji,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
            if (isMe && isLastOutgoing && !message.deleted) {
                val receiptLabel = if (forceSentOnly) {
                    "Sent"
                } else {
                    val otherReaders = message.seenBy.filterKeys { it != message.senderId }
                    val latestReadMs = otherReaders.values.maxOrNull()
                    when {
                        message.status == "seen" && otherReaders.isNotEmpty() -> {
                            val timeStr = latestReadMs?.let {
                                formatTimeHHMM(com.google.firebase.Timestamp(java.util.Date(it)))
                            }.orEmpty()
                            when {
                                isGroup && timeStr.isNotBlank() -> "Seen by ${otherReaders.size} • $timeStr"
                                isGroup -> "Seen by ${otherReaders.size}"
                                timeStr.isNotBlank() -> "Seen • $timeStr"
                                else -> "Seen"
                            }
                        }
                        message.status == "seen" -> "Seen"
                        message.status == "delivered" -> "Delivered"
                        else -> "Sent"
                    }
                }
                Text(
                    text = receiptLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (!forceSentOnly && message.status == "seen") pulseColors.seenBlue
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(top = 2.dp, end = 6.dp)
                        .testTag("read_receipt_label")
                )
            }
        }
    }
}

@Composable
private fun PendingMessageBubble(
    pending: PendingMessage,
    outgoingBubbleColor: Color? = null,
    onRetry: () -> Unit,
    onDiscard: () -> Unit
) {
    val pulseColors = LocalPulseColors.current
    val baseOutgoing = outgoingBubbleColor ?: pulseColors.outgoingBubble

    val density = LocalDensity.current
    val initialOffsetPx = remember { with(density) { 52.dp.toPx() } }
    val slideAnim = remember { Animatable(initialOffsetPx) }
    val alphaAnim = remember { Animatable(0f) }

    LaunchedEffect(pending.localId) {
        launch {
            slideAnim.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
        launch {
            alphaAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
            )
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                translationX = slideAnim.value
                alpha = alphaAnim.value
            },
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.Bottom
    ) {
        Column(horizontalAlignment = Alignment.End) {
            Surface(
                shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 4.dp),
                color = baseOutgoing.copy(alpha = if (pending.failed) 0.55f else 0.78f),
                border = BorderStroke(
                    0.8.dp,
                    if (pending.failed) MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                ),
                modifier = Modifier.widthIn(max = 285.dp)
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    if (pending.imageBase64.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(172.dp)
                                .clip(RoundedCornerShape(12.dp))
                        ) {
                            PulseMediaImage(
                                imageBase64 = pending.imageBase64,
                                contentDescription = if (pending.failed) "Photo failed to send" else "Uploading photo preview",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (!pending.failed) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color.Black.copy(alpha = 0.58f),
                                    modifier = Modifier.align(Alignment.Center)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            strokeWidth = 2.dp,
                                            color = Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "Sending photo...",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }
                        if (pending.text.isNotBlank()) Spacer(modifier = Modifier.height(6.dp))
                    }
                    if (pending.text.isNotBlank()) {
                        Text(
                            text = pending.text,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Row(
                        modifier = Modifier.align(Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (pending.failed) "Failed" else "Sending...",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (pending.failed) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Icon(
                            imageVector = if (pending.failed) Icons.Filled.ErrorOutline else Icons.Filled.Schedule,
                            contentDescription = null,
                            tint = if (pending.failed) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
            if (pending.failed) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(top = 2.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.clickable(onClick = onRetry)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Retry", modifier = Modifier.size(14.dp))
                            Text("Retry", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.clickable(onClick = onDiscard)
                    ) {
                        Text(
                            text = "Dismiss",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SharedMediaBottomSheet(
    title: String,
    mediaMessages: List<ChatMessage>,
    playbackState: VoicePlaybackState,
    onToggleVoicePlayback: (ChatMessage) -> Unit,
    onCycleVoiceSpeed: () -> Unit = {},
    onCycleVoiceFilter: () -> Unit = {},
    onImageClick: (ChatMessage) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val photos = remember(mediaMessages) { mediaMessages.filter { it.imageBase64.isNotBlank() } }
    val files = remember(mediaMessages) { mediaMessages.filter { it.fileBase64.isNotBlank() } }
    val voiceNotes = remember(mediaMessages) { mediaMessages.filter { it.audioBase64.isNotBlank() || it.audioUrl.isNotBlank() } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text(
                text = "Shared Media — $title",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            Spacer(modifier = Modifier.height(12.dp))

            if (photos.isEmpty() && voiceNotes.isEmpty() && files.isEmpty()) {
                Text(
                    text = "No shared media, files, or voice notes loaded in this chat yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            } else {
                if (files.isNotEmpty()) {
                    Text(
                        text = "FILES & VIDEOS (${files.size})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    files.take(6).forEach { msg ->
                        ListItem(
                            headlineContent = {
                                Text(msg.fileName.ifBlank { "Attachment" }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            },
                            supportingContent = {
                                Text("${msg.messageType.uppercase(Locale.getDefault())} • ${FileAttachmentUtils.formatFileSize(msg.fileSize)}")
                            },
                            leadingContent = {
                                Icon(
                                    imageVector = when (msg.messageType) {
                                        "video" -> Icons.Filled.Videocam
                                        "apk" -> Icons.Filled.Android
                                        "document" -> Icons.Filled.Description
                                        else -> Icons.Filled.InsertDriveFile
                                    },
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            modifier = Modifier.clickable {
                                FileAttachmentUtils.openOrShareFileMessage(context, msg)
                            }
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }
                if (photos.isNotEmpty()) {
                    Text(
                        text = "PHOTOS (${photos.size})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(photos, key = { it.id }) { msg ->
                            PulseMediaImage(
                                imageBase64 = msg.imageBase64,
                                contentDescription = "Shared photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(86.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onImageClick(msg) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                }
                if (voiceNotes.isNotEmpty()) {
                    Text(
                        text = "VOICE NOTES (${voiceNotes.size})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(voiceNotes, key = { it.id }) { msg ->
                            val isPlaying = playbackState.activeMessageId == msg.id && playbackState.isPlaying
                            ListItem(
                                headlineContent = {
                                    Text("${msg.senderName} • ${msg.audioDurationSec.coerceAtLeast(1)}s")
                                },
                                supportingContent = {
                                    Text(formatTimeHHMM(msg.createdAt))
                                },
                                leadingContent = {
                                    IconButton(onClick = { onToggleVoicePlayback(msg) }) {
                                        Icon(
                                            imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                            contentDescription = if (isPlaying) "Pause" else "Play"
                                        )
                                    }
                                },
                                trailingContent = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        val filterName = playbackState.voiceFilter
                                        val isFiltered = filterName != "Normal"
                                        val filterIcon = when (filterName) {
                                            "Robot" -> "🤖"
                                            "Chipmunk" -> "🐿️"
                                            "Monster" -> "👾"
                                            else -> "🎙️"
                                        }
                                        Surface(
                                            shape = CircleShape,
                                            color = if (isFiltered) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                                            else MaterialTheme.colorScheme.surfaceContainer,
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .clip(CircleShape)
                                                .clickable { onCycleVoiceFilter() }
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                                            ) {
                                                Text(text = filterIcon, style = MaterialTheme.typography.labelSmall)
                                                Spacer(modifier = Modifier.width(2.dp))
                                                Text(
                                                    text = filterName,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (isFiltered) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }

                                        val speedLabel = String.format(Locale.US, "%.1fx", playbackState.speed)
                                        val isBoosted = playbackState.speed > 1.0f
                                        Surface(
                                            shape = CircleShape,
                                            color = if (isBoosted) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                                            else MaterialTheme.colorScheme.surfaceContainer,
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .clip(CircleShape)
                                                .clickable { onCycleVoiceSpeed() }
                                        ) {
                                            Text(
                                                text = speedLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (isBoosted) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

