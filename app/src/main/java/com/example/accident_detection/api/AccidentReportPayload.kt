
package com.example.accident_detection.api

import com.google.gson.annotations.SerializedName

/**
 * Data class for the JSON payload sent to the backend when an accident is reported.
 */
data class AccidentReportPayload(
    @SerializedName("lat")
    val lat: Double,

    @SerializedName("lon")
    val lon: Double,

    @SerializedName("timestamp")
    val timestamp: Long,

    @SerializedName("device_id")
    val deviceId: String,

    @SerializedName("status")
    val accidentStatus: String
)
