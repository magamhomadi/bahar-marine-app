package com.bahar.navigation.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.bahar.navigation.BuildConfig
import com.bahar.navigation.license.ActivationCrypto
import com.bahar.navigation.license.SubscriptionState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun describeLockedFeatureAr(featureName: String): String {
    return when {
        featureName.contains("نقاط") || featureName.contains("GPX") ->
            "تتيح الخطة المجانية حفظ 5 نقاط صيد فقط. بالترقية إلى باقة بحّار Pro تحفظ عدداً غير محدود من المواقع والشعاب والعواري مع الاستيراد الكامل."
        featureName.contains("الساحل") || featureName.contains("خرائط") ->
            "حمّل خرائط الساحل والأقمار الصناعية وعلامات البحر لنطاق 30 كم على هاتفك لتعمل الخريطة بالكامل في عرض البحر بدون إنترنت."
        featureName.contains("الطقس") ->
            "استعرض توقعات الطقس البحري والرياح وارتفاع الموج والضغط الجوي لـ 5 أيام قادمة محفوظة أوفلاين قبل الإبحار."
        featureName.contains("القوارب") || featureName.contains("اللاسلكي") || featureName.contains("الدردشة") ->
            "تواصل مع القوارب القريبة عبر البلوتوث و Wi-Fi Direct للدردشة النصية والرسائل اللاسلكية الصوتية ومشاركة الإحداثيات ونداء SOS بدون شبكة."
        featureName.contains("صوت") ->
            "سجّل ملاحظات صوتية مباشرة على مواقع الصيد لتتذكر تفاصيل العمق والمرسى والطُعم بضغطة واحدة."
        else ->
            "افتح جميع مزايا باقة بحّار Pro الاحترافية: نقاط غير محدودة، خرائط الساحل 30 كم أوفلاين، الطقس 5 أيام، والدردشة واللاسلكي بين القوارب."
    }
}

private fun formatWhatsAppTarget(): String {
    val raw = BuildConfig.SUPPORT_WHATSAPP_PHONE.trim()
    val cleaned = if (raw.contains('X', ignoreCase = true)) {
        raw.replace(Regex("[^0-9Xx]"), "")
    } else {
        raw.replace(Regex("[^0-9]"), "")
    }
    return if (cleaned.length >= 7) cleaned else "9677XXXXXXXX"
}

@Composable
fun UpgradeGateDialog(
    subscriptionState: SubscriptionState,
    lockedFeatureName: String,
    startInActivationStep: Boolean = false,
    onActivateOfflineKey: (String) -> Pair<Boolean, String?>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val deviceId = subscriptionState.deviceId
    val isProActive = subscriptionState.isCurrentlyActive()
    val isClockTampered = subscriptionState.isClockTampered

    var showActivationStep by remember(startInActivationStep, isProActive, isClockTampered) {
        mutableStateOf(startInActivationStep || isProActive || isClockTampered)
    }
    var activationInput by remember { mutableStateOf("") }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var copiedJustNow by remember { mutableStateOf(false) }

    fun copyDeviceId() {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("Device ID", deviceId))
        copiedJustNow = true
        feedbackMessage = "تم نسخ رقم الجهاز ($deviceId) إلى الحافظة ✓"
        isError = false
    }

    fun openWhatsAppWithDeviceId() {
        val waTarget = formatWhatsAppTarget()
        val msg = Uri.encode(
            "السلام عليكم، أرغب بتفعيل أو تجديد باقة بحّار Pro.\n" +
                "رقم الجهاز (Device ID): $deviceId"
        )
        val waUri = Uri.parse("https://wa.me/$waTarget?text=$msg")
        val intent = Intent(Intent.ACTION_VIEW, waUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(intent)
        }.onFailure {
            isError = true
            feedbackMessage = "تعذر فتح تطبيق واتساب على الجهاز — انسخ رقم الجهاز وأرسله للرقم $waTarget"
        }
    }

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
                feedbackMessage = "الحافظة لا تحتوي على كود تفعيل صالح"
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (isProActive) Icons.Default.Check else Icons.Default.Lock,
                    contentDescription = null,
                    tint = if (isProActive) Color(0xFF16A34A) else MaterialTheme.colorScheme.primary
                )
                Text(
                    text = when {
                        !showActivationStep -> "ميزة حصرية لباقة بحّار Pro"
                        isProActive -> "اشتراك باقة بحّار Pro"
                        else -> "تفعيل باقة بحّار Pro"
                    },
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .animateContentSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (isClockTampered) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "تم رصد إرجاع ساعة الهاتف للخلف. يرجى إعادة ضبط التاريخ والوقت الصحيحين لتفعيل صلاحية الاشتراك.",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }

                if (!showActivationStep) {
                    // Step 1: Feature Explanation + Pro Perks + Upgrade CTA
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = lockedFeatureName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = describeLockedFeatureAr(lockedFeatureName),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Text(
                        text = "تشمل باقة بحّار Pro المزايا التالية:",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )

                    val proBenefits = listOf(
                        "حفظ عدد غير محدود من نقاط الصيد والمواقع",
                        "تحميل خرائط الساحل أوفلاين لنطاق 30 كم",
                        "توقعات الطقس البحري والرياح لـ 5 أيام",
                        "الدردشة واللاسلكي بين القوارب بدون إنترنت",
                        "تنبيهات الشعاب المرجانية والمناطق الخطرة"
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (benefit in proBenefits) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = Color(0xFF16A34A),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = benefit,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                } else {
                    // Step 2: Subscription Status + Device ID Copy + WhatsApp + Offline Key
                    if (isProActive) {
                        val statusText = if (subscriptionState.isLifetime || subscriptionState.expiresAtMs == 0L) {
                            "اشتراك Pro مفعّل (مدى الحياة ✓)"
                        } else {
                            val dateStr = SimpleDateFormat("yyyy/MM/dd", Locale.US)
                                .format(Date(subscriptionState.expiresAtMs))
                            val daysLeft = subscriptionState.remainingDays()
                            "اشتراك Pro مفعّل حتى $dateStr (المتبقي $daysLeft يوم)"
                        }
                        Surface(
                            color = if (subscriptionState.isExpiringSoon(5)) {
                                Color(0xFFF59E0B).copy(alpha = 0.16f)
                            } else {
                                Color(0xFF10B981).copy(alpha = 0.14f)
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = if (subscriptionState.isExpiringSoon(5)) {
                                    Color(0xFFB45309)
                                } else {
                                    Color(0xFF047857)
                                },
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    } else {
                        Text(
                            text = "للتفعيل أو التجديد الأوفلاين على جهازك، انسخ رقم الجهاز وأرسله عبر واتساب لاستلام كود التفعيل الخاص بك:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Device ID Highlight Card with 1-tap Copy Button
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "رقم الجهاز (Device ID):",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = deviceId,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.ExtraBold,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(
                                    onClick = { copyDeviceId() },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.defaultMinSize(minHeight = 38.dp)
                                ) {
                                    Text(
                                        text = if (copiedJustNow) "تم النسخ ✓" else "نسخ الرقم",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    Button(
                        onClick = { openWhatsAppWithDeviceId() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF059669),
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Icon(
                            imageVector = BaharIcons.Share,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "إرسال الرقم عبر واتساب للتفعيل",
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            textAlign = TextAlign.Center
                        )
                    }

                    HorizontalDivider()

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
                                text = "أدخل كود التفعيل الأوفلاين:",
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
                                feedbackMessage = null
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
                            color = if (isError) MaterialTheme.colorScheme.error else Color(0xFF047857),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (!showActivationStep) {
                Button(
                    onClick = { showActivationStep = true },
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                    modifier = Modifier.defaultMinSize(minHeight = 46.dp)
                ) {
                    Text("ترقية الاشتراك", fontWeight = FontWeight.Bold, maxLines = 1)
                }
            } else {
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
                    Text("تفعيل أوفلاين", fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (!showActivationStep) "لاحقاً" else "إغلاق")
            }
        }
    )
}
