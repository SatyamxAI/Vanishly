package com.example.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import java.util.Locale

sealed interface OpenDocumentResult {
    data object Opened : OpenDocumentResult
    data object NoCompatibleApp : OpenDocumentResult
    data class Failed(val message: String) : OpenDocumentResult
}

object DocumentOpener {
    const val NO_COMPATIBLE_APP_MESSAGE =
        "No compatible app found to open this document. Please install a document viewer."
    const val NO_COMPATIBLE_AUDIO_APP_MESSAGE =
        "No compatible app found to play this audio file. Please install an audio player."

    private val SUPPORTED_DOC_MIME_BY_EXT = mapOf(
        "pdf" to "application/pdf",
        "doc" to "application/msword",
        "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "xls" to "application/vnd.ms-excel",
        "xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "ppt" to "application/vnd.ms-powerpoint",
        "pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        "txt" to "text/plain",
        "csv" to "text/csv",
        "zip" to "application/zip"
    )

    private val SUPPORTED_AUDIO_MIME_BY_EXT = mapOf(
        "mp3" to "audio/mpeg",
        "m4a" to "audio/mp4",
        "aac" to "audio/aac",
        "ogg" to "audio/ogg",
        "opus" to "audio/ogg",
        "wav" to "audio/wav",
        "amr" to "audio/amr",
        "flac" to "audio/flac"
    )

    fun resolveDocumentMimeType(fileName: String, fallbackMime: String? = null): String {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        SUPPORTED_DOC_MIME_BY_EXT[ext]?.let { return it }
        if (!fallbackMime.isNullOrBlank() && fallbackMime != "*/*" && fallbackMime != "application/octet-stream") {
            return fallbackMime
        }
        val mapped = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
        return mapped ?: "application/octet-stream"
    }

    fun resolveAudioMimeType(fileName: String, fallbackMime: String? = null): String {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        SUPPORTED_AUDIO_MIME_BY_EXT[ext]?.let { return it }
        if (!fallbackMime.isNullOrBlank() && fallbackMime.startsWith("audio/")) {
            return fallbackMime
        }
        val mapped = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
        return if (mapped != null && mapped.startsWith("audio/")) mapped else "audio/*"
    }

    fun isSupportedDocument(fileName: String, mimeType: String? = null): Boolean {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (ext in SUPPORTED_DOC_MIME_BY_EXT) return true
        val lowerMime = mimeType?.lowercase(Locale.ROOT).orEmpty()
        return lowerMime in SUPPORTED_DOC_MIME_BY_EXT.values || lowerMime.startsWith("text/")
    }

    fun isSupportedAudio(fileName: String, mimeType: String? = null): Boolean {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (ext in SUPPORTED_AUDIO_MIME_BY_EXT) return true
        val lowerMime = mimeType?.lowercase(Locale.ROOT).orEmpty()
        return lowerMime.startsWith("audio/")
    }

    /**
     * Calls startActivity(ACTION_VIEW) directly (NO Intent.createChooser wrapper) so Android shows
     * the native app resolver sheet with "Just once" / "Always" buttons.
     */
    fun openDocument(
        context: Context,
        uri: Uri,
        fileName: String,
        fallbackMime: String? = null
    ): OpenDocumentResult {
        val mimeType = resolveDocumentMimeType(fileName, fallbackMime)
        return launchExternalView(
            context = context,
            uri = uri,
            mimeType = mimeType,
            permissionError = "Permission denied while opening this document."
        )
    }

    /**
     * Opens audio and voice notes using Android's native app resolver ("Just once" / "Always").
     */
    fun openAudio(
        context: Context,
        uri: Uri,
        fileName: String,
        fallbackMime: String? = null
    ): OpenDocumentResult {
        val mimeType = resolveAudioMimeType(fileName, fallbackMime)
        return launchExternalView(
            context = context,
            uri = uri,
            mimeType = mimeType,
            permissionError = "Permission denied while opening this audio file."
        )
    }

    private fun launchExternalView(
        context: Context,
        uri: Uri,
        mimeType: String,
        permissionError: String
    ): OpenDocumentResult {
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(viewIntent)
            OpenDocumentResult.Opened
        } catch (_: ActivityNotFoundException) {
            OpenDocumentResult.NoCompatibleApp
        } catch (_: SecurityException) {
            OpenDocumentResult.Failed(permissionError)
        } catch (_: Throwable) {
            OpenDocumentResult.NoCompatibleApp
        }
    }
}
