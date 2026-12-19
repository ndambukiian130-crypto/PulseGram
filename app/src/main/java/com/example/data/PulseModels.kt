package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class MessageDeliveryStatus(val wireValue: String) {
    SENT("sent"),
    DELIVERED("delivered"),
    SEEN("seen");

    companion object {
        fun fromWire(raw: String?): MessageDeliveryStatus =
            entries.firstOrNull { it.wireValue == raw } ?: SENT
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val username: String = "",
    val email: String = "",
    val bio: String = "",
    val about: String = "Available on PulseGram",
    val avatarBase64: String = "",
    val followersCount: Long = 0L,
    val followingCount: Long = 0L,
    val darkTheme: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Contact(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val username: String = "",
    val bio: String = "",
    val about: String = "",
    val avatarKey: String = "emerald",
    val following: Boolean = false,
    val online: Boolean = false,
    val lastSeenText: String = "Last seen today at 09:40",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatThread(
    @DocumentId val id: String = "",
    val userId: String = "",
    val peerId: String = "",
    val peerName: String = "",
    val peerHandle: String = "",
    val peerAvatarKey: String = "emerald",
    val peerOnline: Boolean = false,
    val peerLastSeenText: String = "",
    val peerTyping: Boolean = false,
    val lastMessage: String = "",
    val lastMessageStatus: String = "sent",
    val lastMessageFromMe: Boolean = false,
    val unreadCount: Long = 0L,
    @ServerTimestamp val lastMessageAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val chatId: String = "",
    val senderId: String = "",
    val text: String = "",
    val imageBase64: String = "",
    val drawableKey: String = "",
    val replyToId: String = "",
    val replyPreview: String = "",
    val statusReplyRef: String = "",
    val status: String = "sent",
    val reaction: String = "",
    val deleted: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FeedPost(
    @DocumentId val id: String = "",
    val userId: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorHandle: String = "",
    val authorAvatarKey: String = "emerald",
    val authorAvatarBase64: String = "",
    val imageBase64: String = "",
    val drawableKey: String = "",
    val caption: String = "",
    val location: String = "",
    val likesCount: Long = 0L,
    val likedByMe: Boolean = false,
    val savedByMe: Boolean = false,
    val commentsCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PostComment(
    @DocumentId val id: String = "",
    val userId: String = "",
    val postId: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorHandle: String = "",
    val text: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StatusStory(
    @DocumentId val id: String = "",
    val userId: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorHandle: String = "",
    val authorAvatarKey: String = "emerald",
    val textStatus: Boolean = true,
    val textContent: String = "",
    val gradientIndex: Long = 0L,
    val fontStyleIndex: Long = 0L,
    val imageBase64: String = "",
    val drawableKey: String = "",
    val caption: String = "",
    val viewedByMe: Boolean = false,
    val viewerNames: List<String> = emptyList(),
    val expiresAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
