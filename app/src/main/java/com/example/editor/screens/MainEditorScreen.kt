package com.example.editor.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.CameraViewPreset
import com.example.core.EditMode
import com.example.core.ShadingMode
import com.example.editor.EditorUiState
import com.example.editor.EditorViewModel
import com.example.editor.components.AxisOrientationGizmo
import com.example.editor.components.HierarchyPanel
import com.example.editor.components.LeftToolRail
import com.example.editor.components.PropertiesPanel
import com.example.editor.components.TopEditorToolbar
import com.example.render.InteractiveViewportGLView
import com.example.render.Viewport3DSurface
import com.example.render.ViewportRenderSnapshot
import com.example.ui.theme.BgDeep
import com.example.ui.theme.PanelBorder
import com.example.ui.theme.PanelSurface
import com.example.ui.theme.PanelSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Compact, viewport-first Main 3D Modeling Editor screen:
 * - Slim 40dp top toolbar (with 1-tap Undo, Redo, Save, Move, Rotate, Scale, Mesh Ops, Sculpt, Materials, Render, Anim)
 * - Slim 54dp left rail (1-tap Cube, Sphere, Cylinder, Plane + full Add menu)
 * - Maximum-area live OpenGL ES 2.0 3D viewport
 * - Sliding 180dp collapsible Hierarchy & Properties panels on right (NO timeline on main screen)
 */
@Composable
fun MainEditorScreen(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    onGLViewReady: (InteractiveViewportGLView) -> Unit,
    onOpenMenu: () -> Unit,
    onOpenAddDialog: () -> Unit,
    onOpenProjects: () -> Unit,
    onOpenImportExport: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit
) {
    var cameraDropdownOpen by remember { mutableStateOf(false) }
    var modeDropdownOpen by remember { mutableStateOf(false) }
    var shadingDropdownOpen by remember { mutableStateOf(false) }

    val snapshot = remember(uiState.scene, uiState.camera, uiState.settings, uiState.activeTool, uiState.editMode) {
        ViewportRenderSnapshot(
            scene = uiState.scene,
            camera = uiState.camera,
            settings = uiState.settings,
            tool = uiState.activeTool,
            editMode = uiState.editMode,
            isSculptMode = false
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDeep)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopEditorToolbar(
                activeTool = uiState.activeTool,
                activeScreen = uiState.activeScreen,
                canUndo = uiState.canUndo,
                canRedo = uiState.canRedo,
                fps = uiState.scene.animation.fps,
                onMenuClick = onOpenMenu,
                onUndo = viewModel::undo,
                onRedo = viewModel::redo,
                onQuickSave = viewModel::saveCurrentProject,
                onSelectTool = viewModel::setActiveTool,
                onApplyModelingTool = viewModel::applyModelingTool,
                onNavigate = viewModel::navigateTo,
                onFpsChange = viewModel::setAnimationFps,
                onSettingsClick = onOpenSettings,
                onOpenProjects = onOpenProjects,
                onOpenImportExport = onOpenImportExport,
                onOpenHistory = onOpenHistory,
                onToggleHierarchy = { viewModel.toggleHierarchyPanel() },
                onToggleProperties = { viewModel.togglePropertiesPanel() }
            )

            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(start = 6.dp, end = 6.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LeftToolRail(
                    onQuickAddPrimitive = { type -> viewModel.addPrimitive(type) },
                    onAddClick = onOpenAddDialog
                )

                // Center OpenGL ES 2.0 3D Viewport occupies almost the entire screen
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, PanelBorder, RoundedCornerShape(12.dp))
                ) {
                    Viewport3DSurface(
                        snapshot = snapshot,
                        modifier = Modifier.fillMaxSize(),
                        onViewReady = onGLViewReady,
                        onOrbit = viewModel::orbitCamera,
                        onPan = viewModel::panCamera,
                        onZoom = viewModel::zoomCamera,
                        onTap = viewModel::onViewportTap,
                        onGizmoDragStart = viewModel::onGizmoDragStart,
                        onGizmoDrag = viewModel::onGizmoDrag,
                        onGizmoDragEnd = viewModel::onGizmoDragEnd
                    )

                    // Top-left compact camera & shading dropdown pills
                    Row(
                        modifier = Modifier.align(Alignment.TopStart).padding(7.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = PanelSurface.copy(alpha = 0.85f),
                                border = BorderStroke(1.dp, PanelBorder)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .height(28.dp)
                                        .clickable { cameraDropdownOpen = true }
                                        .padding(horizontal = 8.dp)
                                        .testTag("camera_preset_button"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.PhotoCamera, null, tint = TextPrimary, modifier = Modifier.size(13.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(uiState.camera.activePreset.label, color = TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                                    Icon(Icons.Default.KeyboardArrowDown, null, tint = TextSecondary, modifier = Modifier.size(13.dp))
                                }
                            }
                            DropdownMenu(expanded = cameraDropdownOpen, onDismissRequest = { cameraDropdownOpen = false }, containerColor = PanelSurfaceElevated) {
                                CameraViewPreset.entries.forEach { preset ->
                                    DropdownMenuItem(
                                        text = { Text(preset.label, color = TextPrimary, fontSize = 11.sp) },
                                        onClick = { cameraDropdownOpen = false; viewModel.setCameraPreset(preset) }
                                    )
                                }
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Default.CenterFocusStrong, null, tint = TextPrimary, modifier = Modifier.size(15.dp)) },
                                    text = { Text("Enquadrar", color = TextPrimary, fontSize = 11.sp) },
                                    onClick = { cameraDropdownOpen = false; viewModel.frameSelectedObject() }
                                )
                            }
                        }

                        Box {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = PanelSurface.copy(alpha = 0.85f),
                                border = BorderStroke(1.dp, PanelBorder)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .height(28.dp)
                                        .clickable { shadingDropdownOpen = true }
                                        .padding(horizontal = 8.dp)
                                        .testTag("shading_mode_button"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Palette, null, tint = TextPrimary, modifier = Modifier.size(13.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(uiState.settings.shadingMode.label, color = TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                                    Icon(Icons.Default.KeyboardArrowDown, null, tint = TextSecondary, modifier = Modifier.size(13.dp))
                                }
                            }
                            DropdownMenu(expanded = shadingDropdownOpen, onDismissRequest = { shadingDropdownOpen = false }, containerColor = PanelSurfaceElevated) {
                                ShadingMode.entries.forEach { mode ->
                                    DropdownMenuItem(
                                        text = { Text(mode.label, color = TextPrimary, fontSize = 11.sp) },
                                        onClick = { shadingDropdownOpen = false; viewModel.setShadingMode(mode) }
                                    )
                                }
                            }
                        }
                    }

                    // Top-right compact 3D axis orientation gizmo
                    AxisOrientationGizmo(
                        camera = uiState.camera,
                        onPresetSelected = viewModel::setCameraPreset,
                        modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)
                    )

                    // Bottom-left compact Mode selector pill
                    Box(modifier = Modifier.align(Alignment.BottomStart).padding(7.dp)) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = PanelSurface.copy(alpha = 0.85f),
                            border = BorderStroke(1.dp, PanelBorder)
                        ) {
                            Row(
                                modifier = Modifier
                                    .height(28.dp)
                                    .clickable { modeDropdownOpen = true }
                                    .padding(horizontal = 8.dp)
                                    .testTag("edit_mode_button"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.ViewInAr, null, tint = TextPrimary, modifier = Modifier.size(13.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(uiState.editMode.label, color = TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                                Icon(Icons.Default.KeyboardArrowDown, null, tint = TextSecondary, modifier = Modifier.size(13.dp))
                            }
                        }
                        DropdownMenu(expanded = modeDropdownOpen, onDismissRequest = { modeDropdownOpen = false }, containerColor = PanelSurfaceElevated) {
                            EditMode.entries.forEach { m ->
                                DropdownMenuItem(
                                    text = { Text(m.label, color = TextPrimary, fontSize = 11.sp) },
                                    onClick = { modeDropdownOpen = false; viewModel.setEditMode(m) }
                                )
                            }
                        }
                    }

                    // Bottom-right compact reopen pills when sliding panels are hidden
                    if (!uiState.showHierarchyPanel || !uiState.showPropertiesPanel) {
                        Row(
                            modifier = Modifier.align(Alignment.BottomEnd).padding(7.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (!uiState.showHierarchyPanel) {
                                CompactTogglePill(Icons.Default.Layers, "Cena") { viewModel.toggleHierarchyPanel(true) }
                            }
                            if (!uiState.showPropertiesPanel) {
                                CompactTogglePill(Icons.Default.Tune, "Props") { viewModel.togglePropertiesPanel(true) }
                            }
                        }
                    }

                    // Sliding right inspector overlay (compact 182dp, never crushes the viewport!)
                    androidx.compose.animation.AnimatedVisibility(
                        visible = uiState.showHierarchyPanel || uiState.showPropertiesPanel,
                        enter = slideInHorizontally { it } + fadeIn(),
                        exit = slideOutHorizontally { it } + fadeOut(),
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(6.dp)
                            .width(184.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (uiState.showHierarchyPanel) {
                                HierarchyPanel(
                                    scene = uiState.scene,
                                    onClose = { viewModel.toggleHierarchyPanel(false) },
                                    onSelect = viewModel::selectObject,
                                    onToggleVisibility = viewModel::toggleVisibility,
                                    onToggleLock = viewModel::toggleLock,
                                    onRename = viewModel::renameObject,
                                    onDuplicate = viewModel::duplicateObject,
                                    onDelete = viewModel::deleteObject,
                                    onAddCollection = viewModel::addCollection,
                                    onMoveToCollection = viewModel::moveObjectToCollection,
                                    onToggleCollectionVisibility = viewModel::toggleCollectionVisibility
                                )
                            }
                            if (uiState.showPropertiesPanel) {
                                PropertiesPanel(
                                    activeObject = uiState.scene.activeObject,
                                    materials = uiState.scene.materials,
                                    onClose = { viewModel.togglePropertiesPanel(false) },
                                    onTransformChange = viewModel::updateActiveTransform,
                                    onApplyTransform = viewModel::applyTransformToMesh,
                                    onAlignToGround = viewModel::alignToGround,
                                    onDuplicate = viewModel::duplicateObject,
                                    onDelete = viewModel::deleteObject,
                                    onAssignMaterial = viewModel::assignMaterialToActive,
                                    onUpdateLight = viewModel::updateActiveLight,
                                    onUpdateCamera = viewModel::updateActiveCamera,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactTogglePill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = PanelSurface.copy(alpha = 0.9f),
        border = BorderStroke(1.dp, PanelBorder)
    ) {
        Row(
            modifier = Modifier
                .height(28.dp)
                .clickable(onClick = onClick)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, null, tint = TextPrimary, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(4.dp))
            Text(label, color = TextPrimary, fontSize = 10.sp)
        }
    }
}
