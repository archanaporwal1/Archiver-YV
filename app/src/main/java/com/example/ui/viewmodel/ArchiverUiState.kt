package com.example.ui.viewmodel

import com.example.data.storage.AppPreferences
import com.example.domain.model.ApkInspectionResult
import com.example.domain.model.ArchiveEntryNode
import com.example.domain.model.ArchiveTask
import com.example.domain.model.BrowserTab
import com.example.domain.model.ChecksumReport
import com.example.domain.model.ClipboardState
import com.example.domain.model.FileNode
import com.example.domain.model.InstalledAppInfo
import com.example.domain.model.PreviewPayload
import com.example.domain.model.SmartExtractAnalysis
import com.example.domain.model.StorageAnalysisResult
import com.example.domain.model.VaultPasswordEntry
import com.example.ui.screens.LegalSection

enum class MainDestination {
    FILES,
    ANALYZER,
    VAULT,
    QUEUE,
    TOOLS
}

data class ArchiverUiState(
    val destination: MainDestination = MainDestination.FILES,
    val preferences: AppPreferences = AppPreferences(),
    val hasAllFilesAccess: Boolean = false,
    val nativeEngineBanner: String = "",
    val tabs: List<BrowserTab> = emptyList(),
    val activeTabIndex: Int = 0,
    val primaryEntries: List<FileNode> = emptyList(),
    val dualPaneEnabled: Boolean = false,
    val activePaneIndex: Int = 0,
    val secondaryPath: String = "",
    val secondaryEntries: List<FileNode> = emptyList(),
    val selectedPaths: Set<String> = emptySet(),
    val clipboard: ClipboardState = ClipboardState(),
    val searchQuery: String = "",
    val isSearchVisible: Boolean = false,
    val bookmarks: List<Pair<String, String>> = emptyList(),
    val quickLocations: List<Pair<String, String>> = emptyList(),
    val isLoadingDirectory: Boolean = false,
    val statusMessage: String? = null,

    // Sheets & Modals
    val showCompressSheet: Boolean = false,
    val compressSources: List<String> = emptyList(),
    val smartExtractAnalysis: SmartExtractAnalysis? = null,
    val pendingArchivePasswordPath: String? = null,
    val activeArchiveEntriesCache: List<ArchiveEntryNode> = emptyList(),
    val checksumReport: ChecksumReport? = null,
    val previewPayload: PreviewPayload? = null,
    val inspectedApk: ApkInspectionResult? = null,
    val activeLegalSection: LegalSection? = null,

    // Analyzer & Apps
    val storageAnalysis: StorageAnalysisResult? = null,
    val isAnalyzingStorage: Boolean = false,
    val installedApps: List<InstalledAppInfo> = emptyList(),
    val isLoadingApps: Boolean = false,

    // Vault & Queue
    val vaultEntries: List<VaultPasswordEntry> = emptyList(),
    val revealedVaultSecrets: Map<String, String> = emptyMap(),
    val tasks: List<ArchiveTask> = emptyList(),
    val safTreeUris: List<String> = emptyList()
) {
    val activeTab: BrowserTab?
        get() = tabs.getOrNull(activeTabIndex)
}
