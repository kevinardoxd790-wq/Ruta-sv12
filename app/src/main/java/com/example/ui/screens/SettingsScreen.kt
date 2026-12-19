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
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.VoiceStyle
import com.example.data.local.SavedPlaceEntity
import com.example.map.RouteProfile
import com.example.navigation.OfflineNavigationController
import com.example.ui.MainUiState
import com.example.ui.components.BookmarkCartoonIcon
import com.example.ui.components.BriefcaseCartoonIcon
import com.example.ui.components.BuddyMood
import com.example.ui.components.ClipboardCartoonIcon
import com.example.ui.components.CompassCartoonIcon
import com.example.ui.components.HouseCartoonIcon
import com.example.ui.components.KeepScreenOnEffect
import com.example.ui.components.MapPinCartoonIcon
import com.example.ui.components.NicknameEditorDialog
import com.example.ui.components.RutaSvBuddyMascot
import com.example.ui.components.RutaSvMascot
import com.example.ui.components.SparkleStarCartoonIcon
import com.example.ui.components.ThemeDayNightCartoonIcon
import com.example.ui.components.VoiceCartoonIcon
import com.example.ui.theme.AppIcons
import com.example.update.AppUpdateUiState
import com.example.util.CoordinateParser

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    uiState: MainUiState,
    savedPlaces: List<SavedPlaceEntity>,
    updateUiState: AppUpdateUiState,
    isCheckingUpdate: Boolean,
    manualUpdateStatusText: String?,
    onBack: () -> Unit,
    onSaveUserNickname: (String) -> Unit,
    onSelectMascot: (RutaSvMascot) -> Unit,
    onSelectHomeOrWorkOnMap: (isWork: Boolean) -> Unit,
    onUseGpsForHomeOrWork: (isWork: Boolean) -> Unit,
    onDeletePlace: (Int) -> Unit,
    onOpenSavedPlaces: () -> Unit,
    onToggleNightMode: () -> Unit,
    onToggleVoice: () -> Unit,
    onSelectVoiceStyle: (VoiceStyle) -> Unit,
    onPreviewVoiceStyle: () -> Unit,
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
                it.name.equals("Casa", ignoreCase = true)
        }
    }
    val workPlace = remember(savedPlaces) {
        savedPlaces.firstOrNull {
            it.category.equals("Trabajo", ignoreCase = true) ||
                it.name.equals("Trabajo", ignoreCase = true)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                title = {
                    Text(
                        text = "Configuración",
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
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 1. Profile & Nickname card
                item(key = "settings_profile_card") {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.outline),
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
                                .padding(horizontal = 18.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RutaSvBuddyMascot(
                                size = 80.dp,
                                mood = BuddyMood.WAVING
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (uiState.userNickname.isNotBlank()) {
                                        "¡Hola, ${uiState.userNickname}!"
                                    } else {
                                        "¡Hola, viajero!"
                                    },
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (uiState.userNickname.isNotBlank()) {
                                        "Toca para cambiar tu nombre o apodo"
                                    } else {
                                        "Pon tu nombre o un apodo local"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = "Editar apodo",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // 1b. Salvadoran Mascot Picker
                item(key = "settings_mascot_picker") {
                    SettingsSectionTitle("Elige tu mascota")
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.outline),
                        shadowElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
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
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.primaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                            },
                                            border = BorderStroke(
                                                width = if (selected) 2.2.dp else 1.dp,
                                                color = if (selected) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.outline
                                                }
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(16.dp))
                                                .clickable { onSelectMascot(mascot) }
                                                .minimumInteractiveComponentSize()
                                                .testTag("settings_mascot_${mascot.id}")
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 8.dp, vertical = 12.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                RutaSvBuddyMascot(
                                                    size = 90.dp,
                                                    mood = if (selected) BuddyMood.READY else BuddyMood.HAPPY,
                                                    mascot = mascot,
                                                    interactive = false,
                                                    animate = selected
                                                )
                                                Text(
                                                    text = mascot.label,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (selected) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurface
                                                    },
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = if (selected) "Activa • ${mascot.subtitle}" else mascot.subtitle,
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

                // 2. Casa, Trabajo & Saved Places
                item(key = "settings_places_section") {
                    SettingsSectionTitle("Tus lugares")
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.outline),
                        shadowElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            EditableShortcutPlaceBlock(
                                title = "Casa",
                                place = homePlace,
                                isWork = false,
                                icon = { HouseCartoonIcon(size = 30.dp) },
                                onPickOnMap = { onSelectHomeOrWorkOnMap(false) },
                                onUseGps = { onUseGpsForHomeOrWork(false) },
                                onDelete = homePlace?.let { p -> { onDeletePlace(p.id) } }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outline
                            )
                            EditableShortcutPlaceBlock(
                                title = "Trabajo",
                                place = workPlace,
                                isWork = true,
                                icon = { BriefcaseCartoonIcon(size = 30.dp) },
                                onPickOnMap = { onSelectHomeOrWorkOnMap(true) },
                                onUseGps = { onUseGpsForHomeOrWork(true) },
                                onDelete = workPlace?.let { p -> { onDeletePlace(p.id) } }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outline
                            )
                            SettingsSimpleRow(
                                title = "Otros lugares guardados",
                                subtitle = "Ver, agregar o borrar favoritos",
                                leading = { BookmarkCartoonIcon(size = 28.dp) },
                                onClick = onOpenSavedPlaces,
                                testTagName = "settings_open_saved_button"
                            )
                        }
                    }
                }

                // 3. Map & Navigation preferences
                item(key = "settings_nav_section") {
                    SettingsSectionTitle("Mapa y guía")
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.outline),
                        shadowElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            SettingsSwitchRow(
                                title = "Modo noche",
                                subtitle = if (uiState.isNightMode) "Mapa oscuro activo" else "Mapa blanco con zonas verdes",
                                checked = uiState.isNightMode,
                                leading = { ThemeDayNightCartoonIcon(isNightMode = uiState.isNightMode, size = 28.dp) },
                                onToggle = onToggleNightMode,
                                testTagName = "settings_night_mode_switch"
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outline
                            )
                            SettingsSwitchRow(
                                title = "Voz de navegación",
                                subtitle = if (uiState.isVoiceEnabled) "Indicaciones por voz activas" else "Guía silenciada",
                                checked = uiState.isVoiceEnabled,
                                leading = { VoiceCartoonIcon(enabled = uiState.isVoiceEnabled, size = 28.dp) },
                                onToggle = onToggleVoice,
                                testTagName = "settings_voice_switch"
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outline
                            )
                            VoiceStylePickerBlock(
                                selectedStyle = uiState.voiceStyle,
                                isVoiceEnabled = uiState.isVoiceEnabled,
                                onSelectStyle = onSelectVoiceStyle,
                                onPreviewVoice = onPreviewVoiceStyle
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outline
                            )
                            SettingsSimpleRow(
                                title = "Modo de viaje",
                                subtitle = if (uiState.selectedProfile == RouteProfile.CAR) "Carro / Moto" else "A pie",
                                leading = {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (uiState.selectedProfile == RouteProfile.CAR) {
                                                AppIcons.DirectionsCar
                                            } else {
                                                AppIcons.DirectionsWalk
                                            },
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                },
                                onClick = onToggleProfile,
                                trailingText = "Cambiar",
                                testTagName = "settings_vehicle_row"
                            )
                        }
                    }
                }

                // 4. Data & Updates
                item(key = "settings_data_section") {
                    SettingsSectionTitle("Datos y aplicación")
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.outline),
                        shadowElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            SettingsSimpleRow(
                                title = "Cargar respaldo local",
                                subtitle = "Restaura tus lugares y rutas guardadas",
                                leading = { ClipboardCartoonIcon(size = 28.dp) },
                                onClick = onImportBackupClick
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outline
                            )
                            SettingsSimpleRow(
                                title = "¿Qué hace RutaSV Offline?",
                                subtitle = "Guía rápida de funciones sin internet",
                                leading = { CompassCartoonIcon(size = 28.dp) },
                                onClick = onOpenAppInfo
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outline
                            )
                            SettingsSimpleRow(
                                title = "Novedades (v${OfflineNavigationController.APP_RELEASE_VERSION})",
                                subtitle = "Resumen de cambios recientes",
                                leading = { SparkleStarCartoonIcon(size = 28.dp) },
                                onClick = onOpenReleaseNotes
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outline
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
private fun SettingsSectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 6.dp)
    )
}

@Composable
private fun EditableShortcutPlaceBlock(
    title: String,
    place: SavedPlaceEntity?,
    isWork: Boolean,
    icon: @Composable () -> Unit,
    onPickOnMap: () -> Unit,
    onUseGps: () -> Unit,
    onDelete: (() -> Unit)?
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            icon()
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (place != null) {
                        CoordinateParser.formatCoordinates(place.latitude, place.longitude)
                    } else {
                        "Sin configurar todavía"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (place != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (onDelete != null) {
                TextButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag(if (isWork) "settings_delete_work_button" else "settings_delete_home_button")
                ) {
                    Text(
                        text = "Quitar",
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalButton(
                onClick = onPickOnMap,
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag(if (isWork) "settings_pick_work_button" else "settings_pick_home_button")
            ) {
                Text(
                    text = if (place != null) "Cambiar en mapa" else "Fijar en mapa",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            OutlinedButton(
                onClick = onUseGps,
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag(if (isWork) "settings_gps_work_button" else "settings_gps_home_button")
            ) {
                Text("Usar mi GPS")
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    leading: @Composable () -> Unit,
    onToggle: () -> Unit,
    testTagName: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .minimumInteractiveComponentSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag(testTagName),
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
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = { onToggle() })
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

@Composable
private fun VoiceStylePickerBlock(
    selectedStyle: VoiceStyle,
    isVoiceEnabled: Boolean,
    onSelectStyle: (VoiceStyle) -> Unit,
    onPreviewVoice: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Estilo de voz",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = selectedStyle.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(
                onClick = onPreviewVoice,
                enabled = isVoiceEnabled,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("settings_preview_voice_button")
            ) {
                Text(
                    text = "Probar voz",
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            VoiceStyle.entries.forEach { style ->
                val selected = selectedStyle == style
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (selected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                    },
                    border = BorderStroke(
                        width = if (selected) 2.dp else 1.dp,
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outline
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onSelectStyle(style) }
                        .minimumInteractiveComponentSize()
                        .testTag("settings_voice_style_${style.id}")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = style.label,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (style == VoiceStyle.SALVADORAN) "Al azar • Emoción" else "Clásica • Directa",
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
