package com.example.notifications

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.ChatThread
import com.example.data.PublicProfile
import com.example.data.PulseGramRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class NotificationReplyReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent == null || intent.action != PulseNotificationHelper.ACTION_INLINE_REPLY) return
        val remoteInputResults = RemoteInput.getResultsFromIntent(intent) ?: return
        val replyText = remoteInputResults
            .getCharSequence(PulseNotificationHelper.KEY_INLINE_REPLY_TEXT)
            ?.toString()
            ?.trim()
            .orEmpty()
        val chatId = PulseNotificationHelper.extractChatIdFromIntent(intent)?.trim().orEmpty()
        if (chatId.isEmpty() || replyText.isEmpty()) return

        val senderTitle = intent.getStringExtra(PulseNotificationHelper.EXTRA_SENDER_NAME)
            ?.trim()
            ?.ifBlank { "PulseGram" }
            ?: "PulseGram"
        val notificationId = intent.getIntExtra(
            PulseNotificationHelper.EXTRA_NOTIFICATION_ID,
            chatId.hashCode() and 0x7FFFFFFF
        )

        val appCtx = context.applicationContext
        val pendingResult = goAsync()

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val user = Firebase.auth.currentUser
                if (user == null) {
                    postSilentStatus(
                        context = appCtx,
                        chatId = chatId,
                        title = senderTitle,
                        body = "Sign in to PulseGram to send inline replies",
                        notificationId = notificationId
                    )
                    return@launch
                }

                val uid = user.uid
                val dbId = appCtx.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                val repository = PulseGramRepository(db, Firebase.auth)

                val chatSnap = db.collection("chats").document(chatId).get().await()
                val chat = chatSnap.toObject(ChatThread::class.java)?.copy(id = chatId)
                if (chat == null || uid !in chat.participantIds) {
                    postSilentStatus(
                        context = appCtx,
                        chatId = chatId,
                        title = senderTitle,
                        body = "Unable to send reply to this conversation",
                        notificationId = notificationId
                    )
                    return@launch
                }

                val profileSnap = runCatching {
                    db.collection("public_profiles").document(uid).get().await()
                }.getOrNull()
                val myProfile = profileSnap?.toObject(PublicProfile::class.java)?.copy(userId = uid)
                    ?: PublicProfile(
                        userId = uid,
                        displayName = user.displayName?.takeIf { it.isNotBlank() } ?: "Pulse User",
                        username = user.email?.substringBefore("@")?.takeIf { it.isNotBlank() } ?: "pulse_user"
                    )

                val clientReplyId = "reply_${(chatId + "|" + notificationId + "|" + replyText).hashCode().toUInt()}"
                repository.sendMessage(
                    chat = chat,
                    myProfile = myProfile,
                    text = replyText,
                    clientMessageId = clientReplyId
                ).onSuccess {
                    runCatching { NotificationManagerCompat.from(appCtx).cancel(notificationId) }

                    val pushSender = HttpPushNotificationSender()
                    if (pushSender.isConfigured) {
                        val safeName = myProfile.displayName.ifBlank { "Pulse User" }.take(80)
                        val safePreview = replyText.take(240)
                        chat.participantIds
                            .filter { it.isNotBlank() && it != uid }
                            .distinct()
                            .forEach { recipientUid ->
                                runCatching {
                                    val token = repository.getRecipientFcmToken(recipientUid)?.trim().orEmpty()
                                    if (token.isNotEmpty()) {
                                        pushSender.sendPush(
                                            PushNotificationPayload(
                                                recipientToken = token,
                                                senderName = safeName,
                                                chatId = chatId,
                                                preview = safePreview,
                                                channel_id = PulseNotificationHelper.CHANNEL_MESSAGES,
                                                type = "chat"
                                            )
                                        )
                                    }
                                }
                            }
                    }
                }.onFailure { err ->
                    Log.w(TAG, "Inline notification reply failed for chat=$chatId", err)
                    postSilentStatus(
                        context = appCtx,
                        chatId = chatId,
                        title = senderTitle,
                        body = "Reply could not be sent — tap to open PulseGram",
                        notificationId = notificationId
                    )
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error handling inline notification reply", e)
                postSilentStatus(
                    context = appCtx,
                    chatId = chatId,
                    title = senderTitle,
                    body = "Reply could not be sent — tap to open PulseGram",
                    notificationId = notificationId
                )
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun postSilentStatus(
        context: Context,
        chatId: String,
        title: String,
        body: String,
        notificationId: Int
    ) {
        PulseNotificationHelper.ensureChannels(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(PulseNotificationHelper.EXTRA_CHAT_ID, chatId)
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            chatId.hashCode() and 0x7FFFFFFF,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, PulseNotificationHelper.CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_stat_pulsegram)
            .setColor(ContextCompat.getColor(context, R.color.pulse_notification_accent))
            .setContentTitle(title)
            .setContentText(body)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        }
    }

    private companion object {
        const val TAG = "PulseInlineReply"
    }
}
