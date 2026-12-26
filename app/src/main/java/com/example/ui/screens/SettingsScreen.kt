package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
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
import com.example.ui.components.KeepScreenOnEffect
import com.example.ui.components.MotoCartoonIcon
import com.example.ui.components.NicknameEditorDialog
import com.example.ui.components.VibrantIconBadge
import com.example.ui.theme.AppIcons
import com.example.update.AppUpdateUiState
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
    onSelectProfile: (RouteProfile) -> Unit = {},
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
                        fontWeight = FontWeight.ExtraBold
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
                // BENTO 1: Clean Profile Pill (no mascot)
                item(key = "bento_profile") {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .clickable { showNicknameDialog = true }
                            .testTag("settings_profile_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color(0xFF0B325B),
                                shadowElevation = 4.dp,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
                                modifier = Modifier.size(54.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_rutasv_logo),
                                    contentDescription = "Logo RutaSV Offline",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(54.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                )
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (uiState.userNickname.isNotBlank()) {
                                        "¡Hola, ${uiState.userNickname}!"
                                    } else {
                                        "Viajero RutaSV"
                                    },
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Toca para editar tu apodo • 100% offline",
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

                // BENTO 2: Offline Trip Summary Card
                item(key = "bento_trip_summary") {
                    Surface(
                        shape = RoundedCornerShape(26.dp),
                        shadowElevation = 4.dp,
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
                                            Color(0xFF0284C7),
                                            Color(0xFF1D4ED8)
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
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = Color.White.copy(alpha = 0.22f)
                                    ) {
                                        Text(
                                            text = "En tu teléfono",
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

                // BENTO 3: Travel Mode Selector (Carro / Moto / A pie)
                item(key = "bento_travel_mode") {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                        shadowElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 15.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Modo de viaje",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                RouteProfile.entries.forEach { profile ->
                                    val selected = uiState.selectedProfile == profile
                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = if (selected) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                        border = BorderStroke(
                                            if (selected) 2.dp else 1.dp,
                                            if (selected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(18.dp))
                                            .clickable { onSelectProfile(profile) }
                                            .minimumInteractiveComponentSize()
                                            .testTag("settings_profile_${profile.name.lowercase()}")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            when (profile) {
                                                RouteProfile.CAR -> Icon(
                                                    imageVector = AppIcons.DirectionsCar,
                                                    contentDescription = profile.label,
                                                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(24.dp)
                                                )
                                                RouteProfile.MOTO -> MotoCartoonIcon(
                                                    size = 24.dp,
                                                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                RouteProfile.FOOT -> Icon(
                                                    imageVector = AppIcons.DirectionsWalk,
                                                    contentDescription = profile.label,
                                                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(24.dp)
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

                // BENTO 4: Side-by-side quick toggles (Voz & Mapa Día/Noche)
                item(key = "bento_quick_toggles") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        BentoToggleTile(
                            title = "Voz",
                            subtitle = if (uiState.isVoiceEnabled) "Activa" else "Silenciada",
                            checked = uiState.isVoiceEnabled,
                            startColor = Color(0xFF10B981),
                            endColor = Color(0xFF059669),
                            icon = {
                                Icon(
                                    imageVector = if (uiState.isVoiceEnabled) AppIcons.VolumeUp else AppIcons.VolumeOff,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            onToggle = onToggleVoice,
                            testTagName = "settings_voice_switch",
                            modifier = Modifier.weight(1f)
                        )
                        BentoToggleTile(
                            title = "Mapa",
                            subtitle = if (uiState.isNightMode) "Noche" else "Día",
                            checked = uiState.isNightMode,
                            startColor = if (uiState.isNightMode) Color(0xFF6366F1) else Color(0xFFF59E0B),
                            endColor = if (uiState.isNightMode) Color(0xFF4338CA) else Color(0xFFD97706),
                            icon = {
                                Icon(
                                    imageVector = if (uiState.isNightMode) AppIcons.DarkMode else AppIcons.LightMode,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            onToggle = onToggleNightMode,
                            testTagName = "settings_night_mode_switch",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // BENTO 5: App & Data Controls
                item(key = "bento_data_section") {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                        shadowElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            SettingsBadgeRow(
                                title = "Favoritos",
                                subtitle = if (savedPlaces.isEmpty()) "Sin lugares guardados aún" else "${savedPlaces.size} lugares guardados",
                                startColor = Color(0xFFF59E0B),
                                endColor = Color(0xFFD97706),
                                icon = {
                                    Icon(AppIcons.Bookmark, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                                },
                                onClick = onOpenSavedPlaces,
                                testTagName = "settings_open_saved_button"
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                            )
                            SettingsBadgeRow(
                                title = "Cargar respaldo local",
                                subtitle = "Restaura tus lugares y rutas guardadas",
                                startColor = Color(0xFF8B5CF6),
                                endColor = Color(0xFF6D28D9),
                                icon = {
                                    Icon(AppIcons.ContentPaste, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                                },
                                onClick = onImportBackupClick
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                            )
                            SettingsBadgeRow(
                                title = "¿Qué hace RutaSV Offline?",
                                subtitle = "Guía rápida de funciones sin internet",
                                startColor = Color(0xFF0EA5E9),
                                endColor = Color(0xFF0284C7),
                                icon = {
                                    Icon(AppIcons.Explore, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                                },
                                onClick = onOpenAppInfo
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                            )
                            SettingsBadgeRow(
                                title = "Novedades (v${OfflineNavigationController.APP_RELEASE_VERSION})",
                                subtitle = "Resumen de cambios recientes",
                                startColor = Color(0xFFEC4899),
                                endColor = Color(0xFFDB2777),
                                icon = {
                                    Icon(AppIcons.Directions, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                                },
                                onClick = onOpenReleaseNotes
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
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
                                VibrantIconBadge(
                                    startColor = Color(0xFF10B981),
                                    endColor = Color(0xFF047857),
                                    size = 38.dp,
                                    cornerRadius = 12.dp
                                ) {
                                    Icon(AppIcons.MyLocation, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                                }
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
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = when {
                                            isCheckingUpdate -> "Consultando última versión…"
                                            updateUiState is AppUpdateUiState.Available -> "Versión ${updateUiState.update.remoteVersion} disponible"
                                            updateUiState is AppUpdateUiState.Downloading -> "Descargando versión ${updateUiState.update.remoteVersion}"
                                            !manualUpdateStatusText.isNullOrBlank() -> manualUpdateStatusText
                                            else -> "Versión actual ${OfflineNavigationController.APP_RELEASE_VERSION}"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                when {
                                    isCheckingUpdate -> CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        strokeWidth = 2.5.dp
                                    )
                                    updateUiState is AppUpdateUiState.Available -> Button(
                                        onClick = onStartAvailableUpdateClick,
                                        shape = RoundedCornerShape(50),
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Text(stringResource(R.string.update_action_now), fontWeight = FontWeight.Bold)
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
            onSave = { newNick ->
                showNicknameDialog = false
                onSaveUserNickname(newNick)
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
    Column(modifier = modifier) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.85f)
        )
    }
}

@Composable
private fun BentoToggleTile(
    title: String,
    subtitle: String,
    checked: Boolean,
    startColor: Color,
    endColor: Color,
    icon: @Composable () -> Unit,
    onToggle: () -> Unit,
    testTagName: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        shadowElevation = 2.dp,
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onToggle)
            .minimumInteractiveComponentSize()
            .testTag(testTagName)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                VibrantIconBadge(
                    startColor = startColor,
                    endColor = endColor,
                    size = 38.dp,
                    cornerRadius = 12.dp
                ) {
                    icon()
                }
                Switch(
                    checked = checked,
                    onCheckedChange = { onToggle() }
                )
            }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SettingsBadgeRow(
    title: String,
    subtitle: String,
    startColor: Color,
    endColor: Color,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
    testTagName: String? = null
) {
    val mod = Modifier
        .fillMaxWidth()
        .clickable(onClick = onClick)
        .minimumInteractiveComponentSize()
        .padding(horizontal = 16.dp, vertical = 14.dp)
    Row(
        modifier = if (testTagName != null) mod.testTag(testTagName) else mod,
        verticalAlignment = Alignment.CenterVertically
    ) {
        VibrantIconBadge(
            startColor = startColor,
            endColor = endColor,
            size = 38.dp,
            cornerRadius = 12.dp
        ) {
            icon()
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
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
