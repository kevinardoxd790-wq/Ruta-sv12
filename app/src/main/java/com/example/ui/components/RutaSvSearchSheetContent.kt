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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.RouteHistoryEntity
import com.example.data.local.SavedPlaceEntity
import com.example.ui.theme.AppIcons

/**
 * Horizontal shortcut cards matching the Waze quick-access layout,
 * styled with RutaSV Offline's Material 3 palette.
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
            icon = Icons.Default.Home,
            iconTint = MaterialTheme.colorScheme.primary,
            iconContainer = MaterialTheme.colorScheme.primaryContainer,
            label = "Casa",
            testTagName = "quick_home_button",
            onClick = { onQuickHomeOrWork(false) }
        )
        RutaSvQuickCard(
            icon = AppIcons.Work,
            iconTint = MaterialTheme.colorScheme.tertiary,
            iconContainer = MaterialTheme.colorScheme.tertiaryContainer,
            label = "Trabajo",
            testTagName = "quick_work_button",
            onClick = { onQuickHomeOrWork(true) }
        )
        extraSaved.forEach { place ->
            RutaSvQuickCard(
                icon = AppIcons.Bookmark,
                iconTint = MaterialTheme.colorScheme.secondary,
                iconContainer = MaterialTheme.colorScheme.secondaryContainer,
                label = place.name,
                testTagName = "quick_saved_${place.id}",
                onClick = { onOpenSavedPlace(place) }
            )
        }
    }
}

@Composable
private fun RutaSvQuickCard(
    icon: ImageVector,
    iconTint: Color,
    iconContainer: Color,
    label: String,
    testTagName: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
        shadowElevation = 1.dp,
        modifier = Modifier
            .widthIn(min = 112.dp, max = 164.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .testTag(testTagName)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(iconContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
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
 * and "Más opciones" (real offline actions) sections to a LazyColumn.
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
    keyPrefix: String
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
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = AppIcons.History,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(14.dp))
                Text(
                    text = "Aún no tienes rutas recientes",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
                icon = AppIcons.Work,
                iconTint = MaterialTheme.colorScheme.tertiary,
                title = "Trabajo",
                subtitle = "Establecer una vez e ir",
                testTagName = "${keyPrefix}_opt_work",
                onClick = { onStartSelectHomeOrWork(true) }
            )
        }
    }

    if (homePlace == null) {
        item(key = "${keyPrefix}_opt_set_home") {
            RutaSvMoreOptionRow(
                icon = Icons.Default.Home,
                iconTint = MaterialTheme.colorScheme.primary,
                title = "Casa",
                subtitle = "Establecer una vez e ir",
                testTagName = "${keyPrefix}_opt_home",
                onClick = { onStartSelectHomeOrWork(false) }
            )
        }
    }

    item(key = "${keyPrefix}_opt_contacts") {
        RutaSvMoreOptionRow(
            icon = Icons.Default.Person,
            iconTint = MaterialTheme.colorScheme.secondary,
            title = "Casa de un amigo o familiar",
            subtitle = "Buscar contactos o llamar",
            testTagName = "${keyPrefix}_opt_contacts",
            onClick = onOpenContacts
        )
    }

    item(key = "${keyPrefix}_opt_calendar") {
        RutaSvMoreOptionRow(
            icon = Icons.Default.DateRange,
            iconTint = MaterialTheme.colorScheme.primary,
            title = "Conectar calendario",
            subtitle = "Llega a tiempo a tus eventos",
            testTagName = "${keyPrefix}_opt_calendar",
            onClick = onOpenCalendar
        )
    }

    item(key = "${keyPrefix}_opt_crosshair") {
        RutaSvMoreOptionRow(
            icon = AppIcons.AddLocationAlt,
            iconTint = MaterialTheme.colorScheme.secondary,
            title = "Fijar punto en el mapa",
            subtitle = "Elegir ubicación exacta",
            testTagName = "${keyPrefix}_opt_crosshair",
            onClick = onOpenCrosshair
        )
    }

    item(key = "${keyPrefix}_opt_paste") {
        RutaSvMoreOptionRow(
            icon = AppIcons.ContentPaste,
            iconTint = MaterialTheme.colorScheme.primary,
            title = "Pegar enlace o coordenadas",
            subtitle = "Desde el portapapeles",
            testTagName = "${keyPrefix}_opt_paste",
            onClick = onPasteLinkClick
        )
    }

    item(key = "${keyPrefix}_opt_saved") {
        RutaSvMoreOptionRow(
            icon = AppIcons.Bookmark,
            iconTint = MaterialTheme.colorScheme.tertiary,
            title = "Lugares guardados",
            subtitle = "Ver y administrar favoritos",
            showDivider = false,
            testTagName = "${keyPrefix}_opt_saved",
            onClick = onOpenSavedPlaces
        )
    }
}

@Composable
private fun RutaSvMoreOptionRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    showDivider: Boolean = true,
    testTagName: String,
    onClick: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
                .minimumInteractiveComponentSize()
                .padding(horizontal = 2.dp, vertical = 12.dp)
                .testTag(testTagName),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(24.dp)
            )
            Spacer(Modifier.width(16.dp))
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
                modifier = Modifier.padding(start = 40.dp),
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
            )
        }
    }
}
