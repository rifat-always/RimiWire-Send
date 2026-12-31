package com.example.sharedrop.connection

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import com.example.sharedrop.core.NetworkUtils
import com.example.sharedrop.core.ShareDropError
import com.example.sharedrop.core.ShareDropLogger
import com.example.sharedrop.domain.ConnectionAdapter
import com.example.sharedrop.domain.ConnectionMethod
import com.example.sharedrop.domain.ConnectionStatus
import com.example.sharedrop.domain.MethodCapability
import com.example.sharedrop.domain.PeerDevice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Dual-mode local Wi-Fi & Hotspot peer discovery adapter:
 * 1) Instant UDP broadcast/probe beacons (sub-second discovery on Wi-Fi & hotspots).
 * 2) Android NSD/mDNS registration & sequential queued resolution as complement.
 */
class LocalWifiConnectionAdapter(
    private val context: Context,
    private val ownDeviceId: String
) : ConnectionAdapter {

    override val method: ConnectionMethod = ConnectionMethod.LOCAL_WIFI

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val nsdManager: NsdManager? =
        context.applicationContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val wifiManager: WifiManager? =
        context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager

    private val _status = MutableStateFlow(ConnectionStatus.IDLE)
    override val status: StateFlow<ConnectionStatus> = _status.asStateFlow()

    private val _discoveredPeers = MutableStateFlow<List<PeerDevice>>(emptyList())
    override val discoveredPeers: StateFlow<List<PeerDevice>> = _discoveredPeers.asStateFlow()

    private val _lastError = MutableStateFlow<ShareDropError?>(null)
    override val lastError: StateFlow<ShareDropError?> = _lastError.asStateFlow()

    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var registeredServiceName: String? = null

    private val nsdPeersMap = ConcurrentHashMap<String, PeerDevice>()
    private val udpPeersMap = ConcurrentHashMap<String, PeerDevice>()
    private val resolveQueue = ConcurrentLinkedQueue<NsdServiceInfo>()
    private val isResolving = AtomicBoolean(false)

    // UDP beacon state
    @Volatile
    private var isAdvertisingActive = false
    @Volatile
    private var isDiscoveringActive = false
    @Volatile
    private var advertisedName: String = "RimiWire Send"
    @Volatile
    private var advertisedPort: Int = 45880

    private var udpSocket: DatagramSocket? = null
    private var udpListenerJob: Job? = null
    private var udpAdvertiseJob: Job? = null
    private var udpProbeJob: Job? = null

    override fun checkCapability(): MethodCapability {
        val supported = nsdManager != null
        val available = NetworkUtils.isConnectedToWifiOrLan(context)
        val msg = when {
            !available -> "Connect to a Wi-Fi network or hotspot"
            else -> "Ready on ${NetworkUtils.getLocalIpAddress() ?: "local Wi-Fi"}"
        }
        return MethodCapability(method, supported || available, available, msg)
    }

    override suspend fun startAdvertising(deviceName: String, port: Int): Result<Unit> {
        val sanitizedName = deviceName.replace(Regex("[^A-Za-z0-9 _-]"), "").trim().take(24)
            .ifBlank { "RimiWire Send" }
        advertisedName = sanitizedName
        advertisedPort = port
        isAdvertisingActive = true

        acquireMulticastLock()
        ensureUdpListenerRunning()
        startUdpAdvertiseLoop()

        // Also register NSD/mDNS alongside instant UDP beacons
        val mgr = nsdManager
        if (mgr != null) {
            unregisterNsdOnly()
            runCatching {
                val serviceInfo = NsdServiceInfo().apply {
                    serviceName = "SD_${sanitizedName}_${ownDeviceId.take(6)}"
                    serviceType = SERVICE_TYPE
                    setPort(port)
                    setAttribute("id", ownDeviceId)
                    setAttribute("name", sanitizedName)
                    setAttribute("ver", "1")
                }
                val listener = object : NsdManager.RegistrationListener {
                    override fun onServiceRegistered(info: NsdServiceInfo) {
                        registeredServiceName = info.serviceName
                        ShareDropLogger.d(TAG, "NSD registered: ${info.serviceName}:$port")
                    }

                    override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                        ShareDropLogger.w(TAG, "NSD register failed: code=$errorCode")
                    }

                    override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {
                        registeredServiceName = null
                    }

                    override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                        ShareDropLogger.w(TAG, "NSD unregister failed: code=$errorCode")
                    }
                }
                registrationListener = listener
                mgr.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, listener)
            }.onFailure {
                ShareDropLogger.w(TAG, "NSD register skipped: ${it.message}")
            }
        }
        return Result.success(Unit)
    }

    override suspend fun stopAdvertising() {
        isAdvertisingActive = false
        udpAdvertiseJob?.cancel()
        udpAdvertiseJob = null
        unregisterNsdOnly()
        closeUdpSocketIfIdle()
    }

    private fun unregisterNsdOnly() {
        val mgr = nsdManager ?: return
        val listener = registrationListener ?: return
        registrationListener = null
        runCatching { mgr.unregisterService(listener) }
    }

    override suspend fun startDiscovery(): Result<Unit> {
        if (!NetworkUtils.isWifiEnabled(context)) {
            _status.value = ConnectionStatus.ERROR
            _lastError.value = ShareDropError.WifiUnavailable
            return Result.failure(IllegalStateException("Wi-Fi off"))
        }
        stopNsdDiscoveryOnly()
        udpProbeJob?.cancel()
        isDiscoveringActive = true
        _lastError.value = null
        _status.value = ConnectionStatus.DISCOVERING

        acquireMulticastLock()
        ensureUdpListenerRunning()
        startUdpProbeLoop()

        val mgr = nsdManager
        if (mgr != null) {
            runCatching {
                val listener = object : NsdManager.DiscoveryListener {
                    override fun onDiscoveryStarted(regType: String) {
                        ShareDropLogger.d(TAG, "NSD discovery started for $regType")
                        _status.value = ConnectionStatus.DISCOVERING
                    }

                    override fun onServiceFound(service: NsdServiceInfo) {
                        if (!service.serviceType.contains("_sharedrop._tcp")) return
                        if (service.serviceName == registeredServiceName) return
                        if (service.serviceName.endsWith("_${ownDeviceId.take(6)}")) return
                        enqueueResolve(mgr, service)
                    }

                    override fun onServiceLost(service: NsdServiceInfo) {
                        nsdPeersMap.remove(service.serviceName)
                        publishMergedPeers()
                    }

                    override fun onDiscoveryStopped(serviceType: String) {
                        if (!isDiscoveringActive && _status.value == ConnectionStatus.DISCOVERING) {
                            _status.value = ConnectionStatus.IDLE
                        }
                    }

                    override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                        ShareDropLogger.w(TAG, "NSD discovery start failed ($errorCode); UDP still active")
                        runCatching { mgr.stopServiceDiscovery(this) }
                    }

                    override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                        runCatching { mgr.stopServiceDiscovery(this) }
                    }
                }
                discoveryListener = listener
                mgr.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
            }.onFailure {
                ShareDropLogger.w(TAG, "NSD discovery skipped: ${it.message}")
            }
        }
        return Result.success(Unit)
    }

    private fun enqueueResolve(mgr: NsdManager, service: NsdServiceInfo) {
        resolveQueue.offer(service)
        processNextResolve(mgr)
    }

    @Suppress("DEPRECATION")
    private fun processNextResolve(mgr: NsdManager) {
        if (!isResolving.compareAndSet(false, true)) return
        val service = resolveQueue.poll()
        if (service == null) {
            isResolving.set(false)
            return
        }
        try {
            mgr.resolveService(service, object : NsdManager.ResolveListener {
                override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                    ShareDropLogger.w(TAG, "Resolve failed for ${serviceInfo.serviceName}: $errorCode")
                    isResolving.set(false)
                    processNextResolve(mgr)
                }

                override fun onServiceResolved(resolved: NsdServiceInfo) {
                    val attrs = resolved.attributes
                    val remoteId = attrs["id"]?.toString(Charsets.UTF_8) ?: resolved.serviceName
                    if (remoteId != ownDeviceId) {
                        val displayName = attrs["name"]?.toString(Charsets.UTF_8)
                            ?.ifBlank { null }
                            ?: resolved.serviceName.removePrefix("SD_")
                        val hostAddress = resolved.host?.hostAddress
                        if (hostAddress != null && NetworkUtils.isPrivateLanIp(hostAddress)) {
                            nsdPeersMap[resolved.serviceName] = PeerDevice(
                                id = remoteId,
                                name = displayName,
                                host = hostAddress,
                                port = resolved.port,
                                method = ConnectionMethod.LOCAL_WIFI,
                                signalHint = "Same Wi-Fi",
                                lastSeenAt = System.currentTimeMillis()
                            )
                            publishMergedPeers()
                        }
                    }
                    isResolving.set(false)
                    processNextResolve(mgr)
                }
            })
        } catch (e: Exception) {
            ShareDropLogger.w(TAG, "Failed calling resolveService", e)
            isResolving.set(false)
            processNextResolve(mgr)
        }
    }

    override suspend fun stopDiscovery() {
        isDiscoveringActive = false
        udpProbeJob?.cancel()
        udpProbeJob = null
        resolveQueue.clear()
        isResolving.set(false)
        stopNsdDiscoveryOnly()
        closeUdpSocketIfIdle()
        if (_status.value == ConnectionStatus.DISCOVERING) {
            _status.value = ConnectionStatus.IDLE
        }
    }

    private fun stopNsdDiscoveryOnly() {
        val mgr = nsdManager
        val listener = discoveryListener
        discoveryListener = null
        if (mgr != null && listener != null) {
            runCatching { mgr.stopServiceDiscovery(listener) }
        }
    }

    private fun ensureUdpListenerRunning() {
        if (udpListenerJob?.isActive == true && udpSocket?.isClosed == false) return
        udpListenerJob?.cancel()
        udpListenerJob = scope.launch {
            try {
                val socket = DatagramSocket(null).apply {
                    reuseAddress = true
                    broadcast = true
                    bind(InetSocketAddress(BEACON_PORT))
                }
                udpSocket = socket
                val buffer = ByteArray(1024)
                while (isActive && !socket.isClosed) {
                    val packet = DatagramPacket(buffer, buffer.size)
                    try {
                        socket.receive(packet)
                    } catch (_: Exception) {
                        break
                    }
                    val senderIp = packet.address?.hostAddress ?: continue
                    if (!NetworkUtils.isPrivateLanIp(senderIp)) continue
                    val raw = String(packet.data, 0, packet.length, Charsets.UTF_8)
                    val json = runCatching { JSONObject(raw) }.getOrNull() ?: continue
                    val remoteId = json.optString("id")
                    if (remoteId.isBlank() || remoteId == ownDeviceId) continue

                    when (json.optString("type")) {
                        TYPE_DISCOVER -> {
                            if (isAdvertisingActive) {
                                // Reply immediately both directly to the requester and broadcast
                                sendUdpBeaconTo(socket, buildHerePayload(), packet.address, BEACON_PORT)
                            }
                        }
                        TYPE_HERE -> {
                            val name = json.optString("name").ifBlank { "RimiWire Send Device" }.take(32)
                            val port = json.optInt("port", 45880)
                            if (port in 1024..65535) {
                                udpPeersMap[remoteId] = PeerDevice(
                                    id = remoteId,
                                    name = name,
                                    host = senderIp,
                                    port = port,
                                    method = ConnectionMethod.LOCAL_WIFI,
                                    signalHint = "Same Wi-Fi",
                                    lastSeenAt = System.currentTimeMillis()
                                )
                                publishMergedPeers()
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                ShareDropLogger.w(TAG, "UDP discovery listener stopped: ${e.message}")
            }
        }
    }

    private fun startUdpAdvertiseLoop() {
        udpAdvertiseJob?.cancel()
        udpAdvertiseJob = scope.launch {
            // Immediate burst so any scanning sender sees this device right away
            val burstDelays = listOf(0L, 250L, 600L)
            for (waitMs in burstDelays) {
                if (waitMs > 0L) delay(waitMs)
                if (!isActive || !isAdvertisingActive) return@launch
                broadcastUdpPacket(buildHerePayload())
            }
            while (isActive && isAdvertisingActive) {
                delay(ADVERTISE_INTERVAL_MS)
                broadcastUdpPacket(buildHerePayload())
            }
        }
    }

    private fun startUdpProbeLoop() {
        udpProbeJob?.cancel()
        udpProbeJob = scope.launch {
            val probe = JSONObject().apply {
                put("type", TYPE_DISCOVER)
                put("id", ownDeviceId)
            }.toString().toByteArray(Charsets.UTF_8)

            // Rapid initial probe so already-open receivers appear instantly
            broadcastUdpPacket(probe)
            delay(350L)
            if (isActive && isDiscoveringActive) broadcastUdpPacket(probe)

            while (isActive && isDiscoveringActive) {
                delay(PROBE_INTERVAL_MS)
                pruneStaleUdpPeers()
                broadcastUdpPacket(probe)
            }
        }
    }

    private fun buildHerePayload(): ByteArray {
        return JSONObject().apply {
            put("type", TYPE_HERE)
            put("id", ownDeviceId)
            put("name", advertisedName)
            put("port", advertisedPort)
        }.toString().toByteArray(Charsets.UTF_8)
    }

    private fun broadcastUdpPacket(payload: ByteArray) {
        val targets = collectBroadcastAddresses()
        val socket = udpSocket?.takeIf { !it.isClosed }
        if (socket != null) {
            targets.forEach { target -> sendUdpBeaconTo(socket, payload, target, BEACON_PORT) }
        } else {
            runCatching {
                DatagramSocket().use { temp ->
                    temp.broadcast = true
                    targets.forEach { target -> sendUdpBeaconTo(temp, payload, target, BEACON_PORT) }
                }
            }
        }
    }

    private fun sendUdpBeaconTo(
        socket: DatagramSocket,
        payload: ByteArray,
        address: InetAddress,
        port: Int
    ) {
        runCatching {
            val packet = DatagramPacket(payload, payload.size, address, port)
            socket.send(packet)
        }
    }

    private fun collectBroadcastAddresses(): List<InetAddress> {
        val result = linkedSetOf<InetAddress>()
        runCatching { result.add(InetAddress.getByName("255.255.255.255")) }
        runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            for (iface in interfaces) {
                if (!iface.isUp || iface.isLoopback || iface.isVirtual) continue
                for (ifAddr in iface.interfaceAddresses) {
                    val bcast = ifAddr.broadcast
                    if (bcast is Inet4Address) {
                        result.add(bcast)
                    }
                }
            }
        }
        return result.toList()
    }

    private fun pruneStaleUdpPeers() {
        val cutoff = System.currentTimeMillis() - STALE_PEER_TIMEOUT_MS
        val removed = udpPeersMap.entries.removeIf { it.value.lastSeenAt < cutoff }
        if (removed) publishMergedPeers()
    }

    private fun publishMergedPeers() {
        val merged = linkedMapOf<String, PeerDevice>()
        nsdPeersMap.values.forEach { merged[it.id] = it }
        udpPeersMap.values.forEach { merged[it.id] = it }
        _discoveredPeers.value = merged.values.sortedByDescending { it.lastSeenAt }
    }

    private fun closeUdpSocketIfIdle() {
        if (!isAdvertisingActive && !isDiscoveringActive) {
            udpListenerJob?.cancel()
            udpListenerJob = null
            runCatching { udpSocket?.close() }
            udpSocket = null
            releaseMulticastLock()
        }
    }

    override suspend fun connect(peer: PeerDevice, timeoutMs: Long): Result<PeerDevice> {
        if (peer.host.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("Missing host for peer ${peer.name}"))
        }
        _status.value = ConnectionStatus.CONNECTED
        return Result.success(peer)
    }

    override suspend fun disconnect() {
        _status.value = ConnectionStatus.IDLE
    }

    override fun release() {
        isAdvertisingActive = false
        isDiscoveringActive = false
        udpAdvertiseJob?.cancel()
        udpProbeJob?.cancel()
        udpListenerJob?.cancel()
        runCatching { udpSocket?.close() }
        udpSocket = null
        resolveQueue.clear()
        val mgr = nsdManager
        registrationListener?.let { listener ->
            registrationListener = null
            runCatching { mgr?.unregisterService(listener) }
        }
        discoveryListener?.let { listener ->
            discoveryListener = null
            runCatching { mgr?.stopServiceDiscovery(listener) }
        }
        releaseMulticastLock()
    }

    private fun acquireMulticastLock() {
        runCatching {
            if (multicastLock == null) {
                multicastLock = wifiManager?.createMulticastLock("RimiWireSendNsdLock")?.apply {
                    setReferenceCounted(false)
                }
            }
            if (multicastLock?.isHeld == false) {
                multicastLock?.acquire()
            }
        }
    }

    private fun releaseMulticastLock() {
        runCatching {
            if (multicastLock?.isHeld == true) {
                multicastLock?.release()
            }
        }
    }

    companion object {
        private const val TAG = "LocalWifiNsd"
        const val SERVICE_TYPE = "_sharedrop._tcp."
        private const val BEACON_PORT = 45882
        private const val TYPE_HERE = "HERE"
        private const val TYPE_DISCOVER = "DISCOVER"
        private const val ADVERTISE_INTERVAL_MS = 1_500L
        private const val PROBE_INTERVAL_MS = 2_000L
        private const val STALE_PEER_TIMEOUT_MS = 12_000L
    }
}
