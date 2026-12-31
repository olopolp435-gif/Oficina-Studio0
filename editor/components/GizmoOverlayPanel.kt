package com.example.editor.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.EditMode
import com.example.core.EditorSettings
import com.example.core.GizmoDisplayOptions
import com.example.editor.LastModelingOp
import com.example.modeling.ModelingTool
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentBlueBright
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
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Blender-faithful Viewport Gizmos dropdown menu (Navigate, Active Tools, Active Object,
 * and Object Gizmos: Move / Rotate / Scale checkboxes matching the user reference diagram).
 */
@Composable
fun ViewportGizmosDropdownButton(
    settings: EditorSettings,
    onUpdateSettings: ((EditorSettings) -> EditorSettings) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val opt = settings.gizmoOptions
    val hasActiveOverride = opt.showMove || opt.showRotate || opt.showScale

    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .height(26.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(if (hasActiveOverride) AccentBlue else PanelSurfaceElevated)
                .border(0.5.dp, PanelBorderLight, RoundedCornerShape(4.dp))
                .clickable { expanded = true }
                .padding(horizontal = 5.dp)
                .testTag("viewport_gizmos_dropdown"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Icon(
                BlenderIcons.Transform,
                contentDescription = "Gizmos da Viewport",
                tint = if (hasActiveOverride) Color.White else TextPrimary,
                modifier = Modifier.size(13.dp)
            )
            Icon(
                BlenderIcons.ChevronDown,
                contentDescription = null,
                tint = if (hasActiveOverride) Color.White else TextSecondary,
                modifier = Modifier.size(11.dp)
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = PanelSurfaceElevated
        ) {
            Text(
                "Gizmos da Viewport",
                color = TextMuted,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
            GizmoCheckRow("Exibir Gizmos", settings.showGizmo) {
                onUpdateSettings { it.copy(showGizmo = !it.showGizmo) }
            }
            GizmoCheckRow("Navegação XYZ", opt.showNavigate) {
                onUpdateSettings { it.copy(gizmoOptions = it.gizmoOptions.copy(showNavigate = !it.gizmoOptions.showNavigate)) }
            }
            GizmoCheckRow("Ferramentas Ativas", opt.showActiveTools) {
                onUpdateSettings { it.copy(gizmoOptions = it.gizmoOptions.copy(showActiveTools = !it.gizmoOptions.showActiveTools)) }
            }
            HorizontalDivider(color = PanelDivider, modifier = Modifier.padding(vertical = 3.dp))
            Text(
                "Gizmos do Objeto",
                color = TextMuted,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp)
            )
            GizmoCheckRow("Mover (Setas)", opt.showMove, "gizmo_opt_move") {
                onUpdateSettings { it.copy(gizmoOptions = it.gizmoOptions.copy(showMove = !it.gizmoOptions.showMove)) }
            }
            GizmoCheckRow("Rotacionar (Anéis)", opt.showRotate, "gizmo_opt_rotate") {
                onUpdateSettings { it.copy(gizmoOptions = it.gizmoOptions.copy(showRotate = !it.gizmoOptions.showRotate)) }
            }
            GizmoCheckRow("Escalar (Caixas)", opt.showScale, "gizmo_opt_scale") {
                onUpdateSettings { it.copy(gizmoOptions = it.gizmoOptions.copy(showScale = !it.gizmoOptions.showScale)) }
            }
            if (hasActiveOverride) {
                HorizontalDivider(color = PanelDivider, modifier = Modifier.padding(vertical = 3.dp))
                DropdownMenuItem(
                    text = { Text("Padrão da Ferramenta", color = AccentBlueBright, fontSize = 11.sp) },
                    onClick = {
                        onUpdateSettings { it.copy(gizmoOptions = GizmoDisplayOptions()) }
                    }
                )
            }
        }
    }
}

@Composable
private fun GizmoCheckRow(
    label: String,
    checked: Boolean,
    tag: String? = null,
    onToggle: () -> Unit
) {
    val isDesktop = useDesktopToggles()
    DropdownMenuItem(
        text = { Text(label, color = TextPrimary, fontSize = 11.sp) },
        leadingIcon = if (isDesktop) {
            { DesktopCheckboxBox(checked = checked, checkedColor = AccentBlue, boxSize = 15.dp) }
        } else null,
        trailingIcon = if (!isDesktop && checked) {
            { Icon(BlenderIcons.Check, null, tint = AccentBlueBright, modifier = Modifier.size(14.dp)) }
        } else null,
        modifier = if (tag != null) Modifier.testTag(tag) else Modifier,
        onClick = onToggle
    )
}

/**
 * Compact Vertex / Edge / Face segmented buttons matching Blender Edit Mode header.
 */
@Composable
fun EditSubModeButtons(
    editMode: EditMode,
    onEditModeChange: (EditMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(PanelSurface)
            .border(0.5.dp, PanelBorderLight, RoundedCornerShape(4.dp))
            .padding(1.dp),
        horizontalArrangement = Arrangement.spacedBy(1.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        listOf(
            Triple(EditMode.VERTEX, BlenderIcons.EditModeVertex, "edit_sub_vertex"),
            Triple(EditMode.EDGE, BlenderIcons.EditModeEdge, "edit_sub_edge"),
            Triple(EditMode.FACE, BlenderIcons.EditModeFace, "edit_sub_face")
        ).forEach { (mode, icon, tag) ->
            val selected = editMode == mode
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(if (selected) AccentBlue else Color.Transparent)
                    .clickable { onEditModeChange(mode) }
                    .testTag(tag),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, mode.label, tint = if (selected) Color.White else TextSecondary, modifier = Modifier.size(13.dp))
            }
        }
    }
}

/**
 * Floating Blender-style "Adjust Last Operation" redo panel at bottom-left of the viewport
 * for Extrude, Inset Faces, Bevel, and Loop Cut.
 */
@Composable
fun AdjustLastOperationPanel(
    op: LastModelingOp?,
    onAdjust: ((LastModelingOp) -> LastModelingOp) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember(op?.tool, op?.objectId) { mutableStateOf(true) }

    AnimatedVisibility(
        visible = op != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        if (op == null) return@AnimatedVisibility
        Surface(
            shape = RoundedCornerShape(5.dp),
            color = PanelSurface.copy(alpha = 0.94f),
            border = BorderStroke(0.75.dp, PanelBorderLight),
            modifier = Modifier
                .width(210.dp)
                .testTag("adjust_last_op_panel")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(26.dp)
                        .background(PanelSurfaceElevated)
                        .clickable { expanded = !expanded }
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        if (expanded) BlenderIcons.ChevronDown else BlenderIcons.ChevronRight,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        op.tool.label,
                        color = TextPrimary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clickable(onClick = onDismiss)
                            .testTag("dismiss_last_op"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(BlenderIcons.Close, "Fechar", tint = TextMuted, modifier = Modifier.size(11.dp))
                    }
                }

                if (expanded) {
                    HorizontalDivider(color = PanelBorder)
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        when (op.tool) {
                            ModelingTool.EXTRUDE -> {
                                OpSlider(
                                    label = "Deslocamento",
                                    valueText = String.format(Locale.US, "%.2f m", op.extrudeAmount),
                                    value = op.extrudeAmount,
                                    range = -1.5f..2.0f
                                ) { v -> onAdjust { it.copy(extrudeAmount = v) } }
                            }
                            ModelingTool.INSET -> {
                                OpSlider(
                                    label = "Espessura",
                                    valueText = String.format(Locale.US, "%.2f", op.insetFactor),
                                    value = op.insetFactor,
                                    range = 0.05f..0.80f
                                ) { v -> onAdjust { it.copy(insetFactor = v) } }
                                OpSlider(
                                    label = "Profundidade",
                                    valueText = String.format(Locale.US, "%.2f m", op.insetDepth),
                                    value = op.insetDepth,
                                    range = -0.8f..0.8f
                                ) { v -> onAdjust { it.copy(insetDepth = v) } }
                            }
                            ModelingTool.BEVEL -> {
                                OpSlider(
                                    label = "Largura",
                                    valueText = String.format(Locale.US, "%.2f", op.bevelAmount),
                                    value = op.bevelAmount,
                                    range = 0.04f..0.55f
                                ) { v -> onAdjust { it.copy(bevelAmount = v) } }
                                OpSlider(
                                    label = "Segmentos",
                                    valueText = op.bevelSegments.toString(),
                                    value = op.bevelSegments.toFloat(),
                                    range = 1f..4f,
                                    steps = 2
                                ) { v -> onAdjust { it.copy(bevelSegments = v.roundToInt().coerceIn(1, 4)) } }
                            }
                            ModelingTool.LOOP_CUT -> {
                                OpSlider(
                                    label = "Nº de Cortes",
                                    valueText = op.loopCutCount.toString(),
                                    value = op.loopCutCount.toFloat(),
                                    range = 1f..6f,
                                    steps = 4
                                ) { v -> onAdjust { it.copy(loopCutCount = v.roundToInt().coerceIn(1, 6)) } }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    listOf(0 to "Eixo X", 1 to "Eixo Y", 2 to "Eixo Z").forEach { (ax, lbl) ->
                                        val active = op.loopCutAxis == ax
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(22.dp)
                                                .clip(RoundedCornerShape(3.dp))
                                                .background(if (active) AccentBlue else InputBg)
                                                .clickable { onAdjust { it.copy(loopCutAxis = ax) } },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(lbl, color = if (active) Color.White else TextSecondary, fontSize = 9.sp, fontWeight = FontWeight.Medium)
                                        }
                                    }
                                }
                            }
                            else -> {}
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OpSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, color = TextSecondary, fontSize = 9.sp)
            Text(valueText, color = TextPrimary, fontSize = 9.sp, fontFamily = JetBrainsMonoFamily)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            steps = steps,
            colors = SliderDefaults.colors(
                thumbColor = TextPrimary,
                activeTrackColor = AccentBlue,
                inactiveTrackColor = InputBg
            ),
            modifier = Modifier.height(20.dp)
        )
    }
}
