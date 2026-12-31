package com.example.sharedrop.webshare

import android.content.Context
import android.net.Uri
import com.example.sharedrop.core.FileUtils
import com.example.sharedrop.core.NetworkUtils
import com.example.sharedrop.core.SecurityUtils
import com.example.sharedrop.core.ShareDropError
import com.example.sharedrop.core.ShareDropLogger
import com.example.sharedrop.domain.ConnectionMethod
import com.example.sharedrop.domain.SharedFileItem
import com.example.sharedrop.domain.TransferDirection
import com.example.sharedrop.domain.TransferHistoryRecord
import com.example.sharedrop.domain.TransferRepository
import com.example.sharedrop.domain.TransferStatus
import com.example.sharedrop.domain.WebShareClientRequest
import com.example.sharedrop.domain.WebShareClipboardMessage
import com.example.sharedrop.domain.WebShareState
import io.ktor.http.ContentDisposition
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.PartData
import io.ktor.http.content.forEachPart
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.request.header
import io.ktor.server.request.receiveMultipart
import io.ktor.server.request.receiveText
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondOutputStream
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import io.ktor.server.websocket.WebSockets
import io.ktor.server.websocket.webSocket
import io.ktor.utils.io.jvm.javaio.copyTo
import io.ktor.websocket.DefaultWebSocketSession
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.SecureRandom
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Embedded Ktor CIO local HTTP + WebSocket server for browser-based Web Share Mode.
 * Security controls:
 * - Binds strictly to the local LAN IPv4 address (never cellular / external interface)
 * - Short-lived one-time session token required for all API and WebSocket operations
 * - Explicit receiver approval required per browser client IP before upload/download
 * - Upload size cap, filename sanitization, path traversal boundary check
 * - Safe textContent DOM updates inside the served browser UI
 */
class WebShareServer(
    private val context: Context,
    private val transferRepository: TransferRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var server: EmbeddedServer<*, *>? = null
    private var expiryJob: Job? = null

    private val _state = MutableStateFlow(WebShareState())
    val state: StateFlow<WebShareState> = _state.asStateFlow()

    private val approvedClientIps = ConcurrentHashMap.newKeySet<String>()
    private val unlockedClientIps = ConcurrentHashMap.newKeySet<String>()
    private val wsSessions = CopyOnWriteArraySet<DefaultWebSocketSession>()
    private val secureRandom = SecureRandom()

    @Volatile
    private var activeToken: String? = null
    @Volatile
    private var expiresAtMs: Long = 0L
    @Volatile
    private var pinLockEnabled: Boolean = false
    @Volatile
    private var currentPin: String = ""
    @Volatile
    var customSaveFolderUriProvider: (() -> String?) = { null }
    @Volatile
    var customSaveFolderLabelProvider: (() -> String?) = { null }

    fun setPinLock(enabled: Boolean) {
        pinLockEnabled = enabled
        if (enabled && currentPin.length != 4) {
            currentPin = generateFourDigitPin()
        }
        if (!enabled) {
            unlockedClientIps.clear()
        }
        _state.update {
            it.copy(pinEnabled = enabled, accessPin = if (enabled) currentPin else "")
        }
        broadcastStatus("pin_policy_changed")
    }

    fun regeneratePin(): String {
        val next = generateFourDigitPin()
        currentPin = next
        unlockedClientIps.clear()
        _state.update {
            it.copy(pinEnabled = pinLockEnabled, accessPin = next)
        }
        broadcastStatus("pin_changed")
        return next
    }

    private fun generateFourDigitPin(): String =
        String.format(Locale.US, "%04d", secureRandom.nextInt(10_000))

    private fun isPinUnlocked(remoteIp: String): Boolean {
        if (!pinLockEnabled || currentPin.length != 4) return true
        return unlockedClientIps.contains(remoteIp)
    }

    fun setSharedFiles(files: List<SharedFileItem>) {
        _state.update { it.copy(sharedFiles = files) }
        broadcastStatus("Shared files updated (${files.size})")
    }

    fun sendClipboardMessage(text: String, senderLabel: String = "Phone") {
        val clean = text.trim().take(20_000)
        if (clean.isEmpty()) return
        val msg = WebShareClipboardMessage(
            id = UUID.randomUUID().toString(),
            text = clean,
            fromBrowser = false,
            senderLabel = senderLabel
        )
        _state.update { cur ->
            cur.copy(
                clipboardMessages = (listOf(msg) + cur.clipboardMessages).take(30),
                recentEvents = (listOf("Sent note to browser") + cur.recentEvents).take(20)
            )
        }
        broadcastStatus("clipboard_updated")
    }

    fun approveClient(requestId: String) {
        val req = _state.value.pendingClients.firstOrNull { it.requestId == requestId } ?: return
        approvedClientIps.add(req.remoteAddress)
        _state.update { cur ->
            cur.copy(
                pendingClients = cur.pendingClients.filterNot { it.requestId == requestId },
                approvedClientsCount = approvedClientIps.size,
                recentEvents = (listOf("Approved browser ${req.remoteAddress}") + cur.recentEvents).take(20)
            )
        }
        broadcastStatus("Browser approved")
    }

    fun rejectClient(requestId: String) {
        val req = _state.value.pendingClients.firstOrNull { it.requestId == requestId } ?: return
        _state.update { cur ->
            cur.copy(
                pendingClients = cur.pendingClients.filterNot { it.requestId == requestId },
                recentEvents = (listOf("Declined browser ${req.remoteAddress}") + cur.recentEvents).take(20)
            )
        }
    }

    fun start(timeoutMinutes: Int = 10, requirePin: Boolean = pinLockEnabled): Result<String> {
        stop()
        val bindIp = NetworkUtils.getLocalIpAddress()
            ?: run {
                val err = ShareDropError.WebShareFailure("No local Wi-Fi or Hotspot network address detected.")
                _state.update { it.copy(error = err) }
                return Result.failure(IllegalStateException(err.message))
            }
        val port = NetworkUtils.findAvailablePort(DEFAULT_WEB_PORT)
        val token = SecurityUtils.generatePairingToken()
        val expiry = System.currentTimeMillis() + (timeoutMinutes.coerceIn(2, 60) * 60_000L)
        activeToken = token
        expiresAtMs = expiry
        pinLockEnabled = requirePin
        if (requirePin) {
            currentPin = generateFourDigitPin()
        }
        approvedClientIps.clear()
        unlockedClientIps.clear()

        return runCatching {
            val engine = embeddedServer(CIO, host = bindIp, port = port) {
                install(WebSockets)
                routing {
                    get("/") {
                        if (!validateActiveSession(call.request.queryParameters["token"])) {
                            call.respondText(
                                "RimiWire Send Web Share: Invalid or expired session token. Scan the QR code on the phone again.",
                                status = HttpStatusCode.Unauthorized
                            )
                            return@get
                        }
                        val remoteIp = call.request.local.remoteHost
                        if (!isPinUnlocked(remoteIp)) {
                            call.respondText(
                                text = buildPinGateHtml(),
                                contentType = ContentType.Text.Html
                            )
                            return@get
                        }
                        if (!approvedClientIps.contains(remoteIp)) {
                            registerPendingClient(
                                remoteIp = remoteIp,
                                userAgent = call.request.header(HttpHeaders.UserAgent) ?: "Browser"
                            )
                        }
                        call.respondText(
                            text = buildWebClientHtml(),
                            contentType = ContentType.Text.Html
                        )
                    }

                    post("/api/unlock") {
                        val t = call.request.header("X-ShareDrop-Token")
                            ?: call.request.queryParameters["token"]
                        if (!validateActiveSession(t)) {
                            call.respond(HttpStatusCode.Unauthorized, "Invalid session")
                            return@post
                        }
                        val rawBody = runCatching { call.receiveText() }.getOrDefault("")
                        val suppliedPin = runCatching { JSONObject(rawBody).optString("pin", "") }
                            .getOrDefault("")
                            .trim()
                        if (!pinLockEnabled || (suppliedPin.length == 4 && SecurityUtils.constantTimeEquals(currentPin, suppliedPin))) {
                            val remoteIp = call.request.local.remoteHost
                            unlockedClientIps.add(remoteIp)
                            if (!approvedClientIps.contains(remoteIp)) {
                                registerPendingClient(
                                    remoteIp = remoteIp,
                                    userAgent = call.request.header(HttpHeaders.UserAgent) ?: "Browser"
                                )
                            }
                            call.respondText(JSONObject().apply { put("ok", true) }.toString(), ContentType.Application.Json)
                        } else {
                            call.respond(HttpStatusCode.Unauthorized, "Incorrect PIN")
                        }
                    }

                    get("/api/status") {
                        val t = call.request.header("X-ShareDrop-Token")
                            ?: call.request.queryParameters["token"]
                        if (!validateActiveSession(t)) {
                            call.respond(HttpStatusCode.Unauthorized, "Invalid session")
                            return@get
                        }
                        val remoteIp = call.request.local.remoteHost
                        if (!isPinUnlocked(remoteIp)) {
                            call.respond(HttpStatusCode.Unauthorized, "PIN required")
                            return@get
                        }
                        val approved = approvedClientIps.contains(remoteIp)
                        if (!approved) {
                            registerPendingClient(
                                remoteIp = remoteIp,
                                userAgent = call.request.header(HttpHeaders.UserAgent) ?: "Browser"
                            )
                        }
                        val filesJson = JSONArray()
                        if (approved) {
                            _state.value.sharedFiles.forEachIndexed { index, item ->
                                filesJson.put(
                                    JSONObject().apply {
                                        put("idx", index)
                                        put("name", item.name)
                                        put("size", item.sizeBytes)
                                        put("sizeLabel", FileUtils.formatBytes(item.sizeBytes))
                                    }
                                )
                            }
                        }
                        val resp = JSONObject().apply {
                            put("approved", approved)
                            put("expiresAt", expiresAtMs)
                            put("files", filesJson)
                        }
                        call.respondText(resp.toString(), ContentType.Application.Json)
                    }

                    get("/api/download/{index}") {
                        val t = call.request.queryParameters["token"]
                        val remoteIp = call.request.local.remoteHost
                        if (!validateActiveSession(t) || !isPinUnlocked(remoteIp) || !approvedClientIps.contains(remoteIp)) {
                            call.respond(HttpStatusCode.Forbidden, "Approval required on phone")
                            return@get
                        }
                        val idx = call.parameters["index"]?.toIntOrNull()
                        val item = idx?.let { _state.value.sharedFiles.getOrNull(it) }
                        if (item == null) {
                            call.respond(HttpStatusCode.NotFound, "File not found")
                            return@get
                        }
                        val safeName = FileUtils.sanitizeFileName(item.name)
                        call.response.header(
                            HttpHeaders.ContentDisposition,
                            ContentDisposition.Attachment.withParameter(
                                ContentDisposition.Parameters.FileName, safeName
                            ).toString()
                        )
                        val contentType = runCatching { ContentType.parse(item.mimeType) }
                            .getOrDefault(ContentType.Application.OctetStream)
                        call.respondOutputStream(contentType) {
                            val input = openStreamForItem(item)
                                ?: error("Cannot open file stream")
                            input.use { stream ->
                                stream.copyTo(this)
                            }
                        }
                        _state.update { cur ->
                            cur.copy(
                                sentCount = cur.sentCount + 1,
                                recentEvents = (listOf("Browser downloaded $safeName") + cur.recentEvents).take(20)
                            )
                        }
                        broadcastStatus("Downloaded $safeName")
                    }

                    post("/api/upload") {
                        val t = call.request.header("X-ShareDrop-Token")
                            ?: call.request.queryParameters["token"]
                        val remoteIp = call.request.local.remoteHost
                        if (!validateActiveSession(t) || !isPinUnlocked(remoteIp) || !approvedClientIps.contains(remoteIp)) {
                            call.respond(HttpStatusCode.Forbidden, "Approval required on phone")
                            return@post
                        }
                        val receiveDir = FileUtils.receivedDir(context)
                        val multipart = call.receiveMultipart(formFieldLimit = MAX_UPLOAD_BYTES)
                        var uploadedCount = 0

                        multipart.forEachPart { part ->
                            if (part is PartData.FileItem) {
                                val rawName = part.originalFileName ?: "browser_upload"
                                val safeName = FileUtils.sanitizeFileName(rawName, "web")
                                val temp = File(receiveDir, ".part_${UUID.randomUUID()}.tmp")
                                var written = 0L
                                try {
                                    FileOutputStream(temp).use { fos ->
                                        part.provider().copyTo(fos)
                                    }
                                    written = temp.length()
                                    if (written > MAX_UPLOAD_BYTES) {
                                        temp.delete()
                                    } else {
                                        val sha = FileUtils.computeSha256(temp)
                                        val mime = FileUtils.guessMimeType(safeName)
                                        val saved = FileUtils.saveReceivedFile(
                                            context = context,
                                            tempFile = temp,
                                            safeName = safeName,
                                            mimeType = mime,
                                            customFolderUri = customSaveFolderUriProvider(),
                                            customFolderLabel = customSaveFolderLabelProvider()
                                        )
                                        val tid = UUID.randomUUID().toString()
                                        transferRepository.recordTransferStart(
                                            TransferHistoryRecord(
                                                transferId = tid,
                                                fileName = saved.displayName,
                                                fileSize = written,
                                                fileType = mime,
                                                peerName = "Web Browser (${call.request.local.remoteHost})",
                                                direction = TransferDirection.RECEIVE,
                                                method = ConnectionMethod.WEB_SHARE,
                                                status = TransferStatus.COMPLETED,
                                                timestamp = System.currentTimeMillis(),
                                                completedAt = System.currentTimeMillis(),
                                                errorMessage = null,
                                                checksumHex = sha
                                            ),
                                            emptyList()
                                        )
                                        uploadedCount++
                                        _state.update { cur ->
                                            cur.copy(
                                                receivedCount = cur.receivedCount + 1,
                                                recentEvents = (listOf("Received ${saved.displayName} (${FileUtils.formatBytes(written)})") + cur.recentEvents).take(20)
                                            )
                                        }
                                        broadcastStatus("Received ${saved.displayName}")
                                    }
                                } finally {
                                    if (temp.exists()) temp.delete()
                                }
                            }
                            part.dispose()
                        }
                        call.respondText(
                            JSONObject().apply { put("uploaded", uploadedCount) }.toString(),
                            ContentType.Application.Json
                        )
                    }

                    get("/api/clipboard") {
                        val t = call.request.header("X-ShareDrop-Token")
                            ?: call.request.queryParameters["token"]
                        val remoteIp = call.request.local.remoteHost
                        if (!validateActiveSession(t) || !isPinUnlocked(remoteIp) || !approvedClientIps.contains(remoteIp)) {
                            call.respond(HttpStatusCode.Forbidden, "Approval required on phone")
                            return@get
                        }
                        val arr = JSONArray()
                        _state.value.clipboardMessages.forEach { msg ->
                            arr.put(
                                JSONObject().apply {
                                    put("id", msg.id)
                                    put("text", msg.text)
                                    put("fromBrowser", msg.fromBrowser)
                                    put("sender", msg.senderLabel)
                                    put("timestamp", msg.timestamp)
                                }
                            )
                        }
                        call.respondText(arr.toString(), ContentType.Application.Json)
                    }

                    post("/api/clipboard") {
                        val t = call.request.header("X-ShareDrop-Token")
                            ?: call.request.queryParameters["token"]
                        val remoteIp = call.request.local.remoteHost
                        if (!validateActiveSession(t) || !isPinUnlocked(remoteIp) || !approvedClientIps.contains(remoteIp)) {
                            call.respond(HttpStatusCode.Forbidden, "Approval required on phone")
                            return@post
                        }
                        val rawBody = runCatching { call.receiveText() }.getOrDefault("")
                        val text = runCatching { JSONObject(rawBody).optString("text", "") }
                            .getOrDefault(rawBody)
                            .trim()
                            .take(20_000)
                        if (text.isEmpty()) {
                            call.respond(HttpStatusCode.BadRequest, "Empty text")
                            return@post
                        }
                        val msg = WebShareClipboardMessage(
                            id = UUID.randomUUID().toString(),
                            text = text,
                            fromBrowser = true,
                            senderLabel = "Browser ($remoteIp)"
                        )
                        _state.update { cur ->
                            cur.copy(
                                clipboardMessages = (listOf(msg) + cur.clipboardMessages).take(30),
                                recentEvents = (listOf("Received note from browser ($remoteIp)") + cur.recentEvents).take(20)
                            )
                        }
                        broadcastStatus("clipboard_updated")
                        call.respondText(JSONObject().apply { put("ok", true) }.toString(), ContentType.Application.Json)
                    }

                    webSocket("/ws") {
                        val t = call.request.queryParameters["token"]
                        if (!validateActiveSession(t)) {
                            close(io.ktor.websocket.CloseReason(io.ktor.websocket.CloseReason.Codes.VIOLATED_POLICY, "Unauthorized"))
                            return@webSocket
                        }
                        wsSessions.add(this)
                        try {
                            send(Frame.Text(JSONObject().apply { put("type", "connected") }.toString()))
                            for (frame in incoming) {
                                // Server-push channel only
                            }
                        } finally {
                            wsSessions.remove(this)
                        }
                    }
                }
            }.start(wait = false)

            server = engine
            val fullUrl = "http://$bindIp:$port/?token=$token"
            _state.update {
                it.copy(
                    isRunning = true,
                    url = fullUrl,
                    token = token,
                    expiresAtMs = expiry,
                    pendingClients = emptyList(),
                    approvedClientsCount = 0,
                    clipboardMessages = emptyList(),
                    pinEnabled = pinLockEnabled,
                    accessPin = if (pinLockEnabled) currentPin else "",
                    recentEvents = listOf("Web Share started on $bindIp:$port"),
                    error = null
                )
            }
            expiryJob = scope.launch {
                val waitMs = (expiry - System.currentTimeMillis()).coerceAtLeast(1_000L)
                delay(waitMs)
                stop()
            }
            ShareDropLogger.d(TAG, "Ktor WebShare started on $bindIp:$port")
            fullUrl
        }.onFailure { e ->
            ShareDropLogger.e(TAG, "Failed to start Ktor WebShare", e)
            _state.update {
                it.copy(
                    isRunning = false,
                    error = ShareDropError.WebShareFailure(e.message ?: "Failed to start local server")
                )
            }
        }
    }

    fun stop() {
        expiryJob?.cancel()
        expiryJob = null
        wsSessions.clear()
        runCatching { server?.stop(200, 500) }
        server = null
        activeToken = null
        expiresAtMs = 0L
        approvedClientIps.clear()
        unlockedClientIps.clear()
        _state.update {
            it.copy(
                isRunning = false,
                url = null,
                token = null,
                pendingClients = emptyList(),
                approvedClientsCount = 0,
                pinEnabled = pinLockEnabled,
                accessPin = if (pinLockEnabled) currentPin else ""
            )
        }
    }

    private fun validateActiveSession(candidate: String?): Boolean {
        val current = activeToken ?: return false
        if (System.currentTimeMillis() > expiresAtMs) return false
        if (candidate.isNullOrBlank()) return false
        return SecurityUtils.constantTimeEquals(current, candidate)
    }

    private fun registerPendingClient(remoteIp: String, userAgent: String) {
        _state.update { cur ->
            if (cur.pendingClients.any { it.remoteAddress == remoteIp }) cur
            else cur.copy(
                pendingClients = cur.pendingClients + WebShareClientRequest(
                    requestId = UUID.randomUUID().toString(),
                    remoteAddress = remoteIp,
                    userAgent = userAgent.take(80)
                ),
                recentEvents = (listOf("Browser waiting approval: $remoteIp") + cur.recentEvents).take(20)
            )
        }
    }

    private fun openStreamForItem(item: SharedFileItem) = try {
        val file = item.localPath?.let(::File)
        if (file != null && file.exists()) file.inputStream()
        else context.contentResolver.openInputStream(Uri.parse(item.uriString))
    } catch (_: Exception) {
        null
    }

    private fun broadcastStatus(message: String) {
        scope.launch {
            val payload = JSONObject().apply {
                put("type", "event")
                put("message", message)
            }.toString()
            wsSessions.forEach { session ->
                runCatching { session.send(Frame.Text(payload)) }
            }
        }
    }

    private fun buildWebClientHtml(): String {
        return """
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>RimiWire Send Web Share</title>
  <style>
    body { margin:0; font-family:Roboto,system-ui,-apple-system,sans-serif; background:#101416; color:#F2F6F5; padding:20px; }
    .card { max-width:640px; margin:0 auto 16px; background:#171E20; border:1px solid #3A4849; border-radius:18px; padding:20px; }
    h1 { margin:0 0 6px; font-size:22px; font-weight:600; color:#F2F6F5; }
    h2 { margin:0 0 12px; font-size:17px; font-weight:500; color:#F2F6F5; }
    p.sub { margin:0; color:#AAB8B6; font-size:14px; line-height:1.45; }
    .badge { display:inline-block; padding:4px 10px; border-radius:10px; background:#20292B; color:#55D6BE; font-size:12px; font-weight:500; margin-bottom:12px; }
    button { background:#55D6BE; color:#08211D; border:none; border-radius:14px; padding:12px 20px; font-weight:600; font-size:14px; cursor:pointer; }
    .file { display:flex; justify-content:space-between; align-items:center; padding:12px 0; border-bottom:1px solid #3A4849; gap:12px; font-size:14px; }
    .file:last-child { border-bottom:none; }
    a.dl { color:#55D6BE; text-decoration:none; font-weight:600; white-space:nowrap; }
    #status { color:#AAB8B6; font-size:13px; margin-top:10px; }
    input[type=file] { color:#F2F6F5; width:100%; margin:12px 0; }
    textarea { width:100%; box-sizing:border-box; min-height:74px; border-radius:12px; border:1px solid #3A4849; background:#101416; color:#F2F6F5; padding:10px; font-family:inherit; font-size:14px; resize:vertical; margin-bottom:10px; }
    .note { padding:10px 12px; background:#101416; border:1px solid #2A3537; border-radius:12px; margin-top:8px; font-size:14px; white-space:pre-wrap; word-break:break-word; }
    .note-meta { display:flex; justify-content:space-between; align-items:center; margin-bottom:6px; color:#AAB8B6; font-size:12px; }
    .btn-ghost { background:#20292B; color:#55D6BE; padding:6px 12px; border-radius:8px; font-size:12px; }
  </style>
</head>
<body>
  <div class="card">
    <span class="badge">Offline Local LAN • No Internet Required</span>
    <h1>RimiWire Send Web Share</h1>
    <p class="sub" id="approvalMsg">Checking phone approval...</p>
  </div>
  <div class="card" id="clipCard" style="display:none;">
    <h2 style="margin-top:0;font-size:18px;">Live Clipboard (Phone ↔ Browser)</h2>
    <textarea id="clipInput" placeholder="Type text or paste a link to send to the phone..."></textarea>
    <button id="clipBtn" type="button">Send Text</button>
    <div id="clipStatus" style="color:#AAB8B6;font-size:13px;margin-top:8px;"></div>
    <div id="clipList" style="margin-top:10px;"></div>
  </div>
  <div class="card" id="uploadCard" style="display:none;">
    <h2 style="margin-top:0;font-size:18px;">Send Files to Phone</h2>
    <input type="file" id="fileInput" multiple />
    <button id="uploadBtn" type="button">Upload Selected</button>
    <div id="status"></div>
  </div>
  <div class="card" id="filesCard" style="display:none;">
    <h2 style="margin-top:0;font-size:18px;">Download from Phone</h2>
    <div id="fileList"></div>
  </div>
<script>
const params = new URLSearchParams(window.location.search);
const token = params.get('token') || '';
async function refreshClipboard() {
  const res = await fetch('/api/clipboard?token=' + encodeURIComponent(token));
  if (!res.ok) return;
  const msgs = await res.json();
  const list = document.getElementById('clipList');
  list.textContent = '';
  msgs.forEach(m => {
    const box = document.createElement('div');
    box.className = 'note';
    const meta = document.createElement('div');
    meta.className = 'note-meta';
    const who = document.createElement('span');
    who.textContent = m.sender;
    const copyBtn = document.createElement('button');
    copyBtn.className = 'btn-ghost';
    copyBtn.type = 'button';
    copyBtn.textContent = 'Copy';
    copyBtn.addEventListener('click', () => {
      navigator.clipboard?.writeText(m.text);
      copyBtn.textContent = 'Copied!';
      setTimeout(() => { copyBtn.textContent = 'Copy'; }, 1200);
    });
    meta.appendChild(who);
    meta.appendChild(copyBtn);
    const body = document.createElement('div');
    body.textContent = m.text;
    box.appendChild(meta);
    box.appendChild(body);
    list.appendChild(box);
  });
}
async function refresh() {
  const res = await fetch('/api/status?token=' + encodeURIComponent(token));
  if (!res.ok) {
    document.getElementById('approvalMsg').textContent = 'Session expired or invalid.';
    return;
  }
  const data = await res.json();
  if (!data.approved) {
    document.getElementById('approvalMsg').textContent = 'Waiting for approval on the Android phone...';
    document.getElementById('clipCard').style.display = 'none';
    document.getElementById('uploadCard').style.display = 'none';
    document.getElementById('filesCard').style.display = 'none';
    return;
  }
  document.getElementById('approvalMsg').textContent = 'Connected to RimiWire Send. Ready to transfer.';
  document.getElementById('clipCard').style.display = 'block';
  document.getElementById('uploadCard').style.display = 'block';
  document.getElementById('filesCard').style.display = 'block';
  refreshClipboard();
  const list = document.getElementById('fileList');
  list.textContent = '';
  if (!data.files.length) {
    const empty = document.createElement('p');
    empty.className = 'sub';
    empty.textContent = 'No files shared from the phone yet.';
    list.appendChild(empty);
  } else {
    data.files.forEach(f => {
      const row = document.createElement('div');
      row.className = 'file';
      const info = document.createElement('span');
      info.textContent = f.name + ' (' + f.sizeLabel + ')';
      const link = document.createElement('a');
      link.className = 'dl';
      link.href = '/api/download/' + f.idx + '?token=' + encodeURIComponent(token);
      link.textContent = 'Download';
      row.appendChild(info);
      row.appendChild(link);
      list.appendChild(row);
    });
  }
}
document.getElementById('clipBtn').addEventListener('click', async () => {
  const input = document.getElementById('clipInput');
  const txt = (input.value || '').trim();
  if (!txt) return;
  document.getElementById('clipStatus').textContent = 'Sending...';
  const res = await fetch('/api/clipboard?token=' + encodeURIComponent(token), {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ text: txt })
  });
  document.getElementById('clipStatus').textContent = res.ok ? 'Sent to phone!' : 'Failed to send.';
  if (res.ok) {
    input.value = '';
    refreshClipboard();
  }
});
document.getElementById('uploadBtn').addEventListener('click', async () => {
  const input = document.getElementById('fileInput');
  if (!input.files.length) return;
  const form = new FormData();
  for (const f of input.files) form.append('files', f, f.name);
  document.getElementById('status').textContent = 'Uploading...';
  const res = await fetch('/api/upload?token=' + encodeURIComponent(token), { method:'POST', body:form });
  document.getElementById('status').textContent = res.ok ? 'Upload complete!' : 'Upload failed.';
  input.value = '';
});
try {
  const proto = location.protocol === 'https:' ? 'wss://' : 'ws://';
  const ws = new WebSocket(proto + location.host + '/ws?token=' + encodeURIComponent(token));
  ws.onmessage = () => refresh();
} catch (_) {}
refresh();
setInterval(refresh, 3000);
</script>
</body>
</html>
        """.trimIndent()
    }

    private fun buildPinGateHtml(): String = """
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>RimiWire Send — PIN Required</title>
<style>
  * { box-sizing: border-box; font-family: system-ui, -apple-system, Roboto, sans-serif; }
  body { margin: 0; min-height: 100vh; display: grid; place-items: center; padding: 20px; background: #101416; color: #F2F6F5; }
  .card { width: 100%; max-width: 360px; background: #171E20; border: 1px solid #3A4849; border-radius: 20px; padding: 28px 24px; text-align: center; }
  h1 { margin: 0 0 8px; font-size: 20px; }
  p { margin: 0 0 20px; font-size: 13px; color: #AAB8B6; line-height: 1.45; }
  input { width: 100%; text-align: center; letter-spacing: 12px; font-size: 28px; font-weight: 700; padding: 14px; border-radius: 14px; border: 1px solid #3A4849; background: #20292B; color: #F2F6F5; outline: none; }
  input:focus { border-color: #55D6BE; }
  button { margin-top: 14px; width: 100%; padding: 14px; border-radius: 14px; border: none; background: #55D6BE; color: #101416; font-size: 15px; font-weight: 700; cursor: pointer; }
  .err { margin-top: 12px; font-size: 13px; color: #F08B86; min-height: 18px; }
</style>
</head>
<body>
  <div class="card">
    <h1>RimiWire Send</h1>
    <p>Enter the 4-digit PIN shown on the phone to unlock Web Share.</p>
    <input id="pin" type="password" inputmode="numeric" maxlength="4" placeholder="••••" autofocus />
    <button id="unlockBtn">Unlock</button>
    <div class="err" id="err"></div>
  </div>
<script>
const params = new URLSearchParams(location.search);
const token = params.get('token') || '';
async function unlock() {
  const pin = (document.getElementById('pin').value || '').trim();
  if (pin.length !== 4) {
    document.getElementById('err').textContent = 'Enter all 4 digits.';
    return;
  }
  const res = await fetch('/api/unlock?token=' + encodeURIComponent(token), {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ pin })
  });
  if (res.ok) {
    location.reload();
  } else {
    document.getElementById('err').textContent = 'Incorrect PIN. Check your phone and try again.';
  }
}
document.getElementById('unlockBtn').addEventListener('click', unlock);
document.getElementById('pin').addEventListener('keydown', (e) => { if (e.key === 'Enter') unlock(); });
</script>
</body>
</html>
    """.trimIndent()

    companion object {
        private const val TAG = "WebShareServer"
        private const val DEFAULT_WEB_PORT = 45888
        private const val MAX_UPLOAD_BYTES = 500L * 1024L * 1024L // 500 MB per request
    }
}
