package com.bahar.navigation.maps

import android.content.Context
import android.util.Log
import okhttp3.Cache
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import org.maplibre.android.MapLibre
import org.maplibre.android.module.http.HttpRequestUtil
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

object MapLibreNetworkConfig {
    private const val TAG = "BaharMapNetwork"
    const val USER_AGENT = "BaharMarineApp/1.5 (Android; OffshoreMarineNavigation)"
    private const val HTTP_CACHE_BYTES = 50L * 1024L * 1024L // 50 MB disk cache

    private val mapLibreInitialized = AtomicBoolean(false)
    private val okHttpConfigured = AtomicBoolean(false)

    @Volatile
    private var sharedClient: OkHttpClient? = null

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

        // 2. Attach modern OkHttpClient with disk cache, 15s timeouts, and User-Agent
        if (okHttpConfigured.compareAndSet(false, true)) {
            runCatching {
                val cacheDir = File(appContext.cacheDir, "maplibre_http_cache").apply {
                    if (!exists()) mkdirs()
                }
                val client = OkHttpClient.Builder()
                    .cache(Cache(cacheDir, HTTP_CACHE_BYTES))
                    .connectTimeout(15, TimeUnit.SECONDS)
                    .readTimeout(15, TimeUnit.SECONDS)
                    .writeTimeout(15, TimeUnit.SECONDS)
                    .retryOnConnectionFailure(true)
                    .addInterceptor(
                        Interceptor { chain ->
                            val original = chain.request()
                            val req = original.newBuilder()
                                .header("User-Agent", USER_AGENT)
                                .header("Accept-Language", "ar,en;q=0.8")
                                .build()
                            chain.proceed(req)
                        }
                    )
                    .build()

                sharedClient = client
                HttpRequestUtil.setOkHttpClient(client)
                Log.d(TAG, "OkHttpClient configured for MapLibre with 50MB disk cache & 15s timeouts")
            }.onFailure { err ->
                okHttpConfigured.set(false)
                Log.e(TAG, "Failed to configure HttpRequestUtil OkHttpClient: ${err.message}", err)
            }
        }
    }
}
