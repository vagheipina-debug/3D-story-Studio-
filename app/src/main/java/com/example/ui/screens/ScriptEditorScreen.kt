package com.example.ui.screens

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.outlined.AutoAwesome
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine3d.EvaluatedSceneFrame
import com.example.model.AiImportFocus
import com.example.model.DiagnosticSeverity
import com.example.ui.components.AiImportDialog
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
import com.example.ui.theme.StudioGradientBlueStart
import com.example.ui.theme.StudioGradientIndigoEnd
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
    var showAiImportDialog by remember { mutableStateOf(false) }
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

            Box(
                modifier = Modifier
                    .height(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Brush.horizontalGradient(listOf(StudioGradientBlueStart, StudioGradientIndigoEnd)))
                    .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(10.dp))
                    .clickable {
                        viewModel.compileScriptToTimeline()
                        viewModel.navigateTo(StudioDestination.STUDIO)
                        viewModel.startPlayback()
                    }
                    .padding(horizontal = 12.dp)
                    .testTag("compile_and_play_button"),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Text(
                        text = "Compile",
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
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

        // Primary Hybrid Workflow CTA: Paste structured output from external AI (offline parser)
        Button(
            onClick = { showAiImportDialog = true },
            enabled = !state.isGeneratingTts,
            colors = ButtonDefaults.buttonColors(containerColor = StudioAccentPrimary),
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("script_paste_from_ai_button")
        ) {
            Icon(
                imageVector = Icons.Outlined.AutoAwesome,
                contentDescription = null,
                tint = StudioBgPrimary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Paste from AI (Import Script / Scenes / Actors)",
                color = StudioBgPrimary,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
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
            val splitPreviewRes = remember(state.previewAspectRatio, project.exportSettings.resolution.qualityTier) {
                com.example.model.ResolutionPreset.forAspectAndTier(
                    state.previewAspectRatio,
                    project.exportSettings.resolution.qualityTier
                )
            }
            StudioViewport3D(
                frame = evaluatedFrame,
                resolution = splitPreviewRes,
                previewQuality = project.previewQuality,
                subtitleStyle = project.subtitleStyle,
                showSafeArea = state.showSafeArea,
                isPlaying = state.isPlaying,
                onOrbitDrag = { dx, dy -> viewModel.orbitCameraBy(dx, dy) },
                onPinchZoom = { z -> viewModel.zoomCameraBy(z) },
                modifier = Modifier.fillMaxWidth().height(180.dp)
            )
        }

        // Syntax-Highlighted Screenplay Editor supporting 100 to 4000+ Numbered Lines smoothly
        Surface(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = StudioBgSecondary,
            border = BorderStroke(1.dp, StudioBorder)
        ) {
            val scrollState = rememberScrollState()
            val capacityTiers = remember { listOf(100, 250, 500, 1000, 2000, 4000) }
            var selectedLineCapacity by remember { mutableIntStateOf(100) }
            val lineCount = remember(textFieldValue.text) {
                if (textFieldValue.text.isEmpty()) 1 else textFieldValue.text.count { it == '\n' } + 1
            }
            val visibleLineCount = maxOf(selectedLineCapacity, lineCount)
            val errorLines = remember(state.diagnostics) {
                state.diagnostics.filter { it.severity == DiagnosticSeverity.ERROR }.map { it.lineNumber }.toSet()
            }
            // Span-coalesced gutter text so up to 4000+ numbered lines render with minimal span overhead
            val gutterText = remember(visibleLineCount, lineCount, errorLines) {
                buildAnnotatedString {
                    val activeStyle = SpanStyle(color = StudioTextSecondary)
                    val mutedStyle = SpanStyle(color = StudioTextMuted.copy(alpha = 0.45f))
                    val errorStyle = SpanStyle(color = StudioError, fontWeight = FontWeight.Bold)
                    val activeLimit = minOf(lineCount, visibleLineCount)
                    var runStart = 1
                    fun flushRun(from: Int, to: Int, style: SpanStyle, appendTrailingNewline: Boolean) {
                        if (from > to) return
                        withStyle(style) {
                            for (n in from..to) {
                                append(n.toString())
                                if (n < to || appendTrailingNewline) append('\n')
                            }
                        }
                    }
                    // Active lines (highlighting any error lines in red)
                    var cur = 1
                    while (cur <= activeLimit) {
                        if (cur in errorLines) {
                            if (runStart < cur) {
                                flushRun(runStart, cur - 1, activeStyle, appendTrailingNewline = true)
                            }
                            flushRun(cur, cur, errorStyle, appendTrailingNewline = cur < visibleLineCount)
                            runStart = cur + 1
                        }
                        cur++
                    }
                    if (runStart <= activeLimit) {
                        flushRun(runStart, activeLimit, activeStyle, appendTrailingNewline = activeLimit < visibleLineCount)
                    }
                    // Remaining capacity lines in a single muted span (fast even at 4000 lines)
                    if (activeLimit < visibleLineCount) {
                        flushRun(activeLimit + 1, visibleLineCount, mutedStyle, appendTrailingNewline = false)
                    }
                }
            }

            Column(modifier = Modifier.fillMaxSize()) {
                // Editor Mini Header: Line Count, 100-4000 Line Capacity Switcher, Paste & Clear
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(StudioPanelBg)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "$lineCount / $visibleLineCount L",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = StudioTextSecondary,
                            maxLines = 1,
                            softWrap = false
                        )
                        TextButton(
                            onClick = {
                                val nextIdx = (capacityTiers.indexOf(selectedLineCapacity) + 1) % capacityTiers.size
                                selectedLineCapacity = capacityTiers[nextIdx]
                                viewModel.showToast("Editor lines set to $selectedLineCapacity (supports up to 4000+ lines)")
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier
                                .height(34.dp)
                                .testTag("script_line_capacity_button")
                        ) {
                            Text(
                                text = "Lines: $selectedLineCapacity ▾",
                                color = StudioAccentSecondary,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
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
                                    val pastedLines = clean.count { it == '\n' } + 1
                                    if (pastedLines > selectedLineCapacity) {
                                        selectedLineCapacity = capacityTiers.firstOrNull { it >= pastedLines } ?: 4000
                                    }
                                    viewModel.showToast("Pasted $pastedLines script lines")
                                } else {
                                    viewModel.showToast("Clipboard is empty")
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.height(34.dp).testTag("script_paste_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ContentPaste,
                                contentDescription = "Paste script",
                                tint = StudioAccentPrimary,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Paste", color = StudioAccentPrimary, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                        }
                        TextButton(
                            onClick = {
                                textFieldValue = TextFieldValue("")
                                viewModel.updateScriptText("")
                                viewModel.showToast("Cleared script editor")
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.height(34.dp).testTag("script_clear_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteSweep,
                                contentDescription = "Clear script",
                                tint = StudioTextSecondary,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Clear", color = StudioTextSecondary, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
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
                    // Single-Text high-performance line number gutter (supports 100 to 4000+ lines smoothly)
                    Text(
                        text = gutterText,
                        style = TextStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 13.sp,
                            lineHeight = 21.sp,
                            textAlign = TextAlign.End
                        ),
                        modifier = Modifier
                            .width(56.dp)
                            .padding(end = 8.dp)
                    )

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

    if (showAiImportDialog) {
        AiImportDialog(
            existingCharacters = project.characters,
            initialFocus = AiImportFocus.FULL_SCRIPT,
            onDismiss = { showAiImportDialog = false },
            onNotify = { viewModel.showToast(it) },
            onConfirmImport = { preview, replaceExisting, createNewIds ->
                viewModel.importAiBundle(preview, replaceExisting, createNewIds)
                showAiImportDialog = false
            }
        )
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
    private val commentStyle = SpanStyle(color = StudioTextMuted)
    private val sceneStyle = SpanStyle(color = StudioAccentTertiary, fontWeight = FontWeight.SemiBold)
    private val camStyle = SpanStyle(color = StudioAccentSecondary, fontWeight = FontWeight.SemiBold)
    private val audioStyle = SpanStyle(color = StudioSuccess, fontWeight = FontWeight.SemiBold)
    private val timingStyle = SpanStyle(color = StudioWarning)
    private val actorStyle = SpanStyle(color = StudioAccentPrimary, fontWeight = FontWeight.Medium)
    private val audioTagStyle = SpanStyle(color = StudioSuccess)
    private val dialogueStyle = SpanStyle(color = Color(0xFFFFE4A3), fontWeight = FontWeight.Medium)

    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val len = raw.length
        val highlighted = buildAnnotatedString {
            append(raw)
            var start = 0
            while (start <= len) {
                val nl = raw.indexOf('\n', start)
                val end = if (nl == -1) len else nl
                if (end > start) {
                    var s = start
                    while (s < end && raw[s].isWhitespace()) s++
                    if (s < end) {
                        val c0 = raw[s]
                        when {
                            c0 == '#' || (c0 == '/' && s + 1 < end && raw[s + 1] == '/') -> {
                                addStyle(commentStyle, start, end)
                            }
                            c0 == '[' -> {
                                when {
                                    raw.regionMatches(s, "[SCENE", 0, 6, ignoreCase = true) -> {
                                        addStyle(sceneStyle, s, end)
                                    }
                                    raw.regionMatches(s, "[CAM", 0, 4, ignoreCase = true) -> {
                                        addStyle(camStyle, s, end)
                                    }
                                    raw.regionMatches(s, "[SFX", 0, 4, ignoreCase = true) ||
                                        raw.regionMatches(s, "[MUSIC", 0, 6, ignoreCase = true) -> {
                                        addStyle(audioStyle, s, end)
                                    }
                                    raw.regionMatches(s, "[WAIT", 0, 5, ignoreCase = true) ||
                                        raw.regionMatches(s, "[TRANSITION", 0, 11, ignoreCase = true) -> {
                                        addStyle(timingStyle, s, end)
                                    }
                                    else -> {
                                        val close = raw.indexOf(']', s)
                                        if (close in (s + 1) until end) {
                                            addStyle(actorStyle, start, close + 1)
                                            val audioIdx = raw.indexOf("audio:", s, ignoreCase = true)
                                            if (audioIdx in (s + 1) until close) {
                                                addStyle(audioTagStyle, audioIdx, close)
                                            }
                                            val q1 = raw.indexOf('"', close + 1)
                                            if (q1 in (close + 1) until end) {
                                                addStyle(dialogueStyle, q1, end)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (nl == -1) break
                start = nl + 1
            }
        }
        return TransformedText(highlighted, OffsetMapping.Identity)
    }
}
