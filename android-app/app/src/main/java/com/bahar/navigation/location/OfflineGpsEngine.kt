package com.bahar.navigation.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class MarineLocationFix(
    val latitude: Double,
    val longitude: Double,
    val speedKnots: Double,
    val bearingDeg: Float,
    val accuracyMeters: Float,
    val providerSource: String,
    val timestampMs: Long
)

class OfflineGpsEngine(private val context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val locationManager =
        context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val fusedClient = LocationServices.getFusedLocationProviderClient(context)

    fun isGpsProviderEnabled(): Boolean =
        runCatching { locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)

    fun getLastSavedAnchorOrDefault(): Pair<Double, Double> {
        val lat = prefs.getFloat(KEY_ANCHOR_LAT, Float.NaN).toDouble()
        val lon = prefs.getFloat(KEY_ANCHOR_LON, Float.NaN).toDouble()
        if (!lat.isNaN() && !lon.isNaN() && (lat != 0.0 || lon != 0.0)) {
            return lat to lon
        }
        return DEFAULT_HODEIDAH_LAT to DEFAULT_HODEIDAH_LON
    }

    @SuppressLint("MissingPermission")
    fun observeMarineLocation(intervalMs: Long = 1000L, minDistanceM: Float = 0f): Flow<MarineLocationFix> =
        callbackFlow {
            fun emitLocation(loc: Location, source: String) {
                if (loc.latitude == 0.0 && loc.longitude == 0.0) return
                prefs.edit()
                    .putFloat(KEY_ANCHOR_LAT, loc.latitude.toFloat())
                    .putFloat(KEY_ANCHOR_LON, loc.longitude.toFloat())
                    .apply()

                val speedKnots = (loc.speed * 1.943844).coerceAtLeast(0.0)
                trySend(
                    MarineLocationFix(
                        latitude = loc.latitude,
                        longitude = loc.longitude,
                        speedKnots = speedKnots,
                        bearingDeg = if (loc.hasBearing()) loc.bearing else 0f,
                        accuracyMeters = if (loc.hasAccuracy()) loc.accuracy else 99f,
                        providerSource = source,
                        timestampMs = loc.time
                    )
                )
            }

            // 1. Direct hardware GPS_PROVIDER (works 100% offline in open sea without Play Services)
            val hardwareListener = LocationListener { location ->
                emitLocation(location, "GPS_HARDWARE")
            }

            if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                locationManager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    intervalMs,
                    minDistanceM,
                    hardwareListener,
                    Looper.getMainLooper()
                )
                locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)?.let {
                    emitLocation(it, "GPS_LAST_KNOWN")
                }
            }

            // 2. FusedLocationProvider secondary stream for quick lock & sensor fusion
            val fusedRequest = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, intervalMs)
                .setMinUpdateIntervalMillis(intervalMs.coerceAtLeast(500L))
                .setMinUpdateDistanceMeters(minDistanceM)
                .setMaxUpdateDelayMillis(0L)
                .setWaitForAccurateLocation(false)
                .build()

            val fusedCallback = object : LocationCallback() {
                override fun onLocationResult(result: LocationResult) {
                    result.lastLocation?.let { emitLocation(it, "FUSED_GPS") }
                }
            }

            runCatching {
                fusedClient.requestLocationUpdates(fusedRequest, fusedCallback, Looper.getMainLooper())
            }

            awaitClose {
                runCatching { locationManager.removeUpdates(hardwareListener) }
                runCatching { fusedClient.removeLocationUpdates(fusedCallback) }
            }
        }

    companion object {
        private const val PREFS_NAME = "bahar_gps_anchor_prefs"
        private const val KEY_ANCHOR_LAT = "last_anchor_lat"
        private const val KEY_ANCHOR_LON = "last_anchor_lon"
        const val DEFAULT_HODEIDAH_LAT = 14.7979
        const val DEFAULT_HODEIDAH_LON = 42.9540
        private const val EARTH_RADIUS_METERS = 6371000.0

        fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val dLat = Math.toRadians(lat2 - lat1)
            val dLon = Math.toRadians(lon2 - lon1)
            val a = sin(dLat / 2).pow(2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
            val c = 2 * atan2(sqrt(a), sqrt(1 - a))
            return EARTH_RADIUS_METERS * c
        }

        fun bearingDegrees(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Float {
            val phi1 = Math.toRadians(lat1)
            val phi2 = Math.toRadians(lat2)
            val dLambda = Math.toRadians(lon2 - lon1)
            val y = sin(dLambda) * cos(phi2)
            val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLambda)
            val deg = Math.toDegrees(atan2(y, x))
            return ((deg + 360.0) % 360.0).toFloat()
        }
    }
}

/**
 * Weighted 3-point GPS smoother (20% oldest / 30% middle / 50% newest) with:
 * - Rejection of poor accuracy fixes (> 50m)
 * - Rejection of physically impossible short-interval jumps (> 85 km/h within < 10s),
 *   without blocking legitimate long-distance moves after screen-off or GPS outage (>= 10s)
 * - Stationary anti-jitter lock when speed < 0.8 km/h and displacement < 2.5m
 */
class MarineLocationSmoother {

    private val recentValidPoints = ArrayDeque<MarineLocationFix>(3)
    private var lastAcceptedRawFix: MarineLocationFix? = null
    private var lastOutputFix: MarineLocationFix? = null
    private var consecutiveRejectedJumps: Int = 0

    @Synchronized
    fun reset() {
        recentValidPoints.clear()
        lastAcceptedRawFix = null
        lastOutputFix = null
        consecutiveRejectedJumps = 0
    }

    @Synchronized
    fun filterAndSmooth(rawFix: MarineLocationFix): MarineLocationFix? {
        if ((rawFix.latitude == 0.0 && rawFix.longitude == 0.0) ||
            rawFix.latitude.isNaN() || rawFix.longitude.isNaN() ||
            rawFix.latitude.isInfinite() || rawFix.longitude.isInfinite()
        ) {
            return null
        }

        // Ignore poor readings (> 50m accuracy)
        if (rawFix.accuracyMeters > MAX_ACCURACY_METERS) {
            return null
        }

        val nowMs = System.currentTimeMillis()
        val normalizedTimeMs = if (rawFix.timestampMs > 0L) rawFix.timestampMs else nowMs
        if (rawFix.providerSource == "GPS_LAST_KNOWN" &&
            lastAcceptedRawFix != null
        ) {
            return lastOutputFix
        }
        val normalizedFix = if (normalizedTimeMs != rawFix.timestampMs) {
            rawFix.copy(timestampMs = normalizedTimeMs)
        } else {
            rawFix
        }

        val prevRaw = lastAcceptedRawFix
        if (prevRaw != null) {
            val dtMs = normalizedFix.timestampMs - prevRaw.timestampMs
            val rawDistMeters = OfflineGpsEngine.distanceMeters(
                prevRaw.latitude,
                prevRaw.longitude,
                normalizedFix.latitude,
                normalizedFix.longitude
            )

            // Deduplicate identical dual-provider (Hardware + Fused) emissions at the same timestamp
            if (dtMs <= 0L && rawDistMeters < 0.35 && prevRaw.providerSource != "GPS_LAST_KNOWN") {
                return lastOutputFix
            }

            // Replace stale last-known seed cleanly when real live GPS arrives
            if (prevRaw.providerSource == "GPS_LAST_KNOWN" &&
                normalizedFix.providerSource != "GPS_LAST_KNOWN"
            ) {
                recentValidPoints.clear()
                consecutiveRejectedJumps = 0
            } else if (dtMs in 1L until SHORT_JUMP_WINDOW_MS) {
                // Reject physically impossible short-interval jumps (> 85 km/h within < 10s)
                val dtSeconds = (dtMs / 1000.0).coerceAtLeast(0.5)
                val impliedSpeedKmh = (rawDistMeters / dtSeconds) * 3.6
                if (rawDistMeters > 20.0 && impliedSpeedKmh > MAX_REALISTIC_BOAT_SPEED_KMH) {
                    consecutiveRejectedJumps++
                    if (consecutiveRejectedJumps < MAX_CONSECUTIVE_JUMP_REJECTIONS) {
                        return null
                    }
                    // Self-recover after repeated consistent fixes so tracking never freezes
                    recentValidPoints.clear()
                    consecutiveRejectedJumps = 0
                } else {
                    consecutiveRejectedJumps = 0
                }
            } else if (dtMs >= SHORT_JUMP_WINDOW_MS) {
                // Never reject long distances after signal gap or screen-off period (>= 10s)
                consecutiveRejectedJumps = 0
                if (rawDistMeters > OUTAGE_WINDOW_RESET_METERS) {
                    recentValidPoints.clear()
                }
            } else {
                // Out-of-order stale timestamp (< -2s) from another provider
                if (dtMs < -2_000L) {
                    return null
                }
                consecutiveRejectedJumps = 0
            }
        }

        // Stationary deadband: speed < 0.8 km/h and position change < 2.5 meters -> lock arrow cleanly
        val currentAnchor = lastOutputFix
        val speedKmh = normalizedFix.speedKnots * KNOTS_TO_KMH
        if (currentAnchor != null) {
            val moveFromAnchorMeters = OfflineGpsEngine.distanceMeters(
                currentAnchor.latitude,
                currentAnchor.longitude,
                normalizedFix.latitude,
                normalizedFix.longitude
            )
            if (speedKmh < STATIONARY_SPEED_KMH && moveFromAnchorMeters < STATIONARY_DISTANCE_METERS) {
                lastAcceptedRawFix = normalizedFix
                val lockedFix = currentAnchor.copy(
                    speedKnots = normalizedFix.speedKnots,
                    accuracyMeters = normalizedFix.accuracyMeters,
                    providerSource = normalizedFix.providerSource,
                    timestampMs = normalizedFix.timestampMs
                )
                lastOutputFix = lockedFix
                return lockedFix
            }
        }

        if (recentValidPoints.size >= 3) {
            recentValidPoints.removeFirst()
        }
        recentValidPoints.addLast(normalizedFix)

        val (smoothedLat, smoothedLon) = computeWeightedPosition(recentValidPoints)
        val smoothedFix = normalizedFix.copy(
            latitude = smoothedLat,
            longitude = smoothedLon
        )

        lastAcceptedRawFix = normalizedFix
        lastOutputFix = smoothedFix
        return smoothedFix
    }

    companion object {
        const val MAX_ACCURACY_METERS = 50f
        const val MAX_REALISTIC_BOAT_SPEED_KMH = 85.0
        const val SHORT_JUMP_WINDOW_MS = 10_000L
        const val STATIONARY_SPEED_KMH = 0.8
        const val STATIONARY_DISTANCE_METERS = 2.5
        private const val KNOTS_TO_KMH = 1.852
        private const val OUTAGE_WINDOW_RESET_METERS = 250.0
        private const val MAX_CONSECUTIVE_JUMP_REJECTIONS = 3

        /**
         * Weighted smoothing across the last 3 valid fixes:
         * 20% oldest, 30% middle, 50% newest.
         */
        fun computeWeightedPosition(points: Collection<MarineLocationFix>): Pair<Double, Double> {
            val list = points.toList()
            return when (list.size) {
                0 -> 0.0 to 0.0
                1 -> list[0].latitude to list[0].longitude
                2 -> {
                    val lat = list[0].latitude * 0.375 + list[1].latitude * 0.625
                    val lon = list[0].longitude * 0.375 + list[1].longitude * 0.625
                    lat to lon
                }
                else -> {
                    val oldest = list[list.size - 3]
                    val middle = list[list.size - 2]
                    val newest = list[list.size - 1]
                    val lat = oldest.latitude * 0.20 + middle.latitude * 0.30 + newest.latitude * 0.50
                    val lon = oldest.longitude * 0.20 + middle.longitude * 0.30 + newest.longitude * 0.50
                    lat to lon
                }
            }
        }
    }
}
