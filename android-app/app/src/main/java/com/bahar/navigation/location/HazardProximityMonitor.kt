package com.bahar.navigation.location

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.bahar.navigation.data.local.MarineZoneEntity
import com.bahar.navigation.data.local.MarineZoneType
import com.bahar.navigation.data.local.WaypointCategory
import com.bahar.navigation.data.local.WaypointEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class HazardProximityAlert(
    val hazardId: String,
    val hazardName: String,
    val distanceMeters: Double,
    val description: String
)

class HazardProximityMonitor(context: Context) {

    private val appContext = context.applicationContext
    private var lastAlertId: String? = null
    private var lastAlertEpochMs: Long = 0L

    suspend fun evaluateNearestDanger(
        fix: MarineLocationFix?,
        zones: List<MarineZoneEntity>,
        waypoints: List<WaypointEntity>,
        thresholdMeters: Double = DEFAULT_ALERT_DISTANCE_METERS
    ): HazardProximityAlert? = withContext(Dispatchers.Default) {
        if (fix == null) return@withContext null

        var closest: HazardProximityAlert? = null

        for (zone in zones) {
            if (zone.type != MarineZoneType.DANGER_REEF && zone.type != MarineZoneType.SHALLOW_SHOAL) continue
            val centerDist = OfflineGpsEngine.distanceMeters(
                fix.latitude,
                fix.longitude,
                zone.latitude,
                zone.longitude
            )
            // Edge distance accounts for reef radius so alert triggers before entering outer boundary
            val edgeDist = (centerDist - zone.radiusMeters * 0.5).coerceAtLeast(0.0)
            if (edgeDist <= thresholdMeters || centerDist <= thresholdMeters) {
                val effectiveDist = minOf(centerDist, edgeDist)
                if (closest == null || effectiveDist < closest.distanceMeters) {
                    val fallbackDesc = if (zone.type == MarineZoneType.SHALLOW_SHOAL) {
                        "عارية / منطقة ضحلة — احذر انخفاض العمق"
                    } else {
                        "منطقة شعاب وخطر ملاحية"
                    }
                    closest = HazardProximityAlert(
                        hazardId = "zone_${zone.id}",
                        hazardName = zone.name,
                        distanceMeters = effectiveDist,
                        description = zone.description.ifBlank { fallbackDesc }
                    )
                }
            }
        }

        for (wp in waypoints) {
            if (wp.category != WaypointCategory.HAZARD_REEF && wp.category != WaypointCategory.SHALLOW_SHOAL) continue
            val dist = OfflineGpsEngine.distanceMeters(
                fix.latitude,
                fix.longitude,
                wp.latitude,
                wp.longitude
            )
            if (dist <= thresholdMeters) {
                if (closest == null || dist < closest.distanceMeters) {
                    val fallbackDesc = if (wp.category == WaypointCategory.SHALLOW_SHOAL) {
                        "عارية / منطقة ضحلة محفوظة على الخريطة"
                    } else {
                        "نقطة خطر محفوظة على الخريطة"
                    }
                    closest = HazardProximityAlert(
                        hazardId = "wp_${wp.id}",
                        hazardName = wp.name,
                        distanceMeters = dist,
                        description = wp.notes.ifBlank { fallbackDesc }
                    )
                }
            }
        }

        closest
    }

    fun triggerAudioAndVibrationIfNeeded(alert: HazardProximityAlert) {
        val now = System.currentTimeMillis()
        if (alert.hazardId == lastAlertId && (now - lastAlertEpochMs) < ALERT_COOLDOWN_MS) {
            return
        }
        lastAlertId = alert.hazardId
        lastAlertEpochMs = now

        runCatching {
            val toneGen = ToneGenerator(AudioManager.STREAM_ALARM, 90)
            toneGen.startTone(ToneGenerator.TONE_CDMA_EMERGENCY_RINGBACK, 900)
        }

        runCatching {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val mgr = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                mgr?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator?.hasVibrator() == true) {
                val pattern = longArrayOf(0, 320, 140, 380, 140, 420)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(pattern, -1)
                }
            }
        }
    }

    companion object {
        const val DEFAULT_ALERT_DISTANCE_METERS = 200.0
        private const val ALERT_COOLDOWN_MS = 20_000L
    }
}
