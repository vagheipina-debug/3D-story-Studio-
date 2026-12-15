package com.example.model

import java.util.UUID

enum class SurfaceMode(val displayName: String, val shortLabel: String) {
    CARTESIAN("Cartesian z = f(x, y, t)", "z(x,y,t)"),
    POLAR("Polar z = f(r, phi, t)", "z(r,φ,t)"),
    SPHERICAL("Spherical r = f(theta, phi, t)", "r(θ,φ,t)"),
    PARAMETRIC("Parametric (u, v, t)", "(u,v,t)")
}

enum class ProceduralMaterialPreset(
    val displayName: String,
    val baseHex: String,
    val gradientHex: String,
    val metallic: Float,
    val roughness: Float,
    val opacity: Float,
    val emissive: Float,
    val wireframe: Boolean = false
) {
    NEON("Neon", "#00E5FF", "#FF2E93", 0.1f, 0.25f, 1.0f, 0.85f),
    HOLOGRAPHIC("Holographic", "#38BDF8", "#A855F7", 0.35f, 0.15f, 0.72f, 0.65f),
    GLASS("Glass", "#A0E7FF", "#E0F2FE", 0.1f, 0.05f, 0.45f, 0.18f),
    CHROME("Chrome", "#CBD5E1", "#64748B", 0.95f, 0.1f, 1.0f, 0.08f),
    ENERGY("Energy", "#FACC15", "#F97316", 0.0f, 0.3f, 0.92f, 0.95f),
    CARTOON("Cartoon", "#35C98A", "#FFD166", 0.0f, 0.75f, 1.0f, 0.0f),
    LOW_POLY("Low-Poly", "#4B86D6", "#9B78FF", 0.05f, 0.85f, 1.0f, 0.0f),
    WIREFRAME("Wireframe", "#00F5D4", "#38BDF8", 0.0f, 0.5f, 1.0f, 0.5f, wireframe = true)
}

/**
 * Saved mathematical 3D object persisted inside StoryProject (backward-compatible).
 */
data class ProceduralObject(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val mode: SurfaceMode = SurfaceMode.CARTESIAN,
    val formulaZ: String = "sin(sqrt(x*x + y*y) * 2 - t * 2) * 0.6",
    val formulaX: String = "u",
    val formulaY: String = "v",
    val rangeMin: Float = -3.0f,
    val rangeMax: Float = 3.0f,
    val resolution: Int = 20, // adaptive mobile-friendly default
    val animationSpeed: Float = 1.0f,
    val materialPreset: ProceduralMaterialPreset = ProceduralMaterialPreset.NEON,
    val baseColorHex: String = "#00E5FF",
    val gradientColorHex: String = "#FF2E93",
    val wireframe: Boolean = false,
    val opacity: Float = 1.0f,
    val emissiveIntensity: Float = 0.6f,
    val x: Float = 0f,
    val y: Float = 1.1f,
    val z: Float = -1.5f,
    val rotationX: Float = 0f,
    val rotationY: Float = 0f,
    val scale: Float = 0.85f,
    val visible: Boolean = true,
    val loopAnimation: Boolean = true
)

/**
 * Built-in library of 12 customizable procedural math surfaces inspired by Function3DAnimator.
 */
object GeometryPresetLibrary {
    val ALL_PRESETS: List<ProceduralObject> = listOf(
        ProceduralObject(
            id = "preset_wave",
            name = "Animated Wave",
            mode = SurfaceMode.CARTESIAN,
            formulaZ = "sin(x * 1.4 + t * 2.2) * cos(y * 1.2 + t * 1.5) * 0.7",
            rangeMin = -3.0f, rangeMax = 3.0f, resolution = 22,
            materialPreset = ProceduralMaterialPreset.NEON,
            baseColorHex = "#00E5FF", gradientColorHex = "#3C6EF2"
        ),
        ProceduralObject(
            id = "preset_pulsating_sphere",
            name = "Pulsating Sphere",
            mode = SurfaceMode.SPHERICAL,
            formulaZ = "1.4 + 0.25 * sin(theta * 5 + t * 3) * cos(phi * 5 - t * 2)",
            rangeMin = 0f, rangeMax = 6.283f, resolution = 20,
            materialPreset = ProceduralMaterialPreset.ENERGY,
            baseColorHex = "#FF7B54", gradientColorHex = "#FFD166"
        ),
        ProceduralObject(
            id = "preset_torus",
            name = "Torus",
            mode = SurfaceMode.PARAMETRIC,
            formulaX = "(1.5 + 0.55 * cos(v * 2 * PI)) * cos(u * 2 * PI)",
            formulaY = "0.55 * sin(v * 2 * PI) + 0.1 * sin(t * 2 + u * 4)",
            formulaZ = "(1.5 + 0.55 * cos(v * 2 * PI)) * sin(u * 2 * PI)",
            rangeMin = 0f, rangeMax = 1f, resolution = 22,
            materialPreset = ProceduralMaterialPreset.CHROME,
            baseColorHex = "#CBD5E1", gradientColorHex = "#38BDF8"
        ),
        ProceduralObject(
            id = "preset_cylinder",
            name = "Cylinder",
            mode = SurfaceMode.PARAMETRIC,
            formulaX = "1.1 * cos(u * 2 * PI)",
            formulaY = "(v - 0.5) * 2.8",
            formulaZ = "1.1 * sin(u * 2 * PI)",
            rangeMin = 0f, rangeMax = 1f, resolution = 18,
            materialPreset = ProceduralMaterialPreset.LOW_POLY,
            baseColorHex = "#4B86D6", gradientColorHex = "#9B78FF"
        ),
        ProceduralObject(
            id = "preset_mobius",
            name = "Möbius Strip",
            mode = SurfaceMode.PARAMETRIC,
            formulaX = "(1.4 + (v - 0.5) * 0.9 * cos(u * PI)) * cos(u * 2 * PI)",
            formulaY = "(v - 0.5) * 0.9 * sin(u * PI)",
            formulaZ = "(1.4 + (v - 0.5) * 0.9 * cos(u * PI)) * sin(u * 2 * PI)",
            rangeMin = 0f, rangeMax = 1f, resolution = 22,
            materialPreset = ProceduralMaterialPreset.HOLOGRAPHIC,
            baseColorHex = "#38BDF8", gradientColorHex = "#C084FC"
        ),
        ProceduralObject(
            id = "preset_helix",
            name = "Helix",
            mode = SurfaceMode.PARAMETRIC,
            formulaX = "cos(u * 4 * PI + t) * (1.1 + 0.25 * cos(v * 2 * PI))",
            formulaY = "(u - 0.5) * 3.0 + 0.2 * sin(v * 2 * PI)",
            formulaZ = "sin(u * 4 * PI + t) * (1.1 + 0.25 * cos(v * 2 * PI))",
            rangeMin = 0f, rangeMax = 1f, resolution = 22,
            materialPreset = ProceduralMaterialPreset.NEON,
            baseColorHex = "#00F5D4", gradientColorHex = "#00B8D9"
        ),
        ProceduralObject(
            id = "preset_spiral",
            name = "Parametric Spiral",
            mode = SurfaceMode.POLAR,
            formulaZ = "sin(r * 2.5 - phi * 3 - t * 2.5) * 0.55",
            rangeMin = 0.05f, rangeMax = 3.0f, resolution = 22,
            materialPreset = ProceduralMaterialPreset.HOLOGRAPHIC,
            baseColorHex = "#9B78FF", gradientColorHex = "#00E5FF"
        ),
        ProceduralObject(
            id = "preset_mountain",
            name = "Mathematical Mountain",
            mode = SurfaceMode.CARTESIAN,
            formulaZ = "exp(-0.22 * (x*x + y*y)) * 1.9 + sin(x * 1.8) * cos(y * 1.8) * 0.3",
            rangeMin = -3.2f, rangeMax = 3.2f, resolution = 22,
            materialPreset = ProceduralMaterialPreset.CARTOON,
            baseColorHex = "#2BB673", gradientColorHex = "#F2CC8F"
        ),
        ProceduralObject(
            id = "preset_ripple",
            name = "Ripple Surface",
            mode = SurfaceMode.CARTESIAN,
            formulaZ = "sin(sqrt(x*x + y*y) * 3.0 - t * 3.2) / (1 + 0.35 * sqrt(x*x + y*y)) * 1.1",
            rangeMin = -3.2f, rangeMax = 3.2f, resolution = 24,
            materialPreset = ProceduralMaterialPreset.GLASS,
            baseColorHex = "#56CCF2", gradientColorHex = "#E0F2FE"
        ),
        ProceduralObject(
            id = "preset_blob",
            name = "Organic Blob",
            mode = SurfaceMode.SPHERICAL,
            formulaZ = "1.2 + 0.3 * sin(theta * 3 + t * 1.8) + 0.22 * cos(phi * 4 - t * 2.1)",
            rangeMin = 0f, rangeMax = 6.283f, resolution = 20,
            materialPreset = ProceduralMaterialPreset.CARTOON,
            baseColorHex = "#FF6B9D", gradientColorHex = "#FFD166"
        ),
        ProceduralObject(
            id = "preset_twisted",
            name = "Twisted Surface",
            mode = SurfaceMode.PARAMETRIC,
            formulaX = "(u - 0.5) * 3.0 * cos((v - 0.5) * 2.5 + t * 0.8)",
            formulaY = "(v - 0.5) * 3.0",
            formulaZ = "(u - 0.5) * 3.0 * sin((v - 0.5) * 2.5 + t * 0.8)",
            rangeMin = 0f, rangeMax = 1f, resolution = 20,
            materialPreset = ProceduralMaterialPreset.WIREFRAME,
            baseColorHex = "#00F5D4", gradientColorHex = "#38BDF8",
            wireframe = true
        ),
        ProceduralObject(
            id = "preset_energy_field",
            name = "Abstract Energy Field",
            mode = SurfaceMode.POLAR,
            formulaZ = "cos(r * 2.8 - t * 3) * sin(phi * 4 + t) * 0.85",
            rangeMin = 0.05f, rangeMax = 3.0f, resolution = 24,
            materialPreset = ProceduralMaterialPreset.ENERGY,
            baseColorHex = "#FACC15", gradientColorHex = "#FF2E93"
        )
    )
}
