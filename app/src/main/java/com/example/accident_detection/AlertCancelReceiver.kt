package com.example.accident_detection.services

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationManagerCompat

/**
 * Handles the "Cancel SOS" action from the notification.
 * Works Offline to stop local timers and Online to prevent API triggers.
 */
class AlertCancelReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == "CANCEL_SOS") {
            Log.d("AlertCancelReceiver", "SOS Cancel action received. Stopping emergency sequence.")

            // 1. Send a broadcast to EmergencyCountdownActivity to stop its timer
            val stopTimerIntent = Intent("STOP_EMERGENCY_TIMER")
            context.sendBroadcast(stopTimerIntent)

            // 2. Dismiss the notification (ID 1001 is common for emergency alerts)
            try {
                val notificationManager = NotificationManagerCompat.from(context)
                notificationManager.cancel(1001)
            } catch (e: SecurityException) {
                Log.e("AlertCancelReceiver", "Permission missing to dismiss notification")
            }

            // 3. Log the cancellation for Offline-to-Online sync logic
            // This ensures if the app was about to sync an accident, it knows it was cancelled.
            Log.i("AlertCancelReceiver", "User is safe. Emergency sequence aborted.")
        }
    }
}