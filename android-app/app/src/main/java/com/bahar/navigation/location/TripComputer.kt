package com.bahar.navigation.location

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class TripComputerState(
    val totalDistanceMeters: Double = 0.0,
    val maxSpeedKnots: Double = 0.0,
    val movingTimeMs: Long = 0L,
    val startedAtMs: Long = System.currentTimeMillis(),
    val lastFixLat: Double? = null,
    val lastFixLon: Double? = null,
    val lastFixTimeMs: Long? = null
) {
    val totalDistanceNm: Double
        get() = totalDistanceMeters / MarineNavigationMath.METERS_PER_NAUTICAL_MILE

    val totalDistanceKm: Double
        get() = totalDistanceMeters / 1000.0

    val avgSpeedKnots: Double
        get() {
            if (movingTimeMs < 3_000L || totalDistanceMeters < 5.0) return 0.0
            val movingHours = movingTimeMs / 3_600_000.0
            if (movingHours <= 0.0) return 0.0
            val rawAvg = totalDistanceNm / movingHours
            return rawAvg.coerceIn(0.0, maxOf(maxSpeedKnots, 65.0))
        }

    val formattedDistanceNm: String
        get() = String.format(Locale.US, "%.2f NM", totalDistanceNm)

    val formattedDistanceKm: String
        get() = String.format(Locale.US, "%.2f كم", totalDistanceKm)

    val formattedMaxSpeed: String
        get() = String.format(Locale.US, "%.1f عقدة", maxSpeedKnots)

    val formattedAvgSpeed: String
        get() = String.format(Locale.US, "%.1f عقدة", avgSpeedKnots)

    val formattedMovingTimeHm: String
        get() {
            val totalMinutes = (movingTimeMs / 60_000L).coerceAtLeast(0L)
            val hours = totalMinutes / 60L
            val minutes = totalMinutes % 60L
            return String.format(Locale.US, "%02d:%02d", hours, minutes)
        }
}

object TripComputer {
    private const val PREFS_NAME = "bahar_trip_computer_prefs"
    private const val KEY_DIST_M = "trip_distance_meters"
    private const val KEY_MAX_SPEED_KN = "trip_max_speed_knots"
    private const val KEY_MOVING_TIME_MS = "trip_moving_time_ms"
    private const val KEY_STARTED_AT_MS = "trip_started_at_ms"

    private const val MAX_VALID_ACCURACY_M = 45f
    private const val MAX_PLAUSIBLE_BOAT_SPEED_KN = 65.0
    private const val MIN_MOVING_SPEED_KN = 0.45
    private const val MAX_STEP_DURATION_MS = 20_000L

    private var appContext: Context? = null
    private val _state = MutableStateFlow(TripComputerState())
    val state: StateFlow<TripComputerState> = _state.asStateFlow()

    fun init(context: Context) {
        val appCtx = context.applicationContext
        appContext = appCtx
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedDist = java.lang.Double.longBitsToDouble(
            prefs.getLong(KEY_DIST_M, java.lang.Double.doubleToRawLongBits(0.0))
        ).takeIf { !it.isNaN() && it >= 0.0 } ?: 0.0
        val savedMaxSpd = java.lang.Double.longBitsToDouble(
            prefs.getLong(KEY_MAX_SPEED_KN, java.lang.Double.doubleToRawLongBits(0.0))
        ).takeIf { !it.isNaN() && it >= 0.0 } ?: 0.0
        val savedMovingMs = prefs.getLong(KEY_MOVING_TIME_MS, 0L).coerceAtLeast(0L)
        val savedStartedMs = prefs.getLong(KEY_STARTED_AT_MS, System.currentTimeMillis())

        _state.value = TripComputerState(
            totalDistanceMeters = savedDist,
            maxSpeedKnots = savedMaxSpd,
            movingTimeMs = savedMovingMs,
            startedAtMs = savedStartedMs
        )
    }

    fun onLocationFix(fix: MarineLocationFix) {
        if (fix.latitude == 0.0 && fix.longitude == 0.0) return
        if (fix.accuracyMeters > MAX_VALID_ACCURACY_M) return

        val fixTimeMs = if (fix.timestampMs > 0L) fix.timestampMs else System.currentTimeMillis()
        val curr = _state.value

        val updatedMaxSpeed = if (
            fix.accuracyMeters <= 35f &&
            fix.speedKnots in 0.3..MAX_PLAUSIBLE_BOAT_SPEED_KN &&
            fix.speedKnots > curr.maxSpeedKnots
        ) {
            fix.speedKnots
        } else {
            curr.maxSpeedKnots
        }

        val prevLat = curr.lastFixLat
        val prevLon = curr.lastFixLon
        val prevTimeMs = curr.lastFixTimeMs

        if (prevLat == null || prevLon == null || prevTimeMs == null) {
            val initialized = curr.copy(
                maxSpeedKnots = updatedMaxSpeed,
                lastFixLat = fix.latitude,
                lastFixLon = fix.longitude,
                lastFixTimeMs = fixTimeMs
            )
            _state.value = initialized
            persist(initialized)
            return
        }

        val dtMs = fixTimeMs - prevTimeMs
        if (dtMs <= 0L) {
            if (updatedMaxSpeed != curr.maxSpeedKnots) {
                val updated = curr.copy(maxSpeedKnots = updatedMaxSpeed)
                _state.value = updated
                persist(updated)
            }
            return
        }

        val stepMeters = OfflineGpsEngine.distanceMeters(prevLat, prevLon, fix.latitude, fix.longitude)
        val stepHours = dtMs / 3_600_000.0
        val impliedKnots = if (stepHours > 0.0) {
            (stepMeters / MarineNavigationMath.METERS_PER_NAUTICAL_MILE) / stepHours
        } else {
            0.0
        }

        // Reject GPS teleportation spikes
        if (impliedKnots > MAX_PLAUSIBLE_BOAT_SPEED_KN && stepMeters > 100.0) {
            val resynced = curr.copy(
                maxSpeedKnots = updatedMaxSpeed,
                lastFixLat = fix.latitude,
                lastFixLon = fix.longitude,
                lastFixTimeMs = fixTimeMs
            )
            _state.value = resynced
            persist(resynced)
            return
        }

        val isSpeedMoving = fix.speedKnots >= MIN_MOVING_SPEED_KN
        val isPositionMoving = stepMeters >= maxOf(10.0, (fix.accuracyMeters * 0.6).coerceAtMost(18.0)) &&
            impliedKnots >= MIN_MOVING_SPEED_KN

        val nextState = if (isSpeedMoving || isPositionMoving) {
            val addedDist = if (stepMeters >= 2.5) stepMeters else 0.0
            val addedMovingMs = dtMs.coerceAtMost(MAX_STEP_DURATION_MS)
            curr.copy(
                totalDistanceMeters = curr.totalDistanceMeters + addedDist,
                maxSpeedKnots = updatedMaxSpeed,
                movingTimeMs = curr.movingTimeMs + addedMovingMs,
                lastFixLat = fix.latitude,
                lastFixLon = fix.longitude,
                lastFixTimeMs = fixTimeMs
            )
        } else {
            // Stationary / anchored: keep anchor position so slow GPS jitter does not accumulate distance
            curr.copy(
                maxSpeedKnots = updatedMaxSpeed,
                lastFixTimeMs = fixTimeMs
            )
        }

        _state.value = nextState
        persist(nextState)
    }

    fun reset() {
        val fresh = TripComputerState(
            totalDistanceMeters = 0.0,
            maxSpeedKnots = 0.0,
            movingTimeMs = 0L,
            startedAtMs = System.currentTimeMillis(),
            lastFixLat = null,
            lastFixLon = null,
            lastFixTimeMs = null
        )
        _state.value = fresh
        persist(fresh)
    }

    private fun persist(state: TripComputerState) {
        val prefs = appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) ?: return
        prefs.edit()
            .putLong(KEY_DIST_M, java.lang.Double.doubleToRawLongBits(state.totalDistanceMeters))
            .putLong(KEY_MAX_SPEED_KN, java.lang.Double.doubleToRawLongBits(state.maxSpeedKnots))
            .putLong(KEY_MOVING_TIME_MS, state.movingTimeMs)
            .putLong(KEY_STARTED_AT_MS, state.startedAtMs)
            .apply()
    }
}
