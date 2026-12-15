package com.example

import android.app.Application
import android.location.LocationManager
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppBackupSnapshot
import com.example.data.local.AppDatabase
import com.example.data.local.BlockedTurnEntity
import com.example.data.local.BlockedTurnRepository
import com.example.data.local.OfflineBackupCodec
import com.example.data.local.OfflineBackupManager
import com.example.data.local.PotholeEntity
import com.example.data.local.PotholeRepository
import com.example.data.local.RouteHistoryEntity
import com.example.data.local.SavedPlaceEntity
import com.example.data.local.SearchedLocationEntity
import com.example.location.GpsPosition
import com.example.location.OfflineLocationTracker
import com.example.map.OfflineMapDataManager
import com.example.map.OfflineRouteResult
import com.example.map.RouteBlockZone
import com.example.map.RouteProfile
import com.example.map.RouteStep
import com.example.navigation.OfflineNavigationController
import com.example.ui.ArrivalSharePrompt
import com.example.ui.components.TwoFingerGestureMode
import com.example.ui.components.classifyTwoFingerGesture
import com.example.ui.components.computeZoomForRouteBounds
import com.example.ui.components.shouldRenderPotholeMarkerAtZoom
import com.example.update.GitHubAppUpdater
import com.example.util.LocationShareFormatter
import com.example.util.RouteGeometry
import com.graphhopper.util.Instruction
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
    private lateinit var repo: BlockedTurnRepository

    @Before
    fun setUp() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = BlockedTurnRepository(db.blockedTurnDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun autoMissedTurnsConfirmOnSecondOccurrenceAndRespectDirection() = runBlocking {
        val lat = 13.7010
        val lon = -89.2240

        // First auto-miss northbound -> recorded but not permanently blocked yet
        val first = repo.recordAutoMissedTurn("15 Calle Poniente", lat, lon, 10f)
        assertEquals(1, first.missedCount)
        assertFalse(first.isConfirmedBlocked)
        assertTrue(repo.getConfirmedBlocked().isEmpty())

        // Opposite direction at the same intersection (southbound, 190 deg) must stay separate
        val opposite = repo.recordAutoMissedTurn("15 Calle Poniente", lat, lon, 190f)
        assertEquals(1, opposite.missedCount)
        assertFalse(opposite.isConfirmedBlocked)

        // Second auto-miss in the original northbound direction -> auto-confirms permanently
        val second = repo.recordAutoMissedTurn("15 Calle Poniente", lat, lon, 18f)
        assertEquals(2, second.missedCount)
        assertTrue(second.isConfirmedBlocked)
        val confirmed = repo.getConfirmedBlocked()
        assertEquals(1, confirmed.size)
        assertEquals("15 Calle Poniente", confirmed.first().streetName)

        // Delete & clear
        repo.deleteById(confirmed.first().id)
        assertTrue(repo.getConfirmedBlocked().isEmpty())
    }

    @Test
    fun manualWrongWayConfirmsImmediately() = runBlocking {
        val saved = repo.markConfirmedWrongWay("Av. Roosevelt", 13.6980, -89.2150, 90f)
        assertTrue(saved.isConfirmedBlocked)
        assertEquals(1, repo.getConfirmedBlocked().size)

        repo.clearAll()
        assertTrue(repo.getConfirmedBlocked().isEmpty())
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
    }

    @Test
    fun autoMissedTurnDetectorAndBlockTargetWalkIntoTurnStreet() {
        val approach = OfflineNavigationController.Companion.ApproachedTurnSnapshot(
            streetName = "Calle Forbidden",
            blockLat = 13.7012,
            blockLon = -89.2000,
            incomingBearing = 90f,
            outgoingBearing = 0f,
            recordedElapsedMs = 5_000L
        )
        // Drove straight East (92 deg) past the North (0 deg) turn -> should block
        assertTrue(
            OfflineNavigationController.shouldAutoBlockMissedTurn(
                approach = approach,
                gpsBearing = 92f,
                gpsSpeedMps = 8f,
                nowElapsedMs = 9_000L
            )
        )
        // Actually turned North (5 deg) -> should NOT block
        assertFalse(
            OfflineNavigationController.shouldAutoBlockMissedTurn(
                approach = approach,
                gpsBearing = 5f,
                gpsSpeedMps = 8f,
                nowElapsedMs = 9_000L
            )
        )

        // Build a synthetic L-shaped route going East then turning North onto "3a Calle"
        val p0 = LatLong(13.7000, -89.2010)
        val corner = LatLong(13.7000, -89.2000)
        val p2 = LatLong(13.7008, -89.2000)
        val steps = listOf(
            RouteStep(0, Instruction.CONTINUE_ON_STREET, "Continúa", "Alameda", 108.0, 10_000L, p0.latitude, p0.longitude),
            RouteStep(1, Instruction.TURN_LEFT, "Gira a la izquierda hacia 3a Calle", "3a Calle", 89.0, 9_000L, corner.latitude, corner.longitude),
            RouteStep(2, Instruction.FINISH, "Llegaste", "", 0.0, 0L, p2.latitude, p2.longitude)
        )
        val route = OfflineRouteResult(
            profile = RouteProfile.CAR,
            origin = p0,
            destination = p2,
            routePoints = listOf(p0, corner, p2),
            offRoadTailPoints = emptyList(),
            offRoadTailMeters = 0.0,
            totalDistanceMeters = 197.0,
            totalTimeMillis = 19_000L,
            steps = steps
        )
        val gps = GpsPosition(13.7000, -89.2005, 6f, 90f, 10f, LocationManager.GPS_PROVIDER, 1000L)
        val target = OfflineNavigationController.determineWrongWayBlockTarget(
            route = route,
            activeStepIndex = 0,
            distanceToNextTurnMeters = 54.0,
            gps = gps,
            cursor = null,
            currentRoadName = "Alameda"
        )
        assertNotNull(target)
        assertEquals("3a Calle", target!!.streetName)
        // Block point must be ~30m North INSIDE 3a Calle, away from the corner
        val distFromCorner = OfflineLocationTracker.haversineMeters(corner.latitude, corner.longitude, target.lat, target.lon)
        assertTrue("Expected block inside 3a Calle (~30m from corner), got $distFromCorner", distFromCorner in 20.0..40.0)
        assertTrue(RouteGeometry.shortestAngleDiffDegrees(target.bearingDeg, 0f) < 10f)
    }

    @Test
    fun bundledTurnRestrictedGraphRoutesCarWithHeadingAndBlockArea() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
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
        manager.close()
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
    fun releaseNotesVersionIs107AndPersistsDismissal() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        assertEquals("1.0.7", OfflineNavigationController.APP_RELEASE_VERSION)
        assertTrue(OfflineNavigationController.shouldShowReleaseNotesOnLaunch(app, "1.0.7"))

        OfflineNavigationController.markReleaseNotesSeen(app, "1.0.7")
        assertFalse(OfflineNavigationController.shouldShowReleaseNotesOnLaunch(app, "1.0.7"))
        assertTrue(OfflineNavigationController.shouldShowReleaseNotesOnLaunch(app, "1.0.8"))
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
    }

    @Test
    fun gitHubUpdaterParsesReleasesAndComparesVersionsSilently() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        assertEquals("1.0.7", GitHubAppUpdater.getInstalledVersionName(app))

        assertEquals("1.0.8", GitHubAppUpdater.normalizeVersionTag("v1.0.8"))
        assertEquals("2.1.0", GitHubAppUpdater.normalizeVersionTag(" V2.1.0 "))

        assertTrue(GitHubAppUpdater.isRemoteVersionNewer("1.0.8", "1.0.7"))
        assertTrue(GitHubAppUpdater.isRemoteVersionNewer("v1.1.0", "1.0.9"))
        assertTrue(GitHubAppUpdater.isRemoteVersionNewer("2.0.0", "1.9.9"))
        assertFalse(GitHubAppUpdater.isRemoteVersionNewer("1.0.7", "1.0.7"))
        assertFalse(GitHubAppUpdater.isRemoteVersionNewer("1.0.6", "1.0.7"))

        val validJson = """
            {
              "tag_name": "v1.0.8",
              "draft": false,
              "assets": [
                {
                  "name": "checksums.txt",
                  "browser_download_url": "https://github.com/kevinardoxd790-wq/Ruta-sv12/releases/download/v1.0.8/checksums.txt"
                },
                {
                  "name": "RutaSV-Offline-release.apk",
                  "browser_download_url": "https://github.com/kevinardoxd790-wq/Ruta-sv12/releases/download/v1.0.8/RutaSV-Offline-release.apk"
                }
              ]
            }
        """.trimIndent()
        val parsed = GitHubAppUpdater.parseLatestReleaseJson(validJson)
        assertNotNull(parsed)
        assertEquals("1.0.8", parsed!!.remoteVersion)
        assertEquals(
            "https://github.com/kevinardoxd790-wq/Ruta-sv12/releases/download/v1.0.8/RutaSV-Offline-release.apk",
            parsed.apkDownloadUrl
        )
        assertTrue(GitHubAppUpdater.isRemoteVersionNewer(parsed.remoteVersion, "1.0.7"))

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
            ),
            blockedTurns = listOf(
                BlockedTurnEntity(
                    streetName = "Calle El Mirador",
                    latitude = 13.7010,
                    longitude = -89.2350,
                    radiusMeters = 14.0,
                    directionBearingDeg = 85f,
                    missedCount = 2,
                    isConfirmedBlocked = true,
                    lastUpdatedAt = 1700000005000L
                )
            ),
            potholes = listOf(
                PotholeEntity(
                    streetName = "Alameda Roosevelt",
                    notes = "Túmulo alto",
                    latitude = 13.6980,
                    longitude = -89.2220,
                    createdAt = 1700000006000L
                )
            )
        )

        val encoded = OfflineBackupCodec.encode(snapshot, nowMillis = 1700000007000L)
        assertTrue(encoded.contains("[LUGAR]"))
        assertTrue(encoded.contains("[RUTA]"))
        assertTrue(encoded.contains("[TUMULO]"))

        val decoded = OfflineBackupCodec.decode(encoded)
        assertEquals(1, decoded.savedPlaces.size)
        assertEquals("Casa | Centro", decoded.savedPlaces[0].name)
        assertEquals("Portón azul = entrada", decoded.savedPlaces[0].notes)
        assertEquals(1, decoded.routeHistory.size)
        assertEquals("Metrocentro San Salvador", decoded.routeHistory[0].destinationLabel)
        assertEquals(1, decoded.searchedLocations.size)
        assertEquals(1, decoded.blockedTurns.size)
        assertEquals(1, decoded.potholes.size)
        assertEquals("Alameda Roosevelt", decoded.potholes[0].streetName)

        // Restoring twice into Room must insert once and skip duplicates on second pass
        val insertedFirst = OfflineBackupManager.restoreSnapshotIntoDatabase(db, decoded)
        assertEquals(5, insertedFirst)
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

    @Test
    fun potholesShowOnlyAtNormalZoomAndDeduplicateNearbyReports() = runBlocking {
        // Zoomed-out overview / city levels hide speed bump (túmulo) icons to avoid clutter
        assertFalse(shouldRenderPotholeMarkerAtZoom(10))
        assertFalse(shouldRenderPotholeMarkerAtZoom(13))
        assertFalse(shouldRenderPotholeMarkerAtZoom(14))

        // Normal street and driving zoom levels show speed bump (túmulo) icons
        assertTrue(shouldRenderPotholeMarkerAtZoom(15))
        assertTrue(shouldRenderPotholeMarkerAtZoom(16))
        assertTrue(shouldRenderPotholeMarkerAtZoom(17))
        assertTrue(shouldRenderPotholeMarkerAtZoom(20))

        val potholeRepo = PotholeRepository(db.potholeDao())
        assertTrue(
            potholeRepo.addPotholeIfNotDuplicate(
                latitude = 13.6980,
                longitude = -89.2220,
                streetName = "Alameda Roosevelt"
            )
        )
        // Within 15m of the first túmulo -> deduplicated
        assertFalse(
            potholeRepo.addPotholeIfNotDuplicate(
                latitude = 13.69804,
                longitude = -89.22204,
                streetName = "Alameda Roosevelt"
            )
        )
        assertEquals(1, potholeRepo.getAllOnce().size)
    }
}
