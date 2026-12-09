package com.bahar.navigation.ui.components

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.bahar.navigation.data.local.WaypointCategory
import com.bahar.navigation.data.local.WaypointEntity
import com.bahar.navigation.license.SubscriptionManager
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WaypointEditorDialog(
    initialWaypoint: WaypointEntity?,
    defaultLatitude: Double,
    defaultLongitude: Double,
    suggestedIndex: Int,
    onSave: (
        name: String,
        category: WaypointCategory,
        latitude: Double,
        longitude: Double,
        notes: String
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val isEditing = initialWaypoint != null && initialWaypoint.id > 0L
    var selectedCategory by remember(initialWaypoint?.id, initialWaypoint?.category) {
        mutableStateOf(initialWaypoint?.category ?: WaypointCategory.FISHING_SPOT)
    }
    var nameInput by remember(initialWaypoint?.id, initialWaypoint?.name) {
        mutableStateOf(
            initialWaypoint?.name ?: "${WaypointCategory.FISHING_SPOT.labelAr} #$suggestedIndex"
        )
    }
    var nameEditedByUser by remember(initialWaypoint?.id, initialWaypoint?.name) {
        mutableStateOf(initialWaypoint != null)
    }
    var notesInput by remember(initialWaypoint?.id, initialWaypoint?.notes) {
        mutableStateOf(initialWaypoint?.notes ?: "")
    }
    var latInput by remember(initialWaypoint?.id, defaultLatitude) {
        mutableStateOf(
            String.format(
                Locale.US,
                "%.6f",
                initialWaypoint?.latitude ?: defaultLatitude
            )
        )
    }
    var lonInput by remember(initialWaypoint?.id, defaultLongitude) {
        mutableStateOf(
            String.format(
                Locale.US,
                "%.6f",
                initialWaypoint?.longitude ?: defaultLongitude
            )
        )
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isEditing) "تعديل الاسم والنوع" else "إضافة وتسمية نقطة بحرية",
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
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = {
                        nameInput = it
                        nameEditedByUser = true
                        validationError = null
                    },
                    label = { Text("اسم النقطة") },
                    placeholder = { Text("مثال: شعاب أبو علي، مرسى القارب...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "نوع النقطة:",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    WaypointCategory.entries.forEach { category ->
                        FilterChip(
                            selected = selectedCategory == category,
                            onClick = {
                                selectedCategory = category
                                if (!isEditing && !nameEditedByUser) {
                                    nameInput = if (category == WaypointCategory.HOME_PORT) {
                                        "الميناء / نقطة الانطلاق"
                                    } else {
                                        "${category.labelAr} #$suggestedIndex"
                                    }
                                }
                            },
                            label = {
                                Text(
                                    text = category.labelAr,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        )
                    }
                }

                OutlinedTextField(
                    value = notesInput,
                    onValueChange = { notesInput = it },
                    label = { Text("ملاحظات (اختياري)") },
                    placeholder = { Text("مثال: عمق 14 متر، أفضل وقت الفجر...") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = latInput,
                        onValueChange = {
                            latInput = it
                            validationError = null
                        },
                        label = { Text("خط العرض (Lat)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = lonInput,
                        onValueChange = {
                            lonInput = it
                            validationError = null
                        },
                        label = { Text("خط الطول (Lon)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                validationError?.let { err ->
                    Text(
                        text = err,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmedName = nameInput.trim()
                    val parsedLat = latInput.trim().replace(',', '.').toDoubleOrNull()
                    val parsedLon = lonInput.trim().replace(',', '.').toDoubleOrNull()
                    when {
                        trimmedName.isEmpty() -> {
                            validationError = "يرجى كتابة اسم النقطة"
                        }
                        parsedLat == null || parsedLat !in -90.0..90.0 -> {
                            validationError = "خط العرض غير صحيح (يجب أن يكون بين -90 و 90)"
                        }
                        parsedLon == null || parsedLon !in -180.0..180.0 -> {
                            validationError = "خط الطول غير صحيح (يجب أن يكون بين -180 و 180)"
                        }
                        else -> {
                            onSave(
                                trimmedName,
                                selectedCategory,
                                parsedLat,
                                parsedLon,
                                notesInput.trim()
                            )
                        }
                    }
                },
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                modifier = Modifier.defaultMinSize(minHeight = 46.dp)
            ) {
                Text(
                    text = if (isEditing) "حفظ التعديلات ✓" else "حفظ النقطة ✓",
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        }
    )
}

@Composable
fun WaypointDeleteConfirmDialog(
    waypoint: WaypointEntity,
    onConfirmDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "حذف النقطة المحفوظة",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = "هل تريد حذف النقطة \"${waypoint.name}\" (${waypoint.category.labelAr})؟\nلن تتمكن من استعادتها إلا بإضافتها أو استيرادها مجدداً.",
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirmDelete,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                modifier = Modifier.defaultMinSize(minHeight = 46.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = null
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("حذف النقطة", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        }
    )
}

@Composable
fun ShareAndExportDialog(
    waypointsCount: Int,
    trackPointsCount: Int,
    isProActive: Boolean,
    onShareGpxWhatsApp: (includeTracks: Boolean) -> Unit,
    onShareGpxGeneral: (includeTracks: Boolean) -> Unit,
    onSaveGpxToDownloads: (includeTracks: Boolean) -> Unit,
    onImportGpxFile: () -> Unit,
    onShareMapSnapshotWhatsApp: () -> Unit,
    onShareMapSnapshotGeneral: () -> Unit,
    onSaveMapSnapshotToGallery: () -> Unit,
    onDismiss: () -> Unit
) {
    val hasTrackPoints = trackPointsCount >= 2
    var includeTracks by remember(trackPointsCount) { mutableStateOf(hasTrackPoints) }
    val canExportGpx = waypointsCount > 0 || (includeTracks && hasTrackPoints)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "مشاركة وتصدير النقاط والخريطة",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Section 1: GPX Standard Format
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "1) ملف النقاط القياسي (GPX)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "صيغة .gpx القياسية المتوافقة مع أجهزة جارمن (Garmin) وماجلان (Magellan) وتطبيقات الخرائط.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "النقاط الجاهزة للتصدير: $waypointsCount" +
                                if (hasTrackPoints) " · نقاط المسار: $trackPointsCount" else "",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )

                        if (hasTrackPoints) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Checkbox(
                                    checked = includeTracks,
                                    onCheckedChange = { includeTracks = it }
                                )
                                Text(
                                    text = "تضمين المسار البحري المسجل في ملف GPX",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                enabled = canExportGpx,
                                onClick = {
                                    onDismiss()
                                    onShareGpxWhatsApp(includeTracks)
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 46.dp)
                            ) {
                                Text(
                                    text = "إرسال واتساب (.gpx)",
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2
                                )
                            }

                            OutlinedButton(
                                enabled = canExportGpx,
                                onClick = {
                                    onDismiss()
                                    onShareGpxGeneral(includeTracks)
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 46.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Share,
                                    contentDescription = null
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "مشاركة GPX",
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2
                                )
                            }
                        }

                        OutlinedButton(
                            enabled = canExportGpx,
                            onClick = {
                                onDismiss()
                                onSaveGpxToDownloads(includeTracks)
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 46.dp)
                        ) {
                            Icon(
                                imageVector = BaharIcons.FileDownload,
                                contentDescription = null
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "حفظ ملف .gpx في التنزيلات (Downloads)",
                                fontWeight = FontWeight.Bold,
                                maxLines = 2
                            )
                        }

                        HorizontalDivider()

                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onImportGpxFile()
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 46.dp)
                        ) {
                            Icon(
                                imageVector = BaharIcons.FileUpload,
                                contentDescription = null
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "استيراد ملف .gpx إلى نقاطي",
                                fontWeight = FontWeight.Bold,
                                maxLines = 2
                            )
                        }

                        if (!isProActive) {
                            Text(
                                text = "ملاحظة: في الخطة المجانية يتم الاستيراد ضمن حد الـ ${SubscriptionManager.MAX_FREE_WAYPOINTS} نقاط المحفوظة.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Section 2: Map Snapshot (PNG)
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "2) صورة الخريطة مع النقاط (PNG)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "التقاط صورة واضحة للخريطة الحالية مع أسماء النقاط الظاهرة عليها لمشاركتها أو حفظها.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    onDismiss()
                                    onShareMapSnapshotWhatsApp()
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 46.dp)
                            ) {
                                Icon(
                                    imageVector = BaharIcons.MapSnapshot,
                                    contentDescription = null
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "إرسال صورة واتساب",
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    onDismiss()
                                    onShareMapSnapshotGeneral()
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 46.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Share,
                                    contentDescription = null
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "مشاركة الصورة",
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onSaveMapSnapshotToGallery()
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 46.dp)
                        ) {
                            Icon(
                                imageVector = BaharIcons.FileDownload,
                                contentDescription = null
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "حفظ صورة الخريطة (PNG) في المعرض",
                                fontWeight = FontWeight.Bold,
                                maxLines = 2
                            )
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
