package com.bahar.navigation.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

class MarineConverters {
    @TypeConverter
    fun fromCategory(value: WaypointCategory): String = value.name

    @TypeConverter
    fun toCategory(value: String): WaypointCategory =
        runCatching { WaypointCategory.valueOf(value) }.getOrDefault(WaypointCategory.FISHING_SPOT)

    @TypeConverter
    fun fromZoneType(value: MarineZoneType): String = value.name

    @TypeConverter
    fun toZoneType(value: String): MarineZoneType =
        runCatching { MarineZoneType.valueOf(value) }.getOrDefault(MarineZoneType.FISHING_HOTSPOT)

    @TypeConverter
    fun fromFishingMethod(value: FishingMethod): String = value.name

    @TypeConverter
    fun toFishingMethod(value: String): FishingMethod =
        runCatching { FishingMethod.valueOf(value) }.getOrDefault(FishingMethod.HAND_LINE)

    @TypeConverter
    fun fromCatchAbundance(value: CatchAbundance): String = value.name

    @TypeConverter
    fun toCatchAbundance(value: String): CatchAbundance =
        runCatching { CatchAbundance.valueOf(value) }.getOrDefault(CatchAbundance.MEDIUM)

    @TypeConverter
    fun fromSignalLevel(value: SignalLevel): String = value.name

    @TypeConverter
    fun toSignalLevel(value: String): SignalLevel =
        runCatching { SignalLevel.valueOf(value) }.getOrDefault(SignalLevel.WEAK)

    @TypeConverter
    fun fromCellularNetworkType(value: CellularNetworkType): String = value.name

    @TypeConverter
    fun toCellularNetworkType(value: String): CellularNetworkType =
        runCatching { CellularNetworkType.valueOf(value) }.getOrDefault(CellularNetworkType.UNKNOWN)
}

@Database(
    entities = [
        WaypointEntity::class,
        MarineZoneEntity::class,
        TrackEntity::class,
        TrackPointEntity::class,
        FishingLogEntity::class,
        SignalSpotEntity::class,
        BreadcrumbPointEntity::class
    ],
    version = 7,
    exportSchema = false
)
@TypeConverters(MarineConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun waypointDao(): WaypointDao
    abstract fun marineZoneDao(): MarineZoneDao
    abstract fun trackDao(): TrackDao
    abstract fun fishingLogDao(): FishingLogDao
    abstract fun signalSpotDao(): SignalSpotDao
    abstract fun breadcrumbDao(): BreadcrumbDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `fishing_logs` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `spotName` TEXT NOT NULL,
                        `latitude` REAL NOT NULL,
                        `longitude` REAL NOT NULL,
                        `fishSpecies` TEXT NOT NULL,
                        `method` TEXT NOT NULL,
                        `abundance` TEXT NOT NULL,
                        `timestampMs` INTEGER NOT NULL,
                        `hourOfDay` INTEGER NOT NULL,
                        `windKnots` REAL NOT NULL,
                        `waveMeters` REAL NOT NULL,
                        `tideLabel` TEXT NOT NULL,
                        `notes` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `signal_spots` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `latitude` REAL NOT NULL,
                        `longitude` REAL NOT NULL,
                        `signalLevel` TEXT NOT NULL,
                        `networkType` TEXT NOT NULL,
                        `timestampMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `fishing_logs` ADD COLUMN `trackId` INTEGER")
                db.execSQL("ALTER TABLE `fishing_logs` ADD COLUMN `durationMs` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `fishing_logs` ADD COLUMN `distanceMeters` REAL NOT NULL DEFAULT 0.0")
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `marine_zones` ADD COLUMN `polygonCoordsJson` TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `breadcrumb_points` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `latitude` REAL NOT NULL,
                        `longitude` REAL NOT NULL,
                        `speedKnots` REAL NOT NULL,
                        `bearingDeg` REAL NOT NULL,
                        `timestampMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_breadcrumb_points_timestampMs` ON `breadcrumb_points` (`timestampMs`)"
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "bahar_offline_nav.db"
                )
                    .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
                    .addCallback(object : Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            super.onCreate(db)
                            if (!db.isReadOnly) {
                                runCatching { db.execSQL("PRAGMA encoding = 'UTF-8'") }
                            }
                        }
                    })
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }

        suspend fun seedDefaultMarineZonesIfEmpty(db: AppDatabase) {
            if (db.marineZoneDao().getCount() > 0) return
            val defaults = listOf(
                MarineZoneEntity(
                    id = "seed_danger_jubail_reef",
                    name = "شعاب الجبيل الضحلة",
                    type = MarineZoneType.DANGER_REEF,
                    latitude = 27.0420,
                    longitude = 49.7180,
                    radiusMeters = 320.0,
                    seasonLabel = "طوال العام",
                    description = "منطقة شعاب مرجانية ضحلة — عمق أقل من 1.8 متر عند الجزر",
                    source = "seed"
                ),
                MarineZoneEntity(
                    id = "seed_danger_khor_rock",
                    name = "صخور رأس الزور المغمورة",
                    type = MarineZoneType.DANGER_REEF,
                    latitude = 27.4950,
                    longitude = 49.3620,
                    radiusMeters = 280.0,
                    seasonLabel = "طوال العام",
                    description = "تشكيلات صخرية قريبة من السطح تشكل خطراً على القوارب",
                    source = "seed"
                ),
                MarineZoneEntity(
                    id = "seed_hotspot_kanad",
                    name = "مقناص الكنعد الشمالي",
                    type = MarineZoneType.FISHING_HOTSPOT,
                    latitude = 27.1150,
                    longitude = 49.7940,
                    radiusMeters = 450.0,
                    seasonLabel = "موسم الكنعد (نوفمبر - مارس)",
                    description = "تيار بحري غني بأسماك الكنعد والسبيطي",
                    source = "seed"
                ),
                MarineZoneEntity(
                    id = "seed_hotspot_hamoor",
                    name = "هير الشعري والهامور",
                    type = MarineZoneType.FISHING_HOTSPOT,
                    latitude = 26.8650,
                    longitude = 50.1420,
                    radiusMeters = 380.0,
                    seasonLabel = "طوال الموسم",
                    description = "قاع رملي مرجاني عمق 14-18 متر مناسب للحداق",
                    source = "seed"
                ),
                MarineZoneEntity(
                    id = "seed_shoal_tarout",
                    name = "عارية رأس تنورة الضحلة",
                    type = MarineZoneType.SHALLOW_SHOAL,
                    latitude = 26.6450,
                    longitude = 50.1750,
                    radiusMeters = 340.0,
                    seasonLabel = "طوال العام",
                    description = "منطقة ضحلة وعارية رملية — يقل العمق عن 1.5 متر عند الجزر",
                    source = "seed"
                )
            )
            db.marineZoneDao().upsertAll(defaults)
        }
    }
}
