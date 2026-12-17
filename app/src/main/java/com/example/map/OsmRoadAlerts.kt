package com.example.map

import android.content.Context
import com.example.location.OfflineLocationTracker
import com.example.util.RouteGeometry
import com.graphhopper.routing.ev.RoadClass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.mapsforge.core.model.LatLong
import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.util.zip.GZIPInputStream
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class OsmAlertType {
    SPEED_LIMIT,
    TRAFFIC_SIGNAL,
    PEDESTRIAN_CROSSING,
    STOP_SIGN,
    SPEED_BUMP
}

data class OsmHazardPoint(
    val type: OsmAlertType,
    val lat: Double,
    val lon: Double,
    val label: String? = null
)

data class NearestRoadInfo(
    val name: String?,
    val speedLimitKmh: Int?
)

data class ActiveRoadAlert(
    val type: OsmAlertType,
    val title: String,
    val subtitle: String,
    val voiceText: String,
    val alertKey: String,
    val distanceMeters: Int? = null,
    val speedLimitKmh: Int? = null
)

object OsmRoadAlerts {

    private const val MIN_HAZARD_AHEAD_METERS = 12.0
    private const val MAX_HAZARD_AHEAD_METERS = 145.0
    private const val MAX_FORWARD_CONE_DEGREES = 52f
    private const val MAX_ROUTE_CORRIDOR_METERS = 28.0
    private const val OVERSPEED_TOLERANCE_KMH = 5

    fun normalizeOsmSpeedLimitKmh(
        rawAverageSpeedKmh: Double,
        roadClass: RoadClass?
    ): Int {
        val defaultLimit = defaultSpeedLimitForRoadClass(roadClass)
        val estimatedLimit = if (rawAverageSpeedKmh.isFinite() && rawAverageSpeedKmh > 5.0) {
            rawAverageSpeedKmh / 0.9
        } else {
            defaultLimit.toDouble()
        }
        val standardLimits = intArrayOf(20, 30, 40, 50, 60, 70, 80, 90, 100, 110)
        val snapped = standardLimits.minByOrNull { abs(it - estimatedLimit) } ?: defaultLimit
        val maxReasonable = when (roadClass) {
            RoadClass.LIVING_STREET, RoadClass.SERVICE, RoadClass.TRACK -> 30
            RoadClass.RESIDENTIAL -> 50
            RoadClass.UNCLASSIFIED, RoadClass.TERTIARY -> 60
            RoadClass.SECONDARY -> 80
            RoadClass.PRIMARY -> 90
            RoadClass.TRUNK, RoadClass.MOTORWAY -> 100
            else -> 80
        }
        return snapped.coerceIn(20, maxReasonable)
    }

    fun defaultSpeedLimitForRoadClass(roadClass: RoadClass?): Int = when (roadClass) {
        RoadClass.MOTORWAY, RoadClass.TRUNK -> 90
        RoadClass.PRIMARY -> 70
        RoadClass.SECONDARY -> 60
        RoadClass.TERTIARY, RoadClass.UNCLASSIFIED -> 50
        RoadClass.RESIDENTIAL -> 40
        RoadClass.LIVING_STREET, RoadClass.SERVICE, RoadClass.TRACK -> 30
        else -> 50
    }

    suspend fun loadOfflineTrafficSignals(context: Context): Pair<DoubleArray, DoubleArray> =
        withContext(Dispatchers.IO) {
            runCatching {
                val lats = ArrayList<Double>(1024)
                val lons = ArrayList<Double>(1024)
                context.assets.open("el-salvador-signals.dat").use { rawIn ->
                    BufferedReader(
                        InputStreamReader(GZIPInputStream(rawIn), StandardCharsets.UTF_8),
                        16384
                    ).use { reader ->
                        var line = reader.readLine()
                        while (line != null) {
                            val tabIdx = line.indexOf('\t')
                            if (tabIdx > 0) {
                                val lat = line.substring(0, tabIdx).toDoubleOrNull()
                                val lon = line.substring(tabIdx + 1).toDoubleOrNull()
                                if (lat != null && lon != null) {
                                    lats.add(lat)
                                    lons.add(lon)
                                }
                            }
                            line = reader.readLine()
                        }
                    }
                }
                lats.toDoubleArray() to lons.toDoubleArray()
            }.getOrDefault(DoubleArray(0) to DoubleArray(0))
        }

    fun evaluateAutomaticRoadAlert(
        currentLat: Double,
        currentLon: Double,
        headingDeg: Float?,
        speedKmh: Int,
        speedLimitKmh: Int?,
        routePoints: List<LatLong>?,
        nearestRouteSegmentIndex: Int,
        trafficSignalsLat: DoubleArray,
        trafficSignalsLon: DoubleArray,
        tileHazards: List<OsmHazardPoint>,
        isCarProfile: Boolean
    ): ActiveRoadAlert? {
        if (!isCarProfile) return null

        if (speedLimitKmh != null && speedKmh > speedLimitKmh + OVERSPEED_TOLERANCE_KMH) {
            return ActiveRoadAlert(
                type = OsmAlertType.SPEED_LIMIT,
                title = "Límite $speedLimitKmh km/h",
                subtitle = "Circulas a $speedKmh km/h • Reduce velocidad",
                voiceText = "Precaución, límite de velocidad $speedLimitKmh kilómetros por hora.",
                alertKey = "speed_$speedLimitKmh",
                speedLimitKmh = speedLimitKmh
            )
        }

        var bestHazard: OsmHazardPoint? = null
        var bestDist = Double.MAX_VALUE

        fun considerCandidate(type: OsmAlertType, lat: Double, lon: Double, label: String?) {
            val dist = OfflineLocationTracker.haversineMeters(currentLat, currentLon, lat, lon)
            if (dist < MIN_HAZARD_AHEAD_METERS || dist > MAX_HAZARD_AHEAD_METERS) return
            if (dist >= bestDist) return

            if (headingDeg != null && headingDeg.isFinite()) {
                val bearingToHazard = computeBearingDegrees(currentLat, currentLon, lat, lon)
                if (RouteGeometry.shortestAngleDiffDegrees(headingDeg, bearingToHazard) > MAX_FORWARD_CONE_DEGREES) {
                    return
                }
            }

            if (routePoints != null && routePoints.size >= 2) {
                if (!isNearUpcomingRoute(lat, lon, routePoints, nearestRouteSegmentIndex)) {
                    return
                }
            }

            bestDist = dist
            bestHazard = OsmHazardPoint(type = type, lat = lat, lon = lon, label = label)
        }

        val countSignals = minOf(trafficSignalsLat.size, trafficSignalsLon.size)
        for (i in 0 until countSignals) {
            considerCandidate(
                type = OsmAlertType.TRAFFIC_SIGNAL,
                lat = trafficSignalsLat[i],
                lon = trafficSignalsLon[i],
                label = null
            )
        }

        for (hazard in tileHazards) {
            considerCandidate(
                type = hazard.type,
                lat = hazard.lat,
                lon = hazard.lon,
                label = hazard.label
            )
        }

        val chosen = bestHazard ?: return null
        val roundedMeters = ((bestDist / 10.0).roundToInt() * 10).coerceAtLeast(10)
        val bucketKey = "${chosen.type.name}_${(chosen.lat * 2000).roundToInt()}_${(chosen.lon * 2000).roundToInt()}"

        return when (chosen.type) {
            OsmAlertType.TRAFFIC_SIGNAL -> ActiveRoadAlert(
                type = OsmAlertType.TRAFFIC_SIGNAL,
                title = "Semáforo adelante",
                subtitle = "A $roundedMeters m en tu ruta",
                voiceText = "Semáforo adelante en $roundedMeters metros.",
                alertKey = bucketKey,
                distanceMeters = roundedMeters
            )
            OsmAlertType.PEDESTRIAN_CROSSING -> ActiveRoadAlert(
                type = OsmAlertType.PEDESTRIAN_CROSSING,
                title = "Cruce peatonal adelante",
                subtitle = "A $roundedMeters m • Cede el paso",
                voiceText = "Cruce peatonal adelante.",
                alertKey = bucketKey,
                distanceMeters = roundedMeters
            )
            OsmAlertType.STOP_SIGN -> ActiveRoadAlert(
                type = OsmAlertType.STOP_SIGN,
                title = chosen.label ?: "Alto adelante",
                subtitle = "A $roundedMeters m • Reduce velocidad",
                voiceText = if (chosen.label?.contains("Ceda", ignoreCase = true) == true) {
                    "Ceda el paso adelante."
                } else {
                    "Señal de alto adelante."
                },
                alertKey = bucketKey,
                distanceMeters = roundedMeters
            )
            OsmAlertType.SPEED_BUMP -> ActiveRoadAlert(
                type = OsmAlertType.SPEED_BUMP,
                title = "Reductor de velocidad",
                subtitle = "A $roundedMeters m • Precaución",
                voiceText = "Reductor de velocidad adelante.",
                alertKey = bucketKey,
                distanceMeters = roundedMeters
            )
            OsmAlertType.SPEED_LIMIT -> null
        }
    }

    private fun isNearUpcomingRoute(
        lat: Double,
        lon: Double,
        routePoints: List<LatLong>,
        nearestSegmentIndex: Int
    ): Boolean {
        val startIdx = nearestSegmentIndex.coerceIn(0, (routePoints.size - 2).coerceAtLeast(0))
        val endIdx = (startIdx + 25).coerceAtMost(routePoints.size - 2)
        for (i in startIdx..endIdx) {
            val a = routePoints[i]
            val b = routePoints[i + 1]
            val dist = pointToSegmentDistanceMeters(lat, lon, a.latitude, a.longitude, b.latitude, b.longitude)
            if (dist <= MAX_ROUTE_CORRIDOR_METERS) {
                return true
            }
        }
        return false
    }

    private fun pointToSegmentDistanceMeters(
        pLat: Double,
        pLon: Double,
        aLat: Double,
        aLon: Double,
        bLat: Double,
        bLon: Double
    ): Double {
        val refLatRad = Math.toRadians(pLat)
        val metersPerLat = 111_320.0
        val metersPerLon = 111_320.0 * cos(refLatRad).coerceAtLeast(0.1)

        val ax = (aLon - pLon) * metersPerLon
        val ay = (aLat - pLat) * metersPerLat
        val bx = (bLon - pLon) * metersPerLon
        val by = (bLat - pLat) * metersPerLat

        val dx = bx - ax
        val dy = by - ay
        val lenSq = dx * dx + dy * dy
        if (lenSq < 1e-6) {
            return kotlin.math.hypot(ax, ay)
        }
        val t = (-(ax * dx + ay * dy) / lenSq).coerceIn(0.0, 1.0)
        val projX = ax + t * dx
        val projY = ay + t * dy
        return kotlin.math.hypot(projX, projY)
    }

    private fun computeBearingDegrees(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double
    ): Float {
        val phi1 = Math.toRadians(lat1)
        val phi2 = Math.toRadians(lat2)
        val dLambda = Math.toRadians(lon2 - lon1)
        val y = sin(dLambda) * cos(phi2)
        val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLambda)
        val deg = Math.toDegrees(atan2(y, x)).toFloat()
        return ((deg % 360f) + 360f) % 360f
    }
}
