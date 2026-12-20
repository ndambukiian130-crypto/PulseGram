package com.example.notifications

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Public, non-secret configuration for the external $0 push notification relay
 * (e.g., Cloudflare Worker or OneSignal relay).
 *
 * IMPORTANT SECURITY RULE:
 * Never embed Firebase Admin SDK credentials, service account JSON files,
 * or private keys anywhere in the Android client. Keep those strictly
 * inside your external relay environment (e.g., Cloudflare Worker secrets).
 */
object PushRelayConfig {
    /**
     * Set this to your HTTPS relay endpoint URL to enable background push dispatch.
     * Example: "https://pulsegram-push-relay.your-subdomain.workers.dev/send"
     *
     * Expected POST JSON payload:
     * {
     *   "recipientToken": "<fcm-device-token>",
     *   "senderName": "Alice",
     *   "chatId": "dm_uid1_uid2",
     *   "preview": "Hey! Are we still on?"
     * }
     *
     * Leave blank ("") to run without an external relay (no network calls are made).
     */
    const val PUSH_RELAY_URL: String = ""
}

/**
 * Minimal push notification payload sent to the external relay endpoint.
 * Intentionally excludes typing, seen/read, online presence, and Ghost Mode flags
 * so privacy preferences never leak through push notifications.
 */
data class PushNotificationPayload(
    val recipientToken: String,
    val senderName: String,
    val chatId: String,
    val preview: String
) {
    fun toJsonString(): String = JSONObject().apply {
        put("recipientToken", recipientToken)
        put("senderName", senderName.take(80))
        put("chatId", chatId.take(128))
        put("preview", preview.take(240))
    }.toString()
}

/**
 * Clean abstraction for sending push notifications whenever a message is committed.
 * Swap in a Cloudflare Worker, OneSignal, or custom backend relay without touching chat logic.
 */
interface PushNotificationSender {
    val isConfigured: Boolean
    suspend fun sendPush(payload: PushNotificationPayload): Result<Unit>
}

/**
 * Optional resolver for mapping a recipient UID to an FCM device registration token.
 * Note: `/users/{uid}.fcmToken` is strictly owner-only in Firestore security rules,
 * so the default client-side resolver returns null until you supply a secure token
 * source or resolve tokens server-side inside your relay worker.
 */
fun interface RecipientTokenResolver {
    suspend fun resolveToken(recipientUid: String): String?
}

/**
 * Default HTTP implementation posting `{ recipientToken, senderName, chatId, preview }`
 * to [relayUrl]. Safely no-ops when [relayUrl] or [PushNotificationPayload.recipientToken]
 * is empty so chat delivery is never blocked or degraded.
 */
class HttpPushNotificationSender(
    private val relayUrl: String = PushRelayConfig.PUSH_RELAY_URL,
    private val client: OkHttpClient = defaultHttpClient
) : PushNotificationSender {

    override val isConfigured: Boolean
        get() = relayUrl.trim().startsWith("https://", ignoreCase = true)

    override suspend fun sendPush(payload: PushNotificationPayload): Result<Unit> {
        val targetUrl = relayUrl.trim()
        if (!isConfigured) {
            return Result.success(Unit)
        }
        val cleanToken = payload.recipientToken.trim()
        if (cleanToken.isEmpty()) {
            Log.d(
                TAG,
                "Push skipped for chat ${payload.chatId}: recipientToken is blank " +
                    "(users/{uid}.fcmToken is owner-only in Firestore; supply a token resolver or look it up in your relay)."
            )
            return Result.success(Unit)
        }

        return withContext(Dispatchers.IO) {
            try {
                val requestBody = payload.copy(recipientToken = cleanToken)
                    .toJsonString()
                    .toRequestBody(JSON_MEDIA_TYPE)
                val request = Request.Builder()
                    .url(targetUrl)
                    .post(requestBody)
                    .header("Content-Type", "application/json")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        Result.success(Unit)
                    } else {
                        val errMsg = "Push relay returned HTTP ${response.code}"
                        Log.w(TAG, errMsg)
                        Result.failure(IOException(errMsg))
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.w(TAG, "Push relay dispatch failed (message still saved in Firestore)", e)
                Result.failure(e)
            }
        }
    }

    companion object {
        private const val TAG = "PulsePushRelay"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        private val defaultHttpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(8, TimeUnit.SECONDS)
                .writeTimeout(8, TimeUnit.SECONDS)
                .build()
        }
    }
}
