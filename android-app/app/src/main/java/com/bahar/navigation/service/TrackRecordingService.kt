package com.bahar.navigation.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.bahar.navigation.R
import com.bahar.navigation.data.local.AppDatabase
import com.bahar.navigation.data.local.TrackEntity
import com.bahar.navigation.data.local.TrackPointEntity
import com.bahar.navigation.location.OfflineGpsEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

class TrackRecordingService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeTrackId: Long = -1L
    private var lastLat: Double? = null
    private var lastLon: Double? = null
    private var totalDistanceMeters: Double = 0.0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopRecordingAndSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val title = intent.getStringExtra(EXTRA_TRACK_TITLE) ?: "رحلة صيد"
                startForeground(NOTIFICATION_ID, buildNotification())
                startRecording(title)
            }
        }
        return START_STICKY
    }

    private fun startRecording(title: String) {
        val db = AppDatabase.getInstance(applicationContext)
        val gpsEngine = OfflineGpsEngine(applicationContext)

        serviceScope.launch {
            val trackId = db.trackDao().insertTrack(TrackEntity(title = title))
            activeTrackId = trackId

            // Low-battery profile: update every 8s or 15 meters movement
            gpsEngine.observeMarineLocation(intervalMs = 8000L, minDistanceM = 15f)
                .catch { /* Keep service alive on transient GPS gaps */ }
                .collect { fix ->
                    if (fix.accuracyMeters > 45f) return@collect
                    val prevLat = lastLat
                    val prevLon = lastLon
                    if (prevLat != null && prevLon != null) {
                        totalDistanceMeters += OfflineGpsEngine.distanceMeters(
                            prevLat, prevLon, fix.latitude, fix.longitude
                        )
                    }
                    lastLat = fix.latitude
                    lastLon = fix.longitude

                    db.trackDao().insertPoint(
                        TrackPointEntity(
                            trackId = trackId,
                            latitude = fix.latitude,
                            longitude = fix.longitude,
                            speedKnots = fix.speedKnots,
                            bearingDeg = fix.bearingDeg,
                            accuracyMeters = fix.accuracyMeters,
                            timestampMs = fix.timestampMs
                        )
                    )
                }
        }
    }

    private fun stopRecordingAndSelf() {
        val trackId = activeTrackId
        val dist = totalDistanceMeters
        serviceScope.launch {
            if (trackId > 0) {
                AppDatabase.getInstance(applicationContext)
                    .trackDao()
                    .finishTrack(trackId, System.currentTimeMillis(), dist)
            }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun buildNotification(): Notification {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.track_service_channel),
                NotificationManager.IMPORTANCE_LOW
            )
            manager.createNotificationChannel(channel)
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentTitle(getString(R.string.track_notification_title))
            .setContentText(getString(R.string.track_notification_body))
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "bahar_track_channel"
        const val NOTIFICATION_ID = 4001
        const val ACTION_START = "com.bahar.navigation.ACTION_START_TRACK"
        const val ACTION_STOP = "com.bahar.navigation.ACTION_STOP_TRACK"
        const val EXTRA_TRACK_TITLE = "extra_track_title"
    }
}
