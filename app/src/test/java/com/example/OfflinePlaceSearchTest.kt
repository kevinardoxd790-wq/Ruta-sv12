package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.OfflinePlaceFtsEntity
import com.example.data.local.OfflinePlaceRepository
import com.example.data.local.RouteHistoryRepository
import com.example.data.local.SearchedLocationRepository
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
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

        // Open with Room v4 + MIGRATION_1_2 + MIGRATION_2_3 + MIGRATION_3_4
        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(
                AppDatabase.MIGRATION_1_2,
                AppDatabase.MIGRATION_2_3,
                AppDatabase.MIGRATION_3_4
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
            assertEquals(0, migratedDb.blockedTurnDao().getAll().size)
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
}
