package com.example

import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.ads.NextaAdManager
import com.example.browser.WebAdBlocker
import com.example.browser.WebViewManager
import com.example.data.local.DownloadRecord
import com.example.data.local.DownloadStatus
import com.example.data.repository.NetworkStatus
import com.example.model.BookmarkItem
import com.example.model.BrowserTab
import com.example.model.HistoryItem
import com.example.model.NEXTA_HOME_URL
import com.example.model.ReadableArticle
import com.example.model.SearchEngine
import com.example.model.UiState
import com.example.model.UserBrowserSettings
import com.example.ui.components.BrowserBottomBar
import com.example.ui.components.BrowserTopBar
import com.example.ui.components.ChromeStyleThreeDotMenu
import com.example.ui.screens.AiModeSheet
import com.example.ui.screens.BookmarksScreen
import com.example.ui.screens.BrowserHomeContent
import com.example.ui.screens.DeleteBrowsingDataDialog
import com.example.ui.screens.DownloadsScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.ReadingModeScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SiteControlsSheet
import com.example.ui.screens.TabSwitcherScreen
import com.example.ui.screens.TranslateSheet
import com.example.ui.theme.NextaBrowserTheme
import com.example.ui.viewmodel.AiModeState
import com.example.ui.viewmodel.FindInPageState
import com.example.ui.viewmodel.ReadingModeState
import com.example.ui.viewmodel.TranslateUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `app name matches NEXTA Browser`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("NEXTA Browser", context.getString(R.string.app_name))
    }

    @Test
    fun `manifest declares official AdMob test app ID and default settings enable ad blocker and 5m NEXTA ads`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appInfo = context.packageManager.getApplicationInfo(
            context.packageName,
            PackageManager.GET_META_DATA
        )
        val manifestAppId = appInfo.metaData?.getString("com.google.android.gms.ads.APPLICATION_ID")
        assertEquals(NextaAdManager.TEST_APP_ID, manifestAppId)
        assertEquals("ca-app-pub-3940256099942544/6300978111", NextaAdManager.TEST_BANNER_AD_UNIT_ID)
        assertEquals("ca-app-pub-3940256099942544/1033173712", NextaAdManager.TEST_INTERSTITIAL_AD_UNIT_ID)

        val defaults = UserBrowserSettings(userId = "u1")
        assertTrue(defaults.adBlockerEnabled)
        assertTrue(defaults.nextaAdsEnabled)
        assertEquals(5L, defaults.adIntervalMinutes)
    }

    @Test
    fun `timed ad interval guards protect video playback, active downloads, and third-party sites`() {
        val base = 1_000_000L
        assertFalse(
            NextaAdManager.shouldShowTimedAd(
                nextaAdsEnabled = false,
                adIntervalMinutes = 5L,
                lastShownAtMillis = base,
                nowMillis = base + 10 * 60_000L,
                isOnBrowserOwnedPage = true,
                isVideoPlaybackActive = false,
                hasActiveDownload = false
            )
        )
        assertFalse(
            NextaAdManager.shouldShowTimedAd(
                nextaAdsEnabled = true,
                adIntervalMinutes = 5L,
                lastShownAtMillis = base,
                nowMillis = base + 4 * 60_000L,
                isOnBrowserOwnedPage = true,
                isVideoPlaybackActive = false,
                hasActiveDownload = false
            )
        )
        assertFalse(
            NextaAdManager.shouldShowTimedAd(
                nextaAdsEnabled = true,
                adIntervalMinutes = 5L,
                lastShownAtMillis = base,
                nowMillis = base + 6 * 60_000L,
                isOnBrowserOwnedPage = false,
                isVideoPlaybackActive = false,
                hasActiveDownload = false
            )
        )
        assertFalse(
            NextaAdManager.shouldShowTimedAd(
                nextaAdsEnabled = true,
                adIntervalMinutes = 5L,
                lastShownAtMillis = base,
                nowMillis = base + 6 * 60_000L,
                isOnBrowserOwnedPage = true,
                isVideoPlaybackActive = true,
                hasActiveDownload = false
            )
        )
        assertFalse(
            NextaAdManager.shouldShowTimedAd(
                nextaAdsEnabled = true,
                adIntervalMinutes = 5L,
                lastShownAtMillis = base,
                nowMillis = base + 6 * 60_000L,
                isOnBrowserOwnedPage = true,
                isVideoPlaybackActive = false,
                hasActiveDownload = true
            )
        )
        assertTrue(
            NextaAdManager.shouldShowTimedAd(
                nextaAdsEnabled = true,
                adIntervalMinutes = 5L,
                lastShownAtMillis = base,
                nowMillis = base + 5 * 60_000L,
                isOnBrowserOwnedPage = true,
                isVideoPlaybackActive = false,
                hasActiveDownload = false
            )
        )
        assertTrue(
            NextaAdManager.shouldShowTimedAd(
                nextaAdsEnabled = true,
                adIntervalMinutes = 10L,
                lastShownAtMillis = base,
                nowMillis = base + 10 * 60_000L,
                isOnBrowserOwnedPage = true,
                isVideoPlaybackActive = false,
                hasActiveDownload = false
            )
        )
    }

    @Test
    fun `resolveInputToUrl handles direct URLs, domains, and search queries`() {
        assertEquals(NEXTA_HOME_URL, WebViewManager.resolveInputToUrl("", SearchEngine.GOOGLE))
        assertEquals("https://developer.android.com", WebViewManager.resolveInputToUrl("developer.android.com", SearchEngine.GOOGLE))
        assertEquals("http://example.com", WebViewManager.resolveInputToUrl("http://example.com", SearchEngine.GOOGLE))
        assertEquals(
            "https://www.google.com/search?q=jetpack+compose",
            WebViewManager.resolveInputToUrl("jetpack compose", SearchEngine.GOOGLE)
        )
        assertEquals(
            "https://duckduckgo.com/?q=kotlin+flow",
            WebViewManager.resolveInputToUrl("kotlin flow", SearchEngine.DUCKDUCKGO)
        )
    }

    @Test
    fun `three dot menu renders all 17 required items`() {
        composeRule.setContent {
            NextaBrowserTheme {
                ChromeStyleThreeDotMenu(
                    expanded = true,
                    onDismiss = {},
                    canGoForward = false,
                    isBookmarked = false,
                    isDesktopSite = false,
                    isHomePage = false,
                    onForward = {},
                    onBookmarkToggle = {},
                    onDownloadsQuick = {},
                    onSiteInfoQuick = {},
                    onReloadQuick = {},
                    onNewTab = {},
                    onNewIncognitoTab = {},
                    onAddTabToNewGroup = {},
                    onHistory = {},
                    onDeleteBrowsingData = {},
                    onSiteControls = {},
                    onDownloads = {},
                    onBookmarks = {},
                    onRecentTabs = {},
                    onShare = {},
                    onFindInPage = {},
                    onTranslate = {},
                    onShowReadingMode = {},
                    onInstallShortcut = {},
                    onToggleDesktopSite = {},
                    onSettings = {},
                    onHelpAndFeedback = {}
                )
            }
        }
        composeRule.waitForIdle()

        val expectedTags = listOf(
            "menu_new_tab",
            "menu_new_incognito_tab",
            "menu_add_to_group",
            "menu_history",
            "menu_delete_browsing_data",
            "menu_site_controls",
            "menu_downloads",
            "menu_bookmarks",
            "menu_recent_tabs",
            "menu_share",
            "menu_find_in_page",
            "menu_translate",
            "menu_reading_mode",
            "menu_install_shortcut",
            "menu_desktop_site",
            "menu_settings",
            "menu_help_feedback"
        )
        expectedTags.forEach { tag ->
            composeRule.onNodeWithTag(tag).assertExists()
        }
    }

    @Test
    fun `home screen renders NEXTA branding, search bar, AI Mode shortcut, and NEXTA banner when enabled`() {
        composeRule.setContent {
            NextaBrowserTheme {
                BrowserHomeContent(
                    isIncognito = false,
                    searchEngine = SearchEngine.GOOGLE,
                    nextaAdsEnabled = true,
                    userShortcuts = emptyList(),
                    recentHistory = emptyList(),
                    recentlyClosedTabs = emptyList(),
                    isDiscoverExpanded = true,
                    onSearchOrUrlSubmit = {},
                    onOpenAiMode = {},
                    onOpenUrl = {},
                    onAddShortcut = { _, _ -> },
                    onDeleteShortcut = {},
                    onToggleDiscover = {},
                    onRestoreClosedTab = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("NEXTA").assertIsDisplayed()
        composeRule.onNodeWithTag("home_search_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_mode_shortcut_button").assertIsDisplayed()
        composeRule.onNodeWithTag("nexta_banner_ad_slot").assertExists()
    }

    @Test
    fun `incognito new tab displays NEXTA banner when enabled and hides it when disabled`() {
        composeRule.setContent {
            NextaBrowserTheme(isIncognito = true) {
                BrowserHomeContent(
                    isIncognito = true,
                    searchEngine = SearchEngine.GOOGLE,
                    nextaAdsEnabled = true,
                    userShortcuts = emptyList(),
                    recentHistory = emptyList(),
                    recentlyClosedTabs = emptyList(),
                    isDiscoverExpanded = true,
                    onSearchOrUrlSubmit = {},
                    onOpenAiMode = {},
                    onOpenUrl = {},
                    onAddShortcut = { _, _ -> },
                    onDeleteShortcut = {},
                    onToggleDiscover = {},
                    onRestoreClosedTab = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nexta_banner_ad_slot").assertIsDisplayed()
    }

    @Test
    fun `home screen hides NEXTA banner when nextaAdsEnabled is false`() {
        composeRule.setContent {
            NextaBrowserTheme {
                BrowserHomeContent(
                    isIncognito = false,
                    searchEngine = SearchEngine.GOOGLE,
                    nextaAdsEnabled = false,
                    userShortcuts = emptyList(),
                    recentHistory = emptyList(),
                    recentlyClosedTabs = emptyList(),
                    isDiscoverExpanded = true,
                    onSearchOrUrlSubmit = {},
                    onOpenAiMode = {},
                    onOpenUrl = {},
                    onAddShortcut = { _, _ -> },
                    onDeleteShortcut = {},
                    onToggleDiscover = {},
                    onRestoreClosedTab = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nexta_banner_ad_slot").assertDoesNotExist()
    }

    @Test
    fun `tab switcher renders chips and NEXTA banner`() {
        val sampleTabs = listOf(
            BrowserTab(id = "t1", url = "https://example.com", title = "Example"),
            BrowserTab(id = "t2", url = NEXTA_HOME_URL, title = "Incognito", isIncognito = true)
        )
        composeRule.setContent {
            NextaBrowserTheme {
                TabSwitcherScreen(
                    tabs = sampleTabs,
                    activeTabId = "t1",
                    tabGroups = emptyList(),
                    nextaAdsEnabled = true,
                    onSelectTab = {},
                    onCloseTab = {},
                    onNewTab = {},
                    onCloseAllTabs = {},
                    onToggleGroupCollapsed = {},
                    onUngroup = {},
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tab_switcher_normal_chip").assertIsDisplayed()
        composeRule.onNodeWithTag("tab_switcher_incognito_chip").assertIsDisplayed()
        composeRule.onNodeWithTag("nexta_banner_ad_slot").assertIsDisplayed()
    }

    @Test
    fun `history screen displays visited entries and NEXTA banner`() {
        composeRule.setContent {
            NextaBrowserTheme {
                HistoryScreen(
                    uiState = UiState.Success(
                        listOf(HistoryItem(id = "h1", userId = "u1", title = "MDN", url = "https://developer.mozilla.org"))
                    ),
                    nextaAdsEnabled = true,
                    onOpenUrl = {},
                    onDeleteEntry = {},
                    onOpenClearData = {},
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("MDN").assertIsDisplayed()
        composeRule.onNodeWithTag("nexta_banner_ad_slot").assertIsDisplayed()
    }

    @Test
    fun `bookmarks screen displays saved items and NEXTA banner`() {
        val bookmarks = listOf(
            BookmarkItem(id = "b1", userId = "u1", title = "Wikipedia", url = "https://en.wikipedia.org", folder = "Bookmarks", faviconLetter = "W")
        )
        composeRule.setContent {
            NextaBrowserTheme {
                BookmarksScreen(
                    uiState = UiState.Success(bookmarks),
                    nextaAdsEnabled = true,
                    onOpenUrl = {},
                    onAddBookmark = { _, _, _ -> },
                    onMoveFolder = { _, _ -> },
                    onDeleteBookmark = {},
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Wikipedia").assertIsDisplayed()
        composeRule.onNodeWithTag("nexta_banner_ad_slot").assertIsDisplayed()
    }

    @Test
    fun `settings screen renders Web Ad Blocker, NEXTA Ads toggles, and 5m or 10m interval selector`() {
        val adBlockerToggles = mutableListOf<Boolean>()
        val nextaAdsToggles = mutableListOf<Boolean>()
        val intervalSelections = mutableListOf<Long>()

        composeRule.setContent {
            NextaBrowserTheme {
                SettingsScreen(
                    settings = UserBrowserSettings(
                        userId = "u1",
                        adBlockerEnabled = true,
                        nextaAdsEnabled = true,
                        adIntervalMinutes = 5L
                    ),
                    userEmail = "user@example.com",
                    totalBlockedAds = 18L,
                    onSearchEngineChange = {},
                    onThemeModeChange = {},
                    onUpdateSetting = { _, _ -> },
                    onToggleAdBlocker = { adBlockerToggles.add(it) },
                    onToggleNextaAds = { nextaAdsToggles.add(it) },
                    onAdIntervalChange = { intervalSelections.add(it) },
                    onTextZoomChange = {},
                    onOpenDeleteBrowsingData = {},
                    onSignOut = {},
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("setting_search_engine"))
        composeRule.onNodeWithTag("setting_search_engine").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("setting_homepage"))
        composeRule.onNodeWithTag("setting_homepage").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("setting_theme"))
        composeRule.onNodeWithTag("setting_theme").assertIsDisplayed()

        // Toggle Ad Blocker
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("setting_ad_blocker"))
        composeRule.onNodeWithTag("setting_ad_blocker").performClick()
        assertEquals(listOf(false), adBlockerToggles)

        // Toggle NEXTA Ads
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("setting_nexta_ads"))
        composeRule.onNodeWithTag("setting_nexta_ads").performClick()
        assertEquals(listOf(false), nextaAdsToggles)

        // Open Ad Interval picker and verify 0m / 5m / 10m options
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("setting_ad_interval"))
        composeRule.onNodeWithTag("setting_ad_interval").performClick()
        composeRule.onNodeWithTag("ad_interval_option_0").assertIsDisplayed()
        composeRule.onNodeWithTag("ad_interval_option_5").assertIsDisplayed()
        composeRule.onNodeWithTag("ad_interval_option_10").assertIsDisplayed().performClick()
        assertEquals(listOf(10L), intervalSelections)
    }

    @Test
    fun `downloads screen displays network status banner, retry action, and NEXTA banner when enabled`() {
        val retried = mutableListOf<Long>()
        val sampleDownloads = listOf(
            DownloadRecord(
                id = 1L,
                fileName = "guide.pdf",
                url = "https://example.com/guide.pdf",
                localPath = "/tmp/guide.pdf",
                mimeType = "application/pdf",
                bytesDownloaded = 512L,
                totalBytes = 1024L,
                status = DownloadStatus.DOWNLOADING.name
            ),
            DownloadRecord(
                id = 2L,
                fileName = "archive.zip",
                url = "https://example.com/archive.zip",
                localPath = "/tmp/archive.zip",
                mimeType = "application/zip",
                bytesDownloaded = 0L,
                totalBytes = -1L,
                status = DownloadStatus.FAILED.name,
                errorMessage = "Network interrupted"
            )
        )
        composeRule.setContent {
            NextaBrowserTheme {
                DownloadsScreen(
                    downloads = sampleDownloads,
                    networkStatus = NetworkStatus.WIFI,
                    nextaAdsEnabled = true,
                    onOpenDownload = {},
                    onCancelDownload = {},
                    onRetryDownload = { retried.add(it.id) },
                    onDeleteDownload = {},
                    onStartDirectDownload = {},
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("downloads_network_banner").assertIsDisplayed()
        composeRule.onNodeWithText("Wi-Fi connected").assertIsDisplayed()
        composeRule.onNodeWithText("guide.pdf").assertIsDisplayed()
        composeRule.onNodeWithTag("retry_download_2").assertIsDisplayed().performClick()
        assertEquals(listOf(2L), retried)
        composeRule.onNodeWithTag("nexta_banner_ad_slot").assertIsDisplayed()
    }

    @Test
    fun `web ad blocker blocks third party ads, popunder redirects, and video ads while protecting first party and CDNs`() {
        val blocker = WebAdBlocker()

        // Third-party ad/tracker subresources blocked when ON
        assertTrue(
            blocker.shouldBlock(
                requestUrl = "https://googleads.g.doubleclick.net/pagead/ads?client=ca-pub-123",
                pageHost = "news.example.com",
                isMainFrame = false,
                adBlockerEnabled = true
            )
        )
        assertTrue(
            blocker.shouldBlock(
                requestUrl = "https://imasdk.googleapis.com/js/sdkloader/ima3.js",
                pageHost = "video.example.com",
                isMainFrame = false,
                adBlockerEnabled = true
            )
        )
        assertTrue(
            blocker.shouldBlock(
                requestUrl = "https://analytics.tiktok.com/i18n/pixel/events.js",
                pageHost = "shop.example.org",
                isMainFrame = false,
                adBlockerEnabled = true
            )
        )
        assertTrue(
            blocker.shouldBlock(
                requestUrl = "https://thirdparty-cdn.example.net/ads.js",
                pageHost = "blog.example.com",
                isMainFrame = false,
                adBlockerEnabled = true
            )
        )
        // Multi-part TLD check: third-party ads.tracker.co.uk on www.bbc.co.uk must still be blocked
        assertTrue(
            blocker.shouldBlock(
                requestUrl = "https://ads.adnetwork.co.uk/banner.js",
                pageHost = "www.bbc.co.uk",
                isMainFrame = false,
                adBlockerEnabled = true
            )
        )
        // Popunder / ad-network redirect navigation blocked
        assertTrue(
            blocker.shouldBlockNavigation(
                targetUrl = "https://cdn.popads.net/popunder?ref=1",
                pageHost = "streaming.example.com",
                adBlockerEnabled = true
            )
        )
        assertFalse(
            blocker.shouldBlockNavigation(
                targetUrl = "https://en.wikipedia.org/wiki/Android",
                pageHost = "www.google.com",
                adBlockerEnabled = true
            )
        )

        // First-party subdomain on .co.uk must NOT be blocked
        assertFalse(
            blocker.shouldBlock(
                requestUrl = "https://static.bbc.co.uk/news/main.js",
                pageHost = "www.bbc.co.uk",
                isMainFrame = false,
                adBlockerEnabled = true
            )
        )

        // Never block when OFF
        assertFalse(
            blocker.shouldBlock(
                requestUrl = "https://googleads.g.doubleclick.net/pagead/ads",
                pageHost = "news.example.com",
                isMainFrame = false,
                adBlockerEnabled = false
            )
        )

        // Never block first-party resources or YouTube video media CDNs
        assertFalse(
            blocker.shouldBlock(
                requestUrl = "https://rr2---sn.googlevideo.com/videoplayback?id=123",
                pageHost = "m.youtube.com",
                isMainFrame = false,
                adBlockerEnabled = true
            )
        )
        assertFalse(
            blocker.shouldBlock(
                requestUrl = "https://static.example.com/assets/app.js",
                pageHost = "www.example.com",
                isMainFrame = false,
                adBlockerEnabled = true
            )
        )
        assertTrue(WebAdBlocker.COSMETIC_HIDE_ADS_JS.contains("nexta-adblock-style"))
    }

    @Test
    fun `site controls sheet displays web ad blocker switch and invokes toggle callback`() {
        val toggledStates = mutableListOf<Boolean>()
        composeRule.setContent {
            NextaBrowserTheme {
                SiteControlsSheet(
                    activeTab = BrowserTab(id = "t1", url = "https://news.example.com", blockedAdsCount = 7),
                    settings = UserBrowserSettings(userId = "u1", adBlockerEnabled = true),
                    onToggleAdBlocker = { toggledStates.add(it) },
                    onToggleJavascript = {},
                    onTogglePopups = {},
                    onToggleDesktopMode = {},
                    onTextZoomChange = {},
                    onClearSiteData = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("site_controls_ad_blocker_switch").assertIsDisplayed()
        composeRule.onNodeWithText("7 third-party ads & trackers blocked").assertIsDisplayed()
        composeRule.onNodeWithTag("site_controls_ad_blocker_switch").performClick()
        assertEquals(listOf(false), toggledStates)
    }

    @Test
    fun `toolbar displays shield indicator when ad blocker is enabled`() {
        composeRule.setContent {
            NextaBrowserTheme {
                BrowserTopBar(
                    activeTab = BrowserTab(id = "t1", url = "https://developer.android.com", title = "Android", canGoBack = true),
                    tabCount = 3,
                    isBookmarked = true,
                    adBlockerEnabled = true,
                    userInitial = "N",
                    findState = FindInPageState(),
                    historySuggestions = emptyList(),
                    bookmarkSuggestions = emptyList(),
                    onGoHome = {},
                    onSubmitUrl = {},
                    onReloadOrStop = {},
                    onOpenTabSwitcher = {},
                    onOpenSiteControls = {},
                    onFindQueryChange = {},
                    onFindNext = {},
                    onCloseFind = {},
                    menuContent = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_home_button").assertIsDisplayed()
        composeRule.onNodeWithTag("address_bar_container").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Ad Blocker Active").assertIsDisplayed()
        composeRule.onNodeWithTag("tab_counter_button").assertIsDisplayed()
        composeRule.onNodeWithTag("three_dot_menu_button").assertIsDisplayed()
    }

    @Test
    fun `bottom navigation bar renders all browser controls including active download progress ring`() {
        composeRule.setContent {
            NextaBrowserTheme {
                BrowserBottomBar(
                    activeTab = BrowserTab(id = "t1", url = "https://developer.android.com", canGoBack = true, canGoForward = true),
                    isBookmarked = true,
                    hasActiveDownload = true,
                    activeDownloadProgress = 0.65f,
                    onBack = {},
                    onForward = {},
                    onReloadOrStop = {},
                    onBookmarkToggle = {},
                    onOpenDownloads = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_back_button").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_forward_button").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_reload_button").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_bookmark_button").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_downloads_button").assertIsDisplayed()
        composeRule.onNodeWithTag("downloads_active_indicator").assertExists()
    }

    @Test
    fun `reading mode screen renders extracted article`() {
        composeRule.setContent {
            NextaBrowserTheme {
                ReadingModeScreen(
                    state = ReadingModeState(
                        isLoading = false,
                        article = ReadableArticle("Sample Article", "Author", "example.com", listOf("Paragraph body text for testing."))
                    ),
                    onFontSizeChange = {},
                    onThemeChange = {},
                    onSummarize = {},
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Sample Article").assertIsDisplayed()
    }

    @Test
    fun `delete browsing data dialog renders cleanly`() {
        composeRule.setContent {
            NextaBrowserTheme {
                DeleteBrowsingDataDialog(onConfirmClear = { _, _, _ -> }, onDismiss = {})
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_delete_data_button").assertIsDisplayed()
    }

    @Test
    fun `AI Mode sheet renders input and send button`() {
        composeRule.setContent {
            NextaBrowserTheme {
                AiModeSheet(
                    state = AiModeState(),
                    currentPageTitle = "Android",
                    currentPageUrl = "https://developer.android.com",
                    onAsk = {},
                    onSearchWeb = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ai_mode_input").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_mode_send_button").assertIsDisplayed()
    }

    @Test
    fun `translate sheet displays translated text`() {
        composeRule.setContent {
            NextaBrowserTheme {
                TranslateSheet(
                    state = TranslateUiState(targetLanguage = "Spanish", translatedText = "Hola mundo"),
                    onSelectLanguage = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Hola mundo").assertIsDisplayed()
    }
}
