package com.nruneev.mygym.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.UnknownHostException
import java.io.IOException
import java.net.URLEncoder
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** COROS OAuth device-login flow. Secrets are encrypted with Android Keystore. */
object CorosAuthManager {
    private var issuer = "https://mcp.coros.com"
    private var mcpUrl = "https://mcp.coros.com/mcp"
    // COROS DCR currently expects a loopback redirect; the CLI login-session flow
    // completes the OAuth exchange in-app without requiring a local HTTP server.
    private const val REDIRECT_URI = "http://127.0.0.1:43123/callback"
    private const val PREFS = "coros_secure"
    private const val KEY_ALIAS = "rigeqy_coros_oauth_v1"
    private const val CLIENT_NAME = "Rigeqy Android"

    data class AuthStart(val authorizationUrl: String)

    suspend fun startLogin(context: Context): AuthStart = withContext(Dispatchers.IO) {
        // Resolve the account region using COROS official OpenID gateway discovery.
        val discovery = request("https://mcp.coros.com/.well-known/openid-configuration", "application/json", ByteArray(0), "GET")
        issuer = discovery.optString("issuer").takeIf { it.startsWith("https://") } ?: "https://mcp.coros.com"
        mcpUrl = "${issuer}/mcp"
        save(context, "issuer", issuer)
        val registration = postJson("$issuer/connect/register", JSONObject()
            .put("client_name", CLIENT_NAME)
            .put("redirect_uris", org.json.JSONArray().put(REDIRECT_URI))
            .put("grant_types", org.json.JSONArray().put("authorization_code").put("refresh_token"))
            .put("response_types", org.json.JSONArray().put("code"))
            .put("scope", "openid offline_access mcp.tools")
            .put("token_endpoint_auth_method", "none"))
        val clientId = registration.getString("client_id")
        val verifier = randomVerifier()
        val challenge = Base64.encodeToString(
            MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()),
            Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP
        )
        val state = randomVerifier()
        val authorizeUrl = "${issuer}/oauth2/authorize?" + listOf(
            "client_id" to clientId, "redirect_uri" to REDIRECT_URI,
            "response_type" to "code", "scope" to "openid offline_access mcp.tools",
            "code_challenge" to challenge, "code_challenge_method" to "S256",
            "resource" to mcpUrl, "state" to state
        ).joinToString("&") { "${enc(it.first)}=${enc(it.second)}" }
        val session = postJson("${issuer}/api/v1/cli/login-sessions", JSONObject().put("clientId", clientId))
        save(context, "client_id", clientId)
        save(context, "pkce_verifier", verifier)
        save(context, "oauth_state", state)
        save(context, "authorize_url", authorizeUrl)
        save(context, "session_id", session.getString("sessionId"))
        save(context, "poll_token", session.getString("pollToken"))
        AuthStart(session.getString("loginUrl"))
    }

    suspend fun finishLogin(context: Context) = withContext(Dispatchers.IO) {
        val sessionId = requireNotNull(load(context, "session_id")) { "Не найдена сессия COROS. Начни подключение заново." }
        val pollToken = requireNotNull(load(context, "poll_token"))
        val deadline = System.currentTimeMillis() + 5 * 60 * 1000
        var ticket: String? = null
        var lastNetworkError: IOException? = null
        while (System.currentTimeMillis() < deadline) {
            val response = try {
                request("${issuer}/api/v1/cli/login-sessions/$sessionId/claim", "application/json", ByteArray(0), "POST", mapOf("X-Poll-Token" to pollToken))
            } catch (e: UnknownHostException) {
                lastNetworkError = e
                delay(5000)
                continue
            } catch (e: IOException) {
                lastNetworkError = e
                delay(5000)
                continue
            }
            when (response.optString("status")) {
                "authorized" -> { ticket = response.getString("loginTicket"); break }
                "pending" -> delay(2500)
                "failed", "expired", "claimed" -> error("COROS: ${response.optString("errorCode", response.optString("status"))}")
                else -> error("Неожиданный ответ COROS при проверке авторизации.")
            }
        }
        val loginTicket = ticket ?: if (lastNetworkError != null) {
            error("Не удалось связаться с сервером COROS (${issuer}). Проверь подключение к интернету и попробуй ещё раз.")
        } else error("Время ожидания авторизации COROS истекло. Попробуй ещё раз.")
        val authorizeUrl = requireNotNull(load(context, "authorize_url")) + "&login_ticket=" + enc(loginTicket)
        val callback = getRedirect(authorizeUrl)
        val uri = Uri.parse(callback)
        require(uri.getQueryParameter("state") == load(context, "oauth_state")) { "Не удалось проверить ответ авторизации COROS (state)." }
        val code = requireNotNull(uri.getQueryParameter("code")) { "COROS не вернул код авторизации." }
        val payload = postForm("${issuer}/oauth2/token", mapOf(
            "grant_type" to "authorization_code", "client_id" to requireNotNull(load(context, "client_id")),
            "code" to code, "redirect_uri" to REDIRECT_URI,
            "code_verifier" to requireNotNull(load(context, "pkce_verifier"))
        ))
        require(payload.has("access_token") && payload.has("refresh_token")) { "COROS не вернул токены доступа." }
        save(context, "access_token", payload.getString("access_token"))
        save(context, "refresh_token", payload.getString("refresh_token"))
        save(context, "token_expiry", (System.currentTimeMillis() / 1000 + payload.optLong("expires_in", 3600)).toString())
        clearPending(context)
    }


    suspend fun validAccessToken(context: Context): String = withContext(Dispatchers.IO) {
        issuer = load(context, "issuer") ?: issuer
        mcpUrl = "${issuer}/mcp"
        val expiry = load(context, "token_expiry")?.toLongOrNull() ?: 0L
        val now = System.currentTimeMillis() / 1000
        if (expiry > now + 60) return@withContext requireNotNull(load(context, "access_token"))
        val refresh = requireNotNull(load(context, "refresh_token")) { "Аккаунт COROS не подключён." }
        val payload = postForm("${issuer}/oauth2/token", mapOf(
            "grant_type" to "refresh_token",
            "client_id" to requireNotNull(load(context, "client_id")) { "Не найден OAuth client_id. Переподключи COROS." },
            "refresh_token" to refresh
        ))
        save(context, "access_token", payload.getString("access_token"))
        payload.optString("refresh_token").takeIf { it.isNotBlank() }?.let { save(context, "refresh_token", it) }
        save(context, "token_expiry", (now + payload.optLong("expires_in", 3600)).toString())
        payload.getString("access_token")
    }

    suspend fun listTools(context: Context): JSONObject = withContext(Dispatchers.IO) {
        callMcp(context, JSONObject().put("jsonrpc", "2.0").put("id", 3).put("method", "tools/list").put("params", JSONObject()))
    }

    suspend fun callTool(context: Context, tool: String, arguments: JSONObject): JSONObject = withContext(Dispatchers.IO) {
        val result = callMcp(context, JSONObject().put("jsonrpc", "2.0").put("id", 2).put("method", "tools/call")
            .put("params", JSONObject().put("name", tool).put("arguments", arguments)))
        if (result.optBoolean("isError")) {
            val details = result.optJSONArray("content")?.let { items ->
                (0 until items.length()).mapNotNull { items.optJSONObject(it)?.optString("text") }
                    .filter { it.isNotBlank() }.joinToString("\\n")
            }.orEmpty()
            error("COROS MCP tool $tool завершился с ошибкой: ${details.ifBlank { result.toString() }.take(700)}")
        }
        result
    }

    private suspend fun callMcp(context: Context, call: JSONObject): JSONObject {
        val token = validAccessToken(context)
        val headers = mapOf("Authorization" to "Bearer ${token}", "Accept" to "application/json, text/event-stream")
        val initialize = JSONObject().put("jsonrpc", "2.0").put("id", 1).put("method", "initialize")
            .put("params", JSONObject().put("protocolVersion", "2025-06-18").put("capabilities", JSONObject())
                .put("clientInfo", JSONObject().put("name", "Rigeqy").put("version", "1.0.0")))
        request(mcpUrl, "application/json", initialize.toString().toByteArray(), headers = headers)
        val response = request(mcpUrl, "application/json", call.toString().toByteArray(), headers = headers)
        return response.optJSONObject("result") ?: error(response.optJSONObject("error")?.optString("message") ?: "COROS MCP не вернул результат.")
    }

    fun isConnected(context: Context): Boolean = !load(context, "refresh_token").isNullOrBlank()
    fun disconnect(context: Context) { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply() }
    private fun clearPending(context: Context) {
        listOf("pkce_verifier", "oauth_state", "authorize_url", "session_id", "poll_token").forEach { remove(context, it) }
    }
    private fun randomVerifier() = Base64.encodeToString(ByteArray(32).also { SecureRandom().nextBytes(it) }, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    private fun enc(value: String) = URLEncoder.encode(value, "UTF-8")
    private fun postJson(endpoint: String, body: JSONObject) = request(endpoint, "application/json", body.toString().toByteArray())
    private fun postForm(endpoint: String, fields: Map<String, String>) = request(endpoint, "application/x-www-form-urlencoded", fields.entries.joinToString("&") { "${enc(it.key)}=${enc(it.value)}" }.toByteArray())

    private fun getRedirect(endpoint: String): String {
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"; instanceFollowRedirects = false; connectTimeout = 15000; readTimeout = 20000
        }
        return try {
            val code = connection.responseCode
            val location = connection.getHeaderField("Location")
            require(code in 300..399 && !location.isNullOrBlank()) { "COROS не вернул адрес завершения OAuth (HTTP $code)." }
            location
        } finally { connection.disconnect() }
    }

    private fun request(endpoint: String, contentType: String, body: ByteArray, method: String = "POST", headers: Map<String, String> = emptyMap()): JSONObject {
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = method; connectTimeout = 15000; readTimeout = 20000
            setRequestProperty("Accept", "application/json, text/event-stream")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
            if (body.isNotEmpty()) { doOutput = true; setRequestProperty("Content-Type", contentType) }
        }
        return try {
            if (body.isNotEmpty()) connection.outputStream.use { it.write(body) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) error("COROS вернул HTTP $code: ${response.take(500)}")
            if (response.isBlank()) JSONObject()
            else if (connection.contentType?.contains("text/event-stream", ignoreCase = true) == true) {
                val data = response.lineSequence().filter { it.startsWith("data:") }.joinToString("\n") { it.removePrefix("data:").trim() }
                JSONObject(data)
            } else JSONObject(response)
        } finally { connection.disconnect() }
    }

    private fun secretKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true).build())
        return generator.generateKey()
    }
    private fun save(context: Context, name: String, value: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, secretKey()) }
        val packed = cipher.iv + cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(name, Base64.encodeToString(packed, Base64.NO_WRAP)).apply()
    }
    private fun load(context: Context, name: String): String? {
        val encoded = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(name, null) ?: return null
        return runCatching {
            val packed = Base64.decode(encoded, Base64.NO_WRAP)
            val iv = packed.copyOfRange(0, 12); val encrypted = packed.copyOfRange(12, packed.size)
            Cipher.getInstance("AES/GCM/NoPadding").run { init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv)); String(doFinal(encrypted), Charsets.UTF_8) }
        }.getOrNull()
    }
    private fun remove(context: Context, name: String) { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(name).apply() }
}
