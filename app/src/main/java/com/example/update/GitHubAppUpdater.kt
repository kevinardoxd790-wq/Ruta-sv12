package com.example.update

import android.app.Activity
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.MessageDigest

data class GitHubReleaseUpdate(
    val remoteVersion: String,
    val apkDownloadUrl: String,
    val apkFileName: String
)

sealed interface AppUpdateUiState {
    data object Hidden : AppUpdateUiState
    data class Available(val update: GitHubReleaseUpdate) : AppUpdateUiState
    data class Downloading(val update: GitHubReleaseUpdate, val progress: Float?) : AppUpdateUiState
    data class PermissionRequired(val update: GitHubReleaseUpdate, val apkFile: File) : AppUpdateUiState
    data class ConflictDetected(
        val update: GitHubReleaseUpdate?,
        val installedSig: String,
        val apkSig: String,
        val isDowngrade: Boolean
    ) : AppUpdateUiState
}

sealed interface ApkInstallCompatibility {
    data object Compatible : ApkInstallCompatibility
    data class SignatureMismatch(val installedSig: String, val apkSig: String) : ApkInstallCompatibility
    data object VersionDowngrade : ApkInstallCompatibility
}

sealed interface ManualUpdateCheckResult {
    data class UpdateAvailable(val update: GitHubReleaseUpdate) : ManualUpdateCheckResult
    data class UpToDate(val currentVersion: String) : ManualUpdateCheckResult
    data object NetworkError : ManualUpdateCheckResult
}

data class DownloadStatusSnapshot(
    val status: Int,
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val localFile: File?
)

object GitHubAppUpdater {

    const val RELEASES_LATEST_URL =
        "https://api.github.com/repos/kevinardoxd790-wq/Ruta-sv12/releases/latest"

    const val RELEASES_LIST_URL =
        "https://api.github.com/repos/kevinardoxd790-wq/Ruta-sv12/releases?per_page=10"

    const val RELEASES_WEB_URL =
        "https://github.com/kevinardoxd790-wq/Ruta-sv12/releases/latest"

    private val SAFE_FILENAME_REGEX = Regex("[^A-Za-z0-9._-]")
    private const val MIN_VALID_APK_BYTES = 100_000L

    private const val PREFS_NAME = "rutasv_offline_prefs"
    private const val KEY_LAST_AUTO_CHECK_WALL_MS = "last_github_update_check_wall_ms"
    private const val KEY_PENDING_DL_ID = "pending_update_download_id"
    private const val KEY_PENDING_DL_PATH = "pending_update_apk_path"
    private const val KEY_PENDING_DL_VERSION = "pending_update_version"
    private const val KEY_PENDING_DL_URL = "pending_update_url"
    private const val KEY_PENDING_DL_FILENAME = "pending_update_filename"
    const val AUTO_CHECK_INTERVAL_MS = 12L * 60L * 60L * 1000L

    data class PendingApkDownload(
        val downloadId: Long,
        val apkFile: File,
        val update: GitHubReleaseUpdate
    )

    fun shouldRunAutoCheck(context: Context, nowWallMs: Long = System.currentTimeMillis()): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastCheck = prefs.getLong(KEY_LAST_AUTO_CHECK_WALL_MS, 0L)
        if (lastCheck <= 0L) return true
        val elapsed = nowWallMs - lastCheck
        return elapsed < 0L || elapsed >= AUTO_CHECK_INTERVAL_MS
    }

    fun markAutoCheckPerformed(context: Context, nowWallMs: Long = System.currentTimeMillis()) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_LAST_AUTO_CHECK_WALL_MS, nowWallMs)
            .apply()
    }

    fun savePendingDownload(context: Context, downloadId: Long, apkFile: File, update: GitHubReleaseUpdate) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_PENDING_DL_ID, downloadId)
            .putString(KEY_PENDING_DL_PATH, apkFile.absolutePath)
            .putString(KEY_PENDING_DL_VERSION, update.remoteVersion)
            .putString(KEY_PENDING_DL_URL, update.apkDownloadUrl)
            .putString(KEY_PENDING_DL_FILENAME, update.apkFileName)
            .apply()
    }

    fun loadPendingDownload(context: Context): PendingApkDownload? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val id = prefs.getLong(KEY_PENDING_DL_ID, -1L)
        if (id <= 0L) return null
        val path = prefs.getString(KEY_PENDING_DL_PATH, null).orEmpty()
        val version = prefs.getString(KEY_PENDING_DL_VERSION, null).orEmpty()
        val url = prefs.getString(KEY_PENDING_DL_URL, null).orEmpty()
        val fileName = prefs.getString(KEY_PENDING_DL_FILENAME, null).orEmpty()
        if (path.isBlank() || version.isBlank() || url.isBlank() || fileName.isBlank()) return null
        if (!isAllowedGitHubApkUrl(url)) return null
        return PendingApkDownload(
            downloadId = id,
            apkFile = File(path),
            update = GitHubReleaseUpdate(
                remoteVersion = version,
                apkDownloadUrl = url,
                apkFileName = fileName
            )
        )
    }

    fun clearPendingDownload(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_PENDING_DL_ID)
            .remove(KEY_PENDING_DL_PATH)
            .remove(KEY_PENDING_DL_VERSION)
            .remove(KEY_PENDING_DL_URL)
            .remove(KEY_PENDING_DL_FILENAME)
            .apply()
    }

    suspend fun checkForAvailableUpdate(context: Context): GitHubReleaseUpdate? =
        (checkForUpdateWithResult(context) as? ManualUpdateCheckResult.UpdateAvailable)?.update

    suspend fun checkForUpdateWithResult(context: Context): ManualUpdateCheckResult =
        withContext(Dispatchers.IO) {
            runCatching {
                val installedVersion = getInstalledVersionName(context)
                val latestResponse = fetchGitHubJson(RELEASES_LATEST_URL)
                if (latestResponse.rateLimited) {
                    return@runCatching ManualUpdateCheckResult.NetworkError
                }
                var candidate = latestResponse.body?.let { parseLatestReleaseJson(it) }

                // Fallback to recent releases list if /releases/latest has a non-numeric tag or no APK
                if (candidate == null) {
                    val listResponse = fetchGitHubJson(RELEASES_LIST_URL)
                    if (!listResponse.success) {
                        return@runCatching if (latestResponse.success) {
                            ManualUpdateCheckResult.UpToDate(installedVersion)
                        } else {
                            ManualUpdateCheckResult.NetworkError
                        }
                    }
                    candidate = listResponse.body?.let { parseHighestReleaseFromArrayJson(it) }
                        ?: return@runCatching ManualUpdateCheckResult.UpToDate(installedVersion)
                }

                if (isRemoteVersionNewer(candidate.remoteVersion, installedVersion)) {
                    ManualUpdateCheckResult.UpdateAvailable(candidate)
                } else {
                    ManualUpdateCheckResult.UpToDate(installedVersion)
                }
            }.getOrDefault(ManualUpdateCheckResult.NetworkError)
        }

    private data class GitHubHttpResult(
        val success: Boolean,
        val body: String?,
        val rateLimited: Boolean = false
    )

    private fun fetchGitHubJson(urlStr: String): GitHubHttpResult {
        val connection = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("Accept", "application/vnd.github.v3+json")
            setRequestProperty("User-Agent", "RutaSV-Offline-Android")
            connectTimeout = 5_000
            readTimeout = 5_000
            instanceFollowRedirects = true
        }
        return try {
            val code = connection.responseCode
            when {
                code in 200..299 -> {
                    GitHubHttpResult(true, connection.inputStream.bufferedReader().use { it.readText() })
                }
                code == 403 || code == 429 -> {
                    GitHubHttpResult(success = false, body = null, rateLimited = true)
                }
                else -> {
                    GitHubHttpResult(success = false, body = null)
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    fun getInstalledVersionName(context: Context): String {
        return runCatching {
            val pkgInfo = getInstalledPackageInfo(context, 0L) ?: return@runCatching ""
            pkgInfo.versionName.orEmpty()
        }.getOrDefault("")
    }

    fun getInstalledSignatureShortHex(context: Context): String {
        return runCatching {
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageManager.GET_SIGNING_CERTIFICATES.toLong()
            } else {
                @Suppress("DEPRECATION")
                PackageManager.GET_SIGNATURES.toLong()
            }
            val pkgInfo = getInstalledPackageInfo(context, flags) ?: return@runCatching ""
            extractShortSha256(pkgInfo)
        }.getOrDefault("")
    }

    fun checkApkInstallCompatibility(context: Context, apkFile: File): ApkInstallCompatibility {
        if (!apkFile.exists() || apkFile.length() < MIN_VALID_APK_BYTES) {
            return ApkInstallCompatibility.Compatible
        }
        return runCatching {
            val flagsInt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                @Suppress("DEPRECATION")
                PackageManager.GET_SIGNATURES
            }
            val installedInfo = getInstalledPackageInfo(context, flagsInt.toLong())
                ?: return@runCatching ApkInstallCompatibility.Compatible
            val archiveInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageArchiveInfo(
                    apkFile.absolutePath,
                    PackageManager.PackageInfoFlags.of(flagsInt.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageArchiveInfo(apkFile.absolutePath, flagsInt)
            } ?: return@runCatching ApkInstallCompatibility.Compatible

            val installedCode = getLongVersionCode(installedInfo)
            val archiveCode = getLongVersionCode(archiveInfo)
            if (archiveCode in 1 until installedCode) {
                return@runCatching ApkInstallCompatibility.VersionDowngrade
            }

            val installedSigs = extractAllSha256(installedInfo)
            val archiveSigs = extractAllSha256(archiveInfo)
            if (installedSigs.isNotEmpty() && archiveSigs.isNotEmpty() && installedSigs != archiveSigs) {
                return@runCatching ApkInstallCompatibility.SignatureMismatch(
                    installedSig = installedSigs.first().take(8),
                    apkSig = archiveSigs.first().take(8)
                )
            }
            ApkInstallCompatibility.Compatible
        }.getOrDefault(ApkInstallCompatibility.Compatible)
    }

    private fun getInstalledPackageInfo(context: Context, flags: Long): PackageInfo? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.PackageInfoFlags.of(flags)
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, flags.toInt())
        }
    }

    private fun getLongVersionCode(pkgInfo: PackageInfo): Long {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            pkgInfo.versionCode.toLong()
        }
    }

    private fun extractShortSha256(pkgInfo: PackageInfo): String {
        return extractAllSha256(pkgInfo).firstOrNull()?.take(8).orEmpty()
    }

    private fun extractAllSha256(pkgInfo: PackageInfo): Set<String> {
        val sigs: Array<Signature>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = pkgInfo.signingInfo
            if (signingInfo == null) null
            else if (signingInfo.hasMultipleSigners()) signingInfo.apkContentsSigners
            else signingInfo.signingCertificateHistory
        } else {
            @Suppress("DEPRECATION")
            pkgInfo.signatures
        }
        if (sigs.isNullOrEmpty()) return emptySet()
        val md = MessageDigest.getInstance("SHA-256")
        return sigs.map { sig ->
            md.digest(sig.toByteArray()).joinToString("") { "%02X".format(it) }
        }.toSet()
    }

    fun openReleasesPageInBrowser(context: Context): Boolean {
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(RELEASES_WEB_URL)).apply {
                if (context !is Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    internal fun parseLatestReleaseJson(rawJson: String): GitHubReleaseUpdate? {
        if (rawJson.isBlank()) return null
        return runCatching {
            parseReleaseObject(JSONObject(rawJson))
        }.getOrNull()
    }

    internal fun parseHighestReleaseFromArrayJson(rawJsonArray: String): GitHubReleaseUpdate? {
        if (rawJsonArray.isBlank()) return null
        return runCatching {
            val array = JSONArray(rawJsonArray)
            var best: GitHubReleaseUpdate? = null
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val candidate = parseReleaseObject(obj) ?: continue
                if (best == null || isRemoteVersionNewer(candidate.remoteVersion, best.remoteVersion)) {
                    best = candidate
                }
            }
            best
        }.getOrNull()
    }

    private fun parseReleaseObject(json: JSONObject): GitHubReleaseUpdate? {
        if (json.optBoolean("draft", false)) return null
        if (json.optBoolean("prerelease", false)) return null
        val rawTag = json.optString("tag_name", "")
        val remoteVersion = normalizeVersionTag(rawTag)
        if (parseNumericVersionParts(remoteVersion).isEmpty()) return null

        val assets = json.optJSONArray("assets") ?: return null
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val assetName = asset.optString("name", "").trim()
            val downloadUrl = asset.optString("browser_download_url", "").trim()
            if (assetName.endsWith(".apk", ignoreCase = true) && isAllowedGitHubApkUrl(downloadUrl)) {
                val sanitizedName = sanitizeApkFileName(remoteVersion)
                return GitHubReleaseUpdate(
                    remoteVersion = remoteVersion,
                    apkDownloadUrl = downloadUrl,
                    apkFileName = sanitizedName
                )
            }
        }
        return null
    }

    internal fun normalizeVersionTag(rawTag: String): String {
        return rawTag.trim().removePrefix("v").removePrefix("V").trim()
    }

    internal fun isRemoteVersionNewer(remoteVersion: String, installedVersion: String): Boolean {
        val remoteParts = parseNumericVersionParts(remoteVersion)
        val installedParts = parseNumericVersionParts(installedVersion)
        if (remoteParts.isEmpty() || installedParts.isEmpty()) return false

        val maxLen = maxOf(remoteParts.size, installedParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val l = installedParts.getOrElse(i) { 0 }
            if (r > l) return true
            if (r < l) return false
        }
        return false
    }

    private fun parseNumericVersionParts(version: String): List<Int> {
        val clean = normalizeVersionTag(version)
            .substringBefore('-')
            .substringBefore('+')
            .trim()
        if (clean.isBlank()) return emptyList()
        val parts = clean.split('.')
        val numbers = ArrayList<Int>(parts.size)
        for (part in parts) {
            val n = part.trim().toIntOrNull() ?: return emptyList()
            numbers.add(n)
        }
        return numbers
    }

    internal fun isAllowedGitHubApkUrl(url: String): Boolean {
        if (url.isBlank()) return false
        return runCatching {
            val uri = URI(url)
            val scheme = uri.scheme?.lowercase()
            val host = uri.host?.lowercase() ?: return@runCatching false
            scheme == "https" && (
                host == "github.com" ||
                    host.endsWith(".github.com") ||
                    host == "githubusercontent.com" ||
                    host.endsWith(".githubusercontent.com")
                )
        }.getOrDefault(false)
    }

    private fun sanitizeApkFileName(version: String): String {
        val cleanVer = normalizeVersionTag(version).replace(SAFE_FILENAME_REGEX, "_")
        return "RutaSV-Offline-$cleanVer.apk"
    }

    fun canInstallPackages(context: Context): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()
    }

    fun openInstallUnknownAppsSettings(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        return runCatching {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                if (context !is Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(settingsIntent)
            true
        }.getOrDefault(false)
    }

    fun enqueueApkDownload(context: Context, update: GitHubReleaseUpdate): Pair<Long, File>? {
        if (!isAllowedGitHubApkUrl(update.apkDownloadUrl)) return null
        return runCatching {
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
                ?: return@runCatching null
            val downloadsDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                ?: return@runCatching null
            if (!downloadsDir.exists()) {
                downloadsDir.mkdirs()
            }
            val targetFile = File(downloadsDir, update.apkFileName)
            if (targetFile.exists()) {
                targetFile.delete()
            }

            val request = DownloadManager.Request(Uri.parse(update.apkDownloadUrl))
                .setTitle("RutaSV Offline ${update.remoteVersion}")
                .setDescription("Descargando actualización")
                .setMimeType("application/vnd.android.package-archive")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalFilesDir(
                    context,
                    Environment.DIRECTORY_DOWNLOADS,
                    update.apkFileName
                )

            val downloadId = dm.enqueue(request)
            downloadId to targetFile
        }.getOrNull()
    }

    fun queryDownloadStatus(context: Context, downloadId: Long): DownloadStatusSnapshot? {
        return runCatching {
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
                ?: return@runCatching null
            val query = DownloadManager.Query().setFilterById(downloadId)
            dm.query(query)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val statusIdx = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                    val dlIdx = cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                    val totalIdx = cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                    val localUriIdx = cursor.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI)
                    val status = if (statusIdx >= 0) cursor.getInt(statusIdx) else DownloadManager.STATUS_FAILED
                    val bytesDl = if (dlIdx >= 0) cursor.getLong(dlIdx) else 0L
                    val totalBytes = if (totalIdx >= 0) cursor.getLong(totalIdx) else -1L
                    val localFile = if (localUriIdx >= 0) {
                        val rawUri = cursor.getString(localUriIdx)
                        if (!rawUri.isNullOrBlank()) {
                            runCatching {
                                val parsed = Uri.parse(rawUri)
                                val path = parsed.path
                                if (parsed.scheme == "file" && !path.isNullOrBlank()) {
                                    File(path)
                                } else null
                            }.getOrNull()
                        } else null
                    } else null
                    DownloadStatusSnapshot(status, bytesDl, totalBytes, localFile)
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    fun launchApkInstaller(context: Context, apkFile: File): Boolean {
        if (!apkFile.exists() || apkFile.length() < MIN_VALID_APK_BYTES) return false
        return runCatching {
            val authority = "${context.applicationContext.packageName}.fileprovider"
            val contentUri = FileProvider.getUriForFile(context, authority, apkFile)
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (context !is Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(installIntent)
            true
        }.getOrElse {
            openInstallUnknownAppsSettings(context)
            false
        }
    }
}
