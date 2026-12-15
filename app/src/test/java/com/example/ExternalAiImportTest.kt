package com.example

import com.example.data.CharacterTextMatcher
import com.example.model.AiImportFocus
import com.example.model.CharacterProfile
import com.example.model.CharacterSpecies
import com.example.model.EnvironmentPreset
import com.example.model.HairStyle
import com.example.model.VoiceGender
import com.example.script.ExternalAiImportParser
import com.example.script.ScriptEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalAiImportTest {

    @Test
    fun parsesFullStructuredAiOutputAndCompilesCleanly() {
        val sample = """
            ## CHARACTERS
            - Name: Raju
              Visual style: Energetic young boy, blue jacket, backpack, short dark hair
              Personality: Curious, funny, cheerful
              Voice style: Fast bright male voice
              Keywords: student, sidekick

            - Name: Zora
              Visual style: Tall brave explorer wearing red jacket, sunglasses, bob hair
              Personality: Confident, clever
              Voice style: Warm clear female voice
              Keywords: adventurer, hero

            ## SCENES
            Scene 1: Town Square, Sunset
            Camera: Wide Establishing, Slow Push-In
            Action: Raju runs right excited
            SFX: WHOOSH

            Scene 2: Park, Day
            Camera: Medium Close-up, Left-to-Right Pan, target=Zora
            Action: Zora thinks carefully

            ## DIALOGUE
            [00:00 - 00:03] RAJU (excited): "Zora! I found the secret clue!"
            [00:03 - 00:06] ZORA (thinking): "Wait a second... let me see that map."
        """.trimIndent()

        val preview = ExternalAiImportParser.parse(sample, emptyList(), AiImportFocus.FULL_SCRIPT)

        assertFalse(preview.isEmpty)
        assertEquals(2, preview.characterMatches.size)
        assertEquals(2, preview.sceneCount)
        assertTrue(preview.cameraCount >= 2)
        assertEquals(2, preview.dialogueLines.size)
        assertEquals(EnvironmentPreset.TOWN_SQUARE, preview.sceneBeats.first { it.environment != null }.environment)
        assertEquals(0f, preview.dialogueLines[0].startTimeSec ?: -1f, 0.01f)
        assertEquals(3f, preview.dialogueLines[0].durationSec ?: -1f, 0.01f)

        val compiled = ScriptEngine.compile(
            scriptText = preview.generatedScriptText,
            characters = emptyList(),
            audioAssets = emptyList(),
            autoSpawnMissing = true
        )
        assertTrue("Expected compiled events to be non-empty", compiled.events.isNotEmpty())
        assertEquals("Expected zero script compilation errors", 0, compiled.errorCount)
    }

    @Test
    fun matchesExistingAndCatalogCharactersByDescription() {
        val existing = listOf(CharacterProfile(name = "SHERU", alias = "Sheru"))
        val existingCand = CharacterTextMatcher.parseCharacterBlock("Name: Sheru\nVisual style: Red jacket")
        assertNotNull(existingCand)
        val existingMatch = CharacterTextMatcher.matchCandidate(existingCand!!, existing)
        assertNotNull(existingMatch.existingMatch)
        assertEquals("SHERU", existingMatch.existingMatch?.name)
        assertTrue(existingMatch.confidenceScore >= 80)

        val animalCand = CharacterTextMatcher.parseCharacterBlock(
            "Name: Max\nVisual style: loyal golden dog puppy\nVoice style: playful male voice"
        )
        assertNotNull(animalCand)
        val animalMatch = CharacterTextMatcher.matchCandidate(animalCand!!, emptyList())
        assertEquals(CharacterSpecies.DOG, animalMatch.suggestedCustomProfile.species)
        assertNotNull(animalMatch.catalogMatch)
        assertEquals(CharacterSpecies.DOG, animalMatch.catalogMatch?.species)
    }

    @Test
    fun buildsCustomCharacterProfileFromVisualAndVoiceHints() {
        val cand = CharacterTextMatcher.parseCharacterBlock(
            """
            Name: Elena
            Visual style: green jacket, black glasses, bob hair
            Personality: confident, friendly
            Voice style: warm deep female voice, calm
            """.trimIndent()
        )
        assertNotNull(cand)
        val profile = CharacterTextMatcher.buildCustomProfileFromCandidate(cand!!)
        assertEquals("ELENA", profile.name)
        assertEquals(HairStyle.BOB, profile.hairStyle)
        assertEquals(VoiceGender.FEMALE, profile.voiceProfile.voiceGender)
        assertEquals("#2BB673", profile.shirtColorHex)
    }
}
