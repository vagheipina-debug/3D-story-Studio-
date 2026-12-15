package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.CropFree
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.Landscape
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.VoiceOverOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine3d.EvaluatedSceneFrame
import com.example.model.AnimationState
import com.example.model.AnimationStyle
import com.example.model.CharacterProfile
import com.example.model.FacialExpression
import com.example.model.PreviewQuality
import com.example.model.StoryProject
import com.example.model.TrackType
import com.example.ui.components.CharacterLibraryDialog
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
import com.example.ui.theme.StudioBorderStrong
import com.example.ui.theme.StudioElevatedPanel
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioGradientBlueStart
import com.example.ui.theme.StudioGradientIndigoEnd
import com.example.ui.theme.StudioPanelBg
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioSurfaceTop
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import com.example.viewmodel.StudioDestination
import com.example.viewmodel.StudioUiState
import com.example.viewmodel.StudioViewModel

private enum class InspectorTab(val label: String) {
    STYLE("Style"),
    ACTOR("Character"),
    ANIMATION("Animation"),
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
    var inspectorTab by remember { mutableStateOf(InspectorTab.STYLE) }
    val previewResolution = remember(state.previewAspectRatio, project.exportSettings.resolution.qualityTier) {
        com.example.model.ResolutionPreset.forAspectAndTier(
            state.previewAspectRatio,
            project.exportSettings.resolution.qualityTier
        )
    }

    if (state.fullscreenViewport) {
        Box(modifier = modifier.fillMaxSize().background(StudioBgPrimary)) {
            StudioViewport3D(
                frame = evaluatedFrame,
                resolution = previewResolution,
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
                    ViewportActionStrip(
                        state = state,
                        project = project,
                        viewModel = viewModel,
                        showInspectorButton = false,
                        isInspectorOpen = false,
                        onToggleInspector = {}
                    )
                    StudioViewport3D(
                        frame = evaluatedFrame,
                        resolution = previewResolution,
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
                    modifier = Modifier.width(300.dp).fillMaxHeight(),
                    contentPadding = PaddingValues(10.dp)
                ) {
                    InspectorContent(inspectorTab, { inspectorTab = it }, project, state, viewModel)
                }
            }
        } else {
            // Mobile-First Android Studio Layout: Large 9:16 Viewport + Compact Transport + Contextual Toolbar
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ViewportActionStrip(
                    state = state,
                    project = project,
                    viewModel = viewModel,
                    showInspectorButton = true,
                    isInspectorOpen = showInspectorSheet,
                    onToggleInspector = { showInspectorSheet = !showInspectorSheet }
                )

                StudioViewport3D(
                    frame = evaluatedFrame,
                    resolution = previewResolution,
                    previewQuality = project.previewQuality,
                    subtitleStyle = project.subtitleStyle,
                    showSafeArea = state.showSafeArea,
                    isPlaying = state.isPlaying,
                    onOrbitDrag = { dx, dy -> viewModel.orbitCameraBy(dx, dy) },
                    onPinchZoom = { z -> viewModel.zoomCameraBy(z) },
                    modifier = Modifier
                        .weight(if (showInspectorSheet) 0.54f else 1f)
                        .fillMaxWidth()
                )

                PlaybackTransportBar(state, project, viewModel)

                if (showInspectorSheet) {
                    StudioPanel(
                        modifier = Modifier
                            .weight(0.46f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(10.dp)
                    ) {
                        InspectorContent(inspectorTab, { inspectorTab = it }, project, state, viewModel)
                    }
                } else {
                    // Contextual Editing Toolbar — consistent heights, clear active borders, smooth horizontal scroll
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        contentPadding = PaddingValues(vertical = 2.dp)
                    ) {
                        item {
                            StudioSelectChip(
                                label = "Style & Toon",
                                selected = inspectorTab == InspectorTab.STYLE,
                                accent = StudioAccentPrimary,
                                onClick = {
                                    inspectorTab = InspectorTab.STYLE
                                    showInspectorSheet = true
                                },
                                modifier = Modifier.testTag("quick_style_inspector_chip")
                            )
                        }
                        item {
                            StudioSelectChip(
                                label = "Poses",
                                selected = inspectorTab == InspectorTab.ANIMATION,
                                accent = StudioAccentSecondary,
                                onClick = {
                                    inspectorTab = InspectorTab.ANIMATION
                                    showInspectorSheet = true
                                }
                            )
                        }
                        items(project.characters, key = { it.id }) { ch ->
                            StudioSelectChip(
                                label = ch.name,
                                selected = state.selectedCharacterId == ch.id,
                                icon = Icons.Outlined.Person,
                                accent = StudioAccentPrimary,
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
                                selected = state.manualCameraOverride || inspectorTab == InspectorTab.CAMERA,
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
                        item {
                            StudioSelectChip(
                                label = "Scene",
                                selected = inspectorTab == InspectorTab.SCENE,
                                icon = Icons.Outlined.Landscape,
                                accent = StudioAccentPrimary,
                                onClick = {
                                    inspectorTab = InspectorTab.SCENE
                                    showInspectorSheet = true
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
    isInspectorOpen: Boolean,
    onToggleInspector: () -> Unit
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        item {
            StudioSelectChip(
                label = state.previewAspectRatio,
                selected = state.previewAspectRatio == "9:16",
                icon = Icons.Outlined.AspectRatio,
                accent = StudioAccentPrimary,
                onClick = { viewModel.togglePreviewAspectRatio() },
                modifier = Modifier.testTag("viewport_aspect_ratio_chip")
            )
        }
        item {
            StudioSelectChip(
                label = "Safe",
                selected = state.showSafeArea,
                icon = Icons.Outlined.CropFree,
                accent = StudioAccentSecondary,
                onClick = { viewModel.toggleSafeArea() },
                modifier = Modifier.testTag("viewport_safe_zone_chip")
            )
        }
        item {
            val activeStyle = project.styleConfig.animationStyle
            StudioSelectChip(
                label = activeStyle.shortLabel,
                selected = true,
                accent = StudioAccentPrimary,
                onClick = {
                    val styles = AnimationStyle.entries
                    val next = styles[(activeStyle.ordinal + 1) % styles.size]
                    viewModel.selectAnimationStyle(next)
                },
                modifier = Modifier.testTag("viewport_animation_style_chip")
            )
        }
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
                    label = if (isInspectorOpen) "Close Tools" else "Inspector",
                    selected = isInspectorOpen,
                    icon = Icons.Outlined.Tune,
                    accent = StudioAccentPrimary,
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
    val totalDur = project.totalDurationSec.coerceAtLeast(1f)
    val progressFrac = (state.playbackTimeSec / totalDur).coerceIn(0f, 1f)
    val voiceMuted = state.isAudioMuted || state.isVoiceMuted
    val sfxMuted = state.isAudioMuted || state.isSfxMuted

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = StudioBgSecondary,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.verticalGradient(listOf(StudioBorderStrong, StudioBorder))
        ),
        shadowElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(StudioSurfaceTop, StudioBgSecondary)))
        ) {
            // Sleek full-width Canvas mini-timeline & scrub bar along top edge
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(16.dp)
                    .pointerInput(totalDur) {
                        detectTapGestures { offset ->
                            val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            viewModel.seekTo(frac * totalDur)
                        }
                    }
                    .pointerInput(totalDur) {
                        detectHorizontalDragGestures { change, _ ->
                            val frac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            viewModel.seekTo(frac * totalDur)
                        }
                    }
                    .testTag("playback_scrub_slider")
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .align(Alignment.Center)
                        .padding(horizontal = 10.dp)
                ) {
                    val trackH = size.height
                    val radius = CornerRadius(trackH / 2f, trackH / 2f)
                    drawRoundRect(
                        color = StudioElevatedPanel,
                        size = size,
                        cornerRadius = radius
                    )
                    // Subtle event markers along track
                    project.timelineEvents.forEach { ev ->
                        val c = when (ev.trackType) {
                            TrackType.SCENE -> StudioAccentPrimary.copy(alpha = 0.45f)
                            TrackType.CAMERA -> StudioAccentSecondary.copy(alpha = 0.45f)
                            TrackType.DIALOGUE, TrackType.SUBTITLE -> StudioSuccess.copy(alpha = 0.55f)
                            else -> return@forEach
                        }
                        val sx = (ev.startTimeSec / totalDur).coerceIn(0f, 1f) * size.width
                        val w = ((ev.durationSec / totalDur).coerceIn(0.01f, 1f) * size.width).coerceAtMost(size.width - sx)
                        if (w > 1f) {
                            drawRoundRect(
                                color = c,
                                topLeft = Offset(sx, 0f),
                                size = Size(w, trackH),
                                cornerRadius = radius
                            )
                        }
                    }
                    // Active playhead gradient fill + soft glow halo
                    val playX = (progressFrac * size.width).coerceIn(0f, size.width)
                    if (playX > 0f) {
                        drawRoundRect(
                            brush = Brush.horizontalGradient(listOf(StudioGradientBlueStart, StudioGradientIndigoEnd)),
                            size = Size(playX, trackH),
                            cornerRadius = radius
                        )
                    }
                    drawCircle(
                        color = StudioAccentPrimary.copy(alpha = 0.35f),
                        radius = trackH * 1.55f,
                        center = Offset(playX, trackH / 2f)
                    )
                    drawCircle(
                        color = Color.White,
                        radius = trackH * 0.90f,
                        center = Offset(playX, trackH / 2f)
                    )
                }
            }

            // Compact Single-Row Transport: [Timecode] [Stop] [Prev] [Play/Pause] [Next] [Voice] [SFX]
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .padding(horizontal = 8.dp)
            ) {
                val showAudioLabels = maxWidth >= 364.dp
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // Tabular single-line timecode (tap cycles speed)
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = StudioBgPrimary.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, StudioBorderStrong),
                        modifier = Modifier
                            .height(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                val next = when (state.playbackSpeed) {
                                    1f -> 1.5f
                                    1.5f -> 0.5f
                                    else -> 1f
                                }
                                viewModel.setPlaybackSpeed(next)
                            }
                            .testTag("transport_timecode")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = formatTimecode(state.playbackTimeSec),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontFeatureSettings = "tnum",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = StudioAccentPrimary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    // Core Transport Controls
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        IconButton(
                            onClick = { viewModel.stopPlayback() },
                            modifier = Modifier.size(36.dp).testTag("transport_stop_button")
                        ) {
                            Icon(Icons.Filled.Stop, contentDescription = "Stop", tint = StudioTextSecondary, modifier = Modifier.size(19.dp))
                        }
                        IconButton(
                            onClick = { viewModel.stepFrame(-1) },
                            modifier = Modifier.size(36.dp).testTag("transport_prev_button")
                        ) {
                            Icon(Icons.Outlined.SkipPrevious, contentDescription = "Previous frame", tint = StudioTextSecondary, modifier = Modifier.size(20.dp))
                        }
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(listOf(StudioGradientBlueStart, StudioGradientIndigoEnd))
                                )
                                .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                                .clickable { viewModel.togglePlayPause() }
                                .testTag("transport_play_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (state.isPlaying) "Pause" else "Play",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        IconButton(
                            onClick = { viewModel.stepFrame(1) },
                            modifier = Modifier.size(36.dp).testTag("transport_next_button")
                        ) {
                            Icon(Icons.Outlined.SkipNext, contentDescription = "Next frame", tint = StudioTextSecondary, modifier = Modifier.size(20.dp))
                        }
                    }

                    // Independent Voice & SFX Mute Controls
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        TransportAudioToggleChip(
                            label = if (showAudioLabels) "Voice" else null,
                            muted = voiceMuted,
                            activeIcon = Icons.Outlined.RecordVoiceOver,
                            mutedIcon = Icons.Outlined.VoiceOverOff,
                            activeAccent = StudioAccentPrimary,
                            contentDescription = if (voiceMuted) "Unmute voice dialogue" else "Mute voice dialogue",
                            onClick = { viewModel.toggleVoiceMute() },
                            modifier = Modifier.testTag("transport_voice_toggle")
                        )
                        TransportAudioToggleChip(
                            label = if (showAudioLabels) "SFX" else null,
                            muted = sfxMuted,
                            activeIcon = Icons.Outlined.GraphicEq,
                            mutedIcon = Icons.AutoMirrored.Filled.VolumeOff,
                            activeAccent = StudioAccentSecondary,
                            contentDescription = if (sfxMuted) "Unmute sound effects" else "Mute sound effects",
                            onClick = { viewModel.toggleSfxMute() },
                            modifier = Modifier.testTag("transport_sfx_toggle")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TransportAudioToggleChip(
    label: String?,
    muted: Boolean,
    activeIcon: androidx.compose.ui.graphics.vector.ImageVector,
    mutedIcon: androidx.compose.ui.graphics.vector.ImageVector,
    activeAccent: androidx.compose.ui.graphics.Color,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent by animateColorAsState(
        targetValue = if (muted) StudioError else activeAccent,
        animationSpec = tween(160),
        label = "audio_chip_accent"
    )
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = accent.copy(alpha = if (muted) 0.16f else 0.20f),
        border = BorderStroke(1.dp, accent.copy(alpha = if (muted) 0.75f else 0.58f)),
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = if (label != null) 8.dp else 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (muted) mutedIcon else activeIcon,
                contentDescription = contentDescription,
                tint = accent,
                modifier = Modifier.size(16.dp)
            )
            if (label != null) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = if (muted) StudioError else StudioTextPrimary,
                    maxLines = 1,
                    softWrap = false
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
    var showCharacterLibrary by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            items(InspectorTab.entries) { t ->
                StudioSelectChip(
                    label = t.label,
                    selected = tab == t,
                    onClick = { onSelectTab(t) },
                    modifier = Modifier.testTag("inspector_tab_${t.name.lowercase()}")
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (tab) {
                InspectorTab.STYLE -> {
                    styleInspectorItems(project = project, viewModel = viewModel)
                }

                InspectorTab.ACTOR -> {
                    val selectedChar: CharacterProfile? = project.characters.firstOrNull { it.id == state.selectedCharacterId }
                        ?: project.characters.firstOrNull()
                    if (selectedChar == null) {
                        item {
                            StudioSelectChip(
                                label = "Add from 100+ Library",
                                selected = true,
                                icon = Icons.Filled.Add,
                                accent = StudioAccentSecondary,
                                onClick = { showCharacterLibrary = true },
                                modifier = Modifier.testTag("studio_open_character_library")
                            )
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
                                item {
                                    StudioSelectChip(
                                        label = "100+ Library",
                                        selected = true,
                                        icon = Icons.Filled.Add,
                                        accent = StudioAccentSecondary,
                                        onClick = { showCharacterLibrary = true },
                                        modifier = Modifier.testTag("studio_open_character_library")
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
                            Text("Default Pose", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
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

                InspectorTab.ANIMATION -> {
                    item {
                        AnimationPoseInspectorContent(
                            project = project,
                            state = state,
                            viewModel = viewModel
                        )
                    }
                }

                InspectorTab.CAMERA -> {
                    cameraInspectorItems(project = project, state = state, viewModel = viewModel)
                }

                InspectorTab.SCENE -> {
                    sceneInspectorItems(project = project, viewModel = viewModel)
                }
            }
        }
    }

    if (showCharacterLibrary) {
        CharacterLibraryDialog(
            onDismiss = { showCharacterLibrary = false },
            onSelectEntry = { entry ->
                viewModel.addCharacterFromCatalog(entry)
                showCharacterLibrary = false
            }
        )
    }
}
