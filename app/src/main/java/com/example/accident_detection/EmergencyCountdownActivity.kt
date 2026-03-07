package com.example.accident_detection

import android.Manifest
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
import androidx.core.app.ActivityCompat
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
            timer?.cancel()
            ringtone?.stop()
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
        } catch (e: Exception) {
            Log.e(TAG, "Alarm failed: ${e.message}")
        }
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
                ringtone?.stop()
                triggerEmergencyAlerts()
            }
        }.start()
    }

    private fun cancelEmergency() {
        timer?.cancel()
        ringtone?.stop()
        startService(Intent(this, LocationService::class.java).apply {
            action = LocationService.ACTION_RESET_ALARM
        })
        finish()
    }

    private fun triggerEmergencyAlerts() {
        // ✅ FIX: Instead of re-fetching location (which often returns 0,0),
        // we use the data passed from LocationService via the Intent.
        val lat = intent.getDoubleExtra("LATITUDE", 0.0)
        val lon = intent.getDoubleExtra("LONGITUDE", 0.0)

        dispatchAlerts(lat, lon)
    }

    private fun dispatchAlerts(lat: Double, lon: Double) {
        val mapsLink = "https://maps.google.com/?q=$lat,$lon"
        val smsMessage = "🚨 EMERGENCY! Accident detected. My location: $mapsLink"

        if (isOnline()) {
            Log.d(TAG, "ONLINE — calling backend + Firebase")
            callBackend(lat, lon)
            saveToFirestore(lat, lon)
            fetchContactsAndSendSMS(smsMessage, onlyFirst = true)
        } else {
            Log.d(TAG, "OFFLINE — direct SIM SMS only")
            fetchContactsAndSendSMS(smsMessage, onlyFirst = false)
        }
    }

    private fun callBackend(lat: Double, lon: Double) {
        val user = auth.currentUser ?: return

        scope.launch(Dispatchers.IO) {
            try {
                val payload = JSONObject().apply {
                    put("userId", user.uid)
                    // ✅ FIX: Added "name" field to resolve HTTP 422 error
                    put("name", user.displayName ?: "Accident User")
                    put("latitude", lat)
                    put("longitude", lon)
                    put("timestamp", System.currentTimeMillis())
                }

                Log.d(TAG, "POST $BACKEND_URL/accident | Data: $payload")
                val response = postJson("$BACKEND_URL/accident", payload)

                val json = JSONObject(response)
                val accidentId = json.optString("id").ifEmpty { json.optString("accident_id") }

                if (accidentId.isNotEmpty()) {
                    postJson("$BACKEND_URL/trigger_alerts/$accidentId", JSONObject())
                    withContext(Dispatchers.Main) {
                        Toast.makeText(this@EmergencyCountdownActivity, "✅ Alerts sent!", Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Backend failed: ${e.message}")
            }
        }
    }

    private fun postJson(urlString: String, payload: JSONObject): String {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Content-Type", "application/json")
            doOutput = true
            connectTimeout = 35_000
            readTimeout = 35_000
        }
        return try {
            conn.outputStream.use { it.write(payload.toString().toByteArray()) }
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader().readText()
            } else {
                val err = conn.errorStream?.bufferedReader()?.readText() ?: "Error"
                throw Exception("HTTP ${conn.responseCode}: $err")
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun saveToFirestore(lat: Double, lon: Double) {
        val user = auth.currentUser ?: return
        db.collection("emergency_triggers").add(
            hashMapOf(
                "userId" to user.uid,
                "latitude" to lat,
                "longitude" to lon,
                "timestamp" to com.google.firebase.Timestamp.now(),
                "status" to "EMERGENCY_TRIGGERED"
            )
        )
    }

    private fun fetchContactsAndSendSMS(message: String, onlyFirst: Boolean) {
        val user = auth.currentUser ?: run {
            sendSMSFromCache(message, onlyFirst)
            return
        }

        val source = if (isOnline()) Source.DEFAULT else Source.CACHE

        db.collection("users").document(user.uid)
            .get(source)
            .addOnSuccessListener { doc ->
                val contacts = doc.get("emergencyContacts") as? List<Map<String, Any>>
                if (!contacts.isNullOrEmpty()) {
                    val list = if (onlyFirst) contacts.take(1) else contacts
                    list.forEach { contact ->
                        val phone = contact["phone"]?.toString() ?: ""
                        if (phone.isNotEmpty()) sendSMS(phone, message)
                    }
                } else {
                    sendSMSFromCache(message, onlyFirst)
                }
                finishAndReset()
            }
            .addOnFailureListener {
                sendSMSFromCache(message, onlyFirst)
                finishAndReset()
            }
    }

    private fun sendSMSFromCache(message: String, onlyFirst: Boolean) {
        val json = getSharedPreferences("OfflineData", Context.MODE_PRIVATE)
            .getString("cached_contacts", null) ?: return

        try {
            val array = JSONArray(json)
            val limit = if (onlyFirst) 1 else array.length()
            for (i in 0 until limit) {
                val phone = array.getJSONObject(i).optString("phone")
                if (phone.isNotEmpty()) sendSMS(phone, message)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Cache SMS failed: ${e.message}")
        }
    }

    private fun sendSMS(phone: String, msg: String) {
        try {
            val sms: SmsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                getSystemService(SmsManager::class.java)
            } else {
                @Suppress("DEPRECATION") SmsManager.getDefault()
            }
            sms.sendTextMessage(phone, null, msg, null, null)
        } catch (e: Exception) {
            Log.e(TAG, "SMS failed: ${e.message}")
        }
    }

    private fun isOnline(): Boolean {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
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
        ringtone?.stop()
        scope.cancel()
    }
}