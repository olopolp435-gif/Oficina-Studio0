package com.example.editor.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.EditMode
import com.example.core.EditorScreen
import com.example.core.ShadingMode
import com.example.core.TransformTool
import com.example.core.Vec2
import com.example.core.Vec3
import com.example.editor.EditorUiState
import com.example.editor.EditorViewModel
import com.example.editor.UvUnwrapMode
import com.example.editor.components.AxisOrientationGizmo
import com.example.editor.components.BlenderBarIconButton
import com.example.editor.components.BlenderIcons
import com.example.editor.components.BlenderWorkspaceBar
import com.example.editor.components.useDesktopWorkspace
import com.example.materials.ProceduralTextureType
import com.example.materials.TextureGenerator
import com.example.render.Viewport3DSurface
import com.example.render.ViewportRenderSnapshot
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
import com.example.ui.theme.SelectionOrange
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ToolbarBg

private enum class UvTransformMode(val label: String) {
    PAN("Navegar"),
    MOVE("Mover UV"),
    SCALE("Escalar"),
    ROTATE("Girar")
}

@Composable
fun UvEditingScreen(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    onOpenMenu: () -> Unit = {},
    onOpenAddDialog: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenHome: () -> Unit = {}
) {
    BackHandler { viewModel.navigateTo(EditorScreen.LAYOUT) }

    val activeObj = uiState.scene.activeObject
    val mesh = activeObj?.mesh
    val activeMat = activeObj?.let { uiState.scene.materialFor(it) }
    val isDesktopWorkspace = useDesktopWorkspace()

    var unwrapMenuOpen by remember { mutableStateOf(false) }
    var uvMode by remember { mutableStateOf(UvTransformMode.PAN) }
    var mobileTab by remember { mutableStateOf(0) } // 0 = Editor UV, 1 = Prévia 3D
    var showGrid by remember { mutableStateOf(true) }
    var showChecker by remember { mutableStateOf(true) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var uvZoom by remember { mutableFloatStateOf(1f) }
    var selectedUvVerts by remember(activeObj?.id) { mutableStateOf(setOf<Int>()) }

    val previewTexture = remember(activeMat?.textureType, showChecker) {
        when {
            activeMat != null && activeMat.textureType != ProceduralTextureType.NONE &&
                activeMat.textureType != ProceduralTextureType.CUSTOM ->
                TextureGenerator.generate(activeMat.textureType, 256)
            showChecker -> TextureGenerator.generate(ProceduralTextureType.CHECKER, 256)
            else -> null
        }
    }

    val snapshot = remember(uiState.scene, uiState.camera, uiState.settings, uiState.cursor3D) {
        ViewportRenderSnapshot(
            scene = uiState.scene,
            camera = uiState.camera,
            settings = uiState.settings.copy(
                shadingMode = if (uiState.settings.shadingMode == ShadingMode.WIREFRAME) ShadingMode.WIREFRAME else ShadingMode.MATERIAL
            ),
            tool = TransformTool.SELECT,
            editMode = EditMode.FACE,
            isSculptMode = false,
            cursor3D = uiState.cursor3D
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDeep)
    ) {
        BlenderWorkspaceBar(
            activeScreen = EditorScreen.UV_EDITING,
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

        // Contextual UV Editing toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .background(ToolbarBg)
                .border(0.5.dp, PanelBorder)
                .padding(horizontal = 6.dp)
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(BlenderIcons.Grid, null, tint = TextSecondary, modifier = Modifier.size(14.dp))
            Text("Editor UV", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)

            VerticalDivider(modifier = Modifier.height(18.dp), color = PanelDivider)

            // Unwrap dropdown
            Box {
                Row(
                    modifier = Modifier
                        .height(25.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(PanelSurfaceElevated)
                        .border(0.5.dp, PanelBorderLight, RoundedCornerShape(4.dp))
                        .clickable { unwrapMenuOpen = true }
                        .padding(horizontal = 8.dp)
                        .testTag("uv_unwrap_dropdown"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(BlenderIcons.Layers, null, tint = TextPrimary, modifier = Modifier.size(13.dp))
                    Text("Desembrulhar UV", color = TextPrimary, fontSize = 10.sp)
                    Icon(BlenderIcons.ChevronDown, null, tint = TextSecondary, modifier = Modifier.size(11.dp))
                }
                DropdownMenu(
                    expanded = unwrapMenuOpen,
                    onDismissRequest = { unwrapMenuOpen = false },
                    containerColor = PanelSurfaceElevated
                ) {
                    UvUnwrapMode.entries.forEach { mode ->
                        DropdownMenuItem(
                            text = { Text(mode.label, color = TextPrimary, fontSize = 11.sp) },
                            onClick = {
                                unwrapMenuOpen = false
                                viewModel.unwrapActiveMesh(mode)
                            }
                        )
                    }
                }
            }

            // Transform mode buttons
            UvTransformMode.entries.forEach { mode ->
                val sel = uvMode == mode
                Box(
                    modifier = Modifier
                        .height(25.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (sel) AccentBlue else PanelSurfaceElevated)
                        .border(0.5.dp, if (sel) AccentBlueBright else PanelBorderLight, RoundedCornerShape(4.dp))
                        .clickable { uvMode = mode }
                        .padding(horizontal = 8.dp)
                        .testTag("uv_mode_${mode.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(mode.label, color = if (sel) Color.White else TextPrimary, fontSize = 10.sp)
                }
            }

            VerticalDivider(modifier = Modifier.height(18.dp), color = PanelDivider)

            // Quick UV actions
            UvActionButton("Pack UV", "uv_pack_button") {
                viewModel.unwrapActiveMesh(UvUnwrapMode.BOX)
            }
            UvActionButton("Girar 90°", "uv_rotate_90_button") {
                viewModel.transformActiveUvs(0f, 0f, scale = 1f, rotateDeg = 90f)
            }
            UvActionButton("Reiniciar Vista", "uv_reset_view_button") {
                panOffset = Offset.Zero
                uvZoom = 1f
            }

            VerticalDivider(modifier = Modifier.height(18.dp), color = PanelDivider)

            BlenderBarIconButton(
                icon = BlenderIcons.Grid,
                contentDescription = "Grade UV",
                active = showGrid,
                size = 25.dp,
                onClick = { showGrid = !showGrid },
                testTag = "uv_grid_toggle"
            )
            BlenderBarIconButton(
                icon = BlenderIcons.ImageIcon,
                contentDescription = "Fundo Xadrez",
                active = showChecker,
                size = 25.dp,
                onClick = { showChecker = !showChecker },
                testTag = "uv_checker_toggle"
            )
        }

        // Responsive Split: side-by-side on Desktop, tabbed full-screen pane on Mobile
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val isWide = isDesktopWorkspace

            val uvEditorPanel: @Composable (Modifier) -> Unit = { mod ->
                Column(
                    modifier = mod
                        .background(BgDeep)
                        .border(0.5.dp, PanelBorder)
                ) {
                    // UV info strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(24.dp)
                            .background(PanelSurface)
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (activeObj != null) "Malha: ${activeObj.name} • ${mesh?.faceCount ?: 0} faces" else "Nenhum objeto selecionado",
                            color = TextSecondary,
                            fontSize = 10.sp
                        )
                        Text(
                            text = "Zoom ${(uvZoom * 100).toInt()}%",
                            color = TextMuted,
                            fontSize = 10.sp,
                            fontFamily = JetBrainsMonoFamily
                        )
                    }

                    // Interactive UV Canvas
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .background(InputBg)
                            .pointerInput(uvMode, activeObj?.id) {
                                detectTransformGestures { _, pan, zoom, rotation ->
                                    when (uvMode) {
                                        UvTransformMode.PAN -> {
                                            panOffset += pan
                                            uvZoom = (uvZoom * zoom).coerceIn(0.45f, 4.0f)
                                        }
                                        UvTransformMode.MOVE -> {
                                            val scalePx = (size.width.coerceAtLeast(1) * 0.72f * uvZoom)
                                            viewModel.transformActiveUvs(
                                                dx = pan.x / scalePx,
                                                dy = -pan.y / scalePx
                                            )
                                        }
                                        UvTransformMode.SCALE -> {
                                            val factor = if (zoom != 1f) zoom else (1f - pan.y * 0.004f)
                                            viewModel.transformActiveUvs(0f, 0f, scale = factor.coerceIn(0.8f, 1.25f))
                                        }
                                        UvTransformMode.ROTATE -> {
                                            val deg = if (rotation != 0f) rotation else pan.x * 0.35f
                                            viewModel.transformActiveUvs(0f, 0f, rotateDeg = deg)
                                        }
                                    }
                                }
                            }
                            .testTag("uv_canvas")
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val pad = 28f
                            val square = (minOf(size.width, size.height) - pad * 2f).coerceAtLeast(60f) * uvZoom
                            val originX = (size.width - square) * 0.5f + panOffset.x
                            val originY = (size.height - square) * 0.5f + panOffset.y

                            // Draw texture / checker inside [0, 1] UV tile
                            previewTexture?.let { bmp ->
                                drawImage(
                                    image = bmp.asImageBitmap(),
                                    dstOffset = androidx.compose.ui.unit.IntOffset(originX.toInt(), originY.toInt()),
                                    dstSize = androidx.compose.ui.unit.IntSize(square.toInt(), square.toInt()),
                                    alpha = if (activeMat?.textureType != ProceduralTextureType.NONE) 0.55f else 0.28f
                                )
                            }

                            // Tile border
                            drawRect(
                                color = PanelBorderLight,
                                topLeft = Offset(originX, originY),
                                size = Size(square, square),
                                style = Stroke(width = 1.5f)
                            )

                            // UV grid lines
                            if (showGrid) {
                                val divisions = 8
                                for (i in 1 until divisions) {
                                    val t = i.toFloat() / divisions
                                    val col = if (i == divisions / 2) Color(0xFF606060).copy(alpha = 0.7f) else Color(0xFF424242).copy(alpha = 0.65f)
                                    drawLine(col, Offset(originX + square * t, originY), Offset(originX + square * t, originY + square), 1f)
                                    drawLine(col, Offset(originX, originY + square * t), Offset(originX + square, originY + square * t), 1f)
                                }
                            }

                            // Draw actual UV polygons, edges and vertices from mesh.faces
                            if (mesh != null) {
                                val edgeColor = Color(0xFFD8D8D8)
                                val activeEdgeColor = SelectionOrange
                                val faceFill = SelectionOrange.copy(alpha = 0.14f)
                                var vCounter = 0

                                mesh.faces.forEachIndexed { fIdx, face ->
                                    val uvs = if (face.uvs.size == face.vertexIndices.size) {
                                        face.uvs
                                    } else {
                                        face.vertexIndices.map { vi ->
                                            val v = mesh.vertices.getOrElse(vi) { Vec3.ZERO }
                                            Vec2(v.x * 0.5f + 0.5f, v.y * 0.5f + 0.5f)
                                        }
                                    }
                                    if (uvs.size < 2) return@forEachIndexed
                                    val pts = uvs.map { uv ->
                                        Offset(originX + uv.x * square, originY + (1f - uv.y) * square)
                                    }
                                    val isFaceSel = fIdx in mesh.selectedFaces

                                    // Fill polygon
                                    val path = androidx.compose.ui.graphics.Path().apply {
                                        moveTo(pts.first().x, pts.first().y)
                                        for (k in 1 until pts.size) lineTo(pts[k].x, pts[k].y)
                                        close()
                                    }
                                    drawPath(path, color = if (isFaceSel) SelectionOrange.copy(alpha = 0.28f) else faceFill)

                                    // Draw edges
                                    for (k in pts.indices) {
                                        val a = pts[k]
                                        val b = pts[(k + 1) % pts.size]
                                        drawLine(
                                            color = if (isFaceSel) activeEdgeColor else edgeColor.copy(alpha = 0.78f),
                                            start = a,
                                            end = b,
                                            strokeWidth = if (isFaceSel) 2.2f else 1.25f
                                        )
                                    }

                                    // Draw UV vertex dots
                                    pts.forEach { pt ->
                                        val isV = vCounter in selectedUvVerts
                                        drawCircle(
                                            color = if (isV || isFaceSel) SelectionOrange else Color.White,
                                            radius = if (isV) 4.2f else 2.8f,
                                            center = pt
                                        )
                                        vCounter++
                                    }
                                }
                            }
                        }

                        if (mesh == null) {
                            Text(
                                "Selecione uma malha para editar suas coordenadas UV",
                                color = TextMuted,
                                fontSize = 11.sp,
                                modifier = Modifier.align(Alignment.Center)
                            )
                        }
                    }

                    // Bottom UV compact summary strip
                    HorizontalDivider(color = PanelDivider)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(26.dp)
                            .background(PanelSurface)
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            "Modo: ${uvMode.label}",
                            color = AccentBlueBright,
                            fontSize = 10.sp
                        )
                        Text(
                            "Escala Material UV: ${String.format(java.util.Locale.US, "%.2f", activeMat?.uvScale?.x ?: 1f)}",
                            color = TextSecondary,
                            fontSize = 10.sp,
                            fontFamily = JetBrainsMonoFamily
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            "Arraste com 1 dedo • Pinça para zoom",
                            color = TextMuted,
                            fontSize = 9.sp
                        )
                    }
                }
            }

            val viewport3DPanel: @Composable (Modifier) -> Unit = { mod ->
                Box(modifier = mod.border(0.5.dp, PanelBorder)) {
                    Viewport3DSurface(
                        snapshot = snapshot,
                        modifier = Modifier.fillMaxSize(),
                        onOrbit = viewModel::orbitCamera,
                        onPan = viewModel::panCamera,
                        onZoom = viewModel::zoomCamera,
                        onTap = viewModel::onViewportTap
                    )
                    Text(
                        "Prévia 3D • ${activeObj?.name ?: "Cena"}",
                        color = TextPrimary.copy(alpha = 0.85f),
                        fontSize = 10.sp,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(BgDeep.copy(alpha = 0.6f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                    AxisOrientationGizmo(
                        camera = uiState.camera,
                        onPresetSelected = viewModel::setCameraPreset,
                        modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
                    )
                }
            }

            if (isWide) {
                Row(modifier = Modifier.fillMaxSize()) {
                    uvEditorPanel(Modifier.weight(0.54f).fillMaxHeight())
                    viewport3DPanel(Modifier.weight(0.46f).fillMaxHeight())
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
                        listOf("Editor UV", "Prévia 3D").forEachIndexed { idx, label ->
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
                        uvEditorPanel(Modifier.weight(1f).fillMaxWidth())
                    } else {
                        viewport3DPanel(Modifier.weight(1f).fillMaxWidth())
                    }
                }
            }
        }
    }
}

@Composable
private fun UvActionButton(label: String, testTag: String, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = PanelSurfaceElevated,
        border = BorderStroke(0.5.dp, PanelBorderLight),
        modifier = Modifier
            .height(25.dp)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
            Text(label, color = TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Medium)
        }
    }
}
