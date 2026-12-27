package com.example.data.repository

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream

data class PublicStorageWriteResult(
    val uriString: String,
    val relativePath: String,
    val bytesWritten: Long
)

data class DiscoveredPublicFile(
    val uriString: String,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val folderSegments: List<String>,
    val relativePath: String,
    val lastModifiedMillis: Long
)

data class PublicMetaEntry(
    val relativePath: String,
    val displayName: String,
    val isFavourite: Boolean,
    val sourceLabel: String
)

data class PublicStorageSnapshot(
    val folders: Set<List<String>>,
    val files: List<DiscoveredPublicFile>,
    val metaEntries: List<PublicMetaEntry>,
    val emptyFoldersFromMeta: List<List<String>>
)

/**
 * Manages the unified public `Documents/Vanishly/` directory in Android shared internal storage.
 *
 * - Android 10+ (API 29+): Writes via MediaStore.Files (no broad storage permission needed) so
 *   folders and documents are immediately visible in the native File Manager and survive updates,
 *   force stops, cache clears, app data clears, and uninstalls.
 * - After Clear Data / Reinstall on Android 10+, connecting the `Documents/Vanishly/` folder once
 *   via SAF (`ACTION_OPEN_DOCUMENT_TREE`) allows reading back pre-existing files and completely
 *   rebuilding Room folders, file indexes, and `.vanishly_meta.json` sidecar metadata.
 * - Android 8–9 (API 26–28): Reads/writes directly inside `Documents/Vanishly/`.
 * - Never deletes the root `Vanishly` directory during cache clear, folder deletion, or reset.
 */
object PublicDocStorage {
    const val ROOT_FOLDER_NAME = "Vanishly"
    const val PUBLIC_ROOT_RELATIVE = "Documents/$ROOT_FOLDER_NAME"
    const val META_FILE_NAME = ".vanishly_meta.json"
    private const val STREAM_BUFFER_SIZE = 32 * 1024

    fun buildRelativePath(folderSegments: List<String>): String {
        val clean = folderSegments.map { it.trim().trim('/') }.filter { it.isNotEmpty() }
        return if (clean.isEmpty()) {
            "$PUBLIC_ROOT_RELATIVE/"
        } else {
            "$PUBLIC_ROOT_RELATIVE/${clean.joinToString("/")}/"
        }
    }

    fun parseFolderSegments(relativePath: String): List<String> {
        val normalized = relativePath.replace('\\', '/').trim('/')
        val prefix = PUBLIC_ROOT_RELATIVE.lowercase()
        val lower = normalized.lowercase()
        val tail = when {
            lower == prefix -> ""
            lower.startsWith("$prefix/") -> normalized.substring(prefix.length + 1)
            lower.startsWith("vanishly/") -> normalized.substring("vanishly/".length)
            else -> return emptyList()
        }
        return tail.split('/').map { it.trim() }.filter { it.isNotEmpty() }
    }

    fun buildInitialVanishlyFolderUri(): Uri {
        val docId = "primary:$PUBLIC_ROOT_RELATIVE"
        return DocumentsContract.buildDocumentUri(
            "com.android.externalstorage.documents",
            docId
        )
    }

    fun getLegacyPublicRootDir(): File {
        val docs = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
        return File(docs, ROOT_FOLDER_NAME)
    }

    fun hasPersistedTreePermission(context: Context, treeUriStr: String?): Boolean {
        if (treeUriStr.isNullOrBlank()) return false
        val uri = runCatching { Uri.parse(treeUriStr) }.getOrNull() ?: return false
        return context.contentResolver.persistedUriPermissions.any {
            it.uri == uri && it.isReadPermission
        }
    }

    fun writeDocument(
        context: Context,
        inputProvider: () -> InputStream?,
        displayName: String,
        mimeType: String,
        folderSegments: List<String>,
        vanishlyTreeUriStr: String?
    ): Result<PublicStorageWriteResult> {
        val relPath = buildRelativePath(folderSegments)

        // 1. If user connected a SAF tree URI for Documents/Vanishly, write straight into it
        if (hasPersistedTreePermission(context, vanishlyTreeUriStr)) {
            val treeUri = Uri.parse(vanishlyTreeUriStr!!)
            val safRes = writeViaSafTree(context, treeUri, inputProvider, displayName, mimeType, folderSegments, relPath)
            if (safRes.isSuccess) return safRes
        }

        // 2. Android 10+ (API 29+): write directly via MediaStore.Files (zero permissions required)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return writeViaMediaStore(context.contentResolver, inputProvider, displayName, mimeType, relPath)
        }

        // 3. Android 7–9 fallback: direct File in public Documents/Vanishly
        return writeViaDirectFile(inputProvider, displayName, folderSegments, relPath)
    }

    private fun writeViaMediaStore(
        resolver: ContentResolver,
        inputProvider: () -> InputStream?,
        displayName: String,
        mimeType: String,
        relPath: String
    ): Result<PublicStorageWriteResult> {
        val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val itemUri = resolver.insert(collection, values)
            ?: return Result.failure(IllegalStateException("Could not create document in $relPath"))

        var bytesCopied = 0L
        return try {
            val input = inputProvider()
                ?: throw IllegalStateException("Couldn't read source document stream.")
            input.use { src ->
                val out = resolver.openOutputStream(itemUri, "w")
                    ?: throw IllegalStateException("Couldn't open output stream for $displayName.")
                out.use { dst ->
                    val buf = ByteArray(STREAM_BUFFER_SIZE)
                    while (true) {
                        val read = src.read(buf)
                        if (read <= 0) break
                        dst.write(buf, 0, read)
                        bytesCopied += read
                    }
                    dst.flush()
                }
            }
            val complete = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            resolver.update(itemUri, complete, null, null)
            Result.success(PublicStorageWriteResult(itemUri.toString(), relPath, bytesCopied))
        } catch (err: Exception) {
            runCatching { resolver.delete(itemUri, null, null) }
            Result.failure(err)
        }
    }

    private fun writeViaSafTree(
        context: Context,
        treeUri: Uri,
        inputProvider: () -> InputStream?,
        displayName: String,
        mimeType: String,
        folderSegments: List<String>,
        relPath: String
    ): Result<PublicStorageWriteResult> {
        val resolver = context.contentResolver
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: return Result.failure(IllegalStateException("Invalid Documents/Vanishly folder URI"))
        val targetDirDocId = ensureSafDirectory(resolver, treeUri, rootDocId, folderSegments)
            ?: return Result.failure(IllegalStateException("Could not create folder in Vanishly storage"))
        val targetDirUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, targetDirDocId)

        // Remove existing sibling with exact same name only when caller explicitly asked to replace
        val createdUri = runCatching {
            DocumentsContract.createDocument(resolver, targetDirUri, mimeType, displayName)
        }.getOrNull() ?: return Result.failure(IllegalStateException("Could not create $displayName in folder"))

        var bytesCopied = 0L
        return try {
            val input = inputProvider()
                ?: throw IllegalStateException("Couldn't read source document stream.")
            input.use { src ->
                val out = resolver.openOutputStream(createdUri, "w")
                    ?: throw IllegalStateException("Couldn't open output stream.")
                out.use { dst ->
                    val buf = ByteArray(STREAM_BUFFER_SIZE)
                    while (true) {
                        val read = src.read(buf)
                        if (read <= 0) break
                        dst.write(buf, 0, read)
                        bytesCopied += read
                    }
                    dst.flush()
                }
            }
            Result.success(PublicStorageWriteResult(createdUri.toString(), relPath, bytesCopied))
        } catch (err: Exception) {
            runCatching { DocumentsContract.deleteDocument(resolver, createdUri) }
            Result.failure(err)
        }
    }

    private fun writeViaDirectFile(
        inputProvider: () -> InputStream?,
        displayName: String,
        folderSegments: List<String>,
        relPath: String
    ): Result<PublicStorageWriteResult> {
        val targetDir = folderSegments.fold(getLegacyPublicRootDir()) { acc, seg -> File(acc, seg) }
        if (!targetDir.exists() && !targetDir.mkdirs()) {
            return Result.failure(IllegalStateException("Could not create $relPath"))
        }
        val destFile = File(targetDir, displayName)
        var bytesCopied = 0L
        return try {
            val input = inputProvider()
                ?: throw IllegalStateException("Couldn't read source document stream.")
            input.use { src ->
                FileOutputStream(destFile).use { dst ->
                    val buf = ByteArray(STREAM_BUFFER_SIZE)
                    while (true) {
                        val read = src.read(buf)
                        if (read <= 0) break
                        dst.write(buf, 0, read)
                        bytesCopied += read
                    }
                    dst.flush()
                }
            }
            Result.success(PublicStorageWriteResult(Uri.fromFile(destFile).toString(), relPath, bytesCopied))
        } catch (err: Exception) {
            runCatching { destFile.delete() }
            Result.failure(err)
        }
    }

    fun ensureFolderExists(
        context: Context,
        folderSegments: List<String>,
        vanishlyTreeUriStr: String?
    ) {
        if (folderSegments.isEmpty()) return
        if (hasPersistedTreePermission(context, vanishlyTreeUriStr)) {
            val treeUri = Uri.parse(vanishlyTreeUriStr!!)
            val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            if (rootDocId != null) {
                runCatching { ensureSafDirectory(context.contentResolver, treeUri, rootDocId, folderSegments) }
                return
            }
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val targetDir = folderSegments.fold(getLegacyPublicRootDir()) { acc, seg -> File(acc, seg) }
            runCatching { if (!targetDir.exists()) targetDir.mkdirs() }
        }
    }

    fun renameDocument(
        context: Context,
        storageUriStr: String?,
        newDisplayName: String
    ): String? {
        if (storageUriStr.isNullOrBlank()) return null
        val uri = runCatching { Uri.parse(storageUriStr) }.getOrNull() ?: return null
        return when (uri.scheme) {
            "content" -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && uri.authority == MediaStore.AUTHORITY) {
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, newDisplayName)
                    }
                    val updated = runCatching { context.contentResolver.update(uri, values, null, null) }.getOrDefault(0)
                    if (updated > 0) uri.toString() else null
                } else {
                    runCatching {
                        DocumentsContract.renameDocument(context.contentResolver, uri, newDisplayName)?.toString()
                    }.getOrNull()
                }
            }
            "file" -> {
                val src = File(uri.path ?: return null)
                if (!src.exists()) return null
                val dest = File(src.parentFile, newDisplayName)
                if (src.renameTo(dest)) Uri.fromFile(dest).toString() else null
            }
            else -> null
        }
    }

    fun moveDocument(
        context: Context,
        storageUriStr: String?,
        displayName: String,
        mimeType: String,
        targetSegments: List<String>,
        vanishlyTreeUriStr: String?
    ): PublicStorageWriteResult? {
        val targetRelPath = buildRelativePath(targetSegments)
        if (storageUriStr.isNullOrBlank()) return null
        val uri = runCatching { Uri.parse(storageUriStr) }.getOrNull() ?: return null

        // Fast path: MediaStore relative path update (instant zero-copy move)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && uri.scheme == "content" && uri.authority == MediaStore.AUTHORITY) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.RELATIVE_PATH, targetRelPath)
            }
            val updated = runCatching { context.contentResolver.update(uri, values, null, null) }.getOrDefault(0)
            if (updated > 0) {
                return PublicStorageWriteResult(uri.toString(), targetRelPath, -1L)
            }
        }

        // Direct File fast path
        if (uri.scheme == "file") {
            val src = File(uri.path ?: return null)
            if (src.exists()) {
                val destDir = targetSegments.fold(getLegacyPublicRootDir()) { acc, seg -> File(acc, seg) }
                if (!destDir.exists()) destDir.mkdirs()
                val dest = File(destDir, displayName)
                if (src.renameTo(dest)) {
                    return PublicStorageWriteResult(Uri.fromFile(dest).toString(), targetRelPath, dest.length())
                }
            }
        }

        // General fallback (e.g. SAF tree move): copy then delete source
        val copyRes = writeDocument(
            context = context,
            inputProvider = { context.contentResolver.openInputStream(uri) },
            displayName = displayName,
            mimeType = mimeType,
            folderSegments = targetSegments,
            vanishlyTreeUriStr = vanishlyTreeUriStr
        )
        val written = copyRes.getOrNull() ?: return null
        deleteDocument(context, storageUriStr)
        return written
    }

    fun deleteDocument(context: Context, storageUriStr: String?) {
        if (storageUriStr.isNullOrBlank()) return
        val uri = runCatching { Uri.parse(storageUriStr) }.getOrNull() ?: return
        runCatching {
            when (uri.scheme) {
                "content" -> {
                    if (uri.authority == MediaStore.AUTHORITY) {
                        context.contentResolver.delete(uri, null, null)
                    } else {
                        DocumentsContract.deleteDocument(context.contentResolver, uri)
                    }
                }
                "file" -> uri.path?.let { File(it).delete() }
            }
        }
    }

    fun scanPublicStorage(
        context: Context,
        vanishlyTreeUriStr: String?
    ): PublicStorageSnapshot {
        val discoveredFolders = LinkedHashSet<List<String>>()
        val discoveredFiles = ArrayList<DiscoveredPublicFile>()
        var metaJson: String? = null

        if (hasPersistedTreePermission(context, vanishlyTreeUriStr)) {
            val treeUri = Uri.parse(vanishlyTreeUriStr!!)
            val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            if (rootDocId != null) {
                metaJson = walkSafTree(context.contentResolver, treeUri, rootDocId, emptyList(), discoveredFolders, discoveredFiles)
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            metaJson = scanMediaStore(context.contentResolver, discoveredFolders, discoveredFiles)
        } else {
            val root = getLegacyPublicRootDir()
            if (root.exists()) {
                metaJson = walkDirectFiles(root, emptyList(), discoveredFolders, discoveredFiles)
            }
        }

        val (metaEntries, emptyFolders) = parseMetadataJson(metaJson)
        return PublicStorageSnapshot(
            folders = discoveredFolders,
            files = discoveredFiles,
            metaEntries = metaEntries,
            emptyFoldersFromMeta = emptyFolders
        )
    }

    /**
     * Persists folder list and favourite/source metadata as a lightweight JSON sidecar inside
     * `Documents/Vanishly/.vanishly_meta.json` so clearing app data or reinstalling keeps metadata intact.
     */
    fun writeMetadataJson(
        context: Context,
        vanishlyTreeUriStr: String?,
        emptyFolders: List<List<String>>,
        entries: List<PublicMetaEntry>
    ) {
        val rootJson = JSONObject().apply {
            put("schema", 1)
            put("updatedAt", System.currentTimeMillis())
            val foldersArr = JSONArray()
            emptyFolders.forEach { segs ->
                foldersArr.put(segs.joinToString("/"))
            }
            put("folders", foldersArr)
            val docsArr = JSONArray()
            entries.forEach { e ->
                docsArr.put(
                    JSONObject().apply {
                        put("path", e.relativePath)
                        put("name", e.displayName)
                        put("fav", e.isFavourite)
                        put("src", e.sourceLabel)
                    }
                )
            }
            put("docs", docsArr)
        }
        val bytes = rootJson.toString().toByteArray(Charsets.UTF_8)

        if (hasPersistedTreePermission(context, vanishlyTreeUriStr)) {
            val treeUri = Uri.parse(vanishlyTreeUriStr!!)
            val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            if (rootDocId != null) {
                runCatching {
                    val resolver = context.contentResolver
                    val existingUri = findChildDocument(resolver, treeUri, rootDocId, META_FILE_NAME)
                    val targetUri = existingUri ?: DocumentsContract.createDocument(
                        resolver,
                        DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId),
                        "application/json",
                        META_FILE_NAME
                    )
                    if (targetUri != null) {
                        resolver.openOutputStream(targetUri, "wt")?.use { it.write(bytes) }
                    }
                }
                return
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val resolver = context.contentResolver
                val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} = ? AND ${MediaStore.MediaColumns.DISPLAY_NAME} = ?"
                val args = arrayOf("$PUBLIC_ROOT_RELATIVE/", META_FILE_NAME)
                val existingUri = resolver.query(
                    collection,
                    arrayOf(MediaStore.MediaColumns._ID),
                    selection,
                    args,
                    null
                )?.use { c ->
                    if (c.moveToFirst()) {
                        Uri.withAppendedPath(collection, c.getLong(0).toString())
                    } else null
                }
                val uri = existingUri ?: resolver.insert(
                    collection,
                    ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, META_FILE_NAME)
                        put(MediaStore.MediaColumns.MIME_TYPE, "application/json")
                        put(MediaStore.MediaColumns.RELATIVE_PATH, "$PUBLIC_ROOT_RELATIVE/")
                    }
                )
                if (uri != null) {
                    resolver.openOutputStream(uri, "wt")?.use { it.write(bytes) }
                }
            }
        } else {
            runCatching {
                val root = getLegacyPublicRootDir()
                if (!root.exists()) root.mkdirs()
                File(root, META_FILE_NAME).writeBytes(bytes)
            }
        }
    }

    private fun parseMetadataJson(raw: String?): Pair<List<PublicMetaEntry>, List<List<String>>> {
        if (raw.isNullOrBlank()) return emptyList<PublicMetaEntry>() to emptyList()
        return runCatching {
            val obj = JSONObject(raw)
            val folders = mutableListOf<List<String>>()
            obj.optJSONArray("folders")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val segs = arr.optString(i).split('/').map { it.trim() }.filter { it.isNotEmpty() }
                    if (segs.isNotEmpty()) folders.add(segs)
                }
            }
            val entries = mutableListOf<PublicMetaEntry>()
            obj.optJSONArray("docs")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val d = arr.optJSONObject(i) ?: continue
                    val name = d.optString("name")
                    if (name.isNotBlank()) {
                        entries.add(
                            PublicMetaEntry(
                                relativePath = d.optString("path"),
                                displayName = name,
                                isFavourite = d.optBoolean("fav", false),
                                sourceLabel = d.optString("src", "Recovered")
                            )
                        )
                    }
                }
            }
            entries to folders
        }.getOrDefault(emptyList<PublicMetaEntry>() to emptyList())
    }

    private fun scanMediaStore(
        resolver: ContentResolver,
        foldersOut: MutableSet<List<String>>,
        filesOut: MutableList<DiscoveredPublicFile>
    ): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.RELATIVE_PATH,
            MediaStore.MediaColumns.DATE_MODIFIED
        )
        val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?"
        val args = arrayOf("$PUBLIC_ROOT_RELATIVE/%")
        var metaJson: String? = null

        runCatching {
            resolver.query(collection, projection, selection, args, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
                val sizeIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                val relIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.RELATIVE_PATH)
                val modIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)

                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameIdx) ?: continue
                    val relPath = cursor.getString(relIdx) ?: "$PUBLIC_ROOT_RELATIVE/"
                    val uri = Uri.withAppendedPath(collection, cursor.getLong(idIdx).toString())
                    if (name == META_FILE_NAME) {
                        metaJson = runCatching {
                            resolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        }.getOrNull()
                        continue
                    }
                    if (name.startsWith(".")) continue
                    val segments = parseFolderSegments(relPath)
                    if (segments.isNotEmpty()) {
                        for (depth in 1..segments.size) {
                            foldersOut.add(segments.take(depth))
                        }
                    }
                    val mime = cursor.getString(mimeIdx) ?: "application/octet-stream"
                    val size = cursor.getLong(sizeIdx).coerceAtLeast(0L)
                    val modified = cursor.getLong(modIdx) * 1000L
                    filesOut.add(
                        DiscoveredPublicFile(
                            uriString = uri.toString(),
                            displayName = name,
                            mimeType = mime,
                            sizeBytes = size,
                            folderSegments = segments,
                            relativePath = relPath,
                            lastModifiedMillis = if (modified > 0L) modified else System.currentTimeMillis()
                        )
                    )
                }
            }
        }
        return metaJson
    }

    private fun walkSafTree(
        resolver: ContentResolver,
        treeUri: Uri,
        parentDocId: String,
        currentSegments: List<String>,
        foldersOut: MutableSet<List<String>>,
        filesOut: MutableList<DiscoveredPublicFile>
    ): String? {
        var metaJson: String? = null
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )
        runCatching {
            resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)
                val modIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                while (cursor.moveToNext()) {
                    val docId = cursor.getString(idIdx) ?: continue
                    val name = cursor.getString(nameIdx) ?: continue
                    val mime = cursor.getString(mimeIdx) ?: "application/octet-stream"
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        val nextSegs = currentSegments + name
                        foldersOut.add(nextSegs)
                        val nestedMeta = walkSafTree(resolver, treeUri, docId, nextSegs, foldersOut, filesOut)
                        if (nestedMeta != null && metaJson == null) metaJson = nestedMeta
                    } else if (name == META_FILE_NAME && currentSegments.isEmpty()) {
                        val metaUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                        metaJson = runCatching {
                            resolver.openInputStream(metaUri)?.bufferedReader()?.use { it.readText() }
                        }.getOrNull()
                    } else if (!name.startsWith(".")) {
                        val fileUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                        val size = if (cursor.isNull(sizeIdx)) 0L else cursor.getLong(sizeIdx).coerceAtLeast(0L)
                        val modified = if (cursor.isNull(modIdx)) System.currentTimeMillis() else cursor.getLong(modIdx)
                        filesOut.add(
                            DiscoveredPublicFile(
                                uriString = fileUri.toString(),
                                displayName = name,
                                mimeType = mime,
                                sizeBytes = size,
                                folderSegments = currentSegments,
                                relativePath = buildRelativePath(currentSegments),
                                lastModifiedMillis = modified
                            )
                        )
                    }
                }
            }
        }
        return metaJson
    }

    private fun walkDirectFiles(
        dir: File,
        currentSegments: List<String>,
        foldersOut: MutableSet<List<String>>,
        filesOut: MutableList<DiscoveredPublicFile>
    ): String? {
        var metaJson: String? = null
        val children = dir.listFiles() ?: return null
        for (child in children) {
            if (child.isDirectory) {
                val nextSegs = currentSegments + child.name
                foldersOut.add(nextSegs)
                val nestedMeta = walkDirectFiles(child, nextSegs, foldersOut, filesOut)
                if (nestedMeta != null && metaJson == null) metaJson = nestedMeta
            } else if (child.name == META_FILE_NAME && currentSegments.isEmpty()) {
                metaJson = runCatching { child.readText() }.getOrNull()
            } else if (!child.name.startsWith(".")) {
                filesOut.add(
                    DiscoveredPublicFile(
                        uriString = Uri.fromFile(child).toString(),
                        displayName = child.name,
                        mimeType = "application/octet-stream",
                        sizeBytes = child.length().coerceAtLeast(0L),
                        folderSegments = currentSegments,
                        relativePath = buildRelativePath(currentSegments),
                        lastModifiedMillis = child.lastModified().takeIf { it > 0L } ?: System.currentTimeMillis()
                    )
                )
            }
        }
        return metaJson
    }

    private fun ensureSafDirectory(
        resolver: ContentResolver,
        treeUri: Uri,
        rootDocId: String,
        segments: List<String>
    ): String? {
        var currentDocId = rootDocId
        for (seg in segments) {
            val clean = seg.trim()
            if (clean.isEmpty()) continue
            val existingUri = findChildDocument(resolver, treeUri, currentDocId, clean, expectDir = true)
            currentDocId = if (existingUri != null) {
                DocumentsContract.getDocumentId(existingUri)
            } else {
                val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, currentDocId)
                val created = runCatching {
                    DocumentsContract.createDocument(resolver, parentUri, DocumentsContract.Document.MIME_TYPE_DIR, clean)
                }.getOrNull() ?: return null
                DocumentsContract.getDocumentId(created)
            }
        }
        return currentDocId
    }

    private fun findChildDocument(
        resolver: ContentResolver,
        treeUri: Uri,
        parentDocId: String,
        displayName: String,
        expectDir: Boolean? = null
    ): Uri? {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        return runCatching {
            resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameIdx) ?: continue
                    val mime = cursor.getString(mimeIdx) ?: ""
                    val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
                    if (name.equals(displayName, ignoreCase = true) && (expectDir == null || expectDir == isDir)) {
                        val docId = cursor.getString(idIdx)
                        return@use DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    }
                }
                null
            }
        }.getOrNull()
    }

    fun queryDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst() && !c.isNull(0)) c.getString(0) else null
            }
        }.getOrNull()
    }
}
