package com.example.editor.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.EditMode
import com.example.core.EditorScreen
import com.example.core.TransformTool
import com.example.editor.EditorUiState
import com.example.editor.EditorViewModel
import com.example.render.InteractiveViewportGLView
import com.example.render.Viewport3DSurface
import com.example.render.ViewportRenderSnapshot
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentBlueBright
import com.example.ui.theme.BgDeep
import com.example.ui.theme.PanelBorder
import com.example.ui.theme.PanelSurface
import com.example.ui.theme.PanelSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun RenderScreen(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    glViewRef: InteractiveViewportGLView?,
    onSaveRenderPng: () -> Unit
) {
    BackHandler { viewModel.navigateTo(EditorScreen.MODELING) }
    val cfg = uiState.renderConfig
    var localRenderView: InteractiveViewportGLView? = null

    val snapshot = ViewportRenderSnapshot(
        scene = uiState.scene,
        camera = uiState.camera,
        settings = uiState.settings.copy(
            showGrid = false,
            showAxes = false,
            showShadows = cfg.includeShadows,
            showWireframe = false
        ),
        tool = TransformTool.SELECT,
        editMode = EditMode.OBJECT,
        isSculptMode = true
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDeep)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(shape = RoundedCornerShape(14.dp), color = PanelSurface, border = BorderStroke(1.dp, PanelBorder)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { viewModel.navigateTo(EditorScreen.MODELING) }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar", tint = TextPrimary)
                }
                Icon(Icons.Default.Image, null, tint = AccentBlueBright, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Renderização da Cena", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Button(
                    onClick = {
                        val target = localRenderView ?: glViewRef
                        if (target != null) {
                            target.renderer.requestFrameCapture { bmp ->
                                viewModel.setRenderPreviewBitmap(bmp)
                            }
                            target.requestRender()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentBlue),
                    modifier = Modifier.testTag("render_capture_button")
                ) {
                    Icon(Icons.Default.CameraAlt, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Renderizar", fontSize = 12.sp)
                }
            }
        }

        Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // Left: Live Clean Render Preview or Captured Final Image
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.dp, PanelBorder, RoundedCornerShape(16.dp))
            ) {
                Viewport3DSurface(
                    snapshot = snapshot,
                    modifier = Modifier.fillMaxSize(),
                    onViewReady = { localRenderView = it },
                    onOrbit = viewModel::orbitCamera,
                    onPan = viewModel::panCamera,
                    onZoom = viewModel::zoomCamera,
                    onTap = { _, _, _, _ -> }
                )

                uiState.lastRenderBitmap?.let { bmp ->
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp)
                            .size(width = 160.dp, height = 96.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .border(2.dp, AccentBlueBright, RoundedCornerShape(10.dp))
                    ) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Último render",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            // Right: Render Settings Panel
            Surface(
                modifier = Modifier.width(230.dp).fillMaxHeight(),
                shape = RoundedCornerShape(16.dp),
                color = PanelSurface,
                border = BorderStroke(1.dp, PanelBorder)
            ) {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Saída & Qualidade", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)

                    Text("Resolução", color = TextSecondary, fontSize = 11.sp)
                    listOf(Triple("HD 720p", 1280, 720), Triple("Full HD 1080p", 1920, 1080), Triple("4K UHD", 3840, 2160)).forEach { (lbl, w, h) ->
                        val sel = cfg.width == w
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (sel) AccentBlue else PanelSurfaceElevated)
                                .clickable { viewModel.updateRenderConfig { it.copy(width = w, height = h) } }
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                        ) {
                            Text(lbl, color = if (sel) Color.White else TextPrimary, fontSize = 12.sp)
                        }
                    }

                    Text("Qualidade", color = TextSecondary, fontSize = 11.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("Rascunho", "Média", "Alta").forEach { q ->
                            val sel = cfg.qualityLabel == q
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (sel) AccentBlue else PanelSurfaceElevated)
                                    .clickable { viewModel.updateRenderConfig { it.copy(qualityLabel = q) } }
                                    .padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(q, color = TextPrimary, fontSize = 10.sp)
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Sombras", color = TextPrimary, fontSize = 12.sp)
                        Switch(checked = cfg.includeShadows, onCheckedChange = { c -> viewModel.updateRenderConfig { it.copy(includeShadows = c) } })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Iluminação", color = TextPrimary, fontSize = 12.sp)
                        Switch(checked = cfg.includeLighting, onCheckedChange = { c -> viewModel.updateRenderConfig { it.copy(includeLighting = c) } })
                    }

                    Spacer(Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = onSaveRenderPng,
                        enabled = uiState.lastRenderBitmap != null,
                        modifier = Modifier.fillMaxWidth().testTag("export_render_png_button"),
                        border = BorderStroke(1.dp, PanelBorder)
                    ) {
                        Icon(Icons.Default.Download, null, tint = if (uiState.lastRenderBitmap != null) AccentBlueBright else TextMuted, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Exportar PNG", color = if (uiState.lastRenderBitmap != null) TextPrimary else TextMuted, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}
