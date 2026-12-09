package com.example.ui.screens

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.i18n.LocalAppStrings
import com.example.core.model.GamingStation
import com.example.hardware.OAuthRedirectResult
import com.example.hardware.XboxHomeConsole
import com.example.hardware.XboxXHomeClient
import com.example.ui.theme.CrimsonStop
import com.example.ui.theme.CrimsonStopBg
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.EmeraldActiveBg
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.PlatformXboxGreen
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * In-app Microsoft OAuth2 sign-in & Xbox Home console selector dialog.
 * - Loads Microsoft's official `login.live.com/oauth20_authorize.srf` inside a host-allowlisted WebView.
 * - Verifies CSRF `state`, intercepts `code`, exchanges tokens automatically into encrypted AES-256-GCM vault.
 * - Lists the account's Xbox consoles (`v6/servers/home`) for 1-tap linking to the current GamingStation.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun XboxAuthAndConsoleDialog(
    station: GamingStation,
    isXboxSignedIn: Boolean,
    authInProgress: Boolean,
    authError: String?,
    homeConsoles: List<XboxHomeConsole>,
    onAuthCodeCaptured: (String) -> Unit,
    onRefreshConsoles: () -> Unit,
    onSelectConsole: (XboxHomeConsole) -> Unit,
    onSignOutXbox: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    var showLoginWebView by remember(isXboxSignedIn) { mutableStateOf(!isXboxSignedIn) }
    var oauthStateNonce by remember { mutableStateOf(XboxXHomeClient.generateOAuthStateNonce()) }
    var webError by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = ObsidianBackground,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.xboxAuthDialogTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${station.name} · XBOX",
                            style = MaterialTheme.typography.bodySmall,
                            color = PlatformXboxGreen
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("xbox_auth_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = strings.close,
                            tint = TextPrimary
                        )
                    }
                }

                // Security & Encryption Note
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SurfaceCard,
                    border = BorderStroke(1.dp, PlatformXboxGreen.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = PlatformXboxGreen,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = strings.xboxSecurityNotice,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }

                val displayError = authError ?: webError
                if (!displayError.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = CrimsonStopBg,
                        border = BorderStroke(1.dp, CrimsonStop.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = displayError,
                            style = MaterialTheme.typography.bodySmall,
                            color = CrimsonStop,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                if (authInProgress) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(color = PlatformXboxGreen)
                            Text(
                                text = "Microsoft OAuth → XBL → XSTS → xHome...",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                } else if (!isXboxSignedIn || showLoginWebView) {
                    val authUrl = remember(oauthStateNonce) {
                        XboxXHomeClient.buildOAuthAuthorizeUrl(oauthStateNonce)
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, SurfaceBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                WebView(ctx).apply {
                                    layoutParams = ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                    settings.javaScriptEnabled = true
                                    settings.domStorageEnabled = true
                                    settings.allowFileAccess = false
                                    settings.allowContentAccess = false
                                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                    webViewClient = object : WebViewClient() {
                                        private fun inspectUrl(url: String): Boolean {
                                            when (val res = XboxXHomeClient.extractOAuthCodeFromRedirect(url, oauthStateNonce)) {
                                                is OAuthRedirectResult.CodeReceived -> {
                                                    webError = null
                                                    showLoginWebView = false
                                                    onAuthCodeCaptured(res.code)
                                                    return true
                                                }
                                                is OAuthRedirectResult.Error -> {
                                                    webError = res.message
                                                    return true
                                                }
                                                OAuthRedirectResult.NotRedirect -> Unit
                                            }
                                            // Block any navigation outside Microsoft's official HTTPS auth hosts
                                            return !XboxXHomeClient.isAllowedMicrosoftAuthUrl(url)
                                        }

                                        override fun shouldOverrideUrlLoading(
                                            view: WebView?,
                                            request: WebResourceRequest?
                                        ): Boolean {
                                            val target = request?.url?.toString().orEmpty()
                                            return inspectUrl(target)
                                        }

                                        override fun onPageFinished(view: WebView?, url: String?) {
                                            if (!url.isNullOrBlank()) {
                                                inspectUrl(url)
                                            }
                                        }
                                    }
                                    loadUrl(authUrl)
                                }
                            },
                            onRelease = { wv ->
                                wv.stopLoading()
                                wv.destroy()
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("xbox_oauth_webview")
                        )
                    }
                } else {
                    // Signed-in console picker
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onRefreshConsoles,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, PlatformXboxGreen.copy(alpha = 0.7f)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = EmeraldActiveBg,
                                    contentColor = PlatformXboxGreen
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("xbox_refresh_consoles_button")
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.xboxRefreshConsoles, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }

                            OutlinedButton(
                                onClick = {
                                    runCatching { CookieManager.getInstance().removeAllCookies(null) }
                                    oauthStateNonce = XboxXHomeClient.generateOAuthStateNonce()
                                    onSignOutXbox()
                                    showLoginWebView = true
                                },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, CrimsonStop.copy(alpha = 0.6f)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = CrimsonStopBg,
                                    contentColor = CrimsonStop
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("xbox_sign_out_button")
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Logout,
                                    contentDescription = strings.xboxSignOutMicrosoft,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        Text(
                            text = strings.xboxSelectConsoleHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )

                        if (homeConsoles.isEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = SurfaceCard,
                                border = BorderStroke(1.dp, SurfaceBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = strings.xboxNoConsolesFound,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        } else {
                            homeConsoles.forEach { console ->
                                val alreadyLinked = station.xboxLiveId.equals(console.serverId, ignoreCase = true)
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (alreadyLinked) EmeraldActiveBg else SurfaceCard,
                                    border = BorderStroke(
                                        1.dp,
                                        if (alreadyLinked) PlatformXboxGreen else SurfaceBorder
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            modifier = Modifier.weight(1f),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (alreadyLinked) Icons.Default.CheckCircle else Icons.Default.SportsEsports,
                                                contentDescription = null,
                                                tint = PlatformXboxGreen,
                                                modifier = Modifier.size(24.dp)
                                            )
                                            Column {
                                                Text(
                                                    text = console.deviceName.ifBlank { console.consoleType },
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = TextPrimary
                                                )
                                                Text(
                                                    text = "${console.consoleType} · ${console.powerState}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = TextSecondary
                                                )
                                                Text(
                                                    text = console.serverId,
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = EmeraldActive
                                                )
                                            }
                                        }

                                        Button(
                                            onClick = { onSelectConsole(console) },
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = PlatformXboxGreen,
                                                contentColor = Color(0xFF042219)
                                            ),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("xbox_link_console_${console.serverId}")
                                        ) {
                                            Text(
                                                text = strings.xboxLinkThisStation,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
