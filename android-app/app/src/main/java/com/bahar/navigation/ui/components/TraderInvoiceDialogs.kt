package com.bahar.navigation.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bahar.navigation.data.PendingTraderInvoice
import com.bahar.navigation.data.TripAccountingCalculator
import com.bahar.navigation.data.TripAccountingQuickInfo
import com.bahar.navigation.ui.screens.PastTripRecord
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PendingTraderInvoiceAlertCard(
    invoice: PendingTraderInvoice,
    onImportClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val itemsSummary = remember(invoice) {
        invoice.items.joinToString(" • ") { item ->
            "${item.fishName} (${TripAccountingCalculator.formatQuantity(item.weight)} كجم)"
        }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFFFFFBEB)
        ),
        border = BorderStroke(1.5.dp, Color(0xFFD97706))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = Color(0xFFD97706),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "فاتورة تاجر جديدة",
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Text(
                    text = "${invoice.items.size} أصناف",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF92400E),
                    fontWeight = FontWeight.Bold
                )
            }

            Text(
                text = "وصلتك فاتورة بيع (#${invoice.invoiceId}) من التاجر: ${invoice.traderName} بمبلغ ${TripAccountingCalculator.formatMoney(invoice.totalAmount)}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFF78350F)
            )

            if (itemsSummary.isNotBlank()) {
                Text(
                    text = itemsSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF92400E),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Button(
                onClick = onImportClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF047857),
                    contentColor = Color.White
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 44.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "إدراج في حساب الرحلة",
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}

@Composable
fun ImportTraderInvoiceTargetDialog(
    invoice: PendingTraderInvoice,
    pastTrips: List<PastTripRecord>,
    standaloneAccountings: List<TripAccountingQuickInfo>,
    isBusy: Boolean = false,
    onInsertIntoActiveTrip: () -> Unit,
    onInsertIntoPastTrip: (PastTripRecord) -> Unit,
    onInsertIntoExistingAccounting: (Long) -> Unit,
    onCreateNewTripAccounting: () -> Unit,
    onDismiss: () -> Unit
) {
    var showPastTripsPicker by remember { mutableStateOf(false) }
    val hasPastChoices = pastTrips.isNotEmpty() || standaloneAccountings.isNotEmpty()
    val dateFmt = remember { SimpleDateFormat("yyyy/MM/dd", Locale("ar")) }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "إدراج الفاتورة #${invoice.invoiceId}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "التاجر: ${invoice.traderName} • الإجمالي: ${TripAccountingCalculator.formatMoney(invoice.totalAmount)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            if (!showPastTripsPicker) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "اختر الرحلة التي تريد إدراج أصناف هذه الفاتورة (${invoice.items.size} أصناف) في مبيعاتها:",
                        style = MaterialTheme.typography.bodySmall
                    )

                    Button(
                        onClick = onInsertIntoActiveTrip,
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 46.dp)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("1. إدراج في الرحلة الحالية", fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = { showPastTripsPicker = true },
                        enabled = !isBusy && hasPastChoices,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 46.dp)
                    ) {
                        Text(
                            text = if (hasPastChoices) {
                                "2. اختيار من رحلاتي السابقة (${pastTrips.size + standaloneAccountings.size})"
                            } else {
                                "2. اختيار من رحلاتي السابقة (لا توجد رحلات)"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedButton(
                        onClick = onCreateNewTripAccounting,
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 46.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("3. إنشاء رحلة جديدة وإدراجها", fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "اختر الرحلة أو الدفتر:",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        TextButton(onClick = { showPastTripsPicker = false }, enabled = !isBusy) {
                            Text("رجوع")
                        }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 280.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(standaloneAccountings, key = { "acc_${it.accountingId}" }) { acc ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !isBusy) {
                                        onInsertIntoExistingAccounting(acc.accountingId)
                                    }
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = acc.tripTitle,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "دفتر محفوظ • ${dateFmt.format(Date(acc.updatedAtMs))} • مبيعات حالية: ${TripAccountingCalculator.formatMoney(acc.totalSales)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        if (standaloneAccountings.isNotEmpty() && pastTrips.isNotEmpty()) {
                            item { HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp)) }
                        }

                        items(pastTrips, key = { it.uiKey }) { trip ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !isBusy) {
                                        onInsertIntoPastTrip(trip)
                                    }
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = trip.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${dateFmt.format(Date(trip.timestampMs))} • ${trip.fishSpecies}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isBusy) {
                Text("إلغاء")
            }
        }
    )
}
