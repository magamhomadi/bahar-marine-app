package com.bahar.navigation.data

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.bahar.navigation.data.local.TrackEntity
import com.bahar.navigation.data.local.TrackPointEntity
import com.bahar.navigation.data.local.WaypointCategory
import com.bahar.navigation.data.local.WaypointEntity
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class SnapshotPointLabel(
    val name: String,
    val category: WaypointCategory,
    val screenX: Float,
    val screenY: Float
)

data class ParsedGpxResult(
    val waypoints: List<WaypointEntity>,
    val skippedInvalidCount: Int
)

enum class MapSnapshotDestination {
    SHARE_WHATSAPP,
    SHARE_GENERAL,
    SAVE_GALLERY
}

data class MapSnapshotExportRequest(
    val id: Long = System.currentTimeMillis(),
    val destination: MapSnapshotDestination
)

object GpxAndMapExporter {

    private fun utcIsoFormat(): SimpleDateFormat {
        return SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
    }

    private fun fileStamp(): String {
        return SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    }

    fun buildGpxFileName(): String = "bahar_waypoints_${fileStamp()}.gpx"

    fun buildTripGpxFileName(): String = "bahar_trip_${fileStamp()}.gpx"

    fun buildPngFileName(): String = "bahar_map_${fileStamp()}.png"

    fun buildSingleTripGpxXml(
        tripTitle: String,
        timestampMs: Long,
        latitude: Double,
        longitude: Double,
        description: String,
        trackPoints: List<TrackPointEntity>
    ): String {
        val iso = utcIsoFormat()
        val nowIso = iso.format(Date(timestampMs))
        val sb = StringBuilder(2048)

        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        sb.append(
            "<gpx version=\"1.1\" creator=\"Bahar Marine Navigation\" " +
                "xmlns=\"http://www.topografix.com/GPX/1/1\" " +
                "xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\" " +
                "xsi:schemaLocation=\"http://www.topografix.com/GPX/1/1 http://www.topografix.com/GPX/1/1/gpx.xsd\">\n"
        )
        sb.append("  <metadata>\n")
        sb.append("    <name>").append(escapeXml(tripTitle)).append("</name>\n")
        sb.append("    <desc>").append(escapeXml(description)).append("</desc>\n")
        sb.append("    <time>").append(nowIso).append("</time>\n")
        sb.append("  </metadata>\n")

        if (latitude != 0.0 || longitude != 0.0) {
            val latStr = String.format(Locale.US, "%.6f", latitude)
            val lonStr = String.format(Locale.US, "%.6f", longitude)
            sb.append("  <wpt lat=\"").append(latStr).append("\" lon=\"").append(lonStr).append("\">\n")
            sb.append("    <time>").append(nowIso).append("</time>\n")
            sb.append("    <name>").append(escapeXml(tripTitle)).append("</name>\n")
            sb.append("    <desc>").append(escapeXml(description)).append("</desc>\n")
            sb.append("    <sym>Fishing Area</sym>\n")
            sb.append("    <type>FISHING_SPOT</type>\n")
            sb.append("  </wpt>\n")
        }

        if (trackPoints.size >= 2) {
            sb.append("  <trk>\n")
            sb.append("    <name>").append(escapeXml(tripTitle)).append("</name>\n")
            sb.append("    <desc>").append(escapeXml(description)).append("</desc>\n")
            sb.append("    <trkseg>\n")
            for (pt in trackPoints) {
                val latStr = String.format(Locale.US, "%.6f", pt.latitude)
                val lonStr = String.format(Locale.US, "%.6f", pt.longitude)
                val ptTime = iso.format(Date(pt.timestampMs))
                sb.append("      <trkpt lat=\"").append(latStr).append("\" lon=\"").append(lonStr).append("\">\n")
                sb.append("        <time>").append(ptTime).append("</time>\n")
                sb.append("      </trkpt>\n")
            }
            sb.append("    </trkseg>\n")
            sb.append("  </trk>\n")
        }

        sb.append("</gpx>\n")
        return sb.toString()
    }

    fun buildGpxXml(
        waypoints: List<WaypointEntity>,
        trackPoints: List<TrackPointEntity>,
        includeTracks: Boolean,
        tracks: List<TrackEntity> = emptyList()
    ): String {
        val iso = utcIsoFormat()
        val nowIso = iso.format(Date())
        val sb = StringBuilder(4096)

        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        sb.append(
            "<gpx version=\"1.1\" creator=\"Bahar Marine Navigation\" " +
                "xmlns=\"http://www.topografix.com/GPX/1/1\" " +
                "xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\" " +
                "xsi:schemaLocation=\"http://www.topografix.com/GPX/1/1 http://www.topografix.com/GPX/1/1/gpx.xsd\">\n"
        )
        sb.append("  <metadata>\n")
        sb.append("    <name>Bahar Marine Waypoints</name>\n")
        sb.append("    <desc>نقاط ومسارات تطبيق بحّار للملاحة البحرية</desc>\n")
        sb.append("    <time>").append(nowIso).append("</time>\n")
        sb.append("  </metadata>\n")

        for (wp in waypoints) {
            val latStr = String.format(Locale.US, "%.6f", wp.latitude)
            val lonStr = String.format(Locale.US, "%.6f", wp.longitude)
            val timeStr = iso.format(Date(wp.createdAtEpochMs))
            val descText = buildString {
                append(wp.category.labelAr)
                if (wp.notes.isNotBlank()) {
                    append(" - ")
                    append(wp.notes.trim())
                }
            }
            sb.append("  <wpt lat=\"").append(latStr).append("\" lon=\"").append(lonStr).append("\">\n")
            sb.append("    <time>").append(timeStr).append("</time>\n")
            sb.append("    <name>").append(escapeXml(wp.name)).append("</name>\n")
            sb.append("    <desc>").append(escapeXml(descText)).append("</desc>\n")
            sb.append("    <sym>").append(gpxSymbolForCategory(wp.category)).append("</sym>\n")
            sb.append("    <type>").append(wp.category.name).append("</type>\n")
            sb.append("  </wpt>\n")
        }

        if (includeTracks && trackPoints.size >= 2) {
            val tracksById = tracks.associateBy { it.id }
            val grouped = trackPoints.groupBy { it.trackId }
            var trackIndex = 1
            for ((trackId, pts) in grouped) {
                if (pts.size >= 2) {
                    val trackTitle = tracksById[trackId]?.title?.trim().orEmpty()
                        .ifBlank { "مسار بحّار #$trackIndex (ID $trackId)" }
                    sb.append("  <trk>\n")
                    sb.append("    <name>").append(escapeXml(trackTitle)).append("</name>\n")
                    sb.append("    <trkseg>\n")
                    for (pt in pts) {
                        val latStr = String.format(Locale.US, "%.6f", pt.latitude)
                        val lonStr = String.format(Locale.US, "%.6f", pt.longitude)
                        val ptTime = iso.format(Date(pt.timestampMs))
                        sb.append("      <trkpt lat=\"").append(latStr).append("\" lon=\"").append(lonStr).append("\">\n")
                        sb.append("        <time>").append(ptTime).append("</time>\n")
                        sb.append("      </trkpt>\n")
                    }
                    sb.append("    </trkseg>\n")
                    sb.append("  </trk>\n")
                    trackIndex += 1
                }
            }
        }

        sb.append("</gpx>\n")
        return sb.toString()
    }

    fun parseGpxFromUri(context: Context, uri: Uri): Result<ParsedGpxResult> {
        return runCatching {
            val stream = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("تعذر فتح الملف المحدد")
            stream.use { input ->
                parseGpxInputStream(input)
            }
        }
    }

    fun parseGpxInputStream(input: InputStream): ParsedGpxResult {
        val factory = XmlPullParserFactory.newInstance().apply {
            isNamespaceAware = true
            runCatching {
                setFeature("http://xmlpull.org/v1/docdecl", false)
            }
        }
        val bis = BufferedInputStream(input)
        bis.mark(4)
        val bom = ByteArray(3)
        val readBom = bis.read(bom)
        if (!(readBom == 3 &&
                bom[0] == 0xEF.toByte() &&
                bom[1] == 0xBB.toByte() &&
                bom[2] == 0xBF.toByte())
        ) {
            bis.reset()
        }
        val reader = InputStreamReader(bis, StandardCharsets.UTF_8)
        val parser = factory.newPullParser()
        parser.setInput(reader)

        val wptList = mutableListOf<WaypointEntity>()
        val rtePtList = mutableListOf<WaypointEntity>()
        var skippedInvalid = 0

        var activeTagKind: String? = null
        var currentLat: Double? = null
        var currentLon: Double? = null
        var currentName = ""
        var currentDesc = ""
        var currentType = ""
        var currentSym = ""
        var currentTextTag: String? = null

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    val tagName = parser.name?.lowercase(Locale.ROOT) ?: ""
                    if (tagName == "wpt" || tagName == "rtept") {
                        activeTagKind = tagName
                        currentLat = parser.getAttributeValue(null, "lat")?.trim()?.toDoubleOrNull()
                        currentLon = parser.getAttributeValue(null, "lon")?.trim()?.toDoubleOrNull()
                        currentName = ""
                        currentDesc = ""
                        currentType = ""
                        currentSym = ""
                        currentTextTag = null
                    } else if (activeTagKind != null) {
                        if (tagName == "name" || tagName == "desc" || tagName == "cmt" || tagName == "type" || tagName == "sym") {
                            currentTextTag = tagName
                        }
                    }
                }

                XmlPullParser.TEXT, XmlPullParser.CDSECT -> {
                    val tag = currentTextTag
                    if (activeTagKind != null && tag != null) {
                        val chunk = parser.text ?: ""
                        when (tag) {
                            "name" -> currentName += chunk
                            "desc", "cmt" -> currentDesc += chunk
                            "type" -> currentType += chunk
                            "sym" -> currentSym += chunk
                        }
                    }
                }

                XmlPullParser.END_TAG -> {
                    val tagName = parser.name?.lowercase(Locale.ROOT) ?: ""
                    if (tagName == currentTextTag) {
                        currentTextTag = null
                    }
                    if (activeTagKind != null && tagName == activeTagKind) {
                        val lat = currentLat
                        val lon = currentLon
                        val validCoords = lat != null && lon != null &&
                            !lat.isNaN() && !lon.isNaN() &&
                            lat in -90.0..90.0 && lon in -180.0..180.0 &&
                            (lat != 0.0 || lon != 0.0)
                        if (validCoords && lat != null && lon != null) {
                            val resolvedCategory = inferCategoryFromGpx(
                                typeText = currentType,
                                symText = currentSym,
                                nameText = currentName,
                                descText = currentDesc
                            )
                            val fallbackIndex = (if (activeTagKind == "wpt") wptList.size else rtePtList.size) + 1
                            val cleanName = currentName.trim().ifBlank { "${resolvedCategory.labelAr} #$fallbackIndex" }
                            val cleanNotes = currentDesc.trim()
                            val entity = WaypointEntity(
                                name = cleanName,
                                latitude = lat,
                                longitude = lon,
                                category = resolvedCategory,
                                notes = cleanNotes,
                                createdAtEpochMs = System.currentTimeMillis()
                            )
                            if (activeTagKind == "wpt") {
                                wptList.add(entity)
                            } else {
                                rtePtList.add(entity)
                            }
                        } else {
                            skippedInvalid += 1
                        }
                        activeTagKind = null
                        currentTextTag = null
                    }
                }
            }
            eventType = parser.next()
        }

        val finalPoints = if (wptList.isNotEmpty()) wptList else rtePtList
        return ParsedGpxResult(waypoints = finalPoints, skippedInvalidCount = skippedInvalid)
    }

    fun writeGpxToCacheFile(context: Context, fileName: String, gpxXml: String): File {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val target = File(exportDir, fileName)
        OutputStreamWriter(FileOutputStream(target), StandardCharsets.UTF_8).use { writer ->
            writer.write(gpxXml)
            writer.flush()
        }
        return target
    }

    fun writePngToCacheFile(context: Context, fileName: String, bitmap: Bitmap): File {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val target = File(exportDir, fileName)
        FileOutputStream(target).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        return target
    }

    fun shareFileViaProvider(
        context: Context,
        file: File,
        mimeType: String,
        chooserTitle: String,
        extraText: String,
        preferWhatsApp: Boolean
    ): Result<Unit> {
        return runCatching {
            val authority = "${context.packageName}.fileprovider"
            val contentUri = FileProvider.getUriForFile(context, authority, file)
            val baseIntent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, contentUri)
                if (extraText.isNotBlank()) {
                    putExtra(Intent.EXTRA_TEXT, extraText)
                }
                clipData = ClipData.newRawUri(file.name, contentUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            if (preferWhatsApp) {
                val waPackage = resolveInstalledWhatsAppPackage(context)
                if (waPackage != null) {
                    val waIntent = Intent(baseIntent).setPackage(waPackage)
                    context.startActivity(waIntent)
                    return@runCatching
                }
            }

            val chooser = Intent.createChooser(baseIntent, chooserTitle).apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(chooser)
        }
    }

    private fun resolveInstalledWhatsAppPackage(context: Context): String? {
        val candidates = listOf("com.whatsapp", "com.whatsapp.w4b")
        val pm = context.packageManager
        for (pkg in candidates) {
            val checkIntent = Intent(Intent.ACTION_SEND).setPackage(pkg).setType("*/*")
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.resolveActivity(checkIntent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.resolveActivity(checkIntent, 0)
            }
            if (resolved != null) {
                return pkg
            }
        }
        return null
    }

    fun saveGpxToDownloads(context: Context, fileName: String, gpxXml: String): Result<String> {
        return runCatching {
            val bytes = gpxXml.toByteArray(StandardCharsets.UTF_8)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, "application/gpx+xml")
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Bahar")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("تعذر إنشاء الملف في مجلد التنزيلات")
                try {
                    resolver.openOutputStream(itemUri)?.use { out ->
                        out.write(bytes)
                        out.flush()
                    } ?: throw IllegalStateException("تعذر الكتابة إلى مجلد التنزيلات")
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    resolver.update(itemUri, values, null, null)
                } catch (e: Throwable) {
                    runCatching { resolver.delete(itemUri, null, null) }
                    throw e
                }
                "Downloads/Bahar/$fileName"
            } else {
                @Suppress("DEPRECATION")
                val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val baharDir = File(downloadsDir, "Bahar").apply { mkdirs() }
                val outFile = File(baharDir, fileName)
                FileOutputStream(outFile).use { out ->
                    out.write(bytes)
                    out.flush()
                }
                MediaScannerConnection.scanFile(context, arrayOf(outFile.absolutePath), arrayOf("application/gpx+xml"), null)
                outFile.absolutePath
            }
        }
    }

    fun savePngToGallery(context: Context, fileName: String, bitmap: Bitmap): Result<String> {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Bahar")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val itemUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("تعذر إنشاء الصورة في المعرض")
                try {
                    resolver.openOutputStream(itemUri)?.use { out ->
                        if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                            throw IllegalStateException("تعذر ضغط صورة PNG")
                        }
                        out.flush()
                    } ?: throw IllegalStateException("تعذر الكتابة إلى المعرض")
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(itemUri, values, null, null)
                } catch (e: Throwable) {
                    runCatching { resolver.delete(itemUri, null, null) }
                    throw e
                }
                "Pictures/Bahar/$fileName"
            } else {
                @Suppress("DEPRECATION")
                val picturesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
                val baharDir = File(picturesDir, "Bahar").apply { mkdirs() }
                val outFile = File(baharDir, fileName)
                FileOutputStream(outFile).use { out ->
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                        throw IllegalStateException("تعذر حفظ صورة PNG")
                    }
                    out.flush()
                }
                MediaScannerConnection.scanFile(context, arrayOf(outFile.absolutePath), arrayOf("image/png"), null)
                outFile.absolutePath
            }
        }
    }

    fun renderWaypointLabelsOnSnapshot(
        sourceBitmap: Bitmap,
        mapViewWidth: Int,
        mapViewHeight: Int,
        labels: List<SnapshotPointLabel>
    ): Bitmap {
        val output = sourceBitmap.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(output)
        val width = output.width.toFloat()
        val height = output.height.toFloat()

        val scaleX = if (mapViewWidth > 0) width / mapViewWidth.toFloat() else 1f
        val scaleY = if (mapViewHeight > 0) height / mapViewHeight.toFloat() else 1f
        val baseDensityScale = (width / 1080f).coerceIn(0.75f, 2.0f)

        val labelTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 30f * baseDensityScale
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(215, 11, 31, 51)
            style = Paint.Style.FILL
        }
        val pillBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(220, 255, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = 2.2f * baseDensityScale
        }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }

        val drawnRects = mutableListOf<RectF>()
        val padH = 14f * baseDensityScale
        val padV = 8f * baseDensityScale
        val margin = 16f * baseDensityScale
        val topSafeMargin = 84f * baseDensityScale
        val bottomSafeMargin = 92f * baseDensityScale

        for (item in labels) {
            val px = item.screenX * scaleX
            val py = item.screenY * scaleY
            val inBounds = px >= -40f && px <= width + 40f && py >= -40f && py <= height + 40f
            if (inBounds) {
                dotPaint.color = when (item.category) {
                    WaypointCategory.FISHING_SPOT -> Color.parseColor("#10B981")
                    WaypointCategory.SHALLOW_SHOAL -> Color.parseColor("#F59E0B")
                    WaypointCategory.HAZARD_REEF -> Color.parseColor("#EF4444")
                    WaypointCategory.SIGNAL_COVERAGE -> Color.parseColor("#38BDF8")
                    WaypointCategory.HOME_PORT -> Color.parseColor("#D97706")
                }

                // Draw crisp point marker ring to guarantee visibility even if annotation sprite was subtle
                canvas.drawCircle(px, py, 10f * baseDensityScale, pillBorderPaint)
                canvas.drawCircle(px, py, 8f * baseDensityScale, dotPaint)

                val displayText = if (item.name.length > 22) item.name.take(21) + "…" else item.name
                val textWidth = labelTextPaint.measureText(displayText)
                val fm = labelTextPaint.fontMetrics
                val textHeight = fm.descent - fm.ascent

                val boxW = textWidth + padH * 2f
                val boxH = textHeight + padV * 2f
                val centerX = px.coerceIn(margin + boxW / 2f, (width - margin - boxW / 2f).coerceAtLeast(margin + boxW / 2f))
                val rawTop = (py - 22f * baseDensityScale - boxH)
                val boxTop = rawTop.coerceIn(topSafeMargin, (height - bottomSafeMargin - boxH).coerceAtLeast(topSafeMargin))
                val candidateRect = RectF(
                    centerX - boxW / 2f,
                    boxTop,
                    centerX + boxW / 2f,
                    boxTop + boxH
                )

                var overlaps = false
                for (existing in drawnRects) {
                    if (RectF.intersects(existing, candidateRect)) {
                        overlaps = true
                    }
                }
                if (!overlaps) {
                    drawnRects.add(candidateRect)
                    val corner = 12f * baseDensityScale
                    canvas.drawRoundRect(candidateRect, corner, corner, pillBgPaint)
                    canvas.drawRoundRect(candidateRect, corner, corner, pillBorderPaint)
                    val textBaseline = candidateRect.top + padV - fm.ascent
                    canvas.drawText(displayText, candidateRect.centerX(), textBaseline, labelTextPaint)
                }
            }
        }

        // Top watermark bar with timestamp and visible count
        val headerH = 66f * baseDensityScale
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(205, 8, 24, 42)
            style = Paint.Style.FILL
        }
        canvas.drawRect(0f, 0f, width, headerH, headerPaint)

        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
        val headerTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 28f * baseDensityScale
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val headerText = "بحّار للملاحة · ${labels.size} نقطة · $dateStr"
        val hfm = headerTitlePaint.fontMetrics
        val hBaseline = (headerH - (hfm.descent + hfm.ascent)) / 2f
        canvas.drawText(headerText, width / 2f, hBaseline, headerTitlePaint)

        return output
    }

    private fun gpxSymbolForCategory(category: WaypointCategory): String {
        return when (category) {
            WaypointCategory.FISHING_SPOT -> "Fishing Area"
            WaypointCategory.SHALLOW_SHOAL -> "Shallow Area"
            WaypointCategory.HAZARD_REEF -> "Danger Area"
            WaypointCategory.SIGNAL_COVERAGE -> "Flag, Blue"
            WaypointCategory.HOME_PORT -> "Marina"
        }
    }

    private fun inferCategoryFromGpx(
        typeText: String,
        symText: String,
        nameText: String,
        descText: String
    ): WaypointCategory {
        val exact = runCatching { WaypointCategory.valueOf(typeText.trim().uppercase(Locale.ROOT)) }.getOrNull()
        if (exact != null) return exact

        val combined = "$typeText $symText $nameText $descText".lowercase(Locale.ROOT)
        return when {
            combined.contains("shoal") || combined.contains("shallow") || combined.contains("sandbar") ||
                combined.contains("عارية") || combined.contains("عواري") || combined.contains("ضحل") ->
                WaypointCategory.SHALLOW_SHOAL
            combined.contains("danger") || combined.contains("hazard") || combined.contains("reef") ||
                combined.contains("خطر") || combined.contains("شعاب") || combined.contains("صخور") ->
                WaypointCategory.HAZARD_REEF
            combined.contains("marina") || combined.contains("port") || combined.contains("anchor") ||
                combined.contains("harbor") || combined.contains("ميناء") || combined.contains("انطلاق") ->
                WaypointCategory.HOME_PORT
            combined.contains("signal") || combined.contains("cell") || combined.contains("tower") ||
                combined.contains("اتصال") || combined.contains("تغطية") || combined.contains("شبكة") ->
                WaypointCategory.SIGNAL_COVERAGE
            else -> WaypointCategory.FISHING_SPOT
        }
    }

    private fun escapeXml(input: String): String {
        return input
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
    }
}
