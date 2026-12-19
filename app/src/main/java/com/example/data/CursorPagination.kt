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
            return head.sortedWith(MESSAGE_CHRONOLOGICAL_COMPARATOR)
        }
        val byId = LinkedHashMap<String, ChatMessage>(older.size + head.size)
        older.forEach { msg ->
            if (msg.id.isNotBlank()) byId[msg.id] = msg
        }
        head.forEach { msg ->
            if (msg.id.isNotBlank()) byId[msg.id] = msg
        }
        return byId.values.sortedWith(MESSAGE_CHRONOLOGICAL_COMPARATOR)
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
