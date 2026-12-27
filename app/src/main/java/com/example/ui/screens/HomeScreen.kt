package com.example.ui.screens

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.CleanerFilter
import com.example.data.model.MediaCategory
import com.example.data.model.MediaSource
import com.example.data.model.StorageBreakdown
import com.example.ui.MainUiState
import com.example.ui.components.FolderAccessPromptCard
import com.example.ui.components.LocalBottomOverlayClearance
import com.example.ui.components.StatusPill
import com.example.ui.components.VanishlyCard
import com.example.ui.components.VanishlyMarkImage
import com.example.ui.theme.CategoryAudioColor
import com.example.ui.theme.CategoryDocsColor
import com.example.ui.theme.CategoryGifsColor
import com.example.ui.theme.CategoryImagesColor
import com.example.ui.theme.CategoryStickersColor
import com.example.ui.theme.CategoryVideoNotesColor
import com.example.ui.theme.CategoryVideosColor
import com.example.ui.theme.CategoryVoiceNotesColor
import com.example.ui.theme.CategoryWallpapersColor
import com.example.ui.theme.PlusJakartaSansFamily
import com.example.ui.theme.TabularNumeralsFeature
import com.example.util.Formatters

@Composable
fun HomeScreen(
    state: MainUiState,
    onRefreshScan: () -> Unit,
    onSwitchAccount: (String) -> Unit,
    onGrantSource: (MediaSource) -> Unit,
    onOpenCleaner: (MediaCategory, CleanerFilter) -> Unit,
    onOpenStatusSaver: () -> Unit,
    onOpenVault: () -> Unit,
    modifier: Modifier = Modifier
) {
    val breakdown = state.cleaner.breakdown
    val hasFolders = state.grantedFolders.isNotEmpty()
    val hasMultipleAccounts = state.detectedAccounts.size >= 2
    val bottomClearance = LocalBottomOverlayClearance.current
    var showAccountMenu by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = bottomClearance),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Vanishly Brand Header with clean app icon
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    VanishlyMarkImage(
                        contentDescription = "Vanishly mark",
                        modifier = Modifier.size(52.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = "Vanishly",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (hasFolders) {
                                val sources = state.grantedFolders.joinToString(" · ") { it.source.label }
                                if (hasMultipleAccounts) "${state.activeAccount.label} · $sources" else sources
                            } else {
                                "Clean. Save. Keep."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (hasMultipleAccounts) {
                        val activeIndex = state.detectedAccounts
                            .indexOfFirst { it.id == state.activeAccountId }
                            .coerceAtLeast(0) + 1
                        Box {
                            IconButton(
                                onClick = { showAccountMenu = true },
                                modifier = Modifier.testTag("home_account_switch_button")
                            ) {
                                Box(modifier = Modifier.size(30.dp)) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_person),
                                        contentDescription = "Switch account (${state.activeAccount.label})",
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier
                                            .size(22.dp)
                                            .align(Alignment.Center)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "$activeIndex",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                            DropdownMenu(
                                expanded = showAccountMenu,
                                onDismissRequest = { showAccountMenu = false }
                            ) {
                                state.detectedAccounts.forEach { account ->
                                    val selected = account.id == state.activeAccountId
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = account.label,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                            )
                                        },
                                        onClick = {
                                            showAccountMenu = false
                                            onSwitchAccount(account.id)
                                        },
                                        trailingIcon = if (selected) {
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
                    }
                    IconButton(
                        onClick = onRefreshScan,
                        enabled = !state.cleaner.isScanning,
                        modifier = Modifier.testTag("home_refresh_scan_button")
                    ) {
                        if (state.cleaner.isScanning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            Icon(
                                painter = painterResource(R.drawable.ic_refresh),
                                contentDescription = "Scan media storage",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        }

        // Hero storage visualization card
        item {
            StorageHeroCard(
                label = if (hasMultipleAccounts) "${state.activeAccount.label} · Media" else "Scanned Media",
                breakdown = breakdown,
                hasFolders = hasFolders,
                isScanning = state.cleaner.isScanning,
                lastCleanedBytes = state.settings.lastCleanedBytes,
                lastScanMillis = state.settings.lastScanTimestamp
            )
        }

        // Quick action row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { onOpenCleaner(MediaCategory.ALL, CleanerFilter.ALL) },
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("home_quick_clean_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_cleaning),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Quick Clean")
                }

                FilledTonalButton(
                    onClick = onOpenStatusSaver,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("home_status_saver_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_download),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Status Saver")
                }
            }
        }

        // Folder access prompt if not connected yet
        if (!hasFolders) {
            item {
                FolderAccessPromptCard(
                    title = "Connect WA Media",
                    description = "Grant access once to Android/media (WA, WA Business, or custom folder). Multiple accounts are detected automatically.",
                    onGrantSource = onGrantSource
                )
            }
        } else {
            // Smart insights strip: Duplicates & Large Files
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    InsightTile(
                        title = "Duplicates",
                        value = if (breakdown.duplicateCount > 0) {
                            Formatters.formatBytes(breakdown.duplicateWastedBytes)
                        } else {
                            "Clean"
                        },
                        subtitle = "${breakdown.duplicateCount} extra copies",
                        iconRes = R.drawable.ic_content_copy,
                        accent = if (breakdown.duplicateCount > 0) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        onClick = { onOpenCleaner(MediaCategory.ALL, CleanerFilter.DUPLICATES) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_duplicates_card")
                    )
                    InsightTile(
                        title = "Large Files",
                        value = if (breakdown.largeFilesCount > 0) {
                            Formatters.formatBytes(breakdown.largeFilesBytes)
                        } else {
                            "None"
                        },
                        subtitle = "${breakdown.largeFilesCount} files >5 MB",
                        iconRes = R.drawable.ic_mosaic,
                        accent = MaterialTheme.colorScheme.secondary,
                        onClick = { onOpenCleaner(MediaCategory.ALL, CleanerFilter.LARGE_FILES) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_large_files_card")
                    )
                }
            }
        }

        // Media breakdown section
        item {
            Text(
                text = "Media Breakdown",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CategoryStorageCard(
                        title = "Images",
                        bytes = breakdown.imagesBytes,
                        count = breakdown.imageCount,
                        iconRes = R.drawable.ic_image,
                        accent = CategoryImagesColor,
                        onClick = { onOpenCleaner(MediaCategory.IMAGES, CleanerFilter.ALL) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("category_images_card")
                    )
                    CategoryStorageCard(
                        title = "Videos",
                        bytes = breakdown.videosBytes,
                        count = breakdown.videoCount,
                        iconRes = R.drawable.ic_video_file,
                        accent = CategoryVideosColor,
                        onClick = { onOpenCleaner(MediaCategory.VIDEOS, CleanerFilter.ALL) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("category_videos_card")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CategoryStorageCard(
                        title = "Audio",
                        bytes = breakdown.audioBytes,
                        count = breakdown.audioCount,
                        iconRes = R.drawable.ic_audio_file,
                        accent = CategoryAudioColor,
                        onClick = { onOpenCleaner(MediaCategory.AUDIO, CleanerFilter.ALL) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("category_audio_card")
                    )
                    CategoryStorageCard(
                        title = "Documents",
                        bytes = breakdown.documentsBytes,
                        count = breakdown.documentCount,
                        iconRes = R.drawable.ic_description,
                        accent = CategoryDocsColor,
                        onClick = { onOpenCleaner(MediaCategory.DOCUMENTS, CleanerFilter.ALL) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("category_documents_card")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CategoryStorageCard(
                        title = "Video Notes",
                        bytes = breakdown.videoNotesBytes,
                        count = breakdown.videoNoteCount,
                        iconRes = R.drawable.ic_video_note,
                        accent = CategoryVideoNotesColor,
                        onClick = { onOpenCleaner(MediaCategory.VIDEO_NOTES, CleanerFilter.ALL) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("category_video_notes_card")
                    )
                    CategoryStorageCard(
                        title = "Voice Notes",
                        bytes = breakdown.voiceNotesBytes,
                        count = breakdown.voiceNoteCount,
                        iconRes = R.drawable.ic_mic,
                        accent = CategoryVoiceNotesColor,
                        onClick = { onOpenCleaner(MediaCategory.VOICE_NOTES, CleanerFilter.ALL) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("category_voice_notes_card")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CategoryStorageCard(
                        title = "Stickers",
                        bytes = breakdown.stickersBytes,
                        count = breakdown.stickerCount,
                        iconRes = R.drawable.ic_sticker,
                        accent = CategoryStickersColor,
                        onClick = { onOpenCleaner(MediaCategory.STICKERS, CleanerFilter.ALL) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("category_stickers_card")
                    )
                    CategoryStorageCard(
                        title = "Wallpapers",
                        bytes = breakdown.wallpapersBytes,
                        count = breakdown.wallpaperCount,
                        iconRes = R.drawable.ic_wallpaper,
                        accent = CategoryWallpapersColor,
                        onClick = { onOpenCleaner(MediaCategory.WALLPAPERS, CleanerFilter.ALL) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("category_wallpapers_card")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CategoryStorageCard(
                        title = "GIFs",
                        bytes = breakdown.gifsBytes,
                        count = breakdown.gifCount,
                        iconRes = R.drawable.ic_gif_box,
                        accent = CategoryGifsColor,
                        onClick = { onOpenCleaner(MediaCategory.GIFS, CleanerFilter.ALL) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("category_gifs_card")
                    )
                    CategoryStorageCard(
                        title = "Saved Statuses",
                        bytes = state.vaultTotalBytes,
                        count = state.vaultItems.size,
                        iconRes = R.drawable.ic_download,
                        accent = MaterialTheme.colorScheme.primary,
                        countLabel = "saved",
                        onClick = onOpenVault,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("category_saved_card")
                    )
                }
            }
        }

        // Device storage card
        item {
            DeviceStorageCard(breakdown = breakdown)
        }

        item { Spacer(Modifier.height(10.dp)) }
    }
}

@Composable
private fun StorageHeroCard(
    label: String,
    breakdown: StorageBreakdown,
    hasFolders: Boolean,
    isScanning: Boolean,
    lastCleanedBytes: Long,
    lastScanMillis: Long
) {
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryAccent = MaterialTheme.colorScheme.secondary
    val totalWa = breakdown.totalWhatsAppBytes
    val fraction = if (breakdown.deviceTotalBytes > 0L && totalWa > 0L) {
        (totalWa.toFloat() / breakdown.deviceTotalBytes.toFloat()).coerceIn(0.03f, 1f)
    } else {
        0f
    }

    VanishlyCard(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            primaryColor.copy(alpha = 0.08f),
                            Color.Transparent
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(700f, 400f)
                    )
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (hasFolders) Formatters.formatBytes(totalWa) else "—",
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontFamily = PlusJakartaSansFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = TabularNumeralsFeature
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = when {
                                isScanning -> "Scanning accessible folders..."
                                !hasFolders -> "Connect a folder to scan media"
                                else -> "${breakdown.totalFileCount} files · Last scan ${Formatters.formatDateTime(lastScanMillis)}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Box(
                        modifier = Modifier.size(96.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val stroke = 8.dp.toPx()
                            val pad = stroke / 2f
                            val arcSize = Size(size.width - stroke, size.height - stroke)
                            drawArc(
                                color = trackColor,
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = Offset(pad, pad),
                                size = arcSize,
                                style = Stroke(width = stroke, cap = StrokeCap.Round)
                            )
                            if (fraction > 0f) {
                                drawArc(
                                    brush = Brush.sweepGradient(listOf(primaryColor, secondaryAccent, primaryColor)),
                                    startAngle = -90f,
                                    sweepAngle = fraction * 360f,
                                    useCenter = false,
                                    topLeft = Offset(pad, pad),
                                    size = arcSize,
                                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                                )
                            }
                        }
                        VanishlyMarkImage(
                            contentDescription = "Vanishly",
                            modifier = Modifier.size(58.dp)
                        )
                    }
                }

                if (totalWa > 0L) {
                    val segments = listOf(
                        breakdown.imagesBytes to CategoryImagesColor,
                        breakdown.videosBytes to CategoryVideosColor,
                        breakdown.videoNotesBytes to CategoryVideoNotesColor,
                        breakdown.voiceNotesBytes to CategoryVoiceNotesColor,
                        breakdown.audioBytes to CategoryAudioColor,
                        breakdown.documentsBytes to CategoryDocsColor,
                        breakdown.gifsBytes to CategoryGifsColor,
                        breakdown.stickersBytes to CategoryStickersColor,
                        breakdown.wallpapersBytes to CategoryWallpapersColor
                    ).filter { it.first > 0L }

                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                    ) {
                        drawRoundRect(color = trackColor, cornerRadius = CornerRadius(4.dp.toPx()))
                        var x = 0f
                        val gap = 2.dp.toPx()
                        segments.forEachIndexed { idx, (bytes, color) ->
                            val w = (bytes.toFloat() / totalWa.toFloat()) * size.width
                            val adjustedW = (w - if (idx < segments.lastIndex) gap else 0f).coerceAtLeast(2f)
                            drawRect(color = color, topLeft = Offset(x, 0f), size = Size(adjustedW, size.height))
                            x += w
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Available: ${Formatters.formatBytes(breakdown.deviceAvailableBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (lastCleanedBytes > 0L) {
                        StatusPill(
                            text = "Freed ${Formatters.formatBytes(lastCleanedBytes)}",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InsightTile(
    title: String,
    value: String,
    subtitle: String,
    @DrawableRes iconRes: Int,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    VanishlyCard(
        modifier = modifier.clickable(onClick = onClick),
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_forward),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = PlusJakartaSansFamily,
                    fontFeatureSettings = TabularNumeralsFeature
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
            Column {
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
}

@Composable
private fun CategoryStorageCard(
    title: String,
    bytes: Long,
    count: Int,
    @DrawableRes iconRes: Int,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    countLabel: String = "files"
) {
    VanishlyCard(
        modifier = modifier.clickable(onClick = onClick),
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = Formatters.formatBytes(bytes),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "$count $countLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun DeviceStorageCard(breakdown: StorageBreakdown) {
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val usedColor = MaterialTheme.colorScheme.secondary
    VanishlyCard(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_storage),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Phone Storage",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${Formatters.formatBytes(breakdown.deviceUsedBytes)} used of ${Formatters.formatBytes(breakdown.deviceTotalBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "${(breakdown.deviceUsedFraction * 100).toInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
            ) {
                drawRoundRect(color = trackColor, cornerRadius = CornerRadius(3.dp.toPx()))
                drawRoundRect(
                    color = usedColor,
                    size = Size(size.width * breakdown.deviceUsedFraction, size.height),
                    cornerRadius = CornerRadius(3.dp.toPx())
                )
            }
            Text(
                text = "${Formatters.formatBytes(breakdown.deviceAvailableBytes)} available on device",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
