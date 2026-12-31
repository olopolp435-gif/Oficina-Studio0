package com.example.editor.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.editor.ProjectTemplate
import com.example.editor.components.BlenderIcons
import com.example.editor.components.useDesktopWorkspace
import com.example.projects.ProjectEntity
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentBlueBright
import com.example.ui.theme.BgDeep
import com.example.ui.theme.HeaderBg
import com.example.ui.theme.InputBg
import com.example.ui.theme.InputBorder
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.PanelBorder
import com.example.ui.theme.PanelBorderLight
import com.example.ui.theme.PanelDivider
import com.example.ui.theme.PanelSurface
import com.example.ui.theme.PanelSurfaceElevated
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Dedicated full-screen Start / Home screen for Oficina Studio.
 * Replaces blocking floating modals with a clean, neutral-gray workspace launcher
 * that adapts distinctly between Desktop (sidebar + multi-column content) and Mobile
 * (compact touch-first scrollable layout).
 */
@Composable
fun HomeScreen(
    currentProjectName: String,
    currentObjectCount: Int,
    currentTriangleCount: Int,
    recentProjects: List<ProjectEntity>,
    hasActiveSession: Boolean,
    onCreateFromTemplate: (ProjectTemplate, String) -> Unit,
    onOpenProject: (String) -> Unit,
    onDuplicateProject: (String) -> Unit,
    onDeleteProject: (String) -> Unit,
    onOpenProjectsManager: () -> Unit,
    onImportFile: () -> Unit,
    onOpenSettings: () -> Unit,
    onContinueEditor: () -> Unit
) {
    val isDesktop = useDesktopWorkspace()
    var showNewProjectDialog by remember { mutableStateOf(false) }
    var selectedTemplate by remember { mutableStateOf(ProjectTemplate.DEFAULT_CUBE) }
    var projectNameInput by remember { mutableStateOf("") }
    val dateFmt = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDeep)
    ) {
        // Top Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .background(HeaderBg)
                .border(0.5.dp, PanelBorder)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                BlenderIcons.ObjectMode,
                contentDescription = null,
                tint = TextPrimary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = "Uy Studio",
                color = TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = if (isDesktop) "Modo Desktop" else "Modo Mobile",
                color = TextMuted,
                fontSize = 10.sp,
                fontFamily = JetBrainsMonoFamily
            )

            Spacer(Modifier.weight(1f))

            if (hasActiveSession) {
                HomeHeaderButton(
                    icon = BlenderIcons.ChevronRight,
                    label = "Voltar ao Editor",
                    active = true,
                    testTag = "home_continue_editor",
                    onClick = onContinueEditor
                )
            }

            HomeHeaderButton(
                icon = BlenderIcons.Settings,
                label = if (isDesktop) "Configurações" else "",
                active = false,
                testTag = "home_open_settings",
                onClick = onOpenSettings
            )
        }

        // Main Responsive Content
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val useTwoColumns = isDesktop || maxWidth >= 760.dp

            if (useTwoColumns) {
                Row(modifier = Modifier.fillMaxSize()) {
                    // Desktop Left Action Sidebar
                    Column(
                        modifier = Modifier
                            .width(232.dp)
                            .fillMaxHeight()
                            .background(PanelSurface)
                            .border(0.5.dp, PanelBorder)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Iniciar",
                            color = TextMuted,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )

                        HomeSidebarAction(
                            icon = BlenderIcons.Plus,
                            label = "Novo Projeto",
                            primary = true,
                            testTag = "home_new_project_button"
                        ) {
                            selectedTemplate = ProjectTemplate.DEFAULT_CUBE
                            projectNameInput = ""
                            showNewProjectDialog = true
                        }
                        HomeSidebarAction(
                            icon = BlenderIcons.FolderOpen,
                            label = "Abrir Projeto",
                            testTag = "home_open_project_button",
                            onClick = onOpenProjectsManager
                        )
                        HomeSidebarAction(
                            icon = BlenderIcons.Upload,
                            label = "Importar Arquivo 3D",
                            testTag = "home_import_file_button",
                            onClick = onImportFile
                        )

                        HorizontalDivider(color = PanelDivider, modifier = Modifier.padding(vertical = 4.dp))

                        Text(
                            text = "Sessão Atual",
                            color = TextMuted,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(4.dp))
                                .background(InputBg)
                                .border(0.5.dp, PanelBorderLight, RoundedCornerShape(4.dp))
                                .clickable(onClick = onContinueEditor)
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = currentProjectName,
                                color = TextPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "$currentObjectCount obj • $currentTriangleCount tris",
                                color = TextMuted,
                                fontSize = 9.sp,
                                fontFamily = JetBrainsMonoFamily
                            )
                        }

                        Spacer(Modifier.weight(1f))

                        HomeSidebarAction(
                            icon = BlenderIcons.Settings,
                            label = "Configurações",
                            testTag = "home_sidebar_settings_button",
                            onClick = onOpenSettings
                        )
                    }

                    // Desktop Right Main Area: Templates + Recent Projects
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        TemplatesSection(
                            isDesktop = true,
                            onSelectTemplate = { tmpl ->
                                onCreateFromTemplate(tmpl, "")
                            }
                        )

                        HorizontalDivider(color = PanelDivider)

                        RecentProjectsSection(
                            projects = recentProjects,
                            dateFmt = dateFmt,
                            onOpen = onOpenProject,
                            onDuplicate = onDuplicateProject,
                            onDelete = onDeleteProject,
                            onOpenAll = onOpenProjectsManager
                        )
                    }
                }
            } else {
                // Dedicated Mobile Layout (clean stacked scrollable sections)
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Quick Actions 2x2 Grid
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Ações Rápidas",
                            color = TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            HomeCompactActionTile(
                                icon = BlenderIcons.Plus,
                                label = "Novo Projeto",
                                primary = true,
                                modifier = Modifier.weight(1f),
                                testTag = "home_new_project_button"
                            ) {
                                selectedTemplate = ProjectTemplate.DEFAULT_CUBE
                                projectNameInput = ""
                                showNewProjectDialog = true
                            }
                            HomeCompactActionTile(
                                icon = BlenderIcons.FolderOpen,
                                label = "Abrir Projeto",
                                modifier = Modifier.weight(1f),
                                testTag = "home_open_project_button",
                                onClick = onOpenProjectsManager
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            HomeCompactActionTile(
                                icon = BlenderIcons.Upload,
                                label = "Importar 3D",
                                modifier = Modifier.weight(1f),
                                testTag = "home_import_file_button",
                                onClick = onImportFile
                            )
                            HomeCompactActionTile(
                                icon = BlenderIcons.Settings,
                                label = "Configurações",
                                modifier = Modifier.weight(1f),
                                testTag = "home_mobile_settings_button",
                                onClick = onOpenSettings
                            )
                        }
                    }

                    HorizontalDivider(color = PanelDivider)

                    TemplatesSection(
                        isDesktop = false,
                        onSelectTemplate = { tmpl ->
                            onCreateFromTemplate(tmpl, "")
                        }
                    )

                    HorizontalDivider(color = PanelDivider)

                    RecentProjectsSection(
                        projects = recentProjects,
                        dateFmt = dateFmt,
                        onOpen = onOpenProject,
                        onDuplicate = onDuplicateProject,
                        onDelete = onDeleteProject,
                        onOpenAll = onOpenProjectsManager
                    )
                }
            }
        }
    }

    if (showNewProjectDialog) {
        Dialog(onDismissRequest = { showNewProjectDialog = false }) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = PanelSurface,
                border = BorderStroke(1.dp, PanelBorderLight),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(BlenderIcons.Plus, null, tint = TextSecondary, modifier = Modifier.size(16.dp))
                        Text("Novo Projeto", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    HorizontalDivider(color = PanelDivider)

                    OutlinedTextField(
                        value = projectNameInput,
                        onValueChange = { projectNameInput = it },
                        label = { Text("Nome do projeto", fontSize = 10.sp) },
                        placeholder = { Text(selectedTemplate.title, fontSize = 11.sp, color = TextMuted) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AccentBlue,
                            unfocusedBorderColor = InputBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedLabelColor = TextSecondary,
                            unfocusedLabelColor = TextMuted,
                            focusedContainerColor = InputBg,
                            unfocusedContainerColor = InputBg,
                            cursorColor = AccentBlueBright
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text("Modelo inicial", color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        ProjectTemplate.entries.forEach { tmpl ->
                            val isSel = tmpl == selectedTemplate
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (isSel) AccentBlue else PanelSurfaceElevated)
                                    .border(
                                        0.75.dp,
                                        if (isSel) AccentBlueBright else PanelBorderLight,
                                        RoundedCornerShape(4.dp)
                                    )
                                    .clickable { selectedTemplate = tmpl }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    templateIcon(tmpl),
                                    null,
                                    tint = if (isSel) Color.White else TextSecondary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        tmpl.title,
                                        color = if (isSel) Color.White else TextPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        tmpl.subtitle,
                                        color = if (isSel) Color.White.copy(alpha = 0.8f) else TextMuted,
                                        fontSize = 9.sp
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                    ) {
                        HomeHeaderButton(
                            icon = BlenderIcons.Close,
                            label = "Cancelar",
                            active = false,
                            testTag = "home_cancel_new_project"
                        ) { showNewProjectDialog = false }
                        HomeHeaderButton(
                            icon = BlenderIcons.Check,
                            label = "Criar",
                            active = true,
                            testTag = "home_confirm_new_project"
                        ) {
                            showNewProjectDialog = false
                            onCreateFromTemplate(selectedTemplate, projectNameInput.trim())
                        }
                    }
                }
            }
        }
    }
}

private fun templateIcon(template: ProjectTemplate): ImageVector = when (template) {
    ProjectTemplate.DEFAULT_CUBE -> BlenderIcons.ObjectMode
    ProjectTemplate.SCULPT_SPHERE -> BlenderIcons.Brush
    ProjectTemplate.RENDER_STUDIO -> BlenderIcons.RenderSettings
    ProjectTemplate.ROBLOX_ANIMATION -> BlenderIcons.PersonRig
}

@Composable
private fun TemplatesSection(
    isDesktop: Boolean,
    onSelectTemplate: (ProjectTemplate) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "Modelos de Projeto",
            color = TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
        val rows = if (isDesktop) ProjectTemplate.entries.chunked(2) else ProjectTemplate.entries.chunked(2)
        rows.forEach { rowItems ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                rowItems.forEach { tmpl ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = if (isDesktop) 96.dp else 78.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(PanelSurface)
                            .border(0.75.dp, PanelBorderLight, RoundedCornerShape(6.dp))
                            .clickable { onSelectTemplate(tmpl) }
                            .padding(12.dp)
                            .testTag("home_template_${tmpl.name.lowercase()}"),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(PanelSurfaceElevated)
                                    .border(0.5.dp, PanelBorderLight, RoundedCornerShape(4.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    templateIcon(tmpl),
                                    contentDescription = tmpl.title,
                                    tint = TextPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = tmpl.title,
                                color = TextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = tmpl.subtitle,
                            color = TextSecondary,
                            fontSize = 10.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentProjectsSection(
    projects: List<ProjectEntity>,
    dateFmt: SimpleDateFormat,
    onOpen: (String) -> Unit,
    onDuplicate: (String) -> Unit,
    onDelete: (String) -> Unit,
    onOpenAll: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Projetos Recentes",
                color = TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            if (projects.isNotEmpty()) {
                Text(
                    text = "Gerenciar todos",
                    color = TextSecondary,
                    fontSize = 10.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(3.dp))
                        .clickable(onClick = onOpenAll)
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                )
            }
        }

        if (projects.isEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(PanelSurface)
                    .border(0.5.dp, PanelBorderLight, RoundedCornerShape(6.dp))
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(BlenderIcons.FolderOpen, null, tint = TextMuted, modifier = Modifier.size(18.dp))
                Column {
                    Text("Nenhum projeto salvo ainda", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    Text("Crie um projeto a partir de um modelo ou importe um arquivo .obj, .stl, .gltf, .glb ou .f3d.", color = TextMuted, fontSize = 10.sp)
                }
            }
        } else {
            projects.take(8).forEach { p ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(4.dp))
                        .background(PanelSurface)
                        .border(0.5.dp, PanelBorderLight, RoundedCornerShape(4.dp))
                        .clickable { onOpen(p.id) }
                        .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
                        .testTag("home_recent_${p.id}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(BlenderIcons.ObjectMode, null, tint = TextSecondary, modifier = Modifier.size(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = p.name,
                            color = TextPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${p.objectCount} obj • ${p.triangleCount} tris • ${dateFmt.format(Date(p.updatedAtMs))}",
                            color = TextMuted,
                            fontSize = 9.sp,
                            fontFamily = JetBrainsMonoFamily
                        )
                    }
                    IconButton(onClick = { onDuplicate(p.id) }) {
                        Icon(BlenderIcons.Copy, "Duplicar projeto", tint = TextSecondary, modifier = Modifier.size(15.dp))
                    }
                    IconButton(onClick = { onDelete(p.id) }) {
                        Icon(BlenderIcons.Trash, "Excluir projeto", tint = StatusDanger, modifier = Modifier.size(15.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeSidebarAction(
    icon: ImageVector,
    label: String,
    primary: Boolean = false,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 38.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (primary) AccentBlue else PanelSurfaceElevated)
            .border(0.75.dp, if (primary) AccentBlueBright else PanelBorderLight, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(icon, null, tint = if (primary) Color.White else TextSecondary, modifier = Modifier.size(15.dp))
        Text(
            text = label,
            color = if (primary) Color.White else TextPrimary,
            fontSize = 11.sp,
            fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun HomeCompactActionTile(
    icon: ImageVector,
    label: String,
    primary: Boolean = false,
    modifier: Modifier = Modifier,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (primary) AccentBlue else PanelSurfaceElevated)
            .border(0.75.dp, if (primary) AccentBlueBright else PanelBorderLight, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(icon, null, tint = if (primary) Color.White else TextSecondary, modifier = Modifier.size(16.dp))
        Text(
            text = label,
            color = if (primary) Color.White else TextPrimary,
            fontSize = 11.sp,
            fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun HomeHeaderButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .heightIn(min = 32.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (active) AccentBlue else PanelSurfaceElevated)
            .border(0.75.dp, if (active) AccentBlueBright else PanelBorderLight, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = if (label.isEmpty()) 8.dp else 10.dp, vertical = 6.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, label.ifEmpty { "Configurações" }, tint = if (active) Color.White else TextSecondary, modifier = Modifier.size(14.dp))
        if (label.isNotEmpty()) {
            Text(
                text = label,
                color = if (active) Color.White else TextPrimary,
                fontSize = 11.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}
