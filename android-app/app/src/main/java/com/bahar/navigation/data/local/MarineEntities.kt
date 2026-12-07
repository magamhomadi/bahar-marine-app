package com.bahar.navigation.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class WaypointCategory(val labelAr: String) {
    FISHING_SPOT("موقع صيد"),
    SIGNAL_COVERAGE("نقطة تغطية اتصال"),
    HAZARD_REEF("منطقة خطر / شعاب"),
    HOME_PORT("الميناء / الانطلاق")
}

enum class MarineZoneType(val labelAr: String) {
    DANGER_REEF("منطقة خطرة / شعاب"),
    FISHING_HOTSPOT("منطقة صيد وفيرة")
}

@Entity(tableName = "waypoints")
data class WaypointEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val category: WaypointCategory,
    val notes: String = "",
    val voiceNotePath: String? = null,
    val createdAtEpochMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "marine_zones")
data class MarineZoneEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: MarineZoneType,
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Double = 250.0,
    val seasonLabel: String = "",
    val description: String = "",
    val source: String = "local",
    val updatedAtEpochMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "tracks")
data class TrackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val startedAtEpochMs: Long = System.currentTimeMillis(),
    val endedAtEpochMs: Long? = null,
    val distanceMeters: Double = 0.0,
    val isActive: Boolean = true
)

@Entity(
    tableName = "track_points",
    foreignKeys = [
        ForeignKey(
            entity = TrackEntity::class,
            parentColumns = ["id"],
            childColumns = ["trackId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["trackId"])]
)
data class TrackPointEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val trackId: Long,
    val latitude: Double,
    val longitude: Double,
    val speedKnots: Double,
    val bearingDeg: Float,
    val accuracyMeters: Float,
    val timestampMs: Long = System.currentTimeMillis()
)
