package com.example.accident_detection

import android.Manifest
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CountDownTimer
import android.telephony.SmsManager
import android.util.Log
import android.view.WindowManager
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import com.example.accident_detection.databinding.ActivityEmergencyCountdownBinding
import com.google.android.gms.location.LocationServices
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source

class EmergencyCountdownActivity : AppCompatActivity() {
    private lateinit var binding: ActivityEmergencyCountdownBinding
    private var timer: CountDownTimer? = null
    private var ringtone: Ringtone? = null
    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 1. FORCE SCREEN ON & BYPASS LOCK
        turnScreenOnAndKeyguardOff()

        binding = ActivityEmergencyCountdownBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // 2. Play Alarm
        val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        ringtone = RingtoneManager.getRingtone(this, alarmSound)
        ringtone?.play()

        // 3. 30-Second Auto-Timer
        timer = object : CountDownTimer(30000, 1000) {
            override fun onTick(millis: Long) {
                val secondsRemaining = (millis / 1000).toInt()
                binding.tvTimer.text = secondsRemaining.toString()
                binding.progressBar.progress = secondsRemaining
            }

            override fun onFinish() {
                // NO HUMAN INTERACTION: Trigger logic automatically
                ringtone?.stop()
                triggerEmergencyAlerts()
            }
        }.start()

        binding.btnSafe.setOnClickListener {
            logStatusToBackend("USER_SAFE")
            cancelEmergency()
        }

        binding.btnHelpNow.setOnClickListener {
            timer?.cancel()
            ringtone?.stop()
            triggerEmergencyAlerts()
        }
    }

    private fun turnScreenOnAndKeyguardOff() {
        // This keeps the activity visible and the CPU awake during countdown
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            keyguardManager.requestDismissKeyguard(this, null)
        } else {
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD or
                        WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        // Extra security to ensure screen stays on
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun triggerEmergencyAlerts() {
        val fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)

        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            fusedLocationClient.lastLocation.addOnSuccessListener { location: Location? ->
                // Trigger GitHub/Twilio Backend
                triggerCloudBackend(location)

                // Trigger Local SIM Alerts
                if (isOnline()) {
                    sendAlerts(location, isBackup = true)
                } else {
                    sendAlerts(location, isBackup = false)
                }
            }
        } else {
            sendAlerts(null, false)
        }
    }

    private fun sendAlerts(location: Location?, isBackup: Boolean) {
        val lat = location?.latitude ?: 0.0
        val lon = location?.longitude ?: 0.0
        val googleMapsLink = "https://www.google.com/maps?q=$lat,$lon"
        val message = "EMERGENCY! Accident detected. Location: $googleMapsLink"

        val userId = auth.currentUser?.uid ?: return
        val source = if (isOnline()) Source.DEFAULT else Source.CACHE

        db.collection("users").document(userId).get(source).addOnSuccessListener { document ->
            val contacts = document.get("emergencyContacts") as? List<Map<String, String>>
            contacts?.forEachIndexed { index, contact ->
                val phone = contact["phone"] ?: ""
                if (phone.isNotEmpty()) {
                    if (!isBackup || index == 0) {
                        sendDirectSMS(phone, message)
                        if (index == 0) makeEmergencyCall(phone)
                    }
                }
            }
            finishAlert()
        }.addOnFailureListener { finishAlert() }
    }

    private fun sendDirectSMS(phoneNumber: String, message: String) {
        try {
            val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                getSystemService(SmsManager::class.java)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            }
            smsManager.sendTextMessage(phoneNumber, null, message, null, null)
        } catch (e: Exception) {
            Log.e("Emergency", "SMS Failed: ${e.message}")
        }
    }

    private fun makeEmergencyCall(phoneNumber: String) {
        val intent = Intent(Intent.ACTION_CALL, Uri.parse("tel:$phoneNumber"))
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) {
            startActivity(intent)
        }
    }

    private fun triggerCloudBackend(location: Location?) {
        val userId = auth.currentUser?.uid ?: return
        val crashData = hashMapOf(
            "userId" to userId,
            "latitude" to (location?.latitude ?: 0.0),
            "longitude" to (location?.longitude ?: 0.0),
            "timestamp" to com.google.firebase.Timestamp.now(),
            "status" to "CRITICAL_HELP_SENT"
        )
        // This triggers the Cloud Functions in your GitHub logic
        db.collection("emergency_triggers").add(crashData)
    }

    private fun logStatusToBackend(status: String) {
        val userId = auth.currentUser?.uid ?: return
        db.collection("users").document(userId).update("lastStatus", status)
    }

    private fun cancelEmergency() {
        timer?.cancel()
        ringtone?.stop()
        resetServiceAlarmFlag()
        finish()
    }

    private fun resetServiceAlarmFlag() {
        val intent = Intent(this, LocationService::class.java).apply { action = "ACTION_RESET_ALARM" }
        startService(intent)
    }

    private fun isOnline(): Boolean {
        val connectivityManager = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = connectivityManager.activeNetwork ?: return false
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun finishAlert() {
        resetServiceAlarmFlag()
        finish()
    }

    override fun onDestroy() {
        super.onDestroy()
        timer?.cancel()
        ringtone?.stop()
    }
}