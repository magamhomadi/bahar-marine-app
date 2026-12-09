package com.bahar.navigation

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.bahar.navigation.ai.FishingScoringEngine
import com.bahar.navigation.ai.GeminiMarineAdvisor
import com.bahar.navigation.ai.OfflineAiRecommendation
import com.bahar.navigation.audio.VoiceNoteRecorder
import com.bahar.navigation.data.GpxAndMapExporter
import com.bahar.navigation.data.MapSnapshotDestination
import com.bahar.navigation.data.MapSnapshotExportRequest
import com.bahar.navigation.data.MarineEnvironmentRepository
import com.bahar.navigation.data.SnapshotPointLabel
import com.bahar.navigation.data.local.AppDatabase
import com.bahar.navigation.data.local.CatchAbundance
import com.bahar.navigation.data.local.FishingLogEntity
import com.bahar.navigation.data.local.FishingMethod
import com.bahar.navigation.data.local.SignalSpotEntity
import com.bahar.navigation.data.local.WaypointCategory
import com.bahar.navigation.data.local.WaypointEntity
import com.bahar.navigation.license.SubscriptionManager
import com.bahar.navigation.location.ActiveFamilySafetyTrip
import com.bahar.navigation.location.ActiveNavigationHolder
import com.bahar.navigation.location.CompassReading
import com.bahar.navigation.location.CoordinateUtils
import com.bahar.navigation.location.FamilyContact
import com.bahar.navigation.location.FamilySafetyManager
import com.bahar.navigation.location.FamilySafetyProfile
import com.bahar.navigation.location.HazardProximityAlert
import com.bahar.navigation.location.HazardProximityMonitor
import com.bahar.navigation.location.MarineCompassEngine
import com.bahar.navigation.location.MarineLocationFix
import com.bahar.navigation.location.NavigationBannerAlert
import com.bahar.navigation.location.NavigationSafetyAlertManager
import com.bahar.navigation.location.OfflineGpsEngine
import com.bahar.navigation.location.SignalMonitorEngine
import com.bahar.navigation.location.TripComputer
import com.bahar.navigation.maps.AutoOfflineCoastalCacheManager
import com.bahar.navigation.maps.MapLibreNetworkConfig
import com.bahar.navigation.maps.OfflineMapManager
import com.bahar.navigation.nearby.MarineSharePacketType
import com.bahar.navigation.nearby.NearbyBoatShareManager
import com.bahar.navigation.nearby.SharedMarinePacket
import com.bahar.navigation.service.TrackRecordingService
import com.bahar.navigation.ui.components.BaharIcons
import com.bahar.navigation.ui.components.CoordinateFormatSettingsDialog
import com.bahar.navigation.ui.components.FamilyMessageDispatchDialog
import com.bahar.navigation.ui.components.FamilySafetySettingsDialog
import com.bahar.navigation.ui.components.ManualCoordinateInputDialog
import com.bahar.navigation.ui.components.MapDownloadSettingsDialog
import com.bahar.navigation.ui.components.NearbyShareDialog
import com.bahar.navigation.ui.components.QuickCatchLogDialog
import com.bahar.navigation.ui.components.ShareAndExportDialog
import com.bahar.navigation.ui.components.SmartMarineAdvisorSheet
import com.bahar.navigation.ui.components.TripSetupDialog
import com.bahar.navigation.ui.components.UpgradeGateDialog
import com.bahar.navigation.ui.components.WaypointDeleteConfirmDialog
import com.bahar.navigation.ui.components.WaypointEditorDialog
import com.bahar.navigation.ui.screens.CompassNavigationScreen
import com.bahar.navigation.ui.screens.MapLibreScreen
import com.bahar.navigation.ui.screens.MarineMapFilter
import com.bahar.navigation.ui.screens.OfflineMapsScreen
import com.bahar.navigation.ui.theme.BaharTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

enum class BaharViewMode(val labelAr: String) {
    MAP("الخريطة"),
    COMPASS("البوصلة"),
    WAYPOINTS("نقاطي"),
    OFFLINE_MAPS("الساحل")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        MapLibreNetworkConfig.ensureConfigured(this)
        CoordinateUtils.init(this)
        TripComputer.init(this)

        val db = AppDatabase.getInstance(this)
        val subscriptionManager = SubscriptionManager(this)
        val gpsEngine = OfflineGpsEngine(this)
        val compassEngine = MarineCompassEngine(this)
        val hazardMonitor = HazardProximityMonitor(this)
        val safetyAlertManager = NavigationSafetyAlertManager(this)
        val offlineMapManager = OfflineMapManager(this)
        val autoCacheManager = AutoOfflineCoastalCacheManager(this)
        val environmentRepo = MarineEnvironmentRepository(this)
        val voiceRecorder = VoiceNoteRecorder(this)
        val geminiAdvisor = GeminiMarineAdvisor(this)
        val signalMonitor = SignalMonitorEngine(this)
        val familySafetyManager = FamilySafetyManager(this)

        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                BaharRootApp(
                    db = db,
                    subscriptionManager = subscriptionManager,
                    gpsEngine = gpsEngine,
                    compassEngine = compassEngine,
                    hazardMonitor = hazardMonitor,
                    safetyAlertManager = safetyAlertManager,
                    offlineMapManager = offlineMapManager,
                    autoCacheManager = autoCacheManager,
                    environmentRepo = environmentRepo,
                    voiceRecorder = voiceRecorder,
                    geminiAdvisor = geminiAdvisor,
                    signalMonitor = signalMonitor,
                    familySafetyManager = familySafetyManager,
                    onStartTrackService = { title ->
                        val intent = Intent(this, TrackRecordingService::class.java).apply {
                            action = TrackRecordingService.ACTION_START
                            putExtra(TrackRecordingService.EXTRA_TRACK_TITLE, title)
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            startForegroundService(intent)
                        } else {
                            startService(intent)
                        }
                    },
                    onStopTrackService = {
                        val intent = Intent(this, TrackRecordingService::class.java).apply {
                            action = TrackRecordingService.ACTION_STOP
                        }
                        startService(intent)
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BaharRootApp(
    db: AppDatabase,
    subscriptionManager: SubscriptionManager,
    gpsEngine: OfflineGpsEngine,
    compassEngine: MarineCompassEngine,
    hazardMonitor: HazardProximityMonitor,
    safetyAlertManager: NavigationSafetyAlertManager,
    offlineMapManager: OfflineMapManager,
    autoCacheManager: AutoOfflineCoastalCacheManager,
    environmentRepo: MarineEnvironmentRepository,
    voiceRecorder: VoiceNoteRecorder,
    geminiAdvisor: GeminiMarineAdvisor,
    signalMonitor: SignalMonitorEngine,
    familySafetyManager: FamilySafetyManager,
    onStartTrackService: (String) -> Unit,
    onStopTrackService: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val snackbarHostState = remember { SnackbarHostState() }

    var isNightAmoled by remember { mutableStateOf(false) }
    var activeView by remember { mutableStateOf(BaharViewMode.MAP) }
    var activeMapFilter by remember { mutableStateOf(MarineMapFilter.ALL) }
    var isRecordingTrack by remember { mutableStateOf(false) }
    var isRecordingVoice by remember { mutableStateOf(false) }
    var isSyncingWeather by remember { mutableStateOf(false) }
    var playingVoiceWaypointId by remember { mutableStateOf<Long?>(null) }

    var showFilterDropdown by remember { mutableStateOf(false) }
    var showMoreDropdown by remember { mutableStateOf(false) }
    var showSaveOptionsDialog by remember { mutableStateOf(false) }
    var showForecastDialog by remember { mutableStateOf(false) }
    var showNearbyShareDialog by remember { mutableStateOf(false) }
    var showSosConfirmDialog by remember { mutableStateOf(false) }
    var showTripSetupDialog by remember { mutableStateOf(false) }
    var showQuickCatchDialog by remember { mutableStateOf(false) }
    var showSmartAdvisorSheet by remember { mutableStateOf(false) }
    var isLoadingGemini by remember { mutableStateOf(false) }
    var geminiError by remember { mutableStateOf<String?>(null) }
    var isFirstRunMapPrompt by remember { mutableStateOf(autoCacheManager.shouldShowFirstRunMapPrompt()) }
    var showMapDownloadSettingsDialog by remember { mutableStateOf(autoCacheManager.shouldShowFirstRunMapPrompt()) }
    var preselectedShareWaypoint by remember { mutableStateOf<WaypointEntity?>(null) }

    var editingWaypoint by remember { mutableStateOf<WaypointEntity?>(null) }
    var showCreateWaypointDialog by remember { mutableStateOf(false) }
    var createWaypointSeed by remember { mutableStateOf<WaypointEntity?>(null) }
    var deletingWaypoint by remember { mutableStateOf<WaypointEntity?>(null) }
    var showShareExportDialog by remember { mutableStateOf(false) }
    var pendingMapSnapshotRequest by remember { mutableStateOf<MapSnapshotExportRequest?>(null) }
    var pendingLegacyWriteAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    var targetWaypoint by remember { mutableStateOf<WaypointEntity?>(null) }
    var upgradeGateFeature by remember { mutableStateOf<String?>(null) }
    var activeHazardAlert by remember { mutableStateOf<HazardProximityAlert?>(null) }
    var navigationBannerAlert by remember { mutableStateOf<NavigationBannerAlert?>(null) }
    var offlineAiRec by remember { mutableStateOf<OfflineAiRecommendation?>(null) }

    var wasMovingDuringTrip by remember { mutableStateOf(false) }
    var hasOfferedStopCatchPrompt by remember { mutableStateOf(false) }

    val familyProfile by familySafetyManager.profile.collectAsState()
    val activeSafetyTrip by familySafetyManager.safetyTrip.collectAsState()

    var showFamilySafetySettingsDialog by remember { mutableStateOf(false) }
    var showFamilyMessageDispatchDialog by remember { mutableStateOf(false) }
    var showManualCoordinateDialog by remember { mutableStateOf(false) }
    var showCoordinateFormatDialog by remember { mutableStateOf(false) }
    var isRulerActive by remember { mutableStateOf(false) }
    var familyDispatchTitle by remember { mutableStateOf("") }
    var familyDispatchSubtitle by remember { mutableStateOf("") }
    var familyDispatchMessage by remember { mutableStateOf("") }
    var familyDispatchType by remember { mutableIntStateOf(0) }

    val coordinateFormat by CoordinateUtils.displayFormat.collectAsState()
    val tripComputerState by TripComputer.state.collectAsState()
    val subState by subscriptionManager.state.collectAsState()
    val waypoints by db.waypointDao().observeAll().collectAsState(initial = emptyList())
    val marineZones by db.marineZoneDao().observeAll().collectAsState(initial = emptyList())
    val trackPoints by db.trackDao().observeAllPoints().collectAsState(initial = emptyList())
    val fishingLogs by db.fishingLogDao().observeAll().collectAsState(initial = emptyList())
    val signalSpots by db.signalSpotDao().observeAll().collectAsState(initial = emptyList())
    val weatherCache by environmentRepo.weatherCache.collectAsState()
    val activeChartName by offlineMapManager.activeChartFileName.collectAsState()
    val activeChartRevision by offlineMapManager.chartRevision.collectAsState()
    val autoCacheState by autoCacheManager.state.collectAsState()
    val activeRouteState by ActiveNavigationHolder.routeState.collectAsState()
    val activeTripConfig by ActiveNavigationHolder.tripConfig.collectAsState()
    val navigationMetrics by ActiveNavigationHolder.liveMetrics.collectAsState()
    val cachedGeminiAdvice by geminiAdvisor.cachedAdvice.collectAsState()

    val (initialAnchorLat, initialAnchorLon) = remember {
        gpsEngine.getLastSavedAnchorOrDefault()
    }

    val nearbyManager = remember {
        NearbyBoatShareManager(context) { packet ->
            scope.launch {
                val wp = WaypointEntity(
                    name = "${packet.title} (${packet.senderBoat})",
                    latitude = packet.latitude,
                    longitude = packet.longitude,
                    category = packet.type.category,
                    notes = packet.notes.ifBlank { "مستلم من ${packet.senderBoat}" }
                )
                db.waypointDao().insert(wp)
                snackbarHostState.showSnackbar("تم استلام وحفظ \"${packet.title}\" من ${packet.senderBoat}")
            }
        }
    }
    val nearbyState by nearbyManager.uiState.collectAsState()

    val activeChartFile = remember(activeChartName, activeChartRevision) {
        offlineMapManager.resolveActiveChartFile()
    }
    val homePortWaypoint = remember(waypoints) {
        waypoints.firstOrNull { it.category == WaypointCategory.HOME_PORT }
    }

    var currentFix by remember { mutableStateOf<MarineLocationFix?>(null) }
    var compassReading by remember {
        mutableStateOf(
            CompassReading(
                azimuthDeg = 0f,
                needsCalibration = false,
                sensorAccuracy = 3,
                hasCompassHardware = true
            )
        )
    }
    var batteryPercent by remember { mutableIntStateOf(environmentRepo.readBatteryPercent()) }

    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        hasLocationPermission = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true
        if (grants.containsKey(Manifest.permission.RECORD_AUDIO)) {
            hasAudioPermission = grants[Manifest.permission.RECORD_AUDIO] == true
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasAudioPermission = granted
        if (granted) {
            voiceRecorder.startRecording()
                .onSuccess { isRecordingVoice = true }
                .onFailure { scope.launch { snackbarHostState.showSnackbar("تعذر بدء التسجيل الصوتي") } }
        } else {
            scope.launch { snackbarHostState.showSnackbar("يرجى منح صلاحية الميكروفون لتسجيل الملاحظة الصوتية") }
        }
    }

    val legacyStoragePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val pendingAction = pendingLegacyWriteAction
        pendingLegacyWriteAction = null
        if (granted) {
            pendingAction?.invoke()
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("يرجى منح صلاحية التخزين لحفظ الملف في التنزيلات أو المعرض")
            }
        }
    }

    val importGpxLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val parsedResult = withContext(Dispatchers.IO) {
                    GpxAndMapExporter.parseGpxFromUri(context, uri)
                }
                parsedResult.onFailure { err ->
                    snackbarHostState.showSnackbar(
                        "تعذر قراءة ملف GPX: ${err.localizedMessage ?: "تحقق من صيغة الملف"}"
                    )
                }.onSuccess { parsed ->
                    if (parsed.waypoints.isEmpty()) {
                        snackbarHostState.showSnackbar("لم يتم العثور على نقاط صالحة داخل ملف GPX")
                    } else {
                        val existingCount = db.waypointDao().getCount()
                        val isPro = subscriptionManager.state.value.isCurrentlyActive()
                        val allowedCount = if (isPro) {
                            parsed.waypoints.size
                        } else {
                            (SubscriptionManager.MAX_FREE_WAYPOINTS - existingCount).coerceAtLeast(0)
                        }
                        if (allowedCount == 0) {
                            upgradeGateFeature = "استيراد نقاط GPX (وصلت للحد الأقصى 5 نقاط في المجاني)"
                        } else {
                            val toInsert = parsed.waypoints.take(allowedCount)
                            for (wp in toInsert) {
                                db.waypointDao().insert(wp)
                            }
                            val skippedByLimit = parsed.waypoints.size - toInsert.size
                            if (skippedByLimit > 0) {
                                snackbarHostState.showSnackbar(
                                    "تم استيراد ${toInsert.size} نقاط وتخطي $skippedByLimit لبلوغ حد الـ ${SubscriptionManager.MAX_FREE_WAYPOINTS} نقاط في المجاني"
                                )
                                upgradeGateFeature = "استيراد أكثر من ${SubscriptionManager.MAX_FREE_WAYPOINTS} نقاط من ملف GPX"
                            } else {
                                snackbarHostState.showSnackbar("تم استيراد ${toInsert.size} نقطة من ملف GPX بنجاح ✓")
                            }
                        }
                    }
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            voiceRecorder.releaseAll()
            nearbyManager.stopAll()
        }
    }

    LaunchedEffect(Unit) {
        AppDatabase.seedDefaultMarineZonesIfEmpty(db)
        environmentRepo.syncMarineZonesFromDashboard(db)
    }

    LaunchedEffect(Unit) {
        while (true) {
            batteryPercent = environmentRepo.readBatteryPercent()
            delay(30_000L)
        }
    }

    LaunchedEffect(Unit) {
        compassEngine.observeCompass().collect { reading ->
            compassReading = reading
        }
    }

    LaunchedEffect(hasLocationPermission) {
        if (!hasLocationPermission) {
            val req = buildList {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
                add(Manifest.permission.ACCESS_COARSE_LOCATION)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }.toTypedArray()
            permissionLauncher.launch(req)
        } else {
            gpsEngine.observeMarineLocation().collect { fix ->
                currentFix = fix
                ActiveNavigationHolder.updateLiveLocation(fix)
                TripComputer.onLocationFix(fix)
            }
        }
    }

    LaunchedEffect(currentFix, marineZones, waypoints) {
        val alert = hazardMonitor.evaluateNearestDanger(
            fix = currentFix,
            zones = marineZones,
            waypoints = waypoints
        )
        activeHazardAlert = alert
        if (alert != null) {
            hazardMonitor.triggerAudioAndVibrationIfNeeded(alert)
        }
    }

    // Evaluate Route Arrival (<100m), Off-Course (>150m), and Reef notifications
    LaunchedEffect(navigationMetrics, activeHazardAlert) {
        navigationBannerAlert = safetyAlertManager.evaluateAndNotify(
            metrics = navigationMetrics,
            hazardAlert = activeHazardAlert
        )
    }

    // Keep On-Device Offline AI spot & best-hour scoring continuously updated
    LaunchedEffect(
        activeTripConfig,
        currentFix?.latitude,
        currentFix?.longitude,
        weatherCache,
        fishingLogs,
        marineZones,
        waypoints
    ) {
        val boatLat = currentFix?.takeIf { it.latitude != 0.0 || it.longitude != 0.0 }?.latitude
            ?: initialAnchorLat
        val boatLon = currentFix?.takeIf { it.latitude != 0.0 || it.longitude != 0.0 }?.longitude
            ?: initialAnchorLon
        offlineAiRec = FishingScoringEngine.evaluateOffline(
            targetSpecies = activeTripConfig.targetSpecies,
            preferredMethod = activeTripConfig.preferredMethod,
            boatLat = boatLat,
            boatLon = boatLon,
            weather = weatherCache,
            logs = fishingLogs,
            zones = marineZones,
            waypoints = waypoints
        )
    }

    // Prompt quick 2-tap catch logging automatically when the boat slows to a stop during an active trip
    LaunchedEffect(activeTripConfig.isActive, currentFix?.speedKnots) {
        val fix = currentFix ?: return@LaunchedEffect
        if (!activeTripConfig.isActive) {
            wasMovingDuringTrip = false
            hasOfferedStopCatchPrompt = false
            return@LaunchedEffect
        }
        if (fix.speedKnots >= 2.2) {
            wasMovingDuringTrip = true
            hasOfferedStopCatchPrompt = false
        } else if (wasMovingDuringTrip && fix.speedKnots < 0.7 && !hasOfferedStopCatchPrompt) {
            hasOfferedStopCatchPrompt = true
            val result = snackbarHostState.showSnackbar(
                message = "توقف القارب — هل تريد تسجيل حصيلة الصيد الآن؟",
                actionLabel = "تسجيل الحصيلة",
                duration = SnackbarDuration.Long
            )
            if (result == SnackbarResult.ActionPerformed) {
                showQuickCatchDialog = true
            }
        }
    }

    val boatHeadingDeg = MarineCompassEngine.resolveBoatHeadingDeg(
        compassAzimuthDeg = compassReading.azimuthDeg,
        gpsBearingDeg = currentFix?.bearingDeg,
        speedKnots = currentFix?.speedKnots ?: 0.0,
        hasCompassHardware = compassReading.hasCompassHardware
    )

    fun startRouteOnMap(wp: WaypointEntity, switchToMap: Boolean = true) {
        safetyAlertManager.resetArrivalForNewRoute()
        targetWaypoint = wp
        ActiveNavigationHolder.startSingleRoute(
            target = wp,
            boatLat = currentFix?.latitude,
            boatLon = currentFix?.longitude
        )
        if (switchToMap) {
            activeView = BaharViewMode.MAP
        }
    }

    fun addWaypointToActiveRoute(wp: WaypointEntity) {
        ActiveNavigationHolder.addWaypointToRoute(
            target = wp,
            boatLat = currentFix?.latitude,
            boatLon = currentFix?.longitude
        )
        if (targetWaypoint == null) {
            targetWaypoint = wp
        }
        scope.launch {
            snackbarHostState.showSnackbar("تمت إضافة \"${wp.name}\" إلى خط المسار")
        }
    }

    fun saveWaypointNow(category: WaypointCategory, attachedVoicePath: String? = null) {
        scope.launch {
            val count = db.waypointDao().getCount()
            if (!subscriptionManager.canAddWaypoint(count)) {
                upgradeGateFeature = "حفظ أكثر من 5 نقاط بحرية"
                return@launch
            }
            val fix = currentFix
            if (fix == null) {
                snackbarHostState.showSnackbar("بانتظار إشارة GPS لتحديد الموقع بدقة")
                return@launch
            }
            val label = if (category == WaypointCategory.HOME_PORT) {
                "الميناء / نقطة الانطلاق"
            } else {
                "${category.labelAr} #${count + 1}"
            }
            db.waypointDao().insert(
                WaypointEntity(
                    name = label,
                    latitude = fix.latitude,
                    longitude = fix.longitude,
                    category = category,
                    voiceNotePath = attachedVoicePath
                )
            )
            snackbarHostState.showSnackbar("تم حفظ \"$label\" بنجاح ✓")
        }
    }

    fun openAddWaypointEditor(seed: WaypointEntity? = null) {
        scope.launch {
            val count = db.waypointDao().getCount()
            if (!subscriptionManager.canAddWaypoint(count)) {
                upgradeGateFeature = "حفظ أكثر من ${SubscriptionManager.MAX_FREE_WAYPOINTS} نقاط بحرية"
            } else {
                createWaypointSeed = seed
                showCreateWaypointDialog = true
            }
        }
    }

    fun deleteWaypointNow(wp: WaypointEntity) {
        scope.launch {
            db.waypointDao().delete(wp)
            if (targetWaypoint?.id == wp.id) {
                targetWaypoint = null
            }
            if (activeRouteState.currentTarget?.id == wp.id) {
                ActiveNavigationHolder.clearRoute()
            }
            snackbarHostState.showSnackbar("تم حذف \"${wp.name}\" ✓")
        }
    }

    fun runWithLegacyStoragePermission(action: () -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            action()
        } else {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                action()
            } else {
                pendingLegacyWriteAction = action
                legacyStoragePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
        }
    }

    fun exportGpxAndShare(includeTracks: Boolean, preferWhatsApp: Boolean) {
        scope.launch {
            val allWaypoints = db.waypointDao().getAll()
            val gpxXml = withContext(Dispatchers.IO) {
                GpxAndMapExporter.buildGpxXml(
                    waypoints = allWaypoints,
                    trackPoints = trackPoints,
                    includeTracks = includeTracks
                )
            }
            val fileResult = withContext(Dispatchers.IO) {
                runCatching {
                    val fileName = GpxAndMapExporter.buildGpxFileName()
                    GpxAndMapExporter.writeGpxToCacheFile(context, fileName, gpxXml)
                }
            }
            fileResult.onFailure { err ->
                snackbarHostState.showSnackbar("تعذر تجهيز ملف GPX: ${err.localizedMessage ?: "خطأ غير متوقع"}")
            }.onSuccess { file ->
                GpxAndMapExporter.shareFileViaProvider(
                    context = context,
                    file = file,
                    mimeType = "*/*",
                    chooserTitle = "مشاركة نقاط بحّار (GPX)",
                    extraText = "ملف نقاط الصيد والملاحة بصيغة GPX من تطبيق بحّار (${allWaypoints.size} نقطة)",
                    preferWhatsApp = preferWhatsApp
                ).onFailure {
                    snackbarHostState.showSnackbar("تعذر فتح تطبيق المشاركة")
                }
            }
        }
    }

    fun exportGpxToDownloads(includeTracks: Boolean) {
        runWithLegacyStoragePermission {
            scope.launch {
                val allWaypoints = db.waypointDao().getAll()
                val gpxXml = withContext(Dispatchers.IO) {
                    GpxAndMapExporter.buildGpxXml(
                        waypoints = allWaypoints,
                        trackPoints = trackPoints,
                        includeTracks = includeTracks
                    )
                }
                val fileName = GpxAndMapExporter.buildGpxFileName()
                val saveRes = withContext(Dispatchers.IO) {
                    GpxAndMapExporter.saveGpxToDownloads(context, fileName, gpxXml)
                }
                saveRes.onSuccess { savedPath ->
                    snackbarHostState.showSnackbar("تم حفظ ملف GPX في التنزيلات: $savedPath ✓")
                }.onFailure { err ->
                    snackbarHostState.showSnackbar("تعذر حفظ ملف GPX: ${err.localizedMessage ?: "تحقق من التخزين"}")
                }
            }
        }
    }

    fun requestMapSnapshotExport(destination: MapSnapshotDestination) {
        if (destination == MapSnapshotDestination.SAVE_GALLERY && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            runWithLegacyStoragePermission {
                if (activeView != BaharViewMode.MAP) {
                    activeView = BaharViewMode.MAP
                }
                pendingMapSnapshotRequest = MapSnapshotExportRequest(destination = destination)
            }
        } else {
            if (activeView != BaharViewMode.MAP) {
                activeView = BaharViewMode.MAP
            }
            pendingMapSnapshotRequest = MapSnapshotExportRequest(destination = destination)
        }
    }

    fun handleCapturedMapSnapshot(
        rawBitmap: Bitmap,
        labels: List<SnapshotPointLabel>,
        viewW: Int,
        viewH: Int,
        request: MapSnapshotExportRequest
    ) {
        pendingMapSnapshotRequest = null
        scope.launch {
            val labeledBitmap = withContext(Dispatchers.Default) {
                GpxAndMapExporter.renderWaypointLabelsOnSnapshot(
                    sourceBitmap = rawBitmap,
                    mapViewWidth = viewW,
                    mapViewHeight = viewH,
                    labels = labels
                )
            }
            val fileName = GpxAndMapExporter.buildPngFileName()
            when (request.destination) {
                MapSnapshotDestination.SHARE_WHATSAPP, MapSnapshotDestination.SHARE_GENERAL -> {
                    val fileResult = withContext(Dispatchers.IO) {
                        runCatching {
                            GpxAndMapExporter.writePngToCacheFile(context, fileName, labeledBitmap)
                        }
                    }
                    fileResult.onFailure { err ->
                        snackbarHostState.showSnackbar("تعذر تجهيز صورة الخريطة: ${err.localizedMessage ?: "خطأ"}")
                    }.onSuccess { file ->
                        GpxAndMapExporter.shareFileViaProvider(
                            context = context,
                            file = file,
                            mimeType = "image/png",
                            chooserTitle = "مشاركة صورة الخريطة مع النقاط",
                            extraText = "خريطة المواقع البحرية من تطبيق بحّار (${labels.size} نقطة)",
                            preferWhatsApp = request.destination == MapSnapshotDestination.SHARE_WHATSAPP
                        ).onFailure {
                            snackbarHostState.showSnackbar("تعذر فتح تطبيق المشاركة")
                        }
                    }
                }

                MapSnapshotDestination.SAVE_GALLERY -> {
                    val saveRes = withContext(Dispatchers.IO) {
                        GpxAndMapExporter.savePngToGallery(context, fileName, labeledBitmap)
                    }
                    saveRes.onSuccess { savedPath ->
                        snackbarHostState.showSnackbar("تم حفظ صورة الخريطة في المعرض: $savedPath ✓")
                    }.onFailure { err ->
                        snackbarHostState.showSnackbar("تعذر حفظ الصورة في المعرض: ${err.localizedMessage ?: "خطأ"}")
                    }
                }
            }
        }
    }

    fun saveCatchLogNow(
        species: String,
        method: FishingMethod,
        abundance: CatchAbundance,
        spotName: String
    ) {
        scope.launch {
            val lat = currentFix?.takeIf { it.latitude != 0.0 || it.longitude != 0.0 }?.latitude
                ?: initialAnchorLat
            val lon = currentFix?.takeIf { it.latitude != 0.0 || it.longitude != 0.0 }?.longitude
                ?: initialAnchorLon
            val nowHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            val currentTide = weatherCache.hours48.firstOrNull()?.tidePhaseLabel
                ?: weatherCache.nextHighTideLabel

            db.fishingLogDao().insert(
                FishingLogEntity(
                    spotName = spotName,
                    latitude = lat,
                    longitude = lon,
                    fishSpecies = species,
                    method = method,
                    abundance = abundance,
                    hourOfDay = nowHour,
                    windKnots = weatherCache.summaryWindKnots,
                    waveMeters = weatherCache.summaryWaveMeters,
                    tideLabel = currentTide
                )
            )
            showQuickCatchDialog = false
            snackbarHostState.showSnackbar("تم تسجيل حصيلة ($species · ${abundance.labelAr}) في السجل ✓")
        }
    }

    fun handleReturnToPortOrSetPort() {
        val port = homePortWaypoint
        if (port != null) {
            startRouteOnMap(port, switchToMap = false)
            activeView = BaharViewMode.COMPASS
        } else {
            saveWaypointNow(WaypointCategory.HOME_PORT)
        }
    }

    fun handleRefreshWeather() {
        scope.launch {
            isSyncingWeather = true
            val lat = currentFix?.latitude ?: initialAnchorLat
            val lon = currentFix?.longitude ?: initialAnchorLon
            environmentRepo.refreshWeatherFor48Hours(lat, lon)
                .onSuccess {
                    snackbarHostState.showSnackbar("تم حفظ توقعات البحر والمد والجزر لـ 48 ساعة أوفلاين")
                }
                .onFailure {
                    snackbarHostState.showSnackbar("تعذر تحديث الطقس (تأكد من الاتصال قبل الإبحار)")
                }
            isSyncingWeather = false
        }
    }

    fun toggleTrackRecording() {
        if (!isRecordingTrack && !subscriptionManager.canRecordLongTracks()) {
            upgradeGateFeature = "تسجيل مسارات الرحلات الطويلة في الخلفية"
        } else if (isRecordingTrack) {
            onStopTrackService()
            isRecordingTrack = false
            showQuickCatchDialog = true
        } else {
            onStartTrackService("رحلة ${activeTripConfig.targetSpecies}")
            isRecordingTrack = true
        }
    }

    fun requestGeminiAdvice() {
        scope.launch {
            isLoadingGemini = true
            geminiError = null
            val lat = currentFix?.takeIf { it.latitude != 0.0 || it.longitude != 0.0 }?.latitude
                ?: initialAnchorLat
            val lon = currentFix?.takeIf { it.latitude != 0.0 || it.longitude != 0.0 }?.longitude
                ?: initialAnchorLon
            val rec = offlineAiRec ?: FishingScoringEngine.evaluateOffline(
                targetSpecies = activeTripConfig.targetSpecies,
                preferredMethod = activeTripConfig.preferredMethod,
                boatLat = lat,
                boatLon = lon,
                weather = weatherCache,
                logs = fishingLogs,
                zones = marineZones,
                waypoints = waypoints
            )
            geminiAdvisor.requestSmartAdvice(
                tripConfig = activeTripConfig,
                weather = weatherCache,
                offlineRec = rec,
                recentLogs = fishingLogs,
                boatLat = lat,
                boatLon = lon
            ).onFailure { err ->
                geminiError = err.message ?: "تعذر الاتصال بـ Gemini في البحر — راجع التحليل المحلي والمحفوظ"
            }
            isLoadingGemini = false
        }
    }

    BaharTheme(isNightAmoled = isNightAmoled) {
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    modifier = Modifier.statusBarsPadding(),
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface,
                        actionIconContentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    title = {
                        Text(
                            text = "بحّار",
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    actions = {
                        // 1. المستشار البحري الذكي (AI + محلي أوفلاين)
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showSmartAdvisorSheet = true
                            }
                        ) {
                            Icon(
                                imageVector = BaharIcons.SmartSparkle,
                                contentDescription = "المستشار البحري الذكي",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }

                        // 2. توصيل بقارب بلوتوث / واي فاي
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                preselectedShareWaypoint = null
                                showNearbyShareDialog = true
                            }
                        ) {
                            BadgedBox(
                                badge = {
                                    if (nearbyState.connectedCount > 0) {
                                        Badge {
                                            Text(nearbyState.connectedCount.toString())
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = BaharIcons.BluetoothBoat,
                                    contentDescription = "توصيل بقارب"
                                )
                            }
                        }

                        // 3. فلترة النقاط
                        Box {
                            IconButton(onClick = { showFilterDropdown = true }) {
                                Icon(
                                    imageVector = BaharIcons.FilterLayers,
                                    contentDescription = "فلترة النقاط",
                                    tint = if (activeMapFilter != MarineMapFilter.ALL) {
                                        MaterialTheme.colorScheme.secondary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            }
                            DropdownMenu(
                                expanded = showFilterDropdown,
                                onDismissRequest = { showFilterDropdown = false }
                            ) {
                                for (filter in MarineMapFilter.entries) {
                                    DropdownMenuItem(
                                        text = { Text(filter.labelAr, fontWeight = FontWeight.SemiBold) },
                                        trailingIcon = {
                                            if (activeMapFilter == filter) {
                                                Icon(Icons.Default.Check, contentDescription = null)
                                            }
                                        },
                                        onClick = {
                                            activeMapFilter = filter
                                            activeView = BaharViewMode.MAP
                                            showFilterDropdown = false
                                        }
                                    )
                                }
                            }
                        }

                        // 4. قائمة المزيد (الرحلة، سجل الصيد، الخريطة الأوفلاين، الوضع الليلي، الطقس، المسار، الاشتراك)
                        Box {
                            IconButton(onClick = { showMoreDropdown = true }) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = "المزيد"
                                )
                            }
                            DropdownMenu(
                                expanded = showMoreDropdown,
                                onDismissRequest = { showMoreDropdown = false }
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (activeTripConfig.isActive) "إعدادات رحلة الصيد الجارية" else "بدء رحلة صيد جديدة",
                                            fontWeight = FontWeight.Bold
                                        )
                                    },
                                    onClick = {
                                        showMoreDropdown = false
                                        showTripSetupDialog = true
                                    }
                                )

                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "تسجيل حصيلة الصيد (بضغطتين)",
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    },
                                    onClick = {
                                        showMoreDropdown = false
                                        showQuickCatchDialog = true
                                    }
                                )

                                DropdownMenuItem(
                                    text = { Text("المستشار البحري الذكي (أوفلاين + Gemini)") },
                                    onClick = {
                                        showMoreDropdown = false
                                        showSmartAdvisorSheet = true
                                    }
                                )

                                HorizontalDivider()

                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "رابط وتحميل الخريطة الأوفلاين",
                                            fontWeight = FontWeight.Bold
                                        )
                                    },
                                    onClick = {
                                        showMoreDropdown = false
                                        isFirstRunMapPrompt = false
                                        showMapDownloadSettingsDialog = true
                                    }
                                )

                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (isNightAmoled) "الوضع النهاري الساطع" else "الوضع الليلي AMOLED"
                                        )
                                    },
                                    onClick = {
                                        isNightAmoled = !isNightAmoled
                                        showMoreDropdown = false
                                    }
                                )

                                DropdownMenuItem(
                                    text = { Text("حالة الطقس والمد والجزر (48 ساعة)") },
                                    onClick = {
                                        showMoreDropdown = false
                                        showForecastDialog = true
                                    }
                                )

                                DropdownMenuItem(
                                    text = { Text("حفظ نقطة محددة أو ملاحظة صوتية...") },
                                    onClick = {
                                        showMoreDropdown = false
                                        showSaveOptionsDialog = true
                                    }
                                )

                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "إدخال إحداثيات يدوياً (ماجلان)",
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    },
                                    onClick = {
                                        showMoreDropdown = false
                                        showManualCoordinateDialog = true
                                    }
                                )

                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "قياس المسافة",
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    },
                                    trailingIcon = {
                                        if (isRulerActive) {
                                            Icon(Icons.Default.Check, contentDescription = null)
                                        }
                                    },
                                    onClick = {
                                        isRulerActive = !isRulerActive
                                        if (isRulerActive) {
                                            activeView = BaharViewMode.MAP
                                        }
                                        showMoreDropdown = false
                                    }
                                )

                                DropdownMenuItem(
                                    text = {
                                        Text("إعدادات صيغة الإحداثيات (${coordinateFormat.shortLabelAr})")
                                    },
                                    onClick = {
                                        showMoreDropdown = false
                                        showCoordinateFormatDialog = true
                                    }
                                )

                                DropdownMenuItem(
                                    text = {
                                        Text(if (isRecordingTrack) "إيقاف تسجيل المسار" else "بدء تسجيل مسار الرحلة")
                                    },
                                    onClick = {
                                        showMoreDropdown = false
                                        toggleTrackRecording()
                                    }
                                )

                                HorizontalDivider()

                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (subState.isCurrentlyActive()) {
                                                "الاشتراك: باقة Pro مفعّلة ✓"
                                            } else {
                                                "الاشتراك والتفعيل الأوفلاين (مجاني)"
                                            }
                                        )
                                    },
                                    onClick = {
                                        showMoreDropdown = false
                                        upgradeGateFeature = "إدارة وتفعيل باقة بحّار Pro"
                                    }
                                )
                            }
                        }
                    }
                )
            },
            bottomBar = {
                NavigationBar(
                    modifier = Modifier.navigationBarsPadding(),
                    windowInsets = WindowInsets(0, 0, 0, 0)
                ) {
                    val navItems = listOf(
                        BaharViewMode.MAP to BaharIcons.MapNav,
                        BaharViewMode.COMPASS to BaharIcons.CompassExplore,
                        BaharViewMode.WAYPOINTS to BaharIcons.BookmarksPoints,
                        BaharViewMode.OFFLINE_MAPS to BaharIcons.CoastOffline
                    )
                    for ((mode, icon) in navItems) {
                        NavigationBarItem(
                            selected = activeView == mode,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                activeView = mode
                            },
                            icon = {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = mode.labelAr
                                )
                            },
                            label = {
                                Text(
                                    text = mode.labelAr,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            alwaysShowLabel = true
                        )
                    }
                }
            }
        ) { innerPadding ->
            Crossfade(
                targetState = activeView,
                animationSpec = tween(durationMillis = 220),
                label = "bahar_screen_crossfade",
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) { currentScreen ->
                when (currentScreen) {
                    BaharViewMode.MAP -> MapLibreScreen(
                        currentFix = currentFix,
                        isGpsServiceEnabled = gpsEngine.isGpsProviderEnabled(),
                        initialAnchorLat = initialAnchorLat,
                        initialAnchorLon = initialAnchorLon,
                        boatHeadingDeg = boatHeadingDeg,
                        waypoints = waypoints,
                        marineZones = marineZones,
                        signalSpots = signalSpots,
                        trackPoints = trackPoints,
                        activeFilter = activeMapFilter,
                        isNightAmoled = isNightAmoled,
                        activeChartFile = activeChartFile,
                        autoCacheManager = autoCacheManager,
                        autoCacheState = autoCacheState,
                        activeHazardAlert = activeHazardAlert,
                        activeRouteState = activeRouteState,
                        navigationMetrics = navigationMetrics,
                        navigationBannerAlert = navigationBannerAlert,
                        recommendedSpots = offlineAiRec?.topSpots.orEmpty(),
                        activeTripConfig = activeTripConfig,
                        incomingSosAlert = nearbyState.lastIncomingSos,
                        isRecordingTrack = isRecordingTrack,
                        isRecordingVoice = isRecordingVoice,
                        hasHomePort = homePortWaypoint != null,
                        batteryPercent = batteryPercent,
                        weatherCache = weatherCache,
                        isSyncingWeather = isSyncingWeather,
                        showForecastDialog = showForecastDialog,
                        onOpenForecastDialog = { showForecastDialog = true },
                        onDismissForecastDialog = { showForecastDialog = false },
                        onRefreshWeather = { handleRefreshWeather() },
                        onSaveMyLocation = {
                            val voiceFile = if (isRecordingVoice) {
                                isRecordingVoice = false
                                voiceRecorder.stopRecording()
                            } else {
                                null
                            }
                            saveWaypointNow(WaypointCategory.FISHING_SPOT, voiceFile?.absolutePath)
                        },
                        onReturnToPortOrSetPort = { handleReturnToPortOrSetPort() },
                        onOpenSosAction = {
                            if (nearbyState.connectedCount > 0 && currentFix != null) {
                                showSosConfirmDialog = true
                            } else {
                                preselectedShareWaypoint = null
                                showNearbyShareDialog = true
                            }
                        },
                        playingVoiceWaypointId = playingVoiceWaypointId,
                        onPlayOrStopVoice = { wp ->
                            val path = wp.voiceNotePath
                            if (!path.isNullOrBlank()) {
                                if (playingVoiceWaypointId == wp.id) {
                                    voiceRecorder.stopPlayback()
                                    playingVoiceWaypointId = null
                                } else {
                                    playingVoiceWaypointId = wp.id
                                    voiceRecorder.playVoiceNote(path) {
                                        playingVoiceWaypointId = null
                                    }
                                }
                            }
                        },
                        onNavigateToWaypoint = { wp ->
                            startRouteOnMap(wp, switchToMap = false)
                            activeView = BaharViewMode.COMPASS
                        },
                        onStartRouteToWaypoint = { wp ->
                            startRouteOnMap(wp, switchToMap = true)
                        },
                        onAddWaypointToRoute = { wp ->
                            addWaypointToActiveRoute(wp)
                        },
                        onAdvanceRouteLeg = {
                            val advanced = ActiveNavigationHolder.advanceToNextLegOrFinish(
                                boatLat = currentFix?.latitude,
                                boatLon = currentFix?.longitude
                            )
                            if (advanced) {
                                targetWaypoint = ActiveNavigationHolder.routeState.value.currentTarget
                            }
                        },
                        onClearRoute = {
                            ActiveNavigationHolder.clearRoute()
                            targetWaypoint = null
                        },
                        onOpenTripSetup = { showTripSetupDialog = true },
                        onOpenQuickCatchLog = { showQuickCatchDialog = true },
                        onOpenSmartAdvisor = { showSmartAdvisorSheet = true },
                        onShareWaypoint = { wp ->
                            preselectedShareWaypoint = wp
                            showNearbyShareDialog = true
                        },
                        onEditWaypoint = { wp ->
                            editingWaypoint = wp
                        },
                        onDeleteWaypoint = { wp ->
                            deletingWaypoint = wp
                        },
                        onSaveAsWaypoint = { seed ->
                            openAddWaypointEditor(seed)
                        },
                        onOpenShareExport = {
                            showShareExportDialog = true
                        },
                        pendingMapSnapshotRequest = pendingMapSnapshotRequest,
                        onMapSnapshotCaptured = { bitmap, labels, vw, vh, req ->
                            handleCapturedMapSnapshot(bitmap, labels, vw, vh, req)
                        },
                        onMapSnapshotFailed = { msg ->
                            pendingMapSnapshotRequest = null
                            scope.launch {
                                snackbarHostState.showSnackbar(msg)
                            }
                        },
                        onNavigateToSos = { sos ->
                            val sosWp = WaypointEntity(
                                name = "استغاثة: ${sos.senderBoat}",
                                latitude = sos.latitude,
                                longitude = sos.longitude,
                                category = WaypointCategory.HAZARD_REEF,
                                notes = sos.notes
                            )
                            startRouteOnMap(sosWp, switchToMap = false)
                            nearbyManager.dismissSosBanner()
                            activeView = BaharViewMode.COMPASS
                        },
                         onDismissSos = { nearbyManager.dismissSosBanner() },
                         activeSafetyTrip = activeSafetyTrip,
                         onArrivedSafely = {
                             val safeMsg = familySafetyManager.buildSafeReturnMessage()
                             familySafetyManager.queuePendingSafeReturn(safeMsg)
                             familySafetyManager.completeSafeReturnAndClear()
                             ActiveNavigationHolder.endTrip()
                             if (signalMonitor.hasAnyMessagingCoverage()) {
                                 familyDispatchTitle = "طمأنة الأهل (وصلت بسلام)"
                                 familyDispatchSubtitle = "تم إثبات الوصول بسلام. اختر طريقة الإرسال للأهل:"
                                 familyDispatchMessage = safeMsg
                                 familyDispatchType = 1
                                 showFamilyMessageDispatchDialog = true
                             } else {
                                 scope.launch {
                                     snackbarHostState.showSnackbar("تم حفظ رسالة \"وصلت بسلام\" — سيتم إرسالها فور توفر تغطية الشبكة ✓")
                                 }
                             }
                         },
                         onSendPendingSafeReturn = {
                             val pendingMsg = activeSafetyTrip.pendingSafeReturnMessage ?: familySafetyManager.buildSafeReturnMessage()
                             familyDispatchTitle = "إرسال رسالة وصلت بسلام المعلقة"
                             familyDispatchSubtitle = "عادت تغطية الشبكة. أرسل رسالة الطمأنة للأهل الآن:"
                             familyDispatchMessage = pendingMsg
                             familyDispatchType = 1
                             showFamilyMessageDispatchDialog = true
                         },
                         coordinateFormat = coordinateFormat,
                         isRulerActive = isRulerActive,
                         onCloseRuler = { isRulerActive = false }
                     )

                    BaharViewMode.COMPASS -> CompassNavigationScreen(
                        currentFix = currentFix,
                        compassReading = compassReading,
                        targetWaypoint = targetWaypoint ?: activeRouteState.currentTarget,
                        homePortWaypoint = homePortWaypoint,
                        tripState = tripComputerState,
                        coordinateFormat = coordinateFormat,
                        onResetTrip = {
                            TripComputer.reset()
                            scope.launch {
                                snackbarHostState.showSnackbar("تم تصفير عداد الرحلة ✓")
                            }
                        },
                        onNavigateToPort = { handleReturnToPortOrSetPort() },
                        onSwitchToMap = { activeView = BaharViewMode.MAP }
                    )

                    BaharViewMode.OFFLINE_MAPS -> {
                        val validFix = currentFix?.takeIf { it.latitude != 0.0 || it.longitude != 0.0 }
                        OfflineMapsScreen(
                            offlineMapManager = offlineMapManager,
                            autoCacheManager = autoCacheManager,
                            currentLat = validFix?.latitude ?: initialAnchorLat,
                            currentLon = validFix?.longitude ?: initialAnchorLon,
                            hasRealGpsFix = validFix != null,
                            isNightAmoled = isNightAmoled,
                            onOpenMapTab = { activeView = BaharViewMode.MAP }
                        )
                    }

                    BaharViewMode.WAYPOINTS -> LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            val isProActive = subState.isCurrentlyActive()
                            Surface(
                                color = if (isProActive) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (isProActive) {
                                                "النقاط المحفوظة: ${waypoints.size} (باقة Pro — عدد غير محدود)"
                                            } else {
                                                "النقاط المحفوظة: ${waypoints.size} / ${SubscriptionManager.MAX_FREE_WAYPOINTS} (الخطة المجانية)"
                                            },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = if (isProActive) {
                                                "يمكنك إضافة وتعديل وحذف وتصدير النقاط بحرية كاملة"
                                            } else {
                                                "يمكنك الإضافة والتسمية والتعديل والحذف بحرية ضمن ${SubscriptionManager.MAX_FREE_WAYPOINTS} نقاط"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (!isProActive && waypoints.size >= SubscriptionManager.MAX_FREE_WAYPOINTS) {
                                        TextButton(
                                            onClick = {
                                                upgradeGateFeature = "حفظ عدد غير محدود من النقاط البحرية"
                                            }
                                        ) {
                                            Text("ترقية Pro", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        openAddWaypointEditor()
                                    },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = null
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "إضافة نقطة",
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }

                                Button(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        showShareExportDialog = true
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.secondary
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Share,
                                        contentDescription = null
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "مشاركة / تصدير",
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        item {
                            OutlinedButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showManualCoordinateDialog = true
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 46.dp)
                            ) {
                                Text(
                                    text = "إدخال إحداثيات يدوياً (ماجلان / عشري / DMS)",
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        saveWaypointNow(WaypointCategory.HOME_PORT)
                                    },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Text(
                                        text = "حفظ كميناء",
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        textAlign = TextAlign.Center
                                    )
                                }

                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            environmentRepo.syncMarineZonesFromDashboard(db)
                                                .onSuccess { count ->
                                                    snackbarHostState.showSnackbar("تم تحديث $count منطقة صيد وخطر")
                                                }
                                                .onFailure {
                                                    snackbarHostState.showSnackbar("تعذر المزامنة بدون إنترنت")
                                                }
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Text(
                                        text = "تحديث مناطق الصيد",
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }

                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { showTripSetupDialog = true },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 46.dp)
                                ) {
                                    Text(
                                        text = if (activeTripConfig.isActive) "إعدادات الرحلة" else "بدء رحلة صيد",
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                                Button(
                                    onClick = { showQuickCatchDialog = true },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 46.dp)
                                ) {
                                    Text(
                                        text = "تسجيل حصيلة الصيد",
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        if (waypoints.isEmpty()) {
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(18.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "لا توجد نقاط محفوظة بعد",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "اضغط على \"إضافة نقطة\" هنا أو \"حفظ موقعي\" على الخريطة، أو استورد ملف .gpx من زر \"مشاركة / تصدير\".",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        items(waypoints, key = { it.id }) { wp ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateContentSize(),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Text(
                                            text = wp.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${wp.category.labelAr} · ${CoordinateUtils.formatPair(wp.latitude, wp.longitude, coordinateFormat)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (wp.notes.isNotBlank()) {
                                            Text(
                                                text = wp.notes,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                startRouteOnMap(wp, switchToMap = false)
                                                activeView = BaharViewMode.COMPASS
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                            modifier = Modifier
                                                .weight(1.25f)
                                                .defaultMinSize(minHeight = 46.dp)
                                        ) {
                                            Icon(
                                                imageVector = BaharIcons.CompassExplore,
                                                contentDescription = null
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("توجيه بالبوصلة", fontWeight = FontWeight.Bold, maxLines = 1)
                                        }

                                        OutlinedButton(
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                startRouteOnMap(wp, switchToMap = true)
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                            modifier = Modifier
                                                .weight(0.85f)
                                                .defaultMinSize(minHeight = 46.dp)
                                        ) {
                                            Text("مسار الخريطة", fontWeight = FontWeight.SemiBold, maxLines = 1)
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                editingWaypoint = wp
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                            modifier = Modifier
                                                .weight(1.2f)
                                                .defaultMinSize(minHeight = 44.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Edit,
                                                contentDescription = null
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = "تعديل الاسم والنوع",
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1
                                            )
                                        }

                                        OutlinedButton(
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                deletingWaypoint = wp
                                            },
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                contentColor = MaterialTheme.colorScheme.error
                                            ),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                            modifier = Modifier
                                                .weight(0.9f)
                                                .defaultMinSize(minHeight = 44.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Delete,
                                                contentDescription = null
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = "حذف النقطة",
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1
                                            )
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (!wp.voiceNotePath.isNullOrBlank()) {
                                            OutlinedButton(
                                                onClick = {
                                                    if (playingVoiceWaypointId == wp.id) {
                                                        voiceRecorder.stopPlayback()
                                                        playingVoiceWaypointId = null
                                                    } else {
                                                        playingVoiceWaypointId = wp.id
                                                        voiceRecorder.playVoiceNote(wp.voiceNotePath) {
                                                            playingVoiceWaypointId = null
                                                        }
                                                    }
                                                },
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .defaultMinSize(minHeight = 44.dp)
                                            ) {
                                                Text(
                                                    text = if (playingVoiceWaypointId == wp.id) "إيقاف الصوت" else "تشغيل الصوت",
                                                    maxLines = 2,
                                                    textAlign = TextAlign.Center
                                                )
                                            }
                                        }

                                        OutlinedButton(
                                            onClick = {
                                                preselectedShareWaypoint = wp
                                                showNearbyShareDialog = true
                                            },
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .defaultMinSize(minHeight = 44.dp)
                                        ) {
                                            Text(
                                                text = "إرسال لقارب",
                                                maxLines = 2,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showTripSetupDialog) {
            TripSetupDialog(
                initialSpecies = activeTripConfig.targetSpecies,
                initialMethod = activeTripConfig.preferredMethod,
                isTripActive = activeTripConfig.isActive,
                isRecordingTrack = isRecordingTrack,
                familyProfile = familyProfile,
                activeSafetyTrip = activeSafetyTrip,
                defaultDestinationHint = navigationMetrics?.targetName ?: "منطقة الصيد",
                onOpenFamilySettings = { showFamilySafetySettingsDialog = true },
                onStartTrip = { species: String, method: FishingMethod, alsoStartTrack: Boolean, notifyFamily: Boolean, destination: String, expectedReturnMs: Long ->
                    ActiveNavigationHolder.startTrip(species, method)
                    showTripSetupDialog = false
                    if (alsoStartTrack && !isRecordingTrack) {
                        if (subscriptionManager.canRecordLongTracks()) {
                            onStartTrackService("رحلة $species")
                            isRecordingTrack = true
                        }
                    }
                    val boatLat = currentFix?.latitude ?: initialAnchorLat
                    val boatLon = currentFix?.longitude ?: initialAnchorLon
                    familySafetyManager.startSafetyTrip(
                        notifyFamilyEnabled = notifyFamily,
                        destinationLabel = destination,
                        lat = boatLat,
                        lon = boatLon,
                        departureTimeMs = System.currentTimeMillis(),
                        expectedReturnTimeMs = expectedReturnMs
                    )
                    if (notifyFamily && familyProfile.isConfigured) {
                        val msg = familySafetyManager.buildDepartureMessage(
                            destinationLabel = destination,
                            lat = boatLat,
                            lon = boatLon,
                            departureTimeMs = System.currentTimeMillis(),
                            expectedReturnTimeMs = expectedReturnMs
                        )
                        familyDispatchTitle = "إشعار إبحار للأهل"
                        familyDispatchSubtitle = "تم تجهيز رسالة تفاصيل خط سير الرحلة لإرسالها عبر الواتساب أو SMS."
                        familyDispatchMessage = msg
                        familyDispatchType = 0
                        showFamilyMessageDispatchDialog = true
                    }
                    scope.launch {
                        snackbarHostState.showSnackbar("بدأت رحلة الصيد: $species (${method.labelAr}) ✓")
                    }
                },
                onArrivedSafely = {
                    val safeMsg = familySafetyManager.buildSafeReturnMessage()
                    familySafetyManager.queuePendingSafeReturn(safeMsg)
                    familySafetyManager.completeSafeReturnAndClear()
                    ActiveNavigationHolder.endTrip()
                    if (signalMonitor.hasAnyMessagingCoverage()) {
                        familyDispatchTitle = "طمأنة الأهل (وصلت بسلام)"
                        familyDispatchSubtitle = "تم إثبات الوصول بسلام. اختر طريقة الإرسال للأهل:"
                        familyDispatchMessage = safeMsg
                        familyDispatchType = 1
                        showFamilyMessageDispatchDialog = true
                    } else {
                        scope.launch {
                            snackbarHostState.showSnackbar("تم حفظ رسالة \"وصلت بسلام\" — سيتم إرسالها فور توفر تغطية الشبكة ✓")
                        }
                    }
                },
                onEndTrip = {
                    ActiveNavigationHolder.endTrip()
                    showQuickCatchDialog = true
                },
                onDismiss = { showTripSetupDialog = false }
            )
        }

        if (showQuickCatchDialog) {
            QuickCatchLogDialog(
                initialSpecies = activeTripConfig.targetSpecies,
                initialMethod = activeTripConfig.preferredMethod,
                spotNameHint = navigationMetrics?.targetName ?: "موقع صيد (${activeTripConfig.targetSpecies})",
                onSaveCatch = { species, method, abundance, spotName ->
                    saveCatchLogNow(species, method, abundance, spotName)
                },
                onDismiss = { showQuickCatchDialog = false }
            )
        }

        if (showSmartAdvisorSheet) {
            SmartMarineAdvisorSheet(
                tripConfig = activeTripConfig,
                offlineRec = offlineAiRec,
                cachedGeminiAdvice = cachedGeminiAdvice,
                recentLogs = fishingLogs,
                isLoadingGemini = isLoadingGemini,
                geminiError = geminiError,
                onRefreshGeminiAdvice = { requestGeminiAdvice() },
                onNavigateToSpot = { spot ->
                    showSmartAdvisorSheet = false
                    startRouteOnMap(
                        WaypointEntity(
                            name = spot.name,
                            latitude = spot.latitude,
                            longitude = spot.longitude,
                            category = WaypointCategory.FISHING_SPOT,
                            notes = spot.reasonAr
                        ),
                        switchToMap = true
                    )
                },
                onOpenTripSetup = {
                    showSmartAdvisorSheet = false
                    showTripSetupDialog = true
                },
                onOpenQuickCatchLog = {
                    showSmartAdvisorSheet = false
                    showQuickCatchDialog = true
                },
                onDismiss = { showSmartAdvisorSheet = false }
            )
        }

        if (showSosConfirmDialog) {
            AlertDialog(
                onDismissRequest = { showSosConfirmDialog = false },
                title = {
                    Text("إرسال نداء استغاثة عاجل (SOS)", fontWeight = FontWeight.Bold)
                },
                text = {
                    Text(
                        "سيتم بث موقعك الحالي فوراً إلى ${nearbyState.connectedCount} قارب متصل عبر البلوتوث و Wi-Fi Direct."
                    )
                },
                confirmButton = {
                    Button(
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 46.dp),
                        onClick = {
                            showSosConfirmDialog = false
                            val fix = currentFix ?: return@Button
                            val boatLabel = "قارب-${subState.deviceId.takeLast(4)}"
                            val sent = nearbyManager.sendPacketToConnectedBoats(
                                SharedMarinePacket(
                                    type = MarineSharePacketType.SOS_DISTRESS,
                                    senderBoat = boatLabel,
                                    title = "نداء استغاثة عاجل SOS من $boatLabel",
                                    latitude = fix.latitude,
                                    longitude = fix.longitude,
                                    notes = "السرعة ${"%.1f".format(fix.speedKnots)} عقدة"
                                )
                            )
                            scope.launch {
                                snackbarHostState.showSnackbar("تم إرسال نداء SOS إلى $sent قارب")
                            }
                        }
                    ) {
                        Text("إرسال SOS الآن", fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            showSosConfirmDialog = false
                            showNearbyShareDialog = true
                        }
                    ) {
                        Text("إدارة القوارب")
                    }
                }
            )
        }

        if (showSaveOptionsDialog) {
            AlertDialog(
                onDismissRequest = { showSaveOptionsDialog = false },
                title = { Text("حفظ نقطة بحرية متخصصة", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                showSaveOptionsDialog = false
                                saveWaypointNow(WaypointCategory.FISHING_SPOT)
                            },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text("حفظ كموقع صيد", maxLines = 2)
                        }
                        Button(
                            onClick = {
                                showSaveOptionsDialog = false
                                saveWaypointNow(WaypointCategory.SIGNAL_COVERAGE)
                            },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text("حفظ كنقطة تغطية اتصال", maxLines = 2)
                        }
                        Button(
                            onClick = {
                                showSaveOptionsDialog = false
                                saveWaypointNow(WaypointCategory.HAZARD_REEF)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text("تحديد منطقة خطر / شعاب", maxLines = 2)
                        }
                        OutlinedButton(
                            onClick = {
                                showSaveOptionsDialog = false
                                if (!subscriptionManager.canUseVoiceNotes()) {
                                    upgradeGateFeature = "الملاحظات الصوتية للمواقع"
                                } else if (isRecordingVoice) {
                                    val file = voiceRecorder.stopRecording()
                                    isRecordingVoice = false
                                    saveWaypointNow(WaypointCategory.FISHING_SPOT, file?.absolutePath)
                                } else if (!hasAudioPermission) {
                                    audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                } else {
                                    voiceRecorder.startRecording()
                                        .onSuccess { isRecordingVoice = true }
                                        .onFailure {
                                            scope.launch { snackbarHostState.showSnackbar("تعذر بدء التسجيل الصوتي") }
                                        }
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text(
                                text = if (isRecordingVoice) "إيقاف وحفظ الملاحظة الصوتية" else "تسجيل ملاحظة صوتية للموقع",
                                maxLines = 2,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showSaveOptionsDialog = false }) {
                        Text("إلغاء")
                    }
                }
            )
        }

        if (showNearbyShareDialog) {
            NearbyShareDialog(
                nearbyManager = nearbyManager,
                deviceId = subState.deviceId,
                currentFix = currentFix,
                savedWaypoints = waypoints,
                preselectedWaypoint = preselectedShareWaypoint,
                onNavigateToPacket = { pkt ->
                    val pktWp = WaypointEntity(
                        name = pkt.title,
                        latitude = pkt.latitude,
                        longitude = pkt.longitude,
                        category = pkt.type.category,
                        notes = pkt.notes
                    )
                    showNearbyShareDialog = false
                    startRouteOnMap(pktWp, switchToMap = false)
                    activeView = BaharViewMode.COMPASS
                },
                onDismiss = { showNearbyShareDialog = false }
            )
        }

        if (showMapDownloadSettingsDialog) {
            val targetLat = currentFix?.takeIf { it.latitude != 0.0 || it.longitude != 0.0 }?.latitude
                ?: initialAnchorLat
            val targetLon = currentFix?.takeIf { it.latitude != 0.0 || it.longitude != 0.0 }?.longitude
                ?: initialAnchorLon
            MapDownloadSettingsDialog(
                isFirstRunPrompt = isFirstRunMapPrompt,
                targetLat = targetLat,
                targetLon = targetLon,
                isNightAmoled = isNightAmoled,
                autoCacheManager = autoCacheManager,
                offlineMapManager = offlineMapManager,
                onOpenOfflineMapsScreen = { activeView = BaharViewMode.OFFLINE_MAPS },
                onDismiss = {
                    showMapDownloadSettingsDialog = false
                    isFirstRunMapPrompt = false
                }
            )
        }

        if (showFamilySafetySettingsDialog) {
            FamilySafetySettingsDialog(
                initialProfile = familyProfile,
                onSaveProfile = { name: String, contacts: List<FamilyContact> ->
                    familySafetyManager.saveProfile(name, contacts)
                    scope.launch { snackbarHostState.showSnackbar("تم حفظ إعدادات أهل الصياد بنجاح ✓") }
                },
                onDismiss = { showFamilySafetySettingsDialog = false }
            )
        }

        if (showFamilyMessageDispatchDialog) {
            FamilyMessageDispatchDialog(
                title = familyDispatchTitle,
                subtitle = familyDispatchSubtitle,
                messageText = familyDispatchMessage,
                profile = familyProfile,
                onEditContacts = {
                    showFamilyMessageDispatchDialog = false
                    showFamilySafetySettingsDialog = true
                },
                onMarkSentOrDone = {
                    if (familyDispatchType == 1) {
                        familySafetyManager.completeSafeReturnAndClear()
                    }
                    showFamilyMessageDispatchDialog = false
                    scope.launch { snackbarHostState.showSnackbar("تم إرسال الإشعار بنجاح ✓") }
                },
                onDismiss = {
                    showFamilyMessageDispatchDialog = false
                }
            )
        }

        editingWaypoint?.let { wpToEdit ->
            WaypointEditorDialog(
                initialWaypoint = wpToEdit,
                defaultLatitude = wpToEdit.latitude,
                defaultLongitude = wpToEdit.longitude,
                suggestedIndex = waypoints.size + 1,
                onSave = { newName, newCategory, newLat, newLon, newNotes ->
                    scope.launch {
                        val updated = wpToEdit.copy(
                            name = newName,
                            category = newCategory,
                            latitude = newLat,
                            longitude = newLon,
                            notes = newNotes
                        )
                        db.waypointDao().update(updated)
                        if (targetWaypoint?.id == updated.id) {
                            targetWaypoint = updated
                        }
                        editingWaypoint = null
                        snackbarHostState.showSnackbar("تم تحديث \"${updated.name}\" ✓")
                    }
                },
                onDismiss = { editingWaypoint = null }
            )
        }

        if (showCreateWaypointDialog) {
            val validFix = currentFix?.takeIf { it.latitude != 0.0 || it.longitude != 0.0 }
            val seed = createWaypointSeed
            WaypointEditorDialog(
                initialWaypoint = seed?.copy(id = 0),
                defaultLatitude = seed?.latitude ?: validFix?.latitude ?: initialAnchorLat,
                defaultLongitude = seed?.longitude ?: validFix?.longitude ?: initialAnchorLon,
                suggestedIndex = waypoints.size + 1,
                onSave = { newName, newCategory, newLat, newLon, newNotes ->
                    scope.launch {
                        val count = db.waypointDao().getCount()
                        if (!subscriptionManager.canAddWaypoint(count)) {
                            showCreateWaypointDialog = false
                            createWaypointSeed = null
                            upgradeGateFeature = "حفظ أكثر من ${SubscriptionManager.MAX_FREE_WAYPOINTS} نقاط بحرية"
                        } else {
                            db.waypointDao().insert(
                                WaypointEntity(
                                    name = newName,
                                    latitude = newLat,
                                    longitude = newLon,
                                    category = newCategory,
                                    notes = newNotes
                                )
                            )
                            showCreateWaypointDialog = false
                            createWaypointSeed = null
                            snackbarHostState.showSnackbar("تم حفظ \"$newName\" بنجاح ✓")
                        }
                    }
                },
                onDismiss = {
                    showCreateWaypointDialog = false
                    createWaypointSeed = null
                }
            )
        }

        deletingWaypoint?.let { wpToDelete ->
            WaypointDeleteConfirmDialog(
                waypoint = wpToDelete,
                onConfirmDelete = {
                    deletingWaypoint = null
                    deleteWaypointNow(wpToDelete)
                },
                onDismiss = { deletingWaypoint = null }
            )
        }

        if (showShareExportDialog) {
            ShareAndExportDialog(
                waypointsCount = waypoints.size,
                trackPointsCount = trackPoints.size,
                isProActive = subState.isCurrentlyActive(),
                onShareGpxWhatsApp = { includeTracks ->
                    exportGpxAndShare(includeTracks = includeTracks, preferWhatsApp = true)
                },
                onShareGpxGeneral = { includeTracks ->
                    exportGpxAndShare(includeTracks = includeTracks, preferWhatsApp = false)
                },
                onSaveGpxToDownloads = { includeTracks ->
                    exportGpxToDownloads(includeTracks = includeTracks)
                },
                onImportGpxFile = {
                    importGpxLauncher.launch(arrayOf("*/*"))
                },
                onShareMapSnapshotWhatsApp = {
                    requestMapSnapshotExport(MapSnapshotDestination.SHARE_WHATSAPP)
                },
                onShareMapSnapshotGeneral = {
                    requestMapSnapshotExport(MapSnapshotDestination.SHARE_GENERAL)
                },
                onSaveMapSnapshotToGallery = {
                    requestMapSnapshotExport(MapSnapshotDestination.SAVE_GALLERY)
                },
                onDismiss = { showShareExportDialog = false }
            )
        }

        if (showManualCoordinateDialog) {
            val validFix = currentFix?.takeIf { it.latitude != 0.0 || it.longitude != 0.0 }
            ManualCoordinateInputDialog(
                defaultLatitude = validFix?.latitude ?: initialAnchorLat,
                defaultLongitude = validFix?.longitude ?: initialAnchorLon,
                suggestedIndex = waypoints.size + 1,
                initialFormat = coordinateFormat,
                onNavigateImmediately = { wp ->
                    showManualCoordinateDialog = false
                    startRouteOnMap(wp, switchToMap = false)
                    activeView = BaharViewMode.COMPASS
                },
                onSaveNewWaypoint = { wp ->
                    scope.launch {
                        val count = db.waypointDao().getCount()
                        if (!subscriptionManager.canAddWaypoint(count)) {
                            showManualCoordinateDialog = false
                            upgradeGateFeature = "حفظ أكثر من ${SubscriptionManager.MAX_FREE_WAYPOINTS} نقاط بحرية"
                        } else {
                            db.waypointDao().insert(wp)
                            showManualCoordinateDialog = false
                            snackbarHostState.showSnackbar("تم حفظ \"${wp.name}\" بنجاح ✓")
                        }
                    }
                },
                onDismiss = { showManualCoordinateDialog = false }
            )
        }

        if (showCoordinateFormatDialog) {
            CoordinateFormatSettingsDialog(
                currentFormat = coordinateFormat,
                onSelectFormat = { chosen ->
                    CoordinateUtils.setDisplayFormat(context, chosen)
                    scope.launch {
                        snackbarHostState.showSnackbar("تم ضبط صيغة العرض: ${chosen.shortLabelAr}")
                    }
                },
                onDismiss = { showCoordinateFormatDialog = false }
            )
        }

        upgradeGateFeature?.let { feature ->
            UpgradeGateDialog(
                deviceId = subState.deviceId,
                lockedFeatureName = feature,
                onActivateOfflineKey = { key ->
                    val res = subscriptionManager.activateWithOfflineKey(key)
                    res.valid to res.reason
                },
                onDismiss = { upgradeGateFeature = null }
            )
        }
    }
}
