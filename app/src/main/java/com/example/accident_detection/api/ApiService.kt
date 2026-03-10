package com.example.accident_detection.api

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST

interface ApiService {
    @POST("report_accident")
    suspend fun reportAccident(
        @Body payload: AccidentReportPayload
    ): Response<Unit>
}
