package com.bahar.navigation.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bahar.navigation.BuildConfig
import com.bahar.navigation.update.AppUpdateStage
import com.bahar.navigation.update.AppUpdateUiState
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun AppUpdateDialog(
    state: AppUpdateUiState,
    onStartUpdate: () -> Unit,
    onRetryInstall: () -> Unit,
    onDismiss: () -> Unit
) {
    if (!state.showDialog) return

    val candidate = state.candidate
    val isDownloading = state.stage == AppUpdateStage.DOWNLOADING
    val isChecking = state.stage == AppUpdateStage.CHECKING
    val isReadyToInstall =
        state.stage == AppUpdateStage.READY_TO_INSTALL ||
            state.stage == AppUpdateStage.PERMISSION_REQUIRED

    var showPreInstallHint by remember(candidate?.versionName, state.savedDisplayPath) {
        mutableStateOf(false)
    }

    AlertDialog(
        onDismissRequest = {
            if (!isDownloading) onDismiss()
        },
        icon = {
            Icon(
                imageVector = BaharIcons.SystemUpdate,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(30.dp)
            )
        },
        title = {
            Text(
                text = when (state.stage) {
                    AppUpdateStage.CHECKING -> "جاري التحقق من التحديثات..."
                    AppUpdateStage.DOWNLOADING -> "جاري تحميل التحديث..."
                    AppUpdateStage.READY_TO_INSTALL -> "التحديث جاهز للتثبيت"
                    AppUpdateStage.PERMISSION_REQUIRED -> "مطلوب إذن التثبيت"
                    AppUpdateStage.ERROR -> "تحديث تطبيق بحّار"
                    else -> "تحديث جديد متاح لتطبيق بحّار"
                },
                fontWeight = FontWeight.ExtraBold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isChecking) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(
                        text = "يتم فحص أحدث إصدار رسمي من المستودع ولوحة التحكم...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (candidate != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "الإصدار الجديد: v${candidate.versionName}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "الحالي: v${BuildConfig.VERSION_NAME}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (candidate.fileSizeMb > 0.0) {
                                Text(
                                    text = "الحجم: ${String.format(Locale.US, "%.1f", candidate.fileSizeMb)} ميجابايت · المصدر: ${candidate.sourceLabelAr}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Text(
                        text = candidate.releaseNotes,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                if (isReadyToInstall) {
                    val savedPath = state.savedDisplayPath?.takeIf { it.isNotBlank() }
                        ?: "Downloads/Bahar/Bahar_v${candidate?.versionName ?: "latest"}.apk"
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "التحديث محفوظ ومكتمل على الجهاز (لن يتم إعادة التحميل)",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = savedPath,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }
                }

                if (isReadyToInstall && showPreInstallHint) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = BaharIcons.PolicyShield,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "ملف التحديث محفوظ في مجلد التنزيلات (Downloads/Bahar). إذا تعذر فحص Google Play بسبب ضعف الإنترنت، اختر (المزيد من التفاصيل ← التثبيت على أي حال) أو أعد الضغط على تثبيت عند تحسن الشبكة دون الحاجة لإعادة التحميل.",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                if (isDownloading) {
                    val pct = (state.downloadProgress * 100f).roundToInt().coerceIn(0, 100)
                    LinearProgressIndicator(
                        progress = { state.downloadProgress },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (state.totalMb > 0.0) {
                                "${String.format(Locale.US, "%.1f", state.downloadedMb)} / ${String.format(Locale.US, "%.1f", state.totalMb)} MB"
                            } else {
                                "${String.format(Locale.US, "%.1f", state.downloadedMb)} MB"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = "$pct%",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                if (!state.errorMessage.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = state.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            when (state.stage) {
                AppUpdateStage.CHECKING, AppUpdateStage.DOWNLOADING -> Unit
                AppUpdateStage.READY_TO_INSTALL -> {
                    Button(
                        onClick = {
                            if (!showPreInstallHint) {
                                showPreInstallHint = true
                            } else {
                                onRetryInstall()
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                    ) {
                        Text(
                            text = if (showPreInstallHint) "متابعة للتثبيت الآن" else "تثبيت التحديث المحمّل الآن",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                AppUpdateStage.PERMISSION_REQUIRED -> {
                    Button(
                        onClick = onRetryInstall,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                    ) {
                        Text("تثبيت التحديث المحمّل الآن", fontWeight = FontWeight.Bold)
                    }
                }
                else -> {
                    if (candidate != null) {
                        Button(
                            onClick = onStartUpdate,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                        ) {
                            Icon(
                                imageVector = BaharIcons.FileDownload,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("تحديث الآن", fontWeight = FontWeight.ExtraBold)
                        }
                    } else {
                        Button(onClick = onDismiss) {
                            Text("حسناً")
                        }
                    }
                }
            }
        },
        dismissButton = {
            if (!isDownloading && !isChecking && candidate != null) {
                TextButton(onClick = onDismiss) {
                    Text("لاحقاً")
                }
            } else if (isChecking) {
                TextButton(onClick = onDismiss) {
                    Text("إخفاء")
                }
            }
        }
    )
}
