package com.example.accident_detection

import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.hardware.*
import android.location.Location
import android.media.RingtoneManager
import android.os.*
import android.util.Log
import androidx.core.app.NotificationCompat
import com.google.android.gms.location.*
import kotlin.math.abs
import kotlin.math.sqrt

class LocationService : Service(), SensorEventListener {

    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var locationCallback: LocationCallback
    private lateinit var sensorManager: SensorManager
    private var accelerometer: Sensor? = null
    private var wakeLock: PowerManager.WakeLock? = null

    private var lastSpeed: Float = 0f
    private var lastAcceleration: Float = 0f
    private var isAlarmActive = false

    private var currentLatitude: Double = 0.0
    private var currentLongitude: Double = 0.0

    private var speedDropDetected = false
    private var impactDetected = false
    private var suddenDeclineDetected = false

    // Thresholds
    private val IMPACT_THRESHOLD = 15.0f // Increased for real accidents
    private val SPEED_DROP_THRESHOLD = 8.0f
    private val DECEL_THRESHOLD = 10.0f
    
    // Danger Zones (Hardcoded for demo, usually from backend)
    private val DANGER_ZONES = listOf(
        Pair(12.9716, 77.5946), // Example Zone
        Pair(13.0827, 80.2707)
    )
    private val SPEED_LIMIT_DANGER_ZONE = 11.1f // ~40km/h

    companion object {
        const val ACTION_START = "ACTION_START"
        const val ACTION_STOP = "ACTION_STOP"
        const val ACTION_RESET_ALARM = "ACTION_RESET_ALARM"

        const val NOTIFICATION_CHANNEL_ID = "location_service_channel"
        const val EMERGENCY_CHANNEL_ID = "emergency_alert_channel"
        const val WARNING_CHANNEL_ID = "warning_alert_channel"

        const val NOTIFICATION_ID = 1
        const val EMERGENCY_NOTIFICATION_ID = 2
        const val WARNING_NOTIFICATION_ID = 3

        private const val TAG = "LocationService"
    }

    override fun onCreate() {
        super.onCreate()

        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Livas::WakeLock")
        wakeLock?.acquire(10 * 60 * 1000L)

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        locationCallback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.lastLocation?.let {
                    currentLatitude = it.latitude
                    currentLongitude = it.longitude
                    checkSpeedAndZone(it)
                }
            }
        }

        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            
            val serviceChannel = NotificationChannel(NOTIFICATION_CHANNEL_ID, "Livas Monitoring", NotificationManager.IMPORTANCE_LOW)
            val emergencyChannel = NotificationChannel(EMERGENCY_CHANNEL_ID, "Accident Alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                enableVibration(true)
                setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), null)
            }
            val warningChannel = NotificationChannel(WARNING_CHANNEL_ID, "Safety Warnings", NotificationManager.IMPORTANCE_HIGH).apply {
                enableVibration(true)
            }

            manager?.createNotificationChannel(serviceChannel)
            manager?.createNotificationChannel(emergencyChannel)
            manager?.createNotificationChannel(warningChannel)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                startForegroundWithNotification()
                startLocationUpdates()
                startSensorMonitoring()
            }
            ACTION_STOP -> stopLocationService()
            ACTION_RESET_ALARM -> {
                isAlarmActive = false
                resetConditions()
            }
        }
        return START_STICKY
    }

    private fun startForegroundWithNotification() {
        val notification = NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setContentTitle("Livas Monitoring Active")
            .setContentText("Detecting accidents and safe zones...")
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun startSensorMonitoring() {
        accelerometer?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
    }

    private fun checkSpeedAndZone(location: Location) {
        val currentSpeed = location.speed
        
        // 1. Accident Logic: Speed Drop
        if (lastSpeed > 5f && (lastSpeed - currentSpeed) > SPEED_DROP_THRESHOLD) {
            speedDropDetected = true
            checkAccidentRule()
        }
        lastSpeed = currentSpeed

        // 2. Danger Zone Logic
        for (zone in DANGER_ZONES) {
            val results = FloatArray(1)
            Location.distanceBetween(location.latitude, location.longitude, zone.first, zone.second, results)
            if (results[0] < 200 && currentSpeed > SPEED_LIMIT_DANGER_ZONE) {
                sendDangerZoneWarning()
            }
        }
    }

    private fun sendDangerZoneWarning() {
        val notification = NotificationCompat.Builder(this, WARNING_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("⚠️ DANGER ZONE WARNING")
            .setContentText("High speed in accident-prone area! Please slow down.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(WARNING_NOTIFICATION_ID, notification)
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
            val currentG = sqrt((event.values[0] * event.values[0] + event.values[1] * event.values[1] + event.values[2] * event.values[2]).toDouble()).toFloat()
            val netForce = abs(currentG - 9.8f)

            if (netForce > IMPACT_THRESHOLD) {
                impactDetected = true
                checkAccidentRule()
            }

            if (abs(currentG - lastAcceleration) > DECEL_THRESHOLD) {
                suddenDeclineDetected = true
                checkAccidentRule()
            }
            lastAcceleration = currentG
        }
    }

    private fun checkAccidentRule() {
        if (isAlarmActive) return
        
        // Command: 2 out of 3 conditions must be met
        var count = 0
        if (speedDropDetected) count++
        if (impactDetected) count++
        if (suddenDeclineDetected) count++

        if (count >= 2) {
            isAlarmActive = true
            triggerEmergencyCountdown()
            resetConditions()
        }
    }

    private fun triggerEmergencyCountdown() {
        val activityIntent = Intent(this, EmergencyCountdownActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra("LATITUDE", currentLatitude)
            putExtra("LONGITUDE", currentLongitude)
        }
        val pendingIntent = PendingIntent.getActivity(this, 0, activityIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        val notification = NotificationCompat.Builder(this, EMERGENCY_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setContentTitle("⚠️ POSSIBLE ACCIDENT!")
            .setContentText("Are you safe? 30s countdown started.")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setFullScreenIntent(pendingIntent, true)
            .build()

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(EMERGENCY_NOTIFICATION_ID, notification)
        try { startActivity(activityIntent) } catch (e: Exception) {}
    }

    private fun resetConditions() {
        speedDropDetected = false
        impactDetected = false
        suddenDeclineDetected = false
    }

    private fun startLocationUpdates() {
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 3000).build()
        try {
            fusedLocationClient.requestLocationUpdates(request, locationCallback, Looper.getMainLooper())
        } catch (e: SecurityException) {}
    }

    private fun stopLocationService() {
        fusedLocationClient.removeLocationUpdates(locationCallback)
        sensorManager.unregisterListener(this)
        wakeLock?.let { if (it.isHeld) it.release() }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
    override fun onBind(intent: Intent?): IBinder? = null
}
