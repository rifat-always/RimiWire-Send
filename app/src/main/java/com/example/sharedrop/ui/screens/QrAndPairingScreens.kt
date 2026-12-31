package com.example.sharedrop.ui.screens

import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.sharedrop.core.FileUtils
import com.example.sharedrop.core.PermissionHelper
import com.example.sharedrop.domain.PairingConfirmationRequest
import com.example.sharedrop.domain.PairingPayload
import com.example.sharedrop.pairing.QrCodeUtils
import com.example.sharedrop.ui.components.AppTopBar
import com.example.sharedrop.ui.components.CenteredContentColumn
import com.example.sharedrop.ui.components.IconActionButton
import com.example.sharedrop.ui.components.PermissionExplanationSheet
import com.example.sharedrop.ui.components.PrimaryButton
import com.example.sharedrop.ui.components.SecondaryButton
import com.example.sharedrop.ui.components.SpecCard
import com.example.ui.theme.ShareDropRadius
import com.example.ui.theme.ShareDropSpacing
import com.example.ui.theme.ShareDropThemeTokens
import com.example.ui.theme.tabular
import kotlinx.coroutines.delay
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

@Composable
fun QrDisplayScreen(
    payload: PairingPayload?,
    onRegenerate: () -> Unit,
    onBack: () -> Unit
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        if (payload == null || payload.isExpired()) onRegenerate()
        while (true) {
            delay(1_000)
            nowMs = System.currentTimeMillis()
        }
    }

    val remainingSeconds = remember(payload, nowMs) {
        if (payload == null) 0L else ((payload.expiresAtEpochMs - nowMs) / 1000L).coerceAtLeast(0L)
    }
    val isExpired = payload != null && remainingSeconds == 0L
    val qrBitmap = remember(payload) {
        payload?.let { QrCodeUtils.generateQrBitmap(QrCodeUtils.encodePayload(it), 640) }
    }
    var qrAppeared by remember(payload?.sessionId) { mutableStateOf(false) }
    val qrScale by animateFloatAsState(
        targetValue = if (qrAppeared) 1f else 0.86f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "qrScale"
    )
    LaunchedEffect(payload?.sessionId) { qrAppeared = true }
    val extra = ShareDropThemeTokens.colors

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        CenteredContentColumn(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                AppTopBar(title = "Connect with QR code", onBack = onBack)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = ShareDropSpacing.screen),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = Color.White,
                        tonalElevation = 0.dp,
                        modifier = Modifier
                            .size(268.dp)
                            .scale(qrScale)
                            .border(
                                width = 2.dp,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.30f),
                                shape = RoundedCornerShape(24.dp)
                            )
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(ShareDropSpacing.screen),
                            contentAlignment = Alignment.Center
                        ) {
                            if (qrBitmap != null && !isExpired) {
                                Image(
                                    bitmap = qrBitmap.asImageBitmap(),
                                    contentDescription = "RimiWire Send pairing QR code",
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(
                                    text = if (isExpired) "Code expired" else "Preparing code…",
                                    color = Color.Black,
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(ShareDropSpacing.section))
                    if (payload != null) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                        ) {
                            Text(
                                text = "${payload.deviceName} • ${payload.host}",
                                style = MaterialTheme.typography.labelMedium.tabular(),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }
                        Spacer(Modifier.height(ShareDropSpacing.md))
                    }
                    Text(
                        text = "Scan this code from the other device to pair securely.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(ShareDropSpacing.sm))
                    val expiryText = if (isExpired) {
                        "Session expired • Refresh for a new code"
                    } else {
                        val mins = remainingSeconds / 60
                        val secs = remainingSeconds % 60
                        "Expires in ${mins}:${secs.toString().padStart(2, '0')}"
                    }
                    val expiryColor = when {
                        isExpired -> extra.error
                        remainingSeconds < 60L -> extra.warning
                        else -> MaterialTheme.colorScheme.primary
                    }
                    Surface(
                        shape = RoundedCornerShape(ShareDropRadius.chip),
                        color = expiryColor.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = expiryText,
                            style = MaterialTheme.typography.labelMedium.tabular(),
                            color = expiryColor,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                SecondaryButton(
                    text = "Refresh QR code",
                    icon = Icons.Outlined.Refresh,
                    onClick = onRegenerate,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(ShareDropSpacing.screen)
                )
            }
        }
    }
}

@Composable
fun QrScannerScreen(
    onQrDecoded: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasCameraPermission by remember { mutableStateOf(PermissionHelper.hasCameraPermission(context)) }
    var showRationale by remember { mutableStateOf(!hasCameraPermission) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var torchOn by remember { mutableStateOf(false) }
    var showManualDialog by remember { mutableStateOf(false) }
    var manualCodeInput by remember { mutableStateOf("") }
    val decodedOnce = remember { AtomicBoolean(false) }
    val analyzerExecutor = remember { Executors.newSingleThreadExecutor() }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { boundCamera?.cameraControl?.enableTorch(false) }
            analyzerExecutor.shutdownNow()
        }
    }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted -> hasCameraPermission = granted }

    if (showRationale && !hasCameraPermission) {
        PermissionExplanationSheet(
            title = "Camera access",
            message = PermissionHelper.CAMERA_RATIONALE,
            onAllow = {
                showRationale = false
                launcher.launch(android.Manifest.permission.CAMERA)
            },
            onDismiss = { showRationale = false }
        )
    }

    if (showManualDialog) {
        AlertDialog(
            onDismissRequest = { showManualDialog = false },
            containerColor = ShareDropThemeTokens.colors.surfaceElevated,
            title = { Text("Enter pairing code", style = MaterialTheme.typography.titleLarge) },
            text = {
                OutlinedTextField(
                    value = manualCodeInput,
                    onValueChange = { manualCodeInput = it },
                    label = { Text("RimiWire Send pairing link") },
                    singleLine = true,
                    shape = RoundedCornerShape(ShareDropRadius.control),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showManualDialog = false
                        val cleaned = manualCodeInput.trim()
                        if (cleaned.isNotEmpty()) onQrDecoded(cleaned)
                    }
                ) { Text("Connect") }
            },
            dismissButton = {
                TextButton(onClick = { showManualDialog = false }) { Text("Cancel") }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (hasCameraPermission) Color.Black else MaterialTheme.colorScheme.background)
    ) {
        AppTopBar(
            title = "Scan QR code",
            onBack = onBack,
            contentColor = if (hasCameraPermission) Color.White else MaterialTheme.colorScheme.onBackground,
            actions = {
                if (hasCameraPermission && boundCamera?.cameraInfo?.hasFlashUnit() == true) {
                    IconActionButton(
                        icon = if (torchOn) Icons.Outlined.FlashOn else Icons.Outlined.FlashOff,
                        contentDescription = if (torchOn) "Turn off flashlight" else "Turn on flashlight",
                        onClick = {
                            torchOn = !torchOn
                            boundCamera?.cameraControl?.enableTorch(torchOn)
                        },
                        tint = Color.White
                    )
                }
            }
        )

        if (!hasCameraPermission) {
            CenteredContentColumn(modifier = Modifier.weight(1f)) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(ShareDropSpacing.xl),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.QrCodeScanner,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(Modifier.height(ShareDropSpacing.md))
                    Text("Camera access needed", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(ShareDropSpacing.sm))
                    Text(
                        PermissionHelper.CAMERA_RATIONALE,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(ShareDropSpacing.section))
                    PrimaryButton(
                        text = "Allow camera",
                        onClick = { launcher.launch(android.Manifest.permission.CAMERA) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(ShareDropSpacing.sm))
                    SecondaryButton(
                        text = "Enter pairing code manually",
                        onClick = { showManualDialog = true },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        } else {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                AndroidView(
                    factory = { ctx ->
                        val previewView = PreviewView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        }
                        val cameraFuture = ProcessCameraProvider.getInstance(ctx)
                        cameraFuture.addListener({
                            val provider = cameraFuture.get()
                            val preview = Preview.Builder().build().also {
                                it.surfaceProvider = previewView.surfaceProvider
                            }
                            val analysis = ImageAnalysis.Builder()
                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                .build()
                            analysis.setAnalyzer(analyzerExecutor) { imageProxy ->
                                try {
                                    if (!decodedOnce.get()) {
                                        val plane = imageProxy.planes[0]
                                        val buffer = plane.buffer
                                        val bytes = ByteArray(buffer.remaining())
                                        buffer.get(bytes)
                                        val text = QrCodeUtils.decodeYuvFrame(bytes, imageProxy.width, imageProxy.height)
                                        if (text != null && decodedOnce.compareAndSet(false, true)) {
                                            previewView.post { onQrDecoded(text) }
                                        }
                                    }
                                } finally {
                                    imageProxy.close()
                                }
                            }
                            runCatching {
                                provider.unbindAll()
                                boundCamera = provider.bindToLifecycle(
                                    lifecycleOwner,
                                    CameraSelector.DEFAULT_BACK_CAMERA,
                                    preview,
                                    analysis
                                )
                            }
                        }, ContextCompat.getMainExecutor(ctx))
                        previewView
                    },
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .size(236.dp)
                        .border(2.5.dp, Color.White, RoundedCornerShape(ShareDropRadius.panel))
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(ShareDropSpacing.major),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Place the QR code inside the frame.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White
                    )
                    TextButton(onClick = { showManualDialog = true }) {
                        Text("Enter code manually", color = Color.White.copy(alpha = 0.85f))
                    }
                }
            }
        }
    }
}

@Composable
fun PairingConfirmScreen(
    request: PairingConfirmationRequest?,
    onAccept: (trustDevice: Boolean) -> Unit,
    onReject: () -> Unit
) {
    var trustChecked by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        CenteredContentColumn(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(ShareDropSpacing.screen),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.VerifiedUser,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(32.dp)
                    )
                }
                Spacer(Modifier.height(ShareDropSpacing.section))
                Text(
                    text = "Incoming files",
                    style = MaterialTheme.typography.headlineMedium,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(ShareDropSpacing.section))
                if (request != null) {
                    SpecCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(ShareDropSpacing.screen),
                            verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.md)
                        ) {
                            PairingDetailRow("From", request.peerName)
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                            PairingDetailRow(
                                "Files",
                                "${request.fileCount} file${if (request.fileCount == 1) "" else "s"}"
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                            PairingDetailRow("Total size", FileUtils.formatBytes(request.totalBytes))
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                            PairingDetailRow(
                                "Security code",
                                request.sasCode.chunked(3).joinToString(" ")
                            )
                        }
                    }
                    Spacer(Modifier.height(ShareDropSpacing.md))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = trustChecked, onCheckedChange = { trustChecked = it })
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Trust this device",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(ShareDropSpacing.major))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(ShareDropSpacing.md)
                ) {
                    SecondaryButton(
                        text = "Decline",
                        onClick = onReject,
                        modifier = Modifier.weight(1f)
                    )
                    PrimaryButton(
                        text = "Accept",
                        onClick = { onAccept(trustChecked) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun PairingDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(ShareDropSpacing.md))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.tabular(),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}
