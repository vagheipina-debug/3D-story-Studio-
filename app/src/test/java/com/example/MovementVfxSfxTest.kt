package com.example

import com.example.audio.AudioStudioEngine
import com.example.audio.HindiTextProcessor
import com.example.audio.ProceduralSfxEngine
import com.example.audio.ProceduralSfxPreset
import com.example.data.SampleProjectFactory
import com.example.engine3d.SceneEvaluator
import com.example.engine3d.VfxParticleSystem
import com.example.model.AnimationState
import com.example.model.AudioAsset
import com.example.model.AudioCategory
import com.example.model.TimelineEvent
import com.example.model.TrackType
import com.example.model.VfxType
import com.example.script.ScriptEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

class MovementVfxSfxTest {

    @Test
    fun sheruRunsAcrossSceneWithFullLimbSwingDustPuffsFootstepsAndCleanArrivalStop() {
        val base = SampleProjectFactory.createTownSquareShowdown(emptyList())
        // Place SHERU at x = -2.0, z = 0.4 facing forward (0 deg) so he must turn +90 deg toward +X
        val cast = base.characters.map { ch ->
            if (ch.name.equals("SHERU", ignoreCase = true)) {
                ch.copy(x = -2.0f, y = 0f, z = 0.4f, rotationY = 0f, defaultAnimation = AnimationState.IDLE)
            } else {
                ch.copy(x = 5.5f, y = 0f, z = 0.4f, rotationY = -90f, defaultAnimation = AnimationState.IDLE)
            }
        }

        val script = """
            [SCENE: Town Square, Sunset]
            [CAM: Tracking Shot, Follow Character, target=SHERU, duration=2.0s]
            [SHERU, run, position=(4.0,0,0.4), duration=2.0s] [VFX: DUST] [VFX: SPEED_LINES] [SFX: WHOOSH] [SFX: TRAIN_HORN]: "Raju, ruko! [VFX: SPARKS] Train chhoot rahi hai!"
            [WAIT: 1.0s]
        """.trimIndent()

        val compiled = ScriptEngine.compile(script, cast, emptyList())
        assertFalse("Sample SHERU run script should have 0 errors: ${compiled.diagnostics}", compiled.hasErrors)
        assertEquals("Built-in VFX/SFX tags should have 0 warnings: ${compiled.diagnostics}", 0, compiled.warningCount)

        // 1. Strict Script Tag Separation: NO [ACTION]/[VFX]/[SFX]/[CAM] tags leak into subtitles or TTS text
        val subEvent = compiled.events.first { it.trackType == TrackType.SUBTITLE }
        val subText = requireNotNull(subEvent.subtitleText)
        assertEquals("Raju, ruko! Train chhoot rahi hai!", subText)
        assertFalse(subText.contains("["))
        assertFalse(subText.contains("VFX"))
        assertFalse(subText.contains("SFX"))

        val ttsProcessed = HindiTextProcessor.preprocessForTts(
            rawText = "[VFX: DUST] [SFX: WHOOSH] ${subEvent.subtitleText}",
            voiceLanguageTag = "hi-IN",
            activeProjectLangCode = "hi"
        )
        assertFalse("Spoken TTS text must never contain bracket tags", ttsProcessed.spokenText.contains("["))

        // Verify VFX & SFX timeline tracks were populated cleanly
        val vfxEvents = compiled.events.filter { it.trackType == TrackType.VFX }
        assertTrue(vfxEvents.any { it.vfxType == VfxType.DUST })
        assertTrue(vfxEvents.any { it.vfxType == VfxType.SPEED_LINES })
        assertTrue(vfxEvents.any { it.vfxType == VfxType.SPARKS })

        val sfxEvents = compiled.events.filter { it.trackType == TrackType.SFX }
        assertTrue(sfxEvents.any { it.sfxPreset == ProceduralSfxPreset.WHOOSH.name })
        assertTrue(sfxEvents.any { it.sfxPreset == ProceduralSfxPreset.TRAIN_HORN.name })

        val project = base.copy(
            characters = cast,
            scriptText = script,
            timelineEvents = compiled.events
        )

        // 2. Mid-run evaluation (t = 1.0s): velocity-driven RUN, ~12–15° forward lean, vertical bounce,
        //    full opposing arm/leg swing, smooth Y-axis lookAt (+90 deg toward +X), dust puffs & speed lines!
        val midRunFrame = SceneEvaluator.evaluate(project, timeSec = 1.0f)
        val sheruMid = midRunFrame.characters.first { it.profile.name == "SHERU" }

        assertTrue("SHERU should be running at t=1.0s", sheruMid.isRunning)
        assertEquals(AnimationState.RUN, sheruMid.animation)
        assertTrue(
            "Expected horizontal speed > walkThreshold (${SceneEvaluator.WALK_SPEED_THRESHOLD}), got ${sheruMid.horizontalSpeed}",
            sheruMid.horizontalSpeed > SceneEvaluator.WALK_SPEED_THRESHOLD
        )
        assertTrue("Run torso lean should be 12–15 deg, got ${sheruMid.pose.torsoLean}", sheruMid.pose.torsoLean in 12f..15f)
        assertTrue("Run should have vertical bounce", sheruMid.pose.bobY > 0.005f)
        assertTrue("Run should swing arms in opposition", sheruMid.pose.leftArmPitch * sheruMid.pose.rightArmPitch <= 0f)
        assertTrue("Run should swing legs in opposition", sheruMid.pose.leftLegPitch * sheruMid.pose.rightLegPitch <= 0f)
        assertEquals("SHERU should face +X (~90 deg) while running right", 90f, sheruMid.rotationY, 3.0f)

        // Verify smooth turn-in near start (t = 0.08s should be mid-turn between 0° and 90°, not instant snap)
        val earlyRunFrame = SceneEvaluator.evaluate(project, timeSec = 0.08f)
        val sheruEarly = earlyRunFrame.characters.first { it.profile.name == "SHERU" }
        assertTrue("Y-axis rotation should turn smoothly toward target, got ${sheruEarly.rotationY}", sheruEarly.rotationY in 5f..85f)

        // Verify automatic heel dust puffs + sparks + speed lines during run
        val dustPuffsMid = midRunFrame.vfxParticles.filter { it.kind == VfxType.DUST }
        assertTrue("Expected ground dust puffs while SHERU runs", dustPuffsMid.isNotEmpty())
        assertTrue("Dust puffs should spawn near ground and drift up", dustPuffsMid.all { it.y in 0.02f..0.85f && it.alpha > 0f })
        assertTrue("Sparks VFX should be active", midRunFrame.vfxParticles.any { it.kind == VfxType.SPARKS })
        assertTrue("Speed lines overlay should be active", midRunFrame.speedLinesIntensity > 0.5f)

        // 3. Arrival stop (t = 2.05s blending & t = 2.60s settled): speed == 0, returns to IDLE, VFX stop cleanly
        val settledFrame = SceneEvaluator.evaluate(project, timeSec = 2.60f)
        val sheruArrived = settledFrame.characters.first { it.profile.name == "SHERU" }
        assertEquals("SHERU must arrive at target x = 4.0", 4.0f, sheruArrived.worldX, 0.02f)
        assertEquals("Horizontal speed must be 0 after arrival", 0f, sheruArrived.horizontalSpeed, 0.001f)
        assertFalse("SHERU must stop running on arrival", sheruArrived.isRunning)
        assertFalse("SHERU must stop walking on arrival", sheruArrived.isWalking)
        assertEquals("SHERU must smoothly return to IDLE on arrival", AnimationState.IDLE, sheruArrived.animation)
        assertEquals("Dust puffs must fade out completely after 0.4s post-arrival", 0, settledFrame.vfxParticles.size)
        assertEquals("Speed lines must turn off after arrival", 0f, settledFrame.speedLinesIntensity, 0.001f)

        // 4. Synced Footsteps & Procedural SFX Verification
        val footsteps = ProceduralSfxEngine.extractFootstepEvents(project, 0f, 3.0f)
        assertTrue("Expected multiple running footsteps during 2s sprint, got ${footsteps.size}", footsteps.size >= 5)
        assertTrue("All footsteps must fire ONLY while moving (<= 2.0s)", footsteps.all { it.timeSec <= 2.01f })
        assertTrue("Running footsteps must be flagged isRunning=true", footsteps.any { it.isRunning })

        val sr = AudioStudioEngine.MIX_SAMPLE_RATE
        val mixBuf = FloatArray((3.0f * sr).toInt())
        ProceduralSfxEngine.mixProceduralSfxAndFootsteps(
            project = project,
            mixFloat = mixBuf,
            sampleRate = sr,
            startTimeSec = 0f,
            endTimeSec = 3.0f
        )
        val rmsDuringRun = computeSliceRms(mixBuf, (0.05f * sr).toInt(), (1.95f * sr).toInt())
        val rmsAfterArrival = computeSliceRms(mixBuf, (2.40f * sr).toInt(), (2.95f * sr).toInt())
        assertTrue("Procedural footsteps + WHOOSH + TRAIN_HORN must produce audible energy during run", rmsDuringRun > 0.02)
        assertTrue("Audio should be silent after arrival and SFX finish, got $rmsAfterArrival", rmsAfterArrival < 0.0005)
    }

    @Test
    fun velocityThresholdAutomaticallyDistinguishesWalkVsRunAndSupportsActionAndVfxTags() {
        val base = SampleProjectFactory.createTownSquareShowdown(emptyList())
        val sheru = base.characters.first { it.name == "SHERU" }.copy(x = 0f, z = 0f, defaultAnimation = AnimationState.IDLE)
        val raju = base.characters.first { it.name == "RAJU" }.copy(x = 2f, z = 0f, defaultAnimation = AnimationState.IDLE)

        // Slow walk (2.0 units over 2.0s => peak ~1.5 u/s <= 1.85 walkThreshold) WITHOUT an explicit walk tag
        val walkScript = """
            [SCENE: Park, Day]
            [CHARACTER: SHERU, position=(2.0,0,0), duration=2.0s]
            [VFX: SWEAT, target=RAJU, duration=1.5s]
            [ACTION: RUN, target=SHERU, position=(7.5,0,0), duration=1.5s]
        """.trimIndent()

        val compiled = ScriptEngine.compile(walkScript, listOf(sheru, raju), emptyList())
        assertFalse("Walk/Action/VFX script must compile with 0 errors: ${compiled.diagnostics}", compiled.hasErrors)

        val proj = base.copy(characters = listOf(sheru, raju), timelineEvents = compiled.events)

        // Mid-walk (t = 1.0s): automatically detected as WALK from horizontal velocity
        val walkFrame = SceneEvaluator.evaluate(proj, timeSec = 1.0f)
        val sheruWalk = walkFrame.characters.first { it.profile.name == "SHERU" }
        assertTrue("Slow displacement must trigger WALK automatically", sheruWalk.isWalking)
        assertFalse("Slow displacement must not trigger RUN", sheruWalk.isRunning)
        assertEquals(AnimationState.WALK, sheruWalk.animation)
        assertTrue("Walk should swing legs scaled to speed", abs(sheruWalk.pose.leftLegPitch) > 5f)

        // Mid-run (t = 2.6s): [ACTION: RUN] + [VFX: SWEAT, target=RAJU] both active, plus automatic heel dust puffs!
        val runFrame = SceneEvaluator.evaluate(proj, timeSec = 2.6f)
        val sheruRun = runFrame.characters.first { it.profile.name == "SHERU" }
        assertTrue("ACTION: RUN take must put SHERU in RUN state", sheruRun.isRunning)
        assertTrue("SWEAT VFX particles should emit near RAJU during 2.0s..3.5s", runFrame.vfxParticles.any { it.kind == VfxType.SWEAT })
        assertTrue("Running must auto-spawn foot dust puffs even without explicit [VFX: DUST]", runFrame.vfxParticles.any { it.kind == VfxType.DUST })

        // Compare footstep cadence: RUN footsteps must be faster cadence than WALK footsteps
        val walkSteps = ProceduralSfxEngine.extractFootstepEvents(proj, 0f, 2.0f)
        val runSteps = ProceduralSfxEngine.extractFootstepEvents(proj, 2.0f, 3.5f)
        assertTrue("Walk must produce footsteps", walkSteps.size >= 3)
        assertTrue("Run must produce footsteps", runSteps.size >= 4)
        val walkRate = walkSteps.size / 2.0f
        val runRate = runSteps.size / 1.5f
        assertTrue("Run footstep cadence ($runRate/s) must exceed walk cadence ($walkRate/s)", runRate > walkRate)

        // Verify dialogue ducking reduces procedural SFX volume underneath active TTS dialogue
        val sfxEvent = TimelineEvent(
            trackType = TrackType.SFX,
            label = "Whoosh",
            startTimeSec = 0f,
            durationSec = 0.5f,
            audioFileName = "WHOOSH",
            sfxPreset = ProceduralSfxPreset.WHOOSH.name,
            volume = 1f
        )
        val dlgEvent = TimelineEvent(
            trackType = TrackType.DIALOGUE,
            label = "SHERU",
            startTimeSec = 0f,
            durationSec = 1.0f,
            characterName = "SHERU",
            audioFileName = "sheru_01.wav"
        )
        val sr = AudioStudioEngine.MIX_SAMPLE_RATE
        val soloSfx = FloatArray((0.6f * sr).toInt())
        val duckedSfx = FloatArray((0.6f * sr).toInt())
        ProceduralSfxEngine.mixProceduralSfxAndFootsteps(
            project = proj.copy(characters = emptyList(), timelineEvents = listOf(sfxEvent)),
            mixFloat = soloSfx,
            sampleRate = sr,
            startTimeSec = 0f,
            endTimeSec = 0.6f
        )
        ProceduralSfxEngine.mixProceduralSfxAndFootsteps(
            project = proj.copy(characters = emptyList(), timelineEvents = listOf(sfxEvent, dlgEvent)),
            mixFloat = duckedSfx,
            sampleRate = sr,
            startTimeSec = 0f,
            endTimeSec = 0.6f
        )
        val rmsSolo = computeSliceRms(soloSfx, 0, soloSfx.size)
        val rmsDucked = computeSliceRms(duckedSfx, 0, duckedSfx.size)
        assertTrue("SFX under active dialogue ($rmsDucked) must be ducked below solo SFX ($rmsSolo)", rmsDucked < rmsSolo * 0.7f)
    }

    private fun computeSliceRms(samples: FloatArray, start: Int, end: Int): Double {
        val s = start.coerceIn(0, samples.size)
        val e = end.coerceIn(s, samples.size)
        if (e <= s) return 0.0
        var sumSq = 0.0
        for (i in s until e) {
            val v = samples[i].toDouble()
            sumSq += v * v
        }
        return sqrt(sumSq / (e - s))
    }
}
