package com.example

import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.CompositionLocalProvider
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.WindowManager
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
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.EditorScreen
import com.example.editor.EditorViewModel
import com.example.editor.components.AboutStudioDialog
import com.example.editor.components.AddObjectDialog
import com.example.editor.components.HistoryDialog
import com.example.editor.components.ImportExportDialog
import com.example.editor.components.KeyboardShortcutsDialog
import com.example.editor.components.MainMenuDialog
import com.example.editor.components.McpHubDialog
import com.example.editor.components.ProjectsDialog
import com.example.editor.components.ProvideResponsiveToggleMode
import com.example.editor.screens.AnimationScreen
import com.example.editor.screens.CompositingScreen
import com.example.editor.screens.HomeScreen
import com.example.editor.screens.MainEditorScreen
import com.example.editor.screens.MaterialsScreen
import com.example.editor.screens.RenderScreen
import com.example.editor.screens.SculptScreen
import com.example.editor.screens.SettingsScreen
import com.example.editor.screens.ShadingScreen
import com.example.editor.screens.UvEditingScreen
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

private enum class AppRoute {
    HOME,
    EDITOR,
    SETTINGS
}

class MainActivity : ComponentActivity() {
    private val viewModel: EditorViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        applyImmersiveFullscreen()
        setContent {
            Forge3DTheme {
                // Compact UI: every dp/sp is drawn at 82%, leaving more room for the 3D viewport.
                val base = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(base.density * 0.82f, base.fontScale)) {
                    ProvideResponsiveToggleMode {
                        Forge3DAppRoot(viewModel = viewModel)
                    }
                }
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyImmersiveFullscreen()
    }

    override fun onResume() {
        super.onResume()
        applyImmersiveFullscreen()
    }

    private fun applyImmersiveFullscreen() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }
}

@Composable
private fun Forge3DAppRoot(viewModel: EditorViewModel) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val mcpState by viewModel.mcpState.collectAsStateWithLifecycle()
    val savedProjects by viewModel.savedProjects.collectAsStateWithLifecycle()

    var appRoute by remember { mutableStateOf(AppRoute.EDITOR) }
    var previousRoute by remember { mutableStateOf(AppRoute.EDITOR) }
    var hasEnteredEditor by remember { mutableStateOf(true) }

    var glViewRef by remember { mutableStateOf<InteractiveViewportGLView?>(null) }
    var showMenu by remember { mutableStateOf(false) }
    var showAdd by remember { mutableStateOf(false) }
    var showProjects by remember { mutableStateOf(false) }
    var showImportExport by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var showMcpHub by remember { mutableStateOf(false) }
    var showShortcuts by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }

    val openSettingsScreen: () -> Unit = {
        if (appRoute != AppRoute.SETTINGS) previousRoute = appRoute
        appRoute = AppRoute.SETTINGS
    }
    val openHomeScreen: () -> Unit = {
        appRoute = AppRoute.HOME
    }
    val enterEditor: () -> Unit = {
        hasEnteredEditor = true
        appRoute = AppRoute.EDITOR
    }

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
            enterEditor()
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
            targetState = appRoute to uiState.activeScreen,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "app_route_transition"
        ) { (route, screen) ->
            when (route) {
                AppRoute.HOME -> HomeScreen(
                    currentProjectName = uiState.scene.projectName,
                    currentObjectCount = uiState.scene.objects.size,
                    currentTriangleCount = uiState.scene.totalPolygons(),
                    recentProjects = savedProjects,
                    hasActiveSession = hasEnteredEditor || uiState.scene.objects.isNotEmpty(),
                    onCreateFromTemplate = { template, customName ->
                        viewModel.createProjectFromTemplate(template, customName)
                        enterEditor()
                    },
                    onOpenProject = { id ->
                        viewModel.openProject(id)
                        enterEditor()
                    },
                    onDuplicateProject = viewModel::duplicateProject,
                    onDeleteProject = viewModel::deleteProject,
                    onOpenProjectsManager = { showProjects = true },
                    onImportFile = { importLauncher.launch(arrayOf("*/*")) },
                    onOpenSettings = openSettingsScreen,
                    onContinueEditor = enterEditor
                )

                AppRoute.SETTINGS -> SettingsScreen(
                    uiState = uiState,
                    savedProjectsCount = savedProjects.size,
                    onBack = { appRoute = previousRoute },
                    onUpdateSettings = viewModel::updateSettings,
                    onUpdateSculpt = viewModel::updateSculptSettings,
                    onUpdateRender = viewModel::updateRenderConfig,
                    onToggleLeftRail = { show -> viewModel.toggleLeftToolRail(show) },
                    onToggleHierarchy = { show -> viewModel.toggleHierarchyPanel(show) },
                    onToggleProperties = { show -> viewModel.togglePropertiesPanel(show) },
                    onOpenHome = openHomeScreen,
                    onOpenProjects = { showProjects = true },
                    onOpenHistory = { showHistory = true },
                    onRequestImport = { importLauncher.launch(arrayOf("*/*")) },
                    onOpenImportExport = { showImportExport = true },
                    onOpenMcp = { showMcpHub = true },
                    onRecoverAutosave = {
                        viewModel.recoverAutosave()
                        enterEditor()
                    },
                    onResetDefaultScene = {
                        viewModel.createProjectFromTemplate(
                            com.example.editor.ProjectTemplate.DEFAULT_CUBE,
                            "Cena Padrão"
                        )
                        enterEditor()
                    }
                )

                AppRoute.EDITOR -> when (screen) {
                    EditorScreen.LAYOUT,
                    EditorScreen.MODELING -> MainEditorScreen(
                        uiState = uiState,
                        viewModel = viewModel,
                        onGLViewReady = { glViewRef = it },
                        onOpenMenu = { showMenu = true },
                        onOpenAddDialog = { showAdd = true },
                        onOpenSettings = openSettingsScreen,
                        onOpenHome = openHomeScreen,
                        onNewProject = {
                            viewModel.createProjectFromTemplate(
                                com.example.editor.ProjectTemplate.DEFAULT_CUBE,
                                "Novo Projeto"
                            )
                        },
                        onOpenProjects = { showProjects = true },
                        onSaveProject = viewModel::saveCurrentProject,
                        onRequestImport = { importLauncher.launch(arrayOf("*/*")) },
                        onOpenImportExport = { showImportExport = true },
                        onOpenHistory = { showHistory = true },
                        onOpenMcp = { showMcpHub = true },
                        onOpenShortcuts = { showShortcuts = true },
                        onOpenAbout = { showAbout = true }
                    )
                    EditorScreen.SCULPT -> SculptScreen(
                        uiState = uiState,
                        viewModel = viewModel,
                        onOpenMenu = { showMenu = true },
                        onOpenAddDialog = { showAdd = true },
                        onOpenSettings = openSettingsScreen,
                        onOpenHome = openHomeScreen
                    )
                    EditorScreen.UV_EDITING -> UvEditingScreen(
                        uiState = uiState,
                        viewModel = viewModel,
                        onOpenMenu = { showMenu = true },
                        onOpenAddDialog = { showAdd = true },
                        onOpenSettings = openSettingsScreen,
                        onOpenHome = openHomeScreen
                    )
                    EditorScreen.MATERIALS -> MaterialsScreen(
                        uiState = uiState,
                        viewModel = viewModel,
                        onOpenMenu = { showMenu = true },
                        onOpenAddDialog = { showAdd = true },
                        onOpenSettings = openSettingsScreen,
                        onOpenHome = openHomeScreen
                    )
                    EditorScreen.SHADING -> ShadingScreen(
                        uiState = uiState,
                        viewModel = viewModel,
                        onOpenMenu = { showMenu = true },
                        onOpenAddDialog = { showAdd = true },
                        onOpenSettings = openSettingsScreen,
                        onOpenHome = openHomeScreen
                    )
                    EditorScreen.ANIMATION -> AnimationScreen(
                        uiState = uiState,
                        viewModel = viewModel,
                        onOpenMenu = { showMenu = true },
                        onOpenAddDialog = { showAdd = true },
                        onOpenSettings = openSettingsScreen,
                        onOpenHome = openHomeScreen
                    )
                    EditorScreen.RENDER -> RenderScreen(
                        uiState = uiState,
                        viewModel = viewModel,
                        glViewRef = glViewRef,
                        onSaveRenderPng = { saveRenderLauncher.launch("forge3d_render.png") },
                        onOpenMenu = { showMenu = true },
                        onOpenAddDialog = { showAdd = true },
                        onOpenSettings = openSettingsScreen,
                        onOpenHome = openHomeScreen
                    )
                    EditorScreen.COMPOSITING -> CompositingScreen(
                        uiState = uiState,
                        viewModel = viewModel,
                        glViewRef = glViewRef,
                        onOpenMenu = { showMenu = true },
                        onOpenAddDialog = { showAdd = true },
                        onOpenSettings = openSettingsScreen,
                        onOpenHome = openHomeScreen
                    )
                }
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
                border = BorderStroke(1.dp, PanelBorder)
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
                    color = TextPrimary,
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
            onOpenHome = openHomeScreen,
            onOpenProjects = { showProjects = true },
            onOpenImportExport = { showImportExport = true },
            onNavigate = {
                viewModel.navigateTo(it)
                enterEditor()
            },
            onOpenHistory = { showHistory = true },
            onOpenSettings = openSettingsScreen,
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
            onNew = { name ->
                viewModel.newProject(name)
                enterEditor()
            },
            onSave = viewModel::saveCurrentProject,
            onSaveAs = viewModel::saveProjectAs,
            onOpen = { id ->
                viewModel.openProject(id)
                enterEditor()
            },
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

    if (showMcpHub) {
        McpHubDialog(
            state = mcpState,
            controller = viewModel.mcpController,
            onToast = { msg -> viewModel.mcpController.recordLog(com.example.mcp.McpActivityLogEntry(clientName = "Usuário", toolName = "clipboard", status = com.example.mcp.McpLogStatus.SYSTEM, summary = msg)) },
            onDismiss = { showMcpHub = false }
        )
    }

    if (showShortcuts) {
        KeyboardShortcutsDialog(onDismiss = { showShortcuts = false })
    }

    if (showAbout) {
        AboutStudioDialog(
            projectName = uiState.scene.projectName,
            objectCount = uiState.scene.objects.size,
            polygonCount = uiState.scene.totalPolygons(),
            onDismiss = { showAbout = false }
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
