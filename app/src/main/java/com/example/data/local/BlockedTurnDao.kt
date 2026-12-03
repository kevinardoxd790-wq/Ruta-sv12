package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface BlockedTurnDao {

    @Query("SELECT * FROM blocked_turns WHERE isConfirmedBlocked = 1 ORDER BY lastUpdatedAt DESC")
    fun observeConfirmedBlocked(): Flow<List<BlockedTurnEntity>>

    @Query("SELECT * FROM blocked_turns WHERE isConfirmedBlocked = 1 ORDER BY lastUpdatedAt DESC")
    suspend fun getConfirmedBlocked(): List<BlockedTurnEntity>

    @Query("SELECT * FROM blocked_turns ORDER BY lastUpdatedAt DESC")
    suspend fun getAll(): List<BlockedTurnEntity>

    @Insert
    suspend fun insert(turn: BlockedTurnEntity): Long

    @Update
    suspend fun update(turn: BlockedTurnEntity)

    @Query("DELETE FROM blocked_turns WHERE id = :id")
    suspend fun deleteById(id: Int)

    @Query("DELETE FROM blocked_turns")
    suspend fun clearAll()
}
