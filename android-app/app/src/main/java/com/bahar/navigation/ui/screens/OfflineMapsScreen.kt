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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
    isProActive: Boolean = true,
    onRequireProUpgrade: (String) -> Unit = {},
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
    var tileCacheMb by remember { mutableFloatStateOf(0f) }
    var importedChartsMb by remember { mutableFloatStateOf(0f) }

    fun refreshActualCacheSizes(onDone: (() -> Unit)? = null) {
        scope.launch {
            val (tilesBytes, chartsBytes) = withContext(Dispatchers.IO) {
                MapLibreNetworkConfig.getAutoCachedMapsSizeBytes(context) to
                    MapLibreNetworkConfig.getImportedChartsSizeBytes(context)
            }
            tileCacheMb = tilesBytes / (1024f * 1024f)
            importedChartsMb = chartsBytes / (1024f * 1024f)
            onDone?.invoke()
        }
    }

    LaunchedEffect(
        autoCacheState.stage,
        autoCacheState.progressPercent,
        autoCacheState.sizeMb,
        regions.size
    ) {
        val (tilesBytes, chartsBytes) = withContext(Dispatchers.IO) {
            MapLibreNetworkConfig.getAutoCachedMapsSizeBytes(context) to
                MapLibreNetworkConfig.getImportedChartsSizeBytes(context)
        }
        tileCacheMb = tilesBytes / (1024f * 1024f)
        importedChartsMb = chartsBytes / (1024f * 1024f)
    }

    val totalActualCacheMb = tileCacheMb + importedChartsMb

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            offlineMapManager.importLocalChartFromUri(uri) {
                refreshActualCacheSizes()
                onOpenMapTab()
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. خريطة الساحل الأوفلاين (30 كم عبر OkHttpClient) + حجم الكاش الفعلي على الهاتف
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
                            text = "خريطة الساحل الأوفلاين (30 كم)",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = when {
                                !isProActive -> "باقة Pro"
                                autoCacheState.stage == AutoCacheStage.READY -> "محفوظة ✓"
                                autoCacheState.stage == AutoCacheStage.CACHING -> "${autoCacheState.progressPercent}%"
                                autoCacheState.stage == AutoCacheStage.ERROR -> "لم يكتمل"
                                autoCacheState.stage == AutoCacheStage.IDLE -> if (tileCacheMb >= 0.1f) "كاش متاح" else "غير محفوظة"
                                else -> "غير محفوظة"
                            },
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelLarge,
                            color = when {
                                !isProActive -> MaterialTheme.colorScheme.secondary
                                autoCacheState.stage == AutoCacheStage.READY -> MaterialTheme.colorScheme.primary
                                autoCacheState.stage == AutoCacheStage.ERROR -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }

                    // Actual Device Cache Size Banner
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "حجم الكاش الفعلي على الهاتف:",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${"%.1f".format(totalActualCacheMb)} ميجابايت",
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                text = "كاش البلاطات: ${"%.1f".format(tileCacheMb)} MB · ملفات MBTiles/PMTiles: ${"%.1f".format(importedChartsMb)} MB",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Text(
                        text = "يحفظ القمر الصناعي وعلامات البحر OpenSeaMap وتسميات الساحل لنطاق 30 كم داخل كاش التطبيق عبر OkHttp بمعدل هادئ (3 طلبات/ثانية) لتعمل الخريطة بالكامل بدون إنترنت.",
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = autoCacheState.statusLabelAr.ifBlank { "جارٍ تحميل البلاطات..." },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${"%.1f".format(autoCacheState.sizeMb)} MB",
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else if (autoCacheState.stage == AutoCacheStage.READY) {
                        val sizeText = "%.1f".format(maxOf(autoCacheState.sizeMb, tileCacheMb))
                        val tilesCount = autoCacheState.completedTiles
                        Text(
                            text = if (tilesCount > 0L) {
                                "تم حفظ $tilesCount بلاطة خريطة ($sizeText ميجابايت في الكاش)"
                            } else {
                                "الحجم المحفوظ في الكاش: $sizeText ميجابايت"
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
                        enabled = !isProActive || autoCacheState.stage != AutoCacheStage.CACHING,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            if (!isProActive) {
                                onRequireProUpgrade("تحميل خرائط الساحل أوفلاين (30 كم)")
                            } else {
                                offlineMapManager.setActiveChart(null)
                                autoCacheManager.ensureCoastalRegionCached(
                                    centerLat = currentLat,
                                    centerLon = currentLon,
                                    isNightAmoled = isNightAmoled,
                                    forceRetry = true
                                )
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(
                            text = when {
                                !isProActive -> "تحميل خريطة منطقتي (30 كم) · Pro"
                                autoCacheState.stage == AutoCacheStage.CACHING -> "جارٍ التحميل (${autoCacheState.progressPercent}%)..."
                                else -> "تحميل خريطة منطقتي (30 كم)"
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
                    } else if (autoCacheState.stage == AutoCacheStage.READY || tileCacheMb >= 0.1f) {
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
                            text = "حجم كاش البلاطات الفعلي: ${"%.1f".format(tileCacheMb)} ميجابايت",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        )
                        OutlinedButton(
                            enabled = !isClearingCache && autoCacheState.stage != AutoCacheStage.CACHING,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                isClearingCache = true
                                MapLibreNetworkConfig.clearAutoCachedMaps(context) {
                                    autoCacheManager.resetCacheMetadataAfterClear()
                                    refreshActualCacheSizes {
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
                                text = if (isClearingCache) "جارٍ المسح..." else "مسح الكاش",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // 2. استيراد ملف خريطة من الهاتف (.mbtiles / .pmtiles) بنسخه لمجلد التطبيق الداخلي أولاً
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
                        text = "استيراد ملف .mbtiles أو .pmtiles",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "يتم نسخ الملف المختار إلى مجلد التطبيق الداخلي أولاً وفحص صلاحيته ليفتح فوراً أوفلاين حتى لو نقلت الملف الأصلي أو حذفته.",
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
                                "جارٍ نسخ الملف لمجلد التطبيق وفحصه..."
                            } else {
                                "استيراد ملف .mbtiles / .pmtiles من الهاتف"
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
                    text = "ملفات الخرائط المستوردة بذاكرة التطبيق (${regions.size})",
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
                                    refreshActualCacheSizes()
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
