package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.filled.Info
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ElSalvadorPlaces
import com.example.data.local.OfflineBackupManager
import com.example.data.local.RouteHistoryEntity
import com.example.data.local.SavedPlaceEntity
import com.example.data.local.SearchedLocationEntity
import com.example.map.ActiveRoadAlert
import com.example.map.OfflineInitState
import com.example.map.OfflineRouteResult
import com.example.map.OsmAlertType
import com.example.map.RouteProfile
import com.example.map.RouteStep
import com.example.navigation.OfflineNavigationController
import com.example.ui.ArrivalSharePrompt
import com.example.ui.CrosshairTarget
import com.example.ui.MainUiState
import com.example.ui.MainViewModel
import com.example.ui.components.AppInfoDialog
import com.example.ui.components.BookmarkCartoonIcon
import com.example.ui.components.CalendarEventsDialog
import com.example.ui.components.ClipboardCartoonIcon
import com.example.ui.components.CompassCartoonIcon
import com.example.ui.components.ContactsPickerDialog
import com.example.ui.components.GearCartoonIcon
import com.example.ui.components.KeepScreenOnEffect
import com.example.ui.components.LocationInputSheet
import com.example.ui.components.MapPinCartoonIcon
import com.example.ui.components.MapsforgeMapView
import com.example.ui.components.MotoCartoonIcon
import com.example.ui.components.NicknameEditorDialog
import com.example.ui.components.ParkCartoonIcon
import com.example.ui.components.PlayfulMenuIcon
import com.example.ui.components.ReleaseNotesDialog
import com.example.ui.components.ClassicMenuActionPillsRow
import com.example.ui.components.RutaSvDockTab
import com.example.ui.components.RutaSvFloatingDock
import com.example.ui.components.SavePlaceDialog
import com.example.ui.components.SparkleStarCartoonIcon
import com.example.ui.components.VibrantIconBadge
import com.example.ui.components.rutaSvClassicMenuSections
import com.example.ui.theme.AppIcons
import com.example.update.AppUpdateUiState
import com.example.update.GitHubAppUpdater
import com.example.util.CoordinateParseResult
import com.example.util.CoordinateParser
import com.example.util.GoogleMapsLinkResolver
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
    routeHistory: List<RouteHistoryEntity>,
    searchedLocations: List<SearchedLocationEntity>,
    onPermissionResult: (Boolean) -> Unit,
    onOpenSavedPlaces: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onShowSearchSheet: (Boolean) -> Unit,
    onShowMenuSheet: (Boolean) -> Unit,
    onShowRouteOptionsSheet: (Boolean) -> Unit,
    onShowStepsSheet: (Boolean) -> Unit,
    onShowSaveDialog: (Boolean) -> Unit,
    onShowHistorySheet: (Boolean) -> Unit,
    onToggleNightMode: () -> Unit,
    onToggleVoice: () -> Unit,
    onToggleCrosshairMode: () -> Unit,
    onHomeOrWorkQuickClick: (Boolean) -> Unit,
    onStartSelectHomeOrWork: (Boolean) -> Unit,
    onSaveCrosshairHomeOrWork: (Double, Double, Boolean) -> Unit,
    onSaveCurrentGpsHomeOrWork: (Boolean) -> Unit,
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
    onSelectAlternativeRoute: (Int) -> Unit = {},
    onStartNavigation: () -> Unit,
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
    onSaveUserNickname: (String) -> Unit = {},
    onStartAddStopOnMap: () -> Unit = {},
    onAddIntermediateStop: (Double, Double, String?) -> Unit = { _, _, _ -> },
    onRemoveIntermediateStop: (Int) -> Unit = {},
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
    var showAppInfoDialog by remember { mutableStateOf(false) }
    var showNicknameDialog by remember { mutableStateOf(false) }
    var showContactsDialog by remember { mutableStateOf(false) }
    var showCalendarDialog by remember { mutableStateOf(false) }
    val uiScope = rememberCoroutineScope()

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        onPermissionResult(granted)
    }

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            showContactsDialog = true
        } else {
            uiScope.launch {
                snackbarHostState.showSnackbar("Activa el permiso de Contactos para buscar o llamar desde aquí.")
            }
        }
    }

    val calendarPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            showCalendarDialog = true
        } else {
            uiScope.launch {
                snackbarHostState.showSnackbar("Activa el permiso de Calendario para ver tus próximos eventos.")
            }
        }
    }

    fun requestOpenContacts() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            showContactsDialog = true
        } else {
            contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
        }
    }

    fun requestOpenCalendar() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALENDAR
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            showCalendarDialog = true
        } else {
            calendarPermissionLauncher.launch(Manifest.permission.READ_CALENDAR)
        }
    }

    fun openExternalAddressOrLocation(label: String, rawLocation: String) {
        val trimmed = rawLocation.trim()
        uiScope.launch {
            val parsed = when (val p = CoordinateParser.parse(trimmed)) {
                is CoordinateParseResult.Success -> p
                else -> GoogleMapsLinkResolver.resolve(trimmed)
            }
            if (parsed is CoordinateParseResult.Success) {
                onSelectDestination(parsed.latitude, parsed.longitude, parsed.label ?: label)
            } else {
                onSearchQueryChanged(trimmed)
                onShowSearchSheet(true)
            }
        }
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
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val maxSearchSheetHeight = (maxHeight * 0.78f).coerceIn(320.dp, 680.dp)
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
                        alternativeRoutes = uiState.alternativeRoutes,
                        selectedRouteIndex = uiState.selectedRouteIndex,
                        activeStepIndex = uiState.activeStepIndex,
                        savedPlaces = savedPlaces,
                        focusTarget = uiState.mapFocusRequest,
                        zoomCommandNonce = zoomCommandNonce,
                        zoomDelta = zoomDelta,
                        isCrosshairMode = uiState.isCrosshairMode,
                        intermediateStops = uiState.intermediateStops,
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
                        shape = RoundedCornerShape(14.dp),
                        tonalElevation = 0.dp,
                        shadowElevation = 5.dp,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        color = MaterialTheme.colorScheme.surface
                    ) {
                        IconButton(
                            onClick = { onShowMenuSheet(true) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("menu_button")
                        ) {
                            PlayfulMenuIcon(
                                showBadgeDot = updateUiState is AppUpdateUiState.Available,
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

            // AUTOMATIC OSM ROAD ALERT BANNER (speed limit excess, traffic signal, crossing, stop, speed bump)
            AnimatedVisibility(
                visible = isDrivingNavigation && uiState.activeRoadAlert != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 10.dp, start = 14.dp, end = 74.dp)
            ) {
                val roadAlert = uiState.activeRoadAlert
                if (roadAlert != null) {
                    AutomaticOsmAlertBanner(alert = roadAlert)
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
                            shape = RoundedCornerShape(14.dp),
                            tonalElevation = 0.dp,
                            shadowElevation = 5.dp,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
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
                            shape = RoundedCornerShape(14.dp),
                            tonalElevation = 0.dp,
                            shadowElevation = 5.dp,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            color = if (!uiState.isVoiceEnabled) MaterialTheme.colorScheme.errorContainer
                            else MaterialTheme.colorScheme.surface
                        ) {
                            IconButton(
                                onClick = onToggleVoice,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("browse_voice_toggle_button")
                            ) {
                                Icon(
                                    imageVector = if (uiState.isVoiceEnabled) AppIcons.VolumeUp else AppIcons.VolumeOff,
                                    contentDescription = if (uiState.isVoiceEnabled) "Silenciar voz" else "Activar voz",
                                    tint = if (!uiState.isVoiceEnabled) MaterialTheme.colorScheme.onErrorContainer
                                    else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            tonalElevation = 0.dp,
                            shadowElevation = 5.dp,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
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
                                onConfirmStop = {
                                    onAddIntermediateStop(mapCenterLat, mapCenterLon, null)
                                },
                                onCancel = onToggleCrosshairMode
                            )
                        }
                    }

                    isRoutePreview -> {
                        WazeRoutePreviewSheet(
                            uiState = uiState,
                            onStartTrip = onStartNavigation,
                            onRetryRoute = onCalculateRoute,
                            onSelectAlternativeRoute = onSelectAlternativeRoute,
                            onChangeDestination = { onShowSearchSheet(true) },
                            onOpenMenu = { onShowMenuSheet(true) },
                            onToggleProfile = onToggleProfile,
                            onShowSteps = { onShowStepsSheet(true) },
                            onAddStopOnMap = onStartAddStopOnMap,
                            onRemoveStop = onRemoveIntermediateStop,
                            onUseSanSalvadorOrigin = onUseSanSalvadorOrigin,
                            onPickOriginOnMap = onToggleCrosshairMode,
                            onCancelRoute = onClearRoute
                        )
                    }

                    isDrivingNavigation -> {
                        // Subtle overpass / underpass indicator pill ("Por abajo" / "Por arriba")
                        val levelCue = uiState.currentRoadLevelCue
                        AnimatedVisibility(
                            visible = levelCue != null,
                            enter = fadeIn(),
                            exit = fadeOut()
                        ) {
                            if (levelCue != null) {
                                val isUnderpass = levelCue.level == com.example.map.RouteRoadLevel.TUNNEL
                                val distLabel = if (levelCue.isApproaching) {
                                    "En ${((levelCue.distanceMeters / 10.0).roundToInt() * 10).coerceAtLeast(10)} m • "
                                } else {
                                    ""
                                }
                                val sideText = when (levelCue.turnDirection) {
                                    com.example.util.RouteLevelTurnDirection.LEFT -> " a la izquierda"
                                    com.example.util.RouteLevelTurnDirection.RIGHT -> " a la derecha"
                                    com.example.util.RouteLevelTurnDirection.STRAIGHT -> ""
                                }
                                val placeSuffix = if (levelCue.placeName.isNotBlank()) " • ${levelCue.placeName}" else ""
                                val pillText = if (isUnderpass) {
                                    "${distLabel}Por abajo$sideText$placeSuffix"
                                } else {
                                    "${distLabel}Por arriba$sideText$placeSuffix"
                                }
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (isUnderpass) Color(0xFF0369A1) else Color(0xFF0284C7),
                                    shadowElevation = 6.dp,
                                    border = BorderStroke(1.2.dp, Color.White.copy(alpha = 0.55f)),
                                    modifier = Modifier
                                        .padding(bottom = 4.dp, start = 16.dp, end = 16.dp)
                                        .testTag("road_level_cue_pill")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = if (isUnderpass) "↓" else "↑",
                                            color = Color.White,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 14.sp
                                        )
                                        Text(
                                            text = pillText,
                                            color = Color.White,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        // Waze Drive HUD row above compact bottom bar: Speedometer + Speed Limit (left) + Street pill (center) + Exit (right)
                        val speedKmh = ((uiState.gpsPosition?.speedMps ?: 0f) * 3.6f).roundToInt().coerceAtLeast(0)
                        val speedLimitKmh = if (uiState.selectedProfile.isMotorized) {
                            uiState.currentSpeedLimitKmh
                        } else {
                            null
                        }
                        val isOverspeeding = speedLimitKmh != null && speedKmh > speedLimitKmh + 5
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 600.dp)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                // Speedometer circle (bottom-left like Waze screenshot)
                                Surface(
                                    shape = CircleShape,
                                    color = if (isOverspeeding) Color(0xFF7F1D1D) else Color(0xFF2B313B),
                                    border = BorderStroke(
                                        2.5.dp,
                                        if (isOverspeeding) Color(0xFFEF4444) else Color(0xFF475569)
                                    ),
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
                                            color = if (isOverspeeding) Color(0xFFFECACA) else Color(0xFFCBD5E1),
                                            fontSize = 10.sp,
                                            lineHeight = 11.sp
                                        )
                                    }
                                }

                                if (speedLimitKmh != null) {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (isOverspeeding) Color(0xFFDC2626) else Color.White,
                                        border = BorderStroke(
                                            4.dp,
                                            if (isOverspeeding) Color.White else Color(0xFFDC2626)
                                        ),
                                        shadowElevation = 6.dp,
                                        modifier = Modifier
                                            .size(50.dp)
                                            .testTag("speed_limit_badge")
                                    ) {
                                        Column(
                                            modifier = Modifier.fillMaxSize(),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Text(
                                                text = speedLimitKmh.toString(),
                                                color = if (isOverspeeding) Color.White else Color(0xFF0F172A),
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                lineHeight = 16.sp
                                            )
                                            Text(
                                                text = "MÁX",
                                                color = if (isOverspeeding) Color(0xFFFEE2E2) else Color(0xFF475569),
                                                fontSize = 8.sp,
                                                fontWeight = FontWeight.Bold,
                                                lineHeight = 8.sp
                                            )
                                        }
                                    }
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

                            // Yellow Exit button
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
                        // Browse/Idle state: decouple floating GPS+Vehículo controls from the draggable sheet
                        // so fading them out never shifts the sheet vertically mid-drag.
                        var isHistorySheetExpanded by remember { mutableStateOf(false) }

                        Box(modifier = Modifier.fillMaxWidth()) {
                            WazeSearchBottomSheet(
                                savedPlaces = savedPlaces,
                                searchedLocations = searchedLocations,
                                routeHistory = routeHistory,
                                maxDrawerHeightDp = maxSearchSheetHeight,
                                onExpandedChanged = { isHistorySheetExpanded = it },
                                onOpenSearch = { onShowSearchSheet(true) },
                                onPasteLinkClick = {
                                    val clip = clipboard.getText()?.text
                                    if (!clip.isNullOrBlank()) {
                                        onPasteIncomingText(clip)
                                    } else {
                                        onShowSearchSheet(true)
                                    }
                                },
                                onOpenSavedPlace = onOpenSavedPlace,
                                onOpenSearchedLocation = { item ->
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
                                onOpenCrosshair = onToggleCrosshairMode,
                                onUseGpsOrigin = onUseGpsOrigin,
                                onOpenSavedPlaces = onOpenSavedPlaces,
                                onSearchCategory = { categoryQuery ->
                                    onSearchQueryChanged(categoryQuery)
                                    onShowSearchSheet(true)
                                },
                                onOpenContacts = ::requestOpenContacts,
                                onOpenCalendar = ::requestOpenCalendar,
                                onOpenHistoryItem = onOpenHistoryItem,
                                onDeleteHistoryItem = onDeleteHistoryItem,
                                onClearHistory = onClearRouteHistory,
                                onOpenHistoryQuick = { onShowHistorySheet(true) },
                                userNickname = uiState.userNickname,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .then(
                                        if (isHistorySheetExpanded) Modifier
                                        else Modifier
                                            .navigationBarsPadding()
                                            .padding(bottom = 86.dp)
                                    )
                            )

                            androidx.compose.animation.AnimatedVisibility(
                                visible = !isHistorySheetExpanded,
                                enter = fadeIn(animationSpec = tween(durationMillis = 120)),
                                exit = fadeOut(animationSpec = tween(durationMillis = 120)),
                                modifier = Modifier.align(Alignment.BottomCenter)
                            ) {
                                RutaSvFloatingDock(
                                    activeTab = RutaSvDockTab.MAPA,
                                    onSelectMap = {},
                                    onSelectRoutesHistory = { onShowHistorySheet(true) },
                                    onSelectFavorites = onOpenSavedPlaces,
                                    onSelectSettings = onOpenSettings
                                )
                            }

                            androidx.compose.animation.AnimatedVisibility(
                                visible = !isHistorySheetExpanded,
                                enter = fadeIn(animationSpec = tween(durationMillis = 130)),
                                exit = fadeOut(animationSpec = tween(durationMillis = 130)),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .navigationBarsPadding()
                                    .padding(bottom = 172.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .widthIn(max = 600.dp)
                                        .padding(horizontal = 16.dp, vertical = 10.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        tonalElevation = 0.dp,
                                        shadowElevation = 5.dp,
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
                                        shape = RoundedCornerShape(14.dp),
                                        shadowElevation = 5.dp,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .align(Alignment.Center)
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable(onClick = onToggleProfile)
                                            .minimumInteractiveComponentSize()
                                            .testTag("waze_vehicle_pill")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            when (uiState.selectedProfile) {
                                                RouteProfile.CAR -> Icon(
                                                    imageVector = AppIcons.DirectionsCar,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onPrimary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                RouteProfile.MOTO -> MotoCartoonIcon(
                                                    size = 18.dp,
                                                    tint = MaterialTheme.colorScheme.onPrimary
                                                )
                                                RouteProfile.FOOT -> Icon(
                                                    imageVector = AppIcons.DirectionsWalk,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onPrimary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = uiState.selectedProfile.label,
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
                                }
                            }
                        }
                    }
                }
            }

            WazeVerticalMenuDrawer(
                visible = uiState.showMenuSheet,
                onDismiss = { onShowMenuSheet(false) },
                onOpenSavedPlaces = {
                    onShowMenuSheet(false)
                    onOpenSavedPlaces()
                },
                onOpenSettings = {
                    onShowMenuSheet(false)
                    onOpenSettings()
                },
                onOpenCrosshair = {
                    onShowMenuSheet(false)
                    onToggleCrosshairMode()
                },
                onOpenAppInfo = {
                    onShowMenuSheet(false)
                    showAppInfoDialog = true
                },
                onOpenReleaseNotes = onOpenReleaseNotes,
                userNickname = uiState.userNickname,
                onEditNickname = {
                    onShowMenuSheet(false)
                    showNicknameDialog = true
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
            homePlace = homePlace,
            workPlace = workPlace,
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
            onClearHistory = onClearRouteHistory,
            onSelectOrigin = { lat, lon, label ->
                onSelectOrigin(lat, lon, label)
            },
            onUseGpsOrigin = onUseGpsOrigin,
            onQuickHomeOrWork = { isWork ->
                onShowSearchSheet(false)
                onHomeOrWorkQuickClick(isWork)
            },
            onStartSelectHomeOrWork = { isWork ->
                onShowSearchSheet(false)
                onStartSelectHomeOrWork(isWork)
            },
            onOpenSavedPlace = { place ->
                onShowSearchSheet(false)
                onOpenSavedPlace(place)
            },
            onOpenCrosshair = {
                onShowSearchSheet(false)
                onToggleCrosshairMode()
            },
            onOpenSavedPlaces = {
                onShowSearchSheet(false)
                onOpenSavedPlaces()
            },
            onPasteLinkClick = {
                val clip = clipboard.getText()?.text
                if (!clip.isNullOrBlank()) {
                    onShowSearchSheet(false)
                    onPasteIncomingText(clip)
                }
            },
            onOpenContacts = {
                onShowSearchSheet(false)
                requestOpenContacts()
            },
            onOpenCalendar = {
                onShowSearchSheet(false)
                requestOpenCalendar()
            },
            userNickname = uiState.userNickname
        )
    }

    if (showContactsDialog) {
        ContactsPickerDialog(
            onDismiss = { showContactsDialog = false },
            onSelectAddressOrName = { contactName, address ->
                showContactsDialog = false
                openExternalAddressOrLocation(contactName, address)
            }
        )
    }

    if (showCalendarDialog) {
        CalendarEventsDialog(
            onDismiss = { showCalendarDialog = false },
            onSelectEventLocation = { eventTitle, location ->
                showCalendarDialog = false
                openExternalAddressOrLocation(eventTitle, location)
            }
        )
    }

    if (uiState.showReleaseNotesDialog) {
        ReleaseNotesDialog(
            versionName = OfflineNavigationController.APP_RELEASE_VERSION,
            isNightMode = uiState.isNightMode,
            onDismiss = onDismissReleaseNotes
        )
    }

    if (showAppInfoDialog) {
        AppInfoDialog(
            versionName = OfflineNavigationController.APP_RELEASE_VERSION,
            onDismiss = { showAppInfoDialog = false }
        )
    }

    if (showNicknameDialog) {
        NicknameEditorDialog(
            currentNickname = uiState.userNickname,
            onDismiss = { showNicknameDialog = false },
            onSave = { newName ->
                onSaveUserNickname(newName)
                showNicknameDialog = false
            }
        )
    }

    if (uiState.showRouteOptionsSheet && uiState.destination != null) {
        WazeRouteOptionsBottomSheet(
            uiState = uiState,
            onDismiss = { onShowRouteOptionsSheet(false) },
            onSelectProfile = { profile ->
                onShowRouteOptionsSheet(false)
                onSelectProfile(profile)
            },
            onShowSteps = { onShowStepsSheet(true) },
            onSavePlace = { onShowSaveDialog(true) },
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
private fun AutomaticOsmAlertBanner(alert: ActiveRoadAlert) {
    val containerColor: Color
    val accentColor: Color
    val icon: ImageVector
    when (alert.type) {
        OsmAlertType.SPEED_LIMIT -> {
            containerColor = Color(0xFF991B1B)
            accentColor = Color(0xFFFCA5A5)
            icon = AppIcons.Warning
        }
        OsmAlertType.TRAFFIC_SIGNAL -> {
            containerColor = Color(0xFF1E293B)
            accentColor = Color(0xFFFACC15)
            icon = AppIcons.Traffic
        }
        OsmAlertType.PEDESTRIAN_CROSSING -> {
            containerColor = Color(0xFF0F3D5E)
            accentColor = Color(0xFF38BDF8)
            icon = AppIcons.DirectionsWalk
        }
        OsmAlertType.STOP_SIGN -> {
            containerColor = Color(0xFF7C2D12)
            accentColor = Color(0xFFFB923C)
            icon = AppIcons.Warning
        }
        OsmAlertType.SPEED_BUMP -> {
            containerColor = Color(0xFF713F12)
            accentColor = Color(0xFFFDE047)
            icon = AppIcons.Warning
        }
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = containerColor.copy(alpha = 0.96f),
        border = BorderStroke(1.5.dp, accentColor.copy(alpha = 0.85f)),
        shadowElevation = 8.dp,
        modifier = Modifier
            .widthIn(max = 360.dp)
            .testTag("automatic_osm_alert_banner")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = alert.title,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column {
                Text(
                    text = alert.title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = alert.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFE2E8F0),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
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
    onSelectAlternativeRoute: (Int) -> Unit,
    onChangeDestination: () -> Unit,
    onOpenMenu: () -> Unit,
    onToggleProfile: () -> Unit,
    onShowSteps: () -> Unit,
    onAddStopOnMap: () -> Unit = {},
    onRemoveStop: (Int) -> Unit = {},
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
                                if (route.corridorSummary.isNotBlank()) {
                                    Text(
                                        text = "Por ${route.corridorSummary}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = scheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = scheme.surface.copy(alpha = 0.85f),
                                    border = BorderStroke(1.dp, scheme.primary.copy(alpha = 0.25f))
                                ) {
                                    Text(
                                        text = buildRouteFlavorTag(route),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = scheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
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
                                        when (uiState.selectedProfile) {
                                            RouteProfile.CAR -> Icon(
                                                imageVector = AppIcons.DirectionsCar,
                                                contentDescription = "Cambiar modo",
                                                tint = scheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            RouteProfile.MOTO -> MotoCartoonIcon(
                                                size = 16.dp,
                                                tint = scheme.primary
                                            )
                                            RouteProfile.FOOT -> Icon(
                                                imageVector = AppIcons.DirectionsWalk,
                                                contentDescription = "Cambiar modo",
                                                tint = scheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        Text(
                                            text = uiState.selectedProfile.label,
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

                    // Intermediate Stops quick row (+ Agregar parada / removable chips)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        uiState.intermediateStops.forEachIndexed { idx, stop ->
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color(0xFFF59E0B).copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable { onRemoveStop(idx) }
                                    .minimumInteractiveComponentSize()
                                    .testTag("remove_stop_chip_$idx")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "${idx + 1}. ${stop.label}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = scheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Quitar parada",
                                        tint = scheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                        if (uiState.intermediateStops.size < OfflineNavigationController.MAX_INTERMEDIATE_STOPS) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = scheme.surfaceVariant.copy(alpha = 0.65f),
                                border = BorderStroke(1.dp, scheme.outline.copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable(onClick = onAddStopOnMap)
                                    .minimumInteractiveComponentSize()
                                    .testTag("add_intermediate_stop_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = "Agregar parada",
                                        tint = scheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Agregar parada",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = scheme.primary
                                    )
                                }
                            }
                        }
                    }

                    if (uiState.alternativeRoutes.size > 1) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            uiState.alternativeRoutes.forEachIndexed { index, option ->
                                val isSelected = index == uiState.selectedRouteIndex
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isSelected) {
                                        scheme.primaryContainer.copy(alpha = 0.72f)
                                    } else {
                                        scheme.surfaceVariant.copy(alpha = 0.5f)
                                    },
                                    border = BorderStroke(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) scheme.primary else scheme.outlineVariant
                                    ),
                                    modifier = Modifier
                                        .widthIn(min = 136.dp, max = 210.dp)
                                        .heightIn(min = 52.dp)
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { onSelectAlternativeRoute(index) }
                                        .testTag("route_option_$index")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = if (index == 0) "Principal" else "Alterna ${index + 1}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isSelected) scheme.primary else scheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = MainViewModel.formatDuration(option.totalTimeMillis),
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = scheme.onSurface
                                            )
                                        }
                                        Text(
                                            text = MainViewModel.formatDistance(option.totalDistanceMeters),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = scheme.onSurfaceVariant
                                        )
                                        if (option.corridorSummary.isNotBlank()) {
                                            Text(
                                                text = option.corridorSummary,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = scheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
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
    onDismiss: () -> Unit,
    onSelectProfile: (RouteProfile) -> Unit,
    onShowSteps: () -> Unit,
    onSavePlace: () -> Unit,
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
                icon = AppIcons.BookmarkBorder,
                title = "Guardar lugar offline",
                subtitle = "Guarda este punto en Favoritos",
                onClick = onSavePlace
            )
            MenuActionRow(
                icon = when (uiState.selectedProfile) {
                    RouteProfile.CAR -> AppIcons.DirectionsCar
                    RouteProfile.MOTO -> AppIcons.DirectionsCar
                    RouteProfile.FOOT -> AppIcons.DirectionsWalk
                },
                title = when (uiState.selectedProfile) {
                    RouteProfile.CAR -> "Cambiar a Moto"
                    RouteProfile.MOTO -> "Cambiar a A pie"
                    RouteProfile.FOOT -> "Cambiar a Carro"
                },
                subtitle = "Modo actual: ${uiState.selectedProfile.label}",
                onClick = {
                    val next = when (uiState.selectedProfile) {
                        RouteProfile.CAR -> RouteProfile.MOTO
                        RouteProfile.MOTO -> RouteProfile.FOOT
                        RouteProfile.FOOT -> RouteProfile.CAR
                    }
                    onSelectProfile(next)
                }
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
    savedPlaces: List<SavedPlaceEntity>,
    searchedLocations: List<SearchedLocationEntity>,
    routeHistory: List<RouteHistoryEntity>,
    maxDrawerHeightDp: androidx.compose.ui.unit.Dp,
    onExpandedChanged: (Boolean) -> Unit,
    onOpenSearch: () -> Unit,
    onPasteLinkClick: () -> Unit,
    onOpenSavedPlace: (SavedPlaceEntity) -> Unit,
    onOpenSearchedLocation: (SearchedLocationEntity) -> Unit,
    onDeleteSearchedLocation: (Int) -> Unit,
    onOpenCrosshair: () -> Unit,
    onUseGpsOrigin: () -> Unit,
    onOpenSavedPlaces: () -> Unit,
    onSearchCategory: (String) -> Unit,
    onOpenContacts: () -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenHistoryItem: (RouteHistoryEntity) -> Unit,
    onDeleteHistoryItem: (Int) -> Unit,
    onClearHistory: () -> Unit,
    onOpenHistoryQuick: () -> Unit = {},
    userNickname: String = "",
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val maxDrawerHeightPx = remember(density, maxDrawerHeightDp) {
        with(density) { maxDrawerHeightDp.toPx() }
    }
    val expansionFraction = remember { Animatable(0f) }

    val isExpanded by remember { derivedStateOf { expansionFraction.value > 0.15f } }
    LaunchedEffect(isExpanded) {
        onExpandedChanged(isExpanded)
    }

    fun settleSheet(expand: Boolean) {
        scope.launch {
            expansionFraction.animateTo(
                targetValue = if (expand) 1f else 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
    }

    if (isExpanded) {
        BackHandler { settleSheet(false) }
    }

    val dragState = rememberDraggableState { delta ->
        if (maxDrawerHeightPx > 0f) {
            val updated = (expansionFraction.value - (delta / maxDrawerHeightPx)).coerceIn(0f, 1f)
            scope.launch { expansionFraction.snapTo(updated) }
        }
    }

    val sheetBgAlpha by remember {
        derivedStateOf { (expansionFraction.value / 0.14f).coerceIn(0f, 1f) }
    }

    // Transparent wrapper when collapsed so NO white box sits behind the floating search pill!
    Surface(
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        tonalElevation = 0.dp,
        shadowElevation = if (sheetBgAlpha > 0.05f) 10.dp else 0.dp,
        color = MaterialTheme.colorScheme.surface.copy(alpha = sheetBgAlpha),
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp)
            .testTag("waze_search_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (isExpanded) Modifier.navigationBarsPadding() else Modifier)
                .padding(horizontal = 16.dp)
                .padding(bottom = if (isExpanded) 14.dp else 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Draggable header: subtle handle + sleek floating search pill
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .draggable(
                        orientation = Orientation.Vertical,
                        state = dragState,
                        onDragStopped = { velocity ->
                            val shouldExpand = when {
                                velocity < -550f -> true
                                velocity > 550f -> false
                                else -> expansionFraction.value >= 0.28f
                            }
                            settleSheet(shouldExpand)
                        }
                    ),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { settleSheet(!isExpanded) }
                        )
                        .minimumInteractiveComponentSize()
                        .testTag("waze_sheet_handle"),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (sheetBgAlpha > 0.3f) {
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
                        } else {
                            Color.White.copy(alpha = 0.92f)
                        },
                        shadowElevation = if (sheetBgAlpha > 0.3f) 0.dp else 3.dp,
                        modifier = Modifier
                            .width(46.dp)
                            .height(5.dp)
                    ) {}
                }

                // Floating rounded search bar pill — crisp shadow directly over the live map!
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.98f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)),
                    shadowElevation = if (sheetBgAlpha > 0.5f) 2.dp else 10.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenSearch)
                            .minimumInteractiveComponentSize()
                            .padding(start = 8.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
                            .testTag("open_search_bar"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        VibrantIconBadge(
                            startColor = Color(0xFF38BDF8),
                            endColor = Color(0xFF0284C7),
                            size = 40.dp,
                            cornerRadius = 20.dp
                        ) {
                            Icon(
                                Icons.Default.Search,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "¿A dónde vamos?",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = onOpenHistoryQuick,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("quick_history_button")
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = AppIcons.History,
                                        contentDescription = "Historial de rutas",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = onPasteLinkClick,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("quick_paste_button")
                        ) {
                            VibrantIconBadge(
                                startColor = Color(0xFF0EA5E9),
                                endColor = Color(0xFF0369A1),
                                size = 34.dp,
                                cornerRadius = 17.dp
                            ) {
                                Icon(
                                    AppIcons.ContentPaste,
                                    contentDescription = "Pegar enlace de Google Maps o coordenadas",
                                    tint = Color.White,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Expanded classic menu: compact quick-action chips + full route list right below the search bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clipToBounds()
                    .layout { measurable, constraints ->
                        val visibleHeightPx = (maxDrawerHeightPx * expansionFraction.value)
                            .roundToInt()
                            .coerceIn(0, constraints.maxHeight)
                        val fixedHeightPx = maxDrawerHeightPx.roundToInt().coerceIn(1, constraints.maxHeight)
                        val placeable = measurable.measure(
                            constraints.copy(minHeight = fixedHeightPx, maxHeight = fixedHeightPx)
                        )
                        layout(placeable.width, visibleHeightPx) {
                            if (visibleHeightPx > 0) {
                                placeable.placeWithLayer(0, 0) {
                                    alpha = (expansionFraction.value / 0.2f).coerceIn(0f, 1f)
                                }
                            }
                        }
                    }
                    .padding(top = 12.dp)
                    .testTag("waze_pullup_history_panel")
            ) {
                ClassicMenuActionPillsRow(
                    onPasteLinkClick = {
                        settleSheet(false)
                        onPasteLinkClick()
                    },
                    onOriginClick = {
                        settleSheet(false)
                        onUseGpsOrigin()
                    },
                    originLabel = "Inicio: Mi GPS"
                )

                Spacer(Modifier.height(10.dp))

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    rutaSvClassicMenuSections(
                        savedPlaces = savedPlaces,
                        searchedLocations = searchedLocations,
                        routeHistory = routeHistory,
                        includeGazetteerHighlights = false,
                        onOpenSavedPlace = { place ->
                            settleSheet(false)
                            onOpenSavedPlace(place)
                        },
                        onOpenSearchedLocation = { item ->
                            settleSheet(false)
                            onOpenSearchedLocation(item)
                        },
                        onDeleteSearchedLocation = onDeleteSearchedLocation,
                        onOpenHistoryItem = { item ->
                            settleSheet(false)
                            onOpenHistoryItem(item)
                        },
                        onDeleteHistoryItem = onDeleteHistoryItem,
                        onClearHistory = onClearHistory,
                        onSelectGazetteerPlace = null,
                        onOpenCalendar = {
                            settleSheet(false)
                            onOpenCalendar()
                        },
                        onOpenContacts = {
                            settleSheet(false)
                            onOpenContacts()
                        },
                        keyPrefix = "pullup"
                    )
                }
            }
        }
    }
}

@Composable
private fun WazeVerticalMenuDrawer(
    visible: Boolean,
    onDismiss: () -> Unit,
    onOpenSavedPlaces: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenCrosshair: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onOpenReleaseNotes: () -> Unit,
    userNickname: String,
    onEditNickname: () -> Unit,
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
            enter = fadeIn(animationSpec = tween(durationMillis = 200)),
            exit = fadeOut(animationSpec = tween(durationMillis = 180))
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
            enter = slideInHorizontally(
                initialOffsetX = { -it },
                animationSpec = tween(durationMillis = 220)
            ) + fadeIn(animationSpec = tween(durationMillis = 180)),
            exit = slideOutHorizontally(
                targetOffsetX = { -it },
                animationSpec = tween(durationMillis = 200)
            ) + fadeOut(animationSpec = tween(durationMillis = 160)),
            modifier = Modifier.align(Alignment.CenterStart)
        ) {
            Surface(
                shape = RoundedCornerShape(topEnd = 26.dp, bottomEnd = 26.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp,
                shadowElevation = 8.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)),
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(0.78f)
                    .widthIn(max = 290.dp)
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
                            .padding(end = 8.dp, top = 8.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("menu_drawer_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Cerrar menú",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Clean modern header (no mascot)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 18.dp, end = 18.dp, bottom = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = Color(0xFF0B325B),
                            shadowElevation = 6.dp,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                            modifier = Modifier.size(62.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_rutasv_logo),
                                contentDescription = "Logo RutaSV Offline",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(62.dp)
                                    .clip(RoundedCornerShape(18.dp))
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            val context = LocalContext.current
                            val sigShort = remember(context) {
                                GitHubAppUpdater.getInstalledSignatureShortHex(context)
                            }
                            Text(
                                text = if (userNickname.isNotBlank()) "¡Hola, $userNickname!" else "RutaSV Offline",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(6.dp))
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable(onClick = onEditNickname)
                                    .minimumInteractiveComponentSize()
                                    .testTag("menu_edit_nickname_button")
                            ) {
                                Text(
                                    text = if (userNickname.isNotBlank()) "Editar apodo" else "Poner mi nombre",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = if (sigShort.isNotBlank()) {
                                    "Offline • v${OfflineNavigationController.APP_RELEASE_VERSION} • $sigShort"
                                } else {
                                    "Offline • v${OfflineNavigationController.APP_RELEASE_VERSION}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IllustratedMenuActionRow(
                            title = "Configuración",
                            subtitle = "Apodo, modo de viaje y ajustes",
                            onClick = onOpenSettings,
                            testTagName = "menu_settings_button"
                        ) { GearCartoonIcon(size = 28.dp, animate = visible) }

                        IllustratedMenuActionRow(
                            title = "Guardados",
                            subtitle = "Lugares y destinos guardados",
                            onClick = onOpenSavedPlaces,
                            testTagName = "menu_saved_places_button"
                        ) { BookmarkCartoonIcon(size = 26.dp) }

                        IllustratedMenuActionRow(
                            title = "Fijar pin en el mapa",
                            subtitle = "Elige un punto exacto tocando el mapa",
                            onClick = onOpenCrosshair,
                            testTagName = "menu_crosshair_button"
                        ) { MapPinCartoonIcon(size = 26.dp) }

                        IllustratedMenuActionRow(
                            title = "Cargar datos",
                            subtitle = "Restaura tus lugares y rutas guardadas",
                            onClick = onImportBackupClick
                        ) { ClipboardCartoonIcon(size = 26.dp) }

                        IllustratedMenuActionRow(
                            title = "¿Qué hace la app?",
                            subtitle = "Explicación de funciones y guía rápida",
                            onClick = onOpenAppInfo,
                            testTagName = "menu_app_info_button"
                        ) { CompassCartoonIcon(size = 26.dp, animate = visible) }

                        IllustratedMenuActionRow(
                            title = "Novedades (v${OfflineNavigationController.APP_RELEASE_VERSION})",
                            subtitle = "Ver el resumen de lo que cambió",
                            showBadgeDot = true,
                            onClick = onOpenReleaseNotes
                        ) { SparkleStarCartoonIcon(size = 26.dp, animate = visible) }

                        Spacer(Modifier.height(6.dp))

                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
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

                    // Clean bottom footer (no Santa directions)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ParkCartoonIcon(size = 26.dp)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "RutaSV Offline",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "El Salvador • 100% sin internet",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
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
                Text(
                    text = "Historial de rutas",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (routeHistory.isNotEmpty()) {
                    OutlinedButton(
                        onClick = onClearHistory,
                        modifier = Modifier.testTag("clear_route_history_button")
                    ) {
                        Text("Limpiar")
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            if (routeHistory.isEmpty()) {
                Text(
                    text = "Aún no tienes rutas en tu historial.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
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
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    AppIcons.History,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = item.destinationLabel,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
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
            }
        }
    }
}

@Composable
private fun MenuActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    testTagName: String? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (testTagName != null) Modifier.testTag(testTagName) else Modifier)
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
private fun IllustratedMenuActionRow(
    title: String,
    subtitle: String,
    showBadgeDot: Boolean = false,
    testTagName: String? = null,
    onClick: () -> Unit,
    leadingIllustration: @Composable () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (testTagName != null) Modifier.testTag(testTagName) else Modifier)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(34.dp),
            contentAlignment = Alignment.Center
        ) {
            leadingIllustration()
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (showBadgeDot) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFEF4444))
                    )
                }
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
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
    onConfirmStop: () -> Unit = {},
    onCancel: () -> Unit
) {
    val isSettingHome = target == CrosshairTarget.SET_HOME
    val isSettingWork = target == CrosshairTarget.SET_WORK
    val isSettingStop = target == CrosshairTarget.SET_STOP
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
                            CrosshairTarget.SET_HOME -> "Fija tu ubicación de casa"
                            CrosshairTarget.SET_WORK -> "Fija tu ubicación de trabajo"
                            CrosshairTarget.SET_STOP -> "Elige tu parada intermedia"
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
                            Text(if (isSettingWork) "Guardar trabajo" else "Guardar casa")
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

                    isSettingStop -> {
                        Button(
                            onClick = onConfirmStop,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("crosshair_confirm_stop_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Agregar parada aquí")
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
        tonalElevation = 0.dp,
        shadowElevation = 8.dp,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 560.dp)
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .testTag("arrival_share_banner")
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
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
                        VibrantIconBadge(
                            startColor = Color(0xFF38BDF8),
                            endColor = Color(0xFF0284C7),
                            size = 44.dp,
                            cornerRadius = 14.dp
                        ) {
                            Icon(
                                imageVector = AppIcons.GpsFixed,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "¡Ya llegamos!",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Llegaste a: ${prompt.destinationLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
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
}

private fun buildRouteFlavorTag(route: OfflineRouteResult): String {
    val km = route.totalDistanceMeters / 1000.0
    val minutes = route.totalTimeMillis / 60_000L
    return when {
        km < 2.5 || minutes <= 7L -> "Vuelta cortita • Casi a la esquina"
        km < 10.0 -> "Tramo tranquilo • Todo listo"
        km < 30.0 -> "Viaje medio • Buen camino"
        else -> "Tramo largo • Ponete cómodo"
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
                VibrantIconBadge(
                    startColor = Color(0xFF38BDF8),
                    endColor = Color(0xFF0284C7),
                    size = 64.dp,
                    cornerRadius = 20.dp
                ) {
                    Icon(
                        imageVector = AppIcons.Explore,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(32.dp)
                    )
                }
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
