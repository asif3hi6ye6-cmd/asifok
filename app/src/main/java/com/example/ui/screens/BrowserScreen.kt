package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.DownloadStatus
import com.example.firebase.signOutUser
import com.example.model.BrowserOverlay
import com.example.model.UiState
import com.example.ui.components.BrowserBottomBar
import com.example.ui.components.BrowserTopBar
import com.example.ui.components.ChromeStyleThreeDotMenu
import com.example.ui.findActivity
import com.example.ui.theme.NextaBrowserTheme
import com.example.ui.viewmodel.BrowserViewModel

@Composable
fun BrowserScreen(
    viewModel: BrowserViewModel,
    userEmail: String?,
    userInitial: String
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }

    val tabs by viewModel.tabs.collectAsStateWithLifecycle()
    val activeTabId by viewModel.activeTabId.collectAsStateWithLifecycle()
    val tabGroups by viewModel.tabGroups.collectAsStateWithLifecycle()
    val recentlyClosedTabs by viewModel.recentlyClosedTabs.collectAsStateWithLifecycle()
    val activeOverlay by viewModel.activeOverlay.collectAsStateWithLifecycle()
    val settings by viewModel.settingsState.collectAsStateWithLifecycle()
    val bookmarksUi by viewModel.bookmarksUiState.collectAsStateWithLifecycle()
    val historyUi by viewModel.historyUiState.collectAsStateWithLifecycle()
    val shortcuts by viewModel.shortcutsState.collectAsStateWithLifecycle()
    val downloads by viewModel.downloadsState.collectAsStateWithLifecycle()
    val networkStatus by viewModel.networkStatusState.collectAsStateWithLifecycle()
    val isDiscoverExpanded by viewModel.isDiscoverExpanded.collectAsStateWithLifecycle()
    val findState by viewModel.findState.collectAsStateWithLifecycle()
    val aiModeState by viewModel.aiModeState.collectAsStateWithLifecycle()
    val translateState by viewModel.translateState.collectAsStateWithLifecycle()
    val readingModeState by viewModel.readingModeState.collectAsStateWithLifecycle()
    val sslPrompt by viewModel.sslPrompt.collectAsStateWithLifecycle()
    val lastClosedForUndo by viewModel.lastClosedTabForUndo.collectAsStateWithLifecycle()
    val totalBlockedAds by viewModel.totalBlockedAdsCount.collectAsStateWithLifecycle()
    val customVideoView by viewModel.customVideoView.collectAsStateWithLifecycle()

    val activeTab = tabs.firstOrNull { it.id == activeTabId } ?: tabs.first()
    val bookmarksList = (bookmarksUi as? UiState.Success)?.data.orEmpty()
    val historyList = (historyUi as? UiState.Success)?.data.orEmpty()
    val isCurrentBookmarked = !activeTab.isHomePage && bookmarksList.any { it.url == activeTab.url }
    val activeDownloads = downloads.filter { it.statusEnum == DownloadStatus.DOWNLOADING }
    val hasActiveDownload = activeDownloads.isNotEmpty()
    val activeDownloadProgress = activeDownloads
        .firstOrNull { it.totalBytes > 0L }
        ?.let { (it.bytesDownloaded.toFloat() / it.totalBytes.toFloat()).coerceIn(0f, 1f) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { /* notification permission handled gracefully */ }
    )

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            viewModel.completeGeolocationPrompt(granted)
        }
    )

    val fileChooserLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
        onResult = { uris ->
            viewModel.completeFileChooser(if (uris.isEmpty()) null else uris.toTypedArray())
        }
    )

    LaunchedEffect(hasActiveDownload) {
        if (hasActiveDownload && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.toastMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(lastClosedForUndo) {
        val record = lastClosedForUndo ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = "Closed \"${record.title.take(24)}\"",
            actionLabel = "Undo"
        )
        if (result == SnackbarResult.ActionPerformed) {
            viewModel.restoreClosedTab(record)
        } else {
            viewModel.dismissUndoClosedTab()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.fileChooserTrigger.collect {
            fileChooserLauncher.launch(arrayOf("*/*"))
        }
    }

    LaunchedEffect(Unit) {
        viewModel.geolocationTrigger.collect {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                viewModel.completeGeolocationPrompt(true)
            } else {
                locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> viewModel.webViewManager.pauseAll()
                Lifecycle.Event.ON_RESUME -> viewModel.webViewManager.resumeAll()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler(enabled = findState.isVisible) {
        viewModel.closeFindInPage()
    }

    BackHandler(enabled = activeOverlay == BrowserOverlay.None && !findState.isVisible && !activeTab.isHomePage) {
        if (!viewModel.goBackInActiveTab()) {
            viewModel.goHome()
        }
    }

    val shareCurrentPage: () -> Unit = {
        val shareText = if (activeTab.isHomePage) "NEXTA Browser" else "${activeTab.title}\n${activeTab.url}"
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, activeTab.title)
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        context.startActivity(Intent.createChooser(sendIntent, "Share webpage"))
    }

    NextaBrowserTheme(
        themeMode = settings.themeEnum,
        isIncognito = activeTab.isIncognito
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                topBar = {
                    BrowserTopBar(
                        activeTab = activeTab,
                        tabCount = tabs.size,
                        isBookmarked = isCurrentBookmarked,
                        adBlockerEnabled = settings.adBlockerEnabled,
                        userInitial = userInitial,
                        findState = findState,
                        historySuggestions = historyList,
                        bookmarkSuggestions = bookmarksList,
                        onGoHome = {
                            viewModel.goHome()
                            viewModel.maybeTriggerBrowserOwnedTimedAd(activity, BrowserOverlay.None)
                        },
                        onSubmitUrl = { viewModel.navigateToInput(it) },
                        onReloadOrStop = { viewModel.reloadOrStopActiveTab() },
                        onOpenTabSwitcher = {
                            viewModel.setOverlay(BrowserOverlay.TabSwitcher)
                            viewModel.maybeTriggerBrowserOwnedTimedAd(activity, BrowserOverlay.TabSwitcher)
                        },
                        onOpenSiteControls = { viewModel.setOverlay(BrowserOverlay.SiteControls) },
                        onFindQueryChange = { viewModel.updateFindQuery(it) },
                        onFindNext = { viewModel.findNextMatch(it) },
                        onCloseFind = { viewModel.closeFindInPage() },
                        menuContent = { expanded, onDismiss ->
                            ChromeStyleThreeDotMenu(
                                expanded = expanded,
                                onDismiss = onDismiss,
                                canGoForward = activeTab.canGoForward,
                                isBookmarked = isCurrentBookmarked,
                                isDesktopSite = activeTab.isDesktopMode,
                                isHomePage = activeTab.isHomePage,
                                onForward = { viewModel.goForwardInActiveTab() },
                                onBookmarkToggle = { viewModel.toggleBookmarkForActiveTab() },
                                onDownloadsQuick = {
                                    viewModel.setOverlay(BrowserOverlay.Downloads)
                                    viewModel.maybeTriggerBrowserOwnedTimedAd(activity, BrowserOverlay.Downloads)
                                },
                                onSiteInfoQuick = { viewModel.setOverlay(BrowserOverlay.SiteControls) },
                                onReloadQuick = { viewModel.reloadOrStopActiveTab() },
                                onNewTab = {
                                    viewModel.createNewTab(isIncognito = false)
                                    viewModel.maybeTriggerBrowserOwnedTimedAd(activity, BrowserOverlay.None)
                                },
                                onNewIncognitoTab = {
                                    viewModel.createNewTab(isIncognito = true)
                                    viewModel.maybeTriggerBrowserOwnedTimedAd(activity, BrowserOverlay.None)
                                },
                                onAddTabToNewGroup = { viewModel.setOverlay(BrowserOverlay.AddToGroup) },
                                onHistory = {
                                    viewModel.setOverlay(BrowserOverlay.History)
                                    viewModel.maybeTriggerBrowserOwnedTimedAd(activity, BrowserOverlay.History)
                                },
                                onDeleteBrowsingData = { viewModel.setOverlay(BrowserOverlay.DeleteBrowsingData) },
                                onSiteControls = { viewModel.setOverlay(BrowserOverlay.SiteControls) },
                                onDownloads = {
                                    viewModel.setOverlay(BrowserOverlay.Downloads)
                                    viewModel.maybeTriggerBrowserOwnedTimedAd(activity, BrowserOverlay.Downloads)
                                },
                                onBookmarks = {
                                    viewModel.setOverlay(BrowserOverlay.Bookmarks)
                                    viewModel.maybeTriggerBrowserOwnedTimedAd(activity, BrowserOverlay.Bookmarks)
                                },
                                onRecentTabs = { viewModel.setOverlay(BrowserOverlay.RecentTabs) },
                                onShare = shareCurrentPage,
                                onFindInPage = { viewModel.openFindInPage() },
                                onTranslate = { viewModel.openTranslateOverlay() },
                                onShowReadingMode = { viewModel.openReadingMode() },
                                onInstallShortcut = { viewModel.installAndCreateShortcutForActiveTab() },
                                onToggleDesktopSite = { viewModel.toggleDesktopModeForActiveTab() },
                                onSettings = { viewModel.setOverlay(BrowserOverlay.Settings) },
                                onHelpAndFeedback = { viewModel.setOverlay(BrowserOverlay.HelpAndFeedback) }
                            )
                        }
                    )
                },
                bottomBar = {
                    if (!activeTab.isHomePage) {
                        BrowserBottomBar(
                            activeTab = activeTab,
                            isBookmarked = isCurrentBookmarked,
                            hasActiveDownload = hasActiveDownload,
                            activeDownloadProgress = activeDownloadProgress,
                            onBack = {
                                if (!viewModel.goBackInActiveTab()) {
                                    viewModel.goHome()
                                }
                            },
                            onForward = { viewModel.goForwardInActiveTab() },
                            onReloadOrStop = { viewModel.reloadOrStopActiveTab() },
                            onBookmarkToggle = { viewModel.toggleBookmarkForActiveTab() },
                            onOpenDownloads = {
                                viewModel.setOverlay(BrowserOverlay.Downloads)
                                viewModel.maybeTriggerBrowserOwnedTimedAd(activity, BrowserOverlay.Downloads)
                            }
                        )
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (activeTab.isHomePage) {
                        BrowserHomeContent(
                            isIncognito = activeTab.isIncognito,
                            searchEngine = settings.engineEnum,
                            nextaAdsEnabled = settings.nextaAdsEnabled,
                            userShortcuts = shortcuts,
                            recentHistory = historyList,
                            recentlyClosedTabs = recentlyClosedTabs,
                            isDiscoverExpanded = isDiscoverExpanded,
                            onSearchOrUrlSubmit = { viewModel.navigateToInput(it) },
                            onOpenAiMode = { viewModel.openAiMode(it) },
                            onOpenUrl = { viewModel.navigateToInput(it) },
                            onAddShortcut = { title, url -> viewModel.addHomeShortcut(title, url) },
                            onDeleteShortcut = { viewModel.deleteShortcut(it) },
                            onToggleDiscover = { viewModel.toggleDiscoverFeed() },
                            onRestoreClosedTab = { viewModel.restoreClosedTab(it) }
                        )
                    } else {
                        Box(modifier = Modifier.fillMaxSize()) {
                            AndroidView(
                                factory = { ctx ->
                                    FrameLayout(ctx).apply {
                                        layoutParams = ViewGroup.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT
                                        )
                                    }
                                },
                                update = { container ->
                                    val targetWebView = viewModel.getOrCreateActiveWebView(context, activeTab)
                                    if (container.childCount != 1 || container.getChildAt(0) !== targetWebView) {
                                        container.removeAllViews()
                                        (targetWebView.parent as? ViewGroup)?.removeView(targetWebView)
                                        container.addView(targetWebView)
                                    }
                                },
                                modifier = Modifier.fillMaxSize()
                            )

                            if (!activeTab.errorMessage.isNullOrBlank()) {
                                WebpageErrorOverlay(
                                    url = activeTab.url,
                                    errorDescription = activeTab.errorMessage,
                                    onReload = { viewModel.reloadOrStopActiveTab() },
                                    onGoHome = { viewModel.goHome() }
                                )
                            }
                        }
                    }
                }
            }

            // Full-Screen Overlays & Bottom Sheets
            when (activeOverlay) {
                BrowserOverlay.None -> Unit
                BrowserOverlay.TabSwitcher -> TabSwitcherScreen(
                    tabs = tabs,
                    activeTabId = activeTab.id,
                    tabGroups = tabGroups,
                    nextaAdsEnabled = settings.nextaAdsEnabled,
                    onSelectTab = { viewModel.selectTab(it) },
                    onCloseTab = { viewModel.closeTab(it) },
                    onNewTab = { incognito -> viewModel.createNewTab(isIncognito = incognito) },
                    onCloseAllTabs = { incognitoOnly -> viewModel.closeAllTabs(incognitoOnly) },
                    onToggleGroupCollapsed = { viewModel.toggleGroupCollapsed(it) },
                    onUngroup = { viewModel.ungroupTabs(it) },
                    onBack = { viewModel.setOverlay(BrowserOverlay.None) }
                )
                BrowserOverlay.Bookmarks -> BookmarksScreen(
                    uiState = bookmarksUi,
                    nextaAdsEnabled = settings.nextaAdsEnabled,
                    onOpenUrl = { url ->
                        viewModel.setOverlay(BrowserOverlay.None)
                        viewModel.navigateToInput(url)
                    },
                    onAddBookmark = { t, u, f -> viewModel.addManualBookmark(t, u, f) },
                    onMoveFolder = { id, folder -> viewModel.updateBookmarkFolder(id, folder) },
                    onDeleteBookmark = { viewModel.deleteBookmark(it) },
                    onBack = { viewModel.setOverlay(BrowserOverlay.None) }
                )
                BrowserOverlay.History -> HistoryScreen(
                    uiState = historyUi,
                    nextaAdsEnabled = settings.nextaAdsEnabled,
                    onOpenUrl = { url ->
                        viewModel.setOverlay(BrowserOverlay.None)
                        viewModel.navigateToInput(url)
                    },
                    onDeleteEntry = { viewModel.deleteHistoryEntry(it) },
                    onOpenClearData = { viewModel.setOverlay(BrowserOverlay.DeleteBrowsingData) },
                    onBack = { viewModel.setOverlay(BrowserOverlay.None) }
                )
                BrowserOverlay.Downloads -> DownloadsScreen(
                    downloads = downloads,
                    networkStatus = networkStatus,
                    nextaAdsEnabled = settings.nextaAdsEnabled,
                    onOpenDownload = { viewModel.openDownload(context, it) },
                    onCancelDownload = { viewModel.cancelDownload(it) },
                    onRetryDownload = { viewModel.retryDownload(it) },
                    onDeleteDownload = { viewModel.deleteDownload(it) },
                    onStartDirectDownload = { viewModel.startDirectDownload(it) },
                    onBack = { viewModel.setOverlay(BrowserOverlay.None) }
                )
                BrowserOverlay.Settings -> SettingsScreen(
                    settings = settings,
                    userEmail = userEmail,
                    totalBlockedAds = totalBlockedAds,
                    onSearchEngineChange = { viewModel.updateSearchEngine(it) },
                    onThemeModeChange = { viewModel.updateThemeMode(it) },
                    onUpdateSetting = { key, value -> viewModel.updateSetting(key, value) },
                    onToggleAdBlocker = { viewModel.updateAdBlockerEnabled(it) },
                    onToggleNextaAds = { viewModel.updateNextaAdsEnabled(it) },
                    onAdIntervalChange = { viewModel.updateAdIntervalMinutes(it) },
                    onTextZoomChange = { viewModel.updateTextZoom(it) },
                    onOpenDeleteBrowsingData = { viewModel.setOverlay(BrowserOverlay.DeleteBrowsingData) },
                    onSignOut = {
                        val cm = CredentialManager.create(context)
                        signOutUser(cm, scope)
                    },
                    onBack = { viewModel.setOverlay(BrowserOverlay.None) }
                )
                BrowserOverlay.ReadingMode -> ReadingModeScreen(
                    state = readingModeState,
                    onFontSizeChange = { viewModel.setReadingFontSize(it) },
                    onThemeChange = { viewModel.setReadingTheme(it) },
                    onSummarize = { viewModel.summarizeCurrentArticle() },
                    onBack = { viewModel.setOverlay(BrowserOverlay.None) }
                )
                BrowserOverlay.DeleteBrowsingData -> DeleteBrowsingDataDialog(
                    onConfirmClear = { h, c, ca -> viewModel.clearBrowsingData(h, c, ca) },
                    onDismiss = { viewModel.setOverlay(BrowserOverlay.None) }
                )
                BrowserOverlay.SiteControls -> SiteControlsSheet(
                    activeTab = activeTab,
                    settings = settings,
                    onToggleAdBlocker = { viewModel.updateAdBlockerEnabled(it) },
                    onToggleJavascript = { viewModel.updateSetting("javascriptEnabled", it) },
                    onTogglePopups = { viewModel.updateSetting("blockPopups", it) },
                    onToggleDesktopMode = { viewModel.toggleDesktopModeForActiveTab() },
                    onTextZoomChange = { viewModel.updateTextZoom(it) },
                    onClearSiteData = { viewModel.clearBrowsingData(clearHistory = false, clearCookies = true, clearCache = true) },
                    onDismiss = { viewModel.setOverlay(BrowserOverlay.None) }
                )
                BrowserOverlay.RecentTabs -> RecentTabsSheet(
                    recentlyClosedTabs = recentlyClosedTabs,
                    openTabs = tabs,
                    onRestoreClosedTab = { viewModel.restoreClosedTab(it) },
                    onSelectOpenTab = { viewModel.selectTab(it) },
                    onDismiss = { viewModel.setOverlay(BrowserOverlay.None) }
                )
                BrowserOverlay.AddToGroup -> AddToGroupDialog(
                    existingGroups = tabGroups,
                    onCreateGroup = { name -> viewModel.createTabGroupAndAddTab(name, activeTab.id) },
                    onAssignExisting = { grpId -> viewModel.assignTabToGroup(activeTab.id, grpId) },
                    onDismiss = { viewModel.setOverlay(BrowserOverlay.None) }
                )
                BrowserOverlay.AiMode -> AiModeSheet(
                    state = aiModeState,
                    currentPageTitle = activeTab.title,
                    currentPageUrl = activeTab.url,
                    onAsk = { viewModel.askAiMode(it) },
                    onSearchWeb = { query -> viewModel.navigateToInput(query) },
                    onDismiss = { viewModel.setOverlay(BrowserOverlay.None) }
                )
                BrowserOverlay.Translate -> TranslateSheet(
                    state = translateState,
                    onSelectLanguage = { viewModel.runTranslation(it) },
                    onDismiss = { viewModel.setOverlay(BrowserOverlay.None) }
                )
                BrowserOverlay.HelpAndFeedback -> HelpAndFeedbackSheet(
                    onSubmitFeedback = { viewModel.notify("Thank you! Feedback recorded.") },
                    onDismiss = { viewModel.setOverlay(BrowserOverlay.None) }
                )
            }

            sslPrompt?.let { prompt ->
                AlertDialog(
                    onDismissRequest = { viewModel.resolveSslPrompt(false) },
                    title = { Text("Security warning") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(prompt.errorSummary)
                            Text(
                                text = prompt.url,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { viewModel.resolveSslPrompt(false) }) {
                            Text("Back to safety")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { viewModel.resolveSslPrompt(true) }) {
                            Text("Proceed anyway")
                        }
                    }
                )
            }
            customVideoView?.let { videoView ->
                BackHandler { viewModel.exitFullscreenVideo() }
                AndroidView(
                    factory = {
                        (videoView.parent as? ViewGroup)?.removeView(videoView)
                        videoView
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .background(androidx.compose.ui.graphics.Color.Black)
                )
            }
        }
    }
}

@Composable
private fun WebpageErrorOverlay(
    url: String,
    errorDescription: String,
    onReload: () -> Unit,
    onGoHome: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(28.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Filled.CloudOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(56.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "This site can't be reached",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = errorDescription,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = url,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(22.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = onReload) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Reload")
                }
                TextButton(onClick = onGoHome) {
                    Text("Go Home")
                }
            }
        }
    }
}
