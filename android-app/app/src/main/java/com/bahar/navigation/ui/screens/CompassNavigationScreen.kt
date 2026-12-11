package com.bahar.navigation.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.bahar.navigation.data.local.WaypointEntity
import com.bahar.navigation.location.CompassReading
import com.bahar.navigation.location.CoordinateFormat
import com.bahar.navigation.location.CoordinateUtils
import com.bahar.navigation.location.MarineCompassEngine
import com.bahar.navigation.location.MarineLocationFix
import com.bahar.navigation.location.OfflineGpsEngine
import com.bahar.navigation.location.TripComputerState
import com.bahar.navigation.ui.components.TripComputerCard
import kotlin.math.roundToInt

@Composable
fun CompassNavigationScreen(
    currentFix: MarineLocationFix?,
    compassReading: CompassReading,
    targetWaypoint: WaypointEntity?,
    homePortWaypoint: WaypointEntity?,
    tripState: TripComputerState = TripComputerState(),
    coordinateFormat: CoordinateFormat = CoordinateFormat.DECIMAL_DEGREES,
    isPowerSaveNightMode: Boolean = false,
    onTogglePowerSaveNightMode: (Boolean) -> Unit = {},
    onResetTrip: () -> Unit = {},
    onNavigateToPort: () -> Unit,
    onSwitchToMap: () -> Unit,
    needsBatteryOptimizationExemption: Boolean = false,
    onRequestBatteryOptimizationExemption: () -> Unit = {}
) {
    val haptic = LocalHapticFeedback.current
    val boatHeadingDeg = MarineCompassEngine.resolveBoatHeadingDeg(
        compassAzimuthDeg = compassReading.azimuthDeg,
        gpsBearingDeg = currentFix?.bearingDeg,
        speedKnots = currentFix?.speedKnots ?: 0.0,
        hasCompassHardware = compassReading.hasCompassHardware
    )

    val bearingToTarget = if (currentFix != null && targetWaypoint != null) {
        OfflineGpsEngine.bearingDegrees(
            currentFix.latitude,
            currentFix.longitude,
            targetWaypoint.latitude,
            targetWaypoint.longitude
        )
    } else {
        boatHeadingDeg
    }

    val relativeArrowAngle = if (targetWaypoint != null) {
        ((bearingToTarget - boatHeadingDeg) + 360f) % 360f
    } else {
        (360f - boatHeadingDeg) % 360f
    }

    val distanceMeters = if (currentFix != null && targetWaypoint != null) {
        OfflineGpsEngine.distanceMeters(
            currentFix.latitude,
            currentFix.longitude,
            targetWaypoint.latitude,
            targetWaypoint.longitude
        )
    } else {
        0.0
    }
    val distanceNm = distanceMeters / 1852.0
    val distanceDisplay = when {
        targetWaypoint == null -> "—"
        currentFix == null -> "بانتظار GPS"
        distanceMeters < 1000.0 -> "${distanceMeters.roundToInt()} متر"
        else -> "${"%.2f".format(distanceNm)} ميل بحري"
    }

    val etaDisplay = run {
        val speedKnots = currentFix?.speedKnots ?: 0.0
        when {
            targetWaypoint == null -> "—"
            currentFix == null -> "—"
            speedKnots < 0.5 -> "متوقف"
            else -> {
                val hours = distanceNm / speedKnots
                val totalMinutes = (hours * 60.0).roundToInt().coerceAtLeast(1)
                if (totalMinutes >= 60) {
                    val h = totalMinutes / 60
                    val m = totalMinutes % 60
                    "${h}س ${m}د"
                } else {
                    "$totalMinutes دقيقة"
                }
            }
        }
    }

    if (isPowerSaveNightMode) {
        val nightRed = Color(0xFFEF4444)
        val nightAmber = Color(0xFFF59E0B)
        val nightGreen = Color(0xFF22C55E)
        val dimText = Color(0xFF9CA3AF)
        val arrowColor = if (targetWaypoint != null) nightGreen else nightAmber

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "البوصلة الليلية الموفّرة للطاقة (AMOLED)",
                    style = MaterialTheme.typography.labelMedium,
                    color = nightAmber,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = targetWaypoint?.name ?: "إبحار حر (بدون هدف محدد)",
                    style = MaterialTheme.typography.titleLarge,
                    color = Color(0xFFE5E7EB),
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "تم إيقاف معالج الخريطة الرسومي لتوفير البطارية",
                    style = MaterialTheme.typography.labelSmall,
                    color = dimText,
                    textAlign = TextAlign.Center
                )
            }

            Box(
                modifier = Modifier.size(270.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("ش", color = nightRed, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.TopCenter))
                Text("ج", color = dimText, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.BottomCenter))
                Text("ق", color = dimText, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.CenterStart))
                Text("غ", color = dimText, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.CenterEnd))

                Canvas(modifier = Modifier.size(226.dp)) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val radius = size.minDimension / 2f

                    drawCircle(
                        color = Color(0xFF450A0A),
                        radius = radius,
                        style = Stroke(width = 4f)
                    )

                    rotate(degrees = -boatHeadingDeg, pivot = center) {
                        drawLine(
                            color = nightRed,
                            start = Offset(center.x, center.y - radius + 4f),
                            end = Offset(center.x, center.y - radius + 24f),
                            strokeWidth = 7f
                        )
                    }

                    rotate(degrees = relativeArrowAngle, pivot = center) {
                        val arrow = Path().apply {
                            moveTo(center.x, center.y - 88f)
                            lineTo(center.x + 40f, center.y + 58f)
                            lineTo(center.x, center.y + 24f)
                            lineTo(center.x - 40f, center.y + 58f)
                            close()
                        }
                        drawPath(path = arrow, color = arrowColor)
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (targetWaypoint != null) {
                    Text(
                        text = "$distanceDisplay · $etaDisplay",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold,
                        style = MaterialTheme.typography.headlineSmall,
                        color = arrowColor,
                        textAlign = TextAlign.Center
                    )
                }
                Text(
                    text = "اتجاه القارب ${boatHeadingDeg.roundToInt()}° · الهدف ${bearingToTarget.roundToInt()}° · ${"%.1f".format(currentFix?.speedKnots ?: 0.0)} عقدة",
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodyMedium,
                    color = dimText,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onTogglePowerSaveNightMode(false)
                        },
                        border = BorderStroke(1.dp, Color(0xFF7F1D1D)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = nightAmber
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 46.dp)
                    ) {
                        Text("الوضع القياسي", fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onTogglePowerSaveNightMode(false)
                            onSwitchToMap()
                        },
                        border = BorderStroke(1.dp, Color(0xFF374151)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = Color(0xFFD1D5DB)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 46.dp)
                    ) {
                        Text("عرض الخريطة", fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
        }
        return
    }

    val isUsingGpsCourse = (currentFix?.speedKnots ?: 0.0) * 1.852 > MarineCompassEngine.GPS_BLEND_MIN_SPEED_KMH
    val primaryColor = MaterialTheme.colorScheme.primary
    val accentColor = MaterialTheme.colorScheme.secondary
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .animateContentSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = targetWaypoint?.let { "التوجيه إلى: ${it.name}" } ?: "البوصلة الملاحية البحرية",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = buildString {
                    append(targetWaypoint?.category?.labelAr ?: "وضع البوصلة الموفّر للبطارية")
                    append(" · ")
                    append(if (isUsingGpsCourse) "مدمج مع مسار GPS" else "حساس البوصلة المغناطيسية")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            OutlinedButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onTogglePowerSaveNightMode(true)
                },
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = Color(0xFF111827),
                    contentColor = Color(0xFFFBBF24)
                ),
                border = BorderStroke(1.dp, Color(0xFF92400E)),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "تفعيل البوصلة الليلية الموفّرة للطاقة (AMOLED)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }

            if (targetWaypoint != null && needsBatteryOptimizationExemption) {
                OutlinedButton(
                    onClick = onRequestBatteryOptimizationExemption,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.7f)),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "استثناء البطارية لاستمرار التتبع عند إطفاء الشاشة",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (compassReading.needsCalibration) {
                Text(
                    text = if (compassReading.hasCompassHardware) {
                        "تنبيه معايرة: حرّك الهاتف على شكل رقم 8 بعيداً عن المعادن"
                    } else {
                        "لا يتوفر حساس بوصلة مغناطيسية — التوجيه يعتمد على GPS أثناء الحركة"
                    },
                    color = MaterialTheme.colorScheme.onError,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.error, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        Box(
            modifier = Modifier.size(250.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("ش", fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.TopCenter))
            Text("ج", fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.BottomCenter))
            Text("ق", fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.CenterStart))
            Text("غ", fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.CenterEnd))

            Canvas(modifier = Modifier.size(206.dp)) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val radius = size.minDimension / 2f

                drawCircle(
                    color = primaryColor.copy(alpha = 0.14f),
                    radius = radius
                )
                drawCircle(
                    color = onSurfaceColor.copy(alpha = 0.35f),
                    radius = radius,
                    style = Stroke(width = 5f)
                )

                rotate(degrees = -boatHeadingDeg, pivot = center) {
                    drawLine(
                        color = Color(0xFFEF4444),
                        start = Offset(center.x, center.y - radius + 4f),
                        end = Offset(center.x, center.y - radius + 24f),
                        strokeWidth = 8f
                    )
                }

                rotate(degrees = relativeArrowAngle, pivot = center) {
                    val arrow = Path().apply {
                        moveTo(center.x, center.y - 80f)
                        lineTo(center.x + 36f, center.y + 52f)
                        lineTo(center.x, center.y + 22f)
                        lineTo(center.x - 36f, center.y + 52f)
                        close()
                    }
                    drawPath(path = arrow, color = accentColor)
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("المسافة المتبقية", style = MaterialTheme.typography.labelMedium)
                        Text(
                            text = distanceDisplay,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text("الوقت التقديري (ETA)", style = MaterialTheme.typography.labelMedium)
                        Text(
                            text = etaDisplay,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleLarge
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "اتجاه القارب: ${boatHeadingDeg.roundToInt()}°",
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "الهدف: ${bearingToTarget.roundToInt()}° · ${"%.1f".format(currentFix?.speedKnots ?: 0.0)} عقدة",
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                val displayedCoords = when {
                    targetWaypoint != null -> CoordinateUtils.formatPair(
                        targetWaypoint.latitude,
                        targetWaypoint.longitude,
                        coordinateFormat
                    )
                    currentFix != null && (currentFix.latitude != 0.0 || currentFix.longitude != 0.0) -> CoordinateUtils.formatPair(
                        currentFix.latitude,
                        currentFix.longitude,
                        coordinateFormat
                    )
                    else -> null
                }
                if (displayedCoords != null) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = displayedCoords,
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        TripComputerCard(
            tripState = tripState,
            onResetTrip = onResetTrip
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onNavigateToPort()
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
                    text = if (homePortWaypoint != null) "العودة للميناء" else "تحديد الميناء الآن",
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    textAlign = TextAlign.Center
                )
            }

            OutlinedButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSwitchToMap()
                },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
            ) {
                Text(
                    text = "عرض الخريطة",
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
