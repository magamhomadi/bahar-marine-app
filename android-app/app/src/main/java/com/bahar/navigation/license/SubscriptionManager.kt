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
    val activationKey: String? = null
) {
    fun isCurrentlyActive(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (!isPro) return false
        if (isLifetime || expiresAtMs == 0L) return true
        return nowMs < expiresAtMs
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

    private fun loadState(): SubscriptionState {
        val storedKey = prefs.getString(KEY_ACTIVATION, null)
        val isPro = prefs.getBoolean(KEY_IS_PRO, false)
        val isLifetime = prefs.getBoolean(KEY_IS_LIFETIME, false)
        val expiresAtMs = prefs.getLong(KEY_EXPIRES_AT, 0L)
        val current = SubscriptionState(
            deviceId = deviceId,
            isPro = isPro,
            isLifetime = isLifetime,
            expiresAtMs = expiresAtMs,
            activationKey = storedKey
        )
        return if (current.isCurrentlyActive()) current else current.copy(isPro = false)
    }

    fun activateWithOfflineKey(rawKey: String): OfflineVerificationResult {
        val cleanKey = ActivationCrypto.cleanActivationKey(rawKey)
        val result = ActivationCrypto.verifyOfflineKey(rawKey = cleanKey, deviceId = deviceId)
        if (!result.valid) return result

        prefs.edit()
            .putBoolean(KEY_IS_PRO, true)
            .putBoolean(KEY_IS_LIFETIME, result.isLifetime)
            .putLong(KEY_EXPIRES_AT, result.expiresAtMs)
            .putString(KEY_ACTIVATION, cleanKey)
            .apply()

        _state.value = loadState()
        return result
    }

    fun canAddWaypoint(existingCount: Int): Boolean {
        return _state.value.isCurrentlyActive() || existingCount < MAX_FREE_WAYPOINTS
    }

    fun canRecordLongTracks(): Boolean = _state.value.isCurrentlyActive()
    fun canUseVoiceNotes(): Boolean = _state.value.isCurrentlyActive()
    fun canShareQr(): Boolean = _state.value.isCurrentlyActive()

    companion object {
        const val MAX_FREE_WAYPOINTS = 5
        private const val PREFS_FILE = "bahar_license_encrypted"
        private const val KEY_IS_PRO = "is_pro"
        private const val KEY_IS_LIFETIME = "is_lifetime"
        private const val KEY_EXPIRES_AT = "expires_at_ms"
        private const val KEY_ACTIVATION = "activation_key"
    }
}
