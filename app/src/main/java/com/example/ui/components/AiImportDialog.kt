package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Landscape
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.AiImportFocus
import com.example.model.AiImportPreview
import com.example.model.CharacterMatchResult
import com.example.model.CharacterProfile
import com.example.model.ParsedDialogueLine
import com.example.model.ParsedSceneBeat
import com.example.script.ExternalAiImportParser
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.StudioAccentPrimary
import com.example.ui.theme.StudioAccentSecondary
import com.example.ui.theme.StudioAccentTertiary
import com.example.ui.theme.StudioBgPrimary
import com.example.ui.theme.StudioBgSecondary
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioElevatedPanel
import com.example.ui.theme.StudioPanelBg
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioTextMuted
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import com.example.ui.theme.StudioWarning

private enum class ImportPreviewTab(val label: String) {
    OVERVIEW("Summary"),
    CHARACTERS("Characters"),
    SCENES("Scenes"),
    DIALOGUE("Dialogue")
}

@Composable
fun AiImportDialog(
    existingCharacters: List<CharacterProfile>,
    initialFocus: AiImportFocus = AiImportFocus.FULL_SCRIPT,
    onDismiss: () -> Unit,
    onNotify: (String) -> Unit,
    onConfirmImport: (preview: AiImportPreview, replaceExisting: Boolean, createNewIds: Set<String>) -> Unit
) {
    val context = LocalContext.current
    var rawText by remember { mutableStateOf("") }
    var focus by remember(initialFocus) { mutableStateOf(initialFocus) }
    var activeTab by remember(initialFocus) {
        mutableStateOf(
            when (initialFocus) {
                AiImportFocus.CHARACTER_ONLY -> ImportPreviewTab.CHARACTERS
                AiImportFocus.DIALOGUE_ONLY -> ImportPreviewTab.DIALOGUE
                AiImportFocus.SCENE_ONLY -> ImportPreviewTab.SCENES
                AiImportFocus.FULL_SCRIPT -> ImportPreviewTab.OVERVIEW
            }
        )
    }
    var replaceExisting by remember { mutableStateOf(false) }
    var forceCreateNewIds by remember { mutableStateOf(setOf<String>()) }

    val preview = remember(rawText, existingCharacters, focus) {
        ExternalAiImportParser.parse(rawText, existingCharacters, focus)
    }

    val title = when (focus) {
        AiImportFocus.CHARACTER_ONLY -> "Import Character from AI Text"
        AiImportFocus.DIALOGUE_ONLY -> "Import Dialogue & Voice Script"
        AiImportFocus.SCENE_ONLY -> "Import Scene & Actions"
        AiImportFocus.FULL_SCRIPT -> "Paste from AI"
    }

    val subtitle = when (focus) {
        AiImportFocus.CHARACTER_ONLY -> "Paste name, visual style, personality, voice style & keywords"
        AiImportFocus.DIALOGUE_ONLY -> "Paste timed or plain lines — auto-assigns characters & subtitles"
        AiImportFocus.SCENE_ONLY -> "Paste scene breakdown, camera moves & character actions"
        AiImportFocus.FULL_SCRIPT -> "Offline parser for Gemini / Claude / ChatGPT story outputs"
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .widthIn(max = 680.dp)
                .fillMaxHeight(0.90f),
            shape = RoundedCornerShape(16.dp),
            color = StudioPanelBg,
            border = BorderStroke(1.dp, StudioBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = StudioAccentPrimary.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, StudioAccentPrimary.copy(alpha = 0.45f))
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AutoAwesome,
                                contentDescription = null,
                                tint = StudioAccentPrimary,
                                modifier = Modifier.padding(8.dp).size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium,
                                color = StudioTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp).testTag("close_ai_import_dialog")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Close import dialog", tint = StudioTextSecondary)
                    }
                }

                // Focus chips (Full / Character / Scene / Dialogue)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        StudioSelectChip(
                            label = "Full Script",
                            selected = focus == AiImportFocus.FULL_SCRIPT,
                            onClick = { focus = AiImportFocus.FULL_SCRIPT }
                        )
                    }
                    item {
                        StudioSelectChip(
                            label = "Character",
                            selected = focus == AiImportFocus.CHARACTER_ONLY,
                            onClick = {
                                focus = AiImportFocus.CHARACTER_ONLY
                                activeTab = ImportPreviewTab.CHARACTERS
                            }
                        )
                    }
                    item {
                        StudioSelectChip(
                            label = "Scenes & Actions",
                            selected = focus == AiImportFocus.SCENE_ONLY,
                            onClick = {
                                focus = AiImportFocus.SCENE_ONLY
                                activeTab = ImportPreviewTab.SCENES
                            }
                        )
                    }
                    item {
                        StudioSelectChip(
                            label = "Dialogue",
                            selected = focus == AiImportFocus.DIALOGUE_ONLY,
                            onClick = {
                                focus = AiImportFocus.DIALOGUE_ONLY
                                activeTab = ImportPreviewTab.DIALOGUE
                            }
                        )
                    }
                }

                // Action Row: Paste Clipboard / Copy AI Prompt / Clear
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            val clipText = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                            if (!clipText.isNullOrBlank()) {
                                rawText = clipText.replace("\r\n", "\n")
                                onNotify("Pasted ${rawText.lines().size} lines from clipboard")
                            } else {
                                onNotify("Clipboard is empty")
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = StudioAccentPrimary),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier.height(44.dp).testTag("ai_import_paste_clipboard_button")
                    ) {
                        Icon(Icons.Outlined.ContentPaste, contentDescription = null, tint = StudioBgPrimary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Paste Clipboard", color = StudioBgPrimary, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge)
                    }

                    OutlinedButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("3D Story Studio AI Prompt", ExternalAiImportParser.AI_PROMPT_TEMPLATE))
                            onNotify("Copied prompt template — paste into Gemini/Claude/ChatGPT!")
                        },
                        border = BorderStroke(1.dp, StudioAccentSecondary),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier.height(44.dp).testTag("ai_import_copy_prompt_button")
                    ) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = null, tint = StudioAccentSecondary, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copy Prompt", color = StudioAccentSecondary, style = MaterialTheme.typography.labelLarge)
                    }

                    if (rawText.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                rawText = ""
                                forceCreateNewIds = emptySet()
                            },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(Icons.Outlined.DeleteSweep, contentDescription = "Clear pasted text", tint = StudioTextSecondary)
                        }
                    }
                }

                // Multi-line Paste Input Box
                OutlinedTextField(
                    value = rawText,
                    onValueChange = { rawText = it },
                    placeholder = {
                        Text(
                            text = when (focus) {
                                AiImportFocus.CHARACTER_ONLY -> "Name: Maya\nVisual style: Green jacket, glasses, bob hair\nPersonality: Clever, cheerful\nVoice style: Warm female voice\nKeywords: explorer, friend"
                                AiImportFocus.DIALOGUE_ONLY -> "[00:00 - 00:03] RAJU (excited): \"Let's go!\"\n[00:03 - 00:06] MAYA (calm): \"Wait for me.\""
                                AiImportFocus.SCENE_ONLY -> "Scene 1: Town Square, Sunset\nCamera: Wide Establishing, Slow Push-In\nAction: Raju runs right holding a map"
                                AiImportFocus.FULL_SCRIPT -> "Paste output from Gemini, Claude, or ChatGPT here…\n(Or tap 'Copy Prompt' above for a ready-made format)"
                            },
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = StudioTextMuted
                        )
                    },
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        color = StudioTextPrimary
                    ),
                    maxLines = 6,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = StudioBgSecondary,
                        unfocusedContainerColor = StudioBgSecondary,
                        focusedBorderColor = StudioAccentPrimary,
                        unfocusedBorderColor = StudioBorder,
                        focusedTextColor = StudioTextPrimary,
                        unfocusedTextColor = StudioTextPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(128.dp)
                        .testTag("ai_import_text_input")
                )

                // Preview Tabs with Live Counts
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        StudioSelectChip(
                            label = "Summary",
                            selected = activeTab == ImportPreviewTab.OVERVIEW,
                            onClick = { activeTab = ImportPreviewTab.OVERVIEW }
                        )
                    }
                    item {
                        StudioSelectChip(
                            label = "Characters (${preview.characterMatches.size})",
                            selected = activeTab == ImportPreviewTab.CHARACTERS,
                            accent = StudioSuccess,
                            onClick = { activeTab = ImportPreviewTab.CHARACTERS }
                        )
                    }
                    item {
                        StudioSelectChip(
                            label = "Scenes (${preview.sceneBeats.size})",
                            selected = activeTab == ImportPreviewTab.SCENES,
                            accent = StudioAccentTertiary,
                            onClick = { activeTab = ImportPreviewTab.SCENES }
                        )
                    }
                    item {
                        StudioSelectChip(
                            label = "Dialogue (${preview.dialogueLines.size})",
                            selected = activeTab == ImportPreviewTab.DIALOGUE,
                            accent = StudioAccentSecondary,
                            onClick = { activeTab = ImportPreviewTab.DIALOGUE }
                        )
                    }
                }

                HorizontalDivider(color = StudioBorder)

                // Live Preview Body
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    if (rawText.isBlank()) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(16.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AutoAwesome,
                                contentDescription = null,
                                tint = StudioAccentPrimary.copy(alpha = 0.65f),
                                modifier = Modifier.size(34.dp)
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Hybrid Offline Workflow",
                                style = MaterialTheme.typography.titleSmall,
                                color = StudioTextPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "1. Copy the prompt template & paste into Gemini/Claude/ChatGPT.\n2. Copy the AI output back here.\n3. Preview matched actors, scenes & dialogue, then confirm.",
                                style = MaterialTheme.typography.bodySmall,
                                color = StudioTextSecondary
                            )
                            Spacer(Modifier.height(10.dp))
                            TextButton(
                                onClick = { rawText = ExternalAiImportParser.AI_PROMPT_TEMPLATE.substringAfter("structure:\n\n") },
                                modifier = Modifier.testTag("ai_import_load_example_button")
                            ) {
                                Text("Try Sample AI Output", color = StudioAccentSecondary)
                            }
                        }
                    } else if (preview.isEmpty) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(16.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Could not detect structured items yet",
                                style = MaterialTheme.typography.titleSmall,
                                color = StudioWarning
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = preview.warnings.firstOrNull()
                                    ?: "Try adding labels like 'Name:', 'Scene 1:', 'Camera:', 'Action:', or 'RAJU: Hello!'.",
                                style = MaterialTheme.typography.bodySmall,
                                color = StudioTextSecondary
                            )
                        }
                    } else {
                        when (activeTab) {
                            ImportPreviewTab.OVERVIEW -> PreviewOverviewList(
                                preview = preview,
                                onJumpToTab = { activeTab = it }
                            )
                            ImportPreviewTab.CHARACTERS -> PreviewCharactersList(
                                matches = preview.characterMatches,
                                forceCreateNewIds = forceCreateNewIds,
                                onToggleCreateNew = { candId ->
                                    forceCreateNewIds = if (candId in forceCreateNewIds) {
                                        forceCreateNewIds - candId
                                    } else {
                                        forceCreateNewIds + candId
                                    }
                                }
                            )
                            ImportPreviewTab.SCENES -> PreviewScenesList(preview.sceneBeats)
                            ImportPreviewTab.DIALOGUE -> PreviewDialogueList(preview.dialogueLines)
                        }
                    }
                }

                HorizontalDivider(color = StudioBorder)

                // Footer: Merge vs Replace + Confirm Import
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (focus != AiImportFocus.CHARACTER_ONLY) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            StudioSelectChip(
                                label = "Append",
                                selected = !replaceExisting,
                                onClick = { replaceExisting = false }
                            )
                            StudioSelectChip(
                                label = "Replace",
                                selected = replaceExisting,
                                accent = StudioWarning,
                                onClick = { replaceExisting = true }
                            )
                        }
                    } else {
                        Text(
                            text = "${preview.characterMatches.size} actor(s) ready",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioTextSecondary
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onDismiss) {
                            Text("Cancel", color = StudioTextSecondary)
                        }
                        Button(
                            onClick = {
                                onConfirmImport(preview, replaceExisting, forceCreateNewIds)
                            },
                            enabled = !preview.isEmpty,
                            colors = ButtonDefaults.buttonColors(containerColor = StudioAccentPrimary),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.height(44.dp).testTag("ai_import_confirm_button")
                        ) {
                            Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = StudioBgPrimary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Confirm & Apply",
                                color = StudioBgPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewOverviewList(
    preview: AiImportPreview,
    onJumpToTab: (ImportPreviewTab) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(vertical = 4.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SummaryMetricCard(
                    label = "Actors",
                    value = preview.characterMatches.size.toString(),
                    icon = Icons.Outlined.PersonAdd,
                    accent = StudioSuccess,
                    onClick = { onJumpToTab(ImportPreviewTab.CHARACTERS) },
                    modifier = Modifier.weight(1f)
                )
                SummaryMetricCard(
                    label = "Scenes",
                    value = preview.sceneCount.toString(),
                    icon = Icons.Outlined.Landscape,
                    accent = StudioAccentTertiary,
                    onClick = { onJumpToTab(ImportPreviewTab.SCENES) },
                    modifier = Modifier.weight(1f)
                )
                SummaryMetricCard(
                    label = "Cam/Act",
                    value = (preview.cameraCount + preview.actionCount).toString(),
                    icon = Icons.Outlined.Videocam,
                    accent = StudioWarning,
                    onClick = { onJumpToTab(ImportPreviewTab.SCENES) },
                    modifier = Modifier.weight(1f)
                )
                SummaryMetricCard(
                    label = "Lines",
                    value = preview.dialogueLines.size.toString(),
                    icon = Icons.Outlined.RecordVoiceOver,
                    accent = StudioAccentSecondary,
                    onClick = { onJumpToTab(ImportPreviewTab.DIALOGUE) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (preview.generatedScriptText.isNotBlank()) {
            item {
                Text(
                    text = "Generated Editable Script Preview",
                    style = MaterialTheme.typography.labelMedium,
                    color = StudioTextSecondary,
                    modifier = Modifier.padding(top = 4.dp)
                )
                Spacer(Modifier.height(4.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = StudioBgSecondary,
                    border = BorderStroke(1.dp, StudioBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = preview.generatedScriptText,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            color = StudioTextPrimary
                        ),
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryMetricCard(
    label: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = StudioElevatedPanel,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
            Text(value, style = MaterialTheme.typography.titleMedium, color = StudioTextPrimary, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = StudioTextSecondary, maxLines = 1)
        }
    }
}

@Composable
private fun PreviewCharactersList(
    matches: List<CharacterMatchResult>,
    forceCreateNewIds: Set<String>,
    onToggleCreateNew: (String) -> Unit
) {
    if (matches.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No character descriptions detected.", style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(vertical = 4.dp)
    ) {
        items(matches, key = { it.candidate.id }) { m ->
            val useCreateNew = m.candidate.id in forceCreateNewIds || !m.hasStrongMatch
            val accentCol = if (useCreateNew) StudioWarning else StudioSuccess
            val previewProfile = if (useCreateNew) {
                m.suggestedCustomProfile
            } else {
                m.existingMatch ?: m.catalogMatch?.toCharacterProfile(m.candidate.canonicalScriptName, 0f) ?: m.suggestedCustomProfile
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = StudioElevatedPanel,
                border = BorderStroke(1.dp, accentCol.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(parseHexColor(previewProfile.shirtColorHex))
                            )
                            Column {
                                Text(
                                    text = m.candidate.rawName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = StudioTextPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (useCreateNew) "Create New Custom (${previewProfile.species.displayName})" else "${m.matchLabel} · ${m.confidenceScore}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accentCol
                                )
                            }
                        }

                        if (m.hasStrongMatch) {
                            StudioSelectChip(
                                label = if (useCreateNew) "Use Match" else "Create New",
                                selected = useCreateNew,
                                accent = StudioWarning,
                                onClick = { onToggleCreateNew(m.candidate.id) }
                            )
                        }
                    }

                    val details = buildList {
                        if (m.candidate.visualStyle.isNotBlank()) add("Look: ${m.candidate.visualStyle}")
                        if (m.candidate.personality.isNotBlank()) add("Vibe: ${m.candidate.personality}")
                        if (m.candidate.voiceStyle.isNotBlank()) add("Voice: ${m.candidate.voiceStyle}")
                        if (m.matchReasons.isNotEmpty() && !useCreateNew) add(m.matchReasons.joinToString(" · "))
                    }.joinToString("  |  ")

                    if (details.isNotBlank()) {
                        Text(
                            text = details,
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioTextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewScenesList(beats: List<ParsedSceneBeat>) {
    if (beats.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No scenes, actions, or camera cues detected.", style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(vertical = 4.dp)
    ) {
        items(beats, key = { it.id }) { beat ->
            val badgeText = when {
                beat.environment != null -> "SCENE"
                beat.cameraPreset != null -> "CAMERA"
                beat.sfxHint != null -> "SFX"
                beat.vfxType != null || beat.reactionBubble != null -> "VFX"
                beat.transitionType != null -> "TRANSITION"
                else -> "ACTION"
            }
            val badgeColor = when (badgeText) {
                "SCENE" -> StudioAccentTertiary
                "CAMERA" -> StudioAccentSecondary
                "SFX", "VFX" -> StudioSuccess
                else -> StudioWarning
            }
            val description = buildList {
                beat.environment?.let { add("${it.displayName} (${(beat.lighting ?: it.defaultLighting).displayName})") }
                beat.cameraPreset?.let { add(it.displayName) }
                beat.cameraMovement?.let { add(it.displayName) }
                beat.cameraTarget?.let { add("target=$it") }
                beat.characterName?.let { ch ->
                    val animName = beat.animation?.displayName ?: "Act"
                    val dir = beat.direction?.let { " → $it" } ?: ""
                    add("$ch: $animName$dir")
                }
                if (beat.actionText.isNotBlank() && beat.characterName == null) add(beat.actionText)
                beat.sfxHint?.let { add(it) }
                beat.vfxType?.let { add(it.displayName) }
                beat.reactionBubble?.let { add(it.displayName) }
                beat.transitionType?.let { add(it.displayName) }
            }.joinToString(" · ")

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = StudioElevatedPanel,
                border = BorderStroke(1.dp, StudioBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = badgeColor.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
                            color = badgeColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = description.ifBlank { "Parsed beat" },
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioTextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewDialogueList(lines: List<ParsedDialogueLine>) {
    if (lines.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No dialogue lines detected.", style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(vertical = 4.dp)
    ) {
        items(lines, key = { it.id }) { line ->
            val timeTag = when {
                line.startTimeSec != null && line.endTimeSec != null ->
                    "${"%.1f".format(line.startTimeSec)}s–${"%.1f".format(line.endTimeSec)}s"
                line.startTimeSec != null -> "${"%.1f".format(line.startTimeSec)}s"
                else -> "Auto"
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = StudioElevatedPanel,
                border = BorderStroke(1.dp, StudioBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = line.speakerName,
                                style = MaterialTheme.typography.labelLarge,
                                color = StudioAccentPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            line.voiceNote?.let { note ->
                                Text(
                                    text = "($note)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StudioAccentSecondary
                                )
                            }
                        }
                        Text(
                            text = timeTag,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = StudioTextMuted
                        )
                    }
                    Text(
                        text = "\"${line.text}\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioTextPrimary
                    )
                    line.audioFileHint?.let { hint ->
                        Text(
                            text = "Audio hint: $hint",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioSuccess
                        )
                    }
                }
            }
        }
    }
}
