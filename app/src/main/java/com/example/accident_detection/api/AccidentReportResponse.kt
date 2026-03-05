package com.example.accident_detection.api

import com.google.gson.annotations.SerializedName

/**
 * Updated to support Online/Offline stability.
 * Fields are nullable (?) to prevent crashes during network timeouts or offline states.
 */
data class AccidentReportResponse(
    @SerializedName("accidentId")
    val accidentId: String?,

    @SerializedName("status")
    val status: String?,

    @SerializedName("message")
    val message: String? = null
)