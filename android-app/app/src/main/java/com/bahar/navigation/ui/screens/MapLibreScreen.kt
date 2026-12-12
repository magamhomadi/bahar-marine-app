package com.bahar.navigation.ui.screens

import android.animation.ValueAnimator
import android.content.ComponentCallbacks2
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.RectF
import android.util.Log
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.bahar.navigation.ai.RecommendedFishingSpot
import com.bahar.navigation.data.MapSnapshotExportRequest
import com.bahar.navigation.data.OfflineMarineWeatherCache
import com.bahar.navigation.data.SnapshotPointLabel
import com.bahar.navigation.data.local.BreadcrumbPointEntity
import com.bahar.navigation.data.local.MarineZoneEntity
import com.bahar.navigation.data.local.MarineZoneType
import com.bahar.navigation.data.local.SignalLevel
import com.bahar.navigation.data.local.SignalSpotEntity
import com.bahar.navigation.data.local.TrackPointEntity
import com.bahar.navigation.data.local.WaypointCategory
import com.bahar.navigation.data.local.WaypointEntity
import com.bahar.navigation.location.ActiveFamilySafetyTrip
import com.bahar.navigation.location.ActiveRouteState
import com.bahar.navigation.location.ActiveTripConfig
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.bahar.navigation.location.BreadcrumbTrackManager
import com.bahar.navigation.location.CoordinateFormat
import com.bahar.navigation.location.CoordinateUtils
import com.bahar.navigation.location.FamilySafetyManager
import com.bahar.navigation.location.HazardProximityAlert
import com.bahar.navigation.location.MarineLocationFix
import com.bahar.navigation.location.MarineNavigationMath
import com.bahar.navigation.location.NavigationBannerAlert
import com.bahar.navigation.location.NavigationMetrics
import com.bahar.navigation.location.OfflineGpsEngine
import com.bahar.navigation.location.RouteAlertSeverity
import com.bahar.navigation.maps.AutoCacheStage
import com.bahar.navigation.maps.AutoCacheUiState
import com.bahar.navigation.maps.AutoOfflineCoastalCacheManager
import com.bahar.navigation.maps.CrosshairCenterReticle
import com.bahar.navigation.maps.CrosshairRouteBottomCard
import com.bahar.navigation.maps.CrosshairRouteHelper
import com.bahar.navigation.maps.CrosshairSnapTarget
import com.bahar.navigation.maps.LocalMapStyles
import com.bahar.navigation.maps.MapLibreNetworkConfig
import com.bahar.navigation.maps.MapRulerHelper
import com.bahar.navigation.maps.MapRulerTopBanner
import com.bahar.navigation.maps.MarineMapLayerMode
import com.bahar.navigation.maps.buildMarineLayerStyleJson
import com.bahar.navigation.nearby.SharedMarinePacket
import com.bahar.navigation.ui.components.BaharIcons
import com.bahar.navigation.ui.components.MarineInfoBar
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.annotations.IconFactory
import org.maplibre.android.annotations.MarkerOptions
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class MarineMapFilter(val labelAr: String) {
    ALL("الكل"),
    FISHING("أماكن الصيد"),
    SHOALS("العواري والمناطق الضحلة"),
    DANGER("المناطق الخطرة"),
    SIGNAL("نقاط تغطية الشبكة"),
    TRACKS("مساراتي")
}

sealed class SelectedMapPoint {
    data class SavedWaypoint(val waypoint: WaypointEntity) : SelectedMapPoint()
    data class RemoteOrSeedZone(val zone: MarineZoneEntity) : SelectedMapPoint()
    data class AiSpot(val spot: RecommendedFishingSpot) : SelectedMapPoint()
    data class SignalSpot(val spot: SignalSpotEntity) : SelectedMapPoint()
}

data class FocusedTripHighlight(
    val requestNonce: Long,
    val title: String,
    val trackId: Long?,
    val latitude: Double,
    val longitude: Double,
    val trackPoints: List<TrackPointEntity>
)

private data class NearestSignalCandidate(
    val title: String,
    val subtitle: String,
    val detail: String,
    val latitude: Double,
    val longitude: Double,
    val distanceMeters: Double,
    val bearingDeg: Float,
    val asWaypoint: WaypointEntity
)

private enum class MapLoadPhase {
    LOADING,
    READY,
    NETWORK_ERROR
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapLibreScreen(
    currentFix: MarineLocationFix?,
    isGpsServiceEnabled: Boolean,
    initialAnchorLat: Double,
    initialAnchorLon: Double,
    boatHeadingDeg: Float,
    waypoints: List<WaypointEntity>,
    marineZones: List<MarineZoneEntity>,
    signalSpots: List<SignalSpotEntity>,
    trackPoints: List<TrackPointEntity>,
    activeFilter: MarineMapFilter,
    showSignalSpots: Boolean = true,
    isNightAmoled: Boolean,
    activeChartFile: File?,
    autoCacheManager: AutoOfflineCoastalCacheManager,
    autoCacheState: AutoCacheUiState,
    activeHazardAlert: HazardProximityAlert?,
    activeRouteState: ActiveRouteState,
    navigationMetrics: NavigationMetrics?,
    navigationBannerAlert: NavigationBannerAlert?,
    recommendedSpots: List<RecommendedFishingSpot>,
    activeTripConfig: ActiveTripConfig,
    activeSafetyTrip: ActiveFamilySafetyTrip,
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
    onStartRouteToWaypoint: (WaypointEntity) -> Unit,
    onAddWaypointToRoute: (WaypointEntity) -> Unit,
    onAdvanceRouteLeg: () -> Unit,
    onClearRoute: () -> Unit,
    onOpenTripSetup: () -> Unit,
    onOpenQuickCatchLog: () -> Unit,
    onOpenSmartAdvisor: () -> Unit,
    onArrivedSafely: () -> Unit,
    onSendPendingSafeReturn: () -> Unit,
    onShareWaypoint: (WaypointEntity) -> Unit,
    onEditWaypoint: (WaypointEntity) -> Unit,
    onDeleteWaypoint: (WaypointEntity) -> Unit,
    onEditMarineZone: (MarineZoneEntity) -> Unit = {},
    onDeleteMarineZone: (MarineZoneEntity) -> Unit = {},
    onDeleteSignalSpot: (SignalSpotEntity) -> Unit = {},
    onSaveAsWaypoint: (WaypointEntity) -> Unit,
    pendingMapSnapshotRequest: MapSnapshotExportRequest?,
    onMapSnapshotCaptured: (Bitmap, List<SnapshotPointLabel>, Int, Int, MapSnapshotExportRequest) -> Unit,
    onMapSnapshotFailed: (String) -> Unit,
    onNavigateToSos: (SharedMarinePacket) -> Unit,
    onDismissSos: () -> Unit,
    coordinateFormat: CoordinateFormat = CoordinateFormat.DECIMAL_DEGREES,
    isRulerActive: Boolean = false,
    onCloseRuler: () -> Unit = {},
    isCrosshairRouteBuilderActive: Boolean = false,
    onCloseCrosshairRouteBuilder: () -> Unit = {},
    onStartBuiltRoute: (List<WaypointEntity>, Boolean) -> Unit = { _, _ -> },
    focusedTripHighlight: FocusedTripHighlight? = null,
    onClearFocusedTrip: () -> Unit = {},
    breadcrumbPoints: List<BreadcrumbPointEntity> = emptyList(),
    connectedBoatsCount: Int = 0,
    onOpenDrawer: () -> Unit = {},
    onOpenCompass: () -> Unit = {},
    onOpenNightCompass: () -> Unit = {},
    onToggleNightAmoled: () -> Unit = {},
    onSelectFilter: (MarineMapFilter) -> Unit = {},
    onToggleSignalSpots: () -> Unit = {},
    onOpenNearbyShare: () -> Unit = {},
    onToggleCrosshairRoute: () -> Unit = {},
    onToggleRuler: () -> Unit = {},
    onToggleTrackRecording: () -> Unit = {},
    onOpenShareExport: () -> Unit = {},
    onToggleOrientation: () -> Unit = {},
    onOpenSaveOptions: () -> Unit = {},
    canDownloadCoastalOfflineMaps: Boolean = true,
    subscriptionExpiryDaysRemaining: Int? = null,
    onRenewSubscription: () -> Unit = {},
    onDismissExpiryReminder: () -> Unit = {},
    needsBatteryOptimizationExemption: Boolean = false,
    onRequestBatteryOptimizationExemption: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    var dismissedAlertId by remember { mutableStateOf<String?>(null) }
    var dismissedNavAlertKey by remember { mutableStateOf<String?>(null) }
    var appliedStyleSignature by remember { mutableStateOf<String?>(null) }
    var markerRenderSignature by remember { mutableStateOf<String?>(null) }
    var followBoatCamera by remember { mutableStateOf(true) }
    var isHeadingUpCamera by remember { mutableStateOf(false) }
    var currentCameraBearing by remember { mutableDoubleStateOf(0.0) }
    var lastAnimatedBearingDeg by remember { mutableFloatStateOf(0f) }
    var lastHeadingAnimTimeMs by remember { mutableLongStateOf(0L) }
    var hasCenteredOnRealGps by remember { mutableStateOf(false) }
    var selectedPoint by remember { mutableStateOf<SelectedMapPoint?>(null) }
    var showNearestSignalDialog by remember { mutableStateOf(false) }
    var showToolsPanel by remember { mutableStateOf(false) }
    var mapInstance by remember { mutableStateOf<MapLibreMap?>(null) }
    var rulerPoints by remember { mutableStateOf<List<LatLng>>(emptyList()) }
    var routeBuilderPoints by remember { mutableStateOf<List<WaypointEntity>>(emptyList()) }
    var crosshairCenter by remember {
        mutableStateOf(
            LatLng(
                initialAnchorLat.takeIf { it != 0.0 || it.isNaN().not() && (it != 0.0 || initialAnchorLon != 0.0) } ?: OfflineGpsEngine.DEFAULT_HODEIDAH_LAT,
                initialAnchorLon.takeIf { initialAnchorLat != 0.0 || initialAnchorLon != 0.0 } ?: OfflineGpsEngine.DEFAULT_HODEIDAH_LON
            )
        )
    }
    var crosshairZoom by remember { mutableDoubleStateOf(COASTAL_DEFAULT_ZOOM) }
    val latestSignalSpots by rememberUpdatedState(signalSpots)
    val latestMarineZones by rememberUpdatedState(marineZones)
    val latestWaypoints by rememberUpdatedState(waypoints)
    val latestRecommendedSpots by rememberUpdatedState(recommendedSpots)
    val latestActiveFilter by rememberUpdatedState(activeFilter)
    val latestShowSignalSpots by rememberUpdatedState(showSignalSpots)
    val latestIsRulerActive by rememberUpdatedState(isRulerActive)
    val latestIsCrosshairActive by rememberUpdatedState(isCrosshairRouteBuilderActive)

    var styleAttemptNonce by remember { mutableIntStateOf(0) }
    var styleLoaded by remember { mutableStateOf(false) }
    var isMapUiResumed by remember { mutableStateOf(true) }
    var mapLoadPhase by remember { mutableStateOf(MapLoadPhase.LOADING) }
    var mapErrorDetail by remember { mutableStateOf<String?>(null) }
    var useVectorLabelsFallback by remember { mutableStateOf(false) }

    val boatMotionState = remember { BoatArrowMotionState() }

    val fishingMarkerIcon = remember(context) {
        IconFactory.getInstance(context).fromBitmap(createFishingIconBitmap())
    }
    val signalMarkerIcon = remember(context) {
        IconFactory.getInstance(context).fromBitmap(createSignalIconBitmap(0xFF16A34A.toInt(), 3))
    }
    val hazardTriangleIcon = remember(context) {
        IconFactory.getInstance(context).fromBitmap(createHazardTriangleBitmap(isShoal = false))
    }
    val shoalTriangleIcon = remember(context) {
        IconFactory.getInstance(context).fromBitmap(createHazardTriangleBitmap(isShoal = true))
    }
    val portMarkerIcon = remember(context) {
        IconFactory.getInstance(context).fromBitmap(createPortAnchorBitmap())
    }

    val validActiveChartFile = remember(
        activeChartFile?.absolutePath,
        activeChartFile?.length(),
        activeChartFile?.lastModified()
    ) {
        activeChartFile?.takeIf { LocalMapStyles.isValidLocalChartFile(it) }
    }

    var selectedLayerMode by remember { mutableStateOf(MarineMapLayerMode.SATELLITE_MARINE) }
    val latestLayerMode by rememberUpdatedState(selectedLayerMode)
    var useLocalChartFile by remember(
        validActiveChartFile?.absolutePath,
        validActiveChartFile?.length(),
        validActiveChartFile?.lastModified()
    ) {
        mutableStateOf(validActiveChartFile != null)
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
                    isMapUiResumed = true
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
                    isMapUiResumed = false
                    boatMotionState.stopAnimator()
                    if (isResumed) {
                        isResumed = false
                        runCatching { mapView.onPause() }
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    isMapUiResumed = false
                    boatMotionState.stopAnimator()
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
                    isMapUiResumed = false
                    boatMotionState.stopAnimator()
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
            isMapUiResumed = false
            boatMotionState.stopAnimator()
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
            val lower = errorMsg.lowercase(Locale.US)
            val isVectorLabelError = lower.contains("openfreemap") ||
                lower.contains("planet") ||
                lower.contains("glyph") ||
                lower.contains("fonts") ||
                lower.contains(".pbf")
            val modeNow = latestLayerMode
            val supportsEsriFallback = modeNow == MarineMapLayerMode.SATELLITE_MARINE ||
                modeNow == MarineMapLayerMode.OCEAN_BATHYMETRY
            if (isVectorLabelError && supportsEsriFallback && !useVectorLabelsFallback) {
                Log.w(TAG, "OpenFreeMap vector labels failed; activating ESRI Reference fallback")
                useVectorLabelsFallback = true
                mapInstance?.style?.getLayer("esri_reference_fallback_layer")
                    ?.setProperties(PropertyFactory.visibility(Property.VISIBLE))
            } else if (!isVectorLabelError) {
                mapErrorDetail = errorMsg
                mapLoadPhase = MapLoadPhase.NETWORK_ERROR
            }
        }

        val styleListener = MapView.OnDidFinishLoadingStyleListener {
            Log.d(TAG, "MapLibre didFinishLoadingStyle")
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

    // Verify OpenFreeMap TileJSON reachability when satellite/ocean labels are active;
    // automatically enable ESRI World_Boundaries_and_Places fallback if unreachable.
    LaunchedEffect(selectedLayerMode, useLocalChartFile, styleAttemptNonce) {
        if (useLocalChartFile && validActiveChartFile != null) return@LaunchedEffect
        if (selectedLayerMode == MarineMapLayerMode.COAST_OSM ||
            selectedLayerMode == MarineMapLayerMode.MAGELLAN_DAYLIGHT
        ) return@LaunchedEffect
        if (useVectorLabelsFallback) return@LaunchedEffect

        val reachable = withContext(Dispatchers.IO) {
            runCatching {
                val conn = (URL("https://tiles.openfreemap.org/planet").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5500
                    readTimeout = 5500
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", MapLibreNetworkConfig.USER_AGENT)
                }
                try {
                    conn.responseCode in 200..299
                } finally {
                    conn.disconnect()
                }
            }.getOrDefault(false)
        }
        if (!reachable) {
            Log.w(TAG, "OpenFreeMap TileJSON unreachable; switching to ESRI Reference fallback layer")
            useVectorLabelsFallback = true
        }
    }

    // Trigger OfflineManager 35km cache ONLY for Pro users after style loaded AND genuine GPS fix exists
    LaunchedEffect(
        canDownloadCoastalOfflineMaps,
        styleLoaded,
        currentFix?.latitude,
        currentFix?.longitude,
        isNightAmoled,
        validActiveChartFile?.absolutePath
    ) {
        if (!canDownloadCoastalOfflineMaps) return@LaunchedEffect
        val fix = currentFix ?: return@LaunchedEffect
        if (!styleLoaded || validActiveChartFile != null) return@LaunchedEffect
        if (fix.latitude == 0.0 && fix.longitude == 0.0) return@LaunchedEffect
        autoCacheManager.ensureCoastalRegionCached(fix.latitude, fix.longitude, isNightAmoled)
    }

    val styleSignature = remember(
        useLocalChartFile,
        validActiveChartFile?.absolutePath,
        validActiveChartFile?.length(),
        validActiveChartFile?.lastModified(),
        selectedLayerMode,
        isNightAmoled,
        useVectorLabelsFallback,
        styleAttemptNonce
    ) {
        val themeMode = if (isNightAmoled) "night" else "day"
        if (useLocalChartFile && validActiveChartFile != null) {
            "chart:${validActiveChartFile.absolutePath}:${validActiveChartFile.length()}:${validActiveChartFile.lastModified()}:$themeMode:$styleAttemptNonce"
        } else {
            "marine:${selectedLayerMode.name}:$themeMode:fb=$useVectorLabelsFallback:$styleAttemptNonce"
        }
    }

    fun buildTargetStyleBuilder(): Style.Builder {
        val json = if (useLocalChartFile && validActiveChartFile != null) {
            LocalMapStyles.buildLocalChartStyleJson(validActiveChartFile, isNightAmoled)
        } else {
            buildMarineLayerStyleJson(selectedLayerMode, isNightAmoled, useVectorLabelsFallback)
        }
        return Style.Builder().fromJson(json)
    }

    fun applyStyleNow(map: MapLibreMap) {
        val targetSignature = styleSignature
        if (appliedStyleSignature == targetSignature) return
        appliedStyleSignature = targetSignature
        styleLoaded = false
        mapLoadPhase = MapLoadPhase.LOADING
        val maxZoomPref = if (!useLocalChartFile && selectedLayerMode == MarineMapLayerMode.SATELLITE_MARINE) {
            17.5
        } else {
            20.0
        }
        map.setMaxZoomPreference(maxZoomPref)
        map.setStyle(buildTargetStyleBuilder()) { style ->
            styleLoaded = true
            mapLoadPhase = MapLoadPhase.READY
            ensureMarineOverlayLayers(style)
            updateMarineGeoJsonSources(
                style = style,
                filter = activeFilter,
                showSignalSpots = showSignalSpots,
                waypoints = waypoints,
                marineZones = marineZones,
                signalSpots = signalSpots,
                trackPoints = trackPoints,
                recommendedSpots = recommendedSpots,
                focusedTripHighlight = focusedTripHighlight
            )
            updateRouteGeoJsonSource(
                style = style,
                currentFix = currentFix,
                activeRouteState = activeRouteState
            )
            val breadcrumbGeoJson = BreadcrumbTrackManager.buildDisplayGeoJson(breadcrumbPoints)
            (style.getSource("bahar_breadcrumb_src") as? GeoJsonSource)
                ?.setGeoJson(breadcrumbGeoJson)
            val initFix = currentFix?.takeIf { it.latitude != 0.0 || it.longitude != 0.0 }
            if (initFix != null) {
                boatMotionState.snapTo(initFix.latitude, initFix.longitude, boatHeadingDeg)
                updateBoatGeoJsonSource(style, initFix.latitude, initFix.longitude, boatHeadingDeg)
            }
        }
    }

    // Enforce 17.5 max zoom preference on satellite layer mode to prevent tile overstretch
    LaunchedEffect(mapInstance, selectedLayerMode, useLocalChartFile) {
        val map = mapInstance ?: return@LaunchedEffect
        val maxZoomPref = if (!useLocalChartFile && selectedLayerMode == MarineMapLayerMode.SATELLITE_MARINE) {
            17.5
        } else {
            20.0
        }
        map.setMaxZoomPreference(maxZoomPref)
    }

    // Apply style changes cleanly outside AndroidView update loop
    LaunchedEffect(mapInstance, styleSignature) {
        val map = mapInstance ?: return@LaunchedEffect
        if (appliedStyleSignature != styleSignature) {
            applyStyleNow(map)
        }
    }

    // Capture MapLibre snapshot (PNG) with visible waypoint screen coordinates when requested
    LaunchedEffect(pendingMapSnapshotRequest?.id, styleLoaded, mapInstance) {
        val request = pendingMapSnapshotRequest ?: return@LaunchedEffect
        val map = mapInstance ?: return@LaunchedEffect
        if (!styleLoaded) return@LaunchedEffect

        delay(400L)
        runCatching {
            val visibleWps = filterWaypointsForMap(waypoints, activeFilter, showSignalSpots)
            val labels = visibleWps.map { wp ->
                val screenPt = map.projection.toScreenLocation(LatLng(wp.latitude, wp.longitude))
                SnapshotPointLabel(
                    name = wp.name,
                    category = wp.category,
                    screenX = screenPt.x,
                    screenY = screenPt.y
                )
            }
            val vw = mapView.width
            val vh = mapView.height
            map.snapshot(
                MapLibreMap.SnapshotReadyCallback { snapshotBitmap ->
                    onMapSnapshotCaptured(snapshotBitmap, labels, vw, vh, request)
                }
            )
        }.onFailure { err ->
            onMapSnapshotFailed(err.localizedMessage ?: "تعذر التقاط صورة الخريطة")
        }
    }

    // Update GeoJSON overlay layers & compact nautical markers cleanly
    LaunchedEffect(
        mapInstance,
        activeFilter,
        showSignalSpots,
        waypoints,
        marineZones,
        signalSpots,
        trackPoints,
        recommendedSpots,
        focusedTripHighlight,
        styleLoaded
    ) {
        val map = mapInstance ?: return@LaunchedEffect
        val style = map.style ?: return@LaunchedEffect

        ensureMarineOverlayLayers(style)
        updateMarineGeoJsonSources(
            style = style,
            filter = activeFilter,
            showSignalSpots = showSignalSpots,
            waypoints = waypoints,
            marineZones = marineZones,
            signalSpots = signalSpots,
            trackPoints = trackPoints,
            recommendedSpots = recommendedSpots,
            focusedTripHighlight = focusedTripHighlight
        )

        val filteredWaypoints = filterWaypointsForMap(waypoints, activeFilter, showSignalSpots)
        val filteredZones = filterZonesForMap(marineZones, activeFilter)
        val visibleAiSpots = if (activeFilter == MarineMapFilter.ALL || activeFilter == MarineMapFilter.FISHING) {
            recommendedSpots
        } else {
            emptyList()
        }
        val nextMarkerSig = "${activeFilter.name}:$showSignalSpots:${filteredWaypoints.hashCode()}:${filteredZones.hashCode()}:${visibleAiSpots.hashCode()}"
        if (markerRenderSignature != nextMarkerSig) {
            markerRenderSignature = nextMarkerSig
            map.clear()
            for (wp in filteredWaypoints) {
                val wpIcon = when (wp.category) {
                    WaypointCategory.FISHING_SPOT -> fishingMarkerIcon
                    WaypointCategory.SIGNAL_COVERAGE -> signalMarkerIcon
                    WaypointCategory.HAZARD_REEF -> hazardTriangleIcon
                    WaypointCategory.SHALLOW_SHOAL -> shoalTriangleIcon
                    WaypointCategory.HOME_PORT -> portMarkerIcon
                }
                val opts = MarkerOptions()
                    .position(LatLng(wp.latitude, wp.longitude))
                    .title(wp.name)
                    .icon(wpIcon)
                map.addMarker(opts)
            }
            for (zone in filteredZones) {
                val isWideAbundanceCircle = zone.type == MarineZoneType.FISHING_HOTSPOT &&
                    (zone.source == "dashboard" || zone.radiusMeters >= 1000.0)
                if (zone.source != "overpass" && !isWideAbundanceCircle) {
                    val tag = when (zone.type) {
                        MarineZoneType.DANGER_REEF -> "تحذير"
                        MarineZoneType.SHALLOW_SHOAL -> "عارية"
                        MarineZoneType.FISHING_HOTSPOT -> "صيد"
                    }
                    val zoneIcon = when (zone.type) {
                        MarineZoneType.DANGER_REEF -> hazardTriangleIcon
                        MarineZoneType.SHALLOW_SHOAL -> shoalTriangleIcon
                        MarineZoneType.FISHING_HOTSPOT -> fishingMarkerIcon
                    }
                    val opts = MarkerOptions()
                        .position(LatLng(zone.latitude, zone.longitude))
                        .title("$tag: ${zone.name}")
                        .icon(zoneIcon)
                    map.addMarker(opts)
                }
            }
            for (spot in visibleAiSpots) {
                val alreadyMarked = filteredWaypoints.any {
                    OfflineGpsEngine.distanceMeters(it.latitude, it.longitude, spot.latitude, spot.longitude) < 20.0
                } || filteredZones.any {
                    OfflineGpsEngine.distanceMeters(it.latitude, it.longitude, spot.latitude, spot.longitude) < 20.0
                }
                if (!alreadyMarked) {
                    map.addMarker(
                        MarkerOptions()
                            .position(LatLng(spot.latitude, spot.longitude))
                            .title("ترشيح ذكي (${spot.scorePercent}%): ${spot.name}")
                            .icon(fishingMarkerIcon)
                    )
                }
            }
        }

        map.setOnMarkerClickListener { marker ->
            if (latestIsRulerActive) {
                rulerPoints = rulerPoints + marker.position
                return@setOnMarkerClickListener true
            }
            val lat = marker.position.latitude
            val lon = marker.position.longitude
            val matchedWp = filteredWaypoints.filter {
                OfflineGpsEngine.distanceMeters(it.latitude, it.longitude, lat, lon) < 25.0
            }.minByOrNull {
                OfflineGpsEngine.distanceMeters(it.latitude, it.longitude, lat, lon)
            }
            if (matchedWp != null) {
                selectedPoint = SelectedMapPoint.SavedWaypoint(matchedWp)
                return@setOnMarkerClickListener true
            }
            val matchedZone = filteredZones.filter {
                OfflineGpsEngine.distanceMeters(it.latitude, it.longitude, lat, lon) < 25.0
            }.minByOrNull {
                OfflineGpsEngine.distanceMeters(it.latitude, it.longitude, lat, lon)
            }
            if (matchedZone != null) {
                selectedPoint = SelectedMapPoint.RemoteOrSeedZone(matchedZone)
                return@setOnMarkerClickListener true
            }
            val matchedAi = visibleAiSpots.filter {
                OfflineGpsEngine.distanceMeters(it.latitude, it.longitude, lat, lon) < 35.0
            }.minByOrNull {
                OfflineGpsEngine.distanceMeters(it.latitude, it.longitude, lat, lon)
            }
            if (matchedAi != null) {
                selectedPoint = SelectedMapPoint.AiSpot(matchedAi)
                return@setOnMarkerClickListener true
            }
            false
        }
    }

    // Lightweight route line update (only when boat moves or route changes)
    LaunchedEffect(mapInstance, currentFix?.latitude, currentFix?.longitude, activeRouteState, styleLoaded) {
        val style = mapInstance?.style ?: return@LaunchedEffect
        updateRouteGeoJsonSource(
            style = style,
            currentFix = currentFix,
            activeRouteState = activeRouteState
        )
    }

    // Continuously render the 5-day (120h) Magellan breadcrumb trail on the map
    LaunchedEffect(mapInstance, breadcrumbPoints, styleLoaded) {
        val style = mapInstance?.style ?: return@LaunchedEffect
        if (!styleLoaded) return@LaunchedEffect
        ensureMarineOverlayLayers(style)
        val breadcrumbGeoJson = withContext(Dispatchers.Default) {
            BreadcrumbTrackManager.buildDisplayGeoJson(breadcrumbPoints)
        }
        (style.getSource("bahar_breadcrumb_src") as? GeoJsonSource)
            ?.setGeoJson(breadcrumbGeoJson)
    }

    // Magellan-smooth boat arrow & heading animation with GPS jitter smoothing & lifecycle guard
    LaunchedEffect(
        mapInstance,
        currentFix?.latitude,
        currentFix?.longitude,
        currentFix?.speedKnots,
        boatHeadingDeg,
        styleLoaded,
        isMapUiResumed
    ) {
        if (!isMapUiResumed || !styleLoaded) {
            boatMotionState.stopAnimator()
            return@LaunchedEffect
        }
        val style = mapInstance?.style ?: return@LaunchedEffect
        val fix = currentFix ?: return@LaunchedEffect
        if (fix.latitude == 0.0 && fix.longitude == 0.0) return@LaunchedEffect

        boatMotionState.animateToward(
            rawLat = fix.latitude,
            rawLon = fix.longitude,
            speedKnots = fix.speedKnots,
            targetHeadingDeg = boatHeadingDeg
        ) { animLat, animLon, animBearing ->
            updateBoatGeoJsonSource(
                style = style,
                boatLat = animLat,
                boatLon = animLon,
                headingDeg = animBearing
            )
        }
    }

    // Smooth camera position tracking on real GPS fixes (respecting North-Up or Heading-Up mode)
    LaunchedEffect(
        mapInstance,
        currentFix?.latitude,
        currentFix?.longitude,
        followBoatCamera,
        isHeadingUpCamera
    ) {
        val map = mapInstance ?: return@LaunchedEffect
        val fix = currentFix ?: return@LaunchedEffect
        if (fix.latitude == 0.0 && fix.longitude == 0.0) return@LaunchedEffect
        val targetBearing = if (isHeadingUpCamera) boatHeadingDeg.toDouble() else 0.0

        if (!hasCenteredOnRealGps) {
            hasCenteredOnRealGps = true
            followBoatCamera = true
            lastAnimatedBearingDeg = targetBearing.toFloat()
            lastHeadingAnimTimeMs = System.currentTimeMillis()
            map.animateCamera(
                CameraUpdateFactory.newCameraPosition(
                    CameraPosition.Builder()
                        .target(LatLng(fix.latitude, fix.longitude))
                        .zoom(COASTAL_DEFAULT_ZOOM)
                        .bearing(targetBearing)
                        .build()
                ),
                850
            )
        } else if (followBoatCamera) {
            val targetZoom = maxOf(map.cameraPosition.zoom, COASTAL_DEFAULT_ZOOM)
            lastAnimatedBearingDeg = targetBearing.toFloat()
            lastHeadingAnimTimeMs = System.currentTimeMillis()
            map.animateCamera(
                CameraUpdateFactory.newCameraPosition(
                    CameraPosition.Builder()
                        .target(LatLng(fix.latitude, fix.longitude))
                        .zoom(targetZoom)
                        .bearing(targetBearing)
                        .build()
                ),
                600
            )
        }
    }

    // Throttled smooth camera heading rotation when Heading-Up mode is active
    LaunchedEffect(mapInstance, boatHeadingDeg, isHeadingUpCamera, followBoatCamera) {
        if (!isHeadingUpCamera || !followBoatCamera) return@LaunchedEffect
        val map = mapInstance ?: return@LaunchedEffect
        val now = System.currentTimeMillis()
        val rawDiff = ((boatHeadingDeg - lastAnimatedBearingDeg + 540f) % 360f) - 180f
        if (abs(rawDiff) < 3.0f || now - lastHeadingAnimTimeMs < 320L) return@LaunchedEffect

        val fix = currentFix?.takeIf { it.latitude != 0.0 || it.longitude != 0.0 }
        val camTarget = fix?.let { LatLng(it.latitude, it.longitude) } ?: map.cameraPosition.target ?: return@LaunchedEffect
        val targetZoom = maxOf(map.cameraPosition.zoom, COASTAL_DEFAULT_ZOOM)
        lastAnimatedBearingDeg = boatHeadingDeg
        lastHeadingAnimTimeMs = now
        map.animateCamera(
            CameraUpdateFactory.newCameraPosition(
                CameraPosition.Builder()
                    .target(camTarget)
                    .zoom(targetZoom)
                    .bearing(boatHeadingDeg.toDouble())
                    .build()
            ),
            280
        )
    }

    // Focus camera onto a selected past fishing trip track or anchor spot
    LaunchedEffect(mapInstance, focusedTripHighlight?.requestNonce, styleLoaded) {
        val trip = focusedTripHighlight ?: return@LaunchedEffect
        val map = mapInstance ?: return@LaunchedEffect
        if (!styleLoaded) return@LaunchedEffect

        followBoatCamera = false
        hasCenteredOnRealGps = true
        isHeadingUpCamera = false

        val validPts = trip.trackPoints.filter { it.latitude != 0.0 || it.longitude != 0.0 }
        if (validPts.size >= 2) {
            val minLat = validPts.minOf { it.latitude }
            val maxLat = validPts.maxOf { it.latitude }
            val minLon = validPts.minOf { it.longitude }
            val maxLon = validPts.maxOf { it.longitude }
            if ((maxLat - minLat) > 0.0003 || (maxLon - minLon) > 0.0003) {
                val boundsBuilder = LatLngBounds.Builder()
                validPts.forEach { boundsBuilder.include(LatLng(it.latitude, it.longitude)) }
                runCatching {
                    map.animateCamera(
                        CameraUpdateFactory.newLatLngBounds(boundsBuilder.build(), 120),
                        750
                    )
                }.onFailure {
                    map.animateCamera(
                        CameraUpdateFactory.newLatLngZoom(
                            LatLng(validPts.first().latitude, validPts.first().longitude),
                            14.0
                        ),
                        750
                    )
                }
            } else {
                map.animateCamera(
                    CameraUpdateFactory.newLatLngZoom(
                        LatLng(validPts.first().latitude, validPts.first().longitude),
                        14.2
                    ),
                    750
                )
            }
        } else if (trip.latitude != 0.0 || trip.longitude != 0.0) {
            map.animateCamera(
                CameraUpdateFactory.newLatLngZoom(
                    LatLng(trip.latitude, trip.longitude),
                    13.8
                ),
                750
            )
        }
    }

    LaunchedEffect(isRulerActive) {
        if (!isRulerActive) {
            rulerPoints = emptyList()
        }
    }

    LaunchedEffect(isCrosshairRouteBuilderActive, mapInstance) {
        if (isCrosshairRouteBuilderActive) {
            val cam = mapInstance?.cameraPosition
            val target = cam?.target
            if (target != null && (target.latitude != 0.0 || target.longitude != 0.0)) {
                crosshairCenter = target
                crosshairZoom = cam.zoom
            }
        } else {
            routeBuilderPoints = emptyList()
        }
    }

    val crosshairSnapTarget = remember(
        crosshairCenter,
        crosshairZoom,
        waypoints,
        marineZones,
        isCrosshairRouteBuilderActive
    ) {
        if (!isCrosshairRouteBuilderActive) {
            CrosshairSnapTarget("نقطة بحرية", crosshairCenter.latitude, crosshairCenter.longitude)
        } else {
            CrosshairRouteHelper.resolveSnapTarget(
                center = crosshairCenter,
                zoom = crosshairZoom,
                waypoints = waypoints,
                marineZones = marineZones
            )
        }
    }

    val crosshairSummary = remember(
        currentFix?.latitude,
        currentFix?.longitude,
        currentFix?.speedKnots,
        routeBuilderPoints,
        crosshairSnapTarget,
        waypoints,
        marineZones,
        isCrosshairRouteBuilderActive
    ) {
        CrosshairRouteHelper.evaluateRoutePlan(
            boatLat = currentFix?.latitude,
            boatLon = currentFix?.longitude,
            speedKnots = currentFix?.speedKnots ?: 0.0,
            committedPoints = routeBuilderPoints,
            previewTarget = if (isCrosshairRouteBuilderActive) crosshairSnapTarget else null,
            waypoints = waypoints,
            marineZones = marineZones
        )
    }

    LaunchedEffect(mapInstance, rulerPoints, isRulerActive, styleLoaded) {
        val style = mapInstance?.style ?: return@LaunchedEffect
        MapRulerHelper.ensureLayers(style)
        MapRulerHelper.updateOverlay(style, if (isRulerActive) rulerPoints else emptyList())
    }

    LaunchedEffect(
        mapInstance,
        isCrosshairRouteBuilderActive,
        routeBuilderPoints,
        crosshairSnapTarget,
        currentFix?.latitude,
        currentFix?.longitude,
        crosshairSummary.hazardWarnings.size,
        styleLoaded
    ) {
        val style = mapInstance?.style ?: return@LaunchedEffect
        CrosshairRouteHelper.ensureLayers(style)
        CrosshairRouteHelper.updateOverlay(
            style = style,
            isActive = isCrosshairRouteBuilderActive,
            committedPoints = routeBuilderPoints,
            previewTarget = crosshairSnapTarget,
            boatLat = currentFix?.latitude,
            boatLon = currentFix?.longitude,
            hasHazardWarning = crosshairSummary.hazardWarnings.isNotEmpty()
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = {
                mapView.apply {
                    getMapAsync { map ->
                        mapInstance = map
                        map.uiSettings.isCompassEnabled = false
                        @Suppress("DEPRECATION")
                        map.setPrefetchesTiles(true)
                        map.setPrefetchZoomDelta(4)
                        val initialMaxZoom = if (!useLocalChartFile && selectedLayerMode == MarineMapLayerMode.SATELLITE_MARINE) {
                            17.5
                        } else {
                            20.0
                        }
                        map.setMaxZoomPreference(initialMaxZoom)
                        map.addOnCameraMoveStartedListener { reason ->
                            if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) {
                                followBoatCamera = false
                            }
                        }
                        map.addOnCameraMoveListener {
                            val cam = map.cameraPosition
                            currentCameraBearing = cam.bearing
                            if (latestIsCrosshairActive) {
                                val target = cam.target
                                if (target != null) {
                                    crosshairCenter = target
                                    crosshairZoom = cam.zoom
                                }
                            }
                        }
                        map.addOnCameraIdleListener {
                            val cam = map.cameraPosition
                            currentCameraBearing = cam.bearing
                            if (latestIsCrosshairActive) {
                                val target = cam.target
                                if (target != null) {
                                    crosshairCenter = target
                                    crosshairZoom = cam.zoom
                                }
                            }
                        }

                        map.addOnMapClickListener { latLng ->
                            if (latestIsRulerActive) {
                                rulerPoints = rulerPoints + latLng
                                return@addOnMapClickListener true
                            }
                            val filterNow = latestActiveFilter
                            val showSignalsNow = latestShowSignalSpots
                            val screenPoint = map.projection.toScreenLocation(latLng)

                            val spotsNow = latestSignalSpots
                            if ((filterNow == MarineMapFilter.SIGNAL || (filterNow == MarineMapFilter.ALL && showSignalsNow)) &&
                                spotsNow.isNotEmpty()
                            ) {
                                val hits = map.queryRenderedFeatures(
                                    screenPoint,
                                    "bahar_sig_layer_strong",
                                    "bahar_sig_layer_medium",
                                    "bahar_sig_layer_weak"
                                )
                                if (hits.isNotEmpty()) {
                                    val hitId = hits.firstOrNull()?.getNumberProperty("spotId")?.toLong()
                                    val matchedSpot = if (hitId != null) {
                                        spotsNow.firstOrNull { it.id == hitId }
                                    } else {
                                        spotsNow.minByOrNull {
                                            OfflineGpsEngine.distanceMeters(
                                                it.latitude,
                                                it.longitude,
                                                latLng.latitude,
                                                latLng.longitude
                                            )
                                        }
                                    }
                                    if (matchedSpot != null) {
                                        selectedPoint = SelectedMapPoint.SignalSpot(matchedSpot)
                                        return@addOnMapClickListener true
                                    }
                                }
                            }

                            val zonesNow = latestMarineZones
                            val wpsNow = latestWaypoints
                            if (filterNow == MarineMapFilter.ALL ||
                                filterNow == MarineMapFilter.DANGER ||
                                filterNow == MarineMapFilter.SHOALS
                            ) {
                                val hazardHits = map.queryRenderedFeatures(
                                    screenPoint,
                                    "bahar_danger_pts_layer",
                                    "bahar_danger_fill",
                                    "bahar_shoal_fill",
                                    "bahar_shoal_tint"
                                )
                                if (hazardHits.isNotEmpty()) {
                                    val hitZoneId = hazardHits.firstOrNull()?.getStringProperty("zoneId")
                                    val hitWpId = hazardHits.firstOrNull()?.getNumberProperty("wpId")?.toLong()
                                    val matchedZone = if (!hitZoneId.isNullOrBlank()) {
                                        zonesNow.firstOrNull { it.id == hitZoneId }
                                    } else null
                                    if (matchedZone != null) {
                                        selectedPoint = SelectedMapPoint.RemoteOrSeedZone(matchedZone)
                                        return@addOnMapClickListener true
                                    }
                                    val matchedWp = if (hitWpId != null) {
                                        wpsNow.firstOrNull { it.id == hitWpId }
                                    } else null
                                    if (matchedWp != null) {
                                        selectedPoint = SelectedMapPoint.SavedWaypoint(matchedWp)
                                        return@addOnMapClickListener true
                                    }
                                    val fallbackZone = zonesNow.filter {
                                        it.type == MarineZoneType.DANGER_REEF || it.type == MarineZoneType.SHALLOW_SHOAL
                                    }.minByOrNull {
                                        OfflineGpsEngine.distanceMeters(
                                            it.latitude,
                                            it.longitude,
                                            latLng.latitude,
                                            latLng.longitude
                                        )
                                    }
                                    if (fallbackZone != null) {
                                        selectedPoint = SelectedMapPoint.RemoteOrSeedZone(fallbackZone)
                                        return@addOnMapClickListener true
                                    }
                                }
                            }

                            val aiNow = latestRecommendedSpots
                            if ((filterNow == MarineMapFilter.ALL || filterNow == MarineMapFilter.FISHING) && aiNow.isNotEmpty()) {
                                val aiHits = map.queryRenderedFeatures(
                                    screenPoint,
                                    "bahar_ai_spots_fish",
                                    "bahar_ai_spots_core",
                                    "bahar_ai_spots_halo"
                                )
                                if (aiHits.isNotEmpty()) {
                                    val matchedAi = aiNow.minByOrNull {
                                        OfflineGpsEngine.distanceMeters(
                                            it.latitude,
                                            it.longitude,
                                            latLng.latitude,
                                            latLng.longitude
                                        )
                                    }
                                    if (matchedAi != null) {
                                        selectedPoint = SelectedMapPoint.AiSpot(matchedAi)
                                        return@addOnMapClickListener true
                                    }
                                }
                            }

                            if (filterNow == MarineMapFilter.ALL || filterNow == MarineMapFilter.FISHING) {
                                val fishingHits = map.queryRenderedFeatures(screenPoint, "bahar_hotspot_fill")
                                if (fishingHits.isNotEmpty()) {
                                    val hitZoneId = fishingHits.firstOrNull()?.getStringProperty("zoneId")
                                    val hitWpId = fishingHits.firstOrNull()?.getNumberProperty("wpId")?.toLong()
                                    val matchedZone = if (!hitZoneId.isNullOrBlank()) {
                                        zonesNow.firstOrNull { it.id == hitZoneId }
                                    } else null
                                    if (matchedZone != null) {
                                        selectedPoint = SelectedMapPoint.RemoteOrSeedZone(matchedZone)
                                        return@addOnMapClickListener true
                                    }
                                    val matchedWp = if (hitWpId != null) {
                                        wpsNow.firstOrNull { it.id == hitWpId }
                                    } else null
                                    if (matchedWp != null) {
                                        selectedPoint = SelectedMapPoint.SavedWaypoint(matchedWp)
                                        return@addOnMapClickListener true
                                    }
                                }
                            }
                            false
                        }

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

        // Top HUD: Compact Telemetry Bar + Collapsible Floating Tools Panel + Contextual Banners
        val hasActiveToolOrFilter = activeFilter != MarineMapFilter.ALL ||
            !showSignalSpots ||
            isNightAmoled ||
            connectedBoatsCount > 0 ||
            isCrosshairRouteBuilderActive ||
            isRulerActive ||
            isRecordingTrack

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .displayCutoutPadding()
                .padding(
                    horizontal = if (isLandscape) 14.dp else 10.dp,
                    vertical = if (isLandscape) 6.dp else 8.dp
                )
                .animateContentSize(),
            verticalArrangement = Arrangement.spacedBy(if (isLandscape) 6.dp else 8.dp)
        ) {
            val validMoonLon = currentFix?.takeIf { it.latitude != 0.0 || it.longitude != 0.0 }?.longitude
                ?: safeAnchorLon

            MarineInfoBar(
                currentFix = currentFix,
                boatHeadingDeg = boatHeadingDeg,
                isGpsServiceEnabled = isGpsServiceEnabled,
                hasDangerHazard = activeHazardAlert != null,
                currentLonForMoon = validMoonLon,
                batteryPercent = batteryPercent,
                weatherCache = weatherCache,
                isSyncingWeather = isSyncingWeather,
                showForecastDialog = showForecastDialog,
                onOpenForecastDialog = onOpenForecastDialog,
                onDismissForecastDialog = onDismissForecastDialog,
                onRefreshWeather = onRefreshWeather,
                onOpenCompass = onOpenCompass,
                leadingContent = {
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showToolsPanel = false
                            onOpenDrawer()
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Menu,
                            contentDescription = "القائمة الرئيسية",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                trailingContent = {
                    BadgedBox(
                        badge = {
                            if (connectedBoatsCount > 0) {
                                Badge {
                                    Text(connectedBoatsCount.toString(), fontSize = 9.sp)
                                }
                            } else if (hasActiveToolOrFilter && !showToolsPanel) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                            }
                        }
                    ) {
                        Surface(
                            color = if (showToolsPanel) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f)
                            },
                            contentColor = if (showToolsPanel) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            },
                            shape = RoundedCornerShape(12.dp),
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showToolsPanel = !showToolsPanel
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = BaharIcons.MapToolbox,
                                    contentDescription = "أدوات الخريطة",
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "الأدوات",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            )

            // Collapsible Side/Floating Tools Panel (Layers, Filters, Night Compass, Boats, Saving & Route Tools)
            AnimatedVisibility(
                visible = showToolsPanel,
                enter = fadeIn() + expandVertically(expandFrom = Alignment.Top),
                exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Top),
                modifier = Modifier.align(Alignment.End)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                    ),
                    tonalElevation = 6.dp,
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .widthIn(min = 260.dp, max = if (isLandscape) 340.dp else 312.dp)
                        .heightIn(max = if (isLandscape) 220.dp else 430.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "أدوات الخريطة والملاحة",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            IconButton(
                                onClick = { showToolsPanel = false },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "إغلاق لوحة الأدوات",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        // 1. Map Layers
                        Text(
                            text = "طبقات الخريطة",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (validActiveChartFile != null) {
                                ToolsChipButton(
                                    label = "🗺️ خريطة محلية",
                                    selected = useLocalChartFile,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        useLocalChartFile = true
                                    }
                                )
                            }
                            for (mode in MarineMapLayerMode.entries) {
                                val selected = !useLocalChartFile && selectedLayerMode == mode
                                ToolsChipButton(
                                    label = "${mode.iconEmoji} ${mode.labelAr}",
                                    selected = selected,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        useLocalChartFile = false
                                        selectedLayerMode = mode
                                    }
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                        // 2. Map Filters & Signal Coverage
                        Text(
                            text = "فلترة النقاط والبيانات",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            for (filter in MarineMapFilter.entries) {
                                ToolsChipButton(
                                    label = filter.labelAr,
                                    selected = activeFilter == filter,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelectFilter(filter)
                                    }
                                )
                            }
                            ToolsChipButton(
                                label = if (showSignalSpots) "📶 التغطية ظاهرة" else "📶 التغطية مخفية",
                                selected = showSignalSpots,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleSignalSpots()
                                }
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                        // 3. Quick Tools & Modes Grid (2 columns)
                        Text(
                            text = "الملاحة والتوصيل والحفظ",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ToolsActionTile(
                                icon = BaharIcons.NightMoon,
                                label = "البوصلة الليلية",
                                active = false,
                                onClick = {
                                    showToolsPanel = false
                                    onOpenNightCompass()
                                },
                                modifier = Modifier.weight(1f)
                            )
                            ToolsActionTile(
                                icon = BaharIcons.NightMoon,
                                label = if (isNightAmoled) "الوضع النهاري" else "الوضع الليلي",
                                active = isNightAmoled,
                                onClick = { onToggleNightAmoled() },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ToolsActionTile(
                                icon = BaharIcons.BluetoothBoat,
                                label = if (connectedBoatsCount > 0) "القوارب ($connectedBoatsCount)" else "توصيل القوارب",
                                active = connectedBoatsCount > 0,
                                onClick = {
                                    showToolsPanel = false
                                    onOpenNearbyShare()
                                },
                                modifier = Modifier.weight(1f)
                            )
                            ToolsActionTile(
                                icon = BaharIcons.AddLocation,
                                label = "حفظ متقدم / صوت",
                                active = isRecordingVoice,
                                onClick = {
                                    showToolsPanel = false
                                    onOpenSaveOptions()
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ToolsActionTile(
                                icon = BaharIcons.CrosshairRoute,
                                label = "رسم مسار",
                                active = isCrosshairRouteBuilderActive,
                                onClick = {
                                    showToolsPanel = false
                                    onToggleCrosshairRoute()
                                },
                                modifier = Modifier.weight(1f)
                            )
                            ToolsActionTile(
                                icon = BaharIcons.RouteLine,
                                label = "قياس المسافة",
                                active = isRulerActive,
                                onClick = {
                                    showToolsPanel = false
                                    onToggleRuler()
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ToolsActionTile(
                                icon = BaharIcons.MyLocationTarget,
                                label = if (isRecordingTrack) "إيقاف المسار" else "تسجيل المسار",
                                active = isRecordingTrack,
                                isDangerActive = isRecordingTrack,
                                onClick = {
                                    showToolsPanel = false
                                    onToggleTrackRecording()
                                },
                                modifier = Modifier.weight(1f)
                            )
                            ToolsActionTile(
                                icon = BaharIcons.CellSignal,
                                label = "أقرب تغطية",
                                active = false,
                                onClick = {
                                    showToolsPanel = false
                                    showNearestSignalDialog = true
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ToolsActionTile(
                                icon = BaharIcons.SmartSparkle,
                                label = "المستشار الذكي",
                                active = false,
                                onClick = {
                                    showToolsPanel = false
                                    onOpenSmartAdvisor()
                                },
                                modifier = Modifier.weight(1f)
                            )
                            ToolsActionTile(
                                icon = BaharIcons.FishCatch,
                                label = if (activeTripConfig.isActive) "تسجيل حصيلة" else "بدء رحلة صيد",
                                active = activeTripConfig.isActive,
                                onClick = {
                                    showToolsPanel = false
                                    if (activeTripConfig.isActive) onOpenQuickCatchLog() else onOpenTripSetup()
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ToolsActionTile(
                                icon = BaharIcons.SharePoint,
                                label = "مشاركة وتصدير",
                                active = false,
                                onClick = {
                                    showToolsPanel = false
                                    onOpenShareExport()
                                },
                                modifier = Modifier.weight(1f)
                            )
                            ToolsActionTile(
                                icon = BaharIcons.ScreenRotate,
                                label = if (isLandscape) "وضع عمودي" else "وضع أفقي",
                                active = isLandscape,
                                onClick = {
                                    showToolsPanel = false
                                    onToggleOrientation()
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Contextual status row: ONLY shown when caching/error, active filter, recording, or active trip
            val statusBannerText: String? = when {
                mapLoadPhase == MapLoadPhase.NETWORK_ERROR ->
                    "تعذر تحميل الخريطة: ${mapErrorDetail ?: "تحقق من الشبكة"}"
                autoCacheState.stage == AutoCacheStage.CACHING || autoCacheState.stage == AutoCacheStage.ERROR ->
                    autoCacheState.statusLabelAr.takeIf { it.isNotBlank() }
                else -> null
            }
            val showContextualRow = !statusBannerText.isNullOrBlank() ||
                (activeSafetyTrip.isActive && activeSafetyTrip.notifyFamilyEnabled) ||
                activeTripConfig.isActive ||
                isRecordingTrack ||
                activeFilter != MarineMapFilter.ALL

            if (showContextualRow) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!statusBannerText.isNullOrBlank()) {
                        val isErrorStatus = mapLoadPhase == MapLoadPhase.NETWORK_ERROR ||
                            (!useLocalChartFile && autoCacheState.stage == AutoCacheStage.ERROR)
                        Surface(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                            ),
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
                                    color = if (isErrorStatus) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (isErrorStatus) {
                                    TextButton(
                                        onClick = {
                                            if (autoCacheState.stage == AutoCacheStage.ERROR && mapLoadPhase != MapLoadPhase.NETWORK_ERROR) {
                                                if (canDownloadCoastalOfflineMaps) {
                                                    autoCacheManager.retryLastDownload()
                                                } else {
                                                    onRenewSubscription()
                                                }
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
                        Spacer(modifier = Modifier.width(1.dp))
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (activeFilter != MarineMapFilter.ALL) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.94f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                ),
                                onClick = { onSelectFilter(MarineMapFilter.ALL) }
                            ) {
                                Text(
                                    text = "فلتر: ${activeFilter.labelAr} ×",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                )
                            }
                        }

                        if (activeSafetyTrip.isActive && activeSafetyTrip.notifyFamilyEnabled) {
                            Surface(
                                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.94f),
                                shape = RoundedCornerShape(12.dp),
                                onClick = onArrivedSafely
                            ) {
                                Text(
                                    text = "وصلت بسلام ✓ (${FamilySafetyManager.formatExpectedReturnTime(activeSafetyTrip.expectedReturnTimeMs)})",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                )
                            }
                        } else if (activeTripConfig.isActive) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.94f),
                                shape = RoundedCornerShape(12.dp),
                                onClick = onOpenTripSetup
                            ) {
                                Text(
                                    text = "رحلة: ${activeTripConfig.targetSpecies}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                )
                            }
                        }

                        if (isRecordingTrack) {
                            Surface(
                                color = MaterialTheme.colorScheme.error.copy(alpha = 0.94f),
                                shape = RoundedCornerShape(12.dp),
                                onClick = onToggleTrackRecording
                            ) {
                                Text(
                                    text = "● تسجيل المسار",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onError,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }

            val stormSummary = remember(weatherCache) {
                weatherCache.analyzeStormAndRainAlerts()
            }
            var dismissedStormBannerKey by remember { mutableStateOf<String?>(null) }
            val stormBannerKey = remember(weatherCache.updatedAtEpochMs, stormSummary.warningBannerTextAr) {
                "${weatherCache.updatedAtEpochMs}:${stormSummary.warningBannerTextAr}"
            }
            if (stormSummary.has24hRedWarning && dismissedStormBannerKey != stormBannerKey) {
                Surface(
                    color = Color(0xFFDC2626),
                    shape = RoundedCornerShape(16.dp),
                    tonalElevation = 4.dp,
                    shadowElevation = 4.dp,
                    onClick = onOpenForecastDialog,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            Text(
                                text = stormSummary.warningTitleAr.ifBlank { "⛈️ تحذير جوي خلال الـ 24 ساعة القادمة" },
                                color = Color.White,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "${stormSummary.warningBannerTextAr} — راجع التوقعات قبل الإبحار",
                                color = Color.White.copy(alpha = 0.95f),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2
                            )
                        }
                        IconButton(
                            onClick = { dismissedStormBannerKey = stormBannerKey },
                            modifier = Modifier.defaultMinSize(minWidth = 32.dp, minHeight = 32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "إخفاء التنبيه",
                                tint = Color.White
                            )
                        }
                    }
                }
            }

            if (subscriptionExpiryDaysRemaining != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        1.dp,
                        Color(0xFFF59E0B).copy(alpha = 0.6f)
                    ),
                    tonalElevation = 2.dp,
                    shadowElevation = 3.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (subscriptionExpiryDaysRemaining <= 1) {
                                "ينتهي اشتراك Pro خلال أقل من يوم — جدد قبل الإبحار"
                            } else {
                                "يتبقى $subscriptionExpiryDaysRemaining أيام على انتهاء اشتراك Pro"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 6.dp)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            TextButton(
                                onClick = onRenewSubscription,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.defaultMinSize(minHeight = 32.dp)
                            ) {
                                Text(
                                    text = "تجديد",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFB45309)
                                )
                            }
                            IconButton(
                                onClick = onDismissExpiryReminder,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "إخفاء التذكير",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (isRulerActive) {
                MapRulerTopBanner(
                    points = rulerPoints,
                    coordinateFormat = coordinateFormat,
                    onUndoLastPoint = {
                        if (rulerPoints.isNotEmpty()) {
                            rulerPoints = rulerPoints.dropLast(1)
                        }
                    },
                    onCloseRuler = {
                        rulerPoints = emptyList()
                        onCloseRuler()
                    }
                )
            }

            // Active Route Guidance HUD Card
            if (navigationMetrics != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    ),
                    tonalElevation = 4.dp,
                    shadowElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                val legTag = if (navigationMetrics.totalLegs > 1) {
                                    " (${navigationMetrics.legIndex + 1}/${navigationMetrics.totalLegs})"
                                } else {
                                    ""
                                }
                                Text(
                                    text = "المسار إلى: ${navigationMetrics.targetName}$legTag",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                                Text(
                                    text = navigationMetrics.routeStatusLabelAr,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = when {
                                        navigationMetrics.isOffCourse -> MaterialTheme.colorScheme.error
                                        navigationMetrics.isArrived -> MaterialTheme.colorScheme.primary
                                        else -> MaterialTheme.colorScheme.secondary
                                    }
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (navigationMetrics.legIndex + 1 < navigationMetrics.totalLegs) {
                                    TextButton(
                                        onClick = onAdvanceRouteLeg,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.defaultMinSize(minHeight = 32.dp)
                                    ) {
                                        Text("التالي", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                    }
                                }
                                OutlinedButton(
                                    onClick = { onNavigateToWaypoint(navigationMetrics.targetWaypoint) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.defaultMinSize(minHeight = 32.dp)
                                ) {
                                    Text("بوصلة", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                }
                                IconButton(
                                    onClick = onClearRoute,
                                    modifier = Modifier.defaultMinSize(minWidth = 32.dp, minHeight = 32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "إيقاف المسار",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (navigationMetrics.totalLegs > 1) "المرحلة / الإجمالي" else "المتبقي",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val distLine = if (navigationMetrics.totalLegs > 1) {
                                    "${navigationMetrics.distanceNmLabel} / ${String.format(Locale.US, "%.2f", navigationMetrics.totalRouteDistanceNm)} NM"
                                } else {
                                    "${navigationMetrics.distanceMetersLabel} (${navigationMetrics.distanceNmLabel})"
                                }
                                Text(
                                    text = distLine,
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Column(modifier = Modifier.weight(0.75f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("الاتجاه المطلوب", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = "${navigationMetrics.bearingDeg.roundToInt()}°",
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Column(modifier = Modifier.weight(0.85f), horizontalAlignment = Alignment.End) {
                                Text("الوصول (ETA)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = if (navigationMetrics.totalLegs > 1) navigationMetrics.totalRouteEtaTextAr else navigationMetrics.etaTextAr,
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        if (needsBatteryOptimizationExemption) {
                            OutlinedButton(
                                onClick = onRequestBatteryOptimizationExemption,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.65f)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 36.dp)
                            ) {
                                Text(
                                    text = "استثناء البطارية لاستمرار تتبع السهم عند إطفاء الشاشة",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Focused Past Trip Track Banner
            if (focusedTripHighlight != null) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.96f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    ),
                    tonalElevation = 3.dp,
                    shadowElevation = 3.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            Text(
                                text = "عرض مسار رحلة سابقة",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = focusedTripHighlight.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1
                            )
                        }
                        Button(
                            onClick = {
                                onClearFocusedTrip()
                                followBoatCamera = true
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.defaultMinSize(minHeight = 36.dp)
                        ) {
                            Text("إخفاء / للقارب", fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }

            // Pending Safe-Return Reassurance Banner
            if (!activeSafetyTrip.pendingSafeReturnMessage.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.tertiary, RoundedCornerShape(14.dp))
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
                            text = "رسالة (وصلت بسلام) جاهزة للإرسال للأهل",
                            color = MaterialTheme.colorScheme.onTertiary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "تُرسل فور توفر أي تغطية شبكة (واتساب أو SMS)",
                            color = MaterialTheme.colorScheme.onTertiary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Button(
                        onClick = onSendPendingSafeReturn,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.onTertiary,
                            contentColor = MaterialTheme.colorScheme.tertiary
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 38.dp)
                    ) {
                        Text("إرسال الآن", fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }

            // Route Arrival (<100m) / Off-Course (>150m) Banner
            if (navigationBannerAlert != null && navigationBannerAlert.alertKey != dismissedNavAlertKey) {
                val isArrival = navigationBannerAlert.severity == RouteAlertSeverity.ARRIVAL
                val bg = if (isArrival) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                val fg = if (isArrival) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onError
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(bg, RoundedCornerShape(14.dp))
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
                            text = navigationBannerAlert.title,
                            color = fg,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = navigationBannerAlert.message,
                            color = fg,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            if (isArrival && navigationMetrics != null &&
                                navigationMetrics.legIndex + 1 < navigationMetrics.totalLegs
                            ) {
                                onAdvanceRouteLeg()
                            } else {
                                dismissedNavAlertKey = navigationBannerAlert.alertKey
                            }
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = fg),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 40.dp)
                    ) {
                        val btnLabel = if (isArrival && navigationMetrics != null &&
                            navigationMetrics.legIndex + 1 < navigationMetrics.totalLegs
                        ) {
                            "النقطة التالية"
                        } else {
                            "تم"
                        }
                        Text(btnLabel, maxLines = 1)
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

        if (isCrosshairRouteBuilderActive) {
            CrosshairCenterReticle(
                snapTarget = crosshairSnapTarget,
                coordinateFormat = coordinateFormat,
                modifier = Modifier.align(Alignment.Center)
            )

            CrosshairRouteBottomCard(
                committedPoints = routeBuilderPoints,
                snapTarget = crosshairSnapTarget,
                summary = crosshairSummary,
                isCompactLandscape = isLandscape,
                onAddPoint = {
                    val nextPt = crosshairSnapTarget.toRouteWaypoint(routeBuilderPoints.size + 1)
                    val duplicateLast = routeBuilderPoints.lastOrNull()?.let { last ->
                        OfflineGpsEngine.distanceMeters(
                            last.latitude,
                            last.longitude,
                            nextPt.latitude,
                            nextPt.longitude
                        ) < 15.0
                    } == true
                    if (!duplicateLast) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        routeBuilderPoints = routeBuilderPoints + nextPt
                    }
                },
                onStartTripAndCalculate = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    val finalList = if (routeBuilderPoints.isEmpty()) {
                        listOf(crosshairSnapTarget.toRouteWaypoint(1))
                    } else {
                        val last = routeBuilderPoints.last()
                        val curTarget = crosshairSnapTarget.toRouteWaypoint(routeBuilderPoints.size + 1)
                        val farEnough = OfflineGpsEngine.distanceMeters(
                            last.latitude,
                            last.longitude,
                            curTarget.latitude,
                            curTarget.longitude
                        ) >= 25.0
                        if (crosshairSnapTarget.isSnappedToSaved && farEnough) {
                            routeBuilderPoints + curTarget
                        } else {
                            routeBuilderPoints
                        }
                    }
                    val finalSummary = CrosshairRouteHelper.evaluateRoutePlan(
                        boatLat = currentFix?.latitude,
                        boatLon = currentFix?.longitude,
                        speedKnots = currentFix?.speedKnots ?: 0.0,
                        committedPoints = finalList,
                        previewTarget = null,
                        waypoints = waypoints,
                        marineZones = marineZones
                    )
                    onStartBuiltRoute(finalList, finalSummary.hazardWarnings.isNotEmpty())
                    routeBuilderPoints = emptyList()
                },
                onUndoPoint = {
                    if (routeBuilderPoints.isNotEmpty()) {
                        routeBuilderPoints = routeBuilderPoints.dropLast(1)
                    }
                },
                onClose = {
                    routeBuilderPoints = emptyList()
                    onCloseCrosshairRouteBuilder()
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .displayCutoutPadding()
                    .padding(horizontal = if (isLandscape) 24.dp else 12.dp, vertical = 10.dp)
            )
        } else {
            // Decluttered Bottom Clusters: Only essential navigation + emergency + save controls on map
            val recenterBoatAction = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                val map = mapInstance
                if (map != null) {
                    val fix = currentFix
                    val targetLat = fix?.takeIf { it.latitude != 0.0 || it.longitude != 0.0 }?.latitude ?: safeAnchorLat
                    val targetLon = fix?.takeIf { it.latitude != 0.0 || it.longitude != 0.0 }?.longitude ?: safeAnchorLon
                    val targetZoom = maxOf(map.cameraPosition.zoom, COASTAL_DEFAULT_ZOOM)
                    if (followBoatCamera) {
                        val nextHeadingUp = !isHeadingUpCamera
                        isHeadingUpCamera = nextHeadingUp
                        val targetBearing = if (nextHeadingUp) boatHeadingDeg.toDouble() else 0.0
                        lastAnimatedBearingDeg = targetBearing.toFloat()
                        lastHeadingAnimTimeMs = System.currentTimeMillis()
                        map.animateCamera(
                            CameraUpdateFactory.newCameraPosition(
                                CameraPosition.Builder()
                                    .target(LatLng(targetLat, targetLon))
                                    .zoom(targetZoom)
                                    .bearing(targetBearing)
                                    .build()
                            ),
                            550
                        )
                    } else {
                        followBoatCamera = true
                        val targetBearing = if (isHeadingUpCamera) boatHeadingDeg.toDouble() else 0.0
                        lastAnimatedBearingDeg = targetBearing.toFloat()
                        lastHeadingAnimTimeMs = System.currentTimeMillis()
                        map.animateCamera(
                            CameraUpdateFactory.newCameraPosition(
                                CameraPosition.Builder()
                                    .target(LatLng(targetLat, targetLon))
                                    .zoom(targetZoom)
                                    .bearing(targetBearing)
                                    .build()
                            ),
                            600
                        )
                    }
                }
            }

            val toggleHeadingUpAction = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                val map = mapInstance
                if (map != null) {
                    val nextHeadingUp = !isHeadingUpCamera
                    isHeadingUpCamera = nextHeadingUp
                    followBoatCamera = true
                    val fix = currentFix
                    val targetLat = fix?.takeIf { it.latitude != 0.0 || it.longitude != 0.0 }?.latitude ?: safeAnchorLat
                    val targetLon = fix?.takeIf { it.latitude != 0.0 || it.longitude != 0.0 }?.longitude ?: safeAnchorLon
                    val targetZoom = maxOf(map.cameraPosition.zoom, COASTAL_DEFAULT_ZOOM)
                    val targetBearing = if (nextHeadingUp) boatHeadingDeg.toDouble() else 0.0
                    lastAnimatedBearingDeg = targetBearing.toFloat()
                    lastHeadingAnimTimeMs = System.currentTimeMillis()
                    map.animateCamera(
                        CameraUpdateFactory.newCameraPosition(
                            CameraPosition.Builder()
                                .target(LatLng(targetLat, targetLon))
                                .zoom(targetZoom)
                                .bearing(targetBearing)
                                .build()
                        ),
                        550
                    )
                }
            }

            if (isLandscape) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .navigationBarsPadding()
                        .displayCutoutPadding()
                        .padding(start = 14.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SmallFloatingActionButton(
                        onClick = recenterBoatAction,
                        containerColor = if (followBoatCamera) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                        contentColor = if (followBoatCamera) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                        shape = RoundedCornerShape(14.dp),
                        elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp)
                    ) {
                        Icon(imageVector = BaharIcons.MyLocationTarget, contentDescription = "تحديد موقع القارب")
                    }

                    SmallFloatingActionButton(
                        onClick = toggleHeadingUpAction,
                        containerColor = if (isHeadingUpCamera) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surface,
                        contentColor = if (isHeadingUpCamera) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurface,
                        shape = RoundedCornerShape(14.dp),
                        elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp)
                    ) {
                        Icon(
                            imageVector = BaharIcons.CompassExplore,
                            contentDescription = if (isHeadingUpCamera) "توجيه الشمال للأعلى" else "توجيه الخريطة مع القارب",
                            modifier = Modifier.rotate(-currentCameraBearing.toFloat())
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .navigationBarsPadding()
                        .displayCutoutPadding()
                        .padding(end = 14.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SmallFloatingActionButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onOpenSosAction()
                        },
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                        shape = RoundedCornerShape(14.dp),
                        elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp)
                    ) {
                        Text(text = "SOS", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold)
                    }

                    SmallFloatingActionButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onReturnToPortOrSetPort()
                        },
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        shape = RoundedCornerShape(14.dp),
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
                        icon = { Icon(imageVector = BaharIcons.AddLocation, contentDescription = null) },
                        text = {
                            Text(
                                text = if (isRecordingVoice) "حفظ بصوت" else "حفظ موقعي",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        },
                        shape = RoundedCornerShape(16.dp),
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 6.dp)
                    )
                }
            } else {
                // Bottom-Start Compact Navigation Pair: Recenter Boat + Compass Heading-Up
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .navigationBarsPadding()
                        .padding(start = 14.dp, bottom = 16.dp),
                    horizontalAlignment = Alignment.Start,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SmallFloatingActionButton(
                        onClick = toggleHeadingUpAction,
                        containerColor = if (isHeadingUpCamera) {
                            MaterialTheme.colorScheme.tertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        contentColor = if (isHeadingUpCamera) {
                            MaterialTheme.colorScheme.onTertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        shape = RoundedCornerShape(14.dp),
                        elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp)
                    ) {
                        Icon(
                            imageVector = BaharIcons.CompassExplore,
                            contentDescription = if (isHeadingUpCamera) "توجيه الشمال للأعلى" else "توجيه الخريطة مع القارب",
                            modifier = Modifier.rotate(-currentCameraBearing.toFloat())
                        )
                    }

                    SmallFloatingActionButton(
                        onClick = recenterBoatAction,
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
                        shape = RoundedCornerShape(14.dp),
                        elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp)
                    ) {
                        Icon(
                            imageVector = BaharIcons.MyLocationTarget,
                            contentDescription = "تحديد موقع القارب"
                        )
                    }
                }

                // Bottom-End Primary Marine Actions: SOS + Return to Port + Save My Location
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .navigationBarsPadding()
                        .padding(end = 14.dp, bottom = 16.dp),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SmallFloatingActionButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onOpenSosAction()
                            },
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                            shape = RoundedCornerShape(14.dp),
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
                            shape = RoundedCornerShape(14.dp),
                            elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Home,
                                contentDescription = if (hasHomePort) "العودة للميناء" else "تثبيت الميناء"
                            )
                        }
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
                        shape = RoundedCornerShape(16.dp),
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 6.dp)
                    )
                }
            }
        }

        // Material 3 ModalBottomSheet with Route Line + Multi-Point Route + Compass + Share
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
                    val radiusKmLabel = if (z.type == MarineZoneType.FISHING_HOTSPOT && (z.source == "dashboard" || z.radiusMeters >= 1000.0)) {
                        " · نطاق ${"%.1f".format(Locale.US, maxOf(z.radiusMeters, 1500.0) / 1000.0)} كم"
                    } else ""
                    categoryAr = "${z.type.labelAr}$radiusKmLabel"
                    seasonOrDetails = if (z.type == MarineZoneType.FISHING_HOTSPOT) {
                        buildString {
                            if (z.description.isNotBlank()) {
                                append("الأسماك وطريقة الصيد: ${z.description}")
                            }
                            if (z.seasonLabel.isNotBlank()) {
                                if (isNotEmpty()) append("\n")
                                append("أفضل ظروف الرياح والقمر والموسم: ${z.seasonLabel}")
                            }
                            if (isEmpty()) append("قطاع وفرة صيد عام معتمد للعمل أوفلاين")
                        }
                    } else {
                        buildString {
                            if (z.seasonLabel.isNotBlank()) append("الموسم: ${z.seasonLabel}")
                            if (z.description.isNotBlank()) {
                                if (isNotEmpty()) append(" · ")
                                append(z.description)
                            }
                            if (isEmpty()) append("نقطة بحرية مدمجة للعمل أوفلاين")
                        }
                    }
                    targetLat = z.latitude
                    targetLon = z.longitude
                    asWaypoint = WaypointEntity(
                        name = z.name,
                        latitude = z.latitude,
                        longitude = z.longitude,
                        category = when (z.type) {
                            MarineZoneType.DANGER_REEF -> WaypointCategory.HAZARD_REEF
                            MarineZoneType.SHALLOW_SHOAL -> WaypointCategory.SHALLOW_SHOAL
                            MarineZoneType.FISHING_HOTSPOT -> WaypointCategory.FISHING_SPOT
                        },
                        notes = seasonOrDetails
                    )
                    rawWaypoint = null
                }
                is SelectedMapPoint.AiSpot -> {
                    val spot = selection.spot
                    title = spot.name
                    categoryAr = "ترشيح ذكي (${spot.scorePercent}%)"
                    seasonOrDetails = "أفضل وقت: ${spot.bestHourLabelAr} · ${spot.reasonAr}"
                    targetLat = spot.latitude
                    targetLon = spot.longitude
                    asWaypoint = WaypointEntity(
                        name = spot.name,
                        latitude = spot.latitude,
                        longitude = spot.longitude,
                        category = WaypointCategory.FISHING_SPOT,
                        notes = seasonOrDetails
                    )
                    rawWaypoint = null
                }
                is SelectedMapPoint.SignalSpot -> {
                    val sig = selection.spot
                    val dateStr = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US).format(Date(sig.timestampMs))
                    title = "نقطة تغطية شبكة (${sig.signalLevel.labelAr})"
                    categoryAr = "تغطية ${sig.networkType.labelAr}"
                    seasonOrDetails = "قوة الإشارة: ${sig.signalLevel.labelAr} · الشبكة: ${sig.networkType.labelAr} · رُصدت: $dateStr"
                    targetLat = sig.latitude
                    targetLon = sig.longitude
                    asWaypoint = WaypointEntity(
                        name = "تغطية ${sig.networkType.labelAr} (${sig.signalLevel.labelAr})",
                        latitude = sig.latitude,
                        longitude = sig.longitude,
                        category = WaypointCategory.SIGNAL_COVERAGE,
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
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = CoordinateUtils.formatPair(targetLat, targetLon, coordinateFormat),
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = seasonOrDetails,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                selectedPoint = null
                                onStartRouteToWaypoint(asWaypoint)
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1.25f)
                                .defaultMinSize(minHeight = 48.dp)
                        ) {
                            Icon(
                                imageVector = BaharIcons.RouteLine,
                                contentDescription = null,
                                modifier = Modifier.padding(end = 6.dp)
                            )
                            Text(
                                text = "رسم المسار",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }

                        if (activeRouteState.isActive) {
                            OutlinedButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedPoint = null
                                    onAddWaypointToRoute(asWaypoint)
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                            ) {
                                Text("+ للمسار", fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                selectedPoint = null
                                onNavigateToWaypoint(asWaypoint)
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1.2f)
                                .defaultMinSize(minHeight = 46.dp)
                        ) {
                            Icon(
                                imageVector = BaharIcons.CompassExplore,
                                contentDescription = null,
                                modifier = Modifier.padding(end = 6.dp)
                            )
                            Text(
                                text = "توجيه بالبوصلة",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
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
                                .defaultMinSize(minHeight = 46.dp)
                        ) {
                            Icon(
                                imageVector = BaharIcons.SharePoint,
                                contentDescription = null,
                                modifier = Modifier.padding(end = 4.dp)
                            )
                            Text("إرسال لقارب", maxLines = 1)
                        }
                    }

                    when (selection) {
                        is SelectedMapPoint.SavedWaypoint -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        selectedPoint = null
                                        onEditWaypoint(selection.waypoint)
                                    },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1.2f)
                                        .defaultMinSize(minHeight = 46.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = null,
                                        modifier = Modifier.padding(end = 6.dp)
                                    )
                                    Text(
                                        text = "تعديل الاسم والنوع",
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }

                                OutlinedButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        selectedPoint = null
                                        onDeleteWaypoint(selection.waypoint)
                                    },
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = MaterialTheme.colorScheme.error
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(0.9f)
                                        .defaultMinSize(minHeight = 46.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = null,
                                        modifier = Modifier.padding(end = 4.dp)
                                    )
                                    Text(
                                        text = "حذف النقطة",
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        is SelectedMapPoint.RemoteOrSeedZone -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        selectedPoint = null
                                        onEditMarineZone(selection.zone)
                                    },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1.2f)
                                        .defaultMinSize(minHeight = 46.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = null,
                                        modifier = Modifier.padding(end = 6.dp)
                                    )
                                    Text(
                                        text = "تعديل وتسمية",
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }

                                OutlinedButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        selectedPoint = null
                                        onDeleteMarineZone(selection.zone)
                                    },
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = MaterialTheme.colorScheme.error
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(0.9f)
                                        .defaultMinSize(minHeight = 46.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = null,
                                        modifier = Modifier.padding(end = 4.dp)
                                    )
                                    Text(
                                        text = "حذف",
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    selectedPoint = null
                                    onSaveAsWaypoint(asWaypoint)
                                },
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 46.dp)
                            ) {
                                Icon(
                                    imageVector = BaharIcons.AddLocation,
                                    contentDescription = null,
                                    modifier = Modifier.padding(end = 6.dp)
                                )
                                Text(
                                    text = "حفظ وتسمية في نقاطي",
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }

                        is SelectedMapPoint.SignalSpot -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        selectedPoint = null
                                        onSaveAsWaypoint(asWaypoint)
                                    },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1.25f)
                                        .defaultMinSize(minHeight = 46.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = null,
                                        modifier = Modifier.padding(end = 6.dp)
                                    )
                                    Text(
                                        text = "تسمية وحفظ في نقاطي",
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }

                                OutlinedButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        selectedPoint = null
                                        onDeleteSignalSpot(selection.spot)
                                    },
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = MaterialTheme.colorScheme.error
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(0.85f)
                                        .defaultMinSize(minHeight = 46.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = null,
                                        modifier = Modifier.padding(end = 4.dp)
                                    )
                                    Text(
                                        text = "حذف",
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        is SelectedMapPoint.AiSpot -> {
                            OutlinedButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    selectedPoint = null
                                    onSaveAsWaypoint(asWaypoint)
                                },
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 46.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = null,
                                    modifier = Modifier.padding(end = 6.dp)
                                )
                                Text(
                                    text = "تعديل وتسمية وحفظ في نقاطي",
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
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

        if (showNearestSignalDialog) {
            val boatLat = currentFix?.takeIf { it.latitude != 0.0 || it.longitude != 0.0 }?.latitude
                ?: safeAnchorLat
            val boatLon = currentFix?.takeIf { it.latitude != 0.0 || it.longitude != 0.0 }?.longitude
                ?: safeAnchorLon

            val nearestCandidate = remember(signalSpots, waypoints, boatLat, boatLon) {
                findNearestSignalSpot(
                    boatLat = boatLat,
                    boatLon = boatLon,
                    signalSpots = signalSpots,
                    waypoints = waypoints
                )
            }

            AlertDialog(
                onDismissRequest = { showNearestSignalDialog = false },
                title = {
                    Text(
                        text = "أقرب نقطة تغطية اتصال",
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    if (nearestCandidate == null) {
                        Text(
                            text = "لم تُسجل نقاط تغطية شبكة بعد.\n\nأثناء تسجيل مسار الرحلة، يقوم بحّار تلقائياً بحفظ أماكن التغطية الخلوية كل 60 ثانية أو 250 متراً، كما يمكنك حفظ نقطة تغطية يدوياً من قائمة المزيد.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    } else {
                        val distLabel = if (nearestCandidate.distanceMeters < 1000.0) {
                            "${nearestCandidate.distanceMeters.roundToInt()} متر"
                        } else {
                            "${"%.2f".format(nearestCandidate.distanceMeters / 1852.0)} ميل بحري (${(nearestCandidate.distanceMeters / 1000.0).let { "%.1f".format(it) }} كم)"
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = nearestCandidate.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "المسافة عن القارب: $distLabel",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "الاتجاه بالبوصلة: ${nearestCandidate.bearingDeg.roundToInt()}° · ${nearestCandidate.subtitle}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = nearestCandidate.detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                confirmButton = {
                    if (nearestCandidate != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    showNearestSignalDialog = false
                                    onStartRouteToWaypoint(nearestCandidate.asWaypoint)
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                            ) {
                                Text("على الخريطة", fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    showNearestSignalDialog = false
                                    onNavigateToWaypoint(nearestCandidate.asWaypoint)
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                            ) {
                                Icon(
                                    imageVector = BaharIcons.CompassExplore,
                                    contentDescription = null
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("توجيه بالبوصلة", fontWeight = FontWeight.Bold)
                            }
                        }
                    } else {
                        Button(onClick = { showNearestSignalDialog = false }) {
                            Text("حسناً")
                        }
                    }
                },
                dismissButton = {
                    if (nearestCandidate != null) {
                        TextButton(onClick = { showNearestSignalDialog = false }) {
                            Text("إغلاق")
                        }
                    }
                }
            )
        }
    }
}

@Composable
private fun ToolsChipButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        color = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        contentColor = if (selected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        shape = RoundedCornerShape(10.dp),
        border = if (selected) {
            null
        } else {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        },
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun ToolsActionTile(
    icon: ImageVector,
    label: String,
    active: Boolean,
    isDangerActive: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor = when {
        active && isDangerActive -> MaterialTheme.colorScheme.error
        active -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    val contentColor = when {
        active && isDangerActive -> MaterialTheme.colorScheme.onError
        active -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    Surface(
        color = containerColor,
        contentColor = contentColor,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (active) {
                contentColor.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            }
        ),
        onClick = onClick,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                softWrap = false
            )
        }
    }
}

private const val TAG = "BaharMapScreen"
private const val COASTAL_DEFAULT_ZOOM = 11.0

private fun filterWaypointsForMap(
    waypoints: List<WaypointEntity>,
    filter: MarineMapFilter,
    showSignalSpots: Boolean = true
): List<WaypointEntity> {
    return when (filter) {
        MarineMapFilter.ALL -> if (showSignalSpots) {
            waypoints
        } else {
            waypoints.filter { it.category != WaypointCategory.SIGNAL_COVERAGE }
        }
        MarineMapFilter.FISHING -> waypoints.filter { it.category == WaypointCategory.FISHING_SPOT }
        MarineMapFilter.SHOALS -> waypoints.filter { it.category == WaypointCategory.SHALLOW_SHOAL }
        MarineMapFilter.DANGER -> waypoints.filter {
            it.category == WaypointCategory.HAZARD_REEF || it.category == WaypointCategory.SHALLOW_SHOAL
        }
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
        MarineMapFilter.SHOALS -> zones.filter {
            it.type == MarineZoneType.SHALLOW_SHOAL ||
                (it.type == MarineZoneType.DANGER_REEF && it.source == "overpass" && it.description.contains("عارية"))
        }
        MarineMapFilter.DANGER -> zones.filter {
            it.type == MarineZoneType.DANGER_REEF || it.type == MarineZoneType.SHALLOW_SHOAL
        }
        MarineMapFilter.SIGNAL, MarineMapFilter.TRACKS -> emptyList()
    }
}

private fun ensureMarineOverlayLayers(style: Style) {
    if (style.getImage("bahar_hazard_triangle") == null) {
        style.addImage("bahar_hazard_triangle", createHazardTriangleBitmap(isShoal = false))
    }
    if (style.getImage("bahar_shoal_triangle") == null) {
        style.addImage("bahar_shoal_triangle", createHazardTriangleBitmap(isShoal = true))
    }
    if (style.getImage("bahar_fishing_fish") == null) {
        style.addImage("bahar_fishing_fish", createFishingIconBitmap())
    }

    if (style.getSource("bahar_danger_src") == null) {
        style.addSource(GeoJsonSource("bahar_danger_src", emptyFeatureCollection()))
        style.addLayer(
            FillLayer("bahar_danger_fill", "bahar_danger_src").withProperties(
                PropertyFactory.fillColor("#FFA000"),
                PropertyFactory.fillOpacity(0.45f)
            )
        )
        style.addLayer(
            LineLayer("bahar_danger_stroke", "bahar_danger_src").withProperties(
                PropertyFactory.lineColor("#FF1744"),
                PropertyFactory.lineWidth(3.2f)
            )
        )
    }

    if (style.getSource("bahar_danger_pts_src") == null) {
        style.addSource(GeoJsonSource("bahar_danger_pts_src", emptyFeatureCollection()))
        style.addLayer(
            SymbolLayer("bahar_danger_pts_layer", "bahar_danger_pts_src").withProperties(
                PropertyFactory.iconImage(Expression.get("icon")),
                PropertyFactory.iconAllowOverlap(true),
                PropertyFactory.iconIgnorePlacement(true),
                PropertyFactory.iconSize(0.92f)
            )
        )
    }

    if (style.getImage("bahar_shoal_dot_pattern") == null) {
        style.addImage("bahar_shoal_dot_pattern", createShoalDottedPatternBitmap())
    }
    if (style.getSource("bahar_shoal_src") == null) {
        style.addSource(GeoJsonSource("bahar_shoal_src", emptyFeatureCollection()))
        style.addLayer(
            FillLayer("bahar_shoal_tint", "bahar_shoal_src").withProperties(
                PropertyFactory.fillColor("#FFB300"),
                PropertyFactory.fillOpacity(0.45f)
            )
        )
        style.addLayer(
            FillLayer("bahar_shoal_fill", "bahar_shoal_src").withProperties(
                PropertyFactory.fillPattern("bahar_shoal_dot_pattern"),
                PropertyFactory.fillOpacity(0.75f)
            )
        )
        style.addLayer(
            LineLayer("bahar_shoal_stroke", "bahar_shoal_src").withProperties(
                PropertyFactory.lineColor("#FF1744"),
                PropertyFactory.lineWidth(3.0f),
                PropertyFactory.lineDasharray(arrayOf(1.6f, 1.2f)),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND)
            )
        )
    }

    if (style.getSource("bahar_hotspot_src") == null) {
        style.addSource(GeoJsonSource("bahar_hotspot_src", emptyFeatureCollection()))
        style.addLayer(
            FillLayer("bahar_hotspot_fill", "bahar_hotspot_src").withProperties(
                PropertyFactory.fillColor("#10B981"),
                PropertyFactory.fillOpacity(0.20f)
            )
        )
        style.addLayer(
            LineLayer("bahar_hotspot_stroke", "bahar_hotspot_src").withProperties(
                PropertyFactory.lineColor("#059669"),
                PropertyFactory.lineWidth(1.8f),
                PropertyFactory.lineOpacity(0.65f)
            )
        )
    }

    // 5-Day (120h) Magellan-style Breadcrumb Track: thin, crisp dashed orange trail over dark casing
    // Placed above polygon fills and BELOW danger points, markers, routes, and boat arrow
    if (style.getSource("bahar_breadcrumb_src") == null) {
        style.addSource(GeoJsonSource("bahar_breadcrumb_src", emptyFeatureCollection()))
        style.addLayer(
            LineLayer("bahar_breadcrumb_casing", "bahar_breadcrumb_src").withProperties(
                PropertyFactory.lineColor("#0F172A"),
                PropertyFactory.lineWidth(3.0f),
                PropertyFactory.lineOpacity(0.42f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
        style.addLayer(
            LineLayer("bahar_breadcrumb_line", "bahar_breadcrumb_src").withProperties(
                PropertyFactory.lineColor("#FB923C"),
                PropertyFactory.lineWidth(2.0f),
                PropertyFactory.lineOpacity(0.92f),
                PropertyFactory.lineDasharray(arrayOf(3.0f, 1.8f)),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }

    if (style.getSource("bahar_ai_spots_src") == null) {
        style.addSource(GeoJsonSource("bahar_ai_spots_src", emptyFeatureCollection()))
        style.addLayer(
            CircleLayer("bahar_ai_spots_halo", "bahar_ai_spots_src").withProperties(
                PropertyFactory.circleColor("#10B981"),
                PropertyFactory.circleOpacity(0.25f),
                PropertyFactory.circleRadius(10.0f),
                PropertyFactory.circleStrokeColor("#FDE047"),
                PropertyFactory.circleStrokeWidth(1.3f)
            )
        )
        style.addLayer(
            CircleLayer("bahar_ai_spots_core", "bahar_ai_spots_src").withProperties(
                PropertyFactory.circleColor("#10B981"),
                PropertyFactory.circleRadius(3.6f),
                PropertyFactory.circleStrokeColor("#FFFFFF"),
                PropertyFactory.circleStrokeWidth(1.1f)
            )
        )
        style.addLayer(
            SymbolLayer("bahar_ai_spots_fish", "bahar_ai_spots_src").withProperties(
                PropertyFactory.iconImage("bahar_fishing_fish"),
                PropertyFactory.iconAllowOverlap(true),
                PropertyFactory.iconIgnorePlacement(true),
                PropertyFactory.iconSize(0.88f)
            )
        )
    }

    if (style.getImage("bahar_sig_strong") == null) {
        style.addImage("bahar_sig_strong", createSignalIconBitmap(0xFF16A34A.toInt(), 3))
    }
    if (style.getImage("bahar_sig_medium") == null) {
        style.addImage("bahar_sig_medium", createSignalIconBitmap(0xFF84CC16.toInt(), 2))
    }
    if (style.getImage("bahar_sig_weak") == null) {
        style.addImage("bahar_sig_weak", createSignalIconBitmap(0xFFFACC15.toInt(), 1))
    }

    if (style.getSource("bahar_signal_spots_src") == null) {
        style.addSource(GeoJsonSource("bahar_signal_spots_src", emptyFeatureCollection()))
        style.addLayer(
            SymbolLayer("bahar_sig_layer_weak", "bahar_signal_spots_src")
                .withProperties(
                    PropertyFactory.iconImage("bahar_sig_weak"),
                    PropertyFactory.iconOpacity(0.75f),
                    PropertyFactory.iconAllowOverlap(true),
                    PropertyFactory.iconIgnorePlacement(true),
                    PropertyFactory.iconSize(0.92f)
                )
                .withFilter(Expression.eq(Expression.get("level"), Expression.literal("WEAK")))
        )
        style.addLayer(
            SymbolLayer("bahar_sig_layer_medium", "bahar_signal_spots_src")
                .withProperties(
                    PropertyFactory.iconImage("bahar_sig_medium"),
                    PropertyFactory.iconOpacity(0.75f),
                    PropertyFactory.iconAllowOverlap(true),
                    PropertyFactory.iconIgnorePlacement(true),
                    PropertyFactory.iconSize(0.96f)
                )
                .withFilter(Expression.eq(Expression.get("level"), Expression.literal("MEDIUM")))
        )
        style.addLayer(
            SymbolLayer("bahar_sig_layer_strong", "bahar_signal_spots_src")
                .withProperties(
                    PropertyFactory.iconImage("bahar_sig_strong"),
                    PropertyFactory.iconOpacity(0.75f),
                    PropertyFactory.iconAllowOverlap(true),
                    PropertyFactory.iconIgnorePlacement(true),
                    PropertyFactory.iconSize(1.0f)
                )
                .withFilter(Expression.eq(Expression.get("level"), Expression.literal("STRONG")))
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

    if (style.getSource("bahar_focused_track_src") == null) {
        style.addSource(GeoJsonSource("bahar_focused_track_src", emptyFeatureCollection()))
        style.addLayer(
            LineLayer("bahar_focused_track_glow", "bahar_focused_track_src").withProperties(
                PropertyFactory.lineColor("#0F172A"),
                PropertyFactory.lineWidth(8.5f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
        style.addLayer(
            LineLayer("bahar_focused_track_line", "bahar_focused_track_src").withProperties(
                PropertyFactory.lineColor("#FACC15"),
                PropertyFactory.lineWidth(4.8f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }

    if (style.getSource("bahar_focused_pin_src") == null) {
        style.addSource(GeoJsonSource("bahar_focused_pin_src", emptyFeatureCollection()))
        style.addLayer(
            CircleLayer("bahar_focused_pin_circle", "bahar_focused_pin_src").withProperties(
                PropertyFactory.circleColor("#FACC15"),
                PropertyFactory.circleRadius(4.4f),
                PropertyFactory.circleStrokeColor("#0F172A"),
                PropertyFactory.circleStrokeWidth(1.5f)
            )
        )
    }

    if (style.getSource("bahar_route_src") == null) {
        style.addSource(GeoJsonSource("bahar_route_src", emptyFeatureCollection()))
        style.addLayer(
            LineLayer("bahar_route_line", "bahar_route_src").withProperties(
                PropertyFactory.lineColor("#22D3EE"),
                PropertyFactory.lineWidth(4.5f),
                PropertyFactory.lineDasharray(arrayOf(2.4f, 1.6f)),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }

    if (style.getSource("bahar_route_targets_src") == null) {
        style.addSource(GeoJsonSource("bahar_route_targets_src", emptyFeatureCollection()))
        style.addLayer(
            CircleLayer("bahar_route_targets_circle", "bahar_route_targets_src").withProperties(
                PropertyFactory.circleColor("#06B6D4"),
                PropertyFactory.circleRadius(4.2f),
                PropertyFactory.circleStrokeColor("#FFFFFF"),
                PropertyFactory.circleStrokeWidth(1.4f)
            )
        )
    }

    if (style.getImage("bahar_boat_arrow") == null) {
        style.addImage("bahar_boat_arrow", createBoatNavigationArrowBitmap())
    }
    if (style.getSource("bahar_boat_src") == null) {
        style.addSource(GeoJsonSource("bahar_boat_src", emptyFeatureCollection()))
        style.addLayer(
            LineLayer("bahar_boat_heading_line", "bahar_boat_src")
                .withFilter(Expression.eq(Expression.get("kind"), Expression.literal("heading_line")))
                .withProperties(
                    PropertyFactory.lineColor("#FACC15"),
                    PropertyFactory.lineWidth(3.0f),
                    PropertyFactory.lineCap(Property.LINE_CAP_ROUND)
                )
        )
        style.addLayer(
            SymbolLayer("bahar_boat_arrow_layer", "bahar_boat_src")
                .withFilter(Expression.eq(Expression.get("kind"), Expression.literal("boat")))
                .withProperties(
                    PropertyFactory.iconImage("bahar_boat_arrow"),
                    PropertyFactory.iconSize(0.55f),
                    PropertyFactory.iconAllowOverlap(true),
                    PropertyFactory.iconIgnorePlacement(true),
                    PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
                    PropertyFactory.iconPitchAlignment(Property.ICON_PITCH_ALIGNMENT_MAP),
                    PropertyFactory.iconRotate(Expression.get("bearing"))
                )
        )
    }

    MapRulerHelper.ensureLayers(style)
    CrosshairRouteHelper.ensureLayers(style)
}

private fun updateMarineGeoJsonSources(
    style: Style,
    filter: MarineMapFilter,
    showSignalSpots: Boolean,
    waypoints: List<WaypointEntity>,
    marineZones: List<MarineZoneEntity>,
    signalSpots: List<SignalSpotEntity>,
    trackPoints: List<TrackPointEntity>,
    recommendedSpots: List<RecommendedFishingSpot>,
    focusedTripHighlight: FocusedTripHighlight?
) {
    val visibleZones = filterZonesForMap(marineZones, filter)
    val visibleWaypoints = filterWaypointsForMap(waypoints, filter, showSignalSpots)

    val dangerFeatures = mutableListOf<JSONObject>()
    val dangerPointFeatures = mutableListOf<JSONObject>()
    for (z in visibleZones) {
        if (z.type == MarineZoneType.DANGER_REEF) {
            dangerFeatures.add(zonePolygonFeature(z))
            if (z.source == "overpass") {
                val iconName = if (z.description.contains("عارية")) {
                    "bahar_shoal_triangle"
                } else {
                    "bahar_hazard_triangle"
                }
                dangerPointFeatures.add(
                    JSONObject().apply {
                        put("type", "Feature")
                        put("properties", JSONObject().apply {
                            put("zoneId", z.id)
                            put("icon", iconName)
                        })
                        put("geometry", JSONObject().apply {
                            put("type", "Point")
                            put("coordinates", JSONArray().put(z.longitude).put(z.latitude))
                        })
                    }
                )
            }
        }
    }
    for (wp in visibleWaypoints) {
        if (wp.category == WaypointCategory.HAZARD_REEF) {
            dangerFeatures.add(circlePolygonFeature(wp.latitude, wp.longitude, 180.0, wpId = wp.id))
        }
    }
    (style.getSource("bahar_danger_src") as? GeoJsonSource)
        ?.setGeoJson(wrapFeatures(dangerFeatures))
    (style.getSource("bahar_danger_pts_src") as? GeoJsonSource)
        ?.setGeoJson(wrapFeatures(dangerPointFeatures))

    val shoalFeatures = mutableListOf<JSONObject>()
    for (z in visibleZones) {
        if (z.type == MarineZoneType.SHALLOW_SHOAL) {
            shoalFeatures.add(zonePolygonFeature(z))
        }
    }
    for (wp in visibleWaypoints) {
        if (wp.category == WaypointCategory.SHALLOW_SHOAL) {
            shoalFeatures.add(circlePolygonFeature(wp.latitude, wp.longitude, 180.0, wpId = wp.id))
        }
    }
    (style.getSource("bahar_shoal_src") as? GeoJsonSource)
        ?.setGeoJson(wrapFeatures(shoalFeatures))

    val hotspotFeatures = mutableListOf<JSONObject>()
    for (z in visibleZones) {
        if (z.type == MarineZoneType.FISHING_HOTSPOT) {
            val effectiveRadius = if (z.source == "dashboard") maxOf(z.radiusMeters, 1500.0) else z.radiusMeters
            hotspotFeatures.add(circlePolygonFeature(z.latitude, z.longitude, effectiveRadius, zoneId = z.id))
        }
    }
    for (wp in visibleWaypoints) {
        if (wp.category == WaypointCategory.FISHING_SPOT) {
            hotspotFeatures.add(circlePolygonFeature(wp.latitude, wp.longitude, 150.0, wpId = wp.id))
        }
    }
    (style.getSource("bahar_hotspot_src") as? GeoJsonSource)
        ?.setGeoJson(wrapFeatures(hotspotFeatures))

    // AI top 3 spots highlight points
    val showAi = filter == MarineMapFilter.ALL || filter == MarineMapFilter.FISHING
    val aiSpotFeatures = if (showAi) {
        recommendedSpots.map { spot ->
            JSONObject().apply {
                put("type", "Feature")
                put("geometry", JSONObject().apply {
                    put("type", "Point")
                    put("coordinates", JSONArray().put(spot.longitude).put(spot.latitude))
                })
            }
        }
    } else {
        emptyList()
    }
    (style.getSource("bahar_ai_spots_src") as? GeoJsonSource)
        ?.setGeoJson(wrapFeatures(aiSpotFeatures))

    // Auto Signal Coverage Map spots (compact signal tower icon at 75% opacity, toggleable via filter)
    val showSignals = filter == MarineMapFilter.SIGNAL || (filter == MarineMapFilter.ALL && showSignalSpots)
    val signalFeatures = if (showSignals) {
        signalSpots.map { spot ->
            JSONObject().apply {
                put("type", "Feature")
                put("properties", JSONObject().apply {
                    put("level", spot.signalLevel.name)
                    put("spotId", spot.id)
                })
                put("geometry", JSONObject().apply {
                    put("type", "Point")
                    put("coordinates", JSONArray().put(spot.longitude).put(spot.latitude))
                })
            }
        }
    } else {
        emptyList()
    }
    (style.getSource("bahar_signal_spots_src") as? GeoJsonSource)
        ?.setGeoJson(wrapFeatures(signalFeatures))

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

    val focusedTrackFeatures = mutableListOf<JSONObject>()
    val focusedPinFeatures = mutableListOf<JSONObject>()
    if (focusedTripHighlight != null) {
        val validPts = focusedTripHighlight.trackPoints.filter { it.latitude != 0.0 || it.longitude != 0.0 }
        if (validPts.size >= 2) {
            val coords = JSONArray()
            for (p in validPts) {
                coords.put(JSONArray().put(p.longitude).put(p.latitude))
            }
            focusedTrackFeatures.add(
                JSONObject().apply {
                    put("type", "Feature")
                    put("geometry", JSONObject().apply {
                        put("type", "LineString")
                        put("coordinates", coords)
                    })
                }
            )
            focusedPinFeatures.add(
                JSONObject().apply {
                    put("type", "Feature")
                    put("geometry", JSONObject().apply {
                        put("type", "Point")
                        put("coordinates", JSONArray().put(validPts.first().longitude).put(validPts.first().latitude))
                    })
                }
            )
            focusedPinFeatures.add(
                JSONObject().apply {
                    put("type", "Feature")
                    put("geometry", JSONObject().apply {
                        put("type", "Point")
                        put("coordinates", JSONArray().put(validPts.last().longitude).put(validPts.last().latitude))
                    })
                }
            )
        } else if (focusedTripHighlight.latitude != 0.0 || focusedTripHighlight.longitude != 0.0) {
            focusedPinFeatures.add(
                JSONObject().apply {
                    put("type", "Feature")
                    put("geometry", JSONObject().apply {
                        put("type", "Point")
                        put("coordinates", JSONArray().put(focusedTripHighlight.longitude).put(focusedTripHighlight.latitude))
                    })
                }
            )
        }
    }
    (style.getSource("bahar_focused_track_src") as? GeoJsonSource)
        ?.setGeoJson(wrapFeatures(focusedTrackFeatures))
    (style.getSource("bahar_focused_pin_src") as? GeoJsonSource)
        ?.setGeoJson(wrapFeatures(focusedPinFeatures))
}

private fun updateRouteGeoJsonSource(
    style: Style,
    currentFix: MarineLocationFix?,
    activeRouteState: ActiveRouteState
) {
    val remainingTargets = activeRouteState.remainingWaypoints
    val routeFeatures = mutableListOf<JSONObject>()
    val routeTargetFeatures = mutableListOf<JSONObject>()
    if (remainingTargets.isNotEmpty()) {
        val lineCoords = JSONArray()
        if (currentFix != null && (currentFix.latitude != 0.0 || currentFix.longitude != 0.0)) {
            lineCoords.put(JSONArray().put(currentFix.longitude).put(currentFix.latitude))
        } else if (activeRouteState.currentLegStartLat != null && activeRouteState.currentLegStartLon != null) {
            lineCoords.put(JSONArray().put(activeRouteState.currentLegStartLon).put(activeRouteState.currentLegStartLat))
        }
        for (wp in remainingTargets) {
            lineCoords.put(JSONArray().put(wp.longitude).put(wp.latitude))
            routeTargetFeatures.add(
                JSONObject().apply {
                    put("type", "Feature")
                    put("geometry", JSONObject().apply {
                        put("type", "Point")
                        put("coordinates", JSONArray().put(wp.longitude).put(wp.latitude))
                    })
                }
            )
        }
        if (lineCoords.length() >= 2) {
            routeFeatures.add(
                JSONObject().apply {
                    put("type", "Feature")
                    put("geometry", JSONObject().apply {
                        put("type", "LineString")
                        put("coordinates", lineCoords)
                    })
                }
            )
        }
    }
    (style.getSource("bahar_route_src") as? GeoJsonSource)
        ?.setGeoJson(wrapFeatures(routeFeatures))
    (style.getSource("bahar_route_targets_src") as? GeoJsonSource)
        ?.setGeoJson(wrapFeatures(routeTargetFeatures))
}

private fun updateBoatGeoJsonSource(
    style: Style,
    boatLat: Double,
    boatLon: Double,
    headingDeg: Float
) {
    val (aheadLat, aheadLon) = MarineNavigationMath.projectPoint(
        lat = boatLat,
        lon = boatLon,
        bearingDeg = headingDeg,
        distanceMeters = MarineNavigationMath.HEADING_VECTOR_METERS
    )
    val boatFeatures = listOf(
        JSONObject().apply {
            put("type", "Feature")
            put("properties", JSONObject().apply {
                put("kind", "boat")
                put("bearing", headingDeg.toDouble())
            })
            put("geometry", JSONObject().apply {
                put("type", "Point")
                put("coordinates", JSONArray().put(boatLon).put(boatLat))
            })
        },
        JSONObject().apply {
            put("type", "Feature")
            put("properties", JSONObject().apply {
                put("kind", "heading_line")
            })
            put("geometry", JSONObject().apply {
                put("type", "LineString")
                put("coordinates", JSONArray()
                    .put(JSONArray().put(boatLon).put(boatLat))
                    .put(JSONArray().put(aheadLon).put(aheadLat))
                )
            })
        }
    )
    (style.getSource("bahar_boat_src") as? GeoJsonSource)
        ?.setGeoJson(wrapFeatures(boatFeatures))
}

private class BoatArrowMotionState {
    private var hasInitialized = false
    private var smoothedLat = 0.0
    private var smoothedLon = 0.0
    private var renderedLat = 0.0
    private var renderedLon = 0.0
    private var renderedBearing = 0f
    private var lastMotionUpdateWallMs = 0L
    private var animator: ValueAnimator? = null

    fun snapTo(lat: Double, lon: Double, bearingDeg: Float) {
        stopAnimator()
        hasInitialized = true
        smoothedLat = lat
        smoothedLon = lon
        renderedLat = lat
        renderedLon = lon
        renderedBearing = ((bearingDeg % 360f) + 360f) % 360f
        lastMotionUpdateWallMs = System.currentTimeMillis()
    }

    fun animateToward(
        rawLat: Double,
        rawLon: Double,
        speedKnots: Double,
        targetHeadingDeg: Float,
        onFrame: (lat: Double, lon: Double, bearingDeg: Float) -> Unit
    ) {
        val nowWallMs = System.currentTimeMillis()
        val normHeading = ((targetHeadingDeg % 360f) + 360f) % 360f
        if (!hasInitialized || (lastMotionUpdateWallMs > 0L && nowWallMs - lastMotionUpdateWallMs > 4_500L)) {
            snapTo(rawLat, rawLon, normHeading)
            onFrame(renderedLat, renderedLon, renderedBearing)
            return
        }
        lastMotionUpdateWallMs = nowWallMs

        val speedKmh = speedKnots * 1.852
        val distToRawMeters = OfflineGpsEngine.distanceMeters(smoothedLat, smoothedLon, rawLat, rawLon)

        // Deadband: If speed < 0.8 km/h and location change < 2.5 meters,
        // lock the arrow firmly in place to suppress natural GPS jitter when stationary or anchored.
        val isStationaryDeadband = speedKmh < 0.8 && distToRawMeters < 2.5

        if (!isStationaryDeadband) {
            smoothedLat = rawLat
            smoothedLon = rawLon
        }

        val startLat = renderedLat
        val startLon = renderedLon
        val startBearing = renderedBearing
        val endLat = smoothedLat
        val endLon = smoothedLon
        val deltaBearing = ((normHeading - startBearing + 540f) % 360f) - 180f

        val posDistM = OfflineGpsEngine.distanceMeters(startLat, startLon, endLat, endLon)

        // If deadband is active, position does not move; only update bearing if compass rotated
        if (isStationaryDeadband) {
            if (abs(deltaBearing) < 1.0f) {
                return
            }
            // Rotate arrow in place smoothly without changing coordinates
            animator?.cancel()
            var lastEmitMs = 0L
            animator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 350L
                interpolator = LinearInterpolator()
                addUpdateListener { va ->
                    val frac = (va.animatedValue as Float).coerceIn(0f, 1f)
                    val now = System.currentTimeMillis()
                    if (frac < 1f && now - lastEmitMs < 20L) return@addUpdateListener
                    lastEmitMs = now

                    val curBearing = ((startBearing + deltaBearing * frac) % 360f + 360f) % 360f
                    renderedBearing = curBearing
                    onFrame(startLat, startLon, curBearing)
                }
                start()
            }
            return
        }

        // If returning from a larger displacement (> 150m), snap immediately without cross-map teleport animation
        if (posDistM > 150.0) {
            snapTo(endLat, endLon, normHeading)
            onFrame(renderedLat, renderedLon, renderedBearing)
            return
        }

        // When moving (> 2.5 meters or active motion), glide smoothly via ValueAnimator (LinearInterpolator, 900ms)
        if (posDistM < 0.15 && abs(deltaBearing) < 0.8f) {
            return
        }

        animator?.cancel()
        var lastEmitMs = 0L
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 900L
            interpolator = LinearInterpolator()
            addUpdateListener { va ->
                val frac = (va.animatedValue as Float).coerceIn(0f, 1f)
                val now = System.currentTimeMillis()
                if (frac < 1f && now - lastEmitMs < 20L) return@addUpdateListener
                lastEmitMs = now

                val curLat = startLat + (endLat - startLat) * frac
                val curLon = startLon + (endLon - startLon) * frac
                val curBearing = ((startBearing + deltaBearing * frac) % 360f + 360f) % 360f
                renderedLat = curLat
                renderedLon = curLon
                renderedBearing = curBearing
                onFrame(curLat, curLon, curBearing)
            }
            start()
        }
    }

    fun stopAnimator() {
        animator?.cancel()
        animator = null
    }
}

private fun zonePolygonFeature(zone: MarineZoneEntity): JSONObject {
    if (zone.polygonCoordsJson.isNotBlank()) {
        val parsedRing = runCatching {
            val arr = JSONArray(zone.polygonCoordsJson)
            if (arr.length() >= 4) arr else null
        }.getOrNull()
        if (parsedRing != null) {
            return JSONObject().apply {
                put("type", "Feature")
                put("properties", JSONObject().put("zoneId", zone.id))
                put("geometry", JSONObject().apply {
                    put("type", "Polygon")
                    put("coordinates", JSONArray().put(parsedRing))
                })
            }
        }
    }
    return circlePolygonFeature(zone.latitude, zone.longitude, zone.radiusMeters, zoneId = zone.id)
}

private fun circlePolygonFeature(
    lat: Double,
    lon: Double,
    radiusMeters: Double,
    zoneId: String? = null,
    wpId: Long? = null
): JSONObject {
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
        if (!zoneId.isNullOrBlank() || wpId != null) {
            put("properties", JSONObject().apply {
                if (!zoneId.isNullOrBlank()) put("zoneId", zoneId)
                if (wpId != null) put("wpId", wpId)
            })
        }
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

private fun findNearestSignalSpot(
    boatLat: Double,
    boatLon: Double,
    signalSpots: List<SignalSpotEntity>,
    waypoints: List<WaypointEntity>
): NearestSignalCandidate? {
    val candidates = mutableListOf<NearestSignalCandidate>()

    for (spot in signalSpots) {
        val dist = OfflineGpsEngine.distanceMeters(boatLat, boatLon, spot.latitude, spot.longitude)
        val brg = OfflineGpsEngine.bearingDegrees(boatLat, boatLon, spot.latitude, spot.longitude)
        val dateStr = SimpleDateFormat("dd/MM HH:mm", Locale.US).format(Date(spot.timestampMs))
        val detailStr = "إشارة ${spot.signalLevel.labelAr} (${spot.networkType.labelAr}) · رُصدت تلقائياً في $dateStr"
        candidates.add(
            NearestSignalCandidate(
                title = "تغطية ${spot.networkType.labelAr} (${spot.signalLevel.labelAr})",
                subtitle = "شبكة ${spot.networkType.labelAr}",
                detail = detailStr,
                latitude = spot.latitude,
                longitude = spot.longitude,
                distanceMeters = dist,
                bearingDeg = brg,
                asWaypoint = WaypointEntity(
                    name = "تغطية ${spot.networkType.labelAr} (${spot.signalLevel.labelAr})",
                    latitude = spot.latitude,
                    longitude = spot.longitude,
                    category = WaypointCategory.SIGNAL_COVERAGE,
                    notes = detailStr
                )
            )
        )
    }

    for (wp in waypoints) {
        if (wp.category == WaypointCategory.SIGNAL_COVERAGE) {
            val dist = OfflineGpsEngine.distanceMeters(boatLat, boatLon, wp.latitude, wp.longitude)
            val brg = OfflineGpsEngine.bearingDegrees(boatLat, boatLon, wp.latitude, wp.longitude)
            candidates.add(
                NearestSignalCandidate(
                    title = wp.name,
                    subtitle = "نقطة اتصال محفوظة",
                    detail = wp.notes.ifBlank { "نقطة تغطية اتصال محفوظة يدوياً" },
                    latitude = wp.latitude,
                    longitude = wp.longitude,
                    distanceMeters = dist,
                    bearingDeg = brg,
                    asWaypoint = wp
                )
            )
        }
    }

    return candidates.minByOrNull { it.distanceMeters }
}

private fun createSignalIconBitmap(fillColorInt: Int, barsCount: Int): Bitmap {
    // 45% smaller compact cellular tower icon (~32px) with 75% alpha
    val size = 32
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val cx = size / 2f
    val cy = size / 2f

    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(191, 255, 255, 255)
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, 14f, borderPaint)

    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(
            191,
            android.graphics.Color.red(fillColorInt),
            android.graphics.Color.green(fillColorInt),
            android.graphics.Color.blue(fillColorInt)
        )
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, 12f, bgPaint)

    val barColor = if (barsCount == 1) android.graphics.Color.argb(215, 30, 41, 59) else android.graphics.Color.argb(230, 255, 255, 255)
    val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = barColor
        style = Paint.Style.FILL
    }
    val inactivePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (barsCount == 1) android.graphics.Color.argb(110, 100, 116, 139) else android.graphics.Color.argb(80, 255, 255, 255)
        style = Paint.Style.FILL
    }

    val barWidth = 3.2f
    val gap = 2.0f
    val startX = cx - ((3 * barWidth + 2 * gap) / 2f)
    val baseBottom = cy + 6f
    val heights = floatArrayOf(5f, 8.5f, 12.5f)
    for (i in 0 until 3) {
        val left = startX + i * (barWidth + gap)
        val top = baseBottom - heights[i]
        val rect = RectF(left, top, left + barWidth, baseBottom)
        canvas.drawRoundRect(rect, 1.2f, 1.2f, if (i < barsCount) barPaint else inactivePaint)
    }

    return bmp
}

private fun createFishingIconBitmap(): Bitmap {
    // Compact 42x42 emerald green fish badge (45% smaller than default markers)
    val size = 42
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val cx = size / 2f
    val cy = size / 2f

    val outerWhite = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, 18.5f, outerWhite)

    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#059669")
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, 16.2f, fillPaint)

    // Crisp white fish silhouette pointing right
    val fishPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.FILL
    }
    val fishBody = AndroidPath().apply {
        moveTo(cx + 10.5f, cy)
        quadTo(cx + 2f, cy - 7.5f, cx - 5.5f, cy - 1.5f)
        lineTo(cx - 10.5f, cy - 5.5f)
        lineTo(cx - 8.5f, cy)
        lineTo(cx - 10.5f, cy + 5.5f)
        lineTo(cx - 5.5f, cy + 1.5f)
        quadTo(cx + 2f, cy + 7.5f, cx + 10.5f, cy)
        close()
    }
    canvas.drawPath(fishBody, fishPaint)

    val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#064E3B")
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx + 5.5f, cy - 1.2f, 1.3f, eyePaint)

    return bmp
}

private fun createHazardTriangleBitmap(isShoal: Boolean): Bitmap {
    // Compact 42x42 crisp red/orange warning triangle (45% smaller)
    val size = 42
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val cx = size / 2f

    val triangle = AndroidPath().apply {
        moveTo(cx, 5f)
        lineTo(size - 5f, size - 6f)
        lineTo(5f, size - 6f)
        close()
    }

    val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 5.5f
        strokeJoin = Paint.Join.ROUND
    }
    canvas.drawPath(triangle, haloPaint)

    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isShoal) {
            android.graphics.Color.parseColor("#F97316")
        } else {
            android.graphics.Color.parseColor("#EF4444")
        }
        style = Paint.Style.FILL
    }
    canvas.drawPath(triangle, fillPaint)

    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isShoal) {
            android.graphics.Color.parseColor("#DC2626")
        } else {
            android.graphics.Color.parseColor("#991B1B")
        }
        style = Paint.Style.STROKE
        strokeWidth = 2.4f
        strokeJoin = Paint.Join.ROUND
    }
    canvas.drawPath(triangle, strokePaint)

    val bangPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.FILL
        strokeWidth = 2.6f
        strokeCap = Paint.Cap.ROUND
    }
    canvas.drawLine(cx, 15.5f, cx, 25f, bangPaint)
    canvas.drawCircle(cx, 29.8f, 1.7f, bangPaint)

    return bmp
}

private fun createPortAnchorBitmap(): Bitmap {
    val size = 42
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val cx = size / 2f
    val cy = size / 2f

    val outerWhite = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, 18.5f, outerWhite)

    val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#0284C7")
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, 16.2f, bg)

    val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 2.6f
        strokeCap = Paint.Cap.ROUND
    }
    canvas.drawCircle(cx, cy - 6.5f, 2.8f, iconPaint)
    canvas.drawLine(cx, cy - 3.5f, cx, cy + 8.5f, iconPaint)
    canvas.drawLine(cx - 5.5f, cy - 0.5f, cx + 5.5f, cy - 0.5f, iconPaint)
    val arc = RectF(cx - 7.5f, cy - 1f, cx + 7.5f, cy + 9f)
    canvas.drawArc(arc, 15f, 150f, false, iconPaint)

    return bmp
}

private fun createShoalDottedPatternBitmap(): Bitmap {
    val size = 48
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)

    // Subtle warm yellow wash so shoals stand out cleanly on satellite & ocean maps
    canvas.drawColor(android.graphics.Color.argb(42, 250, 204, 21))

    val orangeDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(215, 249, 115, 22)
        style = Paint.Style.FILL
    }
    val yellowDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(235, 253, 224, 71)
        style = Paint.Style.FILL
    }

    // Staggered nautical stipple dots for shallow / shoal areas
    val step = 16f
    var row = 0
    var y = 6f
    while (y < size) {
        val xOffset = if (row % 2 == 0) 6f else 14f
        var x = xOffset
        while (x < size) {
            canvas.drawCircle(x, y, 2.7f, orangeDotPaint)
            canvas.drawCircle(x, y, 1.4f, yellowDotPaint)
            x += step
        }
        y += 12f
        row++
    }
    return bmp
}

private fun createBoatNavigationArrowBitmap(): Bitmap {
    val size = 88
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val cx = size / 2f

    // Crisp marine navigation arrowhead pointing North (0 deg)
    val arrowPath = AndroidPath().apply {
        moveTo(cx, 8f)           // Bow tip
        lineTo(cx + 26f, 74f)    // Starboard stern wing
        lineTo(cx, 58f)          // Center stern notch
        lineTo(cx - 26f, 74f)    // Port stern wing
        close()
    }

    // Outer white halo for dark satellite/ocean backgrounds
    val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 9.5f
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    canvas.drawPath(arrowPath, haloPaint)

    // Dark slate outline for bright Magellan daylight backgrounds
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#0F172A")
        style = Paint.Style.STROKE
        strokeWidth = 4.6f
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    canvas.drawPath(arrowPath, borderPaint)

    // Vibrant orange-red fill
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#EF4444")
        style = Paint.Style.FILL
    }
    canvas.drawPath(arrowPath, fillPaint)

    // Port-side amber highlight facet for crisp plotter readability
    val leftFacet = AndroidPath().apply {
        moveTo(cx, 12f)
        lineTo(cx, 56f)
        lineTo(cx - 22f, 70f)
        close()
    }
    val facetPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#F97316")
        style = Paint.Style.FILL
    }
    canvas.drawPath(leftFacet, facetPaint)

    return bmp
}
