package com.example.sharedrop.domain

import com.example.sharedrop.core.ShareDropError
import kotlinx.coroutines.flow.StateFlow

/**
 * Common contract implemented by LocalWifiConnectionAdapter,
 * WiFiDirectConnectionAdapter, and HotspotConnectionAdapter.
 */
interface ConnectionAdapter {
    val method: ConnectionMethod
    val status: StateFlow<ConnectionStatus>
    val discoveredPeers: StateFlow<List<PeerDevice>>
    val lastError: StateFlow<ShareDropError?>

    fun checkCapability(): MethodCapability
    suspend fun startAdvertising(deviceName: String, port: Int): Result<Unit>
    suspend fun stopAdvertising()
    suspend fun startDiscovery(): Result<Unit>
    suspend fun stopDiscovery()
    suspend fun connect(peer: PeerDevice, timeoutMs: Long = 15_000L): Result<PeerDevice>
    suspend fun disconnect()
    fun release()
}
