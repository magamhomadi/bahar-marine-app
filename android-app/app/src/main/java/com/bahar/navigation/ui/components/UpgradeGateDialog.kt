package com.bahar.navigation.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bahar.navigation.BuildConfig
import com.bahar.navigation.license.ActivationCrypto

@Composable
fun UpgradeGateDialog(
    deviceId: String,
    lockedFeatureName: String,
    onActivateOfflineKey: (String) -> Pair<Boolean, String?>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var activationInput by remember { mutableStateOf("") }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    fun pasteFromClipboard() {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clip = clipboard?.primaryClip
        if (clip != null && clip.itemCount > 0) {
            val pastedRaw = clip.getItemAt(0)?.text?.toString().orEmpty()
            val cleaned = ActivationCrypto.cleanActivationKey(pastedRaw)
            if (cleaned.isNotBlank()) {
                activationInput = cleaned
                feedbackMessage = "تم لصق كود التفعيل وتنظيفه من الحافظة"
                isError = false
            } else {
                feedbackMessage = "الحافظة لا تحتوي على نص صالح"
                isError = true
            }
        } else {
            feedbackMessage = "الحافظة فارغة"
            isError = true
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "الترقية إلى باقة بحّار Pro",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "ميزة \"$lockedFeatureName\" متاحة في النسخة المفعّلة (Pro). انسخ معرّف جهازك وأرسله عبر واتساب لاستلام كود التفعيل الأوفلاين:",
                    style = MaterialTheme.typography.bodyMedium
                )

                Text(
                    text = deviceId,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(vertical = 4.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val clipboard =
                                context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("Device ID", deviceId))
                            feedbackMessage = "تم نسخ معرّف الجهاز إلى الحافظة"
                            isError = false
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("نسخ المعرّف", maxLines = 2)
                    }

                    Button(
                        onClick = {
                            val msg = Uri.encode(
                                "السلام عليكم، أرغب بتفعيل باقة Pro في تطبيق بحّار.\nمعرّف الجهاز (Device ID): $deviceId"
                            )
                            val waUri = Uri.parse("https://wa.me/${BuildConfig.SUPPORT_WHATSAPP_PHONE}?text=$msg")
                            context.startActivity(Intent(Intent.ACTION_VIEW, waUri))
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("طلب عبر واتساب", maxLines = 2)
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "كود التفعيل الأوفلاين:",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        TextButton(
                            onClick = { pasteFromClipboard() },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text("لصق من الحافظة", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    OutlinedTextField(
                        value = activationInput,
                        onValueChange = { input ->
                            activationInput = ActivationCrypto.cleanActivationKey(input)
                        },
                        label = { Text("BHR1-...") },
                        placeholder = { Text("الصق كود التفعيل هنا") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                feedbackMessage?.let { msg ->
                    Text(
                        text = msg,
                        color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanKey = ActivationCrypto.cleanActivationKey(activationInput)
                    if (cleanKey.isBlank()) {
                        isError = true
                        feedbackMessage = "يرجى إدخال أو لصق كود التفعيل"
                        return@Button
                    }
                    val (ok, err) = onActivateOfflineKey(cleanKey)
                    if (ok) {
                        isError = false
                        feedbackMessage = "تم التفعيل بنجاح! جميع المزايا مفتوحة الآن."
                        onDismiss()
                    } else {
                        isError = true
                        feedbackMessage = err ?: "تعذر التحقق من الكود"
                    }
                },
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                modifier = Modifier.defaultMinSize(minHeight = 46.dp)
            ) {
                Text("تفعيل أوفلاين", maxLines = 2)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إغلاق")
            }
        }
    )
}
