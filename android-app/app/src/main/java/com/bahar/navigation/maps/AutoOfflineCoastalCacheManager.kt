package com.bahar.navigation.maps

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.bahar.navigation.location.OfflineGpsEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.module.http.HttpRequestUtil
import org.maplibre.android.offline.OfflineManager
import org.maplibre.android.offline.OfflineRegion
import org.maplibre.android.offline.OfflineRegionError
import org.maplibre.android.offline.OfflineRegionStatus
import org.maplibre.android.offline.OfflineTilePyramidRegionDefinition
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.cos
import kotlin.math.roundToInt

object MapLibreNetworkConfig {
    const val USER_AGENT = "BaharMarineApp/1.5 (Android; com.bahar.navigation)"
    private val configured = AtomicBoolean(false)

    fun ensureConfigured(context: Context) {
        // MapLibre.getInstance MUST run before HttpRequestUtil.setOkHttpClient to load native libs & global context
        runCatching { MapLibre.getInstance(context.applicationContext) }
        if (!configured.compareAndSet(false, true)) return
        val client = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .addInterceptor(
                Interceptor { chain ->
                    val req = chain.request().newBuilder()
                        .header("User-Agent", USER_AGENT)
                        .build()
                    chain.proceed(req)
                }
            )
            .build()
        runCatching { HttpRequestUtil.setOkHttpClient(client) }
    }
}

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
    val statusLabelAr: String = ""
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

    fun styleUrlForTheme(isNightAmoled: Boolean): String {
        return if (isNightAmoled) STYLE_URL_NIGHT else STYLE_URL_DAY
    }

    private fun verifyExistingOfflineCache() {
        runCatching {
            MapLibreNetworkConfig.ensureConfigured(appContext)
            val offlineManager = OfflineManager.getInstance(appContext)
            offlineManager.setOfflineMapboxTileCountLimit(MAX_TILES_PER_DOWNLOAD)

            offlineManager.listOfflineRegions(object : OfflineManager.ListOfflineRegionsCallback {
                override fun onList(offlineRegions: Array<OfflineRegion>?) {
                    val regions = offlineRegions ?: emptyArray()
                    var matchingAuto: OfflineRegion? = null
                    for (r in regions) {
                        val meta = runCatching { String(r.metadata, Charsets.UTF_8) }.getOrDefault("")
                        if (meta.contains("bahar_auto_40km")) {
                            matchingAuto = r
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
                                status.completedResourceSize > MIN_VALID_CACHE_BYTES
                            if (reallyComplete && status != null) {
                                verifiedExistingCache = true
                                val mb = status.completedResourceSize / (1024f * 1024f)
                                _state.value = AutoCacheUiState(
                                    stage = AutoCacheStage.READY,
                                    progressPercent = 100,
                                    sizeMb = mb,
                                    statusLabelAr = "الخريطة محفوظة للعمل بدون إنترنت ✓"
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
     * Downloads and caches an actual 40 km coastal bounding box (capped at 2,500 tiles)
     * using MapLibre OfflineManager when internet is present.
     * Never reports "saved offline" until real OfflineRegionStatus.isComplete reaches 100%.
     */
    fun ensureCoastalRegionCached(
        centerLat: Double,
        centerLon: Double,
        isNightAmoled: Boolean
    ) {
        if (cachingInProgress) return
        val styleUrl = styleUrlForTheme(isNightAmoled)

        val lastLat = prefs.getFloat(KEY_LAST_LAT, Float.NaN).toDouble()
        val lastLon = prefs.getFloat(KEY_LAST_LON, Float.NaN).toDouble()
        val lastStyle = prefs.getString(KEY_LAST_STYLE, "") ?: ""

        if (verifiedExistingCache && lastStyle == styleUrl && !lastLat.isNaN() && !lastLon.isNaN()) {
            val movedMeters = OfflineGpsEngine.distanceMeters(lastLat, lastLon, centerLat, centerLon)
            if (movedMeters < RECACHE_THRESHOLD_METERS) {
                return
            }
        }

        if (!isOnline()) return

        cachingInProgress = true
        MapLibreNetworkConfig.ensureConfigured(appContext)
        val offlineManager = OfflineManager.getInstance(appContext)
        offlineManager.setOfflineMapboxTileCountLimit(MAX_TILES_PER_DOWNLOAD)

        offlineManager.listOfflineRegions(object : OfflineManager.ListOfflineRegionsCallback {
            override fun onList(offlineRegions: Array<OfflineRegion>?) {
                val regions = offlineRegions ?: emptyArray()
                // Remove old/incomplete auto regions so storage stays tidy and never duplicates stale entries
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
            put("kind", "bahar_auto_40km")
            put("lat", centerLat)
            put("lon", centerLon)
            put("ts", System.currentTimeMillis())
        }.toString().toByteArray(Charsets.UTF_8)

        verifiedExistingCache = false
        _state.value = AutoCacheUiState(
            stage = AutoCacheStage.CACHING,
            progressPercent = 0,
            statusLabelAr = "جارٍ تحضير خريطة ساحلك للتحميل..."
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
                                    statusLabelAr = "الخريطة محفوظة للعمل بدون إنترنت ✓"
                                )
                            } else {
                                val displayPct = pct.coerceIn(0, 99)
                                _state.value = AutoCacheUiState(
                                    stage = AutoCacheStage.CACHING,
                                    progressPercent = displayPct,
                                    sizeMb = sizeMb,
                                    statusLabelAr = if (total > 0L) {
                                        "جارٍ تحميل خريطة ساحلك $displayPct%..."
                                    } else {
                                        "جارٍ تحميل خريطة ساحلك..."
                                    }
                                )
                            }
                        }

                        override fun onError(error: OfflineRegionError) {
                            cachingInProgress = false
                            _state.value = AutoCacheUiState(
                                stage = AutoCacheStage.ERROR,
                                progressPercent = 0,
                                statusLabelAr = "تعذر تحميل خريطة الساحل (${error.reason})"
                            )
                        }

                        override fun mapboxTileCountLimitExceeded(limit: Long) {
                            cachingInProgress = false
                            offlineRegion.setDownloadState(OfflineRegion.STATE_INACTIVE)
                            _state.value = AutoCacheUiState(
                                stage = AutoCacheStage.ERROR,
                                progressPercent = 0,
                                statusLabelAr = "تجاوزت المنطقة الحد الأقصى ($limit قطعة)"
                            )
                        }
                    })
                    offlineRegion.setDownloadState(OfflineRegion.STATE_ACTIVE)
                }

                override fun onError(error: String) {
                    cachingInProgress = false
                    _state.value = AutoCacheUiState(
                        stage = AutoCacheStage.ERROR,
                        progressPercent = 0,
                        statusLabelAr = "تعذر بدء تحميل الخريطة: $error"
                    )
                }
            }
        )
    }

    companion object {
        private const val PREFS_NAME = "bahar_auto_coastal_cache_v2"
        private const val KEY_LAST_LAT = "last_lat"
        private const val KEY_LAST_LON = "last_lon"
        private const val KEY_LAST_STYLE = "last_style"

        private const val AUTO_RADIUS_METERS = 40_000.0
        private const val RECACHE_THRESHOLD_METERS = 20_000.0
        private const val MIN_AUTO_ZOOM = 6.0
        private const val MAX_AUTO_ZOOM = 12.0
        private const val MAX_TILES_PER_DOWNLOAD = 2_500L
        private const val MIN_VALID_CACHE_BYTES = 50_000L

        const val STYLE_URL_DAY = "https://tiles.openfreemap.org/styles/liberty"
        const val STYLE_URL_NIGHT = "https://tiles.openfreemap.org/styles/fiord"
    }
}
