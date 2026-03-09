package com.example.accident_detection

import android.Manifest
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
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
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.accident_detection.api.AccidentRequestBody
import com.example.accident_detection.api.NetworkModule
import com.example.accident_detection.data.local.AppDatabase
import com.example.accident_detection.data.local.entities.AccidentEvent
import com.example.accident_detection.databinding.ActivityEmergencyCountdownBinding
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONArray

class EmergencyCountdownActivity : AppCompatActivity() {

    private lateinit var binding: ActivityEmergencyCountdownBinding
    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()
    private var timer: CountDownTimer? = null
    private var ringtone: Ringtone? = null

    private var lat: Double = 0.0
    private var lon: Double = 0.0

    companion object {
        private const val TAG = "EmergencyCountdown"
        private const val COUNTDOWN_SECONDS = 30
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        wakeScreenAndBypassLock()
        binding = ActivityEmergencyCountdownBinding.inflate(layoutInflater)
        setContentView(binding.root)

        lat = intent.getDoubleExtra("LATITUDE", 0.0)
        lon = intent.getDoubleExtra("LONGITUDE", 0.0)

        playAlarm()
        startTimer()

        binding.btnSafe.setOnClickListener { cancelEmergency() }
        binding.btnHelpNow.setOnClickListener {
            stopAlarm()
            timer?.cancel()
            executeFullyAutomaticAlerts(isTimerExpired = false)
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
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                ringtone?.audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            }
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
                executeFullyAutomaticAlerts(isTimerExpired = true)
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

    private fun executeFullyAutomaticAlerts(isTimerExpired: Boolean) {
        val routingLink = "https://www.google.com/maps/dir/?api=1&destination=$lat,$lon"
        val status = if (isTimerExpired) "AUTOMATIC (NO RESPONSE)" else "MANUAL TRIGGER"
        val userSms = "🚨 LIVAS EMERGENCY ($status)! Accident at live location. Routing: $routingLink"

        if (isOnline()) {
            reportToBackend(lat, lon)
        }

        sendSmsToContacts(userSms)
        
        if (isTimerExpired) {
            sendSmsToAuthorities(lat, lon, routingLink)
        }

        saveAccidentToLocalHistory()

        finishAndReset()
    }

    private fun reportToBackend(lat: Double, lon: Double) {
        val user = auth.currentUser ?: return
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val api = NetworkModule.getApi(this@EmergencyCountdownActivity)
                val response = api.reportAccident(AccidentRequestBody(user.uid, user.displayName ?: "User", lat, lon))
                if (response.isSuccessful) {
                    response.body()?.accidentId?.let { api.triggerAlerts(it) }
                }
            } catch (e: Exception) { Log.e(TAG, "Backend failed") }
        }
    }

    private fun sendSmsToContacts(message: String) {
        val user = auth.currentUser
        if (user != null) {
            db.collection("users").document(user.uid).get(Source.DEFAULT)
                .addOnSuccessListener { doc ->
                    val contacts = doc.get("emergencyContacts") as? List<Map<String, Any>>
                    contacts?.take(2)?.forEach { contact ->
                        val phone = contact["phone"]?.toString() ?: ""
                        if (phone.isNotEmpty()) sendHardwareSms(phone, message)
                    }
                }
                .addOnFailureListener { sendSmsFromCache(message) }
        } else { sendSmsFromCache(message) }
    }

    private fun sendSmsFromCache(message: String) {
        val json = getSharedPreferences("OfflineData", Context.MODE_PRIVATE).getString("cached_contacts", null)
        if (json != null) {
            val array = JSONArray(json)
            for (i in 0 until minOf(array.length(), 2)) {
                val phone = array.getJSONObject(i).optString("phone")
                if (phone.isNotEmpty()) sendHardwareSms(phone, message)
            }
        }
    }

    private fun sendSmsToAuthorities(lat: Double, lon: Double, routingLink: String) {
        val hospitalMsg = "🚨 LIVAS ACCIDENT ALERT: Routing to victim: $routingLink. PLEASE REPLY 'YES' IF ADMITTED OR 'NO' IF NOT."
        val policeMsg = "EMERGENCY: Accident reported at $lat, $lon. Routing: $routingLink"
        
        sendHardwareSms("8825597447", hospitalMsg) // Hospital Demo Number
        sendHardwareSms("100", policeMsg)
    }

    private fun sendHardwareSms(phone: String, msg: String) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED) {
            try {
                val sms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) getSystemService(SmsManager::class.java) else SmsManager.getDefault()
                sms.sendTextMessage(phone, null, msg, null, null)
            } catch (e: Exception) { Log.e(TAG, "SMS hardware failure") }
        }
    }
    
    @SuppressLint("MissingPermission")
    private fun makeCall(phone: String) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) {
            try {
                val intent = Intent(Intent.ACTION_CALL, Uri.parse("tel:$phone"))
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(intent)
            } catch (e: Exception) { Log.e(TAG, "CALL ERROR to $phone: ${e.message}") }
        }
    }

    private fun saveAccidentToLocalHistory() {
        val user = auth.currentUser ?: return
        lifecycleScope.launch(Dispatchers.IO) {
            val dbLocal = AppDatabase.getDatabase(this@EmergencyCountdownActivity)
            val event = AccidentEvent(
                userId = user.uid,
                timestamp = System.currentTimeMillis(),
                latitude = lat,
                longitude = lon,
                speedAtImpact = 0f, // Placeholder
                gForce = 0f, // Placeholder
                hospitalStatus = "Alert Sent to Hospital"
            )
            dbLocal.tripDao().insertAccident(event)
            
            db.collection("history").add(event)
        }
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
}
