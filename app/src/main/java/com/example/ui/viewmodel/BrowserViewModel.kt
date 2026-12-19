package com.example.ui.viewmodel

import android.app.Activity
import android.content.Context
import android.net.Uri
import android.util.Log
import android.view.View
import android.webkit.GeolocationPermissions
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ads.NextaAdManager
import com.example.browser.SslPromptState
import com.example.browser.WebAdBlocker
import com.example.browser.WebViewCallbacks
import com.example.browser.WebViewManager
import com.example.data.local.DownloadRecord
import com.example.data.local.DownloadStatus
import com.example.data.repository.AiBrowserRepository
import com.example.data.repository.BrowserFirestoreRepository
import com.example.data.repository.DownloadRepository
import com.example.data.repository.NetworkStatus
import com.example.model.BookmarkItem
import com.example.model.BrowserOverlay
import com.example.model.BrowserTab
import com.example.model.ClosedTabRecord
import com.example.model.HistoryItem
import com.example.model.HomeShortcut
import com.example.model.NEXTA_HOME_URL
import com.example.model.ReadableArticle
import com.example.model.SearchEngine
import com.example.model.TabGroup
import com.example.model.ThemeMode
import com.example.model.UiState
import com.example.model.UserBrowserSettings
import com.example.ui.theme.GroupColors
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class FindInPageState(
    val isVisible: Boolean = false,
    val query: String = "",
    val activeMatch: Int = 0,
    val totalMatches: Int = 0
)

data class AiModeState(
    val prompt: String = "",
    val isStreaming: Boolean = false,
    val responseText: String = "",
    val errorMessage: String? = null
)

data class TranslateUiState(
    val targetLanguage: String = "Spanish",
    val isTranslating: Boolean = false,
    val translatedText: String = "",
    val sourceTitle: String = "",
    val errorMessage: String? = null
)

data class ReadingModeState(
    val isLoading: Boolean = false,
    val article: ReadableArticle? = null,
    val fontSizeSp: Int = 17,
    val readerTheme: Int = 0, // 0=Dark, 1=Sepia, 2=Light
    val summaryText: String = "",
    val isSummarizing: Boolean = false,
    val summaryError: String? = null
)

class BrowserViewModel(
    private val context: Context,
    private val currentUserId: String,
    private val userDisplayName: String?,
    private val firestoreRepo: BrowserFirestoreRepository,
    private val downloadRepo: DownloadRepository,
    private val aiRepo: AiBrowserRepository
) : ViewModel(), WebViewCallbacks {

    val webAdBlocker = WebAdBlocker(context)
    val webViewManager = WebViewManager(context, this, webAdBlocker)
    val adManager = NextaAdManager()
    val totalBlockedAdsCount: StateFlow<Long> = webAdBlocker.totalBlockedCount

    private val _tabs = MutableStateFlow(
        listOf(BrowserTab(id = newId("tab"), url = NEXTA_HOME_URL, title = "New Tab"))
    )
    val tabs: StateFlow<List<BrowserTab>> = _tabs.asStateFlow()

    private val _activeTabId = MutableStateFlow(_tabs.value.first().id)
    val activeTabId: StateFlow<String> = _activeTabId.asStateFlow()

    private val _tabGroups = MutableStateFlow<List<TabGroup>>(emptyList())
    val tabGroups: StateFlow<List<TabGroup>> = _tabGroups.asStateFlow()

    private val _recentlyClosedTabs = MutableStateFlow<List<ClosedTabRecord>>(emptyList())
    val recentlyClosedTabs: StateFlow<List<ClosedTabRecord>> = _recentlyClosedTabs.asStateFlow()

    private val _activeOverlay = MutableStateFlow<BrowserOverlay>(BrowserOverlay.None)
    val activeOverlay: StateFlow<BrowserOverlay> = _activeOverlay.asStateFlow()

    private val _isDiscoverExpanded = MutableStateFlow(true)
    val isDiscoverExpanded: StateFlow<Boolean> = _isDiscoverExpanded.asStateFlow()

    private val _findState = MutableStateFlow(FindInPageState())
    val findState: StateFlow<FindInPageState> = _findState.asStateFlow()

    private val _aiModeState = MutableStateFlow(AiModeState())
    val aiModeState: StateFlow<AiModeState> = _aiModeState.asStateFlow()

    private val _translateState = MutableStateFlow(TranslateUiState())
    val translateState: StateFlow<TranslateUiState> = _translateState.asStateFlow()

    private val _readingModeState = MutableStateFlow(ReadingModeState())
    val readingModeState: StateFlow<ReadingModeState> = _readingModeState.asStateFlow()

    private val _sslPrompt = MutableStateFlow<SslPromptState?>(null)
    val sslPrompt: StateFlow<SslPromptState?> = _sslPrompt.asStateFlow()

    private val _toastMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastMessages = _toastMessages.asSharedFlow()

    private val _lastClosedTabForUndo = MutableStateFlow<ClosedTabRecord?>(null)
    val lastClosedTabForUndo: StateFlow<ClosedTabRecord?> = _lastClosedTabForUndo.asStateFlow()

    // Pending WebView runtime callbacks
    var pendingFileChooserCallback: ValueCallback<Array<Uri>>? = null
    private val _fileChooserTrigger = MutableSharedFlow<Boolean>(extraBufferCapacity = 4)
    val fileChooserTrigger = _fileChooserTrigger.asSharedFlow()

    var pendingGeolocationOrigin: String? = null
    var pendingGeolocationCallback: GeolocationPermissions.Callback? = null
    private val _geolocationTrigger = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val geolocationTrigger = _geolocationTrigger.asSharedFlow()

    private val _customVideoView = MutableStateFlow<View?>(null)
    val customVideoView: StateFlow<View?> = _customVideoView.asStateFlow()
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null

    private var aiJob: Job? = null
    private var translateJob: Job? = null
    private var summaryJob: Job? = null

    val settingsState: StateFlow<UserBrowserSettings> = firestoreRepo.observeSettings(currentUserId)
        .catch { error ->
            unwrapAndRethrowIfCancelled(error)
            Log.w(TAG, "Error observing settings", error)
            emit(UserBrowserSettings(userId = currentUserId, displayName = userDisplayName))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UserBrowserSettings(userId = currentUserId, displayName = userDisplayName)
        )

    val bookmarksUiState: StateFlow<UiState<List<BookmarkItem>>> =
        firestoreRepo.observeBookmarks(currentUserId)
            .map<List<BookmarkItem>, UiState<List<BookmarkItem>>> { UiState.Success(it) }
            .catch { error ->
                val fsError = unwrapFirestoreError(error)
                if (fsError == null && error is CancellationException) throw error
                val root = fsError ?: error
                Log.w(TAG, "Error observing bookmarks", root)
                emit(UiState.Error(root.localizedMessage ?: "Failed to load bookmarks"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val historyUiState: StateFlow<UiState<List<HistoryItem>>> =
        firestoreRepo.observeHistory(currentUserId)
            .map<List<HistoryItem>, UiState<List<HistoryItem>>> { UiState.Success(it) }
            .catch { error ->
                val fsError = unwrapFirestoreError(error)
                if (fsError == null && error is CancellationException) throw error
                val root = fsError ?: error
                Log.w(TAG, "Error observing history", root)
                emit(UiState.Error(root.localizedMessage ?: "Failed to load history"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val shortcutsState: StateFlow<List<HomeShortcut>> =
        firestoreRepo.observeShortcuts(currentUserId)
            .catch { error ->
                unwrapAndRethrowIfCancelled(error)
                Log.w(TAG, "Error observing shortcuts", error)
                emit(emptyList())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = emptyList()
            )

    val downloadsState: StateFlow<List<DownloadRecord>> =
        downloadRepo.observeDownloads()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = emptyList()
            )

    val networkStatusState: StateFlow<NetworkStatus> =
        downloadRepo.observeNetworkStatus()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = downloadRepo.getNetworkStatus()
            )

    init {
        adManager.initialize(context)
        viewModelScope.launch {
            firestoreRepo.ensureSettingsInitialized(currentUserId, userDisplayName)
        }
        viewModelScope.launch {
            settingsState.collect { settings ->
                webViewManager.adBlockerEnabled = settings.adBlockerEnabled
                val tabFlags = _tabs.value.associate { it.id to (it.isIncognito to it.isDesktopMode) }
                webViewManager.applySettingsToAll(settings, tabFlags)
                adManager.preloadInterstitialIfEligible(
                    context = context,
                    nextaAdsEnabled = settings.nextaAdsEnabled,
                    adIntervalMinutes = settings.adIntervalMinutes
                )
            }
        }
    }

    fun activeTab(): BrowserTab =
        _tabs.value.firstOrNull { it.id == _activeTabId.value } ?: _tabs.value.first()

    fun getOrCreateActiveWebView(activityContext: Context, tab: BrowserTab): WebView {
        val wv = webViewManager.getOrCreateWebView(
            activityContext = activityContext,
            tabId = tab.id,
            isIncognito = tab.isIncognito,
            isDesktopMode = tab.isDesktopMode,
            settings = settingsState.value
        )
        if (!tab.isHomePage && wv.url.isNullOrBlank() && wv.originalUrl.isNullOrBlank()) {
            webViewManager.loadUrl(
                tabId = tab.id,
                url = tab.url,
                isIncognito = tab.isIncognito,
                isDesktopMode = tab.isDesktopMode,
                settings = settingsState.value
            )
        }
        return wv
    }

    fun navigateToInput(input: String, tabId: String = _activeTabId.value) {
        val currentSettings = settingsState.value
        val resolved = WebViewManager.resolveInputToUrl(input, currentSettings.engineEnum)
        _tabs.update { list ->
            list.map { tab ->
                if (tab.id == tabId) {
                    tab.copy(
                        url = resolved,
                        errorMessage = null,
                        isLoading = resolved != NEXTA_HOME_URL,
                        progress = if (resolved != NEXTA_HOME_URL) 10 else 0
                    )
                } else tab
            }
        }
        if (resolved != NEXTA_HOME_URL) {
            val tab = _tabs.value.firstOrNull { it.id == tabId }
            webViewManager.loadUrl(
                tabId = tabId,
                url = resolved,
                isIncognito = tab?.isIncognito ?: false,
                isDesktopMode = tab?.isDesktopMode ?: false,
                settings = currentSettings
            )
        }
    }

    fun goHome() {
        val current = activeTab()
        _findState.value = FindInPageState()
        webViewManager.clearFindMatches(current.id)
        val homeUrl = settingsState.value.homepageUrl.ifBlank { NEXTA_HOME_URL }
        if (homeUrl == NEXTA_HOME_URL) {
            _tabs.update { list ->
                list.map {
                    if (it.id == current.id) {
                        it.copy(
                            url = NEXTA_HOME_URL,
                            title = if (it.isIncognito) "Incognito Tab" else "New Tab",
                            isLoading = false,
                            progress = 0,
                            errorMessage = null
                        )
                    } else it
                }
            }
        } else {
            navigateToInput(homeUrl, current.id)
        }
        _activeOverlay.value = BrowserOverlay.None
    }

    fun createNewTab(
        isIncognito: Boolean = false,
        initialUrl: String = NEXTA_HOME_URL,
        groupId: String? = null
    ) {
        captureCurrentThumbnail()
        val tab = BrowserTab(
            id = newId("tab"),
            url = initialUrl,
            title = if (isIncognito) "Incognito Tab" else "New Tab",
            isIncognito = isIncognito,
            groupId = groupId
        )
        _tabs.update { it + tab }
        _activeTabId.value = tab.id
        _activeOverlay.value = BrowserOverlay.None
        _findState.value = FindInPageState()
        if (initialUrl != NEXTA_HOME_URL) {
            navigateToInput(initialUrl, tab.id)
        }
    }

    fun selectTab(tabId: String) {
        if (_tabs.value.none { it.id == tabId }) return
        captureCurrentThumbnail()
        _activeTabId.value = tabId
        _activeOverlay.value = BrowserOverlay.None
        _findState.value = FindInPageState()
        _tabs.update { list ->
            list.map { if (it.id == tabId) it.copy(lastActiveAtMillis = System.currentTimeMillis()) else it }
        }
    }

    fun closeTab(tabId: String) {
        val list = _tabs.value
        val closing = list.firstOrNull { it.id == tabId } ?: return
        if (tabId == _activeTabId.value && _customVideoView.value != null) {
            exitFullscreenVideo()
        }
        if (!closing.isIncognito && !closing.isHomePage) {
            val closedRecord = ClosedTabRecord(closing.url, closing.title, false)
            _recentlyClosedTabs.update { (listOf(closedRecord) + it).take(20) }
            _lastClosedTabForUndo.value = closedRecord
        }

        val remaining = list.filterNot { it.id == tabId }
        webViewManager.destroyTab(tabId, closing.isIncognito)

        if (closing.isIncognito && remaining.none { it.isIncognito }) {
            webViewManager.clearIncognitoSessionData()
        }

        if (remaining.isEmpty()) {
            val fresh = BrowserTab(id = newId("tab"), url = NEXTA_HOME_URL, title = "New Tab")
            _tabs.value = listOf(fresh)
            _activeTabId.value = fresh.id
        } else {
            _tabs.value = remaining
            if (_activeTabId.value == tabId) {
                _activeTabId.value = remaining.last().id
            }
        }
    }

    fun closeAllTabs(incognitoOnly: Boolean) {
        val toClose = _tabs.value.filter { if (incognitoOnly) it.isIncognito else !it.isIncognito }
        toClose.forEach { tab ->
            if (!tab.isIncognito && !tab.isHomePage) {
                _recentlyClosedTabs.update {
                    (listOf(ClosedTabRecord(tab.url, tab.title, false)) + it).take(20)
                }
            }
            webViewManager.destroyTab(tab.id, tab.isIncognito)
        }
        if (incognitoOnly) {
            webViewManager.clearIncognitoSessionData()
        }
        val remaining = _tabs.value.filterNot { if (incognitoOnly) it.isIncognito else !it.isIncognito }
        if (remaining.isEmpty()) {
            val fresh = BrowserTab(id = newId("tab"))
            _tabs.value = listOf(fresh)
            _activeTabId.value = fresh.id
        } else {
            _tabs.value = remaining
            if (remaining.none { it.id == _activeTabId.value }) {
                _activeTabId.value = remaining.last().id
            }
        }
    }

    fun restoreClosedTab(record: ClosedTabRecord) {
        _recentlyClosedTabs.update { it - record }
        if (_lastClosedTabForUndo.value == record) {
            _lastClosedTabForUndo.value = null
        }
        createNewTab(isIncognito = false, initialUrl = record.url)
    }

    fun dismissUndoClosedTab() {
        _lastClosedTabForUndo.value = null
    }

    fun createTabGroupAndAddTab(groupName: String, tabId: String = _activeTabId.value) {
        val cleanName = groupName.trim().ifBlank { "Group ${_tabGroups.value.size + 1}" }
        val color = GroupColors[_tabGroups.value.size % GroupColors.size]
        val group = TabGroup(id = newId("grp"), title = cleanName, colorHex = color)
        _tabGroups.update { it + group }
        _tabs.update { list ->
            list.map { if (it.id == tabId) it.copy(groupId = group.id) else it }
        }
        _activeOverlay.value = BrowserOverlay.None
        notify("Added tab to \"$cleanName\"")
    }

    fun assignTabToGroup(tabId: String, groupId: String?) {
        _tabs.update { list ->
            list.map { if (it.id == tabId) it.copy(groupId = groupId) else it }
        }
        _activeOverlay.value = BrowserOverlay.None
    }

    fun toggleGroupCollapsed(groupId: String) {
        _tabGroups.update { list ->
            list.map { if (it.id == groupId) it.copy(isCollapsed = !it.isCollapsed) else it }
        }
    }

    fun ungroupTabs(groupId: String) {
        _tabs.update { list ->
            list.map { if (it.groupId == groupId) it.copy(groupId = null) else it }
        }
        _tabGroups.update { list -> list.filterNot { it.id == groupId } }
    }

    fun goBackInActiveTab(): Boolean {
        val tab = activeTab()
        if (tab.isHomePage) return false
        return webViewManager.goBack(tab.id)
    }

    fun goForwardInActiveTab() {
        val tab = activeTab()
        if (!tab.isHomePage) {
            webViewManager.goForward(tab.id)
        }
    }

    fun reloadOrStopActiveTab() {
        val tab = activeTab()
        if (tab.isHomePage) return
        if (tab.isLoading) {
            webViewManager.stopLoading(tab.id)
            _tabs.update { list ->
                list.map { if (it.id == tab.id) it.copy(isLoading = false, progress = 0) else it }
            }
        } else {
            _tabs.update { list ->
                list.map { if (it.id == tab.id) it.copy(errorMessage = null, isLoading = true) else it }
            }
            webViewManager.reload(tab.id)
        }
    }

    fun toggleDesktopModeForActiveTab() {
        val tab = activeTab()
        val next = !tab.isDesktopMode
        _tabs.update { list ->
            list.map { if (it.id == tab.id) it.copy(isDesktopMode = next) else it }
        }
        if (!tab.isHomePage) {
            webViewManager.setDesktopMode(tab.id, next, tab.isIncognito, settingsState.value)
        }
        notify(if (next) "Desktop site enabled" else "Mobile site enabled")
    }

    fun toggleBookmarkForActiveTab() {
        val tab = activeTab()
        if (tab.isHomePage) {
            notify("Open a webpage to bookmark it")
            return
        }
        val currentBookmarks = (bookmarksUiState.value as? UiState.Success)?.data.orEmpty()
        val existing = currentBookmarks.firstOrNull { it.url == tab.url }
        viewModelScope.launch {
            if (existing != null) {
                firestoreRepo.deleteBookmark(currentUserId, existing.id)
                    .onSuccess { notify("Bookmark removed") }
                    .onFailure { notify(it.localizedMessage ?: "Failed to remove bookmark") }
            } else {
                firestoreRepo.saveBookmark(currentUserId, tab.title, tab.url)
                    .onSuccess { notify("Bookmarked \"${tab.title.take(28)}\"") }
                    .onFailure { notify(it.localizedMessage ?: "Failed to save bookmark") }
            }
        }
    }

    fun addManualBookmark(title: String, url: String, folder: String) {
        viewModelScope.launch {
            firestoreRepo.saveBookmark(currentUserId, title, url, folder)
                .onSuccess { notify("Bookmark saved") }
                .onFailure { notify(it.localizedMessage ?: "Could not save bookmark") }
        }
    }

    fun updateBookmarkFolder(bookmarkId: String, folder: String) {
        viewModelScope.launch {
            firestoreRepo.updateBookmarkFolder(currentUserId, bookmarkId, folder)
                .onSuccess { notify("Moved to $folder") }
                .onFailure { notify(it.localizedMessage ?: "Failed to move bookmark") }
        }
    }

    fun deleteBookmark(bookmarkId: String) {
        viewModelScope.launch {
            firestoreRepo.deleteBookmark(currentUserId, bookmarkId)
                .onFailure { notify(it.localizedMessage ?: "Failed to delete bookmark") }
        }
    }

    fun deleteHistoryEntry(historyId: String) {
        viewModelScope.launch {
            firestoreRepo.deleteHistoryEntry(currentUserId, historyId)
                .onFailure { notify(it.localizedMessage ?: "Failed to delete entry") }
        }
    }

    fun clearBrowsingData(
        clearHistory: Boolean,
        clearCookies: Boolean,
        clearCache: Boolean
    ) {
        webViewManager.clearBrowsingData(clearCache = clearCache, clearCookies = clearCookies)
        viewModelScope.launch {
            if (clearHistory) {
                firestoreRepo.clearAllHistory(currentUserId)
                    .onFailure { notify(it.localizedMessage ?: "Failed to clear cloud history") }
            }
            _activeOverlay.value = BrowserOverlay.None
            notify("Browsing data cleared")
        }
    }

    fun addHomeShortcut(title: String, url: String) {
        val cleanUrl = WebViewManager.resolveInputToUrl(url, settingsState.value.engineEnum)
        viewModelScope.launch {
            val nextOrder = shortcutsState.value.size.toLong()
            firestoreRepo.addShortcut(currentUserId, title, cleanUrl, nextOrder)
                .onSuccess { notify("Added shortcut for $title") }
                .onFailure { notify(it.localizedMessage ?: "Failed to add shortcut") }
        }
    }

    fun installAndCreateShortcutForActiveTab() {
        val tab = activeTab()
        if (tab.isHomePage) {
            notify("Open a website first to create a shortcut")
            return
        }
        viewModelScope.launch {
            val nextOrder = shortcutsState.value.size.toLong()
            firestoreRepo.addShortcut(currentUserId, tab.title, tab.url, nextOrder)
        }
        val pinned = webViewManager.requestPinHomeScreenShortcut(context, tab.title, tab.url)
        notify(
            if (pinned) "Shortcut added to NEXTA Home & requested on launcher"
            else "Shortcut added to NEXTA Home"
        )
    }

    fun deleteShortcut(shortcutId: String) {
        viewModelScope.launch {
            firestoreRepo.deleteShortcut(currentUserId, shortcutId)
        }
    }

    fun updateSetting(key: String, value: Any) {
        viewModelScope.launch {
            firestoreRepo.updateSettings(currentUserId, mapOf(key to value))
                .onFailure { notify(it.localizedMessage ?: "Failed to update setting") }
        }
    }

    fun updateSearchEngine(engine: SearchEngine) = updateSetting("defaultSearchEngine", engine.name)
    fun updateThemeMode(mode: ThemeMode) = updateSetting("themeMode", mode.name)
    fun updateTextZoom(zoom: Int) = updateSetting("textZoomPercent", zoom.coerceIn(50, 200).toLong())
    fun updateAdBlockerEnabled(enabled: Boolean) {
        webViewManager.adBlockerEnabled = enabled
        updateSetting("adBlockerEnabled", enabled)
        notify(if (enabled) "Web Ad Blocker enabled" else "Web Ad Blocker paused")
    }

    fun updateNextaAdsEnabled(enabled: Boolean) {
        updateSetting("nextaAdsEnabled", enabled)
        notify(if (enabled) "NEXTA Ads enabled" else "NEXTA Ads disabled")
    }

    fun updateAdIntervalMinutes(minutes: Long) {
        updateSetting("adIntervalMinutes", minutes)
        notify(
            when (minutes) {
                5L -> "Ad interval set to 5 minutes"
                10L -> "Ad interval set to 10 minutes"
                else -> "Timed ads off (Banners only)"
            }
        )
    }

    /**
     * Triggers an official AdMob interstitial only when the timed interval (5 or 10 min) has elapsed,
     * the user is on a NEXTA-owned page, and no video playback or active download is running.
     */
    fun maybeTriggerBrowserOwnedTimedAd(
        activity: Activity?,
        destinationOverlay: BrowserOverlay = _activeOverlay.value
    ) {
        val currentSettings = settingsState.value
        val hasActiveDownload = downloadsState.value.any { it.statusEnum == DownloadStatus.DOWNLOADING }
        val isVideoPlaybackActive = _customVideoView.value != null
        val isBrowserOwnedSurface = destinationOverlay == BrowserOverlay.TabSwitcher ||
            destinationOverlay == BrowserOverlay.Downloads ||
            destinationOverlay == BrowserOverlay.Bookmarks ||
            destinationOverlay == BrowserOverlay.History ||
            activeTab().isHomePage

        adManager.maybeShowTimedAd(
            activity = activity,
            context = context,
            nextaAdsEnabled = currentSettings.nextaAdsEnabled,
            adIntervalMinutes = currentSettings.adIntervalMinutes,
            isOnBrowserOwnedPage = isBrowserOwnedSurface,
            isVideoPlaybackActive = isVideoPlaybackActive,
            hasActiveDownload = hasActiveDownload
        )
    }

    fun exitFullscreenVideo() {
        customViewCallback?.onCustomViewHidden()
        customViewCallback = null
        _customVideoView.value = null
    }

    fun startDirectDownload(url: String) {
        val clean = WebViewManager.resolveInputToUrl(url, settingsState.value.engineEnum)
        downloadRepo.startDownload(
            url = clean,
            notificationsEnabled = settingsState.value.notificationsEnabled
        )
        notify("Download started")
    }

    fun retryDownload(record: DownloadRecord) {
        downloadRepo.retryDownload(
            record = record,
            notificationsEnabled = settingsState.value.notificationsEnabled
        )
        notify("Retrying download...")
    }

    fun cancelDownload(id: Long) = downloadRepo.cancelDownload(id)

    fun deleteDownload(record: DownloadRecord) {
        viewModelScope.launch { downloadRepo.deleteDownload(record) }
    }

    fun openDownload(activityContext: Context, record: DownloadRecord) {
        downloadRepo.openDownload(activityContext, record).onFailure {
            notify(it.localizedMessage ?: "No app available to open ${record.fileName}")
        }
    }

    // Find in Page
    fun openFindInPage() {
        val tab = activeTab()
        if (tab.isHomePage) {
            notify("Open a webpage to search within it")
            return
        }
        _findState.value = FindInPageState(isVisible = true)
    }

    fun updateFindQuery(query: String) {
        _findState.update { it.copy(query = query) }
        webViewManager.findInPage(activeTab().id, query)
    }

    fun findNextMatch(forward: Boolean) {
        webViewManager.findNext(activeTab().id, forward)
    }

    fun closeFindInPage() {
        webViewManager.clearFindMatches(activeTab().id)
        _findState.value = FindInPageState(isVisible = false)
    }

    // Reading Mode
    fun openReadingMode() {
        val tab = activeTab()
        if (tab.isHomePage) {
            notify("Open an article or webpage to use Reading Mode")
            return
        }
        _activeOverlay.value = BrowserOverlay.ReadingMode
        _readingModeState.update {
            it.copy(isLoading = true, article = null, summaryText = "", summaryError = null)
        }
        webViewManager.extractReadableArticle(tab.id) { article ->
            _readingModeState.update {
                it.copy(
                    isLoading = false,
                    article = article ?: ReadableArticle(
                        title = tab.title,
                        byline = "",
                        siteName = tab.url,
                        paragraphs = listOf("No readable article blocks detected on this page.")
                    )
                )
            }
        }
    }

    fun setReadingFontSize(sizeSp: Int) {
        _readingModeState.update { it.copy(fontSizeSp = sizeSp.coerceIn(13, 26)) }
    }

    fun setReadingTheme(themeIndex: Int) {
        _readingModeState.update { it.copy(readerTheme = themeIndex.coerceIn(0, 2)) }
    }

    fun summarizeCurrentArticle() {
        val article = _readingModeState.value.article ?: return
        summaryJob?.cancel()
        summaryJob = viewModelScope.launch {
            _readingModeState.update { it.copy(isSummarizing = true, summaryText = "", summaryError = null) }
            try {
                aiRepo.streamReadingSummary(article.title, article.paragraphs.joinToString("\n\n"))
                    .collect { partial ->
                        _readingModeState.update { it.copy(summaryText = partial) }
                    }
                _readingModeState.update { it.copy(isSummarizing = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _readingModeState.update {
                    it.copy(isSummarizing = false, summaryError = e.localizedMessage ?: "Summary failed")
                }
            }
        }
    }

    // Translate (Firebase AI Logic)
    fun openTranslateOverlay() {
        val tab = activeTab()
        if (tab.isHomePage) {
            notify("Open a webpage to translate its content")
            return
        }
        val preferred = settingsState.value.preferredLanguage
        _translateState.value = TranslateUiState(
            targetLanguage = preferred,
            isTranslating = true,
            sourceTitle = tab.title
        )
        _activeOverlay.value = BrowserOverlay.Translate
        runTranslation(preferred)
    }

    fun runTranslation(language: String) {
        val tab = activeTab()
        translateJob?.cancel()
        _translateState.update {
            it.copy(targetLanguage = language, isTranslating = true, translatedText = "", errorMessage = null)
        }
        webViewManager.extractPageText(tab.id) { text ->
            if (text.isBlank()) {
                _translateState.update {
                    it.copy(isTranslating = false, errorMessage = "No visible text found on this webpage.")
                }
                return@extractPageText
            }
            translateJob = viewModelScope.launch {
                try {
                    aiRepo.streamTranslatePage(tab.title, text, language).collect { partial ->
                        _translateState.update { it.copy(translatedText = partial) }
                    }
                    _translateState.update { it.copy(isTranslating = false) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _translateState.update {
                        it.copy(
                            isTranslating = false,
                            errorMessage = e.localizedMessage ?: "Translation failed."
                        )
                    }
                }
            }
        }
    }

    // AI Mode (Firebase AI Logic)
    fun openAiMode(initialPrompt: String = "") {
        _activeOverlay.value = BrowserOverlay.AiMode
        if (initialPrompt.isNotBlank()) {
            askAiMode(initialPrompt)
        }
    }

    fun askAiMode(prompt: String) {
        val clean = prompt.trim()
        if (clean.isBlank()) return
        val tab = activeTab()
        aiJob?.cancel()
        _aiModeState.value = AiModeState(prompt = clean, isStreaming = true)

        if (!tab.isHomePage) {
            webViewManager.extractPageText(tab.id) { excerpt ->
                launchAiStream(clean, tab.title, tab.url, excerpt)
            }
        } else {
            launchAiStream(clean, null, null, null)
        }
    }

    private fun launchAiStream(
        prompt: String,
        title: String?,
        url: String?,
        excerpt: String?
    ) {
        aiJob = viewModelScope.launch {
            try {
                aiRepo.streamAiMode(prompt, title, url, excerpt).collect { partial ->
                    _aiModeState.update { it.copy(responseText = partial) }
                }
                _aiModeState.update { it.copy(isStreaming = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _aiModeState.update {
                    it.copy(
                        isStreaming = false,
                        errorMessage = e.localizedMessage ?: "AI Mode request failed."
                    )
                }
            }
        }
    }

    fun setOverlay(overlay: BrowserOverlay) {
        if (overlay == BrowserOverlay.TabSwitcher) {
            captureCurrentThumbnail()
        }
        _activeOverlay.value = overlay
    }

    fun toggleDiscoverFeed() {
        _isDiscoverExpanded.update { !it }
    }

    fun resolveSslPrompt(proceed: Boolean) {
        val prompt = _sslPrompt.value ?: return
        if (proceed) prompt.handler.proceed() else prompt.handler.cancel()
        _sslPrompt.value = null
    }

    fun completeFileChooser(uris: Array<Uri>?) {
        pendingFileChooserCallback?.onReceiveValue(uris)
        pendingFileChooserCallback = null
    }

    fun completeGeolocationPrompt(granted: Boolean) {
        val origin = pendingGeolocationOrigin
        val cb = pendingGeolocationCallback
        if (origin != null && cb != null) {
            cb.invoke(origin, granted, false)
        }
        pendingGeolocationOrigin = null
        pendingGeolocationCallback = null
    }

    private fun captureCurrentThumbnail() {
        val current = activeTab()
        if (current.isHomePage) return
        val bmp = webViewManager.captureThumbnail(current.id) ?: return
        _tabs.update { list ->
            list.map { if (it.id == current.id) it.copy(thumbnail = bmp) else it }
        }
    }

    // --- WebViewCallbacks ---
    override fun onPageStarted(tabId: String, url: String) {
        _tabs.update { list ->
            list.map {
                if (it.id == tabId) {
                    it.copy(
                        url = url,
                        isLoading = true,
                        progress = 15,
                        errorMessage = null,
                        blockedAdsCount = 0
                    )
                } else it
            }
        }
    }

    override fun onPageFinished(
        tabId: String,
        url: String,
        title: String,
        canGoBack: Boolean,
        canGoForward: Boolean
    ) {
        val tab = _tabs.value.firstOrNull { it.id == tabId }
        _tabs.update { list ->
            list.map {
                if (it.id == tabId) {
                    it.copy(
                        url = url,
                        title = title,
                        isLoading = false,
                        progress = 100,
                        canGoBack = canGoBack,
                        canGoForward = canGoForward
                    )
                } else it
            }
        }
        if (tab != null && !tab.isIncognito && url != NEXTA_HOME_URL && !url.startsWith("about:")) {
            viewModelScope.launch {
                firestoreRepo.recordVisit(currentUserId, title, url)
            }
        }
    }

    override fun onProgressChanged(tabId: String, progress: Int) {
        _tabs.update { list ->
            list.map {
                if (it.id == tabId) it.copy(progress = progress, isLoading = progress in 1..99)
                else it
            }
        }
    }

    override fun onTitleReceived(tabId: String, title: String) {
        _tabs.update { list ->
            list.map { if (it.id == tabId) it.copy(title = title) else it }
        }
    }

    override fun onNavigationStateChanged(tabId: String, canGoBack: Boolean, canGoForward: Boolean) {
        _tabs.update { list ->
            list.map {
                if (it.id == tabId) it.copy(canGoBack = canGoBack, canGoForward = canGoForward)
                else it
            }
        }
    }

    override fun onPageError(tabId: String, url: String, description: String) {
        _tabs.update { list ->
            list.map {
                if (it.id == tabId) it.copy(isLoading = false, progress = 0, errorMessage = description)
                else it
            }
        }
    }

    override fun onSslError(prompt: SslPromptState) {
        _sslPrompt.value = prompt
    }

    override fun onDownloadRequested(
        url: String,
        userAgent: String,
        contentDisposition: String,
        mimeType: String
    ) {
        downloadRepo.startDownload(
            url = url,
            userAgent = userAgent,
            contentDisposition = contentDisposition,
            mimeType = mimeType,
            notificationsEnabled = settingsState.value.notificationsEnabled
        )
        notify("Downloading file...")
    }

    override fun onFindMatchesUpdated(tabId: String, activeMatchOrdinal: Int, numberOfMatches: Int) {
        if (tabId == _activeTabId.value) {
            _findState.update {
                it.copy(
                    activeMatch = if (numberOfMatches > 0) activeMatchOrdinal + 1 else 0,
                    totalMatches = numberOfMatches
                )
            }
        }
    }

    override fun onFileChooserRequested(callback: ValueCallback<Array<Uri>>, allowMultiple: Boolean) {
        pendingFileChooserCallback?.onReceiveValue(null)
        pendingFileChooserCallback = callback
        _fileChooserTrigger.tryEmit(allowMultiple)
    }

    override fun onGeolocationRequested(origin: String, callback: GeolocationPermissions.Callback) {
        pendingGeolocationOrigin = origin
        pendingGeolocationCallback = callback
        _geolocationTrigger.tryEmit(origin)
    }

    override fun onTrackerBlocked(tabId: String) {
        _tabs.update { list ->
            list.map {
                if (it.id == tabId) it.copy(blockedAdsCount = it.blockedAdsCount + 1) else it
            }
        }
    }

    override fun onCustomViewShown(view: View, callback: WebChromeClient.CustomViewCallback) {
        customViewCallback = callback
        _customVideoView.value = view
    }

    override fun onCustomViewHidden() {
        customViewCallback = null
        _customVideoView.value = null
    }

    fun notify(message: String) {
        _toastMessages.tryEmit(message)
    }

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    private fun unwrapAndRethrowIfCancelled(error: Throwable) {
        if (unwrapFirestoreError(error) == null && error is CancellationException) throw error
    }

    override fun onCleared() {
        super.onCleared()
        webViewManager.destroyAll()
    }

    private fun newId(prefix: String): String = "${prefix}_${UUID.randomUUID().toString().take(8)}"

    private companion object {
        const val TAG = "BrowserVM"
    }
}
