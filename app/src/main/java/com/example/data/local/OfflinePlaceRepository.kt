package com.example.data.local

import com.example.location.OfflineLocationTracker

data class OfflinePlaceMatch(
    val name: String,
    val category: String,
    val subtitle: String,
    val latitude: Double,
    val longitude: Double,
    val rankPriority: Int,
    val distanceMeters: Double?
)

class OfflinePlaceRepository(private val dao: OfflinePlaceDao) {

    suspend fun count(): Int = dao.count()

    suspend fun insertBatch(places: List<OfflinePlaceFtsEntity>) {
        if (places.isNotEmpty()) {
            dao.insertAll(places)
        }
    }

    suspend fun clearAll() {
        dao.clearAll()
    }

    suspend fun search(
        rawQuery: String,
        userLat: Double?,
        userLon: Double?,
        maxResults: Int = 50
    ): List<OfflinePlaceMatch> {
        val ftsQuery = OfflinePlaceFtsEntity.buildFtsPrefixQuery(rawQuery) ?: return emptyList()
        val normalizedQuery = OfflinePlaceFtsEntity.normalizeText(rawQuery)
        val queryTokens = normalizedQuery.split(' ').filter { it.isNotBlank() }
        val refLat = userLat ?: 13.6929
        val refLon = userLon ?: -89.2182
        val candidates = dao.searchFts(ftsQuery, refLat = refLat, refLon = refLon, limit = 1500)
        if (candidates.isEmpty()) return emptyList()

        return candidates
            .map { entity ->
                val dist = if (userLat != null && userLon != null) {
                    OfflineLocationTracker.haversineMeters(
                        userLat, userLon, entity.latitude, entity.longitude
                    )
                } else {
                    null
                }
                val normTitle = OfflinePlaceFtsEntity.normalizeText(entity.name)
                val exactMatch = normTitle == normalizedQuery
                val startsWithMatch = normTitle.startsWith(normalizedQuery)
                val titleHasAllTokens = queryTokens.isNotEmpty() && queryTokens.all { normTitle.contains(it) }
                val distancePenalty = if (dist != null) (dist / 1000.0 * 180.0).coerceAtMost(9_500.0) else 0.0
                val relevanceScore =
                    (if (exactMatch) 6_000.0 else if (startsWithMatch) 4_200.0 else 0.0) +
                        (if (titleHasAllTokens) 2_600.0 else 0.0) +
                        (entity.rankPriority * 1_100.0) -
                        distancePenalty

                relevanceScore to OfflinePlaceMatch(
                    name = entity.name,
                    category = entity.category,
                    subtitle = entity.subtitle,
                    latitude = entity.latitude,
                    longitude = entity.longitude,
                    rankPriority = entity.rankPriority,
                    distanceMeters = dist
                )
            }
            .sortedByDescending { it.first }
            .distinctBy { "${OfflinePlaceFtsEntity.normalizeText(it.second.name)}_${(it.second.latitude * 250).toInt()}_${(it.second.longitude * 250).toInt()}" }
            .take(maxResults)
            .map { it.second }
    }
}
