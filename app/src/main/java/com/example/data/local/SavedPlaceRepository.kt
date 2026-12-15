package com.example.data.local

import kotlinx.coroutines.flow.Flow

class SavedPlaceRepository(private val dao: SavedPlaceDao) {
    val allPlaces: Flow<List<SavedPlaceEntity>> = dao.getAllPlaces()

    suspend fun savePlace(
        name: String,
        notes: String,
        category: String,
        latitude: Double,
        longitude: Double,
        isFavorite: Boolean = true
    ): Long {
        return dao.insertPlace(
            SavedPlaceEntity(
                name = name,
                notes = notes,
                category = category,
                latitude = latitude,
                longitude = longitude,
                isFavorite = isFavorite
            )
        )
    }

    suspend fun getByCategoryOrName(category: String): SavedPlaceEntity? =
        dao.findFirstByCategoryOrName(category)

    suspend fun saveOrReplaceCategoryPlace(
        category: String,
        name: String,
        notes: String,
        latitude: Double,
        longitude: Double
    ): SavedPlaceEntity {
        val now = System.currentTimeMillis()
        val existing = dao.findFirstByCategoryOrName(category)
        if (existing != null) {
            val updated = existing.copy(
                name = name.ifBlank { category },
                notes = notes,
                category = category,
                latitude = latitude,
                longitude = longitude,
                isFavorite = true,
                lastUsedAt = now
            )
            dao.updatePlace(updated)
            return updated
        }
        val created = SavedPlaceEntity(
            name = name.ifBlank { category },
            notes = notes,
            category = category,
            latitude = latitude,
            longitude = longitude,
            isFavorite = true,
            createdAt = now,
            lastUsedAt = now
        )
        val id = dao.insertPlace(created).toInt()
        return created.copy(id = id)
    }

    suspend fun updatePlace(place: SavedPlaceEntity) = dao.updatePlace(place)

    suspend fun deleteById(id: Int) = dao.deleteById(id)

    suspend fun markUsed(id: Int) = dao.markUsed(id)
}
