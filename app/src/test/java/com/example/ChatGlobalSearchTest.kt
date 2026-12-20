package com.example

import com.example.data.ChatGlobalSearch
import com.example.data.ChatMessage
import com.example.data.ChatTag
import com.example.data.ChatThread
import com.example.data.PublicProfile
import com.example.data.SearchContentFilter
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Date

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ChatGlobalSearchTest {

    private val me = PublicProfile(userId = "uid_me", displayName = "Me", username = "me_handle")
    private val alice = PublicProfile(userId = "uid_alice", displayName = "Alice Rivera", username = "alice_r")
    private val bob = PublicProfile(userId = "uid_bob", displayName = "Bob Chen", username = "bob_dev")
    private val directoryById = mapOf(alice.userId to alice, bob.userId to bob)

    private val dmAlice = ChatThread(
        id = "dm_alice",
        groupChat = false,
        participantIds = listOf("uid_me", "uid_alice"),
        participantNames = mapOf("uid_me" to "Me", "uid_alice" to "Alice Rivera"),
        participantHandles = mapOf("uid_me" to "me_handle", "uid_alice" to "alice_r"),
        unreadBy = mapOf("uid_me" to 2L),
        lastMessage = "Sure, let's deploy tonight!"
    )

    private val grpDesign = ChatThread(
        id = "grp_design",
        groupChat = true,
        groupName = "Product Launch",
        participantIds = listOf("uid_me", "uid_alice", "uid_bob"),
        participantNames = mapOf("uid_me" to "Me", "uid_alice" to "Alice Rivera", "uid_bob" to "Bob Chen"),
        participantHandles = mapOf("uid_me" to "me_handle", "uid_alice" to "alice_r", "uid_bob" to "bob_dev"),
        unreadBy = mapOf("uid_me" to 0L),
        lastMessage = "Uploaded final deck"
    )

    private val cachedMessages = mapOf(
        "dm_alice" to listOf(
            ChatMessage(
                id = "m1",
                chatId = "dm_alice",
                senderId = "uid_alice",
                senderName = "Alice Rivera",
                text = "Here is the quarterly budget report https://pulsegram.app/docs/q4",
                starredBy = mapOf("uid_me" to 1500L),
                createdAt = Timestamp(Date(1000L))
            ),
            ChatMessage(
                id = "m2",
                chatId = "dm_alice",
                senderId = "uid_me",
                senderName = "Me",
                text = "Deleted secret note",
                deleted = true,
                createdAt = Timestamp(Date(2000L))
            ),
            ChatMessage(
                id = "m5_voice",
                chatId = "dm_alice",
                senderId = "uid_alice",
                senderName = "Alice Rivera",
                audioBase64 = "AAAA",
                audioDurationSec = 7L,
                createdAt = Timestamp(Date(5000L))
            ),
            ChatMessage(
                id = "m6_expired",
                chatId = "dm_alice",
                senderId = "uid_alice",
                senderName = "Alice Rivera",
                text = "Expired budget secret https://expired.example.com",
                starredBy = mapOf("uid_me" to 5500L),
                disappearAfterSec = 30L,
                expiresAtMs = 9_000L,
                createdAt = Timestamp(Date(6000L))
            )
        ),
        "grp_design" to listOf(
            ChatMessage(
                id = "m3",
                chatId = "grp_design",
                senderId = "uid_bob",
                senderName = "Bob Chen",
                text = "Check out this release APK",
                fileBase64 = "AQID",
                fileName = "pulsegram-v2.apk",
                messageType = "apk",
                createdAt = Timestamp(Date(3000L))
            ),
            ChatMessage(
                id = "m4",
                chatId = "grp_design",
                senderId = "uid_alice",
                senderName = "Alice Rivera",
                text = "Updated budget figures inside",
                starredBy = mapOf("uid_me" to 4100L),
                createdAt = Timestamp(Date(4000L))
            ),
            ChatMessage(
                id = "m7_photo",
                chatId = "grp_design",
                senderId = "uid_bob",
                senderName = "Bob Chen",
                imageBase64 = "PHOTO_B64",
                createdAt = Timestamp(Date(7000L))
            )
        )
    )

    @Test
    fun searchByKeyword_filtersBothConversationsAndDecryptedMessagesNewestFirst() {
        val result = ChatGlobalSearch.filter(
            query = "budget",
            chats = listOf(dmAlice, grpDesign),
            currentUserId = "uid_me",
            myProfile = me,
            directoryById = directoryById,
            cachedMessagesByChat = cachedMessages,
            nowMs = 10_000L
        )

        assertEquals(2, result.conversations.size)
        assertEquals(listOf("m4", "m1"), result.messages.map { it.message.id })
        assertTrue(result.messages.none { it.message.deleted || it.message.id == "m6_expired" })
    }

    @Test
    fun searchBySenderHandle_filtersConversationsAndMessagesBySenderHandle() {
        val result = ChatGlobalSearch.filter(
            query = "@bob_dev",
            chats = listOf(dmAlice, grpDesign),
            currentUserId = "uid_me",
            myProfile = me,
            directoryById = directoryById,
            cachedMessagesByChat = cachedMessages,
            nowMs = 10_000L
        )

        assertEquals(listOf("grp_design"), result.conversations.map { it.chat.id })
        assertEquals(listOf("m7_photo", "m3"), result.messages.map { it.message.id })
        assertEquals("bob_dev", result.messages.first().senderHandle)
    }

    @Test
    fun searchByAttachmentFileName_matchesFileMessages() {
        val result = ChatGlobalSearch.filter(
            query = "pulsegram-v2",
            chats = listOf(dmAlice, grpDesign),
            currentUserId = "uid_me",
            myProfile = me,
            directoryById = directoryById,
            cachedMessagesByChat = cachedMessages,
            nowMs = 10_000L
        )

        assertEquals(listOf("m3"), result.messages.map { it.message.id })
        assertEquals("pulsegram-v2.apk", result.messages.first().attachmentLabel)
    }

    @Test
    fun contentFilterChips_filterMediaLinksDocumentsAndStarredWithoutKeywordQuery() {
        val media = ChatGlobalSearch.filter(
            query = "",
            chats = listOf(dmAlice, grpDesign),
            currentUserId = "uid_me",
            myProfile = me,
            directoryById = directoryById,
            cachedMessagesByChat = cachedMessages,
            contentFilter = SearchContentFilter.MEDIA,
            nowMs = 10_000L
        )
        assertEquals(listOf("m7_photo", "m5_voice"), media.messages.map { it.message.id })

        val links = ChatGlobalSearch.filter(
            query = "",
            chats = listOf(dmAlice, grpDesign),
            currentUserId = "uid_me",
            myProfile = me,
            directoryById = directoryById,
            cachedMessagesByChat = cachedMessages,
            contentFilter = SearchContentFilter.LINKS,
            nowMs = 10_000L
        )
        assertEquals(listOf("m1"), links.messages.map { it.message.id })
        assertEquals("Link", links.messages.first().attachmentLabel)

        val docs = ChatGlobalSearch.filter(
            query = "",
            chats = listOf(dmAlice, grpDesign),
            currentUserId = "uid_me",
            myProfile = me,
            directoryById = directoryById,
            cachedMessagesByChat = cachedMessages,
            contentFilter = SearchContentFilter.DOCUMENTS,
            nowMs = 10_000L
        )
        assertEquals(listOf("m3"), docs.messages.map { it.message.id })

        val starred = ChatGlobalSearch.filter(
            query = "",
            chats = listOf(dmAlice, grpDesign),
            currentUserId = "uid_me",
            myProfile = me,
            directoryById = directoryById,
            cachedMessagesByChat = cachedMessages,
            contentFilter = SearchContentFilter.STARRED,
            nowMs = 10_000L
        )
        assertEquals(listOf("m4", "m1"), starred.messages.map { it.message.id })
        assertTrue(starred.messages.all { it.isStarred })

        // Combining Starred filter + keyword query
        val starredQuarterly = ChatGlobalSearch.filter(
            query = "quarterly",
            chats = listOf(dmAlice, grpDesign),
            currentUserId = "uid_me",
            myProfile = me,
            directoryById = directoryById,
            cachedMessagesByChat = cachedMessages,
            contentFilter = SearchContentFilter.STARRED,
            nowMs = 10_000L
        )
        assertEquals(listOf("m1"), starredQuarterly.messages.map { it.message.id })
    }

    @Test
    fun unreadAndTagFilters_combineWithSearchQueryAndPinOrder() {
        val tagWork = ChatTag(id = "tag_work", label = "Work", colorIndex = 0)
        val result = ChatGlobalSearch.filter(
            query = "",
            chats = listOf(dmAlice, grpDesign),
            currentUserId = "uid_me",
            myProfile = me,
            directoryById = directoryById,
            cachedMessagesByChat = cachedMessages,
            unreadOnly = true,
            selectedTagId = null,
            chatTagIds = mapOf("grp_design" to listOf("tag_work")),
            tagsById = mapOf("tag_work" to tagWork),
            pinnedChatIds = listOf("grp_design"),
            nowMs = 10_000L
        )

        assertEquals(listOf("dm_alice"), result.conversations.map { it.chat.id })

        val pinnedNoFilter = ChatGlobalSearch.filter(
            query = "",
            chats = listOf(dmAlice, grpDesign),
            currentUserId = "uid_me",
            myProfile = me,
            directoryById = directoryById,
            cachedMessagesByChat = cachedMessages,
            pinnedChatIds = listOf("grp_design"),
            nowMs = 10_000L
        )
        assertEquals(listOf("grp_design", "dm_alice"), pinnedNoFilter.conversations.map { it.chat.id })
    }
}
