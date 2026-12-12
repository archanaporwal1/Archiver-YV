package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.AppThemeAccent
import com.example.domain.model.ArchiveTaskStatus
import com.example.domain.model.DensityMode
import com.example.domain.model.InstalledAppInfo
import com.example.domain.model.ThemeMode
import com.example.domain.model.VaultPasswordEntry
import com.example.ui.components.formatBytes
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.YvGold
import com.example.ui.viewmodel.ArchiverUiState
import java.io.File

@Composable
fun StorageAnalyzerScreen(
    state: ArchiverUiState,
    onRunScan: () -> Unit,
    onDeleteDuplicate: (String) -> Unit,
    onOpenArchive: (File) -> Unit
) {
    val analysis = state.storageAnalysis
    val slicePalette = listOf(
        MaterialTheme.colorScheme.primary,
        YvGold,
        Color(0xFF4BA6FF),
        Color(0xFFFF7EB6),
        Color(0xFFA78BFA),
        Color(0xFFFFB538)
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Box(modifier = Modifier.fillMaxWidth().height(155.dp)) {
                    Image(
                        painter = painterResource(id = R.drawable.img_hero_banner),
                        contentDescription = "Storage analyzer backdrop",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color.Black.copy(alpha = 0.88f), Color.Black.copy(alpha = 0.3f))
                                )
                            )
                    )
                    Column(
                        modifier = Modifier.fillMaxSize().padding(16.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Storage Analyzer", style = MaterialTheme.typography.headlineMedium, color = Color.White)
                            Text(
                                text = analysis?.let {
                                    "Scanned ${formatBytes(it.scannedBytes)} • Free ${formatBytes(it.freeDeviceBytes)}"
                                } ?: "Sunburst breakdown, large archives & SHA-256 duplicates",
                                style = MaterialTheme.typography.bodySmall,
                                color = YvGold
                            )
                        }
                        Button(
                            onClick = onRunScan,
                            enabled = !state.isAnalyzingStorage,
                            modifier = Modifier.testTag("run_storage_scan_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (state.isAnalyzingStorage) "Scanning..." else "Scan Current Root")
                        }
                    }
                }
            }
        }

        if (state.isAnalyzingStorage) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        } else if (analysis != null) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Folder Size Sunburst", style = MaterialTheme.typography.titleMedium)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Canvas(modifier = Modifier.size(130.dp)) {
                                val stroke = 22.dp.toPx()
                                val inset = stroke / 2f
                                val arcSize = Size(size.width - stroke, size.height - stroke)
                                var startAngle = -90f
                                if (analysis.folderBreakdown.isEmpty()) {
                                    drawArc(
                                        color = Color.DarkGray,
                                        startAngle = 0f,
                                        sweepAngle = 360f,
                                        useCenter = false,
                                        topLeft = Offset(inset, inset),
                                        size = arcSize,
                                        style = Stroke(stroke, cap = StrokeCap.Round)
                                    )
                                } else {
                                    analysis.folderBreakdown.take(6).forEachIndexed { idx, item ->
                                        val sweep = (item.fraction * 360f).coerceAtLeast(8f)
                                        drawArc(
                                            color = slicePalette[idx % slicePalette.size],
                                            startAngle = startAngle,
                                            sweepAngle = sweep - 3f,
                                            useCenter = false,
                                            topLeft = Offset(inset, inset),
                                            size = arcSize,
                                            style = Stroke(stroke, cap = StrokeCap.Butt)
                                        )
                                        startAngle += sweep
                                    }
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                analysis.folderBreakdown.take(5).forEachIndexed { idx, folder ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(slicePalette[idx % slicePalette.size])
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            folder.name,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(formatBytes(folder.sizeBytes), style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text("Large Archives (${analysis.largeArchives.size})", style = MaterialTheme.typography.titleMedium)
            }
            items(analysis.largeArchives.take(8)) { node ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    onClick = { onOpenArchive(File(node.path)) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.FolderZip, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(node.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(node.path, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(formatBytes(node.sizeBytes), style = MaterialTheme.typography.labelLarge, color = YvGold)
                    }
                }
            }

            item {
                Text("SHA-256 Duplicate Cleaner (${analysis.duplicateGroups.size} groups)", style = MaterialTheme.typography.titleMedium)
            }
            if (analysis.duplicateGroups.isEmpty()) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                        Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Text("No duplicate files detected in scanned tree.", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            } else {
                items(analysis.duplicateGroups) { group ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "${group.files.size} identical files • ${formatBytes(group.sizeEachBytes)} each",
                                style = MaterialTheme.typography.labelLarge,
                                color = YvGold
                            )
                            Text("SHA-256: ${group.sha256.take(24)}...", style = MonoCodeStyle)
                            group.files.forEachIndexed { idx, f ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        f.path,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (idx > 0) {
                                        IconButton(onClick = { onDeleteDuplicate(f.path) }) {
                                            Icon(Icons.Rounded.CleaningServices, contentDescription = "Clean duplicate", tint = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PasswordVaultScreen(
    state: ArchiverUiState,
    onSavePassword: (String, String) -> Unit,
    onRequestRevealWithBiometric: (VaultPasswordEntry) -> Unit,
    onHidePassword: (String) -> Unit,
    onDeleteEntry: (String) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var showAddDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                border = BorderStroke(1.dp, YvGold.copy(alpha = 0.4f))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Shield, contentDescription = null, tint = YvGold, modifier = Modifier.size(32.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Keystore Password Vault", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "AES-256-GCM hardware-backed offline encryption + BiometricPrompt unlock.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = { showAddDialog = true },
                        modifier = Modifier.testTag("add_vault_password_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add")
                    }
                }
            }
        }

        if (state.vaultEntries.isEmpty()) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(40.dp), tint = YvGold)
                        Spacer(Modifier.height(8.dp))
                        Text("No Saved Passwords", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Save frequently used archive passwords locally to auto-fill ZIP & 7z encryption.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(state.vaultEntries, key = { it.id }) { entry ->
                val revealed = state.revealedVaultSecrets[entry.id]
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(entry.label, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = revealed ?: "•••••••••••• (Keystore Protected)",
                                style = MonoCodeStyle,
                                color = if (revealed != null) YvGold else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = {
                            if (revealed != null) onHidePassword(entry.id)
                            else onRequestRevealWithBiometric(entry)
                        }) {
                            Icon(
                                imageVector = if (revealed != null) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = "Toggle reveal password"
                            )
                        }
                        if (revealed != null) {
                            IconButton(onClick = { clipboard.setText(AnnotatedString(revealed)) }) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy password")
                            }
                        }
                        IconButton(onClick = { onDeleteEntry(entry.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete entry", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var label by remember { mutableStateOf("") }
        var secret by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Store Archive Password") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = label,
                        onValueChange = { label = it },
                        label = { Text("Label (e.g., Work Backups)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = secret,
                        onValueChange = { secret = it },
                        label = { Text("Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (secret.isNotBlank()) {
                        onSavePassword(label.ifBlank { "Archive Secret" }, secret)
                        showAddDialog = false
                    }
                }) {
                    Text("Encrypt & Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun TaskQueueScreen(
    state: ArchiverUiState,
    onTogglePause: (String) -> Unit,
    onCancelTask: (String) -> Unit,
    onClearFinished: () -> Unit,
    onToggleParallel: (Boolean) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Background Worker Queue", style = MaterialTheme.typography.titleLarge)
                        Text(
                            if (state.preferences.parallelQueue) "Parallel mode (up to 3 concurrent workers)" else "Sequential mode (1 task at a time)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = state.preferences.parallelQueue,
                        onCheckedChange = onToggleParallel
                    )
                }
            }
        }

        if (state.tasks.any {
                it.status == ArchiveTaskStatus.COMPLETED ||
                    it.status == ArchiveTaskStatus.FAILED ||
                    it.status == ArchiveTaskStatus.CANCELLED
            }
        ) {
            item {
                OutlinedButton(onClick = onClearFinished, modifier = Modifier.fillMaxWidth()) {
                    Text("Clear Completed / Cancelled Tasks")
                }
            }
        }

        if (state.tasks.isEmpty()) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Rounded.Storage, contentDescription = null, modifier = Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(8.dp))
                        Text("Queue Idle", style = MaterialTheme.typography.titleMedium)
                        Text("Compress, extract, or test archives to monitor live MB/s & ETA here.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        } else {
            items(state.tasks, key = { it.id }) { task ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(task.title, style = MaterialTheme.typography.titleMedium)
                                val speedStr = String.format(java.util.Locale.US, "%.1f MB/s", task.speedBytesPerSec / (1024f * 1024f))
                                Text(
                                    "${task.status.name} • ${task.threadCount} threads • $speedStr • ETA ${task.etaSeconds}s",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = YvGold
                                )
                            }
                            if (task.status == ArchiveTaskStatus.RUNNING || task.status == ArchiveTaskStatus.PAUSED) {
                                IconButton(onClick = { onTogglePause(task.id) }) {
                                    Icon(
                                        imageVector = if (task.status == ArchiveTaskStatus.PAUSED) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                        contentDescription = "Pause or resume task"
                                    )
                                }
                                IconButton(onClick = { onCancelTask(task.id) }) {
                                    Icon(Icons.Rounded.Cancel, contentDescription = "Cancel task", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }

                        LinearProgressIndicator(
                            progress = { task.progress },
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (task.currentFile.isNotEmpty() && task.status == ArchiveTaskStatus.RUNNING) {
                            Text(task.currentFile, style = MonoCodeStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        task.resultSummary?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                        task.errorMessage?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ToolsAndSettingsScreen(
    state: ArchiverUiState,
    onBackupApp: (InstalledAppInfo) -> Unit,
    onRefreshApps: () -> Unit,
    onShareWorkspaceArchive: () -> Unit,
    onOpenSafTree: () -> Unit,
    onRemoveSafTree: (String) -> Unit,
    onUpdateThemeMode: (ThemeMode) -> Unit,
    onUpdateAccent: (AppThemeAccent) -> Unit,
    onUpdateAmoled: (Boolean) -> Unit,
    onUpdateDynamic: (Boolean) -> Unit,
    onUpdateDensity: (DensityMode) -> Unit,
    onUpdateHidden: (Boolean) -> Unit,
    onUpdateThreads: (Int) -> Unit,
    onOpenLegalSection: (LegalSection) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Native & Privacy Engine", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    Text(state.nativeEngineBanner, style = MonoCodeStyle)
                    Text(
                        "AndroidManifest verified: Zero INTERNET permission • 16KB ELF aligned • Offline FileProvider active.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                        OutlinedButton(onClick = onOpenSafTree) {
                            Text("SAF / USB OTG")
                        }
                        Button(onClick = onShareWorkspaceArchive) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Offline File Drop")
                        }
                    }
                    if (state.safTreeUris.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Linked SAF Roots (${state.safTreeUris.size})",
                            style = MaterialTheme.typography.labelLarge,
                            color = YvGold
                        )
                        state.safTreeUris.forEach { uri ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = android.net.Uri.decode(uri).substringAfterLast('/'),
                                    style = MonoCodeStyle,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { onRemoveSafTree(uri) }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Unlink SAF root", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Appearance & Theme", style = MaterialTheme.typography.titleMedium)

                    Text("Theme Mode", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = state.preferences.themeMode == mode,
                                onClick = { onUpdateThemeMode(mode) },
                                label = { Text(mode.label) },
                                modifier = Modifier.testTag("theme_mode_${mode.name.lowercase()}")
                            )
                        }
                    }

                    Text("Accent Palette", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AppThemeAccent.entries.forEach { accent ->
                            FilterChip(
                                selected = state.preferences.accent == accent,
                                onClick = { onUpdateAccent(accent) },
                                label = { Text(accent.label) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Pitch-Black AMOLED Mode (Dark)", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = state.preferences.amoledBlack, onCheckedChange = onUpdateAmoled)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Material You Dynamic Color", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = state.preferences.dynamicColor, onCheckedChange = onUpdateDynamic)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Show Hidden Dotfiles", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = state.preferences.showHiddenFiles, onCheckedChange = onUpdateHidden)
                    }

                    Text("List Density", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DensityMode.entries.forEach { mode ->
                            FilterChip(
                                selected = state.preferences.densityMode == mode,
                                onClick = { onUpdateDensity(mode) },
                                label = { Text(mode.label) }
                            )
                        }
                    }

                    Text("Default Worker Cores: ${state.preferences.defaultThreads}", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(2, 4, 6, 8).forEach { c ->
                            FilterChip(
                                selected = state.preferences.defaultThreads == c,
                                onClick = { onUpdateThreads(c) },
                                label = { Text("${c}x") }
                            )
                        }
                    }
                }
            }
        }

        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Privacy, Terms & Help", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Archiver-YV • Package: in.archiver.yourview • Contact: yourview.in@gmail.com",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onOpenLegalSection(LegalSection.PRIVACY) },
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier.weight(1f).testTag("open_privacy_button")
                        ) {
                            Icon(Icons.Rounded.PrivacyTip, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Privacy", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { onOpenLegalSection(LegalSection.TERMS) },
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier.weight(1f).testTag("open_terms_button")
                        ) {
                            Icon(Icons.Rounded.Gavel, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Terms", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { onOpenLegalSection(LegalSection.HELP) },
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier.weight(1f).testTag("open_help_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.HelpOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Help", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("App Backup (Extract to APK / APKS)", style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = onRefreshApps) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh installed apps")
                }
            }
        }

        if (state.isLoadingApps) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        } else {
            items(state.installedApps.take(20), key = { it.packageName }) { app ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Android, contentDescription = null, tint = Color(0xFF3DDC84))
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(app.appName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${app.packageName} • v${app.versionName} • ${formatBytes(app.sizeBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { onBackupApp(app) }) {
                            Icon(Icons.Rounded.Download, contentDescription = "Backup ${app.appName}")
                        }
                    }
                }
            }
        }
    }
}
