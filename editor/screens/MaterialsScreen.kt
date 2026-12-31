package com.example.editor.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import com.example.materials.TextureGenerator
import com.example.render.Viewport3DSurface
import com.example.render.ViewportRenderSnapshot
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentBlueBright
import com.example.ui.theme.BgDeep
import com.example.ui.theme.InputBg
import com.example.ui.theme.InputBorder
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
import java.util.Locale

private val TextureColorSwatches = listOf(
    0xFF9BA7B8L, 0xFFF8FAFC, 0xFF4A4A4AL, 0xFF2B7FFFL,
    0xFF10B981L, 0xFFF59E0BL, 0xFFEF4444L, 0xFFEC4899L,
    0xFF8B5CF6L, 0xFF06B6D4L, 0xFFC78F72L, 0xFFE6B64CL
)

/**
 * Blender-style Texturing workspace (Texturização).
 * Left: Reusable Material & Texture list.
 * Center: Live 2D texture bitmap canvas / optional 3D viewport preview.
 * Right: Texture & PBR properties + zero-permission Photo Picker.
 */
@Composable
fun MaterialsScreen(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    onOpenMenu: () -> Unit = {},
    onOpenAddDialog: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenHome: () -> Unit = {}
) {
    BackHandler { viewModel.navigateTo(EditorScreen.LAYOUT) }
    val materials = uiState.scene.materials
    val activeMat = materials.firstOrNull { it.id == uiState.selectedMaterialId }
        ?: uiState.scene.activeObject?.let { uiState.scene.materialFor(it) }
        ?: materials.first()
    val isDesktopWorkspace = useDesktopWorkspace()
    var nameField by remember(activeMat.id) { mutableStateOf(activeMat.name) }
    var show3DPreview by remember { mutableStateOf(false) }
    var mobileTab by remember { mutableStateOf(1) } // 0=Biblioteca, 1=Prévia, 2=Propriedades

    val context = LocalContext.current
    val texBitmap = remember(activeMat.textureType, activeMat.customTextureUri) {
        if (activeMat.textureType == ProceduralTextureType.CUSTOM && !activeMat.customTextureUri.isNullOrBlank()) {
            try {
                val uri = Uri.parse(activeMat.customTextureUri)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                var sample = 1
                val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
                while (maxSide / sample > 512) sample *= 2
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            } catch (_: Exception) {
                null
            }
        } else {
            TextureGenerator.generate(activeMat.textureType, 512)
        }
    }

    // Zero-permission Android Photo Picker for custom texture maps
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            viewModel.setMaterialCustomTexture(activeMat.id, uri)
        }
    }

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
            activeScreen = EditorScreen.MATERIALS,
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

        // Contextual Texturing Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .background(ToolbarBg)
                .border(0.5.dp, PanelBorder)
                .padding(horizontal = 6.dp)
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(BlenderIcons.ImageIcon, null, tint = TextSecondary, modifier = Modifier.size(14.dp))
            Text("Texturização & Materiais", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)

            VerticalDivider(modifier = Modifier.height(18.dp), color = PanelDivider)

            TexToolbarButton(
                icon = BlenderIcons.Plus,
                label = "Novo Material",
                testTag = "create_material_button"
            ) { viewModel.createNewMaterial("Novo Material") }

            TexToolbarButton(
                icon = BlenderIcons.ImageIcon,
                label = "Carregar Imagem",
                testTag = "pick_texture_image_button"
            ) {
                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }

            TexToolbarButton(
                icon = if (show3DPreview) BlenderIcons.ImageIcon else BlenderIcons.ObjectMode,
                label = if (show3DPreview) "Vista 2D" else "Prévia 3D",
                active = show3DPreview,
                testTag = "toggle_texture_preview_mode"
            ) { show3DPreview = !show3DPreview }

            Spacer(Modifier.weight(1f))

            Text(
                "Ativo: ${uiState.scene.activeObject?.name ?: "Nenhum"}",
                color = TextSecondary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium
            )
        }

        // Responsive 3-column Desktop layout vs tabbed Mobile layout
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val isWide = isDesktopWorkspace

            val libraryPanel: @Composable (Modifier) -> Unit = { mod ->
                Column(
                    modifier = mod
                        .background(PanelSurface)
                        .border(0.5.dp, PanelBorder)
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text("Biblioteca de Materiais", color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    HorizontalDivider(color = PanelDivider)
                    Column(
                        modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        materials.forEach { mat ->
                            val sel = mat.id == activeMat.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(34.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (sel) AccentBlue else PanelSurfaceElevated.copy(alpha = 0.6f))
                                    .border(0.5.dp, if (sel) AccentBlueBright else Color.Transparent, RoundedCornerShape(4.dp))
                                    .clickable { viewModel.assignMaterialToActive(mat.id) }
                                    .padding(horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                MaterialSpherePreview(mat, Modifier.size(20.dp))
                                Text(
                                    mat.name,
                                    color = if (sel) Color.White else TextPrimary,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = PanelDivider)
                    Text("Mapas Procedurais", color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    ProceduralTextureType.entries.filter { it != ProceduralTextureType.CUSTOM }.forEach { tType ->
                        val sel = activeMat.textureType == tType
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(26.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(if (sel) AccentBlue.copy(alpha = 0.85f) else Color.Transparent)
                                .clickable { viewModel.updateMaterial(activeMat.id) { it.copy(textureType = tType) } }
                                .padding(horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                if (tType == ProceduralTextureType.NONE) BlenderIcons.MaterialGlobe else BlenderIcons.Grid,
                                null,
                                tint = if (sel) Color.White else TextMuted,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(tType.label, color = if (sel) Color.White else TextSecondary, fontSize = 10.sp, maxLines = 1)
                        }
                    }
                }
            }

            val centerCanvas: @Composable (Modifier) -> Unit = { mod ->
                Box(
                    modifier = mod
                        .background(InputBg)
                        .border(0.5.dp, PanelBorder),
                    contentAlignment = Alignment.Center
                ) {
                    if (show3DPreview) {
                        Viewport3DSurface(
                            snapshot = snapshot,
                            modifier = Modifier.fillMaxSize(),
                            onOrbit = viewModel::orbitCamera,
                            onPan = viewModel::panCamera,
                            onZoom = viewModel::zoomCamera,
                            onTap = viewModel::onViewportTap
                        )
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(if (isWide) 240.dp else 180.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color(activeMat.colorArgb))
                                    .border(1.dp, PanelBorderLight, RoundedCornerShape(4.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (texBitmap != null) {
                                    Image(
                                        bitmap = texBitmap.asImageBitmap(),
                                        contentDescription = "Prévia da textura",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Text(
                                        if (activeMat.textureType == ProceduralTextureType.CUSTOM) "Imagem Personalizada" else "Cor Sólida",
                                        color = TextPrimary.copy(alpha = 0.85f),
                                        fontSize = 11.sp,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(BgDeep.copy(alpha = 0.65f))
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                MaterialSpherePreview(activeMat, Modifier.size(44.dp))
                                Column {
                                    Text(activeMat.name, color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "Mapa: ${activeMat.textureType.label} • 512×512",
                                        color = TextMuted,
                                        fontSize = 9.sp,
                                        fontFamily = JetBrainsMonoFamily
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        if (show3DPreview) "Prévia 3D • Material" else "Canvas de Textura",
                        color = TextPrimary.copy(alpha = 0.8f),
                        fontSize = 10.sp,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(BgDeep.copy(alpha = 0.6f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            val propertiesPanel: @Composable (Modifier) -> Unit = { mod ->
                Column(
                    modifier = mod
                        .background(PanelSurface)
                        .border(0.5.dp, PanelBorder)
                        .verticalScroll(rememberScrollState())
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Propriedades da Textura", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    HorizontalDivider(color = PanelDivider)

                    OutlinedTextField(
                        value = nameField,
                        onValueChange = {
                            nameField = it
                            viewModel.updateMaterial(activeMat.id) { m -> m.copy(name = it) }
                        },
                        label = { Text("Nome", fontSize = 10.sp) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AccentBlueBright,
                            unfocusedBorderColor = InputBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedContainerColor = InputBg,
                            unfocusedContainerColor = InputBg
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text("Cor Base", color = TextSecondary, fontSize = 10.sp)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(TextureColorSwatches) { argb ->
                            val isSel = activeMat.colorArgb == argb
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(Color(argb))
                                    .border(if (isSel) 2.dp else 0.5.dp, if (isSel) Color.White else PanelBorderLight, CircleShape)
                                    .clickable { viewModel.updateMaterial(activeMat.id) { it.copy(colorArgb = argb) } }
                            )
                        }
                    }

                    HorizontalDivider(color = PanelDivider)

                    TexParamSlider("Rugosidade", activeMat.roughness, 0.04f..1f) { v ->
                        viewModel.updateMaterial(activeMat.id) { it.copy(roughness = v) }
                    }
                    TexParamSlider("Metalicidade", activeMat.metallic, 0f..1f) { v ->
                        viewModel.updateMaterial(activeMat.id) { it.copy(metallic = v) }
                    }
                    TexParamSlider("Opacidade", activeMat.opacity, 0.1f..1f) { v ->
                        viewModel.updateMaterial(activeMat.id) { it.copy(opacity = v) }
                    }
                    TexParamSlider("Emissão", activeMat.emissiveStrength, 0f..1.5f) { v ->
                        viewModel.updateMaterial(activeMat.id) { it.copy(emissiveStrength = v) }
                    }

                    HorizontalDivider(color = PanelDivider)
                    Text("Coordenadas UV", color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)

                    TexParamSlider("Escala UV", activeMat.uvScale.x, 0.25f..6f) { v ->
                        viewModel.updateMaterial(activeMat.id) { it.copy(uvScale = Vec2(v, v)) }
                    }
                    TexParamSlider("Deslocamento U", activeMat.uvOffset.x, -1f..1f) { v ->
                        viewModel.updateMaterial(activeMat.id) { it.copy(uvOffset = it.uvOffset.copy(x = v)) }
                    }
                    TexParamSlider("Deslocamento V", activeMat.uvOffset.y, -1f..1f) { v ->
                        viewModel.updateMaterial(activeMat.id) { it.copy(uvOffset = it.uvOffset.copy(y = v)) }
                    }

                    if (uiState.scene.activeObject != null) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = PanelSurfaceElevated,
                            border = BorderStroke(0.5.dp, PanelBorderLight),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(30.dp)
                                .clickable { viewModel.assignMaterialToActive(activeMat.id) }
                                .testTag("apply_material_to_object_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("Aplicar ao objeto", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            if (isWide) {
                Row(modifier = Modifier.fillMaxSize()) {
                    libraryPanel(Modifier.width(196.dp).fillMaxHeight())
                    centerCanvas(Modifier.weight(1f).fillMaxHeight())
                    propertiesPanel(Modifier.width(248.dp).fillMaxHeight())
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
                        listOf("Biblioteca", "Prévia", "Propriedades").forEachIndexed { idx, label ->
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
                    when (mobileTab) {
                        0 -> libraryPanel(Modifier.weight(1f).fillMaxWidth())
                        1 -> centerCanvas(Modifier.weight(1f).fillMaxWidth())
                        else -> propertiesPanel(Modifier.weight(1f).fillMaxWidth())
                    }
                }
            }
        }
    }
}

@Composable
private fun TexToolbarButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    testTag: String,
    active: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .height(25.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (active) AccentBlue else PanelSurfaceElevated)
            .border(0.5.dp, if (active) AccentBlueBright else PanelBorderLight, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, null, tint = if (active) Color.White else TextPrimary, modifier = Modifier.size(13.dp))
        Text(label, color = if (active) Color.White else TextPrimary, fontSize = 10.sp)
    }
}

@Composable
private fun TexParamSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = TextSecondary, fontSize = 10.sp)
            Text(String.format(Locale.US, "%.2f", value), color = TextPrimary, fontSize = 10.sp, fontFamily = JetBrainsMonoFamily)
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
            modifier = Modifier.height(22.dp)
        )
    }
}
