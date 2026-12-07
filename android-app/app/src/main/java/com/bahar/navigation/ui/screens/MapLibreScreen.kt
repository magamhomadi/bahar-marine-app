package com.bahar.navigation.ui.screens

import android.content.Context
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.bahar.navigation.data.local.WaypointCategory
import com.bahar.navigation.data.local.WaypointEntity
import com.bahar.navigation.location.MarineLocationFix
import org.maplibre.android.MapLibre
import org.maplibre.android.annotations.MarkerOptions
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import java.io.File

@Composable
fun MapLibreScreen(
    currentFix: MarineLocationFix?,
    waypoints: List<WaypointEntity>,
    isRecordingTrack: Boolean,
    isPro: Boolean,
    onQuickSaveWaypoint: (WaypointCategory) -> Unit,
    onToggleTrackRecording: () -> Unit,
    onNavigateToTarget: (WaypointEntity) -> Unit
) {
    val context = LocalContext.current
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
                        val offlineStyleJson = resolveOfflineChartStyle(context)
                        map.setStyle(Style.Builder().fromJson(offlineStyleJson))
                    }
                }
            },
            update = { view ->
                view.getMapAsync { map ->
                    if (map.style == null) return@getMapAsync
                    currentFix?.let { fix ->
                        map.animateCamera(
                            CameraUpdateFactory.newLatLngZoom(
                                LatLng(fix.latitude, fix.longitude),
                                12.5
                            )
                        )
                    }
                    map.clear()
                    waypoints.forEach { wp ->
                        map.addMarker(
                            MarkerOptions()
                                .position(LatLng(wp.latitude, wp.longitude))
                                .title("${wp.name} (${wp.category.labelAr})")
                        )
                    }
                    map.setOnInfoWindowClickListener { marker ->
                        val target = waypoints.firstOrNull {
                            it.latitude == marker.position.latitude &&
                                it.longitude == marker.position.longitude
                        }
                        if (target != null) {
                            onNavigateToTarget(target)
                        }
                        true
                    }
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Top Live GPS Telemetry Bar (100% offline GPS)
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(12.dp)
                .background(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(16.dp)
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (isPro) "بحّار Pro (أوفلاين)" else "الباقة المجانية (${waypoints.size}/5 نقاط)",
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = currentFix?.let { "السرعة: ${"%.1f".format(it.speedKnots)} عقدة" } ?: "بانتظار GPS...",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = currentFix?.let {
                    "LAT ${"%.5f".format(it.latitude)} · LON ${"%.5f".format(it.longitude)} (±${it.accuracyMeters.toInt()}م)"
                } ?: "توجيه القارب نحو السماء المفتوحة لالتقاط الأقمار الصناعية",
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodySmall
            )
        }

        // Boat-friendly Large Touch Action Buttons
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onQuickSaveWaypoint(WaypointCategory.FISHING_SPOT) },
                    modifier = Modifier.weight(1f).height(64.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("حفظ صيد", fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = { onQuickSaveWaypoint(WaypointCategory.SIGNAL_COVERAGE) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary
                    ),
                    modifier = Modifier.weight(1f).height(64.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("نقطة إرسال", fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = { onQuickSaveWaypoint(WaypointCategory.HAZARD_REEF) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier.weight(1f).height(64.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("شعاب / خطر", fontWeight = FontWeight.Bold)
                }
            }

            Button(
                onClick = onToggleTrackRecording,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isRecordingTrack) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                ),
                modifier = Modifier.fillMaxWidth().height(60.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(
                    text = if (isRecordingTrack) "إيقاف تسجيل المسار وحفظه" else "بدء تسجيل مسار الرحلة (خلفية)",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

private fun resolveOfflineChartStyle(context: Context): String {
    val chartsDir = File(context.filesDir, "charts")
    val mbtilesFile = File(chartsDir, "gulf_marine.mbtiles")
    val pmtilesFile = File(chartsDir, "gulf_marine.pmtiles")

    // Supports local MBTiles / PMTiles offline vector/raster sea charts; falls back to clean offline grid canvas
    return when {
        mbtilesFile.exists() -> """
            {
              "version": 8,
              "name": "BaharOfflineMBTiles",
              "sources": {
                "offline_sea": {
                  "type": "raster",
                  "url": "mbtiles://${mbtilesFile.absolutePath}",
                  "tileSize": 256
                }
              },
              "layers": [
                { "id": "bg", "type": "background", "paint": { "background-color": "#071E3D" } },
                { "id": "sea_tiles", "type": "raster", "source": "offline_sea" }
              ]
            }
        """.trimIndent()
        pmtilesFile.exists() -> """
            {
              "version": 8,
              "name": "BaharOfflinePMTiles",
              "sources": {
                "offline_pmtiles": {
                  "type": "vector",
                  "url": "pmtiles://${pmtilesFile.absolutePath}"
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
