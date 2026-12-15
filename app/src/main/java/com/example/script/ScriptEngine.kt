package com.example.script

import com.example.audio.HindiTextProcessor
import com.example.audio.ProceduralSfxEngine
import com.example.data.CharacterRegistry
import com.example.model.AnimationState
import com.example.model.AudioAsset
import com.example.model.CameraMovement
import com.example.model.CameraPreset
import com.example.model.CharacterProfile
import com.example.model.DiagnosticSeverity
import com.example.model.EnvironmentPreset
import com.example.model.FacialExpression
import com.example.model.LightingPreset
import com.example.model.ReactionBubbleType
import com.example.model.RigType
import com.example.model.ScriptDiagnostic
import com.example.model.TimelineEvent
import com.example.model.TrackType
import com.example.model.TransitionType
import com.example.model.VfxType
import kotlin.math.abs
import kotlin.math.hypot

sealed class ScriptStatement(val lineNumber: Int, val rawLine: String) {
    data class SceneCmd(
        val line: Int,
        val raw: String,
        val environmentName: String,
        val lightingName: String?,
        val startSec: Float?
    ) : ScriptStatement(line, raw)

    data class CharSpawnCmd(
        val line: Int,
        val raw: String,
        val characterNames: List<String>,
        val posX: Float? = null,
        val posY: Float? = null,
        val posZ: Float? = null,
        val heldItem: String? = null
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
        val startSec: Float?,
        val direction: String? = null,
        val heldItem: String? = null,
        val reactionBubbleName: String? = null,
        val attachToPreviousTake: Boolean = false,
        val isSilentActionCue: Boolean = false
    ) : ScriptStatement(line, raw)

    data class SfxCmd(
        val line: Int,
        val raw: String,
        val audioFileName: String,
        val volume: Float?,
        val startSec: Float?,
        val attachToPreviousTake: Boolean = false
    ) : ScriptStatement(line, raw)

    data class VfxCmd(
        val line: Int,
        val raw: String,
        val vfxName: String,
        val targetName: String?,
        val durationSec: Float?,
        val startSec: Float?,
        val attachToPreviousTake: Boolean = false
    ) : ScriptStatement(line, raw)

    data class ReactionCmd(
        val line: Int,
        val raw: String,
        val reactionName: String,
        val targetName: String?,
        val durationSec: Float?,
        val startSec: Float?,
        val attachToPreviousTake: Boolean = false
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
    val diagnostics: List<ScriptDiagnostic>,
    val resolvedCharacters: List<CharacterProfile> = emptyList(),
    val newlySpawnedCharacters: List<CharacterProfile> = emptyList()
) {
    val hasErrors: Boolean get() = diagnostics.any { it.severity == DiagnosticSeverity.ERROR }
    val errorCount: Int get() = diagnostics.count { it.severity == DiagnosticSeverity.ERROR }
    val warningCount: Int get() = diagnostics.count { it.severity == DiagnosticSeverity.WARNING }
}

/**
 * Deterministic Script-as-Direction parser, validator, dynamic 100-character auto-spawner,
 * and timeline compiler.
 * Produces repeatable multi-track timelines for identical scripts and assets.
 */
object ScriptEngine {

    private val KNOWN_KEYWORDS = setOf(
        "SCENE", "CAM", "CAMERA", "CHAR", "CHARACTER", "ANIMATION", "ACTION", "MOVE",
        "EXPRESSION", "REACTION", "BUBBLE", "VFX", "SFX", "MUSIC", "SUBTITLE", "WAIT", "TRANSITION"
    )

    private val STANDALONE_LOCOMOTION_TAGS = setOf(
        "RUN", "RUNNING", "SPRINT", "WALK", "WALKING", "IDLE", "JUMP", "SNATCH"
    )

    private val DIRECTION_KEYWORDS = setOf(
        "RIGHT", "LEFT", "CENTER", "CENTRE", "ACROSS", "FORWARD", "BACK", "AWAY",
        "STAGE_LEFT", "STAGE_RIGHT"
    )

    private val INLINE_TAG_REGEX = Regex("\\[([^\\]]+)\\]")
    private val ARROW_SPLIT_REGEX = Regex("\\s*(?:->|=>|→)\\s*")
    private val HOLDING_PHRASE_REGEX = Regex(
        """(?i)\b(?:holding|carrying|with|grabbing|stealing|snatching)\s+(?:a\s+|an\s+|the\s+|some\s+)?([a-z0-9][a-z0-9 _-]{1,28}?)(?=\s*(?:,|\]|\)|$|across|left|right|away|into|down|through|while|and\b))"""
    )

    const val DEFAULT_PAUSE_BUFFER_SEC = 0.25f

    fun compile(
        scriptText: String,
        characters: List<CharacterProfile>,
        audioAssets: List<AudioAsset>,
        pauseBufferSec: Float = DEFAULT_PAUSE_BUFFER_SEC,
        autoSpawnMissing: Boolean = false
    ): ScriptCompilationResult {
        val diagnostics = mutableListOf<ScriptDiagnostic>()
        val statements = mutableListOf<ScriptStatement>()
        val lines = scriptText.lines()
        val enrichedCast = CharacterRegistry.enrichExistingProfiles(characters)

        lines.forEachIndexed { idx, rawLine ->
            val lineNumber = idx + 1
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith("//")) {
                return@forEachIndexed
            }

            if (!trimmed.startsWith("[")) {
                // Smart fallback keyword detection for natural stage notes like:
                // "Cheeku is running", "monkey runs across the street holding a jalebi box", "(Cheeku jumps)"
                val parsedStageNote = tryParseNaturalStageNote(
                    line = trimmed,
                    lineNumber = lineNumber,
                    existingCharacters = enrichedCast
                )
                if (parsedStageNote != null) {
                    statements.add(parsedStageNote)
                    return@forEachIndexed
                }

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

            // Extract one or more chained leading [TAG] blocks on the same line, e.g.:
            // [RAJU, shout] [ACTION: CHEEKU -> RUN, to=RIGHT, holding="jalebi box"] [VFX: DUST]: "Stop that monkey!"
            val leadingBlocks = mutableListOf<String>()
            var posIdx = 0
            while (posIdx < trimmed.length) {
                while (posIdx < trimmed.length && trimmed[posIdx].isWhitespace()) posIdx++
                if (posIdx < trimmed.length && trimmed[posIdx] == '[') {
                    val relClose = findMatchingBracket(trimmed.substring(posIdx))
                    if (relClose < 0) {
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
                    val blockContent = trimmed.substring(posIdx + 1, posIdx + relClose).trim()
                    leadingBlocks.add(blockContent)
                    posIdx += relClose + 1
                } else {
                    break
                }
            }

            val remainder = trimmed.substring(posIdx).trim()
            val rawDialogueText = parseDialogueSuffix(remainder, lineNumber, trimmed, diagnostics)

            // Also extract any embedded [VFX: ...], [SFX: ...], [ACTION: ...], [MOVE: ...], [RUN] tags inside quotes
            // and strip them completely from dialogue/subtitles so tags are NEVER spoken or displayed.
            val embeddedTags = mutableListOf<String>()
            val dialogueText = rawDialogueText?.let { rawDlg ->
                INLINE_TAG_REGEX.findAll(rawDlg).forEach { match ->
                    val tagBody = match.groupValues[1].trim()
                    if (tagBody.isNotEmpty()) embeddedTags.add(tagBody)
                }
                HindiTextProcessor.normalizeUnicodeNfc(
                    HindiTextProcessor.stripStageDirections(rawDlg)
                ).ifBlank { null }
            }

            if (leadingBlocks.isEmpty() || leadingBlocks.first().isEmpty()) {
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

            // Identify which block owns the spoken dialogue (if any) vs companion silent actions / VFX / SFX
            val allTagBlocks = leadingBlocks + embeddedTags
            val primaryDialogueIndex = allTagBlocks.indexOfFirst { block ->
                val headPart = splitTopLevel(block, '|').firstOrNull()?.trim().orEmpty()
                val cIdx = findCommandColon(headPart)
                if (cIdx > 0) {
                    val kw = headPart.substring(0, cIdx).trim().uppercase()
                    kw in setOf("CHARACTER", "ANIMATION", "EXPRESSION", "SUBTITLE")
                } else {
                    val firstTok = splitTopLevel(headPart, ',').firstOrNull()?.trim().orEmpty()
                    firstTok.uppercase() !in STANDALONE_LOCOMOTION_TAGS
                }
            }.let { idxFound ->
                if (idxFound >= 0) idxFound else allTagBlocks.indexOfFirst { block ->
                    val headPart = splitTopLevel(block, '|').firstOrNull()?.trim().orEmpty()
                    val cIdx = findCommandColon(headPart)
                    if (cIdx > 0) headPart.substring(0, cIdx).trim().uppercase() in setOf("ACTION", "MOVE") else true
                }.coerceAtLeast(0)
            }

            val hasPrimaryCharacterTake = dialogueText != null || allTagBlocks.any { block ->
                val headPart = splitTopLevel(block, '|').firstOrNull()?.trim().orEmpty()
                val cIdx = findCommandColon(headPart)
                if (cIdx > 0) {
                    val kw = headPart.substring(0, cIdx).trim().uppercase()
                    kw in setOf("CHARACTER", "ANIMATION", "ACTION", "MOVE", "EXPRESSION") ||
                        isCharacterShorthandKeyword(kw, headPart.substring(cIdx + 1).trim(), enrichedCast)
                } else {
                    true
                }
            }

            // Order blocks so SCENE -> CHAR -> CAM -> primary dialogue/character take -> companion actions/VFX/SFX
            val orderedIndices = allTagBlocks.indices.sortedBy { i ->
                val headPart = splitTopLevel(allTagBlocks[i], '|').firstOrNull()?.trim().orEmpty()
                val cIdx = findCommandColon(headPart)
                val kw = if (cIdx > 0) headPart.substring(0, cIdx).trim().uppercase() else ""
                when {
                    kw == "SCENE" -> 0
                    kw == "CHAR" -> 1
                    kw == "CAM" || kw == "CAMERA" -> 2
                    i == primaryDialogueIndex -> 3
                    kw == "ACTION" || kw == "MOVE" || kw == "VFX" || kw == "SFX" || kw == "REACTION" || kw == "BUBBLE" -> 4
                    else -> 4
                }
            }

            for (blockIdx in orderedIndices) {
                val inside = allTagBlocks[blockIdx]
                if (inside.isEmpty()) continue
                val blockDialogue = if (blockIdx == primaryDialogueIndex) dialogueText else null
                val attachCompanion = hasPrimaryCharacterTake && blockIdx != primaryDialogueIndex

                // Split pipe-delimited secondary metadata (e.g. "SHERU, confident | audio: sheru_01.wav")
                val pipeParts = splitTopLevel(inside, '|')
                val head = pipeParts[0].trim()
                val pipeAudio = extractPipeAudio(pipeParts.drop(1), lineNumber, trimmed, diagnostics)

                parseBracketBlock(
                    head = head,
                    pipeAudio = pipeAudio,
                    dialogueText = blockDialogue,
                    attachCompanion = attachCompanion,
                    lineNumber = lineNumber,
                    trimmed = trimmed,
                    existingCharacters = enrichedCast,
                    statements = statements,
                    diagnostics = diagnostics
                )
            }
        }

        // Semantic validation, dynamic per-scene auto-spawning & deterministic timeline compilation
        val workingCast = enrichedCast.toMutableList()
        val newlySpawned = mutableListOf<CharacterProfile>()
        val events = compileStatements(
            statements = statements,
            workingCast = workingCast,
            newlySpawned = newlySpawned,
            audioAssets = audioAssets,
            diagnostics = diagnostics,
            pauseBufferSec = pauseBufferSec.coerceIn(0f, 1.5f),
            autoSpawnMissing = autoSpawnMissing
        )
        return ScriptCompilationResult(
            statements = statements,
            events = events,
            diagnostics = diagnostics.sortedBy { it.lineNumber },
            resolvedCharacters = workingCast.toList(),
            newlySpawnedCharacters = newlySpawned.toList()
        )
    }

    /**
     * Checks if a colon-prefixed tag like `[CHEEKU: RUN]` or `[CHEEKU: JUMP -> RIGHT]` is a character
     * action shorthand rather than a built-in command keyword.
     */
    private fun isCharacterShorthandKeyword(
        keyword: String,
        argString: String,
        existingCharacters: List<CharacterProfile>
    ): Boolean {
        if (keyword in KNOWN_KEYWORDS) return false
        val matchesCast = CharacterRegistry.matchExisting(keyword, existingCharacters) != null
        val matchesRegistry = CharacterRegistry.lookup(keyword) != null
        if (matchesCast || matchesRegistry) return true

        // Also allow custom character names when the right-hand side is clearly a valid animation or direction
        val firstWord = argString.split(Regex("[,\\s]+")).firstOrNull()?.trim().orEmpty()
        if (firstWord.isNotEmpty() && (AnimationState.fromScriptName(firstWord) != null || firstWord.uppercase() in DIRECTION_KEYWORDS)) {
            return true
        }
        return false
    }

    /**
     * Smart fallback parser for natural stage notes like:
     * - "Cheeku is running"
     * - "monkey runs across the street holding a jalebi box"
     * - "(Meanwhile Cheeku leaps right holding a jalebi box)"
     */
    private fun tryParseNaturalStageNote(
        line: String,
        lineNumber: Int,
        existingCharacters: List<CharacterProfile>
    ): ScriptStatement.CharacterActionCmd? {
        val cleaned = line.trim()
            .removePrefix("(").removeSuffix(")")
            .removePrefix("*").removeSuffix("*")
            .removePrefix("-").trim()
        if (cleaned.isEmpty()) return null
        val lower = cleaned.lowercase()

        // Detect action verb
        val detectedAnim: AnimationState = when {
            Regex("""\b(run|runs|running|sprint|sprints|sprinting|dash|dashes|dashing|flee|flees|fleeing|bolting|bolts|scamper|scampers|scampering)\b""").containsMatchIn(lower) ->
                AnimationState.RUN
            Regex("""\b(snatch|snatches|snatching|steal|steals|stealing|grab|grabs|grabbing|swipe|swipes)\b""").containsMatchIn(lower) ->
                AnimationState.SNATCH
            Regex("""\b(jump|jumps|jumping|leap|leaps|leaping|hop|hops|hopping|bound|bounds|bounding)\b""").containsMatchIn(lower) ->
                AnimationState.JUMP
            Regex("""\b(walk|walks|walking|stroll|strolls|strolling|sneak|sneaks|sneaking)\b""").containsMatchIn(lower) ->
                AnimationState.WALK
            else -> return null
        }

        // Detect character name from existing cast or 100+ CharacterRegistry (longest match first)
        val normalizedSpace = lower.replace("-", " ").replace("_", " ")
        var matchedCharName: String? = null

        val castCandidates = existingCharacters
            .flatMap { ch ->
                (listOf(ch.name, ch.alias) + ch.aliases)
                    .filter { it.isNotBlank() }
                    .map { it.lowercase().replace("_", " ") to ch.name }
            }
            .sortedByDescending { it.first.length }

        for ((token, canonical) in castCandidates) {
            if (token.length >= 2 && Regex("""\b${Regex.escape(token)}\b""").containsMatchIn(normalizedSpace)) {
                matchedCharName = canonical
                break
            }
        }

        if (matchedCharName == null) {
            for (regKey in CharacterRegistry.ALL_SEARCH_KEYS_DESC) {
                val spacedKey = regKey.replace("_", " ")
                if (Regex("""\b${Regex.escape(spacedKey)}\b""").containsMatchIn(normalizedSpace)) {
                    matchedCharName = CharacterRegistry.toCanonicalScriptName(regKey)
                    break
                }
            }
        }
        if (matchedCharName == null) return null

        val direction = extractDirectionFromPhrase(lower) ?: if (lower.contains("across") || lower.contains("street")) "ACROSS" else null
        val heldItem = extractHeldItemFromPhrase(cleaned)
        val concurrent = lower.startsWith("while ") || lower.startsWith("meanwhile") || lower.startsWith("as ")

        return ScriptStatement.CharacterActionCmd(
            line = lineNumber,
            raw = line,
            characterName = matchedCharName,
            actionName = detectedAnim.name,
            expressionName = null,
            audioFileName = null,
            dialogueText = null,
            posX = null,
            posY = null,
            posZ = null,
            durationSec = null,
            startSec = null,
            direction = direction,
            heldItem = heldItem,
            attachToPreviousTake = concurrent,
            isSilentActionCue = true
        )
    }

    private fun parseBracketBlock(
        head: String,
        pipeAudio: String?,
        dialogueText: String?,
        attachCompanion: Boolean,
        lineNumber: Int,
        trimmed: String,
        existingCharacters: List<CharacterProfile>,
        statements: MutableList<ScriptStatement>,
        diagnostics: MutableList<ScriptDiagnostic>
    ) {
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

                "CHAR" -> {
                    val pos = parseVec3(params["position"] ?: params["pos"] ?: params["at"])
                    val held = cleanPropValue(params["holding"] ?: params["item"] ?: params["prop"])
                    val names = positional.filter { it.isNotBlank() }
                        .ifEmpty { listOfNotNull(params["name"] ?: params["character"] ?: params["target"]) }
                    if (names.isEmpty()) {
                        diagnostics.add(ScriptDiagnostic(lineNumber, DiagnosticSeverity.ERROR, "CHAR requires at least one character name (e.g. [CHAR: CHEEKU]).", trimmed))
                    } else {
                        statements.add(
                            ScriptStatement.CharSpawnCmd(
                                line = lineNumber,
                                raw = trimmed,
                                characterNames = names,
                                posX = pos?.first,
                                posY = pos?.second,
                                posZ = pos?.third,
                                heldItem = held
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
                    val charName = positional.getOrNull(0) ?: params["character"] ?: params["target"]
                    if (charName.isNullOrBlank()) {
                        diagnostics.add(ScriptDiagnostic(lineNumber, DiagnosticSeverity.ERROR, "$keyword requires a character name.", trimmed))
                    } else {
                        val pos = parseVec3(params["position"] ?: params["pos"] ?: params["to"])
                        val animArg = if (keyword == "EXPRESSION") null else positional.getOrNull(1) ?: params["animation"] ?: params["action"]
                        val exprArg = if (keyword == "EXPRESSION") positional.getOrNull(1) else params["expression"]
                        val held = cleanPropValue(params["holding"] ?: params["item"] ?: params["prop"])
                        val dir = extractDirectionFromParam(params["to"] ?: params["direction"] ?: params["dir"])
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
                                startSec = parseDurationSeconds(params["start"]),
                                direction = dir,
                                heldItem = held,
                                attachToPreviousTake = attachCompanion,
                                isSilentActionCue = dialogueText == null && pipeAudio == null && params["audio"] == null
                            )
                        )
                    }
                }

                "ACTION" -> {
                    // Supports all forms:
                    // [ACTION: CHEEKU -> RUN, to=RIGHT, holding="jalebi box"]
                    // [ACTION: CHEEKU RUNS RIGHT holding="jalebi box"]
                    // [ACTION: RUN, target=SHERU, position=(4,0,0)]
                    // [ACTION: SHERU, run, position=(4,0,0)]
                    parseFlexibleActionOrMove(
                        isMoveCommand = false,
                        positional = positional,
                        params = params,
                        pipeAudio = pipeAudio,
                        dialogueText = dialogueText,
                        attachCompanion = attachCompanion,
                        lineNumber = lineNumber,
                        trimmed = trimmed,
                        statements = statements
                    )
                }

                "MOVE" -> {
                    // Supports:
                    // [MOVE: CHEEKU -> RIGHT, action=RUN, duration=2.4s]
                    // [MOVE: CHEEKU -> (3.5, 0, 0.4), holding="jalebi box"]
                    // [MOVE: CHEEKU, LEFT]
                    parseFlexibleActionOrMove(
                        isMoveCommand = true,
                        positional = positional,
                        params = params,
                        pipeAudio = pipeAudio,
                        dialogueText = dialogueText,
                        attachCompanion = attachCompanion,
                        lineNumber = lineNumber,
                        trimmed = trimmed,
                        statements = statements
                    )
                }

                "REACTION", "BUBBLE" -> {
                    // Supports: [REACTION: !], [REACTION: ?, target=RAJU], [REACTION: SHERU -> !!]
                    val firstPos = positional.getOrNull(0).orEmpty()
                    val arrowParts = ARROW_SPLIT_REGEX.split(firstPos).map { it.trim() }.filter { it.isNotEmpty() }
                    val (bubbleRaw, targetChar) = if (arrowParts.size >= 2) {
                        arrowParts[1] to (params["target"] ?: params["character"] ?: arrowParts[0])
                    } else {
                        val b = firstPos.ifBlank { params["type"] ?: params["symbol"] ?: "!" }
                        val t = params["target"] ?: params["character"] ?: positional.getOrNull(1)
                        b to t
                    }
                    statements.add(
                        ScriptStatement.ReactionCmd(
                            line = lineNumber,
                            raw = trimmed,
                            reactionName = bubbleRaw,
                            targetName = targetChar,
                            durationSec = parseDurationSeconds(params["duration"]),
                            startSec = parseDurationSeconds(params["start"]),
                            attachToPreviousTake = attachCompanion
                        )
                    )
                }

                "VFX" -> {
                    val vfxName = positional.getOrNull(0) ?: params["type"] ?: params["effect"]
                    if (vfxName.isNullOrBlank()) {
                        diagnostics.add(ScriptDiagnostic(lineNumber, DiagnosticSeverity.ERROR, "VFX requires an effect name (e.g. DUST, SWEAT, SPEED_LINES, SPARKS).", trimmed))
                    } else if (ReactionBubbleType.fromScriptName(vfxName) != null && VfxType.fromScriptName(vfxName) == null) {
                        // Also allow [VFX: !] or [VFX: ?] or [VFX: EXCLAMATION] seamlessly
                        statements.add(
                            ScriptStatement.ReactionCmd(
                                line = lineNumber,
                                raw = trimmed,
                                reactionName = vfxName,
                                targetName = params["target"] ?: params["character"] ?: positional.getOrNull(1),
                                durationSec = parseDurationSeconds(params["duration"]),
                                startSec = parseDurationSeconds(params["start"]),
                                attachToPreviousTake = attachCompanion
                            )
                        )
                    } else {
                        statements.add(
                            ScriptStatement.VfxCmd(
                                line = lineNumber,
                                raw = trimmed,
                                vfxName = vfxName,
                                targetName = params["target"] ?: params["character"] ?: positional.getOrNull(1),
                                durationSec = parseDurationSeconds(params["duration"]),
                                startSec = parseDurationSeconds(params["start"]),
                                attachToPreviousTake = attachCompanion
                            )
                        )
                    }
                }

                "SFX" -> {
                    val file = positional.getOrNull(0) ?: params["audio"] ?: params["file"] ?: params["type"]
                    if (file.isNullOrBlank()) {
                        diagnostics.add(ScriptDiagnostic(lineNumber, DiagnosticSeverity.ERROR, "SFX requires an audio filename or preset (e.g. WHOOSH, TRAIN_HORN, GASP, THUD).", trimmed))
                    } else {
                        statements.add(
                            ScriptStatement.SfxCmd(
                                line = lineNumber,
                                raw = trimmed,
                                audioFileName = file,
                                volume = params["volume"]?.toFloatOrNull(),
                                startSec = parseDurationSeconds(params["start"]),
                                attachToPreviousTake = attachCompanion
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
                    // Support character action shorthand: [CHEEKU: RUN], [CHEEKU: RUN -> RIGHT, holding="jalebi box"], [RAJU: SHOUT]
                    if (isCharacterShorthandKeyword(keyword, argString, existingCharacters)) {
                        val firstPos = positional.getOrNull(0).orEmpty()
                        val arrowParts = ARROW_SPLIT_REGEX.split(firstPos).map { it.trim() }.filter { it.isNotEmpty() }
                        var animArg: String? = null
                        var dirArg: String? = extractDirectionFromParam(params["to"] ?: params["direction"] ?: params["dir"])
                        var pos = parseVec3(params["position"] ?: params["pos"] ?: params["to"])

                        if (arrowParts.size >= 2) {
                            val lhs = arrowParts[0]
                            val rhs = arrowParts[1]
                            if (AnimationState.fromScriptName(lhs) != null) animArg = lhs
                            val rhsVec = parseVec3(rhs)
                            if (rhsVec != null) pos = rhsVec else dirArg = extractDirectionFromParam(rhs) ?: dirArg
                            if (animArg == null && AnimationState.fromScriptName(rhs) != null) animArg = rhs
                        } else if (firstPos.isNotEmpty()) {
                            val words = firstPos.split(Regex("\\s+")).filter { it.isNotEmpty() }
                            for (w in words) {
                                if (animArg == null && AnimationState.fromScriptName(w) != null) animArg = w
                                else if (dirArg == null && w.uppercase() in DIRECTION_KEYWORDS) dirArg = w.uppercase()
                            }
                            if (animArg == null) animArg = firstPos
                        }
                        if (dirArg == null) {
                            dirArg = positional.drop(1).firstNotNullOfOrNull { extractDirectionFromParam(it) }
                        }
                        val held = cleanPropValue(params["holding"] ?: params["item"] ?: params["prop"])
                            ?: extractHeldItemFromPhrase(argString)

                        statements.add(
                            ScriptStatement.CharacterActionCmd(
                                line = lineNumber,
                                raw = trimmed,
                                characterName = keyword,
                                actionName = animArg ?: params["animation"] ?: params["action"] ?: if (pos != null || dirArg != null) "RUN" else null,
                                expressionName = params["expression"],
                                audioFileName = pipeAudio ?: params["audio"],
                                dialogueText = dialogueText,
                                posX = pos?.first,
                                posY = pos?.second,
                                posZ = pos?.third,
                                durationSec = parseDurationSeconds(params["duration"]),
                                startSec = parseDurationSeconds(params["start"]),
                                direction = dirArg,
                                heldItem = held,
                                attachToPreviousTake = attachCompanion,
                                isSilentActionCue = dialogueText == null && pipeAudio == null && params["audio"] == null
                            )
                        )
                    } else if (keyword !in KNOWN_KEYWORDS) {
                        diagnostics.add(
                            ScriptDiagnostic(
                                lineNumber = lineNumber,
                                severity = DiagnosticSeverity.ERROR,
                                message = "Unsupported command '$keyword'. Supported: SCENE, CAM, CHAR, CHARACTER, ANIMATION, ACTION, MOVE, EXPRESSION, VFX, SFX, MUSIC, SUBTITLE, WAIT, TRANSITION.",
                                snippet = trimmed
                            )
                        )
                    }
                }
            }
        } else {
            // Character shorthand syntax: [SHERU, confident, position=(1,0,2) | audio: sheru_01.wav]: "Dialogue"
            // OR standalone locomotion shorthand: [RUN] / [RUN, target=SHERU, position=(4,0,0)] / [WALK]
            val tokens = splitTopLevel(head, ',').map { it.trim() }.filter { it.isNotEmpty() }
            val params = parseKeyValues(tokens)
            val positional = tokens.filter { !it.contains("=") }
            val firstTok = positional.getOrNull(0)
            val held = cleanPropValue(params["holding"] ?: params["item"] ?: params["prop"])
            val dir = extractDirectionFromParam(params["to"] ?: params["direction"] ?: params["dir"])

            if (firstTok.isNullOrBlank()) {
                diagnostics.add(
                    ScriptDiagnostic(lineNumber, DiagnosticSeverity.ERROR, "Expected character name or command inside brackets.", trimmed)
                )
            } else if (firstTok.uppercase() in STANDALONE_LOCOMOTION_TAGS) {
                val pos = parseVec3(params["position"] ?: params["pos"] ?: params["to"])
                val targetChar = params["target"] ?: params["character"] ?: positional.getOrNull(1) ?: ""
                statements.add(
                    ScriptStatement.CharacterActionCmd(
                        line = lineNumber,
                        raw = trimmed,
                        characterName = targetChar,
                        actionName = firstTok,
                        expressionName = params["expression"],
                        audioFileName = pipeAudio ?: params["audio"],
                        dialogueText = dialogueText,
                        posX = pos?.first,
                        posY = pos?.second,
                        posZ = pos?.third,
                        durationSec = parseDurationSeconds(params["duration"]),
                        startSec = parseDurationSeconds(params["start"]),
                        direction = dir,
                        heldItem = held,
                        attachToPreviousTake = attachCompanion,
                        isSilentActionCue = dialogueText == null && pipeAudio == null && params["audio"] == null
                    )
                )
            } else {
                val pos = parseVec3(params["position"] ?: params["pos"] ?: params["to"])
                statements.add(
                    ScriptStatement.CharacterActionCmd(
                        line = lineNumber,
                        raw = trimmed,
                        characterName = firstTok,
                        actionName = positional.getOrNull(1) ?: params["animation"] ?: params["action"],
                        expressionName = params["expression"],
                        audioFileName = pipeAudio ?: params["audio"],
                        dialogueText = dialogueText,
                        posX = pos?.first,
                        posY = pos?.second,
                        posZ = pos?.third,
                        durationSec = parseDurationSeconds(params["duration"]),
                        startSec = parseDurationSeconds(params["start"]),
                        direction = dir,
                        heldItem = held,
                        reactionBubbleName = params["reaction"] ?: params["bubble"],
                        attachToPreviousTake = attachCompanion,
                        isSilentActionCue = false
                    )
                )
            }
        }
    }

    private fun parseFlexibleActionOrMove(
        isMoveCommand: Boolean,
        positional: List<String>,
        params: Map<String, String>,
        pipeAudio: String?,
        dialogueText: String?,
        attachCompanion: Boolean,
        lineNumber: Int,
        trimmed: String,
        statements: MutableList<ScriptStatement>
    ) {
        val firstPos = positional.getOrNull(0).orEmpty()
        val secondPos = positional.getOrNull(1)
        var charName = params["target"] ?: params["character"] ?: ""
        var animArg: String? = params["animation"] ?: params["action"]
        var pos = parseVec3(params["position"] ?: params["pos"] ?: params["to"])
        var dir: String? = extractDirectionFromParam(params["to"] ?: params["direction"] ?: params["dir"])
        var held = cleanPropValue(params["holding"] ?: params["item"] ?: params["prop"])

        val arrowParts = ARROW_SPLIT_REGEX.split(firstPos).map { it.trim() }.filter { it.isNotEmpty() }
        if (arrowParts.size >= 2) {
            // [ACTION: CHEEKU -> RUN] or [MOVE: CHEEKU -> RIGHT] or [MOVE: CHEEKU -> (3,0,0)]
            if (charName.isBlank()) charName = arrowParts[0]
            val rhs = arrowParts[1]
            val rhsVec = parseVec3(rhs)
            if (rhsVec != null) {
                pos = rhsVec
            } else {
                val rhsDir = extractDirectionFromParam(rhs)
                if (rhsDir != null) {
                    dir = rhsDir
                } else {
                    // RHS could be "RUN" or "RUN RIGHT holding jalebi box"
                    val rhsWords = rhs.split(Regex("\\s+")).filter { it.isNotEmpty() }
                    for (w in rhsWords) {
                        if (animArg == null && AnimationState.fromScriptName(w) != null) animArg = w
                        else if (dir == null && w.uppercase() in DIRECTION_KEYWORDS) dir = w.uppercase()
                    }
                    if (animArg == null) animArg = rhs
                }
            }
            if (held == null) held = extractHeldItemFromPhrase(rhs)
        } else {
            val firstIsAnim = firstPos.isNotBlank() && AnimationState.fromScriptName(firstPos) != null
            if (firstIsAnim) {
                if (animArg == null) animArg = firstPos
                if (charName.isBlank() && !secondPos.isNullOrBlank()) charName = secondPos
            } else if (firstPos.contains(' ')) {
                // Natural phrase inside brackets: [ACTION: CHEEKU RUNS] / [ACTION: CHEEKU RUNS RIGHT holding jalebi box]
                val words = firstPos.split(Regex("\\s+")).filter { it.isNotEmpty() }
                val animWordIdx = words.indexOfFirst { AnimationState.fromScriptName(it) != null }
                if (animWordIdx > 0) {
                    if (charName.isBlank()) charName = words.take(animWordIdx).joinToString("_")
                    if (animArg == null) animArg = words[animWordIdx]
                    val tailPhrase = words.drop(animWordIdx + 1).joinToString(" ")
                    if (dir == null) dir = extractDirectionFromPhrase(tailPhrase.lowercase())
                    if (held == null) held = extractHeldItemFromPhrase(tailPhrase)
                } else {
                    if (charName.isBlank()) charName = firstPos
                }
            } else {
                if (charName.isBlank()) charName = firstPos
                if (!secondPos.isNullOrBlank()) {
                    val secVec = parseVec3(secondPos)
                    val secDir = extractDirectionFromParam(secondPos)
                    when {
                        secVec != null -> pos = secVec
                        secDir != null -> dir = secDir
                        animArg == null -> animArg = secondPos
                    }
                }
            }
        }

        // Check extra positional tokens for directions or animation overrides
        for (tok in positional.drop(1)) {
            if (pos == null) parseVec3(tok)?.let { pos = it }
            if (dir == null) extractDirectionFromParam(tok)?.let { dir = it }
            if (animArg == null && AnimationState.fromScriptName(tok) != null) animArg = tok
            if (held == null) extractHeldItemFromPhrase(tok)?.let { held = it }
        }

        if (isMoveCommand && animArg == null) {
            val speedHint = params["speed"]?.lowercase()
            animArg = if (speedHint == "slow" || speedHint == "walk") "WALK" else "RUN"
        }

        statements.add(
            ScriptStatement.CharacterActionCmd(
                line = lineNumber,
                raw = trimmed,
                characterName = charName,
                actionName = animArg,
                expressionName = params["expression"],
                audioFileName = pipeAudio ?: params["audio"],
                dialogueText = dialogueText,
                posX = pos?.first,
                posY = pos?.second,
                posZ = pos?.third,
                durationSec = parseDurationSeconds(params["duration"]),
                startSec = parseDurationSeconds(params["start"]),
                direction = dir,
                heldItem = held,
                attachToPreviousTake = attachCompanion,
                isSilentActionCue = dialogueText == null && pipeAudio == null && params["audio"] == null
            )
        )
    }

    private fun compileStatements(
        statements: List<ScriptStatement>,
        workingCast: MutableList<CharacterProfile>,
        newlySpawned: MutableList<CharacterProfile>,
        audioAssets: List<AudioAsset>,
        diagnostics: MutableList<ScriptDiagnostic>,
        pauseBufferSec: Float,
        autoSpawnMissing: Boolean
    ): List<TimelineEvent> {
        val events = mutableListOf<TimelineEvent>()
        var cursorSec = 0f
        var eventCounter = 0

        fun nextId(prefix: String): String {
            eventCounter++
            return "${prefix}_${eventCounter}"
        }

        // Per-scene active character collector so unused characters from the 100-character pool are hidden/despawned
        val sceneActiveCharSets = mutableMapOf<Int, LinkedHashSet<String>>()
        val charCurrentPos = mutableMapOf<String, Pair<Float, Float>>()
        workingCast.forEach { charCurrentPos[it.name.lowercase()] = it.x to it.z }

        var lastSceneIdx: Int? = null
        var lastCamIdx: Int? = null
        var lastPendingVfxIdx: Int? = null
        val pendingConcurrentEventIndices = mutableListOf<Int>()
        var lastTakeStartSec = 0f
        var lastTakeDurationSec = 1.6f
        var lastActiveCharacterName: String? = workingCast.firstOrNull()?.name

        fun recordInActiveScene(charName: String) {
            val sceneIdx = lastSceneIdx ?: return
            sceneActiveCharSets.getOrPut(sceneIdx) { linkedSetOf() }.add(charName)
        }

        fun resolveCharacter(name: String): CharacterProfile? {
            val trimmedName = name.trim()
            if (trimmedName.isEmpty()) return null
            CharacterRegistry.matchExisting(trimmedName, workingCast)?.let { return it }
            if (!autoSpawnMissing) return null

            val regEntry = CharacterRegistry.lookup(trimmedName)
            val anchor = CharacterRegistry.nextNonOverlappingAnchor(
                existing = workingCast,
                preferredRig = regEntry?.rigType ?: RigType.HUMANOID_R15
            )
            val (profile, created) = CharacterRegistry.resolveOrCreateProfile(
                rawName = trimmedName,
                existingCast = workingCast,
                anchor = anchor
            )
            if (created) {
                workingCast.add(profile)
                newlySpawned.add(profile)
                charCurrentPos[profile.name.lowercase()] = profile.x to profile.z
            }
            return profile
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

        for ((stmtIndex, stmt) in statements.withIndex()) {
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
                    sceneActiveCharSets[events.lastIndex] = linkedSetOf()
                }

                is ScriptStatement.CharSpawnCmd -> {
                    for (rawName in stmt.characterNames) {
                        val character = resolveCharacter(rawName)
                        if (character == null) {
                            diagnostics.add(
                                ScriptDiagnostic(
                                    stmt.line,
                                    DiagnosticSeverity.ERROR,
                                    "Unknown character '$rawName'. Add this character in the Character Library first.",
                                    stmt.raw
                                )
                            )
                            continue
                        }
                        recordInActiveScene(character.name)
                        if (stmt.posX != null || stmt.posZ != null || stmt.heldItem != null) {
                            val nx = stmt.posX ?: charCurrentPos[character.name.lowercase()]?.first ?: character.x
                            val ny = stmt.posY ?: character.y
                            val nz = stmt.posZ ?: charCurrentPos[character.name.lowercase()]?.second ?: character.z
                            charCurrentPos[character.name.lowercase()] = nx to nz
                            val hasPriorCharEvent = events.any {
                                it.trackType == TrackType.CHARACTER && it.characterName.equals(character.name, ignoreCase = true)
                            }
                            if (cursorSec <= 0.01f && !hasPriorCharEvent) {
                                val castIdx = workingCast.indexOfFirst { it.id == character.id }
                                if (castIdx >= 0) {
                                    workingCast[castIdx] = workingCast[castIdx].copy(x = nx, y = ny, z = nz)
                                }
                                if (stmt.heldItem != null) {
                                    events.add(
                                        TimelineEvent(
                                            id = nextId("char"),
                                            trackType = TrackType.CHARACTER,
                                            label = "${character.name}: Prop",
                                            startTimeSec = 0f,
                                            durationSec = 0.01f,
                                            characterName = character.name,
                                            animation = character.defaultAnimation,
                                            targetX = nx,
                                            targetY = ny,
                                            targetZ = nz,
                                            heldItem = stmt.heldItem,
                                            sourceLine = stmt.line
                                        )
                                    )
                                }
                            } else {
                                val snapStart = (cursorSec - 0.01f).coerceAtLeast(0f)
                                events.add(
                                    TimelineEvent(
                                        id = nextId("char"),
                                        trackType = TrackType.CHARACTER,
                                        label = "${character.name}: Spawn",
                                        startTimeSec = snapStart,
                                        durationSec = 0.01f,
                                        characterName = character.name,
                                        animation = character.defaultAnimation,
                                        targetX = stmt.posX,
                                        targetY = stmt.posY,
                                        targetZ = stmt.posZ,
                                        heldItem = stmt.heldItem,
                                        sourceLine = stmt.line
                                    )
                                )
                            }
                        }
                    }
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
                    val normalizedPresetInput = stmt.presetName.trim().lowercase().replace("_", " ")
                    val movement = stmt.movementName?.let { CameraMovement.fromScriptName(it) }
                        ?: when {
                            preset == CameraPreset.TRACKING_SHOT -> CameraMovement.FOLLOW_CHARACTER
                            preset == CameraPreset.WHIP_PAN -> CameraMovement.WHIP_PAN
                            preset == CameraPreset.DOLLY_ZOOM -> CameraMovement.DOLLY_ZOOM
                            preset == CameraPreset.CRANE_DOWN -> CameraMovement.CRANE_DOWN
                            preset == CameraPreset.DUTCH_TILT -> CameraMovement.DUTCH_TILT
                            normalizedPresetInput.contains("push") -> CameraMovement.SLOW_PUSH_IN
                            else -> CameraMovement.STATIC
                        }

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
                        } else {
                            recordInActiveScene(resolved.name)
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
                    val effectiveCharQuery = stmt.characterName.ifBlank { lastActiveCharacterName.orEmpty() }
                    val character = resolveCharacter(effectiveCharQuery)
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
                    recordInActiveScene(character.name)
                    if (!stmt.attachToPreviousTake) {
                        lastActiveCharacterName = character.name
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

                    val hasSpeechTake = resolvedAudio != null || !stmt.dialogueText.isNullOrBlank()
                    val isSilentBgAction = stmt.isSilentActionCue && !hasSpeechTake

                    // Determine start timestamp: companion actions on same line or "meanwhile" overlap lastTakeStartSec
                    val start = when {
                        stmt.startSec != null -> stmt.startSec
                        stmt.attachToPreviousTake -> lastTakeStartSec
                        else -> cursorSec
                    }

                    // Resolve movement translation coordinates so movement + limb cycle ALWAYS run together!
                    val curPos = charCurrentPos[character.name.lowercase()] ?: (character.x to character.z)
                    var resolvedPosX = stmt.posX
                    var resolvedPosZ = stmt.posZ

                    if (resolvedPosX == null && resolvedPosZ == null) {
                        val dirKey = stmt.direction?.uppercase()
                        if (dirKey != null) {
                            val (dx, dz) = resolveDirectionDestination(curPos.first, curPos.second, dirKey)
                            resolvedPosX = dx
                            resolvedPosZ = dz
                        } else if (isSilentBgAction && (animation == AnimationState.RUN || animation == AnimationState.WALK)) {
                            // Never play a silent [ACTION: CHEEKU -> RUN] frozen in place: translate across the street!
                            val strideDist = if (animation == AnimationState.RUN) 4.6f else 2.4f
                            val dirSign = if (curPos.first <= 0.25f) 1f else -1f
                            resolvedPosX = (curPos.first + dirSign * strideDist).coerceIn(-4.2f, 4.2f)
                            resolvedPosZ = curPos.second
                        }
                    }

                    // If coordinates translate without an explicit animation, auto-bind WALK or RUN
                    val displacement = if (resolvedPosX != null || resolvedPosZ != null) {
                        hypot((resolvedPosX ?: curPos.first) - curPos.first, (resolvedPosZ ?: curPos.second) - curPos.second)
                    } else 0f

                    val takeDuration = when {
                        resolvedAudio != null -> resolvedAudio.effectiveDurationSec
                        stmt.durationSec != null -> stmt.durationSec
                        stmt.attachToPreviousTake -> lastTakeDurationSec
                        stmt.dialogueText != null -> (1.6f + stmt.dialogueText.length * 0.055f).coerceIn(1.8f, 6.5f)
                        displacement > 0.1f -> {
                            val desiredSpeed = if (animation == AnimationState.WALK) 1.35f else 2.75f
                            (displacement / desiredSpeed).coerceIn(1.4f, 3.2f)
                        }
                        animation == AnimationState.JUMP || animation == AnimationState.SNATCH -> 1.15f
                        else -> 1.2f
                    }

                    if (animation == null && displacement > 0.1f) {
                        val avgSpeed = displacement / takeDuration.coerceAtLeast(0.1f)
                        animation = if (avgSpeed > 1.85f) AnimationState.RUN else AnimationState.WALK
                    }

                    if (resolvedPosX != null || resolvedPosZ != null) {
                        charCurrentPos[character.name.lowercase()] = (resolvedPosX ?: curPos.first) to (resolvedPosZ ?: curPos.second)
                    }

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

                    // Lock any pending concurrent silent-character actions queued right before this dialogue take
                    if (hasSpeechTake && pendingConcurrentEventIndices.isNotEmpty()) {
                        for (cIdx in pendingConcurrentEventIndices) {
                            val bgEv = events[cIdx]
                            if (abs(bgEv.startTimeSec - start) <= 0.05f && !bgEv.characterName.equals(character.name, ignoreCase = true)) {
                                events[cIdx] = bgEv.copy(durationSec = takeDuration)
                            }
                        }
                        pendingConcurrentEventIndices.clear()
                    }

                    // Lock preceding [VFX: ...] tag at this take's start timestamp to the take duration
                    lastPendingVfxIdx?.let { vIdx ->
                        val vEv = events[vIdx]
                        if (abs(vEv.startTimeSec - start) <= 0.05f) {
                            events[vIdx] = vEv.copy(
                                durationSec = takeDuration,
                                characterName = vEv.characterName ?: character.name
                            )
                        }
                        lastPendingVfxIdx = null
                    }

                    val finalAnim = animation ?: character.defaultAnimation
                    val propSuffix = stmt.heldItem?.let { " [$it]" } ?: ""
                    events.add(
                        TimelineEvent(
                            id = nextId("char"),
                            trackType = TrackType.CHARACTER,
                            label = "${character.name}: ${finalAnim.displayName}$propSuffix",
                            startTimeSec = start,
                            durationSec = takeDuration,
                            characterName = character.name,
                            animation = finalAnim,
                            expression = expression,
                            targetX = resolvedPosX,
                            targetY = stmt.posY,
                            targetZ = resolvedPosZ,
                            heldItem = stmt.heldItem,
                            reactionBubble = ReactionBubbleType.fromScriptName(stmt.reactionBubbleName),
                            sourceLine = stmt.line
                        )
                    )
                    val addedCharEventIdx = events.lastIndex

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
                        )
                        if (cleanSubtitle.isNotBlank()) {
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
                    }

                    // If a silent background action precedes another character's dialogue without an explicit duration/start,
                    // let it run concurrently with that dialogue so e.g. CHEEKU runs while RAJU shouts!
                    val overlapsUpcomingDialogue = isSilentBgAction &&
                        !stmt.attachToPreviousTake &&
                        stmt.startSec == null &&
                        stmt.durationSec == null &&
                        hasUpcomingOtherCharacterDialogue(statements, stmtIndex, character.name, workingCast)

                    if (overlapsUpcomingDialogue) {
                        pendingConcurrentEventIndices.add(addedCharEventIdx)
                    } else if (!stmt.attachToPreviousTake) {
                        lastTakeStartSec = start
                        lastTakeDurationSec = takeDuration

                        // Advance cursor sequentially by exact audio duration + configurable pause buffer
                        val isExplicitMovement = (resolvedPosX != null || resolvedPosZ != null) &&
                            (finalAnim == AnimationState.WALK || finalAnim == AnimationState.RUN ||
                                finalAnim == AnimationState.JUMP || finalAnim == AnimationState.SNATCH)
                        val shouldAdvance = stmt.dialogueText != null ||
                            stmt.audioFileName != null ||
                            stmt.durationSec != null ||
                            isExplicitMovement
                        if (shouldAdvance && stmt.startSec == null) {
                            cursorSec = start + takeDuration + stepPause
                        }
                    }
                }

                is ScriptStatement.VfxCmd -> {
                    val vfx = VfxType.fromScriptName(stmt.vfxName)
                    if (vfx == null) {
                        diagnostics.add(
                            ScriptDiagnostic(
                                stmt.line,
                                DiagnosticSeverity.WARNING,
                                "Unknown VFX '${stmt.vfxName}'. Supported: DUST, SWEAT, SPEED_LINES, SPARKS.",
                                stmt.raw
                            )
                        )
                        continue
                    }
                    val targetChar = stmt.targetName?.let { resolveCharacter(it)?.name ?: it }
                        ?: lastActiveCharacterName
                    if (targetChar != null) recordInActiveScene(targetChar)
                    val start = stmt.startSec ?: if (stmt.attachToPreviousTake) lastTakeStartSec else cursorSec
                    val dur = stmt.durationSec ?: if (stmt.attachToPreviousTake) lastTakeDurationSec else 1.8f
                    events.add(
                        TimelineEvent(
                            id = nextId("vfx"),
                            trackType = TrackType.VFX,
                            label = if (targetChar != null) "VFX: ${vfx.displayName} ($targetChar)" else "VFX: ${vfx.displayName}",
                            startTimeSec = start,
                            durationSec = dur,
                            characterName = targetChar,
                            vfxType = vfx,
                            sourceLine = stmt.line
                        )
                    )
                    lastPendingVfxIdx = if (!stmt.attachToPreviousTake && stmt.durationSec == null) events.lastIndex else null
                }

                is ScriptStatement.ReactionCmd -> {
                    val bubble = ReactionBubbleType.fromScriptName(stmt.reactionName)
                    if (bubble == null) {
                        diagnostics.add(
                            ScriptDiagnostic(
                                stmt.line,
                                DiagnosticSeverity.WARNING,
                                "Unknown reaction bubble '${stmt.reactionName}'. Supported: !, ?, !!, NONE.",
                                stmt.raw
                            )
                        )
                        continue
                    }
                    val targetChar = stmt.targetName?.let { resolveCharacter(it)?.name ?: it }
                        ?: lastActiveCharacterName
                    if (targetChar != null) recordInActiveScene(targetChar)
                    val start = stmt.startSec ?: if (stmt.attachToPreviousTake) lastTakeStartSec else cursorSec
                    val dur = stmt.durationSec ?: if (stmt.attachToPreviousTake) lastTakeDurationSec else 1.5f
                    events.add(
                        TimelineEvent(
                            id = nextId("vfx"),
                            trackType = TrackType.VFX,
                            label = if (targetChar != null) "Reaction ${bubble.symbol} ($targetChar)" else "Reaction ${bubble.symbol}",
                            startTimeSec = start,
                            durationSec = dur,
                            characterName = targetChar,
                            reactionBubble = bubble,
                            sourceLine = stmt.line
                        )
                    )
                    lastPendingVfxIdx = if (!stmt.attachToPreviousTake && stmt.durationSec == null) events.lastIndex else null
                }

                is ScriptStatement.SfxCmd -> {
                    val start = stmt.startSec ?: if (stmt.attachToPreviousTake) lastTakeStartSec else cursorSec
                    val asset = resolveAudio(stmt.audioFileName)
                    val proceduralPreset = if (asset == null) ProceduralSfxEngine.resolvePreset(stmt.audioFileName) else null
                    if (asset == null && proceduralPreset == null) {
                        diagnostics.add(
                            ScriptDiagnostic(
                                stmt.line,
                                DiagnosticSeverity.WARNING,
                                "Missing SFX file '${stmt.audioFileName}' — add it in the Audio Library or use a built-in SFX tag (WHOOSH, TRAIN_HORN, GASP, THUD).",
                                stmt.raw
                            )
                        )
                    }
                    val dur = asset?.effectiveDurationSec ?: proceduralPreset?.defaultDurationSec ?: 1.0f
                    events.add(
                        TimelineEvent(
                            id = nextId("sfx"),
                            trackType = TrackType.SFX,
                            label = asset?.fileName ?: proceduralPreset?.displayName ?: stmt.audioFileName,
                            startTimeSec = start,
                            durationSec = dur,
                            audioFileName = asset?.fileName ?: stmt.audioFileName,
                            sfxPreset = proceduralPreset?.name,
                            volume = stmt.volume ?: asset?.volume ?: proceduralPreset?.defaultVolume ?: 0.9f,
                            sourceLine = stmt.line
                        )
                    )
                    // Standalone SFX nudges cursor slightly; companion SFX on a dialogue/action line overlaps cleanly
                    if (stmt.startSec == null && !stmt.attachToPreviousTake) {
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

        // Attach collected per-scene active character sets onto each TrackType.SCENE event
        for ((sceneIdx, activeChars) in sceneActiveCharSets) {
            if (sceneIdx in events.indices && activeChars.isNotEmpty()) {
                events[sceneIdx] = events[sceneIdx].copy(sceneCharacters = activeChars.toList())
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

    private fun hasUpcomingOtherCharacterDialogue(
        statements: List<ScriptStatement>,
        currentIndex: Int,
        actorName: String,
        cast: List<CharacterProfile>
    ): Boolean {
        for (i in (currentIndex + 1) until minOf(statements.size, currentIndex + 5)) {
            when (val next = statements[i]) {
                is ScriptStatement.SceneCmd,
                is ScriptStatement.WaitCmd,
                is ScriptStatement.TransitionCmd -> return false
                is ScriptStatement.CharacterActionCmd -> {
                    val hasSpeech = !next.dialogueText.isNullOrBlank() || !next.audioFileName.isNullOrBlank()
                    if (hasSpeech) {
                        val nextResolved = CharacterRegistry.matchExisting(next.characterName, cast)?.name ?: next.characterName
                        return !nextResolved.equals(actorName, ignoreCase = true)
                    }
                }
                else -> Unit
            }
        }
        return false
    }

    private fun resolveDirectionDestination(curX: Float, curZ: Float, dirKey: String): Pair<Float, Float> {
        return when (dirKey) {
            "RIGHT", "STAGE_RIGHT" -> maxOf(curX + 4.4f, 3.2f).coerceAtMost(4.8f) to curZ
            "LEFT", "STAGE_LEFT" -> minOf(curX - 4.4f, -3.2f).coerceAtLeast(-4.8f) to curZ
            "CENTER", "CENTRE" -> 0f to 0.35f
            "FORWARD" -> curX to (curZ + 2.4f).coerceAtMost(3.4f)
            "BACK", "AWAY" -> curX to (curZ - 2.8f).coerceAtLeast(-3.6f)
            "ACROSS" -> {
                val targetX = if (curX <= 0f) maxOf(curX + 5.2f, 3.4f) else minOf(curX - 5.2f, -3.4f)
                targetX.coerceIn(-4.8f, 4.8f) to curZ
            }
            else -> (curX + 4.0f).coerceIn(-4.5f, 4.5f) to curZ
        }
    }

    private fun extractDirectionFromParam(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val upper = raw.trim().uppercase().replace("-", "_").replace(" ", "_")
        return if (upper in DIRECTION_KEYWORDS) upper else null
    }

    private fun extractDirectionFromPhrase(lower: String): String? {
        return when {
            Regex("""\b(to the right|towards? right|right)\b""").containsMatchIn(lower) -> "RIGHT"
            Regex("""\b(to the left|towards? left|left)\b""").containsMatchIn(lower) -> "LEFT"
            Regex("""\b(across|street|road|crosses)\b""").containsMatchIn(lower) -> "ACROSS"
            Regex("""\b(center|centre|middle)\b""").containsMatchIn(lower) -> "CENTER"
            Regex("""\b(forward|ahead)\b""").containsMatchIn(lower) -> "FORWARD"
            Regex("""\b(away|back)\b""").containsMatchIn(lower) -> "AWAY"
            else -> null
        }
    }

    private fun extractHeldItemFromPhrase(text: String): String? {
        val m = HOLDING_PHRASE_REGEX.find(text) ?: return null
        return cleanPropValue(m.groupValues[1])
    }

    private fun cleanPropValue(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim().trim('"', '\'', '\u201C', '\u201D', '\u201E').trim()
        if (cleaned.equals("none", ignoreCase = true) || cleaned.equals("nothing", ignoreCase = true)) return null
        return cleaned.ifBlank { null }
    }

    private fun inferExpressionFromAnimation(anim: AnimationState?): FacialExpression? {
        return when (anim) {
            AnimationState.HAPPY, AnimationState.WAVING, AnimationState.CELEBRATE, AnimationState.JUMP -> FacialExpression.HAPPY
            AnimationState.ANGRY -> FacialExpression.ANGRY
            AnimationState.SAD -> FacialExpression.SAD
            AnimationState.SHOCKED -> FacialExpression.SHOCKED
            AnimationState.CONFUSED, AnimationState.THINKING -> FacialExpression.CONFUSED
            AnimationState.CONFIDENT, AnimationState.SNATCH -> FacialExpression.CONFIDENT
            else -> null
        }
    }

    private fun isQuoteChar(c: Char): Boolean =
        c == '"' || c == '\u201C' || c == '\u201D' || c == '\u201E'

    private fun isOpeningQuoteChar(c: Char): Boolean =
        c == '"' || c == '\u201C' || c == '\u201E' || c == '\u201D'

    private fun isClosingQuoteChar(c: Char): Boolean =
        c == '"' || c == '\u201D'

    private fun findMatchingBracket(line: String): Int {
        var inQuotes = false
        var depth = 0
        var escaped = false
        for (i in line.indices) {
            val c = line[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (inQuotes && c == '\\') {
                escaped = true
                continue
            }
            if (isQuoteChar(c)) {
                inQuotes = !inQuotes
                continue
            }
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
        if (remainder.isEmpty() || remainder.startsWith("//")) return null
        val afterColon = if (remainder.startsWith(":")) remainder.substring(1).trim() else remainder
        if (afterColon.isEmpty() || afterColon.startsWith("//")) return null
        if (!isOpeningQuoteChar(afterColon[0])) {
            diagnostics.add(
                ScriptDiagnostic(lineNumber, DiagnosticSeverity.ERROR, "Dialogue text after ']:' must be enclosed in double quotes.", rawLine)
            )
            return null
        }

        val sb = StringBuilder(afterColon.length)
        var escaped = false
        var closingIdx = -1
        for (i in 1 until afterColon.length) {
            val c = afterColon[i]
            if (escaped) {
                when (c) {
                    '"', '\u201C', '\u201D', '\\' -> sb.append(c)
                    else -> {
                        sb.append('\\')
                        sb.append(c)
                    }
                }
                escaped = false
                continue
            }
            if (c == '\\') {
                escaped = true
                continue
            }
            if (isClosingQuoteChar(c)) {
                closingIdx = i
                break
            }
            sb.append(c)
        }

        if (closingIdx < 0) {
            if (escaped) sb.append('\\')
            diagnostics.add(
                ScriptDiagnostic(lineNumber, DiagnosticSeverity.ERROR, "Missing closing quotation mark (\") in dialogue line.", rawLine)
            )
            return sb.toString()
        }

        val trailing = afterColon.substring(closingIdx + 1).trim()
        if (trailing.isNotEmpty() && !trailing.startsWith("//")) {
            diagnostics.add(
                ScriptDiagnostic(
                    lineNumber,
                    DiagnosticSeverity.ERROR,
                    "Unexpected text after closing quotation mark in dialogue line (use '//' for inline comments).",
                    rawLine
                )
            )
        }
        return sb.toString()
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
        var inQuotes = false
        for (i in head.indices) {
            val c = head[i]
            if (isQuoteChar(c)) inQuotes = !inQuotes
            else if (!inQuotes) {
                if (c == '(') parenDepth++
                else if (c == ')') parenDepth--
                else if (c == ':' && parenDepth == 0) {
                    val prefix = head.substring(0, i).trim()
                    if (!prefix.contains(',') && !prefix.contains(' ')) return i
                }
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
                isQuoteChar(c) -> {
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
            if (eq > 0 && (eq + 1 >= token.length || token[eq + 1] != '>')) {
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
