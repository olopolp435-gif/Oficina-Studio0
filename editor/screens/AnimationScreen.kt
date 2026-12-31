package com.example.editor.screens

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
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.animation.InterpolationType
import com.example.animation.Keyframe
import com.example.animation.KeyframeProperty
import com.example.core.EditMode
import com.example.core.EditorScreen
import com.example.core.TransformTool
import com.example.core.Vec3
import com.example.editor.EditorUiState
import com.example.editor.EditorViewModel
import com.example.editor.components.AxisOrientationGizmo
import com.example.editor.components.BlenderBarIconButton
import com.example.editor.components.BlenderIcons
import com.example.editor.components.BlenderWorkspaceBar
import com.example.editor.components.useDesktopWorkspace
import com.example.render.Viewport3DSurface
import com.example.render.ViewportRenderSnapshot
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentBlueBright
import com.example.ui.theme.AxisBlue
import com.example.ui.theme.AxisGreen
import com.example.ui.theme.AxisRed
import com.example.ui.theme.BgDeep
import com.example.ui.theme.HeaderBg
import com.example.ui.theme.InputBg
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.PanelBorder
import com.example.ui.theme.PanelBorderLight
import com.example.ui.theme.PanelDivider
import com.example.ui.theme.PanelSurface
import com.example.ui.theme.PanelSurfaceElevated
import com.example.ui.theme.SelectionOrange
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ToolbarBg

/**
 * Blender-style Animation Workspace (Animação).
 * This is the ONLY workspace that displays the timeline, playback controls,
 * keyframe diamonds, and Graph/Curve Editor.
 */
@Composable
fun AnimationScreen(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    onOpenMenu: () -> Unit = {},
    onOpenAddDialog: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenHome: () -> Unit = {}
) {
    BackHandler { viewModel.navigateTo(EditorScreen.LAYOUT) }
    val anim = uiState.scene.animation
    val active = uiState.scene.activeObject
    val isDesktopWorkspace = useDesktopWorkspace()
    var selectedProperty by remember { mutableStateOf(KeyframeProperty.POSITION) }
    var selectedInterp by remember { mutableStateOf(InterpolationType.EASE_IN_OUT) }
    var showGraphEditor by remember { mutableStateOf(false) }
    var showRigControls by remember { mutableStateOf(false) }
    var timelineCollapsed by remember { mutableStateOf(false) }
    var interpMenuOpen by remember { mutableStateOf(false) }
    var propMenuOpen by remember { mutableStateOf(false) }
    var showX by remember { mutableStateOf(true) }
    var showY by remember { mutableStateOf(true) }
    var showZ by remember { mutableStateOf(true) }

    val activeTrack = active?.let { anim.tracks[it.id] }
    val rig = remember(uiState.scene.objects) {
        uiState.scene.objects.filter { it.name.startsWith("R6 ") }
    }

    val snapshot = remember(uiState.scene, uiState.camera, uiState.settings, uiState.cursor3D) {
        ViewportRenderSnapshot(
            scene = uiState.scene,
            camera = uiState.camera,
            settings = uiState.settings,
            tool = TransformTool.MOVE,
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
            activeScreen = EditorScreen.ANIMATION,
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

        // Live Animation Viewport
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .border(0.5.dp, PanelBorder)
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

            Text(
                "Animação • Quadro ${anim.currentFrame} • ${active?.name ?: "Sem seleção"}",
                color = TextPrimary.copy(alpha = 0.85f),
                fontSize = 10.sp,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(BgDeep.copy(alpha = 0.6f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )

            AxisOrientationGizmo(
                camera = uiState.camera,
                onPresetSelected = viewModel::setCameraPreset,
                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
            )
        }

        // Optional collapsible Roblox R6 Rig bar (preserves existing feature cleanly)
        if (showRigControls) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PanelSurface)
                    .border(0.5.dp, PanelBorder)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Rig R6:", color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    if (rig.isEmpty()) {
                        AnimSmallChip("Adicionar boneco Roblox R6", PanelSurfaceElevated) { viewModel.addRobloxRig() }
                    } else {
                        rig.forEach { part ->
                            val isPartSel = part.id == active?.id
                            AnimSmallChip(
                                part.name.removePrefix("R6 "),
                                if (isPartSel) AccentBlue else PanelSurfaceElevated
                            ) { viewModel.selectObject(part.id) }
                        }
                        AnimSmallChip("Gravar pose", PanelSurfaceElevated) { viewModel.recordRigPose(selectedInterp) }
                    }
                }
                if (active != null && active.name.startsWith("R6 ")) {
                    val r = active.transform.rotationDeg
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf("X" to r.x, "Y" to r.y, "Z" to r.z).forEachIndexed { axis, (label, value) ->
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Text("$label ${value.toInt()}°", color = TextSecondary, fontSize = 9.sp, fontFamily = JetBrainsMonoFamily, modifier = Modifier.width(34.dp))
                                Slider(
                                    value = value.coerceIn(-180f, 180f),
                                    onValueChange = {
                                        viewModel.setActiveRotation(
                                            Vec3(if (axis == 0) it else r.x, if (axis == 1) it else r.y, if (axis == 2) it else r.z)
                                        )
                                    },
                                    valueRange = -180f..180f,
                                    colors = SliderDefaults.colors(thumbColor = TextPrimary, activeTrackColor = PanelBorderLight, inactiveTrackColor = InputBg),
                                    modifier = Modifier.height(18.dp).weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bottom Blender-style Timeline / Graph Editor panel
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(ToolbarBg)
                .border(0.5.dp, PanelBorder)
        ) {
            // Transport & Keyframe Header Bar (matching Blender reference layout)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(32.dp)
                    .background(HeaderBg)
                    .border(0.5.dp, PanelBorder)
                    .padding(horizontal = 6.dp)
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                // Property dropdown ("Inserir Chave")
                Box {
                    AnimDropdownBtn(
                        label = selectedProperty.label,
                        onClick = { propMenuOpen = true },
                        testTag = "anim_property_dropdown"
                    )
                    DropdownMenu(expanded = propMenuOpen, onDismissRequest = { propMenuOpen = false }, containerColor = PanelSurfaceElevated) {
                        KeyframeProperty.entries.forEach { prop ->
                            DropdownMenuItem(
                                text = { Text(prop.label, color = TextPrimary, fontSize = 11.sp) },
                                onClick = { propMenuOpen = false; selectedProperty = prop }
                            )
                        }
                    }
                }

                // Insert Keyframe button (neutral gray action)
                AnimSmallChip("Inserir Chave", PanelSurfaceElevated, "add_keyframe_button") {
                    viewModel.addKeyframe(selectedProperty, selectedInterp)
                }

                // Delete Keyframe at current frame
                BlenderBarIconButton(
                    icon = BlenderIcons.Trash,
                    contentDescription = "Remover keyframe no quadro atual",
                    size = 24.dp,
                    onClick = { viewModel.deleteKeyframesAtCurrentFrame(selectedProperty) },
                    testTag = "delete_current_keyframe_button"
                )

                // Interpolation selector
                Box {
                    AnimDropdownBtn(
                        label = selectedInterp.label,
                        onClick = { interpMenuOpen = true },
                        testTag = "anim_interp_dropdown"
                    )
                    DropdownMenu(expanded = interpMenuOpen, onDismissRequest = { interpMenuOpen = false }, containerColor = PanelSurfaceElevated) {
                        InterpolationType.entries.forEach { interp ->
                            DropdownMenuItem(
                                text = { Text(interp.label, color = TextPrimary, fontSize = 11.sp) },
                                onClick = { interpMenuOpen = false; selectedInterp = interp }
                            )
                        }
                    }
                }

                // Toggle Graph/Curve Editor
                BlenderBarIconButton(
                    icon = BlenderIcons.CurveEditor,
                    contentDescription = "Editor de Curvas",
                    active = showGraphEditor,
                    size = 24.dp,
                    onClick = { showGraphEditor = !showGraphEditor },
                    testTag = "toggle_curve_editor_button"
                )

                // Toggle Roblox R6 Rig row
                AnimSmallChip(
                    "Rig R6",
                    if (showRigControls) AccentBlue else PanelSurfaceElevated,
                    "toggle_rig_controls_button"
                ) { showRigControls = !showRigControls }

                VerticalDivider(modifier = Modifier.height(18.dp), color = PanelDivider)

                // Transport buttons centered (SkipStart, StepBack, Play/Pause, StepForward, SkipEnd)
                BlenderBarIconButton(BlenderIcons.SkipStart, "Primeiro quadro", { viewModel.setAnimationFrame(anim.startFrame) }, "anim_skip_start", size = 24.dp)
                BlenderBarIconButton(BlenderIcons.StepBack, "Quadro anterior", { viewModel.stepAnimationFrame(-1) }, "anim_step_back", size = 24.dp)
                BlenderBarIconButton(
                    icon = if (anim.isPlaying) BlenderIcons.Pause else BlenderIcons.Play,
                    contentDescription = if (anim.isPlaying) "Pausar" else "Reproduzir",
                    active = anim.isPlaying,
                    size = 26.dp,
                    onClick = viewModel::togglePlayback,
                    testTag = "anim_play_pause_button"
                )
                BlenderBarIconButton(BlenderIcons.StepForward, "Próximo quadro", { viewModel.stepAnimationFrame(1) }, "anim_step_forward", size = 24.dp)
                BlenderBarIconButton(BlenderIcons.SkipEnd, "Último quadro", { viewModel.setAnimationFrame(anim.endFrame) }, "anim_skip_end", size = 24.dp)

                // Loop playback toggle (blue only when active)
                BlenderBarIconButton(
                    icon = BlenderIcons.Loop,
                    contentDescription = "Repetir em loop",
                    active = anim.loop,
                    size = 24.dp,
                    onClick = { viewModel.setAnimationLoop(!anim.loop) },
                    testTag = "anim_loop_toggle"
                )

                VerticalDivider(modifier = Modifier.height(18.dp), color = PanelDivider)

                // Right numeric frame range & FPS chips
                FramePill("Q", "${anim.currentFrame}", AccentBlue)
                FramePill("FPS", "${anim.fps}", InputBg) {
                    val fpsList = listOf(12, 24, 30, 60)
                    val idx = fpsList.indexOfFirst { it > anim.fps }
                    viewModel.setAnimationFps(if (idx >= 0) fpsList[idx] else fpsList.first())
                }
                FramePill("Início", "${anim.startFrame}", InputBg) {
                    val next = if (anim.startFrame == 1) 0 else 1
                    viewModel.setAnimationStartFrame(next)
                }
                FramePill("Fim", "${anim.endFrame}", InputBg) {
                    val presets = listOf(60, 120, 240, 300)
                    val idx = presets.indexOfFirst { it > anim.endFrame }
                    viewModel.setAnimationEndFrame(if (idx >= 0) presets[idx] else presets.first())
                }
                if (!isDesktopWorkspace) {
                    BlenderBarIconButton(
                        icon = if (timelineCollapsed) BlenderIcons.ChevronUp else BlenderIcons.ChevronDown,
                        contentDescription = if (timelineCollapsed) "Expandir timeline" else "Recolher timeline",
                        size = 24.dp,
                        onClick = { timelineCollapsed = !timelineCollapsed },
                        testTag = "timeline_collapse_button"
                    )
                }
            }

            if (timelineCollapsed && !isDesktopWorkspace) {
                // Collapsed on mobile to maximize 3D viewport when posing/orbiting
            } else if (showGraphEditor) {
                // Switchable Graph / Curve Editor
                Column(modifier = Modifier.fillMaxWidth().height(126.dp).background(InputBg)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(22.dp)
                            .background(PanelSurface)
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Editor de Curvas (${selectedProperty.label})", color = TextSecondary, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                        ChannelToggle("X", AxisRed, showX) { showX = !showX }
                        ChannelToggle("Y", AxisGreen, showY) { showY = !showY }
                        ChannelToggle("Z", AxisBlue, showZ) { showZ = !showZ }
                    }
                    HorizontalDivider(color = PanelDivider)
                    val kfs = activeTrack?.keyframes?.filter { it.property == selectedProperty }.orEmpty()
                    GraphCurveCanvas(
                        keyframes = kfs,
                        startFrame = anim.startFrame,
                        endFrame = anim.endFrame,
                        currentFrame = anim.currentFrame,
                        showX = showX,
                        showY = showY,
                        showZ = showZ,
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )
                }
            } else {
                // Blender-style Timeline Ruler with ticks, playhead badge & keyframe diamonds
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(74.dp)
                        .background(InputBg)
                        .padding(horizontal = 10.dp)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        val start = anim.startFrame
                        val end = anim.endFrame.coerceAtLeast(start + 1)
                        val span = (end - start).toFloat()
                        val rulerY = 22f

                        // Ruler background strip
                        drawRect(color = Color(0xFF262626), size = androidx.compose.ui.geometry.Size(w, rulerY))
                        drawLine(PanelDivider, Offset(0f, rulerY), Offset(w, rulerY), 1f)

                        // Ticks and frame labels
                        val step = when {
                            span <= 60f -> 10
                            span <= 140f -> 20
                            else -> 40
                        }
                        val paint = android.graphics.Paint().apply {
                            color = android.graphics.Color.rgb(179, 179, 179)
                            textSize = 18f
                            textAlign = android.graphics.Paint.Align.CENTER
                            isAntiAlias = true
                        }
                        var f = (start / step) * step
                        while (f <= end) {
                            if (f >= start) {
                                val x = ((f - start) / span) * w
                                drawLine(Color(0xFF555555), Offset(x, rulerY - 7f), Offset(x, h), 1f)
                                drawContext.canvas.nativeCanvas.drawText("$f", x, 16f, paint)
                            }
                            f += step
                        }

                        // Keyframe diamonds on track row
                        val trackY = 48f
                        drawLine(Color(0xFF3A3A3A), Offset(0f, trackY), Offset(w, trackY), 2f)
                        activeTrack?.keyframes?.forEach { kf ->
                            val x = ((kf.frame - start) / span) * w
                            val isCurrent = kf.frame == anim.currentFrame
                            val col = if (isCurrent) AccentBlue else AccentBlueBright
                            val diamond = Path().apply {
                                moveTo(x, trackY - 7f)
                                lineTo(x + 7f, trackY)
                                lineTo(x, trackY + 7f)
                                lineTo(x - 7f, trackY)
                                close()
                            }
                            drawPath(diamond, color = col)
                        }

                        // Current playhead line + blue pill
                        val phX = ((anim.currentFrame - start) / span) * w
                        drawLine(AccentBlueBright, Offset(phX, 0f), Offset(phX, h), 2.5f)
                        drawRoundRect(
                            color = AccentBlue,
                            topLeft = Offset((phX - 18f).coerceIn(0f, (w - 36f).coerceAtLeast(0f)), 2f),
                            size = androidx.compose.ui.geometry.Size(36f, 18f),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f, 4f)
                        )
                        val phPaint = android.graphics.Paint().apply {
                            color = android.graphics.Color.WHITE
                            textSize = 18f
                            textAlign = android.graphics.Paint.Align.CENTER
                            isFakeBoldText = true
                            isAntiAlias = true
                        }
                        val labelX = phX.coerceIn(18f, (w - 18f).coerceAtLeast(18f))
                        drawContext.canvas.nativeCanvas.drawText("${anim.currentFrame}", labelX, 16f, phPaint)
                    }

                    // Invisible scrubber slider for smooth touch dragging
                    Slider(
                        value = anim.currentFrame.toFloat(),
                        onValueChange = { viewModel.setAnimationFrame(it.toInt()) },
                        valueRange = anim.startFrame.toFloat()..anim.endFrame.coerceAtLeast(anim.startFrame + 1).toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.Transparent,
                            activeTrackColor = Color.Transparent,
                            inactiveTrackColor = Color.Transparent
                        ),
                        modifier = Modifier.fillMaxSize().testTag("timeline_scrubber")
                    )
                }
            }

            // Compact keyframe pills strip
            if (activeTrack != null && activeTrack.keyframes.isNotEmpty() && active != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(26.dp)
                        .background(PanelSurface)
                        .border(0.5.dp, PanelBorder)
                        .padding(horizontal = 6.dp)
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    activeTrack.keyframes.forEach { kf ->
                        val isCur = kf.frame == anim.currentFrame
                        Row(
                            modifier = Modifier
                                .height(20.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(if (isCur) AccentBlue else PanelSurfaceElevated)
                                .clickable { viewModel.setAnimationFrame(kf.frame) }
                                .padding(horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("Q${kf.frame} ${kf.property.label.take(3)}", color = Color.White, fontSize = 9.sp, fontFamily = JetBrainsMonoFamily)
                            Icon(
                                BlenderIcons.Copy,
                                "Duplicar",
                                tint = Color.White.copy(alpha = 0.8f),
                                modifier = Modifier.size(11.dp).clickable { viewModel.duplicateKeyframe(active.id, kf.id) }
                            )
                            Icon(
                                BlenderIcons.Close,
                                "Excluir",
                                tint = Color(0xFFFFB3B3),
                                modifier = Modifier.size(11.dp).clickable { viewModel.deleteKeyframe(active.id, kf.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GraphCurveCanvas(
    keyframes: List<Keyframe>,
    startFrame: Int,
    endFrame: Int,
    currentFrame: Int,
    showX: Boolean,
    showY: Boolean,
    showZ: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
        val w = size.width
        val h = size.height
        val midY = h / 2f
        val span = (endFrame - startFrame).coerceAtLeast(1).toFloat()

        // Horizontal reference lines
        drawLine(Color(0xFF333333), Offset(0f, midY), Offset(w, midY), 1f)
        drawLine(Color(0xFF2B2B2B), Offset(0f, h * 0.25f), Offset(w, h * 0.25f), 1f)
        drawLine(Color(0xFF2B2B2B), Offset(0f, h * 0.75f), Offset(w, h * 0.75f), 1f)

        // Playhead
        val phX = ((currentFrame - startFrame) / span) * w
        drawLine(AccentBlueBright, Offset(phX, 0f), Offset(phX, h), 2f)

        if (keyframes.isEmpty()) return@Canvas
        val sorted = keyframes.sortedBy { it.frame }
        val maxAbs = sorted.flatMap { listOf(kotlin.math.abs(it.value.x), kotlin.math.abs(it.value.y), kotlin.math.abs(it.value.z)) }
            .maxOrNull()?.coerceAtLeast(1f) ?: 1f

        fun drawChannel(color: Color, selector: (Vec3) -> Float) {
            val pts = sorted.map { kf ->
                val x = ((kf.frame - startFrame) / span) * w
                val v = (selector(kf.value) / maxAbs).coerceIn(-1f, 1f)
                val y = midY - v * (h * 0.4f)
                Offset(x, y)
            }
            if (pts.size >= 2) {
                val p = Path().apply {
                    moveTo(pts.first().x, pts.first().y)
                    for (i in 1 until pts.size) {
                        val prev = pts[i - 1]
                        val cur = pts[i]
                        val mx = (prev.x + cur.x) * 0.5f
                        cubicTo(mx, prev.y, mx, cur.y, cur.x, cur.y)
                    }
                }
                drawPath(p, color = color, style = Stroke(width = 2.2f))
            }
            pts.forEach { pt ->
                drawCircle(color = color, radius = 4f, center = pt)
            }
        }

        if (showX) drawChannel(AxisRed) { it.x }
        if (showY) drawChannel(AxisGreen) { it.y }
        if (showZ) drawChannel(AxisBlue) { it.z }
    }
}

@Composable
private fun AnimDropdownBtn(label: String, testTag: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .height(24.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(PanelSurfaceElevated)
            .border(0.5.dp, PanelBorderLight, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(label, color = TextPrimary, fontSize = 10.sp)
        Icon(BlenderIcons.ChevronDown, null, tint = TextSecondary, modifier = Modifier.size(11.dp))
    }
}

@Composable
private fun AnimSmallChip(label: String, bg: Color, testTag: String = "", onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .height(24.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .border(0.5.dp, PanelBorderLight, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp)
            .let { if (testTag.isNotEmpty()) it.testTag(testTag) else it },
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun FramePill(label: String, value: String, bg: Color, onClick: (() -> Unit)? = null) {
    Row(
        modifier = Modifier
            .height(22.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(bg)
            .border(0.5.dp, PanelBorderLight, RoundedCornerShape(3.dp))
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(label, color = Color.White.copy(alpha = 0.72f), fontSize = 9.sp)
        Text(value, color = Color.White, fontSize = 10.sp, fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ChannelToggle(label: String, color: Color, active: Boolean, onToggle: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(3.dp))
            .background(if (active) color.copy(alpha = 0.35f) else Color.Transparent)
            .border(0.5.dp, if (active) color else PanelBorderLight, RoundedCornerShape(3.dp))
            .clickable(onClick = onToggle)
            .padding(horizontal = 6.dp, vertical = 1.dp)
    ) {
        Text(label, color = if (active) color else TextMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }
}
