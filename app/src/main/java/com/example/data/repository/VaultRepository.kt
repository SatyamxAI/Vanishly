package com.example.data.repository

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.example.data.local.VaultDao
import com.example.data.local.VaultEntity
import com.example.data.model.StatusItem
import com.example.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID

class VaultRepository(
    private val context: Context,
    private val vaultDao: VaultDao
) {
    private val vaultDir: File
        get() = File(context.filesDir, "vault").apply { if (!exists()) mkdirs() }

    val savedItems: Flow<List<VaultEntity>> = vaultDao.observeSavedItems()

    suspend fun saveStatus(
        status: StatusItem,
        customSaveTreeUri: String?
    ): Result<VaultEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val existing = vaultDao.findBySourceKey(status.sourceKey)
            if (existing != null && existing.localFilePath != null && File(existing.localFilePath).exists()) {
                return@runCatching existing
            }

            val ext = if (status.isVideo) "mp4" else status.name.substringAfterLast('.', "jpg")
            val safeName = Formatters.safeFileName(status.name, ext)
            val targetFile = File(vaultDir, "${UUID.randomUUID().toString().take(8)}_$safeName")

            context.contentResolver.openInputStream(status.uri)?.use { input ->
                FileOutputStream(targetFile).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            } ?: error("Could not read status file from selected folder.")

            val customUri = if (!customSaveTreeUri.isNullOrBlank()) {
                copyFileToSafTree(targetFile, safeName, status.mimeType, Uri.parse(customSaveTreeUri))
            } else {
                null
            }

            val now = System.currentTimeMillis()
            val entity = VaultEntity(
                id = existing?.id ?: 0L,
                sourceKey = status.sourceKey,
                displayName = status.name,
                mimeType = status.mimeType,
                isVideo = status.isVideo,
                sourceApp = status.source.label,
                sizeBytes = targetFile.length().coerceAtLeast(status.sizeBytes),
                localFilePath = targetFile.absolutePath,
                galleryUri = customUri?.toString(),
                savedAtMillis = now,
                expiresAtMillis = Long.MAX_VALUE,
                isFavourite = existing?.isFavourite ?: false,
                isPermanent = customUri != null,
                isExpiredRemoved = false
            )
            val id = vaultDao.insert(entity)
            entity.copy(id = id)
        }
    }

    suspend fun toggleFavourite(item: VaultEntity) = withContext(Dispatchers.IO) {
        vaultDao.setFavourite(item.id, !item.isFavourite)
    }

    suspend fun savePermanentlyToGallery(
        item: VaultEntity,
        customSaveTreeUri: String?
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val filePath = item.localFilePath ?: error("Saved file is no longer available.")
            val file = File(filePath)
            if (!file.exists()) error("Saved file is missing.")

            val ext = if (item.isVideo) "mp4" else "jpg"
            val safeName = Formatters.safeFileName(item.displayName, ext)

            if (!customSaveTreeUri.isNullOrBlank()) {
                val uri = copyFileToSafTree(file, safeName, item.mimeType, Uri.parse(customSaveTreeUri))
                    ?: error("Could not save to selected destination folder.")
                vaultDao.markPermanent(item.id, uri.toString())
                return@runCatching uri.toString()
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val collection = if (item.isVideo) {
                    MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                }
                val relativePath = if (item.isVideo) {
                    "${Environment.DIRECTORY_MOVIES}/Vanishly"
                } else {
                    "${Environment.DIRECTORY_PICTURES}/Vanishly"
                }
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, safeName)
                    put(MediaStore.MediaColumns.MIME_TYPE, item.mimeType)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri = context.contentResolver.insert(collection, values)
                    ?: error("Could not create gallery entry.")
                try {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        FileInputStream(file).use { input ->
                            input.copyTo(out, bufferSize = 64 * 1024)
                        }
                    } ?: error("Could not write to gallery.")
                    values.clear()
                    values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    context.contentResolver.update(uri, values, null, null)
                } catch (e: Throwable) {
                    context.contentResolver.delete(uri, null, null)
                    throw e
                }
                vaultDao.markPermanent(item.id, uri.toString())
                uri.toString()
            } else {
                error("On Android 7–9, please choose a Save Location folder in Settings first.")
            }
        }
    }

    suspend fun deleteSavedCopy(item: VaultEntity) = withContext(Dispatchers.IO) {
        item.localFilePath?.let { path ->
            runCatching { File(path).delete() }
        }
        vaultDao.deleteById(item.id)
    }

    suspend fun deleteSavedCopies(items: List<VaultEntity>): Int = withContext(Dispatchers.IO) {
        var removed = 0
        for (item in items) {
            item.localFilePath?.let { path ->
                runCatching { File(path).delete() }
            }
            vaultDao.deleteById(item.id)
            removed++
        }
        removed
    }

    suspend fun computeCacheSizeBytes(): Long = withContext(Dispatchers.IO) {
        folderSize(context.cacheDir)
    }

    suspend fun clearAppCache(): Long = withContext(Dispatchers.IO) {
        val before = folderSize(context.cacheDir)
        context.cacheDir.listFiles()?.forEach { child ->
            runCatching { child.deleteRecursively() }
        }
        before
    }

    private fun folderSize(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        return dir.listFiles()?.sumOf { folderSize(it) } ?: 0L
    }

    private fun copyFileToSafTree(
        sourceFile: File,
        displayName: String,
        mimeType: String,
        treeUri: Uri
    ): Uri? {
        return runCatching {
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            val created = DocumentsContract.createDocument(
                context.contentResolver,
                parentUri,
                mimeType,
                displayName
            ) ?: return null
            context.contentResolver.openOutputStream(created)?.use { out ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(out, bufferSize = 64 * 1024)
                }
            } ?: return null
            created
        }.getOrNull()
    }
}
