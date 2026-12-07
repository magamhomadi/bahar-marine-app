package com.bahar.navigation.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bahar.navigation.data.local.WaypointEntity
import com.bahar.navigation.location.MarineLocationFix
import com.bahar.navigation.location.OfflineGpsEngine

@Composable
fun CompassNavigationScreen(
    currentFix: MarineLocationFix?,
    targetWaypoint: WaypointEntity?
) {
    val bearingToTarget = if (currentFix != null && targetWaypoint != null) {
        OfflineGpsEngine.bearingDegrees(
            currentFix.latitude,
            currentFix.longitude,
            targetWaypoint.latitude,
            targetWaypoint.longitude
        )
    } else {
        currentFix?.bearingDeg ?: 0f
    }

    val relativeArrowAngle = if (currentFix != null && targetWaypoint != null) {
        (bearingToTarget - currentFix.bearingDeg + 360f) % 360f
    } else {
        bearingToTarget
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

    val primaryColor = MaterialTheme.colorScheme.primary
    val accentColor = MaterialTheme.colorScheme.secondary

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = targetWaypoint?.let { "التوجيه إلى: ${it.name}" } ?: "البوصلة البحرية الحية",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = targetWaypoint?.category?.labelAr ?: "اختر نقطة من القائمة أو الخريطة للتوجيه المباشر",
                style = MaterialTheme.typography.bodyMedium
            )
        }

        // High-contrast rotating directional arrow
        Canvas(modifier = Modifier.size(240.dp)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            drawCircle(
                color = primaryColor.copy(alpha = 0.25f),
                radius = size.minDimension / 2f
            )
            rotate(degrees = relativeArrowAngle, pivot = center) {
                val arrow = Path().apply {
                    moveTo(center.x, center.y - 92f)
                    lineTo(center.x + 42f, center.y + 62f)
                    lineTo(center.x, center.y + 28f)
                    lineTo(center.x - 42f, center.y + 62f)
                    close()
                }
                drawPath(path = arrow, color = accentColor)
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("المسافة المتبقية", style = MaterialTheme.typography.labelMedium)
                    Text(
                        text = if (targetWaypoint != null) "${"%.2f".format(distanceNm)} ميل بحري" else "—",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge
                    )
                    if (targetWaypoint != null) {
                        Text(
                            text = "(${distanceMeters.toInt()} متر)",
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text("السرعة والاتجاه", style = MaterialTheme.typography.labelMedium)
                    Text(
                        text = currentFix?.let { "${"%.1f".format(it.speedKnots)} عقدة" } ?: "0.0 عقدة",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "${bearingToTarget.toInt()}°",
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}
