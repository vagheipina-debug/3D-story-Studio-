package com.example

import com.example.audio.AudioMasteringDsp
import com.example.audio.VoiceActingDirector
import com.example.model.AmbiencePreset
import com.example.model.BgmMoodPreset
import com.example.model.EnvironmentPreset
import com.example.model.ExportSettings
import com.example.model.VoiceCastCatalog
import com.example.model.VoiceGender
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt

class AudioMasteringPipelineTest {

    @Test
    fun actingDirectionsInferFromHindiAndEnglishContext() {
        val morning = VoiceActingDirector.inferActingDirection("सुप्रभात दोस्तों! आज मौसम कमाल है।")
        assertTrue(
            morning.actingPrompt.contains("morning", ignoreCase = true) ||
                morning.actingPrompt.contains("proud", ignoreCase = true)
        )

        val chase = VoiceActingDirector.inferActingDirection("रुको! वह भाग गया, दौड़कर पकड़ो!")
        assertEquals("Urgent, excited, slightly fast-paced tone", chase.actingPrompt)

        val praise = VoiceActingDirector.inferActingDirection("शाबाश! तुमने कमाल कर दिया।")
        assertEquals("Proud, smiling, warm tone", praise.actingPrompt)

        val night = VoiceActingDirector.inferActingDirection("शुभ रात्रि, सूरज ढलने लगा है।")
        assertEquals("Soft, calm, peaceful evening tone", night.actingPrompt)
    }

    @Test
    fun vocalTagsPreservedForGeminiAndStrippedForFallback() {
        val raw = "[SCENE: Park] [CAM: CloseUp] [SFX: GASP] [EMOTE: HAPPY] " +
            "अरे <gasp> यह तो कमाल हो गया! <short pause> <laugh>"
        val gemini = VoiceActingDirector.prepareDialogueForGeminiTts(raw)
        val fallback = VoiceActingDirector.prepareDialogueForFallbackTts(raw)

        assertTrue(gemini.contains("<gasp>"))
        assertTrue(gemini.contains("<short pause>"))
        assertTrue(gemini.contains("<laugh>"))
        assertFalse(gemini.contains("[SCENE:"))
        assertFalse(gemini.contains("[CAM:"))
        assertFalse(gemini.contains("[SFX:"))
        assertFalse(gemini.contains("[EMOTE:"))

        assertFalse(fallback.contains("<gasp>"))
        assertFalse(fallback.contains("<laugh>"))
        assertFalse(fallback.contains("[SCENE:"))
    }

    @Test
    fun distinctPerCharacterGeminiAndEdgeProfiles() {
        val hero = VoiceCastCatalog.voiceCastProfileFor("HERO", "hi-IN", VoiceGender.MALE)
        val aarav = VoiceCastCatalog.voiceCastProfileFor("AARAV", "hi-IN", VoiceGender.MALE)
        val rohan = VoiceCastCatalog.voiceCastProfileFor("ROHAN", "hi-IN", VoiceGender.MALE)
        val leo = VoiceCastCatalog.voiceCastProfileFor("LEO", "hi-IN", VoiceGender.MALE)
        val maya = VoiceCastCatalog.voiceCastProfileFor("MAYA", "hi-IN", VoiceGender.FEMALE)
        val sam = VoiceCastCatalog.voiceCastProfileFor("OFFICERSAM", "hi-IN", VoiceGender.MALE)

        assertEquals("Charon", hero.geminiVoiceName)
        assertEquals("Charon", aarav.geminiVoiceName)
        assertEquals("Puck", rohan.geminiVoiceName)
        assertEquals("Puck", leo.geminiVoiceName)
        assertEquals("Kore", maya.geminiVoiceName)
        assertEquals("Fenrir", sam.geminiVoiceName)

        // Ensure back-to-back male speakers never have identical Gemini voice names or Edge prosody
        assertNotEquals(hero.geminiVoiceName, rohan.geminiVoiceName)
        assertNotEquals(hero.geminiVoiceName, sam.geminiVoiceName)
        assertNotEquals(rohan.geminiVoiceName, sam.geminiVoiceName)
        assertNotEquals(hero.edgePitchHz, rohan.edgePitchHz)
        assertNotEquals(rohan.edgeRatePct, sam.edgeRatePct)
    }

    @Test
    fun resampleAndSilencePaddingProduce48kHzWith120msBuffers() {
        val input24k = ShortArray(24000) { i ->
            (sin(2.0 * PI * 440.0 * i / 24000.0) * 10000.0).toInt().toShort()
        }
        val mastered = AudioMasteringDsp.masterDialogueClipPcm16(
            rawSamples = input24k,
            srcSampleRate = 24000,
            targetSampleRate = 48000,
            applyDeEsser = true,
            roomAmbienceWet = 0.06f,
            padMs = 120
        )
        val expectedPadSamples = (48000 * 120) / 1000 // 5760 each side
        val expectedTotal = 48000 + expectedPadSamples * 2
        assertEquals(expectedTotal, mastered.size)
        // Leading and trailing padding samples are strictly silent
        assertEquals(0, mastered[0].toInt())
        assertEquals(0, mastered[expectedPadSamples - 1].toInt())
        assertEquals(0, mastered[mastered.lastIndex].toInt())
    }

    @Test
    fun peakingDeEsserAttenuates6500HzSibilance() {
        val sr = 48000
        val sib = FloatArray(sr / 10) { i -> sin(2.0 * PI * 6500.0 * i / sr).toFloat() * 0.5f }
        val filtered = AudioMasteringDsp.applyPeakingDeEsser(sib, sr, 6500.0, -2.5, 2.0)

        fun rms(arr: FloatArray): Double {
            var sum = 0.0
            for (v in arr) sum += v * v
            return sqrt(sum / arr.size)
        }
        assertTrue(rms(filtered) < rms(sib) * 0.85)
    }

    @Test
    fun autoDuckingLowersBgmTo18PercentDuringDialogueAndSwellsTo60InPauses() {
        val windows = listOf(2.0f to 5.0f)
        val inPause = AudioMasteringDsp.computeAutoDuckGain(0.5f, windows, pauseGain = 0.60f, duckedGain = 0.18f, rampSec = 0.15f)
        val inSpeech = AudioMasteringDsp.computeAutoDuckGain(3.0f, windows, pauseGain = 0.60f, duckedGain = 0.18f, rampSec = 0.15f)
        val midRamp = AudioMasteringDsp.computeAutoDuckGain(1.925f, windows, pauseGain = 0.60f, duckedGain = 0.18f, rampSec = 0.15f)

        assertEquals(0.60f, inPause, 0.001f)
        assertEquals(0.18f, inSpeech, 0.001f)
        assertTrue(midRamp in 0.18f..0.60f)
    }

    @Test
    fun exportDefaultsTo192KbpsAacAndMoodBgmPresetsExist() {
        assertEquals(192, ExportSettings().audioBitrateKbps)
        assertEquals(AmbiencePreset.FOUNTAIN_WATER, AudioMasteringDsp.resolveAmbienceForEnvironment(AmbiencePreset.AUTO_FROM_SCENE, EnvironmentPreset.PARK))
        assertEquals(AmbiencePreset.NIGHT_CRICKETS, AudioMasteringDsp.resolveAmbienceForEnvironment(AmbiencePreset.AUTO_FROM_SCENE, EnvironmentPreset.CITY_STREET))
        assertTrue(BgmMoodPreset.MORNING_TOWN.defaultGain > 0f)
        assertTrue(BgmMoodPreset.PLAYFUL_CHASE.defaultGain > 0f)
        assertTrue(BgmMoodPreset.EVENING_CALM.defaultGain > 0f)
        assertTrue(BgmMoodPreset.NIGHT_LULLABY.defaultGain > 0f)
    }
}
