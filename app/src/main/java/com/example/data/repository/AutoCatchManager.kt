package com.example.data.repository

import android.content.Context
import android.net.Uri
import com.example.data.model.MediaSource
import com.example.data.model.StatusItem
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.UserSettings
import com.example.data.scanner.SafScanner
import com.example.util.NotificationHelper
import kotlinx.coroutines.flow.first

sealed interface AutoCatchRunResult {
    data object Disabled : AutoCatchRunResult
    data object NoAccessibleFolder : AutoCatchRunResult
    data class Completed(val newlySavedCount: Int, val scannedCount: Int) : AutoCatchRunResult
}

/**
 * Coordinates lightweight Auto Catch scanning and saving into the existing 7-Day Vault.
 * Reused by both AutoCatchWorker (periodic WorkManager) and foreground Status refreshes.
 */
class AutoCatchManager(
    private val context: Context,
    private val preferences: AppPreferences,
    private val safScanner: SafScanner,
    private val vaultRepository: VaultRepository
) {
    companion object {
        fun fingerprint(status: StatusItem): String {
            return "${status.uri}|${status.name}|${status.sizeBytes}|${status.lastModifiedMillis}"
        }
    }

    suspend fun runScanAndSave(
        prefetchedStatuses: List<StatusItem>? = null,
        sendNotification: Boolean = true
    ): AutoCatchRunResult {
        val settings = preferences.settings.first()
        if (!settings.autoCatchEnabled) return AutoCatchRunResult.Disabled

        val sources = collectGrantedSources(settings)
        if (sources.isEmpty()) return AutoCatchRunResult.NoAccessibleFolder

        val statuses = prefetchedStatuses ?: safScanner.scanStatuses(sources)
        val processedKeys = settings.autoCatchProcessedKeys
        val existingVaultKeys = vaultRepository.activeItems.first().map { it.sourceKey }.toSet()
        val protectedHistoryKeys = vaultRepository.allHistory.first()
            .filter { it.isFavourite || it.isPermanent }
            .map { it.sourceKey }
            .toSet()

        var savedCount = 0
        val newFingerprints = mutableSetOf<String>()

        for (status in statuses) {
            if (status.isVideo && !settings.autoCatchVideos) continue
            if (!status.isVideo && !settings.autoCatchImages) continue

            val fp = fingerprint(status)
            if (fp in processedKeys) continue
            if (status.sourceKey in existingVaultKeys || status.sourceKey in protectedHistoryKeys) {
                // Already saved or protected — record fingerprint so we skip it cheaply next time
                newFingerprints.add(fp)
                continue
            }

            val result = vaultRepository.saveStatusToVault(
                status = status,
                retentionDays = settings.retentionDays,
                customSaveTreeUri = null // Auto Catch always saves into temporary 7-Day Vault
            )
            if (result.isSuccess) {
                savedCount++
                newFingerprints.add(fp)
            }
        }

        val now = System.currentTimeMillis()
        preferences.recordAutoCatchScan(
            timestampMillis = now,
            newlySavedCount = savedCount,
            newProcessedKeys = newFingerprints
        )

        if (sendNotification && savedCount > 0 && settings.autoCatchNotifications) {
            NotificationHelper.showAutoCatchSavedNotification(context, savedCount)
        }

        return AutoCatchRunResult.Completed(
            newlySavedCount = savedCount,
            scannedCount = statuses.size
        )
    }

    private fun collectGrantedSources(settings: UserSettings): List<Pair<MediaSource, Uri>> {
        val list = mutableListOf<Pair<MediaSource, Uri>>()
        fun addIfValid(raw: String?, source: MediaSource) {
            if (!raw.isNullOrBlank() && safScanner.hasPersistedReadPermission(raw)) {
                list.add(source to Uri.parse(raw))
            }
        }
        addIfValid(settings.whatsAppTreeUri, MediaSource.WHATSAPP)
        addIfValid(settings.whatsAppBusinessTreeUri, MediaSource.WHATSAPP_BUSINESS)
        addIfValid(settings.customMediaTreeUri, MediaSource.CUSTOM)
        return list
    }
}
