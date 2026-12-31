package com.example.sharedrop.ui.viewmodel

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.sharedrop.ShareDropContainer
import com.example.sharedrop.core.FileUtils
import com.example.sharedrop.core.FolderZipUtils
import com.example.sharedrop.core.InstalledAppsHelper
import com.example.sharedrop.core.NetworkUtils
import com.example.sharedrop.core.ShareDropError
import com.example.sharedrop.core.TransferFeedbackHelper
import com.example.sharedrop.domain.AppSettings
import com.example.sharedrop.domain.ConnectionMethod
import com.example.sharedrop.domain.ConnectionStatus
import com.example.sharedrop.domain.FileCategory
import com.example.sharedrop.domain.FileSortOrder
import com.example.sharedrop.domain.GroupTransferState
import com.example.sharedrop.domain.HotspotInfo
import com.example.sharedrop.domain.InstalledAppItem
import com.example.sharedrop.domain.MethodCapability
import com.example.sharedrop.domain.PairingConfirmationRequest
import com.example.sharedrop.domain.PairingPayload
import com.example.sharedrop.domain.PeerDevice
import com.example.sharedrop.domain.ReceivedTextMessage
import com.example.sharedrop.domain.SharedFileItem
import com.example.sharedrop.domain.StorageSummary
import com.example.sharedrop.domain.ThemeMode
import com.example.sharedrop.domain.TransferHistoryRecord
import com.example.sharedrop.domain.TransferProgressItem
import com.example.sharedrop.domain.TransferStatus
import com.example.sharedrop.domain.WebShareState
import com.example.sharedrop.pairing.QrCodeUtils
import com.example.sharedrop.update.AppUpdateInfo
import com.example.sharedrop.update.AppUpdateManager
import com.example.sharedrop.update.InstallResult
import com.example.sharedrop.update.UpdateCheckState
import com.example.sharedrop.update.UpdateDownloadState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Shared coordinator ViewModel bridging Jetpack Compose screens with
 * the RimiWire Send domain, Room database, DataStore, connection adapters,
 * encrypted TransferEngine, QR pairing, and embedded Ktor WebShareServer.
 */
class ShareDropViewModel(
    val container: ShareDropContainer
) : ViewModel() {

    private val _onboardingState = MutableStateFlow<Boolean?>(null)
    val onboardingState: StateFlow<Boolean?> = _onboardingState.asStateFlow()

    val settings: StateFlow<AppSettings> = container.settingsRepository.settings
        .onEach { _onboardingState.value = it.onboardingCompleted }
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val history: StateFlow<List<TransferHistoryRecord>> = container.transferRepository.observeHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val trustedDevices: StateFlow<List<PeerDevice>> = container.deviceRepository.observeTrustedDevices()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val discoveredPeers: StateFlow<List<PeerDevice>> = container.discoveryManager.peers
    val connectionStatus: StateFlow<ConnectionStatus> = container.discoveryManager.status
    val discoveryError: StateFlow<ShareDropError?> = container.discoveryManager.lastError
    val hotspotInfo: StateFlow<HotspotInfo> = container.connectionOrchestrator.hotspotInfo

    val isReceiverListening: StateFlow<Boolean> = container.transferEngine.isListening
    val listeningPort: StateFlow<Int> = container.transferEngine.listeningPort
    val activeTransfers: StateFlow<Map<String, TransferProgressItem>> = container.transferEngine.activeTransfers
    val groupTransfer: StateFlow<GroupTransferState?> = container.transferEngine.groupTransfer
    val pendingPairing: StateFlow<PairingConfirmationRequest?> = container.transferEngine.pendingPairing
    val pendingReceivedText: StateFlow<ReceivedTextMessage?> = container.transferEngine.pendingReceivedText
    val webShareState: StateFlow<WebShareState> = container.webShareServer.state

    private val _selectedFiles = MutableStateFlow<List<SharedFileItem>>(emptyList())
    val selectedFiles: StateFlow<List<SharedFileItem>> = _selectedFiles.asStateFlow()

    private val _fileManagerFiles = MutableStateFlow<List<SharedFileItem>>(emptyList())
    val fileManagerFiles: StateFlow<List<SharedFileItem>> = _fileManagerFiles.asStateFlow()

    private val _storageSummary = MutableStateFlow(container.fileRepository.storageSummary())
    val storageSummary: StateFlow<StorageSummary> = _storageSummary.asStateFlow()

    private val _activePairingPayload = MutableStateFlow<PairingPayload?>(null)
    val activePairingPayload: StateFlow<PairingPayload?> = _activePairingPayload.asStateFlow()

    private val _scannedPairingPayload = MutableStateFlow<PairingPayload?>(null)
    val scannedPairingPayload: StateFlow<PairingPayload?> = _scannedPairingPayload.asStateFlow()

    private val _pendingSendPeer = MutableStateFlow<PeerDevice?>(null)
    val pendingSendPeer: StateFlow<PeerDevice?> = _pendingSendPeer.asStateFlow()

    private val _lastError = MutableStateFlow<ShareDropError?>(null)
    val lastError: StateFlow<ShareDropError?> = _lastError.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _capabilities = MutableStateFlow<List<MethodCapability>>(emptyList())
    val capabilities: StateFlow<List<MethodCapability>> = _capabilities.asStateFlow()

    private val _updateState = MutableStateFlow<UpdateCheckState>(UpdateCheckState.Idle)
    val updateState: StateFlow<UpdateCheckState> = _updateState.asStateFlow()

    private val _updateDownloadState = MutableStateFlow<UpdateDownloadState>(UpdateDownloadState.Idle)
    val updateDownloadState: StateFlow<UpdateDownloadState> = _updateDownloadState.asStateFlow()

    private val _showUpdateAlert = MutableStateFlow(false)
    val showUpdateAlert: StateFlow<Boolean> = _showUpdateAlert.asStateFlow()

    private var updateDownloadJob: Job? = null

    private val _pendingTextToShare = MutableStateFlow<String?>(null)
    val pendingTextToShare: StateFlow<String?> = _pendingTextToShare.asStateFlow()

    private val _zipProgress = MutableStateFlow<String?>(null)
    val zipProgress: StateFlow<String?> = _zipProgress.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppItem>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppItem>> = _installedApps.asStateFlow()

    private val _isLoadingApps = MutableStateFlow(false)
    val isLoadingApps: StateFlow<Boolean> = _isLoadingApps.asStateFlow()

    private val _isStagingApks = MutableStateFlow(false)
    val isStagingApks: StateFlow<Boolean> = _isStagingApks.asStateFlow()

    private val _tempCacheBytes = MutableStateFlow(0L)
    val tempCacheBytes: StateFlow<Long> = _tempCacheBytes.asStateFlow()

    private var alertedTagThisSession: String? = null
    private val feedbackPlayedIds = mutableSetOf<String>()

    private val _releaseHistory = MutableStateFlow<List<AppUpdateInfo>>(emptyList())
    val releaseHistory: StateFlow<List<AppUpdateInfo>> = _releaseHistory.asStateFlow()

    private val _isLoadingChangelog = MutableStateFlow(false)
    val isLoadingChangelog: StateFlow<Boolean> = _isLoadingChangelog.asStateFlow()

    private val _changelogError = MutableStateFlow<String?>(null)
    val changelogError: StateFlow<String?> = _changelogError.asStateFlow()

    init {
        container.webShareServer.customSaveFolderUriProvider = { settings.value.customSaveFolderUri }
        container.webShareServer.customSaveFolderLabelProvider = { settings.value.defaultFolderLabel }
        refreshFilesAndStorage()
        refreshCapabilities()
        startReceiverAndAdvertise()
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                AppUpdateManager.cleanupObsoleteUpdateApks(container.appContext)
            }
            refreshTempCacheSize()
        }
        viewModelScope.launch {
            val persisted = container.settingsRepository.settings.first()
            container.webShareServer.setPinLock(persisted.webSharePinEnabled)
            if (persisted.autoCheckUpdates) {
                checkForUpdatesInternal(manual = false, skippedVersion = persisted.skippedUpdateVersion)
            }
        }
        viewModelScope.launch {
            activeTransfers.collect { map ->
                val prefs = settings.value
                if (!prefs.hapticFeedbackEnabled && !prefs.transferSoundEnabled) return@collect
                map.values.forEach { item ->
                    if (item.transferId in feedbackPlayedIds) return@forEach
                    when (item.status) {
                        TransferStatus.COMPLETED -> {
                            feedbackPlayedIds.add(item.transferId)
                            TransferFeedbackHelper.playCompleted(
                                context = container.appContext,
                                hapticEnabled = prefs.hapticFeedbackEnabled,
                                soundEnabled = prefs.transferSoundEnabled
                            )
                        }
                        TransferStatus.FAILED -> {
                            feedbackPlayedIds.add(item.transferId)
                            TransferFeedbackHelper.playFailed(
                                context = container.appContext,
                                hapticEnabled = prefs.hapticFeedbackEnabled,
                                soundEnabled = prefs.transferSoundEnabled
                            )
                        }
                        else -> Unit
                    }
                }
            }
        }
    }

    fun startReceiverAndAdvertise() {
        container.transferEngine.startReceiverServer(
            deviceNameProvider = { settings.value.deviceName },
            autoAcceptTrustedProvider = { settings.value.autoAcceptTrusted },
            notificationsEnabledProvider = { settings.value.transferNotifications },
            customSaveFolderUriProvider = { settings.value.customSaveFolderUri },
            customSaveFolderLabelProvider = { settings.value.defaultFolderLabel }
        )
        viewModelScope.launch {
            container.connectionOrchestrator.startAdvertising(
                deviceName = settings.value.deviceName,
                port = container.transferEngine.listeningPort.value
            )
        }
    }

    fun announceReceiverNow() {
        if (!isReceiverListening.value) {
            startReceiverAndAdvertise()
        } else {
            viewModelScope.launch {
                container.connectionOrchestrator.startAdvertising(
                    deviceName = settings.value.deviceName,
                    port = container.transferEngine.listeningPort.value
                )
            }
        }
    }

    fun stopReceiverAndAdvertise() {
        container.transferEngine.stopReceiverServer()
        viewModelScope.launch {
            container.connectionOrchestrator.stopAdvertising()
        }
    }

    fun selectRecipientForConfirmation(peer: PeerDevice) {
        _pendingSendPeer.value = peer
    }

    fun clearPendingRecipient() {
        _pendingSendPeer.value = null
    }

    fun refreshCapabilities() {
        _capabilities.value = container.discoveryManager.capabilities()
    }

    fun refreshFilesAndStorage(
        category: FileCategory? = null,
        query: String = "",
        sortOrder: FileSortOrder = FileSortOrder.DATE_DESC
    ) {
        viewModelScope.launch {
            _fileManagerFiles.value = container.fileRepository.listReceivedFiles(category, query, sortOrder)
            _storageSummary.value = container.fileRepository.storageSummary()
        }
    }

    fun localIpAddress(): String? = NetworkUtils.getLocalIpAddress()

    fun addPickedUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val existing = _selectedFiles.value.map { it.uriString }.toSet()
        val added = uris.mapNotNull { uri ->
            if (uri.toString() in existing) null
            else FileUtils.inspectUri(container.appContext.contentResolver, uri)
        }
        if (added.isNotEmpty()) {
            _selectedFiles.update { it + added }
            container.webShareServer.setSharedFiles(_selectedFiles.value)
        }
    }

    fun toggleSelectFile(item: SharedFileItem) {
        _selectedFiles.update { list ->
            val updated = if (list.any { it.id == item.id || it.uriString == item.uriString }) {
                list.filterNot { it.id == item.id || it.uriString == item.uriString }
            } else {
                list + item
            }
            container.webShareServer.setSharedFiles(updated)
            updated
        }
    }

    fun selectAllFiles(items: List<SharedFileItem>) {
        _selectedFiles.value = items
        container.webShareServer.setSharedFiles(items)
    }

    fun clearSelectedFiles() {
        _selectedFiles.value = emptyList()
        container.webShareServer.setSharedFiles(emptyList())
    }

    fun startDiscovery() {
        refreshCapabilities()
        viewModelScope.launch {
            container.discoveryManager.scan()
        }
    }

    fun stopDiscovery() {
        viewModelScope.launch {
            container.discoveryManager.stop()
        }
    }

    fun startLocalHotspot() {
        viewModelScope.launch {
            container.connectionOrchestrator.startHotspot()
            refreshCapabilities()
        }
    }

    fun stopLocalHotspot() {
        container.connectionOrchestrator.stopHotspot()
        refreshCapabilities()
    }

    fun generatePairingQr(method: ConnectionMethod = ConnectionMethod.LOCAL_WIFI): PairingPayload {
        val payload = container.transferEngine.issuePairingPayload(
            deviceName = settings.value.deviceName,
            method = method
        )
        _activePairingPayload.value = payload
        return payload
    }

    fun onQrScanned(rawContent: String): Result<PairingPayload> {
        val result = QrCodeUtils.decodeAndValidatePayload(rawContent)
        result.onSuccess { payload ->
            _scannedPairingPayload.value = payload
            _lastError.value = null
        }.onFailure { err ->
            _lastError.value = ShareDropError.InvalidQrCode(err.message ?: "Malformed QR code")
        }
        return result
    }

    fun sendToScannedQrPeer(): String? {
        val payload = _scannedPairingPayload.value ?: return null
        val files = _selectedFiles.value
        if (files.isEmpty()) {
            _lastError.value = ShareDropError.FileReadFailure("Select at least one file first")
            return null
        }
        val peer = PeerDevice(
            id = "qr_${payload.sessionId}",
            name = payload.deviceName,
            host = payload.host,
            port = payload.port,
            method = payload.method,
            signalHint = "QR Paired"
        )
        return container.transferEngine.sendFilesToPeer(
            peer = peer,
            files = files,
            ownDeviceName = settings.value.deviceName,
            pairingToken = payload.token,
            sessionId = payload.sessionId,
            autoReconnect = settings.value.autoReconnect,
            notificationsEnabled = settings.value.transferNotifications
        )
    }

    fun sendToPeer(peer: PeerDevice): String? {
        val files = _selectedFiles.value
        if (files.isEmpty()) {
            _lastError.value = ShareDropError.FileReadFailure("Select at least one file to send")
            return null
        }
        val qrPayload = _scannedPairingPayload.value
        if (qrPayload != null && peer.id == "qr_${qrPayload.sessionId}") {
            _pendingSendPeer.value = null
            return sendToScannedQrPeer()
        }
        _pendingSendPeer.value = null
        return container.transferEngine.sendFilesToPeer(
            peer = peer,
            files = files,
            ownDeviceName = settings.value.deviceName,
            autoReconnect = settings.value.autoReconnect,
            notificationsEnabled = settings.value.transferNotifications
        )
    }

    fun buildPeerFromScannedQr(): PeerDevice? {
        val payload = _scannedPairingPayload.value ?: return null
        return PeerDevice(
            id = "qr_${payload.sessionId}",
            name = payload.deviceName,
            host = payload.host,
            port = payload.port,
            method = payload.method,
            signalHint = "Paired with QR"
        )
    }

    fun sendToGroup(peers: List<PeerDevice>): String? {
        val files = _selectedFiles.value
        if (files.isEmpty() || peers.isEmpty()) return null
        return container.transferEngine.sendGroupFiles(
            peers = peers,
            files = files,
            ownDeviceName = settings.value.deviceName,
            maxConcurrency = settings.value.maxConcurrentTransfers,
            autoReconnect = settings.value.autoReconnect,
            notificationsEnabled = settings.value.transferNotifications
        )
    }

    fun pauseTransfer(transferId: String) = container.transferEngine.pauseTransfer(transferId)

    fun resumeTransfer(transferId: String) = container.transferEngine.resumeTransfer(transferId)

    fun cancelTransfer(transferId: String) = container.transferEngine.cancelTransfer(transferId)

    fun cancelAllGroupTransfers() = container.transferEngine.cancelAllGroupTransfers()

    // --- Text / Clipboard & Link Sharing ---
    fun setPendingTextToShare(text: String) {
        _pendingTextToShare.value = text.trim()
    }

    fun clearPendingTextToShare() {
        _pendingTextToShare.value = null
    }

    fun sendPendingTextToPeer(peer: PeerDevice): String? {
        val text = _pendingTextToShare.value?.takeIf { it.isNotBlank() } ?: return null
        _pendingTextToShare.value = null
        return container.transferEngine.sendTextToPeer(
            peer = peer,
            text = text,
            ownDeviceName = settings.value.deviceName,
            notificationsEnabled = settings.value.transferNotifications
        )
    }

    fun dismissReceivedText() = container.transferEngine.dismissReceivedText()

    fun saveReceivedTextToFile(message: ReceivedTextMessage) {
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val temp = File.createTempFile("sharedrop_note_", ".txt", container.appContext.cacheDir)
                    temp.writeText(message.text)
                    val safeName = FileUtils.sanitizeFileName("RimiWireSend_Note_${System.currentTimeMillis()}.txt")
                    FileUtils.saveReceivedFile(
                        context = container.appContext,
                        tempFile = temp,
                        safeName = safeName,
                        mimeType = "text/plain"
                    )
                }
            }
            saved.onSuccess {
                _statusBanner.value = "Saved ${it.displayName} to ${it.folderLabel}"
                refreshFilesAndStorage()
            }.onFailure {
                _lastError.value = ShareDropError.FileReadFailure("Couldn't save text note.")
            }
        }
    }

    // --- Folder Sharing (auto-ZIP) ---
    fun addFolderTreeUri(treeUri: Uri) {
        viewModelScope.launch {
            _zipProgress.value = "Preparing folder…"
            val result = FolderZipUtils.zipFolderTree(container.appContext, treeUri) { count, currentName ->
                _zipProgress.value = "Zipping ($count): $currentName"
            }
            _zipProgress.value = null
            result.onSuccess { zipItem ->
                _selectedFiles.update { list ->
                    val updated = list + zipItem
                    container.webShareServer.setSharedFiles(updated)
                    updated
                }
                _statusBanner.value = "Added ${zipItem.name} (${FileUtils.formatBytes(zipItem.sizeBytes)})"
            }.onFailure { err ->
                _lastError.value = ShareDropError.FileReadFailure(err.message ?: "Couldn't zip folder.")
            }
        }
    }

    // --- Installed App / APK Picker ---
    fun loadInstalledApps(forceRefresh: Boolean = false) {
        if (!forceRefresh && _installedApps.value.isNotEmpty()) return
        viewModelScope.launch {
            _isLoadingApps.value = true
            _installedApps.value = InstalledAppsHelper.loadLaunchableApps(container.appContext)
            _isLoadingApps.value = false
        }
    }

    fun stageAndAddApps(apps: List<InstalledAppItem>, onDone: () -> Unit) {
        if (apps.isEmpty()) return
        viewModelScope.launch {
            _isStagingApks.value = true
            val staged = mutableListOf<SharedFileItem>()
            for (app in apps) {
                InstalledAppsHelper.stageApkForSharing(container.appContext, app)
                    .onSuccess { staged.add(it) }
            }
            _isStagingApks.value = false
            if (staged.isNotEmpty()) {
                _selectedFiles.update { current ->
                    val existingNames = current.map { it.name }.toSet()
                    val merged = current + staged.filterNot { it.name in existingNames }
                    container.webShareServer.setSharedFiles(merged)
                    merged
                }
                _statusBanner.value = "Added ${staged.size} app${if (staged.size == 1) "" else "s"} to share"
                onDone()
            } else {
                _lastError.value = ShareDropError.FileReadFailure("Couldn't read selected APK files.")
            }
        }
    }

    // --- Trusted Devices Management ---
    fun renameTrustedDevice(deviceId: String, newName: String) {
        viewModelScope.launch {
            container.deviceRepository.renameDevice(deviceId, newName)
            _statusBanner.value = "Device renamed"
        }
    }

    fun removeTrustedDevice(deviceId: String) {
        viewModelScope.launch {
            container.deviceRepository.removeDevice(deviceId)
            _statusBanner.value = "Removed from trusted devices"
        }
    }

    // --- History "Send again" ---
    fun resendFromHistory(record: TransferHistoryRecord, onReady: () -> Unit) {
        viewModelScope.launch {
            val savedItems = container.transferRepository.getFilesForTransfer(record.transferId)
            val resolved = if (savedItems.isNotEmpty()) {
                savedItems.filter { item ->
                    runCatching {
                        container.appContext.contentResolver.openInputStream(Uri.parse(item.uriString))?.use { true } ?: false
                    }.getOrDefault(false)
                }
            } else {
                // Fallback for received files: look up matching file inside RimiWire Send's received storage
                val localMatches = container.fileRepository.listReceivedFiles(query = record.fileName)
                localMatches.filter { it.name == record.fileName && (record.fileSize <= 0L || it.sizeBytes == record.fileSize) }
                    .take(1)
            }
            if (resolved.isNotEmpty()) {
                _selectedFiles.value = resolved
                container.webShareServer.setSharedFiles(resolved)
                _pendingTextToShare.value = null
                onReady()
            } else {
                _statusBanner.value = "Original file isn't available anymore. Please pick it again."
            }
        }
    }

    fun respondToPairing(sessionId: String, accepted: Boolean, trustDevice: Boolean = false, peerDeviceId: String? = null) {
        viewModelScope.launch {
            if (accepted && trustDevice && !peerDeviceId.isNullOrBlank()) {
                container.deviceRepository.setTrusted(peerDeviceId, true)
            }
            container.transferEngine.respondToPairing(sessionId, accepted)
        }
    }

    fun startWebShare() {
        container.webShareServer.customSaveFolderUriProvider = { settings.value.customSaveFolderUri }
        container.webShareServer.customSaveFolderLabelProvider = { settings.value.defaultFolderLabel }
        container.webShareServer.setSharedFiles(_selectedFiles.value)
        container.webShareServer.start(
            timeoutMinutes = settings.value.webShareTimeoutMinutes,
            requirePin = settings.value.webSharePinEnabled
        )
    }

    fun stopWebShare() = container.webShareServer.stop()

    fun regenerateWebSharePin() {
        container.webShareServer.regeneratePin()
        _statusBanner.value = "New Web Share PIN generated"
    }

    fun approveWebShareClient(requestId: String) = container.webShareServer.approveClient(requestId)

    fun rejectWebShareClient(requestId: String) = container.webShareServer.rejectClient(requestId)

    fun sendWebShareClipboard(text: String) {
        container.webShareServer.sendClipboardMessage(
            text = text,
            senderLabel = settings.value.deviceName
        )
    }

    // --- Storage Cleaner (temp cache & partial resume files) ---
    fun refreshTempCacheSize() {
        viewModelScope.launch {
            val bytes = withContext(Dispatchers.IO) {
                FileUtils.tempCacheBytes(container.appContext)
            }
            _tempCacheBytes.value = bytes
        }
    }

    fun clearTempCache() {
        viewModelScope.launch {
            val freed = withContext(Dispatchers.IO) {
                FileUtils.clearTempCache(container.appContext)
            }
            _tempCacheBytes.value = withContext(Dispatchers.IO) {
                FileUtils.tempCacheBytes(container.appContext)
            }
            _statusBanner.value = if (freed > 0L) {
                "Cleaned ${FileUtils.formatBytes(freed)} of temporary cache"
            } else {
                "Temporary cache is already clean"
            }
        }
    }

    // --- Custom Save Folder (SAF OpenDocumentTree) ---
    fun setCustomSaveFolder(treeUri: Uri) {
        viewModelScope.launch {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching {
                container.appContext.contentResolver.takePersistableUriPermission(treeUri, flags)
            }
            val label = withContext(Dispatchers.IO) {
                FileUtils.resolveTreeFolderLabel(container.appContext, treeUri)
            }
            container.settingsRepository.updateCustomSaveFolder(treeUri.toString(), label)
            _statusBanner.value = "New files will save to $label"
        }
    }

    fun resetCustomSaveFolder() {
        viewModelScope.launch {
            container.settingsRepository.updateCustomSaveFolder(null, null)
            _statusBanner.value = "Save location reset to Gallery & Downloads/ShareDrop"
        }
    }

    fun renameLocalFile(item: SharedFileItem, newName: String) {
        viewModelScope.launch {
            container.fileRepository.renameFile(item, newName)
                .onSuccess {
                    _statusBanner.value = "Renamed to ${it.name}"
                    refreshFilesAndStorage()
                }
                .onFailure {
                    _lastError.value = ShareDropError.FileReadFailure(it.message ?: item.name)
                }
        }
    }

    fun deleteLocalFile(item: SharedFileItem) {
        viewModelScope.launch {
            container.fileRepository.deleteFile(item)
                .onSuccess {
                    _statusBanner.value = "Deleted ${item.name}"
                    refreshFilesAndStorage()
                }
                .onFailure {
                    _lastError.value = ShareDropError.FileReadFailure(it.message ?: item.name)
                }
        }
    }

    fun buildShareIntent(item: SharedFileItem) = container.fileRepository.buildShareIntent(item)

    fun clearHistory() {
        viewModelScope.launch {
            container.transferRepository.clearHistory()
            _statusBanner.value = "Transfer history cleared"
        }
    }

    fun deleteHistoryItem(transferId: String) {
        viewModelScope.launch {
            container.transferRepository.deleteTransfer(transferId)
        }
    }

    fun markOnboardingCompleted() {
        _onboardingState.value = true
        viewModelScope.launch { container.settingsRepository.markOnboardingCompleted() }
    }

    fun updateTheme(mode: ThemeMode) {
        viewModelScope.launch { container.settingsRepository.updateTheme(mode) }
    }

    fun updateDeviceName(name: String) {
        viewModelScope.launch {
            container.settingsRepository.updateDeviceName(name)
            if (isReceiverListening.value) {
                container.connectionOrchestrator.startAdvertising(
                    deviceName = name.trim().ifBlank { settings.value.deviceName },
                    port = container.transferEngine.listeningPort.value
                )
            }
        }
    }

    fun updateAutoAcceptTrusted(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.updateAutoAcceptTrusted(enabled) }
    }

    fun updateTransferNotifications(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.updateTransferNotifications(enabled) }
    }

    fun updateAutoReconnect(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.updateAutoReconnect(enabled) }
    }

    fun updateMaxConcurrent(limit: Int) {
        viewModelScope.launch { container.settingsRepository.updateMaxConcurrentTransfers(limit) }
    }

    fun updateWebShareTimeout(minutes: Int) {
        viewModelScope.launch { container.settingsRepository.updateWebShareTimeout(minutes) }
    }

    fun updateWebSharePinEnabled(enabled: Boolean) {
        container.webShareServer.setPinLock(enabled)
        viewModelScope.launch { container.settingsRepository.updateWebSharePinEnabled(enabled) }
    }

    fun updateHapticFeedback(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.updateHapticFeedback(enabled) }
    }

    fun updateTransferSound(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.updateTransferSound(enabled) }
    }

    fun updateAutoCheckUpdates(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.updateAutoCheckUpdates(enabled) }
    }

    fun loadReleaseHistory(forceRefresh: Boolean = false) {
        if (_isLoadingChangelog.value) return
        if (!forceRefresh && _releaseHistory.value.isNotEmpty()) return
        _isLoadingChangelog.value = true
        _changelogError.value = null
        viewModelScope.launch {
            val result = container.appUpdateManager.fetchReleaseHistory()
            result.onSuccess { releases ->
                _releaseHistory.value = releases
                if (releases.isEmpty()) {
                    _changelogError.value = "No published releases found yet."
                }
            }.onFailure {
                _changelogError.value = "Couldn't load release notes. Check your internet connection."
            }
            _isLoadingChangelog.value = false
        }
    }

    fun checkForUpdates(manual: Boolean = true) {
        viewModelScope.launch {
            val skipped = if (manual) null else settings.value.skippedUpdateVersion
            checkForUpdatesInternal(manual = manual, skippedVersion = skipped)
        }
    }

    private suspend fun checkForUpdatesInternal(manual: Boolean, skippedVersion: String?) {
        if (_updateState.value is UpdateCheckState.Checking) return
        _updateState.value = UpdateCheckState.Checking
        val result = container.appUpdateManager.checkForUpdate(BuildConfig.VERSION_NAME)
        result.onSuccess { info ->
            if (info == null) {
                _updateState.value = UpdateCheckState.UpToDate(BuildConfig.VERSION_NAME)
                if (manual) {
                    _statusBanner.value = "You're on the latest version (v${BuildConfig.VERSION_NAME})"
                }
            } else {
                _updateState.value = UpdateCheckState.UpdateAvailable(info)
                val shouldAutoAlert = manual ||
                    (info.tagName != skippedVersion && info.tagName != alertedTagThisSession)
                if (shouldAutoAlert) {
                    alertedTagThisSession = info.tagName
                    _showUpdateAlert.value = true
                }
            }
        }.onFailure { err ->
            val message = when {
                err.message?.contains("HTTP 403", ignoreCase = true) == true ||
                    err.message?.contains("HTTP 429", ignoreCase = true) == true ->
                    "GitHub rate limit reached. Try again in a few minutes."
                err.message?.contains("HTTP ", ignoreCase = true) == true ->
                    "Couldn't check for updates (${err.message})."
                else ->
                    "Couldn't check for updates. Check your internet connection."
            }
            _updateState.value = if (manual) UpdateCheckState.Error(message) else UpdateCheckState.Idle
            if (manual) {
                _statusBanner.value = message
            }
        }
    }

    fun dismissUpdateAlert() {
        if (_updateDownloadState.value is UpdateDownloadState.Downloading) return
        _showUpdateAlert.value = false
    }

    fun skipUpdateVersion(tagName: String) {
        updateDownloadJob?.cancel()
        _updateDownloadState.value = UpdateDownloadState.Idle
        _showUpdateAlert.value = false
        viewModelScope.launch {
            container.settingsRepository.updateSkippedUpdateVersion(tagName)
        }
    }

    fun startUpdateDownload(context: Context, info: AppUpdateInfo) {
        if (_updateDownloadState.value is UpdateDownloadState.Downloading) return
        updateDownloadJob?.cancel()
        _updateDownloadState.value = UpdateDownloadState.Downloading(
            downloadedBytes = 0L,
            totalBytes = info.apkSizeBytes ?: -1L,
            percent = 0
        )
        updateDownloadJob = viewModelScope.launch {
            try {
                val result = container.appUpdateManager.downloadApk(context.applicationContext, info) { progress ->
                    _updateDownloadState.value = progress
                }
                result.onSuccess { apkFile ->
                    refreshTempCacheSize()
                    _updateDownloadState.value = UpdateDownloadState.ReadyToInstall(apkFile)
                    handleInstallResult(container.appUpdateManager.installApk(context, apkFile))
                }.onFailure { err ->
                    refreshTempCacheSize()
                    _updateDownloadState.value = UpdateDownloadState.Error(
                        err.message ?: "Couldn't download update. Check your internet connection."
                    )
                }
            } catch (_: CancellationException) {
                refreshTempCacheSize()
                _updateDownloadState.value = UpdateDownloadState.Idle
            }
        }
    }

    fun cancelUpdateDownload() {
        updateDownloadJob?.cancel()
        updateDownloadJob = null
        _updateDownloadState.value = UpdateDownloadState.Idle
        refreshTempCacheSize()
    }

    fun installDownloadedUpdate(context: Context) {
        val ready = _updateDownloadState.value as? UpdateDownloadState.ReadyToInstall ?: return
        handleInstallResult(container.appUpdateManager.installApk(context, ready.apkFile))
    }

    private fun handleInstallResult(result: InstallResult) {
        when (result) {
            InstallResult.LAUNCHED -> {
                _statusBanner.value = "Opening installer…"
            }
            InstallResult.PERMISSION_REQUIRED -> {
                _statusBanner.value = "Allow installing apps from RimiWire Send, then tap Install."
            }
            InstallResult.FAILED -> {
                _statusBanner.value = "Couldn't start installer. Please try again."
            }
        }
    }

    fun openUpdateDownload(context: Context, info: AppUpdateInfo) {
        startUpdateDownload(context, info)
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun clearError() {
        _lastError.value = null
    }

    fun activeTransferCount(): Int = activeTransfers.value.values.count {
        it.status == TransferStatus.IN_PROGRESS || it.status == TransferStatus.PAIRING
    }

    companion object {
        fun factory(container: ShareDropContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return ShareDropViewModel(container) as T
                }
            }
    }
}
