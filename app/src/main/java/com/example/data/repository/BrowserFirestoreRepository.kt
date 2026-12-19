package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.example.model.BookmarkItem
import com.example.model.HistoryItem
import com.example.model.HomeShortcut
import com.example.model.NEXTA_HOME_URL
import com.example.model.SearchEngine
import com.example.model.ThemeMode
import com.example.model.UserBrowserSettings
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest

class BrowserFirestoreRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun sanitizeDocId(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }.take(32)
    }

    fun observeSettings(userId: String): Flow<UserBrowserSettings> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Authenticated user mismatch" }
        val docRef = db.collection("users").document(uid)
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        UserBrowserSettings::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: UserBrowserSettings(userId = uid)
                }
                .catch { error ->
                    val fsError = unwrapFirestoreError(error)
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, docRef.path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureSettingsInitialized(userId: String, displayName: String?): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Cross-user write rejected" }
            val docRef = db.collection("users").document(uid)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to displayName?.take(120),
                    "defaultSearchEngine" to SearchEngine.GOOGLE.name,
                    "homepageUrl" to NEXTA_HOME_URL,
                    "themeMode" to ThemeMode.DARK.name,
                    "textZoomPercent" to 100L,
                    "javascriptEnabled" to true,
                    "blockPopups" to true,
                    "safeBrowsingEnabled" to true,
                    "doNotTrack" to false,
                    "downloadAskLocation" to false,
                    "notificationsEnabled" to true,
                    "preferredLanguage" to "English",
                    "adBlockerEnabled" to true,
                    "nextaAdsEnabled" to true,
                    "adIntervalMinutes" to 5L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                val missingUpdates = mutableMapOf<String, Any>()
                if (!existing.contains("adBlockerEnabled")) missingUpdates["adBlockerEnabled"] = true
                if (!existing.contains("nextaAdsEnabled")) missingUpdates["nextaAdsEnabled"] = true
                if (!existing.contains("adIntervalMinutes")) missingUpdates["adIntervalMinutes"] = 5L
                if (missingUpdates.isNotEmpty()) {
                    missingUpdates["updatedAt"] = FieldValue.serverTimestamp()
                    docRef.update(missingUpdates).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateSettings(userId: String, updates: Map<String, Any>): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Cross-user update rejected" }
            val docRef = db.collection("users").document(uid)
            val payload = updates.toMutableMap().apply {
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeBookmarks(userId: String): Flow<List<BookmarkItem>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Authenticated user mismatch" }
        val colRef = db.collection("users").document(uid).collection("bookmarks")
        emitAll(
            colRef.orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        BookmarkItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsError = unwrapFirestoreError(error)
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, colRef.path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveBookmark(
        userId: String,
        title: String,
        url: String,
        folder: String = "Bookmarks"
    ): Result<Unit> {
        val cleanUrl = url.trim().take(2048)
        val docId = "bm_${sanitizeDocId(cleanUrl)}"
        val path = "users/$userId/bookmarks/$docId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            require(cleanUrl.isNotBlank()) { "URL cannot be empty" }
            val cleanTitle = title.trim().ifBlank { cleanUrl }.take(300)
            val cleanFolder = folder.trim().ifBlank { "Bookmarks" }.take(80)
            val letter = cleanTitle.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "B"

            val docRef = db.collection("users").document(uid).collection("bookmarks").document(docId)
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "title" to cleanTitle,
                        "folder" to cleanFolder,
                        "faviconLetter" to letter,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "title" to cleanTitle,
                        "url" to cleanUrl,
                        "folder" to cleanFolder,
                        "faviconLetter" to letter,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateBookmarkFolder(userId: String, bookmarkId: String, newFolder: String): Result<Unit> {
        val path = "users/$userId/bookmarks/$bookmarkId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            require(bookmarkId.isNotBlank())
            val cleanFolder = newFolder.trim().ifBlank { "Bookmarks" }.take(80)
            db.collection("users").document(uid).collection("bookmarks").document(bookmarkId)
                .update(
                    mapOf(
                        "folder" to cleanFolder,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteBookmark(userId: String, bookmarkId: String): Result<Unit> {
        val path = "users/$userId/bookmarks/$bookmarkId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            require(bookmarkId.isNotBlank())
            db.collection("users").document(uid).collection("bookmarks").document(bookmarkId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeHistory(userId: String): Flow<List<HistoryItem>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val colRef = db.collection("users").document(uid).collection("history")
        emitAll(
            colRef.orderBy("visitedAt", Query.Direction.DESCENDING)
                .limit(200)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        HistoryItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsError = unwrapFirestoreError(error)
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, colRef.path)
                    }
                    throw error
                }
        )
    }

    suspend fun recordVisit(userId: String, title: String, url: String): Result<Unit> {
        val cleanUrl = url.trim().take(2048)
        if (cleanUrl.isBlank() || cleanUrl == NEXTA_HOME_URL) return Result.success(Unit)
        val docId = "hist_${sanitizeDocId(cleanUrl)}"
        val path = "users/$userId/history/$docId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val cleanTitle = title.trim().ifBlank { cleanUrl }.take(300)
            val docRef = db.collection("users").document(uid).collection("history").document(docId)
            val existing = docRef.get().await()
            if (existing.exists()) {
                val currentCount = (existing.getLong("visitCount") ?: 1L).coerceAtMost(999999L)
                docRef.update(
                    mapOf(
                        "title" to cleanTitle,
                        "visitCount" to currentCount + 1L,
                        "visitedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "title" to cleanTitle,
                        "url" to cleanUrl,
                        "visitCount" to 1L,
                        "visitedAt" to FieldValue.serverTimestamp(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteHistoryEntry(userId: String, historyId: String): Result<Unit> {
        val path = "users/$userId/history/$historyId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            require(historyId.isNotBlank())
            db.collection("users").document(uid).collection("history").document(historyId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun clearAllHistory(userId: String): Result<Unit> {
        val path = "users/$userId/history"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val colRef = db.collection("users").document(uid).collection("history")
            val docs = colRef.get().await()
            val batch = db.batch()
            docs.documents.forEach { batch.delete(it.reference) }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeShortcuts(userId: String): Flow<List<HomeShortcut>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val colRef = db.collection("users").document(uid).collection("shortcuts")
        emitAll(
            colRef.orderBy("sortOrder", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        HomeShortcut::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsError = unwrapFirestoreError(error)
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, colRef.path)
                    }
                    throw error
                }
        )
    }

    suspend fun addShortcut(userId: String, title: String, url: String, sortOrder: Long = 0L): Result<Unit> {
        val cleanUrl = url.trim().take(2048)
        val docId = "sc_${sanitizeDocId(cleanUrl)}"
        val path = "users/$userId/shortcuts/$docId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            require(cleanUrl.isNotBlank())
            val cleanTitle = title.trim().ifBlank { cleanUrl }.take(80)
            val docRef = db.collection("users").document(uid).collection("shortcuts").document(docId)
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "title" to cleanTitle,
                        "url" to cleanUrl,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "title" to cleanTitle,
                        "url" to cleanUrl,
                        "sortOrder" to sortOrder.coerceIn(0L, 1000L),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteShortcut(userId: String, shortcutId: String): Result<Unit> {
        val path = "users/$userId/shortcuts/$shortcutId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            require(shortcutId.isNotBlank())
            db.collection("users").document(uid).collection("shortcuts").document(shortcutId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
}
