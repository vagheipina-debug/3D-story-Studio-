package com.example.engine3d

import com.example.audio.AudioStudioEngine
import com.example.model.AnimationState
import com.example.model.CameraConfig
import com.example.model.CameraMovement
import com.example.model.CameraPreset
import com.example.model.CharacterProfile
import com.example.model.EnvironmentPreset
import com.example.model.FacialExpression
import com.example.model.LightingConfig
import com.example.model.LightingPreset
import com.example.model.SceneProp
import com.example.model.StoryProject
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
    val props: List<SceneProp>,
    val characters: List<EvaluatedCharacter>,
    val camera: EvaluatedCamera,
    val activeSubtitle: String?,
    val activeSpeaker: String?,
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
        manualCamera: CameraConfig = project.cameraConfig
    ): EvaluatedSceneFrame {
        // 1. Active Environment & Lighting
        val sceneEvents = project.timelineEvents
            .filter { it.trackType == TrackType.SCENE }
            .sortedBy { it.startTimeSec }
        val activeScene = sceneEvents.lastOrNull { it.startTimeSec <= timeSec } ?: sceneEvents.firstOrNull()
        val activeEnv = activeScene?.environment ?: project.activeEnvironment
        val activeLighting = if (activeScene?.lighting != null && activeScene.lighting != project.lighting.preset) {
            lightingPresetDefaults(activeScene.lighting)
        } else {
            project.lighting
        }

        // 2. Evaluate Characters (positions, blended animations, expressions, lip-sync)
        val evaluatedChars = project.characters.filter { it.visible }.map { char ->
            evaluateCharacter(project, char, timeSec, audioEngine)
        }

        // 3. Evaluate Cinematic Camera
        val camera = if (manualCameraOverride) {
            computeManualCamera(manualCamera, evaluatedChars)
        } else {
            evaluateTimelineCamera(project, timeSec, evaluatedChars, manualCamera)
        }

        // 4. Active Subtitle
        val activeSub = project.timelineEvents.lastOrNull {
            it.trackType == TrackType.SUBTITLE &&
                timeSec >= it.startTimeSec &&
                timeSec <= it.endTimeSec &&
                !it.subtitleText.isNullOrBlank()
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

        return EvaluatedSceneFrame(
            timeSec = timeSec,
            environment = activeEnv,
            lighting = activeLighting,
            props = project.props,
            characters = evaluatedChars,
            camera = camera,
            activeSubtitle = activeSub?.subtitleText,
            activeSpeaker = activeSub?.characterName,
            transitionFadeAlpha = fadeAlpha,
            selectedCharacterId = selectedCharacterId,
            showGrid = showGrid,
            shadowsEnabled = project.shadowsEnabled
        )
    }

    private fun evaluateCharacter(
        project: StoryProject,
        char: CharacterProfile,
        timeSec: Float,
        audioEngine: AudioStudioEngine?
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
                animBlend = 1f
            } else {
                val u = ((timeSec - ev.startTimeSec) / ev.durationSec.coerceAtLeast(0.1f)).coerceIn(0f, 1f)
                val smoothU = smoothStep(u)
                if (hasPos) {
                    val nx = ev.targetX ?: wx
                    val ny = ev.targetY ?: wy
                    val nz = ev.targetZ ?: wz
                    val dx = nx - wx
                    val dz = nz - wz
                    if (dx * dx + dz * dz > 0.01f) {
                        rotY = Math.toDegrees(kotlin.math.atan2(dx.toDouble(), dz.toDouble())).toFloat()
                    }
                    wx = lerp(wx, nx, smoothU)
                    wy = lerp(wy, ny, smoothU)
                    wz = lerp(wz, nz, smoothU)
                }
                val newAnim = ev.animation ?: activeAnim
                if (newAnim != activeAnim) {
                    prevAnim = activeAnim
                    activeAnim = newAnim
                }
                activeExpr = ev.expression ?: activeExpr
                animBlend = ((timeSec - ev.startTimeSec) / 0.28f).coerceIn(0f, 1f)
                break
            }
        }

        val mouthOpen = audioEngine?.getMouthOpenAmount(project, char.name, timeSec)
            ?: fallbackSubtitleSpeechEnvelope(project, char.name, timeSec)

        // If speaking while idle, gently layer Talk gesture
        val finalAnim = if (mouthOpen > 0.12f && activeAnim == AnimationState.IDLE) AnimationState.TALK else activeAnim

        val speed = char.animationSpeed.coerceIn(0.3f, 2.5f)
        val targetPose = computePose(finalAnim, timeSec * speed, mouthOpen)
        val pose = if (animBlend < 0.99f && prevAnim != finalAnim) {
            val prevPose = computePose(prevAnim, timeSec * speed, mouthOpen)
            lerpPose(prevPose, targetPose, smoothStep(animBlend))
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

    fun computePose(anim: AnimationState, t: Float, mouthOpen: Float): CharacterPose {
        val breathe = sin(t * 2.2f)
        return when (anim) {
            AnimationState.IDLE, AnimationState.STANDING -> CharacterPose(
                headYaw = sin(t * 0.9f) * 5f,
                bobY = breathe * 0.015f,
                leftArmRoll = 6f + breathe * 1.5f,
                rightArmRoll = -6f - breathe * 1.5f
            )
            AnimationState.WALK -> {
                val stride = sin(t * 6.5f)
                CharacterPose(
                    torsoLean = 5f,
                    bobY = abs(stride) * 0.06f,
                    leftArmPitch = stride * 34f,
                    rightArmPitch = -stride * 34f,
                    leftLegPitch = -stride * 36f,
                    rightLegPitch = stride * 36f
                )
            }
            AnimationState.RUN -> {
                val stride = sin(t * 11.5f)
                CharacterPose(
                    torsoLean = 14f,
                    bobY = abs(stride) * 0.11f,
                    leftArmPitch = stride * 62f,
                    rightArmPitch = -stride * 62f,
                    leftLegPitch = -stride * 58f,
                    rightLegPitch = stride * 58f
                )
            }
            AnimationState.TALK -> {
                val gesture = sin(t * 4.8f)
                CharacterPose(
                    headPitch = sin(t * 3.2f) * 6f + mouthOpen * 4f,
                    headYaw = sin(t * 1.8f) * 9f,
                    bobY = breathe * 0.02f,
                    leftArmPitch = -24f + gesture * 16f,
                    leftArmRoll = 12f,
                    rightArmPitch = -32f - gesture * 18f,
                    rightArmRoll = -14f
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
                    headRoll = sin(t * 4.5f) * 8f,
                    bobY = bounce * 0.12f,
                    leftArmPitch = -135f + sin(t * 6f) * 14f,
                    leftArmRoll = 22f,
                    rightArmPitch = -135f - sin(t * 6f) * 14f,
                    rightArmRoll = -22f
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
                headPitch = 22f,
                headRoll = sin(t * 1.4f) * 5f,
                torsoLean = 12f,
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
                    torsoLean = -10f,
                    bobY = 0.06f + abs(jolt) * 0.03f,
                    leftArmPitch = -108f + jolt * 6f,
                    leftArmRoll = 36f,
                    rightArmPitch = -108f - jolt * 6f,
                    rightArmRoll = -36f
                )
            }
            AnimationState.CONFUSED -> CharacterPose(
                headPitch = 4f,
                headRoll = 16f + sin(t * 2f) * 4f,
                leftArmPitch = -15f,
                leftArmRoll = 10f,
                rightArmPitch = -92f,
                rightArmRoll = -24f
            )
            AnimationState.POINTING -> CharacterPose(
                headYaw = -8f,
                torsoTwist = -12f,
                leftArmPitch = 8f,
                rightArmPitch = -88f + sin(t * 4f) * 5f,
                rightArmRoll = -8f
            )
            AnimationState.WAVING -> CharacterPose(
                headRoll = -6f,
                bobY = breathe * 0.02f,
                leftArmPitch = 5f,
                rightArmPitch = -148f,
                rightArmRoll = -24f + sin(t * 8.5f) * 22f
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
            baseFov = fallbackConfig.fov
        )

        // Smooth transition from previous camera over first 0.55s so cameras never jarringly snap
        val elapsedInEvent = timeSec - activeEv.startTimeSec
        if (activeIdx > 0 && elapsedInEvent in 0f..0.55f) {
            val prevEv = camEvents[activeIdx - 1]
            val prevCam = resolvePresetCamera(
                preset = prevEv.cameraPreset ?: CameraPreset.WIDE,
                movement = prevEv.cameraMovement ?: CameraMovement.STATIC,
                targetName = prevEv.cameraTarget,
                progress = 1f,
                chars = chars,
                baseFov = fallbackConfig.fov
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
        val dist = config.distance.coerceIn(2.2f, 22f)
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
        baseFov: Float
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
            CameraPreset.MEDIUM -> Triple(Vec3(cx * 0.85f, cy + 1.65f, cz + 4.1f), Vec3(cx, cy + 1.42f, cz), 44f)
            CameraPreset.MEDIUM_CLOSE_UP -> Triple(Vec3(cx + 0.35f, cy + 1.72f, cz + 2.95f), Vec3(cx, cy + 1.55f, cz), 40f)
            CameraPreset.CLOSE_UP -> Triple(Vec3(cx + 0.18f, cy + 1.78f, cz + 2.15f), Vec3(cx, cy + 1.66f, cz), 36f)
            CameraPreset.EXTREME_CLOSE_UP -> Triple(Vec3(cx, cy + 1.74f, cz + 1.55f), Vec3(cx, cy + 1.70f, cz), 32f)
            CameraPreset.OVER_THE_SHOULDER -> Triple(Vec3(cx - 1.3f, cy + 1.9f, cz + 2.8f), Vec3(-cx * 0.6f, cy + 1.55f, cz), 42f)
            CameraPreset.POV -> Triple(Vec3(cx, cy + 1.75f, cz + 0.4f), Vec3(-cx, cy + 1.55f, cz - 3.5f), 56f)
            CameraPreset.TRACKING_SHOT -> Triple(Vec3(cx - 1.8f + progress * 1.4f, cy + 2.1f, cz + 5.2f), Vec3(cx, cy + 1.4f, cz), 46f)
        }

        val p = smoothStep(progress)
        when (movement) {
            CameraMovement.ZOOM_IN -> fov = lerp(fov, (fov - 10f).coerceAtLeast(24f), p)
            CameraMovement.ZOOM_OUT -> fov = lerp(fov, (fov + 10f).coerceAtMost(66f), p)
            CameraMovement.PAN_LEFT -> look = look + Vec3(-1.4f * p, 0f, 0f)
            CameraMovement.PAN_RIGHT -> look = look + Vec3(1.4f * p, 0f, 0f)
            CameraMovement.TILT_UP -> look = look + Vec3(0f, 0.9f * p, 0f)
            CameraMovement.TILT_DOWN -> look = look + Vec3(0f, -0.7f * p, 0f)
            CameraMovement.DOLLY_IN -> eye = lerpVec3(eye, look + (eye - look) * 0.72f, p)
            CameraMovement.DOLLY_OUT -> eye = lerpVec3(eye, look + (eye - look) * 1.28f, p)
            CameraMovement.ORBIT -> {
                val rel = eye - look
                val angle = p * 0.65f
                val rx = rel.x * cos(angle) - rel.z * sin(angle)
                val rz = rel.x * sin(angle) + rel.z * cos(angle)
                eye = Vec3(look.x + rx, eye.y, look.z + rz)
            }
            CameraMovement.FOLLOW_CHARACTER, CameraMovement.STATIC -> Unit
        }

        val label = if (targetName != null) "${preset.displayName} · $targetName" else preset.displayName
        return EvaluatedCamera(eye, look, fov.coerceIn(22f, 70f), label)
    }

    fun lightingPresetDefaults(preset: LightingPreset): LightingConfig {
        return when (preset) {
            LightingPreset.DAY -> LightingConfig(
                preset = preset,
                ambientIntensity = 0.68f,
                directionalIntensity = 0.95f,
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
                directionalIntensity = 0.75f,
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
