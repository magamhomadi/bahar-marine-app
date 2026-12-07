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

    private val locationManager =
        context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val fusedClient = LocationServices.getFusedLocationProviderClient(context)

    @SuppressLint("MissingPermission")
    fun observeMarineLocation(intervalMs: Long = 2000L, minDistanceM: Float = 3f): Flow<MarineLocationFix> =
        callbackFlow {
            fun emitLocation(loc: Location, source: String) {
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
                .setMinUpdateDistanceMeters(minDistanceM)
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
