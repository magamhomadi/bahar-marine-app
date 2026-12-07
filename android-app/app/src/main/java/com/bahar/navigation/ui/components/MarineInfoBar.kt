package com.bahar.navigation.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bahar.navigation.data.OfflineMarineWeatherCache
import com.bahar.navigation.location.MarineLocationFix

@Composable
fun MarineInfoBar(
    currentFix: MarineLocationFix?,
    batteryPercent: Int,
    weatherCache: OfflineMarineWeatherCache,
    isSyncingWeather: Boolean,
    onRefreshWeather: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showKmh by remember { mutableStateOf(false) }
    var showForecastDialog by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current

    val speedDisplay = currentFix?.let { fix ->
        if (showKmh) {
            val kmh = fix.speedKnots * 1.852
            "${"%.1f".format(kmh)} كم/س"
        } else {
            "${"%.1f".format(fix.speedKnots)} عقدة"
        }
    } ?: if (showKmh) "0.0 كم/س" else "0.0 عقدة"

    val gpsAccuracyText = currentFix?.let { "±${it.accuracyMeters.toInt()}م" } ?: "بحث GPS"
    val gpsQualityLabel = when {
        currentFix == null -> "غير متصل"
        currentFix.accuracyMeters <= 8f -> "ممتاز"
        currentFix.accuracyMeters <= 20f -> "جيد"
        else -> "ضعيف"
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(14.dp),
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "السرعة: $speedDisplay",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showKmh = !showKmh
                    }
                )
                Text(
                    text = "GPS: $gpsQualityLabel ($gpsAccuracyText)",
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "البطارية: $batteryPercent%",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        color = MaterialTheme.colorScheme.background.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(10.dp)
                    )
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showForecastDialog = true
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "رياح ${"%.0f".format(weatherCache.summaryWindKnots)} عقدة (${weatherCache.summaryWindDirAr}) · موج ${"%.1f".format(weatherCache.summaryWaveMeters)}م",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${weatherCache.nextHighTideLabel} · 48 ساعة",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }

    if (showForecastDialog) {
        AlertDialog(
            onDismissRequest = { showForecastDialog = false },
            title = {
                Text(
                    text = "توقعات البحر والمد والجزر (48 ساعة أوفلاين)",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (weatherCache.updatedAtEpochMs > 0L) {
                            "آخر تحديث مخزن محلياً لـ (${weatherCache.locationLabel}) — متاح للقراءة في عرض البحر بدون إنترنت."
                        } else {
                            "تقدير بحري ابتدائي: اضغط \"تحديث التوقعات\" قبل الإبحار عند توفر الإنترنت لحفظ توقعات 48 ساعة."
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
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onRefreshWeather()
                    }
                ) {
                    Text(if (isSyncingWeather) "جاري التحميل..." else "تحديث الطقس قبل الإبحار")
                }
            },
            dismissButton = {
                TextButton(onClick = { showForecastDialog = false }) {
                    Text("إغلاق")
                }
            }
        )
    }
}
