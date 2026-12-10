package com.bahar.navigation.maps

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import com.bahar.navigation.location.OfflineGpsEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.offline.OfflineManager
import org.maplibre.android.offline.OfflineRegion
import org.maplibre.android.offline.OfflineRegionError
import org.maplibre.android.offline.OfflineRegionStatus
import org.maplibre.android.offline.OfflineTilePyramidRegionDefinition
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.cos
import kotlin.math.roundToInt

enum class AutoCacheStage {
    IDLE,
    CACHING,
    READY,
    ERROR
}

data class AutoCacheUiState(
    val stage: AutoCacheStage = AutoCacheStage.IDLE,
    val progressPercent: Int = 0,
    val sizeMb: Float = 0f,
    val completedTiles: Long = 0L,
    val centerLat: Double? = null,
    val centerLon: Double? = null,
    val statusLabelAr: String = "",
    val errorReasonAr: String? = null
)

class AutoOfflineCoastalCacheManager(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(AutoCacheUiState())
    val state: StateFlow<AutoCacheUiState> = _state.asStateFlow()

    @Volatile
    private var cachingInProgress = false

    @Volatile
    private var verifiedExistingCache = false

    @Volatile
    private var lastRequestedLat: Double? = null

    @Volatile
    private var lastRequestedLon: Double? = null

    @Volatile
    private var lastRequestedNight: Boolean = false

    @Volatile
    private var activeOfflineRegion: OfflineRegion? = null

    @Volatile
    private var watchdogJob: Job? = null

    @Volatile
    private var lastProgressTimestampMs: Long = 0L

    @Volatile
    private var lastCompletedResources: Long = 0L

    @Volatile
    private var lastRequiredResources: Long = 0L

    @Volatile
    private var activeDownloadAttemptId: Int = 0

    init {
        MapLibreNetworkConfig.ensureConfigured(appContext)
        verifyExistingOfflineCache()
    }

    fun isOnline(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun shouldShowFirstRunMapPrompt(): Boolean {
        return !prefs.getBoolean(KEY_FIRST_RUN_SEEN, false) && !verifiedExistingCache
    }

    fun markFirstRunPromptSeen() {
        prefs.edit().putBoolean(KEY_FIRST_RUN_SEEN, true).apply()
    }

    fun styleUrlForTheme(@Suppress("UNUSED_PARAMETER") isNightAmoled: Boolean): String {
        return OPENFREEMAP_LIBERTY_STYLE_URL
    }

    fun verifyExistingOfflineCache() {
        runCatching {
            MapLibreNetworkConfig.ensureConfigured(appContext)
            val offlineManager = OfflineManager.getInstance(appContext)
            offlineManager.setOfflineMapboxTileCountLimit(MAX_TILES_PER_DOWNLOAD)

            offlineManager.listOfflineRegions(object : OfflineManager.ListOfflineRegionsCallback {
                override fun onList(offlineRegions: Array<OfflineRegion>?) {
                    val regions = offlineRegions ?: emptyArray()
                    var matchingAuto: OfflineRegion? = null
                    var metaLat: Double? = null
                    var metaLon: Double? = null

                    for (r in regions) {
                        val meta = runCatching { String(r.metadata, Charsets.UTF_8) }.getOrDefault("")
                        if (meta.contains("bahar_auto_openfreemap")) {
                            matchingAuto = r
                            runCatching {
                                val obj = JSONObject(meta)
                                metaLat = obj.optDouble("lat").takeIf { !it.isNaN() }
                                metaLon = obj.optDouble("lon").takeIf { !it.isNaN() }
                            }
                        }
                    }

                    if (matchingAuto == null) {
                        verifiedExistingCache = false
                        if (!cachingInProgress) {
                            _state.value = AutoCacheUiState()
                        }
                        return
                    }

                    matchingAuto.getStatus(object : OfflineRegion.OfflineRegionStatusCallback {
                        override fun onStatus(status: OfflineRegionStatus?) {
                            val reallyComplete = status != null &&
                                status.isComplete &&
                                status.requiredResourceCount > 0L &&
                                status.completedResourceCount >= status.requiredResourceCount &&
                                status.completedTileCount > 0L &&
                                status.completedResourceSize > MIN_VALID_CACHE_BYTES
                            if (reallyComplete && status != null) {
                                verifiedExistingCache = true
                                val mb = status.completedResourceSize / (1024f * 1024f)
                                if (!cachingInProgress) {
                                    _state.value = AutoCacheUiState(
                                        stage = AutoCacheStage.READY,
                                        progressPercent = 100,
                                        sizeMb = mb,
                                        completedTiles = status.completedTileCount,
                                        centerLat = metaLat,
                                        centerLon = metaLon,
                                        statusLabelAr = "الخريطة محفوظة ✓"
                                    )
                                }
                            } else {
                                verifiedExistingCache = false
                                if (!cachingInProgress) {
                                    _state.value = AutoCacheUiState()
                                }
                            }
                        }

                        override fun onError(error: String?) {
                            verifiedExistingCache = false
                            if (!cachingInProgress) {
                                _state.value = AutoCacheUiState()
                            }
                        }
                    })
                }

                override fun onError(error: String) {
                    verifiedExistingCache = false
                    if (!cachingInProgress) {
                        _state.value = AutoCacheUiState()
                    }
                }
            })
        }
    }

    /**
     * Downloads and caches a 35 km coastal bounding box (zoom 8.0..13.0, max 1500 tiles)
     * using OpenFreeMap Liberty vector style (`https://tiles.openfreemap.org/styles/liberty`)
     * with strict stall/error timeouts so the UI never hangs at 0%.
     */
    fun ensureCoastalRegionCached(
        centerLat: Double,
        centerLon: Double,
        isNightAmoled: Boolean,
        forceRetry: Boolean = false
    ) {
        if (centerLat == 0.0 && centerLon == 0.0) return
        if (cachingInProgress) return

        lastRequestedLat = centerLat
        lastRequestedLon = centerLon
        lastRequestedNight = isNightAmoled

        val styleUrl = styleUrlForTheme(isNightAmoled)

        if (!forceRetry) {
            val lastLat = prefs.getFloat(KEY_LAST_LAT, Float.NaN).toDouble()
            val lastLon = prefs.getFloat(KEY_LAST_LON, Float.NaN).toDouble()
            val lastStyle = prefs.getString(KEY_LAST_STYLE, "") ?: ""

            if (verifiedExistingCache && lastStyle == styleUrl && !lastLat.isNaN() && !lastLon.isNaN()) {
                val movedMeters = OfflineGpsEngine.distanceMeters(lastLat, lastLon, centerLat, centerLon)
                if (movedMeters < RECACHE_THRESHOLD_METERS) {
                    return
                }
            }
        }

        if (!isOnline()) {
            if (!verifiedExistingCache || forceRetry) {
                _state.value = AutoCacheUiState(
                    stage = AutoCacheStage.ERROR,
                    progressPercent = 0,
                    centerLat = centerLat,
                    centerLon = centerLon,
                    statusLabelAr = "تعذر تحديث الخريطة بدون إنترنت",
                    errorReasonAr = "لا يوجد اتصال بالشبكة لتحميل المنطقة"
                )
            }
            return
        }

        cachingInProgress = true
        val attemptId = ++activeDownloadAttemptId
        lastCompletedResources = 0L
        lastRequiredResources = 0L
        lastProgressTimestampMs = System.currentTimeMillis()
        verifiedExistingCache = false

        _state.value = AutoCacheUiState(
            stage = AutoCacheStage.CACHING,
            progressPercent = 0,
            centerLat = centerLat,
            centerLon = centerLon,
            statusLabelAr = "جارٍ تجهيز حفظ خريطة الساحل...",
            errorReasonAr = null
        )

        MapLibreNetworkConfig.ensureConfigured(appContext)
        val offlineManager = OfflineManager.getInstance(appContext)
        offlineManager.setOfflineMapboxTileCountLimit(MAX_TILES_PER_DOWNLOAD)

        offlineManager.listOfflineRegions(object : OfflineManager.ListOfflineRegionsCallback {
            override fun onList(offlineRegions: Array<OfflineRegion>?) {
                if (!cachingInProgress || attemptId != activeDownloadAttemptId) return
                val toDelete = (offlineRegions ?: emptyArray()).filter { r ->
                    val metaStr = runCatching { String(r.metadata, Charsets.UTF_8) }.getOrDefault("")
                    metaStr.contains("bahar_auto_")
                }
                if (toDelete.isEmpty()) {
                    startRegionDownload(offlineManager, centerLat, centerLon, styleUrl, attemptId)
                    return
                }
                val remaining = AtomicInteger(toDelete.size)
                for (r in toDelete) {
                    r.delete(object : OfflineRegion.OfflineRegionDeleteCallback {
                        override fun onDelete() {
                            if (remaining.decrementAndGet() == 0 && cachingInProgress && attemptId == activeDownloadAttemptId) {
                                startRegionDownload(offlineManager, centerLat, centerLon, styleUrl, attemptId)
                            }
                        }

                        override fun onError(error: String) {
                            Log.w(TAG, "Failed deleting previous auto region: $error")
                            if (remaining.decrementAndGet() == 0 && cachingInProgress && attemptId == activeDownloadAttemptId) {
                                startRegionDownload(offlineManager, centerLat, centerLon, styleUrl, attemptId)
                            }
                        }
                    })
                }
            }

            override fun onError(error: String) {
                if (!cachingInProgress || attemptId != activeDownloadAttemptId) return
                startRegionDownload(offlineManager, centerLat, centerLon, styleUrl, attemptId)
            }
        })
    }

    fun retryLastDownload() {
        val lat = lastRequestedLat ?: return
        val lon = lastRequestedLon ?: return
        ensureCoastalRegionCached(lat, lon, lastRequestedNight, forceRetry = true)
    }

    fun cancelActiveDownload() {
        activeDownloadAttemptId++
        watchdogJob?.cancel()
        watchdogJob = null
        runCatching { activeOfflineRegion?.setDownloadState(OfflineRegion.STATE_INACTIVE) }
        activeOfflineRegion = null
        if (cachingInProgress) {
            cachingInProgress = false
            _state.value = AutoCacheUiState(
                stage = AutoCacheStage.ERROR,
                progressPercent = 0,
                centerLat = lastRequestedLat,
                centerLon = lastRequestedLon,
                statusLabelAr = "تم إيقاف التحميل",
                errorReasonAr = "تم إلغاء حفظ خريطة الساحل. يمكنك إعادة المحاولة في أي وقت."
            )
        }
    }

    private fun startRegionDownload(
        offlineManager: OfflineManager,
        centerLat: Double,
        centerLon: Double,
        styleUrl: String,
        attemptId: Int
    ) {
        if (!cachingInProgress || attemptId != activeDownloadAttemptId) return

        val dLat = AUTO_RADIUS_METERS / 111_320.0
        val cosLat = cos(Math.toRadians(centerLat)).coerceAtLeast(0.25)
        val dLon = AUTO_RADIUS_METERS / (111_320.0 * cosLat)

        val north = (centerLat + dLat).coerceIn(-84.0, 84.0)
        val south = (centerLat - dLat).coerceIn(-84.0, 84.0)
        val east = (centerLon + dLon).coerceIn(-179.9, 179.9)
        val west = (centerLon - dLon).coerceIn(-179.9, 179.9)

        val bounds = LatLngBounds.Builder()
            .include(LatLng(north, east))
            .include(LatLng(south, west))
            .build()

        val pixelRatio = appContext.resources.displayMetrics.density.coerceIn(1.0f, 2.0f)
        val definition = OfflineTilePyramidRegionDefinition(
            styleUrl,
            bounds,
            MIN_AUTO_ZOOM,
            MAX_AUTO_ZOOM,
            pixelRatio,
            false
        )

        val metaJson = JSONObject().apply {
            put("kind", "bahar_auto_openfreemap_35km")
            put("lat", centerLat)
            put("lon", centerLon)
            put("ts", System.currentTimeMillis())
        }.toString().toByteArray(Charsets.UTF_8)

        _state.value = AutoCacheUiState(
            stage = AutoCacheStage.CACHING,
            progressPercent = 0,
            centerLat = centerLat,
            centerLon = centerLon,
            statusLabelAr = "جارٍ حفظ خريطة الساحل...",
            errorReasonAr = null
        )

        startWatchdog(attemptId, centerLat, centerLon)

        offlineManager.createOfflineRegion(
            definition,
            metaJson,
            object : OfflineManager.CreateOfflineRegionCallback {
                override fun onCreate(offlineRegion: OfflineRegion) {
                    if (!cachingInProgress || attemptId != activeDownloadAttemptId) {
                        offlineRegion.setDownloadState(OfflineRegion.STATE_INACTIVE)
                        return
                    }
                    activeOfflineRegion = offlineRegion
                    offlineRegion.setObserver(object : OfflineRegion.OfflineRegionObserver {
                        override fun onStatusChanged(status: OfflineRegionStatus) {
                            if (!cachingInProgress || attemptId != activeDownloadAttemptId) return

                            val total = status.requiredResourceCount
                            val done = status.completedResourceCount
                            if (done > lastCompletedResources || (total > 0L && lastRequiredResources == 0L)) {
                                lastCompletedResources = done
                                lastRequiredResources = total
                                lastProgressTimestampMs = System.currentTimeMillis()
                            }

                            val pct = if (total > 0L) {
                                ((done * 100.0) / total).roundToInt().coerceIn(0, 100)
                            } else {
                                0
                            }
                            val sizeMb = status.completedResourceSize / (1024f * 1024f)

                            val trulyComplete = status.isComplete &&
                                total > 0L &&
                                done >= total &&
                                status.completedTileCount > 0L &&
                                status.completedResourceSize > MIN_VALID_CACHE_BYTES

                            if (trulyComplete) {
                                watchdogJob?.cancel()
                                watchdogJob = null
                                offlineRegion.setDownloadState(OfflineRegion.STATE_INACTIVE)
                                activeOfflineRegion = null
                                cachingInProgress = false
                                verifiedExistingCache = true
                                prefs.edit()
                                    .putFloat(KEY_LAST_LAT, centerLat.toFloat())
                                    .putFloat(KEY_LAST_LON, centerLon.toFloat())
                                    .putString(KEY_LAST_STYLE, styleUrl)
                                    .apply()
                                _state.value = AutoCacheUiState(
                                    stage = AutoCacheStage.READY,
                                    progressPercent = 100,
                                    sizeMb = sizeMb,
                                    completedTiles = status.completedTileCount,
                                    centerLat = centerLat,
                                    centerLon = centerLon,
                                    statusLabelAr = "الخريطة محفوظة ✓",
                                    errorReasonAr = null
                                )
                            } else {
                                val displayPct = pct.coerceIn(0, 99)
                                _state.value = AutoCacheUiState(
                                    stage = AutoCacheStage.CACHING,
                                    progressPercent = displayPct,
                                    sizeMb = sizeMb,
                                    completedTiles = status.completedTileCount,
                                    centerLat = centerLat,
                                    centerLon = centerLon,
                                    statusLabelAr = if (total > 0L) {
                                        "حفظ خريطة الساحل $displayPct% ($done/$total)"
                                    } else {
                                        "جارٍ الاتصال بخادم الخرائط..."
                                    },
                                    errorReasonAr = null
                                )
                            }
                        }

                        override fun onError(error: OfflineRegionError) {
                            Log.e(TAG, "OfflineRegion error: ${error.reason} - ${error.message}")
                            val detail = buildString {
                                if (error.reason.isNotBlank()) append(error.reason)
                                if (error.message.isNotBlank()) {
                                    if (isNotEmpty()) append(" — ")
                                    append(error.message)
                                }
                            }.ifBlank { "فشل تحميل بيانات الخريطة من الخادم" }

                            failActiveDownload(
                                attemptId = attemptId,
                                region = offlineRegion,
                                centerLat = centerLat,
                                centerLon = centerLon,
                                statusLabel = "فشل حفظ الخريطة",
                                errorReason = detail
                            )
                        }

                        override fun mapboxTileCountLimitExceeded(limit: Long) {
                            Log.w(TAG, "OfflineRegion tile limit exceeded: $limit")
                            failActiveDownload(
                                attemptId = attemptId,
                                region = offlineRegion,
                                centerLat = centerLat,
                                centerLon = centerLon,
                                statusLabel = "تجاوزت المنطقة الحد ($limit بلاطة)",
                                errorReason = "تم الوصول إلى الحد الأقصى لحفظ المقاطع ($limit بلاطة)"
                            )
                        }
                    })
                    offlineRegion.setDownloadState(OfflineRegion.STATE_ACTIVE)
                }

                override fun onError(error: String) {
                    Log.e(TAG, "createOfflineRegion error: $error")
                    failActiveDownload(
                        attemptId = attemptId,
                        region = null,
                        centerLat = centerLat,
                        centerLon = centerLon,
                        statusLabel = "تعذر بدء حفظ الخريطة",
                        errorReason = error.ifBlank { "فشل إنشاء منطقة الحفظ أوفلاين" }
                    )
                }
            }
        )
    }

    private fun startWatchdog(attemptId: Int, centerLat: Double, centerLon: Double) {
        watchdogJob?.cancel()
        val startMs = System.currentTimeMillis()
        lastProgressTimestampMs = startMs

        watchdogJob = scope.launch {
            while (isActive && cachingInProgress && attemptId == activeDownloadAttemptId) {
                delay(2_000L)
                if (!cachingInProgress || attemptId != activeDownloadAttemptId) break

                val now = System.currentTimeMillis()
                val idleMs = now - lastProgressTimestampMs
                val totalElapsedMs = now - startMs

                if (lastCompletedResources == 0L && idleMs >= INITIAL_STALL_TIMEOUT_MS) {
                    Log.w(TAG, "Offline download stalled at 0% for ${idleMs}ms, aborting")
                    failActiveDownload(
                        attemptId = attemptId,
                        region = activeOfflineRegion,
                        centerLat = centerLat,
                        centerLon = centerLon,
                        statusLabel = "انتهت مهلة بدء التحميل (0%)",
                        errorReason = "لم يستجب خادم الخرائط أو تم حظر الطلبات بعد ${INITIAL_STALL_TIMEOUT_MS / 1000} ثانية. تحقق من الشبكة وأعد المحاولة."
                    )
                    break
                } else if (lastCompletedResources > 0L && idleMs >= PROGRESS_STALL_TIMEOUT_MS) {
                    Log.w(TAG, "Offline download stalled mid-progress for ${idleMs}ms, aborting")
                    failActiveDownload(
                        attemptId = attemptId,
                        region = activeOfflineRegion,
                        centerLat = centerLat,
                        centerLon = centerLon,
                        statusLabel = "انقطع تقدم تحميل الخريطة",
                        errorReason = "توقف تدفق البلاطات لأكثر من ${PROGRESS_STALL_TIMEOUT_MS / 1000} ثانية. يمكنك إعادة المحاولة."
                    )
                    break
                } else if (totalElapsedMs >= MAX_TOTAL_DOWNLOAD_MS) {
                    Log.w(TAG, "Offline download exceeded max total time ${totalElapsedMs}ms")
                    failActiveDownload(
                        attemptId = attemptId,
                        region = activeOfflineRegion,
                        centerLat = centerLat,
                        centerLon = centerLon,
                        statusLabel = "استغرق التحميل وقتاً طويلاً",
                        errorReason = "انتهت المهلة القصوى لتحميل الخريطة. يرجى المحاولة عبر اتصال أسرع."
                    )
                    break
                }
            }
        }
    }

    private fun failActiveDownload(
        attemptId: Int,
        region: OfflineRegion?,
        centerLat: Double,
        centerLon: Double,
        statusLabel: String,
        errorReason: String
    ) {
        if (attemptId != activeDownloadAttemptId) return
        activeDownloadAttemptId++
        watchdogJob?.cancel()
        watchdogJob = null
        runCatching { (region ?: activeOfflineRegion)?.setDownloadState(OfflineRegion.STATE_INACTIVE) }
        activeOfflineRegion = null
        cachingInProgress = false
        verifiedExistingCache = false
        _state.value = AutoCacheUiState(
            stage = AutoCacheStage.ERROR,
            progressPercent = 0,
            centerLat = centerLat,
            centerLon = centerLon,
            statusLabelAr = statusLabel,
            errorReasonAr = errorReason
        )
    }

    companion object {
        private const val TAG = "BaharOfflineCache"
        private const val PREFS_NAME = "bahar_auto_coastal_cache_v5"
        private const val KEY_LAST_LAT = "last_lat"
        private const val KEY_LAST_LON = "last_lon"
        private const val KEY_LAST_STYLE = "last_style"
        private const val KEY_FIRST_RUN_SEEN = "first_run_prompt_seen"

        const val OPENFREEMAP_LIBERTY_STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"
        const val OPENFREEMAP_FIORD_STYLE_URL = "https://tiles.openfreemap.org/styles/fiord"

        private const val AUTO_RADIUS_METERS = 40_000.0
        private const val RECACHE_THRESHOLD_METERS = 20_000.0
        private const val MIN_AUTO_ZOOM = 8.0
        private const val MAX_AUTO_ZOOM = 13.0
        private const val MAX_TILES_PER_DOWNLOAD = 2_500L
        private const val MIN_VALID_CACHE_BYTES = 50_000L

        private const val INITIAL_STALL_TIMEOUT_MS = 22_000L
        private const val PROGRESS_STALL_TIMEOUT_MS = 35_000L
        private const val MAX_TOTAL_DOWNLOAD_MS = 240_000L
    }
}
