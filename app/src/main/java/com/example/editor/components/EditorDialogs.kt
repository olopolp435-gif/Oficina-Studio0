package com.example.editor.components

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.core.EditorScreen
import com.example.core.EditorSettings
import com.example.core.GraphicsQuality
import com.example.core.HistoryEntry
import com.example.geometry.PrimitiveParams
import com.example.geometry.PrimitiveType
import com.example.importexport.ExportFormat
import com.example.projects.ProjectEntity
import com.example.scene.LightType
import com.example.scene.SceneState
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentBlueBright
import com.example.ui.theme.InputBg
import com.example.ui.theme.PanelBorder
import com.example.ui.theme.PanelDivider
import com.example.ui.theme.PanelSurface
import com.example.ui.theme.PanelSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
            shape = RoundedCornerShape(18.dp),
            color = PanelSurface,
            border = BorderStroke(1.dp, PanelBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("Adicionar à Cena", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "Fechar", tint = TextSecondary) }
                }
                Spacer(Modifier.height(8.dp))
                Text("Primitivas 3D", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))

                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.height(210.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(PrimitiveType.entries) { p ->
                        val isSel = p == selected
                        Row(
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSel) AccentBlue else PanelSurfaceElevated)
                                .border(1.dp, if (isSel) AccentBlueBright else PanelBorder, RoundedCornerShape(10.dp))
                                .clickable { selected = p }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("primitive_${p.name.lowercase()}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.ViewInAr, null, tint = if (isSel) Color.White else TextSecondary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(p.label, color = if (isSel) Color.White else TextPrimary, fontSize = 11.sp)
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text("Dimensão: ${String.format(Locale.US, "%.2f", size)}", color = TextSecondary, fontSize = 11.sp)
                Slider(
                    value = size, onValueChange = { size = it }, valueRange = 0.5f..4.0f,
                    colors = SliderDefaults.colors(thumbColor = AccentBlueBright, activeTrackColor = AccentBlue)
                )
                if (selected.supportsSegments) {
                    Text("Segmentos: $segments", color = TextSecondary, fontSize = 11.sp)
                    Slider(
                        value = segments.toFloat(), onValueChange = { segments = it.toInt() }, valueRange = 6f..40f,
                        colors = SliderDefaults.colors(thumbColor = AccentBlueBright, activeTrackColor = AccentBlue)
                    )
                }
                if (selected.supportsSubdivisions) {
                    Text("Subdivisões: $subdivisions", color = TextSecondary, fontSize = 11.sp)
                    Slider(
                        value = subdivisions.toFloat(), onValueChange = { subdivisions = it.toInt() }, valueRange = 0f..3f, steps = 2,
                        colors = SliderDefaults.colors(thumbColor = AccentBlueBright, activeTrackColor = AccentBlue)
                    )
                }

                Button(
                    onClick = {
                        onAddPrimitive(selected, PrimitiveParams(size = size, segments = segments, subdivisions = subdivisions))
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth().testTag("confirm_add_primitive"),
                    colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
                ) {
                    Icon(Icons.Default.Add, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Criar ${selected.label}")
                }

                HorizontalDivider(color = PanelDivider, modifier = Modifier.padding(vertical = 10.dp))
                Text("Luzes & Câmeras", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { onAddLight(LightType.POINT); onDismiss() },
                        modifier = Modifier.weight(1f),
                        border = BorderStroke(1.dp, PanelBorder)
                    ) {
                        Icon(Icons.Default.LightMode, null, modifier = Modifier.size(16.dp), tint = TextPrimary)
                        Spacer(Modifier.width(4.dp))
                        Text("Luz", color = TextPrimary, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = { onAddCamera(); onDismiss() },
                        modifier = Modifier.weight(1f),
                        border = BorderStroke(1.dp, PanelBorder)
                    ) {
                        Icon(Icons.Default.PhotoCamera, null, modifier = Modifier.size(16.dp), tint = TextPrimary)
                        Spacer(Modifier.width(4.dp))
                        Text("Câmera", color = TextPrimary, fontSize = 12.sp)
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
            shape = RoundedCornerShape(18.dp),
            color = PanelSurface,
            border = BorderStroke(1.dp, PanelBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp).verticalScroll(rememberScrollState())) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.FolderOpen, null, tint = AccentBlueBright)
                    Spacer(Modifier.width(8.dp))
                    Text("Projetos Forge3D (.f3d)", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "Fechar", tint = TextSecondary) }
                }
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("Nome do projeto") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { onSave(); onDismiss() },
                        colors = ButtonDefaults.buttonColors(containerColor = AccentBlue),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Save, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Salvar", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = { onSaveAs(nameInput); onDismiss() },
                        modifier = Modifier.weight(1f),
                        border = BorderStroke(1.dp, PanelBorder)
                    ) { Text("Salvar como", color = TextPrimary, fontSize = 11.sp) }
                    OutlinedButton(
                        onClick = { onNew(nameInput); onDismiss() },
                        border = BorderStroke(1.dp, PanelBorder)
                    ) { Text("Novo", color = TextPrimary, fontSize = 12.sp) }
                }

                HorizontalDivider(color = PanelDivider, modifier = Modifier.padding(vertical = 10.dp))
                if (projects.isEmpty()) {
                    Text("Nenhum projeto salvo ainda.", color = TextMuted, fontSize = 12.sp, modifier = Modifier.padding(12.dp))
                } else {
                    projects.forEach { p ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(PanelSurfaceElevated)
                                .clickable { onOpen(p.id); onDismiss() }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(p.name, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                Text(
                                    "${p.objectCount} obj • ${p.triangleCount} tris • ${fmt.format(Date(p.updatedAtMs))}",
                                    color = TextMuted, fontSize = 10.sp
                                )
                            }
                            IconButton(onClick = { onDuplicate(p.id) }) {
                                Icon(Icons.Default.ContentCopy, "Duplicar", tint = TextSecondary, modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { onDelete(p.id) }) {
                                Icon(Icons.Default.Delete, "Excluir", tint = Color(0xFFEF4444), modifier = Modifier.size(18.dp))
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
            shape = RoundedCornerShape(18.dp),
            color = PanelSurface,
            border = BorderStroke(1.dp, PanelBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp).verticalScroll(rememberScrollState())) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("Importar e Exportar", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "Fechar", tint = TextSecondary) }
                }
                Text(
                    "Cena atual: ${scene.objects.size} objetos • ${scene.totalPolygons()} triângulos • ${scene.totalVertices()} vértices",
                    color = TextSecondary, fontSize = 11.sp
                )
                Spacer(Modifier.height(10.dp))

                Button(
                    onClick = { onDismiss(); onRequestImport() },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = PanelSurfaceElevated)
                ) {
                    Icon(Icons.Default.Upload, null, tint = AccentBlueBright, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Importar (.obj, .stl, .gltf, .glb, .f3d)", color = TextPrimary, fontSize = 12.sp)
                }

                HorizontalDivider(color = PanelDivider, modifier = Modifier.padding(vertical = 10.dp))
                Text("Opções de Exportação / Roblox Studio", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text("Escala: ${String.format(Locale.US, "%.2fx", scaleFactor)}", color = TextSecondary, fontSize = 11.sp)
                Slider(
                    value = scaleFactor, onValueChange = { scaleFactor = it }, valueRange = 0.1f..5.0f,
                    colors = SliderDefaults.colors(thumbColor = AccentBlueBright, activeTrackColor = AccentBlue)
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Otimizar malha (Roblox Studio)", color = TextPrimary, fontSize = 12.sp)
                    Switch(checked = robloxOptimize, onCheckedChange = { robloxOptimize = it })
                }
                Spacer(Modifier.height(8.dp))

                ExportFormat.entries.forEach { fmt ->
                    OutlinedButton(
                        onClick = { onDismiss(); onRequestExport(fmt, scaleFactor, robloxOptimize && fmt == ExportFormat.GLB) },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        border = BorderStroke(1.dp, PanelBorder)
                    ) {
                        Icon(Icons.Default.Download, null, tint = AccentBlueBright, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Exportar ${fmt.label}", color = TextPrimary, fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Nota: FBX não está incluído sem SDK nativo licenciado. Use GLB para importar diretamente no Roblox Studio com materiais e escala preservados.",
                    color = TextMuted, fontSize = 10.sp
                )
            }
        }
    }
}

@Composable
fun SettingsDialog(
    settings: EditorSettings,
    onUpdate: ((EditorSettings) -> EditorSettings) -> Unit,
    onOpenMcp: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = PanelSurface,
            border = BorderStroke(1.dp, PanelBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp).verticalScroll(rememberScrollState())) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Settings, null, tint = AccentBlueBright)
                    Spacer(Modifier.width(8.dp))
                    Text("Configurações & Desempenho", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "Fechar", tint = TextSecondary) }
                }
                Text("Qualidade Gráfica", color = TextSecondary, fontSize = 11.sp)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    GraphicsQuality.entries.forEach { q ->
                        val sel = settings.quality == q
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (sel) AccentBlue else PanelSurfaceElevated)
                                .clickable { onUpdate { it.copy(quality = q, maxSubdivisionLimit = q.maxSubdivision) } }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(q.name.take(5), color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("Navegação durante a escultura", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text("Órbita: ${(settings.sculptOrbitSensitivity * 100).toInt()}%", color = TextSecondary, fontSize = 10.sp)
                Slider(
                    value = settings.sculptOrbitSensitivity,
                    onValueChange = { v -> onUpdate { it.copy(sculptOrbitSensitivity = v) } },
                    valueRange = 0.2f..1f,
                    modifier = Modifier.fillMaxWidth().height(24.dp),
                    colors = SliderDefaults.colors(thumbColor = AccentBlueBright, activeTrackColor = AccentBlue)
                )
                Text("Deslocamento: ${(settings.sculptPanSensitivity * 100).toInt()}%", color = TextSecondary, fontSize = 10.sp)
                Slider(
                    value = settings.sculptPanSensitivity,
                    onValueChange = { v -> onUpdate { it.copy(sculptPanSensitivity = v) } },
                    valueRange = 0.2f..1f,
                    modifier = Modifier.fillMaxWidth().height(24.dp),
                    colors = SliderDefaults.colors(thumbColor = AccentBlueBright, activeTrackColor = AccentBlue)
                )
                Text("Zoom: ${(settings.sculptZoomSensitivity * 100).toInt()}%", color = TextSecondary, fontSize = 10.sp)
                Slider(
                    value = settings.sculptZoomSensitivity,
                    onValueChange = { v -> onUpdate { it.copy(sculptZoomSensitivity = v) } },
                    valueRange = 0.2f..1f,
                    modifier = Modifier.fillMaxWidth().height(24.dp),
                    colors = SliderDefaults.colors(thumbColor = AccentBlueBright, activeTrackColor = AccentBlue)
                )
                HorizontalDivider(color = PanelDivider, modifier = Modifier.padding(vertical = 8.dp))
                SettingToggle("Exibir grade 3D", settings.showGrid) { v -> onUpdate { it.copy(showGrid = v) } }
                SettingToggle("Exibir eixos X/Z", settings.showAxes) { v -> onUpdate { it.copy(showAxes = v) } }
                SettingToggle("Sombras suaves", settings.showShadows) { v -> onUpdate { it.copy(showShadows = v) } }
                SettingToggle("Modo wireframe", settings.showWireframe) { v -> onUpdate { it.copy(showWireframe = v) } }
                SettingToggle("Snap ao mover", settings.snapEnabled) { v -> onUpdate { it.copy(snapEnabled = v) } }
                SettingToggle("Edição proporcional", settings.proportionalEditing) { v -> onUpdate { it.copy(proportionalEditing = v) } }
                SettingToggle("Salvamento automático", settings.autoSaveEnabled) { v -> onUpdate { it.copy(autoSaveEnabled = v) } }
                HorizontalDivider(color = PanelDivider, modifier = Modifier.padding(vertical = 8.dp))
                Button(
                    onClick = { onDismiss(); onOpenMcp() },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentBlue),
                    modifier = Modifier.fillMaxWidth().testTag("settings_open_mcp_button")
                ) {
                    Icon(Icons.Default.Hub, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("MCP e Integrações de IA", fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun SettingToggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = TextPrimary, fontSize = 12.sp)
        Switch(checked = checked, onCheckedChange = onChange)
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
            shape = RoundedCornerShape(18.dp),
            color = PanelSurface,
            border = BorderStroke(1.dp, PanelBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.History, null, tint = AccentBlueBright)
                    Spacer(Modifier.width(8.dp))
                    Text("Histórico de Operações", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "Fechar", tint = TextSecondary) }
                }
                if (entries.isEmpty()) {
                    Text("Nenhuma operação registrada ainda.", color = TextMuted, fontSize = 12.sp, modifier = Modifier.padding(16.dp))
                } else {
                    Column(modifier = Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        entries.forEach { e ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(PanelSurfaceElevated)
                                    .clickable { onRestore(e); onDismiss() }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Restore, null, tint = AccentBlueBright, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(e.label, color = TextPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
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
    onOpenProjects: () -> Unit,
    onOpenImportExport: () -> Unit,
    onNavigate: (EditorScreen) -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenMcp: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = PanelSurface,
            border = BorderStroke(1.dp, PanelBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Forge3D Studio", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("Projeto: $projectName", color = TextSecondary, fontSize = 12.sp)
                HorizontalDivider(color = PanelDivider, modifier = Modifier.padding(vertical = 4.dp))

                MenuRow(Icons.Default.FolderOpen, "Projetos (.f3d)") { onDismiss(); onOpenProjects() }
                MenuRow(Icons.Default.Download, "Importar modelo 3D / Exportar (OBJ, STL, GLB)") { onDismiss(); onOpenImportExport() }
                MenuRow(Icons.Default.Movie, "Tela de Animação (Timeline)") { onDismiss(); onNavigate(EditorScreen.ANIMATION) }
                MenuRow(Icons.Default.ViewInAr, "Escultura Digital") { onDismiss(); onNavigate(EditorScreen.SCULPT) }
                MenuRow(Icons.Default.History, "Histórico de Undo / Redo") { onDismiss(); onOpenHistory() }
                MenuRow(Icons.Default.Hub, "MCP e Integrações de IA") { onDismiss(); onOpenMcp() }
                MenuRow(Icons.Default.Settings, "Configurações") { onDismiss(); onOpenSettings() }
            }
        }
    }
}

@Composable
private fun MenuRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(PanelSurfaceElevated)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = AccentBlueBright, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(label, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}
