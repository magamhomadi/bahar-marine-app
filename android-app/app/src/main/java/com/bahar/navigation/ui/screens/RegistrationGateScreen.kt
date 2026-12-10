package com.bahar.navigation.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.bahar.navigation.license.ActivationCrypto
import com.bahar.navigation.license.FishermanProfileState
import com.bahar.navigation.license.FishermanRegistrationManager
import com.bahar.navigation.license.RegistrationSyncOutcome
import com.bahar.navigation.ui.components.BaharIcons
import kotlinx.coroutines.launch

@Composable
fun RegistrationGateScreen(
    profile: FishermanProfileState,
    onSubmitRegistration: suspend (fullName: String, phone: String) -> RegistrationSyncOutcome,
    onActivateOfflineKey: (String) -> Pair<Boolean, String?>,
    onContinueFreeVersion: () -> Unit
) {
    // الإلزام: منع تخطي الشاشة بزر الرجوع قبل إتمام التسجيل
    BackHandler(enabled = true) {}

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var fullNameInput by remember(profile.fullName) { mutableStateOf(profile.fullName) }
    var phoneInput by remember(profile.phone) { mutableStateOf(profile.phone) }
    var isSubmitting by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var registrationStepDone by remember(profile.isRegistered) { mutableStateOf(profile.isRegistered) }
    var feedbackNote by remember { mutableStateOf<String?>(null) }
    var showKeyInput by remember { mutableStateOf(false) }
    var keyInput by remember { mutableStateOf("") }
    var keyError by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF061A2B),
                        Color(0xFF0A2A43),
                        Color(0xFF0E3B5C)
                    )
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                color = Color(0xFF0EA5E9).copy(alpha = 0.16f),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.size(68.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = BaharIcons.AnchorPort,
                        contentDescription = null,
                        tint = Color(0xFF38BDF8),
                        modifier = Modifier.size(36.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "مرحباً بك في تطبيق بحّار",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (!registrationStepDone) {
                    "سجّل اسمك ورقم جوالك لمرة واحدة لربط حسابك ومعرّف جهازك"
                } else {
                    "تم حفظ بيانات الصياد بنجاح — اختر طريقة المتابعة"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFBAE6FD),
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(20.dp))

            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                shape = RoundedCornerShape(22.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (!registrationStepDone) {
                        Text(
                            text = "بيانات الصياد الإلزامية",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )

                        OutlinedTextField(
                            value = fullNameInput,
                            onValueChange = {
                                fullNameInput = it
                                validationError = null
                            },
                            label = { Text("الاسم الكامل للصياد") },
                            placeholder = { Text("مثال: سالم محمد البحري") },
                            singleLine = true,
                            enabled = !isSubmitting,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Text,
                                imeAction = ImeAction.Next
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            OutlinedTextField(
                                value = phoneInput,
                                onValueChange = {
                                    phoneInput = FishermanRegistrationManager.normalizePhoneInput(it)
                                    validationError = null
                                },
                                label = {
                                    Text(
                                        text = "رقم الجوال (مع رمز الدولة)",
                                        modifier = Modifier.fillMaxWidth(),
                                        textAlign = TextAlign.Right
                                    )
                                },
                                placeholder = { Text("+9665XXXXXXXX") },
                                singleLine = true,
                                enabled = !isSubmitting,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Phone,
                                    imeAction = ImeAction.Done
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Text(
                            text = "ابدأ برمز الدولة مثل +966 (السعودية) أو +967 (اليمن) أو +968 (عمان) أو +971",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "معرّف الجهاز:",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = profile.deviceId,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }

                        validationError?.let { err ->
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = err,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }

                        Button(
                            onClick = {
                                if (isSubmitting) return@Button
                                scope.launch {
                                    isSubmitting = true
                                    validationError = null
                                    val res = onSubmitRegistration(fullNameInput, phoneInput)
                                    isSubmitting = false
                                    if (!res.valid) {
                                        validationError = res.errorMessage
                                    } else {
                                        registrationStepDone = true
                                        feedbackNote = if (res.syncedToFirestore) {
                                            "تم حفظ بياناتك محلياً وإرسالها للوحة التحكم بنجاح ✓"
                                        } else {
                                            "تم حفظ بياناتك بأمان على الجهاز — سيتم إرسالها تلقائياً للوحة التحكم فور توفر الإنترنت"
                                        }
                                    }
                                }
                            },
                            enabled = !isSubmitting,
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 52.dp)
                        ) {
                            if (isSubmitting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.4.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("جاري التسجيل...", fontWeight = FontWeight.Bold)
                            } else {
                                Text(
                                    text = "تسجيل ومتابعة",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    } else {
                        Surface(
                            color = Color(0xFF10B981).copy(alpha = 0.14f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = Color(0xFF059669)
                                )
                                Text(
                                    text = feedbackNote ?: if (profile.firestoreSynced) {
                                        "تم تسجيل بياناتك وإرسالها للوحة التحكم بنجاح ✓"
                                    } else {
                                        "تم حفظ بياناتك بأمان على الجهاز"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF065F46)
                                )
                            }
                        }

                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "الاسم: ${profile.fullName.ifBlank { fullNameInput.trim() }}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "الجوال: ${profile.phone.ifBlank { phoneInput.trim() }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "ID: ${profile.deviceId}",
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    TextButton(
                                        onClick = {
                                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            clipboard?.setPrimaryClip(ClipData.newPlainText("Device ID", profile.deviceId))
                                            feedbackNote = "تم نسخ معرّف الجهاز: ${profile.deviceId}"
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text("نسخ المعرّف", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }

                        Button(
                            onClick = {
                                val nameToSend = profile.fullName.ifBlank { fullNameInput.trim() }
                                val phoneToSend = profile.phone.ifBlank { phoneInput.trim() }
                                FishermanRegistrationManager.openWhatsAppActivationRequest(
                                    context = context,
                                    name = nameToSend,
                                    phone = phoneToSend,
                                    deviceId = profile.deviceId
                                ).onFailure {
                                    feedbackNote = "تعذر فتح تطبيق واتساب — تأكد من تثبيته أو انسخ معرّف الجهاز"
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF059669),
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 54.dp)
                        ) {
                            Icon(
                                imageVector = BaharIcons.Share,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "إرسال طلب كود التفعيل عبر واتساب",
                                fontWeight = FontWeight.ExtraBold,
                                textAlign = TextAlign.Center
                            )
                        }

                        OutlinedButton(
                            onClick = onContinueFreeVersion,
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 52.dp)
                        ) {
                            Text(
                                text = "الدخول للنسخة المجانية المحدودة",
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                        }

                        HorizontalDivider()

                        TextButton(
                            onClick = { showKeyInput = !showKeyInput },
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        ) {
                            Text(
                                text = if (showKeyInput) "إخفاء إدخال كود التفعيل" else "وصلني كود التفعيل — تفعيل باقة Pro الآن",
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        if (showKeyInput) {
                            OutlinedTextField(
                                value = keyInput,
                                onValueChange = {
                                    keyInput = ActivationCrypto.cleanActivationKey(it)
                                    keyError = null
                                },
                                label = { Text("كود التفعيل (BHR1-...)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            keyError?.let { err ->
                                Text(
                                    text = err,
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Button(
                                onClick = {
                                    val clean = ActivationCrypto.cleanActivationKey(keyInput)
                                    val (ok, err) = onActivateOfflineKey(clean)
                                    if (ok) {
                                        onContinueFreeVersion()
                                    } else {
                                        keyError = err ?: "كود التفعيل غير صالح"
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 46.dp)
                            ) {
                                Text("تفعيل باقة Pro والدخول", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}
