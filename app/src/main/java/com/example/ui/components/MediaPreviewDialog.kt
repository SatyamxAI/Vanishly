package com.example.ui.components

import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.util.Formatters
import com.example.util.LocalAsyncImage

data class PreviewPayload(
    val uri: Uri,
    val title: String,
    val subtitle: String,
    val mimeType: String,
    val isVideo: Boolean,
    val isImage: Boolean,
    val isSaved: Boolean = false,
    val canSave: Boolean = false,
    val canDelete: Boolean = false
)

/**
 * Single-item convenience wrapper delegating to the swipeable pager preview.
 */
@Composable
fun MediaPreviewDialog(
    payload: PreviewPayload,
    onDismiss: () -> Unit,
    onShare: (() -> Unit)? = null,
    onSave: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null
) {
    MediaPreviewDialog(
        items = listOf(payload),
        initialIndex = 0,
        onDismiss = onDismiss,
        onShare = if (onShare != null) ({ _ -> onShare() }) else null,
        onSave = if (onSave != null) ({ _ -> onSave() }) else null,
        onDelete = if (onDelete != null) ({ _ -> onDelete() }) else null
    )
}

/**
 * Fullscreen swipeable media preview dialog supporting left/right swiping between items.
 * Videos automatically pause/stop when swiped off-screen so audio never overlaps.
 */
@Composable
fun MediaPreviewDialog(
    items: List<PreviewPayload>,
    initialIndex: Int,
    onDismiss: () -> Unit,
    onShare: ((Int) -> Unit)? = null,
    onSave: ((Int) -> Unit)? = null,
    onDelete: ((Int) -> Unit)? = null
) {
    if (items.isEmpty()) return
    val safeInitial = initialIndex.coerceIn(0, items.lastIndex)
    val pagerState = rememberPagerState(
        initialPage = safeInitial,
        pageCount = { items.size }
    )
    val currentIndex = pagerState.currentPage.coerceIn(0, items.lastIndex)
    val currentPayload = items[currentIndex]

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xF5080B09))
        ) {
            // Swipeable preview body
            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 1,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 72.dp, bottom = 96.dp)
            ) { page ->
                val payload = items[page]
                val isActive = page == pagerState.currentPage
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        payload.isVideo -> {
                            LightweightVideoPlayer(
                                uri = payload.uri,
                                isActive = isActive,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        payload.isImage -> {
                            LocalAsyncImage(
                                uri = payload.uri,
                                contentDescription = payload.title,
                                isVideo = false,
                                targetPx = 1280,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        else -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(24.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        painter = painterResource(
                                            if (payload.mimeType.startsWith("audio/")) {
                                                R.drawable.ic_audio_file
                                            } else {
                                                R.drawable.ic_description
                                            }
                                        ),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                                Text(
                                    text = payload.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = Formatters.mimeExtension(payload.title, payload.mimeType) + " · " + payload.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.7f)
                                )
                            }
                        }
                    }
                }
            }

            // Dynamic top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 10.dp)
                    .align(Alignment.TopCenter),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("preview_close_button")
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = "Close preview",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp)
                ) {
                    Text(
                        text = currentPayload.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = currentPayload.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (items.size > 1) {
                    Box(
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.White.copy(alpha = 0.14f))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "${currentIndex + 1} / ${items.size}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                }
                if (onShare != null) {
                    IconButton(
                        onClick = { onShare(currentIndex) },
                        modifier = Modifier.testTag("preview_share_button")
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_share),
                            contentDescription = "Share media",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            // Bottom action bar for the currently active page
            if ((currentPayload.canSave && onSave != null) || (currentPayload.canDelete && onDelete != null)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 16.dp)
                        .align(Alignment.BottomCenter),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (currentPayload.canDelete && onDelete != null) {
                        FilledTonalButton(
                            onClick = { onDelete(currentIndex) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("preview_delete_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            )
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_delete_outline),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Delete")
                        }
                    }
                    if (currentPayload.canSave && onSave != null) {
                        Button(
                            onClick = { onSave(currentIndex) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("preview_save_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = if (currentPayload.isSaved) {
                                ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    contentColor = MaterialTheme.colorScheme.primary
                                )
                            } else {
                                ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        ) {
                            Icon(
                                painter = painterResource(
                                    if (currentPayload.isSaved) R.drawable.ic_check_circle else R.drawable.ic_download
                                ),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (currentPayload.isSaved) "Saved" else "Save")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LightweightVideoPlayer(
    uri: Uri,
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val videoView = remember(uri) {
        VideoView(context).apply {
            val controller = MediaController(context)
            controller.setAnchorView(this)
            setMediaController(controller)
            setVideoURI(uri)
            setOnPreparedListener { mp ->
                mp.isLooping = true
                if (isActive) {
                    start()
                } else {
                    seekTo(1)
                }
            }
        }
    }
    LaunchedEffect(isActive, videoView) {
        runCatching {
            if (isActive) {
                videoView.start()
            } else if (videoView.isPlaying) {
                videoView.pause()
            }
        }
    }
    DisposableEffect(videoView) {
        onDispose {
            runCatching { videoView.stopPlayback() }
        }
    }
    AndroidView(
        factory = { videoView },
        modifier = modifier
    )
}
