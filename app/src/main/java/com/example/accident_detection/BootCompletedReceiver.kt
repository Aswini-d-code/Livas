package com.example.accident_detection

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log

/**
 * Ensures the accident detection starts automatically when the phone reboots.
 * This is essential for Offline safety, so the user is protected even if
 * they haven't opened the app since the last restart.
 */
class BootCompletedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        // Only trigger if the intent is for a full system boot
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            Log.d("BootCompletedReceiver", "Phone Rebooted. Starting Background Detection Service...")

            // CRITICAL: We start a SERVICE, not an Activity.
            // The Service will run in the background (Offline) and launch the
            // EmergencyCountdownActivity only if a crash is detected.
            val serviceIntent = Intent(context, EmergencyCountdownActivity::class.java)

            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    // Modern Android requires foreground services to show a notification
                    context.startForegroundService(serviceIntent)
                } else {
                    context.startService(serviceIntent)
                }
            } catch (e: Exception) {
                Log.e("BootCompletedReceiver", "Failed to start background safety service: ${e.message}")
            }
        }
    }
}