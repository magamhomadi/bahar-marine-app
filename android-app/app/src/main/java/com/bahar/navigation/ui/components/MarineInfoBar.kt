package com.bahar.navigation.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import com.bahar.navigation.data.OfflineMarineWeatherCache
import com.bahar.navigation.location.MarineLocationFix
import kotlin.math.roundToInt

@Composable
fun MarineInfoBar(
    currentFix: MarineLocationFix?,
    batteryPercent: Int,
    weatherCache: OfflineMarineWeatherCache,
    isSyncingWeather: Boolean,
    showForecastDialog: Boolean,
    onOpenForecastDialog: () -> Unit,
    onDismissForecastDialog: () -> Unit,
    onRefreshWeather: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showKmh by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current

    val speedDisplay = currentFix?.let { fix ->
        if (showKmh) {
            val kmh = fix.speedKnots * 1.852
            "${"%.1f".format(kmh)} كم/س"
        } else {
            "${"%.1f".format(fix.speedKnots)} عقدة"
        }
    } ?: if (showKmh) "0.0 كم/س" else "0.0 عقدة"

    val gpsDisplay = currentFix?.let { "±${it.accuracyMeters.roundToInt()} م" } ?: "جاري البحث"
    val windWaveDisplay = "${"%.0f".format(weatherCache.summaryWindKnots)}ع · ${"%.1f".format(weatherCache.summaryWaveMeters)}م"

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
        shape = RoundedCornerShape(16.dp),
        tonalElevation = 3.dp,
        shadowElevation = 4.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MetricChip(
                label = "السرعة",
                value = speedDisplay,
                valueColor = MaterialTheme.colorScheme.primary,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    showKmh = !showKmh
                }
            )

            VerticalDivider(modifier = Modifier.heightIn(max = 26.dp))

            MetricChip(
                label = "دقة GPS",
                value = gpsDisplay,
                valueColor = if (currentFix != null && currentFix.accuracyMeters <= 15f) {
                    MaterialTheme.colorScheme.tertiary
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )

            VerticalDivider(modifier = Modifier.heightIn(max = 26.dp))

            MetricChip(
                label = "الرياح والموج",
                value = windWaveDisplay,
                valueColor = MaterialTheme.colorScheme.secondary,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onOpenForecastDialog()
                }
            )

            VerticalDivider(modifier = Modifier.heightIn(max = 26.dp))

            MetricChip(
                label = "البطارية",
                value = "$batteryPercent%",
                valueColor = if (batteryPercent <= 15) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
        }
    }

    if (showForecastDialog) {
        AlertDialog(
            onDismissRequest = onDismissForecastDialog,
            title = {
                Text(
                    text = "توقعات البحر والمد والجزر (48 ساعة)",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (weatherCache.updatedAtEpochMs > 0L) {
                            "آخر تحديث مخزن محلياً لـ (${weatherCache.locationLabel}) — متاح للقراءة في عرض البحر بدون إنترنت."
                        } else {
                            "تقدير بحري ابتدائي: اضغط \"تحديث الطقس\" قبل الإبحار عند توفر الإنترنت لحفظ توقعات 48 ساعة."
                        },
                        style = MaterialTheme.typography.bodySmall
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(weatherCache.nextHighTideLabel, fontWeight = FontWeight.Bold)
                        Text(weatherCache.nextLowTideLabel, fontWeight = FontWeight.Bold)
                    }

                    HorizontalDivider()

                    if (weatherCache.hours48.isEmpty()) {
                        Text(
                            text = "الرياح الحالية: ${"%.1f".format(weatherCache.summaryWindKnots)} عقدة (${weatherCache.summaryWindDirAr}) · الموج: ${"%.1f".format(weatherCache.summaryWaveMeters)} متر",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 260.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(weatherCache.hours48.filterIndexed { idx, _ -> idx % 3 == 0 }) { hour ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${hour.timeLabel} (${hour.tidePhaseLabel})",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${"%.0f".format(hour.windKnots)} عقدة ${hour.windDirectionLabel} · ${"%.1f".format(hour.waveHeightMeters)}م",
                                        fontFamily = FontFamily.Monospace,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isSyncingWeather,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onRefreshWeather()
                    }
                ) {
                    Text(
                        text = if (isSyncingWeather) "جاري التحميل..." else "تحديث الطقس قبل الإبحار",
                        maxLines = 2
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissForecastDialog) {
                    Text("إغلاق")
                }
            }
        )
    }
}

@Composable
private fun MetricChip(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color,
    onClick: (() -> Unit)? = null
) {
    Column(
        horizontalAlignment = Alignment.Start,
        modifier = if (onClick != null) {
            Modifier.clickable(onClick = onClick)
        } else {
            Modifier
        }
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Text(
            text = value,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.labelLarge,
            color = valueColor,
            maxLines = 1
        )
    }
}
