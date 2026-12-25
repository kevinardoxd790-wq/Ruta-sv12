package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import com.example.data.local.OfflinePlaceMatch
import com.example.data.local.RouteHistoryEntity
import com.example.data.local.SavedPlaceEntity
import com.example.data.local.SearchedLocationEntity
import com.example.location.GpsPosition
import com.example.map.ActiveRoadAlert
import com.example.map.OfflineInitState
import com.example.map.OfflineRouteResult
import com.example.map.RouteProfile
import com.example.navigation.OfflineNavigationController
import com.example.ui.components.RutaSvMascot
import com.example.util.CoordinateParser
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.roundToInt

data class SelectedPoint(
    val latitude: Double,
    val longitude: Double,
    val label: String,
    val nearestRoad: String? = null,
    val isInsideElSalvador: Boolean = CoordinateParser.isInsideElSalvador(latitude, longitude)
)

data class CursorDisplayPosition(
    val latitude: Double,
    val longitude: Double,
    val bearingDegrees: Float,
    val accuracyMeters: Float,
    val isSnappedToRoute: Boolean,
    val nearestSegmentIndex: Int = 0,
    val distanceAlongRouteMeters: Double = 0.0
)

enum class CrosshairTarget {
    PICK_POINT,
    SET_HOME,
    SET_WORK,
    SET_STOP
}

data class ArrivalSharePrompt(
    val destinationLabel: String,
    val latitude: Double,
    val longitude: Double,
    val secondsRemaining: Int = ARRIVAL_SHARE_TIMEOUT_SECONDS,
    val id: Long = System.nanoTime()
) {
    companion object {
        const val ARRIVAL_SHARE_TIMEOUT_SECONDS = 30
    }
}

data class MainUiState(
    val initState: OfflineInitState = OfflineInitState.Preparing("Iniciando…", 0.05f),
    val hasLocationPermission: Boolean = false,
    val gpsPosition: GpsPosition? = null,
    val cursorPosition: CursorDisplayPosition? = null,
    val isFollowingGps: Boolean = true,
    val manualOrigin: SelectedPoint? = null,
    val destination: SelectedPoint? = null,
    val selectedProfile: RouteProfile = RouteProfile.CAR,
    val routeResult: OfflineRouteResult? = null,
    val alternativeRoutes: List<OfflineRouteResult> = emptyList(),
    val selectedRouteIndex: Int = 0,
    val isRouting: Boolean = false,
    val routeError: String? = null,
    val isNavigating: Boolean = false,
    val activeStepIndex: Int = 0,
    val distanceToNextTurnMeters: Double = 0.0,
    val remainingDistanceMeters: Double = 0.0,
    val remainingTimeMillis: Long = 0L,
    val currentRoadName: String? = null,
    val currentSpeedLimitKmh: Int? = null,
    val activeRoadAlert: ActiveRoadAlert? = null,
    val isNightMode: Boolean = false,
    val isAutoNightMode: Boolean = true,
    val isVoiceEnabled: Boolean = true,
    val isCrosshairMode: Boolean = false,
    val crosshairTarget: CrosshairTarget = CrosshairTarget.PICK_POINT,
    val showStepsSheet: Boolean = false,
    val showSearchSheet: Boolean = false,
    val showMenuSheet: Boolean = false,
    val showRouteOptionsSheet: Boolean = false,
    val showSaveDialog: Boolean = false,
    val showHistorySheet: Boolean = false,
    val pendingMessage: String? = null,
    val mapFocusRequest: MapFocusTarget? = null,
    val searchQuery: String = "",
    val offlineSearchResults: List<OfflinePlaceMatch> = emptyList(),
    val isIndexingOfflinePlaces: Boolean = false,
    val indexedPlacesCount: Int = 0,
    val arrivalSharePrompt: ArrivalSharePrompt? = null,
    val showReleaseNotesDialog: Boolean = false,
    val userNickname: String = "",
    val selectedMascot: RutaSvMascot = RutaSvMascot.JALAPENO,
    val intermediateStops: List<SelectedPoint> = emptyList(),
    val vehicleMarkerStyle: VehicleMarkerStyle = VehicleMarkerStyle.ARROW,
    val vehicleMarkerColor: VehicleMarkerColor = VehicleMarkerColor.BLUE,
    val speedAlertEnabled: Boolean = true,
    val speedAlertOffsetKmh: Int = SpeedAlertOptions.DEFAULT_OFFSET_KMH
)

data class RouteOverviewBounds(
    val minLat: Double,
    val maxLat: Double,
    val minLon: Double,
    val maxLon: Double
)

data class MapFocusTarget(
    val latitude: Double,
    val longitude: Double,
    val zoom: Byte? = null,
    val overviewBounds: RouteOverviewBounds? = null,
    val nonce: Long = System.nanoTime()
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val controller = OfflineNavigationController.getInstance(application)

    val uiState: StateFlow<MainUiState> = controller.uiState
    val savedPlaces: StateFlow<List<SavedPlaceEntity>> = controller.savedPlaces
    val routeHistory: StateFlow<List<RouteHistoryEntity>> = controller.routeHistory
    val searchedLocations: StateFlow<List<SearchedLocationEntity>> = controller.searchedLocations

    fun initializeOfflineData() = controller.initializeOfflineData()

    fun onLocationPermissionChanged(granted: Boolean) =
        controller.onLocationPermissionChanged(granted)

    fun onAppResumed() = controller.onAppResumed()

    fun onIncomingTextOrUri(rawText: String?) = controller.onIncomingTextOrUri(rawText)

    fun setDestinationPoint(
        lat: Double,
        lon: Double,
        label: String? = null,
        autoRoute: Boolean = true
    ) = controller.setDestinationPoint(lat, lon, label, autoRoute)

    fun selectSearchedDestination(
        lat: Double,
        lon: Double,
        label: String,
        category: String,
        subtitle: String,
        rawQuery: String
    ) = controller.selectSearchedDestination(lat, lon, label, category, subtitle, rawQuery)

    fun setOriginPoint(lat: Double, lon: Double, label: String? = null) =
        controller.setOriginPoint(lat, lon, label)

    fun useLiveGpsAsOrigin() = controller.useLiveGpsAsOrigin()

    fun onUserPannedMap() = controller.onUserPannedMap()

    fun centerOnMyLocationOrDefault() = controller.centerOnMyLocationOrDefault()

    fun selectProfile(profile: RouteProfile) = controller.selectProfile(profile)

    fun toggleRouteProfile() = controller.toggleRouteProfile()

    fun calculateCurrentRoute() = controller.calculateCurrentRoute()

    fun selectAlternativeRoute(index: Int) = controller.selectAlternativeRoute(index)

    fun startSanSalvadorFallbackOriginAndRoute() = controller.startSanSalvadorFallbackOriginAndRoute()

    fun startNavigation() = controller.startNavigation()

    fun stopNavigation() = controller.stopNavigation()

    fun clearRoute() = controller.clearRoute()

    fun toggleNightMode() = controller.toggleNightMode()

    fun toggleVoiceGuidance() = controller.toggleVoiceGuidance()

    fun toggleCrosshairMode() = controller.toggleCrosshairMode()

    fun setSearchSheetVisible(visible: Boolean) = controller.setSearchSheetVisible(visible)

    fun onSearchQueryChanged(rawQuery: String) = controller.onSearchQueryChanged(rawQuery)

    fun setMenuSheetVisible(visible: Boolean) = controller.setMenuSheetVisible(visible)

    fun setRouteOptionsSheetVisible(visible: Boolean) =
        controller.setRouteOptionsSheetVisible(visible)

    fun setStepsSheetVisible(visible: Boolean) = controller.setStepsSheetVisible(visible)

    fun setSaveDialogVisible(visible: Boolean) = controller.setSaveDialogVisible(visible)

    fun setHistorySheetVisible(visible: Boolean) = controller.setHistorySheetVisible(visible)

    fun openRouteHistoryItem(item: RouteHistoryEntity) = controller.openRouteHistoryItem(item)

    fun deleteRouteHistoryItem(id: Int) = controller.deleteRouteHistoryItem(id)

    fun clearRouteHistory() = controller.clearRouteHistory()

    fun deleteSearchedLocation(id: Int) = controller.deleteSearchedLocation(id)

    fun clearSearchedLocations() = controller.clearSearchedLocations()

    fun dismissPendingMessage() = controller.dismissPendingMessage()

    fun dismissArrivalShare() = controller.dismissArrivalShare()

    fun dismissReleaseNotesDialog() = controller.dismissReleaseNotesDialog()

    fun openReleaseNotesDialog() = controller.openReleaseNotesDialog()

    fun setUserNickname(nickname: String) = controller.setUserNickname(nickname)

    fun setSelectedMascot(mascot: RutaSvMascot) = controller.setSelectedMascot(mascot)

    fun setVehicleMarkerStyle(style: VehicleMarkerStyle) = controller.setVehicleMarkerStyle(style)

    fun setVehicleMarkerColor(color: VehicleMarkerColor) = controller.setVehicleMarkerColor(color)

    fun setSpeedAlertEnabled(enabled: Boolean) = controller.setSpeedAlertEnabled(enabled)

    fun setSpeedAlertOffsetKmh(offsetKmh: Int) = controller.setSpeedAlertOffsetKmh(offsetKmh)

    fun startAddStopOnMap() = controller.startAddStopOnMap()

    fun addIntermediateStop(latitude: Double, longitude: Double, label: String? = null) =
        controller.addIntermediateStop(latitude, longitude, label)

    fun removeIntermediateStop(index: Int) = controller.removeIntermediateStop(index)

    fun clearIntermediateStops() = controller.clearIntermediateStops()

    fun saveCurrentDestination(name: String, notes: String, category: String) =
        controller.saveCurrentDestination(name, notes, category)

    fun saveCustomPlace(
        name: String,
        notes: String,
        category: String,
        latitude: Double,
        longitude: Double
    ) = controller.saveCustomPlace(name, notes, category, latitude, longitude)

    fun openSavedPlace(place: SavedPlaceEntity) = controller.openSavedPlace(place)

    fun deleteSavedPlace(id: Int) = controller.deleteSavedPlace(id)

    fun focusOnStep(lat: Double, lon: Double) = controller.focusOnStep(lat, lon)

    fun startSelectHomeOrWork(isWork: Boolean) = controller.startSelectHomeOrWork(isWork)

    fun onHomeOrWorkQuickClick(isWork: Boolean) = controller.onHomeOrWorkQuickClick(isWork)

    fun saveCrosshairAsHomeOrWork(lat: Double, lon: Double, isWork: Boolean) =
        controller.saveCrosshairAsHomeOrWork(lat, lon, isWork)

    fun saveCurrentGpsAsHomeOrWork(isWork: Boolean) =
        controller.saveCurrentGpsAsHomeOrWork(isWork)

    fun exportBackupTextToUri(uri: Uri) = controller.exportBackupTextToUri(uri)

    fun importBackupTextFromUri(uri: Uri) = controller.importBackupTextFromUri(uri)

    companion object {
        fun formatDistance(meters: Double): String {
            return if (meters < 1000) {
                "${meters.roundToInt()} m"
            } else {
                String.format(java.util.Locale.US, "%.1f km", meters / 1000.0)
            }
        }

        fun formatDuration(millis: Long): String {
            val totalMin = (millis / 60_000L).coerceAtLeast(1L)
            val hours = totalMin / 60L
            val mins = totalMin % 60L
            return when {
                hours > 0 && mins > 0 -> "$hours:${String.format(java.util.Locale.US, "%02d", mins)} h"
                hours > 0 -> "${hours} h"
                else -> "$mins min"
            }
        }

        fun formatClockEta(remainingMillis: Long): String {
            val arrival = java.util.Date(System.currentTimeMillis() + remainingMillis.coerceAtLeast(60_000L))
            return java.text.SimpleDateFormat("h:mm a", java.util.Locale.US).format(arrival)
        }
    }
}
