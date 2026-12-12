package com.bahar.navigation.data

import android.content.Context
import android.util.Log
import com.bahar.navigation.BuildConfig
import com.bahar.navigation.data.local.AppDatabase
import com.bahar.navigation.data.local.ImportedInvoiceEntity
import com.bahar.navigation.data.local.TripCatchEntity
import com.bahar.navigation.license.FishermanRegistrationManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.roundToLong

data class TraderInvoiceLineItem(
    val fishName: String,
    val weight: Double,
    val unitPrice: Double,
    val total: Double
)

data class PendingTraderInvoice(
    val firestoreDocId: String,
    val invoiceId: String,
    val traderName: String,
    val fishermanPhone: String,
    val fishermanName: String,
    val totalAmount: Double,
    val notes: String = "",
    val createdAtIso: String = "",
    val items: List<TraderInvoiceLineItem>
)

object CustomFishSpeciesStore {
    private const val PREFS_FILE = "bahar_custom_fish_species"
    private const val KEY_SPECIES_JSON = "species_list_json"

    val DEFAULT_FISH_SPECIES = listOf(
        "كنعد",
        "هامور",
        "شعري",
        "سبيطي",
        "ناجل",
        "صافي",
        "تونة"
    )

    fun getCustomSpecies(context: Context): List<String> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_SPECIES_JSON, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val result = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val item = arr.optString(i, "").trim()
                if (item.isNotEmpty() && item !in result) {
                    result.add(item)
                }
            }
            result
        }.getOrDefault(emptyList())
    }

    fun getAllSelectableSpecies(context: Context): List<String> {
        val combined = mutableListOf<String>()
        for (name in DEFAULT_FISH_SPECIES) {
            if (name !in combined) combined.add(name)
        }
        for (custom in getCustomSpecies(context)) {
            if (custom !in combined) combined.add(custom)
        }
        return combined
    }

    fun addSpecies(context: Context, names: List<String>) {
        if (names.isEmpty()) return
        val existingCustom = getCustomSpecies(context).toMutableList()
        var changed = false
        for (rawName in names) {
            val clean = rawName.trim()
            if (clean.isNotEmpty() && clean !in DEFAULT_FISH_SPECIES && clean !in existingCustom) {
                existingCustom.add(clean)
                changed = true
            }
        }
        if (changed) {
            val arr = JSONArray()
            for (item in existingCustom.takeLast(60)) {
                arr.put(item)
            }
            val prefs = context.applicationContext.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
            prefs.edit().putString(KEY_SPECIES_JSON, arr.toString()).apply()
        }
    }
}

object TraderInvoiceManager {
    private const val TAG = "TraderInvoiceManager"

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(14, TimeUnit.SECONDS)
            .writeTimeout(14, TimeUnit.SECONDS)
            .build()
    }

    /**
     * Generates normalized phone variants so invoices match regardless of +966 / 00966 / 05 / digits formatting.
     */
    fun normalizePhoneVariants(rawPhone: String): List<String> {
        val clean = FishermanRegistrationManager.normalizePhoneInput(rawPhone)
        if (clean.isBlank()) return emptyList()

        val variants = linkedSetOf<String>()
        variants.add(clean)

        val compact = clean.replace(Regex("[\\s\\-()]"), "")
        if (compact.isNotBlank()) variants.add(compact)

        val digitsOnly = compact.filter { it in '0'..'9' }
        if (digitsOnly.length >= 7) {
            variants.add(digitsOnly)
            variants.add("+$digitsOnly")
            variants.add("00$digitsOnly")

            val commonPrefixes = listOf("966", "967", "971", "973", "974", "968", "965", "20")
            for (cc in commonPrefixes) {
                if (digitsOnly.startsWith(cc) && digitsOnly.length > cc.length + 5) {
                    val national = digitsOnly.substring(cc.length)
                    variants.add(national)
                    if (!national.startsWith("0")) {
                        variants.add("0$national")
                    }
                }
            }
            if (digitsOnly.startsWith("0") && digitsOnly.length >= 9) {
                val withoutZero = digitsOnly.substring(1)
                variants.add(withoutZero)
                variants.add("+966$withoutZero")
                variants.add("+967$withoutZero")
            }
        }

        return variants.take(10)
    }

    suspend fun fetchPendingInvoicesForPhone(
        context: Context,
        rawPhone: String,
        db: AppDatabase
    ): List<PendingTraderInvoice> = withContext(Dispatchers.IO) {
        val variants = normalizePhoneVariants(rawPhone)
        if (variants.isEmpty()) return@withContext emptyList()

        val importedIds = runCatching {
            db.tripAccountingDao().getImportedInvoiceIds().toSet()
        }.getOrDefault(emptySet())

        val phoneArrayValues = JSONArray().apply {
            for (v in variants) {
                put(JSONObject().put("stringValue", v))
            }
        }

        val queryPayload = JSONObject().apply {
            put(
                "structuredQuery",
                JSONObject().apply {
                    put("from", JSONArray().put(JSONObject().put("collectionId", "trader_invoices")))
                    put(
                        "where",
                        JSONObject().apply {
                            put(
                                "compositeFilter",
                                JSONObject().apply {
                                    put("op", "AND")
                                    put(
                                        "filters",
                                        JSONArray().apply {
                                            put(
                                                JSONObject().put(
                                                    "fieldFilter",
                                                    JSONObject().apply {
                                                        put("field", JSONObject().put("fieldPath", "status"))
                                                        put("op", "EQUAL")
                                                        put("value", JSONObject().put("stringValue", "pending"))
                                                    }
                                                )
                                            )
                                            put(
                                                JSONObject().put(
                                                    "fieldFilter",
                                                    JSONObject().apply {
                                                        put("field", JSONObject().put("fieldPath", "fishermanPhone"))
                                                        put("op", "IN")
                                                        put(
                                                            "value",
                                                            JSONObject().put(
                                                                "arrayValue",
                                                                JSONObject().put("values", phoneArrayValues)
                                                            )
                                                        )
                                                    }
                                                )
                                            )
                                        }
                                    )
                                }
                            )
                        }
                    )
                    put("limit", 25)
                }
            )
        }

        runCatching {
            val reqBody = queryPayload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
            val req = Request.Builder()
                .url(BuildConfig.FIRESTORE_RUN_QUERY_URL)
                .post(reqBody)
                .header("User-Agent", "BaharMarineApp/1.7.3 (Android)")
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    Log.w(TAG, "runQuery trader_invoices HTTP ${resp.code}")
                    return@runCatching emptyList()
                }
                val text = resp.body?.string().orEmpty()
                if (text.isBlank()) return@runCatching emptyList()

                val rows = JSONArray(text)
                val parsedList = mutableListOf<PendingTraderInvoice>()

                for (i in 0 until rows.length()) {
                    val row = rows.optJSONObject(i) ?: continue
                    val doc = row.optJSONObject("document") ?: continue
                    val docName = doc.optString("name", "")
                    val firestoreDocId = docName.substringAfterLast('/').trim()
                    if (firestoreDocId.isEmpty()) continue

                    val fields = doc.optJSONObject("fields") ?: continue
                    val status = readString(fields, "status").lowercase()
                    if (status != "pending") continue

                    val invoiceId = readString(fields, "invoiceId").ifBlank { firestoreDocId }
                    if (invoiceId in importedIds) continue

                    val traderName = readString(fields, "traderName").ifBlank { "تاجر أسماك" }
                    val fishermanPhone = readString(fields, "fishermanPhone")
                    val fishermanName = readString(fields, "fishermanName")
                    val notes = readString(fields, "notes")
                    val createdAtIso = fields.optJSONObject("createdAt")?.optString("timestampValue", "").orEmpty()

                    val items = parseInvoiceItems(fields)
                    if (items.isEmpty()) continue

                    val explicitTotal = readDouble(fields, "totalAmount")
                    val computedTotal = items.sumOf { it.total }
                    val finalTotal = if (explicitTotal != null && explicitTotal > 0.0) explicitTotal else computedTotal

                    parsedList.add(
                        PendingTraderInvoice(
                            firestoreDocId = firestoreDocId,
                            invoiceId = invoiceId,
                            traderName = traderName,
                            fishermanPhone = fishermanPhone,
                            fishermanName = fishermanName,
                            totalAmount = (finalTotal * 100.0).roundToLong() / 100.0,
                            notes = notes,
                            createdAtIso = createdAtIso,
                            items = items
                        )
                    )
                }

                parsedList
            }
        }.getOrElse { err ->
            Log.d(TAG, "Offline or error fetching pending invoices: ${err.message}")
            emptyList()
        }
    }

    suspend fun markInvoiceImportedInFirestore(firestoreDocId: String): Boolean = withContext(Dispatchers.IO) {
        if (firestoreDocId.isBlank()) return@withContext false
        val url = "${BuildConfig.FIRESTORE_TRADER_INVOICES_URL}/$firestoreDocId?updateMask.fieldPaths=status"
        val payload = JSONObject().apply {
            put(
                "fields",
                JSONObject().put("status", JSONObject().put("stringValue", "imported"))
            )
        }
        runCatching {
            val reqBody = payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
            val req = Request.Builder()
                .url(url)
                .patch(reqBody)
                .header("User-Agent", "BaharMarineApp/1.7.3 (Android)")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                resp.isSuccessful
            }
        }.getOrElse { err ->
            Log.w(TAG, "Failed to PATCH invoice status to imported: ${err.message}")
            false
        }
    }

    suspend fun importInvoiceIntoAccounting(
        context: Context,
        db: AppDatabase,
        invoice: PendingTraderInvoice,
        targetAccountingId: Long
    ): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val dao = db.tripAccountingDao()
            if (dao.isInvoiceImported(invoice.invoiceId)) {
                throw IllegalStateException("تم استيراد الفاتورة #${invoice.invoiceId} مسبقاً")
            }
            val accounting = dao.getAccountingById(targetAccountingId)
                ?: throw IllegalStateException("تعذر العثور على دفتر الحساب المختار")

            val now = System.currentTimeMillis()
            val catchEntities = invoice.items.map { item ->
                TripCatchEntity(
                    accountingId = targetAccountingId,
                    fishName = item.fishName,
                    quantityOrWeight = item.weight,
                    unitLabel = "كجم",
                    unitPrice = item.unitPrice,
                    totalPrice = if (item.total > 0.0) item.total else (item.weight * item.unitPrice),
                    createdAtMs = now
                )
            }

            dao.insertCatches(catchEntities)

            val updatedImportedId = if (accounting.importedInvoiceId.isBlank()) {
                invoice.invoiceId
            } else {
                "${accounting.importedInvoiceId},${invoice.invoiceId}"
            }
            val invoiceNote = "فاتورة تاجر #${invoice.invoiceId} (${invoice.traderName})"
            val updatedNotes = if (accounting.notes.isBlank()) {
                invoiceNote
            } else if (!accounting.notes.contains(invoice.invoiceId)) {
                "${accounting.notes} • $invoiceNote"
            } else {
                accounting.notes
            }

            dao.updateAccounting(
                accounting.copy(
                    importedInvoiceId = updatedImportedId.take(250),
                    notes = updatedNotes.take(300),
                    updatedAtMs = now
                )
            )

            dao.insertImportedInvoice(
                ImportedInvoiceEntity(
                    invoiceId = invoice.invoiceId,
                    firestoreDocId = invoice.firestoreDocId,
                    accountingId = targetAccountingId,
                    traderName = invoice.traderName,
                    totalAmount = invoice.totalAmount,
                    importedAtMs = now
                )
            )

            CustomFishSpeciesStore.addSpecies(context, invoice.items.map { it.fishName })

            // Best-effort remote status sync; local Room imported_invoices prevents duplicates even if offline
            markInvoiceImportedInFirestore(invoice.firestoreDocId)

            targetAccountingId
        }
    }

    private fun parseInvoiceItems(fields: JSONObject): List<TraderInvoiceLineItem> {
        val values = fields.optJSONObject("items")
            ?.optJSONObject("arrayValue")
            ?.optJSONArray("values")
            ?: return emptyList()

        val result = mutableListOf<TraderInvoiceLineItem>()
        for (j in 0 until values.length()) {
            val mapFields = values.optJSONObject(j)
                ?.optJSONObject("mapValue")
                ?.optJSONObject("fields")
                ?: continue
            val fishName = readString(mapFields, "fishName").trim()
            val weight = readDouble(mapFields, "weight") ?: 0.0
            val unitPrice = readDouble(mapFields, "unitPrice") ?: 0.0
            val explicitTotal = readDouble(mapFields, "total")
            val total = explicitTotal ?: (weight * unitPrice)
            if (fishName.isNotEmpty() && weight > 0.0) {
                result.add(
                    TraderInvoiceLineItem(
                        fishName = fishName,
                        weight = weight,
                        unitPrice = unitPrice,
                        total = total
                    )
                )
            }
        }
        return result
    }

    private fun readString(fields: JSONObject, key: String): String {
        return fields.optJSONObject(key)?.optString("stringValue", "") ?: ""
    }

    private fun readDouble(fields: JSONObject, key: String): Double? {
        val obj = fields.optJSONObject(key) ?: return null
        if (obj.has("doubleValue")) return obj.optDouble("doubleValue")
        if (obj.has("integerValue")) return obj.optString("integerValue").toDoubleOrNull()
        return null
    }
}
