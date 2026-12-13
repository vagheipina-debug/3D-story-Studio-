package com.example.ui.screens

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Splitscreen
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine3d.EvaluatedSceneFrame
import com.example.model.DiagnosticSeverity
import com.example.ui.components.StudioPanel
import com.example.ui.components.StudioSelectChip
import com.example.ui.components.StudioViewport3D
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.StudioAccentPrimary
import com.example.ui.theme.StudioAccentSecondary
import com.example.ui.theme.StudioAccentTertiary
import com.example.ui.theme.StudioBgPrimary
import com.example.ui.theme.StudioBgSecondary
import com.example.ui.theme.StudioBorder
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

@Composable
fun ScriptEditorScreen(
    state: StudioUiState,
    evaluatedFrame: EvaluatedSceneFrame?,
    viewModel: StudioViewModel,
    modifier: Modifier = Modifier
) {
    val project = state.activeProject ?: return
    val context = LocalContext.current
    var showSplitPreview by remember { mutableStateOf(false) }
    var showDiagnostics by remember { mutableStateOf(true) }
    var textFieldValue by remember(project.id, project.activeLanguageCode) {
        mutableStateOf(TextFieldValue(project.scriptText))
    }

    // Keep synced when language switch, Auto-Direct, or Voice Script updates scriptText
    LaunchedEffect(project.scriptText) {
        if (textFieldValue.text != project.scriptText) {
            textFieldValue = TextFieldValue(project.scriptText, selection = TextRange(project.scriptText.length))
        }
    }

    val errorCount = state.diagnostics.count { it.severity == DiagnosticSeverity.ERROR }
    val warnCount = state.diagnostics.count { it.severity == DiagnosticSeverity.WARNING }
    val firstChar = project.characters.firstOrNull()?.name ?: "HERO"

    val quickSnippets = remember(firstChar) {
        listOf(
            "SCENE" to "\n[SCENE: Town Square, Sunset]",
            "CAM" to "\n[CAM: Close-up, target=$firstChar]",
            "DIALOGUE" to "\n[$firstChar, confident | audio: sheru_01.wav]: \"Your dialogue here\"",
            "WALK" to "\n[$firstChar, walk, position=(0,0,1.5), duration=2s]",
            "SFX" to "\n[SFX: gasp.wav]",
            "WAIT" to "\n[WAIT: 1.0s]",
            "FADE" to "\n[TRANSITION: Fade, duration=0.8s]"
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(StudioBgPrimary)
            .imePadding()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Top Action & Language Version Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LazyRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(project.languageVersions, key = { it.code }) { lv ->
                    StudioSelectChip(
                        label = lv.displayName,
                        selected = lv.code == project.activeLanguageCode,
                        onClick = { viewModel.switchLanguageVersion(lv.code) }
                    )
                }
                if (project.languageVersions.none { it.code == "gu" }) {
                    item {
                        StudioSelectChip(
                            label = "+ ગુજરાતી",
                            selected = false,
                            icon = Icons.Filled.Add,
                            onClick = { viewModel.addLanguageVersion("gu", "Gujarati (ગુજરાતી)") }
                        )
                    }
                }
            }

            StudioSelectChip(
                label = "3D",
                selected = showSplitPreview,
                icon = Icons.Outlined.Splitscreen,
                accent = StudioAccentSecondary,
                onClick = { showSplitPreview = !showSplitPreview }
            )

            Button(
                onClick = {
                    viewModel.compileScriptToTimeline()
                    viewModel.navigateTo(StudioDestination.STUDIO)
                    viewModel.startPlayback()
                },
                colors = ButtonDefaults.buttonColors(containerColor = StudioAccentPrimary),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier.height(36.dp).testTag("compile_and_play_button")
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = StudioBgPrimary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Compile", color = StudioBgPrimary, style = MaterialTheme.typography.labelLarge)
            }
        }

        // Quick-Insert Stage Direction Chips
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(quickSnippets) { (label, snippet) ->
                StudioSelectChip(
                    label = "+ $label",
                    selected = false,
                    onClick = {
                        val updated = textFieldValue.text + snippet
                        textFieldValue = TextFieldValue(updated, TextRange(updated.length))
                        viewModel.updateScriptText(updated)
                    }
                )
            }
        }

        // 1-Tap Offline Automation Row: Auto-Direct (Scenes + Cameras + Poses) & Voice Script (TTS)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { viewModel.autoDirectCurrentScript() },
                enabled = !state.isGeneratingTts && textFieldValue.text.isNotBlank(),
                border = BorderStroke(1.dp, StudioAccentPrimary),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("script_auto_direct_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.AutoFixHigh,
                    contentDescription = null,
                    tint = StudioAccentPrimary,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Auto-Direct Scenes",
                    color = StudioTextPrimary,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1
                )
            }
            OutlinedButton(
                onClick = { viewModel.generateOfflineTtsVoicesForScript() },
                enabled = !state.isGeneratingTts && textFieldValue.text.isNotBlank(),
                border = BorderStroke(1.dp, StudioAccentSecondary),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("script_generate_tts_button")
            ) {
                if (state.isGeneratingTts) {
                    CircularProgressIndicator(
                        color = StudioAccentSecondary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = state.scriptTtsProgressText ?: "Voicing…",
                        color = StudioAccentSecondary,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.RecordVoiceOver,
                        contentDescription = null,
                        tint = StudioAccentSecondary,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Voice Script (TTS)",
                        color = StudioTextPrimary,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1
                    )
                }
            }
        }

        // Optional Live Split 3D Preview
        if (showSplitPreview) {
            StudioViewport3D(
                frame = evaluatedFrame,
                resolution = project.exportSettings.resolution,
                previewQuality = project.previewQuality,
                subtitleStyle = project.subtitleStyle,
                showSafeArea = false,
                isPlaying = state.isPlaying,
                onOrbitDrag = { dx, dy -> viewModel.orbitCameraBy(dx, dy) },
                onPinchZoom = { z -> viewModel.zoomCameraBy(z) },
                modifier = Modifier.fillMaxWidth().height(180.dp)
            )
        }

        // Syntax-Highlighted Screenplay Editor with 100+ Numbered Lines (Auto-Expanding Unlimited)
        Surface(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = StudioBgSecondary,
            border = BorderStroke(1.dp, StudioBorder)
        ) {
            val scrollState = rememberScrollState()
            val lines = textFieldValue.text.lines()
            val visibleLineCount = maxOf(100, lines.size)
            val errorLines = state.diagnostics.filter { it.severity == DiagnosticSeverity.ERROR }.map { it.lineNumber }.toSet()

            Column(modifier = Modifier.fillMaxSize()) {
                // Editor Mini Header: Line Count + 1-Tap Paste & Clear
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(StudioPanelBg)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${lines.size} lines · 100+ capacity",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = StudioTextSecondary
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        TextButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                val clipText = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                                if (!clipText.isNullOrBlank()) {
                                    val clean = clipText.replace("\r\n", "\n")
                                    textFieldValue = TextFieldValue(clean, TextRange(clean.length))
                                    viewModel.updateScriptText(clean)
                                    viewModel.showToast("Pasted ${clean.lines().size} script lines")
                                } else {
                                    viewModel.showToast("Clipboard is empty")
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.height(32.dp).testTag("script_paste_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ContentPaste,
                                contentDescription = "Paste script",
                                tint = StudioAccentPrimary,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Paste", color = StudioAccentPrimary, style = MaterialTheme.typography.labelMedium)
                        }
                        TextButton(
                            onClick = {
                                textFieldValue = TextFieldValue("")
                                viewModel.updateScriptText("")
                                viewModel.showToast("Cleared script editor")
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.height(32.dp).testTag("script_clear_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteSweep,
                                contentDescription = "Clear script",
                                tint = StudioTextSecondary,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Clear", color = StudioTextSecondary, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                HorizontalDivider(color = StudioBorder)

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(scrollState)
                        .padding(10.dp)
                ) {
                    // Line number gutter (always shows at least 100 numbered lines, expands automatically)
                    Column(
                        modifier = Modifier.width(44.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        for (i in 0 until visibleLineCount) {
                            val lineNo = i + 1
                            Text(
                                text = "$lineNo",
                                style = TextStyle(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 13.sp,
                                    lineHeight = 21.sp,
                                    color = when {
                                        lineNo in errorLines -> StudioError
                                        lineNo <= lines.size -> StudioTextSecondary
                                        else -> StudioTextMuted.copy(alpha = 0.45f)
                                    }
                                ),
                                modifier = Modifier.padding(end = 8.dp)
                            )
                        }
                    }

                    BasicTextField(
                        value = textFieldValue,
                        onValueChange = { next ->
                            textFieldValue = next
                            viewModel.updateScriptText(next.text)
                        },
                        minLines = visibleLineCount,
                        textStyle = TextStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 13.sp,
                            lineHeight = 21.sp,
                            color = StudioTextPrimary
                        ),
                        cursorBrush = SolidColor(StudioAccentPrimary),
                        visualTransformation = ScriptSyntaxTransformation,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("script_code_editor")
                    )
                }
            }
        }

        // Live Validation & Diagnostics Bar
        StudioPanel(
            containerColor = StudioPanelBg,
            contentPadding = PaddingValues(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showDiagnostics = !showDiagnostics },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        imageVector = when {
                            errorCount > 0 -> Icons.Outlined.ErrorOutline
                            warnCount > 0 -> Icons.Outlined.WarningAmber
                            else -> Icons.Outlined.CheckCircle
                        },
                        contentDescription = null,
                        tint = when {
                            errorCount > 0 -> StudioError
                            warnCount > 0 -> StudioWarning
                            else -> StudioSuccess
                        },
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = when {
                            errorCount == 0 && warnCount == 0 -> "Script valid · Ready to compile"
                            else -> "$errorCount error(s), $warnCount warning(s)"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = StudioTextPrimary
                    )
                }
                Text(
                    text = if (showDiagnostics) "Hide" else "Show",
                    style = MaterialTheme.typography.labelMedium,
                    color = StudioAccentPrimary
                )
            }

            if (showDiagnostics && state.diagnostics.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                LazyColumn(
                    modifier = Modifier.height(92.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(state.diagnostics) { diag ->
                        val col = if (diag.severity == DiagnosticSeverity.ERROR) StudioError else StudioWarning
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    // Jump cursor directly to the offending line
                                    val offset = computeLineStartOffset(textFieldValue.text, diag.lineNumber)
                                    textFieldValue = textFieldValue.copy(selection = TextRange(offset))
                                }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "L${diag.lineNumber}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
                                color = col
                            )
                            Text(
                                text = diag.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = StudioTextSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun computeLineStartOffset(text: String, lineNumber: Int): Int {
    if (lineNumber <= 1) return 0
    var currentLine = 1
    for (i in text.indices) {
        if (text[i] == '\n') {
            currentLine++
            if (currentLine == lineNumber) return (i + 1).coerceAtMost(text.length)
        }
    }
    return text.length
}

private object ScriptSyntaxTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val highlighted = buildAnnotatedString {
            append(raw)
            var idx = 0
            for (line in raw.lines()) {
                val start = idx
                val trimmed = line.trimStart()
                val lead = line.length - trimmed.length
                val s = start + lead
                when {
                    trimmed.startsWith("#") || trimmed.startsWith("//") -> {
                        addStyle(SpanStyle(color = StudioTextMuted), start, start + line.length)
                    }
                    trimmed.startsWith("[SCENE", ignoreCase = true) -> {
                        addStyle(SpanStyle(color = StudioAccentTertiary, fontWeight = FontWeight.SemiBold), s, start + line.length)
                    }
                    trimmed.startsWith("[CAM", ignoreCase = true) -> {
                        addStyle(SpanStyle(color = StudioAccentSecondary, fontWeight = FontWeight.SemiBold), s, start + line.length)
                    }
                    trimmed.startsWith("[SFX", ignoreCase = true) || trimmed.startsWith("[MUSIC", ignoreCase = true) -> {
                        addStyle(SpanStyle(color = StudioSuccess, fontWeight = FontWeight.SemiBold), s, start + line.length)
                    }
                    trimmed.startsWith("[WAIT", ignoreCase = true) || trimmed.startsWith("[TRANSITION", ignoreCase = true) -> {
                        addStyle(SpanStyle(color = StudioWarning), s, start + line.length)
                    }
                    trimmed.startsWith("[") -> {
                        val close = line.indexOf(']')
                        if (close > 0) {
                            addStyle(SpanStyle(color = StudioAccentPrimary, fontWeight = FontWeight.Medium), start, start + close + 1)
                            val audioIdx = line.indexOf("audio:", ignoreCase = true)
                            if (audioIdx in 1 until close) {
                                addStyle(SpanStyle(color = StudioSuccess), start + audioIdx, start + close)
                            }
                            val q1 = line.indexOf('"', close)
                            if (q1 > close) {
                                addStyle(SpanStyle(color = Color(0xFFFFE4A3), fontWeight = FontWeight.Medium), start + q1, start + line.length)
                            }
                        }
                    }
                }
                idx += line.length + 1
            }
        }
        return TransformedText(highlighted, OffsetMapping.Identity)
    }
}
