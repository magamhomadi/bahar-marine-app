package com.bahar.navigation.license

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.bahar.navigation.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object RemoteSubscriptionChecker {
    private const val TAG = "RemoteSubChecker"
    private const val PERIODIC_WORK_NAME = "bahar_remote_subscription_status_sync"

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    /**
     * Checks Firestore subscription_status/{deviceId} when internet is available.
     * Returns true if the server explicitly marked the subscription revoked/inactive.
     */
    suspend fun checkNow(
        context: Context,
        subscriptionManager: SubscriptionManager = SubscriptionManager(context)
    ): Boolean = withContext(Dispatchers.IO) {
        val deviceId = ActivationCrypto.resolveDeviceId(context)
        val url = "${BuildConfig.FIRESTORE_SUBSCRIPTION_STATUS_URL}/$deviceId"
        val req = Request.Builder()
            .url(url)
            .get()
            .header("User-Agent", "BaharMarineApp/1.7.3 (Android)")
            .build()

        runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (resp.code == 404) {
                    return@runCatching false
                }
                if (!resp.isSuccessful) {
                    Log.w(TAG, "Subscription status check HTTP ${resp.code}")
                    return@runCatching false
                }
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return@runCatching false
                val doc = JSONObject(body)
                val fields = doc.optJSONObject("fields") ?: return@runCatching false

                val status = fields.optJSONObject("status")
                    ?.optString("stringValue", "")
                    ?.trim()
                    ?.lowercase()
                    .orEmpty()

                val isActiveObj = fields.optJSONObject("isActive")
                val isActive = if (isActiveObj != null && isActiveObj.has("booleanValue")) {
                    isActiveObj.optBoolean("booleanValue", true)
                } else {
                    true
                }

                if (status == "revoked" || status == "suspended" || !isActive) {
                    subscriptionManager.revokeFromServer(SubscriptionManager.DEFAULT_REVOCATION_MESSAGE)
                    true
                } else {
                    if (status == "active" && isActive) {
                        subscriptionManager.clearAdminRevocationFlagIfReactivated()
                    }
                    false
                }
            }
        }.getOrElse { err ->
            Log.d(TAG, "Offline or transient error checking subscription status: ${err.message}")
            false
        }
    }

    fun schedulePeriodicSync(context: Context) {
        runCatching {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<RemoteSubscriptionSyncWorker>(
                15,
                TimeUnit.MINUTES
            )
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }.onFailure { err ->
            Log.w(TAG, "Failed to schedule WorkManager sync: ${err.message}")
        }
    }
}

class RemoteSubscriptionSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val manager = SubscriptionManager(applicationContext)
        RemoteSubscriptionChecker.checkNow(applicationContext, manager)
        return Result.success()
    }
}
