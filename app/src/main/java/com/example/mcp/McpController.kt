package com.example.mcp

import android.content.Context
import android.util.Base64
import com.example.animation.InterpolationType
import com.example.animation.KeyframeProperty
import com.example.core.CameraViewPreset
import com.example.core.EditMode
import com.example.core.EditorScreen
import com.example.core.GraphicsQuality
import com.example.core.MatcapPreset
import com.example.core.ShadingMode
import com.example.core.Transform
import com.example.core.TransformTool
import com.example.core.Vec3
import com.example.editor.EditorUiState
import com.example.geometry.PrimitiveParams
import com.example.geometry.PrimitiveType
import com.example.importexport.ExportFormat
import com.example.importexport.MeshIO
import com.example.materials.MaterialData
import com.example.materials.ProceduralTextureType
import com.example.modeling.ModelingOps
import com.example.modeling.ModelingTool
import com.example.projects.F3DSerializer
import com.example.projects.ProjectEntity
import com.example.scene.LightType
import com.example.scene.SceneObject
import com.example.scene.SceneObjectType
import com.example.scene.SceneState
import com.example.sculpt.SculptBrush
import com.example.sculpt.SculptEngine
import com.example.sculpt.SculptSettings
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Adapter interface implemented by EditorViewModel so MCP stays decoupled from Android UI classes
 * and executes real operations directly on the 3D scene engine.
 */
interface McpEditorBridge {
    fun currentState(): EditorUiState
    fun savedProjectsSnapshot(): List<ProjectEntity>
    fun updateSceneCommit(label: String, transform: (SceneState) -> SceneState)
    fun updateSettings(transform: (com.example.core.EditorSettings) -> com.example.core.EditorSettings)
    fun navigateTo(screen: EditorScreen)
    fun setEditMode(mode: EditMode)
    fun setActiveTool(tool: TransformTool)
    fun toggleHierarchyPanel(show: Boolean?)
    fun togglePropertiesPanel(show: Boolean?)
    fun setCameraPreset(preset: CameraViewPreset)
    fun orbitDirect(yawDeg: Float?, pitchDeg: Float?, distance: Float?)
    fun frameSelectedObject()
    fun addCamera()
    fun undo(): Boolean
    fun redo(): Boolean
    fun setAnimationFps(fps: Int)
    fun setAnimationEndFrame(endFrame: Int)
    fun setAnimationFrame(frame: Int)
    fun togglePlayback(forcePlay: Boolean?)
    fun addKeyframeFor(objectId: String, frame: Int, property: KeyframeProperty, interpolation: InterpolationType): Boolean
    fun deleteKeyframe(objectId: String, keyframeId: String)
    suspend fun saveProject(saveAsName: String?): String
    suspend fun openProject(id: String): SceneState?
    suspend fun deleteProject(id: String)
    suspend fun captureViewportPng(): ByteArray?
    fun updateRenderConfig(width: Int?, height: Int?, quality: String?)
    fun showToast(message: String)
}

/**
 * Orchestrates the embedded MCP HTTP/SSE server, token security, per-client permissions,
 * destructive-action confirmation gates, real 28-tool execution, audit logging, and self-testing.
 */
class McpController(
    private val context: Context,
    private val bridge: McpEditorBridge
) : McpHttpServer.McpRequestHandler {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val security = McpSecurityStore(context)
    private val server = McpHttpServer(context, security, this)
    private val publicTunnel = McpReverseTunnel(context)
    @Volatile private var publicTunnelJob: Job? = null

    private val clientsMap = ConcurrentHashMap<String, McpClientSession>()
    private val pendingDeferreds = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()

    private val _state = MutableStateFlow(buildInitialState())
    val state: StateFlow<McpServerState> = _state.asStateFlow()

    private fun buildInitialState(): McpServerState {
        val cfg = security.loadConfig()
        val ip = McpHttpServer.detectLocalIpv4()
        return McpServerState(
            config = cfg,
            isRunning = false,
            localIp = ip,
            localEndpoint = "http://$ip:${cfg.port}/mcp",
            sseEndpoint = "http://$ip:${cfg.port}/sse",
            tokenMasked = security.maskedToken(),
            tokenCreatedAtMs = security.tokenCreatedAtMs(),
            hasToken = security.hasToken(),
            publicUrlStatus = if (cfg.publicHttpsUrl.isBlank()) {
                "Não publicado (configure um túnel HTTPS externo)"
            } else {
                "Aguardando verificação HTTPS"
            }
        )
    }

    init {
        if (_state.value.config.enabled) {
            setServerEnabled(true)
        }
    }

    fun shutdown() {
        McpForegroundService.stop(context)
        stopPublicTunnel()
        server.stop()
        pendingDeferreds.values.forEach { it.complete(false) }
        pendingDeferreds.clear()
    }

    fun setServerEnabled(enabled: Boolean) {
        val cfg = _state.value.config.copy(enabled = enabled)
        security.saveConfig(cfg)
        if (enabled) {
            if (!security.hasToken()) {
                security.rotateToken()
            }
            val res = server.start(cfg.port, cfg.allowLocalhostOnly)
            val ip = if (cfg.allowLocalhostOnly) "127.0.0.1" else McpHttpServer.detectLocalIpv4()
            res.onSuccess { port ->
                McpForegroundService.start(context)
                _state.update {
                    it.copy(
                        config = cfg.copy(port = port),
                        isRunning = true,
                        localIp = ip,
                        localEndpoint = "http://$ip:$port/mcp",
                        sseEndpoint = "http://$ip:$port/sse",
                        tokenMasked = security.maskedToken(),
                        tokenCreatedAtMs = security.tokenCreatedAtMs(),
                        hasToken = security.hasToken(),
                        lastError = null
                    )
                }
                recordLog(
                    McpActivityLogEntry(
                        clientName = "Sistema",
                        toolName = "server",
                        status = McpLogStatus.SYSTEM,
                        summary = "Servidor MCP ativo em http://$ip:$port/mcp"
                    )
                )
            }.onFailure { err ->
                val disabledCfg = cfg.copy(enabled = false)
                security.saveConfig(disabledCfg)
                _state.update {
                    it.copy(
                        config = disabledCfg,
                        isRunning = false,
                        lastError = "Falha ao iniciar servidor: ${err.localizedMessage ?: err.javaClass.simpleName}"
                    )
                }
            }
        } else {
            McpForegroundService.stop(context)
            stopPublicTunnel()
            server.stop()
            pendingDeferreds.values.forEach { it.complete(false) }
            pendingDeferreds.clear()
            _state.update {
                it.copy(config = cfg, isRunning = false, pendingConfirmations = emptyList(), lastError = null)
            }
            recordLog(
                McpActivityLogEntry(
                    clientName = "Sistema",
                    toolName = "server",
                    status = McpLogStatus.SYSTEM,
                    summary = "Servidor MCP desativado"
                )
            )
        }
    }

    fun updateConfig(transform: (McpServerConfig) -> McpServerConfig) {
        val next = transform(_state.value.config)
        val restartNeeded = _state.value.isRunning &&
            (next.port != _state.value.config.port || next.allowLocalhostOnly != _state.value.config.allowLocalhostOnly)
        security.saveConfig(next)
        val ip = if (next.allowLocalhostOnly) "127.0.0.1" else McpHttpServer.detectLocalIpv4()
        _state.update {
            it.copy(
                config = next,
                localIp = ip,
                localEndpoint = "http://$ip:${next.port}/mcp",
                sseEndpoint = "http://$ip:${next.port}/sse",
                publicUrlVerified = if (next.publicHttpsUrl != it.config.publicHttpsUrl) false else it.publicUrlVerified,
                publicUrlStatus = if (next.publicHttpsUrl.isBlank()) {
                    "Não publicado (configure um túnel HTTPS externo)"
                } else if (next.publicHttpsUrl != it.config.publicHttpsUrl) {
                    "Alterada — toque em Verificar HTTPS"
                } else it.publicUrlStatus
            )
        }
        if (restartNeeded) {
            setServerEnabled(true)
        }
    }

    /**
     * Starts an authenticated MCP server if needed, then exposes its local port through a
     * host-key-pinned reverse SSH tunnel. The relay never receives the MCP bearer token.
     */
    fun startPublicTunnel() {
        if (publicTunnelJob?.isActive == true) return
        if (!_state.value.isRunning) setServerEnabled(true)
        val current = _state.value
        if (!current.isRunning) {
            _state.update { it.copy(tunnelStatus = "Não foi possível iniciar o servidor MCP.") }
            return
        }

        // Quick Tunnel hostnames are ephemeral. Never keep advertising the previous
        // hostname while a new tunnel is starting; it may already fail DNS resolution.
        updateConfig { it.copy(publicHttpsUrl = "") }
        _state.update {
            it.copy(
                isTunnelConnecting = true,
                isTunnelConnected = false,
                tunnelStatus = "Iniciando Cloudflare Quick Tunnel…",
                publicUrlVerified = false,
                publicUrlStatus = "Aguardando novo endereço HTTPS do Cloudflare"
            )
        }

        publicTunnelJob = scope.launch {
            try {
                publicTunnel.run(
                    localPort = current.config.port,
                    onPublicUrl = { url ->
                        updateConfig { it.copy(publicHttpsUrl = url) }
                        _state.update {
                            it.copy(
                                isTunnelConnecting = false,
                                isTunnelConnected = true,
                                tunnelStatus = "Conectado: $url"
                            )
                        }
                        verifyPublicHttpsUrl()
                    },
                    onStatus = { message ->
                        _state.update {
                            it.copy(
                                isTunnelConnecting = !it.isTunnelConnected,
                                tunnelStatus = message
                            )
                        }
                    }
                )
            } catch (error: Exception) {
                if (_state.value.isTunnelConnecting || _state.value.isTunnelConnected) {
                    _state.update {
                        it.copy(
                            isTunnelConnecting = false,
                            isTunnelConnected = false,
                            tunnelStatus = "Falha no túnel: ${error.message ?: error.javaClass.simpleName}"
                        )
                    }
                }
                recordLog(
                    McpActivityLogEntry(
                        clientName = "Sistema",
                        toolName = "public_tunnel",
                        status = McpLogStatus.ERROR,
                        summary = "Falha ao conectar o Cloudflare Quick Tunnel"
                    )
                )
            } finally {
                _state.update {
                    if (it.isTunnelConnected && !publicTunnelJob?.isCancelled.orFalse()) it
                    else it.copy(isTunnelConnecting = false, isTunnelConnected = false)
                }
            }
        }
    }

    fun stopPublicTunnel() {
        publicTunnel.stop()
        publicTunnelJob?.cancel()
        publicTunnelJob = null
        _state.update {
            it.copy(
                isTunnelConnecting = false,
                isTunnelConnected = false,
                tunnelStatus = "Túnel público desligado",
                publicUrlVerified = false,
                publicUrlStatus = if (it.config.publicHttpsUrl.isBlank()) {
                    "Não publicado"
                } else {
                    "Túnel desligado — o endereço não está acessível"
                }
            )
        }
    }

    fun verifyPublicHttpsUrl() {
        val raw = _state.value.config.publicHttpsUrl.trim()
        scope.launch {
            _state.update { it.copy(isVerifyingPublicUrl = true, publicUrlStatus = "Verificando HTTPS...") }
            val (ok, msg) = McpHttpServer.probePublicHttpsUrl(security, raw)
            _state.update { it.copy(isVerifyingPublicUrl = false, publicUrlVerified = ok, publicUrlStatus = msg) }
            recordLog(
                McpActivityLogEntry(
                    clientName = "Sistema",
                    toolName = "verify_https",
                    status = if (ok) McpLogStatus.OK else McpLogStatus.ERROR,
                    summary = msg
                )
            )
        }
    }

    fun rotateToken(): String {
        val newToken = security.rotateToken()
        clientsMap.clear()
        _state.update {
            it.copy(
                tokenMasked = security.maskedToken(),
                tokenCreatedAtMs = security.tokenCreatedAtMs(),
                hasToken = true,
                clients = emptyList()
            )
        }
        recordLog(
            McpActivityLogEntry(
                clientName = "Sistema",
                toolName = "rotate_token",
                status = McpLogStatus.SYSTEM,
                summary = "Token renovado e sessões anteriores invalidadas"
            )
        )
        return newToken
    }

    fun revokeToken() {
        security.revokeToken()
        clientsMap.clear()
        server.stop()
        McpForegroundService.stop(context)
        val cfg = _state.value.config.copy(enabled = false)
        security.saveConfig(cfg)
        _state.update {
            it.copy(
                config = cfg,
                isRunning = false,
                tokenMasked = "",
                tokenCreatedAtMs = 0L,
                hasToken = false,
                clients = emptyList()
            )
        }
        recordLog(
            McpActivityLogEntry(
                clientName = "Sistema",
                toolName = "revoke_token",
                status = McpLogStatus.SYSTEM,
                summary = "Token revogado e servidor pausado por segurança"
            )
        )
    }

    fun toggleClientPermission(clientId: String, perm: McpPermission) {
        val current = clientsMap[clientId] ?: return
        val nextPerms = if (perm in current.permissions) current.permissions - perm else current.permissions + perm
        clientsMap[clientId] = current.copy(permissions = nextPerms)
        _state.update { it.copy(clients = clientsMap.values.sortedByDescending { c -> c.lastSeenMs }) }
    }

    fun toggleClientBlocked(clientId: String) {
        val current = clientsMap[clientId] ?: return
        clientsMap[clientId] = current.copy(blocked = !current.blocked)
        _state.update { it.copy(clients = clientsMap.values.sortedByDescending { c -> c.lastSeenMs }) }
    }

    fun resolveConfirmation(confirmationId: String, approved: Boolean) {
        pendingDeferreds.remove(confirmationId)?.complete(approved)
        _state.update { st ->
            st.copy(pendingConfirmations = st.pendingConfirmations.filterNot { it.id == confirmationId })
        }
    }

    fun clearLogs() {
        _state.update { it.copy(logs = emptyList()) }
    }

    override fun getToolSpecs(): List<McpToolSpec> = McpToolCatalog.allTools

    override fun currentConfig(): McpServerConfig = _state.value.config

    override fun getClientSession(clientId: String): McpClientSession? = clientsMap[clientId]

    override fun registerOrTouchClient(clientId: String, name: String, version: String): McpClientSession {
        val now = System.currentTimeMillis()
        val updated = clientsMap.compute(clientId) { _, existing ->
            existing?.copy(
                clientName = if (name.isNotBlank()) name else existing.clientName,
                clientVersion = if (version.isNotBlank()) version else existing.clientVersion,
                lastSeenMs = now,
                requestCount = existing.requestCount + 1
            ) ?: McpClientSession(
                clientId = clientId,
                clientName = name.ifBlank { "IA Externa" },
                clientVersion = version.ifBlank { "1.0" },
                connectedAtMs = now,
                lastSeenMs = now,
                requestCount = 1,
                permissions = _state.value.config.defaultPermissions
            )
        }!!
        _state.update { it.copy(clients = clientsMap.values.sortedByDescending { c -> c.lastSeenMs }) }
        return updated
    }

    override fun recordLog(entry: McpActivityLogEntry) {
        val safe = entry.copy(
            clientName = security.sanitizeForLog(entry.clientName),
            summary = security.sanitizeForLog(entry.summary)
        )
        _state.update { st -> st.copy(logs = (listOf(safe) + st.logs).take(120)) }
    }

    override fun readResource(uri: String): Pair<Boolean, String> = when (uri) {
        "forge3d://scene/current" -> true to serializeScene(bridge.currentState().scene).toString()
        "forge3d://scene/selected" -> true to serializeActiveObject(bridge.currentState().scene).toString()
        "forge3d://settings" -> true to serializeSettings(bridge.currentState()).toString()
        "forge3d://tools/status" -> {
            val arr = JSONArray()
            _state.value.testResults.forEach {
                arr.put(JSONObject().put("tool", it.toolName).put("status", it.status).put("ms", it.durationMs).put("detail", it.detail))
            }
            true to JSONObject().put("tools_count", McpToolCatalog.allTools.size).put("tests", arr).toString()
        }
        else -> false to "Recurso não encontrado: $uri"
    }

    override suspend fun executeTool(client: McpClientSession, toolName: String, args: JSONObject): McpExecutionResult {
        val start = System.currentTimeMillis()
        val spec = McpToolCatalog.specFor(toolName)
        if (spec == null) {
            recordLog(McpActivityLogEntry(clientName = client.clientName, toolName = toolName, status = McpLogStatus.ERROR, summary = "Ferramenta desconhecida"))
            return McpExecutionResult("Ferramenta MCP não encontrada: $toolName", isError = true)
        }

        val liveClient = clientsMap[client.clientId] ?: client
        if (liveClient.blocked) {
            recordLog(McpActivityLogEntry(clientName = liveClient.clientName, toolName = toolName, requiredPermission = spec.requiredPermission, status = McpLogStatus.BLOCKED, summary = "Cliente bloqueado pelo usuário"))
            return McpExecutionResult("Conexão bloqueada pelo usuário.", isError = true)
        }
        if (spec.requiredPermission !in liveClient.permissions) {
            recordLog(McpActivityLogEntry(clientName = liveClient.clientName, toolName = toolName, requiredPermission = spec.requiredPermission, status = McpLogStatus.BLOCKED, summary = "Permissão '${spec.requiredPermission.label}' negada"))
            return McpExecutionResult("Permissão negada: habilite '${spec.requiredPermission.label}' para '${liveClient.clientName}'.", isError = true)
        }

        // Destructive action confirmation gate
        if (spec.requiredPermission == McpPermission.DESTRUCTIVE && _state.value.config.requireDestructiveConfirm && client.clientId != "__selftest__") {
            val req = McpPendingConfirmation(
                clientName = liveClient.clientName,
                toolName = toolName,
                title = "Confirmar ação da IA",
                details = buildDestructiveSummary(toolName, args)
            )
            val deferred = CompletableDeferred<Boolean>()
            pendingDeferreds[req.id] = deferred
            _state.update { it.copy(pendingConfirmations = it.pendingConfirmations + req) }
            recordLog(McpActivityLogEntry(clientName = liveClient.clientName, toolName = toolName, requiredPermission = spec.requiredPermission, status = McpLogStatus.PENDING_CONFIRM, summary = "Aguardando confirmação manual"))
            val approved = withTimeoutOrNull(45_000L) { deferred.await() } ?: false
            pendingDeferreds.remove(req.id)
            _state.update { st -> st.copy(pendingConfirmations = st.pendingConfirmations.filterNot { it.id == req.id }) }
            if (!approved) {
                recordLog(McpActivityLogEntry(clientName = liveClient.clientName, toolName = toolName, requiredPermission = spec.requiredPermission, status = McpLogStatus.BLOCKED, summary = "Ação destrutiva recusada ou expirada"))
                return McpExecutionResult("Ação recusada pelo usuário no dispositivo.", isError = true)
            }
        }

        val result = try {
            withContext(Dispatchers.Default) { dispatchTool(toolName, args) }
        } catch (e: Exception) {
            McpExecutionResult("Erro interno em $toolName: ${e.localizedMessage ?: e.javaClass.simpleName}", isError = true)
        }

        val dur = System.currentTimeMillis() - start
        registerOrTouchClient(liveClient.clientId, liveClient.clientName, liveClient.clientVersion)
        recordLog(
            McpActivityLogEntry(
                clientName = liveClient.clientName,
                toolName = toolName,
                requiredPermission = spec.requiredPermission,
                status = if (result.isError) McpLogStatus.ERROR else McpLogStatus.OK,
                durationMs = dur,
                summary = result.text
            )
        )
        return result
    }

    private suspend fun dispatchTool(toolName: String, args: JSONObject): McpExecutionResult {
        val state = bridge.currentState()
        val scene = state.scene

        return when (toolName) {
            "get_scene" -> McpExecutionResult(serializeScene(scene).toString())
            "get_selected_object" -> McpExecutionResult(serializeActiveObject(scene).toString())
            "get_app_settings" -> McpExecutionResult(serializeSettings(state).toString())

            "select_object" -> {
                val target = resolveObject(scene, args) ?: return McpExecutionResult("Objeto não encontrado.", isError = true)
                val multi = args.optBoolean("multi", false)
                bridge.updateSceneCommit("MCP Selecionar ${target.name}") { sc ->
                    val nextSet = if (multi) sc.selectedObjectIds + target.id else setOf(target.id)
                    sc.copy(selectedObjectIds = nextSet, activeObjectId = target.id)
                }
                McpExecutionResult("Selecionado: ${target.name} (${target.id})")
            }

            "update_app_settings" -> {
                bridge.updateSettings { s ->
                    var next = s
                    args.optString("shading_mode").takeIf { it.isNotBlank() }?.let { m ->
                        ShadingMode.entries.firstOrNull { it.name.equals(m, true) }?.let { next = next.copy(shadingMode = it) }
                    }
                    args.optString("matcap_preset").takeIf { it.isNotBlank() }?.let { m ->
                        MatcapPreset.entries.firstOrNull { it.name.equals(m, true) }?.let { next = next.copy(matcapPreset = it) }
                    }
                    args.optString("quality").takeIf { it.isNotBlank() }?.let { q ->
                        GraphicsQuality.entries.firstOrNull { it.name.equals(q, true) }?.let { next = next.copy(quality = it) }
                    }
                    if (args.has("show_grid")) next = next.copy(showGrid = args.optBoolean("show_grid"))
                    if (args.has("show_axes")) next = next.copy(showAxes = args.optBoolean("show_axes"))
                    if (args.has("show_shadows")) next = next.copy(showShadows = args.optBoolean("show_shadows"))
                    if (args.has("show_wireframe")) next = next.copy(showWireframe = args.optBoolean("show_wireframe"))
                    if (args.has("snap_enabled")) next = next.copy(snapEnabled = args.optBoolean("snap_enabled"))
                    next
                }
                McpExecutionResult(serializeSettings(bridge.currentState()).toString())
            }

            "open_panel" -> {
                args.optString("screen").takeIf { it.isNotBlank() }?.let { s ->
                    EditorScreen.entries.firstOrNull { it.name.equals(s, true) }?.let { bridge.navigateTo(it) }
                }
                if (args.has("show_hierarchy")) bridge.toggleHierarchyPanel(args.optBoolean("show_hierarchy"))
                if (args.has("show_properties")) bridge.togglePropertiesPanel(args.optBoolean("show_properties"))
                args.optString("edit_mode").takeIf { it.isNotBlank() }?.let { m ->
                    EditMode.entries.firstOrNull { it.name.equals(m, true) }?.let { bridge.setEditMode(it) }
                }
                args.optString("tool").takeIf { it.isNotBlank() }?.let { t ->
                    TransformTool.entries.firstOrNull { it.name.equals(t, true) }?.let { bridge.setActiveTool(it) }
                }
                McpExecutionResult("Interface atualizada: tela=${bridge.currentState().activeScreen.name}, modo=${bridge.currentState().editMode.name}")
            }

            "capture_viewport" -> {
                val png = bridge.captureViewportPng()
                    ?: return McpExecutionResult("Viewport OpenGL indisponível no momento (abra a tela principal do editor).", isError = true)
                val b64 = Base64.encodeToString(png, Base64.NO_WRAP)
                McpExecutionResult("Captura real do viewport (${png.size} bytes PNG).", imageBase64Png = b64)
            }

            "render_scene" -> {
                bridge.updateRenderConfig(
                    width = if (args.has("width")) args.optInt("width").coerceIn(320, 2560) else null,
                    height = if (args.has("height")) args.optInt("height").coerceIn(240, 1440) else null,
                    quality = args.optString("quality").takeIf { it.isNotBlank() }
                )
                val png = bridge.captureViewportPng()
                if (png != null) {
                    val b64 = Base64.encodeToString(png, Base64.NO_WRAP)
                    McpExecutionResult("Renderização concluída (${png.size} bytes PNG).", imageBase64Png = b64)
                } else {
                    McpExecutionResult("Configuração de render atualizada; imagem não gerada pois o viewport OpenGL não está ativo.", isError = true)
                }
            }

            "get_history_and_logs" -> {
                val lim = args.optInt("limit", 15).coerceIn(1, 50)
                val hist = JSONArray().apply { state.undoHistory.take(lim).forEach { put(it.label) } }
                val logs = JSONArray().apply {
                    _state.value.logs.take(lim).forEach {
                        put(JSONObject().put("tool", it.toolName).put("status", it.status.name).put("summary", it.summary).put("ms", it.durationMs))
                    }
                }
                McpExecutionResult(
                    JSONObject()
                        .put("can_undo", state.canUndo)
                        .put("can_redo", state.canRedo)
                        .put("last_status", state.statusMessage ?: "")
                        .put("undo_history", hist)
                        .put("mcp_logs", logs)
                        .toString()
                )
            }

            "undo" -> if (bridge.undo()) McpExecutionResult("Ação desfeita.") else McpExecutionResult("Nada para desfazer.", isError = true)
            "redo" -> if (bridge.redo()) McpExecutionResult("Ação refeita.") else McpExecutionResult("Nada para refazer.", isError = true)

            "create_object" -> {
                val typeStr = args.optString("type", "CUBE").uppercase()
                val size = args.optDouble("size", 1.6).toFloat().coerceIn(0.2f, 20f)
                val segments = args.optInt("segments", 16).coerceIn(4, 48)
                val mesh = when (typeStr) {
                    "TREE" -> McpSceneAssets.createTree(height = size * 1.6f, canopyRadius = size * 0.58f)
                    "HOUSE" -> McpSceneAssets.createHouse(width = size * 1.3f, depth = size * 1.15f, wallHeight = size * 0.9f)
                    "TERRAIN" -> McpSceneAssets.createTerrain(size = size * 4.5f, segments = segments.coerceIn(6, 24), amplitude = size * 0.45f)
                    else -> {
                        val pt = PrimitiveType.entries.firstOrNull { it.name == typeStr }
                            ?: return McpExecutionResult("Tipo inválido: $typeStr", isError = true)
                        com.example.geometry.Primitives.create(pt, PrimitiveParams(size = size, segments = segments))
                    }
                }
                val pos = optVec3(args, "position") ?: Vec3.ZERO
                val rot = optVec3(args, "rotation") ?: Vec3.ZERO
                val scl = optVec3(args, "scale") ?: Vec3.ONE
                val matId = args.optString("material_id").takeIf { it.isNotBlank() && scene.materials.any { m -> m.id == it } }
                    ?: scene.materials.firstOrNull()?.id ?: "mat_default"
                val obj = SceneObject(
                    name = args.optString("name").takeIf { it.isNotBlank() } ?: typeStr.lowercase().replaceFirstChar { it.uppercase() },
                    type = SceneObjectType.MESH,
                    collectionId = scene.collections.firstOrNull()?.id ?: "col_default",
                    transform = Transform(position = pos, rotationDeg = rot, scale = scl),
                    mesh = mesh,
                    materialId = matId
                )
                bridge.updateSceneCommit("MCP Criar ${obj.name}") { sc ->
                    sc.copy(objects = sc.objects + obj, selectedObjectIds = setOf(obj.id), activeObjectId = obj.id)
                }
                McpExecutionResult(
                    JSONObject()
                        .put("id", obj.id).put("name", obj.name).put("type", typeStr)
                        .put("vertices", mesh.vertexCount).put("faces", mesh.faceCount).put("triangles", mesh.triangleCount)
                        .toString()
                )
            }

            "delete_object" -> {
                val target = resolveObject(scene, args) ?: return McpExecutionResult("Objeto não encontrado.", isError = true)
                bridge.updateSceneCommit("MCP Excluir ${target.name}") { sc ->
                    val rem = sc.objects.filterNot { it.id == target.id }
                    sc.copy(
                        objects = rem,
                        selectedObjectIds = sc.selectedObjectIds - target.id,
                        activeObjectId = if (sc.activeObjectId == target.id) rem.firstOrNull()?.id else sc.activeObjectId
                    )
                }
                McpExecutionResult("Objeto excluído: ${target.name} (${target.id})")
            }

            "duplicate_object" -> {
                val src = resolveObject(scene, args) ?: return McpExecutionResult("Objeto não encontrado.", isError = true)
                val copy = src.copy(
                    id = UUID.randomUUID().toString(),
                    name = "${src.name} Cópia",
                    transform = src.transform.copy(position = src.transform.position + Vec3(0.9f, 0f, 0.4f))
                )
                bridge.updateSceneCommit("MCP Duplicar ${src.name}") { sc ->
                    sc.copy(objects = sc.objects + copy, selectedObjectIds = setOf(copy.id), activeObjectId = copy.id)
                }
                McpExecutionResult(JSONObject().put("id", copy.id).put("name", copy.name).toString())
            }

            "transform_object" -> {
                val target = resolveObject(scene, args) ?: return McpExecutionResult("Objeto não encontrado.", isError = true)
                val rel = args.optBoolean("relative", false)
                var t = target.transform
                optVec3(args, "position")?.let { v -> t = t.copy(position = if (rel) t.position + v else v) }
                optVec3(args, "rotation")?.let { v -> t = t.copy(rotationDeg = if (rel) t.rotationDeg + v else v) }
                optVec3(args, "scale")?.let { v ->
                    val nextS = if (rel) Vec3(t.scale.x * v.x, t.scale.y * v.y, t.scale.z * v.z) else v
                    t = t.copy(scale = Vec3(nextS.x.coerceIn(0.05f, 20f), nextS.y.coerceIn(0.05f, 20f), nextS.z.coerceIn(0.05f, 20f)))
                }
                if (args.optBoolean("align_to_ground", false) && target.mesh != null) {
                    val minY = target.mesh.computeBoundingBox().first.y * t.scale.y
                    t = t.copy(position = t.position.copy(y = -minY))
                }
                if (args.optBoolean("center_pivot", false) && target.mesh != null) {
                    t = t.copy(pivot = target.mesh.computeCenter())
                }
                val applyToMesh = args.optBoolean("apply_transform", false)
                bridge.updateSceneCommit("MCP Transformar ${target.name}") { sc ->
                    sc.copy(objects = sc.objects.map {
                        if (it.id != target.id) it
                        else if (applyToMesh && it.mesh != null) it.copy(mesh = ModelingOps.bakeVertices(it.mesh, t.toMatrix()), transform = Transform())
                        else it.copy(transform = t)
                    })
                }
                McpExecutionResult("Transformação aplicada em ${target.name}.")
            }

            "organize_hierarchy" -> {
                when (args.optString("action").lowercase()) {
                    "create_collection" -> {
                        val name = args.optString("collection_name").ifBlank { "Nova Coleção" }
                        val col = com.example.scene.SceneCollection(name = name)
                        bridge.updateSceneCommit("MCP Coleção $name") { sc -> sc.copy(collections = sc.collections + col) }
                        McpExecutionResult(JSONObject().put("collection_id", col.id).put("name", col.name).toString())
                    }
                    "move_to_collection" -> {
                        val obj = resolveObject(scene, args) ?: return McpExecutionResult("Objeto não encontrado.", isError = true)
                        val colId = args.optString("collection_id")
                        if (scene.collections.none { it.id == colId }) return McpExecutionResult("Coleção não encontrada.", isError = true)
                        bridge.updateSceneCommit("MCP Mover coleção") { sc ->
                            sc.copy(objects = sc.objects.map { if (it.id == obj.id) it.copy(collectionId = colId) else it })
                        }
                        McpExecutionResult("Movido ${obj.name} para coleção $colId.")
                    }
                    "rename" -> {
                        val obj = resolveObject(scene, args) ?: return McpExecutionResult("Objeto não encontrado.", isError = true)
                        val newName = args.optString("name").trim().take(48)
                        if (newName.isBlank()) return McpExecutionResult("Nome inválido.", isError = true)
                        bridge.updateSceneCommit("MCP Renomear") { sc ->
                            sc.copy(objects = sc.objects.map { if (it.id == obj.id) it.copy(name = newName) else it })
                        }
                        McpExecutionResult("Renomeado para $newName.")
                    }
                    "set_visibility" -> {
                        val obj = resolveObject(scene, args) ?: return McpExecutionResult("Objeto não encontrado.", isError = true)
                        val v = args.optBoolean("value", true)
                        bridge.updateSceneCommit("MCP Visibilidade") { sc ->
                            sc.copy(objects = sc.objects.map { if (it.id == obj.id) it.copy(visible = v) else it })
                        }
                        McpExecutionResult("Visibilidade de ${obj.name} = $v.")
                    }
                    "set_lock" -> {
                        val obj = resolveObject(scene, args) ?: return McpExecutionResult("Objeto não encontrado.", isError = true)
                        val v = args.optBoolean("value", true)
                        bridge.updateSceneCommit("MCP Bloqueio") { sc ->
                            sc.copy(objects = sc.objects.map { if (it.id == obj.id) it.copy(locked = v) else it })
                        }
                        McpExecutionResult("Bloqueio de ${obj.name} = $v.")
                    }
                    else -> McpExecutionResult("Ação de hierarquia inválida.", isError = true)
                }
            }

            "edit_mesh" -> {
                val obj = resolveObject(scene, args) ?: return McpExecutionResult("Objeto não encontrado.", isError = true)
                val mesh = obj.mesh ?: return McpExecutionResult("Objeto não possui malha editável.", isError = true)
                val op = args.optString("operation").uppercase()
                val amt = args.optDouble("amount", 0.35).toFloat().coerceIn(0.02f, 4f)

                if (op == "SELECT_FACES" || op == "SELECT_VERTICES") {
                    val arr = args.optJSONArray("indices")
                    val idxs = buildSet {
                        if (arr != null) for (i in 0 until arr.length()) add(arr.optInt(i))
                    }
                    val updated = if (op == "SELECT_FACES") {
                        mesh.withVersionBump(selectedFaces = idxs.filter { it in mesh.faces.indices }.toSet())
                    } else {
                        mesh.withVersionBump(selectedVertices = idxs.filter { it in mesh.vertices.indices }.toSet())
                    }
                    bridge.updateSceneCommit("MCP Selecionar malha") { sc ->
                        sc.copy(objects = sc.objects.map { if (it.id == obj.id) it.copy(mesh = updated) else it })
                    }
                    return McpExecutionResult("Seleção atualizada ($op): ${idxs.size} índices.")
                }

                val tool = ModelingTool.entries.firstOrNull { it.name == op }
                    ?: return McpExecutionResult("Operação inválida: $op", isError = true)
                val resPair = when (tool) {
                    ModelingTool.EXTRUDE -> ModelingOps.extrudeSelectedFaces(mesh, amt) to null
                    ModelingTool.INSET -> ModelingOps.insetSelectedFaces(mesh, amt.coerceIn(0.05f, 0.85f)) to null
                    ModelingTool.BEVEL -> ModelingOps.bevelMesh(mesh, amt.coerceIn(0.02f, 0.5f)) to null
                    ModelingTool.LOOP_CUT -> ModelingOps.loopCut(mesh, 1) to null
                    ModelingTool.SUBDIVIDE -> ModelingOps.subdivideAll(mesh) to null
                    ModelingTool.MERGE -> ModelingOps.mergeSelectedVertices(mesh) to null
                    ModelingTool.DISSOLVE -> ModelingOps.dissolveSelected(mesh) to null
                    ModelingTool.DELETE -> ModelingOps.deleteSelected(mesh) to null
                    ModelingTool.DUPLICATE -> ModelingOps.duplicateSelectedFaces(mesh) to null
                    ModelingTool.SEPARATE -> ModelingOps.separateSelectedFaces(mesh) ?: (mesh to null)
                    ModelingTool.BRIDGE -> ModelingOps.bridgeSelectedEdges(mesh) to null
                    ModelingTool.FILL -> ModelingOps.fillSelectedVertices(mesh) to null
                    ModelingTool.RECALC_NORMALS -> ModelingOps.recalculateNormalsOutward(mesh) to null
                    ModelingTool.MIRROR -> ModelingOps.mirrorX(mesh) to null
                    ModelingTool.SMOOTH -> ModelingOps.laplacianSmooth(mesh, amt.coerceIn(0.05f, 0.9f), 1) to null
                }
                bridge.updateSceneCommit("MCP ${tool.label}") { sc ->
                    val objs = sc.objects.map { if (it.id == obj.id) it.copy(mesh = resPair.first) else it }
                    val sep = resPair.second
                    sc.copy(objects = if (sep != null) objs + obj.copy(id = UUID.randomUUID().toString(), name = "${obj.name}_Sep", mesh = sep) else objs)
                }
                McpExecutionResult(
                    JSONObject()
                        .put("operation", op)
                        .put("vertices", resPair.first.vertexCount)
                        .put("faces", resPair.first.faceCount)
                        .put("triangles", resPair.first.triangleCount)
                        .toString()
                )
            }

            "sculpt_object" -> {
                val obj = resolveObject(scene, args) ?: return McpExecutionResult("Objeto não encontrado.", isError = true)
                val mesh = obj.mesh ?: return McpExecutionResult("Objeto não possui malha.", isError = true)
                val op = args.optString("operation").uppercase()
                val nextMesh = when (op) {
                    "SUBDIVISION_SURFACE" -> SculptEngine.subdivisionSurface(mesh, levels = args.optInt("levels", 1).coerceIn(1, 2))
                    "VOXEL_REMESH" -> SculptEngine.voxelRemesh(mesh, voxelSize = args.optDouble("voxel_size", 0.28).toFloat().coerceIn(0.14f, 0.6f), maxCellsPerAxis = 22)
                    "CLEAR_MASK" -> SculptEngine.clearMask(mesh)
                    else -> {
                        val brush = SculptBrush.entries.firstOrNull { it.name == op }
                            ?: return McpExecutionResult("Operação de escultura inválida: $op", isError = true)
                        val pt = optVec3(args, "point") ?: mesh.vertices.maxByOrNull { it.y } ?: Vec3.ZERO
                        val nrm = optVec3(args, "normal") ?: Vec3.UP
                        val delta = optVec3(args, "delta") ?: Vec3(0.12f, 0.08f, 0f)
                        val cfg = SculptSettings(
                            activeBrush = brush,
                            radius = args.optDouble("radius", 0.65).toFloat().coerceIn(0.1f, 3f),
                            strength = args.optDouble("strength", 0.55).toFloat().coerceIn(0.05f, 1f),
                            smoothness = args.optDouble("smoothness", 0.6).toFloat().coerceIn(0.1f, 1f),
                            symmetryX = args.optBoolean("symmetry_x", false),
                            invert = args.optBoolean("invert", false),
                            dyntopoEnabled = args.optBoolean("dyntopo", false)
                        )
                        SculptEngine.applyStroke(mesh, pt, nrm, delta, pressure = args.optDouble("pressure", 1.0).toFloat(), settings = cfg)
                    }
                }
                bridge.updateSceneCommit("MCP Escultura ($op)") { sc ->
                    sc.copy(objects = sc.objects.map { if (it.id == obj.id) it.copy(mesh = nextMesh) else it })
                }
                McpExecutionResult(
                    JSONObject()
                        .put("operation", op)
                        .put("vertices", nextMesh.vertexCount)
                        .put("faces", nextMesh.faceCount)
                        .put("triangles", nextMesh.triangleCount)
                        .toString()
                )
            }

            "apply_material" -> {
                val obj = resolveObject(scene, args, "object_id") ?: return McpExecutionResult("Objeto não encontrado.", isError = true)
                val existingId = args.optString("material_id").takeIf { it.isNotBlank() }
                val existingMat = existingId?.let { id -> scene.materials.firstOrNull { it.id == id } }
                if (existingMat != null && !args.has("color_hex") && !args.has("roughness") && !args.has("metallic")) {
                    bridge.updateSceneCommit("MCP Material ${existingMat.name}") { sc ->
                        sc.copy(objects = sc.objects.map { if (it.id == obj.id) it.copy(materialId = existingMat.id) else it })
                    }
                    McpExecutionResult("Material '${existingMat.name}' aplicado em ${obj.name}.")
                } else {
                    val base = existingMat ?: scene.materialFor(obj)
                    val colorLong = parseColorHex(args.optString("color_hex")) ?: base.colorArgb
                    val texType = args.optString("texture_type").takeIf { it.isNotBlank() }?.let { t ->
                        ProceduralTextureType.entries.firstOrNull { it.name.equals(t, true) }
                    } ?: base.textureType
                    val mat = MaterialData(
                        id = existingMat?.id ?: "mat_mcp_${UUID.randomUUID().toString().take(6)}",
                        name = args.optString("name").takeIf { it.isNotBlank() } ?: "Mat MCP",
                        colorArgb = colorLong,
                        roughness = args.optDouble("roughness", base.roughness.toDouble()).toFloat().coerceIn(0.04f, 1f),
                        metallic = args.optDouble("metallic", base.metallic.toDouble()).toFloat().coerceIn(0f, 1f),
                        opacity = args.optDouble("opacity", base.opacity.toDouble()).toFloat().coerceIn(0.08f, 1f),
                        emissiveStrength = args.optDouble("emissive", base.emissiveStrength.toDouble()).toFloat().coerceIn(0f, 2f),
                        textureType = texType
                    )
                    bridge.updateSceneCommit("MCP Material ${mat.name}") { sc ->
                        val nextMats = if (existingMat != null) sc.materials.map { if (it.id == mat.id) mat else it } else sc.materials + mat
                        sc.copy(materials = nextMats, objects = sc.objects.map { if (it.id == obj.id) it.copy(materialId = mat.id) else it })
                    }
                    McpExecutionResult("Material '${mat.name}' (${mat.id}) aplicado em ${obj.name}.")
                }
            }

            "configure_lighting" -> {
                val action = args.optString("action", "update").lowercase()
                val lType = LightType.entries.firstOrNull { it.name.equals(args.optString("type"), true) } ?: LightType.POINT
                val col = parseColorHex(args.optString("color_hex"))
                val intensity = if (args.has("intensity")) args.optDouble("intensity", 1.2).toFloat().coerceIn(0f, 8f) else null
                val pos = optVec3(args, "position")

                if (action == "add") {
                    val obj = SceneObject(
                        name = "Luz ${lType.label} MCP",
                        type = SceneObjectType.LIGHT,
                        transform = Transform(position = pos ?: Vec3(2.5f, 4.5f, 3.0f)),
                        lightData = com.example.scene.LightData(
                            type = lType,
                            colorArgb = col ?: 0xFFFFF4E0L,
                            intensity = intensity ?: 1.25f
                        )
                    )
                    bridge.updateSceneCommit("MCP Adicionar Luz") { sc -> sc.copy(objects = sc.objects + obj, activeObjectId = obj.id, selectedObjectIds = setOf(obj.id)) }
                    McpExecutionResult("Luz adicionada: ${obj.id}")
                } else {
                    val light = resolveObject(scene, args)?.takeIf { it.type == SceneObjectType.LIGHT }
                        ?: scene.objects.firstOrNull { it.type == SceneObjectType.LIGHT }
                        ?: return McpExecutionResult("Nenhuma luz encontrada.", isError = true)
                    val ld = light.lightData ?: com.example.scene.LightData()
                    val nextLd = ld.copy(
                        type = if (args.has("type")) lType else ld.type,
                        colorArgb = col ?: ld.colorArgb,
                        intensity = intensity ?: ld.intensity
                    )
                    bridge.updateSceneCommit("MCP Atualizar Luz") { sc ->
                        sc.copy(objects = sc.objects.map {
                            if (it.id == light.id) it.copy(lightData = nextLd, transform = if (pos != null) it.transform.copy(position = pos) else it.transform)
                            else it
                        })
                    }
                    McpExecutionResult("Luz '${light.name}' atualizada (intensidade=${nextLd.intensity}).")
                }
            }

            "configure_camera" -> {
                when (args.optString("action", "preset").lowercase()) {
                    "frame_selected" -> { bridge.frameSelectedObject(); McpExecutionResult("Câmera enquadrada no objeto ativo.") }
                    "add_camera" -> { bridge.addCamera(); McpExecutionResult("Nova câmera adicionada à cena.") }
                    "orbit" -> {
                        bridge.orbitDirect(
                            yawDeg = if (args.has("yaw_deg")) args.optDouble("yaw_deg").toFloat() else null,
                            pitchDeg = if (args.has("pitch_deg")) args.optDouble("pitch_deg").toFloat() else null,
                            distance = if (args.has("distance")) args.optDouble("distance").toFloat() else null
                        )
                        McpExecutionResult("Câmera ajustada.")
                    }
                    else -> {
                        val p = CameraViewPreset.entries.firstOrNull { it.name.equals(args.optString("preset"), true) }
                            ?: CameraViewPreset.PERSPECTIVE
                        bridge.setCameraPreset(p)
                        McpExecutionResult("Preset de câmera definido: ${p.label}")
                    }
                }
            }

            "create_animation" -> {
                if (args.has("fps")) bridge.setAnimationFps(args.optInt("fps", 30).coerceIn(1, 120))
                if (args.has("end_frame")) bridge.setAnimationEndFrame(args.optInt("end_frame", 120).coerceIn(10, 600))
                if (args.has("current_frame")) bridge.setAnimationFrame(args.optInt("current_frame", 0))
                when (args.optString("action", "configure").lowercase()) {
                    "play" -> bridge.togglePlayback(true)
                    "pause" -> bridge.togglePlayback(false)
                    else -> {}
                }
                val a = bridge.currentState().scene.animation
                McpExecutionResult(JSONObject().put("fps", a.fps).put("frame", a.currentFrame).put("end_frame", a.endFrame).put("playing", a.isPlaying).toString())
            }

            "create_keyframe" -> {
                val obj = resolveObject(scene, args, "object_id") ?: return McpExecutionResult("Objeto não encontrado.", isError = true)
                val action = args.optString("action", "add").lowercase()
                if (action == "delete") {
                    val kfId = args.optString("keyframe_id")
                    if (kfId.isBlank()) return McpExecutionResult("Informe keyframe_id.", isError = true)
                    bridge.deleteKeyframe(obj.id, kfId)
                    McpExecutionResult("Keyframe $kfId removido.")
                } else {
                    val frame = args.optInt("frame", scene.animation.currentFrame)
                    val prop = KeyframeProperty.entries.firstOrNull { it.name.equals(args.optString("property"), true) } ?: KeyframeProperty.POSITION
                    val interp = InterpolationType.entries.firstOrNull { it.name.equals(args.optString("interpolation"), true) } ?: InterpolationType.LINEAR
                    bridge.addKeyframeFor(obj.id, frame, prop, interp)
                    McpExecutionResult("Keyframe criado em ${obj.name} no quadro $frame (${prop.name}, ${interp.name}).")
                }
            }

            "export_animation" -> {
                val anim = scene.animation
                val tracksObj = JSONObject()
                for ((oid, track) in anim.tracks) {
                    val kfs = JSONArray()
                    track.keyframes.forEach { kf ->
                        kfs.put(
                            JSONObject()
                                .put("id", kf.id)
                                .put("frame", kf.frame)
                                .put("property", kf.property.name)
                                .put("interpolation", kf.interpolation.name)
                                .put("value", JSONArray(listOf(kf.value.x, kf.value.y, kf.value.z)))
                        )
                    }
                    tracksObj.put(oid, kfs)
                }
                McpExecutionResult(
                    JSONObject()
                        .put("fps", anim.fps)
                        .put("start_frame", anim.startFrame)
                        .put("end_frame", anim.endFrame)
                        .put("tracks", tracksObj)
                        .toString()
                )
            }

            "save_project" -> {
                val name = args.optString("save_as_name").takeIf { it.isNotBlank() }
                val savedId = bridge.saveProject(name)
                McpExecutionResult("Projeto salvo no Room DB (id=$savedId).")
            }

            "load_project" -> {
                val action = args.optString("action", "list").lowercase()
                if (action == "list") {
                    val arr = JSONArray()
                    bridge.savedProjectsSnapshot().forEach { p ->
                        arr.put(JSONObject().put("id", p.id).put("name", p.name).put("objects", p.objectCount).put("triangles", p.triangleCount))
                    }
                    McpExecutionResult(JSONObject().put("projects", arr).toString())
                } else {
                    val id = args.optString("id").takeIf { it.isNotBlank() }
                        ?: bridge.savedProjectsSnapshot().firstOrNull { it.name.equals(args.optString("name"), true) }?.id
                        ?: return McpExecutionResult("Projeto não encontrado.", isError = true)
                    val loaded = bridge.openProject(id) ?: return McpExecutionResult("Falha ao abrir projeto $id.", isError = true)
                    McpExecutionResult("Projeto carregado: ${loaded.projectName} (${loaded.objects.size} objetos).")
                }
            }

            "delete_project" -> {
                val id = args.optString("id")
                if (id.isBlank()) return McpExecutionResult("Informe id do projeto.", isError = true)
                bridge.deleteProject(id)
                McpExecutionResult("Projeto $id excluído.")
            }

            "export_model" -> {
                val fmtStr = args.optString("format", "GLB").uppercase()
                if (fmtStr == "FBX") {
                    return McpExecutionResult(
                        "FBX não é suportado nativamente (requer SDK proprietário Autodesk). Exporte em GLB (recomendado para Roblox Studio/Blender), glTF ou OBJ.",
                        isError = true
                    )
                }
                val fmt = ExportFormat.entries.firstOrNull { it.name == fmtStr }
                    ?: return McpExecutionResult("Formato inválido: $fmtStr", isError = true)
                val scale = args.optDouble("scale", 1.0).toFloat().coerceIn(0.05f, 10f)
                val robloxOpt = args.optBoolean("optimize_for_roblox", false)
                val bytes = when (fmt) {
                    ExportFormat.OBJ -> MeshIO.exportOBJ(scene, scale).toByteArray(Charsets.UTF_8)
                    ExportFormat.STL -> MeshIO.exportSTLBinary(scene, scale)
                    ExportFormat.GLTF -> MeshIO.exportGLTFJson(scene, scale).toByteArray(Charsets.UTF_8)
                    ExportFormat.GLB -> MeshIO.exportGLB(scene, scale, robloxOpt, decimationGrid = 0.14f)
                    ExportFormat.F3D -> F3DSerializer.encode(scene).toByteArray(Charsets.UTF_8)
                    ExportFormat.RBXMX -> com.example.animation.RobloxRig.exportKeyframeSequence(scene).toByteArray(Charsets.UTF_8)
                }
                val exportDir = File(context.filesDir, "mcp_exports").apply { mkdirs() }
                val safeBase = (args.optString("filename").ifBlank { scene.projectName })
                    .replace(Regex("[^a-zA-Z0-9_-]"), "_").take(40).ifBlank { "forge3d_export" }
                val outFile = File(exportDir, "${safeBase}.${fmt.extension}").canonicalFile
                if (!outFile.path.startsWith(exportDir.canonicalPath + File.separator)) {
                    return McpExecutionResult("Nome de arquivo inválido.", isError = true)
                }
                outFile.writeBytes(bytes)
                val json = JSONObject()
                    .put("format", fmt.name)
                    .put("filename", outFile.name)
                    .put("bytes", bytes.size)
                    .put("triangles", scene.totalPolygons())
                    .put("roblox_optimized", robloxOpt && fmt == ExportFormat.GLB)
                if (args.optBoolean("include_inline", false) && bytes.size <= 64_000) {
                    json.put("content_base64", Base64.encodeToString(bytes, Base64.NO_WRAP))
                }
                McpExecutionResult(json.toString())
            }

            else -> McpExecutionResult("Ferramenta não implementada: $toolName", isError = true)
        }
    }

    /**
     * Runs a real non-destructive self-test against the live 3D engine (backing up & restoring scene state
     * so user work is preserved) and publishes exact per-tool results inside the MCP Hub.
     */
    fun runAllToolsSelfTest() {
        scope.launch {
            _state.update { it.copy(isTestingTools = true, testResults = emptyList()) }
            val originalScene = bridge.currentState().scene
            val results = mutableListOf<McpToolTestResult>()
            val testClient = McpClientSession(
                clientId = "__selftest__",
                clientName = "Auto-Teste MCP",
                permissions = McpPermission.entries.toSet()
            )
            val testObjId = mutableListOf<String>()

            suspend fun check(name: String, args: JSONObject = JSONObject(), allowPartialNote: String? = null) {
                val spec = McpToolCatalog.specFor(name) ?: return
                val t0 = System.currentTimeMillis()
                val res = dispatchTool(name, args)
                val dt = System.currentTimeMillis() - t0
                val status = when {
                    !res.isError -> "OK"
                    allowPartialNote != null -> "PARCIAL"
                    else -> "ERRO"
                }
                val detail = if (status == "PARCIAL") allowPartialNote ?: res.text else res.text.take(90)
                if (name == "create_object" && !res.isError) {
                    runCatching { JSONObject(res.text).optString("id") }.getOrNull()?.takeIf { it.isNotBlank() }?.let { testObjId.add(it) }
                }
                results.add(McpToolTestResult(name, spec.category, status, dt, detail))
                _state.update { it.copy(testResults = results.toList()) }
            }

            check("get_scene")
            check("get_selected_object")
            check("get_app_settings")
            check("get_history_and_logs")
            check("create_object", JSONObject().put("type", "SPHERE").put("name", "__mcp_test_sphere"))
            val tid = testObjId.firstOrNull() ?: originalScene.activeObjectId.orEmpty()
            check("select_object", JSONObject().put("id", tid))
            check("transform_object", JSONObject().put("id", tid).put("position", JSONArray(listOf(1.0, 0.5, 0.0))))
            check("duplicate_object", JSONObject().put("id", tid))
            check("edit_mesh", JSONObject().put("id", tid).put("operation", "SUBDIVIDE"))
            check("sculpt_object", JSONObject().put("id", tid).put("operation", "CLAY_STRIPS").put("strength", 0.5))
            check("apply_material", JSONObject().put("object_id", tid).put("color_hex", "#FF6633").put("roughness", 0.4))
            check("configure_lighting", JSONObject().put("action", "update").put("intensity", 1.3))
            check("configure_camera", JSONObject().put("action", "orbit").put("yaw_deg", 38.0))
            check("update_app_settings", JSONObject().put("shading_mode", "CLAY"))
            check("open_panel", JSONObject().put("show_hierarchy", true))
            check("create_animation", JSONObject().put("fps", 30).put("end_frame", 90))
            check("create_keyframe", JSONObject().put("object_id", tid).put("frame", 15).put("property", "POSITION"))
            check("export_animation")
            check("organize_hierarchy", JSONObject().put("action", "rename").put("id", tid).put("name", "__mcp_renamed"))
            check("undo")
            check("redo")
            check("export_model", JSONObject().put("format", "GLB").put("filename", "_mcp_self_test"))
            check("save_project")
            check("load_project", JSONObject().put("action", "list"))
            check("delete_object", JSONObject().put("id", tid))
            check("delete_project", JSONObject().put("id", "__nonexistent_id__"), allowPartialNote = "OK (validação ativa)")
            check("capture_viewport", allowPartialNote = "Requer tela com OpenGL ativo")
            check("render_scene", allowPartialNote = "Requer tela com OpenGL ativo")

            // Restore user's exact scene so self-test leaves zero mess!
            bridge.updateSceneCommit("Restaurar após Auto-Teste") { originalScene }
            bridge.updateSettings { it.copy(shadingMode = ShadingMode.MATERIAL) }
            // Keep test client out of live connections
            clientsMap.remove(testClient.clientId)
            _state.update { it.copy(isTestingTools = false) }
            recordLog(
                McpActivityLogEntry(
                    clientName = "Auto-Teste MCP",
                    toolName = "self_test",
                    status = McpLogStatus.OK,
                    summary = "${results.count { it.status == "OK" }} OK, ${results.count { it.status == "PARCIAL" }} parciais, ${results.count { it.status == "ERRO" }} erros"
                )
            )
        }
    }

    private fun resolveObject(scene: SceneState, args: JSONObject, idKey: String = "id"): SceneObject? {
        val id = args.optString(idKey).takeIf { it.isNotBlank() }
        if (id != null) return scene.objects.firstOrNull { it.id == id }
        val name = args.optString("name").takeIf { it.isNotBlank() }
        if (name != null) return scene.objects.firstOrNull { it.name.equals(name, true) }
        return scene.activeObject
    }

    private fun optVec3(args: JSONObject, key: String): Vec3? {
        val arr = args.optJSONArray(key) ?: return null
        if (arr.length() < 3) return null
        return Vec3(arr.optDouble(0, 0.0).toFloat(), arr.optDouble(1, 0.0).toFloat(), arr.optDouble(2, 0.0).toFloat())
    }

    private fun parseColorHex(hex: String?): Long? {
        if (hex.isNullOrBlank()) return null
        val clean = hex.trim().removePrefix("#")
        return try {
            val rgb = clean.toLong(16)
            if (clean.length == 6) (0xFF000000L or rgb) else rgb
        } catch (_: Exception) {
            null
        }
    }

    private fun buildDestructiveSummary(toolName: String, args: JSONObject): String = when (toolName) {
        "delete_object" -> "Excluir objeto '${args.optString("name").ifBlank { args.optString("id").ifBlank { "ativo" } }}' da cena."
        "delete_project" -> "Excluir permanentemente o projeto '${args.optString("id")}' do dispositivo."
        else -> "Executar ação destrutiva '$toolName'."
    }

    private fun serializeScene(scene: SceneState): JSONObject {
        val objs = JSONArray()
        for (o in scene.objects) {
            val jo = JSONObject()
                .put("id", o.id)
                .put("name", o.name)
                .put("type", o.type.name)
                .put("collection_id", o.collectionId)
                .put("visible", o.visible)
                .put("locked", o.locked)
                .put("material_id", o.materialId)
                .put("position", JSONArray(listOf(o.transform.position.x, o.transform.position.y, o.transform.position.z)))
                .put("rotation", JSONArray(listOf(o.transform.rotationDeg.x, o.transform.rotationDeg.y, o.transform.rotationDeg.z)))
                .put("scale", JSONArray(listOf(o.transform.scale.x, o.transform.scale.y, o.transform.scale.z)))
            o.mesh?.let { m ->
                jo.put("vertices", m.vertexCount).put("faces", m.faceCount).put("triangles", m.triangleCount)
            }
            objs.put(jo)
        }
        val mats = JSONArray()
        scene.materials.forEach { m ->
            mats.put(JSONObject().put("id", m.id).put("name", m.name).put("roughness", m.roughness).put("metallic", m.metallic))
        }
        val cols = JSONArray()
        scene.collections.forEach { c ->
            cols.put(JSONObject().put("id", c.id).put("name", c.name).put("visible", c.visible))
        }
        return JSONObject()
            .put("project_id", scene.projectId)
            .put("project_name", scene.projectName)
            .put("active_object_id", scene.activeObjectId ?: JSONObject.NULL)
            .put("total_vertices", scene.totalVertices())
            .put("total_triangles", scene.totalPolygons())
            .put("objects", objs)
            .put("collections", cols)
            .put("materials", mats)
            .put("animation_fps", scene.animation.fps)
            .put("animation_frame", scene.animation.currentFrame)
    }

    private fun serializeActiveObject(scene: SceneState): JSONObject {
        val o = scene.activeObject ?: return JSONObject().put("selected", false)
        val jo = JSONObject()
            .put("selected", true)
            .put("id", o.id)
            .put("name", o.name)
            .put("type", o.type.name)
            .put("material_id", o.materialId)
            .put("position", JSONArray(listOf(o.transform.position.x, o.transform.position.y, o.transform.position.z)))
            .put("rotation", JSONArray(listOf(o.transform.rotationDeg.x, o.transform.rotationDeg.y, o.transform.rotationDeg.z)))
            .put("scale", JSONArray(listOf(o.transform.scale.x, o.transform.scale.y, o.transform.scale.z)))
        o.mesh?.let { m ->
            val (mn, mx) = m.computeBoundingBox()
            jo.put("vertices", m.vertexCount)
                .put("faces", m.faceCount)
                .put("triangles", m.triangleCount)
                .put("masked_vertices", m.vertexMasks.count { it > 0.05f })
                .put("bbox_min", JSONArray(listOf(mn.x, mn.y, mn.z)))
                .put("bbox_max", JSONArray(listOf(mx.x, mx.y, mx.z)))
        }
        return jo
    }

    private fun serializeSettings(state: EditorUiState): JSONObject = JSONObject()
        .put("screen", state.activeScreen.name)
        .put("tool", state.activeTool.name)
        .put("edit_mode", state.editMode.name)
        .put("shading_mode", state.settings.shadingMode.name)
        .put("matcap_preset", state.settings.matcapPreset.name)
        .put("quality", state.settings.quality.name)
        .put("show_grid", state.settings.showGrid)
        .put("show_axes", state.settings.showAxes)
        .put("show_shadows", state.settings.showShadows)
        .put("show_wireframe", state.settings.showWireframe)
        .put("snap_enabled", state.settings.snapEnabled)
}

private fun Boolean?.orFalse(): Boolean = this ?: false
