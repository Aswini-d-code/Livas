package com.example.accident_detection.data.local

import androidx.room.*
import com.example.accident_detection.domain.model.AccidentReport
import kotlinx.coroutines.flow.Flow

@Dao
interface AccidentDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReport(report: AccidentReport): Long

    @Query("SELECT * FROM accident_reports WHERE isSynced = 0")
    suspend fun getUnsyncedReports(): List<AccidentReport>

    @Update
    suspend fun updateReport(report: AccidentReport)

    @Query("SELECT * FROM accident_reports ORDER BY timestamp DESC")
    fun getAllReports(): Flow<List<AccidentReport>>

    @Query("DELETE FROM accident_reports WHERE id = :id")
    suspend fun deleteReport(id: Int)
}
