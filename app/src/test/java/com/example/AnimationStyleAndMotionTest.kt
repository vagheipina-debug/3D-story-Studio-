package com.example

import com.example.engine3d.CharacterMotionFeel
import com.example.model.AnimationStyle
import com.example.model.FacialExpression
import com.example.model.StoryProject
import com.example.model.TimelineEvent
import com.example.model.TrackType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimationStyleAndMotionTest {

    @Test
    fun `all required visual and motion presets are registered`() {
        val styles = AnimationStyle.entries.toSet()
        assertTrue(AnimationStyle.LOW_POLY_3D in styles)
        assertTrue(AnimationStyle.CEL_TOON_3D in styles)
        assertTrue(AnimationStyle.SOFT_SMOOTH_3D in styles)
        assertTrue(AnimationStyle.STOP_MOTION_12FPS in styles)
        assertTrue(AnimationStyle.NEON_GLOW_3D in styles)
    }

    @Test
    fun `stop motion quantizes time to 12fps steps while smooth mode passes through`() {
        assertEquals(0.0f, CharacterMotionFeel.quantizeAnimationTime(0.05f, 12), 1e-4f)
        assertEquals(1f / 12f, CharacterMotionFeel.quantizeAnimationTime(0.10f, 12), 1e-4f)
        assertEquals(0.10f, CharacterMotionFeel.quantizeAnimationTime(0.10f, 0), 1e-4f)
    }

    @Test
    fun `auto blink openness stays within safe range and closes during blink window`() {
        val openSample = CharacterMotionFeel.computeAutoBlinkOpenness(1.0f, charSeed = 0)
        assertEquals(1.0f, openSample, 1e-3f)

        val blinkSample = CharacterMotionFeel.computeAutoBlinkOpenness(0.08f, charSeed = 0)
        assertTrue("Expected eyes to close during blink, got $blinkSample", blinkSample < 0.25f)
    }

    @Test
    fun `eyebrow tilt reacts accurately to dialogue emotions`() {
        assertTrue(CharacterMotionFeel.computeEyebrowTiltDeg(FacialExpression.ANGRY) > 0f)
        assertTrue(CharacterMotionFeel.computeEyebrowTiltDeg(FacialExpression.SAD) < 0f)
        assertTrue(CharacterMotionFeel.computeEyebrowTiltDeg(FacialExpression.SHOCKED) < 0f)
        assertEquals(0f, CharacterMotionFeel.computeEyebrowTiltDeg(FacialExpression.NEUTRAL), 1e-4f)
    }

    @Test
    fun `story project total duration includes 0_6s visual outro hold`() {
        val project = StoryProject(
            name = "Outro Test",
            timelineEvents = listOf(
                TimelineEvent(
                    trackType = TrackType.DIALOGUE,
                    label = "Final line",
                    startTimeSec = 5.0f,
                    durationSec = 4.0f
                )
            )
        )
        assertEquals(9.6f, project.totalDurationSec, 1e-3f)
    }
}
