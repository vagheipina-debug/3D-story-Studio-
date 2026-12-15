package com.example.engine3d

import com.example.model.ProceduralObject
import com.example.model.SurfaceMode
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class ProceduralQuad(
    val p0: Vec3,
    val p1: Vec3,
    val p2: Vec3,
    val p3: Vec3,
    val heightNormalized: Float
)

data class ProceduralMeshData(
    val quads: List<ProceduralQuad>,
    val resolution: Int,
    val minY: Float,
    val maxY: Float,
    val error: String? = null
)

/**
 * Generates adaptive mobile-friendly procedural 3D surface meshes
 * from mathematical formulas for Cartesian, Polar, Spherical, and Parametric modes.
 */
object ProceduralSurfaceGenerator {

    const val MIN_MOBILE_RES = 8
    const val MAX_MOBILE_RES = 28

    fun generate(obj: ProceduralObject, timeSec: Float): ProceduralMeshData {
        val res = obj.resolution.coerceIn(MIN_MOBILE_RES, MAX_MOBILE_RES)
        val t = (timeSec * obj.animationSpeed).toDouble()

        val exprZ = MathExpressionParser.parse(obj.formulaZ)
        if (exprZ.isFailure) {
            return ProceduralMeshData(emptyList(), res, 0f, 1f, exprZ.exceptionOrNull()?.message)
        }
        val zAst = exprZ.getOrThrow()

        val xAst = if (obj.mode == SurfaceMode.PARAMETRIC) {
            val r = MathExpressionParser.parse(obj.formulaX)
            if (r.isFailure) return ProceduralMeshData(emptyList(), res, 0f, 1f, r.exceptionOrNull()?.message)
            r.getOrThrow()
        } else null

        val yAst = if (obj.mode == SurfaceMode.PARAMETRIC) {
            val r = MathExpressionParser.parse(obj.formulaY)
            if (r.isFailure) return ProceduralMeshData(emptyList(), res, 0f, 1f, r.exceptionOrNull()?.message)
            r.getOrThrow()
        } else null

        val grid = Array(res + 1) { Array(res + 1) { Vec3(0f, 0f, 0f) } }
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY

        val span = (obj.rangeMax - obj.rangeMin).coerceAtLeast(0.1f)
        for (i in 0..res) {
            val u = i.toDouble() / res.toDouble()
            for (j in 0..res) {
                val v = j.toDouble() / res.toDouble()
                val pt = when (obj.mode) {
                    SurfaceMode.CARTESIAN -> {
                        val x = obj.rangeMin + span * u
                        val y = obj.rangeMin + span * v
                        val z = MathExpressionParser.safeEval(zAst, MathExpressionParser.MathVars(x = x, y = y, t = t))
                        Vec3(x.toFloat() * 0.55f, z * 0.85f, y.toFloat() * 0.55f)
                    }
                    SurfaceMode.POLAR -> {
                        val rad = obj.rangeMin.coerceAtLeast(0.05f) + span * u
                        val phi = v * 2.0 * PI
                        val z = MathExpressionParser.safeEval(zAst, MathExpressionParser.MathVars(r = rad, phi = phi, t = t))
                        Vec3((rad * cos(phi)).toFloat() * 0.55f, z * 0.85f, (rad * sin(phi)).toFloat() * 0.55f)
                    }
                    SurfaceMode.SPHERICAL -> {
                        val theta = u * PI
                        val phi = v * 2.0 * PI
                        val rad = MathExpressionParser.safeEval(zAst, MathExpressionParser.MathVars(theta = theta, phi = phi, t = t))
                            .coerceIn(0.15f, 3.2f)
                        Vec3(
                            (rad * sin(theta) * cos(phi)).toFloat() * 0.72f,
                            (rad * cos(theta)).toFloat() * 0.72f,
                            (rad * sin(theta) * sin(phi)).toFloat() * 0.72f
                        )
                    }
                    SurfaceMode.PARAMETRIC -> {
                        val vars = MathExpressionParser.MathVars(u = u, v = v, t = t)
                        val px = MathExpressionParser.safeEval(xAst, vars)
                        val py = MathExpressionParser.safeEval(yAst, vars)
                        val pz = MathExpressionParser.safeEval(zAst, vars)
                        Vec3(px * 0.72f, py * 0.72f, pz * 0.72f)
                    }
                }
                grid[i][j] = pt
                if (pt.y < minY) minY = pt.y
                if (pt.y > maxY) maxY = pt.y
            }
        }

        val ySpan = (maxY - minY).coerceAtLeast(0.001f)
        val quads = ArrayList<ProceduralQuad>(res * res)
        for (i in 0 until res) {
            for (j in 0 until res) {
                val p0 = grid[i][j]
                val p1 = grid[i + 1][j]
                val p2 = grid[i + 1][j + 1]
                val p3 = grid[i][j + 1]
                val avgY = (p0.y + p1.y + p2.y + p3.y) * 0.25f
                quads.add(ProceduralQuad(p0, p1, p2, p3, ((avgY - minY) / ySpan).coerceIn(0f, 1f)))
            }
        }
        return ProceduralMeshData(quads, res, minY, maxY)
    }
}
