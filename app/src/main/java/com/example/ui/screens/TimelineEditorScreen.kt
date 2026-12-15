package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.outlined.ZoomOut
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine3d.EvaluatedSceneFrame
import com.example.model.AnimationEasing
import com.example.model.TimelineEvent
import com.example.model.TrackType
import com.example.ui.components.StudioPanel
import com.example.ui.components.StudioSelectChip
import com.example.ui.components.StudioSliderRow
import com.example.ui.components.StudioViewport3D
import com.example.ui.components.WaveformBars
import com.example.ui.components.formatTimecode
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.StudioAccentPrimary
import com.example.ui.theme.StudioBgPrimary
import com.example.ui.theme.StudioBgSecondary
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioElevatedPanel
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioPanelBg
import com.example.ui.theme.StudioTextMuted
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import com.example.ui.theme.TrackCameraColor
import com.example.ui.theme.TrackCharacter1Color
import com.example.ui.theme.TrackCharacter2Color
import com.example.ui.theme.TrackDialogueColor
import com.example.ui.theme.TrackMusicColor
import com.example.ui.theme.TrackSceneColor
import com.example.ui.theme.TrackSfxColor
import com.example.ui.theme.TrackSubtitleColor
import com.example.viewmodel.StudioUiState
import com.example.viewmodel.StudioViewModel

private data class TimelineTrackRowSpec(
    val id: String,
    val title: String,
    val color: Color,
    val events: List<TimelineEvent>
)

@Composable
fun TimelineEditorScreen(
    state: StudioUiState,
    evaluatedFrame: EvaluatedSceneFrame?,
    viewModel: StudioViewModel,
    modifier: Modifier = Modifier
) {
    val project = state.activeProject ?: return
    var pxPerSecDp by remember { mutableFloatStateOf(72f) }
    var snapEnabled by remember { mutableStateOf(true) }
    var showMiniPreview by remember { mutableStateOf(true) }

    val totalSec = (project.totalDurationSec + 2f).coerceAtLeast(8f)
    val timelineWidthDp = (totalSec * pxPerSecDp).dp
    val hScroll = rememberScrollState()
    val vScroll = rememberScrollState()
    val density = LocalDensity.current

    val trackRows = remember(project.timelineEvents, project.characters) {
        val list = mutableListOf<TimelineTrackRowSpec>()
        list.add(TimelineTrackRowSpec("scene", "Scene", TrackSceneColor, project.timelineEvents.filter { it.trackType == TrackType.SCENE || it.trackType == TrackType.TRANSITION }))
        list.add(TimelineTrackRowSpec("camera", "Camera", TrackCameraColor, project.timelineEvents.filter { it.trackType == TrackType.CAMERA }))
        project.characters.forEachIndexed { idx, ch ->
            val col = if (idx % 2 == 0) TrackCharacter1Color else TrackCharacter2Color
            list.add(
                TimelineTrackRowSpec(
                    id = "char_${ch.id}",
                    title = ch.name,
                    color = col,
                    events = project.timelineEvents.filter {
                        it.trackType == TrackType.CHARACTER && it.characterName.equals(ch.name, ignoreCase = true)
                    }
                )
            )
        }
        list.add(TimelineTrackRowSpec("dialogue", "Dialogue", TrackDialogueColor, project.timelineEvents.filter { it.trackType == TrackType.DIALOGUE }))
        list.add(TimelineTrackRowSpec("vfx", "VFX", TrackCameraColor, project.timelineEvents.filter { it.trackType == TrackType.VFX }))
        list.add(TimelineTrackRowSpec("sfx", "SFX", TrackSfxColor, project.timelineEvents.filter { it.trackType == TrackType.SFX }))
        list.add(TimelineTrackRowSpec("music", "Music", TrackMusicColor, project.timelineEvents.filter { it.trackType == TrackType.MUSIC }))
        list.add(TimelineTrackRowSpec("subtitle", "Subtitles", TrackSubtitleColor, project.timelineEvents.filter { it.trackType == TrackType.SUBTITLE }))
        list
    }

    val selectedEvent = project.timelineEvents.firstOrNull { it.id == state.selectedEventId }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(StudioBgPrimary)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Optional Compact Live Preview Strip
        if (showMiniPreview) {
            val miniRes = remember(state.previewAspectRatio, project.exportSettings.resolution.qualityTier) {
                com.example.model.ResolutionPreset.forAspectAndTier(
                    state.previewAspectRatio,
                    project.exportSettings.resolution.qualityTier
                )
            }
            StudioViewport3D(
                frame = evaluatedFrame,
                resolution = miniRes,
                previewQuality = project.previewQuality,
                subtitleStyle = project.subtitleStyle,
                showSafeArea = state.showSafeArea,
                isPlaying = state.isPlaying,
                onOrbitDrag = { dx, dy -> viewModel.orbitCameraBy(dx, dy) },
                onPinchZoom = { z -> viewModel.zoomCameraBy(z) },
                modifier = Modifier.fillMaxWidth().height(155.dp)
            )
        }

        // Timeline Transport & Zoom Toolbar (horizontally scrollable on narrow screens so controls never overlap)
        StudioPanel(
            containerColor = StudioBgSecondary,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
        ) {
            val toolbarScroll = rememberScrollState()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(toolbarScroll),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(7.dp),
                    color = StudioPanelBg,
                    border = BorderStroke(1.dp, StudioBorder)
                ) {
                    Text(
                        text = formatTimecode(state.playbackTimeSec),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontFeatureSettings = "tnum",
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = StudioAccentPrimary,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
                IconButton(onClick = { viewModel.stopPlayback() }, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Filled.Stop, contentDescription = "Stop", tint = StudioTextSecondary, modifier = Modifier.size(19.dp))
                }
                IconButton(onClick = { viewModel.stepFrame(-1) }, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Outlined.SkipPrevious, contentDescription = "Previous frame", tint = StudioTextSecondary, modifier = Modifier.size(20.dp))
                }
                Surface(
                    shape = CircleShape,
                    color = StudioAccentPrimary,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .clickable { viewModel.togglePlayPause() }
                        .testTag("timeline_play_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = "Play or pause",
                            tint = StudioBgPrimary,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
                IconButton(onClick = { viewModel.stepFrame(1) }, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Outlined.SkipNext, contentDescription = "Next frame", tint = StudioTextSecondary, modifier = Modifier.size(20.dp))
                }
                StudioSelectChip(
                    label = if (showMiniPreview) "Hide 3D" else "Show 3D",
                    selected = showMiniPreview,
                    onClick = { showMiniPreview = !showMiniPreview }
                )
                StudioSelectChip(
                    label = "Snap",
                    selected = snapEnabled,
                    onClick = { snapEnabled = !snapEnabled }
                )
                IconButton(onClick = { pxPerSecDp = (pxPerSecDp - 16f).coerceAtLeast(36f) }, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Outlined.ZoomOut, contentDescription = "Zoom out timeline", tint = StudioTextSecondary)
                }
                IconButton(onClick = { pxPerSecDp = (pxPerSecDp + 16f).coerceAtMost(150f) }, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Outlined.ZoomIn, contentDescription = "Zoom in timeline", tint = StudioTextSecondary)
                }
            }
        }

        // Multi-Track Scrollable Timeline Grid
        val rulerHeightDp = 32.dp
        val trackHeightDp = 48.dp
        Surface(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("timeline_tracks_container"),
            shape = RoundedCornerShape(12.dp),
            color = StudioPanelBg,
            border = BorderStroke(1.dp, StudioBorder)
        ) {
            Row(modifier = Modifier.fillMaxSize()) {
                // Fixed Left Track Headers
                Column(
                    modifier = Modifier
                        .width(94.dp)
                        .fillMaxHeight()
                        .background(StudioBgSecondary)
                        .verticalScroll(vScroll)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(rulerHeightDp)
                            .border(0.5.dp, StudioBorder)
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = "TRACKS",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp),
                            color = StudioTextMuted,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    trackRows.forEach { track ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(trackHeightDp)
                                .border(0.5.dp, StudioBorder)
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.5.dp)
                                    .height(24.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(track.color)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                    color = StudioTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${track.events.size}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontSize = 9.5.sp),
                                    color = StudioTextMuted,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                // Horizontally Scrollable Ruler + Clips + Playhead
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .horizontalScroll(hScroll)
                        .verticalScroll(vScroll)
                ) {
                    Column(modifier = Modifier.width(timelineWidthDp)) {
                        // Interactive Time Ruler with major/minor Canvas ticks (tap or drag to scrub playhead)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(rulerHeightDp)
                                .background(StudioBgSecondary)
                                .border(0.5.dp, StudioBorder)
                                .pointerInput(pxPerSecDp, snapEnabled) {
                                    detectTapGestures { offset ->
                                        val dpX = with(density) { offset.x.toDp().value }
                                        val rawT = dpX / pxPerSecDp
                                        val snapped = if (snapEnabled) kotlin.math.round(rawT * 4f) / 4f else rawT
                                        viewModel.seekTo(snapped)
                                    }
                                }
                                .pointerInput(pxPerSecDp, snapEnabled) {
                                    detectHorizontalDragGestures { change, _ ->
                                        val dpX = with(density) { change.position.x.toDp().value }
                                        val rawT = dpX / pxPerSecDp
                                        val snapped = if (snapEnabled) kotlin.math.round(rawT * 4f) / 4f else rawT
                                        viewModel.seekTo(snapped)
                                    }
                                }
                        ) {
                            val wholeSecs = totalSec.toInt()
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val pxPerSec = pxPerSecDp.dp.toPx()
                                for (sec in 0..wholeSecs) {
                                    val x = sec * pxPerSec
                                    drawLine(
                                        color = StudioTextMuted.copy(alpha = 0.65f),
                                        start = Offset(x, size.height * 0.45f),
                                        end = Offset(x, size.height),
                                        strokeWidth = 1.5f
                                    )
                                    val halfX = x + pxPerSec * 0.5f
                                    if (halfX < size.width) {
                                        drawLine(
                                            color = StudioTextMuted.copy(alpha = 0.30f),
                                            start = Offset(halfX, size.height * 0.72f),
                                            end = Offset(halfX, size.height),
                                            strokeWidth = 1f
                                        )
                                    }
                                }
                            }
                            for (sec in 0..wholeSecs) {
                                Text(
                                    text = "${sec}s",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontFeatureSettings = "tnum",
                                        fontSize = 10.sp
                                    ),
                                    color = StudioTextSecondary,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.offset(x = (sec * pxPerSecDp + 4f).dp, y = 4.dp)
                                )
                            }
                        }

                        // Track Lanes
                        trackRows.forEachIndexed { laneIdx, track ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(trackHeightDp)
                                    .background(if (laneIdx % 2 == 0) StudioPanelBg else StudioBgPrimary.copy(alpha = 0.55f))
                                    .border(0.5.dp, StudioBorder)
                            ) {
                                track.events.forEach { ev ->
                                    val isSelected = ev.id == state.selectedEventId
                                    val leftDp = (ev.startTimeSec * pxPerSecDp).dp
                                    val widthDp = (ev.durationSec * pxPerSecDp).coerceAtLeast(42f).dp
                                    val linkedAudio = if (ev.audioFileName != null) {
                                        project.audioAssets.firstOrNull { it.fileName.equals(ev.audioFileName, ignoreCase = true) }
                                    } else null

                                    Surface(
                                        modifier = Modifier
                                            .offset(x = leftDp, y = 4.dp)
                                            .width(widthDp)
                                            .height(40.dp)
                                            .clip(RoundedCornerShape(7.dp))
                                            .clickable { viewModel.selectEvent(ev.id) },
                                        shape = RoundedCornerShape(7.dp),
                                        color = track.color.copy(alpha = if (isSelected) 0.44f else 0.24f),
                                        border = BorderStroke(
                                            width = if (isSelected) 1.6.dp else 1.dp,
                                            color = if (isSelected) Color.White else track.color.copy(alpha = 0.78f)
                                        )
                                    ) {
                                        Box(modifier = Modifier.fillMaxSize().padding(horizontal = 7.dp, vertical = 3.dp)) {
                                            if (linkedAudio != null && linkedAudio.waveformPeaks.isNotEmpty()) {
                                                WaveformBars(
                                                    peaks = linkedAudio.waveformPeaks,
                                                    color = track.color.copy(alpha = 0.45f),
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                            Text(
                                                text = ev.label,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = StudioTextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.align(Alignment.CenterStart)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Prominent Playhead Handle + Needle
                    val playheadOffsetDp = (state.playbackTimeSec * pxPerSecDp).dp
                    val totalGridHeightDp = rulerHeightDp + (trackHeightDp * trackRows.size)
                    Box(
                        modifier = Modifier
                            .offset(x = playheadOffsetDp - 6.dp)
                            .width(12.dp)
                            .height(totalGridHeightDp)
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val cx = size.width / 2f
                            val capPath = Path().apply {
                                moveTo(cx - 5.dp.toPx(), 0f)
                                lineTo(cx + 5.dp.toPx(), 0f)
                                lineTo(cx + 5.dp.toPx(), 8.dp.toPx())
                                lineTo(cx, 14.dp.toPx())
                                lineTo(cx - 5.dp.toPx(), 8.dp.toPx())
                                close()
                            }
                            drawPath(capPath, color = StudioError)
                            drawLine(
                                color = StudioError,
                                start = Offset(cx, 12.dp.toPx()),
                                end = Offset(cx, size.height),
                                strokeWidth = 2.dp.toPx()
                            )
                        }
                    }
                }
            }
        }

        // Selected Clip Inspector (Move, Trim, Split, Subtitle Edit, Delete)
        if (selectedEvent != null) {
            StudioPanel(
                containerColor = StudioElevatedPanel,
                contentPadding = PaddingValues(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${selectedEvent.trackType.displayName} Clip · ${selectedEvent.label}",
                            style = MaterialTheme.typography.titleSmall,
                            color = StudioTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${formatTimecode(selectedEvent.startTimeSec)} → ${formatTimecode(selectedEvent.endTimeSec)} (${"%.2f".format(selectedEvent.durationSec)}s)",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = StudioTextSecondary
                        )
                    }
                    Row {
                        IconButton(
                            onClick = { viewModel.splitSelectedEventAtPlayhead() },
                            modifier = Modifier.size(36.dp).testTag("split_clip_button")
                        ) {
                            Icon(Icons.Outlined.ContentCut, contentDescription = "Split clip at playhead", tint = StudioAccentPrimary, modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = { viewModel.deleteTimelineEvent(selectedEvent.id) },
                            modifier = Modifier.size(36.dp).testTag("delete_clip_button")
                        ) {
                            Icon(Icons.Outlined.Delete, contentDescription = "Delete clip", tint = StudioError, modifier = Modifier.size(18.dp))
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    StudioSliderRow(
                        label = "Start Time",
                        value = selectedEvent.startTimeSec,
                        valueRange = 0f..totalSec,
                        onValueChange = { nextStart ->
                            val snapped = if (snapEnabled) kotlin.math.round(nextStart * 4f) / 4f else nextStart
                            viewModel.updateTimelineEvent(selectedEvent.copy(startTimeSec = snapped))
                        },
                        valueDisplay = "${"%.2f".format(selectedEvent.startTimeSec)}s",
                        modifier = Modifier.weight(1f)
                    )
                    StudioSliderRow(
                        label = "Duration",
                        value = selectedEvent.durationSec,
                        valueRange = 0.25f..12f,
                        onValueChange = { nextDur ->
                            val snapped = if (snapEnabled) kotlin.math.round(nextDur * 4f) / 4f else nextDur
                            viewModel.updateTimelineEvent(selectedEvent.copy(durationSec = snapped.coerceAtLeast(0.25f)))
                        },
                        valueDisplay = "${"%.2f".format(selectedEvent.durationSec)}s",
                        modifier = Modifier.weight(1f)
                    )
                }
                if (selectedEvent.trackType == TrackType.CHARACTER) {
                    Spacer(Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(AnimationEasing.entries) { ease ->
                            StudioSelectChip(
                                label = ease.displayName,
                                selected = selectedEvent.easing == ease,
                                onClick = { viewModel.updateTimelineEvent(selectedEvent.copy(easing = ease)) }
                            )
                        }
                        item {
                            StudioSelectChip(
                                label = if (selectedEvent.holdPose) "Hold: ON" else "Hold: OFF",
                                selected = selectedEvent.holdPose,
                                onClick = { viewModel.updateTimelineEvent(selectedEvent.copy(holdPose = !selectedEvent.holdPose)) }
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    StudioSliderRow(
                        label = "Motion Intensity",
                        value = selectedEvent.movementIntensity,
                        valueRange = 0.4f..1.6f,
                        onValueChange = { viewModel.updateTimelineEvent(selectedEvent.copy(movementIntensity = it)) },
                        valueDisplay = "${(selectedEvent.movementIntensity * 100).toInt()}%"
                    )
                }
                if (selectedEvent.trackType == TrackType.CAMERA) {
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        StudioSliderRow(
                            label = "Speed",
                            value = selectedEvent.cameraSpeed,
                            valueRange = 0.3f..2.2f,
                            onValueChange = { viewModel.updateTimelineEvent(selectedEvent.copy(cameraSpeed = it)) },
                            valueDisplay = "${"%.1f".format(selectedEvent.cameraSpeed)}x",
                            modifier = Modifier.weight(1f)
                        )
                        StudioSliderRow(
                            label = "Zoom",
                            value = selectedEvent.cameraZoom,
                            valueRange = 0.65f..1.75f,
                            onValueChange = { viewModel.updateTimelineEvent(selectedEvent.copy(cameraZoom = it)) },
                            valueDisplay = "${"%.2f".format(selectedEvent.cameraZoom)}x",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    StudioSliderRow(
                        label = "Rotation Offset",
                        value = selectedEvent.cameraRotationDeg,
                        valueRange = -180f..180f,
                        onValueChange = { viewModel.updateTimelineEvent(selectedEvent.copy(cameraRotationDeg = it)) },
                        valueDisplay = "${selectedEvent.cameraRotationDeg.toInt()}°"
                    )
                }
                if (selectedEvent.trackType == TrackType.SUBTITLE) {
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = selectedEvent.subtitleText ?: "",
                        onValueChange = { txt ->
                            viewModel.updateTimelineEvent(selectedEvent.copy(subtitleText = txt, label = txt))
                        },
                        label = { Text("Subtitle Text (Hindi / English / Gujarati)") },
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
        }
    }
}
