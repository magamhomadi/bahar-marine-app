package com.bahar.navigation.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.bahar.navigation.maps.AutoCacheStage
import com.bahar.navigation.maps.AutoOfflineCoastalCacheManager
import com.bahar.navigation.maps.ChartDownloadStatus
import com.bahar.navigation.maps.OfflineMapManager

@Composable
fun MapDownloadSettingsDialog(
    isFirstRunPrompt: Boolean,
    targetLat: Double,
    targetLon: Double,
    isNightAmoled: Boolean,
    isProActive: Boolean = true,
    onRequireProUpgrade: (String) -> Unit = {},
    autoCacheManager: AutoOfflineCoastalCacheManager,
    offlineMapManager: OfflineMapManager,
    onOpenOfflineMapsScreen: () -> Unit,
    onDismiss: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val autoCacheState by autoCacheManager.state.collectAsState()
    val savedUrl by offlineMapManager.savedCustomMapUrl.collectAsState()
    val regions by offlineMapManager.regions.collectAsState()

    var mapUrlInput by remember(savedUrl) {
        mutableStateOf(
            savedUrl.ifBlank { DEFAULT_PRESET_MAP_URL }
        )
    }
    var urlErrorMessage by remember { mutableStateOf<String?>(null) }

    val customRegion = regions.firstOrNull { it.id == OfflineMapManager.CUSTOM_URL_REGION_ID }
        ?: regions.firstOrNull()

    AlertDialog(
        onDismissRequest = {
            autoCacheManager.markFirstRunPromptSeen()
            onDismiss()
        },
        title = {
            Text(
                text = if (isFirstRunPrompt) {
                    "تحميل الخريطة للعمل بدون إنترنت"
                } else {
                    "إعدادات رابط وتحميل الخريطة"
                },
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .animateContentSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (isFirstRunPrompt) {
                        "مرحباً بك في بحّار! حمّل خريطة ساحلك الآن من أول تشغيل لتعمل معك في عرض البحر بدون إنترنت."
                    } else {
                        "حمّل خريطة الساحل تلقائياً حول موقعك، أو أدخل رابط تحميل مباشر لملف الخريطة واضغط زر التحميل."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // 1. One-tap Automatic Coastal Offline Map Download
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "التحميل التلقائي لخريطة الساحل (30 كم)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "المركز: ${"%.4f".format(targetLat)}, ${"%.4f".format(targetLon)}",
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (autoCacheState.stage == AutoCacheStage.CACHING) {
                            LinearProgressIndicator(
                                progress = { (autoCacheState.progressPercent / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (autoCacheState.statusLabelAr.isNotBlank()) {
                            val displayStatus = if (autoCacheState.stage == AutoCacheStage.ERROR &&
                                !autoCacheState.errorReasonAr.isNullOrBlank() &&
                                autoCacheState.errorReasonAr != autoCacheState.statusLabelAr
                            ) {
                                "${autoCacheState.statusLabelAr}: ${autoCacheState.errorReasonAr}"
                            } else {
                                autoCacheState.statusLabelAr
                            }
                            Text(
                                text = displayStatus,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = when (autoCacheState.stage) {
                                    AutoCacheStage.READY -> MaterialTheme.colorScheme.primary
                                    AutoCacheStage.ERROR -> MaterialTheme.colorScheme.error
                                    else -> MaterialTheme.colorScheme.onSurface
                                }
                            )
                        }

                        Button(
                            enabled = !isProActive || autoCacheState.stage != AutoCacheStage.CACHING,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                autoCacheManager.markFirstRunPromptSeen()
                                if (!isProActive) {
                                    onDismiss()
                                    onRequireProUpgrade("تحميل خرائط الساحل أوفلاين (30 كم)")
                                } else {
                                    autoCacheManager.ensureCoastalRegionCached(
                                        centerLat = targetLat,
                                        centerLon = targetLon,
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
                            Icon(
                                imageVector = BaharIcons.CoastOffline,
                                contentDescription = null,
                                modifier = Modifier.padding(end = 8.dp)
                            )
                            Text(
                                text = when {
                                    !isProActive -> "تحميل خريطة منطقتي (30 كم) · Pro"
                                    autoCacheState.stage == AutoCacheStage.CACHING -> "جارٍ التحميل (${autoCacheState.progressPercent}%)..."
                                    autoCacheState.stage == AutoCacheStage.READY -> "تحديث خريطة منطقتي (30 كم) ✓"
                                    else -> "تحميل خريطة منطقتي (30 كم)"
                                },
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                HorizontalDivider()

                // 2. Direct Map Download Link + Button in Settings
                Text(
                    text = "رابط تحميل الخريطة المباشر (.mbtiles / .pmtiles)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )

                OutlinedTextField(
                    value = mapUrlInput,
                    onValueChange = {
                        mapUrlInput = it
                        urlErrorMessage = null
                    },
                    label = { Text("رابط تحميل الخريطة") },
                    placeholder = { Text("https://example.com/coast.mbtiles") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                urlErrorMessage?.let { err ->
                    Text(
                        text = err,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (customRegion != null &&
                    (customRegion.status == ChartDownloadStatus.DOWNLOADING ||
                        customRegion.status == ChartDownloadStatus.DOWNLOADED ||
                        customRegion.status == ChartDownloadStatus.ERROR)
                ) {
                    val pct = (customRegion.progressFraction * 100f).toInt()
                    if (customRegion.status == ChartDownloadStatus.DOWNLOADING) {
                        LinearProgressIndicator(
                            progress = { customRegion.progressFraction },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "جارٍ تحميل الملف: $pct%",
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.labelSmall
                        )
                    } else if (customRegion.status == ChartDownloadStatus.DOWNLOADED &&
                        customRegion.id == OfflineMapManager.CUSTOM_URL_REGION_ID
                    ) {
                        Text(
                            text = "تم تحميل الخريطة من الرابط وتفعيلها بنجاح ✓",
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    } else if (customRegion.status == ChartDownloadStatus.ERROR && customRegion.errorMessage != null) {
                        Text(
                            text = customRegion.errorMessage,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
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
                            val ok = offlineMapManager.startCustomUrlDownload(mapUrlInput)
                            if (!ok) {
                                urlErrorMessage = "أدخل رابط تحميل صحيح يبدأ بـ https:// أو http://"
                            } else {
                                autoCacheManager.markFirstRunPromptSeen()
                            }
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
                            text = "تحميل من الرابط",
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            textAlign = TextAlign.Center
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            autoCacheManager.markFirstRunPromptSeen()
                            onDismiss()
                            onOpenOfflineMapsScreen()
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                        modifier = Modifier
                            .weight(0.9f)
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(
                            text = "خرائط الساحل",
                            maxLines = 2,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    autoCacheManager.markFirstRunPromptSeen()
                    onDismiss()
                }
            ) {
                Text(if (isFirstRunPrompt) "متابعة للخريطة" else "إغلاق")
            }
        }
    )
}

private const val DEFAULT_PRESET_MAP_URL = ""
