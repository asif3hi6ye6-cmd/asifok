package com.example.ui.screens

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ads.NextaBannerAdSlot
import com.example.data.local.DownloadRecord
import com.example.data.local.DownloadStatus
import com.example.data.repository.NetworkStatus
import com.example.ui.theme.NextaErrorRed
import com.example.ui.theme.NextaSuccessGreen
import com.example.ui.theme.NextaWarningAmber

@Composable
fun DownloadsScreen(
    downloads: List<DownloadRecord>,
    networkStatus: NetworkStatus = NetworkStatus.CONNECTED,
    nextaAdsEnabled: Boolean = true,
    onOpenDownload: (DownloadRecord) -> Unit,
    onCancelDownload: (Long) -> Unit,
    onRetryDownload: (DownloadRecord) -> Unit = {},
    onDeleteDownload: (DownloadRecord) -> Unit,
    onStartDirectDownload: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    var showAddDownloadDialog by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                        Text(
                            text = "Downloads",
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Surface(
                        color = if (networkStatus == NetworkStatus.OFFLINE) {
                            NextaWarningAmber.copy(alpha = 0.14f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 10.dp)
                            .testTag("downloads_network_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = when (networkStatus) {
                                    NetworkStatus.WIFI -> Icons.Filled.Wifi
                                    NetworkStatus.MOBILE -> Icons.Filled.SignalCellularAlt
                                    NetworkStatus.OFFLINE -> Icons.Filled.WifiOff
                                    NetworkStatus.CONNECTED -> Icons.Filled.Wifi
                                },
                                contentDescription = null,
                                tint = if (networkStatus == NetworkStatus.OFFLINE) NextaWarningAmber else NextaSuccessGreen,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = networkStatus.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (networkStatus == NetworkStatus.OFFLINE) {
                                    NextaWarningAmber
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDownloadDialog = true },
                modifier = Modifier
                    .let { if (!nextaAdsEnabled) it.navigationBarsPadding() else it }
                    .testTag("add_download_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Download from URL")
            }
        },
        bottomBar = {
            if (nextaAdsEnabled) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    NextaBannerAdSlot(enabled = true)
                }
            }
        }
    ) { innerPadding ->
        if (downloads.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .navigationBarsPadding(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Filled.Download,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(52.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Files you download appear here",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .let { if (!nextaAdsEnabled) it.navigationBarsPadding() else it },
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 84.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(downloads, key = { it.id }) { item ->
                    val status = item.statusEnum
                    val sizeText = Formatter.formatShortFileSize(context, item.bytesDownloaded)
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = status == DownloadStatus.COMPLETED) {
                                onOpenDownload(item)
                            }
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.InsertDriveFile,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(28.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.fileName,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val subtitle = when (status) {
                                        DownloadStatus.DOWNLOADING -> {
                                            if (item.totalBytes > 0) {
                                                val totalStr = Formatter.formatShortFileSize(context, item.totalBytes)
                                                val pct = ((item.bytesDownloaded * 100) / item.totalBytes).toInt().coerceIn(0, 100)
                                                "$pct% · $sizeText / $totalStr"
                                            } else "$sizeText downloaded"
                                        }
                                        DownloadStatus.COMPLETED -> "$sizeText · ${item.mimeType}"
                                        DownloadStatus.FAILED -> item.errorMessage ?: "Download failed"
                                        DownloadStatus.CANCELLED -> "Cancelled"
                                    }
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = when (status) {
                                            DownloadStatus.FAILED -> NextaErrorRed
                                            DownloadStatus.COMPLETED -> NextaSuccessGreen
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (status == DownloadStatus.DOWNLOADING) {
                                    IconButton(
                                        onClick = { onCancelDownload(item.id) },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(Icons.Filled.Close, contentDescription = "Cancel download")
                                    }
                                } else {
                                    if (status == DownloadStatus.FAILED || status == DownloadStatus.CANCELLED) {
                                        IconButton(
                                            onClick = { onRetryDownload(item) },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("retry_download_${item.id}")
                                        ) {
                                            Icon(Icons.Filled.Refresh, contentDescription = "Retry download")
                                        }
                                    }
                                    if (status == DownloadStatus.COMPLETED) {
                                        IconButton(
                                            onClick = { onOpenDownload(item) },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open file")
                                        }
                                    }
                                    IconButton(
                                        onClick = { onDeleteDownload(item) },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete file")
                                    }
                                }
                            }
                            if (status == DownloadStatus.DOWNLOADING) {
                                Spacer(modifier = Modifier.height(8.dp))
                                if (item.totalBytes > 0) {
                                    LinearProgressIndicator(
                                        progress = { (item.bytesDownloaded.toFloat() / item.totalBytes.toFloat()).coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                } else {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDownloadDialog) {
        var url by remember { mutableStateOf("https://") }
        AlertDialog(
            onDismissRequest = { showAddDownloadDialog = false },
            title = { Text("Download file from URL") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text("File URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    TextButton(
                        onClick = {
                            val clip = clipboardManager.getText()?.text?.trim().orEmpty()
                            if (clip.isNotBlank()) {
                                url = clip
                            }
                        }
                    ) {
                        Icon(Icons.Filled.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Paste link")
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onStartDirectDownload(url)
                        showAddDownloadDialog = false
                    },
                    enabled = url.length > 8
                ) { Text("Download") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDownloadDialog = false }) { Text("Cancel") }
            }
        )
    }
}
