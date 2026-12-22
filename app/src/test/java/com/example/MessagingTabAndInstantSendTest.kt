package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import com.example.data.ChatMessage
import com.example.data.ChatThread
import com.example.data.PendingMessage
import com.example.data.PublicProfile
import com.example.data.VoicePlaybackState
import com.example.data.VoiceRecordingState
import com.example.ui.screens.ChatThreadScreen
import com.example.ui.screens.ChatsTabScreen
import com.example.ui.theme.PulseGramTheme
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Date

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp")
class MessagingTabAndInstantSendTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val me = PublicProfile(userId = "u_me", displayName = "Me", username = "me")
    private val peer = PublicProfile(userId = "u_peer", displayName = "Elena Vance", username = "elena_v", online = true)
    private val chatThread = ChatThread(
        id = "dm_elena",
        groupChat = false,
        participantIds = listOf("u_me", "u_peer"),
        participantNames = mapOf("u_me" to "Me", "u_peer" to "Elena Vance"),
        participantHandles = mapOf("u_me" to "me", "u_peer" to "elena_v"),
        unreadBy = mapOf("u_me" to 1L),
        lastMessage = "Are we still on for coffee?"
    )

    @Test
    fun chatsTab_displaysConversationsListAndOpensChatRoom() {
        var openedChatId: String? = null

        composeRule.setContent {
            PulseGramTheme(darkTheme = true) {
                ChatsTabScreen(
                    myProfile = me,
                    chats = listOf(chatThread),
                    directory = listOf(me, peer),
                    statuses = emptyList(),
                    currentUserId = "u_me",
                    ghostModeEnabled = false,
                    onToggleGhostMode = {},
                    onOpenChat = { openedChatId = it.id },
                    onStartDirectChat = {},
                    onCreateGroupChat = { _, _, _, onDone -> onDone() },
                    onAddStatusClick = {},
                    onOpenAuthorStatuses = {},
                    onRefresh = {}
                )
            }
        }

        composeRule.onNodeWithText("Elena Vance").assertIsDisplayed()
        composeRule.onNodeWithText("Are we still on for coffee?").assertIsDisplayed()
        composeRule.onNodeWithTag("chat_row_dm_elena").performClick()
        assertEquals("dm_elena", openedChatId)
    }

    @Test
    fun chatRoom_sendsMessageInstantlyViaButtonAndImeAction() {
        val sentMessages = mutableListOf<String>()
        var pending by mutableStateOf<List<PendingMessage>>(emptyList())
        val initialMessage = ChatMessage(
            id = "m1",
            chatId = "dm_elena",
            senderId = "u_peer",
            senderName = "Elena Vance",
            text = "Hey there!",
            createdAt = Timestamp(Date(1000L))
        )

        composeRule.setContent {
            PulseGramTheme(darkTheme = true) {
                ChatThreadScreen(
                    chat = chatThread,
                    messages = listOf(initialMessage),
                    pendingMessages = pending,
                    directory = listOf(me, peer),
                    myProfile = me,
                    currentUserId = "u_me",
                    ghostModeEnabled = false,
                    recordingState = VoiceRecordingState(),
                    playbackState = VoicePlaybackState(),
                    onBack = {},
                    onTextChanged = {},
                    onSendMessage = { text, _, _, _ ->
                        sentMessages.add(text)
                        pending = pending + PendingMessage(
                            localId = "local_${sentMessages.size}",
                            chatId = "dm_elena",
                            senderId = "u_me",
                            senderName = "Me",
                            text = text,
                            clientId = "local_${sentMessages.size}"
                        )
                    },
                    onStartVoiceRecording = { _, _ -> },
                    onStopAndSendVoiceNote = { _, _ -> },
                    onCancelVoiceRecording = {},
                    onToggleVoicePlayback = {},
                    onStartCall = { _, _ -> },
                    onToggleReaction = { _, _ -> },
                    onDeleteMessage = {},
                    onAddGroupMembers = { _, onDone -> onDone() },
                    onRemoveGroupMember = {},
                    onRenameGroup = { _, onDone -> onDone() },
                    onLeaveGroup = {},
                    onToast = {}
                )
            }
        }

        // Send first message via button click
        composeRule.onNodeWithTag("chat_message_input").performTextInput("On my way!")
        composeRule.onNodeWithTag("chat_send_button").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("On my way!"), sentMessages)
        composeRule.onNodeWithText("On my way!").assertIsDisplayed()

        // Send second message via keyboard IME Send action
        composeRule.onNodeWithTag("chat_message_input").performTextInput("See you in 5")
        composeRule.onNodeWithTag("chat_message_input").performImeAction()
        composeRule.waitForIdle()
        assertEquals(listOf("On my way!", "See you in 5"), sentMessages)
        composeRule.onNodeWithText("See you in 5").assertIsDisplayed()
    }
}
