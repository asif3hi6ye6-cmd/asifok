package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.repository.AiBrowserRepository
import com.example.data.repository.BrowserFirestoreRepository
import com.example.data.repository.DownloadRepository
import com.example.firebase.attemptAutoSignIn
import com.example.firebase.configureAppCheck
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BrowserScreen
import com.example.ui.theme.NextaBrowserTheme
import com.example.ui.viewmodel.BrowserViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    private var incomingUrlState by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI or ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        extractIncomingUrl(intent)?.let { incomingUrlState = it }

        setContent {
            NextaAppRoot(
                pendingIncomingUrl = incomingUrlState,
                onConsumeIncomingUrl = { incomingUrlState = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractIncomingUrl(intent)?.let { incomingUrlState = it }
    }

    private fun extractIncomingUrl(intent: Intent?): String? {
        if (intent?.action == Intent.ACTION_VIEW) {
            return intent.dataString?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
        }
        return null
    }
}

@Composable
fun NextaAppRoot(
    pendingIncomingUrl: String?,
    onConsumeIncomingUrl: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var currentUser by remember { mutableStateOf<FirebaseUser?>(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        if (Firebase.auth.currentUser == null) {
            val credentialManager = CredentialManager.create(context)
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = { currentUser = Firebase.auth.currentUser },
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    val user = currentUser
    if (user == null) {
        NextaBrowserTheme {
            AuthScreen(
                onAuthSuccess = { currentUser = Firebase.auth.currentUser }
            )
        }
    } else {
        val uid = user.uid
        val displayName = user.displayName
        val userInitial = (displayName?.firstOrNull() ?: user.email?.firstOrNull() ?: 'N')
            .uppercaseChar().toString()

        key(uid) {
            val browserViewModel: BrowserViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        BrowserViewModel(
                            context = app,
                            currentUserId = uid,
                            userDisplayName = displayName,
                            firestoreRepo = BrowserFirestoreRepository(db),
                            downloadRepo = DownloadRepository(app),
                            aiRepo = AiBrowserRepository()
                        )
                    }
                }
            )

            LaunchedEffect(pendingIncomingUrl) {
                val url = pendingIncomingUrl
                if (!url.isNullOrBlank()) {
                    browserViewModel.createNewTab(isIncognito = false, initialUrl = url)
                    onConsumeIncomingUrl()
                }
            }

            BrowserScreen(
                viewModel = browserViewModel,
                userEmail = user.email,
                userInitial = userInitial
            )
        }
    }
}
