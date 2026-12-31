package com.example.sharedrop.domain

import kotlinx.coroutines.flow.Flow

interface TransferRepository {
    fun observeHistory(): Flow<List<TransferHistoryRecord>>
    fun observeTransferById(transferId: String): Flow<TransferHistoryRecord?>
    suspend fun recordTransferStart(record: TransferHistoryRecord, files: List<SharedFileItem>)
    suspend fun updateTransferStatus(
        transferId: String,
        status: TransferStatus,
        completedAt: Long? = null,
        errorMessage: String? = null,
        checksumHex: String? = null
    )
    suspend fun clearHistory()
    suspend fun deleteTransfer(transferId: String)
    suspend fun getFilesForTransfer(transferId: String): List<SharedFileItem>
}

interface DeviceRepository {
    fun observeTrustedDevices(): Flow<List<PeerDevice>>
    suspend fun upsertDevice(device: PeerDevice)
    suspend fun setTrusted(deviceId: String, trusted: Boolean)
    suspend fun renameDevice(deviceId: String, newName: String)
    suspend fun removeDevice(deviceId: String)
    suspend fun isTrusted(deviceId: String): Boolean
}

interface GroupRepository {
    suspend fun createGroup(groupId: String, name: String, members: List<PeerDevice>)
    suspend fun updateMemberStatus(groupId: String, deviceId: String, status: TransferStatus)
}

interface SettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun updateTheme(mode: ThemeMode)
    suspend fun updateDeviceName(name: String)
    suspend fun updateDefaultFolder(label: String)
    suspend fun updateCustomSaveFolder(uri: String?, label: String?)
    suspend fun updateAutoAcceptTrusted(enabled: Boolean)
    suspend fun updateTransferNotifications(enabled: Boolean)
    suspend fun updateAutoReconnect(enabled: Boolean)
    suspend fun updateMaxConcurrentTransfers(limit: Int)
    suspend fun updateWebShareTimeout(minutes: Int)
    suspend fun updateWebSharePinEnabled(enabled: Boolean)
    suspend fun updateHapticFeedback(enabled: Boolean)
    suspend fun updateTransferSound(enabled: Boolean)
    suspend fun markOnboardingCompleted()
    suspend fun updateAutoCheckUpdates(enabled: Boolean)
    suspend fun updateSkippedUpdateVersion(version: String?)
}
