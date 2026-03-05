package com.example.accident_detection

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/**
 * Handles incoming push notifications from your Render backend.
 * Provides the "Online" alert mechanism for family/emergency contacts.
 */
class MyFirebaseMessagingService : FirebaseMessagingService() {

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)

        Log.d(TAG, "FCM Alert Received from: ${remoteMessage.from}")

        // 1. Check for 'notification' payload (Standard Firebase)
        val title = remoteMessage.notification?.title ?:
        remoteMessage.data["title"] ?: "Emergency Alert"

        val body = remoteMessage.notification?.body ?:
        remoteMessage.data["body"] ?: "An event has been detected near your location."

        sendNotification(title, body)
    }

    private fun sendNotification(title: String, messageBody: String) {
        val channelId = "accident_alert_channel"
        val notificationId = 101

        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "Accident Alerts"
            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel(channelId, name, importance).apply {
                description = "Urgent notifications for detected accidents"
                enableLights(true)
                lightColor = android.graphics.Color.RED
            }
            notificationManager.createNotificationChannel(channel)
        }

        // Build the notification with Light Green theme branding
        val notificationBuilder = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_sos) // Ensure this vector exists
            .setContentTitle(title)
            .setContentText(messageBody)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            // APPLYING THEME COLOR:
            .setColor(ContextCompat.getColor(this, R.color.primary_green))
            .setCategory(NotificationCompat.CATEGORY_ALARM)

        notificationManager.notify(notificationId, notificationBuilder.build())
    }

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.d(TAG, "New Device FCM Token: $token")
        // NOTE: You should send this token to your Render backend
        // via ApiClient.apiService.registerDevice(...) so the server can reach this phone.
    }

    companion object {
        private const val TAG = "MyFirebaseMsgService"
    }
}
