package com.example.sharedrop.ui.screens

import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.widget.Toast
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.sharedrop.core.FileUtils
import com.example.sharedrop.domain.FileCategory
import com.example.sharedrop.domain.SharedFileItem
import com.example.sharedrop.ui.components.IconActionButton
import com.example.sharedrop.ui.components.PrimaryButton
import com.example.sharedrop.ui.components.SecondaryButton
import com.example.sharedrop.ui.components.SpecCard
import com.example.ui.theme.ShareDropRadius
import com.example.ui.theme.ShareDropSpacing
import com.example.ui.theme.ShareDropThemeTokens
import com.example.ui.theme.tabular
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.Locale

private val TEXT_PREVIEW_EXTENSIONS = setOf(
    "txt", "md", "csv", "json", "log", "xml", "yaml", "yml", "ini", "cfg", "html", "htm", "js", "ts", "kt", "java", "py"
)

private const val MAX_TEXT_PREVIEW_BYTES = 200 * 1024

private enum class InAppPreviewKind {
    IMAGE,
    VIDEO,
    AUDIO,
    TEXT
}

private fun resolvePreviewKind(item: SharedFileItem): InAppPreviewKind? {
    val mime = item.mimeType.lowercase(Locale.ROOT)
    val ext = item.name.substringAfterLast('.', "").lowercase(Locale.ROOT)
    return when {
        item.category == FileCategory.PHOTOS || mime.startsWith("image/") -> InAppPreviewKind.IMAGE
        item.category == FileCategory.VIDEOS || mime.startsWith("video/") -> InAppPreviewKind.VIDEO
        item.category == FileCategory.AUDIO || mime.startsWith("audio/") -> InAppPreviewKind.AUDIO
        mime.startsWith("text/") || mime == "application/json" || mime == "application/xml" || ext in TEXT_PREVIEW_EXTENSIONS -> {
            InAppPreviewKind.TEXT
        }
        else -> null
    }
}

fun isPreviewableInApp(item: SharedFileItem): Boolean = resolvePreviewKind(item) != null

@Composable
fun FilePreviewDialog(
    item: SharedFileItem,
    onOpenExternal: () -> Unit,
    onShare: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val kind = remember(item.id, item.mimeType, item.name) { resolvePreviewKind(item) }
    val colors = ShareDropThemeTokens.colors

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .testTag("file_preview_dialog"),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Surface(
                    color = colors.surfaceElevated,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconActionButton(
                            icon = Icons.Outlined.Close,
                            contentDescription = "Close preview",
                            onClick = onDismiss,
                            modifier = Modifier.testTag("preview_close_button")
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 6.dp)
                        ) {
                            Text(
                                text = item.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = FileUtils.formatBytes(item.sizeBytes),
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                        if (onShare != null) {
                            IconActionButton(
                                icon = Icons.Outlined.Share,
                                contentDescription = "Share file",
                                onClick = onShare
                            )
                        }
                        IconActionButton(
                            icon = Icons.AutoMirrored.Outlined.OpenInNew,
                            contentDescription = "Open with external app",
                            onClick = onOpenExternal,
                            modifier = Modifier.testTag("preview_open_external_button")
                        )
                    }
                }

                // Body
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    when (kind) {
                        InAppPreviewKind.IMAGE -> ImagePreviewBody(item = item)
                        InAppPreviewKind.VIDEO -> VideoPreviewBody(item = item, onOpenExternal = onOpenExternal)
                        InAppPreviewKind.AUDIO -> AudioPreviewBody(item = item, onOpenExternal = onOpenExternal)
                        InAppPreviewKind.TEXT -> TextPreviewBody(item = item, onOpenExternal = onOpenExternal)
                        null -> UnsupportedPreviewBody(item = item, onOpenExternal = onOpenExternal)
                    }
                }
            }
        }
    }
}

@Composable
private fun ImagePreviewBody(item: SharedFileItem) {
    var scale by remember(item.id) { mutableFloatStateOf(1f) }
    var offset by remember(item.id) { mutableStateOf(Offset.Zero) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .pointerInput(item.id) {
                detectTapGestures(
                    onDoubleTap = {
                        if (scale > 1.2f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.5f
                        }
                    }
                )
            }
            .pointerInput(item.id) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val newScale = (scale * zoom).coerceIn(1f, 5f)
                    scale = newScale
                    if (newScale > 1f) {
                        val maxX = (size.width * (newScale - 1f)) / 2f
                        val maxY = (size.height * (newScale - 1f)) / 2f
                        offset = Offset(
                            x = (offset.x + pan.x).coerceIn(-maxX, maxX),
                            y = (offset.y + pan.y).coerceIn(-maxY, maxY)
                        )
                    } else {
                        offset = Offset.Zero
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = item.uriString,
            contentDescription = item.name,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y
                )
        )

        if (scale <= 1.05f) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = ShareDropThemeTokens.colors.surfaceElevated.copy(alpha = 0.85f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = ShareDropSpacing.major)
            ) {
                Text(
                    text = "Pinch or double-tap to zoom",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun AudioPreviewBody(
    item: SharedFileItem,
    onOpenExternal: () -> Unit
) {
    val context = LocalContext.current
    var isPrepared by remember(item.id) { mutableStateOf(false) }
    var isPlaying by remember(item.id) { mutableStateOf(false) }
    var durationMs by remember(item.id) { mutableIntStateOf(0) }
    var positionMs by remember(item.id) { mutableIntStateOf(0) }
    var loadError by remember(item.id) { mutableStateOf<String?>(null) }

    val mediaPlayer = remember(item.id) { MediaPlayer() }

    DisposableEffect(mediaPlayer, item.uriString) {
        var disposed = false
        try {
            mediaPlayer.setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build()
            )
            mediaPlayer.setDataSource(context, Uri.parse(item.uriString))
            mediaPlayer.setOnPreparedListener { player ->
                if (!disposed) {
                    durationMs = player.duration.coerceAtLeast(0)
                    isPrepared = true
                }
            }
            mediaPlayer.setOnCompletionListener {
                if (!disposed) {
                    isPlaying = false
                    positionMs = 0
                }
            }
            mediaPlayer.setOnErrorListener { _, _, _ ->
                if (!disposed) {
                    loadError = "Unable to play this audio file here."
                    isPlaying = false
                }
                true
            }
            mediaPlayer.prepareAsync()
        } catch (_: Exception) {
            loadError = "Unable to load this audio file."
        }
        onDispose {
            disposed = true
            runCatching {
                if (mediaPlayer.isPlaying) mediaPlayer.stop()
            }
            runCatching { mediaPlayer.release() }
        }
    }

    LaunchedEffect(isPlaying, isPrepared) {
        while (isPlaying && isPrepared) {
            positionMs = runCatching { mediaPlayer.currentPosition }.getOrDefault(positionMs)
            delay(250L)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ShareDropSpacing.screen),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.section)
    ) {
        SpecCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(ShareDropSpacing.major),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.md)
            ) {
                Box(
                    modifier = Modifier
                        .size(88.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AudioFile,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(44.dp)
                    )
                }

                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (loadError != null) {
                    Text(
                        text = loadError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    SecondaryButton(
                        text = "Open with app",
                        icon = Icons.AutoMirrored.Outlined.OpenInNew,
                        onClick = onOpenExternal
                    )
                } else if (!isPrepared) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
                    Text(
                        text = "Loading audio…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Slider(
                            value = if (durationMs > 0) positionMs.toFloat().coerceIn(0f, durationMs.toFloat()) else 0f,
                            onValueChange = { next ->
                                val target = next.toInt()
                                positionMs = target
                                runCatching { mediaPlayer.seekTo(target) }
                            },
                            valueRange = 0f..durationMs.coerceAtLeast(1).toFloat(),
                            modifier = Modifier.testTag("audio_preview_slider")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = formatAudioTime(positionMs),
                                style = MaterialTheme.typography.labelSmall.tabular(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = formatAudioTime(durationMs),
                                style = MaterialTheme.typography.labelSmall.tabular(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    FilledIconButton(
                        onClick = {
                            if (isPlaying) {
                                runCatching { mediaPlayer.pause() }
                                isPlaying = false
                            } else {
                                runCatching {
                                    mediaPlayer.start()
                                    isPlaying = true
                                }
                            }
                        },
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .size(60.dp)
                            .testTag("audio_preview_play_pause")
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
            }
        }
    }
}

private data class TextPreviewState(
    val loading: Boolean = true,
    val content: String = "",
    val truncated: Boolean = false,
    val error: String? = null
)

@Composable
private fun TextPreviewBody(
    item: SharedFileItem,
    onOpenExternal: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    var state by remember(item.id) { mutableStateOf(TextPreviewState()) }

    LaunchedEffect(item.uriString) {
        state = withContext(Dispatchers.IO) {
            runCatching {
                val stream = context.contentResolver.openInputStream(Uri.parse(item.uriString))
                    ?: error("File stream unavailable")
                stream.use { input ->
                    val out = ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    var total = 0
                    var truncated = false
                    while (true) {
                        val remaining = (MAX_TEXT_PREVIEW_BYTES + 1) - total
                        if (remaining <= 0) {
                            truncated = true
                            break
                        }
                        val read = input.read(buffer, 0, minOf(buffer.size, remaining))
                        if (read <= 0) break
                        if (total + read > MAX_TEXT_PREVIEW_BYTES) {
                            out.write(buffer, 0, MAX_TEXT_PREVIEW_BYTES - total)
                            truncated = true
                            break
                        }
                        out.write(buffer, 0, read)
                        total += read
                    }
                    TextPreviewState(
                        loading = false,
                        content = out.toString(Charsets.UTF_8.name()),
                        truncated = truncated
                    )
                }
            }.getOrElse {
                TextPreviewState(loading = false, error = "Couldn't read text preview.")
            }
        }
    }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1500L)
            copied = false
        }
    }

    when {
        state.loading -> CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
        state.error != null -> {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.md),
                modifier = Modifier.padding(ShareDropSpacing.screen)
            ) {
                Text(state.error.orEmpty(), color = MaterialTheme.colorScheme.error)
                SecondaryButton(
                    text = "Open with app",
                    icon = Icons.AutoMirrored.Outlined.OpenInNew,
                    onClick = onOpenExternal
                )
            }
        }
        else -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = ShareDropSpacing.screen, vertical = ShareDropSpacing.md),
                verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.sm)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (state.truncated) "Showing first 200 KB" else "Text preview",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SecondaryButton(
                        text = if (copied) "Copied" else "Copy text",
                        icon = if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                        onClick = {
                            clipboard.setText(AnnotatedString(state.content))
                            copied = true
                            Toast.makeText(context, "Text copied", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.testTag("text_preview_copy_button")
                    )
                }
                SpecCard(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    SelectionContainer {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(ShareDropSpacing.screen)
                        ) {
                            Text(
                                text = state.content.ifEmpty { "(Empty file)" },
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UnsupportedPreviewBody(
    item: SharedFileItem,
    onOpenExternal: () -> Unit
) {
    Column(
        modifier = Modifier.padding(ShareDropSpacing.screen),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.md)
    ) {
        Icon(
            imageVector = Icons.Outlined.Description,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(48.dp)
        )
        Text(
            text = "Preview isn't available for ${item.name}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(4.dp))
        PrimaryButton(
            text = "Open with app",
            icon = Icons.AutoMirrored.Outlined.OpenInNew,
            onClick = onOpenExternal
        )
    }
}

@Composable
private fun VideoPreviewBody(
    item: SharedFileItem,
    onOpenExternal: () -> Unit
) {
    var videoViewRef by remember(item.id) { mutableStateOf<VideoView?>(null) }
    var isPrepared by remember(item.id) { mutableStateOf(false) }
    var isPlaying by remember(item.id) { mutableStateOf(false) }
    var durationMs by remember(item.id) { mutableIntStateOf(0) }
    var positionMs by remember(item.id) { mutableIntStateOf(0) }
    var hasError by remember(item.id) { mutableStateOf(false) }
    val uri = remember(item.uriString) { Uri.parse(item.uriString) }

    DisposableEffect(item.id) {
        onDispose {
            runCatching { videoViewRef?.stopPlayback() }
            videoViewRef = null
        }
    }

    LaunchedEffect(isPlaying, isPrepared) {
        while (isPlaying && isPrepared) {
            val vv = videoViewRef
            if (vv != null) {
                positionMs = runCatching { vv.currentPosition }.getOrDefault(positionMs)
                if (!runCatching { vv.isPlaying }.getOrDefault(false)) {
                    isPlaying = false
                }
            }
            delay(250L)
        }
    }

    if (hasError) {
        UnsupportedPreviewBody(item = item, onOpenExternal = onOpenExternal)
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(androidx.compose.ui.graphics.Color.Black),
            contentAlignment = Alignment.Center
        ) {
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        videoViewRef = this
                        setVideoURI(uri)
                        setOnPreparedListener { mp ->
                            durationMs = mp.duration.coerceAtLeast(0)
                            isPrepared = true
                            start()
                            isPlaying = true
                        }
                        setOnCompletionListener {
                            isPlaying = false
                            positionMs = durationMs
                        }
                        setOnErrorListener { _, _, _ ->
                            hasError = true
                            true
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("video_preview_player")
            )
            if (!isPrepared) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        }

        Surface(
            color = ShareDropThemeTokens.colors.surfaceElevated,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = ShareDropSpacing.screen, vertical = ShareDropSpacing.md),
                verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.xs)
            ) {
                Slider(
                    value = if (durationMs > 0) positionMs.toFloat().coerceIn(0f, durationMs.toFloat()) else 0f,
                    onValueChange = { newVal ->
                        positionMs = newVal.toInt()
                        runCatching { videoViewRef?.seekTo(positionMs) }
                    },
                    valueRange = 0f..durationMs.coerceAtLeast(1).toFloat(),
                    enabled = isPrepared
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formatAudioTime(positionMs),
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FilledIconButton(
                        onClick = {
                            val vv = videoViewRef ?: return@FilledIconButton
                            if (isPlaying) {
                                vv.pause()
                                isPlaying = false
                            } else {
                                if (positionMs >= durationMs - 200 && durationMs > 0) {
                                    vv.seekTo(0)
                                    positionMs = 0
                                }
                                vv.start()
                                isPlaying = true
                            }
                        },
                        enabled = isPrepared,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("video_play_pause_button")
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                            contentDescription = if (isPlaying) "Pause video" else "Play video"
                        )
                    }
                    Text(
                        text = formatAudioTime(durationMs),
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private fun formatAudioTime(ms: Int): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val min = totalSec / 60
    val sec = totalSec % 60
    return String.format(Locale.US, "%d:%02d", min, sec)
}
