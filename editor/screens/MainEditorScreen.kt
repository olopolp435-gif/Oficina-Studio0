package com.example.editor.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.EditorScreen
import com.example.core.TransformTool
import com.example.editor.EditorUiState
import com.example.editor.EditorViewModel
import com.example.editor.components.AdjustLastOperationPanel
import com.example.editor.components.AxisOrientationGizmo
import com.example.editor.components.BlenderIcons
import com.example.editor.components.BlenderLeftToolRail
import com.example.editor.components.BlenderMenuBar
import com.example.editor.components.BlenderWorkspaceBar
import com.example.editor.components.DesktopTimelineDock
import com.example.editor.components.OutlinerPanel
import com.example.editor.components.PropertiesPanel
import com.example.editor.components.ViewportContextHeader
import com.example.editor.components.ViewportNavButtons
import com.example.editor.components.useDesktopWorkspace
import com.example.modeling.ModelingTool
import com.example.render.InteractiveViewportGLView
import com.example.render.Viewport3DSurface
import com.example.render.ViewportRenderSnapshot
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentBlueBright
import com.example.ui.theme.BgDeep
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.PanelBorder
import com.example.ui.theme.PanelBorderLight
import com.example.ui.theme.PanelSurface
import com.example.ui.theme.SelectionOrange
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ToolbarBg
import java.util.Locale
import kotlin.math.hypot

/**
 * Blender-inspired Layout & Modeling Workspace Screen.
 * - ZERO permanent timeline at the bottom
 * - ZERO FPS counter or Play button in the header
 * - Full-bleed real OpenGL ES 2.0 3D viewport with orange selection outline & 3D cursor
 * - Adapts seamlessly between phone (collapsible overlay drawer) and tablet (docked split right panel)
 */
@Composable
fun MainEditorScreen(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    onGLViewReady: (InteractiveViewportGLView) -> Unit,
    onOpenMenu: () -> Unit,
    onOpenAddDialog: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenHome: () -> Unit = {},
    onNewProject: () -> Unit = {},
    onOpenProjects: () -> Unit = {},
    onSaveProject: () -> Unit = viewModel::saveCurrentProject,
    onRequestImport: () -> Unit = {},
    onOpenImportExport: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onOpenMcp: () -> Unit = {},
    onOpenShortcuts: () -> Unit = {},
    onOpenAbout: () -> Unit = {}
) {
    val isModeling = uiState.activeScreen == EditorScreen.MODELING
    val isDesktopWorkspace = useDesktopWorkspace()
    val snapshot = remember(
        uiState.scene, uiState.camera, uiState.settings,
        uiState.activeTool, uiState.editMode, uiState.cursor3D
    ) {
        ViewportRenderSnapshot(
            scene = uiState.scene,
            camera = uiState.camera,
            settings = uiState.settings,
            tool = uiState.activeTool,
            editMode = uiState.editMode,
            isSculptMode = false,
            cursor3D = uiState.cursor3D
        )
    }

    // Real Annotation & Measure interactive overlays (preserved across frame recompositions)
    val annotationStrokes = remember { mutableStateListOf<List<Offset>>() }
    var activeStroke by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var measureStart by remember { mutableStateOf<Offset?>(null) }
    var measureEnd by remember { mutableStateOf<Offset?>(null) }

    val showRightPanel = uiState.showHierarchyPanel || uiState.showPropertiesPanel
    val density = LocalDensity.current
    var rightPanelWidthDp by remember { mutableFloatStateOf(248f) }
    var outlinerWeight by remember { mutableFloatStateOf(0.36f) }
    var mobileDrawerOpen by remember { mutableStateOf(false) }
    var isMaximized by remember { mutableStateOf(false) }
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    var showDesktopTimeline by remember { mutableStateOf(configuration.screenHeightDp >= 540) }
    var timelineHeightDp by remember { mutableFloatStateOf(82f) }

    val effectiveLeftRail = if (isMaximized) false else uiState.showLeftToolRail
    val effectiveRightPanel = if (isMaximized) false else if (isDesktopWorkspace) showRightPanel else mobileDrawerOpen
    val effectiveDesktopTimeline = isDesktopWorkspace && !isMaximized && showDesktopTimeline

    val toggleRightPanelAction: () -> Unit = {
        isMaximized = false
        if (isDesktopWorkspace) {
            val next = !showRightPanel
            viewModel.toggleHierarchyPanel(next)
            viewModel.togglePropertiesPanel(next)
        } else {
            mobileDrawerOpen = !mobileDrawerOpen
            if (mobileDrawerOpen) {
                viewModel.toggleHierarchyPanel(true)
                viewModel.togglePropertiesPanel(true)
            }
        }
    }

    val toggleMaximizeAction: () -> Unit = {
        isMaximized = !isMaximized
        if (isMaximized) mobileDrawerOpen = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDeep)
    ) {
        // 0. Real Desktop Menu Bar (Arquivo, Editar, Renderizar, Janela, Ajuda)
        if (isDesktopWorkspace) {
            BlenderMenuBar(
                projectName = uiState.scene.projectName,
                canUndo = uiState.canUndo,
                canRedo = uiState.canRedo,
                hasActiveObject = uiState.scene.activeObject != null,
                showLeftRail = uiState.showLeftToolRail,
                showOutliner = uiState.showHierarchyPanel,
                showProperties = uiState.showPropertiesPanel,
                showTimeline = showDesktopTimeline,
                isMaximized = isMaximized,
                onNewProject = onNewProject,
                onOpenProjects = onOpenProjects,
                onSaveProject = onSaveProject,
                onRequestImport = onRequestImport,
                onOpenImportExport = onOpenImportExport,
                onOpenHome = onOpenHome,
                onOpenSettings = onOpenSettings,
                onUndo = viewModel::undo,
                onRedo = viewModel::redo,
                onOpenHistory = onOpenHistory,
                onSelectAll = viewModel::selectAllObjects,
                onSelectNone = viewModel::clearSelection,
                onInvertSelection = viewModel::invertSelection,
                onDuplicateActive = { uiState.scene.activeObject?.let { viewModel.duplicateObject(it.id) } },
                onDeleteActive = { uiState.scene.activeObject?.let { viewModel.deleteObject(it.id) } },
                onSelectWorkspace = viewModel::navigateTo,
                onToggleLeftRail = {
                    isMaximized = false
                    viewModel.toggleLeftToolRail()
                },
                onToggleOutliner = {
                    isMaximized = false
                    viewModel.toggleHierarchyPanel()
                },
                onToggleProperties = {
                    isMaximized = false
                    viewModel.togglePropertiesPanel()
                },
                onToggleTimeline = {
                    isMaximized = false
                    showDesktopTimeline = !showDesktopTimeline
                },
                onToggleMaximize = toggleMaximizeAction,
                onOpenShortcuts = onOpenShortcuts,
                onOpenMcp = onOpenMcp,
                onOpenAbout = onOpenAbout
            )
        }

        // 1. Top Workspace Tab Bar (NO Play button, NO FPS counter)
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
            onHomeClick = onOpenHome,
            compact = isDesktopWorkspace
        )

        // 2. Contextual Header Toolbar
        ViewportContextHeader(
            isModelingTab = isModeling,
            editMode = uiState.editMode,
            settings = uiState.settings,
            showLeftRail = effectiveLeftRail,
            showRightPanel = effectiveRightPanel,
            onToggleLeftRail = {
                isMaximized = false
                viewModel.toggleLeftToolRail()
            },
            onToggleRightPanel = toggleRightPanelAction,
            onEditModeChange = viewModel::setEditMode,
            onOrientationChange = viewModel::setTransformOrientation,
            onPivotChange = viewModel::setTransformPivot,
            onToggleSnap = { viewModel.updateSettings { it.copy(snapEnabled = !it.snapEnabled) } },
            onSnapStepChange = { step -> viewModel.updateSettings { it.copy(snapStep = step, snapEnabled = true) } },
            onToggleProportional = { viewModel.updateSettings { it.copy(proportionalEditing = !it.proportionalEditing) } },
            onUpdateSettings = viewModel::updateSettings,
            onShadingChange = viewModel::setShadingMode,
            onApplyModelingTool = viewModel::applyModelingTool,
            onSelectAll = viewModel::selectAllObjects,
            onSelectNone = viewModel::clearSelection,
            onInvertSelection = viewModel::invertSelection,
            onSelectByType = viewModel::selectObjectsByType,
            isMaximized = isMaximized,
            onToggleMaximize = toggleMaximizeAction,
            compact = isDesktopWorkspace
        )

        // Modeling quick operations ribbon (mobile Modelagem only; on Desktop these live in the left tool rail)
        if (isModeling && !isDesktopWorkspace) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .background(ToolbarBg.copy(alpha = 0.92f))
                    .border(0.5.dp, PanelBorder)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(
                    ModelingTool.EXTRUDE to BlenderIcons.Extrude,
                    ModelingTool.INSET to BlenderIcons.Inset,
                    ModelingTool.BEVEL to BlenderIcons.Bevel,
                    ModelingTool.LOOP_CUT to BlenderIcons.LoopCut,
                    ModelingTool.SUBDIVIDE to BlenderIcons.Subdivide,
                    ModelingTool.MIRROR to BlenderIcons.Mirror,
                    ModelingTool.SMOOTH to BlenderIcons.Smooth,
                    ModelingTool.RECALC_NORMALS to BlenderIcons.MeshTriangle
                ).forEach { (tool, icon) ->
                    Row(
                        modifier = Modifier
                            .height(22.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(PanelSurface)
                            .border(0.5.dp, PanelBorderLight, RoundedCornerShape(3.dp))
                            .clickable { viewModel.applyModelingTool(tool) }
                            .padding(horizontal = 7.dp)
                            .testTag("modeling_quick_${tool.name.lowercase()}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(icon, null, tint = TextPrimary, modifier = Modifier.size(12.dp))
                        Text(tool.label, color = TextPrimary, fontSize = 9.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                    }
                }
            }
        }

        // 3. Adaptive Main Area (Left Tool Rail + 3D Viewport + Right Outliner/Properties)
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val isWide = isDesktopWorkspace
            val maxRightDp = (maxWidth.value * 0.42f).coerceIn(220f, 400f)
            val rightPanelWidth = if (isWide) {
                rightPanelWidthDp.coerceIn(190f, maxRightDp).dp
            } else {
                (maxWidth * 0.56f).coerceIn(210.dp, 290.dp)
            }

            Row(modifier = Modifier.fillMaxSize()) {
                // Left Vertical Tool Rail (transform + modeling tools on Desktop)
                AnimatedVisibility(visible = effectiveLeftRail) {
                    BlenderLeftToolRail(
                        activeTool = uiState.activeTool,
                        onSelectTool = viewModel::setActiveTool,
                        onOpenAddMenu = onOpenAddDialog,
                        showModelingTools = isDesktopWorkspace || isModeling || uiState.editMode != com.example.core.EditMode.OBJECT,
                        onApplyModelingTool = viewModel::applyModelingTool
                    )
                }

                // Center OpenGL ES 2.0 Viewport
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .border(0.5.dp, PanelBorder)
                ) {
                    Viewport3DSurface(
                        snapshot = snapshot,
                        panMode = uiState.panMode,
                        modifier = Modifier.fillMaxSize(),
                        onViewReady = onGLViewReady,
                        onOrbit = viewModel::orbitCamera,
                        onPan = viewModel::panCamera,
                        onZoom = viewModel::zoomCamera,
                        onTap = viewModel::onViewportTap,
                        onGizmoDragStart = viewModel::onGizmoDragStart,
                        onGizmoDrag = viewModel::onGizmoDrag,
                        onGizmoDragEnd = viewModel::onGizmoDragEnd,
                        onGizmoHandleDragStart = viewModel::onGizmoHandleDragStart,
                        onGizmoHandleDrag = viewModel::onGizmoHandleDrag
                    )

                    // Real Annotate tool gesture overlay
                    if (uiState.activeTool == TransformTool.ANNOTATE) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(Unit) {
                                    detectDragGestures(
                                        onDragStart = { start -> activeStroke = listOf(start) },
                                        onDrag = { change, _ ->
                                            change.consume()
                                            activeStroke = activeStroke + change.position
                                        },
                                        onDragEnd = {
                                            if (activeStroke.size > 1) annotationStrokes.add(activeStroke)
                                            activeStroke = emptyList()
                                        }
                                    )
                                }
                        )
                    }

                    // Real Measure tool gesture overlay
                    if (uiState.activeTool == TransformTool.MEASURE) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(Unit) {
                                    detectDragGestures(
                                        onDragStart = { start ->
                                            measureStart = start
                                            measureEnd = start
                                        },
                                        onDrag = { change, _ ->
                                            change.consume()
                                            measureEnd = change.position
                                        }
                                    )
                                }
                        )
                    }

                    // Drawn annotations & measurements
                    if (annotationStrokes.isNotEmpty() || activeStroke.isNotEmpty() || (measureStart != null && measureEnd != null)) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val drawStroke: (List<Offset>) -> Unit = { pts ->
                                if (pts.size >= 2) {
                                    val path = Path().apply {
                                        moveTo(pts.first().x, pts.first().y)
                                        for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
                                    }
                                    drawPath(path, color = AccentBlueBright, style = Stroke(width = 3.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                                }
                            }
                            annotationStrokes.forEach(drawStroke)
                            drawStroke(activeStroke)

                            val m0 = measureStart
                            val m1 = measureEnd
                            if (m0 != null && m1 != null) {
                                drawLine(SelectionOrange, m0, m1, strokeWidth = 3f)
                                drawCircle(SelectionOrange, radius = 5f, center = m0)
                                drawCircle(SelectionOrange, radius = 5f, center = m1)
                            }
                        }
                    }

                    // Top-left Blender-style viewport info label
                    val activeColName = uiState.scene.collections.firstOrNull()?.name ?: "Coleção da Cena"
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "${uiState.camera.activePreset.label} • $activeColName",
                            color = TextPrimary.copy(alpha = 0.85f),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium
                        )
                        if (uiState.activeTool == TransformTool.ANNOTATE && annotationStrokes.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(PanelSurface.copy(alpha = 0.85f))
                                    .border(0.5.dp, PanelBorderLight, RoundedCornerShape(3.dp))
                                    .clickable { annotationStrokes.clear(); activeStroke = emptyList() }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text("Limpar notas", color = TextSecondary, fontSize = 9.sp)
                            }
                        }
                        val m0 = measureStart
                        val m1 = measureEnd
                        if (uiState.activeTool == TransformTool.MEASURE && m0 != null && m1 != null) {
                            val pxDist = hypot(m1.x - m0.x, m1.y - m0.y)
                            val worldApprox = (pxDist / 380f) * uiState.camera.distance
                            Surface(
                                shape = RoundedCornerShape(3.dp),
                                color = PanelSurface.copy(alpha = 0.88f)
                            ) {
                                Text(
                                    text = "${String.format(Locale.US, "%.2f", worldApprox)} m",
                                    color = SelectionOrange,
                                    fontSize = 9.sp,
                                    fontFamily = JetBrainsMonoFamily,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    // Floating Blender Operator Redo Panel (bottom-left of viewport)
                    AdjustLastOperationPanel(
                        op = uiState.lastModelingOp,
                        onAdjust = viewModel::adjustLastModelingOp,
                        onDismiss = viewModel::dismissLastModelingOp,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 8.dp, bottom = 8.dp)
                    )

                    // Top-right XYZ orientation gizmo
                    if (uiState.settings.gizmoOptions.showNavigate) {
                        AxisOrientationGizmo(
                            camera = uiState.camera,
                            onPresetSelected = viewModel::setCameraPreset,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(end = 6.dp, top = 4.dp)
                        )
                    }

                    // Right-edge floating viewport navigation buttons (Zoom, Pan, Camera, Grid/Ortho)
                    if (uiState.settings.gizmoOptions.showNavigate) {
                        ViewportNavButtons(
                            panMode = uiState.panMode,
                            isOrthographic = uiState.camera.isOrthographic,
                            onZoomIn = { viewModel.zoomCamera(1.22f) },
                            onTogglePan = { viewModel.togglePanMode() },
                            onFrameSelected = viewModel::frameSelectedObject,
                            onToggleOrtho = viewModel::toggleOrthoPerspective,
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 8.dp)
                        )
                    }

                    // Dedicated Mobile slide-over drawer (keeps 3D viewport full width when closed)
                    if (!isWide) {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = effectiveRightPanel,
                            enter = slideInHorizontally { it } + fadeIn(),
                            exit = slideOutHorizontally { it } + fadeOut(),
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .width(rightPanelWidth)
                                .fillMaxHeight()
                        ) {
                            RightInspectorColumn(
                                uiState = uiState,
                                viewModel = viewModel,
                                outlinerWeight = outlinerWeight,
                                onOutlinerWeightChange = { deltaDp ->
                                    outlinerWeight = (outlinerWeight + deltaDp / 340f).coerceIn(0.24f, 0.72f)
                                }
                            )
                        }
                    }
                }

                // Docked Blender Right Panel on Desktop with adjustable vertical splitter
                if (isWide && effectiveRightPanel) {
                    Box(
                        modifier = Modifier
                            .width(6.dp)
                            .fillMaxHeight()
                            .background(BgDeep)
                            .pointerInput(Unit) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    rightPanelWidthDp = (rightPanelWidthDp - dragAmount.x / density.density)
                                        .coerceIn(175f, maxRightDp)
                                }
                            }
                            .testTag("right_panel_resizer"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .width(2.dp)
                                .height(36.dp)
                                .clip(RoundedCornerShape(1.dp))
                                .background(PanelBorderLight)
                        )
                    }
                    RightInspectorColumn(
                        uiState = uiState,
                        viewModel = viewModel,
                        outlinerWeight = outlinerWeight,
                        onOutlinerWeightChange = { deltaDp ->
                            outlinerWeight = (outlinerWeight + deltaDp / 380f).coerceIn(0.20f, 0.72f)
                        },
                        modifier = Modifier
                            .width(rightPanelWidth)
                            .fillMaxHeight()
                    )
                }
            }
        }

        // 4. Desktop Collapsible & Resizable Bottom Timeline Dock
        if (effectiveDesktopTimeline) {
            DesktopTimelineDock(
                uiState = uiState,
                viewModel = viewModel,
                heightDp = timelineHeightDp,
                onHeightChange = { timelineHeightDp = it },
                onCollapse = { showDesktopTimeline = false }
            )
        } else if (isDesktopWorkspace && !isMaximized) {
            // Subtle collapsed strip to restore the timeline dock in one click
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(20.dp)
                    .background(ToolbarBg)
                    .border(0.5.dp, PanelBorder)
                    .clickable { showDesktopTimeline = true }
                    .padding(horizontal = 8.dp)
                    .testTag("desktop_expand_timeline"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(BlenderIcons.ChevronUp, "Mostrar timeline", tint = TextSecondary, modifier = Modifier.size(12.dp))
                Text(
                    "Linha do Tempo • Quadro ${uiState.scene.animation.currentFrame}/${uiState.scene.animation.endFrame}",
                    color = TextSecondary,
                    fontSize = 9.sp,
                    fontFamily = JetBrainsMonoFamily
                )
            }
        }
    }
}

@Composable
private fun RightInspectorColumn(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    outlinerWeight: Float = 0.36f,
    onOutlinerWeightChange: (Float) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    Column(
        modifier = modifier
            .background(BgDeep)
            .border(0.5.dp, PanelBorder)
    ) {
        if (uiState.showHierarchyPanel) {
            OutlinerPanel(
                scene = uiState.scene,
                onSelect = viewModel::selectObject,
                onToggleVisibility = viewModel::toggleVisibility,
                onToggleLock = viewModel::toggleLock,
                onRename = viewModel::renameObject,
                onDuplicate = viewModel::duplicateObject,
                onDelete = viewModel::deleteObject,
                onAddCollection = viewModel::addCollection,
                onMoveToCollection = viewModel::moveObjectToCollection,
                onToggleCollectionVisibility = viewModel::toggleCollectionVisibility,
                onToggleCollectionExpanded = viewModel::toggleCollectionExpanded,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(if (uiState.showPropertiesPanel) outlinerWeight else 1f)
            )
        }
        if (uiState.showHierarchyPanel && uiState.showPropertiesPanel) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .background(BgDeep)
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            onOutlinerWeightChange(dragAmount.y / density.density)
                        }
                    }
                    .testTag("outliner_properties_resizer"),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(34.dp)
                        .height(2.dp)
                        .clip(RoundedCornerShape(1.dp))
                        .background(PanelBorderLight)
                )
            }
        }
        if (uiState.showPropertiesPanel) {
            PropertiesPanel(
                activeObject = uiState.scene.activeObject,
                activeCategory = uiState.activePropertiesCategory,
                materials = uiState.scene.materials,
                onSelectCategory = viewModel::setPropertiesCategory,
                onTransformChange = viewModel::updateActiveTransform,
                onApplyTransform = viewModel::applyTransformToMesh,
                onAlignToGround = viewModel::alignToGround,
                onCenterPivot = viewModel::centerPivot,
                onResetCursor = viewModel::resetCursor3D,
                onDuplicate = viewModel::duplicateObject,
                onDelete = viewModel::deleteObject,
                onAssignMaterial = viewModel::assignMaterialToActive,
                onUpdateMaterial = viewModel::updateMaterial,
                onUpdateLight = viewModel::updateActiveLight,
                onUpdateCamera = viewModel::updateActiveCamera,
                onAddModifier = viewModel::addModifier,
                onUpdateModifier = viewModel::updateModifier,
                onRemoveModifier = viewModel::removeModifier,
                onMoveModifier = viewModel::moveModifier,
                onApplyModifiers = viewModel::applyModifiers,
                onOpenRenderWorkspace = { viewModel.navigateTo(EditorScreen.RENDER) },
                onOpenMaterialsWorkspace = { viewModel.navigateTo(EditorScreen.MATERIALS) },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(if (uiState.showHierarchyPanel) (1f - outlinerWeight) else 1f)
            )
        }
    }
}
