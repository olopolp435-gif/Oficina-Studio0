package com.example.mcp

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap

/** OAuth 2.1 authorization-code provider for MCP public clients. */
class McpOAuthProvider(private val security: McpSecurityStore, context: Context) {
    data class AuthorizationRequest(
        val clientId: String, val clientName: String, val redirectUri: String,
        val state: String, val codeChallenge: String, val resource: String
    )
    private data class Client(val name: String, val redirects: Set<String>)
    private data class Code(val clientId: String, val redirectUri: String, val challenge: String, val resource: String, val expiresAt: Long)
    private data class Access(val resource: String, val expiresAt: Long)
    private data class Refresh(val clientId: String, val resource: String, val expiresAt: Long)

    private val random = SecureRandom()
    private val clients = ConcurrentHashMap<String, Client>()
    private val codes = ConcurrentHashMap<String, Code>()
    private val access = ConcurrentHashMap<String, Access>()
    private val refresh = ConcurrentHashMap<String, Refresh>()
    private val failures = ConcurrentHashMap<String, Pair<Int, Long>>()
    private val preferences = context.getSharedPreferences("mcp_oauth_clients", Context.MODE_PRIVATE)

    init {
        val saved = preferences.getString("clients", null)
        if (!saved.isNullOrBlank()) runCatching {
            val array = JSONArray(saved)
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                val redirects = item.getJSONArray("redirects")
                clients[item.getString("id")] = Client(item.getString("name"), (0 until redirects.length()).map { redirects.getString(it) }.toSet())
            }
        }
        runCatching {
            val savedAccess = preferences.getString("access_tokens", null)
            if (!savedAccess.isNullOrBlank()) {
                val array = JSONArray(savedAccess)
                for (i in 0 until array.length()) {
                    val item = array.getJSONObject(i)
                    val expires = item.getLong("expires_at")
                    if (expires > System.currentTimeMillis()) {
                        access[item.getString("hash")] = Access(item.getString("resource"), expires)
                    }
                }
            }
            val savedRefresh = preferences.getString("refresh_tokens", null)
            if (!savedRefresh.isNullOrBlank()) {
                val array = JSONArray(savedRefresh)
                for (i in 0 until array.length()) {
                    val item = array.getJSONObject(i)
                    val expires = item.getLong("expires_at")
                    if (expires > System.currentTimeMillis()) {
                        refresh[item.getString("hash")] = Refresh(item.getString("client_id"), item.getString("resource"), expires)
                    }
                }
            }
            persistTokenState()
        }
    }

    /** Persist only token hashes; raw bearer and refresh credentials are never written to disk. */
    @Synchronized private fun persistTokenState() {
        val accessArray = JSONArray()
        access.forEach { (key, value) ->
            accessArray.put(JSONObject().put("hash", key).put("resource", value.resource).put("expires_at", value.expiresAt))
        }
        val refreshArray = JSONArray()
        refresh.forEach { (key, value) ->
            refreshArray.put(JSONObject().put("hash", key).put("client_id", value.clientId)
                .put("resource", value.resource).put("expires_at", value.expiresAt))
        }
        preferences.edit()
            .putString("access_tokens", accessArray.toString())
            .putString("refresh_tokens", refreshArray.toString())
            .apply()
    }

    fun registerClient(payload: JSONObject): JSONObject {
        val array = payload.optJSONArray("redirect_uris") ?: throw IllegalArgumentException("redirect_uris é obrigatório.")
        if (array.length() !in 1..10) throw IllegalArgumentException("Informe de 1 a 10 redirect_uris.")
        val redirects = linkedSetOf<String>()
        for (i in 0 until array.length()) {
            val value = array.optString(i).trim()
            if (!allowedRedirect(value)) throw IllegalArgumentException("redirect_uri inválida.")
            redirects.add(value)
        }
        val name = payload.optString("client_name", "Cliente MCP").trim().take(100).ifBlank { "Cliente MCP" }
        val id = randomToken("client_")
        clients[id] = Client(name, redirects)
        persistClients()
        return JSONObject().put("client_id", id).put("client_name", name)
            .put("redirect_uris", JSONArray(redirects)).put("token_endpoint_auth_method", "none")
            .put("grant_types", JSONArray().put("authorization_code").put("refresh_token"))
            .put("response_types", JSONArray().put("code"))
    }

    @Synchronized private fun persistClients() {
        val array = JSONArray()
        clients.forEach { (id, client) -> array.put(JSONObject().put("id", id).put("name", client.name).put("redirects", JSONArray(client.redirects))) }
        preferences.edit().putString("clients", array.toString()).apply()
    }

    fun parseAuthorization(p: Map<String, String>, defaultResource: String): AuthorizationRequest {
        val id = p["client_id"].orEmpty()
        val client = clients[id] ?: throw IllegalArgumentException("Cliente OAuth não registrado.")
        val redirect = p["redirect_uri"].orEmpty()
        if (redirect !in client.redirects) throw IllegalArgumentException("redirect_uri não registrada.")
        if (p["response_type"] != "code") throw IllegalArgumentException("response_type deve ser code.")
        if (p["code_challenge_method"] != "S256") throw IllegalArgumentException("PKCE S256 é obrigatório.")
        val challenge = p["code_challenge"].orEmpty()
        if (!challenge.matches(Regex("^[A-Za-z0-9_-]{43}$"))) throw IllegalArgumentException("code_challenge inválido.")
        val state = p["state"].orEmpty()
        if (state.length !in 1..512) throw IllegalArgumentException("state é obrigatório.")
        val suppliedResource = p["resource"]?.trim().orEmpty()
        // Some MCP clients omit RFC 8707's resource parameter on the initial
        // authorization request. Bind the code to this server's public HTTPS
        // resource rather than failing login or accepting an arbitrary target.
        val resource = suppliedResource.ifBlank { defaultResource }
        if (!httpsResource(resource)) throw IllegalArgumentException("resource HTTPS é obrigatório.")
        return AuthorizationRequest(id, client.name, redirect, state, challenge, resource)
    }

    fun authorize(req: AuthorizationRequest, pairingToken: String, remoteKey: String): String {
        val now = System.currentTimeMillis()
        val previous = failures[remoteKey]
        if (previous != null && previous.second > now && previous.first >= 5)
            throw IllegalArgumentException("Muitas tentativas. Aguarde 10 minutos.")
        if (!security.verifyBearerToken(pairingToken)) {
            val count = (previous?.first ?: 0) + 1
            failures[remoteKey] = count to (now + 10 * 60_000L)
            throw IllegalArgumentException("Token de pareamento incorreto.")
        }
        failures.remove(remoteKey)
        val code = randomToken("ac_")
        codes[hash(code)] = Code(req.clientId, req.redirectUri, req.codeChallenge, req.resource, now + 5 * 60_000L)
        return appendQuery(req.redirectUri, mapOf("code" to code, "state" to req.state))
    }

    fun cancel(req: AuthorizationRequest): String =
        appendQuery(req.redirectUri, mapOf("error" to "access_denied", "state" to req.state))

    fun exchangeToken(form: Map<String, String>): JSONObject = when (form["grant_type"]) {
        "authorization_code" -> exchangeCode(form)
        "refresh_token" -> refreshToken(form)
        else -> oauthError("unsupported_grant_type", "grant_type não suportado.")
    }

    private fun exchangeCode(form: Map<String, String>): JSONObject {
        val record = codes.remove(hash(form["code"].orEmpty()))
            ?: return oauthError("invalid_grant", "Código inválido ou já utilizado.")
        if (record.expiresAt < System.currentTimeMillis()) return oauthError("invalid_grant", "Código expirado.")
        if (form["client_id"] != record.clientId || form["redirect_uri"] != record.redirectUri)
            return oauthError("invalid_grant", "Cliente ou redirect_uri não corresponde.")
        if (requestedResource(form, record.resource) != record.resource) return oauthError("invalid_target", "resource não corresponde.")
        val verifier = form["code_verifier"].orEmpty()
        if (!verifier.matches(Regex("^[A-Za-z0-9._~-]{43,128}$")))
            return oauthError("invalid_grant", "code_verifier inválido.")
        if (!MessageDigest.isEqual(record.challenge.toByteArray(), challenge(verifier).toByteArray()))
            return oauthError("invalid_grant", "Verificação PKCE falhou.")
        return issue(record.clientId, record.resource)
    }

    private fun refreshToken(form: Map<String, String>): JSONObject {
        val record = refresh.remove(hash(form["refresh_token"].orEmpty()))
            ?: return oauthError("invalid_grant", "Refresh token inválido ou já utilizado.")
        persistTokenState()
        if (record.expiresAt < System.currentTimeMillis() || form["client_id"] != record.clientId ||
            requestedResource(form, record.resource) != record.resource)
            return oauthError("invalid_grant", "Refresh token expirado ou não corresponde.")
        return issue(record.clientId, record.resource)
    }

    /** RFC 8707 is optional for some MCP clients: a missing resource keeps the granted one. */
    private fun requestedResource(form: Map<String, String>, granted: String): String =
        form["resource"]?.trim().orEmpty().ifBlank { granted }

    private fun issue(clientId: String, resource: String): JSONObject {
        val now = System.currentTimeMillis()
        val bearer = randomToken("at_")
        val refreshValue = randomToken("rt_")
        access[hash(bearer)] = Access(resource, now + 3_600_000L)
        refresh[hash(refreshValue)] = Refresh(clientId, resource, now + 30L * 24 * 60 * 60 * 1000)
        persistTokenState()
        return JSONObject().put("access_token", bearer).put("token_type", "Bearer")
            .put("expires_in", 3600).put("refresh_token", refreshValue).put("scope", "mcp")
    }

    fun verifyAccessToken(candidate: String?, resource: String): Boolean {
        if (candidate.isNullOrBlank()) return false
        val key = hash(candidate.trim())
        val record = access[key] ?: return false
        if (record.expiresAt < System.currentTimeMillis()) { access.remove(key); persistTokenState(); return false }
        // The same server may be registered with or without "/mcp" or a trailing slash.
        fun canonical(value: String) = value.trimEnd('/').removeSuffix("/mcp").trimEnd('/')
        return canonical(record.resource) == canonical(resource)
    }

    fun protectedResourceMetadata(origin: String, resource: String = "$origin/mcp") = JSONObject()
        .put("resource", resource).put("authorization_servers", JSONArray().put(origin))
        .put("bearer_methods_supported", JSONArray().put("header")).put("scopes_supported", JSONArray().put("mcp"))

    fun authorizationServerMetadata(origin: String) = JSONObject()
        .put("issuer", origin).put("authorization_endpoint", "$origin/authorize")
        .put("token_endpoint", "$origin/token").put("registration_endpoint", "$origin/register")
        .put("revocation_endpoint", "$origin/revoke").put("response_types_supported", JSONArray().put("code"))
        .put("response_modes_supported", JSONArray().put("query"))
        .put("grant_types_supported", JSONArray().put("authorization_code").put("refresh_token"))
        .put("token_endpoint_auth_methods_supported", JSONArray().put("none"))
        .put("code_challenge_methods_supported", JSONArray().put("S256"))
        .put("scopes_supported", JSONArray().put("mcp"))

    fun revoke(form: Map<String, String>) {
        val key = hash(form["token"].orEmpty())
        access.remove(key)
        refresh.remove(key)
        persistTokenState()
    }

    private fun allowedRedirect(raw: String): Boolean = try {
        val uri = URI(raw)
        val scheme = uri.scheme?.lowercase()
        val host = uri.host?.lowercase()
        uri.isAbsolute && uri.rawFragment == null && host != null &&
            (scheme == "https" || (scheme == "http" && (host == "localhost" || host == "127.0.0.1" || host == "::1")))
    } catch (_: Exception) { false }

    private fun httpsResource(raw: String): Boolean = try {
        val uri = URI(raw)
        uri.scheme == "https" && !uri.host.isNullOrBlank() && uri.rawQuery == null && uri.rawFragment == null
    } catch (_: Exception) { false }

    private fun appendQuery(uri: String, values: Map<String, String>): String =
        uri + (if (uri.contains("?")) "&" else "?") + values.entries.joinToString("&") {
            java.net.URLEncoder.encode(it.key, "UTF-8") + "=" + java.net.URLEncoder.encode(it.value, "UTF-8")
        }

    private fun randomToken(prefix: String): String {
        val bytes = ByteArray(32); random.nextBytes(bytes)
        return prefix + Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    private fun hash(value: String): String = Base64.encodeToString(
        MessageDigest.getInstance("SHA-256").digest(value.toByteArray()),
        Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
    )

    private fun challenge(verifier: String): String = Base64.encodeToString(
        MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)),
        Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
    )

    private fun oauthError(error: String, description: String) =
        JSONObject().put("error", error).put("error_description", description)
}
