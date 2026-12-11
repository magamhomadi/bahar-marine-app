package com.bahar.navigation.license

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SubscriptionState(
    val deviceId: String,
    val isPro: Boolean,
    val isLifetime: Boolean,
    val expiresAtMs: Long,
    val activationKey: String? = null,
    val lastKnownTimeMs: Long = 0L,
    val isClockTampered: Boolean = false
) {
    fun effectiveNowMs(wallNowMs: Long = System.currentTimeMillis()): Long {
        return maxOf(wallNowMs, lastKnownTimeMs)
    }

    fun isCurrentlyActive(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (!isPro) return false
        if (isLifetime || expiresAtMs == 0L) return true
        if (isClockTampered) return false
        val effectiveNow = maxOf(nowMs, lastKnownTimeMs)
        return effectiveNow < expiresAtMs
    }

    fun remainingDays(nowMs: Long = System.currentTimeMillis()): Int {
        if (!isPro || isLifetime || expiresAtMs <= 0L) return Int.MAX_VALUE
        val effectiveNow = maxOf(nowMs, lastKnownTimeMs)
        val diff = expiresAtMs - effectiveNow
        if (diff <= 0L) return 0
        return ((diff + DAY_MS - 1L) / DAY_MS).toInt()
    }

    fun isExpiringSoon(
        daysThreshold: Int = EXPIRY_REMINDER_DAYS,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (!isCurrentlyActive(nowMs)) return false
        if (isLifetime || expiresAtMs <= 0L) return false
        val effectiveNow = maxOf(nowMs, lastKnownTimeMs)
        val diff = expiresAtMs - effectiveNow
        return diff in 1L..(daysThreshold.toLong() * DAY_MS)
    }

    companion object {
        const val DAY_MS = 24L * 60L * 60L * 1000L
        const val EXPIRY_REMINDER_DAYS = 5
    }
}

class SubscriptionManager(context: Context) {

    private val deviceId: String = ActivationCrypto.resolveDeviceId(context)

    private val prefs by lazy {
        val appCtx = context.applicationContext
        runCatching {
            val masterKey = MasterKey.Builder(appCtx)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()

            EncryptedSharedPreferences.create(
                appCtx,
                PREFS_FILE,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }.getOrElse {
            appCtx.getSharedPreferences("${PREFS_FILE}_fallback", Context.MODE_PRIVATE)
        }
    }

    private val _state = MutableStateFlow(loadState())
    val state: StateFlow<SubscriptionState> = _state.asStateFlow()

    /**
     * يحافظ على آخر طابع زمني معروف محلياً في EncryptedSharedPreferences
     * لمنع إرجاع ساعة الجهاز للخلف لتجاوز تاريخ انتهاء الاشتراك الأوفلاين.
     */
    private fun syncLastKnownTime(wallNowMs: Long = System.currentTimeMillis()): Pair<Long, Boolean> {
        val storedLastKnown = prefs.getLong(KEY_LAST_KNOWN_TIME, 0L)
        if (wallNowMs <= 0L) {
            return storedLastKnown.coerceAtLeast(0L) to (storedLastKnown > 0L)
        }
        if (storedLastKnown > 0L && wallNowMs + CLOCK_ROLLBACK_TOLERANCE_MS < storedLastKnown) {
            return storedLastKnown to true
        }
        val highWater = maxOf(wallNowMs, storedLastKnown)
        if (highWater > storedLastKnown) {
            prefs.edit().putLong(KEY_LAST_KNOWN_TIME, highWater).apply()
        }
        return highWater to false
    }

    private fun loadState(): SubscriptionState {
        val (effectiveNow, clockTampered) = syncLastKnownTime()
        val storedKey = prefs.getString(KEY_ACTIVATION, null)
        val isPro = prefs.getBoolean(KEY_IS_PRO, false)
        val isLifetime = prefs.getBoolean(KEY_IS_LIFETIME, false)
        val expiresAtMs = prefs.getLong(KEY_EXPIRES_AT, 0L)
        val current = SubscriptionState(
            deviceId = deviceId,
            isPro = isPro,
            isLifetime = isLifetime,
            expiresAtMs = expiresAtMs,
            activationKey = storedKey,
            lastKnownTimeMs = effectiveNow,
            isClockTampered = clockTampered
        )
        return if (current.isCurrentlyActive(effectiveNow)) {
            current
        } else {
            current.copy(isPro = false)
        }
    }

    fun refreshClockGuard() {
        _state.value = loadState()
    }

    fun activateWithOfflineKey(rawKey: String): OfflineVerificationResult {
        val (effectiveNow, clockTampered) = syncLastKnownTime()
        val cleanKey = ActivationCrypto.cleanActivationKey(rawKey)
        val result = ActivationCrypto.verifyOfflineKey(
            rawKey = cleanKey,
            deviceId = deviceId,
            nowMs = effectiveNow
        )
        if (!result.valid) {
            _state.value = loadState()
            return result
        }
        if (clockTampered && !result.isLifetime) {
            _state.value = loadState()
            return OfflineVerificationResult(
                valid = false,
                reason = "تم رصد إرجاع ساعة الجهاز للخلف — اضبط التاريخ والوقت الصحيحين ثم أعد التفعيل"
            )
        }

        prefs.edit()
            .putBoolean(KEY_IS_PRO, true)
            .putBoolean(KEY_IS_LIFETIME, result.isLifetime)
            .putLong(KEY_EXPIRES_AT, result.expiresAtMs)
            .putString(KEY_ACTIVATION, cleanKey)
            .putLong(KEY_LAST_KNOWN_TIME, effectiveNow)
            .apply()

        _state.value = loadState()
        return result
    }

    fun canAddWaypoint(existingCount: Int): Boolean {
        return _state.value.isCurrentlyActive() || existingCount < MAX_FREE_WAYPOINTS
    }

    // الخطة المجانية تسمح بحفظ مسار الرحلة
    fun canRecordLongTracks(): Boolean = true
    fun canRecordTripTrack(): Boolean = true

    // مزايا باقة بحّار Pro
    fun canDownloadCoastalMaps30Km(): Boolean = _state.value.isCurrentlyActive()
    fun canAccess5DayWeather(): Boolean = _state.value.isCurrentlyActive()
    fun canUseNearbyBoatChat(): Boolean = _state.value.isCurrentlyActive()
    fun canUseVoiceNotes(): Boolean = _state.value.isCurrentlyActive()
    fun canShareQr(): Boolean = _state.value.isCurrentlyActive()

    companion object {
        const val MAX_FREE_WAYPOINTS = 5
        private const val CLOCK_ROLLBACK_TOLERANCE_MS = 10L * 60L * 1000L
        private const val PREFS_FILE = "bahar_license_encrypted"
        private const val KEY_IS_PRO = "is_pro"
        private const val KEY_IS_LIFETIME = "is_lifetime"
        private const val KEY_EXPIRES_AT = "expires_at_ms"
        private const val KEY_ACTIVATION = "activation_key"
        private const val KEY_LAST_KNOWN_TIME = "last_known_time_ms"
    }
}
