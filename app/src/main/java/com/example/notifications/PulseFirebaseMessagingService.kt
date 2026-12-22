package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.MainActivity
import com.example.R
import java.io.File
import com.google.android.gms.tasks.Tasks
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import java.util.concurrent.TimeUnit

object PulseNotificationHelper {
    const val CHANNEL_MESSAGES = "messages"
    const val CHANNEL_MESSAGES_LEGACY = "pulsegram_messages"
    const val CHANNEL_SOCIAL = "social"
    const val CHANNEL_CALLS_VOICE = "calls_voice"
    const val CHANNEL_CALLS_VIDEO = "calls_video"

    const val EXTRA_CHAT_ID = "extra_chat_id"
    const val EXTRA_SENDER_NAME = "extra_sender_name"
    const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    const val EXTRA_CALL_ACTION = "extra_call_action"
    const val EXTRA_CALL_ID = "extra_call_id"
    const val EXTRA_CALL_TYPE = "extra_call_type"
    const val EXTRA_CALLER_NAME = "extra_caller_name"
    const val ACTION_DECLINE_CALL = "com.example.notifications.ACTION_DECLINE_CALL"
    const val ACTION_STOP_RINGING = "com.example.notifications.ACTION_STOP_RINGING"
    const val ACTION_INLINE_REPLY = "com.example.notifications.ACTION_INLINE_REPLY"
    const val ACTION_MARK_READ = "com.example.notifications.ACTION_MARK_READ"
    const val KEY_INLINE_REPLY_TEXT = "key_inline_reply_text"
    private const val FCM_PREFS = "pulsegram_fcm_prefs"
    private const val KEY_PENDING_TOKEN = "pending_fcm_token"

    fun savePendingTokenLocal(context: Context, token: String) {
        val clean = token.trim().take(512)
        if (clean.isEmpty()) return
        context.applicationContext
            .getSharedPreferences(FCM_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PENDING_TOKEN, clean)
            .apply()
    }

    fun readPendingTokenLocal(context: Context): String {
        return context.applicationContext
            .getSharedPreferences(FCM_PREFS, Context.MODE_PRIVATE)
            .getString(KEY_PENDING_TOKEN, "")
            .orEmpty()
            .trim()
    }

    fun clearPendingTokenLocal(context: Context) {
        context.applicationContext
            .getSharedPreferences(FCM_PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_PENDING_TOKEN)
            .apply()
    }

    private val VIBRATION_MESSAGES = longArrayOf(0L, 220L, 120L, 220L)
    private val VIBRATION_SOCIAL = longArrayOf(0L, 150L, 80L, 150L)
    private val VIBRATION_CALL_VOICE = longArrayOf(0L, 1000L, 1000L, 1000L)
    private val VIBRATION_CALL_VIDEO = longArrayOf(0L, 800L, 400L, 800L, 400L, 800L)

    @Volatile
    var activeForegroundChatId: String? = null

    @Volatile
    var isAppInForeground: Boolean = false

    @Volatile
    var activeCallId: String? = null

    fun shouldSuppressChatNotification(chatId: String): Boolean {
        val cleanChatId = chatId.trim()
        if (cleanChatId.isEmpty() || cleanChatId.startsWith("post_") || cleanChatId.startsWith("social_")) {
            return false
        }
        return isAppInForeground && activeForegroundChatId == cleanChatId
    }

    fun cancelChatNotification(context: Context, chatId: String) {
        val cleanChatId = chatId.trim()
        if (cleanChatId.isEmpty()) return
        val notificationId = cleanChatId.hashCode() and 0x7FFFFFFF
        runCatching { NotificationManagerCompat.from(context).cancel(notificationId) }
    }

    private var activeMediaPlayer: MediaPlayer? = null
    private var activeRingtone: Ringtone? = null
    private var activeVibrator: Vibrator? = null

    fun channelSoundUri(context: Context, channelId: String): Uri? {
        val pref = NotificationSoundPreferences.getPreference(context, channelId)
        return NotificationSoundPreferences.resolveSoundUri(context, pref)
    }

    /**
     * Resolves a URI safe for Android's NotificationChannel / SystemUI process.
     * For user-uploaded or recorded internal `file://` audio files, converts them into a
     * FileProvider `content://` URI and grants read permission to SystemUI & system_server
     * so custom ringtones work even when the app is killed/backgrounded.
     */
    fun systemSafeChannelSoundUri(context: Context, channelId: String): Uri? {
        val pref = NotificationSoundPreferences.getPreference(context, channelId)
        val rawUri = NotificationSoundPreferences.resolveSoundUri(context, pref) ?: return null
        if (rawUri.scheme != "file") {
            return rawUri
        }
        val filePath = rawUri.path
        if (!filePath.isNullOrBlank()) {
            val file = File(filePath)
            if (file.exists() && file.isFile) {
                val contentUri = runCatching {
                    FileProvider.getUriForFile(
                        context.applicationContext,
                        "${context.packageName}.fileprovider",
                        file
                    )
                }.getOrNull()
                if (contentUri != null) {
                    runCatching {
                        context.applicationContext.grantUriPermission(
                            "com.android.systemui",
                            contentUri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                        context.applicationContext.grantUriPermission(
                            "android",
                            contentUri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    }
                    return contentUri
                }
            }
        }
        return NotificationSoundPreferences.builtInUri(
            context,
            NotificationSoundPreferences.defaultToneForChannel(channelId)
        )
    }

    @Suppress("DEPRECATION")
    private fun getVibrator(context: Context): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    @Suppress("DEPRECATION")
    private fun triggerVibration(context: Context, pattern: LongArray, repeatIndex: Int = -1) {
        try {
            val vibrator = getVibrator(context.applicationContext) ?: return
            if (!vibrator.hasVibrator()) return
            if (repeatIndex >= 0) {
                activeVibrator = vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createWaveform(pattern, repeatIndex))
            } else {
                vibrator.vibrate(pattern, repeatIndex)
            }
        } catch (e: Exception) {
            Log.w("PulseNotify", "Vibration failed", e)
        }
    }

    fun stopVibration() {
        try {
            activeVibrator?.cancel()
        } catch (_: Exception) {
        }
        activeVibrator = null
    }

    @Synchronized
    fun startRinging(context: Context, isVideo: Boolean) {
        stopRinging()
        try {
            val channelId = if (isVideo) CHANNEL_CALLS_VIDEO else CHANNEL_CALLS_VOICE
            val pref = NotificationSoundPreferences.getPreference(context, channelId)
            if (pref.vibrationEnabled) {
                val pattern = if (isVideo) VIBRATION_CALL_VIDEO else VIBRATION_CALL_VOICE
                triggerVibration(context, pattern, repeatIndex = 0)
            }
            val soundUri = NotificationSoundPreferences.resolveSoundUri(context, pref)
                ?: return // User explicitly muted this call channel's ringtone
            val volume = pref.previewVolume.coerceIn(0f, 1f)
            if (volume <= 0f) return

            val attributes = AudioAttributes.Builder()
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                .build()

            val startedWithMediaPlayer = runCatching {
                val appCtx = context.applicationContext
                val player = MediaPlayer()
                player.setAudioAttributes(attributes)
                if (soundUri.scheme == "android.resource") {
                    val resId = soundUri.lastPathSegment?.toIntOrNull()
                    if (resId != null) {
                        val afd = appCtx.resources.openRawResourceFd(resId)
                        if (afd.length == android.content.res.AssetFileDescriptor.UNKNOWN_LENGTH) {
                            player.setDataSource(afd.fileDescriptor)
                        } else {
                            player.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                        }
                        afd.close()
                    } else {
                        player.setDataSource(appCtx, soundUri)
                    }
                } else {
                    player.setDataSource(appCtx, soundUri)
                }
                player.isLooping = true
                player.setVolume(volume, volume)
                player.setOnErrorListener { failedPlayer, _, _ ->
                    runCatching { failedPlayer.release() }
                    if (activeMediaPlayer === failedPlayer) {
                        activeMediaPlayer = null
                    }
                    startFallbackRingtone(appCtx, attributes, volume, soundUri)
                    true
                }
                player.prepare()
                player.start()
                activeMediaPlayer = player
            }.isSuccess

            if (startedWithMediaPlayer) return
            startFallbackRingtone(context.applicationContext, attributes, volume, soundUri)
        } catch (e: Exception) {
            Log.w("PulseNotify", "Failed to start incoming call ringtone", e)
        }
    }

    @Synchronized
    private fun startFallbackRingtone(
        context: Context,
        attributes: AudioAttributes,
        volume: Float,
        preferredUri: Uri? = null
    ) {
        try {
            val ringtone = preferredUri?.let { RingtoneManager.getRingtone(context, it) }
                ?: RingtoneManager.getRingtone(
                    context,
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                ringtone?.isLooping = true
                ringtone?.volume = volume
            }
            ringtone?.audioAttributes = attributes
            ringtone?.play()
            activeRingtone = ringtone
        } catch (e: Exception) {
            Log.w("PulseNotify", "Fallback ringtone failed", e)
        }
    }

    @Synchronized
    fun stopRinging() {
        stopVibration()
        try {
            activeMediaPlayer?.apply {
                if (isPlaying) stop()
                release()
            }
        } catch (_: Exception) {
            runCatching { activeMediaPlayer?.release() }
        }
        activeMediaPlayer = null
        try {
            activeRingtone?.stop()
        } catch (_: Exception) {
        }
        activeRingtone = null
    }

    private var activeDialingPlayer: MediaPlayer? = null

    @Synchronized
    fun startDialingTone(context: Context) {
        stopDialingTone()
        try {
            val appCtx = context.applicationContext
            val uri = NotificationSoundPreferences.builtInUri(appCtx, BuiltInTone.DUAL_TONE_RING)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            val attributes = AudioAttributes.Builder()
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION_SIGNALLING)
                .build()

            val player = MediaPlayer()
            player.setAudioAttributes(attributes)
            if (uri.scheme == "android.resource") {
                val resId = uri.lastPathSegment?.toIntOrNull()
                if (resId != null) {
                    val afd = appCtx.resources.openRawResourceFd(resId)
                    if (afd.length == android.content.res.AssetFileDescriptor.UNKNOWN_LENGTH) {
                        player.setDataSource(afd.fileDescriptor)
                    } else {
                        player.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                    }
                    afd.close()
                } else {
                    player.setDataSource(appCtx, uri)
                }
            } else {
                player.setDataSource(appCtx, uri)
            }
            player.isLooping = true
            player.setVolume(0.7f, 0.7f)
            player.prepare()
            player.start()
            activeDialingPlayer = player
        } catch (e: Exception) {
            Log.w("PulseNotify", "Failed to start outgoing dialing tone", e)
        }
    }

    @Synchronized
    fun stopDialingTone() {
        try {
            activeDialingPlayer?.apply {
                if (isPlaying) stop()
                release()
            }
        } catch (_: Exception) {
        }
        activeDialingPlayer = null
    }

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return

            val msgPref = NotificationSoundPreferences.getPreference(context, CHANNEL_MESSAGES)
            val msgSoundUri = systemSafeChannelSoundUri(context, CHANNEL_MESSAGES)
            val msgVibrate = msgPref.vibrationEnabled

            val socialPref = NotificationSoundPreferences.getPreference(context, CHANNEL_SOCIAL)
            val socialSoundUri = systemSafeChannelSoundUri(context, CHANNEL_SOCIAL)
            val socialVibrate = socialPref.vibrationEnabled

            val voicePref = NotificationSoundPreferences.getPreference(context, CHANNEL_CALLS_VOICE)
            val voiceSoundUri = systemSafeChannelSoundUri(context, CHANNEL_CALLS_VOICE)
            val voiceVibrate = voicePref.vibrationEnabled

            val videoPref = NotificationSoundPreferences.getPreference(context, CHANNEL_CALLS_VIDEO)
            val videoSoundUri = systemSafeChannelSoundUri(context, CHANNEL_CALLS_VIDEO)
            val videoVibrate = videoPref.vibrationEnabled

            val msgAudioAttrs = AudioAttributes.Builder()
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .build()

            val socialAudioAttrs = AudioAttributes.Builder()
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                .build()

            val callAudioAttrs = AudioAttributes.Builder()
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                .build()

            // 1. Messages channel (distinct crisp two-note ping)
            val channelMessages = NotificationChannel(
                CHANNEL_MESSAGES,
                "Messages",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Incoming chat messages and direct replies"
                enableVibration(msgVibrate)
                if (msgVibrate) vibrationPattern = VIBRATION_MESSAGES
                if (msgSoundUri != null) setSound(msgSoundUri, msgAudioAttrs) else setSound(null, null)
                enableLights(true)
                setShowBadge(true)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
            }
            manager.createNotificationChannel(channelMessages)

            // Legacy alias for backwards compatibility
            val legacyMessages = NotificationChannel(
                CHANNEL_MESSAGES_LEGACY,
                "Messages (Legacy)",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Incoming chat messages"
                enableVibration(msgVibrate)
                if (msgVibrate) vibrationPattern = VIBRATION_MESSAGES
                if (msgSoundUri != null) setSound(msgSoundUri, msgAudioAttrs) else setSound(null, null)
                setShowBadge(true)
            }
            manager.createNotificationChannel(legacyMessages)

            // 2. Social channel (softer warm pop alert for likes, comments, and replies)
            val channelSocial = NotificationChannel(
                CHANNEL_SOCIAL,
                "Social & Activity",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Likes, comments, and replies on your feed posts"
                enableVibration(socialVibrate)
                if (socialVibrate) vibrationPattern = VIBRATION_SOCIAL
                if (socialSoundUri != null) setSound(socialSoundUri, socialAudioAttrs) else setSound(null, null)
                enableLights(true)
                setShowBadge(true)
            }
            manager.createNotificationChannel(channelSocial)

            // 3. Voice Calls channel (continuous dual-tone ring, full-screen intent)
            val channelCallsVoice = NotificationChannel(
                CHANNEL_CALLS_VOICE,
                "Voice Calls",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Incoming voice calls with continuous ringing and full-screen alert"
                enableVibration(voiceVibrate)
                if (voiceVibrate) vibrationPattern = VIBRATION_CALL_VOICE
                if (voiceSoundUri != null) setSound(voiceSoundUri, callAudioAttrs) else setSound(null, null)
                enableLights(true)
                setShowBadge(true)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(channelCallsVoice)

            // 4. Video Calls channel (distinct ascending chime ringtone, full-screen intent)
            val channelCallsVideo = NotificationChannel(
                CHANNEL_CALLS_VIDEO,
                "Video Calls",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Incoming video calls with distinct ringtone and full-screen alert"
                enableVibration(videoVibrate)
                if (videoVibrate) vibrationPattern = VIBRATION_CALL_VIDEO
                if (videoSoundUri != null) setSound(videoSoundUri, callAudioAttrs) else setSound(null, null)
                enableLights(true)
                setShowBadge(true)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(channelCallsVideo)
        }
    }

    fun extractChatIdFromIntent(intent: Intent?): String? {
        if (intent == null) return null
        return intent.getStringExtra(EXTRA_CHAT_ID)?.takeIf { it.isNotBlank() }
            ?: intent.getStringExtra("chatId")?.takeIf { it.isNotBlank() }
            ?: intent.getStringExtra("chat_id")?.takeIf { it.isNotBlank() }
    }

    data class IncomingCallIntentData(
        val action: String, // "incoming" or "answer"
        val callId: String,
        val callType: String, // "voice" or "video"
        val callerName: String
    )

    fun extractCallIntentData(intent: Intent?): IncomingCallIntentData? {
        if (intent == null) return null
        val callId = intent.getStringExtra(EXTRA_CALL_ID)?.takeIf { it.isNotBlank() }
            ?: intent.getStringExtra("callId")?.takeIf { it.isNotBlank() }
            ?: intent.getStringExtra("call_id")?.takeIf { it.isNotBlank() }
            ?: return null
        val action = intent.getStringExtra(EXTRA_CALL_ACTION)?.takeIf { it.isNotBlank() } ?: "incoming"
        val callType = intent.getStringExtra(EXTRA_CALL_TYPE)?.takeIf { it.isNotBlank() }
            ?: intent.getStringExtra("callType")?.takeIf { it.isNotBlank() }
            ?: "voice"
        val callerName = intent.getStringExtra(EXTRA_CALLER_NAME)?.takeIf { it.isNotBlank() }
            ?: intent.getStringExtra("callerName")?.takeIf { it.isNotBlank() }
            ?: "PulseGram Caller"
        return IncomingCallIntentData(action = action, callId = callId, callType = callType, callerName = callerName)
    }

    fun showSystemNotification(
        context: Context,
        title: String,
        body: String,
        notificationId: Int,
        chatId: String = "",
        channelId: String = CHANNEL_MESSAGES
    ) {
        ensureChannels(context)
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            Log.w("PulseNotify", "Notifications are disabled at system level; skipping alert.")
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val resolvedChannel = when (channelId.trim().lowercase()) {
            CHANNEL_SOCIAL -> CHANNEL_SOCIAL
            CHANNEL_CALLS_VOICE -> CHANNEL_CALLS_VOICE
            CHANNEL_CALLS_VIDEO -> CHANNEL_CALLS_VIDEO
            else -> CHANNEL_MESSAGES
        }

        val cleanChatId = chatId.trim()
        val isDirectChatNotification = resolvedChannel == CHANNEL_MESSAGES &&
            cleanChatId.isNotEmpty() &&
            !cleanChatId.startsWith("post_") &&
            !cleanChatId.startsWith("social_")
        if (isDirectChatNotification && shouldSuppressChatNotification(cleanChatId)) {
            return
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (cleanChatId.isNotEmpty() && !cleanChatId.startsWith("post_") && !cleanChatId.startsWith("social_")) {
                putExtra(EXTRA_CHAT_ID, cleanChatId)
            }
            putExtra(EXTRA_SENDER_NAME, title.take(80))
        }
        val requestCode = if (cleanChatId.isNotEmpty()) {
            cleanChatId.hashCode() and 0x7FFFFFFF
        } else {
            notificationId
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pref = NotificationSoundPreferences.getPreference(context, resolvedChannel)
        val rawSoundUri = NotificationSoundPreferences.resolveSoundUri(context, pref)
        val systemReadableUri = systemSafeChannelSoundUri(context, resolvedChannel)
        val vibration = if (!pref.vibrationEnabled) longArrayOf(0L)
        else if (resolvedChannel == CHANNEL_SOCIAL) VIBRATION_SOCIAL
        else VIBRATION_MESSAGES
        val audioUsage = when (resolvedChannel) {
            CHANNEL_SOCIAL -> AudioAttributes.USAGE_NOTIFICATION_EVENT
            CHANNEL_CALLS_VOICE, CHANNEL_CALLS_VIDEO -> AudioAttributes.USAGE_NOTIFICATION_RINGTONE
            else -> AudioAttributes.USAGE_NOTIFICATION
        }
        val streamType = when (resolvedChannel) {
            CHANNEL_CALLS_VOICE, CHANNEL_CALLS_VIDEO -> AudioManager.STREAM_RING
            else -> AudioManager.STREAM_NOTIFICATION
        }

        val displayTitle = title.ifBlank { "PulseGram" }
        val displayBody = body.ifBlank { "New message" }

        val builder = NotificationCompat.Builder(context, resolvedChannel)
            .setSmallIcon(R.drawable.ic_stat_pulsegram)
            .setColor(ContextCompat.getColor(context, R.color.pulse_notification_accent))
            .setContentTitle(displayTitle)
            .setContentText(displayBody)
            .setCategory(if (resolvedChannel == CHANNEL_SOCIAL) NotificationCompat.CATEGORY_EVENT else NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setDefaults(NotificationCompat.DEFAULT_LIGHTS)
            .apply {
                if (systemReadableUri != null) setSound(systemReadableUri, streamType) else setSilent(true)
            }
            .setVibrate(vibration)
            .setAutoCancel(true)
            .setGroup(if (isDirectChatNotification) "pulse_chat_$cleanChatId" else "pulse_social")
            .setContentIntent(pendingIntent)

        if (isDirectChatNotification) {
            val mePerson = Person.Builder().setName("You").build()
            val senderPerson = Person.Builder().setName(displayTitle).build()
            val messagingStyle = NotificationCompat.MessagingStyle(mePerson)
                .addMessage(displayBody, System.currentTimeMillis(), senderPerson)
            builder.setStyle(messagingStyle)

            val replyIntent = Intent(context, NotificationReplyReceiver::class.java).apply {
                action = ACTION_INLINE_REPLY
                putExtra(EXTRA_CHAT_ID, cleanChatId)
                putExtra(EXTRA_SENDER_NAME, displayTitle.take(80))
                putExtra(EXTRA_NOTIFICATION_ID, notificationId)
            }
            val replyFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val replyPendingIntent = PendingIntent.getBroadcast(
                context,
                (cleanChatId + "_reply").hashCode() and 0x7FFFFFFF,
                replyIntent,
                replyFlags
            )
            val remoteInput = RemoteInput.Builder(KEY_INLINE_REPLY_TEXT)
                .setLabel("Reply to ${displayTitle.take(28)}...")
                .setChoices(arrayOf("On my way 👍", "Sounds good!", "Ok", "Call you soon"))
                .build()
            val replyAction = NotificationCompat.Action.Builder(
                android.R.drawable.ic_menu_send,
                "Reply",
                replyPendingIntent
            )
                .addRemoteInput(remoteInput)
                .setAllowGeneratedReplies(true)
                .setShowsUserInterface(false)
                .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
                .build()
            builder.addAction(replyAction)

            val markReadIntent = Intent(context, NotificationReplyReceiver::class.java).apply {
                action = ACTION_MARK_READ
                putExtra(EXTRA_CHAT_ID, cleanChatId)
                putExtra(EXTRA_SENDER_NAME, displayTitle.take(80))
                putExtra(EXTRA_NOTIFICATION_ID, notificationId)
            }
            val markReadPendingIntent = PendingIntent.getBroadcast(
                context,
                (cleanChatId + "_mark_read").hashCode() and 0x7FFFFFFF,
                markReadIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val markReadAction = NotificationCompat.Action.Builder(
                android.R.drawable.ic_menu_view,
                "Mark read",
                markReadPendingIntent
            )
                .setShowsUserInterface(false)
                .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ)
                .build()
            builder.addAction(markReadAction)
        } else {
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(displayBody))
        }

        val notification = builder.build()

        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
            playNotificationSound(context, rawSoundUri, pref.previewVolume, audioUsage)
            if (pref.vibrationEnabled) {
                triggerVibration(context, vibration, repeatIndex = -1)
            }
        } catch (se: SecurityException) {
            Log.w("PulseNotify", "POST_NOTIFICATIONS permission not granted", se)
        }
    }

    fun playChannelAlert(context: Context, channelId: String, vibrate: Boolean = true) {
        val resolvedChannel = when (channelId.trim().lowercase()) {
            CHANNEL_SOCIAL -> CHANNEL_SOCIAL
            CHANNEL_CALLS_VOICE -> CHANNEL_CALLS_VOICE
            CHANNEL_CALLS_VIDEO -> CHANNEL_CALLS_VIDEO
            else -> CHANNEL_MESSAGES
        }
        val pref = NotificationSoundPreferences.getPreference(context, resolvedChannel)
        val soundUri = NotificationSoundPreferences.resolveSoundUri(context, pref)
        val audioUsage = when (resolvedChannel) {
            CHANNEL_SOCIAL -> AudioAttributes.USAGE_NOTIFICATION_EVENT
            CHANNEL_CALLS_VOICE, CHANNEL_CALLS_VIDEO -> AudioAttributes.USAGE_NOTIFICATION_RINGTONE
            else -> AudioAttributes.USAGE_NOTIFICATION
        }
        playNotificationSound(context, soundUri, pref.previewVolume, audioUsage)
        if (vibrate && pref.vibrationEnabled) {
            val pattern = when (resolvedChannel) {
                CHANNEL_SOCIAL -> VIBRATION_SOCIAL
                CHANNEL_CALLS_VOICE -> VIBRATION_CALL_VOICE
                CHANNEL_CALLS_VIDEO -> VIBRATION_CALL_VIDEO
                else -> VIBRATION_MESSAGES
            }
            triggerVibration(context, pattern, repeatIndex = -1)
        }
    }

    fun playNotificationSound(
        context: Context,
        soundUri: Uri?,
        volume: Float,
        audioUsage: Int = AudioAttributes.USAGE_NOTIFICATION
    ) {
        if (soundUri == null || volume <= 0f) return
        try {
            val appCtx = context.applicationContext
            val attributes = AudioAttributes.Builder()
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .setUsage(audioUsage)
                .build()

            val player = MediaPlayer()
            player.setAudioAttributes(attributes)
            if (soundUri.scheme == "android.resource") {
                val resId = soundUri.lastPathSegment?.toIntOrNull()
                if (resId != null) {
                    val afd = appCtx.resources.openRawResourceFd(resId)
                    if (afd.length == android.content.res.AssetFileDescriptor.UNKNOWN_LENGTH) {
                        player.setDataSource(afd.fileDescriptor)
                    } else {
                        player.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                    }
                    afd.close()
                } else {
                    player.setDataSource(appCtx, soundUri)
                }
            } else {
                player.setDataSource(appCtx, soundUri)
            }
            player.setVolume(volume, volume)
            player.prepare()
            player.start()
            player.setOnCompletionListener {
                runCatching { it.release() }
            }
        } catch (e: Exception) {
            Log.w("PulseNotify", "Explicit notification sound playback failed, falling back to Ringtone", e)
            runCatching {
                val ringtone = RingtoneManager.getRingtone(context.applicationContext, soundUri)
                ringtone?.audioAttributes = AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .setUsage(audioUsage)
                    .build()
                ringtone?.play()
            }
        }
    }

    fun showIncomingCallNotification(
        context: Context,
        callId: String,
        callerName: String,
        isVideo: Boolean
    ) {
        val cleanCallId = callId.trim()
        if (cleanCallId.isEmpty()) return
        ensureChannels(context)
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            Log.w("PulseNotify", "Notifications disabled at system level; skipping incoming call alert.")
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        activeCallId = cleanCallId
        startRinging(context, isVideo)

        val channelId = if (isVideo) CHANNEL_CALLS_VIDEO else CHANNEL_CALLS_VOICE
        val notificationId = cleanCallId.hashCode() and 0x7FFFFFFF
        val callTypeStr = if (isVideo) "video" else "voice"

        // 1. Full-screen intent for locked screen / heads-up banner
        val fullScreenIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_NO_USER_ACTION
            putExtra(EXTRA_CALL_ACTION, "incoming")
            putExtra(EXTRA_CALL_ID, cleanCallId)
            putExtra(EXTRA_CALL_TYPE, callTypeStr)
            putExtra(EXTRA_CALLER_NAME, callerName)
        }
        val fullScreenPending = PendingIntent.getActivity(
            context,
            notificationId,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // 2. Answer intent (opens call directly)
        val answerIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_CALL_ACTION, "answer")
            putExtra(EXTRA_CALL_ID, cleanCallId)
            putExtra(EXTRA_CALL_TYPE, callTypeStr)
            putExtra(EXTRA_CALLER_NAME, callerName)
        }
        val answerPending = PendingIntent.getActivity(
            context,
            (cleanCallId + "_answer").hashCode() and 0x7FFFFFFF,
            answerIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // 3. Decline intent (BroadcastReceiver updates Firestore & stops ringing)
        val declineIntent = Intent(context, CallActionReceiver::class.java).apply {
            action = ACTION_DECLINE_CALL
            putExtra(EXTRA_CALL_ID, cleanCallId)
        }
        val declinePending = PendingIntent.getBroadcast(
            context,
            (cleanCallId + "_decline").hashCode() and 0x7FFFFFFF,
            declineIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (isVideo) "Incoming Video Call" else "Incoming Voice Call"
        val body = "$callerName is calling you on PulseGram..."
        val pref = NotificationSoundPreferences.getPreference(context, channelId)
        val systemReadableSoundUri = systemSafeChannelSoundUri(context, channelId)
        val callVibration = if (!pref.vibrationEnabled) longArrayOf(0L)
        else if (isVideo) VIBRATION_CALL_VIDEO
        else VIBRATION_CALL_VOICE

        val deleteIntent = Intent(context, CallActionReceiver::class.java).apply {
            action = ACTION_STOP_RINGING
            putExtra(EXTRA_CALL_ID, cleanCallId)
        }
        val deletePending = PendingIntent.getBroadcast(
            context,
            (cleanCallId + "_dismiss").hashCode() and 0x7FFFFFFF,
            deleteIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val callerPerson = Person.Builder()
            .setName(callerName.ifBlank { "PulseGram Caller" })
            .setImportant(true)
            .build()

        val callStyle = NotificationCompat.CallStyle
            .forIncomingCall(callerPerson, declinePending, answerPending)
            .setIsVideo(isVideo)

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_pulsegram)
            .setColor(ContextCompat.getColor(context, R.color.pulse_notification_accent))
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(callStyle)
            .addPerson(callerPerson)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setDefaults(NotificationCompat.DEFAULT_LIGHTS)
            .setOngoing(true)
            .setAutoCancel(true)
            .setTimeoutAfter(60_000L)
            .apply {
                if (systemReadableSoundUri != null) {
                    setSound(systemReadableSoundUri, AudioManager.STREAM_RING)
                } else {
                    setSilent(true)
                }
            }
            .setVibrate(callVibration)
            .setGroup("pulse_call_$cleanCallId")
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_ALL)
            .setSortKey("0")
            .setFullScreenIntent(fullScreenPending, true)
            .setContentIntent(fullScreenPending)
            .setDeleteIntent(deletePending)

        try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        } catch (se: SecurityException) {
            Log.w("PulseNotify", "Failed to post incoming call notification", se)
        }
    }

    fun canUseFullScreenCallPopup(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            NotificationManagerCompat.from(context).canUseFullScreenIntent()
        } else {
            true
        }
    }

    fun createFullScreenIntentSettingsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }

    fun dismissCallNotification(context: Context, callId: String) {
        val cleanCallId = callId.trim()
        stopRinging()
        if (cleanCallId.isNotEmpty()) {
            val notificationId = cleanCallId.hashCode() and 0x7FFFFFFF
            try {
                NotificationManagerCompat.from(context).cancel(notificationId)
            } catch (_: Exception) {
            }
        }
        if (activeCallId == cleanCallId) {
            activeCallId = null
        }
    }
}

class PulseFirebaseMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        val cleanToken = token.trim().take(512)
        if (cleanToken.isEmpty()) return
        // Always persist locally so cold background wakeups before Auth hydrates never drop a token.
        PulseNotificationHelper.savePendingTokenLocal(applicationContext, cleanToken)
        val uid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull() ?: return
        try {
            val dbId = applicationContext.getString(R.string.firestore_database_id)
            val db = FirebaseFirestore.getInstance(dbId)
            val pushTask = db.collection("push_tokens")
                .document(uid)
                .set(
                    mapOf(
                        "userId" to uid,
                        "fcmToken" to cleanToken,
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                )
            val userTask = db.collection("users")
                .document(uid)
                .update(
                    mapOf(
                        "fcmToken" to cleanToken,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            // Wait briefly on this FCM worker thread so Android doesn't kill the process mid-write.
            runCatching { Tasks.await(pushTask, 5, TimeUnit.SECONDS) }
                .onFailure { Log.w("PulseFCM", "Failed to save refreshed push token", it) }
            runCatching { Tasks.await(userTask, 5, TimeUnit.SECONDS) }
                .onSuccess { PulseNotificationHelper.clearPendingTokenLocal(applicationContext) }
                .onFailure { Log.w("PulseFCM", "Failed to save refreshed FCM token on user profile", it) }
        } catch (e: Exception) {
            Log.w("PulseFCM", "Failed to save refreshed FCM token", e)
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        // Respect Ghost Mode: never write typing, delivered, seen, or presence state from FCM handlers.
        val wakeLock = runCatching {
            val pm = applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
            pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PulseGram:FcmDispatch")?.apply {
                setReferenceCounted(false)
                acquire(10_000L)
            }
        }.getOrNull()

        try {
            PulseNotificationHelper.ensureChannels(applicationContext)
            val data = message.data
            val type = data["type"]?.trim().orEmpty()
            val callId = data["callId"]?.trim() ?: data["call_id"]?.trim().orEmpty()
            val callStatus = data["status"]?.trim()?.lowercase().orEmpty()

            // 0. Remote call cancellation stops ringing and dismisses notification immediately
            if (type == "call_cancel" || (callId.isNotEmpty() && callStatus in setOf("cancelled", "canceled", "declined", "ended", "missed"))) {
                PulseNotificationHelper.dismissCallNotification(applicationContext, callId)
                return
            }

            // 1. Handle incoming calls
            if (type == "call" || callId.isNotEmpty()) {
                val callType = data["callType"]?.trim() ?: data["call_type"]?.trim() ?: "voice"
                val callerName = data["callerName"]?.trim()
                    ?: data["senderName"]?.trim()
                    ?: message.notification?.title?.trim()
                    ?: "PulseGram Caller"
                PulseNotificationHelper.showIncomingCallNotification(
                    context = applicationContext,
                    callId = callId.ifEmpty { "call_${System.currentTimeMillis()}" },
                    callerName = callerName,
                    isVideo = callType.equals("video", ignoreCase = true)
                )
                return
            }

            // 2. Handle chat messages, social events, and diagnostic pings
            val chatId = data["chatId"]?.takeIf { it.isNotBlank() }
                ?: data["chat_id"]?.takeIf { it.isNotBlank() }
                ?: ""

            if (PulseNotificationHelper.shouldSuppressChatNotification(chatId)) {
                // User is actively viewing this conversation in the foreground.
                return
            }

            val channelId = data["channel_id"]?.takeIf { it.isNotBlank() }
                ?: data["channelId"]?.takeIf { it.isNotBlank() }
                ?: PulseNotificationHelper.CHANNEL_MESSAGES

            val title = data["senderName"]?.takeIf { it.isNotBlank() }
                ?: data["title"]?.takeIf { it.isNotBlank() }
                ?: message.notification?.title?.takeIf { it.isNotBlank() }
                ?: "PulseGram"
            val body = data["preview"]?.takeIf { it.isNotBlank() }
                ?: data["body"]?.takeIf { it.isNotBlank() }
                ?: message.notification?.body?.takeIf { it.isNotBlank() }
                ?: "New message received"

            val notificationId = if (chatId.isNotEmpty()) {
                chatId.hashCode() and 0x7FFFFFFF
            } else {
                (System.currentTimeMillis() % Int.MAX_VALUE).toInt()
            }

            PulseNotificationHelper.showSystemNotification(
                context = applicationContext,
                title = title,
                body = body,
                notificationId = notificationId,
                chatId = chatId,
                channelId = channelId
            )
        } catch (e: Exception) {
            Log.e("PulseFCM", "Error handling incoming FCM message", e)
        } finally {
            runCatching {
                if (wakeLock?.isHeld == true) {
                    wakeLock.release()
                }
            }
        }
    }
}
