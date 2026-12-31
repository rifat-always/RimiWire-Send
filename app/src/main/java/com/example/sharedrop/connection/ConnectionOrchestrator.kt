package com.example.sharedrop.connection

import com.example.sharedrop.core.ShareDropError
import com.example.sharedrop.domain.ConnectionAdapter
import com.example.sharedrop.domain.ConnectionMethod
import com.example.sharedrop.domain.ConnectionStatus
import com.example.sharedrop.domain.HotspotInfo
import com.example.sharedrop.domain.MethodCapability
import com.example.sharedrop.domain.PeerDevice
import com.example.sharedrop.domain.RetryPolicy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * Coordinates peer discovery across Local Wi-Fi, Wi-Fi Direct, and Local Hotspot adapters,
 * prioritizing the most reliable available method without assuming identical device capabilities.
 */
class ConnectionOrchestrator(
    val localWifiAdapter: LocalWifiConnectionAdapter,
    val wifiDirectAdapter: WiFiDirectConnectionAdapter,
    val hotspotAdapter: HotspotConnectionAdapter
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val adapters: List<ConnectionAdapter> = listOf(
        localWifiAdapter,
        wifiDirectAdapter,
        hotspotAdapter
    )

    val discoveredPeers: StateFlow<List<PeerDevice>> = combine(
        localWifiAdapter.discoveredPeers,
        wifiDirectAdapter.discoveredPeers,
        hotspotAdapter.discoveredPeers
    ) { wifiPeers, p2pPeers, hotspotPeers ->
        // Deduplicate by device ID while preferring Local Wi-Fi (fastest direct socket)
        val merged = linkedMapOf<String, PeerDevice>()
        (wifiPeers + p2pPeers + hotspotPeers).forEach { peer ->
            val existing = merged[peer.id]
            if (existing == null || (existing.host == null && peer.host != null)) {
                merged[peer.id] = peer
            }
        }
        merged.values.sortedByDescending { it.lastSeenAt }
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    val status: StateFlow<ConnectionStatus> = combine(
        localWifiAdapter.status,
        wifiDirectAdapter.status,
        hotspotAdapter.status
    ) { a, b, c ->
        when {
            a == ConnectionStatus.CONNECTED || b == ConnectionStatus.CONNECTED || c == ConnectionStatus.CONNECTED ->
                ConnectionStatus.CONNECTED
            a == ConnectionStatus.CONNECTING || b == ConnectionStatus.CONNECTING || c == ConnectionStatus.CONNECTING ->
                ConnectionStatus.CONNECTING
            a == ConnectionStatus.DISCOVERING || b == ConnectionStatus.DISCOVERING ->
                ConnectionStatus.DISCOVERING
            a == ConnectionStatus.ERROR && b == ConnectionStatus.ERROR ->
                ConnectionStatus.ERROR
            else -> ConnectionStatus.IDLE
        }
    }.stateIn(scope, SharingStarted.Eagerly, ConnectionStatus.IDLE)

    val hotspotInfo: StateFlow<HotspotInfo> = hotspotAdapter.hotspotInfo

    private val _lastError = MutableStateFlow<ShareDropError?>(null)
    val lastError: StateFlow<ShareDropError?> = _lastError.asStateFlow()

    fun getCapabilities(): List<MethodCapability> = adapters.map { it.checkCapability() }

    fun selectBestMethod(): ConnectionMethod? {
        val caps = getCapabilities()
        return caps.firstOrNull { it.method == ConnectionMethod.LOCAL_WIFI && it.isAvailable }?.method
            ?: caps.firstOrNull { it.method == ConnectionMethod.WIFI_DIRECT && it.isAvailable }?.method
            ?: caps.firstOrNull { it.method == ConnectionMethod.HOTSPOT && it.isAvailable }?.method
    }

    suspend fun startDiscovery() {
        _lastError.value = null
        var anyStarted = false
        val wifiResult = localWifiAdapter.startDiscovery()
        if (wifiResult.isSuccess) anyStarted = true
        val p2pResult = wifiDirectAdapter.startDiscovery()
        if (p2pResult.isSuccess) anyStarted = true
        if (!anyStarted) {
            _lastError.value = localWifiAdapter.lastError.value
                ?: wifiDirectAdapter.lastError.value
                ?: ShareDropError.NoNearbyDevices
        }
    }

    suspend fun stopDiscovery() {
        localWifiAdapter.stopDiscovery()
        wifiDirectAdapter.stopDiscovery()
    }

    suspend fun startAdvertising(deviceName: String, port: Int) {
        localWifiAdapter.startAdvertising(deviceName, port)
    }

    suspend fun stopAdvertising() {
        localWifiAdapter.stopAdvertising()
    }

    suspend fun startHotspot(): Result<HotspotInfo> = hotspotAdapter.startLocalHotspot()

    fun stopHotspot() = hotspotAdapter.stopLocalHotspot()

    suspend fun connectWithRetry(
        peer: PeerDevice,
        retryPolicy: RetryPolicy = RetryPolicy(maxAttempts = 3, initialDelayMs = 1_000L),
        timeoutMs: Long = 15_000L
    ): Result<PeerDevice> {
        val adapter = when (peer.method) {
            ConnectionMethod.LOCAL_WIFI -> localWifiAdapter
            ConnectionMethod.WIFI_DIRECT -> wifiDirectAdapter
            ConnectionMethod.HOTSPOT -> hotspotAdapter
            ConnectionMethod.WEB_SHARE -> localWifiAdapter
        }
        var attempt = 0
        var lastFailure: Throwable = IllegalStateException("Unable to connect to ${peer.name}")
        while (retryPolicy.shouldRetry(attempt)) {
            val result = adapter.connect(peer, timeoutMs)
            if (result.isSuccess) return result
            lastFailure = result.exceptionOrNull() ?: lastFailure
            attempt++
            if (retryPolicy.shouldRetry(attempt)) {
                delay(retryPolicy.delayForAttempt(attempt - 1))
            }
        }
        return Result.failure(lastFailure)
    }

    suspend fun disconnectAll() {
        adapters.forEach { it.disconnect() }
    }

    fun release() {
        adapters.forEach { it.release() }
    }
}

class DeviceDiscoveryManager(private val orchestrator: ConnectionOrchestrator) {
    val peers: StateFlow<List<PeerDevice>> = orchestrator.discoveredPeers
    val status: StateFlow<ConnectionStatus> = orchestrator.status
    val lastError: StateFlow<ShareDropError?> = orchestrator.lastError

    fun capabilities(): List<MethodCapability> = orchestrator.getCapabilities()
    suspend fun scan() = orchestrator.startDiscovery()
    suspend fun stop() = orchestrator.stopDiscovery()
}

class ConnectionSessionManager(
    private val orchestrator: ConnectionOrchestrator,
    private val retryPolicy: RetryPolicy = RetryPolicy()
) {
    private val _activePeer = MutableStateFlow<PeerDevice?>(null)
    val activePeer: StateFlow<PeerDevice?> = _activePeer.asStateFlow()

    suspend fun connect(peer: PeerDevice, autoReconnect: Boolean): Result<PeerDevice> {
        val policy = if (autoReconnect) retryPolicy else RetryPolicy(maxAttempts = 1)
        val result = orchestrator.connectWithRetry(peer, policy)
        result.onSuccess { _activePeer.value = it }
        return result
    }

    suspend fun disconnect() {
        orchestrator.disconnectAll()
        _activePeer.value = null
    }
}
