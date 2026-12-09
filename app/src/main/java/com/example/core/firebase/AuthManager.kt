package com.example.core.firebase

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.OAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val AUTH_TAG = "Auth"

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Resolves the Google Services generated `default_web_client_id` string resource dynamically at
 * runtime so the project compiles cleanly even in CI environments where `app/google-services.json`
 * is not committed, while remaining identical at runtime whenever `google-services.json` is present.
 */
private fun resolveDefaultWebClientId(context: Context): String? {
    val resId = context.resources.getIdentifier(
        "default_web_client_id",
        "string",
        context.packageName
    )
    if (resId == 0) return null
    return runCatching { context.getString(resId) }
        .getOrNull()
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
}

private fun safeFirebaseAuth(context: Context): FirebaseAuth? = runCatching {
    if (FirebaseApp.getApps(context).isEmpty()) {
        FirebaseApp.initializeApp(context)
    }
    if (FirebaseApp.getApps(context).isNotEmpty()) Firebase.auth else null
}.getOrNull()

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        trySend(firebaseAuth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

/**
 * Silent background auto-sign-in using GetGoogleIdOption (one option per GetCredentialRequest),
 * also completing any pending Firebase OAuth redirect result if the Activity was recreated.
 */
fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    val auth = safeFirebaseAuth(context)
    if (auth == null) {
        onUnauthenticated()
        return
    }
    if (auth.currentUser != null) {
        onAuthSuccess()
        return
    }

    scope.launch {
        // Complete any pending Firebase Google OAuth web redirect if Activity was recreated
        val pendingTask = auth.pendingAuthResult
        if (pendingTask != null) {
            val completed = runCatching { pendingTask.await() }.isSuccess && auth.currentUser != null
            if (completed) {
                onAuthSuccess()
                return@launch
            }
        }

        val clientId = resolveDefaultWebClientId(context)
        if (clientId == null) {
            onUnauthenticated()
            return@launch
        }
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        try {
            val activityContext = context.findActivity() ?: context
            val credential = credentialManager.getCredential(activityContext, request).credential
            if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

private suspend fun signInWithGoogleOAuthProvider(
    activity: Activity,
    auth: FirebaseAuth
) {
    val provider = OAuthProvider.newBuilder("google.com")
        .setScopes(listOf("email", "profile"))
        .addCustomParameter("prompt", "select_account")
        .build()
    auth.startActivityForSignInWithProvider(activity, provider).await()
}

private fun isLikelyPlayServicesConfigCancel(
    e: GetCredentialCancellationException,
    elapsedMs: Long
): Boolean {
    val msg = e.message.orEmpty().lowercase()
    if (msg.contains("28444") ||
        msg.contains("developer") ||
        msg.contains("reauth") ||
        msg.contains("16]") ||
        msg.contains("cannot find") ||
        msg.contains("sha") ||
        msg.contains("not configured")
    ) {
        return true
    }
    // If Credential Manager returned instantly (< 1200ms), Play Services auto-aborted before
    // the user could interact with any account picker (common with SHA-1 mismatch or MIUI/HyperOS).
    return elapsedMs < 1200L
}

/**
 * Interactive Google Sign-In using Jetpack CredentialManager (`GetSignInWithGoogleOption`,
 * one option per `GetCredentialRequest`). If Play Services rejects Credential Manager (for example,
 * due to a CI debug keystore SHA-1 mismatch or OEM Play Services quirk), automatically falls back
 * to Firebase Auth's official Google OAuth2 provider (`google.com`) so the exact same Google/Firebase
 * account signs in reliably.
 */
fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {}
) {
    val auth = safeFirebaseAuth(context)
    if (auth == null) {
        onAuthError("Firebase is not initialized: add app/google-services.json before building the APK")
        return
    }
    val activity = context.findActivity()
    val clientId = resolveDefaultWebClientId(context)
    if (clientId == null) {
        if (activity != null) {
            onGoogleBrowserSignInClicked(context, onAuthSuccess, onAuthError, scope, onAuthCancelled)
        } else {
            onAuthError("Google Sign-In configuration missing: add app/google-services.json to enable Firebase Auth")
        }
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        val startedAt = System.currentTimeMillis()
        try {
            val activityContext = activity ?: context
            val credential = credentialManager.getCredential(activityContext, request).credential
            if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
                onAuthSuccess()
            } else {
                onAuthError("Unexpected credential type returned by Credential Manager")
            }
        } catch (e: GetCredentialCancellationException) {
            val elapsedMs = System.currentTimeMillis() - startedAt
            Log.w(AUTH_TAG, "CredentialManager cancelled after ${elapsedMs}ms: ${e.message}", e)
            if (activity != null && isLikelyPlayServicesConfigCancel(e, elapsedMs)) {
                Log.i(AUTH_TAG, "Falling back to Firebase Google OAuth provider (google.com)")
                try {
                    signInWithGoogleOAuthProvider(activity, auth)
                    onAuthSuccess()
                } catch (fallbackError: Exception) {
                    Log.e(AUTH_TAG, "Google OAuth fallback failed", fallbackError)
                    onAuthError(fallbackError.localizedMessage ?: e.localizedMessage ?: "Sign in failed")
                }
            } else {
                onAuthCancelled()
            }
        } catch (e: GetCredentialException) {
            Log.w(AUTH_TAG, "CredentialManager failed (${e::class.java.simpleName}): ${e.message}", e)
            if (activity != null) {
                try {
                    signInWithGoogleOAuthProvider(activity, auth)
                    onAuthSuccess()
                } catch (fallbackError: Exception) {
                    Log.e(AUTH_TAG, "Google OAuth fallback failed", fallbackError)
                    onAuthError(fallbackError.localizedMessage ?: e.localizedMessage ?: "Sign in failed")
                }
            } else {
                onAuthError(e.localizedMessage ?: "Sign in failed")
            }
        } catch (e: Exception) {
            Log.e(AUTH_TAG, "Google Sign-In failed", e)
            onAuthError(e.localizedMessage ?: "Sign in failed")
        }
    }
}

/**
 * Direct Firebase Google OAuth2 sign-in via Chrome Custom Tabs (`OAuthProvider("google.com")`).
 * Uses the exact same Google account & Firebase Auth UID without requiring a matching debug SHA-1
 * in Google Play Services Credential Manager.
 */
fun onGoogleBrowserSignInClicked(
    context: Context,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {}
) {
    val auth = safeFirebaseAuth(context)
    if (auth == null) {
        onAuthError("Firebase is not initialized: add app/google-services.json before building the APK")
        return
    }
    val activity = context.findActivity()
    if (activity == null) {
        onAuthError("Unable to open Google sign-in browser from this context")
        return
    }
    scope.launch {
        try {
            signInWithGoogleOAuthProvider(activity, auth)
            onAuthSuccess()
        } catch (e: Exception) {
            val msg = e.localizedMessage.orEmpty()
            if (msg.contains("canceled", ignoreCase = true) || msg.contains("cancelled", ignoreCase = true)) {
                onAuthCancelled()
            } else {
                Log.e(AUTH_TAG, "Google browser sign-in failed", e)
                onAuthError(msg.ifBlank { "Google browser sign-in failed" })
            }
        }
    }
}

/**
 * Sign-out wrapped in NonCancellable to ensure Credential Manager teardown completes safely.
 */
fun signOutUser(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(AUTH_TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                runCatching { Firebase.auth.signOut() }
                onSignOutComplete()
            }
        }
    }
}
