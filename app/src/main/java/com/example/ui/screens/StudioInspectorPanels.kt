package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.ColorLens
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Landscape
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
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
import com.example.engine3d.ScenePaletteEngine
import com.example.model.AnimationEasing
import com.example.model.AnimationState
import com.example.model.AnimationStyle
import com.example.model.CameraMovement
import com.example.model.CameraPreset
import com.example.model.CharacterProfile
import com.example.model.EnvironmentPreset
import com.example.model.FacialExpression
import com.example.model.LightingPreset
import com.example.model.PoseSequenceStep
import com.example.model.PreviewQuality
import com.example.model.SceneColorPalette
import com.example.model.StoryProject
import com.example.ui.components.CollapsibleStudioSection
import com.example.ui.components.StudioColorSwatches
import com.example.ui.components.StudioSelectChip
import com.example.ui.components.StudioSliderRow
import com.example.ui.components.formatTimecode
import com.example.ui.components.parseHexColor
import com.example.ui.theme.StudioAccentPrimary
import com.example.ui.theme.StudioAccentSecondary
import com.example.ui.theme.StudioBgPrimary
import com.example.ui.theme.StudioBgSecondary
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioElevatedPanel
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import com.example.viewmodel.StudioUiState
import com.example.viewmodel.StudioViewModel

private val OUTLINE_COLOR_SWATCHES = listOf("#12151E", "#050712", "#24131E", "#1A0F30", "#2F2620", "#FFFFFF")
private val SKY_COLOR_SWATCHES = listOf("#2196F3", "#24345C", "#3A1C4A", "#07091A", "#8EC5FC", "#122B4A", "#2D1956")
private val BG_HORIZON_SWATCHES = listOf("#8AD8FF", "#D67B5A", "#FF865E", "#1E1442", "#FDE2E4", "#5EA3D0", "#9D65C9")
private val GROUND_COLOR_SWATCHES = listOf("#4CC45C", "#5A6270", "#7A5248", "#171D33", "#95D5B2", "#3F5E78", "#2D7D6E")

/**
 * Style A / B / C selector, Outline & Toon Settings, Scene Color Palettes, and Mobile Performance Modes.
 */
fun LazyListScope.styleInspectorItems(
    project: StoryProject,
    viewModel: StudioViewModel
) {
    val styleCfg = project.styleConfig

    item {
        CollapsibleStudioSection(
            title = "Animation Style",
            subtitle = styleCfg.animationStyle.displayName,
            badge = styleCfg.animationStyle.shortLabel,
            icon = Icons.Outlined.AutoAwesome,
            initiallyExpanded = true,
            containerColor = StudioBgSecondary
        ) {
            AnimationStyle.entries.forEach { style ->
                val selected = styleCfg.animationStyle == style
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) StudioAccentPrimary.copy(alpha = 0.20f) else StudioElevatedPanel,
                    border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) StudioAccentPrimary else StudioBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { viewModel.selectAnimationStyle(style) }
                        .testTag("style_option_${style.name.lowercase()}")
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = style.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (selected) StudioTextPrimary else StudioTextPrimary.copy(alpha = 0.9f),
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                        Text(
                            text = style.subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioTextSecondary
                        )
                    }
                }
            }
        }
    }

    item {
        CollapsibleStudioSection(
            title = "Outline & Toon Settings",
            subtitle = if (styleCfg.outlinesEnabled) "Outlines On · Toon ${(styleCfg.toonShadingIntensity * 100).toInt()}%" else "Outlines Off",
            icon = Icons.Outlined.Brush,
            initiallyExpanded = true,
            containerColor = StudioBgSecondary
        ) {
            StudioToggleRow(
                label = "Character & Scene Outlines",
                checked = styleCfg.outlinesEnabled,
                onCheckedChange = { viewModel.updateStyleConfig(styleCfg.copy(outlinesEnabled = it)) },
                testTag = "toggle_outlines_switch"
            )
            if (styleCfg.outlinesEnabled) {
                StudioSliderRow(
                    label = "Outline Thickness",
                    value = styleCfg.outlineThickness,
                    valueRange = 0.4f..2.2f,
                    onValueChange = { viewModel.updateStyleConfig(styleCfg.copy(outlineThickness = it)) },
                    valueDisplay = "${"%.2f".format(styleCfg.outlineThickness)}x"
                )
                StudioColorSwatches(
                    label = "Outline Ink Color",
                    selectedHex = styleCfg.outlineColorHex,
                    swatches = OUTLINE_COLOR_SWATCHES,
                    onSelect = { viewModel.updateStyleConfig(styleCfg.copy(outlineColorHex = it), recordUndo = true) }
                )
            }
            StudioSliderRow(
                label = "Toon Shading Intensity",
                value = styleCfg.toonShadingIntensity,
                valueRange = 0f..1f,
                onValueChange = { viewModel.updateStyleConfig(styleCfg.copy(toonShadingIntensity = it)) },
                valueDisplay = "${(styleCfg.toonShadingIntensity * 100).toInt()}%"
            )
            StudioSliderRow(
                label = "Shadow Intensity",
                value = styleCfg.shadowIntensity,
                valueRange = 0f..1f,
                onValueChange = { viewModel.updateStyleConfig(styleCfg.copy(shadowIntensity = it)) },
                valueDisplay = "${(styleCfg.shadowIntensity * 100).toInt()}%"
            )
            StudioSliderRow(
                label = "Lighting Intensity",
                value = styleCfg.lightingIntensity,
                valueRange = 0.4f..1.6f,
                onValueChange = { viewModel.updateStyleConfig(styleCfg.copy(lightingIntensity = it)) },
                valueDisplay = "${(styleCfg.lightingIntensity * 100).toInt()}%"
            )
            StudioToggleRow(
                label = "Flat Shading Mode",
                checked = styleCfg.flatShadingEnabled,
                onCheckedChange = { viewModel.updateStyleConfig(styleCfg.copy(flatShadingEnabled = it)) },
                testTag = "toggle_flat_shading_switch"
            )
            if (styleCfg.animationStyle == AnimationStyle.LAYERED_2_5D) {
                StudioSliderRow(
                    label = "2.5D Layer Parallax Depth",
                    value = styleCfg.parallaxStrength,
                    valueRange = 0.2f..1.8f,
                    onValueChange = { viewModel.updateStyleConfig(styleCfg.copy(parallaxStrength = it)) },
                    valueDisplay = "${(styleCfg.parallaxStrength * 100).toInt()}%"
                )
            }
        }
    }

    item {
        CollapsibleStudioSection(
            title = "Scene Color Palettes",
            subtitle = project.colorPalette.displayName,
            icon = Icons.Outlined.ColorLens,
            initiallyExpanded = false,
            containerColor = StudioBgSecondary
        ) {
            SceneColorPalette.entries.forEach { pal ->
                val selected = project.colorPalette == pal
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) StudioAccentSecondary.copy(alpha = 0.18f) else StudioElevatedPanel,
                    border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) StudioAccentSecondary else StudioBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { viewModel.applyColorPalette(pal) }
                        .testTag("palette_option_${pal.name.lowercase()}")
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(pal.displayName, style = MaterialTheme.typography.titleSmall, color = StudioTextPrimary)
                            Text(
                                pal.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            pal.swatchHexes.forEach { hex ->
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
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

    item {
        CollapsibleStudioSection(
            title = "Mobile Performance Mode",
            subtitle = project.previewQuality.summary,
            badge = project.previewQuality.displayName,
            icon = Icons.Outlined.Speed,
            initiallyExpanded = false,
            containerColor = StudioBgSecondary
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                PreviewQuality.entries.forEach { mode ->
                    StudioSelectChip(
                        label = mode.displayName,
                        selected = project.previewQuality == mode,
                        onClick = { viewModel.setPreviewQuality(mode) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Text(
                text = project.previewQuality.summary,
                style = MaterialTheme.typography.labelSmall,
                color = StudioTextSecondary
            )
        }
    }
}

/**
 * Full 18-pose Animation Library, Easing/Intensity/Hold controls, and Multi-Pose Sequence Builder.
 */
@Composable
fun AnimationPoseInspectorContent(
    project: StoryProject,
    state: StudioUiState,
    viewModel: StudioViewModel
) {
    val selectedChar: CharacterProfile? = project.characters.firstOrNull { it.id == state.selectedCharacterId }
        ?: project.characters.firstOrNull()

    if (selectedChar == null) {
        Text("No characters in scene. Add one in Characters.", style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
        return
    }

    var poseDuration by remember { mutableFloatStateOf(1.6f) }
    var poseEasing by remember { mutableStateOf(AnimationEasing.SNAPPY_CARTOON) }
    var poseIntensity by remember { mutableFloatStateOf(1.0f) }
    var holdPose by remember { mutableStateOf(false) }
    val customQueue = remember { mutableStateListOf<PoseSequenceStep>() }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Actor selector
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(project.characters, key = { it.id }) { ch ->
                StudioSelectChip(
                    label = ch.name,
                    selected = ch.id == selectedChar.id,
                    onClick = { viewModel.selectCharacter(ch.id) }
                )
            }
        }

        // Pose Library
        CollapsibleStudioSection(
            title = "Pose Library (${AnimationState.entries.size} Poses)",
            subtitle = "Active: ${selectedChar.defaultAnimation.displayName}",
            icon = Icons.Outlined.Animation,
            initiallyExpanded = true,
            containerColor = StudioBgSecondary
        ) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(AnimationState.entries) { anim ->
                    StudioSelectChip(
                        label = anim.displayName,
                        selected = selectedChar.defaultAnimation == anim,
                        onClick = { viewModel.updateCharacter(selectedChar.copy(defaultAnimation = anim)) }
                    )
                }
            }
            Text("Facial Expression", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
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

        // Keyframe Timing, Easing & Snappy Cartoon Motion
        CollapsibleStudioSection(
            title = "Keyframe Timing & Easing",
            subtitle = "${poseEasing.displayName} · ${"%.1f".format(poseDuration)}s",
            icon = Icons.Outlined.Tune,
            initiallyExpanded = true,
            containerColor = StudioBgSecondary
        ) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(AnimationEasing.entries) { ease ->
                    StudioSelectChip(
                        label = ease.displayName,
                        selected = poseEasing == ease,
                        accent = StudioAccentSecondary,
                        onClick = { poseEasing = ease }
                    )
                }
            }
            StudioSliderRow(
                label = "Pose Duration",
                value = poseDuration,
                valueRange = 0.4f..6.0f,
                onValueChange = { poseDuration = it },
                valueDisplay = "${"%.1f".format(poseDuration)}s"
            )
            StudioSliderRow(
                label = "Movement Intensity",
                value = poseIntensity,
                valueRange = 0.4f..1.6f,
                onValueChange = { poseIntensity = it },
                valueDisplay = "${(poseIntensity * 100).toInt()}%"
            )
            StudioToggleRow(
                label = "Hold Pose (Freeze Silhouette)",
                checked = holdPose,
                onCheckedChange = { holdPose = it }
            )
            Button(
                onClick = {
                    viewModel.addPoseKeyframeAtPlayhead(
                        characterName = selectedChar.name,
                        animation = selectedChar.defaultAnimation,
                        expression = selectedChar.expression,
                        durationSec = poseDuration,
                        easing = poseEasing,
                        intensity = poseIntensity,
                        holdPose = holdPose
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = StudioAccentPrimary),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("keyframe_pose_button")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, tint = StudioBgPrimary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    "Keyframe ${selectedChar.defaultAnimation.displayName} at ${formatTimecode(state.playbackTimeSec)}",
                    color = StudioBgPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Reusable Multi-Pose Sequence Builder
        CollapsibleStudioSection(
            title = "Pose Sequence Builder",
            subtitle = "Chain multiple poses onto the timeline",
            icon = Icons.Outlined.PlaylistAdd,
            initiallyExpanded = false,
            containerColor = StudioBgSecondary
        ) {
            Text("Quick Presets (1-Tap Insert)", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
            ScenePaletteEngine.BUILTIN_SEQUENCES.forEach { seq ->
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = StudioElevatedPanel,
                    border = BorderStroke(1.dp, StudioBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { viewModel.addPoseSequenceAtPlayhead(selectedChar.name, seq.steps, seq.name) }
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(seq.name, style = MaterialTheme.typography.titleSmall, color = StudioTextPrimary)
                            Text(seq.description, style = MaterialTheme.typography.labelSmall, color = StudioTextSecondary)
                        }
                        Icon(Icons.Filled.Add, contentDescription = "Insert ${seq.name}", tint = StudioAccentPrimary)
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            Text("Custom Sequence Queue (${customQueue.size})", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        customQueue.add(
                            PoseSequenceStep(
                                animation = selectedChar.defaultAnimation,
                                expression = selectedChar.expression,
                                durationSec = poseDuration,
                                easing = poseEasing,
                                intensity = poseIntensity,
                                holdPose = holdPose
                            )
                        )
                    },
                    border = BorderStroke(1.dp, StudioAccentPrimary),
                    modifier = Modifier.weight(1f).height(44.dp)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, tint = StudioAccentPrimary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Queue Pose", color = StudioTextPrimary)
                }
                if (customQueue.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { customQueue.clear() },
                        border = BorderStroke(1.dp, StudioBorder),
                        modifier = Modifier.height(44.dp)
                    ) {
                        Icon(Icons.Outlined.DeleteSweep, contentDescription = "Clear queue", tint = StudioTextSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }
            if (customQueue.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(customQueue.size) { idx ->
                        val step = customQueue[idx]
                        StudioSelectChip(
                            label = "${idx + 1}. ${step.animation.displayName}",
                            selected = true,
                            onClick = { customQueue.removeAt(idx) }
                        )
                    }
                }
                Button(
                    onClick = {
                        viewModel.addPoseSequenceAtPlayhead(selectedChar.name, customQueue.toList(), "Custom Sequence")
                        customQueue.clear()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StudioAccentSecondary),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().height(46.dp)
                ) {
                    Text("Stamp ${customQueue.size}-Pose Sequence to Timeline", color = StudioBgPrimary, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/**
 * Cinematic Camera Presets, Motion Controls (Speed, Zoom, Rotation, FOV, Focus Target, Duration), and 1-tap Keyframing.
 */
fun LazyListScope.cameraInspectorItems(
    project: StoryProject,
    state: StudioUiState,
    viewModel: StudioViewModel
) {
    val cam = project.cameraConfig

    item {
        CollapsibleStudioSection(
            title = "Shot Framing & Motion",
            subtitle = "${cam.preset.displayName} · ${cam.movement.displayName}",
            icon = Icons.Outlined.Videocam,
            initiallyExpanded = true,
            containerColor = StudioBgSecondary
        ) {
            Text("Camera Angle Preset", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(CameraPreset.entries) { preset ->
                    StudioSelectChip(
                        label = preset.displayName,
                        selected = cam.preset == preset,
                        onClick = { viewModel.updateCameraConfig(cam.copy(preset = preset), overrideTimeline = false) }
                    )
                }
            }
            Text("Cinematic Movement", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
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
            Text("Focus Target", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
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
    }

    item {
        CollapsibleStudioSection(
            title = "Camera Parameters",
            subtitle = "FOV ${cam.fov.toInt()}° · Zoom ${"%.2f".format(cam.zoom)}x · ${"%.1f".format(cam.durationSec)}s",
            icon = Icons.Outlined.Tune,
            initiallyExpanded = true,
            containerColor = StudioBgSecondary
        ) {
            StudioSliderRow(
                label = "Motion Speed",
                value = cam.speed,
                valueRange = 0.3f..2.2f,
                onValueChange = { viewModel.updateCameraConfig(cam.copy(speed = it), overrideTimeline = false) },
                valueDisplay = "${"%.2f".format(cam.speed)}x"
            )
            StudioSliderRow(
                label = "Zoom Multiplier",
                value = cam.zoom,
                valueRange = 0.65f..1.75f,
                onValueChange = { viewModel.updateCameraConfig(cam.copy(zoom = it)) },
                valueDisplay = "${"%.2f".format(cam.zoom)}x"
            )
            StudioSliderRow(
                label = "Orbit Rotation",
                value = cam.orbitYawDeg,
                valueRange = -180f..180f,
                onValueChange = { viewModel.updateCameraConfig(cam.copy(orbitYawDeg = it)) },
                valueDisplay = "${cam.orbitYawDeg.toInt()}°"
            )
            StudioSliderRow(
                label = "Field of View (FOV)",
                value = cam.fov,
                valueRange = 28f..68f,
                onValueChange = { viewModel.updateCameraConfig(cam.copy(fov = it)) },
                valueDisplay = "${cam.fov.toInt()}°"
            )
            StudioSliderRow(
                label = "Shot Duration",
                value = cam.durationSec,
                valueRange = 0.6f..10.0f,
                onValueChange = { viewModel.updateCameraConfig(cam.copy(durationSec = it), overrideTimeline = false) },
                valueDisplay = "${"%.1f".format(cam.durationSec)}s"
            )
            StudioSliderRow(
                label = "Manual Distance",
                value = cam.distance,
                valueRange = 2.5f..16f,
                onValueChange = { viewModel.updateCameraConfig(cam.copy(distance = it)) },
                valueDisplay = "${"%.1f".format(cam.distance)}m"
            )
        }
    }

    item {
        Button(
            onClick = {
                viewModel.addCameraKeyframeAtPlayhead(
                    preset = cam.preset,
                    movement = cam.movement,
                    targetName = cam.targetCharacterName,
                    speed = cam.speed,
                    zoom = cam.zoom,
                    rotationDeg = cam.orbitYawDeg,
                    fov = cam.fov,
                    durationSec = cam.durationSec
                )
            },
            colors = ButtonDefaults.buttonColors(containerColor = StudioAccentSecondary),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("keyframe_camera_button")
        ) {
            Icon(Icons.Outlined.AddAPhoto, contentDescription = null, tint = StudioBgPrimary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Keyframe Camera at ${formatTimecode(state.playbackTimeSec)}", color = StudioBgPrimary, fontWeight = FontWeight.SemiBold)
        }
    }
}

/**
 * Environment switcher, Time of Day / Lighting, and Sky / Background / Ground color customization.
 */
fun LazyListScope.sceneInspectorItems(
    project: StoryProject,
    viewModel: StudioViewModel
) {
    item {
        CollapsibleStudioSection(
            title = "Environment & Mood",
            subtitle = "${project.activeEnvironment.displayName} · ${project.lighting.preset.displayName}",
            icon = Icons.Outlined.Landscape,
            initiallyExpanded = true,
            containerColor = StudioBgSecondary
        ) {
            Text("Worlds (${EnvironmentPreset.entries.size})", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(EnvironmentPreset.entries) { env ->
                    StudioSelectChip(
                        label = env.displayName,
                        selected = project.activeEnvironment == env,
                        onClick = { viewModel.selectEnvironment(env) }
                    )
                }
            }
            Text("Time of Day / Lighting", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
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
            StudioSliderRow(
                label = "Sunlight",
                value = project.lighting.directionalIntensity,
                valueRange = 0.2f..1.5f,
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
                label = "Atmospheric Fog",
                value = project.lighting.fogDensity,
                valueRange = 0f..0.05f,
                onValueChange = { viewModel.updateLighting(project.lighting.copy(fogDensity = it)) },
                valueDisplay = "${"%.3f".format(project.lighting.fogDensity)}"
            )
        }
    }

    item {
        CollapsibleStudioSection(
            title = "Sky, Ground & Backdrop Colors",
            subtitle = "Customize world tones directly",
            icon = Icons.Outlined.ColorLens,
            initiallyExpanded = false,
            containerColor = StudioBgSecondary
        ) {
            StudioColorSwatches(
                label = "Sky Top Color",
                selectedHex = project.lighting.skyTopColorHex ?: "",
                swatches = SKY_COLOR_SWATCHES,
                onSelect = { viewModel.updateEnvironmentColors(skyTopHex = it) }
            )
            StudioColorSwatches(
                label = "Background Horizon",
                selectedHex = project.lighting.backgroundColorHex ?: "",
                swatches = BG_HORIZON_SWATCHES,
                onSelect = { viewModel.updateEnvironmentColors(backgroundHex = it) }
            )
            StudioColorSwatches(
                label = "Ground Color",
                selectedHex = project.lighting.groundColorHex ?: "",
                swatches = GROUND_COLOR_SWATCHES,
                onSelect = { viewModel.updateEnvironmentColors(groundHex = it) }
            )
            OutlinedButton(
                onClick = { viewModel.resetEnvironmentColors() },
                border = BorderStroke(1.dp, StudioBorder),
                modifier = Modifier.fillMaxWidth().height(42.dp)
            ) {
                Text("Reset World Colors to Preset Default", color = StudioTextSecondary)
            }
        }
    }
}

@Composable
private fun StudioToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = StudioTextPrimary,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = StudioBgPrimary,
                checkedTrackColor = StudioAccentPrimary
            )
        )
    }
}
