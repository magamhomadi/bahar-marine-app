package com.bahar.navigation

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.bahar.navigation.nearby.NearbyBoatShareManager
import com.bahar.navigation.service.TrackRecordingService
import com.bahar.navigation.ui.components.MarineInfoBar
import com.bahar.navigation.ui.components.NearbyShareDialog
import com.bahar.navigation.ui.components.UpgradeGateDialog
import com.bahar.navigation.ui.screens.CompassNavigationScreen
import com.bahar.navigation.ui.screens.MapLibreScreen
import com.bahar.navigation.ui.screens.MarineMapFilter
import com.bahar.navigation.ui.screens.OfflineMapsScreen
import com.bahar.navigation.ui.theme.BaharTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class BaharViewMode {
    MAP,
    COMPASS,
    OFFLINE_MAPS,
    WAYPOINTS
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MapLibreNetworkConfig.ensureConfigured()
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
    val autoCacheState by autoCacheManager.state.collectAsState()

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

    val activeChartFile = remember(activeChartName) {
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
            val lat = currentFix?.latitude ?: 27.01
            val lon = currentFix?.longitude ?: 49.66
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
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        // Unified Top Control Bar: 3 Primary Action Buttons + Filter Dropdown + More Dropdown
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (activeView != BaharViewMode.MAP) {
                                IconButton(
                                    onClick = { activeView = BaharViewMode.MAP },
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "العودة للخريطة"
                                    )
                                }
                            }

                            // 1. Primary Button: حفظ موقعي
                            Button(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    val voiceFile = if (isRecordingVoice) {
                                        isRecordingVoice = false
                                        voiceRecorder.stopRecording()
                                    } else {
                                        null
                                    }
                                    saveWaypointNow(WaypointCategory.FISHING_SPOT, voiceFile?.absolutePath)
                                },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AddLocationAlt,
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .padding(end = 2.dp)
                                )
                                Text(
                                    text = if (isRecordingVoice) "حفظ+صوت" else "حفظ موقعي",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            // 2. Primary Button: العودة للميناء
                            Button(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    handleReturnToPortOrSetPort()
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary
                                ),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Home,
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .padding(end = 2.dp)
                                )
                                Text(
                                    text = if (homePortWaypoint != null) "للميناء" else "تثبيت ميناء",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            // 3. Primary Button: توصيل بقارب (Bluetooth / Wi-Fi Direct)
                            OutlinedButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    preselectedShareWaypoint = null
                                    showNearbyShareDialog = true
                                },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.BluetoothConnected,
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .padding(end = 2.dp)
                                )
                                Text(
                                    text = if (nearbyState.connectedCount > 0) {
                                        "قارب (${nearbyState.connectedCount})"
                                    } else {
                                        "توصيل بقارب"
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            // Dropdown 1: قائمة الفلترة والطبقة
                            Box {
                                IconButton(
                                    onClick = { showFilterDropdown = true },
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.FilterList,
                                        contentDescription = "الفلترة والطبقة",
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

                            // Dropdown 2: قائمة المزيد والإعدادات
                            Box {
                                IconButton(
                                    onClick = { showMoreDropdown = true },
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.MoreVert,
                                        contentDescription = "المزيد والإعدادات"
                                    )
                                }
                                DropdownMenu(
                                    expanded = showMoreDropdown,
                                    onDismissRequest = { showMoreDropdown = false }
                                ) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                if (activeView == BaharViewMode.COMPASS) {
                                                    "عرض الخريطة البحرية"
                                                } else {
                                                    "التبديل إلى البوصلة الملاحية"
                                                },
                                                fontWeight = FontWeight.Bold
                                            )
                                        },
                                        onClick = {
                                            activeView = if (activeView == BaharViewMode.COMPASS) {
                                                BaharViewMode.MAP
                                            } else {
                                                BaharViewMode.COMPASS
                                            }
                                            showMoreDropdown = false
                                        }
                                    )

                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                if (isNightAmoled) "تبديل للوضع النهاري الساطع" else "تبديل للوضع الليلي AMOLED"
                                            )
                                        },
                                        onClick = {
                                            isNightAmoled = !isNightAmoled
                                            showMoreDropdown = false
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
                                        text = { Text("حالة الطقس والمد والجزر (48 ساعة)") },
                                        onClick = {
                                            showMoreDropdown = false
                                            showForecastDialog = true
                                        }
                                    )

                                    DropdownMenuItem(
                                        text = { Text("نقاطي المحفوظة (${waypoints.size})") },
                                        onClick = {
                                            activeView = BaharViewMode.WAYPOINTS
                                            showMoreDropdown = false
                                        }
                                    )

                                    DropdownMenuItem(
                                        text = { Text("خرائط الساحل اليدوية المتقدمة") },
                                        onClick = {
                                            activeView = BaharViewMode.OFFLINE_MAPS
                                            showMoreDropdown = false
                                        }
                                    )

                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                if (subState.isCurrentlyActive()) {
                                                    "حالة الاشتراك: باقة Pro مفعّلة ✓"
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

                        // Thin Compact Strip Directly Below Top Bar: Speed, GPS Accuracy, Wind/Waves, Battery
                        MarineInfoBar(
                            currentFix = currentFix,
                            batteryPercent = batteryPercent,
                            weatherCache = weatherCache,
                            isSyncingWeather = isSyncingWeather,
                            showForecastDialog = showForecastDialog,
                            onOpenForecastDialog = { showForecastDialog = true },
                            onDismissForecastDialog = { showForecastDialog = false },
                            onRefreshWeather = { handleRefreshWeather() }
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (activeView) {
                    BaharViewMode.MAP -> MapLibreScreen(
                        currentFix = currentFix,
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

                    BaharViewMode.OFFLINE_MAPS -> OfflineMapsScreen(
                        offlineMapManager = offlineMapManager,
                        onOpenMapTab = { activeView = BaharViewMode.MAP }
                    )

                    BaharViewMode.WAYPOINTS -> LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp),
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
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp)
                                ) {
                                    Text("حفظ كميناء", fontWeight = FontWeight.Bold)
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
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp)
                                ) {
                                    Text("تحديث مناطق الصيد", fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        items(waypoints, key = { it.id }) { wp ->
                            Card(modifier = Modifier.fillMaxWidth()) {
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
                                            Text(wp.name, fontWeight = FontWeight.Bold)
                                            Text(
                                                text = "${wp.category.labelAr} · ${"%.4f".format(wp.latitude)}, ${"%.4f".format(wp.longitude)}",
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                        Button(
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                targetWaypoint = wp
                                                activeView = BaharViewMode.COMPASS
                                            }
                                        ) {
                                            Text("بوصلة")
                                        }
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                                }
                                            ) {
                                                Text(if (playingVoiceWaypointId == wp.id) "إيقاف الصوت" else "تشغيل الصوت")
                                            }
                                        }

                                        OutlinedButton(
                                            onClick = {
                                                preselectedShareWaypoint = wp
                                                showNearbyShareDialog = true
                                            }
                                        ) {
                                            Text("إرسال لقارب")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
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
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("حفظ كموقع صيد")
                        }
                        Button(
                            onClick = {
                                showSaveOptionsDialog = false
                                saveWaypointNow(WaypointCategory.SIGNAL_COVERAGE)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("حفظ كنقطة تغطية اتصال")
                        }
                        Button(
                            onClick = {
                                showSaveOptionsDialog = false
                                saveWaypointNow(WaypointCategory.HAZARD_REEF)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("تحديد منطقة خطر / شعاب")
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
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (isRecordingVoice) "إيقاف وحفظ الملاحظة الصوتية" else "تسجيل ملاحظة صوتية للموقع")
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
