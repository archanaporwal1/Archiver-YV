package com.example.ui.viewmodel

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.ArchiverContainer
import com.example.domain.model.AppThemeAccent
import com.example.domain.model.ArchiveFormat
import com.example.domain.model.BrowserTab
import com.example.domain.model.ClipboardState
import com.example.domain.model.CompressionRequest
import com.example.domain.model.DensityMode
import com.example.domain.model.ExtractionRequest
import com.example.domain.model.FileNode
import com.example.domain.model.InstalledAppInfo
import com.example.domain.model.PreviewPayload
import com.example.domain.model.SortField
import com.example.domain.model.ThemeMode
import com.example.domain.model.VaultPasswordEntry
import com.example.nativebridge.NativeArchiveBridge
import com.example.ui.screens.LegalSection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class ArchiverViewModel(private val container: ArchiverContainer) : ViewModel() {

    private val _uiState = MutableStateFlow(
        ArchiverUiState(
            nativeEngineBanner = NativeArchiveBridge.getEngineBanner()
        )
    )
    val uiState: StateFlow<ArchiverUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            container.fileRepository.ensureWorkspaceSeeded()
            val workspace = container.fileRepository.getWorkspaceRoot().absolutePath
            val primaryRoot = container.fileRepository.getPrimaryRootPath()
            val quick = container.fileRepository.getQuickLocations()
            val initialTabs = listOf(
                BrowserTab(title = "Workspace", currentPath = workspace),
                BrowserTab(title = "Storage", currentPath = primaryRoot)
            )
            _uiState.update {
                it.copy(
                    hasAllFilesAccess = container.fileRepository.hasAllFilesPermission(),
                    tabs = initialTabs,
                    activeTabIndex = 0,
                    secondaryPath = workspace,
                    quickLocations = quick,
                    bookmarks = listOf("Workspace" to workspace)
                )
            }
            refreshActiveDirectory()
            refreshSecondaryDirectory()
        }

        viewModelScope.launch {
            container.preferencesRepository.preferences.collectLatest { prefs ->
                container.queueManager.setExecutionMode(prefs.parallelQueue)
                _uiState.update { it.copy(preferences = prefs) }
                refreshActiveDirectory()
                if (_uiState.value.dualPaneEnabled) refreshSecondaryDirectory()
            }
        }

        viewModelScope.launch {
            container.passwordVaultRepository.entries.collectLatest { entries ->
                _uiState.update { it.copy(vaultEntries = entries) }
            }
        }

        viewModelScope.launch {
            container.queueManager.tasks.collectLatest { tasks ->
                _uiState.update { it.copy(tasks = tasks) }
            }
        }
    }

    fun refreshPermissionState() {
        val granted = container.fileRepository.hasAllFilesPermission()
        val quick = container.fileRepository.getQuickLocations()
        _uiState.update { it.copy(hasAllFilesAccess = granted, quickLocations = quick) }
        refreshActiveDirectory()
    }

    fun selectDestination(dest: MainDestination) {
        _uiState.update { it.copy(destination = dest) }
        if (dest == MainDestination.ANALYZER && _uiState.value.storageAnalysis == null) {
            runStorageAnalysis()
        }
        if (dest == MainDestination.TOOLS && _uiState.value.installedApps.isEmpty()) {
            loadInstalledApps()
        }
    }

    fun selectTab(index: Int) {
        if (index in _uiState.value.tabs.indices) {
            _uiState.update { it.copy(activeTabIndex = index, selectedPaths = emptySet()) }
            refreshActiveDirectory()
        }
    }

    fun addNewTab(path: String? = null) {
        val targetPath = path ?: _uiState.value.activeTab?.currentPath ?: container.fileRepository.getWorkspaceRoot().absolutePath
        val title = File(targetPath).name.ifBlank { "Root" }
        val updated = _uiState.value.tabs + BrowserTab(title = title, currentPath = targetPath)
        _uiState.update { it.copy(tabs = updated, activeTabIndex = updated.lastIndex, selectedPaths = emptySet()) }
        refreshActiveDirectory()
    }

    fun closeTab(index: Int) {
        val current = _uiState.value.tabs
        if (current.size <= 1) return
        val updated = current.toMutableList().apply { removeAt(index) }
        val newIndex = _uiState.value.activeTabIndex.coerceAtMost(updated.lastIndex)
        _uiState.update { it.copy(tabs = updated, activeTabIndex = newIndex, selectedPaths = emptySet()) }
        refreshActiveDirectory()
    }

    fun toggleDualPane() {
        val next = !_uiState.value.dualPaneEnabled
        _uiState.update { it.copy(dualPaneEnabled = next, activePaneIndex = 0) }
        if (next) refreshSecondaryDirectory()
    }

    fun setActivePane(paneIndex: Int) {
        _uiState.update { it.copy(activePaneIndex = paneIndex) }
    }

    fun navigateTo(path: String, paneIndex: Int = _uiState.value.activePaneIndex) {
        if (paneIndex == 1 && _uiState.value.dualPaneEnabled) {
            _uiState.update { it.copy(secondaryPath = path, selectedPaths = emptySet()) }
            refreshSecondaryDirectory()
            return
        }
        val idx = _uiState.value.activeTabIndex
        val updatedTabs = _uiState.value.tabs.mapIndexed { i, tab ->
            if (i == idx) tab.copy(
                title = File(path).name.ifBlank { "Root" },
                currentPath = path,
                activeArchivePath = null,
                internalArchiveDir = "",
                activeArchivePassword = null
            ) else tab
        }
        _uiState.update { it.copy(tabs = updatedTabs, selectedPaths = emptySet()) }
        refreshActiveDirectory()
    }

    fun navigateUp(): Boolean {
        val tab = _uiState.value.activeTab ?: return false
        if (tab.activeArchivePath != null) {
            if (tab.internalArchiveDir.isEmpty()) {
                val updated = _uiState.value.tabs.mapIndexed { i, t ->
                    if (i == _uiState.value.activeTabIndex) {
                        t.copy(activeArchivePath = null, internalArchiveDir = "", activeArchivePassword = null)
                    } else t
                }
                _uiState.update { it.copy(tabs = updated, selectedPaths = emptySet()) }
                refreshActiveDirectory()
                return true
            } else {
                val parentInternal = tab.internalArchiveDir.trimEnd('/').substringBeforeLast('/', "")
                val updated = _uiState.value.tabs.mapIndexed { i, t ->
                    if (i == _uiState.value.activeTabIndex) t.copy(internalArchiveDir = parentInternal) else t
                }
                _uiState.update { it.copy(tabs = updated, selectedPaths = emptySet()) }
                refreshActiveDirectory()
                return true
            }
        }
        val parent = File(tab.currentPath).parentFile
        return if (parent != null && parent.canRead()) {
            navigateTo(parent.absolutePath, 0)
            true
        } else {
            false
        }
    }

    fun toggleSearchVisibility() {
        val next = !_uiState.value.isSearchVisible
        _uiState.update { it.copy(isSearchVisible = next, searchQuery = if (!next) "" else it.searchQuery) }
        if (!next) refreshActiveDirectory()
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        refreshActiveDirectory()
    }

    fun toggleSelectNode(node: FileNode) {
        val key = node.path
        _uiState.update { state ->
            val next = if (state.selectedPaths.contains(key)) {
                state.selectedPaths - key
            } else {
                state.selectedPaths + key
            }
            state.copy(selectedPaths = next)
        }
    }

    fun selectAllInPrimary() {
        val all = _uiState.value.primaryEntries.map { it.path }.toSet()
        _uiState.update { it.copy(selectedPaths = all) }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selectedPaths = emptySet()) }
    }

    fun onNodeNameClicked(node: FileNode, paneIndex: Int = 0) {
        if (node.isVirtualEntry && node.archiveContainerPath != null) {
            val archiveFile = File(node.archiveContainerPath)
            val entryPath = node.archiveEntryPath ?: return
            if (node.isDirectory) {
                val updated = _uiState.value.tabs.mapIndexed { i, t ->
                    if (i == _uiState.value.activeTabIndex) t.copy(internalArchiveDir = entryPath.trimEnd('/')) else t
                }
                _uiState.update { it.copy(tabs = updated, selectedPaths = emptySet()) }
                refreshActiveDirectory()
            } else {
                openArchiveEntryPreview(archiveFile, entryPath)
            }
            return
        }

        if (node.isDirectory) {
            navigateTo(node.path, paneIndex)
        } else if (node.isArchive) {
            openArchiveAsFolder(File(node.path))
        } else {
            openLocalFilePreview(File(node.path))
        }
    }

    fun openArchiveAsFolder(archiveFile: File, password: String? = null) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingDirectory = true) }
            try {
                val entries = container.archiveEngine.listEntries(archiveFile, password)
                val updated = _uiState.value.tabs.mapIndexed { i, t ->
                    if (i == _uiState.value.activeTabIndex) {
                        t.copy(
                            activeArchivePath = archiveFile.absolutePath,
                            internalArchiveDir = "",
                            activeArchivePassword = password
                        )
                    } else t
                }
                val needsPrompt = password.isNullOrEmpty() && entries.any { it.isEncrypted }
                _uiState.update {
                    it.copy(
                        tabs = updated,
                        activeArchiveEntriesCache = entries,
                        isLoadingDirectory = false,
                        selectedPaths = emptySet(),
                        pendingArchivePasswordPath = if (needsPrompt) archiveFile.absolutePath else null
                    )
                }
                refreshArchiveVirtualFolder()
            } catch (t: Throwable) {
                val msg = (t.message ?: "") + " " + t.javaClass.simpleName
                val isPasswordIssue = msg.contains("password", ignoreCase = true) || msg.contains("encrypt", ignoreCase = true)
                _uiState.update {
                    it.copy(
                        isLoadingDirectory = false,
                        pendingArchivePasswordPath = if (isPasswordIssue) archiveFile.absolutePath else it.pendingArchivePasswordPath,
                        statusMessage = if (isPasswordIssue && password != null) {
                            "Incorrect archive password"
                        } else if (!isPasswordIssue) {
                            t.message ?: "Unable to open archive"
                        } else null
                    )
                }
            }
        }
    }

    fun submitArchivePassword(password: String) {
        val path = _uiState.value.pendingArchivePasswordPath ?: return
        _uiState.update { it.copy(pendingArchivePasswordPath = null) }
        openArchiveAsFolder(File(path), password)
    }

    fun dismissArchivePasswordPrompt() {
        _uiState.update { it.copy(pendingArchivePasswordPath = null) }
    }

    fun refreshActiveDirectory() {
        val tab = _uiState.value.activeTab ?: return
        if (tab.activeArchivePath != null) {
            refreshArchiveVirtualFolder()
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingDirectory = true) }
            val prefs = _uiState.value.preferences
            val nodes = container.fileRepository.listDirectory(
                path = tab.currentPath,
                showHidden = prefs.showHiddenFiles,
                sortField = prefs.sortField,
                ascending = prefs.sortAscending,
                searchQuery = _uiState.value.searchQuery
            )
            _uiState.update { it.copy(primaryEntries = nodes, isLoadingDirectory = false) }
        }
    }

    fun refreshSecondaryDirectory() {
        val path = _uiState.value.secondaryPath
        if (path.isBlank()) return
        viewModelScope.launch {
            val prefs = _uiState.value.preferences
            val nodes = container.fileRepository.listDirectory(
                path = path,
                showHidden = prefs.showHiddenFiles,
                sortField = prefs.sortField,
                ascending = prefs.sortAscending
            )
            _uiState.update { it.copy(secondaryEntries = nodes) }
        }
    }

    private fun refreshArchiveVirtualFolder() {
        val tab = _uiState.value.activeTab ?: return
        val archivePath = tab.activeArchivePath ?: return
        val prefix = tab.internalArchiveDir.trim('/').let { if (it.isEmpty()) "" else "$it/" }
        val entries = _uiState.value.activeArchiveEntriesCache

        val foldersSeen = mutableSetOf<String>()
        val result = mutableListOf<FileNode>()

        for (entry in entries) {
            val clean = entry.fullPath.trimStart('/')
            if (prefix.isNotEmpty() && !clean.startsWith(prefix)) continue
            val remainder = clean.removePrefix(prefix).trim('/')
            if (remainder.isEmpty()) continue

            if (remainder.contains('/')) {
                val folderName = remainder.substringBefore('/')
                if (foldersSeen.add(folderName)) {
                    result += FileNode(
                        name = folderName,
                        path = "archive://$archivePath/$prefix$folderName",
                        isDirectory = true,
                        sizeBytes = 0L,
                        lastModified = entry.lastModified,
                        isVirtualEntry = true,
                        archiveContainerPath = archivePath,
                        archiveEntryPath = "$prefix$folderName"
                    )
                }
            } else if (entry.isDirectory) {
                if (foldersSeen.add(remainder)) {
                    result += FileNode(
                        name = remainder,
                        path = "archive://$archivePath/$prefix$remainder",
                        isDirectory = true,
                        sizeBytes = 0L,
                        lastModified = entry.lastModified,
                        isVirtualEntry = true,
                        archiveContainerPath = archivePath,
                        archiveEntryPath = "$prefix$remainder"
                    )
                }
            } else {
                result += FileNode(
                    name = remainder,
                    path = "archive://$archivePath/$clean",
                    isDirectory = false,
                    sizeBytes = entry.size,
                    lastModified = entry.lastModified,
                    isVirtualEntry = true,
                    archiveContainerPath = archivePath,
                    archiveEntryPath = clean
                )
            }
        }
        val prefs = _uiState.value.preferences
        val sorted = container.fileRepository.sortNodes(result, prefs.sortField, prefs.sortAscending)
        _uiState.update { it.copy(primaryEntries = sorted, isLoadingDirectory = false) }
    }

    fun createFolder(name: String) {
        val tab = _uiState.value.activeTab ?: return
        if (tab.activeArchivePath != null) {
            postMessage("Exit archive view to create local folders")
            return
        }
        viewModelScope.launch {
            val ok = container.fileRepository.createFolder(tab.currentPath, name)
            postMessage(if (ok) "Created folder $name" else "Could not create folder $name")
            refreshActiveDirectory()
        }
    }

    fun renameSelected(newName: String) {
        val selected = _uiState.value.selectedPaths.firstOrNull() ?: return
        val tab = _uiState.value.activeTab ?: return
        viewModelScope.launch {
            if (tab.activeArchivePath != null && selected.startsWith("archive://")) {
                val node = _uiState.value.primaryEntries.firstOrNull { it.path == selected } ?: return@launch
                val oldEntry = node.archiveEntryPath ?: return@launch
                val parent = oldEntry.substringBeforeLast('/', "")
                val target = if (parent.isEmpty()) newName else "$parent/$newName"
                runCatching {
                    container.archiveEngine.renameArchiveEntryInPlace(
                        File(tab.activeArchivePath),
                        oldEntry,
                        target,
                        tab.activeArchivePassword
                    )
                    openArchiveAsFolder(File(tab.activeArchivePath), tab.activeArchivePassword)
                    postMessage("Renamed inside archive")
                }.onFailure { postMessage(it.message ?: "Rename failed") }
            } else {
                val ok = container.fileRepository.renameFile(selected, newName)
                postMessage(if (ok) "Renamed to $newName" else "Rename failed")
                clearSelection()
                refreshActiveDirectory()
            }
        }
    }

    fun deleteSelected() {
        val selected = _uiState.value.selectedPaths.toList()
        if (selected.isEmpty()) return
        val tab = _uiState.value.activeTab ?: return
        viewModelScope.launch {
            if (tab.activeArchivePath != null) {
                val archiveFile = File(tab.activeArchivePath)
                var count = 0
                selected.forEach { path ->
                    val node = _uiState.value.primaryEntries.firstOrNull { it.path == path }
                    val entryPath = node?.archiveEntryPath
                    if (entryPath != null) {
                        runCatching {
                            container.archiveEngine.deleteArchiveEntryInPlace(
                                archiveFile,
                                entryPath,
                                tab.activeArchivePassword
                            )
                            count++
                        }.onFailure { postMessage(it.message ?: "In-place delete unsupported") }
                    }
                }
                clearSelection()
                if (count > 0) {
                    openArchiveAsFolder(archiveFile, tab.activeArchivePassword)
                    postMessage("Removed $count archive entries in-place")
                }
            } else {
                val count = container.fileRepository.deletePaths(selected)
                clearSelection()
                postMessage("Deleted $count item(s)")
                refreshActiveDirectory()
            }
        }
    }

    fun copyOrCutSelected(isCut: Boolean) {
        val selected = _uiState.value.selectedPaths.filterNot { it.startsWith("archive://") }
        if (selected.isEmpty()) {
            postMessage("Select local files or folders first")
            return
        }
        _uiState.update {
            it.copy(
                clipboard = ClipboardState(paths = selected, isCut = isCut),
                selectedPaths = emptySet(),
                statusMessage = "${selected.size} item(s) ready to ${if (isCut) "move" else "copy"}"
            )
        }
    }

    fun pasteClipboard(targetDir: String? = null) {
        val clip = _uiState.value.clipboard
        if (clip.paths.isEmpty()) return
        val tab = _uiState.value.activeTab ?: return
        val dest = targetDir ?: tab.currentPath
        viewModelScope.launch {
            if (tab.activeArchivePath != null && !clip.isCut) {
                val archiveFile = File(tab.activeArchivePath)
                runCatching {
                    clip.paths.forEach { src ->
                        container.archiveEngine.addFileToArchiveInPlace(
                            archiveFile,
                            File(src),
                            tab.activeArchivePassword
                        )
                    }
                    openArchiveAsFolder(archiveFile, tab.activeArchivePassword)
                    postMessage("Added ${clip.paths.size} item(s) directly to archive")
                }.onFailure { postMessage(it.message ?: "In-place add failed") }
            } else {
                val count = container.fileRepository.copyOrMovePaths(clip.paths, dest, clip.isCut)
                _uiState.update { it.copy(clipboard = ClipboardState()) }
                postMessage("${if (clip.isCut) "Moved" else "Copied"} $count item(s)")
                refreshActiveDirectory()
                if (_uiState.value.dualPaneEnabled) refreshSecondaryDirectory()
            }
        }
    }

    fun transferToOppositePane(node: FileNode) {
        if (!_uiState.value.dualPaneEnabled || node.isVirtualEntry) return
        val tab = _uiState.value.activeTab ?: return
        val dest = if (_uiState.value.activePaneIndex == 0) _uiState.value.secondaryPath else tab.currentPath
        viewModelScope.launch {
            container.fileRepository.copyOrMovePaths(listOf(node.path), dest, move = false)
            postMessage("Copied ${node.name} to opposite pane")
            refreshActiveDirectory()
            refreshSecondaryDirectory()
        }
    }

    fun openCompressSheet(explicitSources: List<String>? = null) {
        val sources = explicitSources ?: _uiState.value.selectedPaths.filterNot { it.startsWith("archive://") }
        if (sources.isEmpty()) {
            postMessage("Select at least one file or folder to compress")
            return
        }
        _uiState.update { it.copy(showCompressSheet = true, compressSources = sources) }
    }

    fun dismissCompressSheet() {
        _uiState.update { it.copy(showCompressSheet = false) }
    }

    fun startCompression(
        archiveFileName: String,
        format: ArchiveFormat,
        level: Int,
        password: String?,
        splitBytes: Long,
        threadCount: Int
    ) {
        val tab = _uiState.value.activeTab ?: return
        val sources = _uiState.value.compressSources
        if (sources.isEmpty()) return
        val cleanName = if (archiveFileName.endsWith(".${format.extension}", ignoreCase = true)) {
            archiveFileName
        } else {
            "$archiveFileName.${format.extension}"
        }
        val outPath = File(tab.currentPath, cleanName).absolutePath
        container.queueManager.enqueueCompress(
            CompressionRequest(
                sourcePaths = sources,
                outputFilePath = outPath,
                format = format,
                level = level,
                password = password?.takeIf { it.isNotEmpty() },
                splitSizeBytes = splitBytes,
                threadCount = threadCount
            )
        )
        _uiState.update {
            it.copy(
                showCompressSheet = false,
                selectedPaths = emptySet(),
                statusMessage = "Queued compression → $cleanName"
            )
        }
    }

    fun prepareSmartExtract(archiveFile: File) {
        viewModelScope.launch {
            val analysis = container.archiveEngine.analyzeSmartExtract(archiveFile)
            _uiState.update { it.copy(smartExtractAnalysis = analysis) }
        }
    }

    fun dismissSmartExtract() {
        _uiState.update { it.copy(smartExtractAnalysis = null) }
    }

    fun startExtraction(
        archivePath: String,
        destinationDir: String,
        password: String?,
        smartSubfolder: Boolean
    ) {
        container.queueManager.enqueueExtract(
            ExtractionRequest(
                archivePath = archivePath,
                destinationDir = destinationDir,
                password = password?.takeIf { it.isNotEmpty() },
                smartSubfolder = smartSubfolder
            )
        )
        _uiState.update {
            it.copy(
                smartExtractAnalysis = null,
                statusMessage = "Queued extraction for ${File(archivePath).name}"
            )
        }
    }

    fun testArchiveIntegrity(archiveFile: File, password: String? = null) {
        container.queueManager.enqueueIntegrityTest(archiveFile, password)
        postMessage("Testing ${archiveFile.name} in background...")
    }

    fun computeChecksums(file: File) {
        viewModelScope.launch {
            postMessage("Computing CRC32, MD5, SHA-1/256/512...")
            runCatching { container.checksumEngine.computeAll(file) }
                .onSuccess { report -> _uiState.update { it.copy(checksumReport = report, statusMessage = null) } }
                .onFailure { postMessage(it.message ?: "Checksum failed") }
        }
    }

    fun dismissChecksumReport() {
        _uiState.update { it.copy(checksumReport = null) }
    }

    fun openLocalFilePreview(file: File) {
        viewModelScope.launch {
            runCatching { container.fileRepository.loadPreview(file) }
                .onSuccess { payload -> _uiState.update { it.copy(previewPayload = payload) } }
                .onFailure { postMessage("Cannot preview ${file.name}") }
        }
    }

    private fun openArchiveEntryPreview(archiveFile: File, entryPath: String) {
        val password = _uiState.value.activeTab?.activeArchivePassword
        viewModelScope.launch {
            runCatching {
                val bytes = container.archiveEngine.extractEntryBytes(archiveFile, entryPath, password)
                val name = entryPath.substringAfterLast('/')
                val ext = name.substringAfterLast('.', "").lowercase()
                val isImage = ext in setOf("png", "jpg", "jpeg", "webp", "gif", "bmp")
                val isTextExt = ext in setOf("txt", "log", "json", "xml", "kt", "kts", "java", "py", "yaml", "yml", "md", "cpp", "h", "c", "sh", "properties")
                val looksBinary = !isTextExt && bytes.take(512).any { it.toInt() == 0 }
                PreviewPayload(
                    title = "$name (inside ${archiveFile.name})",
                    sourcePath = "",
                    extension = ext,
                    byteSize = bytes.size.toLong(),
                    textContent = if (!isImage && !looksBinary) String(bytes, Charsets.UTF_8) else null,
                    rawBytes = bytes,
                    isBinary = looksBinary,
                    isImage = isImage
                )
            }.onSuccess { payload ->
                _uiState.update { it.copy(previewPayload = payload) }
            }.onFailure { err ->
                val msg = (err.message ?: "") + " " + err.javaClass.simpleName
                if (msg.contains("password", ignoreCase = true) || msg.contains("encrypt", ignoreCase = true)) {
                    _uiState.update {
                        it.copy(
                            pendingArchivePasswordPath = archiveFile.absolutePath,
                            statusMessage = "Enter archive password to decrypt entry"
                        )
                    }
                } else {
                    postMessage(err.message ?: "Unable to read entry")
                }
            }
        }
    }

    fun saveEditedPreviewText(sourcePath: String, updatedText: String) {
        if (sourcePath.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { File(sourcePath).writeText(updatedText) }
                .onSuccess {
                    withContext(Dispatchers.Main) {
                        postMessage("Saved changes to ${File(sourcePath).name}")
                        refreshActiveDirectory()
                    }
                }
                .onFailure {
                    withContext(Dispatchers.Main) { postMessage("Save failed: ${it.message}") }
                }
        }
    }

    fun dismissPreview() {
        _uiState.update { it.copy(previewPayload = null) }
    }

    fun inspectApk(file: File) {
        viewModelScope.launch {
            runCatching { container.apkManager.inspectPackageFile(file) }
                .onSuccess { result -> _uiState.update { it.copy(inspectedApk = result) } }
                .onFailure { postMessage("APK inspection failed: ${it.message}") }
        }
    }

    fun dismissApkInspection() {
        _uiState.update { it.copy(inspectedApk = null) }
    }

    fun installApkFile(file: File) {
        viewModelScope.launch {
            runCatching { container.apkManager.installPackageSession(file) }
                .onSuccess { postMessage("Installer session started for ${file.name}") }
                .onFailure { postMessage("Install failed: ${it.message}") }
        }
    }

    fun loadInstalledApps() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingApps = true) }
            val apps = container.apkManager.listInstalledUserApps()
            _uiState.update { it.copy(installedApps = apps, isLoadingApps = false) }
        }
    }

    fun backupInstalledApp(app: InstalledAppInfo) {
        viewModelScope.launch {
            val destDir = File(container.fileRepository.getWorkspaceRoot(), "App_Backups")
            runCatching { container.apkManager.backupApp(app, destDir) }
                .onSuccess { file ->
                    postMessage("Backed up ${app.appName} → ${file.name}")
                    refreshActiveDirectory()
                }
                .onFailure { postMessage("Backup failed: ${it.message}") }
        }
    }

    fun runStorageAnalysis() {
        val root = _uiState.value.activeTab?.currentPath ?: container.fileRepository.getWorkspaceRoot().absolutePath
        viewModelScope.launch {
            _uiState.update { it.copy(isAnalyzingStorage = true) }
            val result = container.storageAnalyzer.analyze(root)
            _uiState.update { it.copy(storageAnalysis = result, isAnalyzingStorage = false) }
        }
    }

    fun deleteDuplicateFile(path: String) {
        viewModelScope.launch {
            container.fileRepository.deletePaths(listOf(path))
            postMessage("Removed duplicate file")
            runStorageAnalysis()
            refreshActiveDirectory()
        }
    }

    fun addBookmark(path: String) {
        val label = File(path).name.ifBlank { "Root" }
        _uiState.update { state ->
            if (state.bookmarks.any { it.second == path }) state
            else state.copy(bookmarks = state.bookmarks + (label to path), statusMessage = "Bookmarked $label")
        }
    }

    fun removeBookmark(path: String) {
        _uiState.update { state ->
            state.copy(
                bookmarks = state.bookmarks.filterNot { it.second == path },
                statusMessage = "Removed bookmark"
            )
        }
    }

    fun addSafTreeUri(uriString: String) {
        _uiState.update { state ->
            if (state.safTreeUris.contains(uriString)) state
            else state.copy(safTreeUris = state.safTreeUris + uriString, statusMessage = "Linked SAF tree")
        }
    }

    fun removeSafTreeUri(uriString: String) {
        _uiState.update { state ->
            state.copy(safTreeUris = state.safTreeUris - uriString, statusMessage = "Unlinked SAF root")
        }
    }

    fun handleIncomingUri(uri: Uri, contentResolver: ContentResolver) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val targetFile: File = if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                    File(uri.path!!)
                } else {
                    var displayName = "imported_file"
                    contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (idx >= 0) {
                                cursor.getString(idx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                            }
                        }
                    }
                    val safeName = File(displayName).name.ifBlank { "imported_file" }
                    val importDir = File(container.fileRepository.getWorkspaceRoot(), "Imported").apply { mkdirs() }
                    val out = File(importDir, safeName)
                    contentResolver.openInputStream(uri)?.use { input ->
                        out.outputStream().use { output -> input.copyTo(output) }
                    } ?: error("Cannot read incoming file URI")
                    out
                }

                withContext(Dispatchers.Main) {
                    _uiState.update { it.copy(destination = MainDestination.FILES) }
                    targetFile.parent?.let { navigateTo(it, 0) }
                    val ext = targetFile.extension.lowercase()
                    when {
                        ext in setOf("apk", "apks", "xapk", "apkm") -> inspectApk(targetFile)
                        ArchiveFormat.fromFileName(targetFile.name) != null -> openArchiveAsFolder(targetFile)
                        else -> openLocalFilePreview(targetFile)
                    }
                }
            }.onFailure { err ->
                withContext(Dispatchers.Main) {
                    postMessage("Unable to open external file: ${err.message}")
                }
            }
        }
    }

    fun saveVaultPassword(label: String, password: String) {
        if (password.isBlank()) return
        viewModelScope.launch {
            container.passwordVaultRepository.savePassword(label, password)
            postMessage("Encrypted & saved '$label' in Keystore Vault")
        }
    }

    fun revealVaultPassword(entry: VaultPasswordEntry) {
        viewModelScope.launch {
            runCatching { container.passwordVaultRepository.decryptPassword(entry) }
                .onSuccess { plain ->
                    _uiState.update {
                        it.copy(revealedVaultSecrets = it.revealedVaultSecrets + (entry.id to plain))
                    }
                }
                .onFailure { postMessage("Keystore decryption failed") }
        }
    }

    fun hideVaultPassword(entryId: String) {
        _uiState.update { it.copy(revealedVaultSecrets = it.revealedVaultSecrets - entryId) }
    }

    fun deleteVaultEntry(id: String) {
        viewModelScope.launch {
            container.passwordVaultRepository.deleteEntry(id)
            _uiState.update { it.copy(revealedVaultSecrets = it.revealedVaultSecrets - id) }
        }
    }

    fun toggleTaskPause(taskId: String) = container.queueManager.togglePause(taskId)
    fun cancelTask(taskId: String) = container.queueManager.cancelTask(taskId)
    fun clearFinishedTasks() = container.queueManager.clearFinished()

    fun updateThemeMode(mode: ThemeMode) = viewModelScope.launch { container.preferencesRepository.updateThemeMode(mode) }
    fun toggleDarkLight(currentlyDark: Boolean) {
        val next = if (currentlyDark) ThemeMode.LIGHT else ThemeMode.DARK
        updateThemeMode(next)
    }

    fun openLegalSection(section: LegalSection) {
        _uiState.update { it.copy(activeLegalSection = section) }
    }

    fun dismissLegalSection() {
        _uiState.update { it.copy(activeLegalSection = null) }
    }

    fun updateAccent(accent: AppThemeAccent) = viewModelScope.launch { container.preferencesRepository.updateAccent(accent) }
    fun updateAmoledBlack(enabled: Boolean) = viewModelScope.launch { container.preferencesRepository.updateAmoledBlack(enabled) }
    fun updateDynamicColor(enabled: Boolean) = viewModelScope.launch { container.preferencesRepository.updateDynamicColor(enabled) }
    fun updateShowHidden(show: Boolean) = viewModelScope.launch { container.preferencesRepository.updateShowHidden(show) }
    fun updateDensity(mode: DensityMode) = viewModelScope.launch { container.preferencesRepository.updateDensity(mode) }
    fun updateSort(field: SortField, asc: Boolean) = viewModelScope.launch { container.preferencesRepository.updateSort(field, asc) }
    fun updateThreadCount(count: Int) = viewModelScope.launch { container.preferencesRepository.updateThreadCount(count) }
    fun updateParallelQueue(parallel: Boolean) = viewModelScope.launch { container.preferencesRepository.updateParallelQueue(parallel) }
    fun updateSmartExtract(enabled: Boolean) = viewModelScope.launch { container.preferencesRepository.updateSmartExtract(enabled) }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun postMessage(msg: String) {
        _uiState.update { it.copy(statusMessage = msg) }
    }

    class Factory(private val container: ArchiverContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ArchiverViewModel(container) as T
        }
    }
}
