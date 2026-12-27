package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.WACleanApp
import com.example.data.local.DocFolderEntity
import com.example.data.local.OrganizedDocEntity
import com.example.data.repository.ImportOutcome
import com.example.data.repository.PendingImportDoc
import com.example.util.DocOrganizerHelper
import com.example.util.DocType
import com.example.util.FolderSuggestion
import com.example.util.OpenDocumentResult
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class DocDashboardFilter(val label: String) {
    ALL("All Docs"),
    FOLDERS("My Folders"),
    RECENT("Recent"),
    FAVORITES("Favorites"),
    PDF("PDFs"),
    WORD("Word"),
    EXCEL("Excel"),
    PPT("PowerPoint")
}

enum class DocSortOption(val label: String) {
    DATE_NEWEST("Newest"),
    NAME_ASC("Name (A–Z)"),
    SIZE_DESC("Largest"),
    TYPE("File Type")
}

data class DuplicateConflictState(
    val pending: PendingImportDoc,
    val targetDisplayName: String,
    val targetFolderId: Long?,
    val existing: OrganizedDocEntity
)

data class DocOrganizerUiState(
    val activeFilter: DocDashboardFilter = DocDashboardFilter.ALL,
    val currentFolderId: Long? = null,
    val sortOption: DocSortOption = DocSortOption.DATE_NEWEST,
    val searchQuery: String = "",
    val selectedDocIds: Set<Long> = emptySet(),
    val folders: List<DocFolderEntity> = emptyList(),
    val allDocs: List<OrganizedDocEntity> = emptyList(),
    val pendingQueue: List<PendingImportDoc> = emptyList(),
    val duplicateConflict: DuplicateConflictState? = null,
    val isBusy: Boolean = false,
    val isSyncing: Boolean = false,
    val isPublicSafConnected: Boolean = false
) {
    val activePendingImport: PendingImportDoc?
        get() = pendingQueue.firstOrNull()

    val folderPaths: Map<Long, String>
        get() = DocOrganizerHelper.buildFolderPathMap(folders)

    val breadcrumbs: List<DocFolderEntity>
        get() = DocOrganizerHelper.buildFolderBreadcrumbs(currentFolderId, folders)

    val childFolders: List<DocFolderEntity>
        get() = folders.filter { it.parentId == currentFolderId }

    val filteredDocs: List<OrganizedDocEntity>
        get() {
            val query = searchQuery.trim().lowercase()
            val base = allDocs.asSequence().filter { doc ->
                val matchesQuery = query.isEmpty() || doc.displayName.lowercase().contains(query)
                if (!matchesQuery) return@filter false
                when (activeFilter) {
                    DocDashboardFilter.ALL -> true
                    DocDashboardFilter.FOLDERS -> doc.folderId == currentFolderId
                    DocDashboardFilter.RECENT -> true
                    DocDashboardFilter.FAVORITES -> doc.isFavourite
                    DocDashboardFilter.PDF -> doc.docType == DocType.PDF.name
                    DocDashboardFilter.WORD -> doc.docType == DocType.WORD.name
                    DocDashboardFilter.EXCEL -> doc.docType == DocType.EXCEL.name
                    DocDashboardFilter.PPT -> doc.docType == DocType.PPT.name
                }
            }
            val sorted = when {
                activeFilter == DocDashboardFilter.RECENT -> base.sortedByDescending { it.importedAtMillis }.take(25)
                sortOption == DocSortOption.DATE_NEWEST -> base.sortedByDescending { it.importedAtMillis }
                sortOption == DocSortOption.NAME_ASC -> base.sortedBy { it.displayName.lowercase() }
                sortOption == DocSortOption.SIZE_DESC -> base.sortedByDescending { it.sizeBytes }
                sortOption == DocSortOption.TYPE -> base.sortedWith(
                    compareBy<OrganizedDocEntity> { it.docType }.thenBy { it.displayName.lowercase() }
                )
                else -> base
            }
            return sorted.toList()
        }

    val totalSizeBytes: Long
        get() = allDocs.sumOf { it.sizeBytes }

    fun docCountInFolder(folderId: Long): Int = allDocs.count { it.folderId == folderId }

    fun subfolderCount(folderId: Long): Int = folders.count { it.parentId == folderId }

    fun suggestionsFor(pending: PendingImportDoc): List<FolderSuggestion> =
        DocOrganizerHelper.suggestFolders(pending.originalName, folders, allDocs)
}

private data class DocUiControls(
    val activeFilter: DocDashboardFilter = DocDashboardFilter.ALL,
    val currentFolderId: Long? = null,
    val sortOption: DocSortOption = DocSortOption.DATE_NEWEST,
    val searchQuery: String = "",
    val selectedDocIds: Set<Long> = emptySet(),
    val pendingQueue: List<PendingImportDoc> = emptyList(),
    val duplicateConflict: DuplicateConflictState? = null,
    val isBusy: Boolean = false,
    val isSyncing: Boolean = false
)

class DocOrganizerViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as WACleanApp
    private val repository = app.docOrganizerRepository
    private val preferences = app.preferences

    private val _controls = MutableStateFlow(DocUiControls())
    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 6)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private var hasSyncedOnce = false

    val uiState: StateFlow<DocOrganizerUiState> = combine(
        _controls,
        repository.folders,
        repository.documents,
        preferences.settings
    ) { ctrl, folders, docs, settings ->
        DocOrganizerUiState(
            activeFilter = ctrl.activeFilter,
            currentFolderId = ctrl.currentFolderId,
            sortOption = ctrl.sortOption,
            searchQuery = ctrl.searchQuery,
            selectedDocIds = ctrl.selectedDocIds.intersect(docs.map { it.id }.toSet()),
            folders = folders,
            allDocs = docs,
            pendingQueue = ctrl.pendingQueue,
            duplicateConflict = ctrl.duplicateConflict,
            isBusy = ctrl.isBusy,
            isSyncing = ctrl.isSyncing,
            isPublicSafConnected = com.example.data.repository.PublicDocStorage
                .hasPersistedTreePermission(app, settings.vanishlyStorageTreeUri)
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DocOrganizerUiState()
    )

    fun syncIfNeeded() {
        if (!hasSyncedOnce) {
            hasSyncedOnce = true
            syncPublicStorage(silent = true)
        }
    }

    fun syncPublicStorage(silent: Boolean = false) {
        if (_controls.value.isSyncing) return
        viewModelScope.launch {
            _controls.update { it.copy(isSyncing = true) }
            val summary = repository.syncWithPublicStorage()
            _controls.update { it.copy(isSyncing = false) }
            val totalRecovered = summary.recoveredDocs + summary.recoveredFolders
            if (!silent || totalRecovered > 0 || summary.migratedDocs > 0) {
                val msg = when {
                    totalRecovered > 0 ->
                        "Synced Documents/Vanishly · Restored ${summary.recoveredDocs} doc(s) & ${summary.recoveredFolders} folder(s)"
                    summary.migratedDocs > 0 ->
                        "Moved ${summary.migratedDocs} doc(s) into public Documents/Vanishly"
                    else -> "Documents/Vanishly is up to date"
                }
                _events.tryEmit(msg)
            }
        }
    }

    fun onVanishlyFolderGranted(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                app.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            preferences.setVanishlyStorageTreeUri(uri.toString())
            syncPublicStorage(silent = false)
        }
    }

    fun setFilter(filter: DocDashboardFilter) {
        _controls.update { it.copy(activeFilter = filter, selectedDocIds = emptySet()) }
    }

    fun openFolder(folderId: Long?) {
        _controls.update {
            it.copy(
                activeFilter = DocDashboardFilter.FOLDERS,
                currentFolderId = folderId,
                selectedDocIds = emptySet()
            )
        }
    }

    fun setSort(option: DocSortOption) {
        _controls.update { it.copy(sortOption = option) }
    }

    fun setSearchQuery(query: String) {
        _controls.update { it.copy(searchQuery = query) }
    }

    fun toggleSelectDoc(docId: Long) {
        _controls.update {
            val next = if (docId in it.selectedDocIds) it.selectedDocIds - docId else it.selectedDocIds + docId
            it.copy(selectedDocIds = next)
        }
    }

    fun clearSelection() {
        _controls.update { it.copy(selectedDocIds = emptySet()) }
    }

    fun enqueueImportUris(uris: List<Pair<Uri, String?>>, sourceLabel: String) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val resolved = uris.map { (uri, mime) ->
                repository.resolveSourceMetadata(uri, mime, sourceLabel)
            }
            _controls.update { it.copy(pendingQueue = it.pendingQueue + resolved) }
        }
    }

    fun dismissCurrentPendingImport() {
        _controls.update { ctrl ->
            ctrl.copy(
                pendingQueue = ctrl.pendingQueue.drop(1),
                duplicateConflict = null
            )
        }
    }

    fun confirmImport(
        pending: PendingImportDoc,
        newNameInput: String,
        targetFolderId: Long?,
        suggestedPathToCreate: List<String>? = null,
        replaceExisting: Boolean = false
    ) {
        val validationError = DocOrganizerHelper.validateDocumentName(newNameInput, pending.originalName)
        if (validationError != null) {
            _events.tryEmit(validationError)
            return
        }
        val finalName = DocOrganizerHelper.applySmartRename(newNameInput, pending.originalName)

        viewModelScope.launch {
            _controls.update { it.copy(isBusy = true) }
            val resolvedFolderId = if (targetFolderId == null && !suggestedPathToCreate.isNullOrEmpty()) {
                repository.ensureFolderPath(suggestedPathToCreate)
            } else {
                targetFolderId
            }

            when (
                val outcome = repository.importDocument(
                    pending = pending,
                    targetDisplayName = finalName,
                    targetFolderId = resolvedFolderId,
                    replaceExisting = replaceExisting
                )
            ) {
                is ImportOutcome.Success -> {
                    _controls.update { ctrl ->
                        ctrl.copy(
                            isBusy = false,
                            duplicateConflict = null,
                            pendingQueue = ctrl.pendingQueue.drop(1)
                        )
                    }
                    _events.tryEmit("Saved \"${outcome.doc.displayName}\"")
                }
                is ImportOutcome.DuplicateExists -> {
                    _controls.update { ctrl ->
                        ctrl.copy(
                            isBusy = false,
                            duplicateConflict = DuplicateConflictState(
                                pending = pending,
                                targetDisplayName = finalName,
                                targetFolderId = resolvedFolderId,
                                existing = outcome.existing
                            )
                        )
                    }
                }
                is ImportOutcome.Failure -> {
                    _controls.update { it.copy(isBusy = false) }
                    _events.tryEmit(outcome.message)
                }
            }
        }
    }

    fun resolveDuplicateCancel() {
        _controls.update { it.copy(duplicateConflict = null) }
    }

    fun resolveDuplicateReplace() {
        val conflict = _controls.value.duplicateConflict ?: return
        confirmImport(
            pending = conflict.pending,
            newNameInput = conflict.targetDisplayName,
            targetFolderId = conflict.targetFolderId,
            replaceExisting = true
        )
    }

    fun resolveDuplicateKeepBoth() {
        val conflict = _controls.value.duplicateConflict ?: return
        viewModelScope.launch {
            val base = DocOrganizerHelper.extractBaseName(conflict.targetDisplayName)
            val ext = DocOrganizerHelper.extractExtension(conflict.targetDisplayName)
            val existingNames = uiState.value.allDocs
                .filter { it.folderId == conflict.targetFolderId }
                .map { it.displayName.lowercase() }
                .toSet()
            var n = 2
            var candidate = if (ext.isNotEmpty()) "${base}_$n.$ext" else "${base}_$n"
            while (candidate.lowercase() in existingNames) {
                n++
                candidate = if (ext.isNotEmpty()) "${base}_$n.$ext" else "${base}_$n"
            }
            _controls.update { it.copy(duplicateConflict = null) }
            confirmImport(
                pending = conflict.pending,
                newNameInput = candidate,
                targetFolderId = conflict.targetFolderId,
                replaceExisting = false
            )
        }
    }

    fun createFolder(name: String, parentId: Long?) {
        viewModelScope.launch {
            repository.createFolder(name, parentId)
                .onSuccess { _events.tryEmit("Folder \"$name\" created") }
                .onFailure { _events.tryEmit(it.message ?: "Could not create folder") }
        }
    }

    fun renameFolder(folder: DocFolderEntity, newName: String) {
        viewModelScope.launch {
            repository.renameFolder(folder, newName)
                .onSuccess { _events.tryEmit("Folder renamed") }
                .onFailure { _events.tryEmit(it.message ?: "Could not rename folder") }
        }
    }

    fun deleteFolder(folder: DocFolderEntity) {
        viewModelScope.launch {
            repository.deleteFolderKeepingDocs(folder)
            if (_controls.value.currentFolderId == folder.id) {
                _controls.update { it.copy(currentFolderId = folder.parentId) }
            }
            _events.tryEmit("Folder removed · documents kept safe")
        }
    }

    fun renameDocument(doc: OrganizedDocEntity, newNameInput: String) {
        viewModelScope.launch {
            repository.renameDocument(doc, newNameInput)
                .onSuccess { finalName -> _events.tryEmit("Renamed to \"$finalName\"") }
                .onFailure { _events.tryEmit(it.message ?: "Could not rename document") }
        }
    }

    fun moveDocuments(docIds: List<Long>, targetFolderId: Long?) {
        viewModelScope.launch {
            repository.moveDocuments(docIds, targetFolderId)
            _controls.update { it.copy(selectedDocIds = emptySet()) }
            _events.tryEmit("Moved ${docIds.size} document(s)")
        }
    }

    fun copyDocument(doc: OrganizedDocEntity, targetFolderId: Long?) {
        viewModelScope.launch {
            _controls.update { it.copy(isBusy = true) }
            repository.copyDocument(doc, targetFolderId)
                .onSuccess { _events.tryEmit("Copied as \"${it.displayName}\"") }
                .onFailure { _events.tryEmit(it.message ?: "Could not copy document") }
            _controls.update { it.copy(isBusy = false) }
        }
    }

    fun toggleFavourite(doc: OrganizedDocEntity) {
        viewModelScope.launch {
            repository.toggleFavourite(doc)
        }
    }

    fun deleteDocuments(docs: List<OrganizedDocEntity>) {
        viewModelScope.launch {
            repository.deleteDocuments(docs)
            _controls.update { it.copy(selectedDocIds = emptySet()) }
            _events.tryEmit("Deleted ${docs.size} imported copy(ies)")
        }
    }

    fun openDocument(doc: OrganizedDocEntity) {
        when (val result = repository.openDocument(doc)) {
            is OpenDocumentResult.Opened -> Unit
            is OpenDocumentResult.NoCompatibleApp ->
                _events.tryEmit(com.example.util.DocumentOpener.NO_COMPATIBLE_APP_MESSAGE)
            is OpenDocumentResult.Failed ->
                _events.tryEmit(result.message)
        }
    }

    fun shareDocument(doc: OrganizedDocEntity) {
        if (!repository.shareDocument(doc)) {
            _events.tryEmit("Couldn't share this document. File may be missing.")
        }
    }
}
