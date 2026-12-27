package com.example

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.MediaSource
import com.example.data.repository.PublicDocStorage
import com.example.data.scanner.SafScanner
import com.example.ui.DocDashboardFilter
import com.example.ui.DocOrganizerViewModel
import com.example.ui.MainViewModel
import com.example.ui.components.FloatingBottomNavBar
import com.example.ui.components.FloatingNavItem
import com.example.ui.components.LocalBottomOverlayClearance
import com.example.ui.components.NavIcon
import com.example.ui.screens.CleanerScreen
import com.example.ui.screens.DocOrganizerScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StatusVaultScreen
import com.example.ui.screens.StatusVaultSection
import com.example.ui.theme.VanishlyTheme
import com.example.util.NotificationHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

private enum class AppDestination(
    val route: String,
    val label: String,
    val selectedIcon: NavIcon,
    val unselectedIcon: NavIcon,
    val testTag: String
) {
    HOME(
        "home",
        "Home",
        NavIcon.Drawable(R.drawable.ic_home),
        NavIcon.Drawable(R.drawable.ic_home_outlined),
        "nav_home"
    ),
    CLEANER(
        "cleaner",
        "Cleaner",
        NavIcon.Drawable(R.drawable.ic_cleaning_filled),
        NavIcon.Drawable(R.drawable.ic_cleaning),
        "nav_cleaner"
    ),
    DOCS(
        "docs",
        "Docs",
        NavIcon.Drawable(R.drawable.ic_description),
        NavIcon.Drawable(R.drawable.ic_description),
        "nav_docs"
    ),
    STATUS_VAULT(
        "status_vault",
        "Status",
        NavIcon.Drawable(R.drawable.ic_download),
        NavIcon.Drawable(R.drawable.ic_download),
        "nav_status"
    ),
    SETTINGS(
        "settings",
        "Settings",
        NavIcon.Drawable(R.drawable.ic_settings),
        NavIcon.Drawable(R.drawable.ic_settings_outlined),
        "nav_settings"
    );

    fun toFloatingItem() = FloatingNavItem(
        route = route,
        label = label,
        selectedIcon = selectedIcon,
        unselectedIcon = unselectedIcon,
        testTag = testTag
    )
}

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private val docViewModel: DocOrganizerViewModel by viewModels()
    private val pendingNavTarget = MutableStateFlow<AppDestination?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val openVaultOnLaunch = intent?.getStringExtra("open_tab") == "vault"
        if (savedInstanceState == null) {
            handleIncomingShareIntent(intent)
        }

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val navRequest by pendingNavTarget.collectAsStateWithLifecycle()
            VanishlyTheme(themeMode = state.settings.themeMode) {
                VanishlyRoot(
                    viewModel = viewModel,
                    docViewModel = docViewModel,
                    openVaultInitially = openVaultOnLaunch,
                    pendingNavTarget = navRequest,
                    onConsumeNavTarget = { pendingNavTarget.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getStringExtra("open_tab") == "vault") {
            pendingNavTarget.value = AppDestination.STATUS_VAULT
        }
        handleIncomingShareIntent(intent)
    }

    private fun handleIncomingShareIntent(intent: Intent?) {
        if (intent == null) return
        val action = intent.action ?: return
        if (action != Intent.ACTION_SEND && action != Intent.ACTION_SEND_MULTIPLE) return

        val uris = LinkedHashSet<Uri>()
        when (action) {
            Intent.ACTION_SEND -> {
                val streamUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                if (streamUri != null) uris.add(streamUri)
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val streamUris = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
                }
                streamUris?.filterNotNull()?.let { uris.addAll(it) }
            }
        }

        intent.clipData?.let { clip ->
            for (i in 0 until clip.itemCount) {
                clip.getItemAt(i).uri?.let { uris.add(it) }
            }
        }

        if (uris.isNotEmpty()) {
            val fallbackMime = intent.type?.takeUnless { it.contains("*") }
            val items = uris.map { uri ->
                val resolvedMime = runCatching { contentResolver.getType(uri) }.getOrNull() ?: fallbackMime
                uri to resolvedMime
            }
            docViewModel.enqueueImportUris(items, sourceLabel = "Shared")
            pendingNavTarget.value = AppDestination.DOCS
        }
    }
}

private val SUPPORTED_IMPORT_MIME_TYPES = arrayOf(
    "application/pdf",
    "application/msword",
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    "application/vnd.ms-excel",
    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    "application/vnd.ms-powerpoint",
    "application/vnd.openxmlformats-officedocument.presentationml.presentation",
    "text/plain",
    "text/csv",
    "application/zip",
    "application/x-zip-compressed"
)

@Composable
private fun VanishlyRoot(
    viewModel: MainViewModel,
    docViewModel: DocOrganizerViewModel,
    openVaultInitially: Boolean,
    pendingNavTarget: AppDestination?,
    onConsumeNavTarget: () -> Unit
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val docState by docViewModel.uiState.collectAsStateWithLifecycle()
    val destinations = remember { AppDestination.entries }
    val pagerState = rememberPagerState(
        initialPage = when {
            pendingNavTarget != null -> pendingNavTarget.ordinal
            openVaultInitially -> AppDestination.STATUS_VAULT.ordinal
            else -> 0
        },
        pageCount = { destinations.size }
    )
    var statusVaultSection by remember {
        mutableStateOf(if (openVaultInitially) StatusVaultSection.SAVED else StatusVaultSection.LIVE)
    }
    val scope = rememberCoroutineScope()
    val currentDest = destinations[pagerState.currentPage]
    val snackbarHostState = remember { SnackbarHostState() }

    val floatingItems = remember { destinations.map { it.toFloatingItem() } }

    var pendingFolderSource by remember { mutableStateOf<MediaSource?>(null) }
    var pendingNotificationTarget by remember { mutableStateOf<String?>(null) }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        val source = pendingFolderSource
        pendingFolderSource = null
        if (uri != null && source != null) {
            viewModel.onFolderGranted(source, uri)
        }
    }

    val saveFolderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            viewModel.onSaveFolderGranted(uri)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (pendingNotificationTarget == "auto_catch") {
            viewModel.setAutoCatchNotifications(granted)
        }
        pendingNotificationTarget = null
    }

    val docImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            val items = uris.map { uri ->
                val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull()
                uri to mime
            }
            docViewModel.enqueueImportUris(items, sourceLabel = "Imported")
            scope.launch {
                pagerState.animateScrollToPage(
                    page = AppDestination.DOCS.ordinal,
                    animationSpec = spring(stiffness = Spring.StiffnessMedium)
                )
            }
        }
    }

    val vanishlyPublicFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            docViewModel.onVanishlyFolderGranted(uri)
        }
    }

    fun launchFolderPicker(source: MediaSource) {
        pendingFolderSource = source
        folderPickerLauncher.launch(SafScanner.buildInitialUri(source))
    }

    fun navigateTo(destination: AppDestination) {
        scope.launch {
            pagerState.animateScrollToPage(
                page = destination.ordinal,
                animationSpec = spring(stiffness = Spring.StiffnessMedium)
            )
        }
    }

    // Back clears selection or pops subfolder before returning to Home
    BackHandler(enabled = pagerState.currentPage != AppDestination.HOME.ordinal) {
        when {
            currentDest == AppDestination.DOCS && docState.selectedDocIds.isNotEmpty() -> {
                docViewModel.clearSelection()
            }
            currentDest == AppDestination.DOCS &&
                docState.activeFilter == DocDashboardFilter.FOLDERS &&
                docState.currentFolderId != null -> {
                val parentId = docState.folders.find { it.id == docState.currentFolderId }?.parentId
                docViewModel.openFolder(parentId)
            }
            else -> navigateTo(AppDestination.HOME)
        }
    }

    LaunchedEffect(pendingNavTarget) {
        if (pendingNavTarget != null) {
            if (pendingNavTarget == AppDestination.STATUS_VAULT && openVaultInitially) {
                statusVaultSection = StatusVaultSection.SAVED
            }
            pagerState.scrollToPage(pendingNavTarget.ordinal)
            onConsumeNavTarget()
        }
    }

    LaunchedEffect(openVaultInitially) {
        if (openVaultInitially && pendingNavTarget == null) {
            statusVaultSection = StatusVaultSection.SAVED
            pagerState.scrollToPage(AppDestination.STATUS_VAULT.ordinal)
        }
    }

    LaunchedEffect(Unit) {
        launch {
            viewModel.events.collect { message ->
                snackbarHostState.showSnackbar(message)
            }
        }
        launch {
            docViewModel.events.collect { message ->
                snackbarHostState.showSnackbar(message)
            }
        }
    }

    var isNavBarVisible by remember { mutableStateOf(true) }
    val navScrollConnection = remember {
        var accumulatedDy = 0f
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val dy = available.y
                if (dy < 0f && accumulatedDy > 0f) accumulatedDy = 0f
                if (dy > 0f && accumulatedDy < 0f) accumulatedDy = 0f
                accumulatedDy += dy
                if (accumulatedDy < -24f && isNavBarVisible) {
                    isNavBarVisible = false
                    accumulatedDy = 0f
                } else if (accumulatedDy > 20f && !isNavBarVisible) {
                    isNavBarVisible = true
                    accumulatedDy = 0f
                }
                return Offset.Zero
            }
        }
    }

    LaunchedEffect(pagerState.currentPage) {
        isNavBarVisible = true
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val useNavRail = maxWidth >= 600.dp
        val navBarBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val animatedOverlayClearance by animateDpAsState(
            targetValue = if (useNavRail || !isNavBarVisible) navBarBottomInset + 16.dp else navBarBottomInset + 104.dp,
            animationSpec = tween(durationMillis = 200),
            label = "bottom_overlay_clearance"
        )

        CompositionLocalProvider(LocalBottomOverlayClearance provides animatedOverlayClearance) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(
                            WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                        )
                    )
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        destinations.forEach { dest ->
                            val selected = currentDest == dest
                            val icon = if (selected) dest.selectedIcon else dest.unselectedIcon
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(dest) },
                                icon = {
                                    when (icon) {
                                        is NavIcon.Drawable -> Icon(
                                            painter = painterResource(icon.resId),
                                            contentDescription = dest.label,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                },
                                label = { Text(dest.label, maxLines = 1) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .nestedScroll(navScrollConnection),
                    contentAlignment = Alignment.TopCenter
                ) {
                    HorizontalPager(
                        state = pagerState,
                        beyondViewportPageCount = 1,
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 840.dp)
                    ) { pageIndex ->
                        when (destinations[pageIndex]) {
                            AppDestination.HOME -> HomeScreen(
                                state = state,
                                onRefreshScan = { viewModel.scanMediaFolders() },
                                onSwitchAccount = viewModel::switchAccount,
                                onGrantSource = ::launchFolderPicker,
                                onOpenCleaner = { category, filter ->
                                    viewModel.setCleanerCategory(category)
                                    viewModel.setCleanerFilter(filter)
                                    navigateTo(AppDestination.CLEANER)
                                },
                                onOpenStatusSaver = {
                                    statusVaultSection = StatusVaultSection.LIVE
                                    navigateTo(AppDestination.STATUS_VAULT)
                                },
                                onOpenVault = {
                                    statusVaultSection = StatusVaultSection.SAVED
                                    navigateTo(AppDestination.STATUS_VAULT)
                                }
                            )

                            AppDestination.CLEANER -> CleanerScreen(
                                state = state,
                                onGrantSource = ::launchFolderPicker,
                                onRefreshScan = { viewModel.scanMediaFolders() },
                                onSelectCategory = viewModel::setCleanerCategory,
                                onSelectFilter = viewModel::setCleanerFilter,
                                onSelectOrigin = viewModel::setOriginFilter,
                                onSelectDateRange = viewModel::setDateRangeFilter,
                                onSelectSort = viewModel::setSortOption,
                                onRunSmartScan = viewModel::runSmartPhotoScan,
                                onToggleFileSelection = { viewModel.toggleCleanerSelection(it.uri) },
                                onSelectAllVisible = viewModel::selectAllVisibleCleanerFiles,
                                onSelectAllSent = viewModel::selectAllSentFiles,
                                onSelectDuplicateCopies = viewModel::selectAllDuplicateCopies,
                                onSelectSimilarCopies = viewModel::selectAllSimilarCopies,
                                onSelectBlurryPhotos = viewModel::selectAllBlurryPhotos,
                                onClearSelection = viewModel::clearCleanerSelection,
                                onDeleteSelected = viewModel::deleteSelectedCleanerFiles,
                                onShowMessage = viewModel::emitMessage,
                                onOrganizeDocs = { docs ->
                                    if (docs.isNotEmpty()) {
                                        docViewModel.enqueueImportUris(
                                            uris = docs.map { it.uri to it.mimeType },
                                            sourceLabel = "Cleaner"
                                        )
                                        navigateTo(AppDestination.DOCS)
                                    }
                                }
                            )

                            AppDestination.DOCS -> DocOrganizerScreen(
                                state = docState,
                                isCurrentlyVisible = currentDest == AppDestination.DOCS,
                                onSyncIfNeeded = docViewModel::syncIfNeeded,
                                onSyncPublicStorage = { docViewModel.syncPublicStorage(silent = false) },
                                onConnectPublicFolder = {
                                    vanishlyPublicFolderLauncher.launch(
                                        PublicDocStorage.buildInitialVanishlyFolderUri()
                                    )
                                },
                                onBrowseImport = { docImportLauncher.launch(SUPPORTED_IMPORT_MIME_TYPES) },
                                onSelectFilter = docViewModel::setFilter,
                                onOpenFolder = docViewModel::openFolder,
                                onSelectSort = docViewModel::setSort,
                                onSearchChange = docViewModel::setSearchQuery,
                                onToggleSelectDoc = docViewModel::toggleSelectDoc,
                                onClearSelection = docViewModel::clearSelection,
                                onCreateFolder = docViewModel::createFolder,
                                onRenameFolder = docViewModel::renameFolder,
                                onDeleteFolder = docViewModel::deleteFolder,
                                onOpenDoc = docViewModel::openDocument,
                                onShareDoc = docViewModel::shareDocument,
                                onRenameDoc = docViewModel::renameDocument,
                                onMoveDocs = docViewModel::moveDocuments,
                                onCopyDoc = docViewModel::copyDocument,
                                onToggleFavDoc = docViewModel::toggleFavourite,
                                onDeleteDocs = docViewModel::deleteDocuments,
                                onConfirmImport = { newName, targetFolderId, suggestedPath ->
                                    val pending = docState.activePendingImport ?: return@DocOrganizerScreen
                                    docViewModel.confirmImport(
                                        pending = pending,
                                        newNameInput = newName,
                                        targetFolderId = targetFolderId,
                                        suggestedPathToCreate = suggestedPath
                                    )
                                },
                                onSkipImport = docViewModel::dismissCurrentPendingImport,
                                onDuplicateReplace = docViewModel::resolveDuplicateReplace,
                                onDuplicateKeepBoth = docViewModel::resolveDuplicateKeepBoth,
                                onDuplicateCancel = docViewModel::resolveDuplicateCancel
                            )

                            AppDestination.STATUS_VAULT -> StatusVaultScreen(
                                state = state,
                                activeSection = statusVaultSection,
                                isCurrentlyVisible = currentDest == AppDestination.STATUS_VAULT,
                                onSelectSection = { statusVaultSection = it },
                                onRefreshStatuses = viewModel::refreshStatuses,
                                onGrantSource = ::launchFolderPicker,
                                onSelectMediaFilter = viewModel::setStatusFilter,
                                onSaveStatus = viewModel::saveStatus,
                                onToggleSelectStatus = viewModel::toggleStatusSelection,
                                onClearStatusSelection = viewModel::clearStatusSelection,
                                onSaveSelected = viewModel::saveSelectedStatuses,
                                onToggleAutoCatch = viewModel::setAutoCatchEnabled,
                                onOpenSettings = { navigateTo(AppDestination.SETTINGS) },
                                onSaveToGallery = viewModel::saveVaultItemToGallery,
                                onDeleteSavedItem = viewModel::deleteVaultItem,
                                onDeleteSavedItems = viewModel::deleteVaultItems
                            )

                            AppDestination.SETTINGS -> SettingsScreen(
                                state = state,
                                onSetThemeMode = viewModel::setThemeMode,
                                onToggleAutoCatch = viewModel::setAutoCatchEnabled,
                                onToggleAutoCatchImages = viewModel::setAutoCatchImages,
                                onToggleAutoCatchVideos = viewModel::setAutoCatchVideos,
                                onToggleAutoCatchNotifications = { enable ->
                                    if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        !NotificationHelper.hasNotificationPermission(context)
                                    ) {
                                        pendingNotificationTarget = "auto_catch"
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        viewModel.setAutoCatchNotifications(enable)
                                    }
                                },
                                onPickSaveFolder = { saveFolderPickerLauncher.launch(null) },
                                onResetSaveFolder = viewModel::resetCustomSaveFolder,
                                onClearCache = viewModel::clearAppCache,
                                onRefreshCacheSize = viewModel::refreshCacheSize,
                                onGrantSource = ::launchFolderPicker,
                                onRemoveSource = viewModel::removeGrantedFolder,
                                onShowMessage = viewModel::emitMessage
                            )
                        }
                    }
                }
            }

            // Snackbar overlay floating cleanly above the dock
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(
                        start = 16.dp,
                        end = 16.dp,
                        bottom = if (useNavRail || !isNavBarVisible) 16.dp else 100.dp
                    )
            )

            // Single detached floating sliding-pill dock overlay with auto-hide on scroll
            if (!useNavRail) {
                val pagerPosition = pagerState.currentPage + pagerState.currentPageOffsetFraction
                AnimatedVisibility(
                    visible = isNavBarVisible,
                    enter = slideInVertically(
                        initialOffsetY = { it + 48 },
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                    ) + fadeIn(tween(180)),
                    exit = slideOutVertically(
                        targetOffsetY = { it + 48 },
                        animationSpec = tween(200)
                    ) + fadeOut(tween(150)),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(horizontal = 12.dp, vertical = 12.dp)
                ) {
                    FloatingBottomNavBar(
                        items = floatingItems,
                        pagerPosition = pagerPosition,
                        currentIndex = pagerState.currentPage,
                        onSelect = { index, _ ->
                            isNavBarVisible = true
                            scope.launch {
                                pagerState.animateScrollToPage(
                                    page = index,
                                    animationSpec = spring(stiffness = Spring.StiffnessMedium)
                                )
                            }
                        }
                    )
                }
            }
        }
    }
}
