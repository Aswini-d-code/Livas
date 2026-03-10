package com.example.accident_detection.domain.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "accident_reports")
data class AccidentReport(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val victimName: String = "User",
    val lat: Double,
    val lon: Double,
    val timestamp: Long,
    val deviceId: String,
    val status: String = "accident_detected",
    val isSynced: Boolean = false
)
