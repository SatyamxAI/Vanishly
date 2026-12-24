package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.WACleanApp
import com.example.data.local.VaultEntity
import com.example.data.model.CleanerFilter
import com.example.data.model.GrantedFolder
import com.example.data.model.MediaCategory
import com.example.data.model.MediaFileItem
import com.example.data.model.MediaSource
import com.example.data.model.SortOption
import com.example.data.model.StatusItem
import com.example.data.model.StorageBreakdown
import com.example.data.model.ThemeMode
import com.example.data.preferences.UserSettings
import com.example.data.scanner.DeviceStorageHelper
import com.example.data.scanner.SafScanner
import com.example.util.Formatters
import com.example.worker.AutoCatchWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CleanerUiState(
    val selectedCategory: MediaCategory = MediaCategory.ALL,
    val selectedFilter: CleanerFilter = CleanerFilter.ALL,
    val sortOption: SortOption = SortOption.LARGEST,
    val selectedUris: Set<String> = emptySet(),
    val isScanning: Boolean = false,
    val isDeleting: Boolean = false,
    val hasScannedOnce: Boolean = false,
    val allFiles: List<MediaFileItem> = emptyList(),
    val breakdown: StorageBreakdown = StorageBreakdown()
) {
    val filteredFiles: List<MediaFileItem>
        get() {
            val base = allFiles.asSequence().filter { file ->
                val catOk = selectedCategory == MediaCategory.ALL || file.category == selectedCategory
                val filterOk = when (selectedFilter) {
                    CleanerFilter.ALL -> true
                    CleanerFilter.LARGE_FILES -> file.sizeBytes >= SafScanner.LARGE_FILE_THRESHOLD_BYTES
                    CleanerFilter.DUPLICATES -> file.isDuplicateCopy || file.duplicateGroupId != null
                }
                catOk && filterOk
            }
            val sorted = when (sortOption) {
                SortOption.LARGEST -> base.sortedByDescending { it.sizeBytes }
                SortOption.NEWEST -> base.sortedByDescending { it.lastModifiedMillis }
                SortOption.OLDEST -> base.sortedBy { it.lastModifiedMillis }
            }
            return sorted.toList()
        }

    val selectedBytes: Long
        get() = allFiles.asSequence()
            .filter { it.uri.toString() in selectedUris }
            .sumOf { it.sizeBytes }

    val selectedCount: Int
        get() = selectedUris.size
}

enum class StatusMediaFilter(val label: String) {
    ALL("All"),
    IMAGES("Images"),
    VIDEOS("Videos")
}

data class StatusUiState(
    val selectedFilter: StatusMediaFilter = StatusMediaFilter.ALL,
    val statuses: List<StatusItem> = emptyList(),
    val selectedKeys: Set<String> = emptySet(),
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val hasLoadedOnce: Boolean = false
) {
    val visibleStatuses: List<StatusItem>
        get() = when (selectedFilter) {
            StatusMediaFilter.ALL -> statuses
            StatusMediaFilter.IMAGES -> statuses.filter { !it.isVideo }
            StatusMediaFilter.VIDEOS -> statuses.filter { it.isVideo }
        }
}

data class MainUiState(
    val settings: UserSettings = UserSettings(),
    val grantedFolders: List<GrantedFolder> = emptyList(),
    val cleaner: CleanerUiState = CleanerUiState(),
    val status: StatusUiState = StatusUiState(),
    val vaultItems: List<VaultEntity> = emptyList(),
    val vaultHistory: List<VaultEntity> = emptyList(),
    val appCacheBytes: Long = 0L,
    val initialLoadComplete: Boolean = false
) {
    val savedSourceKeys: Set<String>
        get() = vaultItems.map { it.sourceKey }.toSet()

    val favouriteSourceKeys: Set<String>
        get() = vaultItems.filter { it.isFavourite }.map { it.sourceKey }.toSet()

    val vaultTotalBytes: Long
        get() = vaultItems.sumOf { it.sizeBytes }
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as WACleanApp
    private val preferences = app.preferences
    private val safScanner = app.safScanner
    private val vaultRepository = app.vaultRepository
    private val autoCatchManager = app.autoCatchManager

    private val _cleanerState = MutableStateFlow(CleanerUiState())
    private val _statusState = MutableStateFlow(StatusUiState())
    private val _cacheBytes = MutableStateFlow(0L)
    private val _initialLoaded = MutableStateFlow(false)

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events: SharedFlow<String> = _events.asSharedFlow()

    val uiState: StateFlow<MainUiState> = combine(
        preferences.settings,
        _cleanerState,
        _statusState,
        vaultRepository.activeItems,
        vaultRepository.allHistory
    ) { settings, cleaner, status, vaultItems, vaultHistory ->
        MainUiState(
            settings = settings,
            grantedFolders = resolveGrantedFolders(settings),
            cleaner = cleaner,
            status = status,
            vaultItems = vaultItems,
            vaultHistory = vaultHistory,
            appCacheBytes = _cacheBytes.value,
            initialLoadComplete = _initialLoaded.value
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MainUiState()
    )

    init {
        viewModelScope.launch {
            // Paint home first frame quickly; read device storage & settings off the main thread
            val deviceInfo = withContext(Dispatchers.IO) { DeviceStorageHelper.getDeviceStorage() }
            _cleanerState.update { prev ->
                prev.copy(
                    breakdown = prev.breakdown.copy(
                        deviceTotalBytes = deviceInfo.totalBytes,
                        deviceAvailableBytes = deviceInfo.availableBytes
                    )
                )
            }
            val settings = preferences.settings.first()
            _initialLoaded.value = true

            // Defer non-essential startup housekeeping so cold start stays snappy
            delay(200)
            withContext(Dispatchers.IO) {
                _cacheBytes.value = vaultRepository.computeCacheSizeBytes()
                if (settings.autoCatchEnabled) {
                    AutoCatchWorker.schedule(app)
                } else {
                    AutoCatchWorker.cancel(app)
                }
            }
            if (resolveGrantedFolders(settings).isNotEmpty()) {
                scanMediaFolders(silentIfEmpty = true)
            }
        }
    }

    private fun resolveGrantedFolders(settings: UserSettings): List<GrantedFolder> {
        val list = mutableListOf<GrantedFolder>()
        fun addIfValid(raw: String?, source: MediaSource) {
            if (!raw.isNullOrBlank() && safScanner.hasPersistedReadPermission(raw)) {
                val uri = Uri.parse(raw)
                list.add(GrantedFolder(source, uri, SafScanner.friendlyFolderLabel(uri)))
            }
        }
        addIfValid(settings.whatsAppTreeUri, MediaSource.WHATSAPP)
        addIfValid(settings.whatsAppBusinessTreeUri, MediaSource.WHATSAPP_BUSINESS)
        addIfValid(settings.customMediaTreeUri, MediaSource.CUSTOM)
        return list
    }

    fun onFolderGranted(source: MediaSource, uri: Uri) {
        viewModelScope.launch {
            safScanner.persistTreePermission(uri)
            when (source) {
                MediaSource.WHATSAPP -> preferences.setWhatsAppTreeUri(uri.toString())
                MediaSource.WHATSAPP_BUSINESS -> preferences.setWhatsAppBusinessTreeUri(uri.toString())
                MediaSource.CUSTOM -> preferences.setCustomMediaTreeUri(uri.toString())
            }
            _events.tryEmit("${source.label} folder connected")
            scanMediaFolders()
            refreshStatuses()
        }
    }

    fun onSaveFolderGranted(uri: Uri) {
        viewModelScope.launch {
            safScanner.persistTreePermission(uri)
            preferences.setCustomSaveTreeUri(uri.toString())
            _events.tryEmit("Default save folder updated")
        }
    }

    fun resetCustomSaveFolder() {
        viewModelScope.launch {
            val current = preferences.settings.first().customSaveTreeUri
            safScanner.releaseTreePermission(current)
            preferences.setCustomSaveTreeUri(null)
            _events.tryEmit("Reset to default saved folder")
        }
    }

    fun removeGrantedFolder(source: MediaSource) {
        viewModelScope.launch {
            val current = preferences.settings.first()
            when (source) {
                MediaSource.WHATSAPP -> {
                    safScanner.releaseTreePermission(current.whatsAppTreeUri)
                    preferences.setWhatsAppTreeUri(null)
                }
                MediaSource.WHATSAPP_BUSINESS -> {
                    safScanner.releaseTreePermission(current.whatsAppBusinessTreeUri)
                    preferences.setWhatsAppBusinessTreeUri(null)
                }
                MediaSource.CUSTOM -> {
                    safScanner.releaseTreePermission(current.customMediaTreeUri)
                    preferences.setCustomMediaTreeUri(null)
                }
            }
            _events.tryEmit("${source.label} access removed")
            scanMediaFolders(silentIfEmpty = true)
            refreshStatuses()
        }
    }

    fun scanMediaFolders(silentIfEmpty: Boolean = false) {
        if (_cleanerState.value.isScanning) return
        viewModelScope.launch {
            val settings = preferences.settings.first()
            val folders = resolveGrantedFolders(settings)
            val deviceInfo = DeviceStorageHelper.getDeviceStorage()
            if (folders.isEmpty()) {
                _cleanerState.update {
                    it.copy(
                        isScanning = false,
                        hasScannedOnce = true,
                        allFiles = emptyList(),
                        selectedUris = emptySet(),
                        breakdown = StorageBreakdown(
                            deviceTotalBytes = deviceInfo.totalBytes,
                            deviceAvailableBytes = deviceInfo.availableBytes
                        )
                    )
                }
                if (!silentIfEmpty) _events.tryEmit("Grant folder access to scan WhatsApp media")
                return@launch
            }

            _cleanerState.update { it.copy(isScanning = true) }
            val result = safScanner.scanMedia(folders.map { it.source to it.uri })
            preferences.recordScanCompleted(System.currentTimeMillis())
            _cleanerState.update { prev ->
                val validUris = result.files.map { it.uri.toString() }.toSet()
                prev.copy(
                    isScanning = false,
                    hasScannedOnce = true,
                    allFiles = result.files,
                    breakdown = result.breakdown,
                    selectedUris = prev.selectedUris.intersect(validUris)
                )
            }
        }
    }

    fun setCleanerCategory(category: MediaCategory) {
        _cleanerState.update { it.copy(selectedCategory = category, selectedUris = emptySet()) }
    }

    fun setCleanerFilter(filter: CleanerFilter) {
        _cleanerState.update { it.copy(selectedFilter = filter, selectedUris = emptySet()) }
    }

    fun setSortOption(option: SortOption) {
        _cleanerState.update { it.copy(sortOption = option) }
    }

    fun toggleCleanerSelection(uri: Uri) {
        val key = uri.toString()
        _cleanerState.update { state ->
            val next = if (key in state.selectedUris) state.selectedUris - key else state.selectedUris + key
            state.copy(selectedUris = next)
        }
    }

    fun selectAllVisibleCleanerFiles() {
        _cleanerState.update { state ->
            val visible = state.filteredFiles.map { it.uri.toString() }.toSet()
            state.copy(selectedUris = visible)
        }
    }

    fun selectAllDuplicateCopies() {
        _cleanerState.update { state ->
            val dups = state.allFiles.filter { it.isDuplicateCopy }.map { it.uri.toString() }.toSet()
            state.copy(
                selectedCategory = MediaCategory.ALL,
                selectedFilter = CleanerFilter.DUPLICATES,
                selectedUris = dups
            )
        }
    }

    fun clearCleanerSelection() {
        _cleanerState.update { it.copy(selectedUris = emptySet()) }
    }

    fun deleteSelectedCleanerFiles() {
        val state = _cleanerState.value
        if (state.isDeleting || state.selectedUris.isEmpty()) return
        val targets = state.allFiles.filter { it.uri.toString() in state.selectedUris }
        if (targets.isEmpty()) return

        viewModelScope.launch {
            _cleanerState.update { it.copy(isDeleting = true) }
            val (deletedCount, freedBytes) = safScanner.deleteFiles(targets)
            preferences.addCleanedBytes(freedBytes)
            _cleanerState.update { it.copy(isDeleting = false, selectedUris = emptySet()) }
            if (deletedCount > 0) {
                _events.tryEmit("Deleted $deletedCount file(s) · Freed ${Formatters.formatBytes(freedBytes)}")
            } else {
                _events.tryEmit("Could not delete selected files. Check folder write access.")
            }
            scanMediaFolders(silentIfEmpty = true)
        }
    }

    // Status Saver actions
    fun setStatusFilter(filter: StatusMediaFilter) {
        _statusState.update { it.copy(selectedFilter = filter, selectedKeys = emptySet()) }
    }

    fun refreshStatuses() {
        if (_statusState.value.isLoading) return
        viewModelScope.launch {
            val settings = preferences.settings.first()
            val folders = resolveGrantedFolders(settings)
            if (folders.isEmpty()) {
                _statusState.update {
                    it.copy(isLoading = false, hasLoadedOnce = true, statuses = emptyList(), selectedKeys = emptySet())
                }
                return@launch
            }
            _statusState.update { it.copy(isLoading = true) }
            val found = safScanner.scanStatuses(folders.map { it.source to it.uri })
            _statusState.update {
                it.copy(
                    isLoading = false,
                    hasLoadedOnce = true,
                    statuses = found,
                    selectedKeys = it.selectedKeys.intersect(found.map { s -> s.sourceKey }.toSet())
                )
            }
            if (settings.autoCatchEnabled && found.isNotEmpty()) {
                val res = autoCatchManager.runScanAndSave(
                    prefetchedStatuses = found,
                    sendNotification = true
                )
                if (res is com.example.data.repository.AutoCatchRunResult.Completed && res.newlySavedCount > 0) {
                    _events.tryEmit("Auto Catch saved ${res.newlySavedCount} new status(es)")
                }
            }
        }
    }

    fun toggleStatusSelection(sourceKey: String) {
        _statusState.update { state ->
            val next = if (sourceKey in state.selectedKeys) state.selectedKeys - sourceKey else state.selectedKeys + sourceKey
            state.copy(selectedKeys = next)
        }
    }

    fun clearStatusSelection() {
        _statusState.update { it.copy(selectedKeys = emptySet()) }
    }

    fun saveStatus(status: StatusItem) {
        viewModelScope.launch {
            val settings = preferences.settings.first()
            _statusState.update { it.copy(isSaving = true) }
            val result = vaultRepository.saveStatusToVault(
                status = status,
                retentionDays = settings.retentionDays,
                customSaveTreeUri = settings.customSaveTreeUri
            )
            _statusState.update { it.copy(isSaving = false) }
            result.onSuccess {
                _events.tryEmit("Status saved")
            }.onFailure { err ->
                _events.tryEmit(err.message ?: "Failed to save status")
            }
        }
    }

    fun saveSelectedStatuses() {
        val selected = _statusState.value.statuses.filter { it.sourceKey in _statusState.value.selectedKeys }
        if (selected.isEmpty()) return
        viewModelScope.launch {
            val settings = preferences.settings.first()
            _statusState.update { it.copy(isSaving = true) }
            var saved = 0
            for (item in selected) {
                val res = vaultRepository.saveStatusToVault(
                    status = item,
                    retentionDays = settings.retentionDays,
                    customSaveTreeUri = settings.customSaveTreeUri
                )
                if (res.isSuccess) saved++
            }
            _statusState.update { it.copy(isSaving = false, selectedKeys = emptySet()) }
            _events.tryEmit("Saved $saved of ${selected.size} status(es)")
        }
    }

    // Vault actions
    fun toggleVaultFavourite(item: VaultEntity) {
        viewModelScope.launch {
            vaultRepository.toggleFavourite(item)
            val msg = if (!item.isFavourite) "Added to favourites" else "Removed from favourites"
            _events.tryEmit(msg)
        }
    }

    fun toggleStatusFavouriteByKey(status: StatusItem) {
        viewModelScope.launch {
            val existing = vaultRepository.activeItems.first().find { it.sourceKey == status.sourceKey }
            if (existing != null) {
                toggleVaultFavourite(existing)
            } else {
                val settings = preferences.settings.first()
                vaultRepository.saveStatusToVault(status, settings.retentionDays, settings.customSaveTreeUri)
                    .onSuccess { saved ->
                        vaultRepository.toggleFavourite(saved)
                        _events.tryEmit("Saved & favourited")
                    }
                    .onFailure { _events.tryEmit(it.message ?: "Failed to save status") }
            }
        }
    }

    fun saveVaultItemToGallery(item: VaultEntity) {
        viewModelScope.launch {
            val settings = preferences.settings.first()
            vaultRepository.savePermanentlyToGallery(item, settings.customSaveTreeUri)
                .onSuccess {
                    _events.tryEmit("Saved to Gallery")
                }
                .onFailure { err ->
                    _events.tryEmit(err.message ?: "Could not save to Gallery")
                }
        }
    }

    fun deleteVaultItem(item: VaultEntity) {
        viewModelScope.launch {
            vaultRepository.deleteVaultCopy(item)
            _events.tryEmit("Removed saved status")
        }
    }

    fun deleteVaultItems(items: List<VaultEntity>) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            val count = vaultRepository.deleteVaultCopies(items)
            _events.tryEmit("Removed $count saved status(es)")
        }
    }

    fun clearExpiredHistory() {
        viewModelScope.launch {
            vaultRepository.clearExpiredHistory()
            _events.tryEmit("Expired history cleared")
        }
    }

    fun runManualExpiryCheck() {
        viewModelScope.launch {
            val res = vaultRepository.purgeExpiredTempCopies()
            if (res.removedCount > 0) {
                _events.tryEmit("Cleaned ${res.removedCount} expired copy(ies) · ${Formatters.formatBytes(res.freedBytes)}")
            } else {
                _events.tryEmit("No expired vault copies found")
            }
        }
    }

    // Settings actions
    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferences.setThemeMode(mode) }
    }

    fun setRetentionDays(days: Int) {
        viewModelScope.launch {
            preferences.setRetentionDays(days)
            _events.tryEmit("Default retention set to $days days")
        }
    }

    fun setExpiryNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.setExpiryNotifications(enabled) }
    }

    fun clearAppCache() {
        viewModelScope.launch {
            val freed = vaultRepository.clearAppCache()
            _cacheBytes.value = vaultRepository.computeCacheSizeBytes()
            _events.tryEmit("Cleared ${Formatters.formatBytes(freed)} cache")
        }
    }

    fun refreshCacheSize() {
        viewModelScope.launch {
            _cacheBytes.value = vaultRepository.computeCacheSizeBytes()
        }
    }

    fun emitMessage(message: String) {
        _events.tryEmit(message)
    }

    // Auto Catch actions
    fun setAutoCatchEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setAutoCatchEnabled(enabled)
            if (enabled) {
                AutoCatchWorker.schedule(app)
                val folders = resolveGrantedFolders(preferences.settings.first())
                if (folders.isEmpty()) {
                    _events.tryEmit("Auto Catch enabled — grant WhatsApp folder access to start saving")
                } else {
                    _events.tryEmit("Auto Catch active · Saving new statuses automatically")
                    refreshStatuses()
                }
            } else {
                AutoCatchWorker.cancel(app)
                _events.tryEmit("Auto Catch paused · Saved statuses kept")
            }
        }
    }

    fun setAutoCatchImages(enabled: Boolean) {
        viewModelScope.launch { preferences.setAutoCatchImages(enabled) }
    }

    fun setAutoCatchVideos(enabled: Boolean) {
        viewModelScope.launch { preferences.setAutoCatchVideos(enabled) }
    }

    fun setAutoCatchNotifications(enabled: Boolean) {
        viewModelScope.launch { preferences.setAutoCatchNotifications(enabled) }
    }
}
