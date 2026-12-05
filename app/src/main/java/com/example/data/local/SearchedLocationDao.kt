package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SearchedLocationDao {

    @Query("SELECT * FROM searched_locations ORDER BY lastSearchedAt DESC LIMIT 80")
    fun observeRecent(): Flow<List<SearchedLocationEntity>>

    @Query("SELECT * FROM searched_locations ORDER BY lastSearchedAt DESC")
    suspend fun getAll(): List<SearchedLocationEntity>

    @Query(
        """
        SELECT * FROM searched_locations
        WHERE normalizedName = :normName
          AND ABS(latitude - :lat) < 0.003
          AND ABS(longitude - :lon) < 0.003
        LIMIT 1
        """
    )
    suspend fun findMatching(normName: String, lat: Double, lon: Double): SearchedLocationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: SearchedLocationEntity): Long

    @Update
    suspend fun update(item: SearchedLocationEntity)

    @Query("DELETE FROM searched_locations WHERE id = :id")
    suspend fun deleteById(id: Int)

    @Query("DELETE FROM searched_locations")
    suspend fun clearAll()
}
