package com.bahar.navigation.maps

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.bahar.navigation.location.OfflineGpsEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import org.maplibre.android.MapLibre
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
    val statusLabelAr: String = ""
)

class AutoOfflineCoastalCacheManager(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(loadInitialState())
    val state: StateFlow<AutoCacheUiState> = _state.asStateFlow()

    @Volatile
    private var cachingInProgress = false

    private fun loadInitialState(): AutoCacheUiState {
        val ready = prefs.getBoolean(KEY_HAS_CACHED_REGION, false)
        val cachedMb = prefs.getFloat(KEY_LAST_SIZE_MB, 0f)
        return if (ready) {
            AutoCacheUiState(
                stage = AutoCacheStage.READY,
                progressPercent = 100,
                sizeMb = cachedMb,
                statusLabelAr = "الخريطة محفوظة للعمل بدون إنترنت ✓"
            )
        } else {
            AutoCacheUiState()
        }
    }

    fun isOnline(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    fun hasCachedRegion(): Boolean = prefs.getBoolean(KEY_HAS_CACHED_REGION, false)

    fun styleUrlForTheme(isNightAmoled: Boolean): String {
        return if (isNightAmoled) STYLE_URL_NIGHT else STYLE_URL_DAY
    }

    /**
     * Silently ensures an ~80 km coastal radius around [centerLat], [centerLon] is cached
     * via MapLibre OfflineManager when internet is available, without blocking UI or boat navigation.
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
        val alreadyReady = prefs.getBoolean(KEY_HAS_CACHED_REGION, false)

        if (alreadyReady && lastStyle == styleUrl && !lastLat.isNaN() && !lastLon.isNaN()) {
            val movedMeters = OfflineGpsEngine.distanceMeters(lastLat, lastLon, centerLat, centerLon)
            if (movedMeters < RECACHE_THRESHOLD_METERS) {
                _state.value = AutoCacheUiState(
                    stage = AutoCacheStage.READY,
                    progressPercent = 100,
                    sizeMb = prefs.getFloat(KEY_LAST_SIZE_MB, 0f),
                    statusLabelAr = "الخريطة محفوظة للعمل بدون إنترنت ✓"
                )
                return
            }
        }

        if (!isOnline()) return

        cachingInProgress = true
        runCatching {
            MapLibre.getInstance(appContext)
        }
        val offlineManager = OfflineManager.getInstance(appContext)
        offlineManager.setOfflineMapboxTileCountLimit(15_000L)

        offlineManager.listOfflineRegions(object : OfflineManager.ListOfflineRegionsCallback {
            override fun onList(offlineRegions: Array<OfflineRegion>?) {
                val regions = offlineRegions ?: emptyArray()
                // Clean up older auto-cache packs if more than 2 exist to save phone storage
                var autoCount = 0
                for (r in regions) {
                    val metaStr = runCatching { String(r.metadata, Charsets.UTF_8) }.getOrDefault("")
                    if (metaStr.contains("bahar_auto_80km")) {
                        autoCount += 1
                        if (autoCount > 2) {
                            r.delete(object : OfflineRegion.OfflineRegionDeleteCallback {
                                override fun onDelete() {}
                                override fun onError(error: String) {}
                            })
                        }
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
            put("kind", "bahar_auto_80km")
            put("lat", centerLat)
            put("lon", centerLon)
            put("ts", System.currentTimeMillis())
        }.toString().toByteArray(Charsets.UTF_8)

        _state.value = AutoCacheUiState(
            stage = AutoCacheStage.CACHING,
            progressPercent = 2,
            statusLabelAr = "جاري حفظ خريطة الساحل (80 كم) أوفلاين..."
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
                            val pct = if (total > 0) {
                                ((done * 100.0) / total).roundToInt().coerceIn(0, 100)
                            } else {
                                0
                            }
                            val sizeMb = status.completedResourceSize / (1024f * 1024f)

                            if (status.isComplete) {
                                offlineRegion.setDownloadState(OfflineRegion.STATE_INACTIVE)
                                cachingInProgress = false
                                prefs.edit()
                                    .putBoolean(KEY_HAS_CACHED_REGION, true)
                                    .putFloat(KEY_LAST_LAT, centerLat.toFloat())
                                    .putFloat(KEY_LAST_LON, centerLon.toFloat())
                                    .putFloat(KEY_LAST_SIZE_MB, sizeMb)
                                    .putString(KEY_LAST_STYLE, styleUrl)
                                    .apply()
                                _state.value = AutoCacheUiState(
                                    stage = AutoCacheStage.READY,
                                    progressPercent = 100,
                                    sizeMb = sizeMb,
                                    statusLabelAr = "الخريطة محفوظة للعمل بدون إنترنت ✓"
                                )
                            } else {
                                _state.value = AutoCacheUiState(
                                    stage = AutoCacheStage.CACHING,
                                    progressPercent = pct.coerceAtLeast(3),
                                    sizeMb = sizeMb,
                                    statusLabelAr = "حفظ الساحل أوفلاين ($pct%)"
                                )
                            }
                        }

                        override fun onError(error: OfflineRegionError) {
                            cachingInProgress = false
                            _state.value = AutoCacheUiState(
                                stage = if (hasCachedRegion()) AutoCacheStage.READY else AutoCacheStage.ERROR,
                                progressPercent = if (hasCachedRegion()) 100 else 0,
                                statusLabelAr = if (hasCachedRegion()) {
                                    "الخريطة محفوظة للعمل بدون إنترنت ✓"
                                } else {
                                    "سيتم استكمال الحفظ التلقائي عند توفر اتصال"
                                }
                            )
                        }

                        override fun mapboxTileCountLimitExceeded(limit: Long) {
                            cachingInProgress = false
                            offlineRegion.setDownloadState(OfflineRegion.STATE_INACTIVE)
                        }
                    })
                    offlineRegion.setDownloadState(OfflineRegion.STATE_ACTIVE)
                }

                override fun onError(error: String) {
                    cachingInProgress = false
                    _state.value = AutoCacheUiState(
                        stage = if (hasCachedRegion()) AutoCacheStage.READY else AutoCacheStage.ERROR,
                        statusLabelAr = if (hasCachedRegion()) {
                            "الخريطة محفوظة للعمل بدون إنترنت ✓"
                        } else {
                            ""
                        }
                    )
                }
            }
        )
    }

    companion object {
        private const val PREFS_NAME = "bahar_auto_coastal_cache"
        private const val KEY_HAS_CACHED_REGION = "has_cached_region"
        private const val KEY_LAST_LAT = "last_lat"
        private const val KEY_LAST_LON = "last_lon"
        private const val KEY_LAST_SIZE_MB = "last_size_mb"
        private const val KEY_LAST_STYLE = "last_style"

        private const val AUTO_RADIUS_METERS = 80_000.0
        private const val RECACHE_THRESHOLD_METERS = 35_000.0
        private const val MIN_AUTO_ZOOM = 6.0
        private const val MAX_AUTO_ZOOM = 12.5

        const val STYLE_URL_DAY = "https://tiles.openfreemap.org/styles/bright"
        const val STYLE_URL_NIGHT = "https://tiles.openfreemap.org/styles/dark"
    }
}
