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
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt

data class HourlyMarineForecast(
    val hourOffset: Int,
    val timeLabel: String,
    val windKnots: Double,
    val windDirectionLabel: String,
    val waveHeightMeters: Double,
    val tidePhaseLabel: String,
    val isoTime: String = "",
    val windDirectionDeg: Int = 0,
    val waveDirectionLabel: String = "شمال شرقي",
    val waveDirectionDeg: Int = 0,
    val temperatureC: Double = 28.0,
    val visibilityKm: Double = 20.0,
    val hasFog: Boolean = false,
    val visibilityLabelAr: String = "صافية (20 كم)"
) {
    val isMarineHazard: Boolean
        get() = windKnots > 18.0 || waveHeightMeters > 1.5
}

data class OfflineMarineWeatherCache(
    val updatedAtEpochMs: Long = 0L,
    val locationLabel: String = "المياه الساحلية",
    val summaryWindKnots: Double = 8.5,
    val summaryWindDirAr: String = "شمال شرقي",
    val summaryWaveMeters: Double = 0.6,
    val nextHighTideLabel: String = "المد القادم ~ 06:30",
    val nextLowTideLabel: String = "الجزر القادم ~ 12:45",
    val hours48: List<HourlyMarineForecast> = emptyList(),
    val isFallbackEstimate: Boolean = true,
    val summaryWindDirDeg: Int = 45,
    val summaryWaveDirAr: String = "شمال شرقي",
    val summaryWaveDirDeg: Int = 45,
    val summaryTempC: Double = 28.0,
    val summaryVisibilityKm: Double = 20.0,
    val summaryHasFog: Boolean = false,
    val summaryVisibilityLabelAr: String = "صافية (20 كم)",
    val maxWind48Knots: Double = 8.5,
    val maxWave48Meters: Double = 0.6
) {
    fun resolveCurrentHour(nowMs: Long = System.currentTimeMillis()): HourlyMarineForecast? {
        if (hours48.isEmpty()) return null
        val hourPrefix = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH", Locale.US)
            .format(java.util.Date(nowMs))
        val exactMatch = hours48.firstOrNull { it.isoTime.startsWith(hourPrefix) }
        if (exactMatch != null) return exactMatch
        if (updatedAtEpochMs <= 0L) return hours48.firstOrNull()
        val elapsedHours = ((nowMs - updatedAtEpochMs) / 3_600_000L).toInt()
        return when {
            elapsedHours < 0 -> hours48.first()
            elapsedHours < hours48.size -> hours48[elapsedHours]
            else -> hours48.last()
        }
    }

    fun isCacheValid48h(nowMs: Long = System.currentTimeMillis()): Boolean {
        return !isFallbackEstimate &&
            updatedAtEpochMs > 0L &&
            hours48.isNotEmpty() &&
            (nowMs - updatedAtEpochMs) <= 48L * 3_600_000L
    }

    fun activeWindKnots(nowMs: Long = System.currentTimeMillis()): Double =
        resolveCurrentHour(nowMs)?.windKnots ?: summaryWindKnots

    fun activeWindDirAr(nowMs: Long = System.currentTimeMillis()): String =
        resolveCurrentHour(nowMs)?.windDirectionLabel ?: summaryWindDirAr

    fun activeWindDirDeg(nowMs: Long = System.currentTimeMillis()): Int =
        resolveCurrentHour(nowMs)?.windDirectionDeg ?: summaryWindDirDeg

    fun activeWaveMeters(nowMs: Long = System.currentTimeMillis()): Double =
        resolveCurrentHour(nowMs)?.waveHeightMeters ?: summaryWaveMeters

    fun activeWaveDirAr(nowMs: Long = System.currentTimeMillis()): String =
        resolveCurrentHour(nowMs)?.waveDirectionLabel ?: summaryWaveDirAr

    fun activeWaveDirDeg(nowMs: Long = System.currentTimeMillis()): Int =
        resolveCurrentHour(nowMs)?.waveDirectionDeg ?: summaryWaveDirDeg

    fun activeTempC(nowMs: Long = System.currentTimeMillis()): Double =
        resolveCurrentHour(nowMs)?.temperatureC ?: summaryTempC

    fun activeVisibilityKm(nowMs: Long = System.currentTimeMillis()): Double =
        resolveCurrentHour(nowMs)?.visibilityKm ?: summaryVisibilityKm

    fun activeHasFog(nowMs: Long = System.currentTimeMillis()): Boolean =
        resolveCurrentHour(nowMs)?.hasFog ?: summaryHasFog

    fun activeVisibilityLabelAr(nowMs: Long = System.currentTimeMillis()): String =
        resolveCurrentHour(nowMs)?.visibilityLabelAr ?: summaryVisibilityLabelAr

    fun isHazardActive(nowMs: Long = System.currentTimeMillis()): Boolean =
        activeWindKnots(nowMs) > 18.0 || activeWaveMeters(nowMs) > 1.5

    val isAnyHazardIn48h: Boolean
        get() = maxWind48Knots > 18.0 || maxWave48Meters > 1.5 || isHazardActive()
}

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
                val latParam = String.format(Locale.US, "%.4f", lat)
                val lonParam = String.format(Locale.US, "%.4f", lon)
                val forecastUrl = "https://api.open-meteo.com/v1/forecast" +
                    "?latitude=$latParam&longitude=$lonParam" +
                    "&hourly=wind_speed_10m,wind_direction_10m,temperature_2m,visibility,weather_code" +
                    "&wind_speed_unit=kn&forecast_hours=48&timezone=auto"
                val marineUrl = "https://marine-api.open-meteo.com/v1/marine" +
                    "?latitude=$latParam&longitude=$lonParam" +
                    "&hourly=wave_height,wave_direction" +
                    "&forecast_hours=48&timezone=auto"

                val forecastJson = JSONObject(fetchText(forecastUrl))
                val marineJson = runCatching { JSONObject(fetchText(marineUrl)) }.getOrNull()

                val forecastHourly = forecastJson.getJSONObject("hourly")
                val times = forecastHourly.getJSONArray("time")
                val speeds = forecastHourly.optJSONArray("wind_speed_10m")
                val windDirs = forecastHourly.optJSONArray("wind_direction_10m")
                val temps = forecastHourly.optJSONArray("temperature_2m")
                val visibilities = forecastHourly.optJSONArray("visibility")
                val weatherCodes = forecastHourly.optJSONArray("weather_code")

                val marineHourly = marineJson?.optJSONObject("hourly")
                val waves = marineHourly?.optJSONArray("wave_height")
                val waveDirs = marineHourly?.optJSONArray("wave_direction")

                val hours = mutableListOf<HourlyMarineForecast>()
                val count = minOf(times.length(), 48)
                for (i in 0 until count) {
                    val rawTime = times.optString(i, "")
                    val shortTime = if (rawTime.length >= 16) rawTime.substring(11, 16) else "+${i}س"
                    val windKnots = speeds.safeOptDouble(i, 8.0)
                    val windDegRaw = windDirs.safeOptDouble(i, 45.0)
                    val windDeg = (((windDegRaw % 360.0) + 360.0) % 360.0).roundToInt()

                    val waveM = waves.safeOptDouble(i, estimateWaveFromWind(windKnots))
                    val waveDegRaw = waveDirs.safeOptDouble(i, windDegRaw)
                    val waveDeg = (((waveDegRaw % 360.0) + 360.0) % 360.0).roundToInt()

                    val tempC = temps.safeOptDouble(i, 28.0)
                    val visMeters = visibilities.safeOptDouble(i, 20000.0).coerceAtLeast(0.0)
                    val visKm = ((visMeters / 1000.0) * 10.0).roundToInt() / 10.0
                    val wmoCode = weatherCodes.safeOptInt(i, 0)
                    val hasFog = wmoCode == 45 || wmoCode == 48 || visKm < 2.0
                    val visLabelAr = formatVisibilityLabelAr(visKm = visKm, wmoCode = wmoCode)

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
                            windDirectionLabel = degreesToArabicCompass(windDegRaw),
                            waveHeightMeters = (waveM * 10.0).roundToInt() / 10.0,
                            tidePhaseLabel = tideLabel,
                            isoTime = rawTime,
                            windDirectionDeg = windDeg,
                            waveDirectionLabel = degreesToArabicCompass(waveDegRaw),
                            waveDirectionDeg = waveDeg,
                            temperatureC = (tempC * 10.0).roundToInt() / 10.0,
                            visibilityKm = visKm,
                            hasFog = hasFog,
                            visibilityLabelAr = visLabelAr
                        )
                    )
                }

                val first = hours.firstOrNull()
                val nextHigh = hours.firstOrNull { it.hourOffset > 0 && it.tidePhaseLabel == "مد مرتفع" }
                val nextLow = hours.firstOrNull { it.hourOffset > 0 && it.tidePhaseLabel == "جزر منخفض" }
                val maxWind48 = hours.maxOfOrNull { it.windKnots } ?: (first?.windKnots ?: 8.0)
                val maxWave48 = hours.maxOfOrNull { it.waveHeightMeters } ?: (first?.waveHeightMeters ?: 0.5)

                val fresh = OfflineMarineWeatherCache(
                    updatedAtEpochMs = System.currentTimeMillis(),
                    locationLabel = String.format(Locale.US, "%.2f, %.2f", lat, lon),
                    summaryWindKnots = first?.windKnots ?: 8.0,
                    summaryWindDirAr = first?.windDirectionLabel ?: "شمالي",
                    summaryWaveMeters = first?.waveHeightMeters ?: 0.5,
                    nextHighTideLabel = "المد: ${nextHigh?.timeLabel ?: "--:--"}",
                    nextLowTideLabel = "الجزر: ${nextLow?.timeLabel ?: "--:--"}",
                    hours48 = hours,
                    isFallbackEstimate = false,
                    summaryWindDirDeg = first?.windDirectionDeg ?: 0,
                    summaryWaveDirAr = first?.waveDirectionLabel ?: "شمالي",
                    summaryWaveDirDeg = first?.waveDirectionDeg ?: 0,
                    summaryTempC = first?.temperatureC ?: 28.0,
                    summaryVisibilityKm = first?.visibilityKm ?: 20.0,
                    summaryHasFog = first?.hasFog ?: false,
                    summaryVisibilityLabelAr = first?.visibilityLabelAr ?: "صافية (20 كم)",
                    maxWind48Knots = maxWind48,
                    maxWave48Meters = maxWave48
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
            setRequestProperty("User-Agent", "BaharMarineApp/1.5 (Android; com.bahar.navigation)")
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code")
            }
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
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
                    put("iso", h.isoTime)
                    put("wk", h.windKnots)
                    put("wd", h.windDirectionLabel)
                    put("wdg", h.windDirectionDeg)
                    put("wh", h.waveHeightMeters)
                    put("wvd", h.waveDirectionLabel)
                    put("wvdg", h.waveDirectionDeg)
                    put("tmp", h.temperatureC)
                    put("vis", h.visibilityKm)
                    put("fog", h.hasFog)
                    put("visl", h.visibilityLabelAr)
                    put("td", h.tidePhaseLabel)
                }
            )
        }
        val payload = JSONObject().apply {
            put("updatedAt", cache.updatedAtEpochMs)
            put("loc", cache.locationLabel)
            put("swk", cache.summaryWindKnots)
            put("swd", cache.summaryWindDirAr)
            put("swdg", cache.summaryWindDirDeg)
            put("swh", cache.summaryWaveMeters)
            put("swvd", cache.summaryWaveDirAr)
            put("swvdg", cache.summaryWaveDirDeg)
            put("stmp", cache.summaryTempC)
            put("svis", cache.summaryVisibilityKm)
            put("sfog", cache.summaryHasFog)
            put("svisl", cache.summaryVisibilityLabelAr)
            put("mwk", cache.maxWind48Knots)
            put("mwh", cache.maxWave48Meters)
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
                val visKm = item.optDouble("vis", 20.0)
                val fog = item.optBoolean("fog", visKm < 2.0)
                hours.add(
                    HourlyMarineForecast(
                        hourOffset = item.optInt("o", i),
                        timeLabel = item.optString("t", "+${i}س"),
                        windKnots = item.optDouble("wk", 8.0),
                        windDirectionLabel = item.optString("wd", "شمالي"),
                        waveHeightMeters = item.optDouble("wh", 0.5),
                        tidePhaseLabel = item.optString("td", "تيار معتدل"),
                        isoTime = item.optString("iso", ""),
                        windDirectionDeg = item.optInt("wdg", 0),
                        waveDirectionLabel = item.optString("wvd", item.optString("wd", "شمالي")),
                        waveDirectionDeg = item.optInt("wvdg", item.optInt("wdg", 0)),
                        temperatureC = item.optDouble("tmp", 28.0),
                        visibilityKm = visKm,
                        hasFog = fog,
                        visibilityLabelAr = item.optString(
                            "visl",
                            formatVisibilityLabelAr(visKm = visKm, wmoCode = if (fog) 45 else 0)
                        )
                    )
                )
            }
            val first = hours.firstOrNull()
            val maxWind = json.optDouble(
                "mwk",
                hours.maxOfOrNull { it.windKnots } ?: json.optDouble("swk", 8.0)
            )
            val maxWave = json.optDouble(
                "mwh",
                hours.maxOfOrNull { it.waveHeightMeters } ?: json.optDouble("swh", 0.5)
            )
            val sumVisKm = json.optDouble("svis", first?.visibilityKm ?: 20.0)
            val sumFog = json.optBoolean("sfog", first?.hasFog ?: (sumVisKm < 2.0))

            OfflineMarineWeatherCache(
                updatedAtEpochMs = json.optLong("updatedAt", 0L),
                locationLabel = json.optString("loc", "المياه الساحلية"),
                summaryWindKnots = json.optDouble("swk", 8.0),
                summaryWindDirAr = json.optString("swd", "شمال شرقي"),
                summaryWaveMeters = json.optDouble("swh", 0.5),
                nextHighTideLabel = json.optString("nh", "المد: 06:30"),
                nextLowTideLabel = json.optString("nl", "الجزر: 12:45"),
                hours48 = hours,
                isFallbackEstimate = json.optBoolean("fallback", false),
                summaryWindDirDeg = json.optInt("swdg", first?.windDirectionDeg ?: 45),
                summaryWaveDirAr = json.optString("swvd", first?.waveDirectionLabel ?: "شمال شرقي"),
                summaryWaveDirDeg = json.optInt("swvdg", first?.waveDirectionDeg ?: 45),
                summaryTempC = json.optDouble("stmp", first?.temperatureC ?: 28.0),
                summaryVisibilityKm = sumVisKm,
                summaryHasFog = sumFog,
                summaryVisibilityLabelAr = json.optString(
                    "svisl",
                    first?.visibilityLabelAr ?: formatVisibilityLabelAr(sumVisKm, if (sumFog) 45 else 0)
                ),
                maxWind48Knots = maxWind,
                maxWave48Meters = maxWave
            )
        }.getOrDefault(OfflineMarineWeatherCache())
    }

    companion object {
        private const val PREFS_NAME = "bahar_marine_env_cache"
        private const val KEY_WEATHER_JSON = "weather_48h_json"

        private fun JSONArray?.safeOptDouble(index: Int, fallback: Double): Double {
            if (this == null || index < 0 || index >= length() || isNull(index)) return fallback
            val v = optDouble(index, fallback)
            return if (v.isNaN() || v.isInfinite()) fallback else v
        }

        private fun JSONArray?.safeOptInt(index: Int, fallback: Int): Int {
            if (this == null || index < 0 || index >= length() || isNull(index)) return fallback
            return optInt(index, fallback)
        }

        private fun estimateWaveFromWind(windKnots: Double): Double {
            return ((windKnots * 0.065).coerceIn(0.2, 3.8) * 10.0).roundToInt() / 10.0
        }

        private fun formatVisibilityLabelAr(visKm: Double, wmoCode: Int): String {
            return when {
                wmoCode == 45 || wmoCode == 48 || visKm < 1.0 ->
                    "ضباب كثيف (${String.format(Locale.US, "%.1f", visKm)} كم)"
                visKm < 4.0 ->
                    "رؤية محدودة / ضباب خفيف (${String.format(Locale.US, "%.1f", visKm)} كم)"
                visKm < 10.0 ->
                    "رؤية متوسطة (${String.format(Locale.US, "%.1f", visKm)} كم)"
                else ->
                    "صافية (${String.format(Locale.US, "%.0f", visKm)} كم)"
            }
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
