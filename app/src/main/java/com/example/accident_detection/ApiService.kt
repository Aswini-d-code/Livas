package com.example.accident_detection

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST

/**
 * Updated to support Coroutines and Online/Offline state handling.
 */
interface ApiService {

    // Removed leading slash to prevent URL resolution issues
    // Using 'suspend' for Coroutine support (won't block UI thread)
    @POST("register_device")
    suspend fun registerDevice(
        @Body payload: RegisterPayload
    ): Response<GenericApiResponse>

    // For sending an accident alert
    // Changed Call<Void> to Response<Unit> for better error handling
    @POST("alert")
    suspend fun sendAlert(
        @Body payload: AccidentPayload
    ): Response<Unit>
}