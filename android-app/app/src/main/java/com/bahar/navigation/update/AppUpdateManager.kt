package com.bahar.navigation.update

import android.Manifest
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.bahar.navigation.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class AppUpdateCandidate(
    val versionName: String,
    val versionCode: Int?,
    val apkUrl: String,
    val releaseNotes: String,
    val fileSizeMb: Double,
    val sourceLabelAr: String,
    val expectedSizeBytes: Long = 0L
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
    val downloadedApkUriString: String? = null,
    val savedDisplayPath: String? = null,
    val errorMessage: String? = null,
    val showDialog: Boolean = false
)

private data class VerifiedLocalApk(
    val installFile: File?,
    val mediaUriString: String?,
    val displayPath: String,
    val sizeBytes: Long,
    val sha256: String
)

class AppUpdateManager(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val _state = MutableStateFlow(AppUpdateUiState())
    val state: StateFlow<AppUpdateUiState> = _state.asStateFlow()

    init {
        ioScope.launch {
            cleanupInstalledUpdateIfCurrentVersionMatches()
        }
    }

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
            cleanupInstalledUpdateIfCurrentVersionMatches()

            if (!hasInternetConnection()) {
                val cachedOffline = findPersistedReadyUpdateWithoutNetwork()
                if (cachedOffline != null) {
                    val (candidate, localApk) = cachedOffline
                    _state.value = AppUpdateUiState(
                        stage = AppUpdateStage.READY_TO_INSTALL,
                        candidate = candidate,
                        downloadProgress = 1f,
                        downloadedMb = localApk.sizeBytes / (1024.0 * 1024.0),
                        totalMb = localApk.sizeBytes / (1024.0 * 1024.0),
                        downloadedApkFile = localApk.installFile,
                        downloadedApkUriString = localApk.mediaUriString,
                        savedDisplayPath = localApk.displayPath,
                        showDialog = manualTrigger || _state.value.showDialog
                    )
                    return@withContext Result.success(candidate)
                }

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
                    val existingLocal = findValidDownloadedApk(best)
                    if (existingLocal != null) {
                        val sizeMb = existingLocal.sizeBytes / (1024.0 * 1024.0)
                        _state.value = AppUpdateUiState(
                            stage = AppUpdateStage.READY_TO_INSTALL,
                            candidate = best,
                            downloadProgress = 1f,
                            downloadedMb = sizeMb,
                            totalMb = sizeMb,
                            downloadedApkFile = existingLocal.installFile,
                            downloadedApkUriString = existingLocal.mediaUriString,
                            savedDisplayPath = existingLocal.displayPath,
                            showDialog = true
                        )
                    } else {
                        _state.value = AppUpdateUiState(
                            stage = AppUpdateStage.UPDATE_AVAILABLE,
                            candidate = best,
                            totalMb = best.fileSizeMb,
                            showDialog = true
                        )
                    }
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
                val cachedOffline = findPersistedReadyUpdateWithoutNetwork()
                if (cachedOffline != null) {
                    val (candidate, localApk) = cachedOffline
                    _state.value = AppUpdateUiState(
                        stage = AppUpdateStage.READY_TO_INSTALL,
                        candidate = candidate,
                        downloadProgress = 1f,
                        downloadedMb = localApk.sizeBytes / (1024.0 * 1024.0),
                        totalMb = localApk.sizeBytes / (1024.0 * 1024.0),
                        downloadedApkFile = localApk.installFile,
                        downloadedApkUriString = localApk.mediaUriString,
                        savedDisplayPath = localApk.displayPath,
                        showDialog = manualTrigger
                    )
                } else if (manualTrigger) {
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

        // 1. التحقق المسبق لمنع إعادة التحميل إذا كان نفس الإصدار موجوداً ومكتملاً
        val preExisting = withContext(Dispatchers.IO) {
            findValidDownloadedApk(candidate)
        }
        if (preExisting != null) {
            val sizeMb = preExisting.sizeBytes / (1024.0 * 1024.0)
            _state.value = _state.value.copy(
                stage = AppUpdateStage.READY_TO_INSTALL,
                downloadProgress = 1f,
                downloadedMb = sizeMb,
                totalMb = sizeMb,
                downloadedApkFile = preExisting.installFile,
                downloadedApkUriString = preExisting.mediaUriString,
                savedDisplayPath = preExisting.displayPath,
                errorMessage = null,
                showDialog = true
            )
            return
        }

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
                val apkFileName = buildApkFileName(candidate.versionName)
                val stagingDir = File(appContext.filesDir, "updates").apply { mkdirs() }
                stagingDir.listFiles()?.forEach { old ->
                    if (old.isFile && old.name != apkFileName) {
                        old.delete()
                    }
                }
                val tempPartFile = File(stagingDir, "$apkFileName.part")
                if (tempPartFile.exists()) tempPartFile.delete()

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
                    val shaDigest = MessageDigest.getInstance("SHA-256")

                    body.byteStream().use { input ->
                        FileOutputStream(tempPartFile).use { output ->
                            val buffer = ByteArray(16 * 1024)
                            var lastUiUpdateMs = 0L
                            while (true) {
                                val read = input.read(buffer)
                                if (read <= 0) break
                                output.write(buffer, 0, read)
                                shaDigest.update(buffer, 0, read)
                                downloaded += read

                                val now = System.currentTimeMillis()
                                if (now - lastUiUpdateMs >= 120L) {
                                    lastUiUpdateMs = now
                                    val expectedBytes = when {
                                        contentLength > 0L -> contentLength
                                        candidate.expectedSizeBytes > 0L -> candidate.expectedSizeBytes
                                        else -> (candidate.fileSizeMb * 1024.0 * 1024.0).toLong().coerceAtLeast(1L)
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
                            output.flush()
                        }
                    }

                    if (contentLength > 0L && downloaded != contentLength) {
                        tempPartFile.delete()
                        throw IllegalStateException("التحميل غير مكتمل ($downloaded / $contentLength بايت)")
                    }
                    if (!isValidApkZipHeader(tempPartFile)) {
                        tempPartFile.delete()
                        throw IllegalStateException("الملف المحمّل ليس حزمة APK صالحة")
                    }

                    val sha256Hex = shaDigest.digest().joinToString("") { "%02x".format(it) }
                    val expectedFinalSize = if (contentLength > 0L) contentLength else downloaded
                    val savedApk = persistApkToPublicDownloads(
                        sourceFile = tempPartFile,
                        fileName = apkFileName,
                        stagingDir = stagingDir,
                        expectedSizeBytes = expectedFinalSize,
                        sha256Hex = sha256Hex
                    )

                    saveDownloadedMetadata(
                        candidate = candidate,
                        verifiedApk = savedApk
                    )
                    savedApk
                }
            }
        }

        result.onSuccess { savedApk ->
            val sizeMb = savedApk.sizeBytes / (1024.0 * 1024.0)
            _state.value = _state.value.copy(
                stage = AppUpdateStage.READY_TO_INSTALL,
                downloadProgress = 1f,
                downloadedMb = sizeMb,
                totalMb = sizeMb,
                downloadedApkFile = savedApk.installFile,
                downloadedApkUriString = savedApk.mediaUriString,
                savedDisplayPath = savedApk.displayPath,
                errorMessage = null,
                showDialog = true
            )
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
        val currentState = _state.value
        val apkFile = apkFileOverride ?: currentState.downloadedApkFile
        val mediaUri = currentState.downloadedApkUriString?.let { runCatching { Uri.parse(it) }.getOrNull() }

        val hasLocalTarget = (apkFile != null && apkFile.exists() && apkFile.length() > 1024L) ||
            (mediaUri != null && queryMediaUriSize(mediaUri) > 1024L)

        if (!hasLocalTarget) {
            _state.value = currentState.copy(
                stage = AppUpdateStage.ERROR,
                errorMessage = "ملف التحديث غير موجود، يرجى إعادة التحميل"
            )
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !appContext.packageManager.canRequestPackageInstalls()) {
            _state.value = currentState.copy(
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
            val installUri: Uri = if (apkFile != null && apkFile.exists() && apkFile.canRead()) {
                FileProvider.getUriForFile(
                    appContext,
                    "${appContext.packageName}.fileprovider",
                    apkFile
                )
            } else if (mediaUri != null) {
                mediaUri
            } else {
                throw IllegalStateException("تعذر تحديد مسار ملف التحديث")
            }

            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(installUri, APK_MIME_TYPE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            activityContext.startActivity(installIntent)
        }.onFailure { err ->
            Log.e(TAG, "Failed launching APK installer: ${err.message}", err)
            _state.value = _state.value.copy(
                stage = AppUpdateStage.READY_TO_INSTALL,
                errorMessage = "تعذر فتح مثبّت الأندرويد تلقائياً (${err.localizedMessage ?: "خطأ"}). يمكنك فتح الملف يدوياً من مجلد التنزيلات Downloads/Bahar."
            )
        }
    }

    private fun persistApkToPublicDownloads(
        sourceFile: File,
        fileName: String,
        stagingDir: File,
        expectedSizeBytes: Long,
        sha256Hex: String
    ): VerifiedLocalApk {
        val stagingFile = File(stagingDir, fileName)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = appContext.contentResolver
            deleteMatchingDownloadsEntries(resolver, fileName)

            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, APK_MIME_TYPE)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$BAHAR_DOWNLOAD_SUBDIR")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("تعذر إنشاء ملف التحديث في مجلد التنزيلات Downloads/Bahar")

            try {
                resolver.openOutputStream(itemUri)?.use { out ->
                    sourceFile.inputStream().use { ins ->
                        ins.copyTo(out, 16 * 1024)
                    }
                    out.flush()
                } ?: throw IllegalStateException("تعذر الكتابة إلى مجلد التنزيلات")

                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(itemUri, values, null, null)
            } catch (e: Throwable) {
                runCatching { resolver.delete(itemUri, null, null) }
                throw e
            }

            // الاحتفاظ بنسخة تشغيلية لـ FileProvider إذا تعذر الوصول للمسار العام مباشرة
            if (!sourceFile.renameTo(stagingFile)) {
                sourceFile.copyTo(stagingFile, overwrite = true)
                sourceFile.delete()
            }

            val resolvedDataFile = resolveReadableDataFileFromMediaUri(itemUri)
            val installFile = when {
                resolvedDataFile != null && isFileProviderSupported(resolvedDataFile) -> {
                    stagingFile.delete()
                    resolvedDataFile
                }
                else -> stagingFile
            }

            return VerifiedLocalApk(
                installFile = installFile,
                mediaUriString = itemUri.toString(),
                displayPath = "Downloads/$BAHAR_DOWNLOAD_SUBDIR/$fileName",
                sizeBytes = expectedSizeBytes,
                sha256 = sha256Hex
            )
        } else {
            val hasLegacyStoragePerm = ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED

            val targetFile: File = if (hasLegacyStoragePerm) {
                @Suppress("DEPRECATION")
                val publicDownloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val baharDir = File(publicDownloads, BAHAR_DOWNLOAD_SUBDIR).apply { mkdirs() }
                File(baharDir, fileName)
            } else {
                val appDownloads = appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                    ?: stagingDir
                val baharDir = File(appDownloads, BAHAR_DOWNLOAD_SUBDIR).apply { mkdirs() }
                File(baharDir, fileName)
            }

            val savedToTarget = runCatching {
                sourceFile.copyTo(targetFile, overwrite = true)
                sourceFile.delete()
                MediaScannerConnection.scanFile(
                    appContext,
                    arrayOf(targetFile.absolutePath),
                    arrayOf(APK_MIME_TYPE),
                    null
                )
                targetFile
            }.getOrElse {
                if (!sourceFile.renameTo(stagingFile)) {
                    sourceFile.copyTo(stagingFile, overwrite = true)
                    sourceFile.delete()
                }
                stagingFile
            }

            val displayLabel = if (hasLegacyStoragePerm && savedToTarget.absolutePath.contains(BAHAR_DOWNLOAD_SUBDIR)) {
                "Downloads/$BAHAR_DOWNLOAD_SUBDIR/$fileName"
            } else {
                savedToTarget.absolutePath
            }

            return VerifiedLocalApk(
                installFile = savedToTarget,
                mediaUriString = null,
                displayPath = displayLabel,
                sizeBytes = savedToTarget.length(),
                sha256 = sha256Hex
            )
        }
    }

    private fun findValidDownloadedApk(candidate: AppUpdateCandidate): VerifiedLocalApk? {
        val targetVersion = extractSemVer(candidate.versionName) ?: candidate.versionName
        val fileName = buildApkFileName(targetVersion)

        val savedVer = prefs.getString(PREF_VERSION_NAME, null)
        val savedExpectedBytes = prefs.getLong(PREF_EXPECTED_BYTES, 0L)
        val savedSha256 = prefs.getString(PREF_SHA256, null).orEmpty()
        val savedMediaUriStr = prefs.getString(PREF_MEDIA_URI, null)
        val savedFilePath = prefs.getString(PREF_FILE_PATH, null)
        val savedStagingPath = prefs.getString(PREF_STAGING_PATH, null)
        val savedDisplayPath = prefs.getString(PREF_DISPLAY_PATH, null)

        val isSamePersistedVersion = !savedVer.isNullOrBlank() && compareSemVer(savedVer, targetVersion) == 0

        // 1) فحص السجل المحفوظ أولاً
        if (isSamePersistedVersion) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !savedMediaUriStr.isNullOrBlank()) {
                val uri = runCatching { Uri.parse(savedMediaUriStr) }.getOrNull()
                if (uri != null) {
                    val uriSize = queryMediaUriSize(uri)
                    val matchesExpected = isSizeAndChecksumValidForUri(
                        uri = uri,
                        actualSize = uriSize,
                        expectedExactBytes = savedExpectedBytes.takeIf { it > 0L } ?: candidate.expectedSizeBytes,
                        expectedFileSizeMb = candidate.fileSizeMb,
                        expectedSha256 = savedSha256
                    )
                    if (matchesExpected) {
                        val installFile = resolveInstallFileForMediaUri(
                            mediaUri = uri,
                            fileName = fileName,
                            candidateFilePath = savedFilePath,
                            stagingPath = savedStagingPath,
                            expectedSha256 = savedSha256,
                            expectedBytes = uriSize
                        )
                        return VerifiedLocalApk(
                            installFile = installFile,
                            mediaUriString = savedMediaUriStr,
                            displayPath = savedDisplayPath ?: "Downloads/$BAHAR_DOWNLOAD_SUBDIR/$fileName",
                            sizeBytes = uriSize,
                            sha256 = savedSha256
                        )
                    }
                }
            }

            if (!savedFilePath.isNullOrBlank()) {
                val f = File(savedFilePath)
                if (isFileCompleteAndValid(
                        file = f,
                        expectedExactBytes = savedExpectedBytes.takeIf { it > 0L } ?: candidate.expectedSizeBytes,
                        expectedFileSizeMb = candidate.fileSizeMb,
                        expectedSha256 = savedSha256
                    )
                ) {
                    return VerifiedLocalApk(
                        installFile = f,
                        mediaUriString = savedMediaUriStr,
                        displayPath = savedDisplayPath ?: "Downloads/$BAHAR_DOWNLOAD_SUBDIR/$fileName",
                        sizeBytes = f.length(),
                        sha256 = savedSha256
                    )
                }
            }
        }

        // 2) البحث المباشر في Downloads/Bahar عن ملف بنفس اسم الإصدار
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val foundUri = queryPublicDownloadUriByName(fileName)
            if (foundUri != null) {
                val uriSize = queryMediaUriSize(foundUri)
                val matches = isSizeAndChecksumValidForUri(
                    uri = foundUri,
                    actualSize = uriSize,
                    expectedExactBytes = candidate.expectedSizeBytes,
                    expectedFileSizeMb = candidate.fileSizeMb,
                    expectedSha256 = if (isSamePersistedVersion) savedSha256 else ""
                )
                if (matches) {
                    val computedSha = if (isSamePersistedVersion && savedSha256.isNotBlank()) {
                        savedSha256
                    } else {
                        computeUriSha256(foundUri).orEmpty()
                    }
                    val installFile = resolveInstallFileForMediaUri(
                        mediaUri = foundUri,
                        fileName = fileName,
                        candidateFilePath = null,
                        stagingPath = savedStagingPath,
                        expectedSha256 = computedSha,
                        expectedBytes = uriSize
                    )
                    val verified = VerifiedLocalApk(
                        installFile = installFile,
                        mediaUriString = foundUri.toString(),
                        displayPath = "Downloads/$BAHAR_DOWNLOAD_SUBDIR/$fileName",
                        sizeBytes = uriSize,
                        sha256 = computedSha
                    )
                    saveDownloadedMetadata(candidate, verified)
                    return verified
                }
            }
        } else {
            @Suppress("DEPRECATION")
            val publicFile = File(
                File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), BAHAR_DOWNLOAD_SUBDIR),
                fileName
            )
            if (isFileCompleteAndValid(
                    file = publicFile,
                    expectedExactBytes = candidate.expectedSizeBytes,
                    expectedFileSizeMb = candidate.fileSizeMb,
                    expectedSha256 = if (isSamePersistedVersion) savedSha256 else ""
                )
            ) {
                val computedSha = if (isSamePersistedVersion && savedSha256.isNotBlank()) {
                    savedSha256
                } else {
                    computeFileSha256(publicFile).orEmpty()
                }
                val verified = VerifiedLocalApk(
                    installFile = publicFile,
                    mediaUriString = null,
                    displayPath = "Downloads/$BAHAR_DOWNLOAD_SUBDIR/$fileName",
                    sizeBytes = publicFile.length(),
                    sha256 = computedSha
                )
                saveDownloadedMetadata(candidate, verified)
                return verified
            }
        }

        return null
    }

    private fun findPersistedReadyUpdateWithoutNetwork(): Pair<AppUpdateCandidate, VerifiedLocalApk>? {
        val savedVer = prefs.getString(PREF_VERSION_NAME, null) ?: return null
        val savedCode = prefs.getInt(PREF_VERSION_CODE, -1).takeIf { it > 0 }
        val savedUrl = prefs.getString(PREF_APK_URL, "").orEmpty()
        val savedNotes = prefs.getString(PREF_RELEASE_NOTES, "").orEmpty()
            .ifBlank { "تحديث الإصدار v$savedVer محمّل مسبقاً وجاهز للتثبيت." }
        val savedExpectedBytes = prefs.getLong(PREF_EXPECTED_BYTES, 0L)
        val savedSource = prefs.getString(PREF_SOURCE_LABEL, "نسخة محفوظة محلياً").orEmpty()

        val candidate = AppUpdateCandidate(
            versionName = savedVer,
            versionCode = savedCode,
            apkUrl = savedUrl,
            releaseNotes = savedNotes,
            fileSizeMb = if (savedExpectedBytes > 0L) savedExpectedBytes / (1024.0 * 1024.0) else 0.0,
            sourceLabelAr = savedSource,
            expectedSizeBytes = savedExpectedBytes
        )
        if (!isNewerThanCurrent(candidate)) return null
        val localApk = findValidDownloadedApk(candidate) ?: return null
        return candidate to localApk
    }

    private fun cleanupInstalledUpdateIfCurrentVersionMatches() {
        val savedVer = prefs.getString(PREF_VERSION_NAME, null) ?: return
        val savedCode = prefs.getInt(PREF_VERSION_CODE, -1).takeIf { it > 0 }

        val currentSemVer = extractSemVer(BuildConfig.VERSION_NAME) ?: BuildConfig.VERSION_NAME
        val cmp = compareSemVer(currentSemVer, savedVer)
        val isInstalled = when {
            cmp > 0 -> true
            cmp < 0 -> false
            savedCode != null -> BuildConfig.VERSION_CODE >= savedCode
            else -> true
        }
        if (!isInstalled) return

        // حذف ملف التحديث فقط بعد التأكد من نجاح التثبيت وتشغيل الإصدار الجديد
        val savedMediaUri = prefs.getString(PREF_MEDIA_URI, null)
        if (!savedMediaUri.isNullOrBlank()) {
            runCatching {
                appContext.contentResolver.delete(Uri.parse(savedMediaUri), null, null)
            }
        }
        val savedFilePath = prefs.getString(PREF_FILE_PATH, null)
        if (!savedFilePath.isNullOrBlank()) {
            runCatching {
                val f = File(savedFilePath)
                if (f.exists()) f.delete()
            }
        }
        val savedStagingPath = prefs.getString(PREF_STAGING_PATH, null)
        if (!savedStagingPath.isNullOrBlank()) {
            runCatching {
                val sf = File(savedStagingPath)
                if (sf.exists()) sf.delete()
            }
        }

        prefs.edit()
            .remove(PREF_VERSION_NAME)
            .remove(PREF_VERSION_CODE)
            .remove(PREF_APK_URL)
            .remove(PREF_RELEASE_NOTES)
            .remove(PREF_SOURCE_LABEL)
            .remove(PREF_EXPECTED_BYTES)
            .remove(PREF_SHA256)
            .remove(PREF_MEDIA_URI)
            .remove(PREF_FILE_PATH)
            .remove(PREF_STAGING_PATH)
            .remove(PREF_DISPLAY_PATH)
            .apply()
    }

    private fun saveDownloadedMetadata(candidate: AppUpdateCandidate, verifiedApk: VerifiedLocalApk) {
        prefs.edit()
            .putString(PREF_VERSION_NAME, extractSemVer(candidate.versionName) ?: candidate.versionName)
            .putInt(PREF_VERSION_CODE, candidate.versionCode ?: -1)
            .putString(PREF_APK_URL, candidate.apkUrl)
            .putString(PREF_RELEASE_NOTES, candidate.releaseNotes)
            .putString(PREF_SOURCE_LABEL, candidate.sourceLabelAr)
            .putLong(PREF_EXPECTED_BYTES, verifiedApk.sizeBytes)
            .putString(PREF_SHA256, verifiedApk.sha256)
            .putString(PREF_MEDIA_URI, verifiedApk.mediaUriString)
            .putString(PREF_FILE_PATH, verifiedApk.installFile?.absolutePath)
            .putString(PREF_STAGING_PATH, verifiedApk.installFile?.absolutePath)
            .putString(PREF_DISPLAY_PATH, verifiedApk.displayPath)
            .apply()
    }

    private fun resolveInstallFileForMediaUri(
        mediaUri: Uri,
        fileName: String,
        candidateFilePath: String?,
        stagingPath: String?,
        expectedSha256: String,
        expectedBytes: Long
    ): File? {
        if (!candidateFilePath.isNullOrBlank()) {
            val f = File(candidateFilePath)
            if (f.exists() && f.canRead() && f.length() == expectedBytes && isFileProviderSupported(f)) {
                return f
            }
        }
        val dataFile = resolveReadableDataFileFromMediaUri(mediaUri)
        if (dataFile != null && dataFile.length() == expectedBytes && isFileProviderSupported(dataFile)) {
            return dataFile
        }
        if (!stagingPath.isNullOrBlank()) {
            val sf = File(stagingPath)
            if (sf.exists() && sf.canRead() && sf.length() == expectedBytes &&
                (expectedSha256.isBlank() || computeFileSha256(sf) == expectedSha256) &&
                isFileProviderSupported(sf)
            ) {
                return sf
            }
        }
        // نسخ الملف المحفوظ محلياً من MediaStore لمجلد التثبيت الداخلي بدون إعادة تحميل من الإنترنت
        val stagingDir = File(appContext.filesDir, "updates").apply { mkdirs() }
        val localStaging = File(stagingDir, fileName)
        val copied = runCatching {
            appContext.contentResolver.openInputStream(mediaUri)?.use { ins ->
                FileOutputStream(localStaging).use { out ->
                    ins.copyTo(out, 16 * 1024)
                    out.flush()
                }
            } ?: return@runCatching false
            localStaging.exists() && localStaging.length() == expectedBytes && isValidApkZipHeader(localStaging)
        }.getOrDefault(false)

        return if (copied && isFileProviderSupported(localStaging)) localStaging else null
    }

    private fun isFileProviderSupported(file: File): Boolean {
        return runCatching {
            FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", file)
            true
        }.getOrDefault(false)
    }

    private fun resolveReadableDataFileFromMediaUri(uri: Uri): File? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return runCatching {
            appContext.contentResolver.query(
                uri,
                arrayOf(MediaStore.MediaColumns.DATA),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                    if (idx >= 0) {
                        val path = cursor.getString(idx)
                        if (!path.isNullOrBlank()) {
                            val file = File(path)
                            if (file.exists() && file.canRead()) {
                                return@use file
                            }
                        }
                    }
                }
                null
            }
        }.getOrNull()
    }

    private fun deleteMatchingDownloadsEntries(resolver: ContentResolver, fileName: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        runCatching {
            val projection = arrayOf(MediaStore.Downloads._ID, MediaStore.Downloads.RELATIVE_PATH)
            val selection = "${MediaStore.Downloads.DISPLAY_NAME} = ?"
            resolver.query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                arrayOf(fileName),
                null
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads._ID)
                val relCol = cursor.getColumnIndex(MediaStore.Downloads.RELATIVE_PATH)
                while (cursor.moveToNext()) {
                    val rel = if (relCol >= 0) cursor.getString(relCol).orEmpty() else ""
                    if (rel.contains(BAHAR_DOWNLOAD_SUBDIR)) {
                        val id = cursor.getLong(idCol)
                        val itemUri = ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, id)
                        runCatching { resolver.delete(itemUri, null, null) }
                    }
                }
            }
        }
    }

    private fun queryPublicDownloadUriByName(fileName: String): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return runCatching {
            val projection = arrayOf(
                MediaStore.Downloads._ID,
                MediaStore.Downloads.RELATIVE_PATH,
                MediaStore.Downloads.IS_PENDING
            )
            val selection = "${MediaStore.Downloads.DISPLAY_NAME} = ?"
            appContext.contentResolver.query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                arrayOf(fileName),
                "${MediaStore.Downloads.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads._ID)
                val relCol = cursor.getColumnIndex(MediaStore.Downloads.RELATIVE_PATH)
                val pendingCol = cursor.getColumnIndex(MediaStore.Downloads.IS_PENDING)
                var matched: Uri? = null
                while (cursor.moveToNext()) {
                    val rel = if (relCol >= 0) cursor.getString(relCol).orEmpty() else ""
                    val isPending = if (pendingCol >= 0) cursor.getInt(pendingCol) else 0
                    if (rel.contains(BAHAR_DOWNLOAD_SUBDIR) && isPending == 0 && matched == null) {
                        val id = cursor.getLong(idCol)
                        matched = ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, id)
                    }
                }
                matched
            }
        }.getOrNull()
    }

    private fun queryMediaUriSize(uri: Uri): Long {
        val queriedSize = runCatching {
            appContext.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) else 0L
                } else {
                    0L
                }
            } ?: 0L
        }.getOrDefault(0L)
        if (queriedSize > 0L) return queriedSize

        return runCatching {
            appContext.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                afd.length
            } ?: 0L
        }.getOrDefault(0L)
    }

    private fun isSizeAndChecksumValidForUri(
        uri: Uri,
        actualSize: Long,
        expectedExactBytes: Long,
        expectedFileSizeMb: Double,
        expectedSha256: String
    ): Boolean {
        if (!isSizeSatisfied(actualSize, expectedExactBytes, expectedFileSizeMb)) return false
        val validHeader = runCatching {
            appContext.contentResolver.openInputStream(uri)?.use { isValidApkZipHeaderStream(it) } ?: false
        }.getOrDefault(false)
        if (!validHeader) return false
        if (expectedSha256.isNotBlank()) {
            val actualSha = computeUriSha256(uri) ?: return false
            if (!actualSha.equals(expectedSha256, ignoreCase = true)) return false
        }
        return true
    }

    private fun isFileCompleteAndValid(
        file: File,
        expectedExactBytes: Long,
        expectedFileSizeMb: Double,
        expectedSha256: String
    ): Boolean {
        if (!file.exists() || !file.isFile) return false
        if (!isSizeSatisfied(file.length(), expectedExactBytes, expectedFileSizeMb)) return false
        if (!isValidApkZipHeader(file)) return false
        if (expectedSha256.isNotBlank()) {
            val actualSha = computeFileSha256(file) ?: return false
            if (!actualSha.equals(expectedSha256, ignoreCase = true)) return false
        }
        return true
    }

    private fun isSizeSatisfied(
        actualSize: Long,
        expectedExactBytes: Long,
        expectedFileSizeMb: Double
    ): Boolean {
        if (actualSize < 1_000_000L) return false
        if (expectedExactBytes > 0L) {
            return actualSize == expectedExactBytes
        }
        if (expectedFileSizeMb > 0.0) {
            val minExpected = (expectedFileSizeMb * 1024.0 * 1024.0 * 0.98).toLong()
            return actualSize >= minExpected
        }
        return true
    }

    private fun computeUriSha256(uri: Uri): String? {
        return runCatching {
            appContext.contentResolver.openInputStream(uri)?.use { computeStreamSha256(it) }
        }.getOrNull()
    }

    private fun computeFileSha256(file: File): String? {
        return runCatching {
            file.inputStream().use { computeStreamSha256(it) }
        }.getOrNull()
    }

    private fun computeStreamSha256(input: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(16 * 1024)
        while (true) {
            val r = input.read(buf)
            if (r <= 0) break
            digest.update(buf, 0, r)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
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
                sourceLabelAr = "GitHub Releases",
                expectedSizeBytes = bestApkSize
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
        private const val PREFS_NAME = "bahar_app_update_prefs"
        private const val BAHAR_DOWNLOAD_SUBDIR = "Bahar"
        private const val APK_MIME_TYPE = "application/vnd.android.package-archive"
        private const val GITHUB_LATEST_RELEASE_API =
            "https://api.github.com/repos/magamhomadi/bahar-marine-app/releases/latest"

        private const val PREF_VERSION_NAME = "saved_version_name"
        private const val PREF_VERSION_CODE = "saved_version_code"
        private const val PREF_APK_URL = "saved_apk_url"
        private const val PREF_RELEASE_NOTES = "saved_release_notes"
        private const val PREF_SOURCE_LABEL = "saved_source_label"
        private const val PREF_EXPECTED_BYTES = "saved_expected_bytes"
        private const val PREF_SHA256 = "saved_sha256"
        private const val PREF_MEDIA_URI = "saved_media_uri"
        private const val PREF_FILE_PATH = "saved_file_path"
        private const val PREF_STAGING_PATH = "saved_staging_path"
        private const val PREF_DISPLAY_PATH = "saved_display_path"

        fun buildApkFileName(versionName: String): String {
            val cleanVer = (extractSemVer(versionName) ?: versionName)
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            return "Bahar_v$cleanVer.apk"
        }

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
                file.inputStream().use { isValidApkZipHeaderStream(it) }
            }.getOrDefault(false)
        }

        private fun isValidApkZipHeaderStream(ins: InputStream): Boolean {
            val b0 = ins.read()
            val b1 = ins.read()
            return b0 == 0x50 && b1 == 0x4B // 'P', 'K'
        }
    }
}
