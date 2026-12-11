package com.bahar.navigation.location

import com.bahar.navigation.data.local.AppDatabase
import com.bahar.navigation.data.local.BreadcrumbPointEntity
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.hypot

object BreadcrumbTrackManager {

    // 5 full days = 120 hours
    const val RETENTION_MS: Long = 5L * 24L * 60L * 60L * 1000L

    private const val MIN_INTERVAL_MS: Long = 4_000L
    private const val MIN_DISTANCE_METERS: Double = 18.0
    private const val TURN_MIN_DISTANCE_METERS: Double = 12.0
    private const val STATIONARY_MIN_DISTANCE_METERS: Double = 30.0
    private const val MAX_ACCEPTABLE_ACCURACY_METERS: Float = 45f
    private const val PRUNE_INTERVAL_MS: Long = 15L * 60L * 1000L

    private const val MAX_SEGMENT_GAP_MS: Long = 90L * 60L * 1000L
    private const val MAX_SEGMENT_JUMP_METERS: Double = 1_500.0
    private const val MAX_RENDER_VERTICES: Int = 1_400
    private const val EMPTY_FC = """{"type":"FeatureCollection","features":[]}"""

    private val writeMutex = Mutex()
    private var initializedFromDb = false
    private var lastSavedLat: Double? = null
    private var lastSavedLon: Double? = null
    private var lastSavedBearingDeg: Float = 0f
    private var lastSavedTimeMs: Long = 0L
    private var lastPruneTimeMs: Long = 0L

    suspend fun pruneExpired(db: AppDatabase): Int {
        val nowMs = System.currentTimeMillis()
        lastPruneTimeMs = nowMs
        val cutoffMs = nowMs - RETENTION_MS
        return runCatching {
            db.breadcrumbDao().deleteOlderThan(cutoffMs)
        }.getOrDefault(0)
    }

    suspend fun recordFixIfDue(db: AppDatabase, fix: MarineLocationFix) {
        if (fix.latitude == 0.0 && fix.longitude == 0.0) return
        if (fix.latitude.isNaN() || fix.longitude.isNaN()) return
        if (fix.accuracyMeters > MAX_ACCEPTABLE_ACCURACY_METERS) return

        val wallNow = System.currentTimeMillis()
        val pointTimeMs = if (fix.timestampMs > 0L && abs(wallNow - fix.timestampMs) <= 600_000L) {
            fix.timestampMs
        } else {
            wallNow
        }

        writeMutex.withLock {
            if (!initializedFromDb) {
                val latest = runCatching { db.breadcrumbDao().getLatestPoint() }.getOrNull()
                if (latest != null) {
                    lastSavedLat = latest.latitude
                    lastSavedLon = latest.longitude
                    lastSavedBearingDeg = latest.bearingDeg
                    lastSavedTimeMs = latest.timestampMs
                }
                initializedFromDb = true
            }

            if (lastSavedTimeMs > 0L && (pointTimeMs - lastSavedTimeMs) < MIN_INTERVAL_MS) {
                return
            }

            val prevLat = lastSavedLat
            val prevLon = lastSavedLon
            if (prevLat != null && prevLon != null) {
                val distMeters = OfflineGpsEngine.distanceMeters(
                    prevLat,
                    prevLon,
                    fix.latitude,
                    fix.longitude
                )
                val bearingDiff = abs(((fix.bearingDeg - lastSavedBearingDeg + 540f) % 360f) - 180f)
                val isStationaryDrift = fix.speedKnots < 0.5 && distMeters < STATIONARY_MIN_DISTANCE_METERS
                val isSharpMovingTurn = fix.speedKnots >= 1.0 &&
                    bearingDiff >= 18f &&
                    distMeters >= TURN_MIN_DISTANCE_METERS
                val movedEnough = distMeters >= MIN_DISTANCE_METERS || isSharpMovingTurn

                if (isStationaryDrift || !movedEnough) {
                    return
                }
            }

            val entity = BreadcrumbPointEntity(
                latitude = fix.latitude,
                longitude = fix.longitude,
                speedKnots = fix.speedKnots,
                bearingDeg = fix.bearingDeg,
                timestampMs = pointTimeMs
            )
            runCatching {
                db.breadcrumbDao().insert(entity)
                lastSavedLat = fix.latitude
                lastSavedLon = fix.longitude
                lastSavedBearingDeg = fix.bearingDeg
                lastSavedTimeMs = pointTimeMs
            }

            if (wallNow - lastPruneTimeMs >= PRUNE_INTERVAL_MS) {
                lastPruneTimeMs = wallNow
                runCatching {
                    db.breadcrumbDao().deleteOlderThan(wallNow - RETENTION_MS)
                }
            }
        }
    }

    fun buildDisplayGeoJson(
        points: List<BreadcrumbPointEntity>,
        nowMs: Long = System.currentTimeMillis()
    ): String {
        val cutoffMs = nowMs - RETENTION_MS
        val validPoints = points.filter { pt ->
            pt.timestampMs >= cutoffMs &&
                !pt.latitude.isNaN() &&
                !pt.longitude.isNaN() &&
                (pt.latitude != 0.0 || pt.longitude != 0.0)
        }
        if (validPoints.size < 2) return EMPTY_FC

        val segments = splitIntoSegments(validPoints)
        val thinnedSegments = mutableListOf<List<BreadcrumbPointEntity>>()
        var totalVertices = 0
        for (seg in segments) {
            val thinned = thinClosePoints(seg, minStepMeters = 14.0)
            if (thinned.size >= 2) {
                thinnedSegments.add(thinned)
                totalVertices += thinned.size
            }
        }
        if (thinnedSegments.isEmpty()) return EMPTY_FC

        val finalSegments = if (totalVertices > MAX_RENDER_VERTICES) {
            val epsilonDeg = if (totalVertices > 2_600) 0.00018 else 0.00009
            thinnedSegments.mapNotNull { seg ->
                val simplified = simplifyDouglasPeucker(seg, epsilonDeg)
                if (simplified.size >= 2) simplified else null
            }
        } else {
            thinnedSegments
        }

        val features = JSONArray()
        for (seg in finalSegments) {
            if (seg.size >= 2) {
                val coords = JSONArray()
                for (pt in seg) {
                    coords.put(JSONArray().put(pt.longitude).put(pt.latitude))
                }
                features.put(
                    JSONObject().apply {
                        put("type", "Feature")
                        put(
                            "geometry",
                            JSONObject().apply {
                                put("type", "LineString")
                                put("coordinates", coords)
                            }
                        )
                    }
                )
            }
        }

        if (features.length() == 0) return EMPTY_FC
        return JSONObject().apply {
            put("type", "FeatureCollection")
            put("features", features)
        }.toString()
    }

    private fun splitIntoSegments(sortedPoints: List<BreadcrumbPointEntity>): List<List<BreadcrumbPointEntity>> {
        val segments = mutableListOf<MutableList<BreadcrumbPointEntity>>()
        var currentSegment = mutableListOf<BreadcrumbPointEntity>()
        var prev: BreadcrumbPointEntity? = null

        for (pt in sortedPoints) {
            val previousPt = prev
            val shouldStartNew = if (previousPt == null) {
                false
            } else {
                val dt = pt.timestampMs - previousPt.timestampMs
                val distM = OfflineGpsEngine.distanceMeters(
                    previousPt.latitude,
                    previousPt.longitude,
                    pt.latitude,
                    pt.longitude
                )
                dt < 0L || dt > MAX_SEGMENT_GAP_MS || distM > MAX_SEGMENT_JUMP_METERS
            }

            if (shouldStartNew && currentSegment.isNotEmpty()) {
                if (currentSegment.size >= 2) {
                    segments.add(currentSegment)
                }
                currentSegment = mutableListOf()
            }
            currentSegment.add(pt)
            prev = pt
        }
        if (currentSegment.size >= 2) {
            segments.add(currentSegment)
        }
        return segments
    }

    private fun thinClosePoints(
        segment: List<BreadcrumbPointEntity>,
        minStepMeters: Double
    ): List<BreadcrumbPointEntity> {
        if (segment.size <= 2) return segment
        val kept = mutableListOf<BreadcrumbPointEntity>()
        var lastKept = segment.first()
        kept.add(lastKept)

        for (i in 1 until segment.size - 1) {
            val candidate = segment[i]
            val distM = OfflineGpsEngine.distanceMeters(
                lastKept.latitude,
                lastKept.longitude,
                candidate.latitude,
                candidate.longitude
            )
            val bearingDelta = abs(((candidate.bearingDeg - lastKept.bearingDeg + 540f) % 360f) - 180f)
            val timeDelta = candidate.timestampMs - lastKept.timestampMs
            val keepPoint = distM >= minStepMeters ||
                (bearingDelta >= 18f && distM >= 7.0) ||
                timeDelta >= 180_000L
            if (keepPoint) {
                kept.add(candidate)
                lastKept = candidate
            }
        }

        val last = segment.last()
        val tailDist = OfflineGpsEngine.distanceMeters(
            lastKept.latitude,
            lastKept.longitude,
            last.latitude,
            last.longitude
        )
        if (tailDist >= 2.0 || kept.size == 1) {
            kept.add(last)
        }
        return kept
    }

    private fun simplifyDouglasPeucker(
        points: List<BreadcrumbPointEntity>,
        epsilonDeg: Double
    ): List<BreadcrumbPointEntity> {
        if (points.size <= 2) return points
        val keepFlags = BooleanArray(points.size)
        keepFlags[0] = true
        keepFlags[points.size - 1] = true

        val stack = ArrayDeque<Pair<Int, Int>>()
        stack.addLast(0 to (points.size - 1))

        while (stack.isNotEmpty()) {
            val range = stack.removeLast()
            val startIdx = range.first
            val endIdx = range.second
            if (endIdx - startIdx > 1) {
                var maxDist = 0.0
                var maxIdx = startIdx
                val a = points[startIdx]
                val b = points[endIdx]
                for (i in (startIdx + 1) until endIdx) {
                    val d = perpendicularDistanceDeg(points[i], a, b)
                    if (d > maxDist) {
                        maxDist = d
                        maxIdx = i
                    }
                }
                if (maxDist > epsilonDeg) {
                    keepFlags[maxIdx] = true
                    stack.addLast(startIdx to maxIdx)
                    stack.addLast(maxIdx to endIdx)
                }
            }
        }

        val result = mutableListOf<BreadcrumbPointEntity>()
        for (i in points.indices) {
            if (keepFlags[i]) {
                result.add(points[i])
            }
        }
        return result
    }

    private fun perpendicularDistanceDeg(
        p: BreadcrumbPointEntity,
        a: BreadcrumbPointEntity,
        b: BreadcrumbPointEntity
    ): Double {
        val dx = b.longitude - a.longitude
        val dy = b.latitude - a.latitude
        if (dx == 0.0 && dy == 0.0) {
            return hypot(p.longitude - a.longitude, p.latitude - a.latitude)
        }
        val num = abs(dy * p.longitude - dx * p.latitude + b.longitude * a.latitude - b.latitude * a.longitude)
        val den = hypot(dx, dy)
        return num / den
    }
}
