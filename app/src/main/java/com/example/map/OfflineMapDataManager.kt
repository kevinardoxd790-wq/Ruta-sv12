package com.example.map

import android.content.Context
import com.example.location.OfflineLocationTracker
import com.graphhopper.GHRequest
import com.graphhopper.GraphHopper
import com.graphhopper.config.CHProfile
import com.graphhopper.config.Profile
import com.graphhopper.routing.DefaultWeightingFactory
import com.graphhopper.routing.WeightingFactory
import com.graphhopper.routing.ev.BooleanEncodedValue
import com.graphhopper.routing.ev.DecimalEncodedValue
import com.graphhopper.routing.ev.EnumEncodedValue
import com.graphhopper.routing.ev.RoadClass
import com.graphhopper.routing.ev.RoadEnvironment
import com.graphhopper.routing.util.EdgeFilter
import com.graphhopper.routing.util.EncodingManager
import com.graphhopper.routing.util.FlagEncoder
import com.graphhopper.routing.weighting.Weighting
import com.graphhopper.util.EdgeIteratorState
import com.graphhopper.util.Instruction
import com.graphhopper.util.Parameters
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
    CAR("car", "Carro / Moto"),
    FOOT("foot", "A pie")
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

data class OfflineRouteResult(
    val profile: RouteProfile,
    val origin: LatLong,
    val destination: LatLong,
    val routePoints: List<LatLong>,
    val offRoadTailPoints: List<LatLong>,
    val offRoadTailMeters: Double,
    val totalDistanceMeters: Double,
    val totalTimeMillis: Long,
    val steps: List<RouteStep>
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
                if (readyMapFile != null && hopper != null) {
                    val f = readyMapFile!!
                    return@withLock OfflineInitState.Ready(
                        mapFile = f,
                        mapSizeMb = f.length() / (1024.0 * 1024.0)
                    )
                }

                try {
                    val offlineDir = File(context.filesDir, "offline_sv")
                    offlineDir.mkdirs()

                    // 1. Copy bundled Mapsforge vector map of El Salvador (or download fallback if absent)
                    val mapFile = File(offlineDir, "el-salvador.map")
                    if (!mapFile.exists() || mapFile.length() < 100_000L) {
                        onProgress(
                            OfflineInitState.Preparing(
                                "Copiando mapa completo de El Salvador sin internet…",
                                0.12f
                            )
                        )
                        val tmpMap = File(offlineDir, "el-salvador.map.tmp")
                        val copiedAsset = runCatching {
                            context.assets.open("el-salvador.map").use { input ->
                                FileOutputStream(tmpMap).use { output ->
                                    input.copyTo(output, bufferSize = 65536)
                                }
                            }
                            true
                        }.getOrDefault(false)

                        if (!copiedAsset) {
                            downloadFileWithProgress(
                                "https://raw.githubusercontent.com/mabeldandoval/rutasv/main/app/src/main/assets/el-salvador.map",
                                tmpMap
                            ) { pct ->
                                onProgress(
                                    OfflineInitState.Preparing(
                                        "Descargando mapa (${(pct * 100).toInt()}%)...",
                                        0.10f + pct * 0.30f
                                    )
                                )
                            }
                        }
                        if (mapFile.exists()) mapFile.delete()
                        tmpMap.renameTo(mapFile)
                    }

                    // 2. Copy bundled GraphHopper routing graph for El Salvador (or download fallback)
                    val ghDir = File(offlineDir, "el-salvador-gh")
                    val markerFile = File(ghDir, ".sv_graph_ready_gh53_tc4")
                    val ghZipFile = File(offlineDir, "el-salvador-gh53.zip")
                    if (!markerFile.exists()) {
                        onProgress(
                            OfflineInitState.Preparing(
                                "Actualizando red vial y restricciones de giro sin internet…",
                                0.42f
                            )
                        )
                        if (ghZipFile.exists()) ghZipFile.delete()
                        if (!ghZipFile.exists() || ghZipFile.length() < 100_000L) {
                            val copiedGhAsset = runCatching {
                                context.assets.open("el-salvador-gh53.zip").use { input ->
                                    FileOutputStream(ghZipFile).use { output ->
                                        input.copyTo(output, bufferSize = 65536)
                                    }
                                }
                                true
                            }.getOrDefault(false)

                            if (!copiedGhAsset) {
                                downloadFileWithProgress(
                                    "https://raw.githubusercontent.com/mabeldandoval/rutasv/main/app/src/main/assets/el-salvador-gh53.zip",
                                    ghZipFile
                                ) { pct ->
                                    onProgress(
                                        OfflineInitState.Preparing(
                                            "Descargando rutas (${(pct * 100).toInt()}%)...",
                                            0.40f + pct * 0.35f
                                        )
                                    )
                                }
                            }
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
                            return WeightingFactory { profile, hints, disableTurnCosts ->
                                val base = baseFactory.createWeighting(profile, hints, disableTurnCosts)
                                if (profile.name == "car") {
                                    MainRoadCarWeighting(base, carAccessEnc, roadClassEnc, roadEnvEnc)
                                } else {
                                    base
                                }
                            }
                        }
                    }.apply {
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
            val normalizedBearing = originBearingDegrees
                ?.takeIf { it.isFinite() && it >= 0f }
                ?.let { ((it % 360f) + 360f) % 360f }
            val safeBlocks = filterSafeBlockZones(startLat, startLon, endLat, endLon, blockedZones)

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

            val best = rsp.best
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

            val steps = best.instructions.mapIndexed { idx, instr ->
                val pLat = if (instr.points.size() > 0) instr.points.getLat(0) else endLat
                val pLon = if (instr.points.size() > 0) instr.points.getLon(0) else endLon
                RouteStep(
                    index = idx,
                    sign = instr.sign,
                    instructionText = formatSpanishInstruction(instr),
                    streetName = instr.name.orEmpty(),
                    distanceMeters = instr.distance,
                    timeMillis = instr.time,
                    lat = pLat,
                    lon = pLon
                )
            }

            OfflineRouteResult(
                profile = profile,
                origin = LatLong(startLat, startLon),
                destination = LatLong(endLat, endLon),
                routePoints = routePoints,
                offRoadTailPoints = offRoadTail,
                offRoadTailMeters = if (tailMeters > 25.0) tailMeters else 0.0,
                totalDistanceMeters = best.distance + if (tailMeters > 25.0) tailMeters else 0.0,
                totalTimeMillis = best.time,
                steps = steps
            )
        }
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

    private fun downloadFileWithProgress(urlString: String, outputFile: File, onProgress: (Float) -> Unit) {
        val url = java.net.URL(urlString)
        val connection = url.openConnection() as java.net.HttpURLConnection
        connection.connectTimeout = 15000
        connection.readTimeout = 30000
        connection.connect()
        val length = connection.contentLength.toLong()
        BufferedInputStream(connection.inputStream).use { input ->
            FileOutputStream(outputFile).use { output ->
                val data = ByteArray(8192)
                var total: Long = 0
                var count: Int
                while (input.read(data).also { count = it } != -1) {
                    total += count.toLong()
                    output.write(data, 0, count)
                    if (length > 0) {
                        onProgress(total.toFloat() / length.toFloat())
                    }
                }
                output.flush()
            }
        }
        connection.disconnect()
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
            .setSnapPreventions(listOf("motorway", "trunk", "tunnel", "bridge", "ferry", "ford"))

        // Always use flexible ASTAR_BI for CAR so runtime fastest weighting + turn restrictions +
        // strict one-way/access rules are always applied (avoiding stale CH shortcuts).
        if (profile == RouteProfile.CAR || bearingDeg != null || blocks.isNotEmpty()) {
            req.putHint(Parameters.CH.DISABLE, true)
            req.algorithm = Parameters.Algorithms.ASTAR_BI
            if (bearingDeg != null) {
                req.setHeadings(listOf(bearingDeg.toDouble(), Double.NaN))
                req.putHint(Parameters.Routing.HEADING_PENALTY, 700.0)
            }
            if (blocks.isNotEmpty()) {
                req.putHint(Parameters.Routing.BLOCK_AREA, formatBlockAreaHint(blocks))
            }
        }
        return gh.route(req)
    }

    companion object {
        private const val QUERY_POINT_CLEARANCE_METERS = 6.0
        private const val MAX_BLOCK_ZONES_PER_REQUEST = 40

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
    private val roadClassEnc: EnumEncodedValue<RoadClass>?,
    private val roadEnvEnc: EnumEncodedValue<RoadEnvironment>?
) : Weighting {
    override fun getMinWeight(distance: Double): Double = delegate.getMinWeight(distance)

    override fun calcEdgeWeight(edgeState: EdgeIteratorState, reverse: Boolean): Double {
        if (carAccessEnc != null) {
            val allowed = if (reverse) edgeState.getReverse(carAccessEnc) else edgeState.get(carAccessEnc)
            if (!allowed) return Double.POSITIVE_INFINITY
        }
        val base = delegate.calcEdgeWeight(edgeState, reverse)
        if (base.isInfinite() || base.isNaN()) return base
        var penaltyFactor = 1.0
        if (roadClassEnc != null) {
            penaltyFactor = when (edgeState.get(roadClassEnc)) {
                RoadClass.MOTORWAY,
                RoadClass.TRUNK,
                RoadClass.PRIMARY,
                RoadClass.SECONDARY,
                RoadClass.TERTIARY -> 1.0
                RoadClass.UNCLASSIFIED,
                RoadClass.RESIDENTIAL -> 1.05
                RoadClass.LIVING_STREET -> 1.8
                RoadClass.SERVICE -> 5.0
                RoadClass.TRACK -> 12.0
                else -> 1.0
            }
        }
        if (roadEnvEnc != null) {
            when (edgeState.get(roadEnvEnc)) {
                RoadEnvironment.FERRY -> penaltyFactor = maxOf(penaltyFactor, 25.0)
                RoadEnvironment.FORD -> penaltyFactor = maxOf(penaltyFactor, 6.0)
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
