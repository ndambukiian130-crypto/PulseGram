package com.example.data

/**
 * Audience visibility options for personal profile fields controlled in Privacy Checkup.
 */
enum class AudiencePrivacy(
    val wireValue: String,
    val label: String,
    val description: String
) {
    EVERYONE(
        wireValue = "everyone",
        label = "Everyone",
        description = "Anyone on PulseGram can see this"
    ),
    FOLLOWERS(
        wireValue = "followers",
        label = "My Followers",
        description = "Only people who follow you"
    ),
    NOBODY(
        wireValue = "nobody",
        label = "Nobody",
        description = "Hidden from everyone else"
    );

    companion object {
        fun fromWire(raw: String?): AudiencePrivacy =
            entries.firstOrNull { it.wireValue == raw?.trim()?.lowercase() } ?: EVERYONE
    }
}

/**
 * Audience visibility options for real-time online indicator.
 */
enum class OnlinePrivacy(
    val wireValue: String,
    val label: String,
    val description: String
) {
    EVERYONE(
        wireValue = "everyone",
        label = "Everyone",
        description = "Anyone can see when you're online"
    ),
    SAME_AS_LAST_SEEN(
        wireValue = "same_as_last_seen",
        label = "Same as last seen",
        description = "Match your Last Seen audience setting"
    );

    companion object {
        fun fromWire(raw: String?): OnlinePrivacy =
            entries.firstOrNull { it.wireValue == raw?.trim()?.lowercase() } ?: EVERYONE
    }
}

/**
 * Aggregate privacy checkup settings persisted on both private user and public profile documents.
 */
data class PrivacyCheckupSettings(
    val lastSeenVisibility: AudiencePrivacy = AudiencePrivacy.EVERYONE,
    val onlineVisibility: OnlinePrivacy = OnlinePrivacy.EVERYONE,
    val profilePhotoVisibility: AudiencePrivacy = AudiencePrivacy.EVERYONE,
    val aboutVisibility: AudiencePrivacy = AudiencePrivacy.EVERYONE
) {
    val restrictedCount: Int
        get() {
            var count = 0
            if (lastSeenVisibility != AudiencePrivacy.EVERYONE) count++
            if (onlineVisibility != OnlinePrivacy.EVERYONE) count++
            if (profilePhotoVisibility != AudiencePrivacy.EVERYONE) count++
            if (aboutVisibility != AudiencePrivacy.EVERYONE) count++
            return count
        }

    val effectiveOnlineAudience: AudiencePrivacy
        get() = when (onlineVisibility) {
            OnlinePrivacy.EVERYONE -> AudiencePrivacy.EVERYONE
            OnlinePrivacy.SAME_AS_LAST_SEEN -> lastSeenVisibility
        }

    val levelLabel: String
        get() = when {
            lastSeenVisibility == AudiencePrivacy.NOBODY &&
                onlineVisibility == OnlinePrivacy.SAME_AS_LAST_SEEN &&
                profilePhotoVisibility == AudiencePrivacy.NOBODY &&
                aboutVisibility == AudiencePrivacy.NOBODY -> "Strict"
            restrictedCount == 0 -> "Open"
            else -> "Balanced"
        }

    fun toFirestoreMap(): Map<String, String> = mapOf(
        "lastSeenVisibility" to lastSeenVisibility.wireValue,
        "onlineVisibility" to onlineVisibility.wireValue,
        "profilePhotoVisibility" to profilePhotoVisibility.wireValue,
        "aboutVisibility" to aboutVisibility.wireValue
    )

    companion object {
        val OPEN_PRESET = PrivacyCheckupSettings()
        val FOLLOWERS_PRESET = PrivacyCheckupSettings(
            lastSeenVisibility = AudiencePrivacy.FOLLOWERS,
            onlineVisibility = OnlinePrivacy.SAME_AS_LAST_SEEN,
            profilePhotoVisibility = AudiencePrivacy.FOLLOWERS,
            aboutVisibility = AudiencePrivacy.FOLLOWERS
        )
        val STRICT_PRESET = PrivacyCheckupSettings(
            lastSeenVisibility = AudiencePrivacy.NOBODY,
            onlineVisibility = OnlinePrivacy.SAME_AS_LAST_SEEN,
            profilePhotoVisibility = AudiencePrivacy.NOBODY,
            aboutVisibility = AudiencePrivacy.NOBODY
        )

        fun fromPrivateUser(user: PrivateUser?): PrivacyCheckupSettings =
            if (user == null) {
                PrivacyCheckupSettings()
            } else {
                PrivacyCheckupSettings(
                    lastSeenVisibility = AudiencePrivacy.fromWire(user.lastSeenVisibility),
                    onlineVisibility = OnlinePrivacy.fromWire(user.onlineVisibility),
                    profilePhotoVisibility = AudiencePrivacy.fromWire(user.profilePhotoVisibility),
                    aboutVisibility = AudiencePrivacy.fromWire(user.aboutVisibility)
                )
            }

        fun fromPublicProfile(profile: PublicProfile?): PrivacyCheckupSettings =
            if (profile == null) {
                PrivacyCheckupSettings()
            } else {
                PrivacyCheckupSettings(
                    lastSeenVisibility = AudiencePrivacy.fromWire(profile.lastSeenVisibility),
                    onlineVisibility = OnlinePrivacy.fromWire(profile.onlineVisibility),
                    profilePhotoVisibility = AudiencePrivacy.fromWire(profile.profilePhotoVisibility),
                    aboutVisibility = AudiencePrivacy.fromWire(profile.aboutVisibility)
                )
            }
    }
}

/**
 * Pure viewer-side visibility resolver for personal profile info.
 * A viewer is considered a follower of [target] when `target.userId in viewerFollowingIds`.
 */
object PrivacyVisibilityResolver {

    private fun allowsAudience(
        visibility: AudiencePrivacy,
        isSelf: Boolean,
        isFollowerOfTarget: Boolean
    ): Boolean = when {
        isSelf -> true
        visibility == AudiencePrivacy.EVERYONE -> true
        visibility == AudiencePrivacy.FOLLOWERS -> isFollowerOfTarget
        visibility == AudiencePrivacy.NOBODY -> false
        else -> false
    }

    fun canSeeLastSeen(
        target: PublicProfile?,
        viewerUid: String,
        viewerFollowingIds: Set<String>,
        viewerGhostMode: Boolean
    ): Boolean {
        if (target == null) return false
        if (target.userId == viewerUid) return true
        if (viewerGhostMode || target.ghostMode) return false
        val setting = AudiencePrivacy.fromWire(target.lastSeenVisibility)
        return allowsAudience(
            visibility = setting,
            isSelf = false,
            isFollowerOfTarget = target.userId in viewerFollowingIds
        )
    }

    fun canSeeOnline(
        target: PublicProfile?,
        viewerUid: String,
        viewerFollowingIds: Set<String>,
        viewerGhostMode: Boolean
    ): Boolean {
        if (target == null) return false
        if (target.userId == viewerUid) return true
        if (viewerGhostMode || target.ghostMode) return false
        return when (OnlinePrivacy.fromWire(target.onlineVisibility)) {
            OnlinePrivacy.EVERYONE -> true
            OnlinePrivacy.SAME_AS_LAST_SEEN -> canSeeLastSeen(
                target = target,
                viewerUid = viewerUid,
                viewerFollowingIds = viewerFollowingIds,
                viewerGhostMode = viewerGhostMode
            )
        }
    }

    fun shouldShowOnlineDot(
        target: PublicProfile?,
        viewerUid: String,
        viewerFollowingIds: Set<String>,
        viewerGhostMode: Boolean
    ): Boolean {
        if (target == null || !target.online) return false
        return canSeeOnline(target, viewerUid, viewerFollowingIds, viewerGhostMode)
    }

    fun visibleAvatarBase64(
        target: PublicProfile?,
        viewerUid: String,
        viewerFollowingIds: Set<String>
    ): String {
        if (target == null || target.avatarBase64.isBlank()) return ""
        val isSelf = target.userId == viewerUid
        val allowed = allowsAudience(
            visibility = AudiencePrivacy.fromWire(target.profilePhotoVisibility),
            isSelf = isSelf,
            isFollowerOfTarget = target.userId in viewerFollowingIds
        )
        return if (allowed) target.avatarBase64 else ""
    }

    fun visibleAbout(
        target: PublicProfile?,
        viewerUid: String,
        viewerFollowingIds: Set<String>
    ): String {
        if (target == null || target.about.isBlank()) return ""
        val isSelf = target.userId == viewerUid
        val allowed = allowsAudience(
            visibility = AudiencePrivacy.fromWire(target.aboutVisibility),
            isSelf = isSelf,
            isFollowerOfTarget = target.userId in viewerFollowingIds
        )
        return if (allowed) target.about else ""
    }

    fun visiblePresenceSubtitle(
        target: PublicProfile?,
        viewerUid: String,
        viewerFollowingIds: Set<String>,
        viewerGhostMode: Boolean
    ): String {
        if (target == null) return "Offline"
        if (viewerGhostMode || target.ghostMode) return "Private mode"
        val onlineAllowed = canSeeOnline(target, viewerUid, viewerFollowingIds, viewerGhostMode)
        val lastSeenAllowed = canSeeLastSeen(target, viewerUid, viewerFollowingIds, viewerGhostMode)
        return when {
            onlineAllowed && target.online -> "Online"
            lastSeenAllowed -> target.lastSeenLabel.ifBlank { "Offline" }
            else -> "End-to-end encrypted"
        }
    }
}
