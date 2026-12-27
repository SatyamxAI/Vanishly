package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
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
 * Simple, minimalist Status Saver screen with underline tabs (Statuses | Saved)
 * and a compact top-bar Auto Catch quick-toggle button (zero wasted vertical space).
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
    onToggleAutoCatch: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    onSaveToGallery: (VaultEntity) -> Unit,
    onDeleteSavedItem: (VaultEntity) -> Unit,
    onDeleteSavedItems: (List<VaultEntity>) -> Unit,
    modifier: Modifier = Modifier
) {
    var showAutoCatchSheet by remember { mutableStateOf(false) }

    // Lazily load live statuses only when the user actually navigates to this tab
    LaunchedEffect(isCurrentlyVisible, activeSection, state.grantedFolders.isNotEmpty()) {
        if (isCurrentlyVisible && activeSection == StatusVaultSection.LIVE &&
            state.grantedFolders.isNotEmpty() && !state.status.hasLoadedOnce
        ) {
            onRefreshStatuses()
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Minimal Top Bar with compact Auto Catch badge button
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
                        if (count > 0) "$count statuses available" else "Recent statuses"
                    } else {
                        "${state.vaultItems.size} saved"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Clean borderless Auto Catch icon button with subtle emerald active dot
                Box {
                    IconButton(
                        onClick = { showAutoCatchSheet = true },
                        modifier = Modifier.testTag("status_auto_catch_chip")
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_auto_awesome),
                            contentDescription = if (state.settings.autoCatchEnabled) "Auto Catch ON" else "Auto Catch",
                            tint = if (state.settings.autoCatchEnabled) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    if (state.settings.autoCatchEnabled) {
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
                                painter = painterResource(R.drawable.ic_refresh),
                                contentDescription = "Refresh statuses",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        }

        // Clean underline PrimaryTabRow: Statuses | Saved
        val liveCount = state.status.statuses.size
        val savedCount = state.vaultItems.size
        val selectedIndex = if (activeSection == StatusVaultSection.LIVE) 0 else 1

        PrimaryTabRow(
            selectedTabIndex = selectedIndex,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.primary
        ) {
            Tab(
                selected = selectedIndex == 0,
                onClick = { onSelectSection(StatusVaultSection.LIVE) },
                modifier = Modifier.testTag("unified_tab_statuses"),
                text = {
                    Text(
                        text = if (liveCount > 0) "Statuses ($liveCount)" else "Statuses",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = if (selectedIndex == 0) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        color = if (selectedIndex == 0) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1
                    )
                }
            )
            Tab(
                selected = selectedIndex == 1,
                onClick = { onSelectSection(StatusVaultSection.SAVED) },
                modifier = Modifier.testTag("unified_tab_saved"),
                text = {
                    Text(
                        text = "Saved ($savedCount)",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = if (selectedIndex == 1) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        color = if (selectedIndex == 1) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1
                    )
                }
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
                    embeddedInUnified = true
                )
                StatusVaultSection.SAVED -> VaultScreen(
                    state = state,
                    onSaveToGallery = onSaveToGallery,
                    onDeleteSavedItem = onDeleteSavedItem,
                    onDeleteSavedItems = onDeleteSavedItems,
                    embeddedInUnified = true
                )
            }
        }
    }

    if (showAutoCatchSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showAutoCatchSheet = false },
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Auto Catch",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (state.settings.autoCatchEnabled && state.grantedFolders.isEmpty()) {
                                "Folder access needed to start"
                            } else {
                                "${state.settings.autoCatchTotalSaved} status(es) auto-saved"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (state.settings.autoCatchEnabled && state.grantedFolders.isEmpty()) {
                                MaterialTheme.colorScheme.tertiary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    Switch(
                        checked = state.settings.autoCatchEnabled,
                        onCheckedChange = onToggleAutoCatch,
                        modifier = Modifier.testTag("status_auto_catch_switch")
                    )
                }

                Text(
                    text = "Automatically keeps a copy of newly viewed statuses in Status Saver › Saved.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedButton(
                    onClick = {
                        showAutoCatchSheet = false
                        onOpenSettings()
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("status_auto_catch_settings_button")
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_tune),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "  More Auto Catch Settings",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}
