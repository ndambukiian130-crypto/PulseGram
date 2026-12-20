package com.example.ui

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BlockedUser
import com.example.data.CallHistoryBackup
import com.example.data.CallRelayConfig
import com.example.data.CallSession
import com.example.data.ChatMessage
import com.example.data.ChatTag
import com.example.data.ChatThemeConfig
import com.example.data.ChatThread
import com.example.data.CursorPage
import com.example.data.CursorPaginationMerger
import com.example.data.FeedPost
import com.example.data.FirestoreInlineMediaAdapter
import com.example.data.IceCandidateDoc
import com.example.data.InAppNotificationBanner
import com.example.data.MediaUploadAdapter
import com.example.data.PendingMessage
import com.example.data.PostComment
import com.example.data.PrivateUser
import com.example.data.PublicProfile
import com.example.data.PulseGramRepository
import com.example.data.StatusStory
import com.example.data.ThemePreferences
import com.example.data.UiState
import com.example.data.VoiceAudioManager
import com.example.data.VoicePlaybackState
import com.example.data.VoiceRecordingState
import com.example.data.WebRtcCallManager
import com.example.data.WebRtcIcePhase
import com.example.notifications.HttpPushNotificationSender
import com.example.notifications.PulseNotificationHelper
import com.example.notifications.PushNotificationPayload
import com.example.notifications.PushNotificationSender
import com.example.notifications.RecipientTokenResolver
import com.example.notifications.RelayPingResult
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.webrtc.IceCandidate
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class PulseGramViewModel(
    private val repository: PulseGramRepository,
    val currentUserId: String,
    private val themePreferences: ThemePreferences,
    appContext: Context,
    private val mediaUploadAdapter: MediaUploadAdapter = FirestoreInlineMediaAdapter(),
    private val pushNotificationSender: PushNotificationSender = HttpPushNotificationSender(),
    private val recipientTokenResolver: RecipientTokenResolver = RecipientTokenResolver { uid ->
        repository.getRecipientFcmToken(uid)
    }
) : ViewModel() {

    private val appCtx = appContext.applicationContext
    private val voiceAudioManager = VoiceAudioManager(appCtx, viewModelScope)
    val webRtcCallManager = WebRtcCallManager(appCtx)

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastEvents: SharedFlow<String> = _toastEvents.asSharedFlow()

    private val _activeChatId = MutableStateFlow<String?>(null)
    val activeChatId: StateFlow<String?> = _activeChatId.asStateFlow()

    private val _activeCommentsPostId = MutableStateFlow<String?>(null)
    val activeCommentsPostId: StateFlow<String?> = _activeCommentsPostId.asStateFlow()

    private val _inAppBanner = MutableStateFlow<InAppNotificationBanner?>(null)
    val inAppBanner: StateFlow<InAppNotificationBanner?> = _inAppBanner.asStateFlow()

    val isDarkTheme: StateFlow<Boolean> = themePreferences.darkThemeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), true)

    val biometricLockEnabled: StateFlow<Boolean> = themePreferences.biometricLockFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), false)

    val ghostModeEnabled: StateFlow<Boolean> = themePreferences.ghostModeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), false)

    val callRelayConfig: StateFlow<CallRelayConfig> = themePreferences.callRelayConfigFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), CallRelayConfig())

    private val _olderMessages = MutableStateFlow<List<ChatMessage>>(emptyList())
    private val _olderMessagesCursor = MutableStateFlow<DocumentSnapshot?>(null)
    private val _olderMessagesHasMore = MutableStateFlow<Boolean?>(null)
    private val _isLoadingMoreMessages = MutableStateFlow(false)
    val isLoadingMoreMessages: StateFlow<Boolean> = _isLoadingMoreMessages.asStateFlow()
    private var latestHeadMessagePage = CursorPage<ChatMessage>()
    private var messagePaginationGeneration = 0L

    private val _olderPosts = MutableStateFlow<List<FeedPost>>(emptyList())
    private val _olderPostsCursor = MutableStateFlow<DocumentSnapshot?>(null)
    private val _olderPostsHasMore = MutableStateFlow<Boolean?>(null)
    private val _isLoadingMorePosts = MutableStateFlow(false)
    val isLoadingMorePosts: StateFlow<Boolean> = _isLoadingMorePosts.asStateFlow()
    private var latestHeadPostsPage = CursorPage<FeedPost>()

    private val _pendingMessages = MutableStateFlow<List<PendingMessage>>(emptyList())
    val pendingMessages: StateFlow<List<PendingMessage>> = _pendingMessages.asStateFlow()

    private val _chatSearchMessages = MutableStateFlow<Map<String, List<ChatMessage>>>(emptyMap())
    val chatSearchMessages: StateFlow<Map<String, List<ChatMessage>>> = _chatSearchMessages.asStateFlow()

    private val _isSearchingChatHistory = MutableStateFlow(false)
    val isSearchingChatHistory: StateFlow<Boolean> = _isSearchingChatHistory.asStateFlow()

    private val chatSearchFetchedAtMs = mutableMapOf<String, Long>()
    private var chatSearchJob: Job? = null

    val recordingState: StateFlow<VoiceRecordingState> = voiceAudioManager.recordingState
    val playbackState: StateFlow<VoicePlaybackState> = voiceAudioManager.playbackState

    val icePhase: StateFlow<WebRtcIcePhase> = webRtcCallManager.icePhase
    val callDiagnosticNote: StateFlow<String> = webRtcCallManager.diagnosticNote
    val isCallMuted: StateFlow<Boolean> = webRtcCallManager.isMuted
    val isCallSpeakerOn: StateFlow<Boolean> = webRtcCallManager.isSpeakerOn
    val hasRemoteVideo: StateFlow<Boolean> = webRtcCallManager.hasRemoteVideo
    val isCameraOff: StateFlow<Boolean> = webRtcCallManager.isCameraOff
    val isFrontCamera: StateFlow<Boolean> = webRtcCallManager.isFrontCamera

    private var typingClearJob: Job? = null
    private var lastTypingSentMs: Long = 0L
    private var bannerAutoHideJob: Job? = null

    private var initializedChatBaseline = false
    private val knownChatSnapshots = mutableMapOf<String, Long>()
    private var pendingFcmToken: String? = null
    private var workspaceReady = false

    private val _dismissedCallIds = MutableStateFlow<Set<String>>(emptySet())
    private val appliedIceIds = mutableSetOf<String>()
    private var appliedAnswerForCallId: String? = null
    private var iceObserverJob: Job? = null
    private var activeIceCallId: String? = null
    private var ringTimeoutJob: Job? = null
    private val loggedCallIds = mutableSetOf<String>()

    private fun <T> Flow<T>.toUiStateFlow(tagLabel: String): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing $tagLabel", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load $tagLabel"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val privateUserState: StateFlow<UiState<PrivateUser?>> =
        repository.observePrivateUser(currentUserId).toUiStateFlow("private_user")

    val pinnedChatIdsState: StateFlow<List<String>> = privateUserState
        .map { state ->
            (state as? UiState.Success)?.data?.pinnedChatIds
                ?.distinct()
                ?.take(PulseGramRepository.MAX_PINNED_CHATS)
                .orEmpty()
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val customTagsState: StateFlow<List<ChatTag>> = privateUserState
        .map { state ->
            (state as? UiState.Success)?.data?.customTags
                ?.distinctBy { it.id }
                ?.take(PulseGramRepository.MAX_CUSTOM_TAGS)
                .orEmpty()
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val chatTagIdsState: StateFlow<Map<String, List<String>>> = privateUserState
        .map { state ->
            (state as? UiState.Success)?.data?.chatTagIds.orEmpty()
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyMap())

    val chatThemesState: StateFlow<Map<String, ChatThemeConfig>> = privateUserState
        .map { state ->
            (state as? UiState.Success)?.data?.chatThemes.orEmpty()
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyMap())

    val allPublicProfilesState: StateFlow<UiState<List<PublicProfile>>> =
        repository.observePublicProfiles(currentUserId).toUiStateFlow("public_profiles")

    val myPublicProfileState: StateFlow<PublicProfile?> = allPublicProfilesState
        .map { state ->
            (state as? UiState.Success)?.data?.firstOrNull { it.userId == currentUserId }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    val blockedUsersState: StateFlow<List<BlockedUser>> =
        repository.observeBlockedUsers(currentUserId)
            .catch { emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val blockedUidsState: StateFlow<Set<String>> = blockedUsersState
        .map { list -> list.map { it.blockedUid }.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptySet())

    val directoryState: StateFlow<List<PublicProfile>> = combine(
        allPublicProfilesState,
        blockedUidsState
    ) { state, blocked ->
        (state as? UiState.Success)?.data
            ?.filter { it.userId != currentUserId && it.userId !in blocked }
            .orEmpty()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val followingIdsState: StateFlow<Set<String>> =
        repository.observeFollowingIds(currentUserId)
            .catch { emit(emptySet()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptySet())

    val followerIdsState: StateFlow<Set<String>> =
        repository.observeFollowerIds(currentUserId)
            .catch { emit(emptySet()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptySet())

    val followersProfilesState: StateFlow<List<PublicProfile>> = combine(
        followerIdsState,
        allPublicProfilesState
    ) { followerIds, profilesUi ->
        val profiles = (profilesUi as? UiState.Success)?.data.orEmpty().associateBy { it.userId }
        followerIds.mapNotNull { uid -> profiles[uid] }.sortedBy { it.displayName.lowercase() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val followingProfilesState: StateFlow<List<PublicProfile>> = combine(
        followingIdsState,
        allPublicProfilesState
    ) { followingIds, profilesUi ->
        val profiles = (profilesUi as? UiState.Success)?.data.orEmpty().associateBy { it.userId }
        followingIds.mapNotNull { uid -> profiles[uid] }.sortedBy { it.displayName.lowercase() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val savedPostIdsState: StateFlow<Set<String>> =
        repository.observeSavedPostIds(currentUserId)
            .catch { emit(emptySet()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptySet())

    val chatsState: StateFlow<UiState<List<ChatThread>>> =
        repository.observeChats(currentUserId).toUiStateFlow("chats")

    private val headPostsPageState: StateFlow<UiState<CursorPage<FeedPost>>> =
        run {
            var previousHeadItems: List<FeedPost> = emptyList()
            repository.observeLatestPostsPage(currentUserId)
                .map<CursorPage<FeedPost>, UiState<CursorPage<FeedPost>>> { page ->
                    if (previousHeadItems.isNotEmpty() && _olderPosts.value.isNotEmpty()) {
                        _olderPosts.value = CursorPaginationMerger.preserveEvictedHeadPosts(
                            previousHead = previousHeadItems,
                            currentHead = page.items,
                            currentOlder = _olderPosts.value,
                            pageSize = PulseGramRepository.POST_PAGE_SIZE.toInt()
                        )
                    }
                    previousHeadItems = page.items
                    latestHeadPostsPage = page
                    UiState.Success(page)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    emit(UiState.Error((firestoreError ?: error).localizedMessage ?: "Failed to load posts"))
                }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)
        }

    val hasMorePosts: StateFlow<Boolean> = combine(
        headPostsPageState,
        _olderPostsHasMore
    ) { headUi, olderHasMore ->
        when {
            olderHasMore != null -> olderHasMore
            headUi is UiState.Success -> headUi.data.hasMore
            else -> false
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), false)

    val postsState: StateFlow<UiState<List<FeedPost>>> = combine(
        headPostsPageState,
        _olderPosts,
        blockedUidsState
    ) { headUi, older, blocked ->
        when (headUi) {
            is UiState.Success -> UiState.Success(
                CursorPaginationMerger.mergePosts(
                    head = headUi.data.items,
                    older = older,
                    blockedUids = blocked
                )
            )
            is UiState.Error -> if (older.isNotEmpty()) {
                UiState.Success(CursorPaginationMerger.mergePosts(emptyList(), older, blocked))
            } else headUi
            UiState.Loading -> if (older.isNotEmpty()) {
                UiState.Success(CursorPaginationMerger.mergePosts(emptyList(), older, blocked))
            } else UiState.Loading
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    private val _hydratedSavedPosts = MutableStateFlow<Map<String, FeedPost>>(emptyMap())
    private val savedPostsFetchInFlight = mutableSetOf<String>()

    val savedPostsState: StateFlow<List<FeedPost>> = combine(
        savedPostIdsState,
        postsState,
        _hydratedSavedPosts,
        blockedUidsState
    ) { savedIds, postsUi, hydrated, blocked ->
        if (savedIds.isEmpty()) return@combine emptyList()
        val liveById = (postsUi as? UiState.Success)?.data.orEmpty().associateBy { it.id }
        val missingIds = savedIds.filter { it !in liveById && it !in hydrated && it !in savedPostsFetchInFlight }
        if (missingIds.isNotEmpty()) {
            savedPostsFetchInFlight.addAll(missingIds)
            viewModelScope.launch {
                val fetched = mutableMapOf<String, FeedPost>()
                missingIds.forEach { pid ->
                    try {
                        repository.getPostById(pid).getOrNull()?.let { post ->
                            fetched[pid] = post
                        }
                    } finally {
                        savedPostsFetchInFlight.remove(pid)
                    }
                }
                if (fetched.isNotEmpty()) {
                    _hydratedSavedPosts.value = _hydratedSavedPosts.value + fetched
                }
            }
        }
        savedIds.mapNotNull { id -> liveById[id] ?: hydrated[id] }
            .filter { it.authorId !in blocked }
            .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val statusesState: StateFlow<UiState<List<StatusStory>>> = combine(
        repository.observeStatuses(currentUserId).toUiStateFlow("statuses"),
        blockedUidsState
    ) { statusUi, blocked ->
        when (statusUi) {
            is UiState.Success -> UiState.Success(statusUi.data.filter { it.authorId !in blocked })
            else -> statusUi
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    private val callSessionsFlow: Flow<List<CallSession>> =
        repository.observeActiveCalls(currentUserId)
            .catch { emit(emptyList()) }

    val callHistoryState: StateFlow<List<CallSession>> = combine(
        callSessionsFlow,
        blockedUidsState
    ) { calls, blocked ->
        calls.filter { call ->
            val peerId = if (call.callerId == currentUserId) call.calleeId else call.callerId
            peerId !in blocked
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val callBackupsState: StateFlow<List<CallHistoryBackup>> =
        repository.observeCallBackups(currentUserId)
            .catch { emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val activeCallSessionState: StateFlow<CallSession?> = combine(
        callSessionsFlow,
        _dismissedCallIds
    ) { calls, dismissed ->
        val nowMs = System.currentTimeMillis()
        calls.firstOrNull { call ->
            val ageMs = nowMs - (call.updatedAt?.toDate()?.time ?: call.createdAt?.toDate()?.time ?: nowMs)
            val isFresh = ageMs < 2 * 60 * 1000L
            val isLiveStatus = call.status in setOf("ringing", "connecting", "connected", "failed")
            isFresh && isLiveStatus && call.id !in dismissed
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    private val activeHeadMessagesPageState: StateFlow<UiState<CursorPage<ChatMessage>>> =
        _activeChatId.flatMapLatest { chatId ->
            if (chatId.isNullOrBlank()) {
                flowOf(UiState.Success(CursorPage()))
            } else {
                var previousHeadItems: List<ChatMessage> = emptyList()
                repository.observeLatestMessagesPage(currentUserId, chatId)
                    .map<CursorPage<ChatMessage>, UiState<CursorPage<ChatMessage>>> { page ->
                        if (previousHeadItems.isNotEmpty() && _olderMessages.value.isNotEmpty()) {
                            _olderMessages.value = CursorPaginationMerger.preserveEvictedHeadMessages(
                                previousHead = previousHeadItems,
                                currentHead = page.items,
                                currentOlder = _olderMessages.value,
                                pageSize = PulseGramRepository.MESSAGE_PAGE_SIZE.toInt()
                            )
                        }
                        previousHeadItems = page.items
                        latestHeadMessagePage = page
                        UiState.Success(page)
                    }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val rootError = firestoreError ?: error
                        Log.w(TAG, "Error observing messages", rootError)
                        emit(UiState.Error(rootError.localizedMessage ?: "Failed to load messages"))
                    }
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val hasMoreMessages: StateFlow<Boolean> = combine(
        activeHeadMessagesPageState,
        _olderMessagesHasMore
    ) { headUi, olderHasMore ->
        when {
            olderHasMore != null -> olderHasMore
            headUi is UiState.Success -> headUi.data.hasMore
            else -> false
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), false)

    val activeMessagesState: StateFlow<UiState<List<ChatMessage>>> = combine(
        activeHeadMessagesPageState,
        _olderMessages
    ) { headUi, older ->
        when (headUi) {
            is UiState.Success -> UiState.Success(
                CursorPaginationMerger.mergeMessages(head = headUi.data.items, older = older)
            )
            is UiState.Error -> if (older.isNotEmpty()) {
                UiState.Success(CursorPaginationMerger.mergeMessages(head = emptyList(), older = older))
            } else headUi
            UiState.Loading -> if (older.isNotEmpty()) {
                UiState.Success(CursorPaginationMerger.mergeMessages(head = emptyList(), older = older))
            } else UiState.Loading
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = UiState.Loading
    )

    val activeCommentsState: StateFlow<UiState<List<PostComment>>> =
        _activeCommentsPostId.flatMapLatest { postId ->
            if (postId.isNullOrBlank()) {
                flowOf(UiState.Success(emptyList()))
            } else {
                repository.observeComments(currentUserId, postId)
                    .map<List<PostComment>, UiState<List<PostComment>>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val rootError = firestoreError ?: error
                        Log.w(TAG, "Error observing comments", rootError)
                        emit(UiState.Error(rootError.localizedMessage ?: "Failed to load comments"))
                    }
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    init {
        viewModelScope.launch {
            repository.ensureUserWorkspace()
                .onSuccess {
                    workspaceReady = true
                    pendingFcmToken?.let { token ->
                        pendingFcmToken = null
                        repository.saveFcmToken(token)
                    }
                }
                .onFailure { emitToast(it.localizedMessage ?: "Unable to initialize workspace") }
        }

        // Sync Ghost Mode with Firestore private doc & ensure existing FCM token is published to /push_tokens
        var tokenBackfilled = false
        viewModelScope.launch {
            privateUserState.collectLatest { state ->
                val user = (state as? UiState.Success)?.data ?: return@collectLatest
                if (user.ghostMode != ghostModeEnabled.value) {
                    themePreferences.setGhostMode(user.ghostMode)
                }
                if (!tokenBackfilled && user.fcmToken.isNotBlank()) {
                    tokenBackfilled = true
                    repository.saveFcmToken(user.fcmToken)
                }
            }
        }

        // Auto-mark incoming chats delivered when Ghost Mode is OFF + trigger in-app banners for new incoming messages
        viewModelScope.launch {
            combine(chatsState, ghostModeEnabled, directoryState) { chatUi, ghost, dir ->
                Triple((chatUi as? UiState.Success)?.data.orEmpty(), ghost, dir)
            }.collectLatest { (chats, ghost, dir) ->
                if (!ghost && chats.isNotEmpty()) {
                    repository.markIncomingChatsDelivered(chats, myGhostMode = false)
                }

                if (!initializedChatBaseline) {
                    chats.forEach { chat ->
                        knownChatSnapshots[chat.id] = chat.lastMessageAt?.toDate()?.time ?: 0L
                    }
                    initializedChatBaseline = true
                } else {
                    val dirMap = dir.associateBy { it.userId }
                    chats.forEach { chat ->
                        val msgTime = chat.lastMessageAt?.toDate()?.time ?: 0L
                        val prevTime = knownChatSnapshots[chat.id] ?: 0L
                        val unreadForMe = (chat.unreadBy[currentUserId] ?: 0L) > 0L
                        if (msgTime > prevTime &&
                            unreadForMe &&
                            chat.lastMessageSenderId.isNotBlank() &&
                            chat.lastMessageSenderId != currentUserId &&
                            _activeChatId.value != chat.id
                        ) {
                            val senderProfile = dirMap[chat.lastMessageSenderId]
                            val title = if (chat.groupChat) {
                                "${chat.groupName.ifBlank { "Group" }} • ${senderProfile?.displayName ?: "Member"}"
                            } else {
                                senderProfile?.displayName ?: chat.participantNames[chat.lastMessageSenderId] ?: "New message"
                            }
                            showInAppBanner(
                                InAppNotificationBanner(
                                    id = "${chat.id}_$msgTime",
                                    chatId = chat.id,
                                    title = title,
                                    body = chat.lastMessage.ifBlank { "New message" },
                                    avatarBase64 = if (chat.groupChat) chat.groupAvatarBase64 else (senderProfile?.avatarBase64 ?: ""),
                                    colorSeed = if (chat.groupChat) chat.id else chat.lastMessageSenderId
                                )
                            )
                        }
                        knownChatSnapshots[chat.id] = msgTime
                    }
                }
            }
        }

        // Handle WebRTC answer SDP & ICE candidate synchronization for active calls
        var foregroundRingingCallId: String? = null
        viewModelScope.launch {
            activeCallSessionState.collectLatest { call ->
                if (call == null) {
                    foregroundRingingCallId = null
                    PulseNotificationHelper.stopDialingTone()
                    PulseNotificationHelper.stopRinging()
                    PulseNotificationHelper.activeCallId?.let { activeId ->
                        PulseNotificationHelper.dismissCallNotification(appCtx, activeId)
                    }
                    if (activeIceCallId != null) {
                        stopWebRtcObservers()
                        webRtcCallManager.closeSession()
                    }
                    return@collectLatest
                }

                // Incoming ringing call inside app -> play configured ringtone & vibration once per callId
                if (call.calleeId == currentUserId &&
                    call.status == "ringing" &&
                    foregroundRingingCallId != call.id
                ) {
                    foregroundRingingCallId = call.id
                    PulseNotificationHelper.activeCallId = call.id
                    PulseNotificationHelper.startRinging(appCtx, isVideo = call.callType == "video")
                }

                // Caller receives remote answer SDP -> stop unanswered ring timeout and dialing tone
                if (call.callerId == currentUserId &&
                    call.answerSdp.isNotBlank() &&
                    appliedAnswerForCallId != call.id
                ) {
                    PulseNotificationHelper.stopDialingTone()
                    ringTimeoutJob?.cancel()
                    ringTimeoutJob = null
                    appliedAnswerForCallId = call.id
                    webRtcCallManager.applyRemoteAnswer(call.answerSdp)
                }

                if (call.status != "ringing") {
                    if (foregroundRingingCallId == call.id) {
                        foregroundRingingCallId = null
                    }
                    PulseNotificationHelper.stopDialingTone()
                    PulseNotificationHelper.dismissCallNotification(appCtx, call.id)
                    ringTimeoutJob?.cancel()
                    ringTimeoutJob = null
                }

                if (activeIceCallId != call.id &&
                    (call.callerId == currentUserId || call.status in setOf("connecting", "connected"))
                ) {
                    startObservingIceCandidates(call.id)
                }
            }
        }
    }

    private fun showInAppBanner(banner: InAppNotificationBanner) {
        _inAppBanner.value = banner
        PulseNotificationHelper.playChannelAlert(
            context = appCtx,
            channelId = PulseNotificationHelper.CHANNEL_MESSAGES,
            vibrate = true
        )
        bannerAutoHideJob?.cancel()
        bannerAutoHideJob = viewModelScope.launch {
            delay(4500L)
            if (_inAppBanner.value?.id == banner.id) {
                _inAppBanner.value = null
            }
        }
    }

    fun dismissInAppBanner() {
        bannerAutoHideJob?.cancel()
        _inAppBanner.value = null
    }

    fun saveFcmToken(token: String) {
        val clean = token.trim().take(512)
        if (clean.isEmpty()) return
        if (!workspaceReady) {
            pendingFcmToken = clean
        }
        viewModelScope.launch {
            repository.saveFcmToken(clean)
        }
    }

    private val _lastPushRelayStatus = MutableStateFlow("")
    val lastPushRelayStatus: StateFlow<String> = _lastPushRelayStatus.asStateFlow()

    suspend fun refreshAndVerifyFcmToken(freshToken: String): PulseGramRepository.PushTokenSyncReport {
        val clean = freshToken.trim().take(512)
        if (clean.isNotEmpty()) {
            if (!workspaceReady) {
                pendingFcmToken = clean
            }
            repository.saveFcmToken(clean)
        }
        return repository.verifyPushTokenSync(clean)
    }

    suspend fun pingPushRelay(targetToken: String): RelayPingResult {
        val senderName = runCatching { resolveMyPublicProfile().displayName }
            .getOrDefault("PulseGram Diagnostics")
            .ifBlank { "PulseGram Diagnostics" }
        val result = pushNotificationSender.pingRelay(
            targetToken = targetToken.trim(),
            senderName = senderName,
            channelId = "messages"
        )
        _lastPushRelayStatus.value = if (result.success) {
            "OK (HTTP ${result.httpCode}) • ping • ${result.latencyMs}ms"
        } else {
            "Failed • ping • ${result.errorMessage.ifBlank { "error" }}"
        }
        return result
    }

    private fun dispatchPushNotification(
        chatId: String,
        participantIds: List<String>,
        senderName: String,
        preview: String
    ) {
        if (!pushNotificationSender.isConfigured) return
        val recipients = participantIds
            .filter { it.isNotBlank() && it != currentUserId }
            .distinct()
        if (recipients.isEmpty()) return

        val safeSender = senderName.ifBlank { "Pulse User" }.take(80)
        val safePreview = preview.ifBlank { "New message" }.take(240)
        // Only send message metadata fields; never leak typing, seen, or Ghost Mode state.
        viewModelScope.launch {
            recipients.forEach { recipientUid ->
                try {
                    val token = recipientTokenResolver.resolveToken(recipientUid)?.trim().orEmpty()
                    val result = pushNotificationSender.sendPush(
                        PushNotificationPayload(
                            recipientToken = token,
                            senderName = safeSender,
                            chatId = chatId,
                            preview = safePreview,
                            channel_id = "messages",
                            type = "chat"
                        )
                    )
                    if (result.isSuccess) {
                        _lastPushRelayStatus.value = "OK • chat push sent"
                    } else {
                        val reason = result.exceptionOrNull()?.localizedMessage?.take(90) ?: "unknown error"
                        _lastPushRelayStatus.value = if (token.isEmpty()) {
                            "Skipped • recipient FCM token missing"
                        } else {
                            "Failed • chat • $reason"
                        }
                        repository.invalidateRecipientFcmToken(recipientUid)
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    _lastPushRelayStatus.value = "Failed • chat • ${e.localizedMessage?.take(80) ?: "error"}"
                    Log.w(TAG, "Push dispatch failed for recipient $recipientUid", e)
                }
            }
        }
    }

    private val postLikeCooldownMap = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val commentVoteCooldownMap = java.util.concurrent.ConcurrentHashMap<String, Long>()

    private fun dispatchSocialPushNotification(
        recipientUid: String,
        senderName: String,
        preview: String,
        chatId: String = ""
    ) {
        if (!pushNotificationSender.isConfigured) return
        val cleanRecipient = recipientUid.trim()
        if (cleanRecipient.isEmpty() || cleanRecipient == currentUserId) return

        viewModelScope.launch {
            try {
                val token = recipientTokenResolver.resolveToken(cleanRecipient)?.trim().orEmpty()
                val result = pushNotificationSender.sendPush(
                    PushNotificationPayload(
                        recipientToken = token,
                        senderName = senderName.ifBlank { "Pulse User" }.take(80),
                        chatId = chatId.ifBlank { "social_${cleanRecipient.take(8)}" },
                        preview = preview.take(240),
                        channel_id = "social",
                        type = "social"
                    )
                )
                if (result.isFailure) {
                    repository.invalidateRecipientFcmToken(cleanRecipient)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.w(TAG, "Social push dispatch failed for $cleanRecipient", e)
            }
        }
    }

    fun emitToast(message: String) {
        _toastEvents.tryEmit(message)
    }

    fun onAppForeground() {
        viewModelScope.launch {
            repository.setOnlinePresence(online = true, ghostMode = ghostModeEnabled.value)
        }
    }

    fun onAppBackground() {
        val openId = _activeChatId.value
        viewModelScope.launch {
            if (!openId.isNullOrBlank()) {
                repository.setTypingState(openId, isTyping = false, myGhostMode = ghostModeEnabled.value)
            }
            repository.setOnlinePresence(online = false, ghostMode = ghostModeEnabled.value)
        }
    }

    fun toggleGhostMode(enabled: Boolean) {
        viewModelScope.launch {
            themePreferences.setGhostMode(enabled)
            if (enabled) {
                _activeChatId.value?.let { chatId ->
                    repository.setTypingState(chatId, isTyping = false, myGhostMode = true)
                }
            }
            repository.setGhostMode(enabled)
                .onSuccess {
                    emitToast(
                        if (enabled) "Ghost Mode ON — receipts, typing & presence hidden"
                        else "Ghost Mode OFF — live receipts & presence active"
                    )
                }
                .onFailure { emitToast(it.localizedMessage ?: "Failed to update Ghost Mode") }
        }
    }

    fun toggleBiometricLock(enabled: Boolean) {
        viewModelScope.launch {
            themePreferences.setBiometricLock(enabled)
            repository.setBiometricLockPreference(enabled)
            emitToast(
                if (enabled) "Biometric App Lock enabled"
                else "Biometric App Lock disabled"
            )
        }
    }

    private fun resetChatPagination() {
        messagePaginationGeneration++
        latestHeadMessagePage = CursorPage()
        _olderMessages.value = emptyList()
        _olderMessagesCursor.value = null
        _olderMessagesHasMore.value = null
        _isLoadingMoreMessages.value = false
    }

    fun openChat(chat: ChatThread, currentMessages: List<ChatMessage>) {
        if (_activeChatId.value != chat.id) {
            resetChatPagination()
        }
        _activeChatId.value = chat.id
        if (_inAppBanner.value?.chatId == chat.id) {
            dismissInAppBanner()
        }
        viewModelScope.launch {
            repository.markChatOpened(chat, currentMessages, ghostModeEnabled.value)
        }
    }

    fun loadMoreMessages() {
        val chatId = _activeChatId.value ?: return
        if (_isLoadingMoreMessages.value) return
        val effectiveHasMore = _olderMessagesHasMore.value ?: latestHeadMessagePage.hasMore
        val cursor = _olderMessagesCursor.value ?: latestHeadMessagePage.lastCursor
        if (!effectiveHasMore || cursor == null) return

        val requestGeneration = messagePaginationGeneration
        _isLoadingMoreMessages.value = true
        viewModelScope.launch {
            try {
                repository.fetchOlderMessagesPage(currentUserId, chatId, cursor)
                    .onSuccess { page ->
                        if (messagePaginationGeneration == requestGeneration && _activeChatId.value == chatId) {
                            _olderMessages.value = CursorPaginationMerger.mergeMessages(
                                head = _olderMessages.value,
                                older = page.items
                            )
                            _olderMessagesCursor.value = page.lastCursor
                            _olderMessagesHasMore.value = page.hasMore && page.lastCursor != null
                        }
                    }
                    .onFailure { err ->
                        if (messagePaginationGeneration == requestGeneration) {
                            emitToast(err.localizedMessage ?: "Failed to load earlier messages")
                        }
                    }
            } finally {
                if (messagePaginationGeneration == requestGeneration) {
                    _isLoadingMoreMessages.value = false
                }
            }
        }
    }

    fun loadMorePosts() {
        if (_isLoadingMorePosts.value) return
        val effectiveHasMore = _olderPostsHasMore.value ?: latestHeadPostsPage.hasMore
        val cursor = _olderPostsCursor.value ?: latestHeadPostsPage.lastCursor
        if (!effectiveHasMore || cursor == null) return

        val orderedByCreatedAt = latestHeadPostsPage.orderedByCreatedAt
        _isLoadingMorePosts.value = true
        viewModelScope.launch {
            try {
                repository.fetchOlderPostsPage(
                    userId = currentUserId,
                    cursor = cursor,
                    orderedByCreatedAt = orderedByCreatedAt
                ).onSuccess { page ->
                    _olderPosts.value = CursorPaginationMerger.mergePosts(
                        head = _olderPosts.value,
                        older = page.items
                    )
                    _olderPostsCursor.value = page.lastCursor
                    _olderPostsHasMore.value = page.hasMore && page.lastCursor != null
                }.onFailure { err ->
                    emitToast(err.localizedMessage ?: "Failed to load more posts")
                }
            } finally {
                _isLoadingMorePosts.value = false
            }
        }
    }

    fun togglePinChat(chat: ChatThread, currentChats: List<ChatThread>) {
        val activeChatIds = currentChats.map { it.id }.toSet()
        val currentPinned = pinnedChatIdsState.value
            .filter { it in activeChatIds }
            .distinct()
        val updated = if (chat.id in currentPinned) {
            currentPinned.filterNot { it == chat.id }
        } else {
            if (currentPinned.size >= PulseGramRepository.MAX_PINNED_CHATS) {
                emitToast("You can pin up to 3 conversations. Unpin one first.")
                return
            }
            listOf(chat.id) + currentPinned
        }
        val wasPinned = chat.id in currentPinned
        viewModelScope.launch {
            repository.updatePinnedChats(updated)
                .onSuccess {
                    emitToast(if (wasPinned) "Conversation unpinned" else "Pinned to top")
                }
                .onFailure {
                    emitToast(it.localizedMessage ?: "Could not update pinned conversations")
                }
        }
    }

    fun createCustomTag(label: String, colorIndex: Int, assignToChatId: String? = null) {
        val cleanLabel = label.trim().take(20)
        if (cleanLabel.isEmpty()) return
        val currentTags = customTagsState.value
        val currentMap = chatTagIdsState.value.toMutableMap()

        val existing = currentTags.firstOrNull { it.label.equals(cleanLabel, ignoreCase = true) }
        val nextTags: List<ChatTag>
        val targetTagId: String
        if (existing != null) {
            nextTags = currentTags
            targetTagId = existing.id
        } else {
            if (currentTags.size >= PulseGramRepository.MAX_CUSTOM_TAGS) {
                emitToast("Maximum of ${PulseGramRepository.MAX_CUSTOM_TAGS} labels reached")
                return
            }
            targetTagId = "tag_${UUID.randomUUID().toString().take(8)}"
            nextTags = currentTags + ChatTag(
                id = targetTagId,
                label = cleanLabel,
                colorIndex = colorIndex.coerceIn(0, 5)
            )
        }

        if (!assignToChatId.isNullOrBlank()) {
            val assigned = currentMap[assignToChatId].orEmpty()
            if (targetTagId !in assigned) {
                currentMap[assignToChatId] = (assigned + targetTagId).distinct().take(6)
            }
        }

        viewModelScope.launch {
            repository.updateChatTags(nextTags, currentMap)
                .onSuccess {
                    emitToast(
                        if (!assignToChatId.isNullOrBlank()) "Added \"$cleanLabel\" label"
                        else "Created \"$cleanLabel\" label"
                    )
                }
                .onFailure { emitToast(it.localizedMessage ?: "Could not save label") }
        }
    }

    fun deleteCustomTag(tagId: String) {
        val nextTags = customTagsState.value.filterNot { it.id == tagId }
        val nextMap = chatTagIdsState.value
            .mapValues { (_, list) -> list.filterNot { it == tagId } }
            .filterValues { it.isNotEmpty() }
        viewModelScope.launch {
            repository.updateChatTags(nextTags, nextMap)
                .onSuccess { emitToast("Label removed") }
                .onFailure { emitToast(it.localizedMessage ?: "Could not remove label") }
        }
    }

    fun toggleTagOnChat(chatId: String, tagId: String) {
        val currentTags = customTagsState.value
        val currentMap = chatTagIdsState.value.toMutableMap()
        val existing = currentMap[chatId].orEmpty()
        val nextList = if (tagId in existing) {
            existing.filterNot { it == tagId }
        } else {
            if (existing.size >= 6) {
                emitToast("Up to 6 labels per conversation")
                return
            }
            existing + tagId
        }
        if (nextList.isEmpty()) currentMap.remove(chatId) else currentMap[chatId] = nextList
        viewModelScope.launch {
            repository.updateChatTags(currentTags, currentMap)
                .onFailure { emitToast(it.localizedMessage ?: "Could not update chat labels") }
        }
    }

    fun updateChatTheme(chatId: String, config: ChatThemeConfig?) {
        if (chatId.isBlank()) return
        val next = chatThemesState.value.toMutableMap()
        if (config == null || (config.accentIndex == 0 && config.wallpaperIndex == 0 && !config.useCustomPhoto)) {
            next.remove(chatId)
        } else {
            next[chatId] = config.copy(
                accentIndex = config.accentIndex.coerceIn(0, 5),
                wallpaperIndex = config.wallpaperIndex.coerceIn(0, 7)
            )
        }
        viewModelScope.launch {
            repository.updateChatTheme(next)
                .onSuccess {
                    emitToast(
                        if (config == null || (config.accentIndex == 0 && config.wallpaperIndex == 0 && !config.useCustomPhoto)) {
                            "Chat theme reset to default"
                        } else {
                            "Chat theme updated"
                        }
                    )
                }
                .onFailure { emitToast(it.localizedMessage ?: "Could not save chat theme") }
        }
    }

    fun onChatSearchQueryChanged(query: String, chats: List<ChatThread>) {
        val trimmed = query.trim()
        chatSearchJob?.cancel()
        if (trimmed.length < 2) {
            _isSearchingChatHistory.value = false
            return
        }
        val staleChats = chats.take(30).filter { chat ->
            val chatStamp = (chat.lastMessageAt ?: chat.updatedAt ?: chat.createdAt)?.toDate()?.time ?: 0L
            val cachedStamp = chatSearchFetchedAtMs[chat.id]
            cachedStamp == null || chatStamp > cachedStamp
        }
        if (staleChats.isEmpty()) {
            _isSearchingChatHistory.value = false
            return
        }
        chatSearchJob = viewModelScope.launch {
            delay(180L)
            _isSearchingChatHistory.value = true
            try {
                val updated = _chatSearchMessages.value.toMutableMap()
                for (chunk in staleChats.chunked(6)) {
                    chunk.forEach { chat ->
                        try {
                            val msgs = repository.fetchRecentMessagesForChat(currentUserId, chat.id, perChatLimit = 25L)
                            updated[chat.id] = msgs
                            val stamp = (chat.lastMessageAt ?: chat.updatedAt ?: chat.createdAt)?.toDate()?.time ?: 0L
                            chatSearchFetchedAtMs[chat.id] = stamp.coerceAtLeast(1L)
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (e: Exception) {
                            Log.w(TAG, "Search fetch skipped for chat ${chat.id}", e)
                        }
                    }
                    _chatSearchMessages.value = updated.toMap()
                }
            } finally {
                _isSearchingChatHistory.value = false
            }
        }
    }

    fun closeChat() {
        val closingChatId = _activeChatId.value
        _activeChatId.value = null
        resetChatPagination()
        typingClearJob?.cancel()
        voiceAudioManager.cancelRecording()
        voiceAudioManager.stopPlayback()
        if (!closingChatId.isNullOrBlank()) {
            viewModelScope.launch {
                repository.setTypingState(closingChatId, isTyping = false, myGhostMode = ghostModeEnabled.value)
            }
        }
    }

    fun syncChatOpenedReceipts(chat: ChatThread, messages: List<ChatMessage>) {
        if (_activeChatId.value != chat.id) return
        val hasUnread = (chat.unreadBy[currentUserId] ?: 0L) > 0L
        val needsSeen = !ghostModeEnabled.value &&
            messages.any {
                it.senderId != currentUserId && (it.status != "seen" || currentUserId !in it.seenBy)
            }
        if (hasUnread || needsSeen) {
            viewModelScope.launch {
                repository.markChatOpened(chat, messages, ghostModeEnabled.value)
                    .onSuccess {
                        if (!ghostModeEnabled.value && _olderMessages.value.isNotEmpty() && _activeChatId.value == chat.id) {
                            val nowMs = System.currentTimeMillis()
                            _olderMessages.value = _olderMessages.value.map { msg ->
                                if (msg.senderId != currentUserId && (msg.status != "seen" || currentUserId !in msg.seenBy)) {
                                    msg.copy(
                                        status = "seen",
                                        seenBy = msg.seenBy + (currentUserId to nowMs)
                                    )
                                } else msg
                            }
                        }
                    }
            }
        }
    }

    fun onComposerTextChanged(chatId: String, text: String) {
        if (ghostModeEnabled.value) return
        val now = System.currentTimeMillis()
        if (text.isBlank()) {
            typingClearJob?.cancel()
            lastTypingSentMs = 0L
            viewModelScope.launch {
                repository.setTypingState(chatId, isTyping = false, myGhostMode = false)
            }
            return
        }
        if (now - lastTypingSentMs > 1200L) {
            lastTypingSentMs = now
            viewModelScope.launch {
                repository.setTypingState(chatId, isTyping = true, myGhostMode = false)
            }
        }
        typingClearJob?.cancel()
        typingClearJob = viewModelScope.launch {
            delay(3000L)
            lastTypingSentMs = 0L
            repository.setTypingState(chatId, isTyping = false, myGhostMode = ghostModeEnabled.value)
        }
    }

    // --- Voice Notes ---

    fun startVoiceRecording(chat: ChatThread, replyToId: String?, replyPreview: String?) {
        voiceAudioManager.startRecording(
            onMaxDurationReached = { file, durSec ->
                uploadAndSendVoiceNote(chat, file, durSec, replyToId, replyPreview)
            },
            onError = { emitToast(it) }
        )
    }

    fun stopAndSendVoiceNote(chat: ChatThread, replyToId: String?, replyPreview: String?) {
        val result = voiceAudioManager.stopAndFinalizeRecording() ?: run {
            emitToast("Voice note was too short")
            return
        }
        uploadAndSendVoiceNote(chat, result.first, result.second, replyToId, replyPreview)
    }

    fun cancelVoiceRecording() {
        voiceAudioManager.cancelRecording()
    }

    private fun uploadAndSendVoiceNote(
        chat: ChatThread,
        file: java.io.File,
        durationSec: Long,
        replyToId: String?,
        replyPreview: String?
    ) {
        viewModelScope.launch {
            val uploaded = mediaUploadAdapter.prepareVoiceNote(file, durationSec)
            file.delete()
            uploaded.onSuccess { payload ->
                val myProf = resolveMyPublicProfile()
                repository.sendMessage(
                    chat = chat,
                    myProfile = myProf,
                    text = "",
                    audioBase64 = payload.audioBase64,
                    audioUrl = payload.audioUrl,
                    audioDurationSec = payload.durationSec,
                    replyToId = replyToId,
                    replyPreview = replyPreview
                ).onSuccess {
                    dispatchPushNotification(
                        chatId = chat.id,
                        participantIds = chat.participantIds,
                        senderName = myProf.displayName,
                        preview = "Voice note (${payload.durationSec}s)"
                    )
                }.onFailure {
                    emitToast(it.localizedMessage ?: "Failed to send voice note")
                }
            }.onFailure {
                emitToast(it.localizedMessage ?: "Failed to prepare voice note")
            }
        }
    }

    fun toggleVoicePlayback(message: ChatMessage) {
        voiceAudioManager.togglePlayback(
            messageId = message.id,
            audioBase64 = message.audioBase64,
            audioUrl = message.audioUrl,
            fallbackDurationSec = message.audioDurationSec,
            onError = { emitToast(it) }
        )
    }

    fun cycleVoicePlaybackSpeed() {
        voiceAudioManager.cyclePlaybackSpeed()
    }

    fun cycleVoiceFilter() {
        voiceAudioManager.cycleVoiceFilter()
    }

    // --- WebRTC 1-on-1 Calls ---

    fun startCall(peer: PublicProfile, isVideo: Boolean) {
        if (activeCallSessionState.value != null) {
            emitToast("A call is already active")
            return
        }
        val callId = "call_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val callTypeWire = if (isVideo) "video" else "voice"
        val participants = listOf(currentUserId, peer.userId)
        appliedIceIds.clear()
        appliedAnswerForCallId = null
        startObservingIceCandidates(callId)
        PulseNotificationHelper.startDialingTone(appCtx)

        ringTimeoutJob?.cancel()
        ringTimeoutJob = viewModelScope.launch {
            delay(30_000L)
            val current = activeCallSessionState.value
            if (current != null && current.id == callId && current.status == "ringing") {
                _dismissedCallIds.value = _dismissedCallIds.value + callId
                stopWebRtcObservers()
                webRtcCallManager.closeSession()
                repository.updateCallStatus(callId, "missed")
                logCallEventOnce(
                    callId = callId,
                    peer = peer,
                    callType = callTypeWire,
                    callStatus = "missed"
                )
                emitToast("No answer from ${peer.displayName.substringBefore(" ")}")
            }
        }

        webRtcCallManager.startSession(
            isVideo = isVideo,
            relayConfig = callRelayConfig.value,
            onLocalIceCandidate = { cand ->
                viewModelScope.launch {
                    repository.sendIceCandidate(
                        callId = callId,
                        participantIds = participants,
                        sdpMid = cand.sdpMid ?: "0",
                        sdpMLineIndex = cand.sdpMLineIndex,
                        candidate = cand.sdp
                    )
                }
            },
            onConnectionFailed = { reason ->
                viewModelScope.launch {
                    repository.updateCallStatus(callId, "failed")
                    logCallEventOnce(
                        callId = callId,
                        peer = peer,
                        callType = callTypeWire,
                        callStatus = "failed"
                    )
                    emitToast(reason)
                }
            }
        )

        webRtcCallManager.createOffer(
            onOfferReady = { offerSdp ->
                viewModelScope.launch {
                    val myProf = resolveMyPublicProfile()
                    repository.createCallOffer(
                        callId = callId,
                        myProfile = myProf,
                        callee = peer,
                        callType = callTypeWire,
                        offerSdp = offerSdp
                    ).onSuccess {
                        // High-priority FCM push to ring the recipient's phone in background
                        val channelId = if (isVideo) "calls_video" else "calls_voice"
                        launch {
                            try {
                                val token = recipientTokenResolver.resolveToken(peer.userId)?.trim().orEmpty()
                                val result = pushNotificationSender.sendPush(
                                    PushNotificationPayload(
                                        recipientToken = token,
                                        senderName = myProf.displayName,
                                        chatId = callId,
                                        preview = "Incoming ${if (isVideo) "video" else "voice"} call...",
                                        channel_id = channelId,
                                        type = "call",
                                        callType = callTypeWire,
                                        callId = callId,
                                        callerName = myProf.displayName
                                    )
                                )
                                if (result.isFailure) {
                                    repository.invalidateRecipientFcmToken(peer.userId)
                                }
                            } catch (ce: CancellationException) {
                                throw ce
                            } catch (e: Exception) {
                                Log.w(TAG, "Call push notification failed", e)
                            }
                        }
                    }.onFailure {
                        webRtcCallManager.closeSession()
                        stopWebRtcObservers()
                        emitToast(it.localizedMessage ?: "Failed to start call")
                    }
                }
            },
            onError = { err ->
                webRtcCallManager.closeSession()
                stopWebRtcObservers()
                emitToast(err)
            }
        )
    }

    fun acceptIncomingCall(call: CallSession) {
        PulseNotificationHelper.dismissCallNotification(appCtx, call.id)
        val isVideo = call.callType == "video"
        appliedIceIds.clear()
        appliedAnswerForCallId = call.id
        startObservingIceCandidates(call.id)

        webRtcCallManager.startSession(
            isVideo = isVideo,
            relayConfig = callRelayConfig.value,
            onLocalIceCandidate = { cand ->
                viewModelScope.launch {
                    repository.sendIceCandidate(
                        callId = call.id,
                        participantIds = call.participantIds,
                        sdpMid = cand.sdpMid ?: "0",
                        sdpMLineIndex = cand.sdpMLineIndex,
                        candidate = cand.sdp
                    )
                }
            },
            onConnectionFailed = { reason ->
                viewModelScope.launch {
                    repository.updateCallStatus(call.id, "failed")
                    val peer = resolveCallPeer(call)
                    if (peer != null) {
                        logCallEventOnce(call.id, peer, call.callType, "failed")
                    }
                    emitToast(reason)
                }
            }
        )

        webRtcCallManager.applyRemoteOfferAndCreateAnswer(
            offerSdp = call.offerSdp,
            isVideo = isVideo,
            onAnswerReady = { answerSdp ->
                viewModelScope.launch {
                    repository.answerCall(call.id, answerSdp)
                        .onFailure { emitToast(it.localizedMessage ?: "Failed to answer call") }
                }
            },
            onError = { err ->
                webRtcCallManager.closeSession()
                stopWebRtcObservers()
                emitToast(err)
            }
        )
    }

    fun declineOrEndCall(call: CallSession) {
        PulseNotificationHelper.stopDialingTone()
        PulseNotificationHelper.stopRinging()
        PulseNotificationHelper.dismissCallNotification(appCtx, call.id)
        _dismissedCallIds.value = _dismissedCallIds.value + call.id
        stopWebRtcObservers()
        webRtcCallManager.closeSession()
        val nextStatus = when {
            call.status == "ringing" && call.calleeId == currentUserId -> "declined"
            call.status == "ringing" && call.callerId == currentUserId -> "missed"
            call.status == "failed" -> "failed"
            else -> "ended"
        }
        val peer = resolveCallPeer(call)
        viewModelScope.launch {
            repository.updateCallStatus(call.id, if (nextStatus == "failed") "ended" else nextStatus)
            if (call.status == "ringing" && call.callerId == currentUserId && pushNotificationSender.isConfigured) {
                try {
                    val token = recipientTokenResolver.resolveToken(call.calleeId)?.trim().orEmpty()
                    pushNotificationSender.sendPush(
                        PushNotificationPayload(
                            recipientToken = token,
                            senderName = resolveMyPublicProfile().displayName,
                            chatId = call.id,
                            preview = "Call cancelled",
                            channel_id = if (call.callType == "video") "calls_video" else "calls_voice",
                            type = "call_cancel",
                            callType = call.callType,
                            callId = call.id
                        )
                    )
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Exception) {
                }
            }
            if (peer != null && nextStatus in setOf("missed", "declined", "failed")) {
                logCallEventOnce(
                    callId = call.id,
                    peer = peer,
                    callType = call.callType,
                    callStatus = nextStatus
                )
            }
        }
    }

    fun handleIncomingCallIntent(callId: String, action: String) {
        val cleanId = callId.trim()
        if (cleanId.isEmpty()) return
        PulseNotificationHelper.dismissCallNotification(appCtx, cleanId)
        if (action == "answer") {
            viewModelScope.launch {
                val matched = activeCallSessionState.value?.takeIf { it.id == cleanId }
                if (matched != null) {
                    acceptIncomingCall(matched)
                }
            }
        }
    }

    private fun resolveCallPeer(call: CallSession): PublicProfile? {
        val peerId = if (call.callerId == currentUserId) call.calleeId else call.callerId
        if (peerId.isBlank() || peerId == currentUserId) return null
        return directoryState.value.firstOrNull { it.userId == peerId }
            ?: PublicProfile(
                userId = peerId,
                displayName = if (call.callerId == currentUserId) call.calleeName else call.callerName,
                username = "user",
                avatarBase64 = if (call.callerId == currentUserId) call.calleeAvatarBase64 else call.callerAvatarBase64
            )
    }

    private fun logCallEventOnce(
        callId: String,
        peer: PublicProfile,
        callType: String,
        callStatus: String
    ) {
        if (!loggedCallIds.add(callId)) return
        viewModelScope.launch {
            repository.logCallEventInChat(
                callId = callId,
                myProfile = resolveMyPublicProfile(),
                peer = peer,
                callType = callType,
                callStatus = callStatus
            )
        }
    }

    fun toggleCallMute() = webRtcCallManager.toggleMute()
    fun toggleCallSpeaker() = webRtcCallManager.toggleSpeakerphone()
    fun toggleCallCamera() = webRtcCallManager.toggleCameraEnabled()
    fun switchCallCamera() = webRtcCallManager.switchCamera()

    fun deleteCallRecord(callId: String) {
        viewModelScope.launch {
            repository.deleteCallRecord(callId)
                .onSuccess { emitToast("Call removed from history") }
                .onFailure { emitToast(it.localizedMessage ?: "Could not delete call record") }
        }
    }

    fun uploadCallBackup(
        format: String,
        scope: String,
        fileName: String,
        recordCount: Int,
        payload: String,
        onComplete: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            repository.uploadCallBackup(
                format = format,
                scope = scope,
                fileName = fileName,
                recordCount = recordCount,
                payload = payload
            ).onSuccess {
                emitToast("Uploaded $recordCount ${if (recordCount == 1) "call" else "calls"} to secure cloud backup.")
                onComplete(true)
            }.onFailure { err ->
                emitToast(err.localizedMessage ?: "Could not upload cloud backup.")
                onComplete(false)
            }
        }
    }

    fun deleteCallBackup(backupId: String) {
        viewModelScope.launch {
            repository.deleteCallBackup(backupId)
                .onSuccess { emitToast("Cloud backup deleted") }
                .onFailure { emitToast(it.localizedMessage ?: "Could not delete cloud backup") }
        }
    }

    private fun startObservingIceCandidates(callId: String) {
        if (activeIceCallId == callId) return
        iceObserverJob?.cancel()
        activeIceCallId = callId
        iceObserverJob = viewModelScope.launch {
            repository.observeIceCandidates(currentUserId, callId)
                .catch { }
                .collectLatest { candidates ->
                    candidates.forEach { doc ->
                        if (doc.senderId != currentUserId && doc.id !in appliedIceIds && doc.candidate.isNotBlank()) {
                            appliedIceIds.add(doc.id)
                            webRtcCallManager.addRemoteIceCandidate(
                                IceCandidate(doc.sdpMid, doc.sdpMLineIndex, doc.candidate)
                            )
                        }
                    }
                }
        }
    }

    private fun stopWebRtcObservers() {
        ringTimeoutJob?.cancel()
        ringTimeoutJob = null
        iceObserverJob?.cancel()
        iceObserverJob = null
        activeIceCallId = null
        appliedIceIds.clear()
        appliedAnswerForCallId = null
    }

    fun openComments(postId: String) {
        _activeCommentsPostId.value = postId
    }

    fun closeComments() {
        _activeCommentsPostId.value = null
    }

    private fun resolveMyPublicProfile(): PublicProfile {
        val pub = myPublicProfileState.value
        if (pub != null) return pub
        val priv = (privateUserState.value as? UiState.Success)?.data
        return PublicProfile(
            userId = currentUserId,
            displayName = priv?.displayName?.ifBlank { "Pulse User" } ?: "Pulse User",
            username = priv?.username?.ifBlank { "pulse_user" } ?: "pulse_user",
            avatarBase64 = priv?.avatarBase64 ?: "",
            bannerBase64 = priv?.bannerBase64 ?: ""
        )
    }

    fun startDirectChat(peer: PublicProfile, onOpened: (String) -> Unit) {
        viewModelScope.launch {
            repository.openOrCreateDirectChat(resolveMyPublicProfile(), peer)
                .onSuccess { chatId ->
                    if (_activeChatId.value != chatId) {
                        resetChatPagination()
                    }
                    _activeChatId.value = chatId
                    onOpened(chatId)
                }
                .onFailure { emitToast(it.localizedMessage ?: "Could not start chat") }
        }
    }

    fun createGroupChat(
        groupName: String,
        members: List<PublicProfile>,
        groupAvatarBase64: String?,
        onCreated: (String) -> Unit
    ) {
        viewModelScope.launch {
            repository.createGroupChat(
                myProfile = resolveMyPublicProfile(),
                groupName = groupName,
                selectedMembers = members,
                groupAvatarBase64 = groupAvatarBase64
            ).onSuccess { chatId ->
                if (_activeChatId.value != chatId) {
                    resetChatPagination()
                }
                _activeChatId.value = chatId
                emitToast("Group \"$groupName\" created")
                onCreated(chatId)
            }.onFailure {
                emitToast(it.localizedMessage ?: "Could not create group")
            }
        }
    }

    fun addGroupMembers(chat: ChatThread, members: List<PublicProfile>, onDone: () -> Unit) {
        viewModelScope.launch {
            repository.addGroupMembers(chat, members)
                .onSuccess {
                    emitToast("Members added")
                    onDone()
                }
                .onFailure { emitToast(it.localizedMessage ?: "Could not add members") }
        }
    }

    fun removeGroupMember(chat: ChatThread, memberId: String) {
        viewModelScope.launch {
            repository.removeGroupMember(chat, memberId)
                .onSuccess { emitToast("Member removed") }
                .onFailure { emitToast(it.localizedMessage ?: "Could not remove member") }
        }
    }

    fun renameGroup(chat: ChatThread, newName: String, onDone: () -> Unit) {
        viewModelScope.launch {
            repository.renameGroup(chat, newName)
                .onSuccess {
                    emitToast("Group renamed")
                    onDone()
                }
                .onFailure { emitToast(it.localizedMessage ?: "Could not rename group") }
        }
    }

    fun leaveGroup(chat: ChatThread) {
        viewModelScope.launch {
            repository.leaveGroup(chat)
                .onSuccess {
                    _activeChatId.value = null
                    resetChatPagination()
                    emitToast("Left group")
                }
                .onFailure { emitToast(it.localizedMessage ?: "Could not leave group") }
        }
    }

    fun sendMessage(
        chat: ChatThread,
        text: String,
        imageBase64: String? = null,
        replyToId: String? = null,
        replyPreview: String? = null,
        retryLocalId: String? = null
    ) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() && imageBase64.isNullOrBlank()) return
        typingClearJob?.cancel()
        lastTypingSentMs = 0L

        val myProf = resolveMyPublicProfile()
        val localId = retryLocalId ?: "pending_${UUID.randomUUID().toString().take(8)}"
        val pendingItem = PendingMessage(
            localId = localId,
            chatId = chat.id,
            senderId = currentUserId,
            senderName = myProf.displayName.ifBlank { "Pulse User" },
            text = trimmed,
            imageBase64 = imageBase64.orEmpty(),
            replyToId = replyToId.orEmpty(),
            replyPreview = replyPreview.orEmpty()
        )
        _pendingMessages.value = _pendingMessages.value.filterNot { it.localId == localId } + pendingItem

        viewModelScope.launch {
            repository.sendMessage(
                chat = chat,
                myProfile = myProf,
                text = trimmed,
                imageBase64 = imageBase64,
                replyToId = replyToId,
                replyPreview = replyPreview
            ).onSuccess {
                _pendingMessages.value = _pendingMessages.value.filterNot { it.localId == localId }
                dispatchPushNotification(
                    chatId = chat.id,
                    participantIds = chat.participantIds,
                    senderName = myProf.displayName,
                    preview = trimmed.ifEmpty { "Photo" }
                )
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Failed to send"
                _pendingMessages.value = _pendingMessages.value.map {
                    if (it.localId == localId) it.copy(failed = true, errorMessage = msg) else it
                }
                emitToast(msg)
            }
        }
    }

    fun dismissPendingMessage(localId: String) {
        _pendingMessages.value = _pendingMessages.value.filterNot { it.localId == localId }
    }

    fun sendFileMessage(
        chat: ChatThread,
        fileBase64: String,
        fileName: String,
        fileMimeType: String,
        fileSize: Long,
        messageType: String = "file",
        caption: String = "",
        replyToId: String? = null,
        replyPreview: String? = null
    ) {
        if (fileBase64.isBlank()) return
        val myProf = resolveMyPublicProfile()
        viewModelScope.launch {
            repository.sendMessage(
                chat = chat,
                myProfile = myProf,
                text = caption.trim(),
                fileBase64 = fileBase64,
                fileName = fileName,
                fileMimeType = fileMimeType,
                fileSize = fileSize,
                messageType = messageType,
                replyToId = replyToId,
                replyPreview = replyPreview
            ).onSuccess {
                dispatchPushNotification(
                    chatId = chat.id,
                    participantIds = chat.participantIds,
                    senderName = myProf.displayName,
                    preview = when (messageType) {
                        "video" -> "Video: $fileName"
                        "apk" -> "APK: $fileName"
                        else -> "File: $fileName"
                    }
                )
            }.onFailure { err ->
                emitToast(err.localizedMessage ?: "Failed to send attachment")
            }
        }
    }

    fun forwardMessage(
        source: ChatMessage,
        targetChats: List<ChatThread>,
        onDone: (Int) -> Unit
    ) {
        if (source.deleted || targetChats.isEmpty()) {
            onDone(0)
            return
        }
        val myProf = resolveMyPublicProfile()
        viewModelScope.launch {
            var successCount = 0
            var lastError: String? = null
            targetChats.distinctBy { it.id }.forEach { targetChat ->
                repository.sendMessage(
                    chat = targetChat,
                    myProfile = myProf,
                    text = source.text,
                    imageBase64 = source.imageBase64.ifBlank { null },
                    audioBase64 = source.audioBase64.ifBlank { null },
                    audioUrl = source.audioUrl.ifBlank { null },
                    audioDurationSec = if (source.audioBase64.isNotBlank() || source.audioUrl.isNotBlank()) {
                        source.audioDurationSec.coerceAtLeast(1L)
                    } else {
                        null
                    },
                    forwarded = true
                ).onSuccess {
                    successCount++
                    val preview = when {
                        source.text.isNotBlank() -> source.text
                        source.audioBase64.isNotBlank() || source.audioUrl.isNotBlank() ->
                            "Voice note (${source.audioDurationSec.coerceAtLeast(1L)}s)"
                        else -> "Photo"
                    }
                    dispatchPushNotification(
                        chatId = targetChat.id,
                        participantIds = targetChat.participantIds,
                        senderName = myProf.displayName,
                        preview = preview
                    )
                }.onFailure { err ->
                    lastError = err.localizedMessage
                }
            }
            when {
                successCount == 1 -> {
                    val target = targetChats.first()
                    val label = if (target.groupChat) {
                        target.groupName.ifBlank { "group" }
                    } else {
                        val peerId = target.participantIds.firstOrNull { it != currentUserId }
                        target.participantNames[peerId] ?: "chat"
                    }
                    emitToast("Forwarded to $label")
                }
                successCount > 1 -> emitToast("Forwarded to $successCount chats")
                else -> emitToast(lastError ?: "Could not forward message")
            }
            onDone(successCount)
        }
    }

    fun toggleReaction(chatId: String, message: ChatMessage, emoji: String) {
        viewModelScope.launch {
            repository.toggleReaction(chatId, message, emoji)
                .onSuccess {
                    if (_olderMessages.value.isNotEmpty() && _activeChatId.value == chatId) {
                        _olderMessages.value = _olderMessages.value.map { msg ->
                            if (msg.id == message.id) {
                                val nextReactions = msg.reactions.toMutableMap()
                                if (nextReactions[currentUserId] == emoji) {
                                    nextReactions.remove(currentUserId)
                                } else {
                                    nextReactions[currentUserId] = emoji
                                }
                                msg.copy(reactions = nextReactions)
                            } else msg
                        }
                    }
                }
                .onFailure { emitToast(it.localizedMessage ?: "Could not react") }
        }
    }

    fun deleteMessage(chatId: String, messageId: String) {
        viewModelScope.launch {
            repository.deleteMessage(chatId, messageId)
                .onSuccess {
                    if (_olderMessages.value.isNotEmpty() && _activeChatId.value == chatId) {
                        _olderMessages.value = _olderMessages.value.map { msg ->
                            if (msg.id == messageId) {
                                msg.copy(
                                    deleted = true,
                                    text = "This message was unsent",
                                    imageBase64 = "",
                                    audioBase64 = "",
                                    audioUrl = "",
                                    audioDurationSec = 0L
                                )
                            } else msg
                        }
                    }
                    emitToast("Message unsent")
                }
                .onFailure { emitToast(it.localizedMessage ?: "Could not unsend message") }
        }
    }

    fun createPost(
        caption: String,
        location: String,
        imageBase64: String?,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            repository.createPost(resolveMyPublicProfile(), caption, location, imageBase64)
                .onSuccess {
                    emitToast("Post shared")
                    onDone()
                }
                .onFailure { emitToast(it.localizedMessage ?: "Failed to create post") }
        }
    }

    fun deletePost(postId: String) {
        viewModelScope.launch {
            repository.deletePost(postId)
                .onSuccess {
                    _olderPosts.value = _olderPosts.value.filterNot { it.id == postId }
                    emitToast("Post deleted")
                }
                .onFailure { emitToast(it.localizedMessage ?: "Failed to delete post") }
        }
    }

    fun toggleLike(post: FeedPost) {
        val now = System.currentTimeMillis()
        val isCurrentlyLiked = currentUserId in post.likedByUids
        val isLiking = !isCurrentlyLiked

        viewModelScope.launch {
            repository.toggleLike(post)
                .onSuccess {
                    if (_olderPosts.value.isNotEmpty()) {
                        _olderPosts.value = _olderPosts.value.map { item ->
                            if (item.id == post.id) {
                                val nextLiked = if (currentUserId in item.likedByUids) {
                                    item.likedByUids.filterNot { it == currentUserId }
                                } else {
                                    (item.likedByUids + currentUserId).distinct()
                                }
                                item.copy(
                                    likedByUids = nextLiked,
                                    likesCount = nextLiked.size.toLong()
                                )
                            } else item
                        }
                    }

                    if (isLiking && post.authorId != currentUserId) {
                        val lastSent = postLikeCooldownMap[post.id] ?: 0L
                        if (now - lastSent > 8_000L) {
                            postLikeCooldownMap[post.id] = now
                            val myProf = resolveMyPublicProfile()
                            dispatchSocialPushNotification(
                                recipientUid = post.authorId,
                                senderName = myProf.displayName,
                                preview = "${myProf.displayName} liked your post: \"${post.caption.take(50)}\"",
                                chatId = "post_${post.id}"
                            )
                        }
                    }
                }
                .onFailure { emitToast(it.localizedMessage ?: "Could not update like") }
        }
    }

    fun toggleSave(postId: String, currentlySaved: Boolean) {
        viewModelScope.launch {
            repository.toggleSave(postId, currentlySaved)
                .onSuccess { nowSaved ->
                    emitToast(if (nowSaved) "Saved to collection" else "Removed from saved")
                }
                .onFailure { emitToast(it.localizedMessage ?: "Could not save post") }
        }
    }

    fun addComment(
        post: FeedPost,
        text: String,
        replyToCommentId: String = "",
        replyToAuthorName: String = "",
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            val myProf = resolveMyPublicProfile()
            repository.addComment(post, myProf, text, replyToCommentId, replyToAuthorName)
                .onSuccess {
                    if (_olderPosts.value.isNotEmpty()) {
                        _olderPosts.value = _olderPosts.value.map { item ->
                            if (item.id == post.id) item.copy(commentsCount = item.commentsCount + 1L)
                            else item
                        }
                    }
                    if (_hydratedSavedPosts.value.containsKey(post.id)) {
                        val existing = _hydratedSavedPosts.value[post.id]
                        if (existing != null) {
                            _hydratedSavedPosts.value = _hydratedSavedPosts.value + (
                                post.id to existing.copy(commentsCount = existing.commentsCount + 1L)
                            )
                        }
                    }
                    if (post.authorId != currentUserId) {
                        dispatchSocialPushNotification(
                            recipientUid = post.authorId,
                            senderName = myProf.displayName,
                            preview = if (replyToAuthorName.isNotBlank()) {
                                "${myProf.displayName} replied to @$replyToAuthorName: \"${text.trim().take(70)}\""
                            } else {
                                "${myProf.displayName} commented: \"${text.trim().take(70)}\""
                            },
                            chatId = "post_${post.id}"
                        )
                    }
                    onDone()
                }
                .onFailure { emitToast(it.localizedMessage ?: "Failed to post comment") }
        }
    }

    fun voteComment(post: FeedPost, comment: PostComment, isLike: Boolean) {
        val now = System.currentTimeMillis()
        val lastVote = commentVoteCooldownMap[comment.id] ?: 0L
        if (now - lastVote < 1_200L) {
            return
        }
        commentVoteCooldownMap[comment.id] = now

        viewModelScope.launch {
            repository.voteComment(post.id, comment.id, isLike)
                .onFailure { emitToast(it.localizedMessage ?: "Could not update comment reaction") }
        }
    }

    suspend fun getPostById(postId: String): FeedPost? {
        return repository.getPostById(postId).getOrNull()
    }

    fun toggleFollow(targetProfile: PublicProfile) {
        viewModelScope.launch {
            repository.toggleFollow(targetProfile)
                .onSuccess { nowFollowing ->
                    emitToast(
                        if (nowFollowing) "Following @${targetProfile.username}"
                        else "Unfollowed @${targetProfile.username}"
                    )
                }
                .onFailure { emitToast(it.localizedMessage ?: "Failed to update follow") }
        }
    }

    fun createStatus(
        textStatus: Boolean,
        textContent: String,
        gradientIndex: Int,
        fontStyleIndex: Int,
        imageBase64: String?,
        caption: String,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            repository.createStatus(
                profile = resolveMyPublicProfile(),
                textStatus = textStatus,
                textContent = textContent,
                gradientIndex = gradientIndex,
                fontStyleIndex = fontStyleIndex,
                imageBase64 = imageBase64,
                caption = caption
            ).onSuccess {
                emitToast("Status posted for 24 hours")
                onDone()
            }.onFailure {
                emitToast(it.localizedMessage ?: "Failed to post status")
            }
        }
    }

    fun markStatusViewed(status: StatusStory) {
        if (ghostModeEnabled.value) return
        val name = resolveMyPublicProfile().displayName
        viewModelScope.launch {
            repository.markStatusViewed(status, name, myGhostMode = false)
        }
    }

    fun toggleStatusReaction(status: StatusStory, emoji: String) {
        viewModelScope.launch {
            repository.toggleStatusReaction(status.id, emoji)
                .onFailure { emitToast(it.localizedMessage ?: "Could not react to status") }
        }
    }

    fun deleteStatus(statusId: String, onDone: () -> Unit) {
        viewModelScope.launch {
            repository.deleteStatus(statusId)
                .onSuccess {
                    emitToast("Status deleted")
                    onDone()
                }
                .onFailure { emitToast(it.localizedMessage ?: "Could not delete status") }
        }
    }

    fun replyToStatus(
        status: StatusStory,
        replyText: String,
        onSent: (String) -> Unit
    ) {
        viewModelScope.launch {
            val myProf = resolveMyPublicProfile()
            repository.replyToStatus(
                status = status,
                myProfile = myProf,
                directory = directoryState.value,
                replyText = replyText
            ).onSuccess { chatId ->
                dispatchPushNotification(
                    chatId = chatId,
                    participantIds = listOf(currentUserId, status.authorId),
                    senderName = myProf.displayName,
                    preview = replyText.trim()
                )
                emitToast("Reply sent to ${status.authorName}")
                onSent(chatId)
            }.onFailure {
                emitToast(it.localizedMessage ?: "Could not reply to status")
            }
        }
    }

    fun updateProfile(
        displayName: String,
        username: String,
        bio: String,
        about: String,
        avatarBase64: String?,
        bannerBase64: String?,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            repository.updateProfile(displayName, username, bio, about, avatarBase64, bannerBase64)
                .onSuccess {
                    emitToast("Profile updated")
                    onDone()
                }
                .onFailure { emitToast(it.localizedMessage ?: "Could not save profile") }
        }
    }

    fun toggleDarkTheme(enabled: Boolean) {
        viewModelScope.launch {
            themePreferences.setDarkTheme(enabled)
            repository.setDarkThemePreference(enabled)
        }
    }

    fun saveCallRelayConfig(config: CallRelayConfig) {
        viewModelScope.launch {
            themePreferences.setCallRelayConfig(config)
            emitToast(if (config.isConfigured) "TURN relay saved on this device" else "Using default public STUN servers")
        }
    }

    fun checkUsernameAvailable(handle: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            repository.isUsernameAvailable(handle)
                .onSuccess(onResult)
                .onFailure { onResult(false) }
        }
    }

    fun blockUser(target: PublicProfile, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repository.blockUser(target)
                .onSuccess {
                    emitToast("Blocked @${target.username}")
                    onDone()
                }
                .onFailure { emitToast(it.localizedMessage ?: "Could not block user") }
        }
    }

    fun unblockUser(blockedUid: String) {
        viewModelScope.launch {
            repository.unblockUser(blockedUid)
                .onSuccess { emitToast("User unblocked") }
                .onFailure { emitToast(it.localizedMessage ?: "Could not unblock user") }
        }
    }

    fun submitReport(targetType: String, targetId: String, reason: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repository.submitReport(targetType, targetId, reason)
                .onSuccess {
                    emitToast("Report submitted")
                    onDone()
                }
                .onFailure { emitToast(it.localizedMessage ?: "Could not submit report") }
        }
    }

    fun deleteAccount(onDeleted: () -> Unit) {
        viewModelScope.launch {
            repository.deleteMyAccount()
                .onSuccess {
                    emitToast("Account data removed")
                    onDeleted()
                }
                .onFailure { emitToast(it.localizedMessage ?: "Could not delete account data") }
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopWebRtcObservers()
        voiceAudioManager.release()
        webRtcCallManager.release()
    }

    private companion object {
        const val TAG = "PulseGramVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
