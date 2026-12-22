package com.example.notifications

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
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
import java.util.UUID

class NotificationReplyReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent == null) return
        val action = intent.action ?: return
        if (action != PulseNotificationHelper.ACTION_INLINE_REPLY &&
            action != PulseNotificationHelper.ACTION_MARK_READ
        ) {
            return
        }

        val chatId = PulseNotificationHelper.extractChatIdFromIntent(intent)?.trim().orEmpty()
        if (chatId.isEmpty()) return

        val senderTitle = intent.getStringExtra(PulseNotificationHelper.EXTRA_SENDER_NAME)
            ?.trim()
            ?.ifBlank { "PulseGram" }
            ?: "PulseGram"
        val notificationId = intent.getIntExtra(
            PulseNotificationHelper.EXTRA_NOTIFICATION_ID,
            chatId.hashCode() and 0x7FFFFFFF
        )

        if (action == PulseNotificationHelper.ACTION_MARK_READ) {
            handleMarkRead(context.applicationContext, chatId, notificationId)
            return
        }

        val remoteInputResults = RemoteInput.getResultsFromIntent(intent) ?: return
        val replyText = remoteInputResults
            .getCharSequence(PulseNotificationHelper.KEY_INLINE_REPLY_TEXT)
            ?.toString()
            ?.trim()
            .orEmpty()
        if (replyText.isEmpty()) return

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

                val ghostMode = runCatching {
                    db.collection("users").document(uid).get().await().getBoolean("ghostMode") ?: false
                }.getOrDefault(false)

                val clientReplyId = "reply_${UUID.randomUUID().toString().replace("-", "").take(16)}"
                repository.sendMessage(
                    chat = chat,
                    myProfile = myProfile,
                    text = replyText,
                    clientMessageId = clientReplyId
                ).onSuccess {
                    if (!ghostMode) {
                        runCatching {
                            repository.markChatOpened(
                                chat = chat,
                                currentMessages = emptyList(),
                                myGhostMode = false
                            )
                        }
                    }

                    postReplyConfirmation(
                        context = appCtx,
                        chatId = chatId,
                        title = senderTitle,
                        replyText = replyText,
                        notificationId = notificationId
                    )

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

    private fun handleMarkRead(
        appCtx: Context,
        chatId: String,
        notificationId: Int
    ) {
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                runCatching { NotificationManagerCompat.from(appCtx).cancel(notificationId) }
                val user = Firebase.auth.currentUser ?: return@launch
                val uid = user.uid
                val dbId = appCtx.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                val repository = PulseGramRepository(db, Firebase.auth)
                val chatSnap = db.collection("chats").document(chatId).get().await()
                val chat = chatSnap.toObject(ChatThread::class.java)?.copy(id = chatId) ?: return@launch
                if (uid !in chat.participantIds) return@launch
                val ghostMode = runCatching {
                    db.collection("users").document(uid).get().await().getBoolean("ghostMode") ?: false
                }.getOrDefault(false)
                repository.markChatOpened(
                    chat = chat,
                    currentMessages = emptyList(),
                    myGhostMode = ghostMode
                )
            } catch (e: Exception) {
                Log.w(TAG, "Error marking chat read from notification", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun postReplyConfirmation(
        context: Context,
        chatId: String,
        title: String,
        replyText: String,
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
        val mePerson = Person.Builder().setName("You").build()
        val style = NotificationCompat.MessagingStyle(mePerson)
            .addMessage(replyText, System.currentTimeMillis(), mePerson)
        val notification = NotificationCompat.Builder(context, PulseNotificationHelper.CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_stat_pulsegram)
            .setColor(ContextCompat.getColor(context, R.color.pulse_notification_accent))
            .setContentTitle(title)
            .setContentText("You: $replyText")
            .setStyle(style)
            .setRemoteInputHistory(arrayOf(replyText))
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setAutoCancel(true)
            .setTimeoutAfter(2_800L)
            .setGroup("pulse_chat_$chatId")
            .setContentIntent(contentIntent)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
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
