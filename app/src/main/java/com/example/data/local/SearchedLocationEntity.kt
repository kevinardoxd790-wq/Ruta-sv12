package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "searched_locations")
data class SearchedLocationEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val normalizedName: String,
    val searchQuery: String,
    val category: String,
    val subtitle: String,
    val latitude: Double,
    val longitude: Double,
    val searchCount: Int = 1,
    val lastSearchedAt: Long = System.currentTimeMillis()
)
