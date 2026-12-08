package com.bahar.navigation.maps

import android.content.Context
import android.net.Uri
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

    private val _regions = MutableStateFlow(loadInitialRegions())
    val regions: StateFlow<List<CoastalChartRegion>> = _regions.asStateFlow()

    private val _activeChartFileName = MutableStateFlow(prefs.getString(KEY_ACTIVE_CHART, null))
    val activeChartFileName: StateFlow<String?> = _activeChartFileName.asStateFlow()

    private val _savedCustomMapUrl = MutableStateFlow(prefs.getString(KEY_SAVED_CUSTOM_URL, "") ?: "")
    val savedCustomMapUrl: StateFlow<String> = _savedCustomMapUrl.asStateFlow()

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

    private fun loadInitialRegions(): List<CoastalChartRegion> {
        val presets = listOf(
            CoastalChartRegion(
                id = "arabian_gulf_west",
                titleAr = "ساحل الخليج العربي (الجبيل - الخبر)",
                subtitleAr = "خريطة PMTiles تغطي الأعماق والممرات الساحلية",
                fileName = "arabian_gulf_west.pmtiles",
                estimatedSizeMb = 28.4f,
                defaultUrl = "https://build.protomaps.com/20241115.pmtiles"
            ),
            CoastalChartRegion(
                id = "red_sea_central",
                titleAr = "البحر الأحمر (الحديدة - جدة - ينبع)",
                subtitleAr = "خريطة الشعاب المرجانية والمراسي الساحلية",
                fileName = "red_sea_central.pmtiles",
                estimatedSizeMb = 34.0f,
                defaultUrl = ""
            ),
            CoastalChartRegion(
                id = "oman_gulf",
                titleAr = "بحر عُمان والباطنة",
                subtitleAr = "خط الساحل والمناطق العميقة للصيد",
                fileName = "oman_gulf.pmtiles",
                estimatedSizeMb = 24.5f,
                defaultUrl = ""
            )
        )

        val savedUrl = prefs.getString(KEY_SAVED_CUSTOM_URL, "") ?: ""
        val customMbtiles = File(chartsDir, "bahar_custom_chart.mbtiles")
        val customPmtiles = File(chartsDir, "bahar_custom_chart.pmtiles")
        val customEntry = when {
            customMbtiles.exists() && customMbtiles.length() > 0L -> CoastalChartRegion(
                id = CUSTOM_URL_REGION_ID,
                titleAr = "الخريطة المخصصة من الرابط",
                subtitleAr = "ملف خريطة مخصص للعمل بدون إنترنت (mbtiles)",
                fileName = customMbtiles.name,
                estimatedSizeMb = (customMbtiles.length() / (1024f * 1024f)).coerceAtLeast(0.1f),
                defaultUrl = savedUrl
            )
            customPmtiles.exists() && customPmtiles.length() > 0L -> CoastalChartRegion(
                id = CUSTOM_URL_REGION_ID,
                titleAr = "الخريطة المخصصة من الرابط",
                subtitleAr = "ملف خريطة مخصص للعمل بدون إنترنت (pmtiles)",
                fileName = customPmtiles.name,
                estimatedSizeMb = (customPmtiles.length() / (1024f * 1024f)).coerceAtLeast(0.1f),
                defaultUrl = savedUrl
            )
            else -> null
        }

        val allPresets = if (customEntry != null) listOf(customEntry) + presets else presets

        return allPresets.map { region ->
            val target = File(chartsDir, region.fileName)
            val part = File(chartsDir, "${region.fileName}.part")
            when {
                target.exists() && target.length() > 0L -> region.copy(
                    status = ChartDownloadStatus.DOWNLOADED,
                    downloadedBytes = target.length(),
                    totalBytes = target.length()
                )
                part.exists() && part.length() > 0L -> region.copy(
                    status = ChartDownloadStatus.PAUSED,
                    downloadedBytes = part.length(),
                    totalBytes = (region.estimatedSizeMb * 1024f * 1024f).toLong()
                )
                else -> region
            }
        }
    }

    fun startOrResumeDownload(regionId: String, customUrl: String? = null) {
        val current = _regions.value.firstOrNull { it.id == regionId } ?: return
        val downloadUrl = customUrl?.trim()?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
            ?: current.defaultUrl

        if (downloadUrl.isBlank()) {
            updateRegion(regionId) {
                it.copy(
                    status = ChartDownloadStatus.ERROR,
                    errorMessage = "أدخل رابط ملف MBTiles / PMTiles أو استورد ملفاً من الهاتف"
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
        if (_activeChartFileName.value == region.fileName) {
            setActiveChart(null)
        }
        updateRegion(regionId) {
            it.copy(
                status = ChartDownloadStatus.NOT_DOWNLOADED,
                downloadedBytes = 0L,
                totalBytes = 0L,
                errorMessage = null
            )
        }
    }

    fun importLocalChartFromUri(uri: Uri, targetFileName: String) {
        scope.launch {
            val safeName = if (targetFileName.endsWith(".mbtiles") || targetFileName.endsWith(".pmtiles")) {
                targetFileName
            } else {
                "$targetFileName.pmtiles"
            }
            val destFile = File(chartsDir, safeName)
            runCatching {
                appContext.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output, bufferSize = 16 * 1024)
                    }
                } ?: error("تعذر قراءة الملف المختار")
                setActiveChart(safeName)
                val customId = "imported_${safeName.hashCode()}"
                val importedEntry = CoastalChartRegion(
                    id = customId,
                    titleAr = "خريطة محلية: $safeName",
                    subtitleAr = "تم الاستيراد من ذاكرة الهاتف للعمل أوفلاين",
                    fileName = safeName,
                    estimatedSizeMb = (destFile.length() / (1024f * 1024f)).coerceAtLeast(0.1f),
                    defaultUrl = "",
                    status = ChartDownloadStatus.DOWNLOADED,
                    downloadedBytes = destFile.length(),
                    totalBytes = destFile.length()
                )
                _regions.update { existing ->
                    listOf(importedEntry) + existing.filterNot { it.fileName == safeName }
                }
            }
        }
    }

    fun setActiveChart(fileName: String?) {
        prefs.edit().putString(KEY_ACTIVE_CHART, fileName).apply()
        _activeChartFileName.value = fileName
    }

    fun resolveActiveChartFile(): File? {
        val preferred = _activeChartFileName.value
        if (!preferred.isNullOrBlank()) {
            val f = File(chartsDir, preferred)
            if (f.exists() && f.length() > 0L) return f
        }
        return chartsDir.listFiles()
            ?.firstOrNull {
                !it.name.endsWith(".part") &&
                    (it.name.endsWith(".mbtiles") || it.name.endsWith(".pmtiles")) &&
                    it.length() > 0L
            }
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
        const val CUSTOM_URL_REGION_ID = "custom_link_chart"
    }
}
