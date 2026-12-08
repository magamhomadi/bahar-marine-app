package com.bahar.navigation.location

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.bahar.navigation.MainActivity
import kotlin.math.roundToInt

enum class RouteAlertSeverity {
    ARRIVAL,
    OFF_COURSE,
    HAZARD_REEF
}

data class NavigationBannerAlert(
    val alertKey: String,
    val severity: RouteAlertSeverity,
    val title: String,
    val message: String
)

class NavigationSafetyAlertManager(context: Context) {

    private val appContext = context.applicationContext
    private val notificationManager =
        appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private var lastArrivedLegKey: String? = null
    private var lastOffCourseEpochMs: Long = 0L
    private var lastHazardNotifId: String? = null
    private var lastHazardNotifEpochMs: Long = 0L

    init {
        ensureSafetyChannel()
    }

    fun evaluateAndNotify(
        metrics: NavigationMetrics?,
        hazardAlert: HazardProximityAlert?
    ): NavigationBannerAlert? {
        val now = System.currentTimeMillis()
        var bannerAlert: NavigationBannerAlert? = null

        if (metrics != null) {
            val legKey = "${metrics.targetWaypoint.id}:${metrics.legIndex}:${metrics.targetName}"
            if (metrics.isArrived) {
                if (lastArrivedLegKey != legKey) {
                    lastArrivedLegKey = legKey
                    val title = "تم الوصول إلى الهدف"
                    val msg = "وصلت إلى \"${metrics.targetName}\" (المسافة ${metrics.distanceMeters.roundToInt()} م)"
                    playAlertSoundAndVibrate(
                        toneType = ToneGenerator.TONE_PROP_ACK,
                        durationMs = 700,
                        pattern = longArrayOf(0, 220, 120, 260)
                    )
                    postSafetyNotification(
                        notificationId = NOTIF_ID_ARRIVAL,
                        title = title,
                        body = msg
                    )
                }
                bannerAlert = NavigationBannerAlert(
                    alertKey = "arrived_$legKey",
                    severity = RouteAlertSeverity.ARRIVAL,
                    title = "وصلت إلى ${metrics.targetName} ✓",
                    message = "المسافة الحالية ${metrics.distanceMeters.roundToInt()} متر"
                )
            } else if (metrics.isOffCourse) {
                if (now - lastOffCourseEpochMs >= OFF_COURSE_COOLDOWN_MS) {
                    lastOffCourseEpochMs = now
                    val devM = metrics.crossTrackDeviationMeters.roundToInt()
                    val title = "تنبيه: انحراف عن المسار المرسوم"
                    val msg = "ابتعدت عن مسار \"${metrics.targetName}\" بمقدار $devM متر (اتجه ${metrics.bearingDeg.roundToInt()}°)"
                    playAlertSoundAndVibrate(
                        toneType = ToneGenerator.TONE_SUP_ERROR,
                        durationMs = 850,
                        pattern = longArrayOf(0, 280, 130, 280, 130, 280)
                    )
                    postSafetyNotification(
                        notificationId = NOTIF_ID_OFF_COURSE,
                        title = title,
                        body = msg
                    )
                }
                bannerAlert = NavigationBannerAlert(
                    alertKey = "offcourse_$legKey",
                    severity = RouteAlertSeverity.OFF_COURSE,
                    title = "تنبيه انحراف عن المسار (${metrics.crossTrackDeviationMeters.roundToInt()} م)",
                    message = "عدّل الدفة نحو ${metrics.bearingDeg.roundToInt()}° للعودة إلى مسار ${metrics.targetName}"
                )
            }
        } else {
            lastArrivedLegKey = null
        }

        if (hazardAlert != null) {
            val sameHazard = hazardAlert.hazardId == lastHazardNotifId
            if (!sameHazard || now - lastHazardNotifEpochMs >= HAZARD_NOTIF_COOLDOWN_MS) {
                lastHazardNotifId = hazardAlert.hazardId
                lastHazardNotifEpochMs = now
                postSafetyNotification(
                    notificationId = NOTIF_ID_HAZARD,
                    title = "تحذير ملاحي: شعاب ومنطقة خطرة!",
                    body = "${hazardAlert.hazardName} على بُعد ${hazardAlert.distanceMeters.roundToInt()} متر"
                )
            }
        }

        return bannerAlert
    }

    fun resetArrivalForNewRoute() {
        lastArrivedLegKey = null
        lastOffCourseEpochMs = 0L
    }

    private fun playAlertSoundAndVibrate(
        toneType: Int,
        durationMs: Int,
        pattern: LongArray
    ) {
        runCatching {
            val toneGen = ToneGenerator(AudioManager.STREAM_ALARM, 85)
            toneGen.startTone(toneType, durationMs)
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
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(pattern, -1)
                }
            }
        }
    }

    private fun ensureSafetyChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                SAFETY_CHANNEL_ID,
                "تنبيهات السلامة والملاحة البحرية",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "تنبيهات الوصول للهدف، الانحراف عن المسار، والاقتراب من الشعاب"
                enableVibration(true)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun postSafetyNotification(notificationId: Int, title: String, body: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val tapIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            notificationId,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(appContext, SAFETY_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            notificationManager.notify(notificationId, notification)
        }
    }

    companion object {
        private const val SAFETY_CHANNEL_ID = "bahar_safety_alerts_channel"
        private const val NOTIF_ID_ARRIVAL = 4101
        private const val NOTIF_ID_OFF_COURSE = 4102
        private const val NOTIF_ID_HAZARD = 4103
        private const val OFF_COURSE_COOLDOWN_MS = 30_000L
        private const val HAZARD_NOTIF_COOLDOWN_MS = 25_000L
    }
}
