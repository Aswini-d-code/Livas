package com.example.accident_detection

import android.app.Application
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings

/**
 * The entry point of the app.
 * Configures the app for both Online and Offline reliability.
 */
class MyApplication : Application() {
    override fun onCreate() {
        super.onCreate()

        try {
            // 1. Initialize Firebase
            FirebaseApp.initializeApp(this)

            // 2. Enable Offline Persistence for Firestore
            val settings = FirebaseFirestoreSettings.Builder()
                .setPersistenceEnabled(true)
                .build()
            FirebaseFirestore.getInstance().firestoreSettings = settings
        } catch (e: Exception) {
            Log.e("MyApplication", "Firebase Initialization Failed: ${e.message}")
        }
    }
}
