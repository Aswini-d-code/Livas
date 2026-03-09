package com.example.accident_detection.data.local

import android.content.Context
import androidx.room.*
import com.example.accident_detection.data.local.entities.*

@Dao
interface TripDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrip(trip: TripLog): Long

    @Query("SELECT * FROM trip_logs WHERE userId = :userId ORDER BY startTime DESC")
    suspend fun getTrips(userId: String): List<TripLog>

    @Query("SELECT * FROM trip_logs WHERE isSynced = 0")
    suspend fun getUnsyncedTrips(): List<TripLog>

    @Update
    suspend fun updateTrip(trip: TripLog)

    @Insert
    suspend fun insertSpeedLog(speedLog: SpeedLog)

    @Query("SELECT * FROM speed_logs WHERE isSynced = 0")
    suspend fun getUnsyncedSpeedLogs(): List<SpeedLog>

    @Update
    suspend fun updateSpeedLog(speedLog: SpeedLog)

    @Insert
    suspend fun insertAccident(accident: AccidentEvent)

    @Query("SELECT * FROM accident_events WHERE isSynced = 0")
    suspend fun getUnsyncedAccidents(): List<AccidentEvent>

    @Update
    suspend fun updateAccident(accident: AccidentEvent)

    @Insert
    suspend fun insertWarning(warning: WarningAlert)

    @Query("SELECT * FROM warning_alerts WHERE isSynced = 0")
    suspend fun getUnsyncedWarnings(): List<WarningAlert>

    @Update
    suspend fun updateWarning(warning: WarningAlert)
}

@Database(
    entities = [TripLog::class, SpeedLog::class, AccidentEvent::class, WarningAlert::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun tripDao(): TripDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "livas_database"
                ).build()
                INSTANCE = instance
                instance
            }
        }
    }
}
