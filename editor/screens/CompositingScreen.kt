package com.example.editor.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import com.example.editor.components.ResponsiveToggleRow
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.EditMode
import com.example.core.EditorScreen
import com.example.core.TransformTool
import com.example.editor.CompositingConfig
import com.example.editor.EditorUiState
import com.example.editor.EditorViewModel
import com.example.editor.components.BlenderIcons
import com.example.editor.components.BlenderWorkspaceBar
import com.example.editor.components.useDesktopWorkspace
import com.example.render.InteractiveViewportGLView
import com.example.render.Viewport3DSurface
import com.example.render.ViewportRenderSnapshot
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentBlueBright
import com.example.ui.theme.BgDeep
import com.example.ui.theme.InputBg
import com.example.ui.theme.NodeHeaderBlue
import com.example.ui.theme.NodeHeaderGreen
import com.example.ui.theme.NodeHeaderOrange
import com.example.ui.theme.NodeHeaderRed
import com.example.ui.theme.PanelBorder
import com.example.ui.theme.PanelBorderLight
import com.example.ui.theme.PanelDivider
import com.example.ui.theme.PanelSurfaceElevated
import com.example.ui.theme.SocketYellow
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ToolbarBg
import kotlin.math.pow

/**
 * Builds an Android ColorFilter from CompositingConfig (exposure, contrast, saturation, RGB balance).
 */
fun buildCompositingColorFilter(cfg: CompositingConfig): ColorFilter? {
    if (!cfg.enabled) return null
    val exp = 2.0.pow(cfg.exposure.toDouble()).toFloat()
    val c = cfg.contrast
    val translate = (-0.5f * c + 0.5f) * 255f

    val satMatrix = ColorMatrix().apply { setToSaturation(cfg.saturation) }
    val toneValues = floatArrayOf(
        exp * c * cfg.colorBalanceR, 0f, 0f, 0f, translate,
        0f, exp * c * cfg.colorBalanceG, 0f, 0f, translate,
        0f, 0f, exp * c * cfg.colorBalanceB, 0f, translate,
        0f, 0f, 0f, 1f, 0f
    )
    val toneMatrix = ColorMatrix(toneValues)
    // Combine saturation and tone adjustments cleanly
    val combined = ColorMatrix(
        floatArrayOf(
            toneMatrix[0, 0] * satMatrix[0, 0] + toneMatrix[0, 1] * satMatrix[1, 0] + toneMatrix[0, 2] * satMatrix[2, 0],
            toneMatrix[0, 0] * satMatrix[0, 1] + toneMatrix[0, 1] * satMatrix[1, 1] + toneMatrix[0, 2] * satMatrix[2, 1],
            toneMatrix[0, 0] * satMatrix[0, 2] + toneMatrix[0, 1] * satMatrix[1, 2] + toneMatrix[0, 2] * satMatrix[2, 2],
            0f, translate,
            toneMatrix[1, 0] * satMatrix[0, 0] + toneMatrix[1, 1] * satMatrix[1, 0] + toneMatrix[1, 2] * satMatrix[2, 0],
            toneMatrix[1, 0] * satMatrix[0, 1] + toneMatrix[1, 1] * satMatrix[1, 1] + toneMatrix[1, 2] * satMatrix[2, 1],
            toneMatrix[1, 0] * satMatrix[0, 2] + toneMatrix[1, 1] * satMatrix[1, 2] + toneMatrix[1, 2] * satMatrix[2, 2],
            0f, translate,
            toneMatrix[2, 0] * satMatrix[0, 0] + toneMatrix[2, 1] * satMatrix[1, 0] + toneMatrix[2, 2] * satMatrix[2, 0],
            toneMatrix[2, 0] * satMatrix[0, 1] + toneMatrix[2, 1] * satMatrix[1, 1] + toneMatrix[2, 2] * satMatrix[2, 1],
            toneMatrix[2, 0] * satMatrix[0, 2] + toneMatrix[2, 1] * satMatrix[1, 2] + toneMatrix[2, 2] * satMatrix[2, 2],
            0f, translate,
            0f, 0f, 0f, 1f, 0f
        )
    )
    return ColorFilter.colorMatrix(combined)
}

@Composable
fun CompositingScreen(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    glViewRef: InteractiveViewportGLView? = null,
    onOpenMenu: () -> Unit = {},
    onOpenAddDialog: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenHome: () -> Unit = {}
) {
    BackHandler { viewModel.navigateTo(EditorScreen.LAYOUT) }

    val cfg = uiState.compositingConfig
    val density = LocalDensity.current
    val isDesktopWorkspace = useDesktopWorkspace()
    var localGlView by remember { mutableStateOf<InteractiveViewportGLView?>(null) }
    var mobileTab by remember { mutableStateOf(0) } // 0 = Nós, 1 = Saída

    var layersOffset by remember { mutableStateOf(Offset(14f, 44f)) }
    var balanceOffset by remember { mutableStateOf(Offset(175f, 18f)) }
    var toneOffset by remember { mutableStateOf(Offset(355f, 18f)) }
    var fxOffset by remember { mutableStateOf(Offset(540f, 32f)) }
    var outOffset by remember { mutableStateOf(Offset(720f, 54f)) }

    val colorFilter = remember(cfg) { buildCompositingColorFilter(cfg) }

    val snapshot = remember(uiState.scene, uiState.camera, uiState.settings, uiState.cursor3D) {
        ViewportRenderSnapshot(
            scene = uiState.scene,
            camera = uiState.camera,
            settings = uiState.settings.copy(showGrid = false, showAxes = false),
            tool = TransformTool.SELECT,
            editMode = EditMode.OBJECT,
            isSculptMode = true,
            cursor3D = uiState.cursor3D
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDeep)
    ) {
        BlenderWorkspaceBar(
            activeScreen = EditorScreen.COMPOSITING,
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

        // Contextual Compositing Toolbar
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
            Icon(BlenderIcons.Layers, null, tint = TextSecondary, modifier = Modifier.size(14.dp))
            Text("Compositor de Pós-Processamento", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)

            VerticalDivider(modifier = Modifier.height(18.dp), color = PanelDivider)

            ResponsiveToggleRow(
                label = "Ativar Nós",
                checked = cfg.enabled,
                onCheckedChange = { on -> viewModel.updateCompositingConfig { it.copy(enabled = on) } },
                labelColor = TextSecondary,
                labelFontSize = 10.sp,
                checkedColor = AccentBlue,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                spacedBy = 4.dp,
                toggleModifier = Modifier.height(22.dp)
            )

            VerticalDivider(modifier = Modifier.height(18.dp), color = PanelDivider)

            Surface(
                shape = RoundedCornerShape(4.dp),
                color = PanelSurfaceElevated,
                border = BorderStroke(0.5.dp, PanelBorderLight),
                modifier = Modifier
                    .height(24.dp)
                    .clickable {
                        val target = localGlView ?: glViewRef
                        if (target != null) {
                            target.renderer.requestFrameCapture { bmp -> viewModel.setRenderPreviewBitmap(bmp) }
                            target.requestRender()
                        }
                    }
                    .testTag("compositing_capture_button")
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 9.dp)) {
                    Text("Capturar Render", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                }
            }

            Surface(
                shape = RoundedCornerShape(4.dp),
                color = PanelSurfaceElevated,
                border = BorderStroke(0.5.dp, PanelBorderLight),
                modifier = Modifier
                    .height(24.dp)
                    .clickable { viewModel.updateCompositingConfig { CompositingConfig() } }
                    .testTag("compositing_reset_button")
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 9.dp)) {
                    Text("Reiniciar Filtros", color = TextPrimary, fontSize = 10.sp)
                }
            }
        }

        val previewPane: @Composable (Modifier) -> Unit = { mod ->
            Box(
                modifier = mod
                    .background(BgDeep)
                    .border(0.5.dp, PanelBorder),
                contentAlignment = Alignment.Center
            ) {
                val bmp = uiState.lastRenderBitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Prévia da composição",
                    contentScale = ContentScale.Fit,
                    colorFilter = colorFilter,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Viewport3DSurface(
                    snapshot = snapshot,
                    modifier = Modifier.fillMaxSize(),
                    onViewReady = { localGlView = it },
                    onOrbit = viewModel::orbitCamera,
                    onPan = viewModel::panCamera,
                    onZoom = viewModel::zoomCamera,
                    onTap = { _, _, _, _ -> }
                )
            }

            // Live Bloom glow overlay approximation
            if (cfg.enabled && cfg.bloom > 0.02f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(Color.White.copy(alpha = (cfg.bloom * 0.22f).coerceAtMost(0.3f)), Color.Transparent)
                            )
                        )
                )
            }

            // Live Vignette overlay
            if (cfg.enabled && cfg.vignette > 0.02f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colorStops = arrayOf(
                                    0.45f to Color.Transparent,
                                    1.0f to Color.Black.copy(alpha = (cfg.vignette * 0.78f).coerceIn(0f, 0.85f))
                                )
                            )
                        )
                )
            }

            Text(
                if (bmp != null) "Saída Composta (Filtros em Tempo Real)" else "Viewport ao Vivo — toque em \"Capturar Render\" para aplicar matriz de cor",
                color = TextPrimary.copy(alpha = 0.85f),
                fontSize = 10.sp,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(BgDeep.copy(alpha = 0.65f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
        }

        val nodePane: @Composable (Modifier) -> Unit = { mod ->
            Box(
                modifier = mod
                    .background(InputBg)
                    .horizontalScroll(rememberScrollState())
            ) {
                Box(modifier = Modifier.width(900.dp).fillMaxHeight()) {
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
                    fun drawNoodle(start: Offset, end: Offset) {
                        val dx = ((end.x - start.x).coerceAtLeast(48f)) * 0.5f
                        val p = Path().apply {
                            moveTo(start.x, start.y)
                            cubicTo(start.x + dx, start.y, end.x - dx, end.y, end.x, end.y)
                        }
                        drawPath(p, color = SocketYellow.copy(alpha = if (cfg.enabled) 0.9f else 0.3f), style = Stroke(width = 2.5f))
                    }

                    drawNoodle(Offset(dpPx(layersOffset.x + 140f), dpPx(layersOffset.y + 42f)), Offset(dpPx(balanceOffset.x), dpPx(balanceOffset.y + 42f)))
                    drawNoodle(Offset(dpPx(balanceOffset.x + 160f), dpPx(balanceOffset.y + 42f)), Offset(dpPx(toneOffset.x), dpPx(toneOffset.y + 42f)))
                    drawNoodle(Offset(dpPx(toneOffset.x + 165f), dpPx(toneOffset.y + 42f)), Offset(dpPx(fxOffset.x), dpPx(fxOffset.y + 42f)))
                    drawNoodle(Offset(dpPx(fxOffset.x + 160f), dpPx(fxOffset.y + 42f)), Offset(dpPx(outOffset.x), dpPx(outOffset.y + 42f)))
                }

                // Node 1: Camadas de Render
                ShaderNodeCard(
                    title = "Camadas de Render",
                    headerColor = NodeHeaderBlue,
                    widthDp = 140,
                    offsetDp = layersOffset,
                    onDrag = { layersOffset += it }
                ) {
                    NodeSocketRow(label = "Imagem", outSocket = SocketYellow)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${uiState.renderConfig.width}×${uiState.renderConfig.height}",
                        color = TextSecondary,
                        fontSize = 9.sp
                    )
                    Text(
                        if (uiState.lastRenderBitmap != null) "Quadro pronto" else "Aguardando captura",
                        color = TextMuted,
                        fontSize = 9.sp
                    )
                }

                // Node 2: Equilíbrio de Cor
                ShaderNodeCard(
                    title = "Equilíbrio de Cor",
                    headerColor = NodeHeaderOrange,
                    widthDp = 160,
                    offsetDp = balanceOffset,
                    onDrag = { balanceOffset += it }
                ) {
                    NodeSocketRow(label = "Imagem", inSocket = SocketYellow, outSocket = SocketYellow)
                    NodeCompactSlider("R", cfg.colorBalanceR, 0.4f..1.6f) { v ->
                        viewModel.updateCompositingConfig { it.copy(colorBalanceR = v) }
                    }
                    NodeCompactSlider("G", cfg.colorBalanceG, 0.4f..1.6f) { v ->
                        viewModel.updateCompositingConfig { it.copy(colorBalanceG = v) }
                    }
                    NodeCompactSlider("B", cfg.colorBalanceB, 0.4f..1.6f) { v ->
                        viewModel.updateCompositingConfig { it.copy(colorBalanceB = v) }
                    }
                }

                // Node 3: Exposição & Contraste
                ShaderNodeCard(
                    title = "Exposição / Contraste",
                    headerColor = NodeHeaderGreen,
                    widthDp = 165,
                    offsetDp = toneOffset,
                    onDrag = { toneOffset += it }
                ) {
                    NodeSocketRow(label = "Imagem", inSocket = SocketYellow, outSocket = SocketYellow)
                    NodeCompactSlider("Exposição", cfg.exposure, -1.5f..1.5f) { v ->
                        viewModel.updateCompositingConfig { it.copy(exposure = v) }
                    }
                    NodeCompactSlider("Contraste", cfg.contrast, 0.5f..1.8f) { v ->
                        viewModel.updateCompositingConfig { it.copy(contrast = v) }
                    }
                    NodeCompactSlider("Saturação", cfg.saturation, 0f..2f) { v ->
                        viewModel.updateCompositingConfig { it.copy(saturation = v) }
                    }
                }

                // Node 4: Bloom & Vinheta
                ShaderNodeCard(
                    title = "Efeitos (Bloom/Vinheta)",
                    headerColor = NodeHeaderOrange,
                    widthDp = 160,
                    offsetDp = fxOffset,
                    onDrag = { fxOffset += it }
                ) {
                    NodeSocketRow(label = "Imagem", inSocket = SocketYellow, outSocket = SocketYellow)
                    NodeCompactSlider("Bloom", cfg.bloom, 0f..1f) { v ->
                        viewModel.updateCompositingConfig { it.copy(bloom = v) }
                    }
                    NodeCompactSlider("Vinheta", cfg.vignette, 0f..1f) { v ->
                        viewModel.updateCompositingConfig { it.copy(vignette = v) }
                    }
                }

                // Node 5: Saída Composta
                ShaderNodeCard(
                    title = "Saída Composta",
                    headerColor = NodeHeaderRed,
                    widthDp = 148,
                    offsetDp = outOffset,
                    onDrag = { outOffset += it }
                ) {
                    NodeSocketRow(label = "Imagem", inSocket = SocketYellow)
                    Spacer(Modifier.height(4.dp))
                    Text("Formato: PNG", color = TextSecondary, fontSize = 9.sp)
                    Text(
                        if (cfg.enabled) "Composição ativa" else "Bypass ativo",
                        color = if (cfg.enabled) AccentBlueBright else TextMuted,
                        fontSize = 9.sp
                    )
                }
            }
        }
        }

        if (isDesktopWorkspace) {
            Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                previewPane(Modifier.weight(0.46f).fillMaxWidth())
                nodePane(Modifier.weight(0.54f).fillMaxWidth())
            }
        } else {
            Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(com.example.ui.theme.PanelSurface)
                        .border(0.5.dp, PanelBorder)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("Compositor (Nós)", "Saída Composta").forEachIndexed { idx, label ->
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
                    nodePane(Modifier.weight(1f).fillMaxWidth())
                } else {
                    previewPane(Modifier.weight(1f).fillMaxWidth())
                }
            }
        }
    }
}
