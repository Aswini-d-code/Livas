package com.example.accident_detection.data.network

import com.example.accident_detection.domain.model.AccidentReport
import com.google.gson.annotations.SerializedName
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST

data class AccidentResponse(
    @SerializedName("hospital_name") val hospitalName: String,
    @SerializedName("hospital_phone") val hospitalPhone: String,
    @SerializedName("distance") val distance: String,
    @SerializedName("eta") val eta: String
)

interface AccidentApiService {
    @POST("/report_accident")
    suspend fun reportAccident(@Body report: AccidentReport): Response<AccidentResponse>
}
