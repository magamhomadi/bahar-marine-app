package com.bahar.navigation.maps

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bahar.navigation.data.local.MarineZoneEntity
import com.bahar.navigation.data.local.MarineZoneType
import com.bahar.navigation.data.local.WaypointCategory
import com.bahar.navigation.data.local.WaypointEntity
import com.bahar.navigation.location.CoordinateFormat
import com.bahar.navigation.location.CoordinateUtils
import com.bahar.navigation.location.MarineNavigationMath
import com.bahar.navigation.location.OfflineGpsEngine
import com.bahar.navigation.ui.components.BaharIcons
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import java.util.Locale
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt

data class CrosshairSnapTarget(
    val label: String,
    val latitude: Double,
    val longitude: Double,
    val matchedWaypoint: WaypointEntity? = null,
    val isSnappedToSaved: Boolean = false
) {
    fun toRouteWaypoint(indexHint: Int): WaypointEntity {
        if (matchedWaypoint != null) return matchedWaypoint
        return WaypointEntity(
            id = -(System.currentTimeMillis() + indexHint),
            name = label.ifBlank { "نقطة مسار #$indexHint" },
            latitude = latitude,
            longitude = longitude,
            category = WaypointCategory.FISHING_SPOT,
            notes = "نقطة محددة بأداة رسم المسار"
        )
    }
}

data class RouteLegPlan(
    val legNumber: Int,
    val fromLabel: String,
    val toLabel: String,
    val distanceMeters: Double,
    val distanceNm: Double,
    val distanceKm: Double,
    val bearingDeg: Float
)

data class RouteHazardHit(
    val name: String,
    val isShoal: Boolean,
    val minDistanceMeters: Double
)

data class CrosshairRouteSummary(
    val legs: List<RouteLegPlan>,
    val totalDistanceMeters: Double,
    val totalDistanceNm: Double,
    val totalDistanceKm: Double,
    val etaTextAr: String,
    val etaSpeedLabelAr: String,
    val hazardWarnings: List<RouteHazardHit>
)

object CrosshairRouteHelper {
    private const val COMMITTED_LINE_SRC = "bahar_crosshair_line_src"
    private const val COMMITTED_LINE_LAYER = "bahar_crosshair_line_layer"
    private const val PREVIEW_LINE_SRC = "bahar_crosshair_preview_src"
    private const val PREVIEW_LINE_LAYER = "bahar_crosshair_preview_layer"
    private const val POINTS_SRC = "bahar_crosshair_pts_src"
    private const val POINTS_LAYER = "bahar_crosshair_pts_layer"
    private const val EMPTY_FC = """{"type":"FeatureCollection","features":[]}"""
    private const val DEFAULT_CRUISE_SPEED_KNOTS = 15.0

    fun resolveSnapTarget(
        center: LatLng,
        zoom: Double,
        waypoints: List<WaypointEntity>,
        marineZones: List<MarineZoneEntity>
    ): CrosshairSnapTarget {
        val safeZoom = zoom.coerceIn(2.0, 20.0)
        val metersPerPx = (156543.03392 * cos(Math.toRadians(center.latitude)).coerceAtLeast(0.1)) /
            2.0.pow(safeZoom)
        val snapRadiusMeters = (metersPerPx * 36.0).coerceIn(35.0, 3500.0)

        var bestWp: WaypointEntity? = null
        var bestWpDist = Double.MAX_VALUE
        for (wp in waypoints) {
            val d = OfflineGpsEngine.distanceMeters(center.latitude, center.longitude, wp.latitude, wp.longitude)
            if (d <= snapRadiusMeters && d < bestWpDist) {
                bestWpDist = d
                bestWp = wp
            }
        }
        if (bestWp != null) {
            return CrosshairSnapTarget(
                label = bestWp.name,
                latitude = bestWp.latitude,
                longitude = bestWp.longitude,
                matchedWaypoint = bestWp,
                isSnappedToSaved = true
            )
        }

        var bestZone: MarineZoneEntity? = null
        var bestZoneDist = Double.MAX_VALUE
        for (z in marineZones) {
            val d = OfflineGpsEngine.distanceMeters(center.latitude, center.longitude, z.latitude, z.longitude)
            if (d <= snapRadiusMeters && d < bestZoneDist) {
                bestZoneDist = d
                bestZone = z
            }
        }
        if (bestZone != null) {
            val cat = when (bestZone.type) {
                MarineZoneType.SHALLOW_SHOAL -> WaypointCategory.SHALLOW_SHOAL
                MarineZoneType.DANGER_REEF -> WaypointCategory.HAZARD_REEF
                MarineZoneType.FISHING_HOTSPOT -> WaypointCategory.FISHING_SPOT
            }
            return CrosshairSnapTarget(
                label = bestZone.name,
                latitude = bestZone.latitude,
                longitude = bestZone.longitude,
                matchedWaypoint = WaypointEntity(
                    id = -(bestZone.id.hashCode().toLong().let { if (it == 0L) 1L else kotlin.math.abs(it) }),
                    name = bestZone.name,
                    latitude = bestZone.latitude,
                    longitude = bestZone.longitude,
                    category = cat,
                    notes = bestZone.description
                ),
                isSnappedToSaved = true
            )
        }

        return CrosshairSnapTarget(
            label = "نقطة بحرية",
            latitude = center.latitude,
            longitude = center.longitude,
            matchedWaypoint = null,
            isSnappedToSaved = false
        )
    }

    fun evaluateRoutePlan(
        boatLat: Double?,
        boatLon: Double?,
        speedKnots: Double,
        committedPoints: List<WaypointEntity>,
        previewTarget: CrosshairSnapTarget?,
        waypoints: List<WaypointEntity>,
        marineZones: List<MarineZoneEntity>
    ): CrosshairRouteSummary {
        val nodePoints = mutableListOf<Triple<String, Double, Double>>()
        val hasValidBoat = boatLat != null && boatLon != null && (boatLat != 0.0 || boatLon != 0.0)
        if (hasValidBoat && boatLat != null && boatLon != null) {
            nodePoints.add(Triple("القارب", boatLat, boatLon))
        }
        for (wp in committedPoints) {
            nodePoints.add(Triple(wp.name, wp.latitude, wp.longitude))
        }
        if (previewTarget != null) {
            val last = nodePoints.lastOrNull()
            val tooCloseToLast = last != null && OfflineGpsEngine.distanceMeters(
                last.second,
                last.third,
                previewTarget.latitude,
                previewTarget.longitude
            ) < 20.0
            if (!tooCloseToLast) {
                val previewLabel = if (previewTarget.isSnappedToSaved) previewTarget.label else "المؤشر"
                nodePoints.add(Triple(previewLabel, previewTarget.latitude, previewTarget.longitude))
            }
        }

        val legs = mutableListOf<RouteLegPlan>()
        var totalMeters = 0.0
        for (i in 0 until nodePoints.size - 1) {
            val a = nodePoints[i]
            val b = nodePoints[i + 1]
            val distM = OfflineGpsEngine.distanceMeters(a.second, a.third, b.second, b.third)
            val brg = OfflineGpsEngine.bearingDegrees(a.second, a.third, b.second, b.third)
            totalMeters += distM
            legs.add(
                RouteLegPlan(
                    legNumber = i + 1,
                    fromLabel = a.first,
                    toLabel = b.first,
                    distanceMeters = distM,
                    distanceNm = distM / MarineNavigationMath.METERS_PER_NAUTICAL_MILE,
                    distanceKm = distM / 1000.0,
                    bearingDeg = brg
                )
            )
        }

        val totalNm = totalMeters / MarineNavigationMath.METERS_PER_NAUTICAL_MILE
        val totalKm = totalMeters / 1000.0

        val usingLiveSpeed = speedKnots >= 1.0
        val effectiveSpeed = if (usingLiveSpeed) speedKnots else DEFAULT_CRUISE_SPEED_KNOTS
        val etaText = if (totalMeters < 20.0) {
            "—"
        } else {
            MarineNavigationMath.formatEtaArabic(totalNm, effectiveSpeed)
        }
        val etaSpeedLabel = if (usingLiveSpeed) {
            "بسرعة القارب (${"%.1f".format(Locale.US, speedKnots)} عقدة)"
        } else {
            "تقديري (${DEFAULT_CRUISE_SPEED_KNOTS.toInt()} عقدة)"
        }

        val hazards = detectSegmentHazards(
            nodePoints = nodePoints,
            waypoints = waypoints,
            marineZones = marineZones
        )

        return CrosshairRouteSummary(
            legs = legs,
            totalDistanceMeters = totalMeters,
            totalDistanceNm = totalNm,
            totalDistanceKm = totalKm,
            etaTextAr = etaText,
            etaSpeedLabelAr = etaSpeedLabel,
            hazardWarnings = hazards
        )
    }

    private fun detectSegmentHazards(
        nodePoints: List<Triple<String, Double, Double>>,
        waypoints: List<WaypointEntity>,
        marineZones: List<MarineZoneEntity>
    ): List<RouteHazardHit> {
        if (nodePoints.size < 2) return emptyList()
        val hitsByName = LinkedHashMap<String, RouteHazardHit>()

        for (i in 0 until nodePoints.size - 1) {
            val a = nodePoints[i]
            val b = nodePoints[i + 1]

            for (zone in marineZones) {
                if (zone.type != MarineZoneType.DANGER_REEF && zone.type != MarineZoneType.SHALLOW_SHOAL) continue
                val d = MarineNavigationMath.crossTrackDistanceMeters(
                    boatLat = zone.latitude,
                    boatLon = zone.longitude,
                    startLat = a.second,
                    startLon = a.third,
                    endLat = b.second,
                    endLon = b.third
                )
                val threshold = maxOf(zone.radiusMeters, 150.0)
                if (d <= threshold) {
                    val prev = hitsByName[zone.name]
                    if (prev == null || d < prev.minDistanceMeters) {
                        hitsByName[zone.name] = RouteHazardHit(
                            name = zone.name,
                            isShoal = zone.type == MarineZoneType.SHALLOW_SHOAL,
                            minDistanceMeters = d
                        )
                    }
                }
            }

            for (wp in waypoints) {
                if (wp.category != WaypointCategory.HAZARD_REEF && wp.category != WaypointCategory.SHALLOW_SHOAL) continue
                val d = MarineNavigationMath.crossTrackDistanceMeters(
                    boatLat = wp.latitude,
                    boatLon = wp.longitude,
                    startLat = a.second,
                    startLon = a.third,
                    endLat = b.second,
                    endLon = b.third
                )
                if (d <= 200.0) {
                    val prev = hitsByName[wp.name]
                    if (prev == null || d < prev.minDistanceMeters) {
                        hitsByName[wp.name] = RouteHazardHit(
                            name = wp.name,
                            isShoal = wp.category == WaypointCategory.SHALLOW_SHOAL,
                            minDistanceMeters = d
                        )
                    }
                }
            }
        }
        return hitsByName.values.toList()
    }

    fun ensureLayers(style: Style) {
        if (style.getSource(COMMITTED_LINE_SRC) == null) {
            style.addSource(GeoJsonSource(COMMITTED_LINE_SRC, EMPTY_FC))
            style.addLayer(
                LineLayer(COMMITTED_LINE_LAYER, COMMITTED_LINE_SRC).withProperties(
                    PropertyFactory.lineColor("#06B6D4"),
                    PropertyFactory.lineWidth(4.8f),
                    PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                    PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
                )
            )
        }
        if (style.getSource(PREVIEW_LINE_SRC) == null) {
            style.addSource(GeoJsonSource(PREVIEW_LINE_SRC, EMPTY_FC))
            style.addLayer(
                LineLayer(PREVIEW_LINE_LAYER, PREVIEW_LINE_SRC).withProperties(
                    PropertyFactory.lineColor("#FACC15"),
                    PropertyFactory.lineWidth(3.6f),
                    PropertyFactory.lineDasharray(arrayOf(2.0f, 1.4f)),
                    PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                    PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
                )
            )
        }
        if (style.getSource(POINTS_SRC) == null) {
            style.addSource(GeoJsonSource(POINTS_SRC, EMPTY_FC))
            style.addLayer(
                CircleLayer(POINTS_LAYER, POINTS_SRC).withProperties(
                    PropertyFactory.circleColor("#F59E0B"),
                    PropertyFactory.circleRadius(7.5f),
                    PropertyFactory.circleStrokeColor("#FFFFFF"),
                    PropertyFactory.circleStrokeWidth(2.4f)
                )
            )
        }
    }

    fun updateOverlay(
        style: Style,
        isActive: Boolean,
        committedPoints: List<WaypointEntity>,
        previewTarget: CrosshairSnapTarget?,
        boatLat: Double?,
        boatLon: Double?,
        hasHazardWarning: Boolean
    ) {
        if (!isActive) {
            (style.getSource(COMMITTED_LINE_SRC) as? GeoJsonSource)?.setGeoJson(EMPTY_FC)
            (style.getSource(PREVIEW_LINE_SRC) as? GeoJsonSource)?.setGeoJson(EMPTY_FC)
            (style.getSource(POINTS_SRC) as? GeoJsonSource)?.setGeoJson(EMPTY_FC)
            return
        }

        val committedLineColor = if (hasHazardWarning) "#EF4444" else "#06B6D4"
        (style.getLayer(COMMITTED_LINE_LAYER) as? LineLayer)?.setProperties(
            PropertyFactory.lineColor(committedLineColor)
        )

        val hasBoat = boatLat != null && boatLon != null && (boatLat != 0.0 || boatLon != 0.0)
        val committedCoords = JSONArray()
        if (hasBoat && boatLat != null && boatLon != null && committedPoints.isNotEmpty()) {
            committedCoords.put(JSONArray().put(boatLon).put(boatLat))
        }
        for (wp in committedPoints) {
            committedCoords.put(JSONArray().put(wp.longitude).put(wp.latitude))
        }

        val committedFc = if (committedCoords.length() >= 2) {
            wrapLineFeature(committedCoords)
        } else {
            EMPTY_FC
        }
        (style.getSource(COMMITTED_LINE_SRC) as? GeoJsonSource)?.setGeoJson(committedFc)

        val previewCoords = JSONArray()
        val anchorLat = committedPoints.lastOrNull()?.latitude ?: boatLat?.takeIf { hasBoat }
        val anchorLon = committedPoints.lastOrNull()?.longitude ?: boatLon?.takeIf { hasBoat }
        if (anchorLat != null && anchorLon != null && previewTarget != null) {
            previewCoords.put(JSONArray().put(anchorLon).put(anchorLat))
            previewCoords.put(JSONArray().put(previewTarget.longitude).put(previewTarget.latitude))
        }
        val previewFc = if (previewCoords.length() >= 2) {
            wrapLineFeature(previewCoords)
        } else {
            EMPTY_FC
        }
        (style.getSource(PREVIEW_LINE_SRC) as? GeoJsonSource)?.setGeoJson(previewFc)

        val ptFeatures = JSONArray()
        for (wp in committedPoints) {
            ptFeatures.put(
                JSONObject().apply {
                    put("type", "Feature")
                    put("geometry", JSONObject().apply {
                        put("type", "Point")
                        put("coordinates", JSONArray().put(wp.longitude).put(wp.latitude))
                    })
                }
            )
        }
        if (previewTarget != null && previewTarget.isSnappedToSaved) {
            ptFeatures.put(
                JSONObject().apply {
                    put("type", "Feature")
                    put("geometry", JSONObject().apply {
                        put("type", "Point")
                        put("coordinates", JSONArray().put(previewTarget.longitude).put(previewTarget.latitude))
                    })
                }
            )
        }
        val ptsFc = JSONObject().apply {
            put("type", "FeatureCollection")
            put("features", ptFeatures)
        }.toString()
        (style.getSource(POINTS_SRC) as? GeoJsonSource)?.setGeoJson(ptsFc)
    }

    private fun wrapLineFeature(coords: JSONArray): String {
        val features = JSONArray().put(
            JSONObject().apply {
                put("type", "Feature")
                put("geometry", JSONObject().apply {
                    put("type", "LineString")
                    put("coordinates", coords)
                })
            }
        )
        return JSONObject().apply {
            put("type", "FeatureCollection")
            put("features", features)
        }.toString()
    }
}

@Composable
fun CrosshairCenterReticle(
    snapTarget: CrosshairSnapTarget,
    coordinateFormat: CoordinateFormat,
    modifier: Modifier = Modifier
) {
    val accent = if (snapTarget.isSnappedToSaved) Color(0xFF10B981) else Color(0xFFFACC15)
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .background(Color.Black.copy(alpha = 0.22f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .width(26.dp)
                    .height(2.5.dp)
                    .background(accent)
            )
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .height(26.dp)
                    .background(accent)
            )
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .background(Color.White, CircleShape)
            )
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(accent, CircleShape)
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Surface(
            color = Color(0xCC0F172A),
            shape = RoundedCornerShape(10.dp)
        ) {
            Text(
                text = if (snapTarget.isSnappedToSaved) {
                    "⊕ جذب تلقائي: ${snapTarget.label}"
                } else {
                    CoordinateUtils.formatPair(
                        snapTarget.latitude,
                        snapTarget.longitude,
                        coordinateFormat
                    )
                },
                color = if (snapTarget.isSnappedToSaved) Color(0xFF6EE7B7) else Color.White,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                fontFamily = if (snapTarget.isSnappedToSaved) FontFamily.Default else FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
    }
}

@Composable
fun CrosshairRouteBottomCard(
    committedPoints: List<WaypointEntity>,
    snapTarget: CrosshairSnapTarget,
    summary: CrosshairRouteSummary,
    isCompactLandscape: Boolean,
    onAddPoint: () -> Unit,
    onStartTripAndCalculate: () -> Unit,
    onUndoPoint: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(18.dp),
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = if (isCompactLandscape) 8.dp else 10.dp),
            verticalArrangement = Arrangement.spacedBy(if (isCompactLandscape) 6.dp else 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = BaharIcons.CrosshairRoute,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "رسم المسار (${committedPoints.size} نقطة)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (committedPoints.isNotEmpty()) {
                        OutlinedButton(
                            onClick = onUndoPoint,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.defaultMinSize(minWidth = 1.dp, minHeight = 30.dp)
                        ) {
                            Text(
                                text = "تراجع",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "إغلاق رسم المسار"
                        )
                    }
                }
            }

            // Live Distance, ETA & Per-Leg Bearings
            val distSummaryText = String.format(
                Locale.US,
                "%.2f ميل بحري (%.2f كم)",
                summary.totalDistanceNm,
                summary.totalDistanceKm
            )
            val legBearingsText = if (summary.legs.isEmpty()) {
                "حرّك الخريطة لوضع السهم على الهدف"
            } else {
                summary.legs.joinToString(" · ") { leg ->
                    "م${leg.legNumber}: ${leg.bearingDeg.roundToInt()}° (${String.format(Locale.US, "%.1f", leg.distanceNm)} NM)"
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "الإجمالي: $distSummaryText",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "الوصول: ${summary.etaTextAr}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1
                    )
                }
                Text(
                    text = "$legBearingsText · ${summary.etaSpeedLabelAr}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (isCompactLandscape) 1 else 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Danger / Shoal Crossing Alert
            if (summary.hazardWarnings.isNotEmpty()) {
                val names = summary.hazardWarnings.take(2).joinToString("، ") { hit ->
                    if (hit.isShoal) "عارية: ${hit.name}" else "خطر: ${hit.name}"
                }
                val moreSuffix = if (summary.hazardWarnings.size > 2) " (+${summary.hazardWarnings.size - 2})" else ""
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "⚠️ تحذير: المسار يمر فوق $names$moreSuffix",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            // Primary Action Buttons: إضافة نقطة للمسار + بدء الرحلة والحساب
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onAddPoint,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 42.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "إضافة نقطة للمسار",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }

                Button(
                    onClick = onStartTripAndCalculate,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (summary.hazardWarnings.isNotEmpty()) {
                            Color(0xFFD97706)
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 42.dp)
                ) {
                    Icon(
                        imageVector = BaharIcons.RouteLine,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "بدء الرحلة والحساب",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}
