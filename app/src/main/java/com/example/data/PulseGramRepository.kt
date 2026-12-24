package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class PulseGramRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun newDocId(prefix: String): String =
        "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(12)}"

    private fun <T> Flow<T>.logFirestoreErrors(
        uid: String,
        operationType: OperationType,
        path: String
    ): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw error
    }

    fun observePrivateUser(userId: String): Flow<PrivateUser?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user private profile observation" }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(PrivateUser::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .logFirestoreErrors(uid, OperationType.GET, path)
        )
    }

    fun observePublicProfile(profileUid: String): Flow<PublicProfile?> = flow {
        val uid = requireUserId()
        val cleanTarget = profileUid.trim()
        if (cleanTarget.isEmpty()) {
            emit(null)
            return@flow
        }
        val path = "public_profiles/$cleanTarget"
        emitAll(
            db.collection("public_profiles").document(cleanTarget)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(
                            PublicProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .logFirestoreErrors(uid, OperationType.GET, path)
        )
    }

    fun observeProfilesByIds(profileIds: Set<String>): Flow<Map<String, PublicProfile>> = flow {
        requireUserId()
        val cleanIds = profileIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(60)
        if (cleanIds.isEmpty()) {
            emit(emptyMap())
            return@flow
        }
        val flows = cleanIds.map { targetId ->
            db.collection("public_profiles").document(targetId)
                .snapshots()
                .map { snap ->
                    val profile = if (snap.exists()) {
                        snap.toObject(
                            PublicProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )?.let { parsed ->
                            if (parsed.userId.isBlank()) parsed.copy(userId = targetId) else parsed
                        }
                    } else null
                    targetId to profile
                }
                .catch { e ->
                    android.util.Log.w("PulseGramRepo", "Live profile error for $targetId: ${e.localizedMessage}")
                    emit(targetId to null)
                }
        }
        emitAll(
            combine(flows) { pairs ->
                buildMap {
                    pairs.forEach { (id, profile) ->
                        if (profile != null) put(id, profile)
                    }
                }
            }
        )
    }

    suspend fun fetchProfilesByIds(profileIds: Set<String>): Map<String, PublicProfile> {
        val uid = requireUserId()
        val cleanIds = profileIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(120)
        if (cleanIds.isEmpty()) return emptyMap()
        val resolved = mutableMapOf<String, PublicProfile>()
        for (targetId in cleanIds) {
            try {
                val snap = db.collection("public_profiles").document(targetId).get().await()
                if (snap.exists()) {
                    snap.toObject(
                        PublicProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )?.let { profile ->
                        resolved[targetId] = if (profile.userId.isBlank()) profile.copy(userId = targetId) else profile
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("PulseGramRepo", "Skipping profile $targetId for $uid: ${e.localizedMessage}")
            }
        }
        return resolved
    }

    suspend fun findUserByExactUsername(rawHandle: String): Result<PublicProfile?> {
        var docPath = "usernames"
        return try {
            requireUserId()
            val normalized = ImageUtils.normalizeHandle(rawHandle)
            if (normalized.length < 2) return Result.success(null)
            val handleRef = db.collection("usernames").document(normalized)
            docPath = handleRef.path
            val handleSnap = handleRef.get().await()
            if (!handleSnap.exists()) return Result.success(null)
            val ownerUid = handleSnap.getString("userId")?.trim().orEmpty()
            if (ownerUid.isEmpty()) return Result.success(null)
            val profileRef = db.collection("public_profiles").document(ownerUid)
            docPath = profileRef.path
            val profileSnap = profileRef.get().await()
            if (!profileSnap.exists()) return Result.success(null)
            val profile = profileSnap.toObject(
                PublicProfile::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docPath)
            Result.failure(e)
        }
    }

    fun observeFollowingIds(userId: String): Flow<Set<String>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/following"
        emitAll(
            db.collection("users").document(uid).collection("following")
                .limit(300)
                .snapshots()
                .map { snap -> snap.documents.map { it.id }.toSet() }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeFollowerIds(targetUserId: String): Flow<Set<String>> = flow {
        val uid = requireUserId()
        val path = "public_profiles/$targetUserId/followers"
        emitAll(
            db.collection("public_profiles").document(targetUserId).collection("followers")
                .whereEqualTo("targetUid", targetUserId)
                .limit(300)
                .snapshots()
                .map { snap -> snap.documents.map { it.id }.toSet() }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeSavedPostsTags(userId: String): Flow<Map<String, List<String>>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/saved_posts"
        emitAll(
            db.collection("users").document(uid).collection("saved_posts")
                .limit(300)
                .snapshots()
                .map { snap ->
                    snap.documents.associate { doc ->
                        val rawTags = (doc.get("tags") as? List<*>)
                            ?.mapNotNull { (it as? String)?.trim()?.lowercase()?.take(24) }
                            ?.filter { it.isNotEmpty() }
                            ?.distinct()
                            ?.take(10)
                            .orEmpty()
                        doc.id to rawTags
                    }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeSavedPostIds(userId: String): Flow<Set<String>> =
        observeSavedPostsTags(userId).map { it.keys }

    fun observeNotifications(userId: String): Flow<List<ActivityNotification>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/notifications"
        emitAll(
            db.collection("users").document(uid).collection("notifications")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        ActivityNotification::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeChats(userId: String): Flow<List<ChatThread>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "chats"
        emitAll(
            db.collection("chats")
                .whereArrayContains("participantIds", uid)
                .limit(60)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatThread::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .map { PulseE2eeCrypto.decryptChatThread(it) }
                        .sortedByDescending { it.lastMessageAt ?: it.updatedAt ?: it.createdAt }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeLatestMessagesPage(
        userId: String,
        chatId: String,
        pageSize: Long = MESSAGE_PAGE_SIZE
    ): Flow<CursorPage<ChatMessage>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "chats/$chatId/messages"
        val safeLimit = pageSize.coerceIn(10L, 60L)
        emitAll(
            db.collection("chats").document(chatId).collection("messages")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(safeLimit)
                .snapshots()
                .map { snap ->
                    val nowMs = System.currentTimeMillis()
                    val items = snap.toObjects(
                        ChatMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                        .distinctBy { it.id }
                        .map { PulseE2eeCrypto.decryptChatMessage(chatId, it) }
                        .filterNot { PulseE2eeCrypto.isMessageExpired(it, nowMs) }
                        .sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                    CursorPage(
                        items = items,
                        lastCursor = snap.documents.lastOrNull(),
                        hasMore = snap.documents.size >= safeLimit.toInt(),
                        orderedByCreatedAt = true
                    )
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun fetchOlderMessagesPage(
        userId: String,
        chatId: String,
        cursor: DocumentSnapshot,
        pageSize: Long = MESSAGE_PAGE_SIZE
    ): Result<CursorPage<ChatMessage>> {
        val path = "chats/$chatId/messages"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val safeLimit = pageSize.coerceIn(10L, 60L)
            val snap = db.collection("chats").document(chatId).collection("messages")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .startAfter(cursor)
                .limit(safeLimit)
                .get()
                .await()
            val nowMs = System.currentTimeMillis()
            val items = snap.toObjects(
                ChatMessage::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
                .distinctBy { it.id }
                .map { PulseE2eeCrypto.decryptChatMessage(chatId, it) }
                .filterNot { PulseE2eeCrypto.isMessageExpired(it, nowMs) }
                .sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
            Result.success(
                CursorPage(
                    items = items,
                    lastCursor = snap.documents.lastOrNull(),
                    hasMore = snap.documents.size >= safeLimit.toInt(),
                    orderedByCreatedAt = true
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun fetchRecentMessagesForChat(
        userId: String,
        chatId: String,
        perChatLimit: Long = 30L
    ): List<ChatMessage> {
        val uid = requireUserId()
        check(uid == userId)
        val snap = db.collection("chats").document(chatId).collection("messages")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(perChatLimit.coerceIn(10L, 60L))
            .get()
            .await()
        val nowMs = System.currentTimeMillis()
        return snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .map { PulseE2eeCrypto.decryptChatMessage(chatId, it) }
            .filterNot { PulseE2eeCrypto.isMessageExpired(it, nowMs) }
            .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
    }

    private fun parseFeedPosts(snap: QuerySnapshot): List<FeedPost> =
        snap.documents.mapNotNull { doc ->
            runCatching {
                val parsed = doc.toObject(
                    FeedPost::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: return@mapNotNull null
                val resolvedId = parsed.id.ifBlank { doc.id }
                val resolvedAuthorId = parsed.authorId.ifBlank { doc.getString("authorId").orEmpty() }
                val resolvedVisibility = parsed.visibility.ifBlank {
                    doc.getString("visibility").orEmpty().ifBlank { PostVisibility.FRIENDS.wireValue }
                }
                parsed.copy(
                    id = resolvedId,
                    authorId = resolvedAuthorId,
                    visibility = resolvedVisibility
                )
            }.onFailure { err ->
                android.util.Log.w("PulseGramRepo", "Skipping unreadable post doc ${doc.id}: ${err.localizedMessage}")
            }.getOrNull()
        }.sortedByDescending { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }

    fun observeLatestPostsPage(
        userId: String,
        pageSize: Long = POST_PAGE_SIZE
    ): Flow<CursorPage<FeedPost>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "posts"
        val safeLimit = pageSize.coerceIn(10L, 50L)
        val fallbackFlow = db.collection("posts")
            .whereEqualTo("visibility", PostVisibility.PUBLIC.wireValue)
            .limit(safeLimit)
            .snapshots()
            .map { snap ->
                val items = parseFeedPosts(snap)
                CursorPage(
                    items = items,
                    lastCursor = snap.documents.lastOrNull(),
                    hasMore = snap.documents.size >= safeLimit.toInt(),
                    orderedByCreatedAt = false
                )
            }
            .logFirestoreErrors(uid, OperationType.LIST, path)

        emitAll(
            db.collection("posts")
                .whereEqualTo("visibility", PostVisibility.PUBLIC.wireValue)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(safeLimit)
                .snapshots()
                .map { snap ->
                    val items = parseFeedPosts(snap)
                    CursorPage(
                        items = items,
                        lastCursor = snap.documents.lastOrNull(),
                        hasMore = snap.documents.size >= safeLimit.toInt(),
                        orderedByCreatedAt = true
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError?.code == FirebaseFirestoreException.Code.FAILED_PRECONDITION) {
                        handleFirestoreError(firestoreError, OperationType.LIST, path)
                        emitAll(fallbackFlow)
                    } else {
                        throw error
                    }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeMyPosts(userId: String): Flow<List<FeedPost>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "posts"
        emitAll(
            db.collection("posts")
                .whereEqualTo("authorId", uid)
                .limit(80)
                .snapshots()
                .map { snap -> parseFeedPosts(snap) }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeFollowedFriendsPosts(
        userId: String,
        followedIds: Set<String>
    ): Flow<List<FeedPost>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val targets = followedIds.map { it.trim() }.filter { it.isNotEmpty() && it != uid }.distinct().take(30)
        if (targets.isEmpty()) {
            emit(emptyList())
            return@flow
        }
        val flows = targets.flatMap { authorId ->
            listOf(
                PostVisibility.FRIENDS.wireValue,
                PostVisibility.FRIENDS_OF_FRIENDS.wireValue
            ).map { vis ->
                db.collection("posts")
                    .whereEqualTo("authorId", authorId)
                    .whereEqualTo("visibility", vis)
                    .limit(30)
                    .snapshots()
                    .map { snap -> parseFeedPosts(snap) }
                    .catch { err ->
                        android.util.Log.w("PulseGramRepo", "Skipping friend posts ($authorId/$vis): ${err.localizedMessage}")
                        emit(emptyList())
                    }
            }
        }
        emitAll(
            combine(flows) { lists ->
                lists.asSequence()
                    .flatMap { it.asSequence() }
                    .distinctBy { it.id }
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                    .toList()
            }
        )
    }

    fun observeFriendsOfFriendsPosts(userId: String): Flow<List<FeedPost>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "posts"
        emitAll(
            db.collection("posts")
                .whereEqualTo("visibility", PostVisibility.FRIENDS_OF_FRIENDS.wireValue)
                .whereArrayContains("fofAudienceUids", uid)
                .limit(60)
                .snapshots()
                .map { snap -> parseFeedPosts(snap) }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    private suspend fun computeFriendsOfFriendsAudience(authorUid: String): List<String> {
        val audience = linkedSetOf<String>()
        try {
            val directSnap = db.collection("public_profiles").document(authorUid)
                .collection("followers")
                .whereEqualTo("targetUid", authorUid)
                .limit(40)
                .get()
                .await()
            val directFollowers = directSnap.documents
                .map { it.id.trim() }
                .filter { it.isNotEmpty() && it != authorUid }
            audience.addAll(directFollowers)

            for (friendUid in directFollowers.take(25)) {
                if (audience.size >= 180) break
                try {
                    val secondDegreeSnap = db.collection("public_profiles").document(friendUid)
                        .collection("followers")
                        .whereEqualTo("targetUid", friendUid)
                        .limit(25)
                        .get()
                        .await()
                    secondDegreeSnap.documents.forEach { doc ->
                        val secondUid = doc.id.trim()
                        if (secondUid.isNotEmpty() && secondUid != authorUid && audience.size < 180) {
                            audience.add(secondUid)
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    android.util.Log.w("PulseGramRepo", "Skipping FoF hop for $friendUid: ${e.localizedMessage}")
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("PulseGramRepo", "Could not compute FoF audience for $authorUid: ${e.localizedMessage}")
        }
        return audience.toList()
    }

    suspend fun fetchOlderPostsPage(
        userId: String,
        cursor: DocumentSnapshot,
        orderedByCreatedAt: Boolean = true,
        pageSize: Long = POST_PAGE_SIZE
    ): Result<CursorPage<FeedPost>> {
        val path = "posts"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val safeLimit = pageSize.coerceIn(10L, 50L)
            val baseQuery = db.collection("posts")
                .whereEqualTo("visibility", PostVisibility.PUBLIC.wireValue)
            val orderedQuery = if (orderedByCreatedAt) {
                baseQuery.orderBy("createdAt", Query.Direction.DESCENDING)
            } else {
                baseQuery
            }
            val snap = orderedQuery
                .startAfter(cursor)
                .limit(safeLimit)
                .get()
                .await()
            val items = parseFeedPosts(snap)
            Result.success(
                CursorPage(
                    items = items,
                    lastCursor = snap.documents.lastOrNull(),
                    hasMore = snap.documents.size >= safeLimit.toInt(),
                    orderedByCreatedAt = orderedByCreatedAt
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    fun observeBlockedUsers(userId: String): Flow<List<BlockedUser>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/blocked"
        emitAll(
            db.collection("users").document(uid).collection("blocked")
                .limit(200)
                .snapshots()
                .map { snap ->
                    snap.toObjects(BlockedUser::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeDevices(userId: String): Flow<List<DeviceSession>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/devices"
        emitAll(
            db.collection("users").document(uid).collection("devices")
                .limit(50)
                .snapshots()
                .map { snap ->
                    snap.toObjects(DeviceSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.lastActiveAt?.toDate()?.time ?: 0L }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeComments(userId: String, postId: String): Flow<List<PostComment>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "posts/$postId/comments"
        emitAll(
            db.collection("posts").document(postId).collection("comments")
                .whereEqualTo("discoverable", true)
                .limit(100)
                .snapshots()
                .map { snap ->
                    snap.toObjects(PostComment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeStatusesForAuthors(
        userId: String,
        authorIds: Set<String>
    ): Flow<List<StatusStory>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val targets = (authorIds + uid).map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(40)
        if (targets.isEmpty()) {
            emit(emptyList())
            return@flow
        }
        val flows = targets.map { authorId ->
            db.collection("statuses")
                .whereEqualTo("authorId", authorId)
                .limit(20)
                .snapshots()
                .map { snap ->
                    val now = System.currentTimeMillis()
                    snap.toObjects(StatusStory::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.expiresAtMs == 0L || it.expiresAtMs > now }
                }
                .catch { emit(emptyList()) }
        }
        emitAll(
            combine(flows) { lists ->
                lists.asSequence()
                    .flatMap { it.asSequence() }
                    .distinctBy { it.id }
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                    .toList()
            }
        )
    }

    suspend fun ensureUserWorkspace(): Result<Unit> {
        var currentPath = "users"
        return try {
            val user = auth.currentUser ?: error("User must be signed in")
            val uid = user.uid
            val userRef = db.collection("users").document(uid)
            val publicRef = db.collection("public_profiles").document(uid)

            currentPath = userRef.path
            val userSnap = userRef.get().await()
            currentPath = publicRef.path
            val publicSnap = publicRef.get().await()

            val rawName = user.displayName?.takeIf { it.isNotBlank() } ?: "Pulse User"
            val email = user.email?.takeIf { it.isNotBlank() } ?: ""
            val emailHash = ImageUtils.sha256Hex(email)
            val cleanHandle = (
                email.substringBefore("@").takeIf { it.isNotBlank() } ?: rawName
                ).lowercase()
                .replace(Regex("[^a-z0-9_]+"), "_")
                .trim('_')
                .ifBlank { "pulse_${uid.take(6).lowercase()}" }
                .take(28)
                .let { if (it.length < 2) "${it}_u" else it }

            var resolvedName = rawName.take(80)
            var resolvedHandle = cleanHandle
            var resolvedBio = ""
            var resolvedAbout = "Available on PulseGram"
            var resolvedAvatar = ""
            var resolvedGhostMode = false

            if (!userSnap.exists()) {
                val privatePayload = mapOf(
                    "userId" to uid,
                    "email" to email.take(160),
                    "displayName" to resolvedName,
                    "username" to resolvedHandle,
                    "bio" to resolvedBio,
                    "about" to resolvedAbout,
                    "avatarBase64" to "",
                    "bannerBase64" to "",
                    "fcmToken" to "",
                    "ghostMode" to false,
                    "biometricLock" to false,
                    "darkTheme" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                currentPath = userRef.path
                userRef.set(privatePayload).await()
            } else {
                resolvedName = userSnap.getString("displayName")?.takeIf { it.isNotBlank() }?.take(80) ?: resolvedName
                resolvedHandle = userSnap.getString("username")?.takeIf { it.length >= 2 }?.take(40) ?: resolvedHandle
                resolvedBio = userSnap.getString("bio")?.take(300) ?: ""
                resolvedAbout = userSnap.getString("about")?.take(140) ?: "Available on PulseGram"
                resolvedAvatar = userSnap.getString("avatarBase64") ?: ""
                resolvedGhostMode = userSnap.getBoolean("ghostMode") ?: false

                // Ensure ghostMode exists on migrated private doc
                if (userSnap.getBoolean("ghostMode") == null) {
                    currentPath = userRef.path
                    userRef.update(
                        mapOf(
                            "ghostMode" to false,
                            "biometricLock" to (userSnap.getBoolean("biometricLock") ?: false),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            if (!publicSnap.exists()) {
                val publicPayload = mapOf(
                    "userId" to uid,
                    "displayName" to resolvedName,
                    "username" to resolvedHandle,
                    "emailHash" to emailHash,
                    "bio" to resolvedBio,
                    "about" to resolvedAbout,
                    "avatarBase64" to resolvedAvatar,
                    "bannerBase64" to (userSnap.getString("bannerBase64") ?: ""),
                    "ghostMode" to resolvedGhostMode,
                    "online" to !resolvedGhostMode,
                    "lastSeenLabel" to if (resolvedGhostMode) "" else "Online",
                    "followersCount" to 0L,
                    "followingCount" to 0L,
                    "discoverable" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                currentPath = publicRef.path
                publicRef.set(publicPayload).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "emailHash" to emailHash,
                    "discoverable" to false,
                    "online" to !resolvedGhostMode,
                    "lastSeenLabel" to if (resolvedGhostMode) "" else "Online",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                currentPath = publicRef.path
                publicRef.update(updates).await()
            }

            // Ensure the user's @username is reserved so friends can look them up by exact username.
            val normalizedHandle = ImageUtils.normalizeHandle(resolvedHandle)
            if (normalizedHandle.length >= 2) {
                try {
                    val handleRef = db.collection("usernames").document(normalizedHandle)
                    val handleSnap = handleRef.get().await()
                    if (!handleSnap.exists() || handleSnap.getString("userId") == uid) {
                        handleRef.set(
                            mapOf(
                                "userId" to uid,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    android.util.Log.w("PulseGramRepo", "Could not auto-reserve handle @$normalizedHandle: ${e.localizedMessage}")
                }
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, currentPath)
            Result.failure(e)
        }
    }

    suspend fun setOnlinePresence(online: Boolean, ghostMode: Boolean): Result<Unit> {
        var docPath = "public_profiles/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = auth.currentUser?.uid ?: return Result.success(Unit)
            val publicRef = db.collection("public_profiles").document(uid)
            docPath = publicRef.path
            val snap = publicRef.get().await()
            if (!snap.exists()) return Result.success(Unit)

            val label = when {
                ghostMode -> ""
                online -> "Online"
                else -> "Last seen today at ${SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())}"
            }
            publicRef.update(
                mapOf(
                    "online" to (online && !ghostMode),
                    "lastSeenLabel" to label,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (auth.currentUser != null) {
                handleFirestoreError(e, OperationType.UPDATE, docPath)
            }
            Result.failure(e)
        }
    }

    suspend fun setGhostMode(enabled: Boolean): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val userRef = db.collection("users").document(uid)
            val publicRef = db.collection("public_profiles").document(uid)
            val batch = db.batch()
            docPath = userRef.path
            batch.update(
                userRef,
                mapOf(
                    "ghostMode" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                publicRef,
                mapOf(
                    "ghostMode" to enabled,
                    "online" to !enabled,
                    "lastSeenLabel" to if (enabled) "" else "Online",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updatePrivacyCheckupSettings(settings: PrivacyCheckupSettings): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val userRef = db.collection("users").document(uid)
            val publicRef = db.collection("public_profiles").document(uid)
            val fields = settings.toFirestoreMap() + ("updatedAt" to FieldValue.serverTimestamp())
            val batch = db.batch()
            docPath = userRef.path
            batch.update(userRef, fields)
            batch.update(publicRef, fields)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateAddMeSettings(settings: AddMeSettings): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val userRef = db.collection("users").document(uid)
            val publicRef = db.collection("public_profiles").document(uid)
            val fields = settings.toFirestoreMap() + ("updatedAt" to FieldValue.serverTimestamp())
            val batch = db.batch()
            docPath = userRef.path
            batch.update(userRef, fields)
            batch.update(publicRef, fields)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun registerCurrentDevice(context: android.content.Context): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/devices"
        return try {
            val uid = requireUserId()
            val deviceId = ProfileLinkHelper.getOrCreateDeviceId(context)
            val ref = db.collection("users").document(uid).collection("devices").document(deviceId)
            docPath = ref.path
            val snapshot = ref.get().await()
            val appVersion = com.example.BuildConfig.VERSION_NAME.ifBlank { "1.0" }.take(40)
            val baseFields = mapOf(
                "deviceName" to ProfileLinkHelper.currentDeviceName(),
                "manufacturer" to ProfileLinkHelper.currentDeviceManufacturer().take(60),
                "osVersion" to ProfileLinkHelper.currentOsVersion().take(40),
                "appVersion" to appVersion,
                "platform" to "android",
                "lastActiveAt" to FieldValue.serverTimestamp()
            )
            if (snapshot.exists()) {
                ref.update(baseFields).await()
            } else {
                ref.set(
                    baseFields + mapOf(
                        "deviceId" to deviceId,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(deviceId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun removeDevice(deviceId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/devices/$deviceId"
        return try {
            val uid = requireUserId()
            val safeId = deviceId.trim()
            require(safeId.isNotEmpty()) { "Invalid device id" }
            val ref = db.collection("users").document(uid).collection("devices").document(safeId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun setBiometricLockPreference(enabled: Boolean): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = auth.currentUser?.uid ?: return Result.success(Unit)
            val userRef = db.collection("users").document(uid)
            docPath = userRef.path
            if (userRef.get().await().exists()) {
                userRef.update(
                    mapOf(
                        "biometricLock" to enabled,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun setDarkThemePreference(enabled: Boolean): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = auth.currentUser?.uid ?: return Result.success(Unit)
            val ref = db.collection("users").document(uid)
            docPath = ref.path
            if (ref.get().await().exists()) {
                ref.update(
                    mapOf(
                        "darkTheme" to enabled,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    private val fcmTokenCache = java.util.concurrent.ConcurrentHashMap<String, Pair<String, Long>>()
    private val fcmCacheTtlMs = 30_000L

    fun invalidateRecipientFcmToken(userId: String) {
        val cleanId = userId.trim()
        if (cleanId.isNotEmpty()) {
            fcmTokenCache.remove(cleanId)
        }
    }

    suspend fun getRecipientFcmToken(userId: String): String? {
        val cleanId = userId.trim()
        if (cleanId.isEmpty()) return null
        val now = System.currentTimeMillis()
        fcmTokenCache[cleanId]?.let { (cachedToken, cachedAt) ->
            if (now - cachedAt < fcmCacheTtlMs && cachedToken.isNotBlank()) {
                return cachedToken
            }
        }
        // 1. Primary cross-user lookup: /push_tokens/{uid} (signed-in get allowed, non-listable, zero PII)
        val tokenFromPushTokens = try {
            val doc = db.collection("push_tokens").document(cleanId).get().await()
            doc.getString("fcmToken")?.trim()?.takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
        if (tokenFromPushTokens != null) {
            fcmTokenCache[cleanId] = tokenFromPushTokens to now
            return tokenFromPushTokens
        }
        // 2. Fallback: owner-only /users/{uid} (succeeds if testing across devices on same account)
        return try {
            val doc = db.collection("users").document(cleanId).get().await()
            val token = doc.getString("fcmToken")?.trim()?.takeIf { it.isNotEmpty() }
            if (token != null) {
                fcmTokenCache[cleanId] = token to now
            }
            token
        } catch (_: Exception) {
            null
        }
    }

    suspend fun saveFcmToken(token: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = auth.currentUser?.uid ?: return Result.success(Unit)
            val cleanToken = token.trim().take(512)
            if (cleanToken.isEmpty()) return Result.success(Unit)
            fcmTokenCache[uid] = cleanToken to System.currentTimeMillis()

            // 1. Always publish to /push_tokens/{uid} so senders can resolve this device's token securely
            try {
                val pushRef = db.collection("push_tokens").document(uid)
                pushRef.set(
                    mapOf(
                        "userId" to uid,
                        "fcmToken" to cleanToken,
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    com.google.firebase.firestore.SetOptions.merge()
                ).await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.UPDATE, "push_tokens/$uid")
            }

            // 2. Also keep /users/{uid}.fcmToken in sync for owner profile display and legacy relays
            val ref = db.collection("users").document(uid)
            docPath = ref.path
            if (ref.get().await().exists()) {
                ref.update(
                    mapOf(
                        "fcmToken" to cleanToken,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    data class PushTokenSyncReport(
        val userId: String = "",
        val localToken: String = "",
        val usersDocToken: String = "",
        val usersDocSynced: Boolean = false,
        val usersDocError: String = "",
        val pushTokensDocToken: String = "",
        val pushTokensDocSynced: Boolean = false,
        val pushTokensDocError: String = "",
        val checkedAtMillis: Long = System.currentTimeMillis()
    ) {
        val isFullySynced: Boolean
            get() = localToken.isNotBlank() && usersDocSynced && pushTokensDocSynced
        val hasPermissionIssue: Boolean
            get() = pushTokensDocError.contains("PERMISSION_DENIED", ignoreCase = true) ||
                usersDocError.contains("PERMISSION_DENIED", ignoreCase = true)
    }

    suspend fun verifyPushTokenSync(localToken: String): PushTokenSyncReport {
        val uid = auth.currentUser?.uid.orEmpty()
        val cleanLocal = localToken.trim()
        if (uid.isEmpty()) {
            return PushTokenSyncReport(
                localToken = cleanLocal,
                usersDocError = "Not signed in",
                pushTokensDocError = "Not signed in"
            )
        }

        var usersToken = ""
        var usersErr = ""
        try {
            val doc = db.collection("users").document(uid).get().await()
            usersToken = doc.getString("fcmToken")?.trim().orEmpty()
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            usersErr = e.localizedMessage ?: e.javaClass.simpleName
        }

        var pushDocToken = ""
        var pushDocErr = ""
        try {
            val doc = db.collection("push_tokens").document(uid).get().await()
            pushDocToken = doc.getString("fcmToken")?.trim().orEmpty()
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            pushDocErr = e.localizedMessage ?: e.javaClass.simpleName
        }

        return PushTokenSyncReport(
            userId = uid,
            localToken = cleanLocal,
            usersDocToken = usersToken,
            usersDocSynced = cleanLocal.isNotBlank() && usersToken == cleanLocal,
            usersDocError = usersErr,
            pushTokensDocToken = pushDocToken,
            pushTokensDocSynced = cleanLocal.isNotBlank() && pushDocToken == cleanLocal,
            pushTokensDocError = pushDocErr
        )
    }

    suspend fun updatePinnedChats(pinnedChatIds: List<String>): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val sanitized = pinnedChatIds
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
                .take(MAX_PINNED_CHATS)
            val ref = db.collection("users").document(uid)
            docPath = ref.path
            ref.update(
                mapOf(
                    "pinnedChatIds" to sanitized,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateChatTags(
        customTags: List<ChatTag>,
        chatTagIds: Map<String, List<String>>
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val cleanTags = customTags
                .mapNotNull { tag ->
                    val label = tag.label.trim().take(20)
                    val id = tag.id.trim().take(48)
                    if (label.isEmpty() || id.isEmpty()) null
                    else mapOf(
                        "id" to id,
                        "label" to label,
                        "colorIndex" to tag.colorIndex.coerceIn(0, 5)
                    )
                }
                .distinctBy { it["id"] }
                .take(MAX_CUSTOM_TAGS)
            val validIds = cleanTags.map { it["id"] as String }.toSet()
            val cleanAssignments = chatTagIds
                .mapValues { (_, list) ->
                    list.filter { it in validIds }.distinct().take(6)
                }
                .filterValues { it.isNotEmpty() }

            val ref = db.collection("users").document(uid)
            docPath = ref.path
            ref.update(
                mapOf(
                    "customTags" to cleanTags,
                    "chatTagIds" to cleanAssignments,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateChatTheme(
        chatThemes: Map<String, ChatThemeConfig>
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val cleanMap = chatThemes
                .entries
                .filter { (chatId, _) -> chatId.isNotBlank() }
                .take(100)
                .associate { (chatId, cfg) ->
                    chatId to mapOf(
                        "accentIndex" to cfg.accentIndex.coerceIn(0, 5),
                        "wallpaperIndex" to cfg.wallpaperIndex.coerceIn(0, 7),
                        "useCustomPhoto" to cfg.useCustomPhoto
                    )
                }
            val ref = db.collection("users").document(uid)
            docPath = ref.path
            ref.update(
                mapOf(
                    "chatThemes" to cleanMap,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun isUsernameAvailable(rawHandle: String): Result<Boolean> {
        var docPath = "usernames"
        return try {
            val uid = requireUserId()
            val normalized = ImageUtils.normalizeHandle(rawHandle)
            if (normalized.length < 2) return Result.success(false)
            val ref = db.collection("usernames").document(normalized)
            docPath = ref.path
            val snap = ref.get().await()
            val owner = snap.getString("userId")
            Result.success(!snap.exists() || owner == uid)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateProfile(
        displayName: String,
        username: String,
        bio: String,
        about: String,
        avatarBase64: String?,
        bannerBase64: String? = null
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val cleanName = displayName.trim().take(80)
            val cleanHandle = ImageUtils.normalizeHandle(username)
            require(cleanName.isNotEmpty()) { "Display name cannot be empty" }
            require(cleanHandle.length >= 2) { "Username must be at least 2 letters, numbers, or underscores" }

            val userRef = db.collection("users").document(uid)
            val publicRef = db.collection("public_profiles").document(uid)
            val newHandleRef = db.collection("usernames").document(cleanHandle)
            docPath = userRef.path

            db.runTransaction { tx ->
                val userSnap = tx.get(userRef)
                val oldHandleRaw = userSnap.getString("username").orEmpty()
                val oldHandle = ImageUtils.normalizeHandle(oldHandleRaw)
                val handleSnap = tx.get(newHandleRef)
                if (handleSnap.exists() && handleSnap.getString("userId") != uid) {
                    throw IllegalStateException("@$cleanHandle is already taken. Try another handle.")
                }
                val oldHandleRef = if (oldHandle.length >= 2 && oldHandle != cleanHandle) {
                    db.collection("usernames").document(oldHandle)
                } else null
                val oldSnap = oldHandleRef?.let { tx.get(it) }

                val effectiveAvatar = avatarBase64 ?: userSnap.getString("avatarBase64").orEmpty()
                val effectiveBanner = bannerBase64 ?: userSnap.getString("bannerBase64").orEmpty()
                MediaBudget.assertWithinDocumentSafetyLimit(
                    label = "Profile images",
                    mediaFields = listOf(effectiveAvatar, effectiveBanner),
                    textFields = listOf(cleanName, cleanHandle, bio, about)
                )

                val privatePayload = mutableMapOf<String, Any>(
                    "displayName" to cleanName,
                    "username" to cleanHandle,
                    "bio" to bio.trim().take(300),
                    "about" to about.trim().take(140),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                val publicPayload = mutableMapOf<String, Any>(
                    "displayName" to cleanName,
                    "username" to cleanHandle,
                    "bio" to bio.trim().take(300),
                    "about" to about.trim().take(140),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (avatarBase64 != null) {
                    privatePayload["avatarBase64"] = avatarBase64
                    publicPayload["avatarBase64"] = avatarBase64
                }
                if (bannerBase64 != null) {
                    privatePayload["bannerBase64"] = bannerBase64
                    publicPayload["bannerBase64"] = bannerBase64
                }

                tx.update(userRef, privatePayload)
                tx.update(publicRef, publicPayload)
                tx.set(
                    newHandleRef,
                    mapOf(
                        "userId" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (oldHandleRef != null && oldSnap?.exists() == true && oldSnap.getString("userId") == uid) {
                    tx.delete(oldHandleRef)
                }
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun blockUser(target: PublicProfile): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/blocked"
        return try {
            val uid = requireUserId()
            require(target.userId.isNotBlank() && target.userId != uid) { "Cannot block this account" }
            val ref = db.collection("users").document(uid)
                .collection("blocked").document(target.userId)
            docPath = ref.path
            ref.set(
                mapOf(
                    "userId" to uid,
                    "blockedUid" to target.userId,
                    "displayName" to target.displayName.take(80),
                    "username" to target.username.take(40),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun unblockUser(blockedUid: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/blocked/$blockedUid"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
                .collection("blocked").document(blockedUid)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun submitReport(
        targetType: String,
        targetId: String,
        reason: String
    ): Result<Unit> {
        val docPath = "reports"
        return try {
            val uid = requireUserId()
            val cleanReason = reason.trim().take(300)
            require(cleanReason.length >= 2) { "Please provide a brief reason" }
            val safeType = if (targetType in setOf("user", "post", "message", "status")) targetType else "user"
            val reportId = newDocId("rep")
            db.collection("reports").document(reportId).set(
                mapOf(
                    "reporterId" to uid,
                    "targetType" to safeType,
                    "targetId" to targetId,
                    "reason" to cleanReason,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteMyAccount(): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val userRef = db.collection("users").document(uid)
            val publicRef = db.collection("public_profiles").document(uid)
            val userSnap = userRef.get().await()
            val handle = ImageUtils.normalizeHandle(userSnap.getString("username").orEmpty())

            val batch = db.batch()
            if (handle.length >= 2) {
                val handleRef = db.collection("usernames").document(handle)
                val handleSnap = handleRef.get().await()
                if (handleSnap.exists() && handleSnap.getString("userId") == uid) {
                    batch.delete(handleRef)
                }
            }
            if (publicRef.get().await().exists()) {
                batch.delete(publicRef)
            }
            if (userSnap.exists()) {
                batch.delete(userRef)
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleFollow(
        targetProfile: PublicProfile,
        actorProfile: PublicProfile? = null
    ): Result<Boolean> {
        var docPath = "public_profiles/${targetProfile.userId}"
        return try {
            val uid = requireUserId()
            require(uid != targetProfile.userId) { "You cannot follow yourself" }

            val myPublicRef = db.collection("public_profiles").document(uid)
            val targetPublicRef = db.collection("public_profiles").document(targetProfile.userId)
            val followingEdgeRef = db.collection("users").document(uid)
                .collection("following").document(targetProfile.userId)
            val followerEdgeRef = targetPublicRef.collection("followers").document(uid)

            val nowFollowing = db.runTransaction { tx ->
                val followingSnap = tx.get(followingEdgeRef)
                val targetSnap = tx.get(targetPublicRef)
                val mySnap = tx.get(myPublicRef)

                val currentlyFollowing = followingSnap.exists()
                val nextFollowing = !currentlyFollowing
                val delta = if (nextFollowing) 1L else -1L

                val currentFollowers = targetSnap.getLong("followersCount") ?: 0L
                val currentMyFollowing = mySnap.getLong("followingCount") ?: 0L
                val nextFollowers = (currentFollowers + delta).coerceAtLeast(0L)
                val nextMyFollowing = (currentMyFollowing + delta).coerceAtLeast(0L)

                if (nextFollowing) {
                    tx.set(
                        followingEdgeRef,
                        mapOf(
                            "followerUid" to uid,
                            "targetUid" to targetProfile.userId,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                    tx.set(
                        followerEdgeRef,
                        mapOf(
                            "followerUid" to uid,
                            "targetUid" to targetProfile.userId,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    tx.delete(followingEdgeRef)
                    tx.delete(followerEdgeRef)
                }

                tx.update(
                    targetPublicRef,
                    mapOf(
                        "followersCount" to nextFollowers,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(
                    myPublicRef,
                    mapOf(
                        "followingCount" to nextMyFollowing,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                nextFollowing
            }.await()

            if (nowFollowing && actorProfile != null) {
                createActivityNotification(
                    recipientUid = targetProfile.userId,
                    actorProfile = actorProfile,
                    type = ActivityNotificationType.FOLLOW,
                    targetId = uid,
                    targetSnippet = ""
                )
            }

            Result.success(nowFollowing)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun openOrCreateDirectChat(
        myProfile: PublicProfile,
        peerProfile: PublicProfile
    ): Result<String> {
        var docPath = "chats"
        return try {
            val uid = requireUserId()
            require(peerProfile.userId.isNotBlank() && peerProfile.userId != uid) {
                "Select another registered user to start a chat"
            }
            val ordered = listOf(uid, peerProfile.userId).sorted()
            val chatId = "dm_${ordered[0]}_${ordered[1]}"
            val chatRef = db.collection("chats").document(chatId)
            docPath = chatRef.path

            val existing = chatRef.get().await()
            if (!existing.exists()) {
                val payload = mapOf(
                    "isGroup" to false,
                    "groupName" to "",
                    "groupAvatarBase64" to "",
                    "participantIds" to ordered,
                    "adminIds" to ordered,
                    "participantNames" to mapOf(
                        uid to myProfile.displayName.ifBlank { "User" }.take(80),
                        peerProfile.userId to peerProfile.displayName.ifBlank { "User" }.take(80)
                    ),
                    "participantHandles" to mapOf(
                        uid to myProfile.username.ifBlank { "user" }.take(40),
                        peerProfile.userId to peerProfile.username.ifBlank { "user" }.take(40)
                    ),
                    "typingUids" to emptyList<String>(),
                    "unreadBy" to mapOf(uid to 0L, peerProfile.userId to 0L),
                    "lastMessage" to "",
                    "lastMessageSenderId" to "",
                    "lastMessageStatus" to "sent",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                // Wait for the parent chat doc commit before callers open listeners or send messages
                chatRef.set(payload).await()
            } else {
                val existingParticipants = (existing.get("participantIds") as? List<*>)
                    .orEmpty()
                    .filterIsInstance<String>()
                check(uid in existingParticipants) { "You do not have access to this conversation" }
            }
            Result.success(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createGroupChat(
        myProfile: PublicProfile,
        groupName: String,
        selectedMembers: List<PublicProfile>,
        groupAvatarBase64: String?
    ): Result<String> {
        var docPath = "chats"
        return try {
            val uid = requireUserId()
            val cleanGroupName = groupName.trim().take(80)
            require(cleanGroupName.isNotEmpty()) { "Group name is required" }
            val distinctPeers = selectedMembers.filter { it.userId != uid }.distinctBy { it.userId }
            require(distinctPeers.isNotEmpty()) { "Select at least one member for the group" }

            val allProfiles = listOf(myProfile) + distinctPeers
            val participantIds = allProfiles.map { it.userId }.distinct()
            val namesMap = allProfiles.associate { it.userId to it.displayName.ifBlank { "User" }.take(80) }
            val handlesMap = allProfiles.associate { it.userId to it.username.ifBlank { "user" }.take(40) }
            val unreadMap = participantIds.associateWith { if (it == uid) 0L else 1L }

            val chatId = newDocId("grp")
            val chatRef = db.collection("chats").document(chatId)
            docPath = chatRef.path

            val cleanGroupAvatar = groupAvatarBase64?.takeIf { it.isNotBlank() } ?: ""
            MediaBudget.assertWithinDocumentSafetyLimit(
                label = "Group avatar",
                mediaFields = listOf(cleanGroupAvatar),
                textFields = listOf(cleanGroupName)
            )
            val initialLastMessage = PulseE2eeCrypto.encryptText(
                chatId = chatId,
                plaintext = "${myProfile.displayName.ifBlank { "Admin" }} created \"$cleanGroupName\"",
                field = PulseE2eeCrypto.FIELD_PREVIEW,
                maxEncodedChars = 500
            )
            val payload = mapOf(
                "isGroup" to true,
                "groupName" to cleanGroupName,
                "groupAvatarBase64" to cleanGroupAvatar,
                "participantIds" to participantIds,
                "adminIds" to listOf(uid),
                "participantNames" to namesMap,
                "participantHandles" to handlesMap,
                "typingUids" to emptyList<String>(),
                "unreadBy" to unreadMap,
                "lastMessage" to initialLastMessage,
                "lastMessageSenderId" to uid,
                "lastMessageStatus" to "sent",
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            chatRef.set(payload).await()
            Result.success(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addGroupMembers(
        chat: ChatThread,
        newMembers: List<PublicProfile>
    ): Result<Unit> {
        var docPath = "chats/${chat.id}"
        return try {
            val uid = requireUserId()
            require(chat.groupChat && uid in chat.adminIds) { "Only group admins can add members" }
            val toAdd = newMembers.filter { it.userId !in chat.participantIds && it.allowAddByGroup }
            if (toAdd.isEmpty()) return Result.success(Unit)

            val updatedIds = (chat.participantIds + toAdd.map { it.userId }).distinct().take(50)
            val updatedNames = chat.participantNames.toMutableMap().apply {
                toAdd.forEach { put(it.userId, it.displayName.ifBlank { "User" }.take(80)) }
            }
            val updatedHandles = chat.participantHandles.toMutableMap().apply {
                toAdd.forEach { put(it.userId, it.username.ifBlank { "user" }.take(40)) }
            }
            val updatedUnread = chat.unreadBy.toMutableMap().apply {
                toAdd.forEach { put(it.userId, 0L) }
            }

            db.collection("chats").document(chat.id).update(
                mapOf(
                    "participantIds" to updatedIds,
                    "participantNames" to updatedNames,
                    "participantHandles" to updatedHandles,
                    "unreadBy" to updatedUnread,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun removeGroupMember(
        chat: ChatThread,
        memberId: String
    ): Result<Unit> {
        var docPath = "chats/${chat.id}"
        return try {
            val uid = requireUserId()
            require(chat.groupChat && uid in chat.adminIds) { "Only group admins can remove members" }
            require(memberId != uid) { "Use Leave Group to remove yourself" }

            val updatedIds = chat.participantIds.filterNot { it == memberId }
            val updatedAdmins = chat.adminIds.filterNot { it == memberId }
            val updatedNames = chat.participantNames.toMutableMap().apply { remove(memberId) }
            val updatedHandles = chat.participantHandles.toMutableMap().apply { remove(memberId) }
            val updatedUnread = chat.unreadBy.toMutableMap().apply { remove(memberId) }

            db.collection("chats").document(chat.id).update(
                mapOf(
                    "participantIds" to updatedIds,
                    "adminIds" to updatedAdmins,
                    "participantNames" to updatedNames,
                    "participantHandles" to updatedHandles,
                    "unreadBy" to updatedUnread,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun renameGroup(chat: ChatThread, newName: String): Result<Unit> {
        var docPath = "chats/${chat.id}"
        return try {
            val uid = requireUserId()
            require(chat.groupChat && uid in chat.adminIds) { "Only group admins can rename the group" }
            val clean = newName.trim().take(80)
            require(clean.isNotEmpty()) { "Group name cannot be empty" }
            db.collection("chats").document(chat.id).update(
                mapOf(
                    "groupName" to clean,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun leaveGroup(chat: ChatThread): Result<Unit> {
        var docPath = "chats/${chat.id}"
        return try {
            val uid = requireUserId()
            require(chat.groupChat) { "Only group chats can be left" }
            val chatRef = db.collection("chats").document(chat.id)
            val remainingIds = chat.participantIds.filterNot { it == uid }
            if (remainingIds.isEmpty() && uid in chat.adminIds) {
                chatRef.delete().await()
                return Result.success(Unit)
            }
            var remainingAdmins = chat.adminIds.filterNot { it == uid }
            if (remainingAdmins.isEmpty() && remainingIds.isNotEmpty()) {
                remainingAdmins = listOf(remainingIds.first())
            }
            val updatedNames = chat.participantNames.toMutableMap().apply { remove(uid) }
            val updatedHandles = chat.participantHandles.toMutableMap().apply { remove(uid) }
            val updatedUnread = chat.unreadBy.toMutableMap().apply { remove(uid) }
            val updatedTyping = chat.typingUids.filterNot { it == uid }

            chatRef.update(
                mapOf(
                    "participantIds" to remainingIds,
                    "adminIds" to remainingAdmins,
                    "participantNames" to updatedNames,
                    "participantHandles" to updatedHandles,
                    "unreadBy" to updatedUnread,
                    "typingUids" to updatedTyping,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun setTypingState(chatId: String, isTyping: Boolean, myGhostMode: Boolean): Result<Unit> {
        var docPath = "chats/$chatId"
        return try {
            val uid = auth.currentUser?.uid ?: return Result.success(Unit)
            val chatRef = db.collection("chats").document(chatId)
            val shouldShowTyping = isTyping && !myGhostMode
            chatRef.update(
                mapOf(
                    "typingUids" to if (shouldShowTyping) FieldValue.arrayUnion(uid) else FieldValue.arrayRemove(uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.success(Unit)
        }
    }

    suspend fun markIncomingChatsDelivered(
        chats: List<ChatThread>,
        myGhostMode: Boolean
    ) {
        if (myGhostMode) return
        val uid = auth.currentUser?.uid ?: return
        val pending = chats.filter {
            it.lastMessageSenderId.isNotBlank() &&
                it.lastMessageSenderId != uid &&
                it.lastMessageStatus == "sent"
        }
        if (pending.isEmpty()) return
        try {
            val batch = db.batch()
            pending.take(15).forEach { chat ->
                batch.update(
                    db.collection("chats").document(chat.id),
                    mapOf(
                        "lastMessageStatus" to "delivered",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    suspend fun markChatOpened(
        chat: ChatThread,
        currentMessages: List<ChatMessage>,
        myGhostMode: Boolean
    ): Result<Unit> {
        var docPath = "chats/${chat.id}"
        return try {
            val uid = requireUserId()
            val chatRef = db.collection("chats").document(chat.id)
            docPath = chatRef.path

            val batch = db.batch()
            val hasUnreadForMe = (chat.unreadBy[uid] ?: 0L) > 0L
            val canUpgradeLastStatus = !myGhostMode &&
                chat.lastMessageSenderId.isNotBlank() &&
                chat.lastMessageSenderId != uid &&
                chat.lastMessageStatus != "seen"

            if (hasUnreadForMe || canUpgradeLastStatus) {
                val updatedUnread = chat.unreadBy.toMutableMap().apply { put(uid, 0L) }
                val chatUpdates = mutableMapOf<String, Any>(
                    "unreadBy" to updatedUnread,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (canUpgradeLastStatus) {
                    chatUpdates["lastMessageStatus"] = "seen"
                }
                batch.update(chatRef, chatUpdates)
            }

            val messagesToMarkSeen = if (!myGhostMode) {
                currentMessages
                    .filter { it.senderId != uid && (it.status != "seen" || uid !in it.seenBy) }
                    .take(100)
            } else {
                emptyList()
            }

            if (messagesToMarkSeen.isNotEmpty()) {
                val nowMs = System.currentTimeMillis()
                messagesToMarkSeen.forEach { msg ->
                    val nextSeenBy = msg.seenBy.toMutableMap().apply { put(uid, nowMs) }
                    batch.update(
                        chatRef.collection("messages").document(msg.id),
                        mapOf(
                            "status" to "seen",
                            "seenBy" to nextSeenBy,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            if (hasUnreadForMe || canUpgradeLastStatus || messagesToMarkSeen.isNotEmpty()) {
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateChatEphemeralTimer(chatId: String, ttlSec: Long): Result<Unit> {
        var docPath = "chats/$chatId"
        return try {
            requireUserId()
            val safeTtl = ttlSec.coerceIn(0L, 2_592_000L)
            val chatRef = db.collection("chats").document(chatId)
            docPath = chatRef.path
            chatRef.update(
                mapOf(
                    "ephemeralTtlSec" to safeTtl,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun sendMessage(
        chat: ChatThread,
        myProfile: PublicProfile,
        text: String,
        imageBase64: String? = null,
        audioBase64: String? = null,
        audioUrl: String? = null,
        audioDurationSec: Long? = null,
        fileBase64: String? = null,
        fileName: String? = null,
        fileMimeType: String? = null,
        fileSize: Long? = null,
        messageType: String = "text",
        replyToId: String? = null,
        replyPreview: String? = null,
        statusReplyRef: String? = null,
        forwarded: Boolean = false,
        disappearAfterSec: Long? = null,
        clientMessageId: String? = null,
        locationLat: Double? = null,
        locationLng: Double? = null,
        locationAccuracyM: Double? = null,
        locationLabel: String? = null,
        locationLiveUntilMs: Long? = null,
        locationActive: Boolean? = null
    ): Result<String> {
        var docPath = "chats/${chat.id}/messages"
        return try {
            val uid = requireUserId()
            val trimmed = text.trim()
            val hasAudio = !audioBase64.isNullOrBlank() || !audioUrl.isNullOrBlank()
            val hasFile = !fileBase64.isNullOrBlank()
            val hasLocation = locationLat != null && locationLng != null
            require(trimmed.isNotEmpty() || !imageBase64.isNullOrBlank() || hasAudio || hasFile || hasLocation) {
                "Cannot send empty message"
            }

            val encryptedText = if (trimmed.isNotEmpty()) {
                PulseE2eeCrypto.encryptText(
                    chatId = chat.id,
                    plaintext = trimmed,
                    field = PulseE2eeCrypto.FIELD_TEXT,
                    maxEncodedChars = 2000
                )
            } else {
                ""
            }
            val encryptedReplyPreview = replyPreview?.takeIf { it.isNotBlank() }?.let {
                PulseE2eeCrypto.encryptText(
                    chatId = chat.id,
                    plaintext = it,
                    field = PulseE2eeCrypto.FIELD_REPLY,
                    maxEncodedChars = 240
                )
            }
            val encryptedImage = imageBase64?.takeIf { it.isNotBlank() }?.let {
                PulseE2eeCrypto.encryptMediaBase64(chat.id, it, PulseE2eeCrypto.FIELD_IMAGE)
            }
            val encryptedAudio = audioBase64?.takeIf { it.isNotBlank() }?.let {
                if (PulseE2eeCrypto.isEncryptedPayload(it)) it
                else PulseE2eeCrypto.encryptMediaBase64(chat.id, it, PulseE2eeCrypto.FIELD_AUDIO)
            }
            val encryptedFile = fileBase64?.takeIf { it.isNotBlank() }?.let {
                PulseE2eeCrypto.encryptMediaBase64(chat.id, it, PulseE2eeCrypto.FIELD_FILE)
            }

            MediaBudget.assertWithinDocumentSafetyLimit(
                label = "Encrypted message attachment",
                mediaFields = listOf(encryptedImage, encryptedAudio, encryptedFile),
                textFields = listOf(encryptedText, encryptedReplyPreview, statusReplyRef, audioUrl, fileName, fileMimeType)
            )

            val chatRef = db.collection("chats").document(chat.id)
            val safeParticipants = (chat.participantIds + uid)
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
                .sorted()
                .take(50)

            // Confirm parent chats/{chatId} doc with participantIds is committed BEFORE writing message
            val parentSnap = chatRef.get().await()
            val parentEphemeralTtl = if (!parentSnap.exists()) {
                val initialNames = chat.participantNames.toMutableMap().apply {
                    putIfAbsent(uid, myProfile.displayName.ifBlank { "User" }.take(80))
                }
                val initialHandles = chat.participantHandles.toMutableMap().apply {
                    putIfAbsent(uid, myProfile.username.ifBlank { "user" }.take(40))
                }
                val initialUnread = safeParticipants.associateWith { 0L }
                val initialTtl = chat.ephemeralTtlSec.coerceIn(0L, 2_592_000L)
                chatRef.set(
                    mapOf(
                        "isGroup" to chat.groupChat,
                        "groupName" to chat.groupName.take(80),
                        "groupAvatarBase64" to chat.groupAvatarBase64,
                        "participantIds" to safeParticipants,
                        "adminIds" to chat.adminIds.ifEmpty { safeParticipants },
                        "participantNames" to initialNames,
                        "participantHandles" to initialHandles,
                        "typingUids" to emptyList<String>(),
                        "unreadBy" to initialUnread,
                        "lastMessage" to "",
                        "lastMessageSenderId" to "",
                        "lastMessageStatus" to "sent",
                        "ephemeralTtlSec" to initialTtl,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                initialTtl
            } else {
                (parentSnap.get("ephemeralTtlSec") as? Number)?.toLong()?.coerceIn(0L, 2_592_000L)
                    ?: chat.ephemeralTtlSec.coerceIn(0L, 2_592_000L)
            }

            val effectiveTtl = (disappearAfterSec ?: parentEphemeralTtl).coerceIn(0L, 2_592_000L)
            val expiresAtMs = if (effectiveTtl > 0L) {
                System.currentTimeMillis() + effectiveTtl * 1000L
            } else {
                0L
            }

            val cleanClientId = clientMessageId?.trim()
                ?.takeIf { it.length in 1..128 && it.matches(Regex("^[a-zA-Z0-9_\\-]+$")) }
            val msgId = cleanClientId ?: newDocId("msg")
            val msgRef = chatRef.collection("messages").document(msgId)
            docPath = msgRef.path

            val senderName = myProfile.displayName.ifBlank { "Pulse User" }.take(80)
            val msgPayload = mapOf(
                "chatId" to chat.id,
                "senderId" to uid,
                "senderName" to senderName,
                "participantIds" to safeParticipants,
                "text" to encryptedText,
                "imageBase64" to encryptedImage?.takeIf { it.isNotBlank() },
                "audioBase64" to encryptedAudio?.takeIf { it.isNotBlank() },
                "audioUrl" to audioUrl?.takeIf { it.isNotBlank() }?.take(500),
                "audioDurationSec" to if (hasAudio) (audioDurationSec ?: 1L).coerceIn(0L, 180L) else null,
                "fileBase64" to encryptedFile?.takeIf { it.isNotBlank() },
                "fileName" to fileName?.takeIf { it.isNotBlank() }?.take(160),
                "fileMimeType" to fileMimeType?.takeIf { it.isNotBlank() }?.take(100),
                "fileSize" to if (hasFile) fileSize else null,
                "messageType" to if (messageType != "text") messageType else null,
                "replyToId" to replyToId?.takeIf { it.isNotBlank() }?.take(128),
                "replyPreview" to encryptedReplyPreview?.takeIf { it.isNotBlank() },
                "statusReplyRef" to statusReplyRef?.takeIf { it.isNotBlank() }?.take(140),
                "status" to "sent",
                "reactions" to emptyMap<String, String>(),
                "seenBy" to emptyMap<String, Long>(),
                "starredBy" to emptyMap<String, Long>(),
                "forwarded" to if (forwarded) true else null,
                "locationLat" to if (hasLocation) locationLat!!.coerceIn(-90.0, 90.0) else null,
                "locationLng" to if (hasLocation) locationLng!!.coerceIn(-180.0, 180.0) else null,
                "locationAccuracyM" to if (hasLocation) (locationAccuracyM ?: 0.0).coerceIn(0.0, 50000.0) else null,
                "locationLabel" to if (hasLocation) locationLabel?.trim()?.takeIf { it.isNotBlank() }?.take(120) else null,
                "locationLiveUntilMs" to if (hasLocation) (locationLiveUntilMs ?: 0L).coerceAtLeast(0L) else null,
                "locationUpdatedAtMs" to if (hasLocation) System.currentTimeMillis() else null,
                "locationActive" to if (hasLocation) (locationActive == true) else null,
                "disappearAfterSec" to if (effectiveTtl > 0L) effectiveTtl else null,
                "expiresAtMs" to if (expiresAtMs > 0L) expiresAtMs else null,
                "deleted" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            val rawPreviewPlain = when {
                trimmed.isNotEmpty() -> trimmed
                hasLocation -> if (locationActive == true) "Live location" else "Shared location"
                hasAudio -> "Voice note (${(audioDurationSec ?: 1L)}s)"
                !imageBase64.isNullOrBlank() -> "Photo"
                hasFile -> when (messageType) {
                    "video" -> "Video: ${fileName ?: "video"}"
                    "apk" -> "APK: ${fileName ?: "app.apk"}"
                    else -> "File: ${fileName ?: "attachment"}"
                }
                else -> "Message"
            }
            val previewPlain = if (effectiveTtl > 0L) "⏳ $rawPreviewPlain" else rawPreviewPlain
            val encryptedPreview = PulseE2eeCrypto.encryptText(
                chatId = chat.id,
                plaintext = previewPlain,
                field = PulseE2eeCrypto.FIELD_PREVIEW,
                maxEncodedChars = 500
            )

            val updatedUnread = safeParticipants.associateWith { participantId ->
                if (participantId == uid) 0L else (chat.unreadBy[participantId] ?: 0L) + 1L
            }
            val nextTyping = chat.typingUids.filterNot { it == uid }

            // Commit message after parent doc is guaranteed present, then update chat preview metadata
            msgRef.set(msgPayload).await()
            try {
                chatRef.update(
                    mapOf(
                        "lastMessage" to encryptedPreview,
                        "lastMessageSenderId" to uid,
                        "lastMessageStatus" to "sent",
                        "lastMessageAt" to FieldValue.serverTimestamp(),
                        "unreadBy" to updatedUnread,
                        "typingUids" to nextTyping,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                // Message document already persisted; do not mark optimistic bubble as failed on preview update hiccup
            }
            Result.success(msgId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateLiveLocationMessage(
        chatId: String,
        messageId: String,
        lat: Double,
        lng: Double,
        accuracyM: Double
    ): Result<Unit> {
        val docPath = "chats/$chatId/messages/$messageId"
        return try {
            requireUserId()
            db.collection("chats").document(chatId)
                .collection("messages").document(messageId)
                .update(
                    mapOf(
                        "locationLat" to lat.coerceIn(-90.0, 90.0),
                        "locationLng" to lng.coerceIn(-180.0, 180.0),
                        "locationAccuracyM" to accuracyM.coerceIn(0.0, 50000.0),
                        "locationUpdatedAtMs" to System.currentTimeMillis(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun stopLiveLocationMessage(
        chatId: String,
        messageId: String
    ): Result<Unit> {
        val docPath = "chats/$chatId/messages/$messageId"
        return try {
            requireUserId()
            db.collection("chats").document(chatId)
                .collection("messages").document(messageId)
                .update(
                    mapOf(
                        "locationActive" to false,
                        "locationLiveUntilMs" to 0L,
                        "locationUpdatedAtMs" to System.currentTimeMillis(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleReaction(chatId: String, message: ChatMessage, emoji: String): Result<Unit> {
        var docPath = "chats/$chatId/messages/${message.id}"
        return try {
            val uid = requireUserId()
            val msgRef = db.collection("chats").document(chatId)
                .collection("messages").document(message.id)
            docPath = msgRef.path
            val updatedReactions = message.reactions.toMutableMap()
            if (updatedReactions[uid] == emoji) {
                updatedReactions.remove(uid)
            } else {
                updatedReactions[uid] = emoji
            }
            msgRef.update(
                mapOf(
                    "reactions" to updatedReactions,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleStarMessage(chatId: String, message: ChatMessage): Result<Boolean> {
        var docPath = "chats/$chatId/messages/${message.id}"
        return try {
            val uid = requireUserId()
            val msgRef = db.collection("chats").document(chatId)
                .collection("messages").document(message.id)
            docPath = msgRef.path
            val updatedStarred = message.starredBy.toMutableMap()
            val nowStarred = if (uid in updatedStarred) {
                updatedStarred.remove(uid)
                false
            } else {
                updatedStarred[uid] = System.currentTimeMillis()
                true
            }
            msgRef.update(
                mapOf(
                    "starredBy" to updatedStarred,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(nowStarred)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun purgeExpiredMessages(chatId: String, expiredMessageIds: List<String>): Result<Int> {
        val cleanIds = expiredMessageIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleanIds.isEmpty()) return Result.success(0)
        val docPath = "chats/$chatId/messages"
        return try {
            requireUserId()
            val msgsRef = db.collection("chats").document(chatId).collection("messages")
            var deletedCount = 0
            cleanIds.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { id ->
                    batch.delete(msgsRef.document(id))
                }
                batch.commit().await()
                deletedCount += chunk.size
            }
            Result.success(deletedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteMessage(chatId: String, messageId: String): Result<Unit> {
        var docPath = "chats/$chatId/messages/$messageId"
        return try {
            requireUserId()
            val msgRef = db.collection("chats").document(chatId)
                .collection("messages").document(messageId)
            docPath = msgRef.path
            msgRef.update(
                mapOf(
                    "deleted" to true,
                    "text" to PulseE2eeCrypto.encryptText(
                        chatId = chatId,
                        plaintext = "This message was unsent",
                        field = PulseE2eeCrypto.FIELD_TEXT,
                        maxEncodedChars = 2000
                    ),
                    "imageBase64" to "",
                    "audioBase64" to "",
                    "audioUrl" to "",
                    "audioDurationSec" to 0L,
                    "fileBase64" to "",
                    "fileName" to "",
                    "fileMimeType" to "",
                    "fileSize" to 0L,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createPost(
        profile: PublicProfile,
        caption: String,
        location: String,
        imageBase64: String?,
        visibility: PostVisibility = PostVisibility.FRIENDS
    ): Result<FeedPost> {
        var docPath = "posts"
        return try {
            val uid = requireUserId()
            val cleanImage = imageBase64?.takeIf { it.isNotBlank() }
                ?: throw IllegalArgumentException("Please select a photo from your gallery")
            val safeAvatar = profile.avatarBase64.takeIf { it.length <= MediaBudget.MAX_AVATAR_BASE64_CHARS }.orEmpty()
            val cleanCaption = caption.trim().take(1000)
            val cleanLocation = location.trim().take(100)
            val cleanAuthorName = profile.displayName.ifBlank { "Pulse User" }.take(80)
            val cleanAuthorHandle = profile.username.ifBlank { "pulse_user" }.take(40)
            MediaBudget.assertWithinDocumentSafetyLimit(
                label = "Post image",
                mediaFields = listOf(safeAvatar, cleanImage),
                textFields = listOf(cleanCaption, cleanLocation)
            )
            val postId = newDocId("post")
            val postRef = db.collection("posts").document(postId)
            docPath = postRef.path

            val fofAudience = if (visibility == PostVisibility.FRIENDS_OF_FRIENDS) {
                computeFriendsOfFriendsAudience(uid)
            } else emptyList()

            val payload = mapOf(
                "authorId" to uid,
                "authorName" to cleanAuthorName,
                "authorHandle" to cleanAuthorHandle,
                "authorAvatarBase64" to safeAvatar,
                "imageBase64" to cleanImage,
                "caption" to cleanCaption,
                "location" to cleanLocation,
                "likedByUids" to emptyList<String>(),
                "likesCount" to 0L,
                "commentsCount" to 0L,
                "visibility" to visibility.wireValue,
                "fofAudienceUids" to fofAudience,
                "discoverable" to (visibility == PostVisibility.PUBLIC),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            postRef.set(payload).await()
            val nowTs = Timestamp.now()
            Result.success(
                FeedPost(
                    id = postId,
                    authorId = uid,
                    authorName = cleanAuthorName,
                    authorHandle = cleanAuthorHandle,
                    authorAvatarBase64 = safeAvatar,
                    imageBase64 = cleanImage,
                    caption = cleanCaption,
                    location = cleanLocation,
                    likedByUids = emptyList(),
                    likesCount = 0L,
                    commentsCount = 0L,
                    visibility = visibility.wireValue,
                    fofAudienceUids = fofAudience,
                    discoverable = visibility == PostVisibility.PUBLIC,
                    createdAt = nowTs,
                    updatedAt = nowTs
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updatePostVisibility(
        postId: String,
        visibility: PostVisibility
    ): Result<Unit> {
        var docPath = "posts/$postId"
        return try {
            val uid = requireUserId()
            val postRef = db.collection("posts").document(postId)
            docPath = postRef.path
            val fofAudience = if (visibility == PostVisibility.FRIENDS_OF_FRIENDS) {
                computeFriendsOfFriendsAudience(uid)
            } else emptyList()
            postRef.update(
                mapOf(
                    "visibility" to visibility.wireValue,
                    "fofAudienceUids" to fofAudience,
                    "discoverable" to (visibility == PostVisibility.PUBLIC),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deletePost(postId: String): Result<Unit> {
        var docPath = "posts/$postId"
        return try {
            requireUserId()
            db.collection("posts").document(postId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleLike(
        post: FeedPost,
        actorProfile: PublicProfile? = null
    ): Result<Unit> {
        var docPath = "posts/${post.id}"
        return try {
            val uid = requireUserId()
            val postRef = db.collection("posts").document(post.id)
            docPath = postRef.path

            val addedLike = db.runTransaction { tx ->
                val snap = tx.get(postRef)
                val currentLiked = (snap.get("likedByUids") as? List<*>)
                    ?.filterIsInstance<String>()
                    .orEmpty()
                val alreadyLiked = uid in currentLiked
                val nextList = if (alreadyLiked) {
                    currentLiked.filterNot { it == uid }
                } else {
                    (currentLiked + uid).distinct()
                }
                tx.update(
                    postRef,
                    mapOf(
                        "likedByUids" to nextList,
                        "likesCount" to nextList.size.toLong(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                !alreadyLiked
            }.await()

            if (addedLike && actorProfile != null && post.authorId.isNotBlank() && post.authorId != uid) {
                createActivityNotification(
                    recipientUid = post.authorId,
                    actorProfile = actorProfile,
                    type = ActivityNotificationType.LIKE,
                    targetId = post.id,
                    targetSnippet = post.caption.trim().take(120)
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleSave(postId: String, currentlySaved: Boolean): Result<Boolean> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/saved_posts/$postId"
        return try {
            val uid = requireUserId()
            val savedRef = db.collection("users").document(uid)
                .collection("saved_posts").document(postId)
            docPath = savedRef.path
            val nextSaved = !currentlySaved
            if (nextSaved) {
                savedRef.set(
                    mapOf(
                        "userId" to uid,
                        "postId" to postId,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                savedRef.delete().await()
            }
            Result.success(nextSaved)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateSavedPostTags(postId: String, tags: List<String>): Result<List<String>> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/saved_posts/$postId"
        return try {
            val uid = requireUserId()
            val normalized = tags
                .map { it.trim().removePrefix("#").lowercase().take(24) }
                .filter { it.isNotEmpty() }
                .distinct()
                .take(10)
            val savedRef = db.collection("users").document(uid)
                .collection("saved_posts").document(postId)
            docPath = savedRef.path
            savedRef.update("tags", normalized).await()
            Result.success(normalized)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun getPostById(postId: String): Result<FeedPost?> {
        val cleanId = postId.trim()
        if (cleanId.isEmpty()) return Result.success(null)
        var docPath = "posts/$cleanId"
        return try {
            val ref = db.collection("posts").document(cleanId)
            docPath = ref.path
            val snap = ref.get().await()
            if (!snap.exists()) return Result.success(null)
            val post = snap.toObject(FeedPost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            Result.success(post)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docPath)
            Result.failure(e)
        }
    }

    suspend fun voteComment(postId: String, commentId: String, isLike: Boolean): Result<Unit> {
        var docPath = "posts/$postId/comments/$commentId"
        return try {
            val uid = requireUserId()
            val commentRef = db.collection("posts").document(postId).collection("comments").document(commentId)
            docPath = commentRef.path
            val snap = commentRef.get().await()
            if (!snap.exists()) return Result.success(Unit)

            val currentLiked = (snap.get("likedByUids") as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
            val currentDisliked = (snap.get("dislikedByUids") as? List<*>)?.mapNotNull { it as? String } ?: emptyList()

            val newLiked: List<String>
            val newDisliked: List<String>

            if (isLike) {
                if (uid in currentLiked) {
                    newLiked = currentLiked.filterNot { it == uid }
                    newDisliked = currentDisliked
                } else {
                    newLiked = (currentLiked + uid).distinct()
                    newDisliked = currentDisliked.filterNot { it == uid }
                }
            } else {
                if (uid in currentDisliked) {
                    newDisliked = currentDisliked.filterNot { it == uid }
                    newLiked = currentLiked
                } else {
                    newDisliked = (currentDisliked + uid).distinct()
                    newLiked = currentLiked.filterNot { it == uid }
                }
            }

            commentRef.update(
                mapOf(
                    "likesCount" to newLiked.size.toLong(),
                    "dislikesCount" to newDisliked.size.toLong(),
                    "likedByUids" to newLiked,
                    "dislikedByUids" to newDisliked
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addComment(
        post: FeedPost,
        profile: PublicProfile,
        text: String,
        replyToCommentId: String = "",
        replyToAuthorName: String = "",
        rootCommentId: String = ""
    ): Result<Unit> {
        var docPath = "posts/${post.id}/comments"
        return try {
            val uid = requireUserId()
            val clean = text.trim().take(500)
            require(clean.isNotEmpty()) { "Comment cannot be empty" }

            val postRef = db.collection("posts").document(post.id)
            val commentId = newDocId("c")
            val commentRef = postRef.collection("comments").document(commentId)
            docPath = commentRef.path

            val payload = mutableMapOf<String, Any>(
                "postId" to post.id,
                "authorId" to uid,
                "authorName" to profile.displayName.ifBlank { "Pulse User" }.take(80),
                "authorHandle" to profile.username.ifBlank { "pulse_user" }.take(40),
                "text" to clean,
                "likesCount" to 0L,
                "dislikesCount" to 0L,
                "likedByUids" to emptyList<String>(),
                "dislikedByUids" to emptyList<String>(),
                "discoverable" to true,
                "createdAt" to FieldValue.serverTimestamp()
            )

            if (profile.avatarBase64.isNotBlank()) {
                payload["authorAvatarBase64"] = profile.avatarBase64.take(300000)
            }
            if (replyToCommentId.isNotBlank()) {
                payload["replyToCommentId"] = replyToCommentId.take(128)
            }
            if (replyToAuthorName.isNotBlank()) {
                payload["replyToAuthorName"] = replyToAuthorName.take(80)
            }
            if (rootCommentId.isNotBlank()) {
                payload["rootCommentId"] = rootCommentId.take(128)
            }

            val batch = db.batch()
            batch.set(commentRef, payload)
            batch.update(
                postRef,
                mapOf(
                    "commentsCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()

            if (post.authorId.isNotBlank() && post.authorId != uid) {
                createActivityNotification(
                    recipientUid = post.authorId,
                    actorProfile = profile,
                    type = if (replyToCommentId.isNotBlank()) {
                        ActivityNotificationType.REPLY
                    } else {
                        ActivityNotificationType.COMMENT
                    },
                    targetId = post.id,
                    targetSnippet = clean.take(180)
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createStatus(
        profile: PublicProfile,
        textStatus: Boolean,
        textContent: String,
        gradientIndex: Int,
        fontStyleIndex: Int,
        imageBase64: String?,
        caption: String,
        pollQuestion: String = "",
        pollOptions: List<String> = emptyList()
    ): Result<Unit> {
        var docPath = "statuses"
        return try {
            val uid = requireUserId()
            val cleanPollQuestion = pollQuestion.trim().take(140)
            val cleanPollOptions = pollOptions
                .map { it.trim().take(60) }
                .filter { it.isNotBlank() }
                .take(4)
            val hasValidPoll = cleanPollQuestion.isNotBlank() && cleanPollOptions.size >= 2
            if (textStatus) {
                require(textContent.isNotBlank() || hasValidPoll) { "Status message cannot be empty" }
            } else {
                require(!imageBase64.isNullOrBlank()) { "Please pick an image for your status" }
            }

            val statusId = newDocId("st")
            val ref = db.collection("statuses").document(statusId)
            docPath = ref.path

            val cleanStatusImage = imageBase64?.takeIf { it.isNotBlank() } ?: ""
            val safeAvatar = profile.avatarBase64.takeIf { it.length <= MediaBudget.MAX_AVATAR_BASE64_CHARS }.orEmpty()
            MediaBudget.assertWithinDocumentSafetyLimit(
                label = "Status image",
                mediaFields = listOf(safeAvatar, cleanStatusImage),
                textFields = listOf(textContent.trim().take(350), caption.trim().take(240), cleanPollQuestion) + cleanPollOptions
            )
            val now = System.currentTimeMillis()
            val payload = mutableMapOf<String, Any>(
                "authorId" to uid,
                "authorName" to profile.displayName.ifBlank { "Pulse User" }.take(80),
                "authorHandle" to profile.username.ifBlank { "pulse_user" }.take(40),
                "authorAvatarBase64" to safeAvatar,
                "textStatus" to textStatus,
                "textContent" to textContent.trim().take(350),
                "gradientIndex" to gradientIndex.toLong().coerceIn(0L, 10L),
                "fontStyleIndex" to fontStyleIndex.toLong().coerceIn(0L, 5L),
                "imageBase64" to cleanStatusImage,
                "caption" to caption.trim().take(240),
                "viewerIds" to emptyList<String>(),
                "viewerNames" to emptyList<String>(),
                "viewerTimestamps" to emptyMap<String, Long>(),
                "reactions" to emptyMap<String, String>(),
                "discoverable" to false,
                "expiresAtMs" to (now + 24L * 60L * 60L * 1000L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (hasValidPoll) {
                payload["pollQuestion"] = cleanPollQuestion
                payload["pollOptions"] = cleanPollOptions
                payload["pollVotes"] = emptyMap<String, Long>()
            }
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markStatusViewed(
        status: StatusStory,
        viewerName: String,
        myGhostMode: Boolean
    ): Result<Unit> {
        var docPath = "statuses/${status.id}"
        return try {
            val uid = requireUserId()
            // Ghost Mode: do NOT record my view on someone else's status
            if (myGhostMode || status.authorId == uid || uid in status.viewerIds) {
                return Result.success(Unit)
            }
            val ref = db.collection("statuses").document(status.id)
            docPath = ref.path
            val cleanViewerName = viewerName.ifBlank { "Pulse User" }.take(60)
            db.runTransaction { tx ->
                val snap = tx.get(ref)
                val ids = (snap.get("viewerIds") as? List<*>).orEmpty().filterIsInstance<String>()
                val names = (snap.get("viewerNames") as? List<*>).orEmpty().filterIsInstance<String>()
                val rawTimestamps = snap.get("viewerTimestamps") as? Map<*, *>
                val timestamps = mutableMapOf<String, Long>()
                rawTimestamps?.forEach { (k, v) ->
                    if (k is String && v is Number) timestamps[k] = v.toLong()
                }
                if (uid !in ids) {
                    timestamps[uid] = System.currentTimeMillis()
                    tx.update(
                        ref,
                        mapOf(
                            "viewerIds" to (ids + uid).take(200),
                            "viewerNames" to (names + cleanViewerName).take(200),
                            "viewerTimestamps" to timestamps,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleStatusReaction(
        statusId: String,
        emoji: String,
        targetAuthorId: String = "",
        actorProfile: PublicProfile? = null
    ): Result<Unit> {
        var docPath = "statuses/$statusId"
        return try {
            val uid = requireUserId()
            val cleanEmoji = emoji.trim().take(16)
            require(cleanEmoji.isNotEmpty()) { "Reaction cannot be empty" }
            val ref = db.collection("statuses").document(statusId)
            docPath = ref.path
            val addedReaction = db.runTransaction { tx ->
                val snap = tx.get(ref)
                if (!snap.exists()) return@runTransaction false
                val raw = snap.get("reactions") as? Map<*, *>
                val current = mutableMapOf<String, String>()
                raw?.forEach { (k, v) ->
                    if (k is String && v is String && k.isNotBlank() && v.isNotBlank()) {
                        current[k] = v
                    }
                }
                val removing = current[uid] == cleanEmoji
                if (removing) {
                    current.remove(uid)
                } else {
                    if (current.size >= 200 && uid !in current) {
                        return@runTransaction false
                    }
                    current[uid] = cleanEmoji
                }
                tx.update(
                    ref,
                    mapOf(
                        "reactions" to current,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                !removing
            }.await()

            if (addedReaction && actorProfile != null && targetAuthorId.isNotBlank() && targetAuthorId != uid) {
                createActivityNotification(
                    recipientUid = targetAuthorId,
                    actorProfile = actorProfile,
                    type = ActivityNotificationType.STORY_REACTION,
                    targetId = statusId,
                    targetSnippet = cleanEmoji
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun voteOnStatusPoll(
        statusId: String,
        optionIndex: Int
    ): Result<Unit> {
        var docPath = "statuses/$statusId"
        return try {
            val uid = requireUserId()
            require(optionIndex in 0..3) { "Invalid poll option" }
            val ref = db.collection("statuses").document(statusId)
            docPath = ref.path
            db.runTransaction { tx ->
                val snap = tx.get(ref)
                if (!snap.exists()) return@runTransaction
                val options = (snap.get("pollOptions") as? List<*>).orEmpty().filterIsInstance<String>()
                if (options.size < 2 || optionIndex !in options.indices) return@runTransaction
                val rawVotes = snap.get("pollVotes") as? Map<*, *>
                val currentVotes = mutableMapOf<String, Long>()
                rawVotes?.forEach { (k, v) ->
                    if (k is String && v is Number && k.isNotBlank()) {
                        currentVotes[k] = v.toLong()
                    }
                }
                val selected = optionIndex.toLong()
                if (currentVotes[uid] == selected) {
                    currentVotes.remove(uid)
                } else {
                    if (currentVotes.size >= 200 && uid !in currentVotes) {
                        return@runTransaction
                    }
                    currentVotes[uid] = selected
                }
                tx.update(
                    ref,
                    mapOf(
                        "pollVotes" to currentVotes,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteStatus(statusId: String): Result<Unit> {
        var docPath = "statuses/$statusId"
        return try {
            requireUserId()
            db.collection("statuses").document(statusId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun replyToStatus(
        status: StatusStory,
        myProfile: PublicProfile,
        directory: List<PublicProfile>,
        replyText: String
    ): Result<String> {
        return try {
            val uid = requireUserId()
            val cleanReply = replyText.trim()
            require(cleanReply.isNotEmpty()) { "Reply cannot be empty" }
            val authorProfile = directory.firstOrNull { it.userId == status.authorId }
                ?: PublicProfile(
                    userId = status.authorId,
                    displayName = status.authorName,
                    username = status.authorHandle,
                    avatarBase64 = status.authorAvatarBase64
                )

            val chatId = openOrCreateDirectChat(myProfile, authorProfile).getOrThrow()
            val chatSnap = db.collection("chats").document(chatId).get().await()
            val chat = chatSnap.toObject(ChatThread::class.java)?.copy(id = chatId) ?: ChatThread(
                id = chatId,
                participantIds = listOf(uid, status.authorId).distinct().sorted(),
                adminIds = listOf(uid, status.authorId).distinct().sorted()
            )
            val statusLabel = if (status.textStatus) {
                "Status: \"${status.textContent.take(60)}\""
            } else {
                "Photo Status: ${status.caption.ifBlank { "Shared story" }.take(60)}"
            }
            sendMessage(
                chat = chat,
                myProfile = myProfile,
                text = cleanReply,
                statusReplyRef = statusLabel
            ).getOrThrow()
            Result.success(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- WebRTC 1-on-1 Call Signaling ---

    fun observeActiveCalls(userId: String): Flow<List<CallSession>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "calls"
        emitAll(
            db.collection("calls")
                .whereArrayContains("participantIds", uid)
                .limit(60)
                .snapshots()
                .map { snap ->
                    val fallbackNow = System.currentTimeMillis()
                    snap.toObjects(CallSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending {
                            it.createdAt?.toDate()?.time
                                ?: it.updatedAt?.toDate()?.time
                                ?: fallbackNow
                        }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeIceCandidates(userId: String, callId: String): Flow<List<IceCandidateDoc>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "calls/$callId/candidates"
        emitAll(
            db.collection("calls").document(callId).collection("candidates")
                .whereArrayContains("participantIds", uid)
                .limit(120)
                .snapshots()
                .map { snap ->
                    snap.toObjects(IceCandidateDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun createCallOffer(
        callId: String,
        myProfile: PublicProfile,
        callee: PublicProfile,
        callType: String,
        offerSdp: String
    ): Result<Unit> {
        var docPath = "calls/$callId"
        return try {
            val uid = requireUserId()
            require(callee.userId != uid) { "Cannot call yourself" }
            val ref = db.collection("calls").document(callId)
            docPath = ref.path
            val payload = mapOf(
                "callerId" to uid,
                "callerName" to myProfile.displayName.ifBlank { "Pulse User" }.take(80),
                "callerAvatarBase64" to myProfile.avatarBase64,
                "calleeId" to callee.userId,
                "calleeName" to callee.displayName.ifBlank { "Pulse User" }.take(80),
                "calleeAvatarBase64" to callee.avatarBase64,
                "participantIds" to listOf(uid, callee.userId),
                "callType" to if (callType == "video") "video" else "voice",
                "status" to "ringing",
                "offerSdp" to offerSdp.take(24000),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun answerCall(callId: String, answerSdp: String): Result<Unit> {
        var docPath = "calls/$callId"
        return try {
            requireUserId()
            val ref = db.collection("calls").document(callId)
            docPath = ref.path
            val finalStatus = db.runTransaction { tx ->
                val snap = tx.get(ref)
                if (!snap.exists()) return@runTransaction "ended"
                val current = snap.getString("status").orEmpty()
                if (current in setOf("missed", "declined", "ended", "failed")) {
                    return@runTransaction current
                }
                val nextStatus = if (current == "connected") "connected" else "connecting"
                tx.update(
                    ref,
                    mapOf(
                        "answerSdp" to answerSdp.take(24000),
                        "status" to nextStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                nextStatus
            }.await()
            if (finalStatus in setOf("missed", "declined", "ended", "failed")) {
                Result.failure(IllegalStateException("Call already $finalStatus"))
            } else {
                Result.success(Unit)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateCallStatus(callId: String, status: String): Result<String> {
        var docPath = "calls/$callId"
        return try {
            requireUserId()
            val ref = db.collection("calls").document(callId)
            docPath = ref.path
            val terminalStatuses = setOf("missed", "declined", "ended", "failed")
            val authoritativeStatus = db.runTransaction { tx ->
                val snap = tx.get(ref)
                if (!snap.exists()) return@runTransaction status
                val current = snap.getString("status").orEmpty()
                if (current in terminalStatuses) {
                    return@runTransaction current
                }
                if (status in setOf("missed", "declined") && current != "ringing") {
                    return@runTransaction current
                }
                if (status == current || (status == "connecting" && current == "connected")) {
                    return@runTransaction current
                }
                tx.update(
                    ref,
                    mapOf(
                        "status" to status,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                status
            }.await()
            Result.success(authoritativeStatus)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCallRecord(callId: String): Result<Unit> {
        var docPath = "calls/$callId"
        return try {
            requireUserId()
            val ref = db.collection("calls").document(callId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    fun observeCallBackups(userId: String): Flow<List<CallHistoryBackup>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/call_backups"
        emitAll(
            db.collection("users").document(uid)
                .collection("call_backups")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(20)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CallHistoryBackup::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun uploadCallBackup(
        format: String,
        scope: String,
        fileName: String,
        recordCount: Int,
        payload: String
    ): Result<String> {
        val maxInlineBytes = 340_000
        val payloadBytes = payload.toByteArray(Charsets.UTF_8).size
        if (payloadBytes > maxInlineBytes || payload.length > maxInlineBytes) {
            return Result.failure(
                IllegalArgumentException(
                    "Backup exceeds the 340 KB secure cloud snapshot limit (${payloadBytes / 1024} KB). Filter records or save locally instead."
                )
            )
        }
        var docPath = "users/call_backups"
        return try {
            val uid = requireUserId()
            val backupId = newDocId("cback")
            val ref = db.collection("users").document(uid)
                .collection("call_backups").document(backupId)
            docPath = ref.path
            val safeFormat = if (format.equals("json", ignoreCase = true)) "json" else "csv"
            val safeScope = if (scope.equals("filtered", ignoreCase = true)) "filtered" else "all"
            ref.set(
                mapOf(
                    "userId" to uid,
                    "format" to safeFormat,
                    "scope" to safeScope,
                    "fileName" to fileName.take(120).ifBlank { "pulsegram_calls.$safeFormat" },
                    "recordCount" to recordCount.coerceIn(0, 500),
                    "sizeBytes" to payloadBytes,
                    "payload" to payload,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(backupId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCallBackup(backupId: String): Result<Unit> {
        var docPath = "users/call_backups/$backupId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
                .collection("call_backups").document(backupId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun sendIceCandidate(
        callId: String,
        participantIds: List<String>,
        sdpMid: String,
        sdpMLineIndex: Int,
        candidate: String
    ): Result<Unit> {
        var docPath = "calls/$callId/candidates"
        return try {
            val uid = requireUserId()
            val candRef = db.collection("calls").document(callId)
                .collection("candidates").document(newDocId("ice"))
            docPath = candRef.path
            candRef.set(
                mapOf(
                    "participantIds" to participantIds,
                    "senderId" to uid,
                    "sdpMid" to sdpMid.take(64),
                    "sdpMLineIndex" to sdpMLineIndex.coerceIn(0, 32),
                    "candidate" to candidate.take(2048),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun logCallEventInChat(
        callId: String,
        myProfile: PublicProfile,
        peer: PublicProfile,
        callType: String,
        callStatus: String
    ): Result<String> {
        var docPath = "chats"
        return try {
            val uid = requireUserId()
            if (peer.userId.isBlank() || peer.userId == uid) {
                return Result.success("")
            }
            val safeCallId = callId.replace(Regex("[^a-zA-Z0-9_\\-]"), "").take(100)
            if (safeCallId.isBlank()) {
                return Result.success("")
            }
            val safeCallType = if (callType == "video") "video" else "voice"
            val safeCallStatus = when (callStatus) {
                "missed", "declined", "failed", "ended" -> callStatus
                else -> "missed"
            }
            val chatId = openOrCreateDirectChat(myProfile, peer).getOrThrow()
            val chatRef = db.collection("chats").document(chatId)
            val msgId = "callmsg_$safeCallId"
            val msgRef = chatRef.collection("messages").document(msgId)
            docPath = msgRef.path

            val label = when (safeCallStatus) {
                "missed" -> if (safeCallType == "video") "Missed video call" else "Missed voice call"
                "declined" -> if (safeCallType == "video") "Declined video call" else "Declined voice call"
                "failed" -> if (safeCallType == "video") "Failed video call" else "Failed voice call"
                else -> if (safeCallType == "video") "Video call" else "Voice call"
            }
            val senderName = myProfile.displayName.ifBlank { "Pulse User" }.take(80)

            // Atomic server-side transaction prevents both caller and callee from writing
            // duplicate rows or overwriting an already-logged call record.
            db.runTransaction { tx ->
                val existingMsg = tx.get(msgRef)
                if (existingMsg.exists()) {
                    return@runTransaction false
                }
                val chatSnap = tx.get(chatRef)
                val chat = chatSnap.toObject(ChatThread::class.java)?.copy(id = chatId)
                val safeParticipants = (chat?.participantIds.orEmpty() + listOf(uid, peer.userId))
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .sorted()
                    .take(50)

                val encryptedCallText = PulseE2eeCrypto.encryptText(
                    chatId = chatId,
                    plaintext = label,
                    field = PulseE2eeCrypto.FIELD_TEXT,
                    maxEncodedChars = 2000
                )
                val encryptedCallPreview = PulseE2eeCrypto.encryptText(
                    chatId = chatId,
                    plaintext = label,
                    field = PulseE2eeCrypto.FIELD_PREVIEW,
                    maxEncodedChars = 500
                )
                tx.set(
                    msgRef,
                    mapOf(
                        "chatId" to chatId,
                        "senderId" to uid,
                        "senderName" to senderName,
                        "participantIds" to safeParticipants,
                        "text" to encryptedCallText,
                        "status" to "sent",
                        "reactions" to emptyMap<String, String>(),
                        "seenBy" to emptyMap<String, Long>(),
                        "messageType" to "call",
                        "callType" to safeCallType,
                        "callStatus" to safeCallStatus,
                        "callId" to safeCallId,
                        "deleted" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                val currentUnread = chat?.unreadBy.orEmpty()
                val updatedUnread = safeParticipants.associateWith { participantId ->
                    if (participantId == uid) {
                        currentUnread[participantId] ?: 0L
                    } else {
                        (currentUnread[participantId] ?: 0L) + if (safeCallStatus == "missed") 1L else 0L
                    }
                }
                tx.update(
                    chatRef,
                    mapOf(
                        "lastMessage" to encryptedCallPreview,
                        "lastMessageSenderId" to uid,
                        "lastMessageStatus" to "sent",
                        "lastMessageAt" to FieldValue.serverTimestamp(),
                        "unreadBy" to updatedUnread,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                true
            }.await()

            Result.success(msgId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createActivityNotification(
        recipientUid: String,
        actorProfile: PublicProfile,
        type: ActivityNotificationType,
        targetId: String = "",
        targetSnippet: String = ""
    ): Result<Unit> {
        val cleanRecipient = recipientUid.trim()
        if (cleanRecipient.isEmpty()) return Result.success(Unit)
        var docPath = "users/$cleanRecipient/notifications"
        return try {
            val uid = requireUserId()
            if (uid == cleanRecipient) return Result.success(Unit)
            val notificationId = newDocId("ntf")
            val ref = db.collection("users").document(cleanRecipient)
                .collection("notifications").document(notificationId)
            docPath = ref.path

            val payload = mutableMapOf<String, Any>(
                "recipientUid" to cleanRecipient,
                "actorUid" to uid,
                "actorName" to actorProfile.displayName.ifBlank { "Pulse User" }.take(80),
                "type" to type.wireValue,
                "read" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val cleanHandle = actorProfile.username.trim().take(40)
            if (cleanHandle.isNotEmpty()) {
                payload["actorHandle"] = cleanHandle
            }
            val safeAvatar = actorProfile.avatarBase64.takeIf { it.isNotBlank() && it.length <= MediaBudget.MAX_AVATAR_BASE64_CHARS }
            if (safeAvatar != null) {
                payload["actorAvatarBase64"] = safeAvatar
            }
            val cleanTargetId = targetId.trim().take(128)
            if (cleanTargetId.isNotEmpty()) {
                payload["targetId"] = cleanTargetId
            }
            val cleanSnippet = targetSnippet.trim().take(200)
            if (cleanSnippet.isNotEmpty()) {
                payload["targetSnippet"] = cleanSnippet
            }

            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Notification delivery is best-effort and must not fail the primary social action.
            android.util.Log.w("PulseGramRepo", "Best-effort notification write failed at $docPath: ${e.localizedMessage}")
            Result.failure(e)
        }
    }

    suspend fun markNotificationRead(notificationId: String): Result<Unit> {
        val cleanId = notificationId.trim()
        if (cleanId.isEmpty() || cleanId.startsWith(ActivityNotification.DERIVED_PREFIX)) {
            return Result.success(Unit)
        }
        var docPath = "users/me/notifications/$cleanId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
                .collection("notifications").document(cleanId)
            docPath = ref.path
            ref.update(
                mapOf(
                    "read" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markAllNotificationsRead(notificationIds: Collection<String>): Result<Unit> {
        val remoteIds = notificationIds
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith(ActivityNotification.DERIVED_PREFIX) }
            .distinct()
        if (remoteIds.isEmpty()) return Result.success(Unit)
        var docPath = "users/me/notifications"
        return try {
            val uid = requireUserId()
            docPath = "users/$uid/notifications"
            remoteIds.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { id ->
                    val ref = db.collection("users").document(uid)
                        .collection("notifications").document(id)
                    batch.update(
                        ref,
                        mapOf(
                            "read" to true,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteNotification(notificationId: String): Result<Unit> {
        val cleanId = notificationId.trim()
        if (cleanId.isEmpty() || cleanId.startsWith(ActivityNotification.DERIVED_PREFIX)) {
            return Result.success(Unit)
        }
        var docPath = "users/me/notifications/$cleanId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
                .collection("notifications").document(cleanId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    companion object {
        const val MAX_PINNED_CHATS = 3
        const val MAX_CUSTOM_TAGS = 12
        const val MESSAGE_PAGE_SIZE = 30L
        const val POST_PAGE_SIZE = 20L
    }
}
