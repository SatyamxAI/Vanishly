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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.CleanerFilter
import com.example.data.model.MediaCategory
import com.example.data.model.MediaFileItem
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

@Composable
fun CleanerScreen(
    state: MainUiState,
    onGrantSource: (MediaSource) -> Unit,
    onRefreshScan: () -> Unit,
    onSelectCategory: (MediaCategory) -> Unit,
    onSelectFilter: (CleanerFilter) -> Unit,
    onSelectSort: (SortOption) -> Unit,
    onToggleFileSelection: (MediaFileItem) -> Unit,
    onSelectAllVisible: () -> Unit,
    onSelectDuplicateCopies: () -> Unit,
    onClearSelection: () -> Unit,
    onDeleteSelected: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val bottomClearance = LocalBottomOverlayClearance.current
    val cleaner = state.cleaner
    val filtered = cleaner.filteredFiles
    var showSortMenu by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var previewItem by remember { mutableStateOf<MediaFileItem?>(null) }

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
                                                imageVector = Icons.Rounded.CheckCircle,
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
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = "Rescan media",
                                tint = MaterialTheme.colorScheme.onSurface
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

                // Show compact dismissible active-shortcut pill only when jumped from Home (Duplicates / Large Files)
                if (cleaner.selectedFilter != CleanerFilter.ALL) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = true,
                            onClick = { onSelectFilter(CleanerFilter.ALL) },
                            label = { Text("${cleaner.selectedFilter.label} · Clear") },
                            modifier = Modifier.testTag("cleaner_active_shortcut_clear")
                        )
                        if (cleaner.selectedFilter == CleanerFilter.DUPLICATES && cleaner.breakdown.duplicateCount > 0) {
                            TextButton(
                                onClick = onSelectDuplicateCopies,
                                modifier = Modifier.testTag("select_duplicate_copies_button")
                            ) {
                                Text("Select copies")
                            }
                        }
                    }
                }

                if (filtered.isEmpty() && !cleaner.isScanning) {
                    EmptyStateView(
                        iconRes = R.drawable.ic_cleaning,
                        title = "Nothing to clean here",
                        subtitle = if (cleaner.selectedFilter == CleanerFilter.DUPLICATES) {
                            "No duplicate files detected by SHA-256 hash in your connected folders."
                        } else {
                            "Try switching category filters or rescanning after new WhatsApp media arrives."
                        },
                        actionLabel = "Rescan",
                        onAction = onRefreshScan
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
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${cleaner.selectedCount} selected",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Recover ~${Formatters.formatBytes(cleaner.selectedBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    TextButton(
                        onClick = onClearSelection,
                        modifier = Modifier.testTag("cleaner_clear_selection_button")
                    ) {
                        Text("Clear")
                    }
                    Spacer(Modifier.width(4.dp))
                    Button(
                        onClick = { showDeleteConfirm = true },
                        enabled = !cleaner.isDeleting,
                        shape = RoundedCornerShape(14.dp),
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
                            Spacer(Modifier.width(6.dp))
                            Text("Delete")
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
                    "This permanently removes the selected WhatsApp media files to free approximately ${Formatters.formatBytes(cleaner.selectedBytes)}. This action cannot be undone."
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

    previewItem?.let { item ->
        val isVisualImage = item.category == MediaCategory.IMAGES ||
            item.category == MediaCategory.GIFS ||
            item.category == MediaCategory.STICKERS ||
            item.category == MediaCategory.WALLPAPERS
        val isVideo = item.category == MediaCategory.VIDEOS ||
            item.category == MediaCategory.VIDEO_NOTES
        MediaPreviewDialog(
            payload = PreviewPayload(
                uri = item.uri,
                title = item.name,
                subtitle = "${Formatters.formatBytes(item.sizeBytes)} · ${Formatters.formatDate(item.lastModifiedMillis)}",
                mimeType = item.mimeType,
                isVideo = isVideo,
                isImage = isVisualImage,
                canDelete = true
            ),
            onDismiss = { previewItem = null },
            onShare = { ShareHelper.shareUri(context, item.uri, item.mimeType) },
            onDelete = {
                if (item.uri.toString() !in cleaner.selectedUris) {
                    onToggleFileSelection(item)
                }
                previewItem = null
                showDeleteConfirm = true
            }
        )
    }
}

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
                                imageVector = Icons.Rounded.PlayArrow,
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
                }
            }

            // Checkbox (48.dp touch target)
            IconButton(
                onClick = onToggleSelect,
                modifier = Modifier.testTag("cleaner_checkbox_${item.name}")
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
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
