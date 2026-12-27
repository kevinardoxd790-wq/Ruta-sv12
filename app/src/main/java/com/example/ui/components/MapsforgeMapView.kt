package com.example.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.BitmapDrawable
import android.os.SystemClock
import android.view.MotionEvent
import android.view.ViewConfiguration
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.ElSalvadorPlaces
import com.example.data.local.SavedPlaceEntity
import com.example.location.OfflineLocationTracker
import com.example.map.OfflineRouteResult
import com.example.map.RouteRoadLevel
import com.example.ui.CursorDisplayPosition
import com.example.ui.MapFocusTarget
import com.example.ui.RouteOverviewBounds
import com.example.ui.SelectedPoint
import com.example.util.LeveledRouteSegment
import com.example.util.RouteGeometry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.mapsforge.core.graphics.Cap
import org.mapsforge.core.graphics.Join
import org.mapsforge.core.graphics.Style
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.LatLong
import org.mapsforge.core.model.Point
import org.mapsforge.core.model.Rotation
import org.mapsforge.core.util.MercatorProjection
import org.mapsforge.core.util.Parameters
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.android.rendertheme.AssetsRenderTheme
import org.mapsforge.map.android.util.AndroidUtil
import org.mapsforge.map.android.view.MapView
import org.mapsforge.map.layer.Layer
import org.mapsforge.map.layer.cache.InMemoryTileCache
import org.mapsforge.map.layer.cache.TileCache
import org.mapsforge.map.layer.overlay.Circle
import org.mapsforge.map.layer.overlay.Marker
import org.mapsforge.map.layer.overlay.Polyline
import org.mapsforge.map.layer.renderer.TileRendererLayer
import org.mapsforge.map.reader.MapFile
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.util.zip.GZIPInputStream
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin

sealed interface CarMapGesture {
    data class Scroll(val distanceX: Float, val distanceY: Float) : CarMapGesture
    data class Scale(val scaleFactor: Float) : CarMapGesture
}

private data class MapLoopWakeKey(
    val cursor: CursorDisplayPosition?,
    val route: OfflineRouteResult?,
    val isFollowing: Boolean,
    val isNavigating: Boolean,
    val userRotation: Float,
    val pendingResetNorth: Boolean,
    val wakeTick: Int
)

@SuppressLint("ClickableViewAccessibility", "UnusedBoxWithConstraintsScope")
@Composable
fun MapsforgeMapView(
    mapFile: File,
    isNightMode: Boolean,
    is3dPerspective: Boolean,
    cursorPosition: CursorDisplayPosition?,
    isFollowingGps: Boolean,
    isNavigating: Boolean,
    manualOrigin: SelectedPoint?,
    destination: SelectedPoint?,
    routeResult: OfflineRouteResult?,
    alternativeRoutes: List<OfflineRouteResult> = emptyList(),
    selectedRouteIndex: Int = 0,
    activeStepIndex: Int = 0,
    savedPlaces: List<SavedPlaceEntity>,
    focusTarget: MapFocusTarget?,
    zoomCommandNonce: Int,
    zoomDelta: Int,
    rotateCommandNonce: Int = 0,
    rotateDeltaDegrees: Float = 0f,
    resetNorthNonce: Int = 0,
    isCrosshairMode: Boolean = false,
    intermediateStops: List<SelectedPoint> = emptyList(),
    tileCacheName: String = "sv_tile_cache",
    externalMapGestures: Flow<CarMapGesture>? = null,
    onLongPressCoordinate: (Double, Double) -> Unit,
    onMapCenterChanged: (Double, Double) -> Unit,
    onUserPanMap: () -> Unit,
    onMapRotationChanged: (Float) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val latestLongPress by rememberUpdatedState(onLongPressCoordinate)
    val latestCenterChanged by rememberUpdatedState(onMapCenterChanged)
    val latestUserPan by rememberUpdatedState(onUserPanMap)
    val latestCrosshair by rememberUpdatedState(isCrosshairMode)
    val latestRotationChanged by rememberUpdatedState(onMapRotationChanged)

    var mapViewRef by remember { mutableStateOf<MapView?>(null) }
    var tileRendererRef by remember { mutableStateOf<TileRendererLayer?>(null) }
    var tileCacheRef by remember { mutableStateOf<TileCache?>(null) }
    var overlayHolderRef by remember { mutableStateOf<MapOverlayHolder?>(null) }
    var appliedNightMode by remember { mutableStateOf<Boolean?>(null) }
    var mapViewSize by remember { mutableStateOf(IntSize.Zero) }
    var userRotationOffset by remember { mutableFloatStateOf(0f) }
    var pendingResetNorth by remember { mutableStateOf(false) }
    var wakeTick by remember { mutableIntStateOf(0) }

    val animState = remember { AnimDriveState() }

    // Calibrated Waze first-person 3D perspective (smooth, no white gaps):
    val targetTilt = if (is3dPerspective) 22f else 0f
    val targetScaleX = if (is3dPerspective) 1.35f else 1.0f
    val targetScaleY = if (is3dPerspective) 1.45f else 1.0f

    val animatedTilt by animateFloatAsState(
        targetValue = targetTilt,
        animationSpec = tween(durationMillis = 600),
        label = "map_tilt_3d"
    )
    val animatedScaleX by animateFloatAsState(
        targetValue = targetScaleX,
        animationSpec = tween(durationMillis = 600),
        label = "map_scale_x"
    )
    val animatedScaleY by animateFloatAsState(
        targetValue = targetScaleY,
        animationSpec = tween(durationMillis = 600),
        label = "map_scale_y"
    )

    val lightRenderTheme = remember(context) {
        AssetsRenderTheme(context.assets, "", "themes/waze_light_theme.xml")
    }
    val nightRenderTheme = remember(context) {
        AssetsRenderTheme(context.assets, "", "themes/waze_night_theme.xml")
    }

    val markerBitmaps = remember(context) {
        MarkerBitmaps(
            destination = createCheckeredDestinationPinBitmap(context),
            origin = createPinBitmap(context, 0xFF0099FF.toInt(), 0xFFFFFFFF.toInt()),
            saved = createBookmarkPinBitmap(context),
            savedHome = createHousePinBitmap(context),
            savedWork = createBriefcasePinBitmap(context),
            vehicle = createWazeStraightArrowBitmap(context),
            trafficSignal = createTrafficSignalBitmap(context)
        )
    }

    LaunchedEffect(context, overlayHolderRef, mapViewRef) {
        val holder = overlayHolderRef ?: return@LaunchedEffect
        val mv = mapViewRef ?: return@LaunchedEffect
        val coords = loadOfflineTrafficSignals(context)
        if (coords.first.isNotEmpty()) {
            holder.trafficSignalsLayer.updateSignals(coords.first, coords.second)
            mv.layerManager.redrawLayers()
        }
    }

    val cumulativeDistances = remember(routeResult) {
        routeResult?.let { RouteGeometry.computeCumulativeDistances(it.routePoints) } ?: DoubleArray(0)
    }

    val fallbackRouteBearing = remember(routeResult) {
        val pts = routeResult?.routePoints
        if (pts != null && pts.size >= 2) {
            computeBearingDegrees(pts[0].latitude, pts[0].longitude, pts[1].latitude, pts[1].longitude)
        } else null
    }

    DisposableEffect(mapFile) {
        onDispose {
            runCatching {
                mapViewRef?.destroyAll()
            }
        }
    }

    // Native minimalist Waze light/night render theme switching and route stroke palette
    LaunchedEffect(isNightMode, mapViewRef, tileRendererRef, tileCacheRef, overlayHolderRef) {
        val mv = mapViewRef ?: return@LaunchedEffect
        val tileRenderer = tileRendererRef
        val holder = overlayHolderRef
        if (tileRenderer != null && appliedNightMode != isNightMode) {
            appliedNightMode = isNightMode
            tileRenderer.setXmlRenderTheme(if (isNightMode) nightRenderTheme else lightRenderTheme)
            tileCacheRef?.purge()
        }
        if (holder != null) {
            holder.leveledRouteLayer.updatePalette(isNightMode)
            holder.altRouteOutlinePaint.color = if (isNightMode) 0xAA1E293B.toInt() else 0xAA475569.toInt()
            holder.altRoutePaint.color = if (isNightMode) 0xBB64748B.toInt() else 0xCC94A3B8.toInt()
        }
        mv.layerManager.redrawLayers()
    }

    // Explicit center/zoom or full-route overview requests
    var lastAppliedFocusNonce by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(focusTarget?.nonce, mapViewRef, mapViewSize) {
        val target = focusTarget ?: return@LaunchedEffect
        val mv = mapViewRef ?: return@LaunchedEffect
        if (lastAppliedFocusNonce == target.nonce) return@LaunchedEffect
        val bounds = target.overviewBounds
        if (bounds != null && (mapViewSize.width <= 0 || mapViewSize.height <= 0)) {
            return@LaunchedEffect
        }
        lastAppliedFocusNonce = target.nonce
        userRotationOffset = 0f
        wakeTick++
        if (bounds != null) {
            val spanLat = (bounds.maxLat - bounds.minLat).coerceAtLeast(0.001)
            val shiftedCenterLat = ((bounds.minLat + bounds.maxLat) / 2.0) - spanLat * 0.14
            val centerLon = (bounds.minLon + bounds.maxLon) / 2.0
            val overviewZoom = computeZoomForRouteBounds(
                bounds = bounds,
                viewportWidthPx = mapViewSize.width,
                viewportHeightPx = mapViewSize.height,
                tileSize = mv.model.displayModel.tileSize
            )
            mv.model.mapViewPosition.setCenter(LatLong(shiftedCenterLat, centerLon))
            mv.model.mapViewPosition.setZoomLevel(overviewZoom)
            latestCenterChanged(shiftedCenterLat, centerLon)
        } else {
            mv.model.mapViewPosition.setCenter(LatLong(target.latitude, target.longitude))
            target.zoom?.let { z ->
                mv.model.mapViewPosition.setZoomLevel(z)
            }
            latestCenterChanged(target.latitude, target.longitude)
        }
    }

    // Zoom buttons
    LaunchedEffect(zoomCommandNonce) {
        if (zoomCommandNonce == 0) return@LaunchedEffect
        val mv = mapViewRef ?: return@LaunchedEffect
        val cur = mv.model.mapViewPosition.zoomLevel.toInt()
        val next = (cur + zoomDelta).coerceIn(7, 22).toByte()
        mv.model.mapViewPosition.setZoomLevel(next)
    }

    // One-tap map rotation buttons & Waze compass reset-to-North
    LaunchedEffect(rotateCommandNonce) {
        if (rotateCommandNonce == 0) return@LaunchedEffect
        userRotationOffset = normalizeDegrees(userRotationOffset + rotateDeltaDegrees)
        wakeTick++
    }
    LaunchedEffect(resetNorthNonce) {
        if (resetNorthNonce == 0) return@LaunchedEffect
        userRotationOffset = 0f
        pendingResetNorth = true
        wakeTick++
    }

    // External map gestures (e.g. Android Auto SurfaceCallback scroll/scale)
    LaunchedEffect(externalMapGestures, mapViewRef) {
        val gestures = externalMapGestures ?: return@LaunchedEffect
        val mv = mapViewRef ?: return@LaunchedEffect
        var accumScale = 1f
        gestures.collect { event ->
            when (event) {
                is CarMapGesture.Scroll -> {
                    latestUserPan()
                    mv.model.mapViewPosition.moveCenter(
                        -event.distanceX.toDouble(),
                        -event.distanceY.toDouble()
                    )
                }
                is CarMapGesture.Scale -> {
                    accumScale *= event.scaleFactor
                    val cur = mv.model.mapViewPosition.zoomLevel.toInt()
                    if (accumScale >= 1.35f) {
                        accumScale = 1f
                        mv.model.mapViewPosition.setZoomLevel((cur + 1).coerceIn(6, 22).toByte())
                    } else if (accumScale <= 0.72f) {
                        accumScale = 1f
                        mv.model.mapViewPosition.setZoomLevel((cur - 1).coerceIn(6, 22).toByte())
                    }
                }
            }
        }
    }

    // Update static saved places markers only when savedPlaces list changes
    LaunchedEffect(mapViewRef, overlayHolderRef, savedPlaces) {
        val mv = mapViewRef ?: return@LaunchedEffect
        val holder = overlayHolderRef ?: return@LaunchedEffect
        val layers = mv.layerManager.layers

        holder.savedPlaceMarkers.forEach { layers.remove(it) }
        holder.savedPlaceMarkers.clear()

        var insertIdx = 2.coerceAtMost(layers.size())
        for (place in savedPlaces) {
            val isHome = place.category.equals("Casa", ignoreCase = true) ||
                place.name.equals("Casa", ignoreCase = true)
            val isWork = place.category.equals("Trabajo", ignoreCase = true) ||
                place.name.equals("Trabajo", ignoreCase = true)
            val iconBitmap = when {
                isHome -> markerBitmaps.savedHome
                isWork -> markerBitmaps.savedWork
                else -> markerBitmaps.saved
            }
            val marker = Marker(
                LatLong(place.latitude, place.longitude),
                iconBitmap,
                0,
                -iconBitmap.height / 2
            )
            holder.savedPlaceMarkers.add(marker)
            layers.add(insertIdx, marker)
            insertIdx++
        }
        mv.layerManager.redrawLayers()
    }

    // Update numbered intermediate stop markers
    LaunchedEffect(mapViewRef, overlayHolderRef, intermediateStops) {
        val mv = mapViewRef ?: return@LaunchedEffect
        val holder = overlayHolderRef ?: return@LaunchedEffect
        val layers = mv.layerManager.layers

        holder.intermediateStopMarkers.forEach { layers.remove(it) }
        holder.intermediateStopMarkers.clear()

        intermediateStops.forEachIndexed { idx, stop ->
            val bmp = createStopPinBitmap(context, idx + 1)
            val marker = Marker(
                LatLong(stop.latitude, stop.longitude),
                bmp,
                0,
                -bmp.height / 2
            )
            holder.intermediateStopMarkers.add(marker)
            layers.add(marker)
        }
        mv.layerManager.redrawLayers()
    }

    // Update static pins (origin, destination), alternative routes, off-road dashed tail, and active route when state changes
    LaunchedEffect(
        mapViewRef,
        overlayHolderRef,
        manualOrigin,
        destination,
        routeResult,
        alternativeRoutes,
        selectedRouteIndex,
        isNavigating,
        activeStepIndex
    ) {
        val mv = mapViewRef ?: return@LaunchedEffect
        val holder = overlayHolderRef ?: return@LaunchedEffect

        if (manualOrigin != null) {
            holder.originMarker.setLatLong(LatLong(manualOrigin.latitude, manualOrigin.longitude))
            holder.originMarker.isVisible = true
        } else {
            holder.originMarker.isVisible = false
        }

        if (destination != null) {
            holder.destinationMarker.setLatLong(LatLong(destination.latitude, destination.longitude))
            holder.destinationMarker.isVisible = true
        } else {
            holder.destinationMarker.isVisible = false
        }

        val unselectedRoutes = if (!isNavigating && alternativeRoutes.size > 1) {
            alternativeRoutes.filterIndexed { index, _ -> index != selectedRouteIndex }.take(2)
        } else {
            emptyList()
        }
        val alt1 = unselectedRoutes.getOrNull(0)
        if (alt1 != null && alt1.routePoints.size >= 2) {
            holder.altRoute1OutlinePolyline.setPoints(alt1.routePoints)
            holder.altRoute1Polyline.setPoints(alt1.routePoints)
            holder.altRoute1OutlinePolyline.isVisible = true
            holder.altRoute1Polyline.isVisible = true
        } else {
            holder.altRoute1OutlinePolyline.setPoints(emptyList())
            holder.altRoute1Polyline.setPoints(emptyList())
            holder.altRoute1OutlinePolyline.isVisible = false
            holder.altRoute1Polyline.isVisible = false
        }

        val alt2 = unselectedRoutes.getOrNull(1)
        if (alt2 != null && alt2.routePoints.size >= 2) {
            holder.altRoute2OutlinePolyline.setPoints(alt2.routePoints)
            holder.altRoute2Polyline.setPoints(alt2.routePoints)
            holder.altRoute2OutlinePolyline.isVisible = true
            holder.altRoute2Polyline.isVisible = true
        } else {
            holder.altRoute2OutlinePolyline.setPoints(emptyList())
            holder.altRoute2Polyline.setPoints(emptyList())
            holder.altRoute2OutlinePolyline.isVisible = false
            holder.altRoute2Polyline.isVisible = false
        }

        val tailPts = routeResult?.offRoadTailPoints
        if (tailPts != null && tailPts.size >= 2) {
            holder.offRoadTailPolyline.setPoints(tailPts)
            holder.offRoadTailPolyline.isVisible = true
        } else {
            holder.offRoadTailPolyline.setPoints(emptyList())
            holder.offRoadTailPolyline.isVisible = false
        }

        // If route changed and no active snapped cursor is driving trimming yet, show full route immediately
        val currentCursor = cursorPosition
        if (routeResult != null && routeResult.routePoints.size >= 2) {
            if (currentCursor == null || !currentCursor.isSnappedToRoute) {
                val fullSegments = RouteGeometry.buildRemainingLeveledSegments(
                    points = routeResult.routePoints,
                    cumulativeDistances = cumulativeDistances,
                    levelSpans = routeResult.levelSpans,
                    startDistanceMeters = 0.0
                )
                holder.leveledRouteLayer.updateSegments(fullSegments)
                holder.leveledRouteLayer.updateOverpassArrows(
                    RouteGeometry.buildUpcomingOverpassArrows(
                        route = routeResult,
                        cumulativeDistances = cumulativeDistances,
                        startDistanceMeters = 0.0
                    )
                )
                holder.leveledRouteLayer.updateManeuverArrow(
                    if (isNavigating) {
                        RouteGeometry.buildUpcomingManeuverBendArrow(
                            route = routeResult,
                            cumulativeDistances = cumulativeDistances,
                            activeStepIndex = activeStepIndex,
                            startDistanceMeters = 0.0
                        )
                    } else {
                        null
                    }
                )
            }
        } else {
            holder.leveledRouteLayer.updateSegments(emptyList())
            holder.leveledRouteLayer.updateOverpassArrows(emptyList())
            holder.leveledRouteLayer.updateManeuverArrow(null)
        }

        animState.forceRenderDirty = true
        wakeTick++
        mv.layerManager.redrawLayers()
    }

    // Feed real GPS targets into the 60 fps interpolation engine without snapping/jumping
    LaunchedEffect(cursorPosition, routeResult) {
        val pos = cursorPosition ?: return@LaunchedEffect
        val nowNanos = SystemClock.elapsedRealtimeNanos()
        val routeChanged = animState.lastRouteRef !== routeResult
        val snapped = pos.isSnappedToRoute && routeResult != null && cumulativeDistances.size >= 2

        if (animState.lastFixArrivalNanos != 0L) {
            val rawDt = (nowNanos - animState.lastFixArrivalNanos)
                .coerceIn(300_000_000L, 1_400_000_000L)
            animState.fixDurationNanos = (
                animState.fixDurationNanos * 0.55 + rawDt * 0.45
                ).toLong().coerceIn(420_000_000L, 1_250_000_000L)
        }
        animState.lastFixArrivalNanos = nowNanos

        val jumpMeters = if (animState.initialized) {
            OfflineLocationTracker.haversineMeters(
                animState.currentLat,
                animState.currentLon,
                pos.latitude,
                pos.longitude
            )
        } else {
            Double.MAX_VALUE
        }

        val shouldHardSnap = !animState.initialized || jumpMeters > 250.0

        animState.lastRouteRef = routeResult
        animState.accuracyMeters = pos.accuracyMeters
        animState.isSnapped = snapped
        animState.segmentStartNanos = nowNanos

        if (shouldHardSnap) {
            animState.initialized = true
            animState.currentLat = pos.latitude
            animState.currentLon = pos.longitude
            animState.startLat = pos.latitude
            animState.startLon = pos.longitude
            animState.targetLat = pos.latitude
            animState.targetLon = pos.longitude
            animState.currentProgressMeters = pos.distanceAlongRouteMeters
            animState.startProgressMeters = pos.distanceAlongRouteMeters
            animState.targetProgressMeters = pos.distanceAlongRouteMeters
            animState.currentBearing = pos.bearingDegrees
            animState.targetBearing = pos.bearingDegrees
            animState.forceRenderDirty = true
        } else if (snapped && routeResult != null) {
            // If a silent reroute swapped the route instance beneath a moving car,
            // project the current visual car position onto the new route so there is zero visual pop.
            if (routeChanged) {
                val reprojected = RouteGeometry.analyzePositionOnRoute(
                    animState.currentLat,
                    animState.currentLon,
                    routeResult
                )
                animState.currentProgressMeters = if (reprojected.distanceToRouteMeters <= 45.0) {
                    reprojected.distanceAlongRouteMeters
                } else {
                    pos.distanceAlongRouteMeters
                }
            }
            animState.startProgressMeters = animState.currentProgressMeters
            animState.targetProgressMeters = maxOf(
                pos.distanceAlongRouteMeters,
                animState.currentProgressMeters
            )
            animState.targetLat = pos.latitude
            animState.targetLon = pos.longitude
            animState.targetBearing = pos.bearingDegrees
        } else {
            animState.startLat = animState.currentLat
            animState.startLon = animState.currentLon
            animState.targetLat = pos.latitude
            animState.targetLon = pos.longitude
            animState.targetBearing = pos.bearingDegrees
        }
        wakeTick++
    }

    // Dedicated 60 fps Choreographer frame loop for fluid vehicle motion, smooth camera/rotation, and Waze tip trimming
    val latestCursor by rememberUpdatedState(cursorPosition)
    val latestRoute by rememberUpdatedState(routeResult)
    val latestActiveStepIndex by rememberUpdatedState(activeStepIndex)
    val latestCumulative by rememberUpdatedState(cumulativeDistances)
    val latestFollowing by rememberUpdatedState(isFollowingGps)
    val latestNavigating by rememberUpdatedState(isNavigating)
    val latestUserRotation by rememberUpdatedState(userRotationOffset)
    val latestFallbackBearing by rememberUpdatedState(fallbackRouteBearing)

    LaunchedEffect(mapViewRef, overlayHolderRef, mapViewSize) {
        val mv = mapViewRef ?: return@LaunchedEffect
        val holder = overlayHolderRef ?: return@LaunchedEffect

        var prevFrameNanos = 0L
        var lastRenderedLat = Double.NaN
        var lastRenderedLon = Double.NaN
        var lastRenderedBearing = Float.NaN
        var lastRenderedTrimDist = Double.NaN
        var lastAppliedMapRotation = Float.NaN
        var lastReportedRotation = Float.NaN
        var frozenAutoBearing = 0f
        var wasNavigating = false
        var lastCursorVisible = false

        while (isActive) {
            var keepAnimating = true
            while (isActive && keepAnimating) {
                val snapshotBeforeFrame = Triple(latestCursor, latestUserRotation, wakeTick)
                var shouldContinue = false
                withFrameNanos { frameNanos ->
                    val dtSec = if (prevFrameNanos == 0L) {
                        0.016f
                    } else {
                        ((frameNanos - prevFrameNanos) / 1_000_000_000.0).toFloat().coerceIn(0.001f, 0.05f)
                    }
                    prevFrameNanos = frameNanos

                    val pos = latestCursor
                    val route = latestRoute
                    val cumDist = latestCumulative
                    val isActiveDriveFollow = latestNavigating && latestFollowing
                    if (!latestNavigating && wasNavigating) {
                        frozenAutoBearing = 0f
                        userRotationOffset = 0f
                    }
                    if (pendingResetNorth) {
                        pendingResetNorth = false
                        if (!isActiveDriveFollow) {
                            frozenAutoBearing = 0f
                        }
                    }
                    wasNavigating = latestNavigating
                    val userRot = latestUserRotation

                    if (pos == null || !animState.initialized) {
                        if (lastCursorVisible) {
                            holder.vehicleMarker.isVisible = false
                            holder.accuracyCircle.isVisible = false
                            lastCursorVisible = false
                            mv.layerManager.redrawLayers()
                        }
                        val targetRot = normalizeDegrees(frozenAutoBearing + userRot)
                        if (mv.width > 0 && mv.height > 0 &&
                            (lastAppliedMapRotation.isNaN() || abs(shortestAngleDelta(lastAppliedMapRotation, targetRot)) > 0.08f)
                        ) {
                            lastAppliedMapRotation = targetRot
                            mv.rotate(Rotation(-targetRot, mv.width / 2f, mv.height / 2f))
                            mv.invalidate()
                        }
                        if (lastReportedRotation.isNaN() || abs(shortestAngleDelta(lastReportedRotation, targetRot)) > 0.4f) {
                            lastReportedRotation = targetRot
                            latestRotationChanged(targetRot)
                        }
                        shouldContinue = false
                        return@withFrameNanos
                    }

                    // Interpolate smoothly over the measured GPS cadence
                    val elapsedNanos = (SystemClock.elapsedRealtimeNanos() - animState.segmentStartNanos)
                        .coerceAtLeast(0L)
                    val u = (elapsedNanos.toDouble() / animState.fixDurationNanos.toDouble())
                        .coerceIn(0.0, 1.0)

                    val activeSnapped = animState.isSnapped && route != null && cumDist.size >= 2
                    if (activeSnapped && route != null) {
                        val nextProgress = animState.startProgressMeters +
                            (animState.targetProgressMeters - animState.startProgressMeters) * u
                        animState.currentProgressMeters = nextProgress

                        val sample = RouteGeometry.samplePointAtDistance(
                            points = route.routePoints,
                            cumulativeDistances = cumDist,
                            distanceMeters = nextProgress,
                            lookAheadMetersForBearing = 8.0
                        )
                        animState.currentLat = sample.latitude
                        animState.currentLon = sample.longitude
                        animState.targetBearing = sample.bearingDegrees
                    } else {
                        animState.currentLat = animState.startLat +
                            (animState.targetLat - animState.startLat) * u
                        animState.currentLon = animState.startLon +
                            (animState.targetLon - animState.startLon) * u
                    }

                    // Smooth angular damping (shortest 360-degree path)
                    val bearingAlpha = 1f - exp(-dtSec / 0.22f)
                    val bearingDelta = shortestAngleDelta(animState.currentBearing, animState.targetBearing)
                    if (abs(bearingDelta) < 0.05f) {
                        animState.currentBearing = animState.targetBearing
                    } else {
                        animState.currentBearing = normalizeDegrees(
                            animState.currentBearing + bearingDelta * bearingAlpha
                        )
                    }

                    if (isActiveDriveFollow) {
                        frozenAutoBearing = animState.currentBearing
                    } else if (!latestNavigating) {
                        frozenAutoBearing = 0f
                    }
                    val totalRotation = normalizeDegrees(frozenAutoBearing + userRot)

                    // Compute exact tip trim distance along the route so polyline vanishes right from the tip of the chevron
                    val trimDistance = if (activeSnapped && cumDist.isNotEmpty()) {
                        val totalDist = cumDist.last()
                        val zoom = mv.model.mapViewPosition.zoomLevel
                        val mapSize = MercatorProjection.getMapSize(zoom, mv.model.displayModel.tileSize)
                        val groundRes = MercatorProjection.calculateGroundResolution(animState.currentLat, mapSize)
                        val tipPx = 11.5f * density.density
                        val rawTipMeters = (tipPx * groundRes).coerceIn(1.2, 42.0)
                        val remaining = (totalDist - animState.currentProgressMeters).coerceAtLeast(0.0)
                        val effectiveTipOffset = rawTipMeters.coerceAtMost((remaining - 0.4).coerceAtLeast(0.0))
                        (animState.currentProgressMeters + effectiveTipOffset).coerceAtMost(totalDist)
                    } else {
                        -1.0
                    }

                    val posChanged = lastRenderedLat.isNaN() ||
                        abs(animState.currentLat - lastRenderedLat) > 1e-7 ||
                        abs(animState.currentLon - lastRenderedLon) > 1e-7
                    val rotChanged = lastRenderedBearing.isNaN() ||
                        abs(shortestAngleDelta(lastRenderedBearing, totalRotation)) > 0.04f
                    val trimChanged = trimDistance >= 0.0 &&
                        (lastRenderedTrimDist.isNaN() || abs(trimDistance - lastRenderedTrimDist) > 0.75)
                    val needsRedraw = animState.forceRenderDirty || !lastCursorVisible || posChanged || rotChanged || trimChanged

                    if (needsRedraw) {
                        animState.forceRenderDirty = false
                        lastRenderedLat = animState.currentLat
                        lastRenderedLon = animState.currentLon
                        lastRenderedBearing = totalRotation
                        lastRenderedTrimDist = trimDistance
                        lastCursorVisible = true

                        val carLatLong = LatLong(animState.currentLat, animState.currentLon)
                        holder.vehicleMarker.setLatLong(carLatLong)
                        holder.vehicleMarker.isVisible = true

                        holder.accuracyCircle.setLatLong(carLatLong)
                        holder.accuracyCircle.setRadius(animState.accuracyMeters.coerceIn(10f, 100f))
                        holder.accuracyCircle.isVisible = true

                        if (activeSnapped && route != null) {
                            val leveledSegments = RouteGeometry.buildRemainingLeveledSegments(
                                points = route.routePoints,
                                cumulativeDistances = cumDist,
                                levelSpans = route.levelSpans,
                                startDistanceMeters = trimDistance
                            )
                            holder.leveledRouteLayer.updateSegments(leveledSegments)
                            holder.leveledRouteLayer.updateOverpassArrows(
                                RouteGeometry.buildUpcomingOverpassArrows(
                                    route = route,
                                    cumulativeDistances = cumDist,
                                    startDistanceMeters = trimDistance
                                )
                            )
                            holder.leveledRouteLayer.updateManeuverArrow(
                                if (latestNavigating) {
                                    RouteGeometry.buildUpcomingManeuverBendArrow(
                                        route = route,
                                        cumulativeDistances = cumDist,
                                        activeStepIndex = latestActiveStepIndex,
                                        startDistanceMeters = trimDistance
                                    )
                                } else {
                                    null
                                }
                            )
                        } else if (route != null && route.routePoints.size >= 2) {
                            val fullSegments = RouteGeometry.buildRemainingLeveledSegments(
                                points = route.routePoints,
                                cumulativeDistances = cumDist,
                                levelSpans = route.levelSpans,
                                startDistanceMeters = 0.0
                            )
                            holder.leveledRouteLayer.updateSegments(fullSegments)
                            holder.leveledRouteLayer.updateOverpassArrows(
                                RouteGeometry.buildUpcomingOverpassArrows(
                                    route = route,
                                    cumulativeDistances = cumDist,
                                    startDistanceMeters = 0.0
                                )
                            )
                            holder.leveledRouteLayer.updateManeuverArrow(
                                if (latestNavigating) {
                                    RouteGeometry.buildUpcomingManeuverBendArrow(
                                        route = route,
                                        cumulativeDistances = cumDist,
                                        activeStepIndex = latestActiveStepIndex,
                                        startDistanceMeters = 0.0
                                    )
                                } else {
                                    null
                                }
                            )
                        }

                        if (isActiveDriveFollow) {
                            mv.model.mapViewPosition.setCenter(carLatLong)
                            if (mv.model.mapViewPosition.zoomLevel < 17) {
                                mv.model.mapViewPosition.setZoomLevel(17.toByte())
                            }
                        }

                        if (mv.width > 0 && mv.height > 0 &&
                            (lastAppliedMapRotation.isNaN() || abs(shortestAngleDelta(lastAppliedMapRotation, totalRotation)) > 0.08f)
                        ) {
                            lastAppliedMapRotation = totalRotation
                            mv.rotate(Rotation(-totalRotation, mv.width / 2f, mv.height / 2f))
                        }
                        if (lastReportedRotation.isNaN() || abs(shortestAngleDelta(lastReportedRotation, totalRotation)) > 0.4f) {
                            lastReportedRotation = totalRotation
                            latestRotationChanged(totalRotation)
                        }

                        mv.layerManager.redrawLayers()
                        mv.invalidate()
                    } else if (lastReportedRotation.isNaN() || abs(shortestAngleDelta(lastReportedRotation, totalRotation)) > 0.4f) {
                        lastReportedRotation = totalRotation
                        latestRotationChanged(totalRotation)
                    }

                    val remainingBearingDelta = abs(shortestAngleDelta(animState.currentBearing, animState.targetBearing))
                    shouldContinue = u < 1.0 || remainingBearingDelta >= 0.05f || animState.forceRenderDirty || pendingResetNorth
                }
                keepAnimating = shouldContinue ||
                    latestCursor !== snapshotBeforeFrame.first ||
                    latestUserRotation != snapshotBeforeFrame.second ||
                    wakeTick != snapshotBeforeFrame.third ||
                    pendingResetNorth
            }
            if (!isActive) break
            prevFrameNanos = 0L
            snapshotFlow {
                MapLoopWakeKey(
                    cursor = cursorPosition,
                    route = routeResult,
                    isFollowing = isFollowingGps,
                    isNavigating = isNavigating,
                    userRotation = userRotationOffset,
                    pendingResetNorth = pendingResetNorth,
                    wakeTick = wakeTick
                )
            }.drop(1).first()
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .background(if (isNightMode) Color(0xFF0B1220) else Color(0xFFFFFFFF))
            .clipToBounds()
    ) {
        val viewportHeightPx = with(density) { maxHeight.toPx() }
        val animatedTranslationY by animateFloatAsState(
            targetValue = if (is3dPerspective) viewportHeightPx * 0.12f else 0f,
            animationSpec = tween(durationMillis = 600),
            label = "map_translate_y_3d"
        )

        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { mapViewSize = it }
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0.5f, 0.5f)
                    translationY = animatedTranslationY
                    rotationX = animatedTilt
                    scaleX = animatedScaleX
                    scaleY = animatedScaleY
                    cameraDistance = 36f
                },
            factory = { ctx ->
                Parameters.SQUARE_FRAME_BUFFER = true
                val viewConfig = ViewConfiguration.get(ctx)
                val touchSlop = viewConfig.scaledTouchSlop
                val doubleTapSlop = viewConfig.scaledDoubleTapSlop
                val doubleTapTimeoutMs = ViewConfiguration.getDoubleTapTimeout().toLong()
                val tapTimeoutMs = ViewConfiguration.getTapTimeout().toLong() + 120L
                val densityScale = density.density

                var downX = 0f
                var downY = 0f
                var downTimeMs = 0L
                var movedBeyondSlop = false

                var lastSingleTapUpTimeMs = 0L
                var lastSingleTapX = 0f
                var lastSingleTapY = 0f
                var isOneFingerZoomCandidate = false
                var oneFingerZoomDragging = false
                var lastZoomDragY = 0f

                var twoFingerMode = TwoFingerGestureMode.UNDECIDED
                var initialPointerSpan = 0f
                var suppressRemainingAfterRotate = false

                val rotationDetector = RotationGestureDetector { delta ->
                    userRotationOffset = applyTwoFingerRotationDelta(userRotationOffset, delta)
                }

                fun cancelMapsforgeGesture(mv: MapView, source: MotionEvent) {
                    val cancelEvent = MotionEvent.obtain(source).apply {
                        action = MotionEvent.ACTION_CANCEL
                    }
                    mv.onTouchEvent(cancelEvent)
                    cancelEvent.recycle()
                }

                val mapView = MapView(ctx).apply {
                    keepScreenOn = true
                    isClickable = true
                    mapScaleBar.isVisible = false
                    setBuiltInZoomControls(false)
                    model.mapViewPosition.setZoomLevelMax(22.toByte())
                    model.mapViewPosition.setZoomLevelMin(7.toByte())
                    model.mapViewPosition.setMapViewCenterY(0.5f)
                    model.mapViewPosition.setCenter(
                        LatLong(ElSalvadorPlaces.DEFAULT_CENTER_LAT, ElSalvadorPlaces.DEFAULT_CENTER_LON)
                    )
                    model.mapViewPosition.setZoomLevel(10.toByte())

                    setOnTouchListener { view, event ->
                        val mv = view as MapView
                        when (event.actionMasked) {
                            MotionEvent.ACTION_DOWN -> {
                                suppressRemainingAfterRotate = false
                                twoFingerMode = TwoFingerGestureMode.UNDECIDED
                                downX = event.x
                                downY = event.y
                                downTimeMs = event.eventTime
                                movedBeyondSlop = false

                                val dt = event.eventTime - lastSingleTapUpTimeMs
                                val dist = hypot(
                                    (event.x - lastSingleTapX).toDouble(),
                                    (event.y - lastSingleTapY).toDouble()
                                )
                                isOneFingerZoomCandidate =
                                    lastSingleTapUpTimeMs != 0L && dt in 1L..doubleTapTimeoutMs && dist <= doubleTapSlop
                                oneFingerZoomDragging = false
                                lastZoomDragY = event.y
                                rotationDetector.onTouchEvent(event, applyRotation = false)
                                false
                            }

                            MotionEvent.ACTION_POINTER_DOWN -> {
                                isOneFingerZoomCandidate = false
                                oneFingerZoomDragging = false
                                lastSingleTapUpTimeMs = 0L
                                latestUserPan()

                                if (!suppressRemainingAfterRotate && event.pointerCount == 2) {
                                    twoFingerMode = TwoFingerGestureMode.UNDECIDED
                                    initialPointerSpan = pointerSpanPx(event)
                                    rotationDetector.onTouchEvent(event, applyRotation = false)
                                }
                                suppressRemainingAfterRotate
                            }

                            MotionEvent.ACTION_MOVE -> {
                                if (suppressRemainingAfterRotate) {
                                    return@setOnTouchListener true
                                }

                                if (event.pointerCount >= 2) {
                                    isOneFingerZoomCandidate = false
                                    oneFingerZoomDragging = false
                                    when (twoFingerMode) {
                                        TwoFingerGestureMode.UNDECIDED -> {
                                            rotationDetector.onTouchEvent(event, applyRotation = false)
                                            val currentSpan = pointerSpanPx(event)
                                            val classified = classifyTwoFingerGesture(
                                                initialSpanPx = initialPointerSpan,
                                                currentSpanPx = currentSpan,
                                                accumulatedTwistDeg = rotationDetector.accumulatedTwistDeg(),
                                                density = densityScale
                                            )
                                            when (classified) {
                                                TwoFingerGestureMode.ROTATE -> {
                                                    twoFingerMode = TwoFingerGestureMode.ROTATE
                                                    cancelMapsforgeGesture(mv, event)
                                                    rotationDetector.flushPendingRotation()
                                                    true
                                                }
                                                TwoFingerGestureMode.PINCH_ZOOM -> {
                                                    twoFingerMode = TwoFingerGestureMode.PINCH_ZOOM
                                                    rotationDetector.clearPendingRotation()
                                                    false
                                                }
                                                TwoFingerGestureMode.UNDECIDED -> false
                                            }
                                        }
                                        TwoFingerGestureMode.ROTATE -> {
                                            rotationDetector.onTouchEvent(event, applyRotation = true)
                                            true
                                        }
                                        TwoFingerGestureMode.PINCH_ZOOM -> false
                                    }
                                } else {
                                    if (!movedBeyondSlop &&
                                        (abs(event.x - downX) > touchSlop || abs(event.y - downY) > touchSlop)
                                    ) {
                                        movedBeyondSlop = true
                                        latestUserPan()
                                    }

                                    if (isOneFingerZoomCandidate) {
                                        if (!oneFingerZoomDragging && abs(event.y - downY) > touchSlop) {
                                            oneFingerZoomDragging = true
                                            lastZoomDragY = event.y
                                            latestUserPan()
                                            cancelMapsforgeGesture(mv, event)
                                        }
                                        if (oneFingerZoomDragging) {
                                            val stepPx = (42f * densityScale).coerceAtLeast(36f)
                                            while (event.y - lastZoomDragY >= stepPx) {
                                                val cur = mv.model.mapViewPosition.zoomLevel.toInt()
                                                mv.model.mapViewPosition.setZoomLevel((cur + 1).coerceIn(7, 22).toByte())
                                                lastZoomDragY += stepPx
                                            }
                                            while (lastZoomDragY - event.y >= stepPx) {
                                                val cur = mv.model.mapViewPosition.zoomLevel.toInt()
                                                mv.model.mapViewPosition.setZoomLevel((cur - 1).coerceIn(7, 22).toByte())
                                                lastZoomDragY -= stepPx
                                            }
                                            return@setOnTouchListener true
                                        }
                                    }

                                    rotationDetector.onTouchEvent(event, applyRotation = false)
                                    false
                                }
                            }

                            MotionEvent.ACTION_POINTER_UP -> {
                                val wasRotating = twoFingerMode == TwoFingerGestureMode.ROTATE
                                rotationDetector.onTouchEvent(event, applyRotation = false)
                                if (event.pointerCount <= 2) {
                                    twoFingerMode = TwoFingerGestureMode.UNDECIDED
                                    if (wasRotating) {
                                        suppressRemainingAfterRotate = true
                                    }
                                }
                                wasRotating || suppressRemainingAfterRotate
                            }

                            MotionEvent.ACTION_UP -> {
                                rotationDetector.onTouchEvent(event, applyRotation = false)
                                val handled = when {
                                    suppressRemainingAfterRotate -> true
                                    oneFingerZoomDragging -> true
                                    isOneFingerZoomCandidate && !movedBeyondSlop -> {
                                        cancelMapsforgeGesture(mv, event)
                                        val cur = mv.model.mapViewPosition.zoomLevel.toInt()
                                        mv.model.mapViewPosition.setZoomLevel((cur + 1).coerceIn(7, 22).toByte())
                                        lastSingleTapUpTimeMs = 0L
                                        true
                                    }
                                    twoFingerMode == TwoFingerGestureMode.ROTATE -> true
                                    else -> {
                                        if (!movedBeyondSlop &&
                                            (event.eventTime - downTimeMs) <= tapTimeoutMs &&
                                            twoFingerMode == TwoFingerGestureMode.UNDECIDED
                                        ) {
                                            lastSingleTapUpTimeMs = event.eventTime
                                            lastSingleTapX = event.x
                                            lastSingleTapY = event.y
                                        } else {
                                            lastSingleTapUpTimeMs = 0L
                                        }
                                        false
                                    }
                                }
                                suppressRemainingAfterRotate = false
                                twoFingerMode = TwoFingerGestureMode.UNDECIDED
                                isOneFingerZoomCandidate = false
                                oneFingerZoomDragging = false
                                handled
                            }

                            MotionEvent.ACTION_CANCEL -> {
                                rotationDetector.onTouchEvent(event, applyRotation = false)
                                suppressRemainingAfterRotate = false
                                twoFingerMode = TwoFingerGestureMode.UNDECIDED
                                isOneFingerZoomCandidate = false
                                oneFingerZoomDragging = false
                                false
                            }

                            else -> false
                        }
                    }
                }

                runCatching {
                    ctx.externalCacheDir?.let { extDir ->
                        File(extDir, tileCacheName).takeIf { it.exists() }?.deleteRecursively()
                    }
                }
                val inMemoryCapacity = runCatching {
                    AndroidUtil.getMinimumCacheSize(
                        ctx,
                        mapView.model.displayModel.tileSize,
                        mapView.model.frameBufferModel.overdrawFactor * 1.5,
                        2.5f
                    )
                }.getOrDefault(48).coerceIn(48, 256)
                val tileCache = InMemoryTileCache(inMemoryCapacity)

                val mapDataStore = MapFile(mapFile)
                val tileRenderer = object : TileRendererLayer(
                    tileCache,
                    mapDataStore,
                    mapView.model.mapViewPosition,
                    false,
                    true,
                    true,
                    AndroidGraphicFactory.INSTANCE
                ) {
                    override fun onLongPress(tapLatLong: LatLong?, layerXY: Point?, tapXY: Point?): Boolean {
                        if (tapLatLong != null) {
                            latestLongPress(tapLatLong.latitude, tapLatLong.longitude)
                            return true
                        }
                        return false
                    }
                }.apply {
                    setXmlRenderTheme(if (isNightMode) nightRenderTheme else lightRenderTheme)
                    appliedNightMode = isNightMode
                }

                var lastCenterReportMs = 0L
                mapView.model.mapViewPosition.addObserver {
                    val nowMs = SystemClock.elapsedRealtime()
                    if (latestCrosshair || nowMs - lastCenterReportMs >= 250L) {
                        lastCenterReportMs = nowMs
                        val center = mapView.model.mapViewPosition.center
                        mapView.post {
                            latestCenterChanged(center.latitude, center.longitude)
                        }
                    }
                }

                // Persistent reusable overlay layers in fixed Z-order
                val altRouteOutlinePaint = AndroidGraphicFactory.INSTANCE.createPaint().apply {
                    color = if (isNightMode) 0xAA1E293B.toInt() else 0xAA475569.toInt()
                    strokeWidth = (9.0f * density.density).coerceAtLeast(16f)
                    setStyle(Style.STROKE)
                }
                val altRoutePaint = AndroidGraphicFactory.INSTANCE.createPaint().apply {
                    color = if (isNightMode) 0xBB64748B.toInt() else 0xCC94A3B8.toInt()
                    strokeWidth = (5.8f * density.density).coerceAtLeast(10f)
                    setStyle(Style.STROKE)
                }
                val tailPaint = AndroidGraphicFactory.INSTANCE.createPaint().apply {
                    color = 0xFFF59E0B.toInt()
                    strokeWidth = 9f
                    setStyle(Style.STROKE)
                    setDashPathEffect(floatArrayOf(18f, 14f))
                }
                val accuracyFillPaint = AndroidGraphicFactory.INSTANCE.createPaint().apply {
                    color = 0x220099FF
                    setStyle(Style.FILL)
                }
                val accuracyStrokePaint = AndroidGraphicFactory.INSTANCE.createPaint().apply {
                    color = 0x660099FF.toInt()
                    strokeWidth = 2.5f
                    setStyle(Style.STROKE)
                }

                val altRoute1OutlinePolyline = Polyline(altRouteOutlinePaint, AndroidGraphicFactory.INSTANCE).apply {
                    isVisible = false
                }
                val altRoute1Polyline = Polyline(altRoutePaint, AndroidGraphicFactory.INSTANCE).apply {
                    isVisible = false
                }
                val altRoute2OutlinePolyline = Polyline(altRouteOutlinePaint, AndroidGraphicFactory.INSTANCE).apply {
                    isVisible = false
                }
                val altRoute2Polyline = Polyline(altRoutePaint, AndroidGraphicFactory.INSTANCE).apply {
                    isVisible = false
                }
                val leveledRouteLayer = LeveledRouteLayer(density.density, isNightMode)
                val offRoadTailPolyline = Polyline(tailPaint, AndroidGraphicFactory.INSTANCE).apply {
                    isVisible = false
                }
                val accuracyCircle = Circle(
                    LatLong(0.0, 0.0),
                    10f,
                    accuracyFillPaint,
                    accuracyStrokePaint
                ).apply {
                    isVisible = false
                }
                val vehicleMarker = Marker(
                    LatLong(0.0, 0.0),
                    markerBitmaps.vehicle,
                    0,
                    0
                ).apply {
                    isVisible = false
                }
                val originMarker = Marker(
                    LatLong(0.0, 0.0),
                    markerBitmaps.origin,
                    0,
                    -markerBitmaps.origin.height / 2
                ).apply {
                    isVisible = false
                }
                val destinationMarker = Marker(
                    LatLong(0.0, 0.0),
                    markerBitmaps.destination,
                    0,
                    -markerBitmaps.destination.height / 2
                ).apply {
                    isVisible = false
                }

                val trafficSignalsLayer = TrafficSignalsLayer(markerBitmaps.trafficSignal)

                val holder = MapOverlayHolder(
                    altRouteOutlinePaint = altRouteOutlinePaint,
                    altRoutePaint = altRoutePaint,
                    leveledRouteLayer = leveledRouteLayer,
                    trafficSignalsLayer = trafficSignalsLayer,
                    altRoute1OutlinePolyline = altRoute1OutlinePolyline,
                    altRoute1Polyline = altRoute1Polyline,
                    altRoute2OutlinePolyline = altRoute2OutlinePolyline,
                    altRoute2Polyline = altRoute2Polyline,
                    offRoadTailPolyline = offRoadTailPolyline,
                    accuracyCircle = accuracyCircle,
                    vehicleMarker = vehicleMarker,
                    originMarker = originMarker,
                    destinationMarker = destinationMarker
                )

                val layers = mapView.layerManager.layers
                layers.add(tileRenderer)
                layers.add(trafficSignalsLayer)
                layers.add(altRoute1OutlinePolyline)
                layers.add(altRoute1Polyline)
                layers.add(altRoute2OutlinePolyline)
                layers.add(altRoute2Polyline)
                layers.add(leveledRouteLayer)
                layers.add(offRoadTailPolyline)
                layers.add(accuracyCircle)
                layers.add(vehicleMarker)
                layers.add(originMarker)
                layers.add(destinationMarker)

                tileCacheRef = tileCache
                tileRendererRef = tileRenderer
                overlayHolderRef = holder
                mapViewRef = mapView
                mapView
            }
        )
    }
}

private class AnimDriveState {
    var initialized: Boolean = false
    var lastRouteRef: OfflineRouteResult? = null
    var forceRenderDirty: Boolean = false

    var startProgressMeters: Double = 0.0
    var targetProgressMeters: Double = 0.0
    var currentProgressMeters: Double = 0.0

    var startLat: Double = 0.0
    var startLon: Double = 0.0
    var targetLat: Double = 0.0
    var targetLon: Double = 0.0
    var currentLat: Double = 0.0
    var currentLon: Double = 0.0

    var targetBearing: Float = 0f
    var currentBearing: Float = 0f

    var segmentStartNanos: Long = 0L
    var fixDurationNanos: Long = 850_000_000L
    var lastFixArrivalNanos: Long = 0L

    var isSnapped: Boolean = false
    var accuracyMeters: Float = 15f
}

private class MapOverlayHolder(
    val altRouteOutlinePaint: org.mapsforge.core.graphics.Paint,
    val altRoutePaint: org.mapsforge.core.graphics.Paint,
    val leveledRouteLayer: LeveledRouteLayer,
    val trafficSignalsLayer: TrafficSignalsLayer,
    val altRoute1OutlinePolyline: Polyline,
    val altRoute1Polyline: Polyline,
    val altRoute2OutlinePolyline: Polyline,
    val altRoute2Polyline: Polyline,
    val offRoadTailPolyline: Polyline,
    val accuracyCircle: Circle,
    val vehicleMarker: Marker,
    val originMarker: Marker,
    val destinationMarker: Marker,
    val savedPlaceMarkers: MutableList<Marker> = mutableListOf(),
    val intermediateStopMarkers: MutableList<Marker> = mutableListOf()
)

/**
 * Draws the active route in 3 strict Z-order passes so grade-separated roads are visually unmistakable:
 * 1) TUNNEL / underpass ("por abajo"): dashed translucent line that reads beneath crossing streets.
 * 2) NORMAL road: solid crisp route with dark outline.
 * 3) BRIDGE / overpass ("por arriba"): wider elevated shadow/rail casing drawn on top of everything.
 */
private class LeveledRouteLayer(
    private val density: Float,
    initialNightMode: Boolean
) : Layer() {
    @Volatile
    private var segments: List<LeveledRouteSegment> = emptyList()
    @Volatile
    private var overpassArrows: List<com.example.util.OverpassArrowMarker> = emptyList()
    @Volatile
    private var maneuverArrow: com.example.util.RouteManeuverArrow? = null

    private val tunnelOutlinePaint = AndroidGraphicFactory.INSTANCE.createPaint().apply {
        strokeWidth = (9.5f * density).coerceAtLeast(18f)
        setStyle(Style.STROKE)
        setStrokeCap(Cap.BUTT)
        setStrokeJoin(Join.ROUND)
        setDashPathEffect(floatArrayOf(16f * density.coerceAtLeast(1f), 11f * density.coerceAtLeast(1f)))
    }
    private val tunnelRoutePaint = AndroidGraphicFactory.INSTANCE.createPaint().apply {
        strokeWidth = (6.8f * density).coerceAtLeast(12f)
        setStyle(Style.STROKE)
        setStrokeCap(Cap.BUTT)
        setStrokeJoin(Join.ROUND)
        setDashPathEffect(floatArrayOf(16f * density.coerceAtLeast(1f), 11f * density.coerceAtLeast(1f)))
    }
    private val normalOutlinePaint = AndroidGraphicFactory.INSTANCE.createPaint().apply {
        strokeWidth = (11.5f * density).coerceAtLeast(22f)
        setStyle(Style.STROKE)
        setStrokeCap(Cap.ROUND)
        setStrokeJoin(Join.ROUND)
    }
    private val normalRoutePaint = AndroidGraphicFactory.INSTANCE.createPaint().apply {
        strokeWidth = (8.0f * density).coerceAtLeast(14f)
        setStyle(Style.STROKE)
        setStrokeCap(Cap.ROUND)
        setStrokeJoin(Join.ROUND)
    }
    private val bridgeOutlinePaint = AndroidGraphicFactory.INSTANCE.createPaint().apply {
        strokeWidth = (14.5f * density).coerceAtLeast(26f)
        setStyle(Style.STROKE)
        setStrokeCap(Cap.BUTT)
        setStrokeJoin(Join.ROUND)
    }
    private val bridgeRoutePaint = AndroidGraphicFactory.INSTANCE.createPaint().apply {
        strokeWidth = (8.6f * density).coerceAtLeast(15f)
        setStyle(Style.STROKE)
        setStrokeCap(Cap.ROUND)
        setStrokeJoin(Join.ROUND)
    }
    private val overpassBadgeShadowPaint = AndroidGraphicFactory.INSTANCE.createPaint().apply {
        color = 0x45000000
        setStyle(Style.FILL)
    }
    private val overpassBadgeFillPaint = AndroidGraphicFactory.INSTANCE.createPaint().apply {
        color = 0xFF0284C7.toInt()
        setStyle(Style.FILL)
    }
    private val overpassBadgeRingPaint = AndroidGraphicFactory.INSTANCE.createPaint().apply {
        color = 0xFFFFFFFF.toInt()
        strokeWidth = (2.2f * density).coerceAtLeast(3.5f)
        setStyle(Style.STROKE)
    }
    private val overpassArrowPaint = AndroidGraphicFactory.INSTANCE.createPaint().apply {
        color = 0xFFFFFFFF.toInt()
        setStyle(Style.FILL)
    }
    private val overpassArrowStemPaint = AndroidGraphicFactory.INSTANCE.createPaint().apply {
        color = 0xFFFFFFFF.toInt()
        strokeWidth = (3.0f * density).coerceAtLeast(4.5f)
        setStyle(Style.STROKE)
        setStrokeCap(Cap.ROUND)
    }
    private val maneuverShadowShaftPaint = AndroidGraphicFactory.INSTANCE.createPaint().apply {
        color = 0x3A000000
        strokeWidth = (8.4f * density).coerceAtLeast(13.5f)
        setStyle(Style.STROKE)
        setStrokeCap(Cap.BUTT)
        setStrokeJoin(Join.ROUND)
    }
    private val maneuverOutlineShaftPaint = AndroidGraphicFactory.INSTANCE.createPaint().apply {
        color = 0xFF0F172A.toInt()
        strokeWidth = (8.0f * density).coerceAtLeast(13.0f)
        setStyle(Style.STROKE)
        setStrokeCap(Cap.BUTT)
        setStrokeJoin(Join.ROUND)
    }
    private val maneuverCoreShaftPaint = AndroidGraphicFactory.INSTANCE.createPaint().apply {
        color = 0xFFFFFFFF.toInt()
        strokeWidth = (5.0f * density).coerceAtLeast(8.0f)
        setStyle(Style.STROKE)
        setStrokeCap(Cap.BUTT)
        setStrokeJoin(Join.ROUND)
    }
    private val maneuverOutlineHeadPaint = AndroidGraphicFactory.INSTANCE.createPaint().apply {
        color = 0xFF0F172A.toInt()
        strokeWidth = (3.2f * density).coerceAtLeast(5.0f)
        setStyle(Style.STROKE)
        setStrokeJoin(Join.ROUND)
    }
    private val maneuverCoreHeadPaint = AndroidGraphicFactory.INSTANCE.createPaint().apply {
        color = 0xFFFFFFFF.toInt()
        setStyle(Style.FILL)
    }

    init {
        updatePalette(initialNightMode)
    }

    fun updatePalette(isNightMode: Boolean) {
        if (isNightMode) {
            tunnelOutlinePaint.color = 0x7A082F49.toInt()
            tunnelRoutePaint.color = 0xA638BDF8.toInt()
            normalOutlinePaint.color = 0xFF0C4A6E.toInt()
            normalRoutePaint.color = 0xFF38BDF8.toInt()
            bridgeOutlinePaint.color = 0xFF020617.toInt()
            bridgeRoutePaint.color = 0xFF7DD3FC.toInt()
            overpassBadgeFillPaint.color = 0xFF0EA5E9.toInt()
            maneuverOutlineShaftPaint.color = 0xFF082F49.toInt()
            maneuverOutlineHeadPaint.color = 0xFF082F49.toInt()
        } else {
            tunnelOutlinePaint.color = 0x7A3B0764.toInt()
            tunnelRoutePaint.color = 0xA68B5CF6.toInt()
            normalOutlinePaint.color = 0xFF3B0764.toInt()
            normalRoutePaint.color = 0xFF7C2AE8.toInt()
            bridgeOutlinePaint.color = 0xFF1E1B4B.toInt()
            bridgeRoutePaint.color = 0xFF7C2AE8.toInt()
            overpassBadgeFillPaint.color = 0xFF0284C7.toInt()
            maneuverOutlineShaftPaint.color = 0xFF0F172A.toInt()
            maneuverOutlineHeadPaint.color = 0xFF0F172A.toInt()
        }
    }

    fun updateSegments(newSegments: List<LeveledRouteSegment>) {
        segments = newSegments
    }

    fun updateOverpassArrows(newArrows: List<com.example.util.OverpassArrowMarker>) {
        overpassArrows = newArrows
    }

    fun updateManeuverArrow(newArrow: com.example.util.RouteManeuverArrow?) {
        maneuverArrow = newArrow
    }

    override fun draw(
        boundingBox: BoundingBox,
        zoomLevel: Byte,
        canvas: org.mapsforge.core.graphics.Canvas,
        topLeftPoint: Point,
        rotation: org.mapsforge.core.model.Rotation
    ) {
        val current = segments
        if (current.isEmpty()) return
        val dm = displayModel ?: return
        val mapSize = MercatorProjection.getMapSize(zoomLevel, dm.tileSize)

        drawLevelPass(current, RouteRoadLevel.TUNNEL, tunnelOutlinePaint, tunnelRoutePaint, canvas, topLeftPoint, mapSize)
        drawLevelPass(current, RouteRoadLevel.NORMAL, normalOutlinePaint, normalRoutePaint, canvas, topLeftPoint, mapSize)
        drawLevelPass(current, RouteRoadLevel.BRIDGE, bridgeOutlinePaint, bridgeRoutePaint, canvas, topLeftPoint, mapSize)

        if (zoomLevel >= 14) {
            drawOverpassArrowBadges(overpassArrows, canvas, topLeftPoint, mapSize)
        }
        val activeBend = maneuverArrow
        if (zoomLevel >= 13 && activeBend != null && activeBend.points.size >= 2) {
            drawManeuverBendArrow(activeBend, canvas, topLeftPoint, mapSize)
        }
    }

    private fun drawManeuverBendArrow(
        arrow: com.example.util.RouteManeuverArrow,
        canvas: org.mapsforge.core.graphics.Canvas,
        topLeftPoint: Point,
        mapSize: Long
    ) {
        val pts = arrow.points
        val n = pts.size
        val xs = FloatArray(n)
        val ys = FloatArray(n)
        var totalPx = 0f
        for (i in 0 until n) {
            xs[i] = (MercatorProjection.longitudeToPixelX(pts[i].longitude, mapSize) - topLeftPoint.x).toFloat()
            ys[i] = (MercatorProjection.latitudeToPixelY(pts[i].latitude, mapSize) - topLeftPoint.y).toFloat()
            if (i > 0) {
                val dx = xs[i] - xs[i - 1]
                val dy = ys[i] - ys[i - 1]
                totalPx += kotlin.math.sqrt(dx * dx + dy * dy)
            }
        }
        if (totalPx < 18f * density) return

        val headLen = (13.5f * density).coerceIn(18f, (totalPx * 0.42f).coerceAtLeast(18f))
        val headHalfW = headLen * 0.64f
        val trimBackPx = headLen * 0.68f

        // Compute outgoing unit vector at tip using the last meaningful segment
        val tipX = xs[n - 1]
        val tipY = ys[n - 1]
        var refIdx = n - 2
        var dirDx = tipX - xs[refIdx]
        var dirDy = tipY - ys[refIdx]
        var dirLen = kotlin.math.sqrt(dirDx * dirDx + dirDy * dirDy)
        while (refIdx > 0 && dirLen < 6f * density) {
            refIdx--
            dirDx = tipX - xs[refIdx]
            dirDy = tipY - ys[refIdx]
            dirLen = kotlin.math.sqrt(dirDx * dirDx + dirDy * dirDy)
        }
        if (dirLen < 1f) return
        val ux = dirDx / dirLen
        val uy = dirDy / dirLen
        val px = -uy
        val py = ux

        // Build shaft path trimmed before arrowhead base so no round cap pokes past the triangle
        var rem = trimBackPx
        var stopIdx = n - 1
        var stopX = tipX
        var stopY = tipY
        for (i in n - 1 downTo 1) {
            val sx = xs[i] - xs[i - 1]
            val sy = ys[i] - ys[i - 1]
            val segLen = kotlin.math.sqrt(sx * sx + sy * sy)
            if (segLen >= rem && segLen > 1e-3f) {
                val frac = rem / segLen
                stopX = xs[i] - sx * frac
                stopY = ys[i] - sy * frac
                stopIdx = i
                break
            } else {
                rem -= segLen
                stopIdx = i - 1
                stopX = xs[i - 1]
                stopY = ys[i - 1]
            }
        }

        val shaftPath = AndroidGraphicFactory.INSTANCE.createPath()
        shaftPath.moveTo(xs[0], ys[0])
        for (i in 1 until stopIdx) {
            shaftPath.lineTo(xs[i], ys[i])
        }
        if (stopIdx >= 1) {
            shaftPath.lineTo(stopX, stopY)
        }

        val baseCenterX = tipX - ux * headLen
        val baseCenterY = tipY - uy * headLen
        val headPath = AndroidGraphicFactory.INSTANCE.createPath()
        headPath.moveTo(tipX, tipY)
        headPath.lineTo(baseCenterX + px * headHalfW, baseCenterY + py * headHalfW)
        headPath.lineTo(baseCenterX - px * headHalfW, baseCenterY - py * headHalfW)
        headPath.close()

        // Slight drop shadow offset in canvas space for crisp elevation over the route line
        val shadowDy = (1.6f * density).coerceAtLeast(2.0f)
        val shadowShaft = AndroidGraphicFactory.INSTANCE.createPath()
        shadowShaft.moveTo(xs[0], ys[0] + shadowDy)
        for (i in 1 until stopIdx) {
            shadowShaft.lineTo(xs[i], ys[i] + shadowDy)
        }
        if (stopIdx >= 1) {
            shadowShaft.lineTo(stopX, stopY + shadowDy)
        }

        canvas.drawPath(shadowShaft, maneuverShadowShaftPaint)
        canvas.drawPath(shaftPath, maneuverOutlineShaftPaint)
        canvas.drawPath(headPath, maneuverOutlineHeadPaint)
        canvas.drawPath(shaftPath, maneuverCoreShaftPaint)
        canvas.drawPath(headPath, maneuverCoreHeadPaint)
    }

    private fun drawOverpassArrowBadges(
        arrows: List<com.example.util.OverpassArrowMarker>,
        canvas: org.mapsforge.core.graphics.Canvas,
        topLeftPoint: Point,
        mapSize: Long
    ) {
        if (arrows.isEmpty()) return
        val radius = (13.5f * density).coerceAtLeast(20f)
        val shadowOffset = (2.0f * density).coerceAtLeast(2.5f)
        for (marker in arrows) {
            val cx = (MercatorProjection.longitudeToPixelX(marker.longitude, mapSize) - topLeftPoint.x).toInt()
            val cy = (MercatorProjection.latitudeToPixelY(marker.latitude, mapSize) - topLeftPoint.y).toInt()
            canvas.drawCircle(cx, (cy + shadowOffset).toInt(), radius.toInt(), overpassBadgeShadowPaint)
            canvas.drawCircle(cx, cy, radius.toInt(), overpassBadgeFillPaint)
            canvas.drawCircle(cx, cy, radius.toInt(), overpassBadgeRingPaint)

            // Rotate directional arrow in map coordinates (0° = North = -Y, 90° = East = +X)
            val rad = Math.toRadians(marker.bearingDegrees.toDouble())
            val cosR = kotlin.math.cos(rad).toFloat()
            val sinR = kotlin.math.sin(rad).toFloat()
            fun rotX(lx: Float, ly: Float): Float = cx + lx * cosR - ly * sinR
            fun rotY(lx: Float, ly: Float): Float = cy + lx * sinR + ly * cosR

            val stemPath = AndroidGraphicFactory.INSTANCE.createPath()
            stemPath.moveTo(rotX(0f, radius * 0.50f), rotY(0f, radius * 0.50f))
            stemPath.lineTo(rotX(0f, -radius * 0.22f), rotY(0f, -radius * 0.22f))
            canvas.drawPath(stemPath, overpassArrowStemPaint)

            val headPath = AndroidGraphicFactory.INSTANCE.createPath()
            headPath.moveTo(rotX(0f, -radius * 0.62f), rotY(0f, -radius * 0.62f))
            headPath.lineTo(rotX(radius * 0.44f, -radius * 0.04f), rotY(radius * 0.44f, -radius * 0.04f))
            headPath.lineTo(rotX(-radius * 0.44f, -radius * 0.04f), rotY(-radius * 0.44f, -radius * 0.04f))
            headPath.close()
            canvas.drawPath(headPath, overpassArrowPaint)
        }
    }

    private fun drawLevelPass(
        list: List<LeveledRouteSegment>,
        level: RouteRoadLevel,
        outlinePaint: org.mapsforge.core.graphics.Paint,
        corePaint: org.mapsforge.core.graphics.Paint,
        canvas: org.mapsforge.core.graphics.Canvas,
        topLeftPoint: Point,
        mapSize: Long
    ) {
        var hasMatch = false
        for (i in list.indices) {
            if (list[i].level == level && list[i].points.size >= 2) {
                hasMatch = true
                break
            }
        }
        if (!hasMatch) return

        val paths = ArrayList<org.mapsforge.core.graphics.Path>()
        for (i in list.indices) {
            val seg = list[i]
            if (seg.level != level || seg.points.size < 2) continue
            val path = AndroidGraphicFactory.INSTANCE.createPath()
            val first = seg.points[0]
            path.moveTo(
                (MercatorProjection.longitudeToPixelX(first.longitude, mapSize) - topLeftPoint.x).toFloat(),
                (MercatorProjection.latitudeToPixelY(first.latitude, mapSize) - topLeftPoint.y).toFloat()
            )
            for (p in 1 until seg.points.size) {
                val pt = seg.points[p]
                path.lineTo(
                    (MercatorProjection.longitudeToPixelX(pt.longitude, mapSize) - topLeftPoint.x).toFloat(),
                    (MercatorProjection.latitudeToPixelY(pt.latitude, mapSize) - topLeftPoint.y).toFloat()
                )
            }
            paths.add(path)
        }
        for (i in paths.indices) {
            canvas.drawPath(paths[i], outlinePaint)
        }
        for (i in paths.indices) {
            canvas.drawPath(paths[i], corePaint)
        }
    }
}

private class TrafficSignalsLayer(
    private val bitmap: org.mapsforge.core.graphics.Bitmap
) : Layer() {
    @Volatile
    private var lats = DoubleArray(0)

    @Volatile
    private var lons = DoubleArray(0)

    fun updateSignals(newLats: DoubleArray, newLons: DoubleArray) {
        lats = newLats
        lons = newLons
    }

    override fun draw(
        boundingBox: BoundingBox,
        zoomLevel: Byte,
        canvas: org.mapsforge.core.graphics.Canvas,
        topLeftPoint: Point,
        rotation: org.mapsforge.core.model.Rotation
    ) {
        if (zoomLevel < 14) return
        val latArr = lats
        val lonArr = lons
        if (latArr.isEmpty() || latArr.size != lonArr.size) return

        val dm = displayModel ?: return
        val mapSize = MercatorProjection.getMapSize(zoomLevel, dm.tileSize)
        val halfW = bitmap.width / 2
        val halfH = bitmap.height / 2

        val minLat = boundingBox.minLatitude
        val maxLat = boundingBox.maxLatitude
        val minLon = boundingBox.minLongitude
        val maxLon = boundingBox.maxLongitude

        for (i in latArr.indices) {
            val lat = latArr[i]
            val lon = lonArr[i]
            if (lat in minLat..maxLat && lon in minLon..maxLon) {
                val px = (MercatorProjection.longitudeToPixelX(lon, mapSize) - topLeftPoint.x).toInt() - halfW
                val py = (MercatorProjection.latitudeToPixelY(lat, mapSize) - topLeftPoint.y).toInt() - halfH
                canvas.drawBitmap(bitmap, px, py)
            }
        }
    }
}

private suspend fun loadOfflineTrafficSignals(context: Context): Pair<DoubleArray, DoubleArray> =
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

internal enum class TwoFingerGestureMode {
    UNDECIDED,
    PINCH_ZOOM,
    ROTATE
}

internal fun classifyTwoFingerGesture(
    initialSpanPx: Float,
    currentSpanPx: Float,
    accumulatedTwistDeg: Float,
    density: Float
): TwoFingerGestureMode {
    val safeDensity = density.coerceAtLeast(1f)
    val spanDeltaPx = abs(currentSpanPx - initialSpanPx)
    val twistAbs = abs(accumulatedTwistDeg)
    val spanRatio = if (initialSpanPx > 1f) spanDeltaPx / initialSpanPx else 0f

    return when {
        twistAbs >= 5.5f && spanDeltaPx < 24f * safeDensity -> TwoFingerGestureMode.ROTATE
        twistAbs >= 10f -> TwoFingerGestureMode.ROTATE
        spanDeltaPx >= 15f * safeDensity && spanRatio >= 0.11f && twistAbs < 9f -> TwoFingerGestureMode.PINCH_ZOOM
        spanDeltaPx >= 28f * safeDensity -> TwoFingerGestureMode.PINCH_ZOOM
        else -> TwoFingerGestureMode.UNDECIDED
    }
}

private fun pointerSpanPx(event: MotionEvent): Float {
    if (event.pointerCount < 2) return 0f
    return hypot(
        (event.getX(1) - event.getX(0)).toDouble(),
        (event.getY(1) - event.getY(0)).toDouble()
    ).toFloat()
}

private class RotationGestureDetector(private val onRotation: (Float) -> Unit) {
    private var pointerId1 = -1
    private var pointerId2 = -1
    private var lastAngle = 0f
    private var pendingTwist = 0f
    private var engaged = false

    fun accumulatedTwistDeg(): Float = pendingTwist

    fun flushPendingRotation() {
        engaged = true
        if (abs(pendingTwist) > 0.1f) {
            onRotation(pendingTwist)
        }
        pendingTwist = 0f
    }

    fun clearPendingRotation() {
        engaged = false
        pendingTwist = 0f
    }

    fun onTouchEvent(event: MotionEvent, applyRotation: Boolean): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pointerId1 = event.getPointerId(0)
                pendingTwist = 0f
                engaged = false
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (pointerId1 != -1) {
                    pointerId2 = event.getPointerId(event.actionIndex)
                    lastAngle = angleBetweenPointers(event, pointerId1, pointerId2)
                    pendingTwist = 0f
                    engaged = false
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (pointerId1 != -1 && pointerId2 != -1) {
                    val idx1 = event.findPointerIndex(pointerId1)
                    val idx2 = event.findPointerIndex(pointerId2)
                    if (idx1 >= 0 && idx2 >= 0) {
                        val newAngle = angleBetweenPointers(event, pointerId1, pointerId2)
                        var delta = newAngle - lastAngle
                        if (delta > 180f) delta -= 360f
                        if (delta < -180f) delta += 360f
                        lastAngle = newAngle
                        if (!applyRotation) {
                            pendingTwist += delta
                        } else if (!engaged) {
                            pendingTwist += delta
                            if (abs(pendingTwist) >= 4f) {
                                engaged = true
                                onRotation(pendingTwist)
                                pendingTwist = 0f
                            }
                        } else if (abs(delta) > 0.15f) {
                            onRotation(delta)
                        }
                    }
                }
            }
            MotionEvent.ACTION_POINTER_UP -> {
                val actionId = event.getPointerId(event.actionIndex)
                if (actionId == pointerId1) {
                    pointerId1 = pointerId2
                    pointerId2 = -1
                } else if (actionId == pointerId2) {
                    pointerId2 = -1
                }
                engaged = false
                pendingTwist = 0f
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                pointerId1 = -1
                pointerId2 = -1
                engaged = false
                pendingTwist = 0f
            }
        }
        return true
    }

    private fun angleBetweenPointers(event: MotionEvent, id1: Int, id2: Int): Float {
        val i1 = event.findPointerIndex(id1)
        val i2 = event.findPointerIndex(id2)
        if (i1 < 0 || i2 < 0) return 0f
        val x1 = event.getX(i1)
        val y1 = event.getY(i1)
        val x2 = event.getX(i2)
        val y2 = event.getY(i2)
        return Math.toDegrees(atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())).toFloat()
    }
}

internal fun computeZoomForRouteBounds(
    bounds: RouteOverviewBounds,
    viewportWidthPx: Int,
    viewportHeightPx: Int,
    tileSize: Int = 256
): Byte {
    val usableW = (viewportWidthPx * 0.76).coerceAtLeast(120.0)
    val usableH = (viewportHeightPx * 0.44).coerceAtLeast(120.0)
    var bestZoom = 8
    for (z in 17 downTo 8) {
        val mapSize = MercatorProjection.getMapSize(z.toByte(), tileSize)
        val pxW = abs(
            MercatorProjection.longitudeToPixelX(bounds.maxLon, mapSize) -
                MercatorProjection.longitudeToPixelX(bounds.minLon, mapSize)
        )
        val pxH = abs(
            MercatorProjection.latitudeToPixelY(bounds.minLat, mapSize) -
                MercatorProjection.latitudeToPixelY(bounds.maxLat, mapSize)
        )
        if (pxW <= usableW && pxH <= usableH) {
            bestZoom = z
            break
        }
    }
    return bestZoom.toByte()
}

private fun shortestAngleDelta(fromDeg: Float, toDeg: Float): Float {
    var diff = ((toDeg - fromDeg + 540f) % 360f) - 180f
    if (diff < -180f) diff += 360f
    return diff
}

internal fun applyTwoFingerRotationDelta(currentOffsetDeg: Float, deltaDeg: Float): Float {
    return normalizeDegrees(currentOffsetDeg - deltaDeg)
}

internal fun computeMapCanvasRotationDegrees(autoBearingDeg: Float, userOffsetDeg: Float): Float {
    val totalRotation = normalizeDegrees(autoBearingDeg + userOffsetDeg)
    return -totalRotation
}

private fun normalizeDegrees(deg: Float): Float {
    return ((deg % 360f) + 360f) % 360f
}

private fun computeBearingDegrees(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Float {
    val phi1 = Math.toRadians(lat1)
    val phi2 = Math.toRadians(lat2)
    val dLon = Math.toRadians(lon2 - lon1)
    val y = sin(dLon) * cos(phi2)
    val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLon)
    val deg = Math.toDegrees(atan2(y, x)).toFloat()
    return ((deg % 360f) + 360f) % 360f
}

private data class MarkerBitmaps(
    val destination: org.mapsforge.core.graphics.Bitmap,
    val origin: org.mapsforge.core.graphics.Bitmap,
    val saved: org.mapsforge.core.graphics.Bitmap,
    val savedHome: org.mapsforge.core.graphics.Bitmap,
    val savedWork: org.mapsforge.core.graphics.Bitmap,
    val vehicle: org.mapsforge.core.graphics.Bitmap,
    val trafficSignal: org.mapsforge.core.graphics.Bitmap
)

private fun createWazeStraightArrowBitmap(
    context: Context,
    accentColor: Int = 0xFF0B66FF.toInt()
): org.mapsforge.core.graphics.Bitmap {
    val density = context.resources.displayMetrics.density
    val size = (48 * density).toInt().coerceAtLeast(68)
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val c = size / 2f

    // Translucent outer aura tinted with chosen color
    val auraColor = (accentColor and 0x00FFFFFF) or 0x38000000
    val auraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = auraColor
        style = Paint.Style.FILL
    }
    canvas.drawCircle(c, c, size * 0.45f, auraPaint)

    val r = size * 0.34f
    val arrowPath = Path().apply {
        moveTo(c, c - r * 1.04f)
        lineTo(c + r * 0.90f, c + r * 0.78f)
        lineTo(c, c + r * 0.44f)
        lineTo(c - r * 0.90f, c + r * 0.78f)
        close()
    }

    // Drop shadow
    canvas.save()
    canvas.translate(0f, 3.5f * density)
    canvas.drawPath(arrowPath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x45000000
        style = Paint.Style.FILL
    })
    canvas.restore()

    // 3D beveled lower rim
    canvas.save()
    canvas.translate(0f, 2.2f * density)
    canvas.drawPath(arrowPath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = darkenColor(accentColor, 0.72f)
        style = Paint.Style.FILL
    })
    canvas.drawPath(arrowPath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFE2E8F0.toInt()
        strokeWidth = 2.6f * density
        strokeJoin = Paint.Join.ROUND
        style = Paint.Style.STROKE
    })
    canvas.restore()

    // Bright colored top chevron face + crisp white rim
    canvas.drawPath(arrowPath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accentColor
        style = Paint.Style.FILL
    })
    canvas.drawPath(arrowPath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        strokeWidth = 2.4f * density
        strokeJoin = Paint.Join.ROUND
        style = Paint.Style.STROKE
    })

    return AndroidGraphicFactory.convertToBitmap(BitmapDrawable(context.resources, bmp))
}

private fun darkenColor(argb: Int, factor: Float): Int {
    val a = (argb ushr 24) and 0xFF
    val r = (((argb ushr 16) and 0xFF) * factor).toInt().coerceIn(0, 255)
    val g = (((argb ushr 8) and 0xFF) * factor).toInt().coerceIn(0, 255)
    val b = ((argb and 0xFF) * factor).toInt().coerceIn(0, 255)
    return (a shl 24) or (r shl 16) or (g shl 8) or b
}

private fun createStopPinBitmap(
    context: Context,
    stopNumber: Int
): org.mapsforge.core.graphics.Bitmap {
    val density = context.resources.displayMetrics.density
    val w = (30 * density).toInt().coerceAtLeast(42)
    val h = (38 * density).toInt().coerceAtLeast(52)
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val cx = w / 2f
    val r = w * 0.42f
    val cy = r + 2f * density

    // Pin tail
    val tail = Path().apply {
        moveTo(cx - r * 0.55f, cy + r * 0.5f)
        lineTo(cx, h - 2f * density)
        lineTo(cx + r * 0.55f, cy + r * 0.5f)
        close()
    }
    canvas.drawPath(tail, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF59E0B.toInt() })
    canvas.drawCircle(cx, cy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF59E0B.toInt() })
    canvas.drawCircle(cx, cy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 2.2f * density
    })
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF0F172A.toInt()
        textAlign = Paint.Align.CENTER
        textSize = 13f * density
        isFakeBoldText = true
    }
    val textY = cy - (textPaint.descent() + textPaint.ascent()) / 2f
    canvas.drawText(stopNumber.toString(), cx, textY, textPaint)
    return AndroidGraphicFactory.convertToBitmap(BitmapDrawable(context.resources, bmp))
}

private fun createPinBitmap(
    context: Context,
    fillColor: Int,
    innerColor: Int
): org.mapsforge.core.graphics.Bitmap {
    val density = context.resources.displayMetrics.density
    val width = (36 * density).toInt().coerceAtLeast(48)
    val height = (46 * density).toInt().coerceAtLeast(60)
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)

    val cx = width / 2f
    val r = width * 0.36f
    val cy = r + 4f * density

    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x44000000
    }
    canvas.drawCircle(cx, height - 3f * density, r * 0.45f, shadowPaint)

    val path = Path().apply {
        addCircle(cx, cy, r, Path.Direction.CW)
        moveTo(cx - r * 0.72f, cy + r * 0.55f)
        lineTo(cx, height - 4f * density)
        lineTo(cx + r * 0.72f, cy + r * 0.55f)
        close()
    }
    val pinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = fillColor
        style = Paint.Style.FILL
    }
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        strokeWidth = 2.2f * density
        style = Paint.Style.STROKE
    }
    canvas.drawPath(path, pinPaint)
    canvas.drawCircle(cx, cy, r, borderPaint)

    val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = innerColor
    }
    canvas.drawCircle(cx, cy, r * 0.42f, dotPaint)

    return AndroidGraphicFactory.convertToBitmap(BitmapDrawable(context.resources, bmp))
}

private fun createCheckeredDestinationPinBitmap(context: Context): org.mapsforge.core.graphics.Bitmap {
    val density = context.resources.displayMetrics.density
    val width = (40 * density).toInt().coerceAtLeast(54)
    val height = (48 * density).toInt().coerceAtLeast(64)
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)

    val cx = width / 2f
    val r = width * 0.37f
    val cy = r + 3.5f * density

    // Soft ground shadow
    canvas.drawCircle(cx, height - 3.5f * density, r * 0.42f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x44000000
    })

    // White teardrop outer pin
    val tail = Path().apply {
        addCircle(cx, cy, r + 2.5f * density, Path.Direction.CW)
        moveTo(cx - r * 0.60f, cy + r * 0.66f)
        lineTo(cx, height - 4f * density)
        lineTo(cx + r * 0.60f, cy + r * 0.66f)
        close()
    }
    canvas.drawPath(tail, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        style = Paint.Style.FILL
    })
    canvas.drawPath(tail, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF142133.toInt()
        strokeWidth = 1.6f * density
        strokeJoin = Paint.Join.ROUND
        style = Paint.Style.STROKE
    })

    // Clipped checkered flag circle inside
    canvas.save()
    val clipPath = Path().apply { addCircle(cx, cy, r - 0.5f * density, Path.Direction.CW) }
    canvas.clipPath(clipPath)
    val cells = 4
    val cellSize = (r * 2f) / cells
    val startX = cx - r
    val startY = cy - r
    val darkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF142133.toInt() }
    val lightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
    for (row in 0 until cells) {
        for (col in 0 until cells) {
            canvas.drawRect(
                startX + col * cellSize,
                startY + row * cellSize,
                startX + (col + 1) * cellSize,
                startY + (row + 1) * cellSize,
                if ((row + col) % 2 == 0) darkPaint else lightPaint
            )
        }
    }
    canvas.restore()

    // Crisp rim around checkered face
    canvas.drawCircle(cx, cy, r - 0.5f * density, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF142133.toInt()
        strokeWidth = 1.6f * density
        style = Paint.Style.STROKE
    })
    return AndroidGraphicFactory.convertToBitmap(BitmapDrawable(context.resources, bmp))
}

private fun createIllustratedSavedPinBitmap(
    context: Context,
    ringColor: Int,
    drawIcon: (Canvas, Float, Float, Float, Float) -> Unit
): org.mapsforge.core.graphics.Bitmap {
    val density = context.resources.displayMetrics.density
    val width = (36 * density).toInt().coerceAtLeast(48)
    val height = (44 * density).toInt().coerceAtLeast(58)
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val cx = width / 2f
    val r = width * 0.38f
    val cy = r + 3f * density

    canvas.drawCircle(cx, height - 3f * density, r * 0.38f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x38000000
    })

    val pin = Path().apply {
        addCircle(cx, cy, r, Path.Direction.CW)
        moveTo(cx - r * 0.56f, cy + r * 0.62f)
        lineTo(cx, height - 3.5f * density)
        lineTo(cx + r * 0.56f, cy + r * 0.62f)
        close()
    }
    canvas.drawPath(pin, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() })
    canvas.drawPath(pin, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFCBD5E1.toInt()
        strokeWidth = 1.4f * density
        style = Paint.Style.STROKE
    })
    canvas.drawCircle(cx, cy, r * 0.80f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ringColor
        strokeWidth = 2.4f * density
        style = Paint.Style.STROKE
    })
    drawIcon(canvas, cx, cy, r * 0.56f, density)
    return AndroidGraphicFactory.convertToBitmap(BitmapDrawable(context.resources, bmp))
}

private fun createHousePinBitmap(context: Context): org.mapsforge.core.graphics.Bitmap =
    createIllustratedSavedPinBitmap(context, 0xFF38BDF8.toInt()) { canvas, cx, cy, s, density ->
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF142133.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 1.4f * density
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
        }
        val walls = Path().apply {
            moveTo(cx - s * 0.72f, cy + s * 0.02f)
            lineTo(cx, cy - s * 0.62f)
            lineTo(cx + s * 0.72f, cy + s * 0.02f)
            lineTo(cx + s * 0.72f, cy + s * 0.82f)
            lineTo(cx - s * 0.72f, cy + s * 0.82f)
            close()
        }
        canvas.drawPath(walls, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFEDD5.toInt() })
        canvas.drawPath(walls, ink)
        canvas.drawRect(
            cx - s * 0.22f, cy + s * 0.26f, cx + s * 0.22f, cy + s * 0.82f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFB923C.toInt() }
        )
        val roof = Path().apply {
            moveTo(cx - s * 0.96f, cy + s * 0.06f)
            lineTo(cx, cy - s * 0.78f)
            lineTo(cx + s * 0.96f, cy + s * 0.06f)
        }
        canvas.drawPath(roof, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFEF4444.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 3.0f * density
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        })
    }

private fun createBriefcasePinBitmap(context: Context): org.mapsforge.core.graphics.Bitmap =
    createIllustratedSavedPinBitmap(context, 0xFFF59E0B.toInt()) { canvas, cx, cy, s, density ->
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF142133.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 1.4f * density
        }
        canvas.drawRoundRect(
            android.graphics.RectF(cx - s * 0.36f, cy - s * 0.74f, cx + s * 0.36f, cy - s * 0.24f),
            2f * density, 2f * density, ink
        )
        val body = android.graphics.RectF(cx - s * 0.88f, cy - s * 0.36f, cx + s * 0.88f, cy + s * 0.76f)
        canvas.drawRoundRect(body, 2.5f * density, 2.5f * density, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFD97706.toInt()
        })
        canvas.drawRoundRect(
            android.graphics.RectF(cx - s * 0.88f, cy - s * 0.36f, cx + s * 0.88f, cy + s * 0.14f),
            2.5f * density, 2.5f * density, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF59E0B.toInt() }
        )
        canvas.drawRoundRect(body, 2.5f * density, 2.5f * density, ink)
        canvas.drawCircle(cx, cy + s * 0.12f, s * 0.18f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFEF08A.toInt()
        })
    }

private fun createBookmarkPinBitmap(context: Context): org.mapsforge.core.graphics.Bitmap =
    createIllustratedSavedPinBitmap(context, 0xFFFF7A1A.toInt()) { canvas, cx, cy, s, density ->
        val path = Path().apply {
            moveTo(cx - s * 0.56f, cy - s * 0.76f)
            lineTo(cx + s * 0.56f, cy - s * 0.76f)
            lineTo(cx + s * 0.56f, cy + s * 0.80f)
            lineTo(cx, cy + s * 0.38f)
            lineTo(cx - s * 0.56f, cy + s * 0.80f)
            close()
        }
        canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFF7A1A.toInt() })
        canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF142133.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 1.4f * density
            strokeJoin = Paint.Join.ROUND
        })
    }

private fun createTrafficSignalBitmap(context: Context): org.mapsforge.core.graphics.Bitmap {
    val density = context.resources.displayMetrics.density
    val width = (15 * density).toInt().coerceAtLeast(22)
    val height = (28 * density).toInt().coerceAtLeast(40)
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)

    val pad = 1.5f * density
    val corner = width * 0.45f
    val rect = android.graphics.RectF(pad, pad, width - pad, height - pad)

    // White halo + dark housing
    canvas.drawRoundRect(
        rect,
        corner,
        corner,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF1E293B.toInt()
            style = Paint.Style.FILL
        }
    )
    canvas.drawRoundRect(
        rect,
        corner,
        corner,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            strokeWidth = 1.6f * density
            style = Paint.Style.STROKE
        }
    )

    val cx = width / 2f
    val r = (width - pad * 4f) * 0.27f
    val cyTop = height * 0.24f
    val cyMid = height * 0.50f
    val cyBot = height * 0.76f

    canvas.drawCircle(cx, cyTop, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFEF4444.toInt() })
    canvas.drawCircle(cx, cyMid, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFACC15.toInt() })
    canvas.drawCircle(cx, cyBot, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF22C55E.toInt() })

    return AndroidGraphicFactory.convertToBitmap(BitmapDrawable(context.resources, bmp))
}

