package com.example.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import com.example.model.AudioAsset
import com.example.model.AudioCategory
import com.example.model.CharacterPresetType
import com.example.model.CharacterProfile
import com.example.model.CharacterVoiceProfile
import com.example.model.LipSyncSettings
import com.example.model.StoryProject
import com.example.model.TimelineEvent
import com.example.model.TrackType
import com.example.model.VoiceEngineMode
import com.example.model.VoiceGender
import com.example.model.WordTiming
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

data class OfflineTtsVoiceInfo(
    val name: String,
    val displayName: String,
    val localeTag: String
)

data class CapturedWordBoundary(
    val charStart: Int,
    val charEnd: Int,
    val timestampMs: Long
)

data class DecodedPcmAudio(
    val sampleRate: Int,
    val samples: ShortArray // Mono 16-bit PCM normalized at MIX_SAMPLE_RATE
) {
    val durationMs: Long get() = (samples.size * 1000L) / sampleRate.coerceAtLeast(1)
    val durationSec: Float get() = durationMs / 1000f
}

/**
 * Real Android Audio & Lip-Sync Engine:
 * - Decodes user-uploaded MP3/WAV/M4A files via MediaExtractor + MediaCodec (plus direct fast WAV reader)
 * - Trims leading/trailing silence (< -45 dB) so dialogue starts cleanly at 0.000s with exact millisecond length
 * - Computes real waveform peaks, 30 Hz (~33 ms) RMS amplitude envelopes, and WordBoundary timestamps
 * - Enforces native hi-IN male/female voices and safe Hindi rate/pitch prosody limits
 * - Mixes multi-track dialogue, SFX, and background music in real time via AudioTrack and offline for MP4 export
 */
class AudioStudioEngine(private val context: Context) {

    companion object {
        const val MIX_SAMPLE_RATE = AudioMasteringDsp.MASTER_SAMPLE_RATE
        const val ENVELOPE_FPS = 30 // ~33.3 ms per RMS window for tight Hindi lip-sync
        const val SILENCE_THRESHOLD_DB = -45.0
        const val PCM_CACHE_MAX_BYTES = 28L * 1024L * 1024L // 28 MB hard cap for decoded PCM clips

        private val WORD_SPLIT_REGEX = Regex("\\S+")

        fun computeExactDurationMs(sampleCount: Int, sampleRate: Int): Long {
            if (sampleCount <= 0 || sampleRate <= 0) return 0L
            return ((sampleCount.toDouble() * 1000.0) / sampleRate.toDouble()).roundToLong()
        }

        /**
         * Trims leading and trailing silence below [thresholdDb] (default -45 dB) from mono 16-bit PCM
         * so speech starts at 0.000s and returns (trimmedSamples, leadingTrimmedMs).
         */
        fun trimSilencePcm(
            samples: ShortArray,
            sampleRate: Int,
            thresholdDb: Double = SILENCE_THRESHOLD_DB,
            padMs: Int = 15
        ): Pair<ShortArray, Long> {
            if (samples.isEmpty() || sampleRate <= 0) return samples to 0L
            val linearThreshold = 10.0.pow(thresholdDb / 20.0) // -45 dB ~= 0.005623
            val hop = (sampleRate / 100).coerceAtLeast(64) // 10 ms analysis frames
            val frameCount = (samples.size + hop - 1) / hop

            var firstActiveFrame = -1
            var lastActiveFrame = -1

            for (f in 0 until frameCount) {
                val start = f * hop
                val end = min(samples.size, start + hop)
                var sumSq = 0.0
                for (i in start until end) {
                    val norm = samples[i] / 32768.0
                    sumSq += norm * norm
                }
                val rms = sqrt(sumSq / (end - start).coerceAtLeast(1))
                if (rms >= linearThreshold) {
                    if (firstActiveFrame == -1) firstActiveFrame = f
                    lastActiveFrame = f
                }
            }

            if (firstActiveFrame == -1 || lastActiveFrame == -1) {
                // Entire clip is below -45 dB; preserve clip untouched
                return samples to 0L
            }

            val padSamples = ((sampleRate * padMs) / 1000).coerceAtLeast(0)
            val trimStart = (firstActiveFrame * hop - padSamples).coerceAtLeast(0)
            val trimEnd = min(samples.size, (lastActiveFrame + 1) * hop + padSamples)
            if (trimEnd <= trimStart) return samples to 0L

            val trimmed = samples.copyOfRange(trimStart, trimEnd)
            // Apply tiny 6ms edge anti-click ramp
            val rampSamples = min((sampleRate * 6) / 1000, trimmed.size / 4)
            for (i in 0 until rampSamples) {
                val gain = i.toFloat() / rampSamples.coerceAtLeast(1)
                trimmed[i] = (trimmed[i] * gain).toInt().toShort()
                val tailIdx = trimmed.lastIndex - i
                trimmed[tailIdx] = (trimmed[tailIdx] * gain).toInt().toShort()
            }

            val leadingTrimmedMs = computeExactDurationMs(trimStart, sampleRate)
            return trimmed to leadingTrimmedMs
        }

        fun computeAmplitudeEnvelopeStatic(
            samples: ShortArray,
            sampleRate: Int,
            fps: Int = ENVELOPE_FPS
        ): List<Float> {
            if (samples.isEmpty()) return emptyList()
            val window = (sampleRate / fps.coerceAtLeast(1)).coerceAtLeast(1)
            val frames = (samples.size + window - 1) / window
            return List(frames) { f ->
                val start = f * window
                val end = min(samples.size, start + window)
                var sumSq = 0.0
                for (i in start until end) {
                    val n = samples[i] / 32768.0
                    sumSq += n * n
                }
                val rms = sqrt(sumSq / (end - start).coerceAtLeast(1)).toFloat()
                (rms * 2.4f).coerceIn(0f, 1f)
            }
        }

        /**
         * Produces deterministic millisecond WordTiming intervals aligned to captured TTS word boundaries
         * (if emitted by Android TTS) or to actual active speech energy bursts in the 30 Hz RMS envelope.
         */
        fun alignWordTimingsToEnvelope(
            text: String,
            envelope: List<Float>,
            envelopeFps: Int,
            totalDurationMs: Long,
            capturedRangeEvents: List<CapturedWordBoundary> = emptyList(),
            leadingTrimmedMs: Long = 0L
        ): List<WordTiming> {
            if (text.isBlank() || totalDurationMs <= 0L) return emptyList()
            val matches = WORD_SPLIT_REGEX.findAll(text).toList()
            if (matches.isEmpty()) return emptyList()

            // Path 1: Use captured real TTS WordBoundary timestamps when available and valid
            if (capturedRangeEvents.size >= matches.size / 2 && capturedRangeEvents.size >= 2) {
                val sorted = capturedRangeEvents.sortedBy { it.charStart }
                val baseTs = sorted.first().timestampMs
                val result = mutableListOf<WordTiming>()
                for (i in sorted.indices) {
                    val cur = sorted[i]
                    val startMs = (cur.timestampMs - baseTs - leadingTrimmedMs).coerceIn(0L, totalDurationMs)
                    val endMs = if (i + 1 < sorted.size) {
                        (sorted[i + 1].timestampMs - baseTs - leadingTrimmedMs).coerceIn(startMs + 40L, totalDurationMs)
                    } else {
                        totalDurationMs
                    }
                    val safeStart = cur.charStart.coerceIn(0, text.length)
                    val safeEnd = cur.charEnd.coerceIn(safeStart, text.length)
                    val wordStr = text.substring(safeStart, safeEnd).trim().ifEmpty { continue }
                    result += WordTiming(
                        word = wordStr,
                        startMs = startMs,
                        endMs = endMs.coerceAtLeast(startMs + 40L),
                        charStart = safeStart,
                        charEnd = safeEnd
                    )
                }
                if (result.isNotEmpty()) return result
            }

            // Path 2: Align words proportionally to actual active speech energy in the RMS envelope
            val weights = matches.map { m ->
                // Devanagari + Latin character speech weight (exclude pure punctuation)
                val core = m.value.count { it.isLetterOrDigit() || it in '\u0900'..'\u097F' }
                core.coerceAtLeast(1).toDouble()
            }
            val totalWeight = weights.sum().coerceAtLeast(1.0)

            // Build cumulative active energy curve over the RMS envelope so words land on speech bursts
            val fps = envelopeFps.coerceAtLeast(1)
            val cumulative = DoubleArray(envelope.size + 1)
            if (envelope.isNotEmpty()) {
                for (i in envelope.indices) {
                    val energy = if (envelope[i] >= 0.06f) envelope[i].toDouble() + 0.15 else 0.02
                    cumulative[i + 1] = cumulative[i] + energy
                }
            }
            val totalEnergy = cumulative.lastOrNull() ?: 0.0

            fun energyFractionToMs(frac: Double): Long {
                if (envelope.isEmpty() || totalEnergy <= 0.001) {
                    return (frac * totalDurationMs).roundToLong().coerceIn(0L, totalDurationMs)
                }
                val target = frac.coerceIn(0.0, 1.0) * totalEnergy
                var lo = 0
                var hi = envelope.size
                while (lo < hi) {
                    val mid = (lo + hi) ushr 1
                    if (cumulative[mid] < target) lo = mid + 1 else hi = mid
                }
                val frameIdx = lo.coerceIn(0, envelope.size)
                return ((frameIdx.toDouble() * 1000.0) / fps.toDouble()).roundToLong().coerceIn(0L, totalDurationMs)
            }

            val out = ArrayList<WordTiming>(matches.size)
            var accWeight = 0.0
            for (i in matches.indices) {
                val m = matches[i]
                val startFrac = accWeight / totalWeight
                accWeight += weights[i]
                val endFrac = accWeight / totalWeight
                val sMs = energyFractionToMs(startFrac)
                val eMs = energyFractionToMs(endFrac).coerceAtLeast((sMs + 50L).coerceAtMost(totalDurationMs))
                out += WordTiming(
                    word = m.value,
                    startMs = sMs,
                    endMs = eMs,
                    charStart = m.range.first,
                    charEnd = m.range.last + 1
                )
            }
            return out
        }

        /**
         * Evaluates tight mouth-open value (0..1) from 30 Hz RMS amplitude envelope combined
         * with WordBoundary intervals so jaw opens cleanly during active Hindi words and closes on pauses.
         */
        fun evaluateMouthOpenForAsset(
            asset: AudioAsset,
            localTimeSec: Float,
            settings: LipSyncSettings
        ): Float {
            if (!settings.enabled || asset.muted) return 0f
            val env = asset.amplitudeEnvelope
            if (env.isEmpty()) return 0f
            val fps = asset.envelopeFps.coerceAtLeast(10)
            val exactF = localTimeSec * fps
            val idx0 = exactF.toInt().coerceIn(0, env.lastIndex)
            val idx1 = (idx0 + 1).coerceIn(0, env.lastIndex)
            val frac = (exactF - idx0).coerceIn(0f, 1f)
            val rawAmp = env[idx0] * (1f - frac) + env[idx1] * frac

            if (rawAmp < settings.silenceThreshold) return 0f
            val normalized = ((rawAmp - settings.silenceThreshold) / (1f - settings.silenceThreshold).coerceAtLeast(0.1f))
            var mouth = (normalized * settings.sensitivity).coerceIn(0f, 1f)

            // Combine with WordBoundary interval gating when word timings are present
            if (asset.wordTimings.isNotEmpty()) {
                val localMs = (localTimeSec * 1000f).roundToLong()
                val inWord = asset.wordTimings.any { localMs in (it.startMs - 25L)..(it.endMs + 25L) }
                if (!inWord) {
                    mouth *= 0.25f
                }
            }
            return mouth.coerceIn(0f, 1f)
        }

        fun findActiveWordTiming(asset: AudioAsset, localTimeSec: Float): WordTiming? {
            if (asset.wordTimings.isEmpty()) return null
            val localMs = (localTimeSec * 1000f).roundToLong()
            return asset.wordTimings.firstOrNull { localMs in it.startMs..it.endMs }
                ?: asset.wordTimings.lastOrNull { it.startMs <= localMs }
        }

        fun isDemoPlaceholderAsset(asset: AudioAsset): Boolean {
            return !asset.isTtsGenerated &&
                asset.category == AudioCategory.VOICE &&
                asset.displayName.contains("(Demo Cue)", ignoreCase = true)
        }
    }

    internal data class CachedPcmEntry(
        val lastModified: Long,
        val lengthBytes: Long,
        val audio: DecodedPcmAudio
    ) {
        val pcmByteSize: Long get() = audio.samples.size.toLong() * 2L
    }

    /**
     * Thread-safe byte-budgeted LRU cache capped at [maxBytes] (28 MB default)
     * so decoded 48 kHz WAV/MP3/TTS clips evict cleanly instead of growing unboundedly.
     */
    internal class PcmByteLruCache(val maxBytes: Long = PCM_CACHE_MAX_BYTES) {
        private val map = LinkedHashMap<String, CachedPcmEntry>(32, 0.75f, true)
        private var currentBytes: Long = 0L

        @Synchronized
        fun get(key: String): CachedPcmEntry? = map[key]

        @Synchronized
        fun put(key: String, entry: CachedPcmEntry) {
            val entryBytes = entry.pcmByteSize
            if (entryBytes <= 0L) return
            // Remove previous version of the same key if present
            map.remove(key)?.let { old -> currentBytes -= old.pcmByteSize }
            // Never cache a single clip larger than the entire cache budget
            if (entryBytes > maxBytes) return
            map[key] = entry
            currentBytes += entryBytes
            evictToLimit()
        }

        @Synchronized
        fun remove(key: String) {
            map.remove(key)?.let { old -> currentBytes -= old.pcmByteSize }
        }

        @Synchronized
        fun clear() {
            map.clear()
            currentBytes = 0L
        }

        @Synchronized
        fun sizeBytes(): Long = currentBytes

        @Synchronized
        fun entryCount(): Int = map.size

        private fun evictToLimit() {
            val iter = map.entries.iterator()
            while (currentBytes > maxBytes && iter.hasNext()) {
                val eldest = iter.next()
                currentBytes -= eldest.value.pcmByteSize
                iter.remove()
            }
            if (currentBytes < 0L) currentBytes = 0L
        }
    }

    private val audioDir: File by lazy {
        File(context.filesDir, "audio_assets").apply { mkdirs() }
    }

    private val audioManager: AudioManager? by lazy {
        context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    private val pcmCache = PcmByteLruCache(PCM_CACHE_MAX_BYTES)
    private val trackLock = Any()
    private val playbackGeneration = AtomicLong(0L)

    @Volatile
    private var activeTrack: AudioTrack? = null
    @Volatile
    private var currentPlaybackSpeed: Float = 1.0f
    @Volatile
    private var masterMuted: Boolean = false
    @Volatile
    private var voiceMuted: Boolean = false
    @Volatile
    private var sfxMuted: Boolean = false
    private var playbackJob: Job? = null
    private var liveTtsJob: Job? = null
    private var recordingJob: Job? = null
    private var activeFocusRequest: AudioFocusRequest? = null

    @Volatile
    private var isRecordingFlag = false

    private val ttsMutex = Mutex()
    @Volatile
    private var ttsEngine: TextToSpeech? = null
    private val pendingUtterances = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()
    private val utteranceWordRanges = ConcurrentHashMap<String, CopyOnWriteArrayList<CapturedWordBoundary>>()
    private val utteranceStartNano = ConcurrentHashMap<String, Long>()

    fun getAudioDirectory(): File = audioDir

    fun clearPcmCache() {
        pcmCache.clear()
    }

    private fun getOrDecodePcm(file: File): DecodedPcmAudio {
        if (!file.exists() || file.length() <= 0L) {
            return DecodedPcmAudio(MIX_SAMPLE_RATE, ShortArray(0))
        }
        val key = file.absolutePath
        val mod = file.lastModified()
        val len = file.length()
        pcmCache.get(key)?.let { cached ->
            if (cached.lastModified == mod && cached.lengthBytes == len && cached.audio.samples.isNotEmpty()) {
                return cached.audio
            }
        }
        val decoded = decodeFileToPcm(file)
        if (decoded.samples.isNotEmpty()) {
            pcmCache.put(key, CachedPcmEntry(mod, len, decoded))
        }
        return decoded
    }

    fun setMasterMuted(muted: Boolean) {
        masterMuted = muted
        synchronized(trackLock) {
            runCatching { activeTrack?.setVolume(if (muted) 0f else 1f) }
        }
        if (muted) {
            stopLiveTts()
        }
    }

    fun isMasterMuted(): Boolean = masterMuted

    fun setVoiceMuted(muted: Boolean) {
        voiceMuted = muted
        if (muted) {
            stopLiveTts()
        }
    }

    fun isVoiceMuted(): Boolean = voiceMuted

    fun setSfxMuted(muted: Boolean) {
        sfxMuted = muted
    }

    fun isSfxMuted(): Boolean = sfxMuted

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.25f, 2.0f)
        currentPlaybackSpeed = clamped
        synchronized(trackLock) {
            activeTrack?.let { applyTrackSpeedSafely(it, clamped) }
        }
    }

    private fun applyTrackSpeedSafely(track: AudioTrack, speed: Float) {
        runCatching {
            val params = track.playbackParams
            params.speed = speed.coerceIn(0.25f, 2.0f)
            track.playbackParams = params
        }
    }

    private fun requestMediaAudioFocus() {
        val am = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                    .build()
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(attrs)
                    .setAcceptsDelayedFocusGain(false)
                    .build()
                activeFocusRequest = req
                am.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            }
        }
    }

    private fun abandonMediaAudioFocus() {
        val am = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                activeFocusRequest?.let { am.abandonAudioFocusRequest(it) }
                activeFocusRequest = null
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(null)
            }
        }
    }

    /**
     * Generates clean deterministic placeholder WAV audio cues for the sample project so the user
     * can test synchronized playback, waveforms, lip-sync mouth movement, and MP4 audio export right away.
     * Users replace or upload their own MP3/WAV recordings at any time.
     */
    suspend fun ensureDemoAudioAssets(): List<AudioAsset> = withContext(Dispatchers.IO) {
        val specs = listOf(
            DemoSpec("sheru_01.wav", "Sheru Line 01 (Demo Cue)", AudioCategory.VOICE, 2.35f, 165f, 1),
            DemoSpec("raju_01.wav", "Raju Line 01 (Demo Cue)", AudioCategory.VOICE, 1.95f, 245f, 2),
            DemoSpec("gasp.wav", "Dramatic Gasp SFX", AudioCategory.SFX, 0.85f, 420f, 3),
            DemoSpec("sheru_02.wav", "Sheru Line 02 (Demo Cue)", AudioCategory.VOICE, 2.25f, 150f, 4),
            DemoSpec("raju_02.wav", "Raju Line 02 (Demo Cue)", AudioCategory.VOICE, 2.60f, 235f, 5),
            DemoSpec("bgm_town.wav", "Town Sunset Score (BGM)", AudioCategory.MUSIC, 16.0f, 110f, 6)
        )
        specs.map { spec ->
            val file = File(audioDir, spec.fileName)
            if (!file.exists() || file.length() < 44) {
                val pcm = synthesizeDemoCue(spec)
                writeWavFile(file, pcm, MIX_SAMPLE_RATE)
            }
            analyzeLocalAudioFile(file, spec.fileName, spec.displayName, spec.category)
        }
    }

    private data class DemoSpec(
        val fileName: String,
        val displayName: String,
        val category: AudioCategory,
        val durationSec: Float,
        val baseFreqHz: Float,
        val patternId: Int
    )

    private fun synthesizeDemoCue(spec: DemoSpec): ShortArray {
        val totalSamples = (spec.durationSec * MIX_SAMPLE_RATE).toInt()
        val out = ShortArray(totalSamples)
        when (spec.category) {
            AudioCategory.VOICE -> {
                // Syllabic formant-like modulated cadence so lip-sync opens/closes realistically per syllable
                val syllableHz = if (spec.patternId % 2 == 0) 4.4 else 3.8
                for (i in 0 until totalSamples) {
                    val t = i.toDouble() / MIX_SAMPLE_RATE
                    val globalEnv = smoothEdgeEnvelope(t, spec.durationSec.toDouble(), 0.06, 0.14)
                    val syllableGate = (0.5 + 0.5 * sin(2.0 * PI * syllableHz * t - 0.6))
                    val pause = if ((t > 0.85 && t < 1.02) || (t > 1.68 && t < 1.80)) 0.08 else 1.0
                    val amp = globalEnv * (syllableGate * syllableGate) * pause * 0.58
                    val pitchMod = spec.baseFreqHz * (1.0 + 0.12 * sin(2.0 * PI * 1.4 * t + spec.patternId))
                    val fundamental = sin(2.0 * PI * pitchMod * t)
                    val formant1 = 0.45 * sin(2.0 * PI * pitchMod * 2.02 * t)
                    val formant2 = 0.22 * sin(2.0 * PI * pitchMod * 3.1 * t)
                    val sample = (fundamental + formant1 + formant2) * amp * 0.55
                    out[i] = (sample.coerceIn(-0.95, 0.95) * Short.MAX_VALUE).toInt().toShort()
                }
            }
            AudioCategory.SFX -> {
                // Dramatic rising sweep + air burst for gasp SFX
                for (i in 0 until totalSamples) {
                    val t = i.toDouble() / MIX_SAMPLE_RATE
                    val env = smoothEdgeEnvelope(t, spec.durationSec.toDouble(), 0.04, 0.30)
                    val freq = 260.0 + 520.0 * (t / spec.durationSec)
                    val breath = sin(2.0 * PI * freq * t) * 0.35 + sin(2.0 * PI * (freq * 1.53) * t) * 0.25
                    val hashNoise = (sin(i * 12.9898) * 43758.5453) % 1.0
                    val sample = (breath + hashNoise * 0.25) * env * 0.72
                    out[i] = (sample.coerceIn(-0.95, 0.95) * Short.MAX_VALUE).toInt().toShort()
                }
            }
            AudioCategory.MUSIC -> {
                // Warm cinematic chord pad progression (Am - F - C - G)
                val chords = arrayOf(
                    doubleArrayOf(220.0, 261.63, 329.63),
                    doubleArrayOf(174.61, 220.0, 261.63),
                    doubleArrayOf(196.0, 246.94, 293.66),
                    doubleArrayOf(220.0, 261.63, 329.63)
                )
                for (i in 0 until totalSamples) {
                    val t = i.toDouble() / MIX_SAMPLE_RATE
                    val barIdx = ((t / 4.0).toInt()) % chords.size
                    val barLocal = t % 4.0
                    val chord = chords[barIdx]
                    val pulse = 0.75 + 0.25 * cos(2.0 * PI * 0.5 * barLocal)
                    val pad = (sin(2.0 * PI * chord[0] * t) +
                        0.7 * sin(2.0 * PI * chord[1] * t) +
                        0.55 * sin(2.0 * PI * chord[2] * t) +
                        0.6 * sin(2.0 * PI * (chord[0] * 0.5) * t)) / 2.85
                    val env = smoothEdgeEnvelope(t, spec.durationSec.toDouble(), 0.3, 0.6)
                    val sample = pad * pulse * env * 0.26
                    out[i] = (sample.coerceIn(-0.95, 0.95) * Short.MAX_VALUE).toInt().toShort()
                }
            }
        }
        return out
    }

    private fun smoothEdgeEnvelope(t: Double, total: Double, fadeIn: Double, fadeOut: Double): Double {
        val inGain = if (fadeIn > 0) (t / fadeIn).coerceIn(0.0, 1.0) else 1.0
        val outGain = if (fadeOut > 0) ((total - t) / fadeOut).coerceIn(0.0, 1.0) else 1.0
        return inGain * outGain
    }

    /**
     * Imports a user-selected audio file (MP3, WAV, M4A, OGG) from SAF URI into local project storage,
     * decodes it via MediaCodec, and extracts waveform peaks + lip-sync amplitude envelope.
     */
    suspend fun importAudioFromUri(
        uri: Uri,
        category: AudioCategory
    ): Result<AudioAsset> = withContext(Dispatchers.IO) {
        runCatching {
            val rawName = queryDisplayName(uri) ?: "audio_${System.currentTimeMillis()}.mp3"
            val sanitized = rawName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val destFile = File(audioDir, "${UUID.randomUUID().toString().take(6)}_$sanitized")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            } ?: error("Unable to open selected audio file.")

            analyzeLocalAudioFile(
                file = destFile,
                fileName = sanitized,
                displayName = sanitized.substringBeforeLast('.'),
                category = category
            )
        }
    }

    suspend fun analyzeLocalAudioFile(
        file: File,
        fileName: String,
        displayName: String,
        category: AudioCategory,
        assignedCharacterId: String? = null,
        isTtsGenerated: Boolean = false,
        generatedDialogueText: String? = null,
        resolvedVoiceId: String? = null,
        trimSilenceForVoice: Boolean = false,
        capturedWordBoundaries: List<CapturedWordBoundary> = emptyList()
    ): AudioAsset = withContext(Dispatchers.IO) {
        val rawDecoded = decodeFileToPcm(file)
        var leadingTrimmedMs = 0L
        val decoded = if (trimSilenceForVoice && rawDecoded.samples.isNotEmpty()) {
            val (trimmedSamples, trimmedLeadMs) = trimSilencePcm(
                samples = rawDecoded.samples,
                sampleRate = rawDecoded.sampleRate,
                thresholdDb = SILENCE_THRESHOLD_DB
            )
            leadingTrimmedMs = trimmedLeadMs
            val masteredSamples = if (isTtsGenerated) {
                AudioMasteringDsp.masterDialogueClipPcm16(
                    rawSamples = trimmedSamples,
                    srcSampleRate = rawDecoded.sampleRate,
                    targetSampleRate = MIX_SAMPLE_RATE,
                    applyDeEsser = true,
                    roomAmbienceWet = AudioMasteringDsp.DEFAULT_ROOM_AMBIENCE_WET,
                    padMs = AudioMasteringDsp.DEFAULT_SILENCE_PAD_MS
                )
            } else {
                trimmedSamples
            }
            if (file.name.lowercase().endsWith(".wav")) {
                writeWavFile(file, masteredSamples, MIX_SAMPLE_RATE)
            }
            DecodedPcmAudio(MIX_SAMPLE_RATE, masteredSamples)
        } else {
            rawDecoded
        }

        pcmCache.put(file.absolutePath, CachedPcmEntry(file.lastModified(), file.length(), decoded))
        val exactMs = decoded.durationMs.coerceAtLeast(150L)
        val peaks = computeWaveformPeaks(decoded.samples, 64)
        val envelope = computeAmplitudeEnvelopeStatic(decoded.samples, decoded.sampleRate, ENVELOPE_FPS)
        val wordTimings = if (!generatedDialogueText.isNullOrBlank()) {
            alignWordTimingsToEnvelope(
                text = generatedDialogueText,
                envelope = envelope,
                envelopeFps = ENVELOPE_FPS,
                totalDurationMs = exactMs,
                capturedRangeEvents = capturedWordBoundaries,
                leadingTrimmedMs = leadingTrimmedMs
            )
        } else {
            emptyList()
        }

        AudioAsset(
            fileName = fileName,
            displayName = displayName,
            category = category,
            localFilePath = file.absolutePath,
            durationSec = exactMs / 1000f,
            durationMs = exactMs,
            volume = if (category == AudioCategory.MUSIC) 0.45f else 1.0f,
            assignedCharacterId = assignedCharacterId,
            isTtsGenerated = isTtsGenerated,
            generatedDialogueText = generatedDialogueText,
            resolvedVoiceId = resolvedVoiceId,
            waveformPeaks = peaks,
            amplitudeEnvelope = envelope,
            envelopeFps = ENVELOPE_FPS,
            wordTimings = wordTimings
        )
    }

    // --- Built-in Offline Android Text-to-Speech (No Online API Required) ---

    private suspend fun ensureTtsReady(): TextToSpeech? {
        ttsEngine?.let { return it }
        val initDeferred = CompletableDeferred<Boolean>()
        val created = withContext(Dispatchers.Main) {
            runCatching {
                TextToSpeech(context.applicationContext) { status ->
                    initDeferred.complete(status == TextToSpeech.SUCCESS)
                }
            }.getOrNull()
        } ?: return null

        val ok = withTimeoutOrNull(6_000L) { initDeferred.await() } == true
        if (!ok) {
            runCatching { created.shutdown() }
            return null
        }
        created.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                if (utteranceId != null) {
                    utteranceStartNano[utteranceId] = System.nanoTime()
                }
            }

            override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                if (utteranceId != null) {
                    val startNs = utteranceStartNano[utteranceId] ?: System.nanoTime()
                    val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(0L)
                    utteranceWordRanges[utteranceId]?.add(CapturedWordBoundary(start, end, elapsedMs))
                }
            }

            override fun onDone(utteranceId: String?) {
                if (utteranceId != null) pendingUtterances.remove(utteranceId)?.complete(true)
            }

            @Deprecated("Deprecated in Android API")
            override fun onError(utteranceId: String?) {
                if (utteranceId != null) pendingUtterances.remove(utteranceId)?.complete(false)
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                if (utteranceId != null) pendingUtterances.remove(utteranceId)?.complete(false)
            }
        })
        runCatching {
            created.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
        }
        ttsEngine = created
        return created
    }

    /**
     * Lists installed voices on the device (preferring offline voices, falling back to all installed voices).
     */
    suspend fun listOfflineTtsVoices(): List<OfflineTtsVoiceInfo> = ttsMutex.withLock {
        val tts = ensureTtsReady() ?: return@withLock defaultFallbackLocales()
        val rawVoices = runCatching { tts.voices }.getOrNull().orEmpty()
        val allLocaleVoices = rawVoices
            .filter { it.locale != null }
            .sortedWith(compareBy<android.speech.tts.Voice> { it.locale.language }.thenBy { it.name })
        val offline = allLocaleVoices.filter { !it.isNetworkConnectionRequired }.ifEmpty { allLocaleVoices }

        if (offline.isEmpty()) {
            return@withLock defaultFallbackLocales()
        }

        // Group cleanly so users see friendly distinct offline voices without 100 cryptic internal IDs
        val localeCounters = mutableMapOf<String, Int>()
        val curated = mutableListOf<OfflineTtsVoiceInfo>()
        val priorityLangs = setOf("en", "hi", "gu", "es", "fr", "de", "ja")
        val ordered = offline.sortedBy { if (it.locale.language in priorityLangs) 0 else 1 }

        for (v in ordered) {
            val tag = v.locale.toLanguageTag()
            val idx = (localeCounters[tag] ?: 0) + 1
            if (idx > 3) continue // Keep up to 3 distinct offline voices per locale for fast selection
            localeCounters[tag] = idx
            val langLabel = v.locale.displayLanguage.replaceFirstChar { it.uppercase() }
            val country = v.locale.country.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
            curated.add(
                OfflineTtsVoiceInfo(
                    name = v.name,
                    displayName = "$langLabel$country · #$idx",
                    localeTag = tag
                )
            )
            if (curated.size >= 18) break
        }
        curated.ifEmpty { defaultFallbackLocales() }
    }

    private fun defaultFallbackLocales(): List<OfflineTtsVoiceInfo> = listOf(
        OfflineTtsVoiceInfo("", "English (US)", "en-US"),
        OfflineTtsVoiceInfo("", "English (UK)", "en-GB"),
        OfflineTtsVoiceInfo("", "Hindi (India)", "hi-IN"),
        OfflineTtsVoiceInfo("", "Gujarati (India)", "gu-IN")
    )

    /**
     * Synthesizes dialogue text into a silence-trimmed local WAV file using Android's built-in offline TextToSpeech:
     * - Strips bracketed stage/camera directions ([...]) and applies Unicode NFC normalization
     * - Forces native hi-IN male/female voices for Hindi (never routes Hindi text to en-US or en-IN)
     * - Automatically transliterates Romanized Hinglish to Devanagari when Hindi language mode is active
     * - Keeps Hindi pitch & speech rate inside safe prosody bounds (default 1.0x / +0Hz / +0%)
     * - Trims leading/trailing silence (< -45 dB) so speech starts at 0.000s with exact millisecond duration
     * - Captures WordBoundary timestamps & 30 Hz (~33 ms) RMS amplitude envelope for tight lip-sync
     */
    suspend fun synthesizeTtsToAsset(
        dialogueText: String,
        characterName: String,
        characterId: String?,
        voiceProfile: CharacterVoiceProfile,
        activeProjectLangCode: String? = null,
        characterPresetType: CharacterPresetType? = null,
        preferredFileName: String? = null
    ): Result<AudioAsset> = withContext(Dispatchers.IO) {
        val direction = VoiceActingDirector.inferActingDirection(
            rawDialogue = dialogueText,
            globalLanguageTag = activeProjectLangCode ?: voiceProfile.ttsLanguageTag
        )
        val processed = HindiTextProcessor.preprocessForTts(
            rawText = direction.fallbackText,
            voiceLanguageTag = voiceProfile.ttsLanguageTag,
            activeProjectLangCode = activeProjectLangCode
        )
        if (processed.spokenText.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Enter dialogue text before generating speech."))
        }
        val effectiveGender = HindiTextProcessor.resolveEffectiveGender(
            explicitGender = voiceProfile.voiceGender,
            presetType = characterPresetType
        )

        // Primary Engine: Acting-enabled Gemini TTS via Firebase AI Logic (no API key needed)
        val geminiResult = GeminiTtsService.synthesizeLine(
            rawDialogueText = dialogueText,
            characterName = characterName,
            gender = effectiveGender,
            defaultStyle = com.example.model.VoiceActingStyle.NATURAL,
            globalLanguageTag = activeProjectLangCode ?: voiceProfile.ttsLanguageTag
        )
        val geminiAudio = geminiResult.getOrNull()
        if (geminiAudio != null && geminiAudio.pcm16Samples.isNotEmpty()) {
            val mastered = AudioMasteringDsp.masterDialogueClipPcm16(
                rawSamples = geminiAudio.pcm16Samples,
                srcSampleRate = geminiAudio.sampleRate,
                targetSampleRate = MIX_SAMPLE_RATE,
                applyDeEsser = true,
                roomAmbienceWet = AudioMasteringDsp.DEFAULT_ROOM_AMBIENCE_WET,
                padMs = AudioMasteringDsp.DEFAULT_SILENCE_PAD_MS
            )
            val safeChar = characterName
                .lowercase()
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .ifBlank { "voice" }
            val fileName = preferredFileName?.takeIf { it.isNotBlank() }
                ?: "${safeChar}_gemini_${System.currentTimeMillis() % 100000L}.wav"
            val outFile = File(audioDir, fileName)
            pcmCache.remove(outFile.absolutePath)
            writeWavFile(outFile, mastered, MIX_SAMPLE_RATE)
            val snippet = processed.displaySubtitleText.take(28).let {
                if (processed.displaySubtitleText.length > 28) "$it…" else it
            }
            return@withContext Result.success(
                analyzeLocalAudioFile(
                    file = outFile,
                    fileName = fileName,
                    displayName = "$characterName: $snippet",
                    category = AudioCategory.VOICE,
                    assignedCharacterId = characterId,
                    isTtsGenerated = true,
                    generatedDialogueText = processed.displaySubtitleText,
                    resolvedVoiceId = "gemini:${geminiAudio.voiceName}",
                    trimSilenceForVoice = false
                )
            )
        }

        // Automatic Fallback: Offline device TTS
        ttsMutex.withLock {
            runCatching {
                val tts = ensureTtsReady()
                    ?: error("Built-in Android Text-to-Speech engine is unavailable on this device. Install an offline TTS voice in Android Settings or upload an MP3/WAV file.")

                val targetLocale = Locale.forLanguageTag(processed.resolvedLanguageTag)
                val allDeviceVoices = runCatching {
                    tts.voices?.filter { it.locale != null }.orEmpty()
                }.getOrDefault(emptyList())
                val allOfflineVoices = allDeviceVoices.filter { !it.isNetworkConnectionRequired }

                val resolvedVoiceTag: String
                if (processed.isHindi) {
                    // STRICT NATIVE HINDI RULE: Only allow hi-IN voices; NEVER fall back to en-IN or en-US.
                    // Prefer installed offline hi-IN voices first, then any installed hi-IN neural voice on device.
                    val offlineHindiVoices = allOfflineVoices.filter { v ->
                        v.locale.language.equals("hi", ignoreCase = true)
                    }
                    val allHindiVoices = allDeviceVoices.filter { v ->
                        v.locale.language.equals("hi", ignoreCase = true)
                    }
                    val chosenHindiVoice = selectNativeHindiVoice(
                        hindiVoices = offlineHindiVoices.ifEmpty { allHindiVoices },
                        preferredVoiceName = voiceProfile.ttsVoiceName,
                        gender = effectiveGender
                    )
                    if (chosenHindiVoice != null) {
                        tts.voice = chosenHindiVoice
                        resolvedVoiceTag = "${HindiTextProcessor.neuralHindiVoiceLabel(effectiveGender)} (${chosenHindiVoice.name})"
                    } else {
                        val langRes = tts.setLanguage(targetLocale)
                        if (langRes == TextToSpeech.LANG_MISSING_DATA || langRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                            error(
                                "Native Hindi (hi-IN) TTS voice data is not installed on this device. " +
                                    "Install Hindi (India) in Android Settings → Text-to-Speech, or upload a Hindi MP3/WAV recording."
                            )
                        }
                        resolvedVoiceTag = HindiTextProcessor.neuralHindiVoiceLabel(effectiveGender)
                    }

                    // Safe Hindi rate & pitch defaults: default 1.0x (+0% / +0Hz), clamped to ±12% pitch / ±10% rate
                    tts.setPitch(HindiTextProcessor.safeHindiPitch(voiceProfile.ttsPitch))
                    tts.setSpeechRate(HindiTextProcessor.safeHindiSpeechRate(voiceProfile.ttsSpeechRate))
                } else {
                    val voicePool = allOfflineVoices.ifEmpty { allDeviceVoices }
                    val chosenVoice = if (!voiceProfile.ttsVoiceName.isNullOrBlank()) {
                        voicePool.firstOrNull { it.name == voiceProfile.ttsVoiceName }
                    } else {
                        voicePool.firstOrNull { it.locale.language.equals(targetLocale.language, ignoreCase = true) }
                    }

                    if (chosenVoice != null) {
                        tts.voice = chosenVoice
                        resolvedVoiceTag = chosenVoice.name
                    } else {
                        val langRes = tts.setLanguage(targetLocale)
                        if (langRes == TextToSpeech.LANG_MISSING_DATA || langRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                            val usRes = tts.setLanguage(Locale.US)
                            if (usRes == TextToSpeech.LANG_MISSING_DATA || usRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                                tts.setLanguage(Locale.getDefault())
                            }
                        }
                        resolvedVoiceTag = processed.resolvedLanguageTag
                    }
                    tts.setPitch(voiceProfile.ttsPitch.coerceIn(0.65f, 1.55f))
                    tts.setSpeechRate(voiceProfile.ttsSpeechRate.coerceIn(0.70f, 1.45f))
                }

                val safeChar = characterName
                    .lowercase()
                    .replace(Regex("[^a-z0-9]+"), "_")
                    .trim('_')
                    .ifBlank { "voice" }
                val fileName = preferredFileName?.takeIf { it.isNotBlank() }
                    ?: "${safeChar}_tts_${System.currentTimeMillis() % 100000L}.wav"
                val outFile = File(audioDir, fileName)
                pcmCache.remove(outFile.absolutePath)

                val utteranceId = "tts_${UUID.randomUUID()}"
                val doneDeferred = CompletableDeferred<Boolean>()
                val rangeList = CopyOnWriteArrayList<CapturedWordBoundary>()
                pendingUtterances[utteranceId] = doneDeferred
                utteranceWordRanges[utteranceId] = rangeList
                utteranceStartNano[utteranceId] = System.nanoTime()

                val params = Bundle().apply {
                    putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, utteranceId)
                }

                // On Android 11+ (API 30+), ParcelFileDescriptor is significantly more reliable across SELinux sandboxes
                var queueStatus = TextToSpeech.ERROR
                var openedPfd: ParcelFileDescriptor? = null
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    openedPfd = runCatching {
                        ParcelFileDescriptor.open(
                            outFile,
                            ParcelFileDescriptor.MODE_CREATE or
                                ParcelFileDescriptor.MODE_READ_WRITE or
                                ParcelFileDescriptor.MODE_TRUNCATE
                        )
                    }.getOrNull()
                    if (openedPfd != null) {
                        queueStatus = runCatching {
                            tts.synthesizeToFile(processed.spokenText, params, openedPfd, utteranceId)
                        }.getOrDefault(TextToSpeech.ERROR)
                    }
                }
                if (queueStatus != TextToSpeech.SUCCESS) {
                    runCatching { openedPfd?.close() }
                    openedPfd = null
                    queueStatus = tts.synthesizeToFile(processed.spokenText, params, outFile, utteranceId)
                }

                if (queueStatus != TextToSpeech.SUCCESS) {
                    runCatching { openedPfd?.close() }
                    pendingUtterances.remove(utteranceId)
                    utteranceWordRanges.remove(utteranceId)
                    utteranceStartNano.remove(utteranceId)
                    error("Offline TTS could not queue speech synthesis. Verify the voice pack is installed or upload an MP3/WAV file.")
                }

                val finished = withTimeoutOrNull(20_000L) { doneDeferred.await() }
                runCatching { openedPfd?.close() }
                pendingUtterances.remove(utteranceId)
                val capturedRanges = utteranceWordRanges.remove(utteranceId)?.toList().orEmpty()
                utteranceStartNano.remove(utteranceId)

                // Give the TTS binder service up to 250ms to flush the WAV file descriptor to disk
                if (finished == true && (!outFile.exists() || outFile.length() <= 44L)) {
                    repeat(10) {
                        delay(25L)
                        if (outFile.exists() && outFile.length() > 44L) return@repeat
                    }
                }

                if (finished != true || !outFile.exists() || outFile.length() <= 44L) {
                    runCatching { if (outFile.exists()) outFile.delete() }
                    error("Offline TTS synthesis failed or produced empty audio. Ensure the voice pack is installed on your device.")
                }

                val snippet = processed.displaySubtitleText.take(28).let {
                    if (processed.displaySubtitleText.length > 28) "$it…" else it
                }
                analyzeLocalAudioFile(
                    file = outFile,
                    fileName = fileName,
                    displayName = "$characterName: $snippet",
                    category = AudioCategory.VOICE,
                    assignedCharacterId = characterId,
                    isTtsGenerated = true,
                    generatedDialogueText = processed.displaySubtitleText,
                    resolvedVoiceId = resolvedVoiceTag,
                    trimSilenceForVoice = true,
                    capturedWordBoundaries = capturedRanges
                )
            }
        }
    }

    /**
     * Speaks an unvoiced script dialogue line live through Android's built-in TTS engine during
     * timeline playback so pasted/compiled scripts produce real spoken voices immediately even
     * before running "Voice Script" to bake WAV files.
     */
    fun speakLiveDialogue(
        scope: CoroutineScope,
        dialogueText: String,
        character: CharacterProfile?,
        activeProjectLangCode: String?,
        playbackSpeed: Float = 1.0f
    ) {
        if (masterMuted || voiceMuted || dialogueText.isBlank()) return
        liveTtsJob?.cancel()
        liveTtsJob = scope.launch(Dispatchers.IO) {
            val voiceProfile = character?.voiceProfile ?: CharacterVoiceProfile()
            val processed = HindiTextProcessor.preprocessForTts(
                rawText = dialogueText,
                voiceLanguageTag = voiceProfile.ttsLanguageTag,
                activeProjectLangCode = activeProjectLangCode
            )
            if (processed.spokenText.isEmpty()) return@launch
            val effectiveGender = HindiTextProcessor.resolveEffectiveGender(
                explicitGender = voiceProfile.voiceGender,
                presetType = character?.presetType
            )

            ttsMutex.withLock {
                val tts = ensureTtsReady() ?: return@withLock
                val targetLocale = Locale.forLanguageTag(processed.resolvedLanguageTag)
                val allDeviceVoices = runCatching {
                    tts.voices?.filter { it.locale != null }.orEmpty()
                }.getOrDefault(emptyList())
                val offlineVoices = allDeviceVoices.filter { !it.isNetworkConnectionRequired }

                if (processed.isHindi) {
                    val offlineHindi = offlineVoices.filter { it.locale.language.equals("hi", ignoreCase = true) }
                    val allHindi = allDeviceVoices.filter { it.locale.language.equals("hi", ignoreCase = true) }
                    val chosen = selectNativeHindiVoice(
                        hindiVoices = offlineHindi.ifEmpty { allHindi },
                        preferredVoiceName = voiceProfile.ttsVoiceName,
                        gender = effectiveGender
                    )
                    if (chosen != null) {
                        tts.voice = chosen
                    } else {
                        val res = tts.setLanguage(targetLocale)
                        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                            return@withLock
                        }
                    }
                    tts.setPitch(HindiTextProcessor.safeHindiPitch(voiceProfile.ttsPitch))
                    val rate = (HindiTextProcessor.safeHindiSpeechRate(voiceProfile.ttsSpeechRate) * playbackSpeed)
                        .coerceIn(0.65f, 1.85f)
                    tts.setSpeechRate(rate)
                } else {
                    val pool = offlineVoices.ifEmpty { allDeviceVoices }
                    val chosen = voiceProfile.ttsVoiceName?.takeIf { it.isNotBlank() }?.let { vn ->
                        pool.firstOrNull { it.name == vn }
                    } ?: pool.firstOrNull { it.locale.language.equals(targetLocale.language, ignoreCase = true) }
                    if (chosen != null) {
                        tts.voice = chosen
                    } else {
                        val res = tts.setLanguage(targetLocale)
                        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                            val usRes = tts.setLanguage(Locale.US)
                            if (usRes == TextToSpeech.LANG_MISSING_DATA || usRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                                tts.setLanguage(Locale.getDefault())
                            }
                        }
                    }
                    tts.setPitch(voiceProfile.ttsPitch.coerceIn(0.65f, 1.55f))
                    tts.setSpeechRate((voiceProfile.ttsSpeechRate * playbackSpeed).coerceIn(0.55f, 2.0f))
                }

                val params = Bundle().apply {
                    putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, if (masterMuted) 0f else 1.0f)
                }
                val uid = "live_${System.nanoTime()}"
                runCatching {
                    tts.speak(processed.spokenText, TextToSpeech.QUEUE_FLUSH, params, uid)
                }.onFailure { e ->
                    Log.w("AudioStudioEngine", "Live TTS speak failed: ${e.message}")
                }
            }
        }
    }

    fun stopLiveTts() {
        liveTtsJob?.cancel()
        liveTtsJob = null
        runCatching { ttsEngine?.stop() }
    }

    private fun selectNativeHindiVoice(
        hindiVoices: List<Voice>,
        preferredVoiceName: String?,
        gender: VoiceGender
    ): Voice? {
        if (hindiVoices.isEmpty()) return null
        // Honor user-selected voice ONLY if it is genuinely hi-IN
        if (!preferredVoiceName.isNullOrBlank()) {
            hindiVoices.firstOrNull { it.name == preferredVoiceName }?.let { return it }
        }
        val femaleHints = listOf("swara", "female", "-hia-", "-hic-", "-hif-", "wavenet-a", "wavenet-d")
        val maleHints = listOf("madhur", "male", "-hid-", "-hie-", "wavenet-b", "wavenet-c")
        val targetHints = if (gender == VoiceGender.FEMALE) femaleHints else maleHints
        return hindiVoices.firstOrNull { v ->
            val lower = v.name.lowercase()
            targetHints.any { hint -> lower.contains(hint) }
        } ?: hindiVoices.sortedByDescending { it.quality }.firstOrNull()
    }

    fun releaseTts() {
        pendingUtterances.values.forEach { it.complete(false) }
        pendingUtterances.clear()
        utteranceWordRanges.clear()
        utteranceStartNano.clear()
        runCatching {
            ttsEngine?.stop()
            ttsEngine?.shutdown()
        }
        ttsEngine = null
    }

    fun getMouthOpenAmount(
        project: StoryProject,
        characterName: String,
        currentTimeSec: Float
    ): Float {
        val settings: LipSyncSettings = project.lipSyncSettings
        if (!settings.enabled) return 0f

        // Strict active-speaker check: only the speaker whose dialogue clip is active moves their mouth
        val activeDialogue = project.timelineEvents.lastOrNull { ev ->
            ev.trackType == TrackType.DIALOGUE &&
                currentTimeSec >= ev.startTimeSec &&
                currentTimeSec <= ev.endTimeSec
        }
        if (activeDialogue != null) {
            if (!activeDialogue.characterName.equals(characterName, ignoreCase = true)) {
                return 0f
            }
            val asset = project.audioAssets.firstOrNull {
                it.fileName.equals(activeDialogue.audioFileName, ignoreCase = true)
            }
            if (asset != null && asset.amplitudeEnvelope.isNotEmpty()) {
                val localTime = (currentTimeSec - activeDialogue.startTimeSec) * asset.playbackSpeed + asset.trimStartSec
                return evaluateMouthOpenForAsset(asset, localTime, settings)
            }
        }

        // Unvoiced live-TTS fallback: if a speaker has an active SUBTITLE without a baked WAV yet,
        // animate ONLY that active speaker's mouth with a realistic syllabic cadence.
        val activeSubtitle = project.timelineEvents.lastOrNull { ev ->
            ev.trackType == TrackType.SUBTITLE &&
                !ev.subtitleText.isNullOrBlank() &&
                currentTimeSec >= ev.startTimeSec &&
                currentTimeSec <= ev.endTimeSec
        } ?: return 0f

        if (!activeSubtitle.characterName.equals(characterName, ignoreCase = true)) {
            return 0f
        }
        val localT = (currentTimeSec - activeSubtitle.startTimeSec).coerceAtLeast(0f)
        val remT = (activeSubtitle.endTimeSec - currentTimeSec).coerceAtLeast(0f)
        if (remT < 0.05f) return 0f
        val syll = (0.5 + 0.5 * sin(2.0 * PI * 4.3 * localT)).toFloat()
        val mod = (0.65 + 0.35 * cos(2.0 * PI * 1.9 * localT)).toFloat()
        return (syll * syll * mod * 0.72f * settings.sensitivity).coerceIn(0f, 1f)
    }

    fun getActiveWordTiming(
        project: StoryProject,
        currentTimeSec: Float
    ): WordTiming? {
        val activeDialogue = project.timelineEvents.lastOrNull { ev ->
            ev.trackType == TrackType.DIALOGUE &&
                currentTimeSec >= ev.startTimeSec &&
                currentTimeSec <= ev.endTimeSec
        } ?: return null
        val asset = project.audioAssets.firstOrNull {
            it.fileName.equals(activeDialogue.audioFileName, ignoreCase = true)
        } ?: return null
        val localTime = (currentTimeSec - activeDialogue.startTimeSec) * asset.playbackSpeed + asset.trimStartSec
        return findActiveWordTiming(asset, localTime)
    }

    /**
     * Mixes a time slice [startTimeSec, endTimeSec) into a mono 16-bit PCM buffer.
     * Used both by the low-latency real-time streaming playback loop and by offline MP4 AAC export.
     */
    suspend fun mixTimelineToPcm(
        project: StoryProject,
        startTimeSec: Float = 0f,
        endTimeSec: Float = project.totalDurationSec,
        includeMusic: Boolean = true,
        musicVolumeMultiplier: Float = 1f,
        skipDemoVoicePlaceholders: Boolean = false
    ): ShortArray = withContext(Dispatchers.IO) {
        val precomputedFootsteps = ProceduralSfxEngine.extractFootstepEvents(project, startTimeSec, endTimeSec)
        mixTimelineSliceSync(
            project = project,
            startTimeSec = startTimeSec,
            endTimeSec = endTimeSec,
            includeMusic = includeMusic,
            musicVolumeMultiplier = musicVolumeMultiplier,
            skipDemoVoicePlaceholders = skipDemoVoicePlaceholders,
            precomputedFootsteps = precomputedFootsteps
        )
    }

    private fun mixTimelineSliceSync(
        project: StoryProject,
        startTimeSec: Float,
        endTimeSec: Float,
        includeMusic: Boolean = true,
        musicVolumeMultiplier: Float = 1f,
        skipDemoVoicePlaceholders: Boolean = false,
        precomputedFootsteps: List<FootstepTrigger>? = null,
        precomputedDialogueWindows: AudioMasteringDsp.IndexedDialogueWindows? = null,
        precomputedSfxDuckWindows: AudioMasteringDsp.IndexedDialogueWindows? = null,
        respectPreviewMutes: Boolean = false
    ): ShortArray {
        val duration = (endTimeSec - startTimeSec).coerceAtLeast(0.02f)
        val totalFrames = (duration * MIX_SAMPLE_RATE).toInt().coerceAtLeast(1)
        val mixFloat = FloatArray(totalFrames)

        val muteVoiceNow = respectPreviewMutes && voiceMuted
        val muteSfxNow = respectPreviewMutes && sfxMuted
        val anySolo = project.audioAssets.any { it.solo }
        val handledUploadedSfxIds = mutableSetOf<String>()
        val audioEvents = project.timelineEvents.filter {
            (!muteVoiceNow && it.trackType == TrackType.DIALOGUE) ||
                (!muteSfxNow && it.trackType == TrackType.SFX) ||
                (includeMusic && it.trackType == TrackType.MUSIC)
        }

        for (ev in audioEvents) {
            if (ev.endTimeSec <= startTimeSec || ev.startTimeSec >= endTimeSec) continue
            val asset = project.audioAssets.firstOrNull {
                it.fileName.equals(ev.audioFileName, ignoreCase = true)
            } ?: continue
            if (asset.muted || (anySolo && !asset.solo)) continue
            if (skipDemoVoicePlaceholders && ev.trackType == TrackType.DIALOGUE && isDemoPlaceholderAsset(asset)) {
                continue
            }
            val file = File(asset.localFilePath)
            if (!file.exists()) continue

            val pcm = getOrDecodePcm(file)
            if (pcm.samples.isEmpty()) continue
            if (ev.trackType == TrackType.SFX) {
                handledUploadedSfxIds.add(ev.id)
            }

            val eventVol = ev.volume * asset.volume *
                (if (ev.trackType == TrackType.MUSIC) musicVolumeMultiplier else 1f)

            val trimStartSample = (asset.trimStartSec * pcm.sampleRate).toInt().coerceIn(0, pcm.samples.lastIndex)
            val trimEndSample = if (asset.trimEndSec > asset.trimStartSec && asset.trimEndSec <= pcm.durationSec) {
                (asset.trimEndSec * pcm.sampleRate).toInt().coerceIn(trimStartSample + 1, pcm.samples.size)
            } else {
                pcm.samples.size
            }
            val clipLenSamples = (trimEndSample - trimStartSample).coerceAtLeast(1)

            val overlapStart = maxOf(startTimeSec, ev.startTimeSec)
            val overlapEnd = minOf(endTimeSec, ev.endTimeSec)
            val destStartIdx = ((overlapStart - startTimeSec) * MIX_SAMPLE_RATE).toInt().coerceIn(0, totalFrames)
            val destEndIdx = ((overlapEnd - startTimeSec) * MIX_SAMPLE_RATE).toInt().coerceIn(destStartIdx, totalFrames)

            val speed = asset.playbackSpeed.coerceIn(0.5f, 2.0f)
            val evDur = ev.durationSec.coerceAtLeast(0.05f)

            for (dst in destStartIdx until destEndIdx) {
                val timelineT = startTimeSec + dst.toFloat() / MIX_SAMPLE_RATE
                val localT = timelineT - ev.startTimeSec
                val srcOffset = (localT * speed * pcm.sampleRate).toInt()
                val srcIdx = if (ev.trackType == TrackType.MUSIC) {
                    trimStartSample + (srcOffset % clipLenSamples)
                } else {
                    trimStartSample + srcOffset
                }
                if (srcIdx < trimStartSample || srcIdx >= trimEndSample) continue

                val fadeIn = if (asset.fadeInSec > 0.001f) (localT / asset.fadeInSec).coerceIn(0f, 1f) else 1f
                val fadeOut = if (asset.fadeOutSec > 0.001f) ((evDur - localT) / asset.fadeOutSec).coerceIn(0f, 1f) else 1f
                val sampleVal = (pcm.samples[srcIdx] / 32768f) * eventVol * fadeIn * fadeOut
                mixFloat[dst] += sampleVal
            }
        }

        // Mix automatic velocity-synced footsteps & procedural [SFX: ...] cues cleanly underneath dialogue
        if (!anySolo && !muteSfxNow) {
            if (precomputedFootsteps != null) {
                mixProceduralSliceWithFootsteps(
                    project = project,
                    mixFloat = mixFloat,
                    sampleRate = MIX_SAMPLE_RATE,
                    startTimeSec = startTimeSec,
                    endTimeSec = endTimeSec,
                    footsteps = precomputedFootsteps,
                    handledUploadedSfxEventIds = handledUploadedSfxIds,
                    precomputedDuckWindows = precomputedSfxDuckWindows
                )
            } else {
                ProceduralSfxEngine.mixProceduralSfxAndFootsteps(
                    project = project,
                    mixFloat = mixFloat,
                    sampleRate = MIX_SAMPLE_RATE,
                    startTimeSec = startTimeSec,
                    endTimeSec = endTimeSec,
                    handledUploadedSfxEventIds = handledUploadedSfxIds
                )
            }
        }

        // Layer loopable mood BGM with smooth Auto-Ducking (18% during dialogue, 60% in pauses)
        // plus subtle scene ambience (birds, fountain water, night crickets, etc.)
        val mixSettings = project.audioMixSettings
        if (includeMusic && !anySolo) {
            val indexedDialogueWindows = precomputedDialogueWindows ?: AudioMasteringDsp.indexDialogueWindows(
                project.timelineEvents
                    .filter { it.trackType == TrackType.DIALOGUE }
                    .map { it.startTimeSec to it.endTimeSec }
            )
            val rampSec = (mixSettings.duckRampMs / 1000f).coerceAtLeast(0.05f)
            val resolvedAmbience = AudioMasteringDsp.resolveAmbienceForEnvironment(
                configured = mixSettings.ambiencePreset,
                env = project.activeEnvironment
            )
            val hasBgm = mixSettings.bgmMood != com.example.model.BgmMoodPreset.NONE && mixSettings.bgmVolume > 0.001f
            val hasAmbience = resolvedAmbience != com.example.model.AmbiencePreset.OFF && mixSettings.ambienceVolume > 0.001f

            if (hasBgm || hasAmbience) {
                val bgmPauseGain = mixSettings.bgmVolume.coerceIn(0f, 1f)
                val bgmDuckedGain = mixSettings.duckedBgmGain.coerceIn(0f, bgmPauseGain)
                // Seed sequential cursor once per slice via O(log N) lookup -> O(1) amortized per sample
                val duckCursor = intArrayOf(indexedDialogueWindows.findWindowIndex(startTimeSec))
                for (dst in 0 until totalFrames) {
                    val timelineT = startTimeSec + dst.toFloat() / MIX_SAMPLE_RATE
                    val tDouble = timelineT.toDouble()
                    if (hasBgm) {
                        val duckGain = if (mixSettings.autoDuckingEnabled) {
                            AudioMasteringDsp.computeAutoDuckGainSequential(
                                timelineSec = timelineT,
                                indexedWindows = indexedDialogueWindows,
                                cursor = duckCursor,
                                pauseGain = bgmPauseGain,
                                duckedGain = bgmDuckedGain,
                                rampSec = rampSec
                            )
                        } else {
                            mixSettings.bgmVolume
                        }
                        mixFloat[dst] += AudioMasteringDsp.sampleBgmMood(mixSettings.bgmMood, tDouble) * duckGain * musicVolumeMultiplier
                    }
                    if (hasAmbience) {
                        val sampleIdx = (timelineT * MIX_SAMPLE_RATE).toInt()
                        mixFloat[dst] += AudioMasteringDsp.sampleAmbience(resolvedAmbience, tDouble, sampleIdx) * mixSettings.ambienceVolume
                    }
                }
            }
        }

        // Soft limiter to prevent digital clipping
        return ShortArray(totalFrames) { i ->
            val v = mixFloat[i]
            val limited = when {
                v > 0.92f -> 0.92f + (v - 0.92f) * 0.15f
                v < -0.92f -> -0.92f + (v + 0.92f) * 0.15f
                else -> v
            }.coerceIn(-0.99f, 0.99f)
            (limited * Short.MAX_VALUE).toInt().toShort()
        }
    }

    private fun mixProceduralSliceWithFootsteps(
        project: StoryProject,
        mixFloat: FloatArray,
        sampleRate: Int,
        startTimeSec: Float,
        endTimeSec: Float,
        footsteps: List<FootstepTrigger>,
        handledUploadedSfxEventIds: Set<String>,
        precomputedDuckWindows: AudioMasteringDsp.IndexedDialogueWindows? = null
    ) {
        val indexedDuckWindows = precomputedDuckWindows ?: AudioMasteringDsp.indexDialogueWindows(
            project.timelineEvents
                .filter { it.trackType == TrackType.DIALOGUE || it.trackType == TrackType.SUBTITLE }
                .map { it.startTimeSec to it.endTimeSec }
        )

        fun duckFactor(t: Float, isFootstep: Boolean): Float {
            val underDialogue = indexedDuckWindows.contains(t)
            return when {
                !underDialogue -> 1.0f
                isFootstep -> 0.42f
                else -> 0.56f
            }
        }

        fun stamp(samples: FloatArray, triggerTimeSec: Float, gain: Float, isFootstep: Boolean) {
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
                    mixFloat[dst] += samples[srcIdx] * gain * duckFactor(timelineT, isFootstep)
                }
            }
        }

        for (step in footsteps) {
            if (step.timeSec + 0.12f < startTimeSec) continue
            if (step.timeSec > endTimeSec) break
            val preset = if (step.isRunning) ProceduralSfxPreset.FOOTSTEP_RUN else ProceduralSfxPreset.FOOTSTEP_WALK
            stamp(ProceduralSfxEngine.synthesizePreset(preset, sampleRate), step.timeSec, step.volume, isFootstep = true)
        }

        val sfxEvents = project.timelineEvents.filter {
            it.trackType == TrackType.SFX && it.id !in handledUploadedSfxEventIds
        }
        for (ev in sfxEvents) {
            val preset = ProceduralSfxEngine.resolvePreset(ev.sfxPreset ?: ev.audioFileName ?: ev.label) ?: continue
            val buf = ProceduralSfxEngine.synthesizePreset(preset, sampleRate)
            val gain = (ev.volume * preset.defaultVolume).coerceIn(0.1f, 1.0f)
            stamp(buf, ev.startTimeSec, gain, isFootstep = false)
        }
    }

    /**
     * Real-time low-latency chunked AudioTrack streamer:
     * - Streams 100ms chunks (~17 KB each) so playback starts in <15ms with zero OOM on 1000-line scripts
     * - Honors playbackSpeed (0.25x..2.0x) and master mute dynamically
     * - Requests Android AudioFocus and cleans up AudioTrack safely on a single owning thread
     */
    fun startTimelineAudioPlayback(
        scope: CoroutineScope,
        project: StoryProject,
        startTimeSec: Float,
        playbackSpeed: Float = 1.0f,
        skipDemoVoicePlaceholders: Boolean = false
    ) {
        stopPlayback()
        currentPlaybackSpeed = playbackSpeed.coerceIn(0.25f, 2.0f)
        val gen = playbackGeneration.incrementAndGet()

        playbackJob = scope.launch(Dispatchers.IO) {
            val endSec = project.totalDurationSec.coerceAtLeast(startTimeSec + 0.2f)
            val minBuf = AudioTrack.getMinBufferSize(
                MIX_SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4096)

            val track = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(MIX_SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes((minBuf * 3).coerceAtLeast(16384))
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            }.getOrElse { e ->
                Log.e("AudioStudioEngine", "Failed to create AudioTrack: ${e.message}")
                return@launch
            }

            if (track.state != AudioTrack.STATE_INITIALIZED) {
                runCatching { track.release() }
                return@launch
            }

            requestMediaAudioFocus()
            synchronized(trackLock) {
                if (playbackGeneration.get() != gen) {
                    runCatching { track.release() }
                    abandonMediaAudioFocus()
                    return@launch
                }
                activeTrack = track
                runCatching { track.setVolume(if (masterMuted) 0f else 1f) }
                applyTrackSpeedSafely(track, currentPlaybackSpeed)
            }

            try {
                // Pre-index dialogue windows once per playback stream so 48 kHz ducking runs in O(1)
                val indexedDialogueWindows = AudioMasteringDsp.indexDialogueWindows(
                    project.timelineEvents
                        .filter { it.trackType == TrackType.DIALOGUE }
                        .map { it.startTimeSec to it.endTimeSec }
                )
                val indexedSfxDuckWindows = AudioMasteringDsp.indexDialogueWindows(
                    project.timelineEvents
                        .filter { it.trackType == TrackType.DIALOGUE || it.trackType == TrackType.SUBTITLE }
                        .map { it.startTimeSec to it.endTimeSec }
                )

                // Pre-extract footsteps in 2.5-second rolling windows without re-extracting empty windows
                val chunkSec = 0.10f
                val footstepWindowSec = 2.5f
                var footstepWindowEnd = Float.NEGATIVE_INFINITY
                var cachedFootsteps: List<FootstepTrigger> = emptyList()

                track.play()
                var cursor = startTimeSec
                while (isActive && playbackGeneration.get() == gen && cursor < endSec) {
                    val nextCursor = minOf(endSec, cursor + chunkSec)
                    if (cursor >= footstepWindowEnd) {
                        val winEnd = minOf(endSec, cursor + footstepWindowSec)
                        cachedFootsteps = ProceduralSfxEngine.extractFootstepEvents(project, cursor, winEnd)
                        footstepWindowEnd = winEnd
                    }

                    val chunk = mixTimelineSliceSync(
                        project = project,
                        startTimeSec = cursor,
                        endTimeSec = nextCursor,
                        includeMusic = true,
                        musicVolumeMultiplier = 1f,
                        skipDemoVoicePlaceholders = skipDemoVoicePlaceholders,
                        precomputedFootsteps = cachedFootsteps,
                        precomputedDialogueWindows = indexedDialogueWindows,
                        precomputedSfxDuckWindows = indexedSfxDuckWindows,
                        respectPreviewMutes = true
                    )

                    var off = 0
                    while (off < chunk.size && isActive && playbackGeneration.get() == gen) {
                        val written = track.write(chunk, off, chunk.size - off, AudioTrack.WRITE_BLOCKING)
                        if (written <= 0) break
                        off += written
                    }
                    cursor = nextCursor
                }

                // Drain hardware audio buffer cleanly before releasing if playback finished naturally
                if (isActive && playbackGeneration.get() == gen) {
                    val tailSilence = ShortArray(MIX_SAMPLE_RATE / 10)
                    runCatching { track.write(tailSilence, 0, tailSilence.size) }
                    delay(120L)
                }
            } catch (e: Exception) {
                Log.w("AudioStudioEngine", "Streaming playback interrupted: ${e.message}")
            } finally {
                synchronized(trackLock) {
                    if (activeTrack === track) {
                        activeTrack = null
                    }
                }
                runCatching {
                    if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                        track.pause()
                        track.flush()
                        track.stop()
                    }
                }
                runCatching { track.release() }
                if (playbackGeneration.get() == gen) {
                    abandonMediaAudioFocus()
                }
            }
        }
    }

    fun previewAudioAsset(scope: CoroutineScope, asset: AudioAsset) {
        stopPlayback()
        val gen = playbackGeneration.incrementAndGet()
        playbackJob = scope.launch(Dispatchers.IO) {
            val file = File(asset.localFilePath)
            if (!file.exists()) return@launch
            val pcm = getOrDecodePcm(file)
            if (pcm.samples.isEmpty()) return@launch
            val startIdx = (asset.trimStartSec * pcm.sampleRate).toInt().coerceIn(0, pcm.samples.size)
            val endIdx = if (asset.trimEndSec > asset.trimStartSec && asset.trimEndSec <= pcm.durationSec) {
                (asset.trimEndSec * pcm.sampleRate).toInt().coerceIn(startIdx, pcm.samples.size)
            } else {
                pcm.samples.size
            }
            val sliceLen = (endIdx - startIdx).coerceAtLeast(0)
            if (sliceLen == 0) return@launch
            val slice = ShortArray(sliceLen) { i ->
                (pcm.samples[startIdx + i] * asset.volume).toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort()
            }
            playPcmBuffer(slice, gen)
        }
    }

    fun stopPlayback() {
        playbackGeneration.incrementAndGet()
        stopLiveTts()
        playbackJob?.cancel()
        playbackJob = null
        // Pause & flush under lock; the owning playback coroutine releases AudioTrack safely in finally{}
        synchronized(trackLock) {
            activeTrack?.let { track ->
                runCatching {
                    if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                        track.pause()
                        track.flush()
                    }
                }
            }
        }
        abandonMediaAudioFocus()
    }

    private suspend fun playPcmBuffer(samples: ShortArray, gen: Long) {
        if (samples.isEmpty()) return
        val minBuf = AudioTrack.getMinBufferSize(
            MIX_SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(MIX_SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes((minBuf * 2).coerceAtLeast(8192))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrNull() ?: return

        if (track.state != AudioTrack.STATE_INITIALIZED) {
            runCatching { track.release() }
            return
        }

        requestMediaAudioFocus()
        synchronized(trackLock) {
            if (playbackGeneration.get() != gen) {
                runCatching { track.release() }
                abandonMediaAudioFocus()
                return
            }
            activeTrack = track
            runCatching { track.setVolume(if (masterMuted) 0f else 1f) }
        }

        try {
            track.play()
            var offset = 0
            val chunkSize = 2048
            while (offset < samples.size && playbackGeneration.get() == gen) {
                val count = min(chunkSize, samples.size - offset)
                val written = track.write(samples, offset, count, AudioTrack.WRITE_BLOCKING)
                if (written <= 0) break
                offset += written
            }
            // Write 180ms tail silence & wait briefly so short previews never chop off the final syllable
            if (playbackGeneration.get() == gen) {
                val tail = ShortArray((MIX_SAMPLE_RATE * 0.18f).toInt())
                runCatching { track.write(tail, 0, tail.size) }
                delay(180L)
            }
        } catch (e: Exception) {
            Log.w("AudioStudioEngine", "Preview playback error: ${e.message}")
        } finally {
            synchronized(trackLock) {
                if (activeTrack === track) {
                    activeTrack = null
                }
            }
            runCatching {
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    track.pause()
                    track.flush()
                    track.stop()
                }
            }
            runCatching { track.release() }
            if (playbackGeneration.get() == gen) {
                abandonMediaAudioFocus()
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun startVoiceRecording(
        scope: CoroutineScope,
        onLevel: (Float) -> Unit,
        onComplete: (Result<AudioAsset>) -> Unit
    ) {
        if (isRecordingFlag) return
        isRecordingFlag = true
        recordingJob = scope.launch(Dispatchers.IO) {
            val bufferSize = AudioRecord.getMinBufferSize(
                MIX_SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4096)

            val recorder = try {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    MIX_SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSize * 2
                )
            } catch (e: Exception) {
                isRecordingFlag = false
                withContext(Dispatchers.Main) { onComplete(Result.failure(e)) }
                return@launch
            }

            val pcmChunks = ByteArrayOutputStream()
            val readBuf = ShortArray(1024)
            try {
                recorder.startRecording()
                while (isRecordingFlag && isActive) {
                    val read = recorder.read(readBuf, 0, readBuf.size)
                    if (read > 0) {
                        var sumSq = 0.0
                        val bb = ByteBuffer.allocate(read * 2).order(ByteOrder.LITTLE_ENDIAN)
                        for (i in 0 until read) {
                            val s = readBuf[i]
                            bb.putShort(s)
                            val f = s / 32768.0
                            sumSq += f * f
                        }
                        pcmChunks.write(bb.array())
                        val rms = sqrt(sumSq / read).toFloat().coerceIn(0f, 1f)
                        withContext(Dispatchers.Main) { onLevel(rms) }
                    }
                }
                recorder.stop()
                recorder.release()

                val rawBytes = pcmChunks.toByteArray()
                val shortSamples = ShortArray(rawBytes.size / 2)
                ByteBuffer.wrap(rawBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(shortSamples)

                val fileName = "voice_${System.currentTimeMillis() % 100000}.wav"
                val dest = File(audioDir, fileName)
                writeWavFile(dest, shortSamples, MIX_SAMPLE_RATE)
                val asset = analyzeLocalAudioFile(dest, fileName, fileName.removeSuffix(".wav"), AudioCategory.VOICE)
                withContext(Dispatchers.Main) { onComplete(Result.success(asset)) }
            } catch (e: Exception) {
                try { recorder.release() } catch (_: Exception) {}
                isRecordingFlag = false
                withContext(Dispatchers.Main) { onComplete(Result.failure(e)) }
            }
        }
    }

    fun stopVoiceRecording() {
        isRecordingFlag = false
    }

    fun decodeFileToPcm(file: File): DecodedPcmAudio {
        // Fast path for standard 16-bit PCM WAV files
        if (file.name.lowercase().endsWith(".wav")) {
            readWavFile(file)?.let { return it }
        }
        // General path via Android MediaExtractor + MediaCodec (supports MP3, M4A, AAC, OGG, WAV)
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.absolutePath)
            var audioTrackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    format = f
                    break
                }
            }
            if (audioTrackIndex < 0 || format == null) {
                return DecodedPcmAudio(MIX_SAMPLE_RATE, ShortArray(0))
            }
            extractor.selectTrack(audioTrackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME)!!
            var srcSampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channelCount = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var pcmEncoding = if (format.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                format.getInteger(MediaFormat.KEY_PCM_ENCODING)
            } else {
                AudioFormat.ENCODING_PCM_16BIT
            }

            val codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val outBytes = ByteArrayOutputStream()
            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false

            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)!!
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000)
                when {
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && bufferInfo.size > 0) {
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            val chunk = ByteArray(bufferInfo.size)
                            outBuf.get(chunk)
                            outBytes.write(chunk)
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val of = codec.outputFormat
                        if (of.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            srcSampleRate = of.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (of.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channelCount = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                        if (of.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            pcmEncoding = of.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        }
                    }
                }
            }
            codec.stop()
            codec.release()

            val raw = outBytes.toByteArray()
            val interleaved = if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
                val floatCount = raw.size / 4
                val fb = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
                ShortArray(floatCount) {
                    (fb.get().coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
                }
            } else {
                ShortArray(raw.size / 2).also { arr ->
                    ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(arr)
                }
            }
            val mono = downmixToMono(interleaved, channelCount.coerceAtLeast(1))
            val resampled = resampleLinear(mono, srcSampleRate, MIX_SAMPLE_RATE)
            return DecodedPcmAudio(MIX_SAMPLE_RATE, resampled)
        } catch (e: Exception) {
            Log.w("AudioStudioEngine", "decodeFileToPcm failed for ${file.name}: ${e.message}")
            return DecodedPcmAudio(MIX_SAMPLE_RATE, ShortArray(0))
        } finally {
            try { extractor.release() } catch (_: Exception) {}
        }
    }

    private fun readWavFile(file: File): DecodedPcmAudio? {
        return try {
            val bytes = file.readBytes()
            if (bytes.size < 44) return null
            if (String(bytes, 0, 4) != "RIFF" || String(bytes, 8, 4) != "WAVE") return null
            val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

            var audioFormat = 1
            var channels = 1
            var sampleRate = 0
            var bitsPerSample = 16
            var dataOffset = -1
            var dataSize = 0

            // Properly walk RIFF chunks with 2-byte word alignment (handles JUNK/LIST/fact chunks & streaming headers)
            var pos = 12
            while (pos + 8 <= bytes.size) {
                val chunkId = String(bytes, pos, 4)
                val rawChunkSize = bb.getInt(pos + 4)
                val chunkDataStart = pos + 8
                when (chunkId) {
                    "fmt " -> {
                        if (chunkDataStart + 16 <= bytes.size) {
                            audioFormat = bb.getShort(chunkDataStart).toInt() and 0xFFFF
                            channels = (bb.getShort(chunkDataStart + 2).toInt() and 0xFFFF).coerceAtLeast(1)
                            sampleRate = bb.getInt(chunkDataStart + 4).coerceAtLeast(8000)
                            bitsPerSample = bb.getShort(chunkDataStart + 14).toInt() and 0xFFFF
                        }
                    }
                    "data" -> {
                        dataOffset = chunkDataStart
                        val remaining = (bytes.size - dataOffset).coerceAtLeast(0)
                        // Some Android TTS engines write 0 or 0xFFFFFFFF (-1) in data chunk size
                        dataSize = if (rawChunkSize <= 0 || rawChunkSize > remaining) remaining else rawChunkSize
                        break
                    }
                }
                val safeSize = if (rawChunkSize < 0) bytes.size else rawChunkSize
                val padded = safeSize + (safeSize and 1)
                if (chunkDataStart + padded <= pos) break
                pos = chunkDataStart + padded
            }

            if (dataOffset < 0 || dataSize <= 0 || sampleRate <= 0) return null

            val interleaved: ShortArray = when {
                (audioFormat == 1 || audioFormat == 65534) && bitsPerSample == 16 -> {
                    val count = dataSize / 2
                    ShortArray(count).also { arr ->
                        ByteBuffer.wrap(bytes, dataOffset, count * 2)
                            .order(ByteOrder.LITTLE_ENDIAN)
                            .asShortBuffer()
                            .get(arr)
                    }
                }
                (audioFormat == 1 || audioFormat == 65534) && bitsPerSample == 8 -> {
                    ShortArray(dataSize) { i ->
                        (((bytes[dataOffset + i].toInt() and 0xFF) - 128) shl 8).toShort()
                    }
                }
                (audioFormat == 1 || audioFormat == 65534) && bitsPerSample == 24 -> {
                    val count = dataSize / 3
                    ShortArray(count) { i ->
                        val off = dataOffset + i * 3
                        val b1 = bytes[off + 1].toInt() and 0xFF
                        val b2 = bytes[off + 2].toInt()
                        ((b2 shl 8) or b1).toShort()
                    }
                }
                audioFormat == 3 && bitsPerSample == 32 -> {
                    val count = dataSize / 4
                    val fb = ByteBuffer.wrap(bytes, dataOffset, count * 4)
                        .order(ByteOrder.LITTLE_ENDIAN)
                        .asFloatBuffer()
                    ShortArray(count) {
                        (fb.get().coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
                    }
                }
                else -> return null
            }

            if (interleaved.isEmpty()) return null
            val mono = downmixToMono(interleaved, channels)
            val resampled = resampleLinear(mono, sampleRate, MIX_SAMPLE_RATE)
            DecodedPcmAudio(MIX_SAMPLE_RATE, resampled)
        } catch (e: Exception) {
            Log.w("AudioStudioEngine", "readWavFile failed for ${file.name}: ${e.message}")
            null
        }
    }

    private fun downmixToMono(interleaved: ShortArray, channels: Int): ShortArray {
        if (channels <= 1) return interleaved
        val frames = interleaved.size / channels
        return ShortArray(frames) { i ->
            var sum = 0
            for (c in 0 until channels) sum += interleaved[i * channels + c].toInt()
            (sum / channels).toShort()
        }
    }

    private fun resampleLinear(input: ShortArray, srcRate: Int, dstRate: Int): ShortArray {
        if (srcRate == dstRate || input.isEmpty()) return input
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        val outLen = (input.size / ratio).toInt().coerceAtLeast(1)
        return ShortArray(outLen) { i ->
            val srcPos = i * ratio
            val i0 = srcPos.toInt().coerceIn(0, input.lastIndex)
            val i1 = (i0 + 1).coerceIn(0, input.lastIndex)
            val frac = srcPos - i0
            (input[i0] * (1.0 - frac) + input[i1] * frac).toInt().toShort()
        }
    }

    private fun computeWaveformPeaks(samples: ShortArray, buckets: Int): List<Float> {
        if (samples.isEmpty()) return List(buckets) { 0.05f }
        val step = (samples.size / buckets).coerceAtLeast(1)
        return List(buckets) { b ->
            val start = b * step
            val end = min(samples.size, start + step)
            var maxAbs = 0
            for (i in start until end) {
                val a = abs(samples[i].toInt())
                if (a > maxAbs) maxAbs = a
            }
            (maxAbs / 32768f).coerceIn(0.04f, 1f)
        }
    }

    private fun computeAmplitudeEnvelope(samples: ShortArray, sampleRate: Int, fps: Int): List<Float> {
        if (samples.isEmpty()) return emptyList()
        val window = (sampleRate / fps).coerceAtLeast(1)
        val frames = (samples.size + window - 1) / window
        return List(frames) { f ->
            val start = f * window
            val end = min(samples.size, start + window)
            var sumSq = 0.0
            for (i in start until end) {
                val n = samples[i] / 32768.0
                sumSq += n * n
            }
            val rms = sqrt(sumSq / (end - start).coerceAtLeast(1)).toFloat()
            (rms * 2.4f).coerceIn(0f, 1f)
        }
    }

    fun writeWavFile(file: File, samples: ShortArray, sampleRate: Int) {
        val dataSize = samples.size * 2
        val totalSize = 36 + dataSize
        RandomAccessFile(file, "rw").use { raf ->
            raf.setLength(0)
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            header.put("RIFF".toByteArray())
            header.putInt(totalSize)
            header.put("WAVE".toByteArray())
            header.put("fmt ".toByteArray())
            header.putInt(16) // PCM chunk size
            header.putShort(1) // PCM format
            header.putShort(1) // Mono
            header.putInt(sampleRate)
            header.putInt(sampleRate * 2)
            header.putShort(2) // Block align
            header.putShort(16) // Bits per sample
            header.put("data".toByteArray())
            header.putInt(dataSize)
            raf.write(header.array())

            val pcmBytes = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
            for (s in samples) pcmBytes.putShort(s)
            raf.write(pcmBytes.array())
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }
}
