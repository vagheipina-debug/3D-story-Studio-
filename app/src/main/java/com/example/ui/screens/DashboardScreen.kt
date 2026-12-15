package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.MovieCreation
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AiImportFocus
import com.example.model.AiImportPreview
import com.example.model.EnvironmentPreset
import com.example.model.StoryProject
import com.example.ui.components.AiImportDialog
import com.example.ui.components.EnvironmentThumbnailCanvas
import com.example.ui.components.StudioPanel
import com.example.ui.components.StudioSectionTitle
import com.example.ui.components.formatTimecode
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.StudioAccentPrimary
import com.example.ui.theme.StudioAccentSecondary
import com.example.ui.theme.StudioBgPrimary
import com.example.ui.theme.StudioBgSecondary
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioElevatedPanel
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioPanelBg
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioTextMuted
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class QuickStartTemplate(
    val id: String,
    val title: String,
    val subtitle: String,
    val env: EnvironmentPreset
)

private enum class SortMode(val label: String) {
    MODIFIED("Recent"),
    NAME("Name"),
    DURATION("Duration")
}

@Composable
fun DashboardScreen(
    projects: List<StoryProject>,
    onOpenProject: (StoryProject) -> Unit,
    onCreateFromTemplate: (String) -> Unit,
    onCreateFromAi: (AiImportPreview, Set<String>) -> Unit = { _, _ -> },
    onNotify: (String) -> Unit = {},
    onImportProject: () -> Unit,
    onDuplicateProject: (StoryProject) -> Unit,
    onRenameProject: (StoryProject, String) -> Unit,
    onDeleteProject: (StoryProject) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var isGridView by remember { mutableStateOf(true) }
    var sortMode by remember { mutableStateOf(SortMode.MODIFIED) }
    var renameTarget by remember { mutableStateOf<StoryProject?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<StoryProject?>(null) }
    var showAiImportDialog by remember { mutableStateOf(false) }

    val quickTemplates = remember {
        listOf(
            QuickStartTemplate("blank", "Blank Project", "Empty stage + 2 actors", EnvironmentPreset.CUSTOM_EMPTY),
            QuickStartTemplate("town_square", "Town Square Story", "Hindi/EN sunset reel", EnvironmentPreset.TOWN_SQUARE),
            QuickStartTemplate("school", "School Story", "Campus dialogue scene", EnvironmentPreset.SCHOOL),
            QuickStartTemplate("police", "Police Station Story", "Interrogation drama", EnvironmentPreset.POLICE_STATION)
        )
    }

    val filteredProjects = remember(projects, searchQuery, sortMode) {
        val q = searchQuery.trim().lowercase()
        val list = if (q.isEmpty()) projects else projects.filter {
            it.name.lowercase().contains(q) ||
                it.description.lowercase().contains(q) ||
                it.activeEnvironment.displayName.lowercase().contains(q)
        }
        when (sortMode) {
            SortMode.MODIFIED -> list.sortedByDescending { it.updatedAt }
            SortMode.NAME -> list.sortedBy { it.name.lowercase() }
            SortMode.DURATION -> list.sortedByDescending { it.totalDurationSec }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(StudioBgPrimary),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Hero Header
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF172038), StudioPanelBg, Color(0xFF1F1A36))
                        )
                    )
                    .padding(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = StudioAccentPrimary.copy(alpha = 0.2f),
                            border = BorderStroke(1.dp, StudioAccentPrimary.copy(alpha = 0.5f))
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.MovieCreation,
                                contentDescription = "3D Story Studio",
                                tint = StudioAccentPrimary,
                                modifier = Modifier.padding(8.dp).size(22.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "3D STORY STUDIO",
                                style = MaterialTheme.typography.labelMedium,
                                color = StudioAccentPrimary
                            )
                            Text(
                                text = stringResource(R.string.dashboard_welcome_title),
                                style = MaterialTheme.typography.headlineMedium,
                                color = StudioTextPrimary
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.dashboard_welcome_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = StudioTextSecondary
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp)
                    ) {
                        Button(
                            onClick = { onCreateFromTemplate("blank") },
                            colors = ButtonDefaults.buttonColors(containerColor = StudioAccentPrimary),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("dashboard_new_project_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.action_new_project),
                                color = StudioBgPrimary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = onImportProject,
                            border = BorderStroke(1.dp, StudioBorder),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("dashboard_import_button")
                        ) {
                            Icon(Icons.Outlined.FileUpload, contentDescription = null, tint = StudioTextPrimary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Import",
                                color = StudioTextPrimary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = { showAiImportDialog = true },
                        border = BorderStroke(1.dp, StudioAccentSecondary),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("dashboard_paste_from_ai_button")
                    ) {
                        Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = StudioAccentSecondary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Paste from AI", color = StudioAccentSecondary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // Quick Start Templates
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                StudioSectionTitle(
                    title = "Quick Start Templates",
                    subtitle = "Launch a ready-to-direct 3D vertical story"
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(quickTemplates, key = { it.id }) { tpl ->
                        Surface(
                            modifier = Modifier
                                .width(164.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onCreateFromTemplate(tpl.id) }
                                .testTag("template_${tpl.id}"),
                            shape = RoundedCornerShape(12.dp),
                            color = StudioPanelBg,
                            border = BorderStroke(1.dp, StudioBorder)
                        ) {
                            Column {
                                EnvironmentThumbnailCanvas(
                                    preset = tpl.env,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(74.dp)
                                )
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = tpl.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = StudioTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = tpl.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = StudioTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Recent Projects Toolbar (Search + Sort + Grid/List Toggle)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                StudioSectionTitle(
                    title = "Recent Projects (${filteredProjects.size})",
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    val next = (sortMode.ordinal + 1) % SortMode.entries.size
                                    sortMode = SortMode.entries[next]
                                },
                                modifier = Modifier.testTag("dashboard_sort_button")
                            ) {
                                Icon(Icons.Outlined.Sort, contentDescription = "Sort projects", tint = StudioTextSecondary)
                            }
                            Text(
                                text = sortMode.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = StudioTextSecondary
                            )
                            IconButton(
                                onClick = { isGridView = !isGridView },
                                modifier = Modifier.testTag("dashboard_view_toggle")
                            ) {
                                Icon(
                                    imageVector = if (isGridView) Icons.AutoMirrored.Outlined.ViewList else Icons.Outlined.GridView,
                                    contentDescription = "Toggle grid or list view",
                                    tint = StudioAccentPrimary
                                )
                            }
                        }
                    }
                )
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search projects, environments, scripts…", color = StudioTextMuted) },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = StudioTextSecondary) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = StudioBgSecondary,
                        unfocusedContainerColor = StudioBgSecondary,
                        focusedBorderColor = StudioAccentPrimary,
                        unfocusedBorderColor = StudioBorder,
                        focusedTextColor = StudioTextPrimary,
                        unfocusedTextColor = StudioTextPrimary
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dashboard_search_input")
                )
            }
        }

        if (filteredProjects.isEmpty()) {
            item {
                StudioPanel(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.MovieCreation,
                            contentDescription = null,
                            tint = StudioAccentSecondary,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = stringResource(R.string.empty_projects_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = StudioTextPrimary
                        )
                        Text(
                            text = stringResource(R.string.empty_projects_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = StudioTextSecondary
                        )
                    }
                }
            }
        } else if (isGridView) {
            val rows = filteredProjects.chunked(2)
            items(rows) { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    pair.forEach { proj ->
                        ProjectCard(
                            project = proj,
                            compact = true,
                            onOpen = { onOpenProject(proj) },
                            onRename = {
                                renameTarget = proj
                                renameInput = proj.name
                            },
                            onDuplicate = { onDuplicateProject(proj) },
                            onDelete = { deleteTarget = proj },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        } else {
            items(filteredProjects, key = { it.id }) { proj ->
                ProjectCard(
                    project = proj,
                    compact = false,
                    onOpen = { onOpenProject(proj) },
                    onRename = {
                        renameTarget = proj
                        renameInput = proj.name
                    },
                    onDuplicate = { onDuplicateProject(proj) },
                    onDelete = { deleteTarget = proj },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    // Rename Dialog
    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = StudioElevatedPanel,
            title = { Text("Rename Project", color = StudioTextPrimary) },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    singleLine = true,
                    label = { Text("Project title") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onRenameProject(target, renameInput)
                    renameTarget = null
                }) { Text("Save", color = StudioAccentPrimary) }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel", color = StudioTextSecondary) }
            }
        )
    }

    // Delete Confirmation Dialog
    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = StudioElevatedPanel,
            title = { Text("Delete Project?", color = StudioTextPrimary) },
            text = {
                Text(
                    "Permanently delete '${target.name}' and its timeline? Exported MP4 files remain unaffected.",
                    color = StudioTextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteProject(target)
                    deleteTarget = null
                }) { Text("Delete", color = StudioError) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel", color = StudioTextSecondary) }
            }
        )
    }

    if (showAiImportDialog) {
        AiImportDialog(
            existingCharacters = emptyList(),
            initialFocus = AiImportFocus.FULL_SCRIPT,
            onDismiss = { showAiImportDialog = false },
            onNotify = onNotify,
            onConfirmImport = { preview, _, createNewIds ->
                showAiImportDialog = false
                onCreateFromAi(preview, createNewIds)
            }
        )
    }
}

@Composable
private fun ProjectCard(
    project: StoryProject,
    compact: Boolean,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val dateStr = remember(project.updatedAt) {
        SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(project.updatedAt))
    }

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onOpen)
            .testTag("project_card_${project.id}"),
        shape = RoundedCornerShape(12.dp),
        color = StudioPanelBg,
        border = BorderStroke(1.dp, StudioBorder)
    ) {
        if (compact) {
            Column {
                Box(modifier = Modifier.fillMaxWidth().height(98.dp)) {
                    EnvironmentThumbnailCanvas(project.activeEnvironment, Modifier.fillMaxSize())
                    Surface(
                        modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
                        shape = RoundedCornerShape(6.dp),
                        color = Color(0xBB0B0D12)
                    ) {
                        Text(
                            text = project.exportSettings.resolution.aspectLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = StudioTextPrimary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Surface(
                        modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp),
                        shape = RoundedCornerShape(6.dp),
                        color = Color(0xBB0B0D12)
                    ) {
                        Text(
                            text = formatTimecode(project.totalDurationSec),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = StudioSuccess,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = project.name,
                            style = MaterialTheme.typography.titleSmall,
                            color = StudioTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Box {
                            IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Outlined.MoreVert, contentDescription = "Project options", tint = StudioTextSecondary, modifier = Modifier.size(18.dp))
                            }
                            ProjectOptionsMenu(menuExpanded, { menuExpanded = false }, onRename, onDuplicate, onDelete)
                        }
                    }
                    Text(
                        text = "${project.activeEnvironment.displayName} · ${project.characters.size} actors",
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Edited $dateStr",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioTextMuted
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                EnvironmentThumbnailCanvas(
                    preset = project.activeEnvironment,
                    modifier = Modifier.size(width = 88.dp, height = 64.dp).clip(RoundedCornerShape(8.dp))
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(project.name, style = MaterialTheme.typography.titleMedium, color = StudioTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${project.activeEnvironment.displayName} · ${formatTimecode(project.totalDurationSec)} · ${project.exportSettings.resolution.aspectLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioTextSecondary
                    )
                    Text("Updated $dateStr", style = MaterialTheme.typography.labelSmall, color = StudioTextMuted)
                }
                IconButton(onClick = onOpen) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = "Open project", tint = StudioAccentPrimary)
                }
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Outlined.MoreVert, contentDescription = "More options", tint = StudioTextSecondary)
                    }
                    ProjectOptionsMenu(menuExpanded, { menuExpanded = false }, onRename, onDuplicate, onDelete)
                }
            }
        }
    }
}

@Composable
private fun ProjectOptionsMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        containerColor = StudioElevatedPanel
    ) {
        DropdownMenuItem(
            text = { Text("Rename", color = StudioTextPrimary) },
            leadingIcon = { Icon(Icons.Outlined.DriveFileRenameOutline, contentDescription = null, tint = StudioTextSecondary) },
            onClick = { onDismiss(); onRename() }
        )
        DropdownMenuItem(
            text = { Text("Duplicate", color = StudioTextPrimary) },
            leadingIcon = { Icon(Icons.Outlined.ContentCopy, contentDescription = null, tint = StudioTextSecondary) },
            onClick = { onDismiss(); onDuplicate() }
        )
        DropdownMenuItem(
            text = { Text("Delete", color = StudioError) },
            leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null, tint = StudioError) },
            onClick = { onDismiss(); onDelete() }
        )
    }
}
