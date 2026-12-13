package com.example.engine3d

import com.example.audio.AudioStudioEngine
import com.example.model.AnimationEasing
import com.example.model.AnimationState
import com.example.model.CameraConfig
import com.example.model.CameraMovement
import com.example.model.CameraPreset
import com.example.model.CharacterProfile
import com.example.model.EnvironmentPreset
import com.example.model.FacialExpression
import com.example.model.LightingConfig
import com.example.model.LightingPreset
import com.example.model.PreviewQuality
import com.example.model.SceneColorPalette
import com.example.model.SceneProp
import com.example.model.StoryProject
import com.example.model.StyleRenderConfig
import com.example.model.TrackType
import com.example.model.TransitionType
import com.example.model.WeatherPreset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

data class Vec3(val x: Float, val y: Float, val z: Float) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(s: Float) = Vec3(x * s, y * s, z * s)
}

data class CharacterPose(
    val headPitch: Float = 0f,
    val headYaw: Float = 0f,
    val headRoll: Float = 0f,
    val torsoLean: Float = 0f,
    val torsoTwist: Float = 0f,
    val bobY: Float = 0f,
    val leftArmPitch: Float = 0f,
    val leftArmRoll: Float = 6f,
    val rightArmPitch: Float = 0f,
    val rightArmRoll: Float = -6f,
    val leftLegPitch: Float = 0f,
    val rightLegPitch: Float = 0f
)

data class EvaluatedCharacter(
    val profile: CharacterProfile,
    val worldX: Float,
    val worldY: Float,
    val worldZ: Float,
    val rotationY: Float,
    val animation: AnimationState,
    val expression: FacialExpression,
    val pose: CharacterPose,
    val mouthOpen: Float
)

data class EvaluatedCamera(
    val eye: Vec3,
    val lookAt: Vec3,
    val fov: Float,
    val label: String
)

data class EvaluatedSceneFrame(
    val timeSec: Float,
    val environment: EnvironmentPreset,
    val lighting: LightingConfig,
    val styleConfig: StyleRenderConfig = StyleRenderConfig(),
    val colorPalette: SceneColorPalette = SceneColorPalette.DEFAULT,
    val previewQuality: PreviewQuality = PreviewQuality.MEDIUM,
    val props: List<SceneProp>,
    val characters: List<EvaluatedCharacter>,
    val camera: EvaluatedCamera,
    val activeSubtitle: String?,
    val activeSpeaker: String?,
    val activeWordStart: Int = -1,
    val activeWordEnd: Int = -1,
    val transitionFadeAlpha: Float,
    val selectedCharacterId: String? = null,
    val showGrid: Boolean = true,
    val shadowsEnabled: Boolean = true
)

/**
 * Deterministic scene state evaluator for any timestamp t.
 * Guarantees identical visuals in live preview, scrubbing, and offline MP4 video export.
 */
object SceneEvaluator {

    fun evaluate(
        project: StoryProject,
        timeSec: Float,
        audioEngine: AudioStudioEngine? = null,
        selectedCharacterId: String? = null,
        showGrid: Boolean = true,
        manualCameraOverride: Boolean = false,
        manualCamera: CameraConfig = project.cameraConfig,
        overrideQuality: PreviewQuality? = null
    ): EvaluatedSceneFrame {
        // 1. Active Environment & Lighting (preserving user's custom sky/ground/background overrides)
        val sceneEvents = project.timelineEvents
            .filter { it.trackType == TrackType.SCENE }
            .sortedBy { it.startTimeSec }
        val activeScene = sceneEvents.lastOrNull { it.startTimeSec <= timeSec } ?: sceneEvents.firstOrNull()
        val activeEnv = activeScene?.environment ?: project.activeEnvironment
        val activeLighting = if (activeScene?.lighting != null && activeScene.lighting != project.lighting.preset) {
            lightingPresetDefaults(activeScene.lighting).copy(
                skyTopColorHex = project.lighting.skyTopColorHex,
                groundColorHex = project.lighting.groundColorHex,
                backgroundColorHex = project.lighting.backgroundColorHex
            )
        } else {
            project.lighting
        }

        // 2. Active Dialogue & Subtitle (audio-locked speaker & WordBoundary window)
        val activeDialogue = project.timelineEvents.lastOrNull {
            it.trackType == TrackType.DIALOGUE &&
                timeSec >= it.startTimeSec &&
                timeSec <= it.endTimeSec
        }
        val activeSub = project.timelineEvents.lastOrNull {
            it.trackType == TrackType.SUBTITLE &&
                timeSec >= it.startTimeSec &&
                timeSec <= it.endTimeSec &&
                !it.subtitleText.isNullOrBlank()
        }
        val activeSpeakerName = activeDialogue?.characterName ?: activeSub?.characterName

        // Compute active WordBoundary range for synchronized subtitle word highlighting
        val activeWord = if (activeDialogue != null) {
            audioEngine?.getActiveWordTiming(project, timeSec) ?: run {
                val asset = project.audioAssets.firstOrNull {
                    it.fileName.equals(activeDialogue.audioFileName, ignoreCase = true)
                }
                if (asset != null) {
                    val localT = (timeSec - activeDialogue.startTimeSec) * asset.playbackSpeed + asset.trimStartSec
                    AudioStudioEngine.findActiveWordTiming(asset, localT)
                } else null
            }
        } else null

        // 3. Evaluate Characters (positions, eased animations, hold poses, intensity, expressions, strict active-speaker lip-sync)
        val rawEvaluatedChars = project.characters.filter { it.visible }.map { char ->
            evaluateCharacter(project, char, timeSec, audioEngine, activeDialogue)
        }

        // Turn-to-Speaker trigger: listeners smoothly look/turn toward the active speaker during each dialogue take
        val evaluatedChars = applyTurnToSpeaker(rawEvaluatedChars, activeSpeakerName, activeDialogue, timeSec)

        // 4. Evaluate Cinematic Camera
        val camera = if (manualCameraOverride) {
            computeManualCamera(manualCamera, evaluatedChars)
        } else {
            evaluateTimelineCamera(project, timeSec, evaluatedChars, manualCamera)
        }

        // 5. Active Transition fade
        val activeTrans = project.timelineEvents.firstOrNull {
            it.trackType == TrackType.TRANSITION &&
                timeSec >= it.startTimeSec &&
                timeSec <= it.endTimeSec
        }
        val fadeAlpha = if (activeTrans != null &&
            (activeTrans.transitionType == TransitionType.FADE || activeTrans.transitionType == TransitionType.DIP_BLACK)
        ) {
            val u = ((timeSec - activeTrans.startTimeSec) / activeTrans.durationSec.coerceAtLeast(0.1f)).coerceIn(0f, 1f)
            sin(u * PI.toFloat()).coerceIn(0f, 1f)
        } else 0f

        val subtitleText = activeSub?.subtitleText
        val safeWordStart = if (activeWord != null && subtitleText != null && activeWord.charStart in subtitleText.indices) {
            activeWord.charStart
        } else -1
        val safeWordEnd = if (safeWordStart >= 0 && activeWord != null && subtitleText != null) {
            activeWord.charEnd.coerceIn(safeWordStart, subtitleText.length)
        } else -1

        return EvaluatedSceneFrame(
            timeSec = timeSec,
            environment = activeEnv,
            lighting = activeLighting,
            styleConfig = project.styleConfig,
            colorPalette = project.colorPalette,
            previewQuality = overrideQuality ?: project.previewQuality,
            props = project.props,
            characters = evaluatedChars,
            camera = camera,
            activeSubtitle = subtitleText,
            activeSpeaker = activeSpeakerName,
            activeWordStart = safeWordStart,
            activeWordEnd = safeWordEnd,
            transitionFadeAlpha = fadeAlpha,
            selectedCharacterId = selectedCharacterId,
            showGrid = showGrid,
            shadowsEnabled = project.shadowsEnabled
        )
    }

    private fun applyTurnToSpeaker(
        chars: List<EvaluatedCharacter>,
        activeSpeakerName: String?,
        activeDialogue: com.example.model.TimelineEvent?,
        timeSec: Float
    ): List<EvaluatedCharacter> {
        if (activeSpeakerName.isNullOrBlank() || chars.size < 2) return chars
        val speaker = chars.firstOrNull { it.profile.name.equals(activeSpeakerName, ignoreCase = true) }
            ?: return chars
        // Smooth 0.22s turn-in locked to the exact dialogue start timestamp
        val turnWeight = if (activeDialogue != null) {
            smoothStep(((timeSec - activeDialogue.startTimeSec) / 0.22f).coerceIn(0f, 1f))
        } else {
            1f
        }
        return chars.map { ch ->
            if (ch.profile.id == speaker.profile.id) {
                ch
            } else {
                val dx = speaker.worldX - ch.worldX
                val dz = speaker.worldZ - ch.worldZ
                if (dx * dx + dz * dz < 0.04f) {
                    ch
                } else {
                    val desiredYaw = Math.toDegrees(kotlin.math.atan2(dx.toDouble(), dz.toDouble())).toFloat()
                    var delta = ((desiredYaw - ch.rotationY + 540f) % 360f) - 180f
                    delta = delta.coerceIn(-48f, 48f)
                    val blendedBodyRot = ch.rotationY + delta * 0.45f * turnWeight
                    val blendedHeadYaw = (ch.pose.headYaw + delta * 0.55f * turnWeight).coerceIn(-42f, 42f)
                    ch.copy(
                        rotationY = blendedBodyRot,
                        pose = ch.pose.copy(headYaw = blendedHeadYaw)
                    )
                }
            }
        }
    }

    private fun evaluateCharacter(
        project: StoryProject,
        char: CharacterProfile,
        timeSec: Float,
        audioEngine: AudioStudioEngine?,
        activeDialogue: com.example.model.TimelineEvent?
    ): EvaluatedCharacter {
        val charEvents = project.timelineEvents
            .filter { it.trackType == TrackType.CHARACTER && it.characterName.equals(char.name, ignoreCase = true) }
            .sortedBy { it.startTimeSec }

        var wx = char.x
        var wy = char.y
        var wz = char.z
        var rotY = char.rotationY
        var activeAnim = char.defaultAnimation
        var prevAnim = char.defaultAnimation
        var animBlend = 1f
        var activeExpr = char.expression
        var activeEasing = AnimationEasing.EASE_IN_OUT
        var activeIntensity = 1.0f
        var holdPose = false
        var localPoseTime = timeSec

        for (ev in charEvents) {
            if (timeSec < ev.startTimeSec) break
            val hasPos = ev.targetX != null || ev.targetZ != null
            if (timeSec >= ev.endTimeSec) {
                if (hasPos) {
                    val nx = ev.targetX ?: wx
                    val ny = ev.targetY ?: wy
                    val nz = ev.targetZ ?: wz
                    val dx = nx - wx
                    val dz = nz - wz
                    if (dx * dx + dz * dz > 0.01f) {
                        rotY = Math.toDegrees(kotlin.math.atan2(dx.toDouble(), dz.toDouble())).toFloat()
                    }
                    wx = nx; wy = ny; wz = nz
                }
                prevAnim = ev.animation ?: prevAnim
                activeAnim = ev.animation ?: activeAnim
                activeExpr = ev.expression ?: activeExpr
                activeEasing = ev.easing
                activeIntensity = ev.movementIntensity
                holdPose = ev.holdPose || ev.easing == AnimationEasing.HOLD
                animBlend = 1f
            } else {
                val u = ((timeSec - ev.startTimeSec) / ev.durationSec.coerceAtLeast(0.1f)).coerceIn(0f, 1f)
                val easedU = applyEasing(u, ev.easing)
                if (hasPos) {
                    val nx = ev.targetX ?: wx
                    val ny = ev.targetY ?: wy
                    val nz = ev.targetZ ?: wz
                    val dx = nx - wx
                    val dz = nz - wz
                    if (dx * dx + dz * dz > 0.01f) {
                        rotY = Math.toDegrees(kotlin.math.atan2(dx.toDouble(), dz.toDouble())).toFloat()
                    }
                    wx = lerp(wx, nx, easedU)
                    wy = lerp(wy, ny, easedU)
                    wz = lerp(wz, nz, easedU)
                }
                val newAnim = ev.animation ?: activeAnim
                if (newAnim != activeAnim) {
                    prevAnim = activeAnim
                    activeAnim = newAnim
                }
                activeExpr = ev.expression ?: activeExpr
                activeEasing = ev.easing
                activeIntensity = ev.movementIntensity.coerceIn(0.25f, 2.0f)
                holdPose = ev.holdPose || ev.easing == AnimationEasing.HOLD
                localPoseTime = timeSec - ev.startTimeSec
                val blendDur = if (ev.easing == AnimationEasing.SNAPPY_CARTOON) 0.16f else 0.28f
                animBlend = ((timeSec - ev.startTimeSec) / blendDur).coerceIn(0f, 1f)
                break
            }
        }

        val mouthOpen = if (activeDialogue != null) {
            // Strict active-speaker RMS + WordBoundary lip-sync: only the active speaker's mouth moves
            if (activeDialogue.characterName.equals(char.name, ignoreCase = true)) {
                audioEngine?.getMouthOpenAmount(project, char.name, timeSec) ?: run {
                    val asset = project.audioAssets.firstOrNull {
                        it.fileName.equals(activeDialogue.audioFileName, ignoreCase = true)
                    }
                    if (asset != null) {
                        val localT = (timeSec - activeDialogue.startTimeSec) * asset.playbackSpeed + asset.trimStartSec
                        AudioStudioEngine.evaluateMouthOpenForAsset(asset, localT, project.lipSyncSettings)
                    } else {
                        fallbackSubtitleSpeechEnvelope(project, char.name, timeSec)
                    }
                }
            } else {
                0f
            }
        } else {
            audioEngine?.getMouthOpenAmount(project, char.name, timeSec)
                ?: fallbackSubtitleSpeechEnvelope(project, char.name, timeSec)
        }

        val finalAnim = if (mouthOpen > 0.12f && activeAnim == AnimationState.IDLE) AnimationState.TALK else activeAnim

        val speed = char.animationSpeed.coerceIn(0.3f, 2.5f)
        val evalTime = if (holdPose) 0.35f else localPoseTime * speed
        val targetPose = scalePoseIntensity(computePose(finalAnim, evalTime, mouthOpen), activeIntensity)
        val pose = if (animBlend < 0.99f && prevAnim != finalAnim) {
            val prevPose = computePose(prevAnim, evalTime, mouthOpen)
            val blendWeight = applyEasing(animBlend, activeEasing)
            lerpPose(prevPose, targetPose, blendWeight)
        } else {
            targetPose
        }

        return EvaluatedCharacter(
            profile = char,
            worldX = wx,
            worldY = wy,
            worldZ = wz,
            rotationY = rotY,
            animation = finalAnim,
            expression = activeExpr,
            pose = pose,
            mouthOpen = mouthOpen
        )
    }

    private fun fallbackSubtitleSpeechEnvelope(project: StoryProject, charName: String, timeSec: Float): Float {
        if (!project.lipSyncSettings.enabled) return 0f
        val activeSub = project.timelineEvents.firstOrNull {
            it.trackType == TrackType.SUBTITLE &&
                it.characterName.equals(charName, ignoreCase = true) &&
                timeSec >= it.startTimeSec &&
                timeSec <= it.endTimeSec
        } ?: return 0f
        val local = timeSec - activeSub.startTimeSec
        return (abs(sin(local * 11f)) * 0.72f).coerceIn(0f, 1f)
    }

    fun applyEasing(u: Float, easing: AnimationEasing): Float {
        val t = u.coerceIn(0f, 1f)
        return when (easing) {
            AnimationEasing.LINEAR -> t
            AnimationEasing.EASE_IN_OUT -> smoothStep(t)
            AnimationEasing.HOLD -> if (t < 0.12f) smoothStep(t / 0.12f) else 1f
            AnimationEasing.SNAPPY_CARTOON -> {
                // Snappy cartoon back-out settle curve (overshoots subtly and locks cleanly)
                val c1 = 1.65f
                val c3 = c1 + 1f
                val inv = t - 1f
                (1f + c3 * inv * inv * inv + c1 * inv * inv).coerceIn(0f, 1.12f)
            }
        }
    }

    private fun scalePoseIntensity(pose: CharacterPose, intensity: Float): CharacterPose {
        if (abs(intensity - 1f) < 0.01f) return pose
        return CharacterPose(
            headPitch = pose.headPitch * intensity,
            headYaw = pose.headYaw * intensity,
            headRoll = pose.headRoll * intensity,
            torsoLean = pose.torsoLean * intensity,
            torsoTwist = pose.torsoTwist * intensity,
            bobY = pose.bobY * intensity.coerceAtMost(1.45f),
            leftArmPitch = pose.leftArmPitch * intensity,
            leftArmRoll = 6f + (pose.leftArmRoll - 6f) * intensity,
            rightArmPitch = pose.rightArmPitch * intensity,
            rightArmRoll = -6f + (pose.rightArmRoll + 6f) * intensity,
            leftLegPitch = pose.leftLegPitch * intensity,
            rightLegPitch = pose.rightLegPitch * intensity
        )
    }

    fun computePose(anim: AnimationState, t: Float, mouthOpen: Float): CharacterPose {
        val breathe = sin(t * 2.2f)
        return when (anim) {
            AnimationState.IDLE, AnimationState.STANDING -> CharacterPose(
                headYaw = sin(t * 0.9f) * 5f,
                bobY = breathe * 0.018f,
                leftArmRoll = 6f + breathe * 1.5f,
                rightArmRoll = -6f - breathe * 1.5f
            )
            AnimationState.WALK -> {
                val stride = sin(t * 6.8f)
                CharacterPose(
                    torsoLean = 6f,
                    torsoTwist = stride * 6f,
                    bobY = abs(stride) * 0.07f,
                    leftArmPitch = stride * 38f,
                    rightArmPitch = -stride * 38f,
                    leftLegPitch = -stride * 40f,
                    rightLegPitch = stride * 40f
                )
            }
            AnimationState.RUN -> {
                val stride = sin(t * 11.8f)
                CharacterPose(
                    torsoLean = 15f,
                    torsoTwist = stride * 10f,
                    bobY = abs(stride) * 0.12f,
                    leftArmPitch = stride * 68f,
                    rightArmPitch = -stride * 68f,
                    leftLegPitch = -stride * 62f,
                    rightLegPitch = stride * 62f
                )
            }
            AnimationState.TALK -> {
                val gesture = sin(t * 5.0f)
                CharacterPose(
                    headPitch = sin(t * 3.2f) * 6f + mouthOpen * 5f,
                    headYaw = sin(t * 1.9f) * 10f,
                    bobY = breathe * 0.022f,
                    leftArmPitch = -26f + gesture * 18f,
                    leftArmRoll = 14f,
                    rightArmPitch = -34f - gesture * 20f,
                    rightArmRoll = -16f
                )
            }
            AnimationState.CONFIDENT -> CharacterPose(
                headPitch = -5f,
                headYaw = sin(t * 1.1f) * 6f,
                torsoLean = -5f,
                bobY = breathe * 0.02f,
                leftArmPitch = -14f,
                leftArmRoll = 26f,
                rightArmPitch = -18f + mouthOpen * 18f,
                rightArmRoll = -26f
            )
            AnimationState.HAPPY -> {
                val bounce = abs(sin(t * 5.8f))
                CharacterPose(
                    headPitch = -6f,
                    headRoll = sin(t * 4.5f) * 9f,
                    bobY = bounce * 0.11f,
                    leftArmPitch = -118f + sin(t * 6f) * 14f,
                    leftArmRoll = 22f,
                    rightArmPitch = -118f - sin(t * 6f) * 14f,
                    rightArmRoll = -22f
                )
            }
            AnimationState.CELEBRATE -> {
                val jump = abs(sin(t * 7.2f))
                CharacterPose(
                    headPitch = -10f,
                    headRoll = sin(t * 7.2f) * 10f,
                    torsoLean = -6f,
                    bobY = jump * 0.22f,
                    leftArmPitch = -156f + sin(t * 9f) * 14f,
                    leftArmRoll = 28f,
                    rightArmPitch = -156f - sin(t * 9f) * 14f,
                    rightArmRoll = -28f,
                    leftLegPitch = jump * 18f,
                    rightLegPitch = -jump * 12f
                )
            }
            AnimationState.ANGRY -> {
                val shake = sin(t * 12f)
                CharacterPose(
                    headPitch = 10f,
                    headYaw = shake * 4f,
                    torsoLean = 10f,
                    leftArmPitch = -48f + sin(t * 7f) * 14f,
                    leftArmRoll = 18f,
                    rightArmPitch = -68f - sin(t * 7f) * 16f,
                    rightArmRoll = -16f
                )
            }
            AnimationState.SAD -> CharacterPose(
                headPitch = 24f,
                headRoll = sin(t * 1.4f) * 5f,
                torsoLean = 13f,
                bobY = -0.04f + breathe * 0.01f,
                leftArmPitch = 10f,
                leftArmRoll = 4f,
                rightArmPitch = 10f,
                rightArmRoll = -4f
            )
            AnimationState.SHOCKED -> {
                val jolt = sin(t * 9f)
                CharacterPose(
                    headPitch = -10f,
                    torsoLean = -12f,
                    bobY = 0.08f + abs(jolt) * 0.03f,
                    leftArmPitch = -116f + jolt * 6f,
                    leftArmRoll = 38f,
                    rightArmPitch = -116f - jolt * 6f,
                    rightArmRoll = -38f
                )
            }
            AnimationState.THINKING -> CharacterPose(
                headPitch = 8f,
                headYaw = -10f + sin(t * 1.4f) * 4f,
                headRoll = 12f,
                torsoLean = 3f,
                bobY = breathe * 0.015f,
                leftArmPitch = -28f,
                leftArmRoll = 16f,
                rightArmPitch = -112f + sin(t * 2.4f) * 4f,
                rightArmRoll = -22f
            )
            AnimationState.CONFUSED -> CharacterPose(
                headPitch = 4f,
                headRoll = 16f + sin(t * 2f) * 4f,
                leftArmPitch = -15f,
                leftArmRoll = 10f,
                rightArmPitch = -92f,
                rightArmRoll = -24f
            )
            AnimationState.LOOK_LEFT -> CharacterPose(
                headYaw = 38f + sin(t * 2.2f) * 4f,
                headRoll = 4f,
                torsoTwist = 14f,
                bobY = breathe * 0.015f,
                leftArmRoll = 9f,
                rightArmRoll = -9f
            )
            AnimationState.LOOK_RIGHT -> CharacterPose(
                headYaw = -38f + sin(t * 2.2f) * 4f,
                headRoll = -4f,
                torsoTwist = -14f,
                bobY = breathe * 0.015f,
                leftArmRoll = 9f,
                rightArmRoll = -9f
            )
            AnimationState.POINTING -> CharacterPose(
                headYaw = -8f,
                torsoTwist = -14f,
                leftArmPitch = 8f,
                rightArmPitch = -92f + sin(t * 4.5f) * 6f,
                rightArmRoll = -8f
            )
            AnimationState.WAVING -> CharacterPose(
                headRoll = -7f,
                bobY = breathe * 0.025f,
                leftArmPitch = 5f,
                rightArmPitch = -152f,
                rightArmRoll = -24f + sin(t * 9.0f) * 24f
            )
            AnimationState.SITTING -> CharacterPose(
                bobY = -0.34f,
                leftArmPitch = -28f,
                rightArmPitch = -28f,
                leftLegPitch = -82f,
                rightLegPitch = -82f
            )
        }
    }

    private fun lerpPose(a: CharacterPose, b: CharacterPose, t: Float) = CharacterPose(
        headPitch = lerp(a.headPitch, b.headPitch, t),
        headYaw = lerp(a.headYaw, b.headYaw, t),
        headRoll = lerp(a.headRoll, b.headRoll, t),
        torsoLean = lerp(a.torsoLean, b.torsoLean, t),
        torsoTwist = lerp(a.torsoTwist, b.torsoTwist, t),
        bobY = lerp(a.bobY, b.bobY, t),
        leftArmPitch = lerp(a.leftArmPitch, b.leftArmPitch, t),
        leftArmRoll = lerp(a.leftArmRoll, b.leftArmRoll, t),
        rightArmPitch = lerp(a.rightArmPitch, b.rightArmPitch, t),
        rightArmRoll = lerp(a.rightArmRoll, b.rightArmRoll, t),
        leftLegPitch = lerp(a.leftLegPitch, b.leftLegPitch, t),
        rightLegPitch = lerp(a.rightLegPitch, b.rightLegPitch, t)
    )

    private fun evaluateTimelineCamera(
        project: StoryProject,
        timeSec: Float,
        chars: List<EvaluatedCharacter>,
        fallbackConfig: CameraConfig
    ): EvaluatedCamera {
        val camEvents = project.timelineEvents
            .filter { it.trackType == TrackType.CAMERA }
            .sortedBy { it.startTimeSec }

        if (camEvents.isEmpty()) {
            return computeManualCamera(fallbackConfig, chars)
        }

        val activeIdx = camEvents.indexOfLast { it.startTimeSec <= timeSec }.coerceAtLeast(0)
        val activeEv = camEvents[activeIdx]
        val localProgress = ((timeSec - activeEv.startTimeSec) / activeEv.durationSec.coerceAtLeast(0.2f)).coerceIn(0f, 1f)

        val currentCam = resolvePresetCamera(
            preset = activeEv.cameraPreset ?: CameraPreset.WIDE,
            movement = activeEv.cameraMovement ?: CameraMovement.STATIC,
            targetName = activeEv.cameraTarget,
            progress = localProgress,
            chars = chars,
            baseFov = activeEv.cameraFov ?: fallbackConfig.fov,
            speed = activeEv.cameraSpeed,
            zoom = activeEv.cameraZoom,
            rotationDeg = activeEv.cameraRotationDeg
        )

        val elapsedInEvent = timeSec - activeEv.startTimeSec
        if (activeIdx > 0 && elapsedInEvent in 0f..0.55f) {
            val prevEv = camEvents[activeIdx - 1]
            val prevCam = resolvePresetCamera(
                preset = prevEv.cameraPreset ?: CameraPreset.WIDE,
                movement = prevEv.cameraMovement ?: CameraMovement.STATIC,
                targetName = prevEv.cameraTarget,
                progress = 1f,
                chars = chars,
                baseFov = prevEv.cameraFov ?: fallbackConfig.fov,
                speed = prevEv.cameraSpeed,
                zoom = prevEv.cameraZoom,
                rotationDeg = prevEv.cameraRotationDeg
            )
            val blend = smoothStep((elapsedInEvent / 0.55f).coerceIn(0f, 1f))
            return EvaluatedCamera(
                eye = lerpVec3(prevCam.eye, currentCam.eye, blend),
                lookAt = lerpVec3(prevCam.lookAt, currentCam.lookAt, blend),
                fov = lerp(prevCam.fov, currentCam.fov, blend),
                label = currentCam.label
            )
        }
        return currentCam
    }

    private fun computeManualCamera(config: CameraConfig, chars: List<EvaluatedCharacter>): EvaluatedCamera {
        val target = config.targetCharacterName?.let { name ->
            chars.firstOrNull { it.profile.name.equals(name, ignoreCase = true) }
        }
        val focus = if (target != null) {
            Vec3(target.worldX, target.worldY + 1.35f, target.worldZ)
        } else {
            Vec3(0f, 1.3f, 0.2f)
        }
        val yawRad = Math.toRadians(config.orbitYawDeg.toDouble()).toFloat()
        val pitchRad = Math.toRadians(config.orbitPitchDeg.coerceIn(-10f, 65f).toDouble()).toFloat()
        val dist = (config.distance / config.zoom.coerceIn(0.5f, 2.2f)).coerceIn(2.0f, 22f)
        val eye = Vec3(
            focus.x + sin(yawRad) * cos(pitchRad) * dist,
            focus.y + sin(pitchRad) * dist,
            focus.z + cos(yawRad) * cos(pitchRad) * dist
        )
        return EvaluatedCamera(eye, focus, config.fov, "${config.preset.displayName} (Orbit)")
    }

    private fun resolvePresetCamera(
        preset: CameraPreset,
        movement: CameraMovement,
        targetName: String?,
        progress: Float,
        chars: List<EvaluatedCharacter>,
        baseFov: Float,
        speed: Float = 1.0f,
        zoom: Float = 1.0f,
        rotationDeg: Float = 0f
    ): EvaluatedCamera {
        val targetChar = targetName?.let { name ->
            chars.firstOrNull { it.profile.name.equals(name, ignoreCase = true) }
        } ?: chars.firstOrNull()

        val cx = targetChar?.worldX ?: 0f
        val cy = targetChar?.worldY ?: 0f
        val cz = targetChar?.worldZ ?: 0f

        var (eye, look, fov) = when (preset) {
            CameraPreset.EXTREME_WIDE -> Triple(Vec3(0f, 4.8f, 13.5f), Vec3(0f, 1.6f, 0f), 54f)
            CameraPreset.WIDE -> Triple(Vec3(0f, 2.7f, 7.8f), Vec3(0f, 1.4f, 0.2f), 48f)
            CameraPreset.ESTABLISHING_SHOT -> Triple(Vec3(-4.2f, 3.8f, 9.6f), Vec3(0f, 1.5f, 0f), 50f)
            CameraPreset.DRAMATIC_LOW_ANGLE -> Triple(Vec3(cx + 0.5f, cy + 0.55f, cz + 3.4f), Vec3(cx, cy + 1.82f, cz), 42f)
            CameraPreset.HIGH_ANGLE -> Triple(Vec3(cx, cy + 5.6f, cz + 5.2f), Vec3(cx, cy + 1.15f, cz), 48f)
            CameraPreset.CHARACTER_FOLLOW -> Triple(Vec3(cx, cy + 2.15f, cz + 4.8f), Vec3(cx, cy + 1.42f, cz), 45f)
            CameraPreset.MEDIUM -> Triple(Vec3(cx * 0.85f, cy + 1.65f, cz + 4.1f), Vec3(cx, cy + 1.42f, cz), 44f)
            CameraPreset.MEDIUM_CLOSE_UP -> Triple(Vec3(cx + 0.35f, cy + 1.72f, cz + 2.95f), Vec3(cx, cy + 1.55f, cz), 40f)
            CameraPreset.CLOSE_UP -> Triple(Vec3(cx + 0.18f, cy + 1.78f, cz + 2.15f), Vec3(cx, cy + 1.66f, cz), 36f)
            CameraPreset.EXTREME_CLOSE_UP -> Triple(Vec3(cx, cy + 1.74f, cz + 1.55f), Vec3(cx, cy + 1.70f, cz), 32f)
            CameraPreset.OVER_THE_SHOULDER -> Triple(Vec3(cx - 1.3f, cy + 1.9f, cz + 2.8f), Vec3(-cx * 0.6f, cy + 1.55f, cz), 42f)
            CameraPreset.POV -> Triple(Vec3(cx, cy + 1.75f, cz + 0.4f), Vec3(-cx, cy + 1.55f, cz - 3.5f), 56f)
            CameraPreset.TRACKING_SHOT -> Triple(Vec3(cx - 1.8f + progress * 1.4f, cy + 2.1f, cz + 5.2f), Vec3(cx, cy + 1.4f, cz), 46f)
        }

        // Apply base FOV adjustment, zoom, and yaw rotation offset
        fov = (fov + (baseFov - 48f) * 0.65f) / zoom.coerceIn(0.6f, 2.0f)
        if (abs(rotationDeg) > 0.1f) {
            val rad = Math.toRadians(rotationDeg.toDouble()).toFloat()
            val rel = eye - look
            eye = Vec3(
                look.x + rel.x * cos(rad) - rel.z * sin(rad),
                eye.y,
                look.z + rel.x * sin(rad) + rel.z * cos(rad)
            )
        }

        val p = smoothStep((progress * speed.coerceIn(0.3f, 2.5f)).coerceIn(0f, 1f))
        when (movement) {
            CameraMovement.ZOOM_IN -> fov = lerp(fov, (fov - 10f).coerceAtLeast(22f), p)
            CameraMovement.ZOOM_OUT -> fov = lerp(fov, (fov + 10f).coerceAtMost(68f), p)
            CameraMovement.SLOW_PUSH_IN, CameraMovement.DOLLY_IN -> eye = lerpVec3(eye, look + (eye - look) * 0.68f, p)
            CameraMovement.SLOW_PULL_OUT, CameraMovement.DOLLY_OUT -> eye = lerpVec3(eye, look + (eye - look) * 1.34f, p)
            CameraMovement.PAN_LEFT -> look = look + Vec3(-1.4f * p, 0f, 0f)
            CameraMovement.PAN_RIGHT -> look = look + Vec3(1.4f * p, 0f, 0f)
            CameraMovement.PAN_LEFT_TO_RIGHT -> {
                val shift = lerp(-1.8f, 1.8f, p)
                eye = eye + Vec3(shift, 0f, 0f)
                look = look + Vec3(shift * 0.85f, 0f, 0f)
            }
            CameraMovement.PAN_RIGHT_TO_LEFT -> {
                val shift = lerp(1.8f, -1.8f, p)
                eye = eye + Vec3(shift, 0f, 0f)
                look = look + Vec3(shift * 0.85f, 0f, 0f)
            }
            CameraMovement.TILT_UP -> look = look + Vec3(0f, 0.9f * p, 0f)
            CameraMovement.TILT_DOWN -> look = look + Vec3(0f, -0.7f * p, 0f)
            CameraMovement.ORBIT -> {
                val rel = eye - look
                val angle = p * 0.85f
                val rx = rel.x * cos(angle) - rel.z * sin(angle)
                val rz = rel.x * sin(angle) + rel.z * cos(angle)
                eye = Vec3(look.x + rx, eye.y, look.z + rz)
            }
            CameraMovement.FOLLOW_CHARACTER, CameraMovement.STATIC -> Unit
        }

        val moveSuffix = if (movement != CameraMovement.STATIC) " · ${movement.displayName}" else ""
        val label = if (targetName != null) "${preset.displayName} → $targetName$moveSuffix" else "${preset.displayName}$moveSuffix"
        return EvaluatedCamera(eye, look, fov.coerceIn(22f, 70f), label)
    }

    fun lightingPresetDefaults(preset: LightingPreset): LightingConfig {
        return when (preset) {
            LightingPreset.DAY -> LightingConfig(
                preset = preset,
                ambientIntensity = 0.68f,
                directionalIntensity = 0.96f,
                shadowIntensity = 0.40f,
                fogDensity = 0.008f,
                weather = WeatherPreset.CLEAR,
                skyColorHex = "#4B86D6"
            )
            LightingPreset.SUNSET -> LightingConfig(
                preset = preset,
                ambientIntensity = 0.56f,
                directionalIntensity = 0.96f,
                shadowIntensity = 0.48f,
                fogDensity = 0.015f,
                weather = WeatherPreset.GOLDEN_HAZE,
                skyColorHex = "#2C2245"
            )
            LightingPreset.NIGHT -> LightingConfig(
                preset = preset,
                ambientIntensity = 0.34f,
                directionalIntensity = 0.58f,
                shadowIntensity = 0.55f,
                fogDensity = 0.022f,
                weather = WeatherPreset.NIGHT_MIST,
                skyColorHex = "#0B1226"
            )
            LightingPreset.OVERCAST -> LightingConfig(
                preset = preset,
                ambientIntensity = 0.65f,
                directionalIntensity = 0.55f,
                shadowIntensity = 0.25f,
                fogDensity = 0.020f,
                weather = WeatherPreset.OVERCAST,
                skyColorHex = "#4F5B6E"
            )
            LightingPreset.INDOOR -> LightingConfig(
                preset = preset,
                ambientIntensity = 0.72f,
                directionalIntensity = 0.78f,
                shadowIntensity = 0.30f,
                fogDensity = 0.005f,
                weather = WeatherPreset.CLEAR,
                skyColorHex = "#1E2430"
            )
        }
    }

    fun smoothStep(x: Float): Float {
        val t = x.coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
    fun lerpVec3(a: Vec3, b: Vec3, t: Float) = Vec3(lerp(a.x, b.x, t), lerp(a.y, b.y, t), lerp(a.z, b.z, t))
}
