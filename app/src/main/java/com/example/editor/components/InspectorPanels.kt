package com.example.editor.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.Transform
import com.example.core.Vec3
import com.example.materials.MaterialData
import com.example.scene.CameraData
import com.example.scene.LightData
import com.example.scene.LightType
import com.example.scene.SceneObject
import com.example.scene.SceneObjectType
import com.example.scene.SceneState
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentBlueBright
import com.example.ui.theme.InputBg
import com.example.ui.theme.InputBorder
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.PanelBorder
import com.example.ui.theme.PanelSurface
import com.example.ui.theme.PanelSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun HierarchyPanel(
    scene: SceneState,
    onClose: () -> Unit,
    onSelect: (String, Boolean) -> Unit,
    onToggleVisibility: (String) -> Unit,
    onToggleLock: (String) -> Unit,
    onRename: (String, String) -> Unit,
    onDuplicate: (String) -> Unit,
    onDelete: (String) -> Unit,
    onAddCollection: (String) -> Unit,
    onMoveToCollection: (String, String) -> Unit,
    onToggleCollectionVisibility: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showNewCollection by remember { mutableStateOf(false) }
    var newColName by remember { mutableStateOf("") }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = PanelSurface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, PanelBorder)
    ) {
        Column(modifier = Modifier.padding(horizontal = 7.dp, vertical = 6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.ViewInAr, null, tint = TextPrimary, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    "Cena (${scene.objects.size})",
                    color = TextPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    Icons.Default.CreateNewFolder,
                    contentDescription = "Nova coleção",
                    tint = TextSecondary,
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .clickable { showNewCollection = true }
                        .padding(3.dp)
                        .testTag("add_collection_button")
                )
                Spacer(Modifier.width(2.dp))
                Icon(
                    Icons.Default.Close,
                    contentDescription = "Fechar Hierarquia",
                    tint = TextSecondary,
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .clickable(onClick = onClose)
                        .padding(3.dp)
                        .testTag("close_hierarchy_button")
                )
            }
            Spacer(Modifier.height(3.dp))

            Column(
                modifier = Modifier
                    .heightIn(max = 120.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                for (col in scene.collections) {
                    if (scene.collections.size > 1) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 1.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(col.name, color = TextMuted, fontSize = 9.sp, modifier = Modifier.weight(1f))
                            Icon(
                                if (col.visible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                null, tint = TextMuted,
                                modifier = Modifier.size(13.dp).clickable { onToggleCollectionVisibility(col.id) }
                            )
                        }
                    }
                    scene.objects.filter { it.collectionId == col.id }.forEach { obj ->
                        val isSelected = obj.id in scene.selectedObjectIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(28.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isSelected) AccentBlue else Color.Transparent)
                                .clickable { onSelect(obj.id, false) }
                                .padding(horizontal = 6.dp)
                                .testTag("hierarchy_item_${obj.name}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val icon = when (obj.type) {
                                SceneObjectType.MESH -> Icons.Default.ViewInAr
                                SceneObjectType.LIGHT -> Icons.Default.Lightbulb
                                SceneObjectType.CAMERA -> Icons.Default.PhotoCamera
                            }
                            Icon(icon, null, tint = if (isSelected) Color.White else TextSecondary, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(
                                obj.name,
                                color = if (isSelected) Color.White else TextPrimary,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (obj.locked) {
                                Icon(Icons.Default.Lock, "Bloqueado", tint = TextSecondary, modifier = Modifier.size(11.dp))
                                Spacer(Modifier.width(2.dp))
                            }
                            Icon(
                                if (obj.visible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                contentDescription = "Visibilidade",
                                tint = if (isSelected) Color.White else if (obj.visible) TextSecondary else TextMuted,
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .clickable { onToggleVisibility(obj.id) }
                                    .padding(3.dp)
                            )
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Excluir ${obj.name}",
                                tint = if (isSelected) Color(0xFFFF7777) else TextMuted,
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .clickable { onDelete(obj.id) }
                                    .padding(3.dp)
                                    .testTag("delete_hierarchy_object_${obj.id}")
                            )
                        }
                    }
                }
            }
        }
    }

    if (showNewCollection) {
        AlertDialog(
            onDismissRequest = { showNewCollection = false },
            containerColor = PanelSurfaceElevated,
            title = { Text("Nova coleção", color = TextPrimary) },
            text = {
                OutlinedTextField(value = newColName, onValueChange = { newColName = it }, singleLine = true, label = { Text("Nome") })
            },
            confirmButton = {
                TextButton(onClick = { onAddCollection(newColName); newColName = ""; showNewCollection = false }) {
                    Text("Criar", color = AccentBlueBright)
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewCollection = false }) { Text("Cancelar", color = TextSecondary) }
            }
        )
    }
}

@Composable
fun PropertiesPanel(
    activeObject: SceneObject?,
    materials: List<MaterialData>,
    onClose: () -> Unit,
    onTransformChange: ((Transform) -> Transform) -> Unit,
    onApplyTransform: () -> Unit,
    onAlignToGround: () -> Unit,
    onDuplicate: (String) -> Unit,
    onDelete: (String) -> Unit,
    onAssignMaterial: (String) -> Unit,
    onUpdateLight: ((LightData) -> LightData) -> Unit,
    onUpdateCamera: ((CameraData) -> CameraData) -> Unit,
    modifier: Modifier = Modifier
) {
    var transformExpanded by remember { mutableStateOf(true) }
    var matDropdown by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = PanelSurface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, PanelBorder)
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 7.dp, vertical = 6.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    activeObject?.name ?: "Propriedades",
                    color = TextPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (activeObject != null) {
                    Icon(
                        Icons.Default.ContentCopy,
                        contentDescription = "Duplicar",
                        tint = TextSecondary,
                        modifier = Modifier
                            .size(22.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .clickable { onDuplicate(activeObject.id) }
                            .padding(3.dp)
                            .testTag("duplicate_object_button")
                    )
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Excluir",
                        tint = Color(0xFFEF4444),
                        modifier = Modifier
                            .size(22.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .clickable { onDelete(activeObject.id) }
                            .padding(3.dp)
                            .testTag("delete_object_button")
                    )
                }
                Icon(
                    Icons.Default.Close,
                    contentDescription = "Fechar Propriedades",
                    tint = TextSecondary,
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .clickable(onClick = onClose)
                        .padding(3.dp)
                        .testTag("close_properties_button")
                )
            }

            if (activeObject == null) {
                Text("Toque em um objeto", color = TextMuted, fontSize = 10.sp, modifier = Modifier.padding(vertical = 8.dp))
                return@Column
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { transformExpanded = !transformExpanded }
                    .padding(vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    if (transformExpanded) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
                    null, tint = TextSecondary, modifier = Modifier.size(14.dp)
                )
                Text("Transformação", color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Medium)
            }

            AnimatedVisibility(visible = transformExpanded) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Vec3NumericRow("Pos", activeObject.transform.position) { next ->
                        onTransformChange { it.copy(position = next) }
                    }
                    Vec3NumericRow("Rot", activeObject.transform.rotationDeg) { next ->
                        onTransformChange { it.copy(rotationDeg = next) }
                    }
                    Vec3NumericRow("Esc", activeObject.transform.scale) { next ->
                        onTransformChange {
                            it.copy(
                                scale = Vec3(
                                    next.x.coerceAtLeast(0.05f),
                                    next.y.coerceAtLeast(0.05f),
                                    next.z.coerceAtLeast(0.05f)
                                )
                            )
                        }
                    }
                    if (activeObject.type == SceneObjectType.MESH) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            MiniActionChip("Aplicar", Modifier.weight(1f)) { onApplyTransform() }
                            MiniActionChip("Y=0", Modifier.weight(1f)) { onAlignToGround() }
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            when (activeObject.type) {
                SceneObjectType.MESH -> {
                    val activeMat = materials.firstOrNull { it.id == activeObject.materialId } ?: materials.firstOrNull()
                    if (activeMat != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            MaterialSpherePreview(activeMat, Modifier.size(24.dp))
                            Box(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(26.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(InputBg)
                                        .border(1.dp, InputBorder, RoundedCornerShape(6.dp))
                                        .clickable { matDropdown = true }
                                        .padding(horizontal = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        activeMat.name,
                                        color = TextPrimary,
                                        fontSize = 10.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(Icons.Default.KeyboardArrowDown, null, tint = TextSecondary, modifier = Modifier.size(13.dp))
                                }
                                DropdownMenu(expanded = matDropdown, onDismissRequest = { matDropdown = false }, containerColor = PanelSurfaceElevated) {
                                    materials.forEach { m ->
                                        DropdownMenuItem(
                                            text = { Text(m.name, color = TextPrimary, fontSize = 11.sp) },
                                            leadingIcon = { MaterialSpherePreview(m, Modifier.size(18.dp)) },
                                            onClick = { matDropdown = false; onAssignMaterial(m.id) }
                                        )
                                    }
                                }
                            }
                        }
                        activeObject.mesh?.let { mesh ->
                            Text(
                                "${mesh.vertexCount}v • ${mesh.faceCount}f • ${mesh.triangleCount}t",
                                color = TextMuted,
                                fontSize = 9.sp,
                                fontFamily = JetBrainsMonoFamily,
                                modifier = Modifier.padding(top = 3.dp)
                            )
                        }
                    }
                }
                SceneObjectType.LIGHT -> {
                    val ld = activeObject.lightData ?: return@Column
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        LightType.entries.forEach { lt ->
                            val sel = ld.type == lt
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(if (sel) AccentBlue else InputBg)
                                    .clickable { onUpdateLight { it.copy(type = lt) } }
                                    .padding(vertical = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(lt.label.take(3), color = TextPrimary, fontSize = 9.sp)
                            }
                        }
                    }
                    Text("Int: ${String.format(Locale.US, "%.1f", ld.intensity)}", color = TextSecondary, fontSize = 9.sp)
                    Slider(
                        value = ld.intensity, onValueChange = { v -> onUpdateLight { it.copy(intensity = v) } },
                        valueRange = 0f..3.5f,
                        colors = SliderDefaults.colors(thumbColor = AccentBlueBright, activeTrackColor = AccentBlue),
                        modifier = Modifier.height(26.dp)
                    )
                }
                SceneObjectType.CAMERA -> {
                    val cd = activeObject.cameraData ?: return@Column
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Ortográfica", color = TextSecondary, fontSize = 10.sp)
                        Switch(checked = cd.isOrthographic, onCheckedChange = { c -> onUpdateCamera { it.copy(isOrthographic = c) } })
                    }
                    Text("FOV ${cd.fovDeg.toInt()}°", color = TextSecondary, fontSize = 9.sp)
                    Slider(
                        value = cd.fovDeg, onValueChange = { v -> onUpdateCamera { it.copy(fovDeg = v) } },
                        valueRange = 18f..95f,
                        colors = SliderDefaults.colors(thumbColor = AccentBlueBright, activeTrackColor = AccentBlue),
                        modifier = Modifier.height(26.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun Vec3NumericRow(label: String, value: Vec3, onChange: (Vec3) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(label, color = TextSecondary, fontSize = 9.sp, modifier = Modifier.width(22.dp), maxLines = 1)
        NumericAxisBox(value.x, Modifier.weight(1f)) { onChange(value.copy(x = it)) }
        NumericAxisBox(value.y, Modifier.weight(1f)) { onChange(value.copy(y = it)) }
        NumericAxisBox(value.z, Modifier.weight(1f)) { onChange(value.copy(z = it)) }
    }
}

@Composable
private fun NumericAxisBox(value: Float, modifier: Modifier = Modifier, onCommit: (Float) -> Unit) {
    val formatted = remember(value) { String.format(Locale.US, "%.2f", value) }
    var text by remember(formatted) { mutableStateOf(formatted) }
    BasicTextField(
        value = text,
        onValueChange = { s ->
            text = s
            s.toFloatOrNull()?.let { onCommit(it) }
        },
        singleLine = true,
        textStyle = TextStyle(color = TextPrimary, fontSize = 9.sp, fontFamily = JetBrainsMonoFamily, textAlign = TextAlign.Center),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { text.toFloatOrNull()?.let(onCommit) }),
        cursorBrush = SolidColor(AccentBlueBright),
        modifier = modifier
            .height(24.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(InputBg)
            .border(1.dp, InputBorder, RoundedCornerShape(5.dp))
            .padding(vertical = 5.dp, horizontal = 1.dp)
    )
}

@Composable
private fun MiniActionChip(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .height(24.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(PanelSurfaceElevated)
            .border(1.dp, PanelBorder, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = TextSecondary, fontSize = 9.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun MaterialSpherePreview(material: MaterialData, modifier: Modifier = Modifier) {
    val base = Color(material.colorArgb)
    Canvas(modifier = modifier.clip(CircleShape)) {
        val c = Offset(size.width * 0.34f, size.height * 0.30f)
        val r = size.minDimension * 0.5f
        val spec = if (material.roughness < 0.35f) Color.White else Color.White.copy(alpha = 0.55f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(spec, base, base.copy(alpha = material.opacity * 0.9f), Color(0xFF262626)),
                center = c,
                radius = r * 1.45f
            ),
            radius = r
        )
    }
}
