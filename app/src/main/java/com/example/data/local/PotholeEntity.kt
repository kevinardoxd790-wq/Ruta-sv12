package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "potholes")
data class PotholeEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val streetName: String = "",
    val notes: String = "",
    val latitude: Double,
    val longitude: Double,
    val createdAt: Long = System.currentTimeMillis()
)
