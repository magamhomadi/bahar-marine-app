package com.bahar.navigation.data

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.bahar.navigation.data.local.TripAccountingEntity
import com.bahar.navigation.data.local.TripCatchEntity
import com.bahar.navigation.data.local.TripCrewEntity
import com.bahar.navigation.data.local.TripCrewRole
import com.bahar.navigation.data.local.TripExpenseEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

data class TripCrewSettlement(
    val member: TripCrewEntity,
    val grossShareAmount: Double,
    val deductedAdvance: Double,
    val netPayable: Double
)

data class TripAccountingSummary(
    val totalSales: Double,
    val totalExpenses: Double,
    val netProfit: Double,
    val totalShares: Double,
    val shareValue: Double,
    val isDeficit: Boolean,
    val deficitAmount: Double,
    val settlements: List<TripCrewSettlement>
)

data class TripAccountingQuickInfo(
    val accountingId: Long,
    val linkedTripKey: String,
    val tripTitle: String,
    val updatedAtMs: Long,
    val totalSales: Double,
    val totalExpenses: Double,
    val netProfit: Double,
    val crewCount: Int,
    val totalShares: Double
)

object TripAccountingCalculator {

    fun computeSummary(
        crew: List<TripCrewEntity>,
        expenses: List<TripExpenseEntity>,
        catches: List<TripCatchEntity>
    ): TripAccountingSummary {
        val totalSales = catches.sumOf { (it.quantityOrWeight * it.unitPrice).coerceAtLeast(0.0) }
        val totalExpenses = expenses.sumOf { it.amount.coerceAtLeast(0.0) }
        val netProfit = totalSales - totalExpenses
        val isDeficit = totalExpenses > totalSales
        val deficitAmount = if (isDeficit) totalExpenses - totalSales else 0.0
        val totalShares = crew.sumOf { it.shares.coerceAtLeast(0.0) }
        val shareValue = if (totalShares > 0.0) netProfit / totalShares else 0.0

        val orderedCrew = crew.sortedWith(
            compareBy<TripCrewEntity>(
                { roleSortOrder(it.role) },
                { it.createdAtMs },
                { it.id }
            )
        )

        val settlements = orderedCrew.map { member ->
            val cleanShares = member.shares.coerceAtLeast(0.0)
            val gross = cleanShares * shareValue
            val deducted = if (member.role == TripCrewRole.SAILOR && member.deductAdvance) {
                member.advanceAmount.coerceAtLeast(0.0)
            } else {
                0.0
            }
            val net = gross - deducted
            TripCrewSettlement(
                member = member,
                grossShareAmount = gross,
                deductedAdvance = deducted,
                netPayable = net
            )
        }

        return TripAccountingSummary(
            totalSales = totalSales,
            totalExpenses = totalExpenses,
            netProfit = netProfit,
            totalShares = totalShares,
            shareValue = shareValue,
            isDeficit = isDeficit,
            deficitAmount = deficitAmount,
            settlements = settlements
        )
    }

    private fun roleSortOrder(role: TripCrewRole): Int = when (role) {
        TripCrewRole.BOAT -> 0
        TripCrewRole.CAPTAIN -> 1
        TripCrewRole.SAILOR -> 2
    }

    fun formatMoney(value: Double): String {
        val roundedTwo = kotlin.math.round(value * 100.0) / 100.0
        val sign = if (roundedTwo < 0.0) "-" else ""
        val absVal = abs(roundedTwo)
        val isWhole = abs(absVal - kotlin.math.round(absVal)) < 0.005
        val formatted = if (isWhole) {
            String.format(Locale.US, "%,.0f", absVal)
        } else {
            String.format(Locale.US, "%,.2f", absVal)
        }
        return "$sign$formatted"
    }

    fun formatShares(shares: Double): String {
        val rounded = kotlin.math.round(shares * 100.0) / 100.0
        val isWhole = abs(rounded - kotlin.math.round(rounded)) < 0.005
        return if (isWhole) {
            String.format(Locale.US, "%.0f", rounded)
        } else {
            String.format(Locale.US, "%.2f", rounded).trimEnd('0').trimEnd('.')
        }
    }

    fun formatQuantity(qty: Double): String {
        val rounded = kotlin.math.round(qty * 100.0) / 100.0
        val isWhole = abs(rounded - kotlin.math.round(rounded)) < 0.005
        return if (isWhole) {
            String.format(Locale.US, "%.0f", rounded)
        } else {
            String.format(Locale.US, "%.2f", rounded).trimEnd('0').trimEnd('.')
        }
    }

    private fun formatDateAr(timestampMs: Long): String {
        return SimpleDateFormat("yyyy/MM/dd · hh:mm a", Locale("ar")).format(Date(timestampMs))
    }

    fun buildFullLedgerText(
        accounting: TripAccountingEntity,
        expenses: List<TripExpenseEntity>,
        catches: List<TripCatchEntity>,
        summary: TripAccountingSummary
    ): String {
        val sb = StringBuilder()
        sb.append("📒 كشف حساب رحلة الصيد (تطبيق بحّار)\n")
        sb.append("الرحلة: ").append(accounting.tripTitle).append("\n")
        sb.append("التاريخ: ").append(formatDateAr(accounting.updatedAtMs)).append("\n")
        sb.append("━━━━━━━━━━━━━━━━━━━━\n")

        sb.append("🐟 حصيلة الصيد (المبيعات):\n")
        if (catches.isEmpty()) {
            sb.append("• لا توجد مبيعات مسجلة\n")
        } else {
            catches.forEach { c ->
                val lineTotal = c.quantityOrWeight * c.unitPrice
                sb.append("• ")
                    .append(c.fishName)
                    .append(": ")
                    .append(formatQuantity(c.quantityOrWeight))
                    .append(" ")
                    .append(c.unitLabel)
                    .append(" × ")
                    .append(formatMoney(c.unitPrice))
                    .append(" = ")
                    .append(formatMoney(lineTotal))
                    .append("\n")
            }
        }
        sb.append("إجمالي المبيعات: ").append(formatMoney(summary.totalSales)).append("\n\n")

        sb.append("🧾 خرج الرحلة (المصاريف):\n")
        if (expenses.isEmpty()) {
            sb.append("• لا توجد مصاريف مسجلة\n")
        } else {
            expenses.forEach { e ->
                val label = if (e.title.isNotBlank() && e.title != e.category.labelAr) {
                    "${e.category.labelAr} (${e.title})"
                } else {
                    e.category.labelAr
                }
                sb.append("• ").append(label).append(": ").append(formatMoney(e.amount)).append("\n")
            }
        }
        sb.append("إجمالي الخرج: ").append(formatMoney(summary.totalExpenses)).append("\n\n")

        sb.append("💰 الخلاصة:\n")
        sb.append("الصافي (المبيعات - الخرج): ").append(formatMoney(summary.netProfit)).append("\n")
        if (summary.isDeficit) {
            sb.append("⚠️ تنبيه: الخرج أكبر من المبيعات بعجز ")
                .append(formatMoney(summary.deficitAmount))
                .append("\n")
        }
        sb.append("مجموع الأسهم: ").append(formatShares(summary.totalShares)).append(" سهم\n")
        sb.append("قيمة السهم الواحد: ").append(formatMoney(summary.shareValue)).append("\n")
        sb.append("━━━━━━━━━━━━━━━━━━━━\n")

        sb.append("👥 توزيع الأنصبة والحسابات:\n")
        summary.settlements.forEach { st ->
            val m = st.member
            val rolePrefix = when (m.role) {
                TripCrewRole.BOAT -> "🚤 القارب"
                TripCrewRole.CAPTAIN -> "🧭 الناخوذة (${m.name})"
                TripCrewRole.SAILOR -> "🎣 ${m.name}"
            }
            sb.append("• ").append(rolePrefix)
                .append(" [").append(formatShares(m.shares)).append(" سهم]: ")
                .append(formatMoney(st.grossShareAmount))
            if (m.role == TripCrewRole.SAILOR && m.advanceAmount > 0.0) {
                if (m.deductAdvance) {
                    sb.append(" | خصم سلفة: -").append(formatMoney(st.deductedAdvance))
                        .append(" | المستحق: ").append(formatMoney(st.netPayable))
                } else {
                    sb.append(" | سلفة متروكة (").append(formatMoney(m.advanceAmount))
                        .append(") | المستحق: ").append(formatMoney(st.netPayable))
                }
            }
            sb.append("\n")
        }
        return sb.toString().trimEnd()
    }

    fun buildSailorStatementText(
        accounting: TripAccountingEntity,
        settlement: TripCrewSettlement,
        summary: TripAccountingSummary
    ): String {
        val m = settlement.member
        val sb = StringBuilder()
        sb.append("السلام عليكم ").append(m.name).append("،\n")
        sb.append("تفاصيل حسابك في رحلة: ").append(accounting.tripTitle).append("\n")
        sb.append("التاريخ: ").append(formatDateAr(accounting.updatedAtMs)).append("\n")
        sb.append("━━━━━━━━━━━━━━━━\n")
        sb.append("• إجمالي المبيعات: ").append(formatMoney(summary.totalSales)).append("\n")
        sb.append("• إجمالي الخرج: ").append(formatMoney(summary.totalExpenses)).append("\n")
        sb.append("• الصافي: ").append(formatMoney(summary.netProfit)).append("\n")
        if (summary.isDeficit) {
            sb.append("⚠️ تنبيه: الخرج تجاوز المبيعات بعجز ")
                .append(formatMoney(summary.deficitAmount))
                .append("\n")
        }
        sb.append("• مجموع الأسهم: ").append(formatShares(summary.totalShares)).append(" سهم\n")
        sb.append("• قيمة السهم الواحد: ").append(formatMoney(summary.shareValue)).append("\n")
        sb.append("• نصيبك (").append(formatShares(m.shares)).append(" سهم): ")
            .append(formatMoney(settlement.grossShareAmount)).append("\n")

        if (m.advanceAmount > 0.0) {
            if (m.deductAdvance) {
                sb.append("• السلفة المخصومة: -").append(formatMoney(settlement.deductedAdvance)).append("\n")
            } else {
                sb.append("• السلفة: متروكة بدون خصم (")
                    .append(formatMoney(m.advanceAmount))
                    .append(")\n")
            }
        } else {
            sb.append("• السلفة: لا توجد\n")
        }

        sb.append("━━━━━━━━━━━━━━━━\n")
        sb.append("✅ المبلغ المستحق لك يدوياً: ")
            .append(formatMoney(settlement.netPayable))
        return sb.toString()
    }

    fun shareTextViaWhatsAppOrChooser(
        context: Context,
        text: String,
        chooserTitle: String,
        preferWhatsApp: Boolean
    ): Boolean {
        val baseIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        if (preferWhatsApp) {
            val waPkg = resolveWhatsAppPackage(context)
            if (waPkg != null) {
                val waIntent = Intent(baseIntent).setPackage(waPkg)
                if (runCatching { context.startActivity(waIntent) }.isSuccess) {
                    return true
                }
            }
        }
        val chooser = Intent.createChooser(baseIntent, chooserTitle).apply {
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        return runCatching { context.startActivity(chooser) }.isSuccess
    }

    fun shareTextViaSms(context: Context, message: String): Boolean {
        val smsIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")).apply {
            putExtra("sms_body", message)
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        return runCatching { context.startActivity(smsIntent) }.isSuccess
    }

    private fun resolveWhatsAppPackage(context: Context): String? {
        val candidates = listOf("com.whatsapp", "com.whatsapp.w4b")
        val pm = context.packageManager
        for (pkg in candidates) {
            val checkIntent = Intent(Intent.ACTION_SEND).setPackage(pkg).setType("text/plain")
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.resolveActivity(checkIntent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.resolveActivity(checkIntent, 0)
            }
            if (resolved != null) {
                return pkg
            }
        }
        return null
    }
}
