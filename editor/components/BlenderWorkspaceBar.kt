package com.example.editor.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.CameraViewPreset
import com.example.core.EditMode
import com.example.core.EditorScreen
import com.example.core.EditorSettings
import com.example.core.ShadingMode
import com.example.core.TransformOrientation
import com.example.core.TransformPivot
import com.example.core.TransformTool
import com.example.core.Vec3
import com.example.modeling.ModelingTool
import com.example.render.OrbitCameraState
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentBlueBright
import com.example.ui.theme.AxisBlue
import com.example.ui.theme.AxisGreen
import com.example.ui.theme.AxisRed
import com.example.ui.theme.HeaderBg
import com.example.ui.theme.PanelBorder
import com.example.ui.theme.PanelBorderLight
import com.example.ui.theme.PanelDivider
import com.example.ui.theme.PanelSurface
import com.example.ui.theme.PanelSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ToolbarBg

/**
 * Blender-style top workspace tab bar.
 * STRICTLY contains NO FPS counter and NO permanent Play button.
 */
@Composable
fun BlenderWorkspaceBar(
    activeScreen: EditorScreen,
    canUndo: Boolean,
    canRedo: Boolean,
    onMenuClick: () -> Unit,
    onSelectWorkspace: (EditorScreen) -> Unit,
    onAddClick: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSettingsClick: () -> Unit,
    onHomeClick: (() -> Unit)? = null,
    showMenuButton: Boolean = !useDesktopWorkspace(),
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val barHeight = if (compact) 28.dp else 36.dp
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(barHeight)
            .background(HeaderBg)
            .border(width = 0.5.dp, color = PanelBorder)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        // Show hamburger menu ONLY on narrow mobile where BlenderMenuBar is absent.
        // Duplicate Home button is intentionally removed: Tela Inicial lives once in Arquivo -> Tela Inicial.
        if (showMenuButton) {
            BlenderBarIconButton(
                icon = BlenderIcons.Menu,
                contentDescription = "Menu",
                onClick = onMenuClick,
                testTag = "top_menu_button"
            )
            VerticalDivider(
                modifier = Modifier.height(18.dp).padding(horizontal = 2.dp),
                color = PanelDivider
            )
        }

        // Horizontally scrollable Blender workspace tabs
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            EditorScreen.entries.forEach { screen ->
                val selected = screen == activeScreen
                val bg by animateColorAsState(
                    targetValue = if (selected) AccentBlue else Color.Transparent,
                    animationSpec = spring(stiffness = 700f),
                    label = "workspace_tab_bg"
                )
                Box(
                    modifier = Modifier
                        .height(28.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(bg)
                        .clickable { onSelectWorkspace(screen) }
                        .padding(horizontal = 9.dp)
                        .testTag("tab_${screen.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = screen.tabLabel,
                        color = if (selected) Color.White else TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // "+" add object shortcut button right after tabs (matching Blender top bar)
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(PanelSurfaceElevated.copy(alpha = 0.7f))
                    .clickable(onClick = onAddClick)
                    .testTag("topbar_add_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(BlenderIcons.Plus, "Adicionar objeto", tint = TextPrimary, modifier = Modifier.size(15.dp))
            }
        }

        VerticalDivider(
            modifier = Modifier.height(20.dp).padding(horizontal = 1.dp),
            color = PanelDivider
        )

        // Compact Undo / Redo / Settings
        BlenderBarIconButton(
            icon = BlenderIcons.Undo,
            contentDescription = "Desfazer",
            enabled = canUndo,
            onClick = onUndo,
            testTag = "undo_button"
        )
        BlenderBarIconButton(
            icon = BlenderIcons.Redo,
            contentDescription = "Refazer",
            enabled = canRedo,
            onClick = onRedo,
            testTag = "redo_button"
        )
        BlenderBarIconButton(
            icon = BlenderIcons.Settings,
            contentDescription = "Preferências",
            onClick = onSettingsClick,
            testTag = "settings_button"
        )
    }
}

/**
 * Contextual sub-toolbar directly under workspace tabs for Layout & Modeling.
 * Zero animation/playback controls here.
 */
@Composable
fun ViewportContextHeader(
    isModelingTab: Boolean,
    editMode: EditMode,
    settings: EditorSettings,
    showLeftRail: Boolean,
    showRightPanel: Boolean,
    onToggleLeftRail: () -> Unit,
    onToggleRightPanel: () -> Unit,
    onEditModeChange: (EditMode) -> Unit,
    onOrientationChange: (TransformOrientation) -> Unit,
    onPivotChange: (TransformPivot) -> Unit,
    onToggleSnap: () -> Unit,
    onSnapStepChange: (Float) -> Unit,
    onToggleProportional: () -> Unit,
    onUpdateSettings: ((EditorSettings) -> EditorSettings) -> Unit,
    onShadingChange: (ShadingMode) -> Unit,
    onApplyModelingTool: (ModelingTool) -> Unit,
    onSelectAll: () -> Unit,
    onSelectNone: () -> Unit,
    onInvertSelection: () -> Unit,
    onSelectByType: (com.example.scene.SceneObjectType) -> Unit,
    isMaximized: Boolean = false,
    onToggleMaximize: (() -> Unit)? = null,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    var modeMenuOpen by remember { mutableStateOf(false) }
    var orientMenuOpen by remember { mutableStateOf(false) }
    var pivotMenuOpen by remember { mutableStateOf(false) }
    var snapMenuOpen by remember { mutableStateOf(false) }
    var overlayMenuOpen by remember { mutableStateOf(false) }
    var meshMenuOpen by remember { mutableStateOf(false) }
    var selectMenuOpen by remember { mutableStateOf(false) }

    val barHeight = if (compact) 30.dp else 34.dp
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(barHeight)
            .background(ToolbarBg)
            .border(width = 0.5.dp, color = PanelBorder)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        // Toggle left tool rail
        BlenderBarIconButton(
            icon = BlenderIcons.SelectBox,
            contentDescription = "Alternar barra de ferramentas",
            active = showLeftRail,
            size = 26.dp,
            onClick = onToggleLeftRail,
            testTag = "toggle_left_rail_button"
        )

        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Mode selector dropdown
            Box {
                val modeIcon = when (editMode) {
                    EditMode.OBJECT -> BlenderIcons.ObjectMode
                    EditMode.VERTEX -> BlenderIcons.EditModeVertex
                    EditMode.EDGE -> BlenderIcons.EditModeEdge
                    EditMode.FACE -> BlenderIcons.EditModeFace
                }
                BlenderDropdownChip(
                    icon = modeIcon,
                    label = editMode.label,
                    testTag = "edit_mode_button",
                    onClick = { modeMenuOpen = true }
                )
                DropdownMenu(
                    expanded = modeMenuOpen,
                    onDismissRequest = { modeMenuOpen = false },
                    containerColor = PanelSurfaceElevated
                ) {
                    EditMode.entries.forEach { mode ->
                        val ic = when (mode) {
                            EditMode.OBJECT -> BlenderIcons.ObjectMode
                            EditMode.VERTEX -> BlenderIcons.EditModeVertex
                            EditMode.EDGE -> BlenderIcons.EditModeEdge
                            EditMode.FACE -> BlenderIcons.EditModeFace
                        }
                        DropdownMenuItem(
                            leadingIcon = { Icon(ic, null, tint = if (editMode == mode) AccentBlueBright else TextSecondary, modifier = Modifier.size(16.dp)) },
                            text = { Text(mode.label, color = TextPrimary, fontSize = 11.sp) },
                            onClick = { modeMenuOpen = false; onEditModeChange(mode) }
                        )
                    }
                }
            }

            // Quick Vertex / Edge / Face selection buttons (Blender Edit Mode header)
            if (editMode != EditMode.OBJECT) {
                EditSubModeButtons(editMode = editMode, onEditModeChange = onEditModeChange)
            }

            // Modeling contextual menu (Extrude, Inset, Bevel, Loop Cut, etc.)
            if (isModelingTab || editMode != EditMode.OBJECT) {
                Box {
                    BlenderDropdownChip(
                        icon = BlenderIcons.Extrude,
                        label = "Malha",
                        testTag = "modeling_mesh_menu",
                        onClick = { meshMenuOpen = true }
                    )
                    DropdownMenu(
                        expanded = meshMenuOpen,
                        onDismissRequest = { meshMenuOpen = false },
                        containerColor = PanelSurfaceElevated
                    ) {
                        ModelingTool.entries.forEach { tool ->
                            DropdownMenuItem(
                                text = { Text(tool.label, color = TextPrimary, fontSize = 11.sp) },
                                onClick = { meshMenuOpen = false; onApplyModelingTool(tool) }
                            )
                        }
                    }
                }
            }

            // Selection dropdown menu (real scene selection actions)
            Box {
                BlenderTextActionChip(label = "Selecionar", onClick = { selectMenuOpen = true })
                DropdownMenu(
                    expanded = selectMenuOpen,
                    onDismissRequest = { selectMenuOpen = false },
                    containerColor = PanelSurfaceElevated
                ) {
                    DropdownMenuItem(
                        text = { Text("Selecionar Todos", color = TextPrimary, fontSize = 11.sp) },
                        onClick = { selectMenuOpen = false; onSelectAll() }
                    )
                    DropdownMenuItem(
                        text = { Text("Desselecionar Tudo", color = TextPrimary, fontSize = 11.sp) },
                        onClick = { selectMenuOpen = false; onSelectNone() }
                    )
                    DropdownMenuItem(
                        text = { Text("Inverter Seleção", color = TextPrimary, fontSize = 11.sp) },
                        onClick = { selectMenuOpen = false; onInvertSelection() }
                    )
                    HorizontalDivider(color = PanelDivider)
                    DropdownMenuItem(
                        text = { Text("Selecionar Malhas", color = TextPrimary, fontSize = 11.sp) },
                        onClick = { selectMenuOpen = false; onSelectByType(com.example.scene.SceneObjectType.MESH) }
                    )
                    DropdownMenuItem(
                        text = { Text("Selecionar Luzes", color = TextPrimary, fontSize = 11.sp) },
                        onClick = { selectMenuOpen = false; onSelectByType(com.example.scene.SceneObjectType.LIGHT) }
                    )
                    DropdownMenuItem(
                        text = { Text("Selecionar Câmeras", color = TextPrimary, fontSize = 11.sp) },
                        onClick = { selectMenuOpen = false; onSelectByType(com.example.scene.SceneObjectType.CAMERA) }
                    )
                }
            }

            VerticalDivider(modifier = Modifier.height(18.dp), color = PanelDivider)

            // Transform Orientation dropdown
            Box {
                BlenderDropdownChip(
                    icon = BlenderIcons.OrientationGlobal,
                    label = settings.transformOrientation.label,
                    testTag = "orientation_dropdown",
                    onClick = { orientMenuOpen = true }
                )
                DropdownMenu(
                    expanded = orientMenuOpen,
                    onDismissRequest = { orientMenuOpen = false },
                    containerColor = PanelSurfaceElevated
                ) {
                    TransformOrientation.entries.forEach { ori ->
                        DropdownMenuItem(
                            text = { Text(ori.label, color = TextPrimary, fontSize = 11.sp) },
                            trailingIcon = if (settings.transformOrientation == ori) {
                                { Icon(BlenderIcons.Check, null, tint = AccentBlueBright, modifier = Modifier.size(14.dp)) }
                            } else null,
                            onClick = { orientMenuOpen = false; onOrientationChange(ori) }
                        )
                    }
                }
            }

            // Transform Pivot dropdown
            Box {
                BlenderBarIconButton(
                    icon = BlenderIcons.Pivot,
                    contentDescription = "Pivô: ${settings.transformPivot.label}",
                    active = settings.transformPivot != TransformPivot.MEDIAN,
                    size = 26.dp,
                    onClick = { pivotMenuOpen = true },
                    testTag = "pivot_dropdown"
                )
                DropdownMenu(
                    expanded = pivotMenuOpen,
                    onDismissRequest = { pivotMenuOpen = false },
                    containerColor = PanelSurfaceElevated
                ) {
                    Text(
                        "Pivô de Transformação",
                        color = TextMuted,
                        fontSize = 10.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                    TransformPivot.entries.forEach { pivot ->
                        DropdownMenuItem(
                            text = { Text(pivot.label, color = TextPrimary, fontSize = 11.sp) },
                            trailingIcon = if (settings.transformPivot == pivot) {
                                { Icon(BlenderIcons.Check, null, tint = AccentBlueBright, modifier = Modifier.size(14.dp)) }
                            } else null,
                            onClick = { pivotMenuOpen = false; onPivotChange(pivot) }
                        )
                    }
                }
            }

            // Snap Magnet + Step dropdown
            Box {
                Row(
                    modifier = Modifier
                        .height(26.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (settings.snapEnabled) AccentBlue else PanelSurfaceElevated)
                        .border(0.5.dp, PanelBorderLight, RoundedCornerShape(4.dp)),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clickable(onClick = onToggleSnap)
                            .testTag("snap_toggle_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(BlenderIcons.Magnet, "Snap", tint = if (settings.snapEnabled) Color.White else TextPrimary, modifier = Modifier.size(14.dp))
                    }
                    Box(
                        modifier = Modifier
                            .width(16.dp)
                            .fillMaxHeight()
                            .clickable { snapMenuOpen = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(BlenderIcons.ChevronDown, "Passo do Snap", tint = if (settings.snapEnabled) Color.White else TextSecondary, modifier = Modifier.size(11.dp))
                    }
                }
                DropdownMenu(
                    expanded = snapMenuOpen,
                    onDismissRequest = { snapMenuOpen = false },
                    containerColor = PanelSurfaceElevated
                ) {
                    Text("Incremento do Snap", color = TextMuted, fontSize = 10.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                    listOf(0.1f, 0.25f, 0.5f, 1.0f).forEach { step ->
                        DropdownMenuItem(
                            text = { Text("${step}m", color = TextPrimary, fontSize = 11.sp) },
                            trailingIcon = if (settings.snapStep == step) {
                                { Icon(BlenderIcons.Check, null, tint = AccentBlueBright, modifier = Modifier.size(14.dp)) }
                            } else null,
                            onClick = { snapMenuOpen = false; onSnapStepChange(step) }
                        )
                    }
                }
            }

            // Proportional editing toggle
            BlenderBarIconButton(
                icon = BlenderIcons.Proportional,
                contentDescription = "Edição proporcional",
                active = settings.proportionalEditing,
                size = 26.dp,
                onClick = onToggleProportional,
                testTag = "proportional_toggle_button"
            )

            VerticalDivider(modifier = Modifier.height(18.dp), color = PanelDivider)

            // Viewport Overlays toggle & dropdown
            Box {
                BlenderDropdownChip(
                    icon = BlenderIcons.Overlays,
                    label = "",
                    active = settings.showOverlays,
                    testTag = "overlays_dropdown",
                    onClick = { overlayMenuOpen = true }
                )
                DropdownMenu(
                    expanded = overlayMenuOpen,
                    onDismissRequest = { overlayMenuOpen = false },
                    containerColor = PanelSurfaceElevated
                ) {
                    Text("Sobreposições da Viewport", color = TextMuted, fontSize = 10.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                    OverlayCheckItem("Exibir Sobreposições", settings.showOverlays) { onUpdateSettings { it.copy(showOverlays = !it.showOverlays) } }
                    OverlayCheckItem("Grade", settings.showGrid) { onUpdateSettings { it.copy(showGrid = !it.showGrid) } }
                    OverlayCheckItem("Eixos XYZ", settings.showAxes) { onUpdateSettings { it.copy(showAxes = !it.showAxes) } }
                    OverlayCheckItem("Cursor 3D", settings.showCursor3D) { onUpdateSettings { it.copy(showCursor3D = !it.showCursor3D) } }
                    OverlayCheckItem("Gizmo", settings.showGizmo) { onUpdateSettings { it.copy(showGizmo = !it.showGizmo) } }
                    OverlayCheckItem("Aramado (Wireframe)", settings.showWireframe) { onUpdateSettings { it.copy(showWireframe = !it.showWireframe) } }
                    OverlayCheckItem("Sombras de Contato", settings.showShadows) { onUpdateSettings { it.copy(showShadows = !it.showShadows) } }
                }
            }

            // Viewport Gizmos dropdown (Navigate, Active Tools, Move / Rotate / Scale checkboxes)
            ViewportGizmosDropdownButton(
                settings = settings,
                onUpdateSettings = onUpdateSettings
            )

            // X-Ray Edit Mode toggle
            BlenderBarIconButton(
                icon = BlenderIcons.Overlays,
                contentDescription = "Raio-X (X-Ray)",
                active = settings.xRayMode,
                size = 26.dp,
                onClick = { onUpdateSettings { it.copy(xRayMode = !it.xRayMode) } },
                testTag = "xray_toggle_button"
            )

            // Viewport Shading 4-button segmented group (Wire, Solid, Material, MatCap)
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(PanelSurface)
                    .border(0.5.dp, PanelBorderLight, RoundedCornerShape(4.dp))
                    .padding(1.dp),
                horizontalArrangement = Arrangement.spacedBy(1.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ShadingIconBtn(BlenderIcons.ShadingWire, "Aramado", settings.shadingMode == ShadingMode.WIREFRAME, "shade_wire") {
                    onShadingChange(ShadingMode.WIREFRAME)
                }
                ShadingIconBtn(BlenderIcons.ShadingSolid, "Sólido", settings.shadingMode == ShadingMode.SOLID, "shade_solid") {
                    onShadingChange(ShadingMode.SOLID)
                }
                ShadingIconBtn(BlenderIcons.ShadingMaterial, "Material", settings.shadingMode == ShadingMode.MATERIAL, "shade_mat") {
                    onShadingChange(ShadingMode.MATERIAL)
                }
                ShadingIconBtn(BlenderIcons.ShadingRendered, "MatCap", settings.shadingMode == ShadingMode.MATCAP || settings.shadingMode == ShadingMode.CLAY, "shade_render") {
                    onShadingChange(ShadingMode.MATCAP)
                }
            }
        }

        VerticalDivider(modifier = Modifier.height(18.dp), color = PanelDivider)

        if (onToggleMaximize != null) {
            BlenderBarIconButton(
                icon = if (isMaximized) BlenderIcons.Minimize else BlenderIcons.Maximize,
                contentDescription = if (isMaximized) "Restaurar painéis" else "Maximizar viewport",
                active = isMaximized,
                size = 26.dp,
                onClick = onToggleMaximize,
                testTag = "maximize_viewport_button"
            )
        }

        // Toggle Right Outliner/Properties panel
        BlenderBarIconButton(
            icon = BlenderIcons.PanelToggle,
            contentDescription = "Alternar painel direito",
            active = showRightPanel,
            size = 26.dp,
            onClick = onToggleRightPanel,
            testTag = "toggle_right_panel_button"
        )
    }
}

/**
 * Blender T-Panel Left Tool Rail.
 * NO catalog of ready-made primitive models! Only real tools + Add button opening AddObjectDialog.
 */
@Composable
fun BlenderLeftToolRail(
    activeTool: TransformTool,
    onSelectTool: (TransformTool) -> Unit,
    onOpenAddMenu: () -> Unit,
    showModelingTools: Boolean = false,
    onApplyModelingTool: ((ModelingTool) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .width(42.dp)
            .fillMaxHeight()
            .background(PanelSurface)
            .border(width = 0.5.dp, color = PanelBorder)
            .verticalScroll(rememberScrollState())
            .padding(vertical = 4.dp, horizontal = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        RailToolBtn(BlenderIcons.SelectBox, "Selecionar", activeTool == TransformTool.SELECT, "tool_select") {
            onSelectTool(TransformTool.SELECT)
        }
        RailToolBtn(BlenderIcons.Cursor3D, "Cursor 3D", activeTool == TransformTool.CURSOR, "tool_cursor") {
            onSelectTool(TransformTool.CURSOR)
        }

        HorizontalDivider(color = PanelDivider, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))

        RailToolBtn(BlenderIcons.Move, "Mover", activeTool == TransformTool.MOVE, "tool_move") {
            onSelectTool(TransformTool.MOVE)
        }
        RailToolBtn(BlenderIcons.Rotate, "Girar", activeTool == TransformTool.ROTATE, "tool_rotate") {
            onSelectTool(TransformTool.ROTATE)
        }
        RailToolBtn(BlenderIcons.Scale, "Escalar", activeTool == TransformTool.SCALE, "tool_scale") {
            onSelectTool(TransformTool.SCALE)
        }
        RailToolBtn(BlenderIcons.Transform, "Transformar", activeTool == TransformTool.TRANSFORM, "tool_transform") {
            onSelectTool(TransformTool.TRANSFORM)
        }

        HorizontalDivider(color = PanelDivider, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))

        RailToolBtn(BlenderIcons.Annotate, "Anotar", activeTool == TransformTool.ANNOTATE, "tool_annotate") {
            onSelectTool(TransformTool.ANNOTATE)
        }
        RailToolBtn(BlenderIcons.Measure, "Medir", activeTool == TransformTool.MEASURE, "tool_measure") {
            onSelectTool(TransformTool.MEASURE)
        }

        if (showModelingTools && onApplyModelingTool != null) {
            HorizontalDivider(color = PanelDivider, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))

            RailToolBtn(BlenderIcons.Extrude, "Extrusão", false, "rail_model_extrude") {
                onApplyModelingTool(ModelingTool.EXTRUDE)
            }
            RailToolBtn(BlenderIcons.Inset, "Inset", false, "rail_model_inset") {
                onApplyModelingTool(ModelingTool.INSET)
            }
            RailToolBtn(BlenderIcons.Bevel, "Bevel", false, "rail_model_bevel") {
                onApplyModelingTool(ModelingTool.BEVEL)
            }
            RailToolBtn(BlenderIcons.LoopCut, "Loop Cut", false, "rail_model_loop_cut") {
                onApplyModelingTool(ModelingTool.LOOP_CUT)
            }
            RailToolBtn(BlenderIcons.Subdivide, "Subdividir", false, "rail_model_subdivide") {
                onApplyModelingTool(ModelingTool.SUBDIVIDE)
            }
            RailToolBtn(BlenderIcons.Mirror, "Espelho", false, "rail_model_mirror") {
                onApplyModelingTool(ModelingTool.MIRROR)
            }
            RailToolBtn(BlenderIcons.Smooth, "Suavizar", false, "rail_model_smooth") {
                onApplyModelingTool(ModelingTool.SMOOTH)
            }
        }

        HorizontalDivider(color = PanelDivider, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))

        // Add Object button opens the creation menu dialog instead of cluttering the sidebar with primitive lists
        RailToolBtn(BlenderIcons.AddCube, "Adicionar objeto", false, "rail_add_object") {
            onOpenAddMenu()
        }
    }
}

@Composable
fun RailToolBtn(
    icon: ImageVector,
    contentDescription: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val bg by animateColorAsState(if (selected) AccentBlue else Color.Transparent, spring(stiffness = 700f), label = "rail_btn")
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .border(
                width = if (selected) 1.dp else 0.dp,
                color = if (selected) AccentBlueBright.copy(alpha = 0.6f) else Color.Transparent,
                shape = RoundedCornerShape(4.dp)
            )
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (selected) Color.White else TextPrimary.copy(alpha = 0.9f),
            modifier = Modifier.size(19.dp)
        )
    }
}

/**
 * Blender floating circular viewport navigation controls (Zoom, Pan, Camera, Grid/Ortho).
 */
@Composable
fun ViewportNavButtons(
    panMode: Boolean,
    isOrthographic: Boolean,
    onZoomIn: () -> Unit,
    onTogglePan: () -> Unit,
    onFrameSelected: () -> Unit,
    onToggleOrtho: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(5.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ViewportCircleBtn(BlenderIcons.Zoom, "Aproximar Zoom", false, "vp_zoom_btn", onClick = onZoomIn)
        ViewportCircleBtn(BlenderIcons.PanHand, "Modo Pan", panMode, "vp_pan_btn", onClick = onTogglePan)
        ViewportCircleBtn(BlenderIcons.Camera, "Enquadrar objeto", false, "vp_frame_btn", onClick = onFrameSelected)
        ViewportCircleBtn(BlenderIcons.Grid, "Perspectiva / Ortográfica", isOrthographic, "vp_ortho_btn", onClick = onToggleOrtho)
    }
}

@Composable
private fun ViewportCircleBtn(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = if (active) AccentBlue.copy(alpha = 0.9f) else PanelSurface.copy(alpha = 0.72f),
        border = BorderStroke(0.5.dp, if (active) AccentBlueBright else PanelBorderLight.copy(alpha = 0.5f)),
        modifier = Modifier
            .size(30.dp)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription, tint = if (active) Color.White else TextPrimary, modifier = Modifier.size(15.dp))
        }
    }
}

/**
 * Blender-style 3D XYZ Orientation Gizmo (X red, Y green, Z blue) rotating live with the camera.
 */
@Composable
fun AxisOrientationGizmo(
    camera: OrbitCameraState,
    onPresetSelected: (CameraViewPreset) -> Unit,
    modifier: Modifier = Modifier
) {
    val viewMat = camera.viewMatrix()
    Box(
        modifier = modifier
            .size(64.dp)
            .pointerInput(Unit) {
                detectTapGestures { pos ->
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val radius = size.width * 0.34f
                    val axes = listOf(
                        CameraViewPreset.RIGHT to Vec3(1f, 0f, 0f),
                        CameraViewPreset.TOP to Vec3(0f, 1f, 0f),
                        CameraViewPreset.FRONT to Vec3(0f, 0f, 1f)
                    )
                    val nearest = axes.minByOrNull { (_, dir) ->
                        val p = viewMat.transformVector(dir)
                        val px = cx + p.x * radius
                        val py = cy - p.y * radius
                        (pos.x - px) * (pos.x - px) + (pos.y - py) * (pos.y - py)
                    }
                    nearest?.let { onPresetSelected(it.first) }
                }
            }
            .testTag("axis_orientation_gizmo")
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = size.minDimension * 0.35f
            data class AxisNode(val label: String, val color: Color, val depth: Float, val pt: Offset)

            val nodes = listOf(
                Triple("X", Vec3(1f, 0f, 0f), AxisRed),
                Triple("Z", Vec3(0f, 1f, 0f), AxisBlue),
                Triple("Y", Vec3(0f, 0f, 1f), AxisGreen)
            ).map { (lbl, dir, col) ->
                val v = viewMat.transformVector(dir)
                AxisNode(lbl, col, v.z, Offset(center.x + v.x * radius, center.y - v.y * radius))
            }.sortedBy { it.depth }

            for (n in nodes) {
                drawLine(color = n.color.copy(alpha = 0.9f), start = center, end = n.pt, strokeWidth = 3.5f, cap = StrokeCap.Round)
            }
            val paint = android.graphics.Paint().apply {
                color = android.graphics.Color.WHITE
                textSize = 15f
                textAlign = android.graphics.Paint.Align.CENTER
                isFakeBoldText = true
                isAntiAlias = true
            }
            for (n in nodes) {
                drawCircle(color = n.color, radius = 10.5f, center = n.pt)
                drawContext.canvas.nativeCanvas.drawText(n.label, n.pt.x, n.pt.y + 5f, paint)
            }
        }
    }
}

@Composable
fun BlenderBarIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    testTag: String,
    enabled: Boolean = true,
    active: Boolean = false,
    size: androidx.compose.ui.unit.Dp = 28.dp
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(4.dp))
            .background(if (active) AccentBlue else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = when {
                !enabled -> TextMuted
                active -> Color.White
                else -> TextPrimary
            },
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun BlenderDropdownChip(
    icon: ImageVector,
    label: String,
    testTag: String,
    active: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .height(26.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (active) AccentBlue else PanelSurfaceElevated)
            .border(0.5.dp, PanelBorderLight, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(icon, null, tint = if (active) Color.White else TextPrimary, modifier = Modifier.size(13.dp))
        if (label.isNotEmpty()) {
            Text(
                text = label,
                color = if (active) Color.White else TextPrimary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 96.dp)
            )
        }
        Icon(BlenderIcons.ChevronDown, null, tint = if (active) Color.White else TextSecondary, modifier = Modifier.size(11.dp))
    }
}

@Composable
private fun BlenderTextActionChip(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .height(26.dp)
            .clip(RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
private fun ShadingIconBtn(
    icon: ImageVector,
    desc: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(24.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(if (selected) AccentBlue else Color.Transparent)
            .clickable(onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, desc, tint = if (selected) Color.White else TextSecondary, modifier = Modifier.size(14.dp))
    }
}

@Composable
private fun OverlayCheckItem(label: String, checked: Boolean, onToggle: () -> Unit) {
    val isDesktop = useDesktopToggles()
    DropdownMenuItem(
        text = { Text(label, color = TextPrimary, fontSize = 11.sp) },
        leadingIcon = if (isDesktop) {
            { DesktopCheckboxBox(checked = checked, checkedColor = AccentBlue, boxSize = 15.dp) }
        } else null,
        trailingIcon = if (!isDesktop && checked) {
            { Icon(BlenderIcons.Check, null, tint = AccentBlueBright, modifier = Modifier.size(14.dp)) }
        } else null,
        onClick = onToggle
    )
}
