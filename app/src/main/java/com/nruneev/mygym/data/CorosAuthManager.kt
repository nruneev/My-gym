package com.nruneev.mygym.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * COROS OAuth client. Tokens and the temporary PKCE verifier are encrypted with
 * an Android Keystore AES-GCM key and never written to logs.
 */
object CorosAuthManager {
    private const val ISSUER = "https://mcpeu.coros.com"
    private const val REDIRECT_URI = "com.nruneev.mygym:/oauth2redirect"
    private const val PREFS = "coros_secure"
    private const val KEY_ALIAS = "rigeqy_coros_oauth_v1"
    private const val CLIENT_NAME = "Rigeqy Android"

    data class AuthStart(val authorizationUrl: String)

    suspend fun startLogin(context: Context): AuthStart = withContext(Dispatchers.IO) {
        val registration = postJson("$ISSUER/connect/register", JSONObject()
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
        save(context, "client_id", clientId)
        save(context, "pkce_verifier", verifier)
        save(context, "oauth_state", state)
        val query = listOf(
            "client_id" to clientId,
            "redirect_uri" to REDIRECT_URI,
            "response_type" to "code",
            "scope" to "openid offline_access mcp.tools",
            "code_challenge" to challenge,
            "code_challenge_method" to "S256",
            "state" to state
        ).joinToString("&") { (k, v) -> "${enc(k)}=${enc(v)}" }
        AuthStart("$ISSUER/oauth2/authorize?$query")
    }

    suspend fun handleCallback(context: Context, intent: Intent): Boolean = withContext(Dispatchers.IO) {
        val uri = intent.data ?: return@withContext false
        if (uri.scheme != "com.nruneev.mygym" || uri.host != null && uri.host != "oauth2redirect") return@withContext false
        val error = uri.getQueryParameter("error")
        if (error != null) {
            clearPending(context)
            throw IllegalStateException("COROS не завершил авторизацию: $error")
        }
        val returnedState = uri.getQueryParameter("state")
        require(returnedState == load(context, "oauth_state")) { "Не удалось проверить ответ авторизации COROS (state)." }
        val code = requireNotNull(uri.getQueryParameter("code")) { "COROS не вернул код авторизации." }
        val payload = postForm("$ISSUER/oauth2/token", mapOf(
            "grant_type" to "authorization_code",
            "client_id" to requireNotNull(load(context, "client_id")),
            "code" to code,
            "redirect_uri" to REDIRECT_URI,
            "code_verifier" to requireNotNull(load(context, "pkce_verifier"))
        ))
        require(payload.has("access_token") && payload.has("refresh_token")) { "COROS не вернул токены доступа." }
        save(context, "access_token", payload.getString("access_token"))
        save(context, "refresh_token", payload.getString("refresh_token"))
        save(context, "token_expiry", (System.currentTimeMillis() / 1000 + payload.optLong("expires_in", 2592000)).toString())
        clearPending(context)
        true
    }

    fun isConnected(context: Context): Boolean = !load(context, "refresh_token").isNullOrBlank()

    fun disconnect(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }

    private fun clearPending(context: Context) {
        listOf("client_id", "pkce_verifier", "oauth_state").forEach { remove(context, it) }
    }

    private fun randomVerifier(): String = Base64.encodeToString(
        ByteArray(32).also { SecureRandom().nextBytes(it) },
        Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP
    )

    private fun enc(value: String) = URLEncoder.encode(value, "UTF-8")

    private fun postJson(endpoint: String, body: JSONObject): JSONObject =
        request(endpoint, "application/json", body.toString().toByteArray())

    private fun postForm(endpoint: String, fields: Map<String, String>): JSONObject =
        request(endpoint, "application/x-www-form-urlencoded",
            fields.entries.joinToString("&") { "${enc(it.key)}=${enc(it.value)}" }.toByteArray())

    private fun request(endpoint: String, contentType: String, body: ByteArray): JSONObject {
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15000
            readTimeout = 20000
            doOutput = true
            setRequestProperty("Content-Type", contentType)
            setRequestProperty("Accept", "application/json")
        }
        return try {
            connection.outputStream.use { it.write(body) }
            val stream = if (connection.responseCode in 200..299) connection.inputStream else connection.errorStream
            val response = stream.bufferedReader().use { it.readText() }
            if (connection.responseCode !in 200..299) error("COROS вернул HTTP ${connection.responseCode}.")
            JSONObject(response)
        } finally {
            connection.disconnect()
        }
    }

    private fun secretKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(
            KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true).build())
        return generator.generateKey()
    }

    private fun save(context: Context, name: String, value: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, secretKey()) }
        val packed = cipher.iv + cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(name, Base64.encodeToString(packed, Base64.NO_WRAP)).apply()
    }

    private fun load(context: Context, name: String): String? {
        val encoded = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(name, null) ?: return null
        return runCatching {
            val packed = Base64.decode(encoded, Base64.NO_WRAP)
            val iv = packed.copyOfRange(0, 12)
            val encrypted = packed.copyOfRange(12, packed.size)
            Cipher.getInstance("AES/GCM/NoPadding").run {
                init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
                String(doFinal(encrypted), Charsets.UTF_8)
            }
        }.getOrNull()
    }

    private fun remove(context: Context, name: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(name).apply()
    }
}
