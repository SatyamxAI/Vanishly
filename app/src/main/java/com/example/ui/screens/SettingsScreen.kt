package com.example.ui.screens

import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.model.MediaSource
import com.example.data.model.ThemeMode
import com.example.data.scanner.SafScanner
import com.example.ui.MainUiState
import com.example.ui.components.LocalBottomOverlayClearance
import com.example.ui.components.StatusPill
import com.example.ui.components.VanishlyCard
import com.example.ui.components.VanishlyMarkImage
import com.example.util.DeveloperInfo
import com.example.util.Formatters
import com.example.util.LocalThumbnailLoader
import com.example.util.UpdateCheckResult
import com.example.util.UpdateChecker
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    state: MainUiState,
    onSetThemeMode: (ThemeMode) -> Unit,
    onToggleAutoCatch: (Boolean) -> Unit,
    onToggleAutoCatchImages: (Boolean) -> Unit,
    onToggleAutoCatchVideos: (Boolean) -> Unit,
    onToggleAutoCatchNotifications: (Boolean) -> Unit,
    onPickSaveFolder: () -> Unit,
    onResetSaveFolder: () -> Unit,
    onClearCache: () -> Unit,
    onRefreshCacheSize: () -> Unit,
    onGrantSource: (MediaSource) -> Unit,
    onRemoveSource: (MediaSource) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showSupportDialog by remember { mutableStateOf(false) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var updateResult by remember { mutableStateOf<UpdateCheckResult?>(null) }
    val bottomClearance = LocalBottomOverlayClearance.current

    LaunchedEffect(Unit) {
        onRefreshCacheSize()
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = bottomClearance),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(modifier = Modifier.padding(top = 4.dp)) {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Open Source · Zero tracking · Local-first",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Appearance
        item {
            SectionLabel("Appearance")
            Spacer(Modifier.height(6.dp))
            VanishlyCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SettingsRowHeader(
                        iconRes = R.drawable.ic_dark_mode,
                        title = "Theme",
                        subtitle = "Dark charcoal, pure black AMOLED, Light, or System"
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = state.settings.themeMode == mode,
                                onClick = { onSetThemeMode(mode) },
                                label = {
                                    Text(
                                        mode.label,
                                        maxLines = 1,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_theme_${mode.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        }

        // Status Saver
        item {
            SectionLabel("Status Saver")
            Spacer(Modifier.height(6.dp))
            VanishlyCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onPickSaveFolder)
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .testTag("settings_save_location_row"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_save_alt),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Default Save Location",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = state.settings.customSaveTreeUri?.let {
                                SafScanner.friendlyFolderLabel(Uri.parse(it))
                            } ?: "Saved inside Vanishly (export to Gallery anytime)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (state.settings.customSaveTreeUri != null) {
                        TextButton(
                            onClick = onResetSaveFolder,
                            modifier = Modifier.testTag("settings_reset_save_location_button")
                        ) {
                            Text("Reset")
                        }
                    }
                }
            }
        }

        // Auto Catch Settings
        item {
            SectionLabel("Auto Catch")
            Spacer(Modifier.height(6.dp))
            VanishlyCard {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingsToggleRow(
                        title = "Auto Catch",
                        subtitle = "Automatically save new accessible WhatsApp statuses",
                        checked = state.settings.autoCatchEnabled,
                        onCheckedChange = onToggleAutoCatch,
                        testTag = "settings_auto_catch_switch"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsToggleRow(
                        title = "Automatically save images",
                        subtitle = "Catch new image statuses",
                        checked = state.settings.autoCatchImages,
                        onCheckedChange = onToggleAutoCatchImages,
                        testTag = "settings_auto_catch_images_switch"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsToggleRow(
                        title = "Automatically save videos",
                        subtitle = "Catch new video statuses",
                        checked = state.settings.autoCatchVideos,
                        onCheckedChange = onToggleAutoCatchVideos,
                        testTag = "settings_auto_catch_videos_switch"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsToggleRow(
                        title = "Auto Catch notifications",
                        subtitle = "Notify once when new statuses are saved",
                        checked = state.settings.autoCatchNotifications,
                        onCheckedChange = onToggleAutoCatchNotifications,
                        testTag = "settings_auto_catch_notifications_switch"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Save destination: Status Saver › Saved",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Last successful scan: ${Formatters.formatDateTime(state.settings.autoCatchLastScanMillis)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Total automatically saved: ${state.settings.autoCatchTotalSaved} status(es)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // Storage & Permissions
        item {
            SectionLabel("Storage & Permissions")
            Spacer(Modifier.height(6.dp))
            VanishlyCard {
                Column(modifier = Modifier.fillMaxWidth()) {
                    MediaSource.entries.forEachIndexed { idx, source ->
                        if (idx > 0) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                        val granted = state.grantedFolders.find { it.source == source }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onGrantSource(source) }
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                .testTag("settings_folder_${source.name.lowercase()}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_folder_open),
                                contentDescription = null,
                                tint = if (granted != null) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = source.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = granted?.displayLabel ?: "Not connected · Tap to grant",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (granted != null) {
                                IconButton(
                                    onClick = { onRemoveSource(source) },
                                    modifier = Modifier.testTag("settings_remove_${source.name.lowercase()}")
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_delete_outline),
                                        contentDescription = "Remove ${source.label} access",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                LocalThumbnailLoader.clearMemoryCache()
                                onClearCache()
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .testTag("settings_clear_cache_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_cleaning),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Clear App Cache",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Thumbnail & temp share cache: ${Formatters.formatBytes(state.appCacheBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "Clear",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // Support & Creator
        item {
            SectionLabel("Support & Creator")
            Spacer(Modifier.height(6.dp))
            VanishlyCard {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .testTag("settings_creator_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Made with ❤️ by ${DeveloperInfo.DEVELOPER_NAME}", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Open Source · Built for speed and privacy",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showSupportDialog = true }
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .testTag("settings_support_developer_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FavoriteBorder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Support Developer", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "UPI or Ko-fi",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (!DeveloperInfo.sendBugReport(context)) {
                                    onShowMessage("No email app found. Contact ${DeveloperInfo.SUPPORT_EMAIL}")
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .testTag("settings_report_bug_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_bug_report),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Report a Bug", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Send feedback with device & app info",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Updates, Privacy & About
        item {
            SectionLabel("Information")
            Spacer(Modifier.height(6.dp))
            VanishlyCard {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !isCheckingUpdate) {
                                isCheckingUpdate = true
                                scope.launch {
                                    val result = UpdateChecker.checkLatestRelease(BuildConfig.VERSION_NAME)
                                    isCheckingUpdate = false
                                    updateResult = result
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .testTag("settings_check_update_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_update),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Check for Updates", style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (isCheckingUpdate) {
                                    "Checking GitHub Releases..."
                                } else {
                                    "Current version: v${BuildConfig.VERSION_NAME}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isCheckingUpdate) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showPrivacyDialog = true }
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .testTag("settings_privacy_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_privacy),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Privacy Policy", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Local-first · No tracking · On-demand update check only",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showAboutDialog = true }
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .testTag("settings_about_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("About Vanishly", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "v${BuildConfig.VERSION_NAME} · Open Source · Made with ❤️ by ${DeveloperInfo.DEVELOPER_NAME}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    // Support Developer Dialog (UPI + Copy + Ko-fi)
    if (showSupportDialog) {
        AlertDialog(
            onDismissRequest = { showSupportDialog = false },
            shape = RoundedCornerShape(22.dp),
            icon = {
                Icon(
                    imageVector = Icons.Outlined.FavoriteBorder,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(30.dp)
                )
            },
            title = { Text("Support Developer") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "If Vanishly helps keep your phone clean, consider supporting ${DeveloperInfo.DEVELOPER_NAME}.",
                        style = MaterialTheme.typography.bodyMedium
                    )

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "UPI ID",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = DeveloperInfo.UPI_ID,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            TextButton(
                                onClick = {
                                    if (DeveloperInfo.copyUpiId(context)) {
                                        onShowMessage("UPI ID copied: ${DeveloperInfo.UPI_ID}")
                                    }
                                },
                                modifier = Modifier.testTag("support_copy_upi_button")
                            ) {
                                Text("Copy")
                            }
                        }
                    }

                    Button(
                        onClick = {
                            if (!DeveloperInfo.openUpiPayment(context)) {
                                onShowMessage("No UPI app found. You can copy ${DeveloperInfo.UPI_ID} instead.")
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("support_pay_upi_button")
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_upi),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Pay via UPI App")
                    }

                    FilledTonalButton(
                        onClick = {
                            if (!DeveloperInfo.openUrl(context, DeveloperInfo.KOFI_URL)) {
                                onShowMessage("No browser app found to open Ko-fi.")
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("support_kofi_button")
                    ) {
                        Text("Support on Ko-fi")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSupportDialog = false }) { Text("Close") }
            }
        )
    }

    // Update Check Result Dialog
    updateResult?.let { result ->
        AlertDialog(
            onDismissRequest = { updateResult = null },
            shape = RoundedCornerShape(22.dp),
            icon = {
                Icon(
                    painter = painterResource(R.drawable.ic_update),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
            },
            title = {
                Text(
                    when (result) {
                        is UpdateCheckResult.UpdateAvailable -> "Update Available"
                        is UpdateCheckResult.UpToDate -> "You're Up to Date"
                        is UpdateCheckResult.Error -> "Update Check Failed"
                    }
                )
            },
            text = {
                when (result) {
                    is UpdateCheckResult.UpdateAvailable -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Vanishly v${result.latestVersion} is available (you have v${BuildConfig.VERSION_NAME}).")
                        if (result.releaseNotes.isNotBlank()) {
                            Text(
                                text = result.releaseNotes,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 6,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    is UpdateCheckResult.UpToDate ->
                        Text("Vanishly v${result.currentVersion} is the latest available version.")
                    is UpdateCheckResult.Error ->
                        Text(result.message)
                }
            },
            confirmButton = {
                if (result is UpdateCheckResult.UpdateAvailable) {
                    Button(
                        onClick = {
                            DeveloperInfo.openUrl(context, result.releaseUrl)
                            updateResult = null
                        }
                    ) {
                        Text("Open Releases")
                    }
                } else {
                    TextButton(onClick = { updateResult = null }) { Text("OK") }
                }
            },
            dismissButton = if (result is UpdateCheckResult.UpdateAvailable) {
                { TextButton(onClick = { updateResult = null }) { Text("Later") } }
            } else null
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            shape = RoundedCornerShape(22.dp),
            title = { Text("Privacy Policy") },
            text = {
                Text(
                    "Vanishly is an open-source, local-first utility.\n\n" +
                        "• All media scanning, duplicate checks, status saving, and Documents/Vanishly/ organization run 100% on your device.\n" +
                        "• No accounts, cloud storage, ads, or analytics.\n" +
                        "• Internet permission is strictly used only when you manually tap \"Check for Updates\" to query GitHub Releases.\n" +
                        "• Only folders you explicitly grant via Android Storage Access Framework are accessed.\n" +
                        "• Private WhatsApp chat databases and backups are never read or modified."
                )
            },
            confirmButton = {
                TextButton(onClick = { showPrivacyDialog = false }) { Text("Close") }
            }
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            shape = RoundedCornerShape(22.dp),
            icon = {
                VanishlyMarkImage(
                    contentDescription = "Vanishly logo",
                    modifier = Modifier.size(48.dp)
                )
            },
            title = { Text("Vanishly ${BuildConfig.VERSION_NAME}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatusPill(
                        text = "Open Source",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        "Clean. Save. Keep.\n" +
                            "WhatsApp Media Cleaner & Status Saver.\n" +
                            "Made with ❤️ by ${DeveloperInfo.DEVELOPER_NAME}\n\n" +
                            "Lightweight, fast, battery-efficient, and strictly scoped-storage compliant."
                    )
                    OutlinedButton(
                        onClick = { DeveloperInfo.openUrl(context, DeveloperInfo.GITHUB_URL) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_code),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("View on GitHub")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 4.dp)
    )
}

@Composable
private fun SettingsRowHeader(
    @DrawableRes iconRes: Int,
    title: String,
    subtitle: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
