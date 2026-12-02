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
import com.example.ui.SelectedPoint
import com.example.util.RouteGeometry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.isActive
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
import org.mapsforge.map.layer.cache.TileCache
import org.mapsforge.map.layer.overlay.Circle
import org.mapsforge.map.layer.overlay.Marker
import org.mapsforge.map.layer.overlay.Polyline
import org.mapsforge.map.layer.renderer.TileRendererLayer
import org.mapsforge.map.reader.MapFile
import java.io.File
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
            vehicle = createWazeStraightArrowBitmap(context)
        )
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
                tileRendererRef?.onDestroy()
                tileCacheRef?.destroy()
                mapViewRef?.destroyAll()
            }
        }
    }

    // Native minimalist Waze light/night render theme switching and route stroke palette
    LaunchedEffect(isNightMode, mapViewRef, tileRendererRef, tileCacheRef, overlayHolderRef) {
        val mv = mapViewRef ?: return@LaunchedEffect
        val tileRenderer = tileRendererRef
        val holder = overlayHolderRef
        if (tileRenderer != null) {
            tileRenderer.setXmlRenderTheme(if (isNightMode) nightRenderTheme else lightRenderTheme)
            tileCacheRef?.purge()
        }
        if (holder != null) {
            holder.outlinePaint.color = if (isNightMode) 0xFF0C4A6E.toInt() else 0xFF3B0764.toInt()
            holder.routePaint.color = if (isNightMode) 0xFF38BDF8.toInt() else 0xFF7C2AE8.toInt()
        }
        mv.layerManager.redrawLayers()
    }

    // Explicit center/zoom requests (destination selected, recenter, start navigation)
    LaunchedEffect(focusTarget?.nonce) {
        val target = focusTarget ?: return@LaunchedEffect
        val mv = mapViewRef ?: return@LaunchedEffect
        mv.model.mapViewPosition.setCenter(LatLong(target.latitude, target.longitude))
        target.zoom?.let { z ->
            mv.model.mapViewPosition.setZoomLevel(z)
        }
        latestCenterChanged(target.latitude, target.longitude)
    }

    // Zoom buttons
    LaunchedEffect(zoomCommandNonce) {
        if (zoomCommandNonce == 0) return@LaunchedEffect
        val mv = mapViewRef ?: return@LaunchedEffect
        val cur = mv.model.mapViewPosition.zoomLevel.toInt()
        val next = (cur + zoomDelta).coerceIn(6, 20).toByte()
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
                        mv.model.mapViewPosition.setZoomLevel((cur + 1).coerceIn(6, 20).toByte())
                    } else if (accumScale <= 0.72f) {
                        accumScale = 1f
                        mv.model.mapViewPosition.setZoomLevel((cur - 1).coerceIn(6, 20).toByte())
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

        var insertIdx = 1.coerceAtMost(layers.size())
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
                holder.turnArrowsLayer.update(
                    route = routeResult,
                    cumulativeDistances = cumulativeDistances,
                    activeStepIndex = activeStepIndex,
                    trimDistanceMeters = 0.0
                )
            } else {
                holder.turnArrowsLayer.update(
                    route = routeResult,
                    cumulativeDistances = cumulativeDistances,
                    activeStepIndex = activeStepIndex,
                    trimDistanceMeters = animState.currentProgressMeters
                )
            }
        } else {
            holder.outlinePolyline.setPoints(emptyList())
            holder.routePolyline.setPoints(emptyList())
            holder.outlinePolyline.isVisible = false
            holder.routePolyline.isVisible = false
            holder.turnArrowsLayer.update(null, DoubleArray(0), 0, 0.0)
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
        var lastRenderedUserRot = Float.NaN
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
                val userRot = latestUserRotation

                if (pos == null || !animState.initialized) {
                    if (lastCursorVisible) {
                        holder.vehicleMarker.isVisible = false
                        holder.accuracyCircle.isVisible = false
                        lastCursorVisible = false
                        mv.layerManager.redrawLayers()
                    }
                    val targetRot = (latestFallbackBearing ?: 0f) + userRot
                    if (lastRenderedUserRot.isNaN() || abs(shortestAngleDelta(lastRenderedUserRot, targetRot)) > 0.05f) {
                        lastRenderedUserRot = targetRot
                        if (mv.width > 0 && mv.height > 0) {
                            mv.rotate(Rotation(-targetRot, mv.width / 2f, mv.height / 2f))
                            mv.invalidate()
                        }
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
                        holder.turnArrowsLayer.update(
                            route = route,
                            cumulativeDistances = cumDist,
                            activeStepIndex = latestActiveStepIndex,
                            trimDistanceMeters = trimDistance
                        )
                    } else if (route != null && route.routePoints.size >= 2) {
                        holder.outlinePolyline.setPoints(route.routePoints)
                        holder.routePolyline.setPoints(route.routePoints)
                        holder.outlinePolyline.isVisible = true
                        holder.routePolyline.isVisible = true
                        holder.turnArrowsLayer.update(
                            route = route,
                            cumulativeDistances = cumDist,
                            activeStepIndex = latestActiveStepIndex,
                            trimDistanceMeters = 0.0
                        )
                    } else {
                        holder.turnArrowsLayer.update(null, DoubleArray(0), 0, 0.0)
                    }

                    if (latestFollowing) {
                        mv.model.mapViewPosition.setCenter(carLatLong)
                        if (latestNavigating && mv.model.mapViewPosition.zoomLevel < 17) {
                            mv.model.mapViewPosition.setZoomLevel(17.toByte())
                        }
                    }

                    if (mv.width > 0 && mv.height > 0) {
                        mv.rotate(Rotation(-totalRotation, mv.width / 2f, mv.height / 2f))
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
                    isClickable = true
                    mapScaleBar.isVisible = false
                    setBuiltInZoomControls(false)
                    model.mapViewPosition.setZoomLevelMax(20.toByte())
                    model.mapViewPosition.setZoomLevelMin(7.toByte())
                    model.mapViewPosition.setMapViewCenterY(0.5f)
                    model.mapViewPosition.setCenter(
                        LatLong(ElSalvadorPlaces.DEFAULT_CENTER_LAT, ElSalvadorPlaces.DEFAULT_CENTER_LON)
                    )
                    model.mapViewPosition.setZoomLevel(10.toByte())

                    setOnTouchListener { _, event ->
                        rotationDetector.onTouchEvent(event)
                        when (event.actionMasked) {
                            MotionEvent.ACTION_DOWN -> {
                                downX = event.x
                                downY = event.y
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

                val tileCache = AndroidUtil.createTileCache(
                    ctx,
                    tileCacheName,
                    mapView.model.displayModel.tileSize,
                    2.5f,
                    mapView.model.frameBufferModel.overdrawFactor * 1.5
                )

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

                val turnArrowsLayer = RouteTurnArrowsLayer(density = density.density).apply {
                    isVisible = false
                }

                val holder = MapOverlayHolder(
                    outlinePaint = outlinePaint,
                    routePaint = routePaint,
                    outlinePolyline = outlinePolyline,
                    routePolyline = routePolyline,
                    turnArrowsLayer = turnArrowsLayer,
                    offRoadTailPolyline = offRoadTailPolyline,
                    accuracyCircle = accuracyCircle,
                    vehicleMarker = vehicleMarker,
                    originMarker = originMarker,
                    destinationMarker = destinationMarker
                )

                val layers = mapView.layerManager.layers
                layers.add(tileRenderer)
                layers.add(outlinePolyline)
                layers.add(routePolyline)
                layers.add(turnArrowsLayer)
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
    val outlinePolyline: Polyline,
    val routePolyline: Polyline,
    val turnArrowsLayer: RouteTurnArrowsLayer,
    val offRoadTailPolyline: Polyline,
    val accuracyCircle: Circle,
    val vehicleMarker: Marker,
    val originMarker: Marker,
    val destinationMarker: Marker,
    val savedPlaceMarkers: MutableList<Marker> = mutableListOf()
)

private data class RouteArrowsSnapshot(
    val route: OfflineRouteResult? = null,
    val cumulativeDistances: DoubleArray = DoubleArray(0),
    val activeStepIndex: Int = 0,
    val trimDistanceMeters: Double = 0.0
)

private class RouteTurnArrowsLayer(private val density: Float) : Layer() {

    private val lock = Any()
    @Volatile
    private var snapshot = RouteArrowsSnapshot()

    private val turnOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x991E1B4B.toInt()
        strokeWidth = 4.6f * density
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val turnWhitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        strokeWidth = 2.8f * density
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val arrowHeadOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x991E1B4B.toInt()
        strokeWidth = 2.0f * density
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
    }

    private val arrowHeadFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        style = Paint.Style.FILL
    }

    private val chevronOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x801E1B4B.toInt()
        strokeWidth = 3.8f * density
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val chevronWhitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xF2FFFFFF.toInt()
        strokeWidth = 2.2f * density
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val tempPath = Path()
    private val headPath = Path()

    fun update(
        route: OfflineRouteResult?,
        cumulativeDistances: DoubleArray,
        activeStepIndex: Int,
        trimDistanceMeters: Double
    ) {
        synchronized(lock) {
            snapshot = RouteArrowsSnapshot(
                route = route,
                cumulativeDistances = cumulativeDistances,
                activeStepIndex = activeStepIndex,
                trimDistanceMeters = trimDistanceMeters
            )
            isVisible = route != null && route.routePoints.size >= 2
        }
    }

    override fun draw(
        boundingBox: BoundingBox,
        zoomLevel: Byte,
        canvas: org.mapsforge.core.graphics.Canvas,
        topLeftPoint: Point,
        rotation: Rotation
    ) {
        val snap: RouteArrowsSnapshot
        synchronized(lock) {
            snap = snapshot
        }
        val route = snap.route ?: return
        val pts = route.routePoints
        val cumDist = snap.cumulativeDistances
        if (pts.size < 2 || cumDist.size != pts.size) return

        val ac = AndroidGraphicFactory.getCanvas(canvas)
        val mapSize = MercatorProjection.getMapSize(zoomLevel, displayModel.tileSize)
        val margin = 90f * density
        val minX = -margin
        val minY = -margin
        val maxX = ac.width + margin
        val maxY = ac.height + margin

        val pxArr = FloatArray(pts.size)
        val pyArr = FloatArray(pts.size)
        for (i in pts.indices) {
            pxArr[i] = (MercatorProjection.longitudeToPixelX(pts[i].longitude, mapSize) - topLeftPoint.x).toFloat()
            pyArr[i] = (MercatorProjection.latitudeToPixelY(pts[i].latitude, mapSize) - topLeftPoint.y).toFloat()
        }

        val drawnTurnCoords = ArrayList<Pair<Float, Float>>(route.steps.size)

        synchronized(lock) {
            // 1. Draw crisp white bent turn arrows on upcoming turn junctions
            val steps = route.steps
            val startStep = (snap.activeStepIndex + 1).coerceAtLeast(1)
            for (sIdx in startStep until steps.size) {
                val step = steps[sIdx]
                if (step.sign == com.graphhopper.util.Instruction.FINISH ||
                    step.sign == com.graphhopper.util.Instruction.CONTINUE_ON_STREET
                ) {
                    continue
                }
                val sx = (MercatorProjection.longitudeToPixelX(step.lon, mapSize) - topLeftPoint.x).toFloat()
                val sy = (MercatorProjection.latitudeToPixelY(step.lat, mapSize) - topLeftPoint.y).toFloat()
                if (sx < minX || sx > maxX || sy < minY || sy > maxY) continue

                val turnIdx = findNearestRouteIndex(
                    pts = pts,
                    cumDist = cumDist,
                    lat = step.lat,
                    lon = step.lon,
                    minDistMeters = (snap.trimDistanceMeters - 8.0).coerceAtLeast(0.0)
                )
                if (turnIdx < 0 || turnIdx >= pts.lastIndex) continue
                if (cumDist[turnIdx] < snap.trimDistanceMeters - 2.0) continue

                val legPx = 15f * density
                val inPts = collectWalkPoints(pxArr, pyArr, turnIdx, -1, legPx)
                val outPts = collectWalkPoints(pxArr, pyArr, turnIdx, +1, legPx)
                if (inPts.isEmpty() && outPts.isEmpty()) continue

                tempPath.reset()
                var started = false
                for (k in inPts.indices.reversed()) {
                    val p = inPts[k]
                    if (!started) {
                        tempPath.moveTo(p.first, p.second)
                        started = true
                    } else {
                        tempPath.lineTo(p.first, p.second)
                    }
                }
                val tx = pxArr[turnIdx]
                val ty = pyArr[turnIdx]
                if (!started) {
                    tempPath.moveTo(tx, ty)
                } else {
                    tempPath.lineTo(tx, ty)
                }
                for (p in outPts) {
                    tempPath.lineTo(p.first, p.second)
                }

                ac.drawPath(tempPath, turnOutlinePaint)
                ac.drawPath(tempPath, turnWhitePaint)

                // Arrowhead at the outgoing tip
                val tip = outPts.lastOrNull() ?: (tx to ty)
                val prev = if (outPts.size >= 2) outPts[outPts.size - 2] else (tx to ty)
                val dx = tip.first - prev.first
                val dy = tip.second - prev.second
                val len = hypot(dx, dy)
                if (len > 1f) {
                    val angleDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                    val headSize = 5.4f * density
                    headPath.reset()
                    headPath.moveTo(headSize * 1.15f, 0f)
                    headPath.lineTo(-headSize * 0.75f, -headSize * 0.8f)
                    headPath.lineTo(-headSize * 0.45f, 0f)
                    headPath.lineTo(-headSize * 0.75f, headSize * 0.8f)
                    headPath.close()

                    ac.save()
                    ac.translate(tip.first, tip.second)
                    ac.rotate(angleDeg)
                    ac.drawPath(headPath, arrowHeadOutlinePaint)
                    ac.drawPath(headPath, arrowHeadFillPaint)
                    ac.restore()
                }
                drawnTurnCoords.add(tx to ty)
            }

            // 2. Draw crisp white forward chevrons along remaining straight stretches
            val startIdx = findStartIndexAfterDistance(cumDist, snap.trimDistanceMeters)
            val firstOffsetPx = 46f * density
            val spacingPx = 92f * density
            val turnClearanceSq = (30f * density) * (30f * density)
            var nextTargetPx = firstOffsetPx
            var accPx = 0f
            var drawnChevrons = 0

            for (i in startIdx until pts.lastIndex) {
                if (drawnChevrons >= 24) break
                val x1 = pxArr[i]
                val y1 = pyArr[i]
                val x2 = pxArr[i + 1]
                val y2 = pyArr[i + 1]
                val segDx = x2 - x1
                val segDy = y2 - y1
                val segLen = hypot(segDx, segDy)
                if (segLen < 1f) continue

                while (accPx + segLen >= nextTargetPx && drawnChevrons < 24) {
                    val along = nextTargetPx - accPx
                    val t = (along / segLen).coerceIn(0f, 1f)
                    val cx = x1 + segDx * t
                    val cy = y1 + segDy * t

                    if (cx in minX..maxX && cy in minY..maxY) {
                        var nearTurn = false
                        for (tc in drawnTurnCoords) {
                            val ddx = cx - tc.first
                            val ddy = cy - tc.second
                            if (ddx * ddx + ddy * ddy < turnClearanceSq) {
                                nearTurn = true
                                break
                            }
                        }
                        if (!nearTurn) {
                            val angleDeg = Math.toDegrees(atan2(segDy.toDouble(), segDx.toDouble())).toFloat()
                            val cs = 4.8f * density
                            tempPath.reset()
                            tempPath.moveTo(-cs * 0.7f, -cs * 0.9f)
                            tempPath.lineTo(cs * 0.65f, 0f)
                            tempPath.lineTo(-cs * 0.7f, cs * 0.9f)

                            ac.save()
                            ac.translate(cx, cy)
                            ac.rotate(angleDeg)
                            ac.drawPath(tempPath, chevronOutlinePaint)
                            ac.drawPath(tempPath, chevronWhitePaint)
                            ac.restore()
                            drawnChevrons++
                        }
                    }
                    nextTargetPx += spacingPx
                }
                accPx += segLen
            }
        }
    }

    private fun findNearestRouteIndex(
        pts: List<LatLong>,
        cumDist: DoubleArray,
        lat: Double,
        lon: Double,
        minDistMeters: Double
    ): Int {
        var bestIdx = -1
        var bestDist = Double.MAX_VALUE
        for (i in pts.indices) {
            if (cumDist[i] < minDistMeters) continue
            val d = OfflineLocationTracker.haversineMeters(lat, lon, pts[i].latitude, pts[i].longitude)
            if (d < bestDist) {
                bestDist = d
                bestIdx = i
            }
        }
        return if (bestDist <= 45.0) bestIdx else -1
    }

    private fun findStartIndexAfterDistance(cumDist: DoubleArray, distMeters: Double): Int {
        for (i in 0 until cumDist.size - 1) {
            if (cumDist[i + 1] >= distMeters) return i
        }
        return (cumDist.size - 2).coerceAtLeast(0)
    }

    private fun collectWalkPoints(
        pxArr: FloatArray,
        pyArr: FloatArray,
        startIdx: Int,
        dir: Int,
        maxPx: Float
    ): List<Pair<Float, Float>> {
        val result = ArrayList<Pair<Float, Float>>(6)
        var acc = 0f
        var prevX = pxArr[startIdx]
        var prevY = pyArr[startIdx]
        var idx = startIdx + dir
        while (idx in pxArr.indices && acc < maxPx) {
            val nx = pxArr[idx]
            val ny = pyArr[idx]
            val seg = hypot(nx - prevX, ny - prevY)
            if (seg > 0.5f) {
                if (acc + seg >= maxPx) {
                    val t = ((maxPx - acc) / seg).coerceIn(0f, 1f)
                    result.add((prevX + (nx - prevX) * t) to (prevY + (ny - prevY) * t))
                    break
                } else {
                    result.add(nx to ny)
                    acc += seg
                }
            }
            prevX = nx
            prevY = ny
            idx += dir
        }
        return result
    }
}

private class RotationGestureDetector(private val onRotation: (Float) -> Unit) {
    private var pointerId1 = -1
    private var pointerId2 = -1
    private var lastAngle = 0f

    fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pointerId1 = event.getPointerId(0)
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (pointerId1 != -1) {
                    pointerId2 = event.getPointerId(event.actionIndex)
                    lastAngle = angleBetweenPointers(event, pointerId1, pointerId2)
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
                        if (abs(delta) > 0.1f) {
                            onRotation(delta)
                            lastAngle = newAngle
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
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                pointerId1 = -1
                pointerId2 = -1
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
    val vehicle: org.mapsforge.core.graphics.Bitmap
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
