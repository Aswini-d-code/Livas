package com.example.accident_detection

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

class AccidentBroadcastReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACCIDENT_DETECTED_ACTION) {
            Log.d("AccidentReceiver", "Impact Signal Received! Launching UI...")

            // Launch the Emergency Countdown Activity
            val countdownIntent = Intent(context, EmergencyCountdownActivity::class.java).apply {
                // IMPORTANT: These flags allow the activity to start from the background
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            }

            context.startActivity(countdownIntent)
        }
    }

    companion object {
        const val ACCIDENT_DETECTED_ACTION = "com.example.accident_detection.ACCIDENT_DETECTED"
    }
}