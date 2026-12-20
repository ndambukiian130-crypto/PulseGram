package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import com.example.R
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

class CallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent == null) return
        val action = intent.action
        val callId = intent.getStringExtra(PulseNotificationHelper.EXTRA_CALL_ID)?.trim().orEmpty()
        if (callId.isEmpty()) return

        if (action == PulseNotificationHelper.ACTION_STOP_RINGING) {
            PulseNotificationHelper.stopRinging()
            if (PulseNotificationHelper.activeCallId == callId) {
                PulseNotificationHelper.activeCallId = null
            }
            return
        }

        if (action == PulseNotificationHelper.ACTION_DECLINE_CALL) {
            Log.d("CallActionReceiver", "Declining call $callId from notification action")
            PulseNotificationHelper.stopRinging()
            val notificationId = callId.hashCode() and 0x7FFFFFFF
            runCatching { NotificationManagerCompat.from(context).cancel(notificationId) }
            if (PulseNotificationHelper.activeCallId == callId) {
                PulseNotificationHelper.activeCallId = null
            }

            // Use goAsync() + transaction so Android doesn't kill the receiver and stale taps never overwrite terminal status.
            val pendingResult = goAsync()
            try {
                val dbId = context.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                val callRef = db.collection("calls").document(callId)
                db.runTransaction { tx ->
                    val snap = tx.get(callRef)
                    val currentStatus = snap.getString("status").orEmpty()
                    if (snap.exists() && currentStatus == "ringing") {
                        tx.update(
                            callRef,
                            mapOf(
                                "status" to "declined",
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    null
                }.addOnCompleteListener { task ->
                    if (!task.isSuccessful) {
                        Log.w("CallActionReceiver", "Failed to update declined call status", task.exception)
                    }
                    pendingResult.finish()
                }
            } catch (e: Exception) {
                Log.w("CallActionReceiver", "Failed to update declined call status in Firestore", e)
                pendingResult.finish()
            }
        }
    }
}
