package com.bahar.navigation.maps

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

enum class ChartDownloadStatus {
    NOT_DOWNLOADED,
    DOWNLOADING,
    PAUSED,
    DOWNLOADED,
    ERROR
}

data class CoastalChartRegion(
    val id: String,
    val titleAr: String,
    val subtitleAr: String,
    val fileName: String,
    val estimatedSizeMb: Float,
    val defaultUrl: String,
    val status: ChartDownloadStatus = ChartDownloadStatus.NOT_DOWNLOADED,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val errorMessage: String? = null
) {
    val progressFraction: Float
        get() = when {
            status == ChartDownloadStatus.DOWNLOADED -> 1f
            totalBytes > 0L -> (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            estimatedSizeMb > 0f && downloadedBytes > 0L ->
                (downloadedBytes / (estimatedSizeMb * 1024f * 1024f)).coerceIn(0f, 0.99f)
            else -> 0f
        }
}

class OfflineMapManager(context: Context) {

    private val appContext = context.applicationContext
    private val chartsDir = File(appContext.filesDir, "charts").apply { if (!exists()) mkdirs() }
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = mutableMapOf<String, Job>()

    private val _regions = MutableStateFlow(loadLocalChartsOnly())
    val regions: StateFlow<List<CoastalChartRegion>> = _regions.asStateFlow()

    private val _activeChartFileName = MutableStateFlow(prefs.getString(KEY_ACTIVE_CHART, null))
    val activeChartFileName: StateFlow<String?> = _activeChartFileName.asStateFlow()

    private val _savedCustomMapUrl = MutableStateFlow(prefs.getString(KEY_SAVED_CUSTOM_URL, "") ?: "")
    val savedCustomMapUrl: StateFlow<String> = _savedCustomMapUrl.asStateFlow()

    private val _importErrorMessage = MutableStateFlow<String?>(null)
    val importErrorMessage: StateFlow<String?> = _importErrorMessage.asStateFlow()

    fun clearImportError() {
        _importErrorMessage.value = null
    }

    fun saveCustomMapUrl(url: String) {
        val cleaned = url.trim()
        prefs.edit().putString(KEY_SAVED_CUSTOM_URL, cleaned).apply()
        _savedCustomMapUrl.value = cleaned
    }

    fun startCustomUrlDownload(rawUrl: String): Boolean {
        val url = rawUrl.trim()
        if (!url.startsWith("https://") && !url.startsWith("http://")) {
            return false
        }
        saveCustomMapUrl(url)
        val ext = if (url.substringBefore('?').endsWith(".mbtiles", ignoreCase = true)) {
            "mbtiles"
        } else {
            "pmtiles"
        }
        val fileName = "bahar_custom_chart.$ext"
        val customId = CUSTOM_URL_REGION_ID
        val existing = _regions.value.firstOrNull { it.id == customId }
        val entry = existing?.copy(defaultUrl = url) ?: CoastalChartRegion(
            id = customId,
            titleAr = "الخريطة المخصصة من الرابط",
            subtitleAr = "ملف خريطة مخصص للعمل بدون إنترنت ($ext)",
            fileName = fileName,
            estimatedSizeMb = 25.0f,
            defaultUrl = url
        )
        _regions.update { list ->
            listOf(entry) + list.filterNot { it.id == customId }
        }
        startOrResumeDownload(customId, url)
        return true
    }

    private fun loadLocalChartsOnly(): List<CoastalChartRegion> {
        val files = chartsDir.listFiles() ?: emptyArray()
        val entries = mutableListOf<CoastalChartRegion>()
        val savedUrl = prefs.getString(KEY_SAVED_CUSTOM_URL, "") ?: ""

        for (file in files.sortedByDescending { it.lastModified() }) {
            if (!file.isFile || file.name.endsWith(".part") || file.length() <= 0L) continue
            val isMbtiles = file.name.endsWith(".mbtiles", ignoreCase = true)
            val isPmtiles = file.name.endsWith(".pmtiles", ignoreCase = true)
            if (!isMbtiles && !isPmtiles) continue
            if (!LocalMapStyles.isValidLocalChartFile(file)) {
                file.delete()
                continue
            }

            val isCustomUrl = file.name == "bahar_custom_chart.mbtiles" || file.name == "bahar_custom_chart.pmtiles"
            val id = if (isCustomUrl) CUSTOM_URL_REGION_ID else "local_${file.name.hashCode()}"
            val storedDisplay = prefs.getString("$KEY_DISPLAY_NAME_PREFIX${file.name}", null)
                ?.takeIf { it.isNotBlank() && !it.startsWith("msf:", ignoreCase = true) }
                ?: cleanDisplayName(file.name)
            val formatLabel = if (isMbtiles) "MBTiles" else "PMTiles"
            val sizeMb = (file.length() / (1024f * 1024f)).coerceAtLeast(0.01f)

            entries.add(
                CoastalChartRegion(
                    id = id,
                    titleAr = storedDisplay,
                    subtitleAr = "ملف خريطة محلي ($formatLabel) · جاهز للعمل أوفلاين",
                    fileName = file.name,
                    estimatedSizeMb = sizeMb,
                    defaultUrl = if (isCustomUrl) savedUrl else "",
                    status = ChartDownloadStatus.DOWNLOADED,
                    downloadedBytes = file.length(),
                    totalBytes = file.length()
                )
            )
        }
        return entries
    }

    fun startOrResumeDownload(regionId: String, customUrl: String? = null) {
        val current = _regions.value.firstOrNull { it.id == regionId } ?: return
        val downloadUrl = customUrl?.trim()?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
            ?: current.defaultUrl

        if (downloadUrl.isBlank()) {
            updateRegion(regionId) {
                it.copy(
                    status = ChartDownloadStatus.ERROR,
                    errorMessage = "أدخل رابط ملف MBTiles / PMTiles صالح أو استورد ملفاً من الهاتف"
                )
            }
            return
        }

        activeJobs[regionId]?.cancel()
        val job = scope.launch {
            val partFile = File(chartsDir, "${current.fileName}.part")
            val finalFile = File(chartsDir, current.fileName)
            var existingBytes = if (partFile.exists()) partFile.length() else 0L

            updateRegion(regionId) {
                it.copy(
                    status = ChartDownloadStatus.DOWNLOADING,
                    downloadedBytes = existingBytes,
                    errorMessage = null
                )
            }

            var connection: HttpURLConnection? = null
            try {
                connection = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15_000
                    readTimeout = 20_000
                    setRequestProperty("User-Agent", MapLibreNetworkConfig.USER_AGENT)
                    if (existingBytes > 0L) {
                        setRequestProperty("Range", "bytes=$existingBytes-")
                    }
                }
                val code = connection.responseCode
                val appendMode = (code == HttpURLConnection.HTTP_PARTIAL && existingBytes > 0L)
                if (!appendMode) {
                    existingBytes = 0L
                }
                if (code !in 200..299) {
                    throw IllegalStateException("خطأ خادم التحميل ($code)")
                }

                val contentLen = connection.contentLengthLong
                val totalExpected = if (contentLen > 0L) existingBytes + contentLen
                else (current.estimatedSizeMb * 1024f * 1024f).toLong()

                val buffer = ByteArray(16 * 1024)
                var copied = existingBytes
                var lastUiUpdateMs = System.currentTimeMillis()

                connection.inputStream.use { input ->
                    FileOutputStream(partFile, appendMode).use { output ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            copied += read
                            val now = System.currentTimeMillis()
                            if (now - lastUiUpdateMs >= 180L) {
                                lastUiUpdateMs = now
                                val snapshotCopied = copied
                                updateRegion(regionId) {
                                    it.copy(
                                        status = ChartDownloadStatus.DOWNLOADING,
                                        downloadedBytes = snapshotCopied,
                                        totalBytes = totalExpected
                                    )
                                }
                            }
                        }
                    }
                }

                if (finalFile.exists()) finalFile.delete()
                partFile.renameTo(finalFile)
                if (!LocalMapStyles.isValidLocalChartFile(finalFile)) {
                    finalFile.delete()
                    throw IllegalStateException("الملف المحمّل ليس ملف MBTiles أو PMTiles صالحاً")
                }

                setActiveChart(current.fileName)
                updateRegion(regionId) {
                    it.copy(
                        status = ChartDownloadStatus.DOWNLOADED,
                        downloadedBytes = finalFile.length(),
                        totalBytes = finalFile.length(),
                        errorMessage = null
                    )
                }
            } catch (_: CancellationException) {
                val partialLen = if (partFile.exists()) partFile.length() else existingBytes
                updateRegion(regionId) {
                    it.copy(
                        status = ChartDownloadStatus.PAUSED,
                        downloadedBytes = partialLen
                    )
                }
            } catch (ex: Exception) {
                updateRegion(regionId) {
                    it.copy(
                        status = ChartDownloadStatus.ERROR,
                        errorMessage = ex.localizedMessage ?: "تعذر تنزيل الخريطة"
                    )
                }
            } finally {
                connection?.disconnect()
            }
        }
        activeJobs[regionId] = job
    }

    fun pauseDownload(regionId: String) {
        activeJobs[regionId]?.cancel()
        activeJobs.remove(regionId)
    }

    fun deleteChart(regionId: String) {
        activeJobs[regionId]?.cancel()
        activeJobs.remove(regionId)
        val region = _regions.value.firstOrNull { it.id == regionId } ?: return
        File(chartsDir, region.fileName).delete()
        File(chartsDir, "${region.fileName}.part").delete()
        prefs.edit().remove("$KEY_DISPLAY_NAME_PREFIX${region.fileName}").apply()
        if (_activeChartFileName.value == region.fileName) {
            setActiveChart(null)
        }
        _regions.update { list -> list.filterNot { it.id == regionId } }
    }

    fun importLocalChartFromUri(uri: Uri, onImportedSuccess: () -> Unit = {}) {
        _importErrorMessage.value = null
        scope.launch {
            val resolvedName = resolveRealDisplayName(uri)
            val tempFile = File(chartsDir, "import_tmp_${System.currentTimeMillis()}.tmp")

            val result = runCatching {
                appContext.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        input.copyTo(output, bufferSize = 32 * 1024)
                    }
                } ?: error("تعذر قراءة الملف المختار من الهاتف")

                val detectedFormat = LocalMapStyles.detectChartFormat(tempFile)
                val ext = when (detectedFormat) {
                    LocalMapStyles.ChartFormat.MBTILES -> "mbtiles"
                    LocalMapStyles.ChartFormat.PMTILES -> "pmtiles"
                    LocalMapStyles.ChartFormat.UNKNOWN -> error(
                        "صيغة الملف غير مدعومة. يرجى اختيار ملف خريطة صالح بصيغة .mbtiles أو .pmtiles"
                    )
                }

                if (!LocalMapStyles.isValidLocalChartFile(tempFile)) {
                    error("تعذر فتح ملف الخريطة؛ قد يكون الملف تالفاً أو غير مكتمل")
                }

                val displayTitle = ensureCleanDisplayTitle(resolvedName, ext)
                val safeDiskName = sanitizeDiskFileName(displayTitle, ext)
                val destFile = File(chartsDir, safeDiskName)
                if (destFile.exists()) destFile.delete()
                if (!tempFile.renameTo(destFile)) {
                    tempFile.copyTo(destFile, overwrite = true)
                    tempFile.delete()
                }

                prefs.edit().putString("$KEY_DISPLAY_NAME_PREFIX$safeDiskName", displayTitle).apply()
                setActiveChart(safeDiskName)

                val formatLabel = if (ext == "mbtiles") "MBTiles" else "PMTiles"
                val importedEntry = CoastalChartRegion(
                    id = "local_${safeDiskName.hashCode()}",
                    titleAr = displayTitle,
                    subtitleAr = "ملف خريطة محلي ($formatLabel) · مستورد من الهاتف",
                    fileName = safeDiskName,
                    estimatedSizeMb = (destFile.length() / (1024f * 1024f)).coerceAtLeast(0.01f),
                    defaultUrl = "",
                    status = ChartDownloadStatus.DOWNLOADED,
                    downloadedBytes = destFile.length(),
                    totalBytes = destFile.length()
                )
                _regions.update { existing ->
                    listOf(importedEntry) + existing.filterNot { it.fileName == safeDiskName }
                }
            }

            result.onFailure { err ->
                tempFile.delete()
                _importErrorMessage.value = err.localizedMessage ?: "تعذر استيراد ملف الخريطة"
            }.onSuccess {
                withContext(Dispatchers.Main) {
                    onImportedSuccess()
                }
            }
        }
    }

    private fun resolveRealDisplayName(uri: Uri): String {
        runCatching {
            appContext.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)?.trim()
                        if (!name.isNullOrBlank() && !isSystemDocumentId(name)) {
                            return name
                        }
                    }
                }
            }
        }
        val segment = uri.lastPathSegment?.substringAfterLast('/')?.trim().orEmpty()
        return if (segment.isNotBlank() && !isSystemDocumentId(segment)) {
            segment
        } else {
            ""
        }
    }

    private fun isSystemDocumentId(name: String): Boolean {
        val lower = name.lowercase()
        return lower.startsWith("msf:") ||
            lower.startsWith("primary:") ||
            lower.startsWith("raw:") ||
            lower.all { it.isDigit() }
    }

    private fun ensureCleanDisplayTitle(rawName: String, ext: String): String {
        val cleaned = rawName
            .substringAfterLast('/')
            .substringAfterLast(':')
            .trim()
        val base = cleaned
            .removeSuffix(".mbtiles")
            .removeSuffix(".MBTILES")
            .removeSuffix(".pmtiles")
            .removeSuffix(".PMTILES")
            .trim()
        return if (base.isBlank() || base.all { it.isDigit() }) {
            "خريطة_ساحلية.$ext"
        } else {
            "$base.$ext"
        }
    }

    private fun sanitizeDiskFileName(displayTitle: String, ext: String): String {
        val base = displayTitle
            .substringBeforeLast('.')
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .trim('_')
        val prefix = if (base.isNotBlank()) base.take(40) else "chart"
        return "${prefix}_${(displayTitle.hashCode().toUInt())}.$ext"
    }

    private fun cleanDisplayName(fileName: String): String {
        return fileName.removePrefix("local_").ifBlank { fileName }
    }

    fun setActiveChart(fileName: String?) {
        prefs.edit().putString(KEY_ACTIVE_CHART, fileName).apply()
        _activeChartFileName.value = fileName
    }

    fun resolveActiveChartFile(): File? {
        val preferred = _activeChartFileName.value
        if (preferred.isNullOrBlank()) return null
        val f = File(chartsDir, preferred)
        return if (LocalMapStyles.isValidLocalChartFile(f)) f else null
    }

    private fun updateRegion(regionId: String, transform: (CoastalChartRegion) -> CoastalChartRegion) {
        _regions.update { list ->
            list.map { if (it.id == regionId) transform(it) else it }
        }
    }

    companion object {
        private const val PREFS_NAME = "bahar_offline_charts"
        private const val KEY_ACTIVE_CHART = "active_chart_file"
        private const val KEY_SAVED_CUSTOM_URL = "saved_custom_map_url"
        private const val KEY_DISPLAY_NAME_PREFIX = "chart_display_name_"
        const val CUSTOM_URL_REGION_ID = "custom_link_chart"
    }
}
