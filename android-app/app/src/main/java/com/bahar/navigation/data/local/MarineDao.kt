package com.bahar.navigation.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface WaypointDao {
    @Query("SELECT * FROM waypoints ORDER BY createdAtEpochMs DESC")
    fun observeAll(): Flow<List<WaypointEntity>>

    @Query("SELECT * FROM waypoints WHERE category = :category ORDER BY createdAtEpochMs DESC LIMIT 1")
    suspend fun getLatestByCategory(category: WaypointCategory): WaypointEntity?

    @Query("SELECT COUNT(*) FROM waypoints")
    suspend fun getCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(waypoint: WaypointEntity): Long

    @Delete
    suspend fun delete(waypoint: WaypointEntity)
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

    @Query("SELECT * FROM tracks WHERE isActive = 1 LIMIT 1")
    suspend fun getActiveTrack(): TrackEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrack(track: TrackEntity): Long

    @Query("UPDATE tracks SET isActive = 0, endedAtEpochMs = :endedAtMs, distanceMeters = :distanceMeters WHERE id = :trackId")
    suspend fun finishTrack(trackId: Long, endedAtMs: Long, distanceMeters: Double)

    @Insert
    suspend fun insertPoint(point: TrackPointEntity)

    @Query("SELECT * FROM track_points WHERE trackId = :trackId ORDER BY timestampMs ASC")
    fun observePointsForTrack(trackId: Long): Flow<List<TrackPointEntity>>

    @Query("SELECT * FROM track_points ORDER BY timestampMs ASC LIMIT 1200")
    fun observeAllPoints(): Flow<List<TrackPointEntity>>
}
