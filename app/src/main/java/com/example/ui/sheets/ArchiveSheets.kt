package com.example.ui.sheets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.domain.model.ArchiveFormat
import com.example.domain.model.ChecksumReport
import com.example.domain.model.SmartExtractAnalysis
import com.example.domain.model.SplitPreset
import com.example.domain.model.VaultPasswordEntry
import com.example.ui.components.formatBytes
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.YvGold
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompressBottomSheet(
    sources: List<String>,
    defaultThreads: Int,
    vaultEntries: List<VaultPasswordEntry>,
    revealedVaultSecrets: Map<String, String>,
    onRevealVaultEntry: (VaultPasswordEntry) -> Unit,
    onDismiss: () -> Unit,
    onConfirmCompress: (
        archiveName: String,
        format: ArchiveFormat,
        level: Int,
        password: String?,
        splitBytes: Long,
        threads: Int
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val baseName = File(sources.firstOrNull() ?: "archive").nameWithoutExtension.ifBlank { "archive" }
    var archiveName by remember { mutableStateOf(baseName) }
    var selectedFormat by remember { mutableStateOf(ArchiveFormat.ZIP) }
    var level by remember { mutableFloatStateOf(6f) }
    var password by remember { mutableStateOf("") }
    var splitPreset by remember { mutableStateOf(SplitPreset.NONE) }
    var threads by remember { mutableIntStateOf(defaultThreads) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Archive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(
                    "Create Archive (${sources.size} source item${if (sources.size > 1) "s" else ""})",
                    style = MaterialTheme.typography.titleLarge
                )
            }

            OutlinedTextField(
                value = archiveName,
                onValueChange = { archiveName = it },
                label = { Text("Output Archive Name") },
                suffix = { Text(".${selectedFormat.extension}") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("compress_name_input")
            )

            Text("Format", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ArchiveFormat.creatableFormats.forEach { fmt ->
                    FilterChip(
                        selected = selectedFormat == fmt,
                        onClick = { selectedFormat = fmt },
                        label = { Text(fmt.displayName) }
                    )
                }
            }

            Text("Compression Level: ${level.roundToInt()} (0=Store, 9=Ultra)", style = MaterialTheme.typography.labelLarge)
            Slider(
                value = level,
                onValueChange = { level = it },
                valueRange = 0f..9f,
                steps = 8
            )

            if (selectedFormat.supportsSplitting) {
                Text("Split Volume Size", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SplitPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = splitPreset == preset,
                            onClick = { splitPreset = preset },
                            label = { Text(preset.label) }
                        )
                    }
                }
            }

            if (selectedFormat.supportsEncryption) {
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("AES-256 Password (Optional)") },
                    visualTransformation = PasswordVisualTransformation(),
                    leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (vaultEntries.isNotEmpty()) {
                    Text("Auto-fill from Keystore Vault:", style = MaterialTheme.typography.labelSmall, color = YvGold)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        vaultEntries.forEach { entry ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    val secret = revealedVaultSecrets[entry.id]
                                    if (secret != null) password = secret else onRevealVaultEntry(entry)
                                },
                                label = { Text(entry.label) }
                            )
                        }
                    }
                }
            }

            Text("CPU Worker Threads: $threads cores", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1, 2, 4, 8).forEach { count ->
                    FilterChip(
                        selected = threads == count,
                        onClick = { threads = count },
                        label = { Text("${count}x") }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        onConfirmCompress(
                            archiveName.ifBlank { "archive" },
                            selectedFormat,
                            level.roundToInt(),
                            password.takeIf { it.isNotEmpty() },
                            if (selectedFormat.supportsSplitting) splitPreset.bytes else 0L,
                            threads
                        )
                    },
                    modifier = Modifier.weight(1f).testTag("confirm_compress_button")
                ) {
                    Text("Start Compression")
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartExtractSheet(
    analysis: SmartExtractAnalysis,
    currentDir: String,
    vaultEntries: List<VaultPasswordEntry>,
    revealedVaultSecrets: Map<String, String>,
    onRevealVaultEntry: (VaultPasswordEntry) -> Unit,
    onDismiss: () -> Unit,
    onTestIntegrity: (File, String?) -> Unit,
    onExtract: (archivePath: String, destDir: String, password: String?, smartSubfolder: Boolean) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var smartSubfolder by remember { mutableStateOf(!analysis.hasSingleRootFolder) }
    var password by remember { mutableStateOf("") }
    val archiveFile = File(analysis.archivePath)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Unarchive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("Smart Extract • ${archiveFile.name}", style = MaterialTheme.typography.titleLarge)
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Entries: ${analysis.entryCount} • Uncompressed: ${formatBytes(analysis.totalUncompressedBytes)}", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        if (analysis.hasSingleRootFolder) "Root Layout: Single folder detected (extracting cleanly)"
                        else "Root Layout: Loose files detected → auto-subfolder '${analysis.suggestedSubfolderName}/' recommended",
                        style = MaterialTheme.typography.bodySmall,
                        color = YvGold
                    )
                    if (analysis.isMultiPart) {
                        Text("Multi-part volume set detected", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            if (analysis.isPotentialZipBomb) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Zip-Bomb Safety Warning: Uncompressed payload ratio exceeds 120x or 4 GB.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Prevent Folder Clutter", style = MaterialTheme.typography.bodyLarge)
                    Text("Auto-create '${analysis.suggestedSubfolderName}/' when needed", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = smartSubfolder, onCheckedChange = { smartSubfolder = it })
            }

            if (analysis.hasEncryptedEntries) {
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Archive Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (vaultEntries.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        vaultEntries.forEach { entry ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    val secret = revealedVaultSecrets[entry.id]
                                    if (secret != null) password = secret else onRevealVaultEntry(entry)
                                },
                                label = { Text("Use '${entry.label}'") }
                            )
                        }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = {
                        onTestIntegrity(archiveFile, password.takeIf { it.isNotEmpty() })
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Test")
                }
                Button(
                    onClick = {
                        onExtract(
                            analysis.archivePath,
                            currentDir,
                            password.takeIf { it.isNotEmpty() },
                            smartSubfolder
                        )
                    },
                    modifier = Modifier.weight(1.4f).testTag("confirm_extract_button")
                ) {
                    Text("Extract Now")
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun ChecksumDialog(
    report: ChecksumReport,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var expectedHash by remember { mutableStateOf("") }
    val normalizedExpected = expectedHash.trim().lowercase()
    val matchedAlgo = remember(normalizedExpected, report) {
        if (normalizedExpected.isEmpty()) null
        else when (normalizedExpected) {
            report.crc32.lowercase() -> "CRC32 Match"
            report.md5.lowercase() -> "MD5 Match"
            report.sha1.lowercase() -> "SHA-1 Match"
            report.sha256.lowercase() -> "SHA-256 Match"
            report.sha512.lowercase() -> "SHA-512 Match"
            else -> "No Match"
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("Checksums • ${report.fileName}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Size: ${formatBytes(report.fileSize)} • CRC Engine: ${if (report.usedNativeCrc) "Native C++ zlib" else "JVM NIO"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = YvGold
                )

                listOf(
                    "CRC32" to report.crc32,
                    "MD5" to report.md5,
                    "SHA-1" to report.sha1,
                    "SHA-256" to report.sha256,
                    "SHA-512" to report.sha512
                ).forEach { (algo, value) ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(algo, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                Text(value, style = MonoCodeStyle)
                            }
                            IconButton(onClick = { clipboard.setText(AnnotatedString(value)) }) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy $algo")
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = expectedHash,
                    onValueChange = { expectedHash = it },
                    label = { Text("Paste Expected Hash to Verify") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (matchedAlgo != null) {
                    Text(
                        text = matchedAlgo,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (matchedAlgo == "No Match") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun ArchivePasswordPromptDialog(
    archiveName: String,
    vaultEntries: List<VaultPasswordEntry>,
    revealedVaultSecrets: Map<String, String>,
    onRevealVaultEntry: (VaultPasswordEntry) -> Unit,
    onDismiss: () -> Unit,
    onConfirmPassword: (String) -> Unit
) {
    var password by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Lock, contentDescription = null, tint = YvGold) },
        title = { Text("Encrypted Archive") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Enter the password for $archiveName to decrypt and inspect its contents.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Archive Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("archive_password_input")
                )
                if (vaultEntries.isNotEmpty()) {
                    Text("Auto-fill from Keystore Vault:", style = MaterialTheme.typography.labelSmall, color = YvGold)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        vaultEntries.forEach { entry ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    val secret = revealedVaultSecrets[entry.id]
                                    if (secret != null) password = secret else onRevealVaultEntry(entry)
                                },
                                label = { Text(entry.label) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (password.isNotEmpty()) onConfirmPassword(password) },
                enabled = password.isNotEmpty(),
                modifier = Modifier.testTag("unlock_archive_button")
            ) {
                Text("Unlock")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

