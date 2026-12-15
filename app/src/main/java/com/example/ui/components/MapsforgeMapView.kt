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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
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
import com.example.ui.CursorDisplayPosition
import com.example.ui.MapFocusTarget
import com.example.ui.RouteOverviewBounds
import com.example.ui.SelectedPoint
import com.example.util.RouteGeometry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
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
    activeStepIndex: Int = 0,
    savedPlaces: List<SavedPlaceEntity>,
    focusTarget: MapFocusTarget?,
    zoomCommandNonce: Int,
    zoomDelta: Int,
    isCrosshairMode: Boolean = false,
    tileCacheName: String = "sv_tile_cache",
    externalMapGestures: Flow<CarMapGesture>? = null,
    onLongPressCoordinate: (Double, Double) -> Unit,
    onMapCenterChanged: (Double, Double) -> Unit,
    onUserPanMap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val latestLongPress by rememberUpdatedState(onLongPressCoordinate)
    val latestCenterChanged by rememberUpdatedState(onMapCenterChanged)
    val latestUserPan by rememberUpdatedState(onUserPanMap)
    val latestCrosshair by rememberUpdatedState(isCrosshairMode)

    var mapViewRef by remember { mutableStateOf<MapView?>(null) }
    var tileRendererRef by remember { mutableStateOf<TileRendererLayer?>(null) }
    var tileCacheRef by remember { mutableStateOf<TileCache?>(null) }
    var overlayHolderRef by remember { mutableStateOf<MapOverlayHolder?>(null) }
    var appliedNightMode by remember { mutableStateOf<Boolean?>(null) }
    var mapViewSize by remember { mutableStateOf(IntSize.Zero) }
    var userRotationOffset by remember { mutableFloatStateOf(0f) }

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
            destination = createPinBitmap(context, 0xFFEF4444.toInt(), 0xFFFFFFFF.toInt()),
            origin = createPinBitmap(context, 0xFF0099FF.toInt(), 0xFFFFFFFF.toInt()),
            saved = createSavedDotBitmap(context),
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
            holder.outlinePaint.color = if (isNightMode) 0xFF0C4A6E.toInt() else 0xFF3B0764.toInt()
            holder.routePaint.color = if (isNightMode) 0xFF38BDF8.toInt() else 0xFF7C2AE8.toInt()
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
        val next = (cur + zoomDelta).coerceIn(6, 22).toByte()
        mv.model.mapViewPosition.setZoomLevel(next)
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
            val marker = Marker(
                LatLong(place.latitude, place.longitude),
                markerBitmaps.saved,
                0,
                0
            )
            holder.savedPlaceMarkers.add(marker)
            layers.add(insertIdx, marker)
            insertIdx++
        }
        mv.layerManager.redrawLayers()
    }

    // Update static pins (origin, destination), off-road dashed tail, and turn arrows when route or active step changes
    LaunchedEffect(mapViewRef, overlayHolderRef, manualOrigin, destination, routeResult, activeStepIndex) {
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
                holder.outlinePolyline.setPoints(routeResult.routePoints)
                holder.routePolyline.setPoints(routeResult.routePoints)
                holder.outlinePolyline.isVisible = true
                holder.routePolyline.isVisible = true
            }
        } else {
            holder.outlinePolyline.setPoints(emptyList())
            holder.routePolyline.setPoints(emptyList())
            holder.outlinePolyline.isVisible = false
            holder.routePolyline.isVisible = false
        }

        animState.forceRenderDirty = true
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
        var lastCursorVisible = false

        while (isActive) {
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
                if (!latestNavigating && userRotationOffset != 0f) {
                    userRotationOffset = 0f
                }
                val userRot = if (isActiveDriveFollow) latestUserRotation else 0f

                if (!latestNavigating && (lastAppliedMapRotation.isNaN() || abs(lastAppliedMapRotation) > 0.05f)) {
                    lastAppliedMapRotation = 0f
                    mv.rotate(Rotation(0f, mv.width / 2f, mv.height / 2f))
                    mv.invalidate()
                }

                if (pos == null || !animState.initialized) {
                    if (lastCursorVisible) {
                        holder.vehicleMarker.isVisible = false
                        holder.accuracyCircle.isVisible = false
                        lastCursorVisible = false
                        mv.layerManager.redrawLayers()
                    }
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
                animState.currentBearing = normalizeDegrees(
                    animState.currentBearing + bearingDelta * bearingAlpha
                )

                val totalRotation = animState.currentBearing + userRot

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
                    (lastRenderedTrimDist.isNaN() || abs(trimDistance - lastRenderedTrimDist) > 0.15)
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
                        val remainingPts = RouteGeometry.buildRemainingPolylineFromDistance(
                            points = route.routePoints,
                            cumulativeDistances = cumDist,
                            startDistanceMeters = trimDistance
                        )
                        if (remainingPts.size >= 2) {
                            holder.outlinePolyline.setPoints(remainingPts)
                            holder.routePolyline.setPoints(remainingPts)
                            holder.outlinePolyline.isVisible = true
                            holder.routePolyline.isVisible = true
                        } else {
                            holder.outlinePolyline.setPoints(emptyList())
                            holder.routePolyline.setPoints(emptyList())
                            holder.outlinePolyline.isVisible = false
                            holder.routePolyline.isVisible = false
                        }
                    } else if (route != null && route.routePoints.size >= 2) {
                        holder.outlinePolyline.setPoints(route.routePoints)
                        holder.routePolyline.setPoints(route.routePoints)
                        holder.outlinePolyline.isVisible = true
                        holder.routePolyline.isVisible = true
                    }

                    if (isActiveDriveFollow) {
                        mv.model.mapViewPosition.setCenter(carLatLong)
                        if (mv.model.mapViewPosition.zoomLevel < 17) {
                            mv.model.mapViewPosition.setZoomLevel(17.toByte())
                        }
                        if (mv.width > 0 && mv.height > 0 &&
                            (lastAppliedMapRotation.isNaN() || abs(shortestAngleDelta(lastAppliedMapRotation, totalRotation)) > 0.1f)
                        ) {
                            lastAppliedMapRotation = totalRotation
                            mv.rotate(Rotation(-totalRotation, mv.width / 2f, mv.height / 2f))
                        }
                    } else if (!latestNavigating && (lastAppliedMapRotation.isNaN() || abs(lastAppliedMapRotation) > 0.05f)) {
                        lastAppliedMapRotation = 0f
                        mv.rotate(Rotation(0f, mv.width / 2f, mv.height / 2f))
                    }

                    mv.layerManager.redrawLayers()
                    mv.invalidate()
                }
            }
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
                val touchSlop = ViewConfiguration.get(ctx).scaledTouchSlop
                var downX = 0f
                var downY = 0f

                val rotationDetector = RotationGestureDetector { delta ->
                    userRotationOffset = (userRotationOffset + delta) % 360f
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

                    setOnTouchListener { _, event ->
                        if (latestNavigating && latestFollowing) {
                            rotationDetector.onTouchEvent(event)
                        }
                        when (event.actionMasked) {
                            MotionEvent.ACTION_DOWN -> {
                                downX = event.x
                                downY = event.y
                            }
                            MotionEvent.ACTION_POINTER_DOWN -> {
                                latestUserPan()
                            }
                            MotionEvent.ACTION_MOVE -> {
                                if (abs(event.x - downX) > touchSlop || abs(event.y - downY) > touchSlop) {
                                    latestUserPan()
                                }
                            }
                        }
                        false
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
                val outlinePaint = AndroidGraphicFactory.INSTANCE.createPaint().apply {
                    color = if (isNightMode) 0xFF0C4A6E.toInt() else 0xFF3B0764.toInt()
                    strokeWidth = (11.5f * density.density).coerceAtLeast(22f)
                    setStyle(Style.STROKE)
                }
                val routePaint = AndroidGraphicFactory.INSTANCE.createPaint().apply {
                    color = if (isNightMode) 0xFF38BDF8.toInt() else 0xFF7C2AE8.toInt()
                    strokeWidth = (8.0f * density.density).coerceAtLeast(14f)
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

                val outlinePolyline = Polyline(outlinePaint, AndroidGraphicFactory.INSTANCE).apply {
                    isVisible = false
                }
                val routePolyline = Polyline(routePaint, AndroidGraphicFactory.INSTANCE).apply {
                    isVisible = false
                }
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
                    outlinePaint = outlinePaint,
                    routePaint = routePaint,
                    trafficSignalsLayer = trafficSignalsLayer,
                    outlinePolyline = outlinePolyline,
                    routePolyline = routePolyline,
                    offRoadTailPolyline = offRoadTailPolyline,
                    accuracyCircle = accuracyCircle,
                    vehicleMarker = vehicleMarker,
                    originMarker = originMarker,
                    destinationMarker = destinationMarker
                )

                val layers = mapView.layerManager.layers
                layers.add(tileRenderer)
                layers.add(trafficSignalsLayer)
                layers.add(outlinePolyline)
                layers.add(routePolyline)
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
    val outlinePaint: org.mapsforge.core.graphics.Paint,
    val routePaint: org.mapsforge.core.graphics.Paint,
    val trafficSignalsLayer: TrafficSignalsLayer,
    val outlinePolyline: Polyline,
    val routePolyline: Polyline,
    val offRoadTailPolyline: Polyline,
    val accuracyCircle: Circle,
    val vehicleMarker: Marker,
    val originMarker: Marker,
    val destinationMarker: Marker,
    val savedPlaceMarkers: MutableList<Marker> = mutableListOf()
)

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

private class RotationGestureDetector(private val onRotation: (Float) -> Unit) {
    private var pointerId1 = -1
    private var pointerId2 = -1
    private var lastAngle = 0f
    private var pendingTwist = 0f
    private var engaged = false

    fun onTouchEvent(event: MotionEvent): Boolean {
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
                        if (!engaged) {
                            pendingTwist += delta
                            if (abs(pendingTwist) >= 12f) {
                                engaged = true
                                onRotation(pendingTwist)
                                pendingTwist = 0f
                            }
                        } else if (abs(delta) > 0.25f) {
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
    val vehicle: org.mapsforge.core.graphics.Bitmap,
    val trafficSignal: org.mapsforge.core.graphics.Bitmap
)

private fun createWazeStraightArrowBitmap(context: Context): org.mapsforge.core.graphics.Bitmap {
    val density = context.resources.displayMetrics.density
    val size = (48 * density).toInt().coerceAtLeast(68)
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val c = size / 2f

    // Translucent outer aura like Waze's cursor
    val auraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x360099FF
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
        color = 0xFF0284C7.toInt()
        style = Paint.Style.FILL
    })
    canvas.drawPath(arrowPath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFE2E8F0.toInt()
        strokeWidth = 2.6f * density
        strokeJoin = Paint.Join.ROUND
        style = Paint.Style.STROKE
    })
    canvas.restore()

    // Bright Waze cyan top chevron face + crisp white rim
    canvas.drawPath(arrowPath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF00B8D9.toInt()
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

private fun createSavedDotBitmap(context: Context): org.mapsforge.core.graphics.Bitmap {
    val density = context.resources.displayMetrics.density
    val size = (20 * density).toInt().coerceAtLeast(28)
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val c = size / 2f
    canvas.drawCircle(c, c, size * 0.40f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() })
    canvas.drawCircle(c, c, size * 0.28f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0099FF.toInt() })
    return AndroidGraphicFactory.convertToBitmap(BitmapDrawable(context.resources, bmp))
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
