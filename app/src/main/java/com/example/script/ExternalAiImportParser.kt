package com.example.script

import com.example.data.CharacterRegistry
import com.example.data.CharacterTextMatcher
import com.example.model.AiImportFocus
import com.example.model.AiImportPreview
import com.example.model.AnimationState
import com.example.model.CameraMovement
import com.example.model.CameraPreset
import com.example.model.CharacterProfile
import com.example.model.EnvironmentPreset
import com.example.model.FacialExpression
import com.example.model.LightingPreset
import com.example.model.ParsedCharacterCandidate
import com.example.model.ParsedDialogueLine
import com.example.model.ParsedSceneBeat
import com.example.model.ReactionBubbleType
import com.example.model.TransitionType
import com.example.model.VfxType
import java.util.UUID

/**
 * 100% offline parser that converts structured text copied from external AI
 * (Gemini / Claude / ChatGPT) into previewable Characters, Scenes, Actions,
 * Camera moves, Dialogue lines, and a clean editable Story Studio script.
 *
 * Supported formats (can even be mixed together):
 * - Markdown headings: `## CHARACTERS`, `## SCENES`, `## ACTIONS`, `## DIALOGUE`
 * - Character descriptions (`Name:`, `Visual style:`, `Personality:`, `Voice style:`, `Keywords:`)
 * - Timed dialogue (`[00:00 - 00:03] SHERU: "Hello!"` or `0.0s-2.5s | RAJU: Hi`)
 * - Plain dialogue (`SHERU: Where are we going?`)
 * - Native Story Studio tags (`[SCENE: ...]`, `[CAM: ...]`, `[ACTION: ...]`, `[SHERU, talk]: "..."`)
 */
object ExternalAiImportParser {

    private enum class SectionKind {
        AUTO, CHARACTERS, SCENES, DIALOGUE
    }

    private val SECTION_HEADER_REGEX = Regex("""^(?:#{1,4}\s*|\*{2}\s*|\[)?([A-Za-z &/_-]{3,32})(?:\s*\*{2}|\]|:)?\s*$""")
    private val TIMED_BRACKET_DIALOGUE_REGEX = Regex(
        """^\[?\s*(\d{1,2}:\d{2}(?:\.\d+)?|\d+(?:\.\d+)?s?)\s*(?:-|–|—|to)\s*(\d{1,2}:\d{2}(?:\.\d+)?|\d+(?:\.\d+)?s?)\s*\]?\s*\|?\s*([\p{L}\p{M}\p{N}_\- ]{1,28}?)(?:\s*\(([^)]+)\))?\s*[:|]\s*(.+)$""",
        RegexOption.IGNORE_CASE
    )
    private val SINGLE_TIME_DIALOGUE_REGEX = Regex(
        """^\[?\s*(\d{1,2}:\d{2}(?:\.\d+)?|\d+(?:\.\d+)?s)\s*\]?\s*\|?\s*([\p{L}\p{M}\p{N}_\- ]{1,28}?)(?:\s*\(([^)]+)\))?\s*[:|]\s*(.+)$""",
        RegexOption.IGNORE_CASE
    )
    private val PLAIN_DIALOGUE_REGEX = Regex(
        """^([\p{L}\p{M}\p{N}_\- ]{1,28}?)(?:\s*\(([^)]+)\))?\s*:\s*(.+)$"""
    )
    private val BRACKET_DIALOGUE_REGEX = Regex("""^\[([^\]]+)\]\s*:?\s*["\u201C\u201E](.+)["\u201D]\s*(?://.*)?$""")

    /**
     * Compact copyable prompt template so users can ask external AI (Gemini/Claude/ChatGPT)
     * to output structured story data that parses cleanly with near-100% accuracy.
     */
    const val AI_PROMPT_TEMPLATE = """Write a short 3D animated story using this exact structure:

## CHARACTERS
- Name: Raju
  Visual style: Energetic young boy, blue jacket, backpack, short dark hair
  Personality: Curious, funny, cheerful
  Voice style: Fast bright male voice
  Keywords: student, sidekick, teen

- Name: Maya
  Visual style: Smart girl, purple top, glasses, bob hair
  Personality: Calm, clever, confident
  Voice style: Warm clear female voice
  Keywords: inventor, friend

## SCENES
(Available scenes include: Town Square, Modern City, Village, Train Station, Busy Bazaar, School, Classroom, Office, Hospital Ward, Courtroom, Bank Vault, Shopping Mall, Cafe & Bakery, TV News Studio, Science Lab, Library, Cozy Bedroom, Modern Kitchen, Park Fountain, Forest Campfire, Mountain Waterfall, Beach Pier, Desert Ruins, Village Farm, Highway Bridge, Cyberpunk Alley, Medieval Castle, Spaceship Bridge)
Scene 1: Town Square, Sunset
Camera: Wide Establishing, Slow Push-In
Action: Raju runs in excited holding a glowing map
SFX: WHOOSH
VFX: SPARKLE

Scene 2: Spaceship Bridge, Night
Camera: Medium Close-up, Left-to-Right Pan, target=Maya
Action: Maya thinks carefully and points forward
[EMOTE: THINK] [PROP: TABLE]

## DIALOGUE
(Optional tags: [EMOTION: Cheerful | Dramatic | Whispered | Angry | Scared | Emotional], <laugh>, <sigh>, <gasp>, <short pause>)
[00:00 - 00:03] RAJU (excited): "Maya! I found the secret clue! <laugh>"
[00:03 - 00:06] MAYA (thinking): "[EMOTION: Dramatic] Wait a second... <short pause> let me see that map."
[00:06 - 00:09] RAJU (happy): "This is going to be epic!"
"""

    fun parse(
        rawText: String,
        existingCharacters: List<CharacterProfile>,
        focus: AiImportFocus = AiImportFocus.FULL_SCRIPT
    ): AiImportPreview {
        val normalized = rawText.replace("\r\n", "\n").trim()
        if (normalized.isEmpty()) {
            return AiImportPreview(rawInput = "")
        }

        val warnings = mutableListOf<String>()
        val detectedSections = mutableListOf<String>()
        val characterBlocks = mutableListOf<String>()
        val sceneLines = mutableListOf<String>()
        val dialogueLinesRaw = mutableListOf<String>()

        var section = when (focus) {
            AiImportFocus.CHARACTER_ONLY -> SectionKind.CHARACTERS
            AiImportFocus.DIALOGUE_ONLY -> SectionKind.DIALOGUE
            AiImportFocus.SCENE_ONLY -> SectionKind.SCENES
            AiImportFocus.FULL_SCRIPT -> SectionKind.AUTO
        }

        val currentCharBlock = mutableListOf<String>()
        fun flushCharBlock() {
            val joined = currentCharBlock.joinToString("\n").trim()
            if (joined.isNotEmpty()) {
                characterBlocks += joined
                currentCharBlock.clear()
            }
        }

        for (rawLine in normalized.lines()) {
            val trimmed = rawLine.trim()
                .replace(Regex("""^\*\*([^*]+)\*\*\s*:"""), "$1:")
                .trim()
            if (trimmed.isEmpty()) {
                if (section == SectionKind.CHARACTERS) flushCharBlock()
                continue
            }
            if (trimmed == "---" || trimmed == "***") {
                if (section == SectionKind.CHARACTERS) flushCharBlock()
                continue
            }

            // Detect screenplay sluglines like "INT. CLASSROOM - DAY" or "EXT. PARK - SUNSET"
            if (Regex("""^(?:INT|EXT|INT/EXT|EXT/INT)\.\s+""", RegexOption.IGNORE_CASE).containsMatchIn(trimmed)) {
                flushCharBlock()
                sceneLines += "Scene: " + trimmed.replace(Regex("""^(?:INT|EXT|INT/EXT|EXT/INT)\.\s+""", RegexOption.IGNORE_CASE), "")
                    .replace(" - ", ", ")
                    .replace("–", ",")
                continue
            }

            // Detect markdown / plain section headers when in FULL_SCRIPT mode
            if (focus == AiImportFocus.FULL_SCRIPT) {
                val detected = detectSectionHeader(trimmed)
                if (detected != null) {
                    flushCharBlock()
                    section = detected
                    detectedSections += detected.name.lowercase().replaceFirstChar { it.uppercase() }
                    continue
                }
            }

            when (section) {
                SectionKind.CHARACTERS -> {
                    val lower = trimmed.lowercase()
                    val isNewCharStart = (trimmed.startsWith("- name:", ignoreCase = true) ||
                        trimmed.startsWith("* name:", ignoreCase = true) ||
                        trimmed.startsWith("name:", ignoreCase = true) ||
                        trimmed.startsWith("character:", ignoreCase = true) ||
                        Regex("""^\d+[.)]\s*(?:name:|\*\*)""").containsMatchIn(lower)) &&
                        currentCharBlock.isNotEmpty()
                    if (isNewCharStart) flushCharBlock()
                    currentCharBlock += trimmed
                }
                SectionKind.SCENES -> {
                    sceneLines += trimmed
                }
                SectionKind.DIALOGUE -> {
                    dialogueLinesRaw += trimmed
                }
                SectionKind.AUTO -> {
                    when {
                        isCharacterAttributeLine(trimmed) -> {
                            currentCharBlock += trimmed
                        }
                        isSceneOrActionLine(trimmed) -> {
                            flushCharBlock()
                            sceneLines += trimmed
                        }
                        else -> {
                            flushCharBlock()
                            dialogueLinesRaw += trimmed
                        }
                    }
                }
            }
        }
        flushCharBlock()

        // Parse Characters & match against existing + 100+ catalog
        val parsedCandidates = characterBlocks
            .mapIndexedNotNull { idx, block -> CharacterTextMatcher.parseCharacterBlock(block, "ai_char_$idx") }
            .toMutableList()

        // Parse Scenes, Actions, Cameras, VFX, SFX
        val sceneBeats = mutableListOf<ParsedSceneBeat>()
        var lastEnv: EnvironmentPreset? = null
        for ((idx, line) in sceneLines.withIndex()) {
            val parsed = parseSceneOrActionLine(line, idx, existingCharacters, lastEnv)
            if (parsed != null) {
                if (parsed.environment != null) lastEnv = parsed.environment
                sceneBeats += parsed
            }
        }

        // Parse Dialogue lines
        val dialogueLines = mutableListOf<ParsedDialogueLine>()
        for ((idx, line) in dialogueLinesRaw.withIndex()) {
            // Even inside dialogue/auto sections, capture inline [SCENE], [CAM], [ACTION] tags!
            if (isSceneOrActionLine(line) && !line.contains('"')) {
                val beat = parseSceneOrActionLine(line, sceneBeats.size + idx, existingCharacters, lastEnv)
                if (beat != null) {
                    if (beat.environment != null) lastEnv = beat.environment
                    sceneBeats += beat
                    continue
                }
            }
            val parsedDlg = parseDialogueLine(line, idx)
            if (parsedDlg != null) {
                dialogueLines += parsedDlg
            }
        }

        // Auto-discover speakers mentioned in dialogue who weren't listed in ## CHARACTERS
        val knownCandKeys = parsedCandidates.map { CharacterRegistry.normalizeKey(it.rawName) }.toMutableSet()
        for (dlg in dialogueLines) {
            val spKey = CharacterRegistry.normalizeKey(dlg.speakerName)
            if (spKey.isNotEmpty() && spKey !in knownCandKeys) {
                val existing = CharacterRegistry.matchExisting(dlg.speakerName, existingCharacters)
                if (existing == null) {
                    knownCandKeys += spKey
                    parsedCandidates += ParsedCharacterCandidate(
                        id = "dlg_char_${UUID.randomUUID().toString().take(8)}",
                        rawName = dlg.speakerName,
                        personality = dlg.expression?.displayName ?: "",
                        voiceStyle = dlg.voiceNote.orEmpty(),
                        rawText = dlg.speakerName
                    )
                }
            }
        }

        // Build match results with spaced spawn anchors
        val anchors = CharacterRegistry.computeSpawnAnchors(parsedCandidates.size.coerceAtLeast(1))
        val characterMatches = parsedCandidates.mapIndexed { idx, cand ->
            val anchor = anchors[idx % anchors.size]
            CharacterTextMatcher.matchCandidate(cand, existingCharacters, anchor)
        }

        // Generate clean editable Story Studio script text
        val generatedScript = buildStoryStudioScript(sceneBeats, dialogueLines, characterMatches)

        if (characterMatches.isEmpty() && sceneBeats.isEmpty() && dialogueLines.isEmpty()) {
            warnings += "No structured characters, scenes, or dialogue lines were detected. Try using 'Copy Prompt' for an example format."
        }

        val finalSections = detectedSections.ifEmpty {
            buildList {
                if (characterMatches.isNotEmpty()) add("Characters")
                if (sceneBeats.isNotEmpty()) add("Scenes & Actions")
                if (dialogueLines.isNotEmpty()) add("Dialogue")
            }
        }

        return AiImportPreview(
            rawInput = normalized,
            detectedSections = finalSections,
            characterMatches = characterMatches,
            sceneBeats = sceneBeats,
            dialogueLines = dialogueLines,
            generatedScriptText = generatedScript,
            warnings = warnings
        )
    }

    private fun detectSectionHeader(line: String): SectionKind? {
        val isMarkdownOrBracket = line.startsWith("#") || line.startsWith("[") ||
            (line.startsWith("**") && line.endsWith("**")) ||
            line.endsWith(":") && !line.contains(' ')
        if (!isMarkdownOrBracket && line.length > 26) return null

        val cleaned = line.trim().lowercase()
            .removePrefix("#").removePrefix("#").removePrefix("#").removePrefix("#")
            .removePrefix("[").removeSuffix("]")
            .removePrefix("**").removeSuffix("**")
            .removeSuffix(":")
            .trim()
        if (cleaned.isEmpty() || cleaned.contains('"')) return null

        return when {
            cleaned in setOf("character", "characters", "cast", "actors", "character descriptions", "character list") ->
                SectionKind.CHARACTERS
            cleaned in setOf("scene", "scenes", "scene breakdown", "beats", "actions", "camera", "storyboard", "shots", "directions") ->
                SectionKind.SCENES
            cleaned in setOf("dialogue", "dialogues", "script", "voice", "voice script", "lines", "narration", "conversation") ->
                SectionKind.DIALOGUE
            else -> {
                val m = SECTION_HEADER_REGEX.matchEntire(line) ?: return null
                val h = m.groupValues[1].trim().lowercase()
                when {
                    h.contains("character") || h == "cast" -> SectionKind.CHARACTERS
                    h.contains("scene") || h.contains("action") || h.contains("beat") -> SectionKind.SCENES
                    h.contains("dialogue") || h.contains("voice script") -> SectionKind.DIALOGUE
                    else -> null
                }
            }
        }
    }

    private fun isCharacterAttributeLine(line: String): Boolean {
        val l = line.lowercase().removePrefix("-").removePrefix("*").trim()
        return l.startsWith("name:") || l.startsWith("visual style:") || l.startsWith("appearance:") ||
            l.startsWith("personality:") || l.startsWith("voice style:") || l.startsWith("keywords:")
    }

    private fun isSceneOrActionLine(line: String): Boolean {
        val u = line.trim().uppercase()
        return u.startsWith("[SCENE") || u.startsWith("[CAM") || u.startsWith("[ACTION") ||
            u.startsWith("[MOVE") || u.startsWith("[VFX") || u.startsWith("[SFX") ||
            u.startsWith("[REACTION") || u.startsWith("[TRANSITION") || u.startsWith("[WAIT") ||
            u.startsWith("SCENE ") || u.startsWith("SCENE:") ||
            u.startsWith("LOCATION:") || u.startsWith("CAMERA:") || u.startsWith("CAM:") ||
            u.startsWith("ACTION:") || u.startsWith("BEAT ") || u.startsWith("BEAT:") ||
            u.startsWith("SFX:") || u.startsWith("VFX:") || u.startsWith("TRANSITION:")
    }

    private fun parseSceneOrActionLine(
        rawLine: String,
        idx: Int,
        existingCharacters: List<CharacterProfile>,
        lastEnv: EnvironmentPreset?
    ): ParsedSceneBeat? {
        val line = rawLine.trim().removePrefix("-").removePrefix("*").trim()
        if (line.isEmpty()) return null
        val lower = line.lowercase()

        // Strip leading key like "Scene 1:", "Camera:", "Action:", "Beat 2:"
        val strippedKey = when {
            lower.startsWith("scene") -> line.substringAfter(':').trim()
            lower.startsWith("location:") -> line.substringAfter(':').trim()
            lower.startsWith("camera:") || lower.startsWith("cam:") -> line.substringAfter(':').trim()
            lower.startsWith("action:") -> line.substringAfter(':').trim()
            lower.startsWith("beat") -> line.substringAfter(':').trim()
            lower.startsWith("sfx:") -> line.substringAfter(':').trim()
            lower.startsWith("vfx:") -> line.substringAfter(':').trim()
            lower.startsWith("transition:") -> line.substringAfter(':').trim()
            line.startsWith("[") && line.endsWith("]") -> line.removePrefix("[").removeSuffix("]").substringAfter(':').trim()
            else -> line
        }

        val id = "beat_${idx}_${UUID.randomUUID().toString().take(6)}"

        // Explicit SFX line
        if (lower.startsWith("sfx:") || lower.startsWith("[sfx:")) {
            return ParsedSceneBeat(id = id, sfxHint = strippedKey.ifBlank { "WHOOSH" })
        }
        // Explicit VFX line
        if (lower.startsWith("vfx:") || lower.startsWith("[vfx:")) {
            val vfx = VfxType.fromScriptName(strippedKey.substringBefore(',').trim())
            val reaction = ReactionBubbleType.fromScriptName(strippedKey.substringBefore(',').trim())
            return ParsedSceneBeat(id = id, vfxType = vfx, reactionBubble = reaction)
        }
        // Explicit Transition line
        if (lower.startsWith("transition:") || lower.startsWith("[transition:")) {
            val trans = when {
                strippedKey.contains("dip", ignoreCase = true) || strippedKey.contains("black", ignoreCase = true) -> TransitionType.DIP_BLACK
                strippedKey.contains("cut", ignoreCase = true) -> TransitionType.CUT
                else -> TransitionType.FADE
            }
            return ParsedSceneBeat(id = id, transitionType = trans, durationSec = extractDuration(strippedKey) ?: 0.6f)
        }
        // Explicit Camera line
        if (lower.startsWith("camera:") || lower.startsWith("cam:") || lower.startsWith("[cam:") || lower.startsWith("[camera:")) {
            val parts = strippedKey.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            val preset = parts.firstNotNullOfOrNull { CameraPreset.fromScriptName(it) }
                ?: inferCameraPresetFromText(lower)
                ?: CameraPreset.WIDE
            val move = parts.firstNotNullOfOrNull { CameraMovement.fromScriptName(it) }
                ?: inferCameraMovementFromText(lower)
            val target = parts.firstOrNull { it.startsWith("target=", ignoreCase = true) }
                ?.substringAfter('=')
                ?.trim()
                ?.takeIf { it.isNotBlank() }
            return ParsedSceneBeat(
                id = id,
                cameraPreset = preset,
                cameraMovement = move,
                cameraTarget = target,
                durationSec = extractDuration(strippedKey)
            )
        }
        // Scene / Location line
        if (lower.startsWith("scene") || lower.startsWith("location:") || lower.startsWith("[scene:")) {
            val parts = strippedKey.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            val env = parts.firstNotNullOfOrNull { EnvironmentPreset.fromScriptName(it) }
                ?: inferEnvironmentFromText(strippedKey)
                ?: lastEnv
                ?: EnvironmentPreset.TOWN_SQUARE
            val light = parts.firstNotNullOfOrNull { LightingPreset.fromScriptName(it) }
                ?: inferLightingFromText(strippedKey)
                ?: env.defaultLighting
            return ParsedSceneBeat(
                id = id,
                environment = env,
                lighting = light,
                rawLocation = strippedKey
            )
        }

        // Action / Beat line
        val detectedChar = detectCharacterNameInAction(strippedKey, existingCharacters)
        val anim = inferAnimationFromText(strippedKey)
        val expr = inferExpressionFromText(strippedKey)
        val dir = when {
            lower.contains("right") -> "RIGHT"
            lower.contains("left") -> "LEFT"
            lower.contains("across") -> "ACROSS"
            lower.contains("forward") || lower.contains("camera") -> "FORWARD"
            else -> null
        }
        val camPreset = inferCameraPresetFromText(strippedKey)
        val camMove = inferCameraMovementFromText(strippedKey)

        return ParsedSceneBeat(
            id = id,
            actionText = strippedKey,
            characterName = detectedChar,
            animation = anim,
            expression = expr,
            direction = dir,
            cameraPreset = camPreset,
            cameraMovement = camMove,
            durationSec = extractDuration(strippedKey) ?: 2.4f
        )
    }

    private fun parseDialogueLine(rawLine: String, idx: Int): ParsedDialogueLine? {
        val line = rawLine.trim().removePrefix("-").removePrefix("*").trim()
        if (line.isEmpty() || line.startsWith("#") || line.startsWith("//")) return null

        val id = "dlg_${idx}_${UUID.randomUUID().toString().take(6)}"

        // 1. Timed range dialogue: [00:00 - 00:03] RAJU (excited): "Hello!"
        TIMED_BRACKET_DIALOGUE_REGEX.matchEntire(line)?.let { m ->
            val start = parseTimestampSec(m.groupValues[1])
            val end = parseTimestampSec(m.groupValues[2])
            val speaker = CharacterRegistry.toCanonicalScriptName(m.groupValues[3])
            val note = m.groupValues[4].trim().takeIf { it.isNotEmpty() }
            val (cleanText, audioHint) = extractTextAndAudioHint(m.groupValues[5])
            if (cleanText.isNotBlank()) {
                return ParsedDialogueLine(
                    id = id,
                    speakerName = speaker,
                    text = cleanText,
                    startTimeSec = start,
                    endTimeSec = end,
                    durationSec = if (start != null && end != null && end > start) end - start else null,
                    animation = note?.let { AnimationState.fromScriptName(it) ?: inferAnimationFromText(it) },
                    expression = note?.let { FacialExpression.fromScriptName(it) ?: inferExpressionFromText(it) },
                    audioFileHint = audioHint,
                    voiceNote = note
                )
            }
        }

        // 2. Single timestamp dialogue: [00:04] MAYA: Wait!
        SINGLE_TIME_DIALOGUE_REGEX.matchEntire(line)?.let { m ->
            val start = parseTimestampSec(m.groupValues[1])
            val speaker = CharacterRegistry.toCanonicalScriptName(m.groupValues[2])
            val note = m.groupValues[3].trim().takeIf { it.isNotEmpty() }
            val (cleanText, audioHint) = extractTextAndAudioHint(m.groupValues[4])
            if (cleanText.isNotBlank()) {
                return ParsedDialogueLine(
                    id = id,
                    speakerName = speaker,
                    text = cleanText,
                    startTimeSec = start,
                    animation = note?.let { AnimationState.fromScriptName(it) ?: inferAnimationFromText(it) },
                    expression = note?.let { FacialExpression.fromScriptName(it) ?: inferExpressionFromText(it) },
                    audioFileHint = audioHint,
                    voiceNote = note
                )
            }
        }

        // 3. Native Story Studio bracketed dialogue: [SHERU, talk | audio: s1.wav]: "Hey!"
        BRACKET_DIALOGUE_REGEX.matchEntire(line)?.let { m ->
            val inside = m.groupValues[1]
            val pipeParts = inside.split('|')
            val headTokens = pipeParts[0].split(',').map { it.trim() }.filter { it.isNotEmpty() }
            val speaker = CharacterRegistry.toCanonicalScriptName(headTokens.firstOrNull() ?: "ACTOR")
            val anim = headTokens.getOrNull(1)?.let { AnimationState.fromScriptName(it) }
            val audioHint = pipeParts.drop(1)
                .map { it.trim() }
                .firstOrNull { it.startsWith("audio:", ignoreCase = true) || it.startsWith("voice:", ignoreCase = true) }
                ?.substringAfter(':')
                ?.trim()
                ?.takeIf { it.isNotBlank() }
            val text = m.groupValues[2].trim()
            if (text.isNotBlank()) {
                return ParsedDialogueLine(
                    id = id,
                    speakerName = speaker,
                    text = text,
                    animation = anim,
                    audioFileHint = audioHint
                )
            }
        }

        // 4. Plain dialogue: RAJU (happy): Let's go!
        PLAIN_DIALOGUE_REGEX.matchEntire(line)?.let { m ->
            val rawSpeaker = m.groupValues[1].trim()
            if (rawSpeaker.lowercase() in setOf("name", "visual style", "personality", "voice style", "keywords", "scene", "camera", "action", "sfx", "vfx", "note")) {
                return null
            }
            val note = m.groupValues[2].trim().takeIf { it.isNotEmpty() }
            val (cleanText, audioHint) = extractTextAndAudioHint(m.groupValues[3])
            if (cleanText.isNotBlank()) {
                return ParsedDialogueLine(
                    id = id,
                    speakerName = CharacterRegistry.toCanonicalScriptName(rawSpeaker),
                    text = cleanText,
                    animation = note?.let { AnimationState.fromScriptName(it) ?: inferAnimationFromText(it) },
                    expression = note?.let { FacialExpression.fromScriptName(it) ?: inferExpressionFromText(it) },
                    audioFileHint = audioHint,
                    voiceNote = note
                )
            }
        }

        return null
    }

    private fun buildStoryStudioScript(
        sceneBeats: List<ParsedSceneBeat>,
        dialogueLines: List<ParsedDialogueLine>,
        characterMatches: List<com.example.model.CharacterMatchResult>
    ): String {
        val sb = StringBuilder()

        // Helper to map speaker names to their resolved canonical name
        val resolvedNameMap = characterMatches.associate { match ->
            val resolved = match.existingMatch?.name ?: match.candidate.canonicalScriptName
            match.candidate.canonicalScriptName to resolved
        }

        // Emit scenes, cameras, actions, SFX/VFX first in order
        var emittedAnyScene = false
        for (beat in sceneBeats) {
            if (beat.environment != null) {
                if (emittedAnyScene) {
                    sb.append("\n[TRANSITION: Fade, duration=0.5s]\n")
                }
                val light = beat.lighting ?: beat.environment.defaultLighting
                sb.append("[SCENE: ${beat.environment.displayName}, ${light.displayName}]\n")
                emittedAnyScene = true
            }
            if (beat.transitionType != null) {
                val dur = beat.durationSec ?: 0.5f
                sb.append("[TRANSITION: ${beat.transitionType.displayName}, duration=${"%.1f".format(dur)}s]\n")
            }
            if (beat.cameraPreset != null) {
                val movePart = beat.cameraMovement?.let { ", ${it.displayName}" } ?: ""
                val targetPart = beat.cameraTarget?.let { ", target=${resolvedNameMap[CharacterRegistry.toCanonicalScriptName(it)] ?: CharacterRegistry.toCanonicalScriptName(it)}" } ?: ""
                val durPart = beat.durationSec?.let { ", duration=${"%.1f".format(it)}s" } ?: ""
                sb.append("[CAM: ${beat.cameraPreset.displayName}$movePart$targetPart$durPart]\n")
            }
            if (beat.animation != null && !beat.characterName.isNullOrBlank()) {
                val resolvedActor = resolvedNameMap[beat.characterName] ?: beat.characterName
                val dirPart = beat.direction?.let { ", to=$it" } ?: ""
                val durPart = beat.durationSec?.let { ", duration=${"%.1f".format(it)}s" } ?: ""
                sb.append("[ACTION: $resolvedActor -> ${beat.animation.name}$dirPart$durPart]\n")
            }
            if (beat.vfxType != null) {
                sb.append("[VFX: ${beat.vfxType.name}]\n")
            }
            if (beat.reactionBubble != null) {
                sb.append("[REACTION: ${beat.reactionBubble.symbol}]\n")
            }
            if (!beat.sfxHint.isNullOrBlank()) {
                sb.append("[SFX: ${beat.sfxHint.trim()}]\n")
            }
        }

        if (sceneBeats.isNotEmpty() && dialogueLines.isNotEmpty()) {
            sb.append("\n")
        }

        // Emit dialogue lines preserving timing & optional audio hints
        for (dlg in dialogueLines) {
            val resolvedSpeaker = resolvedNameMap[dlg.speakerName] ?: dlg.speakerName
            val anim = (dlg.animation ?: inferAnimationFromText(dlg.text)).name.lowercase()
            val startClause = dlg.startTimeSec?.let { ", start=${"%.1f".format(it)}s" } ?: ""
            val durClause = dlg.durationSec?.let { ", duration=${"%.1f".format(it)}s" } ?: ""
            val exprClause = dlg.expression?.let { ", expression=${it.name.lowercase()}" } ?: ""
            val audioClause = dlg.audioFileHint?.let { " | audio: $it" } ?: ""
            val safeText = dlg.text.replace("\"", "'").trim()
            sb.append("[$resolvedSpeaker, $anim$exprClause$startClause$durClause$audioClause]: \"$safeText\"\n")
        }

        return sb.toString().trim()
    }

    private fun parseTimestampSec(raw: String): Float? {
        val clean = raw.trim().lowercase().removeSuffix("s")
        return if (clean.contains(':')) {
            val parts = clean.split(':')
            if (parts.size == 2) {
                val min = parts[0].toFloatOrNull() ?: return null
                val sec = parts[1].toFloatOrNull() ?: return null
                min * 60f + sec
            } else null
        } else {
            clean.toFloatOrNull()
        }
    }

    private fun extractDuration(text: String): Float? {
        val m = Regex("""(\d+(?:\.\d+)?)\s*s\b""", RegexOption.IGNORE_CASE).find(text)
        return m?.groupValues?.get(1)?.toFloatOrNull()?.coerceIn(0.4f, 15f)
    }

    private fun extractTextAndAudioHint(raw: String): Pair<String, String?> {
        var text = raw.trim()
        var audioHint: String? = null
        val audioRegex = Regex("""\[\s*(?:audio|voice)\s*:\s*([^\]]+)\]""", RegexOption.IGNORE_CASE)
        audioRegex.find(text)?.let { match ->
            audioHint = match.groupValues[1].trim()
            text = text.replace(match.value, "").trim()
        }
        // Strip trailing inline // comments placed after a closing quote
        val quotedWithComment = Regex("""^(["\u201C\u201E])(.*?)(["\u201D])\s*(?://.*)?$""").find(text)
        text = if (quotedWithComment != null) {
            quotedWithComment.groupValues[2].replace("\\\"", "\"").trim()
        } else {
            text.trimStart('"', '\u201C', '\u201E').trimEnd('"', '\u201D').replace("\\\"", "\"").trim()
        }
        return text to audioHint
    }

    private fun detectCharacterNameInAction(text: String, existingCharacters: List<CharacterProfile>): String? {
        val lower = text.lowercase()
        for (ch in existingCharacters) {
            if (Regex("""\b${Regex.escape(ch.name.lowercase())}\b""").containsMatchIn(lower)) {
                return ch.name
            }
            if (ch.alias.isNotBlank() && Regex("""\b${Regex.escape(ch.alias.lowercase())}\b""").containsMatchIn(lower)) {
                return ch.name
            }
        }
        // Fallback: first word in action sentence like "Raju runs across" or "शेरू runs"
        val firstWord = text.trim().split(Regex("\\s+")).firstOrNull()?.replace(Regex("[^\\p{L}\\p{M}\\p{N}_-]"), "")
        if (!firstWord.isNullOrBlank() && firstWord.length in 2..18 &&
            firstWord.lowercase() !in setOf("the", "a", "an", "camera", "scene", "cut", "fade", "slow", "wide")
        ) {
            return CharacterRegistry.toCanonicalScriptName(firstWord)
        }
        return null
    }

    private fun inferEnvironmentFromText(text: String): EnvironmentPreset? {
        val l = text.lowercase()
        return EnvironmentPreset.entries.firstOrNull { env ->
            l.contains(env.displayName.lowercase()) || env.scriptAliases.any { l.contains(it) }
        }
    }

    private fun inferLightingFromText(text: String): LightingPreset? {
        val l = text.lowercase()
        return when {
            l.contains("night") || l.contains("midnight") || l.contains("dark") -> LightingPreset.NIGHT
            l.contains("sunset") || l.contains("evening") || l.contains("dusk") -> LightingPreset.SUNSET
            l.contains("indoor") || l.contains("inside") -> LightingPreset.INDOOR
            l.contains("overcast") || l.contains("rain") || l.contains("cloudy") -> LightingPreset.OVERCAST
            l.contains("day") || l.contains("morning") || l.contains("sunny") -> LightingPreset.DAY
            else -> null
        }
    }

    private fun inferCameraPresetFromText(text: String): CameraPreset? {
        val l = text.lowercase()
        return when {
            l.contains("extreme close") -> CameraPreset.EXTREME_CLOSE_UP
            l.contains("medium close") -> CameraPreset.MEDIUM_CLOSE_UP
            l.contains("close-up") || l.contains("close up") || l.contains("closeup") -> CameraPreset.CLOSE_UP
            l.contains("extreme wide") -> CameraPreset.EXTREME_WIDE
            l.contains("wide") || l.contains("establishing") -> CameraPreset.WIDE
            l.contains("over the shoulder") || l.contains("over-the-shoulder") || l.contains("ots") -> CameraPreset.OVER_THE_SHOULDER
            l.contains("low angle") || l.contains("low-angle") -> CameraPreset.DRAMATIC_LOW_ANGLE
            l.contains("high angle") || l.contains("top angle") -> CameraPreset.HIGH_ANGLE
            l.contains("whip pan") -> CameraPreset.WHIP_PAN
            l.contains("dolly zoom") || l.contains("vertigo") -> CameraPreset.DOLLY_ZOOM
            l.contains("crane") -> CameraPreset.CRANE_DOWN
            l.contains("dutch") -> CameraPreset.DUTCH_TILT
            l.contains("tracking") || l.contains("follow") -> CameraPreset.TRACKING_SHOT
            l.contains("medium") -> CameraPreset.MEDIUM
            else -> null
        }
    }

    private fun inferCameraMovementFromText(text: String): CameraMovement? {
        val l = text.lowercase()
        return when {
            l.contains("push-in") || l.contains("push in") -> CameraMovement.SLOW_PUSH_IN
            l.contains("pull-out") || l.contains("pull out") || l.contains("pull-back") || l.contains("pull back") -> CameraMovement.SLOW_PULL_OUT
            l.contains("left-to-right") || l.contains("left to right") -> CameraMovement.PAN_LEFT_TO_RIGHT
            l.contains("right-to-left") || l.contains("right to left") -> CameraMovement.PAN_RIGHT_TO_LEFT
            l.contains("orbit") -> CameraMovement.ORBIT
            l.contains("zoom in") -> CameraMovement.ZOOM_IN
            l.contains("zoom out") -> CameraMovement.ZOOM_OUT
            l.contains("whip pan") -> CameraMovement.WHIP_PAN
            l.contains("dolly zoom") -> CameraMovement.DOLLY_ZOOM
            l.contains("crane") -> CameraMovement.CRANE_DOWN
            l.contains("dutch") -> CameraMovement.DUTCH_TILT
            l.contains("pan") -> CameraMovement.PAN_LEFT_TO_RIGHT
            else -> null
        }
    }

    private fun inferAnimationFromText(text: String): AnimationState {
        val l = text.lowercase()
        return when {
            l.contains("run") || l.contains("sprint") || l.contains("dash") || l.contains("chase") -> AnimationState.RUN
            l.contains("walk") || l.contains("stroll") -> AnimationState.WALK
            l.contains("jump") || l.contains("leap") || l.contains("hop") -> AnimationState.JUMP
            l.contains("snatch") || l.contains("grab") || l.contains("steal") -> AnimationState.SNATCH
            l.contains("wave") || l.contains("greet") -> AnimationState.WAVING
            l.contains("point") -> AnimationState.POINTING
            l.contains("sit") -> AnimationState.SITTING
            l.contains("celebrate") || l.contains("cheer") || l.contains("victory") -> AnimationState.CELEBRATE
            l.contains("shock") || l.contains("surpris") || l.contains("gasp") -> AnimationState.SHOCKED
            l.contains("angry") || l.contains("shout") || l.contains("yell") || l.contains("mad") -> AnimationState.ANGRY
            l.contains("sad") || l.contains("cry") || l.contains("sorry") -> AnimationState.SAD
            l.contains("think") || l.contains("ponder") || l.contains("wonder") -> AnimationState.THINKING
            l.contains("happy") || l.contains("smile") || l.contains("excited") || l.contains("laugh") -> AnimationState.HAPPY
            l.contains("confus") -> AnimationState.CONFUSED
            l.contains("confident") || l.contains("proud") || l.contains("hero") -> AnimationState.CONFIDENT
            else -> AnimationState.TALK
        }
    }

    private fun inferExpressionFromText(text: String): FacialExpression? {
        val l = text.lowercase()
        return when {
            l.contains("happy") || l.contains("excited") || l.contains("smile") || l.contains("cheer") -> FacialExpression.HAPPY
            l.contains("angry") || l.contains("mad") || l.contains("shout") -> FacialExpression.ANGRY
            l.contains("sad") || l.contains("sorry") || l.contains("cry") -> FacialExpression.SAD
            l.contains("shock") || l.contains("surpris") || l.contains("gasp") -> FacialExpression.SHOCKED
            l.contains("think") || l.contains("confus") || l.contains("curious") -> FacialExpression.CONFUSED
            l.contains("confident") || l.contains("proud") -> FacialExpression.CONFIDENT
            else -> null
        }
    }
}
