package com.example.audio

import com.example.engine3d.SceneEvaluator
import com.example.model.StoryProject
import com.example.model.TimelineEvent
import com.example.model.TrackType
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

enum class ProceduralSfxPreset(
    val displayName: String,
    val defaultDurationSec: Float,
    val defaultVolume: Float,
    val scriptAliases: List<String>
) {
    FOOTSTEP_WALK(
        "Footstep (Walk)",
        0.095f,
        0.44f,
        listOf("footstep", "footstep_walk", "footsteps", "step", "walk_step")
    ),
    FOOTSTEP_RUN(
        "Footstep (Run)",
        0.085f,
        0.56f,
        listOf("footstep_run", "run_step", "sprint_step")
    ),
    WHOOSH(
        "Whoosh",
        0.48f,
        0.72f,
        listOf("whoosh", "woosh", "swoosh", "dash", "zip", "swish")
    ),
    TRAIN_HORN(
        "Train Horn",
        1.35f,
        0.66f,
        listOf("train_horn", "train horn", "horn", "locomotive", "train")
    ),
    GASP(
        "Gasp",
        0.46f,
        0.72f,
        listOf("gasp", "shock", "inhale", "huh")
    ),
    THUD(
        "Thud",
        0.28f,
        0.78f,
        listOf("thud", "stomp", "land", "bump", "drop")
    ),
    BOOM(
        "Impact Boom",
        0.65f,
        0.80f,
        listOf("boom", "impact", "crash", "slam", "bang", "explosion")
    ),
    JUMP(
        "Jump",
        0.24f,
        0.68f,
        listOf("jump", "boing", "hop", "leap")
    ),
    SPLASH(
        "Splash",
        0.52f,
        0.68f,
        listOf("splash", "water", "puddle")
    ),
    BELL(
        "Bell",
        0.75f,
        0.64f,
        listOf("bell", "ding", "chime", "school_bell")
    ),
    POP(
        "Pop",
        0.12f,
        0.64f,
        listOf("pop", "bloop", "sweat_pop")
    ),
    SIREN(
        "Siren",
        1.15f,
        0.58f,
        listOf("siren", "police_siren", "alarm")
    ),
    WIND(
        "Wind Gust",
        1.10f,
        0.52f,
        listOf("wind", "breeze", "gust")
    )
}

data class FootstepTrigger(
    val timeSec: Float,
    val characterName: String,
    val isRunning: Boolean,
    val speed: Float,
    val volume: Float
)

/**
 * 100% Offline Procedural SFX & Synced Footstep Synthesizer.
 * Generates low-pass filtered footstep thuds synced to every downward foot-plant phase
 * of walk/run cycles (stopping the exact frame speed == 0) plus built-in action SFX
 * ([SFX: WHOOSH], [SFX: TRAIN_HORN], [SFX: GASP], [SFX: THUD], etc.) mixed cleanly
 * underneath dialogue tracks without requiring any external WAV/MP3 files.
 */
object ProceduralSfxEngine {

    private val pcmCache = ConcurrentHashMap<Pair<ProceduralSfxPreset, Int>, FloatArray>()

    fun resolvePreset(rawTag: String?): ProceduralSfxPreset? {
        if (rawTag.isNullOrBlank()) return null
        val cleaned = rawTag.trim()
            .substringBeforeLast('.')
            .lowercase()
            .replace("-", "_")
            .replace(" ", "_")
            .replace(Regex("_+"), "_")
            .trim('_')
        val spaced = cleaned.replace("_", " ")
        return ProceduralSfxPreset.entries.firstOrNull { preset ->
            preset.name.lowercase() == cleaned ||
                preset.displayName.lowercase() == spaced ||
                preset.scriptAliases.any { alias ->
                    val a = alias.lowercase().replace("-", "_").replace(" ", "_")
                    a == cleaned || alias.lowercase() == spaced
                }
        }
    }

    /**
     * Deterministically extracts every foot-plant trigger for all visible moving characters
     * by stepping along the exact same velocity & stride-phase controller as SceneEvaluator.
     * Footsteps accelerate when running and stop on the exact frame horizontalSpeed == 0.
     */
    fun extractFootstepEvents(
        project: StoryProject,
        startTimeSec: Float = 0f,
        endTimeSec: Float = project.totalDurationSec
    ): List<FootstepTrigger> {
        val visibleChars = project.characters.filter { it.visible }
        if (visibleChars.isEmpty() || endTimeSec <= startTimeSec) return emptyList()

        val dt = 1f / 60f
        val triggers = mutableListOf<FootstepTrigger>()

        for (char in visibleChars) {
            val charEvents = project.timelineEvents
                .filter { it.trackType == TrackType.CHARACTER && it.characterName.equals(char.name, ignoreCase = true) }
                .sortedBy { it.startTimeSec }
            if (charEvents.isEmpty()) continue

            var prevHalfCycle = -1
            var lastStepTime = -10f
            var t = startTimeSec.coerceAtLeast(0f)

            while (t <= endTimeSec) {
                if (char.resolvedRigType == com.example.model.RigType.VEHICLE ||
                    !SceneEvaluator.isCharacterActiveInScene(project, char.name, t)
                ) {
                    prevHalfCycle = -1
                    t += dt
                    continue
                }
                val kin = SceneEvaluator.sampleCharacterKinematics(char, charEvents, t)
                val moving = kin.horizontalSpeed > SceneEvaluator.STOP_SPEED_EPSILON &&
                    (kin.isWalking || kin.isRunning)

                if (!moving) {
                    // Exact stop frame: reset stride half-cycle tracker so zero footsteps fire while idle
                    prevHalfCycle = -1
                } else {
                    // Each downward foot-plant occurs at stridePhase = (k + 0.5) * PI (max leg swing plant)
                    val halfCycle = kotlin.math.floor((kin.stridePhase / PI.toFloat()) + 0.5f).toInt()
                    val minGap = if (kin.isRunning) 0.16f else 0.28f
                    if (prevHalfCycle != -1 && halfCycle > prevHalfCycle && (t - lastStepTime) >= minGap) {
                        val speedGain = (kin.horizontalSpeed / 2.6f).coerceIn(0.65f, 1.15f)
                        val baseVol = if (kin.isRunning) 0.56f else 0.40f
                        triggers.add(
                            FootstepTrigger(
                                timeSec = t,
                                characterName = char.name,
                                isRunning = kin.isRunning,
                                speed = kin.horizontalSpeed,
                                volume = (baseVol * speedGain).coerceIn(0.25f, 0.72f)
                            )
                        )
                        lastStepTime = t
                    } else if (prevHalfCycle == -1 && kin.horizontalSpeed > SceneEvaluator.STOP_SPEED_EPSILON) {
                        // First push-off footstep right as character starts stepping
                        if ((t - lastStepTime) >= minGap) {
                            triggers.add(
                                FootstepTrigger(
                                    timeSec = t,
                                    characterName = char.name,
                                    isRunning = kin.isRunning,
                                    speed = kin.horizontalSpeed,
                                    volume = if (kin.isRunning) 0.48f else 0.34f
                                )
                            )
                            lastStepTime = t
                        }
                    }
                    prevHalfCycle = halfCycle
                }
                t += dt
            }
        }
        return triggers.sortedBy { it.timeSec }
    }

    /**
     * Synthesizes a normalized mono [-1, 1] FloatArray for the given procedural SFX preset.
     */
    fun synthesizePreset(
        preset: ProceduralSfxPreset,
        sampleRate: Int = AudioStudioEngine.MIX_SAMPLE_RATE
    ): FloatArray {
        return pcmCache.getOrPut(preset to sampleRate) {
            generatePresetSamples(preset, sampleRate)
        }
    }

    /**
     * Mixes both timeline [SFX: ...] preset events and automatic velocity-synced footsteps
     * directly into [mixFloat], ducking smoothly underneath active dialogue events so TTS voice stays clear.
     */
    fun mixProceduralSfxAndFootsteps(
        project: StoryProject,
        mixFloat: FloatArray,
        sampleRate: Int,
        startTimeSec: Float,
        endTimeSec: Float,
        handledUploadedSfxEventIds: Set<String> = emptySet()
    ) {
        if (mixFloat.isEmpty()) return

        val dialogueWindows = project.timelineEvents
            .filter { it.trackType == TrackType.DIALOGUE }
            .map { it.startTimeSec to it.endTimeSec }

        fun dialogueDuckFactor(timelineT: Float, isFootstep: Boolean): Float {
            val underDialogue = dialogueWindows.any { (s, e) -> timelineT in s..e }
            return when {
                !underDialogue -> 1.0f
                isFootstep -> 0.42f
                else -> 0.56f
            }
        }

        fun stampBuffer(samples: FloatArray, triggerTimeSec: Float, gain: Float, isFootstep: Boolean) {
            if (samples.isEmpty() || gain <= 0.001f) return
            val clipEnd = triggerTimeSec + samples.size.toFloat() / sampleRate
            if (clipEnd <= startTimeSec || triggerTimeSec >= endTimeSec) return

            val overlapStart = maxOf(startTimeSec, triggerTimeSec)
            val overlapEnd = minOf(endTimeSec, clipEnd)
            val dstStart = ((overlapStart - startTimeSec) * sampleRate).toInt().coerceIn(0, mixFloat.size)
            val dstEnd = ((overlapEnd - startTimeSec) * sampleRate).toInt().coerceIn(dstStart, mixFloat.size)

            for (dst in dstStart until dstEnd) {
                val timelineT = startTimeSec + dst.toFloat() / sampleRate
                val srcIdx = ((timelineT - triggerTimeSec) * sampleRate).toInt()
                if (srcIdx in samples.indices) {
                    val duck = dialogueDuckFactor(timelineT, isFootstep)
                    mixFloat[dst] += samples[srcIdx] * gain * duck
                }
            }
        }

        // 1. Automatic velocity-synced footsteps for all walking/running characters
        val footsteps = extractFootstepEvents(project, startTimeSec, endTimeSec)
        for (step in footsteps) {
            val preset = if (step.isRunning) ProceduralSfxPreset.FOOTSTEP_RUN else ProceduralSfxPreset.FOOTSTEP_WALK
            val buf = synthesizePreset(preset, sampleRate)
            stampBuffer(buf, step.timeSec, step.volume, isFootstep = true)
        }

        // 2. Script [SFX: ...] timeline events that use built-in procedural synthesis
        val sfxEvents = project.timelineEvents.filter {
            it.trackType == TrackType.SFX && it.id !in handledUploadedSfxEventIds
        }
        for (ev in sfxEvents) {
            val preset = resolvePreset(ev.sfxPreset ?: ev.audioFileName ?: ev.label) ?: continue
            val buf = synthesizePreset(preset, sampleRate)
            val gain = (ev.volume * preset.defaultVolume).coerceIn(0.1f, 1.0f)
            stampBuffer(buf, ev.startTimeSec, gain, isFootstep = false)
        }
    }

    private fun generatePresetSamples(preset: ProceduralSfxPreset, sampleRate: Int): FloatArray {
        val total = (preset.defaultDurationSec * sampleRate).toInt().coerceAtLeast(64)
        val out = FloatArray(total)
        val sr = sampleRate.toDouble()
        val dur = preset.defaultDurationSec.toDouble()
        var rng = (preset.ordinal + 1) * 2654435761L

        fun nextNoise(): Double {
            rng = rng * 6364136223846793005L + 1442695040888963407L
            val bits = ((rng ushr 33) and 0x7FFFFFFFL).toDouble() / 0x7FFFFFFFL.toDouble()
            return bits * 2.0 - 1.0
        }

        when (preset) {
            ProceduralSfxPreset.FOOTSTEP_WALK, ProceduralSfxPreset.FOOTSTEP_RUN -> {
                val isRun = preset == ProceduralSfxPreset.FOOTSTEP_RUN
                val startFreq = if (isRun) 155.0 else 118.0
                val endFreq = if (isRun) 54.0 else 46.0
                val lpCutoff = if (isRun) 480.0 else 360.0
                val rc = 1.0 / (2.0 * PI * lpCutoff)
                val dt = 1.0 / sr
                val alpha = dt / (rc + dt)
                var lpState = 0.0
                var phase = 0.0

                for (i in 0 until total) {
                    val t = i / sr
                    val u = (t / dur).coerceIn(0.0, 1.0)
                    val attack = (t / 0.004).coerceIn(0.0, 1.0)
                    val decay = exp(-u * (if (isRun) 7.5 else 6.2))
                    val freq = startFreq + (endFreq - startFreq) * sqrt(u)
                    phase += 2.0 * PI * freq / sr
                    val thud = sin(phase) * 0.72
                    val grit = nextNoise() * exp(-u * 14.0) * (if (isRun) 0.55 else 0.35)
                    val raw = (thud + grit) * attack * decay
                    lpState += alpha * (raw - lpState)
                    out[i] = (lpState * (if (isRun) 1.35 else 1.15)).toFloat().coerceIn(-0.95f, 0.95f)
                }
            }

            ProceduralSfxPreset.WHOOSH -> {
                var lp = 0.0
                var hpPrevIn = 0.0
                var hpPrevOut = 0.0
                for (i in 0 until total) {
                    val t = i / sr
                    val u = (t / dur).coerceIn(0.0, 1.0)
                    val env = sin(u * PI) * sin(u * PI)
                    val cutoff = 220.0 + 1850.0 * sin(u * PI)
                    val alphaLp = (1.0 / sr) / ((1.0 / (2.0 * PI * cutoff)) + (1.0 / sr))
                    val n = nextNoise()
                    lp += alphaLp * (n - lp)
                    // High-pass slightly to remove mud and keep airy swoosh
                    val hp = 0.96 * (hpPrevOut + lp - hpPrevIn)
                    hpPrevIn = lp
                    hpPrevOut = hp
                    val tonal = sin(2.0 * PI * (180.0 + 260.0 * sin(u * PI)) * t) * 0.16
                    out[i] = ((hp * 1.45 + tonal) * env * 0.85).toFloat().coerceIn(-0.95f, 0.95f)
                }
            }

            ProceduralSfxPreset.TRAIN_HORN -> {
                // Classic rich multi-chime locomotive horn (C#4 + F4 + A4 brass blend)
                var lp = 0.0
                val alphaLp = (1.0 / sr) / ((1.0 / (2.0 * PI * 1600.0)) + (1.0 / sr))
                for (i in 0 until total) {
                    val t = i / sr
                    val attack = (t / 0.07).coerceIn(0.0, 1.0)
                    val release = ((dur - t) / 0.28).coerceIn(0.0, 1.0)
                    val env = attack * release
                    val vib = 1.0 + 0.004 * sin(2.0 * PI * 5.2 * t)
                    val f1 = 277.18 * vib
                    val f2 = 349.23 * vib
                    val f3 = 440.00 * vib
                    fun brass(f: Double): Double =
                        sin(2.0 * PI * f * t) * 0.55 +
                            sin(2.0 * PI * f * 2.0 * t) * 0.28 +
                            sin(2.0 * PI * f * 3.0 * t) * 0.14
                    val raw = (brass(f1) + brass(f2) * 0.9 + brass(f3) * 0.7) / 2.4 + nextNoise() * 0.03
                    lp += alphaLp * (raw - lp)
                    out[i] = (lp * env * 0.78).toFloat().coerceIn(-0.95f, 0.95f)
                }
            }

            ProceduralSfxPreset.GASP -> {
                var lp = 0.0
                for (i in 0 until total) {
                    val t = i / sr
                    val u = (t / dur).coerceIn(0.0, 1.0)
                    val env = (t / 0.05).coerceIn(0.0, 1.0) * ((dur - t) / 0.16).coerceIn(0.0, 1.0)
                    val freq = 340.0 + 480.0 * u
                    val voice = sin(2.0 * PI * freq * t) * 0.34 + sin(2.0 * PI * freq * 1.48 * t) * 0.18
                    val breath = nextNoise() * 0.52
                    val alpha = (1.0 / sr) / ((1.0 / (2.0 * PI * (900.0 + 700.0 * u))) + (1.0 / sr))
                    lp += alpha * (breath - lp)
                    out[i] = ((voice + lp * 1.3) * env * 0.72).toFloat().coerceIn(-0.95f, 0.95f)
                }
            }

            ProceduralSfxPreset.THUD -> {
                var phase = 0.0
                var lp = 0.0
                val alpha = (1.0 / sr) / ((1.0 / (2.0 * PI * 320.0)) + (1.0 / sr))
                for (i in 0 until total) {
                    val t = i / sr
                    val u = (t / dur).coerceIn(0.0, 1.0)
                    val freq = 140.0 * exp(-u * 2.6) + 38.0
                    phase += 2.0 * PI * freq / sr
                    val env = (t / 0.004).coerceIn(0.0, 1.0) * exp(-u * 6.5)
                    val raw = sin(phase) * 0.85 + nextNoise() * exp(-u * 18.0) * 0.4
                    lp += alpha * (raw - lp)
                    out[i] = (lp * env * 1.15).toFloat().coerceIn(-0.95f, 0.95f)
                }
            }

            ProceduralSfxPreset.BOOM -> {
                var phase = 0.0
                var lp = 0.0
                val alpha = (1.0 / sr) / ((1.0 / (2.0 * PI * 260.0)) + (1.0 / sr))
                for (i in 0 until total) {
                    val t = i / sr
                    val u = (t / dur).coerceIn(0.0, 1.0)
                    val freq = 115.0 * exp(-u * 3.0) + 30.0
                    phase += 2.0 * PI * freq / sr
                    val env = (t / 0.005).coerceIn(0.0, 1.0) * exp(-u * 4.2)
                    val raw = sin(phase) * 0.75 + nextNoise() * 0.65
                    lp += alpha * (raw - lp)
                    out[i] = (lp * env * 1.25).toFloat().coerceIn(-0.95f, 0.95f)
                }
            }

            ProceduralSfxPreset.JUMP -> {
                var phase = 0.0
                for (i in 0 until total) {
                    val t = i / sr
                    val u = (t / dur).coerceIn(0.0, 1.0)
                    val freq = 195.0 + 380.0 * u * u
                    phase += 2.0 * PI * freq / sr
                    val env = (t / 0.01).coerceIn(0.0, 1.0) * ((dur - t) / 0.08).coerceIn(0.0, 1.0)
                    out[i] = ((sin(phase) * 0.65 + sin(phase * 2.0) * 0.2) * env).toFloat().coerceIn(-0.95f, 0.95f)
                }
            }

            ProceduralSfxPreset.SPLASH -> {
                var lp = 0.0
                for (i in 0 until total) {
                    val t = i / sr
                    val u = (t / dur).coerceIn(0.0, 1.0)
                    val env = (t / 0.015).coerceIn(0.0, 1.0) * exp(-u * 4.5)
                    val mod = 0.6 + 0.4 * abs(sin(2.0 * PI * 14.0 * t))
                    val alpha = (1.0 / sr) / ((1.0 / (2.0 * PI * (1800.0 - 1100.0 * u))) + (1.0 / sr))
                    lp += alpha * (nextNoise() - lp)
                    out[i] = (lp * mod * env * 1.25).toFloat().coerceIn(-0.95f, 0.95f)
                }
            }

            ProceduralSfxPreset.BELL -> {
                for (i in 0 until total) {
                    val t = i / sr
                    val u = (t / dur).coerceIn(0.0, 1.0)
                    val env = (t / 0.004).coerceIn(0.0, 1.0) * exp(-u * 4.8)
                    val tone = sin(2.0 * PI * 880.0 * t) * 0.55 +
                        sin(2.0 * PI * 1760.0 * t) * 0.28 +
                        sin(2.0 * PI * 2637.0 * t) * 0.14
                    out[i] = (tone * env * 0.80).toFloat().coerceIn(-0.95f, 0.95f)
                }
            }

            ProceduralSfxPreset.POP -> {
                var phase = 0.0
                for (i in 0 until total) {
                    val t = i / sr
                    val u = (t / dur).coerceIn(0.0, 1.0)
                    val freq = 310.0 + 440.0 * u
                    phase += 2.0 * PI * freq / sr
                    val env = sin(u * PI)
                    out[i] = (sin(phase) * env * 0.72).toFloat().coerceIn(-0.95f, 0.95f)
                }
            }

            ProceduralSfxPreset.SIREN -> {
                var phase = 0.0
                for (i in 0 until total) {
                    val t = i / sr
                    val freq = 740.0 + 190.0 * sin(2.0 * PI * 1.6 * t)
                    phase += 2.0 * PI * freq / sr
                    val env = (t / 0.05).coerceIn(0.0, 1.0) * ((dur - t) / 0.12).coerceIn(0.0, 1.0)
                    out[i] = ((sin(phase) * 0.6 + sin(phase * 2.0) * 0.18) * env * 0.62).toFloat().coerceIn(-0.95f, 0.95f)
                }
            }

            ProceduralSfxPreset.WIND -> {
                var lp = 0.0
                for (i in 0 until total) {
                    val t = i / sr
                    val u = (t / dur).coerceIn(0.0, 1.0)
                    val env = sin(u * PI)
                    val cutoff = 280.0 + 380.0 * sin(u * PI)
                    val alpha = (1.0 / sr) / ((1.0 / (2.0 * PI * cutoff)) + (1.0 / sr))
                    lp += alpha * (nextNoise() - lp)
                    out[i] = (lp * env * 1.1).toFloat().coerceIn(-0.95f, 0.95f)
                }
            }
        }
        return out
    }
}
