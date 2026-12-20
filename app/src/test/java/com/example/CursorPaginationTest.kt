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

    @Test
    fun mergeMessages_deduplicatesDuplicateCallLogRowsWithSameCallId() {
        val olderMissed = ChatMessage(
            id = "legacy_row_1",
            chatId = "chat_1",
            senderId = "alice",
            text = "Missed voice call",
            messageType = "call",
            callType = "voice",
            callStatus = "missed",
            callId = "call_abc",
            createdAt = Timestamp(Date(1000L)),
            updatedAt = Timestamp(Date(1000L))
        )
        val declinedDeterministic = ChatMessage(
            id = "callmsg_call_abc",
            chatId = "chat_1",
            senderId = "bob",
            text = "Declined voice call",
            messageType = "call",
            callType = "voice",
            callStatus = "declined",
            callId = "call_abc",
            createdAt = Timestamp(Date(1050L)),
            updatedAt = Timestamp(Date(1050L))
        )
        val retryDeclined = ChatMessage(
            id = "callmsg_call_def",
            chatId = "chat_1",
            senderId = "bob",
            text = "Declined voice call",
            messageType = "call",
            callType = "voice",
            callStatus = "declined",
            callId = "call_def",
            createdAt = Timestamp(Date(5000L)),
            updatedAt = Timestamp(Date(5000L))
        )

        val merged = CursorPaginationMerger.mergeMessages(
            head = listOf(declinedDeterministic, retryDeclined),
            older = listOf(olderMissed)
        )

        assertEquals(listOf("callmsg_call_abc", "callmsg_call_def"), merged.map { it.id })
        assertEquals("declined", merged[0].callStatus)
        assertEquals("declined", merged[1].callStatus)
    }

    @Test
    fun deduplicateCallMessages_preservesDistinctCallsWhileCollapsingSameCallId() {
        val firstA = ChatMessage(
            id = "callmsg_c1",
            chatId = "chat_1",
            senderId = "alice",
            messageType = "call",
            callType = "voice",
            callStatus = "missed",
            callId = "c1",
            createdAt = Timestamp(Date(1000L))
        )
        val duplicateA = ChatMessage(
            id = "random_c1_dup",
            chatId = "chat_1",
            senderId = "bob",
            messageType = "call",
            callType = "voice",
            callStatus = "missed",
            callId = "c1",
            createdAt = Timestamp(Date(1020L))
        )
        val textMsg = message("m_between", 2000L, text = "Calling again")
        val secondB = ChatMessage(
            id = "callmsg_c2",
            chatId = "chat_1",
            senderId = "bob",
            messageType = "call",
            callType = "video",
            callStatus = "ended",
            callId = "c2",
            createdAt = Timestamp(Date(3000L))
        )

        val result = CursorPaginationMerger.deduplicateCallMessages(
            listOf(firstA, duplicateA, textMsg, secondB)
        )

        assertEquals(listOf("callmsg_c1", "m_between", "callmsg_c2"), result.map { it.id })
    }
}
