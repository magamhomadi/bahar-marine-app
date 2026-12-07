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
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.bahar.navigation.data.local.AppDatabase
import com.bahar.navigation.data.local.WaypointCategory
import com.bahar.navigation.data.local.WaypointEntity
import com.bahar.navigation.license.SubscriptionManager
import com.bahar.navigation.location.MarineLocationFix
import com.bahar.navigation.location.OfflineGpsEngine
import com.bahar.navigation.service.TrackRecordingService
import com.bahar.navigation.ui.components.UpgradeGateDialog
import com.bahar.navigation.ui.screens.CompassNavigationScreen
import com.bahar.navigation.ui.screens.MapLibreScreen
import com.bahar.navigation.ui.theme.BaharTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val db = AppDatabase.getInstance(this)
        val subscriptionManager = SubscriptionManager(this)
        val gpsEngine = OfflineGpsEngine(this)

        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                BaharRootApp(
                    db = db,
                    subscriptionManager = subscriptionManager,
                    gpsEngine = gpsEngine,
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
    onStartTrackService: (String) -> Unit,
    onStopTrackService: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()

    var isNightAmoled by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var isRecordingTrack by remember { mutableStateOf(false) }
    var targetWaypoint by remember { mutableStateOf<WaypointEntity?>(null) }
    var upgradeGateFeature by remember { mutableStateOf<String?>(null) }

    val subState by subscriptionManager.state.collectAsState()
    val waypoints by db.waypointDao().observeAll().collectAsState(initial = emptyList())
    var currentFix by remember { mutableStateOf<MarineLocationFix?>(null) }

    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        hasLocationPermission = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true
    }

    LaunchedEffect(hasLocationPermission) {
        if (!hasLocationPermission) {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        } else {
            gpsEngine.observeMarineLocation().collect { fix ->
                currentFix = fix
            }
        }
    }

    BaharTheme(isNightAmoled = isNightAmoled) {
        Scaffold(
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
                                onCheckedChange = { isNightAmoled = it },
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
                        icon = { Text("نقاطي") },
                        label = { Text("النقاط (${waypoints.size})") }
                    )
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (selectedTab) {
                    0 -> MapLibreScreen(
                        currentFix = currentFix,
                        waypoints = waypoints,
                        isRecordingTrack = isRecordingTrack,
                        isPro = subState.isCurrentlyActive(),
                        onQuickSaveWaypoint = { category ->
                            scope.launch {
                                val count = db.waypointDao().getCount()
                                if (!subscriptionManager.canAddWaypoint(count)) {
                                    upgradeGateFeature = "حفظ أكثر من 5 نقاط بحرية"
                                    return@launch
                                }
                                val fix = currentFix ?: return@launch
                                db.waypointDao().insert(
                                    WaypointEntity(
                                        name = "${category.labelAr} #${count + 1}",
                                        latitude = fix.latitude,
                                        longitude = fix.longitude,
                                        category = category
                                    )
                                )
                            }
                        },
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
                        onNavigateToTarget = { wp ->
                            targetWaypoint = wp
                            selectedTab = 1
                        }
                    )

                    1 -> CompassNavigationScreen(
                        currentFix = currentFix,
                        targetWaypoint = targetWaypoint
                    )

                    2 -> LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            if (!subState.isCurrentlyActive()) {
                                Button(
                                    onClick = { upgradeGateFeature = "الترقية لباقة بحّار Pro" },
                                    modifier = Modifier.fillMaxWidth().height(56.dp)
                                ) {
                                    Text("تفعيل باقة Pro أو عرض معرّف الجهاز (${subState.deviceId})")
                                }
                            }
                        }
                        items(waypoints, key = { it.id }) { wp ->
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(wp.name, fontWeight = FontWeight.Bold)
                                        Text(wp.category.labelAr)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = {
                                                if (!subscriptionManager.canShareQr()) {
                                                    upgradeGateFeature = "مشاركة النقاط عبر QR والملاحظات الصوتية"
                                                }
                                            }
                                        ) {
                                            Text("QR")
                                        }
                                        Button(
                                            onClick = {
                                                targetWaypoint = wp
                                                selectedTab = 1
                                            }
                                        ) {
                                            Text("توجه")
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
