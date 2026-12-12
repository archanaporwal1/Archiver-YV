package com.example.ui.screens

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.domain.model.ApkInspectionResult
import com.example.domain.model.PreviewPayload
import com.example.ui.components.formatBytes
import com.example.ui.components.formatHexDump
import com.example.ui.components.highlightCodeLine
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.YvGold
import java.io.File

@Composable
fun BuiltInPreviewDialog(
    payload: PreviewPayload,
    onSaveText: (sourcePath: String, updatedText: String) -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler { onDismiss() }

    val initialMode = when {
        payload.isImage -> 2
        payload.isBinary -> 1
        else -> 0
    }
    var mode by remember { mutableIntStateOf(initialMode) } // 0=Code/Text, 1=Hex, 2=Image
    var isEditing by remember { mutableStateOf(false) }
    var editedText by remember(payload) { mutableStateOf(payload.textContent ?: "") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.Rounded.Close, contentDescription = "Close preview")
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = payload.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${formatBytes(payload.byteSize)} • .${payload.extension.ifEmpty { "bin" }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (payload.sourcePath.isNotEmpty() && payload.textContent != null) {
                                if (isEditing) {
                                    IconButton(onClick = {
                                        onSaveText(payload.sourcePath, editedText)
                                        isEditing = false
                                    }) {
                                        Icon(Icons.Rounded.Save, contentDescription = "Save file", tint = MaterialTheme.colorScheme.primary)
                                    }
                                } else {
                                    IconButton(onClick = {
                                        mode = 0
                                        isEditing = true
                                    }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit text file")
                                    }
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                            if (payload.textContent != null) {
                                FilterChip(
                                    selected = mode == 0,
                                    onClick = { mode = 0 },
                                    label = { Text("Code / Text") },
                                    leadingIcon = { Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                )
                            }
                            FilterChip(
                                selected = mode == 1,
                                onClick = {
                                    isEditing = false
                                    mode = 1
                                },
                                label = { Text("Hex Viewer") },
                                leadingIcon = { Icon(Icons.Rounded.DataObject, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            )
                            if (payload.isImage) {
                                FilterChip(
                                    selected = mode == 2,
                                    onClick = { mode = 2 },
                                    label = { Text("Image") }
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(12.dp)
            ) {
                when (mode) {
                    0 -> {
                        if (isEditing) {
                            OutlinedTextField(
                                value = editedText,
                                onValueChange = { editedText = it },
                                textStyle = MonoCodeStyle,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            val lines = remember(editedText) { editedText.lines() }
                            val hScroll = rememberScrollState()
                            LazyColumn(modifier = Modifier.fillMaxSize()) {
                                itemsIndexed(lines) { index, line ->
                                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp)) {
                                        Text(
                                            text = String.format(java.util.Locale.US, "%4d ", index + 1),
                                            style = MonoCodeStyle,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                            modifier = Modifier.width(46.dp)
                                        )
                                        Text(
                                            text = highlightCodeLine(line, payload.extension),
                                            style = MonoCodeStyle,
                                            modifier = Modifier.horizontalScroll(hScroll)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        val hexLines = remember(payload.rawBytes) { formatHexDump(payload.rawBytes) }
                        val hScroll = rememberScrollState()
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                        ) {
                            itemsIndexed(hexLines) { _, line ->
                                Text(
                                    text = line,
                                    style = MonoCodeStyle,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier
                                        .horizontalScroll(hScroll)
                                        .padding(vertical = 2.dp, horizontal = 4.dp)
                                )
                            }
                        }
                    }

                    2 -> {
                        val bitmap = remember(payload.rawBytes) {
                            BitmapFactory.decodeByteArray(payload.rawBytes, 0, payload.rawBytes.size)?.asImageBitmap()
                        }
                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap,
                                contentDescription = payload.title,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Text("Unable to decode image preview", modifier = Modifier.align(Alignment.Center))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ApkInspectorDialog(
    info: ApkInspectionResult,
    onInstall: (File) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Android, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text(info.appName) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(info.packageName, style = MonoCodeStyle, color = YvGold)
                Text(
                    "Version ${info.versionName} (${info.versionCode}) • Min SDK ${info.minSdk} / Target ${info.targetSdk}",
                    style = MaterialTheme.typography.bodySmall
                )
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(6.dp))
                            Text("Signing Certificate SHA-256", style = MaterialTheme.typography.labelLarge)
                        }
                        Text(info.signatureSha256, style = MonoCodeStyle)
                    }
                }

                if (info.splitEntries.isNotEmpty()) {
                    Text("Split APKs (${info.splitEntries.size})", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    info.splitEntries.take(8).forEach { split ->
                        Text("• $split", style = MonoCodeStyle)
                    }
                }

                Text("Requested Permissions (${info.permissions.size})", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                if (info.permissions.isEmpty()) {
                    Text("Zero permissions requested", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                } else {
                    info.permissions.take(15).forEach { perm ->
                        Text("• ${perm.substringAfterLast('.')}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onInstall(File(info.filePath))
                    onDismiss()
                },
                modifier = Modifier.testTag("apk_install_button")
            ) {
                Text("Install ${if (info.isBundle) "Bundle" else "APK"}")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
