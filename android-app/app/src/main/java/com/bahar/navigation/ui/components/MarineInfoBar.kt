package com.bahar.navigation.ui.components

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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
            "${"%.1f".format(fix.speedKnots)} ع"
        }
    } ?: if (showKmh) "0.0 كم/س" else "0.0 ع"

    val gpsDisplay = currentFix?.let { "±${it.accuracyMeters.roundToInt()}م" } ?: "بحث"
    val windWaveDisplay = "${"%.0f".format(weatherCache.summaryWindKnots)}ع·${"%.1f".format(weatherCache.summaryWaveMeters)}م"

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        shape = RoundedCornerShape(10.dp),
        tonalElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = speedDisplay,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    showKmh = !showKmh
                }
            )

            Text(
                text = "GPS $gpsDisplay",
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1
            )

            Text(
                text = windWaveDisplay,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary,
                maxLines = 1,
                modifier = Modifier.clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onOpenForecastDialog()
                }
            )

            Text(
                text = "$batteryPercent%",
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1
            )
        }
    }

    if (showForecastDialog) {
        AlertDialog(
            onDismissRequest = onDismissForecastDialog,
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
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onRefreshWeather()
                    }
                ) {
                    Text(if (isSyncingWeather) "جاري التحميل..." else "تحديث الطقس قبل الإبحار")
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
