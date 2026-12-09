package com.bahar.navigation.nearby

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONObject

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
    val lastIncomingSos: SharedMarinePacket? = null
) {
    val connectedCount: Int
        get() = peers.count { it.state == PeerLinkState.CONNECTED }
}

class NearbyBoatShareManager(
    context: Context,
    private val onPacketSavedOrReceived: (SharedMarinePacket) -> Unit
) {
    private val appContext = context.applicationContext
    private val _uiState = MutableStateFlow(NearbyShareUiState())
    val uiState: StateFlow<NearbyShareUiState> = _uiState.asStateFlow()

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
                it.copy(errorMessageAr = "يرجى منح صلاحيات البلوتوث والواي فاي القريب أولاً")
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
                        statusMessageAr = "تم الربط المباشر بنجاح! يمكنك تبادل الإحداثيات الآن"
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
            if (payload.type != Payload.Type.BYTES) return
            val bytes = payload.asBytes() ?: return
            val packet = SharedMarinePacket.fromJsonString(String(bytes, Charsets.UTF_8)) ?: return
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
            onPacketSavedOrReceived(packet)
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) = Unit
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
        private const val SERVICE_ID = "com.bahar.navigation.OFFSHORE_P2P"
        private val STRATEGY = Strategy.P2P_CLUSTER
    }
}
