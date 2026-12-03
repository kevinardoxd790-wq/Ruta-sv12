package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "blocked_turns")
data class BlockedTurnEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val streetName: String = "",
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Double = 14.0,
    val directionBearingDeg: Float = -1f,
    val missedCount: Int = 1,
    val isConfirmedBlocked: Boolean = false,
    val lastUpdatedAt: Long = System.currentTimeMillis()
)
