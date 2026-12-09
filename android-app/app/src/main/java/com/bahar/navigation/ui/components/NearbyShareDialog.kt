package com.bahar.navigation.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bahar.navigation.data.local.WaypointCategory
import com.bahar.navigation.data.local.WaypointEntity
import com.bahar.navigation.location.MarineLocationFix
import com.bahar.navigation.nearby.MarineSharePacketType
import com.bahar.navigation.nearby.NearbyBoatShareManager
import com.bahar.navigation.nearby.PeerLinkState
import com.bahar.navigation.nearby.SharedMarinePacket

@Composable
fun NearbyShareDialog(
    nearbyManager: NearbyBoatShareManager,
    deviceId: String,
    currentFix: MarineLocationFix?,
    savedWaypoints: List<WaypointEntity>,
    preselectedWaypoint: WaypointEntity? = null,
    onNavigateToPacket: (SharedMarinePacket) -> Unit,
    onDismiss: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val state by nearbyManager.uiState.collectAsState()
    var boatName by remember { mutableStateOf("قارب-${deviceId.takeLast(4)}") }
    var hasPerms by remember { mutableStateOf(nearbyManager.hasAllPermissions()) }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasPerms = nearbyManager.hasAllPermissions()
        if (hasPerms) {
            nearbyManager.startBoatMesh(boatName)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "توصيل بقارب (بلوتوث / Wi-Fi Direct)",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Text(
                        text = "مشاركة فورية بين الهواتف في عرض البحر بدون شبكة أو إنترنت (مواقع صيد، تغطية اتصال، تحذيرات خطر، ونداء استغاثة SOS).",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                item {
                    OutlinedTextField(
                        value = boatName,
                        onValueChange = { boatName = it },
                        label = { Text("اسم القارب / الجهاز") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                item {
                    if (!hasPerms) {
                        Button(
                            onClick = { permLauncher.launch(nearbyManager.requiredPermissions()) },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text("منح صلاحيات البلوتوث والواي فاي المباشر", fontWeight = FontWeight.Bold, maxLines = 2)
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    nearbyManager.startBoatMesh(boatName)
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1.3f)
                                    .defaultMinSize(minHeight = 48.dp)
                            ) {
                                Text(
                                    text = if (state.isAdvertising || state.isDiscovering) {
                                        "إعادة البحث عن قوارب"
                                    } else {
                                        "تشغيل البحث والربط"
                                    },
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2
                                )
                            }

                            if (state.isAdvertising || state.isDiscovering || state.connectedCount > 0) {
                                OutlinedButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        nearbyManager.stopAll()
                                    },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(0.9f)
                                        .defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Text("إيقاف البحث", maxLines = 1)
                                }
                            }
                        }
                    }
                }

                item {
                    Text(
                        text = state.statusMessageAr,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    state.errorMessageAr?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (state.peers.isNotEmpty()) {
                    item {
                        Text("القوارب القريبة (${state.peers.size})", fontWeight = FontWeight.Bold)
                    }
                    items(state.peers, key = { it.endpointId }) { peer ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(peer.boatName, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = when (peer.state) {
                                            PeerLinkState.DISCOVERED -> "متاح للربط"
                                            PeerLinkState.CONNECTING -> "جاري الاتصال..."
                                            PeerLinkState.CONNECTED -> "متصل مباشرة ✓"
                                        },
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                if (peer.state == PeerLinkState.DISCOVERED) {
                                    Button(onClick = { nearbyManager.connectToPeer(peer.endpointId) }) {
                                        Text("اتصال")
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    HorizontalDivider()
                    Text("إرسال إلى القوارب المتصلة (${state.connectedCount})", fontWeight = FontWeight.Bold)
                }

                if (preselectedWaypoint != null) {
                    item {
                        val packetType = when (preselectedWaypoint.category) {
                            WaypointCategory.SHALLOW_SHOAL -> MarineSharePacketType.SHALLOW_SHOAL
                            WaypointCategory.HAZARD_REEF -> MarineSharePacketType.DANGER_WARNING
                            WaypointCategory.SIGNAL_COVERAGE -> MarineSharePacketType.SIGNAL_POINT
                            else -> MarineSharePacketType.FISHING_SPOT
                        }
                        Button(
                            enabled = state.connectedCount > 0,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                nearbyManager.sendPacketToConnectedBoats(
                                    SharedMarinePacket(
                                        type = packetType,
                                        senderBoat = boatName,
                                        title = preselectedWaypoint.name,
                                        latitude = preselectedWaypoint.latitude,
                                        longitude = preselectedWaypoint.longitude,
                                        notes = preselectedWaypoint.notes
                                    )
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("مشاركة النقطة المحددة: ${preselectedWaypoint.name}")
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            enabled = state.connectedCount > 0 && currentFix != null,
                            onClick = {
                                val fix = currentFix ?: return@Button
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                nearbyManager.sendPacketToConnectedBoats(
                                    SharedMarinePacket(
                                        type = MarineSharePacketType.FISHING_SPOT,
                                        senderBoat = boatName,
                                        title = "موقع صيد مشترك من $boatName",
                                        latitude = fix.latitude,
                                        longitude = fix.longitude
                                    )
                                )
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("مشاركة موقعي كصيد")
                        }

                        Button(
                            enabled = state.connectedCount > 0 && currentFix != null,
                            onClick = {
                                val fix = currentFix ?: return@Button
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                nearbyManager.sendPacketToConnectedBoats(
                                    SharedMarinePacket(
                                        type = MarineSharePacketType.DANGER_WARNING,
                                        senderBoat = boatName,
                                        title = "تحذير شعاب/خطر من $boatName",
                                        latitude = fix.latitude,
                                        longitude = fix.longitude
                                    )
                                )
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("تحذير خطر")
                        }
                    }
                }

                item {
                    Button(
                        enabled = state.connectedCount > 0 && currentFix != null,
                        onClick = {
                            val fix = currentFix ?: return@Button
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            nearbyManager.sendPacketToConnectedBoats(
                                SharedMarinePacket(
                                    type = MarineSharePacketType.SOS_DISTRESS,
                                    senderBoat = boatName,
                                    title = "نداء استغاثة عاجل SOS من $boatName",
                                    latitude = fix.latitude,
                                    longitude = fix.longitude,
                                    notes = "السرعة ${"%.1f".format(fix.speedKnots)} عقدة"
                                )
                            )
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("إرسال نداء استغاثة عاجل (SOS) بالإحداثيات", fontWeight = FontWeight.Bold, maxLines = 2)
                    }
                }

                val shareableSaved = savedWaypoints.take(3)
                if (shareableSaved.isNotEmpty()) {
                    items(shareableSaved, key = { it.id }) { wp ->
                        OutlinedButton(
                            enabled = state.connectedCount > 0,
                            onClick = {
                                val type = when (wp.category) {
                                    WaypointCategory.SHALLOW_SHOAL -> MarineSharePacketType.SHALLOW_SHOAL
                                    WaypointCategory.HAZARD_REEF -> MarineSharePacketType.DANGER_WARNING
                                    WaypointCategory.SIGNAL_COVERAGE -> MarineSharePacketType.SIGNAL_POINT
                                    else -> MarineSharePacketType.FISHING_SPOT
                                }
                                nearbyManager.sendPacketToConnectedBoats(
                                    SharedMarinePacket(
                                        type = type,
                                        senderBoat = boatName,
                                        title = wp.name,
                                        latitude = wp.latitude,
                                        longitude = wp.longitude,
                                        notes = wp.notes
                                    )
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("إرسال المحفوظ: ${wp.name}")
                        }
                    }
                }

                if (state.receivedPackets.isNotEmpty()) {
                    item {
                        HorizontalDivider()
                        Text("نقاط وتنبيهات مستلمة (${state.receivedPackets.size})", fontWeight = FontWeight.Bold)
                    }
                    items(state.receivedPackets, key = { "${it.id}_${it.sentAtEpochMs}" }) { pkt ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    color = if (pkt.type == MarineSharePacketType.SOS_DISTRESS) {
                                        MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                                    } else {
                                        MaterialTheme.colorScheme.surface
                                    },
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(pkt.title, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "${pkt.type.labelAr} · ${"%.4f".format(pkt.latitude)}, ${"%.4f".format(pkt.longitude)}",
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Button(onClick = { onNavigateToPacket(pkt) }) {
                                Text("بوصلة")
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("إغلاق")
            }
        }
    )
}
