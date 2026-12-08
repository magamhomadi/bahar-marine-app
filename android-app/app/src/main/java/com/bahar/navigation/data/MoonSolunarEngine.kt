package com.bahar.navigation.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class TideStrengthType(val labelAr: String, val detailAr: String) {
    SPRING_HIGH(
        "مد قوي (ربيعي)",
        "تيارات قوية ومد وجزر مرتفع — ذروة حركة الأسماك قرب السواحل"
    ),
    NEAP_CALM(
        "مد هادئ (تربيعي)",
        "تيارات خفيفة ومياه مستقرة — مناسب للصيد في الأعماق والغوص"
    ),
    TRANSITION(
        "مد متوسط (انتقالي)",
        "تيارات متوازنة وتدرج معتدل بين المد والجزر"
    )
}

enum class SolunarPeriodType(val labelAr: String) {
    MAJOR("فترة ذروة رئيسية (ساعتان)"),
    MINOR("فترة نشاط ثانوية (ساعة)")
}

data class SolunarPeriod(
    val type: SolunarPeriodType,
    val startHourFloat: Double,
    val endHourFloat: Double,
    val timeRangeLabel: String,
    val reasonAr: String
)

data class MoonSolunarDay(
    val dayOffset: Int,
    val epochMs: Long,
    val dayShortLabel: String,
    val dateLabel: String,
    val moonAgeDays: Double,
    val illuminationPercent: Int,
    val phaseAngleDeg: Double,
    val isWaxing: Boolean,
    val phaseNameAr: String,
    val tideStrength: TideStrengthType,
    val majorPeriods: List<SolunarPeriod>,
    val minorPeriods: List<SolunarPeriod>,
    val fishingScorePercent: Int,
    val fishingSuitabilityAr: String
)

object MoonSolunarEngine {

    private const val SYNODIC_MONTH_DAYS = 29.53058867

    fun computeForecast(
        daysCount: Int = 7,
        longitudeDeg: Double = 42.95,
        weatherCache: OfflineMarineWeatherCache? = null,
        baseEpochMs: Long = System.currentTimeMillis()
    ): List<MoonSolunarDay> {
        val result = mutableListOf<MoonSolunarDay>()
        val cal = Calendar.getInstance().apply {
            timeInMillis = baseEpochMs
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        for (offset in 0 until daysCount.coerceIn(1, 14)) {
            val dayCal = (cal.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, offset)
            }
            result.add(
                calculateForDay(
                    dayOffset = offset,
                    epochMs = dayCal.timeInMillis,
                    longitudeDeg = longitudeDeg,
                    weatherCache = if (offset == 0) weatherCache else null
                )
            )
        }
        return result
    }

    fun calculateForDay(
        dayOffset: Int,
        epochMs: Long = System.currentTimeMillis(),
        longitudeDeg: Double = 42.95,
        weatherCache: OfflineMarineWeatherCache? = null
    ): MoonSolunarDay {
        // Julian Date from UTC milliseconds
        val jd = (epochMs / 86_400_000.0) + 2440587.5
        val daysSinceJ2000 = jd - 2451545.0

        // Sun mean longitude & anomaly (degrees)
        val lSun = normalizeDeg(280.460 + 0.9856474 * daysSinceJ2000)
        val gSunRad = Math.toRadians(normalizeDeg(357.528 + 0.9856003 * daysSinceJ2000))
        val lambdaSun = normalizeDeg(
            lSun + 1.915 * sin(gSunRad) + 0.020 * sin(2.0 * gSunRad)
        )

        // Moon mean longitude & anomaly (degrees)
        val lMoon = normalizeDeg(218.316 + 13.176396 * daysSinceJ2000)
        val mMoonRad = Math.toRadians(normalizeDeg(134.963 + 13.064993 * daysSinceJ2000))
        val lambdaMoon = normalizeDeg(lMoon + 6.289 * sin(mMoonRad))

        // Lunar elongation (0 = New Moon, 90 = First Quarter, 180 = Full Moon, 270 = Last Quarter)
        val phaseAngleDeg = normalizeDeg(lambdaMoon - lambdaSun)
        val moonAgeDays = (phaseAngleDeg / 360.0) * SYNODIC_MONTH_DAYS
        val illuminationFraction = (1.0 - cos(Math.toRadians(phaseAngleDeg))) / 2.0
        val illuminationPercent = (illuminationFraction * 100.0).roundToInt().coerceIn(0, 100)
        val isWaxing = phaseAngleDeg < 180.0

        val phaseNameAr = resolveArabicMoonPhase(phaseAngleDeg)
        val tideStrength = resolveTideStrength(phaseAngleDeg)

        // Local Solar Noon offset in hours relative to device timezone
        val tzOffsetHours = TimeZone.getDefault().getOffset(epochMs) / 3_600_000.0
        val solarNoonClockHour = 12.0 + (tzOffsetHours - (longitudeDeg / 15.0))
        val upperTransitHour = normalizeHour(solarNoonClockHour + (phaseAngleDeg / 15.0))
        val lowerTransitHour = normalizeHour(upperTransitHour + 12.42)
        val moonriseHour = normalizeHour(upperTransitHour - 6.21)
        val moonsetHour = normalizeHour(upperTransitHour + 6.21)

        val major1 = buildPeriod(
            type = SolunarPeriodType.MAJOR,
            centerHour = upperTransitHour,
            halfWindowHours = 1.0,
            reasonAr = "عبور القمر في كبد السماء"
        )
        val major2 = buildPeriod(
            type = SolunarPeriodType.MAJOR,
            centerHour = lowerTransitHour,
            halfWindowHours = 1.0,
            reasonAr = "تعامد القمر المقابل"
        )
        val minor1 = buildPeriod(
            type = SolunarPeriodType.MINOR,
            centerHour = moonriseHour,
            halfWindowHours = 0.5,
            reasonAr = "شروق القمر وتبدّل التيار"
        )
        val minor2 = buildPeriod(
            type = SolunarPeriodType.MINOR,
            centerHour = moonsetHour,
            halfWindowHours = 0.5,
            reasonAr = "غروب القمر ونشاط السطح"
        )

        val majorPeriods = listOf(major1, major2).sortedBy { it.startHourFloat }
        val minorPeriods = listOf(minor1, minor2).sortedBy { it.startHourFloat }

        // Fishing suitability score combining astronomical phase, dawn/dusk overlap, and local weather cache
        var score = when (tideStrength) {
            TideStrengthType.SPRING_HIGH -> 84
            TideStrengthType.TRANSITION -> 71
            TideStrengthType.NEAP_CALM -> 63
        }
        val dawnDuskBonus = (majorPeriods + minorPeriods).any { period ->
            isNearHour(period.startHourFloat, 5.5, 1.5) || isNearHour(period.startHourFloat, 17.5, 1.5)
        }
        if (dawnDuskBonus) score += 9

        if (weatherCache != null && !weatherCache.isFallbackEstimate) {
            if (weatherCache.summaryWindKnots <= 11.0 && weatherCache.summaryWaveMeters <= 0.8) {
                score += 6
            } else if (weatherCache.summaryWindKnots >= 18.0 || weatherCache.summaryWaveMeters >= 1.6) {
                score -= 18
            }
        }
        val finalScore = score.coerceIn(35, 98)

        val suitabilityAr = when {
            finalScore >= 85 -> "ممتاز جداً للصيد"
            finalScore >= 74 -> "جيد جداً"
            finalScore >= 60 -> "مناسب للصيد"
            else -> "هادئ / حذر من الطقس"
        }

        val arLocale = Locale("ar")
        val dayFmt = SimpleDateFormat("EEE", arLocale)
        val dateFmt = SimpleDateFormat("dd/MM", Locale.US)
        val dateObj = Date(epochMs)
        val shortLabel = when (dayOffset) {
            0 -> "اليوم"
            1 -> "غداً"
            else -> dayFmt.format(dateObj)
        }

        return MoonSolunarDay(
            dayOffset = dayOffset,
            epochMs = epochMs,
            dayShortLabel = shortLabel,
            dateLabel = dateFmt.format(dateObj),
            moonAgeDays = (moonAgeDays * 10.0).roundToInt() / 10.0,
            illuminationPercent = illuminationPercent,
            phaseAngleDeg = phaseAngleDeg,
            isWaxing = isWaxing,
            phaseNameAr = phaseNameAr,
            tideStrength = tideStrength,
            majorPeriods = majorPeriods,
            minorPeriods = minorPeriods,
            fishingScorePercent = finalScore,
            fishingSuitabilityAr = suitabilityAr
        )
    }

    private fun buildPeriod(
        type: SolunarPeriodType,
        centerHour: Double,
        halfWindowHours: Double,
        reasonAr: String
    ): SolunarPeriod {
        val start = normalizeHour(centerHour - halfWindowHours)
        val end = normalizeHour(centerHour + halfWindowHours)
        return SolunarPeriod(
            type = type,
            startHourFloat = start,
            endHourFloat = end,
            timeRangeLabel = "${formatHourFloat(start)} – ${formatHourFloat(end)}",
            reasonAr = reasonAr
        )
    }

    private fun resolveArabicMoonPhase(angleDeg: Double): String {
        return when {
            angleDeg < 18.0 || angleDeg >= 342.0 -> "محاق"
            angleDeg < 72.0 -> "هلال متزايد"
            angleDeg < 108.0 -> "تربيع أول"
            angleDeg < 162.0 -> "أحدب متزايد"
            angleDeg < 198.0 -> "بدر مكتمل"
            angleDeg < 252.0 -> "أحدب متناقص"
            angleDeg < 288.0 -> "تربيع أخير"
            else -> "هلال متناقص"
        }
    }

    private fun resolveTideStrength(angleDeg: Double): TideStrengthType {
        val nearNewMoon = angleDeg <= 32.0 || angleDeg >= 328.0
        val nearFullMoon = angleDeg in 148.0..212.0
        val nearFirstQuarter = angleDeg in 62.0..118.0
        val nearLastQuarter = angleDeg in 242.0..298.0
        return when {
            nearNewMoon || nearFullMoon -> TideStrengthType.SPRING_HIGH
            nearFirstQuarter || nearLastQuarter -> TideStrengthType.NEAP_CALM
            else -> TideStrengthType.TRANSITION
        }
    }

    private fun normalizeDeg(deg: Double): Double = ((deg % 360.0) + 360.0) % 360.0

    private fun normalizeHour(hour: Double): Double = ((hour % 24.0) + 24.0) % 24.0

    private fun isNearHour(hour: Double, target: Double, tolerance: Double): Boolean {
        val diff = abs(hour - target)
        return minOf(diff, 24.0 - diff) <= tolerance
    }

    private fun formatHourFloat(hourFloat: Double): String {
        val totalMinutes = (normalizeHour(hourFloat) * 60.0).roundToInt() % (24 * 60)
        val h = totalMinutes / 60
        val m = totalMinutes % 60
        return "%02d:%02d".format(Locale.US, h, m)
    }
}
