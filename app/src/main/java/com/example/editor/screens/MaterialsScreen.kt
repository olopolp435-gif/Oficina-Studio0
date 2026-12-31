package com.example.editor.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.EditorScreen
import com.example.core.Vec2
import com.example.editor.EditorUiState
import com.example.editor.EditorViewModel
import com.example.editor.components.MaterialSpherePreview
import com.example.materials.ProceduralTextureType
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentBlueBright
import com.example.ui.theme.BgDeep
import com.example.ui.theme.PanelBorder
import com.example.ui.theme.PanelSurface
import com.example.ui.theme.PanelSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale

private val ColorSwatches = listOf(
    0xFF9BA7B8L, 0xFFF8FAFC, 0xFF4A4A4AL, 0xFF2B7FFFL,
    0xFF10B981L, 0xFFF59E0BL, 0xFFEF4444L, 0xFFEC4899L,
    0xFF8B5CF6L, 0xFF06B6D4L, 0xFFC78F72L, 0xFFE6B64CL
)

@Composable
fun MaterialsScreen(
    uiState: EditorUiState,
    viewModel: EditorViewModel
) {
    BackHandler { viewModel.navigateTo(EditorScreen.MODELING) }
    val materials = uiState.scene.materials
    val activeMat = materials.firstOrNull { it.id == uiState.selectedMaterialId }
        ?: uiState.scene.activeObject?.let { uiState.scene.materialFor(it) }
        ?: materials.first()
    var nameField by remember(activeMat.id) { mutableStateOf(activeMat.name) }

    // Zero-permission Android Photo Picker for custom texture maps
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            viewModel.setMaterialCustomTexture(activeMat.id, uri)
        }
    }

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
                Icon(Icons.Default.GridOn, null, tint = AccentBlueBright, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Materiais e Texturas", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Button(
                    onClick = { viewModel.createNewMaterial("Novo Material") },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentBlue),
                    modifier = Modifier.testTag("create_material_button")
                ) {
                    Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Novo Material", fontSize = 12.sp)
                }
            }
        }

        Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // Left: Material Library
            Surface(
                modifier = Modifier.width(200.dp).fillMaxHeight(),
                shape = RoundedCornerShape(16.dp),
                color = PanelSurface,
                border = BorderStroke(1.dp, PanelBorder)
            ) {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()).padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("Biblioteca Reutilizável", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    materials.forEach { mat ->
                        val sel = mat.id == activeMat.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 44.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (sel) AccentBlue else PanelSurfaceElevated)
                                .clickable { viewModel.assignMaterialToActive(mat.id) }
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MaterialSpherePreview(mat, Modifier.size(28.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(mat.name, color = if (sel) Color.White else TextPrimary, fontSize = 12.sp, maxLines = 1)
                        }
                    }
                }
            }

            // Right: Active Material PBR & UV Editor
            Surface(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                shape = RoundedCornerShape(16.dp),
                color = PanelSurface,
                border = BorderStroke(1.dp, PanelBorder)
            ) {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        MaterialSpherePreview(activeMat, Modifier.size(84.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = nameField,
                                onValueChange = {
                                    nameField = it
                                    viewModel.updateMaterial(activeMat.id) { m -> m.copy(name = it) }
                                },
                                label = { Text("Nome do Material") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                "Objeto ativo: ${uiState.scene.activeObject?.name ?: "Nenhum"}",
                                color = TextSecondary, fontSize = 11.sp
                            )
                        }
                    }

                    Text("Cor Base", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(ColorSwatches) { argb ->
                            val isSel = activeMat.colorArgb == argb
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color(argb))
                                    .border(if (isSel) 3.dp else 1.dp, if (isSel) Color.White else PanelBorder, CircleShape)
                                    .clickable { viewModel.updateMaterial(activeMat.id) { it.copy(colorArgb = argb) } }
                            )
                        }
                    }

                    PbrSlider("Rugosidade", activeMat.roughness, 0.04f..1f) { v ->
                        viewModel.updateMaterial(activeMat.id) { it.copy(roughness = v) }
                    }
                    PbrSlider("Metalicidade", activeMat.metallic, 0f..1f) { v ->
                        viewModel.updateMaterial(activeMat.id) { it.copy(metallic = v) }
                    }
                    PbrSlider("Opacidade / Transparência", activeMat.opacity, 0.1f..1f) { v ->
                        viewModel.updateMaterial(activeMat.id) { it.copy(opacity = v) }
                    }
                    PbrSlider("Emissão (Brilho)", activeMat.emissiveStrength, 0f..1.5f) { v ->
                        viewModel.updateMaterial(activeMat.id) { it.copy(emissiveStrength = v) }
                    }
                    PbrSlider("Escala UV", activeMat.uvScale.x, 0.25f..6f) { v ->
                        viewModel.updateMaterial(activeMat.id) { it.copy(uvScale = Vec2(v, v)) }
                    }

                    Text("Mapa de Textura", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(ProceduralTextureType.entries.filter { it != ProceduralTextureType.CUSTOM }) { tType ->
                            val sel = activeMat.textureType == tType
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 38.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (sel) AccentBlue else PanelSurfaceElevated)
                                    .border(1.dp, if (sel) AccentBlueBright else PanelBorder, RoundedCornerShape(9.dp))
                                    .clickable { viewModel.updateMaterial(activeMat.id) { it.copy(textureType = tType) } }
                                    .padding(horizontal = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(tType.label, color = if (sel) Color.White else TextPrimary, fontSize = 11.sp)
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        border = BorderStroke(1.dp, PanelBorder)
                    ) {
                        Icon(Icons.Default.Image, null, tint = AccentBlueBright, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Aplicar Imagem da Galeria (Sem Permissões)", color = TextPrimary, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun PbrSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Column {
        Text("$label: ${String.format(Locale.US, "%.2f", value)}", color = TextSecondary, fontSize = 11.sp)
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = AccentBlueBright, activeTrackColor = AccentBlue)
        )
    }
}
