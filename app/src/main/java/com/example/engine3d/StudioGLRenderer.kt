package com.example.engine3d

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.model.AccessoryType
import com.example.model.AnimationStyle
import com.example.model.CharacterProfile
import com.example.model.CharacterSpecies
import com.example.model.EnvironmentPreset
import com.example.model.EyeStyle
import com.example.model.FacialExpression
import com.example.model.HairStyle
import com.example.model.HeldPropType
import com.example.model.LightingPreset
import com.example.model.MouthStyle
import com.example.model.OutfitBottomStyle
import com.example.model.OutfitTopStyle
import com.example.model.PreviewQuality
import com.example.model.ReactionBubbleType
import com.example.model.RigType
import com.example.model.StyleRenderConfig
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.atomic.AtomicReference
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Hardware-accelerated OpenGL ES 2.0 renderer supporting:
 * - STYLE A: Stylized Low-Poly / Blocky 3D (exaggerated cartoon proportions, soft-gradient + rim lighting)
 * - STYLE B: 2.5D Layered / Cutout (multi-plane parallax depth, subtle character turnout & framing layers)
 * - STYLE C: Cel-Shaded / Toon 3D (stepped cel shading, specular highlights & distance-compensated dark ink outlines)
 * Powers both live GLSurfaceView preview and deterministic offline MP4 export identically.
 */
class StudioGLRenderer(
    private val turntableMode: Boolean = false
) : GLSurfaceView.Renderer {

    private val frameRef = AtomicReference<EvaluatedSceneFrame?>()
    private val previewCharacterRef = AtomicReference<CharacterProfile?>()
    private val previewStyleRef = AtomicReference(StyleRenderConfig())

    @Volatile var turntableYawDeg: Float = 22f
    @Volatile var turntableZoom: Float = 3.5f
    @Volatile var turntableTimeSec: Float = 0f

    private var viewportWidth = 720
    private var viewportHeight = 1280

    private enum class MeshShape { CUBE, SPHERE, CYLINDER }

    private var boxProgram = 0
    private var outlineProgram = 0
    private var skyProgram = 0
    private var cubeBuffer: FloatBuffer? = null
    private var sphereBuffer: FloatBuffer? = null
    private var sphereVertexCount = 0
    private var cylinderBuffer: FloatBuffer? = null
    private var cylinderVertexCount = 0
    private var quadBuffer: FloatBuffer? = null
    private var activeMeshShape = MeshShape.CUBE
    private var currentCamEye = Vec3(0f, 2f, 7f)

    private var cachedEnvPreset: EnvironmentPreset? = null
    private var cachedEnvParts: List<BoxPart> = emptyList()
    private var cachedForegroundParts: List<BoxPart> = emptyList()

    private val viewMatrix = FloatArray(16)
    private val projMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val normalMatrix = FloatArray(16)

    // Main stylized/toon shader handles
    private var aPos = 0
    private var aNormal = 0
    private var uMvp = 0
    private var uModel = 0
    private var uColor = 0
    private var uEmissive = 0
    private var uLightDir = 0
    private var uLightColor = 0
    private var uAmbient = 0
    private var uFogColor = 0
    private var uFogDensity = 0
    private var uCameraPos = 0
    private var uStyleMode = 0
    private var uToonIntensity = 0
    private var uShadowIntensity = 0
    private var uFlatShading = 0
    private var uSpecularBoost = 0

    // Distance-compensated inverted-hull outline shader handles
    private var outAPos = 0
    private var outANormal = 0
    private var outUMvp = 0
    private var outUColor = 0
    private var outUWidth = 0

    // Sky shader handles
    private var skyAPos = 0
    private var skyTopColor = 0
    private var skyBottomColor = 0
    private var skyFadeAlpha = 0

    // Per-frame active outline state (avoids redundant state changes)
    private var outlinePassActive = false
    private var currentOutlineWidth = 0.012f
    private var outlineR = 0.07f
    private var outlineG = 0.08f
    private var outlineB = 0.12f

    fun updateFrame(frame: EvaluatedSceneFrame) {
        frameRef.set(frame)
    }

    fun updatePreviewCharacter(char: CharacterProfile?, style: StyleRenderConfig = StyleRenderConfig()) {
        previewCharacterRef.set(char)
        previewStyleRef.set(style)
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        initGLResources()
    }

    fun initGLResources() {
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthFunc(GLES20.GL_LEQUAL)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glClearColor(0.043f, 0.051f, 0.071f, 1f)

        boxProgram = createProgram(BOX_VERTEX_SHADER, BOX_FRAGMENT_SHADER)
        aPos = GLES20.glGetAttribLocation(boxProgram, "aPosition")
        aNormal = GLES20.glGetAttribLocation(boxProgram, "aNormal")
        uMvp = GLES20.glGetUniformLocation(boxProgram, "uMVP")
        uModel = GLES20.glGetUniformLocation(boxProgram, "uModel")
        uColor = GLES20.glGetUniformLocation(boxProgram, "uColor")
        uEmissive = GLES20.glGetUniformLocation(boxProgram, "uEmissive")
        uLightDir = GLES20.glGetUniformLocation(boxProgram, "uLightDir")
        uLightColor = GLES20.glGetUniformLocation(boxProgram, "uLightColor")
        uAmbient = GLES20.glGetUniformLocation(boxProgram, "uAmbient")
        uFogColor = GLES20.glGetUniformLocation(boxProgram, "uFogColor")
        uFogDensity = GLES20.glGetUniformLocation(boxProgram, "uFogDensity")
        uCameraPos = GLES20.glGetUniformLocation(boxProgram, "uCameraPos")
        uStyleMode = GLES20.glGetUniformLocation(boxProgram, "uStyleMode")
        uToonIntensity = GLES20.glGetUniformLocation(boxProgram, "uToonIntensity")
        uShadowIntensity = GLES20.glGetUniformLocation(boxProgram, "uShadowIntensity")
        uFlatShading = GLES20.glGetUniformLocation(boxProgram, "uFlatShading")
        uSpecularBoost = GLES20.glGetUniformLocation(boxProgram, "uSpecularBoost")

        outlineProgram = createProgram(OUTLINE_VERTEX_SHADER, OUTLINE_FRAGMENT_SHADER)
        outAPos = GLES20.glGetAttribLocation(outlineProgram, "aPosition")
        outANormal = GLES20.glGetAttribLocation(outlineProgram, "aNormal")
        outUMvp = GLES20.glGetUniformLocation(outlineProgram, "uMVP")
        outUColor = GLES20.glGetUniformLocation(outlineProgram, "uOutlineColor")
        outUWidth = GLES20.glGetUniformLocation(outlineProgram, "uOutlineWidth")

        skyProgram = createProgram(SKY_VERTEX_SHADER, SKY_FRAGMENT_SHADER)
        skyAPos = GLES20.glGetAttribLocation(skyProgram, "aPosition")
        skyTopColor = GLES20.glGetUniformLocation(skyProgram, "uTopColor")
        skyBottomColor = GLES20.glGetUniformLocation(skyProgram, "uBottomColor")
        skyFadeAlpha = GLES20.glGetUniformLocation(skyProgram, "uFadeAlpha")

        cubeBuffer = createFloatBuffer(UNIT_CUBE_VERTICES)
        val sphereVerts = buildUnitSphereVertices(slices = 14, stacks = 10)
        sphereVertexCount = sphereVerts.size / 6
        sphereBuffer = createFloatBuffer(sphereVerts)
        val cylVerts = buildUnitCylinderVertices(sides = 10)
        cylinderVertexCount = cylVerts.size / 6
        cylinderBuffer = createFloatBuffer(cylVerts)
        quadBuffer = createFloatBuffer(FULLSCREEN_QUAD)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        resize(width, height)
    }

    fun resize(width: Int, height: Int) {
        viewportWidth = width.coerceAtLeast(1)
        viewportHeight = height.coerceAtLeast(1)
        GLES20.glViewport(0, 0, viewportWidth, viewportHeight)
    }

    override fun onDrawFrame(gl: GL10?) {
        if (turntableMode) {
            turntableTimeSec += 0.016f
            drawCharacterTurntable()
        } else {
            val frame = frameRef.get() ?: return
            renderSceneFrame(frame)
        }
    }

    fun renderSceneFrame(frame: EvaluatedSceneFrame) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        val style = frame.styleConfig
        val quality = frame.previewQuality
        val is25D = style.animationStyle == AnimationStyle.LAYERED_2_5D
        val isToon = style.animationStyle == AnimationStyle.CEL_TOON_3D
        val isNoodleRig = style.animationStyle == AnimationStyle.NOODLE_RIG

        val (topSky, bottomSky, lightDir, lightCol) = resolveAtmosphere(frame)
        drawSkyGradient(topSky, bottomSky, 0f)

        val aspect = viewportWidth.toFloat() / viewportHeight.toFloat()
        Matrix.perspectiveM(projMatrix, 0, frame.camera.fov, aspect, 0.2f, 95f)
        currentCamEye = frame.camera.eye
        Matrix.setLookAtM(
            viewMatrix, 0,
            frame.camera.eye.x, frame.camera.eye.y, frame.camera.eye.z,
            frame.camera.lookAt.x, frame.camera.lookAt.y, frame.camera.lookAt.z,
            0f, 1f, 0f
        )
        // Support motivated camera roll (Dutch Tilt & Whip Pan snap-roll impulse)
        if (abs(frame.camera.rollDeg) > 0.01f) {
            val rollMat = FloatArray(16)
            val rolledView = FloatArray(16)
            Matrix.setIdentityM(rollMat, 0)
            Matrix.rotateM(rollMat, 0, frame.camera.rollDeg, 0f, 0f, 1f)
            Matrix.multiplyMM(rolledView, 0, rollMat, 0, viewMatrix, 0)
            System.arraycopy(rolledView, 0, viewMatrix, 0, 16)
        }
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        // Configure main shader uniforms according to Animation Style & Performance Mode
        val styleModeFloat = when (style.animationStyle) {
            AnimationStyle.LOW_POLY_3D -> 0f
            AnimationStyle.LAYERED_2_5D -> 1f
            AnimationStyle.CEL_TOON_3D -> 2f
            AnimationStyle.NOODLE_RIG -> 3f
            AnimationStyle.SOFT_SMOOTH_3D -> 0f
            AnimationStyle.STOP_MOTION_12FPS -> 2f
            AnimationStyle.NEON_GLOW_3D -> 2f
        }
        val effectiveToon = when {
            isNoodleRig -> 0.85f
            quality == PreviewQuality.LOW && !isToon -> 0f
            isToon -> style.toonShadingIntensity.coerceIn(0.45f, 1f)
            else -> style.toonShadingIntensity * 0.6f
        }
        val effectiveLightScale = style.lightingIntensity.coerceIn(0.4f, 1.6f)
        val effectiveSpecular = when {
            isNoodleRig -> 0f // Flat matte cartoon look — zero plastic gloss
            quality == PreviewQuality.LOW -> 0f
            quality == PreviewQuality.MEDIUM -> if (isToon) 0.26f else 0.14f
            else -> if (isToon) 0.42f else 0.24f
        }
        val effectiveFlat = if (!isNoodleRig && (style.flatShadingEnabled || quality == PreviewQuality.LOW)) 1f else 0f

        configureMainShader(
            lightDir = lightDir,
            lightCol = lightCol,
            dirIntensity = frame.lighting.directionalIntensity * effectiveLightScale,
            ambient = (frame.lighting.ambientIntensity * (0.85f + 0.15f * effectiveLightScale)).coerceIn(0.2f, 1.0f),
            fogColor = bottomSky,
            fogDensity = if (is25D) frame.lighting.fogDensity * 0.85f else frame.lighting.fogDensity,
            camPos = frame.camera.eye,
            styleMode = styleModeFloat,
            toonIntensity = effectiveToon,
            shadowIntensity = style.shadowIntensity.coerceIn(0.1f, 1f),
            flatShading = effectiveFlat,
            specularBoost = effectiveSpecular
        )

        // Configure outline parameters (Noodle-Rig uses warm dark-brown ink #2A1612 on characters, no ink on props)
        val drawCharOutlines = style.outlinesEnabled || isToon || isNoodleRig
        val drawPropOutlines = !isNoodleRig && drawCharOutlines && quality != PreviewQuality.LOW && (isToon || style.outlineThickness >= 0.8f)
        val effectiveOutlineHex = if (isNoodleRig && style.outlineColorHex.equals("#12151E", ignoreCase = true)) {
            NOODLE_DARK_BROWN_INK_HEX
        } else {
            style.outlineColorHex
        }
        val (oR, oG, oB) = WorldGeometry.hexToRgb(effectiveOutlineHex, Triple(0.165f, 0.086f, 0.071f))
        outlineR = oR; outlineG = oG; outlineB = oB
        val qualityThicknessScale = if (quality == PreviewQuality.LOW) 0.8f else 1.0f
        val noodleScale = if (isNoodleRig) 1.18f else 1.0f
        currentOutlineWidth = (0.0085f * style.outlineThickness.coerceIn(0.35f, 2.2f) * qualityThicknessScale * noodleScale)

        // 1. Environment Geometry (cached per preset, with custom Ground/Backdrop color overrides & 2.5D parallax)
        if (cachedEnvPreset != frame.environment) {
            cachedEnvPreset = frame.environment
            cachedEnvParts = WorldGeometry.buildEnvironment(frame.environment)
            cachedForegroundParts = WorldGeometry.build25DForegroundFrame(frame.environment)
        }
        val groundOverride = frame.lighting.groundColorHex?.let { WorldGeometry.hexToRgb(it) }
        val backdropOverride = frame.lighting.backgroundColorHex?.let { WorldGeometry.hexToRgb(it) }
        val camParallaxX = frame.camera.eye.x * 0.28f * style.parallaxStrength.coerceIn(0f, 1.8f)
        val camParallaxY = (frame.camera.eye.y - 2.4f) * 0.08f * style.parallaxStrength.coerceIn(0f, 1.8f)

        for (part in cachedEnvParts) {
            if (quality == PreviewQuality.LOW && part.role == PartRole.DETAIL) continue
            drawEnvironmentBoxPart(part, is25D, camParallaxX, camParallaxY, groundOverride, backdropOverride)
        }

        // 2. Subtle Studio Floor Grid when enabled
        if (frame.showGrid) {
            drawStudioGrid()
        }

        // 3. User-placed Props
        for (prop in frame.props) {
            val parts = WorldGeometry.buildPropParts(prop)
            for (part in parts) {
                drawPropPart(prop.x, prop.y, prop.z, prop.rotationY, part, is25D, drawPropOutlines)
            }
        }

        // 4. Articulated Stylized Characters (with optional inverted-hull outlines & reaction bubbles)
        val shadowsOn = frame.shadowsEnabled && quality != PreviewQuality.LOW
        for (ec in frame.characters) {
            drawEvaluatedCharacter(
                ec = ec,
                shadowsEnabled = shadowsOn,
                shadowStrength = style.shadowIntensity,
                isSelected = ec.profile.id == frame.selectedCharacterId,
                is25D = is25D,
                isNoodleRig = isNoodleRig,
                drawOutlines = drawCharOutlines
            )
            if (ec.reactionBubble != ReactionBubbleType.NONE) {
                drawReactionBubble(ec, isNoodleRig = isNoodleRig)
            }
        }

        // 4b. Lightweight 3D VFX Particles (run foot dust puffs, sweat drops, sparks)
        if (frame.vfxParticles.isNotEmpty()) {
            drawVfxParticles(frame.vfxParticles)
        }

        // 5. 2.5D Layered Cutout Foreground Parallax Frame
        if (is25D) {
            for (part in cachedForegroundParts) {
                drawEnvironmentBoxPart(part, is25D = true, camParallaxX, camParallaxY, null, null)
            }
        }

        // 6. Transition fade overlay
        if (frame.transitionFadeAlpha > 0.01f) {
            drawSkyGradient(Vec3(0f, 0f, 0f), Vec3(0f, 0f, 0f), frame.transitionFadeAlpha)
        }
    }

    private fun drawVfxParticles(particles: List<VfxParticle3D>) {
        if (outlinePassActive) endOutlinePass()
        // Disable depth writes while keeping depth test active so translucent dust puffs blend cleanly
        GLES20.glDepthMask(false)
        for (p in particles) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, p.x, p.y, p.z)
            if (p.rotY != 0f) Matrix.rotateM(modelMatrix, 0, p.rotY, 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, p.scaleX, p.scaleY, p.scaleZ)
            submitBoxDraw(modelMatrix, p.r, p.g, p.b, p.emissive, p.alpha.coerceIn(0f, 1f))
        }
        GLES20.glDepthMask(true)
    }

    private fun drawCharacterTurntable() {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        drawSkyGradient(Vec3(0.08f, 0.11f, 0.19f), Vec3(0.15f, 0.19f, 0.30f), 0f)

        val char = previewCharacterRef.get() ?: return
        val style = previewStyleRef.get()
        val aspect = viewportWidth.toFloat() / viewportHeight.toFloat()
        Matrix.perspectiveM(projMatrix, 0, 42f, aspect, 0.2f, 50f)

        val rad = Math.toRadians(turntableYawDeg.toDouble()).toFloat()
        val dist = turntableZoom.coerceIn(2.0f, 6.0f)
        val eyeX = sin(rad) * dist
        val eyeZ = cos(rad) * dist
        currentCamEye = Vec3(eyeX, 1.55f, eyeZ)
        Matrix.setLookAtM(viewMatrix, 0, eyeX, 1.55f, eyeZ, 0f, 1.15f, 0f, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        val isNoodleRig = style.animationStyle == AnimationStyle.NOODLE_RIG
        val styleModeFloat = when (style.animationStyle) {
            AnimationStyle.LOW_POLY_3D -> 0f
            AnimationStyle.LAYERED_2_5D -> 1f
            AnimationStyle.CEL_TOON_3D -> 2f
            AnimationStyle.NOODLE_RIG -> 3f
            AnimationStyle.SOFT_SMOOTH_3D -> 0f
            AnimationStyle.STOP_MOTION_12FPS -> 2f
            AnimationStyle.NEON_GLOW_3D -> 2f
        }
        configureMainShader(
            lightDir = Vec3(0.45f, 0.82f, 0.55f),
            lightCol = Vec3(0.98f, 0.96f, 0.93f),
            dirIntensity = 1.0f * style.lightingIntensity,
            ambient = 0.58f,
            fogColor = Vec3(0.15f, 0.19f, 0.30f),
            fogDensity = 0.008f,
            camPos = Vec3(eyeX, 1.55f, eyeZ),
            styleMode = styleModeFloat,
            toonIntensity = if (isNoodleRig) 0.85f else style.toonShadingIntensity,
            shadowIntensity = style.shadowIntensity,
            flatShading = if (!isNoodleRig && style.flatShadingEnabled) 1f else 0f,
            specularBoost = if (isNoodleRig) 0f else 0.28f
        )

        val effectiveHex = if (isNoodleRig && style.outlineColorHex.equals("#12151E", ignoreCase = true)) {
            NOODLE_DARK_BROWN_INK_HEX
        } else {
            style.outlineColorHex
        }
        val (oR, oG, oB) = WorldGeometry.hexToRgb(effectiveHex, Triple(0.165f, 0.086f, 0.071f))
        outlineR = oR; outlineG = oG; outlineB = oB
        currentOutlineWidth = 0.009f * style.outlineThickness.coerceIn(0.35f, 2.2f) * (if (isNoodleRig) 1.18f else 1.0f)

        // Turntable Pedestal
        drawBox(0f, -0.09f, 0f, 2.2f, 0.18f, 2.2f, 0.15f, 0.19f, 0.27f, 0f)
        drawBox(0f, 0.005f, 0f, 2.26f, 0.025f, 2.26f, 0.39f, 0.52f, 1.0f, 0.55f)

        val mouth = if (char.defaultAnimation.name == "TALK") abs(sin(turntableTimeSec * 8f)) * 0.7f else 0f
        val pose = SceneEvaluator.computeRigPose(
            rigType = char.resolvedRigType,
            anim = char.defaultAnimation,
            t = turntableTimeSec * char.animationSpeed,
            mouthOpen = mouth
        )
        val previewBubble = when {
            char.reactionBubble != ReactionBubbleType.NONE -> char.reactionBubble
            isNoodleRig && (char.expression == FacialExpression.SHOCKED || char.defaultAnimation.name == "SHOCKED") -> ReactionBubbleType.EXCLAMATION
            isNoodleRig && (char.expression == FacialExpression.CONFUSED || char.defaultAnimation.name == "CONFUSED" || char.defaultAnimation.name == "THINKING") -> ReactionBubbleType.QUESTION
            isNoodleRig && (char.expression == FacialExpression.ANGRY || char.defaultAnimation.name == "ANGRY") -> ReactionBubbleType.DOUBLE_EXCLAMATION
            else -> ReactionBubbleType.NONE
        }
        val evaluated = EvaluatedCharacter(
            profile = char,
            worldX = 0f,
            worldY = 0f,
            worldZ = 0f,
            rotationY = 0f,
            animation = char.defaultAnimation,
            expression = char.expression,
            pose = pose,
            mouthOpen = mouth,
            rigType = char.resolvedRigType,
            reactionBubble = previewBubble,
            reactionBubbleAgeSec = turntableTimeSec
        )
        drawEvaluatedCharacter(
            ec = evaluated,
            shadowsEnabled = true,
            shadowStrength = style.shadowIntensity,
            isSelected = false,
            is25D = style.animationStyle == AnimationStyle.LAYERED_2_5D,
            isNoodleRig = isNoodleRig,
            drawOutlines = style.outlinesEnabled || style.animationStyle == AnimationStyle.CEL_TOON_3D || isNoodleRig
        )
        if (evaluated.reactionBubble != ReactionBubbleType.NONE) {
            drawReactionBubble(evaluated, isNoodleRig = isNoodleRig)
        }
    }

    private fun configureMainShader(
        lightDir: Vec3,
        lightCol: Vec3,
        dirIntensity: Float,
        ambient: Float,
        fogColor: Vec3,
        fogDensity: Float,
        camPos: Vec3,
        styleMode: Float,
        toonIntensity: Float,
        shadowIntensity: Float,
        flatShading: Float,
        specularBoost: Float
    ) {
        outlinePassActive = false
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        GLES20.glUseProgram(boxProgram)
        bindCubeVertexAttribs(aPos, aNormal)
        GLES20.glUniform3f(uLightDir, lightDir.x, lightDir.y, lightDir.z)
        GLES20.glUniform3f(uLightColor, lightCol.x * dirIntensity, lightCol.y * dirIntensity, lightCol.z * dirIntensity)
        GLES20.glUniform1f(uAmbient, ambient)
        GLES20.glUniform3f(uFogColor, fogColor.x, fogColor.y, fogColor.z)
        GLES20.glUniform1f(uFogDensity, fogDensity)
        GLES20.glUniform3f(uCameraPos, camPos.x, camPos.y, camPos.z)
        GLES20.glUniform1f(uStyleMode, styleMode)
        GLES20.glUniform1f(uToonIntensity, toonIntensity)
        GLES20.glUniform1f(uShadowIntensity, shadowIntensity)
        GLES20.glUniform1f(uFlatShading, flatShading)
        GLES20.glUniform1f(uSpecularBoost, specularBoost)
    }

    private fun drawEvaluatedCharacter(
        ec: EvaluatedCharacter,
        shadowsEnabled: Boolean,
        shadowStrength: Float,
        isSelected: Boolean,
        is25D: Boolean,
        isNoodleRig: Boolean = false,
        drawOutlines: Boolean
    ) {
        val c = ec.profile
        if (ec.rigType == RigType.VEHICLE) {
            drawEvaluatedVehicle(ec, shadowsEnabled, shadowStrength, isSelected, is25D, drawOutlines)
            return
        }
        if (c.species != CharacterSpecies.HUMAN) {
            drawEvaluatedAnimal(ec, shadowsEnabled, shadowStrength, isSelected, is25D, drawOutlines)
            return
        }
        if (isNoodleRig) {
            drawNoodleRigHuman(ec, shadowsEnabled, shadowStrength, isSelected, drawOutlines)
            return
        }
        val p = ec.pose
        val s = c.scale.coerceIn(0.6f, 1.6f)
        val limb = c.limbLength.coerceIn(0.8f, 1.25f)
        val tw = c.torsoWidth.coerceIn(0.8f, 1.3f)
        val hs = c.headScale.coerceIn(0.82f, 1.38f)

        val (skinR, skinG, skinB) = WorldGeometry.hexToRgb(c.skinColorHex)
        val (hairR, hairG, hairB) = WorldGeometry.hexToRgb(c.hairColorHex)
        val (eyeR, eyeG, eyeB) = WorldGeometry.hexToRgb(c.eyeColorHex)
        val (shirtR, shirtG, shirtB) = WorldGeometry.hexToRgb(c.shirtColorHex)
        val (pantsR, pantsG, pantsB) = WorldGeometry.hexToRgb(c.pantsColorHex)
        val (shoesR, shoesG, shoesB) = WorldGeometry.hexToRgb(c.shoesColorHex)
        val (accR, accG, accB) = WorldGeometry.hexToRgb(c.accessoryColorHex)
        val (trimR, trimG, trimB) = WorldGeometry.hexToRgb(c.accentColorHex, Triple(1f, 0.82f, 0.4f))

        // Ground contact shadow + selection ring (shrinks slightly while jumping!)
        if (shadowsEnabled) {
            val jumpShadowScale = (1f - p.jumpArcY * 0.35f).coerceIn(0.45f, 1f)
            val shadowAlpha = ((0.20f + shadowStrength * 0.45f) * jumpShadowScale).coerceIn(0.10f, 0.65f)
            drawBox(ec.worldX, 0.015f, ec.worldZ, 1.02f * s * jumpShadowScale, 0.015f, 0.88f * s * jumpShadowScale, 0.03f, 0.04f, 0.07f, 0f, alpha = shadowAlpha)
        }
        if (isSelected) {
            drawBox(ec.worldX, 0.025f, ec.worldZ, 1.28f * s, 0.02f, 1.28f * s, 0.39f, 0.52f, 1.0f, 0.85f, alpha = 0.55f)
        }

        val root = FloatArray(16)
        Matrix.setIdentityM(root, 0)
        Matrix.translateM(root, 0, ec.worldX, ec.worldY + (p.bobY + p.jumpArcY) * s, ec.worldZ)
        // Subtle 2.5D turnout & slight depth compression in Layered Cutout style
        val effectiveRotY = if (is25D) ec.rotationY * 0.45f + sin(p.bobY * 10f) * 4f else ec.rotationY
        Matrix.rotateM(root, 0, effectiveRotY, 0f, 1f, 0f)
        val zScale = if (is25D) s * 0.62f else s
        Matrix.scaleM(root, 0, s, s, zScale)

        val legH = 0.68f * limb
        val hipY = legH + 0.08f
        val torsoH = 0.68f

        // Render silhouette pass first (front-face culled expanded hull) when outlines enabled, then shaded main pass
        fun renderBodyPass(isOutlinePass: Boolean) {
            if (isOutlinePass) {
                beginOutlinePass()
            } else if (outlinePassActive) {
                endOutlinePass()
            }

            // Legs + Shoes (with bright shoe sole strip in main pass)
            drawLimb(root, -0.17f * tw, hipY, 0f, p.leftLegPitch, 0f, 0.24f, legH, 0.26f, pantsR, pantsG, pantsB, shoesR, shoesG, shoesB, isLeg = true, outlineOnly = isOutlinePass)
            drawLimb(root, 0.17f * tw, hipY, 0f, p.rightLegPitch, 0f, 0.24f, legH, 0.26f, pantsR, pantsG, pantsB, shoesR, shoesG, shoesB, isLeg = true, outlineOnly = isOutlinePass)

            // Upper body hierarchy
            val upper = root.clone()
            Matrix.translateM(upper, 0, 0f, hipY, 0f)
            Matrix.rotateM(upper, 0, p.torsoTwist, 0f, 1f, 0f)
            Matrix.rotateM(upper, 0, p.torsoLean, 1f, 0f, 0f)

            // Torso + Collar & Belt color zones
            drawMatrixBox(upper, 0f, torsoH * 0.5f, 0f, 0.62f * tw, torsoH, 0.35f, shirtR, shirtG, shirtB)
            if (!isOutlinePass) {
                drawMatrixBox(upper, 0f, torsoH - 0.05f, 0.02f, 0.42f * tw, 0.09f, 0.37f, trimR, trimG, trimB)
                drawMatrixBox(upper, 0f, 0.06f, 0f, 0.64f * tw, 0.10f, 0.37f, 0.14f, 0.16f, 0.20f)
                drawMatrixBox(upper, 0f, 0.06f, 0.19f, 0.12f, 0.08f, 0.03f, trimR, trimG, trimB, emissive = 0.2f)
            }

            // Outfit Bottom Silhouette (Skirt / Lehenga flare)
            if (c.outfitBottom == OutfitBottomStyle.SKIRT) {
                drawMatrixBox(upper, 0f, -0.14f, 0f, 0.78f * tw, 0.34f, 0.54f, pantsR, pantsG, pantsB)
                if (!isOutlinePass) {
                    drawMatrixBox(upper, 0f, -0.29f, 0f, 0.80f * tw, 0.04f, 0.56f, trimR, trimG, trimB)
                }
            }

            // Outfit Top Silhouette Extensions
            when (c.outfitTop) {
                OutfitTopStyle.HOODIE -> {
                    drawMatrixBox(upper, 0f, torsoH * 0.25f, 0.185f, 0.38f * tw, 0.20f, 0.05f, shirtR * 0.85f, shirtG * 0.85f, shirtB * 0.85f)
                    drawMatrixBox(upper, 0f, torsoH - 0.02f, -0.17f, 0.44f * tw, 0.16f, 0.18f, shirtR * 0.90f, shirtG * 0.90f, shirtB * 0.90f)
                }
                OutfitTopStyle.JACKET -> if (!isOutlinePass) {
                    drawMatrixBox(upper, -0.16f * tw, torsoH * 0.52f, 0.185f, 0.14f * tw, torsoH * 0.88f, 0.04f, shirtR * 0.80f, shirtG * 0.80f, shirtB * 0.80f)
                    drawMatrixBox(upper, 0.16f * tw, torsoH * 0.52f, 0.185f, 0.14f * tw, torsoH * 0.88f, 0.04f, shirtR * 0.80f, shirtG * 0.80f, shirtB * 0.80f)
                }
                OutfitTopStyle.KURTA -> {
                    drawMatrixBox(upper, 0f, -0.08f, 0f, 0.66f * tw, 0.28f, 0.39f, shirtR, shirtG, shirtB)
                    if (!isOutlinePass) {
                        drawMatrixBox(upper, 0f, torsoH * 0.72f, 0.188f, 0.08f, 0.26f, 0.03f, trimR, trimG, trimB)
                    }
                }
                OutfitTopStyle.SUPERHERO_CAPE -> {
                    drawMatrixBox(upper, 0f, torsoH * 0.30f, -0.22f, 0.72f * tw, 0.92f, 0.05f, trimR, trimG, trimB)
                }
                OutfitTopStyle.SWEATER_VEST -> if (!isOutlinePass) {
                    drawMatrixBox(upper, 0f, torsoH - 0.08f, 0.185f, 0.24f * tw, 0.16f, 0.03f, 0.96f, 0.96f, 0.98f)
                }
                else -> Unit
            }

            // Multi-Accessory Torso Pass
            val wornAccessories = c.resolvedAccessories
            for (acc in wornAccessories) {
                when (acc) {
                    AccessoryType.TIE -> if (!isOutlinePass) {
                        drawMatrixBox(upper, 0f, torsoH * 0.54f, 0.19f, 0.10f, 0.42f, 0.05f, accR, accG, accB)
                    }
                    AccessoryType.BOWTIE -> if (!isOutlinePass) {
                        drawMatrixBox(upper, 0f, torsoH - 0.11f, 0.195f, 0.20f, 0.075f, 0.04f, accR, accG, accB)
                    }
                    AccessoryType.BADGE -> if (!isOutlinePass) {
                        drawMatrixBox(upper, 0.18f * tw, torsoH * 0.72f, 0.19f, 0.12f, 0.12f, 0.05f, accR, accG, accB, emissive = 0.35f)
                    }
                    AccessoryType.BACKPACK -> {
                        drawMatrixBox(upper, 0f, torsoH * 0.52f, -0.28f, 0.48f * tw, 0.52f, 0.24f, accR, accG, accB)
                    }
                    AccessoryType.SCARF -> {
                        drawMatrixBox(upper, 0f, torsoH - 0.04f, 0.02f, 0.64f * tw, 0.12f, 0.42f, accR, accG, accB)
                        drawMatrixBox(upper, 0.14f * tw, torsoH * 0.56f, 0.21f, 0.14f, 0.36f, 0.05f, accR * 0.9f, accG * 0.9f, accB * 0.9f)
                    }
                    AccessoryType.BELT -> if (!isOutlinePass) {
                        drawMatrixBox(upper, 0f, 0.06f, 0f, 0.67f * tw, 0.11f, 0.40f, 0.22f, 0.14f, 0.08f)
                        drawMatrixBox(upper, 0f, 0.06f, 0.205f, 0.13f, 0.09f, 0.03f, 0.95f, 0.78f, 0.25f, emissive = 0.25f)
                    }
                    AccessoryType.SHOULDER_BAG -> {
                        drawMatrixBox(upper, -0.34f * tw, 0.16f, 0.06f, 0.16f, 0.30f, 0.28f, accR, accG, accB)
                        if (!isOutlinePass) {
                            drawMatrixBox(upper, 0f, torsoH * 0.52f, 0.19f, 0.64f * tw, 0.05f, 0.04f, accR * 0.8f, accG * 0.8f, accB * 0.8f)
                        }
                    }
                    else -> Unit
                }
            }

            // Arms + Hands (+ optional held prop in right hand from character wardrobe or timeline)
            val shoulderY = torsoH - 0.08f
            val armH = 0.60f * limb
            drawLimb(upper, -0.43f * tw, shoulderY, 0f, p.leftArmPitch, p.leftArmRoll, 0.20f, armH, 0.21f, shirtR * 0.94f, shirtG * 0.94f, shirtB * 0.94f, skinR, skinG, skinB, isLeg = false, outlineOnly = isOutlinePass)
            drawLimb(upper, 0.43f * tw, shoulderY, 0f, p.rightArmPitch, p.rightArmRoll, 0.20f, armH, 0.21f, shirtR * 0.94f, shirtG * 0.94f, shirtB * 0.94f, skinR, skinG, skinB, isLeg = false, outlineOnly = isOutlinePass)
            if (AccessoryType.WATCH in wornAccessories && !isOutlinePass) {
                val watchArm = upper.clone()
                Matrix.translateM(watchArm, 0, -0.43f * tw, shoulderY, 0f)
                Matrix.rotateM(watchArm, 0, p.leftArmPitch, 1f, 0f, 0f)
                Matrix.rotateM(watchArm, 0, p.leftArmRoll, 0f, 0f, 1f)
                drawMatrixBox(watchArm, 0f, -armH * 0.78f, 0f, 0.23f, 0.06f, 0.23f, 0.15f, 0.18f, 0.22f)
                drawMatrixBox(watchArm, 0f, -armH * 0.78f, 0.12f, 0.09f, 0.05f, 0.02f, 0.35f, 0.85f, 1f, emissive = 0.45f)
            }
            if (ec.heldItem != null) {
                drawHeldPropAtHand(upper, 0.43f * tw, shoulderY, armH, p.rightArmPitch, p.rightArmRoll, ec.heldItem, isOutlinePass)
            } else if (c.heldProp != HeldPropType.NONE && !isOutlinePass) {
                val propM = upper.clone()
                Matrix.translateM(propM, 0, 0.43f * tw, shoulderY, 0f)
                Matrix.rotateM(propM, 0, p.rightArmPitch, 1f, 0f, 0f)
                Matrix.rotateM(propM, 0, p.rightArmRoll, 0f, 0f, 1f)
                Matrix.translateM(propM, 0, 0f, -armH + 0.03f, 0.16f)
                when (c.heldProp) {
                    HeldPropType.PHONE -> {
                        drawMatrixBox(propM, 0f, 0f, 0f, 0.10f, 0.18f, 0.025f, 0.10f, 0.12f, 0.16f)
                        drawMatrixBox(propM, 0f, 0f, 0.015f, 0.08f, 0.14f, 0.01f, 0.45f, 0.80f, 1f, emissive = 0.55f)
                    }
                    HeldPropType.COFFEE_CUP -> {
                        drawMatrixBox(propM, 0f, 0.02f, 0f, 0.11f, 0.16f, 0.11f, 0.96f, 0.94f, 0.90f)
                        drawMatrixBox(propM, 0f, 0.105f, 0f, 0.125f, 0.03f, 0.125f, 0.35f, 0.22f, 0.14f)
                    }
                    HeldPropType.UMBRELLA -> {
                        drawMatrixBox(propM, 0f, 0.38f, 0f, 0.035f, 0.82f, 0.035f, 0.25f, 0.25f, 0.30f)
                        drawMatrixBox(propM, 0f, 0.78f, 0f, 0.78f, 0.12f, 0.78f, accR, accG, accB)
                    }
                    HeldPropType.MICROPHONE -> {
                        drawMatrixBox(propM, 0f, 0.05f, 0f, 0.045f, 0.22f, 0.045f, 0.16f, 0.18f, 0.22f)
                        drawMatrixBox(propM, 0f, 0.18f, 0f, 0.095f, 0.095f, 0.095f, 0.55f, 0.58f, 0.64f)
                    }
                    HeldPropType.BOOK -> {
                        drawMatrixBox(propM, 0f, 0.02f, 0.02f, 0.20f, 0.26f, 0.055f, accR, accG, accB)
                        drawMatrixBox(propM, 0f, 0.02f, 0.05f, 0.17f, 0.23f, 0.02f, 0.96f, 0.95f, 0.92f)
                    }
                    HeldPropType.BALL -> {
                        drawMatrixBox(propM, 0f, 0.02f, 0.04f, 0.22f, 0.22f, 0.22f, 0.94f, 0.45f, 0.14f)
                    }
                    HeldPropType.SHOPPING_BAG -> {
                        drawMatrixBox(propM, 0f, -0.14f, 0f, 0.24f, 0.28f, 0.12f, accR, accG, accB)
                        drawMatrixBox(propM, 0f, 0.01f, 0f, 0.14f, 0.06f, 0.03f, 0.25f, 0.25f, 0.28f)
                    }
                    HeldPropType.SWORD_WAND -> {
                        drawMatrixBox(propM, 0f, 0.02f, 0f, 0.045f, 0.14f, 0.045f, 0.35f, 0.22f, 0.12f)
                        drawMatrixBox(propM, 0f, 0.28f, 0f, 0.06f, 0.48f, 0.03f, 0.85f, 0.92f, 1f, emissive = 0.45f)
                    }
                    HeldPropType.CAMERA -> {
                        drawMatrixBox(propM, 0f, 0.02f, 0.02f, 0.18f, 0.13f, 0.10f, 0.18f, 0.20f, 0.24f)
                        drawMatrixBox(propM, 0f, 0.02f, 0.08f, 0.08f, 0.08f, 0.05f, 0.35f, 0.65f, 0.95f, emissive = 0.35f)
                    }
                    HeldPropType.NONE -> Unit
                }
            }

            // Head hierarchy (slightly larger stylized proportions)
            val headM = upper.clone()
            Matrix.translateM(headM, 0, 0f, torsoH + 0.04f, 0f)
            Matrix.rotateM(headM, 0, p.headYaw, 0f, 1f, 0f)
            Matrix.rotateM(headM, 0, p.headPitch, 1f, 0f, 0f)
            Matrix.rotateM(headM, 0, p.headRoll, 0f, 0f, 1f)
            Matrix.scaleM(headM, 0, hs, hs, hs)

            // Neck, Head & Stylized Ears
            drawMatrixBox(headM, 0f, 0.03f, 0f, 0.22f, 0.10f, 0.22f, skinR * 0.9f, skinG * 0.9f, skinB * 0.9f)
            drawMatrixBox(headM, 0f, 0.31f, 0f, 0.52f, 0.52f, 0.48f, skinR, skinG, skinB)
            drawMatrixBox(headM, -0.275f, 0.30f, 0f, 0.06f, 0.13f, 0.11f, skinR * 0.94f, skinG * 0.94f, skinB * 0.94f)
            drawMatrixBox(headM, 0.275f, 0.30f, 0f, 0.06f, 0.13f, 0.11f, skinR * 0.94f, skinG * 0.94f, skinB * 0.94f)

            // Facial features (shaded main pass only so outlines never cover eyes/mouth!)
            if (!isOutlinePass) {
                // Subtle stylized nose block & rosy cheeks for cartoon charm
                drawMatrixBox(headM, 0f, 0.265f, 0.252f, 0.055f, 0.055f, 0.04f, skinR * 0.90f, skinG * 0.85f, skinB * 0.82f)
                if (ec.expression == FacialExpression.HAPPY) {
                    drawMatrixBox(headM, -0.17f, 0.23f, 0.244f, 0.07f, 0.04f, 0.015f, 0.96f, 0.54f, 0.58f)
                    drawMatrixBox(headM, 0.17f, 0.23f, 0.244f, 0.07f, 0.04f, 0.015f, 0.96f, 0.54f, 0.58f)
                }

                // Eye Styles
                val eyeScaleY = if (ec.expression == FacialExpression.SHOCKED) 1.32f else 1.0f
                for (ex in listOf(-0.12f, 0.12f)) {
                    when (c.eyeStyle) {
                        EyeStyle.LARGE_CARTOON -> {
                            drawMatrixBox(headM, ex, 0.34f, 0.244f, 0.118f, 0.105f * eyeScaleY, 0.02f, 0.98f, 0.98f, 1.0f)
                            drawMatrixBox(headM, ex, 0.335f, 0.254f, 0.072f, 0.076f * eyeScaleY, 0.02f, eyeR, eyeG, eyeB)
                            // Cartoon white catchlight glint
                            drawMatrixBox(headM, ex + 0.018f, 0.355f, 0.264f, 0.024f, 0.024f, 0.012f, 1f, 1f, 1f, emissive = 0.6f)
                        }
                        EyeStyle.EXPRESSIVE -> {
                            drawMatrixBox(headM, ex, 0.34f, 0.244f, 0.132f, 0.112f * eyeScaleY, 0.02f, 0.98f, 0.98f, 1.0f)
                            drawMatrixBox(headM, ex, 0.332f, 0.254f, 0.082f, 0.088f * eyeScaleY, 0.02f, eyeR, eyeG, eyeB)
                            drawMatrixBox(headM, ex, 0.398f, 0.256f, 0.138f, 0.022f, 0.018f, 0.08f, 0.09f, 0.12f) // Upper lash
                            drawMatrixBox(headM, ex + 0.022f, 0.358f, 0.265f, 0.026f, 0.026f, 0.012f, 1f, 1f, 1f, emissive = 0.7f)
                        }
                        EyeStyle.DOT -> {
                            drawMatrixBox(headM, ex, 0.335f, 0.248f, 0.056f, 0.062f * eyeScaleY, 0.022f, eyeR, eyeG, eyeB)
                            drawMatrixBox(headM, ex + 0.012f, 0.350f, 0.258f, 0.016f, 0.016f, 0.010f, 1f, 1f, 1f, emissive = 0.5f)
                        }
                        EyeStyle.CLASSIC -> {
                            drawMatrixBox(headM, ex, 0.335f, 0.244f, 0.10f, 0.085f * eyeScaleY, 0.02f, 0.96f, 0.97f, 0.99f)
                            drawMatrixBox(headM, ex, 0.335f, 0.254f, 0.055f, 0.055f * eyeScaleY, 0.02f, eyeR, eyeG, eyeB)
                        }
                    }
                }

                // Eyebrows driven by FacialExpression
                val browTilt = when (ec.expression) {
                    FacialExpression.ANGRY -> 18f
                    FacialExpression.SAD -> -14f
                    FacialExpression.CONFUSED -> 12f
                    else -> 0f
                }
                val browYOffset = when (ec.expression) {
                    FacialExpression.SHOCKED -> 0.048f
                    FacialExpression.ANGRY -> -0.02f
                    else -> 0f
                }
                drawEyebrow(headM, -0.12f, 0.43f + browYOffset, -browTilt, hairR, hairG, hairB)
                drawEyebrow(headM, 0.12f, 0.43f + browYOffset, if (ec.expression == FacialExpression.CONFUSED) -8f else browTilt, hairR, hairG, hairB)

                // Mouth Styles + Lip-Sync opening
                val styleWMult = when (c.mouthStyle) {
                    MouthStyle.SMILE_BAR -> 1.08f
                    MouthStyle.BLOCKY -> 1.0f
                    MouthStyle.COMPACT -> 0.72f
                    MouthStyle.BOLD -> 1.24f
                }
                val baseMouthH = when (ec.expression) {
                    FacialExpression.SHOCKED -> 0.095f
                    FacialExpression.HAPPY -> 0.062f
                    else -> 0.030f
                }
                val mouthH = (baseMouthH + ec.mouthOpen * 0.118f).coerceIn(0.024f, 0.16f)
                val mouthW = when (ec.expression) {
                    FacialExpression.SHOCKED -> 0.11f
                    FacialExpression.HAPPY -> 0.19f
                    else -> 0.15f
                } * styleWMult
                drawMatrixBox(headM, 0f, 0.175f, 0.248f, mouthW, mouthH, 0.025f, 0.24f, 0.08f, 0.11f)
                if (ec.mouthOpen > 0.22f || ec.expression == FacialExpression.HAPPY) {
                    drawMatrixBox(headM, 0f, 0.175f + mouthH * 0.28f, 0.256f, mouthW * 0.78f, 0.024f, 0.015f, 0.98f, 0.98f, 1.0f)
                }
            }

            // Hair Styles (drawn in both outline & shaded passes for crisp cartoon silhouette!)
            when (c.hairStyle) {
                HairStyle.SHORT -> {
                    drawMatrixBox(headM, 0f, 0.58f, -0.02f, 0.56f, 0.13f, 0.54f, hairR, hairG, hairB)
                    drawMatrixBox(headM, 0f, 0.37f, -0.255f, 0.54f, 0.36f, 0.08f, hairR, hairG, hairB)
                }
                HairStyle.SPIKY -> {
                    drawMatrixBox(headM, 0f, 0.58f, 0f, 0.56f, 0.14f, 0.54f, hairR, hairG, hairB)
                    drawMatrixBox(headM, -0.14f, 0.68f, 0.08f, 0.15f, 0.16f, 0.15f, hairR, hairG, hairB)
                    drawMatrixBox(headM, 0.02f, 0.72f, 0.12f, 0.17f, 0.20f, 0.17f, hairR, hairG, hairB)
                    drawMatrixBox(headM, 0.16f, 0.67f, 0.06f, 0.15f, 0.15f, 0.15f, hairR, hairG, hairB)
                }
                HairStyle.LONG -> {
                    drawMatrixBox(headM, 0f, 0.58f, -0.03f, 0.57f, 0.14f, 0.55f, hairR, hairG, hairB)
                    drawMatrixBox(headM, 0f, 0.24f, -0.27f, 0.56f, 0.70f, 0.12f, hairR, hairG, hairB)
                    drawMatrixBox(headM, -0.28f, 0.28f, -0.05f, 0.085f, 0.54f, 0.44f, hairR, hairG, hairB)
                    drawMatrixBox(headM, 0.28f, 0.28f, -0.05f, 0.085f, 0.54f, 0.44f, hairR, hairG, hairB)
                }
                HairStyle.BOB -> {
                    drawMatrixBox(headM, 0f, 0.58f, -0.02f, 0.57f, 0.14f, 0.55f, hairR, hairG, hairB)
                    drawMatrixBox(headM, -0.28f, 0.34f, -0.04f, 0.085f, 0.38f, 0.46f, hairR, hairG, hairB)
                    drawMatrixBox(headM, 0.28f, 0.34f, -0.04f, 0.085f, 0.38f, 0.46f, hairR, hairG, hairB)
                }
                HairStyle.CAP -> {
                    drawMatrixBox(headM, 0f, 0.59f, 0f, 0.56f, 0.17f, 0.56f, accR, accG, accB)
                    drawMatrixBox(headM, 0f, 0.52f, 0.32f, 0.52f, 0.065f, 0.25f, accR * 0.85f, accG * 0.85f, accB * 0.85f)
                }
                HairStyle.HELMET -> {
                    drawMatrixBox(headM, 0f, 0.60f, 0f, 0.58f, 0.18f, 0.58f, 0.16f, 0.27f, 0.49f)
                    drawMatrixBox(headM, 0f, 0.52f, 0.31f, 0.54f, 0.06f, 0.20f, 0.09f, 0.12f, 0.18f)
                    if (!isOutlinePass) {
                        drawMatrixBox(headM, 0f, 0.61f, 0.30f, 0.12f, 0.10f, 0.04f, 0.95f, 0.78f, 0.32f, emissive = 0.35f)
                    }
                }
                HairStyle.BALD -> Unit
                HairStyle.PONYTAIL -> {
                    drawMatrixBox(headM, 0f, 0.58f, -0.02f, 0.56f, 0.14f, 0.54f, hairR, hairG, hairB)
                    drawMatrixBox(headM, 0f, 0.34f, -0.34f, 0.20f, 0.42f, 0.16f, hairR, hairG, hairB)
                }
                HairStyle.CURLY -> {
                    drawMatrixBox(headM, 0f, 0.64f, 0f, 0.64f, 0.24f, 0.62f, hairR, hairG, hairB)
                    drawMatrixBox(headM, -0.26f, 0.48f, 0f, 0.18f, 0.24f, 0.46f, hairR, hairG, hairB)
                    drawMatrixBox(headM, 0.26f, 0.48f, 0f, 0.18f, 0.24f, 0.46f, hairR, hairG, hairB)
                }
                HairStyle.SIDE_PART -> {
                    drawMatrixBox(headM, 0.04f, 0.59f, 0.02f, 0.58f, 0.14f, 0.54f, hairR, hairG, hairB)
                    drawMatrixBox(headM, -0.18f, 0.54f, 0.24f, 0.22f, 0.09f, 0.10f, hairR, hairG, hairB)
                }
                HairStyle.BUNS -> {
                    drawMatrixBox(headM, 0f, 0.58f, -0.02f, 0.56f, 0.14f, 0.54f, hairR, hairG, hairB)
                    drawMatrixBox(headM, -0.26f, 0.68f, -0.08f, 0.20f, 0.20f, 0.20f, hairR, hairG, hairB)
                    drawMatrixBox(headM, 0.26f, 0.68f, -0.08f, 0.20f, 0.20f, 0.20f, hairR, hairG, hairB)
                }
                HairStyle.TURBAN -> {
                    drawMatrixBox(headM, 0f, 0.62f, 0f, 0.64f, 0.26f, 0.60f, accR, accG, accB)
                    if (!isOutlinePass) {
                        drawMatrixBox(headM, 0f, 0.62f, 0.305f, 0.12f, 0.12f, 0.05f, trimR, trimG, trimB, emissive = 0.28f)
                    }
                }
                HairStyle.HEADBAND -> {
                    drawMatrixBox(headM, 0f, 0.58f, -0.02f, 0.56f, 0.14f, 0.54f, hairR, hairG, hairB)
                    if (!isOutlinePass) {
                        drawMatrixBox(headM, 0f, 0.48f, 0f, 0.55f, 0.065f, 0.52f, accR, accG, accB)
                    }
                }
                HairStyle.HOOD_UP -> {
                    drawMatrixBox(headM, 0f, 0.58f, -0.04f, 0.62f, 0.20f, 0.60f, shirtR, shirtG, shirtB)
                    drawMatrixBox(headM, 0f, 0.34f, -0.28f, 0.60f, 0.52f, 0.14f, shirtR * 0.92f, shirtG * 0.92f, shirtB * 0.92f)
                }
            }

            // Head Multi-Accessories
            for (acc in wornAccessories) {
                when (acc) {
                    AccessoryType.GLASSES -> if (!isOutlinePass) {
                        drawMatrixBox(headM, -0.12f, 0.34f, 0.268f, 0.145f, 0.115f, 0.025f, 0.14f, 0.16f, 0.22f)
                        drawMatrixBox(headM, 0.12f, 0.34f, 0.268f, 0.145f, 0.115f, 0.025f, 0.14f, 0.16f, 0.22f)
                        drawMatrixBox(headM, 0f, 0.35f, 0.268f, 0.08f, 0.03f, 0.025f, 0.14f, 0.16f, 0.22f)
                    }
                    AccessoryType.SUNGLASSES -> if (!isOutlinePass) {
                        drawMatrixBox(headM, -0.12f, 0.34f, 0.272f, 0.165f, 0.115f, 0.03f, 0.08f, 0.09f, 0.13f, emissive = 0.1f)
                        drawMatrixBox(headM, 0.12f, 0.34f, 0.272f, 0.165f, 0.115f, 0.03f, 0.08f, 0.09f, 0.13f, emissive = 0.1f)
                        drawMatrixBox(headM, 0f, 0.36f, 0.272f, 0.10f, 0.035f, 0.03f, accR, accG, accB)
                    }
                    AccessoryType.CROWN -> {
                        drawMatrixBox(headM, 0f, 0.71f, 0f, 0.46f, 0.14f, 0.46f, 0.96f, 0.77f, 0.26f, emissive = 0.35f)
                    }
                    AccessoryType.HAT -> {
                        drawMatrixBox(headM, 0f, 0.64f, 0f, 0.74f, 0.055f, 0.74f, accR * 0.7f, accG * 0.7f, accB * 0.7f)
                        drawMatrixBox(headM, 0f, 0.74f, 0f, 0.48f, 0.20f, 0.48f, accR * 0.85f, accG * 0.85f, accB * 0.85f)
                    }
                    AccessoryType.HEADPHONES -> if (!isOutlinePass) {
                        drawMatrixBox(headM, 0f, 0.61f, 0f, 0.60f, 0.06f, 0.10f, 0.16f, 0.18f, 0.22f)
                        drawMatrixBox(headM, -0.31f, 0.32f, 0f, 0.08f, 0.18f, 0.18f, accR, accG, accB)
                        drawMatrixBox(headM, 0.31f, 0.32f, 0f, 0.08f, 0.18f, 0.18f, accR, accG, accB)
                    }
                    AccessoryType.EARRINGS -> if (!isOutlinePass) {
                        drawMatrixBox(headM, -0.295f, 0.22f, 0f, 0.04f, 0.06f, 0.04f, 0.98f, 0.82f, 0.28f, emissive = 0.35f)
                        drawMatrixBox(headM, 0.295f, 0.22f, 0f, 0.04f, 0.06f, 0.04f, 0.98f, 0.82f, 0.28f, emissive = 0.35f)
                    }
                    AccessoryType.FACE_MASK -> if (!isOutlinePass) {
                        drawMatrixBox(headM, 0f, 0.19f, 0.252f, 0.34f, 0.15f, 0.045f, 0.90f, 0.95f, 0.98f)
                    }
                    else -> Unit
                }
            }
        }

        if (drawOutlines) {
            renderBodyPass(isOutlinePass = true)
            endOutlinePass()
        }
        renderBodyPass(isOutlinePass = false)
    }

    /**
     * RicksClips-inspired Noodle-Rig Shorts character renderer:
     * - Uniform flat-white deadpan round head (#FFFFFF) with soft matte cel shadow & zero gloss
     * - Screen-consistent dark-brown ink outline (#2A1612, never pure black)
     * - Simple deadpan face (heavy flat lids, dot/oval eyes, minimal frown/wide shock/lip-sync mouth, no nose/cheeks)
     * - Pear-shaped patterned torso + thin curved dark-brown noodle arms with white mittens & dark-slate noodle legs
     */
    private fun drawNoodleRigHuman(
        ec: EvaluatedCharacter,
        shadowsEnabled: Boolean,
        shadowStrength: Float,
        isSelected: Boolean,
        drawOutlines: Boolean
    ) {
        val c = ec.profile
        val p = ec.pose
        val s = c.scale.coerceIn(0.65f, 1.55f)
        val limb = c.limbLength.coerceIn(0.82f, 1.22f)
        val tw = c.torsoWidth.coerceIn(0.84f, 1.24f)
        // Uniform round head scale across cast for cohesive viral Shorts look
        val hs = (0.98f + (c.headScale - 1.0f) * 0.25f).coerceIn(0.96f, 1.08f)

        val (hairR, hairG, hairB) = WorldGeometry.hexToRgb(c.hairColorHex)
        val (shirtR, shirtG, shirtB) = WorldGeometry.hexToRgb(c.shirtColorHex)
        val (shoesR, shoesG, shoesB) = WorldGeometry.hexToRgb(c.shoesColorHex)
        val (accR, accG, accB) = WorldGeometry.hexToRgb(c.accessoryColorHex)
        val (trimR, trimG, trimB) = WorldGeometry.hexToRgb(c.accentColorHex, Triple(1f, 0.85f, 0.42f))

        // Signature warm dark-brown noodle arms (#3A2418) & dark charcoal-plum legs (#2B2230)
        val armR = 0.227f; val armG = 0.141f; val armB = 0.094f
        val legR = 0.169f; val legG = 0.133f; val legB = 0.188f
        val inkFaceR = 0.155f; val inkFaceG = 0.086f; val inkFaceB = 0.071f

        if (shadowsEnabled) {
            val jumpShadowScale = (1f - p.jumpArcY * 0.35f).coerceIn(0.42f, 1f)
            val shadowAlpha = ((0.22f + shadowStrength * 0.42f) * jumpShadowScale).coerceIn(0.12f, 0.62f)
            drawMatrixSphere(
                FloatArray(16).also { Matrix.setIdentityM(it, 0) },
                ec.worldX, 0.015f, ec.worldZ,
                0.96f * s * jumpShadowScale, 0.018f, 0.84f * s * jumpShadowScale,
                0.04f, 0.03f, 0.05f, emissive = 0f, alpha = shadowAlpha
            )
        }
        if (isSelected) {
            drawBox(ec.worldX, 0.024f, ec.worldZ, 1.24f * s, 0.02f, 1.24f * s, 0.39f, 0.52f, 1.0f, 0.85f, alpha = 0.52f)
        }

        val root = FloatArray(16)
        Matrix.setIdentityM(root, 0)
        Matrix.translateM(root, 0, ec.worldX, ec.worldY + (p.bobY + p.jumpArcY) * s, ec.worldZ)
        Matrix.rotateM(root, 0, ec.rotationY, 0f, 1f, 0f)
        Matrix.scaleM(root, 0, s, s, s)

        val legH = 0.70f * limb
        val hipY = legH + 0.05f
        val torsoH = 0.68f

        fun renderNoodlePass(isOutlinePass: Boolean) {
            if (isOutlinePass) beginOutlinePass() else if (outlinePassActive) endOutlinePass()

            // 1. Thin Curved Noodle Legs + Rounded Cartoon Shoes
            drawNoodleLimb(
                parent = root,
                px = -0.145f * tw, py = hipY + 0.02f, pz = 0f,
                pitchDeg = p.leftLegPitch, rollDeg = 2f,
                length = legH, thickness = 0.088f,
                limbR = legR, limbG = legG, limbB = legB,
                tipR = shoesR, tipG = shoesG, tipB = shoesB,
                isLeg = true, outlineOnly = isOutlinePass
            )
            drawNoodleLimb(
                parent = root,
                px = 0.145f * tw, py = hipY + 0.02f, pz = 0f,
                pitchDeg = p.rightLegPitch, rollDeg = -2f,
                length = legH, thickness = 0.088f,
                limbR = legR, limbG = legG, limbB = legB,
                tipR = shoesR, tipG = shoesG, tipB = shoesB,
                isLeg = true, outlineOnly = isOutlinePass
            )

            // 2. Upper Body Hierarchy: Pear-Shaped Rounded Cloth Torso
            val upper = root.clone()
            Matrix.translateM(upper, 0, 0f, hipY, 0f)
            Matrix.rotateM(upper, 0, p.torsoTwist, 0f, 1f, 0f)
            Matrix.rotateM(upper, 0, p.torsoLean, 1f, 0f, 0f)

            // Pear silhouette: wider rounded bottom belly tapering smoothly up to narrower rounded shoulders
            drawMatrixSphere(upper, 0f, 0.24f, 0f, 0.56f * tw, 0.46f, 0.45f, shirtR, shirtG, shirtB)
            drawMatrixCylinder(upper, 0f, 0.36f, 0f, 0.46f * tw, 0.34f, 0.38f, shirtR, shirtG, shirtB)
            drawMatrixSphere(upper, 0f, 0.52f, 0f, 0.43f * tw, 0.36f, 0.35f, shirtR, shirtG, shirtB)

            // Clean flat-cloth stripe, collar & optional vest/tie/backpack details
            if (!isOutlinePass) {
                // Horizontal shirt accent band & crisp collar rim
                drawMatrixCylinder(upper, 0f, 0.24f, 0f, 0.568f * tw, 0.075f, 0.456f, trimR, trimG, trimB)
                drawMatrixCylinder(upper, 0f, 0.65f, 0f, 0.22f * tw, 0.065f, 0.22f, trimR * 0.94f, trimG * 0.94f, trimB * 0.94f)
            }
            when (c.accessory) {
                AccessoryType.TIE -> if (!isOutlinePass) {
                    drawMatrixBox(upper, 0f, 0.40f, 0.21f, 0.085f, 0.34f, 0.04f, accR, accG, accB)
                }
                AccessoryType.BADGE -> if (!isOutlinePass) {
                    drawMatrixSphere(upper, 0.14f * tw, 0.48f, 0.19f, 0.11f, 0.11f, 0.05f, accR, accG, accB, emissive = 0.28f)
                }
                AccessoryType.BACKPACK -> {
                    drawMatrixSphere(upper, 0f, 0.36f, -0.25f, 0.42f * tw, 0.46f, 0.24f, accR, accG, accB)
                }
                else -> Unit
            }

            // 3. Thin Curved Noodle Arms + Crisp White Cartoon Mittens
            val shoulderY = torsoH - 0.13f
            val armH = 0.58f * limb
            drawNoodleLimb(
                parent = upper,
                px = -0.23f * tw, py = shoulderY, pz = 0f,
                pitchDeg = p.leftArmPitch, rollDeg = (p.leftArmRoll + 14f).coerceAtLeast(12f),
                length = armH, thickness = 0.076f,
                limbR = armR, limbG = armG, limbB = armB,
                tipR = 1f, tipG = 1f, tipB = 1f,
                isLeg = false, outlineOnly = isOutlinePass
            )
            drawNoodleLimb(
                parent = upper,
                px = 0.23f * tw, py = shoulderY, pz = 0f,
                pitchDeg = p.rightArmPitch, rollDeg = (p.rightArmRoll - 14f).coerceAtMost(-12f),
                length = armH, thickness = 0.076f,
                limbR = armR, limbG = armG, limbB = armB,
                tipR = 1f, tipG = 1f, tipB = 1f,
                isLeg = false, outlineOnly = isOutlinePass
            )
            if (ec.heldItem != null) {
                drawHeldPropAtHand(upper, 0.26f * tw, shoulderY, armH, p.rightArmPitch, (p.rightArmRoll - 14f).coerceAtMost(-12f), ec.heldItem, isOutlinePass)
            }

            // 4. Thin Stick Neck + Uniform Flat-White Deadpan Round Head (#FFFFFF)
            val headM = upper.clone()
            Matrix.translateM(headM, 0, 0f, torsoH + 0.03f, 0f)
            Matrix.rotateM(headM, 0, p.headYaw, 0f, 1f, 0f)
            Matrix.rotateM(headM, 0, p.headPitch, 1f, 0f, 0f)
            Matrix.rotateM(headM, 0, p.headRoll, 0f, 0f, 1f)
            Matrix.scaleM(headM, 0, hs, hs, hs)

            // Stick neck
            drawMatrixCylinder(headM, 0f, 0.03f, 0f, 0.078f, 0.14f, 0.078f, armR, armG, armB)
            // Flat-white round deadpan head (slight RicksClips oval proportion, bright clean white emissive lift)
            drawMatrixSphere(headM, 0f, 0.34f, 0f, 0.56f, 0.58f, 0.53f, 1.0f, 1.0f, 1.0f, emissive = 0.18f)

            // 5. Simple Deadpan Face (NO nose, NO cheeks — heavy flat lids, expressive deadpan eyes & mouth)
            if (!isOutlinePass) {
                drawDeadpanFace(headM, ec.expression, ec.mouthOpen, inkFaceR, inkFaceG, inkFaceB)
            }

            // 6. Clean Stylized Hair / Hats fitted to the Round White Head
            when (c.hairStyle) {
                HairStyle.SHORT -> {
                    drawMatrixSphere(headM, 0f, 0.55f, -0.04f, 0.54f, 0.24f, 0.50f, hairR, hairG, hairB)
                }
                HairStyle.SPIKY -> {
                    drawMatrixSphere(headM, 0f, 0.56f, -0.02f, 0.52f, 0.22f, 0.48f, hairR, hairG, hairB)
                    drawMatrixBox(headM, -0.11f, 0.67f, 0.04f, 0.11f, 0.14f, 0.11f, hairR, hairG, hairB)
                    drawMatrixBox(headM, 0.02f, 0.70f, 0.08f, 0.12f, 0.17f, 0.12f, hairR, hairG, hairB)
                    drawMatrixBox(headM, 0.13f, 0.66f, 0.03f, 0.11f, 0.13f, 0.11f, hairR, hairG, hairB)
                }
                HairStyle.LONG -> {
                    drawMatrixSphere(headM, 0f, 0.54f, -0.04f, 0.56f, 0.28f, 0.52f, hairR, hairG, hairB)
                    drawMatrixSphere(headM, 0f, 0.28f, -0.22f, 0.52f, 0.54f, 0.22f, hairR, hairG, hairB)
                }
                HairStyle.BOB -> {
                    drawMatrixSphere(headM, 0f, 0.54f, -0.03f, 0.56f, 0.28f, 0.52f, hairR, hairG, hairB)
                    drawMatrixSphere(headM, -0.24f, 0.36f, -0.04f, 0.14f, 0.34f, 0.32f, hairR, hairG, hairB)
                    drawMatrixSphere(headM, 0.24f, 0.36f, -0.04f, 0.14f, 0.34f, 0.32f, hairR, hairG, hairB)
                }
                HairStyle.CAP -> {
                    drawMatrixSphere(headM, 0f, 0.56f, 0f, 0.57f, 0.26f, 0.55f, accR, accG, accB)
                    drawMatrixCylinder(headM, 0f, 0.50f, 0.24f, 0.44f, 0.055f, 0.30f, accR * 0.88f, accG * 0.88f, accB * 0.88f)
                }
                HairStyle.HELMET -> {
                    drawMatrixSphere(headM, 0f, 0.57f, 0f, 0.59f, 0.28f, 0.57f, 0.16f, 0.27f, 0.49f)
                    drawMatrixCylinder(headM, 0f, 0.50f, 0.23f, 0.46f, 0.055f, 0.26f, 0.09f, 0.12f, 0.18f)
                    if (!isOutlinePass) {
                        drawMatrixSphere(headM, 0f, 0.59f, 0.27f, 0.10f, 0.09f, 0.04f, 0.96f, 0.78f, 0.30f, emissive = 0.32f)
                    }
                }
                HairStyle.BALD -> Unit
                else -> {
                    drawMatrixSphere(headM, 0f, 0.56f, -0.02f, 0.56f, 0.24f, 0.52f, hairR, hairG, hairB)
                }
            }

            when (c.accessory) {
                AccessoryType.GLASSES -> if (!isOutlinePass) {
                    drawMatrixBox(headM, -0.105f, 0.355f, 0.275f, 0.135f, 0.095f, 0.022f, inkFaceR, inkFaceG, inkFaceB)
                    drawMatrixBox(headM, 0.105f, 0.355f, 0.275f, 0.135f, 0.095f, 0.022f, inkFaceR, inkFaceG, inkFaceB)
                    drawMatrixBox(headM, 0f, 0.365f, 0.275f, 0.075f, 0.024f, 0.022f, inkFaceR, inkFaceG, inkFaceB)
                }
                AccessoryType.SUNGLASSES -> if (!isOutlinePass) {
                    drawMatrixBox(headM, -0.105f, 0.355f, 0.278f, 0.155f, 0.095f, 0.028f, 0.09f, 0.08f, 0.11f, emissive = 0.08f)
                    drawMatrixBox(headM, 0.105f, 0.355f, 0.278f, 0.155f, 0.095f, 0.028f, 0.09f, 0.08f, 0.11f, emissive = 0.08f)
                    drawMatrixBox(headM, 0f, 0.370f, 0.278f, 0.085f, 0.028f, 0.026f, accR, accG, accB)
                }
                AccessoryType.CROWN -> {
                    drawMatrixCylinder(headM, 0f, 0.67f, 0f, 0.36f, 0.14f, 0.36f, 0.96f, 0.77f, 0.26f, emissive = 0.28f)
                }
                AccessoryType.HAT -> {
                    drawMatrixCylinder(headM, 0f, 0.58f, 0f, 0.76f, 0.048f, 0.76f, accR * 0.74f, accG * 0.74f, accB * 0.74f)
                    drawMatrixCylinder(headM, 0f, 0.68f, 0f, 0.44f, 0.20f, 0.44f, accR * 0.88f, accG * 0.88f, accB * 0.88f)
                }
                else -> Unit
            }
        }

        if (drawOutlines) {
            renderNoodlePass(isOutlinePass = true)
            endOutlinePass()
        }
        renderNoodlePass(isOutlinePass = false)
    }

    /**
     * Draws thin curved 2-segment noodle arm/leg with elbow/knee bend and white mitten (or rounded shoe).
     */
    private fun drawNoodleLimb(
        parent: FloatArray,
        px: Float, py: Float, pz: Float,
        pitchDeg: Float, rollDeg: Float,
        length: Float, thickness: Float,
        limbR: Float, limbG: Float, limbB: Float,
        tipR: Float, tipG: Float, tipB: Float,
        isLeg: Boolean,
        outlineOnly: Boolean
    ) {
        val m = parent.clone()
        Matrix.translateM(m, 0, px, py, pz)
        Matrix.rotateM(m, 0, pitchDeg, 1f, 0f, 0f)
        Matrix.rotateM(m, 0, rollDeg, 0f, 0f, 1f)

        val upperLen = length * 0.48f
        val lowerLen = length * 0.44f
        // Upper noodle segment
        drawMatrixCylinder(m, 0f, -upperLen * 0.5f, 0f, thickness, upperLen, thickness, limbR, limbG, limbB)
        // Smooth elbow / knee joint sphere so noodle bends without gaps
        drawMatrixSphere(m, 0f, -upperLen, 0f, thickness * 1.08f, thickness * 1.08f, thickness * 1.08f, limbR, limbG, limbB)

        // Subtle organic noodle curve at elbow (curves slightly forward) or knee (curves slightly back when swinging)
        val lowerM = m.clone()
        Matrix.translateM(lowerM, 0, 0f, -upperLen, 0f)
        val bendPitch = if (isLeg) {
            (abs(pitchDeg) * 0.32f + 6f).coerceIn(4f, 28f)
        } else {
            (-18f - abs(pitchDeg) * 0.16f).coerceIn(-34f, -12f)
        }
        Matrix.rotateM(lowerM, 0, bendPitch, 1f, 0f, 0f)
        drawMatrixCylinder(lowerM, 0f, -lowerLen * 0.5f, 0f, thickness * 0.94f, lowerLen, thickness * 0.94f, limbR, limbG, limbB)

        if (isLeg) {
            // Compact rounded cartoon shoe
            drawMatrixSphere(lowerM, 0f, -lowerLen - 0.04f, 0.055f, 0.145f, 0.105f, 0.215f, tipR, tipG, tipB)
            if (!outlineOnly) {
                drawMatrixCylinder(lowerM, 0f, -lowerLen - 0.082f, 0.055f, 0.148f, 0.028f, 0.218f, 0.95f, 0.95f, 0.97f)
            }
        } else {
            // Iconic flat-white round cartoon mitten with subtle thumb nub!
            drawMatrixSphere(lowerM, 0f, -lowerLen - 0.055f, 0f, 0.145f, 0.135f, 0.125f, tipR, tipG, tipB, emissive = 0.14f)
            drawMatrixSphere(lowerM, if (px < 0f) 0.055f else -0.055f, -lowerLen - 0.03f, 0.04f, 0.062f, 0.058f, 0.058f, tipR, tipG, tipB, emissive = 0.14f)
        }
    }

    /**
     * Minimal RicksClips-style deadpan face: crisp dark-brown eyes under heavy flat lids,
     * expression-driven brows/eyes, and clean deadpan frown or lip-synced open mouth (no nose/cheeks).
     */
    private fun drawDeadpanFace(
        headM: FloatArray,
        expression: FacialExpression,
        mouthOpen: Float,
        inkR: Float,
        inkG: Float,
        inkB: Float
    ) {
        val zFace = 0.258f
        val eyeY = 0.355f
        val eyeSpacing = 0.102f

        when (expression) {
            FacialExpression.SHOCKED -> {
                // Wide shocked eyes with bold dark-brown ring + pinpoint pupils
                for (ex in listOf(-eyeSpacing, eyeSpacing)) {
                    drawMatrixSphere(headM, ex, eyeY, zFace, 0.115f, 0.125f, 0.025f, inkR, inkG, inkB)
                    drawMatrixSphere(headM, ex, eyeY, zFace + 0.008f, 0.088f, 0.098f, 0.022f, 1f, 1f, 1f, emissive = 0.2f)
                    drawMatrixSphere(headM, ex, eyeY, zFace + 0.016f, 0.036f, 0.038f, 0.018f, inkR, inkG, inkB)
                }
                // High raised shock brows
                drawDeadpanBrow(headM, -eyeSpacing, eyeY + 0.095f, zFace + 0.008f, 10f, inkR, inkG, inkB)
                drawDeadpanBrow(headM, eyeSpacing, eyeY + 0.095f, zFace + 0.008f, -10f, inkR, inkG, inkB)
            }
            FacialExpression.ANGRY -> {
                for (ex in listOf(-eyeSpacing, eyeSpacing)) {
                    drawMatrixSphere(headM, ex, eyeY - 0.006f, zFace, 0.062f, 0.074f, 0.024f, inkR, inkG, inkB)
                }
                // Sharp inward V-brows pressing down over eyes
                drawDeadpanBrow(headM, -eyeSpacing, eyeY + 0.048f, zFace + 0.010f, -22f, inkR, inkG, inkB, thick = 0.030f)
                drawDeadpanBrow(headM, eyeSpacing, eyeY + 0.048f, zFace + 0.010f, 22f, inkR, inkG, inkB, thick = 0.030f)
            }
            FacialExpression.CONFUSED -> {
                // Asymmetric deadpan lids (one raised curious, one flat skeptical) + side-glancing dots
                drawMatrixSphere(headM, -eyeSpacing + 0.014f, eyeY, zFace, 0.056f, 0.068f, 0.024f, inkR, inkG, inkB)
                drawMatrixSphere(headM, eyeSpacing + 0.014f, eyeY, zFace, 0.056f, 0.068f, 0.024f, inkR, inkG, inkB)
                drawDeadpanBrow(headM, -eyeSpacing, eyeY + 0.042f, zFace + 0.010f, 0f, inkR, inkG, inkB, thick = 0.026f)
                drawDeadpanBrow(headM, eyeSpacing, eyeY + 0.074f, zFace + 0.010f, -14f, inkR, inkG, inkB, thick = 0.026f)
            }
            FacialExpression.SAD -> {
                for (ex in listOf(-eyeSpacing, eyeSpacing)) {
                    drawMatrixSphere(headM, ex, eyeY - 0.010f, zFace, 0.056f, 0.064f, 0.024f, inkR, inkG, inkB)
                }
                drawDeadpanBrow(headM, -eyeSpacing, eyeY + 0.044f, zFace + 0.010f, 18f, inkR, inkG, inkB, thick = 0.026f)
                drawDeadpanBrow(headM, eyeSpacing, eyeY + 0.044f, zFace + 0.010f, -18f, inkR, inkG, inkB, thick = 0.026f)
            }
            FacialExpression.HAPPY -> {
                // Bright clean oval eyes with subtle upbeat brows
                for (ex in listOf(-eyeSpacing, eyeSpacing)) {
                    drawMatrixSphere(headM, ex, eyeY + 0.005f, zFace, 0.064f, 0.082f, 0.024f, inkR, inkG, inkB)
                    drawMatrixSphere(headM, ex + 0.012f, eyeY + 0.020f, zFace + 0.012f, 0.020f, 0.020f, 0.010f, 1f, 1f, 1f, emissive = 0.4f)
                }
                drawDeadpanBrow(headM, -eyeSpacing, eyeY + 0.072f, zFace + 0.008f, 6f, inkR, inkG, inkB, thick = 0.022f)
                drawDeadpanBrow(headM, eyeSpacing, eyeY + 0.072f, zFace + 0.008f, -6f, inkR, inkG, inkB, thick = 0.022f)
            }
            FacialExpression.NEUTRAL, FacialExpression.CONFIDENT -> {
                // Iconic RicksClips deadpan look: vertical dot eyes tucked right under heavy flat eyelids
                for (ex in listOf(-eyeSpacing, eyeSpacing)) {
                    drawMatrixSphere(headM, ex, eyeY - 0.008f, zFace, 0.056f, 0.070f, 0.024f, inkR, inkG, inkB)
                    // Heavy flat horizontal lid bar resting across upper third of eye
                    drawMatrixBox(headM, ex, eyeY + 0.028f, zFace + 0.009f, 0.105f, 0.024f, 0.018f, inkR, inkG, inkB)
                }
            }
        }

        // Deadpan / Lip-Synced Mouth
        val mouthY = 0.228f
        val open = mouthOpen.coerceIn(0f, 1f)
        when {
            open > 0.08f -> {
                // Clean animated oval cartoon mouth driven by audio RMS envelope
                val mw = 0.095f + open * 0.055f
                val mh = 0.036f + open * 0.095f
                drawMatrixSphere(headM, 0f, mouthY, zFace, mw, mh, 0.024f, inkR, inkG, inkB)
                if (open > 0.42f) {
                    drawMatrixSphere(headM, 0f, mouthY - mh * 0.22f, zFace + 0.008f, mw * 0.62f, mh * 0.36f, 0.016f, 0.85f, 0.36f, 0.36f)
                }
            }
            expression == FacialExpression.SHOCKED -> {
                // Tall dark-brown shock "O" mouth
                drawMatrixSphere(headM, 0f, mouthY, zFace, 0.082f, 0.105f, 0.024f, inkR, inkG, inkB)
            }
            expression == FacialExpression.HAPPY -> {
                // Crisp upturned smile bar
                drawMatrixBox(headM, 0f, mouthY - 0.006f, zFace, 0.115f, 0.022f, 0.018f, inkR, inkG, inkB)
                drawDeadpanBrow(headM, -0.062f, mouthY + 0.006f, zFace, -34f, inkR, inkG, inkB, width = 0.042f, thick = 0.020f)
                drawDeadpanBrow(headM, 0.062f, mouthY + 0.006f, zFace, 34f, inkR, inkG, inkB, width = 0.042f, thick = 0.020f)
            }
            expression == FacialExpression.ANGRY -> {
                drawMatrixBox(headM, 0f, mouthY, zFace, 0.125f, 0.032f, 0.020f, inkR, inkG, inkB)
            }
            expression == FacialExpression.SAD -> {
                drawMatrixBox(headM, 0f, mouthY + 0.004f, zFace, 0.088f, 0.020f, 0.018f, inkR, inkG, inkB)
                drawDeadpanBrow(headM, -0.048f, mouthY - 0.008f, zFace, 32f, inkR, inkG, inkB, width = 0.036f, thick = 0.018f)
                drawDeadpanBrow(headM, 0.048f, mouthY - 0.008f, zFace, -32f, inkR, inkG, inkB, width = 0.036f, thick = 0.018f)
            }
            else -> {
                // Classic tiny deadpan flat/slightly-unimpressed mouth dash
                drawMatrixBox(headM, if (expression == FacialExpression.CONFUSED) 0.018f else 0f, mouthY, zFace, 0.088f, 0.020f, 0.018f, inkR, inkG, inkB)
            }
        }
    }

    private fun drawDeadpanBrow(
        headM: FloatArray,
        x: Float, y: Float, z: Float,
        tiltDeg: Float,
        r: Float, g: Float, b: Float,
        width: Float = 0.115f,
        thick: Float = 0.024f
    ) {
        val m = headM.clone()
        Matrix.translateM(m, 0, x, y, z)
        Matrix.rotateM(m, 0, tiltDeg, 0f, 0f, 1f)
        drawMatrixBox(m, 0f, 0f, 0f, width, thick, 0.018f, r, g, b)
    }

    /**
     * Renders a crisp, camera-billboarded 3D comic reaction bubble ("!", "?", or "!!") floating above
     * a character's head with elastic pop-in bounce and dark-brown ink border.
     */
    private fun drawReactionBubble(ec: EvaluatedCharacter, isNoodleRig: Boolean) {
        if (outlinePassActive) endOutlinePass()
        val bubble = ec.reactionBubble
        if (bubble == ReactionBubbleType.NONE) return

        val s = ec.profile.scale.coerceIn(0.65f, 1.55f)
        val age = ec.reactionBubbleAgeSec.coerceAtLeast(0f)
        // Snappy elastic pop-in over 0.22s, settling to 1.0 with subtle comic pulse
        val popScale = if (age < 0.22f) {
            val u = (age / 0.22f).coerceIn(0f, 1f)
            val overshoot = sin(u * PI.toFloat()) * 0.26f
            (u * (2f - u) + overshoot).coerceIn(0.15f, 1.24f)
        } else {
            1.0f + sin((age - 0.22f) * 5.2f) * 0.035f
        }
        val floatBob = sin(age * 4.0f) * 0.035f

        val headClearanceY = when {
            ec.rigType == RigType.VEHICLE -> 1.85f
            ec.profile.species != CharacterSpecies.HUMAN -> 1.95f
            isNoodleRig -> 2.38f
            else -> 2.48f
        }
        val bx = ec.worldX
        val by = ec.worldY + (headClearanceY + ec.pose.bobY + ec.pose.jumpArcY + floatBob) * s
        val bz = ec.worldZ

        // Billboard yaw toward camera so "!" / "?" always faces the viewer squarely
        val camYawDeg = Math.toDegrees(atan2((currentCamEye.x - bx).toDouble(), (currentCamEye.z - bz).toDouble())).toFloat()
        val bM = FloatArray(16)
        Matrix.setIdentityM(bM, 0)
        Matrix.translateM(bM, 0, bx, by, bz)
        Matrix.rotateM(bM, 0, camYawDeg, 0f, 1f, 0f)
        val bs = s * popScale
        Matrix.scaleM(bM, 0, bs, bs, bs)

        val inkR = 0.165f; val inkG = 0.086f; val inkB = 0.071f // #2A1612 dark brown ink border
        val bubbleW = if (bubble == ReactionBubbleType.DOUBLE_EXCLAMATION) 0.62f else 0.48f

        // Dark-brown comic outline backing + bright flat-white bubble pill + little pointer tail
        drawMatrixSphere(bM, 0f, 0.08f, -0.012f, bubbleW + 0.075f, 0.50f, 0.14f, inkR, inkG, inkB, emissive = 0.05f)
        drawMatrixSphere(bM, 0f, 0.08f, 0.0f, bubbleW, 0.43f, 0.13f, 1f, 1f, 1f, emissive = 0.34f)
        // Downward speech pointer
        drawMatrixSphere(bM, 0f, -0.17f, -0.008f, 0.13f, 0.15f, 0.09f, inkR, inkG, inkB)
        drawMatrixSphere(bM, 0f, -0.15f, 0.004f, 0.09f, 0.11f, 0.08f, 1f, 1f, 1f, emissive = 0.34f)

        // High-contrast symbol rendered proudly on the front of the bubble
        val zSym = 0.075f
        when (bubble) {
            ReactionBubbleType.EXCLAMATION -> {
                val r = 0.90f; val g = 0.18f; val b = 0.18f
                drawMatrixBox(bM, 0f, 0.145f, zSym, 0.074f, 0.195f, 0.028f, r, g, b, emissive = 0.35f)
                drawMatrixSphere(bM, 0f, -0.015f, zSym, 0.076f, 0.076f, 0.032f, r, g, b, emissive = 0.35f)
            }
            ReactionBubbleType.DOUBLE_EXCLAMATION -> {
                val r = 0.92f; val g = 0.15f; val b = 0.18f
                for (sx in listOf(-0.085f, 0.085f)) {
                    drawMatrixBox(bM, sx, 0.145f, zSym, 0.068f, 0.195f, 0.028f, r, g, b, emissive = 0.38f)
                    drawMatrixSphere(bM, sx, -0.015f, zSym, 0.070f, 0.070f, 0.032f, r, g, b, emissive = 0.38f)
                }
            }
            ReactionBubbleType.QUESTION -> {
                // Crisp cobalt-amber stylized "?" mark built from clean geometric strokes
                val r = 0.14f; val g = 0.44f; val b = 0.92f
                // Top curve bar
                drawMatrixBox(bM, 0.005f, 0.215f, zSym, 0.155f, 0.052f, 0.028f, r, g, b, emissive = 0.32f)
                // Left hook nub
                drawMatrixBox(bM, -0.058f, 0.180f, zSym, 0.048f, 0.064f, 0.028f, r, g, b, emissive = 0.32f)
                // Right vertical descent
                drawMatrixBox(bM, 0.062f, 0.165f, zSym, 0.050f, 0.095f, 0.028f, r, g, b, emissive = 0.32f)
                // Mid inward bend + lower stem
                drawMatrixBox(bM, 0.022f, 0.118f, zSym, 0.090f, 0.046f, 0.028f, r, g, b, emissive = 0.32f)
                drawMatrixBox(bM, 0f, 0.075f, zSym, 0.054f, 0.075f, 0.028f, r, g, b, emissive = 0.32f)
                // Question dot
                drawMatrixSphere(bM, 0f, -0.018f, zSym, 0.068f, 0.068f, 0.032f, r, g, b, emissive = 0.32f)
            }
            ReactionBubbleType.HEART -> {
                val r = 0.96f; val g = 0.22f; val b = 0.38f
                drawMatrixSphere(bM, -0.055f, 0.155f, zSym, 0.115f, 0.115f, 0.035f, r, g, b, emissive = 0.42f)
                drawMatrixSphere(bM, 0.055f, 0.155f, zSym, 0.115f, 0.115f, 0.035f, r, g, b, emissive = 0.42f)
                drawMatrixBox(bM, 0f, 0.065f, zSym, 0.125f, 0.125f, 0.03f, r, g, b, emissive = 0.42f)
            }
            ReactionBubbleType.LAUGH -> {
                val r = 0.98f; val g = 0.78f; val b = 0.14f
                drawMatrixSphere(bM, 0f, 0.11f, zSym, 0.22f, 0.22f, 0.035f, r, g, b, emissive = 0.38f)
                drawMatrixBox(bM, -0.05f, 0.14f, zSym + 0.015f, 0.045f, 0.028f, 0.02f, 0.18f, 0.12f, 0.06f)
                drawMatrixBox(bM, 0.05f, 0.14f, zSym + 0.015f, 0.045f, 0.028f, 0.02f, 0.18f, 0.12f, 0.06f)
                drawMatrixBox(bM, 0f, 0.06f, zSym + 0.015f, 0.105f, 0.055f, 0.02f, 0.92f, 0.25f, 0.28f)
            }
            ReactionBubbleType.ANGER -> {
                val r = 0.95f; val g = 0.18f; val b = 0.18f
                drawMatrixBox(bM, 0f, 0.11f, zSym, 0.19f, 0.042f, 0.03f, r, g, b, emissive = 0.42f)
                drawMatrixBox(bM, 0f, 0.11f, zSym, 0.042f, 0.19f, 0.03f, r, g, b, emissive = 0.42f)
            }
            ReactionBubbleType.SWEAT -> {
                val r = 0.22f; val g = 0.68f; val b = 0.98f
                drawMatrixSphere(bM, 0f, 0.08f, zSym, 0.14f, 0.18f, 0.035f, r, g, b, emissive = 0.38f)
                drawMatrixSphere(bM, 0f, 0.19f, zSym, 0.08f, 0.10f, 0.035f, r, g, b, emissive = 0.38f)
            }
            ReactionBubbleType.IDEA -> {
                val r = 1.0f; val g = 0.86f; val b = 0.20f
                drawMatrixSphere(bM, 0f, 0.15f, zSym, 0.16f, 0.18f, 0.035f, r, g, b, emissive = 0.55f)
                drawMatrixBox(bM, 0f, 0.01f, zSym, 0.08f, 0.07f, 0.03f, 0.55f, 0.58f, 0.62f)
            }
            ReactionBubbleType.SPARKLES -> {
                val r = 1.0f; val g = 0.84f; val b = 0.28f
                drawMatrixBox(bM, 0f, 0.12f, zSym, 0.18f, 0.038f, 0.03f, r, g, b, emissive = 0.55f)
                drawMatrixBox(bM, 0f, 0.12f, zSym, 0.038f, 0.18f, 0.03f, r, g, b, emissive = 0.55f)
                drawMatrixSphere(bM, 0.09f, 0.21f, zSym, 0.05f, 0.05f, 0.03f, 1f, 0.96f, 0.65f, emissive = 0.55f)
            }
            ReactionBubbleType.NONE -> Unit
        }
    }

    /**
     * Renders stylized low-poly 3D animals (all 26 basic species: quadrupeds, birds, monkey, frog, turtle)
     * with articulated limbs/wings/tails, species anatomy (ears, manes, antlers, trunks, beaks, shells),
     * animated lip-sync mouth/beak opening, and full Cel-Toon outline & 2.5D support.
     */
    private fun drawEvaluatedAnimal(
        ec: EvaluatedCharacter,
        shadowsEnabled: Boolean,
        shadowStrength: Float,
        isSelected: Boolean,
        is25D: Boolean,
        drawOutlines: Boolean
    ) {
        val c = ec.profile
        val p = ec.pose
        val s = c.scale.coerceIn(0.6f, 1.6f)
        val hs = c.headScale.coerceIn(0.82f, 1.38f)
        val tw = c.torsoWidth.coerceIn(0.8f, 1.3f)

        val (bodyR, bodyG, bodyB) = WorldGeometry.hexToRgb(c.shirtColorHex)
        val (secR, secG, secB) = WorldGeometry.hexToRgb(c.pantsColorHex)
        val (bellyR, bellyG, bellyB) = WorldGeometry.hexToRgb(c.skinColorHex)
        val (maneR, maneG, maneB) = WorldGeometry.hexToRgb(c.hairColorHex)
        val (accR, accG, accB) = WorldGeometry.hexToRgb(c.accentColorHex, Triple(0.95f, 0.65f, 0.2f))
        val (eyeR, eyeG, eyeB) = WorldGeometry.hexToRgb(c.eyeColorHex)

        if (shadowsEnabled) {
            val jumpShadowScale = (1f - p.jumpArcY * 0.35f).coerceIn(0.42f, 1f)
            val shadowAlpha = ((0.20f + shadowStrength * 0.45f) * jumpShadowScale).coerceIn(0.10f, 0.65f)
            drawBox(ec.worldX, 0.015f, ec.worldZ, 1.15f * s * jumpShadowScale, 0.015f, 1.15f * s * jumpShadowScale, 0.03f, 0.04f, 0.07f, 0f, alpha = shadowAlpha)
        }
        if (isSelected) {
            drawBox(ec.worldX, 0.025f, ec.worldZ, 1.38f * s, 0.02f, 1.38f * s, 0.39f, 0.52f, 1.0f, 0.85f, alpha = 0.55f)
        }

        val root = FloatArray(16)
        Matrix.setIdentityM(root, 0)
        Matrix.translateM(root, 0, ec.worldX, ec.worldY + (p.bobY + p.jumpArcY) * s, ec.worldZ)
        val effectiveRotY = if (is25D) ec.rotationY * 0.45f + sin(p.bobY * 10f) * 4f else ec.rotationY
        Matrix.rotateM(root, 0, effectiveRotY, 0f, 1f, 0f)
        val zScale = if (is25D) s * 0.68f else s
        Matrix.scaleM(root, 0, s, s, zScale)

        val isBird = c.species in setOf(
            CharacterSpecies.DUCK, CharacterSpecies.CHICKEN, CharacterSpecies.EAGLE,
            CharacterSpecies.PENGUIN, CharacterSpecies.OWL
        )
        val isMonkey = c.species == CharacterSpecies.MONKEY
        val isFrog = c.species == CharacterSpecies.FROG
        val isTurtle = c.species == CharacterSpecies.TURTLE

        fun renderAnimalPass(isOutlinePass: Boolean) {
            if (isOutlinePass) beginOutlinePass() else if (outlinePassActive) endOutlinePass()

            when {
                isBird -> {
                    // Bipedal Stylized Bird (Duck, Chicken, Eagle, Penguin, Owl)
                    val isPenguin = c.species == CharacterSpecies.PENGUIN
                    val legH = if (isPenguin) 0.22f else 0.34f
                    val bodyW = if (isPenguin) 0.54f * tw else 0.52f * tw
                    val bodyH = if (isPenguin) 0.78f else 0.50f
                    val bodyL = if (isPenguin) 0.46f else 0.64f
                    val bodyY = legH + bodyH * 0.46f

                    // Feet & Legs
                    drawLimb(root, -0.14f, legH, 0f, p.leftLegPitch, 0f, 0.09f, legH, 0.11f, accR, accG, accB, accR, accG, accB, isLeg = true, outlineOnly = isOutlinePass)
                    drawLimb(root, 0.14f, legH, 0f, p.rightLegPitch, 0f, 0.09f, legH, 0.11f, accR, accG, accB, accR, accG, accB, isLeg = true, outlineOnly = isOutlinePass)
                    if (!isOutlinePass) {
                        drawMatrixBox(root, -0.14f, 0.03f, 0.08f, 0.17f, 0.05f, 0.22f, accR, accG, accB)
                        drawMatrixBox(root, 0.14f, 0.03f, 0.08f, 0.17f, 0.05f, 0.22f, accR, accG, accB)
                    }

                    // Body + Belly
                    val bodyM = root.clone()
                    Matrix.translateM(bodyM, 0, 0f, bodyY, 0f)
                    Matrix.rotateM(bodyM, 0, p.torsoLean * 0.6f, 1f, 0f, 0f)
                    drawMatrixBox(bodyM, 0f, 0f, 0f, bodyW, bodyH, bodyL, bodyR, bodyG, bodyB)
                    if (!isOutlinePass) {
                        drawMatrixBox(bodyM, 0f, -0.02f, bodyL * 0.42f, bodyW * 0.72f, bodyH * 0.76f, 0.10f, bellyR, bellyG, bellyB)
                    }

                    // Flapping Wings driven directly by Bird rig wingFlap channel
                    val wingFlap = if (p.wingFlap > 0.1f) p.wingFlap else (p.leftArmRoll * 0.7f + abs(p.leftArmPitch) * 0.55f)
                    val wingSpan = if (c.species == CharacterSpecies.EAGLE) 0.56f else 0.34f
                    for (side in listOf(-1f, 1f)) {
                        val wM = bodyM.clone()
                        Matrix.translateM(wM, 0, side * (bodyW * 0.52f), 0.08f, 0f)
                        Matrix.rotateM(wM, 0, side * (12f + wingFlap), 0f, 0f, 1f)
                        drawMatrixBox(wM, side * 0.06f, -wingSpan * 0.35f, -0.02f, 0.10f, wingSpan, bodyL * 0.68f, secR, secG, secB)
                    }

                    // Tail feathers
                    drawMatrixBox(bodyM, 0f, 0.06f, -bodyL * 0.56f, bodyW * 0.46f, 0.16f, 0.24f, secR, secG, secB)

                    // Head + Beak + Lip-Sync
                    val headM = bodyM.clone()
                    Matrix.translateM(headM, 0, 0f, bodyH * 0.55f, if (isPenguin) 0.02f else bodyL * 0.22f)
                    Matrix.rotateM(headM, 0, p.headYaw, 0f, 1f, 0f)
                    Matrix.rotateM(headM, 0, p.headPitch, 1f, 0f, 0f)
                    Matrix.scaleM(headM, 0, hs, hs, hs)

                    val headR = if (c.species == CharacterSpecies.EAGLE) bellyR else bodyR
                    val headG = if (c.species == CharacterSpecies.EAGLE) bellyG else bodyG
                    val headB = if (c.species == CharacterSpecies.EAGLE) bellyB else bodyB
                    drawMatrixBox(headM, 0f, 0.20f, 0f, 0.42f, 0.40f, 0.40f, headR, headG, headB)

                    // Species crest/tufts
                    if (c.species == CharacterSpecies.CHICKEN) {
                        drawMatrixBox(headM, 0f, 0.44f, 0.02f, 0.09f, 0.14f, 0.24f, accR, accG, accB)
                        drawMatrixBox(headM, 0f, 0.04f, 0.22f, 0.08f, 0.10f, 0.08f, accR, accG, accB)
                    } else if (c.species == CharacterSpecies.OWL) {
                        drawMatrixBox(headM, -0.17f, 0.43f, 0.02f, 0.09f, 0.12f, 0.09f, maneR, maneG, maneB)
                        drawMatrixBox(headM, 0.17f, 0.43f, 0.02f, 0.09f, 0.12f, 0.09f, maneR, maneG, maneB)
                    }

                    // Upper & Lower Beak (Lip-Sync jaw!)
                    val beakW = if (c.species == CharacterSpecies.DUCK) 0.24f else 0.14f
                    val beakL = if (c.species == CharacterSpecies.DUCK) 0.24f else 0.18f
                    drawMatrixBox(headM, 0f, 0.18f, 0.22f + beakL * 0.35f, beakW, 0.08f, beakL, accR, accG, accB)
                    val jawDrop = ec.mouthOpen.coerceIn(0f, 1f) * 0.085f
                    drawMatrixBox(headM, 0f, 0.11f - jawDrop, 0.20f + beakL * 0.30f, beakW * 0.88f, 0.06f, beakL * 0.85f, accR * 0.85f, accG * 0.85f, accB * 0.85f)

                    if (!isOutlinePass) {
                        drawAnimalEyes(headM, 0.12f, 0.25f, 0.205f, eyeR, eyeG, eyeB, ec.expression, isOwl = c.species == CharacterSpecies.OWL)
                    }
                }

                isFrog -> {
                    // Crouched Wide Pond Frog with Bulging Top Eyes & Lip-Sync Mouth
                    drawMatrixBox(root, 0f, 0.26f, 0f, 0.68f * tw, 0.34f, 0.66f, bodyR, bodyG, bodyB)
                    if (!isOutlinePass) {
                        drawMatrixBox(root, 0f, 0.16f, 0.06f, 0.56f * tw, 0.14f, 0.56f, bellyR, bellyG, bellyB)
                    }
                    // 4 Crouched Frog Legs
                    drawLimb(root, -0.34f, 0.24f, 0.18f, p.leftArmPitch * 0.4f, 0f, 0.14f, 0.24f, 0.16f, secR, secG, secB, bodyR, bodyG, bodyB, isLeg = true, outlineOnly = isOutlinePass)
                    drawLimb(root, 0.34f, 0.24f, 0.18f, p.rightArmPitch * 0.4f, 0f, 0.14f, 0.24f, 0.16f, secR, secG, secB, bodyR, bodyG, bodyB, isLeg = true, outlineOnly = isOutlinePass)
                    drawLimb(root, -0.38f, 0.26f, -0.18f, p.leftLegPitch * 0.5f, 0f, 0.18f, 0.26f, 0.22f, secR, secG, secB, bodyR, bodyG, bodyB, isLeg = true, outlineOnly = isOutlinePass)
                    drawLimb(root, 0.38f, 0.26f, -0.18f, p.rightLegPitch * 0.5f, 0f, 0.18f, 0.26f, 0.22f, secR, secG, secB, bodyR, bodyG, bodyB, isLeg = true, outlineOnly = isOutlinePass)

                    // Frog Head + Top Bulging Eyes
                    val headM = root.clone()
                    Matrix.translateM(headM, 0, 0f, 0.42f, 0.16f)
                    Matrix.rotateM(headM, 0, p.headYaw, 0f, 1f, 0f)
                    Matrix.scaleM(headM, 0, hs, hs, hs)
                    drawMatrixBox(headM, 0f, 0.12f, 0.02f, 0.62f, 0.28f, 0.48f, bodyR, bodyG, bodyB)
                    drawMatrixBox(headM, -0.18f, 0.32f, 0.08f, 0.17f, 0.17f, 0.17f, bodyR, bodyG, bodyB)
                    drawMatrixBox(headM, 0.18f, 0.32f, 0.08f, 0.17f, 0.17f, 0.17f, bodyR, bodyG, bodyB)
                    if (!isOutlinePass) {
                        drawAnimalEyes(headM, 0.18f, 0.33f, 0.17f, eyeR, eyeG, eyeB, ec.expression)
                        val mouthH = 0.04f + ec.mouthOpen.coerceIn(0f, 1f) * 0.11f
                        drawMatrixBox(headM, 0f, 0.07f, 0.265f, 0.40f, mouthH, 0.03f, 0.72f, 0.20f, 0.25f)
                    }
                }

                isMonkey -> {
                    // Agile Semi-Bipedal Monkey with Round Ears, Face Mask & Long Curled Tail
                    val legH = 0.52f
                    val hipY = legH + 0.06f
                    val torsoH = 0.56f
                    drawLimb(root, -0.15f * tw, hipY, 0f, p.leftLegPitch, 0f, 0.18f, legH, 0.18f, bodyR, bodyG, bodyB, bellyR, bellyG, bellyB, isLeg = true, outlineOnly = isOutlinePass)
                    drawLimb(root, 0.15f * tw, hipY, 0f, p.rightLegPitch, 0f, 0.18f, legH, 0.18f, bodyR, bodyG, bodyB, bellyR, bellyG, bellyB, isLeg = true, outlineOnly = isOutlinePass)

                    val upper = root.clone()
                    Matrix.translateM(upper, 0, 0f, hipY, 0f)
                    Matrix.rotateM(upper, 0, p.torsoTwist, 0f, 1f, 0f)
                    Matrix.rotateM(upper, 0, p.torsoLean, 1f, 0f, 0f)
                    drawMatrixBox(upper, 0f, torsoH * 0.5f, 0f, 0.48f * tw, torsoH, 0.32f, bodyR, bodyG, bodyB)
                    if (!isOutlinePass) {
                        drawMatrixBox(upper, 0f, torsoH * 0.48f, 0.15f, 0.32f * tw, torsoH * 0.72f, 0.06f, bellyR, bellyG, bellyB)
                    }
                    // Long swinging arms (+ held prop like jalebi box in right hand!)
                    val monkeyArmH = 0.62f
                    drawLimb(upper, -0.34f * tw, torsoH - 0.08f, 0f, p.leftArmPitch, p.leftArmRoll, 0.15f, monkeyArmH, 0.16f, bodyR, bodyG, bodyB, bellyR, bellyG, bellyB, isLeg = false, outlineOnly = isOutlinePass)
                    drawLimb(upper, 0.34f * tw, torsoH - 0.08f, 0f, p.rightArmPitch, p.rightArmRoll, 0.15f, monkeyArmH, 0.16f, bodyR, bodyG, bodyB, bellyR, bellyG, bellyB, isLeg = false, outlineOnly = isOutlinePass)
                    if (ec.heldItem != null) {
                        drawHeldPropAtHand(upper, 0.34f * tw, torsoH - 0.08f, monkeyArmH, p.rightArmPitch, p.rightArmRoll, ec.heldItem, isOutlinePass)
                    }

                    // Long Curling Tail driven directly by Monkey rig tailWag & tailPitch
                    val tailWag = if (abs(p.tailWag) > 0.01f) p.tailWag else sin(p.leftLegPitch * 0.06f) * 14f
                    val tailM = upper.clone()
                    Matrix.translateM(tailM, 0, 0f, 0.12f, -0.18f)
                    Matrix.rotateM(tailM, 0, tailWag, 0f, 1f, 0f)
                    Matrix.rotateM(tailM, 0, p.tailPitch, 1f, 0f, 0f)
                    drawMatrixBox(tailM, 0f, 0.04f, -0.22f, 0.08f, 0.08f, 0.42f, secR, secG, secB)
                    drawMatrixBox(tailM, 0f, 0.24f, -0.40f, 0.08f, 0.36f, 0.08f, secR, secG, secB)
                    drawMatrixBox(tailM, 0f, 0.40f, -0.30f, 0.08f, 0.08f, 0.18f, secR, secG, secB)

                    // Head + Round Monkey Ears + Muzzle
                    val headM = upper.clone()
                    Matrix.translateM(headM, 0, 0f, torsoH + 0.02f, 0f)
                    Matrix.rotateM(headM, 0, p.headYaw, 0f, 1f, 0f)
                    Matrix.rotateM(headM, 0, p.headPitch, 1f, 0f, 0f)
                    Matrix.rotateM(headM, 0, p.headRoll, 0f, 0f, 1f)
                    Matrix.scaleM(headM, 0, hs, hs, hs)
                    drawMatrixBox(headM, 0f, 0.28f, 0f, 0.48f, 0.46f, 0.44f, bodyR, bodyG, bodyB)
                    drawMatrixBox(headM, -0.29f, 0.30f, 0f, 0.12f, 0.18f, 0.08f, bellyR, bellyG, bellyB)
                    drawMatrixBox(headM, 0.29f, 0.30f, 0f, 0.12f, 0.18f, 0.08f, bellyR, bellyG, bellyB)
                    drawMatrixBox(headM, 0f, 0.20f, 0.22f, 0.34f, 0.22f, 0.16f, bellyR, bellyG, bellyB)
                    if (!isOutlinePass) {
                        drawAnimalEyes(headM, 0.11f, 0.33f, 0.225f, eyeR, eyeG, eyeB, ec.expression)
                        val mH = 0.035f + ec.mouthOpen.coerceIn(0f, 1f) * 0.09f
                        drawMatrixBox(headM, 0f, 0.15f, 0.305f, 0.18f, mH, 0.02f, 0.55f, 0.16f, 0.18f)
                    }
                }

                else -> {
                    // Quadruped Animal Rig (18 species including Dog, Cat, Lion, Tiger, Elephant, Horse, Cow, Sheep, Goat, Pig, Bear, Rabbit, Deer, Fox, Wolf, Panda, Giraffe, Zebra, Turtle)
                    val isElephant = c.species == CharacterSpecies.ELEPHANT
                    val isGiraffe = c.species == CharacterSpecies.GIRAFFE
                    val isHorseOrZebra = c.species == CharacterSpecies.HORSE || c.species == CharacterSpecies.ZEBRA
                    val isDeer = c.species == CharacterSpecies.DEER
                    val isSheep = c.species == CharacterSpecies.SHEEP
                    val isBearOrPanda = c.species == CharacterSpecies.BEAR || c.species == CharacterSpecies.PANDA
                    val isRabbit = c.species == CharacterSpecies.RABBIT

                    val legH = when {
                        isTurtle -> 0.22f
                        isRabbit -> 0.34f
                        isGiraffe || isHorseOrZebra || isDeer -> 0.72f
                        isElephant -> 0.62f
                        else -> 0.46f
                    }
                    val legThick = when {
                        isElephant -> 0.24f
                        isBearOrPanda -> 0.20f
                        isDeer || isGiraffe -> 0.12f
                        else -> 0.15f
                    }
                    val bodyW = when {
                        isTurtle -> 0.78f * tw
                        isElephant -> 0.86f * tw
                        isSheep -> 0.74f * tw
                        isBearOrPanda -> 0.68f * tw
                        isDeer -> 0.46f * tw
                        else -> 0.54f * tw
                    }
                    val bodyH = when {
                        isTurtle -> 0.36f
                        isElephant -> 0.68f
                        isSheep -> 0.56f
                        isBearOrPanda -> 0.54f
                        else -> 0.44f
                    }
                    val bodyL = when {
                        isTurtle -> 0.92f
                        isElephant -> 1.18f
                        isHorseOrZebra || isGiraffe -> 1.02f
                        isRabbit -> 0.66f
                        else -> 0.90f
                    }
                    val bodyY = legH + bodyH * 0.45f
                    val legX = bodyW * 0.35f
                    val legZ = bodyL * 0.34f

                    // 4 Articulated Legs (diagonal gait)
                    val lR = if (c.species == CharacterSpecies.PANDA || isSheep) secR else bodyR * 0.92f
                    val lG = if (c.species == CharacterSpecies.PANDA || isSheep) secG else bodyG * 0.92f
                    val lB = if (c.species == CharacterSpecies.PANDA || isSheep) secB else bodyB * 0.92f
                    drawLimb(root, -legX, legH, legZ, p.leftLegPitch, 0f, legThick, legH, legThick, lR, lG, lB, secR, secG, secB, isLeg = true, outlineOnly = isOutlinePass)
                    drawLimb(root, legX, legH, legZ, p.rightLegPitch, 0f, legThick, legH, legThick, lR, lG, lB, secR, secG, secB, isLeg = true, outlineOnly = isOutlinePass)
                    drawLimb(root, -legX, legH, -legZ, p.rightLegPitch, 0f, legThick, legH, legThick, lR, lG, lB, secR, secG, secB, isLeg = true, outlineOnly = isOutlinePass)
                    drawLimb(root, legX, legH, -legZ, p.leftLegPitch, 0f, legThick, legH, legThick, lR, lG, lB, secR, secG, secB, isLeg = true, outlineOnly = isOutlinePass)

                    // Torso / Shell / Wool / Stripes / Spots
                    val bodyM = root.clone()
                    Matrix.translateM(bodyM, 0, 0f, bodyY, 0f)
                    Matrix.rotateM(bodyM, 0, p.torsoLean * 0.4f, 1f, 0f, 0f)
                    drawMatrixBox(bodyM, 0f, 0f, 0f, bodyW, bodyH, bodyL, bodyR, bodyG, bodyB)

                    if (!isOutlinePass) {
                        when (c.species) {
                            CharacterSpecies.TURTLE -> {
                                // Layered domed shell top & golden rim
                                drawMatrixBox(bodyM, 0f, bodyH * 0.45f, 0f, bodyW * 0.78f, 0.16f, bodyL * 0.78f, secR, secG, secB)
                                drawMatrixBox(bodyM, 0f, -bodyH * 0.38f, 0f, bodyW * 1.04f, 0.08f, bodyL * 1.02f, accR, accG, accB)
                            }
                            CharacterSpecies.TIGER, CharacterSpecies.ZEBRA -> {
                                for (sz in listOf(-0.28f, -0.08f, 0.12f, 0.30f)) {
                                    drawMatrixBox(bodyM, 0f, 0.04f, sz * bodyL, bodyW + 0.02f, bodyH * 0.82f, 0.07f, secR, secG, secB)
                                }
                            }
                            CharacterSpecies.COW, CharacterSpecies.GIRAFFE -> {
                                drawMatrixBox(bodyM, -bodyW * 0.22f, 0.08f, 0.12f, bodyW * 0.58f, 0.18f, 0.22f, secR, secG, secB)
                                drawMatrixBox(bodyM, bodyW * 0.22f, -0.02f, -0.18f, bodyW * 0.58f, 0.20f, 0.24f, secR, secG, secB)
                            }
                            CharacterSpecies.PANDA -> {
                                drawMatrixBox(bodyM, 0f, 0.02f, bodyL * 0.22f, bodyW + 0.03f, bodyH + 0.02f, 0.24f, secR, secG, secB)
                            }
                            CharacterSpecies.DOG -> {
                                // Bright Collar
                                drawMatrixBox(bodyM, 0f, 0.10f, bodyL * 0.48f, bodyW * 0.72f, 0.11f, 0.12f, accR, accG, accB)
                            }
                            else -> {
                                drawMatrixBox(bodyM, 0f, -bodyH * 0.36f, 0f, bodyW * 0.72f, 0.12f, bodyL * 0.78f, bellyR, bellyG, bellyB)
                            }
                        }
                    }

                    // Animated Tail driven directly by Quadruped rig tailWag channel
                    val tailM = bodyM.clone()
                    Matrix.translateM(tailM, 0, 0f, bodyH * 0.24f, -bodyL * 0.50f)
                    val wag = if (abs(p.tailWag) > 0.01f) p.tailWag else sin(p.leftLegPitch * 0.08f + p.bobY * 18f) * 18f
                    Matrix.rotateM(tailM, 0, wag, 0f, 1f, 0f)
                    when (c.species) {
                        CharacterSpecies.RABBIT, CharacterSpecies.BEAR, CharacterSpecies.SHEEP, CharacterSpecies.PANDA, CharacterSpecies.DEER ->
                            drawMatrixBox(tailM, 0f, 0f, -0.08f, 0.16f, 0.16f, 0.16f, bellyR, bellyG, bellyB)
                        CharacterSpecies.FOX, CharacterSpecies.WOLF -> {
                            drawMatrixBox(tailM, 0f, 0.04f, -0.22f, 0.18f, 0.18f, 0.42f, bodyR, bodyG, bodyB)
                            if (!isOutlinePass) drawMatrixBox(tailM, 0f, 0.05f, -0.44f, 0.15f, 0.15f, 0.14f, bellyR, bellyG, bellyB)
                        }
                        CharacterSpecies.CAT -> {
                            drawMatrixBox(tailM, 0f, 0.22f, -0.14f, 0.08f, 0.44f, 0.08f, bodyR, bodyG, bodyB)
                        }
                        CharacterSpecies.LION -> {
                            drawMatrixBox(tailM, 0f, -0.06f, -0.24f, 0.08f, 0.08f, 0.44f, bodyR, bodyG, bodyB)
                            drawMatrixBox(tailM, 0f, -0.06f, -0.48f, 0.16f, 0.16f, 0.16f, maneR, maneG, maneB)
                        }
                        else -> drawMatrixBox(tailM, 0f, -0.08f, -0.18f, 0.10f, 0.24f, 0.12f, maneR, maneG, maneB)
                    }

                    // Neck + Head Assembly
                    val neckH = when {
                        isGiraffe -> 0.88f
                        isHorseOrZebra || isDeer -> 0.40f
                        isTurtle -> 0.10f
                        else -> 0.16f
                    }
                    val headM = bodyM.clone()
                    Matrix.translateM(headM, 0, 0f, bodyH * 0.34f, bodyL * 0.48f)
                    if (neckH > 0.20f) {
                        drawMatrixBox(headM, 0f, neckH * 0.45f, 0.04f, 0.24f, neckH, 0.26f, bodyR, bodyG, bodyB)
                        if (isHorseOrZebra && !isOutlinePass) {
                            drawMatrixBox(headM, 0f, neckH * 0.48f, -0.11f, 0.10f, neckH * 0.92f, 0.10f, maneR, maneG, maneB)
                        }
                        Matrix.translateM(headM, 0, 0f, neckH * 0.88f, 0.06f)
                    } else if (isTurtle) {
                        Matrix.translateM(headM, 0, 0f, -0.04f, 0.16f)
                    }
                    Matrix.rotateM(headM, 0, p.headYaw, 0f, 1f, 0f)
                    Matrix.rotateM(headM, 0, p.headPitch, 1f, 0f, 0f)
                    Matrix.scaleM(headM, 0, hs, hs, hs)

                    val headW = if (isElephant) 0.56f else 0.46f
                    val headH = if (isElephant) 0.52f else 0.42f
                    val headL = if (isElephant) 0.52f else 0.44f
                    val hR = if (isSheep) bellyR else if (isTurtle) bellyR else bodyR
                    val hG = if (isSheep) bellyG else if (isTurtle) bellyG else bodyG
                    val hB = if (isSheep) bellyB else if (isTurtle) bellyB else bodyB
                    drawMatrixBox(headM, 0f, headH * 0.5f, 0.08f, headW, headH, headL, hR, hG, hB)

                    // Lion Mane / Sheep Wool Top
                    if (c.species == CharacterSpecies.LION) {
                        drawMatrixBox(headM, 0f, headH * 0.52f, -0.02f, headW * 1.48f, headH * 1.45f, 0.24f, maneR, maneG, maneB)
                    } else if (isSheep) {
                        drawMatrixBox(headM, 0f, headH + 0.04f, 0.02f, headW * 1.12f, 0.16f, headL * 0.96f, bodyR, bodyG, bodyB)
                    }

                    // Snout / Muzzle / Elephant Trunk + Lip-Sync Lower Jaw
                    val jawDrop = ec.mouthOpen.coerceIn(0f, 1f) * 0.08f
                    if (isElephant) {
                        // Iconic curved Elephant Trunk + Ivory Tusks
                        drawMatrixBox(headM, 0f, 0.14f, 0.40f, 0.17f, 0.28f, 0.18f, bodyR, bodyG, bodyB)
                        drawMatrixBox(headM, 0f, -0.10f + jawDrop * 0.6f, 0.46f, 0.14f, 0.28f, 0.14f, bodyR, bodyG, bodyB)
                        drawMatrixBox(headM, -0.16f, 0.08f, 0.42f, 0.07f, 0.07f, 0.30f, accR, accG, accB)
                        drawMatrixBox(headM, 0.16f, 0.08f, 0.42f, 0.07f, 0.07f, 0.30f, accR, accG, accB)
                    } else {
                        val snoutW = when (c.species) {
                            CharacterSpecies.PIG, CharacterSpecies.COW -> 0.30f
                            CharacterSpecies.FOX, CharacterSpecies.WOLF -> 0.20f
                            else -> 0.24f
                        }
                        val snoutL = when (c.species) {
                            CharacterSpecies.HORSE, CharacterSpecies.ZEBRA, CharacterSpecies.WOLF, CharacterSpecies.FOX -> 0.30f
                            CharacterSpecies.CAT, CharacterSpecies.RABBIT -> 0.14f
                            else -> 0.22f
                        }
                        val snR = if (c.species == CharacterSpecies.PIG || c.species == CharacterSpecies.COW) bellyR else bellyR
                        val snG = if (c.species == CharacterSpecies.PIG || c.species == CharacterSpecies.COW) bellyG else bellyG
                        val snB = if (c.species == CharacterSpecies.PIG || c.species == CharacterSpecies.COW) bellyB else bellyB
                        drawMatrixBox(headM, 0f, 0.17f, 0.26f + snoutL * 0.35f, snoutW, 0.15f, snoutL, snR, snG, snB)
                        drawMatrixBox(headM, 0f, 0.07f - jawDrop, 0.24f + snoutL * 0.30f, snoutW * 0.85f, 0.07f, snoutL * 0.85f, snR * 0.85f, snG * 0.85f, snB * 0.85f)
                        if (!isOutlinePass) {
                            // Nose tip
                            val noseColor = if (c.species == CharacterSpecies.CAT || c.species == CharacterSpecies.RABBIT) Triple(0.95f, 0.56f, 0.64f) else Triple(0.10f, 0.10f, 0.13f)
                            drawMatrixBox(headM, 0f, 0.21f, 0.28f + snoutL * 0.82f, 0.09f, 0.06f, 0.04f, noseColor.first, noseColor.second, noseColor.third)
                        }
                        if (c.species == CharacterSpecies.GOAT) {
                            // Goatee beard
                            drawMatrixBox(headM, 0f, -0.02f - jawDrop, 0.30f, 0.10f, 0.14f, 0.08f, maneR, maneG, maneB)
                        }
                    }

                    // Species Ears, Horns & Antlers
                    when (c.species) {
                        CharacterSpecies.ELEPHANT -> {
                            drawMatrixBox(headM, -0.44f, 0.26f, 0.02f, 0.34f, 0.44f, 0.08f, bodyR * 0.94f, bodyG * 0.94f, bodyB * 0.94f)
                            drawMatrixBox(headM, 0.44f, 0.26f, 0.02f, 0.34f, 0.44f, 0.08f, bodyR * 0.94f, bodyG * 0.94f, bodyB * 0.94f)
                        }
                        CharacterSpecies.RABBIT -> {
                            drawMatrixBox(headM, -0.12f, 0.64f, 0.04f, 0.11f, 0.46f, 0.09f, bodyR, bodyG, bodyB)
                            drawMatrixBox(headM, 0.12f, 0.64f, 0.04f, 0.11f, 0.46f, 0.09f, bodyR, bodyG, bodyB)
                            if (!isOutlinePass) {
                                drawMatrixBox(headM, -0.12f, 0.64f, 0.09f, 0.06f, 0.36f, 0.03f, accR, accG, accB)
                                drawMatrixBox(headM, 0.12f, 0.64f, 0.09f, 0.06f, 0.36f, 0.03f, accR, accG, accB)
                            }
                        }
                        CharacterSpecies.DOG -> {
                            // Floppy hanging ears
                            drawMatrixBox(headM, -0.26f, 0.22f, 0.06f, 0.10f, 0.28f, 0.14f, maneR, maneG, maneB)
                            drawMatrixBox(headM, 0.26f, 0.22f, 0.06f, 0.10f, 0.28f, 0.14f, maneR, maneG, maneB)
                        }
                        CharacterSpecies.DEER -> {
                            drawMatrixBox(headM, -0.14f, 0.56f, 0.02f, 0.06f, 0.30f, 0.06f, maneR, maneG, maneB)
                            drawMatrixBox(headM, 0.14f, 0.56f, 0.02f, 0.06f, 0.30f, 0.06f, maneR, maneG, maneB)
                            drawMatrixBox(headM, -0.22f, 0.64f, 0.02f, 0.16f, 0.06f, 0.06f, maneR, maneG, maneB)
                            drawMatrixBox(headM, 0.22f, 0.64f, 0.02f, 0.16f, 0.06f, 0.06f, maneR, maneG, maneB)
                        }
                        CharacterSpecies.COW, CharacterSpecies.GOAT -> {
                            drawMatrixBox(headM, -0.22f, 0.48f, 0.02f, 0.08f, 0.18f, 0.08f, accR, accG, accB)
                            drawMatrixBox(headM, 0.22f, 0.48f, 0.02f, 0.08f, 0.18f, 0.08f, accR, accG, accB)
                        }
                        CharacterSpecies.GIRAFFE -> {
                            drawMatrixBox(headM, -0.11f, 0.52f, 0.04f, 0.06f, 0.18f, 0.06f, maneR, maneG, maneB)
                            drawMatrixBox(headM, 0.11f, 0.52f, 0.04f, 0.06f, 0.18f, 0.06f, maneR, maneG, maneB)
                        }
                        CharacterSpecies.TURTLE -> Unit
                        else -> {
                            // Perky / Round Ears (Cat, Fox, Wolf, Bear, Panda, Lion, Tiger, Horse, Zebra, Pig, Sheep)
                            val earH = if (c.species in setOf(CharacterSpecies.FOX, CharacterSpecies.WOLF, CharacterSpecies.CAT)) 0.20f else 0.14f
                            val eR = if (c.species == CharacterSpecies.PANDA) secR else maneR
                            val eG = if (c.species == CharacterSpecies.PANDA) secG else maneG
                            val eB = if (c.species == CharacterSpecies.PANDA) secB else maneB
                            drawMatrixBox(headM, -0.17f, headH + earH * 0.4f, 0.04f, 0.12f, earH, 0.10f, eR, eG, eB)
                            drawMatrixBox(headM, 0.17f, headH + earH * 0.4f, 0.04f, 0.12f, earH, 0.10f, eR, eG, eB)
                        }
                    }

                    // Expressive Cartoon Eyes (+ Panda Black Eye Patches)
                    if (!isOutlinePass) {
                        if (c.species == CharacterSpecies.PANDA) {
                            drawMatrixBox(headM, -0.13f, 0.27f, 0.305f, 0.14f, 0.13f, 0.02f, secR, secG, secB)
                            drawMatrixBox(headM, 0.13f, 0.27f, 0.305f, 0.14f, 0.13f, 0.02f, secR, secG, secB)
                        }
                        drawAnimalEyes(headM, 0.13f, 0.27f, 0.312f, eyeR, eyeG, eyeB, ec.expression)
                    }
                }
            }
        }

        if (drawOutlines) {
            renderAnimalPass(isOutlinePass = true)
            endOutlinePass()
        }
        renderAnimalPass(isOutlinePass = false)
    }

    /**
     * Renders a stylized 3D prop held in a character's hand (e.g. festive golden Jalebi Box with red ribbon,
     * sweet parcel, bag, or prop crate) articulated along with the character's arm rotation.
     */
    private fun drawHeldPropAtHand(
        upperMatrix: FloatArray,
        shoulderX: Float,
        shoulderY: Float,
        armLen: Float,
        armPitch: Float,
        armRoll: Float,
        heldItem: String,
        isOutlinePass: Boolean
    ) {
        val handM = upperMatrix.clone()
        Matrix.translateM(handM, 0, shoulderX, shoulderY, 0f)
        Matrix.rotateM(handM, 0, armPitch, 1f, 0f, 0f)
        Matrix.rotateM(handM, 0, armRoll, 0f, 0f, 1f)
        Matrix.translateM(handM, 0, 0f, -armLen - 0.06f, 0.14f)

        val lower = heldItem.lowercase()
        val isSweetBox = lower.contains("jalebi") || lower.contains("sweet") ||
            lower.contains("mithai") || lower.contains("box") || lower.contains("samosa") || lower.contains("cake")
        if (isSweetBox) {
            // Festive bright saffron/gold Jalebi Sweet Box with red ribbon & glowing swirl lid
            drawMatrixBox(handM, 0f, 0f, 0f, 0.34f, 0.20f, 0.30f, 0.98f, 0.72f, 0.18f)
            if (!isOutlinePass) {
                drawMatrixBox(handM, 0f, 0.09f, 0f, 0.36f, 0.045f, 0.32f, 1.0f, 0.84f, 0.32f)
                drawMatrixBox(handM, 0f, 0.01f, 0f, 0.06f, 0.22f, 0.33f, 0.88f, 0.18f, 0.24f)
                drawMatrixBox(handM, 0f, 0.01f, 0f, 0.36f, 0.22f, 0.06f, 0.88f, 0.18f, 0.24f)
                drawMatrixBox(handM, 0f, 0.135f, 0f, 0.10f, 0.05f, 0.10f, 0.95f, 0.22f, 0.26f, emissive = 0.25f)
            }
        } else {
            // Generic stylized bright parcel / prop bag
            drawMatrixBox(handM, 0f, 0f, 0f, 0.28f, 0.24f, 0.24f, 0.78f, 0.56f, 0.32f)
            if (!isOutlinePass) {
                drawMatrixBox(handM, 0f, 0.12f, 0f, 0.24f, 0.04f, 0.10f, 0.92f, 0.82f, 0.42f)
            }
        }
    }

    /**
     * Renders stylized low-poly 3D vehicles (Auto Rickshaw, Scooter, Police Car) for RigType.VEHICLE
     * with suspension bounce and rotating wheels driven by CharacterPose.wheelSpinDeg.
     */
    private fun drawEvaluatedVehicle(
        ec: EvaluatedCharacter,
        shadowsEnabled: Boolean,
        shadowStrength: Float,
        isSelected: Boolean,
        is25D: Boolean,
        drawOutlines: Boolean
    ) {
        val c = ec.profile
        val p = ec.pose
        val s = c.scale.coerceIn(0.7f, 1.6f)
        val (bodyR, bodyG, bodyB) = WorldGeometry.hexToRgb(c.shirtColorHex)
        val (secR, secG, secB) = WorldGeometry.hexToRgb(c.pantsColorHex)
        val (accR, accG, accB) = WorldGeometry.hexToRgb(c.accentColorHex, Triple(1f, 0.82f, 0.25f))

        if (shadowsEnabled) {
            val shadowAlpha = (0.22f + shadowStrength * 0.45f).coerceIn(0.16f, 0.65f)
            drawBox(ec.worldX, 0.015f, ec.worldZ, 1.45f * s, 0.015f, 2.25f * s, 0.03f, 0.04f, 0.07f, 0f, alpha = shadowAlpha)
        }
        if (isSelected) {
            drawBox(ec.worldX, 0.025f, ec.worldZ, 1.70f * s, 0.02f, 2.45f * s, 0.39f, 0.52f, 1.0f, 0.85f, alpha = 0.55f)
        }

        val root = FloatArray(16)
        Matrix.setIdentityM(root, 0)
        Matrix.translateM(root, 0, ec.worldX, ec.worldY + p.bobY * s, ec.worldZ)
        val effectiveRotY = if (is25D) ec.rotationY * 0.45f else ec.rotationY
        Matrix.rotateM(root, 0, effectiveRotY, 0f, 1f, 0f)
        Matrix.scaleM(root, 0, s, s, if (is25D) s * 0.72f else s)

        fun renderVehiclePass(isOutlinePass: Boolean) {
            if (isOutlinePass) beginOutlinePass() else if (outlinePassActive) endOutlinePass()

            val chassis = root.clone()
            Matrix.rotateM(chassis, 0, p.torsoLean, 1f, 0f, 0f)
            // Lower body & upper cabin
            drawMatrixBox(chassis, 0f, 0.52f, 0f, 1.18f, 0.52f, 2.05f, bodyR, bodyG, bodyB)
            drawMatrixBox(chassis, 0f, 1.02f, -0.10f, 1.06f, 0.56f, 1.28f, secR, secG, secB)
            if (!isOutlinePass) {
                // Windshield & headlights
                drawMatrixBox(chassis, 0f, 1.02f, 0.56f, 0.92f, 0.38f, 0.04f, 0.68f, 0.88f, 0.98f, emissive = 0.15f)
                drawMatrixBox(chassis, -0.38f, 0.54f, 1.04f, 0.20f, 0.14f, 0.05f, 1.0f, 0.94f, 0.62f, emissive = 0.8f)
                drawMatrixBox(chassis, 0.38f, 0.54f, 1.04f, 0.20f, 0.14f, 0.05f, 1.0f, 0.94f, 0.62f, emissive = 0.8f)
                drawMatrixBox(chassis, 0f, 1.34f, -0.05f, 0.42f, 0.10f, 0.20f, accR, accG, accB, emissive = 0.45f)
            }
            // 4 Rotating Wheels driven by wheelSpinDeg
            val wheelPositions = listOf(
                -0.60f to 0.62f, 0.60f to 0.62f,
                -0.60f to -0.62f, 0.60f to -0.62f
            )
            for ((wx, wz) in wheelPositions) {
                val wM = root.clone()
                Matrix.translateM(wM, 0, wx, 0.24f, wz)
                Matrix.rotateM(wM, 0, p.wheelSpinDeg, 1f, 0f, 0f)
                drawMatrixBox(wM, 0f, 0f, 0f, 0.16f, 0.44f, 0.44f, 0.10f, 0.11f, 0.14f)
                if (!isOutlinePass) {
                    drawMatrixBox(wM, if (wx < 0f) -0.085f else 0.085f, 0f, 0f, 0.02f, 0.20f, 0.20f, 0.78f, 0.80f, 0.85f)
                }
            }
        }

        if (drawOutlines) {
            renderVehiclePass(isOutlinePass = true)
            endOutlinePass()
        }
        renderVehiclePass(isOutlinePass = false)
    }

    private fun drawAnimalEyes(
        headM: FloatArray,
        eyeX: Float,
        eyeY: Float,
        eyeZ: Float,
        eyeR: Float,
        eyeG: Float,
        eyeB: Float,
        expression: FacialExpression,
        isOwl: Boolean = false
    ) {
        val eyeScaleY = if (expression == FacialExpression.SHOCKED) 1.30f else 1.0f
        val sizeMult = if (isOwl) 1.35f else 1.0f
        for (ex in listOf(-eyeX, eyeX)) {
            if (isOwl) {
                drawMatrixBox(headM, ex, eyeY, eyeZ - 0.005f, 0.15f, 0.15f, 0.02f, 0.95f, 0.78f, 0.28f)
            }
            drawMatrixBox(headM, ex, eyeY, eyeZ, 0.095f * sizeMult, 0.095f * sizeMult * eyeScaleY, 0.02f, 0.98f, 0.98f, 1f)
            drawMatrixBox(headM, ex, eyeY, eyeZ + 0.01f, 0.056f * sizeMult, 0.062f * sizeMult * eyeScaleY, 0.02f, eyeR, eyeG, eyeB)
            drawMatrixBox(headM, ex + 0.015f, eyeY + 0.016f, eyeZ + 0.02f, 0.022f, 0.022f, 0.012f, 1f, 1f, 1f, emissive = 0.7f)
        }
    }

    private fun beginOutlinePass() {
        outlinePassActive = true
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glCullFace(GLES20.GL_FRONT)
        GLES20.glUseProgram(outlineProgram)
        bindMeshVertexAttribs(MeshShape.CUBE, outAPos, outANormal)
        GLES20.glUniform3f(outUColor, outlineR, outlineG, outlineB)
        GLES20.glUniform1f(outUWidth, currentOutlineWidth)
    }

    private fun endOutlinePass() {
        outlinePassActive = false
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        GLES20.glUseProgram(boxProgram)
        bindMeshVertexAttribs(MeshShape.CUBE, aPos, aNormal)
    }

    private fun drawEyebrow(headM: FloatArray, x: Float, y: Float, tiltDeg: Float, r: Float, g: Float, b: Float) {
        val m = headM.clone()
        Matrix.translateM(m, 0, x, y, 0.258f)
        Matrix.rotateM(m, 0, tiltDeg, 0f, 0f, 1f)
        drawMatrixBox(m, 0f, 0f, 0f, 0.13f, 0.030f, 0.02f, r, g, b)
    }

    private fun drawLimb(
        parent: FloatArray,
        px: Float, py: Float, pz: Float,
        pitchDeg: Float, rollDeg: Float,
        w: Float, h: Float, d: Float,
        mainR: Float, mainG: Float, mainB: Float,
        tipR: Float, tipG: Float, tipB: Float,
        isLeg: Boolean,
        outlineOnly: Boolean
    ) {
        val m = parent.clone()
        Matrix.translateM(m, 0, px, py, pz)
        Matrix.rotateM(m, 0, pitchDeg, 1f, 0f, 0f)
        Matrix.rotateM(m, 0, rollDeg, 0f, 0f, 1f)

        val mainH = h * 0.78f
        val tipH = h * 0.22f
        drawMatrixBox(m, 0f, -mainH * 0.5f, 0f, w, mainH, d, mainR, mainG, mainB)
        if (isLeg) {
            drawMatrixBox(m, 0f, -mainH - tipH * 0.5f, 0.04f, w * 1.06f, tipH, d * 1.26f, tipR, tipG, tipB)
            if (!outlineOnly) {
                drawMatrixBox(m, 0f, -mainH - tipH + 0.025f, 0.045f, w * 1.09f, 0.045f, d * 1.30f, 0.92f, 0.93f, 0.96f)
            }
        } else {
            drawMatrixBox(m, 0f, -mainH - tipH * 0.5f, 0f, w * 0.88f, tipH, d * 0.88f, tipR, tipG, tipB)
        }
    }

    private fun drawStudioGrid() {
        for (i in -6..6 step 2) {
            val f = i.toFloat()
            drawBox(f, 0.008f, 0f, 0.025f, 0.006f, 12f, 0.39f, 0.52f, 1.0f, 0.4f, alpha = 0.22f)
            drawBox(0f, 0.008f, f, 12f, 0.006f, 0.025f, 0.39f, 0.52f, 1.0f, 0.4f, alpha = 0.22f)
        }
    }

    private fun drawEnvironmentBoxPart(
        part: BoxPart,
        is25D: Boolean,
        camParallaxX: Float,
        camParallaxY: Float,
        groundOverride: Triple<Float, Float, Float>?,
        backdropOverride: Triple<Float, Float, Float>?
    ) {
        val (r, g, b) = when {
            part.role == PartRole.GROUND && groundOverride != null -> {
                // Blend ground override while preserving slight luminance contrast between floor tiles/paths
                val lum = (part.r * 0.3f + part.g * 0.59f + part.b * 0.11f).coerceIn(0.45f, 1.35f)
                Triple((groundOverride.first * lum * 1.15f).coerceIn(0f, 1f), (groundOverride.second * lum * 1.15f).coerceIn(0f, 1f), (groundOverride.third * lum * 1.15f).coerceIn(0f, 1f))
            }
            part.role == PartRole.BACKDROP && backdropOverride != null -> {
                Triple(
                    (part.r * 0.52f + backdropOverride.first * 0.48f).coerceIn(0f, 1f),
                    (part.g * 0.52f + backdropOverride.second * 0.48f).coerceIn(0f, 1f),
                    (part.b * 0.52f + backdropOverride.third * 0.48f).coerceIn(0f, 1f)
                )
            }
            else -> Triple(part.r, part.g, part.b)
        }

        Matrix.setIdentityM(modelMatrix, 0)
        if (is25D && part.role != PartRole.GROUND) {
            val pxShift = camParallaxX * (1f - part.layer.parallaxFactor)
            val pyShift = camParallaxY * (1f - part.layer.parallaxFactor)
            Matrix.translateM(modelMatrix, 0, part.cx + pxShift, part.cy + pyShift, part.cz)
            if (part.rotY != 0f) Matrix.rotateM(modelMatrix, 0, part.rotY, 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, part.sx, part.sy, (part.sz * part.layer.flattenZ).coerceAtLeast(0.16f))
        } else {
            Matrix.translateM(modelMatrix, 0, part.cx, part.cy, part.cz)
            if (part.rotY != 0f) Matrix.rotateM(modelMatrix, 0, part.rotY, 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, part.sx, part.sy, part.sz)
        }
        submitBoxDraw(modelMatrix, r, g, b, part.emissive, 1f)
    }

    private fun drawPropPart(
        px: Float, py: Float, pz: Float, rotY: Float,
        part: BoxPart,
        is25D: Boolean,
        drawOutline: Boolean
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, px, py, pz)
        if (rotY != 0f) Matrix.rotateM(modelMatrix, 0, rotY, 0f, 1f, 0f)
        Matrix.translateM(modelMatrix, 0, part.cx, part.cy, part.cz)
        val sz = if (is25D) (part.sz * 0.6f).coerceAtLeast(0.15f) else part.sz
        Matrix.scaleM(modelMatrix, 0, part.sx, part.sy, sz)
        if (drawOutline) {
            beginOutlinePass()
            submitBoxDraw(modelMatrix, part.r, part.g, part.b, part.emissive, 1f)
            endOutlinePass()
        }
        submitBoxDraw(modelMatrix, part.r, part.g, part.b, part.emissive, 1f)
    }

    private fun drawBox(
        cx: Float, cy: Float, cz: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float,
        emissive: Float = 0f,
        alpha: Float = 1f
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, cx, cy, cz)
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        submitBoxDraw(modelMatrix, r, g, b, emissive, alpha)
    }

    private fun drawMatrixBox(
        parent: FloatArray,
        cx: Float, cy: Float, cz: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float,
        emissive: Float = 0f
    ) {
        System.arraycopy(parent, 0, normalMatrix, 0, 16)
        Matrix.translateM(normalMatrix, 0, cx, cy, cz)
        Matrix.scaleM(normalMatrix, 0, sx, sy, sz)
        submitBoxDraw(normalMatrix, r, g, b, emissive, 1f)
    }

    private fun drawMatrixSphere(
        parent: FloatArray,
        cx: Float, cy: Float, cz: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float,
        emissive: Float = 0f,
        alpha: Float = 1f
    ) {
        System.arraycopy(parent, 0, normalMatrix, 0, 16)
        Matrix.translateM(normalMatrix, 0, cx, cy, cz)
        Matrix.scaleM(normalMatrix, 0, sx, sy, sz)
        submitMeshDraw(MeshShape.SPHERE, normalMatrix, r, g, b, emissive, alpha)
    }

    private fun drawMatrixCylinder(
        parent: FloatArray,
        cx: Float, cy: Float, cz: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float,
        emissive: Float = 0f,
        alpha: Float = 1f
    ) {
        System.arraycopy(parent, 0, normalMatrix, 0, 16)
        Matrix.translateM(normalMatrix, 0, cx, cy, cz)
        Matrix.scaleM(normalMatrix, 0, sx, sy, sz)
        submitMeshDraw(MeshShape.CYLINDER, normalMatrix, r, g, b, emissive, alpha)
    }

    private fun submitBoxDraw(m: FloatArray, r: Float, g: Float, b: Float, emissive: Float, alpha: Float) {
        submitMeshDraw(MeshShape.CUBE, m, r, g, b, emissive, alpha)
    }

    private fun submitMeshDraw(shape: MeshShape, m: FloatArray, r: Float, g: Float, b: Float, emissive: Float, alpha: Float) {
        val posHandle = if (outlinePassActive) outAPos else aPos
        val normHandle = if (outlinePassActive) outANormal else aNormal
        if (activeMeshShape != shape) {
            bindMeshVertexAttribs(shape, posHandle, normHandle)
        }
        val vertCount = when (shape) {
            MeshShape.CUBE -> 36
            MeshShape.SPHERE -> sphereVertexCount
            MeshShape.CYLINDER -> cylinderVertexCount
        }
        if (vertCount <= 0) return

        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, m, 0)
        if (outlinePassActive) {
            GLES20.glUniformMatrix4fv(outUMvp, 1, false, mvpMatrix, 0)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, vertCount)
        } else {
            GLES20.glUniformMatrix4fv(uMvp, 1, false, mvpMatrix, 0)
            GLES20.glUniformMatrix4fv(uModel, 1, false, m, 0)
            GLES20.glUniform4f(uColor, r, g, b, alpha)
            GLES20.glUniform1f(uEmissive, emissive)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, vertCount)
        }
    }

    private fun bindCubeVertexAttribs(posHandle: Int, normHandle: Int) {
        bindMeshVertexAttribs(MeshShape.CUBE, posHandle, normHandle)
    }

    private fun bindMeshVertexAttribs(shape: MeshShape, posHandle: Int, normHandle: Int) {
        val buf = when (shape) {
            MeshShape.CUBE -> cubeBuffer
            MeshShape.SPHERE -> sphereBuffer
            MeshShape.CYLINDER -> cylinderBuffer
        } ?: return
        activeMeshShape = shape
        val stride = 6 * 4
        buf.position(0)
        GLES20.glEnableVertexAttribArray(posHandle)
        GLES20.glVertexAttribPointer(posHandle, 3, GLES20.GL_FLOAT, false, stride, buf)
        buf.position(3)
        GLES20.glEnableVertexAttribArray(normHandle)
        GLES20.glVertexAttribPointer(normHandle, 3, GLES20.GL_FLOAT, false, stride, buf)
    }

    private fun drawSkyGradient(top: Vec3, bottom: Vec3, fadeAlpha: Float) {
        val buf = quadBuffer ?: return
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glUseProgram(skyProgram)
        buf.position(0)
        GLES20.glEnableVertexAttribArray(skyAPos)
        GLES20.glVertexAttribPointer(skyAPos, 2, GLES20.GL_FLOAT, false, 2 * 4, buf)
        GLES20.glUniform3f(skyTopColor, top.x, top.y, top.z)
        GLES20.glUniform3f(skyBottomColor, bottom.x, bottom.y, bottom.z)
        GLES20.glUniform1f(skyFadeAlpha, if (fadeAlpha > 0f) fadeAlpha else 1f)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
    }

    private data class Atmosphere(val top: Vec3, val bottom: Vec3, val lightDir: Vec3, val lightColor: Vec3)

    private fun resolveAtmosphere(frame: EvaluatedSceneFrame): Atmosphere {
        val base = when (frame.lighting.preset) {
            LightingPreset.DAY -> Atmosphere(
                top = Vec3(0.20f, 0.50f, 0.90f),
                bottom = Vec3(0.72f, 0.87f, 0.99f),
                lightDir = Vec3(0.55f, 0.85f, 0.45f),
                lightColor = Vec3(1.0f, 0.98f, 0.92f)
            )
            LightingPreset.SUNSET -> Atmosphere(
                top = Vec3(0.16f, 0.15f, 0.38f),
                bottom = Vec3(0.92f, 0.50f, 0.36f),
                lightDir = Vec3(-0.65f, 0.45f, 0.55f),
                lightColor = Vec3(1.0f, 0.76f, 0.52f)
            )
            LightingPreset.NIGHT -> Atmosphere(
                top = Vec3(0.03f, 0.05f, 0.14f),
                bottom = Vec3(0.11f, 0.16f, 0.31f),
                lightDir = Vec3(0.35f, 0.75f, 0.4f),
                lightColor = Vec3(0.66f, 0.80f, 1.0f)
            )
            LightingPreset.OVERCAST -> Atmosphere(
                top = Vec3(0.28f, 0.34f, 0.44f),
                bottom = Vec3(0.56f, 0.62f, 0.70f),
                lightDir = Vec3(0.2f, 0.9f, 0.35f),
                lightColor = Vec3(0.88f, 0.91f, 0.96f)
            )
            LightingPreset.INDOOR -> Atmosphere(
                top = Vec3(0.11f, 0.14f, 0.21f),
                bottom = Vec3(0.20f, 0.24f, 0.33f),
                lightDir = Vec3(0.25f, 0.92f, 0.45f),
                lightColor = Vec3(1.0f, 0.95f, 0.86f)
            )
        }
        val customTop = frame.lighting.skyTopColorHex?.let {
            val (r, g, b) = WorldGeometry.hexToRgb(it)
            Vec3(r, g, b)
        } ?: base.top
        val customBot = frame.lighting.backgroundColorHex?.let {
            val (r, g, b) = WorldGeometry.hexToRgb(it)
            Vec3(r, g, b)
        } ?: base.bottom
        return base.copy(top = customTop, bottom = customBot)
    }

    private fun createFloatBuffer(data: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(data)
            position(0)
        }

    private fun createProgram(vs: String, fs: String): Int {
        val vShader = compileShader(GLES20.GL_VERTEX_SHADER, vs)
        val fShader = compileShader(GLES20.GL_FRAGMENT_SHADER, fs)
        return GLES20.glCreateProgram().also { prog ->
            GLES20.glAttachShader(prog, vShader)
            GLES20.glAttachShader(prog, fShader)
            GLES20.glLinkProgram(prog)
        }
    }

    private fun compileShader(type: Int, src: String): Int {
        return GLES20.glCreateShader(type).also { shader ->
            GLES20.glShaderSource(shader, src)
            GLES20.glCompileShader(shader)
        }
    }

    companion object {
        private const val BOX_VERTEX_SHADER = """
            attribute vec3 aPosition;
            attribute vec3 aNormal;
            uniform mat4 uMVP;
            uniform mat4 uModel;
            varying vec3 vWorldNormal;
            varying vec3 vWorldPos;
            varying float vLocalY;
            void main() {
                vec4 worldPos = uModel * vec4(aPosition, 1.0);
                vWorldPos = worldPos.xyz;
                vWorldNormal = normalize(mat3(uModel) * aNormal);
                vLocalY = aPosition.y + 0.5;
                gl_Position = uMVP * vec4(aPosition, 1.0);
            }
        """

        /**
         * Unified lightweight stylized shader supporting:
         * - Style A (0.0): Low-Poly 3D soft-gradient + subtle rim pop
         * - Style B (1.0): 2.5D Layered storybook flat-matte + gentle top gradient
         * - Style C (2.0): Cel-Shaded Toon 3-band quantized shading + crisp cartoon highlight
         */
        private const val BOX_FRAGMENT_SHADER = """
            precision mediump float;
            varying vec3 vWorldNormal;
            varying vec3 vWorldPos;
            varying float vLocalY;
            uniform vec4 uColor;
            uniform float uEmissive;
            uniform vec3 uLightDir;
            uniform vec3 uLightColor;
            uniform float uAmbient;
            uniform vec3 uFogColor;
            uniform float uFogDensity;
            uniform vec3 uCameraPos;
            uniform float uStyleMode;
            uniform float uToonIntensity;
            uniform float uShadowIntensity;
            uniform float uFlatShading;
            uniform float uSpecularBoost;
            void main() {
                vec3 n = normalize(vWorldNormal);
                vec3 l = normalize(uLightDir);
                vec3 v = normalize(uCameraPos - vWorldPos);
                float ndl = max(dot(n, l), 0.0);

                // Quantized 3-band toon diffuse
                float toonBand = (ndl > 0.62) ? 1.0 : ((ndl > 0.24) ? 0.56 : 0.14);
                float diff = mix(ndl, toonBand, clamp(uToonIntensity, 0.0, 1.0));

                // Flat shading mode emphasizes crisp geometric facets
                if (uFlatShading > 0.5) {
                    float facet = 0.72 + 0.22 * n.y + 0.12 * abs(n.x);
                    diff = mix(diff, clamp(facet, 0.35, 1.0), 0.65);
                }

                // Soft vertical material gradient (gives stylized low-poly & 2.5D depth without textures)
                float grad = mix(0.90, 1.07, clamp(vLocalY, 0.0, 1.0));

                // Shadow separation controlled by Shadow Intensity
                float shadowFloor = clamp(uAmbient * (1.12 - uShadowIntensity * 0.55), 0.18, 0.92);
                vec3 shadowTint = mix(vec3(0.86, 0.90, 1.0), vec3(1.0), diff);
                vec3 ambientLight = vec3(shadowFloor * (0.78 + 0.22 * (0.5 + 0.5 * n.y))) * shadowTint;

                // Cartoon rim & crisp specular highlight
                float rim = pow(1.0 - max(dot(n, v), 0.0), 3.0);
                float rimBoost = (uStyleMode > 2.5) ? (step(0.68, rim) * 0.06) : ((uStyleMode > 1.5) ? step(0.55, rim) * 0.20 : rim * 0.14);
                vec3 h = normalize(l + v);
                float spec = step(0.86, max(dot(n, h), 0.0)) * uSpecularBoost;

                // 2.5D Layered mode softens harsh 3D dark sides for storybook illustration warmth
                if (uStyleMode > 0.5 && uStyleMode < 1.5) {
                    diff = mix(diff, 0.78, 0.38);
                }

                // Style D (3.0): Noodle-Rig Shorts — clean matte 2-step soft cel shadow, zero plastic gloss
                vec3 lit;
                if (uStyleMode > 2.5) {
                    float cel2 = smoothstep(0.16, 0.30, ndl);
                    vec3 coolShade = vec3(0.82, 0.84, 0.91);
                    vec3 noodleLight = mix(coolShade, vec3(1.02, 1.01, 0.99), cel2);
                    lit = uColor.rgb * noodleLight + uColor.rgb * uEmissive + uLightColor * rimBoost;
                } else {
                    lit = uColor.rgb * grad * (ambientLight + uLightColor * diff)
                        + uColor.rgb * uEmissive
                        + uLightColor * (rimBoost + spec);
                }

                float dist = length(uCameraPos - vWorldPos);
                float fog = clamp(1.0 - exp(-dist * uFogDensity), 0.0, 0.70);
                vec3 finalRgb = mix(lit, uFogColor, fog);
                gl_FragColor = vec4(finalRgb, uColor.a);
            }
        """

        /**
         * Distance-compensated inverted-hull outline shader.
         * Extrudes clip-space position along projected normal scaled by gl_Position.w
         * so outline thickness stays clean and consistent at any camera distance on mobile.
         */
        private const val OUTLINE_VERTEX_SHADER = """
            attribute vec3 aPosition;
            attribute vec3 aNormal;
            uniform mat4 uMVP;
            uniform float uOutlineWidth;
            void main() {
                vec4 clipPos = uMVP * vec4(aPosition, 1.0);
                vec4 clipNorm = uMVP * vec4(aNormal, 0.0);
                vec2 offset = normalize(clipNorm.xy + vec2(0.0001, 0.0001)) * uOutlineWidth * clipPos.w;
                clipPos.xy += offset;
                clipPos.z += 0.0004 * clipPos.w;
                gl_Position = clipPos;
            }
        """

        private const val OUTLINE_FRAGMENT_SHADER = """
            precision mediump float;
            uniform vec3 uOutlineColor;
            void main() {
                gl_FragColor = vec4(uOutlineColor, 1.0);
            }
        """

        private const val SKY_VERTEX_SHADER = """
            attribute vec2 aPosition;
            varying float vY;
            void main() {
                vY = aPosition.y * 0.5 + 0.5;
                gl_Position = vec4(aPosition, 0.999, 1.0);
            }
        """

        private const val SKY_FRAGMENT_SHADER = """
            precision mediump float;
            varying float vY;
            uniform vec3 uTopColor;
            uniform vec3 uBottomColor;
            uniform float uFadeAlpha;
            void main() {
                vec3 c = mix(uBottomColor, uTopColor, smoothstep(0.0, 1.0, vY));
                gl_FragColor = vec4(c, uFadeAlpha);
            }
        """

        private val FULLSCREEN_QUAD = floatArrayOf(
            -1f, -1f,
            1f, -1f,
            -1f, 1f,
            1f, 1f
        )

        private val UNIT_CUBE_VERTICES = floatArrayOf(
            // Front (+Z)
            -0.5f, -0.5f,  0.5f,  0f,  0f,  1f,
             0.5f, -0.5f,  0.5f,  0f,  0f,  1f,
             0.5f,  0.5f,  0.5f,  0f,  0f,  1f,
            -0.5f, -0.5f,  0.5f,  0f,  0f,  1f,
             0.5f,  0.5f,  0.5f,  0f,  0f,  1f,
            -0.5f,  0.5f,  0.5f,  0f,  0f,  1f,
            // Back (-Z)
             0.5f, -0.5f, -0.5f,  0f,  0f, -1f,
            -0.5f, -0.5f, -0.5f,  0f,  0f, -1f,
            -0.5f,  0.5f, -0.5f,  0f,  0f, -1f,
             0.5f, -0.5f, -0.5f,  0f,  0f, -1f,
            -0.5f,  0.5f, -0.5f,  0f,  0f, -1f,
             0.5f,  0.5f, -0.5f,  0f,  0f, -1f,
            // Left (-X)
            -0.5f, -0.5f, -0.5f, -1f,  0f,  0f,
            -0.5f, -0.5f,  0.5f, -1f,  0f,  0f,
            -0.5f,  0.5f,  0.5f, -1f,  0f,  0f,
            -0.5f, -0.5f, -0.5f, -1f,  0f,  0f,
            -0.5f,  0.5f,  0.5f, -1f,  0f,  0f,
            -0.5f,  0.5f, -0.5f, -1f,  0f,  0f,
            // Right (+X)
             0.5f, -0.5f,  0.5f,  1f,  0f,  0f,
             0.5f, -0.5f, -0.5f,  1f,  0f,  0f,
             0.5f,  0.5f, -0.5f,  1f,  0f,  0f,
             0.5f, -0.5f,  0.5f,  1f,  0f,  0f,
             0.5f,  0.5f, -0.5f,  1f,  0f,  0f,
             0.5f,  0.5f,  0.5f,  1f,  0f,  0f,
            // Top (+Y)
            -0.5f,  0.5f,  0.5f,  0f,  1f,  0f,
             0.5f,  0.5f,  0.5f,  0f,  1f,  0f,
             0.5f,  0.5f, -0.5f,  0f,  1f,  0f,
            -0.5f,  0.5f,  0.5f,  0f,  1f,  0f,
             0.5f,  0.5f, -0.5f,  0f,  1f,  0f,
            -0.5f,  0.5f, -0.5f,  0f,  1f,  0f,
            // Bottom (-Y)
            -0.5f, -0.5f, -0.5f,  0f, -1f,  0f,
             0.5f, -0.5f, -0.5f,  0f, -1f,  0f,
             0.5f, -0.5f,  0.5f,  0f, -1f,  0f,
            -0.5f, -0.5f, -0.5f,  0f, -1f,  0f,
             0.5f, -0.5f,  0.5f,  0f, -1f,  0f,
            -0.5f, -0.5f,  0.5f,  0f, -1f,  0f
        )

        const val NOODLE_DARK_BROWN_INK_HEX = "#2A1612"

        private fun buildUnitSphereVertices(slices: Int, stacks: Int): FloatArray {
            val out = ArrayList<Float>(slices * stacks * 6 * 6)
            fun emit(nx: Float, ny: Float, nz: Float) {
                out.add(nx * 0.5f); out.add(ny * 0.5f); out.add(nz * 0.5f)
                out.add(nx); out.add(ny); out.add(nz)
            }
            for (i in 0 until stacks) {
                val phi0 = (-PI / 2.0 + PI * i / stacks).toFloat()
                val phi1 = (-PI / 2.0 + PI * (i + 1) / stacks).toFloat()
                val c0 = cos(phi0); val s0 = sin(phi0)
                val c1 = cos(phi1); val s1 = sin(phi1)
                for (j in 0 until slices) {
                    val t0 = (2.0 * PI * j / slices).toFloat()
                    val t1 = (2.0 * PI * (j + 1) / slices).toFloat()
                    val x00 = c0 * cos(t0); val y00 = s0; val z00 = c0 * sin(t0)
                    val x10 = c0 * cos(t1); val y10 = s0; val z10 = c0 * sin(t1)
                    val x01 = c1 * cos(t0); val y01 = s1; val z01 = c1 * sin(t0)
                    val x11 = c1 * cos(t1); val y11 = s1; val z11 = c1 * sin(t1)
                    // Counter-clockwise outward winding
                    emit(x00, y00, z00); emit(x01, y01, z01); emit(x11, y11, z11)
                    emit(x00, y00, z00); emit(x11, y11, z11); emit(x10, y10, z10)
                }
            }
            return out.toFloatArray()
        }

        private fun buildUnitCylinderVertices(sides: Int): FloatArray {
            val out = ArrayList<Float>(sides * 12 * 6)
            fun emit(px: Float, py: Float, pz: Float, nx: Float, ny: Float, nz: Float) {
                out.add(px); out.add(py); out.add(pz)
                out.add(nx); out.add(ny); out.add(nz)
            }
            for (i in 0 until sides) {
                val a0 = (2.0 * PI * i / sides).toFloat()
                val a1 = (2.0 * PI * (i + 1) / sides).toFloat()
                val c0 = cos(a0); val s0 = sin(a0)
                val c1 = cos(a1); val s1 = sin(a1)
                val x0 = c0 * 0.5f; val z0 = s0 * 0.5f
                val x1 = c1 * 0.5f; val z1 = s1 * 0.5f
                // Side quad (CCW outward)
                emit(x0, -0.5f, z0, c0, 0f, s0)
                emit(x0,  0.5f, z0, c0, 0f, s0)
                emit(x1,  0.5f, z1, c1, 0f, s1)
                emit(x0, -0.5f, z0, c0, 0f, s0)
                emit(x1,  0.5f, z1, c1, 0f, s1)
                emit(x1, -0.5f, z1, c1, 0f, s1)
                // Top cap (+Y)
                emit(0f, 0.5f, 0f, 0f, 1f, 0f)
                emit(x1, 0.5f, z1, 0f, 1f, 0f)
                emit(x0, 0.5f, z0, 0f, 1f, 0f)
                // Bottom cap (-Y)
                emit(0f, -0.5f, 0f, 0f, -1f, 0f)
                emit(x0, -0.5f, z0, 0f, -1f, 0f)
                emit(x1, -0.5f, z1, 0f, -1f, 0f)
            }
            return out.toFloatArray()
        }
    }
}
