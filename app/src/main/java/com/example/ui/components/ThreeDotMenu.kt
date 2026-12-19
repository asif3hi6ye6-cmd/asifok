package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.AddToHomeScreen
import androidx.compose.material.icons.automirrored.outlined.ChromeReaderMode
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FindInPage
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Tab
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R

@Composable
fun ChromeStyleThreeDotMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    canGoForward: Boolean,
    isBookmarked: Boolean,
    isDesktopSite: Boolean,
    isHomePage: Boolean,
    onForward: () -> Unit,
    onBookmarkToggle: () -> Unit,
    onDownloadsQuick: () -> Unit,
    onSiteInfoQuick: () -> Unit,
    onReloadQuick: () -> Unit,
    onNewTab: () -> Unit,
    onNewIncognitoTab: () -> Unit,
    onAddTabToNewGroup: () -> Unit,
    onHistory: () -> Unit,
    onDeleteBrowsingData: () -> Unit,
    onSiteControls: () -> Unit,
    onDownloads: () -> Unit,
    onBookmarks: () -> Unit,
    onRecentTabs: () -> Unit,
    onShare: () -> Unit,
    onFindInPage: () -> Unit,
    onTranslate: () -> Unit,
    onShowReadingMode: () -> Unit,
    onInstallShortcut: () -> Unit,
    onToggleDesktopSite: () -> Unit,
    onSettings: () -> Unit,
    onHelpAndFeedback: () -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(14.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .width(276.dp)
            .testTag("three_dot_dropdown_menu")
    ) {
        // Chrome-style top quick-action icon row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { onDismiss(); onForward() },
                enabled = canGoForward && !isHomePage,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "Forward"
                )
            }
            IconButton(
                onClick = { onDismiss(); onBookmarkToggle() },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = if (isBookmarked) Icons.Filled.Star else Icons.Outlined.StarBorder,
                    contentDescription = "Bookmark page",
                    tint = if (isBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                )
            }
            IconButton(
                onClick = { onDismiss(); onDownloadsQuick() },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Download,
                    contentDescription = "Downloads"
                )
            }
            IconButton(
                onClick = { onDismiss(); onSiteInfoQuick() },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = "Site information"
                )
            }
            IconButton(
                onClick = { onDismiss(); onReloadQuick() },
                enabled = !isHomePage,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = "Reload page"
                )
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        Column(
            modifier = Modifier
                .heightIn(max = 460.dp)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 4.dp)
        ) {
            // Exact 17 options in the exact requested order:
            MenuActionRow(
                label = stringResource(R.string.menu_new_tab),
                icon = Icons.Outlined.AddBox,
                tag = "menu_new_tab",
                onClick = { onDismiss(); onNewTab() }
            )
            MenuActionRow(
                label = stringResource(R.string.menu_new_incognito_tab),
                icon = Icons.Outlined.PrivacyTip,
                tag = "menu_new_incognito_tab",
                onClick = { onDismiss(); onNewIncognitoTab() }
            )
            MenuActionRow(
                label = stringResource(R.string.menu_add_to_group),
                icon = Icons.Outlined.Tab,
                tag = "menu_add_to_group",
                onClick = { onDismiss(); onAddTabToNewGroup() }
            )

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 4.dp),
                color = MaterialTheme.colorScheme.outlineVariant
            )

            MenuActionRow(
                label = stringResource(R.string.menu_history),
                icon = Icons.Outlined.History,
                tag = "menu_history",
                onClick = { onDismiss(); onHistory() }
            )
            MenuActionRow(
                label = stringResource(R.string.menu_delete_browsing_data),
                icon = Icons.Outlined.DeleteSweep,
                tag = "menu_delete_browsing_data",
                onClick = { onDismiss(); onDeleteBrowsingData() }
            )
            MenuActionRow(
                label = stringResource(R.string.menu_site_controls),
                icon = Icons.Outlined.Tune,
                tag = "menu_site_controls",
                onClick = { onDismiss(); onSiteControls() }
            )
            MenuActionRow(
                label = stringResource(R.string.menu_downloads),
                icon = Icons.Outlined.Download,
                tag = "menu_downloads",
                onClick = { onDismiss(); onDownloads() }
            )
            MenuActionRow(
                label = stringResource(R.string.menu_bookmarks),
                icon = Icons.Outlined.Bookmarks,
                tag = "menu_bookmarks",
                onClick = { onDismiss(); onBookmarks() }
            )
            MenuActionRow(
                label = stringResource(R.string.menu_recent_tabs),
                icon = Icons.Outlined.Devices,
                tag = "menu_recent_tabs",
                onClick = { onDismiss(); onRecentTabs() }
            )

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 4.dp),
                color = MaterialTheme.colorScheme.outlineVariant
            )

            MenuActionRow(
                label = stringResource(R.string.menu_share),
                icon = Icons.Outlined.Share,
                tag = "menu_share",
                onClick = { onDismiss(); onShare() }
            )
            MenuActionRow(
                label = stringResource(R.string.menu_find_in_page),
                icon = Icons.Outlined.FindInPage,
                tag = "menu_find_in_page",
                onClick = { onDismiss(); onFindInPage() }
            )
            MenuActionRow(
                label = stringResource(R.string.menu_translate),
                icon = Icons.Outlined.Translate,
                tag = "menu_translate",
                onClick = { onDismiss(); onTranslate() }
            )
            MenuActionRow(
                label = stringResource(R.string.menu_reading_mode),
                icon = Icons.AutoMirrored.Outlined.ChromeReaderMode,
                tag = "menu_reading_mode",
                onClick = { onDismiss(); onShowReadingMode() }
            )
            MenuActionRow(
                label = stringResource(R.string.menu_install_shortcut),
                icon = Icons.AutoMirrored.Outlined.AddToHomeScreen,
                tag = "menu_install_shortcut",
                onClick = { onDismiss(); onInstallShortcut() }
            )

            // 15. Desktop Site with Checkbox
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        onDismiss()
                        onToggleDesktopSite()
                    }
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .testTag("menu_desktop_site"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Devices,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(14.dp))
                Text(
                    text = stringResource(R.string.menu_desktop_site),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Checkbox(
                    checked = isDesktopSite,
                    onCheckedChange = {
                        onDismiss()
                        onToggleDesktopSite()
                    }
                )
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 4.dp),
                color = MaterialTheme.colorScheme.outlineVariant
            )

            MenuActionRow(
                label = stringResource(R.string.menu_settings),
                icon = Icons.Outlined.Settings,
                tag = "menu_settings",
                onClick = { onDismiss(); onSettings() }
            )
            MenuActionRow(
                label = stringResource(R.string.menu_help_feedback),
                icon = Icons.AutoMirrored.Outlined.HelpOutline,
                tag = "menu_help_feedback",
                onClick = { onDismiss(); onHelpAndFeedback() }
            )
        }
    }
}

@Composable
private fun MenuActionRow(
    label: String,
    icon: ImageVector,
    tag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
