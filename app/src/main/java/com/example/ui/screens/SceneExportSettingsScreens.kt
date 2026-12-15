package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MovieFilter
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.CircleShape
import com.example.R
import com.example.data.ScenePackRegistry
import com.example.model.EnvironmentPreset
import com.example.model.LightingPreset
import com.example.model.PreviewQuality
import com.example.model.PropType
import com.example.model.ResolutionPreset
import com.example.model.SceneCategory
import com.example.model.SceneColorPalette
import com.example.model.SceneFilterMode
import com.example.model.ScenePackEntry
import com.example.model.SubtitleAlignment
import com.example.model.SubtitleFontChoice
import com.example.model.WeatherPreset
import com.example.ui.components.CollapsibleStudioSection
import com.example.ui.components.EnvironmentThumbnailCanvas
import com.example.ui.components.ProceduralLabDialog
import com.example.ui.components.ScenePackThumbnailCanvas
import com.example.ui.components.ScenePreviewDialog
import com.example.ui.components.StudioColorSwatches
import com.example.ui.components.StudioPanel
import com.example.ui.components.StudioSectionTitle
import com.example.ui.components.StudioSelectChip
import com.example.ui.components.StudioSliderRow
import com.example.ui.components.formatTimecode
import com.example.ui.components.parseHexColor
import com.example.ui.theme.DevanagariFontFamily
import com.example.ui.theme.GujaratiFontFamily
import com.example.ui.theme.InterFontFamily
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
import com.example.ui.theme.StudioWarning
import com.example.viewmodel.StudioDestination
import com.example.viewmodel.StudioUiState
import com.example.viewmodel.StudioViewModel
import java.io.File

@Composable
fun SceneLibraryScreen(
    state: StudioUiState,
    viewModel: StudioViewModel,
    modifier: Modifier = Modifier
) {
    val project = state.activeProject ?: return
    var searchQuery by remember { mutableStateOf("") }
    var filterMode by remember { mutableStateOf(SceneFilterMode.ALL) }
    var selectedCategory by remember { mutableStateOf<SceneCategory?>(null) }
    var previewEntry by remember { mutableStateOf<ScenePackEntry?>(null) }
    val filteredScenes = remember(searchQuery, filterMode, selectedCategory, state.favoriteSceneIds, state.recentSceneIds) {
        ScenePackRegistry.filter(
            query = searchQuery,
            selectedCategory = selectedCategory,
            filterMode = filterMode,
            favoriteIds = state.favoriteSceneIds,
            recentIds = state.recentSceneIds
        )
    }
    val totalSceneCount = remember { ScenePackRegistry.allEntries().size }
    val selectedProp = project.props.firstOrNull { it.id == state.selectedPropId }
    var showProceduralLab by remember { mutableStateOf(false) }

    if (showProceduralLab) {
        ProceduralLabDialog(
            onDismiss = { showProceduralLab = false },
            onAddToScene = { obj ->
                viewModel.addProceduralObject(obj)
                showProceduralLab = false
            }
        )
    }

    previewEntry?.let { entry ->
        ScenePreviewDialog(
            entry = entry,
            isFavorite = entry.id in state.favoriteSceneIds,
            onToggleFavorite = { viewModel.toggleFavoriteScene(entry.id) },
            onDismiss = { previewEntry = null },
            onApply = { light, weather ->
                viewModel.applyScenePack(entry, overrideLighting = light, overrideWeather = weather)
                previewEntry = null
            }
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(StudioBgPrimary),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            StudioPanel {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = StudioAccentSecondary, modifier = Modifier.size(18.dp))
                            Text("Procedural 3D Lab", style = MaterialTheme.typography.titleSmall, color = StudioTextPrimary, fontWeight = FontWeight.SemiBold)
                        }
                        Text(
                            "12 math presets · Cartesian, Polar, Spherical & Parametric · ${project.proceduralObjects.size} in scene",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioTextSecondary
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { showProceduralLab = true },
                        modifier = Modifier.testTag("open_procedural_lab_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = StudioAccentPrimary)
                    ) {
                        Text("Open Lab", style = MaterialTheme.typography.labelLarge)
                    }
                }
                if (project.proceduralObjects.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    project.proceduralObjects.forEach { obj ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = StudioElevatedPanel,
                            border = BorderStroke(1.dp, StudioBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(obj.name, style = MaterialTheme.typography.bodySmall, color = StudioTextPrimary, fontWeight = FontWeight.Medium)
                                    Text(
                                        "${obj.mode.displayName} · ${obj.materialPreset.displayName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StudioTextSecondary
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.toggleProceduralObjectVisibility(obj.id) },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(
                                        imageVector = if (obj.visible) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                                        contentDescription = if (obj.visible) "Hide object" else "Show object",
                                        tint = if (obj.visible) StudioAccentPrimary else StudioTextMuted
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.deleteProceduralObject(obj.id) },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "Delete object", tint = StudioError)
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            StudioSectionTitle(
                title = "Scene Pack Library ($totalSceneCount)",
                subtitle = "10 modular categories · tap any world to preview, customize lighting/weather & apply"
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search scenes (village, stadium, neon, beach...)", style = MaterialTheme.typography.bodySmall) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = StudioTextSecondary) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear search", tint = StudioTextSecondary)
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("scene_search_input"),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = StudioAccentPrimary,
                    unfocusedBorderColor = StudioBorder,
                    focusedTextColor = StudioTextPrimary,
                    unfocusedTextColor = StudioTextPrimary
                )
            )
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(SceneFilterMode.entries) { mode ->
                    val label = when (mode) {
                        SceneFilterMode.ALL -> "All ($totalSceneCount)"
                        SceneFilterMode.FAVORITES -> "Favorites (${state.favoriteSceneIds.size})"
                        SceneFilterMode.RECENT -> "Recent (${state.recentSceneIds.size})"
                    }
                    StudioSelectChip(
                        label = label,
                        selected = filterMode == mode,
                        accent = StudioAccentSecondary,
                        onClick = { filterMode = mode }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    StudioSelectChip(
                        label = "All Categories",
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null }
                    )
                }
                items(SceneCategory.entries) { cat ->
                    StudioSelectChip(
                        label = cat.displayName,
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat }
                    )
                }
            }
        }

        if (filteredScenes.isEmpty()) {
            item {
                StudioPanel {
                    Text(
                        "No scenes match your filter. Try clearing the search or choosing another category.",
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioTextSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
                    )
                }
            }
        } else {
            val pairs = filteredScenes.chunked(2)
            items(pairs) { rowEntries ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    rowEntries.forEach { entry ->
                        val isActive = state.activeScenePackId == entry.id ||
                            (state.activeScenePackId == null && project.activeEnvironment == entry.basePreset)
                        val isFav = entry.id in state.favoriteSceneIds
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { previewEntry = entry }
                                .testTag("scene_card_${entry.id}"),
                            shape = RoundedCornerShape(12.dp),
                            color = StudioPanelBg,
                            border = BorderStroke(if (isActive) 1.5.dp else 1.dp, if (isActive) StudioAccentPrimary else StudioBorder)
                        ) {
                            Column {
                                Box(modifier = Modifier.fillMaxWidth().height(92.dp)) {
                                    ScenePackThumbnailCanvas(entry, Modifier.matchParentSize())
                                    IconButton(
                                        onClick = { viewModel.toggleFavoriteScene(entry.id) },
                                        modifier = Modifier.align(Alignment.TopEnd).size(40.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isFav) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                            contentDescription = if (isFav) "Remove favorite" else "Favorite scene",
                                            tint = if (isFav) Color(0xFFFBBF24) else Color.White.copy(alpha = 0.85f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Surface(
                                        color = StudioBgPrimary.copy(alpha = 0.78f),
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier.align(Alignment.BottomStart).padding(6.dp)
                                    ) {
                                        Text(
                                            "${entry.defaultLighting.displayName} · ${entry.defaultWeather.displayName}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            fontSize = 10.sp,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(entry.name, style = MaterialTheme.typography.titleSmall, color = StudioTextPrimary, maxLines = 1)
                                    Text(
                                        entry.category.displayName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isActive) StudioAccentPrimary else StudioTextSecondary,
                                        maxLines = 1
                                    )
                                    Text(
                                        entry.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = StudioTextMuted,
                                        fontSize = 10.sp,
                                        maxLines = 2
                                    )
                                }
                            }
                        }
                    }
                    if (rowEntries.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }

        // Scene Color Palettes
        item {
            CollapsibleStudioSection(
                title = "Scene Color Palettes",
                subtitle = "Active: ${project.colorPalette.displayName}",
                initiallyExpanded = false
            ) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(SceneColorPalette.entries) { pal ->
                        val selected = project.colorPalette == pal
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) StudioAccentSecondary.copy(alpha = 0.2f) else StudioElevatedPanel,
                            border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) StudioAccentSecondary else StudioBorder),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { viewModel.applyColorPalette(pal) }
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(pal.displayName, style = MaterialTheme.typography.labelLarge, color = StudioTextPrimary)
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    pal.swatchHexes.forEach { hex ->
                                        Box(
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clip(CircleShape)
                                                .background(parseHexColor(hex))
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Lighting, Time of Day & Custom Sky/Ground/Background Colors
        item {
            CollapsibleStudioSection(
                title = "Lighting, Sky & Ground Colors",
                subtitle = "${project.lighting.preset.displayName} · Customizable sky, horizon & ground",
                initiallyExpanded = true
            ) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(LightingPreset.entries) { lp ->
                        StudioSelectChip(
                            label = lp.displayName,
                            selected = project.lighting.preset == lp,
                            accent = StudioAccentSecondary,
                            onClick = { viewModel.selectLightingPreset(lp) }
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text("Weather", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf(WeatherPreset.CLEAR, WeatherPreset.CLOUDY, WeatherPreset.RAIN, WeatherPreset.SNOW, WeatherPreset.FOG, WeatherPreset.GOLDEN_HAZE, WeatherPreset.NIGHT_MIST)) { wp ->
                        StudioSelectChip(
                            label = wp.displayName,
                            selected = project.lighting.weather == wp,
                            accent = StudioAccentPrimary,
                            onClick = { viewModel.selectWeatherPreset(wp) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Real-Time Shadows", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
                    Switch(
                        checked = project.shadowsEnabled,
                        onCheckedChange = { viewModel.setShadowQuality(it, project.lighting.shadowIntensity) },
                        colors = SwitchDefaults.colors(checkedThumbColor = StudioAccentPrimary)
                    )
                }
                StudioSliderRow(
                    label = "Shadow Intensity",
                    value = project.lighting.shadowIntensity,
                    valueRange = 0f..1f,
                    onValueChange = { viewModel.setShadowQuality(project.shadowsEnabled, it) },
                    valueDisplay = "${(project.lighting.shadowIntensity * 100).toInt()}%"
                )
                StudioSliderRow(
                    label = "Directional Sun",
                    value = project.lighting.directionalIntensity,
                    valueRange = 0.2f..1.5f,
                    onValueChange = { viewModel.updateLighting(project.lighting.copy(directionalIntensity = it)) },
                    valueDisplay = "${(project.lighting.directionalIntensity * 100).toInt()}%"
                )
                StudioSliderRow(
                    label = "Ambient Light",
                    value = project.lighting.ambientIntensity,
                    valueRange = 0.15f..1.0f,
                    onValueChange = { viewModel.updateLighting(project.lighting.copy(ambientIntensity = it)) },
                    valueDisplay = "${(project.lighting.ambientIntensity * 100).toInt()}%"
                )
                StudioSliderRow(
                    label = "Atmospheric Fog",
                    value = project.lighting.fogDensity,
                    valueRange = 0f..0.05f,
                    onValueChange = { viewModel.updateLighting(project.lighting.copy(fogDensity = it)) },
                    valueDisplay = "${"%.3f".format(project.lighting.fogDensity)}"
                )
                StudioColorSwatches(
                    label = "Sky Top Color",
                    selectedHex = project.lighting.skyTopColorHex ?: "",
                    swatches = listOf("#2196F3", "#24345C", "#3A1C4A", "#07091A", "#8EC5FC", "#122B4A", "#2D1956"),
                    onSelect = { viewModel.updateEnvironmentColors(skyTopHex = it) }
                )
                StudioColorSwatches(
                    label = "Background Horizon",
                    selectedHex = project.lighting.backgroundColorHex ?: "",
                    swatches = listOf("#8AD8FF", "#D67B5A", "#FF865E", "#1E1442", "#FDE2E4", "#5EA3D0", "#9D65C9"),
                    onSelect = { viewModel.updateEnvironmentColors(backgroundHex = it) }
                )
                StudioColorSwatches(
                    label = "Ground Color",
                    selectedHex = project.lighting.groundColorHex ?: "",
                    swatches = listOf("#4CC45C", "#5A6270", "#7A5248", "#171D33", "#95D5B2", "#3F5E78", "#2D7D6E"),
                    onSelect = { viewModel.updateEnvironmentColors(groundHex = it) }
                )
                OutlinedButton(
                    onClick = { viewModel.resetEnvironmentColors() },
                    border = BorderStroke(1.dp, StudioBorder),
                    modifier = Modifier.fillMaxWidth().height(42.dp)
                ) {
                    Text("Reset Sky & Ground Colors", color = StudioTextSecondary)
                }
            }
        }

        // Custom Props Builder
        item {
            StudioPanel {
                StudioSectionTitle(
                    title = "Scene Props (${project.props.size})",
                    subtitle = "Add, move, rotate, and scale 3D props inside the world"
                )
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(PropType.entries) { type ->
                        StudioSelectChip(
                            label = type.displayName,
                            selected = false,
                            icon = Icons.Filled.Add,
                            onClick = { viewModel.addProp(type) }
                        )
                    }
                }
                if (project.props.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(project.props, key = { it.id }) { prop ->
                            StudioSelectChip(
                                label = prop.name,
                                selected = prop.id == selectedProp?.id,
                                accent = StudioAccentSecondary,
                                onClick = { viewModel.selectProp(prop.id) }
                            )
                        }
                    }
                }
                if (selectedProp != null) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Editing: ${selectedProp.name}", style = MaterialTheme.typography.titleSmall, color = StudioTextPrimary)
                        IconButton(onClick = { viewModel.deleteProp(selectedProp.id) }) {
                            Icon(Icons.Outlined.Delete, contentDescription = "Remove prop", tint = StudioError)
                        }
                    }
                    StudioSliderRow(
                        label = "Position X",
                        value = selectedProp.x,
                        valueRange = -8f..8f,
                        onValueChange = { viewModel.updateProp(selectedProp.copy(x = it)) },
                        valueDisplay = "${"%.1f".format(selectedProp.x)}m"
                    )
                    StudioSliderRow(
                        label = "Position Z",
                        value = selectedProp.z,
                        valueRange = -8f..6f,
                        onValueChange = { viewModel.updateProp(selectedProp.copy(z = it)) },
                        valueDisplay = "${"%.1f".format(selectedProp.z)}m"
                    )
                    StudioSliderRow(
                        label = "Rotation",
                        value = selectedProp.rotationY,
                        valueRange = -180f..180f,
                        onValueChange = { viewModel.updateProp(selectedProp.copy(rotationY = it)) },
                        valueDisplay = "${selectedProp.rotationY.toInt()}°"
                    )
                    StudioSliderRow(
                        label = "Scale",
                        value = selectedProp.scale,
                        valueRange = 0.4f..2.2f,
                        onValueChange = { viewModel.updateProp(selectedProp.copy(scale = it)) },
                        valueDisplay = "${"%.2f".format(selectedProp.scale)}x"
                    )
                }
            }
        }
    }
}

@Composable
fun VideoExportScreen(
    state: StudioUiState,
    viewModel: StudioViewModel,
    onShareVideoFile: (File) -> Unit,
    modifier: Modifier = Modifier
) {
    val project = state.activeProject ?: return
    val settings = project.exportSettings
    val context = LocalContext.current
    var showLegacyStorageRationale by remember { mutableStateOf(false) }

    val legacyStorageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.saveLastExportToGallery()
        } else {
            viewModel.showToast("Storage permission denied — you can still use Share MP4.")
        }
    }

    val missingAudioCount = remember(project.audioAssets) {
        project.audioAssets.count { !File(it.localFilePath).exists() }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(StudioBgPrimary),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (missingAudioCount > 0) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = StudioWarning.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, StudioWarning)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = StudioWarning)
                        Text(
                            text = stringResource(R.string.error_audio_missing_warning, missingAudioCount),
                            style = MaterialTheme.typography.bodySmall,
                            color = StudioTextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { viewModel.navigateTo(StudioDestination.AUDIO) }) {
                            Text("Fix Audio", color = StudioWarning, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
        item {
            StudioPanel {
                StudioSectionTitle(
                    title = "Render & Export MP4 Video",
                    subtitle = "${project.styleConfig.animationStyle.shortLabel} · ${project.colorPalette.displayName} · ${formatTimecode(project.totalDurationSec)}"
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = settings.outputFileName,
                    onValueChange = { viewModel.updateExportSettings(settings.copy(outputFileName = it)) },
                    label = { Text("Output Filename (.mp4)") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = StudioBgSecondary,
                        unfocusedContainerColor = StudioBgSecondary,
                        focusedBorderColor = StudioAccentPrimary,
                        unfocusedBorderColor = StudioBorder,
                        focusedTextColor = StudioTextPrimary,
                        unfocusedTextColor = StudioTextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Video Quality Changer (HD 720p -> Full HD 1080p -> 2K QHD -> 4K UHD) & Aspect Ratio
        item {
            val (deviceSupported, supportNote) = remember(settings.resolution, settings.fps) {
                com.example.export.VideoExporter.checkDeviceSupports(
                    settings.resolution.width,
                    settings.resolution.height,
                    settings.fps
                )
            }
            val estMb = ((settings.videoBitrateMbps * 1000f + settings.audioBitrateKbps) * project.totalDurationSec) / (8f * 1024f)

            StudioPanel {
                StudioSectionTitle(
                    title = "Video Quality (HD → 4K UHD)",
                    subtitle = "${settings.resolution.width} × ${settings.resolution.height} · Est. ~${"%.1f".format(estMb)} MB",
                    trailing = {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (settings.resolution.qualityTier == com.example.model.VideoQualityTier.UHD_4K) {
                                StudioAccentSecondary.copy(alpha = 0.25f)
                            } else {
                                StudioAccentPrimary.copy(alpha = 0.2f)
                            },
                            border = BorderStroke(
                                1.dp,
                                if (settings.resolution.qualityTier == com.example.model.VideoQualityTier.UHD_4K) StudioAccentSecondary else StudioAccentPrimary
                            )
                        ) {
                            Text(
                                text = settings.resolution.qualityTier.shortBadge,
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
                                color = StudioTextPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                )
                Spacer(Modifier.height(10.dp))

                // 4-Step Quality Tier Selector: 720p HD | 1080p FHD | 2K QHD | 4K UHD
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    com.example.model.VideoQualityTier.entries.forEach { tier ->
                        val isSelected = settings.resolution.qualityTier == tier
                        StudioSelectChip(
                            label = tier.shortBadge,
                            selected = isSelected,
                            accent = if (tier == com.example.model.VideoQualityTier.UHD_4K) StudioAccentSecondary else StudioAccentPrimary,
                            onClick = {
                                val nextRes = ResolutionPreset.forAspectAndTier(settings.resolution.aspectLabel, tier)
                                viewModel.updateExportSettings(
                                    settings.copy(
                                        resolution = nextRes,
                                        videoBitrateMbps = tier.recommendedBitrateMbps
                                    )
                                )
                            },
                            modifier = Modifier.weight(1f).testTag("quality_tier_${tier.shortBadge.lowercase()}")
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text("Aspect Ratio", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf("9:16" to "9:16 Reels", "16:9" to "16:9 YouTube", "1:1" to "1:1 Square").forEach { (aspect, label) ->
                        val isSelected = settings.resolution.aspectLabel == aspect
                        StudioSelectChip(
                            label = label,
                            selected = isSelected,
                            onClick = {
                                val nextRes = ResolutionPreset.forAspectAndTier(aspect, settings.resolution.qualityTier)
                                viewModel.updateExportSettings(
                                    settings.copy(
                                        resolution = nextRes,
                                        videoBitrateMbps = nextRes.qualityTier.recommendedBitrateMbps
                                    )
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                Text(
                    text = supportNote,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (deviceSupported) StudioSuccess else StudioError
                )
            }
        }

        // Frame Rate, Bitrate & Mix Options
        item {
            StudioPanel {
                val (fps60Supported, _) = remember(settings.resolution) {
                    com.example.export.VideoExporter.checkDeviceSupports(
                        settings.resolution.width,
                        settings.resolution.height,
                        60
                    )
                }
                Text("Frame Rate (30 FPS Recommended)", style = MaterialTheme.typography.titleSmall, color = StudioTextPrimary)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(24, 30, 60).forEach { fps ->
                        StudioSelectChip(
                            label = if (fps == 60 && !fps60Supported) "60 FPS*" else "$fps FPS",
                            selected = settings.fps == fps,
                            onClick = { viewModel.updateExportSettings(settings.copy(fps = fps)) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                if (settings.fps == 60 && !fps60Supported) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "*60 FPS may not be supported at ${settings.resolution.width}×${settings.resolution.height} on this device — 30 FPS is recommended.",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioWarning
                    )
                }
                Spacer(Modifier.height(10.dp))
                StudioSliderRow(
                    label = "Video Bitrate",
                    value = settings.videoBitrateMbps,
                    valueRange = 2f..45f,
                    onValueChange = { viewModel.updateExportSettings(settings.copy(videoBitrateMbps = it)) },
                    valueDisplay = "${"%.1f".format(settings.videoBitrateMbps)} Mbps"
                )
                StudioSliderRow(
                    label = "Background Music Level",
                    value = settings.musicVolume,
                    valueRange = 0f..1f,
                    onValueChange = { viewModel.updateExportSettings(settings.copy(musicVolume = it)) },
                    valueDisplay = "${(settings.musicVolume * 100).toInt()}%"
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Burn Subtitles into Video", style = MaterialTheme.typography.bodyMedium, color = StudioTextPrimary)
                    Switch(
                        checked = settings.burnSubtitles,
                        onCheckedChange = { viewModel.updateExportSettings(settings.copy(burnSubtitles = it)) },
                        colors = SwitchDefaults.colors(checkedThumbColor = StudioBgPrimary, checkedTrackColor = StudioAccentPrimary)
                    )
                }
                Text(
                    text = stringResource(R.string.export_capability_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioTextMuted
                )
            }
        }

        // Render Progress / Action / Completion Card
        item {
            StudioPanel(containerColor = StudioElevatedPanel) {
                if (state.isExporting) {
                    val prog = state.exportProgress
                    Text(
                        text = prog?.stage ?: "Rendering…",
                        style = MaterialTheme.typography.titleSmall,
                        color = StudioTextPrimary
                    )
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { prog?.fraction ?: 0f },
                        color = StudioAccentPrimary,
                        trackColor = StudioBgSecondary,
                        modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp))
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${((prog?.fraction ?: 0f) * 100).toInt()}%",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = StudioAccentPrimary
                        )
                        OutlinedButton(
                            onClick = { viewModel.cancelVideoExport() },
                            border = BorderStroke(1.dp, StudioError)
                        ) {
                            Text("Cancel Export", color = StudioError)
                        }
                    }
                } else {
                    Button(
                        onClick = { viewModel.startVideoExport() },
                        colors = ButtonDefaults.buttonColors(containerColor = StudioAccentPrimary),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("start_export_button")
                    ) {
                        Icon(Icons.Outlined.MovieFilter, contentDescription = null, tint = StudioBgPrimary)
                        Spacer(Modifier.width(8.dp))
                        Text("Export MP4 (${settings.resolution.width}×${settings.resolution.height})", color = StudioBgPrimary, fontWeight = FontWeight.Bold)
                    }
                }

                state.exportError?.let { err ->
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = StudioError.copy(alpha = 0.13f),
                        border = BorderStroke(1.dp, StudioError),
                        modifier = Modifier.fillMaxWidth().testTag("export_error_card")
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = StudioError, modifier = Modifier.size(20.dp))
                                Text(err.title, style = MaterialTheme.typography.titleSmall, color = StudioTextPrimary, fontWeight = FontWeight.SemiBold)
                            }
                            Text(err.detail, style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                if (err.canFallbackTo1080p) {
                                    Button(
                                        onClick = { viewModel.fallbackTo1080pAndRetryExport() },
                                        colors = ButtonDefaults.buttonColors(containerColor = StudioAccentPrimary),
                                        modifier = Modifier.weight(1f).height(44.dp).testTag("export_fallback_1080p_button")
                                    ) {
                                        Text(stringResource(R.string.action_fallback_1080p_retry), color = StudioBgPrimary, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                                if (err.canRetry) {
                                    OutlinedButton(
                                        onClick = { viewModel.startVideoExport() },
                                        border = BorderStroke(1.dp, StudioError),
                                        modifier = Modifier.weight(1f).height(44.dp).testTag("export_retry_button")
                                    ) {
                                        Icon(Icons.Outlined.Refresh, contentDescription = null, tint = StudioTextPrimary, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(R.string.action_retry), color = StudioTextPrimary)
                                    }
                                }
                            }
                        }
                    }
                }

                state.lastExportResult?.let { result ->
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = StudioSuccess.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, StudioSuccess)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = StudioSuccess)
                                Column {
                                    Text("MP4 Ready: ${result.outputFile.name}", style = MaterialTheme.typography.titleSmall, color = StudioTextPrimary)
                                    val mb = result.fileSizeBytes / (1024f * 1024f)
                                    Text(
                                        "${result.width}×${result.height} · ${result.fps}fps · ${"%.2f".format(mb)} MB",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = StudioTextSecondary
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    onClick = {
                                        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
                                            val granted = ContextCompat.checkSelfPermission(
                                                context, Manifest.permission.WRITE_EXTERNAL_STORAGE
                                            ) == PackageManager.PERMISSION_GRANTED
                                            if (granted) viewModel.saveLastExportToGallery()
                                            else showLegacyStorageRationale = true
                                        } else {
                                            viewModel.saveLastExportToGallery()
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = StudioSuccess),
                                    modifier = Modifier.weight(1f).height(46.dp).testTag("save_gallery_button")
                                ) {
                                    Icon(Icons.Outlined.Download, contentDescription = null, tint = StudioBgPrimary, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Save to Gallery", color = StudioBgPrimary, fontWeight = FontWeight.SemiBold)
                                }
                                OutlinedButton(
                                    onClick = { onShareVideoFile(result.outputFile) },
                                    border = BorderStroke(1.dp, StudioBorder),
                                    modifier = Modifier.weight(1f).height(46.dp).testTag("share_mp4_button")
                                ) {
                                    Icon(Icons.Outlined.Share, contentDescription = null, tint = StudioTextPrimary, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Share MP4", color = StudioTextPrimary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLegacyStorageRationale) {
        AlertDialog(
            onDismissRequest = { showLegacyStorageRationale = false },
            containerColor = StudioElevatedPanel,
            title = { Text(stringResource(R.string.permission_storage_title), color = StudioTextPrimary) },
            text = {
                Text(
                    text = stringResource(R.string.permission_storage_rationale),
                    style = MaterialTheme.typography.bodyMedium,
                    color = StudioTextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showLegacyStorageRationale = false
                    legacyStorageLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                }) {
                    Text("Allow Storage", color = StudioAccentPrimary, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLegacyStorageRationale = false }) {
                    Text(stringResource(R.string.action_cancel), color = StudioTextSecondary)
                }
            }
        )
    }
}

@Composable
fun SettingsAndSubtitlesScreen(
    state: StudioUiState,
    viewModel: StudioViewModel,
    onImportBackup: () -> Unit,
    onShareBackupFile: (File) -> Unit,
    modifier: Modifier = Modifier
) {
    val project = state.activeProject ?: return
    val sub = project.subtitleStyle

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(StudioBgPrimary),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Multi-Language Subtitle Stylist
        item {
            StudioPanel {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Multi-Language Subtitles", style = MaterialTheme.typography.titleMedium, color = StudioTextPrimary)
                        Text("Hindi (Devanagari), Gujarati, English & Unicode", style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
                    }
                    Switch(
                        checked = sub.visible,
                        onCheckedChange = { viewModel.updateSubtitleStyle(sub.copy(visible = it)) },
                        colors = SwitchDefaults.colors(checkedThumbColor = StudioBgPrimary, checkedTrackColor = StudioAccentPrimary)
                    )
                }
                Spacer(Modifier.height(10.dp))

                // Live Subtitle Sample Preview
                val fontFam = when (sub.font) {
                    SubtitleFontChoice.DEVANAGARI -> DevanagariFontFamily
                    SubtitleFontChoice.GUJARATI -> GujaratiFontFamily
                    SubtitleFontChoice.MONO -> JetBrainsMonoFontFamily
                    SubtitleFontChoice.INTER -> InterFontFamily
                }
                val sampleText = when (sub.font) {
                    SubtitleFontChoice.DEVANAGARI -> "इस शहर का असली बॉस कौन है?"
                    SubtitleFontChoice.GUJARATI -> "આ શહેરનો અસલી બોસ કોણ છે?"
                    else -> "Who is the real boss of Town Square?"
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(parseHexColor(sub.bgColorHex, Color(0xC20B0D12)))
                        .padding(14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = sampleText,
                        fontFamily = fontFam,
                        fontSize = sub.fontSizeSp.sp,
                        fontWeight = FontWeight.Bold,
                        color = parseHexColor(sub.textColorHex, Color.White),
                        textAlign = when (sub.alignment) {
                            SubtitleAlignment.LEFT -> TextAlign.Start
                            SubtitleAlignment.CENTER -> TextAlign.Center
                            SubtitleAlignment.RIGHT -> TextAlign.End
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(Modifier.height(10.dp))
                Text("Typography", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
                Spacer(Modifier.height(4.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(SubtitleFontChoice.entries) { f ->
                        StudioSelectChip(
                            label = f.displayName,
                            selected = sub.font == f,
                            onClick = { viewModel.updateSubtitleStyle(sub.copy(font = f)) }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                StudioSliderRow(
                    label = "Font Size",
                    value = sub.fontSizeSp,
                    valueRange = 13f..26f,
                    onValueChange = { viewModel.updateSubtitleStyle(sub.copy(fontSizeSp = it)) },
                    valueDisplay = "${sub.fontSizeSp.toInt()} sp"
                )
                StudioSliderRow(
                    label = "Bottom Safe Position",
                    value = sub.bottomMarginFraction,
                    valueRange = 0.06f..0.32f,
                    onValueChange = { viewModel.updateSubtitleStyle(sub.copy(bottomMarginFraction = it)) },
                    valueDisplay = "${(sub.bottomMarginFraction * 100).toInt()}%"
                )
                StudioColorSwatches(
                    label = "Text Color",
                    selectedHex = sub.textColorHex,
                    swatches = listOf("#FFFFFF", "#FFE484", "#6485FF", "#35C98A", "#FF8FA3"),
                    onSelect = { viewModel.updateSubtitleStyle(sub.copy(textColorHex = it)) }
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SubtitleAlignment.entries.forEach { al ->
                        StudioSelectChip(
                            label = al.displayName,
                            selected = sub.alignment == al,
                            onClick = { viewModel.updateSubtitleStyle(sub.copy(alignment = al)) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Rendering & Performance Quality
        item {
            StudioPanel {
                StudioSectionTitle(
                    title = "Mobile Performance Modes",
                    subtitle = project.previewQuality.summary
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PreviewQuality.entries.forEach { q ->
                        StudioSelectChip(
                            label = q.displayName,
                            selected = project.previewQuality == q,
                            onClick = { viewModel.setPreviewQuality(q) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Idle viewport rendering pauses automatically to preserve battery. Offline MP4 export always renders at High quality.",
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioTextSecondary
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Ground Contact Shadows", style = MaterialTheme.typography.bodyMedium, color = StudioTextPrimary)
                    Switch(
                        checked = project.shadowsEnabled,
                        onCheckedChange = { viewModel.toggleShadows() },
                        colors = SwitchDefaults.colors(checkedThumbColor = StudioBgPrimary, checkedTrackColor = StudioAccentPrimary)
                    )
                }
            }
        }

        // Project Backup & Restore (Versioned JSON)
        item {
            StudioPanel {
                StudioSectionTitle(
                    title = "Project Backup & Recovery",
                    subtitle = "Export or restore versioned JSON project snapshots"
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { viewModel.exportProjectBackup() },
                        colors = ButtonDefaults.buttonColors(containerColor = StudioAccentPrimary),
                        modifier = Modifier.weight(1f).height(46.dp)
                    ) {
                        Icon(Icons.Outlined.FileDownload, contentDescription = null, tint = StudioBgPrimary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Backup JSON", color = StudioBgPrimary, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = onImportBackup,
                        border = BorderStroke(1.dp, StudioBorder),
                        modifier = Modifier.weight(1f).height(46.dp)
                    ) {
                        Icon(Icons.Outlined.FileUpload, contentDescription = null, tint = StudioTextPrimary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Import JSON", color = StudioTextPrimary)
                    }
                }
                state.lastBackupFile?.let { file ->
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { onShareBackupFile(file) },
                        border = BorderStroke(1.dp, StudioAccentSecondary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = null, tint = StudioAccentSecondary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share ${file.name}", color = StudioAccentSecondary)
                    }
                }
            }
        }

        // Offline Privacy & Architecture Notice
        item {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = StudioPanelBg,
                border = BorderStroke(1.dp, StudioBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Outlined.Lock, contentDescription = null, tint = StudioSuccess, modifier = Modifier.size(18.dp))
                    Text(
                        text = stringResource(R.string.offline_studio_badge),
                        style = MaterialTheme.typography.labelMedium,
                        color = StudioTextSecondary
                    )
                }
            }
        }
    }
}
