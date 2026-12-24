package com.example.data.repository

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.example.data.local.DocFolderEntity
import com.example.data.local.DocOrganizerDao
import com.example.data.local.OrganizedDocEntity
import com.example.data.preferences.AppPreferences
import com.example.util.DocOrganizerHelper
import com.example.util.DocumentOpener
import com.example.util.OpenDocumentResult
import com.example.util.ShareHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File

data class PendingImportDoc(
    val uri: Uri,
    val originalName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val sourceLabel: String
)

data class PublicSyncSummary(
    val recoveredFolders: Int,
    val recoveredDocs: Int,
    val migratedDocs: Int,
    val isConnectedViaSaf: Boolean
)

sealed interface ImportOutcome {
    data class Success(val doc: OrganizedDocEntity) : ImportOutcome
    data class DuplicateExists(val existing: OrganizedDocEntity, val targetName: String) : ImportOutcome
    data class Failure(val message: String) : ImportOutcome
}

class DocOrganizerRepository(
    private val context: Context,
    private val dao: DocOrganizerDao,
    private val preferences: AppPreferences
) {
    private val legacyPrivateDir: File
        get() = File(context.filesDir, "organized_docs")

    val folders: Flow<List<DocFolderEntity>> = dao.observeAllFolders()
    val documents: Flow<List<OrganizedDocEntity>> = dao.observeAllDocs()

    private suspend fun getVanishlyTreeUri(): String? =
        preferences.settings.first().vanishlyStorageTreeUri

    private fun resolveFolderSegments(folderId: Long?, allFolders: List<DocFolderEntity>): List<String> {
        if (folderId == null) return emptyList()
        return DocOrganizerHelper.buildFolderBreadcrumbs(folderId, allFolders).map { it.name }
    }

    fun resolveSourceMetadata(uri: Uri, fallbackMime: String?, sourceLabel: String): PendingImportDoc {
        var displayName = ""
        var size = -1L
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        displayName = cursor.getString(nameIdx)
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        size = cursor.getLong(sizeIdx)
                    }
                }
            }
        }
        val safeOriginalName = displayName.ifBlank {
            uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "document" } ?: "document"
        }
        val mime = context.contentResolver.getType(uri)
            ?.takeIf { it.isNotBlank() && it != "*/*" }
            ?: fallbackMime?.takeIf { it.isNotBlank() && it != "*/*" }
            ?: DocumentOpener.resolveDocumentMimeType(safeOriginalName)

        val finalOriginal = if (DocOrganizerHelper.extractExtension(safeOriginalName).isEmpty()) {
            val extFromMime = android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
            if (!extFromMime.isNullOrBlank()) "$safeOriginalName.$extFromMime" else safeOriginalName
        } else {
            safeOriginalName
        }

        return PendingImportDoc(
            uri = uri,
            originalName = finalOriginal,
            mimeType = mime,
            sizeBytes = size.coerceAtLeast(0L),
            sourceLabel = sourceLabel
        )
    }

    suspend fun importDocument(
        pending: PendingImportDoc,
        targetDisplayName: String,
        targetFolderId: Long?,
        replaceExisting: Boolean = false
    ): ImportOutcome = withContext(Dispatchers.IO) {
        val existing = dao.findDuplicateInFolder(targetFolderId, targetDisplayName)
        if (existing != null && !replaceExisting) {
            return@withContext ImportOutcome.DuplicateExists(existing, targetDisplayName)
        }

        val checkPath = runCatching { Environment.getDataDirectory().absolutePath }.getOrDefault(context.filesDir.absolutePath)
        val available = runCatching { StatFs(checkPath).availableBytes }.getOrDefault(Long.MAX_VALUE)
        if (pending.sizeBytes > 0L && available < pending.sizeBytes + (1024L * 1024L)) {
            return@withContext ImportOutcome.Failure("Not enough storage space to import this document.")
        }

        val allFolders = dao.getAllFoldersOnce()
        val folderSegments = resolveFolderSegments(targetFolderId, allFolders)
        val mime = DocumentOpener.resolveDocumentMimeType(targetDisplayName, pending.mimeType)
        val treeUri = getVanishlyTreeUri()

        // If replacing in-place, delete previous file first so MediaStore/SAF won't auto-suffix "(1)"
        if (existing != null && replaceExisting) {
            if (!existing.storageUri.isNullOrBlank()) {
                PublicDocStorage.deleteDocument(context, existing.storageUri)
            } else {
                runCatching { File(legacyPrivateDir, existing.storedFileName).delete() }
            }
        }

        val writeResult = PublicDocStorage.writeDocument(
            context = context,
            inputProvider = { context.contentResolver.openInputStream(pending.uri) },
            displayName = targetDisplayName,
            mimeType = mime,
            folderSegments = folderSegments,
            vanishlyTreeUriStr = treeUri
        ).getOrElse { err ->
            return@withContext ImportOutcome.Failure(
                err.message ?: "Could not save document to Documents/Vanishly."
            )
        }

        val now = System.currentTimeMillis()
        val docType = DocOrganizerHelper.classifyDocType(targetDisplayName, mime).name

        val savedDoc = if (existing != null && replaceExisting) {
            val updated = existing.copy(
                displayName = targetDisplayName,
                storedFileName = targetDisplayName,
                mimeType = mime,
                docType = docType,
                sizeBytes = writeResult.bytesWritten,
                updatedAtMillis = now,
                sourceLabel = pending.sourceLabel,
                storageUri = writeResult.uriString,
                relativePath = writeResult.relativePath
            )
            dao.insertDoc(updated)
            updated
        } else {
            val entity = OrganizedDocEntity(
                displayName = targetDisplayName,
                storedFileName = targetDisplayName,
                mimeType = mime,
                docType = docType,
                sizeBytes = writeResult.bytesWritten,
                folderId = targetFolderId,
                importedAtMillis = now,
                updatedAtMillis = now,
                sourceLabel = pending.sourceLabel,
                storageUri = writeResult.uriString,
                relativePath = writeResult.relativePath
            )
            val id = dao.insertDoc(entity)
            entity.copy(id = id)
        }

        persistSidecarMetadata(treeUri)
        ImportOutcome.Success(savedDoc)
    }

    /**
     * Rebuilds folder structure and document indexes from the physical `Documents/Vanishly/` directory,
     * restores metadata from `.vanishly_meta.json`, and migrates any older app-private docs into public storage.
     */
    suspend fun syncWithPublicStorage(): PublicSyncSummary = withContext(Dispatchers.IO) {
        val treeUri = getVanishlyTreeUri()
        val isSafConnected = PublicDocStorage.hasPersistedTreePermission(context, treeUri)
        var recoveredFolders = 0
        var recoveredDocs = 0
        var migratedDocs = 0

        val currentFolders = dao.getAllFoldersOnce().toMutableList()
        val currentDocs = dao.getAllDocsOnce().toMutableList()

        // 1. Non-destructively migrate any legacy app-private documents into public Documents/Vanishly/
        for (doc in currentDocs.filter { it.storageUri.isNullOrBlank() }) {
            val legacyFile = File(legacyPrivateDir, doc.storedFileName)
            if (!legacyFile.exists()) continue
            val segs = resolveFolderSegments(doc.folderId, currentFolders)
            val writeRes = PublicDocStorage.writeDocument(
                context = context,
                inputProvider = { legacyFile.inputStream() },
                displayName = doc.displayName,
                mimeType = doc.mimeType,
                folderSegments = segs,
                vanishlyTreeUriStr = treeUri
            ).getOrNull() ?: continue
            dao.updateDocStorage(
                id = doc.id,
                newName = doc.displayName,
                storageUri = writeRes.uriString,
                relativePath = writeRes.relativePath,
                now = System.currentTimeMillis()
            )
            migratedDocs++
            // Safe to remove private duplicate only after public write succeeded
            runCatching { legacyFile.delete() }
        }

        // 2. Scan public Documents/Vanishly/ and rebuild any missing folders & docs
        val snapshot = PublicDocStorage.scanPublicStorage(context, treeUri)
        val refreshedFolders = dao.getAllFoldersOnce().toMutableList()
        val allFolderPathsToEnsure = LinkedHashSet<List<String>>().apply {
            addAll(snapshot.folders)
            addAll(snapshot.emptyFoldersFromMeta)
        }
        val pathToFolderId = mutableMapOf<String, Long>()
        for (folder in refreshedFolders) {
            val segs = resolveFolderSegments(folder.id, refreshedFolders)
            pathToFolderId[segs.joinToString("/").lowercase()] = folder.id
        }
        for (segs in allFolderPathsToEnsure) {
            var parentId: Long? = null
            val prefix = mutableListOf<String>()
            for (rawSeg in segs) {
                val seg = rawSeg.trim()
                if (seg.isEmpty()) continue
                prefix.add(seg)
                val key = prefix.joinToString("/").lowercase()
                val existingId = pathToFolderId[key]
                    ?: refreshedFolders.find { it.parentId == parentId && it.name.equals(seg, ignoreCase = true) }?.id
                parentId = if (existingId != null) {
                    existingId
                } else {
                    val created = DocFolderEntity(name = seg, parentId = parentId)
                    val newId = dao.insertFolder(created)
                    refreshedFolders.add(created.copy(id = newId))
                    pathToFolderId[key] = newId
                    recoveredFolders++
                    newId
                }
            }
        }

        val refreshedDocs = dao.getAllDocsOnce()
        val metaMap = snapshot.metaEntries.associateBy {
            "${it.relativePath.trimEnd('/').lowercase()}/${it.displayName.lowercase()}"
        }
        val existingByFolderAndName = refreshedDocs.associateBy {
            "${it.folderId ?: -1L}/${it.displayName.lowercase()}"
        }

        for (file in snapshot.files) {
            val folderId = if (file.folderSegments.isEmpty()) null else {
                pathToFolderId[file.folderSegments.joinToString("/").lowercase()]
            }
            val key = "${folderId ?: -1L}/${file.displayName.lowercase()}"
            val existing = existingByFolderAndName[key]
            if (existing != null) {
                if (existing.storageUri != file.uriString || existing.relativePath != file.relativePath) {
                    dao.updateDocLocation(
                        id = existing.id,
                        folderId = folderId,
                        relativePath = file.relativePath,
                        storageUri = file.uriString,
                        now = System.currentTimeMillis()
                    )
                }
            } else {
                val metaKey = "${file.relativePath.trimEnd('/').lowercase()}/${file.displayName.lowercase()}"
                val meta = metaMap[metaKey]
                val mime = DocumentOpener.resolveDocumentMimeType(file.displayName, file.mimeType)
                val entity = OrganizedDocEntity(
                    displayName = file.displayName,
                    storedFileName = file.displayName,
                    mimeType = mime,
                    docType = DocOrganizerHelper.classifyDocType(file.displayName, mime).name,
                    sizeBytes = file.sizeBytes,
                    folderId = folderId,
                    isFavourite = meta?.isFavourite ?: false,
                    importedAtMillis = file.lastModifiedMillis,
                    updatedAtMillis = file.lastModifiedMillis,
                    sourceLabel = meta?.sourceLabel ?: "Documents/Vanishly",
                    storageUri = file.uriString,
                    relativePath = file.relativePath
                )
                dao.insertDoc(entity)
                recoveredDocs++
            }
        }

        if (recoveredFolders > 0 || recoveredDocs > 0 || migratedDocs > 0) {
            persistSidecarMetadata(treeUri)
        }

        PublicSyncSummary(
            recoveredFolders = recoveredFolders,
            recoveredDocs = recoveredDocs,
            migratedDocs = migratedDocs,
            isConnectedViaSaf = isSafConnected
        )
    }

    suspend fun ensureFolderPath(segments: List<String>): Long? = withContext(Dispatchers.IO) {
        if (segments.isEmpty()) return@withContext null
        val all = dao.getAllFoldersOnce().toMutableList()
        var parentId: Long? = null
        for (rawSeg in segments) {
            val name = rawSeg.trim()
            if (name.isEmpty()) continue
            val existing = all.find { it.parentId == parentId && it.name.equals(name, ignoreCase = true) }
            parentId = if (existing != null) {
                existing.id
            } else {
                val created = DocFolderEntity(name = name, parentId = parentId)
                val newId = dao.insertFolder(created)
                all.add(created.copy(id = newId))
                newId
            }
        }
        val treeUri = getVanishlyTreeUri()
        PublicDocStorage.ensureFolderExists(context, segments, treeUri)
        persistSidecarMetadata(treeUri)
        parentId
    }

    suspend fun createFolder(name: String, parentId: Long?): Result<Long> = withContext(Dispatchers.IO) {
        val validationError = DocOrganizerHelper.validateFolderName(name)
        if (validationError != null) return@withContext Result.failure(IllegalArgumentException(validationError))
        val trimmed = name.trim()
        val all = dao.getAllFoldersOnce()
        val siblings = all.filter { it.parentId == parentId }
        if (siblings.any { it.name.equals(trimmed, ignoreCase = true) }) {
            return@withContext Result.failure(IllegalStateException("A folder named \"$trimmed\" already exists here."))
        }
        val id = dao.insertFolder(DocFolderEntity(name = trimmed, parentId = parentId))
        val treeUri = getVanishlyTreeUri()
        val segs = resolveFolderSegments(parentId, all) + trimmed
        PublicDocStorage.ensureFolderExists(context, segs, treeUri)
        persistSidecarMetadata(treeUri)
        Result.success(id)
    }

    suspend fun renameFolder(folder: DocFolderEntity, newName: String): Result<Unit> = withContext(Dispatchers.IO) {
        val validationError = DocOrganizerHelper.validateFolderName(newName)
        if (validationError != null) return@withContext Result.failure(IllegalArgumentException(validationError))
        val trimmed = newName.trim()
        val siblings = dao.getAllFoldersOnce().filter { it.parentId == folder.parentId && it.id != folder.id }
        if (siblings.any { it.name.equals(trimmed, ignoreCase = true) }) {
            return@withContext Result.failure(IllegalStateException("A folder named \"$trimmed\" already exists here."))
        }
        dao.renameFolder(folder.id, trimmed)
        val treeUri = getVanishlyTreeUri()
        val updatedFolders = dao.getAllFoldersOnce()
        val targetSegs = resolveFolderSegments(folder.id, updatedFolders)
        // Update stored files inside this folder to match the new folder name in public storage
        val docsInFolder = dao.getAllDocsOnce().filter { it.folderId == folder.id }
        for (doc in docsInFolder) {
            val moved = PublicDocStorage.moveDocument(
                context = context,
                storageUriStr = doc.storageUri,
                displayName = doc.displayName,
                mimeType = doc.mimeType,
                targetSegments = targetSegs,
                vanishlyTreeUriStr = treeUri
            )
            if (moved != null) {
                dao.updateDocLocation(doc.id, folder.id, moved.relativePath, moved.uriString, System.currentTimeMillis())
            }
        }
        persistSidecarMetadata(treeUri)
        Result.success(Unit)
    }

    /**
     * Never deletes physical user files or the Vanishly root folder — only updates hierarchy.
     */
    suspend fun deleteFolderKeepingDocs(folder: DocFolderEntity) = withContext(Dispatchers.IO) {
        val treeUri = getVanishlyTreeUri()
        val all = dao.getAllFoldersOnce()
        val targetSegs = resolveFolderSegments(folder.parentId, all)
        val docsToKeep = dao.getAllDocsOnce().filter { it.folderId == folder.id }
        for (doc in docsToKeep) {
            val moved = PublicDocStorage.moveDocument(
                context = context,
                storageUriStr = doc.storageUri,
                displayName = doc.displayName,
                mimeType = doc.mimeType,
                targetSegments = targetSegs,
                vanishlyTreeUriStr = treeUri
            )
            dao.updateDocLocation(
                id = doc.id,
                folderId = folder.parentId,
                relativePath = moved?.relativePath ?: PublicDocStorage.buildRelativePath(targetSegs),
                storageUri = moved?.uriString ?: doc.storageUri,
                now = System.currentTimeMillis()
            )
        }
        dao.reparentChildFolders(oldParentId = folder.id, newParentId = folder.parentId)
        dao.deleteFolderById(folder.id)
        persistSidecarMetadata(treeUri)
    }

    suspend fun renameDocument(
        doc: OrganizedDocEntity,
        newNameInput: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val error = DocOrganizerHelper.validateDocumentName(newNameInput, doc.displayName)
        if (error != null) return@withContext Result.failure(IllegalArgumentException(error))
        val finalName = DocOrganizerHelper.applySmartRename(newNameInput, doc.displayName)
        val duplicate = dao.findDuplicateInFolderExcluding(doc.folderId, finalName, doc.id)
        if (duplicate != null) {
            return@withContext Result.failure(IllegalStateException("\"$finalName\" already exists in this folder."))
        }
        val renamedUri = PublicDocStorage.renameDocument(context, doc.storageUri, finalName)
        dao.updateDocStorage(
            id = doc.id,
            newName = finalName,
            storageUri = renamedUri ?: doc.storageUri,
            relativePath = doc.relativePath,
            now = System.currentTimeMillis()
        )
        persistSidecarMetadata(getVanishlyTreeUri())
        Result.success(finalName)
    }

    suspend fun moveDocuments(docIds: List<Long>, targetFolderId: Long?) = withContext(Dispatchers.IO) {
        if (docIds.isEmpty()) return@withContext
        val treeUri = getVanishlyTreeUri()
        val allFolders = dao.getAllFoldersOnce()
        val targetSegs = resolveFolderSegments(targetFolderId, allFolders)
        val docs = dao.getAllDocsOnce().filter { it.id in docIds }
        for (doc in docs) {
            val moved = PublicDocStorage.moveDocument(
                context = context,
                storageUriStr = doc.storageUri,
                displayName = doc.displayName,
                mimeType = doc.mimeType,
                targetSegments = targetSegs,
                vanishlyTreeUriStr = treeUri
            )
            dao.updateDocLocation(
                id = doc.id,
                folderId = targetFolderId,
                relativePath = moved?.relativePath ?: PublicDocStorage.buildRelativePath(targetSegs),
                storageUri = moved?.uriString ?: doc.storageUri,
                now = System.currentTimeMillis()
            )
        }
        persistSidecarMetadata(treeUri)
    }

    suspend fun copyDocument(doc: OrganizedDocEntity, targetFolderId: Long?): Result<OrganizedDocEntity> =
        withContext(Dispatchers.IO) {
            val ext = DocOrganizerHelper.extractExtension(doc.displayName)
            val base = DocOrganizerHelper.extractBaseName(doc.displayName)
            var candidate = if (ext.isNotEmpty()) "${base}_copy.$ext" else "${base}_copy"
            var counter = 2
            while (dao.findDuplicateInFolder(targetFolderId, candidate) != null) {
                candidate = if (ext.isNotEmpty()) "${base}_copy_$counter.$ext" else "${base}_copy_$counter"
                counter++
            }
            val treeUri = getVanishlyTreeUri()
            val targetSegs = resolveFolderSegments(targetFolderId, dao.getAllFoldersOnce())
            val writeResult = PublicDocStorage.writeDocument(
                context = context,
                inputProvider = { openInputStreamForDoc(doc) },
                displayName = candidate,
                mimeType = doc.mimeType,
                folderSegments = targetSegs,
                vanishlyTreeUriStr = treeUri
            ).getOrElse { err ->
                return@withContext Result.failure(err)
            }
            val now = System.currentTimeMillis()
            val copy = doc.copy(
                id = 0L,
                displayName = candidate,
                storedFileName = candidate,
                folderId = targetFolderId,
                importedAtMillis = now,
                updatedAtMillis = now,
                sourceLabel = "Copy",
                storageUri = writeResult.uriString,
                relativePath = writeResult.relativePath
            )
            val newId = dao.insertDoc(copy)
            persistSidecarMetadata(treeUri)
            Result.success(copy.copy(id = newId))
        }

    suspend fun toggleFavourite(doc: OrganizedDocEntity) = withContext(Dispatchers.IO) {
        dao.setDocFavourite(doc.id, !doc.isFavourite, System.currentTimeMillis())
        persistSidecarMetadata(getVanishlyTreeUri())
    }

    suspend fun deleteDocuments(docs: List<OrganizedDocEntity>) = withContext(Dispatchers.IO) {
        if (docs.isEmpty()) return@withContext
        dao.deleteDocsByIds(docs.map { it.id })
        for (doc in docs) {
            if (!doc.storageUri.isNullOrBlank()) {
                PublicDocStorage.deleteDocument(context, doc.storageUri)
            } else {
                runCatching { File(legacyPrivateDir, doc.storedFileName).delete() }
            }
        }
        persistSidecarMetadata(getVanishlyTreeUri())
    }

    private suspend fun persistSidecarMetadata(treeUri: String?) {
        val allFolders = dao.getAllFoldersOnce()
        val folderPaths = allFolders.map { resolveFolderSegments(it.id, allFolders) }
        val allDocs = dao.getAllDocsOnce()
        val entries = allDocs.map { doc ->
            PublicMetaEntry(
                relativePath = doc.relativePath.ifBlank { PublicDocStorage.PUBLIC_ROOT_RELATIVE + "/" },
                displayName = doc.displayName,
                isFavourite = doc.isFavourite,
                sourceLabel = doc.sourceLabel
            )
        }
        PublicDocStorage.writeMetadataJson(context, treeUri, folderPaths, entries)
    }

    private fun openInputStreamForDoc(doc: OrganizedDocEntity) =
        if (!doc.storageUri.isNullOrBlank()) {
            runCatching { context.contentResolver.openInputStream(Uri.parse(doc.storageUri)) }.getOrNull()
        } else {
            val legacy = File(legacyPrivateDir, doc.storedFileName)
            if (legacy.exists()) legacy.inputStream() else null
        }

    private fun resolveReadableUri(doc: OrganizedDocEntity): Uri? {
        if (!doc.storageUri.isNullOrBlank()) {
            return runCatching { Uri.parse(doc.storageUri) }.getOrNull()
        }
        val legacy = File(legacyPrivateDir, doc.storedFileName)
        if (!legacy.exists()) return null
        return runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", legacy)
        }.getOrNull()
    }

    fun openDocument(doc: OrganizedDocEntity): OpenDocumentResult {
        val contentUri = resolveReadableUri(doc)
            ?: return OpenDocumentResult.Failed("This document file is missing from Documents/Vanishly.")
        return DocumentOpener.openDocument(context, contentUri, doc.displayName, doc.mimeType)
    }

    fun shareDocument(doc: OrganizedDocEntity): Boolean {
        val contentUri = resolveReadableUri(doc) ?: return false
        ShareHelper.shareUri(context, contentUri, doc.mimeType)
        return true
    }
}
