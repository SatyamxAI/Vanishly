package com.example.data.model

import android.net.Uri

enum class ThemeMode(val label: String) {
    DARK("Dark"),
    AMOLED("AMOLED"),
    LIGHT("Light"),
    SYSTEM("System")
}

enum class MediaCategory(val label: String) {
    ALL("All"),
    IMAGES("Images"),
    VIDEOS("Videos"),
    VIDEO_NOTES("Video Notes"),
    VOICE_NOTES("Voice Notes"),
    AUDIO("Audio"),
    DOCUMENTS("Docs"),
    GIFS("GIFs"),
    STICKERS("Stickers"),
    WALLPAPERS("Wallpapers")
}

data class DetectedAccount(
    val id: String,
    val label: String,
    val folderLabel: String = ""
) {
    companion object {
        const val MAIN_ID = "main"
        val MAIN = DetectedAccount(id = MAIN_ID, label = "Account 01")
    }
}

enum class MediaSource(val label: String) {
    WHATSAPP("WA"),
    WHATSAPP_BUSINESS("WA Business"),
    CUSTOM("Custom Folder")
}

enum class CleanerFilter(val label: String) {
    ALL("All Media"),
    LARGE_FILES("Large (>5 MB)"),
    DUPLICATES("Duplicates"),
    SIMILAR("Similar"),
    BLURRY("Blurry")
}

enum class MediaOriginFilter(val label: String) {
    ALL("All"),
    RECEIVED("Received"),
    SENT("Sent")
}

enum class DateRangeFilter(val label: String, val minAgeDays: Int) {
    ALL("Any Date", 0),
    OLDER_3M("> 3 mo", 90),
    OLDER_6M("> 6 mo", 180)
}

enum class SortOption(val label: String) {
    LARGEST("Largest"),
    NEWEST("Newest"),
    OLDEST("Oldest")
}

data class MediaFileItem(
    val uri: Uri,
    val documentId: String,
    val treeUri: Uri,
    val name: String,
    val mimeType: String,
    val category: MediaCategory,
    val source: MediaSource,
    val sizeBytes: Long,
    val lastModifiedMillis: Long,
    val parentName: String,
    val isSent: Boolean = false,
    val contentHash: String? = null,
    val duplicateGroupId: String? = null,
    val isDuplicateCopy: Boolean = false,
    val similarGroupId: String? = null,
    val isSimilarCopy: Boolean = false,
    val isBlurry: Boolean = false
)

data class StorageBreakdown(
    val deviceTotalBytes: Long = 0L,
    val deviceAvailableBytes: Long = 0L,
    val imagesBytes: Long = 0L,
    val videosBytes: Long = 0L,
    val videoNotesBytes: Long = 0L,
    val voiceNotesBytes: Long = 0L,
    val audioBytes: Long = 0L,
    val documentsBytes: Long = 0L,
    val gifsBytes: Long = 0L,
    val stickersBytes: Long = 0L,
    val wallpapersBytes: Long = 0L,
    val imageCount: Int = 0,
    val videoCount: Int = 0,
    val videoNoteCount: Int = 0,
    val voiceNoteCount: Int = 0,
    val audioCount: Int = 0,
    val documentCount: Int = 0,
    val gifCount: Int = 0,
    val stickerCount: Int = 0,
    val wallpaperCount: Int = 0,
    val duplicateCount: Int = 0,
    val duplicateWastedBytes: Long = 0L,
    val largeFilesCount: Int = 0,
    val largeFilesBytes: Long = 0L,
    val sentCount: Int = 0,
    val sentBytes: Long = 0L,
    val accessibleFoldersCount: Int = 0
) {
    val totalWhatsAppBytes: Long
        get() = imagesBytes + videosBytes + videoNotesBytes + voiceNotesBytes +
            audioBytes + documentsBytes + gifsBytes + stickersBytes + wallpapersBytes

    val totalFileCount: Int
        get() = imageCount + videoCount + videoNoteCount + voiceNoteCount +
            audioCount + documentCount + gifCount + stickerCount + wallpaperCount

    val deviceUsedBytes: Long
        get() = (deviceTotalBytes - deviceAvailableBytes).coerceAtLeast(0L)

    val deviceUsedFraction: Float
        get() = if (deviceTotalBytes > 0L) {
            (deviceUsedBytes.toFloat() / deviceTotalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
}

data class StatusItem(
    val uri: Uri,
    val documentId: String,
    val name: String,
    val mimeType: String,
    val isVideo: Boolean,
    val source: MediaSource,
    val sizeBytes: Long,
    val lastModifiedMillis: Long,
    val sourceKey: String
)

data class GrantedFolder(
    val source: MediaSource,
    val uri: Uri,
    val displayLabel: String
)
