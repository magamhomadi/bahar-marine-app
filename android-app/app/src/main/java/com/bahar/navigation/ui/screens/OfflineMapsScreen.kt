package com.bahar.navigation.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.bahar.navigation.maps.ChartDownloadStatus
import com.bahar.navigation.maps.OfflineMapManager

@Composable
fun OfflineMapsScreen(
    offlineMapManager: OfflineMapManager,
    onOpenMapTab: () -> Unit
) {
    val regions by offlineMapManager.regions.collectAsState()
    val activeChart by offlineMapManager.activeChartFileName.collectAsState()
    var customChartUrl by remember { mutableStateOf("") }
    val haptic = LocalHapticFeedback.current

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val inferred = uri.lastPathSegment?.substringAfterLast('/') ?: "coastal_chart.pmtiles"
            offlineMapManager.importLocalChartFromUri(uri, inferred)
            onOpenMapTab()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "خرائط الساحل بدون إنترنت",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "حمّل خريطة منطقتك الساحلية (MBTiles أو PMTiles) قبل الإبحار، أو استورد ملفاً جاهزاً من ذاكرة الهاتف للعمل بدون إنترنت.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            importLauncher.launch(arrayOf("*/*"))
                        },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(
                            text = "استيراد ملف خريطة من الهاتف (.mbtiles / .pmtiles)",
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            textAlign = TextAlign.Center
                        )
                    }

                    OutlinedTextField(
                        value = customChartUrl,
                        onValueChange = { customChartUrl = it },
                        label = { Text("رابط مباشر لخريطة MBTiles / PMTiles (اختياري)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        items(regions, key = { it.id }) { region ->
            val downloadedMb = region.downloadedBytes / (1024f * 1024f)
            val totalMb = if (region.totalBytes > 0L) region.totalBytes / (1024f * 1024f) else region.estimatedSizeMb
            val pct = (region.progressFraction * 100f).toInt()
            val isActive = activeChart == region.fileName

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = region.titleAr,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        )
                        Text(
                            text = when {
                                isActive && region.status == ChartDownloadStatus.DOWNLOADED -> "مفعّلة الآن"
                                region.status == ChartDownloadStatus.DOWNLOADED -> "جاهزة أوفلاين"
                                region.status == ChartDownloadStatus.DOWNLOADING -> "$pct%"
                                region.status == ChartDownloadStatus.PAUSED -> "متوقف مؤقتاً"
                                else -> "${"%.1f".format(region.estimatedSizeMb)} ميجا"
                            },
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Text(
                        text = region.subtitleAr,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (region.status == ChartDownloadStatus.DOWNLOADING ||
                        region.status == ChartDownloadStatus.PAUSED ||
                        region.status == ChartDownloadStatus.DOWNLOADED
                    ) {
                        LinearProgressIndicator(
                            progress = { region.progressFraction },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "${"%.1f".format(downloadedMb)} / ${"%.1f".format(totalMb)} ميجابايت ($pct%)",
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }

                    region.errorMessage?.let { err ->
                        Text(
                            text = err,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        when (region.status) {
                            ChartDownloadStatus.DOWNLOADING -> {
                                OutlinedButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        offlineMapManager.pauseDownload(region.id)
                                    },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 46.dp)
                                ) {
                                    Text("إيقاف مؤقت", maxLines = 2)
                                }
                            }
                            ChartDownloadStatus.DOWNLOADED -> {
                                Button(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        offlineMapManager.setActiveChart(region.fileName)
                                        onOpenMapTab()
                                    },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 46.dp)
                                ) {
                                    Text(
                                        text = if (isActive) "عرض على الخريطة" else "تفعيل الخريطة",
                                        maxLines = 2,
                                        textAlign = TextAlign.Center
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        offlineMapManager.deleteChart(region.id)
                                    },
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = MaterialTheme.colorScheme.error
                                    ),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                    modifier = Modifier.defaultMinSize(minHeight = 46.dp)
                                ) {
                                    Text("حذف", maxLines = 1)
                                }
                            }
                            ChartDownloadStatus.PAUSED -> {
                                Button(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        offlineMapManager.startOrResumeDownload(region.id, customChartUrl.ifBlank { null })
                                    },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 46.dp)
                                ) {
                                    Text("استئناف التحميل", maxLines = 2, textAlign = TextAlign.Center)
                                }
                                OutlinedButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        offlineMapManager.deleteChart(region.id)
                                    },
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                    modifier = Modifier.defaultMinSize(minHeight = 46.dp)
                                ) {
                                    Text("حذف", maxLines = 1)
                                }
                            }
                            else -> {
                                Button(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        offlineMapManager.startOrResumeDownload(region.id, customChartUrl.ifBlank { null })
                                    },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 46.dp)
                                ) {
                                    Text(
                                        text = "تنزيل (${"%.1f".format(region.estimatedSizeMb)} ميجا)",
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
