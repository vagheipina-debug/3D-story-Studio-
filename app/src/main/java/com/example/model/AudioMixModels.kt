package com.example.model

enum class BgmMoodPreset(val displayName: String, val defaultGain: Float) {
    NONE("None", 0f),
    MORNING_TOWN("Morning Town", 0.60f),
    PLAYFUL_CHASE("Playful Chase", 0.60f),
    EVENING_CALM("Evening Calm", 0.60f),
    NIGHT_LULLABY("Night Lullaby", 0.58f),
    COMEDY("Comedy Chase", 0.60f),
    SUSPENSE("Suspense", 0.60f),
    EMOTIONAL("Emotional Piano", 0.60f),
    ACTION("Action Hero", 0.64f),
    NIGHT("Night Ambience", 0.55f)
}

enum class AmbiencePreset(val displayName: String, val defaultGain: Float) {
    AUTO_FROM_SCENE("Auto from Scene", 0.12f),
    OFF("Off", 0f),
    TOWN_BIRDS("Town Birds", 0.12f),
    FOUNTAIN_WATER("Fountain Water", 0.12f),
    CITY_TRAFFIC("City Traffic", 0.12f),
    NIGHT_CRICKETS("Night Crickets", 0.12f),
    RAIN_WIND("Rain & Wind", 0.14f),
    INDOOR_ROOM("Indoor Room Tone", 0.10f)
}

enum class VoiceEngineMode(val displayName: String) {
    GEMINI_PRIMARY_WITH_FALLBACK("Gemini TTS + Fallback"),
    OFFLINE_ONLY("Offline TTS Only")
}

enum class VoiceActingStyle(val displayName: String) {
    NATURAL("Natural"),
    CHEERFUL("Cheerful"),
    DRAMATIC("Dramatic Storyteller"),
    WHISPERED("Whispered"),
    ANGRY("Angry Rant"),
    SCARED("Scared"),
    EMOTIONAL("Emotional"),
    NEWS_ANCHOR("News Anchor")
}

data class LanguageOption(
    val code: String,
    val label: String
)

data class VoiceCastProfile(
    val geminiVoiceName: String,
    val edgeVoiceName: String,
    val edgePitchHz: Float,
    val edgeRatePct: Float,
    val languageTag: String
)

data class StoryAudioMixSettings(
    val voiceEngineMode: VoiceEngineMode = VoiceEngineMode.GEMINI_PRIMARY_WITH_FALLBACK,
    val bgmMood: BgmMoodPreset = BgmMoodPreset.MORNING_TOWN,
    val bgmVolume: Float = 0.60f,
    val autoDuckingEnabled: Boolean = true,
    val duckedBgmGain: Float = 0.18f,
    val duckRampMs: Int = 150,
    val ambiencePreset: AmbiencePreset = AmbiencePreset.AUTO_FROM_SCENE,
    val ambienceVolume: Float = 0.12f,
    val deEsserEnabled: Boolean = true,
    val roomAmbienceWet: Float = 0.06f,
    val masterLimiterEnabled: Boolean = true,
    val limiterThresholdDb: Float = -14f,
    val limiterRatio: Float = 4f,
    val defaultActingStyle: VoiceActingStyle = VoiceActingStyle.NATURAL,
    val scriptLanguageTag: String = "auto"
)

/**
 * Per-actor voice casting profiles and supported storytelling languages.
 * Ensures back-to-back male and female speakers always have distinct voices.
 */
object VoiceCastCatalog {
    const val SILENCE_PADDING_MS = 120
    const val SAFE_PITCH_MIN_HZ = -4f
    const val SAFE_PITCH_MAX_HZ = 4f
    const val SAFE_RATE_MIN_PCT = -10f
    const val SAFE_RATE_MAX_PCT = 12f
    const val CLIP_TAIL_PAD_SEC = 0.30f

    val SUPPORTED_LANGUAGES: List<LanguageOption> = listOf(
        LanguageOption("auto", "Auto-Detect (Per Line)"),
        LanguageOption("hi-IN", "Hindi (hi-IN)"),
        LanguageOption("en-IN", "English - India (en-IN)"),
        LanguageOption("en-US", "English - US (en-US)"),
        LanguageOption("en-GB", "English - UK (en-GB)"),
        LanguageOption("gu-IN", "Gujarati (gu-IN)"),
        LanguageOption("mr-IN", "Marathi (mr-IN)"),
        LanguageOption("ta-IN", "Tamil (ta-IN)"),
        LanguageOption("te-IN", "Telugu (te-IN)"),
        LanguageOption("bn-IN", "Bengali (bn-IN)")
    )

    fun geminiVoiceFor(characterName: String, gender: VoiceGender = VoiceGender.MALE): String {
        return when (characterName.trim().uppercase()) {
            "HERO", "AARAV" -> "Charon"
            "ROHAN", "LEO" -> "Puck"
            "MAYA", "ALEX" -> "Kore"
            "OFFICERSAM" -> "Fenrir"
            else -> if (gender == VoiceGender.FEMALE) "Kore" else "Orus"
        }
    }

    fun voiceCastProfileFor(
        characterName: String,
        languageTag: String = "hi-IN",
        gender: VoiceGender = VoiceGender.MALE
    ): VoiceCastProfile {
        val (pitch, rate) = recommendedProsodyFor(characterName)
        return VoiceCastProfile(
            geminiVoiceName = geminiVoiceFor(characterName, gender),
            edgeVoiceName = defaultVoiceIdFor(characterName, languageTag, gender),
            edgePitchHz = pitch,
            edgeRatePct = rate,
            languageTag = languageTag
        )
    }

    fun defaultVoiceIdFor(
        characterName: String,
        languageTag: String,
        gender: VoiceGender
    ): String {
        val upper = characterName.trim().uppercase()
        val resolvedFemale = when (upper) {
            "MAYA", "ALEX", "PRIYA", "MEERA", "DIYA", "NISHA" -> true
            "HERO", "LEO", "OFFICERSAM", "SHERU", "RAJU", "ROHAN", "KABIR", "ARJUN", "AARAV" -> false
            else -> gender == VoiceGender.FEMALE
        }
        val lang = languageTag.trim().lowercase()
        return when {
            lang.startsWith("hi") -> if (resolvedFemale) "hi-IN-SwaraNeural" else "hi-IN-MadhurNeural"
            lang.startsWith("gu") -> if (resolvedFemale) "gu-IN-DhwaniNeural" else "gu-IN-NiranjanNeural"
            lang.startsWith("en-in") -> if (resolvedFemale) "en-IN-NeerjaNeural" else "en-IN-PrabhatNeural"
            else -> if (resolvedFemale) "en-US-AvaNeural" else "en-US-AndrewNeural"
        }
    }

    fun recommendedRateOffsetPercent(characterName: String): Float {
        return recommendedProsodyFor(characterName).second
    }

    /**
     * Returns Pair(pitchHzOffset, ratePercentOffset) strictly clamped to safe bounds
     * so male and female leads sound clearly distinct without robotic artifacts.
     */
    fun recommendedProsodyFor(characterName: String): Pair<Float, Float> {
        val (pitch, rate) = when (characterName.trim().uppercase()) {
            "HERO", "AARAV" -> -3f to -4f
            "ROHAN", "LEO" -> 4f to 7f
            "MAYA", "ALEX" -> 1f to 2f
            "OFFICERSAM" -> -4f to -6f
            else -> 0f to 0f
        }
        return pitch.coerceIn(SAFE_PITCH_MIN_HZ, SAFE_PITCH_MAX_HZ) to
            rate.coerceIn(SAFE_RATE_MIN_PCT, SAFE_RATE_MAX_PCT)
    }
}
