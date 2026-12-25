package com.example

import android.app.Application
import android.location.LocationManager
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppBackupSnapshot
import com.example.data.local.AppDatabase
import com.example.data.local.OfflineBackupCodec
import com.example.data.local.OfflineBackupManager
import com.example.data.local.RouteHistoryEntity
import com.example.data.local.SavedPlaceEntity
import com.example.data.local.SearchedLocationEntity
import com.example.location.OfflineLocationTracker
import com.example.map.OfflineMapDataManager
import com.example.map.OfflineRouteResult
import com.example.map.OsmAlertType
import com.example.map.OsmHazardPoint
import com.example.map.OsmRoadAlerts
import com.example.map.RouteBlockZone
import com.example.map.RouteProfile
import com.example.map.RouteStep
import com.graphhopper.GHRequest
import com.graphhopper.routing.ev.RoadClass
import com.graphhopper.routing.ev.Surface
import com.graphhopper.routing.ev.TrackType
import com.graphhopper.routing.util.EncodingManager
import com.graphhopper.util.Parameters
import com.example.navigation.OfflineNavigationController
import com.example.ui.ArrivalSharePrompt
import com.example.ui.components.TwoFingerGestureMode
import com.example.ui.components.applyTwoFingerRotationDelta
import com.example.ui.components.classifyTwoFingerGesture
import com.example.ui.components.computeMapCanvasRotationDegrees
import com.example.ui.components.computeZoomForRouteBounds
import com.example.update.GitHubAppUpdater
import com.example.util.LocationShareFormatter
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import java.util.Calendar
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mapsforge.core.model.LatLong
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BlockedTurnAndDetourTest {

    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun filterSafeBlockZonesExcludesQueryPointOverlapsAndFormatsHint() {
        val startLat = 13.7000
        val startLon = -89.2000
        val endLat = 13.7100
        val endLon = -89.2000

        // Too close to start (5m) and too close to end (8m) must be excluded; 500m away kept
        val nearStart = RouteBlockZone(13.700045, -89.2000, 14.0)
        val nearEnd = RouteBlockZone(13.70993, -89.2000, 14.0)
        val midRoute = RouteBlockZone(13.7050, -89.2000, 14.0)

        val filtered = OfflineMapDataManager.filterSafeBlockZones(
            startLat = startLat,
            startLon = startLon,
            endLat = endLat,
            endLon = endLon,
            zones = listOf(nearStart, nearEnd, midRoute)
        )
        assertEquals(1, filtered.size)
        assertEquals(13.7050, filtered.first().latitude, 1e-6)

        val formatted = OfflineMapDataManager.formatBlockAreaHint(
            listOf(midRoute, RouteBlockZone(13.7060, -89.2010, 16.0))
        )
        assertTrue(formatted.contains(";"))
        assertTrue(formatted.contains("13.705000,-89.200000,14.0"))
    }

    @Test
    fun gpsFilterSuppressesCoarseNetworkJumpsWhenGpsFresh() {
        val now = 20_000L
        val recentGpsAt = 17_000L

        // Reject coarse network fix while GPS is recent
        assertFalse(
            OfflineLocationTracker.shouldAcceptLocationFix(
                provider = LocationManager.NETWORK_PROVIDER,
                accuracyMeters = 25f,
                nowElapsedMs = now,
                lastGpsFixElapsedMs = recentGpsAt,
                hasAnyFix = true
            )
        )
        // Reject very noisy GPS fix once we have a lock
        assertFalse(
            OfflineLocationTracker.shouldAcceptLocationFix(
                provider = LocationManager.GPS_PROVIDER,
                accuracyMeters = 140f,
                nowElapsedMs = now,
                lastGpsFixElapsedMs = recentGpsAt,
                hasAnyFix = true
            )
        )
        // Accept clean GPS fix
        assertTrue(
            OfflineLocationTracker.shouldAcceptLocationFix(
                provider = LocationManager.GPS_PROVIDER,
                accuracyMeters = 8f,
                nowElapsedMs = now,
                lastGpsFixElapsedMs = recentGpsAt,
                hasAnyFix = true
            )
        )
        // Reject 2-hour-old cached fix (Centro Histórico problem)
        val nowWall = 1_700_000_000_000L
        assertFalse(
            OfflineLocationTracker.isFreshFixTimestamp(
                fixTimeWallMs = nowWall - 2L * 3_600_000L,
                nowWallMs = nowWall
            )
        )
        // Accept recent cached fix within 2 minutes
        assertTrue(
            OfflineLocationTracker.isFreshFixTimestamp(
                fixTimeWallMs = nowWall - 30_000L,
                nowWallMs = nowWall
            )
        )
        // After standby gap (>45s without fix), accept cold-start recovery fix up to 250m
        assertTrue(
            OfflineLocationTracker.shouldAcceptLocationFix(
                provider = LocationManager.GPS_PROVIDER,
                accuracyMeters = 140f,
                nowElapsedMs = 80_000L,
                lastGpsFixElapsedMs = 10_000L,
                hasAnyFix = true,
                lastAcceptedFixElapsedMs = 10_000L
            )
        )

        // Indoor stationary spikes (8 km/h = 2.2 m/s, 44 km/h = 12.2 m/s) must stay 0 km/h
        val filter = OfflineLocationTracker.GpsMotionFilter()
        val s0 = filter.update(13.70500, -89.24000, 18f, 0f, true, 1.5f, LocationManager.GPS_PROVIDER, 1_000L)
        assertEquals(0f, s0, 1e-3f)
        // Single indoor bounce claiming 44 km/h with huge speed uncertainty or zero real departure distance -> 0
        val spike1 = filter.update(13.70502, -89.24000, 18f, 12.2f, true, 8.0f, LocationManager.GPS_PROVIDER, 2_000L)
        assertEquals(0f, spike1, 1e-3f)
        // Single fix without consecutive movement even if speedAccuracy small -> still 0 until confirmed
        val spike2 = filter.update(13.70503, -89.24001, 14f, 2.3f, true, 1.5f, LocationManager.GPS_PROVIDER, 3_000L)
        assertEquals(0f, spike2, 1e-3f)
        // Network provider synthetic speed is always rejected
        val netSpike = filter.update(13.70550, -89.24000, 25f, 15.0f, true, 1.0f, LocationManager.NETWORK_PROVIDER, 4_000L)
        assertEquals(0f, netSpike, 1e-3f)
        // Real sustained driving across consecutive fixes unlocks speed
        val move1 = filter.update(13.70560, -89.24000, 8f, 8.0f, true, 1.0f, LocationManager.GPS_PROVIDER, 5_000L)
        assertEquals(0f, move1, 1e-3f)
        val move2 = filter.update(13.70570, -89.24000, 8f, 8.2f, true, 1.0f, LocationManager.GPS_PROVIDER, 6_000L)
        assertTrue("Expected real driving speed > 6 m/s after sustained movement, got $move2", move2 > 6.0f)
    }


    @Test
    fun bundledTurnRestrictedGraphRoutesCarWithHeadingAndBlockArea() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val offlineDir = java.io.File(app.filesDir, "offline_sv").apply { mkdirs() }
        val dummyMap = ByteArray(120_000)
        "mapsforge binary OSM".toByteArray(Charsets.US_ASCII).copyInto(dummyMap)
        java.io.File(offlineDir, "el-salvador.map").writeBytes(dummyMap)
        val manager = OfflineMapDataManager(app)
        val init = manager.initialize {}
        assertTrue("Expected Ready init state, got $init", init is com.example.map.OfflineInitState.Ready)

        // Route inside San Salvador with heading + block zone using turn_costs=true + ASTAR_BI
        val routeRes = manager.calculateRoute(
            startLat = 13.6985,
            startLon = -89.1914,
            endLat = 13.7015,
            endLon = -89.2245,
            profile = RouteProfile.CAR,
            originBearingDegrees = 270f,
            blockedZones = listOf(RouteBlockZone(13.6992, -89.2050, 14.0))
        )
        assertTrue("Route failed: ${routeRes.exceptionOrNull()}", routeRes.isSuccess)
        val route = routeRes.getOrThrow()
        assertTrue(route.totalDistanceMeters > 500.0)
        assertTrue(route.steps.isNotEmpty())

        // Verify live speed limit lookup on Salvador del Mundo
        val roadInfo = manager.findNearestRoadInfo(13.7015, -89.2245, isCarProfile = true)
        assertNotNull(roadInfo)
        assertNotNull(roadInfo!!.speedLimitKmh)
        assertTrue(roadInfo.speedLimitKmh!! in 20..100)

        // Verify GraphHopper car weighting strictly forbids wrong-way and prohibited edges (returns Infinity)
        val gh = manager.getHopperForTesting()!!
        val carAccessEnc = gh.encodingManager.getBooleanEncodedValue(EncodingManager.getKey("car", "access"))
        val roadClassEnc = gh.encodingManager.getEnumEncodedValue(
            com.graphhopper.routing.ev.RoadClass.KEY,
            com.graphhopper.routing.ev.RoadClass::class.java
        )
        val carProfile = gh.profiles.first { it.name == "car" }
        val carWeighting = gh.createWeighting(carProfile, com.graphhopper.util.PMap())
        val baseGraph = gh.graphHopperStorage.baseGraph
        val edgeIter = baseGraph.allEdges
        var checkedOneWay = false
        var checkedProhibited = false
        var checkedAdmissibilityAndHierarchy = 0
        while (edgeIter.next() && (!checkedOneWay || !checkedProhibited || checkedAdmissibilityAndHierarchy < 50)) {
            val fwd = edgeIter.get(carAccessEnc)
            val bwd = edgeIter.getReverse(carAccessEnc)
            if (fwd && !bwd && !checkedOneWay) {
                assertTrue(carWeighting.calcEdgeWeight(edgeIter, false).isFinite())
                assertTrue(carWeighting.calcEdgeWeight(edgeIter, true).isInfinite())
                checkedOneWay = true
            } else if (!fwd && !bwd && !checkedProhibited) {
                assertTrue(carWeighting.calcEdgeWeight(edgeIter, false).isInfinite())
                assertTrue(carWeighting.calcEdgeWeight(edgeIter, true).isInfinite())
                checkedProhibited = true
            }
            if (fwd && checkedAdmissibilityAndHierarchy < 50) {
                val w = carWeighting.calcEdgeWeight(edgeIter, false)
                val minW = carWeighting.getMinWeight(edgeIter.distance)
                assertTrue("A* admissibility violated on edge ${edgeIter.edge}: w=$w < minW=$minW", w + 1e-9 >= minW)
                val rc = edgeIter.get(roadClassEnc)
                if (rc == RoadClass.UNCLASSIFIED || rc == RoadClass.RESIDENTIAL) {
                    val millisSec = carWeighting.calcEdgeMillis(edgeIter, false) / 1000.0
                    assertTrue("Expected lonely/residential edge penalty >= 1.65x time, got w=$w millisSec=$millisSec", w >= millisSec * 1.65)
                }
                checkedAdmissibilityAndHierarchy++
            }
        }
        assertTrue("Expected at least one one-way edge in El Salvador graph", checkedOneWay)
        assertTrue("Expected at least one car-prohibited edge in El Salvador graph", checkedProhibited)

        // Verify snapping onto trunk highway (Bulevar Monseñor Romero -> Santa Tecla) succeeds without snap prevention failure
        val trunkRouteRes = manager.calculateRoute(
            startLat = 13.6860,
            startLon = -89.2615,
            endLat = 13.6768,
            endLon = -89.2797,
            profile = RouteProfile.CAR,
            originBearingDegrees = null
        )
        assertTrue("Trunk highway route failed: ${trunkRouteRes.exceptionOrNull()}", trunkRouteRes.isSuccess)
        assertTrue(trunkRouteRes.getOrThrow().steps.isNotEmpty())

        val avgSpeedEnc = gh.encodingManager.getDecimalEncodedValue(EncodingManager.getKey("car", "average_speed"))
        val diagPMap = com.graphhopper.util.PMap()
        listOf(
            "SS->Puerto" to listOf(13.6929, -89.2182, 13.488835, -89.319140),
            "Puerto->Teotepeque" to listOf(13.488835, -89.319140, 13.593533, -89.518876),
            "SS->Teotepeque" to listOf(13.6929, -89.2182, 13.593533, -89.518876)
        ).forEach { (label, coords) ->
            val r = manager.calculateRoute(coords[0], coords[1], coords[2], coords[3], RouteProfile.CAR).getOrThrow()
            println("ROUTE_DIAG $label dist=${r.totalDistanceMeters.toInt()}m time=${r.totalTimeMillis / 60000}min")
            r.steps.forEach { s ->
                val snap = gh.locationIndex.findClosest(s.lat, s.lon, com.graphhopper.routing.util.EdgeFilter.ALL_EDGES)
                val rc = if (snap.isValid) snap.closestEdge.get(roadClassEnc) else null
                val spd = if (snap.isValid) snap.closestEdge.get(avgSpeedEnc) else 0.0
                println("  step: ${s.streetName} [rc=$rc spd=$spd] (${s.distanceMeters.toInt()}m, ${(s.timeMillis/1000)}s)")
            }
        }

        val teotepequeAltRes = manager.calculateAlternativeRoutes(
            startLat = 13.6929,
            startLon = -89.2182,
            endLat = 13.593533,
            endLon = -89.518876,
            profile = RouteProfile.CAR,
            originBearingDegrees = null
        )
        assertTrue("Teotepeque alternatives failed: ${teotepequeAltRes.exceptionOrNull()}", teotepequeAltRes.isSuccess)
        val teotepequeOptions = teotepequeAltRes.getOrThrow()
        assertTrue("Expected at least 1 route to Teotepeque", teotepequeOptions.isNotEmpty())
        val mainTeotepeque = teotepequeOptions.first()
        assertTrue(
            "Expected paved Puerto/Litoral highway corridor (>=60km) instead of mountain shortcut, got ${mainTeotepeque.totalDistanceMeters}",
            mainTeotepeque.totalDistanceMeters >= 60_000.0
        )
        assertTrue("Expected non-empty corridorSummary", mainTeotepeque.corridorSummary.isNotBlank())

        val surfaceEnc = gh.encodingManager.getEnumEncodedValue(Surface.KEY, Surface::class.java)
        val trackTypeEnc = gh.encodingManager.getEnumEncodedValue(TrackType.KEY, TrackType::class.java)
        val penaltyIter = baseGraph.allEdges
        var checkedUnpavedPenalty = false
        while (penaltyIter.next() && !checkedUnpavedPenalty) {
            if (penaltyIter.get(carAccessEnc)) {
                val surf = penaltyIter.get(surfaceEnc)
                val track = penaltyIter.get(trackTypeEnc)
                if (surf == Surface.DIRT || surf == Surface.GRAVEL || surf == Surface.UNPAVED || track == TrackType.GRADE4 || track == TrackType.GRADE5) {
                    val w = carWeighting.calcEdgeWeight(penaltyIter, false)
                    val millisSec = carWeighting.calcEdgeMillis(penaltyIter, false) / 1000.0
                    assertTrue("Expected unpaved/track penalty >= 2.0x time, got w=$w millisSec=$millisSec", w >= millisSec * 2.0)
                    checkedUnpavedPenalty = true
                }
            }
        }
        assertTrue("Expected at least one unpaved/track edge in El Salvador graph", checkedUnpavedPenalty)

        // Nearby destination within 20m on same one-way street must NOT generate a 400m block loop
        val sameCurbRes = manager.calculateAlternativeRoutes(
            startLat = 13.70480,
            startLon = -89.24050,
            endLat = 13.70492,
            endLon = -89.24055,
            profile = RouteProfile.CAR,
            originBearingDegrees = null
        )
        assertTrue("Same-curb route failed: ${sameCurbRes.exceptionOrNull()}", sameCurbRes.isSuccess)
        val sameCurb = sameCurbRes.getOrThrow().first()
        assertTrue(
            "Expected direct arrival (<40m) instead of block loop, got ${sameCurb.totalDistanceMeters}m",
            sameCurb.totalDistanceMeters < 40.0
        )
        assertEquals(0L, sameCurb.totalTimeMillis)

        manager.close()
    }

    @Test
    fun departureHeadingSuppressesStaleMemoryOnInitialRouteAndUsesLiveSpeedBearing() {
        val parkedGps = com.example.location.GpsPosition(
            latitude = 13.6985,
            longitude = -89.1914,
            accuracyMeters = 6f,
            bearing = 180f,
            speedMps = 0.8f,
            provider = LocationManager.GPS_PROVIDER,
            timestamp = 1_000L
        )
        val movingGps = parkedGps.copy(speedMps = 10.0f, bearing = 270f)

        // Initial route preview while parked must NOT use stale 2-minute-old heading
        assertNull(
            OfflineNavigationController.resolveEffectiveDepartureBearing(
                gps = parkedGps,
                lastReliableHeadingDeg = 90f,
                lastReliableHeadingElapsedMs = 10_000L,
                nowElapsedMs = 40_000L,
                profile = RouteProfile.CAR,
                isReroute = false
            )
        )

        // Moving car uses live GPS bearing
        assertEquals(
            270f,
            OfflineNavigationController.resolveEffectiveDepartureBearing(
                gps = movingGps,
                lastReliableHeadingDeg = 90f,
                lastReliableHeadingElapsedMs = 10_000L,
                nowElapsedMs = 40_000L,
                profile = RouteProfile.CAR,
                isReroute = false
            )!!,
            1e-3f
        )

        // Reroute uses short 8s momentum fallback when paused at an intersection, but discards >12s old memory
        assertEquals(
            90f,
            OfflineNavigationController.resolveEffectiveDepartureBearing(
                gps = parkedGps,
                lastReliableHeadingDeg = 90f,
                lastReliableHeadingElapsedMs = 32_000L,
                nowElapsedMs = 40_000L,
                profile = RouteProfile.CAR,
                isReroute = true
            )!!,
            1e-3f
        )
        assertNull(
            OfflineNavigationController.resolveEffectiveDepartureBearing(
                gps = parkedGps,
                lastReliableHeadingDeg = 90f,
                lastReliableHeadingElapsedMs = 10_000L,
                nowElapsedMs = 40_000L,
                profile = RouteProfile.CAR,
                isReroute = true
            )
        )

        // Foot profile never locks car heading
        assertNull(
            OfflineNavigationController.resolveEffectiveDepartureBearing(
                gps = movingGps,
                lastReliableHeadingDeg = 90f,
                lastReliableHeadingElapsedMs = 38_000L,
                nowElapsedMs = 40_000L,
                profile = RouteProfile.FOOT,
                isReroute = true
            )
        )
    }

    @Test
    fun speedLimitNormalizationAndAutomaticOsmAlertsWorkAccurately() {
        // CarFlagEncoder stores 0.9 * maxspeed
        assertEquals(60, OsmRoadAlerts.normalizeOsmSpeedLimitKmh(54.0, RoadClass.PRIMARY))
        assertEquals(80, OsmRoadAlerts.normalizeOsmSpeedLimitKmh(72.0, RoadClass.TRUNK))
        assertEquals(40, OsmRoadAlerts.normalizeOsmSpeedLimitKmh(36.0, RoadClass.RESIDENTIAL))
        assertEquals(30, OsmRoadAlerts.normalizeOsmSpeedLimitKmh(0.0, RoadClass.LIVING_STREET))

        val curLat = 13.70000
        val curLon = -89.22000
        // ~75m North of driver (heading 0 deg North)
        val aheadLat = 13.70067
        val aheadLon = -89.22000
        // ~75m South of driver (behind)
        val behindLat = 13.69933
        val behindLon = -89.22000

        // 1. Overspeeding (> limit + 5) triggers SPEED_LIMIT
        val overspeedAlert = OsmRoadAlerts.evaluateAutomaticRoadAlert(
            currentLat = curLat,
            currentLon = curLon,
            headingDeg = 0f,
            speedKmh = 68,
            speedLimitKmh = 60,
            routePoints = null,
            nearestRouteSegmentIndex = 0,
            trafficSignalsLat = doubleArrayOf(aheadLat),
            trafficSignalsLon = doubleArrayOf(aheadLon),
            tileHazards = emptyList(),
            isCarProfile = true
        )
        assertNotNull(overspeedAlert)
        assertEquals(OsmAlertType.SPEED_LIMIT, overspeedAlert!!.type)
        assertEquals(60, overspeedAlert.speedLimitKmh)

        // 2. Legal speed ignores signal behind, alerts for signal ahead
        val signalAlert = OsmRoadAlerts.evaluateAutomaticRoadAlert(
            currentLat = curLat,
            currentLon = curLon,
            headingDeg = 0f,
            speedKmh = 45,
            speedLimitKmh = 60,
            routePoints = null,
            nearestRouteSegmentIndex = 0,
            trafficSignalsLat = doubleArrayOf(behindLat, aheadLat),
            trafficSignalsLon = doubleArrayOf(behindLon, aheadLon),
            tileHazards = emptyList(),
            isCarProfile = true
        )
        assertNotNull(signalAlert)
        assertEquals(OsmAlertType.TRAFFIC_SIGNAL, signalAlert!!.type)
        assertTrue(signalAlert.distanceMeters!! in 60..90)

        // 3. Signal behind only -> no alert
        val behindOnly = OsmRoadAlerts.evaluateAutomaticRoadAlert(
            currentLat = curLat,
            currentLon = curLon,
            headingDeg = 0f,
            speedKmh = 45,
            speedLimitKmh = 60,
            routePoints = null,
            nearestRouteSegmentIndex = 0,
            trafficSignalsLat = doubleArrayOf(behindLat),
            trafficSignalsLon = doubleArrayOf(behindLon),
            tileHazards = emptyList(),
            isCarProfile = true
        )
        assertNull(behindOnly)

        // 4. Crossing / stop / speed bump hazards trigger when ahead on route corridor
        val route = listOf(LatLong(curLat, curLon), LatLong(13.70200, curLon))
        val crossingAlert = OsmRoadAlerts.evaluateAutomaticRoadAlert(
            currentLat = curLat,
            currentLon = curLon,
            headingDeg = 0f,
            speedKmh = 40,
            speedLimitKmh = 50,
            routePoints = route,
            nearestRouteSegmentIndex = 0,
            trafficSignalsLat = DoubleArray(0),
            trafficSignalsLon = DoubleArray(0),
            tileHazards = listOf(
                OsmHazardPoint(OsmAlertType.PEDESTRIAN_CROSSING, aheadLat, aheadLon)
            ),
            isCarProfile = true
        )
        assertNotNull(crossingAlert)
        assertEquals(OsmAlertType.PEDESTRIAN_CROSSING, crossingAlert!!.type)

        // 5. Foot profile suppresses driving alerts
        val footAlert = OsmRoadAlerts.evaluateAutomaticRoadAlert(
            currentLat = curLat,
            currentLon = curLon,
            headingDeg = 0f,
            speedKmh = 10,
            speedLimitKmh = 40,
            routePoints = route,
            nearestRouteSegmentIndex = 0,
            trafficSignalsLat = doubleArrayOf(aheadLat),
            trafficSignalsLon = doubleArrayOf(aheadLon),
            tileHazards = emptyList(),
            isCarProfile = false
        )
        assertNull(footAlert)
    }

    @Test
    fun arrivalShareTriggersAtDestinationAndFormatsGoogleMapsAndWazeLinks() {
        assertEquals(30, ArrivalSharePrompt.ARRIVAL_SHARE_TIMEOUT_SECONDS)

        val destLat = 13.692900
        val destLon = -89.218200

        // Too far (200m) -> must NOT trigger
        assertFalse(
            OfflineNavigationController.shouldTriggerArrivalShare(
                alreadyShownForTrip = false,
                isNavigating = true,
                hasRoute = true,
                hasManualOrigin = false,
                gpsLat = 13.694700,
                gpsLon = -89.218200,
                gpsAccuracyMeters = 8f,
                destLat = destLat,
                destLon = destLon
            )
        )

        // Manual preview origin -> must NOT trigger
        assertFalse(
            OfflineNavigationController.shouldTriggerArrivalShare(
                alreadyShownForTrip = false,
                isNavigating = true,
                hasRoute = true,
                hasManualOrigin = true,
                gpsLat = destLat,
                gpsLon = destLon,
                gpsAccuracyMeters = 8f,
                destLat = destLat,
                destLon = destLon
            )
        )

        // Within 40m with valid GPS lock -> triggers
        assertTrue(
            OfflineNavigationController.shouldTriggerArrivalShare(
                alreadyShownForTrip = false,
                isNavigating = true,
                hasRoute = true,
                hasManualOrigin = false,
                gpsLat = 13.692980,
                gpsLon = -89.218210,
                gpsAccuracyMeters = 10f,
                destLat = destLat,
                destLon = destLon
            )
        )

        // Already shown for current trip -> does NOT repeat
        assertFalse(
            OfflineNavigationController.shouldTriggerArrivalShare(
                alreadyShownForTrip = true,
                isNavigating = true,
                hasRoute = true,
                hasManualOrigin = false,
                gpsLat = destLat,
                gpsLon = destLon,
                gpsAccuracyMeters = 8f,
                destLat = destLat,
                destLon = destLon
            )
        )

        val msg = LocationShareFormatter.buildShareMessage("Metrocentro", destLat, destLon)
        assertTrue(msg.contains("https://maps.google.com/?q=13.692900,-89.218200"))
        assertTrue(msg.contains("https://waze.com/ul?ll=13.692900,-89.218200&navigate=yes"))
        assertTrue(msg.contains("Metrocentro"))
    }

    @Test
    fun automaticDayNightScheduleFollows6AmTo6PmWindow() {
        // Night hours: 18:00 through 05:59
        assertTrue(OfflineNavigationController.isNightTimeForHour(0))
        assertTrue(OfflineNavigationController.isNightTimeForHour(5))
        assertTrue(OfflineNavigationController.isNightTimeForHour(18))
        assertTrue(OfflineNavigationController.isNightTimeForHour(23))

        // Day hours: 06:00 through 17:59
        assertFalse(OfflineNavigationController.isNightTimeForHour(6))
        assertFalse(OfflineNavigationController.isNightTimeForHour(12))
        assertFalse(OfflineNavigationController.isNightTimeForHour(17))

        val beforeDawn = Calendar.getInstance().apply {
            set(2026, Calendar.MAY, 10, 5, 59, 30)
            set(Calendar.MILLISECOND, 0)
        }
        assertTrue(OfflineNavigationController.isNightTimeNow(beforeDawn))
        assertEquals(30_000L, OfflineNavigationController.millisUntilNextDayNightBoundary(beforeDawn))

        val daytime = Calendar.getInstance().apply {
            set(2026, Calendar.MAY, 10, 17, 59, 45)
            set(Calendar.MILLISECOND, 0)
        }
        assertFalse(OfflineNavigationController.isNightTimeNow(daytime))
        assertEquals(15_000L, OfflineNavigationController.millisUntilNextDayNightBoundary(daytime))

        val evening = Calendar.getInstance().apply {
            set(2026, Calendar.MAY, 10, 18, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        assertTrue(OfflineNavigationController.isNightTimeNow(evening))
        assertEquals(12L * 3_600_000L, OfflineNavigationController.millisUntilNextDayNightBoundary(evening))
    }

    @Test
    fun releaseNotesVersionIs121AndPersistsDismissal() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        assertEquals("1.21", OfflineNavigationController.APP_RELEASE_VERSION)
        assertTrue(OfflineNavigationController.shouldShowReleaseNotesOnLaunch(app, "1.21"))

        OfflineNavigationController.markReleaseNotesSeen(app, "1.21")
        assertFalse(OfflineNavigationController.shouldShowReleaseNotesOnLaunch(app, "1.21"))
        assertTrue(OfflineNavigationController.shouldShowReleaseNotesOnLaunch(app, "1.22"))
    }

    @Test
    fun selectedMascotDefaultsToJalapenoAndPersistsLocally() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        assertEquals(
            com.example.ui.components.RutaSvMascot.JALAPENO,
            OfflineNavigationController.loadSelectedMascot(app)
        )
        listOf(
            com.example.ui.components.RutaSvMascot.PLATANITOS,
            com.example.ui.components.RutaSvMascot.MAX_MANI,
            com.example.ui.components.RutaSvMascot.PUPUSAS,
            com.example.ui.components.RutaSvMascot.FRUTSI,
            com.example.ui.components.RutaSvMascot.NACHO
        ).forEach { mascot ->
            OfflineNavigationController.saveSelectedMascot(app, mascot)
            assertEquals(mascot, OfflineNavigationController.loadSelectedMascot(app))
        }
        assertEquals(
            com.example.ui.components.RutaSvMascot.JALAPENO,
            com.example.ui.components.RutaSvMascot.fromId("desconocida")
        )
    }

    @Test
    fun userNicknameSanitizationAndPersistenceWorksLocally() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        assertEquals("", OfflineNavigationController.loadUserNickname(app))

        OfflineNavigationController.saveUserNickname(app, "  Kevin   El\nCapitan  ")
        assertEquals("Kevin El Capitan", OfflineNavigationController.loadUserNickname(app))

        OfflineNavigationController.saveUserNickname(app, "NombreMuyLargoDeMasDeVeinticuatroCaracteres")
        assertEquals(24, OfflineNavigationController.loadUserNickname(app).length)

        OfflineNavigationController.saveUserNickname(app, "   ")
        assertEquals("", OfflineNavigationController.loadUserNickname(app))
    }

    @Test
    fun routeOverviewBoundsAndZoomFitEntireRoute() {
        val origin = LatLong(13.6929, -89.2182)
        val mid = LatLong(13.8400, -89.3800)
        val dest = LatLong(13.9942, -89.5597)
        val route = OfflineRouteResult(
            profile = RouteProfile.CAR,
            origin = origin,
            destination = dest,
            routePoints = listOf(origin, mid, dest),
            offRoadTailPoints = emptyList(),
            offRoadTailMeters = 0.0,
            totalDistanceMeters = 58_000.0,
            totalTimeMillis = 3_600_000L,
            steps = emptyList()
        )
        val target = OfflineNavigationController.buildRouteOverviewFocusTarget(route)
        val bounds = target.overviewBounds
        assertNotNull(bounds)
        assertEquals(13.6929, bounds!!.minLat, 1e-6)
        assertEquals(13.9942, bounds.maxLat, 1e-6)
        assertEquals(-89.5597, bounds.minLon, 1e-6)
        assertEquals(-89.2182, bounds.maxLon, 1e-6)

        val longTripZoom = computeZoomForRouteBounds(bounds, viewportWidthPx = 1080, viewportHeightPx = 2400).toInt()
        assertTrue("Expected wide overview zoom in 8..13 for San Salvador->Santa Ana, got $longTripZoom", longTripZoom in 8..13)
    }

    @Test
    fun twoFingerGestureClassifierSeparatesTwistRotateFromPinchZoom() {
        val density = 3f
        // Close fingers (36dp apart) twisting 7 deg with tiny 4dp accidental spread -> ROTATE, never zoom
        assertEquals(
            TwoFingerGestureMode.ROTATE,
            classifyTwoFingerGesture(
                initialSpanPx = 36f * density,
                currentSpanPx = 40f * density,
                accumulatedTwistDeg = 7f,
                density = density
            )
        )

        // Spreading fingers noticeably (22dp change, >11%) with minimal 2 deg drift -> PINCH_ZOOM, never rotate
        assertEquals(
            TwoFingerGestureMode.PINCH_ZOOM,
            classifyTwoFingerGesture(
                initialSpanPx = 70f * density,
                currentSpanPx = 92f * density,
                accumulatedTwistDeg = 2f,
                density = density
            )
        )

        // Tiny jitter before clear intent -> UNDECIDED
        assertEquals(
            TwoFingerGestureMode.UNDECIDED,
            classifyTwoFingerGesture(
                initialSpanPx = 60f * density,
                currentSpanPx = 64f * density,
                accumulatedTwistDeg = 2f,
                density = density
            )
        )

        // Two-finger twist is inverted while auto arrow-following rotation stays un-inverted
        val afterCwFingerTwist = applyTwoFingerRotationDelta(0f, 30f)
        assertEquals(330f, afterCwFingerTwist, 1e-3f)
        assertEquals(-330f, computeMapCanvasRotationDegrees(0f, afterCwFingerTwist), 1e-3f)
        // Driving East (90 deg) with no manual offset still rotates map -90 deg to follow the arrow
        assertEquals(-90f, computeMapCanvasRotationDegrees(90f, 0f), 1e-3f)
    }

    @Test
    fun gitHubUpdaterParsesReleasesAndComparesVersionsSilently() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        assertEquals("1.21", GitHubAppUpdater.getInstalledVersionName(app))

        assertEquals("1.20", GitHubAppUpdater.normalizeVersionTag("v1.20"))
        assertEquals("2.1.0", GitHubAppUpdater.normalizeVersionTag(" V2.1.0 "))

        assertTrue(GitHubAppUpdater.isRemoteVersionNewer("1.20", "1.0.9"))
        assertTrue(GitHubAppUpdater.isRemoteVersionNewer("1.20", "1.19"))
        assertTrue(GitHubAppUpdater.isRemoteVersionNewer("1.21", "1.20"))
        assertTrue(GitHubAppUpdater.isRemoteVersionNewer("v1.20.1", "1.20"))
        assertTrue(GitHubAppUpdater.isRemoteVersionNewer("2.0.0", "1.20"))
        assertFalse(GitHubAppUpdater.isRemoteVersionNewer("1.20", "1.20"))
        assertFalse(GitHubAppUpdater.isRemoteVersionNewer("1.19", "1.20"))

        val validJson = """
            {
              "tag_name": "v1.21",
              "draft": false,
              "assets": [
                {
                  "name": "checksums.txt",
                  "browser_download_url": "https://github.com/kevinardoxd790-wq/Ruta-sv12/releases/download/v1.21/checksums.txt"
                },
                {
                  "name": "RutaSV-Offline-release.apk",
                  "browser_download_url": "https://github.com/kevinardoxd790-wq/Ruta-sv12/releases/download/v1.21/RutaSV-Offline-release.apk"
                }
              ]
            }
        """.trimIndent()
        val parsed = GitHubAppUpdater.parseLatestReleaseJson(validJson)
        assertNotNull(parsed)
        assertEquals("1.21", parsed!!.remoteVersion)
        assertEquals(
            "https://github.com/kevinardoxd790-wq/Ruta-sv12/releases/download/v1.21/RutaSV-Offline-release.apk",
            parsed.apkDownloadUrl
        )
        assertTrue(GitHubAppUpdater.isRemoteVersionNewer(parsed.remoteVersion, "1.20"))

        // Untrusted non-GitHub or HTTP URL must be rejected
        val untrustedJson = """
            {
              "tag_name": "v1.0.4",
              "assets": [
                {
                  "name": "evil.apk",
                  "browser_download_url": "http://example.com/evil.apk"
                }
              ]
            }
        """.trimIndent()
        assertNull(GitHubAppUpdater.parseLatestReleaseJson(untrustedJson))
        assertNull(GitHubAppUpdater.parseLatestReleaseJson("not-json"))

        val arrayJson = """
            [
              {
                "tag_name": "latest-apk",
                "draft": false,
                "prerelease": false,
                "assets": [
                  {
                    "name": "RutaSV-Offline.apk",
                    "browser_download_url": "https://github.com/kevinardoxd790-wq/Ruta-sv12/releases/download/latest-apk/RutaSV-Offline.apk"
                  }
                ]
              },
              {
                "tag_name": "v1.0.5",
                "draft": false,
                "prerelease": false,
                "assets": [
                  {
                    "name": "RutaSV-Offline-v1.0.5.apk",
                    "browser_download_url": "https://github.com/kevinardoxd790-wq/Ruta-sv12/releases/download/v1.0.5/RutaSV-Offline-v1.0.5.apk"
                  }
                ]
              }
            ]
        """.trimIndent()
        val bestFromArray = GitHubAppUpdater.parseHighestReleaseFromArrayJson(arrayJson)
        assertNotNull(bestFromArray)
        assertEquals("1.0.5", bestFromArray!!.remoteVersion)

        // Auto-check throttles to 12 hours
        val t0 = 1_700_000_000_000L
        assertTrue(GitHubAppUpdater.shouldRunAutoCheck(app, t0))
        GitHubAppUpdater.markAutoCheckPerformed(app, t0)
        assertFalse(GitHubAppUpdater.shouldRunAutoCheck(app, t0 + 60_000L))
        assertFalse(GitHubAppUpdater.shouldRunAutoCheck(app, t0 + GitHubAppUpdater.AUTO_CHECK_INTERVAL_MS - 1L))
        assertTrue(GitHubAppUpdater.shouldRunAutoCheck(app, t0 + GitHubAppUpdater.AUTO_CHECK_INTERVAL_MS))

        // Pending APK download persists across Activity recreation and clears cleanly
        val testApk = java.io.File(app.cacheDir, "RutaSV-Offline-1.21.apk")
        GitHubAppUpdater.savePendingDownload(app, 42L, testApk, parsed)
        val restored = GitHubAppUpdater.loadPendingDownload(app)
        assertNotNull(restored)
        assertEquals(42L, restored!!.downloadId)
        assertEquals("1.21", restored.update.remoteVersion)
        assertEquals(testApk.absolutePath, restored.apkFile.absolutePath)
        GitHubAppUpdater.clearPendingDownload(app)
        assertNull(GitHubAppUpdater.loadPendingDownload(app))
    }

    @Test
    fun plainTextBackupRoundTripPreservesAllRecordsWithoutDuplicates() = runBlocking {
        val snapshot = AppBackupSnapshot(
            savedPlaces = listOf(
                SavedPlaceEntity(
                    name = "Casa | Centro",
                    notes = "Portón azul = entrada",
                    category = "Casa",
                    latitude = 13.6929,
                    longitude = -89.2182,
                    isFavorite = true,
                    createdAt = 1700000001000L,
                    lastUsedAt = 1700000002000L
                )
            ),
            routeHistory = listOf(
                RouteHistoryEntity(
                    originLabel = "Mi GPS",
                    originLatitude = 13.6900,
                    originLongitude = -89.2100,
                    destinationLabel = "Metrocentro San Salvador",
                    destinationLatitude = 13.7055,
                    destinationLongitude = -89.2116,
                    profileName = "CAR",
                    distanceMeters = 2400.0,
                    durationMillis = 360000L,
                    timestamp = 1700000003000L
                )
            ),
            searchedLocations = listOf(
                SearchedLocationEntity(
                    name = "Metrocentro",
                    normalizedName = "metrocentro",
                    searchQuery = "metro",
                    category = "Centro comercial",
                    subtitle = "San Salvador",
                    latitude = 13.7055,
                    longitude = -89.2116,
                    searchCount = 3,
                    lastSearchedAt = 1700000004000L
                )
            )
        )

        val encoded = OfflineBackupCodec.encode(snapshot, nowMillis = 1700000007000L)
        assertTrue(encoded.contains("[LUGAR]"))
        assertTrue(encoded.contains("[RUTA]"))
        assertTrue(encoded.contains("[BUSQUEDA]"))

        // Legacy lines from older backups must be harmlessly ignored when decoding
        val withLegacyLines = encoded + "\n" +
            "[BLOQUEO]|street=Calle El Mirador|lat=13.701|lon=-89.235|radius=14.0|bearing=85.0|missed=2|confirmed=true|updated=1700000005000\n" +
            "[TUMULO]|street=Alameda Roosevelt|notes=Alto|lat=13.698|lon=-89.222|created=1700000006000"

        val decoded = OfflineBackupCodec.decode(withLegacyLines)
        assertEquals(1, decoded.savedPlaces.size)
        assertEquals("Casa | Centro", decoded.savedPlaces[0].name)
        assertEquals("Portón azul = entrada", decoded.savedPlaces[0].notes)
        assertEquals(1, decoded.routeHistory.size)
        assertEquals("Metrocentro San Salvador", decoded.routeHistory[0].destinationLabel)
        assertEquals(1, decoded.searchedLocations.size)

        // Restoring twice into Room must insert once and skip duplicates on second pass
        val insertedFirst = OfflineBackupManager.restoreSnapshotIntoDatabase(db, decoded)
        assertEquals(3, insertedFirst)
        val insertedSecond = OfflineBackupManager.restoreSnapshotIntoDatabase(db, decoded)
        assertEquals(0, insertedSecond)

        val app = ApplicationProvider.getApplicationContext<Application>()
        assertTrue(
            OfflineBackupManager.isTxtBackupFile(
                app,
                android.net.Uri.parse("file:///storage/emulated/0/Download/rutasv_respaldo.txt")
            )
        )
        assertFalse(
            OfflineBackupManager.isTxtBackupFile(
                app,
                android.net.Uri.parse("file:///storage/emulated/0/Download/documento.pdf")
            )
        )
        assertFalse(
            OfflineBackupManager.isTxtBackupFile(
                app,
                android.net.Uri.parse("file:///storage/emulated/0/Download/foto.jpg")
            )
        )
    }
}
