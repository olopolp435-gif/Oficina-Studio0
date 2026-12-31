package com.example.editor.screens

import androidx.compose.material.icons.filled.Timeline
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Expand
import androidx.compose.material.icons.filled.Gradient
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.HorizontalRule
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LinearScale
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.example.render.Viewport3DSurface
import com.example.render.ViewportRenderSnapshot
import com.example.sculpt.SculptBrush
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentBlueBright
import com.example.ui.theme.BgDeep
import com.example.ui.theme.PanelBorder
import com.example.ui.theme.PanelSurface
import com.example.ui.theme.PanelSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale

private fun brushIcon(brush: SculptBrush): ImageVector = when (brush) {
    SculptBrush.DRAW -> Icons.Default.Draw
    SculptBrush.SMOOTH -> Icons.Default.BlurOn
    SculptBrush.GRAB -> Icons.Default.OpenWith
    SculptBrush.INFLATE -> Icons.Default.Expand
    SculptBrush.CLAY -> Icons.Default.Layers
    SculptBrush.CLAY_STRIPS -> Icons.Default.LinearScale
    SculptBrush.CREASE -> Icons.Default.Timeline
    SculptBrush.FLATTEN -> Icons.Default.HorizontalRule
    SculptBrush.PINCH -> Icons.Default.Compress
    SculptBrush.SCRAPE -> Icons.Default.RemoveCircleOutline
    SculptBrush.MASK -> Icons.Default.Gradient
    SculptBrush.TRIM -> Icons.Default.ContentCut
}

@Composable
fun SculptScreen(
    uiState: EditorUiState,
    viewModel: EditorViewModel
) {
    BackHandler { viewModel.navigateTo(EditorScreen.MODELING) }
    val sculpt = uiState.sculptSettings
    val activeMesh = uiState.scene.activeObject?.mesh

    var cursorX by remember { mutableFloatStateOf(0f) }
    var cursorY by remember { mutableFloatStateOf(0f) }
    var cursorActive by remember { mutableStateOf(false) }

    val snapshot = remember(uiState.scene, uiState.camera, uiState.settings) {
        ViewportRenderSnapshot(
            scene = uiState.scene,
            camera = uiState.camera,
            settings = uiState.settings,
            tool = TransformTool.SELECT,
            editMode = EditMode.OBJECT,
            isSculptMode = true
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDeep)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Compact Blender-style Sculpt Header Bar
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = PanelSurface,
            border = BorderStroke(1.dp, PanelBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { viewModel.navigateTo(EditorScreen.MODELING) },
                    modifier = Modifier.testTag("sculpt_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar", tint = TextPrimary)
                }
                Icon(Icons.Default.Brush, null, tint = AccentBlueBright, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    "Escultura",
                    color = TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )

                Spacer(Modifier.width(10.dp))

                // 1-tap Shading Mode Switcher (Clay / MatCap / Solid / Material)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(PanelSurfaceElevated)
                        .border(1.dp, PanelBorder, RoundedCornerShape(8.dp))
                        .padding(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    ShadingPill("Clay", uiState.settings.shadingMode == ShadingMode.CLAY, "shading_clay") {
                        viewModel.setShadingMode(ShadingMode.CLAY)
                    }
                    ShadingPill("MatCap", uiState.settings.shadingMode == ShadingMode.MATCAP, "shading_matcap") {
                        viewModel.setShadingMode(ShadingMode.MATCAP)
                    }
                    ShadingPill("Sólido", uiState.settings.shadingMode == ShadingMode.SOLID, "shading_solid") {
                        viewModel.setShadingMode(ShadingMode.SOLID)
                    }
                    ShadingPill("Mat.", uiState.settings.shadingMode == ShadingMode.MATERIAL, "shading_material") {
                        viewModel.setShadingMode(ShadingMode.MATERIAL)
                    }
                }

                Spacer(Modifier.weight(1f))

                Text(
                    activeMesh?.let { "${it.vertexCount}V • ${it.faceCount}F • ${it.triangleCount}T" } ?: "Sem malha",
                    color = TextSecondary,
                    fontSize = 10.sp,
                    maxLines = 1
                )

                IconButton(
                    onClick = viewModel::undo,
                    enabled = uiState.canUndo,
                    modifier = Modifier.testTag("sculpt_undo_button")
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Undo,
                        "Desfazer",
                        tint = if (uiState.canUndo) TextPrimary else TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = viewModel::redo,
                    enabled = uiState.canRedo,
                    modifier = Modifier.testTag("sculpt_redo_button")
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Redo,
                        "Refazer",
                        tint = if (uiState.canRedo) TextPrimary else TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Left Brush Rail (all 11 real Blender-style brushes)
            Surface(
                modifier = Modifier
                    .width(112.dp)
                    .fillMaxHeight(),
                shape = RoundedCornerShape(12.dp),
                color = PanelSurface,
                border = BorderStroke(1.dp, PanelBorder)
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(5.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        "Pincéis (11)",
                        color = TextMuted,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                    SculptBrush.entries.forEach { brush ->
                        val sel = sculpt.activeBrush == brush
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (sel) AccentBlue else PanelSurfaceElevated)
                                .clickable { viewModel.updateSculptSettings { it.copy(activeBrush = brush) } }
                                .padding(horizontal = 7.dp)
                                .testTag("brush_${brush.name.lowercase()}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                brushIcon(brush),
                                null,
                                tint = if (sel) Color.White else TextSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                brush.label,
                                color = if (sel) Color.White else TextPrimary,
                                fontSize = 10.sp,
                                fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Live Sculpting 3D Viewport with Brush Ring Overlay
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, PanelBorder, RoundedCornerShape(12.dp))
            ) {
                var cutFrom by remember { mutableStateOf<Offset?>(null) }
                Viewport3DSurface(
                    cutMode = sculpt.activeBrush == SculptBrush.TRIM,
                    snapshot = snapshot,
                    modifier = Modifier.fillMaxSize(),
                    // Sculpt navigation is intentionally slower than object manipulation.
                    // Sensitivity is adjustable in the global Settings dialog.
                    onOrbit = { dx, dy ->
                        val sensitivity = uiState.settings.sculptOrbitSensitivity.coerceIn(0.2f, 1f)
                        viewModel.orbitCamera(dx * sensitivity, dy * sensitivity)
                    },
                    onPan = { dx, dy ->
                        val sensitivity = uiState.settings.sculptPanSensitivity.coerceIn(0.2f, 1f)
                        viewModel.panCamera(dx * sensitivity, dy * sensitivity)
                    },
                    onZoom = { scaleFactor ->
                        val sensitivity = uiState.settings.sculptZoomSensitivity.coerceIn(0.2f, 1f)
                        viewModel.zoomCamera(1f + (scaleFactor - 1f) * sensitivity)
                    },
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
                        drawLine(Color(0xFFFF6B5E), from, Offset(cursorX, cursorY), strokeWidth = 5f)
                    }
                }

                // Translucent Blender-style brush cursor ring following the finger while sculpting
                if (cursorActive) {
                    val ringColor = when {
                        sculpt.activeBrush == SculptBrush.MASK -> Color(0xFF9C7AFF)
                        sculpt.invert -> Color(0xFFFF884D)
                        else -> AccentBlueBright
                    }
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val approxPx = (sculpt.radius * (size.minDimension * 0.22f) * (6.2f / uiState.camera.distance.coerceIn(1.5f, 20f)))
                            .coerceIn(24f, size.minDimension * 0.42f)
                        drawCircle(
                            color = ringColor.copy(alpha = 0.14f),
                            radius = approxPx,
                            center = Offset(cursorX, cursorY)
                        )
                        drawCircle(
                            color = ringColor.copy(alpha = 0.85f),
                            radius = approxPx,
                            center = Offset(cursorX, cursorY),
                            style = Stroke(width = 2.5f)
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = 0.85f),
                            radius = 3.5f,
                            center = Offset(cursorX, cursorY)
                        )
                    }
                }

                // Active brush badge top-left
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = PanelSurface.copy(alpha = 0.84f),
                    border = BorderStroke(1.dp, PanelBorder),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(7.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(brushIcon(sculpt.activeBrush), null, tint = AccentBlueBright, modifier = Modifier.size(13.dp))
                        Text(
                            sculpt.activeBrush.label + if (sculpt.invert) " (-)" else "",
                            color = TextPrimary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (sculpt.dyntopoEnabled) {
                            Text("• Dyntopo", color = Color(0xFF4ADE80), fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                // Busy overlay during Subdivision Surface / Voxel Remesh
                if (uiState.isBusy) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = PanelSurface.copy(alpha = 0.92f),
                        border = BorderStroke(1.dp, PanelBorder),
                        modifier = Modifier.align(Alignment.Center)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = AccentBlueBright)
                            Text("Processando malha...", color = TextPrimary, fontSize = 11.sp)
                        }
                    }
                }

                // Concise touch hint bar
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = PanelSurface.copy(alpha = 0.78f),
                    border = BorderStroke(1.dp, PanelBorder),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(6.dp)
                ) {
                    Text(
                        "Arraste no modelo: esculpir • Fundo: girar câmera • 2 dedos: pan/zoom",
                        color = TextSecondary,
                        fontSize = 9.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            // Right Sculpt Inspector Panel (MatCap presets, Brush params, Dyntopo, Remesh, Subsurf)
            Surface(
                modifier = Modifier
                    .width(214.dp)
                    .fillMaxHeight(),
                shape = RoundedCornerShape(12.dp),
                color = PanelSurface,
                border = BorderStroke(1.dp, PanelBorder)
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(9.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    // MatCap Swatch Selector (shown when MatCap mode active)
                    if (uiState.settings.shadingMode == ShadingMode.MATCAP) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Icon(Icons.Default.Palette, null, tint = AccentBlueBright, modifier = Modifier.size(13.dp))
                            Text("MatCap: ${uiState.settings.matcapPreset.label}", color = TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            MatcapPreset.entries.forEach { preset ->
                                val selected = uiState.settings.matcapPreset == preset
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.radialGradient(
                                                colors = listOf(
                                                    Color(preset.highlightHex),
                                                    Color(preset.baseHex),
                                                    Color(preset.shadowHex)
                                                ),
                                                center = Offset(10f, 10f),
                                                radius = 36f
                                            )
                                        )
                                        .border(
                                            width = if (selected) 2.5.dp else 1.dp,
                                            color = if (selected) AccentBlueBright else PanelBorder,
                                            shape = CircleShape
                                        )
                                        .clickable { viewModel.setMatcapPreset(preset) }
                                        .testTag("matcap_${preset.name.lowercase()}")
                                )
                            }
                        }
                        HorizontalDivider(color = PanelBorder, modifier = Modifier.padding(vertical = 2.dp))
                    }

                    Text("Pincel", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)

                    CompactSlider(
                        label = "Raio",
                        valueText = String.format(Locale.US, "%.2f", sculpt.radius),
                        value = sculpt.radius,
                        range = 0.10f..1.80f,
                        onValueChange = { v -> viewModel.updateSculptSettings { it.copy(radius = v) } }
                    )
                    CompactSlider(
                        label = "Intensidade",
                        valueText = "${(sculpt.strength * 100).toInt()}%",
                        value = sculpt.strength,
                        range = 0.05f..1.0f,
                        onValueChange = { v -> viewModel.updateSculptSettings { it.copy(strength = v) } }
                    )
                    CompactSlider(
                        label = "Suavidade",
                        valueText = "${(sculpt.smoothness * 100).toInt()}%",
                        value = sculpt.smoothness,
                        range = 0.10f..1.0f,
                        onValueChange = { v -> viewModel.updateSculptSettings { it.copy(smoothness = v) } }
                    )

                    CompactSwitchRow("Pressão do Toque", sculpt.useTouchPressure, "switch_pressure") { c ->
                        viewModel.updateSculptSettings { it.copy(useTouchPressure = c) }
                    }
                    CompactSwitchRow("Simetria X", sculpt.symmetryX, "switch_symmetry") { c ->
                        viewModel.updateSculptSettings { it.copy(symmetryX = c) }
                    }
                    CompactSwitchRow("Inverter (-)", sculpt.invert, "switch_invert") { c ->
                        viewModel.updateSculptSettings { it.copy(invert = c) }
                    }
                    CompactSwitchRow("Wireframe", uiState.settings.showWireframe, "switch_wireframe") { c ->
                        viewModel.updateSettings { it.copy(showWireframe = c) }
                    }

                    HorizontalDivider(color = PanelBorder, modifier = Modifier.padding(vertical = 2.dp))

                    // Dynamic Topology (Dyntopo)
                    CompactSwitchRow("Dynamic Topology", sculpt.dyntopoEnabled, "switch_dyntopo") { c ->
                        viewModel.updateSculptSettings { it.copy(dyntopoEnabled = c) }
                    }
                    if (sculpt.dyntopoEnabled) {
                        CompactSlider(
                            label = "Detalhe (aresta máx.)",
                            valueText = String.format(Locale.US, "%.2f", sculpt.dyntopoDetail),
                            value = sculpt.dyntopoDetail,
                            range = 0.12f..0.55f,
                            onValueChange = { v -> viewModel.updateSculptSettings { it.copy(dyntopoDetail = v) } }
                        )
                    }

                    HorizontalDivider(color = PanelBorder, modifier = Modifier.padding(vertical = 2.dp))

                    Text("Geometria & Topologia", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)

                    Button(
                        onClick = viewModel::subdivideSurfaceForSculpt,
                        enabled = !uiState.isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = AccentBlue),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                            .testTag("sculpt_subdivide_button")
                    ) {
                        Icon(Icons.Default.AutoFixHigh, null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Subdivision Surface", fontSize = 10.sp)
                    }

                    CompactSlider(
                        label = "Tamanho Voxel",
                        valueText = String.format(Locale.US, "%.2f", sculpt.voxelSize),
                        value = sculpt.voxelSize,
                        range = 0.14f..0.45f,
                        onValueChange = { v -> viewModel.updateSculptSettings { it.copy(voxelSize = v) } }
                    )

                    OutlinedButton(
                        onClick = viewModel::voxelRemeshActive,
                        enabled = !uiState.isBusy,
                        border = BorderStroke(1.dp, AccentBlue.copy(alpha = 0.7f)),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                            .testTag("sculpt_voxel_remesh_button")
                    ) {
                        Icon(Icons.Default.GridView, null, tint = AccentBlueBright, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Voxel Remesh", color = TextPrimary, fontSize = 10.sp)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        OutlinedButton(
                            onClick = viewModel::smoothActiveMesh,
                            enabled = !uiState.isBusy,
                            border = BorderStroke(1.dp, PanelBorder),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(32.dp)
                                .testTag("sculpt_smooth_mesh_button")
                        ) {
                            Icon(Icons.Default.AutoAwesome, null, tint = TextSecondary, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("Suavizar", color = TextPrimary, fontSize = 9.sp, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = viewModel::recalculateNormalsActive,
                            enabled = !uiState.isBusy,
                            border = BorderStroke(1.dp, PanelBorder),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(32.dp)
                                .testTag("sculpt_normals_button")
                        ) {
                            Icon(Icons.Default.ViewInAr, null, tint = TextSecondary, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("Normais", color = TextPrimary, fontSize = 9.sp, maxLines = 1)
                        }
                    }

                    OutlinedButton(
                        onClick = viewModel::clearSculptMask,
                        border = BorderStroke(1.dp, PanelBorder),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(32.dp)
                            .testTag("sculpt_clear_mask_button")
                    ) {
                        Icon(Icons.Default.Clear, null, tint = TextSecondary, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Limpar Máscara", color = TextPrimary, fontSize = 10.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun ShadingPill(
    label: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) AccentBlue else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (selected) Color.White else TextSecondary,
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun CompactSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = TextSecondary, fontSize = 9.sp)
            Text(valueText, color = TextPrimary, fontSize = 9.sp, fontWeight = FontWeight.Medium)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.height(22.dp),
            colors = SliderDefaults.colors(
                thumbColor = AccentBlueBright,
                activeTrackColor = AccentBlue,
                inactiveTrackColor = PanelSurfaceElevated
            )
        )
    }
}

@Composable
private fun CompactSwitchRow(
    label: String,
    checked: Boolean,
    tag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 28.dp)
            .testTag(tag)
    ) {
        Text(label, color = TextPrimary, fontSize = 10.sp)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = AccentBlue
            ),
            modifier = Modifier.height(24.dp)
        )
    }
}
