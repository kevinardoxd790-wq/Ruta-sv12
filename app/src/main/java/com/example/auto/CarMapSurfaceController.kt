package com.example.auto

import android.app.Presentation
import android.content.Context
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import androidx.car.app.CarContext
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.data.ElSalvadorPlaces
import com.example.map.OfflineInitState
import com.example.navigation.OfflineNavigationController
import com.example.ui.MapFocusTarget
import com.example.ui.components.CarMapGesture
import com.example.ui.components.MapsforgeMapView
import com.example.ui.theme.RutaSVTheme
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow

class CarMapSurfaceController(
    private val carContext: CarContext,
    private val controller: OfflineNavigationController,
    private val lifecycleOwner: LifecycleOwner,
    private val savedStateRegistryOwner: SavedStateRegistryOwner
) : SurfaceCallback {

    private var virtualDisplay: VirtualDisplay? = null
    private var presentation: Presentation? = null

    private val carDarkMode = MutableStateFlow(carContext.isDarkMode)
    private val carZoomCommandNonce = MutableStateFlow(0)
    private val carZoomDelta = MutableStateFlow(0)
    private val carFollowingGps = MutableStateFlow(true)
    private val carFocusRequest = MutableStateFlow<MapFocusTarget?>(null)
    private val surfaceGestures = MutableSharedFlow<CarMapGesture>(extraBufferCapacity = 32)

    fun updateDarkMode(isDark: Boolean) {
        carDarkMode.value = isDark
    }

    fun zoomIn() {
        carZoomDelta.value = 1
        carZoomCommandNonce.value += 1
    }

    fun zoomOut() {
        carZoomDelta.value = -1
        carZoomCommandNonce.value += 1
    }

    fun recenter() {
        carFollowingGps.value = true
        val gps = controller.uiState.value.gpsPosition
        if (gps != null) {
            carFocusRequest.value = MapFocusTarget(gps.latitude, gps.longitude, zoom = 17.toByte())
        } else {
            carFocusRequest.value = MapFocusTarget(
                ElSalvadorPlaces.SAN_SALVADOR_LAT,
                ElSalvadorPlaces.SAN_SALVADOR_LON,
                zoom = 13.toByte()
            )
        }
        controller.centerOnMyLocationOrDefault()
    }

    override fun onSurfaceAvailable(surfaceContainer: SurfaceContainer) {
        val surface = surfaceContainer.surface ?: return
        releaseSurfaceResources()

        val displayManager = carContext.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        val width = surfaceContainer.width.coerceAtLeast(1)
        val height = surfaceContainer.height.coerceAtLeast(1)
        val dpi = surfaceContainer.dpi.coerceAtLeast(120)

        val createdDisplay = displayManager.createVirtualDisplay(
            "RutaSvCarMapDisplay",
            width,
            height,
            dpi,
            surface,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY
        )
        virtualDisplay = createdDisplay

        val carPresentation = Presentation(carContext, createdDisplay.display)
        val composeView = ComposeView(carPresentation.context).apply {
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(savedStateRegistryOwner)
            setContent {
                val state by controller.uiState.collectAsState()
                val savedPlaces by controller.savedPlaces.collectAsState()
                val potholes by controller.potholes.collectAsState()
                val isDark by carDarkMode.collectAsState()
                val zoomNonce by carZoomCommandNonce.collectAsState()
                val zoomDelta by carZoomDelta.collectAsState()
                val followingCar by carFollowingGps.collectAsState()
                val localFocus by carFocusRequest.collectAsState()

                val effectiveFollowing = followingCar && state.isFollowingGps
                val effectiveFocus = when {
                    localFocus == null -> state.mapFocusRequest
                    state.mapFocusRequest == null -> localFocus
                    localFocus!!.nonce >= state.mapFocusRequest!!.nonce -> localFocus
                    else -> state.mapFocusRequest
                }

                RutaSVTheme(darkTheme = isDark) {
                    when (val init = state.initState) {
                        is OfflineInitState.Ready -> {
                            MapsforgeMapView(
                                mapFile = init.mapFile,
                                isNightMode = isDark,
                                is3dPerspective = state.isNavigating && effectiveFollowing,
                                cursorPosition = state.cursorPosition,
                                isFollowingGps = effectiveFollowing,
                                isNavigating = state.isNavigating,
                                manualOrigin = state.manualOrigin,
                                destination = state.destination,
                                routeResult = state.routeResult,
                                activeStepIndex = state.activeStepIndex,
                                savedPlaces = savedPlaces,
                                potholes = potholes,
                                focusTarget = effectiveFocus,
                                zoomCommandNonce = zoomNonce,
                                zoomDelta = zoomDelta,
                                isCrosshairMode = false,
                                tileCacheName = "sv_car_tile_cache",
                                externalMapGestures = surfaceGestures,
                                onLongPressCoordinate = { _, _ -> },
                                onMapCenterChanged = { _, _ -> },
                                onUserPanMap = {
                                    carFollowingGps.value = false
                                    controller.onUserPannedMap()
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        is OfflineInitState.Preparing -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.background),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(24.dp)
                                ) {
                                    CircularProgressIndicator()
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Text(
                                        text = init.stepLabel,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                        is OfflineInitState.Error -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.background),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = init.message,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.error,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(24.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        carPresentation.setContentView(composeView)
        carPresentation.window?.decorView?.let { decor ->
            decor.setViewTreeLifecycleOwner(lifecycleOwner)
            decor.setViewTreeSavedStateRegistryOwner(savedStateRegistryOwner)
        }
        carPresentation.show()
        presentation = carPresentation
    }

    override fun onVisibleAreaChanged(visibleArea: Rect) {
        // NavigationTemplate handles visible overlay padding; map fills full car surface cleanly.
    }

    override fun onStableAreaChanged(stableArea: Rect) {
        // Reserved for future stable-area adjustments if needed.
    }

    override fun onScroll(distanceX: Float, distanceY: Float) {
        carFollowingGps.value = false
        controller.onUserPannedMap()
        surfaceGestures.tryEmit(CarMapGesture.Scroll(distanceX, distanceY))
    }

    override fun onFling(velocityX: Float, velocityY: Float) {
        carFollowingGps.value = false
        controller.onUserPannedMap()
    }

    override fun onScale(focusX: Float, focusY: Float, scaleFactor: Float) {
        surfaceGestures.tryEmit(CarMapGesture.Scale(scaleFactor))
    }

    override fun onSurfaceDestroyed(surfaceContainer: SurfaceContainer) {
        releaseSurfaceResources()
    }

    fun releaseSurfaceResources() {
        runCatching { presentation?.dismiss() }
        presentation = null
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
    }
}
