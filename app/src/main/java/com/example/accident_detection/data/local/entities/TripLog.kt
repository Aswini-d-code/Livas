package com.example.accident_detection.data.local.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "trip_logs")
data class TripLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val startTime: Long,
    val endTime: Long? = null,
    val distance: Double = 0.0,
    val averageSpeed: Double = 0.0,
    val maxSpeed: Double = 0.0,
    val safetyScore: Int = 100,
    val isSynced: Boolean = false
)

@Entity(tableName = "speed_logs")
data class SpeedLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tripId: Long,
    val timestamp: Long,
    val speed: Float,
    val latitude: Double,
    val longitude: Double,
    val isSynced: Boolean = false
)

@Entity(tableName = "accident_events")
data class AccidentEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val timestamp: Long,
    val latitude: Double,
    val longitude: Double,
    val speedAtImpact: Float,
    val gForce: Float,
    val hospitalStatus: String = "Alert Sent", // "Pending", "Admitted", "Not Admitted"
    val isSynced: Boolean = false
)

@Entity(tableName = "warning_alerts")
data class WarningAlert(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val timestamp: Long,
    val type: String,
    val latitude: Double,
    val longitude: Double,
    val isSynced: Boolean = false
)
