package com.example.editor.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import com.example.core.PropertiesCategory
import com.example.core.Transform
import com.example.core.Vec3
import com.example.materials.MaterialData
import com.example.modeling.MeshModifier
import com.example.modeling.ModifierType
import com.example.scene.CameraData
import com.example.scene.LightData
import com.example.scene.LightType
import com.example.scene.SceneObject
import com.example.scene.SceneObjectType
import com.example.scene.SceneState
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentBlueBright
import com.example.ui.theme.AccentBlueSoft
import com.example.ui.theme.HeaderBg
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
import java.util.Locale
import kotlin.math.roundToInt

private val QuickColorSwatches = listOf(
    0xFF9BA7B8L, 0xFFE8E8E8L, 0xFF4A4A4AL, 0xFF3A82F7L,
    0xFF38C958L, 0xFFE87D0DL, 0xFFF04444L, 0xFFE6B64CL
)

/**
 * Blender-style Outliner panel (Scene Collection, collections expand/collapse,
 * orange selected mesh icon, rename, lock, hide, delete, move to collection).
 */
@Composable
fun OutlinerPanel(
    scene: SceneState,
    onSelect: (String, Boolean) -> Unit,
    onToggleVisibility: (String) -> Unit,
    onToggleLock: (String) -> Unit,
    onRename: (String, String) -> Unit,
    onDuplicate: (String) -> Unit,
    onDelete: (String) -> Unit,
    onAddCollection: (String) -> Unit,
    onMoveToCollection: (String, String) -> Unit,
    onToggleCollectionVisibility: (String) -> Unit,
    onToggleCollectionExpanded: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showNewCollection by remember { mutableStateOf(false) }
    var newColName by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<SceneObject?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(PanelSurface)
            .border(0.5.dp, PanelBorder)
    ) {
        // Outliner Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .background(HeaderBg)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(BlenderIcons.Collection, null, tint = TextSecondary, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(5.dp))
            Text(
                "Coleção da Cena",
                color = TextPrimary,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .clickable { showNewCollection = true }
                    .testTag("add_collection_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(BlenderIcons.Plus, "Nova coleção", tint = TextSecondary, modifier = Modifier.size(12.dp))
            }
        }

        // Compact Blender Outliner Search Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(PanelSurface)
                .border(0.5.dp, PanelBorder)
                .padding(horizontal = 6.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(BlenderIcons.Search, contentDescription = "Filtrar", tint = TextMuted, modifier = Modifier.size(11.dp))
            Spacer(Modifier.width(5.dp))
            Box(modifier = Modifier.weight(1f)) {
                if (searchQuery.isEmpty()) {
                    Text("Buscar objetos...", color = TextMuted, fontSize = 9.sp)
                }
                BasicTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    textStyle = TextStyle(color = TextPrimary, fontSize = 9.sp),
                    cursorBrush = SolidColor(AccentBlueBright),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("outliner_search_input")
                )
            }
            if (searchQuery.isNotEmpty()) {
                Icon(
                    BlenderIcons.Close,
                    contentDescription = "Limpar busca",
                    tint = TextMuted,
                    modifier = Modifier
                        .size(11.dp)
                        .clickable { searchQuery = "" }
                )
            }
        }

        // Hierarchy tree
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 2.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            val trimmedQuery = searchQuery.trim().lowercase()
            scene.collections.forEach { col ->
                val filteredObjs = scene.objects.filter { obj ->
                    obj.collectionId == col.id &&
                        (trimmedQuery.isEmpty() || obj.name.lowercase().contains(trimmedQuery))
                }
                if (trimmedQuery.isNotEmpty() && filteredObjs.isEmpty()) return@forEach

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(22.dp)
                        .clickable { onToggleCollectionExpanded(col.id) }
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        if (col.expanded) BlenderIcons.ChevronDown else BlenderIcons.ChevronRight,
                        contentDescription = if (col.expanded) "Recolher" else "Expandir",
                        tint = TextMuted,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(Modifier.width(2.dp))
                    Icon(BlenderIcons.Collection, null, tint = TextSecondary, modifier = Modifier.size(12.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        col.name,
                        color = TextPrimary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clickable { onToggleCollectionVisibility(col.id) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (col.visible) BlenderIcons.EyeOpen else BlenderIcons.EyeClosed,
                            "Visibilidade da coleção",
                            tint = if (col.visible) TextSecondary else TextMuted,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }

                if (col.expanded || trimmedQuery.isNotEmpty()) {
                    filteredObjs.forEach { obj ->
                        val isSelected = obj.id in scene.selectedObjectIds
                        var rowMenuOpen by remember { mutableStateOf(false) }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(23.dp)
                                .background(if (isSelected) AccentBlueSoft else Color.Transparent)
                                .clickable { onSelect(obj.id, false) }
                                .padding(start = 18.dp, end = 4.dp)
                                .testTag("hierarchy_item_${obj.name}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val typeIcon = when (obj.type) {
                                SceneObjectType.MESH -> BlenderIcons.MeshTriangle
                                SceneObjectType.LIGHT -> BlenderIcons.Light
                                SceneObjectType.CAMERA -> BlenderIcons.Camera
                            }
                            val typeTint = when {
                                isSelected -> SelectionOrange
                                obj.type == SceneObjectType.MESH -> Color(0xFFE09152)
                                obj.type == SceneObjectType.LIGHT -> Color(0xFFE8C858)
                                else -> Color(0xFF6BA6E8)
                            }
                            Icon(
                                typeIcon,
                                null,
                                tint = typeTint,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                obj.name,
                                color = if (isSelected) Color.White else TextPrimary,
                                fontSize = 10.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            // Lock toggle
                            Box(
                                modifier = Modifier
                                    .size(17.dp)
                                    .clickable { onToggleLock(obj.id) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    if (obj.locked) BlenderIcons.Lock else BlenderIcons.Unlock,
                                    "Bloquear ${obj.name}",
                                    tint = if (obj.locked) SelectionOrange else TextMuted.copy(alpha = 0.7f),
                                    modifier = Modifier.size(10.dp)
                                )
                            }
                            // Visibility toggle
                            Box(
                                modifier = Modifier
                                    .size(17.dp)
                                    .clickable { onToggleVisibility(obj.id) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    if (obj.visible) BlenderIcons.EyeOpen else BlenderIcons.EyeClosed,
                                    "Ocultar ${obj.name}",
                                    tint = if (obj.visible) TextSecondary else TextMuted,
                                    modifier = Modifier.size(11.dp)
                                )
                            }
                            // Context menu (Rename, Duplicate, Move Collection, Delete)
                            Box {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable { rowMenuOpen = true },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(BlenderIcons.More, "Opções", tint = TextMuted, modifier = Modifier.size(10.dp))
                                }
                                DropdownMenu(
                                    expanded = rowMenuOpen,
                                    onDismissRequest = { rowMenuOpen = false },
                                    containerColor = PanelSurfaceElevated
                                ) {
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(BlenderIcons.Rename, null, tint = TextSecondary, modifier = Modifier.size(14.dp)) },
                                        text = { Text("Renomear", color = TextPrimary, fontSize = 11.sp) },
                                        onClick = {
                                            rowMenuOpen = false
                                            renameTarget = obj
                                            renameInput = obj.name
                                        }
                                    )
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(BlenderIcons.Copy, null, tint = TextSecondary, modifier = Modifier.size(14.dp)) },
                                        text = { Text("Duplicar", color = TextPrimary, fontSize = 11.sp) },
                                        onClick = { rowMenuOpen = false; onDuplicate(obj.id) }
                                    )
                                    if (scene.collections.size > 1) {
                                        HorizontalDivider(color = PanelDivider)
                                        scene.collections.filter { it.id != col.id }.forEach { dest ->
                                            DropdownMenuItem(
                                                text = { Text("Mover → ${dest.name}", color = TextPrimary, fontSize = 10.sp) },
                                                onClick = { rowMenuOpen = false; onMoveToCollection(obj.id, dest.id) }
                                            )
                                        }
                                    }
                                    HorizontalDivider(color = PanelDivider)
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(BlenderIcons.Trash, null, tint = Color(0xFFEF5350), modifier = Modifier.size(14.dp)) },
                                        text = { Text("Excluir", color = Color(0xFFEF5350), fontSize = 11.sp) },
                                        onClick = { rowMenuOpen = false; onDelete(obj.id) }
                                    )
                                }
                            }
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
            title = { Text("Nova coleção", color = TextPrimary, fontSize = 14.sp) },
            text = {
                OutlinedTextField(
                    value = newColName,
                    onValueChange = { newColName = it },
                    singleLine = true,
                    label = { Text("Nome da coleção") }
                )
            },
            confirmButton = {
                TextButton(onClick = { onAddCollection(newColName); newColName = ""; showNewCollection = false }) {
                    Text("Criar", color = TextPrimary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewCollection = false }) { Text("Cancelar", color = TextSecondary) }
            }
        )
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = PanelSurfaceElevated,
            title = { Text("Renomear objeto", color = TextPrimary, fontSize = 14.sp) },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    singleLine = true,
                    label = { Text("Novo nome") }
                )
            },
            confirmButton = {
                TextButton(onClick = { onRename(target.id, renameInput); renameTarget = null }) {
                    Text("Renomear", color = TextPrimary)
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancelar", color = TextSecondary) }
            }
        )
    }
}

/**
 * Blender-style Properties Panel with left vertical category icon tabs
 * (Object, Transform, Modifiers, Materials, Object Data, Constraints, Render).
 */
@Composable
fun PropertiesPanel(
    activeObject: SceneObject?,
    activeCategory: PropertiesCategory,
    materials: List<MaterialData>,
    onSelectCategory: (PropertiesCategory) -> Unit,
    onTransformChange: ((Transform) -> Transform) -> Unit,
    onApplyTransform: () -> Unit,
    onAlignToGround: () -> Unit,
    onCenterPivot: () -> Unit,
    onResetCursor: () -> Unit,
    onDuplicate: (String) -> Unit,
    onDelete: (String) -> Unit,
    onAssignMaterial: (String) -> Unit,
    onUpdateMaterial: (String, (MaterialData) -> MaterialData) -> Unit,
    onUpdateLight: ((LightData) -> LightData) -> Unit,
    onUpdateCamera: ((CameraData) -> CameraData) -> Unit,
    onAddModifier: (ModifierType) -> Unit,
    onUpdateModifier: (String, (MeshModifier) -> MeshModifier) -> Unit,
    onRemoveModifier: (String) -> Unit,
    onMoveModifier: (String, Int) -> Unit,
    onApplyModifiers: () -> Unit,
    onOpenRenderWorkspace: () -> Unit,
    onOpenMaterialsWorkspace: () -> Unit,
    modifier: Modifier = Modifier
) {
    var matDropdown by remember { mutableStateOf(false) }
    var locLocked by remember { mutableStateOf(false) }
    var rotLocked by remember { mutableStateOf(false) }
    var scaleLocked by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(PanelSurface)
            .border(0.5.dp, PanelBorder)
    ) {
        // Left vertical Properties Category Icon Strip (Blender style)
        Column(
            modifier = Modifier
                .width(26.dp)
                .fillMaxHeight()
                .background(HeaderBg)
                .border(0.5.dp, PanelBorder)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            PropertiesCategory.entries.forEach { cat ->
                val sel = cat == activeCategory
                val ic = when (cat) {
                    PropertiesCategory.OBJECT -> BlenderIcons.ObjectProp
                    PropertiesCategory.TRANSFORM -> BlenderIcons.Move
                    PropertiesCategory.MODIFIERS -> BlenderIcons.ModifierWrench
                    PropertiesCategory.MATERIALS -> BlenderIcons.MaterialGlobe
                    PropertiesCategory.OBJECT_DATA -> BlenderIcons.MeshTriangle
                    PropertiesCategory.CONSTRAINTS -> BlenderIcons.Constraints
                    PropertiesCategory.RENDER -> BlenderIcons.RenderSettings
                }
                val tint = when {
                    sel && cat == PropertiesCategory.OBJECT -> SelectionOrange
                    sel -> Color.White
                    else -> TextMuted
                }
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (sel) AccentBlue.copy(alpha = 0.85f) else Color.Transparent)
                        .clickable { onSelectCategory(cat) }
                        .testTag("prop_tab_${cat.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(ic, cat.label, tint = tint, modifier = Modifier.size(13.dp))
                }
            }
        }

        // Right Properties Content Body
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 7.dp, vertical = 5.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            // Active Object Title Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(3.dp))
                    .background(InputBg)
                    .border(0.5.dp, InputBorder, RoundedCornerShape(3.dp))
                    .padding(horizontal = 6.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    when (activeObject?.type) {
                        SceneObjectType.LIGHT -> BlenderIcons.Light
                        SceneObjectType.CAMERA -> BlenderIcons.Camera
                        else -> BlenderIcons.MeshTriangle
                    },
                    null,
                    tint = if (activeObject != null) SelectionOrange else TextMuted,
                    modifier = Modifier.size(12.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    activeObject?.name ?: "Sem seleção",
                    color = TextPrimary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (activeObject != null) {
                    Icon(
                        BlenderIcons.Copy,
                        "Duplicar",
                        tint = TextSecondary,
                        modifier = Modifier.size(13.dp).clickable { onDuplicate(activeObject.id) }
                    )
                    Spacer(Modifier.width(5.dp))
                    Icon(
                        BlenderIcons.Trash,
                        "Excluir",
                        tint = Color(0xFFEF5350),
                        modifier = Modifier.size(13.dp).clickable { onDelete(activeObject.id) }
                    )
                }
            }

            if (activeObject == null) {
                Text(
                    "Selecione um objeto na viewport ou no Outliner.",
                    color = TextMuted,
                    fontSize = 10.sp,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
                return@Column
            }

            when (activeCategory) {
                PropertiesCategory.OBJECT, PropertiesCategory.TRANSFORM -> {
                    PropertySectionHeader("Transformar")
                    TransformAxisStack("Localização", activeObject.transform.position, locLocked, onToggleLock = { locLocked = !locLocked }) { next ->
                        if (!locLocked) onTransformChange { it.copy(position = next) }
                    }
                    TransformAxisStack("Rotação", activeObject.transform.rotationDeg, rotLocked, suffix = "°", onToggleLock = { rotLocked = !rotLocked }) { next ->
                        if (!rotLocked) onTransformChange { it.copy(rotationDeg = next) }
                    }
                    TransformAxisStack("Escala", activeObject.transform.scale, scaleLocked, onToggleLock = { scaleLocked = !scaleLocked }) { next ->
                        if (!scaleLocked) onTransformChange {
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
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.fillMaxWidth()) {
                            MiniActionChip("Aplicar", Modifier.weight(1f), onClick = onApplyTransform)
                            MiniActionChip("Y=0", Modifier.weight(1f), onClick = onAlignToGround)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.fillMaxWidth()) {
                            MiniActionChip("Centro Pivô", Modifier.weight(1f), onClick = onCenterPivot)
                            MiniActionChip("Cursor 0", Modifier.weight(1f), onClick = onResetCursor)
                        }
                    }

                    // Inline Appearance quick section (matching user request)
                    if (activeObject.type == SceneObjectType.MESH) {
                        val activeMat = materials.firstOrNull { it.id == activeObject.materialId } ?: materials.firstOrNull()
                        if (activeMat != null) {
                            HorizontalDivider(color = PanelDivider, modifier = Modifier.padding(vertical = 2.dp))
                            PropertySectionHeader("Aparência e Material")
                            MaterialControlsCompact(
                                activeMat = activeMat,
                                materials = materials,
                                matDropdownOpen = matDropdown,
                                onToggleDropdown = { matDropdown = it },
                                onAssignMaterial = onAssignMaterial,
                                onUpdateMaterial = onUpdateMaterial
                            )
                        }
                    }
                }

                PropertiesCategory.MODIFIERS -> {
                    PropertySectionHeader("Modificadores")
                    if (activeObject.type == SceneObjectType.MESH) {
                        ModifierStackPanel(
                            modifiers = activeObject.modifiers,
                            onAdd = onAddModifier,
                            onUpdate = onUpdateModifier,
                            onRemove = onRemoveModifier,
                            onMove = onMoveModifier,
                            onApply = onApplyModifiers
                        )
                    } else {
                        Text("Modificadores disponíveis apenas para malhas.", color = TextMuted, fontSize = 9.sp)
                    }
                }

                PropertiesCategory.MATERIALS -> {
                    PropertySectionHeader("Materiais")
                    val activeMat = materials.firstOrNull { it.id == activeObject.materialId } ?: materials.firstOrNull()
                    if (activeMat != null) {
                        MaterialControlsCompact(
                            activeMat = activeMat,
                            materials = materials,
                            matDropdownOpen = matDropdown,
                            onToggleDropdown = { matDropdown = it },
                            onAssignMaterial = onAssignMaterial,
                            onUpdateMaterial = onUpdateMaterial
                        )
                        MiniActionChip("Abrir Texturização", Modifier.fillMaxWidth(), onClick = onOpenMaterialsWorkspace)
                    }
                }

                PropertiesCategory.OBJECT_DATA -> {
                    PropertySectionHeader("Dados do Objeto")
                    when (activeObject.type) {
                        SceneObjectType.MESH -> {
                            val src = activeObject.mesh
                            val eval = activeObject.evaluatedMesh
                            DataStatRow("Tipo", "Malha Poligonal")
                            DataStatRow("Vértices (Base)", "${src?.vertexCount ?: 0}")
                            DataStatRow("Faces (Base)", "${src?.faceCount ?: 0}")
                            DataStatRow("Triângulos (Prévia)", "${eval?.triangleCount ?: 0}")
                            DataStatRow("Sombreamento", if (src?.smoothShading == true) "Suave" else "Plano")
                        }
                        SceneObjectType.LIGHT -> {
                            val ld = activeObject.lightData ?: return@Column
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                LightType.entries.forEach { lt ->
                                    val sel = ld.type == lt
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(if (sel) AccentBlue else InputBg)
                                            .border(0.5.dp, InputBorder, RoundedCornerShape(3.dp))
                                            .clickable { onUpdateLight { it.copy(type = lt) } }
                                            .padding(vertical = 4.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(lt.label.take(4), color = if (sel) Color.White else TextSecondary, fontSize = 8.sp)
                                    }
                                }
                            }
                            LabeledPropSlider("Intensidade", ld.intensity, 0f..3.5f) { v ->
                                onUpdateLight { it.copy(intensity = v) }
                            }
                        }
                        SceneObjectType.CAMERA -> {
                            val cd = activeObject.cameraData ?: return@Column
                            ResponsiveToggleRow(
                                label = "Ortográfica",
                                checked = cd.isOrthographic,
                                onCheckedChange = { c -> onUpdateCamera { it.copy(isOrthographic = c) } },
                                labelColor = TextSecondary,
                                labelFontSize = 9.sp,
                                checkedColor = AccentBlue,
                                modifier = Modifier.fillMaxWidth()
                            )
                            LabeledPropSlider("FOV", cd.fovDeg, 18f..95f, suffix = "°") { v ->
                                onUpdateCamera { it.copy(fovDeg = v) }
                            }
                        }
                    }
                }

                PropertiesCategory.CONSTRAINTS -> {
                    PropertySectionHeader("Restrições de Eixo")
                    ResponsiveToggleRow(
                        label = "Bloquear Posição",
                        checked = locLocked,
                        onCheckedChange = { locLocked = it },
                        labelColor = TextSecondary,
                        labelFontSize = 9.sp,
                        checkedColor = AccentBlue,
                        modifier = Modifier.fillMaxWidth()
                    )
                    ResponsiveToggleRow(
                        label = "Bloquear Rotação",
                        checked = rotLocked,
                        onCheckedChange = { rotLocked = it },
                        labelColor = TextSecondary,
                        labelFontSize = 9.sp,
                        checkedColor = AccentBlue,
                        modifier = Modifier.fillMaxWidth()
                    )
                    ResponsiveToggleRow(
                        label = "Bloquear Escala",
                        checked = scaleLocked,
                        onCheckedChange = { scaleLocked = it },
                        labelColor = TextSecondary,
                        labelFontSize = 9.sp,
                        checkedColor = AccentBlue,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                PropertiesCategory.RENDER -> {
                    PropertySectionHeader("Configurações de Render")
                    Text(
                        "Ajuste resolução, iluminação, sombras e exporte PNG no ambiente de Renderização.",
                        color = TextSecondary,
                        fontSize = 9.sp,
                        lineHeight = 12.sp
                    )
                    MiniActionChip("Abrir Renderização", Modifier.fillMaxWidth(), onClick = onOpenRenderWorkspace)
                }
            }
        }
    }
}

@Composable
private fun MaterialControlsCompact(
    activeMat: MaterialData,
    materials: List<MaterialData>,
    matDropdownOpen: Boolean,
    onToggleDropdown: (Boolean) -> Unit,
    onAssignMaterial: (String) -> Unit,
    onUpdateMaterial: (String, (MaterialData) -> MaterialData) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        MaterialSpherePreview(activeMat, Modifier.size(20.dp))
        Box(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(InputBg)
                    .border(0.5.dp, InputBorder, RoundedCornerShape(3.dp))
                    .clickable { onToggleDropdown(true) }
                    .padding(horizontal = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    activeMat.name,
                    color = TextPrimary,
                    fontSize = 9.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(BlenderIcons.ChevronDown, null, tint = TextSecondary, modifier = Modifier.size(11.dp))
            }
            DropdownMenu(
                expanded = matDropdownOpen,
                onDismissRequest = { onToggleDropdown(false) },
                containerColor = PanelSurfaceElevated
            ) {
                materials.forEach { m ->
                    DropdownMenuItem(
                        leadingIcon = { MaterialSpherePreview(m, Modifier.size(16.dp)) },
                        text = { Text(m.name, color = TextPrimary, fontSize = 11.sp) },
                        onClick = { onToggleDropdown(false); onAssignMaterial(m.id) }
                    )
                }
            }
        }
    }

    // Color swatches
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        QuickColorSwatches.forEach { argb ->
            val sel = activeMat.colorArgb == argb
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color(argb))
                    .border(if (sel) 1.5.dp else 0.5.dp, if (sel) Color.White else PanelBorderLight, RoundedCornerShape(3.dp))
                    .clickable { onUpdateMaterial(activeMat.id) { it.copy(colorArgb = argb) } }
            )
        }
    }

    LabeledPropSlider("Metalicidade", activeMat.metallic, 0f..1f) { v ->
        onUpdateMaterial(activeMat.id) { it.copy(metallic = v) }
    }
    LabeledPropSlider("Rugosidade", activeMat.roughness, 0.04f..1f) { v ->
        onUpdateMaterial(activeMat.id) { it.copy(roughness = v) }
    }
    LabeledPropSlider("Opacidade", activeMat.opacity, 0.1f..1f) { v ->
        onUpdateMaterial(activeMat.id) { it.copy(opacity = v) }
    }
}

@Composable
private fun PropertySectionHeader(title: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(BlenderIcons.ChevronDown, null, tint = TextSecondary, modifier = Modifier.size(11.dp))
        Spacer(Modifier.width(3.dp))
        Text(title, color = TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun TransformAxisStack(
    label: String,
    vec: Vec3,
    locked: Boolean,
    suffix: String = "",
    onToggleLock: () -> Unit,
    onChange: (Vec3) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            AxisValueRow(if (label == "Localização") "Loc. X" else "${label.take(3)}. X", vec.x, suffix) { onChange(vec.copy(x = it)) }
            AxisValueRow("Y", vec.y, suffix) { onChange(vec.copy(y = it)) }
            AxisValueRow("Z", vec.z, suffix) { onChange(vec.copy(z = it)) }
        }
        Box(
            modifier = Modifier
                .width(18.dp)
                .height(60.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(if (locked) SelectionOrange.copy(alpha = 0.25f) else InputBg)
                .border(0.5.dp, InputBorder, RoundedCornerShape(3.dp))
                .clickable(onClick = onToggleLock),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                if (locked) BlenderIcons.Lock else BlenderIcons.Unlock,
                "Bloquear $label",
                tint = if (locked) SelectionOrange else TextMuted,
                modifier = Modifier.size(11.dp)
            )
        }
    }
}

@Composable
private fun AxisValueRow(label: String, value: Float, suffix: String, onCommit: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(
            label,
            color = TextSecondary,
            fontSize = 9.sp,
            textAlign = TextAlign.End,
            modifier = Modifier.width(34.dp).padding(end = 4.dp),
            maxLines = 1
        )
        NumericAxisBox(value, suffix, Modifier.weight(1f), onCommit)
    }
}

@Composable
private fun NumericAxisBox(value: Float, suffix: String, modifier: Modifier = Modifier, onCommit: (Float) -> Unit) {
    val formatted = remember(value) { String.format(Locale.US, if (suffix == "°") "%.1f" else "%.3f", value) }
    var text by remember(formatted) { mutableStateOf(formatted) }
    BasicTextField(
        value = text,
        onValueChange = { s ->
            text = s
            s.replace("°", "").toFloatOrNull()?.let { onCommit(it) }
        },
        singleLine = true,
        textStyle = TextStyle(color = TextPrimary, fontSize = 9.sp, fontFamily = JetBrainsMonoFamily, textAlign = TextAlign.Center),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { text.replace("°", "").toFloatOrNull()?.let(onCommit) }),
        cursorBrush = SolidColor(AccentBlueBright),
        modifier = modifier
            .height(19.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(InputBg)
            .border(0.5.dp, InputBorder, RoundedCornerShape(3.dp))
            .padding(vertical = 3.dp, horizontal = 2.dp)
    )
}

@Composable
private fun DataStatRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = TextSecondary, fontSize = 9.sp)
        Text(value, color = TextPrimary, fontSize = 9.sp, fontFamily = JetBrainsMonoFamily)
    }
}

@Composable
private fun LabeledPropSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    suffix: String = "",
    onChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = TextSecondary, fontSize = 9.sp)
            Text(
                String.format(Locale.US, "%.2f%s", value, suffix),
                color = TextPrimary,
                fontSize = 9.sp,
                fontFamily = JetBrainsMonoFamily
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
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

@Composable
private fun ModifierStackPanel(
    modifiers: List<MeshModifier>,
    onAdd: (ModifierType) -> Unit,
    onUpdate: (String, (MeshModifier) -> MeshModifier) -> Unit,
    onRemove: (String) -> Unit,
    onMove: (String, Int) -> Unit,
    onApply: () -> Unit
) {
    var addMenuOpen by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxWidth()) {
        MiniActionChip("+ Adicionar Modificador", Modifier.fillMaxWidth()) { addMenuOpen = true }
        DropdownMenu(
            expanded = addMenuOpen,
            onDismissRequest = { addMenuOpen = false },
            containerColor = PanelSurfaceElevated
        ) {
            ModifierType.entries.forEach { type ->
                DropdownMenuItem(
                    text = { Text(type.label, color = TextPrimary, fontSize = 11.sp) },
                    onClick = { addMenuOpen = false; onAdd(type) }
                )
            }
        }
    }

    if (modifiers.isEmpty()) {
        Text(
            "Nenhum modificador ativo. A malha base permanece intacta.",
            color = TextMuted,
            fontSize = 9.sp,
            lineHeight = 12.sp
        )
    }

    modifiers.forEachIndexed { index, mod ->
        val countValue = remember(mod.id, mod.count) { mutableStateOf(mod.count.toFloat()) }
        val levelValue = remember(mod.id, mod.levels) { mutableStateOf(mod.levels.toFloat()) }
        val amountValue = remember(mod.id, mod.amount) { mutableStateOf(mod.amount) }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(4.dp))
                .background(PanelSurfaceElevated)
                .border(0.5.dp, PanelBorderLight, RoundedCornerShape(4.dp))
                .padding(5.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${index + 1}. ${mod.type.label}",
                    color = TextPrimary,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Icon(BlenderIcons.ChevronUp, "Subir", tint = TextSecondary, modifier = Modifier.size(13.dp).clickable { onMove(mod.id, -1) })
                Icon(BlenderIcons.ChevronDown, "Descer", tint = TextSecondary, modifier = Modifier.size(13.dp).clickable { onMove(mod.id, 1) })
                Spacer(Modifier.width(2.dp))
                Icon(BlenderIcons.Trash, "Remover", tint = Color(0xFFEF5350), modifier = Modifier.size(12.dp).clickable { onRemove(mod.id) })
            }
            when (mod.type) {
                ModifierType.MIRROR -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        listOf("X", "Y", "Z").forEachIndexed { axis, lbl ->
                            MiniActionChip(lbl, Modifier.weight(1f), active = mod.axis == axis) {
                                onUpdate(mod.id) { it.copy(axis = axis) }
                            }
                        }
                    }
                }
                ModifierType.ARRAY -> {
                    LabeledPropSlider("Cópias", countValue.value, 2f..8f) { v ->
                        countValue.value = v
                        onUpdate(mod.id) { it.copy(count = v.roundToInt().coerceIn(2, 8)) }
                    }
                }
                ModifierType.SUBSURF -> {
                    LabeledPropSlider("Níveis", levelValue.value, 1f..2f) { v ->
                        levelValue.value = v
                        onUpdate(mod.id) { it.copy(levels = v.roundToInt().coerceIn(1, 2)) }
                    }
                }
                ModifierType.SOLIDIFY, ModifierType.BEVEL -> {
                    val minV = if (mod.type == ModifierType.BEVEL) 0.05f else 0.005f
                    val maxV = if (mod.type == ModifierType.SOLIDIFY) 0.5f else 0.4f
                    LabeledPropSlider("Valor", amountValue.value, minV..maxV) { v ->
                        amountValue.value = v
                        onUpdate(mod.id) { it.copy(amount = v) }
                    }
                }
            }
        }
    }

    if (modifiers.isNotEmpty()) {
        MiniActionChip("Aplicar Modificadores", Modifier.fillMaxWidth(), onClick = onApply)
    }
}

@Composable
private fun MiniActionChip(
    label: String,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(22.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(if (active) AccentBlue else PanelSurfaceElevated)
            .border(0.5.dp, PanelBorderLight, RoundedCornerShape(3.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (active) Color.White else TextPrimary,
            fontSize = 9.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun MaterialSpherePreview(material: MaterialData, modifier: Modifier = Modifier) {
    val base = Color(material.colorArgb)
    Canvas(modifier = modifier.clip(CircleShape)) {
        val c = Offset(size.width * 0.34f, size.height * 0.30f)
        val r = size.minDimension * 0.5f
        val spec = if (material.roughness < 0.35f) Color.White else Color.White.copy(alpha = 0.5f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(spec, base, base.copy(alpha = material.opacity * 0.9f), Color(0xFF222222)),
                center = c,
                radius = r * 1.45f
            ),
            radius = r
        )
    }
}
