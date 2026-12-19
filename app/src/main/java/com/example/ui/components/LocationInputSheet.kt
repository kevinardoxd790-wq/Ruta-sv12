package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ElSalvadorPlaces
import com.example.data.local.OfflinePlaceFtsEntity
import com.example.data.local.OfflinePlaceMatch
import com.example.data.local.RouteHistoryEntity
import com.example.data.local.SavedPlaceEntity
import com.example.data.local.SearchedLocationEntity
import com.example.ui.MainViewModel
import com.example.ui.theme.AppIcons
import com.example.util.CoordinateParseResult
import com.example.util.CoordinateParser
import com.example.util.GoogleMapsLinkResolver

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocationInputSheet(
    savedPlaces: List<SavedPlaceEntity>,
    homePlace: SavedPlaceEntity?,
    workPlace: SavedPlaceEntity?,
    searchedLocations: List<SearchedLocationEntity>,
    routeHistory: List<RouteHistoryEntity>,
    query: String,
    offlineSearchResults: List<OfflinePlaceMatch>,
    isIndexingOfflinePlaces: Boolean,
    indexedPlacesCount: Int,
    onQueryChanged: (String) -> Unit,
    onDismiss: () -> Unit,
    onSelectDestination: (lat: Double, lon: Double, label: String?) -> Unit,
    onSelectSearchedDestination: (lat: Double, lon: Double, label: String, category: String, subtitle: String, rawQuery: String) -> Unit,
    onOpenHistoryItem: (RouteHistoryEntity) -> Unit,
    onDeleteSearchedLocation: (Int) -> Unit,
    onDeleteHistoryItem: (Int) -> Unit,
    onClearHistory: () -> Unit,
    onSelectOrigin: (lat: Double, lon: Double, label: String?) -> Unit,
    onUseGpsOrigin: () -> Unit,
    onQuickHomeOrWork: (Boolean) -> Unit,
    onStartSelectHomeOrWork: (Boolean) -> Unit,
    onOpenSavedPlace: (SavedPlaceEntity) -> Unit,
    onOpenCrosshair: () -> Unit,
    onOpenSavedPlaces: () -> Unit,
    onPasteLinkClick: () -> Unit,
    onOpenContacts: () -> Unit,
    onOpenCalendar: () -> Unit,
    userNickname: String = ""
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val clipboard = LocalClipboardManager.current
    var parseResult by remember { mutableStateOf<CoordinateParseResult>(CoordinateParseResult.Empty) }

    LaunchedEffect(query) {
        parseResult = CoordinateParser.parse(query)
        if (parseResult !is CoordinateParseResult.Success && query.isNotBlank()) {
            parseResult = GoogleMapsLinkResolver.resolve(query)
        }
    }

    val filteredSaved = remember(query, savedPlaces) {
        val q = OfflinePlaceFtsEntity.normalizeText(query)
        if (q.isEmpty()) savedPlaces.take(5)
        else savedPlaces.filter {
            OfflinePlaceFtsEntity.normalizeText(it.name).contains(q) ||
                OfflinePlaceFtsEntity.normalizeText(it.notes).contains(q) ||
                OfflinePlaceFtsEntity.normalizeText(it.category).contains(q)
        }
    }

    val filteredRecentSearches = remember(query, searchedLocations) {
        val q = OfflinePlaceFtsEntity.normalizeText(query)
        if (q.isEmpty()) searchedLocations.take(6)
        else searchedLocations.filter {
            it.normalizedName.contains(q) ||
                OfflinePlaceFtsEntity.normalizeText(it.searchQuery).contains(q) ||
                OfflinePlaceFtsEntity.normalizeText(it.subtitle).contains(q)
        }.take(6)
    }

    val recentHistory = remember(routeHistory) { routeHistory.take(4) }

    val filteredGazetteer = remember(query) {
        ElSalvadorPlaces.search(query)
    }

        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
        ) {
            KeepScreenOnEffect()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 20.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (query.isEmpty()) {
                                Text(
                                    text = "¿Para dónde vamos?",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = query,
                                onValueChange = onQueryChanged,
                                singleLine = true,
                                textStyle = MaterialTheme.typography.titleMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("location_input_field")
                            )
                        }
                        if (query.isNotEmpty()) {
                            IconButton(
                                onClick = { onQueryChanged("") },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Limpiar texto",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            IconButton(
                                onClick = {
                                    val text = clipboard.getText()?.text
                                    if (!text.isNullOrBlank()) {
                                        onQueryChanged(text)
                                    } else {
                                        onPasteLinkClick()
                                    }
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("paste_clipboard_button")
                            ) {
                                Icon(
                                    imageVector = AppIcons.ContentPaste,
                                    contentDescription = "Pegar enlace o coordenadas",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                if (isIndexingOfflinePlaces) {
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                    )
                }

                Spacer(Modifier.height(14.dp))

                if (query.trim().isEmpty()) {
                    RutaSvOfflineReadyPill()
                    Spacer(Modifier.height(10.dp))
                    RutaSvQuickDashboardGrid(
                        savedPlaces = savedPlaces,
                        onQuickHomeOrWork = onQuickHomeOrWork,
                        onOpenSavedPlaces = {
                            onDismiss()
                            onOpenSavedPlaces()
                        },
                        onOpenCrosshair = {
                            onDismiss()
                            onOpenCrosshair()
                        },
                        onOpenSavedPlace = onOpenSavedPlace
                    )
                    Spacer(Modifier.height(12.dp))
                    RutaSvCategoryTilesRow(
                        onOpenSavedPlaces = {
                            onDismiss()
                            onOpenSavedPlaces()
                        },
                        onSearchCategory = { categoryQuery ->
                            onQueryChanged(categoryQuery)
                        }
                    )
                    Spacer(Modifier.height(12.dp))
                }

            // Instant Coordinate Recognition Card with local naming
            when (val currentResult = parseResult) {
                is CoordinateParseResult.Success -> {
                    var customName by remember(
                        currentResult.latitude,
                        currentResult.longitude,
                        currentResult.label
                    ) {
                        mutableStateOf(currentResult.label.orEmpty())
                    }

                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.LocationOn,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = currentResult.label ?: "Ubicación detectada",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = CoordinateParser.formatCoordinates(
                                            currentResult.latitude,
                                            currentResult.longitude
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                            if (!currentResult.isInsideElSalvador) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Aviso: estas coordenadas están fuera de los límites de El Salvador.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = customName,
                                onValueChange = { customName = it },
                                label = { Text("Nombre para recordar en tu teléfono (opcional)") },
                                placeholder = { Text("Ej. Bodega Soyapango, Casa abuela…") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("parsed_coord_custom_name_input")
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        val cleanLabel = customName.trim().ifEmpty { currentResult.label.orEmpty().trim() }
                                        if (cleanLabel.isNotEmpty()) {
                                            onSelectSearchedDestination(
                                                currentResult.latitude,
                                                currentResult.longitude,
                                                cleanLabel,
                                                "Guardado local",
                                                "Ubicación guardada en tu teléfono",
                                                query
                                            )
                                        } else {
                                            onSelectDestination(
                                                currentResult.latitude,
                                                currentResult.longitude,
                                                null
                                            )
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("go_parsed_coords_button")
                                ) {
                                    Icon(AppIcons.Directions, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Ir aquí")
                                }
                                OutlinedButton(
                                    onClick = {
                                        val cleanLabel = customName.trim().ifEmpty { currentResult.label }
                                        onSelectOrigin(
                                            currentResult.latitude,
                                            currentResult.longitude,
                                            cleanLabel
                                        )
                                        onDismiss()
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("set_parsed_origin_button")
                                ) {
                                    Text("Usar inicio")
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }

                is CoordinateParseResult.ShortenedLinkWarning -> {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                Icons.Default.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "Enlace corto detectado (${currentResult.url}). Sin internet no se puede expandir. Pide que te copien las coordenadas numéricas (ej. 13.6929, -89.2182) o compartan el enlace completo de Google Maps.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }

                else -> Unit
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (query.trim().isEmpty()) {
                    rutaSvSearchHomeSections(
                        routeHistory = routeHistory,
                        homePlace = homePlace,
                        workPlace = workPlace,
                        onOpenHistoryItem = onOpenHistoryItem,
                        onDeleteHistoryItem = onDeleteHistoryItem,
                        onClearHistory = onClearHistory,
                        onStartSelectHomeOrWork = onStartSelectHomeOrWork,
                        onOpenCrosshair = onOpenCrosshair,
                        onPasteLinkClick = {
                            val text = clipboard.getText()?.text
                            if (!text.isNullOrBlank()) {
                                onQueryChanged(text)
                            } else {
                                onPasteLinkClick()
                            }
                        },
                        onOpenSavedPlaces = onOpenSavedPlaces,
                        onOpenContacts = onOpenContacts,
                        onOpenCalendar = onOpenCalendar,
                        keyPrefix = "sheet",
                        userNickname = userNickname
                    )
                } else {
                    if (filteredSaved.isNotEmpty()) {
                        item {
                            Text(
                                text = "TUS LUGARES GUARDADOS",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        }
                        items(filteredSaved, key = { "saved_${it.id}" }) { place ->
                            PlaceSuggestionRow(
                                title = place.name,
                                subtitle = "${place.category} • ${CoordinateParser.formatCoordinates(place.latitude, place.longitude)}",
                                distanceLabel = null,
                                leadingIcon = AppIcons.Bookmark,
                                highlighted = true,
                                onClick = {
                                    onSelectDestination(place.latitude, place.longitude, place.name)
                                }
                            )
                        }
                        item { HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp)) }
                    }

                    if (filteredRecentSearches.isNotEmpty()) {
                        item {
                            Text(
                                text = "BÚSQUEDAS EN ESTE TELÉFONO",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        }
                        items(filteredRecentSearches, key = { "recent_search_${it.id}" }) { searched ->
                            PlaceSuggestionRow(
                                title = searched.name,
                                subtitle = "${searched.category} • ${searched.subtitle}",
                                distanceLabel = null,
                                leadingIcon = AppIcons.History,
                                highlighted = false,
                                onClick = {
                                    onSelectSearchedDestination(
                                        searched.latitude,
                                        searched.longitude,
                                        searched.name,
                                        searched.category,
                                        searched.subtitle,
                                        query.ifBlank { searched.searchQuery }
                                    )
                                },
                                onDeleteClick = { onDeleteSearchedLocation(searched.id) }
                            )
                        }
                        item { HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp)) }
                    }

                    if (query.trim().length >= 2) {
                        item {
                            Text(
                                text = "LUGARES Y CALLES EN EL SALVADOR (OFFLINE)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        }
                        if (offlineSearchResults.isNotEmpty()) {
                            items(
                                items = offlineSearchResults,
                                key = { "fts_${it.name}_${it.latitude}_${it.longitude}_${it.category}" }
                            ) { match ->
                                val distText = match.distanceMeters?.let { "a ${MainViewModel.formatDistance(it)}" }
                                PlaceSuggestionRow(
                                    title = match.name,
                                    subtitle = "${match.category} • ${match.subtitle}",
                                    distanceLabel = distText,
                                    leadingIcon = Icons.Default.LocationOn,
                                    highlighted = false,
                                    onClick = {
                                        onSelectSearchedDestination(
                                            match.latitude,
                                            match.longitude,
                                            match.name,
                                            match.category,
                                            match.subtitle,
                                            query
                                        )
                                    }
                                )
                            }
                        } else if (filteredGazetteer.isNotEmpty()) {
                            items(filteredGazetteer, key = { "sv_${it.id}" }) { place ->
                                PlaceSuggestionRow(
                                    title = place.name,
                                    subtitle = "${place.type} • ${place.department}",
                                    distanceLabel = null,
                                    leadingIcon = Icons.Default.LocationOn,
                                    highlighted = false,
                                    onClick = {
                                        onSelectSearchedDestination(
                                            place.latitude,
                                            place.longitude,
                                            place.name,
                                            place.type,
                                            place.department,
                                            query
                                        )
                                    }
                                )
                            }
                        } else if (parseResult !is CoordinateParseResult.Success) {
                            item {
                                Text(
                                    text = if (isIndexingOfflinePlaces) {
                                        "Terminando de indexar el mapa offline… intenta de nuevo en unos segundos."
                                    } else {
                                        "No se encontró ese nombre en el mapa offline. Prueba otro nombre de calle, edificio o pega coordenadas."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaceSuggestionRow(
    title: String,
    subtitle: String,
    distanceLabel: String?,
    leadingIcon: ImageVector,
    highlighted: Boolean,
    onClick: () -> Unit,
    onDeleteClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .padding(start = 10.dp, end = if (onDeleteClick != null) 2.dp else 10.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .background(
                    color = if (highlighted) MaterialTheme.colorScheme.secondaryContainer
                    else MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(10.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = if (highlighted) MaterialTheme.colorScheme.secondary
                else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (distanceLabel != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = distanceLabel,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        if (onDeleteClick != null) {
            IconButton(
                onClick = onDeleteClick,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    AppIcons.DeleteOutline,
                    contentDescription = "Eliminar registro local",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
