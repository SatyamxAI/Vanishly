package com.example.data.scanner

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.example.data.model.MediaCategory
import com.example.data.model.MediaFileItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Lightweight, 100% on-device perceptual image analyzer.
 * Computes 64-bit difference hashes (dHash) to cluster visually similar / forwarded memes
 * and discrete Laplacian variance to flag blurry photos.
 * Zero network calls, zero external ML dependencies.
 */
object ImageSimilarityDetector {

    private const val MAX_IMAGES_TO_SCAN = 260
    private const val SIMILAR_HAMMING_THRESHOLD = 6
    private const val BLUR_VARIANCE_THRESHOLD = 90.0
    private const val MIN_LUMA_RANGE = 24
    private const val TARGET_SAMPLE_SIZE = 72

    data class AnalysisResult(
        val updatedFiles: List<MediaFileItem>,
        val similarCopyCount: Int,
        val blurryCount: Int
    )

    suspend fun analyze(
        resolver: ContentResolver,
        files: List<MediaFileItem>
    ): AnalysisResult = withContext(Dispatchers.IO) {
        val candidates = files
            .filter {
                (it.category == MediaCategory.IMAGES || it.category == MediaCategory.WALLPAPERS) &&
                    !it.isDuplicateCopy
            }
            .sortedByDescending { it.lastModifiedMillis }
            .take(MAX_IMAGES_TO_SCAN)

        if (candidates.isEmpty()) {
            return@withContext AnalysisResult(files, 0, 0)
        }

        data class Signature(
            val item: MediaFileItem,
            val dHash: Long,
            val isBlurry: Boolean
        )

        val signatures = ArrayList<Signature>(candidates.size)
        for (item in candidates) {
            val bitmap = decodeSmallBitmap(resolver, item.uri) ?: continue
            val hash = computeDHash(bitmap)
            val blurry = isBitmapBlurry(bitmap)
            bitmap.recycle()
            signatures.add(Signature(item = item, dHash = hash, isBlurry = blurry))
        }

        val similarMeta = HashMap<String, Pair<String, Boolean>>()
        val visited = BooleanArray(signatures.size)
        var similarCopies = 0

        for (i in signatures.indices) {
            if (visited[i]) continue
            val cluster = mutableListOf(i)
            visited[i] = true
            for (j in i + 1 until signatures.size) {
                if (visited[j]) continue
                val dist = java.lang.Long.bitCount(signatures[i].dHash xor signatures[j].dHash)
                if (dist <= SIMILAR_HAMMING_THRESHOLD) {
                    cluster.add(j)
                    visited[j] = true
                }
            }
            if (cluster.size > 1) {
                val groupId = "sim_$i"
                // Keep largest/sharpest copy as original; mark rest as similar copies
                val sortedCluster = cluster.sortedWith(
                    compareBy<Int> { signatures[it].isBlurry }
                        .thenByDescending { signatures[it].item.sizeBytes }
                )
                sortedCluster.forEachIndexed { rank, idx ->
                    val isCopy = rank > 0
                    if (isCopy) similarCopies++
                    similarMeta[signatures[idx].item.uri.toString()] = groupId to isCopy
                }
            }
        }

        val blurrySet = HashSet<String>()
        for (sig in signatures) {
            if (sig.isBlurry) blurrySet.add(sig.item.uri.toString())
        }

        val updated = files.map { item ->
            val key = item.uri.toString()
            val sim = similarMeta[key]
            val blurry = key in blurrySet
            if (sim != null || blurry || item.similarGroupId != null || item.isBlurry) {
                item.copy(
                    similarGroupId = sim?.first,
                    isSimilarCopy = sim?.second ?: false,
                    isBlurry = blurry
                )
            } else {
                item
            }
        }

        AnalysisResult(
            updatedFiles = updated,
            similarCopyCount = similarCopies,
            blurryCount = blurrySet.size
        )
    }

    internal fun computeDHashFromLuminance(luma: IntArray, width: Int = 9, height: Int = 8): Long {
        var hash = 0L
        var bit = 0
        for (y in 0 until height) {
            val rowOffset = y * width
            for (x in 0 until width - 1) {
                if (luma[rowOffset + x] > luma[rowOffset + x + 1]) {
                    hash = hash or (1L shl bit)
                }
                bit++
            }
        }
        return hash
    }

    internal fun hammingDistance(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)

    private fun computeDHash(source: Bitmap): Long {
        val scaled = Bitmap.createScaledBitmap(source, 9, 8, true)
        val pixels = IntArray(9 * 8)
        scaled.getPixels(pixels, 0, 9, 0, 0, 9, 8)
        if (scaled !== source) scaled.recycle()
        val luma = IntArray(pixels.size) { i -> luminance(pixels[i]) }
        return computeDHashFromLuminance(luma)
    }

    private fun isBitmapBlurry(source: Bitmap): Boolean {
        val w = source.width
        val h = source.height
        if (w < 8 || h < 8) return false
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val luma = IntArray(pixels.size)
        var minL = 255
        var maxL = 0
        for (i in pixels.indices) {
            val y = luminance(pixels[i])
            luma[i] = y
            if (y < minL) minL = y
            if (y > maxL) maxL = y
        }
        // Ignore pure solid color stickers/blank cards
        if (maxL - minL < MIN_LUMA_RANGE) return false

        var sum = 0.0
        var sumSq = 0.0
        var count = 0
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val lap = 4 * luma[row + x] -
                    luma[row - w + x] -
                    luma[row + w + x] -
                    luma[row + x - 1] -
                    luma[row + x + 1]
                sum += lap
                sumSq += lap.toDouble() * lap.toDouble()
                count++
            }
        }
        if (count == 0) return false
        val mean = sum / count
        val variance = (sumSq / count) - (mean * mean)
        return variance < BLUR_VARIANCE_THRESHOLD
    }

    private fun luminance(color: Int): Int {
        val r = (color shr 16) and 0xFF
        val g = (color shr 8) and 0xFF
        val b = color and 0xFF
        return (299 * r + 587 * g + 114 * b) / 1000
    }

    private fun decodeSmallBitmap(resolver: ContentResolver, uri: Uri): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sample = 1
            val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
            while (maxDim / sample > TARGET_SAMPLE_SIZE * 2) {
                sample *= 2
            }

            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val raw = resolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return null

            val longest = maxOf(raw.width, raw.height)
            if (longest <= TARGET_SAMPLE_SIZE) {
                raw
            } else {
                val scale = TARGET_SAMPLE_SIZE.toFloat() / longest.toFloat()
                val nw = (raw.width * scale).toInt().coerceAtLeast(9)
                val nh = (raw.height * scale).toInt().coerceAtLeast(8)
                val resized = Bitmap.createScaledBitmap(raw, nw, nh, true)
                if (resized !== raw) raw.recycle()
                resized
            }
        }.getOrNull()
    }
}
