package com.example.accident_detection

import com.google.gson.annotations.SerializedName

/**
 * Updated to support Online/Offline reliability.
 * Includes timestamp to track exact accident time during delayed sync.
 */
data class AccidentPayload(
    @SerializedName("userId")
    val userId: String,

    @SerializedName("name")
    val name: String,

    @SerializedName("latitude")
    val latitude: Double?,

    @SerializedName("longitude")
    val longitude: Double?,

    @SerializedName("timestamp")
    val timestamp: Long = System.currentTimeMillis()
)
