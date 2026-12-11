package com.bahar.navigation.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.bahar.navigation.data.local.WaypointCategory
import com.bahar.navigation.data.local.WaypointEntity
import com.bahar.navigation.location.MarineLocationFix
import com.bahar.navigation.nearby.BoatChatMessage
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
    val context = LocalContext.current
    val state by nearbyManager.uiState.collectAsState()
    var boatName by remember { mutableStateOf("قارب-${deviceId.takeLast(4)}") }
    var hasPerms by remember { mutableStateOf(nearbyManager.hasAllPermissions()) }
    var hasAudioPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    var selectedTab by remember {
        mutableIntStateOf(if (preselectedWaypoint != null) 1 else 0)
    }
    var chatInputText by remember { mutableStateOf("") }
    val chatListState = rememberLazyListState()

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasPerms = nearbyManager.hasAllPermissions()
        hasAudioPerm = nearbyManager.hasAudioPermission()
        if (hasPerms) {
            nearbyManager.startBoatMesh(boatName)
        }
    }

    val audioPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasAudioPerm = granted
        if (granted) {
            nearbyManager.startVoiceRecording()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            nearbyManager.releaseAudio()
        }
    }

    LaunchedEffect(state.chatMessages.size) {
        if (state.chatMessages.isNotEmpty()) {
            chatListState.animateScrollToItem(state.chatMessages.size - 1)
        }
    }

    AlertDialog(
        onDismissRequest = {
            nearbyManager.releaseAudio()
            onDismiss()
        },
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "توصيل بقارب (Nearby)",
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (state.connectedCount > 0) {
                    Surface(
                        color = Color(0xFF16A34A),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "متصل (${state.connectedCount})",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Text(
                        text = "اتصال مباشر بين الهواتف في عرض البحر بدون إنترنت أو شبكة (دردشة نصية، لاسلكي صوتي، إحداثيات صيد، واستغاثة SOS).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
                            Text("منح صلاحيات الاتصال المباشر والميكروفون", fontWeight = FontWeight.Bold, maxLines = 2)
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
                                    .defaultMinSize(minHeight = 46.dp)
                            ) {
                                Text(
                                    text = if (state.isAdvertising || state.isDiscovering) {
                                        "إعادة البحث عن قوارب"
                                    } else {
                                        "تشغيل البحث والربط"
                                    },
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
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
                                        .defaultMinSize(minHeight = 46.dp)
                                ) {
                                    Text("إيقاف", maxLines = 1)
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

                // Peers List
                if (state.peers.isNotEmpty()) {
                    item {
                        Text("القوارب المكتشفة (${state.peers.size}):", fontWeight = FontWeight.Bold)
                    }
                    items(state.peers, key = { it.endpointId }) { peer ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = if (peer.state == PeerLinkState.CONNECTED) {
                                    Color(0xFF16A34A).copy(alpha = 0.12f)
                                } else {
                                    MaterialTheme.colorScheme.surface
                                }
                            ),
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
                                    Text(peer.boatName, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = when (peer.state) {
                                            PeerLinkState.DISCOVERED -> "متاح للربط"
                                            PeerLinkState.CONNECTING -> "جاري الاتصال..."
                                            PeerLinkState.CONNECTED -> "متصل مباشرة ✓"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (peer.state == PeerLinkState.CONNECTED) Color(0xFF16A34A) else MaterialTheme.colorScheme.onSurfaceVariant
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

                // Section Tabs: Chat & Walkie-Talkie vs Waypoints & SOS
                item {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val isChatActive = selectedTab == 0
                        Surface(
                            color = if (isChatActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { selectedTab = 0 }
                        ) {
                            Text(
                                text = if (state.chatMessages.isNotEmpty()) {
                                    "💬 محادثة ولاسلكي (${state.chatMessages.size})"
                                } else {
                                    "💬 محادثة ولاسلكي"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isChatActive) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 9.dp)
                            )
                        }

                        val isShareActive = selectedTab == 1
                        Surface(
                            color = if (isShareActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { selectedTab = 1 }
                        ) {
                            Text(
                                text = "📍 مواقع و SOS",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isShareActive) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 9.dp)
                            )
                        }
                    }
                }

                // TAB 0: Direct Chat & Walkie-Talkie
                if (selectedTab == 0) {
                    item {
                        if (state.connectedCount == 0) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "⚠️ اتصل بقارب قريب في البحر أولاً لتفعيل المحادثة النصية واللاسلكي الصوتي.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }

                    // Mini Chat Feed Container
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(210.dp)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                        ) {
                            if (state.chatMessages.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "سجل المحادثة فارغ.\nاكتب رسالة نصية أو اضغط \"تحدث\" لإرسال رسالة لاسلكية بدون إنترنت.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            } else {
                                LazyColumn(
                                    state = chatListState,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    items(state.chatMessages, key = { it.id }) { msg ->
                                        ChatMessageBubble(
                                            message = msg,
                                            isPlaying = state.isPlayingVoiceNoteId == msg.id,
                                            onTogglePlay = {
                                                val path = msg.localFilePath
                                                if (!path.isNullOrBlank()) {
                                                    nearbyManager.playVoiceMessage(msg.id, path)
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Text Input Field + Send Button
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = chatInputText,
                                onValueChange = { chatInputText = it },
                                placeholder = { Text("اكتب رسالة فورية...") },
                                singleLine = true,
                                enabled = state.connectedCount > 0,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                enabled = state.connectedCount > 0 && chatInputText.isNotBlank(),
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val sent = nearbyManager.sendTextMessage(chatInputText)
                                    if (sent) {
                                        chatInputText = ""
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            ) {
                                Icon(Icons.Default.Send, contentDescription = "إرسال")
                            }
                        }
                    }

                    // Push-to-Talk Walkie-Talkie Button
                    item {
                        if (state.isRecordingVoiceNote) {
                            Surface(
                                color = Color(0xFFDC2626).copy(alpha = 0.12f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.5.dp, Color(0xFFDC2626), RoundedCornerShape(12.dp))
                                    .padding(8.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "🎙️ جارٍ تسجيل اللاسلكي (${state.recordingDurationSec}/15 ث)",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color(0xFFDC2626)
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Button(
                                                onClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    nearbyManager.stopAndSendVoiceRecording()
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                            ) {
                                                Text("إرسال", fontWeight = FontWeight.Bold)
                                            }
                                            OutlinedButton(
                                                onClick = { nearbyManager.cancelVoiceRecording() },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                            ) {
                                                Text("إلغاء")
                                            }
                                        }
                                    }
                                    LinearProgressIndicator(
                                        progress = { (state.recordingDurationSec / 15f).coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth(),
                                        color = Color(0xFFDC2626)
                                    )
                                }
                            }
                        } else {
                            Button(
                                enabled = state.connectedCount > 0,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    if (!hasAudioPerm) {
                                        audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    } else {
                                        nearbyManager.startVoiceRecording()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                            ) {
                                Text(
                                    text = "🎙️ اضغط للتحدث (رسالة لاسلكية قصيرة حتى 15ث)",
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // TAB 1: Points & SOS Sharing
                if (selectedTab == 1) {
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
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    nearbyManager.releaseAudio()
                    onDismiss()
                }
            ) {
                Text("إغلاق")
            }
        }
    )
}

@Composable
private fun ChatMessageBubble(
    message: BoatChatMessage,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit
) {
    val isMe = message.isFromMe
    val bgColor = if (isMe) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.secondaryContainer
    }
    val align = if (isMe) Alignment.End else Alignment.Start

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = align
    ) {
        Surface(
            color = bgColor,
            shape = if (isMe) {
                RoundedCornerShape(14.dp, 14.dp, 2.dp, 14.dp)
            } else {
                RoundedCornerShape(14.dp, 14.dp, 14.dp, 2.dp)
            },
            modifier = Modifier.animateContentSize()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isMe) "أنا" else message.senderBoat,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = message.formattedTime,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (message.isVoice) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Button(
                            onClick = onTogglePlay,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isPlaying) Color(0xFFDC2626) else MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier.defaultMinSize(minHeight = 32.dp)
                        ) {
                            Text(
                                text = if (isPlaying) "⏹️ إيقاف" else "▶️ استماع (${message.durationSeconds}ث)",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                } else {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
