package com.example.navigation

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.example.audio.OfflineVoiceNavigator
import com.example.data.ElSalvadorPlaces
import com.example.data.local.AppBackupSnapshot
import com.example.data.local.AppDatabase
import com.example.data.local.BlockedTurnEntity
import com.example.data.local.BlockedTurnRepository
import com.example.data.local.CachedRouteRepository
import com.example.data.local.OfflineBackupCodec
import com.example.data.local.OfflineBackupManager
import com.example.data.local.OfflinePlaceMatch
import com.example.data.local.OfflinePlaceRepository
import com.example.data.local.PotholeEntity
import com.example.data.local.PotholeRepository
import com.example.data.local.RouteHistoryEntity
import com.example.data.local.RouteHistoryRepository
import com.example.data.local.SavedPlaceEntity
import com.example.data.local.SavedPlaceRepository
import com.example.data.local.SearchedLocationEntity
import com.example.data.local.SearchedLocationRepository
import com.example.location.GpsPosition
import com.example.location.OfflineLocationTracker
import com.example.map.OfflineInitState
import com.example.map.OfflineMapDataManager
import com.example.map.OfflineRouteResult
import com.example.map.RouteBlockZone
import com.example.map.RouteProfile
import com.example.ui.ArrivalSharePrompt
import com.example.ui.CrosshairTarget
import com.example.ui.CursorDisplayPosition
import com.example.ui.MainUiState
import com.example.ui.MapFocusTarget
import com.example.ui.RouteOverviewBounds
import com.example.ui.SelectedPoint
import com.example.util.CoordinateParseResult
import com.example.util.CoordinateParser
import com.example.util.GoogleMapsLinkResolver
import com.example.util.RouteGeometry
import com.graphhopper.util.Instruction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

class OfflineNavigationController private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val mapDataManager = OfflineMapDataManager(appContext)
    private val voiceNavigator = OfflineVoiceNavigator(appContext)
    private val db = AppDatabase.getInstance(appContext)
    private val repository = SavedPlaceRepository(db.savedPlaceDao())
    private val offlinePlaceRepository = OfflinePlaceRepository(db.offlinePlaceDao())
    private val blockedTurnRepository = BlockedTurnRepository(db.blockedTurnDao())
    private val potholeRepository = PotholeRepository(db.potholeDao())
    private val routeHistoryRepository = RouteHistoryRepository(db.routeHistoryDao())
    private val searchedLocationRepository = SearchedLocationRepository(db.searchedLocationDao(), db.offlinePlaceDao())
    private val cachedRouteRepository = CachedRouteRepository(db.cachedRouteDao())

    private val _uiState = MutableStateFlow(
        MainUiState(
            isNightMode = isNightTimeNow(),
            isAutoNightMode = true,
            showReleaseNotesDialog = shouldShowReleaseNotesOnLaunch(appContext)
        )
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    val savedPlaces: StateFlow<List<SavedPlaceEntity>> = repository.allPlaces.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = emptyList()
    )

    val blockedTurns: StateFlow<List<BlockedTurnEntity>> = blockedTurnRepository.confirmedBlocked.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = emptyList()
    )

    val potholes: StateFlow<List<PotholeEntity>> = potholeRepository.allPotholes.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = emptyList()
    )

    val routeHistory: StateFlow<List<RouteHistoryEntity>> = routeHistoryRepository.history.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = emptyList()
    )

    val searchedLocations: StateFlow<List<SearchedLocationEntity>> = searchedLocationRepository.recentSearches.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = emptyList()
    )

    private var initJob: Job? = null
    private var locationJob: Job? = null
    private var rerouteJob: Job? = null
    private var searchJob: Job? = null
    private var indexJob: Job? = null
    private var arrivalPromptTimerJob: Job? = null
    private var themeScheduleJob: Job? = null
    private var backupSyncJob: Job? = null
    private var manualThemeOverridePeriodIsNight: Boolean? = null
    private var isAutoRerouting: Boolean = false
    private var hasShownArrivalShareForCurrentTrip: Boolean = false
    private var lastRerouteElapsedMs: Long = 0L
    private var lastLocationStartElapsedMs: Long = 0L
    private var lastRoadLookupElapsedMs: Long = 0L
    private var lastReliableHeadingDeg: Float? = null
    private var lastReliableHeadingElapsedMs: Long = 0L
    private val sessionBlockedZones = mutableListOf<RouteBlockZone>()
    private var pendingApproachedTurn: ApproachedTurnSnapshot? = null
    private val recentPotholeAlertTimesMs = HashMap<Int, Long>()
    private var allowEmptyBackupOverwrite: Boolean = false

    init {
        startBackupSync()
        startAutoThemeScheduleObserver()
        refreshLocationPermission()
        initializeOfflineData()
    }

    fun refreshLocationPermission(): Boolean {
        val granted = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        onLocationPermissionChanged(granted)
        return granted
    }

    fun initializeOfflineData() {
        if (initJob?.isActive == true) return
        if (_uiState.value.initState is OfflineInitState.Ready) {
            ensureOfflineSearchIndexBuilt()
            return
        }
        initJob = scope.launch {
            _uiState.update {
                it.copy(initState = OfflineInitState.Preparing("Verificando archivos offline…", 0.05f))
            }
            val result = mapDataManager.initialize { progress ->
                _uiState.update { it.copy(initState = progress) }
            }
            _uiState.update { it.copy(initState = result) }
            if (result is OfflineInitState.Ready) {
                ensureOfflineSearchIndexBuilt()
            }
        }
    }

    private fun ensureOfflineSearchIndexBuilt() {
        if (indexJob?.isActive == true) return
        indexJob = scope.launch(Dispatchers.IO) {
            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val savedVersion = prefs.getInt(KEY_POI_INDEX_VERSION, 1)
            val existingCount = runCatching { offlinePlaceRepository.count() }.getOrDefault(0)
            if (savedVersion >= CURRENT_POI_INDEX_VERSION && existingCount > 1000) {
                runCatching { searchedLocationRepository.reindexSavedSearchesIntoFts() }
                val totalAfterSaved = runCatching { offlinePlaceRepository.count() }.getOrDefault(existingCount)
                _uiState.update {
                    it.copy(isIndexingOfflinePlaces = false, indexedPlacesCount = totalAfterSaved)
                }
                return@launch
            }
            _uiState.update { it.copy(isIndexingOfflinePlaces = true, indexedPlacesCount = existingCount) }
            runCatching {
                offlinePlaceRepository.clearAll()
                val total = mapDataManager.buildOfflineSearchIndex(
                    onProgress = { _, countSoFar ->
                        _uiState.update { it.copy(indexedPlacesCount = countSoFar) }
                    },
                    onBatch = { batch ->
                        offlinePlaceRepository.insertBatch(batch)
                    }
                )
                runCatching { searchedLocationRepository.reindexSavedSearchesIntoFts() }
                prefs.edit().putInt(KEY_POI_INDEX_VERSION, CURRENT_POI_INDEX_VERSION).apply()
                _uiState.update {
                    it.copy(isIndexingOfflinePlaces = false, indexedPlacesCount = total)
                }
                val currentQuery = _uiState.value.searchQuery
                if (currentQuery.isNotBlank()) {
                    onSearchQueryChanged(currentQuery)
                }
            }.onFailure {
                _uiState.update { it.copy(isIndexingOfflinePlaces = false) }
            }
        }
    }

    fun onLocationPermissionChanged(granted: Boolean) {
        _uiState.update { it.copy(hasLocationPermission = granted) }
        if (granted) {
            startLocationUpdates()
        } else {
            locationJob?.cancel()
            locationJob = null
        }
    }

    fun onAppResumed() {
        syncAutoThemeWithClock()
        val granted = refreshLocationPermission()
        if (!granted) return
        val existingPos = _uiState.value.gpsPosition
        if (existingPos != null && !OfflineLocationTracker.isFreshFixTimestamp(existingPos.timestamp, System.currentTimeMillis())) {
            _uiState.update { it.copy(gpsPosition = null, cursorPosition = null) }
        }
        val now = SystemClock.elapsedRealtime()
        if (locationJob?.isActive != true || (now - lastLocationStartElapsedMs) > 2_000L) {
            locationJob?.cancel()
            locationJob = null
            startLocationUpdates()
        }
    }

    private fun startLocationUpdates() {
        if (locationJob?.isActive == true) return
        lastLocationStartElapsedMs = SystemClock.elapsedRealtime()
        locationJob = scope.launch {
            OfflineLocationTracker.observeLocation(appContext).collect { pos ->
                if (pos == null) return@collect
                if (pos.speedMps >= MIN_SPEED_FOR_HEADING_MPS && pos.bearing.isFinite()) {
                    lastReliableHeadingDeg = pos.bearing
                    lastReliableHeadingElapsedMs = SystemClock.elapsedRealtime()
                }
                var shouldSilentReroute = false
                var rerouteDest: SelectedPoint? = null
                var rerouteProfile = RouteProfile.CAR
                var shouldTriggerArrivalPrompt = false
                var arrivalDestLabel = ""

                val updatedState = _uiState.updateAndGet { state ->
                    val route = state.routeResult
                    val prevCursor = state.cursorPosition
                    val snap = if (route != null) {
                        RouteGeometry.analyzePositionOnRoute(
                            lat = pos.latitude,
                            lon = pos.longitude,
                            route = route,
                            previousSegmentIndex = if (prevCursor?.isSnappedToRoute == true) prevCursor.nearestSegmentIndex else null,
                            previousProgressMeters = if (prevCursor?.isSnappedToRoute == true) prevCursor.distanceAlongRouteMeters else null
                        )
                    } else {
                        null
                    }

                    val snapped = snap != null && snap.distanceToRouteMeters <= SNAP_TO_ROUTE_MAX_METERS
                    val cursor = CursorDisplayPosition(
                        latitude = if (snapped) snap!!.snappedLat else pos.latitude,
                        longitude = if (snapped) snap!!.snappedLon else pos.longitude,
                        bearingDegrees = when {
                            snapped -> snap!!.segmentBearingDegrees
                            pos.speedMps >= MIN_SPEED_FOR_HEADING_MPS && pos.bearing.isFinite() -> pos.bearing
                            else -> state.cursorPosition?.bearingDegrees ?: lastReliableHeadingDeg ?: 0f
                        },
                        accuracyMeters = pos.accuracyMeters,
                        isSnappedToRoute = snapped,
                        nearestSegmentIndex = snap?.nearestSegmentIndex ?: 0,
                        distanceAlongRouteMeters = snap?.distanceAlongRouteMeters ?: 0.0
                    )

                    val updatedNav = updateNavigationProgress(
                        state.copy(
                            gpsPosition = pos,
                            cursorPosition = cursor
                        ),
                        pos,
                        snap
                    )

                    val dest = updatedNav.destination
                    if (updatedNav.isNavigating &&
                        route != null &&
                        dest != null &&
                        updatedNav.manualOrigin == null &&
                        updatedNav.initState is OfflineInitState.Ready &&
                        snap != null &&
                        !snap.isNearOffRoadTail &&
                        snap.distanceToRouteMeters > OFF_ROUTE_REROUTE_THRESHOLD_METERS &&
                        pos.accuracyMeters <= MAX_ACCURACY_FOR_REROUTE_METERS
                    ) {
                        val distToDest = OfflineLocationTracker.haversineMeters(
                            pos.latitude, pos.longitude, dest.latitude, dest.longitude
                        )
                        val now = SystemClock.elapsedRealtime()
                        if (distToDest > 50.0 &&
                            !isAutoRerouting &&
                            (now - lastRerouteElapsedMs) >= SILENT_REROUTE_COOLDOWN_MS
                        ) {
                            shouldSilentReroute = true
                            rerouteDest = dest
                            rerouteProfile = updatedNav.selectedProfile
                        }
                    }

                    val arrivalDest = updatedNav.destination
                    if (shouldTriggerArrivalShare(
                            alreadyShownForTrip = hasShownArrivalShareForCurrentTrip,
                            isNavigating = updatedNav.isNavigating,
                            hasRoute = updatedNav.routeResult != null,
                            hasManualOrigin = updatedNav.manualOrigin != null,
                            gpsLat = pos.latitude,
                            gpsLon = pos.longitude,
                            gpsAccuracyMeters = pos.accuracyMeters,
                            destLat = arrivalDest?.latitude,
                            destLon = arrivalDest?.longitude
                        ) && arrivalDest != null
                    ) {
                        hasShownArrivalShareForCurrentTrip = true
                        shouldTriggerArrivalPrompt = true
                        arrivalDestLabel = arrivalDest.label
                    }

                    updatedNav
                }

                voiceNavigator.onNavigationProgress(
                    route = updatedState.routeResult,
                    activeStepIndex = updatedState.activeStepIndex,
                    distanceToTurnMeters = updatedState.distanceToNextTurnMeters,
                    isNavigating = updatedState.isNavigating,
                    isVoiceEnabled = updatedState.isVoiceEnabled
                )

                checkUpcomingPotholeAlert(
                    pos = pos,
                    isNavigating = updatedState.isNavigating,
                    isVoiceEnabled = updatedState.isVoiceEnabled
                )

                if (shouldTriggerArrivalPrompt) {
                    triggerArrivalSharePrompt(
                        destinationLabel = arrivalDestLabel,
                        latitude = pos.latitude,
                        longitude = pos.longitude
                    )
                }

                if (shouldSilentReroute && rerouteDest != null) {
                    val missedTurn = pendingApproachedTurn
                    val nowMissed = SystemClock.elapsedRealtime()
                    if (shouldAutoBlockMissedTurn(missedTurn, pos.bearing, pos.speedMps, nowMissed) && missedTurn != null) {
                        pendingApproachedTurn = null
                        addSessionBlockZone(RouteBlockZone(missedTurn.blockLat, missedTurn.blockLon))
                        scope.launch {
                            runCatching {
                                blockedTurnRepository.recordAutoMissedTurn(
                                    streetName = missedTurn.streetName,
                                    latitude = missedTurn.blockLat,
                                    longitude = missedTurn.blockLon,
                                    directionBearingDeg = missedTurn.outgoingBearing
                                )
                            }
                        }
                    }
                    triggerSilentAutoReroute(pos, rerouteDest!!, rerouteProfile)
                }

                val nowRoad = SystemClock.elapsedRealtime()
                if (nowRoad - lastRoadLookupElapsedMs > 7000L) {
                    lastRoadLookupElapsedMs = nowRoad
                    scope.launch {
                        val name = mapDataManager.findNearestRoadName(pos.latitude, pos.longitude)
                        if (!name.isNullOrBlank()) {
                            _uiState.update { it.copy(currentRoadName = name) }
                        }
                    }
                }
            }
        }
    }

    private fun addSessionBlockZone(zone: RouteBlockZone) {
        val exists = sessionBlockedZones.any { existing ->
            OfflineLocationTracker.haversineMeters(
                existing.latitude, existing.longitude, zone.latitude, zone.longitude
            ) < 20.0
        }
        if (!exists) {
            sessionBlockedZones.add(zone)
        }
    }

    private suspend fun buildCombinedBlockZones(): List<RouteBlockZone> {
        val persisted = runCatching { blockedTurnRepository.getConfirmedBlocked() }
            .getOrDefault(emptyList())
            .map { RouteBlockZone(it.latitude, it.longitude, it.radiusMeters) }
        return (sessionBlockedZones + persisted)
    }

    private suspend fun calculateRouteSmart(
        startLat: Double,
        startLon: Double,
        endLat: Double,
        endLon: Double,
        profile: RouteProfile,
        gps: GpsPosition?,
        allowForwardOriginRetry: Boolean,
        destinationLabel: String = "Ruta offline"
    ): Result<OfflineRouteResult> {
        val blocks = buildCombinedBlockZones()
        val nowElapsed = SystemClock.elapsedRealtime()
        val liveBearing = gps?.takeIf { it.speedMps >= MIN_SPEED_FOR_HEADING_MPS }?.bearing
            ?: lastReliableHeadingDeg?.takeIf { nowElapsed - lastReliableHeadingElapsedMs <= RECENT_HEADING_MEMORY_MS }
        val initial = mapDataManager.calculateRoute(
            startLat = startLat,
            startLon = startLon,
            endLat = endLat,
            endLon = endLon,
            profile = profile,
            originBearingDegrees = liveBearing,
            blockedZones = blocks
        )

        if (allowForwardOriginRetry && liveBearing != null && initial.isSuccess) {
            val route = initial.getOrThrow()
            val departureBearing = computeDepartureBearing(route)
            if (departureBearing != null &&
                RouteGeometry.shortestAngleDiffDegrees(liveBearing, departureBearing) > OPPOSITE_DEPARTURE_ANGLE_DEG
            ) {
                val (fwdLat, fwdLon) = RouteGeometry.projectPointMeters(
                    lat = startLat,
                    lon = startLon,
                    bearingDegrees = liveBearing,
                    distanceMeters = 25.0
                )
                val retry = mapDataManager.calculateRoute(
                    startLat = fwdLat,
                    startLon = fwdLon,
                    endLat = endLat,
                    endLon = endLon,
                    profile = profile,
                    originBearingDegrees = liveBearing,
                    blockedZones = blocks
                )
                if (retry.isSuccess) {
                    val retryRoute = retry.getOrThrow()
                    val retryBearing = computeDepartureBearing(retryRoute)
                    if (retryBearing == null ||
                        RouteGeometry.shortestAngleDiffDegrees(liveBearing, retryBearing) <
                        RouteGeometry.shortestAngleDiffDegrees(liveBearing, departureBearing)
                    ) {
                        silentlyPersistCachedRoute(retryRoute, destinationLabel, blocks)
                        return retry
                    }
                }
            }
        }

        if (initial.isSuccess) {
            silentlyPersistCachedRoute(initial.getOrThrow(), destinationLabel, blocks)
            return initial
        }

        val cachedFallback = runCatching {
            cachedRouteRepository.findMatchingRoute(startLat, startLon, endLat, endLon, profile, blocks)
        }.getOrNull()
        return if (cachedFallback != null) Result.success(cachedFallback) else initial
    }

    private fun silentlyPersistCachedRoute(
        route: OfflineRouteResult,
        destinationLabel: String,
        blocks: List<RouteBlockZone>
    ) {
        scope.launch(Dispatchers.IO) {
            runCatching {
                cachedRouteRepository.saveRouteSilently(route, destinationLabel, blocks)
            }
        }
    }

    private fun computeDepartureBearing(route: OfflineRouteResult): Float? {
        val points = route.routePoints
        if (points.size < 2) return null
        val cumulative = RouteGeometry.computeCumulativeDistances(points)
        val total = cumulative.lastOrNull() ?: return null
        if (total < 3.0) return null
        val sampleDist = 18.0.coerceAtMost(total * 0.5)
        val sample = RouteGeometry.samplePointAtDistance(points, cumulative, sampleDist, lookAheadMetersForBearing = 8.0)
        return sample.bearingDegrees
    }

    private fun triggerSilentAutoReroute(
        gps: GpsPosition,
        dest: SelectedPoint,
        profile: RouteProfile
    ) {
        if (isAutoRerouting) return
        isAutoRerouting = true
        lastRerouteElapsedMs = SystemClock.elapsedRealtime()
        rerouteJob?.cancel()
        rerouteJob = scope.launch {
            try {
                val result = calculateRouteSmart(
                    startLat = gps.latitude,
                    startLon = gps.longitude,
                    endLat = dest.latitude,
                    endLon = dest.longitude,
                    profile = profile,
                    gps = gps,
                    allowForwardOriginRetry = true,
                    destinationLabel = dest.label
                )
                result.onSuccess { newRoute ->
                    val latest = _uiState.updateAndGet { state ->
                        if (state.destination?.latitude != dest.latitude ||
                            state.destination.longitude != dest.longitude
                        ) {
                            return@updateAndGet state
                        }
                        val snap = RouteGeometry.analyzePositionOnRoute(gps.latitude, gps.longitude, newRoute)
                        val snapped = snap.distanceToRouteMeters <= SNAP_TO_ROUTE_MAX_METERS
                        val cursor = CursorDisplayPosition(
                            latitude = if (snapped) snap.snappedLat else gps.latitude,
                            longitude = if (snapped) snap.snappedLon else gps.longitude,
                            bearingDegrees = if (snapped) snap.segmentBearingDegrees else (state.cursorPosition?.bearingDegrees ?: gps.bearing),
                            accuracyMeters = gps.accuracyMeters,
                            isSnappedToRoute = snapped,
                            nearestSegmentIndex = snap.nearestSegmentIndex,
                            distanceAlongRouteMeters = snap.distanceAlongRouteMeters
                        )
                        state.copy(
                            routeResult = newRoute,
                            routeError = null,
                            cursorPosition = cursor,
                            activeStepIndex = 0,
                            distanceToNextTurnMeters = newRoute.steps.firstOrNull()?.distanceMeters ?: 0.0,
                            remainingDistanceMeters = newRoute.totalDistanceMeters,
                            remainingTimeMillis = newRoute.totalTimeMillis
                        )
                    }
                    voiceNavigator.onNavigationProgress(
                        route = latest.routeResult,
                        activeStepIndex = latest.activeStepIndex,
                        distanceToTurnMeters = latest.distanceToNextTurnMeters,
                        isNavigating = latest.isNavigating,
                        isVoiceEnabled = latest.isVoiceEnabled
                    )
                }
            } finally {
                isAutoRerouting = false
            }
        }
    }

    private fun updateNavigationProgress(
        state: MainUiState,
        pos: GpsPosition,
        snap: com.example.util.RouteSnapAnalysis?
    ): MainUiState {
        val route = state.routeResult ?: return state
        if (route.steps.isEmpty()) return state

        var currentIdx = state.activeStepIndex.coerceIn(0, route.steps.lastIndex)
        for (lookAhead in (currentIdx + 1)..route.steps.lastIndex) {
            val candidateStep = route.steps[lookAhead]
            val distToStep = OfflineLocationTracker.haversineMeters(
                pos.latitude, pos.longitude, candidateStep.lat, candidateStep.lon
            )
            if (distToStep < 30.0) {
                currentIdx = lookAhead
            } else if (lookAhead == currentIdx + 1) {
                break
            }
        }

        val targetStep = if (currentIdx < route.steps.lastIndex) {
            route.steps[currentIdx + 1]
        } else {
            route.steps.last()
        }
        val distToTurn = OfflineLocationTracker.haversineMeters(
            pos.latitude, pos.longitude, targetStep.lat, targetStep.lon
        )

        if (distToTurn <= APPROACH_TURN_CAPTURE_METERS &&
            isTurnManeuverSign(targetStep.sign) &&
            pos.speedMps >= MIN_SPEED_FOR_AUTO_MISSED_TURN_MPS
        ) {
            val blockPoint = RouteGeometry.computeForwardBlockPointOnRoute(
                route = route,
                anchorLat = targetStep.lat,
                anchorLon = targetStep.lon,
                offsetIntoSegmentMeters = BLOCK_OFFSET_INTO_STREET_METERS
            )
            if (blockPoint != null) {
                val now = SystemClock.elapsedRealtime()
                val existing = pendingApproachedTurn
                val farFromPrev = existing == null || OfflineLocationTracker.haversineMeters(
                    existing.blockLat, existing.blockLon, blockPoint.first, blockPoint.second
                ) > 30.0
                if (farFromPrev || (now - existing!!.recordedElapsedMs) > 4_000L) {
                    pendingApproachedTurn = ApproachedTurnSnapshot(
                        streetName = targetStep.streetName.ifBlank { state.currentRoadName.orEmpty() },
                        blockLat = blockPoint.first,
                        blockLon = blockPoint.second,
                        incomingBearing = snap?.segmentBearingDegrees ?: pos.bearing,
                        outgoingBearing = blockPoint.third,
                        recordedElapsedMs = now
                    )
                }
            }
        }

        val remainingDist = snap?.remainingDistanceMeters ?: route.totalDistanceMeters
        val ratio = if (route.totalDistanceMeters > 1.0) {
            (remainingDist / route.totalDistanceMeters).coerceIn(0.0, 1.0)
        } else {
            1.0
        }
        val remainingTime = (route.totalTimeMillis * ratio).toLong().coerceAtLeast(60_000L)

        val currentRoad = route.steps.getOrNull(currentIdx)?.streetName?.takeIf { it.isNotBlank() }
            ?: state.currentRoadName

        return state.copy(
            activeStepIndex = currentIdx,
            distanceToNextTurnMeters = distToTurn,
            remainingDistanceMeters = remainingDist,
            remainingTimeMillis = remainingTime,
            currentRoadName = currentRoad
        )
    }

    fun onIncomingTextOrUri(rawText: String?) {
        if (rawText.isNullOrBlank()) return
        scope.launch {
            when (val parsed = GoogleMapsLinkResolver.resolve(rawText)) {
                is CoordinateParseResult.Success -> {
                    val parsedLabel = parsed.label?.trim()?.takeIf { it.isNotEmpty() }
                    if (parsedLabel != null) {
                        scope.launch(Dispatchers.IO) {
                            runCatching {
                                searchedLocationRepository.saveSearchedLocation(
                                    name = parsedLabel,
                                    searchQuery = parsedLabel,
                                    category = "Enlace Maps",
                                    subtitle = "Enlace guardado en tu teléfono",
                                    latitude = parsed.latitude,
                                    longitude = parsed.longitude
                                )
                            }
                        }
                    }
                    val label = parsedLabel ?: "Ubicación (${CoordinateParser.formatCoordinates(parsed.latitude, parsed.longitude)})"
                    setDestinationPoint(
                        lat = parsed.latitude,
                        lon = parsed.longitude,
                        label = label,
                        autoRoute = true
                    )
                    if (!parsed.isInsideElSalvador) {
                        _uiState.update {
                            it.copy(
                                pendingMessage = "Estas coordenadas parecen estar fuera de El Salvador; el mapa solo cubre el territorio salvadoreño."
                            )
                        }
                    }
                }
                is CoordinateParseResult.ShortenedLinkWarning -> {
                    _uiState.update {
                        it.copy(
                            pendingMessage = "Enlace corto de Google Maps detectado. Sin internet no puede expandirse: en Google Maps toca el pin y copia las coordenadas (ej. 13.6929, -89.2182) o comparte el enlace completo."
                        )
                    }
                }
                CoordinateParseResult.NoMatch -> {
                    _uiState.update {
                        it.copy(pendingMessage = "No se encontraron coordenadas válidas en el enlace o texto recibido.")
                    }
                }
                CoordinateParseResult.Empty -> Unit
            }
        }
    }

    fun selectSearchedDestination(
        lat: Double,
        lon: Double,
        label: String,
        category: String = "Buscado / Local",
        subtitle: String = "Guardado en tu teléfono",
        rawQuery: String = ""
    ) {
        val cleanName = label.trim().ifEmpty { rawQuery.trim() }
            .ifEmpty { "Destino (${CoordinateParser.formatCoordinates(lat, lon)})" }
        scope.launch(Dispatchers.IO) {
            runCatching {
                searchedLocationRepository.saveSearchedLocation(
                    name = cleanName,
                    searchQuery = rawQuery,
                    category = category,
                    subtitle = subtitle,
                    latitude = lat,
                    longitude = lon
                )
            }
        }
        setDestinationPoint(lat, lon, cleanName, autoRoute = true)
    }

    fun setDestinationPoint(
        lat: Double,
        lon: Double,
        label: String? = null,
        autoRoute: Boolean = true
    ) {
        val displayLabel = label?.takeIf { it.isNotBlank() }
            ?: "Destino (${CoordinateParser.formatCoordinates(lat, lon)})"
        val point = SelectedPoint(
            latitude = lat,
            longitude = lon,
            label = displayLabel
        )
        hasShownArrivalShareForCurrentTrip = false
        arrivalPromptTimerJob?.cancel()
        arrivalPromptTimerJob = null
        _uiState.update {
            it.copy(
                destination = point,
                isCrosshairMode = false,
                showSearchSheet = false,
                showMenuSheet = false,
                routeError = null,
                isNavigating = false,
                isFollowingGps = false,
                arrivalSharePrompt = null,
                mapFocusRequest = MapFocusTarget(lat, lon, zoom = 15.toByte())
            )
        }
        scope.launch {
            val roadName = mapDataManager.findNearestRoadName(lat, lon)
            if (roadName != null) {
                _uiState.update { state ->
                    if (state.destination?.latitude == lat && state.destination.longitude == lon) {
                        state.copy(destination = state.destination.copy(nearestRoad = roadName))
                    } else state
                }
            }
        }
        if (autoRoute) {
            calculateCurrentRoute()
        }
    }

    fun setOriginPoint(lat: Double, lon: Double, label: String? = null) {
        val displayLabel = label?.takeIf { it.isNotBlank() }
            ?: "Origen (${CoordinateParser.formatCoordinates(lat, lon)})"
        _uiState.update {
            it.copy(
                manualOrigin = SelectedPoint(lat, lon, displayLabel),
                isCrosshairMode = false,
                routeError = null,
                isFollowingGps = false,
                mapFocusRequest = MapFocusTarget(lat, lon, zoom = 14.toByte())
            )
        }
        if (_uiState.value.destination != null) {
            calculateCurrentRoute()
        }
    }

    fun useLiveGpsAsOrigin() {
        _uiState.update { it.copy(manualOrigin = null, isFollowingGps = true) }
        val gps = _uiState.value.gpsPosition
        if (gps != null) {
            _uiState.update {
                it.copy(mapFocusRequest = MapFocusTarget(gps.latitude, gps.longitude, zoom = 16.toByte()))
            }
            if (_uiState.value.destination != null) {
                calculateCurrentRoute()
            }
        } else {
            _uiState.update {
                it.copy(
                    pendingMessage = "Esperando señal GPS… También puedes fijar un punto de inicio manual en el mapa."
                )
            }
        }
    }

    fun onUserPannedMap() {
        if (_uiState.value.isFollowingGps) {
            _uiState.update { it.copy(isFollowingGps = false) }
        }
    }

    fun centerOnMyLocationOrDefault() {
        val gps = _uiState.value.gpsPosition
        if (gps != null) {
            _uiState.update {
                it.copy(
                    isFollowingGps = true,
                    mapFocusRequest = MapFocusTarget(gps.latitude, gps.longitude, zoom = 17.toByte())
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    mapFocusRequest = MapFocusTarget(
                        ElSalvadorPlaces.SAN_SALVADOR_LAT,
                        ElSalvadorPlaces.SAN_SALVADOR_LON,
                        zoom = 13.toByte()
                    ),
                    pendingMessage = "Sin señal GPS todavía. Centrado en San Salvador."
                )
            }
        }
    }

    fun selectProfile(profile: RouteProfile) {
        _uiState.update { it.copy(selectedProfile = profile, isNavigating = false) }
        if (_uiState.value.destination != null) {
            calculateCurrentRoute()
        }
    }

    fun toggleRouteProfile() {
        val next = if (_uiState.value.selectedProfile == RouteProfile.CAR) {
            RouteProfile.FOOT
        } else {
            RouteProfile.CAR
        }
        selectProfile(next)
    }

    fun calculateCurrentRoute() {
        val state = _uiState.value
        val dest = state.destination ?: return
        if (state.initState !is OfflineInitState.Ready) return

        val originLatLon: Pair<Double, Double>? = when {
            state.manualOrigin != null -> state.manualOrigin.latitude to state.manualOrigin.longitude
            state.gpsPosition != null -> state.gpsPosition.latitude to state.gpsPosition.longitude
            else -> null
        }

        if (originLatLon == null) {
            _uiState.update {
                it.copy(
                    routeError = "Activa el GPS o toca \"Fijar inicio\" (o usa San Salvador como inicio) para calcular la ruta sin señal."
                )
            }
            return
        }

        scope.launch {
            _uiState.update { it.copy(isRouting = true, routeError = null) }
            val result = calculateRouteSmart(
                startLat = originLatLon.first,
                startLon = originLatLon.second,
                endLat = dest.latitude,
                endLon = dest.longitude,
                profile = state.selectedProfile,
                gps = if (state.manualOrigin == null) state.gpsPosition else null,
                allowForwardOriginRetry = state.manualOrigin == null,
                destinationLabel = dest.label
            )
            result.fold(
                onSuccess = { route ->
                    val latest = _uiState.updateAndGet { current ->
                        val gps = current.gpsPosition
                        val snap = if (gps != null) {
                            RouteGeometry.analyzePositionOnRoute(gps.latitude, gps.longitude, route)
                        } else null
                        val snapped = snap != null && snap.distanceToRouteMeters <= SNAP_TO_ROUTE_MAX_METERS
                        val updatedCursor = if (gps != null) {
                            CursorDisplayPosition(
                                latitude = if (snapped) snap!!.snappedLat else gps.latitude,
                                longitude = if (snapped) snap!!.snappedLon else gps.longitude,
                                bearingDegrees = when {
                                    snapped -> snap!!.segmentBearingDegrees
                                    gps.speedMps >= MIN_SPEED_FOR_HEADING_MPS && gps.bearing.isFinite() -> gps.bearing
                                    else -> current.cursorPosition?.bearingDegrees ?: lastReliableHeadingDeg ?: 0f
                                },
                                accuracyMeters = gps.accuracyMeters,
                                isSnappedToRoute = snapped,
                                nearestSegmentIndex = snap?.nearestSegmentIndex ?: 0,
                                distanceAlongRouteMeters = snap?.distanceAlongRouteMeters ?: 0.0
                            )
                        } else current.cursorPosition

                        val continueActiveNavigation = current.isNavigating && current.routeResult != null
                        val focusTarget = if (continueActiveNavigation) {
                            val focusLat = updatedCursor?.latitude ?: route.origin.latitude
                            val focusLon = updatedCursor?.longitude ?: route.origin.longitude
                            MapFocusTarget(focusLat, focusLon, zoom = 17.toByte())
                        } else {
                            buildRouteOverviewFocusTarget(route)
                        }

                        current.copy(
                            isRouting = false,
                            routeResult = route,
                            routeError = null,
                            isNavigating = continueActiveNavigation,
                            isFollowingGps = continueActiveNavigation && current.manualOrigin == null,
                            cursorPosition = updatedCursor,
                            activeStepIndex = 0,
                            distanceToNextTurnMeters = route.steps.firstOrNull()?.distanceMeters ?: 0.0,
                            remainingDistanceMeters = route.totalDistanceMeters,
                            remainingTimeMillis = route.totalTimeMillis,
                            currentRoadName = route.steps.firstOrNull()?.streetName?.takeIf { it.isNotBlank() }
                                ?: current.currentRoadName,
                            mapFocusRequest = focusTarget
                        )
                    }
                    scope.launch(Dispatchers.IO) {
                        runCatching {
                            val resolvedDestLabel = if (dest.label.startsWith("Destino (") && !dest.nearestRoad.isNullOrBlank()) {
                                dest.nearestRoad
                            } else {
                                dest.label
                            }
                            routeHistoryRepository.recordRoute(
                                originLabel = state.manualOrigin?.label ?: state.currentRoadName ?: "Mi GPS",
                                originLat = route.origin.latitude,
                                originLon = route.origin.longitude,
                                destinationLabel = resolvedDestLabel,
                                destinationLat = dest.latitude,
                                destinationLon = dest.longitude,
                                profileName = route.profile.name,
                                distanceMeters = route.totalDistanceMeters,
                                durationMillis = route.totalTimeMillis
                            )
                        }
                    }
                    voiceNavigator.resetRouteState()
                    if (latest.isNavigating) {
                        voiceNavigator.onNavigationProgress(
                            route = latest.routeResult,
                            activeStepIndex = latest.activeStepIndex,
                            distanceToTurnMeters = latest.distanceToNextTurnMeters,
                            isNavigating = true,
                            isVoiceEnabled = latest.isVoiceEnabled
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isRouting = false,
                            routeResult = null,
                            routeError = err.localizedMessage ?: "No se pudo calcular la ruta."
                        )
                    }
                }
            )
        }
    }

    fun startSanSalvadorFallbackOriginAndRoute() {
        setOriginPoint(
            ElSalvadorPlaces.SAN_SALVADOR_LAT,
            ElSalvadorPlaces.SAN_SALVADOR_LON,
            "San Salvador (Inicio manual)"
        )
    }

    fun startNavigation() {
        val route = _uiState.value.routeResult ?: return
        val cursor = _uiState.value.cursorPosition
        val focusLat = cursor?.latitude ?: _uiState.value.gpsPosition?.latitude ?: route.origin.latitude
        val focusLon = cursor?.longitude ?: _uiState.value.gpsPosition?.longitude ?: route.origin.longitude
        val latest = _uiState.updateAndGet {
            it.copy(
                isNavigating = true,
                isFollowingGps = true,
                activeStepIndex = 0,
                distanceToNextTurnMeters = route.steps.firstOrNull()?.distanceMeters ?: 0.0,
                remainingDistanceMeters = route.totalDistanceMeters,
                remainingTimeMillis = route.totalTimeMillis,
                mapFocusRequest = MapFocusTarget(focusLat, focusLon, zoom = 17.toByte())
            )
        }
        voiceNavigator.resetRouteState()
        voiceNavigator.onNavigationProgress(
            route = latest.routeResult,
            activeStepIndex = latest.activeStepIndex,
            distanceToTurnMeters = latest.distanceToNextTurnMeters,
            isNavigating = latest.isNavigating,
            isVoiceEnabled = latest.isVoiceEnabled
        )
    }

    fun stopNavigation() {
        voiceNavigator.resetRouteState()
        _uiState.update { it.copy(isNavigating = false) }
    }

    fun clearRoute() {
        rerouteJob?.cancel()
        arrivalPromptTimerJob?.cancel()
        arrivalPromptTimerJob = null
        hasShownArrivalShareForCurrentTrip = false
        isAutoRerouting = false
        sessionBlockedZones.clear()
        pendingApproachedTurn = null
        voiceNavigator.resetRouteState()
        _uiState.update {
            it.copy(
                destination = null,
                routeResult = null,
                routeError = null,
                isNavigating = false,
                showStepsSheet = false,
                showRouteOptionsSheet = false,
                showBlockedTurnsSheet = false,
                arrivalSharePrompt = null,
                remainingDistanceMeters = 0.0,
                remainingTimeMillis = 0L
            )
        }
    }

    fun reportWrongWayAndReroute() {
        val state = _uiState.value
        val route = state.routeResult
        if (state.destination == null || route == null) {
            _uiState.update { it.copy(pendingMessage = "Inicia una ruta para reportar sentido contrario.") }
            return
        }

        val blockTarget = determineWrongWayBlockTarget(
            route = route,
            activeStepIndex = state.activeStepIndex,
            distanceToNextTurnMeters = state.distanceToNextTurnMeters,
            gps = state.gpsPosition,
            cursor = state.cursorPosition,
            currentRoadName = state.currentRoadName
        )

        rerouteJob?.cancel()
        isAutoRerouting = false
        pendingApproachedTurn = null

        scope.launch {
            if (blockTarget != null) {
                addSessionBlockZone(RouteBlockZone(blockTarget.lat, blockTarget.lon))
                runCatching {
                    blockedTurnRepository.markConfirmedWrongWay(
                        streetName = blockTarget.streetName,
                        latitude = blockTarget.lat,
                        longitude = blockTarget.lon,
                        directionBearingDeg = blockTarget.bearingDeg
                    )
                }
            }
            val streetLabel = blockTarget?.streetName?.takeIf { it.isNotBlank() }
            val msg = if (streetLabel != null) {
                "Sentido contrario guardado ($streetLabel). Recalculando por otra vía…"
            } else {
                "Sentido contrario guardado. Recalculando por otra vía…"
            }
            _uiState.update { it.copy(pendingMessage = msg) }
            calculateCurrentRoute()
        }
    }

    fun deleteBlockedTurn(id: Int) {
        allowEmptyBackupOverwrite = true
        scope.launch {
            blockedTurnRepository.deleteById(id)
            if (_uiState.value.destination != null) {
                calculateCurrentRoute()
            }
        }
    }

    fun clearBlockedTurns() {
        allowEmptyBackupOverwrite = true
        sessionBlockedZones.clear()
        scope.launch {
            blockedTurnRepository.clearAll()
            _uiState.update {
                it.copy(pendingMessage = "Lista de calles bloqueadas limpiada.")
            }
            if (_uiState.value.destination != null) {
                calculateCurrentRoute()
            }
        }
    }

    fun setBlockedTurnsSheetVisible(visible: Boolean) {
        _uiState.update {
            it.copy(
                showBlockedTurnsSheet = visible,
                showRouteOptionsSheet = false,
                showMenuSheet = false
            )
        }
    }

    fun startReportPotholeWithCrosshair() {
        val gps = _uiState.value.gpsPosition
        val focus = if (gps != null) {
            MapFocusTarget(gps.latitude, gps.longitude, zoom = 17.toByte())
        } else {
            _uiState.value.mapFocusRequest
        }
        _uiState.update {
            it.copy(
                isCrosshairMode = true,
                crosshairTarget = CrosshairTarget.REPORT_POTHOLE,
                showMenuSheet = false,
                showSearchSheet = false,
                showPotholesSheet = false,
                isFollowingGps = false,
                mapFocusRequest = focus,
                pendingMessage = "Apunta la mira al túmulo y toca Guardar túmulo."
            )
        }
    }

    fun reportPotholeAtGpsOrCrosshair() {
        val gps = _uiState.value.gpsPosition
        if (gps == null) {
            startReportPotholeWithCrosshair()
            return
        }
        scope.launch {
            val road = runCatching {
                mapDataManager.findNearestRoadName(gps.latitude, gps.longitude)
            }.getOrNull().orEmpty()
            val added = potholeRepository.addPotholeIfNotDuplicate(
                latitude = gps.latitude,
                longitude = gps.longitude,
                streetName = road,
                notes = "Marcado en ruta"
            )
            _uiState.update {
                it.copy(
                    pendingMessage = if (added) {
                        if (road.isNotBlank()) "Túmulo guardado en $road."
                        else "Túmulo guardado. Visible al usar zoom normal."
                    } else {
                        "Ya hay un túmulo marcado en este punto."
                    }
                )
            }
        }
    }

    fun saveCrosshairAsPothole(lat: Double, lon: Double) {
        scope.launch {
            val road = runCatching { mapDataManager.findNearestRoadName(lat, lon) }.getOrNull().orEmpty()
            val added = potholeRepository.addPotholeIfNotDuplicate(
                latitude = lat,
                longitude = lon,
                streetName = road,
                notes = "Marcado en el mapa"
            )
            _uiState.update {
                it.copy(
                    isCrosshairMode = false,
                    crosshairTarget = CrosshairTarget.PICK_POINT,
                    mapFocusRequest = MapFocusTarget(lat, lon, zoom = 16.toByte()),
                    pendingMessage = if (added) {
                        "Túmulo guardado. Se muestra cuando el mapa está en zoom normal."
                    } else {
                        "Ya había un túmulo marcado cerca de este punto."
                    }
                )
            }
        }
    }

    fun deletePothole(id: Int) {
        allowEmptyBackupOverwrite = true
        scope.launch {
            potholeRepository.deleteById(id)
        }
    }

    fun clearPotholes() {
        allowEmptyBackupOverwrite = true
        scope.launch {
            potholeRepository.clearAll()
            _uiState.update {
                it.copy(pendingMessage = "Marcas de túmulos limpiadas.")
            }
        }
    }

    fun setPotholesSheetVisible(visible: Boolean) {
        _uiState.update {
            it.copy(
                showPotholesSheet = visible,
                showMenuSheet = false,
                showRouteOptionsSheet = false
            )
        }
    }

    fun focusOnPothole(pothole: PotholeEntity) {
        _uiState.update {
            it.copy(
                showPotholesSheet = false,
                isFollowingGps = false,
                mapFocusRequest = MapFocusTarget(pothole.latitude, pothole.longitude, zoom = 17.toByte())
            )
        }
    }

    fun exportBackupTextToUri(uri: Uri) {
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                val snapshot = buildCurrentBackupSnapshot()
                OfflineBackupManager.writeAutoBackup(appContext, snapshot)
                OfflineBackupManager.writeTextToUri(appContext, uri, snapshot)
            }
            _uiState.update {
                it.copy(
                    pendingMessage = if (ok) {
                        "Datos guardados correctamente."
                    } else {
                        "No se pudieron guardar los datos."
                    }
                )
            }
        }
    }

    fun importBackupTextFromUri(uri: Uri) {
        scope.launch {
            val resultCount = withContext(Dispatchers.IO) {
                if (!OfflineBackupManager.isTxtBackupFile(appContext, uri)) return@withContext -2
                val text = OfflineBackupManager.readTextFromUri(appContext, uri) ?: return@withContext -1
                val snapshot = OfflineBackupCodec.decode(text)
                if (snapshot.totalRecords == 0) return@withContext 0
                OfflineBackupManager.restoreSnapshotIntoDatabase(db, snapshot)
            }
            _uiState.update {
                it.copy(
                    pendingMessage = when {
                        resultCount == -2 -> "Archivo no compatible para cargar datos."
                        resultCount < 0 -> "No se pudo leer el archivo seleccionado."
                        resultCount == 0 -> "Todos los datos del archivo ya estaban guardados."
                        else -> "Se cargaron $resultCount registros correctamente."
                    }
                )
            }
        }
    }

    @OptIn(FlowPreview::class)
    private fun startBackupSync() {
        backupSyncJob?.cancel()
        backupSyncJob = scope.launch {
            withContext(Dispatchers.IO) {
                val initial = buildCurrentBackupSnapshot()
                if (initial.totalRecords == 0) {
                    val savedText = OfflineBackupManager.readBestAvailableBackupText(appContext)
                    if (!savedText.isNullOrBlank()) {
                        val decoded = OfflineBackupCodec.decode(savedText)
                        if (decoded.totalRecords > 0) {
                            OfflineBackupManager.restoreSnapshotIntoDatabase(db, decoded)
                        }
                    }
                } else {
                    OfflineBackupManager.writeAutoBackup(appContext, initial)
                }
            }

            combine(
                savedPlaces,
                routeHistory,
                searchedLocations,
                blockedTurns,
                potholes
            ) { places, history, searches, blocks, potholeList ->
                AppBackupSnapshot(
                    savedPlaces = places,
                    routeHistory = history,
                    searchedLocations = searches,
                    blockedTurns = blocks,
                    potholes = potholeList
                )
            }
                .drop(1)
                .debounce(800L)
                .collect { snapshot ->
                    if (snapshot.totalRecords > 0 || allowEmptyBackupOverwrite) {
                        allowEmptyBackupOverwrite = false
                        withContext(Dispatchers.IO) {
                            OfflineBackupManager.writeAutoBackup(appContext, snapshot)
                        }
                    }
                }
        }
    }

    private suspend fun buildCurrentBackupSnapshot(): AppBackupSnapshot {
        return AppBackupSnapshot(
            savedPlaces = runCatching { db.savedPlaceDao().getAllPlacesOnce() }.getOrDefault(emptyList()),
            routeHistory = runCatching { db.routeHistoryDao().getAll() }.getOrDefault(emptyList()),
            searchedLocations = runCatching { db.searchedLocationDao().getAll() }.getOrDefault(emptyList()),
            blockedTurns = runCatching { db.blockedTurnDao().getAll() }.getOrDefault(emptyList()),
            potholes = runCatching { potholeRepository.getAllOnce() }.getOrDefault(emptyList())
        )
    }

    private fun checkUpcomingPotholeAlert(
        pos: GpsPosition,
        isNavigating: Boolean,
        isVoiceEnabled: Boolean
    ) {
        if (!isNavigating || !isVoiceEnabled) return
        val list = potholes.value
        if (list.isEmpty()) return
        val nowMs = SystemClock.elapsedRealtime()
        for (pothole in list) {
            val dist = OfflineLocationTracker.haversineMeters(
                pos.latitude,
                pos.longitude,
                pothole.latitude,
                pothole.longitude
            )
            if (dist !in 25.0..115.0) continue

            if (pos.speedMps >= 2.0f && pos.bearing.isFinite()) {
                val bearingToPothole = RouteGeometry.bearingDegrees(
                    pos.latitude,
                    pos.longitude,
                    pothole.latitude,
                    pothole.longitude
                )
                if (RouteGeometry.shortestAngleDiffDegrees(pos.bearing, bearingToPothole) > 70f) {
                    continue
                }
            }

            val lastAlert = recentPotholeAlertTimesMs[pothole.id] ?: 0L
            if (nowMs - lastAlert < 120_000L) continue
            recentPotholeAlertTimesMs[pothole.id] = nowMs
            voiceNavigator.speakHazardAlert("Precaución, túmulo adelante.", isVoiceEnabled = true)
            break
        }
    }

    fun toggleNightMode() {
        val scheduleIsNight = isNightTimeNow()
        _uiState.update { state ->
            val targetIsNight = !state.isNightMode
            val matchesSchedule = (targetIsNight == scheduleIsNight)
            manualThemeOverridePeriodIsNight = if (matchesSchedule) null else scheduleIsNight
            state.copy(
                isNightMode = targetIsNight,
                isAutoNightMode = matchesSchedule
            )
        }
    }

    private fun syncAutoThemeWithClock() {
        val scheduleIsNight = isNightTimeNow()
        val overridePeriod = manualThemeOverridePeriodIsNight
        if (overridePeriod != null && overridePeriod != scheduleIsNight) {
            manualThemeOverridePeriodIsNight = null
        }
        if (manualThemeOverridePeriodIsNight == null) {
            _uiState.update { state ->
                if (state.isNightMode == scheduleIsNight && state.isAutoNightMode) {
                    state
                } else {
                    state.copy(isNightMode = scheduleIsNight, isAutoNightMode = true)
                }
            }
        }
    }

    private fun startAutoThemeScheduleObserver() {
        themeScheduleJob?.cancel()
        themeScheduleJob = scope.launch {
            syncAutoThemeWithClock()
            while (true) {
                val waitMs = (millisUntilNextDayNightBoundary() + 250L)
                    .coerceIn(1_000L, 60_000L)
                delay(waitMs)
                syncAutoThemeWithClock()
            }
        }
    }

    fun toggleVoiceGuidance() {
        val latest = _uiState.updateAndGet { it.copy(isVoiceEnabled = !it.isVoiceEnabled) }
        voiceNavigator.setVoiceEnabled(latest.isVoiceEnabled)
        if (latest.isVoiceEnabled && latest.isNavigating && latest.routeResult != null) {
            voiceNavigator.onNavigationProgress(
                route = latest.routeResult,
                activeStepIndex = latest.activeStepIndex,
                distanceToTurnMeters = latest.distanceToNextTurnMeters,
                isNavigating = latest.isNavigating,
                isVoiceEnabled = true
            )
        }
    }

    fun toggleCrosshairMode() {
        _uiState.update {
            it.copy(
                isCrosshairMode = !it.isCrosshairMode,
                crosshairTarget = CrosshairTarget.PICK_POINT,
                showMenuSheet = false
            )
        }
    }

    fun startSelectHomeOrWork(isWork: Boolean) {
        val category = if (isWork) "Trabajo" else "Casa"
        val existing = savedPlaces.value.firstOrNull {
            it.category.equals(category, ignoreCase = true) || it.name.equals(category, ignoreCase = true)
        }
        val focus = when {
            existing != null -> MapFocusTarget(existing.latitude, existing.longitude, zoom = 16.toByte())
            _uiState.value.gpsPosition != null -> {
                val gps = _uiState.value.gpsPosition!!
                MapFocusTarget(gps.latitude, gps.longitude, zoom = 16.toByte())
            }
            else -> _uiState.value.mapFocusRequest
        }
        _uiState.update {
            it.copy(
                isCrosshairMode = true,
                crosshairTarget = if (isWork) CrosshairTarget.SET_WORK else CrosshairTarget.SET_HOME,
                showMenuSheet = false,
                showSearchSheet = false,
                isFollowingGps = false,
                mapFocusRequest = focus,
                pendingMessage = if (isWork) {
                    "Mueve la mira al lugar de tu Trabajo y toca Guardar Trabajo."
                } else {
                    "Mueve la mira al lugar de tu Casa y toca Guardar Casa."
                }
            )
        }
    }

    fun onHomeOrWorkQuickClick(isWork: Boolean) {
        val category = if (isWork) "Trabajo" else "Casa"
        val existing = savedPlaces.value.firstOrNull {
            it.category.equals(category, ignoreCase = true) || it.name.equals(category, ignoreCase = true)
        }
        if (existing != null) {
            openSavedPlace(existing)
        } else {
            _uiState.update {
                it.copy(
                    isCrosshairMode = true,
                    crosshairTarget = if (isWork) CrosshairTarget.SET_WORK else CrosshairTarget.SET_HOME,
                    showMenuSheet = false,
                    showSearchSheet = false,
                    isFollowingGps = false,
                    pendingMessage = if (isWork) {
                        "Aún no tienes Trabajo guardado. Ubica la mira en el mapa para guardarlo."
                    } else {
                        "Aún no tienes Casa guardada. Ubica la mira en el mapa para guardarla."
                    }
                )
            }
        }
    }

    fun saveCrosshairAsHomeOrWork(lat: Double, lon: Double, isWork: Boolean) {
        val category = if (isWork) "Trabajo" else "Casa"
        scope.launch {
            val road = runCatching { mapDataManager.findNearestRoadName(lat, lon) }.getOrNull()
            val notes = road?.let { "Cerca de $it" } ?: "Fijado localmente en el mapa"
            repository.saveOrReplaceCategoryPlace(
                category = category,
                name = category,
                notes = notes,
                latitude = lat,
                longitude = lon
            )
            runCatching {
                searchedLocationRepository.saveSearchedLocation(
                    name = category,
                    searchQuery = category,
                    category = category,
                    subtitle = notes,
                    latitude = lat,
                    longitude = lon
                )
            }
            _uiState.update {
                it.copy(
                    isCrosshairMode = false,
                    crosshairTarget = CrosshairTarget.PICK_POINT,
                    mapFocusRequest = MapFocusTarget(lat, lon, zoom = 16.toByte()),
                    pendingMessage = if (isWork) {
                        "Trabajo guardado localmente. Toca Trabajo cuando quieras ir."
                    } else {
                        "Casa guardada localmente. Toca Casa cuando quieras ir."
                    }
                )
            }
        }
    }

    fun saveCurrentGpsAsHomeOrWork(isWork: Boolean) {
        val gps = _uiState.value.gpsPosition
        if (gps == null) {
            _uiState.update {
                it.copy(pendingMessage = "Esperando señal GPS… Mueve la mira al punto en el mapa para guardarlo.")
            }
            return
        }
        saveCrosshairAsHomeOrWork(gps.latitude, gps.longitude, isWork)
    }

    fun setSearchSheetVisible(visible: Boolean) {
        _uiState.update {
            if (visible) it.copy(showSearchSheet = true)
            else it.copy(showSearchSheet = false, searchQuery = "", offlineSearchResults = emptyList())
        }
    }

    suspend fun searchPlacesOffline(rawQuery: String, maxResults: Int = 12): List<OfflinePlaceMatch> {
        if (rawQuery.trim().length < 2) return emptyList()
        val state = _uiState.value
        val refLat = state.gpsPosition?.latitude
            ?: state.manualOrigin?.latitude
            ?: ElSalvadorPlaces.SAN_SALVADOR_LAT
        val refLon = state.gpsPosition?.longitude
            ?: state.manualOrigin?.longitude
            ?: ElSalvadorPlaces.SAN_SALVADOR_LON
        return runCatching {
            offlinePlaceRepository.search(
                rawQuery = rawQuery,
                userLat = refLat,
                userLon = refLon,
                maxResults = maxResults
            )
        }.getOrDefault(emptyList())
    }

    fun onSearchQueryChanged(rawQuery: String) {
        _uiState.update { it.copy(searchQuery = rawQuery) }
        searchJob?.cancel()
        if (rawQuery.trim().length < 2) {
            _uiState.update { it.copy(offlineSearchResults = emptyList()) }
            return
        }
        searchJob = scope.launch(Dispatchers.IO) {
            delay(80L)
            val matches = searchPlacesOffline(rawQuery, maxResults = 50)
            _uiState.update { it.copy(offlineSearchResults = matches) }
        }
    }

    fun setMenuSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(showMenuSheet = visible) }
    }

    fun setRouteOptionsSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(showRouteOptionsSheet = visible) }
    }

    fun setStepsSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(showStepsSheet = visible, showRouteOptionsSheet = false) }
    }

    fun setSaveDialogVisible(visible: Boolean) {
        _uiState.update { it.copy(showSaveDialog = visible, showRouteOptionsSheet = false) }
    }

    fun setHistorySheetVisible(visible: Boolean) {
        _uiState.update {
            it.copy(
                showHistorySheet = visible,
                showMenuSheet = false,
                showRouteOptionsSheet = false
            )
        }
    }

    fun openRouteHistoryItem(item: RouteHistoryEntity) {
        val profile = RouteProfile.entries.firstOrNull { it.name == item.profileName } ?: RouteProfile.CAR
        _uiState.update {
            it.copy(
                selectedProfile = profile,
                showHistorySheet = false,
                showSearchSheet = false,
                showMenuSheet = false
            )
        }
        setDestinationPoint(
            lat = item.destinationLatitude,
            lon = item.destinationLongitude,
            label = item.destinationLabel,
            autoRoute = true
        )
    }

    fun deleteRouteHistoryItem(id: Int) {
        allowEmptyBackupOverwrite = true
        scope.launch(Dispatchers.IO) {
            routeHistoryRepository.deleteById(id)
        }
    }

    fun clearRouteHistory() {
        allowEmptyBackupOverwrite = true
        scope.launch(Dispatchers.IO) {
            routeHistoryRepository.clearAll()
        }
    }

    fun deleteSearchedLocation(id: Int) {
        allowEmptyBackupOverwrite = true
        scope.launch(Dispatchers.IO) {
            searchedLocationRepository.deleteById(id)
        }
    }

    fun clearSearchedLocations() {
        allowEmptyBackupOverwrite = true
        scope.launch(Dispatchers.IO) {
            searchedLocationRepository.clearAll()
        }
    }

    fun dismissPendingMessage() {
        _uiState.update { it.copy(pendingMessage = null) }
    }

    private fun triggerArrivalSharePrompt(
        destinationLabel: String,
        latitude: Double,
        longitude: Double
    ) {
        arrivalPromptTimerJob?.cancel()
        val prompt = ArrivalSharePrompt(
            destinationLabel = destinationLabel,
            latitude = latitude,
            longitude = longitude,
            secondsRemaining = ArrivalSharePrompt.ARRIVAL_SHARE_TIMEOUT_SECONDS
        )
        _uiState.update { it.copy(arrivalSharePrompt = prompt) }
        arrivalPromptTimerJob = scope.launch {
            for (remaining in (ArrivalSharePrompt.ARRIVAL_SHARE_TIMEOUT_SECONDS - 1) downTo 1) {
                delay(1_000L)
                _uiState.update { state ->
                    val current = state.arrivalSharePrompt
                    if (current != null && current.id == prompt.id) {
                        state.copy(arrivalSharePrompt = current.copy(secondsRemaining = remaining))
                    } else {
                        state
                    }
                }
            }
            delay(1_000L)
            _uiState.update { state ->
                if (state.arrivalSharePrompt?.id == prompt.id) {
                    state.copy(arrivalSharePrompt = null)
                } else {
                    state
                }
            }
        }
    }

    fun dismissArrivalShare() {
        arrivalPromptTimerJob?.cancel()
        arrivalPromptTimerJob = null
        _uiState.update { it.copy(arrivalSharePrompt = null) }
    }

    fun dismissReleaseNotesDialog() {
        markReleaseNotesSeen(appContext)
        _uiState.update { it.copy(showReleaseNotesDialog = false) }
    }

    fun openReleaseNotesDialog() {
        _uiState.update {
            it.copy(
                showReleaseNotesDialog = true,
                showMenuSheet = false
            )
        }
    }

    fun saveCurrentDestination(name: String, notes: String, category: String) {
        val dest = _uiState.value.destination ?: return
        val finalName = name.trim().ifEmpty { dest.label }
        scope.launch {
            repository.savePlace(
                name = finalName,
                notes = notes.trim(),
                category = category,
                latitude = dest.latitude,
                longitude = dest.longitude
            )
            runCatching {
                searchedLocationRepository.saveSearchedLocation(
                    name = finalName,
                    category = category,
                    subtitle = notes.trim().ifBlank { "Lugar guardado offline" },
                    latitude = dest.latitude,
                    longitude = dest.longitude
                )
            }
            _uiState.update {
                it.copy(
                    destination = dest.copy(label = finalName),
                    showSaveDialog = false,
                    pendingMessage = "Guardado en tus lugares offline."
                )
            }
        }
    }

    fun saveCustomPlace(
        name: String,
        notes: String,
        category: String,
        latitude: Double,
        longitude: Double
    ) {
        val cleanName = name.trim()
        scope.launch {
            repository.savePlace(
                name = cleanName,
                notes = notes.trim(),
                category = category,
                latitude = latitude,
                longitude = longitude
            )
            runCatching {
                searchedLocationRepository.saveSearchedLocation(
                    name = cleanName,
                    category = category,
                    subtitle = notes.trim().ifBlank { "Lugar guardado offline" },
                    latitude = latitude,
                    longitude = longitude
                )
            }
        }
    }

    fun openSavedPlace(place: SavedPlaceEntity) {
        scope.launch { repository.markUsed(place.id) }
        setDestinationPoint(place.latitude, place.longitude, place.name, autoRoute = true)
    }

    fun deleteSavedPlace(id: Int) {
        allowEmptyBackupOverwrite = true
        scope.launch { repository.deleteById(id) }
    }

    fun focusOnStep(lat: Double, lon: Double) {
        _uiState.update {
            it.copy(
                showStepsSheet = false,
                isFollowingGps = false,
                mapFocusRequest = MapFocusTarget(lat, lon, zoom = 17.toByte())
            )
        }
    }

    companion object {
        private const val SNAP_TO_ROUTE_MAX_METERS = 35.0
        private const val PREFS_NAME = "rutasv_offline_prefs"
        private const val KEY_POI_INDEX_VERSION = "offline_poi_index_version"
        private const val CURRENT_POI_INDEX_VERSION = 3
        private const val KEY_SEEN_RELEASE_NOTES_VERSION = "seen_release_notes_version"
        const val APP_RELEASE_VERSION = "1.0.7"

        internal fun shouldShowReleaseNotesOnLaunch(
            context: Context,
            version: String = APP_RELEASE_VERSION
        ): Boolean {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return prefs.getString(KEY_SEEN_RELEASE_NOTES_VERSION, null) != version
        }

        internal fun markReleaseNotesSeen(
            context: Context,
            version: String = APP_RELEASE_VERSION
        ) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_SEEN_RELEASE_NOTES_VERSION, version)
                .apply()
        }
        private const val OFF_ROUTE_REROUTE_THRESHOLD_METERS = 45.0
        private const val MAX_ACCURACY_FOR_REROUTE_METERS = 55f
        private const val SILENT_REROUTE_COOLDOWN_MS = 4500L
        private const val APPROACH_TURN_CAPTURE_METERS = 55.0
        private const val MANUAL_UPCOMING_TURN_WINDOW_METERS = 120.0
        private const val BLOCK_OFFSET_INTO_STREET_METERS = 30.0
        private const val MIN_SPEED_FOR_HEADING_MPS = 2.5f
        private const val MIN_SPEED_FOR_AUTO_MISSED_TURN_MPS = 2.0f
        private const val OPPOSITE_DEPARTURE_ANGLE_DEG = 115f
        private const val AUTO_MISSED_TURN_EXPIRY_MS = 12_000L
        private const val RECENT_HEADING_MEMORY_MS = 180_000L
        private const val ARRIVAL_SHARE_TRIGGER_METERS = 40.0
        private const val MAX_ACCURACY_FOR_ARRIVAL_METERS = 65f
        private const val DAY_START_HOUR = 6
        private const val NIGHT_START_HOUR = 18

        internal fun buildRouteOverviewFocusTarget(route: OfflineRouteResult): MapFocusTarget {
            var minLat = minOf(route.origin.latitude, route.destination.latitude)
            var maxLat = maxOf(route.origin.latitude, route.destination.latitude)
            var minLon = minOf(route.origin.longitude, route.destination.longitude)
            var maxLon = maxOf(route.origin.longitude, route.destination.longitude)

            for (pt in route.routePoints) {
                if (pt.latitude < minLat) minLat = pt.latitude
                if (pt.latitude > maxLat) maxLat = pt.latitude
                if (pt.longitude < minLon) minLon = pt.longitude
                if (pt.longitude > maxLon) maxLon = pt.longitude
            }
            for (pt in route.offRoadTailPoints) {
                if (pt.latitude < minLat) minLat = pt.latitude
                if (pt.latitude > maxLat) maxLat = pt.latitude
                if (pt.longitude < minLon) minLon = pt.longitude
                if (pt.longitude > maxLon) maxLon = pt.longitude
            }
            return MapFocusTarget(
                latitude = (minLat + maxLat) / 2.0,
                longitude = (minLon + maxLon) / 2.0,
                overviewBounds = RouteOverviewBounds(
                    minLat = minLat,
                    maxLat = maxLat,
                    minLon = minLon,
                    maxLon = maxLon
                )
            )
        }

        internal fun isNightTimeForHour(hourOfDay: Int): Boolean =
            hourOfDay >= NIGHT_START_HOUR || hourOfDay < DAY_START_HOUR

        fun isNightTimeNow(calendar: Calendar = Calendar.getInstance()): Boolean =
            isNightTimeForHour(calendar.get(Calendar.HOUR_OF_DAY))

        internal fun millisUntilNextDayNightBoundary(now: Calendar = Calendar.getInstance()): Long {
            val hour = now.get(Calendar.HOUR_OF_DAY)
            val nextBoundary = (now.clone() as Calendar).apply {
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                when {
                    hour < DAY_START_HOUR -> set(Calendar.HOUR_OF_DAY, DAY_START_HOUR)
                    hour < NIGHT_START_HOUR -> set(Calendar.HOUR_OF_DAY, NIGHT_START_HOUR)
                    else -> {
                        add(Calendar.DAY_OF_YEAR, 1)
                        set(Calendar.HOUR_OF_DAY, DAY_START_HOUR)
                    }
                }
            }
            return (nextBoundary.timeInMillis - now.timeInMillis).coerceAtLeast(1_000L)
        }

        internal fun shouldTriggerArrivalShare(
            alreadyShownForTrip: Boolean,
            isNavigating: Boolean,
            hasRoute: Boolean,
            hasManualOrigin: Boolean,
            gpsLat: Double,
            gpsLon: Double,
            gpsAccuracyMeters: Float,
            destLat: Double?,
            destLon: Double?
        ): Boolean {
            if (alreadyShownForTrip || !isNavigating || !hasRoute || hasManualOrigin) return false
            if (destLat == null || destLon == null) return false
            if (!gpsAccuracyMeters.isFinite() || gpsAccuracyMeters > MAX_ACCURACY_FOR_ARRIVAL_METERS) return false
            val dist = OfflineLocationTracker.haversineMeters(gpsLat, gpsLon, destLat, destLon)
            return dist <= ARRIVAL_SHARE_TRIGGER_METERS
        }

        internal data class ApproachedTurnSnapshot(
            val streetName: String,
            val blockLat: Double,
            val blockLon: Double,
            val incomingBearing: Float,
            val outgoingBearing: Float,
            val recordedElapsedMs: Long
        )

        internal data class WrongWayBlockTarget(
            val streetName: String,
            val lat: Double,
            val lon: Double,
            val bearingDeg: Float
        )

        internal fun isTurnManeuverSign(sign: Int): Boolean = when (sign) {
            Instruction.TURN_LEFT,
            Instruction.TURN_SLIGHT_LEFT,
            Instruction.TURN_SHARP_LEFT,
            Instruction.TURN_RIGHT,
            Instruction.TURN_SLIGHT_RIGHT,
            Instruction.TURN_SHARP_RIGHT,
            Instruction.KEEP_LEFT,
            Instruction.KEEP_RIGHT,
            Instruction.U_TURN_LEFT,
            Instruction.U_TURN_RIGHT,
            Instruction.U_TURN_UNKNOWN -> true
            else -> false
        }

        internal fun shouldAutoBlockMissedTurn(
            approach: ApproachedTurnSnapshot?,
            gpsBearing: Float,
            gpsSpeedMps: Float,
            nowElapsedMs: Long
        ): Boolean {
            if (approach == null) return false
            if (nowElapsedMs - approach.recordedElapsedMs > AUTO_MISSED_TURN_EXPIRY_MS) return false
            if (gpsSpeedMps < MIN_SPEED_FOR_AUTO_MISSED_TURN_MPS) return false
            val stayedStraight = RouteGeometry.shortestAngleDiffDegrees(gpsBearing, approach.incomingBearing) <= 55f
            val avoidedTurn = RouteGeometry.shortestAngleDiffDegrees(gpsBearing, approach.outgoingBearing) > 50f
            return stayedStraight && avoidedTurn
        }

        internal fun determineWrongWayBlockTarget(
            route: OfflineRouteResult,
            activeStepIndex: Int,
            distanceToNextTurnMeters: Double,
            gps: GpsPosition?,
            cursor: CursorDisplayPosition?,
            currentRoadName: String?
        ): WrongWayBlockTarget? {
            val nextStep = route.steps.getOrNull(activeStepIndex + 1)
            if (nextStep != null &&
                isTurnManeuverSign(nextStep.sign) &&
                distanceToNextTurnMeters <= MANUAL_UPCOMING_TURN_WINDOW_METERS
            ) {
                val intoTurn = RouteGeometry.computeForwardBlockPointOnRoute(
                    route = route,
                    anchorLat = nextStep.lat,
                    anchorLon = nextStep.lon,
                    offsetIntoSegmentMeters = BLOCK_OFFSET_INTO_STREET_METERS
                )
                if (intoTurn != null) {
                    return WrongWayBlockTarget(
                        streetName = nextStep.streetName.ifBlank { currentRoadName ?: "Giro bloqueado" },
                        lat = intoTurn.first,
                        lon = intoTurn.second,
                        bearingDeg = intoTurn.third
                    )
                }
            }

            val anchorLat = cursor?.latitude ?: gps?.latitude ?: route.origin.latitude
            val anchorLon = cursor?.longitude ?: gps?.longitude ?: route.origin.longitude
            val forwardOnRoute = RouteGeometry.computeForwardBlockPointOnRoute(
                route = route,
                anchorLat = anchorLat,
                anchorLon = anchorLon,
                offsetIntoSegmentMeters = 32.0
            )
            if (forwardOnRoute != null) {
                val road = route.steps.getOrNull(activeStepIndex)?.streetName?.takeIf { it.isNotBlank() }
                    ?: currentRoadName
                    ?: "Vía bloqueada"
                return WrongWayBlockTarget(
                    streetName = road,
                    lat = forwardOnRoute.first,
                    lon = forwardOnRoute.second,
                    bearingDeg = forwardOnRoute.third
                )
            }

            val fallbackBearing = cursor?.bearingDegrees ?: gps?.bearing ?: 0f
            val (projLat, projLon) = RouteGeometry.projectPointMeters(anchorLat, anchorLon, fallbackBearing, 30.0)
            return WrongWayBlockTarget(
                streetName = currentRoadName ?: "Vía bloqueada",
                lat = projLat,
                lon = projLon,
                bearingDeg = fallbackBearing
            )
        }

        @Volatile
        private var instance: OfflineNavigationController? = null

        fun getInstance(context: Context): OfflineNavigationController {
            return instance ?: synchronized(this) {
                instance ?: OfflineNavigationController(context.applicationContext).also {
                    instance = it
                }
            }
        }
    }
}
