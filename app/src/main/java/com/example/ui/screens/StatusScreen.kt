package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.example.data.local.VaultEntity
import com.example.data.model.MediaSource
import com.example.data.model.StatusItem
import com.example.ui.MainUiState
import com.example.ui.StatusMediaFilter
import com.example.ui.components.EmptyStateView
import com.example.ui.components.FolderAccessPromptCard
import com.example.ui.components.LocalBottomOverlayClearance
import com.example.ui.components.MediaPreviewDialog
import com.example.ui.components.PreviewPayload
import com.example.ui.components.StatusPill
import com.example.ui.components.VanishlyCard
import com.example.util.Formatters
import com.example.util.LocalAsyncImage
import com.example.util.ShareHelper

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatusScreen(
    state: MainUiState,
    onRefreshStatuses: () -> Unit,
    onGrantSource: (MediaSource) -> Unit,
    onSelectFilter: (StatusMediaFilter) -> Unit,
    onSaveStatus: (StatusItem) -> Unit,
    onToggleSelectStatus: (String) -> Unit,
    onClearSelection: () -> Unit,
    onSaveSelected: () -> Unit,
    onToggleFavourite: (StatusItem) -> Unit,
    onClearExpiredHistory: () -> Unit,
    onToggleAutoCatch: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    embeddedInUnified: Boolean = false
) {
    val context = LocalContext.current
    val bottomClearance = LocalBottomOverlayClearance.current
    val statusState = state.status
    val visible = statusState.visibleStatuses
    val savedKeys = state.savedSourceKeys
    val favKeys = state.favouriteSourceKeys

    var previewItem by remember { mutableStateOf<StatusItem?>(null) }
    var showHistorySheet by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!embeddedInUnified && state.grantedFolders.isNotEmpty()) {
            onRefreshStatuses()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar (hidden when embedded in unified Status & Vault screen)
            if (!embeddedInUnified) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Status Saver",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "WhatsApp & WA Business",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { showHistorySheet = true },
                            modifier = Modifier.testTag("status_history_button")
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_history),
                                contentDescription = "Download history",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        IconButton(
                            onClick = onRefreshStatuses,
                            enabled = !statusState.isLoading,
                            modifier = Modifier.testTag("status_refresh_button")
                        ) {
                            if (statusState.isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = "Refresh statuses",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            } else {
                Spacer(Modifier.height(10.dp))
            }

            // Sleek compact single-line Auto Catch bar (~52.dp height)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                shape = RoundedCornerShape(16.dp),
                color = if (state.settings.autoCatchEnabled) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainer
                },
                border = BorderStroke(
                    1.dp,
                    if (state.settings.autoCatchEnabled) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.42f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    }
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .padding(start = 12.dp, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_auto_awesome),
                        contentDescription = null,
                        tint = if (state.settings.autoCatchEnabled) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Auto Catch",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                    StatusPill(
                        text = if (state.settings.autoCatchEnabled) "ON" else "OFF",
                        containerColor = if (state.settings.autoCatchEnabled) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        },
                        contentColor = if (state.settings.autoCatchEnabled) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    Text(
                        text = if (state.settings.autoCatchEnabled && state.grantedFolders.isEmpty()) {
                            "· Access needed"
                        } else {
                            "· ${state.settings.autoCatchTotalSaved} saved"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (state.settings.autoCatchEnabled && state.grantedFolders.isEmpty()) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = state.settings.autoCatchEnabled,
                        onCheckedChange = onToggleAutoCatch,
                        modifier = Modifier.testTag("status_auto_catch_switch")
                    )
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("status_auto_catch_settings_button")
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_tune),
                            contentDescription = "Auto Catch settings",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            // All / Images / Videos switcher (All selected by default so every status is shown)
            val allCount = statusState.statuses.size
            val imgCount = statusState.statuses.count { !it.isVideo }
            val vidCount = statusState.statuses.count { it.isVideo }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                androidx.compose.material3.FilterChip(
                    selected = statusState.selectedFilter == StatusMediaFilter.ALL,
                    onClick = { onSelectFilter(StatusMediaFilter.ALL) },
                    label = { Text("All ($allCount)") },
                    modifier = Modifier.testTag("status_tab_all")
                )
                androidx.compose.material3.FilterChip(
                    selected = statusState.selectedFilter == StatusMediaFilter.IMAGES,
                    onClick = { onSelectFilter(StatusMediaFilter.IMAGES) },
                    label = { Text("Images ($imgCount)") },
                    modifier = Modifier.testTag("status_tab_images")
                )
                androidx.compose.material3.FilterChip(
                    selected = statusState.selectedFilter == StatusMediaFilter.VIDEOS,
                    onClick = { onSelectFilter(StatusMediaFilter.VIDEOS) },
                    label = { Text("Videos ($vidCount)") },
                    modifier = Modifier.testTag("status_tab_videos")
                )
            }

            if (state.grantedFolders.isEmpty()) {
                Box(modifier = Modifier.padding(16.dp)) {
                    FolderAccessPromptCard(
                        title = "Enable Status Access",
                        description = "View statuses inside WhatsApp first, then grant access to Android/media/com.whatsapp/WhatsApp (or WhatsApp Business). Vanishly detects accessible .Statuses only when you open this screen.",
                        onGrantSource = onGrantSource
                    )
                }
            } else if (visible.isEmpty() && !statusState.isLoading) {
                EmptyStateView(
                    iconRes = when (statusState.selectedFilter) {
                        StatusMediaFilter.VIDEOS -> R.drawable.ic_video_library
                        else -> R.drawable.ic_image
                    },
                    title = when (statusState.selectedFilter) {
                        StatusMediaFilter.VIDEOS -> "No video statuses found"
                        StatusMediaFilter.IMAGES -> "No image statuses found"
                        StatusMediaFilter.ALL -> "No statuses found"
                    },
                    subtitle = "Open WhatsApp and view a status first, or verify your selected folder contains the .Statuses folder. Refresh to check again.",
                    actionLabel = "Refresh",
                    onAction = onRefreshStatuses
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 156.dp),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 12.dp,
                        bottom = if (statusState.selectedKeys.isNotEmpty()) bottomClearance + 80.dp else bottomClearance
                    ),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(
                        items = visible,
                        key = { it.sourceKey }
                    ) { status ->
                        StatusGridCard(
                            status = status,
                            isSaved = status.sourceKey in savedKeys,
                            isFavourite = status.sourceKey in favKeys,
                            isSelected = status.sourceKey in statusState.selectedKeys,
                            onPreview = { previewItem = status },
                            onSave = { onSaveStatus(status) },
                            onToggleSelect = { onToggleSelectStatus(status.sourceKey) },
                            onToggleFavourite = { onToggleFavourite(status) },
                            onShare = { ShareHelper.shareUri(context, status.uri, status.mimeType) }
                        )
                    }
                }
            }
        }

        // Multi-save bottom action bar floating cleanly above the independent nav dock
        AnimatedVisibility(
            visible = statusState.selectedKeys.isNotEmpty(),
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
                        text = "${statusState.selectedKeys.size} selected",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = onClearSelection,
                            modifier = Modifier.testTag("status_clear_selection_button")
                        ) {
                            Text("Clear")
                        }
                        Button(
                            onClick = onSaveSelected,
                            enabled = !statusState.isSaving,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("status_save_selected_button")
                        ) {
                            if (statusState.isSaving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Icon(
                                    painter = painterResource(R.drawable.ic_download),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Save All")
                            }
                        }
                    }
                }
            }
        }
    }

    previewItem?.let { item ->
        MediaPreviewDialog(
            payload = PreviewPayload(
                uri = item.uri,
                title = item.name,
                subtitle = "${if (item.isVideo) "VIDEO" else "IMAGE"} · ${Formatters.formatBytes(item.sizeBytes)} · ${item.source.label}",
                mimeType = item.mimeType,
                isVideo = item.isVideo,
                isImage = !item.isVideo,
                canSave = true
            ),
            onDismiss = { previewItem = null },
            onShare = { ShareHelper.shareUri(context, item.uri, item.mimeType) },
            onSave = {
                onSaveStatus(item)
                previewItem = null
            }
        )
    }

    if (showHistorySheet) {
        DownloadHistorySheet(
            history = state.vaultHistory,
            onClearExpired = onClearExpiredHistory,
            onDismiss = { showHistorySheet = false }
        )
    }
}

@Composable
private fun StatusGridCard(
    status: StatusItem,
    isSaved: Boolean,
    isFavourite: Boolean,
    isSelected: Boolean,
    onPreview: () -> Unit,
    onSave: () -> Unit,
    onToggleSelect: () -> Unit,
    onToggleFavourite: () -> Unit,
    onShare: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPreview),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.92f)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                LocalAsyncImage(
                    uri = status.uri,
                    contentDescription = status.name,
                    isVideo = status.isVideo,
                    targetPx = 320,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .align(Alignment.TopCenter),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(
                        text = if (status.isVideo) "VIDEO" else "IMAGE",
                        containerColor = Color.Black.copy(alpha = 0.62f),
                        contentColor = Color.White
                    )
                    IconButton(
                        onClick = onToggleSelect,
                        modifier = Modifier.testTag("status_select_${status.name}")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.5f)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Deselect status",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            } else {
                                Icon(
                                    painter = painterResource(R.drawable.ic_radio_unchecked),
                                    contentDescription = "Select status",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                if (status.isVideo) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .align(Alignment.Center)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.58f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Play video preview",
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                StatusPill(
                    text = Formatters.formatBytes(status.sizeBytes),
                    containerColor = Color.Black.copy(alpha = 0.62f),
                    contentColor = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onToggleFavourite,
                    modifier = Modifier.testTag("status_fav_${status.name}")
                ) {
                    Icon(
                        imageVector = if (isFavourite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = if (isFavourite) "Remove favourite" else "Favourite status",
                        tint = if (isFavourite) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onShare,
                    modifier = Modifier.testTag("status_share_${status.name}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = "Share status",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onSave,
                    modifier = Modifier.testTag("status_save_${status.name}")
                ) {
                    if (isSaved) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Saved",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        Icon(
                            painter = painterResource(R.drawable.ic_download),
                            contentDescription = "Save status",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DownloadHistorySheet(
    history: List<VaultEntity>,
    onClearExpired: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Download History",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (history.any { it.isExpiredRemoved }) {
                    TextButton(onClick = onClearExpired) {
                        Text("Clear expired")
                    }
                }
            }

            if (history.isEmpty()) {
                Text(
                    text = "Statuses you save will appear here with their status and date.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(history, key = { it.id }) { item ->
                        VanishlyCard(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${Formatters.formatBytes(item.sizeBytes)} · ${Formatters.formatDateTime(item.savedAtMillis)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusPill(
                                    text = when {
                                        item.isPermanent -> "Gallery"
                                        item.isExpiredRemoved -> "Removed"
                                        item.isFavourite -> "Favourite"
                                        else -> "Saved"
                                    },
                                    containerColor = when {
                                        item.isPermanent -> MaterialTheme.colorScheme.primaryContainer
                                        item.isExpiredRemoved -> MaterialTheme.colorScheme.surfaceContainerHighest
                                        item.isFavourite -> MaterialTheme.colorScheme.tertiaryContainer
                                        else -> MaterialTheme.colorScheme.secondaryContainer
                                    },
                                    contentColor = when {
                                        item.isPermanent -> MaterialTheme.colorScheme.onPrimaryContainer
                                        item.isExpiredRemoved -> MaterialTheme.colorScheme.onSurfaceVariant
                                        item.isFavourite -> MaterialTheme.colorScheme.onTertiaryContainer
                                        else -> MaterialTheme.colorScheme.onSecondaryContainer
                                    }
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
