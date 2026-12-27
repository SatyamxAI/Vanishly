package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.DocFolderEntity
import com.example.data.local.OrganizedDocEntity
import com.example.ui.DocDashboardFilter
import com.example.ui.DocOrganizerUiState
import com.example.ui.DocSortOption
import com.example.ui.components.EmptyStateView
import com.example.ui.components.LocalBottomOverlayClearance
import com.example.ui.components.StatusPill
import com.example.ui.theme.CategoryAudioColor
import com.example.ui.theme.CategoryDocsColor
import com.example.ui.theme.CategoryImagesColor
import com.example.ui.theme.CategoryVideosColor
import com.example.util.DocType
import com.example.util.Formatters

@Composable
fun DocOrganizerScreen(
    state: DocOrganizerUiState,
    onBrowseImport: () -> Unit,
    onSelectFilter: (DocDashboardFilter) -> Unit,
    onOpenFolder: (Long?) -> Unit,
    onSelectSort: (DocSortOption) -> Unit,
    onSearchChange: (String) -> Unit,
    onToggleSelectDoc: (Long) -> Unit,
    onClearSelection: () -> Unit,
    onCreateFolder: (String, Long?) -> Unit,
    onRenameFolder: (DocFolderEntity, String) -> Unit,
    onDeleteFolder: (DocFolderEntity) -> Unit,
    onOpenDoc: (OrganizedDocEntity) -> Unit,
    onShareDoc: (OrganizedDocEntity) -> Unit,
    onRenameDoc: (OrganizedDocEntity, String) -> Unit,
    onMoveDocs: (List<Long>, Long?) -> Unit,
    onCopyDoc: (OrganizedDocEntity, Long?) -> Unit,
    onToggleFavDoc: (OrganizedDocEntity) -> Unit,
    onDeleteDocs: (List<OrganizedDocEntity>) -> Unit,
    onConfirmImport: (String, Long?, List<String>?) -> Unit,
    onSkipImport: () -> Unit,
    onDuplicateReplace: () -> Unit,
    onDuplicateKeepBoth: () -> Unit,
    onDuplicateCancel: () -> Unit,
    isCurrentlyVisible: Boolean = false,
    onSyncIfNeeded: () -> Unit = {},
    onSyncPublicStorage: () -> Unit = {},
    onConnectPublicFolder: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val bottomClearance = LocalBottomOverlayClearance.current
    androidx.compose.runtime.LaunchedEffect(isCurrentlyVisible) {
        if (isCurrentlyVisible) onSyncIfNeeded()
    }
    var showSearch by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var renamingFolder by remember { mutableStateOf<DocFolderEntity?>(null) }
    var deletingFolder by remember { mutableStateOf<DocFolderEntity?>(null) }
    var renamingDoc by remember { mutableStateOf<OrganizedDocEntity?>(null) }
    var infoDoc by remember { mutableStateOf<OrganizedDocEntity?>(null) }
    var movingDocIds by remember { mutableStateOf<List<Long>?>(null) }
    var copyingDoc by remember { mutableStateOf<OrganizedDocEntity?>(null) }
    var pendingDeleteDocs by remember { mutableStateOf<List<OrganizedDocEntity>?>(null) }

    val visibleDocs = state.filteredDocs
    val isSelecting = state.selectedDocIds.isNotEmpty()

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Documents",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${state.allDocs.size} organized · ${Formatters.formatBytes(state.totalSizeBytes)} · Documents/Vanishly",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            showSearch = !showSearch
                            if (!showSearch) onSearchChange("")
                        },
                        modifier = Modifier.testTag("docs_search_toggle")
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_search),
                            contentDescription = "Search documents",
                            tint = if (showSearch || state.searchQuery.isNotEmpty()) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Box {
                        IconButton(
                            onClick = { showSortMenu = true },
                            modifier = Modifier.testTag("docs_sort_button")
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_sort),
                                contentDescription = "Sort documents",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false }
                        ) {
                            DocSortOption.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.label) },
                                    onClick = {
                                        onSelectSort(option)
                                        showSortMenu = false
                                    },
                                    trailingIcon = if (state.sortOption == option) {
                                        {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_check_circle),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    } else null
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = { showNewFolderDialog = true },
                        modifier = Modifier.testTag("docs_new_folder_button")
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_create_folder),
                            contentDescription = "Create folder",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            // Expandable Search bar
            AnimatedVisibility(visible = showSearch) {
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text("Search by filename...") },
                    singleLine = true,
                    leadingIcon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_search),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = if (state.searchQuery.isNotEmpty()) {
                        {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_close),
                                    contentDescription = "Clear search",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    } else null,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .testTag("docs_search_input")
                )
            }

            // Compact Action Row: Import Docs + Folder
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onBrowseImport,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("docs_import_button")
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_upload_file),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Import Docs", maxLines = 1)
                }
                FilledTonalButton(
                    onClick = { showNewFolderDialog = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("docs_new_folder_chip")
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_create_folder),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Folder", maxLines = 1)
                }
            }

            // Slim public storage sync status bar
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(
                                if (state.isPublicSafConnected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.tertiary
                            )
                    )
                    Text(
                        text = if (state.isPublicSafConnected) {
                            "Synced · Documents/Vanishly"
                        } else {
                            "Public folder · Documents/Vanishly"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = if (state.isPublicSafConnected) onSyncPublicStorage else onConnectPublicFolder,
                        modifier = Modifier.testTag("docs_public_sync_button")
                    ) {
                        Text(
                            text = when {
                                state.isSyncing -> "Syncing..."
                                state.isPublicSafConnected -> "Sync"
                                else -> "Reconnect"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
            }

            // Dashboard Filter Chips (All, My Folders, Recent, Favorites, PDFs, Word, Excel, PPT)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DocDashboardFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = state.activeFilter == filter,
                        onClick = { onSelectFilter(filter) },
                        label = { Text(filter.label) },
                        modifier = Modifier.testTag("docs_filter_${filter.name.lowercase()}")
                    )
                }
            }

            // Breadcrumb bar when browsing folders
            if (state.activeFilter == DocDashboardFilter.FOLDERS) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TextButton(onClick = { onOpenFolder(null) }) {
                        Text(
                            "My Folders",
                            color = if (state.currentFolderId == null) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    state.breadcrumbs.forEach { crumb ->
                        Text("›", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(onClick = { onOpenFolder(crumb.id) }) {
                            Text(
                                crumb.name,
                                color = if (crumb.id == state.currentFolderId) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }

            val showFoldersList = state.activeFilter == DocDashboardFilter.FOLDERS && state.childFolders.isNotEmpty()
            if (!showFoldersList && visibleDocs.isEmpty()) {
                EmptyStateView(
                    iconRes = if (state.activeFilter == DocDashboardFilter.FOLDERS) R.drawable.ic_folder_open else R.drawable.ic_description,
                    title = if (state.allDocs.isEmpty()) "Organize Your Documents" else "No matching documents",
                    subtitle = if (state.allDocs.isEmpty()) {
                        "Share any PDF, Word, Excel, PPT, TXT, or ZIP directly to Vanishly — or tap Import Docs above. Everything stays stored on your device."
                    } else if (state.activeFilter == DocDashboardFilter.FOLDERS) {
                        "This folder is empty. Create a subfolder or move documents here."
                    } else {
                        "Try clearing your search or switching dashboard filters."
                    },
                    actionLabel = if (state.allDocs.isEmpty()) "Import Docs" else null,
                    onAction = if (state.allDocs.isEmpty()) onBrowseImport else null
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 4.dp,
                        bottom = if (isSelecting) bottomClearance + 78.dp else bottomClearance
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (showFoldersList) {
                        item(key = "folders_section_header") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp, bottom = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Folders",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "${state.childFolders.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        items(state.childFolders, key = { "folder_${it.id}" }) { folder ->
                            FolderCardRow(
                                folder = folder,
                                docCount = state.docCountInFolder(folder.id),
                                subfolderCount = state.subfolderCount(folder.id),
                                onOpen = { onOpenFolder(folder.id) },
                                onRename = { renamingFolder = folder },
                                onDelete = { deletingFolder = folder }
                            )
                        }

                        if (visibleDocs.isNotEmpty()) {
                            item(key = "docs_section_header") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 10.dp, bottom = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Documents",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "${visibleDocs.size}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    items(visibleDocs, key = { "doc_${it.id}" }) { doc ->
                        OrganizedDocRow(
                            doc = doc,
                            folderLabel = doc.folderId?.let { state.folderPaths[it] } ?: "Main",
                            isSelected = doc.id in state.selectedDocIds,
                            isSelectionMode = isSelecting,
                            onTap = {
                                if (isSelecting) onToggleSelectDoc(doc.id) else onOpenDoc(doc)
                            },
                            onLongPress = { onToggleSelectDoc(doc.id) },
                            onShare = { onShareDoc(doc) },
                            onRename = { renamingDoc = doc },
                            onMove = { movingDocIds = listOf(doc.id) },
                            onCopy = { copyingDoc = doc },
                            onToggleFav = { onToggleFavDoc(doc) },
                            onInfo = { infoDoc = doc },
                            onDelete = { pendingDeleteDocs = listOf(doc) }
                        )
                    }
                }
            }
        }

        // Bulk Action Bar floating cleanly above the dock
        AnimatedVisibility(
            visible = isSelecting,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = bottomClearance)
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shadowElevation = 6.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "${state.selectedDocIds.size} selected",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(onClick = onClearSelection) { Text("Clear") }
                        FilledTonalButton(
                            onClick = { movingDocIds = state.selectedDocIds.toList() },
                            modifier = Modifier.height(48.dp)
                        ) { Text("Move") }
                        Button(
                            onClick = {
                                pendingDeleteDocs = state.allDocs.filter { it.id in state.selectedDocIds }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            modifier = Modifier.height(48.dp)
                        ) { Text("Delete") }
                    }
                }
            }
        }
    }

    // Import Confirmation Dialog (Share to Vanishly or Browse Import)
    state.activePendingImport?.let { pending ->
        ImportDocumentDialog(
            pending = pending,
            queueRemaining = state.pendingQueue.size,
            folders = state.folders,
            folderPaths = state.folderPaths,
            suggestions = remember(pending, state.folders, state.allDocs) { state.suggestionsFor(pending) },
            defaultFolderId = if (state.activeFilter == DocDashboardFilter.FOLDERS) state.currentFolderId else null,
            isBusy = state.isBusy,
            onCreateFolderQuick = onCreateFolder,
            onConfirm = onConfirmImport,
            onDismiss = onSkipImport
        )
    }

    state.duplicateConflict?.let { conflict ->
        DuplicateConflictDialog(
            conflict = conflict,
            onReplace = onDuplicateReplace,
            onKeepBoth = onDuplicateKeepBoth,
            onCancel = onDuplicateCancel
        )
    }

    if (showNewFolderDialog) {
        FolderNameDialog(
            title = if (state.currentFolderId == null) "New Folder" else "New Subfolder",
            confirmLabel = "Create",
            onConfirm = { name ->
                onCreateFolder(name, if (state.activeFilter == DocDashboardFilter.FOLDERS) state.currentFolderId else null)
                showNewFolderDialog = false
            },
            onDismiss = { showNewFolderDialog = false }
        )
    }

    renamingFolder?.let { folder ->
        FolderNameDialog(
            title = "Rename Folder",
            initialName = folder.name,
            confirmLabel = "Rename",
            onConfirm = { name ->
                onRenameFolder(folder, name)
                renamingFolder = null
            },
            onDismiss = { renamingFolder = null }
        )
    }

    deletingFolder?.let { folder ->
        AlertDialog(
            onDismissRequest = { deletingFolder = null },
            shape = RoundedCornerShape(22.dp),
            title = { Text("Remove folder \"${folder.name}\"?") },
            text = {
                Text("Documents and subfolders inside will be kept safe and moved one level up.")
            },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteFolder(folder)
                    deletingFolder = null
                }) { Text("Remove", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deletingFolder = null }) { Text("Cancel") }
            }
        )
    }

    renamingDoc?.let { doc ->
        RenameDocDialog(
            doc = doc,
            onConfirm = { newName ->
                onRenameDoc(doc, newName)
                renamingDoc = null
            },
            onDismiss = { renamingDoc = null }
        )
    }

    movingDocIds?.let { ids ->
        FolderPickerDialog(
            title = "Move ${ids.size} document(s)",
            folders = state.folders,
            folderPaths = state.folderPaths,
            actionLabel = "Move to Main",
            onPick = { targetFolderId ->
                onMoveDocs(ids, targetFolderId)
                movingDocIds = null
            },
            onDismiss = { movingDocIds = null }
        )
    }

    copyingDoc?.let { doc ->
        FolderPickerDialog(
            title = "Copy \"${doc.displayName}\"",
            folders = state.folders,
            folderPaths = state.folderPaths,
            actionLabel = "Copy to Main",
            onPick = { targetFolderId ->
                onCopyDoc(doc, targetFolderId)
                copyingDoc = null
            },
            onDismiss = { copyingDoc = null }
        )
    }

    infoDoc?.let { doc ->
        DocInfoDialog(
            doc = doc,
            folderPath = doc.folderId?.let { state.folderPaths[it] } ?: "Main (Unfiled)",
            onDismiss = { infoDoc = null }
        )
    }

    pendingDeleteDocs?.let { docs ->
        DeleteDocsConfirmDialog(
            count = docs.size,
            onConfirm = {
                onDeleteDocs(docs)
                pendingDeleteDocs = null
            },
            onDismiss = { pendingDeleteDocs = null }
        )
    }
}

@Composable
private fun FolderCardRow(
    folder: DocFolderEntity,
    docCount: Int,
    subfolderCount: Int,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .testTag("docs_folder_card_${folder.id}"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_folder_open),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = folder.name,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$docCount doc(s) · $subfolderCount subfolder(s)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_more_vert),
                        contentDescription = "Folder actions",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    DropdownMenuItem(text = { Text("Rename") }, onClick = { menuExpanded = false; onRename() })
                    DropdownMenuItem(
                        text = { Text("Remove Folder", color = MaterialTheme.colorScheme.error) },
                        onClick = { menuExpanded = false; onDelete() }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun OrganizedDocRow(
    doc: OrganizedDocEntity,
    folderLabel: String,
    isSelected: Boolean,
    isSelectionMode: Boolean,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onShare: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onCopy: () -> Unit,
    onToggleFav: () -> Unit,
    onInfo: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val (badgeLabel, accent) = when (doc.docType) {
        DocType.PDF.name -> "PDF" to Color(0xFFE57373)
        DocType.WORD.name -> "DOC" to CategoryVideosColor
        DocType.EXCEL.name -> "XLS" to CategoryImagesColor
        DocType.PPT.name -> "PPT" to CategoryDocsColor
        DocType.ZIP.name -> "ZIP" to CategoryAudioColor
        else -> doc.docType.take(4).uppercase() to MaterialTheme.colorScheme.primary
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onTap, onLongClick = onLongPress),
        shape = RoundedCornerShape(18.dp),
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 2.dp, top = 11.dp, bottom = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = badgeLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 11.sp,
                        letterSpacing = 0.5.sp
                    ),
                    color = accent,
                    maxLines = 1
                )
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    doc.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        Formatters.formatBytes(doc.sizeBytes),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        "· ${Formatters.formatDate(doc.importedAtMillis)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    StatusPill(
                        text = doc.docType,
                        containerColor = accent.copy(alpha = 0.15f),
                        contentColor = accent
                    )
                    Text(
                        folderLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (isSelectionMode) {
                IconButton(onClick = onTap) {
                    if (isSelected) {
                        Icon(
                            painter = painterResource(R.drawable.ic_check_circle),
                            contentDescription = "Selected",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    } else {
                        Icon(
                            painter = painterResource(R.drawable.ic_radio_unchecked),
                            contentDescription = "Select",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            } else {
                IconButton(onClick = onToggleFav) {
                    Icon(
                        painter = painterResource(
                            if (doc.isFavourite) R.drawable.ic_favorite else R.drawable.ic_favorite_border
                        ),
                        contentDescription = if (doc.isFavourite) "Remove favorite" else "Favorite",
                        tint = if (doc.isFavourite) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_more_vert),
                            contentDescription = "Document actions",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        DropdownMenuItem(text = { Text("Open") }, onClick = { menuExpanded = false; onTap() })
                        DropdownMenuItem(text = { Text("Share") }, onClick = { menuExpanded = false; onShare() })
                        DropdownMenuItem(text = { Text("Rename") }, onClick = { menuExpanded = false; onRename() })
                        DropdownMenuItem(text = { Text("Move to Folder") }, onClick = { menuExpanded = false; onMove() })
                        DropdownMenuItem(text = { Text("Copy") }, onClick = { menuExpanded = false; onCopy() })
                        DropdownMenuItem(text = { Text("Info") }, onClick = { menuExpanded = false; onInfo() })
                        DropdownMenuItem(
                            text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                            onClick = { menuExpanded = false; onDelete() }
                        )
                    }
                }
            }
        }
    }
}
