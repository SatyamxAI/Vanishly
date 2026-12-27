package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.WACleanApp
import com.example.data.local.VaultEntity
import com.example.data.model.CleanerFilter
import com.example.data.model.DateRangeFilter
import com.example.data.model.DetectedAccount
import com.example.data.model.GrantedFolder
import com.example.data.model.MediaCategory
import com.example.data.model.MediaFileItem
import com.example.data.model.MediaOriginFilter
import com.example.data.model.MediaSource
import com.example.data.model.SortOption
import com.example.data.model.StatusItem
import com.example.data.model.StorageBreakdown
import com.example.data.model.ThemeMode
import com.example.data.preferences.UserSettings
import com.example.data.scanner.DeviceStorageHelper
import com.example.data.scanner.ImageSimilarityDetector
import com.example.data.scanner.SafScanner
import com.example.util.Formatters
import com.example.worker.AutoCatchJobService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class CleanerUiState(
    val selectedCategory: MediaCategory = MediaCategory.ALL,
    val selectedFilter: CleanerFilter = CleanerFilter.ALL,
    val originFilter: MediaOriginFilter = MediaOriginFilter.ALL,
    val dateRangeFilter: DateRangeFilter = DateRangeFilter.ALL,
    val sortOption: SortOption = SortOption.LARGEST,
    val selectedUris: Set<String> = emptySet(),
    val isScanning: Boolean = false,
    val isSmartScanning: Boolean = false,
    val hasRunSmartScan: Boolean = false,
    val similarCopyCount: Int = 0,
    val blurryCount: Int = 0,
    val isDeleting: Boolean = false,
    val hasScannedOnce: Boolean = false,
    val allFiles: List<MediaFileItem> = emptyList(),
    val breakdown: StorageBreakdown = StorageBreakdown()
) {
    val filteredFiles: List<MediaFileItem>
        get() {
            val now = System.currentTimeMillis()
            val minCutoff = if (dateRangeFilter.minAgeDays > 0) {
                now - dateRangeFilter.minAgeDays * Formatters.DAY_MILLIS
            } else {
                0L
            }
            val base = allFiles.asSequence().filter { file ->
                val catOk = selectedCategory == MediaCategory.ALL || file.category == selectedCategory
                val originOk = when (originFilter) {
                    MediaOriginFilter.ALL -> true
                    MediaOriginFilter.RECEIVED -> !file.isSent
                    MediaOriginFilter.SENT -> file.isSent
                }
                val dateOk = minCutoff == 0L || (file.lastModifiedMillis > 0L && file.lastModifiedMillis <= minCutoff)
                val filterOk = when (selectedFilter) {
                    CleanerFilter.ALL -> true
                    CleanerFilter.LARGE_FILES -> file.sizeBytes >= SafScanner.LARGE_FILE_THRESHOLD_BYTES
                    CleanerFilter.DUPLICATES -> file.isDuplicateCopy || file.duplicateGroupId != null
                    CleanerFilter.SIMILAR -> file.similarGroupId != null
                    CleanerFilter.BLURRY -> file.isBlurry
                }
                catOk && originOk && dateOk && filterOk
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
    val detectedAccounts: List<DetectedAccount> = listOf(DetectedAccount.MAIN),
    val activeAccountId: String = DetectedAccount.MAIN_ID,
    val grantedFolders: List<GrantedFolder> = emptyList(),
    val cleaner: CleanerUiState = CleanerUiState(),
    val status: StatusUiState = StatusUiState(),
    val vaultItems: List<VaultEntity> = emptyList(),
    val appCacheBytes: Long = 0L,
    val initialLoadComplete: Boolean = false
) {
    val activeAccount: DetectedAccount
        get() = detectedAccounts.find { it.id == activeAccountId } ?: DetectedAccount.MAIN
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
    private val _detectedAccounts = MutableStateFlow<List<DetectedAccount>>(listOf(DetectedAccount.MAIN))
    private val _cacheBytes = MutableStateFlow(0L)
    private val _initialLoaded = MutableStateFlow(false)

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events: SharedFlow<String> = _events.asSharedFlow()
    private var scanJob: Job? = null
    private var statusJob: Job? = null

    val uiState: StateFlow<MainUiState> = combine(
        preferences.settings,
        _cleanerState,
        _statusState,
        vaultRepository.savedItems,
        combine(_cacheBytes, _detectedAccounts) { cache, accounts -> cache to accounts }
    ) { settings, cleaner, status, savedItems, (cacheBytes, accounts) ->
        val resolvedId = if (accounts.any { it.id == settings.activeAccountId }) {
            settings.activeAccountId
        } else {
            DetectedAccount.MAIN_ID
        }
        MainUiState(
            settings = settings,
            detectedAccounts = accounts,
            activeAccountId = resolvedId,
            grantedFolders = resolveGrantedFolders(settings),
            cleaner = cleaner,
            status = status,
            vaultItems = savedItems,
            appCacheBytes = cacheBytes,
            initialLoadComplete = _initialLoaded.value
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MainUiState()
    )

    init {
        viewModelScope.launch {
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

            delay(200)
            withContext(Dispatchers.IO) {
                _cacheBytes.value = vaultRepository.computeCacheSizeBytes()
                if (settings.autoCatchEnabled) {
                    AutoCatchJobService.schedule(app)
                } else {
                    AutoCatchJobService.cancel(app)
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

    fun switchAccount(accountId: String) {
        viewModelScope.launch {
            val current = preferences.settings.first()
            if (current.activeAccountId == accountId) return@launch
            val label = _detectedAccounts.value.find { it.id == accountId }?.label ?: "Account 01"
            scanJob?.cancel()
            statusJob?.cancel()
            preferences.setActiveAccountId(accountId)
            val deviceInfo = withContext(Dispatchers.IO) { DeviceStorageHelper.getDeviceStorage() }
            _cleanerState.update {
                CleanerUiState(
                    breakdown = StorageBreakdown(
                        deviceTotalBytes = deviceInfo.totalBytes,
                        deviceAvailableBytes = deviceInfo.availableBytes
                    )
                )
            }
            _statusState.update { StatusUiState() }
            if (resolveGrantedFolders(preferences.settings.first()).isNotEmpty()) {
                scanMediaFolders(silentIfEmpty = true)
                refreshStatuses()
            }
            _events.tryEmit("Switched to $label")
        }
    }

    fun onFolderGranted(source: MediaSource, uri: Uri) {
        viewModelScope.launch {
            safScanner.persistTreePermission(uri)
            when (source) {
                MediaSource.WHATSAPP -> preferences.setWhatsAppTreeUri(uri.toString())
                MediaSource.WHATSAPP_BUSINESS -> preferences.setWhatsAppBusinessTreeUri(uri.toString())
                MediaSource.CUSTOM -> preferences.setCustomMediaTreeUri(uri.toString())
            }
            _events.tryEmit("${source.label} connected")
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
        if (scanJob?.isActive == true) return
        scanJob = viewModelScope.launch {
            val settings = preferences.settings.first()
            val targetAccountId = settings.activeAccountId
            val folders = resolveGrantedFolders(settings)
            val deviceInfo = DeviceStorageHelper.getDeviceStorage()
            if (folders.isEmpty()) {
                _detectedAccounts.value = listOf(DetectedAccount.MAIN)
                _cleanerState.update {
                    it.copy(
                        isScanning = false,
                        hasScannedOnce = true,
                        hasRunSmartScan = false,
                        similarCopyCount = 0,
                        blurryCount = 0,
                        allFiles = emptyList(),
                        selectedUris = emptySet(),
                        breakdown = StorageBreakdown(
                            deviceTotalBytes = deviceInfo.totalBytes,
                            deviceAvailableBytes = deviceInfo.availableBytes
                        )
                    )
                }
                if (!silentIfEmpty) _events.tryEmit("Grant folder access to scan media")
                return@launch
            }

            _cleanerState.update { it.copy(isScanning = true) }
            val result = safScanner.scanMedia(folders.map { it.source to it.uri }, targetAccountId)
            if (preferences.settings.first().activeAccountId != targetAccountId) return@launch
            _detectedAccounts.value = result.detectedAccounts
            if (result.resolvedAccountId != targetAccountId) {
                preferences.setActiveAccountId(result.resolvedAccountId)
            }
            preferences.recordScanCompleted(System.currentTimeMillis())
            _cleanerState.update { prev ->
                val validUris = result.files.map { it.uri.toString() }.toSet()
                prev.copy(
                    isScanning = false,
                    hasScannedOnce = true,
                    hasRunSmartScan = false,
                    similarCopyCount = 0,
                    blurryCount = 0,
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
        if ((filter == CleanerFilter.SIMILAR || filter == CleanerFilter.BLURRY) &&
            !_cleanerState.value.hasRunSmartScan &&
            _cleanerState.value.allFiles.isNotEmpty()
        ) {
            runSmartPhotoScan()
        }
    }

    fun setOriginFilter(origin: MediaOriginFilter) {
        _cleanerState.update { it.copy(originFilter = origin, selectedUris = emptySet()) }
    }

    fun setDateRangeFilter(dateRange: DateRangeFilter) {
        _cleanerState.update { it.copy(dateRangeFilter = dateRange, selectedUris = emptySet()) }
    }

    fun setSortOption(option: SortOption) {
        _cleanerState.update { it.copy(sortOption = option) }
    }

    fun runSmartPhotoScan() {
        val current = _cleanerState.value
        if (current.isSmartScanning || current.allFiles.isEmpty()) return
        viewModelScope.launch {
            _cleanerState.update { it.copy(isSmartScanning = true) }
            val result = ImageSimilarityDetector.analyze(app.contentResolver, current.allFiles)
            _cleanerState.update { prev ->
                prev.copy(
                    isSmartScanning = false,
                    hasRunSmartScan = true,
                    allFiles = result.updatedFiles,
                    similarCopyCount = result.similarCopyCount,
                    blurryCount = result.blurryCount
                )
            }
            if (result.similarCopyCount == 0 && result.blurryCount == 0) {
                _events.tryEmit("No similar or blurry photos detected")
            } else {
                _events.tryEmit("Found ${result.similarCopyCount} similar copy(ies) & ${result.blurryCount} blurry photo(s)")
            }
        }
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

    fun selectAllSentFiles() {
        _cleanerState.update { state ->
            val sent = state.filteredFiles.filter { it.isSent }.map { it.uri.toString() }.toSet()
            state.copy(selectedUris = sent)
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

    fun selectAllSimilarCopies() {
        _cleanerState.update { state ->
            val copies = state.allFiles.filter { it.isSimilarCopy }.map { it.uri.toString() }.toSet()
            state.copy(selectedUris = copies)
        }
    }

    fun selectAllBlurryPhotos() {
        _cleanerState.update { state ->
            val blurry = state.allFiles.filter { it.isBlurry }.map { it.uri.toString() }.toSet()
            state.copy(selectedUris = blurry)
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
        if (statusJob?.isActive == true) return
        statusJob = viewModelScope.launch {
            val settings = preferences.settings.first()
            val targetAccountId = settings.activeAccountId
            val folders = resolveGrantedFolders(settings)
            if (folders.isEmpty()) {
                _statusState.update {
                    it.copy(isLoading = false, hasLoadedOnce = true, statuses = emptyList(), selectedKeys = emptySet())
                }
                return@launch
            }
            _statusState.update { it.copy(isLoading = true) }
            val result = safScanner.scanStatuses(folders.map { it.source to it.uri }, targetAccountId)
            if (preferences.settings.first().activeAccountId != targetAccountId) return@launch
            _detectedAccounts.value = result.detectedAccounts
            val found = result.statuses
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
            val result = vaultRepository.saveStatus(
                status = status,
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
                val res = vaultRepository.saveStatus(
                    status = item,
                    customSaveTreeUri = settings.customSaveTreeUri
                )
                if (res.isSuccess) saved++
            }
            _statusState.update { it.copy(isSaving = false, selectedKeys = emptySet()) }
            _events.tryEmit("Saved $saved of ${selected.size} status(es)")
        }
    }

    // Saved status actions
    fun toggleVaultFavourite(item: VaultEntity) {
        viewModelScope.launch {
            vaultRepository.toggleFavourite(item)
            _events.tryEmit(if (!item.isFavourite) "Added to favourites" else "Removed from favourites")
        }
    }

    fun toggleStatusFavouriteByKey(status: StatusItem) {
        viewModelScope.launch {
            val existing = vaultRepository.savedItems.first().find { it.sourceKey == status.sourceKey }
            if (existing != null) {
                toggleVaultFavourite(existing)
            } else {
                val settings = preferences.settings.first()
                vaultRepository.saveStatus(status, settings.customSaveTreeUri)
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
                .onSuccess { _events.tryEmit("Saved to Gallery") }
                .onFailure { err -> _events.tryEmit(err.message ?: "Could not save to Gallery") }
        }
    }

    fun deleteVaultItem(item: VaultEntity) {
        viewModelScope.launch {
            vaultRepository.deleteSavedCopy(item)
            _events.tryEmit("Removed saved status")
        }
    }

    fun deleteVaultItems(items: List<VaultEntity>) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            val count = vaultRepository.deleteSavedCopies(items)
            _events.tryEmit("Removed $count saved status(es)")
        }
    }

    // Settings actions
    fun setThemeMode(mode: ThemeMode) {
        preferences.setThemeMode(mode)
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
                AutoCatchJobService.schedule(app)
                val folders = resolveGrantedFolders(preferences.settings.first())
                if (folders.isEmpty()) {
                    _events.tryEmit("Auto Catch enabled — grant folder access to start saving")
                } else {
                    _events.tryEmit("Auto Catch active · Saving new statuses automatically")
                    refreshStatuses()
                }
            } else {
                AutoCatchJobService.cancel(app)
                _events.tryEmit("Auto Catch paused · Saved statuses kept")
            }
        }
    }

    fun setAutoCatchImages(enabled: Boolean) {
        preferences.setAutoCatchImages(enabled)
    }

    fun setAutoCatchVideos(enabled: Boolean) {
        preferences.setAutoCatchVideos(enabled)
    }

    fun setAutoCatchNotifications(enabled: Boolean) {
        preferences.setAutoCatchNotifications(enabled)
    }
}
