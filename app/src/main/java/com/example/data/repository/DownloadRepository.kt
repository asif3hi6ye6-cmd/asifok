package com.example.data.repository

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.webkit.CookieManager
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.MainActivity
import com.example.data.local.DownloadDao
import com.example.data.local.DownloadRecord
import com.example.data.local.DownloadStatus
import com.example.data.local.NextaLocalDatabase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

enum class NetworkStatus(val label: String) {
    WIFI("Wi-Fi connected"),
    MOBILE("Mobile data"),
    CONNECTED("Network connected"),
    OFFLINE("Offline — check internet connection")
}

class DownloadRepository(
    private val context: Context,
    private val dao: DownloadDao = NextaLocalDatabase.getInstance(context).downloadDao()
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<Long, Job>()

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val notificationManager =
        appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    init {
        ensureNotificationChannel()
    }

    fun observeDownloads(): Flow<List<DownloadRecord>> = dao.observeAll()

    fun getNetworkStatus(): NetworkStatus {
        return runCatching {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return NetworkStatus.OFFLINE
            val activeNetwork = cm.activeNetwork ?: return NetworkStatus.OFFLINE
            val caps = cm.getNetworkCapabilities(activeNetwork) ?: return NetworkStatus.OFFLINE
            val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            if (!hasInternet) return NetworkStatus.OFFLINE
            when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkStatus.WIFI
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkStatus.MOBILE
                else -> NetworkStatus.CONNECTED
            }
        }.getOrDefault(NetworkStatus.CONNECTED)
    }

    fun observeNetworkStatus(): Flow<NetworkStatus> = callbackFlow {
        trySend(getNetworkStatus())
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (cm == null) {
            close()
            return@callbackFlow
        }
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(getNetworkStatus())
            }

            override fun onLost(network: Network) {
                trySend(getNetworkStatus())
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                trySend(getNetworkStatus())
            }
        }
        val registered = runCatching {
            cm.registerDefaultNetworkCallback(callback)
            true
        }.getOrDefault(false)
        awaitClose {
            if (registered) {
                runCatching { cm.unregisterNetworkCallback(callback) }
            }
        }
    }

    fun startDownload(
        url: String,
        userAgent: String? = null,
        contentDisposition: String? = null,
        mimeType: String? = null,
        notificationsEnabled: Boolean = true
    ): Long {
        val guessedName = sanitizeFileName(
            URLUtil.guessFileName(url, contentDisposition, mimeType)
                .ifBlank { "download_${System.currentTimeMillis()}" }
        )
        val resolvedMime = mimeType?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
            ?: guessMimeFromFilename(guessedName)

        val dir = downloadDirectory()
        val targetFile = resolveUniqueFile(dir, guessedName)

        var insertedId = -1L
        scope.launch {
            val recordId = dao.insert(
                DownloadRecord(
                    fileName = targetFile.name,
                    url = url,
                    localPath = targetFile.absolutePath,
                    mimeType = resolvedMime,
                    bytesDownloaded = 0L,
                    totalBytes = -1L,
                    status = DownloadStatus.DOWNLOADING.name
                )
            )
            insertedId = recordId
            launchTransfer(
                recordId = recordId,
                url = url,
                userAgent = userAgent,
                initialContentDisposition = contentDisposition,
                initialMimeType = resolvedMime,
                initialFile = targetFile,
                notificationsEnabled = notificationsEnabled
            )
        }
        return insertedId
    }

    fun retryDownload(record: DownloadRecord, notificationsEnabled: Boolean = true) {
        activeJobs[record.id]?.cancel()
        scope.launch {
            val dir = downloadDirectory()
            val oldFile = File(record.localPath)
            runCatching { if (oldFile.exists()) oldFile.delete() }
            val targetFile = if (oldFile.parentFile == dir) oldFile else resolveUniqueFile(dir, record.fileName)
            dao.updateProgress(
                id = record.id,
                bytesDownloaded = 0L,
                totalBytes = -1L,
                status = DownloadStatus.DOWNLOADING.name,
                errorMessage = null
            )
            launchTransfer(
                recordId = record.id,
                url = record.url,
                userAgent = null,
                initialContentDisposition = null,
                initialMimeType = record.mimeType,
                initialFile = targetFile,
                notificationsEnabled = notificationsEnabled
            )
        }
    }

    private suspend fun launchTransfer(
        recordId: Long,
        url: String,
        userAgent: String?,
        initialContentDisposition: String?,
        initialMimeType: String,
        initialFile: File,
        notificationsEnabled: Boolean
    ) {
        val currentJob = kotlinx.coroutines.currentCoroutineContext()[Job]
        if (currentJob != null) {
            activeJobs[recordId] = currentJob
        }
        var currentFile = initialFile
        var currentMime = initialMimeType
        try {
            if (url.startsWith("data:", ignoreCase = true)) {
                saveDataUri(url, currentFile, recordId, notificationsEnabled)
            } else {
                downloadHttpFile(
                    url = url,
                    userAgent = userAgent,
                    initialContentDisposition = initialContentDisposition,
                    initialFile = currentFile,
                    initialMime = currentMime,
                    recordId = recordId,
                    notificationsEnabled = notificationsEnabled,
                    onResolvedMeta = { updatedFile, updatedMime ->
                        currentFile = updatedFile
                        currentMime = updatedMime
                    }
                )
            }
        } catch (e: CancellationException) {
            dao.updateProgress(
                id = recordId,
                bytesDownloaded = currentFile.length(),
                totalBytes = -1L,
                status = DownloadStatus.CANCELLED.name,
                errorMessage = "Download cancelled"
            )
            cancelNotification(recordId.toInt())
            throw e
        } catch (e: Exception) {
            dao.updateProgress(
                id = recordId,
                bytesDownloaded = currentFile.length(),
                totalBytes = -1L,
                status = DownloadStatus.FAILED.name,
                errorMessage = e.localizedMessage ?: "Download failed"
            )
            if (notificationsEnabled) {
                postCompletedNotification(recordId.toInt(), currentFile.name, success = false, currentFile, currentMime)
            }
        } finally {
            activeJobs.remove(recordId)
        }
    }

    private suspend fun saveDataUri(
        dataUri: String,
        targetFile: File,
        recordId: Long,
        notificationsEnabled: Boolean
    ) {
        val commaIndex = dataUri.indexOf(',')
        if (commaIndex == -1) throw IllegalArgumentException("Malformed data URI")
        val header = dataUri.substring(0, commaIndex)
        val payload = dataUri.substring(commaIndex + 1)
        val bytes = if (header.contains(";base64", ignoreCase = true)) {
            android.util.Base64.decode(payload, android.util.Base64.DEFAULT)
        } else {
            Uri.decode(payload).toByteArray()
        }
        FileOutputStream(targetFile).use { it.write(bytes) }
        val size = bytes.size.toLong()
        val mime = header.substringAfter("data:", "").substringBefore(";").ifBlank {
            guessMimeFromFilename(targetFile.name)
        }
        dao.updateFileMeta(recordId, targetFile.name, targetFile.absolutePath, mime)
        dao.updateProgress(recordId, size, size, DownloadStatus.COMPLETED.name)
        if (notificationsEnabled) {
            postCompletedNotification(recordId.toInt(), targetFile.name, true, targetFile, mime)
        }
    }

    private suspend fun downloadHttpFile(
        url: String,
        userAgent: String?,
        initialContentDisposition: String?,
        initialFile: File,
        initialMime: String,
        recordId: Long,
        notificationsEnabled: Boolean,
        onResolvedMeta: (File, String) -> Unit
    ) {
        if (getNetworkStatus() == NetworkStatus.OFFLINE) {
            throw IOException("No internet connection. Tap Retry when back online.")
        }

        val requestBuilder = Request.Builder()
            .url(url)
            .header("Accept", "*/*")
        if (!userAgent.isNullOrBlank()) {
            requestBuilder.header("User-Agent", userAgent)
        }
        val cookieHeader = runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()
        if (!cookieHeader.isNullOrBlank()) {
            requestBuilder.header("Cookie", cookieHeader)
        }

        client.newCall(requestBuilder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code}: ${response.message}")
            }
            val body = response.body ?: throw IllegalStateException("Empty response body")

            val serverDisposition = response.header("Content-Disposition") ?: initialContentDisposition
            val serverMime = response.header("Content-Type")?.substringBefore(';')?.trim()
                ?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
            val resolvedMime = serverMime ?: initialMime

            val targetFile = resolveTargetFileFromHeaders(
                initialFile = initialFile,
                url = url,
                disposition = serverDisposition,
                mime = resolvedMime
            )
            if (targetFile != initialFile || resolvedMime != initialMime) {
                onResolvedMeta(targetFile, resolvedMime)
                dao.updateFileMeta(recordId, targetFile.name, targetFile.absolutePath, resolvedMime)
            }

            val totalBytes = body.contentLength()
            var downloaded = 0L
            var lastUpdateMillis = 0L

            body.byteStream().use { input ->
                FileOutputStream(targetFile).use { output ->
                    val buffer = ByteArray(8192)
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        kotlinx.coroutines.currentCoroutineContext().let { ctx ->
                            if (ctx[kotlinx.coroutines.Job]?.isActive == false) {
                                throw CancellationException("Download cancelled")
                            }
                        }
                        output.write(buffer, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastUpdateMillis >= 350L) {
                            lastUpdateMillis = now
                            dao.updateProgress(
                                id = recordId,
                                bytesDownloaded = downloaded,
                                totalBytes = totalBytes,
                                status = DownloadStatus.DOWNLOADING.name
                            )
                            if (notificationsEnabled) {
                                postProgressNotification(recordId.toInt(), targetFile.name, downloaded, totalBytes)
                            }
                        }
                    }
                    output.flush()
                }
            }

            val finalTotal = if (totalBytes > 0) totalBytes else downloaded
            dao.updateProgress(
                id = recordId,
                bytesDownloaded = downloaded,
                totalBytes = finalTotal,
                status = DownloadStatus.COMPLETED.name
            )
            if (notificationsEnabled) {
                postCompletedNotification(
                    recordId.toInt(),
                    targetFile.name,
                    success = true,
                    file = targetFile,
                    mimeType = resolvedMime
                )
            }
        }
    }

    private fun resolveTargetFileFromHeaders(
        initialFile: File,
        url: String,
        disposition: String?,
        mime: String
    ): File {
        val hasGenericName = !initialFile.name.contains('.') ||
            initialFile.name.startsWith("download", ignoreCase = true) ||
            initialFile.name.endsWith(".bin", ignoreCase = true)
        if (!hasGenericName && disposition.isNullOrBlank()) return initialFile
        val guessed = sanitizeFileName(URLUtil.guessFileName(url, disposition, mime))
        if (guessed.isBlank() || guessed == initialFile.name) return initialFile
        return resolveUniqueFile(initialFile.parentFile ?: downloadDirectory(), guessed)
    }

    private fun downloadDirectory(): File {
        val dir = appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: File(appContext.filesDir, "downloads")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun sanitizeFileName(name: String): String =
        name.replace(Regex("[^a-zA-Z0-9._\\- ]"), "_").trim()

    fun cancelDownload(recordId: Long) {
        activeJobs[recordId]?.cancel()
    }

    suspend fun deleteDownload(record: DownloadRecord) {
        activeJobs[record.id]?.cancel()
        runCatching {
            val file = File(record.localPath)
            if (file.exists()) file.delete()
        }
        dao.deleteById(record.id)
        cancelNotification(record.id.toInt())
    }

    fun openDownload(context: Context, record: DownloadRecord): Result<Unit> {
        return try {
            val file = File(record.localPath)
            if (!file.exists()) {
                return Result.failure(IllegalStateException("File no longer exists on device."))
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, record.mimeType.ifBlank { "*/*" })
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(intent, "Open ${record.fileName}").apply {
                if (context !is android.app.Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(chooser)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun resolveUniqueFile(dir: File, name: String): File {
        var candidate = File(dir, name)
        if (!candidate.exists()) return candidate
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var index = 1
        while (candidate.exists()) {
            candidate = File(dir, "${base}_($index)$ext")
            index++
        }
        return candidate
    }

    private fun guessMimeFromFilename(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "NEXTA Downloads",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows active and completed browser file downloads"
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun canPostNotifications(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun postProgressNotification(id: Int, fileName: String, downloaded: Long, total: Long) {
        if (!canPostNotifications()) return
        val indeterminate = total <= 0
        val progress = if (total > 0) ((downloaded * 100) / total).toInt().coerceIn(0, 100) else 0
        val builder = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(fileName)
            .setContentText(if (indeterminate) "Downloading..." else "Downloading $progress%")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, progress, indeterminate)
        notificationManager.notify(id, builder.build())
    }

    private fun postCompletedNotification(
        id: Int,
        fileName: String,
        success: Boolean,
        file: File,
        mimeType: String
    ) {
        if (!canPostNotifications()) return
        val openIntent = if (success && file.exists()) {
            val uri = FileProvider.getUriForFile(
                appContext,
                "${appContext.packageName}.fileprovider",
                file
            )
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType.ifBlank { "*/*" })
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(appContext, MainActivity::class.java)
        }
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            id,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(
                if (success) android.R.drawable.stat_sys_download_done
                else android.R.drawable.stat_notify_error
            )
            .setContentTitle(fileName)
            .setContentText(if (success) "Download complete" else "Download failed")
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
        notificationManager.notify(id, builder.build())
    }

    private fun cancelNotification(id: Int) {
        notificationManager.cancel(id)
    }

    private companion object {
        const val CHANNEL_ID = "nexta_downloads"
    }
}
