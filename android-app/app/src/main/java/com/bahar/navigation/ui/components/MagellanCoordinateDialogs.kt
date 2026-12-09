package com.bahar.navigation.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.bahar.navigation.data.local.WaypointCategory
import com.bahar.navigation.data.local.WaypointEntity
import com.bahar.navigation.location.CoordinateFormat
import com.bahar.navigation.location.CoordinateUtils
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ManualCoordinateInputDialog(
    defaultLatitude: Double,
    defaultLongitude: Double,
    suggestedIndex: Int,
    initialFormat: CoordinateFormat,
    onNavigateImmediately: (WaypointEntity) -> Unit,
    onSaveNewWaypoint: (WaypointEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val clipboardManager = LocalClipboardManager.current

    var selectedFormat by remember { mutableStateOf(initialFormat) }
    var selectedCategory by remember { mutableStateOf(WaypointCategory.FISHING_SPOT) }
    var pointName by remember { mutableStateOf("نقطة ماجلان #$suggestedIndex") }
    var nameEditedByUser by remember { mutableStateOf(false) }

    // Decimal Degrees fields
    var decLat by remember {
        mutableStateOf(String.format(Locale.US, "%.5f", defaultLatitude))
    }
    var decLon by remember {
        mutableStateOf(String.format(Locale.US, "%.5f", defaultLongitude))
    }

    // Magellan DDM fields
    val initDdmLat = remember(defaultLatitude) { CoordinateUtils.toDdm(defaultLatitude) }
    val initDdmLon = remember(defaultLongitude) { CoordinateUtils.toDdm(defaultLongitude) }
    var ddmLatDeg by remember { mutableStateOf(initDdmLat.degrees.toString()) }
    var ddmLatMin by remember { mutableStateOf(String.format(Locale.US, "%.3f", initDdmLat.minutes)) }
    var ddmLatNorth by remember { mutableStateOf(initDdmLat.isPositive) }
    var ddmLonDeg by remember { mutableStateOf(initDdmLon.degrees.toString()) }
    var ddmLonMin by remember { mutableStateOf(String.format(Locale.US, "%.3f", initDdmLon.minutes)) }
    var ddmLonEast by remember { mutableStateOf(initDdmLon.isPositive) }

    // DMS fields
    val initDmsLat = remember(defaultLatitude) { CoordinateUtils.toDms(defaultLatitude) }
    val initDmsLon = remember(defaultLongitude) { CoordinateUtils.toDms(defaultLongitude) }
    var dmsLatDeg by remember { mutableStateOf(initDmsLat.degrees.toString()) }
    var dmsLatMin by remember { mutableStateOf(initDmsLat.minutes.toString()) }
    var dmsLatSec by remember { mutableStateOf(String.format(Locale.US, "%.1f", initDmsLat.seconds)) }
    var dmsLatNorth by remember { mutableStateOf(initDmsLat.isPositive) }
    var dmsLonDeg by remember { mutableStateOf(initDmsLon.degrees.toString()) }
    var dmsLonMin by remember { mutableStateOf(initDmsLon.minutes.toString()) }
    var dmsLonSec by remember { mutableStateOf(String.format(Locale.US, "%.1f", initDmsLon.seconds)) }
    var dmsLonEast by remember { mutableStateOf(initDmsLon.isPositive) }

    var errorMessage by remember { mutableStateOf<String?>(null) }

    fun populateAllFormats(lat: Double, lon: Double) {
        decLat = String.format(Locale.US, "%.5f", lat)
        decLon = String.format(Locale.US, "%.5f", lon)

        val ddmLat = CoordinateUtils.toDdm(lat)
        ddmLatDeg = ddmLat.degrees.toString()
        ddmLatMin = String.format(Locale.US, "%.3f", ddmLat.minutes)
        ddmLatNorth = ddmLat.isPositive

        val ddmLon = CoordinateUtils.toDdm(lon)
        ddmLonDeg = ddmLon.degrees.toString()
        ddmLonMin = String.format(Locale.US, "%.3f", ddmLon.minutes)
        ddmLonEast = ddmLon.isPositive

        val dmsLat = CoordinateUtils.toDms(lat)
        dmsLatDeg = dmsLat.degrees.toString()
        dmsLatMin = dmsLat.minutes.toString()
        dmsLatSec = String.format(Locale.US, "%.1f", dmsLat.seconds)
        dmsLatNorth = dmsLat.isPositive

        val dmsLon = CoordinateUtils.toDms(lon)
        dmsLonDeg = dmsLon.degrees.toString()
        dmsLonMin = dmsLon.minutes.toString()
        dmsLonSec = String.format(Locale.US, "%.1f", dmsLon.seconds)
        dmsLonEast = dmsLon.isPositive
    }

    fun resolveCurrentCoordinates(): Pair<Double, Double>? {
        return when (selectedFormat) {
            CoordinateFormat.DECIMAL_DEGREES -> {
                val lat = CoordinateUtils.parseDecimal(decLat, isLatitude = true) ?: return null
                val lon = CoordinateUtils.parseDecimal(decLon, isLatitude = false) ?: return null
                lat to lon
            }
            CoordinateFormat.MAGELLAN_DDM -> {
                val latD = CoordinateUtils.normalizeDigits(ddmLatDeg).toIntOrNull() ?: return null
                val latM = CoordinateUtils.normalizeDigits(ddmLatMin).toDoubleOrNull() ?: return null
                val lonD = CoordinateUtils.normalizeDigits(ddmLonDeg).toIntOrNull() ?: return null
                val lonM = CoordinateUtils.normalizeDigits(ddmLonMin).toDoubleOrNull() ?: return null
                val lat = CoordinateUtils.fromDdm(latD, latM, ddmLatNorth, isLatitude = true) ?: return null
                val lon = CoordinateUtils.fromDdm(lonD, lonM, ddmLonEast, isLatitude = false) ?: return null
                lat to lon
            }
            CoordinateFormat.DMS -> {
                val latD = CoordinateUtils.normalizeDigits(dmsLatDeg).toIntOrNull() ?: return null
                val latM = CoordinateUtils.normalizeDigits(dmsLatMin).toIntOrNull() ?: return null
                val latS = CoordinateUtils.normalizeDigits(dmsLatSec).toDoubleOrNull() ?: return null
                val lonD = CoordinateUtils.normalizeDigits(dmsLonDeg).toIntOrNull() ?: return null
                val lonM = CoordinateUtils.normalizeDigits(dmsLonMin).toIntOrNull() ?: return null
                val lonS = CoordinateUtils.normalizeDigits(dmsLonSec).toDoubleOrNull() ?: return null
                val lat = CoordinateUtils.fromDms(latD, latM, latS, dmsLatNorth, isLatitude = true) ?: return null
                val lon = CoordinateUtils.fromDms(lonD, lonM, lonS, dmsLonEast, isLatitude = false) ?: return null
                lat to lon
            }
        }
    }

    fun buildValidatedWaypoint(): WaypointEntity? {
        val resolved = resolveCurrentCoordinates()
        if (resolved == null) {
            errorMessage = when (selectedFormat) {
                CoordinateFormat.MAGELLAN_DDM ->
                    "تحقق من صيغة ماجلان: الدرجات (0-90 عرض / 0-180 طول) والدقائق (0.000 إلى 59.999)"
                CoordinateFormat.DECIMAL_DEGREES ->
                    "تحقق من الدرجات العشرية: خط العرض (-90..90) وخط الطول (-180..180)"
                CoordinateFormat.DMS ->
                    "تحقق من الدرجات والدقائق (0-59) والثواني (0.0 إلى 59.9)"
            }
            return null
        }
        val (lat, lon) = resolved
        val finalName = pointName.trim().ifBlank { "نقطة يدوية #$suggestedIndex" }
        return WaypointEntity(
            name = finalName,
            latitude = lat,
            longitude = lon,
            category = selectedCategory,
            notes = "أُدخلت يدوياً (${selectedFormat.shortLabelAr})"
        )
    }

    val livePreviewPair = resolveCurrentCoordinates()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "إدخال إحداثيات يدوياً (ماجلان)",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "اختر صيغة الإحداثيات:",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(
                        onClick = {
                            val clipText = clipboardManager.getText()?.text.orEmpty()
                            val parsed = CoordinateUtils.parseCoordinatePairFromText(clipText)
                            if (parsed != null) {
                                populateAllFormats(parsed.first, parsed.second)
                                errorMessage = null
                            } else {
                                errorMessage = "لم يُعثر على إحداثيات صالحة في الحافظة (مثال: 15° 42.360' N, 42° 57.240' E)"
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 32.dp)
                    ) {
                        Text("لصق من الحافظة", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (format in CoordinateFormat.entries) {
                        FilterChip(
                            selected = selectedFormat == format,
                            onClick = {
                                resolveCurrentCoordinates()?.let { (lat, lon) ->
                                    populateAllFormats(lat, lon)
                                }
                                selectedFormat = format
                                errorMessage = null
                            },
                            label = {
                                Text(
                                    text = format.shortLabelAr,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        )
                    }
                }

                Text(
                    text = "${selectedFormat.labelAr} · مثال: ${selectedFormat.exampleText}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    when (selectedFormat) {
                        CoordinateFormat.MAGELLAN_DDM -> {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "خط العرض (Latitude)",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = ddmLatDeg,
                                        onValueChange = { ddmLatDeg = it; errorMessage = null },
                                        label = { Text("DD°") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        modifier = Modifier.weight(0.9f)
                                    )
                                    OutlinedTextField(
                                        value = ddmLatMin,
                                        onValueChange = { ddmLatMin = it; errorMessage = null },
                                        label = { Text("MM.mmm'") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.weight(1.3f)
                                    )
                                    OutlinedButton(
                                        onClick = { ddmLatNorth = !ddmLatNorth },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                                        modifier = Modifier.defaultMinSize(minWidth = 52.dp, minHeight = 52.dp)
                                    ) {
                                        Text(
                                            text = if (ddmLatNorth) "N" else "S",
                                            fontWeight = FontWeight.ExtraBold,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }

                                Text(
                                    text = "خط الطول (Longitude)",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = ddmLonDeg,
                                        onValueChange = { ddmLonDeg = it; errorMessage = null },
                                        label = { Text("DDD°") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        modifier = Modifier.weight(0.9f)
                                    )
                                    OutlinedTextField(
                                        value = ddmLonMin,
                                        onValueChange = { ddmLonMin = it; errorMessage = null },
                                        label = { Text("MM.mmm'") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.weight(1.3f)
                                    )
                                    OutlinedButton(
                                        onClick = { ddmLonEast = !ddmLonEast },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                                        modifier = Modifier.defaultMinSize(minWidth = 52.dp, minHeight = 52.dp)
                                    ) {
                                        Text(
                                            text = if (ddmLonEast) "E" else "W",
                                            fontWeight = FontWeight.ExtraBold,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }
                            }
                        }

                        CoordinateFormat.DECIMAL_DEGREES -> {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = decLat,
                                    onValueChange = { decLat = it; errorMessage = null },
                                    label = { Text("خط العرض (Lat) مثال: 15.70600") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = decLon,
                                    onValueChange = { decLon = it; errorMessage = null },
                                    label = { Text("خط الطول (Lon) مثال: 42.95400") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        CoordinateFormat.DMS -> {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "خط العرض (Latitude)",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = dmsLatDeg,
                                        onValueChange = { dmsLatDeg = it; errorMessage = null },
                                        label = { Text("DD°") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        modifier = Modifier.weight(0.9f)
                                    )
                                    OutlinedTextField(
                                        value = dmsLatMin,
                                        onValueChange = { dmsLatMin = it; errorMessage = null },
                                        label = { Text("MM'") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        modifier = Modifier.weight(0.9f)
                                    )
                                    OutlinedTextField(
                                        value = dmsLatSec,
                                        onValueChange = { dmsLatSec = it; errorMessage = null },
                                        label = { Text("SS\"") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.weight(1.1f)
                                    )
                                    OutlinedButton(
                                        onClick = { dmsLatNorth = !dmsLatNorth },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 12.dp),
                                        modifier = Modifier.defaultMinSize(minWidth = 44.dp, minHeight = 52.dp)
                                    ) {
                                        Text(
                                            text = if (dmsLatNorth) "N" else "S",
                                            fontWeight = FontWeight.ExtraBold,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }

                                Text(
                                    text = "خط الطول (Longitude)",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = dmsLonDeg,
                                        onValueChange = { dmsLonDeg = it; errorMessage = null },
                                        label = { Text("DDD°") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        modifier = Modifier.weight(0.9f)
                                    )
                                    OutlinedTextField(
                                        value = dmsLonMin,
                                        onValueChange = { dmsLonMin = it; errorMessage = null },
                                        label = { Text("MM'") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        modifier = Modifier.weight(0.9f)
                                    )
                                    OutlinedTextField(
                                        value = dmsLonSec,
                                        onValueChange = { dmsLonSec = it; errorMessage = null },
                                        label = { Text("SS\"") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.weight(1.1f)
                                    )
                                    OutlinedButton(
                                        onClick = { dmsLonEast = !dmsLonEast },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 12.dp),
                                        modifier = Modifier.defaultMinSize(minWidth = 44.dp, minHeight = 52.dp)
                                    ) {
                                        Text(
                                            text = if (dmsLonEast) "E" else "W",
                                            fontWeight = FontWeight.ExtraBold,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (livePreviewPair != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = CoordinateUtils.formatPair(
                                        livePreviewPair.first,
                                        livePreviewPair.second,
                                        CoordinateFormat.MAGELLAN_DDM
                                    ),
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = CoordinateUtils.formatPair(
                                        livePreviewPair.first,
                                        livePreviewPair.second,
                                        CoordinateFormat.DECIMAL_DEGREES
                                    ),
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                HorizontalDivider()

                OutlinedTextField(
                    value = pointName,
                    onValueChange = {
                        pointName = it
                        nameEditedByUser = true
                    },
                    label = { Text("اسم النقطة (عند الحفظ أو التوجيه)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (cat in WaypointCategory.entries) {
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = {
                                selectedCategory = cat
                                if (!nameEditedByUser) {
                                    pointName = if (cat == WaypointCategory.HOME_PORT) {
                                        "الميناء / نقطة الانطلاق"
                                    } else {
                                        "${cat.labelAr} #$suggestedIndex"
                                    }
                                }
                            },
                            label = { Text(cat.labelAr, style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                }

                errorMessage?.let { err ->
                    Text(
                        text = err,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val wp = buildValidatedWaypoint() ?: return@Button
                            onNavigateImmediately(wp)
                        },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Icon(
                            imageVector = BaharIcons.CompassExplore,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "توجيه بالبوصلة فوراً",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }

                    Button(
                        onClick = {
                            val wp = buildValidatedWaypoint() ?: return@Button
                            onSaveNewWaypoint(wp)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Icon(
                            imageVector = BaharIcons.AddLocation,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "حفظ كنقطة جديدة",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إغلاق")
            }
        }
    )
}

@Composable
fun CoordinateFormatSettingsDialog(
    currentFormat: CoordinateFormat,
    onSelectFormat: (CoordinateFormat) -> Unit,
    onDismiss: () -> Unit
) {
    val options = listOf(
        CoordinateFormat.MAGELLAN_DDM,
        CoordinateFormat.DECIMAL_DEGREES
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "صيغة عرض الإحداثيات في التطبيق",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "اختر الصيغة المفضلة لعرض مواقع النقاط في قوائم بحّار وشاشة البوصلة والخريطة:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                for (option in options) {
                    Surface(
                        color = if (currentFormat == option) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectFormat(option)
                                onDismiss()
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            RadioButton(
                                selected = currentFormat == option,
                                onClick = {
                                    onSelectFormat(option)
                                    onDismiss()
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = option.labelAr,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "مثال: ${option.exampleText}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Start
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("إغلاق")
            }
        }
    )
}
