package com.example.editor.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.mcp.McpController
import com.example.mcp.McpLogStatus
import com.example.mcp.McpPermission
import com.example.mcp.McpServerState
import com.example.mcp.McpToolCatalog
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentBlueBright
import com.example.ui.theme.PanelBorder
import com.example.ui.theme.PanelDivider
import com.example.ui.theme.PanelSurface
import com.example.ui.theme.PanelSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val StatusGreen = Color(0xFF4ADE80)
private val StatusAmber = Color(0xFFFBBF24)
private val StatusRed = Color(0xFFF87171)

/**
 * Full "MCP e Integrações de IA" hub dialog optimized for landscape mobile screens.
 * Provides real server controls, Keystore-backed Bearer token management, honest HTTPS public URL
 * verification (never invents fake URLs), per-client permission matrix, 28-tool self-test runner,
 * and sanitized security audit logs.
 */
@Composable
fun McpHubDialog(
    state: McpServerState,
    controller: McpController,
    onToast: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var activeTab by remember { mutableIntStateOf(0) }
    var revealToken by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.92f),
            shape = RoundedCornerShape(16.dp),
            color = PanelSurface,
            border = BorderStroke(1.dp, PanelBorder)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(BlenderIcons.Hub, null, tint = TextSecondary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "MCP e Integrações de IA",
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    // Status pill
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (state.isRunning) StatusGreen.copy(alpha = 0.14f) else PanelSurfaceElevated)
                            .border(1.dp, if (state.isRunning) StatusGreen.copy(alpha = 0.55f) else PanelBorder, RoundedCornerShape(12.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (state.isRunning) StatusGreen else TextMuted)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            if (state.isRunning) "Ativo :${state.config.port}" else "Parado",
                            color = if (state.isRunning) StatusGreen else TextSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("mcp_close_button")) {
                        Icon(BlenderIcons.Close, "Fechar", tint = TextSecondary, modifier = Modifier.size(16.dp))
                    }
                }

                // Compact Tabs
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HubTab("Servidor", BlenderIcons.Shield, activeTab == 0, "mcp_tab_server") { activeTab = 0 }
                    HubTab("Conexões (${state.clients.size})", BlenderIcons.Hub, activeTab == 1, "mcp_tab_clients") { activeTab = 1 }
                    HubTab("Ferramentas (${McpToolCatalog.allTools.size})", BlenderIcons.ModifierWrench, activeTab == 2, "mcp_tab_tools") { activeTab = 2 }
                    HubTab("Histórico (${state.logs.size})", BlenderIcons.History, activeTab == 3, "mcp_tab_logs") { activeTab = 3 }
                }
                HorizontalDivider(color = PanelDivider)

                // Body
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(12.dp)
                ) {
                    when (activeTab) {
                        0 -> ServerTab(
                            state = state,
                            controller = controller,
                            revealToken = revealToken,
                            onToggleReveal = { revealToken = !revealToken },
                            onCopy = { label, value ->
                                copyToClipboard(context, label, value)
                                onToast("$label copiado")
                            }
                        )
                        1 -> ClientsTab(state = state, controller = controller)
                        2 -> ToolsAndTestsTab(state = state, controller = controller)
                        else -> LogsTab(state = state, controller = controller)
                    }
                }
            }
        }
    }
}

@Composable
private fun HubTab(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .heightIn(min = 34.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) AccentBlue else PanelSurfaceElevated)
            .border(1.dp, if (selected) AccentBlueBright else PanelBorder, RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = if (selected) Color.White else TextSecondary, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(5.dp))
        Text(
            label,
            color = if (selected) Color.White else TextPrimary,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
        )
    }
}

@Composable
private fun ServerTab(
    state: McpServerState,
    controller: McpController,
    revealToken: Boolean,
    onToggleReveal: () -> Unit,
    onCopy: (String, String) -> Unit
) {
    var publicUrlInput by remember(state.config.publicHttpsUrl) { mutableStateOf(state.config.publicHttpsUrl) }
    var portInput by remember(state.config.port) { mutableStateOf(state.config.port.toString()) }

    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Left column: Server + Endpoints
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Servidor MCP Integrado", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text("JSON-RPC 2.0 sobre HTTP/SSE no dispositivo", color = TextSecondary, fontSize = 10.sp)
                    }
                    ResponsiveToggle(
                        checked = state.isRunning,
                        onCheckedChange = controller::setServerEnabled,
                        checkedColor = StatusGreen,
                        checkedThumbColor = Color.White,
                        modifier = Modifier.testTag("mcp_enable_switch")
                    )
                }
                state.lastError?.let {
                    Spacer(Modifier.height(4.dp))
                    Text(it, color = StatusRed, fontSize = 10.sp)
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = portInput,
                        onValueChange = { s ->
                            portInput = s.filter { it.isDigit() }.take(5)
                        },
                        label = { Text("Porta", fontSize = 10.sp) },
                        singleLine = true,
                        modifier = Modifier.width(96.dp)
                    )
                    OutlinedButton(
                        onClick = {
                            val p = portInput.toIntOrNull()?.coerceIn(1024, 65535) ?: 8765
                            portInput = p.toString()
                            controller.updateConfig { it.copy(port = p) }
                        },
                        border = BorderStroke(1.dp, PanelBorder)
                    ) { Text("Aplicar porta", color = TextPrimary, fontSize = 11.sp) }
                }
            }

            // Local LAN endpoint
            SectionCard {
                Text("Endereço local (rede Wi-Fi / LAN)", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                EndpointCopyRow(
                    value = state.localEndpoint.ifBlank { "http://${state.localIp}:${state.config.port}/mcp" },
                    tag = "mcp_copy_local_endpoint"
                ) { onCopy("Endereço local MCP", state.localEndpoint) }
                Text("SSE: ${state.sseEndpoint}  •  Health: /health", color = TextMuted, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
            }

            // Honest Public HTTPS Endpoint
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Icon(
                        if (state.publicUrlVerified) Icons.Default.CheckCircle else Icons.Default.WarningAmber,
                        null,
                        tint = if (state.publicUrlVerified) StatusGreen else StatusAmber,
                        modifier = Modifier.size(15.dp)
                    )
                    Text("Endereço público HTTPS (Externo)", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    state.publicUrlStatus,
                    color = if (state.publicUrlVerified) StatusGreen else StatusAmber,
                    fontSize = 10.sp
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    state.tunnelStatus,
                    color = if (state.isTunnelConnected) StatusGreen else TextSecondary,
                    fontSize = 10.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = controller::startPublicTunnel,
                        enabled = !state.isTunnelConnecting && !state.isTunnelConnected,
                        colors = ButtonDefaults.buttonColors(containerColor = AccentBlue),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.weight(1f).height(34.dp).testTag("mcp_start_public_tunnel")
                    ) {
                        if (state.isTunnelConnecting) {
                            CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 2.dp, color = Color.White)
                        } else {
                            Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(14.dp))
                        }
                        Spacer(Modifier.width(4.dp))
                        Text(if (state.isTunnelConnecting) "Conectando…" else "Criar endereço público", fontSize = 10.sp)
                    }
                    OutlinedButton(
                        onClick = controller::stopPublicTunnel,
                        enabled = state.isTunnelConnecting || state.isTunnelConnected,
                        border = BorderStroke(1.dp, PanelBorder),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(34.dp).testTag("mcp_stop_public_tunnel")
                    ) {
                        Icon(Icons.Default.Close, null, tint = TextPrimary, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("Parar", color = TextPrimary, fontSize = 10.sp)
                    }
                }
                Spacer(Modifier.height(4.dp))
                OutlinedTextField(
                    value = publicUrlInput,
                    onValueChange = { publicUrlInput = it },
                    label = { Text("URL HTTPS do túnel/relay (ex: Cloudflare Tunnel / Tailscale)", fontSize = 9.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("mcp_public_url_input")
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = {
                            controller.updateConfig { it.copy(publicHttpsUrl = publicUrlInput.trim()) }
                            controller.verifyPublicHttpsUrl()
                        },
                        enabled = !state.isVerifyingPublicUrl && publicUrlInput.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentBlue),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(34.dp).testTag("mcp_verify_https_button")
                    ) {
                        if (state.isVerifyingPublicUrl) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = Color.White)
                        } else {
                            Text("Verificar HTTPS", fontSize = 10.sp)
                        }
                    }
                    if (state.config.publicHttpsUrl.isNotBlank()) {
                        OutlinedButton(
                            onClick = { onCopy("Endereço público HTTPS", state.config.publicHttpsUrl) },
                            border = BorderStroke(1.dp, PanelBorder),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Icon(Icons.Default.ContentCopy, null, tint = TextPrimary, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Copiar", color = TextPrimary, fontSize = 10.sp)
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "O túnel SSH publica a porta ${state.config.port} do próprio celular. Mantenha o aplicativo aberto e o túnel conectado; o endereço público usa autenticação Bearer do MCP.",
                    color = TextMuted,
                    fontSize = 9.sp
                )
            }
        }

        // Right column: Auth Token + Security Policies
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Icon(BlenderIcons.Shield, null, tint = TextSecondary, modifier = Modifier.size(15.dp))
                    Text("Token de Autenticação (Bearer)", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(4.dp))
                val fullToken = controller.security.peekTokenForUser()
                val shown = when {
                    !state.hasToken -> "Revogado — gere um novo token"
                    revealToken && fullToken != null -> fullToken
                    else -> state.tokenMasked
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(PanelSurface)
                        .border(1.dp, PanelBorder, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        shown,
                        color = if (state.hasToken) TextPrimary else StatusRed,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onToggleReveal, enabled = state.hasToken && fullToken != null) {
                        Icon(
                            if (revealToken) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            "Mostrar/ocultar token",
                            tint = TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            val tok = controller.security.peekTokenForUser()
                            if (tok != null) onCopy("Token MCP", tok)
                        },
                        enabled = state.hasToken && fullToken != null,
                        colors = ButtonDefaults.buttonColors(containerColor = AccentBlue),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.weight(1f).height(34.dp).testTag("mcp_copy_token_button")
                    ) {
                        Icon(Icons.Default.ContentCopy, null, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Copiar", fontSize = 10.sp)
                    }
                    OutlinedButton(
                        onClick = { controller.rotateToken() },
                        border = BorderStroke(1.dp, PanelBorder),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.weight(1f).height(34.dp).testTag("mcp_rotate_token_button")
                    ) {
                        Icon(BlenderIcons.Refresh, null, tint = TextSecondary, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Renovar", color = TextPrimary, fontSize = 10.sp)
                    }
                    OutlinedButton(
                        onClick = { controller.revokeToken() },
                        enabled = state.hasToken,
                        border = BorderStroke(1.dp, StatusRed.copy(alpha = 0.6f)),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.height(34.dp).testTag("mcp_revoke_token_button")
                    ) {
                        Text("Revogar", color = StatusRed, fontSize = 10.sp)
                    }
                }
                Text(
                    "Protegido com hash SHA-256 em tempo constante e criptografia Android Keystore. Nunca aparece em logs nem em erros.",
                    color = TextMuted,
                    fontSize = 9.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            SectionCard {
                Text("Segurança & Controle", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                McpSwitchLine("Confirmar ações destrutivas (excluir)", state.config.requireDestructiveConfirm) { v ->
                    controller.updateConfig { it.copy(requireDestructiveConfirm = v) }
                }
                McpSwitchLine("Somente localhost (127.0.0.1)", state.config.allowLocalhostOnly) { v ->
                    controller.updateConfig { it.copy(allowLocalhostOnly = v) }
                }
                Spacer(Modifier.height(4.dp))
                Text("Limite por minuto: ${state.config.rateLimitPerMinute} req/min", color = TextSecondary, fontSize = 10.sp)
                Slider(
                    value = state.config.rateLimitPerMinute.toFloat(),
                    onValueChange = { v -> controller.updateConfig { it.copy(rateLimitPerMinute = v.toInt()) } },
                    valueRange = 10f..180f,
                    modifier = Modifier.height(22.dp),
                    colors = SliderDefaults.colors(thumbColor = AccentBlueBright, activeTrackColor = AccentBlue)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ClientsTab(
    state: McpServerState,
    controller: McpController
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SectionCard {
            Text("Permissões padrão para novas IAs", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text("Ações destrutivas começam desativadas por padrão.", color = TextMuted, fontSize = 9.sp)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                McpPermission.entries.forEach { perm ->
                    val on = perm in state.config.defaultPermissions
                    FilterChip(
                        selected = on,
                        onClick = {
                            controller.updateConfig { cfg ->
                                val next = if (on) cfg.defaultPermissions - perm else cfg.defaultPermissions + perm
                                cfg.copy(defaultPermissions = next)
                            }
                        },
                        label = { Text(perm.label, fontSize = 10.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = if (perm == McpPermission.DESTRUCTIVE) StatusRed.copy(alpha = 0.25f) else AccentBlue.copy(alpha = 0.35f),
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }
        }

        if (state.clients.isEmpty()) {
            SectionCard {
                Text(
                    "Nenhuma IA externa conectada ainda.\nAtive o servidor MCP, copie o endereço e o token Bearer e conecte um cliente MCP (ex.: envia POST /mcp com Authorization: Bearer <token>).",
                    color = TextSecondary,
                    fontSize = 11.sp
                )
            }
        } else {
            val fmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
            state.clients.forEach { client ->
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${client.clientName} (v${client.clientVersion})", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${client.requestCount} requisições • último acesso ${fmt.format(Date(client.lastSeenMs))}",
                                color = TextMuted,
                                fontSize = 9.sp
                            )
                        }
                        OutlinedButton(
                            onClick = { controller.toggleClientBlocked(client.clientId) },
                            border = BorderStroke(1.dp, if (client.blocked) StatusGreen else StatusRed),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Icon(Icons.Default.Block, null, tint = if (client.blocked) StatusGreen else StatusRed, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (client.blocked) "Desbloquear" else "Bloquear", color = if (client.blocked) StatusGreen else StatusRed, fontSize = 10.sp)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        McpPermission.entries.forEach { perm ->
                            val enabled = perm in client.permissions
                            val isDesktop = useDesktopToggles()
                            FilterChip(
                                selected = enabled,
                                onClick = { controller.toggleClientPermission(client.clientId, perm) },
                                leadingIcon = if (isDesktop) {
                                    { DesktopCheckboxBox(checked = enabled, checkedColor = AccentBlue, boxSize = 14.dp) }
                                } else null,
                                label = { Text(perm.label, fontSize = 9.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AccentBlue.copy(alpha = 0.4f),
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolsAndTestsTab(
    state: McpServerState,
    controller: McpController
) {
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            val okCount = state.testResults.count { it.status == "OK" }
            val partialCount = state.testResults.count { it.status == "PARCIAL" }
            val errCount = state.testResults.count { it.status == "ERRO" }
            Text(
                if (state.testResults.isEmpty()) "28 ferramentas MCP conectadas ao motor 3D real"
                else "Resultado real: $okCount OK • $partialCount parciais • $errCount erros",
                color = TextPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = controller::runAllToolsSelfTest,
                enabled = !state.isTestingTools,
                colors = ButtonDefaults.buttonColors(containerColor = AccentBlue),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.height(34.dp).testTag("mcp_run_selftest_button")
            ) {
                if (state.isTestingTools) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = Color.White)
                    Spacer(Modifier.width(6.dp))
                    Text("Testando...", fontSize = 10.sp)
                } else {
                    Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Testar todas as ferramentas", fontSize = 10.sp)
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            val byName = state.testResults.associateBy { it.toolName }
            McpToolCatalog.allTools.forEach { spec ->
                val tr = byName[spec.name]
                val statusColor = when (tr?.status) {
                    "OK" -> StatusGreen
                    "PARCIAL" -> StatusAmber
                    "ERRO" -> StatusRed
                    else -> TextMuted
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(9.dp))
                        .background(PanelSurfaceElevated)
                        .border(1.dp, PanelBorder, RoundedCornerShape(9.dp))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(spec.name, color = AccentBlueBright, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold)
                            Text("• ${spec.category}", color = TextMuted, fontSize = 9.sp)
                            Text("• ${spec.requiredPermission.label}", color = TextSecondary, fontSize = 9.sp)
                        }
                        Text(spec.description, color = TextSecondary, fontSize = 10.sp)
                        spec.notes?.let {
                            Text("Obs.: $it", color = StatusAmber, fontSize = 9.sp)
                        }
                    }
                    if (tr != null) {
                        Spacer(Modifier.width(8.dp))
                        Column(horizontalAlignment = Alignment.End) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                Icon(
                                    if (tr.status == "OK") Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                                    null,
                                    tint = statusColor,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(tr.status, color = statusColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                            Text("${tr.durationMs}ms", color = TextMuted, fontSize = 8.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LogsTab(
    state: McpServerState,
    controller: McpController
) {
    val fmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text("Auditoria de conexões e comandos (tokens sempre ocultos)", color = TextSecondary, fontSize = 10.sp, modifier = Modifier.weight(1f))
            OutlinedButton(
                onClick = controller::clearLogs,
                border = BorderStroke(1.dp, PanelBorder),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier.height(30.dp)
            ) {
                Icon(Icons.Default.DeleteSweep, null, tint = TextSecondary, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("Limpar", color = TextPrimary, fontSize = 10.sp)
            }
        }
        if (state.logs.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Nenhuma atividade MCP registrada ainda.", color = TextMuted, fontSize = 11.sp)
            }
        } else {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                state.logs.forEach { log ->
                    val badgeColor = when (log.status) {
                        McpLogStatus.OK -> StatusGreen
                        McpLogStatus.BLOCKED, McpLogStatus.AUTH_FAILED -> StatusRed
                        McpLogStatus.PENDING_CONFIRM -> StatusAmber
                        McpLogStatus.ERROR -> StatusRed
                        McpLogStatus.SYSTEM -> AccentBlueBright
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(PanelSurfaceElevated)
                            .padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(fmt.format(Date(log.timestampMs)), color = TextMuted, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${log.clientName} → ${log.toolName}", color = TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                            Text(log.summary, color = TextSecondary, fontSize = 9.sp, maxLines = 2)
                        }
                        Text(log.status.label, color = badgeColor, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionCard(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(11.dp),
        color = PanelSurfaceElevated,
        border = BorderStroke(1.dp, PanelBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            content()
        }
    }
}

@Composable
private fun EndpointCopyRow(value: String, tag: String, onCopy: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(PanelSurface)
            .border(1.dp, PanelBorder, RoundedCornerShape(8.dp))
            .padding(start = 8.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(value, color = AccentBlueBright, fontSize = 10.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f))
        IconButton(onClick = onCopy, modifier = Modifier.testTag(tag)) {
            Icon(BlenderIcons.Copy, "Copiar", tint = TextSecondary, modifier = Modifier.size(15.dp))
        }
    }
}

@Composable
private fun McpSwitchLine(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    ResponsiveToggleRow(
        label = label,
        checked = checked,
        onCheckedChange = onChange,
        labelColor = TextPrimary,
        labelFontSize = 10.sp,
        checkedColor = AccentBlue,
        checkedThumbColor = Color.White,
        modifier = Modifier.fillMaxWidth().heightIn(min = 28.dp),
        toggleModifier = Modifier.height(24.dp)
    )
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}
