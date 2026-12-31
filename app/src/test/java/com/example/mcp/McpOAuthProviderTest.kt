package com.example.mcp

import android.util.Base64
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class McpOAuthProviderTest {
    @Test
    fun authorizationCodeRequiresPairingAndPkceAndIsSingleUse() {
        val context = RuntimeEnvironment.getApplication()
        val security = McpSecurityStore(context)
        val pairingToken = security.rotateToken()
        val provider = McpOAuthProvider(security, context)
        val registration = provider.registerClient(
            org.json.JSONObject()
                .put("client_name", "OAuth Test")
                .put("redirect_uris", org.json.JSONArray().put("https://client.example/callback"))
        )
        val clientId = registration.getString("client_id")
        val verifier = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ012"
        val challenge = Base64.encodeToString(
            java.security.MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
        val request = provider.parseAuthorization(
            mapOf(
                "client_id" to clientId,
                "redirect_uri" to "https://client.example/callback",
                "response_type" to "code",
                "state" to "state-123",
                "code_challenge" to challenge,
                "code_challenge_method" to "S256",
                "resource" to "https://mcp.example/mcp"
            ),
            "https://mcp.example/mcp"
        )
        assertTrue(runCatching { provider.authorize(request, "wrong-token", "127.0.0.1") }.isFailure)
        val redirect = provider.authorize(request, pairingToken, "127.0.0.1")
        val code = java.net.URI(redirect).rawQuery.split("&")
            .first { it.startsWith("code=") }.substringAfter("=")
        val token = provider.exchangeToken(
            mapOf(
                "grant_type" to "authorization_code",
                "code" to java.net.URLDecoder.decode(code, "UTF-8"),
                "client_id" to clientId,
                "redirect_uri" to "https://client.example/callback",
                "code_verifier" to verifier,
                "resource" to "https://mcp.example/mcp"
            )
        )
        assertTrue(token.has("access_token"))
        assertTrue(provider.verifyAccessToken(token.getString("access_token"), "https://mcp.example/mcp"))
        assertFalse(provider.verifyAccessToken(token.getString("access_token"), "https://other.example/mcp"))

        // A server restart must not invalidate an already-issued OAuth grant.
        val restartedProvider = McpOAuthProvider(security, context)
        assertTrue(restartedProvider.verifyAccessToken(token.getString("access_token"), "https://mcp.example/mcp"))
        val rotated = restartedProvider.exchangeToken(
            mapOf(
                "grant_type" to "refresh_token",
                "refresh_token" to token.getString("refresh_token"),
                "client_id" to clientId,
                "resource" to "https://mcp.example/mcp"
            )
        )
        assertTrue(rotated.has("access_token"))
        val afterRefreshRestart = McpOAuthProvider(security, context)
        assertTrue(afterRefreshRestart.verifyAccessToken(rotated.getString("access_token"), "https://mcp.example/mcp"))
        val replay = provider.exchangeToken(
            mapOf(
                "grant_type" to "authorization_code",
                "code" to java.net.URLDecoder.decode(code, "UTF-8"),
                "client_id" to clientId,
                "redirect_uri" to "https://client.example/callback",
                "code_verifier" to verifier,
                "resource" to "https://mcp.example/mcp"
            )
        )
        assertEquals("invalid_grant", replay.getString("error"))
    }

    @Test
    fun clientThatNeverSendsResourceCanLoginAndRefresh() {
        val context = RuntimeEnvironment.getApplication()
        val security = McpSecurityStore(context)
        val pairingToken = security.rotateToken()
        val provider = McpOAuthProvider(security, context)
        val redirectUri = "https://client.example/callback"
        val clientId = provider.registerClient(
            org.json.JSONObject().put("redirect_uris", org.json.JSONArray().put(redirectUri))
        ).getString("client_id")
        val verifier = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ012"
        val challenge = Base64.encodeToString(
            java.security.MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
        val request = provider.parseAuthorization(
            mapOf(
                "client_id" to clientId, "redirect_uri" to redirectUri, "response_type" to "code",
                "state" to "s", "code_challenge" to challenge, "code_challenge_method" to "S256"
            ),
            "https://mcp.example/mcp"
        )
        val code = java.net.URI(provider.authorize(request, pairingToken, "127.0.0.1")).rawQuery
            .split("&").first { it.startsWith("code=") }.substringAfter("=")
        val token = provider.exchangeToken(
            mapOf(
                "grant_type" to "authorization_code", "code" to code, "client_id" to clientId,
                "redirect_uri" to redirectUri, "code_verifier" to verifier
            )
        )
        assertTrue(token.has("access_token"))
        val rotated = provider.exchangeToken(
            mapOf("grant_type" to "refresh_token", "refresh_token" to token.getString("refresh_token"), "client_id" to clientId)
        )
        assertTrue(provider.verifyAccessToken(rotated.getString("access_token"), "https://mcp.example/mcp"))
    }
}
