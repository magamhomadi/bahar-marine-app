package com.bahar.navigation.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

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
}

@Database(
    entities = [
        WaypointEntity::class,
        MarineZoneEntity::class,
        TrackEntity::class,
        TrackPointEntity::class
    ],
    version = 2,
    exportSchema = false
)
@TypeConverters(MarineConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun waypointDao(): WaypointDao
    abstract fun marineZoneDao(): MarineZoneDao
    abstract fun trackDao(): TrackDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "bahar_offline_nav.db"
                )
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
                )
            )
            db.marineZoneDao().upsertAll(defaults)
        }
    }
}
