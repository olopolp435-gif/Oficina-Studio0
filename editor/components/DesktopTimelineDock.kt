package com.example.editor.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.animation.InterpolationType
import com.example.animation.KeyframeProperty
import com.example.editor.EditorUiState
import com.example.editor.EditorViewModel
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentBlueBright
import com.example.ui.theme.BgDeep
import com.example.ui.theme.HeaderBg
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
import com.example.ui.theme.ToolbarBg

/**
 * Compact, resizable, collapsible Blender-style bottom Timeline dock for Desktop workspaces.
 * Reuses the real animation state and actions from [EditorViewModel].
 */
@Composable
fun DesktopTimelineDock(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    heightDp: Float,
    onHeightChange: (Float) -> Unit,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier
) {
    val anim = uiState.scene.animation
    val active = uiState.scene.activeObject
    val activeTrack = active?.let { anim.tracks[it.id] }
    val density = LocalDensity.current

    var selectedProperty by remember { mutableStateOf(KeyframeProperty.POSITION) }
    var selectedInterp by remember { mutableStateOf(InterpolationType.EASE_IN_OUT) }
    var propMenuOpen by remember { mutableStateOf(false) }
    var interpMenuOpen by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(ToolbarBg)
            .border(0.5.dp, PanelBorder)
    ) {
        // Horizontal drag handle to resize timeline height
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .background(BgDeep)
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        onHeightChange((heightDp - dragAmount.y / density.density).coerceIn(58f, 180f))
                    }
                }
                .testTag("desktop_timeline_resizer"),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .width(36.dp)
                    .height(2.dp)
                    .clip(RoundedCornerShape(1.dp))
                    .background(PanelBorderLight)
            )
        }

        // Compact 28dp transport & keyframe bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .background(HeaderBg)
                .border(0.5.dp, PanelBorder)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Left: label + property + keyframe actions
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(BlenderIcons.Film, null, tint = TextSecondary, modifier = Modifier.size(13.dp))
                Text(
                    "Linha do Tempo",
                    color = TextSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )

                VerticalDivider(modifier = Modifier.height(16.dp), color = PanelDivider)

                Box {
                    DockDropdownChip(selectedProperty.label, "dock_prop_dropdown") { propMenuOpen = true }
                    DropdownMenu(
                        expanded = propMenuOpen,
                        onDismissRequest = { propMenuOpen = false },
                        containerColor = PanelSurfaceElevated
                    ) {
                        KeyframeProperty.entries.forEach { prop ->
                            DropdownMenuItem(
                                text = { Text(prop.label, color = TextPrimary, fontSize = 11.sp) },
                                onClick = { propMenuOpen = false; selectedProperty = prop }
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .height(21.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(PanelSurfaceElevated)
                        .border(0.5.dp, PanelBorderLight, RoundedCornerShape(3.dp))
                        .clickable { viewModel.addKeyframe(selectedProperty, selectedInterp) }
                        .padding(horizontal = 7.dp)
                        .testTag("dock_add_keyframe"),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Inserir Chave", color = TextPrimary, fontSize = 9.sp, fontWeight = FontWeight.Medium)
                }

                BlenderBarIconButton(
                    icon = BlenderIcons.Trash,
                    contentDescription = "Remover keyframe no quadro atual",
                    size = 22.dp,
                    onClick = { viewModel.deleteKeyframesAtCurrentFrame(selectedProperty) },
                    testTag = "dock_delete_keyframe"
                )

                Box {
                    DockDropdownChip(selectedInterp.label, "dock_interp_dropdown") { interpMenuOpen = true }
                    DropdownMenu(
                        expanded = interpMenuOpen,
                        onDismissRequest = { interpMenuOpen = false },
                        containerColor = PanelSurfaceElevated
                    ) {
                        InterpolationType.entries.forEach { interp ->
                            DropdownMenuItem(
                                text = { Text(interp.label, color = TextPrimary, fontSize = 11.sp) },
                                onClick = { interpMenuOpen = false; selectedInterp = interp }
                            )
                        }
                    }
                }

                VerticalDivider(modifier = Modifier.height(16.dp), color = PanelDivider)

                // Playback controls
                BlenderBarIconButton(
                    BlenderIcons.SkipStart,
                    "Primeiro quadro",
                    { viewModel.setAnimationFrame(anim.startFrame) },
                    "dock_skip_start",
                    size = 22.dp
                )
                BlenderBarIconButton(
                    BlenderIcons.StepBack,
                    "Quadro anterior",
                    { viewModel.stepAnimationFrame(-1) },
                    "dock_step_back",
                    size = 22.dp
                )
                BlenderBarIconButton(
                    icon = if (anim.isPlaying) BlenderIcons.Pause else BlenderIcons.Play,
                    contentDescription = if (anim.isPlaying) "Pausar" else "Reproduzir",
                    active = anim.isPlaying,
                    size = 24.dp,
                    onClick = viewModel::togglePlayback,
                    testTag = "dock_play_pause"
                )
                BlenderBarIconButton(
                    BlenderIcons.StepForward,
                    "Próximo quadro",
                    { viewModel.stepAnimationFrame(1) },
                    "dock_step_forward",
                    size = 22.dp
                )
                BlenderBarIconButton(
                    BlenderIcons.SkipEnd,
                    "Último quadro",
                    { viewModel.setAnimationFrame(anim.endFrame) },
                    "dock_skip_end",
                    size = 22.dp
                )
                BlenderBarIconButton(
                    icon = BlenderIcons.Loop,
                    contentDescription = "Repetir em loop",
                    active = anim.loop,
                    size = 22.dp,
                    onClick = { viewModel.setAnimationLoop(!anim.loop) },
                    testTag = "dock_loop_toggle"
                )

                VerticalDivider(modifier = Modifier.height(16.dp), color = PanelDivider)

                DockFrameBadge("Q", "${anim.currentFrame}", AccentBlue)
                DockFrameBadge("FPS", "${anim.fps}", InputBg) {
                    val fpsList = listOf(12, 24, 30, 60)
                    val idx = fpsList.indexOfFirst { it > anim.fps }
                    viewModel.setAnimationFps(if (idx >= 0) fpsList[idx] else fpsList.first())
                }
                DockFrameBadge("Início", "${anim.startFrame}", InputBg) {
                    viewModel.setAnimationStartFrame(if (anim.startFrame == 1) 0 else 1)
                }
                DockFrameBadge("Fim", "${anim.endFrame}", InputBg) {
                    val presets = listOf(60, 120, 240, 300)
                    val idx = presets.indexOfFirst { it > anim.endFrame }
                    viewModel.setAnimationEndFrame(if (idx >= 0) presets[idx] else presets.first())
                }
            }

            Spacer(modifier = Modifier.width(4.dp))

            BlenderBarIconButton(
                icon = BlenderIcons.ChevronDown,
                contentDescription = "Ocultar linha do tempo",
                size = 22.dp,
                onClick = onCollapse,
                testTag = "dock_collapse_timeline"
            )
        }

        // Scrubber Ruler & Keyframe Track
        val trackAreaHeight = (heightDp - 33f).coerceAtLeast(28f).dp
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(trackAreaHeight)
                .background(InputBg)
                .padding(horizontal = 10.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val start = anim.startFrame
                val end = anim.endFrame.coerceAtLeast(start + 1)
                val span = (end - start).toFloat()
                val rulerY = 20f

                drawRect(color = PanelSurface, size = Size(w, rulerY))
                drawLine(PanelDivider, Offset(0f, rulerY), Offset(w, rulerY), 1f)

                val step = when {
                    span <= 60f -> 10
                    span <= 140f -> 20
                    else -> 40
                }
                val tickPaint = android.graphics.Paint().apply {
                    color = android.graphics.Color.rgb(168, 168, 168)
                    textSize = 16f
                    textAlign = android.graphics.Paint.Align.CENTER
                    isAntiAlias = true
                }
                var f = (start / step) * step
                while (f <= end) {
                    if (f >= start) {
                        val x = ((f - start) / span) * w
                        drawLine(Color(0xFF4D4D4D), Offset(x, rulerY - 6f), Offset(x, h), 1f)
                        drawContext.canvas.nativeCanvas.drawText("$f", x, 15f, tickPaint)
                    }
                    f += step
                }

                // Active object track line & keyframe diamonds
                val trackY = rulerY + ((h - rulerY) * 0.5f)
                drawLine(Color(0xFF383838), Offset(0f, trackY), Offset(w, trackY), 1.5f)
                activeTrack?.keyframes?.forEach { kf ->
                    val x = ((kf.frame - start) / span) * w
                    val isCurrent = kf.frame == anim.currentFrame
                    val col = if (isCurrent) AccentBlue else AccentBlueBright
                    val diamond = Path().apply {
                        moveTo(x, trackY - 6.5f)
                        lineTo(x + 6.5f, trackY)
                        lineTo(x, trackY + 6.5f)
                        lineTo(x - 6.5f, trackY)
                        close()
                    }
                    drawPath(diamond, color = col)
                }

                // Playhead line + badge
                val phX = ((anim.currentFrame - start) / span) * w
                drawLine(AccentBlueBright, Offset(phX, 0f), Offset(phX, h), 2f)
                drawRoundRect(
                    color = AccentBlue,
                    topLeft = Offset((phX - 16f).coerceIn(0f, (w - 32f).coerceAtLeast(0f)), 2f),
                    size = Size(32f, 16f),
                    cornerRadius = CornerRadius(3f, 3f)
                )
                val phPaint = android.graphics.Paint().apply {
                    color = android.graphics.Color.WHITE
                    textSize = 15f
                    textAlign = android.graphics.Paint.Align.CENTER
                    isFakeBoldText = true
                    isAntiAlias = true
                }
                val labelX = phX.coerceIn(16f, (w - 16f).coerceAtLeast(16f))
                drawContext.canvas.nativeCanvas.drawText("${anim.currentFrame}", labelX, 14f, phPaint)
            }

            // Invisible scrubber slider
            Slider(
                value = anim.currentFrame.toFloat(),
                onValueChange = { viewModel.setAnimationFrame(it.toInt()) },
                valueRange = anim.startFrame.toFloat()..anim.endFrame.coerceAtLeast(anim.startFrame + 1).toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = Color.Transparent,
                    activeTrackColor = Color.Transparent,
                    inactiveTrackColor = Color.Transparent
                ),
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("desktop_timeline_scrubber")
            )
        }
    }
}

@Composable
private fun DockDropdownChip(label: String, testTag: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .height(21.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(PanelSurfaceElevated)
            .border(0.5.dp, PanelBorderLight, RoundedCornerShape(3.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(label, color = TextPrimary, fontSize = 9.sp, maxLines = 1)
        Icon(BlenderIcons.ChevronDown, null, tint = TextSecondary, modifier = Modifier.size(10.dp))
    }
}

@Composable
private fun DockFrameBadge(label: String, value: String, bg: Color, onClick: (() -> Unit)? = null) {
    Row(
        modifier = Modifier
            .height(20.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(bg)
            .border(0.5.dp, PanelBorderLight, RoundedCornerShape(3.dp))
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(horizontal = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(label, color = if (bg == AccentBlue) Color.White.copy(alpha = 0.85f) else TextMuted, fontSize = 8.sp)
        Text(
            value,
            color = if (bg == AccentBlue) Color.White else TextPrimary,
            fontSize = 9.sp,
            fontFamily = JetBrainsMonoFamily,
            fontWeight = FontWeight.SemiBold
        )
    }
}
