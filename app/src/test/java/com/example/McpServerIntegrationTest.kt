package com.example

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.editor.EditorViewModel
import com.example.mcp.McpPermission
import com.example.mcp.McpToolCatalog
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

@RunWith(RobolectricTestRunner::class)
class McpServerIntegrationTest {

    private fun postJson(url: String, body: JSONObject, bearerToken: String? = null, clientId: String = "test_ai_client", forwardedHost: String = "mcp.example", protocolVersionHeader: String? = null): Pair<Int, String> {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 5000
            readTimeout = 8000
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json, text/event-stream")
            setRequestProperty("X-Client-Id", clientId)
            setRequestProperty("X-Forwarded-Host", forwardedHost)
            if (protocolVersionHeader != null) setRequestProperty("MCP-Protocol-Version", protocolVersionHeader)
            setRequestProperty("X-Forwarded-Proto", "https")
            if (bearerToken != null) setRequestProperty("Authorization", "Bearer $bearerToken")
        }
        conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader()?.readText().orEmpty()
        conn.disconnect()
        return code to text
    }


    private fun postForm(url: String, fields: Map<String, String>, forwardedHost: String = "mcp.example"): Pair<Int, String> {
        val encoded = fields.entries.joinToString("&") {
            java.net.URLEncoder.encode(it.key, "UTF-8") + "=" + java.net.URLEncoder.encode(it.value, "UTF-8")
        }
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            instanceFollowRedirects = false
            doOutput = true
            connectTimeout = 5000
            readTimeout = 8000
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            setRequestProperty("X-Forwarded-Host", forwardedHost)
            setRequestProperty("X-Forwarded-Proto", "https")
        }
        conn.outputStream.use { it.write(encoded.toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        val location = conn.getHeaderField("Location").orEmpty()
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val body = stream?.bufferedReader()?.readText().orEmpty()
        conn.disconnect()
        return code to if (location.isNotBlank()) location else body
    }

    private fun getText(url: String, forwardedHost: String = "mcp.example"): Pair<Int, String> {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("X-Forwarded-Host", forwardedHost)
            setRequestProperty("X-Forwarded-Proto", "https")
            connectTimeout = 5000
            readTimeout = 5000
        }
        val code = conn.responseCode
        val text = conn.inputStream.bufferedReader().readText()
        conn.disconnect()
        return code to text
    }

    private fun postChunkedJson(
        url: String,
        body: JSONObject,
        bearerToken: String,
        forwardedHost: String,
        protocolVersion: String
    ): Pair<Int, String> {
        val uri = java.net.URI(url)
        val payload = body.toString().toByteArray(Charsets.UTF_8)
        val header = "POST ${uri.rawPath} HTTP/1.1\r\n" +
            "Host: $forwardedHost\r\n" +
            "Content-Type: application/json\r\n" +
            "Accept: application/json, text/event-stream\r\n" +
            "Transfer-Encoding: chunked\r\n" +
            "MCP-Protocol-Version: $protocolVersion\r\n" +
            "X-Forwarded-Host: $forwardedHost\r\n" +
            "X-Forwarded-Proto: https\r\n" +
            "Authorization: Bearer $bearerToken\r\n" +
            "Connection: close\r\n\r\n"
        val chunkPrefix = payload.size.toString(16) + "\r\n"
        val socket = java.net.Socket(uri.host, uri.port)
        return socket.use {
            it.soTimeout = 8000
            val output = it.getOutputStream()
            output.write(header.toByteArray(Charsets.ISO_8859_1))
            output.write(chunkPrefix.toByteArray(Charsets.ISO_8859_1))
            output.write(payload)
            output.write("\r\n0\r\n\r\n".toByteArray(Charsets.ISO_8859_1))
            output.flush()
            val response = it.getInputStream().bufferedReader(Charsets.UTF_8).readText()
            val status = response.substringBefore("\r\n").split(" ").getOrNull(1)?.toIntOrNull()
                ?: throw AssertionError("Resposta HTTP inválida: ${response.take(200)}")
            status to response.substringAfter("\r\n\r\n", "")
        }
    }

    private fun rpcCall(endpoint: String, token: String, tool: String, args: JSONObject = JSONObject(), clientId: String = "test_ai_client"): JSONObject {
        val payload = JSONObject()
            .put("jsonrpc", "2.0")
            .put("id", 1)
            .put("method", "tools/call")
            .put("params", JSONObject().put("name", tool).put("arguments", args))
        val (code, body) = postJson(endpoint, payload, token, clientId)
        assertEquals("HTTP 200 expected for $tool (got $code: $body)", 200, code)
        return JSONObject(body).getJSONObject("result")
    }

    @Test
    fun oauthResourceBindingSurvivesCloudflareHostRewriteAndChunkedRequests() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = EditorViewModel(app)
        val ctrl = vm.mcpController
        val pairingToken = ctrl.rotateToken()
        ctrl.updateConfig {
            it.copy(port = 0, allowLocalhostOnly = true, publicHttpsUrl = "https://public-mcp.example")
        }
        ctrl.setServerEnabled(true)

        try {
            val port = vm.mcpState.value.config.port
            val base = "http://127.0.0.1:$port"
            val mcpUrl = "$base/mcp"
            // Simulates a reverse proxy that rewrites the origin Host to its local upstream.
            val rewrittenHost = "127.0.0.1:$port"

            val (metaCode, metaBody) = getText("$base/.well-known/oauth-protected-resource", rewrittenHost)
            assertEquals(200, metaCode)
            val resource = JSONObject(metaBody).getString("resource")
            assertEquals("https://public-mcp.example/mcp", resource)

            val registration = postJson(
                "$base/register",
                JSONObject().put("client_name", "CloudflareHostRewriteTest")
                    .put("redirect_uris", JSONArray().put("https://client.example/callback")),
                forwardedHost = rewrittenHost
            )
            assertEquals(201, registration.first)
            val clientId = JSONObject(registration.second).getString("client_id")
            val verifier = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ012"
            val challenge = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(
                java.security.MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
            )
            val query = mapOf(
                "client_id" to clientId,
                "redirect_uri" to "https://client.example/callback",
                "response_type" to "code",
                "state" to "proxy-state-123",
                "code_challenge" to challenge,
                "code_challenge_method" to "S256",
                "resource" to resource
            ).entries.joinToString("&") {
                java.net.URLEncoder.encode(it.key, "UTF-8") + "=" + java.net.URLEncoder.encode(it.value, "UTF-8")
            }
            val (authorizeCode, authorizePage) = getText("$base/authorize?$query", rewrittenHost)
            assertEquals(200, authorizeCode)
            assertTrue(authorizePage.contains("Autorizar conexão MCP"))

            val (approveCode, redirect) = postForm("$base/authorize", mapOf(
                "client_id" to clientId,
                "redirect_uri" to "https://client.example/callback",
                "response_type" to "code",
                "state" to "proxy-state-123",
                "code_challenge" to challenge,
                "code_challenge_method" to "S256",
                "resource" to resource,
                "pairing_token" to pairingToken,
                "decision" to "approve"
            ), forwardedHost = rewrittenHost)
            assertEquals(302, approveCode)
            val code = java.net.URLDecoder.decode(
                redirect.substringAfter("code=").substringBefore("&"), "UTF-8"
            )
            val (exchangeCode, tokenBody) = postForm("$base/token", mapOf(
                "grant_type" to "authorization_code",
                "code" to code,
                "client_id" to clientId,
                "redirect_uri" to "https://client.example/callback",
                "code_verifier" to verifier,
                "resource" to resource
            ), forwardedHost = rewrittenHost)
            assertEquals(200, exchangeCode)
            val accessToken = JSONObject(tokenBody).getString("access_token")

            val init = JSONObject()
                .put("jsonrpc", "2.0").put("id", 1).put("method", "initialize")
                .put("params", JSONObject()
                    .put("protocolVersion", "2025-06-18")
                    .put("clientInfo", JSONObject().put("name", "ChatGPTProxyTest").put("version", "1.0")))
            val (initCode, initBody) = postJson(
                mcpUrl, init, accessToken,
                forwardedHost = rewrittenHost,
                protocolVersionHeader = "2025-06-18"
            )
            assertEquals("OAuth token must remain valid when the proxy rewrites Host: $initBody", 200, initCode)
            assertEquals("2025-06-18", JSONObject(initBody).getJSONObject("result").getString("protocolVersion"))

            val list = JSONObject().put("jsonrpc", "2.0").put("id", 2).put("method", "tools/list")
            val (listCode, listBody) = postChunkedJson(
                mcpUrl, list, accessToken, rewrittenHost, "2025-06-18"
            )
            assertEquals("Chunked POST must reach tools/list: $listBody", 200, listCode)
            val tools = JSONObject(listBody).getJSONObject("result").getJSONArray("tools")
            assertEquals(McpToolCatalog.allTools.size, tools.length())
        } finally {
            ctrl.shutdown()
        }
    }

    @Test
    fun securityValidationAndTokenSanitizationWork() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = EditorViewModel(app)
        val sec = vm.mcpController.security

        assertTrue(sec.validatePublicHttpsUrl("http://example.com").isFailure)
        assertTrue(sec.validatePublicHttpsUrl("https://localhost/mcp").isFailure)
        assertTrue(sec.validatePublicHttpsUrl("https://192.168.1.25/mcp").isFailure)
        assertTrue(sec.validatePublicHttpsUrl("https://169.254.169.254/latest/meta-data").isFailure)
        assertTrue(sec.validatePublicHttpsUrl("https://my-tunnel.example.org/mcp").isSuccess)

        val leaked = "Authorization: Bearer f3d_mcp_abc123XYZ789secretToken"
        val clean = sec.sanitizeForLog(leaked)
        assertFalse("Raw token must never survive log sanitization", clean.contains("abc123XYZ789"))
        assertTrue(clean.contains("[OCULTO]"))
        vm.mcpController.shutdown()
    }

    @Test
    fun liveHttpMcpServerAuthPermissionsAndAll28Tools() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = EditorViewModel(app)
        val ctrl = vm.mcpController

        // Use ephemeral OS port 0 bound to localhost for conflict-free testing
        ctrl.updateConfig {
            it.copy(
                port = 0,
                allowLocalhostOnly = true,
                requireDestructiveConfirm = false,
                defaultPermissions = McpPermission.entries.toSet()
            )
        }
        val oldToken = ctrl.rotateToken()
        ctrl.setServerEnabled(true)
        try {
            val state = vm.mcpState.value
            assertTrue("MCP server must be running", state.isRunning)
            val port = state.config.port
            val base = "http://127.0.0.1:$port"
            val mcpUrl = "$base/mcp"

            // 1. /health returns minimal status without secrets
            val (hCode, hBody) = getText("$base/health")
            assertEquals(200, hCode)
            assertTrue(hBody.contains("\"ok\""))
            assertFalse(hBody.contains(oldToken))

            // 2. Unauthenticated & bad token MUST return 401
            val ping = JSONObject().put("jsonrpc", "2.0").put("id", 1).put("method", "ping")
            assertEquals(401, postJson(mcpUrl, ping, null).first)
            assertEquals(401, postJson(mcpUrl, ping, "f3d_mcp_wrong_token").first)

            // 3. Rotate the pairing secret; the previous secret must no longer authorize a grant.
            val token = ctrl.rotateToken()
            assertNotEquals(oldToken, token)
            assertEquals(401, postJson(mcpUrl, ping, oldToken).first)

            // 4. Exercise the real OAuth 2.1 + PKCE flow used by external MCP clients.
            val registration = postJson(
                "$base/register",
                JSONObject().put("client_name", "ClaudeTest")
                    .put("redirect_uris", JSONArray().put("https://client.example/callback"))
            )
            assertEquals(201, registration.first)
            val clientId = JSONObject(registration.second).getString("client_id")
            val verifier = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ012"
            val challenge = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(
                java.security.MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
            )
            val resource = "https://mcp.example/mcp"
            val authorizeQuery = mapOf(
                "client_id" to clientId,
                "redirect_uri" to "https://client.example/callback",
                "response_type" to "code",
                "state" to "integration-state-123",
                "code_challenge" to challenge,
                "code_challenge_method" to "S256",
                "resource" to resource
            ).entries.joinToString("&") {
                java.net.URLEncoder.encode(it.key, "UTF-8") + "=" + java.net.URLEncoder.encode(it.value, "UTF-8")
            }
            val (authorizeCode, authorizePage) = getText("$base/authorize?$authorizeQuery")
            assertEquals(200, authorizeCode)
            assertTrue(authorizePage.contains("Autorizar conexão MCP"))
            val (approveCode, redirect) = postForm("$base/authorize", mapOf(
                "client_id" to clientId,
                "redirect_uri" to "https://client.example/callback",
                "response_type" to "code",
                "state" to "integration-state-123",
                "code_challenge" to challenge,
                "code_challenge_method" to "S256",
                "resource" to resource,
                "pairing_token" to token,
                "decision" to "approve"
            ))
            assertEquals(302, approveCode)
            assertTrue(redirect.startsWith("https://client.example/callback?"))
            val code = java.net.URLDecoder.decode(redirect.substringAfter("code=").substringBefore("&"), "UTF-8")
            val (exchangeCode, tokenBody) = postForm("$base/token", mapOf(
                "grant_type" to "authorization_code",
                "code" to code,
                "client_id" to clientId,
                "redirect_uri" to "https://client.example/callback",
                "code_verifier" to verifier,
                "resource" to resource
            ))
            assertEquals(200, exchangeCode)
            val accessToken = JSONObject(tokenBody).getString("access_token")

            // 5. Initialize session & list all 28 tools with the OAuth access token.
            val initReq = JSONObject()
                .put("jsonrpc", "2.0").put("id", 1).put("method", "initialize")
                .put("params", JSONObject().put("protocolVersion", "2025-11-25").put("clientInfo", JSONObject().put("name", "ClaudeTest").put("version", "1.0")))
            val (iCode, iBody) = postJson(mcpUrl, initReq, accessToken)
            assertEquals(200, iCode)
            assertTrue(iBody.contains("Forge3D Mobile MCP"))
            assertEquals("2025-11-25", JSONObject(iBody).getJSONObject("result").getString("protocolVersion"))

            val listReq = JSONObject().put("jsonrpc", "2.0").put("id", 2).put("method", "tools/list")
            val (lCode, lBody) = postJson(mcpUrl, listReq, accessToken)
            assertEquals(200, lCode)
            val toolsArr = JSONObject(lBody).getJSONObject("result").getJSONArray("tools")
            assertEquals("Must expose all 28 real tools", McpToolCatalog.allTools.size, toolsArr.length())

            // 5. Resources list & read
            val resRead = JSONObject()
                .put("jsonrpc", "2.0").put("id", 3).put("method", "resources/read")
                .put("params", JSONObject().put("uri", "forge3d://scene/current"))
            assertEquals(200, postJson(mcpUrl, resRead, accessToken).first)

            // 6. Test individual MCP tools end-to-end over real HTTP!
            assertFalse(rpcCall(mcpUrl, accessToken, "get_scene").getBoolean("isError"))
            assertFalse(rpcCall(mcpUrl, accessToken, "get_selected_object").getBoolean("isError"))
            assertFalse(rpcCall(mcpUrl, accessToken, "get_app_settings").getBoolean("isError"))
            assertFalse(rpcCall(mcpUrl, accessToken, "get_history_and_logs").getBoolean("isError"))

            val createCube = rpcCall(mcpUrl, accessToken, "create_object", JSONObject().put("type", "CUBE").put("name", "MCPBox"))
            assertFalse(createCube.getBoolean("isError"))
            val boxId = JSONObject(createCube.getJSONArray("content").getJSONObject(0).getString("text")).getString("id")

            assertFalse(rpcCall(mcpUrl, accessToken, "create_object", JSONObject().put("type", "TREE").put("name", "Pinheiro")).getBoolean("isError"))
            assertFalse(rpcCall(mcpUrl, accessToken, "create_object", JSONObject().put("type", "HOUSE").put("name", "Casa")).getBoolean("isError"))
            assertFalse(rpcCall(mcpUrl, accessToken, "create_object", JSONObject().put("type", "TERRAIN").put("name", "Terreno")).getBoolean("isError"))

            assertFalse(rpcCall(mcpUrl, accessToken, "select_object", JSONObject().put("id", boxId)).getBoolean("isError"))
            assertFalse(rpcCall(mcpUrl, accessToken, "transform_object", JSONObject().put("id", boxId).put("position", JSONArray(listOf(2.0, 0.5, -1.0)))).getBoolean("isError"))
            assertFalse(rpcCall(mcpUrl, accessToken, "duplicate_object", JSONObject().put("id", boxId)).getBoolean("isError"))
            assertFalse(rpcCall(mcpUrl, accessToken, "organize_hierarchy", JSONObject().put("action", "rename").put("id", boxId).put("name", "MCPBox2")).getBoolean("isError"))

            assertFalse(rpcCall(mcpUrl, accessToken, "edit_mesh", JSONObject().put("id", boxId).put("operation", "EXTRUDE").put("amount", 0.4)).getBoolean("isError"))
            assertFalse(rpcCall(mcpUrl, accessToken, "edit_mesh", JSONObject().put("id", boxId).put("operation", "SUBDIVIDE")).getBoolean("isError"))
            assertFalse(rpcCall(mcpUrl, accessToken, "edit_mesh", JSONObject().put("id", boxId).put("operation", "MIRROR")).getBoolean("isError"))

            assertFalse(rpcCall(mcpUrl, accessToken, "sculpt_object", JSONObject().put("id", boxId).put("operation", "DRAW")).getBoolean("isError"))
            assertFalse(rpcCall(mcpUrl, accessToken, "sculpt_object", JSONObject().put("id", boxId).put("operation", "CLAY_STRIPS")).getBoolean("isError"))
            assertFalse(rpcCall(mcpUrl, accessToken, "sculpt_object", JSONObject().put("id", boxId).put("operation", "SUBDIVISION_SURFACE")).getBoolean("isError"))
            assertFalse(rpcCall(mcpUrl, accessToken, "sculpt_object", JSONObject().put("id", boxId).put("operation", "VOXEL_REMESH").put("voxel_size", 0.45)).getBoolean("isError"))

            assertFalse(rpcCall(mcpUrl, accessToken, "apply_material", JSONObject().put("object_id", boxId).put("color_hex", "#33AAFF").put("metallic", 0.7)).getBoolean("isError"))
            assertFalse(rpcCall(mcpUrl, accessToken, "configure_lighting", JSONObject().put("action", "update").put("intensity", 1.5)).getBoolean("isError"))
            assertFalse(rpcCall(mcpUrl, accessToken, "configure_camera", JSONObject().put("action", "orbit").put("yaw_deg", 45.0)).getBoolean("isError"))
            assertFalse(rpcCall(mcpUrl, accessToken, "update_app_settings", JSONObject().put("shading_mode", "CLAY")).getBoolean("isError"))
            assertFalse(rpcCall(mcpUrl, accessToken, "open_panel", JSONObject().put("screen", "SCULPT")).getBoolean("isError"))

            assertFalse(rpcCall(mcpUrl, accessToken, "create_animation", JSONObject().put("fps", 24).put("end_frame", 100)).getBoolean("isError"))
            assertFalse(rpcCall(mcpUrl, accessToken, "create_keyframe", JSONObject().put("object_id", boxId).put("frame", 10).put("property", "ROTATION")).getBoolean("isError"))
            assertFalse(rpcCall(mcpUrl, accessToken, "export_animation").getBoolean("isError"))

            assertFalse(rpcCall(mcpUrl, accessToken, "undo").getBoolean("isError"))
            assertFalse(rpcCall(mcpUrl, accessToken, "redo").getBoolean("isError"))

            // Exports + path traversal confinement + honest FBX refusal
            val expGlb = rpcCall(mcpUrl, accessToken, "export_model", JSONObject().put("format", "GLB").put("filename", "../../evil_name").put("optimize_for_roblox", true))
            assertFalse(expGlb.getBoolean("isError"))
            val expJson = JSONObject(expGlb.getJSONArray("content").getJSONObject(0).getString("text"))
            val exportedFile = File(File(app.filesDir, "mcp_exports"), expJson.getString("filename"))
            assertTrue("Exported GLB must exist inside mcp_exports/", exportedFile.exists() && exportedFile.length() > 100)
            assertFalse(expJson.getString("filename").contains(".."))

            val expObj = rpcCall(mcpUrl, accessToken, "export_model", JSONObject().put("format", "OBJ").put("filename", "scene_out"))
            assertFalse(expObj.getBoolean("isError"))
            val expStl = rpcCall(mcpUrl, accessToken, "export_model", JSONObject().put("format", "STL").put("filename", "scene_out"))
            assertFalse(expStl.getBoolean("isError"))
            val expFbx = rpcCall(mcpUrl, accessToken, "export_model", JSONObject().put("format", "FBX"))
            assertTrue("FBX must honestly report unsupported native SDK", expFbx.getBoolean("isError"))

            // Capture viewport honestly reports unavailable GL in headless Robolectric
            val capRes = rpcCall(mcpUrl, accessToken, "capture_viewport")
            assertTrue(capRes.getBoolean("isError"))

            // Permission enforcement check
            ctrl.toggleClientPermission("test_ai_client", McpPermission.MODELING)
            val blocked = rpcCall(mcpUrl, accessToken, "create_object", JSONObject().put("type", "CUBE"))
            assertTrue("Removing MODELING permission must block create_object", blocked.getBoolean("isError"))

            // Destructive delete object works when permission enabled
            assertFalse(rpcCall(mcpUrl, accessToken, "delete_object", JSONObject().put("id", boxId)).getBoolean("isError"))
        } finally {
            ctrl.shutdown()
        }
    }
}
