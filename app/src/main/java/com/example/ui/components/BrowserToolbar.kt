package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.BookmarkItem
import com.example.model.BrowserTab
import com.example.model.HistoryItem
import com.example.model.NEXTA_HOME_URL
import com.example.ui.theme.NextaSuccessGreen
import com.example.ui.theme.NextaWarningAmber
import com.example.ui.viewmodel.FindInPageState

@Composable
fun BrowserTopBar(
    activeTab: BrowserTab,
    tabCount: Int,
    isBookmarked: Boolean,
    adBlockerEnabled: Boolean = true,
    userInitial: String,
    findState: FindInPageState,
    historySuggestions: List<HistoryItem>,
    bookmarkSuggestions: List<BookmarkItem>,
    onGoHome: () -> Unit,
    onSubmitUrl: (String) -> Unit,
    onReloadOrStop: () -> Unit,
    onOpenTabSwitcher: () -> Unit,
    onOpenSiteControls: () -> Unit,
    onFindQueryChange: (String) -> Unit,
    onFindNext: (Boolean) -> Unit,
    onCloseFind: () -> Unit,
    menuContent: @Composable (expanded: Boolean, onDismiss: () -> Unit) -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var isEditingOmnibox by remember { mutableStateOf(false) }
    var omniboxInput by remember(activeTab.id, activeTab.url) {
        mutableStateOf(if (activeTab.isHomePage) "" else activeTab.url)
    }
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(activeTab.url, isEditingOmnibox) {
        if (!isEditingOmnibox) {
            omniboxInput = if (activeTab.isHomePage) "" else activeTab.url
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.statusBarsPadding()) {
            if (findState.isVisible) {
                FindInPageBar(
                    findState = findState,
                    onQueryChange = onFindQueryChange,
                    onFindNext = onFindNext,
                    onClose = onCloseFind
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            isEditingOmnibox = false
                            focusManager.clearFocus()
                            onGoHome()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("nav_home_button")
                    ) {
                        Icon(
                            imageVector = if (activeTab.isHomePage) Icons.Filled.Home else Icons.Outlined.Home,
                            contentDescription = "Home",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    // Address & Search Bar (or Account/Incognito indicator on Home)
                    if (activeTab.isHomePage) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (activeTab.isIncognito) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(16.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.PrivacyTip,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Incognito",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = userInitial,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }
                    } else {
                        Surface(
                            color = if (isEditingOmnibox) {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .testTag("address_bar_container")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = onOpenSiteControls,
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = when {
                                            activeTab.isIncognito -> Icons.Filled.PrivacyTip
                                            activeTab.isSecureHttps -> Icons.Filled.Lock
                                            else -> Icons.Filled.Warning
                                        },
                                        contentDescription = "Site Controls",
                                        tint = when {
                                            activeTab.isIncognito -> MaterialTheme.colorScheme.primary
                                            activeTab.isSecureHttps -> NextaSuccessGreen
                                            else -> NextaWarningAmber
                                        },
                                        modifier = Modifier.size(16.dp)
                                    )
                                }

                                if (adBlockerEnabled) {
                                    Icon(
                                        imageVector = Icons.Filled.Shield,
                                        contentDescription = "Ad Blocker Active",
                                        tint = NextaSuccessGreen,
                                        modifier = Modifier
                                            .size(15.dp)
                                            .clickable(onClick = onOpenSiteControls)
                                    )
                                    Spacer(modifier = Modifier.width(2.dp))
                                }

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 4.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    BasicTextField(
                                        value = omniboxInput,
                                        onValueChange = { omniboxInput = it },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                                            color = MaterialTheme.colorScheme.onSurface
                                        ),
                                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Uri,
                                            imeAction = ImeAction.Go
                                        ),
                                        keyboardActions = KeyboardActions(
                                            onGo = {
                                                isEditingOmnibox = false
                                                focusManager.clearFocus()
                                                onSubmitUrl(omniboxInput)
                                            }
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .focusRequester(focusRequester)
                                            .onFocusChanged { state ->
                                                isEditingOmnibox = state.isFocused
                                            }
                                            .testTag("address_bar_input"),
                                        decorationBox = { innerTextField ->
                                            if (omniboxInput.isEmpty()) {
                                                Text(
                                                    text = stringResource(R.string.search_or_type_url),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            innerTextField()
                                        }
                                    )
                                }

                                if (isEditingOmnibox && omniboxInput.isNotEmpty()) {
                                    IconButton(
                                        onClick = { omniboxInput = "" },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = "Clear URL",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else {
                                    IconButton(
                                        onClick = onReloadOrStop,
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (activeTab.isLoading) Icons.Filled.Close else Icons.Filled.Refresh,
                                            contentDescription = if (activeTab.isLoading) "Stop loading" else "Reload",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Tab Counter Box
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clickable(onClick = onOpenTabSwitcher)
                            .testTag("tab_counter_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .border(
                                    width = 1.8.dp,
                                    color = if (activeTab.isIncognito) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface,
                                    shape = RoundedCornerShape(6.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (tabCount > 99) ":D" else tabCount.toString(),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (activeTab.isIncognito) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    // Three-Dot Overflow Menu Button
                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("three_dot_menu_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = "More options"
                            )
                        }
                        menuContent(menuExpanded) { menuExpanded = false }
                    }
                }
            }

            // Autocomplete Suggestions Dropdown while editing URL bar
            AnimatedVisibility(visible = isEditingOmnibox && omniboxInput.isNotBlank() && !activeTab.isHomePage) {
                OmniboxSuggestionsList(
                    query = omniboxInput,
                    history = historySuggestions,
                    bookmarks = bookmarkSuggestions,
                    onSelectSuggestion = { chosen ->
                        isEditingOmnibox = false
                        focusManager.clearFocus()
                        onSubmitUrl(chosen)
                    }
                )
            }

            if (activeTab.isLoading) {
                LinearProgressIndicator(
                    progress = { (activeTab.progress.coerceIn(5, 100)) / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }
        }
    }
}

@Composable
fun OmniboxSuggestionsList(
    query: String,
    history: List<HistoryItem>,
    bookmarks: List<BookmarkItem>,
    onSelectSuggestion: (String) -> Unit
) {
    val q = query.trim().lowercase()
    val matchingBookmarks = bookmarks.filter {
        it.title.lowercase().contains(q) || it.url.lowercase().contains(q)
    }.take(2)
    val matchingHistory = history.filter {
        (it.title.lowercase().contains(q) || it.url.lowercase().contains(q)) &&
            matchingBookmarks.none { bm -> bm.url == it.url }
    }.take(3)

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectSuggestion(query) }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = query,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            matchingBookmarks.forEach { bm ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectSuggestion(bm.url) }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(bm.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(bm.url, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            matchingHistory.forEach { item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectSuggestion(item.url) }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(item.url, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun FindInPageBar(
    findState: FindInPageState,
    onQueryChange: (String) -> Unit,
    onFindNext: (Boolean) -> Unit,
    onClose: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp)
            .padding(horizontal = 8.dp)
            .testTag("find_in_page_bar"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier
                .weight(1f)
                .height(40.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicTextField(
                    value = findState.query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("find_in_page_input"),
                    decorationBox = { inner ->
                        if (findState.query.isEmpty()) {
                            Text(
                                text = "Find in page...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        inner()
                    }
                )
                if (findState.query.isNotEmpty()) {
                    Text(
                        text = "${findState.activeMatch}/${findState.totalMatches}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        IconButton(
            onClick = { onFindNext(false) },
            modifier = Modifier.size(48.dp)
        ) {
            Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Previous match")
        }
        IconButton(
            onClick = { onFindNext(true) },
            modifier = Modifier.size(48.dp)
        ) {
            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Next match")
        }
        IconButton(
            onClick = onClose,
            modifier = Modifier.size(48.dp)
        ) {
            Icon(Icons.Filled.Close, contentDescription = "Close find in page")
        }
    }
}

@Composable
fun BrowserBottomBar(
    activeTab: BrowserTab,
    isBookmarked: Boolean,
    hasActiveDownload: Boolean,
    activeDownloadProgress: Float? = null,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onReloadOrStop: () -> Unit,
    onBookmarkToggle: () -> Unit,
    onOpenDownloads: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    enabled = activeTab.canGoBack && !activeTab.isHomePage,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("nav_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back"
                    )
                }

                IconButton(
                    onClick = onForward,
                    enabled = activeTab.canGoForward && !activeTab.isHomePage,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("nav_forward_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "Forward"
                    )
                }

                IconButton(
                    onClick = onReloadOrStop,
                    enabled = !activeTab.isHomePage,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("nav_reload_button")
                ) {
                    Icon(
                        imageVector = if (activeTab.isLoading) Icons.Filled.Close else Icons.Filled.Refresh,
                        contentDescription = if (activeTab.isLoading) "Stop" else "Reload"
                    )
                }

                IconButton(
                    onClick = onBookmarkToggle,
                    enabled = !activeTab.isHomePage,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("nav_bookmark_button")
                ) {
                    Icon(
                        imageVector = if (isBookmarked) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = if (isBookmarked) "Remove bookmark" else "Add bookmark",
                        tint = if (isBookmarked) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface
                    )
                }

                Box(contentAlignment = Alignment.Center) {
                    if (hasActiveDownload) {
                        if (activeDownloadProgress != null) {
                            CircularProgressIndicator(
                                progress = { activeDownloadProgress.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .size(34.dp)
                                    .testTag("downloads_active_indicator"),
                                strokeWidth = 2.5.dp,
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                            )
                        } else {
                            CircularProgressIndicator(
                                modifier = Modifier
                                    .size(34.dp)
                                    .testTag("downloads_active_indicator"),
                                strokeWidth = 2.5.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    IconButton(
                        onClick = onOpenDownloads,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("nav_downloads_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Download,
                            contentDescription = if (hasActiveDownload) "Downloads in progress" else "Downloads",
                            tint = if (hasActiveDownload) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (hasActiveDownload) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 8.dp, end = 8.dp)
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(NextaSuccessGreen)
                        )
                    }
                }
            }
        }
    }
}
