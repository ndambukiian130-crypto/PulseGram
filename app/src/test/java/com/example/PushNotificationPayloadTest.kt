package com.example

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import com.example.notifications.BuiltInTone
import com.example.notifications.HttpPushNotificationSender
import com.example.notifications.NotificationSoundPreferences
import com.example.notifications.PulseNotificationHelper
import com.example.notifications.PushNotificationPayload
import com.example.notifications.PushRelayConfig
import com.example.notifications.maskPushToken
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PushNotificationPayloadTest {

    @Test
    fun payloadIncludesAllExpectedFieldsAndDefaultChannel() {
        val payload = PushNotificationPayload(
            recipientToken = "sample_token_1234567890abcdef",
            senderName = "Ian",
            chatId = "chat_abc",
            preview = "Hello from PulseGram"
        )
        val json = payload.toJsonString()
        assertTrue(json.contains("\"recipientToken\":\"sample_token_1234567890abcdef\""))
        assertTrue(json.contains("\"senderName\":\"Ian\""))
        assertTrue(json.contains("\"chatId\":\"chat_abc\""))
        assertTrue(json.contains("\"preview\":\"Hello from PulseGram\""))
        assertTrue(json.contains("\"channel_id\":\"messages\""))
        assertTrue(json.contains("\"channelId\":\"messages\""))
        assertTrue(json.contains("\"type\":\"chat\""))
    }

    @Test
    fun callPayloadUsesCallsChannelAndMetadata() {
        val payload = PushNotificationPayload(
            recipientToken = "sample_token_call",
            senderName = "Ian",
            chatId = "call_99",
            preview = "Incoming video call...",
            channel_id = "calls_video",
            type = "call",
            callType = "video",
            callId = "call_99",
            callerName = "Ian"
        )
        val json = payload.toJsonString()
        assertTrue(json.contains("\"channel_id\":\"calls_video\""))
        assertTrue(json.contains("\"type\":\"call\""))
        assertTrue(json.contains("\"callType\":\"video\""))
        assertTrue(json.contains("\"callId\":\"call_99\""))
        assertTrue(json.contains("\"callerName\":\"Ian\""))
    }

    @Test
    fun relayConfigAndTokenMaskingWorkSafely() {
        assertEquals("https://pulsegram-push.ndambukiian130.workers.dev", PushRelayConfig.PUSH_RELAY_URL)
        assertEquals("X-Relay-Secret", PushRelayConfig.RELAY_SECRET_HEADER)
        assertTrue(PushRelayConfig.RELAY_SECRET.isNotBlank())
        assertEquals("Missing", maskPushToken(""))
        val masked = maskPushToken("fcm_1234567890abcdefghijklmnop")
        assertTrue(masked.startsWith("fcm_1234"))
        assertTrue(masked.endsWith("klmnop"))
        assertFalse(masked.contains("90abcdefg"))
    }

    @Test
    fun blankTokenFailsSafelyWithoutThrowing() = runBlocking {
        val sender = HttpPushNotificationSender()
        val result = sender.sendPush(
            PushNotificationPayload(
                recipientToken = "   ",
                senderName = "Ian",
                chatId = "chat_1",
                preview = "Hi"
            )
        )
        assertTrue(result.isFailure)
    }

    @Test
    fun pendingFcmTokenPersistsAcrossReadsAndClearsCleanly() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        PulseNotificationHelper.savePendingTokenLocal(context, "tok_cold_wakeup_abc123")
        assertEquals("tok_cold_wakeup_abc123", PulseNotificationHelper.readPendingTokenLocal(context))
        PulseNotificationHelper.clearPendingTokenLocal(context)
        assertEquals("", PulseNotificationHelper.readPendingTokenLocal(context))
    }

    @Test
    fun ensureChannelsRegistersAllDistinctHighImportanceChannelsWithCustomSoundsAndAttributes() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        NotificationSoundPreferences.resetAll(context)
        PulseNotificationHelper.ensureChannels(context)
        // Call a second time to verify idempotency without deleting channels
        PulseNotificationHelper.ensureChannels(context)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val expectedChannels = listOf(
                PulseNotificationHelper.CHANNEL_MESSAGES to R.raw.msg_ping,
                PulseNotificationHelper.CHANNEL_SOCIAL to R.raw.social_pop,
                PulseNotificationHelper.CHANNEL_CALLS_VOICE to R.raw.call_voice_ring,
                PulseNotificationHelper.CHANNEL_CALLS_VIDEO to R.raw.call_video_ring
            )
            val distinctSounds = mutableSetOf<String>()

            expectedChannels.forEach { (id, rawResId) ->
                val ch = nm.getNotificationChannel(id)
                assertNotNull("Channel $id should be registered", ch)
                assertEquals("Channel $id must be IMPORTANCE_HIGH", NotificationManager.IMPORTANCE_HIGH, ch.importance)
                assertTrue("Channel $id must enable vibration", ch.shouldVibrate())
                assertNotNull("Channel $id must have a non-null sound URI", ch.sound)
                assertEquals("android.resource://${context.packageName}/$rawResId", ch.sound.toString())
                assertEquals(AudioAttributes.CONTENT_TYPE_SONIFICATION, ch.audioAttributes.contentType)
                distinctSounds.add(ch.sound.toString())
            }

            assertEquals("Each channel must use a distinct sound URI", 4, distinctSounds.size)

            val msgCh = nm.getNotificationChannel(PulseNotificationHelper.CHANNEL_MESSAGES)
            val legacyMsgCh = nm.getNotificationChannel(PulseNotificationHelper.CHANNEL_MESSAGES_LEGACY)
            val socialCh = nm.getNotificationChannel(PulseNotificationHelper.CHANNEL_SOCIAL)
            val voiceCh = nm.getNotificationChannel(PulseNotificationHelper.CHANNEL_CALLS_VOICE)
            val videoCh = nm.getNotificationChannel(PulseNotificationHelper.CHANNEL_CALLS_VIDEO)

            assertEquals(AudioAttributes.USAGE_NOTIFICATION, msgCh.audioAttributes.usage)
            assertEquals(AudioAttributes.USAGE_NOTIFICATION, legacyMsgCh.audioAttributes.usage)
            assertEquals(AudioAttributes.USAGE_NOTIFICATION_EVENT, socialCh.audioAttributes.usage)
            assertEquals(AudioAttributes.USAGE_NOTIFICATION_RINGTONE, voiceCh.audioAttributes.usage)
            assertEquals(AudioAttributes.USAGE_NOTIFICATION_RINGTONE, videoCh.audioAttributes.usage)
            assertEquals(android.app.Notification.VISIBILITY_PUBLIC, voiceCh.lockscreenVisibility)
            assertEquals(android.app.Notification.VISIBILITY_PUBLIC, videoCh.lockscreenVisibility)
        }
    }

    @Test
    fun systemSafeChannelSoundUriUsesFileProviderContentUriForExistingCustomFileAndFallsBackWhenMissing() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        NotificationSoundPreferences.resetAll(context)
        val tmpFile = java.io.File(context.filesDir, "custom_ringtones/calls_voice_test.wav").apply {
            parentFile?.mkdirs()
            writeBytes(ByteArray(64))
        }
        try {
            val sp = context.applicationContext.getSharedPreferences("pulsegram_notification_sounds", Context.MODE_PRIVATE)
            sp.edit()
                .putString("type_calls_voice", "custom_file")
                .putString("uri_calls_voice", android.net.Uri.fromFile(tmpFile).toString())
                .apply()

            val safeUri = PulseNotificationHelper.systemSafeChannelSoundUri(
                context,
                PulseNotificationHelper.CHANNEL_CALLS_VOICE
            )
            assertNotNull(safeUri)
            assertFalse("Channel sound URI must not use file://", safeUri?.scheme == "file")
            assertEquals("Existing custom ringtone should map to a FileProvider content:// URI", "content", safeUri?.scheme)
            assertEquals("${context.packageName}.fileprovider", safeUri?.authority)

            // Deleting the file triggers graceful fallback to built-in android.resource://
            assertTrue(tmpFile.delete())
            val fallbackUri = PulseNotificationHelper.systemSafeChannelSoundUri(
                context,
                PulseNotificationHelper.CHANNEL_CALLS_VOICE
            )
            assertNotNull(fallbackUri)
            assertEquals("android.resource", fallbackUri?.scheme)
        } finally {
            NotificationSoundPreferences.resetAll(context)
            tmpFile.delete()
        }
    }

    @Test
    fun silentChannelPreferenceClearsChannelSoundWithoutCrashing() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        NotificationSoundPreferences.resetAll(context)
        try {
            NotificationSoundPreferences.setBuiltInTone(
                context,
                PulseNotificationHelper.CHANNEL_SOCIAL,
                BuiltInTone.SILENT
            )
            val safeUri = PulseNotificationHelper.systemSafeChannelSoundUri(
                context,
                PulseNotificationHelper.CHANNEL_SOCIAL
            )
            assertEquals(null, safeUri)
            PulseNotificationHelper.ensureChannels(context)
        } finally {
            NotificationSoundPreferences.resetAll(context)
        }
    }

    @Test
    fun directPingBuildsAuthenticatedRequestAndReportsResponse() = runBlocking {
        val sender = HttpPushNotificationSender()
        val result = sender.pingRelay(
            targetToken = "",
            senderName = "PulseGram Diagnostics",
            channelId = "messages"
        )
        println(
            "DIRECT_PING_RESULT: success=${result.success}, httpCode=${result.httpCode}, " +
                "latencyMs=${result.latencyMs}, sentWithSecret=${result.sentWithSecret}, " +
                "error='${result.errorMessage}', preview='${result.responsePreview}'"
        )
        assertTrue("Expected X-Relay-Secret to be sent", result.sentWithSecret)
        assertEquals(PushRelayConfig.PUSH_RELAY_URL, result.endpoint)
    }
}
