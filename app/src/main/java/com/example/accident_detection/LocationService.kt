package com.example.accident_detection

import android.app.*
import android.content.*
import android.hardware.*
import android.location.Location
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

    // ✅ Track current coordinates to fix the 0,0 bug
    private var currentLatitude: Double = 0.0
    private var currentLongitude: Double = 0.0

    private var speedDropDetected = false
    private var impactDetected = false
    private var suddenDeclineDetected = false

    // ─── THRESHOLDS ────────────────────────────────────────────────────────────
    private val IMPACT_THRESHOLD = 5.0f
    private val SPEED_DROP_THRESHOLD = 5.0f
    private val DECEL_THRESHOLD = 5.0f

    companion object {
        const val ACTION_START = "ACTION_START"
        const val ACTION_STOP = "ACTION_STOP"
        const val ACTION_RESET_ALARM = "ACTION_RESET_ALARM"

        const val NOTIFICATION_CHANNEL_ID = "location_service_channel"
        const val EMERGENCY_CHANNEL_ID = "emergency_alert_channel"

        const val NOTIFICATION_ID = 1
        const val EMERGENCY_NOTIFICATION_ID = 2

        private const val TAG = "LocationService"
    }

    override fun onCreate() {
        super.onCreate()

        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "AccidentDetection::WakeLock"
        )
        wakeLock?.acquire(10 * 60 * 1000L)

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        locationCallback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.lastLocation?.let {
                    // ✅ Store the latest coordinates
                    currentLatitude = it.latitude
                    currentLongitude = it.longitude
                    checkSpeedCondition(it)
                }
            }
        }

        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)

            val serviceChannel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                "Safety Tracking",
                NotificationManager.IMPORTANCE_LOW
            )

            val emergencyChannel = NotificationChannel(
                EMERGENCY_CHANNEL_ID,
                "Emergency Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                enableVibration(true)
                enableLights(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }

            manager.createNotificationChannel(serviceChannel)
            manager.createNotificationChannel(emergencyChannel)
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
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.cancel(EMERGENCY_NOTIFICATION_ID)
                Log.d(TAG, "Alarm reset — monitoring resumed")
            }
        }
        return START_STICKY
    }

    private fun startForegroundWithNotification() {
        val notification = NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setContentTitle("Accident Detection Active")
            .setContentText("Monitoring your safety in background...")
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        startForeground(NOTIFICATION_ID, notification)
    }

    private fun startSensorMonitoring() {
        accelerometer?.let {
            sensorManager.registerListener(
                this,
                it,
                SensorManager.SENSOR_DELAY_NORMAL
            )
        }
    }

    private fun checkSpeedCondition(location: Location) {
        val currentSpeed = location.speed
        val speedDrop = lastSpeed - currentSpeed

        if (lastSpeed > 2f && speedDrop > SPEED_DROP_THRESHOLD) {
            Log.d(TAG, "Speed drop detected: $lastSpeed → $currentSpeed m/s")
            speedDropDetected = true
            checkFinalAccidentRule()
        }

        lastSpeed = currentSpeed
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
            val currentG = sqrt(
                (event.values[0] * event.values[0] +
                        event.values[1] * event.values[1] +
                        event.values[2] * event.values[2]).toDouble()
            ).toFloat()

            val netForce = currentG - 9.8f

            if (netForce > IMPACT_THRESHOLD) {
                Log.d(TAG, "Impact detected: $netForce G")
                impactDetected = true
                checkFinalAccidentRule()
            }

            if (abs(currentG - lastAcceleration) > DECEL_THRESHOLD) {
                Log.d(TAG, "Sudden deceleration: ${abs(currentG - lastAcceleration)} G")
                suddenDeclineDetected = true
                checkFinalAccidentRule()
            }

            lastAcceleration = currentG
        }
    }

    private fun checkFinalAccidentRule() {
        if (isAlarmActive) return

        var conditions = 0
        if (speedDropDetected) conditions++
        if (impactDetected) conditions++
        if (suddenDeclineDetected) conditions++

        if (conditions >= 2) {
            isAlarmActive = true
            Log.d(TAG, "ACCIDENT DETECTED — triggering emergency countdown")
            triggerEmergencyCountdown()
            // conditions are reset upon start of countdown to allow fresh detection if reset
            resetConditions()
        }
    }

    private fun triggerEmergencyCountdown() {
        val activityIntent = Intent(this, EmergencyCountdownActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            // ✅ FIX: Pass the real coordinates to the Activity
            putExtra("LATITUDE", currentLatitude)
            putExtra("LONGITUDE", currentLongitude)
        }

        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            activityIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // ✅ IMPROVEMENT: Use AlarmManager for high reliability even if phone is idle
        val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                System.currentTimeMillis() + 100,
                pendingIntent
            )
        } else {
            alarmManager.setExact(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + 100, pendingIntent)
        }

        // Fire the full-screen notification as backup and for UI
        val notification = NotificationCompat.Builder(this, EMERGENCY_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setContentTitle("⚠️ ACCIDENT DETECTED!")
            .setContentText("Tap to cancel. Emergency alert in 30 seconds.")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setFullScreenIntent(pendingIntent, true)
            .setAutoCancel(false)
            .setOngoing(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(EMERGENCY_NOTIFICATION_ID, notification)

        try {
            startActivity(activityIntent)
        } catch (e: Exception) {
            Log.d(TAG, "Direct startActivity blocked - Notification/Alarm will handle it")
        }
    }

    private fun resetConditions() {
        speedDropDetected = false
        impactDetected = false
        suddenDeclineDetected = false
    }

    private fun startLocationUpdates() {
        val request = LocationRequest.Builder(
            Priority.PRIORITY_HIGH_ACCURACY,
            5000
        ).build()

        try {
            fusedLocationClient.requestLocationUpdates(
                request,
                locationCallback,
                Looper.getMainLooper()
            )
        } catch (e: SecurityException) {
            Log.e(TAG, "Location permission missing: ${e.message}")
            stopSelf()
        }
    }

    private fun stopLocationService() {
        fusedLocationClient.removeLocationUpdates(locationCallback)
        sensorManager.unregisterListener(this)
        if (wakeLock?.isHeld == true) wakeLock?.release()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        if (wakeLock?.isHeld == true) wakeLock?.release()

        // Attempt to restart if not explicitly stopped
        if (isAlarmActive || !speedDropDetected) {
            val restartIntent = Intent(applicationContext, LocationService::class.java).apply {
                action = ACTION_START
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                applicationContext.startForegroundService(restartIntent)
            } else {
                applicationContext.startService(restartIntent)
            }
        }
    }
}