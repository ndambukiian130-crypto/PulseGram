package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

object PulseNotificationHelper {
    const val CHANNEL_MESSAGES = "pulsegram_messages"
    const val CHANNEL_MESSAGES_NAME = "Messages"
    const val EXTRA_CHAT_ID = "extra_chat_id"
    const val EXTRA_SENDER_NAME = "extra_sender_name"

    private val VIBRATION_PATTERN = longArrayOf(0L, 220L, 120L, 220L)

    /**
     * Tracks whichever chat thread is actively open on screen in the foreground so we
     * don't show redundant heads-up banners. Purely in-memory: never writes to Firestore
     * and never leaks typing, delivered, seen, or online presence state.
     */
    @Volatile
    var activeForegroundChatId: String? = null

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val audioAttributes = AudioAttributes.Builder()
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_COMMUNICATION_INSTANT)
                .build()

            val existing = manager.getNotificationChannel(CHANNEL_MESSAGES)
            val channel = NotificationChannel(
                CHANNEL_MESSAGES,
                CHANNEL_MESSAGES_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Incoming PulseGram messages with sound, vibration, and heads-up banner"
                enableVibration(true)
                vibrationPattern = VIBRATION_PATTERN
                setSound(soundUri, audioAttributes)
                enableLights(true)
                setShowBadge(true)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
            }

            if (existing == null || existing.name?.toString() != CHANNEL_MESSAGES_NAME) {
                manager.createNotificationChannel(channel)
            }
        }
    }

    /**
     * Extracts the target chat ID from either our local notification PendingIntent
     * ([EXTRA_CHAT_ID]) or an FCM background system-tray notification data payload
     * (`chatId` / `chat_id`).
     */
    fun extractChatIdFromIntent(intent: Intent?): String? {
        if (intent == null) return null
        return intent.getStringExtra(EXTRA_CHAT_ID)
            ?.takeIf { it.isNotBlank() }
            ?: intent.getStringExtra("chatId")?.takeIf { it.isNotBlank() }
            ?: intent.getStringExtra("chat_id")?.takeIf { it.isNotBlank() }
    }

    fun showSystemNotification(
        context: Context,
        title: String,
        body: String,
        notificationId: Int,
        chatId: String = ""
    ) {
        ensureChannels(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val cleanChatId = chatId.trim()
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (cleanChatId.isNotEmpty()) {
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

        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val notification = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title.ifBlank { "PulseGram" })
            .setContentText(body.ifBlank { "New message" })
            .setStyle(NotificationCompat.BigTextStyle().bigText(body.ifBlank { "New message" }))
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setDefaults(NotificationCompat.DEFAULT_LIGHTS)
            .setSound(soundUri)
            .setVibrate(VIBRATION_PATTERN)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (se: SecurityException) {
            Log.w("PulseNotify", "POST_NOTIFICATIONS permission not granted", se)
        }
    }
}

class PulseFirebaseMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        val cleanToken = token.trim().take(512)
        if (cleanToken.isEmpty()) return
        val uid = Firebase.auth.currentUser?.uid ?: return
        try {
            val dbId = applicationContext.getString(R.string.firestore_database_id)
            FirebaseFirestore.getInstance(dbId)
                .collection("users")
                .document(uid)
                .update(
                    mapOf(
                        "fcmToken" to cleanToken,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .addOnFailureListener { err ->
                    Log.w("PulseFCM", "Failed to save refreshed FCM token", err)
                }
        } catch (e: Exception) {
            Log.w("PulseFCM", "Failed to save refreshed FCM token", e)
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        // Respect Ghost Mode: never write typing, delivered, seen, or presence state from FCM handlers.
        val data = message.data
        val chatId = data["chatId"]?.takeIf { it.isNotBlank() }
            ?: data["chat_id"]?.takeIf { it.isNotBlank() }
            ?: ""

        if (chatId.isNotEmpty() && PulseNotificationHelper.activeForegroundChatId == chatId) {
            // User is actively viewing this conversation in the foreground.
            return
        }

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
            chatId = chatId
        )
    }
}
