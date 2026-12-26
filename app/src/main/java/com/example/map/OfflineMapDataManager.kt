package com.example.map

import android.content.Context
import com.example.location.OfflineLocationTracker
import com.graphhopper.GHRequest
import com.graphhopper.GraphHopper
import com.graphhopper.ResponsePath
import com.graphhopper.config.CHProfile
import com.graphhopper.config.Profile
import com.graphhopper.routing.DefaultWeightingFactory
import com.graphhopper.routing.WeightingFactory
import com.graphhopper.routing.ev.BooleanEncodedValue
import com.graphhopper.routing.ev.DecimalEncodedValue
import com.graphhopper.routing.ev.DefaultEncodedValueFactory
import com.graphhopper.routing.ev.EnumEncodedValue
import com.graphhopper.routing.ev.IntEncodedValue
import com.graphhopper.routing.ev.Lanes
import com.graphhopper.routing.ev.RoadClass
import com.graphhopper.routing.ev.RoadEnvironment
import com.graphhopper.routing.ev.Smoothness
import com.graphhopper.routing.ev.Surface
import com.graphhopper.routing.ev.TrackType
import com.graphhopper.routing.util.EdgeFilter
import com.graphhopper.routing.util.EncodingManager
import com.graphhopper.routing.util.FlagEncoder
import com.graphhopper.routing.weighting.Weighting
import com.graphhopper.util.EdgeIteratorState
import com.graphhopper.util.Instruction
import com.graphhopper.util.Parameters
import com.graphhopper.util.shapes.GHPoint
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.mapsforge.core.model.LatLong
import org.mapsforge.core.model.Tile
import org.mapsforge.core.util.MercatorProjection
import org.mapsforge.map.reader.MapFile
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipInputStream

enum class RouteProfile(val ghName: String, val label: String) {
    CAR("car", "Carro"),
    MOTO("car", "Moto"),
    FOOT("foot", "A pie");

    val isMotorized: Boolean get() = this == CAR || this == MOTO
}

data class RouteStep(
    val index: Int,
    val sign: Int,
    val instructionText: String,
    val streetName: String,
    val distanceMeters: Double,
    val timeMillis: Long,
    val lat: Double,
    val lon: Double
)

data class RouteBlockZone(
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Double = 14.0
)

enum class RouteRoadLevel {
    NORMAL,
    BRIDGE,
    TUNNEL
}

data class RouteLevelSpan(
    val fromPointIndex: Int,
    val toPointIndex: Int,
    val level: RouteRoadLevel
)

data class OfflineRouteResult(
    val profile: RouteProfile,
    val origin: LatLong,
    val destination: LatLong,
    val routePoints: List<LatLong>,
    val offRoadTailPoints: List<LatLong>,
    val offRoadTailMeters: Double,
    val totalDistanceMeters: Double,
    val totalTimeMillis: Long,
    val steps: List<RouteStep>,
    val corridorSummary: String = "",
    val levelSpans: List<RouteLevelSpan> = emptyList()
)

sealed class OfflineInitState {
    data class Preparing(val stepLabel: String, val progress: Float) : OfflineInitState()
    data class Ready(val mapFile: File, val mapSizeMb: Double) : OfflineInitState()
    data class Error(val message: String) : OfflineInitState()
}

class OfflineMapDataManager(private val context: Context) {

    private val mutex = Mutex()
    private val hazardTileMutex = Mutex()
    private var hopper: GraphHopper? = null
    private var readyMapFile: File? = null
    private var hazardMapReader: MapFile? = null
    private val hazardTileCache = object : LinkedHashMap<String, List<OsmHazardPoint>>(24, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<OsmHazardPoint>>?): Boolean =
            size > 24
    }

    suspend fun initialize(onProgress: (OfflineInitState.Preparing) -> Unit): OfflineInitState =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val existingMap = readyMapFile
                val existingHopper = hopper
                if (existingMap != null && existingHopper != null) {
                    return@withLock OfflineInitState.Ready(
                        mapFile = existingMap,
                        mapSizeMb = existingMap.length() / (1024.0 * 1024.0)
                    )
                }

                try {
                    val offlineDir = File(context.filesDir, "offline_sv")
                    offlineDir.mkdirs()

                    // 1. Copy bundled Mapsforge vector map of El Salvador (or validated download fallback if absent)
                    val mapFile = File(offlineDir, "el-salvador.map")
                    if (!isValidMapsforgeFile(mapFile)) {
                        if (mapFile.exists()) {
                            mapFile.delete()
                        }
                        onProgress(
                            OfflineInitState.Preparing(
                                "Copiando mapa completo de El Salvador sin internet…",
                                0.12f
                            )
                        )
                        val tmpMap = File(offlineDir, "el-salvador.map.tmp")
                        if (tmpMap.exists()) tmpMap.delete()
                        val copiedAsset = runCatching {
                            context.assets.open("el-salvador.map").use { input ->
                                FileOutputStream(tmpMap).use { output ->
                                    input.copyTo(output, bufferSize = 65536)
                                }
                            }
                            isValidMapsforgeFile(tmpMap)
                        }.getOrDefault(false)

                        if (!copiedAsset) {
                            if (tmpMap.exists()) tmpMap.delete()
                            downloadFileWithProgress(
                                urlString = "https://raw.githubusercontent.com/mabeldandoval/rutasv/main/app/src/main/assets/el-salvador.map",
                                outputFile = tmpMap,
                                validator = ::isValidMapsforgeFile,
                                invalidMessage = "El archivo de mapa descargado está incompleto o dañado."
                            ) { pct ->
                                onProgress(
                                    OfflineInitState.Preparing(
                                        "Descargando mapa (${(pct * 100).toInt()}%)...",
                                        0.10f + pct * 0.30f
                                    )
                                )
                            }
                        }
                        replaceFileAtomically(tmpMap, mapFile)
                    }

                    // 2. Copy bundled GraphHopper routing graph for El Salvador (or validated download fallback)
                    val ghDir = File(offlineDir, "el-salvador-gh")
                    val markerFile = File(ghDir, ".sv_graph_ready_gh53_tc5")
                    val ghZipFile = File(offlineDir, "el-salvador-gh53.zip")
                    if (!markerFile.exists()) {
                        onProgress(
                            OfflineInitState.Preparing(
                                "Actualizando red vial y restricciones de giro sin internet…",
                                0.42f
                            )
                        )
                        if (ghZipFile.exists() && !isValidZipFile(ghZipFile)) {
                            ghZipFile.delete()
                        }
                        if (!isValidZipFile(ghZipFile)) {
                            val tmpZip = File(offlineDir, "el-salvador-gh53.zip.tmp")
                            if (tmpZip.exists()) tmpZip.delete()
                            val copiedGhAsset = runCatching {
                                context.assets.open("el-salvador-gh53.zip").use { input ->
                                    FileOutputStream(tmpZip).use { output ->
                                        input.copyTo(output, bufferSize = 65536)
                                    }
                                }
                                isValidZipFile(tmpZip)
                            }.getOrDefault(false)

                            if (!copiedGhAsset) {
                                if (tmpZip.exists()) tmpZip.delete()
                                downloadFileWithProgress(
                                    urlString = "https://raw.githubusercontent.com/mabeldandoval/rutasv/main/app/src/main/assets/el-salvador-gh53.zip",
                                    outputFile = tmpZip,
                                    validator = ::isValidZipFile,
                                    invalidMessage = "El paquete de rutas descargado está incompleto o dañado."
                                ) { pct ->
                                    onProgress(
                                        OfflineInitState.Preparing(
                                            "Descargando rutas (${(pct * 100).toInt()}%)...",
                                            0.40f + pct * 0.35f
                                        )
                                    )
                                }
                            }
                            replaceFileAtomically(tmpZip, ghZipFile)
                        }

                        onProgress(
                            OfflineInitState.Preparing(
                                "Descomprimiendo red de carreteras y caminos rurales…",
                                0.78f
                            )
                        )
                        if (ghDir.exists()) ghDir.deleteRecursively()
                        ghDir.mkdirs()

                        ZipInputStream(BufferedInputStream(ghZipFile.inputStream())).use { zis ->
                            val buf = ByteArray(65536)
                            var entry = zis.nextEntry
                            while (entry != null) {
                                val outFile = File(ghDir, entry.name)
                                // Guard against Zip Slip
                                if (!outFile.canonicalPath.startsWith(ghDir.canonicalPath + File.separator)) {
                                    throw SecurityException("Invalid zip entry: ${entry.name}")
                                }
                                if (entry.isDirectory) {
                                    outFile.mkdirs()
                                } else {
                                    outFile.parentFile?.mkdirs()
                                    FileOutputStream(outFile).use { fos ->
                                        var count = zis.read(buf)
                                        while (count != -1) {
                                            fos.write(buf, 0, count)
                                            count = zis.read(buf)
                                        }
                                    }
                                }
                                zis.closeEntry()
                                entry = zis.nextEntry
                            }
                        }
                        markerFile.createNewFile()
                        // Remove extracted archive to avoid doubling internal storage usage.
                        runCatching { if (ghZipFile.exists()) ghZipFile.delete() }
                    } else if (ghZipFile.exists()) {
                        runCatching { ghZipFile.delete() }
                    }

                    // 3. Load GraphHopper in memory-mapped / fast CH mode
                    onProgress(
                        OfflineInitState.Preparing(
                            "Cargando motor de rutas sin internet…",
                            0.80f
                        )
                    )
                    val gh = object : GraphHopper() {
                        override fun createWeightingFactory(): WeightingFactory {
                            val baseFactory = DefaultWeightingFactory(graphHopperStorage, encodingManager)
                            val em = encodingManager
                            val carAccessKey = EncodingManager.getKey("car", "access")
                            val carAccessEnc = if (em.hasEncodedValue(carAccessKey)) {
                                em.getBooleanEncodedValue(carAccessKey)
                            } else {
                                null
                            }
                            val avgSpeedKey = EncodingManager.getKey("car", "average_speed")
                            val avgSpeedEnc = if (em.hasEncodedValue(avgSpeedKey)) {
                                em.getDecimalEncodedValue(avgSpeedKey)
                            } else {
                                null
                            }
                            val roadClassEnc = if (em.hasEncodedValue(RoadClass.KEY)) {
                                em.getEnumEncodedValue(RoadClass.KEY, RoadClass::class.java)
                            } else {
                                null
                            }
                            val roadEnvEnc = if (em.hasEncodedValue(RoadEnvironment.KEY)) {
                                em.getEnumEncodedValue(RoadEnvironment.KEY, RoadEnvironment::class.java)
                            } else {
                                null
                            }
                            val surfaceEnc = if (em.hasEncodedValue(Surface.KEY)) {
                                em.getEnumEncodedValue(Surface.KEY, Surface::class.java)
                            } else {
                                null
                            }
                            val smoothnessEnc = if (em.hasEncodedValue(Smoothness.KEY)) {
                                em.getEnumEncodedValue(Smoothness.KEY, Smoothness::class.java)
                            } else {
                                null
                            }
                            val trackTypeEnc = if (em.hasEncodedValue(TrackType.KEY)) {
                                em.getEnumEncodedValue(TrackType.KEY, TrackType::class.java)
                            } else {
                                null
                            }
                            val lanesEnc = if (em.hasEncodedValue(Lanes.KEY)) {
                                em.getIntEncodedValue(Lanes.KEY)
                            } else {
                                null
                            }
                            return WeightingFactory { profile, hints, disableTurnCosts ->
                                val base = baseFactory.createWeighting(profile, hints, disableTurnCosts)
                                if (profile.name == "car") {
                                    MainRoadCarWeighting(
                                        delegate = base,
                                        carAccessEnc = carAccessEnc,
                                        avgSpeedEnc = avgSpeedEnc,
                                        roadClassEnc = roadClassEnc,
                                        roadEnvEnc = roadEnvEnc,
                                        surfaceEnc = surfaceEnc,
                                        smoothnessEnc = smoothnessEnc,
                                        trackTypeEnc = trackTypeEnc,
                                        lanesEnc = lanesEnc
                                    )
                                } else {
                                    base
                                }
                            }
                        }
                    }.apply {
                        val defaultEvFactory = DefaultEncodedValueFactory()
                        setEncodedValueFactory { name ->
                            if (name.substringBefore('|').trim() == Lanes.KEY) {
                                Lanes.create()
                            } else {
                                defaultEvFactory.create(name)
                            }
                        }
                        graphHopperLocation = ghDir.absolutePath
                        setProfiles(
                            Profile("car")
                                .setVehicle("car")
                                .setWeighting("fastest")
                                .setTurnCosts(true)
                                .putHint(Parameters.Routing.U_TURN_COSTS, 180),
                            Profile("foot")
                                .setVehicle("foot")
                                .setWeighting("fastest")
                        )
                        chPreparationHandler.setCHProfiles(
                            CHProfile("car"),
                            CHProfile("foot")
                        )
                    }
                    gh.importOrLoad()
                    hopper = gh
                    readyMapFile = mapFile

                    OfflineInitState.Ready(
                        mapFile = mapFile,
                        mapSizeMb = mapFile.length() / (1024.0 * 1024.0)
                    )
                } catch (e: Exception) {
                    OfflineInitState.Error(
                        e.localizedMessage ?: "No se pudo preparar el mapa offline de El Salvador."
                    )
                }
            }
        }

    suspend fun findNearestRoadName(lat: Double, lon: Double): String? =
        findNearestRoadInfo(lat, lon, isCarProfile = true)?.name

    suspend fun findNearestRoadInfo(
        lat: Double,
        lon: Double,
        isCarProfile: Boolean = true
    ): NearestRoadInfo? = withContext(Dispatchers.IO) {
        val gh = hopper ?: return@withContext null
        runCatching {
            val em = gh.encodingManager
            val carAccessKey = EncodingManager.getKey("car", "access")
            val carAccessEnc: BooleanEncodedValue? = if (em.hasEncodedValue(carAccessKey)) {
                em.getBooleanEncodedValue(carAccessKey)
            } else {
                null
            }
            val filter = if (isCarProfile && carAccessEnc != null) {
                EdgeFilter { edge -> edge.get(carAccessEnc) || edge.getReverse(carAccessEnc) }
            } else {
                EdgeFilter.ALL_EDGES
            }
            var snap = gh.locationIndex.findClosest(lat, lon, filter)
            if (!snap.isValid && filter !== EdgeFilter.ALL_EDGES) {
                snap = gh.locationIndex.findClosest(lat, lon, EdgeFilter.ALL_EDGES)
            }
            if (!snap.isValid) return@runCatching null

            val edge = snap.closestEdge
            val name = edge.name?.takeIf { it.isNotBlank() }
            val speedLimitKmh = if (isCarProfile) {
                val avgSpeedKey = EncodingManager.getKey("car", "average_speed")
                val avgSpeedEnc: DecimalEncodedValue? = if (em.hasEncodedValue(avgSpeedKey)) {
                    em.getDecimalEncodedValue(avgSpeedKey)
                } else {
                    null
                }
                val roadClassEnc: EnumEncodedValue<RoadClass>? = if (em.hasEncodedValue(RoadClass.KEY)) {
                    em.getEnumEncodedValue(RoadClass.KEY, RoadClass::class.java)
                } else {
                    null
                }
                val rawSpeed = if (avgSpeedEnc != null) {
                    val forwardSpeed = edge.get(avgSpeedEnc)
                    if (forwardSpeed > 0.0) forwardSpeed else edge.getReverse(avgSpeedEnc)
                } else {
                    0.0
                }
                val roadClass = roadClassEnc?.let { edge.get(it) }
                OsmRoadAlerts.normalizeOsmSpeedLimitKmh(rawSpeed, roadClass)
            } else {
                null
            }
            NearestRoadInfo(name = name, speedLimitKmh = speedLimitKmh)
        }.getOrNull()
    }

    suspend fun findOsmTileHazards(lat: Double, lon: Double): List<OsmHazardPoint> =
        withContext(Dispatchers.IO) {
            val mapFile = readyMapFile ?: return@withContext emptyList()
            if (!mapFile.exists() || mapFile.length() < 150_000L) return@withContext emptyList()

            val zoom: Byte = 15
            val tileX = MercatorProjection.longitudeToTileX(lon, zoom)
            val tileY = MercatorProjection.latitudeToTileY(lat, zoom)
            val cacheKey = "$zoom/$tileX/$tileY"

            hazardTileMutex.withLock {
                hazardTileCache[cacheKey]?.let { return@withLock it }

                val hazards = runCatching {
                    val reader = hazardMapReader ?: MapFile(mapFile).also { hazardMapReader = it }
                    val minX = (tileX - 1).coerceAtLeast(0)
                    val maxX = (tileX + 1).coerceAtMost(Tile.getMaxTileNumber(zoom))
                    val minY = (tileY - 1).coerceAtLeast(0)
                    val maxY = (tileY + 1).coerceAtMost(Tile.getMaxTileNumber(zoom))
                    val ul = Tile(minX, minY, zoom, 256)
                    val lr = Tile(maxX, maxY, zoom, 256)
                    val data = reader.readPoiData(ul, lr)
                    val out = ArrayList<OsmHazardPoint>(data.pois.size / 4 + 8)
                    for (poi in data.pois) {
                        var isCrossing = false
                        var stopLabel: String? = null
                        var isSpeedBump = false
                        for (tag in poi.tags) {
                            when (tag.key) {
                                "highway" -> when (tag.value) {
                                    "crossing" -> isCrossing = true
                                    "stop" -> stopLabel = "Alto adelante"
                                    "give_way" -> stopLabel = "Ceda el paso adelante"
                                }
                                "crossing" -> if (tag.value != "no") {
                                    isCrossing = true
                                }
                                "traffic_calming" -> if (tag.value != "no" && tag.value != "none") {
                                    isSpeedBump = true
                                }
                            }
                        }
                        when {
                            isSpeedBump -> out.add(
                                OsmHazardPoint(OsmAlertType.SPEED_BUMP, poi.position.latitude, poi.position.longitude)
                            )
                            stopLabel != null -> out.add(
                                OsmHazardPoint(OsmAlertType.STOP_SIGN, poi.position.latitude, poi.position.longitude, stopLabel)
                            )
                            isCrossing -> out.add(
                                OsmHazardPoint(OsmAlertType.PEDESTRIAN_CROSSING, poi.position.latitude, poi.position.longitude)
                            )
                        }
                    }
                    out.toList()
                }.getOrDefault(emptyList())

                hazardTileCache[cacheKey] = hazards
                hazards
            }
        }

    internal fun getHopperForTesting(): GraphHopper? = hopper

    suspend fun calculateAlternativeRoutes(
        startLat: Double,
        startLon: Double,
        endLat: Double,
        endLon: Double,
        profile: RouteProfile,
        originBearingDegrees: Float? = null,
        blockedZones: List<RouteBlockZone> = emptyList()
    ): Result<List<OfflineRouteResult>> = withContext(Dispatchers.IO) {
        val gh = hopper ?: return@withContext Result.failure(
            IllegalStateException("El motor de rutas todavía se está cargando.")
        )

        runCatching {
            val directMeters = OfflineLocationTracker.haversineMeters(startLat, startLon, endLat, endLon)
            if (directMeters <= SAME_DESTINATION_RADIUS_METERS) {
                return@runCatching listOf(
                    buildDirectArrivalRoute(startLat, startLon, endLat, endLon, profile, directMeters)
                )
            }

            val normalizedBearing = originBearingDegrees
                ?.takeIf { it.isFinite() && it >= 0f }
                ?.let { ((it % 360f) + 360f) % 360f }
            val safeBlocks = filterSafeBlockZones(startLat, startLon, endLat, endLon, blockedZones)

            var altPaths: List<ResponsePath> = emptyList()
            if (profile.isMotorized && normalizedBearing == null) {
                val altRsp = runCatching {
                    val req = GHRequest(startLat, startLon, endLat, endLon)
                        .setProfile(profile.ghName)
                        .setLocale(Locale.forLanguageTag("es"))
                        .setSnapPreventions(listOf("ferry", "ford"))
                        .putHint(Parameters.CH.DISABLE, true)
                        .setAlgorithm(Parameters.Algorithms.ALT_ROUTE)
                        .putHint(Parameters.Algorithms.AltRoute.MAX_PATHS, 3)
                        .putHint(Parameters.Algorithms.AltRoute.MAX_WEIGHT, 1.32)
                        .putHint(Parameters.Algorithms.AltRoute.MAX_SHARE, 0.65)
                    if (safeBlocks.isNotEmpty()) {
                        req.putHint(Parameters.Routing.BLOCK_AREA, formatBlockAreaHint(safeBlocks))
                    }
                    gh.route(req)
                }.getOrNull()
                if (altRsp != null && !altRsp.hasErrors() && altRsp.all.isNotEmpty()) {
                    altPaths = altRsp.all
                }
            }

            if (altPaths.isEmpty()) {
                val bestRsp = querySingleBestResponse(
                    gh = gh,
                    startLat = startLat,
                    startLon = startLon,
                    endLat = endLat,
                    endLon = endLon,
                    profile = profile,
                    normalizedBearing = normalizedBearing,
                    safeBlocks = safeBlocks
                )
                altPaths = listOf(bestRsp.best)
            }

            val bestDistance = altPaths.first().distance
            if (directMeters <= BLOCK_LOOP_DIRECT_THRESHOLD_METERS &&
                bestDistance > maxOf(BLOCK_LOOP_ROUTE_THRESHOLD_METERS, directMeters * 5.0)
            ) {
                return@runCatching listOf(
                    buildDirectArrivalRoute(startLat, startLon, endLat, endLon, profile, directMeters)
                )
            }

            val converted = altPaths.map { path ->
                convertResponsePathToRoute(
                    best = path,
                    startLat = startLat,
                    startLon = startLon,
                    endLat = endLat,
                    endLon = endLon,
                    profile = profile
                )
            }

            val bestRoute = converted.first()
            val maxAllowedTimeMs = (bestRoute.totalTimeMillis * 1.35).toLong().coerceAtLeast(bestRoute.totalTimeMillis + 180_000L)
            val distinct = ArrayList<OfflineRouteResult>(3)
            for ((idx, candidate) in converted.withIndex()) {
                if (idx > 0 && candidate.totalTimeMillis > maxAllowedTimeMs) continue
                val isDuplicate = distinct.any { kept ->
                    abs(kept.totalDistanceMeters - candidate.totalDistanceMeters) < 150.0 &&
                        abs(kept.totalTimeMillis - candidate.totalTimeMillis) < 20_000L
                }
                if (!isDuplicate) {
                    distinct.add(candidate)
                }
                if (distinct.size >= 3) break
            }
            if (distinct.isEmpty()) listOf(bestRoute) else distinct
        }
    }

    suspend fun calculateRouteViaWaypoints(
        waypoints: List<LatLong>,
        profile: RouteProfile,
        expectedDistanceMeters: Double? = null
    ): Result<OfflineRouteResult> = withContext(Dispatchers.IO) {
        val gh = hopper ?: return@withContext Result.failure(
            IllegalStateException("El motor de rutas todavía se está cargando.")
        )
        if (waypoints.size < 2) {
            return@withContext Result.failure(IllegalArgumentException("Se requieren al menos 2 puntos."))
        }
        runCatching {
            val ghPoints = waypoints.map { GHPoint(it.latitude, it.longitude) }
            val req = GHRequest(ghPoints)
                .setProfile(profile.ghName)
                .setLocale(Locale.forLanguageTag("es"))
                .setSnapPreventions(listOf("ferry", "ford"))
                .putHint(Parameters.CH.DISABLE, true)
                .setAlgorithm(Parameters.Algorithms.ASTAR_BI)
            val rsp = gh.route(req)
            if (rsp.hasErrors() || rsp.all.isEmpty()) {
                val errMsg = rsp.errors.firstOrNull()?.message ?: "No se pudo ajustar la ruta."
                throw IllegalStateException(errMsg)
            }
            val best = rsp.best
            if (expectedDistanceMeters != null && expectedDistanceMeters > 0.0) {
                val maxAllowed = expectedDistanceMeters * 1.35 + 150.0
                if (best.distance > maxAllowed) {
                    throw IllegalStateException("La ruta ajustada se desvía demasiado del trayecto real.")
                }
            }
            convertResponsePathToRoute(
                best = best,
                startLat = waypoints.first().latitude,
                startLon = waypoints.first().longitude,
                endLat = waypoints.last().latitude,
                endLon = waypoints.last().longitude,
                profile = profile
            )
        }
    }

    suspend fun calculateRoute(
        startLat: Double,
        startLon: Double,
        endLat: Double,
        endLon: Double,
        profile: RouteProfile,
        originBearingDegrees: Float? = null,
        blockedZones: List<RouteBlockZone> = emptyList()
    ): Result<OfflineRouteResult> = withContext(Dispatchers.IO) {
        val gh = hopper ?: return@withContext Result.failure(
            IllegalStateException("El motor de rutas todavía se está cargando.")
        )

        runCatching {
            val directMeters = OfflineLocationTracker.haversineMeters(startLat, startLon, endLat, endLon)
            if (directMeters <= SAME_DESTINATION_RADIUS_METERS) {
                return@runCatching buildDirectArrivalRoute(
                    startLat, startLon, endLat, endLon, profile, directMeters
                )
            }

            val normalizedBearing = originBearingDegrees
                ?.takeIf { it.isFinite() && it >= 0f }
                ?.let { ((it % 360f) + 360f) % 360f }
            val safeBlocks = filterSafeBlockZones(startLat, startLon, endLat, endLon, blockedZones)

            val rsp = querySingleBestResponse(
                gh = gh,
                startLat = startLat,
                startLon = startLon,
                endLat = endLat,
                endLon = endLon,
                profile = profile,
                normalizedBearing = normalizedBearing,
                safeBlocks = safeBlocks
            )
            if (directMeters <= BLOCK_LOOP_DIRECT_THRESHOLD_METERS &&
                rsp.best.distance > maxOf(BLOCK_LOOP_ROUTE_THRESHOLD_METERS, directMeters * 5.0)
            ) {
                return@runCatching buildDirectArrivalRoute(
                    startLat, startLon, endLat, endLon, profile, directMeters
                )
            }
            convertResponsePathToRoute(
                best = rsp.best,
                startLat = startLat,
                startLon = startLon,
                endLat = endLat,
                endLon = endLon,
                profile = profile
            )
        }
    }

    private fun querySingleBestResponse(
        gh: GraphHopper,
        startLat: Double,
        startLon: Double,
        endLat: Double,
        endLon: Double,
        profile: RouteProfile,
        normalizedBearing: Float?,
        safeBlocks: List<RouteBlockZone>
    ): com.graphhopper.GHResponse {
        var rsp = executeRouteQuery(
            gh = gh,
            startLat = startLat,
            startLon = startLon,
            endLat = endLat,
            endLon = endLon,
            profile = profile,
            bearingDeg = normalizedBearing,
            blocks = safeBlocks
        )
        if (rsp.hasErrors() && safeBlocks.isNotEmpty()) {
            rsp = executeRouteQuery(
                gh = gh,
                startLat = startLat,
                startLon = startLon,
                endLat = endLat,
                endLon = endLon,
                profile = profile,
                bearingDeg = normalizedBearing,
                blocks = emptyList()
            )
        }
        if (rsp.hasErrors() && normalizedBearing != null) {
            rsp = executeRouteQuery(
                gh = gh,
                startLat = startLat,
                startLon = startLon,
                endLat = endLat,
                endLon = endLon,
                profile = profile,
                bearingDeg = null,
                blocks = emptyList()
            )
        }
        if (rsp.hasErrors()) {
            val errMsg = rsp.errors.firstOrNull()?.message ?: "No se encontró ruta entre estos puntos."
            throw IllegalStateException(
                "No se encontró ruta transitable cerca de alguno de los puntos ($errMsg)."
            )
        }
        return rsp
    }

    private fun convertResponsePathToRoute(
        best: ResponsePath,
        startLat: Double,
        startLon: Double,
        endLat: Double,
        endLon: Double,
        profile: RouteProfile
    ): OfflineRouteResult {
        val pointList = best.points
        val routePoints = ArrayList<LatLong>(pointList.size())
        for (i in 0 until pointList.size()) {
            routePoints.add(LatLong(pointList.getLat(i), pointList.getLon(i)))
        }

        // Check if destination pin is off-road (e.g. inside a farm/rural terrain)
        val lastRouted = routePoints.lastOrNull() ?: LatLong(endLat, endLon)
        val tailMeters = OfflineLocationTracker.haversineMeters(
            lastRouted.latitude,
            lastRouted.longitude,
            endLat,
            endLon
        )
        val offRoadTail = if (tailMeters > 25.0) {
            listOf(lastRouted, LatLong(endLat, endLon))
        } else {
            emptyList()
        }

        val timeScale = if (profile == RouteProfile.MOTO) MOTO_CITY_TIME_FACTOR else 1.0
        val steps = best.instructions.mapIndexed { idx, instr ->
            val pLat = if (instr.points.size() > 0) instr.points.getLat(0) else endLat
            val pLon = if (instr.points.size() > 0) instr.points.getLon(0) else endLon
            RouteStep(
                index = idx,
                sign = instr.sign,
                instructionText = formatSpanishInstruction(instr),
                streetName = instr.name.orEmpty(),
                distanceMeters = instr.distance,
                timeMillis = (instr.time * timeScale).toLong(),
                lat = pLat,
                lon = pLon
            )
        }

        val levelSpans = extractRouteLevelSpans(best, routePoints.size)

        return OfflineRouteResult(
            profile = profile,
            origin = LatLong(startLat, startLon),
            destination = LatLong(endLat, endLon),
            routePoints = routePoints,
            offRoadTailPoints = offRoadTail,
            offRoadTailMeters = if (tailMeters > 25.0) tailMeters else 0.0,
            totalDistanceMeters = best.distance + if (tailMeters > 25.0) tailMeters else 0.0,
            totalTimeMillis = (best.time * timeScale).toLong(),
            steps = steps,
            corridorSummary = buildCorridorSummary(steps),
            levelSpans = levelSpans
        )
    }

    private fun extractRouteLevelSpans(best: ResponsePath, pointCount: Int): List<RouteLevelSpan> {
        if (pointCount < 2) return emptyList()
        val details = runCatching { best.pathDetails[RoadEnvironment.KEY] }.getOrNull() ?: return emptyList()
        if (details.isEmpty()) return emptyList()
        val maxIdx = pointCount - 1
        val raw = ArrayList<RouteLevelSpan>()
        for (detail in details) {
            val env = detail.value?.toString()?.trim()?.lowercase(Locale.ROOT) ?: continue
            val level = when (env) {
                "bridge" -> RouteRoadLevel.BRIDGE
                "tunnel" -> RouteRoadLevel.TUNNEL
                else -> continue
            }
            val from = detail.first.coerceIn(0, maxIdx)
            val to = detail.last.coerceIn(0, maxIdx)
            if (to <= from) continue
            val prev = raw.lastOrNull()
            if (prev != null && prev.level == level && from <= prev.toPointIndex) {
                raw[raw.lastIndex] = prev.copy(toPointIndex = maxOf(prev.toPointIndex, to))
            } else {
                raw.add(RouteLevelSpan(fromPointIndex = from, toPointIndex = to, level = level))
            }
        }
        return raw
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

    private fun buildDirectArrivalRoute(
        startLat: Double,
        startLon: Double,
        endLat: Double,
        endLon: Double,
        profile: RouteProfile,
        directMeters: Double
    ): OfflineRouteResult {
        val roundedMeters = kotlin.math.round(directMeters).toInt().coerceAtLeast(0)
        val origin = LatLong(startLat, startLon)
        val destination = LatLong(endLat, endLon)
        return OfflineRouteResult(
            profile = profile,
            origin = origin,
            destination = destination,
            routePoints = listOf(origin, destination),
            offRoadTailPoints = emptyList(),
            offRoadTailMeters = 0.0,
            totalDistanceMeters = directMeters,
            totalTimeMillis = 0L,
            steps = listOf(
                RouteStep(
                    index = 0,
                    sign = Instruction.FINISH,
                    instructionText = if (roundedMeters <= 12) {
                        "Ya estás en tu destino"
                    } else {
                        "Ya estás junto a tu destino (a $roundedMeters m)"
                    },
                    streetName = "",
                    distanceMeters = directMeters,
                    timeMillis = 0L,
                    lat = endLat,
                    lon = endLon
                )
            ),
            corridorSummary = ""
        )
    }

    suspend fun buildOfflineSearchIndex(
        onProgress: (Float, Int) -> Unit,
        onBatch: suspend (List<com.example.data.local.OfflinePlaceFtsEntity>) -> Unit
    ): Int {
        return OfflinePlaceIndexer.indexFromOfflineAssets(
            context = context,
            mapFile = readyMapFile,
            hopper = hopper,
            onProgress = onProgress,
            onBatch = onBatch
        )
    }

    fun close() {
        runCatching { hopper?.close() }
        hopper = null
        runCatching { hazardMapReader?.close() }
        hazardMapReader = null
        hazardTileCache.clear()
    }

    private fun formatSpanishInstruction(instr: Instruction): String {
        val street = instr.name?.takeIf { it.isNotBlank() }
        val onStreet = if (street != null) " por $street" else ""
        val ontoStreet = if (street != null) " hacia $street" else ""
        return when (instr.sign) {
            Instruction.CONTINUE_ON_STREET -> if (street != null) "Continúa por $street" else "Continúa recto"
            Instruction.TURN_SLIGHT_LEFT -> "Gira levemente a la izquierda$ontoStreet"
            Instruction.TURN_LEFT -> "Gira a la izquierda$ontoStreet"
            Instruction.TURN_SHARP_LEFT -> "Gira cerrado a la izquierda$ontoStreet"
            Instruction.TURN_SLIGHT_RIGHT -> "Gira levemente a la derecha$ontoStreet"
            Instruction.TURN_RIGHT -> "Gira a la derecha$ontoStreet"
            Instruction.TURN_SHARP_RIGHT -> "Gira cerrado a la derecha$ontoStreet"
            Instruction.KEEP_LEFT -> "Mantente a la izquierda$onStreet"
            Instruction.KEEP_RIGHT -> "Mantente a la derecha$onStreet"
            Instruction.USE_ROUNDABOUT -> "Entra en la rotonda$ontoStreet"
            Instruction.LEAVE_ROUNDABOUT -> "Sal de la rotonda$ontoStreet"
            Instruction.U_TURN_LEFT, Instruction.U_TURN_RIGHT, Instruction.U_TURN_UNKNOWN ->
                "Da vuelta en U$onStreet"
            Instruction.REACHED_VIA -> "Pasaste por el punto intermedio"
            Instruction.FINISH -> "Llegaste al punto más cercano al destino"
            else -> if (street != null) "Sigue$onStreet" else "Continúa por la vía"
        }
    }

    private fun downloadFileWithProgress(
        urlString: String,
        outputFile: File,
        validator: (File) -> Boolean,
        invalidMessage: String,
        onProgress: (Float) -> Unit
    ) {
        var currentUrl = urlString
        var connection: java.net.HttpURLConnection? = null
        try {
            var redirects = 0
            while (true) {
                val parsed = java.net.URI(currentUrl)
                if (!parsed.scheme.equals("https", ignoreCase = true)) {
                    throw java.io.IOException("URL de descarga insegura rechazada.")
                }
                val conn = (parsed.toURL().openConnection() as java.net.HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = 15_000
                    readTimeout = 30_000
                    setRequestProperty("User-Agent", "RutaSV-Offline-Android")
                }
                connection = conn
                conn.connect()
                val code = conn.responseCode
                if (code in 300..399 && redirects < 5) {
                    val location = conn.getHeaderField("Location")
                        ?: throw java.io.IOException("Redirección sin destino (HTTP $code).")
                    currentUrl = parsed.resolve(location).toString()
                    conn.disconnect()
                    connection = null
                    redirects++
                    continue
                }
                if (code !in 200..299) {
                    throw java.io.IOException("No se pudo descargar el mapa (HTTP $code). Verifica tu conexión e intenta de nuevo.")
                }
                val expectedLength = conn.contentLengthLong
                var total = 0L
                BufferedInputStream(conn.inputStream).use { input ->
                    FileOutputStream(outputFile).use { output ->
                        val data = ByteArray(16_384)
                        var count: Int
                        while (input.read(data).also { count = it } != -1) {
                            total += count.toLong()
                            output.write(data, 0, count)
                            if (expectedLength > 0L) {
                                onProgress((total.toFloat() / expectedLength.toFloat()).coerceIn(0f, 1f))
                            }
                        }
                        output.flush()
                    }
                }
                if (expectedLength > 0L && total != expectedLength) {
                    throw java.io.IOException("Descarga incompleta ($total de $expectedLength bytes).")
                }
                if (!validator(outputFile)) {
                    throw java.io.IOException(invalidMessage)
                }
                break
            }
        } catch (e: Exception) {
            runCatching { if (outputFile.exists()) outputFile.delete() }
            throw e
        } finally {
            runCatching { connection?.disconnect() }
        }
    }

    private fun replaceFileAtomically(source: File, target: File) {
        if (target.exists() && !target.delete()) {
            throw java.io.IOException("No se pudo reemplazar el archivo anterior: ${target.name}")
        }
        if (source.renameTo(target)) return
        // Fallback when renameTo fails across filesystems or locked handles
        try {
            source.inputStream().use { input ->
                FileOutputStream(target).use { output ->
                    input.copyTo(output, bufferSize = 65_536)
                    output.flush()
                }
            }
            if (target.length() != source.length()) {
                runCatching { target.delete() }
                throw java.io.IOException("No se pudo copiar completamente ${target.name}.")
            }
        } finally {
            runCatching { if (source.exists()) source.delete() }
        }
    }

    private fun isValidMapsforgeFile(file: File): Boolean {
        if (!file.exists() || file.length() < MIN_OFFLINE_ASSET_BYTES) return false
        val expectedHeader = "mapsforge binary OSM".toByteArray(Charsets.US_ASCII)
        return runCatching {
            file.inputStream().use { input ->
                val header = ByteArray(expectedHeader.size)
                var read = 0
                while (read < header.size) {
                    val r = input.read(header, read, header.size - read)
                    if (r == -1) return@use false
                    read += r
                }
                header.contentEquals(expectedHeader)
            }
        }.getOrDefault(false)
    }

    private fun isValidZipFile(file: File): Boolean {
        if (!file.exists() || file.length() < MIN_OFFLINE_ASSET_BYTES) return false
        return runCatching {
            file.inputStream().use { input ->
                val sig = ByteArray(4)
                val read = input.read(sig)
                read == 4 &&
                    sig[0] == 0x50.toByte() &&
                    sig[1] == 0x4B.toByte() &&
                    (sig[2] == 0x03.toByte() || sig[2] == 0x05.toByte()) &&
                    (sig[3] == 0x04.toByte() || sig[3] == 0x06.toByte())
            }
        }.getOrDefault(false)
    }

    private fun executeRouteQuery(
        gh: GraphHopper,
        startLat: Double,
        startLon: Double,
        endLat: Double,
        endLon: Double,
        profile: RouteProfile,
        bearingDeg: Float?,
        blocks: List<RouteBlockZone>
    ): com.graphhopper.GHResponse {
        val req = GHRequest(startLat, startLon, endLat, endLon)
            .setProfile(profile.ghName)
            .setLocale(Locale.forLanguageTag("es"))
            .setSnapPreventions(listOf("ferry", "ford"))
            .setPathDetails(listOf(RoadEnvironment.KEY))

        // Always use flexible ASTAR_BI for CAR so runtime fastest weighting + turn restrictions +
        // strict one-way/access rules are always applied (avoiding stale CH shortcuts).
        if (profile.isMotorized || bearingDeg != null || blocks.isNotEmpty()) {
            req.putHint(Parameters.CH.DISABLE, true)
            req.algorithm = Parameters.Algorithms.ASTAR_BI
            if (bearingDeg != null) {
                req.setHeadings(listOf(bearingDeg.toDouble(), Double.NaN))
                req.putHint(Parameters.Routing.HEADING_PENALTY, 60.0)
            }
            if (blocks.isNotEmpty()) {
                req.putHint(Parameters.Routing.BLOCK_AREA, formatBlockAreaHint(blocks))
            }
        }
        return gh.route(req)
    }

    companion object {
        const val MOTO_CITY_TIME_FACTOR = 0.78
        private const val MIN_OFFLINE_ASSET_BYTES = 100_000L
        private const val QUERY_POINT_CLEARANCE_METERS = 6.0
        private const val MAX_BLOCK_ZONES_PER_REQUEST = 40
        private const val SAME_DESTINATION_RADIUS_METERS = 35.0
        private const val BLOCK_LOOP_DIRECT_THRESHOLD_METERS = 55.0
        private const val BLOCK_LOOP_ROUTE_THRESHOLD_METERS = 220.0

        /**
         * GraphHopper throws IllegalArgumentException if any block_area circle contains the origin
         * or destination coordinate. Exclude any block that overlaps start or end (+6m safety buffer).
         */
        fun filterSafeBlockZones(
            startLat: Double,
            startLon: Double,
            endLat: Double,
            endLon: Double,
            zones: List<RouteBlockZone>
        ): List<RouteBlockZone> {
            if (zones.isEmpty()) return emptyList()
            val safe = zones.filter { z ->
                val radius = z.radiusMeters.coerceIn(8.0, 45.0)
                val minClearance = radius + QUERY_POINT_CLEARANCE_METERS
                val distStart = OfflineLocationTracker.haversineMeters(startLat, startLon, z.latitude, z.longitude)
                val distEnd = OfflineLocationTracker.haversineMeters(endLat, endLon, z.latitude, z.longitude)
                distStart > minClearance && distEnd > minClearance
            }
            return if (safe.size <= MAX_BLOCK_ZONES_PER_REQUEST) {
                safe
            } else {
                safe.sortedBy { z ->
                    OfflineLocationTracker.haversineMeters(startLat, startLon, z.latitude, z.longitude)
                }.take(MAX_BLOCK_ZONES_PER_REQUEST)
            }
        }

        fun formatBlockAreaHint(zones: List<RouteBlockZone>): String =
            zones.joinToString(";") { z ->
                val radius = z.radiusMeters.coerceIn(8.0, 45.0)
                String.format(Locale.US, "%.6f,%.6f,%.1f", z.latitude, z.longitude, radius)
            }
    }
}

private class MainRoadCarWeighting(
    private val delegate: Weighting,
    private val carAccessEnc: BooleanEncodedValue?,
    private val avgSpeedEnc: DecimalEncodedValue?,
    private val roadClassEnc: EnumEncodedValue<RoadClass>?,
    private val roadEnvEnc: EnumEncodedValue<RoadEnvironment>?,
    private val surfaceEnc: EnumEncodedValue<Surface>?,
    private val smoothnessEnc: EnumEncodedValue<Smoothness>?,
    private val trackTypeEnc: EnumEncodedValue<TrackType>?,
    private val lanesEnc: IntEncodedValue?
) : Weighting {
    override fun getMinWeight(distance: Double): Double = delegate.getMinWeight(distance)

    override fun calcEdgeWeight(edgeState: EdgeIteratorState, reverse: Boolean): Double {
        if (carAccessEnc != null) {
            val allowed = if (reverse) edgeState.getReverse(carAccessEnc) else edgeState.get(carAccessEnc)
            if (!allowed) return Double.POSITIVE_INFINITY
        }
        val base = delegate.calcEdgeWeight(edgeState, reverse)
        if (base.isInfinite() || base.isNaN()) return base
        val rc = roadClassEnc?.let { edgeState.get(it) } ?: RoadClass.OTHER
        var penaltyFactor = when (rc) {
            RoadClass.MOTORWAY,
            RoadClass.TRUNK -> 1.0
            RoadClass.PRIMARY -> 1.10
            RoadClass.SECONDARY -> 1.45
            RoadClass.TERTIARY -> 2.00
            RoadClass.UNCLASSIFIED -> 3.20
            RoadClass.RESIDENTIAL -> 3.50
            RoadClass.LIVING_STREET -> 5.0
            RoadClass.SERVICE -> 9.0
            RoadClass.TRACK -> 25.0
            else -> 1.45
        }
        if (surfaceEnc != null) {
            when (edgeState.get(surfaceEnc)) {
                Surface.COBBLESTONE -> penaltyFactor *= 2.2
                Surface.COMPACTED,
                Surface.FINE_GRAVEL -> penaltyFactor *= 3.0
                Surface.UNPAVED,
                Surface.GRAVEL -> penaltyFactor *= 4.0
                Surface.GROUND,
                Surface.DIRT,
                Surface.GRASS,
                Surface.SAND,
                Surface.OTHER -> penaltyFactor *= 6.0
                else -> Unit
            }
        }
        if (smoothnessEnc != null) {
            when (edgeState.get(smoothnessEnc)) {
                Smoothness.BAD -> penaltyFactor *= 2.0
                Smoothness.VERY_BAD -> penaltyFactor *= 3.5
                Smoothness.HORRIBLE,
                Smoothness.VERY_HORRIBLE,
                Smoothness.IMPASSABLE -> penaltyFactor *= 7.0
                else -> Unit
            }
        }
        if (trackTypeEnc != null) {
            when (edgeState.get(trackTypeEnc)) {
                TrackType.GRADE1 -> penaltyFactor *= 1.5
                TrackType.GRADE2 -> penaltyFactor *= 3.0
                TrackType.GRADE3 -> penaltyFactor *= 5.0
                TrackType.GRADE4,
                TrackType.GRADE5 -> penaltyFactor *= 10.0
                else -> Unit
            }
        }
        if (lanesEnc != null) {
            val lanes = edgeState.get(lanesEnc)
            if (lanes == 1 && rc != RoadClass.MOTORWAY && rc != RoadClass.TRUNK) {
                penaltyFactor *= 1.45
            } else if (lanes == 0 && (rc == RoadClass.SECONDARY || rc == RoadClass.TERTIARY || rc == RoadClass.UNCLASSIFIED)) {
                penaltyFactor *= 1.15
            }
        }
        if (avgSpeedEnc != null && (rc == RoadClass.SECONDARY || rc == RoadClass.TERTIARY || rc == RoadClass.UNCLASSIFIED)) {
            val spd = if (reverse) edgeState.getReverse(avgSpeedEnc) else edgeState.get(avgSpeedEnc)
            if (spd > 0.0 && spd <= 30.0) {
                penaltyFactor *= 1.25
            }
        }
        if (roadEnvEnc != null) {
            when (edgeState.get(roadEnvEnc)) {
                RoadEnvironment.FERRY -> penaltyFactor = maxOf(penaltyFactor, 30.0)
                RoadEnvironment.FORD -> penaltyFactor = maxOf(penaltyFactor, 8.0)
                else -> Unit
            }
        }
        return base * penaltyFactor
    }

    override fun calcEdgeMillis(edgeState: EdgeIteratorState, reverse: Boolean): Long =
        delegate.calcEdgeMillis(edgeState, reverse)

    override fun calcTurnWeight(inEdge: Int, viaNode: Int, outEdge: Int): Double =
        delegate.calcTurnWeight(inEdge, viaNode, outEdge)

    override fun calcTurnMillis(inEdge: Int, viaNode: Int, outEdge: Int): Long =
        delegate.calcTurnMillis(inEdge, viaNode, outEdge)

    override fun hasTurnCosts(): Boolean = delegate.hasTurnCosts()

    override fun getFlagEncoder(): FlagEncoder = delegate.flagEncoder

    override fun getName(): String = delegate.name
}
