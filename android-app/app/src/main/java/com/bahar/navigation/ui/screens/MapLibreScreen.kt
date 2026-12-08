package com.bahar.navigation.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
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
import com.bahar.navigation.location.OfflineGpsEngine
import com.bahar.navigation.maps.AutoCacheStage
import com.bahar.navigation.maps.AutoCacheUiState
import com.bahar.navigation.maps.AutoOfflineCoastalCacheManager
import com.bahar.navigation.maps.MapLibreNetworkConfig
import com.bahar.navigation.nearby.SharedMarinePacket
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.annotations.MarkerOptions
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.RasterLayer
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.android.style.sources.RasterSource
import org.maplibre.android.style.sources.TileSet
import java.io.File
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class MarineMapFilter(val labelAr: String) {
    ALL("الكل"),
    FISHING("أماكن الصيد"),
    DANGER("المناطق الخطرة"),
    SIGNAL("نقاط الاتصال"),
    TRACKS("مساراتي")
}

sealed class SelectedMapPoint {
    data class SavedWaypoint(val waypoint: WaypointEntity) : SelectedMapPoint()
    data class RemoteOrSeedZone(val zone: MarineZoneEntity) : SelectedMapPoint()
}

@Composable
fun MapLibreScreen(
    currentFix: MarineLocationFix?,
    boatHeadingDeg: Float,
    waypoints: List<WaypointEntity>,
    marineZones: List<MarineZoneEntity>,
    trackPoints: List<TrackPointEntity>,
    activeFilter: MarineMapFilter,
    isNightAmoled: Boolean,
    activeChartFile: File?,
    autoCacheManager: AutoOfflineCoastalCacheManager,
    autoCacheState: AutoCacheUiState,
    activeHazardAlert: HazardProximityAlert?,
    incomingSosAlert: SharedMarinePacket?,
    isRecordingTrack: Boolean,
    playingVoiceWaypointId: Long?,
    onPlayOrStopVoice: (WaypointEntity) -> Unit,
    onNavigateToWaypoint: (WaypointEntity) -> Unit,
    onShareWaypoint: (WaypointEntity) -> Unit,
    onNavigateToSos: (SharedMarinePacket) -> Unit,
    onDismissSos: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var dismissedAlertId by remember { mutableStateOf<String?>(null) }
    var appliedStyleSignature by remember { mutableStateOf<String?>(null) }
    var markerRenderSignature by remember { mutableStateOf<String?>(null) }
    var followBoatCamera by remember { mutableStateOf(true) }
    var hasCenteredOnRealGps by remember { mutableStateOf(false) }
    var selectedPoint by remember { mutableStateOf<SelectedMapPoint?>(null) }
    var mapInstance by remember { mutableStateOf<MapLibreMap?>(null) }

    val mapView = remember {
        MapLibreNetworkConfig.ensureConfigured()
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

    // Trigger genuine 40km OfflineManager download once real GPS coordinates are known (or coast default after check)
    LaunchedEffect(currentFix?.latitude, currentFix?.longitude, isNightAmoled) {
        val fix = currentFix ?: return@LaunchedEffect
        autoCacheManager.ensureCoastalRegionCached(fix.latitude, fix.longitude, isNightAmoled)
    }

    val styleSignature = remember(activeChartFile?.absolutePath, isNightAmoled) {
        val mode = if (isNightAmoled) "night" else "day"
        if (activeChartFile != null && activeChartFile.exists()) {
            "chart:${activeChartFile.absolutePath}:$mode"
        } else {
            "openfreemap:$mode"
        }
    }

    fun buildTargetStyleBuilder(): Style.Builder {
        return if (activeChartFile != null && activeChartFile.exists()) {
            Style.Builder().fromJson(resolveOfflineChartStyle(activeChartFile, isNightAmoled))
        } else {
            Style.Builder().fromUri(autoCacheManager.styleUrlForTheme(isNightAmoled))
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = {
                mapView.apply {
                    getMapAsync { map ->
                        mapInstance = map
                        map.addOnCameraMoveStartedListener { reason ->
                            if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) {
                                followBoatCamera = false
                            }
                        }
                        val initialLat = currentFix?.latitude ?: DEFAULT_COAST_LAT
                        val initialLon = currentFix?.longitude ?: DEFAULT_COAST_LON
                        map.moveCamera(
                            CameraUpdateFactory.newLatLngZoom(
                                LatLng(initialLat, initialLon),
                                COASTAL_DEFAULT_ZOOM
                            )
                        )
                        if (currentFix != null) {
                            hasCenteredOnRealGps = true
                        }
                        appliedStyleSignature = styleSignature
                        map.setStyle(buildTargetStyleBuilder()) { style ->
                            enhanceMarineStyleLayers(
                                style = style,
                                useLiveSeamarks = activeChartFile == null
                            )
                            ensureMarineOverlayLayers(style)
                        }
                    }
                }
            },
            update = { view ->
                view.getMapAsync { map ->
                    mapInstance = map
                    if (appliedStyleSignature != styleSignature) {
                        appliedStyleSignature = styleSignature
                        map.setStyle(buildTargetStyleBuilder()) { style ->
                            enhanceMarineStyleLayers(
                                style = style,
                                useLiveSeamarks = activeChartFile == null
                            )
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

                    if (currentFix != null) {
                        if (!hasCenteredOnRealGps) {
                            hasCenteredOnRealGps = true
                            followBoatCamera = true
                            map.animateCamera(
                                CameraUpdateFactory.newLatLngZoom(
                                    LatLng(currentFix.latitude, currentFix.longitude),
                                    COASTAL_DEFAULT_ZOOM
                                )
                            )
                        } else if (followBoatCamera) {
                            val targetZoom = maxOf(map.cameraPosition.zoom, COASTAL_DEFAULT_ZOOM)
                            map.animateCamera(
                                CameraUpdateFactory.newLatLngZoom(
                                    LatLng(currentFix.latitude, currentFix.longitude),
                                    targetZoom
                                )
                            )
                        }
                    }

                    val filteredWaypoints = filterWaypointsForMap(waypoints, activeFilter)
                    val filteredZones = filterZonesForMap(marineZones, activeFilter)
                    val nextMarkerSig = "${activeFilter.name}:${filteredWaypoints.size}:${filteredWaypoints.hashCode()}:${filteredZones.size}:${filteredZones.hashCode()}"
                    if (markerRenderSignature != nextMarkerSig) {
                        markerRenderSignature = nextMarkerSig
                        map.clear()
                        for (wp in filteredWaypoints) {
                            map.addMarker(
                                MarkerOptions()
                                    .position(LatLng(wp.latitude, wp.longitude))
                                    .title(wp.name)
                            )
                        }
                        for (zone in filteredZones) {
                            val tag = if (zone.type == MarineZoneType.DANGER_REEF) "تحذير" else "صيد"
                            map.addMarker(
                                MarkerOptions()
                                    .position(LatLng(zone.latitude, zone.longitude))
                                    .title("$tag: ${zone.name}")
                            )
                        }
                    }

                    map.setOnMarkerClickListener { marker ->
                        val lat = marker.position.latitude
                        val lon = marker.position.longitude
                        val matchedWp = filteredWaypoints.firstOrNull {
                            OfflineGpsEngine.distanceMeters(it.latitude, it.longitude, lat, lon) < 12.0
                        }
                        if (matchedWp != null) {
                            selectedPoint = SelectedMapPoint.SavedWaypoint(matchedWp)
                            return@setOnMarkerClickListener true
                        }
                        val matchedZone = filteredZones.firstOrNull {
                            OfflineGpsEngine.distanceMeters(it.latitude, it.longitude, lat, lon) < 12.0
                        }
                        if (matchedZone != null) {
                            selectedPoint = SelectedMapPoint.RemoteOrSeedZone(matchedZone)
                            return@setOnMarkerClickListener true
                        }
                        false
                    }
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Subtle Top Non-Blocking Status Banners (Real Auto-Cache Status, Active Track Pill, <200m Hazard, SOS Alert)
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (autoCacheState.statusLabelAr.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
                        shape = RoundedCornerShape(8.dp),
                        tonalElevation = 2.dp
                    ) {
                        Text(
                            text = autoCacheState.statusLabelAr,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = when (autoCacheState.stage) {
                                AutoCacheStage.READY -> MaterialTheme.colorScheme.primary
                                AutoCacheStage.ERROR -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                } else {
                    Box(modifier = Modifier)
                }

                if (isRecordingTrack) {
                    Surface(
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.92f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "● تسجيل المسار نشط",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onError,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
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

            if (incomingSosAlert != null) {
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
                            text = "نداء استغاثة (SOS) من ${incomingSosAlert.senderBoat}",
                            color = MaterialTheme.colorScheme.onError,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${"%.4f".format(incomingSosAlert.latitude)}, ${"%.4f".format(incomingSosAlert.longitude)}",
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onError,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Button(
                            onClick = { onNavigateToSos(incomingSosAlert) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.onError,
                                contentColor = MaterialTheme.colorScheme.error
                            )
                        ) {
                            Text("توجه فوراً", fontWeight = FontWeight.Bold)
                        }
                        IconButton(onClick = onDismissSos) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "إغلاق",
                                tint = MaterialTheme.colorScheme.onError
                            )
                        }
                    }
                }
            }
        }

        // Recenter on Boat Floating Button (Bottom Start)
        SmallFloatingActionButton(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                followBoatCamera = true
                val fix = currentFix
                if (fix != null) {
                    mapInstance?.animateCamera(
                        CameraUpdateFactory.newLatLngZoom(
                            LatLng(fix.latitude, fix.longitude),
                            COASTAL_DEFAULT_ZOOM
                        )
                    )
                }
            },
            containerColor = if (followBoatCamera) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.surface
            },
            contentColor = if (followBoatCamera) {
                MaterialTheme.colorScheme.onPrimary
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 14.dp, bottom = if (selectedPoint != null) 210.dp else 18.dp)
        ) {
            Icon(
                imageVector = Icons.Default.MyLocation,
                contentDescription = "تحديد موقع القارب"
            )
        }

        // Bottom Point Details Card (when tapping any fishing spot / marine zone / marker)
        AnimatedVisibility(
            visible = selectedPoint != null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(10.dp)
        ) {
            selectedPoint?.let { selection ->
                val title: String
                val categoryAr: String
                val seasonOrDetails: String
                val targetLat: Double
                val targetLon: Double
                val asWaypoint: WaypointEntity
                val rawWaypoint: WaypointEntity?

                when (selection) {
                    is SelectedMapPoint.SavedWaypoint -> {
                        val wp = selection.waypoint
                        title = wp.name
                        categoryAr = wp.category.labelAr
                        seasonOrDetails = wp.notes.ifBlank { "نقطة محفوظة على جهازك أوفلاين" }
                        targetLat = wp.latitude
                        targetLon = wp.longitude
                        asWaypoint = wp
                        rawWaypoint = wp
                    }
                    is SelectedMapPoint.RemoteOrSeedZone -> {
                        val z = selection.zone
                        title = z.name
                        categoryAr = z.type.labelAr
                        seasonOrDetails = buildString {
                            if (z.seasonLabel.isNotBlank()) append("الموسم: ${z.seasonLabel}")
                            if (z.description.isNotBlank()) {
                                if (isNotEmpty()) append(" · ")
                                append(z.description)
                            }
                            if (isEmpty()) append("نقطة بحرية مدمجة للعمل أوفلاين")
                        }
                        targetLat = z.latitude
                        targetLon = z.longitude
                        asWaypoint = WaypointEntity(
                            name = z.name,
                            latitude = z.latitude,
                            longitude = z.longitude,
                            category = if (z.type == MarineZoneType.DANGER_REEF) {
                                WaypointCategory.HAZARD_REEF
                            } else {
                                WaypointCategory.FISHING_SPOT
                            },
                            notes = seasonOrDetails
                        )
                        rawWaypoint = null
                    }
                }

                val distanceMeters = currentFix?.let {
                    OfflineGpsEngine.distanceMeters(it.latitude, it.longitude, targetLat, targetLon)
                }
                val bearingDeg = currentFix?.let {
                    OfflineGpsEngine.bearingDegrees(it.latitude, it.longitude, targetLat, targetLon)
                }
                val distanceLabel = when {
                    distanceMeters == null -> "بانتظار GPS"
                    distanceMeters < 1000.0 -> "${distanceMeters.roundToInt()} م"
                    else -> "${"%.2f".format(distanceMeters / 1852.0)} ميل بحري"
                }

                Card(
                    shape = RoundedCornerShape(16.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "$categoryAr · المسافة: $distanceLabel" +
                                        (bearingDeg?.let { " · اتجاه ${it.roundToInt()}°" } ?: ""),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            IconButton(onClick = { selectedPoint = null }) {
                                Icon(Icons.Default.Close, contentDescription = "إغلاق البطاقة")
                            }
                        }

                        Text(
                            text = seasonOrDetails,
                            style = MaterialTheme.typography.bodySmall
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    selectedPoint = null
                                    onNavigateToWaypoint(asWaypoint)
                                },
                                modifier = Modifier
                                    .weight(1.35f)
                                    .height(48.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Explore,
                                    contentDescription = null,
                                    modifier = Modifier.padding(end = 6.dp)
                                )
                                Text("توجيه بالبوصلة", fontWeight = FontWeight.Bold)
                            }

                            OutlinedButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onShareWaypoint(asWaypoint)
                                },
                                modifier = Modifier
                                    .weight(0.9f)
                                    .height(48.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Share,
                                    contentDescription = null,
                                    modifier = Modifier.padding(end = 4.dp)
                                )
                                Text("مشاركة")
                            }
                        }

                        if (rawWaypoint != null && !rawWaypoint.voiceNotePath.isNullOrBlank()) {
                            OutlinedButton(
                                onClick = { onPlayOrStopVoice(rawWaypoint) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    if (playingVoiceWaypointId == rawWaypoint.id) {
                                        "إيقاف الملاحظة الصوتية"
                                    } else {
                                        "تشغيل الملاحظة الصوتية"
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val DEFAULT_COAST_LAT = 27.01
private const val DEFAULT_COAST_LON = 49.66
private const val COASTAL_DEFAULT_ZOOM = 11.5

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

private fun enhanceMarineStyleLayers(
    style: Style,
    useLiveSeamarks: Boolean
) {
    // Prioritize Arabic labels (["coalesce", ["get", "name:ar"], ["get", "name"]]) across all map symbol layers
    val arabicFirstExpression = Expression.coalesce(
        Expression.get("name:ar"),
        Expression.get("name")
    )
    for (layer in style.layers) {
        if (layer is SymbolLayer && !layer.id.startsWith("bahar_") && !layer.textField.isNull) {
            layer.setProperties(PropertyFactory.textField(arabicFirstExpression))
        }
    }

    // Add OpenSeaMap marine seamarks overlay (buoys, lighthouses, harbor markers)
    if (useLiveSeamarks && style.getSource("openseamap_seamarks") == null) {
        runCatching {
            val seamarkTileSet = TileSet(
                "2.2.0",
                "https://tiles.openseamap.org/seamark/{z}/{x}/{y}.png"
            )
            style.addSource(RasterSource("openseamap_seamarks", seamarkTileSet, 256))
            style.addLayer(
                RasterLayer("openseamap_layer", "openseamap_seamarks").withProperties(
                    PropertyFactory.rasterOpacity(0.95f)
                )
            )
        }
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
                PropertyFactory.fillColor("#0284C7"),
                PropertyFactory.fillOpacity(0.22f)
            )
        )
        style.addLayer(
            LineLayer("bahar_hotspot_stroke", "bahar_hotspot_src").withProperties(
                PropertyFactory.lineColor("#059669"),
                PropertyFactory.lineWidth(2.4f)
            )
        )
    }

    if (style.getSource("bahar_tracks_src") == null) {
        style.addSource(GeoJsonSource("bahar_tracks_src", emptyFeatureCollection()))
        style.addLayer(
            LineLayer("bahar_tracks_line", "bahar_tracks_src").withProperties(
                PropertyFactory.lineColor("#0EA5E9"),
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
                PropertyFactory.lineWidth(4.2f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND)
            )
        )
        style.addLayer(
            CircleLayer("bahar_boat_dot", "bahar_boat_src").withProperties(
                PropertyFactory.circleColor("#F59E0B"),
                PropertyFactory.circleRadius(8.5f),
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
    for (z in visibleZones) {
        if (z.type == MarineZoneType.DANGER_REEF) {
            dangerFeatures.add(circlePolygonFeature(z.latitude, z.longitude, z.radiusMeters))
        }
    }
    for (wp in visibleWaypoints) {
        if (wp.category == WaypointCategory.HAZARD_REEF) {
            dangerFeatures.add(circlePolygonFeature(wp.latitude, wp.longitude, 180.0))
        }
    }
    (style.getSource("bahar_danger_src") as? GeoJsonSource)
        ?.setGeoJson(wrapFeatures(dangerFeatures))

    val hotspotFeatures = mutableListOf<JSONObject>()
    for (z in visibleZones) {
        if (z.type == MarineZoneType.FISHING_HOTSPOT) {
            hotspotFeatures.add(circlePolygonFeature(z.latitude, z.longitude, z.radiusMeters))
        }
    }
    for (wp in visibleWaypoints) {
        if (wp.category == WaypointCategory.FISHING_SPOT) {
            hotspotFeatures.add(circlePolygonFeature(wp.latitude, wp.longitude, 150.0))
        }
    }
    (style.getSource("bahar_hotspot_src") as? GeoJsonSource)
        ?.setGeoJson(wrapFeatures(hotspotFeatures))

    val showTracks = filter == MarineMapFilter.ALL || filter == MarineMapFilter.TRACKS
    val trackFeatures = if (showTracks && trackPoints.size >= 2) {
        val grouped = trackPoints.groupBy { it.trackId }
        val result = mutableListOf<JSONObject>()
        for (pts in grouped.values) {
            if (pts.size < 2) continue
            val coords = JSONArray()
            for (p in pts) {
                coords.put(JSONArray().put(p.longitude).put(p.latitude))
            }
            result.add(
                JSONObject().apply {
                    put("type", "Feature")
                    put("geometry", JSONObject().apply {
                        put("type", "LineString")
                        put("coordinates", coords)
                    })
                }
            )
        }
        result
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
    for (feature in features) {
        arr.put(feature)
    }
    return JSONObject().apply {
        put("type", "FeatureCollection")
        put("features", arr)
    }.toString()
}

private fun emptyFeatureCollection(): String = """{"type":"FeatureCollection","features":[]}"""

private fun resolveOfflineChartStyle(chartFile: File?, isNightAmoled: Boolean): String {
    val bgColor = if (isNightAmoled) "#041224" else "#0C4A6E"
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
                { "id": "bg", "type": "background", "paint": { "background-color": "$bgColor" } },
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
                { "id": "bg", "type": "background", "paint": { "background-color": "$bgColor" } }
              ]
            }
        """.trimIndent()
        else -> """
            {
              "version": 8,
              "name": "BaharOfflineFallbackSeaCanvas",
              "sources": {},
              "layers": [
                { "id": "deep_sea", "type": "background", "paint": { "background-color": "$bgColor" } }
              ]
            }
        """.trimIndent()
    }
}
