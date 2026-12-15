package com.example.ui.screens

import android.Manifest
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ElSalvadorPlaces
import com.example.data.local.BlockedTurnEntity
import com.example.data.local.OfflineBackupManager
import com.example.data.local.PotholeEntity
import com.example.data.local.RouteHistoryEntity
import com.example.data.local.SavedPlaceEntity
import com.example.data.local.SearchedLocationEntity
import com.example.map.OfflineInitState
import com.example.map.RouteProfile
import com.example.map.RouteStep
import com.example.navigation.OfflineNavigationController
import com.example.ui.ArrivalSharePrompt
import com.example.ui.CrosshairTarget
import com.example.ui.MainUiState
import com.example.ui.MainViewModel
import com.example.ui.components.KeepScreenOnEffect
import com.example.ui.components.LocationInputSheet
import com.example.ui.components.MapsforgeMapView
import com.example.ui.components.ReleaseNotesDialog
import com.example.ui.components.SavePlaceDialog
import com.example.ui.theme.AppIcons
import com.example.update.AppUpdateUiState
import com.example.update.GitHubAppUpdater
import com.example.util.CoordinateParser
import com.example.util.LocationShareFormatter
import com.graphhopper.util.Instruction
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapScreen(
    uiState: MainUiState,
    savedPlaces: List<SavedPlaceEntity>,
    blockedTurns: List<BlockedTurnEntity>,
    potholes: List<PotholeEntity> = emptyList(),
    routeHistory: List<RouteHistoryEntity>,
    searchedLocations: List<SearchedLocationEntity>,
    onPermissionResult: (Boolean) -> Unit,
    onOpenSavedPlaces: () -> Unit,
    onShowSearchSheet: (Boolean) -> Unit,
    onShowMenuSheet: (Boolean) -> Unit,
    onShowRouteOptionsSheet: (Boolean) -> Unit,
    onShowStepsSheet: (Boolean) -> Unit,
    onShowSaveDialog: (Boolean) -> Unit,
    onShowBlockedTurnsSheet: (Boolean) -> Unit,
    onShowPotholesSheet: (Boolean) -> Unit = {},
    onShowHistorySheet: (Boolean) -> Unit,
    onToggleNightMode: () -> Unit,
    onToggleVoice: () -> Unit,
    onToggleCrosshairMode: () -> Unit,
    onHomeOrWorkQuickClick: (Boolean) -> Unit,
    onStartSelectHomeOrWork: (Boolean) -> Unit,
    onSaveCrosshairHomeOrWork: (Double, Double, Boolean) -> Unit,
    onSaveCurrentGpsHomeOrWork: (Boolean) -> Unit,
    onStartReportPotholeCrosshair: () -> Unit = {},
    onReportPotholeAtGps: () -> Unit = {},
    onSaveCrosshairPothole: (Double, Double) -> Unit = { _, _ -> },
    onDeletePothole: (Int) -> Unit = {},
    onClearPotholes: () -> Unit = {},
    onFocusPothole: (PotholeEntity) -> Unit = {},
    onExportBackupClick: () -> Unit = {},
    onImportBackupClick: () -> Unit = {},
    onSelectDestination: (Double, Double, String?) -> Unit,
    onSelectSearchedDestination: (Double, Double, String, String, String, String) -> Unit,
    onSelectOrigin: (Double, Double, String?) -> Unit,
    onUseGpsOrigin: () -> Unit,
    onUseSanSalvadorOrigin: () -> Unit,
    onCenterMyLocation: () -> Unit,
    onUserPanMap: () -> Unit,
    onSelectProfile: (RouteProfile) -> Unit,
    onToggleProfile: () -> Unit,
    onCalculateRoute: () -> Unit,
    onStartNavigation: () -> Unit,
    onReportWrongWay: () -> Unit,
    onDeleteBlockedTurn: (Int) -> Unit,
    onClearBlockedTurns: () -> Unit,
    onOpenHistoryItem: (RouteHistoryEntity) -> Unit,
    onDeleteHistoryItem: (Int) -> Unit,
    onClearRouteHistory: () -> Unit,
    onDeleteSearchedLocation: (Int) -> Unit,
    onClearSearchedLocations: () -> Unit,
    onClearRoute: () -> Unit,
    onSavePlace: (String, String, String) -> Unit,
    onOpenSavedPlace: (SavedPlaceEntity) -> Unit,
    onFocusStep: (Double, Double) -> Unit,
    onPasteIncomingText: (String) -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onRetryInit: () -> Unit,
    onDismissMessage: () -> Unit,
    onDismissArrivalShare: () -> Unit,
    onDismissReleaseNotes: () -> Unit,
    onOpenReleaseNotes: () -> Unit,
    updateUiState: AppUpdateUiState = AppUpdateUiState.Hidden,
    isCheckingUpdate: Boolean = false,
    manualUpdateStatusText: String? = null,
    onCheckForUpdatesClick: () -> Unit = {},
    onStartAvailableUpdateClick: () -> Unit = {}
) {
    KeepScreenOnEffect()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val snackbarHostState = remember { SnackbarHostState() }

    var mapCenterLat by remember { mutableStateOf(ElSalvadorPlaces.DEFAULT_CENTER_LAT) }
    var mapCenterLon by remember { mutableStateOf(ElSalvadorPlaces.DEFAULT_CENTER_LON) }
    var zoomCommandNonce by remember { mutableIntStateOf(0) }
    var zoomDelta by remember { mutableIntStateOf(0) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        onPermissionResult(granted)
    }

    LaunchedEffect(uiState.pendingMessage) {
        val msg = uiState.pendingMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        onDismissMessage()
    }

    val homePlace = remember(savedPlaces) {
        savedPlaces.firstOrNull {
            it.category.equals("Casa", ignoreCase = true) ||
                it.name.equals("Casa", ignoreCase = true)
        }
    }
    val workPlace = remember(savedPlaces) {
        savedPlaces.firstOrNull {
            it.category.equals("Trabajo", ignoreCase = true) ||
                it.name.equals("Trabajo", ignoreCase = true)
        }
    }

    val isRouteActive = uiState.destination != null && !uiState.isCrosshairMode
    val isRoutePreview = isRouteActive && !uiState.isNavigating
    val isDrivingNavigation = isRouteActive && uiState.isNavigating
    val is3dActive = isDrivingNavigation && uiState.routeResult != null && uiState.isFollowingGps

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { _ ->
        Box(modifier = Modifier.fillMaxSize()) {
            when (val init = uiState.initState) {
                is OfflineInitState.Ready -> {
                    MapsforgeMapView(
                        mapFile = init.mapFile,
                        isNightMode = uiState.isNightMode,
                        is3dPerspective = is3dActive,
                        cursorPosition = uiState.cursorPosition,
                        isFollowingGps = uiState.isFollowingGps,
                        isNavigating = uiState.isNavigating,
                        manualOrigin = uiState.manualOrigin,
                        destination = uiState.destination,
                        routeResult = uiState.routeResult,
                        activeStepIndex = uiState.activeStepIndex,
                        savedPlaces = savedPlaces,
                        potholes = potholes,
                        focusTarget = uiState.mapFocusRequest,
                        zoomCommandNonce = zoomCommandNonce,
                        zoomDelta = zoomDelta,
                        isCrosshairMode = uiState.isCrosshairMode,
                        onLongPressCoordinate = { lat, lon ->
                            onSelectDestination(lat, lon, null)
                        },
                        onMapCenterChanged = { lat, lon ->
                            mapCenterLat = lat
                            mapCenterLon = lon
                        },
                        onUserPanMap = onUserPanMap,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                is OfflineInitState.Preparing -> {
                    PreparingOfflineOverlay(
                        stepLabel = init.stepLabel,
                        progress = init.progress
                    )
                }

                is OfflineInitState.Error -> {
                    ErrorOfflineOverlay(
                        message = init.message,
                        onRetry = onRetryInit
                    )
                }
            }

            // Crosshair reticle when picking an unmarked location on the map
            if (uiState.isCrosshairMode && uiState.initState is OfflineInitState.Ready) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                        border = BorderStroke(2.5.dp, MaterialTheme.colorScheme.primary),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                AppIcons.GpsFixed,
                                contentDescription = "Mira de punto",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                }
            }

            // TOP CHROME: Show floating menu in browse and full-route preview; unobstructed full-bleed map during driving navigation
            if (!isDrivingNavigation) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .statusBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        tonalElevation = 6.dp,
                        shadowElevation = 6.dp,
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.size(48.dp)
                    ) {
                        IconButton(
                            onClick = { onShowMenuSheet(true) },
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("waze_menu_button")
                        ) {
                            Icon(
                                Icons.Default.Menu,
                                contentDescription = "Menú principal",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    if (!uiState.hasLocationPermission) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            tonalElevation = 4.dp,
                            shadowElevation = 4.dp,
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                            modifier = Modifier.clickable {
                                locationPermissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = AppIcons.GpsOff,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Activar GPS",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            // RIGHT FLOATING MINI CONTROLS (neatly tucked at top-right over unobstructed map)
            if (uiState.initState is OfflineInitState.Ready) {
                Column(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(
                            top = 10.dp,
                            end = 14.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (isDrivingNavigation) {
                        Surface(
                            shape = CircleShape,
                            tonalElevation = 6.dp,
                            shadowElevation = 6.dp,
                            color = if (uiState.isVoiceEnabled) MaterialTheme.colorScheme.surface
                            else MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.size(48.dp)
                        ) {
                            IconButton(
                                onClick = onToggleVoice,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("voice_toggle_button")
                            ) {
                                Icon(
                                    imageVector = if (uiState.isVoiceEnabled) AppIcons.VolumeUp else AppIcons.VolumeOff,
                                    contentDescription = if (uiState.isVoiceEnabled) "Silenciar voz de guía" else "Activar voz de guía",
                                    tint = if (uiState.isVoiceEnabled) MaterialTheme.colorScheme.onSurface
                                    else MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }

                        Surface(
                            shape = CircleShape,
                            tonalElevation = 6.dp,
                            shadowElevation = 6.dp,
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.size(48.dp)
                        ) {
                            IconButton(
                                onClick = onToggleNightMode,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("night_mode_button")
                            ) {
                                Icon(
                                    imageVector = if (uiState.isNightMode) AppIcons.LightMode else AppIcons.DarkMode,
                                    contentDescription = "Modo día o noche",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        Surface(
                            shape = CircleShape,
                            tonalElevation = 6.dp,
                            shadowElevation = 6.dp,
                            color = Color(0xFFF59E0B),
                            border = BorderStroke(2.dp, Color.White),
                            modifier = Modifier.size(48.dp)
                        ) {
                            IconButton(
                                onClick = onReportPotholeAtGps,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("report_pothole_drive_button")
                            ) {
                                Icon(
                                    imageVector = AppIcons.Warning,
                                    contentDescription = "Marcar túmulo",
                                    tint = Color(0xFF111827),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        if (!uiState.isFollowingGps) {
                            Surface(
                                shape = CircleShape,
                                tonalElevation = 6.dp,
                                shadowElevation = 6.dp,
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.size(48.dp)
                            ) {
                                IconButton(
                                    onClick = onCenterMyLocation,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .testTag("recenter_route_button")
                                ) {
                                    Icon(
                                        AppIcons.MyLocation,
                                        contentDescription = "Centrar en mi vehículo",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    } else {
                        Surface(
                            shape = CircleShape,
                            tonalElevation = 6.dp,
                            shadowElevation = 5.dp,
                            color = if (uiState.isNightMode) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surface
                        ) {
                            IconButton(
                                onClick = onToggleNightMode,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("night_mode_button")
                            ) {
                                Icon(
                                    imageVector = if (uiState.isNightMode) AppIcons.LightMode else AppIcons.DarkMode,
                                    contentDescription = "Modo día o noche",
                                    tint = if (uiState.isNightMode) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            tonalElevation = 6.dp,
                            shadowElevation = 5.dp,
                            color = MaterialTheme.colorScheme.surface
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                IconButton(
                                    onClick = {
                                        zoomDelta = 1
                                        zoomCommandNonce++
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("zoom_in_button")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = "Acercar mapa")
                                }
                                HorizontalDivider(modifier = Modifier.width(30.dp))
                                IconButton(
                                    onClick = {
                                        zoomDelta = -1
                                        zoomCommandNonce++
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("zoom_out_button")
                                ) {
                                    Icon(AppIcons.Remove, contentDescription = "Alejar mapa")
                                }
                            }
                        }
                    }
                }
            }

            // BOTTOM SECTION
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val arrivalShareTitle = stringResource(R.string.arrival_share_title)
                AnimatedVisibility(
                    visible = uiState.arrivalSharePrompt != null && !uiState.isCrosshairMode,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    val prompt = uiState.arrivalSharePrompt
                    if (prompt != null) {
                        ArrivalShareBanner(
                            prompt = prompt,
                            onConfirmShare = {
                                val message = LocationShareFormatter.buildShareMessage(
                                    label = prompt.destinationLabel,
                                    latitude = prompt.latitude,
                                    longitude = prompt.longitude
                                )
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "$arrivalShareTitle: ${prompt.destinationLabel}")
                                    putExtra(Intent.EXTRA_TEXT, message)
                                }
                                val chooser = Intent.createChooser(sendIntent, arrivalShareTitle)
                                runCatching { context.startActivity(chooser) }
                                onDismissArrivalShare()
                            },
                            onDismiss = onDismissArrivalShare
                        )
                    }
                }

                when {
                    uiState.isCrosshairMode -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            CrosshairPickerBar(
                                target = uiState.crosshairTarget,
                                centerLat = mapCenterLat,
                                centerLon = mapCenterLon,
                                onSetDestination = { onSelectDestination(mapCenterLat, mapCenterLon, null) },
                                onSetOrigin = { onSelectOrigin(mapCenterLat, mapCenterLon, null) },
                                onConfirmHomeOrWork = { isWork ->
                                    onSaveCrosshairHomeOrWork(mapCenterLat, mapCenterLon, isWork)
                                },
                                onUseGpsForHomeOrWork = { isWork ->
                                    onSaveCurrentGpsHomeOrWork(isWork)
                                },
                                onConfirmPothole = {
                                    onSaveCrosshairPothole(mapCenterLat, mapCenterLon)
                                },
                                onUseGpsForPothole = onReportPotholeAtGps,
                                onCancel = onToggleCrosshairMode
                            )
                        }
                    }

                    isRoutePreview -> {
                        WazeRoutePreviewSheet(
                            uiState = uiState,
                            onStartTrip = onStartNavigation,
                            onRetryRoute = onCalculateRoute,
                            onChangeDestination = { onShowSearchSheet(true) },
                            onOpenMenu = { onShowMenuSheet(true) },
                            onToggleProfile = onToggleProfile,
                            onShowSteps = { onShowStepsSheet(true) },
                            onUseSanSalvadorOrigin = onUseSanSalvadorOrigin,
                            onPickOriginOnMap = onToggleCrosshairMode,
                            onCancelRoute = onClearRoute
                        )
                    }

                    isDrivingNavigation -> {
                        // Waze Drive HUD row above compact bottom bar: Speedometer (left) + Street pill (center) + Exit (right)
                        val speedKmh = ((uiState.gpsPosition?.speedMps ?: 0f) * 3.6f).roundToInt().coerceAtLeast(0)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 600.dp)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            // Speedometer circle (bottom-left like Waze screenshot)
                            Surface(
                                shape = CircleShape,
                                color = Color(0xFF2B313B),
                                border = BorderStroke(2.5.dp, Color(0xFF475569)),
                                shadowElevation = 6.dp,
                                modifier = Modifier.size(60.dp)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = speedKmh.toString(),
                                        color = Color.White,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        lineHeight = 18.sp
                                    )
                                    Text(
                                        text = "km/h",
                                        color = Color(0xFFCBD5E1),
                                        fontSize = 10.sp,
                                        lineHeight = 11.sp
                                    )
                                }
                            }

                            // Center floating current street pill (like "15 Calle Poniente" in screenshot)
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.surface,
                                shadowElevation = 6.dp,
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .padding(horizontal = 10.dp)
                                    .clip(RoundedCornerShape(50))
                                    .clickable {
                                        if (uiState.routeError != null) {
                                            onUseSanSalvadorOrigin()
                                        } else {
                                            onToggleProfile()
                                        }
                                    }
                            ) {
                                Text(
                                    text = when {
                                        uiState.routeError != null -> "Sin GPS • Toca: desde San Salvador"
                                        !uiState.currentRoadName.isNullOrBlank() -> uiState.currentRoadName
                                        else -> uiState.destination?.label ?: "Ruta Offline"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                                )
                            }

                            // Right HUD controls: small circular Wrong-Way ("Sentido contrario") + yellow Exit button
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (uiState.routeResult != null) {
                                    Surface(
                                        shape = RoundedCornerShape(24.dp),
                                        color = Color(0xFFDC2626),
                                        border = BorderStroke(2.dp, Color.White),
                                        shadowElevation = 6.dp,
                                        modifier = Modifier
                                            .height(48.dp)
                                            .clip(RoundedCornerShape(24.dp))
                                            .clickable(onClick = onReportWrongWay)
                                            .minimumInteractiveComponentSize()
                                            .testTag("wrong_way_button")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(
                                                AppIcons.DoNotDisturbOn,
                                                contentDescription = "Reportar sentido contrario",
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = "Sentido\ncontrario",
                                                color = Color.White,
                                                fontSize = 10.sp,
                                                lineHeight = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }

                                Surface(
                                    shape = CircleShape,
                                    color = Color(0xFFFACC15),
                                    shadowElevation = 6.dp,
                                    modifier = Modifier.size(54.dp)
                                ) {
                                    IconButton(
                                        onClick = onClearRoute,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .testTag("clear_destination_button")
                                    ) {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = "Finalizar ruta",
                                            tint = Color(0xFF1A2230),
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Compact Waze ETA Bottom Bar (identical layout to screenshot: Search | ETA & time/km | Options)
                        WazeCompactDriveBottomBar(
                            uiState = uiState,
                            onOpenSearch = { onShowSearchSheet(true) },
                            onOpenRouteOptions = { onShowRouteOptionsSheet(true) },
                            onUseSanSalvadorOrigin = onUseSanSalvadorOrigin,
                            onPickOriginOnMap = onToggleCrosshairMode
                        )
                    }

                    uiState.initState is OfflineInitState.Ready -> {
                        // Browse/Idle state: Floating Recenter + Blue Vehículo pill + Waze ¿Adónde vas? sheet
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 600.dp)
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                tonalElevation = 8.dp,
                                shadowElevation = 6.dp,
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .size(50.dp)
                            ) {
                                IconButton(
                                    onClick = {
                                        if (!uiState.hasLocationPermission) {
                                            locationPermissionLauncher.launch(
                                                arrayOf(
                                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                                )
                                            )
                                        } else {
                                            onCenterMyLocation()
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .testTag("my_location_button")
                                ) {
                                    Icon(
                                        imageVector = if (uiState.isFollowingGps) AppIcons.GpsFixed else AppIcons.MyLocation,
                                        contentDescription = "Centrar en mi ubicación",
                                        tint = if (uiState.isFollowingGps && uiState.gpsPosition != null) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(50),
                                shadowElevation = 6.dp,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .clip(RoundedCornerShape(50))
                                    .clickable(onClick = onToggleProfile)
                                    .minimumInteractiveComponentSize()
                                    .testTag("waze_vehicle_pill")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (uiState.selectedProfile == RouteProfile.CAR) {
                                            AppIcons.DirectionsCar
                                        } else {
                                            AppIcons.DirectionsWalk
                                        },
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (uiState.selectedProfile == RouteProfile.CAR) "Vehículo" else "A pie",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(Modifier.width(2.dp))
                                    Icon(
                                        Icons.Default.KeyboardArrowDown,
                                        contentDescription = "Cambiar modo",
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(50),
                                shadowElevation = 6.dp,
                                color = Color(0xFFF59E0B),
                                border = BorderStroke(1.5.dp, Color.White),
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .clip(RoundedCornerShape(50))
                                    .clickable(onClick = onReportPotholeAtGps)
                                    .minimumInteractiveComponentSize()
                                    .testTag("report_pothole_browse_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Warning,
                                        contentDescription = "Marcar túmulo",
                                        tint = Color(0xFF111827),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = "Túmulo",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF111827)
                                    )
                                }
                            }
                        }

                        WazeSearchBottomSheet(
                            homePlace = homePlace,
                            workPlace = workPlace,
                            historyCount = routeHistory.size,
                            onOpenSearch = { onShowSearchSheet(true) },
                            onPasteLinkClick = {
                                val clip = clipboard.getText()?.text
                                if (!clip.isNullOrBlank()) {
                                    onPasteIncomingText(clip)
                                } else {
                                    onShowSearchSheet(true)
                                }
                            },
                            onOpenHistory = { onShowHistorySheet(true) },
                            onOpenCrosshair = onToggleCrosshairMode,
                            onOpenSaved = onOpenSavedPlaces,
                            onQuickHomeOrWork = onHomeOrWorkQuickClick,
                            onSelectHomeOrWork = onStartSelectHomeOrWork
                        )
                    }
                }
            }

            WazeVerticalMenuDrawer(
                visible = uiState.showMenuSheet,
                isNightMode = uiState.isNightMode,
                isAutoNightMode = uiState.isAutoNightMode,
                savedCount = savedPlaces.size,
                historyCount = routeHistory.size,
                blockedTurnsCount = blockedTurns.size,
                potholesCount = potholes.size,
                hasHome = homePlace != null,
                hasWork = workPlace != null,
                onDismiss = { onShowMenuSheet(false) },
                onOpenSaved = {
                    onShowMenuSheet(false)
                    onOpenSavedPlaces()
                },
                onOpenHistory = { onShowHistorySheet(true) },
                onOpenBlockedTurns = { onShowBlockedTurnsSheet(true) },
                onReportPotholeCrosshair = onStartReportPotholeCrosshair,
                onOpenPotholes = { onShowPotholesSheet(true) },
                onSelectHome = { onStartSelectHomeOrWork(false) },
                onSelectWork = { onStartSelectHomeOrWork(true) },
                onEnableCrosshair = {
                    onShowMenuSheet(false)
                    onToggleCrosshairMode()
                },
                onToggleNightMode = onToggleNightMode,
                onCenterGps = {
                    onShowMenuSheet(false)
                    onCenterMyLocation()
                },
                onOpenReleaseNotes = onOpenReleaseNotes,
                onExportBackupClick = {
                    onShowMenuSheet(false)
                    onExportBackupClick()
                },
                onImportBackupClick = {
                    onShowMenuSheet(false)
                    onImportBackupClick()
                },
                updateUiState = updateUiState,
                isCheckingUpdate = isCheckingUpdate,
                manualUpdateStatusText = manualUpdateStatusText,
                onCheckForUpdatesClick = onCheckForUpdatesClick,
                onStartAvailableUpdateClick = onStartAvailableUpdateClick
            )
        }
    }

    if (uiState.showSearchSheet) {
        LocationInputSheet(
            savedPlaces = savedPlaces,
            searchedLocations = searchedLocations,
            routeHistory = routeHistory,
            query = uiState.searchQuery,
            offlineSearchResults = uiState.offlineSearchResults,
            isIndexingOfflinePlaces = uiState.isIndexingOfflinePlaces,
            indexedPlacesCount = uiState.indexedPlacesCount,
            onQueryChanged = onSearchQueryChanged,
            onDismiss = { onShowSearchSheet(false) },
            onSelectDestination = { lat, lon, label ->
                onSelectDestination(lat, lon, label)
            },
            onSelectSearchedDestination = onSelectSearchedDestination,
            onOpenHistoryItem = onOpenHistoryItem,
            onDeleteSearchedLocation = onDeleteSearchedLocation,
            onDeleteHistoryItem = onDeleteHistoryItem,
            onSelectOrigin = { lat, lon, label ->
                onSelectOrigin(lat, lon, label)
            },
            onUseGpsOrigin = onUseGpsOrigin
        )
    }

    if (uiState.showReleaseNotesDialog) {
        ReleaseNotesDialog(
            versionName = OfflineNavigationController.APP_RELEASE_VERSION,
            isNightMode = uiState.isNightMode,
            onDismiss = onDismissReleaseNotes
        )
    }

    if (uiState.showRouteOptionsSheet && uiState.destination != null) {
        WazeRouteOptionsBottomSheet(
            uiState = uiState,
            blockedTurnsCount = blockedTurns.size,
            onDismiss = { onShowRouteOptionsSheet(false) },
            onSelectProfile = { profile ->
                onShowRouteOptionsSheet(false)
                onSelectProfile(profile)
            },
            onShowSteps = { onShowStepsSheet(true) },
            onSavePlace = { onShowSaveDialog(true) },
            onReportWrongWay = {
                onShowRouteOptionsSheet(false)
                onReportWrongWay()
            },
            onOpenBlockedTurns = { onShowBlockedTurnsSheet(true) },
            onRecalculate = {
                onShowRouteOptionsSheet(false)
                onCalculateRoute()
            },
            onClearRoute = {
                onShowRouteOptionsSheet(false)
                onClearRoute()
            }
        )
    }

    if (uiState.showStepsSheet && uiState.routeResult != null) {
        ModalBottomSheet(
            onDismissRequest = { onShowStepsSheet(false) },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            KeepScreenOnEffect()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 20.dp)
            ) {
                Text(
                    text = "Instrucciones de ruta (${uiState.routeResult.profile.label})",
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = "${MainViewModel.formatDistance(uiState.routeResult.totalDistanceMeters)} • ${MainViewModel.formatDuration(uiState.routeResult.totalTimeMillis)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(10.dp))
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(uiState.routeResult.steps, key = { it.index }) { step ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onFocusStep(step.lat, step.lon) }
                                .minimumInteractiveComponentSize()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = signToIcon(step.sign),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = step.instructionText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                if (step.distanceMeters > 0) {
                                    Text(
                                        text = MainViewModel.formatDistance(step.distanceMeters),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                    if (uiState.routeResult.offRoadTailMeters > 25.0) {
                        item {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.tertiaryContainer
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Últimos ${uiState.routeResult.offRoadTailMeters.roundToInt()} m fuera de vía mapeada: sigue la línea punteada ámbar hasta el pin exacto.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (uiState.showSaveDialog && uiState.destination != null) {
        SavePlaceDialog(
            initialName = uiState.destination.label,
            latitude = uiState.destination.latitude,
            longitude = uiState.destination.longitude,
            onDismiss = { onShowSaveDialog(false) },
            onSave = onSavePlace
        )
    }

    if (uiState.showBlockedTurnsSheet) {
        WazeBlockedTurnsBottomSheet(
            blockedTurns = blockedTurns,
            onDismiss = { onShowBlockedTurnsSheet(false) },
            onDeleteTurn = onDeleteBlockedTurn,
            onClearAll = onClearBlockedTurns
        )
    }

    if (uiState.showPotholesSheet) {
        WazePotholesBottomSheet(
            potholes = potholes,
            onDismiss = { onShowPotholesSheet(false) },
            onAddWithCrosshair = onStartReportPotholeCrosshair,
            onFocusPothole = onFocusPothole,
            onDeletePothole = onDeletePothole,
            onClearAll = onClearPotholes
        )
    }

    if (uiState.showHistorySheet) {
        WazeRouteHistoryBottomSheet(
            routeHistory = routeHistory,
            searchedLocations = searchedLocations,
            onDismiss = { onShowHistorySheet(false) },
            onOpenHistoryItem = onOpenHistoryItem,
            onDeleteHistoryItem = onDeleteHistoryItem,
            onClearHistory = onClearRouteHistory,
            onOpenSearchedLocation = { item ->
                onShowHistorySheet(false)
                onSelectSearchedDestination(
                    item.latitude,
                    item.longitude,
                    item.name,
                    item.category,
                    item.subtitle,
                    item.searchQuery
                )
            },
            onDeleteSearchedLocation = onDeleteSearchedLocation,
            onClearSearchedLocations = onClearSearchedLocations
        )
    }
}

@Composable
private fun WazeCompactDriveBottomBar(
    uiState: MainUiState,
    onOpenSearch: () -> Unit,
    onOpenRouteOptions: () -> Unit,
    onUseSanSalvadorOrigin: () -> Unit,
    onPickOriginOnMap: () -> Unit
) {
    val route = uiState.routeResult
    val shownDist = if (uiState.remainingDistanceMeters > 0) {
        uiState.remainingDistanceMeters
    } else {
        route?.totalDistanceMeters ?: 0.0
    }
    val shownTime = if (uiState.remainingTimeMillis > 0) {
        uiState.remainingTimeMillis
    } else {
        route?.totalTimeMillis ?: 0L
    }

    Surface(
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 10.dp,
        shadowElevation = 14.dp,
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(top = 8.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .width(40.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.outline)
            )
            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Left circular Search button (matches Waze bottom-left magnifying glass)
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.size(48.dp)
                ) {
                    IconButton(
                        onClick = onOpenSearch,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("drive_search_button")
                    ) {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = "Buscar otro destino",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // Center compact ETA + duration & distance
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp)
                        .clickable(enabled = route != null) { onOpenRouteOptions() },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    when {
                        uiState.isRouting -> {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Trazando ruta…",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        uiState.routeError != null -> {
                            Text(
                                text = "Esperando origen",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilledTonalButton(
                                    onClick = onUseSanSalvadorOrigin,
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Text("Desde San Salvador", fontSize = 12.sp)
                                }
                                OutlinedButton(
                                    onClick = onPickOriginOnMap,
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Text("Fijar", fontSize = 12.sp)
                                }
                            }
                        }
                        route != null -> {
                            Text(
                                text = MainViewModel.formatClockEta(shownTime),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${MainViewModel.formatDuration(shownTime)}  •  ${MainViewModel.formatDistance(shownDist)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Right circular Route Options button (matches Waze bottom-right split-route icon)
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.size(48.dp)
                ) {
                    IconButton(
                        onClick = onOpenRouteOptions,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("drive_route_options_button")
                    ) {
                        Icon(
                            AppIcons.AltRoute,
                            contentDescription = "Opciones de ruta",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WazeRoutePreviewSheet(
    uiState: MainUiState,
    onStartTrip: () -> Unit,
    onRetryRoute: () -> Unit,
    onChangeDestination: () -> Unit,
    onOpenMenu: () -> Unit,
    onToggleProfile: () -> Unit,
    onShowSteps: () -> Unit,
    onUseSanSalvadorOrigin: () -> Unit,
    onPickOriginOnMap: () -> Unit,
    onCancelRoute: () -> Unit
) {
    val dest = uiState.destination ?: return
    val route = uiState.routeResult
    val scheme = MaterialTheme.colorScheme

    Surface(
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        tonalElevation = 10.dp,
        shadowElevation = 16.dp,
        color = scheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp)
            .testTag("route_preview_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(top = 10.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(42.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(scheme.outline)
                    .align(Alignment.CenterHorizontally)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Vista previa de ruta",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = scheme.primary
                    )
                    Text(
                        text = dest.label,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val originText = uiState.manualOrigin?.label ?: "Desde tu ubicación GPS"
                    val viaText = dest.nearestRoad?.takeIf { it.isNotBlank() }?.let { " • Por $it" }.orEmpty()
                    Text(
                        text = "$originText$viaText",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onCancelRoute,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("cancel_preview_button")
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Cerrar ruta",
                        tint = scheme.onSurfaceVariant
                    )
                }
            }

            when {
                uiState.isRouting -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = scheme.surfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Trazando ruta completa sin internet…",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.onSurface
                            )
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                }

                uiState.routeError != null -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = scheme.errorContainer.copy(alpha = 0.75f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = uiState.routeError,
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onErrorContainer
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilledTonalButton(
                                    onClick = onUseSanSalvadorOrigin,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(40.dp)
                                ) {
                                    Text("Desde San Salvador", fontSize = 12.sp, maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = onPickOriginOnMap,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(40.dp)
                                ) {
                                    Text("Fijar inicio", fontSize = 12.sp, maxLines = 1)
                                }
                            }
                        }
                    }
                }

                route != null -> {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = scheme.primaryContainer.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, scheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = MainViewModel.formatDuration(route.totalTimeMillis),
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = scheme.primary
                                )
                                Text(
                                    text = "${MainViewModel.formatDistance(route.totalDistanceMeters)} • Llegas ${MainViewModel.formatClockEta(route.totalTimeMillis)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = scheme.onSurface
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = scheme.surface,
                                    border = BorderStroke(1.dp, scheme.outline),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .clickable(onClick = onToggleProfile)
                                        .minimumInteractiveComponentSize()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (uiState.selectedProfile == RouteProfile.CAR) {
                                                AppIcons.DirectionsCar
                                            } else {
                                                AppIcons.DirectionsWalk
                                            },
                                            contentDescription = "Cambiar vehículo o a pie",
                                            tint = scheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = if (uiState.selectedProfile == RouteProfile.CAR) "Carro" else "A pie",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = scheme.onSurface
                                        )
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = scheme.surface,
                                    border = BorderStroke(1.dp, scheme.outline),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .clickable(onClick = onShowSteps)
                                        .minimumInteractiveComponentSize()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.List,
                                            contentDescription = "Ver pasos de la ruta",
                                            tint = scheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "${route.steps.size}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = scheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Primary Waze Start Trip button
            Button(
                onClick = { if (route != null) onStartTrip() else onRetryRoute() },
                enabled = !uiState.isRouting,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = scheme.primary,
                    contentColor = scheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("start_trip_button")
            ) {
                Icon(
                    imageVector = if (route != null) AppIcons.Directions else Icons.Default.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (route != null) "Iniciar viaje" else "Calcular ruta",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            // Secondary row: Cambiar destino | Ir al menú
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onChangeDestination,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("change_destination_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Cambiar destino",
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                FilledTonalButton(
                    onClick = onOpenMenu,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("preview_menu_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Menu,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Ir al menú",
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WazeRouteOptionsBottomSheet(
    uiState: MainUiState,
    blockedTurnsCount: Int,
    onDismiss: () -> Unit,
    onSelectProfile: (RouteProfile) -> Unit,
    onShowSteps: () -> Unit,
    onSavePlace: () -> Unit,
    onReportWrongWay: () -> Unit,
    onOpenBlockedTurns: () -> Unit,
    onRecalculate: () -> Unit,
    onClearRoute: () -> Unit
) {
    val dest = uiState.destination ?: return
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        KeepScreenOnEffect()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = dest.label,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = CoordinateParser.formatCoordinates(dest.latitude, dest.longitude),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))

            MenuActionRow(
                icon = Icons.AutoMirrored.Filled.List,
                title = "Ver pasos (${uiState.routeResult?.steps?.size ?: 0})",
                subtitle = "Lista completa de giros y calles",
                onClick = onShowSteps
            )
            MenuActionRow(
                icon = AppIcons.DoNotDisturbOn,
                title = "Reportar sentido contrario y desviar",
                subtitle = "Bloquea este tramo localmente y recalcula otra vía",
                onClick = onReportWrongWay
            )
            MenuActionRow(
                icon = AppIcons.BookmarkBorder,
                title = "Guardar lugar offline",
                subtitle = "Guarda como Casa, Trabajo o punto favorito",
                onClick = onSavePlace
            )
            MenuActionRow(
                icon = if (uiState.selectedProfile == RouteProfile.CAR) {
                    AppIcons.DirectionsWalk
                } else {
                    AppIcons.DirectionsCar
                },
                title = if (uiState.selectedProfile == RouteProfile.CAR) {
                    "Cambiar a ruta A pie"
                } else {
                    "Cambiar a ruta en Carro / Moto"
                },
                subtitle = "Modo actual: ${uiState.selectedProfile.label}",
                onClick = {
                    val next = if (uiState.selectedProfile == RouteProfile.CAR) {
                        RouteProfile.FOOT
                    } else {
                        RouteProfile.CAR
                    }
                    onSelectProfile(next)
                }
            )
            MenuActionRow(
                icon = AppIcons.DoNotDisturbOn,
                title = "Calles en sentido contrario ($blockedTurnsCount)",
                subtitle = "Ver o quitar giros bloqueados guardados",
                onClick = onOpenBlockedTurns
            )
            MenuActionRow(
                icon = Icons.Default.Refresh,
                title = "Recalcular ruta",
                subtitle = "Volver a trazar desde tu posición actual",
                onClick = onRecalculate
            )

            Spacer(Modifier.height(4.dp))
            Button(
                onClick = onClearRoute,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
            ) {
                Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Finalizar ruta")
            }
        }
    }
}

@Composable
private fun WazeSearchBottomSheet(
    homePlace: SavedPlaceEntity?,
    workPlace: SavedPlaceEntity?,
    historyCount: Int,
    onOpenSearch: () -> Unit,
    onPasteLinkClick: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenCrosshair: () -> Unit,
    onOpenSaved: () -> Unit,
    onQuickHomeOrWork: (Boolean) -> Unit,
    onSelectHomeOrWork: (Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        tonalElevation = 10.dp,
        shadowElevation = 14.dp,
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(top = 10.dp, bottom = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .width(42.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.outline)
            )
            Spacer(Modifier.height(12.dp))

            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenSearch)
                        .minimumInteractiveComponentSize()
                        .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)
                        .testTag("open_search_bar"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "¿Adónde vas?",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onPasteLinkClick,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("quick_paste_button")
                    ) {
                        Icon(
                            AppIcons.ContentPaste,
                            contentDescription = "Pegar enlace de Google Maps o coordenadas",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                WazeShortcutCard(
                    icon = Icons.Default.Home,
                    title = "Casa",
                    subtitle = if (homePlace != null) "Ir ahora" else "Definir",
                    highlighted = homePlace != null,
                    testTagName = "quick_home_button",
                    onClick = { onQuickHomeOrWork(false) }
                )
                WazeShortcutCard(
                    icon = AppIcons.Work,
                    title = "Trabajo",
                    subtitle = if (workPlace != null) "Ir ahora" else "Definir",
                    highlighted = workPlace != null,
                    testTagName = "quick_work_button",
                    onClick = { onQuickHomeOrWork(true) }
                )
                WazeShortcutCard(
                    icon = AppIcons.AddLocationAlt,
                    title = "Seleccionar Casa",
                    subtitle = if (homePlace != null) "Cambiar" else "En el mapa",
                    testTagName = "select_home_button",
                    onClick = { onSelectHomeOrWork(false) }
                )
                WazeShortcutCard(
                    icon = AppIcons.AddLocationAlt,
                    title = "Seleccionar Trabajo",
                    subtitle = if (workPlace != null) "Cambiar" else "En el mapa",
                    testTagName = "select_work_button",
                    onClick = { onSelectHomeOrWork(true) }
                )
                WazeShortcutCard(
                    icon = AppIcons.ContentPaste,
                    title = "Link Maps",
                    subtitle = "Pegar enlace",
                    onClick = onPasteLinkClick
                )
                WazeShortcutCard(
                    icon = AppIcons.History,
                    title = "Historial",
                    subtitle = if (historyCount > 0) "$historyCount rutas" else "Tus viajes",
                    onClick = onOpenHistory
                )
                WazeShortcutCard(
                    icon = AppIcons.AddLocationAlt,
                    title = "Fijar pin",
                    subtitle = "En el mapa",
                    onClick = onOpenCrosshair
                )
                WazeShortcutCard(
                    icon = AppIcons.Bookmark,
                    title = "Guardados",
                    subtitle = "Mis rutas",
                    onClick = onOpenSaved
                )
            }
        }
    }
}

@Composable
private fun WazeShortcutCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    highlighted: Boolean = false,
    testTagName: String? = null,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (highlighted) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        modifier = Modifier
            .then(if (testTagName != null) Modifier.testTag(testTagName) else Modifier)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (highlighted) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun WazeVerticalMenuDrawer(
    visible: Boolean,
    isNightMode: Boolean,
    isAutoNightMode: Boolean,
    savedCount: Int,
    historyCount: Int,
    blockedTurnsCount: Int,
    potholesCount: Int,
    hasHome: Boolean,
    hasWork: Boolean,
    onDismiss: () -> Unit,
    onOpenSaved: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenBlockedTurns: () -> Unit,
    onReportPotholeCrosshair: () -> Unit,
    onOpenPotholes: () -> Unit,
    onSelectHome: () -> Unit,
    onSelectWork: () -> Unit,
    onEnableCrosshair: () -> Unit,
    onToggleNightMode: () -> Unit,
    onCenterGps: () -> Unit,
    onOpenReleaseNotes: () -> Unit,
    onExportBackupClick: () -> Unit,
    onImportBackupClick: () -> Unit,
    updateUiState: AppUpdateUiState,
    isCheckingUpdate: Boolean,
    manualUpdateStatusText: String?,
    onCheckForUpdatesClick: () -> Unit,
    onStartAvailableUpdateClick: () -> Unit
) {
    if (visible) {
        BackHandler(onBack = onDismiss)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
            )
        }

        AnimatedVisibility(
            visible = visible,
            enter = slideInHorizontally(initialOffsetX = { -it }) + fadeIn(),
            exit = slideOutHorizontally(targetOffsetX = { -it }) + fadeOut(),
            modifier = Modifier.align(Alignment.CenterStart)
        ) {
            Surface(
                shape = RoundedCornerShape(topEnd = 26.dp, bottomEnd = 26.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 12.dp,
                shadowElevation = 14.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)),
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(0.84f)
                    .widthIn(max = 330.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .testTag("vertical_menu_drawer")
            ) {
                KeepScreenOnEffect()
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 18.dp, end = 8.dp, top = 12.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            val context = LocalContext.current
                            val sigShort = remember(context) {
                                GitHubAppUpdater.getInstalledSignatureShortHex(context)
                            }
                            Text(
                                text = "RutaSV Offline",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (sigShort.isNotBlank()) {
                                    "100% sin internet • v${OfflineNavigationController.APP_RELEASE_VERSION} • Firma $sigShort"
                                } else {
                                    "100% sin internet • Versión ${OfflineNavigationController.APP_RELEASE_VERSION}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("menu_drawer_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Cerrar menú",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MenuActionRow(
                            icon = Icons.Default.Home,
                            title = if (hasHome) "Cambiar punto de Casa" else "Seleccionar Casa",
                            subtitle = "Fija tu casa en el mapa o con tu GPS actual",
                            onClick = onSelectHome
                        )
                        MenuActionRow(
                            icon = AppIcons.Work,
                            title = if (hasWork) "Cambiar punto de Trabajo" else "Seleccionar Trabajo",
                            subtitle = "Fija tu trabajo en el mapa o con tu GPS actual",
                            onClick = onSelectWork
                        )
                        MenuActionRow(
                            icon = AppIcons.Bookmark,
                            title = "Lugares guardados ($savedCount)",
                            subtitle = "Casa, trabajo, fincas y destinos offline",
                            onClick = onOpenSaved
                        )
                        MenuActionRow(
                            icon = AppIcons.History,
                            title = "Historial de rutas ($historyCount)",
                            subtitle = "Destinos anteriores y nombres guardados localmente",
                            onClick = onOpenHistory
                        )
                        MenuActionRow(
                            icon = AppIcons.DoNotDisturbOn,
                            title = "Calles bloqueadas ($blockedTurnsCount)",
                            subtitle = "Giros en sentido contrario aprendidos offline",
                            onClick = onOpenBlockedTurns
                        )
                        MenuActionRow(
                            icon = AppIcons.AddLocationAlt,
                            title = "Elegir punto en el mapa",
                            subtitle = "Marca cualquier terreno o camino rural con la mira",
                            onClick = onEnableCrosshair
                        )
                        MenuActionRow(
                            icon = AppIcons.MyLocation,
                            title = "Centrar en mi GPS",
                            subtitle = "Seguir mi posición automáticamente en la ruta",
                            onClick = onCenterGps
                        )
                        MenuActionRow(
                            icon = if (isNightMode) AppIcons.LightMode else AppIcons.DarkMode,
                            title = if (isNightMode) "Cambiar a mapa de día" else "Cambiar a mapa nocturno",
                            subtitle = if (isAutoNightMode) {
                                "Automático por horario (6:00 a. m. - 6:00 p. m.)"
                            } else {
                                "Modo manual hasta el próximo cambio de horario"
                            },
                            onClick = onToggleNightMode
                        )
                        MenuActionRow(
                            icon = AppIcons.OfflinePin,
                            title = "Novedades (Versión ${OfflineNavigationController.APP_RELEASE_VERSION})",
                            subtitle = "Ver el resumen de lo que se cambió hoy",
                            onClick = onOpenReleaseNotes
                        )
                        MenuActionRow(
                            icon = AppIcons.History,
                            title = "Cargar datos",
                            subtitle = "Restaura tus lugares, rutas y marcas guardadas",
                            onClick = onImportBackupClick
                        )

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !isCheckingUpdate && updateUiState !is AppUpdateUiState.Downloading) {
                                        if (updateUiState is AppUpdateUiState.Available) {
                                            onStartAvailableUpdateClick()
                                        } else {
                                            onCheckForUpdatesClick()
                                        }
                                    }
                                    .minimumInteractiveComponentSize()
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                                    .testTag("menu_check_updates_button"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = when {
                                            isCheckingUpdate -> stringResource(R.string.update_checking_message)
                                            updateUiState is AppUpdateUiState.Available -> stringResource(R.string.update_available_title)
                                            updateUiState is AppUpdateUiState.Downloading -> stringResource(R.string.update_downloading_title)
                                            else -> stringResource(R.string.menu_check_updates)
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    val subtitleText = when {
                                        isCheckingUpdate -> "Consultando última versión disponible…"
                                        updateUiState is AppUpdateUiState.Available ->
                                            "Versión ${updateUiState.update.remoteVersion} disponible"
                                        updateUiState is AppUpdateUiState.Downloading ->
                                            "Descargando versión ${updateUiState.update.remoteVersion}"
                                        !manualUpdateStatusText.isNullOrBlank() -> manualUpdateStatusText
                                        else -> "Versión actual ${OfflineNavigationController.APP_RELEASE_VERSION}"
                                    }
                                    Text(
                                        text = subtitleText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (!manualUpdateStatusText.isNullOrBlank() &&
                                            updateUiState is AppUpdateUiState.Hidden &&
                                            !isCheckingUpdate
                                        ) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                when {
                                    isCheckingUpdate -> {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(22.dp),
                                            strokeWidth = 2.5.dp
                                        )
                                    }
                                    updateUiState is AppUpdateUiState.Available -> {
                                        Button(
                                            onClick = onStartAvailableUpdateClick,
                                            shape = RoundedCornerShape(50),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("menu_update_now_button")
                                        ) {
                                            Text(
                                                text = stringResource(R.string.update_action_now),
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WazeBlockedTurnsBottomSheet(
    blockedTurns: List<BlockedTurnEntity>,
    onDismiss: () -> Unit,
    onDeleteTurn: (Int) -> Unit,
    onClearAll: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        KeepScreenOnEffect()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Calles en sentido contrario",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "La app evita estos giros automáticamente sin internet",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (blockedTurns.isNotEmpty()) {
                    OutlinedButton(
                        onClick = onClearAll,
                        modifier = Modifier.testTag("clear_blocked_turns_button")
                    ) {
                        Text("Limpiar")
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            if (blockedTurns.isEmpty()) {
                Text(
                    text = "Aún no hay giros bloqueados. Si la ruta te manda en sentido contrario, toca el botón rojo circular en el mapa.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(blockedTurns, key = { it.id }) { turn ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    AppIcons.DoNotDisturbOn,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = turn.streetName.ifBlank { "Giro bloqueado" },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = CoordinateParser.formatCoordinates(turn.latitude, turn.longitude),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteTurn(turn.id) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("delete_blocked_turn_${turn.id}")
                                ) {
                                    Icon(
                                        AppIcons.DeleteOutline,
                                        contentDescription = "Quitar bloqueo",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WazePotholesBottomSheet(
    potholes: List<PotholeEntity>,
    onDismiss: () -> Unit,
    onAddWithCrosshair: () -> Unit,
    onFocusPothole: (PotholeEntity) -> Unit,
    onDeletePothole: (Int) -> Unit,
    onClearAll: () -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale("es", "SV")) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        KeepScreenOnEffect()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Túmulos reportados",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Los íconos aparecen solo en zoom normal para mantener el mapa limpio.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (potholes.isNotEmpty()) {
                    OutlinedButton(
                        onClick = onClearAll,
                        modifier = Modifier.testTag("clear_potholes_button")
                    ) {
                        Text("Limpiar")
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = onAddWithCrosshair,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFF59E0B),
                    contentColor = Color(0xFF111827)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("potholes_sheet_add_button")
            ) {
                Icon(AppIcons.Warning, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Marcar nuevo túmulo en el mapa")
            }
            Spacer(Modifier.height(12.dp))
            if (potholes.isEmpty()) {
                Text(
                    text = "Todavía no has marcado túmulos. Toca el botón \"Túmulo\" cuando pases por uno o ubícalo con la mira.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(potholes, key = { it.id }) { pothole ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onFocusPothole(pothole) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    AppIcons.Warning,
                                    contentDescription = null,
                                    tint = Color(0xFFF59E0B),
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = pothole.streetName.ifBlank { "Túmulo en vía" },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${CoordinateParser.formatCoordinates(pothole.latitude, pothole.longitude)} • ${dateFormat.format(Date(pothole.createdAt))}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { onDeletePothole(pothole.id) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("delete_pothole_${pothole.id}")
                                ) {
                                    Icon(
                                        AppIcons.DeleteOutline,
                                        contentDescription = "Quitar túmulo",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WazeRouteHistoryBottomSheet(
    routeHistory: List<RouteHistoryEntity>,
    searchedLocations: List<SearchedLocationEntity>,
    onDismiss: () -> Unit,
    onOpenHistoryItem: (RouteHistoryEntity) -> Unit,
    onDeleteHistoryItem: (Int) -> Unit,
    onClearHistory: () -> Unit,
    onOpenSearchedLocation: (SearchedLocationEntity) -> Unit,
    onDeleteSearchedLocation: (Int) -> Unit,
    onClearSearchedLocations: () -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale("es", "SV")) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        KeepScreenOnEffect()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Historial de rutas y búsquedas",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Todo queda guardado localmente en tu teléfono",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (routeHistory.isNotEmpty()) {
                    OutlinedButton(
                        onClick = onClearHistory,
                        modifier = Modifier.testTag("clear_route_history_button")
                    ) {
                        Text("Limpiar rutas")
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            if (routeHistory.isEmpty() && searchedLocations.isEmpty()) {
                Text(
                    text = "Todavía no hay rutas ni ubicaciones buscadas. Cada destino que traces o busques se guardará aquí automáticamente.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (routeHistory.isNotEmpty()) {
                        item {
                            Text(
                                text = "RUTAS CALCULADAS (${routeHistory.size})",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        items(routeHistory, key = { "sheet_rh_${it.id}" }) { item ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onOpenHistoryItem(item) }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        AppIcons.Directions,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.destinationLabel,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Desde ${item.originLabel} • ${MainViewModel.formatDistance(item.distanceMeters)} • ${dateFormat.format(Date(item.timestamp))}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteHistoryItem(item.id) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            AppIcons.DeleteOutline,
                                            contentDescription = "Eliminar ruta del historial",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (searchedLocations.isNotEmpty()) {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "NOMBRES BUSCADOS GUARDADOS (${searchedLocations.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                                TextButton(onClick = onClearSearchedLocations) {
                                    Text("Limpiar")
                                }
                            }
                        }
                        items(searchedLocations, key = { "sheet_sl_${it.id}" }) { searched ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onOpenSearchedLocation(searched) }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        AppIcons.History,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = searched.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${searched.category} • ${CoordinateParser.formatCoordinates(searched.latitude, searched.longitude)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteSearchedLocation(searched.id) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            AppIcons.DeleteOutline,
                                            contentDescription = "Eliminar búsqueda guardada",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(12.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CrosshairPickerBar(
    target: CrosshairTarget,
    centerLat: Double,
    centerLon: Double,
    onSetDestination: () -> Unit,
    onSetOrigin: () -> Unit,
    onConfirmHomeOrWork: (Boolean) -> Unit,
    onUseGpsForHomeOrWork: (Boolean) -> Unit,
    onConfirmPothole: () -> Unit = {},
    onUseGpsForPothole: () -> Unit = {},
    onCancel: () -> Unit
) {
    val isSettingHome = target == CrosshairTarget.SET_HOME
    val isSettingWork = target == CrosshairTarget.SET_WORK
    val isReportingPothole = target == CrosshairTarget.REPORT_POTHOLE
    Card(
        shape = RoundedCornerShape(24.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when (target) {
                            CrosshairTarget.SET_HOME -> "Fija tu Casa en el mapa"
                            CrosshairTarget.SET_WORK -> "Fija tu Trabajo en el mapa"
                            CrosshairTarget.REPORT_POTHOLE -> "Apunta la mira al túmulo"
                            CrosshairTarget.PICK_POINT -> "Apunta la mira al destino"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = CoordinateParser.formatCoordinates(centerLat, centerLon),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = onCancel) {
                    Icon(Icons.Default.Close, contentDescription = "Cancelar selección")
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when {
                    isReportingPothole -> {
                        Button(
                            onClick = onConfirmPothole,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFF59E0B),
                                contentColor = Color(0xFF111827)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("crosshair_confirm_pothole_button")
                        ) {
                            Icon(AppIcons.Warning, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Guardar túmulo")
                        }
                        OutlinedButton(
                            onClick = onUseGpsForPothole,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("crosshair_gps_pothole_button")
                        ) {
                            Icon(AppIcons.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Mi GPS")
                        }
                    }

                    isSettingHome || isSettingWork -> {
                        Button(
                            onClick = { onConfirmHomeOrWork(isSettingWork) },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("crosshair_confirm_home_work_button")
                        ) {
                            Icon(
                                imageVector = if (isSettingWork) AppIcons.Work else Icons.Default.Home,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (isSettingWork) "Guardar Trabajo" else "Guardar Casa")
                        }
                        OutlinedButton(
                            onClick = { onUseGpsForHomeOrWork(isSettingWork) },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("crosshair_gps_home_work_button")
                        ) {
                            Icon(AppIcons.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Mi GPS")
                        }
                    }

                    else -> {
                        Button(
                            onClick = onSetDestination,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("crosshair_set_destination_button")
                        ) {
                            Icon(AppIcons.Directions, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Ir aquí")
                        }
                        OutlinedButton(
                            onClick = onSetOrigin,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("crosshair_set_origin_button")
                        ) {
                            Text("Usar inicio")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArrivalShareBanner(
    prompt: ArrivalSharePrompt,
    onConfirmShare: () -> Unit,
    onDismiss: () -> Unit
) {
    val progress = (prompt.secondsRemaining.toFloat() / ArrivalSharePrompt.ARRIVAL_SHARE_TIMEOUT_SECONDS.toFloat())
        .coerceIn(0f, 1f)

    Surface(
        shape = RoundedCornerShape(22.dp),
        tonalElevation = 8.dp,
        shadowElevation = 10.dp,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 560.dp)
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .testTag("arrival_share_banner")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = AppIcons.Flag,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.arrival_share_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Llegaste a: ${prompt.destinationLabel}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = "${prompt.secondsRemaining} s",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(50))
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("arrival_share_no_button")
                ) {
                    Text(stringResource(R.string.arrival_share_no))
                }
                Button(
                    onClick = onConfirmShare,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("arrival_share_yes_button")
                ) {
                    Text(stringResource(R.string.arrival_share_yes))
                }
            }
        }
    }
}

@Composable
private fun PreparingOfflineOverlay(stepLabel: String, progress: Float) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
            modifier = Modifier.widthIn(max = 420.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    AppIcons.OfflinePin,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(52.dp)
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Preparando mapa de El Salvador",
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stepLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(16.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(50))
                )
            }
        }
    }
}

@Composable
private fun ErrorOfflineOverlay(message: String, onRetry: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.widthIn(max = 420.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Error al inicializar mapa offline",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.error
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(16.dp))
                Button(onClick = onRetry) {
                    Text("Reintentar")
                }
            }
        }
    }
}

private fun signToIcon(sign: Int): ImageVector = when (sign) {
    Instruction.TURN_LEFT -> AppIcons.TurnLeft
    Instruction.TURN_SLIGHT_LEFT, Instruction.KEEP_LEFT -> AppIcons.TurnSlightLeft
    Instruction.TURN_SHARP_LEFT -> AppIcons.TurnSharpLeft
    Instruction.TURN_RIGHT -> AppIcons.TurnRight
    Instruction.TURN_SLIGHT_RIGHT, Instruction.KEEP_RIGHT -> AppIcons.TurnSlightRight
    Instruction.TURN_SHARP_RIGHT -> AppIcons.TurnSharpRight
    Instruction.USE_ROUNDABOUT, Instruction.LEAVE_ROUNDABOUT -> AppIcons.RoundaboutRight
    Instruction.U_TURN_LEFT, Instruction.U_TURN_RIGHT, Instruction.U_TURN_UNKNOWN -> AppIcons.UTurnLeft
    Instruction.FINISH -> AppIcons.Flag
    else -> AppIcons.Straight
}
