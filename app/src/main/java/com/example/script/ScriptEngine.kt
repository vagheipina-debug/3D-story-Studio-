package com.example.script

import com.example.audio.HindiTextProcessor
import com.example.model.AnimationState
import com.example.model.AudioAsset
import com.example.model.CameraMovement
import com.example.model.CameraPreset
import com.example.model.CharacterProfile
import com.example.model.DiagnosticSeverity
import com.example.model.EnvironmentPreset
import com.example.model.FacialExpression
import com.example.model.LightingPreset
import com.example.model.ScriptDiagnostic
import com.example.model.TimelineEvent
import com.example.model.TrackType
import com.example.model.TransitionType
import kotlin.math.abs

sealed class ScriptStatement(val lineNumber: Int, val rawLine: String) {
    data class SceneCmd(
        val line: Int,
        val raw: String,
        val environmentName: String,
        val lightingName: String?,
        val startSec: Float?
    ) : ScriptStatement(line, raw)

    data class CameraCmd(
        val line: Int,
        val raw: String,
        val presetName: String,
        val movementName: String?,
        val targetName: String?,
        val durationSec: Float?,
        val startSec: Float?
    ) : ScriptStatement(line, raw)

    data class CharacterActionCmd(
        val line: Int,
        val raw: String,
        val characterName: String,
        val actionName: String?,
        val expressionName: String?,
        val audioFileName: String?,
        val dialogueText: String?,
        val posX: Float?,
        val posY: Float?,
        val posZ: Float?,
        val durationSec: Float?,
        val startSec: Float?
    ) : ScriptStatement(line, raw)

    data class SfxCmd(
        val line: Int,
        val raw: String,
        val audioFileName: String,
        val volume: Float?,
        val startSec: Float?
    ) : ScriptStatement(line, raw)

    data class MusicCmd(
        val line: Int,
        val raw: String,
        val audioFileName: String,
        val volume: Float?,
        val startSec: Float?
    ) : ScriptStatement(line, raw)

    data class SubtitleCmd(
        val line: Int,
        val raw: String,
        val text: String,
        val durationSec: Float?,
        val startSec: Float?
    ) : ScriptStatement(line, raw)

    data class WaitCmd(
        val line: Int,
        val raw: String,
        val durationSec: Float
    ) : ScriptStatement(line, raw)

    data class TransitionCmd(
        val line: Int,
        val raw: String,
        val transitionName: String,
        val durationSec: Float?
    ) : ScriptStatement(line, raw)
}

data class ScriptCompilationResult(
    val statements: List<ScriptStatement>,
    val events: List<TimelineEvent>,
    val diagnostics: List<ScriptDiagnostic>
) {
    val hasErrors: Boolean get() = diagnostics.any { it.severity == DiagnosticSeverity.ERROR }
    val errorCount: Int get() = diagnostics.count { it.severity == DiagnosticSeverity.ERROR }
    val warningCount: Int get() = diagnostics.count { it.severity == DiagnosticSeverity.WARNING }
}

/**
 * Deterministic Script-as-Direction parser, validator, and timeline compiler.
 * Produces repeatable multi-track timelines for identical scripts and assets.
 */
object ScriptEngine {

    private val KNOWN_KEYWORDS = setOf(
        "SCENE", "CAM", "CAMERA", "CHARACTER", "ANIMATION", "EXPRESSION",
        "SFX", "MUSIC", "SUBTITLE", "WAIT", "TRANSITION"
    )

    const val DEFAULT_PAUSE_BUFFER_SEC = 0.25f

    fun compile(
        scriptText: String,
        characters: List<CharacterProfile>,
        audioAssets: List<AudioAsset>,
        pauseBufferSec: Float = DEFAULT_PAUSE_BUFFER_SEC
    ): ScriptCompilationResult {
        val diagnostics = mutableListOf<ScriptDiagnostic>()
        val statements = mutableListOf<ScriptStatement>()
        val lines = scriptText.lines()

        lines.forEachIndexed { idx, rawLine ->
            val lineNumber = idx + 1
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith("//")) {
                return@forEachIndexed
            }

            if (!trimmed.startsWith("[")) {
                diagnostics.add(
                    ScriptDiagnostic(
                        lineNumber = lineNumber,
                        severity = DiagnosticSeverity.ERROR,
                        message = "Stage direction must begin with '[' (e.g. [SCENE: Town Square, Sunset] or [SHERU, idle]).",
                        snippet = trimmed
                    )
                )
                return@forEachIndexed
            }

            val closeBracket = findMatchingBracket(trimmed)
            if (closeBracket < 0) {
                diagnostics.add(
                    ScriptDiagnostic(
                        lineNumber = lineNumber,
                        severity = DiagnosticSeverity.ERROR,
                        message = "Missing closing ']' bracket in stage direction.",
                        snippet = trimmed
                    )
                )
                return@forEachIndexed
            }

            val inside = trimmed.substring(1, closeBracket).trim()
            val remainder = trimmed.substring(closeBracket + 1).trim()
            val dialogueText = parseDialogueSuffix(remainder, lineNumber, trimmed, diagnostics)

            if (inside.isEmpty()) {
                diagnostics.add(
                    ScriptDiagnostic(
                        lineNumber = lineNumber,
                        severity = DiagnosticSeverity.ERROR,
                        message = "Empty command brackets '[]'.",
                        snippet = trimmed
                    )
                )
                return@forEachIndexed
            }

            // Split pipe-delimited secondary metadata (e.g. "SHERU, confident | audio: sheru_01.wav")
            val pipeParts = splitTopLevel(inside, '|')
            val head = pipeParts[0].trim()
            val pipeAudio = extractPipeAudio(pipeParts.drop(1), lineNumber, trimmed, diagnostics)

            val colonIndex = findCommandColon(head)
            if (colonIndex > 0) {
                val keyword = head.substring(0, colonIndex).trim().uppercase()
                val argString = head.substring(colonIndex + 1).trim()
                val tokens = splitTopLevel(argString, ',').map { it.trim() }.filter { it.isNotEmpty() }
                val params = parseKeyValues(tokens)
                val positional = tokens.filter { !it.contains("=") }

                when (keyword) {
                    "SCENE" -> {
                        val env = positional.getOrNull(0)
                        if (env.isNullOrBlank()) {
                            diagnostics.add(ScriptDiagnostic(lineNumber, DiagnosticSeverity.ERROR, "SCENE requires an environment name.", trimmed))
                        } else {
                            statements.add(
                                ScriptStatement.SceneCmd(
                                    line = lineNumber,
                                    raw = trimmed,
                                    environmentName = env,
                                    lightingName = positional.getOrNull(1) ?: params["lighting"],
                                    startSec = parseDurationSeconds(params["start"])
                                )
                            )
                        }
                    }

                    "CAM", "CAMERA" -> {
                        val preset = positional.getOrNull(0) ?: params["preset"] ?: "Wide"
                        val movement = positional.getOrNull(1) ?: params["move"] ?: params["movement"]
                        statements.add(
                            ScriptStatement.CameraCmd(
                                line = lineNumber,
                                raw = trimmed,
                                presetName = preset,
                                movementName = movement,
                                targetName = params["target"],
                                durationSec = parseDurationSeconds(params["duration"]),
                                startSec = parseDurationSeconds(params["start"])
                            )
                        )
                    }

                    "CHARACTER", "ANIMATION", "EXPRESSION" -> {
                        val charName = positional.getOrNull(0) ?: params["character"]
                        if (charName.isNullOrBlank()) {
                            diagnostics.add(ScriptDiagnostic(lineNumber, DiagnosticSeverity.ERROR, "$keyword requires a character name.", trimmed))
                        } else {
                            val pos = parseVec3(params["position"] ?: params["pos"])
                            val animArg = if (keyword == "EXPRESSION") null else positional.getOrNull(1) ?: params["animation"]
                            val exprArg = if (keyword == "EXPRESSION") positional.getOrNull(1) else params["expression"]
                            statements.add(
                                ScriptStatement.CharacterActionCmd(
                                    line = lineNumber,
                                    raw = trimmed,
                                    characterName = charName,
                                    actionName = animArg,
                                    expressionName = exprArg,
                                    audioFileName = pipeAudio ?: params["audio"],
                                    dialogueText = dialogueText,
                                    posX = pos?.first,
                                    posY = pos?.second,
                                    posZ = pos?.third,
                                    durationSec = parseDurationSeconds(params["duration"]),
                                    startSec = parseDurationSeconds(params["start"])
                                )
                            )
                        }
                    }

                    "SFX" -> {
                        val file = positional.getOrNull(0) ?: params["audio"] ?: params["file"]
                        if (file.isNullOrBlank()) {
                            diagnostics.add(ScriptDiagnostic(lineNumber, DiagnosticSeverity.ERROR, "SFX requires an audio filename.", trimmed))
                        } else {
                            statements.add(
                                ScriptStatement.SfxCmd(
                                    line = lineNumber,
                                    raw = trimmed,
                                    audioFileName = file,
                                    volume = params["volume"]?.toFloatOrNull(),
                                    startSec = parseDurationSeconds(params["start"])
                                )
                            )
                        }
                    }

                    "MUSIC" -> {
                        val file = positional.getOrNull(0) ?: params["audio"] ?: params["file"]
                        if (file.isNullOrBlank()) {
                            diagnostics.add(ScriptDiagnostic(lineNumber, DiagnosticSeverity.ERROR, "MUSIC requires an audio filename.", trimmed))
                        } else {
                            statements.add(
                                ScriptStatement.MusicCmd(
                                    line = lineNumber,
                                    raw = trimmed,
                                    audioFileName = file,
                                    volume = params["volume"]?.toFloatOrNull(),
                                    startSec = parseDurationSeconds(params["start"])
                                )
                            )
                        }
                    }

                    "SUBTITLE" -> {
                        val rawSub = dialogueText ?: positional.getOrNull(0)?.trim('"') ?: params["text"]?.trim('"')
                        if (rawSub.isNullOrBlank()) {
                            diagnostics.add(ScriptDiagnostic(lineNumber, DiagnosticSeverity.ERROR, "SUBTITLE requires text.", trimmed))
                        } else {
                            statements.add(
                                ScriptStatement.SubtitleCmd(
                                    line = lineNumber,
                                    raw = trimmed,
                                    text = rawSub,
                                    durationSec = parseDurationSeconds(params["duration"]),
                                    startSec = parseDurationSeconds(params["start"])
                                )
                            )
                        }
                    }

                    "WAIT" -> {
                        val dur = parseDurationSeconds(positional.getOrNull(0) ?: params["duration"])
                        if (dur == null || dur <= 0f) {
                            diagnostics.add(ScriptDiagnostic(lineNumber, DiagnosticSeverity.ERROR, "WAIT requires a positive duration like 1.5s.", trimmed))
                        } else {
                            statements.add(ScriptStatement.WaitCmd(lineNumber, trimmed, dur))
                        }
                    }

                    "TRANSITION" -> {
                        val type = positional.getOrNull(0) ?: "Fade"
                        statements.add(
                            ScriptStatement.TransitionCmd(
                                line = lineNumber,
                                raw = trimmed,
                                transitionName = type,
                                durationSec = parseDurationSeconds(params["duration"])
                            )
                        )
                    }

                    else -> {
                        if (keyword !in KNOWN_KEYWORDS) {
                            diagnostics.add(
                                ScriptDiagnostic(
                                    lineNumber = lineNumber,
                                    severity = DiagnosticSeverity.ERROR,
                                    message = "Unsupported command '$keyword'. Supported: SCENE, CAM, CHARACTER, ANIMATION, EXPRESSION, SFX, MUSIC, SUBTITLE, WAIT, TRANSITION.",
                                    snippet = trimmed
                                )
                            )
                        }
                    }
                }
            } else {
                // Character shorthand syntax: [SHERU, confident, position=(1,0,2) | audio: sheru_01.wav]: "Dialogue"
                val tokens = splitTopLevel(head, ',').map { it.trim() }.filter { it.isNotEmpty() }
                val params = parseKeyValues(tokens)
                val positional = tokens.filter { !it.contains("=") }
                val charName = positional.getOrNull(0)
                if (charName.isNullOrBlank()) {
                    diagnostics.add(
                        ScriptDiagnostic(lineNumber, DiagnosticSeverity.ERROR, "Expected character name or command inside brackets.", trimmed)
                    )
                } else {
                    val pos = parseVec3(params["position"] ?: params["pos"])
                    statements.add(
                        ScriptStatement.CharacterActionCmd(
                            line = lineNumber,
                            raw = trimmed,
                            characterName = charName,
                            actionName = positional.getOrNull(1) ?: params["animation"],
                            expressionName = params["expression"],
                            audioFileName = pipeAudio ?: params["audio"],
                            dialogueText = dialogueText,
                            posX = pos?.first,
                            posY = pos?.second,
                            posZ = pos?.third,
                            durationSec = parseDurationSeconds(params["duration"]),
                            startSec = parseDurationSeconds(params["start"])
                        )
                    )
                }
            }
        }

        // Semantic validation & deterministic timeline compilation
        val events = compileStatements(
            statements = statements,
            characters = characters,
            audioAssets = audioAssets,
            diagnostics = diagnostics,
            pauseBufferSec = pauseBufferSec.coerceIn(0f, 1.5f)
        )
        return ScriptCompilationResult(
            statements = statements,
            events = events,
            diagnostics = diagnostics.sortedBy { it.lineNumber }
        )
    }

    private fun compileStatements(
        statements: List<ScriptStatement>,
        characters: List<CharacterProfile>,
        audioAssets: List<AudioAsset>,
        diagnostics: MutableList<ScriptDiagnostic>,
        pauseBufferSec: Float
    ): List<TimelineEvent> {
        val events = mutableListOf<TimelineEvent>()
        var cursorSec = 0f
        var eventCounter = 0

        fun nextId(prefix: String): String {
            eventCounter++
            return "${prefix}_${eventCounter}"
        }

        fun resolveCharacter(name: String): CharacterProfile? {
            val n = name.trim().lowercase()
            return characters.firstOrNull {
                it.name.lowercase() == n || (it.alias.isNotBlank() && it.alias.lowercase() == n)
            }
        }

        fun resolveAudio(fileName: String): AudioAsset? {
            val n = fileName.trim().lowercase()
            val base = n.substringBeforeLast('.')
            return audioAssets.firstOrNull {
                it.fileName.lowercase() == n ||
                    it.displayName.lowercase() == n ||
                    it.fileName.lowercase().substringBeforeLast('.') == base
            }
        }

        // Track last scene/camera events so their durations extend cleanly to the next switch
        var lastSceneIdx: Int? = null
        var lastCamIdx: Int? = null

        for (stmt in statements) {
            when (stmt) {
                is ScriptStatement.SceneCmd -> {
                    val start = stmt.startSec ?: cursorSec
                    val env = EnvironmentPreset.fromScriptName(stmt.environmentName)
                    if (env == null) {
                        diagnostics.add(
                            ScriptDiagnostic(
                                stmt.line,
                                DiagnosticSeverity.ERROR,
                                "Unknown environment '${stmt.environmentName}'. Available: ${EnvironmentPreset.entries.joinToString { it.displayName }}.",
                                stmt.raw
                            )
                        )
                        continue
                    }
                    val lighting = stmt.lightingName?.let { rawLight ->
                        val parsed = LightingPreset.fromScriptName(rawLight)
                        if (parsed == null) {
                            diagnostics.add(
                                ScriptDiagnostic(
                                    stmt.line,
                                    DiagnosticSeverity.WARNING,
                                    "Unknown lighting preset '$rawLight'; using ${env.defaultLighting.displayName}.",
                                    stmt.raw
                                )
                            )
                        }
                        parsed
                    } ?: env.defaultLighting

                    lastSceneIdx?.let { idx ->
                        val prev = events[idx]
                        val newDur = (start - prev.startTimeSec).coerceAtLeast(0.5f)
                        events[idx] = prev.copy(durationSec = newDur)
                    }
                    events.add(
                        TimelineEvent(
                            id = nextId("scene"),
                            trackType = TrackType.SCENE,
                            label = "${env.displayName} (${lighting.displayName})",
                            startTimeSec = start,
                            durationSec = 4f,
                            environment = env,
                            lighting = lighting,
                            sourceLine = stmt.line
                        )
                    )
                    lastSceneIdx = events.lastIndex
                }

                is ScriptStatement.CameraCmd -> {
                    val start = stmt.startSec ?: cursorSec
                    val preset = CameraPreset.fromScriptName(stmt.presetName)
                    if (preset == null) {
                        diagnostics.add(
                            ScriptDiagnostic(
                                stmt.line,
                                DiagnosticSeverity.ERROR,
                                "Invalid camera preset '${stmt.presetName}'.",
                                stmt.raw
                            )
                        )
                        continue
                    }
                    val movement = stmt.movementName?.let { CameraMovement.fromScriptName(it) }
                        ?: if (preset == CameraPreset.TRACKING_SHOT) CameraMovement.FOLLOW_CHARACTER else CameraMovement.STATIC

                    val targetChar = stmt.targetName?.let { target ->
                        val resolved = resolveCharacter(target)
                        if (resolved == null) {
                            diagnostics.add(
                                ScriptDiagnostic(
                                    stmt.line,
                                    DiagnosticSeverity.ERROR,
                                    "Invalid camera target '$target': character not found in project.",
                                    stmt.raw
                                )
                            )
                        }
                        resolved?.name ?: target
                    }

                    lastCamIdx?.let { idx ->
                        val prev = events[idx]
                        val newDur = (start - prev.startTimeSec).coerceAtLeast(0.4f)
                        events[idx] = prev.copy(durationSec = newDur)
                    }
                    val dur = stmt.durationSec ?: 2.5f
                    events.add(
                        TimelineEvent(
                            id = nextId("cam"),
                            trackType = TrackType.CAMERA,
                            label = if (targetChar != null) "${preset.displayName} → $targetChar" else preset.displayName,
                            startTimeSec = start,
                            durationSec = dur,
                            cameraPreset = preset,
                            cameraMovement = movement,
                            cameraTarget = targetChar,
                            sourceLine = stmt.line
                        )
                    )
                    lastCamIdx = events.lastIndex
                }

                is ScriptStatement.CharacterActionCmd -> {
                    val start = stmt.startSec ?: cursorSec
                    val character = resolveCharacter(stmt.characterName)
                    if (character == null) {
                        diagnostics.add(
                            ScriptDiagnostic(
                                stmt.line,
                                DiagnosticSeverity.ERROR,
                                "Unknown character '${stmt.characterName}'. Add this character in the Character Library first.",
                                stmt.raw
                            )
                        )
                        continue
                    }

                    var animation: AnimationState? = null
                    if (!stmt.actionName.isNullOrBlank()) {
                        animation = AnimationState.fromScriptName(stmt.actionName)
                        if (animation == null) {
                            diagnostics.add(
                                ScriptDiagnostic(
                                    stmt.line,
                                    DiagnosticSeverity.ERROR,
                                    "Invalid animation '${stmt.actionName}' for ${character.name}.",
                                    stmt.raw
                                )
                            )
                            animation = AnimationState.IDLE
                        }
                    } else if (stmt.dialogueText != null) {
                        animation = AnimationState.TALK
                    }

                    val expression = stmt.expressionName?.let { FacialExpression.fromScriptName(it) }
                        ?: inferExpressionFromAnimation(animation)

                    var resolvedAudio: AudioAsset? = null
                    if (!stmt.audioFileName.isNullOrBlank()) {
                        resolvedAudio = resolveAudio(stmt.audioFileName)
                        if (resolvedAudio == null) {
                            diagnostics.add(
                                ScriptDiagnostic(
                                    stmt.line,
                                    DiagnosticSeverity.WARNING,
                                    "Missing audio file '${stmt.audioFileName}' — upload or record it in the Audio Studio.",
                                    stmt.raw
                                )
                            )
                        }
                    }

                    // Audio-driven zero-drift timing: when an audio take is resolved, lock strictly to its
                    // exact trimmed millisecond duration instead of word-count estimates or generic timers.
                    val takeDuration = when {
                        resolvedAudio != null -> resolvedAudio.effectiveDurationSec
                        stmt.durationSec != null -> stmt.durationSec
                        stmt.dialogueText != null -> (1.6f + stmt.dialogueText.length * 0.055f).coerceIn(1.8f, 6.5f)
                        stmt.posX != null || stmt.posZ != null -> 1.8f
                        else -> 1.2f
                    }
                    val hasSpeechTake = resolvedAudio != null || !stmt.dialogueText.isNullOrBlank()
                    val stepPause = if (hasSpeechTake) pauseBufferSec else 0f

                    // Lock preceding camera cut at this take's start timestamp directly to the exact
                    // trimmed audio duration + pause buffer so camera cuts never drift from speech.
                    if (hasSpeechTake && lastCamIdx != null) {
                        val camEv = events[lastCamIdx]
                        if (abs(camEv.startTimeSec - start) <= 0.05f) {
                            val lockedCamDur = takeDuration + stepPause
                            events[lastCamIdx] = camEv.copy(durationSec = lockedCamDur)
                        }
                    }

                    events.add(
                        TimelineEvent(
                            id = nextId("char"),
                            trackType = TrackType.CHARACTER,
                            label = "${character.name}: ${(animation ?: character.defaultAnimation).displayName}",
                            startTimeSec = start,
                            durationSec = takeDuration,
                            characterName = character.name,
                            animation = animation ?: character.defaultAnimation,
                            expression = expression,
                            targetX = stmt.posX,
                            targetY = stmt.posY,
                            targetZ = stmt.posZ,
                            sourceLine = stmt.line
                        )
                    )

                    if (!stmt.audioFileName.isNullOrBlank()) {
                        events.add(
                            TimelineEvent(
                                id = nextId("dlg"),
                                trackType = TrackType.DIALOGUE,
                                label = "${character.name} · ${resolvedAudio?.fileName ?: stmt.audioFileName}",
                                startTimeSec = start,
                                durationSec = takeDuration,
                                characterName = character.name,
                                audioFileName = resolvedAudio?.fileName ?: stmt.audioFileName,
                                volume = resolvedAudio?.volume ?: 1f,
                                sourceLine = stmt.line
                            )
                        )
                    }

                    if (!stmt.dialogueText.isNullOrBlank()) {
                        val cleanSubtitle = HindiTextProcessor.normalizeUnicodeNfc(
                            HindiTextProcessor.stripStageDirections(stmt.dialogueText)
                        ).ifBlank { HindiTextProcessor.normalizeUnicodeNfc(stmt.dialogueText) }
                        events.add(
                            TimelineEvent(
                                id = nextId("sub"),
                                trackType = TrackType.SUBTITLE,
                                label = "${character.name}: $cleanSubtitle",
                                startTimeSec = start,
                                durationSec = takeDuration,
                                characterName = character.name,
                                subtitleText = cleanSubtitle,
                                sourceLine = stmt.line
                            )
                        )
                    }

                    // Advance cursor sequentially by exact audio duration + configurable pause buffer
                    val shouldAdvance = stmt.dialogueText != null ||
                        stmt.audioFileName != null ||
                        stmt.durationSec != null
                    if (shouldAdvance && stmt.startSec == null) {
                        cursorSec = start + takeDuration + stepPause
                    }
                }

                is ScriptStatement.SfxCmd -> {
                    val start = stmt.startSec ?: cursorSec
                    val asset = resolveAudio(stmt.audioFileName)
                    if (asset == null) {
                        diagnostics.add(
                            ScriptDiagnostic(
                                stmt.line,
                                DiagnosticSeverity.WARNING,
                                "Missing SFX file '${stmt.audioFileName}' — add it in the Audio Library.",
                                stmt.raw
                            )
                        )
                    }
                    val dur = asset?.effectiveDurationSec ?: 1.0f
                    events.add(
                        TimelineEvent(
                            id = nextId("sfx"),
                            trackType = TrackType.SFX,
                            label = asset?.fileName ?: stmt.audioFileName,
                            startTimeSec = start,
                            durationSec = dur,
                            audioFileName = asset?.fileName ?: stmt.audioFileName,
                            volume = stmt.volume ?: asset?.volume ?: 0.9f,
                            sourceLine = stmt.line
                        )
                    )
                    // SFX overlaps or nudges cursor slightly so dramatic beats breathe
                    if (stmt.startSec == null) {
                        cursorSec = start + (dur * 0.65f).coerceIn(0.35f, 1.2f)
                    }
                }

                is ScriptStatement.MusicCmd -> {
                    val start = stmt.startSec ?: 0f
                    val asset = resolveAudio(stmt.audioFileName)
                    if (asset == null) {
                        diagnostics.add(
                            ScriptDiagnostic(
                                stmt.line,
                                DiagnosticSeverity.WARNING,
                                "Missing music file '${stmt.audioFileName}' — upload BGM in Audio Studio.",
                                stmt.raw
                            )
                        )
                    }
                    events.add(
                        TimelineEvent(
                            id = nextId("bgm"),
                            trackType = TrackType.MUSIC,
                            label = asset?.fileName ?: stmt.audioFileName,
                            startTimeSec = start,
                            durationSec = asset?.effectiveDurationSec ?: 18f,
                            audioFileName = asset?.fileName ?: stmt.audioFileName,
                            volume = stmt.volume ?: asset?.volume ?: 0.45f,
                            sourceLine = stmt.line
                        )
                    )
                }

                is ScriptStatement.SubtitleCmd -> {
                    val start = stmt.startSec ?: cursorSec
                    val dur = stmt.durationSec ?: 2.2f
                    events.add(
                        TimelineEvent(
                            id = nextId("sub"),
                            trackType = TrackType.SUBTITLE,
                            label = stmt.text,
                            startTimeSec = start,
                            durationSec = dur,
                            subtitleText = stmt.text,
                            sourceLine = stmt.line
                        )
                    )
                    if (stmt.startSec == null) cursorSec = start + dur
                }

                is ScriptStatement.WaitCmd -> {
                    cursorSec += stmt.durationSec
                }

                is ScriptStatement.TransitionCmd -> {
                    val tType = when (stmt.transitionName.trim().lowercase()) {
                        "fade" -> TransitionType.FADE
                        "dip", "dip black", "dip to black" -> TransitionType.DIP_BLACK
                        else -> TransitionType.CUT
                    }
                    val dur = stmt.durationSec ?: 0.8f
                    events.add(
                        TimelineEvent(
                            id = nextId("trans"),
                            trackType = TrackType.TRANSITION,
                            label = tType.displayName,
                            startTimeSec = cursorSec,
                            durationSec = dur,
                            transitionType = tType,
                            sourceLine = stmt.line
                        )
                    )
                    cursorSec += dur * 0.5f
                }
            }
        }

        val totalEnd = (events.maxOfOrNull { it.endTimeSec } ?: cursorSec).coerceAtLeast(cursorSec).coerceAtLeast(4f)
        // Extend trailing scene, camera, and music tracks cleanly to totalEnd
        lastSceneIdx?.let { idx ->
            val ev = events[idx]
            events[idx] = ev.copy(durationSec = (totalEnd - ev.startTimeSec).coerceAtLeast(ev.durationSec))
        }
        lastCamIdx?.let { idx ->
            val ev = events[idx]
            events[idx] = ev.copy(durationSec = (totalEnd - ev.startTimeSec).coerceAtLeast(ev.durationSec))
        }
        events.indices.forEach { i ->
            if (events[i].trackType == TrackType.MUSIC) {
                events[i] = events[i].copy(durationSec = (totalEnd - events[i].startTimeSec).coerceAtLeast(2f))
            }
        }

        return events
    }

    private fun inferExpressionFromAnimation(anim: AnimationState?): FacialExpression? {
        return when (anim) {
            AnimationState.HAPPY, AnimationState.WAVING, AnimationState.CELEBRATE -> FacialExpression.HAPPY
            AnimationState.ANGRY -> FacialExpression.ANGRY
            AnimationState.SAD -> FacialExpression.SAD
            AnimationState.SHOCKED -> FacialExpression.SHOCKED
            AnimationState.CONFUSED, AnimationState.THINKING -> FacialExpression.CONFUSED
            AnimationState.CONFIDENT -> FacialExpression.CONFIDENT
            else -> null
        }
    }

    private fun findMatchingBracket(line: String): Int {
        var inQuotes = false
        var depth = 0
        for (i in line.indices) {
            val c = line[i]
            if (c == '"' && (i == 0 || line[i - 1] != '\\')) inQuotes = !inQuotes
            if (!inQuotes) {
                if (c == '[') depth++
                else if (c == ']') {
                    depth--
                    if (depth == 0) return i
                }
            }
        }
        return -1
    }

    private fun parseDialogueSuffix(
        remainder: String,
        lineNumber: Int,
        rawLine: String,
        diagnostics: MutableList<ScriptDiagnostic>
    ): String? {
        if (remainder.isEmpty()) return null
        val afterColon = if (remainder.startsWith(":")) remainder.substring(1).trim() else remainder
        if (afterColon.isEmpty()) return null
        if (!afterColon.startsWith("\"")) {
            diagnostics.add(
                ScriptDiagnostic(lineNumber, DiagnosticSeverity.ERROR, "Dialogue text after ']:' must be enclosed in double quotes.", rawLine)
            )
            return null
        }
        if (afterColon.length < 2 || !afterColon.endsWith("\"")) {
            diagnostics.add(
                ScriptDiagnostic(lineNumber, DiagnosticSeverity.ERROR, "Missing closing quotation mark (\") in dialogue line.", rawLine)
            )
            return afterColon.removePrefix("\"")
        }
        return afterColon.substring(1, afterColon.length - 1)
    }

    private fun extractPipeAudio(
        pipeSegments: List<String>,
        lineNumber: Int,
        rawLine: String,
        diagnostics: MutableList<ScriptDiagnostic>
    ): String? {
        var audioFile: String? = null
        for (seg in pipeSegments) {
            val clean = seg.trim()
            val idx = clean.indexOf(':')
            if (idx > 0) {
                val key = clean.substring(0, idx).trim().lowercase()
                val value = clean.substring(idx + 1).trim()
                if (key == "audio" || key == "voice") {
                    audioFile = value
                } else {
                    diagnostics.add(
                        ScriptDiagnostic(lineNumber, DiagnosticSeverity.WARNING, "Unrecognized metadata tag '$key' after '|'.", rawLine)
                    )
                }
            }
        }
        return audioFile
    }

    private fun findCommandColon(head: String): Int {
        var parenDepth = 0
        for (i in head.indices) {
            val c = head[i]
            if (c == '(') parenDepth++
            else if (c == ')') parenDepth--
            else if (c == ':' && parenDepth == 0) {
                val prefix = head.substring(0, i).trim()
                if (!prefix.contains(',') && !prefix.contains(' ')) return i
            }
        }
        return -1
    }

    private fun splitTopLevel(input: String, delimiter: Char): List<String> {
        val result = mutableListOf<String>()
        val sb = StringBuilder()
        var parenDepth = 0
        var inQuotes = false
        for (c in input) {
            when {
                c == '"' -> {
                    inQuotes = !inQuotes
                    sb.append(c)
                }
                !inQuotes && c == '(' -> {
                    parenDepth++
                    sb.append(c)
                }
                !inQuotes && c == ')' -> {
                    parenDepth = (parenDepth - 1).coerceAtLeast(0)
                    sb.append(c)
                }
                !inQuotes && parenDepth == 0 && c == delimiter -> {
                    result.add(sb.toString())
                    sb.clear()
                }
                else -> sb.append(c)
            }
        }
        if (sb.isNotEmpty()) result.add(sb.toString())
        return result
    }

    private fun parseKeyValues(tokens: List<String>): Map<String, String> {
        val map = mutableMapOf<String, String>()
        for (token in tokens) {
            val eq = token.indexOf('=')
            if (eq > 0) {
                val k = token.substring(0, eq).trim().lowercase()
                val v = token.substring(eq + 1).trim()
                map[k] = v
            }
        }
        return map
    }

    private fun parseDurationSeconds(raw: String?): Float? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim().lowercase()
        return when {
            cleaned.endsWith("ms") -> cleaned.removeSuffix("ms").trim().toFloatOrNull()?.div(1000f)
            cleaned.endsWith("s") -> cleaned.removeSuffix("s").trim().toFloatOrNull()
            else -> cleaned.toFloatOrNull()
        }
    }

    private fun parseVec3(raw: String?): Triple<Float, Float, Float>? {
        if (raw.isNullOrBlank()) return null
        val stripped = raw.trim().removePrefix("(").removeSuffix(")")
        val parts = stripped.split(",").mapNotNull { it.trim().toFloatOrNull() }
        return if (parts.size >= 3) Triple(parts[0], parts[1], parts[2]) else null
    }
}
