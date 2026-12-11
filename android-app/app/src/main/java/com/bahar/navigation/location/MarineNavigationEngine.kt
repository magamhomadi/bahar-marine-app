package com.bahar.navigation.location

import com.bahar.navigation.data.local.FishingMethod
import com.bahar.navigation.data.local.WaypointEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

data class ActiveTripConfig(
    val isActive: Boolean = false,
    val targetSpecies: String = "كنعد / ديرك",
    val preferredMethod: FishingMethod = FishingMethod.HAND_LINE,
    val startedAtMs: Long = 0L
)

data class ActiveRouteState(
    val routeWaypoints: List<WaypointEntity> = emptyList(),
    val currentLegIndex: Int = 0,
    val currentLegStartLat: Double? = null,
    val currentLegStartLon: Double? = null
) {
    val currentTarget: WaypointEntity?
        get() = routeWaypoints.getOrNull(currentLegIndex)

    val remainingWaypoints: List<WaypointEntity>
        get() = if (currentLegIndex in routeWaypoints.indices) {
            routeWaypoints.subList(currentLegIndex, routeWaypoints.size)
        } else {
            emptyList()
        }

    val isActive: Boolean
        get() = currentTarget != null
}

data class NavigationMetrics(
    val targetWaypoint: WaypointEntity,
    val targetName: String,
    val legIndex: Int,
    val totalLegs: Int,
    val distanceMeters: Double,
    val distanceNm: Double,
    val distanceMetersLabel: String,
    val distanceNmLabel: String,
    val bearingDeg: Float,
    val etaTextAr: String,
    val crossTrackDeviationMeters: Double,
    val isOffCourse: Boolean,
    val isArrived: Boolean,
    val routeStatusLabelAr: String,
    val totalRouteDistanceMeters: Double = distanceMeters,
    val totalRouteDistanceNm: Double = distanceNm,
    val totalRouteDistanceKm: Double = distanceMeters / 1000.0,
    val totalRouteEtaTextAr: String = etaTextAr
)

object MarineNavigationMath {
    private const val EARTH_RADIUS_METERS = 6371000.0
    const val METERS_PER_NAUTICAL_MILE = 1852.0
    const val HEADING_VECTOR_METERS = 1852.0 // 1 NM live heading vector ahead of bow
    const val ARRIVAL_THRESHOLD_METERS = 10.0
    const val OFF_COURSE_THRESHOLD_METERS = 150.0

    /**
     * Projects a coordinate forward from (lat, lon) along bearingDeg for distanceMeters.
     */
    fun projectPoint(
        lat: Double,
        lon: Double,
        bearingDeg: Float,
        distanceMeters: Double
    ): Pair<Double, Double> {
        val angularDist = distanceMeters / EARTH_RADIUS_METERS
        val brgRad = Math.toRadians(bearingDeg.toDouble())
        val lat1 = Math.toRadians(lat)
        val lon1 = Math.toRadians(lon)

        val lat2 = asin(
            sin(lat1) * cos(angularDist) +
                cos(lat1) * sin(angularDist) * cos(brgRad)
        )
        val lon2 = lon1 + atan2(
            sin(brgRad) * sin(angularDist) * cos(lat1),
            cos(angularDist) - sin(lat1) * sin(lat2)
        )
        return Math.toDegrees(lat2) to Math.toDegrees(lon2)
    }

    /**
     * Shortest perpendicular/segment distance in meters from boat to the active route leg.
     */
    fun crossTrackDistanceMeters(
        boatLat: Double,
        boatLon: Double,
        startLat: Double,
        startLon: Double,
        endLat: Double,
        endLon: Double
    ): Double {
        val midLatRad = Math.toRadians((startLat + endLat) * 0.5)
        val cosLat = cos(midLatRad).coerceAtLeast(0.2)
        val bx = (endLon - startLon) * 111_320.0 * cosLat
        val by = (endLat - startLat) * 111_320.0
        val segLenSq = bx * bx + by * by
        if (segLenSq < 1.0) {
            return OfflineGpsEngine.distanceMeters(boatLat, boatLon, endLat, endLon)
        }
        val px = (boatLon - startLon) * 111_320.0 * cosLat
        val py = (boatLat - startLat) * 111_320.0
        val t = ((px * bx + py * by) / segLenSq).coerceIn(0.0, 1.0)
        val projX = t * bx
        val projY = t * by
        return hypot(px - projX, py - projY)
    }

    fun formatEtaArabic(distanceNm: Double, speedKnots: Double): String {
        if (speedKnots < 0.5) return "متوقف"
        val totalMinutes = ((distanceNm / speedKnots) * 60.0).roundToInt().coerceAtLeast(1)
        return if (totalMinutes >= 60) {
            val h = totalMinutes / 60
            val m = totalMinutes % 60
            if (m == 0) "${h}س" else "${h}س ${m}د"
        } else {
            "$totalMinutes دقيقة"
        }
    }

    fun evaluateMetrics(
        fix: MarineLocationFix?,
        routeState: ActiveRouteState
    ): NavigationMetrics? {
        val target = routeState.currentTarget ?: return null
        val startLat = routeState.currentLegStartLat
        val startLon = routeState.currentLegStartLon

        val distM = if (fix != null) {
            OfflineGpsEngine.distanceMeters(fix.latitude, fix.longitude, target.latitude, target.longitude)
        } else {
            0.0
        }
        val distNm = distM / METERS_PER_NAUTICAL_MILE
        val bearing = if (fix != null) {
            OfflineGpsEngine.bearingDegrees(fix.latitude, fix.longitude, target.latitude, target.longitude)
        } else {
            0f
        }
        val crossTrack = if (fix != null && startLat != null && startLon != null) {
            crossTrackDistanceMeters(
                boatLat = fix.latitude,
                boatLon = fix.longitude,
                startLat = startLat,
                startLon = startLon,
                endLat = target.latitude,
                endLon = target.longitude
            )
        } else {
            0.0
        }

        val isArrived = fix != null && distM < ARRIVAL_THRESHOLD_METERS
        val isOffCourse = fix != null && !isArrived && crossTrack > OFF_COURSE_THRESHOLD_METERS
        val eta = if (fix == null) {
            "بانتظار GPS"
        } else if (isArrived) {
            "وصلت"
        } else {
            formatEtaArabic(distNm, fix.speedKnots)
        }

        val metersLabel = if (fix == null) "—" else "${distM.roundToInt()} م"
        val nmLabel = if (fix == null) "—" else "${"%.2f".format(distNm)} NM"
        val statusLabel = when {
            fix == null -> "بانتظار GPS"
            isArrived -> "تم الوصول ✓"
            isOffCourse -> "انحراف عن المسار (${crossTrack.roundToInt()} م)"
            else -> "في المسار ✓"
        }

        var totalRouteMeters = distM
        val rem = routeState.remainingWaypoints
        for (i in 0 until rem.size - 1) {
            totalRouteMeters += OfflineGpsEngine.distanceMeters(
                rem[i].latitude,
                rem[i].longitude,
                rem[i + 1].latitude,
                rem[i + 1].longitude
            )
        }
        val totalRouteNm = totalRouteMeters / METERS_PER_NAUTICAL_MILE
        val totalRouteKm = totalRouteMeters / 1000.0
        val totalRouteEta = if (fix == null) {
            "بانتظار GPS"
        } else if (isArrived && rem.size <= 1) {
            "وصلت"
        } else if (fix.speedKnots >= 0.5) {
            formatEtaArabic(totalRouteNm, fix.speedKnots)
        } else {
            formatEtaArabic(totalRouteNm, 15.0)
        }

        return NavigationMetrics(
            targetWaypoint = target,
            targetName = target.name,
            legIndex = routeState.currentLegIndex,
            totalLegs = routeState.routeWaypoints.size,
            distanceMeters = distM,
            distanceNm = distNm,
            distanceMetersLabel = metersLabel,
            distanceNmLabel = nmLabel,
            bearingDeg = bearing,
            etaTextAr = eta,
            crossTrackDeviationMeters = crossTrack,
            isOffCourse = isOffCourse,
            isArrived = isArrived,
            routeStatusLabelAr = statusLabel,
            totalRouteDistanceMeters = totalRouteMeters,
            totalRouteDistanceNm = totalRouteNm,
            totalRouteDistanceKm = totalRouteKm,
            totalRouteEtaTextAr = totalRouteEta
        )
    }
}

object ActiveNavigationHolder {
    private val locationSmoother = MarineLocationSmoother()

    private val _routeState = MutableStateFlow(ActiveRouteState())
    val routeState: StateFlow<ActiveRouteState> = _routeState.asStateFlow()

    private val _tripConfig = MutableStateFlow(ActiveTripConfig())
    val tripConfig: StateFlow<ActiveTripConfig> = _tripConfig.asStateFlow()

    private val _liveMetrics = MutableStateFlow<NavigationMetrics?>(null)
    val liveMetrics: StateFlow<NavigationMetrics?> = _liveMetrics.asStateFlow()

    private val _latestFix = MutableStateFlow<MarineLocationFix?>(null)
    val latestFix: StateFlow<MarineLocationFix?> = _latestFix.asStateFlow()

    private val _isBackgroundTrackingActive = MutableStateFlow(false)
    val isBackgroundTrackingActive: StateFlow<Boolean> = _isBackgroundTrackingActive.asStateFlow()

    fun setBackgroundTrackingActive(active: Boolean) {
        _isBackgroundTrackingActive.value = active
    }

    fun startSingleRoute(target: WaypointEntity, boatLat: Double?, boatLon: Double?) {
        val next = ActiveRouteState(
            routeWaypoints = listOf(target),
            currentLegIndex = 0,
            currentLegStartLat = boatLat,
            currentLegStartLon = boatLon
        )
        _routeState.value = next
        _liveMetrics.value = MarineNavigationMath.evaluateMetrics(_latestFix.value, next)
    }

    fun startMultiWaypointRoute(waypoints: List<WaypointEntity>, boatLat: Double?, boatLon: Double?) {
        if (waypoints.isEmpty()) return
        val next = ActiveRouteState(
            routeWaypoints = waypoints,
            currentLegIndex = 0,
            currentLegStartLat = boatLat,
            currentLegStartLon = boatLon
        )
        _routeState.value = next
        _liveMetrics.value = MarineNavigationMath.evaluateMetrics(_latestFix.value, next)
    }

    fun addWaypointToRoute(target: WaypointEntity, boatLat: Double?, boatLon: Double?) {
        val curr = _routeState.value
        if (!curr.isActive) {
            startSingleRoute(target, boatLat, boatLon)
            return
        }
        val alreadyLast = curr.routeWaypoints.lastOrNull()?.let { last ->
            OfflineGpsEngine.distanceMeters(last.latitude, last.longitude, target.latitude, target.longitude) < 15.0
        } == true
        if (alreadyLast) return

        val next = curr.copy(
            routeWaypoints = curr.routeWaypoints + target,
            currentLegStartLat = curr.currentLegStartLat ?: boatLat,
            currentLegStartLon = curr.currentLegStartLon ?: boatLon
        )
        _routeState.value = next
        _liveMetrics.value = MarineNavigationMath.evaluateMetrics(_latestFix.value, next)
    }

    fun advanceToNextLegOrFinish(boatLat: Double?, boatLon: Double?): Boolean {
        val curr = _routeState.value
        val nextIndex = curr.currentLegIndex + 1
        return if (nextIndex < curr.routeWaypoints.size) {
            val prevTarget = curr.currentTarget
            val next = curr.copy(
                currentLegIndex = nextIndex,
                currentLegStartLat = boatLat ?: prevTarget?.latitude,
                currentLegStartLon = boatLon ?: prevTarget?.longitude
            )
            _routeState.value = next
            _liveMetrics.value = MarineNavigationMath.evaluateMetrics(_latestFix.value, next)
            true
        } else {
            clearRoute()
            false
        }
    }

    fun clearRoute() {
        _routeState.value = ActiveRouteState()
        _liveMetrics.value = null
    }

    fun startTrip(species: String, method: FishingMethod) {
        _tripConfig.value = ActiveTripConfig(
            isActive = true,
            targetSpecies = species.ifBlank { "كنعد / ديرك" },
            preferredMethod = method,
            startedAtMs = System.currentTimeMillis()
        )
    }

    fun endTrip() {
        _tripConfig.value = _tripConfig.value.copy(isActive = false)
    }

    fun updateLiveLocation(rawFix: MarineLocationFix?): MarineLocationFix? {
        if (rawFix == null) return null
        val smoothedFix = locationSmoother.filterAndSmooth(rawFix) ?: return null
        _latestFix.value = smoothedFix
        val currRoute = _routeState.value
        if (currRoute.isActive && (currRoute.currentLegStartLat == null || currRoute.currentLegStartLon == null)) {
            val anchored = currRoute.copy(
                currentLegStartLat = smoothedFix.latitude,
                currentLegStartLon = smoothedFix.longitude
            )
            _routeState.value = anchored
            _liveMetrics.value = MarineNavigationMath.evaluateMetrics(smoothedFix, anchored)
        } else {
            _liveMetrics.value = MarineNavigationMath.evaluateMetrics(smoothedFix, currRoute)
        }
        return smoothedFix
    }
}
