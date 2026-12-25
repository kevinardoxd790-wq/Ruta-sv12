package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.RouteHistoryEntity
import com.example.data.local.SavedPlaceEntity
import com.example.map.RouteProfile
import com.example.navigation.OfflineNavigationController
import com.example.ui.MainUiState
import com.example.ui.SpeedAlertOptions
import com.example.ui.VehicleMarkerColor
import com.example.ui.VehicleMarkerStyle
import com.example.ui.components.BookmarkCartoonIcon
import com.example.ui.components.BriefcaseCartoonIcon
import com.example.ui.components.BuddyMood
import com.example.ui.components.CarCartoonIcon
import com.example.ui.components.ClipboardCartoonIcon
import com.example.ui.components.CompassCartoonIcon
import com.example.ui.components.HouseCartoonIcon
import com.example.ui.components.KeepScreenOnEffect
import com.example.ui.components.MapPinCartoonIcon
import com.example.ui.components.MotoCartoonIcon
import com.example.ui.components.NicknameEditorDialog
import com.example.ui.components.RutaSvBuddyMascot
import com.example.ui.components.RutaSvMascot
import com.example.ui.components.SparkleStarCartoonIcon
import com.example.ui.components.ThemeDayNightCartoonIcon
import com.example.ui.components.VoiceCartoonIcon
import com.example.ui.theme.AppIcons
import com.example.update.AppUpdateUiState
import com.example.util.CoordinateParser
import com.example.util.TripStatsCalculator

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    uiState: MainUiState,
    savedPlaces: List<SavedPlaceEntity>,
    routeHistory: List<RouteHistoryEntity> = emptyList(),
    updateUiState: AppUpdateUiState,
    isCheckingUpdate: Boolean,
    manualUpdateStatusText: String?,
    onBack: () -> Unit,
    onSaveUserNickname: (String) -> Unit,
    onSelectMascot: (RutaSvMascot) -> Unit,
    onSelectVehicleStyle: (VehicleMarkerStyle) -> Unit = {},
    onSelectVehicleColor: (VehicleMarkerColor) -> Unit = {},
    onSetSpeedAlertEnabled: (Boolean) -> Unit = {},
    onSetSpeedAlertOffsetKmh: (Int) -> Unit = {},
    onSelectProfile: (RouteProfile) -> Unit = {},
    onGoHomeOrWork: (isWork: Boolean) -> Unit = {},
    onSelectHomeOrWorkOnMap: (isWork: Boolean) -> Unit,
    onUseGpsForHomeOrWork: (isWork: Boolean) -> Unit,
    onDeletePlace: (Int) -> Unit,
    onOpenSavedPlaces: () -> Unit,
    onToggleNightMode: () -> Unit,
    onToggleVoice: () -> Unit,
    onToggleProfile: () -> Unit,
    onImportBackupClick: () -> Unit,
    onOpenReleaseNotes: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onCheckForUpdatesClick: () -> Unit,
    onStartAvailableUpdateClick: () -> Unit
) {
    KeepScreenOnEffect()
    var showNicknameDialog by remember { mutableStateOf(false) }

    val homePlace = remember(savedPlaces) {
        savedPlaces.firstOrNull {
            it.category.equals("Casa", ignoreCase = true) ||
                it.name.equals("Casa", ignoreCase = true) ||
                it.name.equals("Casita", ignoreCase = true)
        }
    }
    val workPlace = remember(savedPlaces) {
        savedPlaces.firstOrNull {
            it.category.equals("Trabajo", ignoreCase = true) ||
                it.name.equals("Trabajo", ignoreCase = true) ||
                it.name.equals("Chamba", ignoreCase = true)
        }
    }
    val tripSummary = remember(routeHistory) { TripStatsCalculator.compute(routeHistory) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                title = {
                    Text(
                        text = "Mi Tablero",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("settings_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Volver"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // BENTO 1: Profile & Greeting Pill
                item(key = "bento_profile") {
                    Surface(
                        shape = RoundedCornerShape(26.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(26.dp))
                            .clickable { showNicknameDialog = true }
                            .testTag("settings_profile_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RutaSvBuddyMascot(
                                size = 72.dp,
                                mood = BuddyMood.WAVING,
                                mascot = uiState.selectedMascot
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (uiState.userNickname.isNotBlank()) {
                                        "¡Hola, ${uiState.userNickname}!"
                                    } else {
                                        "¡Hola, viajero!"
                                    },
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Toca para cambiar tu apodo • 100% offline",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(42.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = "Editar apodo",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // BENTO 2: Large Trip Summary Card (Offline stats)
                item(key = "bento_trip_summary") {
                    Surface(
                        shape = RoundedCornerShape(26.dp),
                        shadowElevation = 3.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("bento_trip_summary_card")
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(
                                            MaterialTheme.colorScheme.primary,
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.80f)
                                        )
                                    )
                                )
                                .padding(horizontal = 20.dp, vertical = 18.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Tus viajes este mes",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = Color.White.copy(alpha = 0.22f)
                                    ) {
                                        Text(
                                            text = "Solo en tu cel",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    StatMetricBlock(
                                        value = TripStatsCalculator.formatKm(tripSummary.monthKm),
                                        label = "Recorridos",
                                        modifier = Modifier.weight(1f)
                                    )
                                    StatMetricBlock(
                                        value = "${tripSummary.monthTrips}",
                                        label = if (tripSummary.monthTrips == 1) "Viaje" else "Viajes",
                                        modifier = Modifier.weight(1f)
                                    )
                                    StatMetricBlock(
                                        value = "${tripSummary.totalTrips}",
                                        label = "Total",
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                Text(
                                    text = if (tripSummary.favoriteDestination != null) {
                                        "Más visitado: ${tripSummary.favoriteDestination} (${tripSummary.favoriteDestinationCount}x)"
                                    } else {
                                        "Calcula tu primera ruta para ver tus estadísticas aquí."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.90f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // BENTO 3: Two medium side-by-side cards — Casita & Chamba
                item(key = "bento_casita_chamba") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        BentoQuickPlaceCard(
                            title = "Casita",
                            place = homePlace,
                            isWork = false,
                            icon = { HouseCartoonIcon(size = 34.dp) },
                            onGo = { onGoHomeOrWork(false) },
                            onPickOnMap = { onSelectHomeOrWorkOnMap(false) },
                            onUseGps = { onUseGpsForHomeOrWork(false) },
                            onDelete = homePlace?.let { p -> { onDeletePlace(p.id) } },
                            modifier = Modifier.weight(1f)
                        )
                        BentoQuickPlaceCard(
                            title = "Chamba",
                            place = workPlace,
                            isWork = true,
                            icon = { BriefcaseCartoonIcon(size = 34.dp) },
                            onGo = { onGoHomeOrWork(true) },
                            onPickOnMap = { onSelectHomeOrWorkOnMap(true) },
                            onUseGps = { onUseGpsForHomeOrWork(true) },
                            onDelete = workPlace?.let { p -> { onDeletePlace(p.id) } },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // BENTO 4: Interactive Vehicle Icon, Color & Mascot Card
                item(key = "bento_vehicle_mascot") {
                    Surface(
                        shape = RoundedCornerShape(26.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                        shadowElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Tu vehículo y mascota en el mapa",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            // Vehicle style selector
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val accentColor = Color(uiState.vehicleMarkerColor.argb)
                                VehicleMarkerStyle.entries.forEach { style ->
                                    val selected = uiState.vehicleMarkerStyle == style
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = if (selected) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                        border = BorderStroke(
                                            if (selected) 2.dp else 1.dp,
                                            if (selected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(16.dp))
                                            .clickable { onSelectVehicleStyle(style) }
                                            .minimumInteractiveComponentSize()
                                            .testTag("vehicle_style_${style.id}")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            when (style) {
                                                VehicleMarkerStyle.ARROW -> Icon(
                                                    imageVector = AppIcons.Directions,
                                                    contentDescription = style.label,
                                                    tint = accentColor,
                                                    modifier = Modifier.size(26.dp)
                                                )
                                                VehicleMarkerStyle.CAR -> CarCartoonIcon(size = 26.dp, tint = accentColor)
                                                VehicleMarkerStyle.MOTO -> MotoCartoonIcon(size = 26.dp, tint = accentColor)
                                                VehicleMarkerStyle.MASCOT -> RutaSvBuddyMascot(
                                                    size = 28.dp,
                                                    mood = BuddyMood.READY,
                                                    mascot = uiState.selectedMascot,
                                                    interactive = false,
                                                    animate = false
                                                )
                                            }
                                            Text(
                                                text = style.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }

                            // Color dots row
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                VehicleMarkerColor.entries.forEach { preset ->
                                    val selected = uiState.vehicleMarkerColor == preset
                                    Surface(
                                        shape = CircleShape,
                                        color = Color(preset.argb),
                                        border = BorderStroke(
                                            width = if (selected) 3.5.dp else 1.5.dp,
                                            color = if (selected) MaterialTheme.colorScheme.onSurface
                                            else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                                        ),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .clickable { onSelectVehicleColor(preset) }
                                            .testTag("vehicle_color_${preset.id}")
                                    ) {}
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))

                            // Salvadoran Mascot compact picker row
                            val pairs = RutaSvMascot.entries.chunked(2)
                            pairs.forEach { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    rowItems.forEach { mascot ->
                                        val selected = uiState.selectedMascot == mascot
                                        Surface(
                                            shape = RoundedCornerShape(16.dp),
                                            color = if (selected) MaterialTheme.colorScheme.primaryContainer
                                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                            border = BorderStroke(
                                                if (selected) 2.dp else 1.dp,
                                                if (selected) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(16.dp))
                                                .clickable { onSelectMascot(mascot) }
                                                .minimumInteractiveComponentSize()
                                                .testTag("settings_mascot_${mascot.id}")
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                RutaSvBuddyMascot(
                                                    size = 42.dp,
                                                    mood = if (selected) BuddyMood.READY else BuddyMood.HAPPY,
                                                    mascot = mascot,
                                                    interactive = false,
                                                    animate = selected
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = mascot.label,
                                                        style = MaterialTheme.typography.labelLarge,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = mascot.subtitle,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                }

                // BENTO 5: Quick Travel Mode (Carro / Moto / A pie)
                item(key = "bento_travel_mode") {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                        shadowElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Modo de viaje",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                RouteProfile.entries.forEach { profile ->
                                    val selected = uiState.selectedProfile == profile
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = if (selected) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                        border = BorderStroke(
                                            if (selected) 2.dp else 1.dp,
                                            if (selected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(16.dp))
                                            .clickable { onSelectProfile(profile) }
                                            .minimumInteractiveComponentSize()
                                            .testTag("settings_profile_${profile.name.lowercase()}")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            when (profile) {
                                                RouteProfile.CAR -> Icon(
                                                    imageVector = AppIcons.DirectionsCar,
                                                    contentDescription = profile.label,
                                                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                RouteProfile.MOTO -> MotoCartoonIcon(
                                                    size = 24.dp,
                                                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                RouteProfile.FOOT -> Icon(
                                                    imageVector = AppIcons.DirectionsWalk,
                                                    contentDescription = profile.label,
                                                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Text(
                                                text = profile.label,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // BENTO 6: Side-by-side quick toggles (Día/Noche & Voz) + Speed Alert Card
                item(key = "bento_quick_toggles") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        BentoToggleTile(
                            title = "Voz",
                            subtitle = if (uiState.isVoiceEnabled) "Activa" else "Silenciada",
                            checked = uiState.isVoiceEnabled,
                            icon = { VoiceCartoonIcon(enabled = uiState.isVoiceEnabled, size = 28.dp) },
                            onToggle = onToggleVoice,
                            testTagName = "settings_voice_switch",
                            modifier = Modifier.weight(1f)
                        )
                        BentoToggleTile(
                            title = "Mapa",
                            subtitle = if (uiState.isNightMode) "Noche" else "Día",
                            checked = uiState.isNightMode,
                            icon = { ThemeDayNightCartoonIcon(isNightMode = uiState.isNightMode, size = 28.dp) },
                            onToggle = onToggleNightMode,
                            testTagName = "settings_night_mode_switch",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // BENTO 7: Configurable Speed Alert Card
                item(key = "bento_speed_alert") {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                        shadowElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSetSpeedAlertEnabled(!uiState.speedAlertEnabled) }
                                    .minimumInteractiveComponentSize()
                                    .testTag("settings_speed_alert_switch"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = AppIcons.Warning,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Aviso de velocidad",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (uiState.speedAlertEnabled) {
                                            "Pitido suave al pasarte +${uiState.speedAlertOffsetKmh} km/h"
                                        } else {
                                            "Solo aviso visual en pantalla"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = uiState.speedAlertEnabled,
                                    onCheckedChange = onSetSpeedAlertEnabled
                                )
                            }

                            if (uiState.speedAlertEnabled) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    SpeedAlertOptions.offsetsKmh.forEach { offset ->
                                        val selected = uiState.speedAlertOffsetKmh == offset
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = if (selected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.surfaceVariant,
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(50))
                                                .clickable { onSetSpeedAlertOffsetKmh(offset) }
                                                .minimumInteractiveComponentSize()
                                                .testTag("speed_offset_$offset")
                                        ) {
                                            Box(
                                                modifier = Modifier.padding(vertical = 8.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "+$offset km/h",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (selected) Color.White
                                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // BENTO 8: Block controls (Favoritos, Respaldo, Info, Novedades, Actualizaciones)
                item(key = "bento_data_section") {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                        shadowElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            SettingsSimpleRow(
                                title = "Otros lugares guardados",
                                subtitle = "Ver, agregar o borrar favoritos",
                                leading = { BookmarkCartoonIcon(size = 28.dp) },
                                onClick = onOpenSavedPlaces,
                                testTagName = "settings_open_saved_button"
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                            )
                            SettingsSimpleRow(
                                title = "Cargar respaldo local",
                                subtitle = "Restaura tus lugares y rutas guardadas",
                                leading = { ClipboardCartoonIcon(size = 28.dp) },
                                onClick = onImportBackupClick
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                            )
                            SettingsSimpleRow(
                                title = "¿Qué hace RutaSV Offline?",
                                subtitle = "Guía rápida de funciones sin internet",
                                leading = { CompassCartoonIcon(size = 28.dp) },
                                onClick = onOpenAppInfo
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                            )
                            SettingsSimpleRow(
                                title = "Novedades (v${OfflineNavigationController.APP_RELEASE_VERSION})",
                                subtitle = "Resumen de cambios recientes",
                                leading = { SparkleStarCartoonIcon(size = 28.dp) },
                                onClick = onOpenReleaseNotes
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                            )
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
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MapPinCartoonIcon(size = 26.dp)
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
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = when {
                                            isCheckingUpdate -> "Consultando última versión…"
                                            updateUiState is AppUpdateUiState.Available ->
                                                "Versión ${updateUiState.update.remoteVersion} disponible"
                                            updateUiState is AppUpdateUiState.Downloading ->
                                                "Descargando versión ${updateUiState.update.remoteVersion}"
                                            !manualUpdateStatusText.isNullOrBlank() -> manualUpdateStatusText
                                            else -> "Versión actual ${OfflineNavigationController.APP_RELEASE_VERSION}"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (isCheckingUpdate) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        strokeWidth = 2.5.dp
                                    )
                                } else if (updateUiState is AppUpdateUiState.Available) {
                                    Button(
                                        onClick = onStartAvailableUpdateClick,
                                        shape = RoundedCornerShape(50),
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Text(stringResource(R.string.update_action_now))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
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
}

@Composable
private fun StatMetricBlock(
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White.copy(alpha = 0.16f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.88f),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun BentoQuickPlaceCard(
    title: String,
    place: SavedPlaceEntity?,
    isWork: Boolean,
    icon: @Composable () -> Unit,
    onGo: () -> Unit,
    onPickOnMap: () -> Unit,
    onUseGps: () -> Unit,
    onDelete: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        shadowElevation = 2.dp,
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .clickable {
                if (place != null) onGo() else onPickOnMap()
            }
            .testTag(if (isWork) "bento_card_chamba" else "bento_card_casita")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                icon()
                if (onDelete != null) {
                    Text(
                        text = "Quitar",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onDelete)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = if (place != null) {
                    CoordinateParser.formatCoordinates(place.latitude, place.longitude)
                } else {
                    "Toca para fijar"
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (place != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(50))
                        .clickable(onClick = onPickOnMap)
                        .minimumInteractiveComponentSize()
                        .testTag(if (isWork) "settings_pick_work_button" else "settings_pick_home_button")
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Mapa",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(50))
                        .clickable(onClick = onUseGps)
                        .minimumInteractiveComponentSize()
                        .testTag(if (isWork) "settings_gps_work_button" else "settings_gps_home_button")
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Mi GPS",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BentoToggleTile(
    title: String,
    subtitle: String,
    checked: Boolean,
    icon: @Composable () -> Unit,
    onToggle: () -> Unit,
    testTagName: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = if (checked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
        else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (checked) 1.6.dp else 1.2.dp,
            color = if (checked) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
        ),
        shadowElevation = 2.dp,
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onToggle)
            .minimumInteractiveComponentSize()
            .testTag(testTagName)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                icon()
                Switch(checked = checked, onCheckedChange = { onToggle() })
            }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SettingsSimpleRow(
    title: String,
    subtitle: String,
    leading: @Composable () -> Unit,
    onClick: () -> Unit,
    trailingText: String? = null,
    testTagName: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (testTagName != null) Modifier.testTag(testTagName) else Modifier)
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(32.dp), contentAlignment = Alignment.Center) {
            leading()
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (trailingText != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = trailingText,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}
