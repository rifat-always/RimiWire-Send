package com.example.sharedrop.connection

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pInfo
import android.net.wifi.p2p.WifiP2pManager
import android.os.Build
import android.os.Looper
import androidx.core.content.ContextCompat
import com.example.sharedrop.core.PermissionHelper
import com.example.sharedrop.core.ShareDropError
import com.example.sharedrop.core.ShareDropLogger
import com.example.sharedrop.domain.ConnectionAdapter
import com.example.sharedrop.domain.ConnectionMethod
import com.example.sharedrop.domain.ConnectionStatus
import com.example.sharedrop.domain.MethodCapability
import com.example.sharedrop.domain.PeerDevice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Real Android Wi-Fi Direct (WifiP2pManager) adapter supporting peer discovery,
 * connection requests, group owner resolution, and lifecycle cleanup.
 */
class WiFiDirectConnectionAdapter(
    private val context: Context
) : ConnectionAdapter {

    override val method: ConnectionMethod = ConnectionMethod.WIFI_DIRECT

    private val manager: WifiP2pManager? =
        context.applicationContext.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager
    private val channel: WifiP2pManager.Channel? =
        manager?.initialize(context.applicationContext, Looper.getMainLooper(), null)

    private val _status = MutableStateFlow(ConnectionStatus.IDLE)
    override val status: StateFlow<ConnectionStatus> = _status.asStateFlow()

    private val _discoveredPeers = MutableStateFlow<List<PeerDevice>>(emptyList())
    override val discoveredPeers: StateFlow<List<PeerDevice>> = _discoveredPeers.asStateFlow()

    private val _lastError = MutableStateFlow<ShareDropError?>(null)
    override val lastError: StateFlow<ShareDropError?> = _lastError.asStateFlow()

    private val _groupInfo = MutableStateFlow<WifiP2pInfo?>(null)
    val groupInfo: StateFlow<WifiP2pInfo?> = _groupInfo.asStateFlow()

    private var receiverRegistered = false

    private val p2pReceiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(ctx: Context, intent: Intent) {
            when (intent.action) {
                WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION -> {
                    val state = intent.getIntExtra(WifiP2pManager.EXTRA_WIFI_STATE, -1)
                    if (state != WifiP2pManager.WIFI_P2P_STATE_ENABLED) {
                        _lastError.value = ShareDropError.WifiUnavailable
                        _status.value = ConnectionStatus.UNAVAILABLE
                    }
                }
                WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> {
                    if (!PermissionHelper.hasDiscoveryPermission(context)) return
                    manager?.requestPeers(channel) { peers ->
                        val mapped = peers.deviceList.map { it.toPeerDevice() }
                        _discoveredPeers.value = mapped
                    }
                }
                WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION -> {
                    if (!PermissionHelper.hasDiscoveryPermission(context)) return
                    manager?.requestConnectionInfo(channel) { info ->
                        _groupInfo.value = info
                        if (info != null && info.groupFormed) {
                            _status.value = ConnectionStatus.CONNECTED
                            ShareDropLogger.d(
                                TAG,
                                "P2P group formed; owner=${info.isGroupOwner}, addr=${info.groupOwnerAddress?.hostAddress}"
                            )
                        } else if (_status.value == ConnectionStatus.CONNECTED) {
                            _status.value = ConnectionStatus.IDLE
                        }
                    }
                }
            }
        }
    }

    override fun checkCapability(): MethodCapability {
        val supported = manager != null && channel != null
        val hasPermission = PermissionHelper.hasDiscoveryPermission(context)
        val msg = when {
            !supported -> "Wi-Fi Direct hardware unavailable"
            !hasPermission -> "Requires Nearby Wi-Fi permission"
            else -> "Ready for direct peer-to-peer"
        }
        return MethodCapability(method, supported, supported && hasPermission, msg)
    }

    override suspend fun startAdvertising(deviceName: String, port: Int): Result<Unit> {
        // Wi-Fi Direct devices become discoverable during active discoverPeers().
        return startDiscovery()
    }

    override suspend fun stopAdvertising() {
        stopDiscovery()
    }

    @SuppressLint("MissingPermission")
    override suspend fun startDiscovery(): Result<Unit> {
        val mgr = manager
        val ch = channel
        if (mgr == null || ch == null) {
            _status.value = ConnectionStatus.UNAVAILABLE
            _lastError.value = ShareDropError.UnsupportedMethod(method.label)
            return Result.failure(IllegalStateException("Wi-Fi Direct unavailable"))
        }
        if (!PermissionHelper.hasDiscoveryPermission(context)) {
            _status.value = ConnectionStatus.ERROR
            _lastError.value = ShareDropError.PermissionDenied("Nearby Wi-Fi")
            return Result.failure(SecurityException("Missing discovery permission"))
        }
        registerReceiverIfNeeded()
        _lastError.value = null
        _status.value = ConnectionStatus.DISCOVERING

        return suspendCancellableCoroutine { cont ->
            mgr.discoverPeers(ch, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {
                    ShareDropLogger.d(TAG, "Wi-Fi Direct peer discovery started")
                    if (cont.isActive) cont.resume(Result.success(Unit))
                }

                override fun onFailure(reason: Int) {
                    val err = ShareDropError.NetworkInterrupted("Wi-Fi Direct discovery failed (reason $reason)")
                    _lastError.value = err
                    _status.value = ConnectionStatus.ERROR
                    if (cont.isActive) cont.resume(Result.failure(IllegalStateException(err.message)))
                }
            })
        }
    }

    override suspend fun stopDiscovery() {
        val mgr = manager
        val ch = channel
        if (mgr != null && ch != null) {
            runCatching { mgr.stopPeerDiscovery(ch, null) }
        }
        if (_status.value == ConnectionStatus.DISCOVERING) {
            _status.value = ConnectionStatus.IDLE
        }
    }

    @SuppressLint("MissingPermission")
    override suspend fun connect(peer: PeerDevice, timeoutMs: Long): Result<PeerDevice> {
        val mgr = manager
        val ch = channel
        val address = peer.deviceAddress
            ?: return Result.failure(IllegalArgumentException("Missing Wi-Fi Direct device address"))
        if (mgr == null || ch == null) {
            return Result.failure(IllegalStateException("Wi-Fi Direct unavailable"))
        }
        if (!PermissionHelper.hasDiscoveryPermission(context)) {
            return Result.failure(SecurityException("Missing Nearby Wi-Fi permission"))
        }

        _status.value = ConnectionStatus.CONNECTING
        val config = WifiP2pConfig().apply {
            deviceAddress = address
        }

        val initiated = suspendCancellableCoroutine { cont ->
            mgr.connect(ch, config, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {
                    if (cont.isActive) cont.resume(true)
                }

                override fun onFailure(reason: Int) {
                    _lastError.value = ShareDropError.NetworkInterrupted("Wi-Fi Direct connect failed ($reason)")
                    _status.value = ConnectionStatus.ERROR
                    if (cont.isActive) cont.resume(false)
                }
            })
        }
        if (!initiated) {
            return Result.failure(IllegalStateException("Wi-Fi Direct connection request failed"))
        }

        val info = withTimeoutOrNull(timeoutMs) {
            var current = _groupInfo.value
            while (current == null || !current.groupFormed) {
                kotlinx.coroutines.delay(350L)
                current = _groupInfo.value
            }
            current
        } ?: run {
            _status.value = ConnectionStatus.ERROR
            _lastError.value = ShareDropError.ConnectionTimeout(peer.name)
            return Result.failure(IllegalStateException("Wi-Fi Direct connection timed out"))
        }

        val ownerIp = info.groupOwnerAddress?.hostAddress
        return Result.success(
            peer.copy(
                host = ownerIp,
                method = ConnectionMethod.WIFI_DIRECT,
                signalHint = if (info.isGroupOwner) "Direct (Host)" else "Direct (Client)"
            )
        )
    }

    override suspend fun disconnect() {
        val mgr = manager
        val ch = channel
        if (mgr != null && ch != null) {
            runCatching { mgr.removeGroup(ch, null) }
            runCatching { mgr.cancelConnect(ch, null) }
        }
        _groupInfo.value = null
        _status.value = ConnectionStatus.IDLE
    }

    override fun release() {
        runCatching { manager?.stopPeerDiscovery(channel, null) }
        if (receiverRegistered) {
            runCatching { context.applicationContext.unregisterReceiver(p2pReceiver) }
            receiverRegistered = false
        }
    }

    private fun registerReceiverIfNeeded() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.registerReceiver(
                context.applicationContext,
                p2pReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        } else {
            context.applicationContext.registerReceiver(p2pReceiver, filter)
        }
        receiverRegistered = true
    }

    private fun WifiP2pDevice.toPeerDevice() = PeerDevice(
        id = "p2p_${deviceAddress.lowercase()}",
        name = deviceName.ifBlank { "Wi-Fi Direct Device" },
        host = null,
        port = 45880,
        method = ConnectionMethod.WIFI_DIRECT,
        deviceAddress = deviceAddress,
        signalHint = when (status) {
            WifiP2pDevice.CONNECTED -> "Connected"
            WifiP2pDevice.INVITED -> "Invited"
            WifiP2pDevice.AVAILABLE -> "Wi-Fi Direct"
            else -> "Nearby"
        }
    )

    companion object {
        private const val TAG = "WiFiDirect"
    }
}
