package com.example.export

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.ForegroundColorSpan
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.audio.AudioStudioEngine
import com.example.engine3d.SceneEvaluator
import com.example.engine3d.StudioGLRenderer
import com.example.model.ExportSettings
import com.example.model.PreviewQuality
import com.example.model.StoryProject
import com.example.model.SubtitleAlignment
import com.example.model.SubtitleFontChoice
import com.example.model.SubtitleStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

data class ExportProgress(
    val fraction: Float,
    val stage: String,
    val renderedFrames: Int = 0,
    val totalFrames: Int = 0
)

enum class ExportFailureKind {
    INSUFFICIENT_STORAGE,
    CODEC_UNSUPPORTED,
    CANCELLED,
    GENERAL
}

class ExportFailureException(
    val kind: ExportFailureKind,
    override val message: String,
    val requiredMb: Long = 0L,
    cause: Throwable? = null
) : Exception(message, cause)

data class ExportResultInfo(
    val outputFile: File,
    val width: Int,
    val height: Int,
    val fps: Int,
    val durationSec: Float,
    val fileSizeBytes: Long
)

/**
 * Real offline MP4 Video + Mixed Audio Exporter.
 * Renders deterministic 3D frames via EGL14 offscreen OpenGL ES 2.0, burns multi-language
 * subtitles via Android Canvas, encodes H.264/HEVC video + AAC mixed audio via MediaCodec,
 * and muxes into a standard .mp4 container via MediaMuxer.
 */
class VideoExporter(
    private val context: Context,
    private val audioEngine: AudioStudioEngine
) {

    companion object {
        fun checkDeviceSupports(width: Int, height: Int, fps: Int): Pair<Boolean, String> {
            return try {
                val codecs = android.media.MediaCodecList(android.media.MediaCodecList.REGULAR_CODECS).codecInfos
                for (mime in listOf(MediaFormat.MIMETYPE_VIDEO_AVC, MediaFormat.MIMETYPE_VIDEO_HEVC)) {
                    for (info in codecs) {
                        if (!info.isEncoder) continue
                        if (!info.supportedTypes.any { it.equals(mime, ignoreCase = true) }) continue
                        val vc = info.getCapabilitiesForType(mime).videoCapabilities ?: continue
                        if (vc.areSizeAndRateSupported(width, height, fps.toDouble())) {
                            val label = if (mime == MediaFormat.MIMETYPE_VIDEO_HEVC) "H.265/HEVC" else "H.264/AVC"
                            return true to "Supported via $label"
                        }
                    }
                }
                false to "Device encoder may cap below ${width}×${height} @ ${fps}fps"
            } catch (_: Exception) {
                true to "Hardware encoder check unavailable"
            }
        }
    }

    suspend fun exportToMp4(
        project: StoryProject,
        settings: ExportSettings,
        onProgress: (ExportProgress) -> Unit
    ): Result<ExportResultInfo> = withContext(Dispatchers.IO) {
        val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
        val safeName = settings.outputFileName
            .replace(Regex("[^a-zA-Z0-9_-]"), "_")
            .ifBlank { "story_reel" }
        val outFile = File(exportsDir, "${safeName}_${settings.resolution.qualityTier.shortBadge}_${System.currentTimeMillis() % 10000}.mp4")

        runCatching {
            val width = settings.resolution.width
            val height = settings.resolution.height
            val fps = settings.fps.coerceIn(24, 60)
            val durationSec = project.totalDurationSec.coerceIn(1f, 1200f)
            val totalFrames = (durationSec * fps).toInt().coerceAtLeast(1)

            // Pre-flight free storage check (estimated size * 2 safety buffer, minimum 25 MB)
            val estimatedBytes = (((settings.videoBitrateMbps * 1_000_000f + settings.audioBitrateKbps * 1000f) / 8f) * durationSec).toLong()
            val requiredBytes = (estimatedBytes * 2L).coerceAtLeast(25L * 1024L * 1024L)
            val availableBytes = runCatching {
                android.os.StatFs(exportsDir.absolutePath).availableBytes
            }.getOrDefault(Long.MAX_VALUE)
            if (availableBytes < requiredBytes) {
                val reqMb = (requiredBytes / (1024L * 1024L)).coerceAtLeast(25L)
                throw ExportFailureException(
                    kind = ExportFailureKind.INSUFFICIENT_STORAGE,
                    message = "Free up at least ${reqMb} MB of storage before exporting ${width}×${height} video.",
                    requiredMb = reqMb
                )
            }

            onProgress(ExportProgress(0.02f, "Preparing video & audio encoders…", 0, totalFrames))

            // Configure Video Encoder (try H.264 first, automatically fall back to H.265/HEVC for 2K/4K if needed)
            val bitrateBps = (settings.videoBitrateMbps * 1_000_000f).toInt().coerceIn(1_500_000, 45_000_000)
            val videoEncoder = createConfiguredVideoEncoder(width, height, fps, bitrateBps)
            val encoderInputSurface = videoEncoder.createInputSurface()
            videoEncoder.start()

            // Configure Audio Encoder (AAC)
            val audioFormat = MediaFormat.createAudioFormat(
                MediaFormat.MIMETYPE_AUDIO_AAC,
                AudioStudioEngine.MIX_SAMPLE_RATE,
                1
            ).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, settings.audioBitrateKbps * 1000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
            }
            val audioEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            audioEncoder.configure(audioFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            audioEncoder.start()

            val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var videoTrackIndex = -1
            var audioTrackIndex = -1
            var muxerStarted = false

            // Set up EGL14 offscreen Pbuffer for OpenGL ES 2.0 rendering
            val egl = OffscreenEglContext(width, height)
            val renderer = StudioGLRenderer(turntableMode = false)

            val subtitleTypeface = loadSubtitleTypeface(project.subtitleStyle.font)
            val readBuffer = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.nativeOrder())
            val frameBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val flippedRow = IntArray(width)
            val pixels = IntArray(width * height)

            val encodedVideoPackets = mutableListOf<EncodedPacket>()
            val encodedAudioPackets = mutableListOf<EncodedPacket>()
            var resolvedVideoFormat: MediaFormat? = null
            var resolvedAudioFormat: MediaFormat? = null

            try {
                egl.makeCurrent()
                renderer.initGLResources()
                renderer.resize(width, height)

                val vBufInfo = MediaCodec.BufferInfo()
                for (frameIdx in 0 until totalFrames) {
                    coroutineContext.ensureActive()
                    val t = frameIdx.toFloat() / fps.toFloat()
                    val eval = SceneEvaluator.evaluate(
                        project = project,
                        timeSec = t,
                        audioEngine = audioEngine,
                        selectedCharacterId = null,
                        showGrid = false,
                        manualCameraOverride = false,
                        overrideQuality = PreviewQuality.HIGH
                    )
                    renderer.renderSceneFrame(eval)
                    GLES20.glFinish()

                    readBuffer.position(0)
                    GLES20.glReadPixels(0, 0, width, height, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, readBuffer)
                    readBuffer.position(0)
                    frameBitmap.copyPixelsFromBuffer(readBuffer)
                    // Flip vertically because OpenGL origin is bottom-left
                    flipBitmapVerticallyInPlace(frameBitmap, pixels, flippedRow)

                    if (eval.speedLinesIntensity > 0.01f) {
                        drawSpeedLinesOnBitmap(frameBitmap, eval.speedLinesIntensity, eval.timeSec)
                    }

                    if (settings.burnSubtitles && project.subtitleStyle.visible && !eval.activeSubtitle.isNullOrBlank()) {
                        drawSubtitleOnBitmap(
                            bitmap = frameBitmap,
                            text = eval.activeSubtitle,
                            style = project.subtitleStyle,
                            typeface = subtitleTypeface,
                            activeWordStart = eval.activeWordStart,
                            activeWordEnd = eval.activeWordEnd
                        )
                    }

                    val canvas = encoderInputSurface.lockCanvas(null)
                    try {
                        canvas.drawBitmap(frameBitmap, 0f, 0f, null)
                    } finally {
                        encoderInputSurface.unlockCanvasAndPost(canvas)
                    }

                    drainEncoderToList(videoEncoder, vBufInfo, false, encodedVideoPackets) { fmt ->
                        resolvedVideoFormat = fmt
                    }

                    if (frameIdx % 3 == 0 || frameIdx == totalFrames - 1) {
                        val frac = 0.06f + 0.76f * ((frameIdx + 1).toFloat() / totalFrames)
                        onProgress(
                            ExportProgress(
                                fraction = frac,
                                stage = "Rendering 3D frames (${frameIdx + 1}/$totalFrames)…",
                                renderedFrames = frameIdx + 1,
                                totalFrames = totalFrames
                            )
                        )
                    }
                }

                videoEncoder.signalEndOfInputStream()
                drainEncoderToList(videoEncoder, vBufInfo, true, encodedVideoPackets) { fmt ->
                    resolvedVideoFormat = fmt
                }

                // Encode Mixed Audio track to AAC in 5-second chunks so long scripts never OOM
                onProgress(ExportProgress(0.85f, "Encoding synchronized AAC audio…", totalFrames, totalFrames))
                val aBufInfo = MediaCodec.BufferInfo()
                val chunkSamples = 1024
                val sliceDurationSec = 5.0f
                var globalSampleOffset = 0L
                var sliceStartSec = 0f

                while (sliceStartSec < durationSec) {
                    coroutineContext.ensureActive()
                    val sliceEndSec = minOf(durationSec, sliceStartSec + sliceDurationSec)
                    val slicePcm = audioEngine.mixTimelineToPcm(
                        project = project,
                        startTimeSec = sliceStartSec,
                        endTimeSec = sliceEndSec,
                        includeMusic = settings.includeMusic,
                        musicVolumeMultiplier = settings.musicVolume
                    )
                    var localOffset = 0
                    while (localOffset < slicePcm.size) {
                        coroutineContext.ensureActive()
                        val inIdx = audioEncoder.dequeueInputBuffer(10_000)
                        if (inIdx >= 0) {
                            val inBuf = audioEncoder.getInputBuffer(inIdx)!!
                            inBuf.clear()
                            val remaining = slicePcm.size - localOffset
                            val count = min(chunkSamples, min(remaining, inBuf.remaining() / 2))
                            val ptsUs = (globalSampleOffset * 1_000_000L) / AudioStudioEngine.MIX_SAMPLE_RATE
                            val shortOrder = inBuf.order(ByteOrder.LITTLE_ENDIAN)
                            for (i in 0 until count) {
                                shortOrder.putShort(slicePcm[localOffset + i])
                            }
                            audioEncoder.queueInputBuffer(inIdx, 0, count * 2, ptsUs, 0)
                            localOffset += count
                            globalSampleOffset += count.toLong()
                        }
                        drainEncoderToList(audioEncoder, aBufInfo, false, encodedAudioPackets) { fmt ->
                            resolvedAudioFormat = fmt
                        }
                    }
                    sliceStartSec = sliceEndSec
                }

                // Signal end of AAC audio stream
                var eosQueued = false
                while (!eosQueued) {
                    coroutineContext.ensureActive()
                    val inIdx = audioEncoder.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val ptsUs = (globalSampleOffset * 1_000_000L) / AudioStudioEngine.MIX_SAMPLE_RATE
                        audioEncoder.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        eosQueued = true
                    }
                    drainEncoderToList(audioEncoder, aBufInfo, false, encodedAudioPackets) { fmt ->
                        resolvedAudioFormat = fmt
                    }
                }
                drainEncoderToList(audioEncoder, aBufInfo, true, encodedAudioPackets) { fmt ->
                    resolvedAudioFormat = fmt
                }

                // Mux Video + Audio into MP4
                onProgress(ExportProgress(0.94f, "Muxing MP4 video & audio…", totalFrames, totalFrames))
                val vf = resolvedVideoFormat ?: error("Video encoder did not produce output format on this device.")
                videoTrackIndex = muxer.addTrack(vf)
                val af = resolvedAudioFormat
                if (af != null && encodedAudioPackets.isNotEmpty()) {
                    audioTrackIndex = muxer.addTrack(af)
                }
                muxer.start()
                muxerStarted = true

                // Write video samples with deterministic pacing (frameIdx * 1_000_000 / fps)
                val frameDurationUs = 1_000_000L / fps
                var writtenVideoIndex = 0L
                for (pkt in encodedVideoPackets) {
                    val info = MediaCodec.BufferInfo().apply {
                        offset = 0
                        size = pkt.bytes.size
                        flags = pkt.flags
                        presentationTimeUs = writtenVideoIndex * frameDurationUs
                    }
                    muxer.writeSampleData(videoTrackIndex, ByteBuffer.wrap(pkt.bytes), info)
                    writtenVideoIndex++
                }
                if (audioTrackIndex >= 0) {
                    var lastAudioPts = -1L
                    for (pkt in encodedAudioPackets) {
                        val pts = if (pkt.ptsUs <= lastAudioPts) lastAudioPts + 1 else pkt.ptsUs
                        lastAudioPts = pts
                        val info = MediaCodec.BufferInfo().apply {
                            offset = 0
                            size = pkt.bytes.size
                            flags = pkt.flags
                            presentationTimeUs = pts
                        }
                        muxer.writeSampleData(audioTrackIndex, ByteBuffer.wrap(pkt.bytes), info)
                    }
                }

                onProgress(ExportProgress(1.0f, "Export complete!", totalFrames, totalFrames))
            } finally {
                frameBitmap.recycle()
                egl.release()
                try { videoEncoder.stop() } catch (_: Exception) {}
                try { videoEncoder.release() } catch (_: Exception) {}
                try { encoderInputSurface.release() } catch (_: Exception) {}
                try { audioEncoder.stop() } catch (_: Exception) {}
                try { audioEncoder.release() } catch (_: Exception) {}
                try { if (muxerStarted) muxer.stop() } catch (_: Exception) {}
                try { muxer.release() } catch (_: Exception) {}
            }

            ExportResultInfo(
                outputFile = outFile,
                width = width,
                height = height,
                fps = fps,
                durationSec = durationSec,
                fileSizeBytes = outFile.length()
            )
        }.onFailure {
            runCatching { if (outFile.exists()) outFile.delete() }
        }
    }

    private fun createConfiguredVideoEncoder(width: Int, height: Int, fps: Int, bitrateBps: Int): MediaCodec {
        val mimesToTry = if (width >= 2160 || height >= 2160) {
            listOf(MediaFormat.MIMETYPE_VIDEO_AVC, MediaFormat.MIMETYPE_VIDEO_HEVC)
        } else {
            listOf(MediaFormat.MIMETYPE_VIDEO_AVC)
        }
        var lastError: Throwable? = null
        for (mime in mimesToTry) {
            var encoder: MediaCodec? = null
            try {
                val format = MediaFormat.createVideoFormat(mime, width, height).apply {
                    setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                    setInteger(MediaFormat.KEY_BIT_RATE, bitrateBps)
                    setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                    setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                }
                encoder = MediaCodec.createEncoderByType(mime)
                encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                return encoder
            } catch (t: Throwable) {
                lastError = t
                try { encoder?.release() } catch (_: Exception) {}
            }
        }
        throw ExportFailureException(
            kind = ExportFailureKind.CODEC_UNSUPPORTED,
            message = "This device's hardware encoder does not support ${width}×${height} @ ${fps}fps. Switch to 1080p Full HD or 720p HD and retry.",
            cause = lastError
        )
    }

    suspend fun saveVideoToGallery(file: File): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, file.name)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/3DStoryStudio")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Could not create MediaStore entry.")
            resolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { input -> input.copyTo(out) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            "Saved to Movies/3DStoryStudio/${file.name}"
        }
    }

    private data class EncodedPacket(val bytes: ByteArray, val ptsUs: Long, val flags: Int)

    private fun drainEncoderToList(
        codec: MediaCodec,
        info: MediaCodec.BufferInfo,
        endOfStream: Boolean,
        dest: MutableList<EncodedPacket>,
        onFormat: (MediaFormat) -> Unit
    ) {
        val timeoutUs = if (endOfStream) 10_000L else 0L
        while (true) {
            val outIdx = codec.dequeueOutputBuffer(info, timeoutUs)
            when {
                outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream) break
                }
                outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    onFormat(codec.outputFormat)
                }
                outIdx >= 0 -> {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && info.size > 0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                        outBuf.position(info.offset)
                        outBuf.limit(info.offset + info.size)
                        val data = ByteArray(info.size)
                        outBuf.get(data)
                        dest.add(EncodedPacket(data, info.presentationTimeUs, info.flags))
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                }
            }
        }
    }

    private fun flipBitmapVerticallyInPlace(bitmap: Bitmap, pixels: IntArray, rowBuf: IntArray) {
        val w = bitmap.width
        val h = bitmap.height
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        var top = 0
        var bottom = h - 1
        while (top < bottom) {
            val topOff = top * w
            val botOff = bottom * w
            System.arraycopy(pixels, topOff, rowBuf, 0, w)
            System.arraycopy(pixels, botOff, pixels, topOff, w)
            System.arraycopy(rowBuf, 0, pixels, botOff, w)
            top++
            bottom--
        }
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
    }

    private fun loadSubtitleTypeface(font: SubtitleFontChoice): Typeface {
        val resId = when (font) {
            SubtitleFontChoice.DEVANAGARI -> R.font.noto_sans_devanagari
            SubtitleFontChoice.GUJARATI -> R.font.noto_sans_gujarati
            SubtitleFontChoice.MONO -> R.font.jetbrains_mono
            SubtitleFontChoice.INTER -> R.font.inter
        }
        return runCatching { ResourcesCompat.getFont(context, resId) }.getOrNull() ?: Typeface.DEFAULT_BOLD
    }

    private fun drawSubtitleOnBitmap(
        bitmap: Bitmap,
        text: String,
        style: SubtitleStyle,
        typeface: Typeface,
        activeWordStart: Int = -1,
        activeWordEnd: Int = -1
    ) {
        val canvas = Canvas(bitmap)
        val w = bitmap.width.toFloat()
        val h = bitmap.height.toFloat()
        val scaleFactor = w / 360f
        val textSizePx = style.fontSizeSp * scaleFactor * 1.12f

        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = runCatching { Color.parseColor(style.textColorHex) }.getOrDefault(Color.WHITE)
            textSize = textSizePx
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            if (style.shadowEnabled) {
                setShadowLayer(4f * scaleFactor, 0f, 2f * scaleFactor, Color.argb(190, 0, 0, 0))
            }
        }

        val styledText: CharSequence = if (activeWordStart in text.indices && activeWordEnd in (activeWordStart + 1)..text.length) {
            SpannableString(text).apply {
                setSpan(
                    ForegroundColorSpan(Color.rgb(255, 209, 102)),
                    activeWordStart,
                    activeWordEnd,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
        } else {
            text
        }

        val maxW = (w * style.maxWidthFraction).toInt().coerceAtLeast(100)
        val align = when (style.alignment) {
            SubtitleAlignment.LEFT -> Layout.Alignment.ALIGN_NORMAL
            SubtitleAlignment.CENTER -> Layout.Alignment.ALIGN_CENTER
            SubtitleAlignment.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
        }
        val layout = StaticLayout.Builder.obtain(styledText, 0, styledText.length, textPaint, maxW)
            .setAlignment(align)
            .setLineSpacing(0f, style.lineSpacing)
            .build()

        val padX = 16f * scaleFactor
        val padY = 10f * scaleFactor
        val boxW = maxW + padX * 2
        val boxH = layout.height + padY * 2
        val left = (w - boxW) / 2f
        val bottomY = h * (1f - style.bottomMarginFraction.coerceIn(0.05f, 0.4f))
        val top = (bottomY - boxH).coerceAtLeast(24f)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = runCatching { Color.parseColor(style.bgColorHex) }.getOrDefault(Color.argb(185, 11, 13, 18))
        }
        canvas.drawRoundRect(RectF(left, top, left + boxW, top + boxH), 12f * scaleFactor, 12f * scaleFactor, bgPaint)

        canvas.save()
        canvas.translate(left + padX, top + padY)
        if (style.outlineEnabled) {
            val strokePaint = TextPaint(textPaint).apply {
                this.style = Paint.Style.STROKE
                strokeWidth = 3f * scaleFactor
                color = Color.argb(220, 8, 10, 16)
            }
            val strokeLayout = StaticLayout.Builder.obtain(text, 0, text.length, strokePaint, maxW)
                .setAlignment(align)
                .setLineSpacing(0f, style.lineSpacing)
                .build()
            strokeLayout.draw(canvas)
        }
        layout.draw(canvas)
        canvas.restore()
    }

    private fun drawSpeedLinesOnBitmap(bitmap: Bitmap, intensity: Float, timeSec: Float) {
        val canvas = Canvas(bitmap)
        val cx = bitmap.width * 0.5f
        val cy = bitmap.height * 0.5f
        val maxRadius = hypot(cx, cy)
        val scaleFactor = bitmap.width / 360f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        val lineCount = 28
        for (i in 0 until lineCount) {
            val angle = (i.toFloat() / lineCount) * (2f * PI.toFloat())
            val flicker = ((sin(timeSec * 19f + i * 2.3f) + 1f) * 0.5f)
            val startR = maxRadius * (0.44f + flicker * 0.22f)
            val endR = maxRadius * 1.06f
            val dirX = cos(angle)
            val dirY = sin(angle)
            val alphaInt = ((intensity * (0.28f + 0.52f * flicker)).coerceIn(0f, 0.85f) * 255f).toInt()
            paint.color = Color.argb(alphaInt, 255, 255, 255)
            paint.strokeWidth = (1.8f + flicker * 2.6f) * scaleFactor
            canvas.drawLine(
                cx + dirX * startR,
                cy + dirY * startR,
                cx + dirX * endR,
                cy + dirY * endR,
                paint
            )
        }
    }

    private class OffscreenEglContext(width: Int, height: Int) {
        private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
        private var context: EGLContext = EGL14.EGL_NO_CONTEXT
        private var surface: EGLSurface = EGL14.EGL_NO_SURFACE

        init {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            val version = IntArray(2)
            EGL14.eglInitialize(display, version, 0, version, 1)

            val attribList = intArrayOf(
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_DEPTH_SIZE, 16,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfig = IntArray(1)
            EGL14.eglChooseConfig(display, attribList, 0, configs, 0, 1, numConfig, 0)
            val config = configs[0] ?: error("Failed to choose EGLConfig for offscreen video rendering.")

            val ctxAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
            context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)

            val surfaceAttribs = intArrayOf(
                EGL14.EGL_WIDTH, width,
                EGL14.EGL_HEIGHT, height,
                EGL14.EGL_NONE
            )
            surface = EGL14.eglCreatePbufferSurface(display, config, surfaceAttribs, 0)
        }

        fun makeCurrent() {
            EGL14.eglMakeCurrent(display, surface, surface, context)
        }

        fun release() {
            if (display != EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
                if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
                EGL14.eglTerminate(display)
            }
            display = EGL14.EGL_NO_DISPLAY
            context = EGL14.EGL_NO_CONTEXT
            surface = EGL14.EGL_NO_SURFACE
        }
    }
}
