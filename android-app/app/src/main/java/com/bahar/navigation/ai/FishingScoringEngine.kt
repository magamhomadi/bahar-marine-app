package com.bahar.navigation.ai

import com.bahar.navigation.data.OfflineMarineWeatherCache
import com.bahar.navigation.data.local.CatchAbundance
import com.bahar.navigation.data.local.FishingLogEntity
import com.bahar.navigation.data.local.FishingMethod
import com.bahar.navigation.data.local.MarineZoneEntity
import com.bahar.navigation.data.local.MarineZoneType
import com.bahar.navigation.data.local.WaypointCategory
import com.bahar.navigation.data.local.WaypointEntity
import com.bahar.navigation.location.OfflineGpsEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.roundToInt

data class RecommendedFishingSpot(
    val id: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val scorePercent: Int,
    val distanceNm: Double,
    val reasonAr: String,
    val bestHourLabelAr: String,
    val logCount: Int
)

data class OfflineAiRecommendation(
    val topSpots: List<RecommendedFishingSpot>,
    val bestTimeWindows: List<String>,
    val summaryAr: String,
    val totalLogsAnalyzed: Int
)

object FishingScoringEngine {

    val DEFAULT_SPECIES_OPTIONS = listOf(
        "كنعد / ديرك",
        "تونة",
        "هامور",
        "شعور",
        "باغة",
        "أخرى"
    )

    suspend fun evaluateOffline(
        targetSpecies: String,
        preferredMethod: FishingMethod,
        boatLat: Double,
        boatLon: Double,
        weather: OfflineMarineWeatherCache,
        logs: List<FishingLogEntity>,
        zones: List<MarineZoneEntity>,
        waypoints: List<WaypointEntity>,
        currentHour: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    ): OfflineAiRecommendation = withContext(Dispatchers.Default) {
        data class CandidateSpot(
            val id: String,
            val name: String,
            val latitude: Double,
            val longitude: Double,
            val basePrior: Double,
            val descriptionHint: String
        )

        val candidates = mutableListOf<CandidateSpot>()

        fun addCandidateIfDistinct(candidate: CandidateSpot) {
            val existsNearby = candidates.any {
                OfflineGpsEngine.distanceMeters(
                    it.latitude,
                    it.longitude,
                    candidate.latitude,
                    candidate.longitude
                ) < 300.0
            }
            if (!existsNearby) {
                candidates.add(candidate)
            }
        }

        // 1. Saved user fishing waypoints
        waypoints.filter { it.category == WaypointCategory.FISHING_SPOT }.forEach { wp ->
            addCandidateIfDistinct(
                CandidateSpot(
                    id = "wp_${wp.id}",
                    name = wp.name,
                    latitude = wp.latitude,
                    longitude = wp.longitude,
                    basePrior = 2.0,
                    descriptionHint = wp.notes
                )
            )
        }

        // 2. Built-in / synced fishing hotspots
        zones.filter { it.type == MarineZoneType.FISHING_HOTSPOT }.forEach { zone ->
            addCandidateIfDistinct(
                CandidateSpot(
                    id = "zone_${zone.id}",
                    name = zone.name,
                    latitude = zone.latitude,
                    longitude = zone.longitude,
                    basePrior = 2.2,
                    descriptionHint = "${zone.name} ${zone.description} ${zone.seasonLabel}"
                )
            )
        }

        // 3. Successful historical fishing log spots
        logs.forEach { log ->
            addCandidateIfDistinct(
                CandidateSpot(
                    id = "log_${log.id}",
                    name = log.spotName.ifBlank { "موقع صيد مسجل (${log.fishSpecies})" },
                    latitude = log.latitude,
                    longitude = log.longitude,
                    basePrior = 1.6,
                    descriptionHint = "${log.fishSpecies} ${log.method.labelAr}"
                )
            )
        }

        val speciesClean = targetSpecies.trim()
        val speciesKeyword = speciesClean.split("/", " ").firstOrNull { it.length >= 2 }.orEmpty()

        val scored = candidates.map { spot ->
            var rawScore = spot.basePrior
            val matchingLogs = logs.filter { log ->
                OfflineGpsEngine.distanceMeters(
                    log.latitude,
                    log.longitude,
                    spot.latitude,
                    spot.longitude
                ) <= 650.0
            }

            var speciesMatches = 0
            var methodMatches = 0
            var excellentCount = 0
            val hourBuckets = mutableMapOf<Int, Double>()

            for (log in matchingLogs) {
                var logWeight = log.abundance.scoreWeight
                val isSpeciesMatch = speciesClean.isNotBlank() &&
                    (log.fishSpecies.contains(speciesClean, ignoreCase = true) ||
                        (speciesKeyword.isNotBlank() && log.fishSpecies.contains(speciesKeyword, ignoreCase = true)))
                if (isSpeciesMatch) {
                    logWeight += 2.6
                    speciesMatches += 1
                }
                if (log.method == preferredMethod) {
                    logWeight += 1.6
                    methodMatches += 1
                }
                if (log.abundance == CatchAbundance.EXCELLENT) {
                    excellentCount += 1
                }

                // Time-of-day circular proximity
                val diff = abs(log.hourOfDay - currentHour)
                val hourDist = minOf(diff, 24 - diff)
                if (hourDist <= 2) {
                    logWeight += 1.8
                } else if (hourDist <= 4) {
                    logWeight += 0.9
                }

                // Weather / wind similarity
                if (abs(log.windKnots - weather.summaryWindKnots) <= 4.0) {
                    logWeight += 1.0
                }
                if (log.tideLabel.isNotBlank() &&
                    (weather.hours48.firstOrNull()?.tidePhaseLabel == log.tideLabel)
                ) {
                    logWeight += 0.9
                }

                rawScore += logWeight
                val bucketWeight = log.abundance.scoreWeight + (if (isSpeciesMatch) 1.5 else 0.0)
                hourBuckets[log.hourOfDay] = (hourBuckets[log.hourOfDay] ?: 0.0) + bucketWeight
            }

            // Textual species match in zone/waypoint description
            if (speciesKeyword.isNotBlank() && spot.descriptionHint.contains(speciesKeyword, ignoreCase = true)) {
                rawScore += 2.2
            }

            val distMeters = OfflineGpsEngine.distanceMeters(boatLat, boatLon, spot.latitude, spot.longitude)
            val distNm = distMeters / 1852.0
            // Slight preference for reachable coastal spots within 25 NM
            val proximityBonus = when {
                distNm <= 5.0 -> 1.2
                distNm <= 15.0 -> 0.8
                distNm <= 30.0 -> 0.3
                else -> -0.5
            }
            rawScore = (rawScore + proximityBonus).coerceAtLeast(1.0)

            val bestHour = hourBuckets.maxByOrNull { it.value }?.key ?: defaultBestHourForMethod(preferredMethod)
            val bestHourLabel = formatHourWindow(bestHour)

            val reasonParts = buildList {
                if (excellentCount > 0) add("$excellentCount تجربة ممتازة")
                if (speciesMatches > 0) add("مناسب لـ $speciesClean")
                if (methodMatches > 0) add("مجرب بـ ${preferredMethod.labelAr}")
                if (isEmpty()) {
                    if (speciesKeyword.isNotBlank() && spot.descriptionHint.contains(speciesKeyword, ignoreCase = true)) {
                        add("بيئة معروفة لـ $speciesClean")
                    } else {
                        add("نقطة صيد مرشحة حسب الطقس والمد الحالي")
                    }
                }
            }

            RecommendedFishingSpot(
                id = spot.id,
                name = spot.name,
                latitude = spot.latitude,
                longitude = spot.longitude,
                scorePercent = (45 + (rawScore * 6.0).roundToInt()).coerceIn(52, 99),
                distanceNm = distNm,
                reasonAr = reasonParts.joinToString(" · "),
                bestHourLabelAr = bestHourLabel,
                logCount = matchingLogs.size
            )
        }.sortedByDescending { it.scorePercent }.take(3)

        val timeWindows = computeBestTimeWindows(
            logs = logs,
            speciesClean = speciesClean,
            speciesKeyword = speciesKeyword,
            preferredMethod = preferredMethod,
            weather = weather
        )

        val windState = when {
            weather.summaryWindKnots <= 10.0 -> "رياح هادئة (${weather.summaryWindKnots} عقدة)"
            weather.summaryWindKnots <= 16.0 -> "رياح معتدلة (${weather.summaryWindKnots} عقدة)"
            else -> "رياح نشطة (${weather.summaryWindKnots} عقدة) — التزم الحذر"
        }

        val summaryAr = if (logs.isEmpty()) {
            "تحليل أوفلاين مبدئي لـ $speciesClean (${preferredMethod.labelAr}) بناءً على المناطق المحفوظة و$windState. سجّل حصيلة رحلاتك لترتفع دقة الترشيحات تلقائياً."
        } else {
            "تم تحليل ${logs.size} تجربة صيد محلية مع $windState، وأفضل ترشيح الآن لـ $speciesClean عبر ${preferredMethod.labelAr}."
        }

        OfflineAiRecommendation(
            topSpots = scored,
            bestTimeWindows = timeWindows,
            summaryAr = summaryAr,
            totalLogsAnalyzed = logs.size
        )
    }

    private fun computeBestTimeWindows(
        logs: List<FishingLogEntity>,
        speciesClean: String,
        speciesKeyword: String,
        preferredMethod: FishingMethod,
        weather: OfflineMarineWeatherCache
    ): List<String> {
        val hourScores = MutableList(24) { 0.0 }
        // Natural marine feeding peaks (dawn & late afternoon)
        listOf(5, 6, 7, 16, 17, 18).forEach { h -> hourScores[h] += 1.4 }

        for (log in logs) {
            val h = log.hourOfDay.coerceIn(0, 23)
            var weight = log.abundance.scoreWeight
            if (speciesClean.isNotBlank() &&
                (log.fishSpecies.contains(speciesClean, ignoreCase = true) ||
                    (speciesKeyword.isNotBlank() && log.fishSpecies.contains(speciesKeyword, ignoreCase = true)))
            ) {
                weight += 1.8
            }
            if (log.method == preferredMethod) weight += 1.1
            hourScores[h] += weight
        }

        // Incorporate cached weather forecast favorability (calm wind + high tide)
        weather.hours48.take(24).forEach { hForecast ->
            val parsedHour = hForecast.timeLabel.substringBefore(":").toIntOrNull()
            if (parsedHour != null && parsedHour in 0..23) {
                if (hForecast.windKnots <= 12.0 && hForecast.waveHeightMeters <= 0.9) {
                    hourScores[parsedHour] += 1.2
                }
                if (hForecast.tidePhaseLabel == "مد مرتفع") {
                    hourScores[parsedHour] += 0.8
                }
            }
        }

        val topHours = hourScores.indices
            .sortedByDescending { hourScores[it] }
            .fold(mutableListOf<Int>()) { acc, hour ->
                if (acc.none { abs(it - hour) <= 2 } && acc.size < 3) {
                    acc.add(hour)
                }
                acc
            }

        return topHours.map { formatHourWindow(it) }
    }

    private fun defaultBestHourForMethod(method: FishingMethod): Int {
        return when (method) {
            FishingMethod.TROLLING -> 6
            FishingMethod.DIVING -> 9
            FishingMethod.NETS -> 5
            FishingMethod.HAND_LINE -> 16
        }
    }

    private fun formatHourWindow(hour: Int): String {
        val start = "%02d:00".format(hour.coerceIn(0, 23))
        val end = "%02d:00".format((hour + 2) % 24)
        val period = when (hour) {
            in 4..8 -> "الفجر وبداية الصباح"
            in 9..14 -> "النهار"
            in 15..18 -> "العصر وقبيل الغروب"
            else -> "المساء والليل"
        }
        return "$start – $end ($period)"
    }
}
