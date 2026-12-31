package com.example.sharedrop.domain

import com.example.sharedrop.core.ShareDropError

enum class ConnectionMethod(val label: String, val shortLabel: String) {
    LOCAL_WIFI("Local Wi-Fi", "Wi-Fi"),
    WIFI_DIRECT("Wi-Fi Direct", "Direct"),
    HOTSPOT("Local Hotspot", "Hotspot"),
    WEB_SHARE("Web Share", "Web")
}

enum class TransferDirection(val label: String) {
    SEND("Sent"),
    RECEIVE("Received")
}

enum class TransferStatus(val label: String) {
    PENDING("Pending"),
    PAIRING("Pairing"),
    IN_PROGRESS("Transferring"),
    VERIFYING("Verifying"),
    PAUSED("Paused"),
    COMPLETED("Completed"),
    FAILED("Failed"),
    CANCELLED("Cancelled")
}

enum class FileCategory(val label: String) {
    PHOTOS("Photos"),
    VIDEOS("Videos"),
    AUDIO("Audio"),
    DOCUMENTS("Documents"),
    APKS("APKs"),
    ARCHIVES("ZIP"),
    OTHER("Other")
}

enum class FileSortOrder(val label: String) {
    NAME_ASC("Name (A–Z)"),
    DATE_DESC("Newest first"),
    SIZE_DESC("Largest first")
}

enum class ThemeMode(val label: String) {
    SYSTEM("System Default"),
    DARK("Dark"),
    LIGHT("Light")
}

data class SharedFileItem(
    val id: String,
    val uriString: String,
    val name: String,
    val sizeBytes: Long,
    val mimeType: String,
    val category: FileCategory,
    val lastModified: Long = System.currentTimeMillis(),
    val localPath: String? = null,
    val isReceived: Boolean = false
)

data class StorageSummary(
    val totalBytes: Long,
    val availableBytes: Long,
    val usedBytes: Long,
    val shareDropBytes: Long
)

data class PeerDevice(
    val id: String,
    val name: String,
    val host: String?,
    val port: Int = 45880,
    val method: ConnectionMethod,
    val deviceAddress: String? = null,
    val isTrusted: Boolean = false,
    val isReachable: Boolean = true,
    val signalHint: String = "Nearby",
    val lastSeenAt: Long = System.currentTimeMillis()
)

data class PairingPayload(
    val protocolVersion: Int = CURRENT_PROTOCOL_VERSION,
    val sessionId: String,
    val host: String,
    val port: Int,
    val token: String,
    val expiresAtEpochMs: Long,
    val deviceName: String,
    val method: ConnectionMethod = ConnectionMethod.LOCAL_WIFI
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean = nowMs > expiresAtEpochMs

    companion object {
        const val CURRENT_PROTOCOL_VERSION = 1
        const val DEFAULT_TTL_MS = 5 * 60 * 1000L // 5 minutes
    }
}

data class PairingConfirmationRequest(
    val sessionId: String,
    val peerName: String,
    val peerDeviceId: String,
    val method: ConnectionMethod,
    val sasCode: String,
    val fileCount: Int,
    val totalBytes: Long,
    val isOutgoing: Boolean = false
)

data class TransferProgressItem(
    val transferId: String,
    val fileName: String,
    val fileSize: Long,
    val bytesTransferred: Long,
    val speedBytesPerSec: Long,
    val etaSeconds: Long,
    val status: TransferStatus,
    val peerName: String,
    val direction: TransferDirection,
    val method: ConnectionMethod,
    val completedFiles: Int = 0,
    val totalFiles: Int = 1,
    val checksumVerified: Boolean = false,
    val errorMessage: String? = null,
    val startedAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val progressFraction: Float
        get() = if (fileSize <= 0L) 0f else (bytesTransferred.toFloat() / fileSize.toFloat()).coerceIn(0f, 1f)

    val percent: Int
        get() = (progressFraction * 100).toInt().coerceIn(0, 100)
}

data class GroupRecipientProgress(
    val device: PeerDevice,
    val transferId: String,
    val progress: TransferProgressItem
)

data class GroupTransferState(
    val groupId: String,
    val totalFiles: Int,
    val totalBytesPerPeer: Long,
    val recipients: List<GroupRecipientProgress>,
    val isRunning: Boolean
) {
    val overallProgressFraction: Float
        get() = if (recipients.isEmpty()) 0f else recipients.map { it.progress.progressFraction }.average().toFloat()

    val completedCount: Int
        get() = recipients.count { it.progress.status == TransferStatus.COMPLETED }

    val failedCount: Int
        get() = recipients.count { it.progress.status == TransferStatus.FAILED }
}

data class TransferHistoryRecord(
    val transferId: String,
    val fileName: String,
    val fileSize: Long,
    val fileType: String,
    val peerName: String,
    val direction: TransferDirection,
    val method: ConnectionMethod,
    val status: TransferStatus,
    val timestamp: Long,
    val completedAt: Long?,
    val errorMessage: String?,
    val fileCount: Int = 1,
    val checksumHex: String? = null
)

data class ReceivedTextMessage(
    val id: String,
    val text: String,
    val peerName: String,
    val peerDeviceId: String,
    val direction: TransferDirection = TransferDirection.RECEIVE,
    val timestamp: Long = System.currentTimeMillis()
) {
    val isUrl: Boolean
        get() {
            val trimmed = text.trim()
            return (trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)) &&
                !trimmed.contains(' ') && !trimmed.contains('\n')
        }
}

data class InstalledAppItem(
    val packageName: String,
    val label: String,
    val versionName: String,
    val apkPath: String,
    val sizeBytes: Long
)

data class WebShareClientRequest(
    val requestId: String,
    val remoteAddress: String,
    val userAgent: String,
    val requestedAt: Long = System.currentTimeMillis()
)

data class WebShareClipboardMessage(
    val id: String,
    val text: String,
    val fromBrowser: Boolean,
    val senderLabel: String,
    val timestamp: Long = System.currentTimeMillis()
)

data class WebShareState(
    val isRunning: Boolean = false,
    val url: String? = null,
    val token: String? = null,
    val expiresAtMs: Long = 0L,
    val sharedFiles: List<SharedFileItem> = emptyList(),
    val pendingClients: List<WebShareClientRequest> = emptyList(),
    val approvedClientsCount: Int = 0,
    val receivedCount: Int = 0,
    val sentCount: Int = 0,
    val recentEvents: List<String> = emptyList(),
    val clipboardMessages: List<WebShareClipboardMessage> = emptyList(),
    val pinEnabled: Boolean = false,
    val accessPin: String = "",
    val error: ShareDropError? = null
)

data class HotspotInfo(
    val isActive: Boolean = false,
    val ssid: String? = null,
    val passphrase: String? = null,
    val requiresManualSetup: Boolean = false,
    val instruction: String = ""
)

data class AppSettings(
    val deviceName: String = "RimiWire Send Android",
    val themeMode: ThemeMode = ThemeMode.DARK,
    val defaultFolderLabel: String = "Gallery & Downloads/ShareDrop",
    val customSaveFolderUri: String? = null,
    val autoAcceptTrusted: Boolean = false,
    val transferNotifications: Boolean = true,
    val autoReconnect: Boolean = true,
    val maxConcurrentTransfers: Int = 2,
    val webShareTimeoutMinutes: Int = 10,
    val webSharePinEnabled: Boolean = false,
    val hapticFeedbackEnabled: Boolean = true,
    val transferSoundEnabled: Boolean = true,
    val onboardingCompleted: Boolean = false,
    val autoCheckUpdates: Boolean = true,
    val skippedUpdateVersion: String? = null
)

enum class ConnectionStatus {
    IDLE,
    DISCOVERING,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    ERROR,
    UNAVAILABLE
}

data class MethodCapability(
    val method: ConnectionMethod,
    val isSupported: Boolean,
    val isAvailable: Boolean,
    val statusMessage: String
)
