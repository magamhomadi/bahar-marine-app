package com.bahar.navigation.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import com.bahar.navigation.data.MoonSolunarEngine
import com.bahar.navigation.data.OfflineMarineWeatherCache
import com.bahar.navigation.data.TideStrengthType
import kotlin.math.abs
import kotlin.math.cos

@Composable
fun MoonTideWeatherCard(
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
                        text = "القمر والمد والطقس",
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

            // Spring / Neap Tide + Local Cached Tide & Weather Merge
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
                    Text(
                        text = "الطقس المحفوظ: رياح ${"%.1f".format(weatherCache.summaryWindKnots)} عقدة (${weatherCache.summaryWindDirAr}) · موج ${"%.1f".format(weatherCache.summaryWaveMeters)} م",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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

            // Dark moon base
            drawCircle(
                color = darkColor,
                radius = r,
                center = Offset(cx, cy)
            )

            // Draw illuminated portion accurately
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

            // Outer lunar rim
            drawCircle(
                color = rimColor.copy(alpha = 0.65f),
                radius = r,
                center = Offset(cx, cy),
                style = Stroke(width = 2.5f)
            )
        }
    }
}
