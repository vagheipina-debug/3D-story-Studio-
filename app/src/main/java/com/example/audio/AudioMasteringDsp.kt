package com.example.audio

import com.example.model.AmbiencePreset
import com.example.model.BgmMoodPreset
import com.example.model.EnvironmentPreset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * Pure Kotlin 48 kHz Audio Mastering & Ambient Storytelling DSP Engine.
 * - Clean resampling to 48,000 Hz
 * - 120 ms start/end silence padding so syllables never clip
 * - Peaking de-esser biquad filter (6500 Hz, -2.5 dB, Q = 2.0) to tame metallic TTS sibilance
 * - Subtle 6% wet early-reflection room ambience so voices sit naturally in the 3D scene
 * - Loopable mood BGM synthesis (Morning Town, Playful Chase, Evening Calm, Night Lullaby)
 *   with smooth Auto-Ducking (18% during dialogue, 60% in pauses)
 * - Procedural scene ambience (birds, fountain water, night crickets, traffic, rain/wind, room tone)
 */
object AudioMasteringDsp {

    const val MASTER_SAMPLE_RATE = 48000
    const val DEFAULT_SILENCE_PAD_MS = 120
    const val DE_ESSER_FREQ_HZ = 6500.0
    const val DE_ESSER_GAIN_DB = -2.5
    const val DE_ESSER_Q = 2.0
    const val DEFAULT_ROOM_AMBIENCE_WET = 0.06f
    const val DEFAULT_DUCKED_BGM_GAIN = 0.18f
    const val DEFAULT_BGM_PAUSE_GAIN = 0.60f
    const val EXPORT_AUDIO_BITRATE_KBPS = 192

    /**
     * Resamples mono 16-bit PCM cleanly using linear interpolation to [dstRate] (default 48,000 Hz).
     */
    fun resamplePcm16(input: ShortArray, srcRate: Int, dstRate: Int = MASTER_SAMPLE_RATE): ShortArray {
        if (input.isEmpty() || srcRate <= 0 || dstRate <= 0 || srcRate == dstRate) return input
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        val outLen = (input.size / ratio).toInt().coerceAtLeast(1)
        return ShortArray(outLen) { i ->
            val srcPos = i * ratio
            val i0 = srcPos.toInt().coerceIn(0, input.lastIndex)
            val i1 = (i0 + 1).coerceIn(0, input.lastIndex)
            val frac = srcPos - i0
            val v = input[i0] * (1.0 - frac) + input[i1] * frac
            v.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    /**
     * Adds [padMs] (default 120 ms) of silence to both start and end of a PCM clip
     * so leading consonants and trailing syllables never get clipped by encoders or playback buffers.
     */
    fun padSilencePcm16(
        input: ShortArray,
        sampleRate: Int = MASTER_SAMPLE_RATE,
        padMs: Int = DEFAULT_SILENCE_PAD_MS
    ): ShortArray {
        if (padMs <= 0 || sampleRate <= 0) return input
        val padSamples = ((sampleRate * padMs) / 1000).coerceAtLeast(1)
        val out = ShortArray(input.size + padSamples * 2)
        System.arraycopy(input, 0, out, padSamples, input.size)
        return out
    }

    /**
     * Applies a peaking EQ biquad filter (RBJ cookbook) tuned to tame metallic TTS sibilance
     * at 6500 Hz, -2.5 dB, Q = 2.0 by default.
     */
    fun applyPeakingDeEsser(
        samples: FloatArray,
        sampleRate: Int = MASTER_SAMPLE_RATE,
        centerFreqHz: Double = DE_ESSER_FREQ_HZ,
        gainDb: Double = DE_ESSER_GAIN_DB,
        q: Double = DE_ESSER_Q
    ): FloatArray {
        if (samples.isEmpty() || sampleRate <= 0) return samples
        val nyquist = sampleRate * 0.49
        val fc = centerFreqHz.coerceIn(100.0, nyquist)
        val a = 10.0.pow(gainDb / 40.0)
        val omega = 2.0 * PI * fc / sampleRate
        val sn = sin(omega)
        val cs = cos(omega)
        val alpha = sn / (2.0 * q.coerceAtLeast(0.1))

        val b0 = 1.0 + alpha * a
        val b1 = -2.0 * cs
        val b2 = 1.0 - alpha * a
        val a0 = 1.0 + alpha / a
        val a1 = -2.0 * cs
        val a2 = 1.0 - alpha / a

        val nb0 = b0 / a0
        val nb1 = b1 / a0
        val nb2 = b2 / a0
        val na1 = a1 / a0
        val na2 = a2 / a0

        val out = FloatArray(samples.size)
        var z1 = 0.0
        var z2 = 0.0
        for (i in samples.indices) {
            val x = samples[i].toDouble()
            val y = nb0 * x + z1
            z1 = nb1 * x - na1 * y + z2
            z2 = nb2 * x - na2 * y
            out[i] = y.toFloat()
        }
        return out
    }

    /**
     * Adds subtle multi-tap early-reflection room ambience (default 6% wet) so dry TTS voices
     * blend organically into the 3D scene instead of sounding sterile or robotic.
     */
    fun applyRoomAmbience(
        samples: FloatArray,
        sampleRate: Int = MASTER_SAMPLE_RATE,
        wetMix: Float = DEFAULT_ROOM_AMBIENCE_WET
    ): FloatArray {
        val wet = wetMix.coerceIn(0f, 0.35f)
        if (samples.isEmpty() || wet <= 0.0001f) return samples
        val dry = 1f - wet
        val taps = intArrayOf(
            (sampleRate * 0.017f).toInt().coerceAtLeast(1), // 17 ms
            (sampleRate * 0.031f).toInt().coerceAtLeast(1), // 31 ms
            (sampleRate * 0.047f).toInt().coerceAtLeast(1)  // 47 ms
        )
        val gains = floatArrayOf(0.50f, 0.32f, 0.18f)
        val out = FloatArray(samples.size)
        var lpState = 0f
        for (i in samples.indices) {
            var refl = 0f
            for (t in taps.indices) {
                val srcIdx = i - taps[t]
                if (srcIdx >= 0) refl += samples[srcIdx] * gains[t]
            }
            // Gentle warmth low-pass on the reflection tail so it stays soft and natural
            lpState += 0.28f * (refl - lpState)
            out[i] = samples[i] * dry + lpState * wet
        }
        return out
    }

    /**
     * Full anti-metallic dialogue mastering pass for a single TTS clip:
     * resample to 48 kHz -> peaking de-esser (6500 Hz, -2.5 dB, Q=2) -> 6% room warmth -> 120 ms pad.
     */
    fun masterDialogueClipPcm16(
        rawSamples: ShortArray,
        srcSampleRate: Int,
        targetSampleRate: Int = MASTER_SAMPLE_RATE,
        applyDeEsser: Boolean = true,
        roomAmbienceWet: Float = DEFAULT_ROOM_AMBIENCE_WET,
        padMs: Int = DEFAULT_SILENCE_PAD_MS
    ): ShortArray {
        if (rawSamples.isEmpty()) return rawSamples
        val resampled = resamplePcm16(rawSamples, srcSampleRate, targetSampleRate)
        var floats = FloatArray(resampled.size) { resampled[it] / 32768f }
        if (applyDeEsser) {
            floats = applyPeakingDeEsser(floats, targetSampleRate)
        }
        if (roomAmbienceWet > 0.001f) {
            floats = applyRoomAmbience(floats, targetSampleRate, roomAmbienceWet)
        }
        val mastered = ShortArray(floats.size) { i ->
            (floats[i].coerceIn(-0.98f, 0.98f) * Short.MAX_VALUE).toInt().toShort()
        }
        return padSilencePcm16(mastered, targetSampleRate, padMs)
    }

    /**
     * Pre-sorted, merged disjoint dialogue windows for O(log N) binary search
     * and O(1) amortized sequential lookup during 48 kHz audio mixing.
     */
    class IndexedDialogueWindows internal constructor(
        val starts: FloatArray,
        val ends: FloatArray
    ) {
        val size: Int get() = starts.size
        fun isEmpty(): Boolean = starts.isEmpty()

        /** O(log N) check whether [timelineSec] falls inside any dialogue window. */
        fun contains(timelineSec: Float): Boolean {
            if (starts.isEmpty()) return false
            val idx = findWindowIndex(timelineSec)
            if (idx in starts.indices && timelineSec >= starts[idx] && timelineSec <= ends[idx]) return true
            val prev = idx - 1
            return prev >= 0 && timelineSec >= starts[prev] && timelineSec <= ends[prev]
        }

        /** Returns the first index whose start >= [timelineSec] (or [size] if none). */
        internal fun findWindowIndex(timelineSec: Float): Int {
            var lo = 0
            var hi = starts.size
            while (lo < hi) {
                val mid = (lo + hi) ushr 1
                if (starts[mid] < timelineSec) lo = mid + 1 else hi = mid
            }
            return lo
        }
    }

    /**
     * Sorts and merges overlapping/adjacent dialogue windows once so per-sample ducking
     * never linearly scans the full dialogue list at 48,000 samples/sec.
     */
    fun indexDialogueWindows(dialogueWindows: List<Pair<Float, Float>>): IndexedDialogueWindows {
        if (dialogueWindows.isEmpty()) return IndexedDialogueWindows(FloatArray(0), FloatArray(0))
        val valid = dialogueWindows
            .filter { it.second >= it.first }
            .sortedBy { it.first }
        if (valid.isEmpty()) return IndexedDialogueWindows(FloatArray(0), FloatArray(0))

        val mergedStarts = ArrayList<Float>(valid.size)
        val mergedEnds = ArrayList<Float>(valid.size)
        var curStart = valid[0].first
        var curEnd = valid[0].second
        for (i in 1 until valid.size) {
            val (s, e) = valid[i]
            if (s <= curEnd) {
                if (e > curEnd) curEnd = e
            } else {
                mergedStarts.add(curStart)
                mergedEnds.add(curEnd)
                curStart = s
                curEnd = e
            }
        }
        mergedStarts.add(curStart)
        mergedEnds.add(curEnd)

        val startsArr = FloatArray(mergedStarts.size) { mergedStarts[it] }
        val endsArr = FloatArray(mergedEnds.size) { mergedEnds[it] }
        return IndexedDialogueWindows(startsArr, endsArr)
    }

    /**
     * Evaluates smooth auto-ducked BGM gain at timeline time [timelineSec] in O(log N)
     * using pre-sorted merged [indexedWindows].
     */
    fun computeAutoDuckGain(
        timelineSec: Float,
        indexedWindows: IndexedDialogueWindows,
        pauseGain: Float = DEFAULT_BGM_PAUSE_GAIN,
        duckedGain: Float = DEFAULT_DUCKED_BGM_GAIN,
        rampSec: Float = 0.15f
    ): Float {
        if (indexedWindows.isEmpty()) return pauseGain
        val ramp = rampSec.coerceAtLeast(0.01f)
        val idx = indexedWindows.findWindowIndex(timelineSec)
        return evaluateDuckFactorAround(timelineSec, indexedWindows, idx, pauseGain, duckedGain, ramp)
    }

    /**
     * O(1) amortized sequential evaluator for monotonic [timelineSec] scans across a 48 kHz slice.
     * Caller maintains a single-element [cursor] array initialized to `intArrayOf(0)` (or seeded via binary search).
     */
    fun computeAutoDuckGainSequential(
        timelineSec: Float,
        indexedWindows: IndexedDialogueWindows,
        cursor: IntArray,
        pauseGain: Float = DEFAULT_BGM_PAUSE_GAIN,
        duckedGain: Float = DEFAULT_DUCKED_BGM_GAIN,
        rampSec: Float = 0.15f
    ): Float {
        val count = indexedWindows.size
        if (count == 0) return pauseGain
        val ramp = rampSec.coerceAtLeast(0.01f)
        val ends = indexedWindows.ends
        var c = cursor[0].coerceIn(0, count)
        while (c < count && timelineSec > ends[c] + ramp) {
            c++
        }
        cursor[0] = c
        return evaluateDuckFactorAround(timelineSec, indexedWindows, c, pauseGain, duckedGain, ramp)
    }

    private fun evaluateDuckFactorAround(
        timelineSec: Float,
        indexedWindows: IndexedDialogueWindows,
        idx: Int,
        pauseGain: Float,
        duckedGain: Float,
        ramp: Float
    ): Float {
        val starts = indexedWindows.starts
        val ends = indexedWindows.ends
        val count = starts.size
        var minFactor = 1f

        // Check previous interval (covers inside-window or trailing release ramp)
        val prev = idx - 1
        if (prev >= 0 && prev < count) {
            val s = starts[prev]
            val e = ends[prev]
            val f = when {
                timelineSec in s..e -> 0f
                timelineSec > e && timelineSec <= e + ramp -> (timelineSec - e) / ramp
                timelineSec < s && timelineSec >= s - ramp -> (s - timelineSec) / ramp
                else -> 1f
            }
            if (f <= 0f) return duckedGain
            if (f < minFactor) minFactor = f
        }

        // Check current/next interval (covers leading attack ramp or inside-window)
        if (idx in 0 until count) {
            val s = starts[idx]
            val e = ends[idx]
            val f = when {
                timelineSec in s..e -> 0f
                timelineSec < s && timelineSec >= s - ramp -> (s - timelineSec) / ramp
                timelineSec > e && timelineSec <= e + ramp -> (timelineSec - e) / ramp
                else -> 1f
            }
            if (f <= 0f) return duckedGain
            if (f < minFactor) minFactor = f
        }

        return duckedGain + (pauseGain - duckedGain) * minFactor.coerceIn(0f, 1f)
    }

    /**
     * Evaluates smooth auto-ducked BGM gain at timeline time [timelineSec]:
     * - Lowers to [duckedGain] (default 0.18f = 18%) during active dialogue
     * - Swells smoothly to [pauseGain] (default 0.60f = 60%) during pauses
     * - Uses linear ramp of [rampSec] (default 0.15s = 150ms) around dialogue edges
     */
    fun computeAutoDuckGain(
        timelineSec: Float,
        dialogueWindows: List<Pair<Float, Float>>,
        pauseGain: Float = DEFAULT_BGM_PAUSE_GAIN,
        duckedGain: Float = DEFAULT_DUCKED_BGM_GAIN,
        rampSec: Float = 0.15f
    ): Float {
        if (dialogueWindows.isEmpty()) return pauseGain
        return computeAutoDuckGain(
            timelineSec = timelineSec,
            indexedWindows = indexDialogueWindows(dialogueWindows),
            pauseGain = pauseGain,
            duckedGain = duckedGain,
            rampSec = rampSec
        )
    }

    /**
     * Renders a loopable procedural mood BGM sample at timeline position [t] seconds.
     */
    fun sampleBgmMood(mood: BgmMoodPreset, t: Double): Float {
        return when (mood) {
            BgmMoodPreset.NONE -> 0f
            BgmMoodPreset.MORNING_TOWN -> {
                // Bright warm major chord pad (C - G - Am - F) with gentle plucked pulse
                val chords = arrayOf(
                    doubleArrayOf(261.63, 329.63, 392.00),
                    doubleArrayOf(196.00, 246.94, 293.66),
                    doubleArrayOf(220.00, 261.63, 329.63),
                    doubleArrayOf(174.61, 220.00, 261.63)
                )
                val c = chords[((t / 2.5).toInt()) % chords.size]
                val beatEnv = 0.65 + 0.35 * sin(2.0 * PI * 1.6 * t)
                val pad = (sin(2.0 * PI * c[0] * t) + 0.6 * sin(2.0 * PI * c[1] * t) + 0.45 * sin(2.0 * PI * c[2] * t)) / 2.05
                (pad * beatEnv * 0.22).toFloat()
            }
            BgmMoodPreset.PLAYFUL_CHASE, BgmMoodPreset.COMEDY -> {
                // Upbeat bouncy staccato bass + marimba-like triad bounce
                val notes = doubleArrayOf(261.63, 329.63, 392.00, 329.63, 293.66, 349.23, 440.00, 392.00)
                val stepDur = 0.22
                val idx = ((t / stepDur).toInt()) % notes.size
                val local = t % stepDur
                val pluck = kotlin.math.exp(-local * 14.0)
                val bass = sin(2.0 * PI * (notes[idx] * 0.5) * t) * 0.55
                val lead = sin(2.0 * PI * notes[idx] * t) * 0.45
                ((bass + lead) * pluck * 0.28).toFloat()
            }
            BgmMoodPreset.EVENING_CALM, BgmMoodPreset.EMOTIONAL -> {
                // Slow warm dusk chord swell (Fmaj7 - C - Dm7 - Am)
                val chords = arrayOf(
                    doubleArrayOf(174.61, 220.00, 261.63, 329.63),
                    doubleArrayOf(196.00, 246.94, 293.66, 392.00),
                    doubleArrayOf(146.83, 220.00, 261.63, 349.23),
                    doubleArrayOf(164.81, 220.00, 261.63, 329.63)
                )
                val c = chords[((t / 4.0).toInt()) % chords.size]
                val swell = 0.72 + 0.28 * cos(2.0 * PI * 0.25 * t)
                val sum = c.sumOf { sin(2.0 * PI * it * t) } / c.size
                (sum * swell * 0.20).toFloat()
            }
            BgmMoodPreset.NIGHT_LULLABY, BgmMoodPreset.NIGHT -> {
                // Soft celesta/music-box bell arpeggio over warm low drone
                val arp = doubleArrayOf(329.63, 392.00, 493.88, 392.00, 261.63, 329.63)
                val step = 0.85
                val idx = ((t / step).toInt()) % arp.size
                val local = t % step
                val bell = sin(2.0 * PI * arp[idx] * t) * kotlin.math.exp(-local * 4.0) * 0.35
                val drone = sin(2.0 * PI * 130.81 * t) * 0.25
                ((bell + drone) * 0.24).toFloat()
            }
            BgmMoodPreset.SUSPENSE -> {
                val pulse = 0.6 + 0.4 * abs(sin(2.0 * PI * 0.5 * t))
                val low = sin(2.0 * PI * 73.42 * t) * 0.55 + sin(2.0 * PI * 77.78 * t) * 0.35
                (low * pulse * 0.20).toFloat()
            }
            BgmMoodPreset.ACTION -> {
                val step = 0.25
                val local = t % step
                val hit = kotlin.math.exp(-local * 10.0)
                val bass = sin(2.0 * PI * 110.0 * t) * 0.65 + sin(2.0 * PI * 164.81 * t) * 0.35
                (bass * hit * 0.28).toFloat()
            }
        }
    }

    /**
     * Resolves an automatic scene ambience preset from the active 3D environment.
     */
    fun resolveAmbienceForEnvironment(
        configured: AmbiencePreset,
        env: EnvironmentPreset
    ): AmbiencePreset {
        if (configured != AmbiencePreset.AUTO_FROM_SCENE) return configured
        return when (env) {
            EnvironmentPreset.FOREST_CAMPFIRE,
            EnvironmentPreset.CYBERPUNK_ALLEY,
            EnvironmentPreset.CITY_STREET -> AmbiencePreset.NIGHT_CRICKETS
            EnvironmentPreset.PARK,
            EnvironmentPreset.PARK_FOUNTAIN,
            EnvironmentPreset.MOUNTAIN_WATERFALL -> AmbiencePreset.FOUNTAIN_WATER
            EnvironmentPreset.MODERN_CITY,
            EnvironmentPreset.TRAIN_STATION,
            EnvironmentPreset.HIGHWAY_BRIDGE,
            EnvironmentPreset.POLICE_STATION -> AmbiencePreset.CITY_TRAFFIC
            EnvironmentPreset.CLASSROOM,
            EnvironmentPreset.OFFICE,
            EnvironmentPreset.HOSPITAL_WARD,
            EnvironmentPreset.LIBRARY,
            EnvironmentPreset.MODERN_KITCHEN,
            EnvironmentPreset.COZY_BEDROOM,
            EnvironmentPreset.HOUSE_INTERIOR,
            EnvironmentPreset.INDOOR_ROOM,
            EnvironmentPreset.SHOP,
            EnvironmentPreset.COURTROOM,
            EnvironmentPreset.BANK_VAULT,
            EnvironmentPreset.SHOPPING_MALL,
            EnvironmentPreset.CAFE_BAKERY,
            EnvironmentPreset.TV_NEWS_STUDIO,
            EnvironmentPreset.SCIENCE_LAB,
            EnvironmentPreset.SPACESHIP_BRIDGE -> AmbiencePreset.INDOOR_ROOM
            else -> AmbiencePreset.TOWN_BIRDS
        }
    }

    /**
     * Samples subtle loopable procedural scene ambience (birds, fountain water, night crickets, etc.).
     */
    fun sampleAmbience(preset: AmbiencePreset, t: Double, sampleIndex: Int): Float {
        // Deterministic pseudo-noise without allocations
        val hash = sin(sampleIndex * 12.9898 + 78.233) * 43758.5453
        val noise = (hash - kotlin.math.floor(hash)) * 2.0 - 1.0
        return when (preset) {
            AmbiencePreset.OFF, AmbiencePreset.AUTO_FROM_SCENE -> 0f
            AmbiencePreset.TOWN_BIRDS -> {
                val chirpPeriod = t % 2.4
                val chirp = if (chirpPeriod in 0.0..0.16) {
                    val f = 2600.0 + 1400.0 * sin(chirpPeriod * 36.0)
                    sin(2.0 * PI * f * chirpPeriod) * sin((chirpPeriod / 0.16) * PI) * 0.35
                } else 0.0
                (chirp + noise * 0.04).toFloat()
            }
            AmbiencePreset.FOUNTAIN_WATER -> {
                val shimmer = 0.65 + 0.35 * sin(2.0 * PI * 3.1 * t)
                (noise * 0.22 * shimmer).toFloat()
            }
            AmbiencePreset.NIGHT_CRICKETS -> {
                val gate = if ((t % 1.1) < 0.32) abs(sin(2.0 * PI * 18.0 * t)) else 0.0
                val cricket = sin(2.0 * PI * 4100.0 * t) * gate * 0.22
                (cricket + noise * 0.03).toFloat()
            }
            AmbiencePreset.CITY_TRAFFIC -> {
                val swell = 0.55 + 0.45 * sin(2.0 * PI * 0.18 * t)
                (noise * 0.18 * swell + sin(2.0 * PI * 68.0 * t) * 0.08 * swell).toFloat()
            }
            AmbiencePreset.RAIN_WIND -> {
                val gust = 0.6 + 0.4 * sin(2.0 * PI * 0.27 * t)
                (noise * 0.28 * gust).toFloat()
            }
            AmbiencePreset.INDOOR_ROOM -> {
                (noise * 0.05 + sin(2.0 * PI * 58.0 * t) * 0.02).toFloat()
            }
        }
    }
}
