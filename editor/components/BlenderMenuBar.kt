package com.example.editor.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.EditorScreen
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentBlueBright
import com.example.ui.theme.HeaderBg
import com.example.ui.theme.InputBg
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.PanelBorder
import com.example.ui.theme.PanelBorderLight
import com.example.ui.theme.PanelDivider
import com.example.ui.theme.PanelSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Real desktop horizontal menu bar (Blender-style):
 * Arquivo, Editar, Renderizar, Janela, Ajuda.
 * Uses anchored DropdownMenus rather than centered floating modal cards.
 */
@Composable
fun BlenderMenuBar(
    projectName: String,
    canUndo: Boolean,
    canRedo: Boolean,
    hasActiveObject: Boolean,
    showLeftRail: Boolean,
    showOutliner: Boolean,
    showProperties: Boolean,
    showTimeline: Boolean,
    isMaximized: Boolean,
    onNewProject: () -> Unit,
    onOpenProjects: () -> Unit,
    onSaveProject: () -> Unit,
    onRequestImport: () -> Unit,
    onOpenImportExport: () -> Unit,
    onOpenHome: () -> Unit,
    onOpenSettings: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onOpenHistory: () -> Unit,
    onSelectAll: () -> Unit,
    onSelectNone: () -> Unit,
    onInvertSelection: () -> Unit,
    onDuplicateActive: () -> Unit,
    onDeleteActive: () -> Unit,
    onSelectWorkspace: (EditorScreen) -> Unit,
    onToggleLeftRail: () -> Unit,
    onToggleOutliner: () -> Unit,
    onToggleProperties: () -> Unit,
    onToggleTimeline: () -> Unit,
    onToggleMaximize: () -> Unit,
    onOpenShortcuts: () -> Unit,
    onOpenMcp: () -> Unit,
    onOpenAbout: () -> Unit,
    modifier: Modifier = Modifier
) {
    var openMenu by remember { mutableStateOf<String?>(null) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(24.dp)
            .background(Color(0xFF1E1E1E))
            .border(width = 0.5.dp, color = PanelBorder)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        // Subtle brand mark (non-clickable so navigation stays strictly inside Arquivo menu)
        Row(
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = BlenderIcons.ObjectMode,
                contentDescription = "Uy Studio",
                tint = TextPrimary,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = "Uy Studio",
                color = TextPrimary,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }

        Spacer(modifier = Modifier.width(4.dp))

        // Arquivo
        MenuBarTrigger(
            label = "Arquivo",
            expanded = openMenu == "arquivo",
            testTag = "menu_arquivo",
            onClick = { openMenu = if (openMenu == "arquivo") null else "arquivo" }
        ) {
            DropdownMenu(
                expanded = openMenu == "arquivo",
                onDismissRequest = { openMenu = null },
                containerColor = PanelSurfaceElevated
            ) {
                MenuActionItem("Novo Projeto", BlenderIcons.Plus) { openMenu = null; onNewProject() }
                MenuActionItem("Abrir Projeto...", BlenderIcons.FolderOpen) { openMenu = null; onOpenProjects() }
                MenuActionItem("Salvar", BlenderIcons.Save) { openMenu = null; onSaveProject() }
                MenuActionItem("Salvar Como...", BlenderIcons.Copy) { openMenu = null; onOpenProjects() }
                HorizontalDivider(color = PanelDivider)
                MenuActionItem("Importar (OBJ / STL / GLB)...", BlenderIcons.Upload) { openMenu = null; onRequestImport() }
                MenuActionItem("Exportar...", BlenderIcons.Download) { openMenu = null; onOpenImportExport() }
                HorizontalDivider(color = PanelDivider)
                MenuActionItem("Tela Inicial", BlenderIcons.Home) { openMenu = null; onOpenHome() }
                MenuActionItem("Configurações", BlenderIcons.Settings) { openMenu = null; onOpenSettings() }
            }
        }

        // Editar
        MenuBarTrigger(
            label = "Editar",
            expanded = openMenu == "editar",
            testTag = "menu_editar",
            onClick = { openMenu = if (openMenu == "editar") null else "editar" }
        ) {
            DropdownMenu(
                expanded = openMenu == "editar",
                onDismissRequest = { openMenu = null },
                containerColor = PanelSurfaceElevated
            ) {
                MenuActionItem("Desfazer", BlenderIcons.Undo, enabled = canUndo) { openMenu = null; onUndo() }
                MenuActionItem("Refazer", BlenderIcons.Redo, enabled = canRedo) { openMenu = null; onRedo() }
                MenuActionItem("Histórico...", BlenderIcons.History) { openMenu = null; onOpenHistory() }
                HorizontalDivider(color = PanelDivider)
                MenuActionItem("Selecionar Todos", BlenderIcons.SelectBox) { openMenu = null; onSelectAll() }
                MenuActionItem("Desselecionar Tudo", BlenderIcons.Close) { openMenu = null; onSelectNone() }
                MenuActionItem("Inverter Seleção", BlenderIcons.Refresh) { openMenu = null; onInvertSelection() }
                HorizontalDivider(color = PanelDivider)
                MenuActionItem("Duplicar Ativo", BlenderIcons.Copy, enabled = hasActiveObject) { openMenu = null; onDuplicateActive() }
                MenuActionItem("Excluir Ativo", BlenderIcons.Trash, enabled = hasActiveObject) { openMenu = null; onDeleteActive() }
                HorizontalDivider(color = PanelDivider)
                MenuActionItem("Preferências / Configurações", BlenderIcons.Settings) { openMenu = null; onOpenSettings() }
            }
        }

        // Renderizar
        MenuBarTrigger(
            label = "Renderizar",
            expanded = openMenu == "renderizar",
            testTag = "menu_renderizar",
            onClick = { openMenu = if (openMenu == "renderizar") null else "renderizar" }
        ) {
            DropdownMenu(
                expanded = openMenu == "renderizar",
                onDismissRequest = { openMenu = null },
                containerColor = PanelSurfaceElevated
            ) {
                MenuActionItem("Área de Renderização", BlenderIcons.RenderSettings) {
                    openMenu = null
                    onSelectWorkspace(EditorScreen.RENDER)
                }
                MenuActionItem("Área de Composição", BlenderIcons.Layers) {
                    openMenu = null
                    onSelectWorkspace(EditorScreen.COMPOSITING)
                }
            }
        }

        // Janela
        MenuBarTrigger(
            label = "Janela",
            expanded = openMenu == "janela",
            testTag = "menu_janela",
            onClick = { openMenu = if (openMenu == "janela") null else "janela" }
        ) {
            DropdownMenu(
                expanded = openMenu == "janela",
                onDismissRequest = { openMenu = null },
                containerColor = PanelSurfaceElevated
            ) {
                MenuCheckItem("Barra de Ferramentas", showLeftRail) {
                    openMenu = null
                    onToggleLeftRail()
                }
                MenuCheckItem("Outliner (Hierarquia)", showOutliner) {
                    openMenu = null
                    onToggleOutliner()
                }
                MenuCheckItem("Painel de Propriedades", showProperties) {
                    openMenu = null
                    onToggleProperties()
                }
                MenuCheckItem("Linha do Tempo (Timeline)", showTimeline) {
                    openMenu = null
                    onToggleTimeline()
                }
                HorizontalDivider(color = PanelDivider)
                MenuActionItem(
                    label = if (isMaximized) "Restaurar Painéis" else "Maximizar Viewport",
                    icon = if (isMaximized) BlenderIcons.Minimize else BlenderIcons.Maximize
                ) {
                    openMenu = null
                    onToggleMaximize()
                }
                MenuActionItem("Configurações", BlenderIcons.Settings) {
                    openMenu = null
                    onOpenSettings()
                }
            }
        }

        // Ajuda
        MenuBarTrigger(
            label = "Ajuda",
            expanded = openMenu == "ajuda",
            testTag = "menu_ajuda",
            onClick = { openMenu = if (openMenu == "ajuda") null else "ajuda" }
        ) {
            DropdownMenu(
                expanded = openMenu == "ajuda",
                onDismissRequest = { openMenu = null },
                containerColor = PanelSurfaceElevated
            ) {
                MenuActionItem("Atalhos de Teclado", BlenderIcons.Keyboard) { openMenu = null; onOpenShortcuts() }
                MenuActionItem("Integrações MCP", BlenderIcons.Hub) { openMenu = null; onOpenMcp() }
                HorizontalDivider(color = PanelDivider)
                MenuActionItem("Sobre o Uy Studio", BlenderIcons.Info) { openMenu = null; onOpenAbout() }
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        // Active project name on the right
        Text(
            text = projectName,
            color = TextMuted,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(end = 6.dp)
        )
    }
}

@Composable
private fun MenuBarTrigger(
    label: String,
    expanded: Boolean,
    testTag: String,
    onClick: () -> Unit,
    menuContent: @Composable () -> Unit
) {
    Box {
        Box(
            modifier = Modifier
                .height(22.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(if (expanded) AccentBlue else Color.Transparent)
                .clickable(onClick = onClick)
                .padding(horizontal = 7.dp)
                .testTag(testTag),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = if (expanded) Color.White else TextSecondary,
                fontSize = 10.sp,
                fontWeight = if (expanded) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1
            )
        }
        menuContent()
    }
}

@Composable
private fun MenuActionItem(
    label: String,
    icon: ImageVector,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    DropdownMenuItem(
        enabled = enabled,
        leadingIcon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) TextSecondary else TextMuted,
                modifier = Modifier.size(15.dp)
            )
        },
        text = {
            Text(
                text = label,
                color = if (enabled) TextPrimary else TextMuted,
                fontSize = 11.sp
            )
        },
        onClick = onClick,
        modifier = Modifier.height(34.dp)
    )
}

@Composable
private fun MenuCheckItem(
    label: String,
    checked: Boolean,
    onToggle: () -> Unit
) {
    DropdownMenuItem(
        leadingIcon = {
            DesktopCheckboxBox(
                checked = checked,
                checkedColor = AccentBlue,
                boxSize = 14.dp
            )
        },
        text = {
            Text(text = label, color = TextPrimary, fontSize = 11.sp)
        },
        onClick = onToggle,
        modifier = Modifier.height(34.dp)
    )
}

@Composable
fun KeyboardShortcutsDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PanelSurfaceElevated,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(BlenderIcons.Keyboard, null, tint = AccentBlueBright, modifier = Modifier.size(18.dp))
                Text("Controles e Atalhos", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ShortcutLine("Arrastar na Viewport", "Orbitar câmera 3D")
                ShortcutLine("Dois dedos / Modo Pan", "Mover (Pan) e Zoom")
                ShortcutLine("Toque no objeto", "Selecionar / Gizmo")
                ShortcutLine("Gizmo XYZ (canto sup. dir.)", "Vistas Frontal / Topo / Direita")
                ShortcutLine("Divisórias dos painéis", "Redimensionar Outliner, Propriedades e Timeline")
                ShortcutLine("Barra Esquerda", "Transformação e ferramentas de modelagem")
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Fechar", color = AccentBlueBright)
            }
        }
    )
}

@Composable
private fun ShortcutLine(keyLabel: String, description: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(3.dp),
            color = InputBg,
            border = BorderStroke(0.5.dp, PanelBorderLight)
        ) {
            Text(
                text = keyLabel,
                color = TextPrimary,
                fontSize = 10.sp,
                fontFamily = JetBrainsMonoFamily,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = description,
            color = TextSecondary,
            fontSize = 10.sp,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
fun AboutStudioDialog(
    projectName: String,
    objectCount: Int,
    polygonCount: Int,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PanelSurfaceElevated,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(BlenderIcons.Info, null, tint = AccentBlueBright, modifier = Modifier.size(18.dp))
                Text("Uy Studio", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "Editor 3D em OpenGL ES 2.0 com modelagem, escultura, UV, materiais, sombreamento, animação, renderização e composição.",
                    color = TextSecondary,
                    fontSize = 11.sp
                )
                HorizontalDivider(color = PanelDivider, modifier = Modifier.padding(vertical = 4.dp))
                Text("Projeto ativo: $projectName", color = TextPrimary, fontSize = 11.sp)
                Text("Objetos na cena: $objectCount", color = TextSecondary, fontSize = 10.sp, fontFamily = JetBrainsMonoFamily)
                Text("Polígonos totais: $polygonCount", color = TextSecondary, fontSize = 10.sp, fontFamily = JetBrainsMonoFamily)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Fechar", color = AccentBlueBright)
            }
        }
    )
}
