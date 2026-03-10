package com.example.accident_detection.data.local

import androidx.room.*
import com.example.accident_detection.data.local.entities.*

@Dao
interface TripDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrip(trip: TripLog): Long

    @Update
    suspend fun updateTrip(trip: TripLog)

    @Query("SELECT * FROM trip_logs WHERE isSynced = 0")
    suspend fun getUnsyncedTrips(): List<TripLog>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSpeedLog(speedLog: SpeedLog): Long

    @Update
    suspend fun updateSpeedLog(speedLog: SpeedLog)

    @Query("SELECT * FROM speed_logs WHERE isSynced = 0")
    suspend fun getUnsyncedSpeedLogs(): List<SpeedLog>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAccident(accident: AccidentEvent): Long

    @Update
    suspend fun updateAccident(accident: AccidentEvent)

    @Query("SELECT * FROM accident_events WHERE isSynced = 0")
    suspend fun getUnsyncedAccidents(): List<AccidentEvent>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWarning(warning: WarningAlert): Long

    @Update
    suspend fun updateWarning(warning: WarningAlert)

    @Query("SELECT * FROM warning_alerts WHERE isSynced = 0")
    suspend fun getUnsyncedWarnings(): List<WarningAlert>
}
