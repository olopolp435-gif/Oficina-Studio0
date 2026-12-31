package com.example.editor.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import com.example.editor.components.ResponsiveToggleRow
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.EditMode
import com.example.core.EditorScreen
import com.example.core.MatcapPreset
import com.example.core.ShadingMode
import com.example.core.TransformTool
import com.example.editor.EditorUiState
import com.example.editor.EditorViewModel
import com.example.editor.components.AxisOrientationGizmo
import com.example.editor.components.BlenderBarIconButton
import com.example.editor.components.BlenderIcons
import com.example.editor.components.BlenderWorkspaceBar
import com.example.editor.components.useDesktopWorkspace
import com.example.render.Viewport3DSurface
import com.example.render.ViewportRenderSnapshot
import com.example.sculpt.SculptBrush
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentBlueBright
import com.example.ui.theme.BgDeep
import com.example.ui.theme.HeaderBg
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
import java.util.Locale

private fun sculptBrushGlyph(brush: SculptBrush) = when (brush) {
    SculptBrush.DRAW -> BlenderIcons.Brush
    SculptBrush.SMOOTH -> BlenderIcons.Smooth
    SculptBrush.GRAB -> BlenderIcons.Move
    SculptBrush.INFLATE -> BlenderIcons.Scale
    SculptBrush.CLAY -> BlenderIcons.Layers
    SculptBrush.CLAY_STRIPS -> BlenderIcons.Layers
    SculptBrush.CREASE -> BlenderIcons.Annotate
    SculptBrush.FLATTEN -> BlenderIcons.Inset
    SculptBrush.PINCH -> BlenderIcons.Mirror
    SculptBrush.SCRAPE -> BlenderIcons.Bevel
    SculptBrush.MASK -> BlenderIcons.Overlays
    SculptBrush.TRIM -> BlenderIcons.LoopCut
}

@Composable
fun SculptScreen(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    onOpenMenu: () -> Unit = {},
    onOpenAddDialog: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenHome: () -> Unit = {}
) {
    BackHandler { viewModel.navigateTo(EditorScreen.LAYOUT) }
    val sculpt = uiState.sculptSettings
    val activeMesh = uiState.scene.activeObject?.mesh
    val isDesktopWorkspace = useDesktopWorkspace()

    var cursorX by remember { mutableFloatStateOf(0f) }
    var cursorY by remember { mutableFloatStateOf(0f) }
    var cursorActive by remember { mutableStateOf(false) }
    var showPanel by remember(isDesktopWorkspace) { mutableStateOf(isDesktopWorkspace) }

    val snapshot = remember(uiState.scene, uiState.camera, uiState.settings, uiState.cursor3D) {
        ViewportRenderSnapshot(
            scene = uiState.scene,
            camera = uiState.camera,
            settings = uiState.settings,
            tool = TransformTool.SELECT,
            editMode = EditMode.OBJECT,
            isSculptMode = true,
            cursor3D = uiState.cursor3D
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDeep)
    ) {
        // Unified Blender Workspace Tab Bar
        BlenderWorkspaceBar(
            activeScreen = uiState.activeScreen,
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

        // Sculpt Context Bar (Brush Strength / Radius / Symmetry / Shading)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .background(ToolbarBg)
                .border(0.5.dp, PanelBorder)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(BlenderIcons.Brush, null, tint = TextSecondary, modifier = Modifier.size(13.dp))
                Text(
                    sculpt.activeBrush.label,
                    color = TextPrimary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )

                // Shading switcher
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(PanelSurface)
                        .border(0.5.dp, PanelBorderLight, RoundedCornerShape(4.dp))
                        .padding(1.dp),
                    horizontalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    listOf(
                        ShadingMode.CLAY to "Clay",
                        ShadingMode.MATCAP to "MatCap",
                        ShadingMode.SOLID to "Sólido",
                        ShadingMode.MATERIAL to "Mat."
                    ).forEach { (mode, lbl) ->
                        val sel = uiState.settings.shadingMode == mode
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(3.dp))
                                .background(if (sel) AccentBlue else Color.Transparent)
                                .clickable { viewModel.setShadingMode(mode) }
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                                .testTag("shading_${mode.name.lowercase()}")
                        ) {
                            Text(lbl, color = if (sel) Color.White else TextSecondary, fontSize = 9.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }

                // Symmetry quick pill
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (sculpt.symmetryX) AccentBlue else PanelSurfaceElevated)
                        .border(0.5.dp, PanelBorderLight, RoundedCornerShape(4.dp))
                        .clickable { viewModel.updateSculptSettings { it.copy(symmetryX = !it.symmetryX) } }
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text("Simetria X", color = if (sculpt.symmetryX) Color.White else TextSecondary, fontSize = 9.sp)
                }

                activeMesh?.let {
                    Text(
                        "${it.vertexCount}V • ${it.faceCount}F",
                        color = TextMuted,
                        fontSize = 9.sp,
                        fontFamily = JetBrainsMonoFamily
                    )
                }
            }

            BlenderBarIconButton(
                icon = BlenderIcons.PanelToggle,
                contentDescription = "Painel de Escultura",
                active = showPanel,
                size = 26.dp,
                onClick = { showPanel = !showPanel },
                testTag = "sculpt_panel_toggle"
            )
        }

        // Main Sculpt Workspace
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val isWide = isDesktopWorkspace
            Row(modifier = Modifier.fillMaxSize()) {
                // Left Sculpt Brush Rail
                Column(
                    modifier = Modifier
                        .width(58.dp)
                        .fillMaxHeight()
                        .background(PanelSurface)
                        .border(0.5.dp, PanelBorder)
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 4.dp, horizontal = 3.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    val coreBrushes = listOf(
                        SculptBrush.DRAW,
                        SculptBrush.CLAY,
                        SculptBrush.SMOOTH,
                        SculptBrush.GRAB,
                        SculptBrush.INFLATE,
                        SculptBrush.FLATTEN,
                        SculptBrush.CREASE
                    )
                    val secondaryBrushes = SculptBrush.entries.filterNot { it in coreBrushes }

                    coreBrushes.forEach { brush ->
                        val sel = sculpt.activeBrush == brush
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (sel) AccentBlue else Color.Transparent)
                                .clickable { viewModel.updateSculptSettings { it.copy(activeBrush = brush) } }
                                .padding(vertical = 5.dp, horizontal = 2.dp)
                                .testTag("brush_${brush.name.lowercase()}"),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                sculptBrushGlyph(brush),
                                brush.label,
                                tint = if (sel) Color.White else TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                brush.label,
                                color = if (sel) Color.White else TextSecondary,
                                fontSize = 7.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    HorizontalDivider(color = PanelDivider, modifier = Modifier.padding(vertical = 3.dp, horizontal = 4.dp))

                    secondaryBrushes.forEach { brush ->
                        val sel = sculpt.activeBrush == brush
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (sel) AccentBlue else Color.Transparent)
                                .clickable { viewModel.updateSculptSettings { it.copy(activeBrush = brush) } }
                                .padding(vertical = 5.dp, horizontal = 2.dp)
                                .testTag("brush_${brush.name.lowercase()}"),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                sculptBrushGlyph(brush),
                                brush.label,
                                tint = if (sel) Color.White else TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                brush.label,
                                color = if (sel) Color.White else TextSecondary,
                                fontSize = 7.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Live 3D Sculpt Viewport
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .border(0.5.dp, PanelBorder)
                ) {
                    var cutFrom by remember { mutableStateOf<Offset?>(null) }
                    Viewport3DSurface(
                        cutMode = sculpt.activeBrush == SculptBrush.TRIM,
                        snapshot = snapshot,
                        modifier = Modifier.fillMaxSize(),
                        onOrbit = viewModel::orbitCamera,
                        onPan = viewModel::panCamera,
                        onZoom = viewModel::zoomCamera,
                        onTap = { _, _, _, _ -> },
                        onSculptStroke = viewModel::onSculptStroke,
                        onSculptEnd = viewModel::onSculptStrokeEnd,
                        onBrushCursorChanged = { x, y, active ->
                            cursorX = x
                            cursorY = y
                            cursorActive = active
                            cutFrom = if (!active) null else cutFrom ?: Offset(x, y)
                        }
                    )

                    val from = cutFrom
                    if (sculpt.activeBrush == SculptBrush.TRIM && cursorActive && from != null) {
                        Canvas(Modifier.fillMaxSize()) {
                            drawLine(Color(0xFFFF6B5E), from, Offset(cursorX, cursorY), strokeWidth = 4f)
                        }
                    }

                    if (cursorActive) {
                        val ringColor = when {
                            sculpt.activeBrush == SculptBrush.MASK -> Color(0xFF9C7AFF)
                            sculpt.invert -> SelectionOrange
                            else -> AccentBlueBright
                        }
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val approxPx = (sculpt.radius * (size.minDimension * 0.22f) * (6.2f / uiState.camera.distance.coerceIn(1.5f, 20f)))
                                .coerceIn(22f, size.minDimension * 0.42f)
                            drawCircle(ringColor.copy(alpha = 0.12f), radius = approxPx, center = Offset(cursorX, cursorY))
                            drawCircle(ringColor.copy(alpha = 0.85f), radius = approxPx, center = Offset(cursorX, cursorY), style = Stroke(width = 2f))
                            drawCircle(Color.White.copy(alpha = 0.9f), radius = 3f, center = Offset(cursorX, cursorY))
                        }
                    }

                    AxisOrientationGizmo(
                        camera = uiState.camera,
                        onPresetSelected = viewModel::setCameraPreset,
                        modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
                    )

                    if (uiState.isBusy) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = PanelSurface.copy(alpha = 0.94f),
                            border = BorderStroke(0.5.dp, PanelBorderLight),
                            modifier = Modifier.align(Alignment.Center)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = TextPrimary)
                                Text("Processando malha...", color = TextPrimary, fontSize = 10.sp)
                            }
                        }
                    }
                }

                // Right Brush & Topology Settings Panel
                if (showPanel) {
                    Column(
                        modifier = Modifier
                            .width(if (isWide) 204.dp else 174.dp)
                            .fillMaxHeight()
                            .background(PanelSurface)
                            .border(0.5.dp, PanelBorder)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(26.dp)
                                .background(HeaderBg)
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Configurações do Pincel", color = TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        }

                        Column(
                            modifier = Modifier
                                .verticalScroll(rememberScrollState())
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (uiState.settings.shadingMode == ShadingMode.MATCAP) {
                                Text("MatCap: ${uiState.settings.matcapPreset.label}", color = TextSecondary, fontSize = 9.sp)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    MatcapPreset.entries.forEach { preset ->
                                        val selected = uiState.settings.matcapPreset == preset
                                        Box(
                                            modifier = Modifier
                                                .size(26.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    Brush.radialGradient(
                                                        listOf(Color(preset.highlightHex), Color(preset.baseHex), Color(preset.shadowHex))
                                                    )
                                                )
                                                .border(if (selected) 2.dp else 0.5.dp, if (selected) AccentBlueBright else PanelBorderLight, CircleShape)
                                                .clickable { viewModel.setMatcapPreset(preset) }
                                        )
                                    }
                                }
                                HorizontalDivider(color = PanelDivider, modifier = Modifier.padding(vertical = 2.dp))
                            }

                            SculptParamSlider("Raio", sculpt.radius, 0.10f..1.80f) { v ->
                                viewModel.updateSculptSettings { it.copy(radius = v) }
                            }
                            SculptParamSlider("Intensidade", sculpt.strength, 0.05f..1.0f) { v ->
                                viewModel.updateSculptSettings { it.copy(strength = v) }
                            }
                            SculptParamSlider("Suavização", sculpt.smoothness, 0.10f..1.0f) { v ->
                                viewModel.updateSculptSettings { it.copy(smoothness = v) }
                            }

                            SculptSwitch("Pressão do Toque", sculpt.useTouchPressure) { c ->
                                viewModel.updateSculptSettings { it.copy(useTouchPressure = c) }
                            }
                            SculptSwitch("Simetria X", sculpt.symmetryX) { c ->
                                viewModel.updateSculptSettings { it.copy(symmetryX = c) }
                            }
                            SculptSwitch("Inverter (-)", sculpt.invert) { c ->
                                viewModel.updateSculptSettings { it.copy(invert = c) }
                            }
                            SculptSwitch("Aramado", uiState.settings.showWireframe) { c ->
                                viewModel.updateSettings { it.copy(showWireframe = c) }
                            }

                            HorizontalDivider(color = PanelDivider, modifier = Modifier.padding(vertical = 2.dp))

                            SculptSwitch("Dynamic Topology", sculpt.dyntopoEnabled) { c ->
                                viewModel.updateSculptSettings { it.copy(dyntopoEnabled = c) }
                            }
                            if (sculpt.dyntopoEnabled) {
                                SculptParamSlider("Detalhe", sculpt.dyntopoDetail, 0.12f..0.55f) { v ->
                                    viewModel.updateSculptSettings { it.copy(dyntopoDetail = v) }
                                }
                            }

                            HorizontalDivider(color = PanelDivider, modifier = Modifier.padding(vertical = 2.dp))
                            Text("Remesh & Malha", color = TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)

                            OutlinedButton(
                                onClick = viewModel::subdivideSurfaceForSculpt,
                                enabled = !uiState.isBusy,
                                shape = RoundedCornerShape(4.dp),
                                border = BorderStroke(0.5.dp, PanelBorderLight),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                modifier = Modifier.fillMaxWidth().height(28.dp)
                            ) {
                                Text("Subdividir", color = TextPrimary, fontSize = 10.sp)
                            }

                            SculptParamSlider("Voxel", sculpt.voxelSize, 0.14f..0.45f) { v ->
                                viewModel.updateSculptSettings { it.copy(voxelSize = v) }
                            }

                            OutlinedButton(
                                onClick = viewModel::voxelRemeshActive,
                                enabled = !uiState.isBusy,
                                shape = RoundedCornerShape(4.dp),
                                border = BorderStroke(0.5.dp, PanelBorderLight),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                modifier = Modifier.fillMaxWidth().height(28.dp)
                            ) {
                                Text("Voxel Remesh", color = TextPrimary, fontSize = 10.sp)
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    onClick = viewModel::smoothActiveMesh,
                                    enabled = !uiState.isBusy,
                                    shape = RoundedCornerShape(4.dp),
                                    border = BorderStroke(0.5.dp, PanelBorderLight),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                                    modifier = Modifier.weight(1f).height(26.dp)
                                ) {
                                    Text("Suavizar", color = TextPrimary, fontSize = 9.sp)
                                }
                                OutlinedButton(
                                    onClick = viewModel::recalculateNormalsActive,
                                    enabled = !uiState.isBusy,
                                    shape = RoundedCornerShape(4.dp),
                                    border = BorderStroke(0.5.dp, PanelBorderLight),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                                    modifier = Modifier.weight(1f).height(26.dp)
                                ) {
                                    Text("Normais", color = TextPrimary, fontSize = 9.sp)
                                }
                            }

                            OutlinedButton(
                                onClick = viewModel::clearSculptMask,
                                shape = RoundedCornerShape(4.dp),
                                border = BorderStroke(0.5.dp, PanelBorderLight),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                modifier = Modifier.fillMaxWidth().height(26.dp)
                            ) {
                                Text("Limpar Máscara", color = TextPrimary, fontSize = 9.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SculptParamSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = TextSecondary, fontSize = 9.sp)
            Text(String.format(Locale.US, "%.2f", value), color = TextPrimary, fontSize = 9.sp, fontFamily = JetBrainsMonoFamily)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = TextPrimary,
                activeTrackColor = PanelBorderLight,
                inactiveTrackColor = InputBg
            ),
            modifier = Modifier.height(18.dp)
        )
    }
}

@Composable
private fun SculptSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    ResponsiveToggleRow(
        label = label,
        checked = checked,
        onCheckedChange = onChange,
        labelColor = TextPrimary,
        labelFontSize = 9.sp,
        checkedColor = AccentBlue,
        modifier = Modifier.fillMaxWidth().height(24.dp)
    )
}
