package com.bahar.navigation.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.bahar.navigation.data.local.MarineZoneEntity
import com.bahar.navigation.data.local.MarineZoneType
import com.bahar.navigation.data.local.TrackPointEntity
import com.bahar.navigation.data.local.WaypointCategory
import com.bahar.navigation.data.local.WaypointEntity
import com.bahar.navigation.location.HazardProximityAlert
import com.bahar.navigation.location.MarineLocationFix
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.annotations.MarkerOptions
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import java.io.File
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class MarineMapFilter(val labelAr: String) {
    ALL("الكل"),
    FISHING("مناطق الصيد"),
    DANGER("المناطق الخطرة"),
    SIGNAL("نقاط الاتصال"),
    TRACKS("مساراتي")
}

@Composable
fun MapLibreScreen(
    currentFix: MarineLocationFix?,
    boatHeadingDeg: Float,
    waypoints: List<WaypointEntity>,
    marineZones: List<MarineZoneEntity>,
    trackPoints: List<TrackPointEntity>,
    activeChartFile: File?,
    activeHazardAlert: HazardProximityAlert?,
    homePortWaypoint: WaypointEntity?,
    isRecordingTrack: Boolean,
    isRecordingVoice: Boolean,
    isPro: Boolean,
    onQuickSaveWithOptionalVoice: () -> Unit,
    onToggleVoiceRecording: () -> Unit,
    onQuickSaveCategory: (WaypointCategory) -> Unit,
    onReturnToPort: () -> Unit,
    onToggleTrackRecording: () -> Unit,
    onSwitchToBatterySaverCompass: () -> Unit,
    onNavigateToTarget: (WaypointEntity) -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var activeFilter by remember { mutableStateOf(MarineMapFilter.ALL) }
    var dismissedAlertId by remember { mutableStateOf<String?>(null) }
    var appliedStyleSignature by remember { mutableStateOf<String?>(null) }

    val mapView = remember {
        MapLibre.getInstance(context)
        MapView(context).apply {
            onCreate(null)
        }
    }

    DisposableEffect(mapView) {
        mapView.onStart()
        mapView.onResume()
        onDispose {
            mapView.onPause()
            mapView.onStop()
            mapView.onDestroy()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = {
                mapView.apply {
                    getMapAsync { map ->
                        val chartSig = activeChartFile?.absolutePath ?: "default_sea"
                        appliedStyleSignature = chartSig
                        map.setStyle(Style.Builder().fromJson(resolveOfflineChartStyle(activeChartFile))) { style ->
                            ensureMarineOverlayLayers(style)
                        }
                    }
                }
            },
            update = { view ->
                view.getMapAsync { map ->
                    val chartSig = activeChartFile?.absolutePath ?: "default_sea"
                    if (appliedStyleSignature != chartSig) {
                        appliedStyleSignature = chartSig
                        map.setStyle(Style.Builder().fromJson(resolveOfflineChartStyle(activeChartFile))) { style ->
                            ensureMarineOverlayLayers(style)
                            updateMarineGeoJsonSources(
                                style = style,
                                filter = activeFilter,
                                currentFix = currentFix,
                                boatHeadingDeg = boatHeadingDeg,
                                waypoints = waypoints,
                                marineZones = marineZones,
                                trackPoints = trackPoints
                            )
                        }
                        return@getMapAsync
                    }

                    val style = map.style ?: return@getMapAsync
                    ensureMarineOverlayLayers(style)
                    updateMarineGeoJsonSources(
                        style = style,
                        filter = activeFilter,
                        currentFix = currentFix,
                        boatHeadingDeg = boatHeadingDeg,
                        waypoints = waypoints,
                        marineZones = marineZones,
                        trackPoints = trackPoints
                    )

                    currentFix?.let { fix ->
                        map.animateCamera(
                            CameraUpdateFactory.newLatLngZoom(
                                LatLng(fix.latitude, fix.longitude),
                                13.0
                            )
                        )
                    }

                    map.clear()
                    val filteredWaypoints = filterWaypointsForMap(waypoints, activeFilter)
                    filteredWaypoints.forEach { wp ->
                        map.addMarker(
                            MarkerOptions()
                                .position(LatLng(wp.latitude, wp.longitude))
                                .title("${wp.name} (${wp.category.labelAr})")
                        )
                    }
                    val filteredZones = filterZonesForMap(marineZones, activeFilter)
                    filteredZones.forEach { zone ->
                        val tag = if (zone.type == MarineZoneType.DANGER_REEF) "تحذير" else "صيد"
                        map.addMarker(
                            MarkerOptions()
                                .position(LatLng(zone.latitude, zone.longitude))
                                .title("$tag: ${zone.name}")
                        )
                    }

                    map.setOnInfoWindowClickListener { marker ->
                        val wp = filteredWaypoints.firstOrNull {
                            it.latitude == marker.position.latitude &&
                                it.longitude == marker.position.longitude
                        }
                        if (wp != null) {
                            onNavigateToTarget(wp)
                        }
                        true
                    }
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Top Floating Controls: Quick Map Filters + Map/Compass Toggle + <200m Danger Alert
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                        shape = RoundedCornerShape(12.dp)
                    )
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MarineMapFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = activeFilter == filter,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            activeFilter = filter
                        },
                        label = { Text(filter.labelAr, fontWeight = FontWeight.SemiBold) }
                    )
                }

                OutlinedButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSwitchToBatterySaverCompass()
                    },
                    modifier = Modifier.height(34.dp)
                ) {
                    Text("وضع البوصلة الموفّر", fontWeight = FontWeight.Bold)
                }
            }

            if (activeHazardAlert != null && activeHazardAlert.hazardId != dismissedAlertId) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.error, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "تحذير اقتراب من منطقة خطرة (${activeHazardAlert.distanceMeters.roundToInt()} م)",
                            color = MaterialTheme.colorScheme.onError,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${activeHazardAlert.hazardName}: ${activeHazardAlert.description}",
                            color = MaterialTheme.colorScheme.onError,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    OutlinedButton(
                        onClick = { dismissedAlertId = activeHazardAlert.hazardId },
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.onError
                        )
                    ) {
                        Text("تأكيد")
                    }
                }
            }
        }

        // Bottom Boat-Ready Marine Action Deck (One-Tap Save, Voice Note, Return to Port, Quick Categories)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Primary Row: One-Tap Quick Save + Voice Note + Return to Port
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onQuickSaveWithOptionalVoice()
                    },
                    modifier = Modifier
                        .weight(1.35f)
                        .height(62.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        text = if (isRecordingVoice) "حفظ مع الصوت" else "حفظ سريع للموقع",
                        fontWeight = FontWeight.Bold
                    )
                }

                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onToggleVoiceRecording()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isRecordingVoice) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        contentColor = if (isRecordingVoice) {
                            MaterialTheme.colorScheme.onError
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    ),
                    modifier = Modifier
                        .weight(0.95f)
                        .height(62.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        text = if (isRecordingVoice) "إيقاف الصوت" else "ملاحظة صوتية",
                        fontWeight = FontWeight.Bold
                    )
                }

                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onReturnToPort()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary
                    ),
                    modifier = Modifier
                        .weight(1.05f)
                        .height(62.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        text = if (homePortWaypoint != null) "العودة للميناء" else "تثبيت الميناء",
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Secondary Row: Quick typed markers & Background Track toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onQuickSaveCategory(WaypointCategory.SIGNAL_COVERAGE)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("نقطة اتصال", fontWeight = FontWeight.SemiBold)
                }

                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onQuickSaveCategory(WaypointCategory.HAZARD_REEF)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("تحديد خطر", fontWeight = FontWeight.SemiBold)
                }

                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onToggleTrackRecording()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isRecordingTrack) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    ),
                    modifier = Modifier
                        .weight(1.25f)
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = if (isRecordingTrack) "إيقاف المسار" else if (isPro) "تسجيل مسار" else "مسار (Pro)",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

private fun filterWaypointsForMap(
    waypoints: List<WaypointEntity>,
    filter: MarineMapFilter
): List<WaypointEntity> {
    return when (filter) {
        MarineMapFilter.ALL -> waypoints
        MarineMapFilter.FISHING -> waypoints.filter { it.category == WaypointCategory.FISHING_SPOT }
        MarineMapFilter.DANGER -> waypoints.filter { it.category == WaypointCategory.HAZARD_REEF }
        MarineMapFilter.SIGNAL -> waypoints.filter { it.category == WaypointCategory.SIGNAL_COVERAGE }
        MarineMapFilter.TRACKS -> emptyList()
    }
}

private fun filterZonesForMap(
    zones: List<MarineZoneEntity>,
    filter: MarineMapFilter
): List<MarineZoneEntity> {
    return when (filter) {
        MarineMapFilter.ALL -> zones
        MarineMapFilter.FISHING -> zones.filter { it.type == MarineZoneType.FISHING_HOTSPOT }
        MarineMapFilter.DANGER -> zones.filter { it.type == MarineZoneType.DANGER_REEF }
        MarineMapFilter.SIGNAL, MarineMapFilter.TRACKS -> emptyList()
    }
}

private fun ensureMarineOverlayLayers(style: Style) {
    if (style.getSource("bahar_danger_src") == null) {
        style.addSource(GeoJsonSource("bahar_danger_src", emptyFeatureCollection()))
        style.addLayer(
            FillLayer("bahar_danger_fill", "bahar_danger_src").withProperties(
                PropertyFactory.fillColor("#EA580C"),
                PropertyFactory.fillOpacity(0.28f)
            )
        )
        style.addLayer(
            LineLayer("bahar_danger_stroke", "bahar_danger_src").withProperties(
                PropertyFactory.lineColor("#DC2626"),
                PropertyFactory.lineWidth(2.6f)
            )
        )
    }

    if (style.getSource("bahar_hotspot_src") == null) {
        style.addSource(GeoJsonSource("bahar_hotspot_src", emptyFeatureCollection()))
        style.addLayer(
            FillLayer("bahar_hotspot_fill", "bahar_hotspot_src").withProperties(
                PropertyFactory.fillColor("#0EA5E9"),
                PropertyFactory.fillOpacity(0.22f)
            )
        )
        style.addLayer(
            LineLayer("bahar_hotspot_stroke", "bahar_hotspot_src").withProperties(
                PropertyFactory.lineColor("#10B981"),
                PropertyFactory.lineWidth(2.2f)
            )
        )
    }

    if (style.getSource("bahar_tracks_src") == null) {
        style.addSource(GeoJsonSource("bahar_tracks_src", emptyFeatureCollection()))
        style.addLayer(
            LineLayer("bahar_tracks_line", "bahar_tracks_src").withProperties(
                PropertyFactory.lineColor("#38BDF8"),
                PropertyFactory.lineWidth(3.5f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }

    if (style.getSource("bahar_boat_src") == null) {
        style.addSource(GeoJsonSource("bahar_boat_src", emptyFeatureCollection()))
        style.addLayer(
            LineLayer("bahar_boat_heading_line", "bahar_boat_src").withProperties(
                PropertyFactory.lineColor("#FACC15"),
                PropertyFactory.lineWidth(4.0f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND)
            )
        )
        style.addLayer(
            CircleLayer("bahar_boat_dot", "bahar_boat_src").withProperties(
                PropertyFactory.circleColor("#F59E0B"),
                PropertyFactory.circleRadius(8.0f),
                PropertyFactory.circleStrokeColor("#FFFFFF"),
                PropertyFactory.circleStrokeWidth(2.5f)
            )
        )
    }
}

private fun updateMarineGeoJsonSources(
    style: Style,
    filter: MarineMapFilter,
    currentFix: MarineLocationFix?,
    boatHeadingDeg: Float,
    waypoints: List<WaypointEntity>,
    marineZones: List<MarineZoneEntity>,
    trackPoints: List<TrackPointEntity>
) {
    val visibleZones = filterZonesForMap(marineZones, filter)
    val visibleWaypoints = filterWaypointsForMap(waypoints, filter)

    val dangerFeatures = mutableListOf<JSONObject>()
    visibleZones.filter { it.type == MarineZoneType.DANGER_REEF }.forEach { z ->
        dangerFeatures.add(circlePolygonFeature(z.latitude, z.longitude, z.radiusMeters))
    }
    visibleWaypoints.filter { it.category == WaypointCategory.HAZARD_REEF }.forEach { wp ->
        dangerFeatures.add(circlePolygonFeature(wp.latitude, wp.longitude, 180.0))
    }
    (style.getSource("bahar_danger_src") as? GeoJsonSource)
        ?.setGeoJson(wrapFeatures(dangerFeatures))

    val hotspotFeatures = mutableListOf<JSONObject>()
    visibleZones.filter { it.type == MarineZoneType.FISHING_HOTSPOT }.forEach { z ->
        hotspotFeatures.add(circlePolygonFeature(z.latitude, z.longitude, z.radiusMeters))
    }
    visibleWaypoints.filter { it.category == WaypointCategory.FISHING_SPOT }.forEach { wp ->
        hotspotFeatures.add(circlePolygonFeature(wp.latitude, wp.longitude, 150.0))
    }
    (style.getSource("bahar_hotspot_src") as? GeoJsonSource)
        ?.setGeoJson(wrapFeatures(hotspotFeatures))

    val showTracks = filter == MarineMapFilter.ALL || filter == MarineMapFilter.TRACKS
    val trackFeatures = if (showTracks && trackPoints.size >= 2) {
        val grouped = trackPoints.groupBy { it.trackId }
        grouped.values.filter { it.size >= 2 }.map { pts ->
            val coords = JSONArray()
            pts.forEach { p ->
                coords.put(JSONArray().put(p.longitude).put(p.latitude))
            }
            JSONObject().apply {
                put("type", "Feature")
                put("geometry", JSONObject().apply {
                    put("type", "LineString")
                    put("coordinates", coords)
                })
            }
        }
    } else {
        emptyList()
    }
    (style.getSource("bahar_tracks_src") as? GeoJsonSource)
        ?.setGeoJson(wrapFeatures(trackFeatures))

    val boatFeatures = if (currentFix != null) {
        val rad = Math.toRadians(boatHeadingDeg.toDouble())
        val dLat = (180.0 / 111_320.0) * cos(rad)
        val dLon = (180.0 / (111_320.0 * cos(Math.toRadians(currentFix.latitude)).coerceAtLeast(0.2))) * sin(rad)
        listOf(
            JSONObject().apply {
                put("type", "Feature")
                put("geometry", JSONObject().apply {
                    put("type", "Point")
                    put("coordinates", JSONArray().put(currentFix.longitude).put(currentFix.latitude))
                })
            },
            JSONObject().apply {
                put("type", "Feature")
                put("geometry", JSONObject().apply {
                    put("type", "LineString")
                    put("coordinates", JSONArray()
                        .put(JSONArray().put(currentFix.longitude).put(currentFix.latitude))
                        .put(JSONArray().put(currentFix.longitude + dLon).put(currentFix.latitude + dLat))
                    )
                })
            }
        )
    } else {
        emptyList()
    }
    (style.getSource("bahar_boat_src") as? GeoJsonSource)
        ?.setGeoJson(wrapFeatures(boatFeatures))
}

private fun circlePolygonFeature(lat: Double, lon: Double, radiusMeters: Double): JSONObject {
    val ring = JSONArray()
    val steps = 28
    val latScale = 1.0 / 111_320.0
    val lonScale = 1.0 / (111_320.0 * cos(Math.toRadians(lat)).coerceAtLeast(0.2))
    for (i in 0..steps) {
        val angle = 2.0 * Math.PI * (i % steps) / steps
        val pLat = lat + radiusMeters * sin(angle) * latScale
        val pLon = lon + radiusMeters * cos(angle) * lonScale
        ring.put(JSONArray().put(pLon).put(pLat))
    }
    return JSONObject().apply {
        put("type", "Feature")
        put("geometry", JSONObject().apply {
            put("type", "Polygon")
            put("coordinates", JSONArray().put(ring))
        })
    }
}

private fun wrapFeatures(features: List<JSONObject>): String {
    val arr = JSONArray()
    features.forEach { arr.put(it) }
    return JSONObject().apply {
        put("type", "FeatureCollection")
        put("features", arr)
    }.toString()
}

private fun emptyFeatureCollection(): String = """{"type":"FeatureCollection","features":[]}"""

private fun resolveOfflineChartStyle(chartFile: File?): String {
    return when {
        chartFile != null && chartFile.exists() && chartFile.name.endsWith(".mbtiles") -> """
            {
              "version": 8,
              "name": "BaharOfflineMBTiles",
              "sources": {
                "offline_sea": {
                  "type": "raster",
                  "url": "mbtiles://${chartFile.absolutePath}",
                  "tileSize": 256
                }
              },
              "layers": [
                { "id": "bg", "type": "background", "paint": { "background-color": "#071E3D" } },
                { "id": "sea_tiles", "type": "raster", "source": "offline_sea" }
              ]
            }
        """.trimIndent()
        chartFile != null && chartFile.exists() && chartFile.name.endsWith(".pmtiles") -> """
            {
              "version": 8,
              "name": "BaharOfflinePMTiles",
              "sources": {
                "offline_pmtiles": {
                  "type": "vector",
                  "url": "pmtiles://${chartFile.absolutePath}"
                }
              },
              "layers": [
                { "id": "bg", "type": "background", "paint": { "background-color": "#071E3D" } }
              ]
            }
        """.trimIndent()
        else -> """
            {
              "version": 8,
              "name": "BaharOfflineFallbackSeaCanvas",
              "sources": {},
              "layers": [
                { "id": "deep_sea", "type": "background", "paint": { "background-color": "#071E3D" } }
              ]
            }
        """.trimIndent()
    }
}
