package com.bahar.navigation.maps

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import com.bahar.navigation.location.OfflineGpsEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.offline.OfflineManager
import org.maplibre.android.offline.OfflineRegion
import org.maplibre.android.offline.OfflineRegionError
import org.maplibre.android.offline.OfflineRegionStatus
import org.maplibre.android.offline.OfflineTilePyramidRegionDefinition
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

    fun styleUrlForTheme(isNightAmoled: Boolean): String {
        return LocalMapStyles.ensureOfflineStyleFileUrl(appContext, isNightAmoled)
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
                        if (meta.contains("bahar_auto_osm_35km")) {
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
                        _state.value = AutoCacheUiState()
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
                                _state.value = AutoCacheUiState(
                                    stage = AutoCacheStage.READY,
                                    progressPercent = 100,
                                    sizeMb = mb,
                                    completedTiles = status.completedTileCount,
                                    centerLat = metaLat,
                                    centerLon = metaLon,
                                    statusLabelAr = "الخريطة محفوظة ✓"
                                )
                            } else {
                                verifiedExistingCache = false
                                _state.value = AutoCacheUiState()
                            }
                        }

                        override fun onError(error: String?) {
                            verifiedExistingCache = false
                            _state.value = AutoCacheUiState()
                        }
                    })
                }

                override fun onError(error: String) {
                    verifiedExistingCache = false
                    _state.value = AutoCacheUiState()
                }
            })
        }
    }

    /**
     * Downloads and caches a 35 km coastal bounding box (zoom 8.0..14.0) using the local
     * OpenStreetMap + OpenSeaMap raster style JSON.
     * Never reports "الخريطة محفوظة ✓" until OfflineRegionStatus reaches verified 100% completion
     * with non-empty tile count and size.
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
        MapLibreNetworkConfig.ensureConfigured(appContext)
        val offlineManager = OfflineManager.getInstance(appContext)
        offlineManager.setOfflineMapboxTileCountLimit(MAX_TILES_PER_DOWNLOAD)

        offlineManager.listOfflineRegions(object : OfflineManager.ListOfflineRegionsCallback {
            override fun onList(offlineRegions: Array<OfflineRegion>?) {
                val regions = offlineRegions ?: emptyArray()
                for (r in regions) {
                    val metaStr = runCatching { String(r.metadata, Charsets.UTF_8) }.getOrDefault("")
                    if (metaStr.contains("bahar_auto_")) {
                        r.delete(object : OfflineRegion.OfflineRegionDeleteCallback {
                            override fun onDelete() {}
                            override fun onError(error: String) {}
                        })
                    }
                }
                startRegionDownload(offlineManager, centerLat, centerLon, styleUrl)
            }

            override fun onError(error: String) {
                startRegionDownload(offlineManager, centerLat, centerLon, styleUrl)
            }
        })
    }

    fun retryLastDownload() {
        val lat = lastRequestedLat ?: return
        val lon = lastRequestedLon ?: return
        ensureCoastalRegionCached(lat, lon, lastRequestedNight, forceRetry = true)
    }

    private fun startRegionDownload(
        offlineManager: OfflineManager,
        centerLat: Double,
        centerLon: Double,
        styleUrl: String
    ) {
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
            put("kind", "bahar_auto_osm_35km")
            put("lat", centerLat)
            put("lon", centerLon)
            put("ts", System.currentTimeMillis())
        }.toString().toByteArray(Charsets.UTF_8)

        verifiedExistingCache = false
        _state.value = AutoCacheUiState(
            stage = AutoCacheStage.CACHING,
            progressPercent = 0,
            centerLat = centerLat,
            centerLon = centerLon,
            statusLabelAr = "جارٍ حفظ خريطة الساحل...",
            errorReasonAr = null
        )

        offlineManager.createOfflineRegion(
            definition,
            metaJson,
            object : OfflineManager.CreateOfflineRegionCallback {
                override fun onCreate(offlineRegion: OfflineRegion) {
                    offlineRegion.setObserver(object : OfflineRegion.OfflineRegionObserver {
                        override fun onStatusChanged(status: OfflineRegionStatus) {
                            val total = status.requiredResourceCount
                            val done = status.completedResourceCount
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
                                offlineRegion.setDownloadState(OfflineRegion.STATE_INACTIVE)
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
                                        "حفظ خريطة الساحل $displayPct%"
                                    } else {
                                        "جارٍ حفظ خريطة الساحل..."
                                    },
                                    errorReasonAr = null
                                )
                            }
                        }

                        override fun onError(error: OfflineRegionError) {
                            Log.e(TAG, "OfflineRegion error: ${error.reason} - ${error.message}")
                            cachingInProgress = false
                            _state.value = AutoCacheUiState(
                                stage = AutoCacheStage.ERROR,
                                progressPercent = 0,
                                centerLat = centerLat,
                                centerLon = centerLon,
                                statusLabelAr = "فشل حفظ الخريطة (${error.reason})",
                                errorReasonAr = error.message
                            )
                        }

                        override fun mapboxTileCountLimitExceeded(limit: Long) {
                            Log.w(TAG, "OfflineRegion tile limit exceeded: $limit")
                            cachingInProgress = false
                            offlineRegion.setDownloadState(OfflineRegion.STATE_INACTIVE)
                            _state.value = AutoCacheUiState(
                                stage = AutoCacheStage.ERROR,
                                progressPercent = 0,
                                centerLat = centerLat,
                                centerLon = centerLon,
                                statusLabelAr = "تجاوزت المنطقة الحد ($limit قطعة)",
                                errorReasonAr = "تم الوصول إلى الحد الأقصى لحفظ المقاطع"
                            )
                        }
                    })
                    offlineRegion.setDownloadState(OfflineRegion.STATE_ACTIVE)
                }

                override fun onError(error: String) {
                    Log.e(TAG, "createOfflineRegion error: $error")
                    cachingInProgress = false
                    _state.value = AutoCacheUiState(
                        stage = AutoCacheStage.ERROR,
                        progressPercent = 0,
                        centerLat = centerLat,
                        centerLon = centerLon,
                        statusLabelAr = "تعذر بدء حفظ الخريطة",
                        errorReasonAr = error
                    )
                }
            }
        )
    }

    companion object {
        private const val TAG = "BaharOfflineCache"
        private const val PREFS_NAME = "bahar_auto_coastal_cache_v4"
        private const val KEY_LAST_LAT = "last_lat"
        private const val KEY_LAST_LON = "last_lon"
        private const val KEY_LAST_STYLE = "last_style"
        private const val KEY_FIRST_RUN_SEEN = "first_run_prompt_seen"

        private const val AUTO_RADIUS_METERS = 35_000.0
        private const val RECACHE_THRESHOLD_METERS = 20_000.0
        private const val MIN_AUTO_ZOOM = 8.0
        private const val MAX_AUTO_ZOOM = 14.0
        private const val MAX_TILES_PER_DOWNLOAD = 6_000L
        private const val MIN_VALID_CACHE_BYTES = 50_000L
    }
}
