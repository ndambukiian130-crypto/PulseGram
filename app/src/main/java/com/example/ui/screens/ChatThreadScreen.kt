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
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.positionChange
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallMissedOutgoing
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddReaction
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
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.ShareLocation
import androidx.compose.material.icons.filled.StopCircle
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlin.math.abs
import kotlin.math.sin
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.launch
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.ActiveLocationShare
import com.example.data.AttachmentReadResult
import com.example.data.ChatMessage
import com.example.data.CustomPhotoFilterStore
import com.example.data.LiveCoords
import com.example.data.ChatThemeConfig
import com.example.data.ChatThread
import com.example.data.CursorPaginationMerger
import com.example.data.EphemeralTimerOption
import com.example.data.FileAttachmentUtils
import com.example.data.ImagePreset
import com.example.data.ImageUtils
import com.example.data.MediaBudget
import com.example.data.PendingMessage
import com.example.data.PhotoAdjustments
import com.example.data.PhotoFilter
import com.example.data.PreparedFileAttachment
import com.example.data.PrivacyVisibilityResolver
import com.example.data.buildCombinedColorMatrix
import com.example.data.buildCombinedComposeColorFilter
import com.example.data.formatFilterBadgeLabel
import com.example.data.hasActivePhotoEdits
import com.example.data.reconcilePendingMessages
import com.example.data.PublicProfile
import com.example.data.PulseE2eeCrypto
import com.example.data.VoicePlaybackState
import com.example.data.VoiceRecordingState
import com.example.ui.components.FullScreenImageLightbox
import com.example.ui.components.GhostIcon
import com.example.ui.components.MediaPreSendPreviewDialog
import com.example.ui.components.MessageStatusCheckmarks
import com.example.ui.components.PhotoVignetteOverlay
import com.example.ui.components.PreSendPreviewTarget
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
private val QUICK_TAP_PILL_EMOJIS = listOf("❤️", "👍", "😂", "😮")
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
    followingIds: Set<String> = emptySet(),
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
    onSeekVoicePlayback: (ChatMessage, Float) -> Unit = { _, _ -> },
    onCycleVoiceSpeed: () -> Unit = {},
    onCycleVoiceFilter: () -> Unit = {},
    activeLocationShare: ActiveLocationShare? = null,
    onFetchCurrentLocation: ((LiveCoords?) -> Unit) -> Unit = { it(null) },
    onSendLocation: (coords: LiveCoords, label: String, liveDurationMinutes: Int, replyToId: String?, replyPreview: String?) -> Unit = { _, _, _, _, _ -> },
    onStopLiveLocation: (chatId: String, messageId: String) -> Unit = { _, _ -> },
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
    var pendingImageBakedBase64 by remember { mutableStateOf<String?>(null) }
    var pendingImageBakedUpToDate by remember { mutableStateOf(true) }
    var pendingImageFilter by remember { mutableStateOf(PhotoFilter.ORIGINAL) }
    var pendingImageIntensity by remember { mutableFloatStateOf(1f) }
    var pendingImageAdjustments by remember { mutableStateOf(PhotoAdjustments.NEUTRAL) }
    var pendingImageCustomFilters by remember { mutableStateOf(CustomPhotoFilterStore.loadAll(context)) }
    var pendingImageCustomFilterId by remember { mutableStateOf<String?>(null) }
    var pendingImageCustomFilterName by remember { mutableStateOf<String?>(null) }
    var showChatFilterEditor by remember { mutableStateOf(false) }
    var isBakingChatPhoto by remember { mutableStateOf(false) }
    var pendingFileAttachment by remember { mutableStateOf<PreparedFileAttachment?>(null) }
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
    var showShareLocationSheet by remember { mutableStateOf(false) }
    var viewerLocationMessageId by remember { mutableStateOf<String?>(null) }
    var showE2eeInfoDialog by remember { mutableStateOf(false) }
    var showEphemeralTimerDialog by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var lastSendClickMs by remember { mutableLongStateOf(0L) }
    var lastSendFingerprint by remember { mutableStateOf("") }
    var highlightedMessageId by remember { mutableStateOf<String?>(null) }
    var oversizedAttachment by remember { mutableStateOf<Triple<Uri, String, Long>?>(null) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var isPttHolding by remember { mutableStateOf(false) }
    var pttDragX by remember { mutableStateOf(0f) }
    var pttCancelReady by remember { mutableStateOf(false) }
    val pttHaptics = LocalHapticFeedback.current
    val density = LocalDensity.current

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
    val lastNonDeletedMessageId = remember(filteredMessages) {
        filteredMessages.lastOrNull {
            !it.deleted && it.messageType != "call"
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

    val peerOnlineVisible = !chat.groupChat && PrivacyVisibilityResolver.shouldShowOnlineDot(
        target = peerProfile,
        viewerUid = currentUserId,
        viewerFollowingIds = followingIds,
        viewerGhostMode = ghostModeEnabled
    )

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
        else -> PrivacyVisibilityResolver.visiblePresenceSubtitle(
            target = peerProfile,
            viewerUid = currentUserId,
            viewerFollowingIds = followingIds,
            viewerGhostMode = ghostModeEnabled
        )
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
                    pendingImageBakedBase64 = compressed
                    pendingImageBakedUpToDate = true
                    pendingImageFilter = PhotoFilter.ORIGINAL
                    pendingImageIntensity = 1f
                    pendingImageAdjustments = PhotoAdjustments.NEUTRAL
                    pendingImageCustomFilterId = null
                    pendingImageCustomFilterName = null
                    previewPendingPhoto = true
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
                    pendingFileAttachment = result.attachment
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
    val animatedMessageIds = remember(chat.id) { mutableSetOf<String>() }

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
                            avatarBase64 = if (chat.groupChat) {
                                chat.groupAvatarBase64
                            } else {
                                PrivacyVisibilityResolver.visibleAvatarBase64(
                                    target = peerProfile,
                                    viewerUid = currentUserId,
                                    viewerFollowingIds = followingIds
                                )
                            },
                            size = 40.dp,
                            online = peerOnlineVisible,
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
                                    color = if (activeTypers.isNotEmpty() || peerOnlineVisible) {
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
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                                .testTag("reply_banner"),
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
                        val hasPendingEdits = hasActivePhotoEdits(
                            pendingImageFilter,
                            pendingImageIntensity,
                            pendingImageAdjustments
                        )
                        val thumbColorFilter = remember(
                            pendingImageFilter,
                            pendingImageIntensity,
                            pendingImageAdjustments
                        ) {
                            buildCombinedComposeColorFilter(
                                pendingImageFilter,
                                pendingImageIntensity,
                                pendingImageAdjustments
                            )
                        }
                        val filterLabel = if (hasPendingEdits) {
                            formatFilterBadgeLabel(
                                pendingImageFilter,
                                pendingImageIntensity,
                                pendingImageAdjustments,
                                pendingImageCustomFilterName
                            )
                        } else null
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
                                        colorFilter = thumbColorFilter,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    PhotoVignetteOverlay(
                                        strength = pendingImageAdjustments.vignette,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (filterLabel != null) "Photo ready • $filterLabel" else "Photo ready to send",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "${estimatedKb} KB • Tap to zoom & edit filters",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        pendingImageBase64 = null
                                        pendingImageBakedBase64 = null
                                        pendingImageBakedUpToDate = true
                                        pendingImageFilter = PhotoFilter.ORIGINAL
                                        pendingImageIntensity = 1f
                                        pendingImageAdjustments = PhotoAdjustments.NEUTRAL
                                        pendingImageCustomFilterId = null
                                        pendingImageCustomFilterName = null
                                        previewPendingPhoto = false
                                    },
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

                val canSend = inputText.isNotBlank() || pendingImageBase64 != null
                val showSendButton = canSend && !recordingState.isRecording && !isBakingChatPhoto
                val sendCurrentMessage: () -> Unit = {
                    if (showSendButton) {
                        val now = android.os.SystemClock.elapsedRealtime()
                        val textSnap = inputText
                        val imageSnap = pendingImageBase64
                        val bakedSnap = pendingImageBakedBase64
                        val bakedReady = pendingImageBakedUpToDate
                        val filterSnap = pendingImageFilter
                        val intensitySnap = pendingImageIntensity
                        val adjustmentsSnap = pendingImageAdjustments
                        val replyIdSnap = replyTarget?.id
                        val replyPreviewSnap = replyTarget?.text?.ifBlank { "Photo" }
                        val fingerprint = "${chat.id}|${textSnap.trim()}|${imageSnap?.hashCode() ?: 0}"
                        if (!(now - lastSendClickMs < 400L && fingerprint == lastSendFingerprint)) {
                            lastSendClickMs = now
                            lastSendFingerprint = fingerprint
                            pttHaptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val needsBake = imageSnap != null &&
                                hasActivePhotoEdits(filterSnap, intensitySnap, adjustmentsSnap) &&
                                !bakedReady
                            inputText = ""
                            pendingImageBase64 = null
                            pendingImageBakedBase64 = null
                            pendingImageBakedUpToDate = true
                            pendingImageFilter = PhotoFilter.ORIGINAL
                            pendingImageIntensity = 1f
                            pendingImageAdjustments = PhotoAdjustments.NEUTRAL
                            pendingImageCustomFilterId = null
                            pendingImageCustomFilterName = null
                            replyTarget = null
                            showEmojiDrawer = false
                            if (needsBake && imageSnap != null) {
                                isBakingChatPhoto = true
                                scope.launch {
                                    val finalImage = ImageUtils.applyColorMatrixAndVignetteToBase64(
                                        sourceBase64 = imageSnap,
                                        matrixValues = buildCombinedColorMatrix(filterSnap, intensitySnap, adjustmentsSnap),
                                        vignetteStrength = adjustmentsSnap.vignette,
                                        preset = ImagePreset.CHAT_PHOTO
                                    ) ?: imageSnap
                                    isBakingChatPhoto = false
                                    onSendMessage(textSnap, finalImage, replyIdSnap, replyPreviewSnap)
                                }
                            } else {
                                val finalImage = if (imageSnap != null && hasActivePhotoEdits(filterSnap, intensitySnap, adjustmentsSnap) && !bakedSnap.isNullOrBlank()) {
                                    bakedSnap
                                } else {
                                    imageSnap
                                }
                                onSendMessage(textSnap, finalImage, replyIdSnap, replyPreviewSnap)
                            }
                        }
                    }
                }
                val currentIsRecording by rememberUpdatedState(recordingState.isRecording)
                val currentReplyTarget by rememberUpdatedState(replyTarget)
                val currentOnStartVoice by rememberUpdatedState(onStartVoiceRecording)
                val currentOnStopAndSend by rememberUpdatedState(onStopAndSendVoiceNote)
                val currentOnCancelVoice by rememberUpdatedState(onCancelVoiceRecording)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (recordingState.isRecording) {
                        if (!isPttHolding) {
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
                        } else {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (pttCancelReady) PulseCoral.copy(alpha = 0.28f)
                                        else Color.Transparent
                                    )
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteOutline,
                                    contentDescription = "Slide left to discard",
                                    tint = if (pttCancelReady) PulseCoral else PulseCoral.copy(alpha = 0.65f),
                                    modifier = Modifier.size(if (pttCancelReady) 24.dp else 20.dp)
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = if (pttCancelReady) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                            else PulseCoral.copy(alpha = 0.14f),
                            border = BorderStroke(
                                1.dp,
                                if (pttCancelReady) MaterialTheme.colorScheme.error
                                else PulseCoral.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .graphicsLayer {
                                    translationX = if (isPttHolding) pttDragX.coerceIn(-120f, 0f) * 0.3f else 0f
                                }
                        ) {
                            val pulseTransition = rememberInfiniteTransition(label = "rec_pulse")
                            val pulseAlpha by pulseTransition.animateFloat(
                                initialValue = 0.35f,
                                targetValue = 1f,
                                animationSpec = infiniteRepeatable(
                                    animation = tween(durationMillis = 650, easing = FastOutSlowInEasing),
                                    repeatMode = RepeatMode.Reverse
                                ),
                                label = "rec_dot_alpha"
                            )
                            val liveBars = remember(recordingState.amplitudes) {
                                val targetCount = 24
                                val raw = recordingState.amplitudes
                                if (raw.size >= targetCount) raw.takeLast(targetCount)
                                else List(targetCount - raw.size) { 0.12f } + raw
                            }
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(PulseCoral.copy(alpha = pulseAlpha))
                                        .testTag("recording_pulse_dot")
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
                                if (isPttHolding) {
                                    if (pttCancelReady) {
                                        Text(
                                            text = "Release to cancel",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.error,
                                            maxLines = 1,
                                            modifier = Modifier.weight(1f)
                                        )
                                    } else {
                                        VoiceWaveformBars(
                                            samples = liveBars,
                                            progress = 1f,
                                            activeColor = PulseCoral,
                                            inactiveColor = PulseCoral.copy(alpha = 0.25f),
                                            showPlayhead = false,
                                            barHeight = 24.dp,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("recording_live_waveform")
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "◀ Slide",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = PulseCoral.copy(alpha = 0.85f),
                                            maxLines = 1
                                        )
                                    }
                                } else {
                                    VoiceWaveformBars(
                                        samples = liveBars,
                                        progress = 1f,
                                        activeColor = PulseCoral,
                                        inactiveColor = PulseCoral.copy(alpha = 0.25f),
                                        showPlayhead = false,
                                        barHeight = 26.dp,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("recording_live_waveform")
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.Filled.Lock,
                                        contentDescription = "AES-256-GCM encrypted voice recording",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .size(13.dp)
                                            .testTag("recording_e2ee_badge")
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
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
                                                "Robot" -> "🤖"
                                                "Chipmunk" -> "🐿️"
                                                "Monster" -> "👾"
                                                else -> "🎙️"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = PulseCoral,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    } else {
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
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { sendCurrentMessage() }),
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
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    if (showSendButton) {
                        Surface(
                            shape = CircleShape,
                            color = chatAccent,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable(onClick = sendCurrentMessage)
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
                        // Persistent push-to-talk / hands-free voice slot so hold-drag-release never cancels mid-gesture
                        val cancelPx = with(density) { 84.dp.toPx() }
                        val actionScale = if (isPttHolding) 1.18f else 1f
                        val actionBg = when {
                            isPttHolding && pttCancelReady -> MaterialTheme.colorScheme.error
                            isPttHolding -> PulseCoral
                            recordingState.isRecording -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                        }
                        val actionTint = when {
                            isPttHolding || recordingState.isRecording -> MaterialTheme.colorScheme.onPrimary
                            else -> MaterialTheme.colorScheme.primary
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .graphicsLayer {
                                    scaleX = actionScale
                                    scaleY = actionScale
                                }
                                .clip(CircleShape)
                                .background(actionBg)
                                .semantics {
                                    contentDescription = when {
                                        isPttHolding -> "Hold to record voice note, release to send or slide left to cancel"
                                        recordingState.isRecording -> "Send voice note"
                                        else -> "Hold for push-to-talk or tap to record voice note"
                                    }
                                }
                                .pointerInput(chat.id) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        if (currentIsRecording) {
                                            // Hands-free mode: tapping sends the active recording
                                            var cancelled = false
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                val change = event.changes.firstOrNull { it.id == down.id }
                                                if (change == null) {
                                                    cancelled = true
                                                    break
                                                }
                                                if (!change.pressed) break
                                            }
                                            if (!cancelled) {
                                                currentOnStopAndSend(
                                                    currentReplyTarget?.id,
                                                    currentReplyTarget?.text?.ifBlank { "Photo" }
                                                )
                                                replyTarget = null
                                            }
                                            return@awaitEachGesture
                                        }

                                        val micOk = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.RECORD_AUDIO
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (!micOk) {
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                val change = event.changes.firstOrNull { it.id == down.id }
                                                if (change == null || !change.pressed) break
                                            }
                                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                            return@awaitEachGesture
                                        }

                                        val downTimeMs = System.currentTimeMillis()
                                        pttHaptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        isPttHolding = true
                                        pttDragX = 0f
                                        pttCancelReady = false
                                        currentOnStartVoice(
                                            currentReplyTarget?.id,
                                            currentReplyTarget?.text?.ifBlank { "Photo" }
                                        )

                                        var pointerCancelled = false
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val change = event.changes.firstOrNull { it.id == down.id }
                                            if (change == null) {
                                                pointerCancelled = true
                                                break
                                            }
                                            if (!change.pressed) {
                                                break
                                            }
                                            val dx = (change.position.x - down.position.x).coerceAtMost(0f)
                                            pttDragX = dx
                                            val shouldCancel = dx < -cancelPx
                                            if (shouldCancel != pttCancelReady) {
                                                pttCancelReady = shouldCancel
                                                pttHaptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                            if (change.positionChange() != Offset.Zero) {
                                                change.consume()
                                            }
                                        }

                                        val heldMs = System.currentTimeMillis() - downTimeMs
                                        val cancelTriggered = pointerCancelled || pttCancelReady
                                        isPttHolding = false
                                        pttDragX = 0f
                                        pttCancelReady = false

                                        when {
                                            cancelTriggered -> currentOnCancelVoice()
                                            heldMs >= 320L -> {
                                                currentOnStopAndSend(
                                                    currentReplyTarget?.id,
                                                    currentReplyTarget?.text?.ifBlank { "Photo" }
                                                )
                                                replyTarget = null
                                            }
                                            // Quick tap (< 320ms) stays in hands-free mode with visible Send & Discard controls
                                        }
                                    }
                                }
                                .testTag(
                                    if (recordingState.isRecording && !isPttHolding) "voice_send_button"
                                    else "chat_record_voice_button"
                                )
                        ) {
                            Icon(
                                imageVector = when {
                                    isPttHolding && pttCancelReady -> Icons.Filled.DeleteOutline
                                    recordingState.isRecording && !isPttHolding -> Icons.AutoMirrored.Filled.Send
                                    else -> Icons.Filled.Mic
                                },
                                contentDescription = if (recordingState.isRecording && !isPttHolding) {
                                    "Send voice note"
                                } else {
                                    "Push to talk voice note"
                                },
                                tint = actionTint,
                                modifier = Modifier.size(if (isPttHolding) 24.dp else 22.dp)
                            )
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
            val thisChatActiveShare = activeLocationShare?.takeIf {
                it.chatId == chat.id && it.isActive
            }
            Column(modifier = Modifier.fillMaxSize()) {
                if (thisChatActiveShare != null) {
                    Surface(
                        color = Color(0xFF10B981).copy(alpha = 0.16f),
                        border = BorderStroke(0.6.dp, Color(0xFF10B981).copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewerLocationMessageId = thisChatActiveShare.messageId }
                            .testTag("active_live_location_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ShareLocation,
                                contentDescription = null,
                                tint = Color(0xFF10B981),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Sharing live location • ${formatRemainingLocationDuration(thisChatActiveShare.expiresAtMs, nowMs)}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = {
                                    onStopLiveLocation(thisChatActiveShare.chatId, thisChatActiveShare.messageId)
                                },
                                modifier = Modifier.testTag("stop_live_location_button")
                            ) {
                                Text("Stop", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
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
                        val itemAnimModifier = Modifier.animateItem(
                            fadeInSpec = null,
                            fadeOutSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                            placementSpec = spring(
                                dampingRatio = 0.85f,
                                stiffness = Spring.StiffnessMedium
                            )
                        )
                        if (msg.messageType == "call") {
                            CallEventBubble(
                                message = msg,
                                isMe = msg.senderId == currentUserId,
                                canCallBack = !chat.groupChat && peerId != null,
                                animatedIds = animatedMessageIds,
                                modifier = itemAnimModifier,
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
                            com.example.ui.components.SwipeToReplyContainer(
                                enabled = !msg.deleted,
                                onReply = { replyTarget = msg },
                                modifier = itemAnimModifier.testTag("swipe_reply_${msg.id}")
                            ) {
                                MessageBubble(
                                    message = msg,
                                    currentUserId = currentUserId,
                                    isMe = msg.senderId == currentUserId,
                                    isGroup = chat.groupChat,
                                    isStarred = currentUserId in msg.starredBy,
                                    nowMs = nowMs,
                                    senderDisplayName = senderDisplayName,
                                    senderAvatarBase64 = senderProfile?.avatarBase64 ?: "",
                                    forceSentOnly = ghostModeEnabled,
                                    isLastOutgoing = msg.id == lastOutgoingMessageId && chatPending.isEmpty(),
                                    showQuickReactStrip = msg.id == lastNonDeletedMessageId && searchQuery.isBlank() && chatPending.isEmpty(),
                                    isSearchHighlighted = msg.id == highlightedMessageId,
                                    outgoingBubbleColor = customOutgoingBubble,
                                    accentColor = chatAccent,
                                    playbackState = playbackState,
                                    animatedIds = animatedMessageIds,
                                    onToggleVoicePlayback = { onToggleVoicePlayback(msg) },
                                    onSeekVoicePlayback = { fraction -> onSeekVoicePlayback(msg, fraction) },
                                    onCycleVoiceSpeed = onCycleVoiceSpeed,
                                    onCycleVoiceFilter = onCycleVoiceFilter,
                                    onToggleReaction = { emoji -> onToggleReaction(msg, emoji) },
                                    onOpenReactionPicker = { selectedMessageForActions = msg },
                                    onLongOrTapActions = { selectedMessageForActions = msg },
                                    onImageClick = { lightboxMessage = msg },
                                    onOpenLocationMap = { viewerLocationMessageId = msg.id },
                                    onStopLiveLocation = { onStopLiveLocation(chat.id, msg.id) },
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
                    }

                    if (searchQuery.isBlank()) {
                        items(chatPending, key = { it.localId }) { pending ->
                            PendingMessageBubble(
                                pending = pending,
                                outgoingBubbleColor = customOutgoingBubble,
                                animatedIds = animatedMessageIds,
                                modifier = Modifier.animateItem(
                                    fadeInSpec = null,
                                    fadeOutSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
                                    placementSpec = spring(
                                        dampingRatio = 0.85f,
                                        stiffness = Spring.StiffnessMedium
                                    )
                                ),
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
                            modifier = Modifier
                                .animateItem(
                                    fadeInSpec = null,
                                    fadeOutSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                                    placementSpec = spring(
                                        dampingRatio = 0.85f,
                                        stiffness = Spring.StiffnessMedium
                                    )
                                )
                                .bubbleEntranceAnimation(
                                    itemKey = "typing_bubble_${chat.id}",
                                    isMe = false,
                                    horizontalOffset = 28.dp
                                )
                                .padding(vertical = 2.dp)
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

    val currentPendingImage = pendingImageBase64
    if (previewPendingPhoto && !showChatFilterEditor && currentPendingImage != null) {
        val estimatedKb = remember(currentPendingImage) {
            ((currentPendingImage.length * 3L) / 4L / 1024L).coerceAtLeast(1L)
        }
        MediaPreSendPreviewDialog(
            target = PreSendPreviewTarget.ImagePreview(
                imageBase64 = currentPendingImage,
                title = stringResource(R.string.preview_image_title),
                subtitle = "$estimatedKb KB • Pinch or double-tap to zoom",
                sendLabel = stringResource(R.string.preview_send_action),
                showFilters = true,
                initialCaption = inputText,
                captionPlaceholder = stringResource(R.string.preview_caption_placeholder),
                replyPreview = replyTarget?.text?.ifBlank { "Photo" },
                selectedFilter = pendingImageFilter,
                selectedIntensity = pendingImageIntensity,
                selectedAdjustments = pendingImageAdjustments,
                selectedCustomFilterId = pendingImageCustomFilterId,
                selectedCustomFilterName = pendingImageCustomFilterName,
                customFilters = pendingImageCustomFilters,
                onSelectFilter = { filter ->
                    pendingImageFilter = filter
                    pendingImageIntensity = 1f
                    pendingImageAdjustments = PhotoAdjustments.NEUTRAL
                    pendingImageCustomFilterId = null
                    pendingImageCustomFilterName = null
                    pendingImageBakedUpToDate = (filter == PhotoFilter.ORIGINAL)
                    if (filter == PhotoFilter.ORIGINAL) {
                        pendingImageBakedBase64 = currentPendingImage
                    }
                },
                onSelectCustomFilter = { saved ->
                    pendingImageFilter = saved.baseFilter
                    pendingImageIntensity = saved.intensity
                    pendingImageAdjustments = saved.adjustments
                    pendingImageCustomFilterId = saved.id
                    pendingImageCustomFilterName = saved.name
                    pendingImageBakedUpToDate = false
                },
                onOpenStudio = {
                    previewPendingPhoto = false
                    showChatFilterEditor = true
                },
                isSending = isBakingChatPhoto
            ),
            onDismiss = { previewPendingPhoto = false },
            onCaptionChange = { inputText = it },
            onSend = { finalCaption ->
                val hasEdits = hasActivePhotoEdits(
                    pendingImageFilter,
                    pendingImageIntensity,
                    pendingImageAdjustments
                )
                val replyIdSnap = replyTarget?.id
                val replyPreviewSnap = replyTarget?.text?.ifBlank { "Photo" }
                val filterSnap = pendingImageFilter
                val intensitySnap = pendingImageIntensity
                val adjustmentsSnap = pendingImageAdjustments
                val bakedSnap = pendingImageBakedBase64
                val bakedReady = pendingImageBakedUpToDate

                if (!hasEdits || (bakedReady && !bakedSnap.isNullOrBlank())) {
                    val payload = if (hasEdits && !bakedSnap.isNullOrBlank()) bakedSnap else currentPendingImage
                    previewPendingPhoto = false
                    inputText = ""
                    pendingImageBase64 = null
                    pendingImageBakedBase64 = null
                    pendingImageBakedUpToDate = true
                    pendingImageFilter = PhotoFilter.ORIGINAL
                    pendingImageIntensity = 1f
                    pendingImageAdjustments = PhotoAdjustments.NEUTRAL
                    pendingImageCustomFilterId = null
                    pendingImageCustomFilterName = null
                    replyTarget = null
                    showEmojiDrawer = false
                    onSendMessage(finalCaption, payload, replyIdSnap, replyPreviewSnap)
                } else {
                    isBakingChatPhoto = true
                    scope.launch {
                        val baked = ImageUtils.applyColorMatrixAndVignetteToBase64(
                            sourceBase64 = currentPendingImage,
                            matrixValues = buildCombinedColorMatrix(filterSnap, intensitySnap, adjustmentsSnap),
                            vignetteStrength = adjustmentsSnap.vignette,
                            preset = ImagePreset.CHAT_PHOTO
                        ) ?: currentPendingImage
                        isBakingChatPhoto = false
                        previewPendingPhoto = false
                        inputText = ""
                        pendingImageBase64 = null
                        pendingImageBakedBase64 = null
                        pendingImageBakedUpToDate = true
                        pendingImageFilter = PhotoFilter.ORIGINAL
                        pendingImageIntensity = 1f
                        pendingImageAdjustments = PhotoAdjustments.NEUTRAL
                        pendingImageCustomFilterId = null
                        pendingImageCustomFilterName = null
                        replyTarget = null
                        showEmojiDrawer = false
                        onSendMessage(finalCaption, baked, replyIdSnap, replyPreviewSnap)
                    }
                }
            }
        )
    }

    if (showChatFilterEditor && currentPendingImage != null) {
        PhotoFilterEditorScreen(
            sourceBase64 = currentPendingImage,
            initialFilter = pendingImageFilter,
            initialIntensity = pendingImageIntensity,
            initialAdjustments = pendingImageAdjustments,
            initialCustomFilterName = pendingImageCustomFilterName,
            preset = ImagePreset.CHAT_PHOTO,
            previewAspectRatio = 4f / 5f,
            title = stringResource(R.string.photo_studio_title),
            onCancel = {
                showChatFilterEditor = false
                previewPendingPhoto = true
            },
            onCustomFiltersChanged = { pendingImageCustomFilters = it },
            onApplyFilter = { nextBase64, filter, intensity, adjustments, customName ->
                pendingImageBakedBase64 = nextBase64
                pendingImageBakedUpToDate = true
                pendingImageFilter = filter
                pendingImageIntensity = intensity
                pendingImageAdjustments = adjustments
                pendingImageCustomFilterName = customName
                pendingImageCustomFilterId = pendingImageCustomFilters.firstOrNull { it.name == customName }?.id
                showChatFilterEditor = false
                previewPendingPhoto = true
            }
        )
    }

    pendingFileAttachment?.let { att ->
        MediaPreSendPreviewDialog(
            target = PreSendPreviewTarget.DocumentPreview(
                attachment = att,
                sendLabel = stringResource(R.string.preview_send_action),
                initialCaption = inputText,
                captionPlaceholder = stringResource(R.string.preview_caption_placeholder),
                replyPreview = replyTarget?.text?.ifBlank { att.fileName }
            ),
            onDismiss = { pendingFileAttachment = null },
            onCaptionChange = { inputText = it },
            onSend = { finalCaption ->
                onSendFileMessage(
                    att.fileBase64,
                    att.fileName,
                    att.mimeType,
                    att.fileSize,
                    att.messageType,
                    finalCaption,
                    replyTarget?.id,
                    replyTarget?.text?.ifBlank { att.fileName }
                )
                pendingFileAttachment = null
                inputText = ""
                replyTarget = null
                showEmojiDrawer = false
            }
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
                ListItem(
                    headlineContent = { Text("Location / Live Location") },
                    supportingContent = { Text("Share a Google Maps pin or stream live GPS") },
                    leadingContent = { Icon(Icons.Filled.LocationOn, contentDescription = null, tint = Color(0xFF10B981)) },
                    modifier = Modifier
                        .clickable {
                            showAttachmentSheet = false
                            showShareLocationSheet = true
                        }
                        .testTag("attach_option_location")
                )
                Spacer(modifier = Modifier.height(18.dp))
            }
        }
    }

    if (showShareLocationSheet) {
        ShareLocationSheet(
            onFetchCurrentLocation = onFetchCurrentLocation,
            onSendLocation = { coords, label, durationMin ->
                onSendLocation(
                    coords,
                    label,
                    durationMin,
                    replyTarget?.id,
                    replyTarget?.text?.ifBlank { "Photo" }
                )
                replyTarget = null
            },
            onDismiss = { showShareLocationSheet = false }
        )
    }

    viewerLocationMessageId?.let { locMsgId ->
        val liveMsg = messages.firstOrNull { it.id == locMsgId }
        if (liveMsg != null && liveMsg.isLocationMessage) {
            LiveLocationViewerDialog(
                message = liveMsg,
                isMe = liveMsg.senderId == currentUserId,
                onStopSharing = { onStopLiveLocation(chat.id, liveMsg.id) },
                onDismiss = { viewerLocationMessageId = null }
            )
        } else {
            viewerLocationMessageId = null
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
private fun Modifier.bubbleEntranceAnimation(
    itemKey: String,
    isMe: Boolean,
    horizontalOffset: Dp = 44.dp,
    verticalOffset: Dp = 12.dp,
    animatedIds: MutableSet<String>? = null,
    extraSeenKey: String? = null
): Modifier {
    val shouldAnimate = remember(itemKey) {
        val unseen = animatedIds == null || animatedIds.add(itemKey)
        if (!extraSeenKey.isNullOrBlank()) {
            animatedIds?.add(extraSeenKey)
        }
        unseen
    }
    val density = LocalDensity.current
    val initialX = remember(itemKey, isMe, shouldAnimate, horizontalOffset) {
        if (!shouldAnimate) 0f
        else with(density) { (if (isMe) horizontalOffset else -horizontalOffset).toPx() }
    }
    val initialY = remember(itemKey, shouldAnimate, verticalOffset) {
        if (!shouldAnimate) 0f
        else with(density) { verticalOffset.toPx() }
    }
    val slideX = remember(itemKey) { Animatable(initialX) }
    val slideY = remember(itemKey) { Animatable(initialY) }
    val scale = remember(itemKey) { Animatable(if (shouldAnimate) 0.94f else 1f) }
    val alpha = remember(itemKey) { Animatable(if (shouldAnimate) 0f else 1f) }

    LaunchedEffect(itemKey, shouldAnimate) {
        if (!shouldAnimate) return@LaunchedEffect
        val motionSpring = spring<Float>(
            dampingRatio = 0.80f,
            stiffness = Spring.StiffnessMediumLow
        )
        launch { slideX.animateTo(0f, motionSpring) }
        launch { slideY.animateTo(0f, motionSpring) }
        launch {
            scale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.78f,
                    stiffness = Spring.StiffnessMedium
                )
            )
        }
        launch {
            alpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
            )
        }
    }

    return this.graphicsLayer {
        translationX = slideX.value
        translationY = slideY.value
        scaleX = scale.value
        scaleY = scale.value
        transformOrigin = TransformOrigin(if (isMe) 1f else 0f, 1f)
        this.alpha = alpha.value
    }
}

@Composable
private fun CallEventBubble(
    message: ChatMessage,
    isMe: Boolean,
    canCallBack: Boolean,
    animatedIds: MutableSet<String>? = null,
    modifier: Modifier = Modifier,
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

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .bubbleEntranceAnimation(
                itemKey = message.id,
                isMe = isMe,
                horizontalOffset = 32.dp,
                verticalOffset = 10.dp,
                animatedIds = animatedIds
            ),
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
    currentUserId: String,
    isMe: Boolean,
    isGroup: Boolean,
    isStarred: Boolean = false,
    nowMs: Long = System.currentTimeMillis(),
    senderDisplayName: String,
    senderAvatarBase64: String,
    forceSentOnly: Boolean,
    isLastOutgoing: Boolean = false,
    showQuickReactStrip: Boolean = false,
    isSearchHighlighted: Boolean = false,
    outgoingBubbleColor: Color? = null,
    accentColor: Color? = null,
    playbackState: VoicePlaybackState,
    animatedIds: MutableSet<String>? = null,
    modifier: Modifier = Modifier,
    onToggleVoicePlayback: () -> Unit,
    onSeekVoicePlayback: (Float) -> Unit = {},
    onCycleVoiceSpeed: () -> Unit = {},
    onCycleVoiceFilter: () -> Unit = {},
    onToggleReaction: (String) -> Unit = {},
    onOpenReactionPicker: () -> Unit = {},
    onLongOrTapActions: () -> Unit,
    onImageClick: () -> Unit,
    onOpenLocationMap: () -> Unit = {},
    onStopLiveLocation: () -> Unit = {},
    onFileClick: () -> Unit = {},
    onSenderAvatarClick: () -> Unit = {}
) {
    val pulseColors = LocalPulseColors.current
    val bubbleColor = if (isMe) (outgoingBubbleColor ?: pulseColors.outgoingBubble) else pulseColors.incomingBubble
    val resolvedAccent = accentColor ?: MaterialTheme.colorScheme.primary
    val hasMedia = !message.deleted && message.imageBase64.isNotBlank()
    val hasAudio = !message.deleted && (message.audioBase64.isNotBlank() || message.audioUrl.isNotBlank())
    val hasFile = !message.deleted && message.fileBase64.isNotBlank()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .bubbleEntranceAnimation(
                itemKey = message.id,
                isMe = isMe,
                horizontalOffset = 44.dp,
                verticalOffset = 12.dp,
                animatedIds = animatedIds
            ),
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
                        val totalDurationSec = if (isThisActive && playbackState.totalSec > 0) {
                            playbackState.totalSec
                        } else {
                            message.audioDurationSec.toInt().coerceAtLeast(1)
                        }
                        val waveformSamples = remember(message.id, totalDurationSec) {
                            generateWaveformSamples(seed = "${message.id}_$totalDurationSec", barCount = 28)
                        }
                        val timeLabel = if (isThisActive) {
                            val elapsed = playbackState.currentSec.coerceIn(0, totalDurationSec)
                            String.format(
                                Locale.getDefault(),
                                "%d:%02d / %d:%02d",
                                elapsed / 60,
                                elapsed % 60,
                                totalDurationSec / 60,
                                totalDurationSec % 60
                            )
                        } else {
                            String.format(
                                Locale.getDefault(),
                                "%d:%02d",
                                totalDurationSec / 60,
                                totalDurationSec % 60
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .widthIn(min = 228.dp, max = 290.dp)
                                .padding(vertical = 2.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = resolvedAccent,
                                border = if (isPlaying) BorderStroke(2.dp, Color.White.copy(alpha = 0.72f)) else null,
                                shadowElevation = if (isPlaying) 4.dp else 0.dp,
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
                                VoiceWaveformBars(
                                    samples = waveformSamples,
                                    progress = progress,
                                    activeColor = resolvedAccent,
                                    inactiveColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.24f),
                                    showPlayhead = isThisActive,
                                    barHeight = 30.dp,
                                    onSeek = if (isThisActive) onSeekVoicePlayback else null,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .semantics {
                                            contentDescription = if (isThisActive) {
                                                "Voice note waveform. Tap or drag to seek"
                                            } else {
                                                "Voice note waveform"
                                            }
                                        }
                                        .testTag("voice_waveform_${message.id}")
                                )
                                Spacer(modifier = Modifier.height(2.dp))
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
                                            text = timeLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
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
                    if (message.isLocationMessage) {
                        LocationMessageCard(
                            message = message,
                            isMe = isMe,
                            accentColor = resolvedAccent,
                            onOpenMap = onOpenLocationMap,
                            onStopSharing = onStopLiveLocation
                        )
                    } else if (message.text.isNotBlank()) {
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
                                forceSentOnly = forceSentOnly,
                                seenBy = message.seenBy,
                                senderId = message.senderId
                            )
                        }
                    }
                }
            }

            if (!message.deleted && (message.reactions.isNotEmpty() || showQuickReactStrip)) {
                EmojiReactionPillsRow(
                    messageId = message.id,
                    reactions = message.reactions,
                    currentUserId = currentUserId,
                    isMe = isMe,
                    accentColor = resolvedAccent,
                    onToggleReaction = onToggleReaction,
                    onOpenReactionPicker = onOpenReactionPicker
                )
            }
            if (isMe && isLastOutgoing && !message.deleted) {
                val otherReaders = message.seenBy.filterKeys { it != message.senderId }
                val isEffectivelySeen = !forceSentOnly && (message.status == "seen" || otherReaders.isNotEmpty())
                val receiptLabel = if (forceSentOnly) {
                    "Sent"
                } else {
                    val latestReadMs = otherReaders.values.maxOrNull()
                    when {
                        isEffectivelySeen && otherReaders.isNotEmpty() -> {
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
                        isEffectivelySeen -> "Seen"
                        message.status == "delivered" -> "Delivered"
                        else -> "Sent"
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .padding(top = 2.dp, end = 6.dp)
                        .testTag("read_receipt_label")
                ) {
                    if (isEffectivelySeen) {
                        Icon(
                            imageVector = Icons.Filled.DoneAll,
                            contentDescription = "Read by recipient",
                            tint = pulseColors.seenBlue,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = receiptLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isEffectivelySeen) pulseColors.seenBlue
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (isEffectivelySeen) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmojiReactionPillsRow(
    messageId: String,
    reactions: Map<String, String>,
    currentUserId: String,
    isMe: Boolean,
    accentColor: Color,
    onToggleReaction: (String) -> Unit,
    onOpenReactionPicker: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val myReaction = reactions[currentUserId]
    val hasReactions = reactions.isNotEmpty()
    val grouped = remember(reactions) {
        reactions.values
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
    }

    FlowRow(
        horizontalArrangement = if (isMe) Arrangement.End else Arrangement.Start,
        modifier = Modifier
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = 0.82f,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
            .padding(horizontal = 2.dp)
    ) {
        if (hasReactions) {
            grouped.forEach { (emoji, count) ->
                val isSelected = myReaction == emoji
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .clickable {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleReaction(emoji)
                        }
                        .semantics {
                            contentDescription = if (isSelected) {
                                "Remove $emoji reaction"
                            } else {
                                "React with $emoji"
                            }
                        }
                        .testTag("reaction_pill_${messageId}_$emoji")
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (isSelected) accentColor.copy(alpha = 0.22f)
                        else MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isSelected) accentColor.copy(alpha = 0.78f)
                            else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                        )
                    ) {
                        Text(
                            text = if (count > 1) "$emoji $count" else emoji,
                            fontSize = 13.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isSelected) accentColor else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        } else {
            QUICK_TAP_PILL_EMOJIS.forEach { emoji ->
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .clickable {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleReaction(emoji)
                        }
                        .semantics {
                            contentDescription = "Quick react with $emoji"
                        }
                        .testTag("quick_react_${messageId}_$emoji")
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f),
                        border = BorderStroke(
                            width = 0.8.dp,
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                        )
                    ) {
                        Text(
                            text = emoji,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(CircleShape)
                .clickable {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onOpenReactionPicker()
                }
                .semantics {
                    contentDescription = "Add another emoji reaction"
                }
                .testTag("add_reaction_pill_$messageId")
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f),
                border = BorderStroke(
                    width = 0.8.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                )
            ) {
                Icon(
                    imageVector = Icons.Filled.AddReaction,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                        .size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun PendingMessageBubble(
    pending: PendingMessage,
    outgoingBubbleColor: Color? = null,
    animatedIds: MutableSet<String>? = null,
    modifier: Modifier = Modifier,
    onRetry: () -> Unit,
    onDiscard: () -> Unit
) {
    val pulseColors = LocalPulseColors.current
    val baseOutgoing = outgoingBubbleColor ?: pulseColors.outgoingBubble

    Row(
        modifier = modifier
            .fillMaxWidth()
            .bubbleEntranceAnimation(
                itemKey = pending.localId,
                isMe = true,
                horizontalOffset = 44.dp,
                verticalOffset = 12.dp,
                animatedIds = animatedIds,
                extraSeenKey = pending.clientId.ifBlank { null }
            ),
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
                            val isActive = playbackState.activeMessageId == msg.id
                            val isPlaying = isActive && playbackState.isPlaying
                            val rowSamples = remember(msg.id, msg.audioDurationSec) {
                                generateWaveformSamples(seed = "${msg.id}_${msg.audioDurationSec}", barCount = 22)
                            }
                            ListItem(
                                headlineContent = {
                                    Text("${msg.senderName} • ${msg.audioDurationSec.coerceAtLeast(1)}s")
                                },
                                supportingContent = {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        VoiceWaveformBars(
                                            samples = rowSamples,
                                            progress = if (isActive) playbackState.progressFraction else 0f,
                                            activeColor = MaterialTheme.colorScheme.primary,
                                            inactiveColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f),
                                            showPlayhead = isActive,
                                            barHeight = 18.dp,
                                            modifier = Modifier.fillMaxWidth(0.92f)
                                        )
                                        Text(formatTimeHHMM(msg.createdAt))
                                    }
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

private fun generateWaveformSamples(seed: String, barCount: Int = 28): List<Float> {
    if (barCount <= 0) return emptyList()
    var hash = seed.hashCode().toLong() and 0xFFFFFFFFL
    val phase = ((hash % 360L) / 360.0) * (Math.PI * 2.0)
    return List(barCount) { idx ->
        hash = (hash * 1664525L + 1013904223L) and 0xFFFFFFFFL
        val noise = ((hash shr 16) and 0xFFFFL) / 65535f
        val envelope = 0.45f + 0.45f * abs(sin(idx * 0.42 + phase).toFloat())
        (envelope * 0.65f + noise * 0.55f).coerceIn(0.16f, 1.0f)
    }
}

@Composable
private fun VoiceWaveformBars(
    samples: List<Float>,
    progress: Float,
    activeColor: Color,
    inactiveColor: Color,
    modifier: Modifier = Modifier,
    barHeight: Dp = 28.dp,
    showPlayhead: Boolean = false,
    onSeek: ((Float) -> Unit)? = null
) {
    val safeProgress = progress.coerceIn(0f, 1f)
    val currentOnSeek by rememberUpdatedState(onSeek)
    val hasSeek = onSeek != null
    val interactionModifier = if (hasSeek) {
        modifier
            .minimumInteractiveComponentSize()
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val fraction = if (size.width > 0) (offset.x / size.width.toFloat()).coerceIn(0f, 1f) else 0f
                    currentOnSeek?.invoke(fraction)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val fraction = if (size.width > 0) (change.position.x / size.width.toFloat()).coerceIn(0f, 1f) else 0f
                    currentOnSeek?.invoke(fraction)
                }
            }
    } else {
        modifier
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = interactionModifier
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(barHeight)
        ) {
            if (samples.isEmpty() || size.width <= 0f || size.height <= 0f) return@Canvas
            val count = samples.size
            val slotWidth = size.width / count.toFloat()
            val barWidth = (slotWidth * 0.56f).coerceIn(2.dp.toPx(), 4.5.dp.toPx())
            val centerY = size.height / 2f
            val maxBarH = size.height * 0.88f
            val minBarH = 3.5.dp.toPx().coerceAtMost(maxBarH)
            val cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)

            samples.forEachIndexed { idx, amp ->
                val xCenter = idx * slotWidth + slotWidth / 2f
                val barFraction = if (count > 1) idx.toFloat() / (count - 1).toFloat() else 1f
                val isPlayed = barFraction <= safeProgress
                val barH = (amp.coerceIn(0.1f, 1f) * maxBarH).coerceAtLeast(minBarH)
                drawRoundRect(
                    color = if (isPlayed) activeColor else inactiveColor,
                    topLeft = Offset(xCenter - barWidth / 2f, centerY - barH / 2f),
                    size = Size(barWidth, barH),
                    cornerRadius = cornerRadius
                )
            }

            if (showPlayhead) {
                val playheadX = (safeProgress * size.width).coerceIn(0f, size.width)
                drawCircle(
                    color = activeColor,
                    radius = 4.5.dp.toPx(),
                    center = Offset(playheadX, centerY)
                )
            }
        }
    }
}


