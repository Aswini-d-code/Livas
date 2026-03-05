package com.example.accident_detection.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "accidents")
data class AccidentEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val userId: String, // Critical for syncing to the correct Firebase/API account later
    val timestamp: Long,
    val latitude: Double,
    val longitude: Double,
    val gForce: Double,
    val status: String, // "PENDING", "SYNCED", "CANCELLED"
    val address: String? = null
)