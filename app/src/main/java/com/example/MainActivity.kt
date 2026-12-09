package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.firebase.authStateFlow
import com.example.core.firebase.signOutUser
import com.example.core.i18n.AppLanguage
import com.example.core.i18n.ArabicStrings
import com.example.core.i18n.FrenchStrings
import com.example.core.i18n.LocalAppStrings
import com.example.data.repository.LocalLoungeRepository
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CrownGamingApp
import com.example.ui.theme.CrownGamingTheme
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.flowOf

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            CrownGamingTheme {
                AppRoot()
            }
        }
    }
}

@Composable
private fun AppRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var preAuthLanguage by remember { mutableStateOf(AppLanguage.ARABIC) }
    var showOptionalCloudAuth by remember { mutableStateOf(false) }

    // Safely resolve FirebaseAuth if google-services.json is bundled; never crashes if absent.
    val firebaseAuth = remember(context) {
        runCatching {
            if (FirebaseApp.getApps(context).isEmpty()) {
                FirebaseApp.initializeApp(context)
            }
            if (FirebaseApp.getApps(context).isNotEmpty()) {
                Firebase.auth
            } else {
                null
            }
        }.getOrNull()
    }

    val authFlow = remember(firebaseAuth) {
        firebaseAuth?.authStateFlow() ?: flowOf(null)
    }
    val currentUser by authFlow.collectAsStateWithLifecycle(initialValue = firebaseAuth?.currentUser)
    val credentialManager = remember(context) { CredentialManager.create(context) }

    // Open Crown Gaming directly on startup (no login wall).
    // Only show optional Google Cloud Sync screen if explicitly opened from Admin Settings.
    if (showOptionalCloudAuth && firebaseAuth != null && currentUser == null) {
        val strings = if (preAuthLanguage == AppLanguage.FRENCH) FrenchStrings else ArabicStrings
        CompositionLocalProvider(
            LocalAppStrings provides strings,
            LocalLayoutDirection provides preAuthLanguage.layoutDirection
        ) {
            AuthScreen(
                language = preAuthLanguage,
                onToggleLanguage = {
                    preAuthLanguage = if (preAuthLanguage == AppLanguage.ARABIC) {
                        AppLanguage.FRENCH
                    } else {
                        AppLanguage.ARABIC
                    }
                },
                onAuthSuccess = { showOptionalCloudAuth = false },
                onClose = { showOptionalCloudAuth = false }
            )
        }
        return
    }

    val signedInUser = currentUser
    val isCloudMode = signedInUser != null
    val activeUserId = signedInUser?.uid ?: LocalLoungeRepository.LOCAL_USER_ID

    key(activeUserId, isCloudMode) {
        CrownGamingApp(
            currentUserId = activeUserId,
            userEmail = signedInUser?.email,
            isCloudMode = isCloudMode,
            canUseCloudSync = firebaseAuth != null,
            onOpenCloudSignIn = {
                if (firebaseAuth != null) {
                    showOptionalCloudAuth = true
                }
            },
            onSignOut = {
                signOutUser(credentialManager = credentialManager, scope = scope)
            }
        )
    }
}
