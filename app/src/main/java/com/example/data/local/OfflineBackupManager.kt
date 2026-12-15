package com.example.data.local

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import java.io.File
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class AppBackupSnapshot(
    val savedPlaces: List<SavedPlaceEntity> = emptyList(),
    val routeHistory: List<RouteHistoryEntity> = emptyList(),
    val searchedLocations: List<SearchedLocationEntity> = emptyList(),
    val blockedTurns: List<BlockedTurnEntity> = emptyList(),
    val potholes: List<PotholeEntity> = emptyList()
) {
    val totalRecords: Int
        get() = savedPlaces.size +
            routeHistory.size +
            searchedLocations.size +
            blockedTurns.size +
            potholes.size
}

object OfflineBackupCodec {

    private const val HEADER_LINE = "# RUTASV OFFLINE - ARCHIVO DE RESPALDO v1"

    fun encode(snapshot: AppBackupSnapshot, nowMillis: Long = System.currentTimeMillis()): String {
        val timestampText = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(nowMillis))
        val sb = StringBuilder()
        sb.appendLine(HEADER_LINE)
        sb.appendLine("# Respaldo con tus rutas, lugares guardados, búsquedas, bloqueos y túmulos.")
        sb.appendLine("# Actualizado: $timestampText")
        sb.appendLine()

        for (place in snapshot.savedPlaces) {
            sb.appendLine(
                "[LUGAR] " + listOf(
                    "nombre=${escapeField(place.name)}",
                    "categoria=${escapeField(place.category)}",
                    "lat=${place.latitude}",
                    "lon=${place.longitude}",
                    "nota=${escapeField(place.notes)}",
                    "favorito=${if (place.isFavorite) 1 else 0}",
                    "creado=${place.createdAt}",
                    "usado=${place.lastUsedAt}"
                ).joinToString(" | ")
            )
        }

        for (route in snapshot.routeHistory) {
            sb.appendLine(
                "[RUTA] " + listOf(
                    "origen=${escapeField(route.originLabel)}",
                    "olat=${route.originLatitude}",
                    "olon=${route.originLongitude}",
                    "destino=${escapeField(route.destinationLabel)}",
                    "dlat=${route.destinationLatitude}",
                    "dlon=${route.destinationLongitude}",
                    "perfil=${escapeField(route.profileName)}",
                    "dist=${route.distanceMeters}",
                    "tiempo=${route.durationMillis}",
                    "fecha=${route.timestamp}"
                ).joinToString(" | ")
            )
        }

        for (search in snapshot.searchedLocations) {
            sb.appendLine(
                "[BUSQUEDA] " + listOf(
                    "nombre=${escapeField(search.name)}",
                    "consulta=${escapeField(search.searchQuery)}",
                    "categoria=${escapeField(search.category)}",
                    "subtitulo=${escapeField(search.subtitle)}",
                    "lat=${search.latitude}",
                    "lon=${search.longitude}",
                    "veces=${search.searchCount}",
                    "fecha=${search.lastSearchedAt}"
                ).joinToString(" | ")
            )
        }

        for (block in snapshot.blockedTurns) {
            sb.appendLine(
                "[BLOQUEO] " + listOf(
                    "calle=${escapeField(block.streetName)}",
                    "lat=${block.latitude}",
                    "lon=${block.longitude}",
                    "radio=${block.radiusMeters}",
                    "rumbo=${block.directionBearingDeg}",
                    "conteo=${block.missedCount}",
                    "confirmado=${if (block.isConfirmedBlocked) 1 else 0}",
                    "fecha=${block.lastUpdatedAt}"
                ).joinToString(" | ")
            )
        }

        for (pothole in snapshot.potholes) {
            sb.appendLine(
                "[TUMULO] " + listOf(
                    "calle=${escapeField(pothole.streetName)}",
                    "nota=${escapeField(pothole.notes)}",
                    "lat=${pothole.latitude}",
                    "lon=${pothole.longitude}",
                    "fecha=${pothole.createdAt}"
                ).joinToString(" | ")
            )
        }

        return sb.toString()
    }

    fun decode(rawText: String): AppBackupSnapshot {
        val savedPlaces = mutableListOf<SavedPlaceEntity>()
        val routeHistory = mutableListOf<RouteHistoryEntity>()
        val searchedLocations = mutableListOf<SearchedLocationEntity>()
        val blockedTurns = mutableListOf<BlockedTurnEntity>()
        val potholes = mutableListOf<PotholeEntity>()

        rawText.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEach

            val spaceIdx = line.indexOf(' ')
            if (spaceIdx <= 0) return@forEach
            val tag = line.substring(0, spaceIdx).trim()
            val payload = line.substring(spaceIdx + 1)
            val fields = parseKeyValues(payload)

            when (tag) {
                "[LUGAR]" -> {
                    val lat = fields["lat"]?.toDoubleOrNull() ?: return@forEach
                    val lon = fields["lon"]?.toDoubleOrNull() ?: return@forEach
                    val name = unescapeField(fields["nombre"].orEmpty()).ifBlank { return@forEach }
                    val category = unescapeField(fields["categoria"].orEmpty()).ifBlank { "Punto" }
                    val notes = unescapeField(fields["nota"].orEmpty())
                    val isFav = (fields["favorito"] ?: "1") == "1"
                    val created = fields["creado"]?.toLongOrNull() ?: System.currentTimeMillis()
                    val used = fields["usado"]?.toLongOrNull() ?: created
                    savedPlaces.add(
                        SavedPlaceEntity(
                            name = name,
                            notes = notes,
                            category = category,
                            latitude = lat,
                            longitude = lon,
                            isFavorite = isFav,
                            createdAt = created,
                            lastUsedAt = used
                        )
                    )
                }

                "[RUTA]" -> {
                    val oLat = fields["olat"]?.toDoubleOrNull() ?: return@forEach
                    val oLon = fields["olon"]?.toDoubleOrNull() ?: return@forEach
                    val dLat = fields["dlat"]?.toDoubleOrNull() ?: return@forEach
                    val dLon = fields["dlon"]?.toDoubleOrNull() ?: return@forEach
                    val destLabel = unescapeField(fields["destino"].orEmpty()).ifBlank { return@forEach }
                    val originLabel = unescapeField(fields["origen"].orEmpty()).ifBlank { "Mi ubicación" }
                    val profile = unescapeField(fields["perfil"].orEmpty()).ifBlank { "CAR" }
                    val dist = fields["dist"]?.toDoubleOrNull() ?: 0.0
                    val duration = fields["tiempo"]?.toLongOrNull() ?: 0L
                    val timestamp = fields["fecha"]?.toLongOrNull() ?: System.currentTimeMillis()
                    routeHistory.add(
                        RouteHistoryEntity(
                            originLabel = originLabel,
                            originLatitude = oLat,
                            originLongitude = oLon,
                            destinationLabel = destLabel,
                            destinationLatitude = dLat,
                            destinationLongitude = dLon,
                            profileName = profile,
                            distanceMeters = dist,
                            durationMillis = duration,
                            timestamp = timestamp
                        )
                    )
                }

                "[BUSQUEDA]" -> {
                    val lat = fields["lat"]?.toDoubleOrNull() ?: return@forEach
                    val lon = fields["lon"]?.toDoubleOrNull() ?: return@forEach
                    val name = unescapeField(fields["nombre"].orEmpty()).ifBlank { return@forEach }
                    val query = unescapeField(fields["consulta"].orEmpty()).ifBlank { name }
                    val category = unescapeField(fields["categoria"].orEmpty()).ifBlank { "Lugar" }
                    val subtitle = unescapeField(fields["subtitulo"].orEmpty())
                    val count = fields["veces"]?.toIntOrNull()?.coerceAtLeast(1) ?: 1
                    val timestamp = fields["fecha"]?.toLongOrNull() ?: System.currentTimeMillis()
                    searchedLocations.add(
                        SearchedLocationEntity(
                            name = name,
                            normalizedName = OfflinePlaceFtsEntity.normalizeText(name),
                            searchQuery = query,
                            category = category,
                            subtitle = subtitle,
                            latitude = lat,
                            longitude = lon,
                            searchCount = count,
                            lastSearchedAt = timestamp
                        )
                    )
                }

                "[BLOQUEO]" -> {
                    val lat = fields["lat"]?.toDoubleOrNull() ?: return@forEach
                    val lon = fields["lon"]?.toDoubleOrNull() ?: return@forEach
                    val street = unescapeField(fields["calle"].orEmpty())
                    val radius = fields["radio"]?.toDoubleOrNull() ?: 14.0
                    val bearing = fields["rumbo"]?.toFloatOrNull() ?: -1f
                    val count = fields["conteo"]?.toIntOrNull() ?: 2
                    val confirmed = (fields["confirmado"] ?: "1") == "1"
                    val updated = fields["fecha"]?.toLongOrNull() ?: System.currentTimeMillis()
                    blockedTurns.add(
                        BlockedTurnEntity(
                            streetName = street,
                            latitude = lat,
                            longitude = lon,
                            radiusMeters = radius,
                            directionBearingDeg = bearing,
                            missedCount = count,
                            isConfirmedBlocked = confirmed,
                            lastUpdatedAt = updated
                        )
                    )
                }

                "[TUMULO]", "[BACHE]" -> {
                    val lat = fields["lat"]?.toDoubleOrNull() ?: return@forEach
                    val lon = fields["lon"]?.toDoubleOrNull() ?: return@forEach
                    val street = unescapeField(fields["calle"].orEmpty())
                    val notes = unescapeField(fields["nota"].orEmpty())
                    val created = fields["fecha"]?.toLongOrNull() ?: System.currentTimeMillis()
                    potholes.add(
                        PotholeEntity(
                            streetName = street,
                            notes = notes,
                            latitude = lat,
                            longitude = lon,
                            createdAt = created
                        )
                    )
                }
            }
        }

        return AppBackupSnapshot(
            savedPlaces = savedPlaces,
            routeHistory = routeHistory,
            searchedLocations = searchedLocations,
            blockedTurns = blockedTurns,
            potholes = potholes
        )
    }

    private fun parseKeyValues(payload: String): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        payload.split('|').forEach { rawPart ->
            val part = rawPart.trim()
            val eqIdx = part.indexOf('=')
            if (eqIdx > 0) {
                val key = part.substring(0, eqIdx).trim()
                val value = part.substring(eqIdx + 1).trim()
                map[key] = value
            }
        }
        return map
    }

    private fun escapeField(raw: String): String {
        return raw
            .replace("%", "%25")
            .replace("|", "%7C")
            .replace("=", "%3D")
            .replace("\r", "%0D")
            .replace("\n", "%0A")
    }

    private fun unescapeField(raw: String): String {
        return raw
            .replace("%0A", "\n")
            .replace("%0D", "\r")
            .replace("%3D", "=")
            .replace("%7C", "|")
            .replace("%25", "%")
    }
}

object OfflineBackupManager {
    const val BACKUP_FILE_NAME = "rutasv_respaldo.txt"
    private const val BACKUP_SUBDIR = "RutaSV_Offline"
    private const val PREFS_NAME = "rutasv_offline_prefs"
    private const val KEY_MEDIA_BACKUP_URI = "auto_backup_media_uri"

    fun getLocalBackupFile(context: Context): File =
        File(context.applicationContext.filesDir, BACKUP_FILE_NAME)

    fun writeAutoBackup(context: Context, snapshot: AppBackupSnapshot): Boolean {
        val encoded = OfflineBackupCodec.encode(snapshot)
        var anyWritten = false

        // 1. App-internal text file (preserved across in-app APK updates)
        runCatching {
            val localFile = getLocalBackupFile(context)
            val tmp = File(localFile.parentFile, "$BACKUP_FILE_NAME.tmp")
            tmp.writeText(encoded, StandardCharsets.UTF_8)
            if (localFile.exists()) localFile.delete()
            tmp.renameTo(localFile)
            anyWritten = true
        }

        // 2. Public Download/RutaSV_Offline/rutasv_respaldo.txt via Scoped Storage MediaStore (no permissions needed)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val existing = findExistingMediaUri(context)
                val writtenExisting = if (existing != null) {
                    writeBytesToMediaUri(context, existing, encoded)
                } else {
                    false
                }
                if (writtenExisting) {
                    anyWritten = true
                } else {
                    val created = createPublicMediaUri(context)
                    if (created != null && writeBytesToMediaUri(context, created, encoded)) {
                        anyWritten = true
                    }
                }
            }
        }

        return anyWritten
    }

    suspend fun restoreSnapshotIntoDatabase(
        db: AppDatabase,
        snapshot: AppBackupSnapshot
    ): Int {
        var importedCount = 0

        val savedDao = db.savedPlaceDao()
        val existingPlaces = savedDao.getAllPlacesOnce()
        for (place in snapshot.savedPlaces) {
            val isHomeOrWork = place.category.equals("Casa", ignoreCase = true) ||
                place.category.equals("Trabajo", ignoreCase = true)
            val alreadyExists = if (isHomeOrWork) {
                existingPlaces.any { it.category.equals(place.category, ignoreCase = true) }
            } else {
                existingPlaces.any {
                    it.name.equals(place.name, ignoreCase = true) &&
                        kotlin.math.abs(it.latitude - place.latitude) < 0.00025 &&
                        kotlin.math.abs(it.longitude - place.longitude) < 0.00025
                }
            }
            if (!alreadyExists) {
                savedDao.insertPlace(place.copy(id = 0))
                importedCount++
            }
        }

        val historyDao = db.routeHistoryDao()
        val existingHistory = historyDao.getAll()
        for (route in snapshot.routeHistory) {
            val alreadyExists = existingHistory.any {
                it.destinationLabel.equals(route.destinationLabel, ignoreCase = true) &&
                    kotlin.math.abs(it.destinationLatitude - route.destinationLatitude) < 0.0003 &&
                    kotlin.math.abs(it.destinationLongitude - route.destinationLongitude) < 0.0003 &&
                    kotlin.math.abs(it.timestamp - route.timestamp) < 5_000L
            }
            if (!alreadyExists) {
                historyDao.insert(route.copy(id = 0))
                importedCount++
            }
        }

        val searchDao = db.searchedLocationDao()
        val existingSearches = searchDao.getAll()
        for (search in snapshot.searchedLocations) {
            val alreadyExists = existingSearches.any {
                it.normalizedName == search.normalizedName &&
                    kotlin.math.abs(it.latitude - search.latitude) < 0.003 &&
                    kotlin.math.abs(it.longitude - search.longitude) < 0.003
            }
            if (!alreadyExists) {
                searchDao.insert(search.copy(id = 0))
                importedCount++
            }
        }

        val blockedDao = db.blockedTurnDao()
        val existingBlocked = blockedDao.getAll()
        for (turn in snapshot.blockedTurns) {
            val alreadyExists = existingBlocked.any {
                com.example.location.OfflineLocationTracker.haversineMeters(
                    it.latitude, it.longitude, turn.latitude, turn.longitude
                ) <= 18.0
            }
            if (!alreadyExists) {
                blockedDao.insert(turn.copy(id = 0))
                importedCount++
            }
        }

        val potholeRepo = PotholeRepository(db.potholeDao())
        for (pothole in snapshot.potholes) {
            val inserted = potholeRepo.addPotholeIfNotDuplicate(
                latitude = pothole.latitude,
                longitude = pothole.longitude,
                streetName = pothole.streetName,
                notes = pothole.notes,
                createdAt = pothole.createdAt
            )
            if (inserted) importedCount++
        }

        return importedCount
    }

    fun readBestAvailableBackupText(context: Context): String? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val publicUri = findExistingMediaUri(context)
            if (publicUri != null) {
                val text = readTextFromUri(context, publicUri)
                if (!text.isNullOrBlank()) return text
            }
        }
        val localFile = getLocalBackupFile(context)
        if (localFile.exists() && localFile.canRead()) {
            val text = runCatching { localFile.readText(StandardCharsets.UTF_8) }.getOrNull()
            if (!text.isNullOrBlank()) return text
        }
        return null
    }

    fun writeTextToUri(context: Context, uri: Uri, snapshot: AppBackupSnapshot): Boolean {
        return runCatching {
            val content = OfflineBackupCodec.encode(snapshot)
            context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                out.write(content.toByteArray(StandardCharsets.UTF_8))
                out.flush()
            } ?: return false
            true
        }.getOrDefault(false)
    }

    fun isTxtBackupFile(context: Context, uri: Uri): Boolean {
        val displayName = runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment

        val cleanName = displayName?.trim()?.lowercase(Locale.US).orEmpty()
        if (cleanName.contains('.')) {
            return cleanName.endsWith(".txt")
        }
        val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
        return mime.equals("text/plain", ignoreCase = true)
    }

    fun readTextFromUri(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                input.bufferedReader(StandardCharsets.UTF_8).readText()
            }
        }.getOrNull()
    }

    private fun writeBytesToMediaUri(context: Context, uri: Uri, text: String): Boolean {
        return runCatching {
            context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                out.write(text.toByteArray(StandardCharsets.UTF_8))
                out.flush()
            } ?: return false
            true
        }.getOrDefault(false)
    }

    private fun createPublicMediaUri(context: Context): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, BACKUP_FILE_NAME)
            put(MediaStore.Downloads.MIME_TYPE, "text/plain")
            put(
                MediaStore.Downloads.RELATIVE_PATH,
                "${Environment.DIRECTORY_DOWNLOADS}/$BACKUP_SUBDIR"
            )
        }
        val inserted = runCatching {
            context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
        }.getOrNull()

        if (inserted != null) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_MEDIA_BACKUP_URI, inserted.toString())
                .apply()
        }
        return inserted
    }

    private fun findExistingMediaUri(context: Context): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedUriStr = prefs.getString(KEY_MEDIA_BACKUP_URI, null)
        if (!savedUriStr.isNullOrBlank()) {
            val parsed = runCatching { Uri.parse(savedUriStr) }.getOrNull()
            if (parsed != null) {
                val exists = runCatching {
                    context.contentResolver.query(
                        parsed,
                        arrayOf(MediaStore.Downloads._ID),
                        null,
                        null,
                        null
                    )?.use { it.moveToFirst() } == true
                }.getOrDefault(false)
                if (exists) return parsed
            }
        }

        val projection = arrayOf(MediaStore.Downloads._ID)
        val selection = "${MediaStore.Downloads.DISPLAY_NAME} = ? AND ${MediaStore.Downloads.RELATIVE_PATH} LIKE ?"
        val selectionArgs = arrayOf(BACKUP_FILE_NAME, "%$BACKUP_SUBDIR%")
        return runCatching {
            context.contentResolver.query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                "${MediaStore.Downloads.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val id = cursor.getLong(0)
                    val uri = ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, id)
                    prefs.edit().putString(KEY_MEDIA_BACKUP_URI, uri.toString()).apply()
                    uri
                } else {
                    null
                }
            }
        }.getOrNull()
    }
}
