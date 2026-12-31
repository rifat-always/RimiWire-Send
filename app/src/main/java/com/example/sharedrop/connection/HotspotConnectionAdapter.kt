package com.example.sharedrop.connection

import android.annotation.SuppressLint
import android.content.Context
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.example.sharedrop.core.NetworkUtils
import com.example.sharedrop.core.PermissionHelper
import com.example.sharedrop.core.ShareDropError
import com.example.sharedrop.domain.ConnectionAdapter
import com.example.sharedrop.domain.ConnectionMethod
import com.example.sharedrop.domain.ConnectionStatus
import com.example.sharedrop.domain.HotspotInfo
import com.example.sharedrop.domain.MethodCapability
import com.example.sharedrop.domain.PeerDevice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * User-assisted Local-Only Hotspot adapter using WifiManager.startLocalOnlyHotspot (API 26+)
 * with clear manual system hotspot instructions when restricted by Android OS or manufacturer.
 */
class HotspotConnectionAdapter(
    private val context: Context
) : ConnectionAdapter {

    override val method: ConnectionMethod = ConnectionMethod.HOTSPOT

    private val wifiManager: WifiManager? =
        context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager

    private val _status = MutableStateFlow(ConnectionStatus.IDLE)
    override val status: StateFlow<ConnectionStatus> = _status.asStateFlow()

    private val _discoveredPeers = MutableStateFlow<List<PeerDevice>>(emptyList())
    override val discoveredPeers: StateFlow<List<PeerDevice>> = _discoveredPeers.asStateFlow()

    private val _lastError = MutableStateFlow<ShareDropError?>(null)
    override val lastError: StateFlow<ShareDropError?> = _lastError.asStateFlow()

    private val _hotspotInfo = MutableStateFlow(HotspotInfo())
    val hotspotInfo: StateFlow<HotspotInfo> = _hotspotInfo.asStateFlow()

    private var reservation: WifiManager.LocalOnlyHotspotReservation? = null

    override fun checkCapability(): MethodCapability {
        val supported = wifiManager != null && NetworkUtils.supportsLocalOnlyHotspot()
        val hasPerm = PermissionHelper.hasDiscoveryPermission(context)
        val msg = when {
            !supported -> "Requires Android 8.0+ (manual hotspot supported)"
            !hasPerm -> "Needs Nearby Wi-Fi permission"
            _hotspotInfo.value.isActive -> "Hotspot active: ${_hotspotInfo.value.ssid}"
            else -> "Create temporary offline hotspot"
        }
        return MethodCapability(method, supported, supported && hasPerm, msg)
    }

    override suspend fun startAdvertising(deviceName: String, port: Int): Result<Unit> {
        return startLocalHotspot().map { }
    }

    @SuppressLint("MissingPermission")
    suspend fun startLocalHotspot(): Result<HotspotInfo> {
        val mgr = wifiManager
        if (mgr == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            val fallback = HotspotInfo(
                isActive = false,
                requiresManualSetup = true,
                instruction = "Open Android Settings > Network & Internet > Hotspot & tethering, turn on Mobile Hotspot, then connect the other device to it."
            )
            _hotspotInfo.value = fallback
            return Result.success(fallback)
        }
        if (!PermissionHelper.hasDiscoveryPermission(context)) {
            _lastError.value = ShareDropError.PermissionDenied("Nearby Wi-Fi")
            return Result.failure(SecurityException("Missing permission for LocalOnlyHotspot"))
        }
        stopLocalHotspot()
        _status.value = ConnectionStatus.CONNECTING

        return suspendCancellableCoroutine { cont ->
            try {
                mgr.startLocalOnlyHotspot(
                    object : WifiManager.LocalOnlyHotspotCallback() {
                        override fun onStarted(res: WifiManager.LocalOnlyHotspotReservation) {
                            reservation = res
                            val ssid = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                res.softApConfiguration.ssid
                            } else {
                                @Suppress("DEPRECATION")
                                res.wifiConfiguration?.SSID
                            }
                            val passphrase = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                res.softApConfiguration.passphrase
                            } else {
                                @Suppress("DEPRECATION")
                                res.wifiConfiguration?.preSharedKey
                            }
                            val info = HotspotInfo(
                                isActive = true,
                                ssid = ssid,
                                passphrase = passphrase,
                                requiresManualSetup = false,
                                instruction = "Have the other device join this hotspot Wi-Fi network, then scan your QR code."
                            )
                            _hotspotInfo.value = info
                            _status.value = ConnectionStatus.CONNECTED
                            if (cont.isActive) cont.resume(Result.success(info))
                        }

                        override fun onStopped() {
                            reservation = null
                            _hotspotInfo.value = HotspotInfo()
                            _status.value = ConnectionStatus.IDLE
                        }

                        override fun onFailed(reason: Int) {
                            val fallback = HotspotInfo(
                                isActive = false,
                                requiresManualSetup = true,
                                instruction = "Automatic hotspot couldn't start (code $reason). Enable your device's Mobile Hotspot manually in Settings, then connect the peer to it."
                            )
                            _hotspotInfo.value = fallback
                            _status.value = ConnectionStatus.ERROR
                            _lastError.value = ShareDropError.UnsupportedMethod("Automatic Local Hotspot")
                            if (cont.isActive) cont.resume(Result.success(fallback))
                        }
                    },
                    Handler(Looper.getMainLooper())
                )
            } catch (e: Exception) {
                val fallback = HotspotInfo(
                    isActive = false,
                    requiresManualSetup = true,
                    instruction = "Enable your device's Mobile Hotspot manually in System Settings, then let the other device join it."
                )
                _hotspotInfo.value = fallback
                _status.value = ConnectionStatus.ERROR
                if (cont.isActive) cont.resume(Result.success(fallback))
            }
        }
    }

    fun stopLocalHotspot() {
        runCatching { reservation?.close() }
        reservation = null
        _hotspotInfo.value = HotspotInfo()
        if (_status.value == ConnectionStatus.CONNECTED) {
            _status.value = ConnectionStatus.IDLE
        }
    }

    override suspend fun stopAdvertising() {
        stopLocalHotspot()
    }

    override suspend fun startDiscovery(): Result<Unit> {
        return Result.success(Unit)
    }

    override suspend fun stopDiscovery() {}

    override suspend fun connect(peer: PeerDevice, timeoutMs: Long): Result<PeerDevice> {
        return Result.success(peer.copy(method = ConnectionMethod.HOTSPOT))
    }

    override suspend fun disconnect() {
        stopLocalHotspot()
    }

    override fun release() {
        stopLocalHotspot()
    }
}
