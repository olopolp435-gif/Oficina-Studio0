package com.example.mcp

import java.util.UUID

enum class McpPermission(val label: String, val description: String) {
    READ_SCENE("Ler cena", "Consultar cena, seleção, configurações e capturas"),
    MODELING("Modelagem 3D", "Criar, duplicar, mover e editar malhas/objetos"),
    SCULPT("Escultura", "Usar pincéis, Dyntopo, Subdivision e Voxel Remesh"),
    MATERIALS("Materiais", "Criar e aplicar materiais e texturas"),
    ANIMATION("Animação", "Controlar timeline, keyframes e exportar animação"),
    SCENE_ENV("Cena e UI", "Luzes, câmeras, render, painéis e configurações"),
    FILES("Arquivos", "Salvar, abrir projetos e exportar OBJ/STL/GLTF/GLB"),
    DESTRUCTIVE("Ações destrutivas", "Excluir objetos e projetos salvos");

    companion object {
        val defaultSafeSet: Set<McpPermission> = setOf(
            READ_SCENE, MODELING, SCULPT, MATERIALS, ANIMATION, SCENE_ENV, FILES
        )
    }
}

enum class McpLogStatus(val label: String) {
    OK("OK"),
    BLOCKED("Bloqueado"),
    AUTH_FAILED("Não autorizado"),
    PENDING_CONFIRM("Aguardando"),
    ERROR("Erro"),
    SYSTEM("Sistema")
}

data class McpClientSession(
    val clientId: String,
    val clientName: String,
    val clientVersion: String = "1.0",
    val connectedAtMs: Long = System.currentTimeMillis(),
    val lastSeenMs: Long = System.currentTimeMillis(),
    val requestCount: Int = 0,
    val permissions: Set<McpPermission> = McpPermission.defaultSafeSet,
    val blocked: Boolean = false
)

data class McpActivityLogEntry(
    val id: String = UUID.randomUUID().toString(),
    val timestampMs: Long = System.currentTimeMillis(),
    val clientName: String,
    val toolName: String,
    val requiredPermission: McpPermission? = null,
    val status: McpLogStatus,
    val durationMs: Long = 0L,
    val summary: String
)

data class McpPendingConfirmation(
    val id: String = UUID.randomUUID().toString(),
    val clientName: String,
    val toolName: String,
    val title: String,
    val details: String,
    val createdAtMs: Long = System.currentTimeMillis()
)

data class McpToolSpec(
    val name: String,
    val category: String,
    val description: String,
    val requiredPermission: McpPermission,
    val inputSchemaJson: String,
    val notes: String? = null
)

data class McpToolTestResult(
    val toolName: String,
    val category: String,
    val status: String, // "OK", "PARCIAL", "ERRO"
    val durationMs: Long,
    val detail: String
)

data class McpExecutionResult(
    val text: String,
    val isError: Boolean = false,
    val imageBase64Png: String? = null,
    val jsonMeta: String? = null
)

data class McpServerConfig(
    val enabled: Boolean = false,
    val port: Int = 8765,
    val publicHttpsUrl: String = "",
    val requireDestructiveConfirm: Boolean = true,
    val allowLocalhostOnly: Boolean = false,
    val rateLimitPerMinute: Int = 60,
    val defaultPermissions: Set<McpPermission> = McpPermission.defaultSafeSet
)

data class McpServerState(
    val config: McpServerConfig = McpServerConfig(),
    val isRunning: Boolean = false,
    val localEndpoint: String = "",
    val sseEndpoint: String = "",
    val localIp: String = "127.0.0.1",
    val tokenMasked: String = "",
    val tokenCreatedAtMs: Long = 0L,
    val hasToken: Boolean = false,
    val publicUrlVerified: Boolean = false,
    val publicUrlStatus: String = "Não publicado (configure um túnel HTTPS externo)",
    val clients: List<McpClientSession> = emptyList(),
    val logs: List<McpActivityLogEntry> = emptyList(),
    val pendingConfirmations: List<McpPendingConfirmation> = emptyList(),
    val lastError: String? = null,
    val isTestingTools: Boolean = false,
    val testResults: List<McpToolTestResult> = emptyList(),
    val isVerifyingPublicUrl: Boolean = false,
    val isTunnelConnecting: Boolean = false,
    val isTunnelConnected: Boolean = false,
    val tunnelStatus: String = "Túnel público desligado"
)
