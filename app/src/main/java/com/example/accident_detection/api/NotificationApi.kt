package com.example.accident_detection.api

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST
import retrofit2.http.Path

/**
 * Data class for the accident request.
 * Designed for both Online (API) and Offline (Room Database) storage.
 */
data class AccidentRequestBody(
    val userId: String,
    val name: String,
    val lat: Double,
    val lon: Double
)

interface NotificationApi {

    /**
     * Sends the accident data to the Python server.
     * Note: If offline, the NetworkModule Interceptor will handle the caching.
     */
    @POST("accident")
    suspend fun reportAccident(
        @Body body: AccidentRequestBody
    ): Response<AccidentReportResponse>

    /**
     * Triggers the emergency alerts (SMS/Call logic on server).
     * Path parameter 'accidentId' is required.
     */
    @POST("trigger_alerts/{accident_id}")
    suspend fun triggerAlerts(
        @Path("accident_id") accidentId: String
    ): Response<Unit>
}