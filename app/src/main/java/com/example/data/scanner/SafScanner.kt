package com.example.data.scanner

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import com.example.data.model.DetectedAccount
import com.example.data.model.MediaCategory
import com.example.data.model.MediaFileItem
import com.example.data.model.MediaSource
import com.example.data.model.StatusItem
import com.example.data.model.StorageBreakdown
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.security.MessageDigest
import java.util.ArrayDeque
import java.util.Locale

data class ScanResult(
    val files: List<MediaFileItem>,
    val breakdown: StorageBreakdown,
    val detectedAccounts: List<DetectedAccount> = listOf(DetectedAccount.MAIN),
    val resolvedAccountId: String = DetectedAccount.MAIN_ID
)

data class StatusScanResult(
    val statuses: List<StatusItem>,
    val detectedAccounts: List<DetectedAccount> = listOf(DetectedAccount.MAIN),
    val resolvedAccountId: String = DetectedAccount.MAIN_ID
)

private data class SecondaryAccountRoot(
    val id: String,
    val label: String,
    val folderName: String,
    val source: MediaSource,
    val treeUri: Uri,
    val docId: String
)

class SafScanner(private val context: Context) {

    private val resolver: ContentResolver get() = context.contentResolver

    companion object {
        const val LARGE_FILE_THRESHOLD_BYTES = 5L * 1024L * 1024L // 5 MB
        private const val FULL_HASH_MAX_BYTES = 16L * 1024L * 1024L // 16 MB
        private const val SAMPLE_CHUNK_BYTES = 2 * 1024 * 1024 // 2 MB
        private const val BUFFER_BYTES = 64 * 1024 // 64 KB
        private const val MAX_TRAVERSAL_DEPTH = 6

        // Directories explicitly excluded so private databases/backups are never accessed.
        private val EXCLUDED_DIR_NAMES = setOf(
            "databases", "backups", "backup", ".trash", ".thumbnails"
        )

        private val PROJECTION = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )

        private val IMAGE_EXTS = setOf("jpg", "jpeg", "png", "webp", "heic", "heif", "bmp")
        private val VIDEO_EXTS = setOf("mp4", "mkv", "3gp", "webm", "mov", "avi", "m4v")
        private val AUDIO_EXTS = setOf("mp3", "m4a", "aac", "ogg", "opus", "wav", "amr", "flac")
        private val DOC_EXTS = setOf(
            "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "zip", "rar", "7z"
        )

        fun buildInitialUri(source: MediaSource): Uri? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
            val path = when (source) {
                MediaSource.WHATSAPP ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        "primary:Android/media/com.whatsapp"
                    } else {
                        "primary:WhatsApp"
                    }
                MediaSource.WHATSAPP_BUSINESS ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        "primary:Android/media/com.whatsapp.w4b/WhatsApp Business"
                    } else {
                        "primary:WhatsApp Business"
                    }
                MediaSource.CUSTOM -> "primary:"
            }
            return DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", path)
        }

        fun classifyCategory(
            name: String,
            mimeType: String,
            parentName: String = ""
        ): MediaCategory? {
            val lowerName = name.lowercase(Locale.ROOT)
            val lowerParent = parentName.lowercase(Locale.ROOT)
            val lowerMime = mimeType.lowercase(Locale.ROOT)
            val ext = lowerName.substringAfterLast('.', "")

            // Folder- and prefix-specific WhatsApp media types first
            if (lowerParent.contains("video note") || lowerName.startsWith("ptv-")) {
                if (lowerMime.startsWith("video/") || ext in VIDEO_EXTS) {
                    return MediaCategory.VIDEO_NOTES
                }
            }
            if (lowerParent.contains("voice note") || lowerName.startsWith("ptt-")) {
                if (lowerMime.startsWith("audio/") || ext in AUDIO_EXTS) {
                    return MediaCategory.VOICE_NOTES
                }
            }
            if (lowerParent.contains("sticker")) {
                if (ext == "webp" || lowerMime.startsWith("image/")) {
                    return MediaCategory.STICKERS
                }
            }
            if (lowerParent.contains("wallpaper")) {
                if (lowerMime.startsWith("image/") || ext in IMAGE_EXTS) {
                    return MediaCategory.WALLPAPERS
                }
            }

            if (lowerMime == "image/gif" || ext == "gif") return MediaCategory.GIFS
            if (lowerMime.startsWith("image/") || ext in IMAGE_EXTS) return MediaCategory.IMAGES
            if (lowerMime.startsWith("video/") || ext in VIDEO_EXTS) return MediaCategory.VIDEOS
            if (lowerMime.startsWith("audio/") || ext in AUDIO_EXTS) return MediaCategory.AUDIO
            if (ext in DOC_EXTS ||
                lowerMime.startsWith("application/pdf") ||
                lowerMime.startsWith("application/msword") ||
                lowerMime.startsWith("application/vnd.") ||
                lowerMime.startsWith("application/zip") ||
                lowerMime.startsWith("text/")
            ) return MediaCategory.DOCUMENTS
            return null
        }

        fun friendlyFolderLabel(uri: Uri): String {
            val docId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull()
                ?: uri.lastPathSegment
                ?: "Selected folder"
            return docId.substringAfter(':', docId).ifBlank { "Selected folder" }
        }
    }

    fun persistTreePermission(uri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            resolver.takePersistableUriPermission(uri, flags)
        }.onFailure {
            runCatching {
                resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }

    fun hasPersistedReadPermission(uriString: String?): Boolean {
        if (uriString.isNullOrBlank()) return false
        val target = Uri.parse(uriString)
        return resolver.persistedUriPermissions.any { it.uri == target && it.isReadPermission }
    }

    fun releaseTreePermission(uriString: String?) {
        if (uriString.isNullOrBlank()) return
        val target = Uri.parse(uriString)
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching { resolver.releasePersistableUriPermission(target, flags) }
    }

    suspend fun scanMedia(
        sources: List<Pair<MediaSource, Uri>>,
        activeAccountId: String = DetectedAccount.MAIN_ID
    ): ScanResult = withContext(Dispatchers.IO) {
        val deviceInfo = DeviceStorageHelper.getDeviceStorage()
        val secondaryRoots = discoverSecondaryAccounts(sources)
        val detectedAccounts = buildList {
            add(DetectedAccount.MAIN)
            secondaryRoots.forEach { sec ->
                add(DetectedAccount(id = sec.id, label = sec.label, folderLabel = sec.folderName))
            }
        }
        val selectedSecondary = secondaryRoots.find { it.id == activeAccountId }
        val resolvedAccountId = selectedSecondary?.id ?: DetectedAccount.MAIN_ID

        val collected = mutableListOf<MediaFileItem>()
        var accessibleCount = 0

        if (selectedSecondary != null) {
            accessibleCount = 1
            traverseMediaTree(
                treeUri = selectedSecondary.treeUri,
                rootDocId = selectedSecondary.docId,
                source = selectedSecondary.source,
                skipAccountsDirs = false,
                outFiles = collected
            )
        } else {
            for ((source, treeUri) in sources) {
                if (!hasPersistedReadPermission(treeUri.toString())) continue
                val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
                    ?: continue
                accessibleCount++
                traverseMediaTree(
                    treeUri = treeUri,
                    rootDocId = rootDocId,
                    source = source,
                    skipAccountsDirs = true,
                    outFiles = collected
                )
            }
        }

        val withDuplicates = markDuplicates(collected)
        val breakdown = buildBreakdown(withDuplicates, deviceInfo, accessibleCount)
        ScanResult(
            files = withDuplicates,
            breakdown = breakdown,
            detectedAccounts = detectedAccounts,
            resolvedAccountId = resolvedAccountId
        )
    }

    suspend fun scanStatuses(
        sources: List<Pair<MediaSource, Uri>>,
        activeAccountId: String = DetectedAccount.MAIN_ID,
        includeAllAccounts: Boolean = false
    ): StatusScanResult = withContext(Dispatchers.IO) {
        val secondaryRoots = discoverSecondaryAccounts(sources)
        val detectedAccounts = buildList {
            add(DetectedAccount.MAIN)
            secondaryRoots.forEach { sec ->
                add(DetectedAccount(id = sec.id, label = sec.label, folderLabel = sec.folderName))
            }
        }
        val selectedSecondary = if (includeAllAccounts) null else secondaryRoots.find { it.id == activeAccountId }
        val resolvedAccountId = selectedSecondary?.id ?: DetectedAccount.MAIN_ID
        val statuses = mutableListOf<StatusItem>()

        if (includeAllAccounts || selectedSecondary == null) {
            for ((source, treeUri) in sources) {
                if (!hasPersistedReadPermission(treeUri.toString())) continue
                val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
                    ?: continue
                val rootName = rootDocId.substringAfterLast('/').lowercase(Locale.ROOT)
                if (rootName == ".statuses" || rootName == "statuses") {
                    readStatusFolder(treeUri, rootDocId, source, DetectedAccount.MAIN_ID, statuses)
                } else {
                    findAndReadStatusFolders(
                        treeUri = treeUri,
                        rootDocId = rootDocId,
                        source = source,
                        accountId = DetectedAccount.MAIN_ID,
                        skipAccountsDirs = true,
                        outStatuses = statuses
                    )
                }
            }
        }

        if (includeAllAccounts) {
            for (sec in secondaryRoots) {
                findAndReadStatusFolders(
                    treeUri = sec.treeUri,
                    rootDocId = sec.docId,
                    source = sec.source,
                    accountId = sec.id,
                    skipAccountsDirs = false,
                    outStatuses = statuses
                )
            }
        } else if (selectedSecondary != null) {
            findAndReadStatusFolders(
                treeUri = selectedSecondary.treeUri,
                rootDocId = selectedSecondary.docId,
                source = selectedSecondary.source,
                accountId = selectedSecondary.id,
                skipAccountsDirs = false,
                outStatuses = statuses
            )
        }

        StatusScanResult(
            statuses = statuses.sortedByDescending { it.lastModifiedMillis },
            detectedAccounts = detectedAccounts,
            resolvedAccountId = resolvedAccountId
        )
    }

    /**
     * Auto-detects secondary account subfolders inside any `accounts/` directory under the granted SAF tree(s)
     * (e.g. Android/media/com.whatsapp/accounts/1/ or Android/media/com.whatsapp/WhatsApp/accounts/1/).
     * Only folders that actually contain files or subfolders are returned as additional accounts.
     */
    private fun discoverSecondaryAccounts(sources: List<Pair<MediaSource, Uri>>): List<SecondaryAccountRoot> {
        val found = mutableListOf<SecondaryAccountRoot>()
        val seenIds = HashSet<String>()

        for ((source, treeUri) in sources) {
            if (!hasPersistedReadPermission(treeUri.toString())) continue
            val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: continue

            data class Node(val docId: String, val depth: Int)
            val visited = HashSet<String>()
            val queue = ArrayDeque<Node>()
            queue.add(Node(rootDocId, 0))
            visited.add(rootDocId)

            while (queue.isNotEmpty()) {
                val node = queue.removeFirst()
                val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, node.docId)
                runCatching {
                    resolver.query(childrenUri, PROJECTION, null, null, null)?.use { cursor ->
                        val idIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                        val nameIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                        val mimeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)

                        while (cursor.moveToNext()) {
                            val docId = cursor.getString(idIdx) ?: continue
                            val name = cursor.getString(nameIdx) ?: continue
                            val mime = cursor.getString(mimeIdx) ?: ""
                            if (mime != DocumentsContract.Document.MIME_TYPE_DIR) continue
                            val lower = name.lowercase(Locale.ROOT)
                            if (lower in EXCLUDED_DIR_NAMES || lower.startsWith(".")) continue

                            if (lower == "accounts") {
                                val children = listAccountSubfolders(treeUri, docId)
                                for ((childDocId, childName) in children) {
                                    val accId = "acc_${source.name}_$childName"
                                    if (seenIds.add(accId) && folderHasContent(treeUri, childDocId)) {
                                        val indexNum = found.size + 2
                                        found.add(
                                            SecondaryAccountRoot(
                                                id = accId,
                                                label = "Account %02d".format(Locale.ROOT, indexNum),
                                                folderName = childName,
                                                source = source,
                                                treeUri = treeUri,
                                                docId = childDocId
                                            )
                                        )
                                    }
                                }
                            } else if (
                                node.depth < 2 &&
                                (lower.contains("whatsapp") || lower == "media") &&
                                visited.add(docId)
                            ) {
                                queue.add(Node(docId, node.depth + 1))
                            }
                        }
                    }
                }
            }
        }
        return found.sortedBy { it.folderName }
    }

    private fun listAccountSubfolders(treeUri: Uri, accountsDocId: String): List<Pair<String, String>> {
        val result = mutableListOf<Pair<String, String>>()
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, accountsDocId)
        runCatching {
            resolver.query(childrenUri, PROJECTION, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)

                while (cursor.moveToNext()) {
                    val docId = cursor.getString(idIdx) ?: continue
                    val name = cursor.getString(nameIdx) ?: continue
                    val mime = cursor.getString(mimeIdx) ?: ""
                    if (mime != DocumentsContract.Document.MIME_TYPE_DIR) continue
                    val lower = name.lowercase(Locale.ROOT)
                    if (lower.startsWith(".") || lower in EXCLUDED_DIR_NAMES) continue
                    result.add(docId to name)
                }
            }
        }
        return result.sortedBy { it.second }
    }

    private fun folderHasContent(treeUri: Uri, docId: String): Boolean {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
        return runCatching {
            resolver.query(childrenUri, PROJECTION, null, null, null)?.use { cursor ->
                val nameIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameIdx) ?: continue
                    val lower = name.lowercase(Locale.ROOT)
                    if (!lower.startsWith(".") && lower !in EXCLUDED_DIR_NAMES) {
                        return@use true
                    }
                }
                false
            } ?: false
        }.getOrDefault(false)
    }

    suspend fun deleteFiles(items: List<MediaFileItem>): Pair<Int, Long> = withContext(Dispatchers.IO) {
        var deletedCount = 0
        var freedBytes = 0L
        for (item in items) {
            val ok = runCatching {
                DocumentsContract.deleteDocument(resolver, item.uri)
            }.getOrDefault(false)
            if (ok) {
                deletedCount++
                freedBytes += item.sizeBytes
            }
        }
        deletedCount to freedBytes
    }

    private fun traverseMediaTree(
        treeUri: Uri,
        rootDocId: String,
        source: MediaSource,
        skipAccountsDirs: Boolean,
        outFiles: MutableList<MediaFileItem>
    ) {
        data class Node(val docId: String, val depth: Int, val parentName: String)

        val visited = HashSet<String>()
        val queue = ArrayDeque<Node>()
        queue.add(Node(rootDocId, 0, source.label))
        visited.add(rootDocId)

        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, node.docId)
            runCatching {
                resolver.query(childrenUri, PROJECTION, null, null, null)?.use { cursor ->
                    val idIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    val sizeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)
                    val modIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                    while (cursor.moveToNext()) {
                        val docId = cursor.getString(idIdx) ?: continue
                        val name = cursor.getString(nameIdx) ?: continue
                        val mime = cursor.getString(mimeIdx) ?: ""
                        val size = if (cursor.isNull(sizeIdx)) 0L else cursor.getLong(sizeIdx)
                        val modified = if (cursor.isNull(modIdx)) 0L else cursor.getLong(modIdx)

                        if (name == ".nomedia") continue

                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            val lowerName = name.lowercase(Locale.ROOT)
                            if (lowerName == ".statuses" || lowerName in EXCLUDED_DIR_NAMES) continue
                            if (skipAccountsDirs && lowerName == "accounts") continue
                            if (node.depth < MAX_TRAVERSAL_DEPTH && visited.add(docId)) {
                                queue.add(Node(docId, node.depth + 1, name))
                            }
                        } else if (size > 0L) {
                            val category = classifyCategory(name, mime, node.parentName) ?: continue
                            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                            val isSent = node.parentName.equals("Sent", ignoreCase = true) ||
                                docId.contains("/Sent/", ignoreCase = true) ||
                                docId.endsWith("/Sent", ignoreCase = true)
                            outFiles.add(
                                MediaFileItem(
                                    uri = docUri,
                                    documentId = docId,
                                    treeUri = treeUri,
                                    name = name,
                                    mimeType = mime.ifBlank { guessMime(name, category) },
                                    category = category,
                                    source = source,
                                    sizeBytes = size,
                                    lastModifiedMillis = modified,
                                    parentName = node.parentName,
                                    isSent = isSent
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    private fun findAndReadStatusFolders(
        treeUri: Uri,
        rootDocId: String,
        source: MediaSource,
        accountId: String,
        skipAccountsDirs: Boolean,
        outStatuses: MutableList<StatusItem>
    ) {
        data class Node(val docId: String, val depth: Int)

        val visited = HashSet<String>()
        val queue = ArrayDeque<Node>()
        queue.add(Node(rootDocId, 0))
        visited.add(rootDocId)

        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, node.docId)
            runCatching {
                resolver.query(childrenUri, PROJECTION, null, null, null)?.use { cursor ->
                    val idIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)

                    while (cursor.moveToNext()) {
                        val docId = cursor.getString(idIdx) ?: continue
                        val name = cursor.getString(nameIdx) ?: continue
                        val mime = cursor.getString(mimeIdx) ?: ""
                        if (mime != DocumentsContract.Document.MIME_TYPE_DIR) continue
                        val lower = name.lowercase(Locale.ROOT)
                        if (skipAccountsDirs && lower == "accounts") continue
                        if (lower == ".statuses") {
                            readStatusFolder(treeUri, docId, source, accountId, outStatuses)
                        } else if (
                            node.depth < 4 &&
                            lower !in EXCLUDED_DIR_NAMES &&
                            (lower == "media" || lower.contains("whatsapp") || lower == "statuses") &&
                            visited.add(docId)
                        ) {
                            queue.add(Node(docId, node.depth + 1))
                        }
                    }
                }
            }
        }
    }

    private fun readStatusFolder(
        treeUri: Uri,
        statusDirDocId: String,
        source: MediaSource,
        accountId: String,
        outStatuses: MutableList<StatusItem>
    ) {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, statusDirDocId)
        runCatching {
            resolver.query(childrenUri, PROJECTION, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)
                val modIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                while (cursor.moveToNext()) {
                    val docId = cursor.getString(idIdx) ?: continue
                    val name = cursor.getString(nameIdx) ?: continue
                    val mime = cursor.getString(mimeIdx) ?: ""
                    val size = if (cursor.isNull(sizeIdx)) 0L else cursor.getLong(sizeIdx)
                    val modified = if (cursor.isNull(modIdx)) 0L else cursor.getLong(modIdx)

                    if (name.startsWith(".") || mime == DocumentsContract.Document.MIME_TYPE_DIR || size <= 0L) {
                        continue
                    }
                    val category = classifyCategory(name, mime) ?: continue
                    if (category != MediaCategory.IMAGES && category != MediaCategory.VIDEOS && category != MediaCategory.GIFS) {
                        continue
                    }
                    val isVideo = category == MediaCategory.VIDEOS
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    val sourceKey = if (accountId == DetectedAccount.MAIN_ID) {
                        "${source.name}|$name|$size"
                    } else {
                        "$accountId|${source.name}|$name|$size"
                    }
                    outStatuses.add(
                        StatusItem(
                            uri = docUri,
                            documentId = docId,
                            name = name,
                            mimeType = mime.ifBlank { if (isVideo) "video/mp4" else "image/jpeg" },
                            isVideo = isVideo,
                            source = source,
                            sizeBytes = size,
                            lastModifiedMillis = modified,
                            sourceKey = sourceKey
                        )
                    )
                }
            }
        }
    }

    private fun markDuplicates(files: List<MediaFileItem>): List<MediaFileItem> {
        // Pass 1: group by exact byte size to avoid hashing unique files.
        val candidates = files.groupBy { it.sizeBytes }.filterValues { it.size > 1 }
        if (candidates.isEmpty()) return files

        // Pass 2: compute SHA-256 only for size collisions.
        val hashByUri = HashMap<String, String>()
        for ((size, group) in candidates) {
            if (size <= 0L) continue
            for (item in group) {
                val hash = computeFastSha256(item.uri, size)
                if (hash != null) hashByUri[item.uri.toString()] = hash
            }
        }

        val groupsByHash = files
            .mapNotNull { item ->
                val h = hashByUri[item.uri.toString()] ?: return@mapNotNull null
                h to item
            }
            .groupBy({ it.first }, { it.second })
            .filterValues { it.size > 1 }

        if (groupsByHash.isEmpty()) return files

        val dupMeta = HashMap<String, Pair<String, Boolean>>()
        for ((hash, items) in groupsByHash) {
            // Keep oldest copy as "original"; newer copies marked as redundant duplicate copies.
            val sorted = items.sortedBy { it.lastModifiedMillis }
            sorted.forEachIndexed { idx, item ->
                dupMeta[item.uri.toString()] = hash.take(12) to (idx > 0)
            }
        }

        return files.map { item ->
            val meta = dupMeta[item.uri.toString()]
            if (meta != null) {
                item.copy(
                    contentHash = hashByUri[item.uri.toString()],
                    duplicateGroupId = meta.first,
                    isDuplicateCopy = meta.second
                )
            } else {
                item
            }
        }
    }

    private fun computeFastSha256(uri: Uri, sizeBytes: Long): String? {
        return runCatching {
            val digest = MessageDigest.getInstance("SHA-256")
            if (sizeBytes <= FULL_HASH_MAX_BYTES) {
                resolver.openInputStream(uri)?.use { input ->
                    updateDigest(digest, input)
                } ?: return null
            } else {
                // Fast fingerprint for very large videos: size + first 2 MB + skip middle check.
                digest.update(sizeBytes.toString().toByteArray())
                resolver.openInputStream(uri)?.use { input ->
                    val buf = ByteArray(BUFFER_BYTES)
                    var remaining = SAMPLE_CHUNK_BYTES
                    while (remaining > 0) {
                        val read = input.read(buf, 0, minOf(buf.size, remaining))
                        if (read <= 0) break
                        digest.update(buf, 0, read)
                        remaining -= read
                    }
                } ?: return null
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }.getOrNull()
    }

    private fun updateDigest(digest: MessageDigest, input: InputStream) {
        val buf = ByteArray(BUFFER_BYTES)
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            digest.update(buf, 0, read)
        }
    }

    private fun buildBreakdown(
        files: List<MediaFileItem>,
        deviceInfo: DeviceStorageInfo,
        accessibleFoldersCount: Int
    ): StorageBreakdown {
        var imgBytes = 0L; var imgCount = 0
        var vidBytes = 0L; var vidCount = 0
        var vidNoteBytes = 0L; var vidNoteCount = 0
        var voiceNoteBytes = 0L; var voiceNoteCount = 0
        var audBytes = 0L; var audCount = 0
        var docBytes = 0L; var docCount = 0
        var gifBytes = 0L; var gifCount = 0
        var stickerBytes = 0L; var stickerCount = 0
        var wallpaperBytes = 0L; var wallpaperCount = 0
        var dupCount = 0; var dupWasted = 0L
        var largeCount = 0; var largeBytes = 0L
        var sentCount = 0; var sentBytes = 0L

        for (file in files) {
            when (file.category) {
                MediaCategory.IMAGES -> { imgBytes += file.sizeBytes; imgCount++ }
                MediaCategory.VIDEOS -> { vidBytes += file.sizeBytes; vidCount++ }
                MediaCategory.VIDEO_NOTES -> { vidNoteBytes += file.sizeBytes; vidNoteCount++ }
                MediaCategory.VOICE_NOTES -> { voiceNoteBytes += file.sizeBytes; voiceNoteCount++ }
                MediaCategory.AUDIO -> { audBytes += file.sizeBytes; audCount++ }
                MediaCategory.DOCUMENTS -> { docBytes += file.sizeBytes; docCount++ }
                MediaCategory.GIFS -> { gifBytes += file.sizeBytes; gifCount++ }
                MediaCategory.STICKERS -> { stickerBytes += file.sizeBytes; stickerCount++ }
                MediaCategory.WALLPAPERS -> { wallpaperBytes += file.sizeBytes; wallpaperCount++ }
                MediaCategory.ALL -> Unit
            }
            if (file.isDuplicateCopy) {
                dupCount++
                dupWasted += file.sizeBytes
            }
            if (file.sizeBytes >= LARGE_FILE_THRESHOLD_BYTES) {
                largeCount++
                largeBytes += file.sizeBytes
            }
            if (file.isSent) {
                sentCount++
                sentBytes += file.sizeBytes
            }
        }

        return StorageBreakdown(
            deviceTotalBytes = deviceInfo.totalBytes,
            deviceAvailableBytes = deviceInfo.availableBytes,
            imagesBytes = imgBytes,
            videosBytes = vidBytes,
            videoNotesBytes = vidNoteBytes,
            voiceNotesBytes = voiceNoteBytes,
            audioBytes = audBytes,
            documentsBytes = docBytes,
            gifsBytes = gifBytes,
            stickersBytes = stickerBytes,
            wallpapersBytes = wallpaperBytes,
            imageCount = imgCount,
            videoCount = vidCount,
            videoNoteCount = vidNoteCount,
            voiceNoteCount = voiceNoteCount,
            audioCount = audCount,
            documentCount = docCount,
            gifCount = gifCount,
            stickerCount = stickerCount,
            wallpaperCount = wallpaperCount,
            duplicateCount = dupCount,
            duplicateWastedBytes = dupWasted,
            largeFilesCount = largeCount,
            largeFilesBytes = largeBytes,
            sentCount = sentCount,
            sentBytes = sentBytes,
            accessibleFoldersCount = accessibleFoldersCount
        )
    }

    private fun guessMime(name: String, category: MediaCategory): String {
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return when (category) {
            MediaCategory.GIFS -> "image/gif"
            MediaCategory.STICKERS -> if (ext == "webp") "image/webp" else "image/png"
            MediaCategory.IMAGES, MediaCategory.WALLPAPERS ->
                if (ext == "png") "image/png" else if (ext == "webp") "image/webp" else "image/jpeg"
            MediaCategory.VIDEOS, MediaCategory.VIDEO_NOTES -> "video/mp4"
            MediaCategory.AUDIO, MediaCategory.VOICE_NOTES -> "audio/*"
            MediaCategory.DOCUMENTS -> if (ext == "pdf") "application/pdf" else "application/octet-stream"
            MediaCategory.ALL -> "*/*"
        }
    }
}
