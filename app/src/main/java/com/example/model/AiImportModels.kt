package com.example.model

import com.example.data.CharacterCatalogEntry

/**
 * Raw character description parsed from pasted external AI text (Gemini/Claude/ChatGPT).
 */
data class ParsedCharacterCandidate(
    val id: String,
    val rawName: String,
    val visualStyle: String = "",
    val personality: String = "",
    val voiceStyle: String = "",
    val keywords: List<String> = emptyList(),
    val speciesHint: CharacterSpecies? = null,
    val genderHint: VoiceGender = VoiceGender.AUTO,
    val colorHints: List<String> = emptyList(),
    val hairStyleHint: HairStyle? = null,
    val accessoryHint: AccessoryType? = null,
    val expressionHint: FacialExpression? = null,
    val rawText: String = ""
) {
    val canonicalScriptName: String
        get() = rawName.trim()
            .replace("-", "_")
            .replace(Regex("\\s+"), "_")
            .replace(Regex("[^A-Za-z0-9_]"), "")
            .trim('_')
            .uppercase()
            .ifBlank { "CHARACTER" }
}

/**
 * Result of matching a [ParsedCharacterCandidate] against existing project characters
 * and the built-in 100+ offline [com.example.data.CharacterCatalog].
 */
data class CharacterMatchResult(
    val candidate: ParsedCharacterCandidate,
    val existingMatch: CharacterProfile? = null,
    val catalogMatch: CharacterCatalogEntry? = null,
    val confidenceScore: Int = 0, // 0..100
    val matchReasons: List<String> = emptyList(),
    val suggestedCustomProfile: CharacterProfile
) {
    val hasStrongMatch: Boolean get() = confidenceScore >= 45 && (existingMatch != null || catalogMatch != null)
    val matchLabel: String
        get() = when {
            existingMatch != null && confidenceScore >= 45 -> "Existing: ${existingMatch.name}"
            catalogMatch != null && confidenceScore >= 45 -> "Library: ${catalogMatch.displayName}"
            else -> "New Custom Character"
        }
}

data class ParsedSceneBeat(
    val id: String,
    val environment: EnvironmentPreset? = null,
    val lighting: LightingPreset? = null,
    val rawLocation: String = "",
    val actionText: String = "",
    val characterName: String? = null,
    val animation: AnimationState? = null,
    val expression: FacialExpression? = null,
    val direction: String? = null,
    val cameraPreset: CameraPreset? = null,
    val cameraMovement: CameraMovement? = null,
    val cameraTarget: String? = null,
    val vfxType: VfxType? = null,
    val reactionBubble: ReactionBubbleType? = null,
    val sfxHint: String? = null,
    val transitionType: TransitionType? = null,
    val startTimeSec: Float? = null,
    val durationSec: Float? = null
)

data class ParsedDialogueLine(
    val id: String,
    val speakerName: String,
    val text: String,
    val startTimeSec: Float? = null,
    val endTimeSec: Float? = null,
    val durationSec: Float? = null,
    val animation: AnimationState? = null,
    val expression: FacialExpression? = null,
    val audioFileHint: String? = null,
    val voiceNote: String? = null
)

enum class AiImportFocus {
    FULL_SCRIPT,
    CHARACTER_ONLY,
    DIALOGUE_ONLY,
    SCENE_ONLY
}

/**
 * Full parsed & previewable bundle ready for user confirmation before mutating the project.
 */
data class AiImportPreview(
    val rawInput: String,
    val detectedSections: List<String> = emptyList(),
    val characterMatches: List<CharacterMatchResult> = emptyList(),
    val sceneBeats: List<ParsedSceneBeat> = emptyList(),
    val dialogueLines: List<ParsedDialogueLine> = emptyList(),
    val generatedScriptText: String = "",
    val warnings: List<String> = emptyList()
) {
    val isEmpty: Boolean
        get() = characterMatches.isEmpty() && sceneBeats.isEmpty() && dialogueLines.isEmpty()

    val sceneCount: Int
        get() = sceneBeats.count { it.environment != null }

    val actionCount: Int
        get() = sceneBeats.count { it.animation != null || it.actionText.isNotBlank() }

    val cameraCount: Int
        get() = sceneBeats.count { it.cameraPreset != null || it.cameraMovement != null }
}
