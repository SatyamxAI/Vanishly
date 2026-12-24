package com.example

import com.example.data.local.DocFolderEntity
import com.example.data.local.OrganizedDocEntity
import com.example.data.model.MediaCategory
import com.example.data.scanner.SafScanner
import com.example.util.DocOrganizerHelper
import com.example.util.DocType
import com.example.util.Formatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WACleanUnitTest {

    @Test
    fun formatBytes_scalesCleanly() {
        assertEquals("0 B", Formatters.formatBytes(0L))
        assertEquals("512 B", Formatters.formatBytes(512L))
        assertEquals("1 KB", Formatters.formatBytes(1024L))
        assertEquals("1.5 MB", Formatters.formatBytes((1.5 * 1024 * 1024).toLong()))
        assertEquals("2 GB", Formatters.formatBytes(2L * 1024 * 1024 * 1024))
    }

    @Test
    fun formatCountdown_handlesProtectionAndExpiry() {
        val now = 1_000_000_000L
        assertEquals(
            "Saved permanently",
            Formatters.formatCountdown(now - 1000L, now, isFavourite = false, isPermanent = true)
        )
        assertEquals(
            "Protected (Favourite)",
            Formatters.formatCountdown(now - 1000L, now, isFavourite = true, isPermanent = false)
        )
        assertEquals(
            "Expired",
            Formatters.formatCountdown(now - 1000L, now)
        )
        assertEquals(
            "6d 12h left",
            Formatters.formatCountdown(now + 6 * Formatters.DAY_MILLIS + 12 * Formatters.HOUR_MILLIS, now)
        )
        assertEquals(
            "5h 30m left",
            Formatters.formatCountdown(now + 5 * Formatters.HOUR_MILLIS + 30 * Formatters.MINUTE_MILLIS, now)
        )
    }

    @Test
    fun isExpiringSoon_onlyWithin24HoursAndUnprotected() {
        val now = 1_000_000_000L
        assertTrue(Formatters.isExpiringSoon(now + 2 * Formatters.HOUR_MILLIS, now))
        assertFalse(Formatters.isExpiringSoon(now + 2 * Formatters.DAY_MILLIS, now))
        assertFalse(Formatters.isExpiringSoon(now + 2 * Formatters.HOUR_MILLIS, now, isFavourite = true))
        assertFalse(Formatters.isExpiringSoon(now + 2 * Formatters.HOUR_MILLIS, now, isPermanent = true))
        assertFalse(Formatters.isExpiringSoon(now - 100L, now))
    }

    @Test
    fun classifyCategory_identifiesWhatsAppMediaTypes() {
        assertEquals(MediaCategory.IMAGES, SafScanner.classifyCategory("IMG-20261223-WA0001.jpg", "image/jpeg"))
        assertEquals(MediaCategory.GIFS, SafScanner.classifyCategory("VID-WA0002.gif", "image/gif"))
        assertEquals(MediaCategory.VIDEOS, SafScanner.classifyCategory("VID-20261223-WA0003.mp4", "video/mp4"))
        assertEquals(MediaCategory.AUDIO, SafScanner.classifyCategory("AUD-20261223-WA0004.mp3", "audio/mpeg"))
        assertEquals(MediaCategory.VOICE_NOTES, SafScanner.classifyCategory("PTT-20261223-WA0004.opus", "audio/ogg"))
        assertEquals(MediaCategory.VIDEO_NOTES, SafScanner.classifyCategory("PTV-20261223-WA0005.mp4", "video/mp4"))
        assertEquals(
            MediaCategory.VIDEO_NOTES,
            SafScanner.classifyCategory("note.mp4", "video/mp4", parentName = "WhatsApp Video Notes")
        )
        assertEquals(
            MediaCategory.STICKERS,
            SafScanner.classifyCategory("STK-20261223-WA0001.webp", "image/webp", parentName = "WhatsApp Stickers")
        )
        assertEquals(
            MediaCategory.WALLPAPERS,
            SafScanner.classifyCategory("wp_dark.jpg", "image/jpeg", parentName = "WallPapers")
        )
        assertEquals(MediaCategory.DOCUMENTS, SafScanner.classifyCategory("Invoice.pdf", "application/pdf"))
        assertNull(SafScanner.classifyCategory("msgstore.db.crypt14", "application/octet-stream"))
    }

    @Test
    fun safeFileName_stripsUnsafeChars() {
        assertEquals("my_status_1.jpg", Formatters.safeFileName("my status:1?.jpg", "jpg"))
        assertEquals("clip.mp4", Formatters.safeFileName("clip", "mp4"))
    }

    @Test
    fun documentOpener_resolvesAllRequiredMimeTypes() {
        assertEquals("application/pdf", com.example.util.DocumentOpener.resolveDocumentMimeType("file.pdf"))
        assertEquals("application/msword", com.example.util.DocumentOpener.resolveDocumentMimeType("file.doc"))
        assertEquals(
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            com.example.util.DocumentOpener.resolveDocumentMimeType("file.docx")
        )
        assertEquals("application/vnd.ms-excel", com.example.util.DocumentOpener.resolveDocumentMimeType("file.xls"))
        assertEquals(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            com.example.util.DocumentOpener.resolveDocumentMimeType("file.xlsx")
        )
        assertEquals("application/vnd.ms-powerpoint", com.example.util.DocumentOpener.resolveDocumentMimeType("file.ppt"))
        assertEquals(
            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            com.example.util.DocumentOpener.resolveDocumentMimeType("file.pptx")
        )
        assertEquals("text/plain", com.example.util.DocumentOpener.resolveDocumentMimeType("notes.txt"))
        assertEquals("text/csv", com.example.util.DocumentOpener.resolveDocumentMimeType("data.csv"))
        assertTrue(com.example.util.DocumentOpener.isSupportedDocument("report.PDF"))
        assertTrue(com.example.util.DocumentOpener.isSupportedDocument("sheet.xlsx"))
        assertFalse(com.example.util.DocumentOpener.isSupportedDocument("photo.jpg", "image/jpeg"))
    }

    @Test
    fun documentOpener_resolvesAudioAndVoiceNotesMimeTypes() {
        assertEquals("audio/mpeg", com.example.util.DocumentOpener.resolveAudioMimeType("track.mp3"))
        assertEquals("audio/mp4", com.example.util.DocumentOpener.resolveAudioMimeType("clip.m4a"))
        assertEquals("audio/ogg", com.example.util.DocumentOpener.resolveAudioMimeType("PTT-20261223.opus"))
        assertEquals("audio/ogg", com.example.util.DocumentOpener.resolveAudioMimeType("voice.ogg"))
        assertEquals("audio/wav", com.example.util.DocumentOpener.resolveAudioMimeType("sound.wav"))
        assertTrue(com.example.util.DocumentOpener.isSupportedAudio("PTT-001.opus"))
        assertTrue(com.example.util.DocumentOpener.isSupportedAudio("audio.m4a"))
        assertFalse(com.example.util.DocumentOpener.isSupportedAudio("doc.pdf", "application/pdf"))
    }

    @Test
    fun updateChecker_comparesSemanticVersionsAccurately() {
        assertTrue(com.example.util.UpdateChecker.isNewerVersion("v1.1.0", "1.0"))
        assertTrue(com.example.util.UpdateChecker.isNewerVersion("2.0", "1.9.9"))
        assertTrue(com.example.util.UpdateChecker.isNewerVersion("1.0.1", "1.0"))
        assertFalse(com.example.util.UpdateChecker.isNewerVersion("v1.0.0", "1.0"))
        assertFalse(com.example.util.UpdateChecker.isNewerVersion("1.0", "1.0"))
        assertFalse(com.example.util.UpdateChecker.isNewerVersion("0.9.5", "1.0"))
    }

    @Test
    fun documentOpener_supportsZipArchives() {
        assertEquals("application/zip", com.example.util.DocumentOpener.resolveDocumentMimeType("notes.zip"))
        assertTrue(com.example.util.DocumentOpener.isSupportedDocument("assignment.ZIP"))
    }

    @Test
    fun docOrganizer_classifiesDocumentTypes() {
        assertEquals(DocType.PDF, DocOrganizerHelper.classifyDocType("unit1.pdf"))
        assertEquals(DocType.WORD, DocOrganizerHelper.classifyDocType("report.docx"))
        assertEquals(DocType.EXCEL, DocOrganizerHelper.classifyDocType("marks.xlsx"))
        assertEquals(DocType.PPT, DocOrganizerHelper.classifyDocType("slides.pptx"))
        assertEquals(DocType.TEXT, DocOrganizerHelper.classifyDocType("notes.txt"))
        assertEquals(DocType.ZIP, DocOrganizerHelper.classifyDocType("code.zip"))
    }

    @Test
    fun docOrganizer_smartRenamePreservesExtensionAndSanitizes() {
        assertEquals(
            "DBMS_Unit_1.pdf",
            DocOrganizerHelper.applySmartRename("DBMS_Unit_1", "DOC-20261223-WA0001.pdf")
        )
        assertEquals(
            "DBMS_Unit_1.pdf",
            DocOrganizerHelper.applySmartRename("DBMS_Unit_1.pdf", "DOC-20261223-WA0001.pdf")
        )
        assertEquals(
            "Lab_1_Notes.docx",
            DocOrganizerHelper.applySmartRename("Lab:1?Notes", "draft.docx")
        )
    }

    @Test
    fun docOrganizer_validatesFolderAndDocumentNames() {
        assertNull(DocOrganizerHelper.validateFolderName("College Notes"))
        assertNotNull(DocOrganizerHelper.validateFolderName(""))
        assertNotNull(DocOrganizerHelper.validateFolderName("Bad/Folder"))
        assertNull(DocOrganizerHelper.validateDocumentName("Lecture 1", "file.pdf"))
        assertNotNull(DocOrganizerHelper.validateDocumentName("Bad:Name", "file.pdf"))
    }

    @Test
    fun docOrganizer_buildsPathsAndBreadcrumbs() {
        val college = DocFolderEntity(id = 1L, name = "College", parentId = null, createdAtMillis = 0L)
        val sem5 = DocFolderEntity(id = 2L, name = "Sem 5", parentId = 1L, createdAtMillis = 0L)
        val dbms = DocFolderEntity(id = 3L, name = "DBMS", parentId = 2L, createdAtMillis = 0L)
        val folders = listOf(college, sem5, dbms)

        val paths = DocOrganizerHelper.buildFolderPathMap(folders)
        assertEquals("College › Sem 5 › DBMS", paths[3L])

        val crumbs = DocOrganizerHelper.buildFolderBreadcrumbs(3L, folders)
        assertEquals(listOf("College", "Sem 5", "DBMS"), crumbs.map { it.name })
        assertTrue(DocOrganizerHelper.isDescendantOrSelf(3L, 1L, folders))
        assertFalse(DocOrganizerHelper.isDescendantOrSelf(1L, 3L, folders))
    }

    @Test
    fun docOrganizer_suggestsFoldersOnDevice() {
        val college = DocFolderEntity(id = 1L, name = "College", parentId = null, createdAtMillis = 0L)
        val dbms = DocFolderEntity(id = 2L, name = "DBMS", parentId = 1L, createdAtMillis = 0L)
        val existingDoc = OrganizedDocEntity(
            id = 10L,
            displayName = "Operating_Systems_Unit1.pdf",
            storedFileName = "10.pdf",
            mimeType = "application/pdf",
            docType = DocType.PDF.name,
            sizeBytes = 1024L,
            folderId = 1L,
            sourceLabel = "WhatsApp Share",
            importedAtMillis = 0L,
            isFavourite = false
        )

        val matchExisting = DocOrganizerHelper.suggestFolders(
            fileName = "DBMS_Unit_2_Notes.pdf",
            folders = listOf(college, dbms),
            existingDocs = listOf(existingDoc)
        )
        assertTrue(matchExisting.any { it.folderId == 2L && it.displayPath == "College › DBMS" })

        val ruleSuggestion = DocOrganizerHelper.suggestFolders(
            fileName = "DBMS_Assignment_1.pdf",
            folders = emptyList(),
            existingDocs = emptyList()
        )
        assertTrue(ruleSuggestion.any { it.folderId == null && it.displayPath == "College › DBMS" })
    }

    @Test
    fun publicDocStorage_buildsAndParsesRelativePaths() {
        assertEquals(
            "Documents/Vanishly/",
            com.example.data.repository.PublicDocStorage.buildRelativePath(emptyList())
        )
        assertEquals(
            "Documents/Vanishly/College/DBMS/",
            com.example.data.repository.PublicDocStorage.buildRelativePath(listOf("College", "DBMS"))
        )
        assertEquals(
            listOf("College", "DBMS"),
            com.example.data.repository.PublicDocStorage.parseFolderSegments("Documents/Vanishly/College/DBMS/")
        )
        assertEquals(
            emptyList<String>(),
            com.example.data.repository.PublicDocStorage.parseFolderSegments("Documents/Vanishly/")
        )
    }

    @Test
    fun developerInfo_usesUpdatedSupportEmail() {
        assertEquals("dev.satyam@proton.me", com.example.util.DeveloperInfo.SUPPORT_EMAIL)
    }
}
