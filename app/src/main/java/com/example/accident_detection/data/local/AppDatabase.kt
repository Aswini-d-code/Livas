package com.example.accident_detection.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.accident_detection.data.local.entities.*
import com.example.accident_detection.domain.model.AccidentReport

@Database(
    entities = [
        AccidentReport::class,
        TripLog::class,
        SpeedLog::class,
        AccidentEvent::class,
        WarningAlert::class,
        Contact::class
    ],
    version = 3,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun accidentDao(): AccidentDao
    abstract fun tripDao(): TripDao
    abstract fun contactDao(): ContactDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "accident_database"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
