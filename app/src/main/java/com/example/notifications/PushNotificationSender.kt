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
     * Live Cloudflare Worker push notification relay endpoint URL.
     */
    const val PUSH_RELAY_URL: String = "https://pulsegram-push.ndambukiian130.workers.dev"

    /**
     * Custom authentication header name required by the Cloudflare Worker relay.
     */
    const val RELAY_SECRET_HEADER: String = "X-Relay-Secret"

    /**
     * Shared secret key authenticating requests to the Cloudflare Worker relay.
     * Keeps Firebase Admin SDK credentials and private keys securely on Cloudflare Workers.
     */
    const val RELAY_SECRET: String = "CindySp@0101"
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
    val preview: String,
    val channel_id: String = "messages",
    val type: String = "chat",
    val callType: String = "",
    val callId: String = "",
    val callerName: String = ""
) {
    fun toJsonString(): String = JSONObject().apply {
        val cleanToken = recipientToken.trim()
        put("recipientToken", cleanToken)
        put("token", cleanToken)
        put("fcmToken", cleanToken)
        put("senderName", senderName.take(80))
        put("title", senderName.take(80))
        put("chatId", chatId.take(128))
        put("chat_id", chatId.take(128))
        put("preview", preview.take(240))
        put("body", preview.take(240))
        val resolvedChannel = channel_id.ifBlank { "messages" }
        put("channel_id", resolvedChannel)
        put("channelId", resolvedChannel)
        if (type.isNotBlank()) put("type", type)
        if (callType.isNotBlank()) {
            put("callType", callType)
            put("call_type", callType)
        }
        if (callId.isNotBlank()) {
            put("callId", callId)
            put("call_id", callId)
        }
        if (callerName.isNotBlank()) {
            put("callerName", callerName.take(80))
            put("caller_name", callerName.take(80))
        }
    }.toString()
}

/**
 * Masked token formatter for safe display in diagnostics UI and logs.
 */
fun maskPushToken(token: String): String {
    val clean = token.trim()
    return when {
        clean.isEmpty() -> "Missing"
        clean.length <= 14 -> "${clean.take(4)}…${clean.takeLast(2)}"
        else -> "${clean.take(8)}…${clean.takeLast(6)}"
    }
}

/**
 * Result of a direct diagnostic ping against the Cloudflare Worker push relay.
 */
data class RelayPingResult(
    val success: Boolean,
    val httpCode: Int? = null,
    val latencyMs: Long = 0L,
    val endpoint: String = PushRelayConfig.PUSH_RELAY_URL,
    val sentWithSecret: Boolean = false,
    val includedToken: Boolean = false,
    val responsePreview: String = "",
    val errorMessage: String = "",
    val checkedAtMillis: Long = System.currentTimeMillis()
)

/**
 * Clean abstraction for sending push notifications whenever a message is committed.
 * Swap in a Cloudflare Worker, OneSignal, or custom backend relay without touching chat logic.
 */
interface PushNotificationSender {
    val isConfigured: Boolean
    val isSecretConfigured: Boolean get() = PushRelayConfig.RELAY_SECRET.isNotBlank()
    suspend fun sendPush(payload: PushNotificationPayload): Result<Unit>
    suspend fun pingRelay(
        targetToken: String,
        senderName: String = "PulseGram Diagnostics",
        channelId: String = "messages"
    ): RelayPingResult = RelayPingResult(
        success = false,
        errorMessage = "Relay ping is not implemented for this sender."
    )
}

/**
 * Optional resolver for mapping a recipient UID to an FCM device registration token.
 */
fun interface RecipientTokenResolver {
    suspend fun resolveToken(recipientUid: String): String?
}

/**
 * Default HTTP implementation posting the full JSON notification payload
 * to [relayUrl] with [PushRelayConfig.RELAY_SECRET_HEADER].
 * Safely fails with context when [PushNotificationPayload.recipientToken]
 * is empty so chat delivery is never blocked or degraded.
 */
class HttpPushNotificationSender(
    private val relayUrl: String = PushRelayConfig.PUSH_RELAY_URL,
    private val relaySecret: String = PushRelayConfig.RELAY_SECRET,
    private val client: OkHttpClient = defaultHttpClient
) : PushNotificationSender {

    override val isConfigured: Boolean
        get() = relayUrl.trim().startsWith("https://", ignoreCase = true)

    override val isSecretConfigured: Boolean
        get() = relaySecret.isNotBlank()

    override suspend fun sendPush(payload: PushNotificationPayload): Result<Unit> {
        val targetUrl = relayUrl.trim()
        if (!isConfigured) {
            return Result.success(Unit)
        }
        val cleanToken = payload.recipientToken.trim()
        if (cleanToken.isEmpty()) {
            Log.w(
                TAG,
                "Push skipped (type=${payload.type}, chatId=${payload.chatId}): recipientToken is blank. " +
                    "Ensure /push_tokens/{uid} rules are deployed and the recipient has opened the app while signed in."
            )
            return Result.failure(IllegalStateException("Recipient FCM token is not available yet."))
        }

        return withContext(Dispatchers.IO) {
            try {
                val requestBody = payload.copy(recipientToken = cleanToken)
                    .toJsonString()
                    .toRequestBody(JSON_MEDIA_TYPE)
                val requestBuilder = Request.Builder()
                    .url(targetUrl)
                    .post(requestBody)
                    .header("Content-Type", "application/json")

                if (relaySecret.isNotBlank()) {
                    requestBuilder.header(PushRelayConfig.RELAY_SECRET_HEADER, relaySecret.trim())
                }

                val request = requestBuilder.build()

                client.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        Log.d(
                            TAG,
                            "Push sent OK (type=${payload.type}, channel=${payload.channel_id}, " +
                                "token=${maskPushToken(cleanToken)}, HTTP ${response.code})"
                        )
                        Result.success(Unit)
                    } else {
                        val bodySnippet = runCatching { response.body?.string()?.take(200) }.getOrNull().orEmpty()
                        val errMsg = "Push relay returned HTTP ${response.code}${if (bodySnippet.isNotBlank()) ": $bodySnippet" else ""}"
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

    override suspend fun pingRelay(
        targetToken: String,
        senderName: String,
        channelId: String
    ): RelayPingResult {
        val targetUrl = relayUrl.trim()
        if (!isConfigured) {
            return RelayPingResult(
                success = false,
                endpoint = targetUrl,
                sentWithSecret = isSecretConfigured,
                errorMessage = "Relay URL must start with https://"
            )
        }
        val cleanToken = targetToken.trim()
        val payload = PushNotificationPayload(
            recipientToken = cleanToken,
            senderName = senderName.ifBlank { "PulseGram Diagnostics" },
            chatId = "diag_ping",
            preview = "Cloudflare push relay ping verified.",
            channel_id = channelId.ifBlank { "messages" },
            type = "diagnostic"
        )
        val hasSecret = relaySecret.isNotBlank()

        return withContext(Dispatchers.IO) {
            val startedAt = System.nanoTime()
            try {
                val requestBody = payload.toJsonString().toRequestBody(JSON_MEDIA_TYPE)
                val requestBuilder = Request.Builder()
                    .url(targetUrl)
                    .post(requestBody)
                    .header("Content-Type", "application/json")
                if (hasSecret) {
                    requestBuilder.header(PushRelayConfig.RELAY_SECRET_HEADER, relaySecret.trim())
                }
                client.newCall(requestBuilder.build()).execute().use { response ->
                    val elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt)
                    val bodySnippet = runCatching { response.body?.string()?.trim()?.take(240) }
                        .getOrNull()
                        .orEmpty()
                    Log.d(
                        TAG,
                        "Relay ping HTTP ${response.code} in ${elapsedMs}ms (token=${maskPushToken(cleanToken)})"
                    )
                    RelayPingResult(
                        success = response.isSuccessful,
                        httpCode = response.code,
                        latencyMs = elapsedMs,
                        endpoint = targetUrl,
                        sentWithSecret = hasSecret,
                        includedToken = cleanToken.isNotEmpty(),
                        responsePreview = bodySnippet,
                        errorMessage = if (response.isSuccessful) "" else "HTTP ${response.code}"
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                val elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt)
                Log.w(TAG, "Relay ping failed", e)
                RelayPingResult(
                    success = false,
                    latencyMs = elapsedMs,
                    endpoint = targetUrl,
                    sentWithSecret = hasSecret,
                    includedToken = cleanToken.isNotEmpty(),
                    errorMessage = e.localizedMessage ?: e.javaClass.simpleName
                )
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
