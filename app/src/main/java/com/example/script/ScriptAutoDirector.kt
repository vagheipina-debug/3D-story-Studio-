package com.example.script

import com.example.data.CharacterRegistry
import com.example.model.AnimationState
import com.example.model.CharacterProfile
import com.example.model.EnvironmentPreset
import com.example.model.LightingPreset

data class AutoDirectResult(
    val directedScript: String,
    val sceneCount: Int,
    val dialogueLineCount: Int
)

/**
 * 100% offline, deterministic Script Auto-Director.
 * Accepts either plain dialogue text ("SHERU: Hello!" / raw story sentences)
 * or an existing bracketed script and automatically builds multi-scene transitions,
 * matching 3D environments + lighting, varied cinematic camera shots, and expressive
 * character animations while preserving existing `| audio:` bindings.
 */
object ScriptAutoDirector {

    private data class ParsedBeat(
        val speakerName: String,
        val dialogue: String,
        val existingAudioTag: String?,
        val explicitScene: Pair<EnvironmentPreset, LightingPreset>? = null
    )

    private data class SceneRule(
        val environment: EnvironmentPreset,
        val defaultLighting: LightingPreset,
        val keywords: List<String>
    )

    private val SCENE_RULES = listOf(
        SceneRule(
            EnvironmentPreset.CLASSROOM,
            LightingPreset.INDOOR,
            listOf("library", "classroom", "exam", "homework", "teacher", "lecture", "study", "chalkboard", "desk", "class")
        ),
        SceneRule(
            EnvironmentPreset.SCHOOL,
            LightingPreset.DAY,
            listOf("school", "college", "campus", "university", "principal", "bell")
        ),
        SceneRule(
            EnvironmentPreset.OFFICE,
            LightingPreset.INDOOR,
            listOf("presentation", "office", "meeting", "boss", "charts", "client", "laptop", "deadline", "project", "work")
        ),
        SceneRule(
            EnvironmentPreset.SHOP,
            LightingPreset.INDOOR,
            listOf("shop", "store", "stall", "samosa", "coffee", "cafe", "market", "bakery", "tea", "chai", "buy", "snack", "counter")
        ),
        SceneRule(
            EnvironmentPreset.PARK,
            LightingPreset.DAY,
            listOf("park", "garden", "trees", "bench", "walk outside", "morning walk", "fountain", "picnic")
        ),
        SceneRule(
            EnvironmentPreset.BASKETBALL_COURT,
            LightingPreset.SUNSET,
            listOf("basketball", "court", "match", "score", "hoop", "team", "sports")
        ),
        SceneRule(
            EnvironmentPreset.HOUSE_INTERIOR,
            LightingPreset.INDOOR,
            listOf("home", "house", "kitchen", "couch", "living room", "bedroom", "dinner", "room")
        ),
        SceneRule(
            EnvironmentPreset.POLICE_STATION,
            LightingPreset.DAY,
            listOf("police", "detective", "officer", "station", "crime", "clue", "arrest")
        ),
        SceneRule(
            EnvironmentPreset.MOUNTAIN,
            LightingPreset.DAY,
            listOf("mountain", "hill", "climb", "summit", "camp", "trail", "snow", "trek")
        ),
        SceneRule(
            EnvironmentPreset.VILLAGE,
            LightingPreset.DAY,
            listOf("village", "farm", "field", "tractor", "grandpa", "countryside")
        ),
        SceneRule(
            EnvironmentPreset.MANSION,
            LightingPreset.SUNSET,
            listOf("mansion", "palace", "castle", "mystery", "estate", "rich")
        ),
        SceneRule(
            EnvironmentPreset.MODERN_CITY,
            LightingPreset.DAY,
            listOf("city", "downtown", "skyscraper", "metro", "bus", "traffic", "tower")
        ),
        SceneRule(
            EnvironmentPreset.CITY_STREET,
            LightingPreset.NIGHT,
            listOf("street", "road", "alley", "sidewalk", "head home", "late", "closed", "night", "dark")
        ),
        SceneRule(
            EnvironmentPreset.TOWN_SQUARE,
            LightingPreset.SUNSET,
            listOf("town", "square", "plaza", "sunset", "evening", "outside")
        )
    )

    fun autoDirect(
        rawScript: String,
        characters: List<CharacterProfile>
    ): AutoDirectResult {
        val charNames = characters.map { it.name }.ifEmpty { listOf("SHERU", "RAJU") }
        val beats = extractBeats(rawScript, characters, charNames)
        if (beats.isEmpty()) {
            return AutoDirectResult(rawScript, sceneCount = 0, dialogueLineCount = 0)
        }

        // Determine scene per beat from explicit tags or dialogue context keywords
        val initialScene = beats.firstOrNull { it.explicitScene != null }?.explicitScene
            ?: inferSceneFromText(beats.take(2).joinToString(" ") { it.dialogue })
            ?: (EnvironmentPreset.TOWN_SQUARE to LightingPreset.SUNSET)

        val assignedScenes = MutableList(beats.size) { initialScene }
        var currentScene = initialScene
        var detectedDistinctScenes = 1

        for (i in beats.indices) {
            val beat = beats[i]
            val explicit = beat.explicitScene
            if (explicit != null) {
                if (explicit.first != currentScene.first || explicit.second != currentScene.second) {
                    detectedDistinctScenes++
                }
                currentScene = explicit
            } else if (i > 0) {
                val inferred = inferSceneFromText(beat.dialogue)
                if (inferred != null && inferred.first != currentScene.first) {
                    // Avoid rapid single-line scene ping-pong: require at least 2 beats since last switch
                    val recentlySwitched = i >= 2 && assignedScenes[i - 1].first != assignedScenes[i - 2].first
                    if (!recentlySwitched) {
                        currentScene = inferred
                        detectedDistinctScenes++
                    }
                } else {
                    // Check lighting-only shifts (e.g. "night", "sunset", "morning")
                    val inferredLight = inferLightingCue(beat.dialogue)
                    if (inferredLight != null && inferredLight != currentScene.second) {
                        currentScene = currentScene.first to inferredLight
                    }
                }
            }
            assignedScenes[i] = currentScene
        }

        // If a longer script (>= 6 beats) had no scene changes at all, create a natural 3-act visual progression
        if (detectedDistinctScenes == 1 && beats.size >= 6) {
            val act2Start = beats.size / 3
            val act3Start = (beats.size * 2) / 3
            val act2Env = pickCompanionEnvironment(initialScene.first, step = 1)
            val act3Env = pickCompanionEnvironment(initialScene.first, step = 2)
            for (i in act2Start until act3Start) {
                assignedScenes[i] = act2Env
            }
            for (i in act3Start until beats.size) {
                assignedScenes[i] = act3Env
            }
        }

        // Build clean, zero-error Story Studio screenplay with transitions, camera rhythm, and poses
        val out = StringBuilder()
        var activeScene: Pair<EnvironmentPreset, LightingPreset>? = null
        var sceneSwitches = 0
        var prevCamPreset = ""

        beats.forEachIndexed { idx, beat ->
            val targetScene = assignedScenes[idx]
            val isNewScene = activeScene == null ||
                activeScene!!.first != targetScene.first ||
                activeScene!!.second != targetScene.second

            if (isNewScene) {
                if (activeScene != null) {
                    out.append("\n[TRANSITION: Fade, duration=0.6s]\n")
                }
                out.append("[SCENE: ${targetScene.first.displayName}, ${targetScene.second.displayName}]\n")
                activeScene = targetScene
                sceneSwitches++
            }

            val anim = inferAnimationForDialogue(beat.dialogue)
            val estDuration = estimateBeatDuration(beat.dialogue)
            val (camPreset, camMove, useTarget) = pickCinematicCamera(
                beatIndex = idx,
                totalBeats = beats.size,
                isSceneOpening = isNewScene,
                animation = anim,
                previousPreset = prevCamPreset
            )
            prevCamPreset = camPreset

            val targetClause = if (useTarget) ", target=${beat.speakerName}" else ""
            out.append("[CAM: $camPreset, $camMove$targetClause, duration=${"%.1f".format(estDuration)}s]\n")

            val audioPart = beat.existingAudioTag?.let { " | audio: $it" } ?: ""
            val safeDialogue = beat.dialogue.replace("\"", "'").trim()
            out.append("[${beat.speakerName}, ${anim.scriptAliases.first()}$audioPart]: \"$safeDialogue\"\n")
            if (idx < beats.lastIndex) out.append("\n")
        }

        return AutoDirectResult(
            directedScript = out.toString().trim(),
            sceneCount = sceneSwitches,
            dialogueLineCount = beats.size
        )
    }

    private fun extractBeats(
        rawScript: String,
        characters: List<CharacterProfile>,
        charNames: List<String>
    ): List<ParsedBeat> {
        val beats = mutableListOf<ParsedBeat>()
        var pendingScene: Pair<EnvironmentPreset, LightingPreset>? = null
        var roundRobinIdx = 0

        fun resolveSpeaker(rawName: String): String {
            val clean = rawName.trim()
            if (clean.isEmpty()) return charNames[roundRobinIdx % charNames.size]
            CharacterRegistry.matchExisting(clean, characters)?.let { return it.name }
            // Preserve any named character from the 100+ CharacterRegistry or custom script name for auto-spawning
            if (CharacterRegistry.lookup(clean) != null || clean.length >= 2) {
                return CharacterRegistry.toCanonicalScriptName(clean)
            }
            return charNames[roundRobinIdx % charNames.size]
        }

        val bracketedLineRegex = Regex("""^\[([^\]]+)\]\s*:?\s*"(.+)"\s*$""")
        val plainSpeakerRegex = Regex("""^([A-Za-z0-9_ ]{1,20})\s*:\s*(.+)$""")

        for (rawLine in rawScript.lines()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#") || line.startsWith("//")) continue

            // Ignore old CAM / TRANSITION / WAIT lines — Auto-Director re-choreographs them cleanly
            if (line.startsWith("[CAM", ignoreCase = true) ||
                line.startsWith("[CAMERA", ignoreCase = true) ||
                line.startsWith("[TRANSITION", ignoreCase = true) ||
                line.startsWith("[WAIT", ignoreCase = true)
            ) {
                continue
            }

            // Preserve explicit [SCENE: Env, Light] if user specified one
            if (line.startsWith("[SCENE", ignoreCase = true) && line.endsWith("]")) {
                val body = line.substringAfter(':').removeSuffix("]").trim()
                val parts = body.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                val env = parts.getOrNull(0)?.let { EnvironmentPreset.fromScriptName(it) }
                if (env != null) {
                    val light = parts.getOrNull(1)?.let { LightingPreset.fromScriptName(it) } ?: env.defaultLighting
                    pendingScene = env to light
                }
                continue
            }

            // Bracketed character dialogue: [SHERU, talk | audio: clip.wav]: "Hello"
            val bracketMatch = bracketedLineRegex.matchEntire(line)
            if (bracketMatch != null) {
                val inside = bracketMatch.groupValues[1]
                val dialogue = bracketMatch.groupValues[2].trim()
                val pipeParts = inside.split('|')
                val headTokens = pipeParts[0].split(',').map { it.trim() }.filter { it.isNotEmpty() }
                val rawSpeaker = headTokens.firstOrNull() ?: charNames[roundRobinIdx % charNames.size]
                val audioTag = pipeParts.drop(1)
                    .map { it.trim() }
                    .firstOrNull { it.startsWith("audio:", ignoreCase = true) || it.startsWith("voice:", ignoreCase = true) }
                    ?.substringAfter(':')
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }

                val speaker = resolveSpeaker(rawSpeaker)
                beats += ParsedBeat(
                    speakerName = speaker,
                    dialogue = dialogue,
                    existingAudioTag = audioTag,
                    explicitScene = pendingScene
                )
                pendingScene = null
                roundRobinIdx++
                continue
            }

            // Skip non-dialogue bracket directives like [SFX: ...] or [MUSIC: ...]
            if (line.startsWith("[") && line.endsWith("]")) continue

            // Plain dialogue with speaker prefix: "SHERU: Did you finish?"
            val plainMatch = plainSpeakerRegex.matchEntire(line)
            if (plainMatch != null) {
                val rawSpeaker = plainMatch.groupValues[1].trim()
                val rawText = plainMatch.groupValues[2].trim().trim('"')
                if (rawText.isNotEmpty()) {
                    val speaker = resolveSpeaker(rawSpeaker)
                    beats += ParsedBeat(
                        speakerName = speaker,
                        dialogue = rawText,
                        existingAudioTag = null,
                        explicitScene = pendingScene
                    )
                    pendingScene = null
                    roundRobinIdx++
                }
                continue
            }

            // Raw unattributed story line -> alternate characters automatically
            val cleanText = line.trim('"')
            if (cleanText.isNotEmpty()) {
                val speaker = charNames[roundRobinIdx % charNames.size]
                beats += ParsedBeat(
                    speakerName = speaker,
                    dialogue = cleanText,
                    existingAudioTag = null,
                    explicitScene = pendingScene
                )
                pendingScene = null
                roundRobinIdx++
            }
        }

        return beats
    }

    private fun inferSceneFromText(text: String): Pair<EnvironmentPreset, LightingPreset>? {
        val lower = text.lowercase()
        val bestRule = SCENE_RULES
            .map { rule ->
                val hits = rule.keywords.count { kw -> lower.contains(kw) }
                rule to hits
            }
            .filter { it.second > 0 }
            .maxByOrNull { it.second }
            ?.first ?: return null

        val light = inferLightingCue(lower) ?: bestRule.defaultLighting
        return bestRule.environment to light
    }

    private fun inferLightingCue(text: String): LightingPreset? {
        val lower = text.lowercase()
        return when {
            lower.contains("night") || lower.contains("midnight") || lower.contains("dark") || lower.contains("stars") ||
                text.contains("रात्रि") || text.contains("रात") || text.contains("शुभ रात्रि") -> LightingPreset.NIGHT
            lower.contains("sunset") || lower.contains("evening") || lower.contains("dusk") ||
                text.contains("शाम") || text.contains("ढलने") || text.contains("संध्या") -> LightingPreset.SUNSET
            lower.contains("morning") || lower.contains("sunny") || lower.contains("afternoon") ||
                text.contains("सुप्रभात") || text.contains("सुबह") || text.contains("धूप") || text.contains("दोपहर") -> LightingPreset.DAY
            lower.contains("rain") || lower.contains("storm") || lower.contains("cloudy") ||
                text.contains("बारिश") || text.contains("बादल") -> LightingPreset.OVERCAST
            else -> null
        }
    }

    private fun pickCompanionEnvironment(
        base: EnvironmentPreset,
        step: Int
    ): Pair<EnvironmentPreset, LightingPreset> {
        val sequence = when (base) {
            EnvironmentPreset.TOWN_SQUARE -> listOf(
                EnvironmentPreset.CITY_STREET to LightingPreset.NIGHT,
                EnvironmentPreset.SHOP to LightingPreset.INDOOR
            )
            EnvironmentPreset.OFFICE, EnvironmentPreset.CLASSROOM -> listOf(
                EnvironmentPreset.TOWN_SQUARE to LightingPreset.SUNSET,
                EnvironmentPreset.CITY_STREET to LightingPreset.NIGHT
            )
            EnvironmentPreset.PARK -> listOf(
                EnvironmentPreset.TOWN_SQUARE to LightingPreset.SUNSET,
                EnvironmentPreset.SHOP to LightingPreset.INDOOR
            )
            else -> listOf(
                EnvironmentPreset.TOWN_SQUARE to LightingPreset.SUNSET,
                EnvironmentPreset.PARK to LightingPreset.DAY
            )
        }
        return sequence[(step - 1).coerceIn(0, sequence.lastIndex)]
    }

    private fun inferAnimationForDialogue(dialogue: String): AnimationState {
        val lower = dialogue.lowercase()
        return when {
            lower.contains("uploaded!") || lower.contains("worked") || lower.contains("we won") || lower.contains("yay") ->
                AnimationState.CELEBRATE
            lower.contains("joking") || lower.contains("blinking red") || lower.contains("freezing") ||
                lower.contains("ninety-nine") || lower.contains("wait a second") || lower.contains("what?!") ->
                AnimationState.SHOCKED
            lower.contains("panic") || lower.contains("hurry") || lower.contains("right now") ||
                lower.contains("please tell me") || lower.contains("fail me") || lower.contains("angry") ->
                AnimationState.ANGRY
            lower.contains("might have left") || lower.contains("sorry") || lower.contains("forgot") || lower.contains("missed") ->
                AnimationState.SAD
            lower.contains("relax") || lower.contains("deal") || lower.contains("good idea") || lower.contains("samosa") ->
                AnimationState.HAPPY
            lower.contains("come on") || lower.contains("let us go") || lower.contains("let's go") || lower.contains("head home") ->
                AnimationState.WAVING
            lower.contains("why") || lower.contains("did you") || lower.contains("think") || lower.contains("?") ->
                AnimationState.THINKING
            lower.contains("right here") || lower.contains("saved") || lower.contains("trust me") ->
                AnimationState.CONFIDENT
            else -> AnimationState.TALK
        }
    }

    private fun pickCinematicCamera(
        beatIndex: Int,
        totalBeats: Int,
        isSceneOpening: Boolean,
        animation: AnimationState,
        previousPreset: String
    ): Triple<String, String, Boolean> {
        if (isSceneOpening) {
            return Triple("Crane Down", "Crane Down", false)
        }
        if (beatIndex == totalBeats - 1) {
            return Triple("Wide Shot", "Slow Pull-Back", false)
        }
        if (animation == AnimationState.SHOCKED) {
            return if (previousPreset != "Dolly Zoom") {
                Triple("Dolly Zoom", "Dolly Zoom", true)
            } else {
                Triple("Dutch Tilt", "Slow Push-In", true)
            }
        }
        if (animation == AnimationState.ANGRY) {
            return if (previousPreset != "Dutch Tilt") {
                Triple("Dutch Tilt", "Slow Push-In", true)
            } else {
                Triple("Dramatic Low Angle", "Slow Push-In", true)
            }
        }
        if (animation == AnimationState.CELEBRATE || animation == AnimationState.HAPPY) {
            return Triple("Medium Shot", "Slow Pull-Back", true)
        }
        val cycle = listOf(
            Triple("Medium Shot", "Slow Push-In", true),
            Triple("Whip Pan", "Whip Pan", true),
            Triple("Over-the-Shoulder", "Slow Push-In", true),
            Triple("Dramatic Low Angle", "Slow Push-In", true),
            Triple("Close-Up", "Slow Push-In", true)
        )
        val picked = cycle[beatIndex % cycle.size]
        return if (picked.first == previousPreset) {
            cycle[(beatIndex + 1) % cycle.size]
        } else {
            picked
        }
    }

    private fun estimateBeatDuration(dialogue: String): Float {
        return (2.0f + dialogue.length * 0.045f).coerceIn(2.6f, 5.2f)
    }
}
