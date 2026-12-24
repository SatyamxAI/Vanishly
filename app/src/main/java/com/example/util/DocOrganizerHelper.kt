package com.example.util

import com.example.data.local.DocFolderEntity
import com.example.data.local.OrganizedDocEntity
import java.util.Locale

enum class DocType(val label: String) {
    PDF("PDF"),
    WORD("Word"),
    EXCEL("Excel"),
    PPT("PowerPoint"),
    TEXT("Text"),
    ZIP("ZIP"),
    OTHER("Other")
}

data class FolderSuggestion(
    val folderId: Long?, // non-null when matching an existing folder
    val pathSegments: List<String>,
    val displayPath: String,
    val reason: String
)

object DocOrganizerHelper {
    private val INVALID_FILE_CHARS = Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]")
    private val MULTI_SPACE = Regex("\\s+")
    private const val MAX_NAME_LENGTH = 120

    private val KEYWORD_TO_FOLDER_HINTS = listOf(
        listOf("dbms", "sql", "database") to listOf("College", "DBMS"),
        listOf("os", "operating", "linux", "kernel") to listOf("College", "Operating Systems"),
        listOf("cn", "network", "tcp", "routing") to listOf("College", "Computer Networks"),
        listOf("dsa", "algo", "algorithm", "leetcode") to listOf("College", "DSA"),
        listOf("assignment", "homework", "lab", "practical") to listOf("College", "Assignments"),
        listOf("syllabus", "timetable", "exam", "pyq", "question") to listOf("College", "Exams"),
        listOf("project", "synopsis", "report", "thesis") to listOf("College", "Projects"),
        listOf("note", "unit", "chapter", "lecture", "module") to listOf("College", "Notes"),
        listOf("resume", "cv", "offer", "certificate") to listOf("Career", "Documents"),
        listOf("invoice", "bill", "receipt", "salary", "tax") to listOf("Personal", "Bills")
    )

    fun classifyDocType(fileName: String, mimeType: String? = null): DocType {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val mime = mimeType?.lowercase(Locale.ROOT).orEmpty()
        return when {
            ext == "pdf" || mime == "application/pdf" -> DocType.PDF
            ext in listOf("doc", "docx") || mime.contains("word") -> DocType.WORD
            ext in listOf("xls", "xlsx", "csv") || mime.contains("excel") || mime.contains("spreadsheet") || mime == "text/csv" -> DocType.EXCEL
            ext in listOf("ppt", "pptx") || mime.contains("powerpoint") || mime.contains("presentation") -> DocType.PPT
            ext == "txt" || mime.startsWith("text/") -> DocType.TEXT
            ext == "zip" || mime.contains("zip") -> DocType.ZIP
            else -> DocType.OTHER
        }
    }

    fun extractExtension(fileName: String): String {
        val trimmed = fileName.trim()
        val idx = trimmed.lastIndexOf('.')
        if (idx <= 0 || idx >= trimmed.lastIndex) return ""
        val ext = trimmed.substring(idx + 1).lowercase(Locale.ROOT)
        return if (ext.length in 1..10 && ext.all { it.isLetterOrDigit() }) ext else ""
    }

    fun extractBaseName(fileName: String): String {
        val trimmed = fileName.trim()
        val ext = extractExtension(trimmed)
        return if (ext.isNotEmpty()) trimmed.dropLast(ext.length + 1) else trimmed
    }

    fun sanitizeName(raw: String): String {
        return raw.replace(INVALID_FILE_CHARS, "_")
            .replace(MULTI_SPACE, " ")
            .trim()
            .trim('.')
            .take(MAX_NAME_LENGTH)
    }

    /**
     * Always preserves the original file extension so renaming never breaks viewer detection.
     */
    fun applySmartRename(newInput: String, originalFileName: String): String {
        val ext = extractExtension(originalFileName)
        var cleaned = sanitizeName(newInput)
        if (ext.isNotEmpty() && cleaned.lowercase(Locale.ROOT).endsWith(".$ext")) {
            cleaned = cleaned.dropLast(ext.length + 1).trim().trim('.')
        }
        if (cleaned.isBlank()) return ""
        val maxBase = (MAX_NAME_LENGTH - if (ext.isNotEmpty()) ext.length + 1 else 0).coerceAtLeast(1)
        val trimmedBase = cleaned.take(maxBase)
        return if (ext.isNotEmpty()) "$trimmedBase.$ext" else trimmedBase
    }

    fun validateFolderName(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return "Folder name cannot be empty."
        if (trimmed.length > 60) return "Folder name is too long (max 60 characters)."
        if (INVALID_FILE_CHARS.containsMatchIn(trimmed)) {
            return "Folder name cannot contain / \\ : * ? \" < > |"
        }
        if (trimmed == "." || trimmed == "..") return "Please choose a different folder name."
        return null
    }

    fun validateDocumentName(rawInput: String, originalFileName: String): String? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return "Document name cannot be empty."
        if (INVALID_FILE_CHARS.containsMatchIn(trimmed)) {
            return "Name cannot contain / \\ : * ? \" < > |"
        }
        val finalName = applySmartRename(trimmed, originalFileName)
        if (finalName.isBlank()) return "Please enter a valid document name."
        return null
    }

    fun buildFolderPathMap(folders: List<DocFolderEntity>): Map<Long, String> {
        val byId = folders.associateBy { it.id }
        val result = mutableMapOf<Long, String>()
        for (folder in folders) {
            val parts = mutableListOf<String>()
            var cursor: DocFolderEntity? = folder
            val visited = mutableSetOf<Long>()
            while (cursor != null && visited.add(cursor.id)) {
                parts.add(cursor.name)
                cursor = cursor.parentId?.let { byId[it] }
            }
            result[folder.id] = parts.reversed().joinToString(" › ")
        }
        return result
    }

    fun buildFolderBreadcrumbs(folderId: Long?, folders: List<DocFolderEntity>): List<DocFolderEntity> {
        if (folderId == null) return emptyList()
        val byId = folders.associateBy { it.id }
        val path = mutableListOf<DocFolderEntity>()
        var cursor = byId[folderId]
        val visited = mutableSetOf<Long>()
        while (cursor != null && visited.add(cursor.id)) {
            path.add(cursor)
            cursor = cursor.parentId?.let { byId[it] }
        }
        return path.reversed()
    }

    /**
     * Suggests folders strictly on-device using filename tokens, existing folders,
     * past organization patterns, and lightweight extension/keyword rules.
     */
    fun suggestFolders(
        fileName: String,
        folders: List<DocFolderEntity>,
        existingDocs: List<OrganizedDocEntity> = emptyList(),
        maxSuggestions: Int = 3
    ): List<FolderSuggestion> {
        val lowerName = fileName.lowercase(Locale.ROOT)
        val tokens = lowerName
            .replace(Regex("[^a-z0-9]+"), " ")
            .split(" ")
            .filter { it.length >= 2 }
            .toSet()
        val pathMap = buildFolderPathMap(folders)
        val suggestions = mutableListOf<FolderSuggestion>()
        val usedFolderIds = mutableSetOf<Long>()

        // 1. Direct match with existing folder names
        folders.mapNotNull { folder ->
            val fTokens = folder.name.lowercase(Locale.ROOT)
                .replace(Regex("[^a-z0-9]+"), " ")
                .split(" ")
                .filter { it.length >= 2 }
            val matched = fTokens.count { it in tokens }
            val exactContains = folder.name.length >= 3 && lowerName.contains(folder.name.lowercase(Locale.ROOT))
            val score = matched * 3 + if (exactContains) 5 else 0
            if (score > 0) folder to score else null
        }
            .sortedByDescending { it.second }
            .take(maxSuggestions)
            .forEach { (folder, _) ->
                if (usedFolderIds.add(folder.id)) {
                    val path = pathMap[folder.id] ?: folder.name
                    suggestions.add(
                        FolderSuggestion(
                            folderId = folder.id,
                            pathSegments = path.split(" › "),
                            displayPath = path,
                            reason = "Matches folder \"${folder.name}\""
                        )
                    )
                }
            }

        // 2. Previous organization patterns (docs sharing key tokens in same folder)
        if (suggestions.size < maxSuggestions && existingDocs.isNotEmpty() && tokens.isNotEmpty()) {
            val patternCounts = mutableMapOf<Long, Int>()
            for (doc in existingDocs) {
                val fId = doc.folderId ?: continue
                if (fId in usedFolderIds) continue
                val dTokens = doc.displayName.lowercase(Locale.ROOT)
                    .replace(Regex("[^a-z0-9]+"), " ")
                    .split(" ")
                    .filter { it.length >= 3 }
                    .toSet()
                val overlap = tokens.intersect(dTokens).size
                if (overlap >= 1) {
                    patternCounts[fId] = (patternCounts[fId] ?: 0) + overlap
                }
            }
            patternCounts.entries
                .sortedByDescending { it.value }
                .take(maxSuggestions - suggestions.size)
                .forEach { (fId, _) ->
                    val path = pathMap[fId] ?: return@forEach
                    if (usedFolderIds.add(fId)) {
                        suggestions.add(
                            FolderSuggestion(
                                folderId = fId,
                                pathSegments = path.split(" › "),
                                displayPath = path,
                                reason = "Similar to files you saved here"
                            )
                        )
                    }
                }
        }

        // 3. Local academic/document keyword rules (offers one-tap creation if folder doesn't exist yet)
        if (suggestions.size < maxSuggestions) {
            for ((keywords, segments) in KEYWORD_TO_FOLDER_HINTS) {
                if (keywords.any { kw -> kw in tokens || lowerName.contains(kw) }) {
                    val displayPath = segments.joinToString(" › ")
                    val alreadySuggested = suggestions.any { it.displayPath.equals(displayPath, ignoreCase = true) }
                    if (!alreadySuggested) {
                        val existingMatch = folders.find { it.name.equals(segments.last(), ignoreCase = true) }
                        if (existingMatch != null && usedFolderIds.add(existingMatch.id)) {
                            val existingPath = pathMap[existingMatch.id] ?: existingMatch.name
                            suggestions.add(
                                FolderSuggestion(
                                    folderId = existingMatch.id,
                                    pathSegments = existingPath.split(" › "),
                                    displayPath = existingPath,
                                    reason = "Suggested by filename"
                                )
                            )
                        } else if (existingMatch == null) {
                            suggestions.add(
                                FolderSuggestion(
                                    folderId = null,
                                    pathSegments = segments,
                                    displayPath = displayPath,
                                    reason = "Create suggested folder"
                                )
                            )
                        }
                    }
                    if (suggestions.size >= maxSuggestions) break
                }
            }
        }

        // 4. Extension fallback if still empty
        if (suggestions.isEmpty()) {
            val type = classifyDocType(fileName)
            val fallbackName = when (type) {
                DocType.PDF -> listOf("PDFs")
                DocType.WORD -> listOf("Word Docs")
                DocType.EXCEL -> listOf("Spreadsheets")
                DocType.PPT -> listOf("Presentations")
                DocType.ZIP -> listOf("Archives")
                else -> emptyList()
            }
            if (fallbackName.isNotEmpty()) {
                val existing = folders.find { it.name.equals(fallbackName.first(), ignoreCase = true) }
                suggestions.add(
                    FolderSuggestion(
                        folderId = existing?.id,
                        pathSegments = fallbackName,
                        displayPath = existing?.let { pathMap[it.id] ?: it.name } ?: fallbackName.first(),
                        reason = "Based on ${type.label} file type"
                    )
                )
            }
        }

        return suggestions.take(maxSuggestions)
    }

    fun isDescendantOrSelf(
        targetFolderId: Long,
        sourceFolderId: Long,
        folders: List<DocFolderEntity>
    ): Boolean {
        val byId = folders.associateBy { it.id }
        var cursorId: Long? = targetFolderId
        val visited = mutableSetOf<Long>()
        while (cursorId != null && visited.add(cursorId)) {
            if (cursorId == sourceFolderId) return true
            cursorId = byId[cursorId]?.parentId
        }
        return false
    }
}
