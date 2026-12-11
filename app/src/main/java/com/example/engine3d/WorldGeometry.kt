package com.example.engine3d

import android.graphics.Color
import com.example.model.EnvironmentPreset
import com.example.model.PropType
import com.example.model.SceneProp

/**
 * Lightweight 3D colored box primitive used to compose stylized blocky/voxel worlds and props.
 */
data class BoxPart(
    val cx: Float,
    val cy: Float,
    val cz: Float,
    val sx: Float,
    val sy: Float,
    val sz: Float,
    val r: Float,
    val g: Float,
    val b: Float,
    val emissive: Float = 0f,
    val rotY: Float = 0f
)

object WorldGeometry {

    fun hexToRgb(hex: String, fallback: Triple<Float, Float, Float> = Triple(0.5f, 0.5f, 0.5f)): Triple<Float, Float, Float> {
        return try {
            val c = Color.parseColor(hex)
            Triple(Color.red(c) / 255f, Color.green(c) / 255f, Color.blue(c) / 255f)
        } catch (_: Exception) {
            fallback
        }
    }

    private fun MutableList<BoxPart>.box(
        cx: Float, cy: Float, cz: Float,
        sx: Float, sy: Float, sz: Float,
        hex: String,
        emissive: Float = 0f,
        rotY: Float = 0f
    ) {
        val (r, g, b) = hexToRgb(hex)
        add(BoxPart(cx, cy, cz, sx, sy, sz, r, g, b, emissive, rotY))
    }

    fun buildEnvironment(preset: EnvironmentPreset): List<BoxPart> {
        val list = mutableListOf<BoxPart>()
        when (preset) {
            EnvironmentPreset.TOWN_SQUARE -> buildTownSquare(list)
            EnvironmentPreset.CITY_STREET -> buildCityStreet(list)
            EnvironmentPreset.SCHOOL -> buildSchool(list)
            EnvironmentPreset.POLICE_STATION -> buildPoliceStation(list)
            EnvironmentPreset.MANSION -> buildMansion(list)
            EnvironmentPreset.OFFICE -> buildOffice(list)
            EnvironmentPreset.INDOOR_ROOM -> buildIndoorRoom(list)
            EnvironmentPreset.SHOP -> buildShop(list)
            EnvironmentPreset.PARK -> buildPark(list)
            EnvironmentPreset.CUSTOM_EMPTY -> buildEmptyStage(list)
        }
        return list
    }

    private fun buildTownSquare(out: MutableList<BoxPart>) {
        // Cobblestone plaza & outer grass apron
        out.box(0f, -0.25f, 0f, 34f, 0.5f, 34f, "#2E3A32")
        out.box(0f, -0.08f, 0f, 15f, 0.16f, 15f, "#5C6370")
        out.box(0f, -0.06f, 0f, 11.5f, 0.14f, 11.5f, "#6C7484")
        // Road running across front
        out.box(0f, -0.05f, 6.8f, 30f, 0.12f, 3.8f, "#2B303B")
        for (x in -10..10 step 3) {
            out.box(x.toFloat(), 0.02f, 6.8f, 1.4f, 0.02f, 0.22f, "#E5E7EB")
        }
        // Central stone fountain (behind actors so camera has dramatic depth)
        out.box(0f, 0.25f, -3.6f, 3.4f, 0.5f, 3.4f, "#8D96A6")
        out.box(0f, 0.42f, -3.6f, 2.7f, 0.25f, 2.7f, "#3BA7E0", emissive = 0.22f)
        out.box(0f, 1.05f, -3.6f, 0.7f, 1.3f, 0.7f, "#A2ACBC")
        out.box(0f, 1.75f, -3.6f, 1.3f, 0.22f, 1.3f, "#8D96A6")
        out.box(0f, 1.92f, -3.6f, 0.45f, 0.35f, 0.45f, "#7BD5F5", emissive = 0.3f)

        // Town Hall Clock Tower (center background)
        out.box(0f, 2.8f, -10.5f, 7.6f, 5.6f, 4.4f, "#C98B68")
        out.box(0f, 5.9f, -10.5f, 8.1f, 0.6f, 4.8f, "#5C3D38")
        out.box(0f, 7.6f, -10.3f, 2.8f, 3.2f, 2.8f, "#D99F78")
        out.box(0f, 9.5f, -10.3f, 3.3f, 0.6f, 3.3f, "#4A322F")
        out.box(0f, 7.7f, -8.85f, 1.25f, 1.25f, 0.12f, "#FFF4D6", emissive = 0.55f) // Clock face
        out.box(0f, 1.25f, -8.25f, 1.5f, 2.5f, 0.16f, "#4A3327") // Door
        // Lit Town Hall windows
        for (wx in listOf(-2.4f, 2.4f)) {
            out.box(wx, 2.3f, -8.25f, 1.1f, 1.2f, 0.12f, "#FFD584", emissive = 0.5f)
            out.box(wx, 4.2f, -8.25f, 1.1f, 1.1f, 0.12f, "#FFD584", emissive = 0.45f)
        }

        // Left Cafe Building with Striped Awning
        out.box(-7.8f, 2.2f, -5.2f, 4.8f, 4.4f, 6.2f, "#4E6A8A")
        out.box(-7.8f, 4.55f, -5.2f, 5.2f, 0.35f, 6.6f, "#2F3E54")
        out.box(-5.25f, 2.3f, -5.2f, 0.9f, 0.25f, 4.4f, "#D95D5D") // Awning
        out.box(-5.35f, 1.1f, -5.2f, 0.15f, 1.8f, 2.6f, "#FFE299", emissive = 0.45f)
        out.box(-5.35f, 3.4f, -6.4f, 0.15f, 0.95f, 1.1f, "#FFE299", emissive = 0.4f)
        out.box(-5.35f, 3.4f, -4.0f, 0.15f, 0.95f, 1.1f, "#FFE299", emissive = 0.4f)

        // Right Bakery / Shop Building
        out.box(7.8f, 2.4f, -5.2f, 4.8f, 4.8f, 6.2f, "#A65C52")
        out.box(7.8f, 4.95f, -5.2f, 5.2f, 0.35f, 6.6f, "#5D3330")
        out.box(5.25f, 2.35f, -5.2f, 0.9f, 0.25f, 4.4f, "#35A37B") // Green awning
        out.box(5.35f, 1.15f, -5.2f, 0.15f, 1.8f, 2.6f, "#FFE6A8", emissive = 0.45f)
        out.box(5.35f, 3.6f, -6.2f, 0.15f, 0.95f, 1.1f, "#FFE6A8", emissive = 0.4f)
        out.box(5.35f, 3.6f, -4.1f, 0.15f, 0.95f, 1.1f, "#FFE6A8", emissive = 0.4f)

        // Glowing Street Lamps around plaza
        for ((lx, lz) in listOf(-4.4f to 2.2f, 4.4f to 2.2f, -4.4f to -6.2f, 4.4f to -6.2f)) {
            addLampPost(out, lx, lz)
        }
        // Stylized Voxel Trees
        for ((tx, tz) in listOf(-6.8f to 2.8f, 6.8f to 2.8f, -6.0f to -10.2f, 6.0f to -10.2f)) {
            addTree(out, tx, tz)
        }
    }

    private fun buildCityStreet(out: MutableList<BoxPart>) {
        out.box(0f, -0.15f, 0f, 34f, 0.3f, 34f, "#232730")
        out.box(0f, -0.02f, 0f, 7.6f, 0.08f, 30f, "#1A1E26") // Main avenue
        for (z in -12..10 step 3) {
            out.box(0f, 0.04f, z.toFloat(), 0.22f, 0.02f, 1.5f, "#F2B85B")
        }
        // Sidewalks
        out.box(-6.8f, 0.06f, 0f, 6f, 0.14f, 30f, "#4A5262")
        out.box(6.8f, 0.06f, 0f, 6f, 0.14f, 30f, "#4A5262")

        // Skyscrapers with glowing office windows & neon accent trims
        val buildings = listOf(
            Triple(-7.5f, -3.5f, 9.5f),
            Triple(-7.5f, -10.5f, 12.5f),
            Triple(7.5f, -3.5f, 10.5f),
            Triple(7.5f, -10.5f, 13.5f),
            Triple(0f, -14.5f, 14.0f)
        )
        buildings.forEachIndexed { idx, (bx, bz, bh) ->
            val col = if (idx % 2 == 0) "#263145" else "#2F384C"
            out.box(bx, bh / 2f, bz, 5.2f, bh, 5.4f, col)
            // Neon signboard
            val neon = if (idx % 2 == 0) "#6485FF" else "#9B78FF"
            val signX = if (bx < 0) bx + 2.68f else if (bx > 0) bx - 2.68f else bx
            val signZ = if (bx == 0f) bz + 2.78f else bz
            if (bx != 0f) {
                out.box(signX, 2.8f, signZ, 0.16f, 0.65f, 3.2f, neon, emissive = 0.85f)
            } else {
                out.box(signX, 4.5f, signZ, 3.8f, 0.8f, 0.18f, "#35C98A", emissive = 0.8f)
            }
            // Window rows
            var wy = 4.2f
            while (wy < bh - 1f) {
                if (bx != 0f) {
                    out.box(signX, wy, bz - 1.2f, 0.12f, 0.65f, 0.9f, "#FFE09E", emissive = 0.65f)
                    out.box(signX, wy, bz + 1.2f, 0.12f, 0.65f, 0.9f, "#B9D6FF", emissive = 0.55f)
                } else {
                    out.box(-1.2f, wy, signZ, 0.9f, 0.7f, 0.12f, "#FFE09E", emissive = 0.65f)
                    out.box(1.2f, wy, signZ, 0.9f, 0.7f, 0.12f, "#FFE09E", emissive = 0.65f)
                }
                wy += 1.7f
            }
        }
        addLampPost(out, -4.3f, 2.2f)
        addLampPost(out, 4.3f, 2.2f)
        addLampPost(out, -4.3f, -6.5f)
        addLampPost(out, 4.3f, -6.5f)
        // Parked voxel car
        addCar(out, 2.1f, -5.8f, "#E05A6D")
    }

    private fun buildSchool(out: MutableList<BoxPart>) {
        out.box(0f, -0.2f, 0f, 32f, 0.4f, 32f, "#43754C") // Courtyard grass
        out.box(0f, -0.02f, 1.5f, 6.5f, 0.08f, 14f, "#A6AEBA") // Walkway
        // Main School Building
        out.box(0f, 2.6f, -8.5f, 14f, 5.2f, 5f, "#B55D4C")
        out.box(0f, 5.45f, -8.5f, 14.6f, 0.5f, 5.5f, "#3B4252")
        // Entrance portico & white pillars
        out.box(0f, 3.2f, -5.6f, 4.4f, 0.4f, 1.8f, "#E8ECF2")
        out.box(-1.8f, 1.6f, -5.0f, 0.4f, 3.2f, 0.4f, "#E8ECF2")
        out.box(1.8f, 1.6f, -5.0f, 0.4f, 3.2f, 0.4f, "#E8ECF2")
        out.box(0f, 1.25f, -5.95f, 2.0f, 2.5f, 0.16f, "#3C4E6C")
        for (wx in listOf(-4.8f, -2.8f, 2.8f, 4.8f)) {
            out.box(wx, 1.8f, -5.95f, 1.1f, 1.2f, 0.14f, "#A8DCFF", emissive = 0.25f)
            out.box(wx, 3.8f, -5.95f, 1.1f, 1.2f, 0.14f, "#A8DCFF", emissive = 0.25f)
        }
        // Flagpole
        out.box(4.6f, 2.6f, -2.5f, 0.14f, 5.2f, 0.14f, "#D4DCE8")
        out.box(5.3f, 4.6f, -2.5f, 1.3f, 0.75f, 0.08f, "#6485FF")
        addTree(out, -6.2f, -2.0f)
        addTree(out, 6.5f, -1.8f)
        addBench(out, -3.5f, 1.8f)
    }

    private fun buildPoliceStation(out: MutableList<BoxPart>) {
        out.box(0f, -0.2f, 0f, 32f, 0.4f, 32f, "#39404D")
        out.box(0f, -0.02f, 0f, 16f, 0.08f, 12f, "#545D6E")
        // Precinct HQ
        out.box(0f, 2.7f, -8.5f, 11.5f, 5.4f, 5.2f, "#3A4E73")
        out.box(0f, 5.6f, -8.5f, 12f, 0.45f, 5.6f, "#222E47")
        out.box(0f, 4.4f, -5.8f, 5.4f, 0.75f, 0.2f, "#6485FF", emissive = 0.65f) // Police Sign bar
        out.box(-1.8f, 6.1f, -6.2f, 0.55f, 0.55f, 0.55f, "#3B82F6", emissive = 0.9f)
        out.box(1.8f, 6.1f, -6.2f, 0.55f, 0.55f, 0.55f, "#F16C78", emissive = 0.9f)
        out.box(0f, 1.3f, -5.85f, 2.2f, 2.6f, 0.16f, "#A6D4FA", emissive = 0.35f)
        addCar(out, -4.6f, -2.8f, "#25407A")
        addLampPost(out, 4.4f, -2.2f)
        addLampPost(out, -4.4f, 2.8f)
    }

    private fun buildMansion(out: MutableList<BoxPart>) {
        out.box(0f, -0.2f, 0f, 34f, 0.4f, 34f, "#2F5B3C")
        out.box(0f, -0.01f, 0f, 4.2f, 0.08f, 14f, "#B6A895")
        out.box(0f, 0.04f, -1.0f, 1.9f, 0.04f, 10f, "#A33443") // Red carpet
        // Grand Manor
        out.box(0f, 3.2f, -9.2f, 13.5f, 6.4f, 5.5f, "#DFD3C3")
        out.box(0f, 6.7f, -9.2f, 14.2f, 0.7f, 6.0f, "#3E3845")
        for (px in listOf(-2.6f, -1.3f, 1.3f, 2.6f)) {
            out.box(px, 2.6f, -6.0f, 0.42f, 5.2f, 0.42f, "#F5EFE6")
        }
        out.box(0f, 5.3f, -6.1f, 6.2f, 0.4f, 1.2f, "#EFE6D8")
        for (wx in listOf(-4.8f, 4.8f)) {
            out.box(wx, 2.2f, -6.4f, 1.4f, 1.8f, 0.14f, "#FFD98E", emissive = 0.55f)
            out.box(wx, 4.6f, -6.4f, 1.4f, 1.5f, 0.14f, "#FFD98E", emissive = 0.55f)
        }
        // Hedge rows
        out.box(-3.6f, 0.55f, 1.5f, 1.1f, 1.1f, 8.5f, "#2A6B3F")
        out.box(3.6f, 0.55f, 1.5f, 1.1f, 1.1f, 8.5f, "#2A6B3F")
        addLampPost(out, -2.5f, 3.2f)
        addLampPost(out, 2.5f, 3.2f)
    }

    private fun buildOffice(out: MutableList<BoxPart>) {
        out.box(0f, -0.1f, 0f, 14f, 0.2f, 12f, "#3A4252") // Floor
        out.box(0f, 2.4f, -5.8f, 14f, 5.0f, 0.3f, "#252D3D") // Back wall
        out.box(-6.8f, 2.4f, 0f, 0.3f, 5.0f, 12f, "#2A3345")
        out.box(6.8f, 2.4f, 0f, 0.3f, 5.0f, 12f, "#2A3345")
        // Panoramic window on back wall
        out.box(0f, 2.7f, -5.6f, 8.4f, 2.6f, 0.12f, "#6EA2E0", emissive = 0.42f)
        // Executive Desk & Monitor
        out.box(0f, 0.45f, -2.2f, 3.2f, 0.9f, 1.3f, "#6E523C")
        out.box(0f, 1.25f, -2.4f, 1.1f, 0.65f, 0.1f, "#1E293B")
        out.box(0f, 1.25f, -2.33f, 0.98f, 0.54f, 0.04f, "#6485FF", emissive = 0.65f)
        // Bookshelf
        out.box(-5.2f, 1.5f, -4.6f, 2.0f, 3.0f, 0.7f, "#4D3B2C")
    }

    private fun buildIndoorRoom(out: MutableList<BoxPart>) {
        out.box(0f, -0.1f, 0f, 12f, 0.2f, 11f, "#6D5440") // Warm wood floor
        out.box(0f, 0.02f, 0.2f, 5.2f, 0.04f, 3.8f, "#4B5D85") // Rug
        out.box(0f, 2.3f, -5.2f, 12f, 4.8f, 0.3f, "#323A4C")
        out.box(-5.8f, 2.3f, 0f, 0.3f, 4.8f, 11f, "#2C3344")
        out.box(5.8f, 2.3f, 0f, 0.3f, 4.8f, 11f, "#2C3344")
        // Sofa
        out.box(0f, 0.42f, -3.5f, 3.6f, 0.84f, 1.25f, "#5C4B7D")
        out.box(0f, 1.0f, -4.0f, 3.6f, 0.9f, 0.35f, "#4E3E6D")
        // Window with warm light
        out.box(-3.6f, 2.6f, -5.0f, 2.1f, 1.6f, 0.12f, "#FFDF9A", emissive = 0.5f)
        // Standing lamp
        out.box(3.4f, 0.9f, -3.6f, 0.16f, 1.8f, 0.16f, "#2B2F3A")
        out.box(3.4f, 1.95f, -3.6f, 0.65f, 0.55f, 0.65f, "#FFE4A3", emissive = 0.7f)
    }

    private fun buildShop(out: MutableList<BoxPart>) {
        out.box(0f, -0.1f, 0f, 13f, 0.2f, 12f, "#4F5769")
        out.box(0f, 2.4f, -5.6f, 13f, 5.0f, 0.3f, "#2E374A")
        out.box(-6.3f, 2.4f, 0f, 0.3f, 5.0f, 12f, "#2B3345")
        out.box(6.3f, 2.4f, 0f, 0.3f, 5.0f, 12f, "#2B3345")
        // Counter
        out.box(0f, 0.55f, -3.2f, 4.4f, 1.1f, 1.1f, "#8E6342")
        // Colorful shelf items
        val colors = listOf("#F16C78", "#35C98A", "#6485FF", "#F2B85B")
        for (i in 0..3) {
            val sx = -4.2f + i * 2.8f
            out.box(sx, 1.6f, -5.0f, 2.0f, 2.8f, 0.65f, "#3E4A61")
            out.box(sx, 2.3f, -4.75f, 1.2f, 0.5f, 0.35f, colors[i])
        }
    }

    private fun buildPark(out: MutableList<BoxPart>) {
        out.box(0f, -0.2f, 0f, 34f, 0.4f, 34f, "#3B7A4B")
        out.box(0f, -0.02f, 0f, 3.6f, 0.08f, 24f, "#B7A68B") // Winding path
        // Pond
        out.box(5.6f, -0.01f, -4.5f, 5.5f, 0.1f, 4.5f, "#3CA2DC", emissive = 0.18f)
        // Gazebo
        out.box(-5.2f, 0.18f, -5.5f, 3.6f, 0.36f, 3.6f, "#A68A6E")
        out.box(-5.2f, 2.9f, -5.5f, 4.0f, 0.45f, 4.0f, "#7C4D3A")
        for ((dx, dz) in listOf(-1.5f to -1.5f, 1.5f to -1.5f, -1.5f to 1.5f, 1.5f to 1.5f)) {
            out.box(-5.2f + dx, 1.5f, -5.5f + dz, 0.25f, 2.6f, 0.25f, "#D9CBB8")
        }
        for ((tx, tz) in listOf(-6.2f to 1.8f, 6.2f to 1.5f, -3.0f to -10.0f, 3.2f to -10.5f)) {
            addTree(out, tx, tz)
        }
        addBench(out, -2.5f, -1.2f)
        addLampPost(out, 2.4f, -1.5f)
    }

    private fun buildEmptyStage(out: MutableList<BoxPart>) {
        out.box(0f, -0.15f, 0f, 24f, 0.3f, 24f, "#1C2230")
    }

    fun buildPropParts(prop: SceneProp): List<BoxPart> {
        val list = mutableListOf<BoxPart>()
        val s = prop.scale.coerceIn(0.3f, 3f)
        val hex = prop.colorHex
        when (prop.type) {
            PropType.BENCH -> {
                list.box(0f, 0.45f * s, 0f, 1.8f * s, 0.14f * s, 0.6f * s, hex)
                list.box(0f, 0.85f * s, -0.25f * s, 1.8f * s, 0.55f * s, 0.12f * s, hex)
                list.box(-0.75f * s, 0.22f * s, 0f, 0.14f * s, 0.44f * s, 0.52f * s, "#2A303D")
                list.box(0.75f * s, 0.22f * s, 0f, 0.14f * s, 0.44f * s, 0.52f * s, "#2A303D")
            }
            PropType.LAMP_POST -> addLampPost(list, 0f, 0f, s)
            PropType.TREE -> addTree(list, 0f, 0f, s)
            PropType.CRATE -> {
                list.box(0f, 0.45f * s, 0f, 0.9f * s, 0.9f * s, 0.9f * s, hex)
                list.box(0f, 0.45f * s, 0f, 0.95f * s, 0.12f * s, 0.95f * s, "#4A3624")
            }
            PropType.TABLE -> {
                list.box(0f, 0.78f * s, 0f, 1.3f * s, 0.12f * s, 1.3f * s, hex)
                list.box(0f, 0.38f * s, 0f, 0.22f * s, 0.76f * s, 0.22f * s, "#2E3545")
            }
            PropType.CHAIR -> {
                list.box(0f, 0.46f * s, 0f, 0.6f * s, 0.1f * s, 0.6f * s, hex)
                list.box(0f, 0.86f * s, -0.26f * s, 0.6f * s, 0.7f * s, 0.1f * s, hex)
                list.box(0f, 0.23f * s, 0f, 0.48f * s, 0.46f * s, 0.48f * s, "#2E3545")
            }
            PropType.SIGNPOST -> {
                list.box(0f, 1.0f * s, 0f, 0.16f * s, 2.0f * s, 0.16f * s, "#4B5563")
                list.box(0f, 1.72f * s, 0.08f * s, 1.25f * s, 0.48f * s, 0.12f * s, hex)
            }
            PropType.BARREL -> {
                list.box(0f, 0.5f * s, 0f, 0.72f * s, 1.0f * s, 0.72f * s, hex)
                list.box(0f, 0.25f * s, 0f, 0.76f * s, 0.1f * s, 0.76f * s, "#2C3240")
                list.box(0f, 0.75f * s, 0f, 0.76f * s, 0.1f * s, 0.76f * s, "#2C3240")
            }
            PropType.CAR_BLOCK -> addCar(list, 0f, 0f, hex, s)
            PropType.FOUNTAIN -> {
                list.box(0f, 0.25f * s, 0f, 2.2f * s, 0.5f * s, 2.2f * s, "#8D96A6")
                list.box(0f, 0.42f * s, 0f, 1.7f * s, 0.22f * s, 1.7f * s, "#3BA7E0", emissive = 0.25f)
                list.box(0f, 0.95f * s, 0f, 0.5f * s, 1.0f * s, 0.5f * s, "#A2ACBC")
            }
        }
        return list
    }

    private fun addLampPost(out: MutableList<BoxPart>, x: Float, z: Float, s: Float = 1f) {
        out.box(x, 0.18f * s, z, 0.45f * s, 0.36f * s, 0.45f * s, "#2C3340")
        out.box(x, 1.85f * s, z, 0.16f * s, 3.2f * s, 0.16f * s, "#3A4252")
        out.box(x, 3.55f * s, z, 0.52f * s, 0.52f * s, 0.52f * s, "#FFE39E", emissive = 0.85f)
    }

    private fun addTree(out: MutableList<BoxPart>, x: Float, z: Float, s: Float = 1f) {
        out.box(x, 0.9f * s, z, 0.48f * s, 1.8f * s, 0.48f * s, "#6E4B32")
        out.box(x, 2.25f * s, z, 1.85f * s, 1.35f * s, 1.85f * s, "#2F7D4C")
        out.box(x, 3.15f * s, z, 1.25f * s, 0.95f * s, 1.25f * s, "#3D995E")
    }

    private fun addBench(out: MutableList<BoxPart>, x: Float, z: Float) {
        out.box(x, 0.42f, z, 1.8f, 0.14f, 0.55f, "#8B6443")
        out.box(x, 0.8f, z - 0.22f, 1.8f, 0.52f, 0.12f, "#7C583B")
    }

    private fun addCar(out: MutableList<BoxPart>, x: Float, z: Float, bodyHex: String, s: Float = 1f) {
        out.box(x, 0.52f * s, z, 1.7f * s, 0.62f * s, 3.3f * s, bodyHex)
        out.box(x, 1.05f * s, z - 0.15f * s, 1.48f * s, 0.52f * s, 1.75f * s, "#A7D4FA", emissive = 0.2f)
        for ((wx, wz) in listOf(-0.85f to -1.0f, 0.85f to -1.0f, -0.85f to 1.0f, 0.85f to 1.0f)) {
            out.box(x + wx * s, 0.25f * s, z + wz * s, 0.22f * s, 0.48f * s, 0.48f * s, "#161A22")
        }
        out.box(x - 0.52f * s, 0.55f * s, z + 1.66f * s, 0.35f * s, 0.2f * s, 0.08f * s, "#FFF0B3", emissive = 0.9f)
        out.box(x + 0.52f * s, 0.55f * s, z + 1.66f * s, 0.35f * s, 0.2f * s, 0.08f * s, "#FFF0B3", emissive = 0.9f)
    }
}
