package com.bahar.navigation.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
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
import com.bahar.navigation.data.local.CatchAbundance
import com.bahar.navigation.data.local.FishingLogEntity
import com.bahar.navigation.data.local.TrackEntity
import com.bahar.navigation.data.local.TrackPointEntity
import com.bahar.navigation.location.MarineNavigationMath
import com.bahar.navigation.location.OfflineGpsEngine
import com.bahar.navigation.ui.components.BaharIcons
import com.bahar.navigation.ui.components.PendingTraderInvoiceAlertCard
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class PastTripRecord(
    val uiKey: String,
    val logId: Long?,
    val trackId: Long?,
    val title: String,
    val timestampMs: Long,
    val durationMs: Long,
    val distanceMeters: Double,
    val fishSpecies: String,
    val methodLabel: String,
    val abundance: CatchAbundance?,
    val abundanceLabel: String,
    val latitude: Double,
    val longitude: Double,
    val windKnots: Double?,
    val waveMeters: Double?,
    val tideLabel: String?,
    val trackPoints: List<TrackPointEntity>
) {
    val distanceNm: Double
        get() = distanceMeters / MarineNavigationMath.METERS_PER_NAUTICAL_MILE
}

fun buildPastTripRecords(
    fishingLogs: List<FishingLogEntity>,
    tracks: List<TrackEntity>,
    trackPoints: List<TrackPointEntity>
): List<PastTripRecord> {
    val trackById = tracks.associateBy { it.id }
    val pointsByTrack = trackPoints.groupBy { it.trackId }
    val linkedTrackIds = fishingLogs.mapNotNull { it.trackId }.toSet()

    val result = mutableListOf<PastTripRecord>()

    for (log in fishingLogs) {
        val linkedTrack = log.trackId?.let { trackById[it] }
        val pts = log.trackId?.let { pointsByTrack[it] }.orEmpty()
        val resolvedDurationMs = when {
            log.durationMs > 0L -> log.durationMs
            linkedTrack != null -> {
                val endMs = linkedTrack.endedAtEpochMs ?: linkedTrack.startedAtEpochMs
                (endMs - linkedTrack.startedAtEpochMs).coerceAtLeast(0L)
            }
            else -> 0L
        }
        val resolvedDistanceM = when {
            log.distanceMeters > 0.0 -> log.distanceMeters
            linkedTrack != null && linkedTrack.distanceMeters > 0.0 -> linkedTrack.distanceMeters
            pts.size >= 2 -> computePathDistanceMeters(pts)
            else -> 0.0
        }
        val resolvedLat = if (log.latitude != 0.0 || log.longitude != 0.0) {
            log.latitude
        } else {
            pts.firstOrNull()?.latitude ?: 0.0
        }
        val resolvedLon = if (log.latitude != 0.0 || log.longitude != 0.0) {
            log.longitude
        } else {
            pts.firstOrNull()?.longitude ?: 0.0
        }

        result.add(
            PastTripRecord(
                uiKey = "log_${log.id}",
                logId = log.id,
                trackId = log.trackId,
                title = log.spotName.ifBlank { "رحلة صيد (${log.fishSpecies})" },
                timestampMs = log.timestampMs,
                durationMs = resolvedDurationMs,
                distanceMeters = resolvedDistanceM,
                fishSpecies = log.fishSpecies.ifBlank { "صيد متنوع" },
                methodLabel = log.method.labelAr,
                abundance = log.abundance,
                abundanceLabel = log.abundance.labelAr,
                latitude = resolvedLat,
                longitude = resolvedLon,
                windKnots = log.windKnots,
                waveMeters = log.waveMeters,
                tideLabel = log.tideLabel.takeIf { it.isNotBlank() },
                trackPoints = pts
            )
        )
    }

    for (track in tracks) {
        if (track.isActive || track.id in linkedTrackIds) continue
        val pts = pointsByTrack[track.id].orEmpty()
        val endMs = track.endedAtEpochMs ?: track.startedAtEpochMs
        val durationMs = (endMs - track.startedAtEpochMs).coerceAtLeast(0L)
        val distanceM = if (track.distanceMeters > 0.0) {
            track.distanceMeters
        } else {
            computePathDistanceMeters(pts)
        }
        val anchorPt = pts.firstOrNull()
        val inferredSpecies = track.title.removePrefix("رحلة ").trim().ifBlank { "غير محدد" }

        result.add(
            PastTripRecord(
                uiKey = "trk_${track.id}",
                logId = null,
                trackId = track.id,
                title = track.title.ifBlank { "مسار رحلة #${track.id}" },
                timestampMs = track.startedAtEpochMs,
                durationMs = durationMs,
                distanceMeters = distanceM,
                fishSpecies = inferredSpecies,
                methodLabel = "مسار GPS مسجل",
                abundance = null,
                abundanceLabel = "غير مقيّم",
                latitude = anchorPt?.latitude ?: 0.0,
                longitude = anchorPt?.longitude ?: 0.0,
                windKnots = null,
                waveMeters = null,
                tideLabel = null,
                trackPoints = pts
            )
        )
    }

    return result.sortedByDescending { it.timestampMs }
}

private fun computePathDistanceMeters(points: List<TrackPointEntity>): Double {
    if (points.size < 2) return 0.0
    var sum = 0.0
    for (i in 0 until points.size - 1) {
        sum += OfflineGpsEngine.distanceMeters(
            points[i].latitude,
            points[i].longitude,
            points[i + 1].latitude,
            points[i + 1].longitude
        )
    }
    return sum
}

private fun formatTripDateTimeAr(timestampMs: Long): String {
    val fmt = SimpleDateFormat("yyyy/MM/dd · hh:mm a", Locale("ar"))
    return fmt.format(Date(timestampMs))
}

private fun formatDurationArabic(durationMs: Long): String {
    if (durationMs <= 0L) return "غير مسجلة"
    val totalMinutes = (durationMs / 60_000L).coerceAtLeast(1L)
    val hours = totalMinutes / 60L
    val mins = totalMinutes % 60L
    return when {
        hours > 0L && mins > 0L -> "$hours س و $mins د"
        hours > 0L -> "$hours ساعة"
        else -> "$mins دقيقة"
    }
}

@Composable
fun PastTripsScreen(
    trips: List<PastTripRecord>,
    accountingByTripKey: Map<String, TripAccountingQuickInfo> = emptyMap(),
    standaloneAccountings: List<TripAccountingQuickInfo> = emptyList(),
    pendingInvoices: List<PendingTraderInvoice> = emptyList(),
    onImportPendingInvoice: (PendingTraderInvoice) -> Unit = {},
    onOpenTripAccounting: (PastTripRecord) -> Unit = {},
    onOpenAccountingById: (Long) -> Unit = {},
    onCreateNewAccounting: () -> Unit = {},
    onDeleteAccounting: (Long) -> Unit = {},
    onViewOnMap: (PastTripRecord) -> Unit,
    onShareTripGpx: (PastTripRecord) -> Unit,
    onDeleteTrip: (PastTripRecord) -> Unit,
    onStartNewTrip: () -> Unit,
    onQuickLogCatch: () -> Unit
) {
    var pendingDeleteTrip by remember { mutableStateOf<PastTripRecord?>(null) }
    var pendingDeleteAccounting by remember { mutableStateOf<TripAccountingQuickInfo?>(null) }

    val totalDistanceNm = remember(trips) {
        trips.sumOf { it.distanceNm }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (pendingInvoices.isNotEmpty()) {
            items(pendingInvoices, key = { "inv_${it.firestoreDocId}" }) { inv ->
                PendingTraderInvoiceAlertCard(
                    invoice = inv,
                    onImportClick = { onImportPendingInvoice(inv) }
                )
            }
        }

        item {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "كشف رحلاتي السابقة (${trips.size})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "إجمالي المسافة المسجلة: ${String.format(Locale.US, "%.2f", totalDistanceNm)} ميل بحري",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onStartNewTrip,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 44.dp)
                        ) {
                            Text("بدء رحلة صيد", fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        Button(
                            onClick = onQuickLogCatch,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("تسجيل رحلة", fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }

                    OutlinedButton(
                        onClick = onCreateNewAccounting,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 44.dp)
                    ) {
                        Text(
                            text = "📒 فتح دفتر حساب رحلة جديدة (المبيعات والخرج والطاقم)",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        if (standaloneAccountings.isNotEmpty()) {
            item {
                Text(
                    text = "دفاتر حسابات محفوظة / رحلة حالية (${standaloneAccountings.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
            items(standaloneAccountings, key = { "acc_${it.accountingId}" }) { accInfo ->
                val isDeficit = accInfo.totalExpenses > accInfo.totalSales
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
                                    text = accInfo.tripTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${formatTripDateTimeAr(accInfo.updatedAtMs)} · الطاقم ${accInfo.crewCount} (${TripAccountingCalculator.formatShares(accInfo.totalShares)} سهم)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "الصافي: ${TripAccountingCalculator.formatMoney(accInfo.netProfit)}",
                                style = MaterialTheme.typography.labelLarge,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (isDeficit) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "المبيعات: ${TripAccountingCalculator.formatMoney(accInfo.totalSales)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF059669),
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "الخرج: ${TripAccountingCalculator.formatMoney(accInfo.totalExpenses)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFD97706),
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { onOpenAccountingById(accInfo.accountingId) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 40.dp)
                            ) {
                                Text("فتح الدفتر والحسابات", fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { pendingDeleteAccounting = accInfo },
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier.defaultMinSize(minHeight = 40.dp)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "حذف الدفتر", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }

        if (trips.isEmpty() && standaloneAccountings.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "لا توجد رحلات صيد مسجلة بعد",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "عند بدء رحلة صيد أو إيقاف تسجيل المسار وتقييم الحصيلة، سيتم حفظ كل رحلة هنا تلقائياً مع مدتها ومسافتها بالميل البحري ونوع الصيد والوفرة، كما يمكنك فتح دفتر حساب الرحلة مباشرة.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        items(trips, key = { it.uiKey }) { trip ->
            val badgeBg = when (trip.abundance) {
                CatchAbundance.EXCELLENT -> Color(0xFF10B981).copy(alpha = 0.16f)
                CatchAbundance.MEDIUM -> Color(0xFFF59E0B).copy(alpha = 0.18f)
                CatchAbundance.POOR -> Color(0xFFEF4444).copy(alpha = 0.16f)
                null -> MaterialTheme.colorScheme.secondaryContainer
            }
            val badgeFg = when (trip.abundance) {
                CatchAbundance.EXCELLENT -> Color(0xFF047857)
                CatchAbundance.MEDIUM -> Color(0xFFB45309)
                CatchAbundance.POOR -> Color(0xFFB91C1C)
                null -> MaterialTheme.colorScheme.onSecondaryContainer
            }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = trip.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = formatTripDateTimeAr(trip.timestampMs),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        Surface(
                            color = badgeBg,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = "الوفرة: ${trip.abundanceLabel}",
                                color = badgeFg,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(12.dp),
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
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "مدة الرحلة",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = formatDurationArabic(trip.durationMs),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    horizontalAlignment = Alignment.End
                                ) {
                                    Text(
                                        text = "المسافة المقطوعة",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "${String.format(Locale.US, "%.2f", trip.distanceNm)} NM",
                                        fontFamily = FontFamily.Monospace,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }

                            HorizontalDivider()

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "السمك والطريقة: ${trip.fishSpecies} · ${trip.methodLabel}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                if (trip.trackPoints.isNotEmpty()) {
                                    Text(
                                        text = "${trip.trackPoints.size} نقطة مسار",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            if (trip.windKnots != null && trip.waveMeters != null) {
                                Text(
                                    text = "الظروف: رياح ${String.format(Locale.US, "%.0f", trip.windKnots)} عقدة · موج ${String.format(Locale.US, "%.1f", trip.waveMeters)} م" +
                                        (trip.tideLabel?.let { " · $it" } ?: ""),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    val tripAccounting = accountingByTripKey[trip.uiKey]
                    if (tripAccounting != null) {
                        val isDeficit = tripAccounting.totalExpenses > tripAccounting.totalSales
                        Surface(
                            color = if (isDeficit) {
                                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "بيع: ${TripAccountingCalculator.formatMoney(tripAccounting.totalSales)} · خرج: ${TripAccountingCalculator.formatMoney(tripAccounting.totalExpenses)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "الصافي: ${TripAccountingCalculator.formatMoney(tripAccounting.netProfit)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (isDeficit) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onOpenTripAccounting(trip) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 46.dp)
                        ) {
                            Text(
                                text = if (tripAccounting != null) "📒 دفتر الحساب" else "📒 حساب الرحلة",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Button(
                            onClick = { onViewOnMap(trip) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1.1f)
                                .defaultMinSize(minHeight = 46.dp)
                        ) {
                            Icon(
                                imageVector = BaharIcons.MapNav,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "الخريطة",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onShareTripGpx(trip) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 44.dp)
                        ) {
                            Icon(
                                imageVector = BaharIcons.Share,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "مشاركة (GPX)",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }

                        OutlinedButton(
                            onClick = { pendingDeleteTrip = trip },
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(0.75f)
                                .defaultMinSize(minHeight = 44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "حذف",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }

    pendingDeleteTrip?.let { tripToDelete ->
        AlertDialog(
            onDismissRequest = { pendingDeleteTrip = null },
            title = {
                Text("حذف سجل الرحلة؟", fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    "سيتم حذف رحلة \"${tripToDelete.title}\" وسجلها من جهازك نهائياً."
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    onClick = {
                        pendingDeleteTrip = null
                        onDeleteTrip(tripToDelete)
                    }
                ) {
                    Text("حذف نهائي", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteTrip = null }) {
                    Text("إلغاء")
                }
            }
        )
    }

    pendingDeleteAccounting?.let { accToDelete ->
        AlertDialog(
            onDismissRequest = { pendingDeleteAccounting = null },
            title = { Text("حذف دفتر الحساب؟", fontWeight = FontWeight.Bold) },
            text = { Text("سيتم حذف دفتر \"${accToDelete.tripTitle}\" وكامل بنوده من جهازك نهائياً.") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    onClick = {
                        pendingDeleteAccounting = null
                        onDeleteAccounting(accToDelete.accountingId)
                    }
                ) {
                    Text("حذف نهائي", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteAccounting = null }) {
                    Text("إلغاء")
                }
            }
        )
    }
}
