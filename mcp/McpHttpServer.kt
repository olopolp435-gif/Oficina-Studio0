package com.example.mcp

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URL
import java.util.Collections

/**
 * Real embedded MCP (Model Context Protocol, JSON-RPC 2.0) HTTP/1.1 + SSE server running on Android.
 * Enforces Bearer token auth (constant-time SHA-256), per-client permissions, rate limits,
 * strict payload caps, and safe shutdown. Does NOT emit wildcard CORS on authenticated routes.
 */
class McpHttpServer(
    private val context: Context,
    private val security: McpSecurityStore,
    private val handler: McpRequestHandler
) {
    interface McpRequestHandler {
        fun getToolSpecs(): List<McpToolSpec>
        fun getClientSession(clientId: String): McpClientSession?
        fun registerOrTouchClient(clientId: String, name: String, version: String): McpClientSession
        fun recordLog(entry: McpActivityLogEntry)
        suspend fun executeTool(client: McpClientSession, toolName: String, args: JSONObject): McpExecutionResult
        fun readResource(uri: String): Pair<Boolean, String>
        fun currentConfig(): McpServerConfig
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val oauthProvider = McpOAuthProvider(security, context)
    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null
    private val activeSockets = Collections.synchronizedSet(mutableSetOf<Socket>())

    @Volatile var isRunning: Boolean = false
        private set
    @Volatile var boundPort: Int = 8765
        private set

    fun start(port: Int, localhostOnly: Boolean): Result<Int> {
        stop()
        return try {
            val bindAddr = if (localhostOnly) InetAddress.getByName("127.0.0.1") else InetAddress.getByName("0.0.0.0")
            val ss = ServerSocket(port, 24, bindAddr)
            ss.reuseAddress = true
            serverSocket = ss
            boundPort = ss.localPort
            isRunning = true

            acceptJob = scope.launch {
                while (isActive && isRunning) {
                    val sock = try {
                        ss.accept()
                    } catch (_: Exception) {
                        break
                    }
                    activeSockets.add(sock)
                    launch {
                        try {
                            handleConnection(sock)
                        } finally {
                            activeSockets.remove(sock)
                            runCatching { sock.close() }
                        }
                    }
                }
            }
            Result.success(boundPort)
        } catch (e: Exception) {
            isRunning = false
            Result.failure(e)
        }
    }

    fun stop() {
        isRunning = false
        acceptJob?.cancel()
        acceptJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        synchronized(activeSockets) {
            activeSockets.forEach { runCatching { it.close() } }
            activeSockets.clear()
        }
    }

    private suspend fun handleConnection(socket: Socket) {
        socket.soTimeout = 10_000
        val input = BufferedInputStream(socket.getInputStream())
        val output = socket.getOutputStream()

        val req = try {
            readHttpRequest(input)
        } catch (e: PayloadTooLargeException) {
            writeJsonResponse(output, 413, "Payload Too Large", JSONObject().put("error", "Payload excede 2 MB."))
            return
        } catch (_: SocketTimeoutException) {
            return
        } catch (_: Exception) {
            writeJsonResponse(output, 400, "Bad Request", JSONObject().put("error", "Requisição HTTP inválida."))
            return
        } ?: return

        val path = req.path.substringBefore('?')
        val remoteIp = socket.inetAddress?.hostAddress ?: "unknown"
        val cfg = handler.currentConfig()
        val configuredEndpoint = configuredMcpEndpoint(cfg.publicHttpsUrl)
        val origin = configuredEndpoint?.first ?: externalOrigin(req)
        val resourceEndpoint = configuredEndpoint?.second ?: "$origin/mcp"

        // Minimal unauthenticated liveness check — zero secrets, zero scene data
        if (req.method == "GET" && path == "/health") {
            writeJsonResponse(
                output, 200, "OK",
                JSONObject()
                    .put("status", "ok")
                    .put("service", "Forge3D MCP")
                    .put("protocol", PROTOCOL_VERSION)
            )
            return
        }

        // Reject OPTIONS cleanly without wildcard CORS on authenticated endpoints
        if (req.method == "OPTIONS") {
            writeRawResponse(output, 204, "No Content", "text/plain", ByteArray(0))
            return
        }

        // Rate limit per remote IP
        if (!security.checkRateLimit(remoteIp, cfg.rateLimitPerMinute)) {
            handler.recordLog(
                McpActivityLogEntry(
                    clientName = remoteIp,
                    toolName = path,
                    status = McpLogStatus.BLOCKED,
                    summary = "Limite de requisições excedido (${cfg.rateLimitPerMinute}/min)"
                )
            )
            writeJsonResponse(output, 429, "Too Many Requests", JSONObject().put("error", "Limite de requisições excedido."))
            return
        }

        val oauth = oauthProvider
        val query = decodeForm(req.path.substringAfter('?', ""))

        // Public OAuth discovery and client registration.
        when {
            req.method == "GET" && (path == "/.well-known/oauth-protected-resource" || path == "/.well-known/oauth-protected-resource/mcp") ->
                return writeJsonResponse(output, 200, "OK", oauth.protectedResourceMetadata(origin, resourceEndpoint))
            req.method == "GET" && path == "/.well-known/oauth-authorization-server" ->
                return writeJsonResponse(output, 200, "OK", oauth.authorizationServerMetadata(origin))
            req.method == "POST" && path == "/register" -> {
                val payload = runCatching { JSONObject(req.body.toString(Charsets.UTF_8)) }.getOrElse {
                    writeJsonResponse(output, 400, "Bad Request", oauthError("invalid_client_metadata", "JSON de registro inválido."))
                    return
                }
                val result = runCatching { oauth.registerClient(payload) }.getOrElse {
                    writeJsonResponse(output, 400, "Bad Request", oauthError("invalid_client_metadata", it.message ?: "Registro inválido."))
                    return
                }
                return writeJsonResponse(output, 201, "Created", result)
            }
            req.method == "GET" && path == "/authorize" -> {
                val auth = runCatching { oauth.parseAuthorization(query, resourceEndpoint) }.getOrElse {
                    writeHtmlResponse(output, 400, authorizationErrorPage(it.message ?: "Solicitação OAuth inválida."))
                    return
                }
                return writeHtmlResponse(output, 200, authorizationPage(auth))
            }
            req.method == "POST" && path == "/authorize" -> {
                val form = decodeForm(req.body.toString(Charsets.UTF_8))
                val auth = runCatching { oauth.parseAuthorization(form, resourceEndpoint) }.getOrElse {
                    writeHtmlResponse(output, 400, authorizationErrorPage(it.message ?: "Solicitação OAuth inválida."))
                    return
                }
                if (form["decision"] == "cancel") return writeRedirectResponse(output, oauth.cancel(auth))
                val result = runCatching { oauth.authorize(auth, form["pairing_token"].orEmpty(), remoteIp) }
                if (result.isFailure) {
                    return writeHtmlResponse(output, 401, authorizationPage(auth, result.exceptionOrNull()?.message ?: "Token inválido."))
                }
                return writeRedirectResponse(output, result.getOrThrow())
            }
            req.method == "POST" && path == "/token" -> {
                val result = oauth.exchangeToken(decodeForm(req.body.toString(Charsets.UTF_8)))
                val ok = result.has("access_token")
                return writeJsonResponse(output, if (ok) 200 else 400, if (ok) "OK" else "Bad Request", result)
            }
            req.method == "POST" && path == "/revoke" -> {
                oauth.revoke(decodeForm(req.body.toString(Charsets.UTF_8)))
                return writeJsonResponse(output, 200, "OK", JSONObject())
            }
        }

        // Only resource-bound OAuth access tokens are accepted on MCP routes.
        val authHeader = req.headers["authorization"]
        val bearer = if (authHeader?.startsWith("Bearer ", ignoreCase = true) == true) authHeader.substring(7).trim() else null
        if (!oauth.verifyAccessToken(bearer, resourceEndpoint)) {
            handler.recordLog(
                McpActivityLogEntry(
                    clientName = remoteIp,
                    toolName = path,
                    status = McpLogStatus.AUTH_FAILED,
                    summary = "Token OAuth recusado: ausente, expirado ou resource/audience diferente do endpoint público configurado"
                )
            )
            writeJsonResponse(
                output, 401, "Unauthorized",
                JSONObject().put("error", "unauthorized").put("error_description", "Autorização OAuth necessária."),
                mapOf("WWW-Authenticate" to "Bearer resource_metadata=\"$origin/.well-known/oauth-protected-resource\", scope=\"mcp\"")
            )
            return
        }

        when {
            req.method == "GET" && path == "/sse" -> {
                handleSseStream(socket, output, remoteIp)
            }
            req.method == "POST" && (path == "/mcp" || path == "/") -> {
                handleJsonRpc(req, remoteIp, output)
            }
            // Streamable HTTP: a server without a GET stream or sessions answers 405.
            path == "/mcp" -> {
                writeRawResponse(output, 405, "Method Not Allowed", "application/json", ByteArray(0), mapOf("Allow" to "POST"))
            }
            else -> {
                writeJsonResponse(output, 404, "Not Found", JSONObject().put("error", "Endpoint não encontrado. Use POST /mcp ou GET /health."))
            }
        }
    }

    private fun handleSseStream(socket: Socket, output: OutputStream, remoteIp: String) {
        socket.soTimeout = 0
        val header = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: text/event-stream; charset=utf-8\r\n")
            append("Cache-Control: no-cache\r\n")
            append("Connection: keep-alive\r\n")
            append("X-Content-Type-Options: nosniff\r\n\r\n")
            append("event: endpoint\ndata: /mcp\n\n")
        }
        output.write(header.toByteArray(Charsets.UTF_8))
        output.flush()
        handler.recordLog(
            McpActivityLogEntry(
                clientName = remoteIp,
                toolName = "sse",
                status = McpLogStatus.SYSTEM,
                summary = "Canal SSE conectado"
            )
        )
        try {
            while (isRunning && !socket.isClosed) {
                Thread.sleep(15_000L)
                output.write(": heartbeat\n\n".toByteArray(Charsets.UTF_8))
                output.flush()
            }
        } catch (_: Exception) {
            // Client disconnected cleanly
        }
    }

    private suspend fun handleJsonRpc(req: ParsedHttpRequest, remoteIp: String, output: OutputStream) {
        val bodyStr = req.body.toString(Charsets.UTF_8)
        val json = try {
            JSONObject(bodyStr)
        } catch (_: Exception) {
            writeJsonResponse(output, 400, "Bad Request", rpcError(JSONObject.NULL, -32700, "JSON inválido"))
            return
        }

        val id = json.opt("id") ?: JSONObject.NULL
        val method = json.optString("method", "")
        val params = json.optJSONObject("params") ?: JSONObject()
        val clientIdHeader = req.headers["x-client-id"]?.take(64)
            ?.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            ?: remoteIp

        val response = when (method) {
            "initialize" -> {
                val requestedVersion = params.optString("protocolVersion", "").trim()
                val negotiatedVersion = requestedVersion.takeIf { it in SUPPORTED_PROTOCOL_VERSIONS } ?: PROTOCOL_VERSION
                val info = params.optJSONObject("clientInfo")
                val cName = security.sanitizeForLog(info?.optString("name", "IA Externa") ?: "IA Externa")
                val cVer = security.sanitizeForLog(info?.optString("version", "1.0") ?: "1.0")
                val session = handler.registerOrTouchClient(clientIdHeader, cName, cVer)
                handler.recordLog(
                    McpActivityLogEntry(
                        clientName = session.clientName,
                        toolName = "initialize",
                        status = McpLogStatus.OK,
                        summary = "Sessão MCP iniciada ($cName v$cVer)"
                    )
                )
                val result = JSONObject()
                    .put("protocolVersion", negotiatedVersion)
                    .put(
                        "capabilities",
                        JSONObject()
                            .put("tools", JSONObject().put("listChanged", false))
                            .put("resources", JSONObject().put("listChanged", false))
                    )
                    .put(
                        "serverInfo",
                        JSONObject()
                            .put("name", "Forge3D Mobile MCP")
                            .put("version", "1.0.0")
                    )
                rpcResult(id, result)
            }

            "notifications/initialized" -> {
                writeRawResponse(output, 202, "Accepted", "application/json", ByteArray(0))
                return
            }

            "ping" -> rpcResult(id, JSONObject())

            "tools/list" -> {
                val toolsArr = JSONArray()
                for (spec in handler.getToolSpecs()) {
                    toolsArr.put(
                        JSONObject()
                            .put("name", spec.name)
                            .put("description", "[${spec.requiredPermission.name}] ${spec.description}")
                            .put("inputSchema", JSONObject(spec.inputSchemaJson))
                    )
                }
                rpcResult(id, JSONObject().put("tools", toolsArr))
            }

            "tools/call" -> {
                val toolName = params.optString("name", "")
                val args = params.optJSONObject("arguments") ?: JSONObject()
                val session = handler.getClientSession(clientIdHeader)
                    ?: handler.registerOrTouchClient(clientIdHeader, "Cliente ($remoteIp)", "1.0")

                val start = System.currentTimeMillis()
                val exec = handler.executeTool(session, toolName, args)
                val dur = System.currentTimeMillis() - start

                val content = JSONArray()
                content.put(JSONObject().put("type", "text").put("text", exec.text))
                if (!exec.imageBase64Png.isNullOrBlank()) {
                    content.put(
                        JSONObject()
                            .put("type", "image")
                            .put("mimeType", "image/png")
                            .put("data", exec.imageBase64Png)
                    )
                }
                val resultObj = JSONObject()
                    .put("content", content)
                    .put("isError", exec.isError)
                if (exec.jsonMeta != null && dur >= 0L) {
                    resultObj.put("meta", JSONObject(exec.jsonMeta))
                }
                rpcResult(id, resultObj)
            }

            "resources/list" -> {
                val res = JSONArray()
                    .put(resourceEntry("forge3d://scene/current", "Cena Atual", "Estado completo da cena 3D"))
                    .put(resourceEntry("forge3d://scene/selected", "Objeto Selecionado", "Propriedades do objeto ativo"))
                    .put(resourceEntry("forge3d://settings", "Configurações", "Preferências atuais do editor"))
                    .put(resourceEntry("forge3d://tools/status", "Status das Ferramentas", "Catálogo real e resultados dos testes"))
                rpcResult(id, JSONObject().put("resources", res))
            }

            "resources/read" -> {
                val session = handler.getClientSession(clientIdHeader)
                    ?: handler.registerOrTouchClient(clientIdHeader, "Cliente ($remoteIp)", "1.0")
                if (session.blocked || McpPermission.READ_SCENE !in session.permissions) {
                    rpcError(id, -32003, "Permissão READ_SCENE negada para este cliente.")
                } else {
                    val uri = params.optString("uri", "")
                    val (ok, payload) = handler.readResource(uri)
                    if (!ok) {
                        rpcError(id, -32002, payload)
                    } else {
                        val contents = JSONArray().put(
                            JSONObject()
                                .put("uri", uri)
                                .put("mimeType", "application/json")
                                .put("text", payload)
                        )
                        rpcResult(id, JSONObject().put("contents", contents))
                    }
                }
            }

            else -> rpcError(id, -32601, "Método MCP não suportado: $method")
        }
        writeJsonResponse(output, 200, "OK", response)
    }

    private fun oauthError(error: String, description: String): JSONObject =
        JSONObject().put("error", error).put("error_description", description)

    private fun resourceEntry(uri: String, name: String, desc: String): JSONObject =
        JSONObject().put("uri", uri).put("name", name).put("description", desc).put("mimeType", "application/json")

    private fun rpcResult(id: Any, result: JSONObject): JSONObject =
        JSONObject().put("jsonrpc", "2.0").put("id", id).put("result", result)

    private fun rpcError(id: Any, code: Int, message: String): JSONObject =
        JSONObject()
            .put("jsonrpc", "2.0")
            .put("id", id)
            .put("error", JSONObject().put("code", code).put("message", security.sanitizeForLog(message)))

    private class PayloadTooLargeException : Exception()
    private data class ParsedHttpRequest(val method: String, val path: String, val headers: Map<String, String>, val body: ByteArray)

    private fun readHttpRequest(input: BufferedInputStream): ParsedHttpRequest? {
        val headerBytes = ByteArrayOutputStream()
        var matched = 0
        while (true) {
            val b = input.read()
            if (b == -1) return null
            headerBytes.write(b)
            if (headerBytes.size() > 32 * 1024) throw PayloadTooLargeException()
            matched = when {
                (matched == 0 || matched == 2) && b == '\r'.code -> matched + 1
                (matched == 1 || matched == 3) && b == '\n'.code -> matched + 1
                b == '\r'.code -> 1
                else -> 0
            }
            if (matched == 4) break
        }
        val lines = headerBytes.toString(Charsets.ISO_8859_1.name()).split("\r\n").filter { it.isNotEmpty() }
        if (lines.isEmpty()) return null
        val startParts = lines[0].split(" ")
        if (startParts.size < 2) return null
        val method = startParts[0].uppercase()
        val path = startParts[1]
        val headers = LinkedHashMap<String, String>()
        for (i in 1 until lines.size) {
            val colon = lines[i].indexOf(':')
            if (colon > 0) {
                headers[lines[i].substring(0, colon).trim().lowercase()] = lines[i].substring(colon + 1).trim()
            }
        }

        val transferEncodings = headers["transfer-encoding"]
            ?.split(",")?.map { it.trim().lowercase() }.orEmpty()
        val body = if (transferEncodings.isNotEmpty()) {
            if (transferEncodings.lastOrNull() != "chunked") {
                throw IllegalArgumentException("Transfer-Encoding HTTP não suportado.")
            }
            readChunkedBody(input)
        } else {
            val rawLength = headers["content-length"]
            val contentLength = if (rawLength == null) 0 else
                rawLength.toIntOrNull()?.takeIf { it >= 0 }
                    ?: throw IllegalArgumentException("Content-Length inválido.")
            if (contentLength > MAX_BODY_BYTES) throw PayloadTooLargeException()
            val out = ByteArray(contentLength)
            var readTotal = 0
            while (readTotal < contentLength) {
                val count = input.read(out, readTotal, contentLength - readTotal)
                if (count <= 0) throw java.io.IOException("Corpo HTTP incompleto.")
                readTotal += count
            }
            out
        }
        return ParsedHttpRequest(method, path, headers, body)
    }

    private fun readChunkedBody(input: BufferedInputStream): ByteArray {
        val output = ByteArrayOutputStream()
        var trailerBytes = 0
        while (true) {
            val sizeLine = readCrlfLine(input, 8192)
            val sizeText = sizeLine.substringBefore(';').trim()
            val chunkSize = sizeText.toLongOrNull(16)
                ?: throw IllegalArgumentException("Tamanho de bloco HTTP inválido.")
            if (chunkSize < 0L || chunkSize > (MAX_BODY_BYTES - output.size()).toLong()) {
                throw PayloadTooLargeException()
            }

            if (chunkSize == 0L) {
                while (true) {
                    val trailer = readCrlfLine(input, 8192)
                    trailerBytes += trailer.length + 2
                    if (trailerBytes > 32 * 1024) throw PayloadTooLargeException()
                    if (trailer.isEmpty()) return output.toByteArray()
                }
            }

            var remaining = chunkSize.toInt()
            val buffer = ByteArray(8192)
            while (remaining > 0) {
                val count = input.read(buffer, 0, minOf(buffer.size, remaining))
                if (count <= 0) throw java.io.IOException("Bloco HTTP incompleto.")
                output.write(buffer, 0, count)
                remaining -= count
            }
            if (input.read() != '\r'.code || input.read() != '\n'.code) {
                throw IllegalArgumentException("Delimitador de bloco HTTP inválido.")
            }
        }
    }

    private fun readCrlfLine(input: BufferedInputStream, maxBytes: Int): String {
        val bytes = ByteArrayOutputStream()
        while (true) {
            val value = input.read()
            if (value == -1) throw java.io.IOException("Linha HTTP incompleta.")
            if (value == '\r'.code) {
                if (input.read() != '\n'.code) throw IllegalArgumentException("Quebra de linha HTTP inválida.")
                return bytes.toString(Charsets.ISO_8859_1.name())
            }
            if (value == '\n'.code) throw IllegalArgumentException("Quebra de linha HTTP inválida.")
            bytes.write(value)
            if (bytes.size() > maxBytes) throw PayloadTooLargeException()
        }
    }

    private fun writeJsonResponse(output: OutputStream, status: Int, reason: String, json: JSONObject, extraHeaders: Map<String, String> = emptyMap()) {
        val bytes = json.toString().toByteArray(Charsets.UTF_8)
        writeRawResponse(output, status, reason, "application/json; charset=utf-8", bytes, extraHeaders)
    }

    private fun writeHtmlResponse(output: OutputStream, status: Int, html: String) {
        val reason = when (status) { 200 -> "OK"; 400 -> "Bad Request"; 401 -> "Unauthorized"; else -> "Error" }
        writeRawResponse(output, status, reason, "text/html; charset=utf-8", html.toByteArray(Charsets.UTF_8))
    }

    private fun writeRedirectResponse(output: OutputStream, location: String) {
        val headers = "HTTP/1.1 302 Found\r\nLocation: $location\r\nCache-Control: no-store\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
        output.write(headers.toByteArray(Charsets.UTF_8))
        output.flush()
    }

    private fun htmlEscape(value: String): String = value
        .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        .replace("\"", "&quot;").replace("'", "&#39;")

    private fun authorizationErrorPage(message: String): String =
        "<!doctype html><html lang=\"pt-BR\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"><title>Autorização MCP</title><body style=\"font:16px system-ui;background:#101010;color:#eee;padding:24px\"><h2>Não foi possível iniciar o login</h2><p>${htmlEscape(message)}</p></body></html>"

    private fun authorizationPage(request: McpOAuthProvider.AuthorizationRequest, error: String? = null): String {
        fun hidden(key: String, value: String) = "<input type=\"hidden\" name=\"${htmlEscape(key)}\" value=\"${htmlEscape(value)}\">"
        val fields = mapOf(
            "client_id" to request.clientId, "redirect_uri" to request.redirectUri,
            "response_type" to "code", "state" to request.state,
            "code_challenge" to request.codeChallenge, "code_challenge_method" to "S256",
            "resource" to request.resource
        ).entries.joinToString("") { hidden(it.key, it.value) }
        val alert = if (error.isNullOrBlank()) "" else "<p role=\"alert\" style=\"color:#ff9999\">${htmlEscape(error)}</p>"
        return """<!doctype html>
<html lang="pt-BR"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Autorizar conexão MCP</title>
<style>body{margin:0;background:#101010;color:#eee;font:16px system-ui;display:grid;min-height:100vh;place-items:center}.card{width:min(440px,calc(100% - 40px));box-sizing:border-box;background:#1b1b1b;border:1px solid #383838;border-radius:16px;padding:24px}h1{font-size:22px;margin:0 0 8px}p{color:#bbb;line-height:1.5}.target{overflow-wrap:anywhere;color:#eee;background:#111;padding:10px;border-radius:8px;font-size:13px}label{display:block;margin:18px 0 8px}input{box-sizing:border-box;width:100%;padding:14px;background:#111;color:#fff;border:1px solid #555;border-radius:8px;font-size:16px}button{padding:13px 18px;border:0;border-radius:8px;font-weight:700;cursor:pointer}.approve{background:#eee;color:#111}.cancel{background:#333;color:#eee;margin-left:8px}</style></head>
<body><main class="card"><h1>Autorizar conexão MCP</h1><p><strong>${htmlEscape(request.clientName)}</strong> está solicitando acesso ao Forge3D.</p><p>O cliente poderá usar as ferramentas MCP conforme as permissões configuradas no aplicativo.</p><p>Redirecionamento após autorização:</p><div class="target">${htmlEscape(request.redirectUri)}</div>${alert}
<form method="post" action="/authorize">${fields}<label for="pairing_token">Token de pareamento do aplicativo</label><input id="pairing_token" name="pairing_token" type="password" autocomplete="off" required placeholder="Cole o token MCP aqui">
<div style="margin-top:20px"><button class="approve" name="decision" value="approve" type="submit">ACEITAR</button><button class="cancel" name="decision" value="cancel" type="submit" formnovalidate>CANCELAR</button></div></form>
<p style="font-size:12px;margin-top:20px">O token é usado apenas para autorizar esta conexão. Ele não é enviado ao cliente MCP.</p></main></body></html>"""
    }

    private fun decodeForm(raw: String): Map<String, String> =
        raw.split("&").filter { it.isNotBlank() }.associate { part ->
            java.net.URLDecoder.decode(part.substringBefore("="), "UTF-8") to
                java.net.URLDecoder.decode(part.substringAfter("=", ""), "UTF-8")
        }

    private fun externalOrigin(req: ParsedHttpRequest): String {
        val host = (req.headers["x-forwarded-host"] ?: req.headers["host"] ?: "localhost")
            .substringBefore(",").trim()
        val forwardedProto = req.headers["x-forwarded-proto"]
            ?.substringBefore(",")?.trim()?.lowercase()
        // Cloudflare Tunnel can forward the origin connection over HTTP even when
        // the public visitor used HTTPS. Cf-Visitor preserves the public scheme.
        val cloudflareScheme = req.headers["cf-visitor"]
            ?.let { Regex("""["']scheme["']\s*:\s*["'](https?)["']""", RegexOption.IGNORE_CASE).find(it)?.groupValues?.get(1)?.lowercase() }
        val proto = cloudflareScheme
            ?: forwardedProto
            ?: if (host.startsWith("localhost") || host.startsWith("127.0.0.1")) "http" else "https"
        val safeHost = host.takeIf { it.matches(Regex("^[A-Za-z0-9.\\-\\[\\]:]+$")) } ?: "localhost"
        return "$proto://$safeHost"
    }

    /**
     * Keeps OAuth resource validation stable behind reverse proxies and Cloudflare Tunnel.
     * The Host header seen by the Android origin can be localhost even when the public URL is HTTPS.
     */
    private fun configuredMcpEndpoint(rawUrl: String): Pair<String, String>? {
        val uri = runCatching { java.net.URI(rawUrl.trim()) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase()
        val host = uri.host?.takeIf { it.isNotBlank() } ?: return null
        if (scheme != "https" || uri.rawUserInfo != null || uri.rawQuery != null || uri.rawFragment != null) return null
        if (host.equals("localhost", ignoreCase = true) || host.endsWith(".local", ignoreCase = true)) return null

        val authority = uri.rawAuthority ?: return null
        val origin = "$scheme://$authority"
        val path = uri.rawPath.orEmpty().trimEnd('/')
        val endpointPath = when {
            path.endsWith("/mcp") -> path
            path.endsWith("/sse") -> path.removeSuffix("/sse") + "/mcp"
            path.isBlank() || path == "/" -> "/mcp"
            else -> "$path/mcp"
        }
        return origin to "$origin$endpointPath"
    }

    private fun writeRawResponse(output: OutputStream, status: Int, reason: String, contentType: String, body: ByteArray, extraHeaders: Map<String, String> = emptyMap()) {
        val headers = buildString {
            append("HTTP/1.1 $status $reason\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${body.size}\r\n")
            append("Cache-Control: no-store\r\n")
            append("X-Content-Type-Options: nosniff\r\n")
            extraHeaders.forEach { (name, value) -> append("$name: $value\r\n") }
            append("Connection: close\r\n\r\n")
        }
        output.write(headers.toByteArray(Charsets.ISO_8859_1))
        if (body.isNotEmpty()) output.write(body)
        output.flush()
    }

    companion object {
        // Streamable HTTP versions. 2024-11-05 is the legacy HTTP+SSE transport,
        // not a valid version for this server's POST /mcp transport.
        const val PROTOCOL_VERSION = "2025-11-25"
        private val SUPPORTED_PROTOCOL_VERSIONS = setOf("2025-11-25", "2025-06-18", "2025-03-26")
        private const val MAX_BODY_BYTES = 2 * 1024 * 1024 // 2 MB

        /** Detects the device's real local LAN IPv4 address for local testing/tunnel forwarding. */
        fun detectLocalIpv4(): String {
            return try {
                val interfaces = Collections.list(NetworkInterface.getNetworkInterfaces())
                for (intf in interfaces) {
                    if (!intf.isUp || intf.isLoopback) continue
                    for (addr in Collections.list(intf.inetAddresses)) {
                        if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                            return addr.hostAddress ?: continue
                        }
                    }
                }
                "127.0.0.1"
            } catch (_: Exception) {
                "127.0.0.1"
            }
        }

        /** Performs a real HTTPS probe against the user-configured public tunnel /health endpoint. */
        fun probePublicHttpsUrl(security: McpSecurityStore, rawUrl: String): Pair<Boolean, String> {
            val validated = security.validatePublicHttpsUrl(rawUrl)
            val uri = validated.getOrElse { return false to (it.message ?: "URL inválida.") }
            val cleanBase = uri.toString().trimEnd('/').removeSuffix("/mcp").removeSuffix("/sse")
            val healthUrl = "$cleanBase/health"

            // Quick Tunnel DNS records can become visible a few seconds after cloudflared
            // prints the hostname. A single immediate lookup incorrectly marks a valid
            // tunnel as unreachable with UnknownHostException.
            var lastError: Exception? = null
            repeat(8) { attempt ->
                var conn: HttpURLConnection? = null
                try {
                    conn = (URL(healthUrl).openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 5_000
                        readTimeout = 5_000
                        instanceFollowRedirects = false
                    }
                    val code = conn.responseCode
                    return if (code in 200..299) {
                        true to "HTTPS ativo e acessível ($code OK em /health)"
                    } else {
                        false to "Servidor respondeu HTTP $code (esperado 200 em /health)"
                    }
                } catch (e: Exception) {
                    lastError = e
                    if (attempt < 7) Thread.sleep(1_500L)
                } finally {
                    conn?.disconnect()
                }
            }
            val errorName = lastError?.javaClass?.simpleName ?: "UnknownError"
            return false to "Inacessível via HTTPS após aguardar propagação DNS: $errorName"
        }
    }
}
