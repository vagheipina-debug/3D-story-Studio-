package com.example.engine3d

import com.example.model.StoryProject
import com.example.model.TrackType
import com.example.model.VfxType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

data class VfxParticle3D(
    val x: Float,
    val y: Float,
    val z: Float,
    val scaleX: Float,
    val scaleY: Float,
    val scaleZ: Float,
    val rotY: Float,
    val r: Float,
    val g: Float,
    val b: Float,
    val emissive: Float,
    val alpha: Float,
    val kind: VfxType
)

data class EvaluatedVfxState(
    val particles: List<VfxParticle3D> = emptyList(),
    val speedLinesIntensity: Float = 0f,
    val activeVfxTypes: Set<VfxType> = emptySet()
)

/**
 * Lightweight, 100% deterministic 3D VFX & Particle Emitter attached to character feet (y = 0)
 * and script [VFX: ...] timeline events.
 * Guarantees identical particles in live preview, timeline scrubbing, and offline MP4 export.
 */
object VfxParticleSystem {

    const val DUST_SPAWN_INTERVAL_SEC = 0.20f // 0.18s–0.25s run dust cadence behind heels
    const val DUST_LIFETIME_SEC = 0.40f       // Expands, drifts upward, and fades out over 0.40s
    private const val SWEAT_SPAWN_INTERVAL_SEC = 0.26f
    private const val SWEAT_LIFETIME_SEC = 0.45f
    private const val SPARK_SPAWN_INTERVAL_SEC = 0.14f
    private const val SPARK_LIFETIME_SEC = 0.34f

    fun evaluate(
        project: StoryProject,
        evaluatedChars: List<EvaluatedCharacter>,
        timeSec: Float
    ): EvaluatedVfxState {
        val particles = mutableListOf<VfxParticle3D>()
        val activeTypes = mutableSetOf<VfxType>()

        val vfxEvents = project.timelineEvents.filter { it.trackType == TrackType.VFX && it.vfxType != null }
        val activeVfxNow = vfxEvents.filter { timeSec >= it.startTimeSec && timeSec <= it.endTimeSec }
        activeVfxNow.forEach { it.vfxType?.let(activeTypes::add) }

        // 1. Automatic Running Foot Dust Emitter (y = 0) + Explicit [VFX: DUST] tags
        for (ec in evaluatedChars) {
            val char = ec.profile
            val charEvents = project.timelineEvents
                .filter { it.trackType == TrackType.CHARACTER && it.characterName.equals(char.name, ignoreCase = true) }
                .sortedBy { it.startTimeSec }

            val charDustVfxEvents = vfxEvents.filter {
                it.vfxType == VfxType.DUST &&
                    (it.characterName == null || it.characterName.equals(char.name, ignoreCase = true))
            }

            if (ec.isRunning) {
                activeTypes.add(VfxType.DUST)
            }

            val windowStart = (timeSec - DUST_LIFETIME_SEC).coerceAtLeast(0f)
            val firstSlot = floor(windowStart / DUST_SPAWN_INTERVAL_SEC).toInt().coerceAtLeast(0)
            val lastSlot = floor(timeSec / DUST_SPAWN_INTERVAL_SEC).toInt()

            for (slot in firstSlot..lastSlot) {
                val spawnT = slot * DUST_SPAWN_INTERVAL_SEC
                val age = timeSec - spawnT
                if (age < 0f || age > DUST_LIFETIME_SEC) continue

                val kinAtSpawn = SceneEvaluator.sampleCharacterKinematics(char, charEvents, spawnT)
                val dustTagActiveAtSpawn = charDustVfxEvents.any { spawnT >= it.startTimeSec && spawnT <= it.endTimeSec }
                val shouldEmitDust = (kinAtSpawn.isRunning && kinAtSpawn.horizontalSpeed > SceneEvaluator.STOP_SPEED_EPSILON) ||
                    dustTagActiveAtSpawn

                if (!shouldEmitDust) continue

                val u = (age / DUST_LIFETIME_SEC).coerceIn(0f, 1f)
                val yawRad = Math.toRadians(kinAtSpawn.rotationY.toDouble()).toFloat()
                val fwdX = sin(yawRad)
                val fwdZ = cos(yawRad)
                val rightX = cos(yawRad)
                val rightZ = -sin(yawRad)

                val heelSide = if (slot % 2 == 0) -1f else 1f
                val puffCount = if (dustTagActiveAtSpawn) 3 else 2
                val charScale = char.scale.coerceIn(0.6f, 1.6f)

                for (pIdx in 0 until puffCount) {
                    val h1 = deterministicHash(slot * 31 + pIdx * 17 + char.name.hashCode())
                    val h2 = deterministicHash(slot * 53 + pIdx * 29 + char.name.hashCode())

                    val behindDist = (0.22f + pIdx * 0.10f + u * 0.28f) * charScale
                    val lateral = (heelSide * 0.16f + (h1 - 0.5f) * 0.24f) * charScale
                    val px = kinAtSpawn.worldX - fwdX * behindDist + rightX * lateral
                    val pz = kinAtSpawn.worldZ - fwdZ * behindDist + rightZ * lateral
                    val py = (0.05f + u * (0.36f + h2 * 0.14f)) * charScale

                    // Expand from small puff behind heel -> wider soft cloud, fading smoothly over 0.40s
                    val baseSize = SceneEvaluator.lerp(0.11f, 0.34f, SceneEvaluator.smoothStep(u)) *
                        charScale * (0.85f + h2 * 0.30f)
                    val fade = (1f - u) * (1f - u) * 0.72f
                    if (fade <= 0.015f) continue

                    particles.add(
                        VfxParticle3D(
                            x = px,
                            y = py,
                            z = pz,
                            scaleX = baseSize * 1.15f,
                            scaleY = baseSize * 0.82f,
                            scaleZ = baseSize * 1.15f,
                            rotY = (h1 * 180f) + u * 45f,
                            r = 0.86f - pIdx * 0.04f,
                            g = 0.80f - pIdx * 0.04f,
                            b = 0.71f - pIdx * 0.03f,
                            emissive = 0.08f,
                            alpha = fade,
                            kind = VfxType.DUST
                        )
                    )
                }
            }
        }

        // 2. Explicit [VFX: SWEAT] and [VFX: SPARKS] particle emitters
        for (ev in activeVfxNow) {
            val targetChar = ev.characterName?.let { name ->
                evaluatedChars.firstOrNull { it.profile.name.equals(name, ignoreCase = true) }
            } ?: evaluatedChars.firstOrNull() ?: continue

            val s = targetChar.profile.scale.coerceIn(0.6f, 1.6f)
            val yawRad = Math.toRadians(targetChar.rotationY.toDouble()).toFloat()
            val rightX = cos(yawRad)
            val rightZ = -sin(yawRad)
            val fwdX = sin(yawRad)
            val fwdZ = cos(yawRad)

            when (ev.vfxType) {
                VfxType.SWEAT -> {
                    val localT = timeSec - ev.startTimeSec
                    val firstSlot = floor(((localT - SWEAT_LIFETIME_SEC).coerceAtLeast(0f)) / SWEAT_SPAWN_INTERVAL_SEC).toInt()
                    val lastSlot = floor(localT / SWEAT_SPAWN_INTERVAL_SEC).toInt()
                    for (slot in firstSlot..lastSlot) {
                        val age = localT - slot * SWEAT_SPAWN_INTERVAL_SEC
                        if (age < 0f || age > SWEAT_LIFETIME_SEC) continue
                        val u = (age / SWEAT_LIFETIME_SEC).coerceIn(0f, 1f)
                        val side = if (slot % 2 == 0) 1f else -1f
                        val h = deterministicHash(slot * 41 + ev.id.hashCode())
                        val bx = targetChar.worldX + rightX * side * (0.44f + u * 0.16f) * s + fwdX * 0.14f * s
                        val bz = targetChar.worldZ + rightZ * side * (0.44f + u * 0.16f) * s + fwdZ * 0.14f * s
                        val by = targetChar.worldY + (1.78f + sin(u * PI.toFloat()) * 0.18f - u * u * 0.42f + h * 0.08f) * s
                        val alpha = (1f - u) * 0.92f
                        particles.add(
                            VfxParticle3D(
                                x = bx,
                                y = by,
                                z = bz,
                                scaleX = 0.08f * s,
                                scaleY = 0.15f * s,
                                scaleZ = 0.08f * s,
                                rotY = targetChar.rotationY,
                                r = 0.36f,
                                g = 0.78f,
                                b = 1.0f,
                                emissive = 0.45f,
                                alpha = alpha,
                                kind = VfxType.SWEAT
                            )
                        )
                    }
                }

                VfxType.SPARKS -> {
                    val localT = timeSec - ev.startTimeSec
                    val firstSlot = floor(((localT - SPARK_LIFETIME_SEC).coerceAtLeast(0f)) / SPARK_SPAWN_INTERVAL_SEC).toInt()
                    val lastSlot = floor(localT / SPARK_SPAWN_INTERVAL_SEC).toInt()
                    for (slot in firstSlot..lastSlot) {
                        val age = localT - slot * SPARK_SPAWN_INTERVAL_SEC
                        if (age < 0f || age > SPARK_LIFETIME_SEC) continue
                        val u = (age / SPARK_LIFETIME_SEC).coerceIn(0f, 1f)
                        for (j in 0 until 5) {
                            val angle = (j * 72f + slot * 37f) * (PI.toFloat() / 180f)
                            val radius = (0.28f + u * 0.78f) * s
                            val h = deterministicHash(slot * 19 + j * 13)
                            val px = targetChar.worldX + cos(angle) * radius
                            val pz = targetChar.worldZ + sin(angle) * radius
                            val py = targetChar.worldY + (0.95f + (h - 0.3f) * 0.7f + u * 0.28f) * s
                            val size = (0.11f * (1f - u * 0.65f)) * s
                            particles.add(
                                VfxParticle3D(
                                    x = px,
                                    y = py,
                                    z = pz,
                                    scaleX = size,
                                    scaleY = size * 1.9f,
                                    scaleZ = size,
                                    rotY = angle * (180f / PI.toFloat()),
                                    r = 1.0f,
                                    g = 0.84f - u * 0.32f,
                                    b = 0.24f,
                                    emissive = 0.90f,
                                    alpha = (1f - u) * 0.95f,
                                    kind = VfxType.SPARKS
                                )
                            )
                        }
                    }
                }

                else -> Unit
            }
        }

        // 3. Camera Speed Lines Overlay ([VFX: SPEED_LINES] tag OR fast sprint velocity)
        val explicitSpeedLineEv = activeVfxNow.lastOrNull { it.vfxType == VfxType.SPEED_LINES }
        val speedLinesIntensity = when {
            explicitSpeedLineEv != null -> {
                val fadeIn = ((timeSec - explicitSpeedLineEv.startTimeSec) / 0.12f).coerceIn(0f, 1f)
                val fadeOut = ((explicitSpeedLineEv.endTimeSec - timeSec) / 0.14f).coerceIn(0f, 1f)
                0.88f * minOf(fadeIn, fadeOut)
            }
            evaluatedChars.any { it.isRunning && it.horizontalSpeed > 2.85f } -> {
                activeTypes.add(VfxType.SPEED_LINES)
                val maxSpeed = evaluatedChars.maxOfOrNull { it.horizontalSpeed } ?: 0f
                ((maxSpeed - 2.85f) / 2.2f).coerceIn(0.22f, 0.50f)
            }
            else -> 0f
        }

        return EvaluatedVfxState(
            particles = particles,
            speedLinesIntensity = speedLinesIntensity,
            activeVfxTypes = activeTypes
        )
    }

    private fun deterministicHash(seed: Int): Float {
        var x = seed xor (seed shl 13)
        x = x xor (x ushr 17)
        x = x xor (x shl 5)
        return ((x and 0x7FFFFFFF).toFloat() / 0x7FFFFFFF.toFloat()).coerceIn(0f, 1f)
    }
}
