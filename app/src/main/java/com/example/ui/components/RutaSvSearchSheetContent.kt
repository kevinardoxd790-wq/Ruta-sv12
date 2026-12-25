package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.RouteHistoryEntity
import com.example.data.local.SavedPlaceEntity
import com.example.ui.theme.AppIcons

/**
 * Playful square category cards matching Screenshot 2 — every tile runs a real
 * offline POI search against the bundled El Salvador FTS index.
 */
@Composable
fun RutaSvCategoryTilesRow(
    onOpenSavedPlaces: () -> Unit,
    onSearchCategory: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        RutaSvCategoryTile(
            label = "Guardados",
            testTagName = "category_saved_tile",
            onClick = onOpenSavedPlaces
        ) { BookmarkCartoonIcon(size = 28.dp) }

        RutaSvCategoryTile(
            label = "Combustible",
            testTagName = "category_fuel_tile",
            onClick = { onSearchCategory("Gasolinera") }
        ) { FuelCartoonIcon(size = 28.dp) }

        RutaSvCategoryTile(
            label = "Pupuserías",
            testTagName = "category_pupusas_tile",
            onClick = { onSearchCategory("Pupuseria") }
        ) { PupusaCartoonIcon(size = 28.dp) }

        RutaSvCategoryTile(
            label = "Comida",
            testTagName = "category_food_tile",
            onClick = { onSearchCategory("Comida") }
        ) { FoodCartoonIcon(size = 28.dp) }

        RutaSvCategoryTile(
            label = "Farmacias",
            testTagName = "category_pharmacy_tile",
            onClick = { onSearchCategory("Farmacia") }
        ) { PharmacyCartoonIcon(size = 28.dp) }

        RutaSvCategoryTile(
            label = "Cafecito",
            testTagName = "category_coffee_tile",
            onClick = { onSearchCategory("Cafe") }
        ) { CoffeeCartoonIcon(size = 28.dp) }

        RutaSvCategoryTile(
            label = "Salud",
            testTagName = "category_health_tile",
            onClick = { onSearchCategory("Salud") }
        ) { HospitalCartoonIcon(size = 28.dp) }

        RutaSvCategoryTile(
            label = "Parques",
            testTagName = "category_parks_tile",
            onClick = { onSearchCategory("Parque") }
        ) { ParkCartoonIcon(size = 28.dp) }

        RutaSvCategoryTile(
            label = "Bancos",
            testTagName = "category_banks_tile",
            onClick = { onSearchCategory("Banco") }
        ) { BankCartoonIcon(size = 28.dp) }
    }
}

@Composable
private fun RutaSvCategoryTile(
    label: String,
    testTagName: String,
    onClick: () -> Unit,
    iconContent: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = Modifier
            .width(92.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .testTag(testTagName)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            iconContent()
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

/**
 * Subtle proud offline readiness indicator highlighting RutaSV Offline's core advantage.
 */
@Composable
fun RutaSvOfflineReadyPill(modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            )
            Text(
                text = "Mapa listo sin datos • El Salvador",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

/**
 * Distinct 2x2 RutaSV quick-access dashboard replacing the horizontal Waze row.
 */
@Composable
fun RutaSvQuickDashboardGrid(
    savedPlaces: List<SavedPlaceEntity>,
    onQuickHomeOrWork: (isWork: Boolean) -> Unit,
    onOpenSavedPlaces: () -> Unit,
    onOpenCrosshair: () -> Unit,
    onOpenSavedPlace: (SavedPlaceEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val extraSaved = savedPlaces.filterNot {
        it.category.equals("Casa", ignoreCase = true) ||
            it.name.equals("Casa", ignoreCase = true) ||
            it.category.equals("Trabajo", ignoreCase = true) ||
            it.name.equals("Trabajo", ignoreCase = true)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RutaSvDashboardTile(
                label = "Casa",
                subtitle = "Pa' la casita",
                testTagName = "quick_home_button",
                onClick = { onQuickHomeOrWork(false) },
                modifier = Modifier.weight(1f)
            ) { HouseCartoonIcon(size = 26.dp) }

            RutaSvDashboardTile(
                label = "Trabajo",
                subtitle = "Pa' la chamba",
                testTagName = "quick_work_button",
                onClick = { onQuickHomeOrWork(true) },
                modifier = Modifier.weight(1f)
            ) { BriefcaseCartoonIcon(size = 26.dp) }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RutaSvDashboardTile(
                label = "Guardados",
                subtitle = if (savedPlaces.isEmpty()) "Ver lista" else "${savedPlaces.size} lugares",
                testTagName = "dashboard_saved_button",
                onClick = onOpenSavedPlaces,
                modifier = Modifier.weight(1f)
            ) { BookmarkCartoonIcon(size = 24.dp) }

            RutaSvDashboardTile(
                label = "Fijar pin",
                subtitle = "Elegir en mapa",
                testTagName = "dashboard_pin_button",
                onClick = onOpenCrosshair,
                modifier = Modifier.weight(1f)
            ) { MapPinCartoonIcon(size = 24.dp) }
        }

        if (extraSaved.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                extraSaved.forEach { place ->
                    RutaSvQuickCard(
                        label = place.name,
                        testTagName = "quick_saved_${place.id}",
                        onClick = { onOpenSavedPlace(place) }
                    ) {
                        BookmarkCartoonIcon(size = 22.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun RutaSvDashboardTile(
    label: String,
    subtitle: String,
    testTagName: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconContent: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shadowElevation = 1.dp,
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .testTag(testTagName)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                iconContent()
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Horizontal shortcut cards kept for backward compatibility.
 */
@Composable
fun RutaSvQuickPlaceCardsRow(
    savedPlaces: List<SavedPlaceEntity>,
    onQuickHomeOrWork: (isWork: Boolean) -> Unit,
    onOpenSavedPlace: (SavedPlaceEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val extraSaved = savedPlaces.filterNot {
        it.category.equals("Casa", ignoreCase = true) ||
            it.name.equals("Casa", ignoreCase = true) ||
            it.category.equals("Trabajo", ignoreCase = true) ||
            it.name.equals("Trabajo", ignoreCase = true)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        RutaSvQuickCard(
            label = "Casa",
            testTagName = "quick_home_button",
            onClick = { onQuickHomeOrWork(false) }
        ) {
            HouseCartoonIcon(size = 26.dp)
        }
        RutaSvQuickCard(
            label = "Trabajo",
            testTagName = "quick_work_button",
            onClick = { onQuickHomeOrWork(true) }
        ) {
            BriefcaseCartoonIcon(size = 26.dp)
        }
        extraSaved.forEach { place ->
            RutaSvQuickCard(
                label = place.name,
                testTagName = "quick_saved_${place.id}",
                onClick = { onOpenSavedPlace(place) }
            ) {
                BookmarkCartoonIcon(size = 24.dp)
            }
        }
    }
}

@Composable
private fun RutaSvQuickCard(
    label: String,
    testTagName: String,
    onClick: () -> Unit,
    iconContent: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
        shadowElevation = 2.dp,
        modifier = Modifier
            .widthIn(min = 112.dp, max = 164.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .testTag(testTagName)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                contentAlignment = Alignment.Center
            ) {
                iconContent()
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Adds the shared Waze-structured "Recientes" (route history destinations only, no counts)
 * and "Más opciones" (real offline actions with cute cartoon illustrations) sections.
 */
fun LazyListScope.rutaSvSearchHomeSections(
    routeHistory: List<RouteHistoryEntity>,
    homePlace: SavedPlaceEntity?,
    workPlace: SavedPlaceEntity?,
    onOpenHistoryItem: (RouteHistoryEntity) -> Unit,
    onDeleteHistoryItem: (Int) -> Unit,
    onClearHistory: (() -> Unit)?,
    onStartSelectHomeOrWork: (isWork: Boolean) -> Unit,
    onOpenCrosshair: () -> Unit,
    onPasteLinkClick: () -> Unit,
    onOpenSavedPlaces: () -> Unit,
    onOpenContacts: () -> Unit,
    onOpenCalendar: () -> Unit,
    keyPrefix: String,
    userNickname: String = ""
) {
    item(key = "${keyPrefix}_recents_header") {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Recientes",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (onClearHistory != null && routeHistory.isNotEmpty()) {
                TextButton(
                    onClick = onClearHistory,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("${keyPrefix}_clear_history_button")
                ) {
                    Text("Limpiar")
                }
            }
        }
    }

    if (routeHistory.isEmpty()) {
        item(key = "${keyPrefix}_recents_empty") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RutaSvBuddyMascot(
                    size = 40.dp,
                    mood = BuddyMood.WAVING,
                    interactive = false
                )
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = if (userNickname.isNotBlank()) "¿A dónde vamos, $userNickname?" else "¿A dónde vamos hoy?",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Tus rutas recientes aparecerán aquí",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
        }
    } else {
        itemsIndexed(
            items = routeHistory,
            key = { _, item -> "${keyPrefix}_rh_${item.id}" }
        ) { _, item ->
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onOpenHistoryItem(item) }
                        .minimumInteractiveComponentSize()
                        .padding(start = 2.dp, end = 0.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = AppIcons.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.width(16.dp))
                    Text(
                        text = item.destinationLabel,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { onDeleteHistoryItem(item.id) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = AppIcons.DeleteOutline,
                            contentDescription = "Eliminar del historial",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                HorizontalDivider(
                    modifier = Modifier.padding(start = 40.dp),
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                )
            }
        }
    }

    item(key = "${keyPrefix}_more_options_header") {
        Spacer(Modifier.height(14.dp))
        Text(
            text = "Más opciones",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 4.dp)
        )
    }

    if (workPlace == null) {
        item(key = "${keyPrefix}_opt_set_work") {
            RutaSvMoreOptionRow(
                title = "Trabajo",
                subtitle = "Establecer una vez e ir",
                testTagName = "${keyPrefix}_opt_work",
                onClick = { onStartSelectHomeOrWork(true) }
            ) {
                BriefcaseCartoonIcon(size = 28.dp)
            }
        }
    }

    if (homePlace == null) {
        item(key = "${keyPrefix}_opt_set_home") {
            RutaSvMoreOptionRow(
                title = "Casa",
                subtitle = "Establecer una vez e ir",
                testTagName = "${keyPrefix}_opt_home",
                onClick = { onStartSelectHomeOrWork(false) }
            ) {
                HouseCartoonIcon(size = 28.dp)
            }
        }
    }

    item(key = "${keyPrefix}_opt_contacts") {
        RutaSvMoreOptionRow(
            title = "Casa de un amigo o familiar",
            subtitle = "Buscar contactos o llamar",
            testTagName = "${keyPrefix}_opt_contacts",
            onClick = onOpenContacts
        ) {
            RutaSvBuddyMascot(
                size = 30.dp,
                mood = BuddyMood.HAPPY,
                bodyColor = MaterialTheme.colorScheme.secondaryContainer,
                interactive = false
            )
        }
    }

    item(key = "${keyPrefix}_opt_calendar") {
        RutaSvMoreOptionRow(
            title = "Conectar calendario",
            subtitle = "Llega a tiempo a tus eventos",
            testTagName = "${keyPrefix}_opt_calendar",
            onClick = onOpenCalendar
        ) {
            CalendarCartoonIcon(size = 28.dp)
        }
    }

    item(key = "${keyPrefix}_opt_crosshair") {
        RutaSvMoreOptionRow(
            title = "Fijar punto en el mapa",
            subtitle = "Elegir ubicación exacta",
            testTagName = "${keyPrefix}_opt_crosshair",
            onClick = onOpenCrosshair
        ) {
            MapPinCartoonIcon(size = 28.dp)
        }
    }

    item(key = "${keyPrefix}_opt_paste") {
        RutaSvMoreOptionRow(
            title = "Pegar enlace o coordenadas",
            subtitle = "Desde el portapapeles",
            testTagName = "${keyPrefix}_opt_paste",
            onClick = onPasteLinkClick
        ) {
            ClipboardCartoonIcon(size = 28.dp)
        }
    }

    item(key = "${keyPrefix}_opt_saved") {
        RutaSvMoreOptionRow(
            title = "Lugares guardados",
            subtitle = "Ver y administrar favoritos",
            showDivider = false,
            testTagName = "${keyPrefix}_opt_saved",
            onClick = onOpenSavedPlaces
        ) {
            BookmarkCartoonIcon(size = 28.dp)
        }
    }
}

@Composable
private fun RutaSvMoreOptionRow(
    title: String,
    subtitle: String,
    showDivider: Boolean = true,
    testTagName: String,
    onClick: () -> Unit,
    leadingIllustration: @Composable () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
                .minimumInteractiveComponentSize()
                .padding(horizontal = 2.dp, vertical = 11.dp)
                .testTag(testTagName),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(32.dp),
                contentAlignment = Alignment.Center
            ) {
                leadingIllustration()
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 46.dp),
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
            )
        }
    }
}
