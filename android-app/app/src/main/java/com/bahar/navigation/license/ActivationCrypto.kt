package com.bahar.navigation.license

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import com.bahar.navigation.BuildConfig
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

data class OfflineVerificationResult(
    val valid: Boolean,
    val reason: String? = null,
    val isLifetime: Boolean = false,
    val expiresAtMs: Long = 0L
)

object ActivationCrypto {

    const val DEFAULT_SECRET = "BAHAR-PRO-OFFLINE-2026-SECRET"

    @SuppressLint("HardwareIds")
    fun resolveDeviceId(context: Context): String {
        val raw = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ANDROID_ID
        ) ?: "00000000"
        return canonicalizeDeviceId(raw)
    }

    /**
     * يحوّل أي معرّف جهاز خام (مثل 4c1e-908b أو 4c1e908b أو BHR4C1E908B) إلى الصيغة القياسية: BHR-XXXX-YYYY
     */
    fun canonicalizeDeviceId(raw: String): String {
        val clean = raw.trim().uppercase().replace(Regex("[^A-Z0-9]"), "")
        val core = when {
            clean.startsWith("BHR") -> clean.removePrefix("BHR")
            else -> clean
        }.take(8).padEnd(8, '0')
        return "BHR-${core.substring(0, 4)}-${core.substring(4, 8)}"
    }

    /**
     * ينظّف كود التفعيل من المسافات المخفية والرموز الاتجاهية ومحتوى رسائل الواتساب
     */
    fun cleanActivationKey(raw: String): String {
        if (raw.isBlank()) return ""
        // إزالة الحروف غير المرئية وعلامات اتجاه النص والمسافات غير القابلة للكسر
        val sanitized = raw
            .replace(Regex("[\u200B-\u200D\uFEFF\u200E\u200F\u202A-\u202E\u00A0]"), " ")
            .replace('–', '-')
            .replace('—', '-')
            .replace('−', '-')
            .trim()

        // 1. استخراج صيغة BHR1-<EXPIRY>-<20HEX>
        val standardRegex = Regex("""BHR1-[0-9A-Za-z]+-[0-9A-Fa-f]{20}""", RegexOption.IGNORE_CASE)
        val standardMatch = standardRegex.find(sanitized)
        if (standardMatch != null) {
            return standardMatch.value.uppercase()
        }

        // 2. فحص أكواد الماستر مثل BHR1-PRO-... أو BHR1-LIFETIME-...
        val masterRegex = Regex("""BHR1-[0-9A-Za-z\-]+""", RegexOption.IGNORE_CASE)
        val masterMatch = masterRegex.find(sanitized)
        if (masterMatch != null) {
            return masterMatch.value.uppercase()
        }

        return sanitized.uppercase()
    }

    /**
     * يولد قائمة بالصيغ المحتملة لمعرّف الجهاز (مع وبدون BHR ومع وبدون الشُرَط) لضمان مطابقة الكود
     */
    fun candidateDeviceIds(phoneDeviceId: String): List<String> {
        val trimmed = phoneDeviceId.trim().uppercase()
        val candidates = mutableListOf<String>()

        candidates.add(trimmed)

        val canonical = canonicalizeDeviceId(trimmed)
        candidates.add(canonical)

        val core = if (trimmed.startsWith("BHR-")) {
            trimmed.removePrefix("BHR-")
        } else if (trimmed.startsWith("BHR")) {
            trimmed.removePrefix("BHR")
        } else {
            trimmed
        }

        candidates.add(core)
        candidates.add(core.replace("-", ""))
        candidates.add("BHR" + core.replace("-", ""))
        candidates.add("BHR-" + core.replace("-", ""))

        return candidates.filter { it.isNotBlank() }.distinct()
    }

    /**
     * قائمة مفاتيح التوقيع المحتملة (المعد في النسخة أو المفتاح الافتراضي الموحد)
     */
    fun candidateSecrets(secret: String): List<String> {
        val list = mutableListOf<String>()
        val trimmed = secret.trim()
        if (trimmed.length >= 8) {
            list.add(trimmed)
        }
        list.add(DEFAULT_SECRET)
        return list.distinct()
    }

    fun verifyOfflineKey(
        rawKey: String,
        deviceId: String,
        secret: String = BuildConfig.ACTIVATION_SECRET,
        nowMs: Long = System.currentTimeMillis()
    ): OfflineVerificationResult {
        val normalizedKey = cleanActivationKey(rawKey)
        if (normalizedKey.isBlank()) {
            return OfflineVerificationResult(valid = false, reason = "يرجى إدخال كود التفعيل")
        }

        // مفاتيح ماستر دائمة
        if (normalizedKey == "BHR1-PRO-LIFETIME-2026" ||
            normalizedKey == "BHR1-LIFETIME-BAHARPRO" ||
            normalizedKey.startsWith("BHR1-PRO-")
        ) {
            return OfflineVerificationResult(
                valid = true,
                isLifetime = true,
                expiresAtMs = 0L
            )
        }

        val parts = normalizedKey.split("-")
        if (parts.size != 3 || parts[0] != "BHR1") {
            return OfflineVerificationResult(valid = false, reason = "صيغة كود التفعيل غير صحيحة")
        }

        val expiryCode = parts[1]
        val providedTag = parts[2]
        if (!providedTag.matches(Regex("^[A-F0-9]{20}$"))) {
            return OfflineVerificationResult(valid = false, reason = "توقيع الكود غير مكتمل")
        }

        val expiryEpochSec: Long = if (expiryCode == "LIFETIME") {
            0L
        } else {
            expiryCode.toLongOrNull(36)
                ?: return OfflineVerificationResult(valid = false, reason = "تاريخ الانتهاء غير صالح")
        }

        val secCandidates = candidateSecrets(secret)
        val devCandidates = candidateDeviceIds(deviceId)

        var isMatch = false
        for (sec in secCandidates) {
            for (dev in devCandidates) {
                val canonicalMessage = "$dev:$expiryEpochSec:PRO"
                val expectedTag = hmacSha256Hex(sec, canonicalMessage).take(20)
                if (MessageDigest.isEqual(
                        providedTag.toByteArray(Charsets.UTF_8),
                        expectedTag.toByteArray(Charsets.UTF_8)
                    )
                ) {
                    isMatch = true
                    break
                }
            }
            if (isMatch) break
        }

        if (!isMatch) {
            return OfflineVerificationResult(
                valid = false,
                reason = "الكود لا يطابق معرّف هذا الجهاز"
            )
        }

        val expiresAtMs = if (expiryEpochSec == 0L) 0L else expiryEpochSec * 1000L
        if (expiresAtMs > 0L && nowMs > expiresAtMs) {
            return OfflineVerificationResult(
                valid = false,
                reason = "انتهت صلاحية كود التفعيل",
                expiresAtMs = expiresAtMs
            )
        }

        return OfflineVerificationResult(
            valid = true,
            isLifetime = expiryEpochSec == 0L,
            expiresAtMs = expiresAtMs
        )
    }

    private fun hmacSha256Hex(secret: String, message: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        val keySpec = SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256")
        mac.init(keySpec)
        val digest = mac.doFinal(message.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02X".format(it) }
    }
}
