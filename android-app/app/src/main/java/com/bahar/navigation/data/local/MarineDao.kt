package com.bahar.navigation.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface WaypointDao {
    @Query("SELECT * FROM waypoints ORDER BY createdAtEpochMs DESC")
    fun observeAll(): Flow<List<WaypointEntity>>

    @Query("SELECT * FROM waypoints WHERE category = :category ORDER BY createdAtEpochMs DESC LIMIT 1")
    suspend fun getLatestByCategory(category: WaypointCategory): WaypointEntity?

    @Query("SELECT * FROM waypoints ORDER BY createdAtEpochMs DESC")
    suspend fun getAll(): List<WaypointEntity>

    @Query("SELECT COUNT(*) FROM waypoints")
    suspend fun getCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(waypoint: WaypointEntity): Long

    @Update
    suspend fun update(waypoint: WaypointEntity)

    @Delete
    suspend fun delete(waypoint: WaypointEntity)

    @Query("DELETE FROM waypoints WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface MarineZoneDao {
    @Query("SELECT * FROM marine_zones ORDER BY updatedAtEpochMs DESC")
    fun observeAll(): Flow<List<MarineZoneEntity>>

    @Query("SELECT COUNT(*) FROM marine_zones")
    suspend fun getCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(zones: List<MarineZoneEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(zone: MarineZoneEntity)

    @Delete
    suspend fun delete(zone: MarineZoneEntity)
}

@Dao
interface TrackDao {
    @Query("SELECT * FROM tracks ORDER BY startedAtEpochMs DESC")
    fun observeAllTracks(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks ORDER BY startedAtEpochMs DESC")
    suspend fun getAllTracks(): List<TrackEntity>

    @Query("SELECT * FROM tracks WHERE isActive = 1 LIMIT 1")
    suspend fun getActiveTrack(): TrackEntity?

    @Query("SELECT * FROM tracks ORDER BY startedAtEpochMs DESC LIMIT 1")
    suspend fun getLatestTrack(): TrackEntity?

    @Query("SELECT * FROM tracks WHERE id = :trackId LIMIT 1")
    suspend fun getTrackById(trackId: Long): TrackEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrack(track: TrackEntity): Long

    @Query("UPDATE tracks SET isActive = 0, endedAtEpochMs = :endedAtMs, distanceMeters = :distanceMeters WHERE id = :trackId")
    suspend fun finishTrack(trackId: Long, endedAtMs: Long, distanceMeters: Double)

    @Query("DELETE FROM tracks WHERE id = :trackId")
    suspend fun deleteTrackById(trackId: Long)

    @Insert
    suspend fun insertPoint(point: TrackPointEntity)

    @Insert
    suspend fun insertPoints(points: List<TrackPointEntity>)

    @Query("SELECT * FROM track_points WHERE trackId = :trackId ORDER BY timestampMs ASC")
    fun observePointsForTrack(trackId: Long): Flow<List<TrackPointEntity>>

    @Query("SELECT * FROM track_points WHERE trackId = :trackId ORDER BY timestampMs ASC")
    suspend fun getPointsForTrack(trackId: Long): List<TrackPointEntity>

    @Query("SELECT * FROM track_points ORDER BY timestampMs ASC LIMIT 1200")
    fun observeAllPoints(): Flow<List<TrackPointEntity>>
}

@Dao
interface FishingLogDao {
    @Query("SELECT * FROM fishing_logs ORDER BY timestampMs DESC")
    fun observeAll(): Flow<List<FishingLogEntity>>

    @Query("SELECT * FROM fishing_logs ORDER BY timestampMs DESC LIMIT :limit")
    suspend fun getRecent(limit: Int = 120): List<FishingLogEntity>

    @Query("SELECT * FROM fishing_logs WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): FishingLogEntity?

    @Query("SELECT COUNT(*) FROM fishing_logs WHERE trackId = :trackId")
    suspend fun countByTrackId(trackId: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: FishingLogEntity): Long

    @Delete
    suspend fun delete(log: FishingLogEntity)

    @Query("DELETE FROM fishing_logs WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface SignalSpotDao {
    @Query("SELECT * FROM signal_spots ORDER BY timestampMs DESC")
    fun observeAll(): Flow<List<SignalSpotEntity>>

    @Query("SELECT * FROM signal_spots ORDER BY timestampMs DESC")
    suspend fun getAll(): List<SignalSpotEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(spot: SignalSpotEntity): Long

    @Update
    suspend fun update(spot: SignalSpotEntity)

    @Delete
    suspend fun delete(spot: SignalSpotEntity)
}

@Dao
interface BreadcrumbDao {
    @Query("SELECT * FROM breadcrumb_points ORDER BY timestampMs ASC")
    fun observeAll(): Flow<List<BreadcrumbPointEntity>>

    @Query("SELECT * FROM breadcrumb_points WHERE timestampMs >= :minTimestampMs ORDER BY timestampMs ASC")
    fun observeRecent(minTimestampMs: Long): Flow<List<BreadcrumbPointEntity>>

    @Query("SELECT * FROM breadcrumb_points ORDER BY timestampMs DESC LIMIT 1")
    suspend fun getLatestPoint(): BreadcrumbPointEntity?

    @Insert
    suspend fun insert(point: BreadcrumbPointEntity): Long

    @Query("DELETE FROM breadcrumb_points WHERE timestampMs < :cutoffMs")
    suspend fun deleteOlderThan(cutoffMs: Long): Int
}

@Dao
interface TripAccountingDao {
    @Query("SELECT * FROM trip_accounting ORDER BY updatedAtMs DESC")
    fun observeAllAccountings(): Flow<List<TripAccountingEntity>>

    @Query("SELECT * FROM trip_crew ORDER BY createdAtMs ASC, id ASC")
    fun observeAllCrew(): Flow<List<TripCrewEntity>>

    @Query("SELECT * FROM trip_expenses ORDER BY createdAtMs DESC, id DESC")
    fun observeAllExpenses(): Flow<List<TripExpenseEntity>>

    @Query("SELECT * FROM trip_catches ORDER BY createdAtMs DESC, id DESC")
    fun observeAllCatches(): Flow<List<TripCatchEntity>>

    @Query("SELECT * FROM trip_accounting WHERE id = :id LIMIT 1")
    fun observeAccountingById(id: Long): Flow<TripAccountingEntity?>

    @Query("SELECT * FROM trip_accounting WHERE id = :id LIMIT 1")
    suspend fun getAccountingById(id: Long): TripAccountingEntity?

    @Query("SELECT * FROM trip_accounting WHERE linkedTripKey = :linkedTripKey ORDER BY updatedAtMs DESC LIMIT 1")
    suspend fun getByLinkedTripKey(linkedTripKey: String): TripAccountingEntity?

    @Query("SELECT * FROM trip_crew WHERE accountingId = :accountingId ORDER BY createdAtMs ASC, id ASC")
    fun observeCrewForAccounting(accountingId: Long): Flow<List<TripCrewEntity>>

    @Query("SELECT * FROM trip_crew WHERE accountingId = :accountingId ORDER BY createdAtMs ASC, id ASC")
    suspend fun getCrewForAccounting(accountingId: Long): List<TripCrewEntity>

    @Query("SELECT * FROM trip_expenses WHERE accountingId = :accountingId ORDER BY createdAtMs DESC, id DESC")
    fun observeExpensesForAccounting(accountingId: Long): Flow<List<TripExpenseEntity>>

    @Query("SELECT * FROM trip_catches WHERE accountingId = :accountingId ORDER BY createdAtMs DESC, id DESC")
    fun observeCatchesForAccounting(accountingId: Long): Flow<List<TripCatchEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAccounting(item: TripAccountingEntity): Long

    @Update
    suspend fun updateAccounting(item: TripAccountingEntity)

    @Query("UPDATE trip_accounting SET updatedAtMs = :nowMs WHERE id = :accountingId")
    suspend fun touchUpdated(accountingId: Long, nowMs: Long = System.currentTimeMillis())

    @Query("DELETE FROM trip_accounting WHERE id = :id")
    suspend fun deleteAccountingById(id: Long)

    @Query("DELETE FROM trip_accounting WHERE linkedTripKey = :linkedTripKey")
    suspend fun deleteByLinkedTripKey(linkedTripKey: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCrew(member: TripCrewEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCrewList(members: List<TripCrewEntity>)

    @Update
    suspend fun updateCrew(member: TripCrewEntity)

    @Delete
    suspend fun deleteCrew(member: TripCrewEntity)

    @Query("DELETE FROM trip_crew WHERE accountingId = :accountingId")
    suspend fun deleteCrewForAccounting(accountingId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpense(expense: TripExpenseEntity): Long

    @Delete
    suspend fun deleteExpense(expense: TripExpenseEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCatch(item: TripCatchEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCatches(items: List<TripCatchEntity>)

    @Update
    suspend fun updateCatch(item: TripCatchEntity)

    @Delete
    suspend fun deleteCatch(item: TripCatchEntity)

    @Query("SELECT invoiceId FROM imported_invoices")
    suspend fun getImportedInvoiceIds(): List<String>

    @Query("SELECT EXISTS(SELECT 1 FROM imported_invoices WHERE invoiceId = :invoiceId)")
    suspend fun isInvoiceImported(invoiceId: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertImportedInvoice(entry: ImportedInvoiceEntity)
}


