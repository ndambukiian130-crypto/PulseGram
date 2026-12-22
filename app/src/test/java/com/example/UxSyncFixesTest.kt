package com.example

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.test.core.app.ApplicationProvider
import com.example.data.ChatMessage
import com.example.data.CursorPaginationMerger
import com.example.data.PendingMessage
import com.example.data.reconcilePendingMessages
import com.example.notifications.NotificationSoundPreferences
import com.example.notifications.PulseNotificationHelper
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UxSyncFixesTest {

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        NotificationSoundPreferences.resetAll(app)
        PulseNotificationHelper.isAppInForeground = false
        PulseNotificationHelper.activeForegroundChatId = null
    }

    @After
    fun tearDown() {
        PulseNotificationHelper.isAppInForeground = false
        PulseNotificationHelper.activeForegroundChatId = null
        PulseNotificationHelper.stopRinging()
        NotificationSoundPreferences.resetAll(app)
    }

    @Test
    fun shouldSuppressChatNotificationOnlyWhenActiveChatInForeground() {
        PulseNotificationHelper.isAppInForeground = true
        PulseNotificationHelper.activeForegroundChatId = "chat_room_1"

        assertTrue(PulseNotificationHelper.shouldSuppressChatNotification("chat_room_1"))
        assertFalse(PulseNotificationHelper.shouldSuppressChatNotification("chat_room_2"))
        assertFalse(PulseNotificationHelper.shouldSuppressChatNotification("post_123"))
        assertFalse(PulseNotificationHelper.shouldSuppressChatNotification("social_456"))

        PulseNotificationHelper.isAppInForeground = false
        assertFalse(PulseNotificationHelper.shouldSuppressChatNotification("chat_room_1"))
    }

    @Test
    fun directChatNotificationIncludesRemoteInputReplyActionAndSuppressesWhenActiveInForeground() {
        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNm = shadowOf(nm)

        // When backgrounded, posts notification with inline Reply RemoteInput action
        PulseNotificationHelper.isAppInForeground = false
        PulseNotificationHelper.activeForegroundChatId = "chat_direct_42"
        PulseNotificationHelper.showSystemNotification(
            context = app,
            title = "Alex",
            body = "Are we still on?",
            notificationId = 4201,
            chatId = "chat_direct_42",
            channelId = PulseNotificationHelper.CHANNEL_MESSAGES
        )

        val posted = shadowNm.getNotification(4201)
        assertNotNull("Expected notification to be posted while app is backgrounded", posted)
        val replyAction = posted.actions?.firstOrNull { it.title?.toString() == "Reply" }
        assertNotNull("Expected inline Reply action on direct chat notification", replyAction)
        val compatReplyAction = NotificationCompat.Action.Builder(
            0,
            replyAction?.title,
            replyAction?.actionIntent
        ).build()
        assertNotNull(compatReplyAction)
        val remoteInput = replyAction?.remoteInputs?.firstOrNull {
            it.resultKey == PulseNotificationHelper.KEY_INLINE_REPLY_TEXT
        }
        assertNotNull("Expected RemoteInput with KEY_INLINE_REPLY_TEXT", remoteInput)
        assertTrue(
            "Expected quick-reply choices on inline RemoteInput",
            (remoteInput?.choices?.size ?: 0) >= 3
        )
        assertEquals(
            NotificationCompat.Action.SEMANTIC_ACTION_REPLY,
            replyAction?.semanticAction
        )
        val markReadAction = posted.actions?.firstOrNull { it.title?.toString() == "Mark read" }
        assertNotNull("Expected Mark read action on direct chat notification", markReadAction)
        assertEquals(
            NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ,
            markReadAction?.semanticAction
        )
        assertEquals("pulse_chat_chat_direct_42", posted.group)

        nm.cancel(4201)

        // When foregrounded on the same active chat, notification is suppressed
        PulseNotificationHelper.isAppInForeground = true
        PulseNotificationHelper.activeForegroundChatId = "chat_direct_42"
        PulseNotificationHelper.showSystemNotification(
            context = app,
            title = "Alex",
            body = "Suppressed message",
            notificationId = 4202,
            chatId = "chat_direct_42",
            channelId = PulseNotificationHelper.CHANNEL_MESSAGES
        )
        assertEquals(null, shadowNm.getNotification(4202))
    }

    @Test
    fun incomingCallNotificationUsesCallStyleFullScreenAndIsolatedGroup() {
        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNm = shadowOf(nm)
        val callId = "call_isolated_99"
        val expectedId = callId.hashCode() and 0x7FFFFFFF

        PulseNotificationHelper.showIncomingCallNotification(
            context = app,
            callId = callId,
            callerName = "Sam",
            isVideo = true
        )

        val callNotif = shadowNm.getNotification(expectedId)
        assertNotNull("Expected incoming call notification to be posted", callNotif)
        assertEquals(NotificationCompat.CATEGORY_CALL, callNotif.category)
        assertNotNull("Expected full-screen intent for incoming call", callNotif.fullScreenIntent)
        assertEquals("pulse_call_$callId", callNotif.group)
        assertEquals(
            "android.app.Notification\$CallStyle",
            callNotif.extras.getString(NotificationCompat.EXTRA_TEMPLATE)
        )
        assertNotNull(
            "Expected CallStyle answer PendingIntent in notification extras",
            @Suppress("DEPRECATION")
            callNotif.extras.getParcelable<android.app.PendingIntent>(android.app.Notification.EXTRA_ANSWER_INTENT)
        )
        assertNotNull(
            "Expected CallStyle decline PendingIntent in notification extras",
            @Suppress("DEPRECATION")
            callNotif.extras.getParcelable<android.app.PendingIntent>(android.app.Notification.EXTRA_DECLINE_INTENT)
        )
        assertTrue(
            "Expected video call flag on CallStyle incoming notification",
            callNotif.extras.getBoolean(android.app.Notification.EXTRA_CALL_IS_VIDEO, false)
        )

        val settingsIntent = PulseNotificationHelper.createFullScreenIntentSettingsIntent(app)
        assertNotNull(settingsIntent.action)

        PulseNotificationHelper.dismissCallNotification(app, callId)
    }

    @Test
    fun pendingMessageReconciliationRemovesConfirmedBubbleWithoutLeavingDuplicates() {
        val pendingA = PendingMessage(
            localId = "msg_aaa111222333",
            chatId = "chat_1",
            senderId = "u1",
            senderName = "Alice",
            text = "Hello",
            clientId = "msg_aaa111222333"
        )
        val pendingB = PendingMessage(
            localId = "msg_bbb444555666",
            chatId = "chat_1",
            senderId = "u1",
            senderName = "Alice",
            text = "Still sending",
            clientId = "msg_bbb444555666"
        )
        val confirmed = listOf(
            ChatMessage(
                id = "msg_aaa111222333",
                chatId = "chat_1",
                senderId = "u1",
                text = "Hello"
            )
        )

        val remaining = reconcilePendingMessages(
            pending = listOf(pendingA, pendingB, pendingA),
            confirmedMessages = confirmed
        )
        assertEquals(1, remaining.size)
        assertEquals("msg_bbb444555666", remaining.first().localId)
    }

    @Test
    fun deduplicateCallMessagesCollapsesBackToBackDuplicatesByCallId() {
        val callId = "call_race_77"
        val olderMissed = ChatMessage(
            id = "legacy_1",
            chatId = "chat_1",
            senderId = "u1",
            text = "Missed voice call",
            messageType = "call",
            callType = "voice",
            callStatus = "missed",
            callId = callId
        )
        val authoritativeDeclined = ChatMessage(
            id = "callmsg_$callId",
            chatId = "chat_1",
            senderId = "u2",
            text = "Declined voice call",
            messageType = "call",
            callType = "voice",
            callStatus = "declined",
            callId = callId
        )
        val deduped = CursorPaginationMerger.deduplicateCallMessages(
            listOf(olderMissed, authoritativeDeclined)
        )
        assertEquals(1, deduped.size)
        assertEquals("callmsg_$callId", deduped.first().id)
        assertEquals("declined", deduped.first().callStatus)
    }
}
