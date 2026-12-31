package com.example

import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.CompositionLocalProvider
import android.graphics.Bitmap
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.EditorScreen
import com.example.editor.EditorViewModel
import com.example.editor.components.AddObjectDialog
import com.example.editor.components.HistoryDialog
import com.example.editor.components.ImportExportDialog
import com.example.editor.components.MainMenuDialog
import com.example.editor.components.McpHubDialog
import com.example.editor.components.ProjectsDialog
import com.example.editor.components.SettingsDialog
import com.example.editor.screens.AnimationScreen
import com.example.editor.screens.MainEditorScreen
import com.example.editor.screens.MaterialsScreen
import com.example.editor.screens.RenderScreen
import com.example.editor.screens.SculptScreen
import com.example.importexport.ExportFormat
import com.example.render.InteractiveViewportGLView
import com.example.ui.theme.AccentBlueBright
import com.example.ui.theme.Forge3DTheme
import com.example.ui.theme.PanelBorder
import com.example.ui.theme.PanelSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume

class MainActivity : ComponentActivity() {
    private val viewModel: EditorViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        enableEdgeToEdge()
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        setContent {
            Forge3DTheme {
                // Compact UI: every dp/sp is drawn at 82%, leaving more room for the 3D viewport.
                val base = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(base.density * 0.82f, base.fontScale)) {
                    Forge3DAppRoot(viewModel = viewModel)
                }
            }
        }
    }
}

@Composable
private fun Forge3DAppRoot(viewModel: EditorViewModel) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val mcpState by viewModel.mcpState.collectAsStateWithLifecycle()
    val savedProjects by viewModel.savedProjects.collectAsStateWithLifecycle()

    var glViewRef by remember { mutableStateOf<InteractiveViewportGLView?>(null) }
    var showMenu by remember { mutableStateOf(false) }
    var showAdd by remember { mutableStateOf(false) }
    var showProjects by remember { mutableStateOf(false) }
    var showImportExport by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showMcpHub by remember { mutableStateOf(false) }

    // Connect real OpenGL ES 2.0 framebuffer capture to MCP capture_viewport / render_scene tools
    LaunchedEffect(glViewRef) {
        val view = glViewRef
        viewModel.attachViewportCapture(
            if (view == null) null else {
                {
                    withTimeoutOrNull(3500L) {
                        suspendCancellableCoroutine<ByteArray?> { cont ->
                            view.renderer.requestFrameCapture { bmp ->
                                val bytes = bmp?.let {
                                    ByteArrayOutputStream().use { bos ->
                                        it.compress(Bitmap.CompressFormat.PNG, 90, bos)
                                        bos.toByteArray()
                                    }
                                }
                                if (cont.isActive) cont.resume(bytes)
                            }
                            view.requestRender()
                        }
                    }
                }
            }
        )
    }

    var pendingExportFormat by remember { mutableStateOf(ExportFormat.GLB) }
    var pendingExportScale by remember { mutableStateOf(1f) }
    var pendingRobloxOpt by remember { mutableStateOf(false) }

    // Android Storage Access Framework — zero broad storage permissions!
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        if (uri != null) {
            viewModel.exportToUri(uri, pendingExportFormat, pendingExportScale, pendingRobloxOpt)
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val fileName = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            } ?: "model.obj"
            viewModel.importFromUri(uri, fileName)
        }
    }

    val saveRenderLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("image/png")
    ) { uri ->
        if (uri != null) {
            viewModel.exportRenderBitmap(uri)
        }
    }

    LaunchedEffect(uiState.statusMessage) {
        if (uiState.statusMessage != null) {
            delay(2400)
            viewModel.clearStatus()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = uiState.activeScreen,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "screen_transition"
        ) { screen ->
            when (screen) {
                EditorScreen.MODELING -> MainEditorScreen(
                    uiState = uiState,
                    viewModel = viewModel,
                    onGLViewReady = { glViewRef = it },
                    onOpenMenu = { showMenu = true },
                    onOpenAddDialog = { showAdd = true },
                    onOpenProjects = { showProjects = true },
                    onOpenImportExport = { showImportExport = true },
                    onOpenHistory = { showHistory = true },
                    onOpenSettings = { showSettings = true }
                )
                EditorScreen.SCULPT -> SculptScreen(uiState = uiState, viewModel = viewModel)
                EditorScreen.MATERIALS -> MaterialsScreen(uiState = uiState, viewModel = viewModel)
                EditorScreen.RENDER -> RenderScreen(
                    uiState = uiState,
                    viewModel = viewModel,
                    glViewRef = glViewRef,
                    onSaveRenderPng = { saveRenderLauncher.launch("forge3d_render.png") }
                )
                EditorScreen.ANIMATION -> AnimationScreen(uiState = uiState, viewModel = viewModel)
            }
        }

        // Transient status toast pill
        AnimatedVisibility(
            visible = uiState.statusMessage != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 64.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = PanelSurfaceElevated.copy(alpha = 0.95f),
                border = BorderStroke(1.dp, AccentBlueBright)
            ) {
                Text(
                    uiState.statusMessage.orEmpty(),
                    color = TextPrimary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }

        if (uiState.isBusy) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = PanelSurfaceElevated.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, PanelBorder),
                modifier = Modifier.align(Alignment.Center)
            ) {
                CircularProgressIndicator(
                    color = AccentBlueBright,
                    modifier = Modifier.padding(20.dp)
                )
            }
        }
    }

    // Dialogs
    if (showMenu) {
        MainMenuDialog(
            projectName = uiState.scene.projectName,
            onDismiss = { showMenu = false },
            onOpenProjects = { showProjects = true },
            onOpenImportExport = { showImportExport = true },
            onNavigate = viewModel::navigateTo,
            onOpenHistory = { showHistory = true },
            onOpenSettings = { showSettings = true },
            onOpenMcp = { showMcpHub = true }
        )
    }

    if (showAdd) {
        AddObjectDialog(
            onDismiss = { showAdd = false },
            onAddPrimitive = viewModel::addPrimitive,
            onAddLight = viewModel::addLight,
            onAddCamera = viewModel::addCamera
        )
    }

    if (showProjects) {
        ProjectsDialog(
            currentName = uiState.scene.projectName,
            projects = savedProjects,
            onDismiss = { showProjects = false },
            onNew = viewModel::newProject,
            onSave = viewModel::saveCurrentProject,
            onSaveAs = viewModel::saveProjectAs,
            onOpen = viewModel::openProject,
            onDuplicate = viewModel::duplicateProject,
            onDelete = viewModel::deleteProject
        )
    }

    if (showImportExport) {
        ImportExportDialog(
            scene = uiState.scene,
            onDismiss = { showImportExport = false },
            onRequestImport = { importLauncher.launch(arrayOf("*/*")) },
            onRequestExport = { fmt, scale, roblox ->
                pendingExportFormat = fmt
                pendingExportScale = scale
                pendingRobloxOpt = roblox
                val safeName = uiState.scene.projectName.replace(Regex("[^a-zA-Z0-9_-]"), "_")
                exportLauncher.launch("${safeName}.${fmt.extension}")
            }
        )
    }

    if (showHistory) {
        HistoryDialog(
            entries = uiState.undoHistory,
            onRestore = viewModel::restoreHistoryEntry,
            onDismiss = { showHistory = false }
        )
    }

    if (showSettings) {
        SettingsDialog(
            settings = uiState.settings,
            onUpdate = viewModel::updateSettings,
            onOpenMcp = { showMcpHub = true },
            onDismiss = { showSettings = false }
        )
    }

    if (showMcpHub) {
        McpHubDialog(
            state = mcpState,
            controller = viewModel.mcpController,
            onToast = { msg -> viewModel.mcpController.recordLog(com.example.mcp.McpActivityLogEntry(clientName = "Usuário", toolName = "clipboard", status = com.example.mcp.McpLogStatus.SYSTEM, summary = msg)) },
            onDismiss = { showMcpHub = false }
        )
    }

    // Live destructive action confirmation gate for external AI MCP requests
    mcpState.pendingConfirmations.firstOrNull()?.let { pending ->
        AlertDialog(
            onDismissRequest = { viewModel.mcpController.resolveConfirmation(pending.id, false) },
            containerColor = PanelSurfaceElevated,
            title = { Text("${pending.title} (${pending.clientName})", color = TextPrimary) },
            text = { Text("${pending.toolName}: ${pending.details}", color = TextSecondary) },
            confirmButton = {
                TextButton(onClick = { viewModel.mcpController.resolveConfirmation(pending.id, true) }) {
                    Text("Autorizar", color = Color(0xFFF87171))
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.mcpController.resolveConfirmation(pending.id, false) }) {
                    Text("Recusar", color = AccentBlueBright)
                }
            }
        )
    }

    if (uiState.recoveryAvailable) {
        AlertDialog(
            onDismissRequest = viewModel::dismissRecovery,
            containerColor = PanelSurfaceElevated,
            title = { Text("Recuperar Projeto?", color = TextPrimary) },
            text = { Text("Foi encontrado um salvamento automático anterior. Deseja restaurar a sessão?", color = TextSecondary) },
            confirmButton = {
                TextButton(onClick = viewModel::recoverAutosave) {
                    Text("Restaurar", color = AccentBlueBright)
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissRecovery) {
                    Text("Ignorar", color = Color.LightGray)
                }
            }
        )
    }
}
