package com.example

import android.Manifest
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.data.local.OfflineBackupManager
import com.example.navigation.OfflineNavigationController
import com.example.ui.MainViewModel
import com.example.ui.components.AppInfoDialog
import com.example.ui.components.LocalRutaSvMascot
import com.example.ui.components.UpdateBannerOverlay
import com.example.ui.screens.MapScreen
import com.example.ui.screens.SavedPlacesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.RutaSVTheme
import com.example.update.ApkInstallCompatibility
import com.example.update.AppUpdateUiState
import com.example.update.GitHubAppUpdater
import com.example.update.GitHubReleaseUpdate
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import java.io.File

@Serializable
data object RouteMap

@Serializable
data object RouteSavedPlaces

@Serializable
data object RouteSettings

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    private var updateUiState by mutableStateOf<AppUpdateUiState>(AppUpdateUiState.Hidden)
    private var isCheckingUpdate by mutableStateOf(false)
    private var manualUpdateStatusText by mutableStateOf<String?>(null)
    private var activeDownloadId: Long = -1L
    private var activeApkFile: File? = null
    private var activeUpdateMeta: GitHubReleaseUpdate? = null
    private var pendingInstallApkFile: File? = null
    private var downloadPollJob: Job? = null

    private val downloadCompleteReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != DownloadManager.ACTION_DOWNLOAD_COMPLETE) return
            val completedId = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
            if (completedId == -1L || completedId != activeDownloadId) return

            downloadPollJob?.cancel()
            val status = GitHubAppUpdater.queryDownloadStatus(this@MainActivity, completedId)
            val resolvedFile = status?.localFile?.takeIf { it.exists() } ?: activeApkFile
            val updateMeta = activeUpdateMeta
            activeDownloadId = -1L
            activeApkFile = null
            activeUpdateMeta = null
            GitHubAppUpdater.clearPendingDownload(this@MainActivity)

            if (status?.status == DownloadManager.STATUS_SUCCESSFUL && resolvedFile != null && resolvedFile.exists()) {
                handleDownloadedApkReady(resolvedFile, updateMeta)
            } else {
                updateUiState = AppUpdateUiState.Hidden
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AndroidGraphicFactory.createInstance(application)
        enableEdgeToEdge()
        keepScreenAwake()

        ContextCompat.registerReceiver(
            this,
            downloadCompleteReceiver,
            IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
            ContextCompat.RECEIVER_EXPORTED
        )

        val hasLocation = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        viewModel.onLocationPermissionChanged(hasLocation)

        handleIncomingIntent(intent)
        if (!restorePendingUpdateDownload() && GitHubAppUpdater.shouldRunAutoCheck(applicationContext)) {
            checkGitHubReleaseSilently()
        }

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val savedPlaces by viewModel.savedPlaces.collectAsStateWithLifecycle()
            val routeHistory by viewModel.routeHistory.collectAsStateWithLifecycle()
            val searchedLocations by viewModel.searchedLocations.collectAsStateWithLifecycle()
            val navController = rememberNavController()

            val exportBackupLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("text/plain")
            ) { uri ->
                if (uri != null) {
                    viewModel.exportBackupTextToUri(uri)
                }
            }
            val importBackupLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    viewModel.importBackupTextFromUri(uri)
                }
            }

            RutaSVTheme(darkTheme = uiState.isNightMode) {
                CompositionLocalProvider(LocalRutaSvMascot provides uiState.selectedMascot) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        NavHost(
                            navController = navController,
                            startDestination = RouteMap
                        ) {
                        composable<RouteMap> {
                            MapScreen(
                                uiState = uiState,
                                savedPlaces = savedPlaces,
                                routeHistory = routeHistory,
                                searchedLocations = searchedLocations,
                                onPermissionResult = viewModel::onLocationPermissionChanged,
                                onOpenSavedPlaces = { navController.navigate(RouteSavedPlaces) },
                                onOpenSettings = { navController.navigate(RouteSettings) },
                                onShowSearchSheet = viewModel::setSearchSheetVisible,
                                onShowMenuSheet = viewModel::setMenuSheetVisible,
                                onShowRouteOptionsSheet = viewModel::setRouteOptionsSheetVisible,
                                onShowStepsSheet = viewModel::setStepsSheetVisible,
                                onShowSaveDialog = viewModel::setSaveDialogVisible,
                                onShowHistorySheet = viewModel::setHistorySheetVisible,
                                onToggleNightMode = viewModel::toggleNightMode,
                                onToggleVoice = viewModel::toggleVoiceGuidance,
                                onToggleCrosshairMode = viewModel::toggleCrosshairMode,
                                onHomeOrWorkQuickClick = viewModel::onHomeOrWorkQuickClick,
                                onStartSelectHomeOrWork = viewModel::startSelectHomeOrWork,
                                onSaveCrosshairHomeOrWork = viewModel::saveCrosshairAsHomeOrWork,
                                onSaveCurrentGpsHomeOrWork = viewModel::saveCurrentGpsAsHomeOrWork,
                                onExportBackupClick = {
                                    exportBackupLauncher.launch(OfflineBackupManager.BACKUP_FILE_NAME)
                                },
                                onImportBackupClick = {
                                    importBackupLauncher.launch(arrayOf("text/plain"))
                                },
                                onSelectDestination = { lat, lon, label ->
                                    viewModel.setDestinationPoint(lat, lon, label, autoRoute = true)
                                },
                                onSelectSearchedDestination = viewModel::selectSearchedDestination,
                                onSelectOrigin = viewModel::setOriginPoint,
                                onUseGpsOrigin = viewModel::useLiveGpsAsOrigin,
                                onUseSanSalvadorOrigin = viewModel::startSanSalvadorFallbackOriginAndRoute,
                                onCenterMyLocation = viewModel::centerOnMyLocationOrDefault,
                                onUserPanMap = viewModel::onUserPannedMap,
                                onSelectProfile = viewModel::selectProfile,
                                onToggleProfile = viewModel::toggleRouteProfile,
                                onCalculateRoute = viewModel::calculateCurrentRoute,
                                onSelectAlternativeRoute = viewModel::selectAlternativeRoute,
                                onStartNavigation = viewModel::startNavigation,
                                onOpenHistoryItem = viewModel::openRouteHistoryItem,
                                onDeleteHistoryItem = viewModel::deleteRouteHistoryItem,
                                onClearRouteHistory = viewModel::clearRouteHistory,
                                onDeleteSearchedLocation = viewModel::deleteSearchedLocation,
                                onClearSearchedLocations = viewModel::clearSearchedLocations,
                                onClearRoute = viewModel::clearRoute,
                                onSavePlace = viewModel::saveCurrentDestination,
                                onOpenSavedPlace = viewModel::openSavedPlace,
                                onFocusStep = viewModel::focusOnStep,
                                onPasteIncomingText = viewModel::onIncomingTextOrUri,
                                onSearchQueryChanged = viewModel::onSearchQueryChanged,
                                onRetryInit = viewModel::initializeOfflineData,
                                onDismissMessage = viewModel::dismissPendingMessage,
                                onDismissArrivalShare = viewModel::dismissArrivalShare,
                                onDismissReleaseNotes = viewModel::dismissReleaseNotesDialog,
                                onOpenReleaseNotes = viewModel::openReleaseNotesDialog,
                                onSaveUserNickname = viewModel::setUserNickname,
                                onStartAddStopOnMap = viewModel::startAddStopOnMap,
                                onAddIntermediateStop = viewModel::addIntermediateStop,
                                onRemoveIntermediateStop = viewModel::removeIntermediateStop,
                                updateUiState = updateUiState,
                                isCheckingUpdate = isCheckingUpdate,
                                manualUpdateStatusText = manualUpdateStatusText,
                                onCheckForUpdatesClick = { checkGitHubReleaseManually() },
                                onStartAvailableUpdateClick = {
                                    val available = updateUiState as? AppUpdateUiState.Available
                                    if (available != null) {
                                        viewModel.setMenuSheetVisible(false)
                                        startApkUpdateDownload(available.update)
                                    }
                                }
                            )
                        }

                        composable<RouteSavedPlaces> {
                            SavedPlacesScreen(
                                places = savedPlaces,
                                routeHistory = routeHistory,
                                searchedLocations = searchedLocations,
                                onBack = { navController.popBackStack() },
                                onNavigateToPlace = { place ->
                                    viewModel.openSavedPlace(place)
                                    navController.popBackStack()
                                },
                                onOpenHistoryItem = { item ->
                                    viewModel.openRouteHistoryItem(item)
                                    navController.popBackStack()
                                },
                                onOpenSearchedLocation = { item ->
                                    viewModel.selectSearchedDestination(
                                        lat = item.latitude,
                                        lon = item.longitude,
                                        label = item.name,
                                        category = item.category,
                                        subtitle = item.subtitle,
                                        rawQuery = item.searchQuery
                                    )
                                    navController.popBackStack()
                                },
                                onDeletePlace = viewModel::deleteSavedPlace,
                                onDeleteHistoryItem = viewModel::deleteRouteHistoryItem,
                                onClearHistory = viewModel::clearRouteHistory,
                                onDeleteSearchedLocation = viewModel::deleteSearchedLocation,
                                onAddManualPlace = viewModel::saveCustomPlace,
                                onImportBackupClick = {
                                    importBackupLauncher.launch(arrayOf("text/plain"))
                                }
                            )
                        }

                        composable<RouteSettings> {
                            var showAppInfoFromSettings by remember { mutableStateOf(false) }
                            SettingsScreen(
                                uiState = uiState,
                                savedPlaces = savedPlaces,
                                routeHistory = routeHistory,
                                updateUiState = updateUiState,
                                isCheckingUpdate = isCheckingUpdate,
                                manualUpdateStatusText = manualUpdateStatusText,
                                onBack = { navController.popBackStack() },
                                onSaveUserNickname = viewModel::setUserNickname,
                                onSelectMascot = viewModel::setSelectedMascot,
                                onSelectVehicleStyle = viewModel::setVehicleMarkerStyle,
                                onSelectVehicleColor = viewModel::setVehicleMarkerColor,
                                onSetSpeedAlertEnabled = viewModel::setSpeedAlertEnabled,
                                onSetSpeedAlertOffsetKmh = viewModel::setSpeedAlertOffsetKmh,
                                onSelectProfile = viewModel::selectProfile,
                                onGoHomeOrWork = { isWork ->
                                    viewModel.onHomeOrWorkQuickClick(isWork)
                                    navController.popBackStack()
                                },
                                onSelectHomeOrWorkOnMap = { isWork ->
                                    viewModel.startSelectHomeOrWork(isWork)
                                    navController.popBackStack()
                                },
                                onUseGpsForHomeOrWork = viewModel::saveCurrentGpsAsHomeOrWork,
                                onDeletePlace = viewModel::deleteSavedPlace,
                                onOpenSavedPlaces = { navController.navigate(RouteSavedPlaces) },
                                onToggleNightMode = viewModel::toggleNightMode,
                                onToggleVoice = viewModel::toggleVoiceGuidance,
                                onToggleProfile = viewModel::toggleRouteProfile,
                                onImportBackupClick = {
                                    importBackupLauncher.launch(arrayOf("text/plain"))
                                },
                                onOpenReleaseNotes = viewModel::openReleaseNotesDialog,
                                onOpenAppInfo = { showAppInfoFromSettings = true },
                                onCheckForUpdatesClick = { checkGitHubReleaseManually() },
                                onStartAvailableUpdateClick = {
                                    val available = updateUiState as? AppUpdateUiState.Available
                                    if (available != null) {
                                        startApkUpdateDownload(available.update)
                                    }
                                }
                            )
                            if (showAppInfoFromSettings) {
                                AppInfoDialog(
                                    versionName = OfflineNavigationController.APP_RELEASE_VERSION,
                                    onDismiss = { showAppInfoFromSettings = false }
                                )
                            }
                        }
                    }

                    if (!uiState.showReleaseNotesDialog) {
                        UpdateBannerOverlay(
                            state = updateUiState,
                            onUpdateClick = {
                                val available = updateUiState as? AppUpdateUiState.Available
                                if (available != null) {
                                    startApkUpdateDownload(available.update)
                                }
                            },
                            onDismissLater = {
                                pendingInstallApkFile = null
                                updateUiState = AppUpdateUiState.Hidden
                            },
                            onOpenInstallPermissionSettings = {
                                GitHubAppUpdater.openInstallUnknownAppsSettings(this@MainActivity)
                            },
                            onOpenReleasesClick = {
                                GitHubAppUpdater.openReleasesPageInBrowser(this@MainActivity)
                            },
                            modifier = Modifier.align(Alignment.TopCenter)
                        )
                    }
                    }
                }
            }
        }
    }

    private fun checkGitHubReleaseSilently() {
        GitHubAppUpdater.markAutoCheckPerformed(applicationContext)
        lifecycleScope.launch {
            val availableUpdate = GitHubAppUpdater.checkForAvailableUpdate(applicationContext)
            if (availableUpdate != null && activeDownloadId == -1L && updateUiState is AppUpdateUiState.Hidden) {
                updateUiState = AppUpdateUiState.Available(availableUpdate)
            }
        }
    }

    private fun checkGitHubReleaseManually() {
        if (isCheckingUpdate || activeDownloadId != -1L) return
        isCheckingUpdate = true
        manualUpdateStatusText = null
        lifecycleScope.launch {
            when (val result = GitHubAppUpdater.checkForUpdateWithResult(applicationContext)) {
                is com.example.update.ManualUpdateCheckResult.UpdateAvailable -> {
                    manualUpdateStatusText = null
                    updateUiState = AppUpdateUiState.Available(result.update)
                }
                is com.example.update.ManualUpdateCheckResult.UpToDate -> {
                    manualUpdateStatusText = getString(R.string.update_up_to_date_message)
                }
                com.example.update.ManualUpdateCheckResult.NetworkError -> {
                    manualUpdateStatusText = getString(R.string.update_offline_error_message)
                }
            }
            isCheckingUpdate = false
        }
    }

    private fun restorePendingUpdateDownload(): Boolean {
        val pending = GitHubAppUpdater.loadPendingDownload(applicationContext) ?: return false
        val snap = GitHubAppUpdater.queryDownloadStatus(this, pending.downloadId)
        if (snap == null || snap.status == DownloadManager.STATUS_FAILED) {
            GitHubAppUpdater.clearPendingDownload(applicationContext)
            return false
        }
        if (snap.status == DownloadManager.STATUS_SUCCESSFUL) {
            val resolvedFile = snap.localFile?.takeIf { it.exists() } ?: pending.apkFile
            GitHubAppUpdater.clearPendingDownload(applicationContext)
            if (resolvedFile.exists()) {
                handleDownloadedApkReady(resolvedFile, pending.update)
                return true
            }
            return false
        }
        activeDownloadId = pending.downloadId
        activeApkFile = pending.apkFile
        activeUpdateMeta = pending.update
        val pct = if (snap.totalBytes > 0L) {
            (snap.bytesDownloaded.toFloat() / snap.totalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            null
        }
        updateUiState = AppUpdateUiState.Downloading(pending.update, pct)
        startDownloadPolling(pending.downloadId, pending.update)
        return true
    }

    private fun startApkUpdateDownload(update: GitHubReleaseUpdate) {
        val enqueued = GitHubAppUpdater.enqueueApkDownload(this, update)
        if (enqueued == null) {
            updateUiState = AppUpdateUiState.Hidden
            return
        }
        val (downloadId, targetFile) = enqueued
        activeDownloadId = downloadId
        activeApkFile = targetFile
        activeUpdateMeta = update
        pendingInstallApkFile = null
        GitHubAppUpdater.savePendingDownload(applicationContext, downloadId, targetFile, update)
        updateUiState = AppUpdateUiState.Downloading(update, null)
        startDownloadPolling(downloadId, update)
    }

    private fun startDownloadPolling(downloadId: Long, update: GitHubReleaseUpdate) {
        downloadPollJob?.cancel()
        downloadPollJob = lifecycleScope.launch {
            while (isActive && activeDownloadId == downloadId) {
                val snap = GitHubAppUpdater.queryDownloadStatus(this@MainActivity, downloadId)
                if (snap != null) {
                    when (snap.status) {
                        DownloadManager.STATUS_FAILED -> {
                            activeDownloadId = -1L
                            activeApkFile = null
                            activeUpdateMeta = null
                            GitHubAppUpdater.clearPendingDownload(this@MainActivity)
                            updateUiState = AppUpdateUiState.Hidden
                            break
                        }
                        DownloadManager.STATUS_SUCCESSFUL -> {
                            val resolvedFile = snap.localFile?.takeIf { it.exists() } ?: activeApkFile
                            val updateMeta = activeUpdateMeta
                            activeDownloadId = -1L
                            activeApkFile = null
                            activeUpdateMeta = null
                            GitHubAppUpdater.clearPendingDownload(this@MainActivity)
                            if (resolvedFile != null && resolvedFile.exists()) {
                                handleDownloadedApkReady(resolvedFile, updateMeta)
                            } else {
                                updateUiState = AppUpdateUiState.Hidden
                            }
                            break
                        }
                        else -> {
                            val pct = if (snap.totalBytes > 0L) {
                                (snap.bytesDownloaded.toFloat() / snap.totalBytes.toFloat()).coerceIn(0f, 1f)
                            } else {
                                null
                            }
                            updateUiState = AppUpdateUiState.Downloading(update, pct)
                        }
                    }
                }
                delay(400L)
            }
        }
    }

    private fun handleDownloadedApkReady(apkFile: File, update: GitHubReleaseUpdate?) {
        when (val compat = GitHubAppUpdater.checkApkInstallCompatibility(this, apkFile)) {
            is ApkInstallCompatibility.SignatureMismatch -> {
                pendingInstallApkFile = null
                updateUiState = AppUpdateUiState.ConflictDetected(
                    update = update,
                    installedSig = compat.installedSig,
                    apkSig = compat.apkSig,
                    isDowngrade = false
                )
                return
            }
            ApkInstallCompatibility.VersionDowngrade -> {
                pendingInstallApkFile = null
                updateUiState = AppUpdateUiState.ConflictDetected(
                    update = update,
                    installedSig = "",
                    apkSig = "",
                    isDowngrade = true
                )
                return
            }
            ApkInstallCompatibility.Compatible -> Unit
        }
        if (!GitHubAppUpdater.canInstallPackages(this)) {
            if (update != null) {
                pendingInstallApkFile = apkFile
                updateUiState = AppUpdateUiState.PermissionRequired(update, apkFile)
                GitHubAppUpdater.openInstallUnknownAppsSettings(this)
            } else {
                updateUiState = AppUpdateUiState.Hidden
                GitHubAppUpdater.openInstallUnknownAppsSettings(this)
            }
            return
        }
        pendingInstallApkFile = null
        updateUiState = AppUpdateUiState.Hidden
        GitHubAppUpdater.launchApkInstaller(this, apkFile)
    }

    override fun onDestroy() {
        downloadPollJob?.cancel()
        runCatching { unregisterReceiver(downloadCompleteReceiver) }
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        keepScreenAwake()
        viewModel.onAppResumed()
        val pendingFile = pendingInstallApkFile
        if (pendingFile != null && pendingFile.exists() && GitHubAppUpdater.canInstallPackages(this)) {
            pendingInstallApkFile = null
            handleDownloadedApkReady(pendingFile, activeUpdateMeta)
            return
        }
        if (activeDownloadId == -1L && updateUiState is AppUpdateUiState.Hidden) {
            if (!restorePendingUpdateDownload() && GitHubAppUpdater.shouldRunAutoCheck(applicationContext)) {
                checkGitHubReleaseSilently()
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            keepScreenAwake()
        }
    }

    private fun keepScreenAwake() {
        window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            "com.example.rutasv.SHORTCUT_HOME" -> {
                viewModel.onHomeOrWorkQuickClick(isWork = false)
            }
            "com.example.rutasv.SHORTCUT_WORK" -> {
                viewModel.onHomeOrWorkQuickClick(isWork = true)
            }
            Intent.ACTION_VIEW -> {
                intent.dataString?.let { viewModel.onIncomingTextOrUri(it) }
            }
            Intent.ACTION_SEND -> {
                intent.getStringExtra(Intent.EXTRA_TEXT)?.let { viewModel.onIncomingTextOrUri(it) }
            }
        }
    }
}

