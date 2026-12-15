package com.example

import com.example.audio.AudioMasteringDsp
import com.example.audio.AudioStudioEngine
import com.example.audio.DecodedPcmAudio
import com.example.data.CharacterRegistry
import com.example.model.TrackType
import com.example.script.ExternalAiImportParser
import com.example.script.ScriptEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase1StabilityAndParserTest {

    @Test
    fun pcmByteLruCacheEvictsLeastRecentlyUsedAndHonorsByteCap() {
        // 100 bytes max -> holds 50 Short samples total
        val cache = AudioStudioEngine.PcmByteLruCache(maxBytes = 100L)
        fun entry(samples: ShortArray) = AudioStudioEngine.CachedPcmEntry(
            lastModified = 1L,
            lengthBytes = samples.size.toLong() * 2L,
            audio = DecodedPcmAudio(AudioStudioEngine.MIX_SAMPLE_RATE, samples)
        )
        val clipA = entry(ShortArray(20) { 1 }) // 40 bytes
        val clipB = entry(ShortArray(20) { 2 }) // 40 bytes
        val clipC = entry(ShortArray(20) { 3 }) // 40 bytes

        cache.put("a", clipA)
        cache.put("b", clipB)
        assertEquals(80L, cache.sizeBytes())

        // Touch "a" so "b" becomes least-recently-used
        assertNotNull(cache.get("a"))

        // Adding "c" (40 bytes) must evict "b", keeping "a" and "c" (80 bytes <= 100 bytes)
        cache.put("c", clipC)
        assertTrue(cache.sizeBytes() <= 100L)
        assertNotNull(cache.get("a"))
        assertNull(cache.get("b"))
        assertNotNull(cache.get("c"))

        // Oversized entry (> maxBytes) should not crash or exceed cap
        val oversized = entry(ShortArray(80) { 9 }) // 160 bytes
        cache.put("huge", oversized)
        assertNull(cache.get("huge"))
        assertTrue(cache.sizeBytes() <= 100L)

        cache.clear()
        assertEquals(0L, cache.sizeBytes())
    }

    @Test
    fun indexedDialogueWindowsMatchLinearDuckingAndScaleCleanly() {
        val rawWindows = mutableListOf(
            // Overlapping & unsorted windows to verify sorting + merging
            5.0f to 7.0f,
            1.0f to 3.0f,
            2.5f to 4.0f
        )
        // Add 500 more dialogue windows further down the timeline
        for (i in 0 until 500) {
            val s = 10.0f + i * 3.0f
            rawWindows.add(s to (s + 1.2f))
        }

        val indexed = AudioMasteringDsp.indexDialogueWindows(rawWindows)
        // [1.0, 3.0] and [2.5, 4.0] must merge into [1.0, 4.0]
        assertEquals(502, indexed.size)
        assertEquals(1.0f, indexed.starts[0], 0.0001f)
        assertEquals(4.0f, indexed.ends[0], 0.0001f)
        assertTrue(indexed.contains(3.5f))
        assertFalse(indexed.contains(4.5f))

        val cursor = IntArray(1)
        val sampleTimes = listOf(0.2f, 0.90f, 1.0f, 2.75f, 4.10f, 4.6f, 5.5f, 10.6f, 500.5f, 1505.0f)
        for (t in sampleTimes) {
            val legacy = AudioMasteringDsp.computeAutoDuckGain(
                timelineSec = t,
                dialogueWindows = rawWindows,
                duckedGain = 0.28f
            )
            val binary = AudioMasteringDsp.computeAutoDuckGain(
                timelineSec = t,
                indexedWindows = indexed,
                duckedGain = 0.28f
            )
            val sequential = AudioMasteringDsp.computeAutoDuckGainSequential(
                timelineSec = t,
                indexedWindows = indexed,
                cursor = cursor,
                duckedGain = 0.28f
            )
            assertEquals("Binary ducking mismatch at t=$t", legacy, binary, 0.001f)
            assertEquals("Sequential ducking mismatch at t=$t", legacy, sequential, 0.001f)
        }
    }

    @Test
    fun scriptEngineParsesCurlyQuotesEscapedQuotesAndInlineComments() {
        val script = """
            [SCENE: Town Square, Sunset] // opening wide shot
            [RAJU, happy]: “Look! He said \"run\" right now!” // dramatic beat
            [MAYA, talk]: "Don't worry, \"hero\"!" // punchline
            [ACTION: RAJU -> RUN, holding=“jalebi box”] // movement note
        """.trimIndent()

        val result = ScriptEngine.compile(
            scriptText = script,
            characters = emptyList(),
            audioAssets = emptyList(),
            autoSpawnMissing = true
        )

        assertEquals(
            "Expected zero syntax errors but got: ${result.diagnostics}",
            0,
            result.errorCount
        )
        val subtitles = result.events
            .filter { it.trackType == TrackType.SUBTITLE }
            .mapNotNull { it.subtitleText }
        assertEquals(2, subtitles.size)
        assertEquals("""Look! He said "run" right now!""", subtitles[0])
        assertEquals("""Don't worry, "hero"!""", subtitles[1])
    }

    @Test
    fun scriptEngineStillFlagsUnclosedDialogueQuote() {
        val broken = """
            [SCENE: Town Square, Day]
            [RAJU, talk]: "Missing closing quote here
        """.trimIndent()

        val result = ScriptEngine.compile(
            scriptText = broken,
            characters = emptyList(),
            audioAssets = emptyList(),
            autoSpawnMissing = true
        )
        assertTrue("Expected error for unclosed quote", result.errorCount >= 1)
    }

    @Test
    fun externalAiParserAndRegistrySupportUnicodeAndHyphenatedSpeakers() {
        assertEquals("शेरू", CharacterRegistry.toCanonicalScriptName("शेरू"))
        assertEquals("રાજુ", CharacterRegistry.toCanonicalScriptName("રાજુ"))
        assertEquals("AUNTIE_PADMA", CharacterRegistry.toCanonicalScriptName("Auntie-Padma"))

        val aiScript = """
            ## DIALOGUE
            [00:00 - 00:03] शेरू (excited): “अरे दोस्त, जल्दी चलो!” // Hindi beat
            [00:03 - 00:06] રાજુ (happy): "ચાલો મેળામાં જઈએ!"
            [00:06 - 00:09] Auntie-Padma (angry): "Hey! Come back here!"
        """.trimIndent()

        val parsed = ExternalAiImportParser.parse(
            rawText = aiScript,
            existingCharacters = emptyList()
        )

        assertEquals(3, parsed.dialogueLines.size)
        assertEquals("शेरू", parsed.dialogueLines[0].speakerName)
        assertEquals("अरे दोस्त, जल्दी चलो!", parsed.dialogueLines[0].text)
        assertEquals("રાજુ", parsed.dialogueLines[1].speakerName)
        assertEquals("ચાલો મેળામાં જઈએ!", parsed.dialogueLines[1].text)
        assertEquals("AUNTIE_PADMA", parsed.dialogueLines[2].speakerName)
        assertEquals("Hey! Come back here!", parsed.dialogueLines[2].text)
    }
}
