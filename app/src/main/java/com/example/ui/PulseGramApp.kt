package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.PulseGramRepository
import com.example.data.ThemePreferences
import com.example.data.UiState
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutUser
import com.example.ui.screens.ChatThreadScreen
import com.example.ui.screens.ChatsTabScreen
import com.example.ui.screens.CreateStatusModal
import com.example.ui.screens.ExploreTabScreen
import com.example.ui.screens.FeedTabScreen
import com.example.ui.screens.FullScreenStatusViewer
import com.example.ui.screens.ProfileTabScreen
import com.example.ui.screens.StatusTabScreen
import com.example.ui.theme.PulseGramTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.collectLatest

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

@Composable
fun AppContent() {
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
                    themePreferences = themePreferences
                )
            }
        }
    }
}

@Composable
private fun PulseGramMainHost(
    currentUserId: String,
    themePreferences: ThemePreferences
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
                    themePreferences = themePreferences
                )
            }
        }
    )

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    val profileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val contactsState by viewModel.contactsState.collectAsStateWithLifecycle()
    val chatsState by viewModel.chatsState.collectAsStateWithLifecycle()
    val postsState by viewModel.postsState.collectAsStateWithLifecycle()
    val statusesState by viewModel.statusesState.collectAsStateWithLifecycle()
    val activeChatId by viewModel.activeChatId.collectAsStateWithLifecycle()
    val activeMessagesState by viewModel.activeMessagesState.collectAsStateWithLifecycle()
    val activeCommentsState by viewModel.activeCommentsState.collectAsStateWithLifecycle()
    val isDarkTheme by viewModel.isDarkTheme.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(PulseTab.CHATS) }
    var showCreateStatusModal by remember { mutableStateOf(false) }
    var viewerAuthorId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        viewModel.toastEvents.collectLatest { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val profile = (profileState as? UiState.Success)?.data
    val contacts = (contactsState as? UiState.Success)?.data.orEmpty()
    val chats = (chatsState as? UiState.Success)?.data.orEmpty()
    val posts = (postsState as? UiState.Success)?.data.orEmpty()
    val statuses = (statusesState as? UiState.Success)?.data.orEmpty()
    val activeMessages = (activeMessagesState as? UiState.Success)?.data.orEmpty()
    val activeComments = (activeCommentsState as? UiState.Success)?.data.orEmpty()

    val openChat = chats.firstOrNull { it.id == activeChatId }

    LaunchedEffect(activeChatId, activeMessages) {
        val chatId = activeChatId ?: return@LaunchedEffect
        viewModel.markMessagesSeenIfOpen(chatId, activeMessages)
    }

    if (openChat != null) {
        ChatThreadScreen(
            chat = openChat,
            messages = activeMessages,
            currentUserId = currentUserId,
            onBack = { viewModel.closeChat() },
            onSendMessage = { text, imgB64, replyId, replyPreview ->
                viewModel.sendMessage(openChat, text, imgB64, replyId, replyPreview)
            },
            onToggleReaction = { msg, emoji -> viewModel.toggleReaction(openChat.id, msg, emoji) },
            onDeleteMessage = { msgId -> viewModel.deleteMessage(openChat.id, msgId) },
            onToast = { viewModel.emitToast(it) }
        )
    } else {
        val unreadTotal = chats.sumOf { it.unreadCount }.toInt()
        val unseenStatusAuthors = statuses
            .filter { it.authorId != currentUserId && !it.viewedByMe }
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
                            profileState is UiState.Loading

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
                                        profile = profile,
                                        chats = chats,
                                        contacts = contacts,
                                        statuses = statuses,
                                        currentUserId = currentUserId,
                                        onOpenChat = { chat -> viewModel.openChat(chat.id, activeMessages) },
                                        onStartChatWithContact = { contact ->
                                            viewModel.startChatWithContact(contact) {}
                                        },
                                        onAddStatusClick = { showCreateStatusModal = true },
                                        onOpenAuthorStatuses = { authorId -> viewerAuthorId = authorId }
                                    )

                                    PulseTab.FEED -> FeedTabScreen(
                                        profile = profile,
                                        posts = posts,
                                        statuses = statuses,
                                        currentUserId = currentUserId,
                                        activeComments = activeComments,
                                        onToggleLike = { viewModel.toggleLike(it) },
                                        onToggleSave = { viewModel.toggleSave(it) },
                                        onOpenComments = { viewModel.openComments(it.id) },
                                        onCloseComments = { viewModel.closeComments() },
                                        onSubmitComment = { post, text, onDone ->
                                            if (profile != null) {
                                                viewModel.addComment(post, profile, text, onDone)
                                            }
                                        },
                                        onCreatePost = { caption, location, b64, drawableKey, onDone ->
                                            if (profile != null) {
                                                viewModel.createPost(profile, caption, location, b64, drawableKey, onDone)
                                            }
                                        },
                                        onAddStatusClick = { showCreateStatusModal = true },
                                        onOpenAuthorStatuses = { authorId -> viewerAuthorId = authorId }
                                    )

                                    PulseTab.STATUS -> StatusTabScreen(
                                        profile = profile,
                                        statuses = statuses,
                                        currentUserId = currentUserId,
                                        onCreateStatusClick = { showCreateStatusModal = true },
                                        onOpenAuthorStatuses = { authorId -> viewerAuthorId = authorId }
                                    )

                                    PulseTab.EXPLORE -> ExploreTabScreen(
                                        contacts = contacts,
                                        posts = posts,
                                        onToggleFollow = { contact ->
                                            viewModel.toggleFollow(contact, profile?.followingCount ?: 0L)
                                        },
                                        onMessageContact = { contact ->
                                            currentTab = PulseTab.CHATS
                                            viewModel.startChatWithContact(contact) {}
                                        },
                                        onToggleLike = { viewModel.toggleLike(it) },
                                        onToggleSave = { viewModel.toggleSave(it) }
                                    )

                                    PulseTab.PROFILE -> ProfileTabScreen(
                                        profile = profile,
                                        posts = posts,
                                        currentUserId = currentUserId,
                                        isDarkTheme = isDarkTheme,
                                        onToggleDarkTheme = { viewModel.toggleDarkTheme(it) },
                                        onUpdateProfile = { name, username, bio, about, avatarB64, onDone ->
                                            viewModel.updateProfile(name, username, bio, about, avatarB64, onDone)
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

    if (showCreateStatusModal && profile != null) {
        CreateStatusModal(
            onDismiss = { showCreateStatusModal = false },
            onPublish = { textStatus, textContent, gradIdx, fontIdx, imgB64, caption ->
                viewModel.createStatus(
                    profile = profile,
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
            myDisplayName = profile?.displayName ?: "You",
            onDismiss = { viewerAuthorId = null },
            onMarkViewed = { status, viewerName -> viewModel.markStatusViewed(status, viewerName) },
            onReplyToStatus = { status, reply ->
                viewModel.replyToStatus(status, contacts, reply) { chatId ->
                    viewerAuthorId = null
                    currentTab = PulseTab.CHATS
                    viewModel.openChat(chatId, emptyList())
                }
            }
        )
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
