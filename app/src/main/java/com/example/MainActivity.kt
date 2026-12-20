package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import androidx.fragment.app.FragmentActivity
import com.example.notifications.PulseNotificationHelper
import com.example.ui.AppContent

class MainActivity : FragmentActivity() {

    private val pendingNotificationChatId = mutableStateOf<String?>(null)
    private val pendingIncomingCall = mutableStateOf<PulseNotificationHelper.IncomingCallIntentData?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        PulseNotificationHelper.ensureChannels(this)
        handleIncomingIntent(intent)
        setContent {
            AppContent(
                pendingNotificationChatId = pendingNotificationChatId.value,
                onPendingNotificationChatConsumed = { pendingNotificationChatId.value = null },
                pendingIncomingCall = pendingIncomingCall.value,
                onPendingIncomingCallConsumed = { pendingIncomingCall.value = null }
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
            pendingIncomingCall.value = callData
            return
        }
        val targetChatId = PulseNotificationHelper.extractChatIdFromIntent(intent)
        if (!targetChatId.isNullOrBlank()) {
            pendingNotificationChatId.value = targetChatId
        }
    }
}
