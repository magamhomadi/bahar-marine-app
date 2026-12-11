package com.bahar.navigation.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bahar.navigation.data.DailyMarineForecast
import com.bahar.navigation.data.MarineDayPeriodSummary
import com.bahar.navigation.data.MarineSafetyRating
import com.bahar.navigation.data.MoonSolunarEngine
import com.bahar.navigation.data.OfflineMarineWeatherCache
import com.bahar.navigation.data.TideStrengthType
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos

private fun safetyRatingBgColor(rating: MarineSafetyRating): Color = when (rating) {
    MarineSafetyRating.SAFE -> Color(0xFF16A34A)
    MarineSafetyRating.CAUTION -> Color(0xFFD97706)
    MarineSafetyRating.DANGER -> Color(0xFFDC2626)
}

@Composable
fun MarineWeatherForecastCard(
    weatherCache: OfflineMarineWeatherCache,
    modifier: Modifier = Modifier,
    onRefreshWeather: (() -> Unit)? = null,
    isSyncingWeather: Boolean = false
) {
    val nowMs = remember(weatherCache.updatedAtEpochMs) {
        System.currentTimeMillis()
    }
    val activeHour = remember(weatherCache, nowMs) { weatherCache.resolveCurrentHour(nowMs) }
    val activeWind = remember(weatherCache, nowMs) { weatherCache.activeWindKnots(nowMs) }
    val activeWindDirAr = remember(weatherCache, nowMs) { weatherCache.activeWindDirAr(nowMs) }
    val activeWindDirDeg = remember(weatherCache, nowMs) { weatherCache.activeWindDirDeg(nowMs) }
    val activeWave = remember(weatherCache, nowMs) { weatherCache.activeWaveMeters(nowMs) }
    val activeWavePeriod = activeHour?.wavePeriodSeconds ?: 5.0
    val activeWaveDirAr = remember(weatherCache, nowMs) { weatherCache.activeWaveDirAr(nowMs) }
    val activeWaveDirDeg = remember(weatherCache, nowMs) { weatherCache.activeWaveDirDeg(nowMs) }
    val activeTempC = remember(weatherCache, nowMs) { weatherCache.activeTempC(nowMs) }
    val activeVisibilityLabel = remember(weatherCache, nowMs) { weatherCache.activeVisibilityLabelAr(nowMs) }
    val activeHasFog = remember(weatherCache, nowMs) { weatherCache.activeHasFog(nowMs) }
    val activeGusts = remember(weatherCache, nowMs) { weatherCache.activeWindGustsKnots(nowMs) }
    val activePressure = remember(weatherCache, nowMs) { weatherCache.activePressureHpa(nowMs) }
    val activePrecipProb = remember(weatherCache, nowMs) { weatherCache.activePrecipProb(nowMs) }
    val activeRainMm = remember(weatherCache, nowMs) { weatherCache.activeRainMm(nowMs) }
    val stormSummary = remember(weatherCache, nowMs) { weatherCache.analyzeStormAndRainAlerts(nowMs) }
    val dailyForecasts = remember(weatherCache, nowMs) { weatherCache.build5DayForecast(nowMs) }

    var selectedDayIdx by remember(dailyForecasts.size) { mutableIntStateOf(0) }
    val safeSelectedIdx = selectedDayIdx.coerceIn(0, (dailyForecasts.size - 1).coerceAtLeast(0))
    val selectedDay: DailyMarineForecast? = dailyForecasts.getOrNull(safeSelectedIdx)

    val isWindHazard = activeWind > 18.0
    val isWaveHazard = activeWave > 1.5
    val isGustHazard = activeGusts > 22.0
    val isHazardNow = isWindHazard || isWaveHazard || isGustHazard
    val isUpcomingHazard = !isHazardNow &&
        (weatherCache.maxWind48Knots > 18.0 || weatherCache.maxWave48Meters > 1.5 || weatherCache.maxGust48Knots > 22.0)

    val cacheStatusText = remember(
        weatherCache.updatedAtEpochMs,
        weatherCache.isFallbackEstimate,
        weatherCache.hours5Days.size
    ) {
        if (weatherCache.updatedAtEpochMs > 0L && !weatherCache.isFallbackEstimate) {
            val fmt = SimpleDateFormat("dd/MM HH:mm", Locale.US)
            val updatedStr = fmt.format(Date(weatherCache.updatedAtEpochMs))
            val daysLoaded = (weatherCache.hours5Days.size / 24).coerceAtLeast(if (weatherCache.hours48.isNotEmpty()) 2 else 0)
            if (weatherCache.isCacheValid5Days(nowMs)) {
                "مخزّن أوفلاين ($daysLoaded أيام) · آخر تحديث $updatedStr"
            } else if (weatherCache.isCacheValid48h(nowMs)) {
                "مخزّن محلياً ($daysLoaded أيام) · آخر تحديث $updatedStr"
            } else {
                "كاش قديم ($updatedStr) — اضغط تحديث قبل الإبحار"
            }
        } else {
            "تقدير مبدئي — اضغط تحديث لجلب توقعات 5 أيام وحفظها أوفلاين"
        }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header + Status + Sync action
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "الطقس البحري (5 أيام)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "${weatherCache.locationLabel} · $cacheStatusText",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (onRefreshWeather != null) {
                    Button(
                        onClick = onRefreshWeather,
                        enabled = !isSyncingWeather,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        if (isSyncingWeather) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("جاري...", style = MaterialTheme.typography.labelSmall)
                        } else {
                            Text("تحديث", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                } else if (isHazardNow || stormSummary.has24hRedWarning || isUpcomingHazard) {
                    Surface(
                        color = Color(0xFFDC2626),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = when {
                                stormSummary.has24hRedWarning -> "⚠️ تحذير عاصفة 24س"
                                isHazardNow -> "⚠️ تحذير بحري"
                                else -> "⚠️ تحذير 48س"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Prominent 24h Storm / Heavy Rain / >22kt Gusts Red Warning Bar
            if (stormSummary.has24hRedWarning) {
                Surface(
                    color = Color(0xFFDC2626),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = stormSummary.warningTitleAr.ifBlank { "⛈️ تحذير جوي خلال الـ 24 ساعة القادمة" },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                        Text(
                            text = "${stormSummary.warningBannerTextAr} — يُنصح بتأجيل الإبحار",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White.copy(alpha = 0.96f)
                        )
                    }
                }
            }

            if (isHazardNow) {
                Surface(
                    color = Color(0xFFDC2626),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val reasons = buildList {
                        if (isWindHazard) add("الرياح ${String.format(Locale.US, "%.1f", activeWind)} عقدة (> 18 عقدة)")
                        if (isGustHazard) add("الهبّات ${String.format(Locale.US, "%.0f", activeGusts)} عقدة (> 22 عقدة)")
                        if (isWaveHazard) add("الموج ${String.format(Locale.US, "%.1f", activeWave)} م (> 1.5 م)")
                    }.joinToString(" · ")
                    Text(
                        text = "تنبيه خطر للإبحار الآن: $reasons",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }
            }

            // Current Hour Snapshot
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp))
                    .border(
                        width = if (isHazardNow || stormSummary.has24hRedWarning) 1.5.dp else 1.dp,
                        color = if (isHazardNow || stormSummary.has24hRedWarning) Color(0xFFDC2626) else MaterialTheme.colorScheme.outlineVariant,
                        shape = RoundedCornerShape(14.dp)
                    )
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "الأحوال الحالية الآن",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    WeatherStatTile(
                        title = "الرياح والهبات",
                        primaryValue = "${String.format(Locale.US, "%.1f", activeWind)} عقدة · $activeWindDirAr",
                        secondaryValue = "الاتجاه $activeWindDirDeg° · هبّة ${String.format(Locale.US, "%.0f", activeGusts)} عقدة",
                        isAlert = isWindHazard || isGustHazard,
                        modifier = Modifier.weight(1f)
                    )
                    WeatherStatTile(
                        title = "الموج والفترة",
                        primaryValue = "${String.format(Locale.US, "%.1f", activeWave)} م · ${String.format(Locale.US, "%.0f", activeWavePeriod)} ث",
                        secondaryValue = "$activeWaveDirAr ($activeWaveDirDeg°)",
                        isAlert = isWaveHazard,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    WeatherStatTile(
                        title = "المطر والحرارة",
                        primaryValue = "$activePrecipProb% · ${String.format(Locale.US, "%.1f", activeTempC)}°م",
                        secondaryValue = "أمطار ${String.format(Locale.US, "%.1f", activeRainMm)} ملم · ضغط ${String.format(Locale.US, "%.0f", activePressure)} hPa",
                        isAlert = activeRainMm >= 2.0 || activePrecipProb >= 70,
                        modifier = Modifier.weight(1f)
                    )
                    WeatherStatTile(
                        title = "مدى الرؤية",
                        primaryValue = activeVisibilityLabel,
                        secondaryValue = if (activeHasFog) "تنبيه ضباب — خفّض السرعة" else "رؤية ملاحية مناسبة",
                        isAlert = activeHasFog,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 5-Day Forecast Interactive Strip + Morning/Evening Breakdown
            if (dailyForecasts.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "توقعات 5 أيام القادمة (اضغط على اليوم للتفاصيل)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        dailyForecasts.forEachIndexed { idx, day ->
                            val isSelected = idx == safeSelectedIdx
                            val badgeColor = safetyRatingBgColor(day.rating)
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) {
                                    badgeColor.copy(alpha = 0.14f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                modifier = Modifier
                                    .width(126.dp)
                                    .border(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) badgeColor else MaterialTheme.colorScheme.outlineVariant,
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .clickable { selectedDayIdx = idx }
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = day.dayTitleAr,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1
                                    )
                                    if (day.dateShortLabel.isNotBlank()) {
                                        Text(
                                            text = day.dateShortLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Surface(
                                        color = badgeColor,
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = day.rating.labelAr,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    Text(
                                        text = "💨 ${String.format(Locale.US, "%.0f", day.maxWindKnots)}ع · 🌊 ${String.format(Locale.US, "%.1f", day.maxWaveMeters)}م",
                                        fontFamily = FontFamily.Monospace,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    if (selectedDay != null) {
                        val ratingColor = safetyRatingBgColor(selectedDay.rating)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    color = ratingColor.copy(alpha = 0.07f),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .border(
                                    width = 1.dp,
                                    color = ratingColor.copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${selectedDay.dayTitleAr} ${selectedDay.dateShortLabel}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = selectedDay.ratingSummaryAr,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Surface(
                                    color = ratingColor,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = selectedDay.rating.labelAr,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                WeatherStatTile(
                                    title = "الرياح والهبات",
                                    primaryValue = "${String.format(Locale.US, "%.0f", selectedDay.maxWindKnots)} عقدة · ${selectedDay.windDirectionLabel}",
                                    secondaryValue = "متوسط ${String.format(Locale.US, "%.0f", selectedDay.avgWindKnots)}ع · هبّة ${String.format(Locale.US, "%.0f", selectedDay.maxGustKnots)}ع",
                                    isAlert = selectedDay.maxWindKnots > 18.0 || selectedDay.maxGustKnots > 22.0,
                                    modifier = Modifier.weight(1f)
                                )
                                WeatherStatTile(
                                    title = "الموج والفترة الزمنية",
                                    primaryValue = "${String.format(Locale.US, "%.1f", selectedDay.maxWaveMeters)} م · ${String.format(Locale.US, "%.0f", selectedDay.avgWavePeriodSeconds)} ث",
                                    secondaryValue = "متوسط الفترة الموجية ${String.format(Locale.US, "%.1f", selectedDay.avgWavePeriodSeconds)} ثانية",
                                    isAlert = selectedDay.maxWaveMeters > 1.5,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                WeatherStatTile(
                                    title = "الأمطار والعواصف",
                                    primaryValue = if (selectedDay.hasThunderstorm) {
                                        "⛈️ عواصف (${selectedDay.maxPrecipProbability}%)"
                                    } else {
                                        "مطر ${selectedDay.maxPrecipProbability}% (${String.format(Locale.US, "%.1f", selectedDay.totalRainMm)} ملم)"
                                    },
                                    secondaryValue = if (selectedDay.hasThunderstorm) {
                                        "تحذير عاصفة رعدية محتملة"
                                    } else {
                                        "الحرارة ${String.format(Locale.US, "%.0f", selectedDay.minTempC)}° – ${String.format(Locale.US, "%.0f", selectedDay.maxTempC)}°م"
                                    },
                                    isAlert = selectedDay.hasThunderstorm || selectedDay.totalRainMm >= 3.0,
                                    modifier = Modifier.weight(1f)
                                )
                                WeatherStatTile(
                                    title = "مدى الرؤية",
                                    primaryValue = selectedDay.visibilityLabelAr,
                                    secondaryValue = "أدنى رؤية ${String.format(Locale.US, "%.1f", selectedDay.minVisibilityKm)} كم",
                                    isAlert = selectedDay.minVisibilityKm < 3.0,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            HorizontalDivider()
                            Text(
                                text = "تفصيل اليوم (صباحاً / مساءً):",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.ExtraBold
                            )

                            PeriodForecastCard(summary = selectedDay.morning)
                            PeriodForecastCard(summary = selectedDay.evening)
                        }
                    }
                }
            }

            // Rain, Storms & Wind Gusts (48h) Section
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        color = if (stormSummary.has24hRedWarning || stormSummary.nearestStormOrRainHour != null || stormSummary.hasPressureDropAlert) {
                            Color(0xFFDC2626).copy(alpha = 0.07f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.42f)
                        },
                        shape = RoundedCornerShape(12.dp)
                    )
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "تنبيهات الأمطار والعواصف (48 ساعة)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (stormSummary.has24hRedWarning) Color(0xFFDC2626) else MaterialTheme.colorScheme.onSurface
                    )
                    val stormBadgeText = when {
                        stormSummary.nearestThunderstormHour != null -> "⛈️ عاصفة رعدية"
                        stormSummary.nearestStrongGustHour != null -> "💨 هبات > 22ع"
                        stormSummary.nearestRainHour != null -> "🌧️ أمطار متوقعة"
                        else -> "☀️ مستقر"
                    }
                    Surface(
                        color = if (stormSummary.nearestStormOrRainHour != null) {
                            Color(0xFFDC2626).copy(alpha = 0.16f)
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        },
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = stormBadgeText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (stormSummary.nearestStormOrRainHour != null) {
                                Color(0xFFDC2626)
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            },
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }

                val nearestEventLine = buildString {
                    val thunder = stormSummary.nearestThunderstormHour
                    val rain = stormSummary.nearestRainHour
                    val gust = stormSummary.nearestStrongGustHour
                    if (thunder != null) {
                        append("⛈️ أقرب عاصفة رعدية: ${thunder.timeLabel} (${thunder.weatherDescriptionAr} · هبّات ${String.format(Locale.US, "%.0f", thunder.windGustsKnots)} عقدة)")
                    }
                    if (rain != null) {
                        if (isNotEmpty()) append("\n")
                        append("🌧️ أقرب مطر: ${rain.timeLabel} (احتمال ${rain.precipitationProbability}% · ${String.format(Locale.US, "%.1f", rain.rainMm)} ملم)")
                    }
                    if (gust != null) {
                        if (isNotEmpty()) append("\n")
                        append("💨 أقرب هبات قوية: ${gust.timeLabel} (${String.format(Locale.US, "%.0f", gust.windGustsKnots)} عقدة)")
                    }
                    if (isEmpty()) {
                        append("لا توجد أمطار أو عواصف رعدية أو هبات رياح قوية (>22 عقدة) متوقعة خلال الـ 48 ساعة القادمة.")
                    }
                }
                Text(
                    text = nearestEventLine,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (stormSummary.nearestStormOrRainHour != null) FontWeight.Bold else FontWeight.Normal,
                    color = if (stormSummary.nearestStormOrRainHour != null) Color(0xFFB91C1C) else MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    WeatherStatTile(
                        title = "هبات الرياح والمطر (48س)",
                        primaryValue = "هبّة ${String.format(Locale.US, "%.0f", stormSummary.maxGust48Knots)} عقدة",
                        secondaryValue = "مطر ${stormSummary.maxPrecipProb48}% · ${String.format(Locale.US, "%.1f", stormSummary.maxRainMm48)} ملم",
                        isAlert = stormSummary.maxGust48Knots > 22.0 || stormSummary.maxRainMm48 >= 3.0,
                        modifier = Modifier.weight(1f)
                    )
                    WeatherStatTile(
                        title = "الضغط الجوي",
                        primaryValue = "${String.format(Locale.US, "%.0f", activePressure)} hPa",
                        secondaryValue = if (stormSummary.hasPressureDropAlert) {
                            "انخفاض ضغط (${stormSummary.pressureDropHpa} hPa) — مؤشر عواصف"
                        } else {
                            "مستقر (أدنى: ${String.format(Locale.US, "%.0f", stormSummary.minPressure48Hpa)} hPa)"
                        },
                        isAlert = stormSummary.hasPressureDropAlert,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun PeriodForecastCard(
    summary: MarineDayPeriodSummary,
    modifier: Modifier = Modifier
) {
    val badgeColor = safetyRatingBgColor(summary.rating)
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = summary.labelAr,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold
                )
                Surface(
                    color = badgeColor,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = summary.rating.labelAr,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "💨 رياح ${String.format(Locale.US, "%.0f", summary.maxWindKnots)} عقدة (${summary.windDirectionLabel} ${summary.windDirectionDeg}°) · هبّة ${String.format(Locale.US, "%.0f", summary.windGustsKnots)}ع",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "🌊 الموج ${String.format(Locale.US, "%.1f", summary.waveHeightMeters)} م · الفترة ${String.format(Locale.US, "%.1f", summary.wavePeriodSeconds)} ث",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "🌡️ ${String.format(Locale.US, "%.0f", summary.temperatureC)}°م",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold
                )
            }

            val stormPrefix = if (summary.hasStorm) "⛈️ عاصفة · " else ""
            Text(
                text = "$stormPrefix🌧️ مطر ${summary.precipitationProbability}% (${String.format(Locale.US, "%.1f", summary.rainMm)} ملم) · ${summary.weatherDescriptionAr} · 👁️ ${summary.visibilityLabelAr}",
                style = MaterialTheme.typography.labelSmall,
                color = if (summary.hasStorm || summary.visibilityKm < 3.0) {
                    Color(0xFFDC2626)
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}

@Composable
fun MoonTideOnlyCard(
    longitudeDeg: Double,
    weatherCache: OfflineMarineWeatherCache,
    modifier: Modifier = Modifier
) {
    val forecastDays = remember(longitudeDeg, weatherCache.updatedAtEpochMs) {
        MoonSolunarEngine.computeForecast(
            daysCount = 7,
            longitudeDeg = longitudeDeg,
            weatherCache = weatherCache
        )
    }
    var selectedDayIdx by remember { mutableIntStateOf(0) }
    val selectedDay = forecastDays.getOrElse(selectedDayIdx) { forecastDays.first() }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "القمر والمد والأوقات الفلكية",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "حساب فلكي أوفلاين بالكامل (بدون إنترنت)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = "ملاءمة الصيد ${selectedDay.fishingScorePercent}%",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Day selector strip (Today + next 6 days)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                forecastDays.forEachIndexed { index, day ->
                    FilterChip(
                        selected = index == selectedDayIdx,
                        onClick = { selectedDayIdx = index },
                        label = {
                            Text(
                                text = "${day.dayShortLabel} ${day.dateLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    )
                }
            }

            // Moon graphic + phase stats
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MoonPhaseDiscCanvas(
                    phaseAngleDeg = selectedDay.phaseAngleDeg,
                    modifier = Modifier.size(68.dp)
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = selectedDay.phaseNameAr,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "الإضاءة: ${selectedDay.illuminationPercent}% · عمر القمر: ${selectedDay.moonAgeDays} يوم",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "التقييم: ${selectedDay.fishingSuitabilityAr}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.tertiary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Spring / Neap Tide + Local Cached Tide
            val tideBg = when (selectedDay.tideStrength) {
                TideStrengthType.SPRING_HIGH -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                TideStrengthType.NEAP_CALM -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                TideStrengthType.TRANSITION -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(tideBg, RoundedCornerShape(12.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = selectedDay.tideStrength.labelAr,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = selectedDay.tideStrength.detailAr,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (selectedDay.dayOffset == 0) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 3.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = weatherCache.nextHighTideLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = weatherCache.nextLowTideLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Solunar Best Fishing Hours
            Text(
                text = "أفضل ساعات الصيد المتوقعة (فترات نشاط الأسماك):",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                selectedDay.majorPeriods.forEach { period ->
                    SolunarPeriodRow(
                        badge = "ذروة رئيسية",
                        timeRange = period.timeRangeLabel,
                        reason = period.reasonAr,
                        isMajor = true
                    )
                }
                selectedDay.minorPeriods.forEach { period ->
                    SolunarPeriodRow(
                        badge = "نشاط ثانوي",
                        timeRange = period.timeRangeLabel,
                        reason = period.reasonAr,
                        isMajor = false
                    )
                }
            }
        }
    }
}

@Composable
fun MoonTideWeatherCard(
    longitudeDeg: Double,
    weatherCache: OfflineMarineWeatherCache,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        MarineWeatherForecastCard(weatherCache = weatherCache)
        MoonTideOnlyCard(longitudeDeg = longitudeDeg, weatherCache = weatherCache)
    }
}

@Composable
private fun WeatherStatTile(
    title: String,
    primaryValue: String,
    secondaryValue: String,
    isAlert: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = if (isAlert) {
            Color(0xFFDC2626).copy(alpha = 0.12f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f)
        }
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = primaryValue,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
                color = if (isAlert) Color(0xFFDC2626) else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = secondaryValue,
                style = MaterialTheme.typography.labelSmall,
                color = if (isAlert) Color(0xFFDC2626) else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2
            )
        }
    }
}

@Composable
private fun SolunarPeriodRow(
    badge: String,
    timeRange: String,
    reason: String,
    isMajor: Boolean
) {
    Surface(
        color = if (isMajor) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.48f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isMajor) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                )
                Text(
                    text = reason,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = timeRange,
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}

@Composable
fun MoonPhaseDiscCanvas(
    phaseAngleDeg: Double,
    modifier: Modifier = Modifier
) {
    val litColor = Color(0xFFFDE047)
    val darkColor = Color(0xFF1E293B)
    val rimColor = MaterialTheme.colorScheme.outline

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val r = size.minDimension / 2f - 2f
            val cx = size.width / 2f
            val cy = size.height / 2f

            drawCircle(
                color = darkColor,
                radius = r,
                center = Offset(cx, cy)
            )

            val rad = Math.toRadians(phaseAngleDeg)
            val cosPhase = cos(rad).toFloat()
            val waxing = phaseAngleDeg < 180.0
            val rect = Rect(cx - r, cy - r, cx + r, cy + r)
            val rx = (r * abs(cosPhase)).coerceAtLeast(0.5f)
            val termRect = Rect(cx - rx, cy - r, cx + rx, cy + r)

            val path = Path()
            if (waxing) {
                path.arcTo(rect, -90f, 180f, false)
                if (cosPhase >= 0f) {
                    path.arcTo(termRect, 90f, -180f, false)
                } else {
                    path.arcTo(termRect, 90f, 180f, false)
                }
            } else {
                path.arcTo(rect, -90f, -180f, false)
                if (cosPhase >= 0f) {
                    path.arcTo(termRect, 90f, 180f, false)
                } else {
                    path.arcTo(termRect, 90f, -180f, false)
                }
            }
            path.close()
            drawPath(path = path, color = litColor)

            drawCircle(
                color = rimColor.copy(alpha = 0.65f),
                radius = r,
                center = Offset(cx, cy),
                style = Stroke(width = 2.5f)
            )
        }
    }
}
