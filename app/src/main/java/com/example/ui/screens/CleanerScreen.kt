package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.CleanerFilter
import com.example.data.model.DateRangeFilter
import com.example.data.model.MediaCategory
import com.example.data.model.MediaFileItem
import com.example.data.model.MediaOriginFilter
import com.example.data.model.MediaSource
import com.example.data.model.SortOption
import com.example.ui.MainUiState
import com.example.ui.components.EmptyStateView
import com.example.ui.components.FolderAccessPromptCard
import com.example.ui.components.LocalBottomOverlayClearance
import com.example.ui.components.MediaPreviewDialog
import com.example.ui.components.PreviewPayload
import com.example.ui.components.StatusPill
import com.example.ui.theme.CategoryAudioColor
import com.example.ui.theme.CategoryDocsColor
import com.example.ui.theme.CategoryStickersColor
import com.example.ui.theme.CategoryVoiceNotesColor
import com.example.util.DocumentOpener
import com.example.util.Formatters
import com.example.util.LocalAsyncImage
import com.example.util.OpenDocumentResult
import com.example.util.ShareHelper

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CleanerScreen(
    state: MainUiState,
    onGrantSource: (MediaSource) -> Unit,
    onRefreshScan: () -> Unit,
    onSelectCategory: (MediaCategory) -> Unit,
    onSelectFilter: (CleanerFilter) -> Unit,
    onSelectOrigin: (MediaOriginFilter) -> Unit = {},
    onSelectDateRange: (DateRangeFilter) -> Unit = {},
    onSelectSort: (SortOption) -> Unit,
    onRunSmartScan: () -> Unit = {},
    onToggleFileSelection: (MediaFileItem) -> Unit,
    onSelectAllVisible: () -> Unit,
    onSelectAllSent: () -> Unit = {},
    onSelectDuplicateCopies: () -> Unit,
    onSelectSimilarCopies: () -> Unit = {},
    onSelectBlurryPhotos: () -> Unit = {},
    onClearSelection: () -> Unit,
    onDeleteSelected: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    onOrganizeDocs: (List<MediaFileItem>) -> Unit = {}
) {
    val context = LocalContext.current
    val bottomClearance = LocalBottomOverlayClearance.current
    val cleaner = state.cleaner
    val filtered = cleaner.filteredFiles
    val selectedDocs = remember(cleaner.selectedUris, cleaner.allFiles) {
        cleaner.allFiles.filter {
            it.uri.toString() in cleaner.selectedUris && isOrganizableDocument(it)
        }
    }
    var showSortMenu by remember { mutableStateOf(false) }
    var showFilterSheet by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var previewItem by remember { mutableStateOf<MediaFileItem?>(null) }

    val hasActiveFilter = cleaner.selectedFilter != CleanerFilter.ALL ||
        cleaner.originFilter != MediaOriginFilter.ALL ||
        cleaner.dateRangeFilter != DateRangeFilter.ALL

    val previewableFiles = remember(filtered) {
        filtered.filter { item ->
            item.category == MediaCategory.IMAGES ||
                item.category == MediaCategory.GIFS ||
                item.category == MediaCategory.STICKERS ||
                item.category == MediaCategory.WALLPAPERS ||
                item.category == MediaCategory.VIDEOS ||
                item.category == MediaCategory.VIDEO_NOTES
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Cleaner",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${filtered.size} items · ${Formatters.formatBytes(filtered.sumOf { it.sizeBytes })}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (filtered.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                if (cleaner.selectedCount == filtered.size && filtered.isNotEmpty()) {
                                    onClearSelection()
                                } else {
                                    onSelectAllVisible()
                                }
                            },
                            modifier = Modifier.testTag("cleaner_select_all_button")
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_select_all),
                                contentDescription = "Select all visible files",
                                tint = if (cleaner.selectedCount > 0) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    // Filter sheet button with active indicator dot
                    Box {
                        IconButton(
                            onClick = { showFilterSheet = true },
                            modifier = Modifier.testTag("cleaner_filter_button")
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_tune),
                                contentDescription = "Filter media",
                                tint = if (hasActiveFilter) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        if (hasActiveFilter) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 10.dp, end = 10.dp)
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                        }
                    }

                    Box {
                        IconButton(
                            onClick = { showSortMenu = true },
                            modifier = Modifier.testTag("cleaner_sort_button")
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_sort),
                                contentDescription = "Sort files",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false }
                        ) {
                            SortOption.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.label) },
                                    onClick = {
                                        onSelectSort(option)
                                        showSortMenu = false
                                    },
                                    trailingIcon = if (cleaner.sortOption == option) {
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
                        onClick = onRefreshScan,
                        enabled = !cleaner.isScanning,
                        modifier = Modifier.testTag("cleaner_refresh_button")
                    ) {
                        if (cleaner.isScanning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                painter = painterResource(R.drawable.ic_refresh),
                                contentDescription = "Rescan media",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }

            if (state.grantedFolders.isEmpty()) {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    FolderAccessPromptCard(
                        title = "Grant Folder Access to Clean",
                        description = "Vanishly scans only folders you explicitly approve. Files are never deleted automatically without your confirmation.",
                        onGrantSource = onGrantSource
                    )
                }
            } else {
                // Category filter chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MediaCategory.entries.forEach { category ->
                        FilterChip(
                            selected = cleaner.selectedCategory == category,
                            onClick = { onSelectCategory(category) },
                            label = { Text(category.label) },
                            modifier = Modifier.testTag("cleaner_category_${category.name.lowercase()}")
                        )
                    }
                }

                // Single slim strip shown only when an advanced filter is active
                if (hasActiveFilter) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (cleaner.originFilter != MediaOriginFilter.ALL) {
                            FilterChip(
                                selected = true,
                                onClick = { onSelectOrigin(MediaOriginFilter.ALL) },
                                label = { Text("${cleaner.originFilter.label} ×") },
                                modifier = Modifier.testTag("cleaner_active_origin_clear")
                            )
                        }
                        if (cleaner.dateRangeFilter != DateRangeFilter.ALL) {
                            FilterChip(
                                selected = true,
                                onClick = { onSelectDateRange(DateRangeFilter.ALL) },
                                label = { Text("${cleaner.dateRangeFilter.label} ×") },
                                modifier = Modifier.testTag("cleaner_active_date_clear")
                            )
                        }
                        if (cleaner.selectedFilter != CleanerFilter.ALL) {
                            FilterChip(
                                selected = true,
                                onClick = { onSelectFilter(CleanerFilter.ALL) },
                                label = { Text("${cleaner.selectedFilter.label} ×") },
                                modifier = Modifier.testTag("cleaner_active_shortcut_clear")
                            )
                        }
                        if (cleaner.originFilter == MediaOriginFilter.SENT && filtered.isNotEmpty()) {
                            TextButton(
                                onClick = onSelectAllSent,
                                modifier = Modifier.testTag("select_sent_files_button")
                            ) {
                                Text("Select Sent")
                            }
                        }
                        if (cleaner.selectedFilter == CleanerFilter.DUPLICATES && cleaner.breakdown.duplicateCount > 0) {
                            TextButton(
                                onClick = onSelectDuplicateCopies,
                                modifier = Modifier.testTag("select_duplicate_copies_button")
                            ) {
                                Text("Select copies")
                            }
                        }
                        if (cleaner.selectedFilter == CleanerFilter.SIMILAR && cleaner.similarCopyCount > 0) {
                            TextButton(
                                onClick = onSelectSimilarCopies,
                                modifier = Modifier.testTag("select_similar_copies_button")
                            ) {
                                Text("Select similar")
                            }
                        }
                        if (cleaner.selectedFilter == CleanerFilter.BLURRY && cleaner.blurryCount > 0) {
                            TextButton(
                                onClick = onSelectBlurryPhotos,
                                modifier = Modifier.testTag("select_blurry_photos_button")
                            ) {
                                Text("Select blurry")
                            }
                        }
                    }
                }

                if (cleaner.isSmartScanning && filtered.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator()
                            Text(
                                text = "Analyzing photos...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else if (filtered.isEmpty() && !cleaner.isScanning) {
                    EmptyStateView(
                        iconRes = R.drawable.ic_cleaning,
                        title = "Nothing to clean here",
                        subtitle = when {
                            cleaner.selectedFilter == CleanerFilter.DUPLICATES ->
                                "No exact duplicate files detected in your connected folders."
                            cleaner.selectedFilter == CleanerFilter.SIMILAR ->
                                "No near-duplicate photos or repeated images found."
                            cleaner.selectedFilter == CleanerFilter.BLURRY ->
                                "No blurry photos detected in your connected folders."
                            cleaner.dateRangeFilter != DateRangeFilter.ALL ->
                                "No media older than ${if (cleaner.dateRangeFilter == DateRangeFilter.OLDER_3M) "3 months" else "6 months"} in this filter."
                            cleaner.originFilter == MediaOriginFilter.SENT ->
                                "No Sent folder media found in this category."
                            else ->
                                "Try switching filters or rescanning after new media arrives."
                        },
                        actionLabel = if (hasActiveFilter) "Clear Filters" else "Rescan",
                        onAction = {
                            if (hasActiveFilter) {
                                onSelectOrigin(MediaOriginFilter.ALL)
                                onSelectDateRange(DateRangeFilter.ALL)
                                onSelectFilter(CleanerFilter.ALL)
                            } else {
                                onRefreshScan()
                            }
                        }
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 6.dp,
                            bottom = if (cleaner.selectedCount > 0) bottomClearance + 82.dp else bottomClearance
                        ),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(
                            items = filtered,
                            key = { it.uri.toString() }
                        ) { item ->
                            MediaFileRow(
                                item = item,
                                isSelected = item.uri.toString() in cleaner.selectedUris,
                                onToggleSelect = { onToggleFileSelection(item) },
                                onPreview = {
                                    val isAudioItem = item.category == MediaCategory.AUDIO ||
                                        item.category == MediaCategory.VOICE_NOTES ||
                                        DocumentOpener.isSupportedAudio(item.name, item.mimeType)
                                    val isDocItem = item.category == MediaCategory.DOCUMENTS ||
                                        DocumentOpener.isSupportedDocument(item.name, item.mimeType)
                                    when {
                                        isDocItem -> {
                                            when (
                                                val result = DocumentOpener.openDocument(
                                                    context = context,
                                                    uri = item.uri,
                                                    fileName = item.name,
                                                    fallbackMime = item.mimeType
                                                )
                                            ) {
                                                is OpenDocumentResult.Opened -> Unit
                                                is OpenDocumentResult.NoCompatibleApp ->
                                                    onShowMessage(DocumentOpener.NO_COMPATIBLE_APP_MESSAGE)
                                                is OpenDocumentResult.Failed ->
                                                    onShowMessage(result.message)
                                            }
                                        }
                                        isAudioItem -> {
                                            when (
                                                val result = DocumentOpener.openAudio(
                                                    context = context,
                                                    uri = item.uri,
                                                    fileName = item.name,
                                                    fallbackMime = item.mimeType
                                                )
                                            ) {
                                                is OpenDocumentResult.Opened -> Unit
                                                is OpenDocumentResult.NoCompatibleApp ->
                                                    onShowMessage(DocumentOpener.NO_COMPATIBLE_AUDIO_APP_MESSAGE)
                                                is OpenDocumentResult.Failed ->
                                                    onShowMessage(result.message)
                                            }
                                        }
                                        else -> previewItem = item
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        // Sticky bottom deletion bar floating cleanly above the independent nav dock
        AnimatedVisibility(
            visible = cleaner.selectedCount > 0,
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
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${cleaner.selectedCount} selected",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                        Text(
                            text = Formatters.formatBytes(cleaner.selectedBytes),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1
                        )
                    }
                    TextButton(
                        onClick = onClearSelection,
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier.testTag("cleaner_clear_selection_button")
                    ) {
                        Text("Clear", maxLines = 1)
                    }
                    if (selectedDocs.isNotEmpty()) {
                        FilledTonalButton(
                            onClick = {
                                onOrganizeDocs(selectedDocs)
                                onClearSelection()
                            },
                            enabled = !cleaner.isDeleting,
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("cleaner_organize_selected_button")
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_upload_file),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (selectedDocs.size == cleaner.selectedCount) "Docs" else "Docs (${selectedDocs.size})",
                                maxLines = 1
                            )
                        }
                    }
                    Button(
                        onClick = { showDeleteConfirm = true },
                        enabled = !cleaner.isDeleting,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("cleaner_delete_selected_button")
                    ) {
                        if (cleaner.isDeleting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onError
                            )
                        } else {
                            Icon(
                                painter = painterResource(R.drawable.ic_delete_outline),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Delete", maxLines = 1)
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            icon = {
                Icon(
                    painter = painterResource(R.drawable.ic_delete_outline),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(24.dp)
                )
            },
            title = { Text("Delete ${cleaner.selectedCount} file(s)?") },
            text = {
                Text(
                    "This permanently removes the selected media files to free approximately ${Formatters.formatBytes(cleaner.selectedBytes)}. This action cannot be undone."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteSelected()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("cleaner_confirm_delete_button")
                ) {
                    Text("Delete Permanently")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteConfirm = false },
                    modifier = Modifier.testTag("cleaner_cancel_delete_button")
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showFilterSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showFilterSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Filters",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (hasActiveFilter) {
                        TextButton(
                            onClick = {
                                onSelectOrigin(MediaOriginFilter.ALL)
                                onSelectDateRange(DateRangeFilter.ALL)
                                onSelectFilter(CleanerFilter.ALL)
                            },
                            modifier = Modifier.testTag("cleaner_filter_reset_button")
                        ) {
                            Text("Reset")
                        }
                    }
                }

                // Origin (All / Received / Sent)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Folder Source",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MediaOriginFilter.entries.forEach { origin ->
                            val label = if (origin == MediaOriginFilter.SENT && cleaner.breakdown.sentCount > 0) {
                                "Sent (${Formatters.formatBytes(cleaner.breakdown.sentBytes)})"
                            } else {
                                origin.label
                            }
                            FilterChip(
                                selected = cleaner.originFilter == origin,
                                onClick = { onSelectOrigin(origin) },
                                label = { Text(label, maxLines = 1) },
                                modifier = Modifier.testTag("cleaner_origin_${origin.name.lowercase()}")
                            )
                        }
                    }
                }

                // Date Range
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "File Age",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DateRangeFilter.entries.forEach { range ->
                            FilterChip(
                                selected = cleaner.dateRangeFilter == range,
                                onClick = { onSelectDateRange(range) },
                                label = { Text(range.label, maxLines = 1) },
                                modifier = Modifier.testTag("cleaner_date_${range.name.lowercase()}")
                            )
                        }
                    }
                }

                // Smart Filters (All / Large / Duplicates / Similar / Blurry)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Smart Cleanup",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CleanerFilter.entries.forEach { filter ->
                            val label = when (filter) {
                                CleanerFilter.DUPLICATES ->
                                    if (cleaner.breakdown.duplicateCount > 0) "Duplicates (${cleaner.breakdown.duplicateCount})" else "Duplicates"
                                CleanerFilter.LARGE_FILES ->
                                    if (cleaner.breakdown.largeFilesCount > 0) "Large (${cleaner.breakdown.largeFilesCount})" else "Large (>5 MB)"
                                CleanerFilter.SIMILAR ->
                                    if (cleaner.hasRunSmartScan && cleaner.similarCopyCount > 0) "Similar (${cleaner.similarCopyCount})" else "Similar"
                                CleanerFilter.BLURRY ->
                                    if (cleaner.hasRunSmartScan && cleaner.blurryCount > 0) "Blurry (${cleaner.blurryCount})" else "Blurry"
                                CleanerFilter.ALL -> filter.label
                            }
                            FilterChip(
                                selected = cleaner.selectedFilter == filter,
                                onClick = { onSelectFilter(filter) },
                                leadingIcon = if (cleaner.isSmartScanning &&
                                    (filter == CleanerFilter.SIMILAR || filter == CleanerFilter.BLURRY) &&
                                    cleaner.selectedFilter == filter
                                ) {
                                    {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(14.dp),
                                            strokeWidth = 2.dp
                                        )
                                    }
                                } else null,
                                label = { Text(label, maxLines = 1) },
                                modifier = Modifier.testTag("cleaner_filter_${filter.name.lowercase()}")
                            )
                        }
                    }
                    if ((cleaner.selectedFilter == CleanerFilter.SIMILAR || cleaner.selectedFilter == CleanerFilter.BLURRY) &&
                        !cleaner.isSmartScanning && cleaner.hasRunSmartScan
                    ) {
                        OutlinedButton(
                            onClick = onRunSmartScan,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("Re-check Similar & Blurry")
                        }
                    }
                }

                Button(
                    onClick = { showFilterSheet = false },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("cleaner_filter_done_button")
                ) {
                    Text("Done (${filtered.size} items)")
                }
            }
        }
    }

    previewItem?.let { item ->
        val listToSwipe = if (previewableFiles.contains(item)) previewableFiles else listOf(item)
        val initialIdx = listToSwipe.indexOfFirst { it.uri == item.uri }.coerceAtLeast(0)
        val payloads = remember(listToSwipe) {
            listToSwipe.map { media ->
                val isVisualImage = media.category == MediaCategory.IMAGES ||
                    media.category == MediaCategory.GIFS ||
                    media.category == MediaCategory.STICKERS ||
                    media.category == MediaCategory.WALLPAPERS
                val isVideo = media.category == MediaCategory.VIDEOS ||
                    media.category == MediaCategory.VIDEO_NOTES
                val rel = Formatters.formatRelativeTime(media.lastModifiedMillis)
                PreviewPayload(
                    uri = media.uri,
                    title = media.name,
                    subtitle = buildString {
                        if (rel.isNotEmpty()) append("$rel · ")
                        append(Formatters.formatBytes(media.sizeBytes))
                        append(" · ${Formatters.formatDate(media.lastModifiedMillis)}")
                    },
                    mimeType = media.mimeType,
                    isVideo = isVideo,
                    isImage = isVisualImage,
                    canDelete = true
                )
            }
        }
        MediaPreviewDialog(
            items = payloads,
            initialIndex = initialIdx,
            onDismiss = { previewItem = null },
            onShare = { idx ->
                val target = listToSwipe.getOrNull(idx) ?: return@MediaPreviewDialog
                ShareHelper.shareUri(context, target.uri, target.mimeType)
            },
            onDelete = { idx ->
                val target = listToSwipe.getOrNull(idx) ?: return@MediaPreviewDialog
                if (target.uri.toString() !in cleaner.selectedUris) {
                    onToggleFileSelection(target)
                }
                previewItem = null
                showDeleteConfirm = true
            }
        )
    }
}

private fun isOrganizableDocument(item: MediaFileItem): Boolean =
    item.category == MediaCategory.DOCUMENTS ||
        DocumentOpener.isSupportedDocument(item.name, item.mimeType)

@Composable
private fun MediaFileRow(
    item: MediaFileItem,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onPreview: () -> Unit
) {
    val isVideoType = item.category == MediaCategory.VIDEOS ||
        item.category == MediaCategory.VIDEO_NOTES
    val isThumbVisual = isVideoType ||
        item.category == MediaCategory.IMAGES ||
        item.category == MediaCategory.GIFS ||
        item.category == MediaCategory.STICKERS ||
        item.category == MediaCategory.WALLPAPERS

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPreview),
        shape = RoundedCornerShape(16.dp),
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (isSelected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Thumbnail box
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                if (isThumbVisual) {
                    LocalAsyncImage(
                        uri = item.uri,
                        contentDescription = item.name,
                        isVideo = isVideoType,
                        targetPx = 160,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (isVideoType) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.6f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_play_arrow),
                                contentDescription = "Video",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                } else {
                    val (iconRes, tint) = when (item.category) {
                        MediaCategory.VOICE_NOTES -> R.drawable.ic_mic to CategoryVoiceNotesColor
                        MediaCategory.AUDIO -> R.drawable.ic_audio_file to CategoryAudioColor
                        MediaCategory.STICKERS -> R.drawable.ic_sticker to CategoryStickersColor
                        MediaCategory.WALLPAPERS -> R.drawable.ic_wallpaper to MaterialTheme.colorScheme.primary
                        else -> R.drawable.ic_description to CategoryDocsColor
                    }
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = item.category.label,
                        tint = tint,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            // Metadata (no OpenInNew trailing icon — tapping opens directly with native Just once / Always resolver)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = Formatters.formatBytes(item.sizeBytes),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "· ${Formatters.formatDate(item.lastModifiedMillis)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = item.parentName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (item.isDuplicateCopy) {
                        StatusPill(
                            text = "Duplicate",
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    } else if (item.duplicateGroupId != null) {
                        StatusPill(
                            text = "Original",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    } else if (item.isSimilarCopy) {
                        StatusPill(
                            text = "Similar",
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    } else if (item.isBlurry) {
                        StatusPill(
                            text = "Blurry",
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        )
                    } else if (
                        item.category == MediaCategory.DOCUMENTS ||
                        item.category == MediaCategory.AUDIO ||
                        item.category == MediaCategory.VOICE_NOTES
                    ) {
                        StatusPill(
                            text = Formatters.mimeExtension(item.name, item.mimeType),
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                    if (item.isSent && !item.parentName.equals("Sent", ignoreCase = true)) {
                        StatusPill(
                            text = "Sent",
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Checkbox (48.dp touch target) — documents move via multi-select bottom bar Docs button
            IconButton(
                onClick = onToggleSelect,
                modifier = Modifier.testTag("cleaner_checkbox_${item.name}")
            ) {
                if (isSelected) {
                    Icon(
                        painter = painterResource(R.drawable.ic_check_circle),
                        contentDescription = "Deselect ${item.name}",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                } else {
                    Icon(
                        painter = painterResource(R.drawable.ic_radio_unchecked),
                        contentDescription = "Select ${item.name}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}
