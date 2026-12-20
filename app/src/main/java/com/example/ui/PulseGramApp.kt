package com.example.ui

import android.Manifest
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.PublicProfile
import com.example.data.PulseGramRepository
import com.example.data.ThemePreferences
import com.example.data.UiState
import com.example.notifications.PulseNotificationHelper
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutUser
import com.example.ui.components.PulseAvatar
import com.example.ui.screens.CallOverlayScreen
import com.example.ui.screens.ChatThreadScreen
import com.example.ui.screens.ChatsTabScreen
import com.example.ui.screens.CreateStatusModal
import com.example.ui.screens.ExploreTabScreen
import com.example.ui.screens.FeedTabScreen
import com.example.ui.screens.FullScreenStatusViewer
import com.example.ui.screens.ProfileTabScreen
import com.example.ui.screens.StatusTabScreen
import com.example.ui.screens.UserProfileSheet
import com.example.ui.theme.PulseEmerald
import com.example.ui.theme.PulseGramTheme
import com.example.ui.theme.PulseViolet
import com.example.ui.theme.StoryRingColors
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first

enum class PulseTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    CHATS("Chats", Icons.AutoMirrored.Filled.Chat, Icons.AutoMirrored.Outlined.Chat),
    FEED("Feed", Icons.Filled.Home, Icons.Outlined.Home),
    STATUS("Status", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
    EXPLORE("Explore", Icons.Filled.Explore, Icons.Outlined.Explore),
    PROFILE("Profile", Icons.Filled.Person, Icons.Outlined.Person)
}

private tailrec fun Context?.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}

@Composable
fun AppContent(
    pendingNotificationChatId: String? = null,
    onPendingNotificationChatConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val themePreferences = remember(context) { ThemePreferences(context.applicationContext) }
    val persistedDarkTheme by themePreferences.darkThemeFlow.collectAsStateWithLifecycle(initialValue = true)

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    PulseGramTheme(darkTheme = persistedDarkTheme) {
        val user = currentUser
        if (user == null) {
            AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
        } else {
            val uid = user.uid
            key(uid) {
                PulseGramMainHost(
                    currentUserId = uid,
                    themePreferences = themePreferences,
                    pendingNotificationChatId = pendingNotificationChatId,
                    onPendingNotificationChatConsumed = onPendingNotificationChatConsumed
                )
            }
        }
    }
}

@Composable
private fun PulseGramMainHost(
    currentUserId: String,
    themePreferences: ThemePreferences,
    pendingNotificationChatId: String? = null,
    onPendingNotificationChatConsumed: () -> Unit = {}
) {
    val viewModel: PulseGramViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                PulseGramViewModel(
                    repository = PulseGramRepository(db),
                    currentUserId = currentUserId,
                    themePreferences = themePreferences,
                    appContext = app.applicationContext
                )
            }
        }
    )

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    val privateUserState by viewModel.privateUserState.collectAsStateWithLifecycle()
    val myPublicProfile by viewModel.myPublicProfileState.collectAsStateWithLifecycle()
    val directory by viewModel.directoryState.collectAsStateWithLifecycle()
    val followingIds by viewModel.followingIdsState.collectAsStateWithLifecycle()
    val followersProfiles by viewModel.followersProfilesState.collectAsStateWithLifecycle()
    val followingProfiles by viewModel.followingProfilesState.collectAsStateWithLifecycle()
    val savedPostIds by viewModel.savedPostIdsState.collectAsStateWithLifecycle()
    val chatsState by viewModel.chatsState.collectAsStateWithLifecycle()
    val postsState by viewModel.postsState.collectAsStateWithLifecycle()
    val statusesState by viewModel.statusesState.collectAsStateWithLifecycle()
    val activeChatId by viewModel.activeChatId.collectAsStateWithLifecycle()
    val activeMessagesState by viewModel.activeMessagesState.collectAsStateWithLifecycle()
    val activeCommentsState by viewModel.activeCommentsState.collectAsStateWithLifecycle()
    val isDarkTheme by viewModel.isDarkTheme.collectAsStateWithLifecycle()
    val ghostModeEnabled by viewModel.ghostModeEnabled.collectAsStateWithLifecycle()
    val biometricLockEnabled by viewModel.biometricLockEnabled.collectAsStateWithLifecycle()
    val callRelayConfig by viewModel.callRelayConfig.collectAsStateWithLifecycle()
    val blockedUsers by viewModel.blockedUsersState.collectAsStateWithLifecycle()
    val hasMoreMessages by viewModel.hasMoreMessages.collectAsStateWithLifecycle()
    val isLoadingMoreMessages by viewModel.isLoadingMoreMessages.collectAsStateWithLifecycle()
    val hasMorePosts by viewModel.hasMorePosts.collectAsStateWithLifecycle()
    val isLoadingMorePosts by viewModel.isLoadingMorePosts.collectAsStateWithLifecycle()
    val pendingMessages by viewModel.pendingMessages.collectAsStateWithLifecycle()
    val chatSearchMessages by viewModel.chatSearchMessages.collectAsStateWithLifecycle()
    val isSearchingChatHistory by viewModel.isSearchingChatHistory.collectAsStateWithLifecycle()
    val pinnedChatIds by viewModel.pinnedChatIdsState.collectAsStateWithLifecycle()
    val customTags by viewModel.customTagsState.collectAsStateWithLifecycle()
    val chatTagIds by viewModel.chatTagIdsState.collectAsStateWithLifecycle()
    val chatThemes by viewModel.chatThemesState.collectAsStateWithLifecycle()

    val recordingState by viewModel.recordingState.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val activeCall by viewModel.activeCallSessionState.collectAsStateWithLifecycle()
    val icePhase by viewModel.icePhase.collectAsStateWithLifecycle()
    val callDiagnosticNote by viewModel.callDiagnosticNote.collectAsStateWithLifecycle()
    val isCallMuted by viewModel.isCallMuted.collectAsStateWithLifecycle()
    val isCallSpeakerOn by viewModel.isCallSpeakerOn.collectAsStateWithLifecycle()
    val hasRemoteVideo by viewModel.hasRemoteVideo.collectAsStateWithLifecycle()
    val inAppBanner by viewModel.inAppBanner.collectAsStateWithLifecycle()

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            PulseNotificationHelper.ensureChannels(context)
        }
    }

    fun requestNotificationPermissionIfNeeded() {
        PulseNotificationHelper.ensureChannels(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val status = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            if (status != PackageManager.PERMISSION_GRANTED) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    var lockCheckedOnLaunch by remember { mutableStateOf(false) }
    var isAppLocked by rememberSaveable { mutableStateOf(false) }
    var wasBackgrounded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val initialLock = themePreferences.biometricLockFlow.first()
        if (initialLock) {
            isAppLocked = true
        }
        lockCheckedOnLaunch = true
        requestNotificationPermissionIfNeeded()
        FirebaseMessaging.getInstance().token
            .addOnSuccessListener { token ->
                if (!token.isNullOrBlank()) {
                    viewModel.saveFcmToken(token)
                }
            }
            .addOnFailureListener { err ->
                Log.w("PulseFCM", "Unable to fetch FCM registration token", err)
            }
    }

    DisposableEffect(lifecycleOwner, biometricLockEnabled) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    viewModel.onAppForeground()
                    if (wasBackgrounded && biometricLockEnabled) {
                        isAppLocked = true
                    }
                    wasBackgrounded = false
                }
                Lifecycle.Event.ON_STOP -> {
                    wasBackgrounded = true
                    PulseNotificationHelper.activeForegroundChatId = null
                    viewModel.onAppBackground()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            PulseNotificationHelper.activeForegroundChatId = null
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    var currentTab by rememberSaveable { mutableStateOf(PulseTab.CHATS) }
    var showCreateStatusModal by remember { mutableStateOf(false) }
    var viewerAuthorId by remember { mutableStateOf<String?>(null) }
    var inspectedUserProfile by remember { mutableStateOf<PublicProfile?>(null) }
    var pendingProfileCallPeer by remember { mutableStateOf<PublicProfile?>(null) }

    val profileCallAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val peer = pendingProfileCallPeer
        pendingProfileCallPeer = null
        if (granted && peer != null) {
            viewModel.startCall(peer, isVideo = false)
        } else if (!granted) {
            viewModel.emitToast("Microphone permission is required for voice calls")
        }
    }

    LaunchedEffect(Unit) {
        viewModel.toastEvents.collectLatest { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    if (!lockCheckedOnLaunch) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        }
        return
    }

    if (isAppLocked && biometricLockEnabled) {
        BiometricLockOverlay(
            onUnlocked = { isAppLocked = false },
            onDisableUnavailableLock = {
                viewModel.toggleBiometricLock(false)
                isAppLocked = false
            }
        )
        return
    }

    val privateUser = (privateUserState as? UiState.Success)?.data
    val chats = (chatsState as? UiState.Success)?.data.orEmpty()
    val posts = (postsState as? UiState.Success)?.data.orEmpty()
    val statuses = (statusesState as? UiState.Success)?.data.orEmpty()
    val activeMessages = (activeMessagesState as? UiState.Success)?.data.orEmpty()
    val activeComments = (activeCommentsState as? UiState.Success)?.data.orEmpty()

    val openChat = chats.firstOrNull { it.id == activeChatId }

    DisposableEffect(openChat?.id) {
        PulseNotificationHelper.activeForegroundChatId = openChat?.id
        onDispose {
            if (PulseNotificationHelper.activeForegroundChatId == openChat?.id) {
                PulseNotificationHelper.activeForegroundChatId = null
            }
        }
    }

    LaunchedEffect(pendingNotificationChatId, chatsState, lockCheckedOnLaunch, isAppLocked, biometricLockEnabled) {
        val targetChatId = pendingNotificationChatId?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        if (!lockCheckedOnLaunch || (isAppLocked && biometricLockEnabled)) return@LaunchedEffect
        val loadedChats = (chatsState as? UiState.Success)?.data ?: return@LaunchedEffect
        val targetChat = loadedChats.firstOrNull { it.id == targetChatId }
        if (targetChat != null) {
            currentTab = PulseTab.CHATS
            viewModel.openChat(targetChat, emptyList())
        }
        onPendingNotificationChatConsumed()
    }

    LaunchedEffect(openChat?.id, activeMessages, ghostModeEnabled) {
        val chat = openChat ?: return@LaunchedEffect
        viewModel.syncChatOpenedReceipts(chat, activeMessages)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (openChat != null) {
            ChatThreadScreen(
                chat = openChat,
                messages = activeMessages,
                pendingMessages = pendingMessages.filter { it.chatId == openChat.id },
                hasMoreMessages = hasMoreMessages,
                isLoadingMoreMessages = isLoadingMoreMessages,
                directory = directory,
                myProfile = myPublicProfile,
                currentUserId = currentUserId,
                ghostModeEnabled = ghostModeEnabled,
                recordingState = recordingState,
                playbackState = playbackState,
                onBack = { viewModel.closeChat() },
                onLoadMoreMessages = { viewModel.loadMoreMessages() },
                onTextChanged = { text -> viewModel.onComposerTextChanged(openChat.id, text) },
                onSendMessage = { text, imgB64, replyId, replyPreview ->
                    viewModel.sendMessage(openChat, text, imgB64, replyId, replyPreview)
                },
                onRetryPendingMessage = { pending ->
                    viewModel.sendMessage(
                        chat = openChat,
                        text = pending.text,
                        imageBase64 = pending.imageBase64.ifBlank { null },
                        replyToId = pending.replyToId.ifBlank { null },
                        replyPreview = pending.replyPreview.ifBlank { null },
                        retryLocalId = pending.localId
                    )
                },
                onDismissPendingMessage = { localId -> viewModel.dismissPendingMessage(localId) },
                onStartVoiceRecording = { replyId, replyPreview ->
                    viewModel.startVoiceRecording(openChat, replyId, replyPreview)
                },
                onStopAndSendVoiceNote = { replyId, replyPreview ->
                    viewModel.stopAndSendVoiceNote(openChat, replyId, replyPreview)
                },
                onCancelVoiceRecording = { viewModel.cancelVoiceRecording() },
                onToggleVoicePlayback = { msg -> viewModel.toggleVoicePlayback(msg) },
                onCycleVoiceSpeed = { viewModel.cycleVoicePlaybackSpeed() },
                onCycleVoiceFilter = { viewModel.cycleVoiceFilter() },
                onStartCall = { peer, isVideo -> viewModel.startCall(peer, isVideo) },
                onToggleReaction = { msg, emoji -> viewModel.toggleReaction(openChat.id, msg, emoji) },
                onDeleteMessage = { msgId -> viewModel.deleteMessage(openChat.id, msgId) },
                onOpenUserProfile = { peer -> inspectedUserProfile = peer },
                allChats = chats,
                onForwardMessage = { msg, targets, onDone ->
                    viewModel.forwardMessage(msg, targets) { onDone() }
                },
                onAddGroupMembers = { members, onDone ->
                    viewModel.addGroupMembers(openChat, members, onDone)
                },
                onRemoveGroupMember = { memberId -> viewModel.removeGroupMember(openChat, memberId) },
                onRenameGroup = { newName, onDone -> viewModel.renameGroup(openChat, newName, onDone) },
                onLeaveGroup = { viewModel.leaveGroup(openChat) },
                chatThemeConfig = chatThemes[openChat.id] ?: com.example.data.ChatThemeConfig(),
                isDarkTheme = isDarkTheme,
                onUpdateChatTheme = { cfg -> viewModel.updateChatTheme(openChat.id, cfg) },
                onToast = { viewModel.emitToast(it) }
            )
        } else {
            val unreadTotal = chats.sumOf { it.unreadBy[currentUserId] ?: 0L }.toInt()
            val unseenStatusAuthors = statuses
                .filter { it.authorId != currentUserId && currentUserId !in it.viewerIds }
                .map { it.authorId }
                .distinct()
                .size

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 600.dp

                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    contentWindowInsets = WindowInsets.navigationBars,
                    bottomBar = {
                        if (!useRail) {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                                tonalElevation = 4.dp
                            ) {
                                PulseTab.entries.forEach { tab ->
                                    val selected = currentTab == tab
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { currentTab = tab },
                                        icon = {
                                            TabIconWithBadge(
                                                tab = tab,
                                                selected = selected,
                                                unreadChats = unreadTotal,
                                                unseenStories = unseenStatusAuthors
                                            )
                                        },
                                        label = { Text(tab.label, maxLines = 1) },
                                        modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (useRail) {
                            NavigationRail(
                                containerColor = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxHeight()
                            ) {
                                PulseTab.entries.forEach { tab ->
                                    val selected = currentTab == tab
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { currentTab = tab },
                                        icon = {
                                            TabIconWithBadge(
                                                tab = tab,
                                                selected = selected,
                                                unreadChats = unreadTotal,
                                                unseenStories = unseenStatusAuthors
                                            )
                                        },
                                        label = { Text(tab.label) },
                                        modifier = Modifier.testTag("rail_tab_${tab.name.lowercase()}")
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            val isInitialLoading = chatsState is UiState.Loading &&
                                postsState is UiState.Loading &&
                                privateUserState is UiState.Loading

                            if (isInitialLoading) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .widthIn(max = 720.dp)
                                ) {
                                    when (currentTab) {
                                        PulseTab.CHATS -> ChatsTabScreen(
                                            myProfile = myPublicProfile,
                                            chats = chats,
                                            directory = directory,
                                            statuses = statuses,
                                            currentUserId = currentUserId,
                                            ghostModeEnabled = ghostModeEnabled,
                                            onToggleDarkTheme = { viewModel.toggleDarkTheme(it) },
                                            pinnedChatIds = pinnedChatIds,
                                            customTags = customTags,
                                            chatTagIds = chatTagIds,
                                            chatThemes = chatThemes,
                                            isDarkTheme = isDarkTheme,
                                            cachedMessagesByChat = chatSearchMessages,
                                            isSearchingMessages = isSearchingChatHistory,
                                            onSearchQueryChanged = { query ->
                                                viewModel.onChatSearchQueryChanged(query, chats)
                                            },
                                            onTogglePinChat = { chat ->
                                                viewModel.togglePinChat(chat, chats)
                                            },
                                            onCreateTag = { label, colorIdx, chatId ->
                                                viewModel.createCustomTag(label, colorIdx, chatId)
                                            },
                                            onDeleteTag = { tagId ->
                                                viewModel.deleteCustomTag(tagId)
                                            },
                                            onToggleTagOnChat = { chatId, tagId ->
                                                viewModel.toggleTagOnChat(chatId, tagId)
                                            },
                                            onUpdateChatTheme = { chatId, cfg ->
                                                viewModel.updateChatTheme(chatId, cfg)
                                            },
                                            onToast = { viewModel.emitToast(it) },
                                            onToggleGhostMode = { viewModel.toggleGhostMode(it) },
                                            onOpenChat = { chat -> viewModel.openChat(chat, activeMessages) },
                                            onStartDirectChat = { peer ->
                                                viewModel.startDirectChat(peer) {}
                                            },
                                            onCreateGroupChat = { name, members, avatarB64, onDone ->
                                                viewModel.createGroupChat(name, members, avatarB64) {
                                                    onDone()
                                                }
                                            },
                                            onAddStatusClick = { showCreateStatusModal = true },
                                            onOpenAuthorStatuses = { authorId -> viewerAuthorId = authorId }
                                        )

                                        PulseTab.FEED -> FeedTabScreen(
                                            myProfile = myPublicProfile,
                                            posts = posts,
                                            statuses = statuses,
                                            directory = directory,
                                            savedPostIds = savedPostIds,
                                            currentUserId = currentUserId,
                                            ghostModeEnabled = ghostModeEnabled,
                                            activeComments = activeComments,
                                            onToggleGhostMode = { viewModel.toggleGhostMode(it) },
                                            onToggleLike = { viewModel.toggleLike(it) },
                                            onToggleSave = { post, saved -> viewModel.toggleSave(post.id, saved) },
                                            onDeletePost = { postId -> viewModel.deletePost(postId) },
                                            onOpenComments = { viewModel.openComments(it.id) },
                                            onCloseComments = { viewModel.closeComments() },
                                            onSubmitComment = { post, text, onDone ->
                                                viewModel.addComment(post, text, onDone)
                                            },
                                            onCreatePost = { caption, location, b64, onDone ->
                                                viewModel.createPost(caption, location, b64, onDone)
                                            },
                                            onAddStatusClick = { showCreateStatusModal = true },
                                            onOpenAuthorStatuses = { authorId -> viewerAuthorId = authorId },
                                            onOpenUserProfile = { peer -> inspectedUserProfile = peer },
                                            hasMorePosts = hasMorePosts,
                                            isLoadingMorePosts = isLoadingMorePosts,
                                            onLoadMorePosts = { viewModel.loadMorePosts() }
                                        )

                                        PulseTab.STATUS -> StatusTabScreen(
                                            myProfile = myPublicProfile,
                                            statuses = statuses,
                                            directory = directory,
                                            currentUserId = currentUserId,
                                            ghostModeEnabled = ghostModeEnabled,
                                            onToggleGhostMode = { viewModel.toggleGhostMode(it) },
                                            onCreateStatusClick = { showCreateStatusModal = true },
                                            onOpenAuthorStatuses = { authorId -> viewerAuthorId = authorId }
                                        )

                                        PulseTab.EXPLORE -> ExploreTabScreen(
                                            myProfile = myPublicProfile,
                                            directory = directory,
                                            posts = posts,
                                            followingIds = followingIds,
                                            savedPostIds = savedPostIds,
                                            currentUserId = currentUserId,
                                            ghostModeEnabled = ghostModeEnabled,
                                            onToggleFollow = { viewModel.toggleFollow(it) },
                                            onMessageUser = { peer ->
                                                currentTab = PulseTab.CHATS
                                                viewModel.startDirectChat(peer) {}
                                            },
                                            onToggleLike = { viewModel.toggleLike(it) },
                                            onToggleSave = { post, saved -> viewModel.toggleSave(post.id, saved) },
                                            onDeletePost = { postId -> viewModel.deletePost(postId) },
                                            onOpenUserProfile = { peer -> inspectedUserProfile = peer },
                                            hasMorePosts = hasMorePosts,
                                            isLoadingMorePosts = isLoadingMorePosts,
                                            onLoadMorePosts = { viewModel.loadMorePosts() }
                                        )

                                        PulseTab.PROFILE -> ProfileTabScreen(
                                            privateUser = privateUser,
                                            myProfile = myPublicProfile,
                                            posts = posts,
                                            savedPostIds = savedPostIds,
                                            followersProfiles = followersProfiles,
                                            followingProfiles = followingProfiles,
                                            followingIds = followingIds,
                                            blockedUsers = blockedUsers,
                                            callRelayConfig = callRelayConfig,
                                            currentUserId = currentUserId,
                                            isDarkTheme = isDarkTheme,
                                            ghostModeEnabled = ghostModeEnabled,
                                            biometricLockEnabled = biometricLockEnabled,
                                            onToggleDarkTheme = { viewModel.toggleDarkTheme(it) },
                                            onToggleGhostMode = { viewModel.toggleGhostMode(it) },
                                            onToggleBiometricLock = { viewModel.toggleBiometricLock(it) },
                                            onRequestNotificationPermission = { requestNotificationPermissionIfNeeded() },
                                            onSaveCallRelayConfig = { viewModel.saveCallRelayConfig(it) },
                                            onUnblockUser = { viewModel.unblockUser(it) },
                                            onCheckUsernameAvailable = { handle, cb ->
                                                viewModel.checkUsernameAvailable(handle, cb)
                                            },
                                            onShowMessage = { viewModel.emitToast(it) },
                                            onToggleFollow = { viewModel.toggleFollow(it) },
                                            onMessageUser = { peer ->
                                                currentTab = PulseTab.CHATS
                                                viewModel.startDirectChat(peer) {}
                                            },
                                            onUpdateProfile = { name, username, bio, about, avatarB64, bannerB64, onDone ->
                                                viewModel.updateProfile(
                                                    name,
                                                    username,
                                                    bio,
                                                    about,
                                                    avatarB64,
                                                    bannerB64,
                                                    onDone
                                                )
                                            },
                                            onDeleteAccount = {
                                                viewModel.deleteAccount {
                                                    signOutUser(credentialManager, scope)
                                                }
                                            },
                                            onSignOut = {
                                                signOutUser(credentialManager, scope)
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

        // Animated in-app pop-up notification banner for incoming messages
        AnimatedVisibility(
            visible = inAppBanner != null && activeCall == null,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            inAppBanner?.let { banner ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 520.dp)
                        .clickable {
                            val targetChat = chats.firstOrNull { it.id == banner.chatId }
                            if (targetChat != null) {
                                currentTab = PulseTab.CHATS
                                viewModel.openChat(targetChat, emptyList())
                            }
                            viewModel.dismissInAppBanner()
                        }
                        .testTag("in_app_notification_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PulseAvatar(
                            name = banner.title,
                            colorSeed = banner.colorSeed,
                            avatarBase64 = banner.avatarBase64,
                            size = 40.dp
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = banner.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = banner.body,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { viewModel.dismissInAppBanner() }) {
                            Icon(Icons.Filled.Close, contentDescription = "Dismiss notification")
                        }
                    }
                }
            }
        }

        // 1-on-1 WebRTC Voice & Video Call Overlay
        activeCall?.let { call ->
            CallOverlayScreen(
                call = call,
                currentUserId = currentUserId,
                webRtcCallManager = viewModel.webRtcCallManager,
                icePhase = icePhase,
                diagnosticNote = callDiagnosticNote,
                isMuted = isCallMuted,
                isSpeakerOn = isCallSpeakerOn,
                hasRemoteVideo = hasRemoteVideo,
                onAccept = { viewModel.acceptIncomingCall(call) },
                onDeclineOrEnd = { viewModel.declineOrEndCall(call) },
                onToggleMute = { viewModel.toggleCallMute() },
                onToggleSpeaker = { viewModel.toggleCallSpeaker() },
                onSwitchCamera = { viewModel.switchCallCamera() }
            )
        }
    }

    if (showCreateStatusModal) {
        CreateStatusModal(
            onDismiss = { showCreateStatusModal = false },
            onPublish = { textStatus, textContent, gradIdx, fontIdx, imgB64, caption ->
                viewModel.createStatus(
                    textStatus = textStatus,
                    textContent = textContent,
                    gradientIndex = gradIdx,
                    fontStyleIndex = fontIdx,
                    imageBase64 = imgB64,
                    caption = caption
                ) {
                    showCreateStatusModal = false
                }
            }
        )
    }

    viewerAuthorId?.let { authorId ->
        FullScreenStatusViewer(
            statuses = statuses,
            initialAuthorId = authorId,
            currentUserId = currentUserId,
            ghostModeEnabled = ghostModeEnabled,
            directory = directory,
            onDismiss = { viewerAuthorId = null },
            onMarkViewed = { status -> viewModel.markStatusViewed(status) },
            onToggleReaction = { status, emoji -> viewModel.toggleStatusReaction(status, emoji) },
            onDeleteStatus = { statusId, onDeleted -> viewModel.deleteStatus(statusId, onDeleted) },
            onReplyToStatus = { status, reply ->
                viewModel.replyToStatus(status, reply) { chatId ->
                    viewerAuthorId = null
                    currentTab = PulseTab.CHATS
                    chats.firstOrNull { it.id == chatId }?.let { viewModel.openChat(it, emptyList()) }
                }
            }
        )
    }

    inspectedUserProfile?.let { target ->
        val freshTarget = directory.firstOrNull { it.userId == target.userId } ?: target
        val targetPosts = remember(posts, freshTarget.userId) {
            posts.filter { it.authorId == freshTarget.userId }
        }
        UserProfileSheet(
            user = freshTarget,
            posts = targetPosts,
            isFollowing = freshTarget.userId in followingIds,
            isSelf = freshTarget.userId == currentUserId,
            ghostModeEnabled = ghostModeEnabled,
            onDismiss = { inspectedUserProfile = null },
            onToggleFollow = { viewModel.toggleFollow(freshTarget) },
            onMessageClick = {
                inspectedUserProfile = null
                currentTab = PulseTab.CHATS
                viewModel.startDirectChat(freshTarget) {}
            },
            onCallClick = {
                inspectedUserProfile = null
                val audioGranted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (audioGranted) {
                    viewModel.startCall(freshTarget, isVideo = false)
                } else {
                    pendingProfileCallPeer = freshTarget
                    profileCallAudioLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            },
            onBlockClick = {
                viewModel.blockUser(freshTarget) {
                    inspectedUserProfile = null
                }
            },
            onReportSubmit = { reason ->
                viewModel.submitReport("user", freshTarget.userId, reason) {
                    inspectedUserProfile = null
                }
            }
        )
    }
}

@Composable
private fun BiometricLockOverlay(
    onUnlocked: () -> Unit,
    onDisableUnavailableLock: () -> Unit
) {
    val context = LocalContext.current
    var authError by remember { mutableStateOf<String?>(null) }
    val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
        BiometricManager.Authenticators.BIOMETRIC_WEAK or
        BiometricManager.Authenticators.DEVICE_CREDENTIAL

    fun launchPrompt() {
        val activity = context.findFragmentActivity() ?: run {
            authError = "Unable to access biometric prompt from current window."
            return
        }
        val canAuth = BiometricManager.from(context).canAuthenticate(authenticators)
        if (canAuth != BiometricManager.BIOMETRIC_SUCCESS) {
            onDisableUnavailableLock()
            return
        }
        val executor = ContextCompat.getMainExecutor(context)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onUnlocked()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    authError = errString.toString()
                }

                override fun onAuthenticationFailed() {
                    authError = "Not recognized — try again"
                }
            }
        )
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock PulseGram")
            .setSubtitle("Verify your identity to view chats, stories, and feed")
            .setAllowedAuthenticators(authenticators)
            .build()
        prompt.authenticate(promptInfo)
    }

    LaunchedEffect(Unit) {
        launchPrompt()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.surfaceContainer,
                        MaterialTheme.colorScheme.background
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .clip(CircleShape)
                        .border(2.5.dp, Brush.sweepGradient(StoryRingColors), CircleShape)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(PulseEmerald.copy(alpha = 0.22f), PulseViolet.copy(alpha = 0.28f))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = "PulseGram Locked",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(34.dp)
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                Text(
                    text = "PulseGram Locked",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Authenticate with your fingerprint, face, or device PIN to access your messages and feed.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                if (authError != null) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = authError ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                Button(
                    onClick = {
                        authError = null
                        launchPrompt()
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("biometric_unlock_button")
                ) {
                    Icon(Icons.Filled.Fingerprint, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Unlock PulseGram", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun TabIconWithBadge(
    tab: PulseTab,
    selected: Boolean,
    unreadChats: Int,
    unseenStories: Int
) {
    val icon = if (selected) tab.selectedIcon else tab.unselectedIcon
    when {
        tab == PulseTab.CHATS && unreadChats > 0 -> {
            BadgedBox(badge = { Badge { Text(unreadChats.toString()) } }) {
                Icon(icon, contentDescription = tab.label)
            }
        }
        tab == PulseTab.STATUS && unseenStories > 0 -> {
            BadgedBox(badge = { Badge { Text(unseenStories.toString()) } }) {
                Icon(icon, contentDescription = tab.label)
            }
        }
        else -> Icon(icon, contentDescription = tab.label)
    }
}
