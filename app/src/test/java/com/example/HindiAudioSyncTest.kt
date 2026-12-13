package com.example

import com.example.audio.AudioStudioEngine
import com.example.audio.HindiTextProcessor
import com.example.data.CharacterCatalog
import com.example.data.SampleProjectFactory
import com.example.engine3d.SceneEvaluator
import com.example.model.AudioAsset
import com.example.model.AudioCategory
import com.example.model.CharacterPresetType
import com.example.model.LipSyncSettings
import com.example.model.TrackType
import com.example.model.VoiceGender
import com.example.script.ScriptEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.Normalizer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class HindiAudioSyncTest {

    @Test
    fun hindiPreprocessingNormalizesNfcStripsTagsTransliteratesHinglishAndGuardsProsody() {
        // 1. Decomposed Devanagari nuqta (क + ़ -> क़) + stage direction tag
        val decomposed = "[CAM: Close-Up, target=SHERU] राजू, सच बताओ! क\u093Cया हाल है?"
        val p1 = HindiTextProcessor.preprocessForTts(
            rawText = decomposed,
            voiceLanguageTag = "en-US", // Intentionally wrong voice tag — must force hi-IN!
            activeProjectLangCode = "hi"
        )
        assertTrue(p1.isHindi)
        assertEquals("hi-IN", p1.resolvedLanguageTag)
        assertFalse("Stage tag [...] must be stripped", p1.spokenText.contains("[CAM"))
        assertEquals(Normalizer.normalize(p1.spokenText, Normalizer.Form.NFC), p1.spokenText)

        // 2. Romanized Hinglish in Hindi mode -> automatically transliterated to Devanagari
        val hinglish = "[pause] Arre Sheru bhai, bilkul taiyar hai! Dekho mera kaam."
        val p2 = HindiTextProcessor.preprocessForTts(
            rawText = hinglish,
            voiceLanguageTag = "en-IN", // Must NEVER stay en-IN for Hindi mode!
            activeProjectLangCode = "hi"
        )
        assertTrue(p2.isHindi)
        assertTrue(p2.wasTransliterated)
        assertEquals("hi-IN", p2.resolvedLanguageTag)
        assertTrue("Transliterated output must contain Devanagari: ${p2.spokenText}", HindiTextProcessor.containsDevanagari(p2.spokenText))
        assertFalse("Stage tag must not leak into Hinglish TTS", p2.spokenText.contains("[pause]"))
        assertTrue("Expected शेरू in '${p2.spokenText}'", p2.spokenText.contains("शेरू"))
        assertTrue("Expected तैयार in '${p2.spokenText}'", p2.spokenText.contains("तैयार"))

        // 3. Male/Female native neural Hindi voice mapping
        val maleGender = HindiTextProcessor.resolveEffectiveGender(VoiceGender.AUTO, CharacterPresetType.MALE)
        val femaleGender = HindiTextProcessor.resolveEffectiveGender(VoiceGender.AUTO, CharacterPresetType.FEMALE)
        assertEquals("hi-IN-MadhurNeural", HindiTextProcessor.neuralHindiVoiceLabel(maleGender))
        assertEquals("hi-IN-SwaraNeural", HindiTextProcessor.neuralHindiVoiceLabel(femaleGender))

        // 4. Safe Hindi rate & pitch defaults and clamping (±12% pitch / ±10% rate)
        assertEquals(1.0f, HindiTextProcessor.HINDI_DEFAULT_PITCH, 0.001f)
        assertEquals(1.0f, HindiTextProcessor.HINDI_DEFAULT_RATE, 0.001f)
        assertEquals(0.88f, HindiTextProcessor.safeHindiPitch(0.55f), 0.001f)
        assertEquals(1.12f, HindiTextProcessor.safeHindiPitch(1.65f), 0.001f)
        assertEquals(0.90f, HindiTextProcessor.safeHindiSpeechRate(0.60f), 0.001f)
        assertEquals(1.10f, HindiTextProcessor.safeHindiSpeechRate(1.50f), 0.001f)
    }

    @Test
    fun sampleThreeLineHindiDialogueGeneratesTrimmedAudioExactMsDurationsAndZeroDriftSync() {
        val sr = AudioStudioEngine.MIX_SAMPLE_RATE
        val base = SampleProjectFactory.createTownSquareShowdown(emptyList())
        val priya = CharacterCatalog.ALL_ENTRIES
            .first { it.scriptName == "PRIYA" }
            .toCharacterProfile(resolvedName = "PRIYA", x = 0f, z = -1.2f)
        val cast = base.characters + priya

        // 3-line Hindi dialogue (Devanagari + Romanized Hinglish + Female Devanagari)
        data class TakeSpec(
            val actor: String,
            val fileName: String,
            val rawDialogue: String,
            val voiceSpeechSec: Double,
            val leadingSilenceSec: Double,
            val trailingSilenceSec: Double,
            val preset: CharacterPresetType
        )

        val takes = listOf(
            TakeSpec("SHERU", "sheru_01.wav", "[CAM: Close-Up] राजू, सच बताओ! क्या तुमने कहानी तैयार कर ली?", 1.85, 0.42, 0.36, CharacterPresetType.MALE),
            TakeSpec("RAJU", "raju_01.wav", "Arre Sheru bhai, bilkul taiyar hai! Dekho mera naya plan.", 1.52, 0.38, 0.40, CharacterPresetType.STUDENT),
            TakeSpec("PRIYA", "priya_01.wav", "वाह दोस्तों! चलो अब सीन शुरू करते हैं।", 1.38, 0.35, 0.32, CharacterPresetType.FEMALE)
        )

        val audioAssets = takes.map { t ->
            val processed = HindiTextProcessor.preprocessForTts(t.rawDialogue, "hi-IN", "hi")
            assertEquals("hi-IN", processed.resolvedLanguageTag)
            assertTrue(HindiTextProcessor.containsDevanagari(processed.spokenText))

            val rawPcm = synthesizePcmWithSilence(
                sampleRate = sr,
                leadingSilenceSec = t.leadingSilenceSec,
                speechSec = t.voiceSpeechSec,
                trailingSilenceSec = t.trailingSilenceSec
            )
            val (trimmed, leadingTrimmedMs) = AudioStudioEngine.trimSilencePcm(
                samples = rawPcm,
                sampleRate = sr,
                thresholdDb = AudioStudioEngine.SILENCE_THRESHOLD_DB
            )
            assertTrue("Expected leading silence (~${(t.leadingSilenceSec * 1000).toInt()}ms) to be trimmed, got ${leadingTrimmedMs}ms", leadingTrimmedMs >= 300L)

            val exactMs = AudioStudioEngine.computeExactDurationMs(trimmed.size, sr)
            val expectedMs = (t.voiceSpeechSec * 1000.0).toLong()
            assertTrue(
                "Trimmed duration ${exactMs}ms should match speech body ~${expectedMs}ms (±60ms)",
                abs(exactMs - expectedMs) <= 60L
            )

            val envelope = AudioStudioEngine.computeAmplitudeEnvelopeStatic(trimmed, sr, AudioStudioEngine.ENVELOPE_FPS)
            val words = AudioStudioEngine.alignWordTimingsToEnvelope(
                text = processed.displaySubtitleText,
                envelope = envelope,
                envelopeFps = AudioStudioEngine.ENVELOPE_FPS,
                totalDurationMs = exactMs
            )
            assertTrue("WordBoundary timings must cover every word in '${processed.displaySubtitleText}'", words.size >= 5)
            assertTrue("First word must start near 0.00s after silence trim", words.first().startMs <= 120L)
            assertTrue("Last word must end at or before exact trimmed duration", words.last().endMs <= exactMs)

            val gender = HindiTextProcessor.resolveEffectiveGender(VoiceGender.AUTO, t.preset)
            AudioAsset(
                fileName = t.fileName,
                displayName = "${t.actor}: ${processed.displaySubtitleText.take(20)}",
                category = AudioCategory.VOICE,
                localFilePath = "",
                durationSec = exactMs / 1000f,
                durationMs = exactMs,
                isTtsGenerated = true,
                generatedDialogueText = processed.displaySubtitleText,
                resolvedVoiceId = HindiTextProcessor.neuralHindiVoiceLabel(gender),
                amplitudeEnvelope = envelope,
                envelopeFps = AudioStudioEngine.ENVELOPE_FPS,
                wordTimings = words
            )
        }

        // Compile 3-line Hindi screenplay with configurable +0.25s pause buffer
        val pauseBuf = 0.25f
        val script = """
            [SCENE: Town Square, Sunset]
            [CAM: Close-Up, Static, target=SHERU, duration=4.0s]
            [SHERU, talk | audio: sheru_01.wav]: "${audioAssets[0].generatedDialogueText}"
            [CAM: Close-Up, Static, target=RAJU, duration=4.0s]
            [RAJU, talk | audio: raju_01.wav]: "${audioAssets[1].generatedDialogueText}"
            [CAM: Medium Shot, Static, target=PRIYA, duration=4.0s]
            [PRIYA, talk | audio: priya_01.wav]: "${audioAssets[2].generatedDialogueText}"
        """.trimIndent()

        val compiled = ScriptEngine.compile(script, cast, audioAssets, pauseBufferSec = pauseBuf)
        assertFalse("3-line Hindi script must compile with 0 errors: ${compiled.diagnostics}", compiled.hasErrors)
        assertEquals(0, compiled.warningCount)

        val dlgEvents = compiled.events.filter { it.trackType == TrackType.DIALOGUE }
        val camEvents = compiled.events.filter { it.trackType == TrackType.CAMERA }
        val subEvents = compiled.events.filter { it.trackType == TrackType.SUBTITLE }
        assertEquals(3, dlgEvents.size)
        assertEquals(3, camEvents.size)
        assertEquals(3, subEvents.size)

        // Verify ZERO DRIFT: each dialogue, subtitle, and camera cut locks to exact trimmed ms + 0.25s pause buffer
        var expectedStart = 0f
        for (i in 0 until 3) {
            val expectedDur = audioAssets[i].durationMs / 1000f
            assertEquals("Take $i start mismatch", expectedStart, dlgEvents[i].startTimeSec, 0.002f)
            assertEquals("Take $i duration must lock to exact trimmed audio", expectedDur, dlgEvents[i].durationSec, 0.002f)
            assertEquals("Subtitle $i duration must match exact audio", expectedDur, subEvents[i].durationSec, 0.002f)
            assertEquals("Camera $i start must match take $i", expectedStart, camEvents[i].startTimeSec, 0.002f)
            assertEquals(
                "Camera $i duration must lock to exact trimmed audio + pause buffer (not hardcoded 4.0s)",
                expectedDur + pauseBuf,
                camEvents[i].durationSec,
                0.005f
            )
            expectedStart += expectedDur + pauseBuf
        }

        // Verify active-speaker RMS + WordBoundary lip-sync, turn-to-speaker, and word highlighting
        val compiledProject = base.copy(
            characters = cast,
            audioAssets = audioAssets,
            timelineEvents = compiled.events,
            lipSyncSettings = LipSyncSettings(enabled = true, pauseBufferSec = pauseBuf)
        )

        // Sample mid-speech during Sheru's take (t = 0.65s)
        val frameSheru = SceneEvaluator.evaluate(compiledProject, timeSec = 0.65f)
        assertEquals("SHERU", frameSheru.activeSpeaker)
        assertTrue("Active Hindi word must be highlighted", frameSheru.activeWordStart >= 0 && frameSheru.activeWordEnd > frameSheru.activeWordStart)
        val sheruEval = frameSheru.characters.first { it.profile.name == "SHERU" }
        val rajuEval = frameSheru.characters.first { it.profile.name == "RAJU" }
        val priyaEval = frameSheru.characters.first { it.profile.name == "PRIYA" }
        assertTrue("Active speaker SHERU mouth must move via RMS lip-sync", sheruEval.mouthOpen > 0.1f)
        assertEquals("Non-speaker RAJU mouth must remain closed", 0f, rajuEval.mouthOpen, 0.0001f)
        assertEquals("Non-speaker PRIYA mouth must remain closed", 0f, priyaEval.mouthOpen, 0.0001f)
        assertTrue("Listener RAJU should turn toward SHERU", abs(rajuEval.rotationY - cast[1].rotationY) > 1f)

        // Verify Priya's take has Female Swara voice ID mapped
        assertNotNull(audioAssets[2].resolvedVoiceId)
        assertEquals("hi-IN-SwaraNeural", audioAssets[2].resolvedVoiceId)
    }

    private fun synthesizePcmWithSilence(
        sampleRate: Int,
        leadingSilenceSec: Double,
        speechSec: Double,
        trailingSilenceSec: Double
    ): ShortArray {
        val leadN = (leadingSilenceSec * sampleRate).toInt()
        val speechN = (speechSec * sampleRate).toInt()
        val trailN = (trailingSilenceSec * sampleRate).toInt()
        val out = ShortArray(leadN + speechN + trailN)
        // Tiny sub -60 dB noise floor in silence regions
        for (i in 0 until leadN) out[i] = ((i % 3) - 1).toShort()
        // Speech syllables (modulated formant wave at ~4.5 Hz syllable cadence)
        for (i in 0 until speechN) {
            val t = i.toDouble() / sampleRate
            val syll = 0.35 + 0.65 * abs(sin(2.0 * PI * 4.2 * t))
            val wave = (sin(2.0 * PI * 185.0 * t) + 0.45 * sin(2.0 * PI * 370.0 * t)) * 0.45 * syll
            out[leadN + i] = (wave.coerceIn(-0.95, 0.95) * Short.MAX_VALUE).toInt().toShort()
        }
        for (i in 0 until trailN) out[leadN + speechN + i] = ((i % 3) - 1).toShort()
        return out
    }
}
