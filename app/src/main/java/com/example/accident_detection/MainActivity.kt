package com.example.accident_detection

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.telephony.SmsManager
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.accident_detection.databinding.ActivityMainBinding
import com.google.android.gms.location.*
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

data class UiState(
    val isLoading: Boolean = false,
    val userName: String? = null,
    val hasContacts: Boolean = false
)

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private var currentLocation: Location? = null

    private val _uiState = MutableStateFlow(UiState())
    private val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    private val permissionRequest = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->

        val fineLoc = permissions[Manifest.permission.ACCESS_FINE_LOCATION] ?: false
        val sms = permissions[Manifest.permission.SEND_SMS] ?: false

        if (fineLoc && sms) {

            startLocationUpdates()
            startAccidentDetectionService()
            requestBatteryAndOverlayPermissions()

        } else {

            Toast.makeText(
                this,
                "Location and SMS permissions are mandatory.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {

        super.onCreate(savedInstanceState)

        binding = ActivityMainBinding.inflate(layoutInflater)

        setContentView(binding.root)

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)

        setupClickListeners()

        observeUiState()

        checkAndRequestPermissions()
    }

    override fun onResume() {

        super.onResume()

        checkContactStatus()
    }

    private fun setupClickListeners() {

        binding.btnAddContact.setOnClickListener {

            startActivity(Intent(this, EmergencyContactActivity::class.java))
        }

        binding.btnSos.setOnClickListener {

            lifecycleScope.launch {

                handleSosClick()
            }
        }

        binding.ivSettings.setOnClickListener {

            startActivity(Intent(this, SettingsActivity::class.java))
        }
    }

    private fun observeUiState() {

        lifecycleScope.launch {

            repeatOnLifecycle(Lifecycle.State.STARTED) {

                uiState.collect { state ->

                    binding.progressBar.visibility =
                        if (state.isLoading) View.VISIBLE else View.GONE

                    binding.btnSos.isEnabled = !state.isLoading

                    binding.tvUserName.text = "Welcome, ${state.userName ?: "User"}"

                    binding.layoutNoContacts.visibility =
                        if (state.hasContacts) View.GONE else View.VISIBLE

                    binding.btnSos.visibility =
                        if (state.hasContacts) View.VISIBLE else View.GONE
                }
            }
        }
    }

    private fun checkContactStatus() {

        val user = auth.currentUser ?: return

        db.collection("users")
            .document(user.uid)
            .get()
            .addOnSuccessListener { doc ->

                if (doc.exists()) {

                    val contacts = doc.get("emergencyContacts") as? List<*>

                    _uiState.update {

                        it.copy(
                            userName = doc.getString("name"),
                            hasContacts = !contacts.isNullOrEmpty()
                        )
                    }

                    if (!contacts.isNullOrEmpty()) {

                        val prefs =
                            getSharedPreferences("OfflineData", Context.MODE_PRIVATE)

                        prefs.edit()
                            .putBoolean("has_cached_contacts", true)
                            .apply()
                    }
                }
            }
    }

    private fun checkAndRequestPermissions() {

        val permissions = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.SEND_SMS,
            Manifest.permission.CALL_PHONE
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {

            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }

        permissionRequest.launch(permissions.toTypedArray())
    }

    private fun requestBatteryAndOverlayPermissions() {

        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {

            if (!pm.isIgnoringBatteryOptimizations(packageName)) {

                val intent =
                    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)

                intent.data = Uri.parse("package:$packageName")

                startActivity(intent)
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {

            if (!Settings.canDrawOverlays(this)) {

                Toast.makeText(
                    this,
                    "Enable 'Display over other apps' for emergency alerts",
                    Toast.LENGTH_LONG
                ).show()

                val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)

                intent.data = Uri.parse("package:$packageName")

                startActivity(intent)
            }
        }
    }

    private fun startAccidentDetectionService() {

        val intent = Intent(this, LocationService::class.java)

        intent.action = LocationService.ACTION_START

        try {

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {

                startForegroundService(intent)

            } else {

                startService(intent)
            }

        } catch (e: Exception) {

            Log.e(TAG, "Service Start Failed: ${e.message}")
        }
    }

    private suspend fun handleSosClick() {

        _uiState.update { it.copy(isLoading = true) }

        val location = try {

            fusedLocationClient
                .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
                .await()

        } catch (e: Exception) {

            currentLocation
        }

        if (location == null) {

            Toast.makeText(this, "GPS not available.", Toast.LENGTH_SHORT).show()

            _uiState.update { it.copy(isLoading = false) }

            return
        }

        triggerEmergencyAlerts(location)
    }

    /**
     * MAIN EMERGENCY LOGIC
     */
    private fun triggerEmergencyAlerts(location: Location) {

        val user = auth.currentUser ?: return

        val mapsLink =
            "https://www.google.com/maps?q=${location.latitude},${location.longitude}"

        val message =
            "🚨 EMERGENCY SOS! I need help. My location: $mapsLink"

        val isOnline = NetworkUtils.isOnline(this)


        if (isOnline) {

            val triggerData = hashMapOf(

                "userId" to user.uid,

                "location" to "${location.latitude},${location.longitude}",

                "timestamp" to com.google.firebase.Timestamp.now(),

                "status" to "ONLINE_TRIGGER"
            )

            db.collection("emergency_triggers")
                .add(triggerData)
                .addOnSuccessListener {

                    Toast.makeText(
                        this,
                        "Online emergency alert sent!",
                        Toast.LENGTH_LONG
                    ).show()

                    _uiState.update { it.copy(isLoading = false) }
                }
                .addOnFailureListener {

                    sendOfflineSms(user.uid, message)
                }

        } else {

            sendOfflineSms(user.uid, message)
        }
    }

    /**
     * OFFLINE SMS SYSTEM
     */
    private fun sendOfflineSms(userId: String, message: String) {

        db.collection("users")
            .document(userId)
            .get()
            .addOnSuccessListener { doc ->

                val contacts =
                    doc.get("emergencyContacts") as? List<Map<String, Any>>

                if (!contacts.isNullOrEmpty()) {

                    contacts.forEachIndexed { index, contact ->

                        val phone = contact["phone"]?.toString() ?: ""

                        if (phone.isNotEmpty()) {

                            sendSMS(phone, message)

                            if (index == 0) {

                                makeCall(phone)
                            }
                        }
                    }

                    Toast.makeText(
                        this,
                        "Offline SMS alerts sent!",
                        Toast.LENGTH_LONG
                    ).show()
                }

                _uiState.update { it.copy(isLoading = false) }
            }
    }

    private fun sendSMS(phone: String, msg: String) {

        try {

            val smsManager: SmsManager =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {

                    this.getSystemService(SmsManager::class.java)

                } else {

                    @Suppress("DEPRECATION")
                    SmsManager.getDefault()
                }

            smsManager.sendTextMessage(phone, null, msg, null, null)

        } catch (e: Exception) {

            Log.e(TAG, "SMS Failed: ${e.message}")
        }
    }

    @SuppressLint("MissingPermission")
    private fun makeCall(phone: String) {

        val hasPermission =
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.CALL_PHONE
            ) == PackageManager.PERMISSION_GRANTED

        if (hasPermission) {

            val intent =
                Intent(Intent.ACTION_CALL, Uri.parse("tel:$phone"))

            startActivity(intent)

        } else {

            val intent =
                Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone"))

            startActivity(intent)
        }
    }

    @SuppressLint("MissingPermission")
    private fun startLocationUpdates() {

        val request =
            LocationRequest.Builder(
                Priority.PRIORITY_BALANCED_POWER_ACCURACY,
                30000
            ).build()

        fusedLocationClient.requestLocationUpdates(
            request,
            object : LocationCallback() {

                override fun onLocationResult(res: LocationResult) {

                    currentLocation = res.lastLocation
                }
            },
            Looper.getMainLooper()
        )
    }

    companion object {

        private const val TAG = "MainActivity"
    }
}

