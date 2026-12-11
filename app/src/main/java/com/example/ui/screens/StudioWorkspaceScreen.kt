package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.CropFree
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.engine3d.EvaluatedSceneFrame
import com.example.model.AnimationState
import com.example.model.CameraMovement
import com.example.model.CameraPreset
import com.example.model.CharacterProfile
import com.example.model.EnvironmentPreset
import com.example.model.FacialExpression
import com.example.model.LightingPreset
import com.example.model.PreviewQuality
import com.example.model.StoryProject
import com.example.ui.components.StudioPanel
import com.example.ui.components.StudioSelectChip
import com.example.ui.components.StudioSliderRow
import com.example.ui.components.StudioViewport3D
import com.example.ui.components.formatTimecode
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.StudioAccentPrimary
import com.example.ui.theme.StudioAccentSecondary
import com.example.ui.theme.StudioBgPrimary
import com.example.ui.theme.StudioBgSecondary
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioElevatedPanel
import com.example.ui.theme.StudioPanelBg
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import com.example.viewmodel.StudioDestination
import com.example.viewmodel.StudioUiState
import com.example.viewmodel.StudioViewModel

private enum class InspectorTab(val label: String) {
    ACTOR("Character"),
    CAMERA("Camera"),
    SCENE("Scene")
}

@Composable
fun StudioWorkspaceScreen(
    state: StudioUiState,
    evaluatedFrame: EvaluatedSceneFrame?,
    viewModel: StudioViewModel,
    modifier: Modifier = Modifier
) {
    val project = state.activeProject ?: return
    var showInspectorSheet by remember { mutableStateOf(false) }
    var inspectorTab by remember { mutableStateOf(InspectorTab.ACTOR) }

    if (state.fullscreenViewport) {
        Box(modifier = modifier.fillMaxSize().background(StudioBgPrimary)) {
            StudioViewport3D(
                frame = evaluatedFrame,
                resolution = project.exportSettings.resolution,
                previewQuality = project.previewQuality,
                subtitleStyle = project.subtitleStyle,
                showSafeArea = state.showSafeArea,
                isPlaying = state.isPlaying,
                onOrbitDrag = { dx, dy -> viewModel.orbitCameraBy(dx, dy) },
                onPinchZoom = { z -> viewModel.zoomCameraBy(z) },
                modifier = Modifier.fillMaxSize().padding(8.dp)
            )
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 20.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(StudioPanelBg.copy(alpha = 0.92f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(onClick = { viewModel.togglePlayPause() }) {
                    Icon(
                        if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = "Play or pause",
                        tint = StudioAccentPrimary
                    )
                }
                Text(
                    "${formatTimecode(state.playbackTimeSec)} / ${formatTimecode(project.totalDurationSec)}",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = StudioTextPrimary
                )
                IconButton(onClick = { viewModel.toggleFullscreen() }) {
                    Icon(Icons.Outlined.FullscreenExit, contentDescription = "Exit fullscreen", tint = StudioTextPrimary)
                }
            }
        }
        return
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize().background(StudioBgPrimary)) {
        val isWide = maxWidth >= 780.dp

        if (isWide) {
            // 3-Pane Professional Tablet / Desktop Studio Layout
            Row(
                modifier = Modifier.fillMaxSize().padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Left Asset & Actor Outliner
                StudioPanel(
                    modifier = Modifier.width(220.dp).fillMaxHeight(),
                    contentPadding = PaddingValues(10.dp)
                ) {
                    SceneOutlinerContent(project, state, viewModel)
                }

                // Center Large 3D Viewport + Playback Transport
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ViewportActionStrip(state, project, viewModel, showInspectorButton = false, onToggleInspector = {})
                    StudioViewport3D(
                        frame = evaluatedFrame,
                        resolution = project.exportSettings.resolution,
                        previewQuality = project.previewQuality,
                        subtitleStyle = project.subtitleStyle,
                        showSafeArea = state.showSafeArea,
                        isPlaying = state.isPlaying,
                        onOrbitDrag = { dx, dy -> viewModel.orbitCameraBy(dx, dy) },
                        onPinchZoom = { z -> viewModel.zoomCameraBy(z) },
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )
                    PlaybackTransportBar(state, project, viewModel)
                }

                // Right Context-Sensitive Inspector
                StudioPanel(
                    modifier = Modifier.width(270.dp).fillMaxHeight(),
                    contentPadding = PaddingValues(10.dp)
                ) {
                    InspectorContent(inspectorTab, { inspectorTab = it }, project, state, viewModel)
                }
            }
        } else {
            // Mobile-First Android Studio Layout: Large 9:16 Viewport + Transport + Collapsible Quick Inspector
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ViewportActionStrip(
                    state = state,
                    project = project,
                    viewModel = viewModel,
                    showInspectorButton = true,
                    onToggleInspector = { showInspectorSheet = !showInspectorSheet }
                )

                StudioViewport3D(
                    frame = evaluatedFrame,
                    resolution = project.exportSettings.resolution,
                    previewQuality = project.previewQuality,
                    subtitleStyle = project.subtitleStyle,
                    showSafeArea = state.showSafeArea,
                    isPlaying = state.isPlaying,
                    onOrbitDrag = { dx, dy -> viewModel.orbitCameraBy(dx, dy) },
                    onPinchZoom = { z -> viewModel.zoomCameraBy(z) },
                    modifier = Modifier
                        .weight(if (showInspectorSheet) 0.50f else 1f)
                        .fillMaxWidth()
                )

                PlaybackTransportBar(state, project, viewModel)

                if (showInspectorSheet) {
                    StudioPanel(
                        modifier = Modifier
                            .weight(0.50f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(10.dp)
                    ) {
                        InspectorContent(inspectorTab, { inspectorTab = it }, project, state, viewModel)
                    }
                } else {
                    // Quick Actor & Camera strip directly under transport for instant mobile directing
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items(project.characters, key = { it.id }) { ch ->
                            StudioSelectChip(
                                label = ch.name,
                                selected = state.selectedCharacterId == ch.id,
                                icon = Icons.Outlined.Person,
                                onClick = {
                                    viewModel.selectCharacter(ch.id)
                                    inspectorTab = InspectorTab.ACTOR
                                    showInspectorSheet = true
                                }
                            )
                        }
                        item {
                            StudioSelectChip(
                                label = if (state.manualCameraOverride) "Timeline Cam" else "Camera",
                                selected = state.manualCameraOverride,
                                icon = Icons.Outlined.Videocam,
                                accent = StudioAccentSecondary,
                                onClick = {
                                    if (state.manualCameraOverride) {
                                        viewModel.useTimelineCamera()
                                    } else {
                                        inspectorTab = InspectorTab.CAMERA
                                        showInspectorSheet = true
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ViewportActionStrip(
    state: StudioUiState,
    project: StoryProject,
    viewModel: StudioViewModel,
    showInspectorButton: Boolean,
    onToggleInspector: () -> Unit
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        item {
            StudioSelectChip(
                label = "Grid",
                selected = state.showGrid,
                icon = Icons.Outlined.GridOn,
                onClick = { viewModel.toggleGrid() }
            )
        }
        item {
            StudioSelectChip(
                label = "Safe",
                selected = state.showSafeArea,
                icon = Icons.Outlined.CropFree,
                onClick = { viewModel.toggleSafeArea() }
            )
        }
        item {
            val currentTier = project.exportSettings.resolution.qualityTier
            StudioSelectChip(
                label = "Video: ${currentTier.shortBadge}",
                selected = currentTier == com.example.model.VideoQualityTier.UHD_4K,
                accent = StudioAccentSecondary,
                onClick = {
                    val tiers = com.example.model.VideoQualityTier.entries
                    val nextTier = tiers[(currentTier.ordinal + 1) % tiers.size]
                    val nextRes = com.example.model.ResolutionPreset.forAspectAndTier(
                        project.exportSettings.resolution.aspectLabel,
                        nextTier
                    )
                    viewModel.updateExportSettings(
                        project.exportSettings.copy(
                            resolution = nextRes,
                            videoBitrateMbps = nextTier.recommendedBitrateMbps
                        )
                    )
                    viewModel.showToast("Video output quality set to ${nextTier.label} (${nextRes.width}×${nextRes.height})")
                },
                modifier = Modifier.testTag("viewport_video_quality_chip")
            )
        }
        item {
            StudioSelectChip(
                label = "Preview: ${project.previewQuality.displayName}",
                selected = false,
                onClick = {
                    val next = (project.previewQuality.ordinal + 1) % PreviewQuality.entries.size
                    viewModel.setPreviewQuality(PreviewQuality.entries[next])
                }
            )
        }
        if (state.manualCameraOverride) {
            item {
                StudioSelectChip(
                    label = "Reset Cam",
                    selected = true,
                    icon = Icons.Outlined.CenterFocusStrong,
                    accent = StudioAccentSecondary,
                    onClick = { viewModel.useTimelineCamera() }
                )
            }
        }
        if (showInspectorButton) {
            item {
                StudioSelectChip(
                    label = "Inspector",
                    selected = false,
                    icon = Icons.Outlined.Tune,
                    onClick = onToggleInspector,
                    modifier = Modifier.testTag("toggle_inspector_button")
                )
            }
        }
        item {
            StudioSelectChip(
                label = "Full",
                selected = false,
                icon = Icons.Outlined.Fullscreen,
                onClick = { viewModel.toggleFullscreen() }
            )
        }
    }
}

@Composable
private fun PlaybackTransportBar(
    state: StudioUiState,
    project: StoryProject,
    viewModel: StudioViewModel
) {
    StudioPanel(
        containerColor = StudioBgSecondary,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(
                onClick = { viewModel.stopPlayback() },
                modifier = Modifier.size(38.dp).testTag("transport_stop_button")
            ) {
                Icon(Icons.Filled.Stop, contentDescription = "Stop", tint = StudioTextSecondary)
            }
            IconButton(
                onClick = { viewModel.stepFrame(-1) },
                modifier = Modifier.size(36.dp)
            ) {
                Icon(Icons.Outlined.SkipPrevious, contentDescription = "Previous frame", tint = StudioTextSecondary)
            }
            Surface(
                shape = CircleShape,
                color = StudioAccentPrimary,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable { viewModel.togglePlayPause() }
                    .testTag("transport_play_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (state.isPlaying) "Pause" else "Play",
                        tint = StudioBgPrimary
                    )
                }
            }
            IconButton(
                onClick = { viewModel.stepFrame(1) },
                modifier = Modifier.size(36.dp)
            ) {
                Icon(Icons.Outlined.SkipNext, contentDescription = "Next frame", tint = StudioTextSecondary)
            }

            Column(modifier = Modifier.weight(1f).padding(start = 6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formatTimecode(state.playbackTimeSec),
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = StudioAccentPrimary
                    )
                    Text(
                        text = "${formatTimecode(project.totalDurationSec)} · ${state.playbackSpeed}x",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = StudioTextSecondary,
                        modifier = Modifier.clickable {
                            val next = when (state.playbackSpeed) {
                                1f -> 1.5f
                                1.5f -> 0.5f
                                else -> 1f
                            }
                            viewModel.setPlaybackSpeed(next)
                        }
                    )
                }
                Slider(
                    value = state.playbackTimeSec.coerceIn(0f, project.totalDurationSec),
                    onValueChange = { viewModel.seekTo(it) },
                    valueRange = 0f..project.totalDurationSec.coerceAtLeast(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = StudioAccentPrimary,
                        activeTrackColor = StudioAccentPrimary,
                        inactiveTrackColor = StudioElevatedPanel
                    ),
                    modifier = Modifier.height(24.dp).testTag("playback_scrub_slider")
                )
            }
        }
    }
}

@Composable
private fun SceneOutlinerContent(
    project: StoryProject,
    state: StudioUiState,
    viewModel: StudioViewModel
) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text("CAST (${project.characters.size})", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
        }
        items(project.characters, key = { it.id }) { ch ->
            val selected = state.selectedCharacterId == ch.id
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (selected) StudioAccentPrimary.copy(alpha = 0.2f) else StudioElevatedPanel,
                border = BorderStroke(1.dp, if (selected) StudioAccentPrimary else StudioBorder),
                modifier = Modifier.fillMaxWidth().clickable { viewModel.selectCharacter(ch.id) }
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(ch.name, style = MaterialTheme.typography.titleSmall, color = StudioTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(ch.defaultAnimation.displayName, style = MaterialTheme.typography.labelSmall, color = StudioTextSecondary)
                }
            }
        }
        item {
            Spacer(Modifier.height(6.dp))
            Text("ENVIRONMENT", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
        }
        item {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = StudioElevatedPanel,
                modifier = Modifier.fillMaxWidth().clickable { viewModel.navigateTo(StudioDestination.SCENES) }
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(project.activeEnvironment.displayName, style = MaterialTheme.typography.titleSmall, color = StudioTextPrimary)
                    Text("${project.lighting.preset.displayName} · ${project.props.size} props", style = MaterialTheme.typography.labelSmall, color = StudioTextSecondary)
                }
            }
        }
        item {
            Spacer(Modifier.height(6.dp))
            Text("AUDIO ASSETS (${project.audioAssets.size})", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
        }
        items(project.audioAssets.take(6), key = { it.id }) { asset ->
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = StudioElevatedPanel,
                modifier = Modifier.fillMaxWidth().clickable { viewModel.previewAudioAsset(asset) }
            ) {
                Row(
                    modifier = Modifier.padding(8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(asset.fileName, style = MaterialTheme.typography.bodySmall, color = StudioTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text("${"%.1f".format(asset.durationSec)}s", style = MaterialTheme.typography.labelSmall, color = StudioSuccess)
                }
            }
        }
    }
}

@Composable
private fun InspectorContent(
    tab: InspectorTab,
    onSelectTab: (InspectorTab) -> Unit,
    project: StoryProject,
    state: StudioUiState,
    viewModel: StudioViewModel
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            InspectorTab.entries.forEach { t ->
                StudioSelectChip(
                    label = t.label,
                    selected = tab == t,
                    onClick = { onSelectTab(t) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (tab) {
                InspectorTab.ACTOR -> {
                    val selectedChar: CharacterProfile? = project.characters.firstOrNull { it.id == state.selectedCharacterId }
                        ?: project.characters.firstOrNull()
                    if (selectedChar == null) {
                        item {
                            Text("No characters in scene. Add one in Characters.", style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
                        }
                    } else {
                        item {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(project.characters, key = { it.id }) { ch ->
                                    StudioSelectChip(
                                        label = ch.name,
                                        selected = ch.id == selectedChar.id,
                                        onClick = { viewModel.selectCharacter(ch.id) }
                                    )
                                }
                            }
                        }
                        item {
                            StudioSliderRow(
                                label = "Position X",
                                value = selectedChar.x,
                                valueRange = -6f..6f,
                                onValueChange = { viewModel.updateCharacter(selectedChar.copy(x = it), recordUndo = false) },
                                valueDisplay = "${"%.1f".format(selectedChar.x)}m"
                            )
                            StudioSliderRow(
                                label = "Position Z",
                                value = selectedChar.z,
                                valueRange = -6f..6f,
                                onValueChange = { viewModel.updateCharacter(selectedChar.copy(z = it), recordUndo = false) },
                                valueDisplay = "${"%.1f".format(selectedChar.z)}m"
                            )
                            StudioSliderRow(
                                label = "Rotation Y",
                                value = selectedChar.rotationY,
                                valueRange = -180f..180f,
                                onValueChange = { viewModel.updateCharacter(selectedChar.copy(rotationY = it), recordUndo = false) },
                                valueDisplay = "${selectedChar.rotationY.toInt()}°"
                            )
                            StudioSliderRow(
                                label = "Scale",
                                value = selectedChar.scale,
                                valueRange = 0.7f..1.4f,
                                onValueChange = { viewModel.updateCharacter(selectedChar.copy(scale = it), recordUndo = false) },
                                valueDisplay = "${"%.2f".format(selectedChar.scale)}x"
                            )
                        }
                        item {
                            Text("Default Animation", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
                            Spacer(Modifier.height(4.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(AnimationState.entries) { anim ->
                                    StudioSelectChip(
                                        label = anim.displayName,
                                        selected = selectedChar.defaultAnimation == anim,
                                        onClick = { viewModel.updateCharacter(selectedChar.copy(defaultAnimation = anim)) }
                                    )
                                }
                            }
                        }
                        item {
                            Text("Expression", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
                            Spacer(Modifier.height(4.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(FacialExpression.entries) { expr ->
                                    StudioSelectChip(
                                        label = expr.displayName,
                                        selected = selectedChar.expression == expr,
                                        accent = StudioAccentSecondary,
                                        onClick = { viewModel.updateCharacter(selectedChar.copy(expression = expr)) }
                                    )
                                }
                            }
                        }
                    }
                }

                InspectorTab.CAMERA -> {
                    val cam = project.cameraConfig
                    item {
                        Text("Camera Preset", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
                        Spacer(Modifier.height(4.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(CameraPreset.entries) { preset ->
                                StudioSelectChip(
                                    label = preset.displayName,
                                    selected = cam.preset == preset,
                                    onClick = { viewModel.updateCameraConfig(cam.copy(preset = preset), overrideTimeline = false) }
                                )
                            }
                        }
                    }
                    item {
                        Text("Movement", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
                        Spacer(Modifier.height(4.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(CameraMovement.entries) { move ->
                                StudioSelectChip(
                                    label = move.displayName,
                                    selected = cam.movement == move,
                                    accent = StudioAccentSecondary,
                                    onClick = { viewModel.updateCameraConfig(cam.copy(movement = move), overrideTimeline = false) }
                                )
                            }
                        }
                    }
                    item {
                        Text("Target Character", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
                        Spacer(Modifier.height(4.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item {
                                StudioSelectChip(
                                    label = "Center",
                                    selected = cam.targetCharacterName == null,
                                    onClick = { viewModel.updateCameraConfig(cam.copy(targetCharacterName = null)) }
                                )
                            }
                            items(project.characters) { ch ->
                                StudioSelectChip(
                                    label = ch.name,
                                    selected = cam.targetCharacterName == ch.name,
                                    onClick = { viewModel.updateCameraConfig(cam.copy(targetCharacterName = ch.name)) }
                                )
                            }
                        }
                    }
                    item {
                        StudioSliderRow(
                            label = "Field of View",
                            value = cam.fov,
                            valueRange = 28f..68f,
                            onValueChange = { viewModel.updateCameraConfig(cam.copy(fov = it)) },
                            valueDisplay = "${cam.fov.toInt()}°"
                        )
                        StudioSliderRow(
                            label = "Orbit Distance",
                            value = cam.distance,
                            valueRange = 2.5f..16f,
                            onValueChange = { viewModel.updateCameraConfig(cam.copy(distance = it)) },
                            valueDisplay = "${"%.1f".format(cam.distance)}m"
                        )
                    }
                    item {
                        Button(
                            onClick = {
                                viewModel.addCameraKeyframeAtPlayhead(cam.preset, cam.movement, cam.targetCharacterName)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = StudioAccentSecondary),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().height(44.dp)
                        ) {
                            Icon(Icons.Outlined.AddAPhoto, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Keyframe Camera at ${formatTimecode(state.playbackTimeSec)}", color = StudioBgPrimary, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                InspectorTab.SCENE -> {
                    item {
                        Text("Environment", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
                        Spacer(Modifier.height(4.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(EnvironmentPreset.entries) { env ->
                                StudioSelectChip(
                                    label = env.displayName,
                                    selected = project.activeEnvironment == env,
                                    onClick = { viewModel.selectEnvironment(env) }
                                )
                            }
                        }
                    }
                    item {
                        Text("Lighting Mood", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
                        Spacer(Modifier.height(4.dp))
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
                    }
                    item {
                        StudioSliderRow(
                            label = "Sunlight",
                            value = project.lighting.directionalIntensity,
                            valueRange = 0.2f..1.4f,
                            onValueChange = { viewModel.updateLighting(project.lighting.copy(directionalIntensity = it)) },
                            valueDisplay = "${(project.lighting.directionalIntensity * 100).toInt()}%"
                        )
                        StudioSliderRow(
                            label = "Ambient Fill",
                            value = project.lighting.ambientIntensity,
                            valueRange = 0.15f..1.0f,
                            onValueChange = { viewModel.updateLighting(project.lighting.copy(ambientIntensity = it)) },
                            valueDisplay = "${(project.lighting.ambientIntensity * 100).toInt()}%"
                        )
                        StudioSliderRow(
                            label = "Fog Density",
                            value = project.lighting.fogDensity,
                            valueRange = 0f..0.05f,
                            onValueChange = { viewModel.updateLighting(project.lighting.copy(fogDensity = it)) },
                            valueDisplay = "${"%.3f".format(project.lighting.fogDensity)}"
                        )
                    }
                }
            }
        }
    }
}
