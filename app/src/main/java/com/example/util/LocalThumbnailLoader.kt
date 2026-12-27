package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Log
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Rock-solid, zero-dependency local image & video frame loader.
 * Uses ImageDecoder (API 28+, ALLOCATOR_SOFTWARE for Dialog compatibility & auto EXIF rotation),
 * with ParcelFileDescriptor and stream fallbacks for SAF content:// URIs across Android 8–16+.
 */
object LocalThumbnailLoader {
    private const val TAG = "LocalThumbnailLoader"
    private const val MAX_CACHE_BYTES = 20 * 1024 * 1024 // 20 MB cap
    private const val MAX_FALLBACK_STREAM_BYTES = 24 * 1024 * 1024 // 24 MB safety guard

    private val memoryCache = object : LruCache<String, ImageBitmap>(MAX_CACHE_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap): Int {
            return (value.width * value.height * 4).coerceAtLeast(1)
        }
    }

    fun clearMemoryCache() {
        memoryCache.evictAll()
    }

    suspend fun load(
        context: Context,
        uri: Uri,
        isVideo: Boolean,
        targetPx: Int
    ): ImageBitmap? {
        val safeTarget = targetPx.coerceIn(96, 1600)
        val cacheKey = "${uri}|$isVideo|$safeTarget"
        memoryCache.get(cacheKey)?.let { return it }

        val loaded = withContext(Dispatchers.IO) {
            val bitmap = if (isVideo) {
                decodeVideoFrame(context, uri, safeTarget)
            } else {
                decodeImageSafely(context, uri, safeTarget)
            }
            bitmap?.asImageBitmap()
        }

        if (loaded != null) {
            memoryCache.put(cacheKey, loaded)
        }
        return loaded
    }

    private fun decodeImageSafely(context: Context, uri: Uri, targetPx: Int): Bitmap? {
        // 1. Primary path on API 28+: ImageDecoder with SOFTWARE allocator (safe in Dialogs + EXIF rotation)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val decoded = runCatching {
                val source = if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                    ImageDecoder.createSource(File(uri.path!!))
                } else {
                    ImageDecoder.createSource(context.contentResolver, uri)
                }
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.isMutableRequired = false
                    val srcW = info.size.width
                    val srcH = info.size.height
                    if (srcW > 0 && srcH > 0) {
                        val maxSide = maxOf(srcW, srcH)
                        if (maxSide > targetPx) {
                            val scale = targetPx.toFloat() / maxSide.toFloat()
                            val dstW = (srcW * scale).toInt().coerceAtLeast(1)
                            val dstH = (srcH * scale).toInt().coerceAtLeast(1)
                            decoder.setTargetSize(dstW, dstH)
                        }
                    }
                }
            }.onFailure { err ->
                Log.w(TAG, "ImageDecoder failed for $uri: ${err.message}")
            }.getOrNull()
            if (decoded != null) return decoded
        }

        // 2. Fallback via FileDescriptor (seekable, works reliably for SAF and local files)
        val fdDecoded = runCatching {
            val pfd = if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                android.os.ParcelFileDescriptor.open(
                    File(uri.path!!),
                    android.os.ParcelFileDescriptor.MODE_READ_ONLY
                )
            } else {
                context.contentResolver.openFileDescriptor(uri, "r")
            }
            pfd?.use { descriptor ->
                val fd = descriptor.fileDescriptor
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFileDescriptor(fd, null, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@use null
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, targetPx, targetPx)
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                BitmapFactory.decodeFileDescriptor(fd, null, opts)
            }
        }.onFailure { err ->
            Log.w(TAG, "FileDescriptor decode failed for $uri: ${err.message}")
        }.getOrNull()
        if (fdDecoded != null) return fdDecoded

        // 3. Final fallback: single-read bounded byte array from InputStream (for non-seekable streams)
        return runCatching {
            val stream = if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                File(uri.path!!).takeIf { it.exists() }?.inputStream()
            } else {
                context.contentResolver.openInputStream(uri)
            } ?: return@runCatching null

            val bytes = stream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_FALLBACK_STREAM_BYTES) return@use null
                    out.write(buf, 0, read)
                }
                out.toByteArray()
            } ?: return@runCatching null

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
            val opts = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, targetPx, targetPx)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        }.onFailure { err ->
            Log.w(TAG, "Stream fallback decode failed for $uri: ${err.message}")
        }.getOrNull()
    }

    private fun decodeVideoFrame(context: Context, uri: Uri, targetPx: Int): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            var sourceSet = false
            if (uri.scheme == "file" && !uri.path.isNullOrBlank() && File(uri.path!!).exists()) {
                retriever.setDataSource(uri.path)
                sourceSet = true
            }
            if (!sourceSet) {
                runCatching {
                    retriever.setDataSource(context, uri)
                    sourceSet = true
                }
            }
            if (!sourceSet) {
                context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                    retriever.setDataSource(pfd.fileDescriptor)
                    sourceSet = true
                }
            }
            if (!sourceSet) return null

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    500_000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    targetPx,
                    targetPx
                ) ?: retriever.getScaledFrameAtTime(
                    0L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    targetPx,
                    targetPx
                )
            } else {
                retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }
        } catch (err: Throwable) {
            Log.w(TAG, "Video frame decode failed for $uri: ${err.message}")
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun calculateInSampleSize(width: Int, height: Int, reqWidth: Int, reqHeight: Int): Int {
        var inSampleSize = 1
        if (height > reqHeight || width > reqWidth) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }
}

@Composable
fun LocalAsyncImage(
    uri: Uri?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    isVideo: Boolean = false,
    targetPx: Int = 360,
    contentScale: ContentScale = ContentScale.Crop
) {
    val context = LocalContext.current
    var bitmap by remember(uri, isVideo, targetPx) { mutableStateOf<ImageBitmap?>(null) }
    var loadFailed by remember(uri, isVideo, targetPx) { mutableStateOf(false) }

    LaunchedEffect(uri, isVideo, targetPx) {
        if (uri == null) {
            bitmap = null
            loadFailed = true
            return@LaunchedEffect
        }
        loadFailed = false
        val result = LocalThumbnailLoader.load(context, uri, isVideo, targetPx)
        bitmap = result
        loadFailed = (result == null)
    }

    val current = bitmap
    when {
        current != null -> Image(
            bitmap = current,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier
        )
        loadFailed -> Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(if (isVideo) R.drawable.ic_video_file else R.drawable.ic_image),
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.size(28.dp)
            )
        }
        else -> Box(modifier = modifier)
    }
}
