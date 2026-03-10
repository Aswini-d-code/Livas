package com.example.accident_detection.services

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.telephony.SmsManager
import android.util.Log

/**
 * Senior Engineer implementation of a safety-critical SMS sender.
 * Includes automatic retry logic and status tracking.
 * Optimized for reliability in offline conditions.
 */
class SmsSender(private val context: Context) {

    private val TAG = "SmsSender"
    private val MAX_RETRIES = 3

    fun sendEmergencySms(phoneNumber: String, message: String) {
        if (phoneNumber.isBlank()) {
            Log.e(TAG, "Cannot send SMS: Phone number is blank")
            return
        }
        sendWithRetry(phoneNumber, message, 0)
    }

    private fun sendWithRetry(phoneNumber: String, message: String, retryCount: Int) {
        val requestId = (System.currentTimeMillis() % Int.MAX_VALUE).toInt()
        val sentAction = "com.example.accident_detection.SMS_SENT_$requestId"
        val deliveredAction = "com.example.accident_detection.SMS_DELIVERED_$requestId"

        // Use Explicit Intents for status broadcasts to bypass Android 14+ restrictions
        val sentIntent = Intent(sentAction).apply { `package` = context.packageName }
        val deliveredIntent = Intent(deliveredAction).apply { `package` = context.packageName }

        val sentPI = PendingIntent.getBroadcast(
            context, requestId, sentIntent, 
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val deliveredPI = PendingIntent.getBroadcast(
            context, requestId, deliveredIntent, 
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        // Sent Status Receiver
        val sentReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (resultCode) {
                    Activity.RESULT_OK -> Log.i(TAG, "✅ SMS to $phoneNumber SENT successfully.")
                    else -> {
                        Log.e(TAG, "❌ SMS to $phoneNumber FAILED (Result Code: $resultCode).")
                        if (retryCount < MAX_RETRIES) {
                            Log.w(TAG, "Retrying SMS to $phoneNumber... (Attempt ${retryCount + 1})")
                            sendWithRetry(phoneNumber, message, retryCount + 1)
                        }
                    }
                }
                try { context.unregisterReceiver(this) } catch (e: Exception) {}
            }
        }

        // Delivery Status Receiver
        val deliveredReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (resultCode) {
                    Activity.RESULT_OK -> Log.i(TAG, "🚚 SMS to $phoneNumber DELIVERED.")
                    else -> Log.w(TAG, "⚠️ SMS to $phoneNumber NOT delivered (Result Code: $resultCode).")
                }
                try { context.unregisterReceiver(this) } catch (e: Exception) {}
            }
        }

        // Use RECEIVER_EXPORTED for system callbacks on Android 14+
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            Context.RECEIVER_EXPORTED
        } else {
            0
        }

        context.registerReceiver(sentReceiver, IntentFilter(sentAction), flags)
        context.registerReceiver(deliveredReceiver, IntentFilter(deliveredAction), flags)

        try {
            val smsManager: SmsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            } ?: throw Exception("SmsManager not available")
            
            val parts = smsManager.divideMessage(message)
            if (parts.size > 1) {
                val sentIntents = ArrayList<PendingIntent>().apply { repeat(parts.size) { add(sentPI) } }
                val deliveryIntents = ArrayList<PendingIntent>().apply { repeat(parts.size) { add(deliveredPI) } }
                smsManager.sendMultipartTextMessage(phoneNumber, null, parts, sentIntents, deliveryIntents)
            } else {
                smsManager.sendTextMessage(phoneNumber, null, message, sentPI, deliveredPI)
            }
            Log.d(TAG, "Initiated SMS to $phoneNumber (Attempt $retryCount)")
        } catch (e: Exception) {
            Log.e(TAG, "Exception during SMS initiation to $phoneNumber: ${e.message}")
            if (retryCount < MAX_RETRIES) {
                sendWithRetry(phoneNumber, message, retryCount + 1)
            }
        }
    }
}
