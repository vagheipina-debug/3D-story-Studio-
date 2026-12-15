package com.example

import com.example.audio.HindiTextProcessor
import com.example.model.AmbiencePreset
import com.example.model.BgmMoodPreset
import com.example.model.VoiceActingStyle
import com.example.model.VoiceCastCatalog
import com.example.model.VoiceGender
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioUpgradeTest {

    @Test
    fun `unicode script routing detects devanagari and gujarati even under english global setting`() {
        assertEquals("hi-IN", HindiTextProcessor.resolveScriptLanguage("नमस्ते दोस्त!", "en-US"))
        assertEquals("gu-IN", HindiTextProcessor.resolveScriptLanguage("નમસ્તે મિત્રો!", "en-IN"))
        assertEquals("en-US", HindiTextProcessor.resolveScriptLanguage("Hello friend!", "en-US"))
        assertEquals("en-IN", HindiTextProcessor.resolveScriptLanguage("Hello friend!", "auto"))
    }

    @Test
    fun `cleanTextForTts strips metadata tags while preserving native punctuation`() {
        val raw = "[SCENE: Town Square] [SFX: WHOOSH] (excited) नमस्ते, तुम कैसे हो। <laugh> | audio: sheru_01.wav"
        val cleaned = HindiTextProcessor.cleanTextForTts(raw)
        assertEquals("नमस्ते, तुम कैसे हो।", cleaned)
    }

    @Test
    fun `pitch and rate clamping strictly enforces safe distortion-free limits`() {
        assertEquals(-4f, HindiTextProcessor.clampPitchHzOffset(-12f), 1e-4f)
        assertEquals(4f, HindiTextProcessor.clampPitchHzOffset(15f), 1e-4f)
        assertEquals(-10f, HindiTextProcessor.clampRatePercent(-25f), 1e-4f)
        assertEquals(12f, HindiTextProcessor.clampRatePercent(30f), 1e-4f)
    }

    @Test
    fun `per-actor default voice casting maps all hero and supporting characters accurately`() {
        assertEquals("hi-IN-MadhurNeural", VoiceCastCatalog.defaultVoiceIdFor("HERO", "hi-IN", VoiceGender.AUTO))
        assertEquals("hi-IN-MadhurNeural", VoiceCastCatalog.defaultVoiceIdFor("OFFICERSAM", "hi-IN", VoiceGender.AUTO))
        assertEquals("hi-IN-SwaraNeural", VoiceCastCatalog.defaultVoiceIdFor("MAYA", "hi-IN", VoiceGender.AUTO))
        assertEquals("hi-IN-SwaraNeural", VoiceCastCatalog.defaultVoiceIdFor("ALEX", "hi-IN", VoiceGender.AUTO))
        assertEquals("gu-IN-NiranjanNeural", VoiceCastCatalog.defaultVoiceIdFor("SHERU", "gu-IN", VoiceGender.AUTO))
        assertEquals("gu-IN-DhwaniNeural", VoiceCastCatalog.defaultVoiceIdFor("MAYA", "gu-IN", VoiceGender.AUTO))
        assertEquals("en-IN-PrabhatNeural", VoiceCastCatalog.defaultVoiceIdFor("LEO", "en-IN", VoiceGender.AUTO))
        assertEquals("en-IN-NeerjaNeural", VoiceCastCatalog.defaultVoiceIdFor("MAYA", "en-IN", VoiceGender.AUTO))
        assertEquals("en-US-AndrewNeural", VoiceCastCatalog.defaultVoiceIdFor("HERO", "en-US", VoiceGender.AUTO))
        assertEquals("en-US-AvaNeural", VoiceCastCatalog.defaultVoiceIdFor("ALEX", "en-US", VoiceGender.AUTO))
    }

    @Test
    fun `audio mixer catalogs contain all requested languages moods ambience and acting styles`() {
        assertEquals(10, VoiceCastCatalog.SUPPORTED_LANGUAGES.size)
        assertEquals(10, BgmMoodPreset.entries.size)
        assertEquals(8, AmbiencePreset.entries.size)
        assertEquals(8, VoiceActingStyle.entries.size)
        assertTrue(VoiceCastCatalog.recommendedRateOffsetPercent("OFFICERSAM") == -6f)
    }
}
