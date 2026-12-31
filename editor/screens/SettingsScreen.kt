package com.example.editor.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.EditorSettings
import com.example.core.GraphicsQuality
import com.example.core.MatcapPreset
import com.example.core.NavigationGestureMode
import com.example.core.ShadingMode
import com.example.core.TransformOrientation
import com.example.core.TransformPivot
import com.example.editor.EditorUiState
import com.example.editor.RenderConfig
import com.example.editor.components.BlenderIcons
import com.example.editor.components.ResponsiveToggleRow
import com.example.editor.components.useDesktopWorkspace
import com.example.sculpt.SculptSettings
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentBlueBright
import com.example.ui.theme.BgDeep
import com.example.ui.theme.HeaderBg
import com.example.ui.theme.InputBg
import com.example.ui.theme.InputBorder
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

enum class FullSettingsCategory(
    val label: String,
    val icon: ImageVector,
    val keywords: String
) {
    INTERFACE("Interface", BlenderIcons.Sliders, "painel barra esquerda outliner propriedades"),
    VIEWPORT("Viewport", BlenderIcons.Grid, "grade eixos cursor gizmo sombra wireframe sombreamento matcap orientacao pivo"),
    PERFORMANCE("Desempenho", BlenderIcons.Shield, "qualidade grafica subdivisao dyntopo voxel escultura"),
    RENDER("Renderização", BlenderIcons.RenderSettings, "resolucao 720p 1080p 4k qualidade sombra luz"),
    INPUT("Entrada", BlenderIcons.Keyboard, "gestos toque pressao snap proporcional raio"),
    FILES("Arquivos", BlenderIcons.FolderOpen, "salvamento automatico autosave intervalo projetos historico"),
    IMPORT_EXPORT("Importar / Exportar", BlenderIcons.Download, "obj stl glb gltf f3d importar exportar"),
    SYSTEM("Sistema", BlenderIcons.Info, "mcp cena estatisticas recuperar reiniciar")
}

/**
 * Blender Preferences-style full-screen Settings workspace.
 * Flat neutral-gray two-column layout with live search filtering and zero redundant filler.
 */
@Composable
fun SettingsScreen(
    uiState: EditorUiState,
    savedProjectsCount: Int,
    onBack: () -> Unit,
    onUpdateSettings: ((EditorSettings) -> EditorSettings) -> Unit,
    onUpdateSculpt: ((SculptSettings) -> SculptSettings) -> Unit,
    onUpdateRender: ((RenderConfig) -> RenderConfig) -> Unit,
    onToggleLeftRail: (Boolean) -> Unit,
    onToggleHierarchy: (Boolean) -> Unit,
    onToggleProperties: (Boolean) -> Unit,
    onOpenHome: () -> Unit,
    onOpenProjects: () -> Unit,
    onOpenHistory: () -> Unit,
    onRequestImport: () -> Unit,
    onOpenImportExport: () -> Unit,
    onOpenMcp: () -> Unit,
    onRecoverAutosave: () -> Unit,
    onResetDefaultScene: () -> Unit
) {
    BackHandler { onBack() }

    val isDesktop = useDesktopWorkspace()
    var activeCategory by remember { mutableStateOf(FullSettingsCategory.VIEWPORT) }
    var searchQuery by remember { mutableStateOf("") }

    val filteredCategories = remember(searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) FullSettingsCategory.entries
        else FullSettingsCategory.entries.filter {
            it.label.lowercase().contains(q) || it.keywords.contains(q)
        }
    }
    val shownCategory = if (activeCategory in filteredCategories) activeCategory else filteredCategories.firstOrNull() ?: activeCategory

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDeep)
    ) {
        // Flat Desktop Preferences Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .background(HeaderBg)
                .border(0.5.dp, PanelBorder)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(BlenderIcons.Settings, null, tint = TextSecondary, modifier = Modifier.size(15.dp))
            Text(
                text = "Preferências",
                color = TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )

            VerticalDivider(modifier = Modifier.height(18.dp), color = PanelDivider)

            // Functional Search Input
            Row(
                modifier = Modifier
                    .widthIn(min = 120.dp, max = 240.dp)
                    .weight(1f, fill = false)
                    .height(26.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(InputBg)
                    .border(0.75.dp, InputBorder, RoundedCornerShape(3.dp))
                    .padding(horizontal = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(BlenderIcons.Search, "Buscar", tint = TextMuted, modifier = Modifier.size(12.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (searchQuery.isEmpty()) {
                        Text("Buscar...", color = TextMuted, fontSize = 10.sp)
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        textStyle = TextStyle(color = TextPrimary, fontSize = 10.sp),
                        cursorBrush = SolidColor(AccentBlueBright),
                        modifier = Modifier.fillMaxWidth().testTag("settings_search_input")
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    Icon(
                        BlenderIcons.Close,
                        "Limpar busca",
                        tint = TextMuted,
                        modifier = Modifier.size(11.dp).clickable { searchQuery = "" }
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            Row(
                modifier = Modifier
                    .height(26.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(PanelSurfaceElevated)
                    .border(0.75.dp, PanelBorderLight, RoundedCornerShape(3.dp))
                    .clickable(onClick = onBack)
                    .padding(horizontal = 10.dp)
                    .testTag("settings_back_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(BlenderIcons.ArrowBack, "Voltar ao Editor", tint = TextPrimary, modifier = Modifier.size(13.dp))
                Text("Editor", color = TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Medium)
            }
        }

        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val useSidebar = isDesktop || maxWidth >= 680.dp

            if (useSidebar) {
                Row(modifier = Modifier.fillMaxSize()) {
                    // Flat left category list (Blender Preferences style)
                    Column(
                        modifier = Modifier
                            .width(196.dp)
                            .fillMaxHeight()
                            .background(Color(0xFF232323))
                            .border(0.5.dp, PanelBorder)
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        filteredCategories.forEach { cat ->
                            val selected = cat == shownCategory
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(30.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(if (selected) AccentBlue else Color.Transparent)
                                    .clickable { activeCategory = cat }
                                    .padding(horizontal = 10.dp)
                                    .testTag("full_settings_cat_${cat.name.lowercase()}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    cat.icon,
                                    null,
                                    tint = if (selected) Color.White else TextSecondary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    cat.label,
                                    color = if (selected) Color.White else TextPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // Flat right Preferences form pane
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(PanelSurface)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 24.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        PrefPaneTitle(shownCategory.label)
                        PrefCategoryBody(
                            category = shownCategory,
                            uiState = uiState,
                            savedProjectsCount = savedProjectsCount,
                            onUpdateSettings = onUpdateSettings,
                            onUpdateSculpt = onUpdateSculpt,
                            onUpdateRender = onUpdateRender,
                            onToggleLeftRail = onToggleLeftRail,
                            onToggleHierarchy = onToggleHierarchy,
                            onToggleProperties = onToggleProperties,
                            onOpenProjects = onOpenProjects,
                            onOpenHistory = onOpenHistory,
                            onRequestImport = onRequestImport,
                            onOpenImportExport = onOpenImportExport,
                            onOpenMcp = onOpenMcp,
                            onRecoverAutosave = onRecoverAutosave,
                            onResetDefaultScene = onResetDefaultScene
                        )
                    }
                }
            } else {
                // Narrow mobile stacked layout
                Column(modifier = Modifier.fillMaxSize().background(PanelSurface)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF232323))
                            .border(0.5.dp, PanelBorder)
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 6.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        filteredCategories.forEach { cat ->
                            val selected = cat == shownCategory
                            Row(
                                modifier = Modifier
                                    .height(30.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(if (selected) AccentBlue else PanelSurfaceElevated)
                                    .clickable { activeCategory = cat }
                                    .padding(horizontal = 10.dp)
                                    .testTag("full_settings_cat_${cat.name.lowercase()}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(cat.icon, null, tint = if (selected) Color.White else TextSecondary, modifier = Modifier.size(13.dp))
                                Text(cat.label, color = if (selected) Color.White else TextPrimary, fontSize = 10.sp, maxLines = 1)
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        PrefPaneTitle(shownCategory.label)
                        PrefCategoryBody(
                            category = shownCategory,
                            uiState = uiState,
                            savedProjectsCount = savedProjectsCount,
                            onUpdateSettings = onUpdateSettings,
                            onUpdateSculpt = onUpdateSculpt,
                            onUpdateRender = onUpdateRender,
                            onToggleLeftRail = onToggleLeftRail,
                            onToggleHierarchy = onToggleHierarchy,
                            onToggleProperties = onToggleProperties,
                            onOpenProjects = onOpenProjects,
                            onOpenHistory = onOpenHistory,
                            onRequestImport = onRequestImport,
                            onOpenImportExport = onOpenImportExport,
                            onOpenMcp = onOpenMcp,
                            onRecoverAutosave = onRecoverAutosave,
                            onResetDefaultScene = onResetDefaultScene
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PrefPaneTitle(title: String) {
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
        Text(title, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        HorizontalDivider(color = PanelDivider)
    }
}

@Composable
private fun PrefSection(title: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            title.uppercase(Locale.getDefault()),
            color = TextMuted,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.6.sp
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF282828))
                .border(0.5.dp, PanelBorder)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun PrefCategoryBody(
    category: FullSettingsCategory,
    uiState: EditorUiState,
    savedProjectsCount: Int,
    onUpdateSettings: ((EditorSettings) -> EditorSettings) -> Unit,
    onUpdateSculpt: ((SculptSettings) -> SculptSettings) -> Unit,
    onUpdateRender: ((RenderConfig) -> RenderConfig) -> Unit,
    onToggleLeftRail: (Boolean) -> Unit,
    onToggleHierarchy: (Boolean) -> Unit,
    onToggleProperties: (Boolean) -> Unit,
    onOpenProjects: () -> Unit,
    onOpenHistory: () -> Unit,
    onRequestImport: () -> Unit,
    onOpenImportExport: () -> Unit,
    onOpenMcp: () -> Unit,
    onRecoverAutosave: () -> Unit,
    onResetDefaultScene: () -> Unit
) {
    val s = uiState.settings
    val sc = uiState.sculptSettings
    val rc = uiState.renderConfig

    when (category) {
        FullSettingsCategory.INTERFACE -> {
            PrefSection("Exibição dos Painéis") {
                PrefToggle("Barra de ferramentas esquerda", uiState.showLeftToolRail, onToggleLeftRail)
                PrefToggle("Outliner (Hierarquia da cena)", uiState.showHierarchyPanel, onToggleHierarchy)
                PrefToggle("Painel de Propriedades", uiState.showPropertiesPanel, onToggleProperties)
            }
        }

        FullSettingsCategory.VIEWPORT -> {
            PrefSection("Sombreamento e MatCap") {
                PrefRow("Modo de sombreamento") {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        ShadingMode.entries.forEach { mode ->
                            PrefSegmentBtn(mode.label, s.shadingMode == mode) {
                                onUpdateSettings { it.copy(shadingMode = mode) }
                            }
                        }
                    }
                }
                PrefRow("Preset MatCap") {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        MatcapPreset.entries.forEach { preset ->
                            PrefSegmentBtn(preset.label, s.matcapPreset == preset) {
                                onUpdateSettings { it.copy(matcapPreset = preset, shadingMode = ShadingMode.MATCAP) }
                            }
                        }
                    }
                }
            }
            PrefSection("Sobreposições") {
                PrefToggle("Exibir sobreposições", s.showOverlays) { v -> onUpdateSettings { it.copy(showOverlays = v) } }
                PrefToggle("Grade 3D", s.showGrid) { v -> onUpdateSettings { it.copy(showGrid = v) } }
                PrefToggle("Eixos XYZ", s.showAxes) { v -> onUpdateSettings { it.copy(showAxes = v) } }
                PrefToggle("Cursor 3D", s.showCursor3D) { v -> onUpdateSettings { it.copy(showCursor3D = v) } }
                PrefToggle("Gizmo de transformação", s.showGizmo) { v -> onUpdateSettings { it.copy(showGizmo = v) } }
                PrefToggle("Sombras de contato", s.showShadows) { v -> onUpdateSettings { it.copy(showShadows = v) } }
                PrefToggle("Aramado (Wireframe)", s.showWireframe) { v -> onUpdateSettings { it.copy(showWireframe = v) } }
            }
            PrefSection("Transformação") {
                PrefRow("Orientação padrão") {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        TransformOrientation.entries.forEach { o ->
                            PrefSegmentBtn(o.label, s.transformOrientation == o) {
                                onUpdateSettings { it.copy(transformOrientation = o) }
                            }
                        }
                    }
                }
                PrefRow("Pivô padrão") {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        TransformPivot.entries.forEach { p ->
                            PrefSegmentBtn(p.label.substringBefore(" "), s.transformPivot == p) {
                                onUpdateSettings { it.copy(transformPivot = p) }
                            }
                        }
                    }
                }
            }
        }

        FullSettingsCategory.PERFORMANCE -> {
            PrefSection("Qualidade Gráfica") {
                PrefRow("Perfil") {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        GraphicsQuality.entries.forEach { q ->
                            PrefSegmentBtn(q.label.substringBefore(" "), s.quality == q) {
                                onUpdateSettings { it.copy(quality = q, maxSubdivisionLimit = q.maxSubdivision) }
                            }
                        }
                    }
                }
                PrefSlider("Limite máximo de subdivisão", "${s.maxSubdivisionLimit}", s.maxSubdivisionLimit.toFloat(), 1f..4f, steps = 2) { v ->
                    onUpdateSettings { it.copy(maxSubdivisionLimit = v.toInt()) }
                }
            }
            PrefSection("Escultura") {
                PrefToggle("Dynamic Topology (Dyntopo)", sc.dyntopoEnabled) { v -> onUpdateSculpt { it.copy(dyntopoEnabled = v) } }
                PrefSlider("Detalhe Dyntopo", String.format(Locale.US, "%.2f", sc.dyntopoDetail), sc.dyntopoDetail, 0.12f..0.55f) { v ->
                    onUpdateSculpt { it.copy(dyntopoDetail = v) }
                }
                PrefSlider("Tamanho do Voxel (Remesh)", String.format(Locale.US, "%.2f", sc.voxelSize), sc.voxelSize, 0.14f..0.45f) { v ->
                    onUpdateSculpt { it.copy(voxelSize = v) }
                }
            }
        }

        FullSettingsCategory.RENDER -> {
            PrefSection("Saída de Renderização") {
                PrefRow("Resolução") {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        listOf(
                            Triple("360p", 640, 360),
                            Triple("720p", 1280, 720),
                            Triple("1080p", 1920, 1080),
                            Triple("4K", 3840, 2160)
                        ).forEach { (lbl, w, h) ->
                            PrefSegmentBtn(lbl, rc.width == w && rc.height == h) {
                                onUpdateRender { it.copy(width = w, height = h) }
                            }
                        }
                    }
                }
                PrefRow("Qualidade") {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        listOf("Rascunho", "Média", "Alta").forEach { q ->
                            PrefSegmentBtn(q, rc.qualityLabel == q) {
                                onUpdateRender { it.copy(qualityLabel = q) }
                            }
                        }
                    }
                }
                PrefToggle("Incluir sombras no render", rc.includeShadows) { v -> onUpdateRender { it.copy(includeShadows = v) } }
                PrefToggle("Incluir iluminação da cena", rc.includeLighting) { v -> onUpdateRender { it.copy(includeLighting = v) } }
            }
        }

        FullSettingsCategory.INPUT -> {
            PrefSection("Navegação") {
                NavigationGestureMode.entries.forEach { mode ->
                    PrefRow(mode.label) {
                        PrefSegmentBtn(if (s.navigationMode == mode) "Ativo" else "Usar", s.navigationMode == mode) {
                            onUpdateSettings { it.copy(navigationMode = mode) }
                        }
                    }
                }
            }
            PrefSection("Precisão") {
                PrefToggle("Usar pressão do toque (escultura)", sc.useTouchPressure) { v -> onUpdateSculpt { it.copy(useTouchPressure = v) } }
                PrefToggle("Snap ao transformar", s.snapEnabled) { v -> onUpdateSettings { it.copy(snapEnabled = v) } }
                PrefRow("Incremento do Snap") {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        listOf(0.1f, 0.25f, 0.5f, 1.0f).forEach { step ->
                            PrefSegmentBtn("${step}m", s.snapStep == step) {
                                onUpdateSettings { it.copy(snapStep = step) }
                            }
                        }
                    }
                }
                PrefToggle("Edição proporcional", s.proportionalEditing) { v -> onUpdateSettings { it.copy(proportionalEditing = v) } }
                PrefSlider("Raio proporcional", String.format(Locale.US, "%.2f", s.proportionalRadius), s.proportionalRadius, 0.2f..4.0f) { v ->
                    onUpdateSettings { it.copy(proportionalRadius = v) }
                }
            }
        }

        FullSettingsCategory.FILES -> {
            PrefSection("Salvamento Automático") {
                PrefToggle("Ativar salvamento automático", s.autoSaveEnabled) { v -> onUpdateSettings { it.copy(autoSaveEnabled = v) } }
                PrefRow("Intervalo") {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        listOf(15, 30, 60, 120).forEach { sec ->
                            PrefSegmentBtn("${sec}s", s.autoSaveIntervalSec == sec) {
                                onUpdateSettings { it.copy(autoSaveIntervalSec = sec) }
                            }
                        }
                    }
                }
            }
            PrefSection("Acesso Rápido ($savedProjectsCount projetos salvos)") {
                PrefActionButton(BlenderIcons.FolderOpen, "Gerenciar Projetos (.f3d)", onOpenProjects)
                PrefActionButton(BlenderIcons.History, "Histórico de Operações", onOpenHistory)
            }
        }

        FullSettingsCategory.IMPORT_EXPORT -> {
            PrefSection("Arquivos 3D (.obj, .stl, .gltf, .glb, .f3d)") {
                PrefActionButton(BlenderIcons.Upload, "Importar arquivo agora", onRequestImport)
                PrefActionButton(BlenderIcons.Download, "Abrir painel de Importação / Exportação", onOpenImportExport)
            }
        }

        FullSettingsCategory.SYSTEM -> {
            PrefSection("Cena Atual") {
                PrefStatLine("Objetos", "${uiState.scene.objects.size}")
                PrefStatLine("Vértices", "${uiState.scene.totalVertices()}")
                PrefStatLine("Triângulos", "${uiState.scene.totalPolygons()}")
                PrefStatLine("Materiais", "${uiState.scene.materials.size}")
            }
            PrefSection("Ferramentas de Sistema") {
                PrefActionButton(BlenderIcons.Hub, "Integrações MCP", onOpenMcp)
                if (uiState.recoveryAvailable) {
                    PrefActionButton(BlenderIcons.Restore, "Restaurar salvamento automático", onRecoverAutosave)
                }
                PrefActionButton(BlenderIcons.Refresh, "Reiniciar para cena padrão (Cubo)", onResetDefaultScene)
            }
        }
    }
}

@Composable
private fun PrefRow(label: String, control: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 26.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            color = TextSecondary,
            fontSize = 11.sp,
            modifier = Modifier.padding(end = 12.dp)
        )
        control()
    }
}

@Composable
private fun PrefToggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    ResponsiveToggleRow(
        label = label,
        checked = checked,
        onCheckedChange = onChange,
        labelColor = TextPrimary,
        labelFontSize = 11.sp,
        checkedColor = AccentBlue,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun PrefSegmentBtn(label: String, active: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .height(24.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(if (active) AccentBlue else PanelSurfaceElevated)
            .border(0.5.dp, if (active) AccentBlueBright else PanelBorderLight, RoundedCornerShape(3.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (active) Color.White else TextPrimary,
            fontSize = 10.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1
        )
    }
}

@Composable
private fun PrefActionButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(30.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(PanelSurfaceElevated)
            .border(0.5.dp, PanelBorderLight, RoundedCornerShape(3.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(icon, null, tint = TextSecondary, modifier = Modifier.size(14.dp))
        Text(label, color = TextPrimary, fontSize = 11.sp, modifier = Modifier.weight(1f))
        Icon(BlenderIcons.ChevronRight, null, tint = TextMuted, modifier = Modifier.size(13.dp))
    }
}

@Composable
private fun PrefStatLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = TextSecondary, fontSize = 11.sp)
        Text(value, color = TextPrimary, fontSize = 11.sp, fontFamily = JetBrainsMonoFamily)
    }
}

@Composable
private fun PrefSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    onValueChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(label, color = TextSecondary, fontSize = 11.sp, modifier = Modifier.weight(1f))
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
            modifier = Modifier.width(150.dp).height(22.dp)
        )
        Text(valueText, color = TextPrimary, fontSize = 10.sp, fontFamily = JetBrainsMonoFamily, modifier = Modifier.width(34.dp))
    }
}
