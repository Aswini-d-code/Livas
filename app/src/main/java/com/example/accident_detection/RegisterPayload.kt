package com.example.accident_detection

import com.google.gson.annotations.SerializedName

/**
 * Updated to include FCM Token for push notification support.
 */
data class RegisterPayload(
    @SerializedName("userId")
    val userId: String,

    @SerializedName("name")
    val name: String,

    @SerializedName("fcmToken")
    val fcmToken: String? = null
)
