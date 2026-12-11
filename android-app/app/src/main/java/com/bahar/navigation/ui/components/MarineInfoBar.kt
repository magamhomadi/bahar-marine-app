package com.bahar.navigation.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bahar.navigation.data.OfflineMarineWeatherCache
import com.bahar.navigation.location.MarineLocationFix
import java.util.Locale
import kotlin.math.roundToInt

private enum class GpsLampStatus {
    STRONG_GREEN,
    MEDIUM_ORANGE,
    LOST_OR_WEAK_RED
}

private fun cardinalDirectionShortAr(bearingDeg: Float): String {
    val norm = ((bearingDeg % 360f) + 360f) % 360f
    return when {
        norm < 22.5f || norm >= 337.5f -> "ش"
        norm < 67.5f -> "ش.ق"
        norm < 112.5f -> "ق"
        norm < 157.5f -> "ج.ق"
        norm < 202.5f -> "ج"
        norm < 247.5f -> "ج.غ"
        norm < 292.5f -> "غ"
        else -> "ش.غ"
    }
}

@Composable
fun MarineInfoBar(
    currentFix: MarineLocationFix?,
    boatHeadingDeg: Float = 0f,
    isGpsServiceEnabled: Boolean,
    hasDangerHazard: Boolean = false,
    currentLonForMoon: Double,
    batteryPercent: Int,
    weatherCache: OfflineMarineWeatherCache,
    isSyncingWeather: Boolean,
    showForecastDialog: Boolean,
    onOpenForecastDialog: () -> Unit,
    onDismissForecastDialog: () -> Unit,
    onRefreshWeather: () -> Unit,
    onOpenCompass: () -> Unit = {},
    leadingContent: @Composable () -> Unit = {},
    trailingContent: @Composable () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showKmh by remember { mutableStateOf(false) }
    var selectedDialogTab by remember { mutableStateOf(0) }
    val haptic = LocalHapticFeedback.current

    val speedDisplay = currentFix?.let { fix ->
        if (showKmh) {
            val kmh = fix.speedKnots * 1.852
            String.format(Locale.US, "%.1f كم/س", kmh)
        } else {
            String.format(Locale.US, "%.1f عقدة", fix.speedKnots)
        }
    } ?: if (showKmh) "0.0 كم/س" else "0.0 عقدة"

    val normalizedHeading = (((boatHeadingDeg.roundToInt() % 360) + 360) % 360)
    val headingDisplay = "${String.format(Locale.US, "%03d°", normalizedHeading)} ${cardinalDirectionShortAr(boatHeadingDeg)}"

    val gpsLampStatus = when {
        !isGpsServiceEnabled || currentFix == null || currentFix.accuracyMeters > 50f ->
            GpsLampStatus.LOST_OR_WEAK_RED
        currentFix.accuracyMeters <= 20f ->
            GpsLampStatus.STRONG_GREEN
        else ->
            GpsLampStatus.MEDIUM_ORANGE
    }

    val activeWindKnots = remember(weatherCache) { weatherCache.activeWindKnots() }
    val activeWaveMeters = remember(weatherCache) { weatherCache.activeWaveMeters() }
    val activeGustKnots = remember(weatherCache) { weatherCache.activeWindGustsKnots() }
    val stormSummary = remember(weatherCache) { weatherCache.analyzeStormAndRainAlerts() }
    val isWeatherHazardNow = activeWindKnots > 18.0 ||
        activeWaveMeters > 1.5 ||
        activeGustKnots > 22.0 ||
        stormSummary.has24hRedWarning

    val statusLabel: String
    val statusValue: String
    val statusColor: Color

    when {
        hasDangerHazard -> {
            statusLabel = "تنبيه ملاحي"
            statusValue = "⚠️ منطقة خطر"
            statusColor = MaterialTheme.colorScheme.error
        }
        isWeatherHazardNow -> {
            statusLabel = "حالة البحر"
            statusValue = "⚠️ ${String.format(Locale.US, "%.0f", activeWindKnots)}ع"
            statusColor = Color(0xFFDC2626)
        }
        !isGpsServiceEnabled -> {
            statusLabel = "الاتصال"
            statusValue = "GPS مغلق"
            statusColor = MaterialTheme.colorScheme.error
        }
        currentFix == null -> {
            statusLabel = "الاتصال"
            statusValue = "بحث GPS"
            statusColor = MaterialTheme.colorScheme.error
        }
        currentFix.accuracyMeters > 50f -> {
            statusLabel = "GPS ضعيف"
            statusValue = "±${currentFix.accuracyMeters.roundToInt()} م"
            statusColor = Color(0xFFD97706)
        }
        else -> {
            statusLabel = "متصل · ${String.format(Locale.US, "%.0f", activeWindKnots)}ع"
            statusValue = "±${currentFix.accuracyMeters.roundToInt()} م"
            statusColor = if (gpsLampStatus == GpsLampStatus.STRONG_GREEN) {
                Color(0xFF16A34A)
            } else {
                Color(0xFFD97706)
            }
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        ),
        tonalElevation = 4.dp,
        shadowElevation = 6.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            leadingContent()

            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                // 1. Speed in Knots (tap to toggle km/h)
                CompactTelemetryCell(
                    label = "السرعة",
                    value = speedDisplay,
                    valueColor = MaterialTheme.colorScheme.primary,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showKmh = !showKmh
                    },
                    modifier = Modifier.weight(1f)
                )

                VerticalDivider(
                    modifier = Modifier.height(26.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                )

                // 2. Compass / Heading (tap to open Compass)
                CompactTelemetryCell(
                    label = "الاتجاه",
                    value = headingDisplay,
                    valueColor = MaterialTheme.colorScheme.onSurface,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenCompass()
                    },
                    modifier = Modifier.weight(1f)
                )

                VerticalDivider(
                    modifier = Modifier.height(26.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                )

                // 3. GPS & Weather/Hazard Warning Status (tap to open 5-day forecast & Moon/Tide)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1.1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedDialogTab = 0
                            onOpenForecastDialog()
                        }
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        GpsBlinkingLamp(status = gpsLampStatus)
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = statusValue,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold,
                        style = MaterialTheme.typography.labelLarge,
                        fontSize = 12.5.sp,
                        color = statusColor,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            trailingContent()
        }
    }

    if (showForecastDialog) {
        val activeHours = remember(weatherCache) {
            weatherCache.hours5Days.ifEmpty { weatherCache.hours48 }
        }
        AlertDialog(
            onDismissRequest = onDismissForecastDialog,
            title = {
                Text(
                    text = if (selectedDialogTab == 0) "الطقس البحري (5 أيام)" else "القمر والمد والجزر",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 540.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Independent 2-section switcher separating Marine Weather from Moon & Tides
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val isWeatherSelected = selectedDialogTab == 0
                        Surface(
                            color = if (isWeatherSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { selectedDialogTab = 0 }
                        ) {
                            Text(
                                text = "🌊 الطقس (5 أيام)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isWeatherSelected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)
                            )
                        }

                        val isMoonSelected = selectedDialogTab == 1
                        Surface(
                            color = if (isMoonSelected) {
                                MaterialTheme.colorScheme.tertiary
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { selectedDialogTab = 1 }
                        ) {
                            Text(
                                text = "🌙 القمر والمد",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isMoonSelected) {
                                    MaterialTheme.colorScheme.onTertiary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)
                            )
                        }
                    }

                    if (selectedDialogTab == 0) {
                        MarineWeatherForecastCard(
                            weatherCache = weatherCache
                        )

                        HorizontalDivider()

                        Text(
                            text = if (weatherCache.updatedAtEpochMs > 0L) {
                                "الساعات القادمة (كل 3 ساعات — متاحة أوفلاين · البطارية $batteryPercent%):"
                            } else {
                                "اضغط \"تحديث الطقس (5 أيام)\" عند توفر الشبكة لحفظ التوقعات أوفلاين:"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )

                        if (activeHours.isEmpty()) {
                            Text(
                                text = "الرياح: ${"%.1f".format(activeWindKnots)} عقدة (${weatherCache.activeWindDirAr()}) · الموج: ${"%.1f".format(activeWaveMeters)} م (${weatherCache.activeWaveDirAr()}) · الحرارة: ${"%.1f".format(weatherCache.activeTempC())}°م · الرؤية: ${weatherCache.activeVisibilityLabelAr()}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                activeHours.take(48).filterIndexed { idx, _ -> idx % 3 == 0 }.forEach { hour ->
                                    val badgeLabel = when {
                                        hour.isThunderstorm -> "عاصفة رعدية"
                                        hour.isHeavyRain -> "مطر غزير"
                                        hour.isSevereGust -> "هبات >22ع"
                                        hour.isMarineHazard -> "تحذير"
                                        else -> null
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "${hour.timeLabel} (${hour.tidePhaseLabel})",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                if (badgeLabel != null) {
                                                    Surface(
                                                        color = Color(0xFFDC2626),
                                                        shape = RoundedCornerShape(6.dp)
                                                    ) {
                                                        Text(
                                                            text = badgeLabel,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.Bold,
                                                            color = Color.White,
                                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            val rainSnippet = if (hour.precipitationProbability >= 20 || hour.rainMm > 0.0) {
                                                " · مطر ${hour.precipitationProbability}% (${"%.1f".format(hour.rainMm)} ملم)"
                                            } else {
                                                ""
                                            }
                                            Text(
                                                text = "${hour.weatherDescriptionAr} · ${"%.0f".format(hour.temperatureC)}°م$rainSnippet · ${"%.0f".format(hour.surfacePressureHpa)} hPa",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (hour.hasFog || hour.isThunderstorm || hour.isHeavyRain) {
                                                    Color(0xFFDC2626)
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                }
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = "${"%.0f".format(hour.windKnots)}ع ${hour.windDirectionLabel} · ${"%.1f".format(hour.waveHeightMeters)}م (${"%.0f".format(hour.wavePeriodSeconds)}ث)",
                                                fontFamily = FontFamily.Monospace,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (hour.isMarineHazard) Color(0xFFDC2626) else MaterialTheme.colorScheme.onSurface,
                                                fontWeight = if (hour.isMarineHazard) FontWeight.Bold else FontWeight.Normal
                                            )
                                            Text(
                                                text = "هبّات ${"%.0f".format(hour.windGustsKnots)}ع · ${hour.visibilityLabelAr}",
                                                fontFamily = FontFamily.Monospace,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (hour.isSevereGust) Color(0xFFDC2626) else MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontWeight = if (hour.isSevereGust) FontWeight.Bold else FontWeight.Normal
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        MoonTideOnlyCard(
                            longitudeDeg = currentLonForMoon,
                            weatherCache = weatherCache
                        )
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
                        text = if (isSyncingWeather) "جاري التحميل..." else "تحديث الطقس (5 أيام)",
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
private fun CompactTelemetryCell(
    label: String,
    value: String,
    valueColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.ExtraBold,
            style = MaterialTheme.typography.labelLarge,
            fontSize = 12.5.sp,
            color = valueColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun GpsBlinkingLamp(status: GpsLampStatus) {
    key(status) {
        val transition = rememberInfiniteTransition(label = "gps_led_lamp")
        val halfCycleMs = when (status) {
            GpsLampStatus.STRONG_GREEN -> 750
            GpsLampStatus.MEDIUM_ORANGE -> 450
            GpsLampStatus.LOST_OR_WEAK_RED -> 250
        }
        val minAlpha = when (status) {
            GpsLampStatus.STRONG_GREEN -> 0.40f
            GpsLampStatus.MEDIUM_ORANGE -> 0.25f
            GpsLampStatus.LOST_OR_WEAK_RED -> 0.15f
        }
        val lampAlpha by transition.animateFloat(
            initialValue = 1.0f,
            targetValue = minAlpha,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = halfCycleMs),
                repeatMode = RepeatMode.Reverse
            ),
            label = "gps_lamp_alpha"
        )
        val lampColor = when (status) {
            GpsLampStatus.STRONG_GREEN -> Color(0xFF22C55E)
            GpsLampStatus.MEDIUM_ORANGE -> Color(0xFFF59E0B)
            GpsLampStatus.LOST_OR_WEAK_RED -> Color(0xFFEF4444)
        }

        Box(
            modifier = Modifier.size(11.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(11.dp)
                    .alpha(lampAlpha * 0.35f)
                    .clip(CircleShape)
                    .background(lampColor)
            )
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .alpha(lampAlpha)
                    .clip(CircleShape)
                    .background(lampColor)
            )
        }
    }
}
