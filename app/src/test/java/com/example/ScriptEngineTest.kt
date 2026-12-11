package com.example

import com.example.data.SampleProjectFactory
import com.example.engine3d.SceneEvaluator
import com.example.model.AudioAsset
import com.example.model.AudioCategory
import com.example.model.DiagnosticSeverity
import com.example.model.EnvironmentPreset
import com.example.model.TrackType
import com.example.script.ScriptEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        assertTrue(result.diagnostics.any { it.severity == DiagnosticSeverity.ERROR && it.message.contains("Unclosed", ignoreCase = true) || it.message.contains("closing quotation", ignoreCase = true) })
        assertTrue(result.diagnostics.any { it.severity == DiagnosticSeverity.ERROR && it.message.contains("Unknown character 'GHOST'") })
        assertTrue(result.diagnostics.any { it.severity == DiagnosticSeverity.ERROR && it.message.contains("Invalid animation 'backflip_9000'") })
        assertTrue(result.diagnostics.any { it.severity == DiagnosticSeverity.WARNING && it.message.contains("Missing audio file 'missing_voice.mp3'") })
        assertTrue(result.diagnostics.any { it.severity == DiagnosticSeverity.ERROR && it.message.contains("Invalid camera target 'NOBODY'") })
        assertTrue(result.diagnostics.any { it.severity == DiagnosticSeverity.ERROR && it.message.contains("Unsupported command 'UNKNOWNCMD'") })
    }
}
