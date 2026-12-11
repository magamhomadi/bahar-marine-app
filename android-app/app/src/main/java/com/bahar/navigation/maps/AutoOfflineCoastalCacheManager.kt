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
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.tan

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
    val errorReasonAr: String? = null,
    val totalTiles: Long = 0L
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
    private var activeDownloadJob: Job? = null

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
        scope.launch {
            MapLibreNetworkConfig.ensureConfigured(appContext)
            val diskBytes = MapLibreNetworkConfig.getAutoCachedMapsSizeBytes(appContext)
            val savedTs = prefs.getLong(KEY_LAST_CACHE_TS, 0L)
            val savedLat = prefs.getFloat(KEY_LAST_LAT, Float.NaN).toDouble().takeIf { !it.isNaN() }
            val savedLon = prefs.getFloat(KEY_LAST_LON, Float.NaN).toDouble().takeIf { !it.isNaN() }
            val savedTiles = prefs.getLong(KEY_LAST_TILE_COUNT, 0L)

            if (diskBytes >= MIN_VALID_CACHE_BYTES && savedTs > 0L) {
                verifiedExistingCache = true
                val mb = diskBytes / (1024f * 1024f)
                if (!cachingInProgress) {
                    _state.value = AutoCacheUiState(
                        stage = AutoCacheStage.READY,
                        progressPercent = 100,
                        sizeMb = mb,
                        completedTiles = savedTiles,
                        totalTiles = savedTiles,
                        centerLat = savedLat,
                        centerLon = savedLon,
                        statusLabelAr = "الخريطة محفوظة في الكاش ✓",
                        errorReasonAr = null
                    )
                }
            } else {
                verifiedExistingCache = false
                if (!cachingInProgress) {
                    _state.value = AutoCacheUiState(
                        sizeMb = diskBytes / (1024f * 1024f)
                    )
                }
            }
        }
    }

    fun resetCacheMetadataAfterClear() {
        prefs.edit()
            .remove(KEY_LAST_CACHE_TS)
            .remove(KEY_LAST_TILE_COUNT)
            .apply()
        verifiedExistingCache = false
        if (!cachingInProgress) {
            _state.value = AutoCacheUiState(
                stage = AutoCacheStage.IDLE,
                progressPercent = 0,
                sizeMb = 0f,
                completedTiles = 0L,
                totalTiles = 0L,
                statusLabelAr = "",
                errorReasonAr = null
            )
        }
    }

    /**
     * Downloads and caches tiles for a 30 km coastal region directly through the shared
     * MapLibre OkHttpClient (3 requests/sec) with true 0%..100% progress into filesDir/map_cache.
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

        if (!forceRetry) {
            val lastLat = prefs.getFloat(KEY_LAST_LAT, Float.NaN).toDouble()
            val lastLon = prefs.getFloat(KEY_LAST_LON, Float.NaN).toDouble()
            val lastTs = prefs.getLong(KEY_LAST_CACHE_TS, 0L)

            if (verifiedExistingCache && lastTs > 0L && !lastLat.isNaN() && !lastLon.isNaN()) {
                val movedMeters = OfflineGpsEngine.distanceMeters(lastLat, lastLon, centerLat, centerLon)
                if (movedMeters < RECACHE_THRESHOLD_METERS) {
                    return
                }
            }
        }

        if (!isOnline()) {
            if (!verifiedExistingCache || forceRetry) {
                val existingBytes = MapLibreNetworkConfig.getAutoCachedMapsSizeBytes(appContext)
                _state.value = AutoCacheUiState(
                    stage = AutoCacheStage.ERROR,
                    progressPercent = 0,
                    sizeMb = existingBytes / (1024f * 1024f),
                    centerLat = centerLat,
                    centerLon = centerLon,
                    statusLabelAr = "تعذر تحديث الخريطة بدون إنترنت",
                    errorReasonAr = "لا يوجد اتصال بالشبكة لتحميل المنطقة (30 كم)"
                )
            }
            return
        }

        val okHttpClient = MapLibreNetworkConfig.getOkHttpClient(appContext)
        if (okHttpClient == null) {
            _state.value = AutoCacheUiState(
                stage = AutoCacheStage.ERROR,
                progressPercent = 0,
                centerLat = centerLat,
                centerLon = centerLon,
                statusLabelAr = "تعذر تهيئة محرك التحميل",
                errorReasonAr = "لم يتمكن النظام من تجهيز ذاكرة التخزين المؤقت للخرائط"
            )
            return
        }

        cachingInProgress = true
        val attemptId = ++activeDownloadAttemptId
        verifiedExistingCache = false
        activeDownloadJob?.cancel()

        val initialMb = MapLibreNetworkConfig.getAutoCachedMapsSizeBytes(appContext) / (1024f * 1024f)
        _state.value = AutoCacheUiState(
            stage = AutoCacheStage.CACHING,
            progressPercent = 0,
            sizeMb = initialMb,
            completedTiles = 0L,
            totalTiles = 0L,
            centerLat = centerLat,
            centerLon = centerLon,
            statusLabelAr = "جارٍ تجهيز قائمة بلاطات الساحل (30 كم)...",
            errorReasonAr = null
        )

        activeDownloadJob = scope.launch {
            startOkHttpTileDownload(
                client = okHttpClient,
                centerLat = centerLat,
                centerLon = centerLon,
                attemptId = attemptId
            )
        }
    }

    fun retryLastDownload() {
        val lat = lastRequestedLat ?: return
        val lon = lastRequestedLon ?: return
        ensureCoastalRegionCached(lat, lon, lastRequestedNight, forceRetry = true)
    }

    fun cancelActiveDownload() {
        activeDownloadAttemptId++
        activeDownloadJob?.cancel()
        activeDownloadJob = null
        if (cachingInProgress) {
            cachingInProgress = false
            val diskMb = runCatching {
                MapLibreNetworkConfig.getAutoCachedMapsSizeBytes(appContext) / (1024f * 1024f)
            }.getOrDefault(0f)
            _state.value = AutoCacheUiState(
                stage = AutoCacheStage.ERROR,
                progressPercent = 0,
                sizeMb = diskMb,
                centerLat = lastRequestedLat,
                centerLon = lastRequestedLon,
                statusLabelAr = "تم إيقاف التحميل",
                errorReasonAr = "تم إلغاء تحميل خريطة الساحل (30 كم). يمكنك المتابعة لاحقاً."
            )
        }
    }

    private suspend fun startOkHttpTileDownload(
        client: OkHttpClient,
        centerLat: Double,
        centerLon: Double,
        attemptId: Int
    ) {
        val dLat = AUTO_RADIUS_METERS / 111_320.0
        val cosLat = cos(Math.toRadians(centerLat)).coerceAtLeast(0.25)
        val dLon = AUTO_RADIUS_METERS / (111_320.0 * cosLat)

        val north = (centerLat + dLat).coerceIn(-84.0, 84.0)
        val south = (centerLat - dLat).coerceIn(-84.0, 84.0)
        val east = (centerLon + dLon).coerceIn(-179.9, 179.9)
        val west = (centerLon - dLon).coerceIn(-179.9, 179.9)

        // Optional: cache OpenFreeMap TileJSON & resolve vector template URL
        val vectorTileTemplate = fetchAndCacheVectorTileTemplate(client)

        val downloadUrls = buildTileDownloadPlan(
            centerLat = centerLat,
            centerLon = centerLon,
            north = north,
            south = south,
            east = east,
            west = west,
            vectorTileTemplate = vectorTileTemplate
        )

        if (!cachingInProgress || attemptId != activeDownloadAttemptId) return

        val totalTiles = downloadUrls.size.toLong()
        if (totalTiles <= 0L) {
            failDownload(
                attemptId = attemptId,
                centerLat = centerLat,
                centerLon = centerLon,
                statusLabel = "تعذر تجهيز نطاق البلاطات",
                errorReason = "لم يتم إنشاء أي بلاطات للنطاق المطلوب"
            )
            return
        }

        _state.value = AutoCacheUiState(
            stage = AutoCacheStage.CACHING,
            progressPercent = 0,
            sizeMb = MapLibreNetworkConfig.getAutoCachedMapsSizeBytes(appContext) / (1024f * 1024f),
            completedTiles = 0L,
            totalTiles = totalTiles,
            centerLat = centerLat,
            centerLon = centerLon,
            statusLabelAr = "بدأ التحميل 0% (0 / $totalTiles)",
            errorReasonAr = null
        )

        var processedCount = 0L
        var cachedOrOkCount = 0L
        var networkFetchCount = 0L
        var networkErrorCount = 0L

        for (tileUrl in downloadUrls) {
            if (!cachingInProgress || attemptId != activeDownloadAttemptId) return

            val outcome = fetchSingleTileWithRetry(client, tileUrl)
            processedCount++

            when (outcome) {
                TileFetchOutcome.OK_NETWORK -> {
                    cachedOrOkCount++
                    networkFetchCount++
                    // Respectful gentle rate limit: max 3 requests per second (~335 ms gap)
                    delay(GENTLE_REQUEST_INTERVAL_MS)
                }
                TileFetchOutcome.OK_CACHE -> {
                    cachedOrOkCount++
                }
                TileFetchOutcome.EMPTY_404 -> {
                    // Empty ocean seamark or missing label tile is normal (not a failure)
                    networkFetchCount++
                    delay(GENTLE_REQUEST_INTERVAL_MS)
                }
                TileFetchOutcome.FAILED -> {
                    networkErrorCount++
                    delay(GENTLE_REQUEST_INTERVAL_MS)
                }
            }

            if (processedCount % PROGRESS_EMIT_STEP == 0L || processedCount == totalTiles) {
                val pct = ((processedCount * 100.0) / totalTiles).roundToInt().coerceIn(0, 100)
                val displayPct = if (processedCount < totalTiles) pct.coerceAtMost(99) else 100
                val currentBytes = MapLibreNetworkConfig.getAutoCachedMapsSizeBytes(appContext)
                _state.value = AutoCacheUiState(
                    stage = AutoCacheStage.CACHING,
                    progressPercent = displayPct,
                    sizeMb = currentBytes / (1024f * 1024f),
                    completedTiles = processedCount,
                    totalTiles = totalTiles,
                    centerLat = centerLat,
                    centerLon = centerLon,
                    statusLabelAr = "جاري حفظ خريطة 30 كم: $displayPct% ($processedCount / $totalTiles)",
                    errorReasonAr = null
                )
            }
        }

        if (!cachingInProgress || attemptId != activeDownloadAttemptId) return

        val finalDiskBytes = MapLibreNetworkConfig.getAutoCachedMapsSizeBytes(appContext)
        val finalMb = finalDiskBytes / (1024f * 1024f)

        if (cachedOrOkCount == 0L || finalDiskBytes < MIN_VALID_CACHE_BYTES) {
            failDownload(
                attemptId = attemptId,
                centerLat = centerLat,
                centerLon = centerLon,
                statusLabel = "فشل تحميل بلاطات الخريطة",
                errorReason = "تعذر الوصول إلى خوادم الخرائط (${networkErrorCount} فشل). تأكد من اتصال الإنترنت وأعد المحاولة."
            )
            return
        }

        cachingInProgress = false
        verifiedExistingCache = true
        prefs.edit()
            .putFloat(KEY_LAST_LAT, centerLat.toFloat())
            .putFloat(KEY_LAST_LON, centerLon.toFloat())
            .putLong(KEY_LAST_CACHE_TS, System.currentTimeMillis())
            .putLong(KEY_LAST_TILE_COUNT, cachedOrOkCount)
            .apply()

        _state.value = AutoCacheUiState(
            stage = AutoCacheStage.READY,
            progressPercent = 100,
            sizeMb = finalMb,
            completedTiles = cachedOrOkCount,
            totalTiles = totalTiles,
            centerLat = centerLat,
            centerLon = centerLon,
            statusLabelAr = "تم حفظ خريطة 30 كم ✓ ($cachedOrOkCount بلاطة · ${String.format(java.util.Locale.US, "%.1f", finalMb)} ميجابايت)",
            errorReasonAr = null
        )
    }

    private suspend fun fetchAndCacheVectorTileTemplate(client: OkHttpClient): String? {
        return runCatching {
            val request = Request.Builder()
                .url(OPENFREEMAP_TILEJSON_URL)
                .header("User-Agent", MapLibreNetworkConfig.USER_AGENT)
                .build()
            client.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string()
                if (response.isSuccessful && !bodyStr.isNullOrBlank()) {
                    if (response.networkResponse != null && response.cacheResponse == null) {
                        delay(GENTLE_REQUEST_INTERVAL_MS)
                    }
                    val json = JSONObject(bodyStr)
                    val tilesArr = json.optJSONArray("tiles")
                    if (tilesArr != null && tilesArr.length() > 0) {
                        tilesArr.optString(0).takeIf { it.isNotBlank() }
                    } else {
                        null
                    }
                } else {
                    null
                }
            }
        }.onFailure { err ->
            Log.w(TAG, "TileJSON lookup skipped: ${err.message}")
        }.getOrNull()
    }

    private fun buildTileDownloadPlan(
        centerLat: Double,
        centerLon: Double,
        north: Double,
        south: Double,
        east: Double,
        west: Double,
        vectorTileTemplate: String?
    ): List<String> {
        val urls = LinkedHashSet<String>(700)

        // 1. Satellite World_Imagery ({z}/{y}/{x}) zooms 8..13
        for (z in 8..13) {
            appendBoxTiles(urls, west, east, south, north, z, MAX_TILES_PER_ZOOM) { zoom, x, y ->
                "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/$zoom/$y/$x"
            }
        }

        // Extra crisp detail 5x5 window right around fisherman's boat/center at zoom 14
        val cx14 = lonToTileX(centerLon, 14)
        val cy14 = latToTileY(centerLat, 14)
        val n14 = 1 shl 14
        for (dx in -2..2) {
            for (dy in -2..2) {
                val tx = (cx14 + dx).coerceIn(0, n14 - 1)
                val ty = (cy14 + dy).coerceIn(0, n14 - 1)
                urls.add("https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/14/$ty/$tx")
            }
        }

        // 2. OpenSeaMap Seamarks & Buoys ({z}/{x}/{y}) zooms 9..12
        for (z in 9..12) {
            appendBoxTiles(urls, west, east, south, north, z, MAX_TILES_PER_ZOOM) { zoom, x, y ->
                "https://tiles.openseamap.org/seamark/$zoom/$x/$y.png"
            }
        }

        // 3. ArcGIS Reference Boundaries & Places ({z}/{y}/{x}) zooms 8..12
        for (z in 8..12) {
            appendBoxTiles(urls, west, east, south, north, z, MAX_TILES_PER_ZOOM) { zoom, x, y ->
                "https://server.arcgisonline.com/ArcGIS/rest/services/Reference/World_Boundaries_and_Places/MapServer/tile/$zoom/$y/$x"
            }
        }

        // 4. OpenFreeMap Arabic/Vector Labels (.pbf) zooms 8..11
        if (!vectorTileTemplate.isNullOrBlank()) {
            for (z in 8..11) {
                appendBoxTiles(urls, west, east, south, north, z, MAX_TILES_PER_ZOOM) { zoom, x, y ->
                    vectorTileTemplate
                        .replace("{z}", zoom.toString())
                        .replace("{x}", x.toString())
                        .replace("{y}", y.toString())
                }
            }
        }

        return urls.toList().take(MAX_TOTAL_PLAN_TILES)
    }

    private fun appendBoxTiles(
        out: MutableSet<String>,
        west: Double,
        east: Double,
        south: Double,
        north: Double,
        zoom: Int,
        maxPerZoom: Int,
        urlBuilder: (zoom: Int, x: Int, y: Int) -> String
    ) {
        var minX = lonToTileX(west, zoom)
        var maxX = lonToTileX(east, zoom)
        if (minX > maxX) {
            val tmp = minX
            minX = maxX
            maxX = tmp
        }
        var minY = latToTileY(north, zoom)
        var maxY = latToTileY(south, zoom)
        if (minY > maxY) {
            val tmp = minY
            minY = maxY
            maxY = tmp
        }

        var added = 0
        for (x in minX..maxX) {
            for (y in minY..maxY) {
                if (added >= maxPerZoom) return
                out.add(urlBuilder(zoom, x, y))
                added++
            }
        }
    }

    private suspend fun fetchSingleTileWithRetry(client: OkHttpClient, url: String): TileFetchOutcome {
        val firstAttempt = executeTileRequest(client, url)
        if (firstAttempt != TileFetchOutcome.FAILED) {
            return firstAttempt
        }
        delay(600L)
        return executeTileRequest(client, url)
    }

    private fun executeTileRequest(client: OkHttpClient, url: String): TileFetchOutcome {
        return runCatching {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", MapLibreNetworkConfig.USER_AGENT)
                .build()
            client.newCall(request).execute().use { response ->
                val code = response.code
                // Drain body cleanly so OkHttp commits successful payloads into filesDir/map_cache
                val bodyBytes = response.body?.bytes()
                when {
                    response.isSuccessful && (bodyBytes == null || bodyBytes.isNotEmpty() || code == 204) -> {
                        if (response.networkResponse == null && response.cacheResponse != null) {
                            TileFetchOutcome.OK_CACHE
                        } else {
                            TileFetchOutcome.OK_NETWORK
                        }
                    }
                    code == 404 || code == 204 -> TileFetchOutcome.EMPTY_404
                    else -> TileFetchOutcome.FAILED
                }
            }
        }.getOrElse {
            TileFetchOutcome.FAILED
        }
    }

    private fun failDownload(
        attemptId: Int,
        centerLat: Double,
        centerLon: Double,
        statusLabel: String,
        errorReason: String
    ) {
        if (attemptId != activeDownloadAttemptId) return
        activeDownloadAttemptId++
        activeDownloadJob = null
        cachingInProgress = false
        verifiedExistingCache = false
        val diskMb = runCatching {
            MapLibreNetworkConfig.getAutoCachedMapsSizeBytes(appContext) / (1024f * 1024f)
        }.getOrDefault(0f)
        _state.value = AutoCacheUiState(
            stage = AutoCacheStage.ERROR,
            progressPercent = 0,
            sizeMb = diskMb,
            centerLat = centerLat,
            centerLon = centerLon,
            statusLabelAr = statusLabel,
            errorReasonAr = errorReason
        )
    }

    private fun lonToTileX(lon: Double, zoom: Int): Int {
        val n = 1 shl zoom
        val x = floor((lon + 180.0) / 360.0 * n).toInt()
        return x.coerceIn(0, n - 1)
    }

    private fun latToTileY(lat: Double, zoom: Int): Int {
        val clampedLat = lat.coerceIn(-85.0511, 85.0511)
        val rad = Math.toRadians(clampedLat)
        val n = 1 shl zoom
        val y = floor((1.0 - ln(tan(rad) + 1.0 / cos(rad)) / PI) / 2.0 * n).toInt()
        return y.coerceIn(0, n - 1)
    }

    private enum class TileFetchOutcome {
        OK_NETWORK,
        OK_CACHE,
        EMPTY_404,
        FAILED
    }

    companion object {
        private const val TAG = "BaharOfflineCache"
        private const val PREFS_NAME = "bahar_auto_coastal_cache_v6"
        private const val KEY_LAST_LAT = "last_lat"
        private const val KEY_LAST_LON = "last_lon"
        private const val KEY_LAST_CACHE_TS = "last_cache_ts"
        private const val KEY_LAST_TILE_COUNT = "last_tile_count"
        private const val KEY_FIRST_RUN_SEEN = "first_run_prompt_seen"

        const val OPENFREEMAP_LIBERTY_STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"
        const val OPENFREEMAP_FIORD_STYLE_URL = "https://tiles.openfreemap.org/styles/fiord"
        private const val OPENFREEMAP_TILEJSON_URL = "https://tiles.openfreemap.org/planet"

        private const val AUTO_RADIUS_METERS = 30_000.0
        private const val RECACHE_THRESHOLD_METERS = 20_000.0
        private const val GENTLE_REQUEST_INTERVAL_MS = 335L // ~3 requests / second
        private const val PROGRESS_EMIT_STEP = 3L
        private const val MAX_TILES_PER_ZOOM = 240
        private const val MAX_TOTAL_PLAN_TILES = 1_100
        private const val MIN_VALID_CACHE_BYTES = 50_000L
    }
}
