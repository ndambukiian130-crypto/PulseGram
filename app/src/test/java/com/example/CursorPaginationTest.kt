package com.example

import com.example.data.ChatMessage
import com.example.data.CursorPaginationMerger
import com.example.data.FeedPost
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Date

class CursorPaginationTest {

    private fun message(
        id: String,
        timeMs: Long,
        text: String = "msg_$id",
        status: String = "sent"
    ) = ChatMessage(
        id = id,
        chatId = "chat_1",
        senderId = "u1",
        text = text,
        status = status,
        createdAt = Timestamp(Date(timeMs))
    )

    private fun post(
        id: String,
        authorId: String,
        timeMs: Long,
        likesCount: Long = 0L
    ) = FeedPost(
        id = id,
        authorId = authorId,
        authorName = "User $authorId",
        authorHandle = "user_$authorId",
        imageBase64 = "img",
        likesCount = likesCount,
        createdAt = Timestamp(Date(timeMs))
    )

    @Test
    fun mergeMessages_ordersChronologicallyAndPrefersLiveHeadUpdates() {
        val olderPage = listOf(
            message("m1", 1000L, text = "first"),
            message("m2", 2000L, text = "second", status = "sent")
        )
        val liveHead = listOf(
            message("m2", 2000L, text = "second", status = "seen"),
            message("m3", 3000L, text = "third")
        )

        val merged = CursorPaginationMerger.mergeMessages(head = liveHead, older = olderPage)

        assertEquals(listOf("m1", "m2", "m3"), merged.map { it.id })
        assertEquals("seen", merged[1].status)
    }

    @Test
    fun preserveEvictedHeadMessages_retainsDisplacedBoundaryMessageWhenOlderPagesLoaded() {
        val prevHead = listOf(
            message("m2", 2000L),
            message("m3", 3000L),
            message("m4", 4000L)
        )
        val newHead = listOf(
            message("m3", 3000L),
            message("m4", 4000L),
            message("m5", 5000L)
        )
        val existingOlder = listOf(message("m1", 1000L))

        val updatedOlder = CursorPaginationMerger.preserveEvictedHeadMessages(
            previousHead = prevHead,
            currentHead = newHead,
            currentOlder = existingOlder,
            pageSize = 3
        )
        val merged = CursorPaginationMerger.mergeMessages(head = newHead, older = updatedOlder)

        assertEquals(listOf("m1", "m2", "m3", "m4", "m5"), merged.map { it.id })
    }

    @Test
    fun mergePosts_ordersNewestFirstDeduplicatesAndFiltersBlockedAuthors() {
        val olderPosts = listOf(
            post("p1", "alice", 1000L, likesCount = 1L),
            post("p2", "blocked_u", 2000L, likesCount = 4L),
            post("p3", "bob", 3000L, likesCount = 2L)
        )
        val liveHead = listOf(
            post("p3", "bob", 3000L, likesCount = 9L),
            post("p4", "carol", 4000L, likesCount = 5L)
        )

        val merged = CursorPaginationMerger.mergePosts(
            head = liveHead,
            older = olderPosts,
            blockedUids = setOf("blocked_u")
        )

        assertEquals(listOf("p4", "p3", "p1"), merged.map { it.id })
        assertEquals(9L, merged[1].likesCount)
    }

    @Test
    fun preserveEvictedHeadPosts_doesNotRetainDeletedPostWhenHeadBelowPageSize() {
        val prevHead = listOf(
            post("p3", "bob", 3000L),
            post("p4", "carol", 4000L)
        )
        val newHead = listOf(
            post("p4", "carol", 4000L)
        )
        val existingOlder = listOf(post("p1", "alice", 1000L))

        val updatedOlder = CursorPaginationMerger.preserveEvictedHeadPosts(
            previousHead = prevHead,
            currentHead = newHead,
            currentOlder = existingOlder,
            pageSize = 3
        )

        assertEquals(listOf("p1"), updatedOlder.map { it.id })
    }
}
