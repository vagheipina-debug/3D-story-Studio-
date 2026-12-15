package com.example.audio

import android.util.Log
import com.example.model.VoiceActingStyle
import com.example.model.VoiceCastCatalog
import com.example.model.VoiceGender
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class GeminiSynthesizedAudio(
    val pcm16Samples: ShortArray,
    val sampleRate: Int,
    val voiceName: String,
    val actingPrompt: String
)

/**
 * Primary acting-enabled Gemini TTS service powered by Firebase AI Logic
 * (no API key required — authenticated via Firebase App Check).
 *
 * Uses `gemini-3.1-flash-tts-preview` with `responseModalities = [AUDIO]`
 * and returns 16-bit mono PCM audio ready for 48 kHz anti-metallic mastering.
 * Gracefully throws on offline/rate-limit errors so AudioStudioEngine falls
 * back automatically to offline device TTS.
 */
object GeminiTtsService {
    private const val TAG = "GeminiTtsService"
    private const val TTS_MODEL_NAME = "gemini-3.1-flash-tts-preview"
    private const val TTS_TIMEOUT_MS = 22_000L
    private const val DEFAULT_GEMINI_PCM_RATE = 24000

    suspend fun synthesizeLine(
        rawDialogueText: String,
        characterName: String,
        gender: VoiceGender,
        defaultStyle: VoiceActingStyle,
        globalLanguageTag: String?,
        sceneContext: String? = null
    ): Result<GeminiSynthesizedAudio> {
        val direction = VoiceActingDirector.inferActingDirection(
            rawDialogue = rawDialogueText,
            defaultStyle = defaultStyle,
            sceneContext = sceneContext,
            globalLanguageTag = globalLanguageTag
        )
        if (direction.geminiText.isBlank()) {
            return Result.failure(IllegalArgumentException("Dialogue text is empty."))
        }

        val voiceName = VoiceCastCatalog.geminiVoiceFor(characterName, gender)
        val prompt = VoiceActingDirector.buildGeminiSpeechPrompt(characterName, direction)

        return try {
            val response = withTimeout(TTS_TIMEOUT_MS) {
                val model = Firebase.ai.generativeModel(
                    modelName = TTS_MODEL_NAME,
                    generationConfig = generationConfig {
                        responseModalities = listOf(ResponseModality.AUDIO)
                    }
                )
                model.generateContent(prompt)
            }

            val audioPart = response.candidates
                .firstOrNull()
                ?.content
                ?.parts
                ?.filterIsInstance<InlineDataPart>()
                ?.firstOrNull { it.mimeType.startsWith("audio/") }
                ?: return Result.failure(IllegalStateException("Gemini TTS returned no audio payload."))

            val rawBytes = audioPart.inlineData
            val sampleRate = parseSampleRateFromMime(audioPart.mimeType) ?: DEFAULT_GEMINI_PCM_RATE
            val samples = decodeAudioBytesToPcm16(rawBytes, audioPart.mimeType)
            if (samples.isEmpty()) {
                return Result.failure(IllegalStateException("Gemini TTS returned empty PCM audio."))
            }

            Result.success(
                GeminiSynthesizedAudio(
                    pcm16Samples = samples,
                    sampleRate = sampleRate,
                    voiceName = voiceName,
                    actingPrompt = direction.actingPrompt
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.w(TAG, "Gemini TTS timed out after ${TTS_TIMEOUT_MS}ms; falling back to offline TTS.", e)
            Result.failure(e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Gemini TTS failed (${e.message}); falling back to offline TTS.", e)
            Result.failure(e)
        }
    }

    private fun parseSampleRateFromMime(mimeType: String): Int? {
        val match = Regex("""rate=(\d{4,6})""", RegexOption.IGNORE_CASE).find(mimeType)
        return match?.groupValues?.getOrNull(1)?.toIntOrNull()
    }

    private fun decodeAudioBytesToPcm16(bytes: ByteArray, mimeType: String): ShortArray {
        if (bytes.isEmpty()) return ShortArray(0)
        // If WAV container header is present, skip the 44-byte RIFF header
        val offset = if (
            bytes.size > 44 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte()
        ) 44 else 0

        val pcmByteCount = bytes.size - offset
        if (pcmByteCount < 2) return ShortArray(0)
        val sampleCount = pcmByteCount / 2
        val out = ShortArray(sampleCount)
        ByteBuffer.wrap(bytes, offset, sampleCount * 2)
            .order(ByteOrder.LITTLE_ENDIAN)
            .asShortBuffer()
            .get(out)
        return out
    }
}
