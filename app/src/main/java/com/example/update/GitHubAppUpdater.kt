package com.example.update

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

data class GitHubReleaseUpdate(
    val remoteVersion: String,
    val apkDownloadUrl: String,
    val apkFileName: String
)

sealed interface AppUpdateUiState {
    data object Hidden : AppUpdateUiState
    data class Available(val update: GitHubReleaseUpdate) : AppUpdateUiState
    data class Downloading(val update: GitHubReleaseUpdate, val progress: Float?) : AppUpdateUiState
}

sealed interface ManualUpdateCheckResult {
    data class UpdateAvailable(val update: GitHubReleaseUpdate) : ManualUpdateCheckResult
    data class UpToDate(val currentVersion: String) : ManualUpdateCheckResult
    data object NetworkError : ManualUpdateCheckResult
}

data class DownloadStatusSnapshot(
    val status: Int,
    val bytesDownloaded: Long,
    val totalBytes: Long
)

object GitHubAppUpdater {

    const val RELEASES_LATEST_URL =
        "https://api.github.com/repos/kevinardoxd790-wq/Ruta-sv12/releases/latest"

    private val SAFE_FILENAME_REGEX = Regex("[^A-Za-z0-9._-]")

    suspend fun checkForAvailableUpdate(context: Context): GitHubReleaseUpdate? =
        (checkForUpdateWithResult(context) as? ManualUpdateCheckResult.UpdateAvailable)?.update

    suspend fun checkForUpdateWithResult(context: Context): ManualUpdateCheckResult =
        withContext(Dispatchers.IO) {
            runCatching {
                val installedVersion = getInstalledVersionName(context)
                val connection = (URL(RELEASES_LATEST_URL).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    setRequestProperty("Accept", "application/vnd.github.v3+json")
                    setRequestProperty("User-Agent", "RutaSV-Offline-Android")
                    connectTimeout = 5_000
                    readTimeout = 5_000
                    instanceFollowRedirects = true
                }
                try {
                    if (connection.responseCode !in 200..299) {
                        return@runCatching ManualUpdateCheckResult.NetworkError
                    }
                    val body = connection.inputStream.bufferedReader().use { it.readText() }
                    val candidate = parseLatestReleaseJson(body)
                        ?: return@runCatching ManualUpdateCheckResult.UpToDate(installedVersion)
                    if (isRemoteVersionNewer(candidate.remoteVersion, installedVersion)) {
                        ManualUpdateCheckResult.UpdateAvailable(candidate)
                    } else {
                        ManualUpdateCheckResult.UpToDate(installedVersion)
                    }
                } finally {
                    connection.disconnect()
                }
            }.getOrDefault(ManualUpdateCheckResult.NetworkError)
        }

    fun getInstalledVersionName(context: Context): String {
        return runCatching {
            val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            pkgInfo.versionName.orEmpty()
        }.getOrDefault("")
    }

    internal fun parseLatestReleaseJson(rawJson: String): GitHubReleaseUpdate? {
        if (rawJson.isBlank()) return null
        return runCatching {
            val json = JSONObject(rawJson)
            if (json.optBoolean("draft", false)) return@runCatching null
            val rawTag = json.optString("tag_name", "")
            val remoteVersion = normalizeVersionTag(rawTag)
            if (remoteVersion.isBlank()) return@runCatching null

            val assets = json.optJSONArray("assets") ?: return@runCatching null
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val assetName = asset.optString("name", "").trim()
                val downloadUrl = asset.optString("browser_download_url", "").trim()
                if (assetName.endsWith(".apk", ignoreCase = true) && isAllowedGitHubApkUrl(downloadUrl)) {
                    val sanitizedName = sanitizeApkFileName(remoteVersion)
                    return@runCatching GitHubReleaseUpdate(
                        remoteVersion = remoteVersion,
                        apkDownloadUrl = downloadUrl,
                        apkFileName = sanitizedName
                    )
                }
            }
            null
        }.getOrNull()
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
                    val status = if (statusIdx >= 0) cursor.getInt(statusIdx) else DownloadManager.STATUS_FAILED
                    val bytesDl = if (dlIdx >= 0) cursor.getLong(dlIdx) else 0L
                    val totalBytes = if (totalIdx >= 0) cursor.getLong(totalIdx) else -1L
                    DownloadStatusSnapshot(status, bytesDl, totalBytes)
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    fun launchApkInstaller(context: Context, apkFile: File): Boolean {
        if (!apkFile.exists()) return false
        return runCatching {
            val authority = "${context.applicationContext.packageName}.fileprovider"
            val contentUri = FileProvider.getUriForFile(context, authority, apkFile)
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
            true
        }.getOrElse {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                runCatching {
                    val settingsIntent = Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}")
                    ).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(settingsIntent)
                }
            }
            false
        }
    }
}
