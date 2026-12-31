package com.example.sharedrop.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.sharedrop.domain.ReceivedTextMessage
import com.example.sharedrop.ui.components.AppTopBar
import com.example.sharedrop.ui.components.CenteredContentColumn
import com.example.sharedrop.ui.components.InfoBadge
import com.example.sharedrop.ui.components.PrimaryButton
import com.example.sharedrop.ui.components.SecondaryButton
import com.example.ui.theme.ShareDropRadius
import com.example.ui.theme.ShareDropSpacing
import com.example.ui.theme.ShareDropThemeTokens
import com.example.ui.theme.tabular

@Composable
fun ShareTextScreen(
    initialText: String = "",
    onSendText: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var text by remember { mutableStateOf(initialText) }
    val trimmed = text.trim()
    val looksLikeUrl = remember(trimmed) {
        (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)) &&
            !trimmed.contains(' ') && !trimmed.contains('\n')
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        CenteredContentColumn(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = ShareDropSpacing.major)
            ) {
                AppTopBar(
                    title = "Send text or link",
                    subtitle = "Encrypted peer-to-peer",
                    onBack = onBack
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = ShareDropSpacing.screen, vertical = ShareDropSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.md)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(ShareDropSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SecondaryButton(
                            text = "Paste clipboard",
                            icon = Icons.Outlined.ContentPaste,
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                val clipText = clipboard?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                                if (!clipText.isNullOrBlank()) {
                                    text = clipText
                                } else {
                                    Toast.makeText(context, "Clipboard is empty.", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.testTag("paste_clipboard_button")
                        )
                        if (text.isNotEmpty()) {
                            TextButton(onClick = { text = "" }) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Clear",
                                    modifier = Modifier.size(16.dp)
                                )
                                Text("Clear", modifier = Modifier.padding(start = 4.dp))
                            }
                        }
                    }

                    OutlinedTextField(
                        value = text,
                        onValueChange = { if (it.length <= 20_000) text = it },
                        placeholder = { Text("Type a message, note, or paste a link…") },
                        shape = RoundedCornerShape(ShareDropRadius.card),
                        minLines = 6,
                        maxLines = 12,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 180.dp)
                            .testTag("share_text_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (looksLikeUrl) {
                            InfoBadge(
                                label = "Link detected",
                                color = MaterialTheme.colorScheme.primary,
                                icon = Icons.Outlined.Link
                            )
                        } else {
                            Spacer(Modifier.height(1.dp))
                        }
                        Text(
                            text = "${text.length} chars",
                            style = MaterialTheme.typography.labelSmall.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                PrimaryButton(
                    text = "Choose device to send",
                    icon = Icons.AutoMirrored.Outlined.Send,
                    enabled = trimmed.isNotEmpty(),
                    onClick = { onSendText(trimmed) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = ShareDropSpacing.screen)
                        .testTag("share_text_continue_button")
                )
            }
        }
    }
}

@Composable
fun ReceivedTextDialog(
    message: ReceivedTextMessage,
    onSaveAsFile: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val extra = ShareDropThemeTokens.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = extra.surfaceElevated,
        shape = RoundedCornerShape(ShareDropRadius.card),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (message.isUrl) "Link received" else "Text received",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "From ${message.peerName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(ShareDropSpacing.md)) {
                Surface(
                    shape = RoundedCornerShape(ShareDropRadius.control),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                ) {
                    SelectionContainer {
                        Text(
                            text = message.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .verticalScroll(rememberScrollState())
                                .padding(12.dp)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(ShareDropSpacing.sm)
                ) {
                    SecondaryButton(
                        text = "Copy",
                        icon = Icons.Outlined.ContentCopy,
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            clipboard?.setPrimaryClip(ClipData.newPlainText("RimiWire Send text", message.text))
                            Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    SecondaryButton(
                        text = "Save .txt",
                        icon = Icons.Outlined.SaveAlt,
                        onClick = {
                            onSaveAsFile()
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (message.isUrl) {
                    Button(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(message.text.trim())))
                            }.onFailure {
                                Toast.makeText(context, "Couldn't open link.", Toast.LENGTH_SHORT).show()
                            }
                            onDismiss()
                        },
                        shape = RoundedCornerShape(ShareDropRadius.control),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Text("Open link", modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
