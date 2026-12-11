package com.example.engine3d

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.model.AccessoryType
import com.example.model.CharacterProfile
import com.example.model.EnvironmentPreset
import com.example.model.FacialExpression
import com.example.model.HairStyle
import com.example.model.LightingPreset
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.atomic.AtomicReference
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.sin

/**
 * Hardware-accelerated OpenGL ES 2.0 3D renderer for 3D Story Studio.
 * Powers both live interactive GLSurfaceView viewports (Studio + Character Creator)
 * and offscreen deterministic MP4 video export frames.
 */
class StudioGLRenderer(
    private val turntableMode: Boolean = false
) : GLSurfaceView.Renderer {

    private val frameRef = AtomicReference<EvaluatedSceneFrame?>()
    private val previewCharacterRef = AtomicReference<CharacterProfile?>()

    @Volatile var turntableYawDeg: Float = 22f
    @Volatile var turntableZoom: Float = 3.6f
    @Volatile var turntableTimeSec: Float = 0f

    private var viewportWidth = 720
    private var viewportHeight = 1280

    private var boxProgram = 0
    private var skyProgram = 0
    private var cubeBuffer: FloatBuffer? = null
    private var quadBuffer: FloatBuffer? = null

    private var cachedEnvPreset: EnvironmentPreset? = null
    private var cachedEnvParts: List<BoxPart> = emptyList()

    private val viewMatrix = FloatArray(16)
    private val projMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val normalMatrix = FloatArray(16)

    // Shader handles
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

    private var skyAPos = 0
    private var skyTopColor = 0
    private var skyBottomColor = 0
    private var skyFadeAlpha = 0

    fun updateFrame(frame: EvaluatedSceneFrame) {
        frameRef.set(frame)
    }

    fun updatePreviewCharacter(char: CharacterProfile?) {
        previewCharacterRef.set(char)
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

        skyProgram = createProgram(SKY_VERTEX_SHADER, SKY_FRAGMENT_SHADER)
        skyAPos = GLES20.glGetAttribLocation(skyProgram, "aPosition")
        skyTopColor = GLES20.glGetUniformLocation(skyProgram, "uTopColor")
        skyBottomColor = GLES20.glGetUniformLocation(skyProgram, "uBottomColor")
        skyFadeAlpha = GLES20.glGetUniformLocation(skyProgram, "uFadeAlpha")

        cubeBuffer = createFloatBuffer(UNIT_CUBE_VERTICES)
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

        val (topSky, bottomSky, lightDir, lightCol) = resolveAtmosphere(frame)
        drawSkyGradient(topSky, bottomSky, 0f)

        val aspect = viewportWidth.toFloat() / viewportHeight.toFloat()
        Matrix.perspectiveM(projMatrix, 0, frame.camera.fov, aspect, 0.2f, 90f)
        Matrix.setLookAtM(
            viewMatrix, 0,
            frame.camera.eye.x, frame.camera.eye.y, frame.camera.eye.z,
            frame.camera.lookAt.x, frame.camera.lookAt.y, frame.camera.lookAt.z,
            0f, 1f, 0f
        )
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        GLES20.glUseProgram(boxProgram)
        bindCubeVertexAttribs()
        GLES20.glUniform3f(uLightDir, lightDir.x, lightDir.y, lightDir.z)
        GLES20.glUniform3f(uLightColor, lightCol.x * frame.lighting.directionalIntensity, lightCol.y * frame.lighting.directionalIntensity, lightCol.z * frame.lighting.directionalIntensity)
        GLES20.glUniform1f(uAmbient, frame.lighting.ambientIntensity)
        GLES20.glUniform3f(uFogColor, bottomSky.x, bottomSky.y, bottomSky.z)
        GLES20.glUniform1f(uFogDensity, frame.lighting.fogDensity)
        GLES20.glUniform3f(uCameraPos, frame.camera.eye.x, frame.camera.eye.y, frame.camera.eye.z)

        // 1. Environment Geometry
        if (cachedEnvPreset != frame.environment) {
            cachedEnvPreset = frame.environment
            cachedEnvParts = WorldGeometry.buildEnvironment(frame.environment)
        }
        for (part in cachedEnvParts) {
            drawBoxPart(part)
        }

        // 2. Subtle Studio Floor Grid when enabled
        if (frame.showGrid) {
            drawStudioGrid()
        }

        // 3. User-placed Props
        for (prop in frame.props) {
            val parts = WorldGeometry.buildPropParts(prop)
            for (part in parts) {
                drawPropPart(prop.x, prop.y, prop.z, prop.rotationY, part)
            }
        }

        // 4. Articulated Blocky Characters
        for (ec in frame.characters) {
            drawEvaluatedCharacter(ec, frame.shadowsEnabled, ec.profile.id == frame.selectedCharacterId)
        }

        // 5. Transition fade overlay
        if (frame.transitionFadeAlpha > 0.01f) {
            drawSkyGradient(Vec3(0f, 0f, 0f), Vec3(0f, 0f, 0f), frame.transitionFadeAlpha)
        }
    }

    private fun drawCharacterTurntable() {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        drawSkyGradient(Vec3(0.08f, 0.11f, 0.18f), Vec3(0.14f, 0.17f, 0.26f), 0f)

        val char = previewCharacterRef.get() ?: return
        val aspect = viewportWidth.toFloat() / viewportHeight.toFloat()
        Matrix.perspectiveM(projMatrix, 0, 42f, aspect, 0.2f, 50f)

        val rad = Math.toRadians(turntableYawDeg.toDouble()).toFloat()
        val dist = turntableZoom.coerceIn(2.0f, 6.0f)
        val eyeX = sin(rad) * dist
        val eyeZ = cos(rad) * dist
        Matrix.setLookAtM(viewMatrix, 0, eyeX, 1.55f, eyeZ, 0f, 1.15f, 0f, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        GLES20.glUseProgram(boxProgram)
        bindCubeVertexAttribs()
        GLES20.glUniform3f(uLightDir, 0.45f, 0.8f, 0.55f)
        GLES20.glUniform3f(uLightColor, 0.96f, 0.94f, 0.92f)
        GLES20.glUniform1f(uAmbient, 0.56f)
        GLES20.glUniform3f(uFogColor, 0.14f, 0.17f, 0.26f)
        GLES20.glUniform1f(uFogDensity, 0.01f)
        GLES20.glUniform3f(uCameraPos, eyeX, 1.55f, eyeZ)

        // Turntable Pedestal
        drawBox(0f, -0.09f, 0f, 2.2f, 0.18f, 2.2f, 0.15f, 0.19f, 0.27f, 0f)
        drawBox(0f, 0.005f, 0f, 2.26f, 0.025f, 2.26f, 0.39f, 0.52f, 1.0f, 0.55f)

        val mouth = if (char.defaultAnimation.name == "TALK") kotlin.math.abs(sin(turntableTimeSec * 8f)) * 0.7f else 0f
        val pose = SceneEvaluator.computePose(char.defaultAnimation, turntableTimeSec * char.animationSpeed, mouth)
        val evaluated = EvaluatedCharacter(
            profile = char,
            worldX = 0f,
            worldY = 0f,
            worldZ = 0f,
            rotationY = 0f,
            animation = char.defaultAnimation,
            expression = char.expression,
            pose = pose,
            mouthOpen = mouth
        )
        drawEvaluatedCharacter(evaluated, shadowsEnabled = true, isSelected = false)
    }

    private fun drawEvaluatedCharacter(
        ec: EvaluatedCharacter,
        shadowsEnabled: Boolean,
        isSelected: Boolean
    ) {
        val c = ec.profile
        val p = ec.pose
        val s = c.scale.coerceIn(0.6f, 1.6f)
        val limb = c.limbLength.coerceIn(0.8f, 1.25f)
        val tw = c.torsoWidth.coerceIn(0.8f, 1.3f)
        val hs = c.headScale.coerceIn(0.8f, 1.3f)

        val (skinR, skinG, skinB) = WorldGeometry.hexToRgb(c.skinColorHex)
        val (hairR, hairG, hairB) = WorldGeometry.hexToRgb(c.hairColorHex)
        val (eyeR, eyeG, eyeB) = WorldGeometry.hexToRgb(c.eyeColorHex)
        val (shirtR, shirtG, shirtB) = WorldGeometry.hexToRgb(c.shirtColorHex)
        val (pantsR, pantsG, pantsB) = WorldGeometry.hexToRgb(c.pantsColorHex)
        val (shoesR, shoesG, shoesB) = WorldGeometry.hexToRgb(c.shoesColorHex)
        val (accR, accG, accB) = WorldGeometry.hexToRgb(c.accessoryColorHex)

        // Ground contact shadow + selection ring
        if (shadowsEnabled) {
            drawBox(ec.worldX, 0.015f, ec.worldZ, 0.95f * s, 0.015f, 0.85f * s, 0.03f, 0.04f, 0.06f, 0f, alpha = 0.42f)
        }
        if (isSelected) {
            drawBox(ec.worldX, 0.025f, ec.worldZ, 1.25f * s, 0.02f, 1.25f * s, 0.39f, 0.52f, 1.0f, 0.85f, alpha = 0.55f)
        }

        val root = FloatArray(16)
        Matrix.setIdentityM(root, 0)
        Matrix.translateM(root, 0, ec.worldX, ec.worldY + p.bobY * s, ec.worldZ)
        Matrix.rotateM(root, 0, ec.rotationY, 0f, 1f, 0f)
        Matrix.scaleM(root, 0, s, s, s)

        val legH = 0.68f * limb
        val hipY = legH + 0.08f
        val torsoH = 0.68f
        val torsoCenterY = hipY + torsoH * 0.5f

        // Left & Right Legs + Shoes
        drawLimb(root, -0.17f * tw, hipY, 0f, p.leftLegPitch, 0f, 0.24f, legH, 0.26f, pantsR, pantsG, pantsB, shoesR, shoesG, shoesB, isLeg = true)
        drawLimb(root, 0.17f * tw, hipY, 0f, p.rightLegPitch, 0f, 0.24f, legH, 0.26f, pantsR, pantsG, pantsB, shoesR, shoesG, shoesB, isLeg = true)

        // Upper body hierarchy (torso + arms + head)
        val upper = root.clone()
        Matrix.translateM(upper, 0, 0f, hipY, 0f)
        Matrix.rotateM(upper, 0, p.torsoTwist, 0f, 1f, 0f)
        Matrix.rotateM(upper, 0, p.torsoLean, 1f, 0f, 0f)

        // Torso
        drawMatrixBox(upper, 0f, torsoH * 0.5f, 0f, 0.62f * tw, torsoH, 0.34f, shirtR, shirtG, shirtB)
        // Belt strip
        drawMatrixBox(upper, 0f, 0.06f, 0f, 0.64f * tw, 0.1f, 0.36f, 0.14f, 0.16f, 0.20f)

        // Torso Accessories (Tie, Badge, Backpack)
        when (c.accessory) {
            AccessoryType.TIE -> {
                drawMatrixBox(upper, 0f, torsoH * 0.56f, 0.18f, 0.10f, 0.42f, 0.05f, accR, accG, accB)
            }
            AccessoryType.BADGE -> {
                drawMatrixBox(upper, 0.18f * tw, torsoH * 0.72f, 0.18f, 0.12f, 0.12f, 0.05f, accR, accG, accB, emissive = 0.35f)
            }
            AccessoryType.BACKPACK -> {
                drawMatrixBox(upper, 0f, torsoH * 0.52f, -0.27f, 0.48f * tw, 0.52f, 0.24f, accR, accG, accB)
            }
            else -> Unit
        }

        // Arms + Hands
        val shoulderY = torsoH - 0.08f
        val armH = 0.60f * limb
        drawLimb(upper, -0.43f * tw, shoulderY, 0f, p.leftArmPitch, p.leftArmRoll, 0.20f, armH, 0.21f, shirtR * 0.92f, shirtG * 0.92f, shirtB * 0.92f, skinR, skinG, skinB, isLeg = false)
        drawLimb(upper, 0.43f * tw, shoulderY, 0f, p.rightArmPitch, p.rightArmRoll, 0.20f, armH, 0.21f, shirtR * 0.92f, shirtG * 0.92f, shirtB * 0.92f, skinR, skinG, skinB, isLeg = false)

        // Head hierarchy
        val headM = upper.clone()
        Matrix.translateM(headM, 0, 0f, torsoH + 0.04f, 0f)
        Matrix.rotateM(headM, 0, p.headYaw, 0f, 1f, 0f)
        Matrix.rotateM(headM, 0, p.headPitch, 1f, 0f, 0f)
        Matrix.rotateM(headM, 0, p.headRoll, 0f, 0f, 1f)
        Matrix.scaleM(headM, 0, hs, hs, hs)

        // Neck & Head Cube
        drawMatrixBox(headM, 0f, 0.03f, 0f, 0.22f, 0.10f, 0.22f, skinR * 0.9f, skinG * 0.9f, skinB * 0.9f)
        drawMatrixBox(headM, 0f, 0.30f, 0f, 0.50f, 0.50f, 0.48f, skinR, skinG, skinB)

        // Eyes (white sclera + pupil)
        val eyeScaleY = if (ec.expression == FacialExpression.SHOCKED) 1.35f else 1.0f
        for (ex in listOf(-0.115f, 0.115f)) {
            drawMatrixBox(headM, ex, 0.33f, 0.244f, 0.10f, 0.085f * eyeScaleY, 0.02f, 0.96f, 0.97f, 0.99f)
            drawMatrixBox(headM, ex, 0.33f, 0.254f, 0.055f, 0.055f * eyeScaleY, 0.02f, eyeR, eyeG, eyeB)
        }

        // Eyebrows driven by FacialExpression
        val browTilt = when (ec.expression) {
            FacialExpression.ANGRY -> 18f
            FacialExpression.SAD -> -14f
            FacialExpression.CONFUSED -> 12f
            else -> 0f
        }
        val browYOffset = when (ec.expression) {
            FacialExpression.SHOCKED -> 0.045f
            FacialExpression.ANGRY -> -0.02f
            else -> 0f
        }
        drawEyebrow(headM, -0.115f, 0.415f + browYOffset, -browTilt, hairR, hairG, hairB)
        drawEyebrow(headM, 0.115f, 0.415f + browYOffset, if (ec.expression == FacialExpression.CONFUSED) -8f else browTilt, hairR, hairG, hairB)

        // Animated Mouth (Lip-Sync amplitude + Expression shape)
        val baseMouthH = when (ec.expression) {
            FacialExpression.SHOCKED -> 0.095f
            FacialExpression.HAPPY -> 0.055f
            else -> 0.028f
        }
        val mouthH = (baseMouthH + ec.mouthOpen * 0.115f).coerceIn(0.024f, 0.155f)
        val mouthW = when (ec.expression) {
            FacialExpression.SHOCKED -> 0.11f
            FacialExpression.HAPPY -> 0.19f
            else -> 0.15f
        }
        drawMatrixBox(headM, 0f, 0.18f, 0.248f, mouthW, mouthH, 0.025f, 0.24f, 0.09f, 0.11f)
        if (ec.mouthOpen > 0.25f || ec.expression == FacialExpression.HAPPY) {
            drawMatrixBox(headM, 0f, 0.18f + mouthH * 0.28f, 0.256f, mouthW * 0.78f, 0.022f, 0.015f, 0.96f, 0.96f, 0.98f)
        }

        // Hair Styles
        when (c.hairStyle) {
            HairStyle.SHORT -> {
                drawMatrixBox(headM, 0f, 0.56f, -0.02f, 0.54f, 0.12f, 0.52f, hairR, hairG, hairB)
                drawMatrixBox(headM, 0f, 0.36f, -0.25f, 0.52f, 0.34f, 0.08f, hairR, hairG, hairB)
            }
            HairStyle.SPIKY -> {
                drawMatrixBox(headM, 0f, 0.56f, 0f, 0.54f, 0.13f, 0.52f, hairR, hairG, hairB)
                drawMatrixBox(headM, -0.14f, 0.66f, 0.08f, 0.14f, 0.15f, 0.14f, hairR, hairG, hairB)
                drawMatrixBox(headM, 0.02f, 0.69f, 0.12f, 0.16f, 0.18f, 0.16f, hairR, hairG, hairB)
                drawMatrixBox(headM, 0.16f, 0.65f, 0.06f, 0.14f, 0.14f, 0.14f, hairR, hairG, hairB)
            }
            HairStyle.LONG -> {
                drawMatrixBox(headM, 0f, 0.56f, -0.03f, 0.55f, 0.13f, 0.54f, hairR, hairG, hairB)
                drawMatrixBox(headM, 0f, 0.24f, -0.26f, 0.54f, 0.68f, 0.12f, hairR, hairG, hairB)
                drawMatrixBox(headM, -0.27f, 0.28f, -0.05f, 0.08f, 0.52f, 0.42f, hairR, hairG, hairB)
                drawMatrixBox(headM, 0.27f, 0.28f, -0.05f, 0.08f, 0.52f, 0.42f, hairR, hairG, hairB)
            }
            HairStyle.BOB -> {
                drawMatrixBox(headM, 0f, 0.56f, -0.02f, 0.55f, 0.13f, 0.54f, hairR, hairG, hairB)
                drawMatrixBox(headM, -0.27f, 0.34f, -0.04f, 0.08f, 0.36f, 0.44f, hairR, hairG, hairB)
                drawMatrixBox(headM, 0.27f, 0.34f, -0.04f, 0.08f, 0.36f, 0.44f, hairR, hairG, hairB)
            }
            HairStyle.CAP -> {
                drawMatrixBox(headM, 0f, 0.57f, 0f, 0.54f, 0.16f, 0.54f, accR, accG, accB)
                drawMatrixBox(headM, 0f, 0.51f, 0.31f, 0.50f, 0.06f, 0.24f, accR * 0.85f, accG * 0.85f, accB * 0.85f)
            }
            HairStyle.HELMET -> {
                drawMatrixBox(headM, 0f, 0.58f, 0f, 0.56f, 0.18f, 0.56f, 0.16f, 0.27f, 0.49f)
                drawMatrixBox(headM, 0f, 0.51f, 0.30f, 0.52f, 0.06f, 0.20f, 0.09f, 0.12f, 0.18f)
                drawMatrixBox(headM, 0f, 0.60f, 0.29f, 0.12f, 0.10f, 0.04f, 0.95f, 0.78f, 0.32f, emissive = 0.35f)
            }
            HairStyle.BALD -> Unit
        }

        // Head Accessories
        when (c.accessory) {
            AccessoryType.GLASSES -> {
                drawMatrixBox(headM, -0.115f, 0.33f, 0.265f, 0.14f, 0.11f, 0.025f, 0.14f, 0.16f, 0.22f)
                drawMatrixBox(headM, 0.115f, 0.33f, 0.265f, 0.14f, 0.11f, 0.025f, 0.14f, 0.16f, 0.22f)
                drawMatrixBox(headM, 0f, 0.34f, 0.265f, 0.08f, 0.03f, 0.025f, 0.14f, 0.16f, 0.22f)
            }
            AccessoryType.SUNGLASSES -> {
                drawMatrixBox(headM, -0.115f, 0.33f, 0.27f, 0.16f, 0.11f, 0.03f, 0.08f, 0.09f, 0.13f, emissive = 0.1f)
                drawMatrixBox(headM, 0.115f, 0.33f, 0.27f, 0.16f, 0.11f, 0.03f, 0.08f, 0.09f, 0.13f, emissive = 0.1f)
                drawMatrixBox(headM, 0f, 0.35f, 0.27f, 0.10f, 0.035f, 0.03f, accR, accG, accB)
            }
            AccessoryType.CROWN -> {
                drawMatrixBox(headM, 0f, 0.69f, 0f, 0.44f, 0.14f, 0.44f, 0.96f, 0.77f, 0.26f, emissive = 0.35f)
            }
            AccessoryType.HAT -> {
                drawMatrixBox(headM, 0f, 0.62f, 0f, 0.72f, 0.05f, 0.72f, accR * 0.7f, accG * 0.7f, accB * 0.7f)
                drawMatrixBox(headM, 0f, 0.72f, 0f, 0.46f, 0.20f, 0.46f, accR * 0.85f, accG * 0.85f, accB * 0.85f)
            }
            else -> Unit
        }
    }

    private fun drawEyebrow(headM: FloatArray, x: Float, y: Float, tiltDeg: Float, r: Float, g: Float, b: Float) {
        val m = headM.clone()
        Matrix.translateM(m, 0, x, y, 0.256f)
        Matrix.rotateM(m, 0, tiltDeg, 0f, 0f, 1f)
        drawMatrixBox(m, 0f, 0f, 0f, 0.125f, 0.028f, 0.02f, r, g, b)
    }

    private fun drawLimb(
        parent: FloatArray,
        px: Float, py: Float, pz: Float,
        pitchDeg: Float, rollDeg: Float,
        w: Float, h: Float, d: Float,
        mainR: Float, mainG: Float, mainB: Float,
        tipR: Float, tipG: Float, tipB: Float,
        isLeg: Boolean
    ) {
        val m = parent.clone()
        Matrix.translateM(m, 0, px, py, pz)
        Matrix.rotateM(m, 0, pitchDeg, 1f, 0f, 0f)
        Matrix.rotateM(m, 0, rollDeg, 0f, 0f, 1f)

        val mainH = h * 0.78f
        val tipH = h * 0.22f
        drawMatrixBox(m, 0f, -mainH * 0.5f, 0f, w, mainH, d, mainR, mainG, mainB)
        if (isLeg) {
            drawMatrixBox(m, 0f, -mainH - tipH * 0.5f, 0.04f, w * 1.04f, tipH, d * 1.25f, tipR, tipG, tipB)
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

    private fun drawPropPart(px: Float, py: Float, pz: Float, rotY: Float, part: BoxPart) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, px, py, pz)
        if (rotY != 0f) Matrix.rotateM(modelMatrix, 0, rotY, 0f, 1f, 0f)
        Matrix.translateM(modelMatrix, 0, part.cx, part.cy, part.cz)
        Matrix.scaleM(modelMatrix, 0, part.sx, part.sy, part.sz)
        submitBoxDraw(modelMatrix, part.r, part.g, part.b, part.emissive, 1f)
    }

    private fun drawBoxPart(part: BoxPart) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, part.cx, part.cy, part.cz)
        if (part.rotY != 0f) Matrix.rotateM(modelMatrix, 0, part.rotY, 0f, 1f, 0f)
        Matrix.scaleM(modelMatrix, 0, part.sx, part.sy, part.sz)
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

    private fun submitBoxDraw(m: FloatArray, r: Float, g: Float, b: Float, emissive: Float, alpha: Float) {
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, m, 0)
        GLES20.glUniformMatrix4fv(uMvp, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(uModel, 1, false, m, 0)
        GLES20.glUniform4f(uColor, r, g, b, alpha)
        GLES20.glUniform1f(uEmissive, emissive)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 36)
    }

    private fun bindCubeVertexAttribs() {
        val buf = cubeBuffer ?: return
        val stride = 6 * 4
        buf.position(0)
        GLES20.glEnableVertexAttribArray(aPos)
        GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, stride, buf)
        buf.position(3)
        GLES20.glEnableVertexAttribArray(aNormal)
        GLES20.glVertexAttribPointer(aNormal, 3, GLES20.GL_FLOAT, false, stride, buf)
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
        return when (frame.lighting.preset) {
            LightingPreset.DAY -> Atmosphere(
                top = Vec3(0.22f, 0.48f, 0.85f),
                bottom = Vec3(0.68f, 0.82f, 0.96f),
                lightDir = Vec3(0.55f, 0.85f, 0.45f),
                lightColor = Vec3(1.0f, 0.97f, 0.90f)
            )
            LightingPreset.SUNSET -> Atmosphere(
                top = Vec3(0.15f, 0.14f, 0.34f),
                bottom = Vec3(0.86f, 0.45f, 0.34f),
                lightDir = Vec3(-0.65f, 0.42f, 0.55f),
                lightColor = Vec3(1.0f, 0.72f, 0.48f)
            )
            LightingPreset.NIGHT -> Atmosphere(
                top = Vec3(0.03f, 0.05f, 0.12f),
                bottom = Vec3(0.10f, 0.15f, 0.28f),
                lightDir = Vec3(0.35f, 0.75f, 0.4f),
                lightColor = Vec3(0.62f, 0.76f, 1.0f)
            )
            LightingPreset.OVERCAST -> Atmosphere(
                top = Vec3(0.27f, 0.32f, 0.40f),
                bottom = Vec3(0.52f, 0.57f, 0.64f),
                lightDir = Vec3(0.2f, 0.9f, 0.35f),
                lightColor = Vec3(0.86f, 0.89f, 0.94f)
            )
            LightingPreset.INDOOR -> Atmosphere(
                top = Vec3(0.10f, 0.12f, 0.17f),
                bottom = Vec3(0.17f, 0.20f, 0.27f),
                lightDir = Vec3(0.25f, 0.92f, 0.45f),
                lightColor = Vec3(1.0f, 0.94f, 0.84f)
            )
        }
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
            void main() {
                vec4 worldPos = uModel * vec4(aPosition, 1.0);
                vWorldPos = worldPos.xyz;
                vWorldNormal = normalize(mat3(uModel) * aNormal);
                gl_Position = uMVP * vec4(aPosition, 1.0);
            }
        """

        private const val BOX_FRAGMENT_SHADER = """
            precision mediump float;
            varying vec3 vWorldNormal;
            varying vec3 vWorldPos;
            uniform vec4 uColor;
            uniform float uEmissive;
            uniform vec3 uLightDir;
            uniform vec3 uLightColor;
            uniform float uAmbient;
            uniform vec3 uFogColor;
            uniform float uFogDensity;
            uniform vec3 uCameraPos;
            void main() {
                vec3 n = normalize(vWorldNormal);
                vec3 l = normalize(uLightDir);
                float diff = max(dot(n, l), 0.0);
                float hemi = 0.5 + 0.5 * n.y;
                vec3 ambientLight = vec3(uAmbient * (0.72 + 0.28 * hemi));
                vec3 lit = uColor.rgb * (ambientLight + uLightColor * diff) + uColor.rgb * uEmissive;
                float dist = length(uCameraPos - vWorldPos);
                float fog = clamp(1.0 - exp(-dist * uFogDensity), 0.0, 0.72);
                vec3 finalRgb = mix(lit, uFogColor, fog);
                gl_FragColor = vec4(finalRgb, uColor.a);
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

        // 36 vertices (x, y, z, nx, ny, nz) for a unit cube centered at origin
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
    }
}
