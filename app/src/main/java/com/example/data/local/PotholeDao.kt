package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PotholeDao {
    @Query("SELECT * FROM potholes ORDER BY createdAt DESC")
    fun getAllPotholes(): Flow<List<PotholeEntity>>

    @Query("SELECT * FROM potholes ORDER BY createdAt DESC")
    suspend fun getAllPotholesList(): List<PotholeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPothole(pothole: PotholeEntity): Long

    @Query("DELETE FROM potholes WHERE id = :id")
    suspend fun deleteById(id: Int)

    @Query("DELETE FROM potholes")
    suspend fun clearAll()
}
