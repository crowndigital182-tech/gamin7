package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.i18n.LocalAppStrings
import com.example.core.model.GamingStation
import com.example.hardware.ChiakiNativeBridge
import com.example.hardware.PsnAccountIdCodec
import com.example.hardware.PsnAuthClient
import com.example.hardware.PsnRedirectResult
import com.example.ui.theme.CrimsonStop
import com.example.ui.theme.CrimsonStopBg
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.EmeraldActiveBg
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.NeonVioletBright
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.PlatformPs5Blue
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * PlayStation 4 / 5 Remote Play Pairing Dialog with 1-tap Sony PSN Account ID Auto-Fetch:
 * - Step 1: Sign in with PlayStation (in-app HTTPS WebView OR external Chrome fallback + paste redirect URL)
 *           to automatically retrieve the 8-byte little-endian Base64 PSN Account ID.
 * - Step 2: Enter the 8-digit PIN from PS5/PS4 Settings -> System -> Remote Play -> Link Device
 *           and pair directly over local Wi-Fi via `libchiaki`.
 */
@Composable
fun PlayStationPairingDialog(
    station: GamingStation,
    pairingInProgress: Boolean,
    psnLookupInProgress: Boolean,
    pairingError: String?,
    onFetchPsnAccountId: (authCode: String, onResolved: (accountIdBase64: String, onlineId: String) -> Unit) -> Unit,
    onRegisterWithPin: (psnAccountIdBase64: String, pin8Digits: String) -> Unit,
    onSaveManualKeys: (psnAccountId: String, psnCredential: String, rpKey: String) -> Unit,
    onClearError: () -> Unit,
    onOpenSetupGuide: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val nativeLoaded = ChiakiNativeBridge.isNativeLibraryLoaded

    var psnAccountId by remember(station.id) { mutableStateOf(station.psnAccountId) }
    var psnOnlineId by remember(station.id) { mutableStateOf("") }
    var pin8Digits by remember(station.id) { mutableStateOf("") }
    var psnCredential by remember(station.id) { mutableStateOf(station.psnCredential) }
    var rpKey by remember(station.id) { mutableStateOf(station.rpKey) }

    var showSonyWebView by remember { mutableStateOf(false) }
    var showBrowserFallback by remember { mutableStateOf(false) }
    var pastedRedirectUrl by remember { mutableStateOf("") }
    var showAdvancedKeys by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    val normalizedAccountId = remember(psnAccountId) {
        PsnAccountIdCodec.normalizeToBase64(psnAccountId)
    }
    val accountIdValid = psnAccountId.isBlank() || normalizedAccountId != null
    val displayError = localError ?: pairingError

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceCard,
        titleContentColor = TextPrimary,
        textContentColor = TextPrimary,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "${strings.pairConsoleTitle} · ${station.name}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${station.platform} @ ${station.ipAddress.ifBlank { "IP --" }}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = PlatformPs5Blue
                    )
                }
                IconButton(
                    onClick = onOpenSetupGuide,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("pairing_open_setup_guide_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                        contentDescription = strings.setupGuideAction,
                        tint = NeonVioletBright
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 500.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!displayError.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = CrimsonStopBg,
                        border = BorderStroke(1.dp, CrimsonStop.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = displayError,
                            style = MaterialTheme.typography.bodySmall,
                            color = CrimsonStop,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                // STEP 1: PSN Account ID (Auto-fetch via Sony OAuth OR manual/decimal)
                Text(
                    text = strings.psnStepOneTitle,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )

                Button(
                    onClick = {
                        localError = null
                        onClearError()
                        showSonyWebView = true
                    },
                    enabled = !psnLookupInProgress && !pairingInProgress,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PlatformPs5Blue,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("pairing_psn_oauth_button")
                ) {
                    if (psnLookupInProgress) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.psnFetchingAccountId, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    } else {
                        Icon(Icons.Default.Person, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = strings.psnAutoFetchButton,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Quick 1-tap helper links (FlipScreen without password + PyroSoft backup)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(PSN_FLIPSCREEN_URL))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                context.startActivity(intent)
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, EmeraldActive.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("pairing_open_flipscreen_button")
                    ) {
                        Text(
                            text = if (strings.isArabic) "FlipScreen (بلا باسورد)" else "FlipScreen (Sans MDP)",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = EmeraldActive,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(PSN_PYROSOFT_URL))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                context.startActivity(intent)
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, PlatformPs5Blue.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("pairing_open_pyrosoft_button")
                    ) {
                        Text(
                            text = "PyroSoft ID",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = PlatformPs5Blue,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // External browser fallback toggle (useful if Sony blocks embedded WebView)
                OutlinedButton(
                    onClick = {
                        localError = null
                        onClearError()
                        showBrowserFallback = !showBrowserFallback
                        if (showBrowserFallback) {
                            val state = PsnAuthClient.generateOAuthStateNonce()
                            val url = PsnAuthClient.buildAuthorizeUrl(state)
                            runCatching {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                context.startActivity(intent)
                            }
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, SurfaceBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("pairing_psn_browser_fallback_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.OpenInBrowser,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = strings.psnOpenInBrowserFallback,
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (showBrowserFallback) {
                    OutlinedTextField(
                        value = pastedRedirectUrl,
                        onValueChange = { raw ->
                            pastedRedirectUrl = raw
                            when (val parsed = PsnAuthClient.extractCodeFromRedirect(raw, expectedState = null)) {
                                is PsnRedirectResult.CodeReceived -> {
                                    localError = null
                                    onFetchPsnAccountId(parsed.code) { resolvedB64, onlineId ->
                                        psnAccountId = resolvedB64
                                        psnOnlineId = onlineId
                                        pastedRedirectUrl = ""
                                        showBrowserFallback = false
                                    }
                                }
                                is PsnRedirectResult.Error -> {
                                    localError = parsed.message
                                }
                                PsnRedirectResult.NotRedirect -> Unit
                            }
                        },
                        label = { Text(strings.psnPasteRedirectLabel) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pairing_psn_redirect_paste_input")
                    )
                }

                if (normalizedAccountId != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = EmeraldActiveBg,
                        border = BorderStroke(1.dp, EmeraldActive.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = EmeraldActive,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = buildString {
                                    append(strings.psnAccountIdReadyBadge)
                                    if (psnOnlineId.isNotBlank()) append(" ($psnOnlineId)")
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldActive
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = psnAccountId,
                    onValueChange = {
                        psnAccountId = it.take(64)
                        localError = null
                    },
                    label = { Text(strings.psnAccountIdLabel) },
                    isError = !accountIdValid,
                    supportingText = if (!accountIdValid) {
                        { Text("Base64 (8 bytes) or numeric PSN ID", color = CrimsonStop) }
                    } else null,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pairing_psn_account_id_input")
                )

                HorizontalDivider(color = SurfaceBorder)

                // STEP 2: 8-digit PIN from PS5 / PS4 screen
                Text(
                    text = strings.psnStepTwoTitle,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )

                Text(
                    text = strings.pairingPinHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )

                if (nativeLoaded) {
                    OutlinedTextField(
                        value = pin8Digits,
                        onValueChange = {
                            pin8Digits = it.filter(Char::isDigit).take(8)
                            localError = null
                        },
                        label = { Text(strings.pairingPinLabel) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pairing_pin_input")
                    )

                    Button(
                        onClick = {
                            val b64 = normalizedAccountId
                            if (b64 == null) {
                                localError = "PSN Account ID required"
                                return@Button
                            }
                            localError = null
                            onClearError()
                            onRegisterWithPin(b64, pin8Digits)
                        },
                        enabled = !pairingInProgress &&
                            !psnLookupInProgress &&
                            pin8Digits.length == 8 &&
                            normalizedAccountId != null &&
                            station.ipAddress.isNotBlank(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldActive,
                            contentColor = Color(0xFF042219)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("pairing_register_pin_button")
                    ) {
                        if (pairingInProgress) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = Color(0xFF042219)
                            )
                        } else {
                            Icon(Icons.Default.Key, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.pairConsoleAction, fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ObsidianElevated,
                        border = BorderStroke(1.dp, SurfaceBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = strings.nativeEnginePendingDesc,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                // Collapsible Advanced Manual Keys
                TextButton(
                    onClick = { showAdvancedKeys = !showAdvancedKeys },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = strings.psnAdvancedKeysToggle,
                        style = MaterialTheme.typography.labelMedium,
                        color = NeonVioletBright
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = if (showAdvancedKeys) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = NeonVioletBright
                    )
                }

                if (showAdvancedKeys) {
                    OutlinedTextField(
                        value = psnCredential,
                        onValueChange = { psnCredential = it.take(128) },
                        label = { Text(strings.psnCredentialLabel) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pairing_regist_key_input")
                    )

                    OutlinedTextField(
                        value = rpKey,
                        onValueChange = { rpKey = it.take(64) },
                        label = { Text(strings.rpKeyLabel) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pairing_rp_key_input")
                    )
                }
            }
        },
        confirmButton = {
            if (showAdvancedKeys || !nativeLoaded || (psnCredential.isNotBlank() && rpKey.isNotBlank())) {
                Button(
                    onClick = {
                        val b64 = normalizedAccountId ?: psnAccountId.trim()
                        onSaveManualKeys(b64, psnCredential, rpKey)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonViolet),
                    modifier = Modifier.testTag("pairing_save_keys_button")
                ) {
                    Text(strings.save)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.close, color = TextSecondary)
            }
        }
    )

    if (showSonyWebView) {
        PlayStationOAuthWebViewDialog(
            onCodeCaptured = { code ->
                showSonyWebView = false
                onFetchPsnAccountId(code) { resolvedB64, onlineId ->
                    psnAccountId = resolvedB64
                    psnOnlineId = onlineId
                }
            },
            onError = { err ->
                localError = err
                showSonyWebView = false
            },
            onDismiss = { showSonyWebView = false }
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun PlayStationOAuthWebViewDialog(
    onCodeCaptured: (String) -> Unit,
    onError: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val oauthState = remember { PsnAuthClient.generateOAuthStateNonce() }
    val authUrl = remember(oauthState) { PsnAuthClient.buildAuthorizeUrl(oauthState) }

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
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = strings.psnAutoFetchButton,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("psn_oauth_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = strings.close,
                            tint = TextPrimary
                        )
                    }
                }

                Box(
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
                                CookieManager.getInstance().setAcceptCookie(true)
                                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                webViewClient = object : WebViewClient() {
                                    private fun handleUrl(url: String): Boolean {
                                        when (val res = PsnAuthClient.extractCodeFromRedirect(url, oauthState)) {
                                            is PsnRedirectResult.CodeReceived -> {
                                                onCodeCaptured(res.code)
                                                return true
                                            }
                                            is PsnRedirectResult.Error -> {
                                                onError(res.message)
                                                return true
                                            }
                                            PsnRedirectResult.NotRedirect -> Unit
                                        }
                                        return !PsnAuthClient.isAllowedSonyAuthUrl(url)
                                    }

                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): Boolean {
                                        val targetUrl = request?.url?.toString() ?: return false
                                        return handleUrl(targetUrl)
                                    }

                                    @Deprecated("Deprecated in Java")
                                    override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
                                        val targetUrl = url ?: return false
                                        return handleUrl(targetUrl)
                                    }
                                }
                                loadUrl(authUrl)
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}
