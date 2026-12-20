package com.example.data

import com.google.firebase.firestore.DocumentSnapshot

data class CursorPage<T>(
    val items: List<T> = emptyList(),
    val lastCursor: DocumentSnapshot? = null,
    val hasMore: Boolean = false,
    val orderedByCreatedAt: Boolean = true
)

object CursorPaginationMerger {

    fun mergeMessages(
        head: List<ChatMessage>,
        older: List<ChatMessage>
    ): List<ChatMessage> {
        if (older.isEmpty()) {
            return deduplicateCallMessages(head).sortedWith(MESSAGE_CHRONOLOGICAL_COMPARATOR)
        }
        val byId = LinkedHashMap<String, ChatMessage>(older.size + head.size)
        older.forEach { msg ->
            if (msg.id.isNotBlank()) byId[msg.id] = msg
        }
        head.forEach { msg ->
            if (msg.id.isNotBlank()) byId[msg.id] = msg
        }
        return deduplicateCallMessages(byId.values.toList()).sortedWith(MESSAGE_CHRONOLOGICAL_COMPARATOR)
    }

    /**
     * Ensures at most one rendered call-history entry exists per `callId` in `chats/{chatId}/messages`.
     * Non-call messages are always preserved; call messages sharing the same `callId` (or deterministic
     * `callmsg_<callId>` doc ID) collapse to the highest-priority terminal record.
     */
    fun deduplicateCallMessages(messages: List<ChatMessage>): List<ChatMessage> {
        if (messages.size <= 1) return messages
        val byCallKey = LinkedHashMap<String, ChatMessage>(messages.size)
        messages.forEach { msg ->
            val dedupeKey = callDedupeKey(msg)
            if (dedupeKey == null) {
                val msgKey = msg.id.ifBlank { "anon_${System.identityHashCode(msg)}" }
                byCallKey[msgKey] = msg
            } else {
                val existing = byCallKey[dedupeKey]
                if (existing == null || shouldPreferCallMessage(candidate = msg, current = existing)) {
                    byCallKey[dedupeKey] = msg
                }
            }
        }
        return byCallKey.values.toList()
    }

    private fun callDedupeKey(msg: ChatMessage): String? {
        if (msg.messageType != "call") return null
        val explicitCallId = msg.callId.trim().removePrefix("callmsg_")
        if (explicitCallId.isNotEmpty()) return "call:$explicitCallId"
        if (msg.id.startsWith("callmsg_") && msg.id.length > "callmsg_".length) {
            return "call:${msg.id.removePrefix("callmsg_")}"
        }
        return null
    }

    private fun shouldPreferCallMessage(candidate: ChatMessage, current: ChatMessage): Boolean {
        val candRank = terminalCallStatusRank(candidate.callStatus)
        val currRank = terminalCallStatusRank(current.callStatus)
        if (candRank != currRank) return candRank > currRank
        val candDeterministic = candidate.id.startsWith("callmsg_")
        val currDeterministic = current.id.startsWith("callmsg_")
        if (candDeterministic != currDeterministic) return candDeterministic
        val candTime = candidate.updatedAt?.toDate()?.time ?: candidate.createdAt?.toDate()?.time ?: 0L
        val currTime = current.updatedAt?.toDate()?.time ?: current.createdAt?.toDate()?.time ?: 0L
        return candTime >= currTime
    }

    private fun terminalCallStatusRank(status: String): Int = when (status.trim().lowercase()) {
        "ended" -> 4
        "declined" -> 3
        "missed" -> 2
        "failed" -> 1
        else -> 0
    }

    fun preserveEvictedHeadMessages(
        previousHead: List<ChatMessage>,
        currentHead: List<ChatMessage>,
        currentOlder: List<ChatMessage>,
        pageSize: Int
    ): List<ChatMessage> {
        if (currentOlder.isEmpty() || previousHead.isEmpty() || currentHead.size < pageSize) {
            return currentOlder
        }
        val currentHeadIds = currentHead.mapTo(HashSet(currentHead.size)) { it.id }
        val oldestCurrentHeadTime = currentHead.minOfOrNull { messageTimestampMs(it) } ?: Long.MAX_VALUE
        val evicted = previousHead.filter { prev ->
            prev.id.isNotBlank() &&
                prev.id !in currentHeadIds &&
                messageTimestampMs(prev) <= oldestCurrentHeadTime
        }
        if (evicted.isEmpty()) return currentOlder
        val byId = LinkedHashMap<String, ChatMessage>(currentOlder.size + evicted.size)
        currentOlder.forEach { byId[it.id] = it }
        evicted.forEach { byId.putIfAbsent(it.id, it) }
        return byId.values.sortedWith(MESSAGE_CHRONOLOGICAL_COMPARATOR)
    }

    fun mergePosts(
        head: List<FeedPost>,
        older: List<FeedPost>,
        blockedUids: Set<String> = emptySet()
    ): List<FeedPost> {
        val byId = LinkedHashMap<String, FeedPost>(older.size + head.size)
        older.forEach { post ->
            if (post.id.isNotBlank() && post.authorId !in blockedUids) {
                byId[post.id] = post
            }
        }
        head.forEach { post ->
            if (post.id.isNotBlank()) {
                if (post.authorId in blockedUids) {
                    byId.remove(post.id)
                } else {
                    byId[post.id] = post
                }
            }
        }
        return byId.values.sortedWith(POST_REVERSE_CHRONOLOGICAL_COMPARATOR)
    }

    fun preserveEvictedHeadPosts(
        previousHead: List<FeedPost>,
        currentHead: List<FeedPost>,
        currentOlder: List<FeedPost>,
        pageSize: Int
    ): List<FeedPost> {
        if (currentOlder.isEmpty() || previousHead.isEmpty() || currentHead.size < pageSize) {
            return currentOlder
        }
        val currentHeadIds = currentHead.mapTo(HashSet(currentHead.size)) { it.id }
        val oldestCurrentHeadTime = currentHead.minOfOrNull { postTimestampMs(it) } ?: Long.MAX_VALUE
        val evicted = previousHead.filter { prev ->
            prev.id.isNotBlank() &&
                prev.id !in currentHeadIds &&
                postTimestampMs(prev) <= oldestCurrentHeadTime
        }
        if (evicted.isEmpty()) return currentOlder
        val byId = LinkedHashMap<String, FeedPost>(currentOlder.size + evicted.size)
        currentOlder.forEach { byId[it.id] = it }
        evicted.forEach { byId.putIfAbsent(it.id, it) }
        return byId.values.sortedWith(POST_REVERSE_CHRONOLOGICAL_COMPARATOR)
    }

    private fun messageTimestampMs(message: ChatMessage): Long =
        message.createdAt?.toDate()?.time ?: Long.MAX_VALUE

    private fun postTimestampMs(post: FeedPost): Long =
        post.createdAt?.toDate()?.time ?: Long.MAX_VALUE

    private val MESSAGE_CHRONOLOGICAL_COMPARATOR: Comparator<ChatMessage> =
        compareBy({ messageTimestampMs(it) }, { it.id })

    private val POST_REVERSE_CHRONOLOGICAL_COMPARATOR: Comparator<FeedPost> =
        Comparator { a, b ->
            val timeCmp = postTimestampMs(b).compareTo(postTimestampMs(a))
            if (timeCmp != 0) timeCmp else a.id.compareTo(b.id)
        }
}
