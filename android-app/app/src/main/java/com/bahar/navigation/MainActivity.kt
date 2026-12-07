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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import com.bahar.navigation.maps.OfflineMapManager
import com.bahar.navigation.service.TrackRecordingService
import com.bahar.navigation.ui.components.MarineInfoBar
import com.bahar.navigation.ui.components.UpgradeGateDialog
import com.bahar.navigation.ui.screens.CompassNavigationScreen
import com.bahar.navigation.ui.screens.MapLibreScreen
import com.bahar.navigation.ui.screens.OfflineMapsScreen
import com.bahar.navigation.ui.theme.BaharTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val db = AppDatabase.getInstance(this)
        val subscriptionManager = SubscriptionManager(this)
        val gpsEngine = OfflineGpsEngine(this)
        val compassEngine = MarineCompassEngine(this)
        val hazardMonitor = HazardProximityMonitor(this)
        val offlineMapManager = OfflineMapManager(this)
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
    var selectedTab by remember { mutableIntStateOf(0) }
    var isRecordingTrack by remember { mutableStateOf(false) }
    var isRecordingVoice by remember { mutableStateOf(false) }
    var isSyncingWeather by remember { mutableStateOf(false) }
    var playingVoiceWaypointId by remember { mutableStateOf<Long?>(null) }

    var targetWaypoint by remember { mutableStateOf<WaypointEntity?>(null) }
    var upgradeGateFeature by remember { mutableStateOf<String?>(null) }
    var activeHazardAlert by remember { mutableStateOf<HazardProximityAlert?>(null) }

    val subState by subscriptionManager.state.collectAsState()
    val waypoints by db.waypointDao().observeAll().collectAsState(initial = emptyList())
    val marineZones by db.marineZoneDao().observeAll().collectAsState(initial = emptyList())
    val trackPoints by db.trackDao().observeAllPoints().collectAsState(initial = emptyList())
    val weatherCache by environmentRepo.weatherCache.collectAsState()
    val activeChartName by offlineMapManager.activeChartFileName.collectAsState()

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
        onDispose { voiceRecorder.releaseAll() }
    }

    // Seed offline coastal danger/hotspots & try online dashboard sync + weather cache on Dispatchers.IO
    LaunchedEffect(Unit) {
        AppDatabase.seedDefaultMarineZonesIfEmpty(db)
        environmentRepo.syncMarineZonesFromDashboard(db)
    }

    // Periodic battery read
    LaunchedEffect(Unit) {
        while (true) {
            batteryPercent = environmentRepo.readBatteryPercent()
            delay(30_000L)
        }
    }

    // Real SensorManager compass stream (smoothed against wave jitter)
    LaunchedEffect(Unit) {
        compassEngine.observeCompass().collect { reading ->
            compassReading = reading
        }
    }

    // GPS location stream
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

    // Off-main-thread <200m Danger Zone proximity monitor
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
            snackbarHostState.showSnackbar("تم حفظ \"$label\" بنجاح")
        }
    }

    fun handleReturnToPortOrSetPort() {
        val port = homePortWaypoint
        if (port != null) {
            targetWaypoint = port
            selectedTab = 1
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

    BaharTheme(isNightAmoled = isNightAmoled) {
        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = { Text("بحّار للملاحة البحرية", fontWeight = FontWeight.Bold) },
                    actions = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        ) {
                            Text(if (isNightAmoled) "ليلي AMOLED" else "نهاري")
                            Switch(
                                checked = isNightAmoled,
                                onCheckedChange = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    isNightAmoled = it
                                },
                                modifier = Modifier.padding(start = 6.dp)
                            )
                        }
                    }
                )
            },
            bottomBar = {
                NavigationBar {
                    NavigationBarItem(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        icon = { Text("خريطة") },
                        label = { Text("الخريطة") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        icon = { Text("بوصلة") },
                        label = { Text("البوصلة") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        icon = { Text("الساحل") },
                        label = { Text("خرائط الساحل") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 3,
                        onClick = { selectedTab = 3 },
                        icon = { Text("نقاطي") },
                        label = { Text("نقاطي (${waypoints.size})") }
                    )
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                MarineInfoBar(
                    currentFix = currentFix,
                    batteryPercent = batteryPercent,
                    weatherCache = weatherCache,
                    isSyncingWeather = isSyncingWeather,
                    onRefreshWeather = { handleRefreshWeather() },
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )

                when (selectedTab) {
                    0 -> MapLibreScreen(
                        currentFix = currentFix,
                        boatHeadingDeg = boatHeadingDeg,
                        waypoints = waypoints,
                        marineZones = marineZones,
                        trackPoints = trackPoints,
                        activeChartFile = activeChartFile,
                        activeHazardAlert = activeHazardAlert,
                        homePortWaypoint = homePortWaypoint,
                        isRecordingTrack = isRecordingTrack,
                        isRecordingVoice = isRecordingVoice,
                        isPro = subState.isCurrentlyActive(),
                        onQuickSaveWithOptionalVoice = {
                            val recordedFile = if (isRecordingVoice) {
                                isRecordingVoice = false
                                voiceRecorder.stopRecording()
                            } else {
                                null
                            }
                            saveWaypointNow(WaypointCategory.FISHING_SPOT, recordedFile?.absolutePath)
                        },
                        onToggleVoiceRecording = {
                            if (!subscriptionManager.canUseVoiceNotes()) {
                                upgradeGateFeature = "الملاحظات الصوتية للمواقع"
                                return@MapLibreScreen
                            }
                            if (isRecordingVoice) {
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
                        onQuickSaveCategory = { category ->
                            saveWaypointNow(category)
                        },
                        onReturnToPort = { handleReturnToPortOrSetPort() },
                        onToggleTrackRecording = {
                            if (!isRecordingTrack && !subscriptionManager.canRecordLongTracks()) {
                                upgradeGateFeature = "تسجيل مسارات الرحلات الطويلة في الخلفية"
                            } else if (isRecordingTrack) {
                                onStopTrackService()
                                isRecordingTrack = false
                            } else {
                                onStartTrackService("رحلة صيد ${waypoints.size + 1}")
                                isRecordingTrack = true
                            }
                        },
                        onSwitchToBatterySaverCompass = { selectedTab = 1 },
                        onNavigateToTarget = { wp ->
                            targetWaypoint = wp
                            selectedTab = 1
                        }
                    )

                    1 -> CompassNavigationScreen(
                        currentFix = currentFix,
                        compassReading = compassReading,
                        targetWaypoint = targetWaypoint,
                        homePortWaypoint = homePortWaypoint,
                        onNavigateToPort = { handleReturnToPortOrSetPort() },
                        onSwitchToMap = { selectedTab = 0 }
                    )

                    2 -> OfflineMapsScreen(
                        offlineMapManager = offlineMapManager,
                        onOpenMapTab = { selectedTab = 0 }
                    )

                    3 -> LazyColumn(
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
                                        .height(52.dp)
                                ) {
                                    Text("حفظ الموقع كميناء", fontWeight = FontWeight.Bold)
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
                                        .height(52.dp)
                                ) {
                                    Text("تحديث مناطق الصيد", fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        if (!subState.isCurrentlyActive()) {
                            item {
                                Button(
                                    onClick = { upgradeGateFeature = "الترقية لباقة بحّار Pro" },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(54.dp)
                                ) {
                                    Text("تفعيل باقة Pro أو عرض معرّف الجهاز (${subState.deviceId})")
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
                                                selectedTab = 1
                                            }
                                        ) {
                                            Text("توجه")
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
                                                if (!subscriptionManager.canShareQr()) {
                                                    upgradeGateFeature = "مشاركة النقاط عبر QR والملاحظات الصوتية"
                                                }
                                            }
                                        ) {
                                            Text("QR")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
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
