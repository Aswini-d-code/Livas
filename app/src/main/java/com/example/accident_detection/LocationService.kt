package com.example.accident_detection

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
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

    private var speedDropDetected = false
    private var impactDetected = false
    private var suddenDeclineDetected = false

    // Thresholds
    private val IMPACT_THRESHOLD = 15.0f
    private val SPEED_DROP_THRESHOLD = 0.0f
    private val DECEL_THRESHOLD = 5.0f

    companion object {
        const val ACTION_START = "ACTION_START"
        const val ACTION_STOP = "ACTION_STOP"
        const val NOTIFICATION_CHANNEL_ID = "location_service_channel"
        const val EMERGENCY_CHANNEL_ID = "emergency_alert_channel"
        const val NOTIFICATION_ID = 1
        const val EMERGENCY_NOTIFICATION_ID = 2
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF || intent?.action == Intent.ACTION_SCREEN_ON) {
                sensorManager.unregisterListener(this@LocationService)
                startSensorMonitoring()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()

        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "AccidentDetection::WakeLock")
        wakeLock?.acquire()

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        registerReceiver(screenReceiver, filter)

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        locationCallback = object : LocationCallback() {
            override fun onLocationResult(locationResult: LocationResult) {
                locationResult.lastLocation?.let { checkSpeedCondition(it) }
            }
        }

        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val serviceChannel = NotificationChannel(NOTIFICATION_CHANNEL_ID, "Safety Tracking", NotificationManager.IMPORTANCE_LOW)
            val emergencyChannel = NotificationChannel(EMERGENCY_CHANNEL_ID, "Emergency Alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Critical alerts for accident detection"
                enableVibration(true)
                setBypassDnd(true)
            }
            manager?.createNotificationChannel(serviceChannel)
            manager?.createNotificationChannel(emergencyChannel)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "ACTION_RESET_ALARM") {
            isAlarmActive = false
            resetConditions()
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(EMERGENCY_NOTIFICATION_ID)
            return START_STICKY
        }

        when (intent?.action) {
            ACTION_START -> {
                startLocationUpdates()
                startSensorMonitoring()
            }
            ACTION_STOP -> stopLocationService()
        }
        return START_STICKY
    }

    private fun startSensorMonitoring() {
        accelerometer?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
    }

    private fun checkSpeedCondition(location: Location) {
        val currentSpeed = location.speed
        if ((lastSpeed - currentSpeed) > SPEED_DROP_THRESHOLD) {
            speedDropDetected = true
            checkFinalAccidentRule()
        }
        lastSpeed = currentSpeed
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
            val currentG = sqrt((event.values[0] * event.values[0] +
                    event.values[1] * event.values[1] +
                    event.values[2] * event.values[2]).toDouble()).toFloat()

            if (currentG > IMPACT_THRESHOLD) {
                impactDetected = true
                checkFinalAccidentRule()
            }

            if (abs(currentG - lastAcceleration) > DECEL_THRESHOLD) {
                suddenDeclineDetected = true
                checkFinalAccidentRule()
            }
            lastAcceleration = currentG
        }
    }

    private fun checkFinalAccidentRule() {
        if (isAlarmActive) return

        var conditionsMet = 0
        if (speedDropDetected) conditionsMet++
        if (impactDetected) conditionsMet++
        if (suddenDeclineDetected) conditionsMet++

        if (conditionsMet >= 2) {
            isAlarmActive = true
            triggerEmergencyCountdown()
            resetConditions()
        }
    }

    private fun triggerEmergencyCountdown() {
        val intent = Intent(this, EmergencyCountdownActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }

        val pendingIntent = PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, EMERGENCY_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setContentTitle("ACCIDENT DETECTED!")
            .setContentText("Emergency countdown active. Screen will wake up.")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setFullScreenIntent(pendingIntent, true) // Force pop-up
            .setAutoCancel(true)
            .setOngoing(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)

        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(EMERGENCY_NOTIFICATION_ID, builder.build())

        // Launch the activity directly as well
        startActivity(intent)
    }

    private fun resetConditions() {
        speedDropDetected = false
        impactDetected = false
        suddenDeclineDetected = false
    }

    private fun startLocationUpdates() {
        val notification = NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setContentTitle("Accident Detection Active")
            .setContentText("Monitoring sensors in background...")
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        val locationRequest = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 5000)
            .setMinUpdateIntervalMillis(2000).build()
        try {
            fusedLocationClient.requestLocationUpdates(locationRequest, locationCallback, Looper.getMainLooper())
        } catch (e: SecurityException) { stopSelf() }
    }

    private fun stopLocationService() {
        fusedLocationClient.removeLocationUpdates(locationCallback)
        sensorManager.unregisterListener(this)
        try { unregisterReceiver(screenReceiver) } catch (e: Exception) {}
        if (wakeLock?.isHeld == true) wakeLock?.release()
        isAlarmActive = false
        stopSelf()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        if (wakeLock?.isHeld == true) wakeLock?.release()
        super.onDestroy()
        stopLocationService()
    }
}