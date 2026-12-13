package com.example

import com.example.audio.ProceduralSfxEngine
import com.example.data.CharacterRegistry
import com.example.engine3d.SceneEvaluator
import com.example.model.AnimationState
import com.example.model.CharacterPresetType
import com.example.model.CharacterSpecies
import com.example.model.RigType
import com.example.model.StoryProject
import com.example.model.TrackType
import com.example.model.VfxType
import com.example.script.ScriptEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class CharacterRegistryRigTest {

    @Test
    fun unifiedCharacterRegistryCovers100PlusCharactersAliasesAndNpcFallback() {
        assertTrue("Registry must contain >= 100 entries", CharacterRegistry.ALL_ENTRIES.size >= 100)

        val cheeku = CharacterRegistry.lookup("CHEEKU")
        val monkey = CharacterRegistry.lookup("monkey")
        val thief = CharacterRegistry.lookup("THIEF")
        val police = CharacterRegistry.lookup("POLICE")
        val padma = CharacterRegistry.lookup("AUNTIE_PADMA")
        val auto = CharacterRegistry.lookup("AUTO_RICKSHAW")

        assertNotNull("CHEEKU alias must resolve", cheeku)
        assertEquals(RigType.MONKEY, cheeku?.rigType)
        assertEquals(CharacterSpecies.MONKEY, cheeku?.species)
        assertEquals(cheeku?.id, monkey?.id)

        assertNotNull("THIEF alias must resolve", thief)
        assertEquals(RigType.HUMANOID_R15, thief?.rigType)
        assertNotNull("POLICE alias must resolve", police)
        assertNotNull("AUNTIE_PADMA alias must resolve", padma)
        assertNotNull("AUTO_RICKSHAW must resolve", auto)
        assertEquals(RigType.VEHICLE, auto?.rigType)

        // Unknown character name cleanly falls back to default Villager/NPC preset instead of failing
        val (fallbackNpc, created) = CharacterRegistry.resolveOrCreateProfile(
            rawName = "MYSTERY_VILLAGER_99",
            existingCast = emptyList(),
            anchor = CharacterRegistry.computeSpawnAnchors(1).first()
        )
        assertTrue(created)
        assertEquals("MYSTERY_VILLAGER_99", fallbackNpc.name)
        assertEquals(CharacterPresetType.VILLAGER, fallbackNpc.presetType)
        assertEquals(RigType.HUMANOID_R15, fallbackNpc.resolvedRigType)
    }

    @Test
    fun perSceneAutoSpawnAndDespawnPreventsUnusedCharactersStandingFrozen() {
        val multiSceneScript = """
            [SCENE: Town Square, Sunset]
            [SHERU, talk, duration=1.8s]: "Where did Raju go?"
            [AUNTIE_PADMA, pointing, duration=1.8s]: "He went to the sweet shop!"

            [SCENE: City Street, Day]
            [CHAR: RAJU, CHEEKU]
            [ACTION: CHEEKU -> RUN, to=RIGHT, holding="jalebi box"]
            [RAJU, shout, duration=2.4s]: "Hey Cheeku, stop!"
        """.trimIndent()

        // Start from an empty cast — everything auto-spawns dynamically!
        val compiled = ScriptEngine.compile(
            scriptText = multiSceneScript,
            characters = emptyList(),
            audioAssets = emptyList(),
            autoSpawnMissing = true
        )
        assertFalse("Multi-scene auto-spawn script must have 0 errors: ${compiled.diagnostics}", compiled.hasErrors)
        assertEquals(4, compiled.resolvedCharacters.size)

        // Verify non-overlapping spawn anchors across cast
        for (i in compiled.resolvedCharacters.indices) {
            for (j in i + 1 until compiled.resolvedCharacters.size) {
                val a = compiled.resolvedCharacters[i]
                val b = compiled.resolvedCharacters[j]
                val distSq = (a.x - b.x) * (a.x - b.x) + (a.z - b.z) * (a.z - b.z)
                assertTrue("Spawn anchors for ${a.name} and ${b.name} must not overlap", distSq >= 0.9f)
            }
        }

        val project = StoryProject(
            name = "AutoSpawn Scene Test",
            characters = compiled.resolvedCharacters,
            scriptText = multiSceneScript,
            timelineEvents = compiled.events
        )

        // Scene 1: ONLY SHERU and AUNTIE_PADMA are visible — RAJU & CHEEKU are despawned/hidden!
        val scene1Frame = SceneEvaluator.evaluate(project, timeSec = 0.8f)
        val scene1Names = scene1Frame.characters.map { it.profile.name }.toSet()
        assertEquals(setOf("SHERU", "AUNTIE_PADMA"), scene1Names)

        // Scene 2: ONLY RAJU and CHEEKU are visible — SHERU & AUNTIE_PADMA are despawned/hidden!
        val scene2Start = compiled.events.filter { it.trackType == TrackType.SCENE }[1].startTimeSec
        val scene2Frame = SceneEvaluator.evaluate(project, timeSec = scene2Start + 0.8f)
        val scene2Names = scene2Frame.characters.map { it.profile.name }.toSet()
        assertEquals(setOf("RAJU", "CHEEKU"), scene2Names)
    }

    @Test
    fun rajuShoutsWhileCheekuMonkeyRunsAcrossStreetHoldingJalebiBox() {
        // Test both explicit bracket action tags and natural fallback stage notes!
        val streetChaseScript = """
            [SCENE: City Street, Day]
            [CAM: Wide Establishing Shot, Slow Pan, duration=2.6s]
            [CHAR: RAJU, position=(-1.4,0,0.4)]
            [CHAR: CHEEKU, position=(-2.8,0,0.9)]
            [ACTION: CHEEKU -> RUN, to=RIGHT, holding="jalebi box"]
            [RAJU, shout, duration=2.4s]: "अरे चीकू! मेरा जलेबी का डिब्बा वापस करो!"
            [ACTION: CHEEKU -> JUMP, duration=1.0s]
        """.trimIndent()

        val compiled = ScriptEngine.compile(
            scriptText = streetChaseScript,
            characters = emptyList(),
            audioAssets = emptyList(),
            autoSpawnMissing = true
        )
        assertFalse("Street chase script should compile cleanly: ${compiled.diagnostics}", compiled.hasErrors)

        val project = StoryProject(
            name = "Cheeku Jalebi Chase",
            characters = compiled.resolvedCharacters,
            scriptText = streetChaseScript,
            timelineEvents = compiled.events
        )

        // Mid-take (t = 1.1s): RAJU is shouting while silent CHEEKU runs across street holding the jalebi box!
        val midFrame = SceneEvaluator.evaluate(project, timeSec = 1.1f)
        val raju = midFrame.characters.firstOrNull { it.profile.name == "RAJU" }
        val cheeku = midFrame.characters.firstOrNull { it.profile.name == "CHEEKU" }

        assertNotNull("RAJU must be spawned in scene", raju)
        assertNotNull("CHEEKU must be spawned in scene", cheeku)

        // RAJU shouts (ANGRY pose + open mouth from subtitle lip-sync)
        assertEquals(RigType.HUMANOID_R15, raju!!.rigType)
        assertEquals(AnimationState.ANGRY, raju.animation)
        assertEquals("RAJU", midFrame.activeSpeaker)

        // CHEEKU (MONKEY rig) is running concurrently with zero spoken lines!
        assertEquals(RigType.MONKEY, cheeku!!.rigType)
        assertEquals(CharacterSpecies.MONKEY, cheeku.profile.species)
        assertTrue("Cheeku must be in RUN state while translating", cheeku.isRunning)
        assertEquals(AnimationState.RUN, cheeku.animation)
        assertTrue("Cheeku must have real horizontal translation velocity, got ${cheeku.horizontalSpeed}", cheeku.horizontalSpeed > 1.85f)
        assertTrue("Cheeku must translate rightward across X (start -2.8, now ${cheeku.worldX})", cheeku.worldX > -1.5f)
        assertEquals("jalebi box", cheeku.heldItem)
        assertTrue("Monkey run must pitch torso low (24-29 deg), got ${cheeku.pose.torsoLean}", cheeku.pose.torsoLean in 22f..32f)
        assertTrue("Monkey tail must whip while running", abs(cheeku.pose.tailWag) > 2f || abs(cheeku.pose.tailPitch) > 5f)
        assertEquals("Silent Cheeku must keep mouth closed while Raju speaks", 0f, cheeku.mouthOpen, 0.001f)

        // Automatic foot dust VFX & running footsteps fire for Cheeku while running!
        assertTrue("Running Cheeku must spawn ground dust puffs", midFrame.vfxParticles.any { it.kind == VfxType.DUST })
        val footsteps = ProceduralSfxEngine.extractFootstepEvents(project, 0f, project.totalDurationSec)
        val cheekuSteps = footsteps.filter { it.characterName == "CHEEKU" && it.isRunning }
        assertTrue("Running Cheeku must emit synced running footsteps", cheekuSteps.size >= 3)

        // Jump leap arc at [ACTION: CHEEKU -> JUMP] (starts right after Raju's 2.4s + 0.25s pause = 2.65s)
        val jumpEvent = compiled.events.first { it.characterName == "CHEEKU" && it.animation == AnimationState.JUMP }
        val jumpPeakFrame = SceneEvaluator.evaluate(project, timeSec = jumpEvent.startTimeSec + jumpEvent.durationSec * 0.5f)
        val cheekuJump = jumpPeakFrame.characters.first { it.profile.name == "CHEEKU" }
        assertEquals(AnimationState.JUMP, cheekuJump.animation)
        assertTrue("Monkey JUMP must lift along leap arc, got jumpArcY=${cheekuJump.pose.jumpArcY}", cheekuJump.pose.jumpArcY > 0.7f)

        // After arrival & jump end: Cheeku stops cleanly (speed == 0, back to crouched monkey IDLE)
        val settledFrame = SceneEvaluator.evaluate(project, timeSec = jumpEvent.endTimeSec + 0.5f)
        val cheekuSettled = settledFrame.characters.first { it.profile.name == "CHEEKU" }
        assertEquals(0f, cheekuSettled.horizontalSpeed, 0.001f)
        assertFalse(cheekuSettled.isRunning)
        assertEquals(AnimationState.IDLE, cheekuSettled.animation)
        assertTrue("Monkey idle must keep crouched lean (~14 deg)", cheekuSettled.pose.torsoLean >= 10f)
    }

    @Test
    fun smartFallbackKeywordDetectionAndQuadrupedBirdRigsAnimateCleanly() {
        val naturalScript = """
            [SCENE: Park, Day]
            [CHEEKU: SNATCH, holding="jalebi box", duration=1.0s]
            [MOVE: DOG -> RIGHT, action=RUN, duration=1.8s]
            [MOVE: EAGLE -> LEFT, action=RUN, duration=1.8s]
            Cheeku is running across the street holding a jalebi box
        """.trimIndent()

        val compiled = ScriptEngine.compile(
            scriptText = naturalScript,
            characters = emptyList(),
            audioAssets = emptyList(),
            autoSpawnMissing = true
        )
        assertFalse("Shorthand + natural stage note script must compile with 0 errors: ${compiled.diagnostics}", compiled.hasErrors)

        val project = StoryProject(
            name = "Multi-Rig Zoo",
            characters = compiled.resolvedCharacters,
            scriptText = naturalScript,
            timelineEvents = compiled.events
        )

        val dogRunEv = compiled.events.first { it.characterName == "DOG" && it.animation == AnimationState.RUN }
        val dogFrame = SceneEvaluator.evaluate(project, timeSec = dogRunEv.startTimeSec + 0.6f)
        val dog = dogFrame.characters.first { it.profile.name == "DOG" }
        assertEquals(RigType.QUADRUPED, dog.rigType)
        assertTrue("Dog quadruped must run with positive speed", dog.isRunning && dog.horizontalSpeed > 1.5f)

        val eagleRunEv = compiled.events.first { it.characterName == "EAGLE" && it.animation == AnimationState.RUN }
        val eagleFrame = SceneEvaluator.evaluate(project, timeSec = eagleRunEv.startTimeSec + 0.6f)
        val eagle = eagleFrame.characters.first { it.profile.name == "EAGLE" }
        assertEquals(RigType.BIRD, eagle.rigType)
        assertTrue("Bird rig must flap wings dynamically during run/dash", eagle.pose.wingFlap > 20f)

        // Verify natural stage note ("Cheeku is running across the street holding a jalebi box") compiled into a RUN event with X displacement + heldItem
        val cheekuRunEv = compiled.events.firstOrNull { it.characterName == "CHEEKU" && it.animation == AnimationState.RUN }
        assertNotNull("Smart fallback must bind RUN to CHEEKU from natural stage note", cheekuRunEv)
        assertNotNull("Smart fallback must bind X translation with RUN", cheekuRunEv?.targetX)
        assertEquals("jalebi box", cheekuRunEv?.heldItem)
    }
}
