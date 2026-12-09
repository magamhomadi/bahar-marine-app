package com.bahar.navigation.update

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import com.bahar.navigation.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class AppUpdateCandidate(
    val versionName: String,
    val versionCode: Int?,
    val apkUrl: String,
    val releaseNotes: String,
    val fileSizeMb: Double,
    val sourceLabelAr: String
)

enum class AppUpdateStage {
    IDLE,
    CHECKING,
    UPDATE_AVAILABLE,
    DOWNLOADING,
    READY_TO_INSTALL,
    PERMISSION_REQUIRED,
    ERROR
}

data class AppUpdateUiState(
    val stage: AppUpdateStage = AppUpdateStage.IDLE,
    val candidate: AppUpdateCandidate? = null,
    val downloadProgress: Float = 0f,
    val downloadedMb: Double = 0.0,
    val totalMb: Double = 0.0,
    val downloadedApkFile: File? = null,
    val errorMessage: String? = null,
    val showDialog: Boolean = false
)

class AppUpdateManager(context: Context) {

    private val appContext = context.applicationContext
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val _state = MutableStateFlow(AppUpdateUiState())
    val state: StateFlow<AppUpdateUiState> = _state.asStateFlow()

    fun dismissDialog() {
        _state.value = _state.value.copy(showDialog = false)
    }

    fun reopenDialogIfAvailable() {
        val curr = _state.value
        if (curr.candidate != null) {
            _state.value = curr.copy(showDialog = true)
        }
    }

    fun hasInternetConnection(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    suspend fun checkForUpdate(manualTrigger: Boolean = false): Result<AppUpdateCandidate?> =
        withContext(Dispatchers.IO) {
            if (!hasInternetConnection()) {
                if (manualTrigger) {
                    _state.value = _state.value.copy(
                        stage = AppUpdateStage.ERROR,
                        errorMessage = "لا يوجد اتصال بالإنترنت للتحقق من التحديثات",
                        showDialog = true
                    )
                }
                return@withContext Result.success(null)
            }

            val previous = _state.value
            if (manualTrigger) {
                _state.value = previous.copy(
                    stage = AppUpdateStage.CHECKING,
                    errorMessage = null,
                    showDialog = true
                )
            }

            runCatching {
                val githubCandidate = runCatching { fetchGithubLatestRelease() }.getOrNull()
                val firestoreCandidate = runCatching { fetchFirestoreLatestRelease() }.getOrNull()

                val best = pickNewerCandidate(githubCandidate, firestoreCandidate)
                if (best != null && isNewerThanCurrent(best)) {
                    _state.value = AppUpdateUiState(
                        stage = AppUpdateStage.UPDATE_AVAILABLE,
                        candidate = best,
                        totalMb = best.fileSizeMb,
                        showDialog = true
                    )
                    best
                } else {
                    if (manualTrigger) {
                        _state.value = AppUpdateUiState(
                            stage = AppUpdateStage.IDLE,
                            showDialog = false
                        )
                    } else {
                        _state.value = previous.copy(stage = AppUpdateStage.IDLE)
                    }
                    null
                }
            }.onFailure { err ->
                Log.w(TAG, "Update check failed: ${err.message}")
                if (manualTrigger) {
                    _state.value = AppUpdateUiState(
                        stage = AppUpdateStage.ERROR,
                        errorMessage = "تعذر التحقق من التحديث: ${err.localizedMessage ?: "خطأ في الاتصال"}",
                        showDialog = true
                    )
                }
            }
        }

    suspend fun downloadAndInstallUpdate(activityContext: Context) {
        val candidate = _state.value.candidate ?: return
        _state.value = _state.value.copy(
            stage = AppUpdateStage.DOWNLOADING,
            downloadProgress = 0f,
            downloadedMb = 0.0,
            totalMb = candidate.fileSizeMb,
            errorMessage = null,
            showDialog = true
        )

        val result = withContext(Dispatchers.IO) {
            runCatching {
                val updatesDir = File(appContext.cacheDir, "updates").apply { mkdirs() }
                // Clean stale partial/older APKs
                updatesDir.listFiles()?.forEach { old ->
                    if (old.isFile) old.delete()
                }
                val tempFile = File(updatesDir, "bahar-update.apk.part")
                val finalFile = File(updatesDir, "bahar-v${candidate.versionName.replace(Regex("[^a-zA-Z0-9._-]"), "_")}.apk")

                val req = Request.Builder()
                    .url(candidate.apkUrl)
                    .header("User-Agent", "BaharMarineApp/${BuildConfig.VERSION_NAME} (Android)")
                    .build()

                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("HTTP ${resp.code}")
                    }
                    val body = resp.body ?: throw IllegalStateException("ملف التحديث فارغ")
                    val contentLength = body.contentLength()
                    var downloaded = 0L

                    body.byteStream().use { input ->
                        FileOutputStream(tempFile).use { output ->
                            val buffer = ByteArray(16 * 1024)
                            var lastUiUpdateMs = 0L
                            while (true) {
                                val read = input.read(buffer)
                                if (read <= 0) break
                                output.write(buffer, 0, read)
                                downloaded += read

                                val now = System.currentTimeMillis()
                                if (now - lastUiUpdateMs >= 120L) {
                                    lastUiUpdateMs = now
                                    val expectedBytes = if (contentLength > 0) {
                                        contentLength
                                    } else {
                                        (candidate.fileSizeMb * 1024.0 * 1024.0).toLong().coerceAtLeast(1L)
                                    }
                                    val progress = (downloaded.toFloat() / expectedBytes.toFloat()).coerceIn(0f, 0.99f)
                                    _state.value = _state.value.copy(
                                        stage = AppUpdateStage.DOWNLOADING,
                                        downloadProgress = progress,
                                        downloadedMb = downloaded / (1024.0 * 1024.0),
                                        totalMb = expectedBytes / (1024.0 * 1024.0)
                                    )
                                }
                            }
                        }
                    }

                    if (!isValidApkZipHeader(tempFile)) {
                        tempFile.delete()
                        throw IllegalStateException("الملف المحمّل ليس حزمة APK صالحة")
                    }
                    if (!tempFile.renameTo(finalFile)) {
                        tempFile.copyTo(finalFile, overwrite = true)
                        tempFile.delete()
                    }
                    finalFile
                }
            }
        }

        result.onSuccess { apkFile ->
            _state.value = _state.value.copy(
                stage = AppUpdateStage.READY_TO_INSTALL,
                downloadProgress = 1f,
                downloadedMb = apkFile.length() / (1024.0 * 1024.0),
                totalMb = apkFile.length() / (1024.0 * 1024.0),
                downloadedApkFile = apkFile,
                errorMessage = null
            )
            triggerInstall(activityContext, apkFile)
        }.onFailure { err ->
            Log.e(TAG, "APK download failed: ${err.message}", err)
            _state.value = _state.value.copy(
                stage = AppUpdateStage.ERROR,
                errorMessage = "تعذر تحميل التحديث: ${err.localizedMessage ?: "تحقق من اتصال الإنترنت"}",
                showDialog = true
            )
        }
    }

    fun triggerInstall(activityContext: Context, apkFileOverride: File? = null) {
        val apkFile = apkFileOverride ?: _state.value.downloadedApkFile ?: return
        if (!apkFile.exists()) {
            _state.value = _state.value.copy(
                stage = AppUpdateStage.ERROR,
                errorMessage = "ملف التحديث غير موجود، يرجى إعادة التحميل"
            )
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !appContext.packageManager.canRequestPackageInstalls()) {
            _state.value = _state.value.copy(
                stage = AppUpdateStage.PERMISSION_REQUIRED,
                errorMessage = "اسمح لتطبيق \"بحّار\" بتثبيت التحديثات من الإعدادات ثم اضغط تثبيت"
            )
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${appContext.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { activityContext.startActivity(permIntent) }
            return
        }

        runCatching {
            val uri = FileProvider.getUriForFile(
                appContext,
                "${appContext.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            activityContext.startActivity(installIntent)
        }.onFailure { err ->
            Log.e(TAG, "Failed launching APK installer: ${err.message}", err)
            _state.value = _state.value.copy(
                stage = AppUpdateStage.ERROR,
                errorMessage = "تعذر فتح مثبّت الأندرويد: ${err.localizedMessage ?: "خطأ"}"
            )
        }
    }

    private fun fetchGithubLatestRelease(): AppUpdateCandidate? {
        val req = Request.Builder()
            .url(GITHUB_LATEST_RELEASE_API)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "BaharMarineApp/${BuildConfig.VERSION_NAME} (Android)")
            .build()

        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val bodyStr = resp.body?.string() ?: return null
            val json = JSONObject(bodyStr)
            if (json.optBoolean("draft", false)) return null

            val tagName = json.optString("tag_name", "").trim()
            val releaseTitle = json.optString("name", "").trim()
            val parsedSemVer = extractSemVer(tagName) ?: extractSemVer(releaseTitle) ?: return null

            val assets = json.optJSONArray("assets") ?: return null
            var bestApkUrl: String? = null
            var bestApkSize = 0L

            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val assetName = asset.optString("name", "").lowercase()
                val dlUrl = asset.optString("browser_download_url", "").trim()
                if (!dlUrl.startsWith("https://")) continue
                if (assetName == "app-release.apk") {
                    bestApkUrl = dlUrl
                    bestApkSize = asset.optLong("size", 0L)
                    break
                } else if (assetName.endsWith(".apk") && bestApkUrl == null) {
                    bestApkUrl = dlUrl
                    bestApkSize = asset.optLong("size", 0L)
                }
            }

            val apkUrl = bestApkUrl ?: return null
            val notes = json.optString("body", "").trim().ifBlank {
                "إصدار جديد $parsedSemVer متاح للتثبيت المباشر من المستودع الرسمي."
            }

            return AppUpdateCandidate(
                versionName = parsedSemVer,
                versionCode = null,
                apkUrl = apkUrl,
                releaseNotes = notes,
                fileSizeMb = if (bestApkSize > 0L) bestApkSize / (1024.0 * 1024.0) else 0.0,
                sourceLabelAr = "GitHub Releases"
            )
        }
    }

    private fun fetchFirestoreLatestRelease(): AppUpdateCandidate? {
        val url = BuildConfig.APP_RELEASE_URL
        if (url.isBlank()) return null

        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "BaharMarineApp/${BuildConfig.VERSION_NAME} (Android)")
            .build()

        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val bodyStr = resp.body?.string() ?: return null
            val doc = JSONObject(bodyStr)
            val fields = doc.optJSONObject("fields") ?: return null

            val isCurrent = fields.optJSONObject("isCurrent")?.optBoolean("booleanValue", true) ?: true
            if (!isCurrent) return null

            val rawVer = fields.optJSONObject("versionName")?.optString("stringValue", "")?.trim().orEmpty()
            val semVer = extractSemVer(rawVer) ?: return null
            val codeField = fields.optJSONObject("versionCode")
            val versionCode = when {
                codeField == null -> null
                codeField.has("integerValue") -> codeField.optString("integerValue").toIntOrNull()
                codeField.has("doubleValue") -> codeField.optDouble("doubleValue").toInt()
                else -> null
            }

            val apkUrl = fields.optJSONObject("apkUrl")?.optString("stringValue", "")?.trim().orEmpty()
            if (!isUsableApkUrl(apkUrl)) return null

            val sizeField = fields.optJSONObject("fileSizeMb")
            val sizeMb = when {
                sizeField == null -> 0.0
                sizeField.has("doubleValue") -> sizeField.optDouble("doubleValue", 0.0)
                sizeField.has("integerValue") -> sizeField.optString("integerValue").toDoubleOrNull() ?: 0.0
                else -> 0.0
            }
            val notes = fields.optJSONObject("releaseNotes")?.optString("stringValue", "")?.trim().orEmpty()
                .ifBlank { "تحديث جديد معتمد من لوحة التحكم ($semVer)." }

            return AppUpdateCandidate(
                versionName = semVer,
                versionCode = versionCode,
                apkUrl = apkUrl,
                releaseNotes = notes,
                fileSizeMb = sizeMb,
                sourceLabelAr = "لوحة التحكم"
            )
        }
    }

    private fun pickNewerCandidate(
        a: AppUpdateCandidate?,
        b: AppUpdateCandidate?
    ): AppUpdateCandidate? {
        if (a == null) return b
        if (b == null) return a
        val semCmp = compareSemVer(a.versionName, b.versionName)
        if (semCmp != 0) return if (semCmp > 0) a else b
        val aCode = a.versionCode ?: 0
        val bCode = b.versionCode ?: 0
        return if (bCode >= aCode) b else a
    }

    private fun isNewerThanCurrent(candidate: AppUpdateCandidate): Boolean {
        val currentSemVer = extractSemVer(BuildConfig.VERSION_NAME) ?: BuildConfig.VERSION_NAME
        val cmp = compareSemVer(candidate.versionName, currentSemVer)
        if (cmp > 0) return true
        if (cmp < 0) return false
        val remoteCode = candidate.versionCode ?: return false
        return remoteCode > BuildConfig.VERSION_CODE
    }

    companion object {
        private const val TAG = "BaharAppUpdate"
        private const val GITHUB_LATEST_RELEASE_API =
            "https://api.github.com/repos/magamhomadi/bahar-marine-app/releases/latest"

        fun extractSemVer(raw: String): String? {
            val match = Regex("""(\d+)\.(\d+)\.(\d+)""").find(raw) ?: return null
            return match.value
        }

        fun compareSemVer(a: String, b: String): Int {
            val pa = (extractSemVer(a) ?: "0.0.0").split(".").map { it.toIntOrNull() ?: 0 }
            val pb = (extractSemVer(b) ?: "0.0.0").split(".").map { it.toIntOrNull() ?: 0 }
            for (i in 0 until 3) {
                val va = pa.getOrElse(i) { 0 }
                val vb = pb.getOrElse(i) { 0 }
                if (va != vb) return va.compareTo(vb)
            }
            return 0
        }

        private fun isUsableApkUrl(url: String): Boolean {
            if (!url.startsWith("https://")) return false
            if (url.contains("github.com/bahar-marine/bahar-android") ||
                url.contains("firebasestorage.googleapis.com/v0/b/bahar-demo")
            ) {
                return false
            }
            return true
        }

        private fun isValidApkZipHeader(file: File): Boolean {
            if (!file.exists() || file.length() < 1024L) return false
            return runCatching {
                file.inputStream().use { ins ->
                    val b0 = ins.read()
                    val b1 = ins.read()
                    b0 == 0x50 && b1 == 0x4B // 'P', 'K'
                }
            }.getOrDefault(false)
        }
    }
}
