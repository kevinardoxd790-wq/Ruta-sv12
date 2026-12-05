package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "route_history")
data class RouteHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val originLabel: String,
    val originLatitude: Double,
    val originLongitude: Double,
    val destinationLabel: String,
    val destinationLatitude: Double,
    val destinationLongitude: Double,
    val profileName: String,
    val distanceMeters: Double,
    val durationMillis: Long,
    val timestamp: Long = System.currentTimeMillis()
)
