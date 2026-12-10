package com.bahar.navigation.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.bahar.navigation.ui.components.BaharIcons
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TermsAndPrivacyScreen(
    isMandatoryGate: Boolean,
    acceptedAtMs: Long,
    onAcceptAndContinue: () -> Unit,
    onClose: () -> Unit
) {
    if (isMandatoryGate) {
        BackHandler(enabled = true) {}
    } else {
        BackHandler(enabled = true) { onClose() }
    }

    var isChecked by remember(isMandatoryGate) { mutableStateOf(!isMandatoryGate) }
    val scrollState = rememberScrollState()

    val formattedAcceptDate = remember(acceptedAtMs) {
        if (acceptedAtMs > 0L) {
            SimpleDateFormat("yyyy/MM/dd · hh:mm a", Locale("ar")).format(Date(acceptedAtMs))
        } else {
            ""
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF061A2B),
                        Color(0xFF0A2A43),
                        Color(0xFF0D3554)
                    )
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // الترويسة العلوية الثابتة
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    color = Color(0xFF0EA5E9).copy(alpha = 0.20f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.size(46.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = BaharIcons.PolicyShield,
                            contentDescription = null,
                            tint = Color(0xFF38BDF8),
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "اتفاقية الاستخدام وإخلاء المسؤولية البحرية",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                    Text(
                        text = "وسياسة الخصوصية وحماية البيانات — تطبيق بحّار",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFBAE6FD)
                    )
                }

                if (!isMandatoryGate) {
                    IconButton(onClick = onClose) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "إغلاق",
                            tint = Color.White
                        )
                    }
                }
            }

            // محتوى الاتفاقية القابل للتمرير المريح
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(scrollState)
                            .padding(horizontal = 18.dp, vertical = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        if (!isMandatoryGate && formattedAcceptDate.isNotBlank()) {
                            Surface(
                                color = Color(0xFF10B981).copy(alpha = 0.14f),
                                shape = RoundedCornerShape(12.dp),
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
                                        tint = Color(0xFF059669),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "تمت الموافقة على هذه الاتفاقية بتاريخ $formattedAcceptDate ✓",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF065F46)
                                    )
                                }
                            }
                        }

                        // أولاً — إخلاء المسؤولية الملاحية والسلامة
                        LegalClauseCard(
                            title = "أولاً — إخلاء المسؤولية الملاحية والسلامة",
                            accentColor = Color(0xFFDC2626),
                            bullets = listOf(
                                "تطبيق \"بحّار\" هو أداة مساعدة تكميلية للملاحة فقط، ولا يُعد بأي حال بديلاً عن الخرائط البحرية الرسمية المعتمدة، أو البوصلة المغناطيسية التقليدية، أو اليقظة البصرية للربان، أو معدات السلامة البحرية الإلزامية.",
                                "جميع البيانات المعروضة في التطبيق — بما فيها الأعماق، العواري، الشعاب المرجانية، نقاط الصيد، وتوقعات الطقس وحركة المد والجزر — هي بيانات تقريبية وإرشادية قد تتغير بفعل الطبيعة أو تتأثر بدقة إشارة الأقمار الصناعية (GPS).",
                                "يتحمل الربان والمستخدم وحده كامل المسؤولية القانونية والشخصية عن جميع قرارات الإبحار، اختيار المسارات، وتقدير ملاءمة الأحوال الجوية والبحرية لسلامة القارب والطاقم."
                            )
                        )

                        // ثانياً — حدود ميزات الطوارئ والاتصال
                        LegalClauseCard(
                            title = "ثانياً — حدود ميزات الطوارئ والاتصال (SOS والبلوتوث)",
                            accentColor = Color(0xFFD97706),
                            bullets = listOf(
                                "تعمل ميزة الاتصال والمشاركة بين القوارب وإشارات الطوارئ (SOS) عبر البلوتوث أو الواي فاي المباشر ضمن نطاق القرب المحلي فقط وبين الأجهزة القريبة المثبت عليها التطبيق.",
                                "تعتمد ميزة إرسال رسائل الطمأنة أو التنبيه النصية (SMS) على توفر تغطية شبكة الاتصالات الخلوية المحلية، ولا تغني بأي شكل عن أجهزة الاستغاثة البحرية الفضائية الرسمية (مثل EPIRB أو أجهزة الراديو البحرية VHF)."
                            )
                        )

                        // ثالثاً — الخصوصية وحماية مواقع الصيد
                        LegalClauseCard(
                            title = "ثالثاً — الخصوصية وحماية مواقع الصيد",
                            accentColor = Color(0xFF0284C7),
                            bullets = listOf(
                                "تُستخدم بيانات التسجيل (الاسم الكامل، رقم الجوال، ومعرّف الجهاز الفريد) لأغراض إدارة الاشتراك، تفعيل المزايا، وتقديم الدعم الفني للمستخدم فقط.",
                                "جميع نقاط الصيد الخاصة ومسارات الرحلات التي يحفظها الصياد تبقى سرية ومخزنة على جهازه الشخصي، ولا تُنشر أو تُشارك مع أي صيادين آخرين إلا بمبادرة مباشرة منه (مثل التصدير والمشاركة اليدوية) أو بموافقته الصريحة في إعدادات التحليل."
                            )
                        )

                        // رابعاً — حقوق الخرائط والبيانات
                        LegalClauseCard(
                            title = "رابعاً — حقوق الخرائط ومصادر البيانات",
                            accentColor = Color(0xFF059669),
                            bullets = listOf(
                                "يقدّم تطبيق \"بحّار\" الشكر والتقدير ويحفظ حقوق الملكية الفكرية لجميع مصادر الخرائط والبيانات المفتوحة والعالمية المستخدمة في العرض الملاحي:",
                                "• OpenStreetMap (OSM contributors — ODbL) للبيانات الجغرافية والساحلية.",
                                "• OpenSeaMap للعوامات والعلامات والإشارات الملاحية البحرية.",
                                "• OpenFreeMap للخرائط المتجهية عالية التباين.",
                                "• Esri (World Imagery & World Ocean Base) لصور الأقمار الصناعية وقياسات قاع المحيطات.",
                                "• Open-Meteo (Marine & Weather API) لتوقعات الرياح والأمواج والطقس البحري."
                            )
                        )

                        Spacer(modifier = Modifier.height(6.dp))
                    }

                    HorizontalDivider()

                    // شريط الموافقة السفلي الثابت
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (isMandatoryGate) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { isChecked = !isChecked }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Checkbox(
                                        checked = isChecked,
                                        onCheckedChange = { isChecked = it }
                                    )
                                    Text(
                                        text = "قرأت وأوافق على شروط الاستخدام وإخلاء المسؤولية البحرية وسياسة الخصوصية",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                Button(
                                    onClick = onAcceptAndContinue,
                                    enabled = isChecked,
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 52.dp)
                                ) {
                                    Text(
                                        text = "موافق ومتابعة",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            } else {
                                Button(
                                    onClick = onClose,
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Text(
                                        text = "إغلاق والعودة",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun LegalClauseCard(
    title: String,
    accentColor: Color,
    bullets: List<String>
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = accentColor,
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier
                        .width(4.dp)
                        .height(20.dp)
                ) {}
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            for (item in bullets) {
                Text(
                    text = if (item.startsWith("•")) item else "• $item",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = MaterialTheme.typography.bodyMedium.lineHeight * 1.15f
                )
            }
        }
    }
}
