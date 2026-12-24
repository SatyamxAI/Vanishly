package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "waclean_prefs")

data class UserSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val retentionDays: Int = 7,
    val expiryNotificationsEnabled: Boolean = true,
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

class AppPreferences(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val RETENTION_DAYS = intPreferencesKey("retention_days")
        val EXPIRY_NOTIFICATIONS = booleanPreferencesKey("expiry_notifications")
        val WHATSAPP_TREE_URI = stringPreferencesKey("whatsapp_tree_uri")
        val WA_BUSINESS_TREE_URI = stringPreferencesKey("wa_business_tree_uri")
        val CUSTOM_MEDIA_TREE_URI = stringPreferencesKey("custom_media_tree_uri")
        val CUSTOM_SAVE_TREE_URI = stringPreferencesKey("custom_save_tree_uri")
        val VANISHLY_STORAGE_TREE_URI = stringPreferencesKey("vanishly_storage_tree_uri")
        val LAST_SCAN_TIMESTAMP = longPreferencesKey("last_scan_timestamp")
        val LAST_CLEANED_BYTES = longPreferencesKey("last_cleaned_bytes")

        val AUTO_CATCH_ENABLED = booleanPreferencesKey("auto_catch_enabled")
        val AUTO_CATCH_IMAGES = booleanPreferencesKey("auto_catch_images")
        val AUTO_CATCH_VIDEOS = booleanPreferencesKey("auto_catch_videos")
        val AUTO_CATCH_NOTIFICATIONS = booleanPreferencesKey("auto_catch_notifications")
        val AUTO_CATCH_LAST_SCAN = longPreferencesKey("auto_catch_last_scan")
        val AUTO_CATCH_TOTAL_SAVED = intPreferencesKey("auto_catch_total_saved")
        val AUTO_CATCH_PROCESSED_KEYS = stringSetPreferencesKey("auto_catch_processed_keys")
    }

    val settings: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        val themeName = prefs[Keys.THEME_MODE] ?: ThemeMode.DARK.name
        val themeMode = runCatching { ThemeMode.valueOf(themeName) }.getOrDefault(ThemeMode.DARK)
        UserSettings(
            themeMode = themeMode,
            retentionDays = prefs[Keys.RETENTION_DAYS] ?: 7,
            expiryNotificationsEnabled = prefs[Keys.EXPIRY_NOTIFICATIONS] ?: true,
            whatsAppTreeUri = prefs[Keys.WHATSAPP_TREE_URI],
            whatsAppBusinessTreeUri = prefs[Keys.WA_BUSINESS_TREE_URI],
            customMediaTreeUri = prefs[Keys.CUSTOM_MEDIA_TREE_URI],
            customSaveTreeUri = prefs[Keys.CUSTOM_SAVE_TREE_URI],
            vanishlyStorageTreeUri = prefs[Keys.VANISHLY_STORAGE_TREE_URI],
            lastScanTimestamp = prefs[Keys.LAST_SCAN_TIMESTAMP] ?: 0L,
            lastCleanedBytes = prefs[Keys.LAST_CLEANED_BYTES] ?: 0L,
            autoCatchEnabled = prefs[Keys.AUTO_CATCH_ENABLED] ?: false,
            autoCatchImages = prefs[Keys.AUTO_CATCH_IMAGES] ?: true,
            autoCatchVideos = prefs[Keys.AUTO_CATCH_VIDEOS] ?: true,
            autoCatchNotifications = prefs[Keys.AUTO_CATCH_NOTIFICATIONS] ?: true,
            autoCatchLastScanMillis = prefs[Keys.AUTO_CATCH_LAST_SCAN] ?: 0L,
            autoCatchTotalSaved = prefs[Keys.AUTO_CATCH_TOTAL_SAVED] ?: 0,
            autoCatchProcessedKeys = prefs[Keys.AUTO_CATCH_PROCESSED_KEYS] ?: emptySet()
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setRetentionDays(days: Int) {
        context.dataStore.edit { it[Keys.RETENTION_DAYS] = days.coerceIn(1, 90) }
    }

    suspend fun setExpiryNotifications(enabled: Boolean) {
        context.dataStore.edit { it[Keys.EXPIRY_NOTIFICATIONS] = enabled }
    }

    suspend fun setWhatsAppTreeUri(uri: String?) {
        context.dataStore.edit { prefs ->
            if (uri == null) prefs.remove(Keys.WHATSAPP_TREE_URI)
            else prefs[Keys.WHATSAPP_TREE_URI] = uri
        }
    }

    suspend fun setWhatsAppBusinessTreeUri(uri: String?) {
        context.dataStore.edit { prefs ->
            if (uri == null) prefs.remove(Keys.WA_BUSINESS_TREE_URI)
            else prefs[Keys.WA_BUSINESS_TREE_URI] = uri
        }
    }

    suspend fun setCustomMediaTreeUri(uri: String?) {
        context.dataStore.edit { prefs ->
            if (uri == null) prefs.remove(Keys.CUSTOM_MEDIA_TREE_URI)
            else prefs[Keys.CUSTOM_MEDIA_TREE_URI] = uri
        }
    }

    suspend fun setCustomSaveTreeUri(uri: String?) {
        context.dataStore.edit { prefs ->
            if (uri == null) prefs.remove(Keys.CUSTOM_SAVE_TREE_URI)
            else prefs[Keys.CUSTOM_SAVE_TREE_URI] = uri
        }
    }

    suspend fun setVanishlyStorageTreeUri(uri: String?) {
        context.dataStore.edit { prefs ->
            if (uri == null) prefs.remove(Keys.VANISHLY_STORAGE_TREE_URI)
            else prefs[Keys.VANISHLY_STORAGE_TREE_URI] = uri
        }
    }

    suspend fun recordScanCompleted(timestampMillis: Long) {
        context.dataStore.edit { it[Keys.LAST_SCAN_TIMESTAMP] = timestampMillis }
    }

    suspend fun addCleanedBytes(bytes: Long) {
        if (bytes <= 0L) return
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_CLEANED_BYTES] = (prefs[Keys.LAST_CLEANED_BYTES] ?: 0L) + bytes
        }
    }

    suspend fun setAutoCatchEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_CATCH_ENABLED] = enabled }
    }

    suspend fun setAutoCatchImages(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_CATCH_IMAGES] = enabled }
    }

    suspend fun setAutoCatchVideos(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_CATCH_VIDEOS] = enabled }
    }

    suspend fun setAutoCatchNotifications(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_CATCH_NOTIFICATIONS] = enabled }
    }

    suspend fun recordAutoCatchScan(
        timestampMillis: Long,
        newlySavedCount: Int,
        newProcessedKeys: Set<String>
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.AUTO_CATCH_LAST_SCAN] = timestampMillis
            if (newlySavedCount > 0) {
                prefs[Keys.AUTO_CATCH_TOTAL_SAVED] =
                    (prefs[Keys.AUTO_CATCH_TOTAL_SAVED] ?: 0) + newlySavedCount
            }
            if (newProcessedKeys.isNotEmpty()) {
                val merged = LinkedHashSet<String>()
                merged.addAll(prefs[Keys.AUTO_CATCH_PROCESSED_KEYS] ?: emptySet())
                merged.addAll(newProcessedKeys)
                // Keep DataStore footprint lean by retaining at most the newest 500 fingerprints
                val trimmed = if (merged.size > 500) {
                    merged.toList().takeLast(500).toSet()
                } else {
                    merged
                }
                prefs[Keys.AUTO_CATCH_PROCESSED_KEYS] = trimmed
            }
        }
    }
}
