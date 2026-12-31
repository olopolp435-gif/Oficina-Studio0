package com.example.editor.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.animation.AnimationState
import com.example.core.EditorScreen
import com.example.core.EditorSettings
import com.example.core.GraphicsQuality
import com.example.core.HistoryEntry
import com.example.core.NavigationGestureMode
import com.example.core.ShadingMode
import com.example.core.TransformOrientation
import com.example.core.TransformPivot
import com.example.editor.RenderConfig
import com.example.geometry.PrimitiveParams
import com.example.geometry.PrimitiveType
import com.example.importexport.ExportFormat
import com.example.projects.ProjectEntity
import com.example.scene.LightType
import com.example.scene.SceneState
import com.example.sculpt.SculptSettings
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentBlueBright
import com.example.ui.theme.InputBg
import com.example.ui.theme.InputBorder
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.PanelBorder
import com.example.ui.theme.PanelBorderLight
import com.example.ui.theme.PanelDivider
import com.example.ui.theme.PanelSurface
import com.example.ui.theme.PanelSurfaceElevated
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
private fun DialogHeader(
    icon: ImageVector,
    title: String,
    onDismiss: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
    ) {
        Icon(icon, null, tint = TextSecondary, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            title,
            color = TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onDismiss) {
            Icon(BlenderIcons.Close, "Fechar", tint = TextSecondary, modifier = Modifier.size(16.dp))
        }
    }
    HorizontalDivider(color = PanelDivider, modifier = Modifier.padding(bottom = 10.dp))
}

@Composable
private fun NeutralActionButton(
    label: String,
    icon: ImageVector? = null,
    active: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .heightIn(min = 34.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (active) AccentBlue else PanelSurfaceElevated)
            .border(
                0.75.dp,
                if (active) AccentBlueBright else PanelBorderLight,
                RoundedCornerShape(4.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(
                icon,
                null,
                tint = if (active) Color.White else TextSecondary,
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            label,
            color = if (active) Color.White else TextPrimary,
            fontSize = 11.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun StudioSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, color = TextSecondary, fontSize = 10.sp)
            Text(valueText, color = TextPrimary, fontSize = 10.sp, fontFamily = JetBrainsMonoFamily)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            steps = steps,
            colors = SliderDefaults.colors(
                thumbColor = TextPrimary,
                activeTrackColor = PanelBorderLight,
                inactiveTrackColor = InputBg
            ),
            modifier = Modifier.height(22.dp)
        )
    }
}

@Composable
private fun studioTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = AccentBlue,
    unfocusedBorderColor = InputBorder,
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    focusedLabelColor = TextSecondary,
    unfocusedLabelColor = TextMuted,
    focusedContainerColor = InputBg,
    unfocusedContainerColor = InputBg,
    cursorColor = AccentBlueBright
)

@Composable
fun AddObjectDialog(
    onDismiss: () -> Unit,
    onAddPrimitive: (PrimitiveType, PrimitiveParams) -> Unit,
    onAddLight: (LightType) -> Unit,
    onAddCamera: () -> Unit
) {
    var selected by remember { mutableStateOf(PrimitiveType.CUBE) }
    var size by remember { mutableFloatStateOf(1.6f) }
    var segments by remember { mutableIntStateOf(20) }
    var subdivisions by remember { mutableIntStateOf(1) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = PanelSurface,
            border = BorderStroke(1.dp, PanelBorderLight),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp)
            ) {
                DialogHeader(BlenderIcons.AddCube, "Adicionar Objeto", onDismiss)

                Text("Malhas Primitivas", color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))

                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.height(200.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    items(PrimitiveType.entries) { p ->
                        val isSel = p == selected
                        Row(
                            modifier = Modifier
                                .heightIn(min = 34.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (isSel) AccentBlue else PanelSurfaceElevated)
                                .border(0.75.dp, if (isSel) AccentBlueBright else PanelBorderLight, RoundedCornerShape(4.dp))
                                .clickable { selected = p }
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                                .testTag("primitive_${p.name.lowercase()}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                BlenderIcons.ObjectMode,
                                null,
                                tint = if (isSel) Color.White else TextSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(p.label, color = if (isSel) Color.White else TextPrimary, fontSize = 10.sp)
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                StudioSliderRow(
                    label = "Dimensão",
                    valueText = String.format(Locale.US, "%.2f", size),
                    value = size,
                    range = 0.5f..4.0f
                ) { size = it }
                if (selected.supportsSegments) {
                    StudioSliderRow(
                        label = "Segmentos",
                        valueText = "$segments",
                        value = segments.toFloat(),
                        range = 6f..40f
                    ) { segments = it.toInt() }
                }
                if (selected.supportsSubdivisions) {
                    StudioSliderRow(
                        label = "Subdivisões",
                        valueText = "$subdivisions",
                        value = subdivisions.toFloat(),
                        range = 0f..3f,
                        steps = 2
                    ) { subdivisions = it.toInt() }
                }

                Spacer(Modifier.height(8.dp))
                NeutralActionButton(
                    label = "Criar ${selected.label}",
                    icon = BlenderIcons.Plus,
                    active = false,
                    modifier = Modifier.fillMaxWidth().testTag("confirm_add_primitive")
                ) {
                    onAddPrimitive(selected, PrimitiveParams(size = size, segments = segments, subdivisions = subdivisions))
                    onDismiss()
                }

                HorizontalDivider(color = PanelDivider, modifier = Modifier.padding(vertical = 10.dp))
                Text("Luzes e Câmeras", color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    NeutralActionButton("Luz", BlenderIcons.Light, modifier = Modifier.weight(1f)) {
                        onAddLight(LightType.POINT); onDismiss()
                    }
                    NeutralActionButton("Câmera", BlenderIcons.Camera, modifier = Modifier.weight(1f)) {
                        onAddCamera(); onDismiss()
                    }
                }
            }
        }
    }
}

@Composable
fun ProjectsDialog(
    currentName: String,
    projects: List<ProjectEntity>,
    onDismiss: () -> Unit,
    onNew: (String) -> Unit,
    onSave: () -> Unit,
    onSaveAs: (String) -> Unit,
    onOpen: (String) -> Unit,
    onDuplicate: (String) -> Unit,
    onDelete: (String) -> Unit
) {
    var nameInput by remember { mutableStateOf(currentName) }
    val fmt = remember { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = PanelSurface,
            border = BorderStroke(1.dp, PanelBorderLight),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp).verticalScroll(rememberScrollState())) {
                DialogHeader(BlenderIcons.FolderOpen, "Projetos (.f3d)", onDismiss)

                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("Nome do projeto", fontSize = 10.sp) },
                    singleLine = true,
                    colors = studioTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    NeutralActionButton("Salvar", BlenderIcons.Save, modifier = Modifier.weight(1f)) {
                        onSave(); onDismiss()
                    }
                    NeutralActionButton("Salvar como", modifier = Modifier.weight(1f)) {
                        onSaveAs(nameInput); onDismiss()
                    }
                    NeutralActionButton("Novo") {
                        onNew(nameInput); onDismiss()
                    }
                }

                HorizontalDivider(color = PanelDivider, modifier = Modifier.padding(vertical = 10.dp))
                if (projects.isEmpty()) {
                    Text("Nenhum projeto salvo ainda.", color = TextMuted, fontSize = 11.sp, modifier = Modifier.padding(8.dp))
                } else {
                    projects.forEach { p ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(PanelSurfaceElevated)
                                .border(0.5.dp, PanelBorderLight, RoundedCornerShape(4.dp))
                                .clickable { onOpen(p.id); onDismiss() }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(p.name, color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                Text(
                                    "${p.objectCount} obj • ${p.triangleCount} tris • ${fmt.format(Date(p.updatedAtMs))}",
                                    color = TextMuted,
                                    fontSize = 9.sp,
                                    fontFamily = JetBrainsMonoFamily
                                )
                            }
                            IconButton(onClick = { onDuplicate(p.id) }) {
                                Icon(BlenderIcons.Copy, "Duplicar", tint = TextSecondary, modifier = Modifier.size(15.dp))
                            }
                            IconButton(onClick = { onDelete(p.id) }) {
                                Icon(BlenderIcons.Trash, "Excluir", tint = StatusDanger, modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ImportExportDialog(
    scene: SceneState,
    onDismiss: () -> Unit,
    onRequestImport: () -> Unit,
    onRequestExport: (ExportFormat, Float, Boolean) -> Unit
) {
    var scaleFactor by remember { mutableFloatStateOf(1f) }
    var robloxOptimize by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = PanelSurface,
            border = BorderStroke(1.dp, PanelBorderLight),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp).verticalScroll(rememberScrollState())) {
                DialogHeader(BlenderIcons.Download, "Importar e Exportar", onDismiss)

                Text(
                    "Cena: ${scene.objects.size} obj • ${scene.totalPolygons()} tris • ${scene.totalVertices()} verts",
                    color = TextSecondary,
                    fontSize = 10.sp,
                    fontFamily = JetBrainsMonoFamily
                )
                Spacer(Modifier.height(10.dp))

                NeutralActionButton(
                    label = "Importar (.obj, .stl, .gltf, .glb, .f3d)",
                    icon = BlenderIcons.Upload,
                    modifier = Modifier.fillMaxWidth()
                ) { onDismiss(); onRequestImport() }

                HorizontalDivider(color = PanelDivider, modifier = Modifier.padding(vertical = 10.dp))
                Text("Opções de Exportação", color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                StudioSliderRow(
                    label = "Escala",
                    valueText = String.format(Locale.US, "%.2fx", scaleFactor),
                    value = scaleFactor,
                    range = 0.1f..5.0f
                ) { scaleFactor = it }
                ResponsiveToggleRow(
                    label = "Otimizar malha (Roblox Studio)",
                    checked = robloxOptimize,
                    onCheckedChange = { robloxOptimize = it },
                    labelColor = TextPrimary,
                    labelFontSize = 11.sp,
                    checkedColor = AccentBlue,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                )
                Spacer(Modifier.height(6.dp))

                ExportFormat.entries.forEach { fmt ->
                    NeutralActionButton(
                        label = "Exportar ${fmt.label}",
                        icon = BlenderIcons.Download,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                    ) {
                        onDismiss()
                        onRequestExport(fmt, scaleFactor, robloxOptimize && fmt == ExportFormat.GLB)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Use GLB para preservar materiais e escala ao importar em outros softwares.",
                    color = TextMuted,
                    fontSize = 9.sp
                )
            }
        }
    }
}











@Composable
fun HistoryDialog(
    entries: List<HistoryEntry<SceneState>>,
    onRestore: (HistoryEntry<SceneState>) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = PanelSurface,
            border = BorderStroke(1.dp, PanelBorderLight),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                DialogHeader(BlenderIcons.History, "Histórico de Operações", onDismiss)
                if (entries.isEmpty()) {
                    Text("Nenhuma operação registrada ainda.", color = TextMuted, fontSize = 11.sp, modifier = Modifier.padding(12.dp))
                } else {
                    Column(
                        modifier = Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        entries.forEach { e ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(PanelSurfaceElevated)
                                    .border(0.5.dp, PanelBorderLight, RoundedCornerShape(4.dp))
                                    .clickable { onRestore(e); onDismiss() }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(BlenderIcons.Restore, null, tint = TextSecondary, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(e.label, color = TextPrimary, fontSize = 11.sp, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MainMenuDialog(
    projectName: String,
    onDismiss: () -> Unit,
    onOpenHome: () -> Unit = {},
    onOpenProjects: () -> Unit,
    onOpenImportExport: () -> Unit,
    onNavigate: (EditorScreen) -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenMcp: () -> Unit
) {
    // Anchored top-left compact menu (mobile fallback only; never duplicates workspace tabs).
    androidx.compose.ui.window.Popup(
        alignment = Alignment.TopStart,
        offset = androidx.compose.ui.unit.IntOffset(8, 72),
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.PopupProperties(focusable = true)
    ) {
        Surface(
            shape = RoundedCornerShape(4.dp),
            color = PanelSurfaceElevated,
            border = BorderStroke(1.dp, PanelBorderLight),
            modifier = Modifier.width(216.dp)
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    projectName,
                    color = TextMuted,
                    fontSize = 9.sp,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
                HorizontalDivider(color = PanelDivider, modifier = Modifier.padding(bottom = 2.dp))
                MenuRow(BlenderIcons.FolderOpen, "Projetos (.f3d)") { onDismiss(); onOpenProjects() }
                MenuRow(BlenderIcons.Download, "Importar / Exportar") { onDismiss(); onOpenImportExport() }
                MenuRow(BlenderIcons.History, "Histórico") { onDismiss(); onOpenHistory() }
                MenuRow(BlenderIcons.Hub, "Integrações MCP") { onDismiss(); onOpenMcp() }
                HorizontalDivider(color = PanelDivider, modifier = Modifier.padding(vertical = 2.dp))
                MenuRow(BlenderIcons.Home, "Tela Inicial") { onDismiss(); onOpenHome() }
                MenuRow(BlenderIcons.Settings, "Preferências") { onDismiss(); onOpenSettings() }
            }
        }
    }
}

@Composable
private fun MenuRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 32.dp)
            .clip(RoundedCornerShape(3.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = TextSecondary, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(10.dp))
        Text(label, color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}

