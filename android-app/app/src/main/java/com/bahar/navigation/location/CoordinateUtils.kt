package com.bahar.navigation.location

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import kotlin.math.abs

enum class CoordinateFormat(
    val labelAr: String,
    val shortLabelAr: String,
    val exampleText: String
) {
    MAGELLAN_DDM(
        labelAr = "صيغة ماجلان (الدرجات والدقائق العشرية)",
        shortLabelAr = "DD° MM.mmm'",
        exampleText = "15° 42.360' N"
    ),
    DECIMAL_DEGREES(
        labelAr = "الدرجات العشرية",
        shortLabelAr = "DD.ddddd°",
        exampleText = "15.70600°"
    ),
    DMS(
        labelAr = "الدرجات والدقائق والثواني",
        shortLabelAr = "DD° MM' SS\"",
        exampleText = "15° 42' 21.6\" N"
    )
}

data class DdmParts(
    val degrees: Int,
    val minutes: Double,
    val isPositive: Boolean
)

data class DmsParts(
    val degrees: Int,
    val minutes: Int,
    val seconds: Double,
    val isPositive: Boolean
)

object CoordinateUtils {
    private const val PREFS_NAME = "bahar_coordinate_prefs"
    private const val KEY_DISPLAY_FORMAT = "coordinate_display_format"

    private var appPrefsContext: Context? = null
    private val _displayFormat = MutableStateFlow(CoordinateFormat.DECIMAL_DEGREES)
    val displayFormat: StateFlow<CoordinateFormat> = _displayFormat.asStateFlow()

    fun init(context: Context) {
        val appCtx = context.applicationContext
        appPrefsContext = appCtx
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedName = prefs.getString(KEY_DISPLAY_FORMAT, CoordinateFormat.DECIMAL_DEGREES.name)
        val parsed = runCatching { CoordinateFormat.valueOf(savedName ?: "") }
            .getOrDefault(CoordinateFormat.DECIMAL_DEGREES)
        _displayFormat.value = if (parsed == CoordinateFormat.DMS) {
            CoordinateFormat.MAGELLAN_DDM
        } else {
            parsed
        }
    }

    fun setDisplayFormat(context: Context, format: CoordinateFormat) {
        val normalized = if (format == CoordinateFormat.DMS) {
            CoordinateFormat.MAGELLAN_DDM
        } else {
            format
        }
        val appCtx = context.applicationContext
        appPrefsContext = appCtx
        appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_DISPLAY_FORMAT, normalized.name)
            .apply()
        _displayFormat.value = normalized
    }

    fun normalizeDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
                in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
                '٫', ',' -> sb.append('.')
                '−', '–', '—' -> sb.append('-')
                else -> sb.append(ch)
            }
        }
        return sb.toString().trim()
    }

    fun toDdm(value: Double): DdmParts {
        val isPositive = value >= 0.0
        val absVal = abs(value)
        var deg = absVal.toInt()
        var min = (absVal - deg) * 60.0
        if (min >= 59.9995) {
            min = 0.0
            deg += 1
        }
        return DdmParts(degrees = deg, minutes = min, isPositive = isPositive)
    }

    fun toDms(value: Double): DmsParts {
        val isPositive = value >= 0.0
        val absVal = abs(value)
        var deg = absVal.toInt()
        val totalMinutes = (absVal - deg) * 60.0
        var min = totalMinutes.toInt()
        var sec = (totalMinutes - min) * 60.0
        if (sec >= 59.95) {
            sec = 0.0
            min += 1
        }
        if (min >= 60) {
            min = 0
            deg += 1
        }
        return DmsParts(degrees = deg, minutes = min, seconds = sec, isPositive = isPositive)
    }

    fun fromDdm(
        degrees: Int,
        minutes: Double,
        isPositive: Boolean,
        isLatitude: Boolean
    ): Double? {
        val maxDeg = if (isLatitude) 90 else 180
        if (degrees !in 0..maxDeg) return null
        if (minutes.isNaN() || minutes < 0.0 || minutes >= 60.0) return null
        if (degrees == maxDeg && minutes > 0.0) return null
        val decimal = degrees + (minutes / 60.0)
        return if (isPositive) decimal else -decimal
    }

    fun fromDms(
        degrees: Int,
        minutes: Int,
        seconds: Double,
        isPositive: Boolean,
        isLatitude: Boolean
    ): Double? {
        val maxDeg = if (isLatitude) 90 else 180
        if (degrees !in 0..maxDeg) return null
        if (minutes !in 0..59) return null
        if (seconds.isNaN() || seconds < 0.0 || seconds >= 60.0) return null
        if (degrees == maxDeg && (minutes > 0 || seconds > 0.0)) return null
        val decimal = degrees + (minutes / 60.0) + (seconds / 3600.0)
        return if (isPositive) decimal else -decimal
    }

    fun parseDecimal(raw: String, isLatitude: Boolean): Double? {
        val cleaned = normalizeDigits(raw)
            .replace("°", "")
            .trim()
        if (cleaned.isEmpty()) return null

        val upper = cleaned.uppercase(Locale.US)
        val hasSouthOrWest = upper.contains('S') || upper.contains('W') ||
            cleaned.contains("جنوب") || cleaned.contains("غرب")
        val hasNorthOrEast = upper.contains('N') || upper.contains('E') ||
            cleaned.contains("شمال") || cleaned.contains("شرق")

        val numericPart = upper
            .replace(Regex("[^0-9.\\-+]"), "")
            .toDoubleOrNull() ?: return null

        val signed = when {
            hasSouthOrWest -> -abs(numericPart)
            hasNorthOrEast -> abs(numericPart)
            else -> numericPart
        }

        val maxAbs = if (isLatitude) 90.0 else 180.0
        return if (signed in -maxAbs..maxAbs) signed else null
    }

    fun parseSmartCoordinate(raw: String, isLatitude: Boolean): Double? {
        val normalized = normalizeDigits(raw)
        if (normalized.isEmpty()) return null

        val upper = normalized.uppercase(Locale.US)
        val hasNegativeMarker = upper.contains('S') || upper.contains('W') ||
            normalized.contains("جنوب") || normalized.contains("غرب") ||
            normalized.startsWith("-")
        val isPositive = !hasNegativeMarker

        val numberMatches = Regex("""\d+(?:\.\d+)?""")
            .findAll(normalized)
            .mapNotNull { it.value.toDoubleOrNull() }
            .toList()

        return when (numberMatches.size) {
            1 -> parseDecimal(normalized, isLatitude)
            2 -> {
                val deg = numberMatches[0].toInt()
                val min = numberMatches[1]
                if (numberMatches[0] != deg.toDouble()) return null
                fromDdm(deg, min, isPositive, isLatitude)
            }
            3 -> {
                val deg = numberMatches[0].toInt()
                val min = numberMatches[1].toInt()
                val sec = numberMatches[2]
                if (numberMatches[0] != deg.toDouble() || numberMatches[1] != min.toDouble()) return null
                fromDms(deg, min, sec, isPositive, isLatitude)
            }
            else -> null
        }
    }

    fun parseCoordinatePairFromText(raw: String): Pair<Double, Double>? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null

        // Split on semicolon, newline, slash, or comma separating two coordinates
        val parts = if (trimmed.contains('\n')) {
            trimmed.lines().map { it.trim() }.filter { it.isNotEmpty() }
        } else if (trimmed.contains(';')) {
            trimmed.split(';').map { it.trim() }.filter { it.isNotEmpty() }
        } else if (trimmed.contains('/')) {
            trimmed.split('/').map { it.trim() }.filter { it.isNotEmpty() }
        } else {
            // Try splitting by comma if there are exactly 2 comma-separated parts and each parses
            val commaSplit = trimmed.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            if (commaSplit.size == 2) {
                commaSplit
            } else {
                // Try splitting right after N/S/E/W hemisphere designator
                val hemiSplit = Regex("""^(.+?[NSnsشمالجنوب]+)\s+(.+)$""").find(trimmed)
                if (hemiSplit != null) {
                    listOf(hemiSplit.groupValues[1].trim(), hemiSplit.groupValues[2].trim())
                } else {
                    trimmed.split(Regex("""\s+""")).filter { it.isNotEmpty() }
                }
            }
        }

        if (parts.size != 2) return null
        val lat = parseSmartCoordinate(parts[0], isLatitude = true) ?: return null
        val lon = parseSmartCoordinate(parts[1], isLatitude = false) ?: return null
        return lat to lon
    }

    fun formatCoordinate(
        value: Double,
        isLatitude: Boolean,
        format: CoordinateFormat
    ): String {
        return when (format) {
            CoordinateFormat.DECIMAL_DEGREES -> {
                String.format(Locale.US, "%.5f°", value)
            }
            CoordinateFormat.MAGELLAN_DDM -> {
                val ddm = toDdm(value)
                val hemi = if (isLatitude) {
                    if (ddm.isPositive) "N" else "S"
                } else {
                    if (ddm.isPositive) "E" else "W"
                }
                String.format(Locale.US, "%02d° %06.3f' %s", ddm.degrees, ddm.minutes, hemi)
            }
            CoordinateFormat.DMS -> {
                val dms = toDms(value)
                val hemi = if (isLatitude) {
                    if (dms.isPositive) "N" else "S"
                } else {
                    if (dms.isPositive) "E" else "W"
                }
                String.format(
                    Locale.US,
                    "%02d° %02d' %04.1f\" %s",
                    dms.degrees,
                    dms.minutes,
                    dms.seconds,
                    hemi
                )
            }
        }
    }

    fun formatPair(
        latitude: Double,
        longitude: Double,
        format: CoordinateFormat
    ): String {
        val latStr = formatCoordinate(latitude, isLatitude = true, format = format)
        val lonStr = formatCoordinate(longitude, isLatitude = false, format = format)
        return "$latStr · $lonStr"
    }
}
