package com.bahar.navigation.data

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import com.bahar.navigation.BuildConfig
import com.bahar.navigation.data.local.AppDatabase
import com.bahar.navigation.data.local.MarineZoneEntity
import com.bahar.navigation.data.local.MarineZoneType
import com.bahar.navigation.location.OfflineGpsEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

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
    val visibilityLabelAr: String = "صافية (20 كم)",
    val weatherCode: Int = 0,
    val precipitationProbability: Int = 0,
    val rainMm: Double = 0.0,
    val windGustsKnots: Double = 0.0,
    val surfacePressureHpa: Double = 1013.0,
    val wavePeriodSeconds: Double = 5.0
) {
    val isThunderstorm: Boolean
        get() = weatherCode == 95 || weatherCode == 96 || weatherCode == 99

    val isHeavyRain: Boolean
        get() = weatherCode == 65 ||
            weatherCode == 67 ||
            weatherCode == 82 ||
            rainMm >= 4.0 ||
            (rainMm >= 2.0 && precipitationProbability >= 70)

    val isRainAlertCandidate: Boolean
        get() = weatherCode in 51..67 ||
            weatherCode in 80..82 ||
            rainMm >= 0.2 ||
            precipitationProbability >= 35

    val isSevereGust: Boolean
        get() = windGustsKnots > 22.0

    val isMarineHazard: Boolean
        get() = windKnots > 18.0 ||
            waveHeightMeters > 1.5 ||
            isThunderstorm ||
            isHeavyRain ||
            isSevereGust

    val weatherDescriptionAr: String
        get() = MarineEnvironmentRepository.wmoCodeToArabicLabel(weatherCode)
}

enum class MarineSafetyRating(val labelAr: String) {
    SAFE("آمن للإبحار"),
    CAUTION("حذر"),
    DANGER("خطر")
}

data class MarineDayPeriodSummary(
    val labelAr: String,
    val windKnots: Double,
    val maxWindKnots: Double,
    val windDirectionLabel: String,
    val windDirectionDeg: Int,
    val windGustsKnots: Double,
    val waveHeightMeters: Double,
    val wavePeriodSeconds: Double,
    val precipitationProbability: Int,
    val rainMm: Double,
    val weatherCode: Int,
    val weatherDescriptionAr: String,
    val hasStorm: Boolean,
    val visibilityKm: Double,
    val visibilityLabelAr: String,
    val temperatureC: Double,
    val rating: MarineSafetyRating
)

data class DailyMarineForecast(
    val dayOffset: Int,
    val dateIso: String,
    val dayTitleAr: String,
    val dateShortLabel: String,
    val maxWindKnots: Double,
    val avgWindKnots: Double,
    val windDirectionLabel: String,
    val windDirectionDeg: Int,
    val maxGustKnots: Double,
    val maxWaveMeters: Double,
    val avgWavePeriodSeconds: Double,
    val maxPrecipProbability: Int,
    val totalRainMm: Double,
    val hasThunderstorm: Boolean,
    val minVisibilityKm: Double,
    val visibilityLabelAr: String,
    val minTempC: Double,
    val maxTempC: Double,
    val rating: MarineSafetyRating,
    val ratingSummaryAr: String,
    val morning: MarineDayPeriodSummary,
    val evening: MarineDayPeriodSummary,
    val hourlyItems: List<HourlyMarineForecast>
)

data class StormWeatherSummary(
    val has24hRedWarning: Boolean = false,
    val warningTitleAr: String = "",
    val warningBannerTextAr: String = "",
    val nearestStormOrRainHour: HourlyMarineForecast? = null,
    val nearestThunderstormHour: HourlyMarineForecast? = null,
    val nearestRainHour: HourlyMarineForecast? = null,
    val nearestStrongGustHour: HourlyMarineForecast? = null,
    val currentPressureHpa: Double = 1013.0,
    val minPressure48Hpa: Double = 1013.0,
    val pressureDropHpa: Double = 0.0,
    val hasPressureDropAlert: Boolean = false,
    val maxGust24Knots: Double = 0.0,
    val maxGust48Knots: Double = 0.0,
    val maxPrecipProb48: Int = 0,
    val maxRainMm48: Double = 0.0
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
    val isFallbackEstimate: Boolean = true,
    val summaryWindDirDeg: Int = 45,
    val summaryWaveDirAr: String = "شمال شرقي",
    val summaryWaveDirDeg: Int = 45,
    val summaryTempC: Double = 28.0,
    val summaryVisibilityKm: Double = 20.0,
    val summaryHasFog: Boolean = false,
    val summaryVisibilityLabelAr: String = "صافية (20 كم)",
    val maxWind48Knots: Double = 8.5,
    val maxWave48Meters: Double = 0.6,
    val summaryWindGustsKnots: Double = 10.0,
    val summaryPrecipProb: Int = 0,
    val summaryRainMm: Double = 0.0,
    val summaryPressureHpa: Double = 1013.0,
    val summaryWeatherCode: Int = 0,
    val maxGust48Knots: Double = 10.0,
    val maxPrecipProb48: Int = 0,
    val minPressure48Hpa: Double = 1013.0,
    val hours5Days: List<HourlyMarineForecast> = hours48
) {
    private fun activeHourlySeries(): List<HourlyMarineForecast> =
        hours5Days.ifEmpty { hours48 }

    fun resolveCurrentHourIndex(nowMs: Long = System.currentTimeMillis()): Int {
        val series = activeHourlySeries()
        if (series.isEmpty()) return -1
        val hourPrefix = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH", Locale.US)
            .format(java.util.Date(nowMs))
        val exactIdx = series.indexOfFirst { it.isoTime.startsWith(hourPrefix) }
        if (exactIdx >= 0) return exactIdx
        if (updatedAtEpochMs <= 0L) return 0
        val elapsedHours = ((nowMs - updatedAtEpochMs) / 3_600_000L).toInt()
        return elapsedHours.coerceIn(0, series.lastIndex)
    }

    fun resolveCurrentHour(nowMs: Long = System.currentTimeMillis()): HourlyMarineForecast? {
        val series = activeHourlySeries()
        val idx = resolveCurrentHourIndex(nowMs)
        return if (idx in series.indices) series[idx] else null
    }

    fun isCacheValid48h(nowMs: Long = System.currentTimeMillis()): Boolean {
        return !isFallbackEstimate &&
            updatedAtEpochMs > 0L &&
            activeHourlySeries().isNotEmpty() &&
            (nowMs - updatedAtEpochMs) <= 48L * 3_600_000L
    }

    fun isCacheValid5Days(nowMs: Long = System.currentTimeMillis()): Boolean {
        return !isFallbackEstimate &&
            updatedAtEpochMs > 0L &&
            hours5Days.size >= 72 &&
            (nowMs - updatedAtEpochMs) <= 12L * 3_600_000L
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

    fun activeWindGustsKnots(nowMs: Long = System.currentTimeMillis()): Double =
        resolveCurrentHour(nowMs)?.windGustsKnots ?: summaryWindGustsKnots

    fun activePressureHpa(nowMs: Long = System.currentTimeMillis()): Double =
        resolveCurrentHour(nowMs)?.surfacePressureHpa ?: summaryPressureHpa

    fun activePrecipProb(nowMs: Long = System.currentTimeMillis()): Int =
        resolveCurrentHour(nowMs)?.precipitationProbability ?: summaryPrecipProb

    fun activeRainMm(nowMs: Long = System.currentTimeMillis()): Double =
        resolveCurrentHour(nowMs)?.rainMm ?: summaryRainMm

    fun isHazardActive(nowMs: Long = System.currentTimeMillis()): Boolean {
        val current = resolveCurrentHour(nowMs)
        return if (current != null) {
            current.isMarineHazard
        } else {
            summaryWindKnots > 18.0 || summaryWaveMeters > 1.5 || summaryWindGustsKnots > 22.0
        }
    }

    val isAnyHazardIn48h: Boolean
        get() = maxWind48Knots > 18.0 || maxWave48Meters > 1.5 || maxGust48Knots > 22.0 || isHazardActive()

    fun analyzeStormAndRainAlerts(nowMs: Long = System.currentTimeMillis()): StormWeatherSummary {
        if (hours48.isEmpty()) {
            return StormWeatherSummary(
                currentPressureHpa = summaryPressureHpa,
                minPressure48Hpa = minPressure48Hpa,
                maxGust48Knots = maxGust48Knots,
                maxPrecipProb48 = maxPrecipProb48
            )
        }
        val startIdx = resolveCurrentHourIndex(nowMs).coerceAtLeast(0)
        val upcoming48 = hours48.drop(startIdx)
        val upcoming24 = upcoming48.take(24)

        val thunder24 = upcoming24.firstOrNull { it.isThunderstorm }
        val heavyRain24 = upcoming24.firstOrNull { it.isHeavyRain }
        val gust24 = upcoming24.firstOrNull { it.isSevereGust }
        val maxGust24 = upcoming24.maxOfOrNull { it.windGustsKnots } ?: 0.0

        val has24hRed = !isFallbackEstimate &&
            (thunder24 != null || heavyRain24 != null || gust24 != null)

        val warningParts = mutableListOf<String>()
        if (thunder24 != null) {
            warningParts.add("عاصفة رعدية متوقعة الساعة ${thunder24.timeLabel}")
        }
        if (heavyRain24 != null) {
            warningParts.add(
                "أمطار غزيرة (${String.format(Locale.US, "%.1f", heavyRain24.rainMm)} ملم) الساعة ${heavyRain24.timeLabel}"
            )
        }
        if (gust24 != null) {
            warningParts.add(
                "هبات رياح عنيفة تصل ${String.format(Locale.US, "%.0f", maxGust24)} عقدة الساعة ${gust24.timeLabel}"
            )
        }

        val nearestThunder = upcoming48.firstOrNull { it.isThunderstorm }
        val nearestRain = upcoming48.firstOrNull { it.isRainAlertCandidate }
        val nearestGust = upcoming48.firstOrNull { it.isSevereGust }
        val nearestAny = upcoming48.firstOrNull {
            it.isThunderstorm || it.isRainAlertCandidate || it.isSevereGust
        }

        val currentP = upcoming48.firstOrNull()?.surfacePressureHpa ?: summaryPressureHpa
        val minP48 = upcoming48.minOfOrNull { it.surfacePressureHpa } ?: currentP
        val dropP = (currentP - minP48).coerceAtLeast(0.0)
        val hasPressureDrop = !isFallbackEstimate && (minP48 < 1005.0 || dropP >= 3.5)

        val maxGust48 = upcoming48.maxOfOrNull { it.windGustsKnots } ?: maxGust48Knots
        val maxProb48 = upcoming48.maxOfOrNull { it.precipitationProbability } ?: maxPrecipProb48
        val maxRain48 = upcoming48.maxOfOrNull { it.rainMm } ?: 0.0

        return StormWeatherSummary(
            has24hRedWarning = has24hRed,
            warningTitleAr = if (thunder24 != null) {
                "⛈️ تحذير عاصفة رعدية خلال 24 ساعة"
            } else if (heavyRain24 != null) {
                "🌧️ تحذير أمطار غزيرة خلال 24 ساعة"
            } else if (gust24 != null) {
                "💨 تحذير هبات رياح تتجاوز 22 عقدة"
            } else {
                ""
            },
            warningBannerTextAr = warningParts.joinToString(" · "),
            nearestStormOrRainHour = nearestAny,
            nearestThunderstormHour = nearestThunder,
            nearestRainHour = nearestRain,
            nearestStrongGustHour = nearestGust,
            currentPressureHpa = currentP,
            minPressure48Hpa = minP48,
            pressureDropHpa = (dropP * 10.0).roundToInt() / 10.0,
            hasPressureDropAlert = hasPressureDrop,
            maxGust24Knots = (maxGust24 * 10.0).roundToInt() / 10.0,
            maxGust48Knots = (maxGust48 * 10.0).roundToInt() / 10.0,
            maxPrecipProb48 = maxProb48,
            maxRainMm48 = (maxRain48 * 10.0).roundToInt() / 10.0
        )
    }

    fun build5DayForecast(nowMs: Long = System.currentTimeMillis()): List<DailyMarineForecast> {
        val series = activeHourlySeries()
        if (series.isEmpty()) return emptyList()

        val startIdx = resolveCurrentHourIndex(nowMs).coerceAtLeast(0)
        val todayPrefix = if (startIdx in series.indices && series[startIdx].isoTime.length >= 10) {
            series[startIdx].isoTime.substring(0, 10)
        } else {
            java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(java.util.Date(nowMs))
        }

        val groupedByDate = linkedMapOf<String, MutableList<HourlyMarineForecast>>()
        for (item in series) {
            val dateKey = if (item.isoTime.length >= 10) item.isoTime.substring(0, 10) else "day_${item.hourOffset / 24}"
            if (dateKey >= todayPrefix || groupedByDate.isEmpty()) {
                val bucket = groupedByDate.getOrPut(dateKey) { mutableListOf() }
                bucket.add(item)
            }
        }
        val selectedDays = groupedByDate.entries.take(5)
        val parser = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val shortFmt = java.text.SimpleDateFormat("dd/MM", Locale.US)
        val cal = java.util.Calendar.getInstance()

        return selectedDays.mapIndexed { dayIndex, (dateKey, dayHours) ->
            val parsedDate = runCatching { parser.parse(dateKey) }.getOrNull()
            val weekdayAr = if (parsedDate != null) {
                cal.time = parsedDate
                when (cal.get(java.util.Calendar.DAY_OF_WEEK)) {
                    java.util.Calendar.SUNDAY -> "الأحد"
                    java.util.Calendar.MONDAY -> "الإثنين"
                    java.util.Calendar.TUESDAY -> "الثلاثاء"
                    java.util.Calendar.WEDNESDAY -> "الأربعاء"
                    java.util.Calendar.THURSDAY -> "الخميس"
                    java.util.Calendar.FRIDAY -> "الجمعة"
                    java.util.Calendar.SATURDAY -> "السبت"
                    else -> dateKey
                }
            } else {
                "اليوم ${dayIndex + 1}"
            }
            val dateShort = if (parsedDate != null) shortFmt.format(parsedDate) else ""
            val dayTitle = when (dayIndex) {
                0 -> "اليوم ($weekdayAr)"
                1 -> "غداً ($weekdayAr)"
                else -> weekdayAr
            }

            val morningSlice = dayHours.filter { h ->
                val hh = h.isoTime.drop(11).take(2).toIntOrNull() ?: (h.hourOffset % 24)
                hh in 5..12
            }.ifEmpty { dayHours.take((dayHours.size / 2).coerceAtLeast(1)) }

            val eveningSlice = dayHours.filter { h ->
                val hh = h.isoTime.drop(11).take(2).toIntOrNull() ?: (h.hourOffset % 24)
                hh in 13..22
            }.ifEmpty { dayHours.drop((dayHours.size / 2).coerceAtLeast(1)).ifEmpty { dayHours } }

            val morningSummary = summarizeDayPeriod("صباحاً (5ص–12م)", morningSlice)
            val eveningSummary = summarizeDayPeriod("مساءً (1م–10م)", eveningSlice)

            val maxWind = dayHours.maxOfOrNull { it.windKnots } ?: 0.0
            val avgWind = (dayHours.map { it.windKnots }.average() * 10.0).roundToInt() / 10.0
            val peakHour = dayHours.maxByOrNull { it.windKnots } ?: dayHours.first()
            val maxGust = dayHours.maxOfOrNull { it.windGustsKnots } ?: maxWind
            val maxWave = dayHours.maxOfOrNull { it.waveHeightMeters } ?: 0.0
            val avgPeriod = (dayHours.map { it.wavePeriodSeconds }.average() * 10.0).roundToInt() / 10.0
            val maxProb = dayHours.maxOfOrNull { it.precipitationProbability } ?: 0
            val totalRain = (dayHours.sumOf { it.rainMm } * 10.0).roundToInt() / 10.0
            val hasStorm = dayHours.any { it.isThunderstorm }
            val minVis = dayHours.minOfOrNull { it.visibilityKm } ?: 20.0
            val minVisHour = dayHours.minByOrNull { it.visibilityKm } ?: dayHours.first()
            val minTemp = dayHours.minOfOrNull { it.temperatureC } ?: 25.0
            val maxTemp = dayHours.maxOfOrNull { it.temperatureC } ?: 30.0

            val dayRating = evaluateMarineSafety(
                maxWindKnots = maxWind,
                maxGustKnots = maxGust,
                maxWaveMeters = maxWave,
                hasStorm = hasStorm,
                maxPrecipProb = maxProb,
                rainMm = dayHours.maxOfOrNull { it.rainMm } ?: 0.0,
                minVisKm = minVis,
                hasFog = dayHours.any { it.hasFog }
            )

            val ratingReason = when (dayRating) {
                MarineSafetyRating.DANGER -> buildString {
                    if (hasStorm) append("عواصف رعدية")
                    if (maxGust > 22.0) {
                        if (isNotEmpty()) append(" · ")
                        append("هبات ${String.format(Locale.US, "%.0f", maxGust)} عقدة")
                    }
                    if (maxWind > 18.0) {
                        if (isNotEmpty()) append(" · ")
                        append("رياح ${String.format(Locale.US, "%.0f", maxWind)} عقدة")
                    }
                    if (maxWave > 1.5) {
                        if (isNotEmpty()) append(" · ")
                        append("موج ${String.format(Locale.US, "%.1f", maxWave)} م")
                    }
                    if (minVis < 1.5) {
                        if (isNotEmpty()) append(" · ")
                        append("ضباب/رؤية منخفضة")
                    }
                    if (isEmpty()) append("أمطار غزيرة أو اضطراب بحري شديد")
                }
                MarineSafetyRating.CAUTION -> buildString {
                    if (maxWind >= 12.0) append("رياح نشطة حتى ${String.format(Locale.US, "%.0f", maxWind)} عقدة")
                    if (maxWave >= 1.0) {
                        if (isNotEmpty()) append(" · ")
                        append("موج يصل ${String.format(Locale.US, "%.1f", maxWave)} م")
                    }
                    if (maxGust >= 16.0) {
                        if (isNotEmpty()) append(" · ")
                        append("هبّات ${String.format(Locale.US, "%.0f", maxGust)} عقدة")
                    }
                    if (maxProb >= 45 || totalRain >= 0.5) {
                        if (isNotEmpty()) append(" · ")
                        append("احتمال أمطار $maxProb%")
                    }
                    if (minVis < 6.0) {
                        if (isNotEmpty()) append(" · ")
                        append("رؤية ${String.format(Locale.US, "%.1f", minVis)} كم")
                    }
                }.ifBlank { "حالة بحر متوسطة — التزم الحذر" }
                MarineSafetyRating.SAFE -> "أجواء هادئة ومستقرة — ملائمة للإبحار والصيد"
            }

            DailyMarineForecast(
                dayOffset = dayIndex,
                dateIso = dateKey,
                dayTitleAr = dayTitle,
                dateShortLabel = dateShort,
                maxWindKnots = (maxWind * 10.0).roundToInt() / 10.0,
                avgWindKnots = avgWind,
                windDirectionLabel = peakHour.windDirectionLabel,
                windDirectionDeg = peakHour.windDirectionDeg,
                maxGustKnots = (maxGust * 10.0).roundToInt() / 10.0,
                maxWaveMeters = (maxWave * 10.0).roundToInt() / 10.0,
                avgWavePeriodSeconds = avgPeriod,
                maxPrecipProbability = maxProb,
                totalRainMm = totalRain,
                hasThunderstorm = hasStorm,
                minVisibilityKm = minVis,
                visibilityLabelAr = minVisHour.visibilityLabelAr,
                minTempC = minTemp,
                maxTempC = maxTemp,
                rating = dayRating,
                ratingSummaryAr = ratingReason,
                morning = morningSummary,
                evening = eveningSummary,
                hourlyItems = dayHours
            )
        }
    }

    private fun summarizeDayPeriod(labelAr: String, slice: List<HourlyMarineForecast>): MarineDayPeriodSummary {
        val avgWind = (slice.map { it.windKnots }.average() * 10.0).roundToInt() / 10.0
        val maxWind = (slice.maxOf { it.windKnots } * 10.0).roundToInt() / 10.0
        val peakWindHour = slice.maxByOrNull { it.windKnots } ?: slice.first()
        val maxGust = (slice.maxOf { it.windGustsKnots } * 10.0).roundToInt() / 10.0
        val maxWave = (slice.maxOf { it.waveHeightMeters } * 10.0).roundToInt() / 10.0
        val avgPeriod = (slice.map { it.wavePeriodSeconds }.average() * 10.0).roundToInt() / 10.0
        val maxProb = slice.maxOf { it.precipitationProbability }
        val totalRain = (slice.sumOf { it.rainMm } * 10.0).roundToInt() / 10.0
        val worstWeatherHour = slice.maxByOrNull { it.weatherCode } ?: slice.first()
        val hasStorm = slice.any { it.isThunderstorm }
        val minVis = slice.minOf { it.visibilityKm }
        val minVisHour = slice.minByOrNull { it.visibilityKm } ?: slice.first()
        val avgTemp = (slice.map { it.temperatureC }.average() * 10.0).roundToInt() / 10.0
        val rating = evaluateMarineSafety(
            maxWindKnots = maxWind,
            maxGustKnots = maxGust,
            maxWaveMeters = maxWave,
            hasStorm = hasStorm,
            maxPrecipProb = maxProb,
            rainMm = slice.maxOf { it.rainMm },
            minVisKm = minVis,
            hasFog = slice.any { it.hasFog }
        )
        return MarineDayPeriodSummary(
            labelAr = labelAr,
            windKnots = avgWind,
            maxWindKnots = maxWind,
            windDirectionLabel = peakWindHour.windDirectionLabel,
            windDirectionDeg = peakWindHour.windDirectionDeg,
            windGustsKnots = maxGust,
            waveHeightMeters = maxWave,
            wavePeriodSeconds = avgPeriod,
            precipitationProbability = maxProb,
            rainMm = totalRain,
            weatherCode = worstWeatherHour.weatherCode,
            weatherDescriptionAr = worstWeatherHour.weatherDescriptionAr,
            hasStorm = hasStorm,
            visibilityKm = minVis,
            visibilityLabelAr = minVisHour.visibilityLabelAr,
            temperatureC = avgTemp,
            rating = rating
        )
    }

    private fun evaluateMarineSafety(
        maxWindKnots: Double,
        maxGustKnots: Double,
        maxWaveMeters: Double,
        hasStorm: Boolean,
        maxPrecipProb: Int,
        rainMm: Double,
        minVisKm: Double,
        hasFog: Boolean
    ): MarineSafetyRating {
        return when {
            hasStorm ||
                rainMm >= 4.0 ||
                maxGustKnots > 22.0 ||
                maxWindKnots > 18.0 ||
                maxWaveMeters > 1.5 ||
                minVisKm < 1.5 ||
                hasFog -> MarineSafetyRating.DANGER
            maxWindKnots >= 12.0 ||
                maxGustKnots >= 16.0 ||
                maxWaveMeters >= 1.0 ||
                maxPrecipProb >= 45 ||
                rainMm >= 0.5 ||
                minVisKm < 6.0 -> MarineSafetyRating.CAUTION
            else -> MarineSafetyRating.SAFE
        }
    }
}

class MarineEnvironmentRepository(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _weatherCache = MutableStateFlow(loadCachedWeather())
    val weatherCache: StateFlow<OfflineMarineWeatherCache> = _weatherCache.asStateFlow()

    @Volatile
    private var overpassSyncInProgress = false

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
        refreshWeatherFor5Days(lat, lon)

    suspend fun refreshWeatherFor5Days(lat: Double, lon: Double): Result<OfflineMarineWeatherCache> =
        withContext(Dispatchers.IO) {
            runCatching {
                withTimeout(NETWORK_TIMEOUT_MS) {
                    val latParam = String.format(Locale.US, "%.4f", lat)
                    val lonParam = String.format(Locale.US, "%.4f", lon)
                    val forecastUrl = "https://api.open-meteo.com/v1/forecast" +
                        "?latitude=$latParam&longitude=$lonParam" +
                        "&hourly=wind_speed_10m,wind_direction_10m,temperature_2m,visibility,weather_code," +
                        "precipitation_probability,rain,wind_gusts_10m,surface_pressure" +
                        "&wind_speed_unit=kn&forecast_days=5&timezone=auto"
                    val marineUrl = "https://marine-api.open-meteo.com/v1/marine" +
                        "?latitude=$latParam&longitude=$lonParam" +
                        "&hourly=wave_height,wave_direction,wave_period" +
                        "&forecast_days=5&timezone=auto"

                    val forecastJson = JSONObject(fetchText(forecastUrl))
                    val marineJson = runCatching { JSONObject(fetchText(marineUrl)) }.getOrNull()

                    val forecastHourly = forecastJson.getJSONObject("hourly")
                    val times = forecastHourly.getJSONArray("time")
                    val speeds = forecastHourly.optJSONArray("wind_speed_10m")
                    val windDirs = forecastHourly.optJSONArray("wind_direction_10m")
                    val temps = forecastHourly.optJSONArray("temperature_2m")
                    val visibilities = forecastHourly.optJSONArray("visibility")
                    val weatherCodes = forecastHourly.optJSONArray("weather_code")
                    val precipProbs = forecastHourly.optJSONArray("precipitation_probability")
                    val rains = forecastHourly.optJSONArray("rain")
                    val gusts = forecastHourly.optJSONArray("wind_gusts_10m")
                    val pressures = forecastHourly.optJSONArray("surface_pressure")

                    val marineHourly = marineJson?.optJSONObject("hourly")
                    val waves = marineHourly?.optJSONArray("wave_height")
                    val waveDirs = marineHourly?.optJSONArray("wave_direction")
                    val wavePeriods = marineHourly?.optJSONArray("wave_period")

                    val allHours = mutableListOf<HourlyMarineForecast>()
                    val count = minOf(times.length(), 120)
                    for (i in 0 until count) {
                        val rawTime = times.optString(i, "")
                        val shortTime = if (rawTime.length >= 16) rawTime.substring(11, 16) else "+${i}س"
                        val windKnots = speeds.safeOptDouble(i, 8.0)
                        val windDegRaw = windDirs.safeOptDouble(i, 45.0)
                        val windDeg = (((windDegRaw % 360.0) + 360.0) % 360.0).roundToInt()

                        val waveM = waves.safeOptDouble(i, estimateWaveFromWind(windKnots))
                        val waveDegRaw = waveDirs.safeOptDouble(i, windDegRaw)
                        val waveDeg = (((waveDegRaw % 360.0) + 360.0) % 360.0).roundToInt()
                        val wavePeriodSec = wavePeriods.safeOptDouble(i, estimateWavePeriodSeconds(waveM))

                        val tempC = temps.safeOptDouble(i, 28.0)
                        val visMeters = visibilities.safeOptDouble(i, 20000.0).coerceAtLeast(0.0)
                        val visKm = ((visMeters / 1000.0) * 10.0).roundToInt() / 10.0
                        val wmoCode = weatherCodes.safeOptInt(i, 0)
                        val precipProb = precipProbs.safeOptInt(i, 0).coerceIn(0, 100)
                        val rainMm = (rains.safeOptDouble(i, 0.0).coerceAtLeast(0.0) * 10.0).roundToInt() / 10.0
                        val gustKnots = gusts.safeOptDouble(i, windKnots * 1.25).coerceAtLeast(windKnots)
                        val pressureHpa = (pressures.safeOptDouble(i, 1013.0) * 10.0).roundToInt() / 10.0

                        val hasFog = wmoCode == 45 || wmoCode == 48 || visKm < 2.0
                        val visLabelAr = formatVisibilityLabelAr(visKm = visKm, wmoCode = wmoCode)

                        val tideCycle = cos((i / 12.42) * 2.0 * Math.PI)
                        val tideLabel = when {
                            tideCycle > 0.35 -> "مد مرتفع"
                            tideCycle < -0.35 -> "جزر منخفض"
                            else -> "تيار معتدل"
                        }
                        allHours.add(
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
                                visibilityLabelAr = visLabelAr,
                                weatherCode = wmoCode,
                                precipitationProbability = precipProb,
                                rainMm = rainMm,
                                windGustsKnots = (gustKnots * 10.0).roundToInt() / 10.0,
                                surfacePressureHpa = pressureHpa,
                                wavePeriodSeconds = (wavePeriodSec * 10.0).roundToInt() / 10.0
                            )
                        )
                    }

                    val hours48Window = allHours.take(48)
                    val first = allHours.firstOrNull()
                    val nextHigh = hours48Window.firstOrNull { it.hourOffset > 0 && it.tidePhaseLabel == "مد مرتفع" }
                    val nextLow = hours48Window.firstOrNull { it.hourOffset > 0 && it.tidePhaseLabel == "جزر منخفض" }
                    val maxWind48 = hours48Window.maxOfOrNull { it.windKnots } ?: (first?.windKnots ?: 8.0)
                    val maxWave48 = hours48Window.maxOfOrNull { it.waveHeightMeters } ?: (first?.waveHeightMeters ?: 0.5)
                    val maxGust48 = hours48Window.maxOfOrNull { it.windGustsKnots } ?: (first?.windGustsKnots ?: 10.0)
                    val maxProb48 = hours48Window.maxOfOrNull { it.precipitationProbability } ?: (first?.precipitationProbability ?: 0)
                    val minPress48 = hours48Window.minOfOrNull { it.surfacePressureHpa } ?: (first?.surfacePressureHpa ?: 1013.0)

                    val fresh = OfflineMarineWeatherCache(
                        updatedAtEpochMs = System.currentTimeMillis(),
                        locationLabel = String.format(Locale.US, "%.2f, %.2f", lat, lon),
                        summaryWindKnots = first?.windKnots ?: 8.0,
                        summaryWindDirAr = first?.windDirectionLabel ?: "شمالي",
                        summaryWaveMeters = first?.waveHeightMeters ?: 0.5,
                        nextHighTideLabel = "المد: ${nextHigh?.timeLabel ?: "--:--"}",
                        nextLowTideLabel = "الجزر: ${nextLow?.timeLabel ?: "--:--"}",
                        hours48 = hours48Window,
                        isFallbackEstimate = false,
                        summaryWindDirDeg = first?.windDirectionDeg ?: 0,
                        summaryWaveDirAr = first?.waveDirectionLabel ?: "شمالي",
                        summaryWaveDirDeg = first?.waveDirectionDeg ?: 0,
                        summaryTempC = first?.temperatureC ?: 28.0,
                        summaryVisibilityKm = first?.visibilityKm ?: 20.0,
                        summaryHasFog = first?.hasFog ?: false,
                        summaryVisibilityLabelAr = first?.visibilityLabelAr ?: "صافية (20 كم)",
                        maxWind48Knots = maxWind48,
                        maxWave48Meters = maxWave48,
                        summaryWindGustsKnots = first?.windGustsKnots ?: 10.0,
                        summaryPrecipProb = first?.precipitationProbability ?: 0,
                        summaryRainMm = first?.rainMm ?: 0.0,
                        summaryPressureHpa = first?.surfacePressureHpa ?: 1013.0,
                        summaryWeatherCode = first?.weatherCode ?: 0,
                        maxGust48Knots = maxGust48,
                        maxPrecipProb48 = maxProb48,
                        minPressure48Hpa = minPress48,
                        hours5Days = allHours
                    )
                    saveCachedWeather(fresh)
                    _weatherCache.value = fresh
                    fresh
                }
            }
        }

    suspend fun syncOverpassReefsAndShoals(
        db: AppDatabase,
        lat: Double,
        lon: Double,
        force: Boolean = false
    ): Result<Int> = withContext(Dispatchers.IO) {
        if (lat == 0.0 && lon == 0.0) return@withContext Result.success(0)
        if (overpassSyncInProgress) return@withContext Result.success(0)

        val nowMs = System.currentTimeMillis()
        if (!force) {
            val lastTs = prefs.getLong(KEY_OVERPASS_LAST_TS, 0L)
            val lastLat = prefs.getFloat(KEY_OVERPASS_LAST_LAT, Float.NaN).toDouble()
            val lastLon = prefs.getFloat(KEY_OVERPASS_LAST_LON, Float.NaN).toDouble()
            if (lastTs > 0L && (nowMs - lastTs) < OVERPASS_SYNC_COOLDOWN_MS &&
                !lastLat.isNaN() && !lastLon.isNaN()
            ) {
                val movedMeters = OfflineGpsEngine.distanceMeters(lastLat, lastLon, lat, lon)
                if (movedMeters < OVERPASS_MOVEMENT_THRESHOLD_METERS) {
                    return@withContext Result.success(0)
                }
            }
        }

        overpassSyncInProgress = true
        try {
            runCatching {
                withTimeout(OVERPASS_TIMEOUT_MS) {
                    val latParam = String.format(Locale.US, "%.5f", lat)
                    val lonParam = String.format(Locale.US, "%.5f", lon)
                    val query = """
                        [out:json][timeout:18];
                        (
                          nwr["natural"="reef"](around:60000,$latParam,$lonParam);
                          nwr["natural"="shoal"](around:60000,$latParam,$lonParam);
                          nwr["seamark:type"="rock"](around:60000,$latParam,$lonParam);
                          nwr["seamark:type"="obstruction"](around:60000,$latParam,$lonParam);
                          nwr["seamark:type"="wreck"](around:60000,$latParam,$lonParam);
                        );
                        out center geom 350;
                    """.trimIndent()

                    val formBody = "data=" + URLEncoder.encode(query, "UTF-8")
                    val rawResponse = postFormText(OVERPASS_ENDPOINT, formBody)
                    val root = JSONObject(rawResponse)
                    val elements = root.optJSONArray("elements") ?: JSONArray()
                    val parsed = mutableListOf<MarineZoneEntity>()

                    for (i in 0 until elements.length()) {
                        val elem = elements.optJSONObject(i)
                        if (elem != null) {
                            val entity = parseOverpassElement(elem, nowMs)
                            if (entity != null) {
                                parsed.add(entity)
                            }
                        }
                    }

                    if (parsed.isNotEmpty()) {
                        db.marineZoneDao().upsertAll(parsed)
                    }
                    prefs.edit()
                        .putLong(KEY_OVERPASS_LAST_TS, nowMs)
                        .putFloat(KEY_OVERPASS_LAST_LAT, lat.toFloat())
                        .putFloat(KEY_OVERPASS_LAST_LON, lon.toFloat())
                        .apply()
                    parsed.size
                }
            }
        } finally {
            overpassSyncInProgress = false
        }
    }

    private fun parseOverpassElement(elem: JSONObject, nowMs: Long): MarineZoneEntity? {
        val elemType = elem.optString("type", "")
        val osmId = elem.optLong("id", -1L)
        if (elemType.isBlank() || osmId <= 0L) return null

        val tags = elem.optJSONObject("tags")
        val naturalTag = tags?.optString("natural", "")?.lowercase(Locale.US).orEmpty()
        val seamarkTag = tags?.optString("seamark:type", "")?.lowercase(Locale.US).orEmpty()

        val rawName = sequenceOf(
            tags?.optString("name:ar", "").orEmpty(),
            tags?.optString("name", "").orEmpty(),
            tags?.optString("seamark:name", "").orEmpty()
        ).firstOrNull { it.isNotBlank() }.orEmpty()

        val defaultArLabel = when {
            naturalTag == "shoal" -> "عارية بحرية ضحلة"
            naturalTag == "reef" -> "شعاب مرجانية مغمورة"
            seamarkTag == "rock" -> "صخرة بحرية مغمورة"
            seamarkTag == "obstruction" -> "عائق بحري مغمور"
            seamarkTag == "wreck" -> "حطام سفينة غارقة"
            else -> "عائق / شعاب بحرية"
        }
        val zoneName = rawName.ifBlank { defaultArLabel }

        val typeDetailAr = when {
            naturalTag == "shoal" -> "عارية / منطقة ضحلة (natural=shoal)"
            naturalTag == "reef" -> "شعاب مرجانية (natural=reef)"
            seamarkTag == "rock" -> "صخور ملاحية (seamark:rock)"
            seamarkTag == "obstruction" -> "عائق مائي مغمور (seamark:obstruction)"
            seamarkTag == "wreck" -> "حطام غارق (seamark:wreck)"
            else -> "منطقة خطر بحرية (OSM)"
        }
        val depthHint = sequenceOf(
            tags?.optString("depth", "").orEmpty(),
            tags?.optString("seamark:rock:water_level", "").orEmpty(),
            tags?.optString("seamark:obstruction:water_level", "").orEmpty(),
            tags?.optString("note", "").orEmpty()
        ).firstOrNull { it.isNotBlank() }.orEmpty()

        val description = buildString {
            append(typeDetailAr)
            if (depthHint.isNotBlank()) {
                append(" · العمق/الحالة: ")
                append(depthHint)
            }
            append(" · محفوظ أوفلاين من OpenStreetMap")
        }

        val ringPoints = mutableListOf<Pair<Double, Double>>()
        var centerLat: Double? = null
        var centerLon: Double? = null

        val centerObj = elem.optJSONObject("center")
        if (centerObj != null) {
            val cLat = centerObj.optDouble("lat", Double.NaN)
            val cLon = centerObj.optDouble("lon", Double.NaN)
            if (!cLat.isNaN() && !cLon.isNaN()) {
                centerLat = cLat
                centerLon = cLon
            }
        }

        when (elemType) {
            "node" -> {
                val nLat = elem.optDouble("lat", Double.NaN)
                val nLon = elem.optDouble("lon", Double.NaN)
                if (nLat.isNaN() || nLon.isNaN()) return null
                centerLat = nLat
                centerLon = nLon
            }
            "way" -> {
                val geom = elem.optJSONArray("geometry")
                if (geom != null) {
                    for (j in 0 until geom.length()) {
                        val pt = geom.optJSONObject(j)
                        if (pt != null) {
                            val pLat = pt.optDouble("lat", Double.NaN)
                            val pLon = pt.optDouble("lon", Double.NaN)
                            if (!pLat.isNaN() && !pLon.isNaN()) {
                                ringPoints.add(pLat to pLon)
                            }
                        }
                    }
                }
            }
            "relation" -> {
                val members = elem.optJSONArray("members")
                if (members != null) {
                    var bestRing = emptyList<Pair<Double, Double>>()
                    for (m in 0 until members.length()) {
                        val member = members.optJSONObject(m)
                        val memberGeom = member?.optJSONArray("geometry")
                        if (memberGeom != null && memberGeom.length() >= 3) {
                            val role = member.optString("role", "")
                            val candidate = mutableListOf<Pair<Double, Double>>()
                            for (j in 0 until memberGeom.length()) {
                                val pt = memberGeom.optJSONObject(j)
                                if (pt != null) {
                                    val pLat = pt.optDouble("lat", Double.NaN)
                                    val pLon = pt.optDouble("lon", Double.NaN)
                                    if (!pLat.isNaN() && !pLon.isNaN()) {
                                        candidate.add(pLat to pLon)
                                    }
                                }
                            }
                            if (candidate.size >= 3 && (role == "outer" || bestRing.isEmpty())) {
                                bestRing = candidate
                                if (role == "outer") {
                                    // Keep the largest outer ring if multiple exist
                                    if (candidate.size >= ringPoints.size) {
                                        ringPoints.clear()
                                        ringPoints.addAll(candidate)
                                    }
                                }
                            }
                        }
                    }
                    if (ringPoints.isEmpty() && bestRing.isNotEmpty()) {
                        ringPoints.addAll(bestRing)
                    }
                }
            }
        }

        if ((centerLat == null || centerLon == null) && ringPoints.isNotEmpty()) {
            var sumLat = 0.0
            var sumLon = 0.0
            for (pt in ringPoints) {
                sumLat += pt.first
                sumLon += pt.second
            }
            centerLat = sumLat / ringPoints.size
            centerLon = sumLon / ringPoints.size
        }

        val finalLat = centerLat ?: return null
        val finalLon = centerLon ?: return null

        val polygonCoordsJson = buildClosedPolygonJson(ringPoints)
        val computedRadius = if (ringPoints.isNotEmpty()) {
            var maxDist = 140.0
            for (pt in ringPoints) {
                val d = OfflineGpsEngine.distanceMeters(finalLat, finalLon, pt.first, pt.second)
                if (d > maxDist) maxDist = d
            }
            maxDist.coerceIn(120.0, 4_500.0)
        } else {
            if (naturalTag == "reef" || naturalTag == "shoal") 220.0 else 145.0
        }

        return MarineZoneEntity(
            id = "osm_${elemType}_$osmId",
            name = zoneName,
            type = MarineZoneType.DANGER_REEF,
            latitude = finalLat,
            longitude = finalLon,
            radiusMeters = computedRadius,
            seasonLabel = "طوال العام",
            description = description,
            source = "overpass",
            updatedAtEpochMs = nowMs,
            polygonCoordsJson = polygonCoordsJson
        )
    }

    private fun buildClosedPolygonJson(points: List<Pair<Double, Double>>): String {
        if (points.size < 2) return ""
        val polygonPoints: List<Pair<Double, Double>> = if (points.size == 2) {
            // Buffer a 2-point linear reef/rock edge into a narrow 4-corner polygon (~55m half-width)
            val a = points[0]
            val b = points[1]
            val dLat = b.first - a.first
            val dLon = b.second - a.second
            val headingRad = atan2(dLon * cos(Math.toRadians(a.first)), dLat)
            val perpRad = headingRad + (Math.PI / 2.0)
            val offsetMeters = 55.0
            val offLat = (offsetMeters * cos(perpRad)) / 111_320.0
            val offLon = (offsetMeters * sin(perpRad)) / (111_320.0 * cos(Math.toRadians(a.first)).coerceAtLeast(0.2))
            listOf(
                (a.first + offLat) to (a.second + offLon),
                (b.first + offLat) to (b.second + offLon),
                (b.first - offLat) to (b.second - offLon),
                (a.first - offLat) to (a.second - offLon)
            )
        } else if (points.size > 90) {
            val step = (points.size / 80).coerceAtLeast(1)
            val sampled = mutableListOf<Pair<Double, Double>>()
            for (idx in points.indices step step) {
                sampled.add(points[idx])
            }
            if (sampled.last() != points.last()) {
                sampled.add(points.last())
            }
            sampled
        } else {
            points
        }

        if (polygonPoints.size < 3) return ""
        val ring = JSONArray()
        for (pt in polygonPoints) {
            ring.put(JSONArray().put(pt.second).put(pt.first))
        }
        val first = polygonPoints.first()
        val last = polygonPoints.last()
        if (abs(first.first - last.first) > 1e-6 || abs(first.second - last.second) > 1e-6) {
            ring.put(JSONArray().put(first.second).put(first.first))
        }
        return ring.toString()
    }

    suspend fun syncMarineZonesFromDashboard(db: AppDatabase): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                withTimeout(NETWORK_TIMEOUT_MS) {
                    val url = BuildConfig.MARINE_ZONES_URL
                    if (url.isBlank()) return@withTimeout 0
                    val root = JSONObject(fetchText(url))
                    val docs = root.optJSONArray("documents") ?: return@withTimeout 0
                    val parsed = mutableListOf<MarineZoneEntity>()

                    for (i in 0 until docs.length()) {
                        val doc = docs.optJSONObject(i)
                        if (doc != null) {
                            val fullName = doc.optString("name", "")
                            val id = fullName.substringAfterLast('/', "remote_$i")
                            val fields = doc.optJSONObject("fields")
                            if (fields != null) {
                                val name = readFirestoreString(fields, "name")
                                val lat = readFirestoreDouble(fields, "latitude")
                                val lon = readFirestoreDouble(fields, "longitude")
                                if (name.isNotBlank() && lat != null && lon != null) {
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
                            }
                        }
                    }

                    if (parsed.isNotEmpty()) {
                        db.marineZoneDao().upsertAll(parsed)
                    }
                    parsed.size
                }
            }
        }

    private fun fetchText(rawUrl: String): String {
        val conn = (URL(rawUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 9000
            readTimeout = 10000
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

    private fun postFormText(rawUrl: String, formBody: String): String {
        val bytes = formBody.toByteArray(Charsets.UTF_8)
        val conn = (URL(rawUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 9000
            readTimeout = 17000
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("User-Agent", "BaharMarineApp/1.5 (Android; com.bahar.navigation)")
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            setFixedLengthStreamingMode(bytes.size)
        }
        return try {
            conn.outputStream.use { it.write(bytes) }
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
        val allHours = cache.hours5Days.ifEmpty { cache.hours48 }
        val hoursArray = JSONArray()
        for (h in allHours) {
            hoursArray.put(
                JSONObject().apply {
                    put("o", h.hourOffset)
                    put("t", h.timeLabel)
                    put("iso", h.isoTime)
                    put("wk", h.windKnots)
                    put("wd", h.windDirectionLabel)
                    put("wdg", h.windDirectionDeg)
                    put("wh", h.waveHeightMeters)
                    put("wp", h.wavePeriodSeconds)
                    put("wvd", h.waveDirectionLabel)
                    put("wvdg", h.waveDirectionDeg)
                    put("tmp", h.temperatureC)
                    put("vis", h.visibilityKm)
                    put("fog", h.hasFog)
                    put("visl", h.visibilityLabelAr)
                    put("td", h.tidePhaseLabel)
                    put("wc", h.weatherCode)
                    put("pp", h.precipitationProbability)
                    put("rn", h.rainMm)
                    put("wg", h.windGustsKnots)
                    put("sp", h.surfacePressureHpa)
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
            put("swg", cache.summaryWindGustsKnots)
            put("spp", cache.summaryPrecipProb)
            put("srn", cache.summaryRainMm)
            put("ssp", cache.summaryPressureHpa)
            put("swc", cache.summaryWeatherCode)
            put("mg48", cache.maxGust48Knots)
            put("mpp48", cache.maxPrecipProb48)
            put("msp48", cache.minPressure48Hpa)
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
            val allHours = mutableListOf<HourlyMarineForecast>()
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i)
                if (item != null) {
                    val visKm = item.optDouble("vis", 20.0)
                    val fog = item.optBoolean("fog", visKm < 2.0)
                    val windKnots = item.optDouble("wk", 8.0)
                    val waveM = item.optDouble("wh", 0.5)
                    val wmoCode = item.optInt("wc", if (fog) 45 else 0)
                    allHours.add(
                        HourlyMarineForecast(
                            hourOffset = item.optInt("o", i),
                            timeLabel = item.optString("t", "+${i}س"),
                            windKnots = windKnots,
                            windDirectionLabel = item.optString("wd", "شمالي"),
                            waveHeightMeters = waveM,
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
                                formatVisibilityLabelAr(visKm = visKm, wmoCode = wmoCode)
                            ),
                            weatherCode = wmoCode,
                            precipitationProbability = item.optInt("pp", 0),
                            rainMm = item.optDouble("rn", 0.0),
                            windGustsKnots = item.optDouble("wg", windKnots),
                            surfacePressureHpa = item.optDouble("sp", 1013.0),
                            wavePeriodSeconds = item.optDouble("wp", estimateWavePeriodSeconds(waveM))
                        )
                    )
                }
            }
            val hours48Window = allHours.take(48)
            val first = allHours.firstOrNull()
            val maxWind = json.optDouble(
                "mwk",
                hours48Window.maxOfOrNull { it.windKnots } ?: json.optDouble("swk", 8.0)
            )
            val maxWave = json.optDouble(
                "mwh",
                hours48Window.maxOfOrNull { it.waveHeightMeters } ?: json.optDouble("swh", 0.5)
            )
            val maxGust = json.optDouble(
                "mg48",
                hours48Window.maxOfOrNull { it.windGustsKnots } ?: json.optDouble("swg", maxWind)
            )
            val maxProb = json.optInt(
                "mpp48",
                hours48Window.maxOfOrNull { it.precipitationProbability } ?: json.optInt("spp", 0)
            )
            val minPress = json.optDouble(
                "msp48",
                hours48Window.minOfOrNull { it.surfacePressureHpa } ?: json.optDouble("ssp", 1013.0)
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
                hours48 = hours48Window,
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
                maxWave48Meters = maxWave,
                summaryWindGustsKnots = json.optDouble("swg", first?.windGustsKnots ?: 10.0),
                summaryPrecipProb = json.optInt("spp", first?.precipitationProbability ?: 0),
                summaryRainMm = json.optDouble("srn", first?.rainMm ?: 0.0),
                summaryPressureHpa = json.optDouble("ssp", first?.surfacePressureHpa ?: 1013.0),
                summaryWeatherCode = json.optInt("swc", first?.weatherCode ?: 0),
                maxGust48Knots = maxGust,
                maxPrecipProb48 = maxProb,
                minPressure48Hpa = minPress,
                hours5Days = allHours
            )
        }.getOrDefault(OfflineMarineWeatherCache())
    }

    companion object {
        private const val PREFS_NAME = "bahar_marine_env_cache"
        private const val KEY_WEATHER_JSON = "weather_48h_json"
        private const val KEY_OVERPASS_LAST_TS = "overpass_last_sync_ts"
        private const val KEY_OVERPASS_LAST_LAT = "overpass_last_sync_lat"
        private const val KEY_OVERPASS_LAST_LON = "overpass_last_sync_lon"

        private const val OVERPASS_ENDPOINT = "https://overpass-api.de/api/interpreter"
        private const val NETWORK_TIMEOUT_MS = 18_000L
        private const val OVERPASS_TIMEOUT_MS = 22_000L
        private const val OVERPASS_SYNC_COOLDOWN_MS = 12L * 3_600_000L
        private const val OVERPASS_MOVEMENT_THRESHOLD_METERS = 15_000.0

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

        private fun estimateWavePeriodSeconds(waveMeters: Double): Double {
            return ((3.5 + waveMeters * 2.2).coerceIn(3.0, 14.0) * 10.0).roundToInt() / 10.0
        }

        fun wmoCodeToArabicLabel(code: Int): String {
            return when (code) {
                0 -> "صحو ومستقر"
                1, 2 -> "غائم جزئياً"
                3 -> "غائم كلياً"
                45, 48 -> "ضباب بحري"
                51, 53, 55, 56, 57 -> "رذاذ خفيف"
                61, 63 -> "أمطار متوسطة"
                65, 67 -> "أمطار غزيرة"
                71, 73, 75, 77 -> "هطول بارد"
                80, 81 -> "زخات مطر"
                82 -> "زخات مطر غزيرة"
                95 -> "عاصفة رعدية"
                96, 99 -> "عاصفة رعدية شديدة وبَرَد"
                else -> "متقلب"
            }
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
