package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Splitscreen
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.DensityMode
import com.example.domain.model.FileNode
import com.example.domain.model.SortField
import com.example.ui.components.formatBytes
import com.example.ui.components.formatTimestamp
import com.example.ui.components.iconForFileNode
import com.example.ui.theme.YvGold
import com.example.ui.viewmodel.ArchiverUiState
import java.io.File

@Composable
fun FileBrowserScreen(
    state: ArchiverUiState,
    isDarkTheme: Boolean,
    onToggleDarkLight: () -> Unit,
    onOpenHelp: () -> Unit,
    onSelectTab: (Int) -> Unit,
    onAddTab: () -> Unit,
    onCloseTab: (Int) -> Unit,
    onNavigate: (String, Int) -> Unit,
    onNavigateUp: () -> Boolean,
    onRefresh: () -> Unit,
    onToggleDualPane: () -> Unit,
    onSetActivePane: (Int) -> Unit,
    onToggleSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onToggleSelect: (FileNode) -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onOpenNode: (FileNode, Int) -> Unit,
    onTransferToOppositePane: (FileNode) -> Unit,
    onCreateFolder: (String) -> Unit,
    onRenameSelected: (String) -> Unit,
    onDeleteSelected: () -> Unit,
    onCopyCut: (Boolean) -> Unit,
    onPaste: () -> Unit,
    onOpenCompress: (List<String>?) -> Unit,
    onOpenSmartExtract: (File) -> Unit,
    onTestIntegrity: (File) -> Unit,
    onComputeChecksums: (File) -> Unit,
    onInspectApk: (File) -> Unit,
    onBookmark: (String) -> Unit,
    onRemoveBookmark: (String) -> Unit,
    onSortChange: (SortField, Boolean) -> Unit,
    onRequestAllFilesPermission: () -> Unit,
    onOpenSafTree: () -> Unit,
    onRunScan: () -> Unit,
    onPostMessage: (String) -> Unit
) {
    val clipboardManager = LocalClipboardManager.current
    var showOverflowMenu by remember { mutableStateOf(false) }
    var fabExpanded by remember { mutableStateOf(false) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }

    val activeTab = state.activeTab
    BackHandler(enabled = state.selectedPaths.isNotEmpty() || activeTab?.activeArchivePath != null) {
        if (state.selectedPaths.isNotEmpty()) {
            onClearSelection()
        } else {
            onNavigateUp()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Branding & Power Toolbar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    border = BorderStroke(1.dp, YvGold.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = "YV",
                        color = YvGold,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Archiver-YV",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Offline • Zero Internet • ${state.primaryEntries.size} items",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onToggleDarkLight,
                    modifier = Modifier.testTag("theme_toggle_button")
                ) {
                    Icon(
                        imageVector = if (isDarkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                        contentDescription = if (isDarkTheme) "Switch to Light Mode" else "Switch to Dark Mode"
                    )
                }

                IconButton(
                    onClick = onToggleSearch,
                    modifier = Modifier.testTag("search_toggle_button")
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = "Search files")
                }

                IconButton(
                    onClick = onToggleDualPane,
                    modifier = Modifier.testTag("dual_pane_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Splitscreen,
                        contentDescription = "Toggle Dual Pane",
                        tint = if (state.dualPaneEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }

                Box {
                    IconButton(
                        onClick = { showOverflowMenu = true },
                        modifier = Modifier.testTag("sort_menu_button")
                    ) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "Sort, refresh, and help")
                    }
                    DropdownMenu(expanded = showOverflowMenu, onDismissRequest = { showOverflowMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("Refresh Directory") },
                            leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                            onClick = {
                                showOverflowMenu = false
                                onRefresh()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Help, Privacy & Terms") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.HelpOutline, contentDescription = null) },
                            onClick = {
                                showOverflowMenu = false
                                onOpenHelp()
                            },
                            modifier = Modifier.testTag("help_button")
                        )
                        HorizontalDivider()
                        SortField.entries.forEach { field ->
                            val isCurrent = state.preferences.sortField == field
                            DropdownMenuItem(
                                text = {
                                    val arrow = if (isCurrent) {
                                        if (state.preferences.sortAscending) " ↑" else " ↓"
                                    } else ""
                                    Text("Sort: ${field.label}$arrow")
                                },
                                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = null) },
                                onClick = {
                                    val asc = if (isCurrent) !state.preferences.sortAscending else true
                                    onSortChange(field, asc)
                                    showOverflowMenu = false
                                }
                            )
                        }
                    }
                }
            }

            // Search Bar (Regex + Wildcards)
            AnimatedVisibility(visible = state.isSearchVisible) {
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = { Text("Filter (*.zip, *.apk, or re:^app_.*)") },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (state.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .testTag("search_input")
                )
            }

            // Multi-Tab Bar
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                itemsIndexed(state.tabs) { index, tab ->
                    val selected = index == state.activeTabIndex
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(
                            1.dp,
                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .clickable { onSelectTab(index) }
                            .testTag("browser_tab_$index")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
                        ) {
                            Icon(
                                imageVector = if (tab.activeArchivePath != null) Icons.Rounded.FolderZip else Icons.Rounded.FolderOpen,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = if (selected) MaterialTheme.colorScheme.primary else YvGold
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = tab.activeArchivePath?.let { File(it).name } ?: tab.title,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (state.tabs.size > 1) {
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Close tab",
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable { onCloseTab(index) }
                                )
                            }
                        }
                    }
                }
                item {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .size(34.dp)
                            .clickable { onAddTab() }
                            .testTag("add_tab_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Add, contentDescription = "New tab", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            // Quick Locations, Bookmarks & SAF Picker Strip
            val quickPaths = remember(state.quickLocations) { state.quickLocations.map { it.second }.toSet() }
            val customBookmarks = remember(state.bookmarks, quickPaths) {
                state.bookmarks.filterNot { quickPaths.contains(it.second) }
            }
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(state.quickLocations) { (label, path) ->
                    AssistChip(
                        onClick = { onNavigate(path, state.activePaneIndex) },
                        label = { Text(label, style = MaterialTheme.typography.labelMedium) }
                    )
                }
                items(customBookmarks, key = { it.second }) { (label, path) ->
                    AssistChip(
                        onClick = { onNavigate(path, state.activePaneIndex) },
                        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                        leadingIcon = {
                            Icon(Icons.Rounded.Star, contentDescription = null, modifier = Modifier.size(16.dp), tint = YvGold)
                        },
                        trailingIcon = {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Remove bookmark $label",
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable { onRemoveBookmark(path) }
                            )
                        }
                    )
                }
                item {
                    AssistChip(
                        onClick = onOpenSafTree,
                        label = { Text("USB OTG / SAF", style = MaterialTheme.typography.labelMedium) },
                        leadingIcon = {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    )
                }
            }

            // Breadcrumb Path Bar
            if (activeTab != null) {
                val displayPath = if (activeTab.activeArchivePath != null) {
                    "${activeTab.activeArchivePath}/${activeTab.internalArchiveDir}".trimEnd('/')
                } else {
                    activeTab.currentPath
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { onNavigateUp() },
                            modifier = Modifier.testTag("navigate_up_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Parent folder")
                        }

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val segments = displayPath.split('/').filter { it.isNotEmpty() }
                            segments.takeLast(5).forEachIndexed { idx, seg ->
                                if (idx > 0) {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = seg,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (idx == segments.takeLast(5).lastIndex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                                )
                            }
                        }

                        IconButton(onClick = {
                            clipboardManager.setText(AnnotatedString(displayPath))
                            onPostMessage("Copied path to clipboard")
                        }) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy path", modifier = Modifier.size(18.dp))
                        }
                        val isBookmarked = state.bookmarks.any { it.second == activeTab.currentPath }
                        IconButton(onClick = {
                            if (isBookmarked) onRemoveBookmark(activeTab.currentPath)
                            else onBookmark(activeTab.currentPath)
                        }) {
                            Icon(
                                imageVector = if (isBookmarked) Icons.Rounded.BookmarkAdded else Icons.Rounded.BookmarkAdd,
                                contentDescription = if (isBookmarked) "Remove bookmark" else "Bookmark folder",
                                tint = if (isBookmarked) YvGold else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // All Files Access Permission Banner
            if (!state.hasAllFilesAccess) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.LockOpen, contentDescription = null, tint = YvGold)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("All Files Access Offline Mode", style = MaterialTheme.typography.labelLarge, color = YvGold)
                            Text(
                                "Workspace is ready now. Grant All Files Access to browse /sdcard & Downloads.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        TextButton(
                            onClick = onRequestAllFilesPermission,
                            modifier = Modifier.testTag("grant_storage_button")
                        ) {
                            Text("Grant")
                        }
                    }
                }
            }

            // Multi-Select Contextual Toolbar
            AnimatedVisibility(visible = state.selectedPaths.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "${state.selectedPaths.size} selected",
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                        IconButton(onClick = onSelectAll) {
                            Icon(Icons.Rounded.SelectAll, contentDescription = "Select all")
                        }
                        IconButton(
                            onClick = { onOpenCompress(null) },
                            modifier = Modifier.testTag("toolbar_compress_button")
                        ) {
                            Icon(Icons.Rounded.Archive, contentDescription = "Compress selected")
                        }
                        IconButton(onClick = { onCopyCut(false) }) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy")
                        }
                        IconButton(onClick = { onCopyCut(true) }) {
                            Icon(Icons.Rounded.ContentCut, contentDescription = "Cut")
                        }
                        if (state.selectedPaths.size == 1) {
                            IconButton(onClick = { showRenameDialog = true }) {
                                Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = "Rename")
                            }
                            val selFile = File(state.selectedPaths.first())
                            if (selFile.exists() && selFile.isFile) {
                                IconButton(onClick = { onComputeChecksums(selFile) }) {
                                    Icon(Icons.Rounded.Fingerprint, contentDescription = "Checksums")
                                }
                            }
                        }
                        IconButton(onClick = onDeleteSelected) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete selected", tint = MaterialTheme.colorScheme.error)
                        }
                        IconButton(onClick = onClearSelection) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear selection")
                        }
                    }
                }
            }

            if (state.isLoadingDirectory) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            // Main Single or Dual Pane Content Area
            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                val isWide = maxWidth >= 600.dp
                if (state.dualPaneEnabled) {
                    if (isWide) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            DirectoryPane(
                                entries = state.primaryEntries,
                                selectedPaths = state.selectedPaths,
                                densityMode = state.preferences.densityMode,
                                isActivePane = state.activePaneIndex == 0,
                                dualPaneMode = true,
                                paneTitle = activeTab?.currentPath ?: "",
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                onActivatePane = { onSetActivePane(0) },
                                onToggleSelect = onToggleSelect,
                                onOpenNode = { onOpenNode(it, 0) },
                                onTransferToOpposite = onTransferToOppositePane,
                                onOpenCompress = { onOpenCompress(listOf(it.path)) },
                                onOpenSmartExtract = { onOpenSmartExtract(File(it.path)) },
                                onTestIntegrity = { onTestIntegrity(File(it.path)) },
                                onComputeChecksums = { onComputeChecksums(File(it.path)) },
                                onInspectApk = { onInspectApk(File(it.path)) }
                            )
                            Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(MaterialTheme.colorScheme.outline))
                            DirectoryPane(
                                entries = state.secondaryEntries,
                                selectedPaths = state.selectedPaths,
                                densityMode = state.preferences.densityMode,
                                isActivePane = state.activePaneIndex == 1,
                                dualPaneMode = true,
                                paneTitle = state.secondaryPath,
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                onActivatePane = { onSetActivePane(1) },
                                onToggleSelect = onToggleSelect,
                                onOpenNode = { onOpenNode(it, 1) },
                                onTransferToOpposite = onTransferToOppositePane,
                                onOpenCompress = { onOpenCompress(listOf(it.path)) },
                                onOpenSmartExtract = { onOpenSmartExtract(File(it.path)) },
                                onTestIntegrity = { onTestIntegrity(File(it.path)) },
                                onComputeChecksums = { onComputeChecksums(File(it.path)) },
                                onInspectApk = { onInspectApk(File(it.path)) }
                            )
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxSize()) {
                            DirectoryPane(
                                entries = state.primaryEntries,
                                selectedPaths = state.selectedPaths,
                                densityMode = state.preferences.densityMode,
                                isActivePane = state.activePaneIndex == 0,
                                dualPaneMode = true,
                                paneTitle = activeTab?.currentPath ?: "",
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                onActivatePane = { onSetActivePane(0) },
                                onToggleSelect = onToggleSelect,
                                onOpenNode = { onOpenNode(it, 0) },
                                onTransferToOpposite = onTransferToOppositePane,
                                onOpenCompress = { onOpenCompress(listOf(it.path)) },
                                onOpenSmartExtract = { onOpenSmartExtract(File(it.path)) },
                                onTestIntegrity = { onTestIntegrity(File(it.path)) },
                                onComputeChecksums = { onComputeChecksums(File(it.path)) },
                                onInspectApk = { onInspectApk(File(it.path)) }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                            DirectoryPane(
                                entries = state.secondaryEntries,
                                selectedPaths = state.selectedPaths,
                                densityMode = state.preferences.densityMode,
                                isActivePane = state.activePaneIndex == 1,
                                dualPaneMode = true,
                                paneTitle = state.secondaryPath,
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                onActivatePane = { onSetActivePane(1) },
                                onToggleSelect = onToggleSelect,
                                onOpenNode = { onOpenNode(it, 1) },
                                onTransferToOpposite = onTransferToOppositePane,
                                onOpenCompress = { onOpenCompress(listOf(it.path)) },
                                onOpenSmartExtract = { onOpenSmartExtract(File(it.path)) },
                                onTestIntegrity = { onTestIntegrity(File(it.path)) },
                                onComputeChecksums = { onComputeChecksums(File(it.path)) },
                                onInspectApk = { onInspectApk(File(it.path)) }
                            )
                        }
                    }
                } else {
                    DirectoryPane(
                        entries = state.primaryEntries,
                        selectedPaths = state.selectedPaths,
                        densityMode = state.preferences.densityMode,
                        isActivePane = true,
                        dualPaneMode = false,
                        paneTitle = "",
                        modifier = Modifier.fillMaxSize(),
                        onActivatePane = {},
                        onToggleSelect = onToggleSelect,
                        onOpenNode = { onOpenNode(it, 0) },
                        onTransferToOpposite = onTransferToOppositePane,
                        onOpenCompress = { onOpenCompress(listOf(it.path)) },
                        onOpenSmartExtract = { onOpenSmartExtract(File(it.path)) },
                        onTestIntegrity = { onTestIntegrity(File(it.path)) },
                        onComputeChecksums = { onComputeChecksums(File(it.path)) },
                        onInspectApk = { onInspectApk(File(it.path)) }
                    )
                }
            }
        }

        // Expandable Power FAB
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
        ) {
            AnimatedVisibility(visible = fabExpanded) {
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (state.clipboard.paths.isNotEmpty()) {
                        FabActionPill(
                            label = "Paste (${state.clipboard.paths.size})",
                            icon = Icons.Rounded.ContentPaste,
                            onClick = {
                                fabExpanded = false
                                onPaste()
                            }
                        )
                    }
                    FabActionPill(
                        label = "Storage Scan",
                        icon = Icons.Rounded.VerifiedUser,
                        onClick = {
                            fabExpanded = false
                            onRunScan()
                        }
                    )
                    FabActionPill(
                        label = "New Archive",
                        icon = Icons.Rounded.Archive,
                        onClick = {
                            fabExpanded = false
                            onOpenCompress(null)
                        }
                    )
                    FabActionPill(
                        label = "New Folder",
                        icon = Icons.Rounded.CreateNewFolder,
                        onClick = {
                            fabExpanded = false
                            showNewFolderDialog = true
                        }
                    )
                }
            }
            FloatingActionButton(
                onClick = { fabExpanded = !fabExpanded },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("main_fab")
            ) {
                Icon(
                    imageVector = if (fabExpanded) Icons.Rounded.Close else Icons.Rounded.Add,
                    contentDescription = "Quick actions"
                )
            }
        }
    }

    if (showNewFolderDialog) {
        TextPromptDialog(
            title = "Create Folder",
            initialValue = "New_Archive_Folder",
            confirmLabel = "Create",
            onDismiss = { showNewFolderDialog = false },
            onConfirm = { name ->
                showNewFolderDialog = false
                onCreateFolder(name)
            }
        )
    }

    if (showRenameDialog && state.selectedPaths.size == 1) {
        val currentName = File(state.selectedPaths.first()).name
        TextPromptDialog(
            title = "Rename Item",
            initialValue = currentName,
            confirmLabel = "Rename",
            onDismiss = { showRenameDialog = false },
            onConfirm = { name ->
                showRenameDialog = false
                onRenameSelected(name)
            }
        )
    }
}

@Composable
private fun DirectoryPane(
    entries: List<FileNode>,
    selectedPaths: Set<String>,
    densityMode: DensityMode,
    isActivePane: Boolean,
    dualPaneMode: Boolean,
    paneTitle: String,
    modifier: Modifier,
    onActivatePane: () -> Unit,
    onToggleSelect: (FileNode) -> Unit,
    onOpenNode: (FileNode) -> Unit,
    onTransferToOpposite: (FileNode) -> Unit,
    onOpenCompress: (FileNode) -> Unit,
    onOpenSmartExtract: (FileNode) -> Unit,
    onTestIntegrity: (FileNode) -> Unit,
    onComputeChecksums: (FileNode) -> Unit,
    onInspectApk: (FileNode) -> Unit
) {
    Column(
        modifier = modifier
            .then(
                if (dualPaneMode && isActivePane) {
                    Modifier.border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                } else Modifier
            )
            .clickable(enabled = dualPaneMode) { onActivatePane() }
    ) {
        if (dualPaneMode && paneTitle.isNotEmpty()) {
            Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = paneTitle,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
        if (entries.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Rounded.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Text("Empty Directory", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Tap + to create a folder or build a new archive.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 96.dp, top = 4.dp)
            ) {
                items(entries, key = { it.path }) { node ->
                    FileNodeRow(
                        node = node,
                        isSelected = selectedPaths.contains(node.path),
                        compact = densityMode == DensityMode.COMPACT,
                        dualPaneMode = dualPaneMode,
                        onIconClick = { onToggleSelect(node) },
                        onBodyClick = {
                            onActivatePane()
                            onOpenNode(node)
                        },
                        onTransferOpposite = { onTransferToOpposite(node) },
                        onCompress = { onOpenCompress(node) },
                        onSmartExtract = { onOpenSmartExtract(node) },
                        onTestIntegrity = { onTestIntegrity(node) },
                        onChecksums = { onComputeChecksums(node) },
                        onInspectApk = { onInspectApk(node) }
                    )
                }
            }
        }
    }
}

@Composable
private fun FileNodeRow(
    node: FileNode,
    isSelected: Boolean,
    compact: Boolean,
    dualPaneMode: Boolean,
    onIconClick: () -> Unit,
    onBodyClick: () -> Unit,
    onTransferOpposite: () -> Unit,
    onCompress: () -> Unit,
    onSmartExtract: () -> Unit,
    onTestIntegrity: () -> Unit,
    onChecksums: () -> Unit,
    onInspectApk: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val (iconVec, iconTint) = iconForFileNode(node)
    val vertPad = if (compact) 6.dp else 10.dp

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                else Color.Transparent
            )
            .clickable { onBodyClick() }
            .padding(horizontal = 12.dp, vertical = vertPad),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Single-tap icon selection matching ZArchiver muscle memory
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(
                    if (isSelected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surfaceContainerHigh
                )
                .clickable { onIconClick() }
                .testTag("select_icon_${node.name}")
        ) {
            Icon(
                imageVector = if (isSelected) Icons.Rounded.CheckCircle else iconVec,
                contentDescription = "Select ${node.name}",
                tint = if (isSelected) MaterialTheme.colorScheme.onPrimary else iconTint,
                modifier = Modifier.size(22.dp)
            )
        }

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = node.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (node.isDirectory || node.isArchive) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val meta = if (node.isDirectory) {
                val countPart = if (node.isVirtualEntry) "Archive Folder" else "${node.childCount} items"
                "$countPart • ${formatTimestamp(node.lastModified)}"
            } else {
                "${formatBytes(node.sizeBytes)} • ${formatTimestamp(node.lastModified)}"
            }
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (dualPaneMode && !node.isVirtualEntry) {
            IconButton(onClick = onTransferOpposite) {
                Icon(
                    Icons.AutoMirrored.Rounded.DriveFileMove,
                    contentDescription = "Copy to opposite pane",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }

        if (!node.isVirtualEntry) {
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.testTag("more_menu_${node.name}")
                ) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "More actions for ${node.name}")
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    if (node.isArchive) {
                        DropdownMenuItem(
                            text = { Text("Smart Extract") },
                            leadingIcon = { Icon(Icons.Rounded.Unarchive, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onSmartExtract()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Test Integrity") },
                            leadingIcon = { Icon(Icons.Rounded.VerifiedUser, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onTestIntegrity()
                            }
                        )
                    }
                    if (node.extension in setOf("apk", "apks", "xapk", "apkm")) {
                        DropdownMenuItem(
                            text = { Text("Inspect / Install APK") },
                            leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onInspectApk()
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Compress...") },
                        leadingIcon = { Icon(Icons.Rounded.Archive, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onCompress()
                        }
                    )
                    if (!node.isDirectory) {
                        DropdownMenuItem(
                            text = { Text("Checksums (CRC/SHA)") },
                            leadingIcon = { Icon(Icons.Rounded.Fingerprint, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onChecksums()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FabActionPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
        Spacer(Modifier.width(8.dp))
        SmallFloatingActionButton(
            onClick = onClick,
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = YvGold
        ) {
            Icon(icon, contentDescription = label)
        }
    }
}

@Composable
private fun TextPromptDialog(
    title: String,
    initialValue: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember { mutableStateOf(initialValue) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(onClick = { if (text.isNotBlank()) onConfirm(text.trim()) }) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
