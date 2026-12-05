package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface RouteHistoryDao {

    @Query("SELECT * FROM route_history ORDER BY timestamp DESC LIMIT 100")
    fun observeHistory(): Flow<List<RouteHistoryEntity>>

    @Query("SELECT * FROM route_history ORDER BY timestamp DESC")
    suspend fun getAll(): List<RouteHistoryEntity>

    @Query("SELECT * FROM route_history ORDER BY timestamp DESC LIMIT 1")
    suspend fun getLatest(): RouteHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: RouteHistoryEntity): Long

    @Update
    suspend fun update(entry: RouteHistoryEntity)

    @Query("DELETE FROM route_history WHERE id = :id")
    suspend fun deleteById(id: Int)

    @Query("DELETE FROM route_history")
    suspend fun clearAll()
}
