package com.bahar.navigation.ai

import android.content.Context
import com.bahar.navigation.BuildConfig
import com.bahar.navigation.data.OfflineMarineWeatherCache
import com.bahar.navigation.data.local.FishingLogEntity
import com.bahar.navigation.location.ActiveTripConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class CachedGeminiAdvice(
    val adviceText: String,
    val generatedAtMs: Long,
    val tripSummaryLabel: String
)

class GeminiMarineAdvisor(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .build()

    private val _cachedAdvice = MutableStateFlow(loadCachedAdvice())
    val cachedAdvice: StateFlow<CachedGeminiAdvice?> = _cachedAdvice.asStateFlow()

    fun hasApiKeyConfigured(): Boolean = BuildConfig.GEMINI_API_KEY.isNotBlank()

    suspend fun requestSmartAdvice(
        tripConfig: ActiveTripConfig,
        weather: OfflineMarineWeatherCache,
        offlineRec: OfflineAiRecommendation,
        recentLogs: List<FishingLogEntity>,
        boatLat: Double,
        boatLon: Double
    ): Result<CachedGeminiAdvice> = withContext(Dispatchers.IO) {
        runCatching {
            val apiKey = BuildConfig.GEMINI_API_KEY.trim()
            if (apiKey.isBlank()) {
                throw IllegalStateException("مفتاح Gemini API غير مضاف في إعدادات بناء التطبيق (GEMINI_API_KEY). يمكنك الاعتماد على المحرك المحلي أوفلاين.")
            }

            val logsSummary = if (recentLogs.isEmpty()) {
                "لا توجد رحلات صيد سابقة مسجلة بعد."
            } else {
                recentLogs.take(15).joinToString("\n") { log ->
                    "- الموقع: ${log.spotName} | السمك: ${log.fishSpecies} | الطريقة: ${log.method.labelAr} | الوفرة: ${log.abundance.labelAr} | الساعة: ${log.hourOfDay}:00 | الرياح: ${log.windKnots} عقدة | المد: ${log.tideLabel}"
                }
            }

            val offlineSpotsSummary = if (offlineRec.topSpots.isEmpty()) {
                "لا توجد نقاط مرشحة حالياً."
            } else {
                offlineRec.topSpots.joinToString("\n") { spot ->
                    "- ${spot.name} (تقييم ${spot.scorePercent}% · بُعد ${"%.1f".format(spot.distanceNm)} ميل بحري · أفضل وقت ${spot.bestHourLabelAr} · ${spot.reasonAr})"
                }
            }

            val userPrompt = """
                أنا قبطان وصياد أستعد أو أبحر الآن في رحلة صيد، قدّم لي توصيات عملية مختصرة ومنظمة باللغة العربية تناسب قارباً في عرض البحر:

                1) إعدادات الرحلة الحالية:
                - السمك المستهدف: ${tripConfig.targetSpecies}
                - طريقة الصيد المفضلة: ${tripConfig.preferredMethod.labelAr}
                - الإحداثيات التقريبية: ${"%.2f".format(boatLat)}, ${"%.2f".format(boatLon)}

                2) حالة الطقس والمد والجزر المحفوظة:
                - الرياح: ${weather.summaryWindKnots} عقدة (${weather.summaryWindDirAr})
                - ارتفاع الموج: ${weather.summaryWaveMeters} متر
                - ${weather.nextHighTideLabel} | ${weather.nextLowTideLabel}

                3) ترشيحات المحرك المحلي (أوفلاين):
                $offlineSpotsSummary
                - أفضل الأوقات المحلية: ${offlineRec.bestTimeWindows.joinToString(" ، ")}

                4) سجل تجارب الصياد السابقة:
                $logsSummary

                المطلوب:
                أعطني ملخصاً سريع القراءة (نقاط واضحة بدون حشو) يشمل:
                - أفضل المناطق المقترحة الآن ولماذا
                - أفضل ساعة ونطاق وقت للصيد اليوم
                - أنسب أسلوب أو تعديل في طريقة الصيد (${tripConfig.preferredMethod.labelAr}) حسب الرياح والموج
                - تنبيه سلامة بحرية سريع إذا استدعت الرياح أو الموج ذلك.
            """.trimIndent()

            val payload = JSONObject().apply {
                put(
                    "systemInstruction",
                    JSONObject().apply {
                        put(
                            "parts",
                            JSONArray().put(
                                JSONObject().put(
                                    "text",
                                    "أنت مستشار ملاحة وصيد بحري خبير في البحر الأحمر والخليج العربي. أجب باللغة العربية الواضحة، بنقاط قصيرة سهلة القراءة على شاشة القارب."
                                )
                            )
                        )
                    }
                )
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject().apply {
                            put("role", "user")
                            put(
                                "parts",
                                JSONArray().put(JSONObject().put("text", userPrompt))
                            )
                        }
                    )
                )
            }

            val req = Request.Builder()
                .url(GEMINI_ENDPOINT)
                .addHeader("Content-Type", "application/json")
                .addHeader("x-goog-api-key", apiKey)
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            client.newCall(req).execute().use { resp ->
                val rawBody = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val errMsg = runCatching {
                        JSONObject(rawBody).optJSONObject("error")?.optString("message")
                    }.getOrNull()
                    throw IllegalStateException(errMsg?.takeIf { it.isNotBlank() } ?: "خطأ من خادم Gemini (HTTP ${resp.code})")
                }

                val root = JSONObject(rawBody)
                val candidates = root.optJSONArray("candidates")
                    ?: throw IllegalStateException("لم يرجع المساعد توصية صالحة")
                val first = candidates.optJSONObject(0)
                    ?: throw IllegalStateException("استجابة فارغة من Gemini")
                val parts = first.optJSONObject("content")?.optJSONArray("parts")
                    ?: throw IllegalStateException("تعذر قراءة نص التوصية")

                val text = buildString {
                    for (i in 0 until parts.length()) {
                        val t = parts.optJSONObject(i)?.optString("text").orEmpty()
                        if (t.isNotBlank()) {
                            if (isNotEmpty()) append("\n")
                            append(t.trim())
                        }
                    }
                }
                if (text.isBlank()) {
                    throw IllegalStateException("وصل رد فارغ من المستشار الذكي")
                }

                val fresh = CachedGeminiAdvice(
                    adviceText = text,
                    generatedAtMs = System.currentTimeMillis(),
                    tripSummaryLabel = "${tripConfig.targetSpecies} · ${tripConfig.preferredMethod.labelAr}"
                )
                saveCachedAdvice(fresh)
                _cachedAdvice.value = fresh
                fresh
            }
        }
    }

    private fun saveCachedAdvice(advice: CachedGeminiAdvice) {
        val obj = JSONObject().apply {
            put("text", advice.adviceText)
            put("ts", advice.generatedAtMs)
            put("trip", advice.tripSummaryLabel)
        }
        prefs.edit().putString(KEY_LAST_ADVICE, obj.toString()).apply()
    }

    private fun loadCachedAdvice(): CachedGeminiAdvice? {
        val raw = prefs.getString(KEY_LAST_ADVICE, null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            val text = obj.optString("text", "")
            if (text.isBlank()) return null
            CachedGeminiAdvice(
                adviceText = text,
                generatedAtMs = obj.optLong("ts", 0L),
                tripSummaryLabel = obj.optString("trip", "")
            )
        }.getOrNull()
    }

    companion object {
        private const val PREFS_NAME = "bahar_gemini_advisor_cache"
        private const val KEY_LAST_ADVICE = "last_cached_advice_json"
        private const val GEMINI_ENDPOINT =
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-4-hydrogen:generateContent"
    }
}
