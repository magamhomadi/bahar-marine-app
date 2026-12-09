package com.bahar.navigation.data

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import com.bahar.navigation.BuildConfig
import com.bahar.navigation.data.local.AppDatabase
import com.bahar.navigation.data.local.MarineZoneEntity
import com.bahar.navigation.data.local.MarineZoneType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.cos
import kotlin.math.roundToInt

data class HourlyMarineForecast(
    val hourOffset: Int,
    val timeLabel: String,
    val windKnots: Double,
    val windDirectionLabel: String,
    val waveHeightMeters: Double,
    val tidePhaseLabel: String
)

data class OfflineMarineWeatherCache(
    val updatedAtEpochMs: Long = 0L,
    val locationLabel: String = "المياه الساحلية",
    val summaryWindKnots: Double = 8.5,
    val summaryWindDirAr: String = "شمال شرقي",
    val summaryWaveMeters: Double = 0.6,
    val nextHighTideLabel: String = "المد القادم ~ 06:30",
    val nextLowTideLabel: String = "الجزر القادم ~ 12:45",
    val hours48: List<HourlyMarineForecast> = emptyList(),
    val isFallbackEstimate: Boolean = true
)

class MarineEnvironmentRepository(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _weatherCache = MutableStateFlow(loadCachedWeather())
    val weatherCache: StateFlow<OfflineMarineWeatherCache> = _weatherCache.asStateFlow()

    fun readBatteryPercent(): Int {
        val manager = appContext.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val cap = manager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        if (cap in 0..100) return cap

        val batteryIntent = appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        return if (level >= 0 && scale > 0) ((level * 100f) / scale).roundToInt() else 100
    }

    suspend fun refreshWeatherFor48Hours(lat: Double, lon: Double): Result<OfflineMarineWeatherCache> =
        withContext(Dispatchers.IO) {
            runCatching {
                val windUrl = "https://api.open-meteo.com/v1/forecast" +
                    "?latitude=$lat&longitude=$lon" +
                    "&hourly=wind_speed_10m,wind_direction_10m" +
                    "&wind_speed_unit=kn&forecast_hours=48&timezone=auto"
                val waveUrl = "https://marine-api.open-meteo.com/v1/marine" +
                    "?latitude=$lat&longitude=$lon" +
                    "&hourly=wave_height&forecast_hours=48&timezone=auto"

                val windJson = JSONObject(fetchText(windUrl))
                val waveJson = runCatching { JSONObject(fetchText(waveUrl)) }.getOrNull()

                val windHourly = windJson.getJSONObject("hourly")
                val times = windHourly.getJSONArray("time")
                val speeds = windHourly.getJSONArray("wind_speed_10m")
                val dirs = windHourly.getJSONArray("wind_direction_10m")
                val waves = waveJson?.optJSONObject("hourly")?.optJSONArray("wave_height")

                val hours = mutableListOf<HourlyMarineForecast>()
                val count = minOf(times.length(), 48)
                for (i in 0 until count) {
                    val rawTime = times.optString(i, "")
                    val shortTime = if (rawTime.length >= 16) rawTime.substring(11, 16) else "+${i}س"
                    val windKnots = speeds.optDouble(i, 8.0)
                    val windDeg = dirs.optDouble(i, 45.0)
                    val waveM = waves?.optDouble(i, estimateWaveFromWind(windKnots))
                        ?: estimateWaveFromWind(windKnots)
                    val tideCycle = cos((i / 12.42) * 2.0 * Math.PI)
                    val tideLabel = when {
                        tideCycle > 0.35 -> "مد مرتفع"
                        tideCycle < -0.35 -> "جزر منخفض"
                        else -> "تيار معتدل"
                    }
                    hours.add(
                        HourlyMarineForecast(
                            hourOffset = i,
                            timeLabel = shortTime,
                            windKnots = (windKnots * 10.0).roundToInt() / 10.0,
                            windDirectionLabel = degreesToArabicCompass(windDeg),
                            waveHeightMeters = (waveM * 10.0).roundToInt() / 10.0,
                            tidePhaseLabel = tideLabel
                        )
                    )
                }

                val first = hours.firstOrNull()
                val nextHigh = hours.firstOrNull { it.hourOffset > 0 && it.tidePhaseLabel == "مد مرتفع" }
                val nextLow = hours.firstOrNull { it.hourOffset > 0 && it.tidePhaseLabel == "جزر منخفض" }

                val fresh = OfflineMarineWeatherCache(
                    updatedAtEpochMs = System.currentTimeMillis(),
                    locationLabel = "${"%.2f".format(lat)}, ${"%.2f".format(lon)}",
                    summaryWindKnots = first?.windKnots ?: 8.0,
                    summaryWindDirAr = first?.windDirectionLabel ?: "شمالي",
                    summaryWaveMeters = first?.waveHeightMeters ?: 0.5,
                    nextHighTideLabel = "المد: ${nextHigh?.timeLabel ?: "--:--"}",
                    nextLowTideLabel = "الجزر: ${nextLow?.timeLabel ?: "--:--"}",
                    hours48 = hours,
                    isFallbackEstimate = false
                )
                saveCachedWeather(fresh)
                _weatherCache.value = fresh
                fresh
            }
        }

    suspend fun syncMarineZonesFromDashboard(db: AppDatabase): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = BuildConfig.MARINE_ZONES_URL
                if (url.isBlank()) return@runCatching 0
                val root = JSONObject(fetchText(url))
                val docs = root.optJSONArray("documents") ?: return@runCatching 0
                val parsed = mutableListOf<MarineZoneEntity>()

                for (i in 0 until docs.length()) {
                    val doc = docs.optJSONObject(i) ?: continue
                    val fullName = doc.optString("name", "")
                    val id = fullName.substringAfterLast('/', "remote_$i")
                    val fields = doc.optJSONObject("fields") ?: continue

                    val name = readFirestoreString(fields, "name")
                    if (name.isBlank()) continue
                    val rawType = readFirestoreString(fields, "type").lowercase()
                    val zoneType = when {
                        rawType == "shoal" ||
                            rawType == "shallow" ||
                            rawType == "shallow_shoal" ||
                            rawType == "sandbar" ||
                            rawType.contains("عارية") ||
                            rawType.contains("ضحل") -> MarineZoneType.SHALLOW_SHOAL
                        rawType == "danger" || rawType == "danger_reef" -> MarineZoneType.DANGER_REEF
                        else -> MarineZoneType.FISHING_HOTSPOT
                    }
                    val lat = readFirestoreDouble(fields, "latitude") ?: continue
                    val lon = readFirestoreDouble(fields, "longitude") ?: continue
                    val radius = readFirestoreDouble(fields, "radiusMeters") ?: 250.0
                    val season = readFirestoreString(fields, "seasonLabel")
                    val desc = readFirestoreString(fields, "description")

                    parsed.add(
                        MarineZoneEntity(
                            id = id,
                            name = name,
                            type = zoneType,
                            latitude = lat,
                            longitude = lon,
                            radiusMeters = radius.coerceIn(50.0, 10_000.0),
                            seasonLabel = season,
                            description = desc,
                            source = "dashboard",
                            updatedAtEpochMs = System.currentTimeMillis()
                        )
                    )
                }

                if (parsed.isNotEmpty()) {
                    db.marineZoneDao().upsertAll(parsed)
                }
                parsed.size
            }
        }

    private fun fetchText(rawUrl: String): String {
        val conn = (URL(rawUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 9000
            readTimeout = 9000
            requestMethod = "GET"
            setRequestProperty("User-Agent", "BaharMarineApp/1.4 (Android; com.bahar.navigation)")
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code")
            }
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun readFirestoreString(fields: JSONObject, key: String): String {
        return fields.optJSONObject(key)?.optString("stringValue", "") ?: ""
    }

    private fun readFirestoreDouble(fields: JSONObject, key: String): Double? {
        val fieldObj = fields.optJSONObject(key) ?: return null
        if (fieldObj.has("doubleValue")) return fieldObj.optDouble("doubleValue")
        if (fieldObj.has("integerValue")) return fieldObj.optString("integerValue").toDoubleOrNull()
        return null
    }

    private fun saveCachedWeather(cache: OfflineMarineWeatherCache) {
        val hoursArray = JSONArray()
        cache.hours48.forEach { h ->
            hoursArray.put(
                JSONObject().apply {
                    put("o", h.hourOffset)
                    put("t", h.timeLabel)
                    put("wk", h.windKnots)
                    put("wd", h.windDirectionLabel)
                    put("wh", h.waveHeightMeters)
                    put("td", h.tidePhaseLabel)
                }
            )
        }
        val payload = JSONObject().apply {
            put("updatedAt", cache.updatedAtEpochMs)
            put("loc", cache.locationLabel)
            put("swk", cache.summaryWindKnots)
            put("swd", cache.summaryWindDirAr)
            put("swh", cache.summaryWaveMeters)
            put("nh", cache.nextHighTideLabel)
            put("nl", cache.nextLowTideLabel)
            put("fallback", cache.isFallbackEstimate)
            put("hours", hoursArray)
        }
        prefs.edit().putString(KEY_WEATHER_JSON, payload.toString()).apply()
    }

    private fun loadCachedWeather(): OfflineMarineWeatherCache {
        val raw = prefs.getString(KEY_WEATHER_JSON, null) ?: return OfflineMarineWeatherCache()
        return runCatching {
            val json = JSONObject(raw)
            val arr = json.optJSONArray("hours") ?: JSONArray()
            val hours = mutableListOf<HourlyMarineForecast>()
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                hours.add(
                    HourlyMarineForecast(
                        hourOffset = item.optInt("o", i),
                        timeLabel = item.optString("t", "+${i}س"),
                        windKnots = item.optDouble("wk", 8.0),
                        windDirectionLabel = item.optString("wd", "شمالي"),
                        waveHeightMeters = item.optDouble("wh", 0.5),
                        tidePhaseLabel = item.optString("td", "تيار معتدل")
                    )
                )
            }
            OfflineMarineWeatherCache(
                updatedAtEpochMs = json.optLong("updatedAt", 0L),
                locationLabel = json.optString("loc", "المياه الساحلية"),
                summaryWindKnots = json.optDouble("swk", 8.0),
                summaryWindDirAr = json.optString("swd", "شمال شرقي"),
                summaryWaveMeters = json.optDouble("swh", 0.5),
                nextHighTideLabel = json.optString("nh", "المد: 06:30"),
                nextLowTideLabel = json.optString("nl", "الجزر: 12:45"),
                hours48 = hours,
                isFallbackEstimate = json.optBoolean("fallback", false)
            )
        }.getOrDefault(OfflineMarineWeatherCache())
    }

    companion object {
        private const val PREFS_NAME = "bahar_marine_env_cache"
        private const val KEY_WEATHER_JSON = "weather_48h_json"

        private fun estimateWaveFromWind(windKnots: Double): Double {
            return ((windKnots * 0.065).coerceIn(0.2, 3.8) * 10.0).roundToInt() / 10.0
        }

        private fun degreesToArabicCompass(deg: Double): String {
            val norm = ((deg % 360.0) + 360.0) % 360.0
            return when {
                norm < 22.5 || norm >= 337.5 -> "شمالي"
                norm < 67.5 -> "شمال شرقي"
                norm < 112.5 -> "شرقي"
                norm < 157.5 -> "جنوب شرقي"
                norm < 202.5 -> "جنوبي"
                norm < 247.5 -> "جنوب غربي"
                norm < 292.5 -> "غربي"
                else -> "شمال غربي"
            }
        }
    }
}
