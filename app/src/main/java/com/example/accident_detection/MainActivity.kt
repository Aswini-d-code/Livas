package com.example.accident_detection

import android.Manifest
import android.content.*
import android.content.pm.PackageManager
import android.location.Location
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.accident_detection.databinding.ActivityMainBinding
import com.example.accident_detection.services.SmsSender
import com.github.mikephil.charting.charts.LineChart
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.Timestamp
import org.json.JSONArray
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var mapView: MapView
    private lateinit var lineChart: LineChart
    private val speedEntries = mutableListOf<Entry>()
    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()
    private val smsSender by lazy { SmsSender(this) }

    private val locationReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val speed = intent?.getFloatExtra("SPEED", 0f) ?: 0f
            val lat = intent?.getDoubleExtra("LAT", 0.0) ?: 0.0
            val lon = intent?.getDoubleExtra("LON", 0.0) ?: 0.0
            updateDashboard(speed, lat, lon)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        Configuration.getInstance().load(this, getSharedPreferences("osmdroid", Context.MODE_PRIVATE))

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupToolbar()
        setupDashboardUI()
        setupBottomNavigation()
        setupRecentTrips()
        setupOSM()
        setupChart()

        if (auth.currentUser == null) {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
        }

        LocalBroadcastManager.getInstance(this).registerReceiver(locationReceiver, IntentFilter(LocationService.ACTION_SPEED_UPDATE))
    }

    private fun setupToolbar() {
        setSupportActionBar(binding.toolbar)
        supportActionBar?.title = "Livas"
    }

    private fun setupDashboardUI() {
        binding.switchMonitoring.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked) {
                binding.tvMonitoringStatus.text = "Monitoring: ON"
                binding.tvMonitoringStatus.setTextColor(ContextCompat.getColor(this, R.color.primary_green))
                startMonitoringService()
            } else {
                binding.tvMonitoringStatus.text = "Monitoring: OFF"
                binding.tvMonitoringStatus.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
                stopMonitoringService()
            }
        }
    }

    private fun setupOSM() {
        mapView = binding.mapView
        mapView.setTileSource(TileSourceFactory.MAPNIK)
        mapView.zoomController.setVisibility(CustomZoomButtonsController.Visibility.ALWAYS)
        mapView.setMultiTouchControls(true)

        val mapController = mapView.controller
        mapController.setZoom(15.0)
        val startPoint = GeoPoint(12.9716, 77.5946)
        mapController.setCenter(startPoint)

        val startMarker = Marker(mapView)
        startMarker.position = startPoint
        startMarker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
        startMarker.title = "Current Location"
        mapView.overlays.add(startMarker)
    }

    private fun setupChart() {
        lineChart = binding.speedChart
        lineChart.description.isEnabled = false
        lineChart.setTouchEnabled(true)
        lineChart.setDrawGridBackground(false)
        lineChart.xAxis.setDrawGridLines(false)
        lineChart.axisLeft.setDrawGridLines(false)

        val dataSet = LineDataSet(speedEntries, "Speed")
        dataSet.color = ContextCompat.getColor(this, R.color.primary_green)
        dataSet.setDrawCircles(false)
        dataSet.mode = LineDataSet.Mode.CUBIC_BEZIER
        dataSet.lineWidth = 3f

        lineChart.data = LineData(dataSet)
        lineChart.invalidate()
    }

    private fun updateDashboard(speed: Float, lat: Double, lon: Double) {
        binding.tvCurrentSpeed.text = String.format("%.0f", speed)

        val newEntry = Entry(speedEntries.size.toFloat(), speed)
        speedEntries.add(newEntry)
        if (speedEntries.size > 20) speedEntries.removeAt(0)

        val dataSet = LineDataSet(speedEntries, "Speed (km/h)")
        dataSet.color = ContextCompat.getColor(this, R.color.primary_green)
        dataSet.setDrawCircles(false)
        dataSet.mode = LineDataSet.Mode.CUBIC_BEZIER
        dataSet.lineWidth = 2f
        lineChart.data = LineData(dataSet)
        lineChart.invalidate()

        val currentPoint = GeoPoint(lat, lon)
        mapView.controller.setCenter(currentPoint)
        mapView.overlays.filterIsInstance<Marker>().forEach { it.position = currentPoint }
        mapView.invalidate()
    }

    private fun setupRecentTrips() {
        binding.rvRecentTrips.layoutManager = LinearLayoutManager(this)
    }

    private fun setupBottomNavigation() {
        binding.bottomNavigation.selectedItemId = R.id.nav_home
        binding.bottomNavigation.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home -> true
                R.id.nav_analytics -> {
                    startActivity(Intent(this, AnalyticsActivity::class.java))
                    false
                }
                R.id.nav_history -> {
                    startActivity(Intent(this, HistoryActivity::class.java))
                    false
                }
                R.id.nav_profile -> {
                    startActivity(Intent(this, SettingsActivity::class.java))
                    false
                }
                else -> false
            }
        }
    }

    /**
     * STEP 1: Main entry point for Emergency Alerts
     * Handles both ONLINE (Firestore) and OFFLINE (SMS + Call) scenarios.
     */
    private fun triggerEmergencyAlerts(location: Location) {
        val user = auth.currentUser ?: return

        // STEP 2: Check internet connection
        val isOnline = NetworkUtils.isOnline(this)

        val mapsLink = "https://www.google.com/maps?q=${location.latitude},${location.longitude}"
        
        // SMS Format requirement met here
        val message = "🚨 EMERGENCY SOS!\n\nI need help.\n\nMy location:\n$mapsLink\n\nPlease come immediately."

        if (isOnline) {
            // STEP 3: IF INTERNET AVAILABLE
            val triggerData = hashMapOf(
                "userId" to user.uid,
                "location" to "${location.latitude},${location.longitude}",
                "timestamp" to Timestamp.now(),
                "status" to "ONLINE_TRIGGER"
            )

            db.collection("emergency_triggers")
                .add(triggerData)
                .addOnSuccessListener {
                    Toast.makeText(this, "Online emergency alert sent!", Toast.LENGTH_LONG).show()
                }
                .addOnFailureListener {
                    // Fallback to offline if Firestore write fails
                    sendOfflineSmsAndCall(message)
                }
        } else {
            // STEP 4: IF INTERNET NOT AVAILABLE
            sendOfflineSmsAndCall(message)
        }
    }

    /**
     * Handles sending SMS to all cached contacts and calling the primary one.
     */
    private fun sendOfflineSmsAndCall(message: String) {
        val json = getSharedPreferences("OfflineData", Context.MODE_PRIVATE).getString("cached_contacts", null)
        if (json != null) {
            try {
                val contacts = JSONArray(json)
                if (contacts.length() > 0) {
                    // First contact
                    val firstContact = contacts.getJSONObject(0)
                    val firstPhone = firstContact.optString("phone")
                    
                    if (firstPhone.isNotEmpty()) {
                        // Send SMS
                        smsSender.sendEmergencySms(firstPhone, message)
                        // Make Call
                        makeEmergencyCall(firstPhone)
                    }

                    // Send SMS to remaining contacts
                    for (i in 1 until contacts.length()) {
                        val phone = contacts.getJSONObject(i).optString("phone")
                        if (phone.isNotEmpty()) {
                            smsSender.sendEmergencySms(phone, message)
                        }
                    }
                }
            } catch (e: Exception) {
                Toast.makeText(this, "Offline Alert Error: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(this, "No emergency contacts found!", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Initiates an automatic phone call to the primary contact.
     */
    private fun makeEmergencyCall(phoneNumber: String) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) {
            val callIntent = Intent(Intent.ACTION_CALL)
            callIntent.data = Uri.parse("tel:$phoneNumber")
            startActivity(callIntent)
        } else {
            // If permission not granted, fallback to dialer
            val dialIntent = Intent(Intent.ACTION_DIAL)
            dialIntent.data = Uri.parse("tel:$phoneNumber")
            startActivity(dialIntent)
        }
    }

    private fun startMonitoringService() {
        val intent = Intent(this, LocationService::class.java)
        intent.action = LocationService.ACTION_START
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
    }

    private fun stopMonitoringService() {
        val intent = Intent(this, LocationService::class.java)
        intent.action = LocationService.ACTION_STOP
        startService(intent)
    }

    override fun onResume() {
        super.onResume()
        mapView.onResume()
    }

    override fun onPause() {
        super.onPause()
        mapView.onPause()
    }

    override fun onDestroy() {
        super.onDestroy()
        LocalBroadcastManager.getInstance(this).unregisterReceiver(locationReceiver)
    }
}
