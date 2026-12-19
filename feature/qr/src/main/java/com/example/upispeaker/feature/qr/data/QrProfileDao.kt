package com.example.upispeaker.feature.qr.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface QrProfileDao {
    /** Primary standee first, then the user's own ordering. */
    @Query("SELECT * FROM qr_profiles ORDER BY isPrimary DESC, sortOrder ASC, createdAt ASC")
    fun observeProfiles(): Flow<List<QrProfileEntity>>

    @Query("SELECT * FROM qr_profiles ORDER BY sortOrder ASC, createdAt ASC LIMIT 1")
    suspend fun firstProfile(): QrProfileEntity?

    @Query("SELECT COALESCE(MAX(sortOrder), 0) FROM qr_profiles")
    suspend fun maxSortOrder(): Int

    @Insert
    suspend fun insert(profile: QrProfileEntity): Long

    @Update
    suspend fun update(profile: QrProfileEntity)

    @Delete
    suspend fun delete(profile: QrProfileEntity)

    @Query("UPDATE qr_profiles SET isPrimary = 0")
    suspend fun clearPrimary()
}
