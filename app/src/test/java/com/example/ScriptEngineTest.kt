package com.example

import com.example.data.CharacterCatalog
import com.example.data.SampleProjectFactory
import com.example.engine3d.SceneEvaluator
import com.example.engine3d.ScenePaletteEngine
import com.example.engine3d.WorldGeometry
import com.example.model.AnimationEasing
import com.example.model.AnimationState
import com.example.model.AnimationStyle
import com.example.model.AudioAsset
import com.example.model.AudioCategory
import com.example.model.CameraMovement
import com.example.model.CameraPreset
import com.example.model.CharacterSpecies
import com.example.model.CharacterVoiceProfile
import com.example.model.CharacterVoiceSource
import com.example.model.DiagnosticSeverity
import com.example.model.EnvironmentPreset
import com.example.model.SceneColorPalette
import com.example.model.StoryProject
import com.example.model.StyleRenderConfig
import com.example.model.TimelineEvent
import com.example.model.TrackType
import com.example.script.ScriptAutoDirector
import com.example.script.ScriptEngine
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScriptEngineTest {

    private val demoAudio = listOf(
        AudioAsset(fileName = "sheru_01.wav", displayName = "sheru_01", category = AudioCategory.VOICE, localFilePath = "", durationSec = 2.35f),
        AudioAsset(fileName = "raju_01.wav", displayName = "raju_01", category = AudioCategory.VOICE, localFilePath = "", durationSec = 1.95f),
        AudioAsset(fileName = "gasp.wav", displayName = "gasp", category = AudioCategory.SFX, localFilePath = "", durationSec = 0.85f),
        AudioAsset(fileName = "sheru_02.wav", displayName = "sheru_02", category = AudioCategory.VOICE, localFilePath = "", durationSec = 2.25f),
        AudioAsset(fileName = "raju_02.wav", displayName = "raju_02", category = AudioCategory.VOICE, localFilePath = "", durationSec = 2.60f),
        AudioAsset(fileName = "bgm_town.wav", displayName = "bgm_town", category = AudioCategory.MUSIC, localFilePath = "", durationSec = 16.0f)
    )

    @Test
    fun flagshipScriptCompilesDeterministicallyWithoutErrors() {
        val project = SampleProjectFactory.createTownSquareShowdown(demoAudio)
        val run1 = ScriptEngine.compile(project.scriptText, project.characters, project.audioAssets)
        val run2 = ScriptEngine.compile(project.scriptText, project.characters, project.audioAssets)

        assertFalse("Flagship script should have zero errors: ${run1.diagnostics}", run1.hasErrors)
        assertEquals(run1.events.size, run2.events.size)
        assertTrue(run1.events.any { it.trackType == TrackType.SCENE && it.environment == EnvironmentPreset.TOWN_SQUARE })
        assertTrue(run1.events.any { it.trackType == TrackType.SCENE && it.environment == EnvironmentPreset.CITY_STREET })
        assertTrue(run1.events.any { it.trackType == TrackType.SUBTITLE && it.subtitleText?.contains("असली बॉस") == true })
        assertTrue(run1.events.any { it.trackType == TrackType.SFX && it.audioFileName == "gasp.wav" })

        val compiledProject = project.copy(timelineEvents = run1.events)
        val frameAt2s = SceneEvaluator.evaluate(compiledProject, timeSec = 2.0f)
        assertEquals(EnvironmentPreset.TOWN_SQUARE, frameAt2s.environment)
        assertEquals(2, frameAt2s.characters.size)
    }

    @Test
    fun validatorReportsUnknownCharactersMissingAudioAndSyntaxErrors() {
        val project = SampleProjectFactory.createTownSquareShowdown(demoAudio)
        val badScript = """
            [SCENE: Town Square, Sunset]
            [GHOST, idle]: "Unclosed quote
            [SHERU, backflip_9000 | audio: missing_voice.mp3]: "Hello"
            [CAM: Close-up, target=NOBODY]
            [UNKNOWNCMD: foo]
        """.trimIndent()

        val result = ScriptEngine.compile(badScript, project.characters, project.audioAssets)
        assertTrue(result.diagnostics.any { it.severity == DiagnosticSeverity.ERROR && (it.message.contains("Unclosed", ignoreCase = true) || it.message.contains("closing quotation", ignoreCase = true)) })
        assertTrue(result.diagnostics.any { it.severity == DiagnosticSeverity.ERROR && it.message.contains("Unknown character 'GHOST'") })
        assertTrue(result.diagnostics.any { it.severity == DiagnosticSeverity.ERROR && it.message.contains("Invalid animation 'backflip_9000'") })
        assertTrue(result.diagnostics.any { it.severity == DiagnosticSeverity.WARNING && it.message.contains("Missing audio file 'missing_voice.mp3'") })
        assertTrue(result.diagnostics.any { it.severity == DiagnosticSeverity.ERROR && it.message.contains("Invalid camera target 'NOBODY'") })
        assertTrue(result.diagnostics.any { it.severity == DiagnosticSeverity.ERROR && it.message.contains("Unsupported command 'UNKNOWNCMD'") })
    }

    @Test
    fun upgradedEnvironmentsPosesAndCinematicCamerasCompileAndEvaluate() {
        val project = SampleProjectFactory.createTownSquareShowdown(demoAudio)
        val upgradedScript = """
            [SCENE: Basketball Court, Sunset]
            [CAM: Dramatic Low Angle, Slow Push-In, target=SHERU, duration=2.5s]
            [SHERU, thinking, duration=1.5s]: "Let me think..."
            [RAJU, celebrate, duration=1.5s]: "We won!"
            [SCENE: Classroom, Indoor]
            [CAM: High Angle, Left-to-Right Pan, duration=2.0s]
            [SHERU, look left, duration=1.0s]
            [RAJU, look right, duration=1.0s]
            [SCENE: Mountain, Day]
            [SCENE: Village, Day]
            [SCENE: Modern City, Day]
            [SCENE: House Interior, Indoor]
        """.trimIndent()

        val compiled = ScriptEngine.compile(upgradedScript, project.characters, project.audioAssets)
        assertFalse("Upgraded script should have zero errors: ${compiled.diagnostics}", compiled.hasErrors)
        assertTrue(compiled.events.any { it.environment == EnvironmentPreset.BASKETBALL_COURT })
        assertTrue(compiled.events.any { it.environment == EnvironmentPreset.CLASSROOM })
        assertTrue(compiled.events.any { it.environment == EnvironmentPreset.MOUNTAIN })
        assertTrue(compiled.events.any { it.environment == EnvironmentPreset.VILLAGE })
        assertTrue(compiled.events.any { it.environment == EnvironmentPreset.MODERN_CITY })
        assertTrue(compiled.events.any { it.environment == EnvironmentPreset.HOUSE_INTERIOR })
        assertTrue(compiled.events.any { it.animation == AnimationState.THINKING })
        assertTrue(compiled.events.any { it.animation == AnimationState.CELEBRATE })
        assertTrue(compiled.events.any { it.animation == AnimationState.LOOK_LEFT })
        assertTrue(compiled.events.any { it.animation == AnimationState.LOOK_RIGHT })
        assertTrue(compiled.events.any { it.cameraPreset == CameraPreset.DRAMATIC_LOW_ANGLE && it.cameraMovement == CameraMovement.SLOW_PUSH_IN })
        assertTrue(compiled.events.any { it.cameraPreset == CameraPreset.HIGH_ANGLE && it.cameraMovement == CameraMovement.PAN_LEFT_TO_RIGHT })

        // Verify all 16 environments produce valid geometry + 2.5D foreground cutouts
        for (env in EnvironmentPreset.entries) {
            val parts = WorldGeometry.buildEnvironment(env)
            assertTrue("Environment ${env.displayName} must contain world geometry", parts.isNotEmpty())
            val fgParts = WorldGeometry.build25DForegroundFrame(env)
            assertTrue("2.5D foreground frame must contain framing cutouts", fgParts.isNotEmpty())
        }
    }

    @Test
    fun colorPaletteAndEasingMotionEvaluateDeterministically() {
        val base = SampleProjectFactory.createTownSquareShowdown(demoAudio)
            .copy(styleConfig = StyleRenderConfig(animationStyle = AnimationStyle.CEL_TOON_3D))

        val neon = ScenePaletteEngine.applyPalette(base, SceneColorPalette.NEON_NIGHT)
        assertEquals(SceneColorPalette.NEON_NIGHT, neon.colorPalette)
        assertNotNull(neon.lighting.skyTopColorHex)
        assertNotNull(neon.lighting.groundColorHex)
        assertNotNull(neon.lighting.backgroundColorHex)
        assertEquals("#050712", neon.styleConfig.outlineColorHex)

        // Verify easing & holdPose affect character pose deterministically
        val poseEvent = TimelineEvent(
            trackType = TrackType.CHARACTER,
            label = "SHERU: Celebrate",
            startTimeSec = 0f,
            durationSec = 2f,
            characterName = "SHERU",
            animation = AnimationState.CELEBRATE,
            easing = AnimationEasing.SNAPPY_CARTOON,
            movementIntensity = 1.4f,
            holdPose = false
        )
        val heldEvent = poseEvent.copy(holdPose = true)

        val movingProject = neon.copy(timelineEvents = listOf(poseEvent))
        val heldProject = neon.copy(timelineEvents = listOf(heldEvent))

        val frameA = SceneEvaluator.evaluate(movingProject, timeSec = 0.25f)
        val frameB = SceneEvaluator.evaluate(movingProject, timeSec = 0.95f)
        val heldA = SceneEvaluator.evaluate(heldProject, timeSec = 0.25f)
        val heldB = SceneEvaluator.evaluate(heldProject, timeSec = 0.95f)

        assertEquals(AnimationStyle.CEL_TOON_3D, frameA.styleConfig.animationStyle)
        assertNotEquals(frameA.characters.first().pose.bobY, frameB.characters.first().pose.bobY)
        assertEquals(heldA.characters.first().pose.bobY, heldB.characters.first().pose.bobY, 0.0001f)
    }

    @Test
    fun characterVoicesSupportUploadedAndOfflineTtsProfiles() {
        val base = SampleProjectFactory.createTownSquareShowdown(demoAudio)
        val sheru = base.characters[0]
        val raju = base.characters[1]

        val uploadedVoice = AudioAsset(
            fileName = "sheru_custom.mp3",
            displayName = "sheru_custom",
            category = AudioCategory.VOICE,
            localFilePath = "/tmp/sheru_custom.mp3",
            durationSec = 2.1f,
            assignedCharacterId = sheru.id,
            isTtsGenerated = false,
            amplitudeEnvelope = List(42) { idx -> if (idx % 2 == 0) 0.65f else 0.1f }
        )
        val ttsVoice = AudioAsset(
            fileName = "tts_raju_demo.wav",
            displayName = "RAJU TTS",
            category = AudioCategory.VOICE,
            localFilePath = "/tmp/tts_raju_demo.wav",
            durationSec = 1.8f,
            assignedCharacterId = raju.id,
            isTtsGenerated = true,
            generatedDialogueText = "Watch out Sheru!",
            amplitudeEnvelope = List(36) { idx -> if (idx % 3 == 0) 0.72f else 0.05f }
        )

        val updatedProject = base.copy(
            audioAssets = base.audioAssets + listOf(uploadedVoice, ttsVoice),
            characters = listOf(
                sheru.copy(
                    voiceProfile = CharacterVoiceProfile(
                        source = CharacterVoiceSource.UPLOADED,
                        voiceAssetId = uploadedVoice.id
                    )
                ),
                raju.copy(
                    voiceProfile = CharacterVoiceProfile(
                        source = CharacterVoiceSource.TTS_OFFLINE,
                        voiceAssetId = ttsVoice.id,
                        ttsLanguageTag = "en-US",
                        ttsPitch = 1.25f,
                        ttsSpeechRate = 1.1f,
                        lastDialogueText = "Watch out Sheru!"
                    )
                )
            )
        )

        // Verify Moshi JSON serialization round-trip preserves distinct character voices & TTS metadata
        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        val adapter = moshi.adapter(StoryProject::class.java)
        val encoded = adapter.toJson(updatedProject)
        val decoded = requireNotNull(adapter.fromJson(encoded))

        assertEquals(CharacterVoiceSource.UPLOADED, decoded.characters[0].voiceProfile.source)
        assertEquals(uploadedVoice.id, decoded.characters[0].voiceProfile.voiceAssetId)
        assertEquals(CharacterVoiceSource.TTS_OFFLINE, decoded.characters[1].voiceProfile.source)
        assertEquals(ttsVoice.id, decoded.characters[1].voiceProfile.voiceAssetId)
        assertEquals(1.25f, decoded.characters[1].voiceProfile.ttsPitch, 0.001f)
        assertEquals("Watch out Sheru!", decoded.characters[1].voiceProfile.lastDialogueText)
        assertTrue(decoded.audioAssets.first { it.id == ttsVoice.id }.isTtsGenerated)
        assertFalse(decoded.audioAssets.first { it.id == uploadedVoice.id }.isTtsGenerated)

        // Verify script & timeline compile cleanly against both uploaded & offline TTS voice files
        val voiceScript = """
            [SCENE: Town Square, Sunset]
            [SHERU, talk | audio: sheru_custom.mp3]: "Ready for action!"
            [RAJU, talk | audio: tts_raju_demo.wav]: "Watch out Sheru!"
        """.trimIndent()
        val compiled = ScriptEngine.compile(voiceScript, decoded.characters, decoded.audioAssets)
        assertFalse("Voice script should compile with zero errors: ${compiled.diagnostics}", compiled.hasErrors)
        assertTrue(compiled.events.any { it.trackType == TrackType.DIALOGUE && it.audioFileName == "sheru_custom.mp3" })
        assertTrue(compiled.events.any { it.trackType == TrackType.DIALOGUE && it.audioFileName == "tts_raju_demo.wav" })
    }

    @Test
    fun oneMinuteScreenplayWithNaturalCameraDirectionsCompilesCleanly() {
        val base = SampleProjectFactory.createTownSquareShowdown(demoAudio)
        val oneMinuteScript = """
            [SCENE: Town Square, Sunset]
            [CAM: Wide Establishing Shot, Slow Pan, duration=4.0s]
            [SHERU, talk]: "Raju, tell me the truth. Did you actually finish our presentation for tomorrow?"

            [CAM: Medium Shot, Slow Push-In, target=RAJU, duration=4.0s]
            [RAJU, talk]: "Relax, Sheru! I have everything saved right here on my laptop."

            [CAM: Close-Up, Static, target=SHERU, duration=4.0s]
            [SHERU, talk]: "Okay, good. Let me see the charts before we head home."

            [CAM: Medium Shot, Slow Pan, target=RAJU, duration=4.0s]
            [RAJU, talk]: "Wait a second... why is the battery icon blinking red?"

            [CAM: Close-Up, Quick Push-In, target=SHERU, duration=4.0s]
            [SHERU, talk]: "Please tell me you plugged the charger in before we left the library."

            [CAM: Medium Shot, Static, target=RAJU, duration=4.0s]
            [RAJU, talk]: "I might have left the charger sitting next to the coffee machine."

            [CAM: Two-Shot, Slow Pull-Back, duration=4.0s]
            [SHERU, talk]: "You are joking. The library closed ten minutes ago!"

            [CAM: Close-Up, Slow Push-In, target=RAJU, duration=4.0s]
            [RAJU, talk]: "Do not panic! I still have four percent battery left. Hurry up!"

            [CAM: Medium Shot, Static, target=SHERU, duration=4.0s]
            [SHERU, talk]: "Open the cloud folder and hit sync right now before it dies!"

            [CAM: Close-Up, Static, target=RAJU, duration=4.0s]
            [RAJU, talk]: "Clicking upload... come on, Wi-Fi, do not fail me today."

            [CAM: Over-the-Shoulder, Slow Push-In, target=SHERU, duration=4.0s]
            [SHERU, talk]: "It is stuck at ninety-nine percent! Why is it freezing?"

            [CAM: Close-Up, Static, target=RAJU, duration=4.0s]
            [RAJU, talk]: "And... uploaded! One second before the screen went completely black."

            [CAM: Medium Shot, Slow Pull-Back, target=SHERU, duration=4.0s]
            [SHERU, talk]: "I cannot believe that actually worked. You owe me a samosa for this stress."

            [CAM: Medium Shot, Static, target=RAJU, duration=4.0s]
            [RAJU, talk]: "Deal. Let us go grab two before the stall closes for the night."

            [CAM: Wide Shot, Slow Pull-Back, duration=4.0s]
            [SHERU, talk]: "Finally, a good idea. Come on, let us go!"
        """.trimIndent()

        val result = ScriptEngine.compile(oneMinuteScript, base.characters, base.audioAssets)
        assertFalse("1-minute script must have zero errors: ${result.diagnostics}", result.hasErrors)
        assertEquals("1-minute script should have zero warnings: ${result.diagnostics}", 0, result.warningCount)
        assertEquals(15, result.events.count { it.trackType == TrackType.SUBTITLE })
        assertEquals(15, result.events.count { it.trackType == TrackType.CAMERA })
        val totalSec = result.events.maxOf { it.endTimeSec }
        assertTrue("Expected roughly 1-minute timeline, got ${totalSec}s", totalSec >= 55f)
    }

    @Test
    fun autoDirectorBuildsMultiSceneZeroErrorScriptFromPlainDialogue() {
        val base = SampleProjectFactory.createTownSquareShowdown(demoAudio)
        val plainStory = """
            SHERU: Raju, did you finish our presentation charts on your laptop?
            RAJU: Relax! Wait a second... why is the battery icon blinking red?
            SHERU: Please tell me you plugged it in before we left the library!
            RAJU: I might have left the charger next to the coffee machine in the shop.
            SHERU: You are joking! Let us hurry before the street gets dark at night.
            RAJU: And... uploaded! That actually worked!
            SHERU: Deal, let us grab two samosas from the stall before it closes!
        """.trimIndent()

        val directed = ScriptAutoDirector.autoDirect(plainStory, base.characters)
        assertEquals(7, directed.dialogueLineCount)
        assertTrue("Expected multiple auto-generated scenes, got ${directed.sceneCount}", directed.sceneCount >= 2)
        assertTrue(directed.directedScript.contains("[TRANSITION: Fade"))

        val compiled = ScriptEngine.compile(directed.directedScript, base.characters, base.audioAssets)
        assertFalse("Auto-directed script must compile with zero errors: ${compiled.diagnostics}", compiled.hasErrors)
        assertEquals("Auto-directed script must compile with zero warnings: ${compiled.diagnostics}", 0, compiled.warningCount)
        val sceneEvents = compiled.events.filter { it.trackType == TrackType.SCENE }
        assertTrue("Expected >= 2 distinct timeline scenes", sceneEvents.map { it.environment }.distinct().size >= 2)
    }

    @Test
    fun characterCatalogContains100PlusCharactersAndAllBasicAnimals() {
        val all = CharacterCatalog.ALL_ENTRIES
        assertTrue("Expected at least 100 characters in catalog, got ${all.size}", all.size >= 100)
        assertEquals("All catalog entry IDs must be unique", all.size, all.map { it.id }.toSet().size)

        val expectedAnimals = CharacterSpecies.entries.filter { it.isAnimal }.toSet()
        assertTrue("Expected at least 20 basic animals, got ${expectedAnimals.size}", expectedAnimals.size >= 20)
        val catalogAnimalSpecies = all.map { it.species }.filter { it.isAnimal }.toSet()
        assertEquals("Every basic animal species must be present in CharacterCatalog", expectedAnimals, catalogAnimalSpecies)

        // Verify Moshi JSON round-trip preserves CharacterProfile.species for animals & humans
        val lionProfile = all.first { it.species == CharacterSpecies.LION }
            .toCharacterProfile(resolvedName = "LION", x = -1.2f, z = 0.4f)
        val duckProfile = all.first { it.species == CharacterSpecies.DUCK }
            .toCharacterProfile(resolvedName = "DUCK", x = 1.2f, z = 0.4f)
        val base = SampleProjectFactory.createTownSquareShowdown(demoAudio)
        val animalProject = base.copy(characters = base.characters + listOf(lionProfile, duckProfile))

        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        val adapter = moshi.adapter(StoryProject::class.java)
        val decoded = requireNotNull(adapter.fromJson(adapter.toJson(animalProject)))
        assertEquals(CharacterSpecies.HUMAN, decoded.characters[0].species)
        assertEquals(CharacterSpecies.LION, decoded.characters.first { it.name == "LION" }.species)
        assertEquals(CharacterSpecies.DUCK, decoded.characters.first { it.name == "DUCK" }.species)
    }

    @Test
    fun scriptEngineCompiles1000LineScriptDeterministically() {
        val base = SampleProjectFactory.createTownSquareShowdown(demoAudio)
        val extraAnimals = listOf(CharacterSpecies.LION, CharacterSpecies.DOG, CharacterSpecies.ELEPHANT, CharacterSpecies.DUCK).mapIndexed { idx, sp ->
            CharacterCatalog.ALL_ENTRIES.first { it.species == sp }
                .toCharacterProfile(resolvedName = sp.name, x = -2f + idx * 1.3f, z = 0.2f)
        }
        val cast = base.characters + extraAnimals
        val actorNames = listOf("SHERU", "RAJU", "LION", "DOG", "ELEPHANT", "DUCK")
        val environments = listOf("Park", "Village", "Mountain", "Town Square")

        // Build an exact 1,000-line valid multi-scene screenplay (250 blocks × 4 lines = 1,000 lines)
        val sb = StringBuilder(48_000)
        for (block in 0 until 250) {
            val env = environments[block % environments.size]
            val actor = actorNames[block % actorNames.size]
            sb.append("[SCENE: ").append(env).append(", Day]\n")
            sb.append("[CAM: Medium Shot, Static, target=").append(actor).append(", duration=1.5s]\n")
            sb.append("[").append(actor).append(", talk, duration=1.5s]: \"Line ").append(block + 1).append(" from ").append(actor).append(".\"\n")
            sb.append("[WAIT: 0.2s]")
            if (block < 249) sb.append('\n')
        }
        val script1000 = sb.toString()
        assertEquals(1000, script1000.lines().size)

        val compiled1 = ScriptEngine.compile(script1000, cast, base.audioAssets)
        val compiled2 = ScriptEngine.compile(script1000, cast, base.audioAssets)
        assertFalse("1000-line script should compile with 0 errors: ${compiled1.diagnostics}", compiled1.hasErrors)
        assertEquals("1000-line script should compile with 0 warnings: ${compiled1.diagnostics}", 0, compiled1.warningCount)
        assertEquals(compiled1.events.size, compiled2.events.size)
        assertEquals(250, compiled1.events.count { it.trackType == TrackType.SUBTITLE })
        assertEquals(250, compiled1.events.count { it.trackType == TrackType.CAMERA })
    }
}
