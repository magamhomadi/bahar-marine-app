package com.bahar.navigation.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.bahar.navigation.MainActivity
import com.bahar.navigation.R
import com.bahar.navigation.data.local.AppDatabase
import com.bahar.navigation.data.local.TrackEntity
import com.bahar.navigation.data.local.TrackPointEntity
import com.bahar.navigation.location.ActiveNavigationHolder
import com.bahar.navigation.location.BreadcrumbTrackManager
import com.bahar.navigation.location.MarineLocationFix
import com.bahar.navigation.location.NavigationMetrics
import com.bahar.navigation.location.OfflineGpsEngine
import com.bahar.navigation.location.SignalMonitorEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

class TrackRecordingService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeTrackId: Long = -1L
    private var lastLat: Double? = null
    private var lastLon: Double? = null
    private var lastSavedPointLat: Double? = null
    private var lastSavedPointLon: Double? = null
    private var totalDistanceMeters: Double = 0.0
    private var latestFix: MarineLocationFix? = null
    private var recordingJob: Job? = null
    private var batchFlushJob: Job? = null
    private var metricsObserverJob: Job? = null

    private val batchMutex = Mutex()
    private val pendingPointsBatch = mutableListOf<TrackPointEntity>()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopRecordingAndSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val title = intent.getStringExtra(EXTRA_TRACK_TITLE) ?: "رحلة صيد"
                startForeground(
                    NOTIFICATION_ID,
                    buildNotification(
                        speedKnots = ActiveNavigationHolder.latestFix.value?.speedKnots ?: 0.0,
                        metrics = ActiveNavigationHolder.liveMetrics.value
                    )
                )
                startRecording(title)
                observeNavigationUpdates()
            }
        }
        return START_STICKY
    }

    private fun observeNavigationUpdates() {
        metricsObserverJob?.cancel()
        metricsObserverJob = serviceScope.launch {
            ActiveNavigationHolder.liveMetrics.collect { metrics ->
                refreshNotification(
                    speedKnots = latestFix?.speedKnots ?: ActiveNavigationHolder.latestFix.value?.speedKnots ?: 0.0,
                    metrics = metrics
                )
            }
        }
    }

    private fun startRecording(title: String) {
        val db = AppDatabase.getInstance(applicationContext)
        val gpsEngine = OfflineGpsEngine(applicationContext)
        val signalMonitor = SignalMonitorEngine(applicationContext)

        recordingJob?.cancel()
        batchFlushJob?.cancel()
        lastLat = null
        lastLon = null
        lastSavedPointLat = null
        lastSavedPointLon = null
        totalDistanceMeters = 0.0

        batchFlushJob = serviceScope.launch {
            while (isActive) {
                delay(BATCH_FLUSH_INTERVAL_MS)
                flushPendingBatch(db)
            }
        }

        recordingJob = serviceScope.launch {
            val trackId = db.trackDao().insertTrack(TrackEntity(title = title))
            activeTrackId = trackId

            // Background battery-saving profile: GPS every 15s or 15m
            gpsEngine.observeMarineLocation(
                intervalMs = BACKGROUND_GPS_INTERVAL_MS,
                minDistanceM = BACKGROUND_GPS_MIN_DISTANCE_M
            )
                .catch { /* Keep service alive on transient GPS gaps */ }
                .collect { fix ->
                    latestFix = fix
                    ActiveNavigationHolder.updateLiveLocation(fix)
                    refreshNotification(
                        speedKnots = fix.speedKnots,
                        metrics = ActiveNavigationHolder.liveMetrics.value
                    )

                    if (fix.accuracyMeters > 45f) return@collect

                    // Record into 5-day (120h) Magellan breadcrumb trail
                    runCatching {
                        BreadcrumbTrackManager.recordFixIfDue(db, fix)
                    }

                    // Lightweight automatic cellular signal sampling (every 60s or 250m)
                    runCatching {
                        signalMonitor.sampleAndPersistIfDue(
                            lat = fix.latitude,
                            lon = fix.longitude,
                            db = db,
                            nowMs = fix.timestampMs.takeIf { it > 0L } ?: System.currentTimeMillis()
                        )
                    }

                    val prevLat = lastLat
                    val prevLon = lastLon
                    if (prevLat != null && prevLon != null) {
                        totalDistanceMeters += OfflineGpsEngine.distanceMeters(
                            prevLat, prevLon, fix.latitude, fix.longitude
                        )
                    }
                    lastLat = fix.latitude
                    lastLon = fix.longitude

                    // Record track point into memory batch every 10 meters, flush to Room every 60 seconds
                    val savedLat = lastSavedPointLat
                    val savedLon = lastSavedPointLon
                    val movedSinceSaved = if (savedLat != null && savedLon != null) {
                        OfflineGpsEngine.distanceMeters(savedLat, savedLon, fix.latitude, fix.longitude)
                    } else {
                        TRACK_POINT_MIN_DISTANCE_METERS
                    }

                    if (movedSinceSaved >= TRACK_POINT_MIN_DISTANCE_METERS) {
                        lastSavedPointLat = fix.latitude
                        lastSavedPointLon = fix.longitude
                        val point = TrackPointEntity(
                            trackId = trackId,
                            latitude = fix.latitude,
                            longitude = fix.longitude,
                            speedKnots = fix.speedKnots,
                            bearingDeg = fix.bearingDeg,
                            accuracyMeters = fix.accuracyMeters,
                            timestampMs = fix.timestampMs
                        )
                        var shouldFlushNow = false
                        batchMutex.withLock {
                            pendingPointsBatch.add(point)
                            if (pendingPointsBatch.size >= MAX_IN_MEMORY_BATCH_SIZE) {
                                shouldFlushNow = true
                            }
                        }
                        if (shouldFlushNow) {
                            flushPendingBatch(db)
                        }
                    }
                }
        }
    }

    private suspend fun flushPendingBatch(db: AppDatabase) {
        val toWrite: List<TrackPointEntity> = batchMutex.withLock {
            if (pendingPointsBatch.isEmpty()) {
                emptyList()
            } else {
                val copy = pendingPointsBatch.toList()
                pendingPointsBatch.clear()
                copy
            }
        }
        if (toWrite.isNotEmpty()) {
            runCatching {
                withContext(NonCancellable) {
                    db.trackDao().insertPoints(toWrite)
                }
            }.onFailure {
                // Re-queue if write failed transiently
                batchMutex.withLock {
                    pendingPointsBatch.addAll(0, toWrite)
                }
            }
        }
    }

    private fun refreshNotification(speedKnots: Double, metrics: NavigationMetrics?) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, buildNotification(speedKnots, metrics))
    }

    private fun stopRecordingAndSelf() {
        val trackId = activeTrackId
        val dist = totalDistanceMeters
        recordingJob?.cancel()
        batchFlushJob?.cancel()
        metricsObserverJob?.cancel()
        serviceScope.launch {
            val db = AppDatabase.getInstance(applicationContext)
            flushPendingBatch(db)
            if (trackId > 0) {
                db.trackDao().finishTrack(trackId, System.currentTimeMillis(), dist)
            }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun buildNotification(speedKnots: Double, metrics: NavigationMetrics?): Notification {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.track_service_channel),
                NotificationManager.IMPORTANCE_LOW
            )
            manager.createNotificationChannel(channel)
        }

        val speedText = "${"%.1f".format(speedKnots)} عقدة"
        val titleText: String
        val bodyText: String
        if (metrics != null) {
            val distText = if (metrics.distanceMeters < 1000.0) {
                "${metrics.distanceMeters.roundToInt()} م"
            } else {
                "${"%.2f".format(metrics.distanceNm)} NM"
            }
            titleText = "ملاحة بحّار: ${metrics.targetName}"
            bodyText = "السرعة: $speedText · المتبقي: $distText · ${metrics.routeStatusLabelAr}"
        } else {
            val recordedDistText = if (totalDistanceMeters < 1000.0) {
                "${totalDistanceMeters.roundToInt()} م"
            } else {
                "${"%.2f".format(totalDistanceMeters / 1852.0)} NM"
            }
            titleText = getString(R.string.track_notification_title)
            bodyText = "السرعة: $speedText · المسجل: $recordedDistText · بدون هدف محدد"
        }

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            NOTIFICATION_ID,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentTitle(titleText)
            .setContentText(bodyText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentPendingIntent)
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

        private const val BACKGROUND_GPS_INTERVAL_MS = 15_000L
        private const val BACKGROUND_GPS_MIN_DISTANCE_M = 15f
        private const val TRACK_POINT_MIN_DISTANCE_METERS = 10.0
        private const val BATCH_FLUSH_INTERVAL_MS = 60_000L
        private const val MAX_IN_MEMORY_BATCH_SIZE = 32
    }
}
