package com.example

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import androidx.fragment.app.FragmentActivity
import com.example.data.ProfileLinkHelper
import com.example.notifications.PulseNotificationHelper
import com.example.ui.AppContent

class MainActivity : FragmentActivity() {

    private val pendingNotificationChatId = mutableStateOf<String?>(null)
    private val pendingIncomingCall = mutableStateOf<PulseNotificationHelper.IncomingCallIntentData?>(null)
    private val pendingProfileUsername = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        enableEdgeToEdge()
        PulseNotificationHelper.ensureChannels(this)
        handleIncomingIntent(intent)
        setContent {
            AppContent(
                pendingNotificationChatId = pendingNotificationChatId.value,
                onPendingNotificationChatConsumed = { pendingNotificationChatId.value = null },
                pendingIncomingCall = pendingIncomingCall.value,
                onPendingIncomingCallConsumed = { pendingIncomingCall.value = null },
                pendingProfileUsername = pendingProfileUsername.value,
                onPendingProfileUsernameConsumed = { pendingProfileUsername.value = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val callData = PulseNotificationHelper.extractCallIntentData(intent)
        if (callData != null) {
            if (callData.action == "answer" && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                if (km?.isKeyguardLocked == true) {
                    runCatching { km.requestDismissKeyguard(this, null) }
                }
            }
            pendingIncomingCall.value = callData
            return
        }
        val targetChatId = PulseNotificationHelper.extractChatIdFromIntent(intent)
        if (!targetChatId.isNullOrBlank()) {
            pendingNotificationChatId.value = targetChatId
            return
        }
        val deepLinkData = intent?.dataString
        if (!deepLinkData.isNullOrBlank()) {
            val handle = ProfileLinkHelper.extractUsernameFromLink(deepLinkData)
            if (!handle.isNullOrBlank()) {
                pendingProfileUsername.value = handle
            }
        }
    }
}
