package com.example.accident_detection

import android.Manifest
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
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
import androidx.core.content.ContextCompat
import com.example.accident_detection.databinding.ActivityEmergencyCountdownBinding
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class EmergencyCountdownActivity : AppCompatActivity() {

    private lateinit var binding: ActivityEmergencyCountdownBinding
    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()
    private var timer: CountDownTimer? = null
    private var ringtone: Ringtone? = null
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val BACKEND_URL = "https://accident-api-r53d.onrender.com"

    companion object {
        private const val TAG = "EmergencyCountdown"
        private const val COUNTDOWN_SECONDS = 30
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        wakeScreenAndBypassLock()
        binding = ActivityEmergencyCountdownBinding.inflate(layoutInflater)
        setContentView(binding.root)

        playAlarm()
        startTimer()

        binding.btnSafe.setOnClickListener { cancelEmergency() }
        binding.btnHelpNow.setOnClickListener {
            Log.d(TAG, "Help Now clicked - manual trigger")
            stopAlarm()
            timer?.cancel()
            triggerEmergencyAlerts()
        }
    }

    private fun wakeScreenAndBypassLock() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val km = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            km.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD or
                        WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun playAlarm() {
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ringtone = RingtoneManager.getRingtone(this, uri)
            ringtone?.play()
        } catch (e: Exception) { Log.e(TAG, "Alarm failed: ${e.message}") }
    }

    private fun stopAlarm() {
        try { ringtone?.stop() } catch (e: Exception) { Log.e(TAG, "Stop alarm failed: ${e.message}") }
    }

    private fun startTimer() {
        binding.progressBar.max = COUNTDOWN_SECONDS
        binding.progressBar.progress = COUNTDOWN_SECONDS

        timer = object : CountDownTimer(COUNTDOWN_SECONDS * 1000L, 1000) {
            override fun onTick(ms: Long) {
                val sec = (ms / 1000).toInt()
                binding.tvTimer.text = sec.toString()
                binding.progressBar.progress = sec
            }
            override fun onFinish() {
                binding.tvTimer.text = "0"
                binding.progressBar.progress = 0
                stopAlarm()
                triggerEmergencyAlerts()
            }
        }.start()
    }

    private fun cancelEmergency() {
        timer?.cancel()
        stopAlarm()
        startService(Intent(this, LocationService::class.java).apply {
            action = LocationService.ACTION_RESET_ALARM
        })
        finish()
    }

    private fun triggerEmergencyAlerts() {
        val lat = intent.getDoubleExtra("LATITUDE", 0.0)
        val lon = intent.getDoubleExtra("LONGITUDE", 0.0)
        Log.d(TAG, "Executing alerts for location: $lat, $lon")
        dispatchAlerts(lat, lon)
    }

    private fun dispatchAlerts(lat: Double, lon: Double) {
        val mapsLink = "https://maps.google.com/?q=$lat,$lon"
        val smsMessage = "🚨 LIVAS EMERGENCY! Accident detected. Live location: $mapsLink"

        // 1. Immediate Cloud Sync (Background)
        if (isOnline()) {
            callBackend(lat, lon)
            saveToFirestore(lat, lon)
        }

        // 2. Critical Local Action: SMS & CALL
        executeLocalAlerts(smsMessage)
    }

    private fun executeLocalAlerts(message: String) {
        val user = auth.currentUser
        if (user != null) {
            db.collection("users").document(user.uid).get(Source.DEFAULT)
                .addOnSuccessListener { doc ->
                    val contacts = doc.get("emergencyContacts") as? List<Map<String, Any>>
                    if (!contacts.isNullOrEmpty()) {
                        contacts.forEachIndexed { index, contact ->
                            val phone = contact["phone"]?.toString() ?: ""
                            if (phone.isNotEmpty()) {
                                sendSMS(phone, message)
                                if (index == 0) makeCall(phone)
                            }
                        }
                    } else { fallbackToCachedAlerts(message) }
                    finishAndReset()
                }
                .addOnFailureListener { fallbackToCachedAlerts(message) }
        } else { fallbackToCachedAlerts(message) }
    }

    private fun fallbackToCachedAlerts(message: String) {
        val json = getSharedPreferences("OfflineData", Context.MODE_PRIVATE).getString("cached_contacts", null)
        if (json != null) {
            try {
                val array = JSONArray(json)
                for (i in 0 until array.length()) {
                    val phone = array.getJSONObject(i).optString("phone")
                    if (phone.isNotEmpty()) {
                        sendSMS(phone, message)
                        if (i == 0) makeCall(phone)
                    }
                }
            } catch (e: Exception) { Log.e(TAG, "Offline alert failed: ${e.message}") }
        }
        finishAndReset()
    }

    private fun sendSMS(phone: String, msg: String) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED) {
            try {
                val smsManager: SmsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    getSystemService(SmsManager::class.java)
                } else { @Suppress("DEPRECATION") SmsManager.getDefault() }
                smsManager.sendTextMessage(phone, null, msg, null, null)
                Log.d(TAG, "SMS SUCCESS: Sent to $phone")
            } catch (e: Exception) { Log.e(TAG, "SMS ERROR to $phone: ${e.message}") }
        } else { Log.e(TAG, "SMS PERMISSION DENIED") }
    }

    @SuppressLint("MissingPermission")
    private fun makeCall(phone: String) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) {
            try {
                val intent = Intent(Intent.ACTION_CALL, Uri.parse("tel:$phone"))
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(intent)
                Log.d(TAG, "CALL SUCCESS: Initiated to $phone")
            } catch (e: Exception) { Log.e(TAG, "CALL ERROR to $phone: ${e.message}") }
        } else { Log.e(TAG, "CALL PERMISSION DENIED") }
    }

    private fun callBackend(lat: Double, lon: Double) {
        val user = auth.currentUser ?: return
        scope.launch(Dispatchers.IO) {
            try {
                val payload = JSONObject().apply {
                    put("userId", user.uid)
                    put("name", user.displayName ?: "Livas User")
                    put("latitude", lat)
                    put("longitude", lon)
                    put("timestamp", System.currentTimeMillis())
                }
                postJson("$BACKEND_URL/accident", payload)
            } catch (e: Exception) { Log.e(TAG, "Backend sync failed") }
        }
    }

    private fun postJson(urlString: String, payload: JSONObject): String {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Content-Type", "application/json")
            doOutput = true
            connectTimeout = 15_000
        }
        return try {
            conn.outputStream.use { it.write(payload.toString().toByteArray()) }
            conn.inputStream.bufferedReader().readText()
        } finally { conn.disconnect() }
    }

    private fun saveToFirestore(lat: Double, lon: Double) {
        val user = auth.currentUser ?: return
        db.collection("emergency_triggers").add(hashMapOf(
            "userId" to user.uid,
            "latitude" to lat,
            "longitude" to lon,
            "timestamp" to com.google.firebase.Timestamp.now()
        ))
    }

    private fun isOnline(): Boolean {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun finishAndReset() {
        startService(Intent(this, LocationService::class.java).apply {
            action = LocationService.ACTION_RESET_ALARM
        })
        finish()
    }

    override fun onDestroy() {
        super.onDestroy()
        timer?.cancel()
        stopAlarm()
        scope.cancel()
    }
}
