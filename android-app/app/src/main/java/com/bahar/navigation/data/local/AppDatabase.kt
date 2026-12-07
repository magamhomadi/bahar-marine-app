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
}

@Database(
    entities = [WaypointEntity::class, TrackEntity::class, TrackPointEntity::class],
    version = 1,
    exportSchema = false
)
@TypeConverters(MarineConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun waypointDao(): WaypointDao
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
                ).build().also { INSTANCE = it }
            }
        }
    }
}
