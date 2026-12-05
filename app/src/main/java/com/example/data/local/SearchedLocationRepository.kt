package com.example.data.local

import kotlinx.coroutines.flow.Flow

class SearchedLocationRepository(
    private val searchedDao: SearchedLocationDao,
    private val offlinePlaceDao: OfflinePlaceDao
) {
    val recentSearches: Flow<List<SearchedLocationEntity>> = searchedDao.observeRecent()

    suspend fun saveSearchedLocation(
        name: String,
        searchQuery: String = "",
        category: String = "Buscado / Local",
        subtitle: String = "Guardado en tu teléfono",
        latitude: Double,
        longitude: Double,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val cleanName = name.trim()
        if (cleanName.length < 2) return
        val normTitle = OfflinePlaceFtsEntity.normalizeText(cleanName)
        if (normTitle.length < 2) return

        val cleanQuery = searchQuery.trim()
        val existing = searchedDao.findMatching(normTitle, latitude, longitude)
        if (existing != null) {
            val mergedQuery = cleanQuery.ifBlank { existing.searchQuery }
            searchedDao.update(
                existing.copy(
                    searchQuery = mergedQuery,
                    subtitle = subtitle.ifBlank { existing.subtitle },
                    searchCount = existing.searchCount + 1,
                    lastSearchedAt = nowMs
                )
            )
        } else {
            searchedDao.insert(
                SearchedLocationEntity(
                    name = cleanName,
                    normalizedName = normTitle,
                    searchQuery = cleanQuery.ifBlank { cleanName },
                    category = category.ifBlank { "Buscado / Local" },
                    subtitle = subtitle.ifBlank { "Guardado en tu teléfono" },
                    latitude = latitude,
                    longitude = longitude,
                    searchCount = 1,
                    lastSearchedAt = nowMs
                )
            )
        }

        ensureIndexedInFts(
            name = cleanName,
            searchQuery = cleanQuery,
            category = category,
            subtitle = subtitle,
            latitude = latitude,
            longitude = longitude
        )
    }

    suspend fun reindexSavedSearchesIntoFts() {
        val allSaved = searchedDao.getAll()
        for (item in allSaved) {
            ensureIndexedInFts(
                name = item.name,
                searchQuery = item.searchQuery,
                category = item.category,
                subtitle = item.subtitle,
                latitude = item.latitude,
                longitude = item.longitude
            )
        }
    }

    suspend fun deleteById(id: Int) = searchedDao.deleteById(id)

    suspend fun clearAll() = searchedDao.clearAll()

    private suspend fun ensureIndexedInFts(
        name: String,
        searchQuery: String,
        category: String,
        subtitle: String,
        latitude: Double,
        longitude: Double
    ) {
        val existingCount = runCatching {
            offlinePlaceDao.countNearbyExact(name, latitude, longitude)
        }.getOrDefault(0)
        if (existingCount > 0) return

        val combinedSearch = buildString {
            append(name)
            if (searchQuery.isNotBlank() && !searchQuery.contains("http", ignoreCase = true)) {
                append(' ').append(searchQuery)
            }
            if (category.isNotBlank()) append(' ').append(category)
            if (subtitle.isNotBlank()) append(' ').append(subtitle)
        }
        val normSearch = OfflinePlaceFtsEntity.normalizeText(combinedSearch)
        if (normSearch.length < 2) return

        offlinePlaceDao.insertOne(
            OfflinePlaceFtsEntity(
                name = name,
                normalizedName = normSearch,
                category = category.ifBlank { "Buscado / Local" },
                subtitle = subtitle.ifBlank { "Guardado en tu teléfono" },
                latitude = latitude,
                longitude = longitude,
                rankPriority = 5
            )
        )
    }
}
