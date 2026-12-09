package com.bahar.navigation.maps

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bahar.navigation.location.CoordinateFormat
import com.bahar.navigation.location.CoordinateUtils
import com.bahar.navigation.location.MarineNavigationMath
import com.bahar.navigation.location.OfflineGpsEngine
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import java.util.Locale
import kotlin.math.roundToInt

data class RulerMeasurements(
    val pointCount: Int,
    val totalDistanceMeters: Double,
    val lastLegBearingDeg: Float?,
    val directBearingDeg: Float?
) {
    val totalDistanceNm: Double
        get() = totalDistanceMeters / MarineNavigationMath.METERS_PER_NAUTICAL_MILE

    val totalDistanceKm: Double
        get() = totalDistanceMeters / 1000.0
}

object MapRulerHelper {
    private const val RULER_LINE_SRC = "bahar_ruler_line_src"
    private const val RULER_LINE_LAYER = "bahar_ruler_line_layer"
    private const val RULER_POINTS_SRC = "bahar_ruler_points_src"
    private const val RULER_POINTS_LAYER = "bahar_ruler_points_layer"
    private const val EMPTY_FC = """{"type":"FeatureCollection","features":[]}"""

    fun computeMeasurements(points: List<LatLng>): RulerMeasurements {
        if (points.size < 2) {
            return RulerMeasurements(
                pointCount = points.size,
                totalDistanceMeters = 0.0,
                lastLegBearingDeg = null,
                directBearingDeg = null
            )
        }
        var totalMeters = 0.0
        for (i in 0 until points.size - 1) {
            val a = points[i]
            val b = points[i + 1]
            totalMeters += OfflineGpsEngine.distanceMeters(a.latitude, a.longitude, b.latitude, b.longitude)
        }
        val prev = points[points.size - 2]
        val last = points.last()
        val first = points.first()
        val lastLegBearing = OfflineGpsEngine.bearingDegrees(
            prev.latitude,
            prev.longitude,
            last.latitude,
            last.longitude
        )
        val directBearing = OfflineGpsEngine.bearingDegrees(
            first.latitude,
            first.longitude,
            last.latitude,
            last.longitude
        )
        return RulerMeasurements(
            pointCount = points.size,
            totalDistanceMeters = totalMeters,
            lastLegBearingDeg = lastLegBearing,
            directBearingDeg = directBearing
        )
    }

    fun formatDistanceSummary(meters: Double): String {
        val nm = meters / MarineNavigationMath.METERS_PER_NAUTICAL_MILE
        val nmLabel = String.format(Locale.US, "%.2f NM", nm)
        return if (meters < 1000.0) {
            "${meters.roundToInt()} م ($nmLabel)"
        } else {
            val kmLabel = String.format(Locale.US, "%.2f كم", meters / 1000.0)
            "$nmLabel ($kmLabel)"
        }
    }

    fun ensureLayers(style: Style) {
        if (style.getSource(RULER_LINE_SRC) == null) {
            style.addSource(GeoJsonSource(RULER_LINE_SRC, EMPTY_FC))
            style.addLayer(
                LineLayer(RULER_LINE_LAYER, RULER_LINE_SRC).withProperties(
                    PropertyFactory.lineColor("#F97316"),
                    PropertyFactory.lineWidth(4.0f),
                    PropertyFactory.lineDasharray(arrayOf(2.0f, 1.4f)),
                    PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                    PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
                )
            )
        }
        if (style.getSource(RULER_POINTS_SRC) == null) {
            style.addSource(GeoJsonSource(RULER_POINTS_SRC, EMPTY_FC))
            style.addLayer(
                CircleLayer(RULER_POINTS_LAYER, RULER_POINTS_SRC).withProperties(
                    PropertyFactory.circleColor("#F97316"),
                    PropertyFactory.circleRadius(6.5f),
                    PropertyFactory.circleStrokeColor("#FFFFFF"),
                    PropertyFactory.circleStrokeWidth(2.2f)
                )
            )
        }
    }

    fun updateOverlay(style: Style, points: List<LatLng>) {
        val pointFeatures = JSONArray()
        for (pt in points) {
            pointFeatures.put(
                JSONObject().apply {
                    put("type", "Feature")
                    put("geometry", JSONObject().apply {
                        put("type", "Point")
                        put("coordinates", JSONArray().put(pt.longitude).put(pt.latitude))
                    })
                }
            )
        }
        val ptsFc = JSONObject().apply {
            put("type", "FeatureCollection")
            put("features", pointFeatures)
        }.toString()
        (style.getSource(RULER_POINTS_SRC) as? GeoJsonSource)?.setGeoJson(ptsFc)

        val lineFeatures = JSONArray()
        if (points.size >= 2) {
            val coords = JSONArray()
            for (pt in points) {
                coords.put(JSONArray().put(pt.longitude).put(pt.latitude))
            }
            lineFeatures.put(
                JSONObject().apply {
                    put("type", "Feature")
                    put("geometry", JSONObject().apply {
                        put("type", "LineString")
                        put("coordinates", coords)
                    })
                }
            )
        }
        val lineFc = JSONObject().apply {
            put("type", "FeatureCollection")
            put("features", lineFeatures)
        }.toString()
        (style.getSource(RULER_LINE_SRC) as? GeoJsonSource)?.setGeoJson(lineFc)
    }
}

@Composable
fun MapRulerTopBanner(
    points: List<LatLng>,
    coordinateFormat: CoordinateFormat,
    onUndoLastPoint: () -> Unit,
    onCloseRuler: () -> Unit,
    modifier: Modifier = Modifier
) {
    val measurements = MapRulerHelper.computeMeasurements(points)

    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.96f),
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = RoundedCornerShape(16.dp),
        tonalElevation = 5.dp,
        shadowElevation = 5.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "مسطرة قياس المسافة على الخريطة",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold
                    )
                    when (measurements.pointCount) {
                        0 -> Text(
                            text = "المس نقطتين أو عدة نقاط على الخريطة للقياس",
                            style = MaterialTheme.typography.bodySmall
                        )
                        1 -> {
                            val pt = points.first()
                            Text(
                                text = "نقطة البداية: ${CoordinateUtils.formatPair(pt.latitude, pt.longitude, coordinateFormat)} — المس نقطة ثانية",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        else -> {
                            val distText = MapRulerHelper.formatDistanceSummary(measurements.totalDistanceMeters)
                            val bearingText = measurements.lastLegBearingDeg?.let { "${it.roundToInt()}°" } ?: "—"
                            val extraDirect = if (measurements.pointCount > 2 && measurements.directBearingDeg != null) {
                                " (المباشر: ${measurements.directBearingDeg.roundToInt()}°)"
                            } else {
                                ""
                            }
                            Text(
                                text = "المسافة: $distText · الاتجاه: $bearingText$extraDirect",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (points.isNotEmpty()) {
                    OutlinedButton(
                        onClick = onUndoLastPoint,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 36.dp)
                    ) {
                        Text(
                            text = "تراجع عن نقطة (${points.size})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }

                Button(
                    onClick = onCloseRuler,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 36.dp)
                ) {
                    Text(
                        text = "إغلاق القياس",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
