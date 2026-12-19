package com.example.model

import android.graphics.Bitmap
import androidx.annotation.Keep
import com.example.R
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class SearchEngine(
    val displayName: String,
    val baseUrl: String,
    val badgeLetter: String
) {
    GOOGLE("Google", "https://www.google.com/search?q=", "G"),
    DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/?q=", "D"),
    BING("Bing", "https://www.bing.com/search?q=", "B"),
    BRAVE("Brave Search", "https://search.brave.com/search?q=", "Br"),
    ECOSIA("Ecosia", "https://www.ecosia.org/search?q=", "E");

    fun buildSearchUrl(query: String): String {
        val encoded = URLEncoder.encode(query.trim(), StandardCharsets.UTF_8.name())
        return "$baseUrl$encoded"
    }

    companion object {
        fun fromString(raw: String?): SearchEngine =
            entries.firstOrNull { it.name == raw } ?: GOOGLE
    }
}

enum class ThemeMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System default");

    companion object {
        fun fromString(raw: String?): ThemeMode =
            entries.firstOrNull { it.name == raw } ?: DARK
    }
}

enum class AdIntervalOption(val minutes: Long, val label: String) {
    OFF(0L, "Off (Banners only)"),
    FIVE_MINUTES(5L, "Every 5 minutes"),
    TEN_MINUTES(10L, "Every 10 minutes");

    companion object {
        fun fromMinutes(minutes: Long): AdIntervalOption =
            entries.firstOrNull { it.minutes == minutes } ?: FIVE_MINUTES
    }
}

@Keep
@IgnoreExtraProperties
data class UserBrowserSettings(
    val userId: String = "",
    val displayName: String? = null,
    val defaultSearchEngine: String = SearchEngine.GOOGLE.name,
    val homepageUrl: String = NEXTA_HOME_URL,
    val themeMode: String = ThemeMode.DARK.name,
    val textZoomPercent: Long = 100L,
    val javascriptEnabled: Boolean = true,
    val blockPopups: Boolean = true,
    val safeBrowsingEnabled: Boolean = true,
    val doNotTrack: Boolean = false,
    val downloadAskLocation: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val preferredLanguage: String = "English",
    val adBlockerEnabled: Boolean = true,
    val nextaAdsEnabled: Boolean = true,
    val adIntervalMinutes: Long = 5L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val engineEnum: SearchEngine get() = SearchEngine.fromString(defaultSearchEngine)
    val themeEnum: ThemeMode get() = ThemeMode.fromString(themeMode)
    val adIntervalEnum: AdIntervalOption get() = AdIntervalOption.fromMinutes(adIntervalMinutes)
}

@Keep
@IgnoreExtraProperties
data class BookmarkItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val url: String = "",
    val folder: String = "Bookmarks",
    val faviconLetter: String = "B",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class HistoryItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val url: String = "",
    val visitCount: Long = 1L,
    @ServerTimestamp val visitedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class HomeShortcut(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val url: String = "",
    val sortOrder: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class BrowserTab(
    val id: String,
    val url: String = NEXTA_HOME_URL,
    val title: String = "New Tab",
    val isIncognito: Boolean = false,
    val groupId: String? = null,
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isDesktopMode: Boolean = false,
    val errorMessage: String? = null,
    val blockedAdsCount: Int = 0,
    val thumbnail: Bitmap? = null,
    val lastActiveAtMillis: Long = System.currentTimeMillis()
) {
    val isHomePage: Boolean get() = url == NEXTA_HOME_URL || url.isBlank()
    val isSecureHttps: Boolean get() = url.startsWith("https://", ignoreCase = true)
}

data class TabGroup(
    val id: String,
    val title: String,
    val colorHex: Long,
    val isCollapsed: Boolean = false
)

data class ClosedTabRecord(
    val url: String,
    val title: String,
    val isIncognito: Boolean,
    val closedAtMillis: Long = System.currentTimeMillis()
)

data class DiscoverArticle(
    val id: String,
    val title: String,
    val source: String,
    val category: String,
    val timeAgo: String,
    val url: String,
    val imageResId: Int? = null
)

data class DefaultShortcutSite(
    val title: String,
    val url: String,
    val badge: String,
    val tintHex: Long
)

data class ReadableArticle(
    val title: String,
    val byline: String,
    val siteName: String,
    val paragraphs: List<String>
)

sealed interface BrowserOverlay {
    data object None : BrowserOverlay
    data object TabSwitcher : BrowserOverlay
    data object Bookmarks : BrowserOverlay
    data object History : BrowserOverlay
    data object Downloads : BrowserOverlay
    data object Settings : BrowserOverlay
    data object RecentTabs : BrowserOverlay
    data object SiteControls : BrowserOverlay
    data object DeleteBrowsingData : BrowserOverlay
    data object AddToGroup : BrowserOverlay
    data object AiMode : BrowserOverlay
    data object ReadingMode : BrowserOverlay
    data object Translate : BrowserOverlay
    data object HelpAndFeedback : BrowserOverlay
}

const val NEXTA_HOME_URL = "nexta://home"

val DefaultHomeSites = listOf(
    DefaultShortcutSite("Wikipedia", "https://en.wikipedia.org", "W", 0xFF6366F1),
    DefaultShortcutSite("GitHub", "https://github.com", "GH", 0xFF24292F),
    DefaultShortcutSite("YouTube", "https://m.youtube.com", "YT", 0xFFDC2626),
    DefaultShortcutSite("Reddit", "https://www.reddit.com", "R", 0xFFEA580C),
    DefaultShortcutSite("MDN Docs", "https://developer.mozilla.org", "M", 0xFF0284C7),
    DefaultShortcutSite("Hacker News", "https://news.ycombinator.com", "Y", 0xFFD97706),
    DefaultShortcutSite("BBC News", "https://www.bbc.com/news", "BBC", 0xFFB91C1C),
    DefaultShortcutSite("StackOverflow", "https://stackoverflow.com", "SO", 0xFFCA8A04)
)

val DefaultDiscoverArticles = listOf(
    DiscoverArticle(
        id = "art_1",
        title = "Next-Generation Web Standards Bring Faster Offline Caching and WebGPU Graphics to Mobile",
        source = "MDN Web Docs",
        category = "Web Tech",
        timeAgo = "2h ago",
        url = "https://developer.mozilla.org/en-US/docs/Web/API/WebGPU_API",
        imageResId = R.drawable.img_feed_tech
    ),
    DiscoverArticle(
        id = "art_2",
        title = "Deep-Space Observatories Map High-Redshift Galaxies With Unprecedented Infrared Clarity",
        source = "NASA Science",
        category = "Science",
        timeAgo = "4h ago",
        url = "https://science.nasa.gov/",
        imageResId = R.drawable.img_feed_science
    ),
    DiscoverArticle(
        id = "art_3",
        title = "Open Source Mobile Security: How Modern Sandboxing Protects Everyday Web Browsing",
        source = "Wikipedia",
        category = "Security",
        timeAgo = "6h ago",
        url = "https://en.wikipedia.org/wiki/Browser_security",
        imageResId = null
    ),
    DiscoverArticle(
        id = "art_4",
        title = "Kotlin and Jetpack Compose Performance Patterns for Responsive Android Applications",
        source = "Android Developers",
        category = "Engineering",
        timeAgo = "9h ago",
        url = "https://developer.android.com/develop/ui/compose/performance",
        imageResId = null
    )
)
