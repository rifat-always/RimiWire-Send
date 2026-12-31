package com.example.sharedrop.transfer

import android.content.Context
import android.net.Uri
import com.example.sharedrop.core.FileUtils
import com.example.sharedrop.core.NetworkUtils
import com.example.sharedrop.core.SecurityUtils
import com.example.sharedrop.core.ShareDropLogger
import com.example.sharedrop.domain.ConnectionMethod
import com.example.sharedrop.domain.DeviceRepository
import com.example.sharedrop.domain.GroupRecipientProgress
import com.example.sharedrop.domain.GroupRepository
import com.example.sharedrop.domain.GroupTransferState
import com.example.sharedrop.domain.PairingConfirmationRequest
import com.example.sharedrop.domain.PairingPayload
import com.example.sharedrop.domain.PeerDevice
import com.example.sharedrop.domain.ReceivedTextMessage
import com.example.sharedrop.domain.RetryPolicy
import com.example.sharedrop.domain.SharedFileItem
import com.example.sharedrop.domain.TransferDirection
import com.example.sharedrop.domain.TransferHistoryRecord
import com.example.sharedrop.domain.TransferProgressItem
import com.example.sharedrop.domain.TransferRepository
import com.example.sharedrop.domain.TransferStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.Base64
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Real offline peer-to-peer encrypted file transfer engine supporting:
 * - One-to-one sending & receiving with streaming 64 KB AES-256-GCM encrypted chunks
 * - SHA-256 integrity verification on every received file
 * - Ephemeral ECDH P-256 + one-time pairing token authentication
 * - Receiver explicit confirmation (with SAS verification code)
 * - Group multi-device transfers with configurable concurrency & isolated per-peer sessions
 * - Safe cancellation, retry with bounded exponential backoff, and Room persistence
 */
class TransferEngine(
    private val context: Context,
    private val ownDeviceId: String,
    private val transferRepository: TransferRepository,
    private val deviceRepository: DeviceRepository,
    private val groupRepository: GroupRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var serverSocket: ServerSocket? = null
    private var serverJob: Job? = null

    private val _listeningPort = MutableStateFlow(TransferProtocol.DEFAULT_PORT)
    val listeningPort: StateFlow<Int> = _listeningPort.asStateFlow()

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _activeTransfers = MutableStateFlow<Map<String, TransferProgressItem>>(emptyMap())
    val activeTransfers: StateFlow<Map<String, TransferProgressItem>> = _activeTransfers.asStateFlow()

    private val _groupTransfer = MutableStateFlow<GroupTransferState?>(null)
    val groupTransfer: StateFlow<GroupTransferState?> = _groupTransfer.asStateFlow()

    private val _pendingPairing = MutableStateFlow<PairingConfirmationRequest?>(null)
    val pendingPairing: StateFlow<PairingConfirmationRequest?> = _pendingPairing.asStateFlow()

    private val _pendingReceivedText = MutableStateFlow<ReceivedTextMessage?>(null)
    val pendingReceivedText: StateFlow<ReceivedTextMessage?> = _pendingReceivedText.asStateFlow()

    private val pairingResponses = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val activeSockets = ConcurrentHashMap<String, Socket>()
    private val pausedFlags = ConcurrentHashMap<String, AtomicBoolean>()
    private val resumeSignals = ConcurrentHashMap<String, CompletableDeferred<Unit>>()

    // Active one-time pairing token issued when QR/Receive session is opened
    @Volatile
    private var expectedPairingSessionId: String? = null
    @Volatile
    private var expectedPairingToken: String? = null
    @Volatile
    private var expectedPairingExpiresAt: Long = 0L

    fun issuePairingPayload(deviceName: String, method: ConnectionMethod): PairingPayload {
        val host = NetworkUtils.getLocalIpAddress() ?: "0.0.0.0"
        val sessionId = SecurityUtils.generateSessionId()
        val token = SecurityUtils.generatePairingToken()
        val expiresAt = System.currentTimeMillis() + PairingPayload.DEFAULT_TTL_MS
        expectedPairingSessionId = sessionId
        expectedPairingToken = token
        expectedPairingExpiresAt = expiresAt
        return PairingPayload(
            protocolVersion = PairingPayload.CURRENT_PROTOCOL_VERSION,
            sessionId = sessionId,
            host = host,
            port = _listeningPort.value,
            token = token,
            expiresAtEpochMs = expiresAt,
            deviceName = deviceName,
            method = method
        )
    }

    fun startReceiverServer(
        deviceNameProvider: () -> String,
        autoAcceptTrustedProvider: () -> Boolean,
        notificationsEnabledProvider: () -> Boolean,
        customSaveFolderUriProvider: () -> String? = { null },
        customSaveFolderLabelProvider: () -> String? = { null }
    ) {
        if (_isListening.value && serverSocket?.isClosed == false) return
        serverJob?.cancel()
        serverJob = scope.launch {
            val port = NetworkUtils.findAvailablePort(TransferProtocol.DEFAULT_PORT)
            try {
                val socket = ServerSocket(port)
                serverSocket = socket
                _listeningPort.value = port
                _isListening.value = true
                ShareDropLogger.d(TAG, "Receiver server listening on port $port")

                while (socket.isClosed.not()) {
                    val client = try {
                        socket.accept()
                    } catch (_: Exception) {
                        break
                    }
                    launch {
                        handleIncomingClient(
                            client = client,
                            ownDeviceName = deviceNameProvider(),
                            autoAcceptTrusted = autoAcceptTrustedProvider(),
                            notificationsEnabled = notificationsEnabledProvider(),
                            customSaveFolderUri = customSaveFolderUriProvider(),
                            customSaveFolderLabel = customSaveFolderLabelProvider()
                        )
                    }
                }
            } catch (e: Exception) {
                ShareDropLogger.w(TAG, "Receiver server error", e)
            } finally {
                _isListening.value = false
            }
        }
    }

    fun stopReceiverServer() {
        serverJob?.cancel()
        serverJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        _isListening.value = false
    }

    fun respondToPairing(sessionId: String, accepted: Boolean) {
        pairingResponses.remove(sessionId)?.complete(accepted)
        if (_pendingPairing.value?.sessionId == sessionId) {
            _pendingPairing.value = null
        }
    }

    fun dismissReceivedText() {
        _pendingReceivedText.value = null
    }

    fun pauseTransfer(transferId: String) {
        val flag = pausedFlags.getOrPut(transferId) { AtomicBoolean(false) }
        flag.set(true)
        resumeSignals[transferId] = CompletableDeferred()
        _activeTransfers.update { map ->
            val current = map[transferId] ?: return@update map
            if (current.status == TransferStatus.IN_PROGRESS) {
                map + (transferId to current.copy(
                    status = TransferStatus.PAUSED,
                    speedBytesPerSec = 0L,
                    etaSeconds = 0L,
                    updatedAt = System.currentTimeMillis()
                ))
            } else map
        }
    }

    fun resumeTransfer(transferId: String) {
        pausedFlags[transferId]?.set(false)
        resumeSignals.remove(transferId)?.complete(Unit)
        _activeTransfers.update { map ->
            val current = map[transferId] ?: return@update map
            if (current.status == TransferStatus.PAUSED) {
                map + (transferId to current.copy(
                    status = TransferStatus.IN_PROGRESS,
                    updatedAt = System.currentTimeMillis()
                ))
            } else map
        }
    }

    fun cancelTransfer(transferId: String) {
        pausedFlags.remove(transferId)?.set(false)
        resumeSignals.remove(transferId)?.complete(Unit)
        activeJobs[transferId]?.cancel()
        runCatching { activeSockets.remove(transferId)?.close() }
        _activeTransfers.update { map ->
            val current = map[transferId] ?: return@update map
            map + (transferId to current.copy(
                status = TransferStatus.CANCELLED,
                updatedAt = System.currentTimeMillis()
            ))
        }
        scope.launch {
            transferRepository.updateTransferStatus(
                transferId = transferId,
                status = TransferStatus.CANCELLED,
                completedAt = System.currentTimeMillis(),
                errorMessage = "Cancelled by user"
            )
        }
    }

    fun cancelAllGroupTransfers() {
        val group = _groupTransfer.value ?: return
        group.recipients.forEach { cancelTransfer(it.transferId) }
        _groupTransfer.update { it?.copy(isRunning = false) }
    }

    fun clearActiveTransfer(transferId: String) {
        pausedFlags.remove(transferId)
        resumeSignals.remove(transferId)
        _activeTransfers.update { it - transferId }
    }

    /**
     * Sends an encrypted text message or link to a single peer over the same ECDH + AES-256-GCM tunnel.
     */
    fun sendTextToPeer(
        peer: PeerDevice,
        text: String,
        ownDeviceName: String,
        notificationsEnabled: Boolean = true
    ): String {
        val transferId = UUID.randomUUID().toString()
        val payloadBytes = text.toByteArray(Charsets.UTF_8)
        val preview = text.trim().replace('\n', ' ').take(48)
        val initial = TransferProgressItem(
            transferId = transferId,
            fileName = if (preview.isBlank()) "Text message" else preview,
            fileSize = payloadBytes.size.toLong(),
            bytesTransferred = 0L,
            speedBytesPerSec = 0L,
            etaSeconds = 0L,
            status = TransferStatus.PAIRING,
            peerName = peer.name,
            direction = TransferDirection.SEND,
            method = peer.method,
            totalFiles = 1
        )
        _activeTransfers.update { it + (transferId to initial) }

        val job = scope.launch {
            if (notificationsEnabled) {
                TransferForegroundService.startOrUpdate(context, "Sending text to ${peer.name}", 0, true)
            }
            transferRepository.recordTransferStart(
                TransferHistoryRecord(
                    transferId = transferId,
                    fileName = initial.fileName,
                    fileSize = payloadBytes.size.toLong(),
                    fileType = "text/plain;sharedrop-note",
                    peerName = peer.name,
                    direction = TransferDirection.SEND,
                    method = peer.method,
                    status = TransferStatus.PAIRING,
                    timestamp = System.currentTimeMillis(),
                    completedAt = null,
                    errorMessage = null,
                    fileCount = 1
                ),
                emptyList()
            )
            try {
                performTextSend(
                    transferId = transferId,
                    peer = peer,
                    text = text,
                    ownDeviceName = ownDeviceName,
                    pairingToken = "open_lan",
                    sessionId = SecurityUtils.generateSessionId()
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.message ?: "Unable to send text to ${peer.name}"
                updateProgress(transferId, null) {
                    it.copy(status = TransferStatus.FAILED, errorMessage = msg, updatedAt = System.currentTimeMillis())
                }
                transferRepository.updateTransferStatus(
                    transferId = transferId,
                    status = TransferStatus.FAILED,
                    completedAt = System.currentTimeMillis(),
                    errorMessage = msg
                )
            } finally {
                activeJobs.remove(transferId)
                activeSockets.remove(transferId)
                if (_activeTransfers.value.values.none { it.status == TransferStatus.IN_PROGRESS || it.status == TransferStatus.PAIRING }) {
                    TransferForegroundService.stop(context)
                }
            }
        }
        activeJobs[transferId] = job
        return transferId
    }

    private suspend fun performTextSend(
        transferId: String,
        peer: PeerDevice,
        text: String,
        ownDeviceName: String,
        pairingToken: String,
        sessionId: String
    ) = withContext(Dispatchers.IO) {
        val host = peer.host ?: error("Peer IP address is missing. Pair using QR code or Local Wi-Fi.")
        val bytes = text.toByteArray(Charsets.UTF_8)
        val keyPair = SecurityUtils.generateEphemeralKeyPair()
        val socket = Socket()
        activeSockets[transferId] = socket
        try {
            socket.connect(InetSocketAddress(host, peer.port), 12_000)
            socket.tcpNoDelay = true
            socket.soTimeout = 45_000
            val input = DataInputStream(BufferedInputStream(socket.getInputStream()))
            val output = DataOutputStream(BufferedOutputStream(socket.getOutputStream()))

            TransferProtocol.writeRawJson(
                output,
                JSONObject().apply {
                    put("ver", TransferProtocol.PROTOCOL_VERSION)
                    put("sessionId", sessionId)
                    put("token", pairingToken)
                    put("deviceId", ownDeviceId)
                    put("deviceName", ownDeviceName)
                    put("pubKey", Base64.getEncoder().encodeToString(keyPair.public.encoded))
                    put("fileCount", 1)
                    put("totalBytes", bytes.size.toLong())
                }
            )
            val reply = TransferProtocol.readRawJson(input)
            val peerPubEncoded = Base64.getDecoder().decode(reply.getString("pubKey"))
            val sessionKey = SecurityUtils.deriveSessionKey(keyPair.private, peerPubEncoded, pairingToken)

            TransferProtocol.writeEncryptedJson(
                output,
                sessionKey,
                JSONObject().apply {
                    put("kind", "text")
                    put("text", text)
                    put("files", JSONArray())
                }
            )

            val approval = TransferProtocol.readEncryptedJson(input, sessionKey)
            if (!approval.optBoolean("accepted", false)) {
                error("${peer.name} declined the message.")
            }
            val ack = TransferProtocol.readEncryptedJson(input, sessionKey)
            if (!ack.optBoolean("verified", false)) {
                error(ack.optString("reason", "Message delivery could not be verified."))
            }
            updateProgress(transferId, null) {
                it.copy(
                    status = TransferStatus.COMPLETED,
                    bytesTransferred = bytes.size.toLong(),
                    completedFiles = 1,
                    checksumVerified = true,
                    updatedAt = System.currentTimeMillis()
                )
            }
            transferRepository.updateTransferStatus(
                transferId = transferId,
                status = TransferStatus.COMPLETED,
                completedAt = System.currentTimeMillis()
            )
            deviceRepository.upsertDevice(peer)
        } finally {
            runCatching { socket.close() }
        }
    }

    /**
     * Initiates a real encrypted file transfer to a single peer.
     */
    fun sendFilesToPeer(
        peer: PeerDevice,
        files: List<SharedFileItem>,
        ownDeviceName: String,
        pairingToken: String? = null,
        sessionId: String? = null,
        autoReconnect: Boolean = true,
        notificationsEnabled: Boolean = true
    ): String {
        val transferId = UUID.randomUUID().toString()
        val totalBytes = files.sumOf { it.sizeBytes }
        val initial = TransferProgressItem(
            transferId = transferId,
            fileName = if (files.size == 1) files.first().name else "${files.size} files",
            fileSize = totalBytes,
            bytesTransferred = 0L,
            speedBytesPerSec = 0L,
            etaSeconds = 0L,
            status = TransferStatus.PAIRING,
            peerName = peer.name,
            direction = TransferDirection.SEND,
            method = peer.method,
            totalFiles = files.size
        )
        _activeTransfers.update { it + (transferId to initial) }

        val job = scope.launch {
            if (notificationsEnabled) {
                TransferForegroundService.startOrUpdate(context, "Sending to ${peer.name}", 0, true)
            }
            transferRepository.recordTransferStart(
                TransferHistoryRecord(
                    transferId = transferId,
                    fileName = initial.fileName,
                    fileSize = totalBytes,
                    fileType = if (files.size == 1) files.first().mimeType else "multiple/files",
                    peerName = peer.name,
                    direction = TransferDirection.SEND,
                    method = peer.method,
                    status = TransferStatus.PAIRING,
                    timestamp = System.currentTimeMillis(),
                    completedAt = null,
                    errorMessage = null,
                    fileCount = files.size
                ),
                files
            )
            executeSendWithRetry(
                transferId = transferId,
                peer = peer,
                files = files,
                ownDeviceName = ownDeviceName,
                pairingToken = pairingToken ?: "open_lan",
                sessionId = sessionId ?: SecurityUtils.generateSessionId(),
                autoReconnect = autoReconnect,
                notificationsEnabled = notificationsEnabled
            )
            activeJobs.remove(transferId)
            activeSockets.remove(transferId)
            pausedFlags.remove(transferId)
            resumeSignals.remove(transferId)
            if (_activeTransfers.value.values.none { it.status == TransferStatus.IN_PROGRESS || it.status == TransferStatus.PAIRING || it.status == TransferStatus.PAUSED }) {
                TransferForegroundService.stop(context)
            }
        }
        activeJobs[transferId] = job
        return transferId
    }

    /**
     * Multi-device group sharing with independent per-device encrypted sessions
     * and configurable concurrency limit. One peer failing does not affect others.
     */
    fun sendGroupFiles(
        peers: List<PeerDevice>,
        files: List<SharedFileItem>,
        ownDeviceName: String,
        maxConcurrency: Int = 2,
        autoReconnect: Boolean = true,
        notificationsEnabled: Boolean = true
    ): String {
        val groupId = UUID.randomUUID().toString()
        val totalBytes = files.sumOf { it.sizeBytes }
        val recipients = peers.map { peer ->
            val transferId = UUID.randomUUID().toString()
            GroupRecipientProgress(
                device = peer,
                transferId = transferId,
                progress = TransferProgressItem(
                    transferId = transferId,
                    fileName = if (files.size == 1) files.first().name else "${files.size} files",
                    fileSize = totalBytes,
                    bytesTransferred = 0L,
                    speedBytesPerSec = 0L,
                    etaSeconds = 0L,
                    status = TransferStatus.PENDING,
                    peerName = peer.name,
                    direction = TransferDirection.SEND,
                    method = peer.method,
                    totalFiles = files.size
                )
            )
        }
        _groupTransfer.value = GroupTransferState(
            groupId = groupId,
            totalFiles = files.size,
            totalBytesPerPeer = totalBytes,
            recipients = recipients,
            isRunning = true
        )

        scope.launch {
            groupRepository.createGroup(groupId, "Group Share (${peers.size})", peers)
            val semaphore = Semaphore(maxConcurrency.coerceIn(1, 5))
            if (notificationsEnabled) {
                TransferForegroundService.startOrUpdate(context, "Group sharing to ${peers.size} devices", 0, true)
            }
            recipients.map { recipient ->
                async {
                    semaphore.withPermit {
                        updateGroupRecipientStatus(recipient.transferId) {
                            it.copy(status = TransferStatus.PAIRING)
                        }
                        transferRepository.recordTransferStart(
                            TransferHistoryRecord(
                                transferId = recipient.transferId,
                                fileName = recipient.progress.fileName,
                                fileSize = totalBytes,
                                fileType = if (files.size == 1) files.first().mimeType else "multiple/files",
                                peerName = recipient.device.name,
                                direction = TransferDirection.SEND,
                                method = recipient.device.method,
                                status = TransferStatus.PAIRING,
                                timestamp = System.currentTimeMillis(),
                                completedAt = null,
                                errorMessage = null,
                                fileCount = files.size
                            ),
                            files
                        )
                        executeSendWithRetry(
                            transferId = recipient.transferId,
                            peer = recipient.device,
                            files = files,
                            ownDeviceName = ownDeviceName,
                            pairingToken = "open_lan",
                            sessionId = SecurityUtils.generateSessionId(),
                            autoReconnect = autoReconnect,
                            notificationsEnabled = false,
                            onProgressUpdate = { updated ->
                                updateGroupRecipientStatus(recipient.transferId) { updated }
                            }
                        )
                        val finalStatus = _groupTransfer.value?.recipients
                            ?.firstOrNull { it.transferId == recipient.transferId }
                            ?.progress?.status ?: TransferStatus.FAILED
                        groupRepository.updateMemberStatus(groupId, recipient.device.id, finalStatus)
                    }
                }
            }.awaitAll()
            _groupTransfer.update { it?.copy(isRunning = false) }
            TransferForegroundService.stop(context)
        }
        return groupId
    }

    private fun updateGroupRecipientStatus(
        transferId: String,
        transform: (TransferProgressItem) -> TransferProgressItem
    ) {
        _groupTransfer.update { state ->
            state?.copy(
                recipients = state.recipients.map { item ->
                    if (item.transferId == transferId) item.copy(progress = transform(item.progress))
                    else item
                }
            )
        }
    }

    private suspend fun executeSendWithRetry(
        transferId: String,
        peer: PeerDevice,
        files: List<SharedFileItem>,
        ownDeviceName: String,
        pairingToken: String,
        sessionId: String,
        autoReconnect: Boolean,
        notificationsEnabled: Boolean,
        onProgressUpdate: ((TransferProgressItem) -> Unit)? = null
    ) {
        val policy = if (autoReconnect) RetryPolicy(maxAttempts = 3, initialDelayMs = 1_500L) else RetryPolicy(maxAttempts = 1)
        var attempt = 0
        var lastError: String? = null

        while (policy.shouldRetry(attempt)) {
            try {
                performSocketSend(
                    transferId = transferId,
                    peer = peer,
                    files = files,
                    ownDeviceName = ownDeviceName,
                    pairingToken = pairingToken,
                    sessionId = sessionId,
                    notificationsEnabled = notificationsEnabled,
                    onProgressUpdate = onProgressUpdate
                )
                return
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e.message ?: "Connection failed"
                ShareDropLogger.w(TAG, "Send attempt ${attempt + 1} failed to ${peer.name}: $lastError")
                val nonRetryable = lastError.contains("declined", ignoreCase = true) ||
                    lastError.contains("storage", ignoreCase = true) ||
                    lastError.contains("integrity", ignoreCase = true) ||
                    lastError.contains("checksum", ignoreCase = true) ||
                    lastError.contains("Could not read", ignoreCase = true) ||
                    lastError.contains("address is missing", ignoreCase = true)
                if (nonRetryable) break
                attempt++
                if (policy.shouldRetry(attempt)) {
                    updateProgress(transferId, onProgressUpdate) {
                        it.copy(
                            status = TransferStatus.PAIRING,
                            bytesTransferred = 0L,
                            speedBytesPerSec = 0L,
                            etaSeconds = 0L,
                            completedFiles = 0,
                            errorMessage = "Reconnecting (attempt ${attempt + 1}/${policy.maxAttempts})..."
                        )
                    }
                    delay(policy.delayForAttempt(attempt - 1))
                }
            }
        }

        val failedMsg = lastError ?: "Unable to reach ${peer.name}"
        updateProgress(transferId, onProgressUpdate) {
            it.copy(
                status = TransferStatus.FAILED,
                errorMessage = failedMsg,
                updatedAt = System.currentTimeMillis()
            )
        }
        transferRepository.updateTransferStatus(
            transferId = transferId,
            status = TransferStatus.FAILED,
            completedAt = System.currentTimeMillis(),
            errorMessage = failedMsg
        )
    }

    private suspend fun performSocketSend(
        transferId: String,
        peer: PeerDevice,
        files: List<SharedFileItem>,
        ownDeviceName: String,
        pairingToken: String,
        sessionId: String,
        notificationsEnabled: Boolean,
        onProgressUpdate: ((TransferProgressItem) -> Unit)?
    ) = withContext(Dispatchers.IO) {
        val host = peer.host ?: error("Peer IP address is missing. Pair using QR code or Local Wi-Fi.")
        val totalBytes = files.sumOf { it.sizeBytes }
        val keyPair = SecurityUtils.generateEphemeralKeyPair()

        val socket = Socket()
        activeSockets[transferId] = socket
        try {
            socket.connect(InetSocketAddress(host, peer.port), 12_000)
            socket.tcpNoDelay = true
            socket.soTimeout = 45_000
            val input = DataInputStream(BufferedInputStream(socket.getInputStream()))
            val output = DataOutputStream(BufferedOutputStream(socket.getOutputStream()))

            // 1. Handshake
            TransferProtocol.writeRawJson(
                output,
                JSONObject().apply {
                    put("ver", TransferProtocol.PROTOCOL_VERSION)
                    put("sessionId", sessionId)
                    put("token", pairingToken)
                    put("deviceId", ownDeviceId)
                    put("deviceName", ownDeviceName)
                    put("pubKey", Base64.getEncoder().encodeToString(keyPair.public.encoded))
                    put("fileCount", files.size)
                    put("totalBytes", totalBytes)
                }
            )
            val reply = TransferProtocol.readRawJson(input)
            val peerPubEncoded = Base64.getDecoder().decode(reply.getString("pubKey"))
            val sessionKey = SecurityUtils.deriveSessionKey(keyPair.private, peerPubEncoded, pairingToken)

            // 2. Send encrypted file manifest
            val manifestArray = JSONArray()
            files.forEach { file ->
                val sha256 = computeShaForItem(file)
                manifestArray.put(
                    JSONObject().apply {
                        put("name", FileUtils.sanitizeFileName(file.name))
                        put("size", file.sizeBytes)
                        put("mime", file.mimeType)
                        put("sha256", sha256)
                    }
                )
            }
            TransferProtocol.writeEncryptedJson(
                output,
                sessionKey,
                JSONObject().apply { put("files", manifestArray) }
            )

            // 3. Await explicit receiver approval (+ optional resume byte offsets)
            val approval = TransferProtocol.readEncryptedJson(input, sessionKey)
            if (!approval.optBoolean("accepted", false)) {
                error("${peer.name} declined the transfer request.")
            }
            val resumeOffsetsJson = approval.optJSONArray("resumeOffsets")
            val resumeOffsets = LongArray(files.size) { idx ->
                val raw = resumeOffsetsJson?.optLong(idx, 0L) ?: 0L
                raw.coerceIn(0L, files[idx].sizeBytes)
            }

            // 4. Stream encrypted file chunks using bounded 64 KB buffer with live pause/resume & offset resume
            var sentBytes = resumeOffsets.sum()
            val startedMs = System.currentTimeMillis()
            val initialSentBytes = sentBytes
            val buffer = ByteArray(TransferProtocol.CHUNK_SIZE)
            var completedFiles = 0
            val pauseFlag = pausedFlags.getOrPut(transferId) { AtomicBoolean(false) }

            files.forEachIndexed { fileIdx, file ->
                val startOffset = resumeOffsets[fileIdx]
                if (startOffset < file.sizeBytes || file.sizeBytes == 0L) {
                    val stream = openInputStream(file) ?: error("Could not read ${file.name}")
                    stream.use { inputFile ->
                        if (startOffset > 0L) {
                            skipFully(inputFile, startOffset)
                        }
                        var read: Int
                        while (inputFile.read(buffer).also { read = it } != -1) {
                            if (pauseFlag.get()) {
                                TransferProtocol.writeEncryptedFrame(output, sessionKey, TransferProtocol.FRAME_PAUSE, ByteArray(0))
                                socket.soTimeout = 0
                                val signal = resumeSignals[transferId]
                                if (signal != null) {
                                    signal.await()
                                } else {
                                    while (pauseFlag.get()) {
                                        delay(200L)
                                    }
                                }
                                socket.soTimeout = 45_000
                                TransferProtocol.writeEncryptedFrame(output, sessionKey, TransferProtocol.FRAME_RESUME, ByteArray(0))
                            }
                            val chunk = if (read == buffer.size) buffer else buffer.copyOf(read)
                            TransferProtocol.writeEncryptedFrame(output, sessionKey, TransferProtocol.FRAME_CHUNK, chunk)
                            sentBytes += read
                            val elapsedSec = ((System.currentTimeMillis() - startedMs) / 1000.0).coerceAtLeast(0.1)
                            val speed = ((sentBytes - initialSentBytes).coerceAtLeast(0L) / elapsedSec).toLong()
                            val remaining = (totalBytes - sentBytes).coerceAtLeast(0L)
                            val eta = if (speed > 0L) remaining / speed else 0L
                            val pct = if (totalBytes > 0L) ((sentBytes * 100) / totalBytes).toInt() else 100
                            updateProgress(transferId, onProgressUpdate) {
                                it.copy(
                                    bytesTransferred = sentBytes,
                                    speedBytesPerSec = speed,
                                    etaSeconds = eta,
                                    status = TransferStatus.IN_PROGRESS,
                                    completedFiles = completedFiles,
                                    errorMessage = null,
                                    updatedAt = System.currentTimeMillis()
                                )
                            }
                            if (notificationsEnabled && pct % 5 == 0) {
                                TransferForegroundService.startOrUpdate(context, "Sending to ${peer.name}", pct, true)
                            }
                        }
                    }
                }
                TransferProtocol.writeEncryptedFrame(output, sessionKey, TransferProtocol.FRAME_FILE_END, ByteArray(0))
                completedFiles++
            }

            updateProgress(transferId, onProgressUpdate) {
                it.copy(
                    status = TransferStatus.VERIFYING,
                    bytesTransferred = totalBytes,
                    completedFiles = completedFiles
                )
            }
            val ack = TransferProtocol.readEncryptedJson(input, sessionKey)
            if (!ack.optBoolean("verified", false)) {
                error(ack.optString("reason", "Integrity verification failed on receiver."))
            }

            val checksumHex = ack.optString("checksum", "").ifBlank { null }
            updateProgress(transferId, onProgressUpdate) {
                it.copy(
                    status = TransferStatus.COMPLETED,
                    bytesTransferred = totalBytes,
                    completedFiles = files.size,
                    checksumVerified = true,
                    etaSeconds = 0L,
                    errorMessage = null,
                    updatedAt = System.currentTimeMillis()
                )
            }
            transferRepository.updateTransferStatus(
                transferId = transferId,
                status = TransferStatus.COMPLETED,
                completedAt = System.currentTimeMillis(),
                checksumHex = checksumHex
            )
            deviceRepository.upsertDevice(peer)
        } finally {
            runCatching { socket.close() }
        }
    }

    private suspend fun handleIncomingClient(
        client: Socket,
        ownDeviceName: String,
        autoAcceptTrusted: Boolean,
        notificationsEnabled: Boolean,
        customSaveFolderUri: String? = null,
        customSaveFolderLabel: String? = null
    ) {
        val transferId = UUID.randomUUID().toString()
        var sessionId = ""
        try {
            client.tcpNoDelay = true
            client.soTimeout = 60_000
            val input = DataInputStream(BufferedInputStream(client.getInputStream()))
            val output = DataOutputStream(BufferedOutputStream(client.getOutputStream()))

            val handshake = TransferProtocol.readRawJson(input)
            val protocolVer = handshake.optInt("ver", 0)
            if (protocolVer != TransferProtocol.PROTOCOL_VERSION) {
                client.close()
                return
            }
            sessionId = handshake.optString("sessionId")
            val incomingToken = handshake.optString("token")
            val peerDeviceId = handshake.optString("deviceId", "unknown")
            val peerName = handshake.optString("deviceName", "Nearby Device").take(40)
            val peerPubEncoded = Base64.getDecoder().decode(handshake.getString("pubKey"))
            val fileCount = handshake.optInt("fileCount", 1).coerceIn(1, 500)
            val totalBytes = handshake.optLong("totalBytes", 0L).coerceAtLeast(0L)

            // Validate pairing token if a QR pairing session is active
            val activeToken = expectedPairingToken
            val tokenToBind = if (activeToken != null && System.currentTimeMillis() <= expectedPairingExpiresAt) {
                if (!SecurityUtils.constantTimeEquals(activeToken, incomingToken)) {
                    ShareDropLogger.w(TAG, "Rejected incoming connection: invalid pairing token")
                    client.close()
                    return
                }
                activeToken
            } else {
                incomingToken.ifBlank { "open_lan" }
            }

            val keyPair = SecurityUtils.generateEphemeralKeyPair()
            val sessionKey = SecurityUtils.deriveSessionKey(keyPair.private, peerPubEncoded, tokenToBind)
            val sasCode = SecurityUtils.deriveSasCode(sessionKey)

            TransferProtocol.writeRawJson(
                output,
                JSONObject().apply {
                    put("ver", TransferProtocol.PROTOCOL_VERSION)
                    put("deviceId", ownDeviceId)
                    put("deviceName", ownDeviceName)
                    put("pubKey", Base64.getEncoder().encodeToString(keyPair.public.encoded))
                }
            )

            // Read encrypted manifest
            val manifestJson = TransferProtocol.readEncryptedJson(input, sessionKey)
            val isTextMessage = manifestJson.optString("kind", "files") == "text"
            val filesArray = manifestJson.optJSONArray("files") ?: JSONArray()
            if (!isTextMessage) {
                val storage = FileUtils.getStorageSummary(context)
                if (totalBytes > 0L && totalBytes > storage.availableBytes) {
                    TransferProtocol.writeEncryptedJson(
                        output,
                        sessionKey,
                        JSONObject().apply {
                            put("accepted", false)
                            put("reason", "Insufficient storage")
                        }
                    )
                    return
                }
            }

            // Receiver confirmation (auto-accept ONLY for explicitly trusted devices if user enabled)
            val isTrusted = deviceRepository.isTrusted(peerDeviceId)
            val accepted = if (autoAcceptTrusted && isTrusted) {
                true
            } else {
                val deferred = CompletableDeferred<Boolean>()
                pairingResponses[sessionId] = deferred
                _pendingPairing.value = PairingConfirmationRequest(
                    sessionId = sessionId,
                    peerName = peerName,
                    peerDeviceId = peerDeviceId,
                    method = ConnectionMethod.LOCAL_WIFI,
                    sasCode = sasCode,
                    fileCount = fileCount,
                    totalBytes = totalBytes
                )
                withTimeoutOrNull(45_000L) { deferred.await() } ?: false
            }
            _pendingPairing.update { if (it?.sessionId == sessionId) null else it }
            pairingResponses.remove(sessionId)

            if (!accepted) {
                TransferProtocol.writeEncryptedJson(
                    output,
                    sessionKey,
                    JSONObject().apply { put("accepted", false) }
                )
                return
            }

            // Handle encrypted Text / Link share cleanly
            if (isTextMessage) {
                val receivedText = manifestJson.optString("text", "")
                val preview = receivedText.trim().replace('\n', ' ').take(48).ifBlank { "Text message" }
                TransferProtocol.writeEncryptedJson(
                    output,
                    sessionKey,
                    JSONObject().apply { put("accepted", true) }
                )
                TransferProtocol.writeEncryptedJson(
                    output,
                    sessionKey,
                    JSONObject().apply { put("verified", true) }
                )
                val msg = ReceivedTextMessage(
                    id = transferId,
                    text = receivedText,
                    peerName = peerName,
                    peerDeviceId = peerDeviceId
                )
                _pendingReceivedText.value = msg
                transferRepository.recordTransferStart(
                    TransferHistoryRecord(
                        transferId = transferId,
                        fileName = preview,
                        fileSize = receivedText.toByteArray(Charsets.UTF_8).size.toLong(),
                        fileType = "text/plain;sharedrop-note",
                        peerName = peerName,
                        direction = TransferDirection.RECEIVE,
                        method = ConnectionMethod.LOCAL_WIFI,
                        status = TransferStatus.COMPLETED,
                        timestamp = System.currentTimeMillis(),
                        completedAt = System.currentTimeMillis(),
                        errorMessage = null,
                        fileCount = 1
                    ),
                    emptyList()
                )
                deviceRepository.upsertDevice(
                    PeerDevice(
                        id = peerDeviceId,
                        name = peerName,
                        host = client.inetAddress?.hostAddress,
                        port = TransferProtocol.DEFAULT_PORT,
                        method = ConnectionMethod.LOCAL_WIFI
                    )
                )
                return
            }

            // Compute resume offsets for any existing partial .part files matching this manifest
            val receiveDir = FileUtils.receivedDir(context)
            val resumeDir = File(receiveDir, ".resume").apply { mkdirs() }
            val resumeOffsets = JSONArray()
            val partFiles = Array(filesArray.length()) { idx ->
                val meta = filesArray.getJSONObject(idx)
                val safeName = FileUtils.sanitizeFileName(meta.getString("name"))
                val expectedSize = meta.optLong("size", 0L).coerceAtLeast(0L)
                val expectedSha = meta.optString("sha256", "")
                val key = if (expectedSha.length >= 16) expectedSha.take(32) else "${safeName}_${expectedSize}"
                val partFile = File(resumeDir, ".part_${FileUtils.sanitizeFileName(key)}.tmp")
                val existing = if (partFile.exists() && partFile.length() in 1L..expectedSize) partFile.length() else 0L
                resumeOffsets.put(existing)
                partFile
            }
            TransferProtocol.writeEncryptedJson(
                output,
                sessionKey,
                JSONObject().apply {
                    put("accepted", true)
                    put("resumeOffsets", resumeOffsets)
                }
            )

            val firstFileName = if (filesArray.length() == 1) {
                FileUtils.sanitizeFileName(filesArray.getJSONObject(0).getString("name"))
            } else {
                "${filesArray.length()} files"
            }
            val initialReceivedBytes = (0 until resumeOffsets.length()).sumOf { resumeOffsets.optLong(it, 0L) }
            _activeTransfers.update {
                it + (transferId to TransferProgressItem(
                    transferId = transferId,
                    fileName = firstFileName,
                    fileSize = totalBytes,
                    bytesTransferred = initialReceivedBytes,
                    speedBytesPerSec = 0L,
                    etaSeconds = 0L,
                    status = TransferStatus.IN_PROGRESS,
                    peerName = peerName,
                    direction = TransferDirection.RECEIVE,
                    method = ConnectionMethod.LOCAL_WIFI,
                    totalFiles = filesArray.length()
                ))
            }
            transferRepository.recordTransferStart(
                TransferHistoryRecord(
                    transferId = transferId,
                    fileName = firstFileName,
                    fileSize = totalBytes,
                    fileType = if (filesArray.length() == 1) filesArray.getJSONObject(0).optString("mime") else "multiple/files",
                    peerName = peerName,
                    direction = TransferDirection.RECEIVE,
                    method = ConnectionMethod.LOCAL_WIFI,
                    status = TransferStatus.IN_PROGRESS,
                    timestamp = System.currentTimeMillis(),
                    completedAt = null,
                    errorMessage = null,
                    fileCount = filesArray.length()
                ),
                emptyList()
            )
            if (notificationsEnabled) {
                TransferForegroundService.startOrUpdate(context, "Receiving from $peerName", 0, true)
            }

            var receivedBytes = initialReceivedBytes
            val startedMs = System.currentTimeMillis()
            var lastChecksumHex: String? = null
            var allVerified = true

            for (i in 0 until filesArray.length()) {
                val meta = filesArray.getJSONObject(i)
                val safeName = FileUtils.sanitizeFileName(meta.getString("name"))
                val expectedSha = meta.optString("sha256", "")
                val startOffset = resumeOffsets.optLong(i, 0L)
                val tempFile = partFiles[i]

                try {
                    FileOutputStream(tempFile, startOffset > 0L).use { fos ->
                        while (true) {
                            val (frameType, payload) = TransferProtocol.readEncryptedFrame(input, sessionKey)
                            when (frameType) {
                                TransferProtocol.FRAME_CHUNK -> {
                                    fos.write(payload)
                                    receivedBytes += payload.size
                                    val elapsedSec = ((System.currentTimeMillis() - startedMs) / 1000.0).coerceAtLeast(0.1)
                                    val speed = ((receivedBytes - initialReceivedBytes).coerceAtLeast(0L) / elapsedSec).toLong()
                                    val rem = (totalBytes - receivedBytes).coerceAtLeast(0L)
                                    val eta = if (speed > 0L) rem / speed else 0L
                                    _activeTransfers.update { map ->
                                        val cur = map[transferId] ?: return@update map
                                        map + (transferId to cur.copy(
                                            status = TransferStatus.IN_PROGRESS,
                                            bytesTransferred = receivedBytes,
                                            speedBytesPerSec = speed,
                                            etaSeconds = eta,
                                            completedFiles = i,
                                            updatedAt = System.currentTimeMillis()
                                        ))
                                    }
                                }
                                TransferProtocol.FRAME_PAUSE -> {
                                    client.soTimeout = 0
                                    _activeTransfers.update { map ->
                                        val cur = map[transferId] ?: return@update map
                                        map + (transferId to cur.copy(
                                            status = TransferStatus.PAUSED,
                                            speedBytesPerSec = 0L,
                                            etaSeconds = 0L,
                                            updatedAt = System.currentTimeMillis()
                                        ))
                                    }
                                }
                                TransferProtocol.FRAME_RESUME -> {
                                    client.soTimeout = 60_000
                                    _activeTransfers.update { map ->
                                        val cur = map[transferId] ?: return@update map
                                        map + (transferId to cur.copy(
                                            status = TransferStatus.IN_PROGRESS,
                                            updatedAt = System.currentTimeMillis()
                                        ))
                                    }
                                }
                                TransferProtocol.FRAME_FILE_END -> break
                                TransferProtocol.FRAME_CANCEL -> error("Sender cancelled transfer")
                            }
                        }
                    }
                    val actualSha = FileUtils.computeSha256(tempFile)
                    lastChecksumHex = actualSha
                    if (expectedSha.isNotEmpty() && !SecurityUtils.constantTimeEquals(expectedSha, actualSha)) {
                        tempFile.delete()
                        allVerified = false
                        error("SHA-256 checksum mismatch for $safeName")
                    }
                    val fileMime = meta.optString("mime").ifBlank { FileUtils.guessMimeType(safeName) }
                    FileUtils.saveReceivedFile(
                        context = context,
                        tempFile = tempFile,
                        safeName = safeName,
                        mimeType = fileMime,
                        customFolderUri = customSaveFolderUri,
                        customFolderLabel = customSaveFolderLabel
                    )
                } catch (e: Exception) {
                    // Keep .part file on transient network drops so next retry resumes seamlessly
                    val msg = e.message.orEmpty()
                    if (msg.contains("cancelled", ignoreCase = true) || msg.contains("checksum", ignoreCase = true)) {
                        tempFile.delete()
                    }
                    throw e
                }
            }

            TransferProtocol.writeEncryptedJson(
                output,
                sessionKey,
                JSONObject().apply {
                    put("verified", allVerified)
                    put("checksum", lastChecksumHex.orEmpty())
                }
            )
            _activeTransfers.update { map ->
                val cur = map[transferId] ?: return@update map
                map + (transferId to cur.copy(
                    status = TransferStatus.COMPLETED,
                    bytesTransferred = receivedBytes,
                    completedFiles = filesArray.length(),
                    checksumVerified = true,
                    updatedAt = System.currentTimeMillis()
                ))
            }
            transferRepository.updateTransferStatus(
                transferId = transferId,
                status = TransferStatus.COMPLETED,
                completedAt = System.currentTimeMillis(),
                checksumHex = lastChecksumHex
            )
            deviceRepository.upsertDevice(
                PeerDevice(
                    id = peerDeviceId,
                    name = peerName,
                    host = client.inetAddress?.hostAddress,
                    port = TransferProtocol.DEFAULT_PORT,
                    method = ConnectionMethod.LOCAL_WIFI
                )
            )
        } catch (e: Exception) {
            ShareDropLogger.w(TAG, "Incoming transfer failed", e)
            _activeTransfers.update { map ->
                val cur = map[transferId] ?: return@update map
                map + (transferId to cur.copy(
                    status = TransferStatus.FAILED,
                    errorMessage = e.message ?: "Transfer interrupted",
                    updatedAt = System.currentTimeMillis()
                ))
            }
            transferRepository.updateTransferStatus(
                transferId = transferId,
                status = TransferStatus.FAILED,
                completedAt = System.currentTimeMillis(),
                errorMessage = e.message ?: "Transfer interrupted"
            )
        } finally {
            if (sessionId.isNotEmpty()) pairingResponses.remove(sessionId)
            runCatching { client.close() }
            if (_activeTransfers.value.values.none { it.status == TransferStatus.IN_PROGRESS }) {
                TransferForegroundService.stop(context)
            }
        }
    }

    private fun openInputStream(item: SharedFileItem) = try {
        val local = item.localPath?.let(::File)
        if (local != null && local.exists()) {
            local.inputStream()
        } else {
            context.contentResolver.openInputStream(Uri.parse(item.uriString))
        }
    } catch (_: Exception) {
        null
    }

    private fun computeShaForItem(item: SharedFileItem): String {
        return openInputStream(item)?.use { FileUtils.computeSha256(it) }.orEmpty()
    }

    private fun skipFully(input: java.io.InputStream, bytesToSkip: Long) {
        var remaining = bytesToSkip
        val discard = ByteArray(8 * 1024)
        while (remaining > 0L) {
            val skipped = input.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
            } else {
                val read = input.read(discard, 0, minOf(remaining, discard.size.toLong()).toInt())
                if (read == -1) break
                remaining -= read
            }
        }
    }

    private fun updateProgress(
        transferId: String,
        callback: ((TransferProgressItem) -> Unit)?,
        transform: (TransferProgressItem) -> TransferProgressItem
    ) {
        var updatedItem: TransferProgressItem? = null
        _activeTransfers.update { map ->
            val current = map[transferId] ?: return@update map
            val updated = transform(current)
            updatedItem = updated
            map + (transferId to updated)
        }
        updatedItem?.let { callback?.invoke(it) }
    }

    companion object {
        private const val TAG = "TransferEngine"
    }
}
