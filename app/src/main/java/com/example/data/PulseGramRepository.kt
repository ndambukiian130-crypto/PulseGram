package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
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

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user profile observation" }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .logFirestoreErrors(uid, OperationType.GET, path)
        )
    }

    fun observeContacts(userId: String): Flow<List<Contact>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/contacts"
        emitAll(
            db.collection("users").document(uid).collection("contacts")
                .snapshots()
                .map { snap ->
                    snap.toObjects(Contact::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.name.lowercase() }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeChats(userId: String): Flow<List<ChatThread>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/chats"
        emitAll(
            db.collection("users").document(uid).collection("chats")
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatThread::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.lastMessageAt ?: it.updatedAt ?: it.createdAt }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeMessages(userId: String, chatId: String): Flow<List<ChatMessage>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/chats/$chatId/messages"
        emitAll(
            db.collection("users").document(uid)
                .collection("chats").document(chatId)
                .collection("messages")
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observePosts(userId: String): Flow<List<FeedPost>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/posts"
        emitAll(
            db.collection("users").document(uid).collection("posts")
                .snapshots()
                .map { snap ->
                    snap.toObjects(FeedPost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeComments(userId: String, postId: String): Flow<List<PostComment>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/posts/$postId/comments"
        emitAll(
            db.collection("users").document(uid)
                .collection("posts").document(postId)
                .collection("comments")
                .snapshots()
                .map { snap ->
                    snap.toObjects(PostComment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeStatuses(userId: String): Flow<List<StatusStory>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/statuses"
        emitAll(
            db.collection("users").document(uid).collection("statuses")
                .snapshots()
                .map { snap ->
                    val now = System.currentTimeMillis()
                    snap.toObjects(StatusStory::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.expiresAtMs == 0L || it.expiresAtMs > now }
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun ensureInitialUserWorkspace(): Result<Unit> {
        var currentPath = "users"
        return try {
            val user = auth.currentUser ?: error("User must be signed in")
            val uid = user.uid
            val userRef = db.collection("users").document(uid)
            currentPath = userRef.path
            val userSnap = userRef.get().await()

            val rawName = user.displayName?.takeIf { it.isNotBlank() } ?: "Pulse Creator"
            val email = user.email?.takeIf { it.isNotBlank() } ?: ""
            val cleanHandle = rawName.lowercase()
                .replace(Regex("[^a-z0-9_]+"), "_")
                .trim('_')
                .ifBlank { "pulse_${uid.take(6).lowercase()}" }
                .take(28)

            if (!userSnap.exists()) {
                val profilePayload = mapOf(
                    "userId" to uid,
                    "displayName" to rawName.take(80),
                    "username" to cleanHandle,
                    "email" to email.take(160),
                    "bio" to "Visual storyteller • Building & sharing moments in real time",
                    "about" to "Available • Open to collaborate",
                    "followersCount" to 384L,
                    "followingCount" to 4L,
                    "darkTheme" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                userRef.set(profilePayload).await()
            }

            // Seed starter social universe if contacts subcollection is empty
            val contactsCol = userRef.collection("contacts")
            currentPath = contactsCol.path
            val existingContacts = contactsCol.limit(1).get().await()
            if (existingContacts.isEmpty) {
                seedSampleWorkspace(uid, rawName, cleanHandle)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, currentPath)
            Result.failure(e)
        }
    }

    private suspend fun seedSampleWorkspace(uid: String, myName: String, myHandle: String) {
        val batch = db.batch()
        val userRef = db.collection("users").document(uid)
        val nowMs = System.currentTimeMillis()
        val expires24h = nowMs + 24L * 60L * 60L * 1000L

        val sampleContacts = listOf(
            mapOf(
                "id" to "maya_lin",
                "name" to "Maya Lin",
                "username" to "maya_captures",
                "bio" to "Street & neon photographer in Tokyo • 35mm & digital",
                "about" to "Chasing neon reflections",
                "avatarKey" to "emerald",
                "following" to true,
                "online" to true,
                "lastSeenText" to "Online"
            ),
            mapOf(
                "id" to "liam_vance",
                "name" to "Liam Vance",
                "username" to "liam_builds",
                "bio" to "Product designer, pour-over ritualist, mechanical keyboards",
                "about" to "Heads down in Figma",
                "avatarKey" to "amber",
                "following" to true,
                "online" to true,
                "lastSeenText" to "Online"
            ),
            mapOf(
                "id" to "elena_roams",
                "name" to "Elena Brooks",
                "username" to "elena_roams",
                "bio" to "Alpine trails & dawn skies across Switzerland",
                "about" to "On the ridge trail",
                "avatarKey" to "coral",
                "following" to true,
                "online" to false,
                "lastSeenText" to "Last seen today at 08:45"
            ),
            mapOf(
                "id" to "noah_kim",
                "name" to "Noah Kim",
                "username" to "noah_sounds",
                "bio" to "Vinyl collector, tube amps, late night synth sessions",
                "about" to "Spinning records",
                "avatarKey" to "violet",
                "following" to true,
                "online" to false,
                "lastSeenText" to "Last seen today at 07:12"
            ),
            mapOf(
                "id" to "sofia_patel",
                "name" to "Sofia Patel",
                "username" to "sofia_studio",
                "bio" to "Creative director & architectural minimalist",
                "about" to "In a shoot until 4pm",
                "avatarKey" to "teal",
                "following" to false,
                "online" to true,
                "lastSeenText" to "Online"
            )
        )

        for (c in sampleContacts) {
            val cid = c["id"] as String
            val payload = mapOf(
                "userId" to uid,
                "name" to c["name"],
                "username" to c["username"],
                "bio" to c["bio"],
                "about" to c["about"],
                "avatarKey" to c["avatarKey"],
                "following" to c["following"],
                "online" to c["online"],
                "lastSeenText" to c["lastSeenText"],
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            batch.set(userRef.collection("contacts").document(cid), payload)
        }

        // Seed 3 active chat threads
        val chatMayaRef = userRef.collection("chats").document("chat_maya_lin")
        batch.set(
            chatMayaRef,
            mapOf(
                "userId" to uid,
                "peerId" to "maya_lin",
                "peerName" to "Maya Lin",
                "peerHandle" to "maya_captures",
                "peerAvatarKey" to "emerald",
                "peerOnline" to true,
                "peerLastSeenText" to "Online",
                "peerTyping" to false,
                "lastMessage" to "Just uploaded the rainy Shibuya gallery! Let me know what you think",
                "lastMessageStatus" to "delivered",
                "lastMessageFromMe" to false,
                "unreadCount" to 2L,
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            chatMayaRef.collection("messages").document("msg_maya_1"),
            mapOf(
                "userId" to uid,
                "chatId" to "chat_maya_lin",
                "senderId" to uid,
                "text" to "Hey Maya! Are you shooting downtown tonight?",
                "status" to "seen",
                "deleted" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            chatMayaRef.collection("messages").document("msg_maya_2"),
            mapOf(
                "userId" to uid,
                "chatId" to "chat_maya_lin",
                "senderId" to "maya_lin",
                "text" to "Yes! The neon reflections after the rain were unreal.",
                "drawableKey" to "tokyo_neon",
                "reaction" to "❤️",
                "status" to "delivered",
                "deleted" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            chatMayaRef.collection("messages").document("msg_maya_3"),
            mapOf(
                "userId" to uid,
                "chatId" to "chat_maya_lin",
                "senderId" to "maya_lin",
                "text" to "Just uploaded the rainy Shibuya gallery! Let me know what you think",
                "replyToId" to "msg_maya_1",
                "replyPreview" to "Hey Maya! Are you shooting downtown tonight?",
                "status" to "delivered",
                "deleted" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )

        val chatLiamRef = userRef.collection("chats").document("chat_liam_vance")
        batch.set(
            chatLiamRef,
            mapOf(
                "userId" to uid,
                "peerId" to "liam_vance",
                "peerName" to "Liam Vance",
                "peerHandle" to "liam_builds",
                "peerAvatarKey" to "amber",
                "peerOnline" to true,
                "peerLastSeenText" to "Online",
                "peerTyping" to false,
                "lastMessage" to "Morning brew & dark mode sprint ready whenever you are!",
                "lastMessageStatus" to "seen",
                "lastMessageFromMe" to true,
                "unreadCount" to 0L,
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            chatLiamRef.collection("messages").document("msg_liam_1"),
            mapOf(
                "userId" to uid,
                "chatId" to "chat_liam_vance",
                "senderId" to "liam_vance",
                "text" to "Did you see the new PulseGram status gradients?",
                "status" to "seen",
                "deleted" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            chatLiamRef.collection("messages").document("msg_liam_2"),
            mapOf(
                "userId" to uid,
                "chatId" to "chat_liam_vance",
                "senderId" to uid,
                "text" to "Morning brew & dark mode sprint ready whenever you are!",
                "status" to "seen",
                "deleted" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )

        val chatElenaRef = userRef.collection("chats").document("chat_elena_roams")
        batch.set(
            chatElenaRef,
            mapOf(
                "userId" to uid,
                "peerId" to "elena_roams",
                "peerName" to "Elena Brooks",
                "peerHandle" to "elena_roams",
                "peerAvatarKey" to "coral",
                "peerOnline" to false,
                "peerLastSeenText" to "Last seen today at 08:45",
                "peerTyping" to false,
                "lastMessage" to "Sunrise from 2,400m — zero filter needed.",
                "lastMessageStatus" to "delivered",
                "lastMessageFromMe" to false,
                "unreadCount" to 1L,
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            chatElenaRef.collection("messages").document("msg_elena_1"),
            mapOf(
                "userId" to uid,
                "chatId" to "chat_elena_roams",
                "senderId" to "elena_roams",
                "text" to "Sunrise from 2,400m — zero filter needed.",
                "drawableKey" to "alpine_dawn",
                "status" to "delivered",
                "deleted" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )

        // Seed 4 Instagram Feed Posts
        val post1Ref = userRef.collection("posts").document("post_tokyo_neon")
        batch.set(
            post1Ref,
            mapOf(
                "userId" to uid,
                "authorId" to "maya_lin",
                "authorName" to "Maya Lin",
                "authorHandle" to "maya_captures",
                "authorAvatarKey" to "emerald",
                "drawableKey" to "tokyo_neon",
                "caption" to "Midnight rain turns every backstreet in Shibuya into liquid emerald and amber.",
                "location" to "Shibuya, Tokyo",
                "likesCount" to 148L,
                "likedByMe" to false,
                "savedByMe" to true,
                "commentsCount" to 2L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            post1Ref.collection("comments").document("c_tokyo_1"),
            mapOf(
                "userId" to uid,
                "postId" to "post_tokyo_neon",
                "authorId" to "liam_vance",
                "authorName" to "Liam Vance",
                "authorHandle" to "liam_builds",
                "text" to "Those wet pavement reflections are razor sharp!",
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            post1Ref.collection("comments").document("c_tokyo_2"),
            mapOf(
                "userId" to uid,
                "postId" to "post_tokyo_neon",
                "authorId" to "elena_roams",
                "authorName" to "Elena Brooks",
                "authorHandle" to "elena_roams",
                "text" to "Need to visit Tokyo next autumn!",
                "createdAt" to FieldValue.serverTimestamp()
            )
        )

        val post2Ref = userRef.collection("posts").document("post_coffee_studio")
        batch.set(
            post2Ref,
            mapOf(
                "userId" to uid,
                "authorId" to "liam_vance",
                "authorName" to "Liam Vance",
                "authorHandle" to "liam_builds",
                "authorAvatarKey" to "amber",
                "drawableKey" to "coffee_studio",
                "caption" to "Slow V60 pour-over before diving into prototype builds. Best hour of the day.",
                "location" to "Studio Loft, Portland",
                "likesCount" to 92L,
                "likedByMe" to true,
                "savedByMe" to false,
                "commentsCount" to 1L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            post2Ref.collection("comments").document("c_coffee_1"),
            mapOf(
                "userId" to uid,
                "postId" to "post_coffee_studio",
                "authorId" to "maya_lin",
                "authorName" to "Maya Lin",
                "authorHandle" to "maya_captures",
                "text" to "That copper kettle and coiled cable combo is elite.",
                "createdAt" to FieldValue.serverTimestamp()
            )
        )

        val post3Ref = userRef.collection("posts").document("post_alpine_dawn")
        batch.set(
            post3Ref,
            mapOf(
                "userId" to uid,
                "authorId" to "elena_roams",
                "authorName" to "Elena Brooks",
                "authorHandle" to "elena_roams",
                "authorAvatarKey" to "coral",
                "drawableKey" to "alpine_dawn",
                "caption" to "First light hitting the glacial basin after a 4am headlamp hike.",
                "location" to "Valais Alps, Switzerland",
                "likesCount" to 219L,
                "likedByMe" to false,
                "savedByMe" to false,
                "commentsCount" to 1L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            post3Ref.collection("comments").document("c_alpine_1"),
            mapOf(
                "userId" to uid,
                "postId" to "post_alpine_dawn",
                "authorId" to "noah_kim",
                "authorName" to "Noah Kim",
                "authorHandle" to "noah_sounds",
                "text" to "Looks like a mirror. Worth the early alarm!",
                "createdAt" to FieldValue.serverTimestamp()
            )
        )

        val post4Ref = userRef.collection("posts").document("post_vinyl_lounge")
        batch.set(
            post4Ref,
            mapOf(
                "userId" to uid,
                "authorId" to "noah_kim",
                "authorName" to "Noah Kim",
                "authorHandle" to "noah_sounds",
                "authorAvatarKey" to "violet",
                "drawableKey" to "vinyl_lounge",
                "caption" to "Warm vacuum tubes + ambient jazz on wax to close out the week.",
                "location" to "Listening Room, Brooklyn",
                "likesCount" to 164L,
                "likedByMe" to false,
                "savedByMe" to true,
                "commentsCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )

        // Seed 4 24h Statuses (WhatsApp + IG Hybrid)
        batch.set(
            userRef.collection("statuses").document("st_maya_1"),
            mapOf(
                "userId" to uid,
                "authorId" to "maya_lin",
                "authorName" to "Maya Lin",
                "authorHandle" to "maya_captures",
                "authorAvatarKey" to "emerald",
                "textStatus" to false,
                "gradientIndex" to 0L,
                "fontStyleIndex" to 0L,
                "drawableKey" to "tokyo_neon",
                "caption" to "Rain check in Shibuya tonight",
                "viewedByMe" to false,
                "viewerNames" to listOf("Liam Vance", "Sofia Patel"),
                "expiresAtMs" to expires24h,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )

        batch.set(
            userRef.collection("statuses").document("st_liam_1"),
            mapOf(
                "userId" to uid,
                "authorId" to "liam_vance",
                "authorName" to "Liam Vance",
                "authorHandle" to "liam_builds",
                "authorAvatarKey" to "amber",
                "textStatus" to true,
                "textContent" to "Shipping real-time Presence, Stories & Feed in one unified app today",
                "gradientIndex" to 1L,
                "fontStyleIndex" to 1L,
                "viewedByMe" to false,
                "viewerNames" to listOf("Maya Lin"),
                "expiresAtMs" to expires24h,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )

        batch.set(
            userRef.collection("statuses").document("st_elena_1"),
            mapOf(
                "userId" to uid,
                "authorId" to "elena_roams",
                "authorName" to "Elena Brooks",
                "authorHandle" to "elena_roams",
                "authorAvatarKey" to "coral",
                "textStatus" to false,
                "gradientIndex" to 2L,
                "fontStyleIndex" to 0L,
                "drawableKey" to "alpine_dawn",
                "caption" to "2,400m elevation coffee break",
                "viewedByMe" to false,
                "viewerNames" to listOf("Noah Kim", "Maya Lin"),
                "expiresAtMs" to expires24h,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )

        batch.set(
            userRef.collection("statuses").document("st_me_1"),
            mapOf(
                "userId" to uid,
                "authorId" to uid,
                "authorName" to myName.take(80),
                "authorHandle" to myHandle,
                "authorAvatarKey" to "teal",
                "textStatus" to true,
                "textContent" to "Just joined PulseGram — drop a message or check the feed!",
                "gradientIndex" to 4L,
                "fontStyleIndex" to 0L,
                "viewedByMe" to true,
                "viewerNames" to listOf("Maya Lin", "Liam Vance", "Elena Brooks"),
                "expiresAtMs" to expires24h,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )

        batch.commit().await()
    }

    suspend fun updateProfile(
        displayName: String,
        username: String,
        bio: String,
        about: String,
        avatarBase64: String?
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val cleanName = displayName.trim().take(80)
            val cleanHandle = username.trim().removePrefix("@").lowercase()
                .replace(Regex("[^a-z0-9_.]"), "_")
                .take(40)
            require(cleanName.isNotEmpty()) { "Display name cannot be empty" }
            require(cleanHandle.length >= 2) { "Username must be at least 2 characters" }
            val ref = db.collection("users").document(uid)
            docPath = ref.path
            val payload = mutableMapOf<String, Any>(
                "displayName" to cleanName,
                "username" to cleanHandle,
                "bio" to bio.trim().take(300),
                "about" to about.trim().take(140),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (avatarBase64 != null) {
                payload["avatarBase64"] = avatarBase64
            }
            ref.update(payload).await()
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
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
            docPath = ref.path
            ref.update(
                mapOf(
                    "darkTheme" to enabled,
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

    suspend fun toggleFollow(contact: Contact, currentFollowingCount: Long): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/contacts/${contact.id}"
        return try {
            val uid = requireUserId()
            val newFollowing = !contact.following
            val delta = if (newFollowing) 1L else -1L
            val nextCount = (currentFollowingCount + delta).coerceAtLeast(0L)
            val userRef = db.collection("users").document(uid)
            val contactRef = userRef.collection("contacts").document(contact.id)
            docPath = contactRef.path

            val batch = db.batch()
            batch.update(
                contactRef,
                mapOf(
                    "following" to newFollowing,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                userRef,
                mapOf(
                    "followingCount" to nextCount,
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

    suspend fun openOrCreateChatWithContact(contact: Contact): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/chats"
        return try {
            val uid = requireUserId()
            val chatId = "chat_${contact.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")}"
            val chatRef = db.collection("users").document(uid).collection("chats").document(chatId)
            docPath = chatRef.path
            val existing = chatRef.get().await()
            if (!existing.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "peerId" to contact.id,
                    "peerName" to contact.name.take(80),
                    "peerHandle" to contact.username.take(40),
                    "peerAvatarKey" to contact.avatarKey.take(64),
                    "peerOnline" to contact.online,
                    "peerLastSeenText" to contact.lastSeenText.take(80),
                    "peerTyping" to false,
                    "lastMessage" to "Say hi to ${contact.name}!",
                    "lastMessageStatus" to "delivered",
                    "lastMessageFromMe" to false,
                    "unreadCount" to 0L,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                chatRef.set(payload).await()
            }
            Result.success(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markChatOpened(chatId: String, currentMessages: List<ChatMessage>): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/chats/$chatId"
        return try {
            val uid = requireUserId()
            val chatRef = db.collection("users").document(uid).collection("chats").document(chatId)
            docPath = chatRef.path
            val batch = db.batch()
            batch.update(
                chatRef,
                mapOf(
                    "unreadCount" to 0L,
                    "lastMessageStatus" to "seen",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            currentMessages
                .filter { it.status != "seen" && it.senderId != uid }
                .forEach { msg ->
                    batch.update(
                        chatRef.collection("messages").document(msg.id),
                        mapOf(
                            "status" to "seen",
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun sendMessage(
        chatId: String,
        text: String,
        imageBase64: String? = null,
        replyToId: String? = null,
        replyPreview: String? = null,
        statusReplyRef: String? = null
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/chats/$chatId/messages"
        return try {
            val uid = requireUserId()
            val trimmed = text.trim().take(2000)
            require(trimmed.isNotEmpty() || !imageBase64.isNullOrBlank()) { "Cannot send empty message" }

            val chatRef = db.collection("users").document(uid).collection("chats").document(chatId)
            val msgId = newDocId("msg")
            val msgRef = chatRef.collection("messages").document(msgId)
            docPath = msgRef.path

            val msgPayload = mapOf(
                "userId" to uid,
                "chatId" to chatId,
                "senderId" to uid,
                "text" to trimmed,
                "imageBase64" to imageBase64?.takeIf { it.isNotBlank() },
                "replyToId" to replyToId?.takeIf { it.isNotBlank() }?.take(128),
                "replyPreview" to replyPreview?.takeIf { it.isNotBlank() }?.take(240),
                "statusReplyRef" to statusReplyRef?.takeIf { it.isNotBlank() }?.take(140),
                "status" to "sent",
                "deleted" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            val preview = when {
                trimmed.isNotEmpty() -> trimmed.take(500)
                else -> "Photo"
            }

            val batch = db.batch()
            batch.set(msgRef, msgPayload)
            batch.update(
                chatRef,
                mapOf(
                    "lastMessage" to preview,
                    "lastMessageStatus" to "sent",
                    "lastMessageFromMe" to true,
                    "unreadCount" to 0L,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "peerTyping" to false,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(msgId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    /**
     * Simulates realistic live peer delivery -> seen receipts, typing indicator, and contextual reply
     * so single-device testing immediately demonstrates real-time messaging responsiveness.
     */
    suspend fun triggerSimulatedPeerLifecycle(
        chatId: String,
        sentMessageId: String,
        peerId: String,
        peerName: String,
        userText: String
    ) {
        try {
            val uid = auth.currentUser?.uid ?: return
            val chatRef = db.collection("users").document(uid).collection("chats").document(chatId)
            val sentMsgRef = chatRef.collection("messages").document(sentMessageId)

            // 1. Delivered receipt after 450ms
            delay(450)
            if (auth.currentUser?.uid != uid) return
            db.batch().apply {
                update(sentMsgRef, mapOf("status" to "delivered", "updatedAt" to FieldValue.serverTimestamp()))
                update(chatRef, mapOf("unreadCount" to 0L, "lastMessageStatus" to "delivered", "updatedAt" to FieldValue.serverTimestamp()))
            }.commit().await()

            // 2. Seen blue double-check + live "typing..." indicator after 700ms
            delay(700)
            if (auth.currentUser?.uid != uid) return
            db.batch().apply {
                update(sentMsgRef, mapOf("status" to "seen", "updatedAt" to FieldValue.serverTimestamp()))
                update(chatRef, mapOf("unreadCount" to 0L, "lastMessageStatus" to "seen", "updatedAt" to FieldValue.serverTimestamp()))
            }.commit().await()

            chatRef.update(
                mapOf(
                    "peerOnline" to true,
                    "peerLastSeenText" to "Online",
                    "peerTyping" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // 3. Peer finishes typing after 1.6s and posts contextual reply
            delay(1600)
            if (auth.currentUser?.uid != uid) return

            val replyText = buildContextualReply(peerName, userText)
            val replyId = newDocId("msg")
            val replyRef = chatRef.collection("messages").document(replyId)

            val batch = db.batch()
            batch.set(
                replyRef,
                mapOf(
                    "userId" to uid,
                    "chatId" to chatId,
                    "senderId" to peerId,
                    "text" to replyText,
                    "status" to "seen",
                    "deleted" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                chatRef,
                mapOf(
                    "lastMessage" to replyText.take(500),
                    "lastMessageStatus" to "seen",
                    "lastMessageFromMe" to false,
                    "unreadCount" to 0L,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "peerTyping" to false,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Non-fatal simulation step; log structured error if still signed in
            if (auth.currentUser != null) {
                handleFirestoreError(e, OperationType.UPDATE, "users/${auth.currentUser?.uid}/chats/$chatId")
            }
        }
    }

    private fun buildContextualReply(peerName: String, userText: String): String {
        val lower = userText.lowercase()
        val firstName = peerName.substringBefore(" ")
        return when {
            lower.contains("photo") || lower.contains("pic") || userText.isBlank() ->
                "Love that shot! The framing looks super clean."
            lower.contains("status") || lower.contains("story") ->
                "Haha glad you caught my story! What are you up to right now?"
            lower.contains("coffee") || lower.contains("meet") || lower.contains("hang") ->
                "I'm down! Let's link up later today — ping me when you head out."
            lower.contains("?") ->
                "Good question — yes, totally on board with that! Let's make it happen."
            else ->
                "Got it! Thanks for the update — $firstName here, always around on PulseGram."
        }
    }

    suspend fun toggleReaction(chatId: String, message: ChatMessage, emoji: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/chats/$chatId/messages/${message.id}"
        return try {
            val uid = requireUserId()
            val msgRef = db.collection("users").document(uid)
                .collection("chats").document(chatId)
                .collection("messages").document(message.id)
            docPath = msgRef.path
            val nextEmoji = if (message.reaction == emoji) "" else emoji
            msgRef.update(
                mapOf(
                    "reaction" to nextEmoji,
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

    suspend fun deleteMessage(chatId: String, messageId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/chats/$chatId/messages/$messageId"
        return try {
            val uid = requireUserId()
            val msgRef = db.collection("users").document(uid)
                .collection("chats").document(chatId)
                .collection("messages").document(messageId)
            docPath = msgRef.path
            msgRef.update(
                mapOf(
                    "deleted" to true,
                    "text" to "This message was unsent",
                    "imageBase64" to "",
                    "drawableKey" to "",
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
        profile: UserProfile,
        caption: String,
        location: String,
        imageBase64: String?,
        drawableKey: String?
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/posts"
        return try {
            val uid = requireUserId()
            require(!imageBase64.isNullOrBlank() || !drawableKey.isNullOrBlank()) {
                "Please select a photo for your post"
            }
            val postId = newDocId("post")
            val postRef = db.collection("users").document(uid).collection("posts").document(postId)
            docPath = postRef.path

            val payload = mapOf(
                "userId" to uid,
                "authorId" to uid,
                "authorName" to profile.displayName.ifBlank { "Pulse Creator" }.take(80),
                "authorHandle" to profile.username.ifBlank { "pulse_user" }.take(40),
                "authorAvatarKey" to "teal",
                "authorAvatarBase64" to profile.avatarBase64.takeIf { it.isNotBlank() },
                "imageBase64" to imageBase64?.takeIf { it.isNotBlank() },
                "drawableKey" to drawableKey?.takeIf { it.isNotBlank() },
                "caption" to caption.trim().take(1000),
                "location" to location.trim().takeIf { it.isNotEmpty() }?.take(100),
                "likesCount" to 0L,
                "likedByMe" to false,
                "savedByMe" to false,
                "commentsCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            postRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleLike(post: FeedPost): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/posts/${post.id}"
        return try {
            val uid = requireUserId()
            val postRef = db.collection("users").document(uid).collection("posts").document(post.id)
            docPath = postRef.path
            val nextLiked = !post.likedByMe
            val nextCount = (post.likesCount + if (nextLiked) 1L else -1L).coerceAtLeast(0L)
            postRef.update(
                mapOf(
                    "likesCount" to nextCount,
                    "likedByMe" to nextLiked,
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

    suspend fun toggleSave(post: FeedPost): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/posts/${post.id}"
        return try {
            val uid = requireUserId()
            val postRef = db.collection("users").document(uid).collection("posts").document(post.id)
            docPath = postRef.path
            postRef.update(
                mapOf(
                    "savedByMe" to !post.savedByMe,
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

    suspend fun addComment(post: FeedPost, profile: UserProfile, text: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/posts/${post.id}/comments"
        return try {
            val uid = requireUserId()
            val cleanText = text.trim().take(500)
            require(cleanText.isNotEmpty()) { "Comment cannot be empty" }
            val postRef = db.collection("users").document(uid).collection("posts").document(post.id)
            val commentId = newDocId("c")
            val commentRef = postRef.collection("comments").document(commentId)
            docPath = commentRef.path

            val batch = db.batch()
            batch.set(
                commentRef,
                mapOf(
                    "userId" to uid,
                    "postId" to post.id,
                    "authorId" to uid,
                    "authorName" to profile.displayName.ifBlank { "Pulse Creator" }.take(80),
                    "authorHandle" to profile.username.ifBlank { "pulse_user" }.take(40),
                    "text" to cleanText,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                postRef,
                mapOf(
                    "commentsCount" to post.commentsCount + 1L,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createStatus(
        profile: UserProfile,
        textStatus: Boolean,
        textContent: String,
        gradientIndex: Int,
        fontStyleIndex: Int,
        imageBase64: String?,
        caption: String
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/statuses"
        return try {
            val uid = requireUserId()
            if (textStatus) {
                require(textContent.trim().isNotEmpty()) { "Status text cannot be empty" }
            } else {
                require(!imageBase64.isNullOrBlank()) { "Please select an image for your photo status" }
            }
            val statusId = newDocId("st")
            val ref = db.collection("users").document(uid).collection("statuses").document(statusId)
            docPath = ref.path
            val expiresAt = System.currentTimeMillis() + 24L * 60L * 60L * 1000L

            val payload = mapOf(
                "userId" to uid,
                "authorId" to uid,
                "authorName" to profile.displayName.ifBlank { "Pulse Creator" }.take(80),
                "authorHandle" to profile.username.ifBlank { "pulse_user" }.take(40),
                "authorAvatarKey" to "teal",
                "textStatus" to textStatus,
                "textContent" to textContent.trim().takeIf { it.isNotEmpty() }?.take(350),
                "gradientIndex" to gradientIndex.toLong().coerceIn(0L, 10L),
                "fontStyleIndex" to fontStyleIndex.toLong().coerceIn(0L, 5L),
                "imageBase64" to imageBase64?.takeIf { it.isNotBlank() },
                "caption" to caption.trim().takeIf { it.isNotEmpty() }?.take(240),
                "viewedByMe" to true,
                "viewerNames" to listOf<String>(),
                "expiresAtMs" to expiresAt,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markStatusViewed(status: StatusStory, viewerName: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/statuses/${status.id}"
        return try {
            val uid = requireUserId()
            if (status.viewedByMe) return Result.success(Unit)
            val ref = db.collection("users").document(uid).collection("statuses").document(status.id)
            docPath = ref.path
            val updatedViewers = if (viewerName.isNotBlank() && !status.viewerNames.contains(viewerName) && status.viewerNames.size < 50) {
                status.viewerNames + viewerName
            } else {
                status.viewerNames
            }
            ref.update(
                mapOf(
                    "viewedByMe" to true,
                    "viewerNames" to updatedViewers,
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

    suspend fun replyToStatus(status: StatusStory, contacts: List<Contact>, replyText: String): Result<String> {
        val targetContact = contacts.firstOrNull { it.id == status.authorId }
            ?: Contact(
                id = status.authorId,
                name = status.authorName,
                username = status.authorHandle,
                avatarKey = status.authorAvatarKey,
                online = true,
                lastSeenText = "Online"
            )
        val chatResult = openOrCreateChatWithContact(targetContact)
        val chatId = chatResult.getOrElse { return Result.failure(it) }
        val statusSummary = if (status.textStatus) {
            "Status: ${status.textContent.take(60)}"
        } else {
            "Photo status${if (status.caption.isNotBlank()) ": ${status.caption.take(40)}" else ""}"
        }
        val msgResult = sendMessage(
            chatId = chatId,
            text = replyText,
            statusReplyRef = statusSummary
        )
        return msgResult.map { chatId }
    }
}
