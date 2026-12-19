package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.outlined.Brightness6
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.model.AdIntervalOption
import com.example.model.NEXTA_HOME_URL
import com.example.model.SearchEngine
import com.example.model.ThemeMode
import com.example.model.UserBrowserSettings

@Composable
fun SettingsScreen(
    settings: UserBrowserSettings,
    userEmail: String?,
    totalBlockedAds: Long = 0L,
    onSearchEngineChange: (SearchEngine) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onUpdateSetting: (String, Any) -> Unit,
    onToggleAdBlocker: (Boolean) -> Unit = {},
    onToggleNextaAds: (Boolean) -> Unit = {},
    onAdIntervalChange: (Long) -> Unit = {},
    onTextZoomChange: (Int) -> Unit,
    onOpenDeleteBrowsingData: () -> Unit,
    onSignOut: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var showSearchEngineDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var showAdIntervalDialog by remember { mutableStateOf(false) }
    var showHomepageDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .height(56.dp)
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .testTag("settings_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item { SettingsSectionHeader("Account & Sync") }
            item {
                SettingsRow(
                    icon = Icons.Outlined.Person,
                    title = settings.displayName ?: "Signed-in User",
                    subtitle = userEmail ?: "Synced with NEXTA Cloud",
                    trailing = {
                        IconButton(onClick = onSignOut, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Sign out")
                        }
                    },
                    onClick = onSignOut
                )
            }

            item { SettingsSectionHeader("Basics") }
            item {
                SettingsRow(
                    icon = Icons.Outlined.Search,
                    title = "Search engine",
                    subtitle = settings.engineEnum.displayName,
                    onClick = { showSearchEngineDialog = true },
                    tag = "setting_search_engine"
                )
            }
            item {
                SettingsRow(
                    icon = Icons.Outlined.Home,
                    title = "Homepage",
                    subtitle = if (settings.homepageUrl == NEXTA_HOME_URL) "NEXTA Home" else settings.homepageUrl,
                    onClick = { showHomepageDialog = true },
                    tag = "setting_homepage"
                )
            }
            item {
                SettingsRow(
                    icon = Icons.Outlined.Brightness6,
                    title = "Theme",
                    subtitle = settings.themeEnum.label,
                    onClick = { showThemeDialog = true },
                    tag = "setting_theme"
                )
            }

            item { SettingsSectionHeader("Accessibility & Display") }
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Webpage text zoom", style = MaterialTheme.typography.titleSmall)
                            Text("${settings.textZoomPercent}%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        }
                        Slider(
                            value = settings.textZoomPercent.toFloat(),
                            onValueChange = { onTextZoomChange(it.toInt()) },
                            valueRange = 50f..200f,
                            steps = 14
                        )
                    }
                }
            }

            item { SettingsSectionHeader("Privacy & Security") }
            item {
                SettingsSwitchRow(
                    icon = Icons.Outlined.Security,
                    title = "Safe Browsing",
                    subtitle = "Protect against dangerous sites and downloads",
                    checked = settings.safeBrowsingEnabled,
                    onCheckedChange = { onUpdateSetting("safeBrowsingEnabled", it) }
                )
            }
            item {
                SettingsSwitchRow(
                    icon = Icons.Outlined.Security,
                    title = "Send Do Not Track",
                    subtitle = "Include DNT header with browsing traffic",
                    checked = settings.doNotTrack,
                    onCheckedChange = { onUpdateSetting("doNotTrack", it) }
                )
            }
            item {
                SettingsRow(
                    icon = Icons.Outlined.DeleteSweep,
                    title = "Delete browsing data",
                    subtitle = "Clear history, cookies, site data, and cache",
                    onClick = onOpenDeleteBrowsingData
                )
            }

            item { SettingsSectionHeader("Ad Blocker & NEXTA Ads") }
            item {
                SettingsSwitchRow(
                    icon = Icons.Outlined.Shield,
                    title = "Built-in Web Ad Blocker",
                    subtitle = "Block all website ads, popups & trackers ($totalBlockedAds blocked)",
                    checked = settings.adBlockerEnabled,
                    onCheckedChange = onToggleAdBlocker,
                    tag = "setting_ad_blocker"
                )
            }
            item {
                SettingsSwitchRow(
                    icon = Icons.Outlined.Campaign,
                    title = "NEXTA Browser Ads",
                    subtitle = "Show AdMob banners & non-intrusive ads on NEXTA Home, New Tab & Downloads",
                    checked = settings.nextaAdsEnabled,
                    onCheckedChange = onToggleNextaAds,
                    tag = "setting_nexta_ads"
                )
            }
            item {
                SettingsRow(
                    icon = Icons.Outlined.Timer,
                    title = "Ad interval",
                    subtitle = "${settings.adIntervalEnum.label} · Never interrupts browsing or video",
                    onClick = { showAdIntervalDialog = true },
                    tag = "setting_ad_interval"
                )
            }

            item { SettingsSectionHeader("Site Permissions") }
            item {
                SettingsSwitchRow(
                    icon = Icons.Outlined.Tune,
                    title = "JavaScript",
                    subtitle = "Allow sites to run JavaScript",
                    checked = settings.javascriptEnabled,
                    onCheckedChange = { onUpdateSetting("javascriptEnabled", it) }
                )
            }
            item {
                SettingsSwitchRow(
                    icon = Icons.Outlined.Tune,
                    title = "Block pop-ups and redirects",
                    subtitle = "Prevent sites from opening unwanted windows",
                    checked = settings.blockPopups,
                    onCheckedChange = { onUpdateSetting("blockPopups", it) }
                )
            }

            item { SettingsSectionHeader("Downloads & Notifications") }
            item {
                SettingsSwitchRow(
                    icon = Icons.Outlined.Download,
                    title = "Ask where to save files",
                    subtitle = "Confirm before starting downloads",
                    checked = settings.downloadAskLocation,
                    onCheckedChange = { onUpdateSetting("downloadAskLocation", it) }
                )
            }
            item {
                SettingsSwitchRow(
                    icon = Icons.Outlined.Notifications,
                    title = "Download notifications",
                    subtitle = "Show progress and completion alerts",
                    checked = settings.notificationsEnabled,
                    onCheckedChange = { onUpdateSetting("notificationsEnabled", it) }
                )
            }

            item { SettingsSectionHeader("Languages & About") }
            item {
                SettingsRow(
                    icon = Icons.Outlined.Language,
                    title = "Preferred translation language",
                    subtitle = settings.preferredLanguage,
                    onClick = { showLanguageDialog = true }
                )
            }
            item {
                SettingsRow(
                    icon = Icons.Outlined.Info,
                    title = "About NEXTA Browser",
                    subtitle = "Version ${BuildConfig.VERSION_NAME} · Android WebView Engine",
                    onClick = { showAboutDialog = true }
                )
            }
        }
    }

    if (showSearchEngineDialog) {
        AlertDialog(
            onDismissRequest = { showSearchEngineDialog = false },
            title = { Text("Default search engine") },
            text = {
                Column {
                    SearchEngine.entries.forEach { engine ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSearchEngineChange(engine)
                                    showSearchEngineDialog = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = settings.engineEnum == engine,
                                onClick = {
                                    onSearchEngineChange(engine)
                                    showSearchEngineDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(engine.displayName)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSearchEngineDialog = false }) { Text("Close") }
            }
        )
    }

    if (showThemeDialog) {
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            title = { Text("Theme") },
            text = {
                Column {
                    ThemeMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onThemeModeChange(mode)
                                    showThemeDialog = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = settings.themeEnum == mode,
                                onClick = {
                                    onThemeModeChange(mode)
                                    showThemeDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(mode.label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showThemeDialog = false }) { Text("Close") }
            }
        )
    }

    if (showHomepageDialog) {
        var homepage by remember(settings.homepageUrl) { mutableStateOf(settings.homepageUrl) }
        AlertDialog(
            onDismissRequest = { showHomepageDialog = false },
            title = { Text("Homepage") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = homepage,
                        onValueChange = { homepage = it },
                        label = { Text("Homepage URL or nexta://home") },
                        singleLine = true
                    )
                    TextButton(onClick = { homepage = NEXTA_HOME_URL }) {
                        Text("Use NEXTA Home")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onUpdateSetting("homepageUrl", homepage.ifBlank { NEXTA_HOME_URL })
                    showHomepageDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showHomepageDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showLanguageDialog) {
        val languages = listOf("English", "Spanish", "French", "German", "Japanese", "Arabic", "Hindi", "Portuguese", "Chinese")
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            title = { Text("Preferred language") },
            text = {
                Column {
                    languages.forEach { lang ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onUpdateSetting("preferredLanguage", lang)
                                    showLanguageDialog = false
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = settings.preferredLanguage == lang,
                                onClick = {
                                    onUpdateSetting("preferredLanguage", lang)
                                    showLanguageDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(lang)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLanguageDialog = false }) { Text("Close") }
            }
        )
    }

    if (showAdIntervalDialog) {
        AlertDialog(
            onDismissRequest = { showAdIntervalDialog = false },
            title = { Text("NEXTA ad interval") },
            text = {
                Column {
                    AdIntervalOption.entries.forEach { option ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onAdIntervalChange(option.minutes)
                                    showAdIntervalDialog = false
                                }
                                .padding(vertical = 8.dp)
                                .testTag("ad_interval_option_${option.minutes}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = settings.adIntervalMinutes == option.minutes,
                                onClick = {
                                    onAdIntervalChange(option.minutes)
                                    showAdIntervalDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(option.label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAdIntervalDialog = false }) { Text("Close") }
            }
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            title = { Text("About NEXTA Browser") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("NEXTA Browser ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium)
                    Text("Application ID: ${BuildConfig.APPLICATION_ID}", style = MaterialTheme.typography.bodySmall)
                    Text("Built with Jetpack Compose, Android WebView, Firebase Auth & Firestore Sync, Google AdMob SDK, and AI Mode.", style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) { Text("OK") }
            }
        )
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp, start = 4.dp)
    )
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    tag: String = "",
    trailing: (@Composable () -> Unit)? = null
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .let { if (tag.isNotEmpty()) it.testTag(tag) else it }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            trailing?.invoke()
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String = ""
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .let { if (tag.isNotEmpty()) it.testTag(tag) else it }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}
