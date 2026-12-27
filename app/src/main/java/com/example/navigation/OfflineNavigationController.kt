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
import com.example.data.local.CachedRouteRepository
import com.example.data.local.OfflineBackupCodec
import com.example.data.local.OfflineBackupManager
import com.example.data.local.OfflinePlaceMatch
import com.example.data.local.OfflinePlaceRepository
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
import com.example.map.OsmHazardPoint
import com.example.map.OsmRoadAlerts
import com.example.map.RouteProfile
import com.example.map.RouteRoadLevel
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
import com.example.util.RecordedTrackPoint
import com.example.util.RouteGeometry
import com.example.util.SilentRouteLearner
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
    private var consecutiveOffRouteFixes: Int = 0
    private var hasShownArrivalShareForCurrentTrip: Boolean = false
    private var lastRerouteElapsedMs: Long = 0L
    private var lastLocationStartElapsedMs: Long = 0L
    private var lastRoadLookupElapsedMs: Long = 0L
    private var lastReliableHeadingDeg: Float? = null
    private var lastReliableHeadingElapsedMs: Long = 0L
    private var cachedCumDistRouteRef: OfflineRouteResult? = null
    private var cachedCumDist: DoubleArray = DoubleArray(0)
    private var lastSpokenLevelCueKey: String? = null
    private var allowEmptyBackupOverwrite: Boolean = false
    @Volatile
    private var trafficSignalsLat: DoubleArray = DoubleArray(0)
    @Volatile
    private var trafficSignalsLon: DoubleArray = DoubleArray(0)
    @Volatile
    private var latestTileHazards: List<OsmHazardPoint> = emptyList()
    private val tripLock = Any()
    private val tripBreadcrumbs = mutableListOf<RecordedTrackPoint>()
    private var tripInitialRoute: OfflineRouteResult? = null
    private var tripDestLabel: String = ""
    private var tripProfile: RouteProfile = RouteProfile.CAR
    private var tripStartedElapsedMs: Long = 0L
    private var tripHadReroute: Boolean = false

    init {
        _uiState.update {
            it.copy(
                userNickname = loadUserNickname(appContext)
            )
        }
        startBackupSync()
        startAutoThemeScheduleObserver()
        preloadTrafficSignals()
        refreshLocationPermission()
        initializeOfflineData()
    }

    private fun preloadTrafficSignals() {
        scope.launch {
            val (lats, lons) = OsmRoadAlerts.loadOfflineTrafficSignals(appContext)
            trafficSignalsLat = lats
            trafficSignalsLon = lons
        }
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
                    withContext(Dispatchers.Main) {
                        onSearchQueryChanged(currentQuery)
                    }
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
                    val effectiveHeading = resolveEffectiveDepartureBearing(
                        gps = pos,
                        lastReliableHeadingDeg = lastReliableHeadingDeg,
                        lastReliableHeadingElapsedMs = lastReliableHeadingElapsedMs,
                        nowElapsedMs = SystemClock.elapsedRealtime(),
                        profile = state.selectedProfile,
                        isReroute = true
                    )
                    val snap = if (route != null) {
                        RouteGeometry.analyzePositionOnRoute(
                            lat = pos.latitude,
                            lon = pos.longitude,
                            route = route,
                            previousSegmentIndex = if (prevCursor?.isSnappedToRoute == true) prevCursor.nearestSegmentIndex else null,
                            previousProgressMeters = if (prevCursor?.isSnappedToRoute == true) prevCursor.distanceAlongRouteMeters else null,
                            headingDegrees = effectiveHeading
                        )
                    } else {
                        null
                    }

                    val snapped = snap != null && snap.distanceToRouteMeters <= SNAP_TO_ROUTE_MAX_METERS
                    val cursor = CursorDisplayPosition(
                        latitude = if (snapped && snap != null) snap.snappedLat else pos.latitude,
                        longitude = if (snapped && snap != null) snap.snappedLon else pos.longitude,
                        bearingDegrees = when {
                            snapped && snap != null -> snap.segmentBearingDegrees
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
                    val offRouteDist = snap?.distanceToRouteMeters ?: 0.0
                    val isGenuineOffRouteFix = updatedNav.isNavigating &&
                        route != null &&
                        dest != null &&
                        updatedNav.manualOrigin == null &&
                        updatedNav.initState is OfflineInitState.Ready &&
                        snap != null &&
                        !snap.isNearOffRoadTail &&
                        offRouteDist > OFF_ROUTE_REROUTE_THRESHOLD_METERS &&
                        pos.accuracyMeters <= MAX_ACCURACY_FOR_REROUTE_METERS

                    if (isGenuineOffRouteFix && dest != null) {
                        consecutiveOffRouteFixes++
                        val distToDest = OfflineLocationTracker.haversineMeters(
                            pos.latitude, pos.longitude, dest.latitude, dest.longitude
                        )
                        val now = SystemClock.elapsedRealtime()
                        val confirmedOffRoute = consecutiveOffRouteFixes >= 2 ||
                            (offRouteDist > 140.0 && pos.accuracyMeters <= 25f)
                        if (confirmedOffRoute &&
                            distToDest > 50.0 &&
                            !isAutoRerouting &&
                            (now - lastRerouteElapsedMs) >= SILENT_REROUTE_COOLDOWN_MS
                        ) {
                            shouldSilentReroute = true
                            rerouteDest = dest
                            rerouteProfile = updatedNav.selectedProfile
                        }
                    } else {
                        consecutiveOffRouteFixes = 0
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

                    val speedKmh = kotlin.math.round(pos.speedMps * 3.6f).toInt().coerceAtLeast(0)
                    val computedAlert = if (updatedNav.isNavigating && updatedNav.destination != null) {
                        OsmRoadAlerts.evaluateAutomaticRoadAlert(
                            currentLat = cursor.latitude,
                            currentLon = cursor.longitude,
                            headingDeg = cursor.bearingDegrees,
                            speedKmh = speedKmh,
                            speedLimitKmh = updatedNav.currentSpeedLimitKmh,
                            routePoints = route?.routePoints,
                            nearestRouteSegmentIndex = cursor.nearestSegmentIndex,
                            trafficSignalsLat = trafficSignalsLat,
                            trafficSignalsLon = trafficSignalsLon,
                            tileHazards = latestTileHazards,
                            isCarProfile = updatedNav.selectedProfile.isMotorized
                        )
                    } else {
                        null
                    }

                    val levelCue = if (updatedNav.isNavigating && snapped && route != null && snap != null && route.levelSpans.isNotEmpty()) {
                        if (cachedCumDistRouteRef !== route) {
                            cachedCumDistRouteRef = route
                            cachedCumDist = RouteGeometry.computeCumulativeDistances(route.routePoints)
                        }
                        RouteGeometry.evaluateRouteLevelCue(
                            route = route,
                            cumulativeDistances = cachedCumDist,
                            currentProgressMeters = snap.distanceAlongRouteMeters,
                            lookAheadMeters = 130.0
                        )
                    } else {
                        null
                    }

                    updatedNav.copy(
                        activeRoadAlert = computedAlert,
                        currentRoadLevelCue = levelCue
                    )
                }

                voiceNavigator.onNavigationProgress(
                    route = updatedState.routeResult,
                    activeStepIndex = updatedState.activeStepIndex,
                    distanceToTurnMeters = updatedState.distanceToNextTurnMeters,
                    isNavigating = updatedState.isNavigating,
                    isVoiceEnabled = updatedState.isVoiceEnabled
                )

                val activeAlert = updatedState.activeRoadAlert
                if (activeAlert != null && updatedState.isNavigating) {
                    voiceNavigator.speakAutomaticAlert(
                        alertKey = activeAlert.alertKey,
                        phrase = activeAlert.voiceText,
                        isVoiceEnabled = updatedState.isVoiceEnabled
                    )
                }
                val levelCue = updatedState.currentRoadLevelCue
                if (levelCue != null && updatedState.isNavigating && updatedState.routeResult != null) {
                    val cueKey = "level_${updatedState.routeResult.hashCode()}_${levelCue.spanKey}_${levelCue.level.name}"
                    if (cueKey != lastSpokenLevelCueKey && (!levelCue.isApproaching || levelCue.distanceMeters <= 110.0)) {
                        lastSpokenLevelCueKey = cueKey
                        val roundedMeters = (kotlin.math.round(levelCue.distanceMeters / 10.0).toInt() * 10).coerceAtLeast(10)
                        val sidePhrase = when (levelCue.turnDirection) {
                            com.example.util.RouteLevelTurnDirection.LEFT -> " a la izquierda"
                            com.example.util.RouteLevelTurnDirection.RIGHT -> " a la derecha"
                            com.example.util.RouteLevelTurnDirection.STRAIGHT -> ""
                        }
                        val placePhrase = if (levelCue.placeName.isNotBlank()) {
                            " de ${levelCue.placeName}"
                        } else {
                            ""
                        }
                        val phrase = when (levelCue.level) {
                            RouteRoadLevel.BRIDGE -> if (levelCue.isApproaching) {
                                "A $roundedMeters metros, dirígete por arriba$sidePhrase al paso a desnivel$placePhrase."
                            } else {
                                "Dirígete por arriba$sidePhrase al paso a desnivel$placePhrase."
                            }
                            RouteRoadLevel.TUNNEL -> if (levelCue.isApproaching) {
                                "A $roundedMeters metros, sigue por abajo$sidePhrase en el paso a desnivel$placePhrase."
                            } else {
                                "Sigue por abajo en el paso a desnivel$placePhrase."
                            }
                            RouteRoadLevel.NORMAL -> ""
                        }
                        if (phrase.isNotEmpty()) {
                            voiceNavigator.speakAutomaticAlert(
                                alertKey = cueKey,
                                phrase = phrase,
                                isVoiceEnabled = updatedState.isVoiceEnabled
                            )
                        }
                    }
                } else if (!updatedState.isNavigating) {
                    lastSpokenLevelCueKey = null
                }

                if (updatedState.isNavigating && updatedState.manualOrigin == null) {
                    recordTripBreadcrumb(pos)
                }

                if (shouldTriggerArrivalPrompt) {
                    val arrivalSnapshot = snapshotAndClearTripRecording()
                    if (arrivalSnapshot != null) {
                        persistDrivenRouteSilently(arrivalSnapshot, arrivalDestLabel)
                    }
                    triggerArrivalSharePrompt(
                        destinationLabel = arrivalDestLabel,
                        latitude = pos.latitude,
                        longitude = pos.longitude
                    )
                }

                val safeRerouteDest = rerouteDest
                if (shouldSilentReroute && safeRerouteDest != null) {
                    triggerSilentAutoReroute(pos, safeRerouteDest, rerouteProfile)
                }

                val nowRoad = SystemClock.elapsedRealtime()
                if (nowRoad - lastRoadLookupElapsedMs > ROAD_INFO_REFRESH_INTERVAL_MS) {
                    lastRoadLookupElapsedMs = nowRoad
                    val isCar = updatedState.selectedProfile.isMotorized
                    val isNav = updatedState.isNavigating
                    scope.launch {
                        val info = mapDataManager.findNearestRoadInfo(
                            lat = pos.latitude,
                            lon = pos.longitude,
                            isCarProfile = isCar
                        )
                        val hazards = if (isNav && isCar) {
                            mapDataManager.findOsmTileHazards(pos.latitude, pos.longitude)
                        } else {
                            emptyList()
                        }
                        if (isNav && isCar) {
                            latestTileHazards = hazards
                        }
                        if (info != null) {
                            _uiState.update { state ->
                                state.copy(
                                    currentRoadName = info.name ?: state.currentRoadName,
                                    currentSpeedLimitKmh = if (state.selectedProfile.isMotorized) {
                                        info.speedLimitKmh
                                    } else {
                                        null
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private suspend fun calculateRouteSmart(
        startLat: Double,
        startLon: Double,
        endLat: Double,
        endLon: Double,
        profile: RouteProfile,
        gps: GpsPosition?,
        isReroute: Boolean,
        destinationLabel: String = "Ruta offline"
    ): Result<OfflineRouteResult> {
        val nowElapsed = SystemClock.elapsedRealtime()
        val liveBearing = resolveEffectiveDepartureBearing(
            gps = gps,
            lastReliableHeadingDeg = lastReliableHeadingDeg,
            lastReliableHeadingElapsedMs = lastReliableHeadingElapsedMs,
            nowElapsedMs = nowElapsed,
            profile = profile,
            isReroute = isReroute
        )
        val initial = mapDataManager.calculateRoute(
            startLat = startLat,
            startLon = startLon,
            endLat = endLat,
            endLon = endLon,
            profile = profile,
            originBearingDegrees = liveBearing
        )

        if (initial.isSuccess) {
            silentlyPersistCachedRoute(initial.getOrThrow(), destinationLabel)
            return initial
        }

        val cachedFallback = runCatching {
            cachedRouteRepository.findMatchingRoute(startLat, startLon, endLat, endLon, profile, emptyList())
        }.getOrNull()
        return if (cachedFallback != null) Result.success(cachedFallback) else initial
    }

    private suspend fun calculateRouteOptionsSmart(
        startLat: Double,
        startLon: Double,
        endLat: Double,
        endLon: Double,
        profile: RouteProfile,
        gps: GpsPosition?,
        destinationLabel: String = "Ruta offline"
    ): Result<List<OfflineRouteResult>> {
        val nowElapsed = SystemClock.elapsedRealtime()
        val liveBearing = resolveEffectiveDepartureBearing(
            gps = gps,
            lastReliableHeadingDeg = lastReliableHeadingDeg,
            lastReliableHeadingElapsedMs = lastReliableHeadingElapsedMs,
            nowElapsedMs = nowElapsed,
            profile = profile,
            isReroute = false
        )
        val activeStops = _uiState.value.intermediateStops
        if (activeStops.isNotEmpty()) {
            val waypoints = buildList {
                add(org.mapsforge.core.model.LatLong(startLat, startLon))
                activeStops.forEach { stop ->
                    add(org.mapsforge.core.model.LatLong(stop.latitude, stop.longitude))
                }
                add(org.mapsforge.core.model.LatLong(endLat, endLon))
            }
            val viaResult = mapDataManager.calculateRouteViaWaypoints(
                waypoints = waypoints,
                profile = profile
            )
            return viaResult.map { listOf(it) }
        }

        val preferred = runCatching {
            withContext(Dispatchers.IO) {
                cachedRouteRepository.findPreferredDrivenRoute(
                    startLat = startLat,
                    startLon = startLon,
                    endLat = endLat,
                    endLon = endLon,
                    profile = profile
                )
            }
        }.getOrNull()

        val initial = mapDataManager.calculateAlternativeRoutes(
            startLat = startLat,
            startLon = startLon,
            endLat = endLat,
            endLon = endLon,
            profile = profile,
            originBearingDegrees = liveBearing
        )

        if (initial.isSuccess) {
            val routes = initial.getOrThrow()
            routes.firstOrNull()?.let { silentlyPersistCachedRoute(it, destinationLabel) }
            if (preferred != null) {
                val merged = ArrayList<OfflineRouteResult>(3)
                merged.add(preferred)
                for (candidate in routes) {
                    if (!SilentRouteLearner.isDuplicateRoute(preferred, candidate)) {
                        merged.add(candidate)
                    }
                    if (merged.size >= 3) break
                }
                return Result.success(merged)
            }
            return initial
        }

        if (preferred != null) {
            return Result.success(listOf(preferred))
        }

        val cachedFallback = runCatching {
            cachedRouteRepository.findMatchingRoute(startLat, startLon, endLat, endLon, profile, emptyList())
        }.getOrNull()
        return if (cachedFallback != null) Result.success(listOf(cachedFallback)) else initial
    }

    private fun silentlyPersistCachedRoute(
        route: OfflineRouteResult,
        destinationLabel: String
    ) {
        scope.launch(Dispatchers.IO) {
            runCatching {
                cachedRouteRepository.saveRouteSilently(route, destinationLabel, emptyList())
            }
        }
    }

    private data class CompletedTripSnapshot(
        val points: List<RecordedTrackPoint>,
        val initialRoute: OfflineRouteResult?,
        val profile: RouteProfile,
        val durationMs: Long,
        val hadReroute: Boolean,
        val destinationLabel: String
    )

    private fun startTripRecording(
        route: OfflineRouteResult,
        destinationLabel: String,
        initialGps: GpsPosition?,
        isManualOrigin: Boolean
    ) {
        synchronized(tripLock) {
            tripBreadcrumbs.clear()
            if (isManualOrigin) {
                tripInitialRoute = null
                tripStartedElapsedMs = 0L
                tripHadReroute = false
                tripDestLabel = ""
                return
            }
            tripInitialRoute = route
            tripProfile = route.profile
            tripDestLabel = destinationLabel
            tripStartedElapsedMs = SystemClock.elapsedRealtime()
            tripHadReroute = false
            if (initialGps != null) {
                SilentRouteLearner.appendTrackPoint(
                    tripBreadcrumbs,
                    RecordedTrackPoint(
                        latitude = initialGps.latitude,
                        longitude = initialGps.longitude,
                        elapsedMs = tripStartedElapsedMs,
                        accuracyMeters = initialGps.accuracyMeters
                    )
                )
            }
        }
    }

    private fun recordTripBreadcrumb(pos: GpsPosition) {
        val now = SystemClock.elapsedRealtime()
        synchronized(tripLock) {
            if (tripStartedElapsedMs <= 0L) return
            SilentRouteLearner.appendTrackPoint(
                tripBreadcrumbs,
                RecordedTrackPoint(
                    latitude = pos.latitude,
                    longitude = pos.longitude,
                    elapsedMs = now,
                    accuracyMeters = pos.accuracyMeters
                )
            )
        }
    }

    private fun markTripRerouted() {
        synchronized(tripLock) {
            if (tripStartedElapsedMs > 0L) {
                tripHadReroute = true
            }
        }
    }

    private fun clearTripRecording() {
        synchronized(tripLock) {
            tripBreadcrumbs.clear()
            tripInitialRoute = null
            tripStartedElapsedMs = 0L
            tripHadReroute = false
            tripDestLabel = ""
        }
    }

    private fun snapshotAndClearTripRecording(): CompletedTripSnapshot? {
        val now = SystemClock.elapsedRealtime()
        return synchronized(tripLock) {
            if (tripStartedElapsedMs <= 0L || tripBreadcrumbs.isEmpty()) {
                tripBreadcrumbs.clear()
                tripInitialRoute = null
                tripStartedElapsedMs = 0L
                tripHadReroute = false
                tripDestLabel = ""
                null
            } else {
                val snapshot = CompletedTripSnapshot(
                    points = tripBreadcrumbs.toList(),
                    initialRoute = tripInitialRoute,
                    profile = tripProfile,
                    durationMs = (now - tripStartedElapsedMs).coerceAtLeast(0L),
                    hadReroute = tripHadReroute,
                    destinationLabel = tripDestLabel
                )
                tripBreadcrumbs.clear()
                tripInitialRoute = null
                tripStartedElapsedMs = 0L
                tripHadReroute = false
                tripDestLabel = ""
                snapshot
            }
        }
    }

    private fun persistDrivenRouteSilently(
        snapshot: CompletedTripSnapshot,
        fallbackDestinationLabel: String
    ) {
        if (!SilentRouteLearner.isMeaningfulTrip(snapshot.points, snapshot.durationMs)) return
        scope.launch(Dispatchers.IO) {
            runCatching {
                val firstPt = snapshot.points.first()
                val lastPt = snapshot.points.last()
                val existingPreferred = cachedRouteRepository.findPreferredDrivenRoute(
                    startLat = firstPt.latitude,
                    startLon = firstPt.longitude,
                    endLat = lastPt.latitude,
                    endLon = lastPt.longitude,
                    profile = snapshot.profile
                )
                val deviated = snapshot.hadReroute ||
                    SilentRouteLearner.isSignificantlyDifferentFromRoute(snapshot.points, snapshot.initialRoute)
                if (!deviated && existingPreferred == null) return@runCatching

                val rawLatLongs = snapshot.points.map {
                    org.mapsforge.core.model.LatLong(it.latitude, it.longitude)
                }
                val simplified = SilentRouteLearner.simplifyTrack(rawLatLongs, toleranceMeters = 12.0)
                if (simplified.size < 2) return@runCatching

                val drivenDistance = SilentRouteLearner.computeTrackDistanceMeters(simplified)
                val waypoints = SilentRouteLearner.selectWaypointsForRouting(simplified, maxTotalWaypoints = 6)
                val snappedRoute = mapDataManager.calculateRouteViaWaypoints(
                    waypoints = waypoints,
                    profile = snapshot.profile,
                    expectedDistanceMeters = drivenDistance
                ).getOrNull()

                val routeToSave = snappedRoute ?: SilentRouteLearner.buildFallbackDrivenRoute(
                    points = simplified,
                    profile = snapshot.profile,
                    durationMs = snapshot.durationMs
                )
                val label = snapshot.destinationLabel.ifBlank { fallbackDestinationLabel }.ifBlank { "Ruta offline" }
                cachedRouteRepository.saveUserDrivenRouteSilently(routeToSave, label)
            }
        }
    }

    private fun triggerSilentAutoReroute(
        gps: GpsPosition,
        dest: SelectedPoint,
        profile: RouteProfile
    ) {
        if (isAutoRerouting) return
        markTripRerouted()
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
                    isReroute = true,
                    destinationLabel = dest.label
                )
                result.onSuccess { newRoute ->
                    val latest = _uiState.updateAndGet { state ->
                        if (state.destination?.latitude != dest.latitude ||
                            state.destination.longitude != dest.longitude
                        ) {
                            return@updateAndGet state
                        }
                        val heading = resolveEffectiveDepartureBearing(
                            gps = gps,
                            lastReliableHeadingDeg = lastReliableHeadingDeg,
                            lastReliableHeadingElapsedMs = lastReliableHeadingElapsedMs,
                            nowElapsedMs = SystemClock.elapsedRealtime(),
                            profile = state.selectedProfile,
                            isReroute = true
                        )
                        val snap = RouteGeometry.analyzePositionOnRoute(
                            gps.latitude,
                            gps.longitude,
                            newRoute,
                            headingDegrees = heading
                        )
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
                            alternativeRoutes = emptyList(),
                            selectedRouteIndex = 0,
                            routeError = null,
                            cursorPosition = cursor,
                            activeStepIndex = 0,
                            distanceToNextTurnMeters = newRoute.steps.firstOrNull()?.distanceMeters ?: 0.0,
                            remainingDistanceMeters = newRoute.totalDistanceMeters,
                            remainingTimeMillis = newRoute.totalTimeMillis
                        )
                    }
                    if (latest.isVoiceEnabled && latest.isNavigating) {
                        voiceNavigator.speakRerouteAnnouncement(isVoiceEnabled = true)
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
                consecutiveOffRouteFixes = 0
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
        _uiState.update {
            it.copy(
                selectedProfile = profile,
                isNavigating = false,
                alternativeRoutes = emptyList(),
                selectedRouteIndex = 0,
                activeRoadAlert = null,
                currentSpeedLimitKmh = if (profile.isMotorized) it.currentSpeedLimitKmh else null
            )
        }
        if (_uiState.value.destination != null) {
            calculateCurrentRoute()
        }
    }

    fun toggleRouteProfile() {
        val next = when (_uiState.value.selectedProfile) {
            RouteProfile.CAR -> RouteProfile.MOTO
            RouteProfile.MOTO -> RouteProfile.FOOT
            RouteProfile.FOOT -> RouteProfile.CAR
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
            val result = calculateRouteOptionsSmart(
                startLat = originLatLon.first,
                startLon = originLatLon.second,
                endLat = dest.latitude,
                endLon = dest.longitude,
                profile = state.selectedProfile,
                gps = if (state.manualOrigin == null) state.gpsPosition else null,
                destinationLabel = dest.label
            )
            result.fold(
                onSuccess = { routes ->
                    val route = routes.first()
                    val latest = _uiState.updateAndGet { current ->
                        val gps = current.gpsPosition
                        val heading = resolveEffectiveDepartureBearing(
                            gps = gps,
                            lastReliableHeadingDeg = lastReliableHeadingDeg,
                            lastReliableHeadingElapsedMs = lastReliableHeadingElapsedMs,
                            nowElapsedMs = SystemClock.elapsedRealtime(),
                            profile = current.selectedProfile,
                            isReroute = true
                        )
                        val snap = if (gps != null) {
                            RouteGeometry.analyzePositionOnRoute(
                                gps.latitude,
                                gps.longitude,
                                route,
                                headingDegrees = heading
                            )
                        } else null
                        val snapped = snap != null && snap.distanceToRouteMeters <= SNAP_TO_ROUTE_MAX_METERS
                        val updatedCursor = if (gps != null) {
                            CursorDisplayPosition(
                                latitude = if (snapped && snap != null) snap.snappedLat else gps.latitude,
                                longitude = if (snapped && snap != null) snap.snappedLon else gps.longitude,
                                bearingDegrees = when {
                                    snapped && snap != null -> snap.segmentBearingDegrees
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
                            buildRoutesOverviewFocusTarget(routes)
                        }

                        current.copy(
                            isRouting = false,
                            routeResult = route,
                            alternativeRoutes = if (continueActiveNavigation) emptyList() else routes,
                            selectedRouteIndex = 0,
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
                            alternativeRoutes = emptyList(),
                            selectedRouteIndex = 0,
                            routeError = err.localizedMessage ?: "No se pudo calcular la ruta."
                        )
                    }
                }
            )
        }
    }

    fun selectAlternativeRoute(index: Int) {
        val updated = _uiState.updateAndGet { current ->
            val chosen = current.alternativeRoutes.getOrNull(index) ?: return@updateAndGet current
            if (index == current.selectedRouteIndex && current.routeResult === chosen) {
                return@updateAndGet current
            }
            val gps = current.gpsPosition
            val heading = resolveEffectiveDepartureBearing(
                gps = gps,
                lastReliableHeadingDeg = lastReliableHeadingDeg,
                lastReliableHeadingElapsedMs = lastReliableHeadingElapsedMs,
                nowElapsedMs = SystemClock.elapsedRealtime(),
                profile = current.selectedProfile,
                isReroute = true
            )
            val snap = if (gps != null) {
                RouteGeometry.analyzePositionOnRoute(
                    gps.latitude,
                    gps.longitude,
                    chosen,
                    headingDegrees = heading
                )
            } else null
            val snapped = snap != null && snap.distanceToRouteMeters <= SNAP_TO_ROUTE_MAX_METERS
            val updatedCursor = if (gps != null) {
                CursorDisplayPosition(
                    latitude = if (snapped && snap != null) snap.snappedLat else gps.latitude,
                    longitude = if (snapped && snap != null) snap.snappedLon else gps.longitude,
                    bearingDegrees = when {
                        snapped && snap != null -> snap.segmentBearingDegrees
                        gps.speedMps >= MIN_SPEED_FOR_HEADING_MPS && gps.bearing.isFinite() -> gps.bearing
                        else -> current.cursorPosition?.bearingDegrees ?: lastReliableHeadingDeg ?: 0f
                    },
                    accuracyMeters = gps.accuracyMeters,
                    isSnappedToRoute = snapped,
                    nearestSegmentIndex = snap?.nearestSegmentIndex ?: 0,
                    distanceAlongRouteMeters = snap?.distanceAlongRouteMeters ?: 0.0
                )
            } else current.cursorPosition

            current.copy(
                routeResult = chosen,
                selectedRouteIndex = index,
                cursorPosition = updatedCursor,
                activeStepIndex = 0,
                distanceToNextTurnMeters = chosen.steps.firstOrNull()?.distanceMeters ?: 0.0,
                remainingDistanceMeters = chosen.totalDistanceMeters,
                remainingTimeMillis = chosen.totalTimeMillis,
                currentRoadName = chosen.steps.firstOrNull()?.streetName?.takeIf { it.isNotBlank() }
                    ?: current.currentRoadName,
                mapFocusRequest = if (current.isNavigating) {
                    current.mapFocusRequest
                } else {
                    buildRoutesOverviewFocusTarget(current.alternativeRoutes)
                }
            )
        }
        updated.routeResult?.let { chosen ->
            val destLabel = updated.destination?.label ?: "Ruta offline"
            silentlyPersistCachedRoute(chosen, destLabel)
        }
        consecutiveOffRouteFixes = 0
        voiceNavigator.resetRouteState()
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
        consecutiveOffRouteFixes = 0
        val cursor = _uiState.value.cursorPosition
        val focusLat = cursor?.latitude ?: _uiState.value.gpsPosition?.latitude ?: route.origin.latitude
        val focusLon = cursor?.longitude ?: _uiState.value.gpsPosition?.longitude ?: route.origin.longitude
        val latest = _uiState.updateAndGet {
            it.copy(
                isNavigating = true,
                isFollowingGps = true,
                alternativeRoutes = emptyList(),
                selectedRouteIndex = 0,
                activeStepIndex = 0,
                distanceToNextTurnMeters = route.steps.firstOrNull()?.distanceMeters ?: 0.0,
                remainingDistanceMeters = route.totalDistanceMeters,
                remainingTimeMillis = route.totalTimeMillis,
                mapFocusRequest = MapFocusTarget(focusLat, focusLon, zoom = 17.toByte())
            )
        }
        startTripRecording(
            route = route,
            destinationLabel = latest.destination?.label.orEmpty(),
            initialGps = latest.gpsPosition,
            isManualOrigin = latest.manualOrigin != null
        )
        voiceNavigator.resetRouteState()
        voiceNavigator.onNavigationProgress(
            route = latest.routeResult,
            activeStepIndex = latest.activeStepIndex,
            distanceToTurnMeters = latest.distanceToNextTurnMeters,
            isNavigating = latest.isNavigating,
            isVoiceEnabled = latest.isVoiceEnabled
        )
        if (latest.selectedProfile.isMotorized) {
            scope.launch {
                val info = mapDataManager.findNearestRoadInfo(focusLat, focusLon, isCarProfile = true)
                val hazards = mapDataManager.findOsmTileHazards(focusLat, focusLon)
                latestTileHazards = hazards
                if (info != null) {
                    _uiState.update { state ->
                        if (state.isNavigating && state.selectedProfile.isMotorized) {
                            state.copy(
                                currentRoadName = info.name ?: state.currentRoadName,
                                currentSpeedLimitKmh = info.speedLimitKmh
                            )
                        } else state
                    }
                }
            }
        }
    }

    fun stopNavigation() {
        consecutiveOffRouteFixes = 0
        clearTripRecording()
        voiceNavigator.resetRouteState()
        latestTileHazards = emptyList()
        lastSpokenLevelCueKey = null
        _uiState.update { it.copy(isNavigating = false, activeRoadAlert = null, currentRoadLevelCue = null) }
    }

    fun clearRoute() {
        rerouteJob?.cancel()
        arrivalPromptTimerJob?.cancel()
        arrivalPromptTimerJob = null
        hasShownArrivalShareForCurrentTrip = false
        isAutoRerouting = false
        consecutiveOffRouteFixes = 0
        clearTripRecording()
        latestTileHazards = emptyList()
        lastSpokenLevelCueKey = null
        voiceNavigator.resetRouteState()
        _uiState.update {
            it.copy(
                destination = null,
                routeResult = null,
                alternativeRoutes = emptyList(),
                selectedRouteIndex = 0,
                routeError = null,
                isNavigating = false,
                showStepsSheet = false,
                showRouteOptionsSheet = false,
                arrivalSharePrompt = null,
                activeRoadAlert = null,
                currentRoadLevelCue = null,
                remainingDistanceMeters = 0.0,
                remainingTimeMillis = 0L,
                intermediateStops = emptyList()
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
                searchedLocations
            ) { places, history, searches ->
                AppBackupSnapshot(
                    savedPlaces = places,
                    routeHistory = history,
                    searchedLocations = searches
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
            searchedLocations = runCatching { db.searchedLocationDao().getAll() }.getOrDefault(emptyList())
        )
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
        val currentGps = _uiState.value.gpsPosition
        val focus = when {
            existing != null -> MapFocusTarget(existing.latitude, existing.longitude, zoom = 16.toByte())
            currentGps != null -> MapFocusTarget(currentGps.latitude, currentGps.longitude, zoom = 16.toByte())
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

    fun setUserNickname(rawNickname: String) {
        val clean = sanitizeUserNickname(rawNickname)
        saveUserNickname(appContext, clean)
        _uiState.update {
            it.copy(
                userNickname = clean,
                pendingMessage = if (clean.isNotEmpty()) "¡Listo, $clean!" else "Usando saludo predeterminado."
            )
        }
    }

    fun startAddStopOnMap() {
        val state = _uiState.value
        if (state.destination == null) return
        if (state.intermediateStops.size >= MAX_INTERMEDIATE_STOPS) {
            _uiState.update {
                it.copy(pendingMessage = "Máximo $MAX_INTERMEDIATE_STOPS paradas intermedias.")
            }
            return
        }
        val focus = state.destination
        _uiState.update {
            it.copy(
                isCrosshairMode = true,
                crosshairTarget = CrosshairTarget.SET_STOP,
                showSearchSheet = false,
                showMenuSheet = false,
                showRouteOptionsSheet = false,
                mapFocusRequest = MapFocusTarget(focus.latitude, focus.longitude, zoom = 15.toByte())
            )
        }
    }

    fun addIntermediateStop(latitude: Double, longitude: Double, label: String? = null) {
        val cleanLabel = label?.trim()?.takeIf { it.isNotEmpty() }
            ?: "Parada ${CoordinateParser.formatCoordinates(latitude, longitude)}"
        var added = false
        _uiState.update { current ->
            if (current.destination == null) return@update current
            if (current.intermediateStops.size >= MAX_INTERMEDIATE_STOPS) {
                return@update current.copy(pendingMessage = "Máximo $MAX_INTERMEDIATE_STOPS paradas intermedias.")
            }
            added = true
            val newStop = SelectedPoint(
                latitude = latitude,
                longitude = longitude,
                label = cleanLabel
            )
            current.copy(
                intermediateStops = current.intermediateStops + newStop,
                isCrosshairMode = false,
                crosshairTarget = CrosshairTarget.PICK_POINT,
                pendingMessage = "Parada agregada: $cleanLabel"
            )
        }
        if (added) {
            calculateCurrentRoute()
        }
    }

    fun removeIntermediateStop(index: Int) {
        var removed = false
        _uiState.update { current ->
            if (index !in current.intermediateStops.indices) return@update current
            removed = true
            current.copy(
                intermediateStops = current.intermediateStops.filterIndexed { i, _ -> i != index }
            )
        }
        if (removed && _uiState.value.destination != null) {
            calculateCurrentRoute()
        }
    }

    fun clearIntermediateStops() {
        val hadStops = _uiState.value.intermediateStops.isNotEmpty()
        _uiState.update { it.copy(intermediateStops = emptyList()) }
        if (hadStops && _uiState.value.destination != null) {
            calculateCurrentRoute()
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
        private const val SNAP_TO_ROUTE_MAX_METERS = 42.0
        private const val PREFS_NAME = "rutasv_offline_prefs"
        private const val KEY_POI_INDEX_VERSION = "offline_poi_index_version"
        private const val CURRENT_POI_INDEX_VERSION = 3
        private const val KEY_SEEN_RELEASE_NOTES_VERSION = "seen_release_notes_version_r2"
        private const val KEY_USER_NICKNAME = "user_nickname"
        const val MAX_INTERMEDIATE_STOPS = 3
        private const val MAX_NICKNAME_LENGTH = 24
        const val APP_RELEASE_VERSION = "1.25"

        internal fun sanitizeUserNickname(raw: String): String =
            raw.replace("\n", " ")
                .replace("\r", " ")
                .trim()
                .replace(Regex("\\s+"), " ")
                .take(MAX_NICKNAME_LENGTH)

        internal fun loadUserNickname(context: Context): String {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return sanitizeUserNickname(prefs.getString(KEY_USER_NICKNAME, "").orEmpty())
        }

        internal fun saveUserNickname(context: Context, nickname: String) {
            val clean = sanitizeUserNickname(nickname)
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_USER_NICKNAME, clean)
                .apply()
        }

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
        private const val OFF_ROUTE_REROUTE_THRESHOLD_METERS = 65.0
        private const val MAX_ACCURACY_FOR_REROUTE_METERS = 38f
        private const val SILENT_REROUTE_COOLDOWN_MS = 7000L
        private const val MIN_SPEED_FOR_HEADING_MPS = 3.5f
        private const val RECENT_HEADING_MEMORY_MS = 12_000L
        private const val ARRIVAL_SHARE_TRIGGER_METERS = 40.0
        private const val MAX_ACCURACY_FOR_ARRIVAL_METERS = 65f
        private const val ROAD_INFO_REFRESH_INTERVAL_MS = 2_500L
        private const val DAY_START_HOUR = 6
        private const val NIGHT_START_HOUR = 18

        internal fun resolveEffectiveDepartureBearing(
            gps: GpsPosition?,
            lastReliableHeadingDeg: Float?,
            lastReliableHeadingElapsedMs: Long,
            nowElapsedMs: Long,
            profile: RouteProfile,
            isReroute: Boolean
        ): Float? {
            if (!profile.isMotorized) return null
            val live = gps?.takeIf {
                it.speedMps >= MIN_SPEED_FOR_HEADING_MPS && it.bearing.isFinite()
            }?.bearing
            if (live != null) return live
            if (!isReroute) return null
            val ageMs = nowElapsedMs - lastReliableHeadingElapsedMs
            return if (ageMs in 0L..RECENT_HEADING_MEMORY_MS) lastReliableHeadingDeg?.takeIf { it.isFinite() } else null
        }

        internal fun buildRouteOverviewFocusTarget(route: OfflineRouteResult): MapFocusTarget =
            buildRoutesOverviewFocusTarget(listOf(route))

        internal fun buildRoutesOverviewFocusTarget(routes: List<OfflineRouteResult>): MapFocusTarget {
            val first = routes.first()
            var minLat = minOf(first.origin.latitude, first.destination.latitude)
            var maxLat = maxOf(first.origin.latitude, first.destination.latitude)
            var minLon = minOf(first.origin.longitude, first.destination.longitude)
            var maxLon = maxOf(first.origin.longitude, first.destination.longitude)

            for (route in routes) {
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
