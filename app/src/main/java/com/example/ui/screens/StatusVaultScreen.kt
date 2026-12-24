package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.VaultEntity
import com.example.data.model.MediaSource
import com.example.data.model.StatusItem
import com.example.ui.MainUiState
import com.example.ui.StatusMediaFilter

enum class StatusVaultSection {
    LIVE,
    SAVED
}

/**
 * Simple, unified Status Saver screen with two clean tabs: Statuses (All/Images/Videos) and Saved.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatusVaultScreen(
    state: MainUiState,
    activeSection: StatusVaultSection,
    isCurrentlyVisible: Boolean,
    onSelectSection: (StatusVaultSection) -> Unit,
    onRefreshStatuses: () -> Unit,
    onGrantSource: (MediaSource) -> Unit,
    onSelectMediaFilter: (StatusMediaFilter) -> Unit,
    onSaveStatus: (StatusItem) -> Unit,
    onToggleSelectStatus: (String) -> Unit,
    onClearStatusSelection: () -> Unit,
    onSaveSelected: () -> Unit,
    onToggleStatusFavourite: (StatusItem) -> Unit,
    onClearExpiredHistory: () -> Unit,
    onToggleAutoCatch: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    onToggleSavedFavourite: (VaultEntity) -> Unit,
    onSaveToGallery: (VaultEntity) -> Unit,
    onDeleteSavedItem: (VaultEntity) -> Unit,
    onDeleteSavedItems: (List<VaultEntity>) -> Unit,
    modifier: Modifier = Modifier
) {
    var showHistorySheet by remember { mutableStateOf(false) }

    // Lazily load live statuses only when the user actually navigates to this tab
    LaunchedEffect(isCurrentlyVisible, activeSection, state.grantedFolders.isNotEmpty()) {
        if (isCurrentlyVisible && activeSection == StatusVaultSection.LIVE &&
            state.grantedFolders.isNotEmpty() && !state.status.hasLoadedOnce
        ) {
            onRefreshStatuses()
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Clean Top Bar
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
                    text = if (activeSection == StatusVaultSection.LIVE) {
                        val count = state.status.statuses.size
                        if (count > 0) "$count statuses available" else "WhatsApp & WA Business"
                    } else {
                        "${state.vaultItems.size} saved"
                    },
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
                        contentDescription = "Save history",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(22.dp)
                    )
                }
                if (activeSection == StatusVaultSection.LIVE) {
                    IconButton(
                        onClick = onRefreshStatuses,
                        enabled = !state.status.isLoading,
                        modifier = Modifier.testTag("status_refresh_button")
                    ) {
                        if (state.status.isLoading) {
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
        }

        // Section switcher: Statuses vs Saved
        PrimaryTabRow(
            selectedTabIndex = activeSection.ordinal,
            containerColor = Color.Transparent
        ) {
            Tab(
                selected = activeSection == StatusVaultSection.LIVE,
                onClick = { onSelectSection(StatusVaultSection.LIVE) },
                text = {
                    val count = state.status.statuses.size
                    Text(
                        if (count > 0) "Statuses ($count)" else "Statuses",
                        maxLines = 1
                    )
                },
                modifier = Modifier.testTag("unified_tab_statuses")
            )
            Tab(
                selected = activeSection == StatusVaultSection.SAVED,
                onClick = { onSelectSection(StatusVaultSection.SAVED) },
                text = {
                    Text(
                        "Saved (${state.vaultItems.size})",
                        maxLines = 1
                    )
                },
                modifier = Modifier.testTag("unified_tab_saved")
            )
        }

        Box(modifier = Modifier.weight(1f)) {
            when (activeSection) {
                StatusVaultSection.LIVE -> StatusScreen(
                    state = state,
                    onRefreshStatuses = onRefreshStatuses,
                    onGrantSource = onGrantSource,
                    onSelectFilter = onSelectMediaFilter,
                    onSaveStatus = onSaveStatus,
                    onToggleSelectStatus = onToggleSelectStatus,
                    onClearSelection = onClearStatusSelection,
                    onSaveSelected = onSaveSelected,
                    onToggleFavourite = onToggleStatusFavourite,
                    onClearExpiredHistory = onClearExpiredHistory,
                    onToggleAutoCatch = onToggleAutoCatch,
                    onOpenSettings = onOpenSettings,
                    embeddedInUnified = true
                )
                StatusVaultSection.SAVED -> VaultScreen(
                    state = state,
                    onToggleFavourite = onToggleSavedFavourite,
                    onSaveToGallery = onSaveToGallery,
                    onDeleteSavedItem = onDeleteSavedItem,
                    onDeleteSavedItems = onDeleteSavedItems,
                    embeddedInUnified = true
                )
            }
        }
    }

    if (showHistorySheet) {
        DownloadHistorySheet(
            history = state.vaultHistory,
            onClearExpired = onClearExpiredHistory,
            onDismiss = { showHistorySheet = false }
        )
    }
}
