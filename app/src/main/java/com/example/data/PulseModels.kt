package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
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
data class ChatTag(
    val id: String = "",
    val label: String = "",
    val colorIndex: Int = 0
)

@Keep
@IgnoreExtraProperties
data class ChatThemeConfig(
    val accentIndex: Int = 0,
    val wallpaperIndex: Int = 0,
    val useCustomPhoto: Boolean = false
)

@Keep
@IgnoreExtraProperties
data class PrivateUser(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val username: String = "",
    val bio: String = "",
    val about: String = "Available on PulseGram",
    val avatarBase64: String = "",
    val bannerBase64: String = "",
    val fcmToken: String = "",
    val ghostMode: Boolean = false,
    val biometricLock: Boolean = false,
    val darkTheme: Boolean = true,
    val lastSeenVisibility: String = "everyone",
    val onlineVisibility: String = "everyone",
    val profilePhotoVisibility: String = "everyone",
    val aboutVisibility: String = "everyone",
    val allowAddByEmail: Boolean = true,
    val allowAddByQr: Boolean = true,
    val allowAddByGroup: Boolean = true,
    val pinnedChatIds: List<String> = emptyList(),
    val customTags: List<ChatTag> = emptyList(),
    val chatTagIds: Map<String, List<String>> = emptyMap(),
    val chatThemes: Map<String, ChatThemeConfig> = emptyMap(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PublicProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val username: String = "",
    val emailHash: String = "",
    val bio: String = "",
    val about: String = "Available on PulseGram",
    val avatarBase64: String = "",
    val bannerBase64: String = "",
    val ghostMode: Boolean = false,
    val online: Boolean = false,
    val lastSeenLabel: String = "",
    val lastSeenVisibility: String = "everyone",
    val onlineVisibility: String = "everyone",
    val profilePhotoVisibility: String = "everyone",
    val aboutVisibility: String = "everyone",
    val allowAddByEmail: Boolean = true,
    val allowAddByQr: Boolean = true,
    val allowAddByGroup: Boolean = true,
    val followersCount: Long = 0L,
    val followingCount: Long = 0L,
    val discoverable: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FollowEdge(
    @DocumentId val id: String = "",
    val followerUid: String = "",
    val targetUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

enum class EphemeralTimerOption(val seconds: Long, val shortLabel: String, val displayLabel: String) {
    OFF(0L, "Off", "Off"),
    SECONDS_30(30L, "30s", "30 seconds"),
    MINUTES_5(300L, "5m", "5 minutes"),
    HOUR_1(3600L, "1h", "1 hour"),
    HOURS_24(86400L, "24h", "24 hours"),
    DAYS_7(604800L, "7d", "7 days");

    companion object {
        fun fromSeconds(seconds: Long): EphemeralTimerOption =
            entries.firstOrNull { it.seconds == seconds } ?: OFF

        fun formatShortDuration(seconds: Long): String {
            if (seconds <= 0L) return "Off"
            return entries.firstOrNull { it.seconds == seconds }?.shortLabel ?: when {
                seconds < 60L -> "${seconds}s"
                seconds < 3600L -> "${(seconds + 59L) / 60L}m"
                seconds < 86400L -> "${(seconds + 3599L) / 3600L}h"
                else -> "${(seconds + 86399L) / 86400L}d"
            }
        }
    }
}

@Keep
@IgnoreExtraProperties
data class ChatThread(
    @DocumentId val id: String = "",
    @get:PropertyName("isGroup")
    @PropertyName("isGroup")
    val groupChat: Boolean = false,
    val groupName: String = "",
    val groupAvatarBase64: String = "",
    val participantIds: List<String> = emptyList(),
    val adminIds: List<String> = emptyList(),
    val participantNames: Map<String, String> = emptyMap(),
    val participantHandles: Map<String, String> = emptyMap(),
    val typingUids: List<String> = emptyList(),
    val unreadBy: Map<String, Long> = emptyMap(),
    val lastMessage: String = "",
    val lastMessageSenderId: String = "",
    val lastMessageStatus: String = "sent",
    val ephemeralTtlSec: Long = 0L,
    @ServerTimestamp val lastMessageAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val chatId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val participantIds: List<String> = emptyList(),
    val text: String = "",
    val imageBase64: String = "",
    val audioBase64: String = "",
    val audioUrl: String = "",
    val audioDurationSec: Long = 0L,
    val fileBase64: String = "",
    val fileName: String = "",
    val fileMimeType: String = "",
    val fileSize: Long = 0L,
    val replyToId: String = "",
    val replyPreview: String = "",
    val statusReplyRef: String = "",
    val status: String = "sent",
    val reactions: Map<String, String> = emptyMap(),
    val seenBy: Map<String, Long> = emptyMap(),
    val starredBy: Map<String, Long> = emptyMap(),
    val forwarded: Boolean = false,
    val messageType: String = "text",
    val callType: String = "",
    val callStatus: String = "",
    val callId: String = "",
    val locationLat: Double = 0.0,
    val locationLng: Double = 0.0,
    val locationAccuracyM: Double = 0.0,
    val locationLabel: String = "",
    val locationLiveUntilMs: Long = 0L,
    val locationUpdatedAtMs: Long = 0L,
    val locationActive: Boolean = false,
    val disappearAfterSec: Long = 0L,
    val expiresAtMs: Long = 0L,
    val deleted: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val isLocationMessage: Boolean
        get() = messageType == "location" && !deleted

    fun isLiveLocationActive(nowMs: Long = System.currentTimeMillis()): Boolean {
        return isLocationMessage && locationActive && locationLiveUntilMs > nowMs
    }
}

@Keep
@IgnoreExtraProperties
data class BlockedUser(
    @DocumentId val id: String = "",
    val userId: String = "",
    val blockedUid: String = "",
    val displayName: String = "",
    val username: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class PendingMessage(
    val localId: String,
    val chatId: String,
    val senderId: String,
    val senderName: String,
    val text: String,
    val imageBase64: String = "",
    val replyToId: String = "",
    val replyPreview: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
    val failed: Boolean = false,
    val errorMessage: String = "",
    val clientId: String = localId
)

fun reconcilePendingMessages(
    pending: List<PendingMessage>,
    confirmedMessages: List<ChatMessage>,
    chatIdFilter: String? = null
): List<PendingMessage> {
    val confirmedIds = confirmedMessages.mapTo(HashSet(confirmedMessages.size)) { it.id }
    return pending
        .asSequence()
        .filter { item -> chatIdFilter == null || item.chatId == chatIdFilter }
        .filterNot { item -> item.localId in confirmedIds || item.clientId in confirmedIds }
        .distinctBy { it.clientId.ifBlank { it.localId } }
        .toList()
}

data class CallRelayConfig(
    val turnUrl: String = "",
    val turnUsername: String = "",
    val turnCredential: String = ""
) {
    val isConfigured: Boolean
        get() = turnUrl.trim().startsWith("turn:", ignoreCase = true) ||
            turnUrl.trim().startsWith("turns:", ignoreCase = true)
}

@Keep
@IgnoreExtraProperties
data class CallSession(
    @DocumentId val id: String = "",
    val callerId: String = "",
    val callerName: String = "",
    val callerAvatarBase64: String = "",
    val calleeId: String = "",
    val calleeName: String = "",
    val calleeAvatarBase64: String = "",
    val participantIds: List<String> = emptyList(),
    val callType: String = "voice",
    val status: String = "ringing",
    val offerSdp: String = "",
    val answerSdp: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class IceCandidateDoc(
    @DocumentId val id: String = "",
    val participantIds: List<String> = emptyList(),
    val senderId: String = "",
    val sdpMid: String = "",
    val sdpMLineIndex: Int = 0,
    val candidate: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class InAppNotificationBanner(
    val id: String,
    val chatId: String,
    val title: String,
    val body: String,
    val avatarBase64: String = "",
    val colorSeed: String = ""
)

enum class PostVisibility(
    val wireValue: String,
    val label: String,
    val description: String
) {
    ONLY_ME("only_me", "Only Me", "Only visible to you"),
    FRIENDS("friends", "Friends", "Only followers can see this post"),
    FRIENDS_OF_FRIENDS("friends_of_friends", "Friends of Friends", "Your followers and their followers"),
    PUBLIC("public", "Public", "Anyone on PulseGram can see this post");

    companion object {
        fun fromWire(raw: String?): PostVisibility =
            entries.firstOrNull { it.wireValue == raw?.trim()?.lowercase() } ?: FRIENDS
    }
}

@Keep
@IgnoreExtraProperties
data class FeedPost(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorHandle: String = "",
    val authorAvatarBase64: String = "",
    val imageBase64: String = "",
    val caption: String = "",
    val location: String = "",
    val likedByUids: List<String> = emptyList(),
    val likesCount: Long = 0L,
    val commentsCount: Long = 0L,
    val visibility: String = PostVisibility.FRIENDS.wireValue,
    val fofAudienceUids: List<String> = emptyList(),
    val discoverable: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val postVisibility: PostVisibility
        get() = PostVisibility.fromWire(visibility)
}

@Keep
@IgnoreExtraProperties
data class PostComment(
    @DocumentId val id: String = "",
    val postId: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorHandle: String = "",
    val authorAvatarBase64: String = "",
    val text: String = "",
    val replyToCommentId: String = "",
    val replyToAuthorName: String = "",
    val rootCommentId: String = "",
    val likesCount: Long = 0L,
    val dislikesCount: Long = 0L,
    val likedByUids: List<String> = emptyList(),
    val dislikedByUids: List<String> = emptyList(),
    val discoverable: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StatusStory(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorHandle: String = "",
    val authorAvatarBase64: String = "",
    val textStatus: Boolean = true,
    val textContent: String = "",
    val gradientIndex: Long = 0L,
    val fontStyleIndex: Long = 0L,
    val imageBase64: String = "",
    val caption: String = "",
    val viewerIds: List<String> = emptyList(),
    val viewerNames: List<String> = emptyList(),
    val viewerTimestamps: Map<String, Long> = emptyMap(),
    val reactions: Map<String, String> = emptyMap(),
    val pollQuestion: String = "",
    val pollOptions: List<String> = emptyList(),
    val pollVotes: Map<String, Long> = emptyMap(),
    val discoverable: Boolean = true,
    val expiresAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val hasPoll: Boolean
        get() = pollQuestion.isNotBlank() && pollOptions.size >= 2
}

@Keep
@IgnoreExtraProperties
data class CallHistoryBackup(
    @DocumentId val id: String = "",
    val userId: String = "",
    val format: String = "csv",
    val scope: String = "all",
    val fileName: String = "",
    val recordCount: Long = 0L,
    val sizeBytes: Long = 0L,
    val payload: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

enum class ActivityNotificationType(val wireValue: String) {
    LIKE("like"),
    COMMENT("comment"),
    REPLY("reply"),
    FOLLOW("follow"),
    STORY_REACTION("story_reaction");

    companion object {
        fun fromWire(raw: String?): ActivityNotificationType =
            entries.firstOrNull { it.wireValue == raw?.trim()?.lowercase() } ?: LIKE
    }
}

@Keep
@IgnoreExtraProperties
data class ActivityNotification(
    @DocumentId val id: String = "",
    val recipientUid: String = "",
    val actorUid: String = "",
    val actorName: String = "",
    val actorHandle: String = "",
    val actorAvatarBase64: String = "",
    val type: String = ActivityNotificationType.LIKE.wireValue,
    val targetId: String = "",
    val targetSnippet: String = "",
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val notificationType: ActivityNotificationType
        get() = ActivityNotificationType.fromWire(type)

    val isDerived: Boolean
        get() = id.startsWith(DERIVED_PREFIX)

    companion object {
        const val DERIVED_PREFIX = "derived_"
    }
}

