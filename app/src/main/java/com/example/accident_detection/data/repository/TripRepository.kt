package com.example.accident_detection.data.repository

import android.content.Context
import android.util.Log
import com.example.accident_detection.data.local.AppDatabase
import com.example.accident_detection.data.local.entities.*
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

class TripRepository(context: Context) {
    private val db = AppDatabase.getDatabase(context)
    private val firestore = FirebaseFirestore.getInstance()

    suspend fun insertTrip(trip: TripLog): Long = db.tripDao().insertTrip(trip)

    suspend fun insertSpeedLog(speedLog: SpeedLog) = db.tripDao().insertSpeedLog(speedLog)

    suspend fun insertAccident(accident: AccidentEvent) = db.tripDao().insertAccident(accident)

    suspend fun insertWarning(warning: WarningAlert) = db.tripDao().insertWarning(warning)

    suspend fun syncData() {
        try {
            // Sync Trips
            val unsyncedTrips = db.tripDao().getUnsyncedTrips()
            for (trip in unsyncedTrips) {
                firestore.collection("trips").add(trip).await()
                db.tripDao().updateTrip(trip.copy(isSynced = true))
            }

            // Sync Speed Logs
            val unsyncedSpeeds = db.tripDao().getUnsyncedSpeedLogs()
            for (speed in unsyncedSpeeds) {
                firestore.collection("speed_logs").add(speed).await()
                db.tripDao().updateSpeedLog(speed.copy(isSynced = true))
            }

            // Sync Accidents
            val unsyncedAccidents = db.tripDao().getUnsyncedAccidents()
            for (accident in unsyncedAccidents) {
                firestore.collection("accidents").add(accident).await()
                db.tripDao().updateAccident(accident.copy(isSynced = true))
            }

            // Sync Warnings
            val unsyncedWarnings = db.tripDao().getUnsyncedWarnings()
            for (warning in unsyncedWarnings) {
                firestore.collection("warnings").add(warning).await()
                db.tripDao().updateWarning(warning.copy(isSynced = true))
            }
        } catch (e: Exception) {
            Log.e("Sync", "Error syncing data: ${e.message}")
        }
    }
}
