package com.example.editor.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import com.example.editor.components.ResponsiveToggleRow
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.CameraViewPreset
import com.example.core.EditMode
import com.example.core.EditorScreen
import com.example.core.TransformTool
import com.example.editor.EditorUiState
import com.example.editor.EditorViewModel
import com.example.editor.components.AxisOrientationGizmo
import com.example.editor.components.BlenderIcons
import com.example.editor.components.BlenderWorkspaceBar
import com.example.editor.components.useDesktopWorkspace
import com.example.render.InteractiveViewportGLView
import com.example.render.Viewport3DSurface
import com.example.render.ViewportRenderSnapshot
import com.example.scene.SceneObjectType
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentBlueBright
import com.example.ui.theme.BgDeep
import com.example.ui.theme.InputBg
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.PanelBorder
import com.example.ui.theme.PanelBorderLight
import com.example.ui.theme.PanelDivider
import com.example.ui.theme.PanelSurface
import com.example.ui.theme.PanelSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ToolbarBg

@Composable
fun RenderScreen(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    glViewRef: InteractiveViewportGLView?,
    onSaveRenderPng: () -> Unit,
    onOpenMenu: () -> Unit = {},
    onOpenAddDialog: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenHome: () -> Unit = {}
) {
    BackHandler { viewModel.navigateTo(EditorScreen.LAYOUT) }
    val cfg = uiState.renderConfig
    val compCfg = uiState.compositingConfig
    val isDesktopWorkspace = useDesktopWorkspace()
    var localRenderView by remember { mutableStateOf<InteractiveViewportGLView?>(null) }
    var showCapturedFull by remember { mutableStateOf(false) }
    var mobileTab by remember { mutableStateOf(0) } // 0 = Prévia, 1 = Configurações

    val colorFilter = remember(compCfg) { buildCompositingColorFilter(compCfg) }
    val cameras = remember(uiState.scene.objects) {
        uiState.scene.objects.filter { it.type == SceneObjectType.CAMERA }
    }

    val snapshot = remember(uiState.scene, uiState.camera, uiState.settings, cfg.includeShadows, cfg.includeLighting, uiState.cursor3D) {
        ViewportRenderSnapshot(
            scene = uiState.scene,
            camera = uiState.camera,
            settings = uiState.settings.copy(
                showGrid = false,
                showAxes = false,
                showCursor3D = false,
                showGizmo = false,
                showShadows = cfg.includeShadows,
                showWireframe = false
            ),
            tool = TransformTool.SELECT,
            editMode = EditMode.OBJECT,
            isSculptMode = true,
            cursor3D = uiState.cursor3D,
            includeLighting = cfg.includeLighting
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDeep)
    ) {
        BlenderWorkspaceBar(
            activeScreen = EditorScreen.RENDER,
            canUndo = uiState.canUndo,
            canRedo = uiState.canRedo,
            onMenuClick = onOpenMenu,
            onSelectWorkspace = viewModel::navigateTo,
            onAddClick = onOpenAddDialog,
            onUndo = viewModel::undo,
            onRedo = viewModel::redo,
            onSettingsClick = onOpenSettings,
            onHomeClick = onOpenHome
        )

        // Contextual Render Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .background(ToolbarBg)
                .border(0.5.dp, PanelBorder)
                .padding(horizontal = 6.dp)
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(BlenderIcons.RenderSettings, null, tint = TextSecondary, modifier = Modifier.size(14.dp))
            Text("Renderização", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)

            VerticalDivider(modifier = Modifier.height(18.dp), color = PanelDivider)

            Surface(
                shape = RoundedCornerShape(4.dp),
                color = if (uiState.isRendering) AccentBlue else PanelSurfaceElevated,
                border = BorderStroke(0.5.dp, if (uiState.isRendering) AccentBlueBright else PanelBorderLight),
                modifier = Modifier
                    .height(25.dp)
                    .clickable {
                        val target = localRenderView ?: glViewRef
                        if (target != null) {
                            target.renderer.requestFrameCapture { bmp ->
                                viewModel.setRenderPreviewBitmap(bmp)
                                if (bmp != null) showCapturedFull = true
                            }
                            target.requestRender()
                        }
                    }
                    .testTag("render_capture_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(BlenderIcons.Camera, null, tint = Color.White, modifier = Modifier.size(13.dp))
                    Text("Renderizar", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            if (uiState.lastRenderBitmap != null) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = if (showCapturedFull) AccentBlue.copy(alpha = 0.75f) else PanelSurfaceElevated,
                    border = BorderStroke(0.5.dp, PanelBorderLight),
                    modifier = Modifier
                        .height(25.dp)
                        .clickable { showCapturedFull = !showCapturedFull }
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                        Text(if (showCapturedFull) "Ver Viewport" else "Ver Imagem Final", color = TextPrimary, fontSize = 10.sp)
                    }
                }
            }

            Spacer(Modifier.weight(1f))

            Surface(
                shape = RoundedCornerShape(4.dp),
                color = PanelSurfaceElevated,
                border = BorderStroke(0.5.dp, PanelBorderLight),
                modifier = Modifier
                    .height(25.dp)
                    .clickable(enabled = uiState.lastRenderBitmap != null, onClick = onSaveRenderPng)
                    .testTag("export_render_png_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        BlenderIcons.Download,
                        null,
                        tint = if (uiState.lastRenderBitmap != null) TextPrimary else TextMuted,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        "Exportar PNG",
                        color = if (uiState.lastRenderBitmap != null) TextPrimary else TextMuted,
                        fontSize = 10.sp
                    )
                }
            }
        }

        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val isWide = isDesktopWorkspace

            val previewArea: @Composable (Modifier) -> Unit = { mod ->
                Box(modifier = mod.background(BgDeep).border(0.5.dp, PanelBorder)) {
                    val bmp = uiState.lastRenderBitmap
                    if (showCapturedFull && bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Imagem renderizada",
                            contentScale = ContentScale.Fit,
                            colorFilter = colorFilter,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (compCfg.enabled && compCfg.vignette > 0.02f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.radialGradient(
                                            colorStops = arrayOf(
                                                0.45f to Color.Transparent,
                                                1.0f to Color.Black.copy(alpha = (compCfg.vignette * 0.78f).coerceIn(0f, 0.85f))
                                            )
                                        )
                                    )
                            )
                        }
                    } else {
                        Viewport3DSurface(
                            snapshot = snapshot,
                            modifier = Modifier.fillMaxSize(),
                            onViewReady = { localRenderView = it },
                            onOrbit = viewModel::orbitCamera,
                            onPan = viewModel::panCamera,
                            onZoom = viewModel::zoomCamera,
                            onTap = { _, _, _, _ -> }
                        )
                        AxisOrientationGizmo(
                            camera = uiState.camera,
                            onPresetSelected = viewModel::setCameraPreset,
                            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
                        )
                    }

                    Text(
                        "${cfg.width}×${cfg.height} • ${cfg.qualityLabel} • PNG",
                        color = TextPrimary.copy(alpha = 0.85f),
                        fontSize = 10.sp,
                        fontFamily = JetBrainsMonoFamily,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(BgDeep.copy(alpha = 0.65f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )

                    if (!showCapturedFull && bmp != null) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(10.dp)
                                .size(width = 128.dp, height = 76.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .border(1.dp, AccentBlueBright, RoundedCornerShape(4.dp))
                                .clickable { showCapturedFull = true }
                        ) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Último render",
                                contentScale = ContentScale.Crop,
                                colorFilter = colorFilter,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }

            val settingsPanel: @Composable (Modifier) -> Unit = { mod ->
                Column(
                    modifier = mod
                        .background(PanelSurface)
                        .border(0.5.dp, PanelBorder)
                        .verticalScroll(rememberScrollState())
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Saída & Qualidade", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    HorizontalDivider(color = PanelDivider)

                    Text("Resolução", color = TextSecondary, fontSize = 10.sp)
                    listOf(
                        Triple("HD 720p", 1280, 720),
                        Triple("Full HD 1080p", 1920, 1080),
                        Triple("4K UHD", 3840, 2160)
                    ).forEach { (lbl, w, h) ->
                        val sel = cfg.width == w
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(28.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (sel) AccentBlue else InputBg)
                                .border(0.5.dp, if (sel) AccentBlueBright else PanelBorderLight, RoundedCornerShape(4.dp))
                                .clickable { viewModel.updateRenderConfig { it.copy(width = w, height = h) } }
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(lbl, color = if (sel) Color.White else TextPrimary, fontSize = 10.sp)
                            Text("${w}×${h}", color = if (sel) Color.White.copy(alpha = 0.8f) else TextMuted, fontSize = 9.sp, fontFamily = JetBrainsMonoFamily)
                        }
                    }

                    Text("Qualidade", color = TextSecondary, fontSize = 10.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("Rascunho", "Média", "Alta").forEach { q ->
                            val sel = cfg.qualityLabel == q
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(26.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (sel) AccentBlue else InputBg)
                                    .border(0.5.dp, if (sel) AccentBlueBright else PanelBorderLight, RoundedCornerShape(4.dp))
                                    .clickable { viewModel.updateRenderConfig { it.copy(qualityLabel = q) } },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(q, color = if (sel) Color.White else TextPrimary, fontSize = 10.sp)
                            }
                        }
                    }

                    HorizontalDivider(color = PanelDivider)

                    ResponsiveToggleRow(
                        label = "Sombras",
                        checked = cfg.includeShadows,
                        onCheckedChange = { c -> viewModel.updateRenderConfig { it.copy(includeShadows = c) } },
                        labelColor = TextPrimary,
                        labelFontSize = 10.sp,
                        checkedColor = AccentBlue,
                        modifier = Modifier.fillMaxWidth(),
                        toggleModifier = Modifier.height(22.dp)
                    )
                    ResponsiveToggleRow(
                        label = "Iluminação",
                        checked = cfg.includeLighting,
                        onCheckedChange = { c -> viewModel.updateRenderConfig { it.copy(includeLighting = c) } },
                        labelColor = TextPrimary,
                        labelFontSize = 10.sp,
                        checkedColor = AccentBlue,
                        modifier = Modifier.fillMaxWidth(),
                        toggleModifier = Modifier.height(22.dp)
                    )

                    if (cameras.isNotEmpty()) {
                        HorizontalDivider(color = PanelDivider)
                        Text("Câmera Ativa", color = TextSecondary, fontSize = 10.sp)
                        cameras.forEach { cam ->
                            val sel = uiState.scene.activeCameraObjectId == cam.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(26.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (sel) AccentBlue else InputBg)
                                    .clickable {
                                        viewModel.selectObject(cam.id)
                                        viewModel.setCameraPreset(CameraViewPreset.SCENE_CAMERA)
                                    }
                                    .padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(BlenderIcons.Camera, null, tint = if (sel) Color.White else TextSecondary, modifier = Modifier.size(12.dp))
                                Text(cam.name, color = if (sel) Color.White else TextPrimary, fontSize = 10.sp)
                            }
                        }
                    }

                    HorizontalDivider(color = PanelDivider)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Formato", color = TextSecondary, fontSize = 10.sp)
                        Text("PNG (RGBA)", color = TextPrimary, fontSize = 10.sp, fontFamily = JetBrainsMonoFamily)
                    }
                }
            }

            if (isWide) {
                Row(modifier = Modifier.fillMaxSize()) {
                    previewArea(Modifier.weight(1f).fillMaxHeight())
                    settingsPanel(Modifier.width(248.dp).fillMaxHeight())
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(PanelSurface)
                            .border(0.5.dp, PanelBorder)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("Prévia", "Configurações").forEachIndexed { idx, label ->
                            val sel = mobileTab == idx
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(26.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (sel) AccentBlue else PanelSurfaceElevated)
                                    .border(0.5.dp, if (sel) AccentBlueBright else PanelBorderLight, RoundedCornerShape(4.dp))
                                    .clickable { mobileTab = idx },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(label, color = if (sel) Color.White else TextPrimary, fontSize = 10.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium)
                            }
                        }
                    }
                    if (mobileTab == 0) {
                        previewArea(Modifier.weight(1f).fillMaxWidth())
                    } else {
                        settingsPanel(Modifier.weight(1f).fillMaxWidth())
                    }
                }
            }
        }
    }
}
