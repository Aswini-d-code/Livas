package com.example.accident_detection.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.accident_detection.data.local.entities.Contact

@Dao
interface ContactDao {
    @Query("SELECT * FROM emergency_contacts")
    suspend fun getAllContacts(): List<Contact>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertContact(contact: Contact)

    @Query("DELETE FROM emergency_contacts")
    suspend fun deleteAllContacts()
}
