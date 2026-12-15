package com.example.audio

import com.example.model.VoiceActingStyle
import com.example.model.VoiceCastCatalog

data class ActingDirectionResult(
    val actingPrompt: String,
    val explicitEmotionTag: String?,
    val geminiText: String,
    val fallbackText: String,
    val resolvedLanguageTag: String
)

/**
 * Prepares expressive per-line acting directions and tag-filtered scripts for
 * Gemini TTS (preserving <laugh>, <gasp>, <sigh>, <short pause>) and offline
 * fallback TTS (stripping all angle-bracket and stage tags).
 */
object VoiceActingDirector {
    private val EMOTION_TAG_REGEX = Regex("""\[\s*EMOTION\s*:\s*([^\]]+)\]""", RegexOption.IGNORE_CASE)
    private val STAGE_TAG_REGEX = Regex("""\[[^\]]*\]""")
    private val INLINE_AUDIO_REGEX = Regex("""\|\s*audio\s*:[^|\]]*""", RegexOption.IGNORE_CASE)
    private val MULTI_SPACE_REGEX = Regex("""\s+""")

    private val PRESERVED_VOCAL_TAGS = setOf(
        "laugh", "gasp", "sigh", "short pause", "pause", "chuckle", "whisper", "breath"
    )
    private val ANY_ANGLE_TAG_REGEX = Regex("""<([^>]{1,24})>""")

    private val MORNING_KEYWORDS = listOf(
        "good morning", "morning", "सुप्रभात", "सुबह", "सवेरा", "શુભ સવાર", "સવાર"
    )
    private val CHASE_URGENCY_KEYWORDS = listOf(
        "रुको", "भाग गया", "दौड़कर", "जल्दी", "पकड़ो", "बचो",
        "stop", "run", "chase", "hurry", "quick", "escaped", "catch", "રૂકો", "દોડો"
    )
    private val PRAISE_HAPPY_KEYWORDS = listOf(
        "शाबाश", "कमाल", "वाह", "बढ़िया", "खुश", "बधाई",
        "bravo", "well done", "awesome", "amazing", "great job", "proud", "શાબાશ", "કમાલ"
    )
    private val NIGHT_GOODBYE_KEYWORDS = listOf(
        "शुभ रात्रि", "सूरज ढलने", "रात", "शाम", "अलविदा", "सो जाओ",
        "good night", "goodnight", "sunset", "evening", "goodbye", "sweet dreams", "શુભ રાત્રિ", "સાંજ"
    )

    fun extractExplicitEmotionTag(rawDialogue: String): String? {
        return EMOTION_TAG_REGEX.find(rawDialogue)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
    }

    /**
     * Strips stage directions ([SCENE:], [CAM:], [SFX:], [EMOTE:], [EMOTION:])
     * while preserving expressive vocal cues (<laugh>, <gasp>, <sigh>, <short pause>).
     */
    fun prepareDialogueForGeminiTts(rawDialogue: String): String {
        val noStage = rawDialogue
            .replace(INLINE_AUDIO_REGEX, " ")
            .replace(STAGE_TAG_REGEX, " ")
        val filteredAngles = ANY_ANGLE_TAG_REGEX.replace(noStage) { match ->
            val inner = match.groupValues[1].trim().lowercase()
            if (inner in PRESERVED_VOCAL_TAGS) "<$inner>" else " "
        }
        return HindiTextProcessor.normalizeUnicodeNfc(
            filteredAngles.replace(MULTI_SPACE_REGEX, " ").trim()
        )
    }

    /**
     * Strips both stage directions and expressive angle-bracket tags so Android/Edge
     * fallback TTS never reads markup aloud.
     */
    fun prepareDialogueForFallbackTts(rawDialogue: String): String {
        return HindiTextProcessor.cleanTextForTts(rawDialogue, preserveVocalTags = false)
    }

    /**
     * Infers a cinematic SpeechMetadata style prompt from explicit [EMOTION: ...] tags,
     * script keywords (Hindi, Gujarati, English), and the project's default acting style.
     */
    fun inferActingDirection(
        rawDialogue: String,
        defaultStyle: VoiceActingStyle = VoiceActingStyle.NATURAL,
        sceneContext: String? = null,
        globalLanguageTag: String? = "auto"
    ): ActingDirectionResult {
        val explicitEmotion = extractExplicitEmotionTag(rawDialogue)
        val geminiText = prepareDialogueForGeminiTts(rawDialogue)
        val fallbackText = prepareDialogueForFallbackTts(rawDialogue)
        val combined = listOfNotNull(explicitEmotion, fallbackText, sceneContext).joinToString(" ").lowercase()

        val prompt = when {
            explicitEmotion != null && isExplicitKeywordMatch(explicitEmotion) ->
                actingPromptForEmotion(explicitEmotion)
            explicitEmotion != null ->
                "Expressive, natural cinematic delivery with a $explicitEmotion tone"
            CHASE_URGENCY_KEYWORDS.any { it in combined } ->
                "Urgent, excited, slightly fast-paced tone"
            PRAISE_HAPPY_KEYWORDS.any { it in combined } ->
                "Proud, smiling, warm tone"
            NIGHT_GOODBYE_KEYWORDS.any { it in combined } ->
                "Soft, calm, peaceful evening tone"
            MORNING_KEYWORDS.any { it in combined } ->
                "Warm, cheerful, energetic morning tone"
            else -> when (defaultStyle) {
                VoiceActingStyle.CHEERFUL -> "Warm, cheerful, energetic tone"
                VoiceActingStyle.DRAMATIC -> "Rich, dramatic storyteller tone with natural pauses"
                VoiceActingStyle.WHISPERED -> "Quiet, intimate, gentle whispered tone"
                VoiceActingStyle.ANGRY -> "Intense, firm, agitated tone"
                VoiceActingStyle.SCARED -> "Tense, breathless, anxious tone"
                VoiceActingStyle.EMOTIONAL -> "Heartfelt, tender, emotional tone"
                VoiceActingStyle.NEWS_ANCHOR -> "Crisp, clear, composed broadcast tone"
                VoiceActingStyle.NATURAL -> "Natural, warm, conversational storytelling tone"
            }
        }

        val resolvedLang = HindiTextProcessor.resolveScriptLanguage(fallbackText, globalLanguageTag)
        return ActingDirectionResult(
            actingPrompt = prompt,
            explicitEmotionTag = explicitEmotion,
            geminiText = geminiText.ifBlank { fallbackText },
            fallbackText = fallbackText,
            resolvedLanguageTag = resolvedLang
        )
    }

    fun buildGeminiSpeechPrompt(
        characterName: String,
        direction: ActingDirectionResult
    ): String {
        val profile = VoiceCastCatalog.voiceCastProfileFor(characterName, direction.resolvedLanguageTag)
        return buildString {
            append("Perform the following dialogue line as a professional voice actor ")
            append("for the character $characterName (voice: ${profile.geminiVoiceName}, language: ${direction.resolvedLanguageTag}). ")
            append("Style direction: ${direction.actingPrompt}. ")
            append("Do not read stage directions or extra commentary. Speak only the line below with natural pacing and emotion:\n")
            append(direction.geminiText)
        }
    }

    private fun isExplicitKeywordMatch(emotion: String): Boolean {
        val lower = emotion.lowercase()
        return lower in listOf(
            "morning", "happy", "cheerful", "proud", "praise",
            "urgent", "chase", "excited", "angry", "sad",
            "night", "calm", "peaceful", "soft", "whisper"
        )
    }

    private fun actingPromptForEmotion(emotion: String): String {
        return when (emotion.lowercase().trim()) {
            "morning", "cheerful" -> "Warm, cheerful, energetic morning tone"
            "urgent", "chase", "excited" -> "Urgent, excited, slightly fast-paced tone"
            "proud", "praise", "happy" -> "Proud, smiling, warm tone"
            "night", "calm", "peaceful", "soft" -> "Soft, calm, peaceful evening tone"
            "sad" -> "Gentle, reflective, slightly subdued emotional tone"
            "angry" -> "Firm, intense, frustrated tone"
            "whisper" -> "Soft, quiet, intimate whispered tone"
            else -> "Expressive, natural cinematic delivery with a $emotion tone"
        }
    }
}
