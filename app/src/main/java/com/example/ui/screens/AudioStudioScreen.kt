package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import java.io.File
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
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.model.AiImportFocus
import com.example.model.AudioAsset
import com.example.model.AudioCategory
import com.example.model.TrackType
import com.example.ui.components.AiImportDialog
import com.example.ui.components.AudioStudioOfflineTtsSection
import com.example.ui.components.StorytellingAudioMixerPanel
import com.example.ui.components.StudioPanel
import com.example.ui.components.StudioSectionTitle
import com.example.ui.components.StudioSelectChip
import com.example.ui.components.StudioSliderRow
import com.example.ui.components.WaveformBars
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
import com.example.viewmodel.StudioUiState
import com.example.viewmodel.StudioViewModel

@Composable
fun AudioStudioScreen(
    state: StudioUiState,
    viewModel: StudioViewModel,
    onUploadAudio: (AudioCategory) -> Unit,
    onUploadCharacterVoice: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val project = state.activeProject ?: return
    val context = LocalContext.current
    var filterCategory by remember { mutableStateOf<AudioCategory?>(null) }
    var renameAsset by remember { mutableStateOf<AudioAsset?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var showMicRationaleDialog by remember { mutableStateOf(false) }
    var micPermissionDenied by remember { mutableStateOf(false) }
    var showAiDialogueDialog by remember { mutableStateOf(false) }
    var linkTargetEventId by remember { mutableStateOf<String?>(null) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            micPermissionDenied = false
            viewModel.toggleVoiceRecording()
        } else {
            micPermissionDenied = true
            showMicRationaleDialog = true
        }
    }

    val filteredAssets = remember(project.audioAssets, filterCategory) {
        if (filterCategory == null) project.audioAssets else project.audioAssets.filter { it.category == filterCategory }
    }
    val selectedAsset = project.audioAssets.firstOrNull { it.id == state.selectedAudioId } ?: filteredAssets.firstOrNull()

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(StudioBgPrimary),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Upload & Record Actions
        item {
            StudioPanel {
                StudioSectionTitle(
                    title = "Audio & Lip-Sync Studio",
                    subtitle = "Upload your MP3/WAV recordings or record voice dialogue directly"
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { onUploadAudio(filterCategory ?: AudioCategory.VOICE) },
                        colors = ButtonDefaults.buttonColors(containerColor = StudioAccentPrimary),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("upload_audio_button")
                    ) {
                        Icon(Icons.Outlined.UploadFile, contentDescription = null, tint = StudioBgPrimary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Upload MP3/WAV", color = StudioBgPrimary, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = {
                            if (state.isRecordingAudio) {
                                viewModel.toggleVoiceRecording()
                            } else {
                                val granted = ContextCompat.checkSelfPermission(
                                    context, Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    viewModel.toggleVoiceRecording()
                                } else {
                                    micPermissionDenied = false
                                    showMicRationaleDialog = true
                                }
                            }
                        },
                        border = BorderStroke(1.dp, if (state.isRecordingAudio) StudioError else StudioBorder),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("record_voice_button")
                    ) {
                        Icon(
                            imageVector = if (state.isRecordingAudio) Icons.Filled.Stop else Icons.Filled.Mic,
                            contentDescription = null,
                            tint = if (state.isRecordingAudio) StudioError else StudioTextPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (state.isRecordingAudio) "Stop Recording" else "Record Voice",
                            color = if (state.isRecordingAudio) StudioError else StudioTextPrimary
                        )
                    }
                }
                if (state.isRecordingAudio) {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("REC", style = MaterialTheme.typography.labelSmall, color = StudioError, fontWeight = FontWeight.Bold)
                        LinearProgressIndicator(
                            progress = { state.recordingMicLevel.coerceIn(0.05f, 1f) },
                            color = StudioError,
                            trackColor = StudioElevatedPanel,
                            modifier = Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp))
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { showAiDialogueDialog = true },
                    border = BorderStroke(1.dp, StudioAccentSecondary),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("audio_import_ai_dialogue_button")
                ) {
                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = StudioAccentSecondary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Paste from AI · Import Dialogue Script", color = StudioAccentSecondary, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Offline Android Text-to-Speech Character Voice Generator
        item {
            AudioStudioOfflineTtsSection(
                state = state,
                viewModel = viewModel,
                onUploadForCharacter = onUploadCharacterVoice
            )
        }

        // Storytelling Audio Mixer (BGM, Auto-Ducking, Ambience, Limiter, Spot SFX)
        item {
            StorytellingAudioMixerPanel(
                settings = project.audioMixSettings,
                onUpdate = { viewModel.updateAudioMixSettings(it) },
                onAddSpotSfx = { viewModel.addSpotSfxEvent(it) }
            )
        }

        // Imported / Script Dialogue Lines with 1-tap Link Audio or TTS
        val subtitleEvents = project.timelineEvents.filter { it.trackType == TrackType.SUBTITLE && !it.subtitleText.isNullOrBlank() }
        if (subtitleEvents.isNotEmpty()) {
            item {
                StudioPanel {
                    StudioSectionTitle(
                        title = "Timeline Dialogue Lines (${subtitleEvents.size})",
                        subtitle = "Link an audio file or generate offline TTS for any line"
                    )
                    Spacer(Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        subtitleEvents.take(8).forEach { sub ->
                            val linkedAudio = project.timelineEvents.firstOrNull { dlg ->
                                dlg.trackType == TrackType.DIALOGUE &&
                                    kotlin.math.abs(dlg.startTimeSec - sub.startTimeSec) < 0.25f &&
                                    dlg.characterName == sub.characterName &&
                                    !dlg.audioFileName.isNullOrBlank()
                            }?.audioFileName
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = StudioBgSecondary,
                                border = BorderStroke(1.dp, StudioBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = sub.characterName ?: "ACTOR",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = StudioAccentPrimary,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${"%.1f".format(sub.startTimeSec)}s – ${"%.1f".format(sub.endTimeSec)}s",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                            color = StudioTextMuted
                                        )
                                    }
                                    Text(
                                        text = sub.subtitleText.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = StudioTextPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = linkedAudio?.let { "Linked: $it" } ?: "No audio linked",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (linkedAudio != null) StudioSuccess else StudioWarning,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(
                                            onClick = { viewModel.generateTtsForTimelineLine(sub.id) },
                                            enabled = !state.isGeneratingTts,
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                            modifier = Modifier.height(34.dp)
                                        ) {
                                            Icon(Icons.Outlined.RecordVoiceOver, contentDescription = null, tint = StudioAccentSecondary, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("TTS", color = StudioAccentSecondary, style = MaterialTheme.typography.labelSmall)
                                        }
                                        TextButton(
                                            onClick = { linkTargetEventId = sub.id },
                                            enabled = project.audioAssets.isNotEmpty(),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                            modifier = Modifier.height(34.dp)
                                        ) {
                                            Icon(Icons.Outlined.Link, contentDescription = null, tint = StudioAccentPrimary, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Link", color = StudioAccentPrimary, style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Category Filter Row
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    StudioSelectChip(
                        label = "All (${project.audioAssets.size})",
                        selected = filterCategory == null,
                        onClick = { filterCategory = null }
                    )
                }
                items(AudioCategory.entries) { cat ->
                    val count = project.audioAssets.count { it.category == cat }
                    StudioSelectChip(
                        label = "${cat.displayName} ($count)",
                        selected = filterCategory == cat,
                        onClick = { filterCategory = cat }
                    )
                }
            }
        }

        // Audio Library List
        items(filteredAssets, key = { it.id }) { asset ->
            val isSelected = selectedAsset?.id == asset.id
            val catColor = when (asset.category) {
                AudioCategory.VOICE -> StudioWarning
                AudioCategory.SFX -> StudioError
                AudioCategory.MUSIC -> StudioSuccess
            }
            val assignedChar = project.characters.firstOrNull { it.id == asset.assignedCharacterId }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { viewModel.selectAudio(asset.id) },
                shape = RoundedCornerShape(12.dp),
                color = if (isSelected) StudioElevatedPanel else StudioPanelBg,
                border = BorderStroke(1.dp, if (isSelected) StudioAccentPrimary else StudioBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = { viewModel.previewAudioAsset(asset) },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = "Preview audio", tint = catColor)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            val fileMissing = !File(asset.localFilePath).exists()
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = asset.fileName,
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = if (fileMissing) StudioError else StudioTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (asset.isTtsGenerated) {
                                    Surface(
                                        shape = RoundedCornerShape(4.dp),
                                        color = StudioAccentSecondary.copy(alpha = 0.2f),
                                        border = BorderStroke(1.dp, StudioAccentSecondary.copy(alpha = 0.5f))
                                    ) {
                                        Text(
                                            text = "TTS",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                            color = StudioAccentSecondary,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = if (fileMissing) {
                                    "Missing file on disk — re-upload or delete"
                                } else {
                                    "${asset.category.displayName} · ${"%.2f".format(asset.effectiveDurationSec)}s" +
                                        (assignedChar?.let { " · Assigned: ${it.name}" } ?: "")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (fileMissing) StudioError else StudioTextSecondary
                            )
                        }
                        StudioSelectChip(
                            label = "M",
                            selected = asset.muted,
                            accent = StudioError,
                            onClick = { viewModel.updateAudioAsset(asset.copy(muted = !asset.muted)) }
                        )
                        StudioSelectChip(
                            label = "S",
                            selected = asset.solo,
                            accent = StudioWarning,
                            onClick = { viewModel.updateAudioAsset(asset.copy(solo = !asset.solo)) }
                        )
                        IconButton(
                            onClick = {
                                renameAsset = asset
                                renameInput = asset.fileName
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Outlined.DriveFileRenameOutline, contentDescription = "Rename audio", tint = StudioTextSecondary, modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = { viewModel.deleteAudioAsset(asset.id) },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Outlined.Delete, contentDescription = "Delete audio", tint = StudioError, modifier = Modifier.size(18.dp))
                        }
                    }

                    WaveformBars(
                        peaks = asset.waveformPeaks.ifEmpty { List(40) { 0.3f } },
                        color = if (asset.muted) StudioTextMuted else catColor,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(StudioBgSecondary)
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }
            }
        }

        // Selected Audio Mixer Properties
        if (selectedAsset != null) {
            item {
                StudioPanel(containerColor = StudioElevatedPanel) {
                    StudioSectionTitle(
                        title = "Clip Mixing · ${selectedAsset.fileName}",
                        trailing = {
                            TextButton(onClick = { viewModel.stopAudioPreview() }) {
                                Text("Stop Audio", color = StudioAccentPrimary)
                            }
                        }
                    )
                    Spacer(Modifier.height(6.dp))
                    Text("Assign to Character", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
                    Spacer(Modifier.height(4.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            StudioSelectChip(
                                label = "None",
                                selected = selectedAsset.assignedCharacterId == null,
                                onClick = { viewModel.assignVoiceAssetToCharacter(selectedAsset.id, null) }
                            )
                        }
                        items(project.characters) { ch ->
                            StudioSelectChip(
                                label = ch.name,
                                selected = selectedAsset.assignedCharacterId == ch.id,
                                onClick = { viewModel.assignVoiceAssetToCharacter(selectedAsset.id, ch.id) }
                            )
                        }
                    }
                    if (selectedAsset.category == AudioCategory.VOICE) {
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = {
                                viewModel.addVoiceAssetToTimelineAtPlayhead(
                                    asset = selectedAsset,
                                    characterId = selectedAsset.assignedCharacterId,
                                    subtitleText = selectedAsset.generatedDialogueText
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = StudioAccentPrimary),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("audio_add_voice_timeline_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.PlaylistAdd,
                                contentDescription = null,
                                tint = StudioBgPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Add Voice Clip to Timeline at Playhead",
                                color = StudioBgPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    StudioSliderRow(
                        label = "Volume",
                        value = selectedAsset.volume,
                        valueRange = 0f..1.5f,
                        onValueChange = { viewModel.updateAudioAsset(selectedAsset.copy(volume = it)) },
                        valueDisplay = "${(selectedAsset.volume * 100).toInt()}%"
                    )
                    StudioSliderRow(
                        label = "Playback Speed",
                        value = selectedAsset.playbackSpeed,
                        valueRange = 0.5f..1.8f,
                        onValueChange = { viewModel.updateAudioAsset(selectedAsset.copy(playbackSpeed = it)) },
                        valueDisplay = "${"%.2f".format(selectedAsset.playbackSpeed)}x"
                    )
                    StudioSliderRow(
                        label = "Trim Start",
                        value = selectedAsset.trimStartSec,
                        valueRange = 0f..(selectedAsset.durationSec - 0.2f).coerceAtLeast(0.1f),
                        onValueChange = { viewModel.updateAudioAsset(selectedAsset.copy(trimStartSec = it)) },
                        valueDisplay = "${"%.2f".format(selectedAsset.trimStartSec)}s"
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StudioSliderRow(
                            label = "Fade In",
                            value = selectedAsset.fadeInSec,
                            valueRange = 0f..1.5f,
                            onValueChange = { viewModel.updateAudioAsset(selectedAsset.copy(fadeInSec = it)) },
                            valueDisplay = "${"%.2f".format(selectedAsset.fadeInSec)}s",
                            modifier = Modifier.weight(1f)
                        )
                        StudioSliderRow(
                            label = "Fade Out",
                            value = selectedAsset.fadeOutSec,
                            valueRange = 0f..1.5f,
                            onValueChange = { viewModel.updateAudioAsset(selectedAsset.copy(fadeOutSec = it)) },
                            valueDisplay = "${"%.2f".format(selectedAsset.fadeOutSec)}s",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Lip-Sync Settings & Mouth Approximation Card
        item {
            val lip = project.lipSyncSettings
            val previewMouth = selectedAsset?.amplitudeEnvelope?.maxOrNull()?.let { peak ->
                if (!lip.enabled || peak < lip.silenceThreshold) 0f
                else (((peak - lip.silenceThreshold) / (1f - lip.silenceThreshold).coerceAtLeast(0.1f)) * lip.sensitivity).coerceIn(0f, 1f)
            } ?: 0f

            StudioPanel {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.GraphicEq, contentDescription = null, tint = StudioAccentSecondary)
                        Column {
                            Text("Amplitude Lip-Sync", style = MaterialTheme.typography.titleMedium, color = StudioTextPrimary)
                            Text("Drives blocky mouth opening from voice volume", style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
                        }
                    }
                    Switch(
                        checked = lip.enabled,
                        onCheckedChange = { viewModel.updateLipSyncSettings(lip.copy(enabled = it)) },
                        colors = SwitchDefaults.colors(checkedThumbColor = StudioBgPrimary, checkedTrackColor = StudioAccentPrimary)
                    )
                }
                Spacer(Modifier.height(8.dp))
                StudioSliderRow(
                    label = "Sensitivity",
                    value = lip.sensitivity,
                    valueRange = 0.5f..2.5f,
                    onValueChange = { viewModel.updateLipSyncSettings(lip.copy(sensitivity = it)) },
                    valueDisplay = "${"%.2f".format(lip.sensitivity)}x"
                )
                StudioSliderRow(
                    label = "Silence Gate Threshold",
                    value = lip.silenceThreshold,
                    valueRange = 0.01f..0.40f,
                    onValueChange = { viewModel.updateLipSyncSettings(lip.copy(silenceThreshold = it)) },
                    valueDisplay = "${(lip.silenceThreshold * 100).toInt()}%"
                )
                Spacer(Modifier.height(6.dp))
                // Peak Mouth Opening Preview Meter
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Mouth Peak", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
                    LinearProgressIndicator(
                        progress = { previewMouth },
                        color = StudioAccentSecondary,
                        trackColor = StudioElevatedPanel,
                        modifier = Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(5.dp))
                    )
                    Text("${(previewMouth * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = StudioTextPrimary)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.lipsync_disclaimer),
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioTextMuted
                )
            }
        }
    }

    // Rename Audio File Dialog
    renameAsset?.let { target ->
        AlertDialog(
            onDismissRequest = { renameAsset = null },
            containerColor = StudioElevatedPanel,
            title = { Text("Rename Audio File", color = StudioTextPrimary) },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    label = { Text("Filename (referenced in script)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val clean = renameInput.trim()
                    if (clean.isNotEmpty()) {
                        viewModel.updateAudioAsset(target.copy(fileName = clean, displayName = clean.substringBeforeLast('.')))
                    }
                    renameAsset = null
                }) { Text("Save", color = StudioAccentPrimary) }
            },
            dismissButton = {
                TextButton(onClick = { renameAsset = null }) { Text("Cancel", color = StudioTextSecondary) }
            }
        )
    }

    // Microphone Permission Explanation & Settings Fallback Dialog
    if (showMicRationaleDialog) {
        AlertDialog(
            onDismissRequest = { showMicRationaleDialog = false },
            containerColor = StudioElevatedPanel,
            title = { Text(stringResource(R.string.permission_mic_title), color = StudioTextPrimary) },
            text = {
                Text(
                    text = stringResource(
                        if (micPermissionDenied) R.string.permission_mic_denied else R.string.permission_mic_rationale
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = StudioTextSecondary
                )
            },
            confirmButton = {
                if (micPermissionDenied) {
                    TextButton(onClick = {
                        showMicRationaleDialog = false
                        val settingsIntent = Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null)
                        )
                        runCatching { context.startActivity(settingsIntent) }
                    }) {
                        Text(stringResource(R.string.action_open_settings), color = StudioAccentPrimary, fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    TextButton(onClick = {
                        showMicRationaleDialog = false
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }) {
                        Text("Allow Microphone", color = StudioAccentPrimary, fontWeight = FontWeight.SemiBold)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showMicRationaleDialog = false }) {
                    Text(stringResource(R.string.action_cancel), color = StudioTextSecondary)
                }
            }
        )
    }

    if (showAiDialogueDialog) {
        AiImportDialog(
            existingCharacters = project.characters,
            initialFocus = AiImportFocus.DIALOGUE_ONLY,
            onDismiss = { showAiDialogueDialog = false },
            onNotify = { viewModel.showToast(it) },
            onConfirmImport = { preview, replaceExisting, createNewIds ->
                viewModel.importAiBundle(preview, replaceExisting, createNewIds)
                showAiDialogueDialog = false
            }
        )
    }

    linkTargetEventId?.let { targetId ->
        val voiceAssets = project.audioAssets.filter { it.category == AudioCategory.VOICE }
            .ifEmpty { project.audioAssets }
        AlertDialog(
            onDismissRequest = { linkTargetEventId = null },
            containerColor = StudioElevatedPanel,
            title = { Text("Link Audio to Dialogue Line", color = StudioTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    voiceAssets.take(10).forEach { asset ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = StudioBgSecondary,
                            border = BorderStroke(1.dp, StudioBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    viewModel.linkAudioAssetToDialogueLine(targetId, asset)
                                    linkTargetEventId = null
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = asset.fileName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StudioTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${"%.1f".format(asset.effectiveDurationSec)}s",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = StudioAccentSecondary
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { linkTargetEventId = null }) {
                    Text("Close", color = StudioTextSecondary)
                }
            }
        )
    }
}
