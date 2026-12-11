package com.bahar.navigation.nearby

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import com.bahar.navigation.data.local.WaypointCategory
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsClient
import com.google.android.gms.nearby.connection.ConnectionsStatusCodes
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class MarineSharePacketType(val labelAr: String, val category: WaypointCategory) {
    FISHING_SPOT("موقع صيد وفير", WaypointCategory.FISHING_SPOT),
    SHALLOW_SHOAL("تحذير عارية / منطقة ضحلة", WaypointCategory.SHALLOW_SHOAL),
    SIGNAL_POINT("نقطة تغطية اتصال", WaypointCategory.SIGNAL_COVERAGE),
    DANGER_WARNING("تحذير منطقة خطرة", WaypointCategory.HAZARD_REEF),
    SOS_DISTRESS("نداء استغاثة SOS", WaypointCategory.HAZARD_REEF)
}

data class SharedMarinePacket(
    val id: String = System.currentTimeMillis().toString(),
    val type: MarineSharePacketType,
    val senderBoat: String,
    val title: String,
    val latitude: Double,
    val longitude: Double,
    val notes: String = "",
    val sentAtEpochMs: Long = System.currentTimeMillis()
) {
    fun toJsonString(): String {
        return JSONObject().apply {
            put("id", id)
            put("type", type.name)
            put("senderBoat", senderBoat)
            put("title", title)
            put("lat", latitude)
            put("lon", longitude)
            put("notes", notes)
            put("ts", sentAtEpochMs)
        }.toString()
    }

    companion object {
        fun fromJsonString(raw: String): SharedMarinePacket? {
            return runCatching {
                val obj = JSONObject(raw)
                val typeName = obj.optString("type", MarineSharePacketType.FISHING_SPOT.name)
                val parsedType = runCatching { MarineSharePacketType.valueOf(typeName) }
                    .getOrDefault(MarineSharePacketType.FISHING_SPOT)
                val lat = obj.getDouble("lat")
                val lon = obj.getDouble("lon")
                SharedMarinePacket(
                    id = obj.optString("id", System.currentTimeMillis().toString()),
                    type = parsedType,
                    senderBoat = obj.optString("senderBoat", "قارب قريب"),
                    title = obj.optString("title", parsedType.labelAr),
                    latitude = lat,
                    longitude = lon,
                    notes = obj.optString("notes", ""),
                    sentAtEpochMs = obj.optLong("ts", System.currentTimeMillis())
                )
            }.getOrNull()
        }
    }
}

enum class BoatChatMessageType {
    TEXT,
    VOICE
}

data class BoatChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val senderBoat: String,
    val text: String = "",
    val type: BoatChatMessageType = BoatChatMessageType.TEXT,
    val localFilePath: String? = null,
    val durationSeconds: Int = 0,
    val sentAtEpochMs: Long = System.currentTimeMillis(),
    val isFromMe: Boolean = false
) {
    val isVoice: Boolean get() = type == BoatChatMessageType.VOICE

    val formattedTime: String
        get() = runCatching {
            SimpleDateFormat("HH:mm", Locale.US).format(Date(sentAtEpochMs))
        }.getOrDefault("--:--")

    fun toJsonString(filePayloadId: Long? = null): String {
        return JSONObject().apply {
            put("isBaharChat", true)
            put("id", id)
            put("chatType", type.name)
            put("senderBoat", senderBoat)
            put("text", text)
            put("durationSec", durationSeconds)
            put("ts", sentAtEpochMs)
            if (filePayloadId != null) {
                put("filePayloadId", filePayloadId)
            }
        }.toString()
    }
}

enum class PeerLinkState {
    DISCOVERED,
    CONNECTING,
    CONNECTED
}

data class NearbyBoatPeer(
    val endpointId: String,
    val boatName: String,
    val state: PeerLinkState
)

data class NearbyShareUiState(
    val isPlayServicesAvailable: Boolean = true,
    val isAdvertising: Boolean = false,
    val isDiscovering: Boolean = false,
    val statusMessageAr: String = "جاهز للربط المباشر مع القوارب القريبة بدون إنترنت",
    val errorMessageAr: String? = null,
    val peers: List<NearbyBoatPeer> = emptyList(),
    val receivedPackets: List<SharedMarinePacket> = emptyList(),
    val lastIncomingSos: SharedMarinePacket? = null,
    val chatMessages: List<BoatChatMessage> = emptyList(),
    val isRecordingVoiceNote: Boolean = false,
    val recordingDurationSec: Int = 0,
    val isPlayingVoiceNoteId: String? = null
) {
    val connectedCount: Int
        get() = peers.count { it.state == PeerLinkState.CONNECTED }
}

class NearbyBoatShareManager(
    context: Context,
    private val onPacketSavedOrReceived: (SharedMarinePacket) -> Unit
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _uiState = MutableStateFlow(NearbyShareUiState())
    val uiState: StateFlow<NearbyShareUiState> = _uiState.asStateFlow()

    private val voiceChatDir = File(appContext.filesDir, "nearby_chat_voice").apply {
        if (!exists()) mkdirs()
    }
    private var mediaRecorder: MediaRecorder? = null
    private var mediaPlayer: MediaPlayer? = null
    private var currentVoiceChatFile: File? = null
    private var voiceRecordingJob: Job? = null

    private val pendingVoiceHeaders = mutableMapOf<Long, BoatChatMessage>()
    private val pendingVoiceFiles = mutableMapOf<Long, Payload>()

    private val connectionsClient: ConnectionsClient? by lazy {
        val availability = GoogleApiAvailability.getInstance()
            .isGooglePlayServicesAvailable(appContext)
        if (availability == ConnectionResult.SUCCESS) {
            Nearby.getConnectionsClient(appContext)
        } else {
            null
        }
    }

    private var localBoatName: String = "قارب بحّار"

    fun requiredPermissions(): Array<String> {
        val perms = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            perms.add(Manifest.permission.BLUETOOTH_SCAN)
            perms.add(Manifest.permission.BLUETOOTH_ADVERTISE)
            perms.add(Manifest.permission.BLUETOOTH_CONNECT)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.NEARBY_WIFI_DEVICES)
        }
        perms.add(Manifest.permission.ACCESS_FINE_LOCATION)
        perms.add(Manifest.permission.RECORD_AUDIO)
        return perms.toTypedArray()
    }

    fun hasAllPermissions(): Boolean {
        val perms = requiredPermissions()
        for (p in perms) {
            if (ContextCompat.checkSelfPermission(appContext, p) != PackageManager.PERMISSION_GRANTED) {
                return false
            }
        }
        return true
    }

    fun hasAudioPermission(): Boolean {
        return ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun startBoatMesh(boatName: String) {
        val client = connectionsClient
        if (client == null) {
            _uiState.update {
                it.copy(
                    isPlayServicesAvailable = false,
                    errorMessageAr = "تتوفر المشاركة المباشرة على الأجهزة الداعمة لخدمات Google Play"
                )
            }
            return
        }
        if (!hasAllPermissions()) {
            _uiState.update {
                it.copy(errorMessageAr = "يرجى منح صلاحيات البلوتوث والواي فاي والميكروفون أولاً")
            }
            return
        }

        localBoatName = boatName.ifBlank { "قارب بحّار" }
        _uiState.update {
            it.copy(
                errorMessageAr = null,
                statusMessageAr = "جاري البحث والإعلان للقوارب القريبة عبر البلوتوث و Wi-Fi Direct..."
            )
        }

        // Stop any active advertising/discovery first to prevent 8001/8002 conflicts
        runCatching { client.stopAdvertising() }
        runCatching { client.stopDiscovery() }

        val advertisingOptions = AdvertisingOptions.Builder()
            .setStrategy(STRATEGY)
            .build()
        client.startAdvertising(
            localBoatName,
            SERVICE_ID,
            connectionLifecycleCallback,
            advertisingOptions
        ).addOnSuccessListener {
            _uiState.update {
                it.copy(
                    isAdvertising = true,
                    errorMessageAr = null,
                    statusMessageAr = "البحث والإعلان نشطان للقوارب القريبة..."
                )
            }
        }.addOnFailureListener { ex ->
            val statusCode = (ex as? ApiException)?.statusCode
            val isAlreadyAdvertising = statusCode == ConnectionsStatusCodes.STATUS_ALREADY_ADVERTISING ||
                ex.message?.contains("8001") == true ||
                ex.message?.contains("STATUS_ALREADY_ADVERTISING") == true
            if (isAlreadyAdvertising) {
                _uiState.update {
                    it.copy(
                        isAdvertising = true,
                        errorMessageAr = null,
                        statusMessageAr = "البحث والإعلان نشطان بالفعل..."
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isAdvertising = false,
                        errorMessageAr = "تعذر الإعلان للقوارب: ${ex.localizedMessage ?: "تحقق من تشغيل البلوتوث"}"
                    )
                }
            }
        }

        val discoveryOptions = DiscoveryOptions.Builder()
            .setStrategy(STRATEGY)
            .build()
        client.startDiscovery(
            SERVICE_ID,
            endpointDiscoveryCallback,
            discoveryOptions
        ).addOnSuccessListener {
            _uiState.update {
                it.copy(
                    isDiscovering = true,
                    errorMessageAr = null,
                    statusMessageAr = "البحث عن القوارب القريبة نشط..."
                )
            }
        }.addOnFailureListener { ex ->
            val statusCode = (ex as? ApiException)?.statusCode
            val isAlreadyDiscovering = statusCode == ConnectionsStatusCodes.STATUS_ALREADY_DISCOVERING ||
                ex.message?.contains("8002") == true ||
                ex.message?.contains("STATUS_ALREADY_DISCOVERING") == true
            if (isAlreadyDiscovering) {
                _uiState.update {
                    it.copy(
                        isDiscovering = true,
                        errorMessageAr = null,
                        statusMessageAr = "البحث نشط بالفعل..."
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isDiscovering = false,
                        errorMessageAr = "تعذر البحث عن قوارب: ${ex.localizedMessage ?: "تحقق من تشغيل البلوتوث والواي فاي"}"
                    )
                }
            }
        }
    }

    fun connectToPeer(endpointId: String) {
        val client = connectionsClient ?: return
        upsertPeerState(endpointId, null, PeerLinkState.CONNECTING)
        client.requestConnection(localBoatName, endpointId, connectionLifecycleCallback)
            .addOnFailureListener { ex ->
                upsertPeerState(endpointId, null, PeerLinkState.DISCOVERED)
                _uiState.update {
                    it.copy(errorMessageAr = "فشل طلب الربط: ${ex.localizedMessage ?: "حاول مرة أخرى"}")
                }
            }
    }

    /**
     * Sends an instant text message via Payload.fromBytes without disrupting active connections.
     */
    fun sendTextMessage(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isBlank()) return false
        val client = connectionsClient ?: return false
        val connectedPeers = _uiState.value.peers.filter { it.state == PeerLinkState.CONNECTED }
        if (connectedPeers.isEmpty()) {
            _uiState.update { it.copy(errorMessageAr = "لا يوجد قارب متصل حالياً للدردشة") }
            return false
        }

        val msg = BoatChatMessage(
            id = "txt_${System.currentTimeMillis()}_${(100..999).random()}",
            senderBoat = localBoatName,
            text = trimmed,
            type = BoatChatMessageType.TEXT,
            sentAtEpochMs = System.currentTimeMillis(),
            isFromMe = true
        )

        val payload = Payload.fromBytes(msg.toJsonString().toByteArray(Charsets.UTF_8))
        for (peer in connectedPeers) {
            client.sendPayload(peer.endpointId, payload)
                .addOnFailureListener { ex ->
                    Log.w(TAG, "Failed sending text to ${peer.boatName}: ${ex.message}")
                }
        }

        _uiState.update { state ->
            state.copy(
                chatMessages = state.chatMessages + msg,
                errorMessageAr = null
            )
        }
        return true
    }

    /**
     * Starts voice walkie-talkie recording (M4A/AAC up to 15 seconds) safely.
     */
    fun startVoiceRecording(): Boolean {
        if (!hasAudioPermission()) {
            _uiState.update { it.copy(errorMessageAr = "يرجى منح صلاحية الميكروفون لاستخدام اللاسلكي") }
            return false
        }
        val connectedPeers = _uiState.value.peers.filter { it.state == PeerLinkState.CONNECTED }
        if (connectedPeers.isEmpty()) {
            _uiState.update { it.copy(errorMessageAr = "اتصل بقارب قريب أولاً للتحدث عبر اللاسلكي") }
            return false
        }

        stopVoicePlayback()
        cancelVoiceRecording()

        val file = File(voiceChatDir, "ptt_send_${System.currentTimeMillis()}.m4a")
        return runCatching {
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(appContext)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(64000)
                setAudioSamplingRate(22050)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
            mediaRecorder = mr
            currentVoiceChatFile = file

            _uiState.update {
                it.copy(
                    isRecordingVoiceNote = true,
                    recordingDurationSec = 0,
                    errorMessageAr = null
                )
            }

            voiceRecordingJob = scope.launch {
                var sec = 0
                while (sec < 15 && _uiState.value.isRecordingVoiceNote) {
                    delay(1000L)
                    if (_uiState.value.isRecordingVoiceNote) {
                        sec++
                        _uiState.update { it.copy(recordingDurationSec = sec) }
                    }
                }
                if (_uiState.value.isRecordingVoiceNote) {
                    stopAndSendVoiceRecording()
                }
            }
            true
        }.getOrElse { ex ->
            cancelVoiceRecording()
            _uiState.update { it.copy(errorMessageAr = "تعذر بدء تسجيل الصوت: ${ex.localizedMessage}") }
            false
        }
    }

    /**
     * Stops the active voice walkie-talkie recording and sends it immediately via Payload.fromFile.
     */
    fun stopAndSendVoiceRecording() {
        voiceRecordingJob?.cancel()
        voiceRecordingJob = null

        val mr = mediaRecorder
        val file = currentVoiceChatFile
        val duration = _uiState.value.recordingDurationSec.coerceAtLeast(1)

        mediaRecorder = null
        currentVoiceChatFile = null
        _uiState.update { it.copy(isRecordingVoiceNote = false, recordingDurationSec = 0) }

        if (mr != null) {
            runCatching {
                mr.stop()
                mr.release()
            }.onFailure {
                file?.delete()
                _uiState.update { it.copy(errorMessageAr = "التسجيل قصير جداً، اضغط مطولاً للتحدث") }
                return
            }
        }

        if (file == null || !file.exists() || file.length() < 120L) {
            file?.delete()
            _uiState.update { it.copy(errorMessageAr = "التسجيل الصوتي قصير جداً") }
            return
        }

        val client = connectionsClient ?: return
        val connectedPeers = _uiState.value.peers.filter { it.state == PeerLinkState.CONNECTED }
        if (connectedPeers.isEmpty()) {
            file.delete()
            _uiState.update { it.copy(errorMessageAr = "انقطع الاتصال بالقارب قبل إرسال الصوت") }
            return
        }

        val filePayload = Payload.fromFile(file)
        val filePayloadId = filePayload.id

        val msg = BoatChatMessage(
            id = "ptt_${System.currentTimeMillis()}_${(100..999).random()}",
            senderBoat = localBoatName,
            text = "رسالة لاسلكية (${duration}ث)",
            type = BoatChatMessageType.VOICE,
            localFilePath = file.absolutePath,
            durationSeconds = duration,
            sentAtEpochMs = System.currentTimeMillis(),
            isFromMe = true
        )

        val headerBytes = msg.toJsonString(filePayloadId = filePayloadId).toByteArray(Charsets.UTF_8)
        val headerPayload = Payload.fromBytes(headerBytes)

        for (peer in connectedPeers) {
            client.sendPayload(peer.endpointId, headerPayload)
                .addOnFailureListener { ex ->
                    Log.w(TAG, "Failed sending voice header to ${peer.boatName}: ${ex.message}")
                }
            client.sendPayload(peer.endpointId, filePayload)
                .addOnFailureListener { ex ->
                    Log.w(TAG, "Failed sending voice file to ${peer.boatName}: ${ex.message}")
                }
        }

        _uiState.update { state ->
            state.copy(
                chatMessages = state.chatMessages + msg,
                statusMessageAr = "تم إرسال رسالة لاسلكية (${duration}ث) بنجاح ✓"
            )
        }
    }

    fun cancelVoiceRecording() {
        voiceRecordingJob?.cancel()
        voiceRecordingJob = null
        runCatching {
            mediaRecorder?.apply {
                stop()
                release()
            }
        }
        mediaRecorder = null
        currentVoiceChatFile?.delete()
        currentVoiceChatFile = null
        _uiState.update { it.copy(isRecordingVoiceNote = false, recordingDurationSec = 0) }
    }

    /**
     * Plays received or sent walkie-talkie voice message on speaker with one tap.
     */
    fun playVoiceMessage(messageId: String, filePath: String) {
        if (_uiState.value.isPlayingVoiceNoteId == messageId) {
            stopVoicePlayback()
            return
        }
        stopVoicePlayback()
        val file = File(filePath)
        if (!file.exists() || file.length() == 0L) {
            _uiState.update { it.copy(errorMessageAr = "ملف الرسالة اللاسلكية غير متوفر") }
            return
        }

        runCatching {
            val player = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    stopVoicePlayback()
                }
                prepare()
                start()
            }
            mediaPlayer = player
            _uiState.update { it.copy(isPlayingVoiceNoteId = messageId) }
        }.onFailure { ex ->
            stopVoicePlayback()
            _uiState.update { it.copy(errorMessageAr = "تعذر تشغيل الصوت: ${ex.localizedMessage}") }
        }
    }

    fun stopVoicePlayback() {
        runCatching {
            mediaPlayer?.apply {
                if (isPlaying) stop()
                release()
            }
        }
        mediaPlayer = null
        _uiState.update { it.copy(isPlayingVoiceNoteId = null) }
    }

    fun releaseAudio() {
        stopVoicePlayback()
        cancelVoiceRecording()
    }

    fun sendPacketToConnectedBoats(packet: SharedMarinePacket): Int {
        val client = connectionsClient ?: return 0
        val connectedPeers = _uiState.value.peers.filter { it.state == PeerLinkState.CONNECTED }
        if (connectedPeers.isEmpty()) {
            _uiState.update {
                it.copy(errorMessageAr = "لا يوجد قارب متصل حالياً. اتصل بقارب قريب أولاً.")
            }
            return 0
        }

        val payload = Payload.fromBytes(packet.toJsonString().toByteArray(Charsets.UTF_8))
        for (peer in connectedPeers) {
            client.sendPayload(peer.endpointId, payload)
                .addOnFailureListener { ex ->
                    _uiState.update {
                        it.copy(errorMessageAr = "تعذر إرسال البيانات إلى ${peer.boatName}: ${ex.localizedMessage}")
                    }
                }
        }

        _uiState.update {
            it.copy(
                errorMessageAr = null,
                statusMessageAr = "تم إرسال \"${packet.title}\" إلى ${connectedPeers.size} قارب بنجاح ✓"
            )
        }
        return connectedPeers.size
    }

    fun dismissSosBanner() {
        _uiState.update { it.copy(lastIncomingSos = null) }
    }

    fun stopAll() {
        val client = connectionsClient ?: return
        releaseAudio()
        pendingVoiceFiles.clear()
        pendingVoiceHeaders.clear()
        runCatching {
            client.stopAdvertising()
            client.stopDiscovery()
            client.stopAllEndpoints()
        }
        _uiState.update {
            it.copy(
                isAdvertising = false,
                isDiscovering = false,
                peers = emptyList(),
                statusMessageAr = "تم إيقاف الربط المباشر"
            )
        }
    }

    private val endpointDiscoveryCallback = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            if (info.serviceId != SERVICE_ID) return
            upsertPeerState(endpointId, info.endpointName, PeerLinkState.DISCOVERED)
        }

        override fun onEndpointLost(endpointId: String) {
            _uiState.update { state ->
                state.copy(
                    peers = state.peers.filterNot {
                        it.endpointId == endpointId && it.state != PeerLinkState.CONNECTED
                    }
                )
            }
        }
    }

    private val connectionLifecycleCallback = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            upsertPeerState(endpointId, info.endpointName, PeerLinkState.CONNECTING)
            connectionsClient?.acceptConnection(endpointId, payloadCallback)
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            if (result.status.isSuccess) {
                upsertPeerState(endpointId, null, PeerLinkState.CONNECTED)
                _uiState.update {
                    it.copy(
                        errorMessageAr = null,
                        statusMessageAr = "تم الربط المباشر بنجاح! يمكنك الدردشة واستخدام اللاسلكي الآن"
                    )
                }
            } else {
                upsertPeerState(endpointId, null, PeerLinkState.DISCOVERED)
                _uiState.update {
                    it.copy(errorMessageAr = "لم يكتمل الربط (${result.status.statusCode})")
                }
            }
        }

        override fun onDisconnected(endpointId: String) {
            _uiState.update { state ->
                state.copy(
                    peers = state.peers.filterNot { it.endpointId == endpointId },
                    statusMessageAr = "انقطع الاتصال مع أحد القوارب"
                )
            }
        }
    }

    private val payloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            when (payload.type) {
                Payload.Type.BYTES -> {
                    val bytes = payload.asBytes() ?: return
                    val raw = String(bytes, Charsets.UTF_8)
                    val json = runCatching { JSONObject(raw) }.getOrNull()
                    if (json != null && json.optBoolean("isBaharChat", false)) {
                        handleIncomingChatBytePayload(json)
                    } else {
                        val packet = SharedMarinePacket.fromJsonString(raw) ?: return
                        handleIncomingMarinePacket(packet)
                    }
                }
                Payload.Type.FILE -> {
                    val payloadId = payload.id
                    pendingVoiceFiles[payloadId] = payload
                    val header = pendingVoiceHeaders[payloadId]
                    if (header != null) {
                        checkAndCompleteVoiceTransfer(payloadId, payload, header)
                    }
                }
                else -> Unit
            }
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {
            if (update.status == PayloadTransferUpdate.Status.SUCCESS) {
                val payloadId = update.payloadId
                val filePayload = pendingVoiceFiles[payloadId]
                val header = pendingVoiceHeaders[payloadId]
                if (filePayload != null && header != null) {
                    checkAndCompleteVoiceTransfer(payloadId, filePayload, header)
                }
            }
        }
    }

    private fun handleIncomingChatBytePayload(json: JSONObject) {
        val chatTypeStr = json.optString("chatType", BoatChatMessageType.TEXT.name)
        val chatType = runCatching { BoatChatMessageType.valueOf(chatTypeStr) }
            .getOrDefault(BoatChatMessageType.TEXT)
        val msgId = json.optString("id", UUID.randomUUID().toString())
        val sender = json.optString("senderBoat", "قارب قريب")
        val content = json.optString("text", "")
        val duration = json.optInt("durationSec", 0)
        val ts = json.optLong("ts", System.currentTimeMillis())

        if (chatType == BoatChatMessageType.TEXT) {
            val msg = BoatChatMessage(
                id = msgId,
                senderBoat = sender,
                text = content,
                type = BoatChatMessageType.TEXT,
                sentAtEpochMs = ts,
                isFromMe = false
            )
            _uiState.update { state ->
                state.copy(
                    chatMessages = state.chatMessages + msg,
                    statusMessageAr = "رسالة نصية جديدة من $sender"
                )
            }
            playLightNotificationBeep()
        } else if (chatType == BoatChatMessageType.VOICE) {
            val filePayloadId = json.optLong("filePayloadId", -1L)
            val headerMsg = BoatChatMessage(
                id = msgId,
                senderBoat = sender,
                text = content.ifBlank { "رسالة لاسلكية (${duration}ث)" },
                type = BoatChatMessageType.VOICE,
                durationSeconds = duration,
                sentAtEpochMs = ts,
                isFromMe = false
            )
            if (filePayloadId > 0L) {
                val existingFile = pendingVoiceFiles[filePayloadId]
                if (existingFile != null) {
                    checkAndCompleteVoiceTransfer(filePayloadId, existingFile, headerMsg)
                } else {
                    pendingVoiceHeaders[filePayloadId] = headerMsg
                }
            }
        }
    }

    private fun checkAndCompleteVoiceTransfer(
        payloadId: Long,
        filePayload: Payload,
        header: BoatChatMessage
    ) {
        val destFile = File(voiceChatDir, "received_ptt_${payloadId}.m4a")
        val extracted = extractFileFromPayload(filePayload, destFile)
        if (extracted && destFile.exists() && destFile.length() > 0L) {
            val completeMsg = header.copy(localFilePath = destFile.absolutePath)
            _uiState.update { state ->
                val alreadyAdded = state.chatMessages.any { it.id == completeMsg.id }
                if (alreadyAdded) {
                    state
                } else {
                    state.copy(
                        chatMessages = state.chatMessages + completeMsg,
                        statusMessageAr = "رسالة لاسلكية جديدة من ${header.senderBoat} (${completeMsg.durationSeconds}ث)"
                    )
                }
            }
            playLightNotificationBeep()
            pendingVoiceFiles.remove(payloadId)
            pendingVoiceHeaders.remove(payloadId)
        }
    }

    private fun extractFileFromPayload(payload: Payload, destFile: File): Boolean {
        return runCatching {
            val javaFile = payload.asFile()?.asJavaFile()
            if (javaFile != null && javaFile.exists() && javaFile.length() > 0L) {
                javaFile.copyTo(destFile, overwrite = true)
                return@runCatching true
            }
            val pfd = payload.asFile()?.asParcelFileDescriptor()
            if (pfd != null) {
                FileInputStream(pfd.fileDescriptor).use { input ->
                    FileOutputStream(destFile, false).use { output ->
                        input.copyTo(output)
                        output.flush()
                    }
                }
                return@runCatching destFile.exists() && destFile.length() > 0L
            }
            false
        }.getOrDefault(false)
    }

    private fun playLightNotificationBeep() {
        runCatching {
            val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 75)
            tg.startTone(ToneGenerator.TONE_PROP_BEEP, 160)
            Handler(Looper.getMainLooper()).postDelayed({
                runCatching { tg.release() }
            }, 250)
        }.onFailure {
            runCatching {
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                val ringtone = RingtoneManager.getRingtone(appContext, uri)
                ringtone?.play()
            }
        }
    }

    private fun handleIncomingMarinePacket(packet: SharedMarinePacket) {
        _uiState.update { state ->
            state.copy(
                receivedPackets = (listOf(packet) + state.receivedPackets).take(20),
                lastIncomingSos = if (packet.type == MarineSharePacketType.SOS_DISTRESS) {
                    packet
                } else {
                    state.lastIncomingSos
                },
                statusMessageAr = "تم استلام \"${packet.title}\" من ${packet.senderBoat}"
            )
        }
        playLightNotificationBeep()
        onPacketSavedOrReceived(packet)
    }

    private fun upsertPeerState(endpointId: String, boatName: String?, newState: PeerLinkState) {
        _uiState.update { state ->
            val existing = state.peers.firstOrNull { it.endpointId == endpointId }
            val resolvedName = boatName ?: existing?.boatName ?: "قارب بحّار"
            val updated = NearbyBoatPeer(
                endpointId = endpointId,
                boatName = resolvedName,
                state = newState
            )
            val list = state.peers.filterNot { it.endpointId == endpointId } + updated
            state.copy(peers = list)
        }
    }

    companion object {
        private const val TAG = "BaharNearbyShare"
        private const val SERVICE_ID = "com.bahar.navigation.OFFSHORE_P2P"
        private val STRATEGY = Strategy.P2P_CLUSTER
    }
}
