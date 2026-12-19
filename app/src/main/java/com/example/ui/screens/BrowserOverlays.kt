package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.model.BrowserTab
import com.example.model.ClosedTabRecord
import com.example.model.TabGroup
import com.example.model.UserBrowserSettings
import com.example.ui.theme.NextaSuccessGreen
import com.example.ui.theme.NextaWarningAmber
import com.example.ui.viewmodel.AiModeState
import com.example.ui.viewmodel.ReadingModeState
import com.example.ui.viewmodel.TranslateUiState

@Composable
fun DeleteBrowsingDataDialog(
    onConfirmClear: (history: Boolean, cookies: Boolean, cache: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var clearHistory by remember { mutableStateOf(true) }
    var clearCookies by remember { mutableStateOf(true) }
    var clearCache by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete browsing data") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { clearHistory = !clearHistory },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = clearHistory, onCheckedChange = { clearHistory = it })
                    Text("Browsing history")
                }
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { clearCookies = !clearCookies },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = clearCookies, onCheckedChange = { clearCookies = it })
                    Text("Cookies and site data")
                }
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { clearCache = !clearCache },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = clearCache, onCheckedChange = { clearCache = it })
                    Text("Cached images and files")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmClear(clearHistory, clearCookies, clearCache) },
                enabled = clearHistory || clearCookies || clearCache,
                modifier = Modifier.testTag("confirm_delete_data_button")
            ) {
                Text("Delete data")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SiteControlsSheet(
    activeTab: BrowserTab,
    settings: UserBrowserSettings,
    onToggleAdBlocker: (Boolean) -> Unit = {},
    onToggleJavascript: (Boolean) -> Unit,
    onTogglePopups: (Boolean) -> Unit,
    onToggleDesktopMode: () -> Unit,
    onTextZoomChange: (Int) -> Unit,
    onClearSiteData: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (activeTab.isSecureHttps) Icons.Filled.Lock else Icons.Filled.Warning,
                    contentDescription = null,
                    tint = if (activeTab.isSecureHttps) NextaSuccessGreen else NextaWarningAmber
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (activeTab.isHomePage) "NEXTA Home"
                        else if (activeTab.isSecureHttps) "Connection is secure (HTTPS)"
                        else "Connection is not encrypted",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = activeTab.url,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Shield,
                        contentDescription = null,
                        tint = if (settings.adBlockerEnabled) NextaSuccessGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text("Web Ad Blocker", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = if (settings.adBlockerEnabled) {
                                "${activeTab.blockedAdsCount} third-party ads & trackers blocked"
                            } else {
                                "Paused for browsing"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = settings.adBlockerEnabled,
                    onCheckedChange = onToggleAdBlocker,
                    modifier = Modifier.testTag("site_controls_ad_blocker_switch")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("JavaScript", style = MaterialTheme.typography.bodyLarge)
                Switch(checked = settings.javascriptEnabled, onCheckedChange = onToggleJavascript)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Block pop-ups", style = MaterialTheme.typography.bodyLarge)
                Switch(checked = settings.blockPopups, onCheckedChange = onTogglePopups)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.DesktopWindows, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Desktop site", style = MaterialTheme.typography.bodyLarge)
                }
                Switch(checked = activeTab.isDesktopMode, onCheckedChange = { onToggleDesktopMode() })
            }

            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Text zoom", style = MaterialTheme.typography.bodyLarge)
                    Text("${settings.textZoomPercent}%", color = MaterialTheme.colorScheme.primary)
                }
                Slider(
                    value = settings.textZoomPercent.toFloat(),
                    onValueChange = { onTextZoomChange(it.toInt()) },
                    valueRange = 50f..200f,
                    steps = 14
                )
            }

            OutlinedButton(
                onClick = {
                    onClearSiteData()
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Clear cookies & cache")
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecentTabsSheet(
    recentlyClosedTabs: List<ClosedTabRecord>,
    openTabs: List<BrowserTab>,
    onRestoreClosedTab: (ClosedTabRecord) -> Unit,
    onSelectOpenTab: (String) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Recent tabs", style = MaterialTheme.typography.titleLarge)
            if (recentlyClosedTabs.isEmpty()) {
                Text(
                    text = "No recently closed tabs yet. Closed tabs will appear here for quick restore.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text("Recently closed", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                recentlyClosedTabs.take(6).forEach { closed ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onRestoreClosedTab(closed)
                                onDismiss()
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Restore, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(closed.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                                Text(closed.url, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            Text("Open tabs (${openTabs.size})", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            openTabs.take(5).forEach { tab ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onSelectOpenTab(tab.id)
                            onDismiss()
                        }
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(tab.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                        Text(tab.url, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
fun AddToGroupDialog(
    existingGroups: List<TabGroup>,
    onCreateGroup: (String) -> Unit,
    onAssignExisting: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var groupName by remember { mutableStateOf("Group ${existingGroups.size + 1}") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Tab to Group") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = groupName,
                    onValueChange = { groupName = it },
                    label = { Text("New group name") },
                    singleLine = true
                )
                if (existingGroups.isNotEmpty()) {
                    Text("Or choose an existing group:", style = MaterialTheme.typography.labelMedium)
                    existingGroups.forEach { grp ->
                        TextButton(onClick = { onAssignExisting(grp.id) }) {
                            Text(grp.title)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onCreateGroup(groupName) }) {
                Text("Create group")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiModeSheet(
    state: AiModeState,
    currentPageTitle: String?,
    currentPageUrl: String?,
    onAsk: (String) -> Unit,
    onSearchWeb: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var input by remember(state.prompt) { mutableStateOf(state.prompt) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("NEXTA AI Mode", style = MaterialTheme.typography.titleLarge)
            }

            if (!currentPageUrl.isNullOrBlank() && currentPageUrl != "nexta://home") {
                Text(
                    text = "Context: ${currentPageTitle ?: currentPageUrl}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text("Ask anything or summarize this page...") },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.weight(1f).testTag("ai_mode_input")
                )
                Spacer(modifier = Modifier.width(8.dp))
                IconButton(
                    onClick = { onAsk(input) },
                    enabled = input.isNotBlank() && !state.isStreaming,
                    modifier = Modifier.size(48.dp).testTag("ai_mode_send_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send to AI Mode")
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val quickPrompts = if (!currentPageUrl.isNullOrBlank() && currentPageUrl != "nexta://home") {
                    listOf("Summarize this page", "Key takeaways", "Explain simply")
                } else {
                    listOf("Latest web technology trends", "Explain quantum computing", "Plan a weekend itinerary")
                }
                items(quickPrompts) { qp ->
                    FilterChip(
                        selected = false,
                        onClick = {
                            input = qp
                            onAsk(qp)
                        },
                        label = { Text(qp) }
                    )
                }
            }

            if (state.isStreaming && state.responseText.isEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Thinking...", style = MaterialTheme.typography.bodyMedium)
                }
            }

            if (!state.errorMessage.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = state.errorMessage,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            if (state.responseText.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(14.dp)
                    ) {
                        Text(
                            text = state.responseText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                TextButton(onClick = {
                    onSearchWeb(input.ifBlank { state.prompt })
                    onDismiss()
                }) {
                    Text("Search web results for this query")
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
fun ReadingModeScreen(
    state: ReadingModeState,
    onFontSizeChange: (Int) -> Unit,
    onThemeChange: (Int) -> Unit,
    onSummarize: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val bg = when (state.readerTheme) {
        1 -> Color(0xFFF5ECD8)
        2 -> Color(0xFFFFFFFF)
        else -> Color(0xFF191B1E)
    }
    val fg = when (state.readerTheme) {
        1 -> Color(0xFF3E2F1C)
        2 -> Color(0xFF202124)
        else -> Color(0xFFE8EAED)
    }

    Scaffold(
        containerColor = bg,
        topBar = {
            Surface(color = bg, tonalElevation = 2.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .height(56.dp)
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Exit Reading Mode", tint = fg)
                    }
                    Text("Reading Mode", style = MaterialTheme.typography.titleMedium, color = fg, modifier = Modifier.weight(1f))
                    IconButton(onClick = { onFontSizeChange(state.fontSizeSp - 2) }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.Remove, contentDescription = "Decrease font", tint = fg)
                    }
                    IconButton(onClick = { onFontSizeChange(state.fontSizeSp + 2) }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.Add, contentDescription = "Increase font", tint = fg)
                    }
                    IconButton(onClick = onSummarize, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = "Summarize article", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = state.readerTheme == 0, onClick = { onThemeChange(0) }, label = { Text("Dark") })
                FilterChip(selected = state.readerTheme == 1, onClick = { onThemeChange(1) }, label = { Text("Sepia") })
                FilterChip(selected = state.readerTheme == 2, onClick = { onThemeChange(2) }, label = { Text("Light") })
            }

            if (state.isLoading) {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                val article = state.article
                if (article != null) {
                    Text(
                        text = article.title,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = fg
                    )
                    if (article.byline.isNotBlank() || article.siteName.isNotBlank()) {
                        Text(
                            text = listOf(article.siteName, article.byline).filter { it.isNotBlank() }.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = fg.copy(alpha = 0.7f)
                        )
                    }

                    if (state.isSummarizing || state.summaryText.isNotEmpty() || state.summaryError != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text("AI Key Takeaways", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.height(6.dp))
                                if (state.summaryError != null) {
                                    Text(state.summaryError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                                } else if (state.summaryText.isEmpty()) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                } else {
                                    Text(state.summaryText, style = MaterialTheme.typography.bodyMedium, color = fg)
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = fg.copy(alpha = 0.15f))

                    article.paragraphs.forEach { para ->
                        Text(
                            text = para,
                            fontSize = state.fontSizeSp.sp,
                            lineHeight = (state.fontSizeSp * 1.55f).sp,
                            color = fg
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranslateSheet(
    state: TranslateUiState,
    onSelectLanguage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val languages = listOf("Spanish", "French", "German", "Arabic", "Japanese", "Chinese", "Hindi", "Portuguese", "English")

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Translate, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Translate Page", style = MaterialTheme.typography.titleLarge)
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(languages) { lang ->
                    FilterChip(
                        selected = state.targetLanguage == lang,
                        onClick = { onSelectLanguage(lang) },
                        label = { Text(lang) }
                    )
                }
            }

            if (state.isTranslating && state.translatedText.isEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Translating to ${state.targetLanguage}...")
                }
            }

            if (!state.errorMessage.isNullOrBlank()) {
                Text(state.errorMessage, color = MaterialTheme.colorScheme.error)
            }

            if (state.translatedText.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(14.dp)
                    ) {
                        Text(state.translatedText, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HelpAndFeedbackSheet(
    onSubmitFeedback: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var feedbackText by remember { mutableStateOf("") }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Help & Feedback", style = MaterialTheme.typography.titleLarge)
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Quick Browser Tips", style = MaterialTheme.typography.titleSmall)
                    Text("• Tap the lock icon in the address bar to adjust Site Controls & zoom.", style = MaterialTheme.typography.bodySmall)
                    Text("• Long-press any user-pinned shortcut on Home to remove it.", style = MaterialTheme.typography.bodySmall)
                    Text("• Use Reading Mode or Translate from the 3-dot menu on any article.", style = MaterialTheme.typography.bodySmall)
                    Text("• Version: ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }

            OutlinedTextField(
                value = feedbackText,
                onValueChange = { feedbackText = it },
                label = { Text("Send feedback or report an issue") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    onSubmitFeedback(feedbackText)
                    onDismiss()
                },
                enabled = feedbackText.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Submit feedback")
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}
