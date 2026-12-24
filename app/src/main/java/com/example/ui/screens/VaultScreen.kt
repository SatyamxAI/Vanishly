package com.example.ui.screens

import android.net.Uri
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.VaultEntity
import com.example.ui.MainUiState
import com.example.ui.components.EmptyStateView
import com.example.ui.components.LocalBottomOverlayClearance
import com.example.ui.components.MediaPreviewDialog
import com.example.ui.components.PreviewPayload
import com.example.ui.components.StatusPill
import com.example.util.Formatters
import com.example.util.LocalAsyncImage
import com.example.util.ShareHelper
import java.io.File

private enum class SavedFilter(val label: String) {
    ALL("All"),
    IMAGES("Images"),
    VIDEOS("Videos"),
    GALLERY("Gallery")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultScreen(
    state: MainUiState,
    onToggleFavourite: (VaultEntity) -> Unit,
    onSaveToGallery: (VaultEntity) -> Unit,
    onDeleteSavedItem: (VaultEntity) -> Unit,
    onDeleteSavedItems: (List<VaultEntity>) -> Unit,
    modifier: Modifier = Modifier,
    embeddedInUnified: Boolean = false
) {
    val context = LocalContext.current
    val bottomClearance = LocalBottomOverlayClearance.current
    var activeFilter by remember { mutableStateOf(SavedFilter.ALL) }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var selectedDetailItem by remember { mutableStateOf<VaultEntity?>(null) }
    var previewItem by remember { mutableStateOf<VaultEntity?>(null) }
    var pendingDeleteItem by remember { mutableStateOf<VaultEntity?>(null) }
    var showBulkDeleteConfirm by remember { mutableStateOf(false) }

    val imageCount = remember(state.vaultItems) { state.vaultItems.count { !it.isVideo } }
    val videoCount = remember(state.vaultItems) { state.vaultItems.count { it.isVideo } }
    val galleryCount = remember(state.vaultItems) { state.vaultItems.count { it.isPermanent } }

    val filtered = remember(state.vaultItems, activeFilter) {
        when (activeFilter) {
            SavedFilter.ALL -> state.vaultItems
            SavedFilter.IMAGES -> state.vaultItems.filter { !it.isVideo }
            SavedFilter.VIDEOS -> state.vaultItems.filter { it.isVideo }
            SavedFilter.GALLERY -> state.vaultItems.filter { it.isPermanent }
        }
    }

    // Drop stale selection IDs if items were removed externally
    val activeSelectedIds = remember(selectedIds, state.vaultItems) {
        val valid = state.vaultItems.map { it.id }.toSet()
        selectedIds.intersect(valid)
    }
    val selectionMode = activeSelectedIds.isNotEmpty()

    // Keep detail sheet synced with live Room updates
    val liveDetailItem = selectedDetailItem?.let { current ->
        state.vaultItems.find { it.id == current.id }
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = if (selectionMode) bottomClearance + 78.dp else bottomClearance
            ),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!embeddedInUnified) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp, bottom = 2.dp)
                    ) {
                        Text(
                            text = "Saved",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${state.vaultItems.size} saved statuses",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Compact Filter Chips + Select All toggle (no heavy hero card!)
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SavedFilter.entries.forEach { filter ->
                            val count = when (filter) {
                                SavedFilter.ALL -> state.vaultItems.size
                                SavedFilter.IMAGES -> imageCount
                                SavedFilter.VIDEOS -> videoCount
                                SavedFilter.GALLERY -> galleryCount
                            }
                            FilterChip(
                                selected = activeFilter == filter,
                                onClick = { activeFilter = filter },
                                label = { Text("${filter.label} ($count)") },
                                modifier = Modifier.testTag("saved_filter_${filter.name.lowercase()}")
                            )
                        }
                    }

                    if (filtered.isNotEmpty()) {
                        val allSelected = filtered.all { it.id in activeSelectedIds }
                        IconButton(
                            onClick = {
                                selectedIds = if (allSelected) {
                                    emptySet()
                                } else {
                                    filtered.map { it.id }.toSet()
                                }
                            },
                            modifier = Modifier.testTag("saved_select_all_button")
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_select_all),
                                contentDescription = if (allSelected) "Clear selection" else "Select all saved statuses",
                                tint = if (allSelected || selectionMode) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    EmptyStateView(
                        iconRes = R.drawable.ic_download,
                        title = if (state.vaultItems.isEmpty()) "No saved statuses yet" else "No matching saved statuses",
                        subtitle = if (state.vaultItems.isEmpty()) {
                            "Statuses you save from the Statuses tab will show up here for easy viewing, sharing, and gallery export."
                        } else {
                            "Try switching filter chips above to see other saved statuses."
                        }
                    )
                }
            } else {
                items(items = filtered, key = { it.id }) { item ->
                    val isSelected = item.id in activeSelectedIds
                    SavedGalleryTile(
                        item = item,
                        isSelected = isSelected,
                        onToggleSelect = {
                            selectedIds = if (isSelected) {
                                activeSelectedIds - item.id
                            } else {
                                activeSelectedIds + item.id
                            }
                        },
                        onClick = {
                            if (selectionMode) {
                                selectedIds = if (isSelected) {
                                    activeSelectedIds - item.id
                                } else {
                                    activeSelectedIds + item.id
                                }
                            } else {
                                selectedDetailItem = item
                            }
                        }
                    )
                }
            }

            item(span = { GridItemSpan(maxLineSpan) }) {
                Spacer(Modifier.height(8.dp))
            }
        }

        // Multi-select Remove bar floating cleanly above the nav dock
        AnimatedVisibility(
            visible = selectionMode,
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
                    Text(
                        text = "${activeSelectedIds.size} selected",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = { selectedIds = emptySet() },
                            modifier = Modifier.testTag("saved_clear_selection_button")
                        ) {
                            Text("Clear")
                        }
                        Button(
                            onClick = { showBulkDeleteConfirm = true },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("saved_remove_selected_button")
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_delete_outline),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Remove")
                        }
                    }
                }
            }
        }
    }

    // Tap-to-open Detail Bottom Sheet
    liveDetailItem?.let { item ->
        SavedDetailSheet(
            item = item,
            onDismiss = { selectedDetailItem = null },
            onOpenFullscreen = {
                previewItem = item
                selectedDetailItem = null
            },
            onToggleFavourite = { onToggleFavourite(item) },
            onSaveToGallery = { onSaveToGallery(item) },
            onShare = {
                val path = item.localFilePath
                if (path != null && File(path).exists()) {
                    ShareHelper.shareVaultFile(context, path, item.mimeType)
                } else if (item.galleryUri != null) {
                    ShareHelper.shareUri(context, Uri.parse(item.galleryUri), item.mimeType)
                }
            },
            onDelete = {
                pendingDeleteItem = item
                selectedDetailItem = null
            }
        )
    }

    previewItem?.let { item ->
        val uri = when {
            item.localFilePath != null && File(item.localFilePath).exists() -> Uri.fromFile(File(item.localFilePath))
            item.galleryUri != null -> Uri.parse(item.galleryUri)
            else -> null
        }
        if (uri != null) {
            MediaPreviewDialog(
                payload = PreviewPayload(
                    uri = uri,
                    title = item.displayName,
                    subtitle = "${if (item.isVideo) "VIDEO" else "IMAGE"} · ${Formatters.formatBytes(item.sizeBytes)} · ${item.sourceApp}",
                    mimeType = item.mimeType,
                    isVideo = item.isVideo,
                    isImage = !item.isVideo,
                    canDelete = true
                ),
                onDismiss = { previewItem = null },
                onShare = {
                    val path = item.localFilePath
                    if (path != null && File(path).exists()) {
                        ShareHelper.shareVaultFile(context, path, item.mimeType)
                    } else if (item.galleryUri != null) {
                        ShareHelper.shareUri(context, Uri.parse(item.galleryUri), item.mimeType)
                    }
                },
                onDelete = {
                    pendingDeleteItem = item
                    previewItem = null
                }
            )
        }
    }

    pendingDeleteItem?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingDeleteItem = null },
            title = { Text("Remove saved status?") },
            text = {
                Text(
                    if (item.isPermanent) {
                        "This removes the copy from Vanishly's Saved list. Your Gallery copy and original WhatsApp status will stay safe."
                    } else {
                        "This deletes Vanishly's saved copy of ${item.displayName}. Your original WhatsApp status is never touched."
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteSavedItem(item)
                        selectedIds = selectedIds - item.id
                        pendingDeleteItem = null
                    },
                    modifier = Modifier.testTag("saved_confirm_delete_button")
                ) {
                    Text("Remove", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteItem = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showBulkDeleteConfirm && activeSelectedIds.isNotEmpty()) {
        val targets = state.vaultItems.filter { it.id in activeSelectedIds }
        AlertDialog(
            onDismissRequest = { showBulkDeleteConfirm = false },
            title = { Text("Remove ${targets.size} saved status(es)?") },
            text = {
                Text("Vanishly will remove the selected saved copies. Original WhatsApp statuses and already-exported Gallery copies are never touched.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteSavedItems(targets)
                        selectedIds = emptySet()
                        showBulkDeleteConfirm = false
                    },
                    modifier = Modifier.testTag("saved_confirm_bulk_delete_button")
                ) {
                    Text("Remove", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showBulkDeleteConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SavedGalleryTile(
    item: VaultEntity,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onClick: () -> Unit
) {
    val modelUri: Uri? = remember(item.localFilePath, item.galleryUri) {
        when {
            item.localFilePath != null && File(item.localFilePath).exists() -> Uri.fromFile(File(item.localFilePath))
            item.galleryUri != null -> Uri.parse(item.galleryUri)
            else -> null
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.86f)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onToggleSelect
            )
            .testTag("saved_tile_${item.id}"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            width = if (isSelected) 2.5.dp else 1.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent
        )
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (modelUri != null) {
                LocalAsyncImage(
                    uri = modelUri,
                    contentDescription = item.displayName,
                    isVideo = item.isVideo,
                    targetPx = 360,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Bottom scrim for crisp metadata
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))
                        )
                    )
            )

            // Top-left type / gallery badge
            StatusPill(
                text = when {
                    item.isPermanent -> "Gallery"
                    item.isVideo -> "VIDEO"
                    else -> "IMAGE"
                },
                containerColor = if (item.isPermanent) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.92f)
                } else {
                    Color.Black.copy(alpha = 0.62f)
                },
                contentColor = if (item.isPermanent) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    Color.White
                },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
            )

            // Top-right selection checkbox (48dp touch target)
            IconButton(
                onClick = onToggleSelect,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .testTag("saved_select_${item.id}")
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = if (isSelected) 0.75f else 0.45f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Deselect saved status",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        Icon(
                            painter = painterResource(R.drawable.ic_radio_unchecked),
                            contentDescription = "Select saved status",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            if (item.isVideo) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .align(Alignment.Center)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.56f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Video status",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = Formatters.formatBytes(item.sizeBytes),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White
                )
                if (item.isFavourite) {
                    Icon(
                        imageVector = Icons.Rounded.Favorite,
                        contentDescription = "Favourite",
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(15.dp)
                    )
                } else {
                    Text(
                        text = item.sourceApp,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                        color = Color.White.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SavedDetailSheet(
    item: VaultEntity,
    onDismiss: () -> Unit,
    onOpenFullscreen: () -> Unit,
    onToggleFavourite: () -> Unit,
    onSaveToGallery: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val modelUri: Uri? = remember(item.localFilePath, item.galleryUri) {
        when {
            item.localFilePath != null && File(item.localFilePath).exists() -> Uri.fromFile(File(item.localFilePath))
            item.galleryUri != null -> Uri.parse(item.galleryUri)
            else -> null
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable(onClick = onOpenFullscreen),
                contentAlignment = Alignment.Center
            ) {
                if (modelUri != null) {
                    LocalAsyncImage(
                        uri = modelUri,
                        contentDescription = item.displayName,
                        isVideo = item.isVideo,
                        targetPx = 640,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                if (item.isVideo) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.6f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Open fullscreen",
                            tint = Color.White,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
                StatusPill(
                    text = "Tap to view",
                    containerColor = Color.Black.copy(alpha = 0.6f),
                    contentColor = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${Formatters.formatBytes(item.sizeBytes)} · ${item.sourceApp} · ${Formatters.formatDateTime(item.savedAtMillis)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!item.isPermanent) {
                Button(
                    onClick = onSaveToGallery,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("saved_save_gallery_${item.id}")
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_perm_media),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Save to Gallery")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onToggleFavourite,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("saved_fav_${item.id}")
                ) {
                    Icon(
                        imageVector = if (item.isFavourite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = null,
                        tint = if (item.isFavourite) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (item.isFavourite) "Favourited" else "Favourite", maxLines = 1)
                }

                OutlinedButton(
                    onClick = onShare,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("saved_share_${item.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Share", maxLines = 1)
                }
            }

            TextButton(
                onClick = onDelete,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("saved_delete_${item.id}")
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_delete_outline),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("Remove", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
