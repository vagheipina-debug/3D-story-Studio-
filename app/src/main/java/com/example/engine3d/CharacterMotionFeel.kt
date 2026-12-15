package com.example.engine3d

import com.example.model.FacialExpression
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sin

/**
 * Pure, deterministic character motion & expressive face helpers shared across all 3D styles:
 * - Stepped 12 FPS quantization for Stop-Motion / Spider-Verse look
 * - Automatic natural eye-blinking every 3.2–4.0 seconds per character
 * - Emotion-driven eyebrow tilt angles
 * - Subtle idle breathing scale modulation
 */
object CharacterMotionFeel {

    /**
     * Quantizes character animation time to stepped keyframes when fps > 0 (e.g., 12 FPS),
     * while allowing the camera to stay smooth at 30/60 FPS.
     */
    fun quantizeAnimationTime(timeSec: Float, fps: Int): Float {
        if (fps <= 0 || !timeSec.isFinite()) return timeSec
        return floor(timeSec * fps) / fps.toFloat()
    }

    /**
     * Returns eye openness in [0.05f, 1.0f]. Each character blinks naturally every ~3.2–4.0s
     * based on its unique phase seed so actors never blink in robotic unison.
     */
    fun computeAutoBlinkOpenness(timeSec: Float, charSeed: Int): Float {
        val period = 3.2f + (abs(charSeed) % 5) * 0.2f // 3.2s .. 4.0s
        val phase = (abs(charSeed) * 0.73f) % period
        val cycleT = (timeSec + phase) % period
        val blinkDur = 0.16f
        return if (cycleT < blinkDur) {
            val u = cycleT / blinkDur
            // Smooth close -> open curve
            val closed = sin(u * PI).toFloat()
            (1f - 0.95f * closed).coerceIn(0.05f, 1f)
        } else {
            1f
        }
    }

    /**
     * Returns eyebrow tilt angle in degrees (positive = angled down toward nose / angry,
     * negative = raised / sad or surprised).
     */
    fun computeEyebrowTiltDeg(expression: FacialExpression): Float {
        return when (expression) {
            FacialExpression.ANGRY -> 18f
            FacialExpression.SAD -> -14f
            FacialExpression.SHOCKED -> -18f
            FacialExpression.HAPPY -> -8f
            FacialExpression.CONFIDENT -> -6f
            FacialExpression.CONFUSED -> 8f
            FacialExpression.NEUTRAL -> 0f
        }
    }

    /**
     * Subtle idle breathing multiplier so listening characters never look frozen.
     */
    fun computeBreathingScaleY(timeSec: Float, charSeed: Int): Float {
        val offset = (abs(charSeed) % 7) * 0.45f
        return 1f + 0.018f * sin(timeSec * 2.1f + offset)
    }
}
