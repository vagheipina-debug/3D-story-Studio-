package com.example.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.example.model.AudioAsset
import com.example.model.AudioCategory
import com.example.model.CharacterPresetType
import com.example.model.CharacterVoiceProfile
import com.example.model.LipSyncSettings
import com.example.model.StoryProject
import com.example.model.TimelineEvent
import com.example.model.TrackType
import com.example.model.VoiceGender
import com.example.model.WordTiming
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
        const val MIX_SAMPLE_RATE = 44100
        const val ENVELOPE_FPS = 30 // ~33.3 ms per RMS window for tight Hindi lip-sync
        const val SILENCE_THRESHOLD_DB = -45.0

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
    }

    private val audioDir: File by lazy {
        File(context.filesDir, "audio_assets").apply { mkdirs() }
    }

    private val pcmCache = ConcurrentHashMap<String, DecodedPcmAudio>()

    @Volatile
    private var activeTrack: AudioTrack? = null
    private var playbackJob: Job? = null
    private var recordingJob: Job? = null

    @Volatile
    private var isRecordingFlag = false

    private val ttsMutex = Mutex()
    @Volatile
    private var ttsEngine: TextToSpeech? = null
    private val pendingUtterances = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()
    private val utteranceWordRanges = ConcurrentHashMap<String, CopyOnWriteArrayList<CapturedWordBoundary>>()
    private val utteranceStartNano = ConcurrentHashMap<String, Long>()

    fun getAudioDirectory(): File = audioDir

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
            if (trimmedSamples.size != rawDecoded.samples.size && file.name.lowercase().endsWith(".wav")) {
                writeWavFile(file, trimmedSamples, rawDecoded.sampleRate)
            }
            DecodedPcmAudio(rawDecoded.sampleRate, trimmedSamples)
        } else {
            rawDecoded
        }

        pcmCache[file.absolutePath] = decoded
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
        ttsEngine = created
        return created
    }

    /**
     * Lists installed offline voices on the device (excludes voices requiring network connection).
     */
    suspend fun listOfflineTtsVoices(): List<OfflineTtsVoiceInfo> = ttsMutex.withLock {
        val tts = ensureTtsReady() ?: return@withLock defaultFallbackLocales()
        val rawVoices = runCatching { tts.voices }.getOrNull().orEmpty()
        val offline = rawVoices
            .filter { !it.isNetworkConnectionRequired && it.locale != null }
            .sortedWith(compareBy<android.speech.tts.Voice> { it.locale.language }.thenBy { it.name })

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
        val processed = HindiTextProcessor.preprocessForTts(
            rawText = dialogueText,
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

        ttsMutex.withLock {
            runCatching {
                val tts = ensureTtsReady()
                    ?: error("Built-in Android Text-to-Speech engine is unavailable on this device. Install an offline TTS voice in Android Settings or upload an MP3/WAV file.")

                val targetLocale = Locale.forLanguageTag(processed.resolvedLanguageTag)
                val allOfflineVoices = runCatching {
                    tts.voices?.filter { !it.isNetworkConnectionRequired && it.locale != null }.orEmpty()
                }.getOrDefault(emptyList())

                val resolvedVoiceTag: String
                if (processed.isHindi) {
                    // STRICT NATIVE HINDI RULE: Only allow hi-IN voices; NEVER fall back to en-IN or en-US.
                    val nativeHindiVoices = allOfflineVoices.filter { v ->
                        v.locale.language.equals("hi", ignoreCase = true)
                    }
                    val chosenHindiVoice = selectNativeHindiVoice(
                        hindiVoices = nativeHindiVoices,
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
                                "Native Hindi (hi-IN) offline TTS voice data is not installed on this device. " +
                                    "Please install Hindi (India) voice data in Android Settings → Text-to-Speech, or upload a Hindi MP3/WAV recording."
                            )
                        }
                        resolvedVoiceTag = HindiTextProcessor.neuralHindiVoiceLabel(effectiveGender)
                    }

                    // Safe Hindi rate & pitch defaults: default 1.0x (+0% / +0Hz), clamped to ±12% pitch / ±10% rate
                    tts.setPitch(HindiTextProcessor.safeHindiPitch(voiceProfile.ttsPitch))
                    tts.setSpeechRate(HindiTextProcessor.safeHindiSpeechRate(voiceProfile.ttsSpeechRate))
                } else {
                    val chosenVoice = if (!voiceProfile.ttsVoiceName.isNullOrBlank()) {
                        allOfflineVoices.firstOrNull { it.name == voiceProfile.ttsVoiceName }
                    } else null

                    if (chosenVoice != null) {
                        tts.voice = chosenVoice
                        resolvedVoiceTag = chosenVoice.name
                    } else {
                        val langRes = tts.setLanguage(targetLocale)
                        if (langRes == TextToSpeech.LANG_MISSING_DATA || langRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                            tts.setLanguage(Locale.US)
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
                val utteranceId = "tts_${UUID.randomUUID()}"
                val doneDeferred = CompletableDeferred<Boolean>()
                val rangeList = CopyOnWriteArrayList<CapturedWordBoundary>()
                pendingUtterances[utteranceId] = doneDeferred
                utteranceWordRanges[utteranceId] = rangeList
                utteranceStartNano[utteranceId] = System.nanoTime()

                val params = Bundle().apply {
                    putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, utteranceId)
                }
                val queueStatus = tts.synthesizeToFile(processed.spokenText, params, outFile, utteranceId)
                if (queueStatus != TextToSpeech.SUCCESS) {
                    pendingUtterances.remove(utteranceId)
                    utteranceWordRanges.remove(utteranceId)
                    utteranceStartNano.remove(utteranceId)
                    error("Offline TTS could not queue speech synthesis. Verify the voice pack is installed or upload an MP3/WAV file.")
                }

                val finished = withTimeoutOrNull(20_000L) { doneDeferred.await() }
                pendingUtterances.remove(utteranceId)
                val capturedRanges = utteranceWordRanges.remove(utteranceId)?.toList().orEmpty()
                utteranceStartNano.remove(utteranceId)

                if (finished != true || !outFile.exists() || outFile.length() <= 44L) {
                    runCatching { if (outFile.exists()) outFile.delete() }
                    error("Offline TTS synthesis failed or produced empty audio. Ensure the offline voice pack is installed on your device.")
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
        } ?: return 0f

        if (!activeDialogue.characterName.equals(characterName, ignoreCase = true)) {
            return 0f
        }

        val asset = project.audioAssets.firstOrNull {
            it.fileName.equals(activeDialogue.audioFileName, ignoreCase = true)
        } ?: return 0f

        val localTime = (currentTimeSec - activeDialogue.startTimeSec) * asset.playbackSpeed + asset.trimStartSec
        return evaluateMouthOpenForAsset(asset, localTime, settings)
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
     * Mixes the complete timeline (or a slice starting at [startTimeSec]) into a single mono 16-bit PCM buffer.
     * Used both for synchronized preview playback and for AAC muxing during MP4 video export.
     */
    suspend fun mixTimelineToPcm(
        project: StoryProject,
        startTimeSec: Float = 0f,
        endTimeSec: Float = project.totalDurationSec,
        includeMusic: Boolean = true,
        musicVolumeMultiplier: Float = 1f
    ): ShortArray = withContext(Dispatchers.IO) {
        val duration = (endTimeSec - startTimeSec).coerceAtLeast(0.2f)
        val totalFrames = (duration * MIX_SAMPLE_RATE).toInt()
        val mixFloat = FloatArray(totalFrames)

        val anySolo = project.audioAssets.any { it.solo }
        val handledUploadedSfxIds = mutableSetOf<String>()
        val audioEvents = project.timelineEvents.filter {
            it.trackType == TrackType.DIALOGUE ||
                it.trackType == TrackType.SFX ||
                (includeMusic && it.trackType == TrackType.MUSIC)
        }

        for (ev in audioEvents) {
            if (ev.endTimeSec <= startTimeSec || ev.startTimeSec >= endTimeSec) continue
            val asset = project.audioAssets.firstOrNull {
                it.fileName.equals(ev.audioFileName, ignoreCase = true)
            } ?: continue
            if (asset.muted || (anySolo && !asset.solo)) continue
            val file = File(asset.localFilePath)
            if (!file.exists()) continue

            val pcm = pcmCache[file.absolutePath] ?: decodeFileToPcm(file).also {
                pcmCache[file.absolutePath] = it
            }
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
        if (!anySolo) {
            ProceduralSfxEngine.mixProceduralSfxAndFootsteps(
                project = project,
                mixFloat = mixFloat,
                sampleRate = MIX_SAMPLE_RATE,
                startTimeSec = startTimeSec,
                endTimeSec = endTimeSec,
                handledUploadedSfxEventIds = handledUploadedSfxIds
            )
        }

        // Soft limiter to prevent digital clipping
        ShortArray(totalFrames) { i ->
            val v = mixFloat[i]
            val limited = when {
                v > 0.92f -> 0.92f + (v - 0.92f) * 0.15f
                v < -0.92f -> -0.92f + (v + 0.92f) * 0.15f
                else -> v
            }.coerceIn(-0.99f, 0.99f)
            (limited * Short.MAX_VALUE).toInt().toShort()
        }
    }

    fun startTimelineAudioPlayback(
        scope: CoroutineScope,
        project: StoryProject,
        startTimeSec: Float
    ) {
        stopPlayback()
        playbackJob = scope.launch(Dispatchers.IO) {
            val mixed = mixTimelineToPcm(project, startTimeSec = startTimeSec, endTimeSec = project.totalDurationSec)
            playPcmBuffer(mixed)
        }
    }

    fun previewAudioAsset(scope: CoroutineScope, asset: AudioAsset) {
        stopPlayback()
        playbackJob = scope.launch(Dispatchers.IO) {
            val file = File(asset.localFilePath)
            if (!file.exists()) return@launch
            val pcm = pcmCache[file.absolutePath] ?: decodeFileToPcm(file).also {
                pcmCache[file.absolutePath] = it
            }
            val startIdx = (asset.trimStartSec * pcm.sampleRate).toInt().coerceIn(0, pcm.samples.size)
            val endIdx = if (asset.trimEndSec > asset.trimStartSec && asset.trimEndSec <= pcm.durationSec) {
                (asset.trimEndSec * pcm.sampleRate).toInt().coerceIn(startIdx, pcm.samples.size)
            } else {
                pcm.samples.size
            }
            val slice = ShortArray((endIdx - startIdx).coerceAtLeast(0)) { i ->
                (pcm.samples[startIdx + i] * asset.volume).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
            playPcmBuffer(slice)
        }
    }

    fun stopPlayback() {
        playbackJob?.cancel()
        playbackJob = null
        try {
            activeTrack?.let { track ->
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    track.pause()
                    track.flush()
                    track.stop()
                }
                track.release()
            }
        } catch (_: Exception) {
        }
        activeTrack = null
    }

    private fun playPcmBuffer(samples: ShortArray) {
        if (samples.isEmpty()) return
        val minBuf = AudioTrack.getMinBufferSize(
            MIX_SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val track = AudioTrack.Builder()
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
            .setBufferSizeInBytes(minBuf * 2)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        activeTrack = track
        try {
            track.play()
            var offset = 0
            val chunkSize = 2048
            while (offset < samples.size && activeTrack === track) {
                val count = min(chunkSize, samples.size - offset)
                val written = track.write(samples, offset, count)
                if (written <= 0) break
                offset += written
            }
        } catch (_: Exception) {
        } finally {
            try {
                if (activeTrack === track) {
                    track.stop()
                    track.release()
                    activeTrack = null
                }
            } catch (_: Exception) {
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
                    }
                }
            }
            codec.stop()
            codec.release()

            val raw = outBytes.toByteArray()
            val interleaved = ShortArray(raw.size / 2)
            ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(interleaved)
            val mono = downmixToMono(interleaved, channelCount.coerceAtLeast(1))
            val resampled = resampleLinear(mono, srcSampleRate, MIX_SAMPLE_RATE)
            return DecodedPcmAudio(MIX_SAMPLE_RATE, resampled)
        } catch (_: Exception) {
            return DecodedPcmAudio(MIX_SAMPLE_RATE, ShortArray(0))
        } finally {
            try { extractor.release() } catch (_: Exception) {}
        }
    }

    private fun readWavFile(file: File): DecodedPcmAudio? {
        return try {
            val bytes = file.readBytes()
            if (bytes.size < 44) return null
            val header = String(bytes, 0, 4)
            if (header != "RIFF") return null
            val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val channels = bb.getShort(22).toInt().coerceAtLeast(1)
            val sampleRate = bb.getInt(24).coerceAtLeast(8000)
            val bitsPerSample = bb.getShort(34).toInt()
            if (bitsPerSample != 16) return null

            // Locate "data" chunk
            var pos = 12
            var dataOffset = 44
            var dataSize = bytes.size - 44
            while (pos + 8 <= bytes.size) {
                val chunkId = String(bytes, pos, 4)
                val chunkSize = bb.getInt(pos + 4)
                if (chunkId == "data") {
                    dataOffset = pos + 8
                    dataSize = min(chunkSize, bytes.size - dataOffset)
                    break
                }
                pos += 8 + chunkSize.coerceAtLeast(0)
            }
            val sampleCount = dataSize / 2
            val interleaved = ShortArray(sampleCount)
            ByteBuffer.wrap(bytes, dataOffset, sampleCount * 2)
                .order(ByteOrder.LITTLE_ENDIAN)
                .asShortBuffer()
                .get(interleaved)
            val mono = downmixToMono(interleaved, channels)
            val resampled = resampleLinear(mono, sampleRate, MIX_SAMPLE_RATE)
            DecodedPcmAudio(MIX_SAMPLE_RATE, resampled)
        } catch (_: Exception) {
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
