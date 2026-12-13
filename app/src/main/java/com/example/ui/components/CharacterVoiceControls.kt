package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.audio.HindiTextProcessor
import com.example.audio.OfflineTtsVoiceInfo
import com.example.model.AudioAsset
import com.example.model.AudioCategory
import com.example.model.CharacterProfile
import com.example.model.CharacterVoiceProfile
import com.example.model.CharacterVoiceSource
import com.example.model.VoiceGender
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.StudioAccentPrimary
import com.example.ui.theme.StudioAccentSecondary
import com.example.ui.theme.StudioBgPrimary
import com.example.ui.theme.StudioBgSecondary
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioElevatedPanel
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioTextMuted
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import com.example.ui.theme.StudioWarning
import com.example.viewmodel.StudioUiState
import com.example.viewmodel.StudioViewModel

/**
 * Character Voice tab content shown inside CharacterCreatorScreen.
 * Supports:
 * 1) Uploading external MP3/WAV audio and assigning existing voice clips
 * 2) Generating offline speech via Android built-in Text-to-Speech
 * 3) Previewing and adding the character's voice directly to the timeline with lip-sync
 */
@Composable
fun CharacterVoiceInspectorContent(
    char: CharacterProfile,
    state: StudioUiState,
    viewModel: StudioViewModel,
    onUploadCharacterVoice: (String) -> Unit
) {
    val project = state.activeProject ?: return
    val voiceAssets = remember(project.audioAssets) {
        project.audioAssets.filter { it.category == AudioCategory.VOICE }
    }
    val assignedAsset = remember(char.voiceProfile.voiceAssetId, project.audioAssets, char.id) {
        char.voiceProfile.voiceAssetId?.let { id -> project.audioAssets.firstOrNull { it.id == id } }
            ?: project.audioAssets.firstOrNull { it.assignedCharacterId == char.id }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshOfflineTtsVoices()
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Active Assigned Voice Status Card
        AssignedVoiceSummaryCard(
            char = char,
            assignedAsset = assignedAsset,
            onPreview = { asset -> viewModel.previewAudioAsset(asset) },
            onStopPreview = { viewModel.stopAudioPreview() },
            onAddToTimeline = { asset ->
                viewModel.addVoiceAssetToTimelineAtPlayhead(
                    asset = asset,
                    characterId = char.id,
                    subtitleText = asset.generatedDialogueText
                )
            }
        )

        // Method 1: Upload Audio File (MP3/WAV) & Quick Assign
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = StudioBgSecondary,
            border = BorderStroke(1.dp, StudioBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StudioSectionTitle(
                    title = "1. Upload Voice File",
                    subtitle = "Import MP3 or WAV and assign directly to ${char.name}"
                )
                Button(
                    onClick = { onUploadCharacterVoice(char.id) },
                    colors = ButtonDefaults.buttonColors(containerColor = StudioAccentPrimary),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("char_upload_voice_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.UploadFile,
                        contentDescription = null,
                        tint = StudioBgPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Upload Audio (MP3 / WAV)",
                        color = StudioBgPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (voiceAssets.isNotEmpty()) {
                    Text(
                        text = "Or Assign Existing Voice Clip",
                        style = MaterialTheme.typography.labelMedium,
                        color = StudioTextSecondary
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(voiceAssets, key = { it.id }) { asset ->
                            val isAssignedHere = assignedAsset?.id == asset.id
                            val tag = if (asset.isTtsGenerated) "TTS · ${asset.displayName}" else asset.displayName
                            StudioSelectChip(
                                label = tag.take(22),
                                selected = isAssignedHere,
                                accent = if (asset.isTtsGenerated) StudioAccentSecondary else StudioWarning,
                                onClick = { viewModel.assignVoiceAssetToCharacter(asset.id, char.id) }
                            )
                        }
                    }
                }
            }
        }

        // Method 2: Built-in Offline Android Text-to-Speech
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = StudioBgSecondary,
            border = BorderStroke(1.dp, StudioBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OfflineTtsGeneratorForm(
                    char = char,
                    availableVoices = state.availableTtsVoices,
                    isGenerating = state.isGeneratingTts,
                    onRefreshVoices = { viewModel.refreshOfflineTtsVoices(force = true) },
                    onUpdateProfile = { updatedProfile ->
                        viewModel.updateCharacterVoiceProfile(char.id, updatedProfile, recordUndo = false)
                    },
                    onGenerate = { dialogue, profile, autoPreview, addToTimeline ->
                        viewModel.generateCharacterTtsSpeech(
                            characterId = char.id,
                            dialogueText = dialogue,
                            voiceProfile = profile,
                            autoPreview = autoPreview,
                            addToTimeline = addToTimeline
                        )
                    }
                )
            }
        }
    }
}

/**
 * Collapsible Offline TTS panel inside AudioStudioScreen so users can also synthesize
 * character voices directly from the Audio tab.
 */
@Composable
fun AudioStudioOfflineTtsSection(
    state: StudioUiState,
    viewModel: StudioViewModel,
    onUploadForCharacter: (String) -> Unit
) {
    val project = state.activeProject ?: return
    val characters = project.characters
    if (characters.isEmpty()) return

    var selectedCharId by remember(characters, state.selectedCharacterId) {
        mutableStateOf(
            state.selectedCharacterId?.takeIf { id -> characters.any { it.id == id } }
                ?: characters.first().id
        )
    }
    val targetChar = characters.firstOrNull { it.id == selectedCharId } ?: characters.first()

    LaunchedEffect(Unit) {
        viewModel.refreshOfflineTtsVoices()
    }

    CollapsibleStudioSection(
        title = "Character Offline TTS Voice",
        subtitle = "Type dialogue → generate offline speech → assign to actor",
        badge = "Offline",
        icon = Icons.Outlined.RecordVoiceOver,
        initiallyExpanded = false
    ) {
        Text(
            text = "Target Character",
            style = MaterialTheme.typography.labelMedium,
            color = StudioTextSecondary
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(characters, key = { it.id }) { ch ->
                StudioSelectChip(
                    label = ch.name,
                    selected = ch.id == targetChar.id,
                    accent = StudioAccentPrimary,
                    onClick = { selectedCharId = ch.id }
                )
            }
        }

        OfflineTtsGeneratorForm(
            char = targetChar,
            availableVoices = state.availableTtsVoices,
            isGenerating = state.isGeneratingTts,
            onRefreshVoices = { viewModel.refreshOfflineTtsVoices(force = true) },
            onUpdateProfile = { updatedProfile ->
                viewModel.updateCharacterVoiceProfile(targetChar.id, updatedProfile, recordUndo = false)
            },
            onGenerate = { dialogue, profile, autoPreview, addToTimeline ->
                viewModel.generateCharacterTtsSpeech(
                    characterId = targetChar.id,
                    dialogueText = dialogue,
                    voiceProfile = profile,
                    autoPreview = autoPreview,
                    addToTimeline = addToTimeline
                )
            }
        )

        OutlinedButton(
            onClick = { onUploadForCharacter(targetChar.id) },
            border = BorderStroke(1.dp, StudioBorder),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("audio_upload_for_char_button")
        ) {
            Icon(
                imageVector = Icons.Outlined.UploadFile,
                contentDescription = null,
                tint = StudioAccentPrimary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Upload MP3/WAV Directly for ${targetChar.name}",
                color = StudioTextPrimary
            )
        }
    }
}

@Composable
private fun AssignedVoiceSummaryCard(
    char: CharacterProfile,
    assignedAsset: AudioAsset?,
    onPreview: (AudioAsset) -> Unit,
    onStopPreview: () -> Unit,
    onAddToTimeline: (AudioAsset) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = StudioElevatedPanel,
        border = BorderStroke(
            1.dp,
            if (assignedAsset != null) StudioAccentSecondary.copy(alpha = 0.55f) else StudioBorder
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.RecordVoiceOver,
                        contentDescription = null,
                        tint = if (assignedAsset != null) StudioAccentSecondary else StudioTextMuted,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "${char.name} Voice",
                            style = MaterialTheme.typography.titleSmall,
                            color = StudioTextPrimary
                        )
                        Text(
                            text = if (assignedAsset != null) {
                                "${assignedAsset.fileName} · ${"%.1f".format(assignedAsset.effectiveDurationSec)}s"
                            } else {
                                "No voice clip assigned yet"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (assignedAsset != null) StudioTextSecondary else StudioTextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                val sourceBadge = when {
                    assignedAsset == null -> "NONE"
                    assignedAsset.isTtsGenerated || char.voiceProfile.source == CharacterVoiceSource.TTS_OFFLINE -> "TTS"
                    else -> "AUDIO"
                }
                val badgeColor = when (sourceBadge) {
                    "TTS" -> StudioAccentSecondary
                    "AUDIO" -> StudioSuccess
                    else -> StudioTextMuted
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = badgeColor.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = sourceBadge,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = StudioTextPrimary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            if (assignedAsset != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onPreview(assignedAsset) },
                        border = BorderStroke(1.dp, StudioAccentSecondary),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("char_voice_preview_button")
                    ) {
                        Icon(
                            Icons.Filled.PlayArrow,
                            contentDescription = "Preview voice",
                            tint = StudioAccentSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Preview", color = StudioTextPrimary, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onStopPreview,
                        border = BorderStroke(1.dp, StudioBorder),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("char_voice_stop_button")
                    ) {
                        Icon(
                            Icons.Filled.Stop,
                            contentDescription = "Stop preview",
                            tint = StudioTextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Button(
                        onClick = { onAddToTimeline(assignedAsset) },
                        colors = ButtonDefaults.buttonColors(containerColor = StudioAccentPrimary),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier
                            .weight(1.25f)
                            .height(48.dp)
                            .testTag("char_voice_add_timeline_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Outlined.PlaylistAdd,
                            contentDescription = null,
                            tint = StudioBgPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Timeline", color = StudioBgPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun OfflineTtsGeneratorForm(
    char: CharacterProfile,
    availableVoices: List<OfflineTtsVoiceInfo>,
    isGenerating: Boolean,
    onRefreshVoices: () -> Unit,
    onUpdateProfile: (CharacterVoiceProfile) -> Unit,
    onGenerate: (dialogue: String, profile: CharacterVoiceProfile, autoPreview: Boolean, addToTimeline: Boolean) -> Unit
) {
    val profile = char.voiceProfile
    var dialogueInput by remember(char.id) {
        mutableStateOf(
            profile.lastDialogueText.ifBlank {
                "Hello, I am ${char.name.lowercase().replaceFirstChar { it.uppercase() }}. Let's tell a great story!"
            }
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "2. Built-in Offline TTS",
                style = MaterialTheme.typography.titleSmall,
                color = StudioTextPrimary
            )
            Text(
                text = "On-device Android speech — works offline with lip-sync",
                style = MaterialTheme.typography.bodySmall,
                color = StudioTextSecondary
            )
        }
        IconButton(
            onClick = onRefreshVoices,
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Refresh,
                contentDescription = "Refresh offline TTS voices",
                tint = StudioTextSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
    }

    // Offline Voice Selection Chips
    Text(
        text = "Offline Voice Style",
        style = MaterialTheme.typography.labelMedium,
        color = StudioTextSecondary
    )
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        item {
            StudioSelectChip(
                label = "Default (${profile.ttsLanguageTag})",
                selected = profile.ttsVoiceName == null,
                accent = StudioAccentSecondary,
                onClick = {
                    onUpdateProfile(
                        profile.copy(
                            source = CharacterVoiceSource.TTS_OFFLINE,
                            ttsVoiceName = null
                        )
                    )
                }
            )
        }
        items(availableVoices, key = { it.name }) { voice ->
            val isSelected = profile.ttsVoiceName == voice.name ||
                (profile.ttsVoiceName == null && voice.name.isEmpty() && profile.ttsLanguageTag == voice.localeTag)
            StudioSelectChip(
                label = voice.displayName,
                selected = isSelected,
                accent = StudioAccentSecondary,
                onClick = {
                    onUpdateProfile(
                        profile.copy(
                            source = CharacterVoiceSource.TTS_OFFLINE,
                            ttsVoiceName = voice.name.ifBlank { null },
                            ttsLanguageTag = voice.localeTag
                        )
                    )
                }
            )
        }
    }

    // Native Hindi Male / Female Voice Role Selector
    Text(
        text = "Voice Gender (Hindi: hi-IN Madhur / Swara)",
        style = MaterialTheme.typography.labelMedium,
        color = StudioTextSecondary
    )
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(VoiceGender.entries) { gender ->
            StudioSelectChip(
                label = gender.displayName,
                selected = profile.voiceGender == gender,
                accent = StudioAccentPrimary,
                onClick = {
                    onUpdateProfile(
                        profile.copy(
                            source = CharacterVoiceSource.TTS_OFFLINE,
                            voiceGender = gender
                        )
                    )
                },
                modifier = Modifier.testTag("voice_gender_${gender.name.lowercase()}")
            )
        }
    }

    // Pitch & Speech Rate Sliders (automatically kept inside safe ±12% pitch / ±10% rate for Hindi)
    val isHindiSelected = HindiTextProcessor.isHindiLocale(profile.ttsLanguageTag) ||
        HindiTextProcessor.containsDevanagari(dialogueInput)
    val pitchRange = if (isHindiSelected) HindiTextProcessor.HINDI_MIN_PITCH..HindiTextProcessor.HINDI_MAX_PITCH else 0.65f..1.55f
    val rateRange = if (isHindiSelected) HindiTextProcessor.HINDI_MIN_RATE..HindiTextProcessor.HINDI_MAX_RATE else 0.70f..1.45f
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        StudioSliderRow(
            label = if (isHindiSelected) "Pitch (Safe ±15Hz)" else "Voice Pitch",
            value = profile.ttsPitch.coerceIn(pitchRange.start, pitchRange.endInclusive),
            valueRange = pitchRange,
            onValueChange = { p ->
                onUpdateProfile(profile.copy(ttsPitch = p))
            },
            valueDisplay = "${"%.2f".format(profile.ttsPitch.coerceIn(pitchRange.start, pitchRange.endInclusive))}x",
            modifier = Modifier.weight(1f)
        )
        StudioSliderRow(
            label = if (isHindiSelected) "Rate (Safe ±10%)" else "Speed",
            value = profile.ttsSpeechRate.coerceIn(rateRange.start, rateRange.endInclusive),
            valueRange = rateRange,
            onValueChange = { r ->
                onUpdateProfile(profile.copy(ttsSpeechRate = r))
            },
            valueDisplay = "${"%.2f".format(profile.ttsSpeechRate.coerceIn(rateRange.start, rateRange.endInclusive))}x",
            modifier = Modifier.weight(1f)
        )
    }

    // Dialogue Text Field
    OutlinedTextField(
        value = dialogueInput,
        onValueChange = { dialogueInput = it },
        label = { Text("Dialogue for ${char.name}") },
        placeholder = { Text("Type dialogue line to speak…") },
        minLines = 2,
        maxLines = 4,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = StudioElevatedPanel,
            unfocusedContainerColor = StudioElevatedPanel,
            focusedBorderColor = StudioAccentSecondary,
            unfocusedBorderColor = StudioBorder,
            focusedTextColor = StudioTextPrimary,
            unfocusedTextColor = StudioTextPrimary
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("char_tts_dialogue_input")
    )

    // Action Buttons: Generate & Preview / Generate & Add to Timeline
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Button(
            onClick = {
                onGenerate(dialogueInput, profile, true, false)
            },
            enabled = !isGenerating && dialogueInput.isNotBlank(),
            colors = ButtonDefaults.buttonColors(containerColor = StudioAccentSecondary),
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 10.dp),
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("char_tts_generate_preview")
        ) {
            if (isGenerating) {
                CircularProgressIndicator(
                    color = StudioBgPrimary,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("Generating…", color = StudioBgPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1)
            } else {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = StudioBgPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text("Generate & Preview", color = StudioBgPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }

        OutlinedButton(
            onClick = {
                onGenerate(dialogueInput, profile, false, true)
            },
            enabled = !isGenerating && dialogueInput.isNotBlank(),
            border = BorderStroke(1.dp, StudioAccentPrimary),
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 10.dp),
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("char_tts_generate_timeline")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.PlaylistAdd,
                contentDescription = null,
                tint = StudioAccentPrimary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text("Add to Timeline", color = StudioTextPrimary, fontWeight = FontWeight.Medium, maxLines = 1)
        }
    }
}
