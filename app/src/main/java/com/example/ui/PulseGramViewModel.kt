package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ChatMessage
import com.example.data.ChatThread
import com.example.data.Contact
import com.example.data.FeedPost
import com.example.data.PostComment
import com.example.data.PulseGramRepository
import com.example.data.StatusStory
import com.example.data.ThemePreferences
import com.example.data.UiState
import com.example.data.UserProfile
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class PulseGramViewModel(
    private val repository: PulseGramRepository,
    val currentUserId: String,
    private val themePreferences: ThemePreferences
) : ViewModel() {

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastEvents: SharedFlow<String> = _toastEvents.asSharedFlow()

    private val _activeChatId = MutableStateFlow<String?>(null)
    val activeChatId: StateFlow<String?> = _activeChatId.asStateFlow()

    private val _activeCommentsPostId = MutableStateFlow<String?>(null)
    val activeCommentsPostId: StateFlow<String?> = _activeCommentsPostId.asStateFlow()

    val isDarkTheme: StateFlow<Boolean> = themePreferences.darkThemeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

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

    val userProfileState: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId).toUiStateFlow("profile")

    val contactsState: StateFlow<UiState<List<Contact>>> =
        repository.observeContacts(currentUserId).toUiStateFlow("contacts")

    val chatsState: StateFlow<UiState<List<ChatThread>>> =
        repository.observeChats(currentUserId).toUiStateFlow("chats")

    val postsState: StateFlow<UiState<List<FeedPost>>> =
        repository.observePosts(currentUserId).toUiStateFlow("posts")

    val statusesState: StateFlow<UiState<List<StatusStory>>> =
        repository.observeStatuses(currentUserId).toUiStateFlow("statuses")

    val activeMessagesState: StateFlow<UiState<List<ChatMessage>>> =
        _activeChatId.flatMapLatest { chatId ->
            if (chatId.isNullOrBlank()) {
                flowOf(UiState.Success(emptyList()))
            } else {
                repository.observeMessages(currentUserId, chatId)
                    .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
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
            repository.ensureInitialUserWorkspace()
                .onFailure { emitToast(it.localizedMessage ?: "Unable to initialize workspace") }
        }
    }

    fun emitToast(message: String) {
        _toastEvents.tryEmit(message)
    }

    fun openChat(chatId: String, currentMessages: List<ChatMessage>) {
        _activeChatId.value = chatId
        viewModelScope.launch {
            repository.markChatOpened(chatId, currentMessages)
        }
    }

    fun closeChat() {
        _activeChatId.value = null
    }

    fun markMessagesSeenIfOpen(chatId: String, messages: List<ChatMessage>) {
        if (_activeChatId.value != chatId) return
        if (messages.any { it.senderId != currentUserId && it.status != "seen" }) {
            viewModelScope.launch {
                repository.markChatOpened(chatId, messages)
            }
        }
    }

    fun openComments(postId: String) {
        _activeCommentsPostId.value = postId
    }

    fun closeComments() {
        _activeCommentsPostId.value = null
    }

    fun startChatWithContact(contact: Contact, onOpened: (String) -> Unit) {
        viewModelScope.launch {
            repository.openOrCreateChatWithContact(contact)
                .onSuccess { chatId ->
                    _activeChatId.value = chatId
                    onOpened(chatId)
                }
                .onFailure { emitToast(it.localizedMessage ?: "Could not start chat") }
        }
    }

    fun sendMessage(
        chat: ChatThread,
        text: String,
        imageBase64: String? = null,
        replyToId: String? = null,
        replyPreview: String? = null
    ) {
        viewModelScope.launch {
            repository.sendMessage(
                chatId = chat.id,
                text = text,
                imageBase64 = imageBase64,
                replyToId = replyToId,
                replyPreview = replyPreview
            ).onSuccess { msgId ->
                launch {
                    repository.triggerSimulatedPeerLifecycle(
                        chatId = chat.id,
                        sentMessageId = msgId,
                        peerId = chat.peerId,
                        peerName = chat.peerName,
                        userText = text
                    )
                }
            }.onFailure {
                emitToast(it.localizedMessage ?: "Failed to send message")
            }
        }
    }

    fun toggleReaction(chatId: String, message: ChatMessage, emoji: String) {
        viewModelScope.launch {
            repository.toggleReaction(chatId, message, emoji)
                .onFailure { emitToast(it.localizedMessage ?: "Could not react") }
        }
    }

    fun deleteMessage(chatId: String, messageId: String) {
        viewModelScope.launch {
            repository.deleteMessage(chatId, messageId)
                .onSuccess { emitToast("Message unsent") }
                .onFailure { emitToast(it.localizedMessage ?: "Could not unsend message") }
        }
    }

    fun createPost(
        profile: UserProfile,
        caption: String,
        location: String,
        imageBase64: String?,
        drawableKey: String?,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            repository.createPost(profile, caption, location, imageBase64, drawableKey)
                .onSuccess {
                    emitToast("Post shared to your feed")
                    onDone()
                }
                .onFailure { emitToast(it.localizedMessage ?: "Failed to create post") }
        }
    }

    fun toggleLike(post: FeedPost) {
        viewModelScope.launch {
            repository.toggleLike(post)
                .onFailure { emitToast(it.localizedMessage ?: "Could not update like") }
        }
    }

    fun toggleSave(post: FeedPost) {
        viewModelScope.launch {
            repository.toggleSave(post)
                .onSuccess {
                    emitToast(if (!post.savedByMe) "Saved to collection" else "Removed from saved")
                }
                .onFailure { emitToast(it.localizedMessage ?: "Could not save post") }
        }
    }

    fun addComment(post: FeedPost, profile: UserProfile, text: String, onDone: () -> Unit) {
        viewModelScope.launch {
            repository.addComment(post, profile, text)
                .onSuccess { onDone() }
                .onFailure { emitToast(it.localizedMessage ?: "Failed to post comment") }
        }
    }

    fun toggleFollow(contact: Contact, currentFollowingCount: Long) {
        viewModelScope.launch {
            repository.toggleFollow(contact, currentFollowingCount)
                .onSuccess {
                    emitToast(if (!contact.following) "Following @${contact.username}" else "Unfollowed @${contact.username}")
                }
                .onFailure { emitToast(it.localizedMessage ?: "Failed to update follow") }
        }
    }

    fun createStatus(
        profile: UserProfile,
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
                profile = profile,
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

    fun markStatusViewed(status: StatusStory, viewerName: String) {
        viewModelScope.launch {
            repository.markStatusViewed(status, viewerName)
        }
    }

    fun replyToStatus(
        status: StatusStory,
        contacts: List<Contact>,
        replyText: String,
        onSent: (String) -> Unit
    ) {
        viewModelScope.launch {
            repository.replyToStatus(status, contacts, replyText)
                .onSuccess { chatId ->
                    emitToast("Reply sent to ${status.authorName}")
                    onSent(chatId)
                }
                .onFailure { emitToast(it.localizedMessage ?: "Could not reply to status") }
        }
    }

    fun updateProfile(
        displayName: String,
        username: String,
        bio: String,
        about: String,
        avatarBase64: String?,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            repository.updateProfile(displayName, username, bio, about, avatarBase64)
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

    private companion object {
        const val TAG = "PulseGramVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
