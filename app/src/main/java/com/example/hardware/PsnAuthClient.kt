package com.example.hardware

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.TimeUnit

data class PsnAccountInfo(
    val accountIdBase64: String,
    val numericAccountId: String,
    val onlineId: String = ""
)

sealed class PsnRedirectResult {
    data object NotRedirect : PsnRedirectResult()
    data class CodeReceived(val code: String) : PsnRedirectResult()
    data class Error(val message: String) : PsnRedirectResult()
}

/**
 * Sony PlayStation Network OAuth2 helper matching chiaki-ng's official Remote Play account-ID flow:
 * 1. User signs in on Sony's official `ca.account.sony.com/api/authz/v3/oauth/authorize` page.
 * 2. Redirect to `https://remoteplay.dl.playstation.net/remoteplay/redirect?code=...` is intercepted
 *    (or pasted from an external browser if Sony's WebView bot protection triggers).
 * 3. Authorization `code` is exchanged at `ca.account.sony.com/api/authz/v3/oauth/token` with
 *    `token_format=jwt`, extracting the 64-bit numeric `user_id` / `accountId` and converting it
 *    to the exact 8-byte little-endian Base64 string required by `libchiaki`.
 */
class PsnAuthClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()
) {
    suspend fun exchangeAuthCodeForAccountId(authCode: String): Result<PsnAccountInfo> =
        withContext(Dispatchers.IO) {
            val cleanCode = authCode.trim()
            if (cleanCode.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Missing PlayStation authorization code"))
            }

            try {
                val formBody = FormBody.Builder()
                    .add("grant_type", "authorization_code")
                    .add("code", cleanCode)
                    .add("redirect_uri", REDIRECT_URI)
                    .add("token_format", "jwt")
                    .build()

                val basicHeader = "Basic " + Base64Compat.encode(
                    "$REMOTE_PLAY_CLIENT_ID:$REMOTE_PLAY_CLIENT_SECRET".toByteArray(Charsets.UTF_8)
                )

                val tokenReq = Request.Builder()
                    .url(TOKEN_ENDPOINT)
                    .header("Authorization", basicHeader)
                    .header("Accept", "application/json")
                    .header("User-Agent", USER_AGENT)
                    .post(formBody)
                    .build()

                val (accessToken, idToken) = httpClient.newCall(tokenReq).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        val errDesc = runCatching {
                            JSONObject(bodyStr).optString("error_description")
                                .ifBlank { JSONObject(bodyStr).optString("error") }
                        }.getOrNull().orEmpty()
                        return@withContext Result.failure(
                            IllegalStateException(
                                errDesc.ifBlank { "Sony OAuth token error (HTTP ${resp.code})" }
                            )
                        )
                    }
                    val json = JSONObject(bodyStr)
                    json.optString("access_token") to json.optString("id_token")
                }

                // 1) Try reading numeric user_id directly from Sony JWT id_token or access_token
                val fromIdToken = extractUserIdFromJwt(idToken)
                val fromAccessToken = if (fromIdToken == null) extractUserIdFromJwt(accessToken) else null
                val jwtPair = fromIdToken ?: fromAccessToken

                if (jwtPair != null) {
                    val b64 = PsnAccountIdCodec.encodeDecimalAccountIdToBase64(jwtPair.first)
                    if (b64 != null) {
                        return@withContext Result.success(
                            PsnAccountInfo(
                                accountIdBase64 = b64,
                                numericAccountId = jwtPair.first,
                                onlineId = jwtPair.second
                            )
                        )
                    }
                }

                // 2) Fallback: fetch accountId from Sony PSN User Profile API using Bearer token
                if (accessToken.isNotBlank()) {
                    val profile = fetchProfileAccountId(accessToken)
                    if (profile != null) {
                        val b64 = PsnAccountIdCodec.encodeDecimalAccountIdToBase64(profile.first)
                        if (b64 != null) {
                            return@withContext Result.success(
                                PsnAccountInfo(
                                    accountIdBase64 = b64,
                                    numericAccountId = profile.first,
                                    onlineId = profile.second
                                )
                            )
                        }
                    }
                }

                Result.failure(
                    IllegalStateException("Signed in to Sony, but could not read PSN Account ID from token/profile")
                )
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private fun fetchProfileAccountId(accessToken: String): Pair<String, String>? {
        val urls = listOf(
            "https://us-prof.np.community.playstation.net/userProfile/v1/users/me/profile2?fields=accountId,onlineId",
            "https://m.np.playstation.com/api/userProfile/v1/internal/users/me/profiles"
        )
        for (url in urls) {
            try {
                val req = Request.Builder()
                    .url(url)
                    .header("Authorization", "Bearer $accessToken")
                    .header("Accept", "application/json")
                    .header("User-Agent", USER_AGENT)
                    .get()
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val body = resp.body?.string().orEmpty()
                    val json = JSONObject(body)
                    val profileObj = json.optJSONObject("profile") ?: json
                    val accountId = profileObj.optString("accountId")
                        .ifBlank { profileObj.optString("account_id") }
                        .ifBlank { profileObj.optString("user_id") }
                    val onlineId = profileObj.optString("onlineId")
                        .ifBlank { profileObj.optString("online_id") }
                    if (accountId.isNotBlank() && accountId.all(Char::isDigit)) {
                        return accountId to onlineId
                    }
                }
            } catch (_: Exception) {
            }
        }
        return null
    }

    companion object {
        // Public Sony PlayStation Remote Play OAuth2 client used by chiaki-ng (AGPL-3.0)
        private const val REMOTE_PLAY_CLIENT_ID = "85498cee-27d7-4a6c-8c27-ce811471cd80"
        private const val REMOTE_PLAY_CLIENT_SECRET = "OlYwWrHyYnLvRSWX"
        const val REDIRECT_URI = "https://remoteplay.dl.playstation.net/remoteplay/redirect"
        private const val AUTHORIZE_ENDPOINT = "https://ca.account.sony.com/api/authz/v3/oauth/authorize"
        private const val TOKEN_ENDPOINT = "https://ca.account.sony.com/api/authz/v3/oauth/token"
        private const val SCOPE = "psn:clientapp referenceDataService:country.read"
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

        private val ALLOWED_AUTH_SUFFIXES = listOf(
            "sony.com",
            "playstation.com",
            "playstation.net",
            "sonyentertainmentnetwork.com",
            "arkoselabs.com",
            "funcaptcha.com",
            "hcaptcha.com",
            "recaptcha.net",
            "gstatic.com",
            "cloudfront.net"
        )

        fun generateOAuthStateNonce(): String {
            val bytes = ByteArray(16)
            SecureRandom().nextBytes(bytes)
            return bytes.joinToString("") { "%02x".format(it) }
        }

        fun buildAuthorizeUrl(stateNonce: String): String {
            fun enc(v: String) = URLEncoder.encode(v, "UTF-8")
            return "$AUTHORIZE_ENDPOINT" +
                "?access_type=offline" +
                "&client_id=${enc(REMOTE_PLAY_CLIENT_ID)}" +
                "&redirect_uri=${enc(REDIRECT_URI)}" +
                "&response_type=code" +
                "&scope=${enc(SCOPE)}" +
                "&state=${enc(stateNonce)}"
        }

        /**
         * Strict HTTPS allowlist for the embedded Sony PSN OAuth WebView.
         */
        fun isAllowedSonyAuthUrl(url: String): Boolean {
            return try {
                val uri = URI(url)
                if (!uri.scheme.equals("https", ignoreCase = true)) return false
                val host = uri.host?.lowercase(Locale.US) ?: return false
                ALLOWED_AUTH_SUFFIXES.any { suffix ->
                    host == suffix || host.endsWith(".$suffix")
                }
            } catch (_: Exception) {
                false
            }
        }

        /**
         * Parses Sony's OAuth redirect URL (`https://remoteplay.dl.playstation.net/remoteplay/redirect?code=...`).
         * When `expectedState` is non-null, validates the CSRF `state` parameter.
         */
        fun extractCodeFromRedirect(
            url: String,
            expectedState: String? = null
        ): PsnRedirectResult {
            val trimmed = url.trim()
            if (!trimmed.startsWith(REDIRECT_URI, ignoreCase = true)) {
                return PsnRedirectResult.NotRedirect
            }
            val query = trimmed.substringAfter('?', "")
            if (query.isBlank()) {
                return PsnRedirectResult.Error("Redirect URL does not contain an authorization code")
            }
            val params = parseQueryParams(query)
            val err = params["error_description"] ?: params["error"]
            if (!err.isNullOrBlank()) {
                return PsnRedirectResult.Error(err)
            }
            val state = params["state"]
            if (!expectedState.isNullOrBlank() && state != expectedState) {
                return PsnRedirectResult.Error("OAuth state mismatch; please try signing in again")
            }
            val code = params["code"]
            return if (!code.isNullOrBlank()) {
                PsnRedirectResult.CodeReceived(code)
            } else {
                PsnRedirectResult.Error("Missing authorization code in Sony redirect URL")
            }
        }

        /**
         * Decodes the payload segment of a Sony JWT token to extract `user_id` / `account_id` + `online_id`.
         */
        internal fun extractUserIdFromJwt(jwt: String): Pair<String, String>? {
            val parts = jwt.trim().split('.')
            if (parts.size < 2) return null
            val payloadBytes = Base64Compat.decode(parts[1]) ?: return null
            return try {
                val json = JSONObject(String(payloadBytes, Charsets.UTF_8))
                val userId = json.optString("user_id")
                    .ifBlank { json.optString("account_id") }
                    .ifBlank { json.optString("accountId") }
                val onlineId = json.optString("online_id")
                    .ifBlank { json.optString("onlineId") }
                if (userId.isNotBlank() && userId.all(Char::isDigit)) {
                    userId to onlineId
                } else {
                    null
                }
            } catch (_: Exception) {
                null
            }
        }

        private fun parseQueryParams(query: String): Map<String, String> {
            val map = LinkedHashMap<String, String>()
            query.split('&').forEach { pair ->
                if (pair.isBlank()) return@forEach
                val idx = pair.indexOf('=')
                if (idx > 0) {
                    val k = URLDecoder.decode(pair.substring(0, idx), "UTF-8")
                    val v = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                    map[k] = v
                }
            }
            return map
        }
    }
}
