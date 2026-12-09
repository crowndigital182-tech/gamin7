package com.example.hardware

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.SecureRandom
import java.util.concurrent.TimeUnit

data class XboxHomeConsole(
    val serverId: String,
    val deviceName: String,
    val consoleType: String,
    val powerState: String,
    val outOfHomeWarning: Boolean
)

data class XboxXHomeSessionResult(
    val ok: Boolean,
    val sessionPath: String = "",
    val detail: String = ""
)

data class XboxXHomeSessionState(
    val state: String, // Provisioning, WaitingForResources, ReadyToConnect, Failed
    val errorCode: String = "",
    val errorMessage: String = ""
)

data class XboxSdpAnswer(
    val sdp: String,
    val sdpType: String = "answer",
    val status: String = ""
)

data class XboxIceCandidateDto(
    val candidate: String,
    val sdpMid: String = "0",
    val sdpMLineIndex: Int = 0
)

data class MsOAuthTokenResponse(
    val accessToken: String,
    val refreshToken: String,
    val expiresInSec: Long,
    val userId: String = ""
)

sealed interface OAuthRedirectResult {
    data object NotRedirect : OAuthRedirectResult
    data class CodeReceived(val code: String) : OAuthRedirectResult
    data class Error(val message: String) : OAuthRedirectResult
}

/**
 * Xbox Remote Play (`xHome`) OAuth2 authentication and WebRTC signaling client targeting
 * Microsoft's official xHome gateway (`xhome.gssv-play-prod.xboxlive.com`).
 *
 * Strictly connects to the user's local/home Xbox console via xHome — never opens
 * Game Pass Cloud Gaming (`xbox.com/play`) or external apps.
 */
class XboxXHomeClient {
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()

    /**
     * Exchanges an authorization code captured from Microsoft's official OAuth2 redirect
     * into MS OAuth tokens -> XBL -> XSTS (`http://gssv.xboxlive.com/`) -> xHome `gsToken`.
     */
    suspend fun authenticateWithAuthCode(authCode: String): Result<StoredXboxAuth> {
        val msTokens = exchangeAuthCodeForMsTokens(authCode).getOrElse { return Result.failure(it) }
        return buildXHomeAuthFromMsTokens(msTokens)
    }

    /**
     * Silently refreshes an expired xHome `gsToken` using the AES-256-GCM stored refresh token.
     */
    suspend fun authenticateWithRefreshToken(refreshToken: String): Result<StoredXboxAuth> {
        val msTokens = refreshMsTokens(refreshToken).getOrElse { return Result.failure(it) }
        return buildXHomeAuthFromMsTokens(msTokens)
    }

    private suspend fun buildXHomeAuthFromMsTokens(msTokens: MsOAuthTokenResponse): Result<StoredXboxAuth> {
        val (xblToken, userHash) = exchangeMsAccessTokenForXbl(msTokens.accessToken)
            .getOrElse { return Result.failure(it) }
        val xstsToken = exchangeXblForXstsGssv(xblToken)
            .getOrElse { return Result.failure(it) }
        val (gsToken, gsDurationSec) = loginXHomeWithDuration(xstsToken)
            .getOrElse { return Result.failure(it) }

        val effectiveTtlSec = minOf(
            msTokens.expiresInSec.coerceAtLeast(300L),
            gsDurationSec.coerceAtLeast(300L)
        )
        return Result.success(
            StoredXboxAuth(
                refreshToken = msTokens.refreshToken,
                msAccessToken = msTokens.accessToken,
                xblToken = xblToken,
                userHash = userHash,
                xstsGssvToken = xstsToken,
                xHomeGsToken = gsToken,
                expiresAtEpochMs = System.currentTimeMillis() + effectiveTtlSec * 1000L,
                accountLabel = msTokens.userId.ifBlank { userHash.take(10) }
            )
        )
    }

    suspend fun exchangeAuthCodeForMsTokens(code: String): Result<MsOAuthTokenResponse> =
        withContext(Dispatchers.IO) {
            val trimmed = code.trim()
            if (trimmed.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Microsoft OAuth code is required"))
            }
            try {
                val form = FormBody.Builder()
                    .add("grant_type", "authorization_code")
                    .add("client_id", XBOX_OAUTH_CLIENT_ID)
                    .add("redirect_uri", XBOX_OAUTH_REDIRECT_URI)
                    .add("scope", XBOX_OAUTH_SCOPE)
                    .add("code", trimmed)
                    .build()

                val req = Request.Builder()
                    .url(MS_OAUTH_TOKEN_URL)
                    .header("Accept", "application/json")
                    .post(form)
                    .build()

                httpClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(
                            IllegalStateException("Microsoft OAuth token HTTP ${resp.code}")
                        )
                    }
                    parseMsTokenResponse(raw)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun refreshMsTokens(refreshToken: String): Result<MsOAuthTokenResponse> =
        withContext(Dispatchers.IO) {
            val trimmed = refreshToken.trim()
            if (trimmed.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Microsoft refresh token is required"))
            }
            try {
                val form = FormBody.Builder()
                    .add("grant_type", "refresh_token")
                    .add("client_id", XBOX_OAUTH_CLIENT_ID)
                    .add("scope", XBOX_OAUTH_SCOPE)
                    .add("refresh_token", trimmed)
                    .build()

                val req = Request.Builder()
                    .url(MS_OAUTH_TOKEN_URL)
                    .header("Accept", "application/json")
                    .post(form)
                    .build()

                httpClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(
                            IllegalStateException("Microsoft token refresh HTTP ${resp.code}")
                        )
                    }
                    parseMsTokenResponse(raw, fallbackRefreshToken = trimmed)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    /**
     * Step 1: Exchange a Microsoft Live OAuth2 access token for an Xbox Live (XBL) user token.
     * Supports both `MBI_SSL` (raw/t= ticket) and `Xboxlive.signin` (`d=` ticket) automatically.
     */
    suspend fun exchangeMsAccessTokenForXbl(msAccessToken: String): Result<Pair<String, String>> =
        withContext(Dispatchers.IO) {
            val token = msAccessToken.trim()
            if (token.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Microsoft OAuth2 access token is required"))
            }
            val ticketVariants = listOf(token, "d=$token", "t=$token")
            var lastError: Throwable = IllegalStateException("XBL auth failed")
            for (rpsTicket in ticketVariants) {
                val attempt = requestXblWithTicket(rpsTicket)
                if (attempt.isSuccess) return@withContext attempt
                lastError = attempt.exceptionOrNull() ?: lastError
            }
            Result.failure(lastError)
        }

    private fun requestXblWithTicket(rpsTicket: String): Result<Pair<String, String>> {
        return try {
            val payload = JSONObject().apply {
                put("RelyingParty", "http://auth.xboxlive.com")
                put("TokenType", "JWT")
                put(
                    "Properties",
                    JSONObject().apply {
                        put("AuthMethod", "RPS")
                        put("SiteName", "user.auth.xboxlive.com")
                        put("RpsTicket", rpsTicket)
                    }
                )
            }.toString()

            val req = Request.Builder()
                .url(XBL_AUTH_URL)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .header("x-xbl-contract-version", "1")
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .build()

            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return Result.failure(IllegalStateException("XBL auth HTTP ${resp.code}"))
                }
                val json = JSONObject(raw)
                val xblToken = json.optString("Token")
                val uhs = json.optJSONObject("DisplayClaims")
                    ?.optJSONArray("xui")
                    ?.optJSONObject(0)
                    ?.optString("uhs")
                    .orEmpty()
                if (xblToken.isBlank() || uhs.isBlank()) {
                    Result.failure(IllegalStateException("XBL response missing Token or userHash"))
                } else {
                    Result.success(xblToken to uhs)
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Step 2: Exchange an XBL user token for an XSTS token scoped to Xbox Streaming (`http://gssv.xboxlive.com/`).
     */
    suspend fun exchangeXblForXstsGssv(xblToken: String): Result<String> = withContext(Dispatchers.IO) {
        if (xblToken.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("XBL token is required"))
        }
        try {
            val payload = JSONObject().apply {
                put("RelyingParty", "http://gssv.xboxlive.com/")
                put("TokenType", "JWT")
                put(
                    "Properties",
                    JSONObject().apply {
                        put("SandboxId", "RETAIL")
                        put("UserTokens", JSONArray().put(xblToken))
                    }
                )
            }.toString()

            val req = Request.Builder()
                .url(XSTS_AUTH_URL)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .header("x-xbl-contract-version", "1")
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .build()

            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("XSTS auth HTTP ${resp.code}"))
                }
                val xstsToken = JSONObject(raw).optString("Token")
                if (xstsToken.isBlank()) {
                    Result.failure(IllegalStateException("XSTS response missing Token"))
                } else {
                    Result.success(xstsToken)
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Step 3: Exchange XSTS GSSV token for an xHome Streaming Token (`gsToken`).
     */
    suspend fun loginXHome(xstsGssvToken: String): Result<String> =
        loginXHomeWithDuration(xstsGssvToken).map { it.first }

    private suspend fun loginXHomeWithDuration(xstsGssvToken: String): Result<Pair<String, Long>> =
        withContext(Dispatchers.IO) {
            if (xstsGssvToken.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("XSTS GSSV token is required"))
            }
            try {
                val payload = JSONObject().apply {
                    put("token", xstsGssvToken)
                    put("offeringId", "xhome")
                }.toString()

                val req = Request.Builder()
                    .url("$XHOME_BASE_URL/v2/login/user")
                    .header("Content-Type", "application/json")
                    .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                    .build()

                httpClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(IllegalStateException("xHome login HTTP ${resp.code}"))
                    }
                    val json = JSONObject(raw)
                    val gsToken = json.optString("gsToken")
                    val durationSec = json.optLong("durationInSeconds", 3600L)
                    if (gsToken.isBlank()) {
                        Result.failure(IllegalStateException("xHome login missing gsToken"))
                    } else {
                        Result.success(gsToken to durationSec)
                    }
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun fetchHomeConsoles(gsToken: String): Result<List<XboxHomeConsole>> = withContext(Dispatchers.IO) {
        val token = gsToken.trim()
        if (token.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Xbox xHome gsToken is required"))
        }
        try {
            val req = Request.Builder()
                .url("$XHOME_BASE_URL/v6/servers/home?mr=50")
                .header("Authorization", "Bearer $token")
                .header("Accept", "application/json")
                .get()
                .build()

            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("xHome consoles HTTP ${resp.code}")
                    )
                }
                Result.success(parseHomeConsolesJson(raw))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun startHomeSession(gsToken: String, serverId: String): XboxXHomeSessionResult =
        withContext(Dispatchers.IO) {
            val token = gsToken.trim()
            if (token.isBlank() || serverId.isBlank()) {
                return@withContext XboxXHomeSessionResult(
                    ok = false,
                    detail = "Both gsToken and Xbox serverId are required"
                )
            }
            try {
                val payload = JSONObject().apply {
                    put("titleId", "")
                    put("systemUpdateGroup", "")
                    put("clientSessionId", "")
                    put(
                        "settings",
                        JSONObject().apply {
                            put("nanoVersion", "V3;WebrtcTransport.dll")
                            put("enableTextToSpeech", false)
                            put("highContrast", 0)
                            put("locale", "en-US")
                            put("useIceConnection", false)
                            put("timezoneOffsetMinutes", 60)
                            put("sdkType", "web")
                            put("osName", "android")
                        }
                    )
                    put("serverId", serverId.trim())
                    put("fallbackRegionNames", JSONArray())
                }.toString()

                val req = Request.Builder()
                    .url("$XHOME_BASE_URL/v5/sessions/home/play")
                    .header("Authorization", "Bearer $token")
                    .header("Content-Type", "application/json; charset=utf-8")
                    .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                    .build()

                httpClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext XboxXHomeSessionResult(
                            ok = false,
                            detail = "xHome play HTTP ${resp.code}"
                        )
                    }
                    val json = JSONObject(raw)
                    XboxXHomeSessionResult(
                        ok = true,
                        sessionPath = json.optString("sessionPath"),
                        detail = "xHome session initialized"
                    )
                }
            } catch (e: Exception) {
                XboxXHomeSessionResult(ok = false, detail = e.localizedMessage ?: "xHome request error")
            }
        }

    suspend fun pollSessionState(gsToken: String, sessionPath: String): Result<XboxXHomeSessionState> =
        withContext(Dispatchers.IO) {
            if (gsToken.isBlank() || sessionPath.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("gsToken and sessionPath required"))
            }
            try {
                val cleanPath = sessionPath.trimStart('/')
                val req = Request.Builder()
                    .url("$XHOME_BASE_URL/$cleanPath/state")
                    .header("Authorization", "Bearer ${gsToken.trim()}")
                    .header("Accept", "application/json")
                    .get()
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(IllegalStateException("xHome state HTTP ${resp.code}"))
                    }
                    Result.success(parseSessionStateJson(raw))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun submitSdpOffer(gsToken: String, sessionPath: String, sdpOffer: String): Result<String> =
        withContext(Dispatchers.IO) {
            if (gsToken.isBlank() || sessionPath.isBlank() || sdpOffer.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("gsToken, sessionPath, and sdpOffer required"))
            }
            try {
                val cleanPath = sessionPath.trimStart('/')
                val payload = JSONObject().apply {
                    put("messageType", "offer")
                    put("sdp", sdpOffer)
                    put("configuration", JSONObject().apply {
                        put("chatConfiguration", JSONObject().apply {
                            put("bytesPerSample", 2)
                            put("expectedClipDurationMs", 20)
                            put("format", JSONObject().apply {
                                put("codec", "opus")
                                put("container", "webm")
                            })
                            put("numChannels", 1)
                            put("sampleFrequencyHz", 24000)
                        })
                        put("chat", JSONObject().apply { put("minVersion", 1); put("maxVersion", 1) })
                        put("control", JSONObject().apply { put("minVersion", 1); put("maxVersion", 3) })
                        put("input", JSONObject().apply { put("minVersion", 1); put("maxVersion", 8) })
                        put("message", JSONObject().apply { put("minVersion", 1); put("maxVersion", 1) })
                    })
                }.toString()

                val req = Request.Builder()
                    .url("$XHOME_BASE_URL/$cleanPath/sdp")
                    .header("Authorization", "Bearer ${gsToken.trim()}")
                    .header("Content-Type", "application/json; charset=utf-8")
                    .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                    .build()

                httpClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        Result.failure(IllegalStateException("xHome SDP POST HTTP ${resp.code}"))
                    } else {
                        Result.success(raw)
                    }
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    /**
     * Polls `GET /{sessionPath}/sdp` until the Xbox console publishes its WebRTC SDP Answer.
     * Returns `Result.success(null)` while the gateway responds 204 / empty exchangeResponse.
     */
    suspend fun pollSdpAnswer(gsToken: String, sessionPath: String): Result<XboxSdpAnswer?> =
        withContext(Dispatchers.IO) {
            if (gsToken.isBlank() || sessionPath.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("gsToken and sessionPath required"))
            }
            try {
                val cleanPath = sessionPath.trimStart('/')
                val req = Request.Builder()
                    .url("$XHOME_BASE_URL/$cleanPath/sdp")
                    .header("Authorization", "Bearer ${gsToken.trim()}")
                    .header("Accept", "application/json")
                    .get()
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.code == 204) return@withContext Result.success(null)
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(IllegalStateException("xHome SDP GET HTTP ${resp.code}"))
                    }
                    if (raw.isBlank()) return@withContext Result.success(null)
                    Result.success(parseSdpAnswerJson(raw))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    /**
     * Sends local WebRTC ICE candidates (or `"a=end-of-candidates"`) to `POST /{sessionPath}/ice`.
     */
    suspend fun submitIceCandidate(
        gsToken: String,
        sessionPath: String,
        candidate: XboxIceCandidateDto?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (gsToken.isBlank() || sessionPath.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("gsToken and sessionPath required"))
        }
        try {
            val cleanPath = sessionPath.trimStart('/')
            val candidateField = if (candidate == null) {
                "a=end-of-candidates"
            } else {
                JSONObject().apply {
                    put("candidate", candidate.candidate)
                    put("sdpMid", candidate.sdpMid)
                    put("sdpMLineIndex", candidate.sdpMLineIndex)
                }.toString()
            }
            val payload = JSONObject().apply {
                put("messageType", "iceCandidate")
                put("candidate", candidateField)
            }.toString()

            val req = Request.Builder()
                .url("$XHOME_BASE_URL/$cleanPath/ice")
                .header("Authorization", "Bearer ${gsToken.trim()}")
                .header("Content-Type", "application/json; charset=utf-8")
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    Result.failure(IllegalStateException("xHome ICE POST HTTP ${resp.code}"))
                } else {
                    Result.success(Unit)
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Polls `GET /{sessionPath}/ice` for remote WebRTC ICE candidates from the Xbox console.
     */
    suspend fun pollIceCandidates(gsToken: String, sessionPath: String): Result<List<XboxIceCandidateDto>> =
        withContext(Dispatchers.IO) {
            if (gsToken.isBlank() || sessionPath.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("gsToken and sessionPath required"))
            }
            try {
                val cleanPath = sessionPath.trimStart('/')
                val req = Request.Builder()
                    .url("$XHOME_BASE_URL/$cleanPath/ice")
                    .header("Authorization", "Bearer ${gsToken.trim()}")
                    .header("Accept", "application/json")
                    .get()
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.code == 204) return@withContext Result.success(emptyList())
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(IllegalStateException("xHome ICE GET HTTP ${resp.code}"))
                    }
                    if (raw.isBlank()) return@withContext Result.success(emptyList())
                    Result.success(parseIceCandidatesJson(raw))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun stopHomeSession(gsToken: String, sessionPath: String): Boolean = withContext(Dispatchers.IO) {
        if (gsToken.isBlank() || sessionPath.isBlank()) return@withContext false
        try {
            val cleanPath = sessionPath.trimStart('/')
            val req = Request.Builder()
                .url("$XHOME_BASE_URL/$cleanPath")
                .header("Authorization", "Bearer ${gsToken.trim()}")
                .delete()
                .build()
            httpClient.newCall(req).execute().use { it.isSuccessful }
        } catch (_: Exception) {
            false
        }
    }

    companion object {
        const val isWebRtcMediaTransportAvailable: Boolean = true

        // Public Microsoft Xbox native OAuth2 client ID (no client secret; user authenticates on Microsoft's official page)
        const val XBOX_OAUTH_CLIENT_ID = "000000004c12ae6f"
        const val XBOX_OAUTH_REDIRECT_URI = "https://login.live.com/oauth20_desktop.srf"
        const val XBOX_OAUTH_SCOPE = "service::user.auth.xboxlive.com::MBI_SSL"

        private const val MS_OAUTH_AUTH_URL = "https://login.live.com/oauth20_authorize.srf"
        private const val MS_OAUTH_TOKEN_URL = "https://login.live.com/oauth20_token.srf"
        private const val XBL_AUTH_URL = "https://user.auth.xboxlive.com/user/authenticate"
        private const val XSTS_AUTH_URL = "https://xsts.auth.xboxlive.com/xsts/authorize"
        private const val XHOME_BASE_URL = "https://xhome.gssv-play-prod.xboxlive.com"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        private val ALLOWED_AUTH_HOST_SUFFIXES = listOf(
            "login.live.com",
            "account.live.com",
            "login.microsoftonline.com",
            "login.microsoft.com",
            "microsoftonline.com",
            "live.com",
            "msauth.net",
            "msftauth.net",
            "xboxlive.com"
        )

        fun generateOAuthStateNonce(): String {
            val bytes = ByteArray(18)
            SecureRandom().nextBytes(bytes)
            return Base64Compat.encode(bytes)
                .replace('+', '-')
                .replace('/', '_')
                .trimEnd('=')
        }

        fun buildOAuthAuthorizeUrl(state: String): String {
            val encRedirect = URLEncoder.encode(XBOX_OAUTH_REDIRECT_URI, "UTF-8")
            val encScope = URLEncoder.encode(XBOX_OAUTH_SCOPE, "UTF-8")
            val encState = URLEncoder.encode(state, "UTF-8")
            return "$MS_OAUTH_AUTH_URL?client_id=$XBOX_OAUTH_CLIENT_ID" +
                "&redirect_uri=$encRedirect" +
                "&response_type=code" +
                "&scope=$encScope" +
                "&display=touch" +
                "&state=$encState"
        }

        /**
         * Strictly allowlists HTTPS Microsoft authentication hosts for the in-app OAuth WebView,
         * preventing navigation to untrusted domains or dangerous schemes (`javascript:`, `file:`).
         */
        fun isAllowedMicrosoftAuthUrl(rawUrl: String): Boolean {
            return try {
                val uri = URI(rawUrl)
                if (!uri.scheme.equals("https", ignoreCase = true)) return false
                val host = uri.host?.lowercase() ?: return false
                ALLOWED_AUTH_HOST_SUFFIXES.any { allowed ->
                    host == allowed || host.endsWith(".$allowed")
                }
            } catch (_: Exception) {
                false
            }
        }

        /**
         * Extracts the OAuth2 authorization `code` from Microsoft's desktop redirect URL
         * and validates the CSRF `state` nonce.
         */
        fun extractOAuthCodeFromRedirect(url: String, expectedState: String): OAuthRedirectResult {
            val uri = try {
                URI(url)
            } catch (_: Exception) {
                return OAuthRedirectResult.NotRedirect
            }
            if (!uri.scheme.equals("https", ignoreCase = true)) return OAuthRedirectResult.NotRedirect
            if (!uri.host.equals("login.live.com", ignoreCase = true)) return OAuthRedirectResult.NotRedirect
            if (uri.path?.equals("/oauth20_desktop.srf", ignoreCase = true) != true) {
                return OAuthRedirectResult.NotRedirect
            }

            val query = uri.rawQuery.orEmpty()
            val params = parseQueryParams(query)
            val err = params["error_description"] ?: params["error"]
            if (!err.isNullOrBlank()) {
                return OAuthRedirectResult.Error(err)
            }
            val code = params["code"].orEmpty()
            if (code.isBlank()) {
                return OAuthRedirectResult.NotRedirect
            }
            val returnedState = params["state"].orEmpty()
            if (expectedState.isNotBlank() && returnedState.isNotBlank() && returnedState != expectedState) {
                return OAuthRedirectResult.Error("OAuth state verification mismatch")
            }
            return OAuthRedirectResult.CodeReceived(code)
        }

        private fun parseQueryParams(rawQuery: String): Map<String, String> {
            if (rawQuery.isBlank()) return emptyMap()
            return buildMap {
                rawQuery.split("&").forEach { pair ->
                    val idx = pair.indexOf('=')
                    if (idx > 0) {
                        val k = URLDecoder.decode(pair.substring(0, idx), "UTF-8")
                        val v = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                        put(k, v)
                    }
                }
            }
        }

        private fun parseMsTokenResponse(
            raw: String,
            fallbackRefreshToken: String = ""
        ): Result<MsOAuthTokenResponse> {
            return try {
                val json = JSONObject(raw)
                val access = json.optString("access_token")
                val refresh = json.optString("refresh_token").ifBlank { fallbackRefreshToken }
                val expiresIn = json.optLong("expires_in", 3600L)
                val userId = json.optString("user_id")
                if (access.isBlank()) {
                    Result.failure(IllegalStateException("Microsoft OAuth response missing access_token"))
                } else {
                    Result.success(
                        MsOAuthTokenResponse(
                            accessToken = access,
                            refreshToken = refresh,
                            expiresInSec = expiresIn,
                            userId = userId
                        )
                    )
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

        fun parseHomeConsolesJson(raw: String): List<XboxHomeConsole> {
            return try {
                val root = JSONObject(raw)
                val results: JSONArray = root.optJSONArray("results") ?: JSONArray()
                buildList {
                    for (i in 0 until results.length()) {
                        val obj = results.optJSONObject(i) ?: continue
                        add(
                            XboxHomeConsole(
                                serverId = obj.optString("serverId"),
                                deviceName = obj.optString("deviceName"),
                                consoleType = obj.optString("consoleType"),
                                powerState = obj.optString("powerState"),
                                outOfHomeWarning = obj.optBoolean("outOfHomeWarning", false)
                            )
                        )
                    }
                }
            } catch (_: RuntimeException) {
                val objectBlocks = Regex("\\{[^{}]*\"serverId\"[^{}]*\\}").findAll(raw)
                objectBlocks.map { match ->
                    val block = match.value
                    XboxHomeConsole(
                        serverId = extractJsonString(block, "serverId"),
                        deviceName = extractJsonString(block, "deviceName"),
                        consoleType = extractJsonString(block, "consoleType"),
                        powerState = extractJsonString(block, "powerState"),
                        outOfHomeWarning = extractJsonBool(block, "outOfHomeWarning")
                    )
                }.toList()
            }
        }

        fun parseSessionStateJson(raw: String): XboxXHomeSessionState {
            return try {
                val json = JSONObject(raw)
                val err = json.optJSONObject("errorDetails")
                XboxXHomeSessionState(
                    state = json.optString("state", "Unknown"),
                    errorCode = err?.optString("code").orEmpty(),
                    errorMessage = err?.optString("message").orEmpty()
                )
            } catch (_: RuntimeException) {
                XboxXHomeSessionState(
                    state = extractJsonString(raw, "state").ifBlank { "Unknown" },
                    errorCode = extractJsonString(raw, "code"),
                    errorMessage = extractJsonString(raw, "message")
                )
            }
        }

        /**
         * Parses `GET /{sessionPath}/sdp` response where Microsoft wraps the SDP payload inside
         * `exchangeResponse` (a stringified JSON object containing `sdp`, `sdpType`, `status`).
         */
        fun parseSdpAnswerJson(raw: String): XboxSdpAnswer? {
            return try {
                val root = JSONObject(raw)
                val exchangeStr = root.optString("exchangeResponse")
                val inner = if (exchangeStr.isNotBlank()) JSONObject(exchangeStr) else root
                val sdp = inner.optString("sdp")
                if (sdp.isBlank()) return null
                XboxSdpAnswer(
                    sdp = sdp,
                    sdpType = inner.optString("sdpType", "answer").ifBlank { "answer" },
                    status = inner.optString("status")
                )
            } catch (_: RuntimeException) {
                // Pure JVM unit-test fallback when android.jar's org.json is stubbed
                val unescaped = raw.replace("\\\"", "\"").replace("\\r\\n", "\r\n").replace("\\n", "\n")
                val sdp = extractJsonString(unescaped, "sdp")
                if (sdp.isBlank()) null else XboxSdpAnswer(
                    sdp = sdp,
                    sdpType = extractJsonString(unescaped, "sdpType").ifBlank { "answer" },
                    status = extractJsonString(unescaped, "status")
                )
            }
        }

        /**
         * Parses `GET /{sessionPath}/ice` response where Microsoft wraps an array of remote ICE
         * candidates inside `exchangeResponse`.
         */
        fun parseIceCandidatesJson(raw: String): List<XboxIceCandidateDto> {
            return try {
                val root = JSONObject(raw)
                val exchangeStr = root.optString("exchangeResponse")
                val arr = when {
                    exchangeStr.isNotBlank() -> JSONArray(exchangeStr)
                    root.has("candidates") -> root.optJSONArray("candidates") ?: JSONArray()
                    else -> JSONArray()
                }
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val cand = obj.optString("candidate")
                        if (cand.isBlank() || cand == "a=end-of-candidates") continue
                        add(
                            XboxIceCandidateDto(
                                candidate = cand,
                                sdpMid = obj.optString("sdpMid", "0").ifBlank { "0" },
                                sdpMLineIndex = obj.optInt("sdpMLineIndex", 0)
                            )
                        )
                    }
                }
            } catch (_: RuntimeException) {
                val unescaped = raw.replace("\\\"", "\"")
                val blocks = Regex("\\{[^{}]*\"candidate\"[^{}]*\\}").findAll(unescaped)
                blocks.mapNotNull { match ->
                    val block = match.value
                    val cand = extractJsonString(block, "candidate")
                    if (cand.isBlank() || cand == "a=end-of-candidates") null
                    else XboxIceCandidateDto(
                        candidate = cand,
                        sdpMid = extractJsonString(block, "sdpMid").ifBlank { "0" },
                        sdpMLineIndex = extractJsonInt(block, "sdpMLineIndex")
                    )
                }.toList()
            }
        }

        private fun extractJsonString(raw: String, key: String): String =
            Regex("\"$key\"\\s*:\\s*\"([^\"]*)\"").find(raw)?.groupValues?.getOrNull(1).orEmpty()

        private fun extractJsonBool(raw: String, key: String): Boolean =
            Regex("\"$key\"\\s*:\\s*(true|false)").find(raw)?.groupValues?.getOrNull(1)?.toBoolean() ?: false

        private fun extractJsonInt(raw: String, key: String): Int =
            Regex("\"$key\"\\s*:\\s*(-?\\d+)").find(raw)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
    }
}
