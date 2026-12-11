package com.bahar.navigation.license

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.bahar.navigation.BuildConfig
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

data class FishermanProfileState(
    val fullName: String = "",
    val phone: String = "",
    val deviceId: String,
    val isRegistered: Boolean = false,
    val registeredAtMs: Long = 0L,
    val firestoreSynced: Boolean = false,
    val lastSyncError: String? = null,
    val termsAcceptedV1: Boolean = false,
    val termsAcceptedAtMs: Long = 0L
)

data class RegistrationSyncOutcome(
    val valid: Boolean,
    val errorMessage: String? = null,
    val syncedToFirestore: Boolean = false,
    val syncErrorDetail: String? = null
)

class FishermanRegistrationManager(context: Context) {

    private val appContext = context.applicationContext
    private val deviceId: String = ActivationCrypto.resolveDeviceId(appContext)

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val prefs by lazy {
        runCatching {
            val masterKey = MasterKey.Builder(appContext)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()

            EncryptedSharedPreferences.create(
                appContext,
                PREFS_FILE,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }.getOrElse {
            appContext.getSharedPreferences("${PREFS_FILE}_fallback", Context.MODE_PRIVATE)
        }
    }

    private val _profile = MutableStateFlow(loadProfile())
    val profile: StateFlow<FishermanProfileState> = _profile.asStateFlow()

    private fun loadProfile(): FishermanProfileState {
        val name = prefs.getString(KEY_FULL_NAME, "")?.trim().orEmpty()
        val phone = prefs.getString(KEY_PHONE, "")?.trim().orEmpty()
        val regAt = prefs.getLong(KEY_REGISTERED_AT, 0L)
        val synced = prefs.getBoolean(KEY_FIRESTORE_SYNCED, false)
        val termsAccepted = prefs.getBoolean(KEY_TERMS_ACCEPTED_V1, false)
        val termsAt = prefs.getLong(KEY_TERMS_ACCEPTED_AT_MS, 0L)
        val registered = name.length >= 2 && phone.length >= 7
        return FishermanProfileState(
            fullName = name,
            phone = phone,
            deviceId = deviceId,
            isRegistered = registered,
            registeredAtMs = regAt,
            firestoreSynced = synced,
            termsAcceptedV1 = termsAccepted,
            termsAcceptedAtMs = termsAt
        )
    }

    fun acceptTermsV1() {
        val nowMs = System.currentTimeMillis()
        prefs.edit()
            .putBoolean(KEY_TERMS_ACCEPTED_V1, true)
            .putLong(KEY_TERMS_ACCEPTED_AT_MS, nowMs)
            .apply()
        _profile.value = loadProfile().copy(lastSyncError = _profile.value.lastSyncError)
    }

    suspend fun registerAndSync(rawName: String, rawPhone: String): RegistrationSyncOutcome {
        val validation = validateRegistrationInput(rawName, rawPhone)
        val (cleanName, cleanPhone) = validation.getOrElse { err ->
            return RegistrationSyncOutcome(
                valid = false,
                errorMessage = err.message ?: "يرجى التحقق من البيانات المدخلة"
            )
        }

        val nowMs = System.currentTimeMillis()
        prefs.edit()
            .putString(KEY_FULL_NAME, cleanName)
            .putString(KEY_PHONE, cleanPhone)
            .putLong(KEY_REGISTERED_AT, nowMs)
            .putBoolean(KEY_FIRESTORE_SYNCED, false)
            .apply()

        _profile.value = loadProfile()

        val syncRes = pushSubscriberToFirestore(
            name = cleanName,
            phone = cleanPhone,
            deviceId = deviceId
        )

        return if (syncRes.isSuccess) {
            prefs.edit().putBoolean(KEY_FIRESTORE_SYNCED, true).apply()
            _profile.value = loadProfile().copy(lastSyncError = null)
            RegistrationSyncOutcome(
                valid = true,
                syncedToFirestore = true
            )
        } else {
            val detail = syncRes.exceptionOrNull()?.localizedMessage
            _profile.value = loadProfile().copy(lastSyncError = detail)
            RegistrationSyncOutcome(
                valid = true,
                syncedToFirestore = false,
                syncErrorDetail = detail
            )
        }
    }

    suspend fun syncPendingIfNeeded(): Boolean {
        val curr = _profile.value
        if (!curr.isRegistered || curr.firestoreSynced) return curr.firestoreSynced

        val syncRes = pushSubscriberToFirestore(
            name = curr.fullName,
            phone = curr.phone,
            deviceId = curr.deviceId
        )
        return if (syncRes.isSuccess) {
            prefs.edit().putBoolean(KEY_FIRESTORE_SYNCED, true).apply()
            _profile.value = loadProfile().copy(lastSyncError = null)
            true
        } else {
            false
        }
    }

    private suspend fun pushSubscriberToFirestore(
        name: String,
        phone: String,
        deviceId: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val docId = "sub_$deviceId"
            val docPath = "${BuildConfig.FIRESTORE_SUBSCRIBERS_DOC_PREFIX}/$docId"

            val fields = JSONObject().apply {
                put("name", JSONObject().put("stringValue", name))
                put("phone", JSONObject().put("stringValue", phone))
                put("deviceId", JSONObject().put("stringValue", deviceId))
                put("plan", JSONObject().put("stringValue", "free"))
                put("status", JSONObject().put("stringValue", "free"))
                put("expiresAt", JSONObject().put("integerValue", "0"))
                put("notes", JSONObject().put("stringValue", "تسجيل ذاتي من التطبيق"))
            }

            val transforms = JSONArray().apply {
                put(
                    JSONObject().apply {
                        put("fieldPath", "createdAt")
                        put("setToServerValue", "REQUEST_TIME")
                    }
                )
                put(
                    JSONObject().apply {
                        put("fieldPath", "updatedAt")
                        put("setToServerValue", "REQUEST_TIME")
                    }
                )
            }

            val writeOp = JSONObject().apply {
                put(
                    "update",
                    JSONObject().apply {
                        put("name", docPath)
                        put("fields", fields)
                    }
                )
                put("updateTransforms", transforms)
                put("currentDocument", JSONObject().put("exists", false))
            }

            val payload = JSONObject().apply {
                put("writes", JSONArray().put(writeOp))
            }

            val reqBody = payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
            val req = Request.Builder()
                .url(BuildConfig.FIRESTORE_COMMIT_URL)
                .post(reqBody)
                .build()

            httpClient.newCall(req).execute().use { resp ->
                val bodyText = resp.body?.string().orEmpty()
                if (resp.isSuccessful) {
                    return@runCatching
                }
                val alreadyExists = resp.code == 409 ||
                    bodyText.contains("ALREADY_EXISTS", ignoreCase = true) ||
                    bodyText.contains("FAILED_PRECONDITION", ignoreCase = true) ||
                    bodyText.contains("Document already exists", ignoreCase = true)
                if (alreadyExists) {
                    return@runCatching
                }
                throw IllegalStateException("Firestore HTTP ${resp.code}: ${bodyText.take(180)}")
            }
        }
    }

    companion object {
        private const val PREFS_FILE = "bahar_fisherman_profile_encrypted"
        private const val KEY_FULL_NAME = "full_name"
        private const val KEY_PHONE = "phone"
        private const val KEY_REGISTERED_AT = "registered_at_ms"
        private const val KEY_FIRESTORE_SYNCED = "firestore_synced"
        private const val KEY_TERMS_ACCEPTED_V1 = "terms_accepted_v1"
        private const val KEY_TERMS_ACCEPTED_AT_MS = "terms_accepted_at_ms"

        private val FIRESTORE_PHONE_REGEX = Regex("""^[0-9+\-\s()]{7,24}$""")

        fun normalizePhoneInput(raw: String): String {
            val sb = StringBuilder(raw.length)
            for (ch in raw) {
                when (ch) {
                    in '\u0660'..'\u0669' -> sb.append(('0'.code + (ch.code - 0x0660)).toChar())
                    in '\u06F0'..'\u06F9' -> sb.append(('0'.code + (ch.code - 0x06F0)).toChar())
                    '\u200B', '\u200C', '\u200D', '\uFEFF', '\u200E', '\u200F',
                    in '\u202A'..'\u202E' -> Unit
                    '–', '—', '−' -> sb.append('-')
                    else -> sb.append(ch)
                }
            }
            val cleaned = sb.toString().trim().replace(Regex("\\s+"), " ")
            return if (cleaned.startsWith("00")) {
                "+" + cleaned.substring(2)
            } else {
                cleaned
            }
        }

        fun validateRegistrationInput(rawName: String, rawPhone: String): Result<Pair<String, String>> {
            val name = rawName.trim().replace(Regex("\\s+"), " ")
            if (name.length < 2) {
                return Result.failure(IllegalArgumentException("يرجى إدخال الاسم الكامل للصياد (حرفان على الأقل)"))
            }
            if (name.length > 80) {
                return Result.failure(IllegalArgumentException("الاسم طويل جداً (الحد الأقصى 80 حرفاً)"))
            }

            val phone = normalizePhoneInput(rawPhone)
            if (phone.isBlank()) {
                return Result.failure(IllegalArgumentException("يرجى إدخال رقم الجوال مع رمز الدولة"))
            }
            if (!phone.startsWith("+")) {
                return Result.failure(
                    IllegalArgumentException("يرجى كتابة رمز الدولة في البداية (مثال: +9665... أو +9677...)")
                )
            }
            if (!FIRESTORE_PHONE_REGEX.matches(phone)) {
                return Result.failure(
                    IllegalArgumentException("رقم الجوال يحتوي على رموز غير صالحة أو يتجاوز 24 خانة")
                )
            }
            val digitsOnly = phone.count { it in '0'..'9' }
            if (digitsOnly < 9 || digitsOnly > 16) {
                return Result.failure(
                    IllegalArgumentException("رقم الجوال مع رمز الدولة يجب أن يحتوي على 9 إلى 16 رقماً")
                )
            }
            return Result.success(name to phone)
        }

        fun buildWhatsAppRequestMessage(name: String, phone: String, deviceId: String): String {
            return buildString {
                appendLine("السلام عليكم، أرغب بطلب كود التفعيل لباقة Pro في تطبيق \"بحّار\" للملاحة البحرية:")
                appendLine("• الاسم: $name")
                appendLine("• رقم الجوال: $phone")
                append("• معرّف الجهاز (Device ID): $deviceId")
            }
        }

        fun openWhatsAppActivationRequest(
            context: Context,
            name: String,
            phone: String,
            deviceId: String
        ): Result<Unit> {
            return runCatching {
                val rawWa = BuildConfig.SUPPORT_WHATSAPP_PHONE.trim()
                val waDigits = if (rawWa.contains('X', ignoreCase = true)) {
                    rawWa.replace(Regex("[^0-9Xx]"), "")
                } else {
                    rawWa.replace(Regex("[^0-9]"), "")
                }
                val message = buildWhatsAppRequestMessage(name, phone, deviceId)
                val encoded = Uri.encode(message)
                val url = if (waDigits.length >= 7) {
                    "https://wa.me/$waDigits?text=$encoded"
                } else {
                    "https://wa.me/?text=$encoded"
                }
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }
        }
    }
}
