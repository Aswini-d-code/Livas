package com.example.accident_detection

import com.google.firebase.firestore.FirebaseFirestore

object FirebaseHelper {

    fun sendAccidentAlert(lat: Double, lon: Double) {

        val db = FirebaseFirestore.getInstance()

        val data = hashMapOf(
            "latitude" to lat,
            "longitude" to lon,
            "timestamp" to System.currentTimeMillis()
        )

        db.collection("accidents")
            .add(data)
    }
}