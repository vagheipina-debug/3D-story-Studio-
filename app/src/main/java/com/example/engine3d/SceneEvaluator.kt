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
import com.example.model.AnimationStyle
import com.example.model.PreviewQuality
import com.example.model.ReactionBubbleType
import com.example.model.RigType
import com.example.model.SceneColorPalette
import com.example.model.SceneProp
import com.example.model.StoryProject
import com.example.model.StyleRenderConfig
import com.example.model.TimelineEvent
import com.example.model.TrackType
import com.example.model.TransitionType
import com.example.model.VfxType
import com.example.model.WeatherPreset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.tan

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
    val rightLegPitch: Float = 0f,
    // Multi-rig procedural channels (monkey tail/scratch, bird wings, jump/snatch arc, vehicle wheels)
    val tailWag: Float = 0f,
    val tailPitch: Float = 0f,
    val wingFlap: Float = 0f,
    val jumpArcY: Float = 0f,
    val headScratch: Float = 0f,
    val wheelSpinDeg: Float = 0f
)

data class CharacterKinematics(
    val worldX: Float,
    val worldY: Float,
    val worldZ: Float,
    val rotationY: Float,
    val velX: Float,
    val velZ: Float,
    val horizontalSpeed: Float,
    val isWalking: Boolean,
    val isRunning: Boolean,
    val stridePhase: Float,
    val activeEvent: TimelineEvent?,
    val lastCompletedAnim: AnimationState?,
    val lastLocomotionEndSec: Float,
    val lastLocomotionAnim: AnimationState?,
    val activeExpr: FacialExpression,
    val activeEasing: AnimationEasing,
    val activeIntensity: Float,
    val holdPose: Boolean,
    val localPoseTime: Float,
    val actionProgress: Float,
    val prevAnim: AnimationState,
    val rawActiveAnim: AnimationState,
    val animBlend: Float,
    val heldItem: String? = null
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
    val mouthOpen: Float,
    val horizontalSpeed: Float = 0f,
    val velX: Float = 0f,
    val velZ: Float = 0f,
    val stridePhase: Float = 0f,
    val isWalking: Boolean = false,
    val isRunning: Boolean = false,
    val rigType: RigType = profile.resolvedRigType,
    val heldItem: String? = null,
    val reactionBubble: ReactionBubbleType = ReactionBubbleType.NONE,
    val reactionBubbleAgeSec: Float = 0.5f
)

data class EvaluatedCamera(
    val eye: Vec3,
    val lookAt: Vec3,
    val fov: Float,
    val label: String,
    val rollDeg: Float = 0f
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
    val vfxParticles: List<VfxParticle3D> = emptyList(),
    val speedLinesIntensity: Float = 0f,
    val activeVfxTypes: Set<VfxType> = emptySet(),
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

    const val WALK_SPEED_THRESHOLD = 1.85f // 0 < speed <= 1.85 u/s -> walk; speed > 1.85 u/s -> run
    const val STOP_SPEED_EPSILON = 0.04f   // Speeds <= 0.04 u/s are treated as arrived / stopped
    const val ARRIVAL_BLEND_SEC = 0.24f    // Smooth blend duration back to idle upon arrival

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

        // 3. Per-Scene Auto-Spawn & Despawn Visibility Filter:
        // Only render characters referenced in the active [SCENE: ...] block (when sceneCharacters is populated)
        // so unused characters from the 100-character pool never stand frozen in the background.
        val activeSceneSet = activeScene?.sceneCharacters?.takeIf { it.isNotEmpty() }
            ?.map { it.lowercase() }?.toSet()
        val sceneVisibleProfiles = project.characters.filter { char ->
            char.visible && (activeSceneSet == null || char.name.lowercase() in activeSceneSet)
        }
        val rawEvaluatedChars = sceneVisibleProfiles.map { char ->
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

        // 5b. Deterministic 3D VFX Particles (run foot dust, sweat, sparks) & Speed Lines overlay
        val vfxState = VfxParticleSystem.evaluate(project, evaluatedChars, timeSec)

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
            vfxParticles = vfxState.particles,
            speedLinesIntensity = vfxState.speedLinesIntensity,
            activeVfxTypes = vfxState.activeVfxTypes,
            transitionFadeAlpha = fadeAlpha,
            selectedCharacterId = selectedCharacterId,
            showGrid = showGrid,
            shadowsEnabled = project.shadowsEnabled
        )
    }

    /**
     * Returns whether [charName] is spawned/active in the scene at [timeSec].
     * Used by ProceduralSfxEngine so hidden/despawned pool characters never trigger footsteps.
     */
    fun isCharacterActiveInScene(project: StoryProject, charName: String, timeSec: Float): Boolean {
        val sceneEvents = project.timelineEvents
            .filter { it.trackType == TrackType.SCENE }
            .sortedBy { it.startTimeSec }
        val activeScene = sceneEvents.lastOrNull { it.startTimeSec <= timeSec } ?: sceneEvents.firstOrNull()
        val activeNames = activeScene?.sceneCharacters
        if (activeNames.isNullOrEmpty()) return true
        return activeNames.any { it.equals(charName, ignoreCase = true) }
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
            // Do not override a moving character's travel heading while walking or running
            if (ch.profile.id == speaker.profile.id || ch.horizontalSpeed > STOP_SPEED_EPSILON || ch.isRunning || ch.isWalking) {
                ch
            } else {
                val dx = speaker.worldX - ch.worldX
                val dz = speaker.worldZ - ch.worldZ
                if (dx * dx + dz * dz < 0.04f) {
                    ch
                } else {
                    val desiredYaw = Math.toDegrees(atan2(dx.toDouble(), dz.toDouble())).toFloat()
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

    /**
     * Pure position sampler used for accurate finite-difference horizontal velocity (distance / deltaTime).
     */
    private fun samplePositionAt(
        char: CharacterProfile,
        charEvents: List<TimelineEvent>,
        t: Float
    ): Vec3 {
        var wx = char.x
        var wy = char.y
        var wz = char.z
        for (ev in charEvents) {
            if (t < ev.startTimeSec) break
            val hasPos = ev.targetX != null || ev.targetY != null || ev.targetZ != null
            if (t >= ev.endTimeSec) {
                if (hasPos) {
                    wx = ev.targetX ?: wx
                    wy = ev.targetY ?: wy
                    wz = ev.targetZ ?: wz
                }
            } else {
                if (hasPos) {
                    val u = ((t - ev.startTimeSec) / ev.durationSec.coerceAtLeast(0.1f)).coerceIn(0f, 1f)
                    val easedU = applyEasing(u, ev.easing)
                    wx = lerp(wx, ev.targetX ?: wx, easedU)
                    wy = lerp(wy, ev.targetY ?: wy, easedU)
                    wz = lerp(wz, ev.targetZ ?: wz, easedU)
                }
                break
            }
        }
        return Vec3(wx, wy, wz)
    }

    /**
     * Velocity-driven locomotion controller shared by SceneEvaluator, VfxParticleSystem, and ProceduralSfxEngine.
     * Computes instantaneous horizontal speed (distance / deltaTime), smoothly rotates Y-axis toward the
     * movement vector, selects idle/walk/run state, and guarantees clean arrival stop when speed == 0.
     */
    fun sampleCharacterKinematics(
        char: CharacterProfile,
        charEvents: List<TimelineEvent>,
        timeSec: Float
    ): CharacterKinematics {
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
        var actionProgress = 0f
        var activeEvent: TimelineEvent? = null
        var lastCompletedAnim: AnimationState? = null
        var lastLocomotionEndSec = -10f
        var lastLocomotionAnim: AnimationState? = null
        var moveElapsedSec = 0f
        var activeHasPosDisplacement = false
        var heldItem: String? = null

        for (ev in charEvents) {
            if (timeSec < ev.startTimeSec) break
            val hasPos = ev.targetX != null || ev.targetY != null || ev.targetZ != null
            if (ev.heldItem != null) {
                heldItem = ev.heldItem
            }
            if (timeSec >= ev.endTimeSec) {
                var movedDistSq = 0f
                if (hasPos) {
                    val nx = ev.targetX ?: wx
                    val ny = ev.targetY ?: wy
                    val nz = ev.targetZ ?: wz
                    val dx = nx - wx
                    val dz = nz - wz
                    movedDistSq = dx * dx + dz * dz
                    if (movedDistSq > 0.0004f) {
                        rotY = Math.toDegrees(atan2(dx.toDouble(), dz.toDouble())).toFloat()
                    }
                    wx = nx; wy = ny; wz = nz
                }
                val completedAnim = ev.animation ?: activeAnim
                lastCompletedAnim = completedAnim
                if (completedAnim == AnimationState.WALK || completedAnim == AnimationState.RUN ||
                    completedAnim == AnimationState.JUMP || completedAnim == AnimationState.SNATCH ||
                    movedDistSq > 0.0025f
                ) {
                    lastLocomotionEndSec = ev.endTimeSec
                    lastLocomotionAnim = if (completedAnim == AnimationState.RUN ||
                        (movedDistSq > 0.0025f && sqrtDist(movedDistSq) / ev.durationSec.coerceAtLeast(0.1f) > WALK_SPEED_THRESHOLD)
                    ) {
                        AnimationState.RUN
                    } else if (completedAnim == AnimationState.JUMP || completedAnim == AnimationState.SNATCH) {
                        completedAnim
                    } else {
                        AnimationState.WALK
                    }
                }
                prevAnim = completedAnim
                activeAnim = completedAnim
                activeExpr = ev.expression ?: activeExpr
                activeEasing = ev.easing
                activeIntensity = ev.movementIntensity
                holdPose = ev.holdPose || ev.easing == AnimationEasing.HOLD
                actionProgress = 1f
                animBlend = 1f
            } else {
                activeEvent = ev
                val dur = ev.durationSec.coerceAtLeast(0.1f)
                val elapsed = (timeSec - ev.startTimeSec).coerceAtLeast(0f)
                val u = (elapsed / dur).coerceIn(0f, 1f)
                val easedU = applyEasing(u, ev.easing)
                if (hasPos) {
                    val nx = ev.targetX ?: wx
                    val ny = ev.targetY ?: wy
                    val nz = ev.targetZ ?: wz
                    val dx = nx - wx
                    val dz = nz - wz
                    val distSq = dx * dx + dz * dz
                    if (distSq > 0.0004f) {
                        activeHasPosDisplacement = true
                        val targetYaw = Math.toDegrees(atan2(dx.toDouble(), dz.toDouble())).toFloat()
                        val turnDur = minOf(0.22f, dur * 0.25f).coerceAtLeast(0.05f)
                        val turnWeight = smoothStep((elapsed / turnDur).coerceIn(0f, 1f))
                        rotY = lerpAngleDeg(rotY, targetYaw, turnWeight)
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
                localPoseTime = elapsed
                actionProgress = u
                moveElapsedSec = elapsed
                val blendDur = if (ev.easing == AnimationEasing.SNAPPY_CARTOON) 0.16f else 0.24f
                animBlend = (elapsed / blendDur).coerceIn(0f, 1f)
                break
            }
        }

        // Compute true horizontal movement speed (distance / deltaTime) via finite difference
        val dt = 1f / 60f
        val (velX, velZ, horizontalSpeed) = if (activeEvent != null && activeHasPosDisplacement) {
            val tA = (timeSec - dt * 0.5f).coerceAtLeast(activeEvent.startTimeSec)
            val tB = (timeSec + dt * 0.5f).coerceAtMost(activeEvent.endTimeSec)
            val span = (tB - tA).coerceAtLeast(0.0001f)
            val pA = samplePositionAt(char, charEvents, tA)
            val pB = samplePositionAt(char, charEvents, tB)
            val vx = (pB.x - pA.x) / span
            val vz = (pB.z - pA.z) / span
            Triple(vx, vz, hypot(vx, vz))
        } else {
            Triple(0f, 0f, 0f)
        }

        // Velocity-driven locomotion state resolution (preserving explicit JUMP / SNATCH leaps)
        val explicitRunActive = activeEvent != null && activeEvent.animation == AnimationState.RUN
        val explicitWalkActive = activeEvent != null && activeEvent.animation == AnimationState.WALK
        val explicitLeapActive = activeEvent != null &&
            (activeEvent.animation == AnimationState.JUMP || activeEvent.animation == AnimationState.SNATCH)
        val isMoving = horizontalSpeed > STOP_SPEED_EPSILON

        val isRunning = when {
            explicitLeapActive -> false
            isMoving && (horizontalSpeed > WALK_SPEED_THRESHOLD || explicitRunActive) -> true
            !activeHasPosDisplacement && explicitRunActive -> true
            else -> false
        }
        val isWalking = when {
            explicitLeapActive || isRunning -> false
            isMoving -> true
            !activeHasPosDisplacement && explicitWalkActive -> true
            else -> false
        }

        val speedMult = char.animationSpeed.coerceIn(0.3f, 2.5f)
        val rigCadenceBoost = when (char.resolvedRigType) {
            RigType.MONKEY -> 1.18f
            RigType.BIRD -> 1.25f
            RigType.QUADRUPED -> 1.10f
            else -> 1.0f
        }
        val stridePhase = when {
            isRunning -> {
                val effectiveRunSpeed = if (isMoving) horizontalSpeed else 2.8f
                val runFreq = (10.6f + (effectiveRunSpeed - WALK_SPEED_THRESHOLD).coerceAtLeast(0f) * 1.15f)
                    .coerceIn(10.6f, 15.8f)
                moveElapsedSec * runFreq * speedMult * rigCadenceBoost
            }
            isWalking -> {
                val effectiveWalkSpeed = if (isMoving) horizontalSpeed else 1.25f
                val walkRatio = (effectiveWalkSpeed / WALK_SPEED_THRESHOLD).coerceIn(0.35f, 1.15f)
                val walkFreq = 4.6f + walkRatio * 3.2f
                moveElapsedSec * walkFreq * speedMult * rigCadenceBoost
            }
            else -> 0f
        }

        return CharacterKinematics(
            worldX = wx,
            worldY = wy,
            worldZ = wz,
            rotationY = rotY,
            velX = velX,
            velZ = velZ,
            horizontalSpeed = horizontalSpeed,
            isWalking = isWalking,
            isRunning = isRunning,
            stridePhase = stridePhase,
            activeEvent = activeEvent,
            lastCompletedAnim = lastCompletedAnim,
            lastLocomotionEndSec = lastLocomotionEndSec,
            lastLocomotionAnim = lastLocomotionAnim,
            activeExpr = activeExpr,
            activeEasing = activeEasing,
            activeIntensity = activeIntensity,
            holdPose = holdPose,
            localPoseTime = localPoseTime,
            actionProgress = actionProgress,
            prevAnim = prevAnim,
            rawActiveAnim = activeAnim,
            animBlend = animBlend,
            heldItem = heldItem
        )
    }

    private fun evaluateCharacter(
        project: StoryProject,
        char: CharacterProfile,
        timeSec: Float,
        audioEngine: AudioStudioEngine?,
        activeDialogue: TimelineEvent?
    ): EvaluatedCharacter {
        val charEvents = project.timelineEvents
            .filter { it.trackType == TrackType.CHARACTER && it.characterName.equals(char.name, ignoreCase = true) }
            .sortedBy { it.startTimeSec }

        val kin = sampleCharacterKinematics(char, charEvents, timeSec)
        val rigType = char.resolvedRigType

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

        // Velocity-driven animation selection:
        // - Running / Walking actively driven by movement velocity
        // - On arrival (speed == 0 after WALK/RUN/JUMP/SNATCH event ends), smoothly blend back to IDLE (or TALK if speaking)
        val settledAfterLocomotion = kin.activeEvent == null &&
            (kin.rawActiveAnim in setOf(AnimationState.WALK, AnimationState.RUN, AnimationState.JUMP, AnimationState.SNATCH) ||
                (kin.lastLocomotionEndSec >= 0f && timeSec >= kin.lastLocomotionEndSec))
        val finalAnim = when {
            kin.isRunning -> AnimationState.RUN
            kin.isWalking -> AnimationState.WALK
            settledAfterLocomotion &&
                kin.rawActiveAnim in setOf(AnimationState.WALK, AnimationState.RUN, AnimationState.JUMP, AnimationState.SNATCH) ->
                if (mouthOpen > 0.12f) AnimationState.TALK else AnimationState.IDLE
            mouthOpen > 0.12f && kin.rawActiveAnim == AnimationState.IDLE -> AnimationState.TALK
            else -> kin.rawActiveAnim
        }

        val speed = char.animationSpeed.coerceIn(0.3f, 2.5f)
        val evalTime = if (kin.holdPose) 0.35f else kin.localPoseTime * speed
        val rawTargetPose = computeRigPose(
            rigType = rigType,
            anim = finalAnim,
            t = evalTime,
            mouthOpen = mouthOpen,
            isRunning = kin.isRunning,
            isWalking = kin.isWalking,
            stridePhase = kin.stridePhase,
            horizontalSpeed = kin.horizontalSpeed,
            actionProgress = kin.actionProgress,
            heldItem = kin.heldItem
        )
        val targetPose = scalePoseIntensity(rawTargetPose, kin.activeIntensity)

        // Smooth blend back to IDLE breathing/subtle sway immediately upon arrival (speed == 0)
        val sinceArrival = timeSec - kin.lastLocomotionEndSec
        val pose = when {
            !kin.isRunning && !kin.isWalking && kin.activeEvent == null &&
                kin.lastLocomotionAnim != null && sinceArrival in 0f..ARRIVAL_BLEND_SEC -> {
                val arrivalWeight = smoothStep((sinceArrival / ARRIVAL_BLEND_SEC).coerceIn(0f, 1f))
                val fromLocomotionPose = computeRigPose(
                    rigType = rigType,
                    anim = kin.lastLocomotionAnim,
                    t = kin.lastLocomotionEndSec * speed,
                    mouthOpen = mouthOpen,
                    isRunning = kin.lastLocomotionAnim == AnimationState.RUN,
                    isWalking = kin.lastLocomotionAnim == AnimationState.WALK,
                    stridePhase = kin.lastLocomotionEndSec * 10f,
                    horizontalSpeed = if (kin.lastLocomotionAnim == AnimationState.RUN) 2.5f else 1.2f,
                    actionProgress = 1f,
                    heldItem = kin.heldItem
                )
                lerpPose(fromLocomotionPose, targetPose, arrivalWeight)
            }
            kin.animBlend < 0.99f && kin.prevAnim != finalAnim -> {
                val prevPose = computeRigPose(
                    rigType = rigType,
                    anim = kin.prevAnim,
                    t = evalTime,
                    mouthOpen = mouthOpen,
                    isRunning = kin.prevAnim == AnimationState.RUN,
                    isWalking = kin.prevAnim == AnimationState.WALK,
                    stridePhase = evalTime * 7f,
                    horizontalSpeed = 1.4f,
                    actionProgress = 0f,
                    heldItem = kin.heldItem
                )
                val blendWeight = applyEasing(kin.animBlend, kin.activeEasing)
                lerpPose(prevPose, targetPose, blendWeight)
            }
            else -> targetPose
        }

        // Resolve floating reaction bubble ("!" / "?" / "!!") from explicit VFX/character events,
        // manual profile selection, or automatic Shorts cues in Noodle-Rig style.
        val explicitReactionEv = project.timelineEvents.lastOrNull {
            it.trackType == TrackType.VFX &&
                it.reactionBubble != null &&
                timeSec >= it.startTimeSec &&
                timeSec <= it.endTimeSec &&
                (it.characterName.equals(char.name, ignoreCase = true) ||
                    (it.characterName == null && activeDialogue?.characterName.equals(char.name, ignoreCase = true)))
        }
        val (resolvedBubble, bubbleAge) = when {
            explicitReactionEv?.reactionBubble != null -> {
                explicitReactionEv.reactionBubble to (timeSec - explicitReactionEv.startTimeSec).coerceAtLeast(0f)
            }
            kin.activeEvent?.reactionBubble != null -> {
                kin.activeEvent.reactionBubble to (timeSec - kin.activeEvent.startTimeSec).coerceAtLeast(0f)
            }
            char.reactionBubble != ReactionBubbleType.NONE -> {
                char.reactionBubble to (timeSec.coerceAtLeast(0f))
            }
            project.styleConfig.animationStyle == AnimationStyle.NOODLE_RIG -> {
                val autoBubble = when {
                    finalAnim == AnimationState.SHOCKED || kin.activeExpr == FacialExpression.SHOCKED ->
                        ReactionBubbleType.EXCLAMATION
                    finalAnim == AnimationState.ANGRY || kin.activeExpr == FacialExpression.ANGRY ->
                        ReactionBubbleType.DOUBLE_EXCLAMATION
                    finalAnim == AnimationState.CONFUSED || finalAnim == AnimationState.THINKING ||
                        kin.activeExpr == FacialExpression.CONFUSED ->
                        ReactionBubbleType.QUESTION
                    else -> ReactionBubbleType.NONE
                }
                val age = kin.activeEvent?.let { (timeSec - it.startTimeSec).coerceAtLeast(0f) } ?: 0.5f
                autoBubble to age
            }
            else -> ReactionBubbleType.NONE to 0f
        }

        return EvaluatedCharacter(
            profile = char,
            worldX = kin.worldX,
            worldY = kin.worldY,
            worldZ = kin.worldZ,
            rotationY = kin.rotationY,
            animation = finalAnim,
            expression = kin.activeExpr,
            pose = pose,
            mouthOpen = mouthOpen,
            horizontalSpeed = kin.horizontalSpeed,
            velX = kin.velX,
            velZ = kin.velZ,
            stridePhase = kin.stridePhase,
            isWalking = kin.isWalking,
            isRunning = kin.isRunning,
            rigType = rigType,
            heldItem = kin.heldItem,
            reactionBubble = resolvedBubble,
            reactionBubbleAgeSec = bubbleAge
        )
    }

    /**
     * Multi-rig animation dispatcher routing each character to its dedicated rig controller:
     * - HUMANOID_R15: velocity-scaled walk/run (12–15° lean), jump/snatch, expressive gestures
     * - MONKEY: crouched idle bounce + head-scratch/tail-sway, fast loping run cycle, jump/snatch leap arc
     * - QUADRUPED: four-legged trot/gallop with spine pitch & tail whip
     * - BIRD: waddle & rapid wing-flap flutter/soar cycle
     * - VEHICLE: continuous wheel roll & chassis suspension bounce
     */
    fun computeRigPose(
        rigType: RigType,
        anim: AnimationState,
        t: Float,
        mouthOpen: Float,
        isRunning: Boolean = anim == AnimationState.RUN,
        isWalking: Boolean = anim == AnimationState.WALK,
        stridePhase: Float = t * if (isRunning) 11.8f else 6.8f,
        horizontalSpeed: Float = if (isRunning) 2.8f else if (isWalking) 1.3f else 0f,
        actionProgress: Float = 0.5f,
        heldItem: String? = null
    ): CharacterPose {
        return when (rigType) {
            RigType.MONKEY -> computeMonkeyPose(
                anim = anim,
                t = t,
                mouthOpen = mouthOpen,
                isRunning = isRunning,
                isWalking = isWalking,
                stridePhase = stridePhase,
                horizontalSpeed = horizontalSpeed,
                actionProgress = actionProgress,
                heldItem = heldItem
            )
            RigType.QUADRUPED -> computeQuadrupedPose(
                anim = anim,
                t = t,
                mouthOpen = mouthOpen,
                isRunning = isRunning,
                isWalking = isWalking,
                stridePhase = stridePhase,
                horizontalSpeed = horizontalSpeed,
                actionProgress = actionProgress
            )
            RigType.BIRD -> computeBirdPose(
                anim = anim,
                t = t,
                mouthOpen = mouthOpen,
                isRunning = isRunning,
                isWalking = isWalking,
                stridePhase = stridePhase,
                horizontalSpeed = horizontalSpeed,
                actionProgress = actionProgress
            )
            RigType.VEHICLE -> computeVehiclePose(
                t = t,
                isRunning = isRunning,
                isWalking = isWalking,
                stridePhase = stridePhase,
                horizontalSpeed = horizontalSpeed
            )
            RigType.HUMANOID_R15 -> {
                val base = when {
                    isRunning -> computeRunPose(stridePhase, horizontalSpeed)
                    isWalking -> computeWalkPose(stridePhase, horizontalSpeed)
                    anim == AnimationState.JUMP -> computeHumanoidJumpPose(actionProgress, t)
                    anim == AnimationState.SNATCH -> computeHumanoidSnatchPose(actionProgress)
                    else -> computePose(anim, t, mouthOpen)
                }
                if (heldItem != null) {
                    base.copy(
                        rightArmPitch = (-64f + base.rightArmPitch * 0.25f).coerceIn(-110f, -32f),
                        rightArmRoll = -12f
                    )
                } else {
                    base
                }
            }
        }
    }

    /**
     * Dedicated MONKEY procedural rig controller (e.g., CHEEKU):
     * - Idle: crouched mischievous bounce, smooth tail sway, periodic head-scratch cycle
     * - Walk: agile low-slung semi-bipedal swagger
     * - Run: fast loping/bounding run cycle (arms & legs pumping forward, torso pitched low 24–28°, tail whipping behind)
     * - Jump / Snatch: high energetic leap arc & forward grab lunge
     */
    fun computeMonkeyPose(
        anim: AnimationState,
        t: Float,
        mouthOpen: Float,
        isRunning: Boolean,
        isWalking: Boolean,
        stridePhase: Float,
        horizontalSpeed: Float,
        actionProgress: Float,
        heldItem: String?
    ): CharacterPose {
        val raw = when {
            isRunning || anim == AnimationState.RUN -> {
                val speedBoost = if (horizontalSpeed > STOP_SPEED_EPSILON) {
                    (horizontalSpeed / 2.6f).coerceIn(0.92f, 1.32f)
                } else 1.05f
                val stride = sin(stridePhase)
                val bound = abs(sin(stridePhase))
                val lowTorsoPitch = (24.5f + (speedBoost - 0.92f) * 9f).coerceIn(24f, 29f)
                CharacterPose(
                    headPitch = -lowTorsoPitch * 0.56f + stride * 4f,
                    headYaw = stride * 7f,
                    torsoLean = lowTorsoPitch,
                    torsoTwist = stride * 14f * speedBoost,
                    bobY = -0.04f + bound * 0.19f * speedBoost,
                    leftArmPitch = (-18f + stride * 78f * speedBoost).coerceIn(-105f, 75f),
                    leftArmRoll = 16f,
                    rightArmPitch = (-18f - stride * 78f * speedBoost).coerceIn(-105f, 75f),
                    rightArmRoll = -16f,
                    leftLegPitch = -stride * 72f * speedBoost,
                    rightLegPitch = stride * 72f * speedBoost,
                    tailWag = sin(stridePhase * 1.35f) * 46f * speedBoost,
                    tailPitch = -24f + cos(stridePhase) * 14f
                )
            }
            isWalking || anim == AnimationState.WALK -> {
                val speedNorm = if (horizontalSpeed > STOP_SPEED_EPSILON) {
                    (horizontalSpeed / WALK_SPEED_THRESHOLD).coerceIn(0.50f, 1.15f)
                } else 0.88f
                val stride = sin(stridePhase)
                CharacterPose(
                    headPitch = -7f,
                    torsoLean = 17.5f * speedNorm,
                    torsoTwist = stride * 10f * speedNorm,
                    bobY = -0.04f + abs(stride) * 0.095f * speedNorm,
                    leftArmPitch = -10f + stride * 50f * speedNorm,
                    leftArmRoll = 14f,
                    rightArmPitch = -10f - stride * 50f * speedNorm,
                    rightArmRoll = -14f,
                    leftLegPitch = -stride * 48f * speedNorm,
                    rightLegPitch = stride * 48f * speedNorm,
                    tailWag = sin(stridePhase) * 28f,
                    tailPitch = -12f + cos(stridePhase) * 8f
                )
            }
            anim == AnimationState.JUMP -> {
                val u = actionProgress.coerceIn(0f, 1f)
                val arc = sin(u * PI.toFloat()).coerceIn(0f, 1f)
                CharacterPose(
                    headPitch = -14f * arc,
                    torsoLean = 16f + (1f - arc) * 14f,
                    bobY = -0.06f * (1f - arc),
                    jumpArcY = arc * 0.98f,
                    leftArmPitch = -126f * arc - 18f * (1f - arc),
                    leftArmRoll = 28f * arc + 10f,
                    rightArmPitch = -126f * arc - 18f * (1f - arc),
                    rightArmRoll = -28f * arc - 10f,
                    leftLegPitch = -54f * arc,
                    rightLegPitch = -42f * arc,
                    tailWag = sin(t * 14f) * 34f,
                    tailPitch = -36f * arc
                )
            }
            anim == AnimationState.SNATCH -> {
                val u = actionProgress.coerceIn(0f, 1f)
                val arc = sin(u * PI.toFloat()).coerceIn(0f, 1f)
                val grabSwipe = sin(u * PI.toFloat() * 1.4f).coerceIn(0f, 1f)
                CharacterPose(
                    headPitch = -10f,
                    torsoLean = 30f * grabSwipe + 12f,
                    torsoTwist = -22f * grabSwipe,
                    jumpArcY = arc * 0.64f,
                    leftArmPitch = 28f * grabSwipe,
                    leftArmRoll = 22f,
                    rightArmPitch = -118f * grabSwipe - 24f,
                    rightArmRoll = -16f,
                    leftLegPitch = -38f * arc,
                    rightLegPitch = 34f * arc,
                    tailWag = sin(t * 16f) * 48f,
                    tailPitch = -30f
                )
            }
            anim == AnimationState.IDLE || anim == AnimationState.STANDING -> {
                // Crouched playful bounce + periodic head-scratch + continuous tail sway
                val bounce = abs(sin(t * 3.1f))
                val cycle = (t % 3.4f) / 3.4f
                val scratchWeight = when {
                    cycle in 0.52f..0.88f -> sin(((cycle - 0.52f) / 0.36f) * PI.toFloat()).coerceIn(0f, 1f)
                    else -> 0f
                }
                val scratchOsc = sin(t * 17f) * 11f * scratchWeight
                CharacterPose(
                    headPitch = -4f + scratchWeight * 10f,
                    headYaw = sin(t * 1.3f) * 10f - scratchWeight * 12f,
                    headRoll = scratchWeight * 14f,
                    torsoLean = 14f,
                    bobY = -0.045f + bounce * 0.045f,
                    leftArmPitch = -14f + sin(t * 2.2f) * 6f,
                    leftArmRoll = 12f,
                    rightArmPitch = lerp(-14f, -134f, scratchWeight) + scratchOsc,
                    rightArmRoll = lerp(-12f, -26f, scratchWeight),
                    leftLegPitch = -8f,
                    rightLegPitch = -8f,
                    tailWag = sin(t * 2.6f) * 24f,
                    tailPitch = -8f + cos(t * 2.1f) * 7f,
                    headScratch = scratchWeight
                )
            }
            else -> {
                val base = computePose(anim, t, mouthOpen)
                base.copy(
                    torsoLean = base.torsoLean + 10f,
                    tailWag = sin(t * 4.2f) * 28f,
                    tailPitch = -12f
                )
            }
        }

        // If carrying an item (e.g., jalebi box), clutch it visibly in the right hand while running/leaping!
        return if (heldItem != null) {
            val strideBob = sin(stridePhase) * 14f
            raw.copy(
                rightArmPitch = (-72f + strideBob).coerceIn(-102f, -44f),
                rightArmRoll = -14f,
                headScratch = 0f
            )
        } else {
            raw
        }
    }

    /**
     * Dedicated QUADRUPED animation controller (Dog, Cat, Lion, Horse, Elephant, etc.):
     * four-legged trot, bounding gallop with spine pitch, tail whip, and leap arc.
     */
    fun computeQuadrupedPose(
        anim: AnimationState,
        t: Float,
        mouthOpen: Float,
        isRunning: Boolean,
        isWalking: Boolean,
        stridePhase: Float,
        horizontalSpeed: Float,
        actionProgress: Float
    ): CharacterPose = when {
        isRunning || anim == AnimationState.RUN -> {
            val boost = if (horizontalSpeed > STOP_SPEED_EPSILON) (horizontalSpeed / 2.6f).coerceIn(0.9f, 1.3f) else 1.0f
            val stride = sin(stridePhase)
            CharacterPose(
                headPitch = -6f + cos(stridePhase) * 7f,
                torsoLean = stride * 13.5f * boost,
                torsoTwist = stride * 6f,
                bobY = abs(stride) * 0.16f * boost,
                leftArmPitch = stride * 62f * boost,
                rightArmPitch = -stride * 62f * boost,
                leftLegPitch = -stride * 66f * boost,
                rightLegPitch = stride * 66f * boost,
                tailWag = sin(stridePhase * 1.35f) * 40f,
                tailPitch = -14f + cos(stridePhase) * 10f
            )
        }
        isWalking || anim == AnimationState.WALK -> {
            val norm = if (horizontalSpeed > STOP_SPEED_EPSILON) (horizontalSpeed / WALK_SPEED_THRESHOLD).coerceIn(0.45f, 1.15f) else 0.85f
            val stride = sin(stridePhase)
            CharacterPose(
                torsoLean = stride * 5.5f * norm,
                bobY = abs(stride) * 0.065f * norm,
                leftArmPitch = stride * 36f * norm,
                rightArmPitch = -stride * 36f * norm,
                leftLegPitch = -stride * 40f * norm,
                rightLegPitch = stride * 40f * norm,
                tailWag = sin(stridePhase) * 24f
            )
        }
        anim == AnimationState.JUMP || anim == AnimationState.SNATCH -> {
            val arc = sin(actionProgress.coerceIn(0f, 1f) * PI.toFloat()).coerceIn(0f, 1f)
            CharacterPose(
                headPitch = -10f * arc,
                torsoLean = -16f * arc,
                jumpArcY = arc * 0.78f,
                leftLegPitch = -46f * arc,
                rightLegPitch = 42f * arc,
                tailWag = sin(t * 12f) * 32f
            )
        }
        else -> {
            val breathe = sin(t * 2.4f)
            CharacterPose(
                headPitch = sin(t * 1.8f) * 4f + mouthOpen * 6f,
                headYaw = sin(t * 1.1f) * 12f,
                bobY = breathe * 0.022f,
                tailWag = sin(t * 3.8f) * 22f
            )
        }
    }

    /**
     * Dedicated BIRD animation controller (Duck, Chicken, Eagle, Penguin, Owl):
     * continuous wing-flap cycles, waddling walk, fluttering dash, and takeoff soar arc.
     */
    fun computeBirdPose(
        anim: AnimationState,
        t: Float,
        mouthOpen: Float,
        isRunning: Boolean,
        isWalking: Boolean,
        stridePhase: Float,
        horizontalSpeed: Float,
        actionProgress: Float
    ): CharacterPose = when {
        isRunning || anim == AnimationState.RUN -> {
            val stride = sin(stridePhase)
            val flap = abs(sin(stridePhase * 1.5f))
            CharacterPose(
                headPitch = -8f,
                torsoLean = 18f,
                torsoTwist = stride * 10f,
                bobY = 0.07f + flap * 0.16f,
                leftLegPitch = -stride * 44f,
                rightLegPitch = stride * 44f,
                wingFlap = 24f + flap * 58f
            )
        }
        isWalking || anim == AnimationState.WALK -> {
            val stride = sin(stridePhase)
            CharacterPose(
                headRoll = stride * 7f,
                torsoLean = 7f,
                torsoTwist = stride * 12f,
                bobY = abs(stride) * 0.06f,
                leftLegPitch = -stride * 34f,
                rightLegPitch = stride * 34f,
                wingFlap = 16f + abs(stride) * 20f
            )
        }
        anim == AnimationState.JUMP || anim == AnimationState.SNATCH -> {
            val arc = sin(actionProgress.coerceIn(0f, 1f) * PI.toFloat()).coerceIn(0f, 1f)
            CharacterPose(
                torsoLean = 14f * arc,
                jumpArcY = arc * 1.12f,
                leftLegPitch = 28f * arc,
                rightLegPitch = 28f * arc,
                wingFlap = 26f + abs(sin(t * 16f)) * 56f
            )
        }
        else -> {
            val breathe = sin(t * 2.8f)
            CharacterPose(
                headPitch = sin(t * 2.2f) * 5f + mouthOpen * 6f,
                headYaw = sin(t * 1.2f) * 14f,
                bobY = breathe * 0.02f,
                wingFlap = 10f + abs(sin(t * 2.4f)) * 10f
            )
        }
    }

    /**
     * Dedicated VEHICLE rig controller (Auto Rickshaw, Scooter, Police Car):
     * chassis suspension bounce, wheel rotation, and acceleration pitch.
     */
    fun computeVehiclePose(
        t: Float,
        isRunning: Boolean,
        isWalking: Boolean,
        stridePhase: Float,
        horizontalSpeed: Float
    ): CharacterPose = when {
        isRunning || isWalking -> {
            val speed = horizontalSpeed.coerceAtLeast(if (isRunning) 3.0f else 1.2f)
            CharacterPose(
                torsoLean = if (isRunning) -3.5f else -1.5f,
                bobY = abs(sin(stridePhase * 1.8f)) * (if (isRunning) 0.045f else 0.022f),
                wheelSpinDeg = (stridePhase * 72f * (speed / 2.2f)) % 360f
            )
        }
        else -> CharacterPose(
            bobY = sin(t * 24f) * 0.008f
        )
    }

    private fun computeHumanoidJumpPose(actionProgress: Float, t: Float): CharacterPose {
        val arc = sin(actionProgress.coerceIn(0f, 1f) * PI.toFloat()).coerceIn(0f, 1f)
        return CharacterPose(
            headPitch = -8f * arc,
            torsoLean = 8f * arc,
            jumpArcY = arc * 0.84f,
            leftArmPitch = -132f * arc + sin(t * 8f) * 8f,
            leftArmRoll = 26f * arc + 6f,
            rightArmPitch = -132f * arc - sin(t * 8f) * 8f,
            rightArmRoll = -26f * arc - 6f,
            leftLegPitch = -36f * arc,
            rightLegPitch = 28f * arc
        )
    }

    private fun computeHumanoidSnatchPose(actionProgress: Float): CharacterPose {
        val u = actionProgress.coerceIn(0f, 1f)
        val lunge = sin(u * PI.toFloat()).coerceIn(0f, 1f)
        return CharacterPose(
            torsoLean = 22f * lunge,
            torsoTwist = -18f * lunge,
            jumpArcY = lunge * 0.24f,
            leftArmPitch = 22f * lunge,
            rightArmPitch = -102f * lunge,
            rightArmRoll = -12f,
            leftLegPitch = 18f * lunge,
            rightLegPitch = -22f * lunge
        )
    }

    /**
     * Velocity-scaled walk cycle: arm/leg swing amplitude scales smoothly with horizontal speed.
     */
    fun computeWalkPose(stridePhase: Float, horizontalSpeed: Float): CharacterPose {
        val speedNorm = if (horizontalSpeed > STOP_SPEED_EPSILON) {
            (horizontalSpeed / WALK_SPEED_THRESHOLD).coerceIn(0.45f, 1.15f)
        } else 0.85f
        val stride = sin(stridePhase)
        val armSwing = 38f * speedNorm
        val legSwing = 42f * speedNorm
        return CharacterPose(
            torsoLean = 5.5f * speedNorm,
            torsoTwist = stride * 6.5f * speedNorm,
            bobY = abs(stride) * 0.068f * speedNorm,
            leftArmPitch = stride * armSwing,
            leftArmRoll = 7f,
            rightArmPitch = -stride * armSwing,
            rightArmRoll = -7f,
            leftLegPitch = -stride * legSwing,
            rightLegPitch = stride * legSwing
        )
    }

    /**
     * Velocity-scaled run cycle: faster arm/leg stride, ~13.5° forward torso lean (12–15°), and vertical bounce.
     */
    fun computeRunPose(stridePhase: Float, horizontalSpeed: Float): CharacterPose {
        val speedBoost = if (horizontalSpeed > STOP_SPEED_EPSILON) {
            (horizontalSpeed / 2.6f).coerceIn(0.88f, 1.25f)
        } else 1.0f
        val stride = sin(stridePhase)
        val leanDeg = (12.5f + (speedBoost - 0.88f) * 6.5f).coerceIn(12f, 15f)
        return CharacterPose(
            headPitch = -leanDeg * 0.45f, // Keeps eyes looking ahead while torso leans forward
            torsoLean = leanDeg,
            torsoTwist = stride * 11f * speedBoost,
            bobY = abs(stride) * 0.125f * speedBoost,
            leftArmPitch = stride * 68f * speedBoost,
            leftArmRoll = 12f,
            rightArmPitch = -stride * 68f * speedBoost,
            rightArmRoll = -12f,
            leftLegPitch = -stride * 64f * speedBoost,
            rightLegPitch = stride * 64f * speedBoost
        )
    }

    private fun sqrtDist(distSq: Float): Float = kotlin.math.sqrt(distSq.coerceAtLeast(0f))

    fun lerpAngleDeg(fromDeg: Float, toDeg: Float, t: Float): Float {
        val diff = ((toDeg - fromDeg + 540f) % 360f) - 180f
        return fromDeg + diff * t.coerceIn(0f, 1f)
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
            rightLegPitch = pose.rightLegPitch * intensity,
            tailWag = pose.tailWag * intensity,
            tailPitch = pose.tailPitch * intensity,
            wingFlap = pose.wingFlap * intensity,
            jumpArcY = pose.jumpArcY,
            headScratch = pose.headScratch,
            wheelSpinDeg = pose.wheelSpinDeg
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
            AnimationState.JUMP -> computeHumanoidJumpPose(abs(sin(t * 3.0f)), t)
            AnimationState.SNATCH -> computeHumanoidSnatchPose(abs(sin(t * 3.5f)))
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
        rightLegPitch = lerp(a.rightLegPitch, b.rightLegPitch, t),
        tailWag = lerp(a.tailWag, b.tailWag, t),
        tailPitch = lerp(a.tailPitch, b.tailPitch, t),
        wingFlap = lerp(a.wingFlap, b.wingFlap, t),
        jumpArcY = lerp(a.jumpArcY, b.jumpArcY, t),
        headScratch = lerp(a.headScratch, b.headScratch, t),
        wheelSpinDeg = lerp(a.wheelSpinDeg, b.wheelSpinDeg, t)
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
        val elapsedInEvent = (timeSec - activeEv.startTimeSec).coerceAtLeast(0f)
        val localProgress = (elapsedInEvent / activeEv.durationSec.coerceAtLeast(0.2f)).coerceIn(0f, 1f)
        val isWhipShot = activeEv.cameraPreset == CameraPreset.WHIP_PAN || activeEv.cameraMovement == CameraMovement.WHIP_PAN

        val currentCam = resolvePresetCamera(
            preset = activeEv.cameraPreset ?: CameraPreset.WIDE,
            movement = activeEv.cameraMovement ?: CameraMovement.STATIC,
            targetName = activeEv.cameraTarget,
            progress = localProgress,
            elapsedSec = elapsedInEvent,
            hasPreviousShot = activeIdx > 0,
            chars = chars,
            baseFov = activeEv.cameraFov ?: fallbackConfig.fov,
            speed = activeEv.cameraSpeed,
            zoom = activeEv.cameraZoom,
            rotationDeg = activeEv.cameraRotationDeg
        )

        if (activeIdx > 0) {
            val transitionDur = if (isWhipShot) 0.28f else 0.55f
            if (elapsedInEvent in 0f..transitionDur) {
                val prevEv = camEvents[activeIdx - 1]
                val prevCam = resolvePresetCamera(
                    preset = prevEv.cameraPreset ?: CameraPreset.WIDE,
                    movement = prevEv.cameraMovement ?: CameraMovement.STATIC,
                    targetName = prevEv.cameraTarget,
                    progress = 1f,
                    elapsedSec = prevEv.durationSec,
                    hasPreviousShot = activeIdx > 1,
                    chars = chars,
                    baseFov = prevEv.cameraFov ?: fallbackConfig.fov,
                    speed = prevEv.cameraSpeed,
                    zoom = prevEv.cameraZoom,
                    rotationDeg = prevEv.cameraRotationDeg
                )
                val u = (elapsedInEvent / transitionDur).coerceIn(0f, 1f)
                val blend = if (isWhipShot) cubicEaseInOut(u) else smoothStep(u)
                val whipRoll = if (isWhipShot) {
                    val dirSign = if (currentCam.lookAt.x >= prevCam.lookAt.x) 1f else -1f
                    sin(u * PI.toFloat()) * 8.5f * dirSign
                } else 0f
                return EvaluatedCamera(
                    eye = lerpVec3(prevCam.eye, currentCam.eye, blend),
                    lookAt = lerpVec3(prevCam.lookAt, currentCam.lookAt, blend),
                    fov = lerp(prevCam.fov, currentCam.fov, blend),
                    label = currentCam.label,
                    rollDeg = lerp(prevCam.rollDeg, currentCam.rollDeg, blend) + whipRoll
                )
            }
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
        val manualRoll = if (config.preset == CameraPreset.DUTCH_TILT || config.movement == CameraMovement.DUTCH_TILT) 13f else 0f
        return EvaluatedCamera(eye, focus, config.fov, "${config.preset.displayName} (Orbit)", rollDeg = manualRoll)
    }

    private fun resolvePresetCamera(
        preset: CameraPreset,
        movement: CameraMovement,
        targetName: String?,
        progress: Float,
        elapsedSec: Float = progress * 2.5f,
        hasPreviousShot: Boolean = false,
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
        var rollDeg = 0f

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
            CameraPreset.WHIP_PAN -> Triple(Vec3(cx + 0.28f, cy + 1.74f, cz + 2.85f), Vec3(cx, cy + 1.58f, cz), 38f)
            CameraPreset.DOLLY_ZOOM -> Triple(Vec3(cx + 0.16f, cy + 1.72f, cz + 2.55f), Vec3(cx, cy + 1.60f, cz), 56f)
            CameraPreset.CRANE_DOWN -> Triple(Vec3(cx - 1.2f, cy + 6.2f, cz + 9.8f), Vec3(cx, cy + 1.55f, cz), 54f)
            CameraPreset.DUTCH_TILT -> {
                rollDeg = 13.0f
                Triple(Vec3(cx + 0.38f, cy + 1.52f, cz + 2.85f), Vec3(cx, cy + 1.58f, cz), 39f)
            }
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
        val effectiveMove = when {
            movement != CameraMovement.STATIC -> movement
            preset == CameraPreset.CRANE_DOWN -> CameraMovement.CRANE_DOWN
            preset == CameraPreset.DOLLY_ZOOM -> CameraMovement.DOLLY_ZOOM
            preset == CameraPreset.WHIP_PAN -> CameraMovement.WHIP_PAN
            preset == CameraPreset.DUTCH_TILT -> CameraMovement.DUTCH_TILT
            else -> movement
        }

        when (effectiveMove) {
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
            CameraMovement.WHIP_PAN -> {
                // Fast 0.28s whip-snap with roll impulse when standalone, plus subtle living settle drift after lock
                if (!hasPreviousShot) {
                    val whipU = (elapsedSec / 0.28f).coerceIn(0f, 1f)
                    val easedWhip = cubicEaseInOut(whipU)
                    val sweepStartOffset = if (cx >= 0f) -2.9f else 2.9f
                    val remainingSweep = lerp(sweepStartOffset, 0f, easedWhip)
                    look = look + Vec3(remainingSweep, 0f, 0f)
                    eye = eye + Vec3(remainingSweep * 0.35f, 0f, 0f)
                    rollDeg += sin(whipU * PI.toFloat()) * 8.5f * (if (cx >= 0f) 1f else -1f)
                }
                // Subtle micro push-in after whip settles so the frame stays alive
                eye = lerpVec3(eye, look + (eye - look) * 0.92f, p)
            }
            CameraMovement.DOLLY_ZOOM -> {
                // Classic Hitchcock Vertigo effect: narrow FOV while pulling camera back proportionally
                // so target stays roughly constant height while background perspective warps dramatically.
                val startFov = fov.coerceIn(48f, 62f)
                val endFov = 25f
                val curFov = lerp(startFov, endFov, p)
                val tanStart = tan(Math.toRadians(startFov * 0.5)).toFloat().coerceAtLeast(0.15f)
                val tanCur = tan(Math.toRadians(curFov * 0.5)).toFloat().coerceAtLeast(0.15f)
                val distScale = (tanStart / tanCur).coerceIn(1.0f, 2.6f)
                eye = look + (eye - look) * distScale
                fov = curFov
                rollDeg += lerp(0f, 3.8f, p)
            }
            CameraMovement.CRANE_DOWN -> {
                // Sweeping vertical crane-down establishing arc from high wide overlook down to hero eye-level
                val startEye = if (preset == CameraPreset.CRANE_DOWN) eye else Vec3(eye.x - 0.8f, maxOf(eye.y + 3.6f, cy + 5.8f), eye.z + 3.6f)
                val endEye = Vec3(cx + 0.15f, cy + 1.85f, cz + 5.0f)
                val endLook = Vec3(cx, cy + 1.48f, cz)
                eye = lerpVec3(startEye, endEye, p)
                look = lerpVec3(look, endLook, p)
                fov = lerp(fov.coerceAtLeast(50f), 43f, p)
            }
            CameraMovement.DUTCH_TILT -> {
                // Canted horizon (~13° roll) with slow dramatic push-in tension
                rollDeg = if (abs(rollDeg) < 0.5f) lerp(6f, 13.5f, p) else lerp(rollDeg * 0.78f, rollDeg * 1.08f, p)
                eye = lerpVec3(eye, look + (eye - look) * 0.86f, p)
            }
            CameraMovement.FOLLOW_CHARACTER, CameraMovement.STATIC -> Unit
        }

        val moveSuffix = if (movement != CameraMovement.STATIC && movement.displayName != preset.displayName) " · ${movement.displayName}" else ""
        val label = if (targetName != null) "${preset.displayName} → $targetName$moveSuffix" else "${preset.displayName}$moveSuffix"
        return EvaluatedCamera(eye, look, fov.coerceIn(22f, 70f), label, rollDeg = rollDeg)
    }

    private fun cubicEaseInOut(x: Float): Float {
        val t = x.coerceIn(0f, 1f)
        return if (t < 0.5f) 4f * t * t * t else 1f - (-2f * t + 2f).let { it * it * it } / 2f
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
