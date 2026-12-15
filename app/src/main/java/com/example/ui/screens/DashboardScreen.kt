package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.example.ui.theme.StudioBorderHighlight
import com.example.ui.theme.StudioBorderStrong
import com.example.ui.theme.StudioElevatedPanel
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioGlassDark
import com.example.ui.theme.StudioGradientBlueStart
import com.example.ui.theme.StudioGradientIndigoEnd
import com.example.ui.theme.StudioPanelBg
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioSurfaceTop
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
    RECENT("Recent"),
    NAME("Name"),
    MODIFIED("Modified")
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
    var sortMode by remember { mutableStateOf(SortMode.RECENT) }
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
            SortMode.RECENT -> list.sortedByDescending { it.updatedAt }
            SortMode.NAME -> list.sortedBy { it.name.lowercase() }
            SortMode.MODIFIED -> list.sortedByDescending { it.totalDurationSec }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(StudioBgPrimary),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Cinematic Studio Hero Card with custom 3D stage artwork
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = StudioPanelBg,
                border = BorderStroke(
                    width = 1.dp,
                    brush = Brush.linearGradient(
                        listOf(StudioAccentPrimary.copy(alpha = 0.55f), StudioBorder, StudioAccentSecondary.copy(alpha = 0.45f))
                    )
                ),
                shadowElevation = 8.dp
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    // Background 3D cinema studio artwork
                    Image(
                        painter = painterResource(id = R.drawable.img_studio_hero_banner_1797359201451),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.CenterEnd,
                        modifier = Modifier.matchParentSize()
                    )
                    // Directional scrims preserve camera art on right while ensuring crisp text legibility on left
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.horizontalGradient(
                                    0.0f to Color(0xF00B0E16),
                                    0.52f to Color(0xCC0D111C),
                                    1.0f to Color(0x450B0D12)
                                )
                            )
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.verticalGradient(
                                    0.0f to Color(0x330B0D12),
                                    0.60f to Color(0x880B0E16),
                                    1.0f to Color(0xEE0B0E16)
                                )
                            )
                    )

                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(11.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(11.dp),
                                color = StudioAccentPrimary.copy(alpha = 0.24f),
                                border = BorderStroke(1.dp, StudioAccentPrimary.copy(alpha = 0.65f))
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.MovieCreation,
                                    contentDescription = "3D Story Studio",
                                    tint = Color.White,
                                    modifier = Modifier.padding(8.dp).size(22.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "3D STORY STUDIO",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        letterSpacing = 1.4.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = StudioAccentPrimary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = stringResource(R.string.dashboard_welcome_title),
                                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                    color = StudioTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.dashboard_welcome_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = StudioTextSecondary.copy(alpha = 0.95f)
                        )
                        // Responsive Primary Action Row — Import button never wraps or clips on narrow phones
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth().padding(top = 2.dp)) {
                            val stackButtons = maxWidth < 304.dp
                            val primaryCtaGradient = Brush.horizontalGradient(
                                listOf(StudioGradientBlueStart, StudioGradientIndigoEnd)
                            )
                            if (stackButtons) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(primaryCtaGradient)
                                            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(12.dp))
                                            .clickable { onCreateFromTemplate("blank") }
                                            .testTag("dashboard_new_project_button"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.padding(horizontal = 14.dp)
                                        ) {
                                            Icon(Icons.Filled.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                            Text(
                                                text = stringResource(R.string.action_new_project),
                                                color = Color.White,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = onImportProject,
                                        colors = ButtonDefaults.outlinedButtonColors(containerColor = StudioGlassDark),
                                        border = BorderStroke(1.dp, StudioBorderStrong),
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("dashboard_import_button")
                                    ) {
                                        Icon(Icons.Outlined.FileUpload, contentDescription = null, tint = StudioTextPrimary, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "Import",
                                            color = StudioTextPrimary,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            } else {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(primaryCtaGradient)
                                            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(12.dp))
                                            .clickable { onCreateFromTemplate("blank") }
                                            .testTag("dashboard_new_project_button"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.padding(horizontal = 12.dp)
                                        ) {
                                            Icon(Icons.Filled.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                            Text(
                                                text = stringResource(R.string.action_new_project),
                                                color = Color.White,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = onImportProject,
                                        colors = ButtonDefaults.outlinedButtonColors(containerColor = StudioGlassDark),
                                        border = BorderStroke(1.dp, StudioBorderStrong),
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .widthIn(min = 112.dp)
                                            .height(48.dp)
                                            .testTag("dashboard_import_button")
                                    ) {
                                        Icon(Icons.Outlined.FileUpload, contentDescription = null, tint = StudioTextPrimary, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "Import",
                                            color = StudioTextPrimary,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(
                                            StudioAccentSecondary.copy(alpha = 0.22f),
                                            StudioAccentPrimary.copy(alpha = 0.14f)
                                        )
                                    )
                                )
                                .border(
                                    1.dp,
                                    Brush.horizontalGradient(
                                        listOf(StudioAccentSecondary.copy(alpha = 0.85f), StudioAccentPrimary.copy(alpha = 0.55f))
                                    ),
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { showAiImportDialog = true }
                                .testTag("dashboard_paste_from_ai_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = StudioAccentSecondary, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "Paste from AI",
                                    color = StudioTextPrimary,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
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
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(end = 4.dp)
                ) {
                    items(quickTemplates, key = { it.id }) { tpl ->
                        Surface(
                            modifier = Modifier
                                .width(172.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onCreateFromTemplate(tpl.id) }
                                .testTag("template_${tpl.id}"),
                            shape = RoundedCornerShape(14.dp),
                            color = StudioPanelBg,
                            border = BorderStroke(
                                1.dp,
                                Brush.verticalGradient(listOf(StudioBorderStrong, StudioBorder))
                            ),
                            shadowElevation = 4.dp
                        ) {
                            Column(
                                modifier = Modifier.background(Brush.verticalGradient(listOf(StudioSurfaceTop, StudioPanelBg)))
                            ) {
                                Box(modifier = Modifier.fillMaxWidth().height(92.dp)) {
                                    EnvironmentThumbnailCanvas(
                                        preset = tpl.env,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Surface(
                                        modifier = Modifier.align(Alignment.TopEnd).padding(7.dp),
                                        shape = RoundedCornerShape(6.dp),
                                        color = StudioGlassDark,
                                        border = BorderStroke(1.dp, StudioBorderStrong)
                                    ) {
                                        Text(
                                            text = "9:16",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            color = StudioAccentPrimary,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier.padding(11.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = tpl.title,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = StudioBgSecondary,
                                border = BorderStroke(1.dp, StudioBorder),
                                modifier = Modifier
                                    .height(36.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        val next = (sortMode.ordinal + 1) % SortMode.entries.size
                                        sortMode = SortMode.entries[next]
                                    }
                                    .testTag("dashboard_sort_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        Icons.Outlined.Sort,
                                        contentDescription = "Sort projects",
                                        tint = StudioAccentPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = sortMode.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = StudioTextPrimary,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                            IconButton(
                                onClick = { isGridView = !isGridView },
                                modifier = Modifier.size(44.dp).testTag("dashboard_view_toggle")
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
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onOpen)
            .testTag("project_card_${project.id}"),
        shape = RoundedCornerShape(14.dp),
        color = StudioPanelBg,
        border = BorderStroke(
            1.dp,
            Brush.verticalGradient(listOf(StudioBorderStrong, StudioBorder))
        ),
        shadowElevation = 4.dp
    ) {
        if (compact) {
            Column(
                modifier = Modifier.background(Brush.verticalGradient(listOf(StudioSurfaceTop, StudioPanelBg)))
            ) {
                Box(modifier = Modifier.fillMaxWidth().height(104.dp)) {
                    EnvironmentThumbnailCanvas(project.activeEnvironment, Modifier.fillMaxSize())
                    Surface(
                        modifier = Modifier.align(Alignment.TopStart).padding(7.dp),
                        shape = RoundedCornerShape(6.dp),
                        color = StudioGlassDark,
                        border = BorderStroke(1.dp, StudioBorderStrong)
                    ) {
                        Text(
                            text = project.exportSettings.resolution.aspectLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Medium
                            ),
                            color = StudioTextPrimary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Surface(
                        modifier = Modifier.align(Alignment.BottomEnd).padding(7.dp),
                        shape = RoundedCornerShape(6.dp),
                        color = StudioGlassDark,
                        border = BorderStroke(1.dp, StudioSuccess.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = formatTimecode(project.totalDurationSec),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = StudioSuccess,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Column(modifier = Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = project.name,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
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
                modifier = Modifier
                    .background(Brush.verticalGradient(listOf(StudioSurfaceTop, StudioPanelBg)))
                    .padding(11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                EnvironmentThumbnailCanvas(
                    preset = project.activeEnvironment,
                    modifier = Modifier
                        .size(width = 92.dp, height = 68.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, StudioBorderStrong, RoundedCornerShape(10.dp))
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        project.name,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = StudioTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${project.activeEnvironment.displayName} · ${formatTimecode(project.totalDurationSec)} · ${project.exportSettings.resolution.aspectLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text("Updated $dateStr", style = MaterialTheme.typography.labelSmall, color = StudioTextMuted)
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = StudioAccentPrimary.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, StudioAccentPrimary.copy(alpha = 0.45f)),
                    modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).clickable(onClick = onOpen)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = "Open project", tint = StudioAccentPrimary, modifier = Modifier.size(20.dp))
                    }
                }
                Box {
                    IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(36.dp)) {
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
