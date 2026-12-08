package com.bahar.navigation.ui.screens

import android.content.ComponentCallbacks2
import android.content.res.Configuration
import android.util.Log
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.bahar.navigation.data.OfflineMarineWeatherCache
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
import com.bahar.navigation.maps.LocalMapStyles
import com.bahar.navigation.maps.MapLibreNetworkConfig
import com.bahar.navigation.nearby.SharedMarinePacket
import com.bahar.navigation.ui.components.BaharIcons
import com.bahar.navigation.ui.components.MarineInfoBar
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.annotations.MarkerOptions
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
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
    FISHING("أماكن الصيد"),
    DANGER("المناطق الخطرة"),
    SIGNAL("نقاط الاتصال"),
    TRACKS("مساراتي")
}

sealed class SelectedMapPoint {
    data class SavedWaypoint(val waypoint: WaypointEntity) : SelectedMapPoint()
    data class RemoteOrSeedZone(val zone: MarineZoneEntity) : SelectedMapPoint()
}

private enum class MapLoadPhase {
    LOADING,
    READY,
    NETWORK_ERROR
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapLibreScreen(
    currentFix: MarineLocationFix?,
    initialAnchorLat: Double,
    initialAnchorLon: Double,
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
    isRecordingVoice: Boolean,
    hasHomePort: Boolean,
    batteryPercent: Int,
    weatherCache: OfflineMarineWeatherCache,
    isSyncingWeather: Boolean,
    showForecastDialog: Boolean,
    onOpenForecastDialog: () -> Unit,
    onDismissForecastDialog: () -> Unit,
    onRefreshWeather: () -> Unit,
    onSaveMyLocation: () -> Unit,
    onReturnToPortOrSetPort: () -> Unit,
    onOpenSosAction: () -> Unit,
    playingVoiceWaypointId: Long?,
    onPlayOrStopVoice: (WaypointEntity) -> Unit,
    onNavigateToWaypoint: (WaypointEntity) -> Unit,
    onShareWaypoint: (WaypointEntity) -> Unit,
    onNavigateToSos: (SharedMarinePacket) -> Unit,
    onDismissSos: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current

    var dismissedAlertId by remember { mutableStateOf<String?>(null) }
    var appliedStyleSignature by remember { mutableStateOf<String?>(null) }
    var markerRenderSignature by remember { mutableStateOf<String?>(null) }
    var followBoatCamera by remember { mutableStateOf(true) }
    var hasCenteredOnRealGps by remember { mutableStateOf(false) }
    var selectedPoint by remember { mutableStateOf<SelectedMapPoint?>(null) }
    var mapInstance by remember { mutableStateOf<MapLibreMap?>(null) }

    var styleAttemptNonce by remember { mutableIntStateOf(0) }
    var styleLoaded by remember { mutableStateOf(false) }
    var mapLoadPhase by remember { mutableStateOf(MapLoadPhase.LOADING) }
    var mapErrorDetail by remember { mutableStateOf<String?>(null) }

    val validActiveChartFile = remember(
        activeChartFile?.absolutePath,
        activeChartFile?.length(),
        activeChartFile?.lastModified()
    ) {
        activeChartFile?.takeIf { LocalMapStyles.isValidLocalChartFile(it) }
    }

    val safeAnchorLat = if (initialAnchorLat == 0.0 && initialAnchorLon == 0.0) {
        OfflineGpsEngine.DEFAULT_HODEIDAH_LAT
    } else {
        initialAnchorLat
    }
    val safeAnchorLon = if (initialAnchorLat == 0.0 && initialAnchorLon == 0.0) {
        OfflineGpsEngine.DEFAULT_HODEIDAH_LON
    } else {
        initialAnchorLon
    }

    val mapView = remember {
        MapLibreNetworkConfig.ensureConfigured(context)
        MapView(context).apply {
            onCreate(null)
        }
    }

    // Bind MapView strictly to Android Lifecycle (onStart, onResume, onPause, onStop, onDestroy, onLowMemory)
    DisposableEffect(lifecycleOwner, mapView) {
        var isStarted = false
        var isResumed = false
        var isDestroyed = false

        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (isDestroyed) return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_START -> {
                    if (!isStarted) {
                        isStarted = true
                        runCatching { mapView.onStart() }
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (!isStarted) {
                        isStarted = true
                        runCatching { mapView.onStart() }
                    }
                    if (!isResumed) {
                        isResumed = true
                        runCatching { mapView.onResume() }
                    }
                }
                Lifecycle.Event.ON_PAUSE -> {
                    if (isResumed) {
                        isResumed = false
                        runCatching { mapView.onPause() }
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    if (isResumed) {
                        isResumed = false
                        runCatching { mapView.onPause() }
                    }
                    if (isStarted) {
                        isStarted = false
                        runCatching { mapView.onStop() }
                    }
                }
                Lifecycle.Event.ON_DESTROY -> {
                    if (isResumed) {
                        isResumed = false
                        runCatching { mapView.onPause() }
                    }
                    if (isStarted) {
                        isStarted = false
                        runCatching { mapView.onStop() }
                    }
                    isDestroyed = true
                    runCatching { mapView.onDestroy() }
                }
                else -> Unit
            }
        }

        val memoryCallbacks = object : ComponentCallbacks2 {
            override fun onConfigurationChanged(newConfig: Configuration) = Unit
            override fun onLowMemory() {
                if (!isDestroyed) {
                    runCatching { mapView.onLowMemory() }
                }
            }
            override fun onTrimMemory(level: Int) {
                if (!isDestroyed && level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
                    runCatching { mapView.onLowMemory() }
                }
            }
        }

        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        context.applicationContext.registerComponentCallbacks(memoryCallbacks)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            runCatching { context.applicationContext.unregisterComponentCallbacks(memoryCallbacks) }
            if (!isDestroyed) {
                if (isResumed) {
                    isResumed = false
                    runCatching { mapView.onPause() }
                }
                if (isStarted) {
                    isStarted = false
                    runCatching { mapView.onStop() }
                }
                isDestroyed = true
                runCatching { mapView.onDestroy() }
            }
        }
    }

    // Register MapLibre error & style completion listeners once
    DisposableEffect(mapView) {
        val failListener = MapView.OnDidFailLoadingMapListener { errorMsg ->
            Log.e(TAG, "MapLibre didFailLoadingMap: $errorMsg")
            mapErrorDetail = errorMsg
            mapLoadPhase = MapLoadPhase.NETWORK_ERROR
        }

        val styleListener = MapView.OnDidFinishLoadingStyleListener {
            Log.d(TAG, "MapLibre didFinishLoadingStyle (local OSM+OpenSeaMap or local chart)")
            mapErrorDetail = null
            styleLoaded = true
            mapLoadPhase = MapLoadPhase.READY
        }

        mapView.addOnDidFailLoadingMapListener(failListener)
        mapView.addOnDidFinishLoadingStyleListener(styleListener)

        onDispose {
            runCatching { mapView.removeOnDidFailLoadingMapListener(failListener) }
            runCatching { mapView.removeOnDidFinishLoadingStyleListener(styleListener) }
        }
    }

    // Trigger OfflineManager 35km cache ONLY after local OSM+OpenSeaMap style loaded AND genuine GPS fix exists
    LaunchedEffect(styleLoaded, currentFix?.latitude, currentFix?.longitude, isNightAmoled, validActiveChartFile?.absolutePath) {
        val fix = currentFix ?: return@LaunchedEffect
        if (!styleLoaded || validActiveChartFile != null) return@LaunchedEffect
        if (fix.latitude == 0.0 && fix.longitude == 0.0) return@LaunchedEffect
        autoCacheManager.ensureCoastalRegionCached(fix.latitude, fix.longitude, isNightAmoled)
    }

    val styleSignature = remember(
        validActiveChartFile?.absolutePath,
        validActiveChartFile?.length(),
        validActiveChartFile?.lastModified(),
        isNightAmoled,
        styleAttemptNonce
    ) {
        val mode = if (isNightAmoled) "night" else "day"
        if (validActiveChartFile != null) {
            "chart:${validActiveChartFile.absolutePath}:${validActiveChartFile.length()}:${validActiveChartFile.lastModified()}:$mode:$styleAttemptNonce"
        } else {
            "openfreemap_liberty:$mode:$styleAttemptNonce"
        }
    }

    fun buildTargetStyleBuilder(): Style.Builder {
        return if (validActiveChartFile != null) {
            val json = LocalMapStyles.buildLocalChartStyleJson(validActiveChartFile, isNightAmoled)
            Style.Builder().fromJson(json)
        } else {
            Style.Builder().fromUri(AutoOfflineCoastalCacheManager.OPENFREEMAP_LIBERTY_STYLE_URL)
        }
    }

    fun applyStyleNow(map: MapLibreMap) {
        appliedStyleSignature = styleSignature
        styleLoaded = false
        mapLoadPhase = MapLoadPhase.LOADING
        map.setStyle(buildTargetStyleBuilder()) { style ->
            styleLoaded = true
            mapLoadPhase = MapLoadPhase.READY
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
    }

    // Apply style changes cleanly outside AndroidView update loop
    LaunchedEffect(mapInstance, styleSignature) {
        val map = mapInstance ?: return@LaunchedEffect
        if (appliedStyleSignature != styleSignature) {
            applyStyleNow(map)
        }
    }

    // Update GeoJSON layers, markers, and smooth camera tracking whenever marine data or GPS changes
    LaunchedEffect(
        mapInstance,
        activeFilter,
        currentFix,
        boatHeadingDeg,
        waypoints,
        marineZones,
        trackPoints,
        styleLoaded
    ) {
        val map = mapInstance ?: return@LaunchedEffect
        val style = map.style ?: return@LaunchedEffect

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

        val fix = currentFix
        if (fix != null && (fix.latitude != 0.0 || fix.longitude != 0.0)) {
            if (!hasCenteredOnRealGps) {
                hasCenteredOnRealGps = true
                followBoatCamera = true
                map.animateCamera(
                    CameraUpdateFactory.newLatLngZoom(
                        LatLng(fix.latitude, fix.longitude),
                        COASTAL_DEFAULT_ZOOM
                    ),
                    850
                )
            } else if (followBoatCamera) {
                val targetZoom = maxOf(map.cameraPosition.zoom, COASTAL_DEFAULT_ZOOM)
                map.animateCamera(
                    CameraUpdateFactory.newLatLngZoom(
                        LatLng(fix.latitude, fix.longitude),
                        targetZoom
                    ),
                    650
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

                        // Immediately anchor camera to last saved GPS, imported chart center, or Hodeidah coast, never (0.0, 0.0)
                        val validFix = currentFix?.takeIf { it.latitude != 0.0 || it.longitude != 0.0 }
                        val chartCenter = validActiveChartFile?.let { LocalMapStyles.getChartCenter(it) }
                        val startLat = validFix?.latitude ?: chartCenter?.first ?: safeAnchorLat
                        val startLon = validFix?.longitude ?: chartCenter?.second ?: safeAnchorLon
                        val startZoom = if (validFix == null && chartCenter != null) chartCenter.third else COASTAL_DEFAULT_ZOOM
                        map.moveCamera(
                            CameraUpdateFactory.newLatLngZoom(
                                LatLng(startLat, startLon),
                                startZoom
                            )
                        )
                        if (validFix != null) {
                            hasCenteredOnRealGps = true
                        }
                        applyStyleNow(map)
                    }
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Top Overlay: Flexible Semi-Transparent Info Bar + Honest Map/Offline Status + Alerts
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .animateContentSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MarineInfoBar(
                currentFix = currentFix,
                batteryPercent = batteryPercent,
                weatherCache = weatherCache,
                isSyncingWeather = isSyncingWeather,
                showForecastDialog = showForecastDialog,
                onOpenForecastDialog = onOpenForecastDialog,
                onDismissForecastDialog = onDismissForecastDialog,
                onRefreshWeather = onRefreshWeather
            )

            // Honest network/style/offline status row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val statusBannerText: String? = when {
                    mapLoadPhase == MapLoadPhase.NETWORK_ERROR ->
                        "تعذر تحميل الخريطة: ${mapErrorDetail ?: "تحقق من الشبكة"}"
                    validActiveChartFile != null ->
                        "الخريطة محفوظة ✓ (ملف محلي)"
                    autoCacheState.stage == AutoCacheStage.READY ->
                        "الخريطة محفوظة ✓"
                    autoCacheState.stage == AutoCacheStage.CACHING || autoCacheState.stage == AutoCacheStage.ERROR ->
                        autoCacheState.statusLabelAr.takeIf { it.isNotBlank() }
                    else -> null
                }

                if (!statusBannerText.isNullOrBlank()) {
                    val isErrorStatus = mapLoadPhase == MapLoadPhase.NETWORK_ERROR ||
                        (validActiveChartFile == null && autoCacheState.stage == AutoCacheStage.ERROR)
                    val isReadyStatus = validActiveChartFile != null ||
                        autoCacheState.stage == AutoCacheStage.READY

                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                        shape = RoundedCornerShape(12.dp),
                        tonalElevation = 2.dp,
                        shadowElevation = 2.dp,
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = statusBannerText,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = when {
                                    isErrorStatus -> MaterialTheme.colorScheme.error
                                    isReadyStatus -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 2,
                                modifier = Modifier.weight(1f, fill = false)
                            )

                            if (isErrorStatus) {
                                TextButton(
                                    onClick = {
                                        if (autoCacheState.stage == AutoCacheStage.ERROR && mapLoadPhase != MapLoadPhase.NETWORK_ERROR) {
                                            autoCacheManager.retryLastDownload()
                                        } else {
                                            mapErrorDetail = null
                                            styleAttemptNonce += 1
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.defaultMinSize(minHeight = 28.dp)
                                ) {
                                    Text(
                                        text = "إعادة المحاولة",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Box(modifier = Modifier)
                }

                if (isRecordingTrack) {
                    Surface(
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.94f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = "● تسجيل المسار نشط",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onError,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            if (activeHazardAlert != null && activeHazardAlert.hazardId != dismissedAlertId) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.error, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    ) {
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
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 40.dp)
                    ) {
                        Text("تأكيد", maxLines = 1)
                    }
                }
            }

            if (incomingSosAlert != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.error, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    ) {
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
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { onNavigateToSos(incomingSosAlert) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.onError,
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.defaultMinSize(minHeight = 40.dp)
                        ) {
                            Text("توجه فوراً", fontWeight = FontWeight.Bold, maxLines = 1)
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

        // Recenter on Boat FAB (Bottom-Start corner)
        SmallFloatingActionButton(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                followBoatCamera = true
                val fix = currentFix
                val targetLat = fix?.takeIf { it.latitude != 0.0 || it.longitude != 0.0 }?.latitude ?: safeAnchorLat
                val targetLon = fix?.takeIf { it.latitude != 0.0 || it.longitude != 0.0 }?.longitude ?: safeAnchorLon
                mapInstance?.animateCamera(
                    CameraUpdateFactory.newLatLngZoom(
                        LatLng(targetLat, targetLon),
                        COASTAL_DEFAULT_ZOOM
                    ),
                    650
                )
            },
            containerColor = if (followBoatCamera) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surface
            },
            contentColor = if (followBoatCamera) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 16.dp, bottom = 18.dp)
        ) {
            Icon(
                imageVector = BaharIcons.MyLocationTarget,
                contentDescription = "تحديد موقع القارب"
            )
        }

        // Google-Maps-style Floating Action Cluster (Bottom-End corner): SOS + Return to Port + Save My Location
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 18.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SmallFloatingActionButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onOpenSosAction()
                },
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError,
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp)
            ) {
                Text(
                    text = "SOS",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            SmallFloatingActionButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onReturnToPortOrSetPort()
                },
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Home,
                    contentDescription = if (hasHomePort) "العودة للميناء" else "تثبيت الميناء"
                )
            }

            ExtendedFloatingActionButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onSaveMyLocation()
                },
                icon = {
                    Icon(
                        imageVector = BaharIcons.AddLocation,
                        contentDescription = null
                    )
                },
                text = {
                    Text(
                        text = if (isRecordingVoice) "حفظ الموقع بصوت" else "حفظ موقعي",
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 6.dp)
            )
        }

        // Standard Material 3 ModalBottomSheet with DragHandle & Smooth Swipe-to-Dismiss
        selectedPoint?.let { selection ->
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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

            ModalBottomSheet(
                onDismissRequest = { selectedPoint = null },
                sheetState = sheetState,
                dragHandle = { BottomSheetDefaults.DragHandle() }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "$categoryAr · المسافة: $distanceLabel" +
                            (bearingDeg?.let { " · الاتجاه ${it.roundToInt()}°" } ?: ""),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = seasonOrDetails,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                selectedPoint = null
                                onNavigateToWaypoint(asWaypoint)
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1.3f)
                                .defaultMinSize(minHeight = 48.dp)
                        ) {
                            Icon(
                                imageVector = BaharIcons.CompassExplore,
                                contentDescription = null,
                                modifier = Modifier.padding(end = 6.dp)
                            )
                            Text(
                                text = "توجيه بالبوصلة",
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                textAlign = TextAlign.Center
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedPoint = null
                                onShareWaypoint(asWaypoint)
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(0.9f)
                                .defaultMinSize(minHeight = 48.dp)
                        ) {
                            Icon(
                                imageVector = BaharIcons.SharePoint,
                                contentDescription = null,
                                modifier = Modifier.padding(end = 4.dp)
                            )
                            Text("مشاركة", maxLines = 1)
                        }
                    }

                    if (rawWaypoint != null && !rawWaypoint.voiceNotePath.isNullOrBlank()) {
                        OutlinedButton(
                            onClick = { onPlayOrStopVoice(rawWaypoint) },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 46.dp)
                        ) {
                            Text(
                                text = if (playingVoiceWaypointId == rawWaypoint.id) {
                                    "إيقاف الملاحظة الصوتية"
                                } else {
                                    "تشغيل الملاحظة الصوتية"
                                },
                                maxLines = 2
                            )
                        }
                    }
                }
            }
        }
    }
}

private const val TAG = "BaharMapScreen"
private const val COASTAL_DEFAULT_ZOOM = 11.0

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

    val boatFeatures = if (currentFix != null && (currentFix.latitude != 0.0 || currentFix.longitude != 0.0)) {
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
