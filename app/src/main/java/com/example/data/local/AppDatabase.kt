package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        SavedPlaceEntity::class,
        OfflinePlaceFtsEntity::class,
        RouteHistoryEntity::class,
        SearchedLocationEntity::class,
        CachedRouteEntity::class
    ],
    version = 7,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun savedPlaceDao(): SavedPlaceDao
    abstract fun offlinePlaceDao(): OfflinePlaceDao
    abstract fun routeHistoryDao(): RouteHistoryDao
    abstract fun searchedLocationDao(): SearchedLocationDao
    abstract fun cachedRouteDao(): CachedRouteDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE VIRTUAL TABLE IF NOT EXISTS `offline_places_fts` USING FTS4(
                        `name` TEXT NOT NULL,
                        `normalizedName` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `subtitle` TEXT NOT NULL,
                        `latitude` REAL NOT NULL,
                        `longitude` REAL NOT NULL,
                        `rankPriority` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `blocked_turns` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `streetName` TEXT NOT NULL,
                        `latitude` REAL NOT NULL,
                        `longitude` REAL NOT NULL,
                        `radiusMeters` REAL NOT NULL,
                        `directionBearingDeg` REAL NOT NULL,
                        `missedCount` INTEGER NOT NULL,
                        `isConfirmedBlocked` INTEGER NOT NULL,
                        `lastUpdatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `route_history` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `originLabel` TEXT NOT NULL,
                        `originLatitude` REAL NOT NULL,
                        `originLongitude` REAL NOT NULL,
                        `destinationLabel` TEXT NOT NULL,
                        `destinationLatitude` REAL NOT NULL,
                        `destinationLongitude` REAL NOT NULL,
                        `profileName` TEXT NOT NULL,
                        `distanceMeters` REAL NOT NULL,
                        `durationMillis` INTEGER NOT NULL,
                        `timestamp` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `searched_locations` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `normalizedName` TEXT NOT NULL,
                        `searchQuery` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `subtitle` TEXT NOT NULL,
                        `latitude` REAL NOT NULL,
                        `longitude` REAL NOT NULL,
                        `searchCount` INTEGER NOT NULL,
                        `lastSearchedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cached_routes` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `cacheKey` TEXT NOT NULL,
                        `destinationLabel` TEXT NOT NULL,
                        `profileName` TEXT NOT NULL,
                        `originLatitude` REAL NOT NULL,
                        `originLongitude` REAL NOT NULL,
                        `destinationLatitude` REAL NOT NULL,
                        `destinationLongitude` REAL NOT NULL,
                        `blockedSignature` TEXT NOT NULL,
                        `routePointsEncoded` TEXT NOT NULL,
                        `offRoadTailEncoded` TEXT NOT NULL,
                        `offRoadTailMeters` REAL NOT NULL,
                        `totalDistanceMeters` REAL NOT NULL,
                        `totalTimeMillis` INTEGER NOT NULL,
                        `stepsSerialized` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_cached_routes_cacheKey` ON `cached_routes` (`cacheKey`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cached_routes_updatedAt` ON `cached_routes` (`updatedAt`)")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `potholes` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `streetName` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `latitude` REAL NOT NULL,
                        `longitude` REAL NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS `blocked_turns`")
                db.execSQL("DROP TABLE IF EXISTS `potholes`")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "rutasv_offline.db"
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7
                    )
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
