package com.bahar.navigation.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class WaypointCategory(val labelAr: String) {
    FISHING_SPOT("موقع صيد"),
    SHALLOW_SHOAL("عارية / منطقة ضحلة"),
    SIGNAL_COVERAGE("نقطة تغطية اتصال"),
    HAZARD_REEF("منطقة خطر / شعاب"),
    HOME_PORT("الميناء / الانطلاق")
}

enum class MarineZoneType(val labelAr: String) {
    DANGER_REEF("منطقة خطرة / شعاب"),
    SHALLOW_SHOAL("عارية / منطقة ضحلة"),
    FISHING_HOTSPOT("منطقة صيد وفيرة")
}

enum class FishingMethod(val labelAr: String) {
    HAND_LINE("خيط / جلب"),
    NETS("شباك"),
    TROLLING("لفاح / جر"),
    DIVING("غوص")
}

enum class CatchAbundance(val labelAr: String, val scoreWeight: Double) {
    EXCELLENT("ممتاز", 3.0),
    MEDIUM("متوسط", 1.8),
    POOR("ضعيف", 0.6)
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
    val updatedAtEpochMs: Long = System.currentTimeMillis(),
    val polygonCoordsJson: String = ""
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

@Entity(tableName = "fishing_logs")
data class FishingLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val spotName: String,
    val latitude: Double,
    val longitude: Double,
    val fishSpecies: String,
    val method: FishingMethod,
    val abundance: CatchAbundance,
    val timestampMs: Long = System.currentTimeMillis(),
    val hourOfDay: Int,
    val windKnots: Double,
    val waveMeters: Double,
    val tideLabel: String,
    val notes: String = "",
    val trackId: Long? = null,
    val durationMs: Long = 0L,
    val distanceMeters: Double = 0.0
)

enum class SignalLevel(val labelAr: String, val score: Int) {
    STRONG("قوية", 3),
    MEDIUM("متوسطة", 2),
    WEAK("ضعيفة", 1)
}

enum class CellularNetworkType(val labelAr: String) {
    NET_2G("2G"),
    NET_3G("3G"),
    NET_4G("4G"),
    NET_5G("5G"),
    UNKNOWN("شبكة")
}

@Entity(tableName = "signal_spots")
data class SignalSpotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val latitude: Double,
    val longitude: Double,
    val signalLevel: SignalLevel,
    val networkType: CellularNetworkType,
    val timestampMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "breadcrumb_points",
    indices = [Index(value = ["timestampMs"])]
)
data class BreadcrumbPointEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val latitude: Double,
    val longitude: Double,
    val speedKnots: Double = 0.0,
    val bearingDeg: Float = 0f,
    val timestampMs: Long = System.currentTimeMillis()
)

enum class TripCrewRole(val labelAr: String, val defaultShares: Double) {
    BOAT("القارب", 1.0),
    CAPTAIN("الناخوذة", 1.5),
    SAILOR("بحّار", 1.0)
}

enum class TripExpenseCategory(val labelAr: String) {
    ICE("ثلج"),
    FUEL("بترول"),
    OIL("زيت"),
    BAIT("طعم"),
    PROVISIONS("مؤونة"),
    OTHER("أخرى")
}

@Entity(
    tableName = "trip_accounting",
    indices = [Index(value = ["linkedTripKey"])]
)
data class TripAccountingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val linkedTripKey: String = "",
    val trackId: Long? = null,
    val fishingLogId: Long? = null,
    val tripTitle: String,
    val notes: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
    val importedInvoiceId: String = ""
)

@Entity(tableName = "imported_invoices")
data class ImportedInvoiceEntity(
    @PrimaryKey val invoiceId: String,
    val firestoreDocId: String,
    val accountingId: Long,
    val traderName: String,
    val totalAmount: Double,
    val importedAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "trip_crew",
    foreignKeys = [
        ForeignKey(
            entity = TripAccountingEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountingId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["accountingId"])]
)
data class TripCrewEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountingId: Long,
    val name: String,
    val role: TripCrewRole,
    val shares: Double = 1.0,
    val advanceAmount: Double = 0.0,
    val deductAdvance: Boolean = true,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "trip_expenses",
    foreignKeys = [
        ForeignKey(
            entity = TripAccountingEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountingId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["accountingId"])]
)
data class TripExpenseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountingId: Long,
    val category: TripExpenseCategory,
    val title: String = "",
    val amount: Double,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "trip_catches",
    foreignKeys = [
        ForeignKey(
            entity = TripAccountingEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountingId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["accountingId"])]
)
data class TripCatchEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountingId: Long,
    val fishName: String,
    val quantityOrWeight: Double,
    val unitLabel: String = "كجم",
    val unitPrice: Double,
    val totalPrice: Double,
    val createdAtMs: Long = System.currentTimeMillis()
)



