package com.example

import com.example.audio.HindiTextProcessor
import com.example.engine3d.MathExpressionParser
import com.example.engine3d.ProceduralSurfaceGenerator
import com.example.engine3d.WorldGeometry
import com.example.model.EnvironmentPreset
import com.example.model.GeometryPresetLibrary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProceduralGeometryTest {

    @Test
    fun `math parser evaluates arithmetic, powers, constants, and functions`() {
        val vars = MathExpressionParser.MathVars(x = 1.0, y = 2.0, t = 0.0)
        val expr = MathExpressionParser.parse("sin(0) + cos(0) + 2^3 + abs(-3)").getOrThrow()
        assertEquals(12.0, expr.eval(vars), 1e-6)

        val piExpr = MathExpressionParser.parse("PI * 2").getOrThrow()
        assertEquals(Math.PI * 2.0, piExpr.eval(vars), 1e-6)
    }

    @Test
    fun `math parser safely handles division by zero and rejects invalid syntax`() {
        val divZero = MathExpressionParser.parse("1 / 0").getOrThrow()
        val result = divZero.eval(MathExpressionParser.MathVars())
        assertTrue(result.isFinite())

        assertTrue(MathExpressionParser.parse("unknownFunc(x)").isFailure)
        assertTrue(MathExpressionParser.parse("sin(x").isFailure)
    }

    @Test
    fun `all 12 built-in procedural presets generate valid meshes`() {
        assertEquals(12, GeometryPresetLibrary.ALL_PRESETS.size)
        for (preset in GeometryPresetLibrary.ALL_PRESETS) {
            val mesh = ProceduralSurfaceGenerator.generate(preset, timeSec = 1.25f)
            assertNull("Preset '${preset.name}' failed: ${mesh.error}", mesh.error)
            assertTrue("Preset '${preset.name}' produced empty quads", mesh.quads.isNotEmpty())
        }
    }

    @Test
    fun `all 38 environment presets build non-empty geometry`() {
        assertEquals(38, EnvironmentPreset.entries.size)
        for (env in EnvironmentPreset.entries) {
            val parts = WorldGeometry.buildEnvironment(env)
            assertTrue("Environment '${env.name}' produced no geometry", parts.isNotEmpty())
        }
    }

    @Test
    fun `gujarati and devanagari helpers detect Indic scripts correctly`() {
        assertTrue(HindiTextProcessor.containsGujarati("નમસ્તે મિત્રો"))
        assertFalse(HindiTextProcessor.containsGujarati("Hello friends"))
        assertTrue(HindiTextProcessor.isGujaratiLocale("gu-IN"))
        assertTrue(HindiTextProcessor.containsDevanagari("नमस्ते दोस्त"))
    }
}
