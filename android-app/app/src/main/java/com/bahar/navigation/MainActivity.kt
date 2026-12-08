package com.bahar.navigation

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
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
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import com.bahar.navigation.audio.VoiceNoteRecorder
import com.bahar.navigation.data.MarineEnvironmentRepository
import com.bahar.navigation.data.local.AppDatabase
import com.bahar.navigation.data.local.WaypointCategory
import com.bahar.navigation.data.local.WaypointEntity
import com.bahar.navigation.license.SubscriptionManager
import com.bahar.navigation.location.CompassReading
import com.bahar.navigation.location.HazardProximityAlert
import com.bahar.navigation.location.HazardProximityMonitor
import com.bahar.navigation.location.MarineCompassEngine
import com.bahar.navigation.location.MarineLocationFix
import com.bahar.navigation.location.OfflineGpsEngine
import com.bahar.navigation.maps.AutoOfflineCoastalCacheManager
import com.bahar.navigation.maps.MapLibreNetworkConfig
import com.bahar.navigation.maps.OfflineMapManager
import com.bahar.navigation.nearby.MarineSharePacketType
import com.bahar.navigation.nearby.NearbyBoatShareManager
import com.bahar.navigation.nearby.SharedMarinePacket
import com.bahar.navigation.service.TrackRecordingService
import com.bahar.navigation.ui.components.BaharIcons
import com.bahar.navigation.ui.components.MapDownloadSettingsDialog
import com.bahar.navigation.ui.components.NearbyShareDialog
import com.bahar.navigation.ui.components.UpgradeGateDialog
import com.bahar.navigation.ui.screens.CompassNavigationScreen
import com.bahar.navigation.ui.screens.MapLibreScreen
import com.bahar.navigation.ui.screens.MarineMapFilter
import com.bahar.navigation.ui.screens.OfflineMapsScreen
import com.bahar.navigation.ui.theme.BaharTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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

        val db = AppDatabase.getInstance(this)
        val subscriptionManager = SubscriptionManager(this)
        val gpsEngine = OfflineGpsEngine(this)
        val compassEngine = MarineCompassEngine(this)
        val hazardMonitor = HazardProximityMonitor(this)
        val offlineMapManager = OfflineMapManager(this)
        val autoCacheManager = AutoOfflineCoastalCacheManager(this)
        val environmentRepo = MarineEnvironmentRepository(this)
        val voiceRecorder = VoiceNoteRecorder(this)

        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                BaharRootApp(
                    db = db,
                    subscriptionManager = subscriptionManager,
                    gpsEngine = gpsEngine,
                    compassEngine = compassEngine,
                    hazardMonitor = hazardMonitor,
                    offlineMapManager = offlineMapManager,
                    autoCacheManager = autoCacheManager,
                    environmentRepo = environmentRepo,
                    voiceRecorder = voiceRecorder,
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
    offlineMapManager: OfflineMapManager,
    autoCacheManager: AutoOfflineCoastalCacheManager,
    environmentRepo: MarineEnvironmentRepository,
    voiceRecorder: VoiceNoteRecorder,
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
    var isFirstRunMapPrompt by remember { mutableStateOf(autoCacheManager.shouldShowFirstRunMapPrompt()) }
    var showMapDownloadSettingsDialog by remember { mutableStateOf(autoCacheManager.shouldShowFirstRunMapPrompt()) }
    var preselectedShareWaypoint by remember { mutableStateOf<WaypointEntity?>(null) }

    var targetWaypoint by remember { mutableStateOf<WaypointEntity?>(null) }
    var upgradeGateFeature by remember { mutableStateOf<String?>(null) }
    var activeHazardAlert by remember { mutableStateOf<HazardProximityAlert?>(null) }

    val subState by subscriptionManager.state.collectAsState()
    val waypoints by db.waypointDao().observeAll().collectAsState(initial = emptyList())
    val marineZones by db.marineZoneDao().observeAll().collectAsState(initial = emptyList())
    val trackPoints by db.trackDao().observeAllPoints().collectAsState(initial = emptyList())
    val weatherCache by environmentRepo.weatherCache.collectAsState()
    val activeChartName by offlineMapManager.activeChartFileName.collectAsState()
    val activeChartRevision by offlineMapManager.chartRevision.collectAsState()
    val autoCacheState by autoCacheManager.state.collectAsState()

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

    val boatHeadingDeg = MarineCompassEngine.resolveBoatHeadingDeg(
        compassAzimuthDeg = compassReading.azimuthDeg,
        gpsBearingDeg = currentFix?.bearingDeg,
        speedKnots = currentFix?.speedKnots ?: 0.0,
        hasCompassHardware = compassReading.hasCompassHardware
    )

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

    fun handleReturnToPortOrSetPort() {
        val port = homePortWaypoint
        if (port != null) {
            targetWaypoint = port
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
        } else {
            onStartTrackService("رحلة صيد ${waypoints.size + 1}")
            isRecordingTrack = true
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
                        // 1. توصيل بقارب بلوتوث / واي فاي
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

                        // 2. فلترة النقاط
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

                        // 3. قائمة المزيد (الوضع النهاري/الليلي، الطقس، الاشتراك، تسجيل المسار)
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
                        initialAnchorLat = initialAnchorLat,
                        initialAnchorLon = initialAnchorLon,
                        boatHeadingDeg = boatHeadingDeg,
                        waypoints = waypoints,
                        marineZones = marineZones,
                        trackPoints = trackPoints,
                        activeFilter = activeMapFilter,
                        isNightAmoled = isNightAmoled,
                        activeChartFile = activeChartFile,
                        autoCacheManager = autoCacheManager,
                        autoCacheState = autoCacheState,
                        activeHazardAlert = activeHazardAlert,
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
                            targetWaypoint = wp
                            activeView = BaharViewMode.COMPASS
                        },
                        onShareWaypoint = { wp ->
                            preselectedShareWaypoint = wp
                            showNearbyShareDialog = true
                        },
                        onNavigateToSos = { sos ->
                            targetWaypoint = WaypointEntity(
                                name = "استغاثة: ${sos.senderBoat}",
                                latitude = sos.latitude,
                                longitude = sos.longitude,
                                category = WaypointCategory.HAZARD_REEF,
                                notes = sos.notes
                            )
                            nearbyManager.dismissSosBanner()
                            activeView = BaharViewMode.COMPASS
                        },
                        onDismissSos = { nearbyManager.dismissSosBanner() }
                    )

                    BaharViewMode.COMPASS -> CompassNavigationScreen(
                        currentFix = currentFix,
                        compassReading = compassReading,
                        targetWaypoint = targetWaypoint,
                        homePortWaypoint = homePortWaypoint,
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
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        saveWaypointNow(WaypointCategory.HOME_PORT)
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.secondary
                                    ),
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
                                            text = "اضغط على زر \"حفظ موقعي\" على الخريطة لحفظ مواقع الصيد أو تثبيت موقع الميناء للعمل بدون إنترنت.",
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
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(end = 8.dp)
                                        ) {
                                            Text(
                                                text = wp.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "${wp.category.labelAr} · ${"%.4f".format(wp.latitude)}, ${"%.4f".format(wp.longitude)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Button(
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                targetWaypoint = wp
                                                activeView = BaharViewMode.COMPASS
                                            },
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                            modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                                        ) {
                                            Text("بوصلة", maxLines = 1)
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
                    targetWaypoint = WaypointEntity(
                        name = pkt.title,
                        latitude = pkt.latitude,
                        longitude = pkt.longitude,
                        category = pkt.type.category,
                        notes = pkt.notes
                    )
                    showNearbyShareDialog = false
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
