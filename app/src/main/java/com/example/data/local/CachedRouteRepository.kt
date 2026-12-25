package com.example.data.local

import com.example.location.OfflineLocationTracker
import com.example.map.OfflineRouteResult
import com.example.map.RouteBlockZone
import com.example.map.RouteProfile
import com.example.map.RouteStep
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.mapsforge.core.model.LatLong
import java.util.Locale
import kotlin.math.roundToInt

class CachedRouteRepository(private val dao: CachedRouteDao) {

    @Serializable
    private data class SerializedStep(
        val index: Int,
        val sign: Int,
        val instructionText: String,
        val streetName: String,
        val distanceMeters: Double,
        val timeMillis: Long,
        val lat: Double,
        val lon: Double
    )

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun saveRouteSilently(
        route: OfflineRouteResult,
        destinationLabel: String,
        blockedZones: List<RouteBlockZone>
    ) {
        if (route.routePoints.size < 2) return
        val key = buildCacheKey(
            startLat = route.origin.latitude,
            startLon = route.origin.longitude,
            endLat = route.destination.latitude,
            endLon = route.destination.longitude,
            profile = route.profile
        )
        val blockedSig = computeBlockedSignature(blockedZones)
        val encodedMain = encodePolyline(route.routePoints)
        val encodedTail = encodePolyline(route.offRoadTailPoints)
        val stepsJson = json.encodeToString(
            route.steps.map {
                SerializedStep(
                    index = it.index,
                    sign = it.sign,
                    instructionText = it.instructionText,
                    streetName = it.streetName,
                    distanceMeters = it.distanceMeters,
                    timeMillis = it.timeMillis,
                    lat = it.lat,
                    lon = it.lon
                )
            }
        )
        dao.upsert(
            CachedRouteEntity(
                cacheKey = key,
                destinationLabel = destinationLabel.ifBlank { "Ruta offline" },
                profileName = route.profile.name,
                originLatitude = route.origin.latitude,
                originLongitude = route.origin.longitude,
                destinationLatitude = route.destination.latitude,
                destinationLongitude = route.destination.longitude,
                blockedSignature = blockedSig,
                routePointsEncoded = encodedMain,
                offRoadTailEncoded = encodedTail,
                offRoadTailMeters = route.offRoadTailMeters,
                totalDistanceMeters = route.totalDistanceMeters,
                totalTimeMillis = route.totalTimeMillis,
                stepsSerialized = stepsJson,
                updatedAt = System.currentTimeMillis()
            )
        )
        dao.trimOldest(MAX_CACHED_ROUTES)
    }

    suspend fun findMatchingRoute(
        startLat: Double,
        startLon: Double,
        endLat: Double,
        endLon: Double,
        profile: RouteProfile,
        blockedZones: List<RouteBlockZone>
    ): OfflineRouteResult? {
        val key = buildCacheKey(startLat, startLon, endLat, endLon, profile)
        val entity = dao.getByKey(key) ?: return null
        val currentSig = computeBlockedSignature(blockedZones)
        if (entity.blockedSignature != currentSig) {
            return null
        }
        val mainPoints = decodePolyline(entity.routePointsEncoded)
        if (mainPoints.size < 2) return null
        val tailPoints = decodePolyline(entity.offRoadTailEncoded)
        val steps = decodeSteps(entity.stepsSerialized)
        return OfflineRouteResult(
            profile = profile,
            origin = LatLong(entity.originLatitude, entity.originLongitude),
            destination = LatLong(entity.destinationLatitude, entity.destinationLongitude),
            routePoints = mainPoints,
            offRoadTailPoints = tailPoints,
            offRoadTailMeters = entity.offRoadTailMeters,
            totalDistanceMeters = entity.totalDistanceMeters,
            totalTimeMillis = entity.totalTimeMillis,
            steps = steps,
            corridorSummary = buildCorridorSummary(steps)
        )
    }

    suspend fun saveUserDrivenRouteSilently(
        route: OfflineRouteResult,
        destinationLabel: String
    ) {
        if (route.routePoints.size < 2) return
        val existingMatches = dao.getUserDrivenRoutes(USER_DRIVEN_PREFIX + "%").filter { entity ->
            entity.profileName == route.profile.name &&
                OfflineLocationTracker.haversineMeters(
                    entity.originLatitude, entity.originLongitude,
                    route.origin.latitude, route.origin.longitude
                ) <= USER_MATCH_ORIGIN_METERS &&
                OfflineLocationTracker.haversineMeters(
                    entity.destinationLatitude, entity.destinationLongitude,
                    route.destination.latitude, route.destination.longitude
                ) <= USER_MATCH_DEST_METERS
        }
        val key = existingMatches.firstOrNull()?.cacheKey ?: (
            USER_DRIVEN_PREFIX + buildCacheKey(
                startLat = route.origin.latitude,
                startLon = route.origin.longitude,
                endLat = route.destination.latitude,
                endLon = route.destination.longitude,
                profile = route.profile
            )
        )
        // Clean up any older near-duplicate entries for the same origin/destination pair
        for (extra in existingMatches.drop(1)) {
            dao.deleteByKey(extra.cacheKey)
        }
        val encodedMain = encodePolyline(route.routePoints)
        val encodedTail = encodePolyline(route.offRoadTailPoints)
        val stepsJson = encodeSteps(route.steps)
        dao.upsert(
            CachedRouteEntity(
                cacheKey = key,
                destinationLabel = destinationLabel.ifBlank { "Ruta offline" },
                profileName = route.profile.name,
                originLatitude = route.origin.latitude,
                originLongitude = route.origin.longitude,
                destinationLatitude = route.destination.latitude,
                destinationLongitude = route.destination.longitude,
                blockedSignature = USER_DRIVEN_SIGNATURE,
                routePointsEncoded = encodedMain,
                offRoadTailEncoded = encodedTail,
                offRoadTailMeters = route.offRoadTailMeters,
                totalDistanceMeters = route.totalDistanceMeters,
                totalTimeMillis = route.totalTimeMillis,
                stepsSerialized = stepsJson,
                updatedAt = System.currentTimeMillis()
            )
        )
        dao.trimUserDrivenOldest(MAX_USER_DRIVEN_ROUTES)
    }

    suspend fun findPreferredDrivenRoute(
        startLat: Double,
        startLon: Double,
        endLat: Double,
        endLon: Double,
        profile: RouteProfile,
        maxOriginMeters: Double = USER_MATCH_ORIGIN_METERS,
        maxDestMeters: Double = USER_MATCH_DEST_METERS
    ): OfflineRouteResult? {
        val candidates = dao.getUserDrivenRoutes(USER_DRIVEN_PREFIX + "%")
        val matched = candidates.firstOrNull { entity ->
            entity.profileName == profile.name &&
                OfflineLocationTracker.haversineMeters(
                    entity.originLatitude, entity.originLongitude,
                    startLat, startLon
                ) <= maxOriginMeters &&
                OfflineLocationTracker.haversineMeters(
                    entity.destinationLatitude, entity.destinationLongitude,
                    endLat, endLon
                ) <= maxDestMeters
        } ?: return null

        val mainPoints = decodePolyline(matched.routePointsEncoded)
        if (mainPoints.size < 2) return null
        val tailPoints = decodePolyline(matched.offRoadTailEncoded)
        val steps = decodeSteps(matched.stepsSerialized)

        return OfflineRouteResult(
            profile = profile,
            origin = LatLong(startLat, startLon),
            destination = LatLong(endLat, endLon),
            routePoints = mainPoints,
            offRoadTailPoints = tailPoints,
            offRoadTailMeters = matched.offRoadTailMeters,
            totalDistanceMeters = matched.totalDistanceMeters,
            totalTimeMillis = matched.totalTimeMillis,
            steps = steps,
            corridorSummary = buildCorridorSummary(steps)
        )
    }

    private fun encodeSteps(steps: List<RouteStep>): String {
        return json.encodeToString(
            steps.map {
                SerializedStep(
                    index = it.index,
                    sign = it.sign,
                    instructionText = it.instructionText,
                    streetName = it.streetName,
                    distanceMeters = it.distanceMeters,
                    timeMillis = it.timeMillis,
                    lat = it.lat,
                    lon = it.lon
                )
            }
        )
    }

    private fun decodeSteps(serialized: String): List<RouteStep> {
        return runCatching {
            json.decodeFromString<List<SerializedStep>>(serialized).map {
                RouteStep(
                    index = it.index,
                    sign = it.sign,
                    instructionText = it.instructionText,
                    streetName = it.streetName,
                    distanceMeters = it.distanceMeters,
                    timeMillis = it.timeMillis,
                    lat = it.lat,
                    lon = it.lon
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun buildCorridorSummary(steps: List<RouteStep>): String {
        val distanceByStreet = LinkedHashMap<String, Double>()
        for (step in steps) {
            val clean = step.streetName.trim()
            if (clean.length < 3) continue
            distanceByStreet[clean] = (distanceByStreet[clean] ?: 0.0) + step.distanceMeters
        }
        val top = distanceByStreet.entries
            .sortedByDescending { it.value }
            .take(2)
            .map { it.key }
        return if (top.isEmpty()) "" else top.joinToString(" • ")
    }

    suspend fun clearAll() {
        dao.clearAll()
    }

    companion object {
        private const val MAX_CACHED_ROUTES = 80
        private const val MAX_USER_DRIVEN_ROUTES = 60
        private const val USER_DRIVEN_PREFIX = "USER:"
        private const val USER_DRIVEN_SIGNATURE = "USER_DRIVEN"
        const val USER_MATCH_ORIGIN_METERS = 180.0
        const val USER_MATCH_DEST_METERS = 150.0

        fun buildCacheKey(
            startLat: Double,
            startLon: Double,
            endLat: Double,
            endLon: Double,
            profile: RouteProfile
        ): String {
            // ~85m origin grid, ~55m destination grid
            val oLat = (startLat * 1200.0).roundToInt()
            val oLon = (startLon * 1200.0).roundToInt()
            val dLat = (endLat * 1800.0).roundToInt()
            val dLon = (endLon * 1800.0).roundToInt()
            return "${profile.name}:$oLat,$oLon->$dLat,$dLon"
        }

        fun computeBlockedSignature(zones: List<RouteBlockZone>): String {
            if (zones.isEmpty()) return "0"
            return zones
                .map {
                    String.format(Locale.US, "%.4f,%.4f", it.latitude, it.longitude)
                }
                .sorted()
                .joinToString("|")
        }

        fun encodePolyline(points: List<LatLong>): String {
            if (points.isEmpty()) return ""
            val sb = StringBuilder(points.size * 6)
            var lastLat = 0
            var lastLon = 0
            for (pt in points) {
                val lat = (pt.latitude * 1e5).roundToInt()
                val lon = (pt.longitude * 1e5).roundToInt()
                encodeSigned(lat - lastLat, sb)
                encodeSigned(lon - lastLon, sb)
                lastLat = lat
                lastLon = lon
            }
            return sb.toString()
        }

        fun decodePolyline(encoded: String): List<LatLong> {
            if (encoded.isEmpty()) return emptyList()
            val out = ArrayList<LatLong>(encoded.length / 4)
            var index = 0
            var lat = 0
            var lon = 0
            while (index < encoded.length) {
                var shift = 0
                var result = 0
                while (index < encoded.length) {
                    val b = encoded[index++].code - 63
                    result = result or ((b and 0x1f) shl shift)
                    shift += 5
                    if (b < 0x20) break
                }
                val dLat = if ((result and 1) != 0) (result shr 1).inv() else (result shr 1)
                lat += dLat

                if (index >= encoded.length) break
                shift = 0
                result = 0
                while (index < encoded.length) {
                    val b = encoded[index++].code - 63
                    result = result or ((b and 0x1f) shl shift)
                    shift += 5
                    if (b < 0x20) break
                }
                val dLon = if ((result and 1) != 0) (result shr 1).inv() else (result shr 1)
                lon += dLon

                out.add(LatLong(lat / 1e5, lon / 1e5))
            }
            return out
        }

        private fun encodeSigned(value: Int, sb: StringBuilder) {
            var v = if (value < 0) (value shl 1).inv() else (value shl 1)
            while (v >= 0x20) {
                sb.append((((0x20 or (v and 0x1f)) + 63)).toChar())
                v = v shr 5
            }
            sb.append((v + 63).toChar())
        }
    }
}
