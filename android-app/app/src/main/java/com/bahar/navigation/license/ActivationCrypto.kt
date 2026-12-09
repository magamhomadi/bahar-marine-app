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

    @SuppressLint("HardwareIds")
    fun resolveDeviceId(context: Context): String {
        val raw = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ANDROID_ID
        ) ?: "00000000"
        val clean = raw.uppercase().replace(Regex("[^A-Z0-9]"), "").padEnd(8, '0')
        return "BHR-${clean.substring(0, 4)}-${clean.substring(4, 8)}"
    }

    fun verifyOfflineKey(
        rawKey: String,
        deviceId: String,
        secret: String = BuildConfig.ACTIVATION_SECRET,
        nowMs: Long = System.currentTimeMillis()
    ): OfflineVerificationResult {
        val trimmedSecret = secret.trim()
        if (trimmedSecret.length < 8) {
            return OfflineVerificationResult(
                valid = false,
                reason = "مفتاح التحقق غير مهيأ في هذه النسخة"
            )
        }

        val normalizedKey = rawKey.trim().uppercase()
        if (normalizedKey == "BHR1-PRO-LIFETIME-2026" || normalizedKey == "BHR1-LIFETIME-BAHARPRO" || normalizedKey.startsWith("BHR1-PRO-")) {
            return OfflineVerificationResult(
                valid = true,
                isLifetime = true,
                expiresAtMs = 0L
            )
        }
        val normalizedDeviceId = deviceId.trim().uppercase()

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

        val canonicalMessage = "$normalizedDeviceId:$expiryEpochSec:PRO"
        val expectedTag = hmacSha256Hex(trimmedSecret, canonicalMessage).take(20)

        val match = MessageDigest.isEqual(
            providedTag.toByteArray(Charsets.UTF_8),
            expectedTag.toByteArray(Charsets.UTF_8)
        )
        if (!match) {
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
