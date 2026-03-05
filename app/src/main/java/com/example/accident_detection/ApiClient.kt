package com.example.accident_detection

import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object ApiClient {

    // Added trailing slash / (Crucial for Retrofit)
    private const val BASE_URL = "https://accident-api-r53d.onrender.com/"

    // Custom OkHttpClient to handle Render's "Cold Starts" and Offline logging
    private val okHttpClient: OkHttpClient by lazy {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BODY
        }

        OkHttpClient.Builder()
            .addInterceptor(logging)
            .connectTimeout(60, TimeUnit.SECONDS) // Increased for Render wake-up
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    // Creates a single, reusable instance of Retrofit
    private val retrofit: Retrofit by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient) // Using our custom client
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }

    // Creates a single, reusable instance of our ApiService
    val apiService: ApiService by lazy {
        retrofit.create(ApiService::class.java)
    }
}