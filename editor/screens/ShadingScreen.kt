package com.example.editor.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.EditMode
import com.example.core.EditorScreen
import com.example.core.ShadingMode
import com.example.core.TransformTool
import com.example.core.Vec2
import com.example.editor.EditorUiState
import com.example.editor.EditorViewModel
import com.example.editor.components.BlenderIcons
import com.example.editor.components.BlenderWorkspaceBar
import com.example.editor.components.MaterialSpherePreview
import com.example.editor.components.useDesktopWorkspace
import com.example.materials.ProceduralTextureType
import com.example.render.Viewport3DSurface
import com.example.render.ViewportRenderSnapshot
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentBlueBright
import com.example.ui.theme.BgDeep
import com.example.ui.theme.InputBg
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NodeBg
import com.example.ui.theme.NodeHeaderGreen
import com.example.ui.theme.NodeHeaderOrange
import com.example.ui.theme.NodeHeaderPurple
import com.example.ui.theme.NodeHeaderRed
import com.example.ui.theme.PanelBorder
import com.example.ui.theme.PanelBorderLight
import com.example.ui.theme.PanelDivider
import com.example.ui.theme.PanelSurface
import com.example.ui.theme.PanelSurfaceElevated
import com.example.ui.theme.SelectionOrange
import com.example.ui.theme.SocketGray
import com.example.ui.theme.SocketGreen
import com.example.ui.theme.SocketPurple
import com.example.ui.theme.SocketYellow
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ToolbarBg
import java.util.Locale
import kotlin.math.roundToInt

private val ShaderColorSwatches = listOf(
    0xFF9BA7B8L, 0xFFE87D0DL, 0xFF4772B3L, 0xFF2ECC71L,
    0xFFE74C3CL, 0xFFE6B64CL, 0xFF9B59B6L, 0xFFFFFFFFL
)

/**
 * Blender-style Shading workspace (Sombreamento) with interactive Node Editor
 * wired directly to the active object's real MaterialData + live 3D preview.
 */
@Composable
fun ShadingScreen(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    onOpenMenu: () -> Unit = {},
    onOpenAddDialog: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenHome: () -> Unit = {}
) {
    BackHandler { viewModel.navigateTo(EditorScreen.LAYOUT) }

    val activeObj = uiState.scene.activeObject
    val activeMat = activeObj?.let { uiState.scene.materialFor(it) }
        ?: uiState.scene.materials.first()
    val isDesktopWorkspace = useDesktopWorkspace()
    var mobileTab by remember { mutableStateOf(0) } // 0 = Nós, 1 = Prévia 3D

    val density = LocalDensity.current
    var coordOffset by remember { mutableStateOf(Offset(14f, 64f)) }
    var texOffset by remember { mutableStateOf(Offset(195f, 24f)) }
    var bsdfOffset by remember { mutableStateOf(Offset(390f, 18f)) }
    var outOffset by remember { mutableStateOf(Offset(625f, 70f)) }

    val snapshot = remember(uiState.scene, uiState.camera, uiState.settings, uiState.cursor3D) {
        ViewportRenderSnapshot(
            scene = uiState.scene,
            camera = uiState.camera,
            settings = uiState.settings.copy(shadingMode = ShadingMode.MATERIAL),
            tool = TransformTool.SELECT,
            editMode = EditMode.OBJECT,
            isSculptMode = false,
            cursor3D = uiState.cursor3D
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDeep)
    ) {
        BlenderWorkspaceBar(
            activeScreen = EditorScreen.SHADING,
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

        // Contextual Shading Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .background(ToolbarBg)
                .border(0.5.dp, PanelBorder)
                .padding(horizontal = 6.dp)
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(BlenderIcons.NodeGraph, null, tint = TextSecondary, modifier = Modifier.size(14.dp))
            Text("Editor de Nós (Shader)", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)

            VerticalDivider(modifier = Modifier.height(18.dp), color = PanelDivider)

            // Active material selector strip
            uiState.scene.materials.forEach { mat ->
                val sel = mat.id == activeMat.id
                Row(
                    modifier = Modifier
                        .height(24.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (sel) AccentBlue else PanelSurfaceElevated)
                        .clickable { viewModel.assignMaterialToActive(mat.id) }
                        .padding(horizontal = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(Modifier.size(9.dp).clip(CircleShape).background(Color(mat.colorArgb)))
                    Text(mat.name, color = if (sel) Color.White else TextSecondary, fontSize = 10.sp)
                }
            }

            Spacer(Modifier.weight(1f))

            Surface(
                shape = RoundedCornerShape(4.dp),
                color = PanelSurfaceElevated,
                border = BorderStroke(0.5.dp, PanelBorderLight),
                modifier = Modifier
                    .height(24.dp)
                    .clickable {
                        coordOffset = Offset(14f, 64f)
                        texOffset = Offset(195f, 24f)
                        bsdfOffset = Offset(390f, 18f)
                        outOffset = Offset(625f, 70f)
                    }
                    .testTag("shading_reset_layout_button")
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                    Text("Organizar Nós", color = TextPrimary, fontSize = 10.sp)
                }
            }
        }

        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val previewHeight = if (maxHeight > 540.dp) 0.42f else 0.36f

            val previewPane: @Composable (Modifier) -> Unit = { mod ->
                Box(modifier = mod.border(0.5.dp, PanelBorder)) {
                    Viewport3DSurface(
                        snapshot = snapshot,
                        modifier = Modifier.fillMaxSize(),
                        onOrbit = viewModel::orbitCamera,
                        onPan = viewModel::panCamera,
                        onZoom = viewModel::zoomCamera,
                        onTap = viewModel::onViewportTap
                    )

                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = PanelSurface.copy(alpha = 0.88f),
                        border = BorderStroke(0.5.dp, PanelBorderLight),
                        modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MaterialSpherePreview(activeMat, Modifier.size(30.dp))
                            Column {
                                Text(activeMat.name, color = TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "Met ${String.format(Locale.US, "%.2f", activeMat.metallic)} • Rug ${String.format(Locale.US, "%.2f", activeMat.roughness)}",
                                    color = TextMuted,
                                    fontSize = 9.sp,
                                    fontFamily = JetBrainsMonoFamily
                                )
                            }
                        }
                    }
                }
            }

            val nodeGraphPane: @Composable (Modifier) -> Unit = { mod ->
                Box(
                    modifier = mod
                        .background(InputBg)
                        .horizontalScroll(rememberScrollState())
                ) {
                    Box(modifier = Modifier.width(820.dp).fillMaxHeight()) {
                        // Subtle technical dot/grid background + bezier noodle links
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val step = 28.dp.toPx()
                            var x = 0f
                            while (x < size.width) {
                                drawLine(Color(0xFF282828), Offset(x, 0f), Offset(x, size.height), 1f)
                                x += step
                            }
                            var y = 0f
                            while (y < size.height) {
                                drawLine(Color(0xFF282828), Offset(0f, y), Offset(size.width, y), 1f)
                                y += step
                            }

                            fun dpPx(v: Float) = v * density.density
                            fun drawNoodle(start: Offset, end: Offset, color: Color) {
                                val dx = ((end.x - start.x).coerceAtLeast(60f)) * 0.5f
                                val p = Path().apply {
                                    moveTo(start.x, start.y)
                                    cubicTo(start.x + dx, start.y, end.x - dx, end.y, end.x, end.y)
                                }
                                drawPath(p, color = color.copy(alpha = 0.92f), style = Stroke(width = 2.6f))
                            }

                            // Coordenadas -> Textura (Vector, purple)
                            drawNoodle(
                                Offset(dpPx(coordOffset.x + 150f), dpPx(coordOffset.y + 42f)),
                                Offset(dpPx(texOffset.x), dpPx(texOffset.y + 42f)),
                                SocketPurple
                            )
                            // Textura -> Principled BSDF (Cor Base, yellow)
                            drawNoodle(
                                Offset(dpPx(texOffset.x + 160f), dpPx(texOffset.y + 42f)),
                                Offset(dpPx(bsdfOffset.x), dpPx(bsdfOffset.y + 46f)),
                                SocketYellow
                            )
                            // Principled BSDF -> Saída de Material (Shader, green)
                            drawNoodle(
                                Offset(dpPx(bsdfOffset.x + 205f), dpPx(bsdfOffset.y + 38f)),
                                Offset(dpPx(outOffset.x), dpPx(outOffset.y + 40f)),
                                SocketGreen
                            )
                        }

                        // Node 1: Mapeamento / Coordenadas UV
                        ShaderNodeCard(
                            title = "Mapeamento UV",
                            headerColor = NodeHeaderPurple,
                            widthDp = 150,
                            offsetDp = coordOffset,
                            onDrag = { coordOffset += it }
                        ) {
                            NodeSocketRow(label = "Vetor", outSocket = SocketPurple)
                            Spacer(Modifier.height(4.dp))
                            NodeCompactSlider("Escala", activeMat.uvScale.x, 0.25f..6f) { v ->
                                viewModel.updateMaterial(activeMat.id) { it.copy(uvScale = Vec2(v, v)) }
                            }
                            NodeCompactSlider("Offset U", activeMat.uvOffset.x, -1f..1f) { v ->
                                viewModel.updateMaterial(activeMat.id) { it.copy(uvOffset = it.uvOffset.copy(x = v)) }
                            }
                        }

                        // Node 2: Textura de Imagem / Procedural
                        ShaderNodeCard(
                            title = "Textura",
                            headerColor = NodeHeaderOrange,
                            widthDp = 160,
                            offsetDp = texOffset,
                            onDrag = { texOffset += it }
                        ) {
                            NodeSocketRow(label = "Vetor", inSocket = SocketPurple, outSocket = SocketYellow)
                            Spacer(Modifier.height(4.dp))
                            Text("Tipo de Mapa", color = TextMuted, fontSize = 9.sp)
                            val types = ProceduralTextureType.entries.filter { it != ProceduralTextureType.CUSTOM }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                types.forEach { tType ->
                                    val sel = activeMat.textureType == tType
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(if (sel) AccentBlue else InputBg)
                                            .clickable { viewModel.updateMaterial(activeMat.id) { it.copy(textureType = tType) } }
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(tType.label, color = if (sel) Color.White else TextSecondary, fontSize = 9.sp, maxLines = 1)
                                    }
                                }
                            }
                        }

                        // Node 3: Principled BSDF
                        ShaderNodeCard(
                            title = "Principled BSDF",
                            headerColor = NodeHeaderGreen,
                            widthDp = 205,
                            offsetDp = bsdfOffset,
                            onDrag = { bsdfOffset += it }
                        ) {
                            NodeSocketRow(label = "BSDF", outSocket = SocketGreen)
                            NodeSocketRow(label = "Cor Base", inSocket = SocketYellow)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(vertical = 2.dp)) {
                                items(ShaderColorSwatches) { argb ->
                                    val isSel = activeMat.colorArgb == argb
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .background(Color(argb))
                                            .border(if (isSel) 1.5.dp else 0.5.dp, if (isSel) Color.White else PanelBorderLight, CircleShape)
                                            .clickable { viewModel.updateMaterial(activeMat.id) { it.copy(colorArgb = argb) } }
                                    )
                                }
                            }
                            NodeSocketRow(label = "Metalicidade", inSocket = SocketGray)
                            NodeCompactSlider("", activeMat.metallic, 0f..1f) { v ->
                                viewModel.updateMaterial(activeMat.id) { it.copy(metallic = v) }
                            }
                            NodeSocketRow(label = "Rugosidade", inSocket = SocketGray)
                            NodeCompactSlider("", activeMat.roughness, 0.04f..1f) { v ->
                                viewModel.updateMaterial(activeMat.id) { it.copy(roughness = v) }
                            }
                            NodeSocketRow(label = "Opacidade", inSocket = SocketGray)
                            NodeCompactSlider("", activeMat.opacity, 0.1f..1f) { v ->
                                viewModel.updateMaterial(activeMat.id) { it.copy(opacity = v) }
                            }
                            NodeSocketRow(label = "Emissão", inSocket = SocketYellow)
                            NodeCompactSlider("", activeMat.emissiveStrength, 0f..1.5f) { v ->
                                viewModel.updateMaterial(activeMat.id) { it.copy(emissiveStrength = v) }
                            }
                        }

                        // Node 4: Saída de Material
                        ShaderNodeCard(
                            title = "Saída de Material",
                            headerColor = NodeHeaderRed,
                            widthDp = 155,
                            offsetDp = outOffset,
                            onDrag = { outOffset += it }
                        ) {
                            NodeSocketRow(label = "Superfície", inSocket = SocketGreen)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Objeto: ${activeObj?.name ?: "Cena"}",
                                color = TextSecondary,
                                fontSize = 9.sp
                            )
                            Text(
                                "Material ativo conectado",
                                color = SocketGreen,
                                fontSize = 9.sp
                            )
                        }
                    }
                }
            }

            if (isDesktopWorkspace) {
                Column(modifier = Modifier.fillMaxSize()) {
                    previewPane(Modifier.weight(previewHeight).fillMaxWidth())
                    nodeGraphPane(Modifier.weight(1f - previewHeight).fillMaxWidth())
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(PanelSurface)
                            .border(0.5.dp, PanelBorder)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("Editor de Nós", "Prévia 3D").forEachIndexed { idx, label ->
                            val sel = mobileTab == idx
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(26.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (sel) AccentBlue else PanelSurfaceElevated)
                                    .border(0.5.dp, if (sel) AccentBlueBright else PanelBorderLight, RoundedCornerShape(4.dp))
                                    .clickable { mobileTab = idx },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(label, color = if (sel) Color.White else TextPrimary, fontSize = 10.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium)
                            }
                        }
                    }
                    if (mobileTab == 0) {
                        nodeGraphPane(Modifier.weight(1f).fillMaxWidth())
                    } else {
                        previewPane(Modifier.weight(1f).fillMaxWidth())
                    }
                }
            }
        }
    }
}

@Composable
fun ShaderNodeCard(
    title: String,
    headerColor: Color,
    widthDp: Int,
    offsetDp: Offset,
    onDrag: (Offset) -> Unit,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    Surface(
        shape = RoundedCornerShape(5.dp),
        color = NodeBg.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, PanelBorderLight),
        modifier = Modifier
            .offset {
                IntOffset(
                    (offsetDp.x * density.density).roundToInt(),
                    (offsetDp.y * density.density).roundToInt()
                )
            }
            .width(widthDp.dp)
            .pointerInput(title) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDrag(Offset(dragAmount.x / density.density, dragAmount.y / density.density))
                }
            }
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerColor)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(title, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            }
            Column(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                content()
            }
        }
    }
}

@Composable
fun NodeSocketRow(
    label: String,
    inSocket: Color? = null,
    outSocket: Color? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (inSocket != null) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(inSocket).border(0.5.dp, Color.Black, CircleShape))
            }
            if (inSocket != null || outSocket == null) {
                Text(label, color = TextPrimary, fontSize = 9.sp)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (outSocket != null && inSocket == null) {
                Text(label, color = TextPrimary, fontSize = 9.sp)
            }
            if (outSocket != null) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(outSocket).border(0.5.dp, Color.Black, CircleShape))
            }
        }
    }
}

@Composable
fun NodeCompactSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            if (label.isNotEmpty()) Text(label, color = TextMuted, fontSize = 9.sp)
            else Spacer(Modifier.width(1.dp))
            Text(String.format(Locale.US, "%.2f", value), color = TextPrimary, fontSize = 9.sp, fontFamily = JetBrainsMonoFamily)
        }
        Slider(
            value = value,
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
