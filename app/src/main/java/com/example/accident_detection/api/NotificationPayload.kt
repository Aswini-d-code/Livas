package com.example.accident_detection.api

import com.google.gson.annotations.SerializedName

/**
 * Updated to support Online/Offline Reliability.
 * Includes Location and User Name so the server can send an emergency SMS
 * even if the database lookup is slow.
 */
data class NotificationPayload(
    @SerializedName("userId")
    val userId: String,

    @SerializedName("userName")
    val userName: String? = null,

    @SerializedName("latitude")
    val latitude: Double? = null,

    @SerializedName("longitude")
    val longitude: Double? = null,

    @SerializedName("timestamp")
    val timestamp: Long = System.currentTimeMillis()
)