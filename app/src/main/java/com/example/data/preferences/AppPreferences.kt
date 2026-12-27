package com.example.data.preferences

import android.content.Context
import android.content.SharedPreferences
import com.example.data.model.DetectedAccount
import com.example.data.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class UserSettings(
    val themeMode: ThemeMode = ThemeMode.AMOLED,
    val activeAccountId: String = DetectedAccount.MAIN_ID,
    val whatsAppTreeUri: String? = null,
    val whatsAppBusinessTreeUri: String? = null,
    val customMediaTreeUri: String? = null,
    val customSaveTreeUri: String? = null,
    val vanishlyStorageTreeUri: String? = null,
    val lastScanTimestamp: Long = 0L,
    val lastCleanedBytes: Long = 0L,
    // Auto Catch preferences
    val autoCatchEnabled: Boolean = false,
    val autoCatchImages: Boolean = true,
    val autoCatchVideos: Boolean = true,
    val autoCatchNotifications: Boolean = true,
    val autoCatchLastScanMillis: Long = 0L,
    val autoCatchTotalSaved: Int = 0,
    val autoCatchProcessedKeys: Set<String> = emptySet()
) {
    val hasAnyMediaFolder: Boolean
        get() = !whatsAppTreeUri.isNullOrBlank() ||
            !whatsAppBusinessTreeUri.isNullOrBlank() ||
            !customMediaTreeUri.isNullOrBlank()
}

/**
 * Lightweight SharedPreferences-backed settings store (zero DataStore/Protobuf overhead).
 * Exposes a reactive StateFlow so all Compose collectors update immediately.
 */
class AppPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(readSnapshot())
    val settings: Flow<UserSettings> = _settings.asStateFlow()

    private fun readSnapshot(): UserSettings {
        val themeName = prefs.getString(Keys.THEME_MODE, ThemeMode.AMOLED.name) ?: ThemeMode.AMOLED.name
        val themeMode = runCatching { ThemeMode.valueOf(themeName) }.getOrDefault(ThemeMode.AMOLED)
        val activeAccountId = prefs.getString(Keys.ACTIVE_ACCOUNT, DetectedAccount.MAIN_ID)
            ?.ifBlank { DetectedAccount.MAIN_ID }
            ?: DetectedAccount.MAIN_ID
        return UserSettings(
            themeMode = themeMode,
            activeAccountId = activeAccountId,
            whatsAppTreeUri = prefs.getString(Keys.WHATSAPP_TREE_URI, null),
            whatsAppBusinessTreeUri = prefs.getString(Keys.WA_BUSINESS_TREE_URI, null),
            customMediaTreeUri = prefs.getString(Keys.CUSTOM_MEDIA_TREE_URI, null),
            customSaveTreeUri = prefs.getString(Keys.CUSTOM_SAVE_TREE_URI, null),
            vanishlyStorageTreeUri = prefs.getString(Keys.VANISHLY_STORAGE_TREE_URI, null),
            lastScanTimestamp = prefs.getLong(Keys.LAST_SCAN_TIMESTAMP, 0L),
            lastCleanedBytes = prefs.getLong(Keys.LAST_CLEANED_BYTES, 0L),
            autoCatchEnabled = prefs.getBoolean(Keys.AUTO_CATCH_ENABLED, false),
            autoCatchImages = prefs.getBoolean(Keys.AUTO_CATCH_IMAGES, true),
            autoCatchVideos = prefs.getBoolean(Keys.AUTO_CATCH_VIDEOS, true),
            autoCatchNotifications = prefs.getBoolean(Keys.AUTO_CATCH_NOTIFICATIONS, true),
            autoCatchLastScanMillis = prefs.getLong(Keys.AUTO_CATCH_LAST_SCAN, 0L),
            autoCatchTotalSaved = prefs.getInt(Keys.AUTO_CATCH_TOTAL_SAVED, 0),
            autoCatchProcessedKeys = prefs.getStringSet(Keys.AUTO_CATCH_PROCESSED_KEYS, emptySet())
                ?.toSet()
                .orEmpty()
        )
    }

    private fun update(block: SharedPreferences.Editor.() -> Unit) {
        prefs.edit().apply(block).apply()
        _settings.value = readSnapshot()
    }

    fun setThemeMode(mode: ThemeMode) {
        update { putString(Keys.THEME_MODE, mode.name) }
    }

    fun setActiveAccountId(accountId: String) {
        update { putString(Keys.ACTIVE_ACCOUNT, accountId.ifBlank { DetectedAccount.MAIN_ID }) }
    }

    fun setWhatsAppTreeUri(uri: String?) {
        update {
            if (uri == null) remove(Keys.WHATSAPP_TREE_URI)
            else putString(Keys.WHATSAPP_TREE_URI, uri)
        }
    }

    fun setWhatsAppBusinessTreeUri(uri: String?) {
        update {
            if (uri == null) remove(Keys.WA_BUSINESS_TREE_URI)
            else putString(Keys.WA_BUSINESS_TREE_URI, uri)
        }
    }

    fun setCustomMediaTreeUri(uri: String?) {
        update {
            if (uri == null) remove(Keys.CUSTOM_MEDIA_TREE_URI)
            else putString(Keys.CUSTOM_MEDIA_TREE_URI, uri)
        }
    }

    fun setCustomSaveTreeUri(uri: String?) {
        update {
            if (uri == null) remove(Keys.CUSTOM_SAVE_TREE_URI)
            else putString(Keys.CUSTOM_SAVE_TREE_URI, uri)
        }
    }

    fun setVanishlyStorageTreeUri(uri: String?) {
        update {
            if (uri == null) remove(Keys.VANISHLY_STORAGE_TREE_URI)
            else putString(Keys.VANISHLY_STORAGE_TREE_URI, uri)
        }
    }

    fun recordScanCompleted(timestampMillis: Long) {
        update { putLong(Keys.LAST_SCAN_TIMESTAMP, timestampMillis) }
    }

    fun addCleanedBytes(bytes: Long) {
        if (bytes <= 0L) return
        val next = prefs.getLong(Keys.LAST_CLEANED_BYTES, 0L) + bytes
        update { putLong(Keys.LAST_CLEANED_BYTES, next) }
    }

    fun setAutoCatchEnabled(enabled: Boolean) {
        update { putBoolean(Keys.AUTO_CATCH_ENABLED, enabled) }
    }

    fun setAutoCatchImages(enabled: Boolean) {
        update { putBoolean(Keys.AUTO_CATCH_IMAGES, enabled) }
    }

    fun setAutoCatchVideos(enabled: Boolean) {
        update { putBoolean(Keys.AUTO_CATCH_VIDEOS, enabled) }
    }

    fun setAutoCatchNotifications(enabled: Boolean) {
        update { putBoolean(Keys.AUTO_CATCH_NOTIFICATIONS, enabled) }
    }

    fun recordAutoCatchScan(
        timestampMillis: Long,
        newlySavedCount: Int,
        newProcessedKeys: Set<String>
    ) {
        update {
            putLong(Keys.AUTO_CATCH_LAST_SCAN, timestampMillis)
            if (newlySavedCount > 0) {
                putInt(
                    Keys.AUTO_CATCH_TOTAL_SAVED,
                    prefs.getInt(Keys.AUTO_CATCH_TOTAL_SAVED, 0) + newlySavedCount
                )
            }
            if (newProcessedKeys.isNotEmpty()) {
                val merged = LinkedHashSet<String>()
                prefs.getStringSet(Keys.AUTO_CATCH_PROCESSED_KEYS, null)?.let { merged.addAll(it) }
                merged.addAll(newProcessedKeys)
                val trimmed = if (merged.size > 500) {
                    merged.toList().takeLast(500).toSet()
                } else {
                    merged
                }
                putStringSet(Keys.AUTO_CATCH_PROCESSED_KEYS, trimmed)
            }
        }
    }

    private object Keys {
        const val THEME_MODE = "theme_mode"
        const val ACTIVE_ACCOUNT = "active_account"
        const val WHATSAPP_TREE_URI = "whatsapp_tree_uri"
        const val WA_BUSINESS_TREE_URI = "wa_business_tree_uri"
        const val CUSTOM_MEDIA_TREE_URI = "custom_media_tree_uri"
        const val CUSTOM_SAVE_TREE_URI = "custom_save_tree_uri"
        const val VANISHLY_STORAGE_TREE_URI = "vanishly_storage_tree_uri"
        const val LAST_SCAN_TIMESTAMP = "last_scan_timestamp"
        const val LAST_CLEANED_BYTES = "last_cleaned_bytes"

        const val AUTO_CATCH_ENABLED = "auto_catch_enabled"
        const val AUTO_CATCH_IMAGES = "auto_catch_images"
        const val AUTO_CATCH_VIDEOS = "auto_catch_videos"
        const val AUTO_CATCH_NOTIFICATIONS = "auto_catch_notifications"
        const val AUTO_CATCH_LAST_SCAN = "auto_catch_last_scan"
        const val AUTO_CATCH_TOTAL_SAVED = "auto_catch_total_saved"
        const val AUTO_CATCH_PROCESSED_KEYS = "auto_catch_processed_keys"
    }

    companion object {
        private const val PREFS_NAME = "vanishly_prefs"
    }
}
