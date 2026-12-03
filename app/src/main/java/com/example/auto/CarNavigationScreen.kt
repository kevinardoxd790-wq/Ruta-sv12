package com.example.auto

import android.Manifest
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarIcon
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.Template
import androidx.car.app.navigation.NavigationManager
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.example.R
import com.example.navigation.OfflineNavigationController
import com.example.ui.MainUiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private data class NavRenderSnapshot(
    val hasLocationPermission: Boolean,
    val dismissedPermissionPrompt: Boolean,
    val initKey: String,
    val isRouting: Boolean,
    val hasRoute: Boolean,
    val destinationLabel: String?,
    val activeStepIndex: Int,
    val roundedStepMeters: Int,
    val roundedTotalMeters: Int,
    val roundedEtaMinutes: Int,
    val isNavigating: Boolean,
    val isVoiceEnabled: Boolean
)

class CarNavigationScreen(
    carContext: CarContext,
    private val controller: OfflineNavigationController,
    private val surfaceController: CarMapSurfaceController
) : Screen(carContext) {

    private val navigationManager = carContext.getCarService(NavigationManager::class.java)
    private var collectJob: Job? = null
    private var lastSnapshot: NavRenderSnapshot? = null
    private var isCarNavStarted = false
    private var dismissedPermissionPrompt = false

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onCreate(owner: LifecycleOwner) {
                collectJob = lifecycleScope.launch {
                    controller.uiState.collect { state ->
                        syncNavigationManager(state)
                        val snap = buildSnapshot(state)
                        if (snap != lastSnapshot) {
                            lastSnapshot = snap
                            invalidate()
                        }
                    }
                }
            }

            override fun onDestroy(owner: LifecycleOwner) {
                collectJob?.cancel()
                collectJob = null
                if (isCarNavStarted) {
                    runCatching { navigationManager.navigationEnded() }
                    isCarNavStarted = false
                }
            }
        })
    }

    private fun buildSnapshot(state: MainUiState): NavRenderSnapshot {
        val initKey = state.initState::class.java.simpleName
        return NavRenderSnapshot(
            hasLocationPermission = state.hasLocationPermission,
            dismissedPermissionPrompt = dismissedPermissionPrompt,
            initKey = initKey,
            isRouting = state.isRouting,
            hasRoute = state.routeResult != null,
            destinationLabel = state.destination?.label,
            activeStepIndex = state.activeStepIndex,
            roundedStepMeters = (state.distanceToNextTurnMeters / 10.0).toInt(),
            roundedTotalMeters = (state.remainingDistanceMeters / 50.0).toInt(),
            roundedEtaMinutes = (state.remainingTimeMillis / 60_000L).toInt(),
            isNavigating = state.isNavigating,
            isVoiceEnabled = state.isVoiceEnabled
        )
    }

    private fun syncNavigationManager(state: MainUiState) {
        val active = state.isNavigating && state.routeResult != null && state.destination != null
        if (active) {
            if (!isCarNavStarted) {
                runCatching { navigationManager.navigationStarted() }
                isCarNavStarted = true
            }
            CarManeuverMapper.buildTrip(carContext, state)?.let { trip ->
                runCatching { navigationManager.updateTrip(trip) }
            }
        } else if (isCarNavStarted) {
            runCatching { navigationManager.navigationEnded() }
            isCarNavStarted = false
        }
    }

    override fun onGetTemplate(): Template {
        val state = controller.uiState.value

        if (!state.hasLocationPermission && !dismissedPermissionPrompt) {
            return MessageTemplate.Builder(
                "Activa el permiso de ubicación para guiarte por GPS desde la pantalla de tu auto."
            )
                .setTitle("RutaSV Offline")
                .setHeaderAction(Action.APP_ICON)
                .addAction(
                    Action.Builder()
                        .setTitle("Permitir GPS")
                        .setOnClickListener {
                            carContext.requestPermissions(
                                listOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            ) { granted, _ ->
                                controller.refreshLocationPermission()
                                if (granted.isEmpty()) {
                                    dismissedPermissionPrompt = true
                                }
                                invalidate()
                            }
                        }
                        .build()
                )
                .addAction(
                    Action.Builder()
                        .setTitle("Continuar sin GPS")
                        .setOnClickListener {
                            dismissedPermissionPrompt = true
                            invalidate()
                        }
                        .build()
                )
                .build()
        }

        val actionStripBuilder = ActionStrip.Builder()
        if (state.isNavigating || state.routeResult != null) {
            actionStripBuilder.addAction(
                Action.Builder()
                    .setTitle("Finalizar")
                    .setIcon(
                        CarIcon.Builder(
                            IconCompat.createWithResource(carContext, R.drawable.ic_car_close)
                        ).build()
                    )
                    .setOnClickListener {
                        controller.clearRoute()
                    }
                    .build()
            )
            if (state.routeResult != null) {
                actionStripBuilder.addAction(
                    Action.Builder()
                        .setIcon(
                            CarIcon.Builder(
                                IconCompat.createWithResource(carContext, R.drawable.ic_car_do_not_enter)
                            ).build()
                        )
                        .setOnClickListener {
                            controller.reportWrongWayAndReroute()
                        }
                        .build()
                )
            }
        } else {
            actionStripBuilder.addAction(
                Action.Builder()
                    .setTitle("Buscar")
                    .setIcon(
                        CarIcon.Builder(
                            IconCompat.createWithResource(carContext, R.drawable.ic_car_search)
                        ).build()
                    )
                    .setOnClickListener {
                        screenManager.push(CarSearchScreen(carContext, controller))
                    }
                    .build()
            )
            actionStripBuilder.addAction(
                Action.Builder()
                    .setTitle("Guardados")
                    .setIcon(
                        CarIcon.Builder(
                            IconCompat.createWithResource(carContext, R.drawable.ic_car_bookmark)
                        ).build()
                    )
                    .setOnClickListener {
                        screenManager.push(CarSavedPlacesScreen(carContext, controller))
                    }
                    .build()
            )
        }

        val voiceIconRes = if (state.isVoiceEnabled) {
            R.drawable.ic_car_volume_up
        } else {
            R.drawable.ic_car_volume_off
        }
        actionStripBuilder.addAction(
            Action.Builder()
                .setIcon(
                    CarIcon.Builder(
                        IconCompat.createWithResource(carContext, voiceIconRes)
                    ).build()
                )
                .setOnClickListener {
                    controller.toggleVoiceGuidance()
                }
                .build()
        )

        if (state.isNavigating || state.routeResult != null) {
            actionStripBuilder.addAction(
                Action.Builder()
                    .setIcon(
                        CarIcon.Builder(
                            IconCompat.createWithResource(carContext, R.drawable.ic_car_search)
                        ).build()
                    )
                    .setOnClickListener {
                        screenManager.push(CarSearchScreen(carContext, controller))
                    }
                    .build()
            )
        }

        val builder = NavigationTemplate.Builder()
            .setActionStrip(actionStripBuilder.build())

        val apiLevel = runCatching { carContext.carAppApiLevel }.getOrDefault(1)
        if (apiLevel >= 2) {
            val mapActionStrip = ActionStrip.Builder()
                .addAction(Action.PAN)
                .addAction(
                    Action.Builder()
                        .setIcon(
                            CarIcon.Builder(
                                IconCompat.createWithResource(carContext, R.drawable.ic_car_zoom_in)
                            ).build()
                        )
                        .setOnClickListener { surfaceController.zoomIn() }
                        .build()
                )
                .addAction(
                    Action.Builder()
                        .setIcon(
                            CarIcon.Builder(
                                IconCompat.createWithResource(carContext, R.drawable.ic_car_zoom_out)
                            ).build()
                        )
                        .setOnClickListener { surfaceController.zoomOut() }
                        .build()
                )
                .addAction(
                    Action.Builder()
                        .setIcon(
                            CarIcon.Builder(
                                IconCompat.createWithResource(carContext, R.drawable.ic_car_my_location)
                            ).build()
                        )
                        .setOnClickListener { surfaceController.recenter() }
                        .build()
                )
                .build()
            builder.setMapActionStrip(mapActionStrip)
            builder.setPanModeListener { isInPanMode ->
                if (!isInPanMode) {
                    surfaceController.recenter()
                }
            }
        }

        val routingInfo = CarManeuverMapper.buildRoutingInfo(carContext, state)
        if (routingInfo != null) {
            builder.setNavigationInfo(routingInfo)
        }

        if (state.routeResult != null && !state.isRouting && state.destination != null) {
            builder.setDestinationTravelEstimate(
                CarManeuverMapper.buildTravelEstimate(
                    distanceMeters = state.remainingDistanceMeters,
                    remainingTimeMillis = state.remainingTimeMillis
                )
            )
        }

        return builder.build()
    }
}
