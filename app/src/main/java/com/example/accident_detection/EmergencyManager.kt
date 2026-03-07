package com.example.accident_detection

import android.content.Context
import android.telephony.SmsManager
import android.widget.Toast
// import com.example.accident_detection.NetworkUtils // This line is optional if in the same package

object EmergencyManager {

    fun triggerEmergency(
        context: Context,
        latitude: Double,
        longitude: Double,
        phoneNumber: String
    ) {
        val locationLink = "https://maps.google.com/?q=$latitude,$longitude"

        // This will now find the function correctly
        if (NetworkUtils.isOnline(context)) {
            sendOnlineAlert(context, latitude, longitude)
        } else {
            sendOfflineSMS(context, phoneNumber, locationLink)
        }
    }

    private fun sendOnlineAlert(context: Context, lat: Double, lon: Double) {
        // Ensure you have a FirebaseHelper object created elsewhere
        FirebaseHelper.sendAccidentAlert(lat, lon)
        Toast.makeText(context, "Online alert sent via Cloud", Toast.LENGTH_SHORT).show()
    }

    private fun sendOfflineSMS(context: Context, phoneNumber: String, location: String) {
        val message = "🚨 EMERGENCY! Accident detected. My location: $location"

        try {
            val smsManager = SmsManager.getDefault()
            smsManager.sendTextMessage(phoneNumber, null, message, null, null)
            Toast.makeText(context, "Offline SMS sent via SIM card", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "SMS Failed: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
}