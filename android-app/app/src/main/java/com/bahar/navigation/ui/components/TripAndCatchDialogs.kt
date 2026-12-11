package com.bahar.navigation.ui.components

import android.app.TimePickerDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.text.input.KeyboardType
import com.bahar.navigation.ai.FishingScoringEngine
import com.bahar.navigation.data.TripAccountingCalculator
import com.bahar.navigation.data.local.CatchAbundance
import com.bahar.navigation.data.local.FishingMethod
import com.bahar.navigation.data.local.TripCrewRole
import com.bahar.navigation.location.ActiveFamilySafetyTrip
import com.bahar.navigation.location.FamilySafetyManager
import com.bahar.navigation.location.FamilySafetyProfile
import java.util.Calendar

data class TripSetupCrewDraft(
    val name: String,
    val role: TripCrewRole,
    val shares: Double,
    val advanceAmount: Double = 0.0,
    val deductAdvance: Boolean = true
)

private enum class ReturnDurationPreset(val labelAr: String, val hours: Int) {
    HOURS_4("بعد 4 ساعات", 4),
    HOURS_8("بعد 8 ساعات", 8),
    HOURS_12("بعد 12 ساعة", 12),
    CUSTOM("وقت محدد", -1)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TripSetupDialog(
    initialSpecies: String,
    initialMethod: FishingMethod,
    isTripActive: Boolean,
    isRecordingTrack: Boolean,
    familyProfile: FamilySafetyProfile = FamilySafetyProfile(),
    activeSafetyTrip: ActiveFamilySafetyTrip = ActiveFamilySafetyTrip(),
    defaultDestinationHint: String = "",
    onOpenFamilySettings: () -> Unit = {},
    onOpenActiveAccounting: (() -> Unit)? = null,
    onStartTrip: (
        species: String,
        method: FishingMethod,
        alsoStartTrack: Boolean,
        notifyFamily: Boolean,
        destination: String,
        expectedReturnMs: Long,
        crewDrafts: List<TripSetupCrewDraft>
    ) -> Unit,
    onArrivedSafely: () -> Unit = {},
    onEndTrip: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val presets = FishingScoringEngine.DEFAULT_SPECIES_OPTIONS
    val isPreset = presets.contains(initialSpecies) && initialSpecies != "أخرى"
    var selectedChip by remember {
        mutableStateOf(if (isPreset) initialSpecies else if (initialSpecies.isBlank()) presets.first() else "أخرى")
    }
    var customSpecies by remember {
        mutableStateOf(if (!isPreset && initialSpecies != "أخرى") initialSpecies else "")
    }
    var selectedMethod by remember { mutableStateOf(initialMethod) }
    var alsoRecordTrack by remember { mutableStateOf(!isRecordingTrack) }

    var notifyFamily by remember {
        mutableStateOf(activeSafetyTrip.notifyFamilyEnabled || familyProfile.isConfigured)
    }
    var destinationText by remember {
        mutableStateOf(
            activeSafetyTrip.destinationLabel.ifBlank {
                defaultDestinationHint.ifBlank { "منطقة الصيد الساحلية" }
            }
        )
    }
    var returnPreset by remember { mutableStateOf(ReturnDurationPreset.HOURS_4) }
    val defaultCustomCal = remember {
        Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, 6) }
    }
    var customHour by remember { mutableIntStateOf(defaultCustomCal.get(Calendar.HOUR_OF_DAY)) }
    var customMinute by remember { mutableIntStateOf(defaultCustomCal.get(Calendar.MINUTE)) }

    var showCrewLedgerSection by remember { mutableStateOf(false) }
    var boatSharesText by remember { mutableStateOf("1") }
    var captainNameText by remember { mutableStateOf("الناخوذة") }
    var captainSharesText by remember { mutableStateOf("1.5") }
    var sailorDrafts by remember { mutableStateOf<List<TripSetupCrewDraft>>(emptyList()) }
    var newSailorName by remember { mutableStateOf("") }
    var newSailorShares by remember { mutableStateOf("1") }
    var newSailorAdvance by remember { mutableStateOf("") }
    var newSailorDeduct by remember { mutableStateOf(true) }

    fun computeExpectedReturnMs(): Long {
        val cal = Calendar.getInstance()
        return if (returnPreset == ReturnDurationPreset.CUSTOM) {
            cal.set(Calendar.HOUR_OF_DAY, customHour)
            cal.set(Calendar.MINUTE, customMinute)
            cal.set(Calendar.SECOND, 0)
            if (cal.timeInMillis <= System.currentTimeMillis() + 60_000L) {
                cal.add(Calendar.DAY_OF_YEAR, 1)
            }
            cal.timeInMillis
        } else {
            cal.timeInMillis + (returnPreset.hours * 3_600_000L)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isTripActive) "إعدادات رحلة الصيد الجارية" else "بدء رحلة صيد جديدة",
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
                Text(
                    text = "نوع السمك المطلوب:",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    presets.forEach { option ->
                        FilterChip(
                            selected = selectedChip == option,
                            onClick = { selectedChip = option },
                            label = { Text(option, fontWeight = FontWeight.SemiBold) }
                        )
                    }
                }

                if (selectedChip == "أخرى") {
                    OutlinedTextField(
                        value = customSpecies,
                        onValueChange = { customSpecies = it },
                        label = { Text("اكتب اسم السمك المطلوب") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Text(
                    text = "طريقة الصيد المفضلة:",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FishingMethod.entries.forEach { method ->
                        FilterChip(
                            selected = selectedMethod == method,
                            onClick = { selectedMethod = method },
                            label = { Text(method.labelAr, fontWeight = FontWeight.SemiBold) }
                        )
                    }
                }

                if (!isRecordingTrack) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Checkbox(
                            checked = alsoRecordTrack,
                            onCheckedChange = { alsoRecordTrack = it }
                        )
                        Text(
                            text = "تشغيل تسجيل مسار الرحلة وتغطية الشبكة تلقائياً",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                HorizontalDivider()

                // Crew & Shares Section for Trip Accounting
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "الطاقم والأسهم (دفتر الحساب)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "القارب (${boatSharesText.ifBlank { "1" }}) · الناخوذة (${captainSharesText.ifBlank { "1.5" }}) · البحّارة (${sailorDrafts.size})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(
                                onClick = { showCrewLedgerSection = !showCrewLedgerSection }
                            ) {
                                Text(
                                    text = if (showCrewLedgerSection) "إخفاء" else "تحديد الطاقم",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        if (onOpenActiveAccounting != null) {
                            OutlinedButton(
                                onClick = {
                                    onDismiss()
                                    onOpenActiveAccounting()
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("فتح دفتر حساب هذه الرحلة", fontWeight = FontWeight.Bold)
                            }
                        }

                        if (showCrewLedgerSection) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = boatSharesText,
                                    onValueChange = { boatSharesText = it },
                                    label = { Text("سهم القارب") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = captainSharesText,
                                    onValueChange = { captainSharesText = it },
                                    label = { Text("سهم الناخوذة") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            OutlinedTextField(
                                value = captainNameText,
                                onValueChange = { captainNameText = it },
                                label = { Text("اسم الناخوذة") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = newSailorName,
                                onValueChange = { newSailorName = it },
                                label = { Text("اسم البحّار (لإضافته)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = newSailorShares,
                                    onValueChange = { newSailorShares = it },
                                    label = { Text("سهم البحّار") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = newSailorAdvance,
                                    onValueChange = { newSailorAdvance = it },
                                    label = { Text("السلفة") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (newSailorDeduct) "خصم السلفة من حساب هذه الرحلة" else "ترك السلفة",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                Switch(
                                    checked = newSailorDeduct,
                                    onCheckedChange = { newSailorDeduct = it }
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    val cleanName = newSailorName.trim()
                                    if (cleanName.isNotEmpty()) {
                                        val sh = (parseArabicFriendlyDouble(newSailorShares) ?: 1.0).coerceAtLeast(0.0)
                                        val adv = (parseArabicFriendlyDouble(newSailorAdvance) ?: 0.0).coerceAtLeast(0.0)
                                        sailorDrafts = sailorDrafts + TripSetupCrewDraft(
                                            name = cleanName,
                                            role = TripCrewRole.SAILOR,
                                            shares = sh,
                                            advanceAmount = adv,
                                            deductAdvance = newSailorDeduct
                                        )
                                        newSailorName = ""
                                        newSailorShares = "1"
                                        newSailorAdvance = ""
                                        newSailorDeduct = true
                                    }
                                },
                                enabled = newSailorName.trim().isNotEmpty(),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("+ إضافة بحّار للرحلة", fontWeight = FontWeight.Bold)
                            }

                            sailorDrafts.forEachIndexed { index, draft ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${draft.name} (${TripAccountingCalculator.formatShares(draft.shares)} سهم" +
                                            (if (draft.advanceAmount > 0.0) " · سلفة ${TripAccountingCalculator.formatMoney(draft.advanceAmount)}" else "") +
                                            ")",
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = {
                                            sailorDrafts = sailorDrafts.filterIndexed { idx, _ -> idx != index }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = "حذف البحّار",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()

                // Family Trip Safety Section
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "إشعار الأهل بالإبحار",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (familyProfile.isConfigured) {
                                        "${familyProfile.boatOrFisherName} · ${familyProfile.contacts.size} جهة اتصال"
                                    } else {
                                        "أضف اسم القارب وأرقام الأهل لإرسال تفاصيل الرحلة"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (familyProfile.isConfigured) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.error
                                    }
                                )
                            }
                            Switch(
                                checked = notifyFamily,
                                onCheckedChange = { notifyFamily = it }
                            )
                        }

                        TextButton(
                            onClick = onOpenFamilySettings,
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = if (familyProfile.isConfigured) "تعديل أرقام الأهل والقارب" else "+ إعداد اسم القارب وأرقام الأهل",
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (notifyFamily) {
                            OutlinedTextField(
                                value = destinationText,
                                onValueChange = { destinationText = it },
                                label = { Text("الوجهة / منطقة الصيد المتجه إليها") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Text(
                                text = "وقت العودة المتوقع (مع منبّه تذكير قبله بـ 30 دقيقة):",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ReturnDurationPreset.entries.forEach { preset ->
                                    FilterChip(
                                        selected = returnPreset == preset,
                                        onClick = {
                                            returnPreset = preset
                                            if (preset == ReturnDurationPreset.CUSTOM) {
                                                TimePickerDialog(
                                                    context,
                                                    { _, pickedHour, pickedMin ->
                                                        customHour = pickedHour
                                                        customMinute = pickedMin
                                                    },
                                                    customHour,
                                                    customMinute,
                                                    false
                                                ).show()
                                            }
                                        },
                                        label = { Text(preset.labelAr, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }

                            val previewReturnStr = FamilySafetyManager.formatExpectedReturnTime(
                                computeExpectedReturnMs()
                            )
                            Text(
                                text = "العودة المتوقعة: $previewReturnStr",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                if (isTripActive) {
                    Button(
                        onClick = {
                            onDismiss()
                            onArrivedSafely()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.tertiary,
                            contentColor = MaterialTheme.colorScheme.onTertiary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 46.dp)
                    ) {
                        Text("وصلت بسلام ✓ (طمأنة الأهل)", fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = {
                            onEndTrip()
                            onDismiss()
                        },
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 44.dp)
                    ) {
                        Text("إنهاء وضع الرحلة فقط", fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val finalSpecies = if (selectedChip == "أخرى") {
                        customSpecies.trim().ifBlank { "صيد متنوع" }
                    } else {
                        selectedChip
                    }
                    val boatShare = (parseArabicFriendlyDouble(boatSharesText) ?: 1.0).coerceAtLeast(0.0)
                    val captainShare = (parseArabicFriendlyDouble(captainSharesText) ?: 1.5).coerceAtLeast(0.0)
                    val allCrewDrafts = buildList {
                        add(
                            TripSetupCrewDraft(
                                name = "القارب",
                                role = TripCrewRole.BOAT,
                                shares = boatShare
                            )
                        )
                        add(
                            TripSetupCrewDraft(
                                name = captainNameText.trim().ifBlank { "الناخوذة" },
                                role = TripCrewRole.CAPTAIN,
                                shares = captainShare
                            )
                        )
                        addAll(sailorDrafts)
                    }
                    onStartTrip(
                        finalSpecies,
                        selectedMethod,
                        alsoRecordTrack,
                        notifyFamily,
                        destinationText.trim().ifBlank { "منطقة الصيد" },
                        computeExpectedReturnMs(),
                        allCrewDrafts
                    )
                },
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                modifier = Modifier.defaultMinSize(minHeight = 46.dp)
            ) {
                Text(
                    text = when {
                        isTripActive -> "تحديث الإعدادات"
                        notifyFamily -> "بدء وإشعار الأهل ✓"
                        else -> "بدء الرحلة ✓"
                    },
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickCatchLogDialog(
    initialSpecies: String,
    initialMethod: FishingMethod,
    spotNameHint: String,
    onSaveCatch: (species: String, method: FishingMethod, abundance: CatchAbundance, spotName: String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedAbundance by remember { mutableStateOf(CatchAbundance.EXCELLENT) }
    var selectedSpecies by remember {
        mutableStateOf(initialSpecies.ifBlank { FishingScoringEngine.DEFAULT_SPECIES_OPTIONS.first() })
    }
    var selectedMethod by remember { mutableStateOf(initialMethod) }
    var showAdjustOptions by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("تسجيل حصيلة الصيد", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "السمك: $selectedSpecies · الطريقة: ${selectedMethod.labelAr}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )

                Text(
                    text = "١) اختر وفرة الصيد في هذا الموقع:",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CatchAbundance.entries.forEach { abundance ->
                        val isSelected = selectedAbundance == abundance
                        val containerColor = when {
                            !isSelected -> MaterialTheme.colorScheme.surfaceVariant
                            abundance == CatchAbundance.EXCELLENT -> MaterialTheme.colorScheme.primary
                            abundance == CatchAbundance.MEDIUM -> MaterialTheme.colorScheme.secondary
                            else -> MaterialTheme.colorScheme.error
                        }
                        val contentColor = when {
                            !isSelected -> MaterialTheme.colorScheme.onSurfaceVariant
                            abundance == CatchAbundance.EXCELLENT -> MaterialTheme.colorScheme.onPrimary
                            abundance == CatchAbundance.MEDIUM -> MaterialTheme.colorScheme.onSecondary
                            else -> MaterialTheme.colorScheme.onError
                        }
                        Button(
                            onClick = { selectedAbundance = abundance },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = containerColor,
                                contentColor = contentColor
                            ),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 52.dp)
                        ) {
                            Text(
                                text = abundance.labelAr,
                                fontWeight = FontWeight.ExtraBold,
                                textAlign = TextAlign.Center,
                                maxLines = 1
                            )
                        }
                    }
                }

                TextButton(
                    onClick = { showAdjustOptions = !showAdjustOptions },
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = if (showAdjustOptions) "إخفاء تعديل النوع والطريقة" else "تعديل نوع السمك أو الطريقة؟"
                    )
                }

                if (showAdjustOptions) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FishingScoringEngine.DEFAULT_SPECIES_OPTIONS
                            .filter { it != "أخرى" }
                            .forEach { sp ->
                                FilterChip(
                                    selected = selectedSpecies == sp,
                                    onClick = { selectedSpecies = sp },
                                    label = { Text(sp) }
                                )
                            }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FishingMethod.entries.forEach { m ->
                            FilterChip(
                                selected = selectedMethod == m,
                                onClick = { selectedMethod = m },
                                label = { Text(m.labelAr) }
                            )
                        }
                    }
                }

                Text(
                    text = "سيتم الحفظ في سجل التجارب المحلي (Room) مع الإحداثيات، الساعة، وحالة الطقس والمد.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSaveCatch(
                        selectedSpecies,
                        selectedMethod,
                        selectedAbundance,
                        spotNameHint.ifBlank { "موقع صيد ($selectedSpecies)" }
                    )
                },
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text("٢) حفظ الحصيلة ✓", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        }
    )
}
