package com.bahar.navigation.data

import android.content.Context
import android.util.Log
import com.bahar.navigation.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.math.roundToLong

/**
 * Manages privacy-preserving anonymous catch reporting for marine abundance analytics.
 * 
 * Strict Privacy Guarantees:
 * - NEVER sends fisherman name, phone, device ID, track ID, or precise GPS coordinates.
 * - Fuzzes coordinates to a coarse geographic grid sector (~0.02° ≈ 2 km).
 * - User can opt-in or opt-out anytime from settings.
 */
object CatchInsightsManager {

    private const val TAG = "CatchInsightsManager"
    private const val PREFS_FILE = "bahar_app_settings"
    const val KEY_ANONYMOUS_INSIGHTS = "pref_anonymous_fish_insights_enabled"

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    fun isAnonymousContributionEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_ANONYMOUS_INSIGHTS, true)
    }

    fun setAnonymousContributionEnabled(context: Context, enabled: Boolean) {
        val prefs = context.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_ANONYMOUS_INSIGHTS, enabled).apply()
    }

    /**
     * Fuzzes exact coordinate to the nearest 0.02° grid line (~2.2 km),
     * completely obscuring the fisherman's secret fishing coordinates.
     */
    fun fuzzCoordinate(coord: Double): Double {
        val step = 0.02
        val snapped = Math.round(coord / step) * step
        return (snapped * 10000.0).roundToLong() / 10000.0
    }

    /**
     * Asynchronously uploads an anonymous catch report if enabled.
     */
    suspend fun reportCatchInsight(
        context: Context,
        lat: Double,
        lon: Double,
        fishType: String,
        abundance: String,
        fishingMethod: String? = null,
        windKnots: Double? = null,
        moonPhase: String? = null
    ): Boolean = withContext(Dispatchers.IO) {
        if (!isAnonymousContributionEnabled(context)) {
            Log.d(TAG, "Anonymous contribution disabled by user preference")
            return@withContext false
        }

        if (lat == 0.0 && lon == 0.0) {
            Log.d(TAG, "Skipping catch insight: invalid 0,0 coordinates")
            return@withContext false
        }

        val cleanFish = fishType.trim()
        if (cleanFish.isEmpty()) {
            return@withContext false
        }

        runCatching {
            val gridLat = fuzzCoordinate(lat)
            val gridLon = fuzzCoordinate(lon)
            val cal = Calendar.getInstance()
            val month = cal.get(Calendar.MONTH) + 1 // 1-12

            val resolvedMoon: String? = moonPhase?.trim()?.takeIf { it.isNotEmpty() } ?: runCatching {
                MoonSolunarEngine.calculateForDay(
                    dayOffset = 0,
                    epochMs = cal.timeInMillis,
                    longitudeDeg = lon
                ).phaseNameAr
            }.getOrNull()

            val cleanAbundance = abundance.trim().takeIf { it.isNotEmpty() } ?: "وفيرة"
            val randomDocSuffix = UUID.randomUUID().toString().replace("-", "").take(8)
            val docId = "ci_${System.currentTimeMillis()}_$randomDocSuffix"
            val docPath = "${BuildConfig.FIRESTORE_CATCH_INSIGHTS_DOC_PREFIX}/$docId"

            val fields = JSONObject().apply {
                put("gridLat", JSONObject().put("doubleValue", gridLat))
                put("gridLon", JSONObject().put("doubleValue", gridLon))
                put("fishType", JSONObject().put("stringValue", cleanFish.take(80)))
                put("abundance", JSONObject().put("stringValue", cleanAbundance.take(32)))
                put("month", JSONObject().put("integerValue", month.toString()))

                if (!fishingMethod.isNullOrBlank()) {
                    put("fishingMethod", JSONObject().put("stringValue", fishingMethod.trim().take(60)))
                }
                if (windKnots != null && windKnots.isFinite() && windKnots >= 0.0) {
                    put("windKnots", JSONObject().put("doubleValue", (windKnots * 10.0).roundToLong() / 10.0))
                }
                if (!resolvedMoon.isNullOrBlank()) {
                    put("moonPhase", JSONObject().put("stringValue", resolvedMoon.take(60)))
                }
            }

            val transforms = JSONArray().apply {
                put(
                    JSONObject().apply {
                        put("fieldPath", "createdAt")
                        put("setToServerValue", "REQUEST_TIME")
                    }
                )
            }

            val writeOp = JSONObject().apply {
                put(
                    "update",
                    JSONObject().apply {
                        put("name", docPath)
                        put("fields", fields)
                    }
                )
                put("updateTransforms", transforms)
                put("currentDocument", JSONObject().put("exists", false))
            }

            val payload = JSONObject().apply {
                put("writes", JSONArray().put(writeOp))
            }

            val reqBody = payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
            val req = Request.Builder()
                .url(BuildConfig.FIRESTORE_COMMIT_URL)
                .post(reqBody)
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    Log.i(TAG, "Anonymous catch insight successfully contributed: $cleanFish @ $gridLat, $gridLon")
                    true
                } else {
                    Log.w(TAG, "Failed to upload anonymous catch insight: HTTP ${resp.code}")
                    false
                }
            }
        }.getOrElse { ex ->
            Log.w(TAG, "Catch insight upload error (offline or network): ${ex.message}")
            false
        }
    }
}
