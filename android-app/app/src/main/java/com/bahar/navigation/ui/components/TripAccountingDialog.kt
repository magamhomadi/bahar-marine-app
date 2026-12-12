package com.bahar.navigation.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.bahar.navigation.data.CustomFishSpeciesStore
import com.bahar.navigation.data.PendingTraderInvoice
import com.bahar.navigation.data.TripAccountingCalculator
import com.bahar.navigation.data.TripAccountingSummary
import com.bahar.navigation.data.TripCrewSettlement
import com.bahar.navigation.data.local.AppDatabase
import com.bahar.navigation.data.local.TripAccountingEntity
import com.bahar.navigation.data.local.TripCatchEntity
import com.bahar.navigation.data.local.TripCrewEntity
import com.bahar.navigation.data.local.TripCrewRole
import com.bahar.navigation.data.local.TripExpenseCategory
import com.bahar.navigation.data.local.TripExpenseEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class LedgerTab(val labelAr: String) {
    SETTLEMENT("الكشف والتوزيع"),
    CREW("الطاقم والأسهم"),
    EXPENSES("الخرج"),
    SALES("المبيعات")
}

private val COMMON_UNITS = listOf("كجم", "حبة", "سلة", "ربطة")

internal fun parseArabicFriendlyDouble(raw: String): Double? {
    val normalized = buildString(raw.length) {
        for (ch in raw.trim()) {
            when (ch) {
                '٠' -> append('0')
                '١' -> append('1')
                '٢' -> append('2')
                '٣' -> append('3')
                '٤' -> append('4')
                '٥' -> append('5')
                '٦' -> append('6')
                '٧' -> append('7')
                '٨' -> append('8')
                '٩' -> append('9')
                '٫', ',' -> append('.')
                else -> append(ch)
            }
        }
    }
    return normalized.toDoubleOrNull()
}

private fun copyPlainTextToClipboard(context: Context, label: String, text: String): Boolean {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return false
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    return true
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TripAccountingDialog(
    db: AppDatabase,
    accountingId: Long,
    initialTabIndex: Int = 0,
    pendingInvoices: List<PendingTraderInvoice> = emptyList(),
    onImportPendingInvoice: ((PendingTraderInvoice) -> Unit)? = null,
    onCatchRecorded: (fishName: String) -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val dao = remember(db) { db.tripAccountingDao() }
    val accounting by dao.observeAccountingById(accountingId).collectAsState(initial = null)
    val crewList by dao.observeCrewForAccounting(accountingId).collectAsState(initial = emptyList())
    val expensesList by dao.observeExpensesForAccounting(accountingId).collectAsState(initial = emptyList())
    val catchesList by dao.observeCatchesForAccounting(accountingId).collectAsState(initial = emptyList())

    // Ensure Boat (1.0) & Captain (1.5) default entries exist if ledger has no Boat/Captain yet
    LaunchedEffect(accountingId, accounting?.id, crewList.size) {
        val currentAcc = accounting ?: return@LaunchedEffect
        val currentCrew = withContext(Dispatchers.IO) { dao.getCrewForAccounting(currentAcc.id) }
        val toInsert = mutableListOf<TripCrewEntity>()
        if (currentCrew.none { it.role == TripCrewRole.BOAT }) {
            toInsert.add(
                TripCrewEntity(
                    accountingId = currentAcc.id,
                    name = "القارب",
                    role = TripCrewRole.BOAT,
                    shares = TripCrewRole.BOAT.defaultShares
                )
            )
        }
        if (currentCrew.none { it.role == TripCrewRole.CAPTAIN }) {
            toInsert.add(
                TripCrewEntity(
                    accountingId = currentAcc.id,
                    name = "الناخوذة",
                    role = TripCrewRole.CAPTAIN,
                    shares = TripCrewRole.CAPTAIN.defaultShares
                )
            )
        }
        if (toInsert.isNotEmpty()) {
            withContext(Dispatchers.IO) {
                dao.insertCrewList(toInsert)
                dao.touchUpdated(currentAcc.id)
            }
        }
    }

    val summary = remember(crewList, expensesList, catchesList) {
        TripAccountingCalculator.computeSummary(
            crew = crewList,
            expenses = expensesList,
            catches = catchesList
        )
    }

    var selectedTabIndex by remember(accountingId, initialTabIndex) {
        mutableIntStateOf(initialTabIndex.coerceIn(0, LedgerTab.entries.lastIndex))
    }
    var showRenameDialog by remember { mutableStateOf(false) }
    var editingSailor by remember { mutableStateOf<TripCrewEntity?>(null) }
    var editingCatch by remember { mutableStateOf<TripCatchEntity?>(null) }
    var shareTargetDialogTitle by remember { mutableStateOf<String?>(null) }
    var shareTargetMessage by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                        ),
                        navigationIcon = {
                            IconButton(onClick = onDismiss) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "إغلاق"
                                )
                            }
                        },
                        title = {
                            Column {
                                Text(
                                    text = "دفتر حساب الرحلة",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1
                                )
                                Text(
                                    text = accounting?.tripTitle ?: "جاري التحميل...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        actions = {
                            if (accounting != null) {
                                IconButton(onClick = { showRenameDialog = true }) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = "تعديل اسم الرحلة"
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val acc = accounting ?: return@IconButton
                                        val fullMsg = TripAccountingCalculator.buildFullLedgerText(
                                            accounting = acc,
                                            expenses = expensesList,
                                            catches = catchesList,
                                            summary = summary
                                        )
                                        shareTargetDialogTitle = "مشاركة الكشف الكامل"
                                        shareTargetMessage = fullMsg
                                    }
                                ) {
                                    Icon(
                                        imageVector = BaharIcons.Share,
                                        contentDescription = "مشاركة الكشف الكامل"
                                    )
                                }
                            }
                        }
                    )
                }
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .navigationBarsPadding()
                ) {
                    if (pendingInvoices.isNotEmpty() && onImportPendingInvoice != null) {
                        val firstPending = pendingInvoices.first()
                        PendingTraderInvoiceAlertCard(
                            invoice = firstPending,
                            onImportClick = { onImportPendingInvoice(firstPending) },
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }

                    FinancialSummaryBanner(
                        summary = summary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )

                    TabRow(selectedTabIndex = selectedTabIndex) {
                        LedgerTab.entries.forEachIndexed { idx, tab ->
                            Tab(
                                selected = selectedTabIndex == idx,
                                onClick = { selectedTabIndex = idx },
                                text = {
                                    Text(
                                        text = tab.labelAr,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selectedTabIndex == idx) FontWeight.ExtraBold else FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    }

                    when (LedgerTab.entries[selectedTabIndex]) {
                        LedgerTab.SETTLEMENT -> SettlementTabContent(
                            accounting = accounting,
                            summary = summary,
                            expenses = expensesList,
                            catches = catchesList,
                            onToggleSailorDeduct = { member, deduct ->
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        dao.updateCrew(member.copy(deductAdvance = deduct))
                                        dao.touchUpdated(accountingId)
                                    }
                                }
                            },
                            onSendSailorStatement = { settlement ->
                                val acc = accounting ?: return@SettlementTabContent
                                val msg = TripAccountingCalculator.buildSailorStatementText(
                                    accounting = acc,
                                    settlement = settlement,
                                    summary = summary
                                )
                                shareTargetDialogTitle = "إرسال حساب ${settlement.member.name}"
                                shareTargetMessage = msg
                            },
                            onShareFullWhatsApp = {
                                val acc = accounting ?: return@SettlementTabContent
                                val fullMsg = TripAccountingCalculator.buildFullLedgerText(
                                    accounting = acc,
                                    expenses = expensesList,
                                    catches = catchesList,
                                    summary = summary
                                )
                                val opened = TripAccountingCalculator.shareTextViaWhatsAppOrChooser(
                                    context = context,
                                    text = fullMsg,
                                    chooserTitle = "مشاركة كشف حساب الرحلة",
                                    preferWhatsApp = true
                                )
                                if (!opened) {
                                    scope.launch {
                                        snackbarHostState.showSnackbar("تعذر فتح تطبيق المشاركة")
                                    }
                                }
                            },
                            onCopyFullText = {
                                val acc = accounting ?: return@SettlementTabContent
                                val fullMsg = TripAccountingCalculator.buildFullLedgerText(
                                    accounting = acc,
                                    expenses = expensesList,
                                    catches = catchesList,
                                    summary = summary
                                )
                                if (copyPlainTextToClipboard(context, "كشف حساب الرحلة", fullMsg)) {
                                    scope.launch {
                                        snackbarHostState.showSnackbar("تم نسخ كشف الحساب الكامل نصياً ✓")
                                    }
                                }
                            },
                            onJumpToTab = { tab -> selectedTabIndex = tab.ordinal }
                        )

                        LedgerTab.CREW -> CrewAndSharesTabContent(
                            crew = crewList,
                            onUpdateMember = { updated ->
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        dao.updateCrew(updated)
                                        dao.touchUpdated(accountingId)
                                    }
                                }
                            },
                            onAddSailor = { name, shares, advance, deductAdvance ->
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        dao.insertCrew(
                                            TripCrewEntity(
                                                accountingId = accountingId,
                                                name = name,
                                                role = TripCrewRole.SAILOR,
                                                shares = shares,
                                                advanceAmount = advance,
                                                deductAdvance = deductAdvance
                                            )
                                        )
                                        dao.touchUpdated(accountingId)
                                    }
                                    snackbarHostState.showSnackbar("تمت إضافة البحّار \"$name\" ✓")
                                }
                            },
                            onEditSailor = { sailor -> editingSailor = sailor },
                            onDeleteSailor = { sailor ->
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        dao.deleteCrew(sailor)
                                        dao.touchUpdated(accountingId)
                                    }
                                    snackbarHostState.showSnackbar("تم حذف \"${sailor.name}\" من الطاقم")
                                }
                            }
                        )

                        LedgerTab.EXPENSES -> ExpensesTabContent(
                            expenses = expensesList,
                            totalExpenses = summary.totalExpenses,
                            onAddExpense = { category, title, amount ->
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        dao.insertExpense(
                                            TripExpenseEntity(
                                                accountingId = accountingId,
                                                category = category,
                                                title = title,
                                                amount = amount
                                            )
                                        )
                                        dao.touchUpdated(accountingId)
                                    }
                                    snackbarHostState.showSnackbar("تم حفظ مصروف ${category.labelAr} ✓")
                                }
                            },
                            onDeleteExpense = { expense ->
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        dao.deleteExpense(expense)
                                        dao.touchUpdated(accountingId)
                                    }
                                }
                            }
                        )

                        LedgerTab.SALES -> SalesTabContent(
                            catches = catchesList,
                            totalSales = summary.totalSales,
                            onAddCatch = { fishName, qty, unit, unitPrice ->
                                val itemTotal = qty * unitPrice
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        dao.insertCatch(
                                            TripCatchEntity(
                                                accountingId = accountingId,
                                                fishName = fishName,
                                                quantityOrWeight = qty,
                                                unitLabel = unit,
                                                unitPrice = unitPrice,
                                                totalPrice = itemTotal
                                            )
                                        )
                                        dao.touchUpdated(accountingId)
                                    }
                                    CustomFishSpeciesStore.addSpecies(context, listOf(fishName))
                                    onCatchRecorded(fishName)
                                    snackbarHostState.showSnackbar("تمت إضافة \"$fishName\" إلى المبيعات ✓")
                                }
                            },
                            onEditCatch = { catchItem -> editingCatch = catchItem },
                            onDeleteCatch = { catchItem ->
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        dao.deleteCatch(catchItem)
                                        dao.touchUpdated(accountingId)
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    editingCatch?.let { targetCatch ->
        var editFishName by remember(targetCatch.id) { mutableStateOf(targetCatch.fishName) }
        var editQtyText by remember(targetCatch.id) {
            mutableStateOf(TripAccountingCalculator.formatQuantity(targetCatch.quantityOrWeight))
        }
        var editPriceText by remember(targetCatch.id) {
            mutableStateOf(TripAccountingCalculator.formatQuantity(targetCatch.unitPrice))
        }
        var editUnit by remember(targetCatch.id) { mutableStateOf(targetCatch.unitLabel) }
        val qVal = parseArabicFriendlyDouble(editQtyText)
        val pVal = parseArabicFriendlyDouble(editPriceText)
        val validEdit = editFishName.trim().isNotEmpty() && qVal != null && qVal > 0.0 && pVal != null && pVal >= 0.0

        AlertDialog(
            onDismissRequest = { editingCatch = null },
            title = { Text("تعديل صنف البيع", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = editFishName,
                        onValueChange = { editFishName = it },
                        label = { Text("اسم السمك") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = editQtyText,
                            onValueChange = { editQtyText = it },
                            label = { Text("الوزن / الكمية") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = editPriceText,
                            onValueChange = { editPriceText = it },
                            label = { Text("سعر الوحدة") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        COMMON_UNITS.forEach { u ->
                            FilterChip(
                                selected = editUnit == u,
                                onClick = { editUnit = u },
                                label = { Text(u, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    if (validEdit) {
                        Text(
                            text = "الإجمالي الجديد: ${TripAccountingCalculator.formatMoney((qVal ?: 0.0) * (pVal ?: 0.0))}",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF059669)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = validEdit,
                    onClick = {
                        val cleanFish = editFishName.trim()
                        val newQ = qVal ?: targetCatch.quantityOrWeight
                        val newP = pVal ?: targetCatch.unitPrice
                        val updatedItem = targetCatch.copy(
                            fishName = cleanFish,
                            quantityOrWeight = newQ,
                            unitLabel = editUnit,
                            unitPrice = newP,
                            totalPrice = newQ * newP
                        )
                        editingCatch = null
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                dao.updateCatch(updatedItem)
                                dao.touchUpdated(accountingId)
                            }
                            CustomFishSpeciesStore.addSpecies(context, listOf(cleanFish))
                            snackbarHostState.showSnackbar("تم تحديث الصنف \"$cleanFish\" ✓")
                        }
                    }
                ) {
                    Text("حفظ التعديل", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingCatch = null }) {
                    Text("إلغاء")
                }
            }
        )
    }

    if (showRenameDialog && accounting != null) {
        val currentAcc = accounting!!
        var titleInput by remember(currentAcc.id) { mutableStateOf(currentAcc.tripTitle) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("تعديل اسم الرحلة في الدفتر", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = titleInput,
                    onValueChange = { titleInput = it },
                    label = { Text("اسم / عنوان الرحلة") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val clean = titleInput.trim().ifBlank { currentAcc.tripTitle }
                        showRenameDialog = false
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                dao.updateAccounting(
                                    currentAcc.copy(
                                        tripTitle = clean,
                                        updatedAtMs = System.currentTimeMillis()
                                    )
                                )
                            }
                        }
                    }
                ) {
                    Text("حفظ", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text("إلغاء")
                }
            }
        )
    }

    editingSailor?.let { targetSailor ->
        var nameInput by remember(targetSailor.id) { mutableStateOf(targetSailor.name) }
        var sharesInput by remember(targetSailor.id) {
            mutableStateOf(TripAccountingCalculator.formatShares(targetSailor.shares))
        }
        var advanceInput by remember(targetSailor.id) {
            mutableStateOf(
                if (targetSailor.advanceAmount > 0.0) {
                    TripAccountingCalculator.formatQuantity(targetSailor.advanceAmount)
                } else {
                    ""
                }
            )
        }
        var deductSwitch by remember(targetSailor.id) { mutableStateOf(targetSailor.deductAdvance) }

        AlertDialog(
            onDismissRequest = { editingSailor = null },
            title = { Text("تعديل بيانات البحّار", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("اسم البحّار") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = sharesInput,
                        onValueChange = { sharesInput = it },
                        label = { Text("عدد الأسهم") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = advanceInput,
                        onValueChange = { advanceInput = it },
                        label = { Text("مبلغ السلفة") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (deductSwitch) "خصم السلفة من حساب هذه الرحلة" else "ترك السلفة",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Switch(
                            checked = deductSwitch,
                            onCheckedChange = { deductSwitch = it }
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val finalName = nameInput.trim().ifBlank { targetSailor.name }
                        val finalShares = (parseArabicFriendlyDouble(sharesInput) ?: targetSailor.shares).coerceAtLeast(0.0)
                        val finalAdvance = (parseArabicFriendlyDouble(advanceInput) ?: 0.0).coerceAtLeast(0.0)
                        editingSailor = null
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                dao.updateCrew(
                                    targetSailor.copy(
                                        name = finalName,
                                        shares = finalShares,
                                        advanceAmount = finalAdvance,
                                        deductAdvance = deductSwitch
                                    )
                                )
                                dao.touchUpdated(accountingId)
                            }
                        }
                    }
                ) {
                    Text("حفظ التعديل", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingSailor = null }) {
                    Text("إلغاء")
                }
            }
        )
    }

    if (shareTargetMessage != null && shareTargetDialogTitle != null) {
        val messageText = shareTargetMessage!!
        val dialogTitle = shareTargetDialogTitle!!
        AlertDialog(
            onDismissRequest = {
                shareTargetDialogTitle = null
                shareTargetMessage = null
            },
            title = { Text(dialogTitle, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = messageText,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp),
                            maxLines = 12,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Button(
                        onClick = {
                            TripAccountingCalculator.shareTextViaWhatsAppOrChooser(
                                context = context,
                                text = messageText,
                                chooserTitle = dialogTitle,
                                preferWhatsApp = true
                            )
                            shareTargetDialogTitle = null
                            shareTargetMessage = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("إرسال عبر واتساب", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            TripAccountingCalculator.shareTextViaSms(context, messageText)
                            shareTargetDialogTitle = null
                            shareTargetMessage = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("إرسال عبر رسالة SMS", fontWeight = FontWeight.Bold)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (copyPlainTextToClipboard(context, dialogTitle, messageText)) {
                                    scope.launch {
                                        snackbarHostState.showSnackbar("تم نسخ النص ✓")
                                    }
                                }
                                shareTargetDialogTitle = null
                                shareTargetMessage = null
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("نسخ النص", fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = {
                                TripAccountingCalculator.shareTextViaWhatsAppOrChooser(
                                    context = context,
                                    text = messageText,
                                    chooserTitle = dialogTitle,
                                    preferWhatsApp = false
                                )
                                shareTargetDialogTitle = null
                                shareTargetMessage = null
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("تطبيق آخر", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        shareTargetDialogTitle = null
                        shareTargetMessage = null
                    }
                ) {
                    Text("إغلاق")
                }
            }
        )
    }
}

@Composable
private fun FinancialSummaryBanner(
    summary: TripAccountingSummary,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    MetricCell(
                        label = "إجمالي المبيعات",
                        value = TripAccountingCalculator.formatMoney(summary.totalSales),
                        valueColor = Color(0xFF059669),
                        modifier = Modifier.weight(1f)
                    )
                    MetricCell(
                        label = "إجمالي الخرج",
                        value = TripAccountingCalculator.formatMoney(summary.totalExpenses),
                        valueColor = Color(0xFFD97706),
                        modifier = Modifier.weight(1f)
                    )
                    MetricCell(
                        label = "الصافي",
                        value = TripAccountingCalculator.formatMoney(summary.netProfit),
                        valueColor = if (summary.isDeficit) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                }

                HorizontalDivider(thickness = 0.5.dp)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "مجموع الأسهم: ${TripAccountingCalculator.formatShares(summary.totalShares)} سهم",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "قيمة السهم: ${TripAccountingCalculator.formatMoney(summary.shareValue)}",
                        style = MaterialTheme.typography.labelLarge,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (summary.isDeficit) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        if (summary.isDeficit) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "تنبيه: إجمالي الخرج أكبر من المبيعات بعجز قدره ${TripAccountingCalculator.formatMoney(summary.deficitAmount)}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricCell(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.ExtraBold,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SettlementTabContent(
    accounting: TripAccountingEntity?,
    summary: TripAccountingSummary,
    expenses: List<TripExpenseEntity>,
    catches: List<TripCatchEntity>,
    onToggleSailorDeduct: (TripCrewEntity, Boolean) -> Unit,
    onSendSailorStatement: (TripCrewSettlement) -> Unit,
    onShareFullWhatsApp: () -> Unit,
    onCopyFullText: () -> Unit,
    onJumpToTab: (LedgerTab) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onShareFullWhatsApp,
                    enabled = accounting != null,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1.25f)
                        .defaultMinSize(minHeight = 44.dp)
                ) {
                    Icon(BaharIcons.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("مشاركة الكشف الكامل", fontWeight = FontWeight.Bold, maxLines = 1)
                }

                OutlinedButton(
                    onClick = onCopyFullText,
                    enabled = accounting != null,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(0.85f)
                        .defaultMinSize(minHeight = 44.dp)
                ) {
                    Text("نسخ النص", fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = { onJumpToTab(LedgerTab.CREW) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("الطاقم (${summary.settlements.size})", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = { onJumpToTab(LedgerTab.EXPENSES) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("الخرج (${expenses.size})", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = { onJumpToTab(LedgerTab.SALES) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("المبيعات (${catches.size})", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                }
            }
        }

        items(summary.settlements, key = { it.member.id }) { settlement ->
            val member = settlement.member
            val roleBadge = when (member.role) {
                TripCrewRole.BOAT -> "سهم القارب"
                TripCrewRole.CAPTAIN -> "الناخوذة"
                TripCrewRole.SAILOR -> "بحّار"
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = member.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "$roleBadge · ${TripAccountingCalculator.formatShares(member.shares)} سهم × ${TripAccountingCalculator.formatMoney(summary.shareValue)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = if (member.role == TripCrewRole.SAILOR) "صافي المستلم" else "الحساب",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = TripAccountingCalculator.formatMoney(settlement.netPayable),
                                style = MaterialTheme.typography.titleMedium,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (settlement.netPayable < 0.0) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.primary
                                }
                            )
                        }
                    }

                    if (member.role == TripCrewRole.SAILOR) {
                        if (member.advanceAmount > 0.0) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "حساب السهم: ${TripAccountingCalculator.formatMoney(settlement.grossShareAmount)} · السلفة: ${TripAccountingCalculator.formatMoney(member.advanceAmount)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = if (member.deductAdvance) {
                                                "خصم السلفة من حساب هذه الرحلة (-${TripAccountingCalculator.formatMoney(settlement.deductedAdvance)})"
                                            } else {
                                                "ترك السلفة (لا تُخصم من هذه الرحلة)"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (member.deductAdvance) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Switch(
                                        checked = member.deductAdvance,
                                        onCheckedChange = { checked ->
                                            onToggleSailorDeduct(member, checked)
                                        }
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            OutlinedButton(
                                onClick = { onSendSailorStatement(settlement) },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.defaultMinSize(minHeight = 36.dp)
                            ) {
                                Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("إرسال حسابه", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CrewAndSharesTabContent(
    crew: List<TripCrewEntity>,
    onUpdateMember: (TripCrewEntity) -> Unit,
    onAddSailor: (name: String, shares: Double, advance: Double, deductAdvance: Boolean) -> Unit,
    onEditSailor: (TripCrewEntity) -> Unit,
    onDeleteSailor: (TripCrewEntity) -> Unit
) {
    val boatMember = crew.firstOrNull { it.role == TripCrewRole.BOAT }
    val captainMember = crew.firstOrNull { it.role == TripCrewRole.CAPTAIN }
    val sailors = crew.filter { it.role == TripCrewRole.SAILOR }

    var sailorName by remember { mutableStateOf("") }
    var sailorSharesText by remember { mutableStateOf("1") }
    var sailorAdvanceText by remember { mutableStateOf("") }
    var sailorDeductAdvance by remember { mutableStateOf(true) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (boatMember != null) {
            item(key = "boat_${boatMember.id}") {
                RoleShareEditorCard(
                    title = "القارب",
                    subtitle = "الافتراضي: 1.0 سهم (يمكن تعديله مثلاً إلى 1.5 أو 2.0)",
                    member = boatMember,
                    allowRename = false,
                    onUpdate = onUpdateMember
                )
            }
        }

        if (captainMember != null) {
            item(key = "captain_${captainMember.id}") {
                RoleShareEditorCard(
                    title = "الناخوذة",
                    subtitle = "الافتراضي: 1.5 سهم (قابل للتعديل)",
                    member = captainMember,
                    allowRename = true,
                    onUpdate = onUpdateMember
                )
            }
        }

        item(key = "add_sailor_form") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "إضافة بحّار (صياد) للرحلة",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold
                    )

                    OutlinedTextField(
                        value = sailorName,
                        onValueChange = { sailorName = it },
                        label = { Text("اسم البحّار") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = sailorSharesText,
                            onValueChange = { sailorSharesText = it },
                            label = { Text("الأسهم (افتراضي 1)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = sailorAdvanceText,
                            onValueChange = { sailorAdvanceText = it },
                            label = { Text("السلفة (اختياري)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf("0.5", "1", "1.5", "2").forEach { preset ->
                            FilterChip(
                                selected = sailorSharesText.trim() == preset,
                                onClick = { sailorSharesText = preset },
                                label = { Text("$preset سهم", style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (sailorDeductAdvance) {
                                    "خصم السلفة من حساب هذه الرحلة"
                                } else {
                                    "ترك السلفة (بدون خصم الآن)"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Switch(
                            checked = sailorDeductAdvance,
                            onCheckedChange = { sailorDeductAdvance = it }
                        )
                    }

                    Button(
                        onClick = {
                            val cleanName = sailorName.trim()
                            if (cleanName.isNotEmpty()) {
                                val shares = (parseArabicFriendlyDouble(sailorSharesText) ?: 1.0).coerceAtLeast(0.0)
                                val adv = (parseArabicFriendlyDouble(sailorAdvanceText) ?: 0.0).coerceAtLeast(0.0)
                                onAddSailor(cleanName, shares, adv, sailorDeductAdvance)
                                sailorName = ""
                                sailorSharesText = "1"
                                sailorAdvanceText = ""
                                sailorDeductAdvance = true
                            }
                        },
                        enabled = sailorName.trim().isNotEmpty(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 44.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("إضافة البحّار", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (sailors.isNotEmpty()) {
            item {
                Text(
                    text = "قائمة البحّارة (${sailors.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }

        items(sailors, key = { it.id }) { sailor ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = sailor.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = buildString {
                                    append("الأسهم: ${TripAccountingCalculator.formatShares(sailor.shares)}")
                                    if (sailor.advanceAmount > 0.0) {
                                        append(" · السلفة: ${TripAccountingCalculator.formatMoney(sailor.advanceAmount)}")
                                        append(if (sailor.deductAdvance) " (تُخصم)" else " (متروكة)")
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row {
                            IconButton(
                                onClick = { onEditSailor(sailor) },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = "تعديل", modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = { onDeleteSailor(sailor) },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = "حذف",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    if (sailor.advanceAmount > 0.0) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (sailor.deductAdvance) {
                                    "خصم السلفة من حساب هذه الرحلة"
                                } else {
                                    "ترك السلفة"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (sailor.deductAdvance) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                            )
                            Switch(
                                checked = sailor.deductAdvance,
                                onCheckedChange = { checked ->
                                    onUpdateMember(sailor.copy(deductAdvance = checked))
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RoleShareEditorCard(
    title: String,
    subtitle: String,
    member: TripCrewEntity,
    allowRename: Boolean,
    onUpdate: (TripCrewEntity) -> Unit
) {
    var nameText by remember(member.id, member.name) { mutableStateOf(member.name) }
    var shareText by remember(member.id, member.shares) {
        mutableStateOf(TripAccountingCalculator.formatShares(member.shares))
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp)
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
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "${TripAccountingCalculator.formatShares(member.shares)} سهم",
                    style = MaterialTheme.typography.titleSmall,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (allowRename) {
                OutlinedTextField(
                    value = nameText,
                    onValueChange = {
                        nameText = it
                        if (it.trim().isNotEmpty()) {
                            onUpdate(member.copy(name = it.trim()))
                        }
                    },
                    label = { Text("اسم الناخوذة") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(1.0, 1.5, 2.0, 2.5).forEach { preset ->
                    FilterChip(
                        selected = kotlin.math.abs(member.shares - preset) < 0.01,
                        onClick = {
                            shareText = TripAccountingCalculator.formatShares(preset)
                            onUpdate(member.copy(shares = preset))
                        },
                        label = {
                            Text(
                                "${TripAccountingCalculator.formatShares(preset)} سهم",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = shareText,
                    onValueChange = {
                        shareText = it
                        parseArabicFriendlyDouble(it)?.let { parsed ->
                            if (parsed >= 0.0) {
                                onUpdate(member.copy(shares = parsed))
                            }
                        }
                    },
                    label = { Text("سهم مخصص") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = {
                        val next = (member.shares - 0.5).coerceAtLeast(0.0)
                        shareText = TripAccountingCalculator.formatShares(next)
                        onUpdate(member.copy(shares = next))
                    }
                ) {
                    Text("-0.5", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = {
                        val next = member.shares + 0.5
                        shareText = TripAccountingCalculator.formatShares(next)
                        onUpdate(member.copy(shares = next))
                    }
                ) {
                    Text("+0.5", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExpensesTabContent(
    expenses: List<TripExpenseEntity>,
    totalExpenses: Double,
    onAddExpense: (category: TripExpenseCategory, title: String, amount: Double) -> Unit,
    onDeleteExpense: (TripExpenseEntity) -> Unit
) {
    var selectedCategory by remember { mutableStateOf(TripExpenseCategory.ICE) }
    var amountText by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "إضافة بند لخرج الرحلة (المصاريف)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TripExpenseCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = cat },
                                label = { Text(cat.labelAr, fontWeight = FontWeight.SemiBold) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = amountText,
                            onValueChange = { amountText = it },
                            label = { Text("المبلغ") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = noteText,
                            onValueChange = { noteText = it },
                            label = { Text("تفاصيل (اختياري)") },
                            singleLine = true,
                            modifier = Modifier.weight(1.25f)
                        )
                    }

                    val parsedAmount = parseArabicFriendlyDouble(amountText)
                    Button(
                        onClick = {
                            val amt = parsedAmount ?: 0.0
                            if (amt > 0.0) {
                                val finalTitle = noteText.trim().ifBlank { selectedCategory.labelAr }
                                onAddExpense(selectedCategory, finalTitle, amt)
                                amountText = ""
                                noteText = ""
                            }
                        },
                        enabled = parsedAmount != null && parsedAmount > 0.0,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 44.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("إضافة المصروف", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "بنود الخرج (${expenses.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "الإجمالي: ${TripAccountingCalculator.formatMoney(totalExpenses)}",
                    style = MaterialTheme.typography.titleSmall,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFFD97706)
                )
            }
        }

        if (expenses.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "لم تُضف أي مصاريف بعد (ثلج، بترول، زيت، طعم، مؤونة...).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }

        items(expenses, key = { it.id }) { expense ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = expense.category.labelAr,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (expense.title.isNotBlank() && expense.title != expense.category.labelAr) {
                            Text(
                                text = expense.title,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = TripAccountingCalculator.formatMoney(expense.amount),
                            style = MaterialTheme.typography.titleSmall,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.ExtraBold
                        )
                        IconButton(
                            onClick = { onDeleteExpense(expense) },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "حذف المصروف",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SalesTabContent(
    catches: List<TripCatchEntity>,
    totalSales: Double,
    onAddCatch: (fishName: String, qty: Double, unit: String, unitPrice: Double) -> Unit,
    onEditCatch: (TripCatchEntity) -> Unit,
    onDeleteCatch: (TripCatchEntity) -> Unit
) {
    val context = LocalContext.current
    var fishNameText by remember { mutableStateOf("") }
    var quantityText by remember { mutableStateOf("") }
    var unitLabel by remember { mutableStateOf("كجم") }
    var unitPriceText by remember { mutableStateOf("") }

    val availableSpecies = remember(catches) {
        val base = CustomFishSpeciesStore.getAllSelectableSpecies(context).toMutableList()
        for (c in catches) {
            val clean = c.fishName.trim()
            if (clean.isNotEmpty() && clean !in base) {
                base.add(clean)
            }
        }
        base.toList()
    }

    val parsedQty = parseArabicFriendlyDouble(quantityText)
    val parsedPrice = parseArabicFriendlyDouble(unitPriceText)
    val previewTotal = if (parsedQty != null && parsedPrice != null && parsedQty > 0.0 && parsedPrice >= 0.0) {
        parsedQty * parsedPrice
    } else {
        null
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "إضافة صنف لحصيلة الصيد (المبيعات)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        availableSpecies.forEach { species ->
                            FilterChip(
                                selected = fishNameText.trim() == species,
                                onClick = { fishNameText = species },
                                label = { Text(species, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = fishNameText,
                        onValueChange = { fishNameText = it },
                        label = { Text("اسم السمك") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = quantityText,
                            onValueChange = { quantityText = it },
                            label = { Text("الوزن / الكمية") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = unitPriceText,
                            onValueChange = { unitPriceText = it },
                            label = { Text("سعر الوحدة") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        COMMON_UNITS.forEach { unit ->
                            FilterChip(
                                selected = unitLabel == unit,
                                onClick = { unitLabel = unit },
                                label = { Text(unit, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }

                    if (previewTotal != null) {
                        Text(
                            text = "إجمالي الصنف: ${TripAccountingCalculator.formatMoney(previewTotal)}",
                            style = MaterialTheme.typography.titleSmall,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF059669)
                        )
                    }

                    Button(
                        onClick = {
                            val cleanFish = fishNameText.trim()
                            val q = parsedQty ?: 0.0
                            val p = parsedPrice ?: 0.0
                            if (cleanFish.isNotEmpty() && q > 0.0 && p >= 0.0) {
                                onAddCatch(cleanFish, q, unitLabel, p)
                                fishNameText = ""
                                quantityText = ""
                                unitPriceText = ""
                            }
                        },
                        enabled = fishNameText.trim().isNotEmpty() && parsedQty != null && parsedQty > 0.0 && parsedPrice != null && parsedPrice >= 0.0,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 44.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("إضافة للمبيعات", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "أصناف البيع (${catches.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "إجمالي البيع: ${TripAccountingCalculator.formatMoney(totalSales)}",
                    style = MaterialTheme.typography.titleSmall,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF059669)
                )
            }
        }

        if (catches.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "لم تُسجّل مبيعات صيد بعد. أضف نوع السمك والوزن وسعر الوحدة ليُحسب الإجمالي تلقائياً.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }

        items(catches, key = { it.id }) { item ->
            val lineTotal = item.quantityOrWeight * item.unitPrice
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.fishName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${TripAccountingCalculator.formatQuantity(item.quantityOrWeight)} ${item.unitLabel} × ${TripAccountingCalculator.formatMoney(item.unitPrice)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = TripAccountingCalculator.formatMoney(lineTotal),
                            style = MaterialTheme.typography.titleSmall,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF059669)
                        )
                        IconButton(
                            onClick = { onEditCatch(item) },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = "تعديل الصنف",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = { onDeleteCatch(item) },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "حذف الصنف",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
