package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.BuildConfig
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.YvGold

enum class LegalSection(val title: String) {
    PRIVACY("Privacy Policy"),
    TERMS("Terms of Use"),
    HELP("Help & Guide")
}

@Composable
fun LegalAndHelpDialog(
    initialSection: LegalSection,
    onDismiss: () -> Unit
) {
    BackHandler { onDismiss() }
    var activeSection by remember(initialSection) { mutableStateOf(initialSection) }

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
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.testTag("close_legal_dialog")
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Close")
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Archiver-YV Compliance & Help", style = MaterialTheme.typography.titleLarge)
                                Text(
                                    "${BuildConfig.APPLICATION_ID} • v${BuildConfig.VERSION_NAME}",
                                    style = MonoCodeStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(top = 6.dp)
                        ) {
                            LegalSection.entries.forEach { section ->
                                FilterChip(
                                    selected = activeSection == section,
                                    onClick = { activeSection = section },
                                    label = { Text(section.title) },
                                    leadingIcon = {
                                        val icon = when (section) {
                                            LegalSection.PRIVACY -> Icons.Rounded.PrivacyTip
                                            LegalSection.TERMS -> Icons.Rounded.Gavel
                                            LegalSection.HELP -> Icons.AutoMirrored.Rounded.HelpOutline
                                        }
                                        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
                                    },
                                    modifier = Modifier.testTag("legal_tab_${section.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (activeSection) {
                    LegalSection.PRIVACY -> PrivacyPolicyContent()
                    LegalSection.TERMS -> TermsOfUseContent()
                    LegalSection.HELP -> HelpGuideContent()
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun PrivacyPolicyContent() {
    InfoBannerCard(
        title = "100% Offline Privacy Guarantee",
        body = "Archiver-YV declares zero INTERNET permission in AndroidManifest.xml. No data can ever leave your device."
    )
    PolicySectionCard(
        heading = "1. Data Collection & Telemetry",
        body = "Archiver-YV (in.archiver.yourview) does not collect, transmit, sell, or share any personal information, usage analytics, crash reports, advertising identifiers, or file metadata. There are zero ads and zero third-party tracking SDKs."
    )
    PolicySectionCard(
        heading = "2. Device Storage & SAF Access",
        body = "Files and archives you browse, compress, extract, inspect, or edit are processed exclusively on your device. You may use the built-in Workspace and Storage Access Framework (SAF / USB OTG) pickers without granting broad storage permissions, or optionally grant All Files Access (MANAGE_EXTERNAL_STORAGE) for local file management across device folders."
    )
    PolicySectionCard(
        heading = "3. Password Vault & Biometric Unlock",
        body = "Passwords saved in the Password Vault are encrypted on-device using AndroidKeyStore AES-256-GCM keys and stored locally in app-private storage (archiver_yv_vault.json) with cloud backup disabled (android:allowBackup=false). Biometric authentication is handled solely by Android's BiometricPrompt API; Archiver-YV never accesses or stores raw biometric templates."
    )
    PolicySectionCard(
        heading = "4. APK Inspection & Offline Sharing",
        body = "Inspecting an APK/APKS/XAPK file reads its manifest, permissions, and signing certificate hash locally via Android PackageManager. Opening an APK for installation or sharing files offline hands off the file URI securely via Android FileProvider and system Chooser intents."
    )
    PolicySectionCard(
        heading = "5. Data Deletion & Developer Contact",
        body = "Because all settings, workspace samples, and Keystore vault entries reside strictly on your device, clearing app data or uninstalling Archiver-YV permanently deletes them. Privacy questions: yourview.in@gmail.com."
    )
}

@Composable
private fun TermsOfUseContent() {
    InfoBannerCard(
        title = "Terms of Use • Archiver-YV",
        body = "Effective for Archiver-YV v${BuildConfig.VERSION_NAME} (Package ID: ${BuildConfig.APPLICATION_ID})."
    )
    PolicySectionCard(
        heading = "1. Permitted Offline Utility Use",
        body = "Archiver-YV is provided as an offline archive compression, extraction, checksum verification, storage analysis, and file management utility for files and packages you own or have permission to access."
    )
    PolicySectionCard(
        heading = "2. Encryption & Password Responsibility",
        body = "When creating AES-256 encrypted ZIP archives or storing secrets in the Keystore Password Vault, you are solely responsible for remembering your passwords. Cloud backup is intentionally disabled; the developer cannot recover forgotten passwords or deleted vault entries."
    )
    PolicySectionCard(
        heading = "3. Archive Safety & File Operations",
        body = "Archiver-YV blocks Zip-Slip path traversal and warns when an archive triggers Zip-Bomb safety thresholds (over 4 GB uncompressed or >120x compression ratio). Always verify checksums (CRC32, MD5, SHA-1, SHA-256, SHA-512) and maintain backups before performing in-place archive edits, file deletions, or duplicate cleanup."
    )
    PolicySectionCard(
        heading = "4. Open-Source Compression Libraries",
        body = "Archive operations use Apache Commons Compress, Zip4j, Tukaani XZ, and zlib (including C++17 JNI native acceleration when compiled with NDK). Notice: RAR extraction requires a full NDK unrar build and is clearly marked unsupported in standard builds."
    )
    PolicySectionCard(
        heading = "5. Disclaimer & Support",
        body = "The application is provided 'as is' without warranties of any kind. For support, bug reports, or legal inquiries, contact yourview.in@gmail.com."
    )
}

@Composable
private fun HelpGuideContent() {
    InfoBannerCard(
        title = "Archiver-YV Quick Guide",
        body = "Master single-tap icon selection, Smart Extract, Dual-Pane transfers, and built-in code/hex viewers."
    )
    PolicySectionCard(
        heading = "Single-Tap Selection vs Opening",
        body = "• Tap the square icon on the left of any row to select or multi-select items.\n• Tap the filename to open folders, browse directly inside archives (ZIP, 7z, TAR, TAR.GZ, TAR.BZ2, TAR.XZ, APK, MTZ, EPUB, JAR), or launch the built-in previewer."
    )
    PolicySectionCard(
        heading = "Creating & Splitting Archives",
        body = "Select one or more files/folders, then tap the Compress icon in the top toolbar (or + → New Archive). Choose ZIP, 7z, TAR, TAR.GZ, TAR.BZ2, TAR.XZ, GZIP, BZIP2, XZ, or CPIO, adjust compression level 0–9, optionally enable AES-256 encryption (ZIP), pick a split volume size (25 MB, 100 MB, 2 GB, 4 GB), and choose CPU worker threads."
    )
    PolicySectionCard(
        heading = "Smart Extract & Integrity Test",
        body = "Tap ⋮ next to any archive and pick Smart Extract. Archiver-YV inspects the archive root layout and automatically creates a named subfolder if loose files would clutter your destination folder. Use Test Integrity to verify every entry without writing files to disk."
    )
    PolicySectionCard(
        heading = "Dual-Pane, Tabs & Search",
        body = "• Use the + button in the tab strip to open multiple folder tabs.\n• Tap the Splitscreen icon in the top bar for Dual-Pane mode (side-by-side in landscape/tablet, top-bottom in portrait) with one-tap transfer arrows.\n• Search supports wildcards (*.zip, app_?.apk) and regex (prefix with re:, e.g. re:^backup_\\d+)."
    )
    PolicySectionCard(
        heading = "Built-in Previews, Checksums & Dark/Light Mode",
        body = "• Text/Code files open with syntax highlighting, line numbers, inline edit/save, and a Hex Viewer tab.\n• Binary files open directly in the JetBrains Mono Hex Viewer.\n• Toggle Dark / Light mode anytime via the sun/moon icon in the top bar or under Tools → Appearance (System / Dark / Light, Pitch-Black AMOLED, Material You Dynamic Color, and 4 accent palettes).\n• Need help? Email yourview.in@gmail.com."
    )
}

@Composable
private fun InfoBannerCard(title: String, body: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        border = BorderStroke(1.dp, YvGold.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = YvGold, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(12.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium, color = YvGold, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(2.dp))
                Text(body, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun PolicySectionCard(heading: String, body: String) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(heading, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            Text(body, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
