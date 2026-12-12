package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Queue
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.domain.model.ArchiveFormat
import com.example.domain.model.ArchiveTaskStatus
import com.example.domain.model.ThemeMode
import com.example.domain.model.VaultPasswordEntry
import com.example.ui.screens.ApkInspectorDialog
import com.example.ui.screens.BuiltInPreviewDialog
import com.example.ui.screens.FileBrowserScreen
import com.example.ui.screens.LegalAndHelpDialog
import com.example.ui.screens.LegalSection
import com.example.ui.screens.PasswordVaultScreen
import com.example.ui.screens.StorageAnalyzerScreen
import com.example.ui.screens.TaskQueueScreen
import com.example.ui.screens.ToolsAndSettingsScreen
import com.example.ui.sheets.ArchivePasswordPromptDialog
import com.example.ui.sheets.ChecksumDialog
import com.example.ui.sheets.CompressBottomSheet
import com.example.ui.sheets.SmartExtractSheet
import com.example.ui.theme.ArchiverYvTheme
import com.example.ui.viewmodel.ArchiverViewModel
import com.example.ui.viewmodel.MainDestination
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File

class MainActivity : FragmentActivity() {

    private val incomingViewUri = MutableStateFlow<Uri?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == Intent.ACTION_VIEW) {
            incomingViewUri.value = intent.data
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (intent?.action == Intent.ACTION_VIEW) {
            incomingViewUri.value = intent.data
        }
        val container = (application as ArchiverApplication).container

        setContent {
            val viewModel: ArchiverViewModel = viewModel(factory = ArchiverViewModel.Factory(container))
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val pendingExternalUri by incomingViewUri.collectAsStateWithLifecycle()
            val snackbarHostState = remember { SnackbarHostState() }

            LaunchedEffect(pendingExternalUri) {
                val uri = pendingExternalUri
                if (uri != null) {
                    incomingViewUri.value = null
                    viewModel.handleIncomingUri(uri, contentResolver)
                }
            }

            val notificationPermLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission(),
                onResult = { }
            )

            val safTreeLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocumentTree(),
                onResult = { uri ->
                    if (uri != null) {
                        runCatching {
                            contentResolver.takePersistableUriPermission(
                                uri,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                            )
                        }
                        viewModel.addSafTreeUri(uri.toString())
                    }
                }
            )

            val allFilesLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartActivityForResult(),
                onResult = { viewModel.refreshPermissionState() }
            )

            LaunchedEffect(Unit) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val granted = ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                    if (!granted) {
                        notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }

            LaunchedEffect(state.statusMessage) {
                val msg = state.statusMessage
                if (!msg.isNullOrBlank()) {
                    snackbarHostState.showSnackbar(msg)
                    viewModel.clearStatusMessage()
                }
            }

            val activeQueueCount = remember(state.tasks) {
                state.tasks.count {
                    it.status == ArchiveTaskStatus.RUNNING ||
                        it.status == ArchiveTaskStatus.QUEUED ||
                        it.status == ArchiveTaskStatus.PAUSED
                }
            }

            val systemDark = isSystemInDarkTheme()
            val isDarkTheme = when (state.preferences.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
            }

            ArchiverYvTheme(
                accent = state.preferences.accent,
                amoledBlack = state.preferences.amoledBlack,
                darkTheme = isDarkTheme,
                dynamicColor = state.preferences.dynamicColor
            ) {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val useRail = maxWidth >= 600.dp

                    Scaffold(
                        modifier = Modifier.fillMaxSize(),
                        contentWindowInsets = WindowInsets.safeDrawing,
                        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                        bottomBar = {
                            if (!useRail) {
                                NavigationBar {
                                    MainDestination.entries.forEach { dest ->
                                        NavigationBarItem(
                                            selected = state.destination == dest,
                                            onClick = { viewModel.selectDestination(dest) },
                                            icon = { DestinationIcon(dest, activeQueueCount) },
                                            label = { Text(destinationLabel(dest)) },
                                            modifier = Modifier.testTag("nav_${dest.name.lowercase()}")
                                        )
                                    }
                                }
                            }
                        }
                    ) { innerPadding ->
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            if (useRail) {
                                NavigationRail(windowInsets = WindowInsets(0, 0, 0, 0)) {
                                    MainDestination.entries.forEach { dest ->
                                        NavigationRailItem(
                                            selected = state.destination == dest,
                                            onClick = { viewModel.selectDestination(dest) },
                                            icon = { DestinationIcon(dest, activeQueueCount) },
                                            label = { Text(destinationLabel(dest)) },
                                            modifier = Modifier.testTag("rail_${dest.name.lowercase()}")
                                        )
                                    }
                                }
                            }

                            when (state.destination) {
                                MainDestination.FILES -> FileBrowserScreen(
                                    state = state,
                                    isDarkTheme = isDarkTheme,
                                    onToggleDarkLight = { viewModel.toggleDarkLight(isDarkTheme) },
                                    onOpenHelp = { viewModel.openLegalSection(LegalSection.HELP) },
                                    onSelectTab = viewModel::selectTab,
                                    onAddTab = { viewModel.addNewTab() },
                                    onCloseTab = viewModel::closeTab,
                                    onNavigate = viewModel::navigateTo,
                                    onNavigateUp = viewModel::navigateUp,
                                    onRefresh = viewModel::refreshActiveDirectory,
                                    onToggleDualPane = viewModel::toggleDualPane,
                                    onSetActivePane = viewModel::setActivePane,
                                    onToggleSearch = viewModel::toggleSearchVisibility,
                                    onSearchQueryChange = viewModel::updateSearchQuery,
                                    onToggleSelect = viewModel::toggleSelectNode,
                                    onSelectAll = viewModel::selectAllInPrimary,
                                    onClearSelection = viewModel::clearSelection,
                                    onOpenNode = viewModel::onNodeNameClicked,
                                    onTransferToOppositePane = viewModel::transferToOppositePane,
                                    onCreateFolder = viewModel::createFolder,
                                    onRenameSelected = viewModel::renameSelected,
                                    onDeleteSelected = viewModel::deleteSelected,
                                    onCopyCut = viewModel::copyOrCutSelected,
                                    onPaste = { viewModel.pasteClipboard() },
                                    onOpenCompress = viewModel::openCompressSheet,
                                    onOpenSmartExtract = viewModel::prepareSmartExtract,
                                    onTestIntegrity = { file -> viewModel.testArchiveIntegrity(file) },
                                    onComputeChecksums = viewModel::computeChecksums,
                                    onInspectApk = viewModel::inspectApk,
                                    onBookmark = viewModel::addBookmark,
                                    onRemoveBookmark = viewModel::removeBookmark,
                                    onSortChange = viewModel::updateSort,
                                    onRequestAllFilesPermission = {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
                                            val intent = Intent(
                                                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                                "package:$packageName".toUri()
                                            )
                                            allFilesLauncher.launch(intent)
                                        }
                                    },
                                    onOpenSafTree = { safTreeLauncher.launch(null) },
                                    onRunScan = {
                                        viewModel.selectDestination(MainDestination.ANALYZER)
                                        viewModel.runStorageAnalysis()
                                    },
                                    onPostMessage = viewModel::postMessage
                                )

                                MainDestination.ANALYZER -> StorageAnalyzerScreen(
                                    state = state,
                                    onRunScan = viewModel::runStorageAnalysis,
                                    onDeleteDuplicate = viewModel::deleteDuplicateFile,
                                    onOpenArchive = { file ->
                                        viewModel.selectDestination(MainDestination.FILES)
                                        viewModel.openArchiveAsFolder(file)
                                    }
                                )

                                MainDestination.VAULT -> PasswordVaultScreen(
                                    state = state,
                                    onSavePassword = viewModel::saveVaultPassword,
                                    onRequestRevealWithBiometric = { entry ->
                                        authenticateAndReveal(entry) {
                                            viewModel.revealVaultPassword(entry)
                                        }
                                    },
                                    onHidePassword = viewModel::hideVaultPassword,
                                    onDeleteEntry = viewModel::deleteVaultEntry
                                )

                                MainDestination.QUEUE -> TaskQueueScreen(
                                    state = state,
                                    onTogglePause = viewModel::toggleTaskPause,
                                    onCancelTask = viewModel::cancelTask,
                                    onClearFinished = viewModel::clearFinishedTasks,
                                    onToggleParallel = viewModel::updateParallelQueue
                                )

                                MainDestination.TOOLS -> ToolsAndSettingsScreen(
                                    state = state,
                                    onBackupApp = viewModel::backupInstalledApp,
                                    onRefreshApps = viewModel::loadInstalledApps,
                                    onShareWorkspaceArchive = {
                                        val workspace = container.fileRepository.getWorkspaceRoot()
                                        val target = File(workspace, "Sample_Bundle.zip").takeIf { it.exists() }
                                            ?: workspace.listFiles()?.firstOrNull {
                                                it.isFile && ArchiveFormat.fromFileName(it.name) != null
                                            }
                                        if (target != null) {
                                            shareFileOffline(target)
                                        } else {
                                            viewModel.postMessage("Create or copy an archive into Workspace first to share offline")
                                        }
                                    },
                                    onOpenSafTree = { safTreeLauncher.launch(null) },
                                    onRemoveSafTree = viewModel::removeSafTreeUri,
                                    onUpdateThemeMode = viewModel::updateThemeMode,
                                    onUpdateAccent = viewModel::updateAccent,
                                    onUpdateAmoled = viewModel::updateAmoledBlack,
                                    onUpdateDynamic = viewModel::updateDynamicColor,
                                    onUpdateDensity = viewModel::updateDensity,
                                    onUpdateHidden = viewModel::updateShowHidden,
                                    onUpdateThreads = viewModel::updateThreadCount,
                                    onOpenLegalSection = viewModel::openLegalSection
                                )
                            }
                        }
                    }
                }

                // Bottom Sheets & Modals
                if (state.showCompressSheet) {
                    CompressBottomSheet(
                        sources = state.compressSources,
                        defaultThreads = state.preferences.defaultThreads,
                        vaultEntries = state.vaultEntries,
                        revealedVaultSecrets = state.revealedVaultSecrets,
                        onRevealVaultEntry = { entry ->
                            authenticateAndReveal(entry) { viewModel.revealVaultPassword(entry) }
                        },
                        onDismiss = viewModel::dismissCompressSheet,
                        onConfirmCompress = viewModel::startCompression
                    )
                }

                state.smartExtractAnalysis?.let { analysis ->
                    SmartExtractSheet(
                        analysis = analysis,
                        currentDir = state.activeTab?.currentPath ?: container.fileRepository.getWorkspaceRoot().absolutePath,
                        vaultEntries = state.vaultEntries,
                        revealedVaultSecrets = state.revealedVaultSecrets,
                        onRevealVaultEntry = { entry ->
                            authenticateAndReveal(entry) { viewModel.revealVaultPassword(entry) }
                        },
                        onDismiss = viewModel::dismissSmartExtract,
                        onTestIntegrity = viewModel::testArchiveIntegrity,
                        onExtract = viewModel::startExtraction
                    )
                }

                state.checksumReport?.let { report ->
                    ChecksumDialog(
                        report = report,
                        onDismiss = viewModel::dismissChecksumReport
                    )
                }

                state.previewPayload?.let { payload ->
                    BuiltInPreviewDialog(
                        payload = payload,
                        onSaveText = viewModel::saveEditedPreviewText,
                        onDismiss = viewModel::dismissPreview
                    )
                }

                state.inspectedApk?.let { apkInfo ->
                    ApkInspectorDialog(
                        info = apkInfo,
                        onInstall = viewModel::installApkFile,
                        onDismiss = viewModel::dismissApkInspection
                    )
                }

                state.activeLegalSection?.let { section ->
                    LegalAndHelpDialog(
                        initialSection = section,
                        onDismiss = viewModel::dismissLegalSection
                    )
                }

                state.pendingArchivePasswordPath?.let { archivePath ->
                    ArchivePasswordPromptDialog(
                        archiveName = File(archivePath).name,
                        vaultEntries = state.vaultEntries,
                        revealedVaultSecrets = state.revealedVaultSecrets,
                        onRevealVaultEntry = { entry ->
                            authenticateAndReveal(entry) { viewModel.revealVaultPassword(entry) }
                        },
                        onDismiss = viewModel::dismissArchivePasswordPrompt,
                        onConfirmPassword = viewModel::submitArchivePassword
                    )
                }
            }
        }
    }

    private fun authenticateAndReveal(
        entry: VaultPasswordEntry,
        onAuthorized: () -> Unit
    ) {
        val manager = BiometricManager.from(this)
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        if (manager.canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
            onAuthorized()
            return
        }
        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onAuthorized()
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock Vault Entry")
            .setSubtitle("Authenticate to reveal '${entry.label}'")
            .setAllowedAuthenticators(authenticators)
            .build()
        prompt.authenticate(info)
    }

    private fun shareFileOffline(file: File) {
        val uri = FileProvider.getUriForFile(this, "${BuildConfig.APPLICATION_ID}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(intent, "Share Offline via Nearby / Bluetooth / Local"))
    }
}

@androidx.compose.runtime.Composable
private fun DestinationIcon(dest: MainDestination, activeQueueCount: Int) {
    val icon = when (dest) {
        MainDestination.FILES -> Icons.Rounded.Folder
        MainDestination.ANALYZER -> Icons.Rounded.PieChart
        MainDestination.VAULT -> Icons.Rounded.Key
        MainDestination.QUEUE -> Icons.Rounded.Queue
        MainDestination.TOOLS -> Icons.Rounded.Build
    }
    if (dest == MainDestination.QUEUE && activeQueueCount > 0) {
        BadgedBox(badge = { Badge { Text("$activeQueueCount") } }) {
            Icon(icon, contentDescription = destinationLabel(dest))
        }
    } else {
        Icon(icon, contentDescription = destinationLabel(dest))
    }
}

private fun destinationLabel(dest: MainDestination): String = when (dest) {
    MainDestination.FILES -> "Files"
    MainDestination.ANALYZER -> "Analyzer"
    MainDestination.VAULT -> "Vault"
    MainDestination.QUEUE -> "Queue"
    MainDestination.TOOLS -> "Tools"
}
