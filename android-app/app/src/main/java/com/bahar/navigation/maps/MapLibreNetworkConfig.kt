package com.bahar.navigation.maps

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import android.util.Log
import okhttp3.Cache
import okhttp3.Dispatcher
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import org.maplibre.android.MapLibre
import org.maplibre.android.module.http.HttpRequestUtil
import org.maplibre.android.offline.OfflineManager
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

object MapLibreNetworkConfig {
    private const val TAG = "BaharMapNetwork"
    const val USER_AGENT = "BaharMarineApp/1.5 (Android; OffshoreMarineNavigation)"
    private const val HTTP_CACHE_DIR_NAME = "map_cache"
    private const val HTTP_CACHE_BYTES = 800L * 1024L * 1024L // 800 MB persistent disk cache
    private const val AMBIENT_CACHE_BYTES = 500L * 1024L * 1024L // 500 MB MapLibre ambient cache
    private const val CACHE_MAX_AGE_SECONDS = 2_592_000L // 30 days
    private const val MIN_TILE_REQUEST_GAP_MS = 140L

    private val mapLibreInitialized = AtomicBoolean(false)
    private val ambientCacheConfigured = AtomicBoolean(false)
    private val okHttpConfigured = AtomicBoolean(false)
    private val tileThrottleLock = Any()

    @Volatile
    private var lastTileNetworkCallMs: Long = 0L

    @Volatile
    private var sharedClient: OkHttpClient? = null

    @Volatile
    private var sharedCache: Cache? = null

    fun ensureConfigured(context: Context) {
        val appContext = context.applicationContext

        // 1. Initialize MapLibre singleton once before any MapView or OfflineManager creation
        if (mapLibreInitialized.compareAndSet(false, true)) {
            runCatching {
                MapLibre.getInstance(appContext)
                Log.d(TAG, "MapLibre.getInstance initialized successfully")
            }.onFailure { err ->
                mapLibreInitialized.set(false)
                Log.e(TAG, "MapLibre.getInstance failed: ${err.message}", err)
            }
        }

        // 2. Raise MapLibre ambient cache ceiling to 500 MB so browsed areas are retained
        if (ambientCacheConfigured.compareAndSet(false, true)) {
            runCatching {
                OfflineManager.getInstance(appContext).setMaximumAmbientCacheSize(
                    AMBIENT_CACHE_BYTES,
                    object : OfflineManager.FileSourceCallback {
                        override fun onSuccess() {
                            Log.d(TAG, "MapLibre ambient cache size set to 500 MB")
                        }

                        override fun onError(message: String) {
                            Log.w(TAG, "Failed setting MapLibre ambient cache size: $message")
                        }
                    }
                )
            }.onFailure { err ->
                ambientCacheConfigured.set(false)
                Log.w(TAG, "setMaximumAmbientCacheSize failed: ${err.message}")
            }
        }

        // 3. Attach persistent 800 MB OkHttp disk cache in filesDir/map_cache with 30-day retention & offline fallback
        if (okHttpConfigured.compareAndSet(false, true)) {
            runCatching {
                val cacheDir = File(appContext.filesDir, HTTP_CACHE_DIR_NAME).apply {
                    if (!exists()) mkdirs()
                }
                val diskCache = Cache(cacheDir, HTTP_CACHE_BYTES)

                val dispatcher = Dispatcher().apply {
                    maxRequests = 12
                    maxRequestsPerHost = 4
                }

                val client = OkHttpClient.Builder()
                    .dispatcher(dispatcher)
                    .cache(diskCache)
                    .connectTimeout(15, TimeUnit.SECONDS)
                    .readTimeout(15, TimeUnit.SECONDS)
                    .writeTimeout(15, TimeUnit.SECONDS)
                    .retryOnConnectionFailure(true)
                    .addInterceptor(
                        Interceptor { chain ->
                            val original = chain.request()
                            val reqBuilder = original.newBuilder()
                                .header("User-Agent", USER_AGENT)
                                .header("Accept-Language", "ar,en;q=0.8")

                            if (!isNetworkAvailable(appContext)) {
                                val offlineReq = reqBuilder
                                    .removeHeader("Cache-Control")
                                    .header(
                                        "Cache-Control",
                                        "public, only-if-cached, max-stale=$CACHE_MAX_AGE_SECONDS"
                                    )
                                    .build()
                                return@Interceptor chain.proceed(offlineReq)
                            }

                            // When online, do not force only-if-cached so high-resolution tiles download freely from server
                            val onlineReq = reqBuilder
                                .removeHeader("Cache-Control")
                                .build()
                            try {
                                val resp = chain.proceed(onlineReq)
                                if (resp.isSuccessful) {
                                    resp
                                } else {
                                    // If server returns error, attempt fallback to cached tile
                                    val fallbackReq = reqBuilder
                                        .removeHeader("Cache-Control")
                                        .header(
                                            "Cache-Control",
                                            "public, only-if-cached, max-stale=$CACHE_MAX_AGE_SECONDS"
                                        )
                                        .build()
                                    val cachedResp = runCatching { chain.proceed(fallbackReq) }.getOrNull()
                                    if (cachedResp != null && cachedResp.isSuccessful) {
                                        resp.close()
                                        cachedResp
                                    } else {
                                        resp
                                    }
                                }
                            } catch (err: Exception) {
                                val fallbackReq = reqBuilder
                                    .removeHeader("Cache-Control")
                                    .header(
                                        "Cache-Control",
                                        "public, only-if-cached, max-stale=$CACHE_MAX_AGE_SECONDS"
                                    )
                                    .build()
                                chain.proceed(fallbackReq)
                            }
                        }
                    )
                    .addNetworkInterceptor(
                        Interceptor { chain ->
                            val request = chain.request().newBuilder()
                                .header("User-Agent", USER_AGENT)
                                .build()
                            val host = request.url.host.lowercase()
                            if (host.contains("openstreetmap.org") ||
                                host.contains("openfreemap.org") ||
                                host.contains("openseamap.org")
                            ) {
                                throttleTileRequest()
                            }
                            val response = chain.proceed(request)
                            if (response.isSuccessful) {
                                response.newBuilder()
                                    .removeHeader("Pragma")
                                    .removeHeader("Expires")
                                    .header("Cache-Control", "public, max-age=$CACHE_MAX_AGE_SECONDS")
                                    .build()
                            } else {
                                response
                            }
                        }
                    )
                    .build()

                sharedCache = diskCache
                sharedClient = client
                HttpRequestUtil.setOkHttpClient(client)
                Log.d(TAG, "OkHttpClient configured with 800MB persistent map_cache & 30-day tile retention")
            }.onFailure { err ->
                okHttpConfigured.set(false)
                Log.e(TAG, "Failed to configure HttpRequestUtil OkHttpClient: ${err.message}", err)
            }
        }
    }

    fun getOkHttpClient(context: Context): OkHttpClient? {
        ensureConfigured(context)
        return sharedClient
    }

    fun getAutoCachedMapsSizeBytes(context: Context, explicitOfflineRegionBytes: Long = 0L): Long {
        val appContext = context.applicationContext
        runCatching { sharedCache?.flush() }
        val dirBytes = directorySizeBytes(File(appContext.filesDir, HTTP_CACHE_DIR_NAME))
        val reportedCacheBytes = runCatching { sharedCache?.size() }.getOrNull() ?: 0L
        val httpCacheBytes = maxOf(dirBytes, reportedCacheBytes)

        val offlineDbBytes = listOf(
            File(appContext.filesDir, "mbgl-offline.db"),
            File(appContext.filesDir, "mbgl-offline.db-wal"),
            File(appContext.filesDir, "mbgl-offline.db-shm")
        ).sumOf { if (it.exists()) it.length() else 0L }

        val ambientBytes = (offlineDbBytes - explicitOfflineRegionBytes.coerceAtLeast(0L)).coerceAtLeast(0L)
        return httpCacheBytes + ambientBytes
    }

    fun getImportedChartsSizeBytes(context: Context): Long {
        val appContext = context.applicationContext
        val mapsDir = File(appContext.filesDir, "maps")
        val chartsDir = File(appContext.filesDir, "charts")
        val seenNames = mutableSetOf<String>()
        var total = 0L
        for (dir in listOf(mapsDir, chartsDir)) {
            if (!dir.exists()) continue
            val files = dir.listFiles() ?: continue
            for (file in files) {
                if (file.isFile &&
                    !file.name.endsWith(".part") &&
                    !file.name.endsWith(".tmp") &&
                    seenNames.add(file.name)
                ) {
                    total += file.length()
                }
            }
        }
        return total
    }

    fun getTotalOfflineCacheSizeBytes(context: Context, explicitOfflineRegionBytes: Long = 0L): Long {
        return getAutoCachedMapsSizeBytes(context, explicitOfflineRegionBytes) +
            getImportedChartsSizeBytes(context)
    }

    fun clearAutoCachedMaps(context: Context, onComplete: () -> Unit) {
        val appContext = context.applicationContext
        val mainHandler = Handler(Looper.getMainLooper())

        Thread {
            runCatching {
                sharedCache?.evictAll()
            }.onFailure { err ->
                Log.w(TAG, "Failed evicting OkHttp map_cache: ${err.message}")
            }

            runCatching {
                val dir = File(appContext.filesDir, HTTP_CACHE_DIR_NAME)
                if (dir.exists()) {
                    dir.listFiles()?.forEach { child ->
                        if (child.name != "journal") {
                            child.deleteRecursively()
                        }
                    }
                }
            }

            mainHandler.post {
                runCatching {
                    val offlineManager = OfflineManager.getInstance(appContext)
                    offlineManager.clearAmbientCache(object : OfflineManager.FileSourceCallback {
                        override fun onSuccess() {
                            offlineManager.packDatabase(object : OfflineManager.FileSourceCallback {
                                override fun onSuccess() {
                                    mainHandler.post(onComplete)
                                }

                                override fun onError(message: String) {
                                    Log.w(TAG, "packDatabase after clearAmbientCache warning: $message")
                                    mainHandler.post(onComplete)
                                }
                            })
                        }

                        override fun onError(message: String) {
                            Log.w(TAG, "clearAmbientCache error: $message")
                            mainHandler.post(onComplete)
                        }
                    })
                }.onFailure {
                    mainHandler.post(onComplete)
                }
            }
        }.start()
    }

    private fun isNetworkAvailable(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun directorySizeBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    private fun throttleTileRequest() {
        var waitMs = 0L
        synchronized(tileThrottleLock) {
            val now = System.currentTimeMillis()
            val elapsed = now - lastTileNetworkCallMs
            if (elapsed < MIN_TILE_REQUEST_GAP_MS) {
                waitMs = MIN_TILE_REQUEST_GAP_MS - elapsed
                lastTileNetworkCallMs = now + waitMs
            } else {
                lastTileNetworkCallMs = now
            }
        }
        if (waitMs > 0L) {
            runCatching { Thread.sleep(waitMs) }
        }
    }
}
