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
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.bahar.navigation.maps.AutoCacheStage
import com.bahar.navigation.maps.AutoOfflineCoastalCacheManager
import com.bahar.navigation.maps.MapLibreNetworkConfig
import com.bahar.navigation.maps.OfflineMapManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun OfflineMapsScreen(
    offlineMapManager: OfflineMapManager,
    autoCacheManager: AutoOfflineCoastalCacheManager,
    currentLat: Double,
    currentLon: Double,
    hasRealGpsFix: Boolean,
    isNightAmoled: Boolean,
    onOpenMapTab: () -> Unit
) {
    val regions by offlineMapManager.regions.collectAsState()
    val activeChart by offlineMapManager.activeChartFileName.collectAsState()
    val importError by offlineMapManager.importErrorMessage.collectAsState()
    val isImporting by offlineMapManager.isImporting.collectAsState()
    val autoCacheState by autoCacheManager.state.collectAsState()
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isClearingCache by remember { mutableStateOf(false) }
    var autoBrowseCacheMb by remember { mutableStateOf(0f) }

    fun refreshAutoBrowseCacheSize(onDone: (() -> Unit)? = null) {
        scope.launch {
            val explicitBytes = if (autoCacheState.stage == AutoCacheStage.READY) {
                (autoCacheState.sizeMb * 1024f * 1024f).toLong()
            } else {
                0L
            }
            val bytes = withContext(Dispatchers.IO) {
                MapLibreNetworkConfig.getAutoCachedMapsSizeBytes(context, explicitBytes)
            }
            autoBrowseCacheMb = bytes / (1024f * 1024f)
            onDone?.invoke()
        }
    }

    LaunchedEffect(autoCacheState.stage, autoCacheState.sizeMb) {
        val explicitBytes = if (autoCacheState.stage == AutoCacheStage.READY) {
            (autoCacheState.sizeMb * 1024f * 1024f).toLong()
        } else {
            0L
        }
        val bytes = withContext(Dispatchers.IO) {
            MapLibreNetworkConfig.getAutoCachedMapsSizeBytes(context, explicitBytes)
        }
        autoBrowseCacheMb = bytes / (1024f * 1024f)
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            offlineMapManager.importLocalChartFromUri(uri) {
                onOpenMapTab()
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. حالة الخريطة التلقائية المحفوظة لمنطقة الصياد + زر التحديث الفوري عبر OfflineManager
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "خريطة منطقتي (أوفلاين)",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = when (autoCacheState.stage) {
                                AutoCacheStage.READY -> "الخريطة محفوظة ✓"
                                AutoCacheStage.CACHING -> "${autoCacheState.progressPercent}%"
                                AutoCacheStage.ERROR -> "غير محفوظة"
                                AutoCacheStage.IDLE -> "غير محفوظة"
                            },
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelLarge,
                            color = when (autoCacheState.stage) {
                                AutoCacheStage.READY -> MaterialTheme.colorScheme.primary
                                AutoCacheStage.ERROR -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }

                    Text(
                        text = "تحفظ خريطة السواحل والمدن (OpenFreeMap) لنطاق 35 كم حول موقعك (مستويات 8–13، حتى 1500 بلاطة) للعمل بدون إنترنت.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Text(
                        text = if (hasRealGpsFix) {
                            "مركز GPS الحالي: ${"%.4f".format(currentLat)}, ${"%.4f".format(currentLon)}"
                        } else {
                            "آخر موقع محفوظ: ${"%.4f".format(currentLat)}, ${"%.4f".format(currentLon)}"
                        },
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    if (autoCacheState.stage == AutoCacheStage.CACHING) {
                        LinearProgressIndicator(
                            progress = { (autoCacheState.progressPercent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = autoCacheState.statusLabelAr.ifBlank { "جارٍ حفظ خريطة الساحل..." },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    } else if (autoCacheState.stage == AutoCacheStage.READY) {
                        val sizeText = "%.1f".format(autoCacheState.sizeMb)
                        val tilesCount = autoCacheState.completedTiles
                        Text(
                            text = if (tilesCount > 0L) {
                                "الحجم المحفوظ: $sizeText ميجابايت ($tilesCount بلاطة خريطة محققة)"
                            } else {
                                "الحجم المحفوظ: $sizeText ميجابايت"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    } else if (autoCacheState.stage == AutoCacheStage.ERROR) {
                        val errorText = buildString {
                            if (autoCacheState.statusLabelAr.isNotBlank()) append(autoCacheState.statusLabelAr)
                            val reason = autoCacheState.errorReasonAr
                            if (!reason.isNullOrBlank() && reason != autoCacheState.statusLabelAr) {
                                if (isNotEmpty()) append(": ")
                                append(reason)
                            }
                        }
                        Text(
                            text = errorText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Button(
                        enabled = autoCacheState.stage != AutoCacheStage.CACHING,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            offlineMapManager.setActiveChart(null)
                            autoCacheManager.ensureCoastalRegionCached(
                                centerLat = currentLat,
                                centerLon = currentLon,
                                isNightAmoled = isNightAmoled,
                                forceRetry = true
                            )
                        },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(
                            text = if (autoCacheState.stage == AutoCacheStage.CACHING) {
                                "جارٍ حفظ خريطة الساحل (${autoCacheState.progressPercent}%)..."
                            } else {
                                "حفظ خريطة الساحل الآن (أوفلاين)"
                            },
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            textAlign = TextAlign.Center
                        )
                    }

                    if (autoCacheState.stage == AutoCacheStage.CACHING) {
                        OutlinedButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                autoCacheManager.cancelActiveDownload()
                            },
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 44.dp)
                        ) {
                            Text("إيقاف التحميل", fontWeight = FontWeight.SemiBold)
                        }
                    } else if (autoCacheState.stage == AutoCacheStage.READY) {
                        OutlinedButton(
                            onClick = {
                                offlineMapManager.setActiveChart(null)
                                onOpenMapTab()
                            },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 44.dp)
                        ) {
                            Text("عرض الخريطة المحفوظة", fontWeight = FontWeight.SemiBold)
                        }
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "الخرائط المخزنة تلقائياً: ${"%.1f".format(autoBrowseCacheMb)} ميجابايت",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        )
                        OutlinedButton(
                            enabled = !isClearingCache,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                isClearingCache = true
                                MapLibreNetworkConfig.clearAutoCachedMaps(context) {
                                    refreshAutoBrowseCacheSize {
                                        isClearingCache = false
                                    }
                                }
                            },
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.defaultMinSize(minHeight = 40.dp)
                        ) {
                            Text(
                                text = if (isClearingCache) "جارٍ المسح..." else "مسح الذاكرة المؤقتة",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // 2. قسم منظم لاستيراد ملف خريطة من الهاتف (.mbtiles / .pmtiles)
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
                        text = "استيراد ملف خريطة من الهاتف",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "يمكنك استيراد خرائطك البحرية الجاهزة بصيغة .mbtiles أو .pmtiles مباشرة من ذاكرة الهاتف للعمل بدون إنترنت.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedButton(
                        enabled = !isImporting,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            offlineMapManager.clearImportError()
                            importLauncher.launch(arrayOf("*/*"))
                        },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(
                            text = if (isImporting) {
                                "جارٍ نسخ وفحص ملف الخريطة..."
                            } else {
                                "استيراد ملف خريطة من الهاتف (.mbtiles / .pmtiles)"
                            },
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            textAlign = TextAlign.Center
                        )
                    }

                    if (isImporting) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }

                    importError?.let { err ->
                        Text(
                            text = err,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    if (!activeChart.isNullOrBlank()) {
                        HorizontalDivider()
                        OutlinedButton(
                            onClick = {
                                offlineMapManager.setActiveChart(null)
                                onOpenMapTab()
                            },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 44.dp)
                        ) {
                            Text(
                                text = "إيقاف الملف المحلي والعودة لخريطة الساحل الافتراضية",
                                maxLines = 2,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }

        // 3. الخرائط المحلية المستوردة فعلياً على الهاتف (إن وجدت)
        if (regions.isNotEmpty()) {
            item {
                Text(
                    text = "ملفات الخرائط المستوردة على جهازك (${regions.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }

            items(regions, key = { it.id }) { region ->
                val isActive = activeChart == region.fileName
                val fileSizeMb = (region.downloadedBytes / (1024f * 1024f)).coerceAtLeast(0.01f)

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
                                text = if (isActive) "مفعّلة الآن ✓" else "${"%.1f".format(fileSizeMb)} ميجا",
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

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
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
                    }
                }
            }
        }
    }
}
