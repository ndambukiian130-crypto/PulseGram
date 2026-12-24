package com.example.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ActivityHighlightPreferences
import com.example.data.ActivityNotification
import com.example.data.ActivityNotificationType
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
import com.example.data.EphemeralTimerOption
import com.example.data.FeedPost
import com.example.data.FirestoreInlineMediaAdapter
import com.example.data.IceCandidateDoc
import com.example.data.InAppNotificationBanner
import com.example.data.MediaUploadAdapter
import com.example.data.PendingMessage
import com.example.data.reconcilePendingMessages
import com.example.data.PostComment
import com.example.data.PostVisibility
import com.example.data.PrivateUser
import com.example.data.PublicProfile
import com.example.data.PulseE2eeCrypto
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
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.webrtc.IceCandidate
import java.util.Collections
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

sealed interface UsernameSearchState {
    data object Idle : UsernameSearchState
    data class Searching(val query: String) : UsernameSearchState
    data class Found(val profile: PublicProfile) : UsernameSearchState
    data class NotFound(val query: String) : UsernameSearchState
    data class Error(val message: String) : UsernameSearchState
}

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
    private val locationShareManager = com.example.data.LocationShareManager(appCtx, viewModelScope)
    private val feedbackEffects = com.example.data.FeedbackEffectsManager(appCtx, viewModelScope)
    private val activityHighlightPrefs = ActivityHighlightPreferences(appCtx, currentUserId)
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

    val interactionSoundsEnabled: StateFlow<Boolean> = themePreferences.interactionSoundsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), true)

    val hapticFeedbackEnabled: StateFlow<Boolean> = themePreferences.hapticFeedbackFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), true)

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
    val activeLocationShare: StateFlow<com.example.data.ActiveLocationShare?> = locationShareManager.activeShare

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
    @Volatile
    private var isAppInForeground = true

    private val _dismissedCallIds = MutableStateFlow<Set<String>>(emptySet())
    private val _optimisticOutgoingCall = MutableStateFlow<CallSession?>(null)
    private val _optimisticIncomingCall = MutableStateFlow<CallSession?>(null)
    private val _recentlyEndedCall = MutableStateFlow<CallSession?>(null)
    private val _answeringCallIds = MutableStateFlow<Set<String>>(emptySet())
    private val _pendingAnswerCallId = MutableStateFlow<String?>(null)
    private val cancelledBeforeOfferIds = Collections.synchronizedSet(mutableSetOf<String>())
    private val answeredCallIds = Collections.synchronizedSet(mutableSetOf<String>())
    private val inFlightAnswerIds = Collections.synchronizedSet(mutableSetOf<String>())
    private val appliedIceIds = Collections.synchronizedSet(mutableSetOf<String>())
    private var appliedAnswerForCallId: String? = null
    private var iceObserverJob: Job? = null
    private var activeIceCallId: String? = null
    private var ringTimeoutJob: Job? = null
    private var activeTimeoutCallId: String? = null
    private var connectingTimeoutJob: Job? = null
    private var activeConnectingCallId: String? = null
    private val pendingOutgoingCallIds = Collections.synchronizedSet(mutableSetOf<String>())
    private val trackedCallIds = Collections.synchronizedSet(mutableSetOf<String>())
    private val backgroundNotifiedCallIds = Collections.synchronizedSet(mutableSetOf<String>())
    private val latestCallsById = ConcurrentHashMap<String, CallSession>()
    private val loggedCallIds = Collections.synchronizedSet(mutableSetOf<String>())
    private val inFlightClientMessageIds = Collections.synchronizedSet(mutableSetOf<String>())
    private val recentSendFingerprints = ConcurrentHashMap<String, Long>()
    private val inFlightFileFingerprints = Collections.synchronizedSet(mutableSetOf<String>())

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

    private val _knownProfilesMap = MutableStateFlow<Map<String, PublicProfile>>(emptyMap())
    private val _inspectedProfileId = MutableStateFlow<String?>(null)
    private val _usernameSearchState = MutableStateFlow<UsernameSearchState>(UsernameSearchState.Idle)
    val usernameSearchState: StateFlow<UsernameSearchState> = _usernameSearchState.asStateFlow()

    fun setInspectedProfileId(userId: String?) {
        _inspectedProfileId.value = userId?.trim()?.takeIf { it.isNotEmpty() && it != currentUserId }
    }

    val myPublicProfileState: StateFlow<PublicProfile?> =
        repository.observePublicProfile(currentUserId)
            .catch { emit(null) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    val blockedUsersState: StateFlow<List<BlockedUser>> =
        repository.observeBlockedUsers(currentUserId)
            .catch { emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val blockedUidsState: StateFlow<Set<String>> = blockedUsersState
        .map { list -> list.map { it.blockedUid }.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptySet())

    val currentDeviceId: String = com.example.data.ProfileLinkHelper.getOrCreateDeviceId(appCtx)

    val devicesState: StateFlow<List<com.example.data.DeviceSession>> =
        repository.observeDevices(currentUserId)
            .catch { emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val followingIdsState: StateFlow<Set<String>> =
        repository.observeFollowingIds(currentUserId)
            .catch { emit(emptySet()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptySet())

    val followerIdsState: StateFlow<Set<String>> =
        repository.observeFollowerIds(currentUserId)
            .catch { emit(emptySet()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptySet())

    val mutualFriendIdsState: StateFlow<Set<String>> = combine(
        followingIdsState,
        followerIdsState
    ) { following, followers ->
        following.intersect(followers)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptySet())

    val chatsState: StateFlow<UiState<List<ChatThread>>> =
        repository.observeChats(currentUserId).toUiStateFlow("chats")

    private val connectedPeerIdsState: StateFlow<Set<String>> = combine(
        followingIdsState,
        followerIdsState,
        chatsState
    ) { following, followers, chatsUi ->
        val chatPeers = (chatsUi as? UiState.Success)?.data.orEmpty()
            .flatMap { it.participantIds }
            .filter { it != currentUserId }
            .toSet()
        (following + followers + chatPeers).filter { it.isNotBlank() && it != currentUserId }.toSet()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptySet())

    private val observedPeerIdsState: StateFlow<Set<String>> = combine(
        connectedPeerIdsState,
        _inspectedProfileId
    ) { connected, inspected ->
        if (inspected.isNullOrBlank()) connected else connected + inspected
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptySet())

    private val livePeerProfilesState: StateFlow<Map<String, PublicProfile>> =
        observedPeerIdsState.flatMapLatest { peerIds ->
            repository.observeProfilesByIds(peerIds)
                .catch { emit(emptyMap()) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyMap())

    val allPublicProfilesState: StateFlow<UiState<List<PublicProfile>>> = combine(
        myPublicProfileState,
        _knownProfilesMap,
        livePeerProfilesState
    ) { myProf, knownMap, liveMap ->
        val merged = buildMap<String, PublicProfile> {
            knownMap.forEach { (id, profile) -> put(id, profile) }
            // Live Firestore snapshots always win so avatars, bios, and counts stay fresh.
            liveMap.forEach { (id, profile) -> put(id, profile) }
            myProf?.let { put(currentUserId, it) }
        }
        val combined = merged.values
            .distinctBy { it.userId }
            .sortedBy { it.displayName.lowercase() }
        UiState.Success(combined)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val directoryState: StateFlow<List<PublicProfile>> = combine(
        allPublicProfilesState,
        observedPeerIdsState,
        blockedUidsState
    ) { state, peerIds, blocked ->
        (state as? UiState.Success)?.data
            ?.filter { it.userId != currentUserId && it.userId in peerIds && it.userId !in blocked }
            .orEmpty()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val followersProfilesState: StateFlow<List<PublicProfile>> = combine(
        followerIdsState,
        allPublicProfilesState
    ) { followerIds, profilesUi ->
        val profiles = (profilesUi as? UiState.Success)?.data.orEmpty().associateBy { it.userId }
        followerIds.map { uid ->
            profiles[uid] ?: PublicProfile(
                userId = uid,
                displayName = "Pulse User",
                username = uid.take(8)
            )
        }.sortedBy { it.displayName.lowercase() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val followingProfilesState: StateFlow<List<PublicProfile>> = combine(
        followingIdsState,
        allPublicProfilesState
    ) { followingIds, profilesUi ->
        val profiles = (profilesUi as? UiState.Success)?.data.orEmpty().associateBy { it.userId }
        followingIds.map { uid ->
            profiles[uid] ?: PublicProfile(
                userId = uid,
                displayName = "Pulse User",
                username = uid.take(8)
            )
        }.sortedBy { it.displayName.lowercase() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val savedPostTagsState: StateFlow<Map<String, List<String>>> =
        repository.observeSavedPostsTags(currentUserId)
            .catch { emit(emptyMap()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyMap())

    val savedPostIdsState: StateFlow<Set<String>> =
        savedPostTagsState
            .map { it.keys }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptySet())

    private val _feedRefreshTrigger = MutableStateFlow(0)
    private val _optimisticMyPosts = MutableStateFlow<List<FeedPost>>(emptyList())

    private fun <T> Flow<T>.retryTransientFirestore(label: String): Flow<T> =
        retryWhen { cause, attempt ->
            val firestoreError = generateSequence(cause) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && cause is CancellationException) throw cause
            val shouldRetry = attempt < 3L
            if (shouldRetry) {
                Log.w(TAG, "Retrying $label listener (attempt ${attempt + 1}) after error", firestoreError ?: cause)
                delay(1500L * (attempt + 1L))
            }
            shouldRetry
        }

    private val headPostsPageState: StateFlow<UiState<CursorPage<FeedPost>>> =
        _feedRefreshTrigger.flatMapLatest {
            var previousHeadItems: List<FeedPost> = emptyList()
            repository.observeLatestPostsPage(currentUserId)
                .retryTransientFirestore("public_posts")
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
                    Log.w(TAG, "Error observing public_posts", firestoreError ?: error)
                    emit(UiState.Error((firestoreError ?: error).localizedMessage ?: "Failed to load posts"))
                }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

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

    private val myPostsState: StateFlow<List<FeedPost>> =
        _feedRefreshTrigger.flatMapLatest {
            repository.observeMyPosts(currentUserId)
                .retryTransientFirestore("my_posts")
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    Log.w(TAG, "Error observing my_posts", firestoreError ?: error)
                    emit(emptyList())
                }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    private val followedFriendsPostsState: StateFlow<List<FeedPost>> =
        combine(_feedRefreshTrigger, followingIdsState) { _, followed -> followed }
            .flatMapLatest { followed ->
                repository.observeFollowedFriendsPosts(currentUserId, followed)
                    .retryTransientFirestore("friends_posts")
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        Log.w(TAG, "Error observing friends_posts", firestoreError ?: error)
                        emit(emptyList())
                    }
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    private val friendsOfFriendsPostsState: StateFlow<List<FeedPost>> =
        _feedRefreshTrigger.flatMapLatest {
            repository.observeFriendsOfFriendsPosts(currentUserId)
                .retryTransientFirestore("fof_posts")
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    Log.w(TAG, "Error observing fof_posts", firestoreError ?: error)
                    emit(emptyList())
                }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val postsState: StateFlow<UiState<List<FeedPost>>> = combine(
        headPostsPageState,
        _olderPosts,
        myPostsState,
        _optimisticMyPosts,
        followedFriendsPostsState,
        friendsOfFriendsPostsState,
        followingIdsState,
        blockedUidsState
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val headUi = values[0] as UiState<CursorPage<FeedPost>>
        @Suppress("UNCHECKED_CAST")
        val older = values[1] as List<FeedPost>
        @Suppress("UNCHECKED_CAST")
        val myPosts = values[2] as List<FeedPost>
        @Suppress("UNCHECKED_CAST")
        val optimisticMyPosts = values[3] as List<FeedPost>
        @Suppress("UNCHECKED_CAST")
        val friendsPosts = values[4] as List<FeedPost>
        @Suppress("UNCHECKED_CAST")
        val fofPosts = values[5] as List<FeedPost>
        @Suppress("UNCHECKED_CAST")
        val followingIds = values[6] as Set<String>
        @Suppress("UNCHECKED_CAST")
        val blocked = values[7] as Set<String>

        val publicHead = (headUi as? UiState.Success)?.data?.items.orEmpty()
        val merged = (myPosts + optimisticMyPosts + friendsPosts + fofPosts + publicHead + older)
            .distinctBy { it.id }
            .filter { post ->
                post.authorId !in blocked && (
                    post.authorId == currentUserId ||
                        post.postVisibility == PostVisibility.PUBLIC ||
                        (post.postVisibility == PostVisibility.FRIENDS && post.authorId in followingIds) ||
                        (post.postVisibility == PostVisibility.FRIENDS_OF_FRIENDS && (
                            post.authorId in followingIds || currentUserId in post.fofAudienceUids
                            ))
                    )
            }
            .sortedByDescending { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }

        when {
            merged.isNotEmpty() || headUi is UiState.Success -> UiState.Success(merged)
            headUi is UiState.Error -> headUi
            else -> UiState.Loading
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
        mutualFriendIdsState.flatMapLatest { mutualFriends ->
            repository.observeStatusesForAuthors(currentUserId, mutualFriends)
                .toUiStateFlow("statuses")
        },
        mutualFriendIdsState,
        blockedUidsState
    ) { statusUi, mutualFriends, blocked ->
        when (statusUi) {
            is UiState.Success -> UiState.Success(
                statusUi.data.filter { story ->
                    story.authorId !in blocked && (
                        story.authorId == currentUserId || story.authorId in mutualFriends
                        )
                }
            )
            else -> statusUi
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    private val remoteNotificationsState: StateFlow<List<ActivityNotification>> =
        repository.observeNotifications(currentUserId)
            .catch { emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val activityHighlightsState: StateFlow<List<ActivityNotification>> = combine(
        remoteNotificationsState,
        postsState,
        followersProfilesState,
        statusesState,
        allPublicProfilesState,
        activityHighlightPrefs.readIds,
        activityHighlightPrefs.dismissedIds
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val remote = values[0] as List<ActivityNotification>
        @Suppress("UNCHECKED_CAST")
        val postsUi = values[1] as UiState<List<FeedPost>>
        @Suppress("UNCHECKED_CAST")
        val followers = values[2] as List<PublicProfile>
        @Suppress("UNCHECKED_CAST")
        val statusesUi = values[3] as UiState<List<StatusStory>>
        @Suppress("UNCHECKED_CAST")
        val profilesUi = values[4] as UiState<List<PublicProfile>>
        @Suppress("UNCHECKED_CAST")
        val localReadIds = values[5] as Set<String>
        @Suppress("UNCHECKED_CAST")
        val dismissedIds = values[6] as Set<String>

        val profilesById = (profilesUi as? UiState.Success)?.data.orEmpty().associateBy { it.userId }
        val posts = (postsUi as? UiState.Success)?.data.orEmpty()
        val statuses = (statusesUi as? UiState.Success)?.data.orEmpty()

        val remoteKeys = remote.mapTo(HashSet(remote.size)) { item ->
            "${item.type}|${item.actorUid}|${item.targetId}"
        }

        val derived = mutableListOf<ActivityNotification>()

        // Derive likes on the current user's posts if no Firestore doc already covers the pair.
        posts.asSequence()
            .filter { it.authorId == currentUserId }
            .forEach { post ->
                post.likedByUids.asSequence()
                    .filter { it != currentUserId }
                    .forEach { likerUid ->
                        val dedupKey = "${ActivityNotificationType.LIKE.wireValue}|$likerUid|${post.id}"
                        val derivedId = "${ActivityNotification.DERIVED_PREFIX}like_${post.id}_$likerUid"
                        if (dedupKey !in remoteKeys && derivedId !in dismissedIds) {
                            val actor = profilesById[likerUid]
                            derived.add(
                                ActivityNotification(
                                    id = derivedId,
                                    recipientUid = currentUserId,
                                    actorUid = likerUid,
                                    actorName = actor?.displayName?.ifBlank { "Pulse User" } ?: "Pulse User",
                                    actorHandle = actor?.username.orEmpty(),
                                    actorAvatarBase64 = actor?.avatarBase64.orEmpty(),
                                    type = ActivityNotificationType.LIKE.wireValue,
                                    targetId = post.id,
                                    targetSnippet = post.caption.trim().take(120),
                                    read = derivedId in localReadIds,
                                    createdAt = post.updatedAt ?: post.createdAt,
                                    updatedAt = post.updatedAt ?: post.createdAt
                                )
                            )
                        }
                    }
            }

        // Derive current followers if no Firestore follow notification covers them.
        followers.forEach { follower ->
            if (follower.userId != currentUserId) {
                val dedupKey = "${ActivityNotificationType.FOLLOW.wireValue}|${follower.userId}|${follower.userId}"
                val derivedId = "${ActivityNotification.DERIVED_PREFIX}follow_${follower.userId}"
                if (dedupKey !in remoteKeys && derivedId !in dismissedIds) {
                    derived.add(
                        ActivityNotification(
                            id = derivedId,
                            recipientUid = currentUserId,
                            actorUid = follower.userId,
                            actorName = follower.displayName.ifBlank { "Pulse User" },
                            actorHandle = follower.username,
                            actorAvatarBase64 = follower.avatarBase64,
                            type = ActivityNotificationType.FOLLOW.wireValue,
                            targetId = follower.userId,
                            targetSnippet = "",
                            read = derivedId in localReadIds,
                            createdAt = follower.updatedAt ?: follower.createdAt,
                            updatedAt = follower.updatedAt ?: follower.createdAt
                        )
                    )
                }
            }
        }

        // Derive story reactions on the current user's active stories.
        statuses.asSequence()
            .filter { it.authorId == currentUserId }
            .forEach { story ->
                story.reactions.forEach { (reactorUid, emoji) ->
                    if (reactorUid != currentUserId && emoji.isNotBlank()) {
                        val dedupKey = "${ActivityNotificationType.STORY_REACTION.wireValue}|$reactorUid|${story.id}"
                        val derivedId = "${ActivityNotification.DERIVED_PREFIX}story_${story.id}_$reactorUid"
                        if (dedupKey !in remoteKeys && derivedId !in dismissedIds) {
                            val actor = profilesById[reactorUid]
                            derived.add(
                                ActivityNotification(
                                    id = derivedId,
                                    recipientUid = currentUserId,
                                    actorUid = reactorUid,
                                    actorName = actor?.displayName?.ifBlank { "Pulse User" } ?: "Pulse User",
                                    actorHandle = actor?.username.orEmpty(),
                                    actorAvatarBase64 = actor?.avatarBase64.orEmpty(),
                                    type = ActivityNotificationType.STORY_REACTION.wireValue,
                                    targetId = story.id,
                                    targetSnippet = emoji,
                                    read = derivedId in localReadIds,
                                    createdAt = story.updatedAt ?: story.createdAt,
                                    updatedAt = story.updatedAt ?: story.createdAt
                                )
                            )
                        }
                    }
                }
            }

        (remote.filter { it.id !in dismissedIds } + derived)
            .distinctBy { it.id }
            .sortedByDescending { it.createdAt?.toDate()?.time ?: it.updatedAt?.toDate()?.time ?: 0L }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val unreadActivityCountState: StateFlow<Int> = activityHighlightsState
        .map { list -> list.count { !it.read } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), 0)

    private val callSessionsFlow: Flow<List<CallSession>> =
        repository.observeActiveCalls(currentUserId)
            .catch { emit(emptyList()) }

    val callHistoryState: StateFlow<List<CallSession>> = combine(
        callSessionsFlow,
        blockedUidsState
    ) { calls, blocked ->
        calls
            .distinctBy { it.id }
            .filter { call ->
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
        _dismissedCallIds,
        _optimisticOutgoingCall,
        _optimisticIncomingCall,
        _recentlyEndedCall,
        _answeringCallIds
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val calls = values[0] as List<CallSession>
        @Suppress("UNCHECKED_CAST")
        val dismissed = values[1] as Set<String>
        val optimisticOutgoing = values[2] as CallSession?
        val optimisticIncoming = values[3] as CallSession?
        val recentlyEnded = values[4] as CallSession?
        @Suppress("UNCHECKED_CAST")
        val answering = values[5] as Set<String>

        val nowMs = System.currentTimeMillis()
        val liveRemote = calls.firstOrNull { call ->
            val ageMs = nowMs - (call.updatedAt?.toDate()?.time ?: call.createdAt?.toDate()?.time ?: nowMs)
            val isLiveStatus = call.status in setOf("ringing", "connecting", "connected", "failed")
            val isFresh = call.status == "connected" || call.id in answering || ageMs < 2 * 60 * 1000L
            isFresh && isLiveStatus && call.id !in dismissed
        }?.let { call ->
            if (call.id in answering && call.status == "ringing") {
                call.copy(status = "connecting")
            } else {
                call
            }
        }
        if (liveRemote != null) {
            liveRemote
        } else {
            val remoteById = calls.associateBy { it.id }
            val validOutgoing = optimisticOutgoing?.takeIf { opt ->
                opt.id !in dismissed &&
                    opt.id !in cancelledBeforeOfferIds &&
                    remoteById[opt.id]?.status !in setOf("missed", "declined", "ended", "failed")
            }
            val validIncoming = optimisticIncoming?.takeIf { opt ->
                opt.id !in dismissed &&
                    remoteById[opt.id]?.status !in setOf("missed", "declined", "ended", "failed")
            }?.let { opt ->
                if (opt.id in answering && opt.status == "ringing") {
                    opt.copy(status = "connecting")
                } else {
                    opt
                }
            }
            validOutgoing ?: validIncoming ?: recentlyEnded?.takeIf { it.id !in dismissed }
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
                    is UiState.Success -> {
                        val merged = CursorPaginationMerger.mergeMessages(head = headUi.data.items, older = older)
                        val openChatId = _activeChatId.value
                        if (!openChatId.isNullOrBlank()) {
                            val currentPending = _pendingMessages.value
                            if (currentPending.isNotEmpty() && merged.isNotEmpty()) {
                                val reconciled = reconcilePendingMessages(
                                    pending = currentPending,
                                    confirmedMessages = merged
                                )
                                if (reconciled.size != currentPending.size) {
                                    _pendingMessages.value = reconciled
                                }
                            }
                            if (merged.isNotEmpty()) {
                                _chatSearchMessages.value = _chatSearchMessages.value + (openChatId to merged)
                            }
                        }
                        UiState.Success(merged)
                    }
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
                    repository.registerCurrentDevice(appCtx)
                    pendingFcmToken?.let { token ->
                        pendingFcmToken = null
                        repository.saveFcmToken(token)
                    }
                }
                .onFailure { emitToast(it.localizedMessage ?: "Unable to initialize workspace") }
        }

        viewModelScope.launch {
            themePreferences.interactionSoundsFlow.collect { enabled ->
                feedbackEffects.soundsEnabled = enabled
            }
        }
        viewModelScope.launch {
            themePreferences.hapticFeedbackFlow.collect { enabled ->
                feedbackEffects.hapticsEnabled = enabled
            }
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
                        val isOpenChat = _activeChatId.value == chat.id ||
                            PulseNotificationHelper.activeForegroundChatId == chat.id
                        if (isAppInForeground &&
                            msgTime > prevTime &&
                            unreadForMe &&
                            chat.lastMessageSenderId.isNotBlank() &&
                            chat.lastMessageSenderId != currentUserId &&
                            !isOpenChat &&
                            activeCallSessionState.value == null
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

        // Sync WebRTC P2P ICE Connected state back into Firestore call document
        viewModelScope.launch {
            combine(webRtcCallManager.icePhase, activeCallSessionState) { phase, call ->
                phase to call
            }.collectLatest { (phase, call) ->
                if (call == null || call.id in _dismissedCallIds.value) return@collectLatest
                if (phase == WebRtcIcePhase.CONNECTED) {
                    cancelConnectingTimeout(call.id)
                    PulseNotificationHelper.stopDialingTone()
                    PulseNotificationHelper.stopRinging()
                    cancelRingTimeout(call.id)
                    if (call.status in setOf("ringing", "connecting")) {
                        repository.updateCallStatus(call.id, "connected")
                    }
                }
            }
        }

        // Observe call session transitions (including remote decline/end/timeout) to cancel ring timers
        // immediately, sync outgoing UI terminal status, and record declined/ended calls once.
        viewModelScope.launch {
            callSessionsFlow.collectLatest { calls ->
                val nowMs = System.currentTimeMillis()
                val optCall = _optimisticOutgoingCall.value
                if (optCall != null && calls.any { it.id == optCall.id }) {
                    _optimisticOutgoingCall.value = null
                }
                val optIncoming = _optimisticIncomingCall.value
                if (optIncoming != null && calls.any { it.id == optIncoming.id }) {
                    _optimisticIncomingCall.value = null
                }
                val pendingAnswerTarget = _pendingAnswerCallId.value
                calls.forEach { call ->
                    latestCallsById[call.id] = call
                    if (pendingAnswerTarget != null &&
                        call.id == pendingAnswerTarget &&
                        call.status in setOf("missed", "declined", "ended", "failed")
                    ) {
                        _pendingAnswerCallId.value = null
                        emitToast("Call already ended")
                    }
                    val ageMs = nowMs - (call.updatedAt?.toDate()?.time ?: call.createdAt?.toDate()?.time ?: nowMs)
                    if (call.status in setOf("ringing", "connecting", "connected") &&
                        (call.status == "connected" || call.id in answeredCallIds || ageMs < 2 * 60 * 1000L) &&
                        call.id !in _dismissedCallIds.value
                    ) {
                        trackedCallIds.add(call.id)
                    }
                    if (!isAppInForeground &&
                        call.calleeId == currentUserId &&
                        call.status == "ringing" &&
                        call.id !in answeredCallIds &&
                        call.id !in _answeringCallIds.value &&
                        call.id !in _dismissedCallIds.value &&
                        ageMs < 60_000L &&
                        PulseNotificationHelper.activeCallId != call.id &&
                        backgroundNotifiedCallIds.add(call.id)
                    ) {
                        PulseNotificationHelper.showIncomingCallNotification(
                            context = appCtx,
                            callId = call.id,
                            callerName = call.callerName.ifBlank { "PulseGram Caller" },
                            isVideo = call.callType == "video"
                        )
                    }
                    if (call.status in setOf("missed", "declined", "ended", "failed") &&
                        trackedCallIds.remove(call.id)
                    ) {
                        pendingOutgoingCallIds.remove(call.id)
                        inFlightAnswerIds.remove(call.id)
                        _answeringCallIds.value = _answeringCallIds.value - call.id
                        if (_pendingAnswerCallId.value == call.id) {
                            _pendingAnswerCallId.value = null
                        }
                        if (_optimisticOutgoingCall.value?.id == call.id) {
                            _optimisticOutgoingCall.value = null
                        }
                        if (_optimisticIncomingCall.value?.id == call.id) {
                            _optimisticIncomingCall.value = null
                        }
                        cancelRingTimeout(call.id)
                        PulseNotificationHelper.stopDialingTone()
                        PulseNotificationHelper.stopRinging()
                        PulseNotificationHelper.dismissCallNotification(appCtx, call.id)
                        if (activeIceCallId == call.id) {
                            stopWebRtcObservers()
                            webRtcCallManager.closeSession()
                        }
                        if (call.id !in _dismissedCallIds.value) {
                            _recentlyEndedCall.value = call
                            val statusMessage = when (call.status) {
                                "declined" -> "Call declined"
                                "ended" -> "Call ended"
                                "missed" -> "No answer"
                                else -> "WebRTC/ICE connection failed — check network or TURN settings"
                            }
                            emitToast(statusMessage)
                            val lingerMs = if (call.status == "failed") 6_000L else 1_300L
                            launch {
                                delay(lingerMs)
                                _dismissedCallIds.value = _dismissedCallIds.value + call.id
                                if (_recentlyEndedCall.value?.id == call.id) {
                                    _recentlyEndedCall.value = null
                                }
                            }
                        }
                        if (call.id !in loggedCallIds) {
                            val isPrimaryWriter = when (call.status) {
                                "declined" -> call.calleeId == currentUserId
                                else -> call.callerId == currentUserId
                            }
                            val peer = resolveCallPeer(call)
                            if (peer != null) {
                                launch {
                                    // Deterministic writer + server transaction on callmsg_<callId>:
                                    // primary side writes right away; secondary side only backfills
                                    // after a grace delay if the primary device was killed/offline.
                                    if (!isPrimaryWriter) delay(1_400L)
                                    logCallEventOnce(
                                        callId = call.id,
                                        peer = peer,
                                        callType = call.callType,
                                        callStatus = call.status
                                    )
                                }
                            }
                        }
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
                    pendingOutgoingCallIds.clear()
                    inFlightAnswerIds.clear()
                    _answeringCallIds.value = emptySet()
                    cancelRingTimeout()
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

                // Terminal preview state already closed WebRTC; don't re-start ICE observers
                if (call.status in setOf("missed", "declined", "ended", "failed")) {
                    foregroundRingingCallId = null
                    cancelRingTimeout(call.id)
                    cancelConnectingTimeout(call.id)
                    PulseNotificationHelper.stopDialingTone()
                    PulseNotificationHelper.stopRinging()
                    return@collectLatest
                }

                // Complete deferred notification "Answer" action once CallSession arrives
                val deferredAnswerId = _pendingAnswerCallId.value
                if (deferredAnswerId != null &&
                    call.id == deferredAnswerId &&
                    call.calleeId == currentUserId &&
                    call.status == "ringing" &&
                    call.offerSdp.isNotBlank()
                ) {
                    _pendingAnswerCallId.value = null
                    val hasMicPerm = ContextCompat.checkSelfPermission(
                        appCtx,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    if (hasMicPerm) {
                        acceptIncomingCall(call)
                    } else {
                        emitToast("Tap Answer to grant microphone permission")
                    }
                    return@collectLatest
                }

                // Incoming ringing call inside app -> play configured ringtone & vibration once per callId
                if (call.calleeId == currentUserId &&
                    call.status == "ringing" &&
                    call.id !in answeredCallIds &&
                    call.id !in _answeringCallIds.value &&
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
                    cancelRingTimeout(call.id)
                    val applied = webRtcCallManager.applyRemoteAnswer(call.answerSdp) { err ->
                        viewModelScope.launch {
                            emitToast("Call SDP error: $err")
                            repository.updateCallStatus(call.id, "failed")
                        }
                    }
                    if (applied) {
                        appliedAnswerForCallId = call.id
                    }
                }

                if (call.status != "ringing") {
                    if (foregroundRingingCallId == call.id) {
                        foregroundRingingCallId = null
                    }
                    pendingOutgoingCallIds.remove(call.id)
                    cancelRingTimeout(call.id)
                    PulseNotificationHelper.stopDialingTone()
                    PulseNotificationHelper.stopRinging()
                    PulseNotificationHelper.dismissCallNotification(appCtx, call.id)
                }

                if (call.status == "connecting" && webRtcCallManager.icePhase.value != WebRtcIcePhase.CONNECTED) {
                    ensureConnectingWatchdog(call)
                } else if (call.status == "connected") {
                    cancelConnectingTimeout(call.id)
                }

                if (activeIceCallId != call.id &&
                    call.status in setOf("ringing", "connecting", "connected") &&
                    (call.callerId == currentUserId || call.status in setOf("connecting", "connected"))
                ) {
                    startObservingIceCandidates(call.id)
                }
            }
        }
    }

    private fun showInAppBanner(banner: InAppNotificationBanner) {
        if (!isAppInForeground ||
            _activeChatId.value == banner.chatId ||
            PulseNotificationHelper.activeForegroundChatId == banner.chatId ||
            activeCallSessionState.value != null
        ) {
            return
        }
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

    fun pauseInAppBannerAutoHide() {
        bannerAutoHideJob?.cancel()
    }

    fun dismissInAppBannerForChat(chatId: String) {
        if (_inAppBanner.value?.chatId == chatId) {
            dismissInAppBanner()
        }
    }

    fun sendQuickReplyFromBanner(
        chatId: String,
        text: String,
        onComplete: (Boolean) -> Unit = {}
    ) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            onComplete(false)
            return
        }
        val currentChats = (chatsState.value as? UiState.Success)?.data.orEmpty()
        val targetChat = currentChats.firstOrNull { it.id == chatId }
        if (targetChat == null) {
            emitToast("Could not find conversation for reply")
            onComplete(false)
            return
        }
        val myProf = resolveMyPublicProfile()
        feedbackEffects.playMessageSent()
        viewModelScope.launch {
            repository.sendMessage(
                chat = targetChat,
                myProfile = myProf,
                text = trimmed
            ).onSuccess {
                if (!ghostModeEnabled.value) {
                    runCatching {
                        repository.markChatOpened(
                            chat = targetChat,
                            currentMessages = emptyList(),
                            myGhostMode = false
                        )
                    }
                }
                dispatchPushNotification(
                    chatId = targetChat.id,
                    participantIds = targetChat.participantIds,
                    senderName = myProf.displayName,
                    preview = trimmed
                )
                dismissInAppBannerForChat(chatId)
                emitToast("Reply sent")
                onComplete(true)
            }.onFailure { err ->
                emitToast(err.localizedMessage ?: "Failed to send reply")
                onComplete(false)
            }
        }
    }

    fun refreshData() {
        _feedRefreshTrigger.value += 1
        viewModelScope.launch {
            repository.ensureUserWorkspace()
        }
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
        isAppInForeground = true
        PulseNotificationHelper.isAppInForeground = true
        _activeChatId.value?.let { openId ->
            PulseNotificationHelper.cancelChatNotification(appCtx, openId)
            dismissInAppBannerForChat(openId)
        }
        viewModelScope.launch {
            repository.setOnlinePresence(online = true, ghostMode = ghostModeEnabled.value)
        }
    }

    fun onAppBackground() {
        isAppInForeground = false
        PulseNotificationHelper.isAppInForeground = false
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

    fun updatePrivacyCheckupSettings(settings: com.example.data.PrivacyCheckupSettings) {
        viewModelScope.launch {
            repository.updatePrivacyCheckupSettings(settings)
                .onSuccess {
                    emitToast("Privacy Checkup saved (${settings.levelLabel})")
                }
                .onFailure {
                    emitToast(it.localizedMessage ?: "Failed to update privacy settings")
                }
        }
    }

    fun updateAddMeSettings(settings: com.example.data.AddMeSettings) {
        viewModelScope.launch {
            repository.updateAddMeSettings(settings)
                .onSuccess {
                    emitToast("Adding methods updated (${settings.enabledCount}/3 on)")
                }
                .onFailure {
                    emitToast(it.localizedMessage ?: "Failed to update adding methods")
                }
        }
    }

    fun removeDevice(deviceId: String) {
        viewModelScope.launch {
            repository.removeDevice(deviceId)
                .onSuccess {
                    emitToast(
                        if (deviceId == currentDeviceId) "This device session was cleared"
                        else "Device removed from your account"
                    )
                }
                .onFailure {
                    emitToast(it.localizedMessage ?: "Could not remove device")
                }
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

    fun toggleInteractionSounds(enabled: Boolean) {
        feedbackEffects.soundsEnabled = enabled
        viewModelScope.launch {
            themePreferences.setInteractionSounds(enabled)
            if (enabled) {
                feedbackEffects.playPreviewSound()
            }
        }
    }

    fun toggleHapticFeedback(enabled: Boolean) {
        feedbackEffects.hapticsEnabled = enabled
        viewModelScope.launch {
            themePreferences.setHapticFeedback(enabled)
            if (enabled) {
                feedbackEffects.playPreviewHaptic()
            }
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
        if (currentMessages.isNotEmpty()) {
            _pendingMessages.value = reconcilePendingMessages(
                pending = _pendingMessages.value,
                confirmedMessages = currentMessages
            )
        }
        PulseNotificationHelper.cancelChatNotification(appCtx, chat.id)
        dismissInAppBannerForChat(chat.id)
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

    fun onChatSearchQueryChanged(
        query: String,
        chats: List<ChatThread>,
        hasActiveContentFilter: Boolean = false
    ) {
        val trimmed = query.trim()
        chatSearchJob?.cancel()
        if (trimmed.isEmpty() && !hasActiveContentFilter) {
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
            delay(if (trimmed.isEmpty()) 60L else 180L)
            _isSearchingChatHistory.value = true
            try {
                val updated = _chatSearchMessages.value.toMutableMap()
                for (chunk in staleChats.chunked(6)) {
                    chunk.forEach { chat ->
                        try {
                            val msgs = repository.fetchRecentMessagesForChat(currentUserId, chat.id, perChatLimit = 35L)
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

    fun setChatEphemeralTimer(chat: ChatThread, ttlSec: Long) {
        viewModelScope.launch {
            repository.updateChatEphemeralTimer(chat.id, ttlSec)
                .onSuccess {
                    val label = EphemeralTimerOption.fromSeconds(ttlSec).displayLabel
                    emitToast(
                        if (ttlSec <= 0L) "Disappearing messages turned off"
                        else "Disappearing messages set to $label"
                    )
                }
                .onFailure { emitToast(it.localizedMessage ?: "Could not update disappearing timer") }
        }
    }

    private val purgingExpiredMessageIds = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    fun purgeExpiredMessages(chatId: String, expiredIds: List<String>) {
        val toPurge = expiredIds.filter { id ->
            id.isNotBlank() && purgingExpiredMessageIds.add("$chatId|$id")
        }
        if (toPurge.isEmpty()) return
        val purgeSet = toPurge.toSet()
        _olderMessages.value = _olderMessages.value.filterNot { it.id in purgeSet }
        _chatSearchMessages.value[chatId]?.let { existing ->
            _chatSearchMessages.value = _chatSearchMessages.value + (chatId to existing.filterNot { it.id in purgeSet })
        }
        viewModelScope.launch {
            repository.purgeExpiredMessages(chatId, toPurge)
                .onFailure {
                    toPurge.forEach { purgingExpiredMessageIds.remove("$chatId|$it") }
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
            val uploaded = mediaUploadAdapter.prepareVoiceNote(file, durationSec, chatId = chat.id)
            PulseE2eeCrypto.scrubTempAudioFile(file)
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
                    feedbackEffects.playMessageSent()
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
            chatId = message.chatId,
            onError = { emitToast(it) }
        )
    }

    fun seekVoicePlayback(message: ChatMessage, fraction: Float) {
        voiceAudioManager.seekPlayback(message.id, fraction)
    }

    fun cycleVoicePlaybackSpeed() {
        voiceAudioManager.cyclePlaybackSpeed()
    }

    fun cycleVoiceFilter() {
        voiceAudioManager.cycleVoiceFilter()
    }

    // --- WebRTC 1-on-1 Calls ---

    fun startCall(peer: PublicProfile, isVideo: Boolean) {
        if (activeCallSessionState.value != null || pendingOutgoingCallIds.isNotEmpty()) {
            emitToast("A call is already active")
            return
        }
        val callId = "call_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val callTypeWire = if (isVideo) "video" else "voice"
        val participants = listOf(currentUserId, peer.userId)
        val myProfSnapshot = resolveMyPublicProfile()
        pendingOutgoingCallIds.add(callId)
        trackedCallIds.add(callId)
        iceObserverJob?.cancel()
        iceObserverJob = null
        activeIceCallId = null
        appliedIceIds.clear()
        appliedAnswerForCallId = null
        _optimisticOutgoingCall.value = CallSession(
            id = callId,
            callerId = currentUserId,
            callerName = myProfSnapshot.displayName.ifBlank { "Pulse User" },
            callerAvatarBase64 = myProfSnapshot.avatarBase64,
            calleeId = peer.userId,
            calleeName = peer.displayName.ifBlank { "Pulse User" },
            calleeAvatarBase64 = peer.avatarBase64,
            participantIds = participants,
            callType = callTypeWire,
            status = "ringing"
        )
        PulseNotificationHelper.startDialingTone(appCtx)

        cancelRingTimeout()
        activeTimeoutCallId = callId
        ringTimeoutJob = viewModelScope.launch {
            delay(30_000L)
            if (!isActive || activeTimeoutCallId != callId) return@launch
            val current = latestCallsById[callId] ?: activeCallSessionState.value
            if (current != null &&
                current.id == callId &&
                current.status == "ringing" &&
                current.answerSdp.isBlank() &&
                callId !in answeredCallIds &&
                callId !in _answeringCallIds.value &&
                callId !in _dismissedCallIds.value
            ) {
                _dismissedCallIds.value = _dismissedCallIds.value + callId
                if (_optimisticOutgoingCall.value?.id == callId) {
                    _optimisticOutgoingCall.value = null
                }
                pendingOutgoingCallIds.remove(callId)
                trackedCallIds.remove(callId)
                stopWebRtcObservers()
                webRtcCallManager.closeSession()
                val authoritativeStatus = repository.updateCallStatus(callId, "missed")
                    .getOrDefault("missed")
                logCallEventOnce(
                    callId = callId,
                    peer = peer,
                    callType = callTypeWire,
                    callStatus = authoritativeStatus
                )
                if (authoritativeStatus == "missed") {
                    emitToast("No answer from ${peer.displayName.substringBefore(" ")}")
                }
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
                    if (callId in _dismissedCallIds.value) return@launch
                    cancelRingTimeout(callId)
                    PulseNotificationHelper.stopDialingTone()
                    val authStatus = repository.updateCallStatus(callId, "failed")
                        .getOrDefault("failed")
                    pendingOutgoingCallIds.remove(callId)
                    if (_optimisticOutgoingCall.value?.id == callId) {
                        _optimisticOutgoingCall.value = null
                    }
                    logCallEventOnce(
                        callId = callId,
                        peer = peer,
                        callType = callTypeWire,
                        callStatus = authStatus
                    )
                    emitToast(reason)
                }
            }
        )

        startObservingIceCandidates(callId)

        webRtcCallManager.createOffer(
            onOfferReady = { offerSdp ->
                viewModelScope.launch {
                    if (callId in cancelledBeforeOfferIds || callId in _dismissedCallIds.value) {
                        pendingOutgoingCallIds.remove(callId)
                        return@launch
                    }
                    val myProf = resolveMyPublicProfile()
                    repository.createCallOffer(
                        callId = callId,
                        myProfile = myProf,
                        callee = peer,
                        callType = callTypeWire,
                        offerSdp = offerSdp
                    ).onSuccess {
                        pendingOutgoingCallIds.remove(callId)
                        if (callId in cancelledBeforeOfferIds || callId in _dismissedCallIds.value) {
                            repository.updateCallStatus(callId, "missed")
                            return@onSuccess
                        }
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
                        pendingOutgoingCallIds.remove(callId)
                        trackedCallIds.remove(callId)
                        if (_optimisticOutgoingCall.value?.id == callId) {
                            _optimisticOutgoingCall.value = null
                        }
                        cancelRingTimeout(callId)
                        PulseNotificationHelper.stopDialingTone()
                        webRtcCallManager.closeSession()
                        stopWebRtcObservers()
                        emitToast(it.localizedMessage ?: "Failed to start call")
                    }
                }
            },
            onError = { err ->
                pendingOutgoingCallIds.remove(callId)
                trackedCallIds.remove(callId)
                if (_optimisticOutgoingCall.value?.id == callId) {
                    _optimisticOutgoingCall.value = null
                }
                cancelRingTimeout(callId)
                PulseNotificationHelper.stopDialingTone()
                webRtcCallManager.closeSession()
                stopWebRtcObservers()
                emitToast(err)
            }
        )
    }

    fun acceptIncomingCall(call: CallSession) {
        val resolvedCall = if (call.offerSdp.isNotBlank()) {
            call
        } else {
            latestCallsById[call.id]?.takeIf { it.offerSdp.isNotBlank() } ?: call
        }
        if (resolvedCall.offerSdp.isBlank()) {
            // Cold-launch intent race: Firestore snapshot with offerSdp hasn't arrived yet.
            // Queue deferred answer so it connects immediately as soon as offerSdp arrives.
            answeredCallIds.add(call.id)
            _pendingAnswerCallId.value = call.id
            _answeringCallIds.value = _answeringCallIds.value + call.id
            PulseNotificationHelper.dismissCallNotification(appCtx, call.id)
            PulseNotificationHelper.stopRinging()
            viewModelScope.launch {
                delay(12_000L)
                if (_pendingAnswerCallId.value == call.id && call.id !in inFlightAnswerIds) {
                    _pendingAnswerCallId.value = null
                    _answeringCallIds.value = _answeringCallIds.value - call.id
                    emitToast("Call signaling offer timed out")
                }
            }
            return
        }
        if (!inFlightAnswerIds.add(resolvedCall.id)) return
        answeredCallIds.add(resolvedCall.id)
        if (_pendingAnswerCallId.value == resolvedCall.id) {
            _pendingAnswerCallId.value = null
        }
        cancelRingTimeout()
        trackedCallIds.add(resolvedCall.id)
        _answeringCallIds.value = _answeringCallIds.value + resolvedCall.id
        PulseNotificationHelper.dismissCallNotification(appCtx, resolvedCall.id)
        PulseNotificationHelper.stopRinging()
        if (_optimisticIncomingCall.value?.id == resolvedCall.id) {
            _optimisticIncomingCall.value = null
        }

        // Immediately claim "connecting" in Firestore so the caller's 30s ring timeout
        // cancels right away rather than racing while SDP answer is generated.
        viewModelScope.launch {
            val syncStatus = repository.updateCallStatus(resolvedCall.id, "connecting").getOrNull()
            if (syncStatus in setOf("missed", "declined", "ended", "failed")) {
                inFlightAnswerIds.remove(resolvedCall.id)
                _answeringCallIds.value = _answeringCallIds.value - resolvedCall.id
                _dismissedCallIds.value = _dismissedCallIds.value + resolvedCall.id
                stopWebRtcObservers()
                webRtcCallManager.closeSession()
                emitToast("Call already ended")
            }
        }

        val isVideo = resolvedCall.callType == "video"
        iceObserverJob?.cancel()
        iceObserverJob = null
        activeIceCallId = null
        appliedIceIds.clear()
        appliedAnswerForCallId = resolvedCall.id

        webRtcCallManager.startSession(
            isVideo = isVideo,
            relayConfig = callRelayConfig.value,
            onLocalIceCandidate = { cand ->
                viewModelScope.launch {
                    repository.sendIceCandidate(
                        callId = resolvedCall.id,
                        participantIds = resolvedCall.participantIds,
                        sdpMid = cand.sdpMid ?: "0",
                        sdpMLineIndex = cand.sdpMLineIndex,
                        candidate = cand.sdp
                    )
                }
            },
            onConnectionFailed = { reason ->
                viewModelScope.launch {
                    inFlightAnswerIds.remove(resolvedCall.id)
                    _answeringCallIds.value = _answeringCallIds.value - resolvedCall.id
                    if (resolvedCall.id in _dismissedCallIds.value) return@launch
                    cancelRingTimeout(resolvedCall.id)
                    cancelConnectingTimeout(resolvedCall.id)
                    val authStatus = repository.updateCallStatus(resolvedCall.id, "failed")
                        .getOrDefault("failed")
                    val peer = resolveCallPeer(resolvedCall)
                    if (peer != null) {
                        logCallEventOnce(resolvedCall.id, peer, resolvedCall.callType, authStatus)
                    }
                    emitToast(reason)
                }
            }
        )

        startObservingIceCandidates(resolvedCall.id)

        webRtcCallManager.applyRemoteOfferAndCreateAnswer(
            offerSdp = resolvedCall.offerSdp,
            isVideo = isVideo,
            onAnswerReady = { answerSdp ->
                viewModelScope.launch {
                    repository.answerCall(resolvedCall.id, answerSdp)
                        .onFailure { err ->
                            inFlightAnswerIds.remove(resolvedCall.id)
                            _answeringCallIds.value = _answeringCallIds.value - resolvedCall.id
                            val msg = err.localizedMessage ?: "Failed to answer call"
                            if (msg.contains("already", ignoreCase = true)) {
                                _dismissedCallIds.value = _dismissedCallIds.value + resolvedCall.id
                                stopWebRtcObservers()
                                webRtcCallManager.closeSession()
                            } else {
                                repository.updateCallStatus(resolvedCall.id, "failed")
                            }
                            emitToast(msg)
                        }
                }
            },
            onError = { err ->
                viewModelScope.launch {
                    inFlightAnswerIds.remove(call.id)
                    _answeringCallIds.value = _answeringCallIds.value - call.id
                    repository.updateCallStatus(call.id, "failed")
                    stopWebRtcObservers()
                    webRtcCallManager.closeSession()
                    emitToast(err)
                }
            }
        )
    }

    fun declineOrEndCall(call: CallSession) {
        cancelledBeforeOfferIds.add(call.id)
        answeredCallIds.remove(call.id)
        inFlightAnswerIds.remove(call.id)
        _answeringCallIds.value = _answeringCallIds.value - call.id
        if (_pendingAnswerCallId.value == call.id) {
            _pendingAnswerCallId.value = null
        }
        cancelRingTimeout()
        pendingOutgoingCallIds.remove(call.id)
        trackedCallIds.remove(call.id)
        if (_optimisticOutgoingCall.value?.id == call.id) {
            _optimisticOutgoingCall.value = null
        }
        if (_optimisticIncomingCall.value?.id == call.id) {
            _optimisticIncomingCall.value = null
        }
        if (_recentlyEndedCall.value?.id == call.id) {
            _recentlyEndedCall.value = null
        }
        PulseNotificationHelper.stopDialingTone()
        PulseNotificationHelper.stopRinging()
        PulseNotificationHelper.dismissCallNotification(appCtx, call.id)
        _dismissedCallIds.value = _dismissedCallIds.value + call.id
        stopWebRtcObservers()
        webRtcCallManager.closeSession()
        if (call.status in setOf("missed", "declined", "ended", "failed")) {
            return
        }
        val nextStatus = when {
            call.status == "ringing" && call.calleeId == currentUserId -> "declined"
            call.status == "ringing" && call.callerId == currentUserId -> "missed"
            else -> "ended"
        }
        val peer = resolveCallPeer(call)
        viewModelScope.launch {
            val authStatus = repository.updateCallStatus(call.id, nextStatus)
                .getOrDefault(nextStatus)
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
            val shouldWriteLogHere = when (authStatus) {
                "declined" -> call.calleeId == currentUserId
                "missed", "ended", "failed" -> call.callerId == currentUserId || call.status != "ringing"
                else -> false
            }
            if (peer != null && shouldWriteLogHere && authStatus in setOf("missed", "declined", "ended", "failed")) {
                logCallEventOnce(
                    callId = call.id,
                    peer = peer,
                    callType = call.callType,
                    callStatus = authStatus
                )
            }
        }
    }

    fun handleIncomingCallIntent(callData: PulseNotificationHelper.IncomingCallIntentData) {
        handleIncomingCallIntent(
            callId = callData.callId,
            action = callData.action,
            callerName = callData.callerName,
            callType = callData.callType
        )
    }

    fun handleIncomingCallIntent(
        callId: String,
        action: String,
        callerName: String = "PulseGram Caller",
        callType: String = "voice"
    ) {
        val cleanId = callId.trim()
        if (cleanId.isEmpty()) return
        cancelRingTimeout(cleanId)
        val latestKnown = latestCallsById[cleanId] ?: activeCallSessionState.value?.takeIf { it.id == cleanId }
        val normalizedType = if (callType.equals("video", ignoreCase = true)) "video" else "voice"

        if (action == "answer") {
            PulseNotificationHelper.stopRinging()
            PulseNotificationHelper.dismissCallNotification(appCtx, cleanId)
            _pendingAnswerCallId.value = cleanId
            if (latestKnown != null) {
                if (latestKnown.status in setOf("missed", "declined", "ended", "failed")) {
                    _pendingAnswerCallId.value = null
                    emitToast("Call already ended")
                } else if (latestKnown.status == "ringing" && latestKnown.offerSdp.isNotBlank()) {
                    _pendingAnswerCallId.value = null
                    val hasMicPerm = ContextCompat.checkSelfPermission(
                        appCtx,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    if (hasMicPerm) {
                        acceptIncomingCall(latestKnown)
                    } else {
                        emitToast("Slide to answer and grant microphone permission")
                    }
                }
            } else {
                _answeringCallIds.value = _answeringCallIds.value + cleanId
                _optimisticIncomingCall.value = CallSession(
                    id = cleanId,
                    callerId = "incoming_peer",
                    callerName = callerName.ifBlank { "PulseGram Caller" },
                    calleeId = currentUserId,
                    callType = normalizedType,
                    status = "connecting"
                )
                viewModelScope.launch {
                    delay(12_000L)
                    if (_optimisticIncomingCall.value?.id == cleanId && latestCallsById[cleanId] == null) {
                        _optimisticIncomingCall.value = null
                        _answeringCallIds.value = _answeringCallIds.value - cleanId
                    }
                }
            }
            return
        }

        // action == "incoming": popped up via full-screen intent or notification tap
        if (latestKnown != null && latestKnown.status in setOf("missed", "declined", "ended", "failed")) {
            PulseNotificationHelper.stopRinging()
            PulseNotificationHelper.dismissCallNotification(appCtx, cleanId)
            emitToast("Call already ended")
            return
        }

        if (latestKnown == null && cleanId !in _dismissedCallIds.value) {
            _optimisticIncomingCall.value = CallSession(
                id = cleanId,
                callerId = "incoming_peer",
                callerName = callerName.ifBlank { "PulseGram Caller" },
                calleeId = currentUserId,
                callType = normalizedType,
                status = "ringing"
            )
            viewModelScope.launch {
                delay(12_000L)
                if (_optimisticIncomingCall.value?.id == cleanId && latestCallsById[cleanId] == null) {
                    _optimisticIncomingCall.value = null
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
        val normalizedId = callId.trim()
        if (normalizedId.isEmpty()) return
        if (!loggedCallIds.add(normalizedId)) return
        viewModelScope.launch {
            repository.logCallEventInChat(
                callId = normalizedId,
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

    private fun ensureConnectingWatchdog(call: CallSession) {
        val callId = call.id
        if (activeConnectingCallId == callId && connectingTimeoutJob?.isActive == true) return
        connectingTimeoutJob?.cancel()
        activeConnectingCallId = callId
        connectingTimeoutJob = viewModelScope.launch {
            delay(10_000L)
            if (!isActive || activeConnectingCallId != callId) return@launch
            if (webRtcCallManager.icePhase.value != WebRtcIcePhase.CONNECTED) {
                webRtcCallManager.triggerIceRestartIfConnecting()
            }
            delay(16_000L)
            if (!isActive || activeConnectingCallId != callId) return@launch
            if (webRtcCallManager.icePhase.value != WebRtcIcePhase.CONNECTED &&
                callId !in _dismissedCallIds.value
            ) {
                val authStatus = repository.updateCallStatus(callId, "failed")
                    .getOrDefault("failed")
                val peer = resolveCallPeer(call)
                if (peer != null) {
                    logCallEventOnce(callId, peer, call.callType, authStatus)
                }
                emitToast("WebRTC connection timed out — network or NAT blocked media")
            }
        }
    }

    private fun cancelConnectingTimeout(forCallId: String? = null) {
        if (forCallId == null || activeConnectingCallId == forCallId) {
            connectingTimeoutJob?.cancel()
            connectingTimeoutJob = null
            activeConnectingCallId = null
        }
    }

    private fun cancelRingTimeout(forCallId: String? = null) {
        if (forCallId == null || activeTimeoutCallId == forCallId) {
            ringTimeoutJob?.cancel()
            ringTimeoutJob = null
            activeTimeoutCallId = null
        }
    }

    private fun stopWebRtcObservers() {
        cancelRingTimeout()
        cancelConnectingTimeout()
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
        val disallowed = members.filter { !it.allowAddByGroup }
        val allowed = members.filter { it.allowAddByGroup }
        if (allowed.isEmpty()) {
            val name = disallowed.firstOrNull()?.displayName?.ifBlank { "This user" } ?: "Selected users"
            emitToast("$name disabled being added via private groups.")
            return
        }
        viewModelScope.launch {
            repository.addGroupMembers(chat, allowed)
                .onSuccess {
                    if (disallowed.isNotEmpty()) {
                        val skippedNames = disallowed.joinToString(", ") { it.displayName.ifBlank { it.username } }
                        emitToast("Members added (skipped $skippedNames — private group invites off)")
                    } else {
                        emitToast("Members added")
                    }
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
        val explicitClientId = retryLocalId?.trim()
            ?.takeIf { it.length in 1..128 && it.matches(Regex("^[a-zA-Z0-9_\\-]+$")) }
        val fingerprint = "${chat.id}|$trimmed|${imageBase64?.hashCode() ?: 0}|${replyToId.orEmpty()}"
        val nowMs = System.currentTimeMillis()
        if (explicitClientId == null) {
            val prevSentMs = recentSendFingerprints[fingerprint]
            val hasMatchingInFlight = _pendingMessages.value.any {
                !it.failed && it.chatId == chat.id && it.text == trimmed &&
                    it.imageBase64 == imageBase64.orEmpty() && it.clientId in inFlightClientMessageIds
            }
            if ((prevSentMs != null && nowMs - prevSentMs < 750L) || hasMatchingInFlight) {
                return
            }
            recentSendFingerprints[fingerprint] = nowMs
        }

        val clientId = explicitClientId
            ?: "msg_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        if (!inFlightClientMessageIds.add(clientId)) return

        val pendingItem = PendingMessage(
            localId = clientId,
            chatId = chat.id,
            senderId = currentUserId,
            senderName = myProf.displayName.ifBlank { "Pulse User" },
            text = trimmed,
            imageBase64 = imageBase64.orEmpty(),
            replyToId = replyToId.orEmpty(),
            replyPreview = replyPreview.orEmpty(),
            clientId = clientId
        )
        _pendingMessages.value = _pendingMessages.value.filterNot {
            it.localId == clientId || it.clientId == clientId
        } + pendingItem
        if (explicitClientId == null) {
            feedbackEffects.playMessageSent()
        }

        viewModelScope.launch {
            var settled = false
            try {
                repository.sendMessage(
                    chat = chat,
                    myProfile = myProf,
                    text = trimmed,
                    imageBase64 = imageBase64,
                    replyToId = replyToId,
                    replyPreview = replyPreview,
                    clientMessageId = clientId
                ).onSuccess {
                    settled = true
                    _pendingMessages.value = _pendingMessages.value.filterNot {
                        it.localId == clientId || it.clientId == clientId
                    }
                    dispatchPushNotification(
                        chatId = chat.id,
                        participantIds = chat.participantIds,
                        senderName = myProf.displayName,
                        preview = trimmed.ifEmpty { "Photo" }
                    )
                }.onFailure { err ->
                    settled = true
                    val msg = err.localizedMessage ?: "Failed to send"
                    _pendingMessages.value = _pendingMessages.value.map {
                        if (it.localId == clientId || it.clientId == clientId) {
                            it.copy(failed = true, errorMessage = msg)
                        } else it
                    }
                    emitToast(msg)
                }
            } catch (ce: CancellationException) {
                settled = true
                _pendingMessages.value = _pendingMessages.value.filterNot {
                    it.localId == clientId || it.clientId == clientId
                }
                throw ce
            } catch (t: Throwable) {
                settled = true
                val msg = t.localizedMessage ?: "Failed to send"
                _pendingMessages.value = _pendingMessages.value.map {
                    if (it.localId == clientId || it.clientId == clientId) {
                        it.copy(failed = true, errorMessage = msg)
                    } else it
                }
                emitToast(msg)
            } finally {
                inFlightClientMessageIds.remove(clientId)
                if (!settled) {
                    _pendingMessages.value = _pendingMessages.value.filterNot {
                        (it.localId == clientId || it.clientId == clientId) && !it.failed
                    }
                }
            }
        }
    }

    fun dismissPendingMessage(localId: String) {
        _pendingMessages.value = _pendingMessages.value.filterNot {
            it.localId == localId || it.clientId == localId
        }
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
        val fileKey = "${chat.id}|$fileName|$fileSize|${fileBase64.hashCode()}"
        if (!inFlightFileFingerprints.add(fileKey)) return
        val myProf = resolveMyPublicProfile()
        val clientId = "msg_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        viewModelScope.launch {
            try {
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
                    replyPreview = replyPreview,
                    clientMessageId = clientId
                ).onSuccess {
                    feedbackEffects.playMessageSent()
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
            } finally {
                inFlightFileFingerprints.remove(fileKey)
            }
        }
    }

    fun fetchCurrentLocation(onResult: (com.example.data.LiveCoords?) -> Unit) {
        locationShareManager.fetchCurrentLocation(onResult)
    }

    fun sendLocationMessage(
        chat: ChatThread,
        coords: com.example.data.LiveCoords,
        label: String,
        liveDurationMinutes: Int,
        replyToId: String? = null,
        replyPreview: String? = null
    ) {
        val myProf = resolveMyPublicProfile()
        val isLive = liveDurationMinutes > 0
        val liveUntilMs = if (isLive) {
            System.currentTimeMillis() + liveDurationMinutes.toLong() * 60_000L
        } else {
            0L
        }
        val summaryText = when {
            label.isNotBlank() -> label.trim().take(120)
            isLive -> "Live location (${liveDurationMinutes}m)"
            else -> "Shared location"
        }
        val clientId = "loc_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        viewModelScope.launch {
            repository.sendMessage(
                chat = chat,
                myProfile = myProf,
                text = summaryText,
                messageType = "location",
                replyToId = replyToId,
                replyPreview = replyPreview,
                clientMessageId = clientId,
                locationLat = coords.lat,
                locationLng = coords.lng,
                locationAccuracyM = coords.accuracyM,
                locationLabel = label.trim().take(120),
                locationLiveUntilMs = liveUntilMs,
                locationActive = isLive
            ).onSuccess { msgId ->
                feedbackEffects.playMessageSent()
                if (isLive) {
                    locationShareManager.startLiveUpdates(
                        chatId = chat.id,
                        messageId = msgId,
                        expiresAtMs = liveUntilMs,
                        initialCoords = coords,
                        onLocationUpdate = { updated ->
                            viewModelScope.launch {
                                repository.updateLiveLocationMessage(
                                    chatId = chat.id,
                                    messageId = msgId,
                                    lat = updated.lat,
                                    lng = updated.lng,
                                    accuracyM = updated.accuracyM
                                )
                            }
                        },
                        onExpired = { cId, mId ->
                            viewModelScope.launch {
                                repository.stopLiveLocationMessage(cId, mId)
                            }
                        }
                    )
                    emitToast("Sharing live location for ${if (liveDurationMinutes >= 60) "${liveDurationMinutes / 60}h" else "${liveDurationMinutes}m"}")
                } else {
                    emitToast("Location shared")
                }
                dispatchPushNotification(
                    chatId = chat.id,
                    participantIds = chat.participantIds,
                    senderName = myProf.displayName,
                    preview = if (isLive) "Started sharing live location" else "Shared a location pin"
                )
            }.onFailure { err ->
                emitToast(err.localizedMessage ?: "Failed to share location")
            }
        }
    }

    fun stopLiveLocationSharing(chatId: String, messageId: String) {
        val current = locationShareManager.activeShare.value
        if (current != null && current.chatId == chatId && current.messageId == messageId) {
            locationShareManager.stopLiveUpdates(notifyCallback = false)
        }
        viewModelScope.launch {
            repository.stopLiveLocationMessage(chatId, messageId)
                .onSuccess { emitToast("Live location sharing stopped") }
                .onFailure { emitToast(it.localizedMessage ?: "Could not stop location sharing") }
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
                    fileBase64 = source.fileBase64.ifBlank { null },
                    fileName = source.fileName.ifBlank { null },
                    fileMimeType = source.fileMimeType.ifBlank { null },
                    fileSize = if (source.fileBase64.isNotBlank()) source.fileSize else null,
                    messageType = source.messageType.ifBlank { "text" },
                    forwarded = true
                ).onSuccess {
                    successCount++
                    val preview = when {
                        source.text.isNotBlank() -> source.text
                        source.audioBase64.isNotBlank() || source.audioUrl.isNotBlank() ->
                            "Voice note (${source.audioDurationSec.coerceAtLeast(1L)}s)"
                        source.fileBase64.isNotBlank() -> when (source.messageType) {
                            "video" -> "Video: ${source.fileName.ifBlank { "video" }}"
                            "apk" -> "APK: ${source.fileName.ifBlank { "app.apk" }}"
                            else -> "File: ${source.fileName.ifBlank { "attachment" }}"
                        }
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

    fun toggleStarMessage(chatId: String, message: ChatMessage) {
        if (message.deleted) return
        viewModelScope.launch {
            repository.toggleStarMessage(chatId, message)
                .onSuccess { nowStarred ->
                    val nextStarredMap = message.starredBy.toMutableMap().apply {
                        if (nowStarred) put(currentUserId, System.currentTimeMillis())
                        else remove(currentUserId)
                    }
                    if (_olderMessages.value.isNotEmpty() && _activeChatId.value == chatId) {
                        _olderMessages.value = _olderMessages.value.map { msg ->
                            if (msg.id == message.id) msg.copy(starredBy = nextStarredMap) else msg
                        }
                    }
                    _chatSearchMessages.value[chatId]?.let { existing ->
                        val updatedList = existing.map { msg ->
                            if (msg.id == message.id) msg.copy(starredBy = nextStarredMap) else msg
                        }
                        _chatSearchMessages.value = _chatSearchMessages.value + (chatId to updatedList)
                    }
                    emitToast(if (nowStarred) "Message starred" else "Removed from starred")
                }
                .onFailure { emitToast(it.localizedMessage ?: "Could not update starred message") }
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
                                    audioDurationSec = 0L,
                                    fileBase64 = "",
                                    fileName = "",
                                    fileMimeType = "",
                                    fileSize = 0L
                                )
                            } else msg
                        }
                    }
                    emitToast("Message unsent")
                }
                .onFailure { emitToast(it.localizedMessage ?: "Could not unsend message") }
        }
    }

    fun searchUserByExactUsername(rawHandle: String) {
        val normalized = com.example.data.ImageUtils.normalizeHandle(rawHandle)
        if (normalized.length < 2) {
            _usernameSearchState.value = UsernameSearchState.Error("Enter at least 2 characters for the username")
            return
        }
        _usernameSearchState.value = UsernameSearchState.Searching(normalized)
        viewModelScope.launch {
            repository.findUserByExactUsername(normalized)
                .onSuccess { profile ->
                    when {
                        profile == null || profile.userId == currentUserId -> {
                            _usernameSearchState.value = UsernameSearchState.NotFound(normalized)
                        }
                        profile.userId in blockedUidsState.value -> {
                            _usernameSearchState.value = UsernameSearchState.NotFound(normalized)
                        }
                        else -> {
                            _knownProfilesMap.value = _knownProfilesMap.value + (profile.userId to profile)
                            _usernameSearchState.value = UsernameSearchState.Found(profile)
                        }
                    }
                }
                .onFailure { err ->
                    _usernameSearchState.value = UsernameSearchState.Error(
                        err.localizedMessage ?: "Unable to search username"
                    )
                }
        }
    }

    fun clearUsernameSearch() {
        _usernameSearchState.value = UsernameSearchState.Idle
    }

    fun openProfileFromLinkOrQr(
        raw: String,
        viaQr: Boolean,
        onFound: (PublicProfile) -> Unit,
        onError: ((String) -> Unit)? = null
    ) {
        val handle = com.example.data.ProfileLinkHelper.extractUsernameFromLink(raw)
        if (handle == null) {
            val msg = "Enter a valid PulseGram link or @username."
            emitToast(msg)
            onError?.invoke(msg)
            return
        }
        viewModelScope.launch {
            repository.findUserByExactUsername(handle)
                .onSuccess { profile ->
                    when {
                        profile == null -> {
                            val msg = "No user found for @$handle"
                            emitToast(msg)
                            onError?.invoke(msg)
                        }
                        profile.userId == currentUserId -> {
                            onFound(profile)
                        }
                        profile.userId in blockedUidsState.value -> {
                            val msg = "This user is unavailable."
                            emitToast(msg)
                            onError?.invoke(msg)
                        }
                        viaQr && !profile.allowAddByQr -> {
                            val msg = "This user turned off adding by QR code or profile link."
                            emitToast(msg)
                            onError?.invoke(msg)
                        }
                        else -> {
                            _knownProfilesMap.value = _knownProfilesMap.value + (profile.userId to profile)
                            onFound(profile)
                        }
                    }
                }
                .onFailure { err ->
                    val msg = err.localizedMessage ?: "Could not open profile"
                    emitToast(msg)
                    onError?.invoke(msg)
                }
        }
    }

    fun createPost(
        caption: String,
        location: String,
        imageBase64: String?,
        visibility: PostVisibility = PostVisibility.FRIENDS,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            repository.createPost(resolveMyPublicProfile(), caption, location, imageBase64, visibility)
                .onSuccess { createdPost ->
                    _optimisticMyPosts.value = listOf(createdPost) +
                        _optimisticMyPosts.value.filterNot { it.id == createdPost.id }
                    if (myPostsState.value.isEmpty()) {
                        _feedRefreshTrigger.value += 1
                    }
                    emitToast("Post shared (${visibility.label})")
                    onDone()
                }
                .onFailure { emitToast(it.localizedMessage ?: "Failed to create post") }
        }
    }

    fun updatePostVisibility(post: FeedPost, visibility: PostVisibility) {
        if (post.authorId != currentUserId || post.postVisibility == visibility) return
        viewModelScope.launch {
            repository.updatePostVisibility(post.id, visibility)
                .onSuccess {
                    _optimisticMyPosts.value = _optimisticMyPosts.value.map { existing ->
                        if (existing.id == post.id) {
                            existing.copy(
                                visibility = visibility.wireValue,
                                discoverable = visibility == PostVisibility.PUBLIC
                            )
                        } else existing
                    }
                    emitToast("Post visibility set to ${visibility.label}")
                }
                .onFailure { emitToast(it.localizedMessage ?: "Could not update visibility") }
        }
    }

    fun deletePost(postId: String) {
        viewModelScope.launch {
            repository.deletePost(postId)
                .onSuccess {
                    _optimisticMyPosts.value = _optimisticMyPosts.value.filterNot { it.id == postId }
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

        if (isLiking) {
            feedbackEffects.playLikePost()
        } else {
            feedbackEffects.playUnlikeTick()
        }

        viewModelScope.launch {
            val shouldEmitHighlight = isLiking && post.authorId != currentUserId &&
                (now - (postLikeCooldownMap[post.id] ?: 0L) > 8_000L)
            val actorProfile = if (shouldEmitHighlight) resolveMyPublicProfile() else null
            repository.toggleLike(post, actorProfile = actorProfile)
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

    fun updateSavedPostTags(postId: String, tags: List<String>) {
        viewModelScope.launch {
            repository.updateSavedPostTags(postId, tags)
                .onSuccess { saved ->
                    emitToast(
                        if (saved.isEmpty()) "Tags cleared"
                        else "Saved tags updated (${saved.size})"
                    )
                }
                .onFailure { emitToast(it.localizedMessage ?: "Could not update tags") }
        }
    }

    fun addComment(
        post: FeedPost,
        text: String,
        replyToCommentId: String = "",
        replyToAuthorName: String = "",
        rootCommentId: String = "",
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            val myProf = resolveMyPublicProfile()
            repository.addComment(post, myProf, text, replyToCommentId, replyToAuthorName, rootCommentId)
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
            val myProf = resolveMyPublicProfile()
            repository.toggleFollow(targetProfile, actorProfile = myProf)
                .onSuccess { nowFollowing ->
                    emitToast(
                        if (nowFollowing) "Following @${targetProfile.username}"
                        else "Unfollowed @${targetProfile.username}"
                    )
                }
                .onFailure { emitToast(it.localizedMessage ?: "Failed to update follow") }
        }
    }

    fun markActivityRead(item: ActivityNotification) {
        if (item.read) return
        if (item.isDerived) {
            activityHighlightPrefs.markRead(listOf(item.id))
        } else {
            viewModelScope.launch {
                repository.markNotificationRead(item.id)
            }
        }
    }

    fun markAllActivitiesRead() {
        val unread = activityHighlightsState.value.filter { !it.read }
        if (unread.isEmpty()) return
        val derivedIds = unread.filter { it.isDerived }.map { it.id }
        val remoteIds = unread.filterNot { it.isDerived }.map { it.id }
        if (derivedIds.isNotEmpty()) {
            activityHighlightPrefs.markRead(derivedIds)
        }
        if (remoteIds.isNotEmpty()) {
            viewModelScope.launch {
                repository.markAllNotificationsRead(remoteIds)
            }
        }
    }

    fun deleteActivityNotification(item: ActivityNotification) {
        if (item.isDerived) {
            activityHighlightPrefs.dismiss(item.id)
        } else {
            viewModelScope.launch {
                repository.deleteNotification(item.id)
            }
        }
    }

    fun createStatus(
        textStatus: Boolean,
        textContent: String,
        gradientIndex: Int,
        fontStyleIndex: Int,
        imageBase64: String?,
        caption: String,
        pollQuestion: String = "",
        pollOptions: List<String> = emptyList(),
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
                caption = caption,
                pollQuestion = pollQuestion,
                pollOptions = pollOptions
            ).onSuccess {
                feedbackEffects.playStoryPosted()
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
            val myProf = resolveMyPublicProfile()
            repository.toggleStatusReaction(
                statusId = status.id,
                emoji = emoji,
                targetAuthorId = status.authorId,
                actorProfile = myProf
            ).onFailure { emitToast(it.localizedMessage ?: "Could not react to status") }
        }
    }

    fun voteOnStatusPoll(status: StatusStory, optionIndex: Int) {
        viewModelScope.launch {
            repository.voteOnStatusPoll(status.id, optionIndex)
                .onFailure { emitToast(it.localizedMessage ?: "Could not submit vote") }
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
        locationShareManager.release()
        feedbackEffects.release()
        webRtcCallManager.release()
    }

    private companion object {
        const val TAG = "PulseGramVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
