package com.example.util

import com.example.location.OfflineLocationTracker
import com.example.map.OfflineRouteResult
import com.example.map.RouteProfile
import com.example.map.RouteStep
import com.graphhopper.util.Instruction
import org.mapsforge.core.model.LatLong
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class RecordedTrackPoint(
    val latitude: Double,
    val longitude: Double,
    val elapsedMs: Long,
    val accuracyMeters: Float
)

object SilentRouteLearner {

    const val MAX_TRACK_POINTS = 1500
    const val MIN_POINT_SPACING_METERS = 18.0
    const val MAX_ACCURACY_METERS = 35f
    const val MIN_TRIP_POINTS = 5
    const val MIN_TRIP_DISTANCE_METERS = 250.0
    const val MIN_TRIP_DURATION_MS = 15_000L

    private const val DEVIATION_DISTANCE_METERS = 60.0
    private const val DEVIATION_RATIO_THRESHOLD = 0.20
    private const val SUSTAINED_DEVIATION_METERS = 90.0
    private const val SUSTAINED_DEVIATION_MIN_POINTS = 3

    fun shouldRecordPoint(
        previous: RecordedTrackPoint?,
        candidate: RecordedTrackPoint
    ): Boolean {
        if (!candidate.latitude.isFinite() || !candidate.longitude.isFinite()) return false
        if (candidate.accuracyMeters > MAX_ACCURACY_METERS) return false
        if (previous == null) return true
        val moved = OfflineLocationTracker.haversineMeters(
            previous.latitude,
            previous.longitude,
            candidate.latitude,
            candidate.longitude
        )
        // Guard against impossible GPS teleports (> 80 m/s over short gap)
        val dtSec = ((candidate.elapsedMs - previous.elapsedMs).coerceAtLeast(1000L)) / 1000.0
        if (moved > 80.0 * dtSec + 120.0) return false
        return moved >= MIN_POINT_SPACING_METERS
    }

    fun appendTrackPoint(
        track: MutableList<RecordedTrackPoint>,
        candidate: RecordedTrackPoint
    ): Boolean {
        val last = track.lastOrNull()
        if (!shouldRecordPoint(last, candidate)) return false
        track.add(candidate)
        if (track.size > MAX_TRACK_POINTS) {
            downsampleInPlace(track)
        }
        return true
    }

    private fun downsampleInPlace(track: MutableList<RecordedTrackPoint>) {
        if (track.size < 4) return
        val kept = ArrayList<RecordedTrackPoint>(track.size / 2 + 2)
        kept.add(track.first())
        for (i in 1 until track.lastIndex step 2) {
            kept.add(track[i])
        }
        kept.add(track.last())
        track.clear()
        track.addAll(kept)
    }

    fun computeTrackDistanceMeters(points: List<LatLong>): Double {
        if (points.size < 2) return 0.0
        var total = 0.0
        for (i in 1 until points.size) {
            total += OfflineLocationTracker.haversineMeters(
                points[i - 1].latitude,
                points[i - 1].longitude,
                points[i].latitude,
                points[i].longitude
            )
        }
        return total
    }

    fun isMeaningfulTrip(
        track: List<RecordedTrackPoint>,
        durationMs: Long
    ): Boolean {
        if (track.size < MIN_TRIP_POINTS) return false
        if (durationMs < MIN_TRIP_DURATION_MS) return false
        val latLongs = track.map { LatLong(it.latitude, it.longitude) }
        val distance = computeTrackDistanceMeters(latLongs)
        return distance >= MIN_TRIP_DISTANCE_METERS
    }

    fun isSignificantlyDifferentFromRoute(
        track: List<RecordedTrackPoint>,
        suggestedRoute: OfflineRouteResult?
    ): Boolean {
        if (suggestedRoute == null || suggestedRoute.routePoints.size < 2 || track.size < MIN_TRIP_POINTS) {
            return false
        }
        val refPoints = suggestedRoute.routePoints
        var offCount = 0
        var consecutiveFar = 0
        var maxConsecutiveFar = 0

        for (pt in track) {
            val d = minDistanceToPolylineMeters(pt.latitude, pt.longitude, refPoints)
            if (d > DEVIATION_DISTANCE_METERS) {
                offCount++
            }
            if (d >= SUSTAINED_DEVIATION_METERS) {
                consecutiveFar++
                if (consecutiveFar > maxConsecutiveFar) {
                    maxConsecutiveFar = consecutiveFar
                }
            } else {
                consecutiveFar = 0
            }
        }

        val offRatio = offCount.toDouble() / track.size.toDouble()
        return offRatio >= DEVIATION_RATIO_THRESHOLD || maxConsecutiveFar >= SUSTAINED_DEVIATION_MIN_POINTS
    }

    fun simplifyTrack(
        points: List<LatLong>,
        toleranceMeters: Double = 12.0
    ): List<LatLong> {
        if (points.size <= 2) return points
        val keep = BooleanArray(points.size)
        keep[0] = true
        keep[points.lastIndex] = true
        douglasPeucker(points, 0, points.lastIndex, toleranceMeters, keep)
        val result = ArrayList<LatLong>()
        for (i in points.indices) {
            if (keep[i]) result.add(points[i])
        }
        return result
    }

    private fun douglasPeucker(
        points: List<LatLong>,
        startIdx: Int,
        endIdx: Int,
        toleranceMeters: Double,
        keep: BooleanArray
    ) {
        if (endIdx <= startIdx + 1) return
        val a = points[startIdx]
        val b = points[endIdx]
        val refLat = (a.latitude + b.latitude) * 0.5
        val metersPerDegLat = 111_320.0
        val metersPerDegLon = (111_320.0 * cos(Math.toRadians(refLat))).coerceAtLeast(1000.0)

        var maxDist = -1.0
        var farthestIdx = startIdx
        for (i in (startIdx + 1) until endIdx) {
            val p = points[i]
            val d = pointToSegmentDistanceMeters(p.latitude, p.longitude, a, b, metersPerDegLat, metersPerDegLon)
            if (d > maxDist) {
                maxDist = d
                farthestIdx = i
            }
        }

        if (maxDist > toleranceMeters && farthestIdx > startIdx && farthestIdx < endIdx) {
            keep[farthestIdx] = true
            douglasPeucker(points, startIdx, farthestIdx, toleranceMeters, keep)
            douglasPeucker(points, farthestIdx, endIdx, toleranceMeters, keep)
        }
    }

    fun selectWaypointsForRouting(
        points: List<LatLong>,
        maxTotalWaypoints: Int = 6
    ): List<LatLong> {
        if (points.size <= maxTotalWaypoints) return points
        val safeMax = maxTotalWaypoints.coerceAtLeast(2)
        val out = ArrayList<LatLong>(safeMax)
        val lastIdx = points.lastIndex
        val step = lastIdx.toDouble() / (safeMax - 1).toDouble()
        var prevIdx = -1
        for (k in 0 until safeMax) {
            val idx = if (k == safeMax - 1) lastIdx else (k * step).roundToInt().coerceIn(0, lastIdx)
            if (idx != prevIdx) {
                out.add(points[idx])
                prevIdx = idx
            }
        }
        return out
    }

    fun buildFallbackDrivenRoute(
        points: List<LatLong>,
        profile: RouteProfile,
        durationMs: Long
    ): OfflineRouteResult {
        val totalDistance = computeTrackDistanceMeters(points)
        val fallbackSpeedMps = when (profile) {
            RouteProfile.CAR -> 8.3
            RouteProfile.MOTO -> 10.5
            RouteProfile.FOOT -> 1.35
        }
        val safeDurationMs = durationMs.coerceAtLeast(
            ((totalDistance / fallbackSpeedMps) * 1000.0).toLong()
        )
        val steps = buildBasicStepsFromPolyline(points, totalDistance, safeDurationMs)
        return OfflineRouteResult(
            profile = profile,
            origin = points.first(),
            destination = points.last(),
            routePoints = points,
            offRoadTailPoints = emptyList(),
            offRoadTailMeters = 0.0,
            totalDistanceMeters = totalDistance,
            totalTimeMillis = safeDurationMs,
            steps = steps,
            corridorSummary = ""
        )
    }

    private fun buildBasicStepsFromPolyline(
        points: List<LatLong>,
        totalDistance: Double,
        totalDurationMs: Long
    ): List<RouteStep> {
        if (points.size < 2) return emptyList()
        val cumulative = RouteGeometry.computeCumulativeDistances(points)
        val steps = ArrayList<RouteStep>()

        var lastStepIdx = 0
        var lastStepDist = 0.0
        var stepCounter = 0

        for (i in 1 until points.lastIndex) {
            val prev = points[i - 1]
            val cur = points[i]
            val next = points[i + 1]
            val segDist = cumulative[i] - lastStepDist
            if (segDist < 45.0) continue

            val bIn = RouteGeometry.bearingDegrees(prev.latitude, prev.longitude, cur.latitude, cur.longitude)
            val bOut = RouteGeometry.bearingDegrees(cur.latitude, cur.longitude, next.latitude, next.longitude)
            val signedDelta = ((bOut - bIn + 540f) % 360f) - 180f
            val absDelta = kotlin.math.abs(signedDelta)
            if (absDelta < 32f) continue

            val (sign, text) = when {
                signedDelta <= -55f -> Instruction.TURN_LEFT to "Gira a la izquierda"
                signedDelta <= -32f -> Instruction.TURN_SLIGHT_LEFT to "Mantente a la izquierda"
                signedDelta >= 55f -> Instruction.TURN_RIGHT to "Gira a la derecha"
                else -> Instruction.TURN_SLIGHT_RIGHT to "Mantente a la derecha"
            }

            val stepTime = if (totalDistance > 1.0) {
                (totalDurationMs * (segDist / totalDistance)).toLong()
            } else {
                0L
            }

            steps.add(
                RouteStep(
                    index = stepCounter++,
                    sign = sign,
                    instructionText = text,
                    streetName = "",
                    distanceMeters = segDist,
                    timeMillis = stepTime,
                    lat = points[lastStepIdx].latitude,
                    lon = points[lastStepIdx].longitude
                )
            )
            lastStepIdx = i
            lastStepDist = cumulative[i]
        }

        val finalSegDist = (totalDistance - lastStepDist).coerceAtLeast(0.0)
        val finalTime = if (totalDistance > 1.0) {
            (totalDurationMs * (finalSegDist / totalDistance)).toLong()
        } else {
            0L
        }
        steps.add(
            RouteStep(
                index = stepCounter++,
                sign = Instruction.CONTINUE_ON_STREET,
                instructionText = "Continúa hacia tu destino",
                streetName = "",
                distanceMeters = finalSegDist,
                timeMillis = finalTime,
                lat = points[lastStepIdx].latitude,
                lon = points[lastStepIdx].longitude
            )
        )
        steps.add(
            RouteStep(
                index = stepCounter,
                sign = Instruction.FINISH,
                instructionText = "Has llegado a tu destino",
                streetName = "",
                distanceMeters = 0.0,
                timeMillis = 0L,
                lat = points.last().latitude,
                lon = points.last().longitude
            )
        )
        return steps
    }

    /**
     * Geometric similarity check so two genuinely different corridors of similar length
     * are both preserved as route options.
     */
    fun isDuplicateRoute(
        a: OfflineRouteResult,
        b: OfflineRouteResult,
        maxMeanDeviationMeters: Double = 35.0
    ): Boolean {
        if (a.routePoints.size < 2 || b.routePoints.size < 2) return false
        val lenDiff = kotlin.math.abs(a.totalDistanceMeters - b.totalDistanceMeters)
        val lenRef = maxOf(a.totalDistanceMeters, b.totalDistanceMeters, 1.0)
        if (lenDiff > maxOf(150.0, lenRef * 0.12)) return false

        val samples = 12
        val lastIdx = a.routePoints.lastIndex
        var sumDist = 0.0
        for (k in 0..samples) {
            val idx = ((k.toDouble() / samples.toDouble()) * lastIdx).roundToInt().coerceIn(0, lastIdx)
            val pt = a.routePoints[idx]
            sumDist += minDistanceToPolylineMeters(pt.latitude, pt.longitude, b.routePoints)
        }
        return (sumDist / (samples + 1)) <= maxMeanDeviationMeters
    }

    fun minDistanceToPolylineMeters(
        lat: Double,
        lon: Double,
        polyline: List<LatLong>
    ): Double {
        if (polyline.isEmpty()) return Double.MAX_VALUE
        if (polyline.size == 1) {
            return OfflineLocationTracker.haversineMeters(lat, lon, polyline[0].latitude, polyline[0].longitude)
        }
        val metersPerDegLat = 111_320.0
        val metersPerDegLon = (111_320.0 * cos(Math.toRadians(lat))).coerceAtLeast(1000.0)
        var minDist = Double.MAX_VALUE
        for (i in 0 until polyline.lastIndex) {
            val d = pointToSegmentDistanceMeters(
                lat, lon, polyline[i], polyline[i + 1], metersPerDegLat, metersPerDegLon
            )
            if (d < minDist) minDist = d
        }
        return minDist
    }

    private fun pointToSegmentDistanceMeters(
        lat: Double,
        lon: Double,
        a: LatLong,
        b: LatLong,
        metersPerDegLat: Double,
        metersPerDegLon: Double
    ): Double {
        val ax = (a.longitude - lon) * metersPerDegLon
        val ay = (a.latitude - lat) * metersPerDegLat
        val bx = (b.longitude - lon) * metersPerDegLon
        val by = (b.latitude - lat) * metersPerDegLat
        val dx = bx - ax
        val dy = by - ay
        val lenSq = dx * dx + dy * dy
        val t = if (lenSq > 1e-6) ((-ax * dx - ay * dy) / lenSq).coerceIn(0.0, 1.0) else 0.0
        val px = ax + t * dx
        val py = ay + t * dy
        return sqrt(px * px + py * py)
    }
}
