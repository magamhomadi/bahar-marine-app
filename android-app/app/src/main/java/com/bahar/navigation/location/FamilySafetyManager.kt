package com.bahar.navigation.location

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.bahar.navigation.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class FamilyContact(
    val name: String,
    val phone: String
)

data class FamilySafetyProfile(
    val boatOrFisherName: String = "",
    val contacts: List<FamilyContact> = emptyList()
) {
    val isConfigured: Boolean
        get() = boatOrFisherName.isNotBlank() && contacts.any { it.phone.isNotBlank() }
}

data class ActiveFamilySafetyTrip(
    val isActive: Boolean = false,
    val notifyFamilyEnabled: Boolean = false,
    val destinationLabel: String = "",
    val departureLat: Double? = null,
    val departureLon: Double? = null,
    val departureTimeMs: Long = 0L,
    val expectedReturnTimeMs: Long = 0L,
    val reminderFired: Boolean = false,
    val pendingSafeReturnMessage: String? = null
)

class FamilySafetyManager(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _profile = MutableStateFlow(loadProfile())
    val profile: StateFlow<FamilySafetyProfile> = _profile.asStateFlow()

    private val _safetyTrip = MutableStateFlow(loadSafetyTrip())
    val safetyTrip: StateFlow<ActiveFamilySafetyTrip> = _safetyTrip.asStateFlow()

    fun saveProfile(boatOrFisherName: String, contacts: List<FamilyContact>) {
        val cleanedContacts = contacts
            .map { FamilyContact(name = it.name.trim(), phone = it.phone.trim()) }
            .filter { it.phone.isNotBlank() }
        val updated = FamilySafetyProfile(
            boatOrFisherName = boatOrFisherName.trim(),
            contacts = cleanedContacts
        )
        val arr = JSONArray()
        for (c in updated.contacts) {
            arr.put(JSONObject().apply {
                put("name", c.name)
                put("phone", c.phone)
            })
        }
        val payload = JSONObject().apply {
            put("boatName", updated.boatOrFisherName)
            put("contacts", arr)
        }
        prefs.edit().putString(KEY_PROFILE_JSON, payload.toString()).apply()
        _profile.value = updated
    }

    fun startSafetyTrip(
        notifyFamilyEnabled: Boolean,
        destinationLabel: String,
        lat: Double?,
        lon: Double?,
        departureTimeMs: Long,
        expectedReturnTimeMs: Long
    ) {
        val trip = ActiveFamilySafetyTrip(
            isActive = true,
            notifyFamilyEnabled = notifyFamilyEnabled,
            destinationLabel = destinationLabel.trim().ifBlank { "رحلة صيد بحرية" },
            departureLat = lat,
            departureLon = lon,
            departureTimeMs = departureTimeMs,
            expectedReturnTimeMs = expectedReturnTimeMs,
            reminderFired = false,
            pendingSafeReturnMessage = null
        )
        saveSafetyTrip(trip)
        _safetyTrip.value = trip
        if (notifyFamilyEnabled && expectedReturnTimeMs > departureTimeMs) {
            scheduleReturnReminder(expectedReturnTimeMs)
        }
    }

    fun markReminderFired() {
        val curr = _safetyTrip.value
        if (!curr.isActive) return
        val updated = curr.copy(reminderFired = true)
        saveSafetyTrip(updated)
        _safetyTrip.value = updated
    }

    fun queuePendingSafeReturn(message: String) {
        cancelReturnReminder()
        val updated = _safetyTrip.value.copy(
            isActive = false,
            pendingSafeReturnMessage = message
        )
        saveSafetyTrip(updated)
        _safetyTrip.value = updated
    }

    fun completeSafeReturnAndClear() {
        cancelReturnReminder()
        val cleared = ActiveFamilySafetyTrip()
        saveSafetyTrip(cleared)
        _safetyTrip.value = cleared
    }

    fun endSafetyTripWithoutPending() {
        cancelReturnReminder()
        val cleared = ActiveFamilySafetyTrip()
        saveSafetyTrip(cleared)
        _safetyTrip.value = cleared
    }

    fun buildDepartureMessage(
        destinationLabel: String,
        lat: Double?,
        lon: Double?,
        departureTimeMs: Long,
        expectedReturnTimeMs: Long
    ): String {
        val p = _profile.value
        val boatLabel = p.boatOrFisherName.ifBlank { "قارب بحّار" }
        val fmt = SimpleDateFormat("hh:mm a (dd/MM)", Locale("ar"))
        val depStr = fmt.format(Date(departureTimeMs))
        val retStr = fmt.format(Date(expectedReturnTimeMs))
        val coordsStr = if (lat != null && lon != null && (lat != 0.0 || lon != 0.0)) {
            "${"%.4f".format(Locale.US, lat)}, ${"%.4f".format(Locale.US, lon)}"
        } else {
            "الميناء"
        }
        return buildString {
            appendLine("إشعار إبحار - تطبيق بحّار ⚓")
            appendLine("الصياد / القارب: $boatLabel")
            appendLine("وقت الإبحار: $depStr")
            appendLine("الوجهة: ${destinationLabel.ifBlank { "منطقة الصيد" }}")
            appendLine("إحداثيات الانطلاق: $coordsStr")
            appendLine("وقت العودة المتوقع: $retStr")
            append("نسأل الله السلامة والعودة بسلام.")
        }
    }

    fun buildSafeReturnMessage(arrivalTimeMs: Long = System.currentTimeMillis()): String {
        val p = _profile.value
        val boatLabel = p.boatOrFisherName.ifBlank { "قارب بحّار" }
        val fmt = SimpleDateFormat("hh:mm a (dd/MM)", Locale("ar"))
        val arrStr = fmt.format(Date(arrivalTimeMs))
        return buildString {
            appendLine("رسالة طمأنة - تطبيق بحّار ✅⚓")
            appendLine("الحمد لله، وصلت بسلام ($boatLabel).")
            append("وقت الوصول: $arrStr")
        }
    }

    fun scheduleReturnReminder(expectedReturnTimeMs: Long) {
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val reminderAtMs = expectedReturnTimeMs - REMINDER_LEAD_MS
        if (reminderAtMs <= System.currentTimeMillis() + 5_000L) return

        val intent = Intent(appContext, ReturnReminderReceiver::class.java).apply {
            putExtra(EXTRA_EXPECTED_RETURN_MS, expectedReturnTimeMs)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            appContext,
            REQUEST_CODE_RETURN_REMINDER,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (alarmManager.canScheduleExactAlarms()) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminderAtMs, pendingIntent)
                } else {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminderAtMs, pendingIntent)
                }
            } else {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminderAtMs, pendingIntent)
            }
        }
    }

    fun cancelReturnReminder() {
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(appContext, ReturnReminderReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            appContext,
            REQUEST_CODE_RETURN_REMINDER,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            runCatching { alarmManager.cancel(pendingIntent) }
            pendingIntent.cancel()
        }
    }

    fun postSafeReturnCoverageRestoredNotification() {
        postSafetyNotification(
            context = appContext,
            notificationId = NOTIF_ID_SAFE_RETURN_READY,
            title = "عادت تغطية الشبكة — أرسل (وصلت بسلام)",
            body = "اضغط لإرسال رسالة طمأنة سريعة للأهل فور توفر الشبكة."
        )
    }

    private fun loadProfile(): FamilySafetyProfile {
        val raw = prefs.getString(KEY_PROFILE_JSON, null) ?: return FamilySafetyProfile()
        return runCatching {
            val json = JSONObject(raw)
            val arr = json.optJSONArray("contacts") ?: JSONArray()
            val list = mutableListOf<FamilyContact>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val phone = obj.optString("phone", "").trim()
                if (phone.isNotBlank()) {
                    list.add(
                        FamilyContact(
                            name = obj.optString("name", "").trim(),
                            phone = phone
                        )
                    )
                }
            }
            FamilySafetyProfile(
                boatOrFisherName = json.optString("boatName", "").trim(),
                contacts = list
            )
        }.getOrDefault(FamilySafetyProfile())
    }

    private fun saveSafetyTrip(trip: ActiveFamilySafetyTrip) {
        val payload = JSONObject().apply {
            put("isActive", trip.isActive)
            put("notifyEnabled", trip.notifyFamilyEnabled)
            put("dest", trip.destinationLabel)
            if (trip.departureLat != null) put("lat", trip.departureLat)
            if (trip.departureLon != null) put("lon", trip.departureLon)
            put("depMs", trip.departureTimeMs)
            put("retMs", trip.expectedReturnTimeMs)
            put("remFired", trip.reminderFired)
            if (!trip.pendingSafeReturnMessage.isNullOrBlank()) {
                put("pendingMsg", trip.pendingSafeReturnMessage)
            }
        }
        prefs.edit().putString(KEY_TRIP_JSON, payload.toString()).apply()
    }

    private fun loadSafetyTrip(): ActiveFamilySafetyTrip {
        val raw = prefs.getString(KEY_TRIP_JSON, null) ?: return ActiveFamilySafetyTrip()
        return runCatching {
            val json = JSONObject(raw)
            val lat = if (json.has("lat")) json.optDouble("lat") else null
            val lon = if (json.has("lon")) json.optDouble("lon") else null
            ActiveFamilySafetyTrip(
                isActive = json.optBoolean("isActive", false),
                notifyFamilyEnabled = json.optBoolean("notifyEnabled", false),
                destinationLabel = json.optString("dest", ""),
                departureLat = lat,
                departureLon = lon,
                departureTimeMs = json.optLong("depMs", 0L),
                expectedReturnTimeMs = json.optLong("retMs", 0L),
                reminderFired = json.optBoolean("remFired", false),
                pendingSafeReturnMessage = json.optString("pendingMsg", "").takeIf { it.isNotBlank() }
            )
        }.getOrDefault(ActiveFamilySafetyTrip())
    }

    companion object {
        private const val PREFS_NAME = "bahar_family_safety_prefs"
        private const val KEY_PROFILE_JSON = "family_profile_json"
        private const val KEY_TRIP_JSON = "active_safety_trip_json"
        const val REMINDER_LEAD_MS = 30L * 60_000L
        const val EXTRA_EXPECTED_RETURN_MS = "extra_expected_return_ms"
        private const val REQUEST_CODE_RETURN_REMINDER = 5201
        private const val CHANNEL_ID = "bahar_family_safety_channel"
        const val NOTIF_ID_RETURN_REMINDER = 5301
        const val NOTIF_ID_SAFE_RETURN_READY = 5302

        fun formatExpectedReturnTime(epochMs: Long): String {
            if (epochMs <= 0L) return "--:--"
            return SimpleDateFormat("hh:mm a", Locale("ar")).format(Date(epochMs))
        }

        fun sendViaWhatsApp(context: Context, phone: String?, message: String): Boolean {
            val digits = sanitizePhoneForWhatsApp(phone)
            if (digits.isNotBlank()) {
                val url = "https://api.whatsapp.com/send?phone=$digits&text=${Uri.encode(message)}"
                val directIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (runCatching { context.startActivity(directIntent) }.isSuccess) {
                    return true
                }
            }

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, message)
                setPackage("com.whatsapp")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(shareIntent) }.isSuccess) {
                return true
            }

            val fallbackChooser = Intent.createChooser(
                Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, message)
                },
                "إرسال إشعار الأهل"
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return runCatching { context.startActivity(fallbackChooser) }.isSuccess
        }

        fun sendViaSms(context: Context, phones: List<String>, message: String): Boolean {
            val cleaned = phones.map { raw ->
                raw.trim().filter { it.isDigit() || it == '+' }
            }.filter { it.isNotBlank() }
            val recipientStr = cleaned.joinToString(";")
            val smsUri = Uri.parse("smsto:$recipientStr")
            val smsIntent = Intent(Intent.ACTION_SENDTO, smsUri).apply {
                putExtra("sms_body", message)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return runCatching { context.startActivity(smsIntent) }.isSuccess
        }

        private fun sanitizePhoneForWhatsApp(rawPhone: String?): String {
            if (rawPhone.isNullOrBlank()) return ""
            val digitsOnly = rawPhone.filter { it.isDigit() }
            return if (digitsOnly.startsWith("00")) {
                digitsOnly.drop(2)
            } else {
                digitsOnly
            }
        }

        fun postSafetyNotification(
            context: Context,
            notificationId: Int,
            title: String,
            body: String
        ) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "سلامة الصياد وإشعارات الأهل",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "تنبيهات موعد العودة وتذكير إرسال رسالة الوصول بسلام"
                    enableVibration(true)
                }
                nm.createNotificationChannel(channel)
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) return
            }

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val soundUri = runCatching {
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            }.getOrNull()

            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)

            if (soundUri != null) {
                builder.setSound(soundUri)
            }

            runCatching { nm.notify(notificationId, builder.build()) }
        }
    }
}

class ReturnReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val expectedReturnMs = intent?.getLongExtra(
            FamilySafetyManager.EXTRA_EXPECTED_RETURN_MS,
            0L
        ) ?: 0L
        val timeLabel = FamilySafetyManager.formatExpectedReturnTime(expectedReturnMs)
        FamilySafetyManager.postSafetyNotification(
            context = context,
            notificationId = FamilySafetyManager.NOTIF_ID_RETURN_REMINDER,
            title = "تنبيه موعد العودة (باقي 30 دقيقة) ⚓",
            body = "اقترب موعد العودة المتوقع ($timeLabel). تذكر التوجه للميناء والضغط على \"وصلت بسلام\" عند الوصول."
        )
    }
}
