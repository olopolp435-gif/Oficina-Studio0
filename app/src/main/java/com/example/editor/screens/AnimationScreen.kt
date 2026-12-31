package com.example.editor.screens

import androidx.compose.material3.OutlinedButton
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.animation.InterpolationType
import com.example.animation.KeyframeProperty
import com.example.core.EditMode
import com.example.core.EditorScreen
import com.example.core.TransformTool
import com.example.editor.EditorUiState
import com.example.editor.EditorViewModel
import com.example.render.Viewport3DSurface
import com.example.render.ViewportRenderSnapshot
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentBlueBright
import com.example.ui.theme.AxisGreen
import com.example.ui.theme.BgDeep
import com.example.ui.theme.PanelBorder
import com.example.ui.theme.PanelSurface
import com.example.ui.theme.PanelSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Independent Animation Studio screen — keeps timeline completely off the main modeling screen!
 */
@Composable
fun AnimationScreen(
    uiState: EditorUiState,
    viewModel: EditorViewModel
) {
    BackHandler { viewModel.navigateTo(EditorScreen.MODELING) }
    val anim = uiState.scene.animation
    val active = uiState.scene.activeObject
    var selectedProperty by remember { mutableStateOf(KeyframeProperty.POSITION) }
    var selectedInterp by remember { mutableStateOf(InterpolationType.EASE_IN_OUT) }

    val activeTrack = active?.let { anim.tracks[it.id] }
    val snapshot = remember(uiState.scene, uiState.camera, uiState.settings) {
        ViewportRenderSnapshot(
            scene = uiState.scene,
            camera = uiState.camera,
            settings = uiState.settings,
            tool = TransformTool.MOVE,
            editMode = EditMode.OBJECT,
            isSculptMode = false
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDeep)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Header
        Surface(shape = RoundedCornerShape(14.dp), color = PanelSurface, border = BorderStroke(1.dp, PanelBorder)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { viewModel.navigateTo(EditorScreen.MODELING) }, modifier = Modifier.testTag("anim_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar", tint = TextPrimary)
                }
                Text("Animação • Timeline Independente", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text("Objeto: ${active?.name ?: "Nenhum"}", color = TextSecondary, fontSize = 11.sp, modifier = Modifier.padding(end = 8.dp))
                Text("Q ${anim.currentFrame}/${anim.endFrame} • ${anim.fps} fps", color = AccentBlueBright, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(end = 10.dp))
            }
        }

        // Preview Viewport
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, PanelBorder, RoundedCornerShape(16.dp))
        ) {
            Viewport3DSurface(
                snapshot = snapshot,
                modifier = Modifier.fillMaxSize(),
                onOrbit = viewModel::orbitCamera,
                onPan = viewModel::panCamera,
                onZoom = viewModel::zoomCamera,
                onTap = viewModel::onViewportTap,
                onGizmoDragStart = viewModel::onGizmoDragStart,
                onGizmoDrag = viewModel::onGizmoDrag,
                onGizmoDragEnd = viewModel::onGizmoDragEnd
            )
        }

        // Timeline Controls & Keyframe Bar
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = PanelSurface,
            border = BorderStroke(1.dp, PanelBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.heightIn(max = 180.dp).verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = viewModel::togglePlayback,
                        colors = ButtonDefaults.buttonColors(containerColor = AccentBlue),
                        modifier = Modifier.testTag("anim_play_pause_button")
                    ) {
                        Icon(if (anim.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (anim.isPlaying) "Pausar" else "Reproduzir", fontSize = 12.sp)
                    }

                    // Property selector
                    KeyframeProperty.entries.forEach { prop ->
                        val sel = prop == selectedProperty
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (sel) AccentBlue else PanelSurfaceElevated)
                                .clickable { selectedProperty = prop }
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                        ) {
                            Text(prop.label, color = if (sel) Color.White else TextSecondary, fontSize = 11.sp)
                        }
                    }

                    Spacer(Modifier.weight(1f))

                    // Interpolation cycle chip
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(PanelSurfaceElevated)
                            .clickable {
                                val list = InterpolationType.entries
                                selectedInterp = list[(list.indexOf(selectedInterp) + 1) % list.size]
                            }
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Text(selectedInterp.label, color = TextPrimary, fontSize = 11.sp)
                    }

                    Button(
                        onClick = { viewModel.addKeyframe(selectedProperty, selectedInterp) },
                        colors = ButtonDefaults.buttonColors(containerColor = AxisGreen),
                        modifier = Modifier.testTag("add_keyframe_button")
                    ) {
                        Icon(Icons.Default.Add, null, tint = BgDeep, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Keyframe", color = BgDeep, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                // Roblox R6 dummy: add, pick a part, turn it and record the pose
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    val rig = uiState.scene.objects.filter { it.name.startsWith("R6 ") }
                    if (rig.isEmpty()) {
                        Button(onClick = viewModel::addRobloxRig) { Text("Adicionar boneco Roblox R6", fontSize = 11.sp) }
                    } else {
                        rig.forEach { part ->
                            OutlinedButton(onClick = { viewModel.selectObject(part.id) }) {
                                Text(
                                    part.name.removePrefix("R6 "), fontSize = 11.sp,
                                    color = if (part.id == active?.id) AccentBlueBright else TextSecondary
                                )
                            }
                        }
                        Button(onClick = { viewModel.recordRigPose(selectedInterp) }) { Text("Gravar pose", fontSize = 11.sp) }
                    }
                }
                if (active != null && active.name.startsWith("R6 ")) {
                    val r = active.transform.rotationDeg
                    listOf("X" to r.x, "Y" to r.y, "Z" to r.z).forEachIndexed { axis, (label, value) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Girar $label ${value.toInt()}°", color = TextSecondary, fontSize = 11.sp, modifier = Modifier.width(90.dp))
                            Slider(
                                value = value.coerceIn(-180f, 180f),
                                onValueChange = {
                                    viewModel.setActiveRotation(
                                        com.example.core.Vec3(if (axis == 0) it else r.x, if (axis == 1) it else r.y, if (axis == 2) it else r.z)
                                    )
                                },
                                valueRange = -180f..180f,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Visual Timeline with Keyframe Diamonds
                Box(modifier = Modifier.fillMaxWidth().height(42.dp)) {
                    Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
                        val w = size.width
                        val cy = size.height / 2f
                        drawLine(Color(0xFF4A4A4A), Offset(0f, cy), Offset(w, cy), strokeWidth = 4f)
                        activeTrack?.keyframes?.forEach { kf ->
                            val frac = kf.frame.toFloat() / anim.endFrame.coerceAtLeast(1)
                            val x = w * frac
                            val path = Path().apply {
                                moveTo(x, cy - 10f)
                                lineTo(x + 9f, cy)
                                lineTo(x, cy + 10f)
                                lineTo(x - 9f, cy)
                                close()
                            }
                            drawPath(path, color = if (kf.frame == anim.currentFrame) Color(0xFFFFB020) else AccentBlueBright)
                        }
                    }
                    Slider(
                        value = anim.currentFrame.toFloat(),
                        onValueChange = { viewModel.setAnimationFrame(it.toInt()) },
                        valueRange = anim.startFrame.toFloat()..anim.endFrame.toFloat(),
                        colors = SliderDefaults.colors(thumbColor = AccentBlueBright, activeTrackColor = Color.Transparent, inactiveTrackColor = Color.Transparent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Keyframe pills row with duplicate & delete
                if (activeTrack != null && activeTrack.keyframes.isNotEmpty() && active != null) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        activeTrack.keyframes.forEach { kf ->
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(PanelSurfaceElevated)
                                    .clickable { viewModel.setAnimationFrame(kf.frame) }
                                    .padding(start = 8.dp, end = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Q${kf.frame} ${kf.property.label.take(3)}", color = TextPrimary, fontSize = 10.sp)
                                IconButton(onClick = { viewModel.duplicateKeyframe(active.id, kf.id) }) {
                                    Icon(Icons.Default.ContentCopy, "Duplicar", tint = TextSecondary, modifier = Modifier.size(14.dp))
                                }
                                IconButton(onClick = { viewModel.deleteKeyframe(active.id, kf.id) }) {
                                    Icon(Icons.Default.Delete, "Excluir", tint = Color(0xFFEF4444), modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                    }
                } else {
                    Text(
                        "Sem keyframes para este objeto. Mova o objeto, escolha o quadro e toque em + Keyframe.",
                        color = TextMuted, fontSize = 11.sp
                    )
                }
            }
        }
    }
}
