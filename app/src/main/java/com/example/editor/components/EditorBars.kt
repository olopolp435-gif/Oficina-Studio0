package com.example.editor.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Circle
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Square
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.ViewColumn
import androidx.compose.material.icons.filled.ViewInAr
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
import com.example.core.EditorScreen
import com.example.core.TransformTool
import com.example.core.Vec3
import com.example.geometry.PrimitiveType
import com.example.modeling.ModelingTool
import com.example.render.OrbitCameraState
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentBlueBright
import com.example.ui.theme.AxisBlue
import com.example.ui.theme.AxisGreen
import com.example.ui.theme.AxisRed
import com.example.ui.theme.PanelBorder
import com.example.ui.theme.PanelDivider
import com.example.ui.theme.PanelSurface
import com.example.ui.theme.PanelSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Compact 40dp-tall studio top toolbar optimized for landscape phones and maximum 3D viewport area.
 */
@Composable
fun TopEditorToolbar(
    activeTool: TransformTool,
    activeScreen: EditorScreen,
    canUndo: Boolean,
    canRedo: Boolean,
    fps: Int,
    onMenuClick: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onQuickSave: () -> Unit,
    onSelectTool: (TransformTool) -> Unit,
    onApplyModelingTool: (ModelingTool) -> Unit,
    onNavigate: (EditorScreen) -> Unit,
    onFpsChange: (Int) -> Unit,
    onSettingsClick: () -> Unit,
    onOpenProjects: () -> Unit,
    onOpenImportExport: () -> Unit,
    onOpenHistory: () -> Unit,
    onToggleHierarchy: () -> Unit,
    onToggleProperties: () -> Unit,
    modifier: Modifier = Modifier
) {
    var editMenuOpen by remember { mutableStateOf(false) }
    var fpsMenuOpen by remember { mutableStateOf(false) }
    var overflowOpen by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = PanelSurface,
            border = BorderStroke(1.dp, PanelBorder)
        ) {
            CompactIconBtn(Icons.Default.Menu, "Menu", onMenuClick, "top_menu_button")
        }

        Surface(
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(10.dp),
            color = PanelSurface,
            border = BorderStroke(1.dp, PanelBorder)
        ) {
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 4.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                CompactIconBtn(Icons.AutoMirrored.Filled.Undo, "Desfazer", onUndo, "undo_button", enabled = canUndo)
                CompactIconBtn(Icons.AutoMirrored.Filled.Redo, "Refazer", onRedo, "redo_button", enabled = canRedo)
                CompactIconBtn(Icons.Default.Save, "Salvar", onQuickSave, "quick_save_button")

                VerticalDivider(modifier = Modifier.height(22.dp).padding(horizontal = 3.dp), color = PanelDivider)

                CompactToolChip(Icons.Default.NearMe, "Sel.", activeScreen == EditorScreen.MODELING && activeTool == TransformTool.SELECT, "tool_select") {
                    onNavigate(EditorScreen.MODELING); onSelectTool(TransformTool.SELECT)
                }
                CompactToolChip(Icons.Default.OpenWith, "Mover", activeScreen == EditorScreen.MODELING && activeTool == TransformTool.MOVE, "tool_move") {
                    onNavigate(EditorScreen.MODELING); onSelectTool(TransformTool.MOVE)
                }
                CompactToolChip(Icons.Default.Sync, "Girar", activeScreen == EditorScreen.MODELING && activeTool == TransformTool.ROTATE, "tool_rotate") {
                    onNavigate(EditorScreen.MODELING); onSelectTool(TransformTool.ROTATE)
                }
                CompactToolChip(Icons.Default.CropFree, "Escala", activeScreen == EditorScreen.MODELING && activeTool == TransformTool.SCALE, "tool_scale") {
                    onNavigate(EditorScreen.MODELING); onSelectTool(TransformTool.SCALE)
                }

                VerticalDivider(modifier = Modifier.height(22.dp).padding(horizontal = 3.dp), color = PanelDivider)

                Box {
                    CompactToolChip(Icons.Default.ViewInAr, "Malha", editMenuOpen, "tool_edit_menu", hasDropdown = true) {
                        editMenuOpen = true
                    }
                    DropdownMenu(expanded = editMenuOpen, onDismissRequest = { editMenuOpen = false }, containerColor = PanelSurfaceElevated) {
                        ModelingTool.entries.forEach { mTool ->
                            DropdownMenuItem(
                                text = { Text(mTool.label, color = TextPrimary, fontSize = 12.sp) },
                                onClick = { editMenuOpen = false; onApplyModelingTool(mTool) }
                            )
                        }
                    }
                }

                CompactToolChip(Icons.Default.Brush, "Esculpir", activeScreen == EditorScreen.SCULPT, "nav_sculpt") {
                    onNavigate(EditorScreen.SCULPT)
                }
                CompactToolChip(Icons.Default.GridOn, "Mat.", activeScreen == EditorScreen.MATERIALS, "nav_materials") {
                    onNavigate(EditorScreen.MATERIALS)
                }
                CompactToolChip(Icons.Default.Image, "Render", activeScreen == EditorScreen.RENDER, "nav_render") {
                    onNavigate(EditorScreen.RENDER)
                }
            }
        }

        // Compact Animation launcher + FPS
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = PanelSurface,
            border = BorderStroke(1.dp, PanelBorder)
        ) {
            Row(modifier = Modifier.padding(2.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(AccentBlue)
                        .clickable { onNavigate(EditorScreen.ANIMATION) }
                        .testTag("open_animation_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.PlayArrow, "Animação", tint = Color.White, modifier = Modifier.size(18.dp))
                }
                Box {
                    Row(
                        modifier = Modifier
                            .height(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { fpsMenuOpen = true }
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${fps}fps", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    }
                    DropdownMenu(expanded = fpsMenuOpen, onDismissRequest = { fpsMenuOpen = false }, containerColor = PanelSurfaceElevated) {
                        listOf(12, 24, 30, 60).forEach { value ->
                            DropdownMenuItem(
                                text = { Text("$value fps", color = TextPrimary, fontSize = 12.sp) },
                                trailingIcon = if (value == fps) { { Icon(Icons.Default.Check, null, tint = AccentBlueBright, modifier = Modifier.size(16.dp)) } } else null,
                                onClick = { fpsMenuOpen = false; onFpsChange(value) }
                            )
                        }
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(10.dp),
            color = PanelSurface,
            border = BorderStroke(1.dp, PanelBorder)
        ) {
            Row(modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                CompactIconBtn(Icons.Default.Settings, "Configurações", onSettingsClick, "settings_button")
                Box {
                    CompactIconBtn(Icons.Default.MoreVert, "Mais", { overflowOpen = true }, "overflow_menu_button")
                    DropdownMenu(expanded = overflowOpen, onDismissRequest = { overflowOpen = false }, containerColor = PanelSurfaceElevated) {
                        DropdownMenuItem(text = { Text("Projetos (.f3d)", color = TextPrimary, fontSize = 12.sp) }, onClick = { overflowOpen = false; onOpenProjects() })
                        DropdownMenuItem(text = { Text("Importar / Exportar", color = TextPrimary, fontSize = 12.sp) }, onClick = { overflowOpen = false; onOpenImportExport() })
                        DropdownMenuItem(text = { Text("Histórico (Undo)", color = TextPrimary, fontSize = 12.sp) }, onClick = { overflowOpen = false; onOpenHistory() })
                        HorizontalDivider(color = PanelDivider)
                        DropdownMenuItem(text = { Text("Hierarquia", color = TextPrimary, fontSize = 12.sp) }, onClick = { overflowOpen = false; onToggleHierarchy() })
                        DropdownMenuItem(text = { Text("Propriedades", color = TextPrimary, fontSize = 12.sp) }, onClick = { overflowOpen = false; onToggleProperties() })
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactIconBtn(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    testTag: String,
    enabled: Boolean = true,
    tint: Color = if (enabled) TextPrimary else TextMuted
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun CompactToolChip(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    testTag: String,
    hasDropdown: Boolean = false,
    onClick: () -> Unit
) {
    val bg by animateColorAsState(if (selected) AccentBlue else Color.Transparent, spring(stiffness = 650f), label = "chip_bg")
    Row(
        modifier = Modifier
            .height(34.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(icon, contentDescription = label, tint = if (selected) Color.White else TextPrimary, modifier = Modifier.size(15.dp))
        Text(
            text = label,
            color = if (selected) Color.White else TextSecondary,
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (hasDropdown) {
            Icon(Icons.Default.KeyboardArrowDown, null, tint = TextSecondary, modifier = Modifier.size(13.dp))
        }
    }
}

/**
 * Slim 52dp left rail giving 1-tap primitive creation (Cubo, Esfera, Cilindro, Plano) + full Add menu.
 */
@Composable
fun LeftToolRail(
    onQuickAddPrimitive: (PrimitiveType) -> Unit,
    onAddClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .width(54.dp)
            .fillMaxHeight(),
        shape = RoundedCornerShape(12.dp),
        color = PanelSurface,
        border = BorderStroke(1.dp, PanelBorder)
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(vertical = 5.dp, horizontal = 3.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            QuickCreateItem(Icons.Default.ViewInAr, "Cubo", "quick_add_cube") { onQuickAddPrimitive(PrimitiveType.CUBE) }
            QuickCreateItem(Icons.Default.Circle, "Esfera", "quick_add_sphere") { onQuickAddPrimitive(PrimitiveType.UV_SPHERE) }
            QuickCreateItem(Icons.Default.ViewColumn, "Cilind.", "quick_add_cylinder") { onQuickAddPrimitive(PrimitiveType.CYLINDER) }
            QuickCreateItem(Icons.Default.Square, "Plano", "quick_add_plane") { onQuickAddPrimitive(PrimitiveType.PLANE) }
            HorizontalDivider(color = PanelDivider, modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp))
            QuickCreateItem(Icons.Default.Add, "Mais", "rail_add", highlight = true, onClick = onAddClick)
        }
    }
}

@Composable
private fun QuickCreateItem(
    icon: ImageVector,
    label: String,
    testTag: String,
    highlight: Boolean = false,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(if (highlight) AccentBlue.copy(alpha = 0.2f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 2.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = label, tint = if (highlight) AccentBlueBright else TextPrimary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.height(1.dp))
        Text(
            text = label,
            color = if (highlight) AccentBlueBright else TextSecondary,
            fontSize = 9.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

/**
 * Compact 62dp 3D XYZ Axis Orientation Gizmo rotating live with the camera.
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
            .size(62.dp)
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
            val radius = size.minDimension * 0.34f
            data class AxisNode(val label: String, val color: Color, val depth: Float, val pt: Offset)

            val nodes = listOf(
                Triple("X", Vec3(1f, 0f, 0f), AxisRed),
                Triple("Y", Vec3(0f, 1f, 0f), AxisGreen),
                Triple("Z", Vec3(0f, 0f, 1f), AxisBlue)
            ).map { (lbl, dir, col) ->
                val v = viewMat.transformVector(dir)
                AxisNode(lbl, col, v.z, Offset(center.x + v.x * radius, center.y - v.y * radius))
            }.sortedBy { it.depth }

            for (n in nodes) {
                drawLine(color = n.color, start = center, end = n.pt, strokeWidth = 4f, cap = StrokeCap.Round)
            }
            drawCircle(color = Color(0xFF1BB943), radius = 9f, center = center)
            for (n in nodes) {
                drawCircle(color = n.color, radius = 10.5f, center = n.pt)
                drawContext.canvas.nativeCanvas.drawText(
                    n.label,
                    n.pt.x,
                    n.pt.y + 4f,
                    android.graphics.Paint().apply {
                        color = android.graphics.Color.WHITE
                        textSize = 15f
                        textAlign = android.graphics.Paint.Align.CENTER
                        isFakeBoldText = true
                        isAntiAlias = true
                    }
                )
            }
        }
    }
}
