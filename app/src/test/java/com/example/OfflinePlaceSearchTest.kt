package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.CachedRouteRepository
import com.example.data.local.OfflinePlaceFtsEntity
import com.example.data.local.OfflinePlaceRepository
import com.example.data.local.RouteHistoryRepository
import com.example.data.local.SavedPlaceRepository
import com.example.data.local.SearchedLocationRepository
import com.example.map.OfflineRouteResult
import com.example.map.RouteBlockZone
import com.example.map.RouteProfile
import com.example.map.RouteStep
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mapsforge.core.model.LatLong
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OfflinePlaceSearchTest {

    @Test
    fun fts4SearchSupportsAccentInsensitivePrefixAndDistanceRanking() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        try {
            val repo = OfflinePlaceRepository(db.offlinePlaceDao())
            repo.insertBatch(
                listOf(
                    OfflinePlaceFtsEntity(
                        name = "Torre Futura",
                        normalizedName = OfflinePlaceFtsEntity.normalizeText("Torre Futura"),
                        category = "Edificio / Oficinas",
                        subtitle = "89 Avenida Norte, San Salvador",
                        latitude = 13.7089,
                        longitude = -89.2422,
                        rankPriority = 4
                    ),
                    OfflinePlaceFtsEntity(
                        name = "Paseo General Escalón",
                        normalizedName = OfflinePlaceFtsEntity.normalizeText("Paseo General Escalón"),
                        category = "Calle / Vía",
                        subtitle = "Red vial de El Salvador",
                        latitude = 13.7024,
                        longitude = -89.2361,
                        rankPriority = 1
                    ),
                    OfflinePlaceFtsEntity(
                        name = "Multiplaza",
                        normalizedName = OfflinePlaceFtsEntity.normalizeText("Multiplaza"),
                        category = "Centro comercial / Súper",
                        subtitle = "Antiguo Cuscatlán",
                        latitude = 13.6791,
                        longitude = -89.2504,
                        rankPriority = 4
                    )
                )
            )

            assertEquals(3, repo.count())

            val torreMatches = repo.search("torre fut", 13.7000, -89.2400)
            assertTrue("Expected Torre Futura match", torreMatches.isNotEmpty())
            assertEquals("Torre Futura", torreMatches.first().name)
            assertTrue((torreMatches.first().distanceMeters ?: 0.0) > 100.0)

            // Accent-insensitive & out-of-order token prefix query
            val escalonMatches = repo.search("escalon paseo", 13.7000, -89.2400)
            assertTrue("Expected Paseo General Escalón match", escalonMatches.isNotEmpty())
            assertEquals("Paseo General Escalón", escalonMatches.first().name)
        } finally {
            db.close()
        }
    }

    @Test
    fun migration1To2CreatesOfflineFtsTableWithoutLosingSavedPlaces() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_migration_v1_v2.db"
        context.deleteDatabase(dbName)

        // Create a version-1 database manually matching SavedPlaceEntity schema
        val v1Helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `saved_places` (
                                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                `name` TEXT NOT NULL,
                                `notes` TEXT NOT NULL,
                                `category` TEXT NOT NULL,
                                `latitude` REAL NOT NULL,
                                `longitude` REAL NOT NULL,
                                `isFavorite` INTEGER NOT NULL,
                                `createdAt` INTEGER NOT NULL,
                                `lastUsedAt` INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            INSERT INTO `saved_places`
                            (`name`, `notes`, `category`, `latitude`, `longitude`, `isFavorite`, `createdAt`, `lastUsedAt`)
                            VALUES ('Casa', '', 'Casa', 13.69, -89.21, 1, 1000, 1000)
                            """.trimIndent()
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        )
        v1Helper.writableDatabase.close()

        // Open with Room v7 + MIGRATION_1_2 .. MIGRATION_6_7
        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(
                AppDatabase.MIGRATION_1_2,
                AppDatabase.MIGRATION_2_3,
                AppDatabase.MIGRATION_3_4,
                AppDatabase.MIGRATION_4_5,
                AppDatabase.MIGRATION_5_6,
                AppDatabase.MIGRATION_6_7
            )
            .allowMainThreadQueries()
            .build()
        try {
            val offlineRepo = OfflinePlaceRepository(migratedDb.offlinePlaceDao())
            assertEquals(0, offlineRepo.count())
            offlineRepo.insertBatch(
                listOf(
                    OfflinePlaceFtsEntity(
                        name = "Torre Futura",
                        normalizedName = "torre futura",
                        category = "Edificio / Oficinas",
                        subtitle = "San Salvador",
                        latitude = 13.7089,
                        longitude = -89.2422,
                        rankPriority = 4
                    )
                )
            )
            assertEquals(1, offlineRepo.count())
            assertEquals("Torre Futura", offlineRepo.search("torre", null, null).first().name)
            val survivingPlaces = migratedDb.savedPlaceDao().getAllPlacesOnce()
            assertEquals(1, survivingPlaces.size)
            assertEquals("Casa", survivingPlaces.first().name)
            assertEquals(0, migratedDb.routeHistoryDao().getAll().size)
            assertEquals(0, migratedDb.searchedLocationDao().getAll().size)
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun bundledPoiAssetLoadsAllElSalvadorPlacesAndRanksLocalPlazasByDistance() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = OfflinePlaceRepository(db.offlinePlaceDao())
            val total = com.example.map.OfflinePlaceIndexer.indexFromOfflineAssets(
                context = context,
                mapFile = null,
                hopper = null,
                onProgress = { _, _ -> },
                onBatch = { batch -> repo.insertBatch(batch) }
            )
            assertTrue("Expected >80,000 combined OSM + Overture places, got $total", total > 80_000)
            assertEquals(total, repo.count())

            // Searching "plaza" from Santa Tecla / San Salvador must surface local plazas nearby
            val santaTeclaLat = 13.6769
            val santaTeclaLon = -89.2797
            val plazaMatches = repo.search("plaza", santaTeclaLat, santaTeclaLon, maxResults = 30)
            assertTrue("Expected local plaza matches", plazaMatches.isNotEmpty())
            assertTrue(
                "Closest plaza should be near San Salvador/La Libertad (< 15 km), got ${plazaMatches.first().name} at ${plazaMatches.first().distanceMeters}",
                (plazaMatches.first().distanceMeters ?: Double.MAX_VALUE) < 15_000.0
            )

            // Overture-sourced place lookup + clean subtitle formatting
            val cobanosMatches = repo.search("cobanos", 13.525, -89.800, maxResults = 10)
            assertTrue("Expected Los Cobanos matches", cobanosMatches.isNotEmpty())
            assertTrue(
                "Subtitles should not contain raw CSV double-quote artifacts",
                cobanosMatches.none { it.subtitle.contains("\"\"") }
            )
        } finally {
            db.close()
        }
    }

    @Test
    fun routeHistoryAndSearchedLocationPersistAndSurviveFtsReindex() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val offlineRepo = OfflinePlaceRepository(db.offlinePlaceDao())
            val historyRepo = RouteHistoryRepository(db.routeHistoryDao())
            val searchRepo = SearchedLocationRepository(db.searchedLocationDao(), db.offlinePlaceDao())

            // Route history records and deduplicates rapid consecutive reroutes within 60m
            historyRepo.recordRoute(
                originLabel = "Mi GPS",
                originLat = 13.7000,
                originLon = -89.2200,
                destinationLabel = "Metrocentro San Salvador",
                destinationLat = 13.7056,
                destinationLon = -89.2116,
                profileName = "CAR",
                distanceMeters = 1850.0,
                durationMillis = 240_000L
            )
            historyRepo.recordRoute(
                originLabel = "Mi GPS",
                originLat = 13.7002,
                originLon = -89.2201,
                destinationLabel = "Metrocentro San Salvador",
                destinationLat = 13.70565,
                destinationLon = -89.21162,
                profileName = "CAR",
                distanceMeters = 1800.0,
                durationMillis = 230_000L
            )
            val historyItems = db.routeHistoryDao().getAll()
            assertEquals(1, historyItems.size)
            assertEquals("Metrocentro San Salvador", historyItems.first().destinationLabel)

            // Saving a searched custom name persists in searched_locations and stays indexed across FTS clear+reindex
            searchRepo.saveSearchedLocation(
                name = "Bodega Secreta Soyapango",
                searchQuery = "13.7105, -89.1422",
                category = "Guardado local",
                subtitle = "Ubicación guardada en tu teléfono",
                latitude = 13.7105,
                longitude = -89.1422
            )
            assertEquals(1, db.searchedLocationDao().getAll().size)

            offlineRepo.clearAll()
            assertEquals(0, offlineRepo.count())
            searchRepo.reindexSavedSearchesIntoFts()

            val ftsMatches = offlineRepo.search("bodega secreta", 13.7000, -89.2000)
            assertTrue("Expected locally searched name to survive FTS rebuild", ftsMatches.isNotEmpty())
            assertEquals("Bodega Secreta Soyapango", ftsMatches.first().name)
        } finally {
            db.close()
        }
    }

    @Test
    fun bundledTrafficSignalsAssetContainsElSalvadorIntersections() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val coords = mutableListOf<Pair<Double, Double>>()
        context.assets.open("el-salvador-signals.dat").use { raw ->
            BufferedReader(InputStreamReader(GZIPInputStream(raw))).use { reader ->
                var line = reader.readLine()
                while (line != null) {
                    val parts = line.split('\t')
                    if (parts.size >= 2) {
                        val lat = parts[0].toDoubleOrNull()
                        val lon = parts[1].toDoubleOrNull()
                        if (lat != null && lon != null) {
                            coords.add(lat to lon)
                        }
                    }
                    line = reader.readLine()
                }
            }
        }
        assertTrue("Expected >100 traffic signals in El Salvador, got ${coords.size}", coords.size > 100)
        assertTrue(
            "All signals should lie inside El Salvador bounds",
            coords.all { (lat, lon) -> lat in 13.05..14.55 && lon in -90.25..-87.60 }
        )
    }

    @Test
    fun silentRouteCachePersistsAndInvalidatesWhenBlockedTurnsChange() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val cacheRepo = CachedRouteRepository(db.cachedRouteDao())
            val p0 = LatLong(13.6985, -89.1914)
            val p1 = LatLong(13.7001, -89.2055)
            val p2 = LatLong(13.7015, -89.2245)
            val route = OfflineRouteResult(
                profile = RouteProfile.CAR,
                origin = p0,
                destination = p2,
                routePoints = listOf(p0, p1, p2),
                offRoadTailPoints = emptyList(),
                offRoadTailMeters = 0.0,
                totalDistanceMeters = 3600.0,
                totalTimeMillis = 390_000L,
                steps = listOf(
                    RouteStep(0, 0, "Continúa por Alameda", "Alameda", 1800.0, 180_000L, p0.latitude, p0.longitude),
                    RouteStep(1, 4, "Llegaste a Casa", "", 0.0, 0L, p2.latitude, p2.longitude)
                )
            )

            cacheRepo.saveRouteSilently(route, "Casa", emptyList())

            val cachedHit = cacheRepo.findMatchingRoute(
                startLat = 13.6986,
                startLon = -89.1915,
                endLat = 13.7015,
                endLon = -89.2245,
                profile = RouteProfile.CAR,
                blockedZones = emptyList()
            )
            assertNotNull("Expected silent cached route hit", cachedHit)
            assertEquals(3, cachedHit!!.routePoints.size)
            assertEquals(2, cachedHit.steps.size)
            assertEquals(3600.0, cachedHit.totalDistanceMeters, 1e-3)

            // Blocking a wrong-way street must invalidate the cached route
            val invalidated = cacheRepo.findMatchingRoute(
                startLat = 13.6986,
                startLon = -89.1915,
                endLat = 13.7015,
                endLon = -89.2245,
                profile = RouteProfile.CAR,
                blockedZones = listOf(RouteBlockZone(13.7001, -89.2055, 16.0))
            )
            assertNull("Cache must invalidate when blocked zones change", invalidated)
        } finally {
            db.close()
        }
    }

    @Test
    fun saveOrReplaceCategoryPlaceUpdatesCasaAndTrabajoWithoutDuplicates() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val savedRepo = SavedPlaceRepository(db.savedPlaceDao())
            val firstCasa = savedRepo.saveOrReplaceCategoryPlace(
                category = "Casa",
                name = "Casa",
                notes = "Ubicación fijada",
                latitude = 13.6900,
                longitude = -89.2100
            )
            assertEquals("Casa", firstCasa.name)

            val updatedCasa = savedRepo.saveOrReplaceCategoryPlace(
                category = "Casa",
                name = "Casa",
                notes = "Actualizada en mapa",
                latitude = 13.7025,
                longitude = -89.2400
            )
            assertEquals(firstCasa.id, updatedCasa.id)
            assertEquals(13.7025, updatedCasa.latitude, 1e-6)
            assertEquals(13.7025, savedRepo.getByCategoryOrName("Casa")!!.latitude, 1e-6)

            val trabajo = savedRepo.saveOrReplaceCategoryPlace(
                category = "Trabajo",
                name = "Trabajo",
                notes = "Oficina",
                latitude = 13.7089,
                longitude = -89.2422
            )
            assertEquals("Trabajo", trabajo.category)
            assertNotNull(savedRepo.getByCategoryOrName("Trabajo"))
        } finally {
            db.close()
        }
    }
}
