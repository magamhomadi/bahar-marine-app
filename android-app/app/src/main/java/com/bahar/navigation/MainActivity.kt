package com.bahar.navigation

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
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
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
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
import com.bahar.navigation.data.local.MarineZoneEntity
import com.bahar.navigation.data.local.MarineZoneType
import com.bahar.navigation.data.local.SignalSpotEntity
import com.bahar.navigation.data.local.TrackPointEntity
import com.bahar.navigation.data.local.WaypointCategory
import com.bahar.navigation.data.local.WaypointEntity
import com.bahar.navigation.license.FishermanRegistrationManager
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
import com.bahar.navigation.ui.components.AppUpdateDialog
import com.bahar.navigation.ui.components.BaharIcons
import com.bahar.navigation.ui.components.CoordinateFormatSettingsDialog
import com.bahar.navigation.ui.components.FamilyMessageDispatchDialog
import com.bahar.navigation.ui.components.FamilySafetySettingsDialog
import com.bahar.navigation.ui.components.ManualCoordinateInputDialog
import com.bahar.navigation.ui.components.MapDownloadSettingsDialog
import com.bahar.navigation.ui.components.MarineWeatherForecastCard
import com.bahar.navigation.ui.components.MoonTideOnlyCard
import com.bahar.navigation.ui.components.NearbyShareDialog
import com.bahar.navigation.ui.components.QuickCatchLogDialog
import com.bahar.navigation.ui.components.ShareAndExportDialog
import com.bahar.navigation.ui.components.SmartMarineAdvisorSheet
import com.bahar.navigation.ui.components.TripSetupDialog
import com.bahar.navigation.ui.components.UpgradeGateDialog
import com.bahar.navigation.ui.components.WaypointDeleteConfirmDialog
import com.bahar.navigation.ui.components.WaypointEditorDialog
import com.bahar.navigation.ui.screens.CompassNavigationScreen
import com.bahar.navigation.ui.screens.FocusedTripHighlight
import com.bahar.navigation.ui.screens.MapLibreScreen
import com.bahar.navigation.ui.screens.MarineMapFilter
import com.bahar.navigation.ui.screens.OfflineMapsScreen
import com.bahar.navigation.ui.screens.PastTripRecord
import com.bahar.navigation.ui.screens.PastTripsScreen
import com.bahar.navigation.ui.screens.RegistrationGateScreen
import com.bahar.navigation.ui.screens.TermsAndPrivacyScreen
import com.bahar.navigation.ui.screens.buildPastTripRecords
import com.bahar.navigation.ui.theme.BaharTheme
import com.bahar.navigation.update.AppUpdateManager
import com.bahar.navigation.update.AppUpdateStage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Locale

enum class BaharViewMode(val labelAr: String) {
    MAP("الخريطة"),
    COMPASS("البوصلة"),
    WEATHER("الطقس البحري"),
    MOON_TIDES("القمر والمد"),
    WAYPOINTS("نقاطي"),
    TRIPS("رحلاتي السابقة"),
    OFFLINE_MAPS("الساحل")
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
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
        val registrationManager = FishermanRegistrationManager(this)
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
        val appUpdateManager = AppUpdateManager(this)

        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                BaharRootApp(
                    db = db,
                    subscriptionManager = subscriptionManager,
                    registrationManager = registrationManager,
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
                    appUpdateManager = appUpdateManager,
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
    registrationManager: FishermanRegistrationManager,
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
    appUpdateManager: AppUpdateManager,
    onStartTrackService: (String) -> Unit,
    onStopTrackService: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val snackbarHostState = remember { SnackbarHostState() }
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    var isNightAmoled by remember { mutableStateOf(false) }
    var isPowerSaveNightCompass by remember { mutableStateOf(false) }
    var showSignalSpotsOnMap by remember { mutableStateOf(true) }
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
    var editingMarineZone by remember { mutableStateOf<MarineZoneEntity?>(null) }
    var deletingMarineZone by remember { mutableStateOf<MarineZoneEntity?>(null) }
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
    var showTermsAndPrivacyDialog by remember { mutableStateOf(false) }
    var isRulerActive by remember { mutableStateOf(false) }
    var isCrosshairRouteBuilderActive by remember { mutableStateOf(false) }
    var familyDispatchTitle by remember { mutableStateOf("") }
    var familyDispatchSubtitle by remember { mutableStateOf("") }
    var familyDispatchMessage by remember { mutableStateOf("") }
    var familyDispatchType by remember { mutableIntStateOf(0) }

    val updateState by appUpdateManager.state.collectAsState()
    val coordinateFormat by CoordinateUtils.displayFormat.collectAsState()
    val tripComputerState by TripComputer.state.collectAsState()
    val subState by subscriptionManager.state.collectAsState()
    val fishermanProfile by registrationManager.profile.collectAsState()
    var hasEnteredAppAfterReg by remember { mutableStateOf(fishermanProfile.isRegistered) }
    val waypoints by db.waypointDao().observeAll().collectAsState(initial = emptyList())
    val marineZones by db.marineZoneDao().observeAll().collectAsState(initial = emptyList())
    val tracks by db.trackDao().observeAllTracks().collectAsState(initial = emptyList())
    val trackPoints by db.trackDao().observeAllPoints().collectAsState(initial = emptyList())
    val fishingLogs by db.fishingLogDao().observeAll().collectAsState(initial = emptyList())
    val pastTrips = remember(fishingLogs, tracks, trackPoints) {
        buildPastTripRecords(
            fishingLogs = fishingLogs,
            tracks = tracks,
            trackPoints = trackPoints
        )
    }
    var focusedTripHighlight by remember { mutableStateOf<FocusedTripHighlight?>(null) }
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
        if (autoCacheManager.isOnline()) {
            launch {
                environmentRepo.syncOverpassReefsAndShoals(db, initialAnchorLat, initialAnchorLon)
            }
        }
    }

    LaunchedEffect(fishermanProfile.isRegistered, fishermanProfile.firestoreSynced) {
        if (fishermanProfile.isRegistered && !fishermanProfile.firestoreSynced && autoCacheManager.isOnline()) {
            registrationManager.syncPendingIfNeeded()
        }
    }

    LaunchedEffect(currentFix?.latitude, currentFix?.longitude) {
        if (!autoCacheManager.isOnline()) return@LaunchedEffect
        val validFix = currentFix?.takeIf { it.latitude != 0.0 || it.longitude != 0.0 }
        val lat = validFix?.latitude ?: initialAnchorLat
        val lon = validFix?.longitude ?: initialAnchorLon

        launch {
            environmentRepo.syncOverpassReefsAndShoals(db, lat, lon)
        }

        val now = System.currentTimeMillis()
        val cached = environmentRepo.weatherCache.value
        val needsRefresh = cached.isFallbackEstimate ||
            cached.hours48.isEmpty() ||
            cached.hours5Days.size < 72 ||
            (now - cached.updatedAtEpochMs) > 2L * 3_600_000L
        if (!needsRefresh) return@LaunchedEffect

        environmentRepo.refreshWeatherFor5Days(lat, lon)
    }

    LaunchedEffect(Unit) {
        appUpdateManager.checkForUpdate(manualTrigger = false)
    }

    LaunchedEffect(Unit) {
        while (true) {
            batteryPercent = environmentRepo.readBatteryPercent()
            delay(30_000L)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    var isAppForegroundResumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    var isBoatStationaryIdle by remember { mutableStateOf(false) }
    var stationaryAnchorFix by remember { mutableStateOf<MarineLocationFix?>(null) }
    var stationarySinceMs by remember { mutableLongStateOf(0L) }
    var lastTouchOrMoveMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    isAppForegroundResumed = true
                    lastTouchOrMoveMs = System.currentTimeMillis()
                }
                Lifecycle.Event.ON_PAUSE,
                Lifecycle.Event.ON_STOP -> {
                    isAppForegroundResumed = false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Stop SensorManager (compass) automatically in onPause / onStop
    LaunchedEffect(isAppForegroundResumed) {
        if (!isAppForegroundResumed) return@LaunchedEffect
        compassEngine.observeCompass().collect { reading ->
            compassReading = reading
        }
    }

    // Monitor boat stationary periods (> 2 minutes at < 0.5 kt) to throttle GPS to 25s
    LaunchedEffect(isAppForegroundResumed, hasLocationPermission, isBoatStationaryIdle) {
        if (!isAppForegroundResumed || !hasLocationPermission || isBoatStationaryIdle) {
            return@LaunchedEffect
        }
        while (true) {
            delay(10_000L)
            val now = System.currentTimeMillis()
            val anchorSince = stationarySinceMs
            val idleElapsed = if (anchorSince > 0L) {
                minOf(now - anchorSince, now - lastTouchOrMoveMs)
            } else {
                0L
            }
            val speedKnots = currentFix?.speedKnots ?: 0.0
            if (anchorSince > 0L && speedKnots < 0.5 && idleElapsed >= 120_000L) {
                isBoatStationaryIdle = true
            }
        }
    }

    // Active 1s GPS updates in foreground, auto-throttled to 25s when stationary, stopped onPause/onStop
    LaunchedEffect(
        hasLocationPermission,
        hasEnteredAppAfterReg,
        fishermanProfile.termsAcceptedV1,
        isAppForegroundResumed,
        isBoatStationaryIdle
    ) {
        if (!fishermanProfile.termsAcceptedV1 || !hasEnteredAppAfterReg || !isAppForegroundResumed) {
            return@LaunchedEffect
        }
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
            val intervalMs = if (isBoatStationaryIdle) 25_000L else 1000L
            gpsEngine.observeMarineLocation(
                intervalMs = intervalMs,
                minDistanceM = 0f
            ).collect { fix ->
                currentFix = fix
                ActiveNavigationHolder.updateLiveLocation(fix)
                TripComputer.onLocationFix(fix)

                val now = System.currentTimeMillis()
                val anchor = stationaryAnchorFix
                val movedMeters = if (anchor != null) {
                    OfflineGpsEngine.distanceMeters(
                        anchor.latitude,
                        anchor.longitude,
                        fix.latitude,
                        fix.longitude
                    )
                } else {
                    0.0
                }
                if (fix.speedKnots >= 0.5 || movedMeters >= 6.0) {
                    stationaryAnchorFix = fix
                    stationarySinceMs = now
                    lastTouchOrMoveMs = now
                    if (isBoatStationaryIdle) {
                        isBoatStationaryIdle = false
                    }
                } else {
                    if (stationaryAnchorFix == null) {
                        stationaryAnchorFix = fix
                    }
                    if (stationarySinceMs == 0L) {
                        stationarySinceMs = now
                    }
                }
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
            val allTracks = if (includeTracks) db.trackDao().getAllTracks() else emptyList()
            val gpxXml = withContext(Dispatchers.IO) {
                GpxAndMapExporter.buildGpxXml(
                    waypoints = allWaypoints,
                    trackPoints = trackPoints,
                    includeTracks = includeTracks,
                    tracks = allTracks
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
                val allTracks = if (includeTracks) db.trackDao().getAllTracks() else emptyList()
                val gpxXml = withContext(Dispatchers.IO) {
                    GpxAndMapExporter.buildGpxXml(
                        waypoints = allWaypoints,
                        trackPoints = trackPoints,
                        includeTracks = includeTracks,
                        tracks = allTracks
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
            val nowMs = System.currentTimeMillis()
            val nowHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            val currentTide = weatherCache.resolveCurrentHour()?.tidePhaseLabel
                ?: weatherCache.hours48.firstOrNull()?.tidePhaseLabel
                ?: weatherCache.nextHighTideLabel

            val candidateTrack = withContext(Dispatchers.IO) {
                val active = db.trackDao().getActiveTrack()
                if (active != null) {
                    active
                } else {
                    val latest = db.trackDao().getLatestTrack()
                    val isRecent = latest != null &&
                        (nowMs - (latest.endedAtEpochMs ?: latest.startedAtEpochMs)) <= 30L * 60_000L
                    val alreadyLinked = latest != null && db.fishingLogDao().countByTrackId(latest.id) > 0
                    if (isRecent && !alreadyLinked) latest else null
                }
            }

            val linkedTrackPoints: List<TrackPointEntity> = if (candidateTrack != null) {
                withContext(Dispatchers.IO) {
                    db.trackDao().getPointsForTrack(candidateTrack.id)
                }
            } else {
                emptyList()
            }

            val computedDurationMs = when {
                candidateTrack != null -> {
                    val endMs = candidateTrack.endedAtEpochMs ?: nowMs
                    (endMs - candidateTrack.startedAtEpochMs).coerceAtLeast(0L)
                }
                activeTripConfig.startedAtMs > 0L -> (nowMs - activeTripConfig.startedAtMs).coerceAtLeast(0L)
                tripComputerState.movingTimeMs > 0L -> tripComputerState.movingTimeMs
                else -> 0L
            }

            val computedDistanceM = when {
                candidateTrack != null && candidateTrack.distanceMeters > 0.0 -> candidateTrack.distanceMeters
                linkedTrackPoints.size >= 2 -> {
                    var sum = 0.0
                    for (i in 0 until linkedTrackPoints.size - 1) {
                        sum += OfflineGpsEngine.distanceMeters(
                            linkedTrackPoints[i].latitude,
                            linkedTrackPoints[i].longitude,
                            linkedTrackPoints[i + 1].latitude,
                            linkedTrackPoints[i + 1].longitude
                        )
                    }
                    sum
                }
                tripComputerState.totalDistanceMeters > 0.0 -> tripComputerState.totalDistanceMeters
                else -> 0.0
            }

            db.fishingLogDao().insert(
                FishingLogEntity(
                    spotName = spotName,
                    latitude = lat,
                    longitude = lon,
                    fishSpecies = species,
                    method = method,
                    abundance = abundance,
                    hourOfDay = nowHour,
                    windKnots = weatherCache.activeWindKnots(),
                    waveMeters = weatherCache.activeWaveMeters(),
                    tideLabel = currentTide,
                    trackId = candidateTrack?.id,
                    durationMs = computedDurationMs,
                    distanceMeters = computedDistanceM
                )
            )
            showQuickCatchDialog = false
            snackbarHostState.showSnackbar("تم تسجيل حصيلة ($species · ${abundance.labelAr}) في السجل ✓")
        }
    }

    fun viewTripOnMap(trip: PastTripRecord) {
        scope.launch {
            val fullPoints = if (trip.trackId != null) {
                withContext(Dispatchers.IO) {
                    db.trackDao().getPointsForTrack(trip.trackId)
                }
            } else {
                trip.trackPoints
            }
            val fallbackLat = if (trip.latitude != 0.0 || trip.longitude != 0.0) {
                trip.latitude
            } else {
                fullPoints.firstOrNull()?.latitude ?: initialAnchorLat
            }
            val fallbackLon = if (trip.latitude != 0.0 || trip.longitude != 0.0) {
                trip.longitude
            } else {
                fullPoints.firstOrNull()?.longitude ?: initialAnchorLon
            }
            focusedTripHighlight = FocusedTripHighlight(
                requestNonce = System.currentTimeMillis(),
                title = trip.title,
                trackId = trip.trackId,
                latitude = fallbackLat,
                longitude = fallbackLon,
                trackPoints = fullPoints
            )
            activeView = BaharViewMode.MAP
        }
    }

    fun shareTripGpx(trip: PastTripRecord) {
        scope.launch {
            val fullPoints = if (trip.trackId != null) {
                withContext(Dispatchers.IO) {
                    db.trackDao().getPointsForTrack(trip.trackId)
                }
            } else {
                trip.trackPoints
            }
            val desc = "${trip.fishSpecies} · ${trip.methodLabel} · الوفرة: ${trip.abundanceLabel} · المسافة: ${String.format(Locale.US, "%.2f", trip.distanceNm)} NM"
            val gpxXml = withContext(Dispatchers.IO) {
                GpxAndMapExporter.buildSingleTripGpxXml(
                    tripTitle = trip.title,
                    timestampMs = trip.timestampMs,
                    latitude = trip.latitude,
                    longitude = trip.longitude,
                    description = desc,
                    trackPoints = fullPoints
                )
            }
            val fileResult = withContext(Dispatchers.IO) {
                runCatching {
                    val fileName = GpxAndMapExporter.buildTripGpxFileName()
                    GpxAndMapExporter.writeGpxToCacheFile(context, fileName, gpxXml)
                }
            }
            fileResult.onFailure { err ->
                snackbarHostState.showSnackbar("تعذر تجهيز ملف GPX للرحلة: ${err.localizedMessage ?: "خطأ"}")
            }.onSuccess { file ->
                GpxAndMapExporter.shareFileViaProvider(
                    context = context,
                    file = file,
                    mimeType = "*/*",
                    chooserTitle = "مشاركة مسار الرحلة (GPX)",
                    extraText = "مسار رحلة الصيد \"${trip.title}\" من تطبيق بحّار (${String.format(Locale.US, "%.2f", trip.distanceNm)} ميل بحري)",
                    preferWhatsApp = false
                ).onFailure {
                    snackbarHostState.showSnackbar("تعذر فتح تطبيق المشاركة")
                }
            }
        }
    }

    fun deleteTripRecord(trip: PastTripRecord) {
        scope.launch {
            withContext(Dispatchers.IO) {
                if (trip.logId != null) {
                    db.fishingLogDao().deleteById(trip.logId)
                }
                if (trip.trackId != null) {
                    val remainingRefs = db.fishingLogDao().countByTrackId(trip.trackId)
                    if (remainingRefs == 0) {
                        db.trackDao().deleteTrackById(trip.trackId)
                    }
                }
            }
            if (trip.trackId != null && focusedTripHighlight?.trackId == trip.trackId) {
                focusedTripHighlight = null
            }
            snackbarHostState.showSnackbar("تم حذف الرحلة من السجل ✓")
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
            val validFix = currentFix?.takeIf { it.latitude != 0.0 || it.longitude != 0.0 }
            val lat = validFix?.latitude ?: initialAnchorLat
            val lon = validFix?.longitude ?: initialAnchorLon
            if (autoCacheManager.isOnline()) {
                launch {
                    environmentRepo.syncOverpassReefsAndShoals(db, lat, lon)
                }
            }
            environmentRepo.refreshWeatherFor5Days(lat, lon)
                .onSuccess {
                    snackbarHostState.showSnackbar("تم حفظ توقعات الطقس البحري لـ 5 أيام (صباحاً/مساءً) أوفلاين ✓")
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
        if (!fishermanProfile.termsAcceptedV1) {
            TermsAndPrivacyScreen(
                isMandatoryGate = true,
                acceptedAtMs = fishermanProfile.termsAcceptedAtMs,
                onAcceptAndContinue = {
                    registrationManager.acceptTermsV1()
                },
                onClose = {}
            )
        } else if (!hasEnteredAppAfterReg) {
            RegistrationGateScreen(
                profile = fishermanProfile,
                onSubmitRegistration = { fullName, phone ->
                    registrationManager.registerAndSync(fullName, phone)
                },
                onActivateOfflineKey = { key ->
                    val res = subscriptionManager.activateWithOfflineKey(key)
                    res.valid to res.reason
                },
                onContinueFreeVersion = {
                    hasEnteredAppAfterReg = true
                }
            )
        } else {
        val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

        @Composable
        fun BaharMoreOverflowMenu() {
            Box {
                IconButton(
                    onClick = { showMoreDropdown = true },
                    modifier = Modifier.size(38.dp)
                ) {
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
                        text = { Text("الانتقال: البوصلة", fontWeight = FontWeight.SemiBold) },
                        leadingIcon = { Icon(BaharIcons.CompassExplore, contentDescription = null) },
                        onClick = {
                            showMoreDropdown = false
                            activeView = BaharViewMode.COMPASS
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("الانتقال: الطقس البحري (5 أيام)", fontWeight = FontWeight.SemiBold) },
                        leadingIcon = { Icon(BaharIcons.SmartSparkle, contentDescription = null) },
                        onClick = {
                            showMoreDropdown = false
                            activeView = BaharViewMode.WEATHER
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("الانتقال: القمر والمد والجزر", fontWeight = FontWeight.SemiBold) },
                        leadingIcon = { Icon(BaharIcons.AnchorPort, contentDescription = null) },
                        onClick = {
                            showMoreDropdown = false
                            activeView = BaharViewMode.MOON_TIDES
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("الانتقال: نقاطي (${waypoints.size})", fontWeight = FontWeight.SemiBold) },
                        leadingIcon = { Icon(BaharIcons.BookmarksPoints, contentDescription = null) },
                        onClick = {
                            showMoreDropdown = false
                            activeView = BaharViewMode.WAYPOINTS
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("الانتقال: رحلاتي السابقة (${pastTrips.size})", fontWeight = FontWeight.SemiBold) },
                        leadingIcon = { Icon(BaharIcons.RouteLine, contentDescription = null) },
                        onClick = {
                            showMoreDropdown = false
                            activeView = BaharViewMode.TRIPS
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("الانتقال: الساحل والخرائط الأوفلاين", fontWeight = FontWeight.SemiBold) },
                        leadingIcon = { Icon(BaharIcons.CoastOffline, contentDescription = null) },
                        onClick = {
                            showMoreDropdown = false
                            activeView = BaharViewMode.OFFLINE_MAPS
                        }
                    )

                    HorizontalDivider()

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
                        text = { Text("الطقس البحري الدقيق (5 أيام)") },
                        onClick = {
                            showMoreDropdown = false
                            activeView = BaharViewMode.WEATHER
                        }
                    )

                    DropdownMenuItem(
                        text = { Text("القمر والمد والجزر الفلكي") },
                        onClick = {
                            showMoreDropdown = false
                            activeView = BaharViewMode.MOON_TIDES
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
                                text = "رسم مسار بالسهم على الخريطة",
                                fontWeight = FontWeight.SemiBold
                            )
                        },
                        trailingIcon = {
                            if (isCrosshairRouteBuilderActive) {
                                Icon(Icons.Default.Check, contentDescription = null)
                            }
                        },
                        onClick = {
                            isCrosshairRouteBuilderActive = !isCrosshairRouteBuilderActive
                            if (isCrosshairRouteBuilderActive) {
                                isRulerActive = false
                                activeView = BaharViewMode.MAP
                            }
                            showMoreDropdown = false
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
                                isCrosshairRouteBuilderActive = false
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

                    DropdownMenuItem(
                        text = { Text("شروط الاستخدام والخصوصية") },
                        leadingIcon = { Icon(BaharIcons.PolicyShield, contentDescription = null) },
                        onClick = {
                            showMoreDropdown = false
                            showTermsAndPrivacyDialog = true
                        }
                    )
                }
            }
        }

        @Composable
        fun BaharFloatingTopBar() {
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.80f),
                shape = RoundedCornerShape(18.dp),
                tonalElevation = 4.dp,
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            scope.launch { drawerState.open() }
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Menu,
                            contentDescription = "القائمة والتبويبات"
                        )
                    }

                    if (isLandscape) {
                        Text(
                            text = "بحّار",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 6.dp)
                        )
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End)
                    ) {
                        // أداة تحديد المسار بتحريك السهم (Crosshair Route Builder)
                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                isCrosshairRouteBuilderActive = !isCrosshairRouteBuilderActive
                                if (isCrosshairRouteBuilderActive) {
                                    isRulerActive = false
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 9.dp, vertical = 5.dp),
                            colors = if (isCrosshairRouteBuilderActive) {
                                ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.94f),
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            },
                            modifier = Modifier.defaultMinSize(minWidth = 1.dp, minHeight = 34.dp)
                        ) {
                            Icon(
                                imageVector = BaharIcons.CrosshairRoute,
                                contentDescription = "رسم مسار",
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "رسم مسار",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        // زر مشاركة الخريطة والنقاط مرفوعاً في الشريط العلوي بجانب بقية الأزرار
                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showShareExportDialog = true
                            },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 9.dp, vertical = 5.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.94f),
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier.defaultMinSize(minWidth = 1.dp, minHeight = 34.dp)
                        ) {
                            Icon(
                                imageVector = BaharIcons.Share,
                                contentDescription = "مشاركة الخريطة والنقاط",
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "مشاركة",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        // زر التبديل السريع بين الوضع الأفقي والعمودي (Chartplotter Mode)
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val activity = context.findActivity()
                                activity?.requestedOrientation = if (isLandscape) {
                                    ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                } else {
                                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                }
                            },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = BaharIcons.ScreenRotate,
                                contentDescription = if (isLandscape) "التبديل للوضع العمودي" else "التبديل للوضع الأفقي",
                                tint = if (isLandscape) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // المستشار البحري الذكي
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showSmartAdvisorSheet = true
                            },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = BaharIcons.SmartSparkle,
                                contentDescription = "المستشار البحري الذكي",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }

                        // توصيل بقارب بلوتوث / واي فاي
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                preselectedShareWaypoint = null
                                showNearbyShareDialog = true
                            },
                            modifier = Modifier.size(34.dp)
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

                        // فلترة النقاط
                        Box {
                            IconButton(
                                onClick = { showFilterDropdown = true },
                                modifier = Modifier.size(34.dp)
                            ) {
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
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (showSignalSpotsOnMap) {
                                                "إظهار نقاط تغطية الشبكة (📶)"
                                            } else {
                                                "نقاط تغطية الشبكة (📶) مخفية"
                                            },
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    },
                                    trailingIcon = {
                                        if (showSignalSpotsOnMap) {
                                            Icon(Icons.Default.Check, contentDescription = null)
                                        }
                                    },
                                    onClick = {
                                        showSignalSpotsOnMap = !showSignalSpotsOnMap
                                        showFilterDropdown = false
                                    }
                                )
                            }
                        }

                        BaharMoreOverflowMenu()
                    }
                }
            }
        }

        ModalNavigationDrawer(
            drawerState = drawerState,
            gesturesEnabled = drawerState.isOpen || activeView != BaharViewMode.MAP,
            modifier = Modifier.pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial)
                        lastTouchOrMoveMs = System.currentTimeMillis()
                        if (isBoatStationaryIdle) {
                            isBoatStationaryIdle = false
                            stationarySinceMs = 0L
                        }
                    }
                }
            },
            drawerContent = {
                ModalDrawerSheet(
                    modifier = Modifier.width(304.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "بحّار",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                        )
                        if (fishermanProfile.isRegistered) {
                            Text(
                                text = "${fishermanProfile.fullName} · ${fishermanProfile.phone}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 1.dp)
                            )
                        }
                        Text(
                            text = if (subState.isCurrentlyActive()) {
                                "باقة Pro مفعّلة ✓ — خرائط وملاحة بحرية"
                            } else {
                                "النسخة المجانية — ملاحة وخرائط الساحل"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                        val drawerScreens = listOf(
                            Triple(BaharViewMode.MAP, BaharIcons.MapNav, "الخريطة (كامل الشاشة)"),
                            Triple(BaharViewMode.COMPASS, BaharIcons.CompassExplore, BaharViewMode.COMPASS.labelAr),
                            Triple(BaharViewMode.WEATHER, BaharIcons.SmartSparkle, "${BaharViewMode.WEATHER.labelAr} (5 أيام)"),
                            Triple(BaharViewMode.MOON_TIDES, BaharIcons.AnchorPort, "${BaharViewMode.MOON_TIDES.labelAr} والجزر"),
                            Triple(BaharViewMode.WAYPOINTS, BaharIcons.BookmarksPoints, BaharViewMode.WAYPOINTS.labelAr),
                            Triple(BaharViewMode.TRIPS, BaharIcons.RouteLine, BaharViewMode.TRIPS.labelAr),
                            Triple(BaharViewMode.OFFLINE_MAPS, BaharIcons.CoastOffline, "${BaharViewMode.OFFLINE_MAPS.labelAr} والخرائط")
                        )
                        for ((mode, icon, label) in drawerScreens) {
                            NavigationDrawerItem(
                                label = {
                                    Text(
                                        text = label,
                                        fontWeight = if (activeView == mode) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                icon = { Icon(imageVector = icon, contentDescription = label) },
                                badge = when {
                                    mode == BaharViewMode.WAYPOINTS && waypoints.isNotEmpty() -> {
                                        { Text(waypoints.size.toString(), fontWeight = FontWeight.Bold) }
                                    }
                                    mode == BaharViewMode.TRIPS && pastTrips.isNotEmpty() -> {
                                        { Text(pastTrips.size.toString(), fontWeight = FontWeight.Bold) }
                                    }
                                    else -> null
                                },
                                selected = activeView == mode,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    activeView = mode
                                    scope.launch { drawerState.close() }
                                },
                                modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                            )
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                        Text(
                            text = "الإعدادات والأدوات",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                        )

                        NavigationDrawerItem(
                            label = { Text("مشاركة الخريطة والنقاط") },
                            icon = { Icon(BaharIcons.Share, contentDescription = null) },
                            selected = false,
                            onClick = {
                                scope.launch { drawerState.close() }
                                showShareExportDialog = true
                            },
                            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                        )
                        NavigationDrawerItem(
                            label = {
                                Text(if (activeTripConfig.isActive) "إعدادات رحلة الصيد الجارية" else "بدء رحلة صيد جديدة")
                            },
                            icon = { Icon(BaharIcons.FishCatch, contentDescription = null) },
                            selected = false,
                            onClick = {
                                scope.launch { drawerState.close() }
                                showTripSetupDialog = true
                            },
                            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                        )
                        NavigationDrawerItem(
                            label = { Text("تسجيل حصيلة الصيد (بضغطتين)") },
                            icon = { Icon(Icons.Default.Add, contentDescription = null) },
                            selected = false,
                            onClick = {
                                scope.launch { drawerState.close() }
                                showQuickCatchDialog = true
                            },
                            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                        )
                        NavigationDrawerItem(
                            label = { Text("المستشار البحري الذكي") },
                            icon = { Icon(BaharIcons.SmartSparkle, contentDescription = null) },
                            selected = false,
                            onClick = {
                                scope.launch { drawerState.close() }
                                showSmartAdvisorSheet = true
                            },
                            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                        )
                        NavigationDrawerItem(
                            label = { Text("إدخال إحداثيات يدوياً (ماجلان)") },
                            icon = { Icon(BaharIcons.AddLocation, contentDescription = null) },
                            selected = false,
                            onClick = {
                                scope.launch { drawerState.close() }
                                showManualCoordinateDialog = true
                            },
                            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                        )
                        NavigationDrawerItem(
                            label = {
                                Text(if (isCrosshairRouteBuilderActive) "إغلاق رسم المسار بالسهم ✓" else "رسم مسار بالسهم على الخريطة")
                            },
                            icon = { Icon(BaharIcons.CrosshairRoute, contentDescription = null) },
                            selected = isCrosshairRouteBuilderActive,
                            onClick = {
                                isCrosshairRouteBuilderActive = !isCrosshairRouteBuilderActive
                                if (isCrosshairRouteBuilderActive) {
                                    isRulerActive = false
                                    activeView = BaharViewMode.MAP
                                }
                                scope.launch { drawerState.close() }
                            },
                            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                        )
                        NavigationDrawerItem(
                            label = { Text(if (isRulerActive) "إيقاف قياس المسافة ✓" else "قياس المسافة على الخريطة") },
                            icon = { Icon(BaharIcons.RouteLine, contentDescription = null) },
                            selected = isRulerActive,
                            onClick = {
                                isRulerActive = !isRulerActive
                                if (isRulerActive) {
                                    isCrosshairRouteBuilderActive = false
                                    activeView = BaharViewMode.MAP
                                }
                                scope.launch { drawerState.close() }
                            },
                            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                        )
                        NavigationDrawerItem(
                            label = { Text(if (isRecordingTrack) "إيقاف تسجيل المسار" else "بدء تسجيل مسار الرحلة") },
                            icon = { Icon(BaharIcons.MyLocationTarget, contentDescription = null) },
                            selected = isRecordingTrack,
                            onClick = {
                                scope.launch { drawerState.close() }
                                toggleTrackRecording()
                            },
                            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                        )

                        HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))

                        NavigationDrawerItem(
                            label = { Text("رابط وتحميل الخريطة الأوفلاين") },
                            icon = { Icon(BaharIcons.FileDownload, contentDescription = null) },
                            selected = false,
                            onClick = {
                                scope.launch { drawerState.close() }
                                isFirstRunMapPrompt = false
                                showMapDownloadSettingsDialog = true
                            },
                            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                        )
                        NavigationDrawerItem(
                            label = { Text(if (isNightAmoled) "الوضع النهاري الساطع" else "الوضع الليلي AMOLED") },
                            icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                            selected = isNightAmoled,
                            onClick = {
                                isNightAmoled = !isNightAmoled
                                scope.launch { drawerState.close() }
                            },
                            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                        )
                        NavigationDrawerItem(
                            label = {
                                Text(
                                    if (isPowerSaveNightCompass) {
                                        "البوصلة الليلية الموفّرة (مفعّلة ✓)"
                                    } else {
                                        "البوصلة الليلية الموفّرة للطاقة (AMOLED)"
                                    }
                                )
                            },
                            icon = { Icon(BaharIcons.CompassExplore, contentDescription = null) },
                            selected = activeView == BaharViewMode.COMPASS && isPowerSaveNightCompass,
                            onClick = {
                                isPowerSaveNightCompass = !isPowerSaveNightCompass
                                if (isPowerSaveNightCompass) {
                                    activeView = BaharViewMode.COMPASS
                                }
                                scope.launch { drawerState.close() }
                            },
                            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                        )
                        NavigationDrawerItem(
                            label = { Text("صيغة الإحداثيات (${coordinateFormat.shortLabelAr})") },
                            icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                            selected = false,
                            onClick = {
                                scope.launch { drawerState.close() }
                                showCoordinateFormatDialog = true
                            },
                            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                        )
                        NavigationDrawerItem(
                            label = { Text("إعدادات أمان وطمأنة الأهل") },
                            icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                            selected = false,
                            onClick = {
                                scope.launch { drawerState.close() }
                                showFamilySafetySettingsDialog = true
                            },
                            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                        )
                        NavigationDrawerItem(
                            label = {
                                Text(if (isLandscape) "تبديل الخريطة للوضع العمودي" else "تبديل الخريطة للوضع الأفقي (ملاحة)")
                            },
                            icon = { Icon(BaharIcons.ScreenRotate, contentDescription = null) },
                            selected = isLandscape,
                            onClick = {
                                scope.launch { drawerState.close() }
                                val activity = context.findActivity()
                                activity?.requestedOrientation = if (isLandscape) {
                                    ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                } else {
                                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                }
                            },
                            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                        )
                        NavigationDrawerItem(
                            label = {
                                Text("التحقق من تحديثات التطبيق (v${BuildConfig.VERSION_NAME})")
                            },
                            icon = { Icon(BaharIcons.SystemUpdate, contentDescription = null) },
                            badge = if (updateState.candidate != null) {
                                { Text("جديد", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold) }
                            } else null,
                            selected = false,
                            onClick = {
                                scope.launch {
                                    drawerState.close()
                                    val candidate = appUpdateManager.checkForUpdate(manualTrigger = true).getOrNull()
                                    if (candidate == null && appUpdateManager.state.value.stage == AppUpdateStage.IDLE) {
                                        snackbarHostState.showSnackbar("أنت تستخدم أحدث إصدار من بحّار (v${BuildConfig.VERSION_NAME}) ✓")
                                    }
                                }
                            },
                            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                        )
                        NavigationDrawerItem(
                            label = {
                                Text(
                                    if (subState.isCurrentlyActive()) {
                                        "الاشتراك: باقة Pro مفعّلة ✓"
                                    } else {
                                        "الاشتراك والتفعيل الأوفلاين"
                                    }
                                )
                            },
                            icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                            selected = false,
                            onClick = {
                                scope.launch { drawerState.close() }
                                upgradeGateFeature = "إدارة وتفعيل باقة بحّار Pro"
                            },
                            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                        )
                        NavigationDrawerItem(
                            label = { Text("شروط الاستخدام والخصوصية") },
                            icon = { Icon(BaharIcons.PolicyShield, contentDescription = null) },
                            selected = false,
                            onClick = {
                                scope.launch { drawerState.close() }
                                showTermsAndPrivacyDialog = true
                            },
                            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                        )
                    }
                }
            }
        ) {
            Scaffold(
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = {
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier.navigationBarsPadding()
                    )
                },
                topBar = {
                    if (activeView != BaharViewMode.MAP && !(activeView == BaharViewMode.COMPASS && isPowerSaveNightCompass)) {
                        TopAppBar(
                            modifier = Modifier.statusBarsPadding(),
                            windowInsets = WindowInsets(0, 0, 0, 0),
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                titleContentColor = MaterialTheme.colorScheme.onSurface,
                                actionIconContentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            navigationIcon = {
                                IconButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        scope.launch { drawerState.open() }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Menu,
                                        contentDescription = "القائمة والتبويبات"
                                    )
                                }
                            },
                            title = {
                                Text(
                                    text = "بحّار · ${activeView.labelAr}",
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            actions = {
                                IconButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        activeView = BaharViewMode.MAP
                                    }
                                ) {
                                    Icon(
                                        imageVector = BaharIcons.MapNav,
                                        contentDescription = "العودة للخريطة"
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        showShareExportDialog = true
                                    }
                                ) {
                                    Icon(
                                        imageVector = BaharIcons.Share,
                                        contentDescription = "مشاركة الخريطة والنقاط"
                                    )
                                }
                                BaharMoreOverflowMenu()
                            }
                        )
                    }
                }
            ) { innerPadding ->
                Crossfade(
                    targetState = activeView,
                    animationSpec = tween(durationMillis = 220),
                    label = "bahar_screen_crossfade",
                    modifier = Modifier.fillMaxSize()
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
                            onCloseRuler = { isRulerActive = false },
                            isCrosshairRouteBuilderActive = isCrosshairRouteBuilderActive,
                            onCloseCrosshairRouteBuilder = { isCrosshairRouteBuilderActive = false },
                            onStartBuiltRoute = { builtWaypoints, hasHazard ->
                                safetyAlertManager.resetArrivalForNewRoute()
                                ActiveNavigationHolder.startMultiWaypointRoute(
                                    waypoints = builtWaypoints,
                                    boatLat = currentFix?.latitude,
                                    boatLon = currentFix?.longitude
                                )
                                targetWaypoint = ActiveNavigationHolder.routeState.value.currentTarget
                                isCrosshairRouteBuilderActive = false
                                scope.launch {
                                    if (hasHazard) {
                                        snackbarHostState.showSnackbar("⚠️ بدأ المسار (${builtWaypoints.size} نقاط) — انتبه لوجود عارية أو منطقة خطرة على الخط")
                                    } else {
                                        snackbarHostState.showSnackbar("تم بدء الرحلة وحساب المسار (${builtWaypoints.size} نقاط) ✓")
                                    }
                                }
                            },
                            focusedTripHighlight = focusedTripHighlight,
                            onClearFocusedTrip = { focusedTripHighlight = null },
                            showSignalSpots = showSignalSpotsOnMap,
                            onEditMarineZone = { zone -> editingMarineZone = zone },
                            onDeleteMarineZone = { zone -> deletingMarineZone = zone },
                            onDeleteSignalSpot = { spot ->
                                scope.launch {
                                    db.signalSpotDao().delete(spot)
                                    snackbarHostState.showSnackbar("تم حذف نقطة تغطية الشبكة ✓")
                                }
                            },
                            topBarContent = { BaharFloatingTopBar() }
                        )

                        BaharViewMode.COMPASS -> Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(if (isPowerSaveNightCompass) Color.Black else Color.Transparent)
                                .padding(innerPadding)
                                .navigationBarsPadding()
                        ) {
                            CompassNavigationScreen(
                                currentFix = currentFix,
                                compassReading = compassReading,
                                targetWaypoint = targetWaypoint ?: activeRouteState.currentTarget,
                                homePortWaypoint = homePortWaypoint,
                                tripState = tripComputerState,
                                coordinateFormat = coordinateFormat,
                                isPowerSaveNightMode = isPowerSaveNightCompass,
                                onTogglePowerSaveNightMode = { enabled ->
                                    isPowerSaveNightCompass = enabled
                                },
                                onResetTrip = {
                                    TripComputer.reset()
                                    scope.launch {
                                        snackbarHostState.showSnackbar("تم تصفير عداد الرحلة ✓")
                                    }
                                },
                                onNavigateToPort = { handleReturnToPortOrSetPort() },
                                onSwitchToMap = {
                                    isPowerSaveNightCompass = false
                                    activeView = BaharViewMode.MAP
                                }
                            )
                        }

                        BaharViewMode.TRIPS -> Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                                .navigationBarsPadding()
                        ) {
                            PastTripsScreen(
                                trips = pastTrips,
                                onViewOnMap = { trip -> viewTripOnMap(trip) },
                                onShareTripGpx = { trip -> shareTripGpx(trip) },
                                onDeleteTrip = { trip -> deleteTripRecord(trip) },
                                onStartNewTrip = { showTripSetupDialog = true },
                                onQuickLogCatch = { showQuickCatchDialog = true }
                            )
                        }

                        BaharViewMode.WEATHER -> Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                                .navigationBarsPadding()
                                .verticalScroll(rememberScrollState())
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            MarineWeatherForecastCard(
                                weatherCache = weatherCache,
                                onRefreshWeather = { handleRefreshWeather() },
                                isSyncingWeather = isSyncingWeather
                            )
                        }

                        BaharViewMode.MOON_TIDES -> Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                                .navigationBarsPadding()
                                .verticalScroll(rememberScrollState())
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            val validLon = currentFix?.takeIf { it.latitude != 0.0 || it.longitude != 0.0 }?.longitude
                                ?: initialAnchorLon
                            MoonTideOnlyCard(
                                longitudeDeg = validLon,
                                weatherCache = weatherCache
                            )
                        }

                        BaharViewMode.OFFLINE_MAPS -> Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                                .navigationBarsPadding()
                        ) {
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
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                                .navigationBarsPadding(),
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
                                        imageVector = BaharIcons.Share,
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
                                            val validFix = currentFix?.takeIf { it.latitude != 0.0 || it.longitude != 0.0 }
                                            val lat = validFix?.latitude ?: initialAnchorLat
                                            val lon = validFix?.longitude ?: initialAnchorLon
                                            val dashRes = environmentRepo.syncMarineZonesFromDashboard(db)
                                            val overpassRes = environmentRepo.syncOverpassReefsAndShoals(db, lat, lon, force = true)
                                            val totalSynced = dashRes.getOrDefault(0) + overpassRes.getOrDefault(0)
                                            if (dashRes.isSuccess || overpassRes.isSuccess) {
                                                snackbarHostState.showSnackbar("تم تحديث $totalSynced منطقة صيد وعواري وشعاب أوفلاين")
                                            } else {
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
                                saveWaypointNow(WaypointCategory.SHALLOW_SHOAL)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFD97706),
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text("تحديد عارية / منطقة ضحلة", maxLines = 2)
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

        editingMarineZone?.let { zone ->
            var zoneName by remember(zone.id) { mutableStateOf(zone.name) }
            var zoneDesc by remember(zone.id) { mutableStateOf(zone.description) }
            var zoneType by remember(zone.id) { mutableStateOf(zone.type) }
            AlertDialog(
                onDismissRequest = { editingMarineZone = null },
                title = { Text("تعديل وتسمية المعلم البحري", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = zoneName,
                            onValueChange = { zoneName = it },
                            label = { Text("اسم المنطقة / العارية / موقع الصيد") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            for (typeOption in MarineZoneType.entries) {
                                FilterChip(
                                    selected = zoneType == typeOption,
                                    onClick = { zoneType = typeOption },
                                    label = { Text(typeOption.labelAr, maxLines = 1) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = zoneDesc,
                            onValueChange = { zoneDesc = it },
                            label = { Text("ملاحظات / وصف (اختياري)") },
                            maxLines = 3,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(
                        enabled = zoneName.isNotBlank(),
                        onClick = {
                            val updatedZone = zone.copy(
                                name = zoneName.trim(),
                                type = zoneType,
                                description = zoneDesc.trim(),
                                updatedAtEpochMs = System.currentTimeMillis()
                            )
                            editingMarineZone = null
                            scope.launch {
                                db.marineZoneDao().upsert(updatedZone)
                                snackbarHostState.showSnackbar("تم تحديث \"${updatedZone.name}\" ✓")
                            }
                        }
                    ) {
                        Text("حفظ التعديل", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { editingMarineZone = null }) {
                        Text("إلغاء")
                    }
                }
            )
        }

        deletingMarineZone?.let { zone ->
            AlertDialog(
                onDismissRequest = { deletingMarineZone = null },
                title = { Text("حذف المعلم البحري", fontWeight = FontWeight.Bold) },
                text = { Text("هل تريد حذف \"${zone.name}\" من الخريطة؟") },
                confirmButton = {
                    Button(
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        onClick = {
                            deletingMarineZone = null
                            scope.launch {
                                db.marineZoneDao().delete(zone)
                                snackbarHostState.showSnackbar("تم حذف \"${zone.name}\" ✓")
                            }
                        }
                    ) {
                        Text("حذف نهائياً", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { deletingMarineZone = null }) {
                        Text("تراجع")
                    }
                }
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

        if (showTermsAndPrivacyDialog) {
            Dialog(
                onDismissRequest = { showTermsAndPrivacyDialog = false },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                TermsAndPrivacyScreen(
                    isMandatoryGate = false,
                    acceptedAtMs = fishermanProfile.termsAcceptedAtMs,
                    onAcceptAndContinue = { showTermsAndPrivacyDialog = false },
                    onClose = { showTermsAndPrivacyDialog = false }
                )
            }
        }

        AppUpdateDialog(
            state = updateState,
            onStartUpdate = {
                scope.launch {
                    appUpdateManager.downloadAndInstallUpdate(context)
                }
            },
            onRetryInstall = {
                appUpdateManager.triggerInstall(context)
            },
            onDismiss = {
                appUpdateManager.dismissDialog()
            }
        )
        }
    }
}
