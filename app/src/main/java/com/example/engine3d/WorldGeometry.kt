package com.example.engine3d

import android.graphics.Color
import com.example.model.EnvironmentPreset
import com.example.model.PropType
import com.example.model.SceneProp

enum class DepthLayer(val parallaxFactor: Float, val planeZ: Float, val flattenZ: Float) {
    BACKGROUND(0.18f, -15.5f, 0.25f),
    DISTANT(0.42f, -10.5f, 0.40f),
    MIDGROUND(0.75f, -4.8f, 0.55f),
    CHARACTERS(1.0f, 0f, 0.72f),
    FOREGROUND(1.38f, 3.6f, 0.35f)
}

enum class PartRole {
    GROUND,
    BACKDROP,
    STRUCTURE,
    DETAIL
}

/**
 * Lightweight 3D colored box primitive used to compose stylized low-poly/blocky worlds,
 * 2.5D parallax layers, and custom props.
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
    val rotY: Float = 0f,
    val layer: DepthLayer = DepthLayer.MIDGROUND,
    val role: PartRole = PartRole.STRUCTURE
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

    private fun inferLayer(cz: Float, role: PartRole): DepthLayer = when {
        role == PartRole.GROUND -> DepthLayer.MIDGROUND
        cz <= -10.0f -> DepthLayer.BACKGROUND
        cz <= -6.0f -> DepthLayer.DISTANT
        cz >= 3.0f -> DepthLayer.FOREGROUND
        else -> DepthLayer.MIDGROUND
    }

    private fun MutableList<BoxPart>.box(
        cx: Float, cy: Float, cz: Float,
        sx: Float, sy: Float, sz: Float,
        hex: String,
        emissive: Float = 0f,
        rotY: Float = 0f,
        layer: DepthLayer? = null,
        role: PartRole = PartRole.STRUCTURE
    ) {
        val (r, g, b) = hexToRgb(hex)
        val resolvedLayer = layer ?: inferLayer(cz, role)
        add(BoxPart(cx, cy, cz, sx, sy, sz, r, g, b, emissive, rotY, resolvedLayer, role))
    }

    fun buildEnvironment(preset: EnvironmentPreset): List<BoxPart> {
        val list = mutableListOf<BoxPart>()
        when (preset) {
            EnvironmentPreset.MODERN_CITY -> buildModernCity(list)
            EnvironmentPreset.TOWN_SQUARE -> buildTownSquare(list)
            EnvironmentPreset.VILLAGE -> buildVillage(list)
            EnvironmentPreset.SCHOOL -> buildSchool(list)
            EnvironmentPreset.CLASSROOM -> buildClassroom(list)
            EnvironmentPreset.OFFICE -> buildOffice(list)
            EnvironmentPreset.PARK -> buildPark(list)
            EnvironmentPreset.BASKETBALL_COURT -> buildBasketballCourt(list)
            EnvironmentPreset.HOUSE_INTERIOR -> buildHouseInterior(list)
            EnvironmentPreset.CITY_STREET -> buildCityStreet(list)
            EnvironmentPreset.SHOP -> buildShop(list)
            EnvironmentPreset.MOUNTAIN -> buildMountain(list)
            EnvironmentPreset.POLICE_STATION -> buildPoliceStation(list)
            EnvironmentPreset.MANSION -> buildMansion(list)
            EnvironmentPreset.INDOOR_ROOM -> buildIndoorRoom(list)
            EnvironmentPreset.CUSTOM_EMPTY -> buildEmptyStage(list)
            EnvironmentPreset.TRAIN_STATION -> buildTrainStation(list)
            EnvironmentPreset.BUSY_BAZAAR -> buildBusyBazaar(list)
            EnvironmentPreset.HOSPITAL_WARD -> buildHospitalWard(list)
            EnvironmentPreset.COURTROOM -> buildCourtroom(list)
            EnvironmentPreset.BANK_VAULT -> buildBankVault(list)
            EnvironmentPreset.SHOPPING_MALL -> buildShoppingMall(list)
            EnvironmentPreset.CAFE_BAKERY -> buildCafeBakery(list)
            EnvironmentPreset.TV_NEWS_STUDIO -> buildTvNewsStudio(list)
            EnvironmentPreset.SCIENCE_LAB -> buildScienceLab(list)
            EnvironmentPreset.LIBRARY -> buildLibrary(list)
            EnvironmentPreset.COZY_BEDROOM -> buildCozyBedroom(list)
            EnvironmentPreset.MODERN_KITCHEN -> buildModernKitchen(list)
            EnvironmentPreset.PARK_FOUNTAIN -> buildParkFountain(list)
            EnvironmentPreset.FOREST_CAMPFIRE -> buildForestCampfire(list)
            EnvironmentPreset.MOUNTAIN_WATERFALL -> buildMountainWaterfall(list)
            EnvironmentPreset.BEACH_PIER -> buildBeachPier(list)
            EnvironmentPreset.DESERT_RUINS -> buildDesertRuins(list)
            EnvironmentPreset.VILLAGE_FARM -> buildVillageFarm(list)
            EnvironmentPreset.HIGHWAY_BRIDGE -> buildHighwayBridge(list)
            EnvironmentPreset.CYBERPUNK_ALLEY -> buildCyberpunkAlley(list)
            EnvironmentPreset.MEDIEVAL_CASTLE -> buildMedievalCastle(list)
            EnvironmentPreset.SPACESHIP_BRIDGE -> buildSpaceshipBridge(list)
        }
        return list
    }

    /**
     * Lightweight foreground parallax framing silhouettes for Style B (2.5D Layered Cutout).
     */
    fun build25DForegroundFrame(preset: EnvironmentPreset): List<BoxPart> {
        val out = mutableListOf<BoxPart>()
        val isIndoor = preset in setOf(
            EnvironmentPreset.CLASSROOM,
            EnvironmentPreset.OFFICE,
            EnvironmentPreset.HOUSE_INTERIOR,
            EnvironmentPreset.INDOOR_ROOM,
            EnvironmentPreset.SHOP,
            EnvironmentPreset.HOSPITAL_WARD,
            EnvironmentPreset.COURTROOM,
            EnvironmentPreset.BANK_VAULT,
            EnvironmentPreset.SHOPPING_MALL,
            EnvironmentPreset.CAFE_BAKERY,
            EnvironmentPreset.TV_NEWS_STUDIO,
            EnvironmentPreset.SCIENCE_LAB,
            EnvironmentPreset.LIBRARY,
            EnvironmentPreset.COZY_BEDROOM,
            EnvironmentPreset.MODERN_KITCHEN,
            EnvironmentPreset.SPACESHIP_BRIDGE
        )
        if (isIndoor) {
            out.box(-4.8f, 2.2f, 3.8f, 0.85f, 4.6f, 0.35f, "#1E2534", layer = DepthLayer.FOREGROUND, role = PartRole.DETAIL)
            out.box(4.8f, 2.2f, 3.8f, 0.85f, 4.6f, 0.35f, "#1E2534", layer = DepthLayer.FOREGROUND, role = PartRole.DETAIL)
            out.box(0f, 4.35f, 3.8f, 10.6f, 0.45f, 0.35f, "#262F42", layer = DepthLayer.FOREGROUND, role = PartRole.DETAIL)
        } else {
            // Left & right foreground cutout foliage / framing silhouettes for storybook parallax depth
            out.box(-4.6f, 0.55f, 3.7f, 1.8f, 1.1f, 0.55f, "#1D4D38", layer = DepthLayer.FOREGROUND, role = PartRole.DETAIL)
            out.box(-3.8f, 0.35f, 3.9f, 1.1f, 0.7f, 0.45f, "#26684A", layer = DepthLayer.FOREGROUND, role = PartRole.DETAIL)
            out.box(4.6f, 0.55f, 3.7f, 1.8f, 1.1f, 0.55f, "#1D4D38", layer = DepthLayer.FOREGROUND, role = PartRole.DETAIL)
            out.box(3.8f, 0.35f, 3.9f, 1.1f, 0.7f, 0.45f, "#26684A", layer = DepthLayer.FOREGROUND, role = PartRole.DETAIL)
        }
        return out
    }

    private fun buildModernCity(out: MutableList<BoxPart>) {
        out.box(0f, -0.22f, 0f, 36f, 0.44f, 36f, "#3B4454", role = PartRole.GROUND)
        out.box(0f, -0.02f, 0f, 10f, 0.08f, 26f, "#546074", role = PartRole.GROUND)
        out.box(0f, 0.02f, 5.8f, 30f, 0.08f, 3.6f, "#262C38", role = PartRole.GROUND)
        for (x in -10..10 step 3) {
            out.box(x.toFloat(), 0.07f, 5.8f, 1.4f, 0.02f, 0.22f, "#F4F7FA", role = PartRole.DETAIL)
        }
        // Bright colorful modern skyline towers (Background & Distant)
        val towers = listOf(
            Triple(-9.2f, -11.5f, 14.5f) to "#4A78B8",
            Triple(-3.4f, -13.0f, 17.5f) to "#3F9EB8",
            Triple(3.6f, -12.2f, 15.5f) to "#5A6CD6",
            Triple(9.4f, -11.0f, 13.0f) to "#E07A5F",
            Triple(-7.5f, -5.8f, 7.6f) to "#E8EDF5",
            Triple(7.5f, -5.8f, 8.2f) to "#DCE6F2"
        )
        towers.forEachIndexed { i, (pos, col) ->
            val (bx, bz, bh) = pos
            val layer = if (bz <= -10f) DepthLayer.BACKGROUND else DepthLayer.DISTANT
            out.box(bx, bh / 2f, bz, 4.6f, bh, 4.2f, col, layer = layer, role = PartRole.BACKDROP)
            out.box(bx, bh + 0.25f, bz, 4.85f, 0.4f, 4.45f, "#2A3447", layer = layer, role = PartRole.BACKDROP)
            // Glass window strips
            var wy = 2.2f
            while (wy < bh - 0.8f) {
                val glow = if (i % 2 == 0) "#A8E0FF" else "#FFE599"
                out.box(bx, wy, bz + 2.15f, 3.4f, 0.65f, 0.10f, glow, emissive = 0.42f, layer = layer, role = PartRole.DETAIL)
                wy += 1.65f
            }
        }
        // Skybridge connecting background towers
        out.box(0f, 7.2f, -12.4f, 8.2f, 1.0f, 1.3f, "#6485FF", emissive = 0.25f, layer = DepthLayer.BACKGROUND)
        // Colorful modern storefront canopies & planters
        out.box(-5.1f, 2.3f, -5.6f, 0.85f, 0.26f, 3.8f, "#FF595E", layer = DepthLayer.MIDGROUND)
        out.box(5.1f, 2.3f, -5.6f, 0.85f, 0.26f, 3.8f, "#2EC4B6", layer = DepthLayer.MIDGROUND)
        addTree(out, -5.0f, 2.0f)
        addTree(out, 5.0f, 2.0f)
        addLampPost(out, -3.8f, -1.6f)
        addLampPost(out, 3.8f, -1.6f)
        addCar(out, 4.2f, 5.5f, "#38A3F1", rotY = 90f)
    }

    private fun buildTownSquare(out: MutableList<BoxPart>) {
        // Cobblestone plaza & outer grass apron
        out.box(0f, -0.25f, 0f, 34f, 0.5f, 34f, "#355E3E", role = PartRole.GROUND)
        out.box(0f, -0.08f, 0f, 15f, 0.16f, 15f, "#646C7C", role = PartRole.GROUND)
        out.box(0f, -0.06f, 0f, 11.5f, 0.14f, 11.5f, "#788294", role = PartRole.GROUND)
        // Road running across front
        out.box(0f, -0.05f, 6.8f, 30f, 0.12f, 3.8f, "#2B303B", role = PartRole.GROUND)
        for (x in -10..10 step 3) {
            out.box(x.toFloat(), 0.02f, 6.8f, 1.4f, 0.02f, 0.22f, "#E5E7EB", role = PartRole.DETAIL)
        }
        // Central stone fountain (behind actors so camera has dramatic depth)
        out.box(0f, 0.25f, -3.6f, 3.4f, 0.5f, 3.4f, "#8D96A6", layer = DepthLayer.MIDGROUND)
        out.box(0f, 0.42f, -3.6f, 2.7f, 0.25f, 2.7f, "#3BA7E0", emissive = 0.22f, layer = DepthLayer.MIDGROUND)
        out.box(0f, 1.05f, -3.6f, 0.7f, 1.3f, 0.7f, "#A2ACBC", layer = DepthLayer.MIDGROUND)
        out.box(0f, 1.75f, -3.6f, 1.3f, 0.22f, 1.3f, "#8D96A6", layer = DepthLayer.MIDGROUND)
        out.box(0f, 1.92f, -3.6f, 0.45f, 0.35f, 0.45f, "#7BD5F5", emissive = 0.3f, layer = DepthLayer.MIDGROUND)

        // Town Hall Clock Tower (center background)
        out.box(0f, 2.8f, -10.5f, 7.6f, 5.6f, 4.4f, "#D9926A", layer = DepthLayer.BACKGROUND, role = PartRole.BACKDROP)
        out.box(0f, 5.9f, -10.5f, 8.1f, 0.6f, 4.8f, "#5C3D38", layer = DepthLayer.BACKGROUND, role = PartRole.BACKDROP)
        out.box(0f, 7.6f, -10.3f, 2.8f, 3.2f, 2.8f, "#E6A87E", layer = DepthLayer.BACKGROUND, role = PartRole.BACKDROP)
        out.box(0f, 9.5f, -10.3f, 3.3f, 0.6f, 3.3f, "#4A322F", layer = DepthLayer.BACKGROUND, role = PartRole.BACKDROP)
        out.box(0f, 7.7f, -8.85f, 1.25f, 1.25f, 0.12f, "#FFF4D6", emissive = 0.55f, layer = DepthLayer.BACKGROUND)
        out.box(0f, 1.25f, -8.25f, 1.5f, 2.5f, 0.16f, "#4A3327", layer = DepthLayer.BACKGROUND)
        for (wx in listOf(-2.4f, 2.4f)) {
            out.box(wx, 2.3f, -8.25f, 1.1f, 1.2f, 0.12f, "#FFD584", emissive = 0.5f, layer = DepthLayer.BACKGROUND, role = PartRole.DETAIL)
            out.box(wx, 4.2f, -8.25f, 1.1f, 1.1f, 0.12f, "#FFD584", emissive = 0.45f, layer = DepthLayer.BACKGROUND, role = PartRole.DETAIL)
        }

        // Left Cafe Building
        out.box(-7.8f, 2.2f, -5.2f, 4.8f, 4.4f, 6.2f, "#52769E", layer = DepthLayer.DISTANT, role = PartRole.BACKDROP)
        out.box(-7.8f, 4.55f, -5.2f, 5.2f, 0.35f, 6.6f, "#2F3E54", layer = DepthLayer.DISTANT)
        out.box(-5.25f, 2.3f, -5.2f, 0.9f, 0.25f, 4.4f, "#E25A5A", layer = DepthLayer.MIDGROUND)
        out.box(-5.35f, 1.1f, -5.2f, 0.15f, 1.8f, 2.6f, "#FFE299", emissive = 0.45f, layer = DepthLayer.DISTANT)
        out.box(-5.35f, 3.4f, -6.4f, 0.15f, 0.95f, 1.1f, "#FFE299", emissive = 0.4f, layer = DepthLayer.DISTANT, role = PartRole.DETAIL)
        out.box(-5.35f, 3.4f, -4.0f, 0.15f, 0.95f, 1.1f, "#FFE299", emissive = 0.4f, layer = DepthLayer.DISTANT, role = PartRole.DETAIL)

        // Right Bakery / Shop Building
        out.box(7.8f, 2.4f, -5.2f, 4.8f, 4.8f, 6.2f, "#BC6658", layer = DepthLayer.DISTANT, role = PartRole.BACKDROP)
        out.box(7.8f, 4.95f, -5.2f, 5.2f, 0.35f, 6.6f, "#5D3330", layer = DepthLayer.DISTANT)
        out.box(5.25f, 2.35f, -5.2f, 0.9f, 0.25f, 4.4f, "#35A37B", layer = DepthLayer.MIDGROUND)
        out.box(5.35f, 1.15f, -5.2f, 0.15f, 1.8f, 2.6f, "#FFE6A8", emissive = 0.45f, layer = DepthLayer.DISTANT)
        out.box(5.35f, 3.6f, -6.2f, 0.15f, 0.95f, 1.1f, "#FFE6A8", emissive = 0.4f, layer = DepthLayer.DISTANT, role = PartRole.DETAIL)
        out.box(5.35f, 3.6f, -4.1f, 0.15f, 0.95f, 1.1f, "#FFE6A8", emissive = 0.4f, layer = DepthLayer.DISTANT, role = PartRole.DETAIL)

        for ((lx, lz) in listOf(-4.4f to 2.2f, 4.4f to 2.2f, -4.4f to -6.2f, 4.4f to -6.2f)) {
            addLampPost(out, lx, lz)
        }
        for ((tx, tz) in listOf(-6.8f to 2.8f, 6.8f to 2.8f, -6.0f to -10.2f, 6.0f to -10.2f)) {
            addTree(out, tx, tz)
        }
    }

    private fun buildVillage(out: MutableList<BoxPart>) {
        // Lush green pasture & dirt village lane
        out.box(0f, -0.25f, 0f, 36f, 0.5f, 36f, "#4F944F", role = PartRole.GROUND)
        out.box(0f, -0.02f, 0f, 4.4f, 0.08f, 28f, "#C4A478", role = PartRole.GROUND)
        // Distant rolling green hills
        out.box(-9.0f, 2.2f, -15.0f, 12.0f, 4.4f, 5.0f, "#3B7A4B", layer = DepthLayer.BACKGROUND, role = PartRole.BACKDROP)
        out.box(8.5f, 2.8f, -15.5f, 13.0f, 5.6f, 5.0f, "#346B43", layer = DepthLayer.BACKGROUND, role = PartRole.BACKDROP)
        // Left Cozy Cottage with stepped terracotta roof
        out.box(-6.6f, 1.6f, -6.2f, 4.6f, 3.2f, 4.4f, "#F2DEC2", layer = DepthLayer.DISTANT, role = PartRole.BACKDROP)
        out.box(-6.6f, 3.45f, -6.2f, 5.2f, 0.65f, 5.0f, "#C95B42", layer = DepthLayer.DISTANT)
        out.box(-6.6f, 4.05f, -6.2f, 3.6f, 0.6f, 3.8f, "#B54C35", layer = DepthLayer.DISTANT)
        out.box(-6.6f, 0.95f, -3.95f, 1.0f, 1.9f, 0.14f, "#6E472B", layer = DepthLayer.DISTANT)
        out.box(-5.2f, 1.9f, -3.95f, 0.9f, 0.9f, 0.14f, "#FFE299", emissive = 0.45f, layer = DepthLayer.DISTANT)
        // Right Village Cottage
        out.box(6.8f, 1.7f, -6.8f, 4.8f, 3.4f, 4.6f, "#EED4B0", layer = DepthLayer.DISTANT, role = PartRole.BACKDROP)
        out.box(6.8f, 3.65f, -6.8f, 5.4f, 0.65f, 5.2f, "#4D7C5B", layer = DepthLayer.DISTANT)
        out.box(6.8f, 4.25f, -6.8f, 3.6f, 0.6f, 3.8f, "#3D664A", layer = DepthLayer.DISTANT)
        out.box(6.8f, 1.0f, -4.45f, 1.0f, 2.0f, 0.14f, "#5C3A21", layer = DepthLayer.DISTANT)
        // Stone Village Well
        out.box(0f, 0.52f, -4.4f, 1.6f, 1.05f, 1.6f, "#8E96A4", layer = DepthLayer.MIDGROUND)
        out.box(0f, 1.08f, -4.4f, 1.25f, 0.12f, 1.25f, "#3CA2DC", emissive = 0.2f, layer = DepthLayer.MIDGROUND)
        out.box(-0.65f, 1.55f, -4.4f, 0.14f, 1.2f, 0.14f, "#6E4B32", layer = DepthLayer.MIDGROUND)
        out.box(0.65f, 1.55f, -4.4f, 0.14f, 1.2f, 0.14f, "#6E4B32", layer = DepthLayer.MIDGROUND)
        out.box(0f, 2.25f, -4.4f, 1.9f, 0.35f, 1.7f, "#B5523D", layer = DepthLayer.MIDGROUND)
        // Wooden fence posts along lane
        for (fx in listOf(-4.2f, -3.0f, 3.0f, 4.2f)) {
            out.box(fx, 0.45f, 1.8f, 0.18f, 0.9f, 0.18f, "#8C6239", layer = DepthLayer.MIDGROUND, role = PartRole.DETAIL)
        }
        out.box(-3.6f, 0.62f, 1.8f, 1.6f, 0.14f, 0.1f, "#A67C52", layer = DepthLayer.MIDGROUND, role = PartRole.DETAIL)
        out.box(3.6f, 0.62f, 1.8f, 1.6f, 0.14f, 0.1f, "#A67C52", layer = DepthLayer.MIDGROUND, role = PartRole.DETAIL)
        addTree(out, -5.5f, 0.2f)
        addTree(out, 5.6f, 0.5f)
        addTree(out, -2.5f, -10.5f)
        addTree(out, 2.8f, -10.8f)
    }

    private fun buildClassroom(out: MutableList<BoxPart>) {
        out.box(0f, -0.1f, 0f, 14f, 0.2f, 12f, "#B89368", role = PartRole.GROUND) // Warm wood floor
        out.box(0f, 2.5f, -5.6f, 14f, 5.2f, 0.3f, "#EAE4D3", layer = DepthLayer.DISTANT, role = PartRole.BACKDROP)
        out.box(-6.8f, 2.5f, 0f, 0.3f, 5.2f, 12f, "#DDD5C1", layer = DepthLayer.MIDGROUND, role = PartRole.BACKDROP)
        out.box(6.8f, 2.5f, 0f, 0.3f, 5.2f, 12f, "#DDD5C1", layer = DepthLayer.MIDGROUND, role = PartRole.BACKDROP)
        // Green Chalkboard with wooden frame
        out.box(0f, 2.45f, -5.4f, 6.2f, 2.2f, 0.14f, "#21573E", layer = DepthLayer.DISTANT)
        out.box(0f, 1.32f, -5.32f, 6.4f, 0.14f, 0.24f, "#8B5E3C", layer = DepthLayer.DISTANT)
        out.box(0f, 3.58f, -5.36f, 6.4f, 0.14f, 0.18f, "#8B5E3C", layer = DepthLayer.DISTANT)
        // Wall clock above board
        out.box(0f, 4.15f, -5.38f, 0.72f, 0.72f, 0.1f, "#FFFFFF", emissive = 0.2f, layer = DepthLayer.DISTANT, role = PartRole.DETAIL)
        // Bright left windows
        out.box(-6.6f, 2.6f, -2.2f, 0.14f, 2.1f, 2.6f, "#AEE0FF", emissive = 0.55f, layer = DepthLayer.MIDGROUND)
        out.box(-6.6f, 2.6f, 1.8f, 0.14f, 2.1f, 2.6f, "#AEE0FF", emissive = 0.55f, layer = DepthLayer.MIDGROUND)
        // Teacher's Desk
        out.box(-2.8f, 0.45f, -3.5f, 2.2f, 0.9f, 1.0f, "#8B5E3C", layer = DepthLayer.MIDGROUND)
        // Student Desks in neat rows
        for (dx in listOf(-2.4f, 2.4f)) {
            out.box(dx, 0.42f, 2.4f, 1.45f, 0.84f, 0.9f, "#C99663", layer = DepthLayer.FOREGROUND, role = PartRole.DETAIL)
        }
        // Bookshelf on right wall
        out.box(5.8f, 1.4f, -3.6f, 0.8f, 2.8f, 2.4f, "#6E4B32", layer = DepthLayer.MIDGROUND)
    }

    private fun buildBasketballCourt(out: MutableList<BoxPart>) {
        // Outer park surround + vibrant painted basketball court
        out.box(0f, -0.22f, 0f, 36f, 0.44f, 36f, "#3A7248", role = PartRole.GROUND)
        out.box(0f, -0.04f, 0f, 16f, 0.12f, 22f, "#D98A4E", role = PartRole.GROUND) // Court floor
        out.box(0f, 0.03f, 0f, 15.2f, 0.02f, 0.18f, "#FFFFFF", role = PartRole.DETAIL) // Half-court line
        out.box(0f, 0.03f, -7.2f, 4.6f, 0.02f, 4.8f, "#386FA4", role = PartRole.GROUND) // Key paint
        out.box(0f, 0.03f, 0f, 2.6f, 0.02f, 2.6f, "#386FA4", role = PartRole.DETAIL) // Center circle block
        // Back Basketball Hoop & Backboard
        out.box(0f, 2.2f, -10.4f, 0.28f, 4.4f, 0.28f, "#2C3444", layer = DepthLayer.DISTANT)
        out.box(0f, 3.85f, -9.85f, 2.4f, 1.55f, 0.14f, "#F4F7FA", layer = DepthLayer.DISTANT)
        out.box(0f, 3.65f, -9.76f, 0.85f, 0.65f, 0.06f, "#E63946", layer = DepthLayer.DISTANT)
        out.box(0f, 3.35f, -9.35f, 0.72f, 0.10f, 0.72f, "#FF6B35", emissive = 0.2f, layer = DepthLayer.DISTANT)
        // Side Bleachers
        for (tier in 0..2) {
            val bx = -9.2f - tier * 0.65f
            val by = 0.45f + tier * 0.55f
            out.box(bx, by, -2.5f, 0.6f, 0.22f, 9.5f, "#7A879C", layer = DepthLayer.MIDGROUND, role = PartRole.DETAIL)
        }
        // Chain-link perimeter posts & city trees behind court
        for (px in listOf(-7.8f, 0f, 7.8f)) {
            out.box(px, 1.9f, -11.5f, 0.18f, 3.8f, 0.18f, "#4A5568", layer = DepthLayer.BACKGROUND, role = PartRole.DETAIL)
        }
        addTree(out, -8.5f, -12.5f)
        addTree(out, 8.5f, -12.5f)
        addLampPost(out, 8.2f, -3.0f)
        addLampPost(out, -8.2f, 4.0f)
    }

    private fun buildHouseInterior(out: MutableList<BoxPart>) {
        out.box(0f, -0.1f, 0f, 13f, 0.2f, 12f, "#9B7350", role = PartRole.GROUND) // Hardwood floor
        out.box(0f, 0.02f, 0.3f, 5.8f, 0.04f, 4.2f, "#3A86A8", role = PartRole.GROUND) // Cozy rug
        out.box(0f, 2.5f, -5.5f, 13f, 5.2f, 0.3f, "#F2E9DC", layer = DepthLayer.DISTANT, role = PartRole.BACKDROP)
        out.box(-6.3f, 2.5f, 0f, 0.3f, 5.2f, 12f, "#E7DEC8", layer = DepthLayer.MIDGROUND, role = PartRole.BACKDROP)
        out.box(6.3f, 2.5f, 0f, 0.3f, 5.2f, 12f, "#E7DEC8", layer = DepthLayer.MIDGROUND, role = PartRole.BACKDROP)
        // Bright Sofa & Cushions
        out.box(0f, 0.44f, -3.7f, 4.0f, 0.88f, 1.35f, "#E06D53", layer = DepthLayer.MIDGROUND)
        out.box(0f, 1.05f, -4.25f, 4.0f, 0.92f, 0.36f, "#C85A42", layer = DepthLayer.MIDGROUND)
        out.box(-1.85f, 0.72f, -3.7f, 0.36f, 0.65f, 1.38f, "#C85A42", layer = DepthLayer.MIDGROUND)
        out.box(1.85f, 0.72f, -3.7f, 0.36f, 0.65f, 1.38f, "#C85A42", layer = DepthLayer.MIDGROUND)
        // Coffee table
        out.box(0f, 0.32f, -1.7f, 2.1f, 0.14f, 1.0f, "#704E32", layer = DepthLayer.MIDGROUND, role = PartRole.DETAIL)
        // Framed wall painting above sofa
        out.box(0f, 2.85f, -5.32f, 2.4f, 1.4f, 0.12f, "#3D5A80", layer = DepthLayer.DISTANT, role = PartRole.DETAIL)
        out.box(0f, 2.85f, -5.25f, 2.0f, 1.05f, 0.08f, "#FFD166", emissive = 0.2f, layer = DepthLayer.DISTANT, role = PartRole.DETAIL)
        // Sunny Window & Potted Plant
        out.box(-4.0f, 2.65f, -5.3f, 2.2f, 1.8f, 0.14f, "#AEE0FF", emissive = 0.55f, layer = DepthLayer.DISTANT)
        out.box(4.0f, 0.45f, -4.2f, 0.65f, 0.9f, 0.65f, "#C46D4E", layer = DepthLayer.MIDGROUND)
        out.box(4.0f, 1.35f, -4.2f, 1.05f, 1.1f, 1.05f, "#38985B", layer = DepthLayer.MIDGROUND)
    }

    private fun buildMountain(out: MutableList<BoxPart>) {
        // Alpine meadow ground + mountain stream
        out.box(0f, -0.25f, 0f, 38f, 0.5f, 38f, "#4A8C56", role = PartRole.GROUND)
        out.box(0f, -0.03f, 0.2f, 3.8f, 0.08f, 24f, "#B59C7A", role = PartRole.GROUND) // Trail
        out.box(6.2f, -0.02f, -5.0f, 6.2f, 0.1f, 5.2f, "#3BA7E0", emissive = 0.22f, role = PartRole.GROUND) // Lake
        // Terraced Low-Poly Snow-Capped Peaks (Background Layer)
        fun addPeak(px: Float, pz: Float, baseW: Float, height: Float) {
            out.box(px, height * 0.26f, pz, baseW, height * 0.52f, baseW * 0.65f, "#5C6B82", layer = DepthLayer.BACKGROUND, role = PartRole.BACKDROP)
            out.box(px, height * 0.62f, pz, baseW * 0.66f, height * 0.36f, baseW * 0.46f, "#70829C", layer = DepthLayer.BACKGROUND, role = PartRole.BACKDROP)
            out.box(px, height * 0.88f, pz, baseW * 0.34f, height * 0.26f, baseW * 0.28f, "#F2F7FC", emissive = 0.14f, layer = DepthLayer.BACKGROUND, role = PartRole.BACKDROP)
        }
        addPeak(-8.8f, -15.5f, 10.5f, 12.5f)
        addPeak(0.4f, -16.5f, 12.0f, 15.0f)
        addPeak(9.4f, -15.0f, 10.0f, 11.8f)
        // Alpine Log Cabin (Distant)
        out.box(-6.0f, 1.35f, -7.2f, 4.2f, 2.7f, 3.8f, "#7D5236", layer = DepthLayer.DISTANT)
        out.box(-6.0f, 3.0f, -7.2f, 4.8f, 0.65f, 4.4f, "#EBF2F7", layer = DepthLayer.DISTANT)
        out.box(-6.0f, 1.45f, -5.25f, 1.0f, 1.0f, 0.12f, "#FFD97D", emissive = 0.65f, layer = DepthLayer.DISTANT)
        // Alpine Pine Trees
        for ((tx, tz) in listOf(-6.8f to 1.6f, 6.6f to 1.8f, -3.4f to -9.5f, 3.6f to -9.8f, 8.2f to -9.2f)) {
            addPineTree(out, tx, tz)
        }
        // Trail Boulders
        out.box(-3.6f, 0.35f, -2.5f, 1.1f, 0.7f, 0.9f, "#7A8494", layer = DepthLayer.MIDGROUND, role = PartRole.DETAIL)
        out.box(3.4f, 0.28f, 2.2f, 0.9f, 0.56f, 0.8f, "#6C7685", layer = DepthLayer.MIDGROUND, role = PartRole.DETAIL)
    }

    private fun buildCityStreet(out: MutableList<BoxPart>) {
        out.box(0f, -0.15f, 0f, 34f, 0.3f, 34f, "#232730", role = PartRole.GROUND)
        out.box(0f, -0.02f, 0f, 7.6f, 0.08f, 30f, "#1A1E26", role = PartRole.GROUND)
        for (z in -12..10 step 3) {
            out.box(0f, 0.04f, z.toFloat(), 0.22f, 0.02f, 1.5f, "#F2B85B", role = PartRole.DETAIL)
        }
        out.box(-6.8f, 0.06f, 0f, 6f, 0.14f, 30f, "#4A5262", role = PartRole.GROUND)
        out.box(6.8f, 0.06f, 0f, 6f, 0.14f, 30f, "#4A5262", role = PartRole.GROUND)

        val buildings = listOf(
            Triple(-7.5f, -3.5f, 9.5f),
            Triple(-7.5f, -10.5f, 12.5f),
            Triple(7.5f, -3.5f, 10.5f),
            Triple(7.5f, -10.5f, 13.5f),
            Triple(0f, -14.5f, 14.0f)
        )
        buildings.forEachIndexed { idx, (bx, bz, bh) ->
            val col = if (idx % 2 == 0) "#263145" else "#2F384C"
            val layer = if (bz <= -10f) DepthLayer.BACKGROUND else DepthLayer.DISTANT
            out.box(bx, bh / 2f, bz, 5.2f, bh, 5.4f, col, layer = layer, role = PartRole.BACKDROP)
            val neon = if (idx % 2 == 0) "#6485FF" else "#9B78FF"
            val signX = if (bx < 0) bx + 2.68f else if (bx > 0) bx - 2.68f else bx
            val signZ = if (bx == 0f) bz + 2.78f else bz
            if (bx != 0f) {
                out.box(signX, 2.8f, signZ, 0.16f, 0.65f, 3.2f, neon, emissive = 0.85f, layer = layer)
            } else {
                out.box(signX, 4.5f, signZ, 3.8f, 0.8f, 0.18f, "#35C98A", emissive = 0.8f, layer = layer)
            }
            var wy = 4.2f
            while (wy < bh - 1f) {
                if (bx != 0f) {
                    out.box(signX, wy, bz - 1.2f, 0.12f, 0.65f, 0.9f, "#FFE09E", emissive = 0.65f, layer = layer, role = PartRole.DETAIL)
                    out.box(signX, wy, bz + 1.2f, 0.12f, 0.65f, 0.9f, "#B9D6FF", emissive = 0.55f, layer = layer, role = PartRole.DETAIL)
                } else {
                    out.box(-1.2f, wy, signZ, 0.9f, 0.7f, 0.12f, "#FFE09E", emissive = 0.65f, layer = layer, role = PartRole.DETAIL)
                    out.box(1.2f, wy, signZ, 0.9f, 0.7f, 0.12f, "#FFE09E", emissive = 0.65f, layer = layer, role = PartRole.DETAIL)
                }
                wy += 1.7f
            }
        }
        addLampPost(out, -4.3f, 2.2f)
        addLampPost(out, 4.3f, 2.2f)
        addLampPost(out, -4.3f, -6.5f)
        addLampPost(out, 4.3f, -6.5f)
        addCar(out, 2.1f, -5.8f, "#E05A6D")
    }

    private fun buildSchool(out: MutableList<BoxPart>) {
        out.box(0f, -0.2f, 0f, 32f, 0.4f, 32f, "#43754C", role = PartRole.GROUND)
        out.box(0f, -0.02f, 1.5f, 6.5f, 0.08f, 14f, "#A6AEBA", role = PartRole.GROUND)
        out.box(0f, 2.6f, -8.5f, 14f, 5.2f, 5f, "#C46350", layer = DepthLayer.DISTANT, role = PartRole.BACKDROP)
        out.box(0f, 5.45f, -8.5f, 14.6f, 0.5f, 5.5f, "#3B4252", layer = DepthLayer.DISTANT)
        out.box(0f, 3.2f, -5.6f, 4.4f, 0.4f, 1.8f, "#E8ECF2", layer = DepthLayer.DISTANT)
        out.box(-1.8f, 1.6f, -5.0f, 0.4f, 3.2f, 0.4f, "#E8ECF2", layer = DepthLayer.MIDGROUND)
        out.box(1.8f, 1.6f, -5.0f, 0.4f, 3.2f, 0.4f, "#E8ECF2", layer = DepthLayer.MIDGROUND)
        out.box(0f, 1.25f, -5.95f, 2.0f, 2.5f, 0.16f, "#3C4E6C", layer = DepthLayer.DISTANT)
        for (wx in listOf(-4.8f, -2.8f, 2.8f, 4.8f)) {
            out.box(wx, 1.8f, -5.95f, 1.1f, 1.2f, 0.14f, "#A8DCFF", emissive = 0.25f, layer = DepthLayer.DISTANT, role = PartRole.DETAIL)
            out.box(wx, 3.8f, -5.95f, 1.1f, 1.2f, 0.14f, "#A8DCFF", emissive = 0.25f, layer = DepthLayer.DISTANT, role = PartRole.DETAIL)
        }
        out.box(4.6f, 2.6f, -2.5f, 0.14f, 5.2f, 0.14f, "#D4DCE8", layer = DepthLayer.MIDGROUND)
        out.box(5.3f, 4.6f, -2.5f, 1.3f, 0.75f, 0.08f, "#6485FF", layer = DepthLayer.MIDGROUND)
        addTree(out, -6.2f, -2.0f)
        addTree(out, 6.5f, -1.8f)
        addBench(out, -3.5f, 1.8f)
    }

    private fun buildPoliceStation(out: MutableList<BoxPart>) {
        out.box(0f, -0.2f, 0f, 32f, 0.4f, 32f, "#39404D", role = PartRole.GROUND)
        out.box(0f, -0.02f, 0f, 16f, 0.08f, 12f, "#545D6E", role = PartRole.GROUND)
        out.box(0f, 2.7f, -8.5f, 11.5f, 5.4f, 5.2f, "#3A4E73", layer = DepthLayer.DISTANT, role = PartRole.BACKDROP)
        out.box(0f, 5.6f, -8.5f, 12f, 0.45f, 5.6f, "#222E47", layer = DepthLayer.DISTANT)
        out.box(0f, 4.4f, -5.8f, 5.4f, 0.75f, 0.2f, "#6485FF", emissive = 0.65f, layer = DepthLayer.DISTANT)
        out.box(-1.8f, 6.1f, -6.2f, 0.55f, 0.55f, 0.55f, "#3B82F6", emissive = 0.9f, layer = DepthLayer.DISTANT)
        out.box(1.8f, 6.1f, -6.2f, 0.55f, 0.55f, 0.55f, "#F16C78", emissive = 0.9f, layer = DepthLayer.DISTANT)
        out.box(0f, 1.3f, -5.85f, 2.2f, 2.6f, 0.16f, "#A6D4FA", emissive = 0.35f, layer = DepthLayer.DISTANT)
        addCar(out, -4.6f, -2.8f, "#25407A")
        addLampPost(out, 4.4f, -2.2f)
        addLampPost(out, -4.4f, 2.8f)
    }

    private fun buildMansion(out: MutableList<BoxPart>) {
        out.box(0f, -0.2f, 0f, 34f, 0.4f, 34f, "#2F5B3C", role = PartRole.GROUND)
        out.box(0f, -0.01f, 0f, 4.2f, 0.08f, 14f, "#B6A895", role = PartRole.GROUND)
        out.box(0f, 0.04f, -1.0f, 1.9f, 0.04f, 10f, "#A33443", role = PartRole.GROUND)
        out.box(0f, 3.2f, -9.2f, 13.5f, 6.4f, 5.5f, "#DFD3C3", layer = DepthLayer.DISTANT, role = PartRole.BACKDROP)
        out.box(0f, 6.7f, -9.2f, 14.2f, 0.7f, 6.0f, "#3E3845", layer = DepthLayer.DISTANT)
        for (px in listOf(-2.6f, -1.3f, 1.3f, 2.6f)) {
            out.box(px, 2.6f, -6.0f, 0.42f, 5.2f, 0.42f, "#F5EFE6", layer = DepthLayer.MIDGROUND)
        }
        out.box(0f, 5.3f, -6.1f, 6.2f, 0.4f, 1.2f, "#EFE6D8", layer = DepthLayer.MIDGROUND)
        for (wx in listOf(-4.8f, 4.8f)) {
            out.box(wx, 2.2f, -6.4f, 1.4f, 1.8f, 0.14f, "#FFD98E", emissive = 0.55f, layer = DepthLayer.DISTANT)
            out.box(wx, 4.6f, -6.4f, 1.4f, 1.5f, 0.14f, "#FFD98E", emissive = 0.55f, layer = DepthLayer.DISTANT)
        }
        out.box(-3.6f, 0.55f, 1.5f, 1.1f, 1.1f, 8.5f, "#2A6B3F", layer = DepthLayer.MIDGROUND)
        out.box(3.6f, 0.55f, 1.5f, 1.1f, 1.1f, 8.5f, "#2A6B3F", layer = DepthLayer.MIDGROUND)
        addLampPost(out, -2.5f, 3.2f)
        addLampPost(out, 2.5f, 3.2f)
    }

    private fun buildOffice(out: MutableList<BoxPart>) {
        out.box(0f, -0.1f, 0f, 14f, 0.2f, 12f, "#3A4252", role = PartRole.GROUND)
        out.box(0f, 2.4f, -5.8f, 14f, 5.0f, 0.3f, "#252D3D", layer = DepthLayer.DISTANT, role = PartRole.BACKDROP)
        out.box(-6.8f, 2.4f, 0f, 0.3f, 5.0f, 12f, "#2A3345", layer = DepthLayer.MIDGROUND, role = PartRole.BACKDROP)
        out.box(6.8f, 2.4f, 0f, 0.3f, 5.0f, 12f, "#2A3345", layer = DepthLayer.MIDGROUND, role = PartRole.BACKDROP)
        out.box(0f, 2.7f, -5.6f, 8.4f, 2.6f, 0.12f, "#6EA2E0", emissive = 0.42f, layer = DepthLayer.DISTANT)
        out.box(0f, 0.45f, -2.2f, 3.2f, 0.9f, 1.3f, "#6E523C", layer = DepthLayer.MIDGROUND)
        out.box(0f, 1.25f, -2.4f, 1.1f, 0.65f, 0.1f, "#1E293B", layer = DepthLayer.MIDGROUND)
        out.box(0f, 1.25f, -2.33f, 0.98f, 0.54f, 0.04f, "#6485FF", emissive = 0.65f, layer = DepthLayer.MIDGROUND)
        out.box(-5.2f, 1.5f, -4.6f, 2.0f, 3.0f, 0.7f, "#4D3B2C", layer = DepthLayer.DISTANT)
    }

    private fun buildIndoorRoom(out: MutableList<BoxPart>) {
        out.box(0f, -0.1f, 0f, 12f, 0.2f, 11f, "#6D5440", role = PartRole.GROUND)
        out.box(0f, 0.02f, 0.2f, 5.2f, 0.04f, 3.8f, "#4B5D85", role = PartRole.GROUND)
        out.box(0f, 2.3f, -5.2f, 12f, 4.8f, 0.3f, "#323A4C", layer = DepthLayer.DISTANT, role = PartRole.BACKDROP)
        out.box(-5.8f, 2.3f, 0f, 0.3f, 4.8f, 11f, "#2C3344", layer = DepthLayer.MIDGROUND, role = PartRole.BACKDROP)
        out.box(5.8f, 2.3f, 0f, 0.3f, 4.8f, 11f, "#2C3344", layer = DepthLayer.MIDGROUND, role = PartRole.BACKDROP)
        out.box(0f, 0.42f, -3.5f, 3.6f, 0.84f, 1.25f, "#5C4B7D", layer = DepthLayer.MIDGROUND)
        out.box(0f, 1.0f, -4.0f, 3.6f, 0.9f, 0.35f, "#4E3E6D", layer = DepthLayer.MIDGROUND)
        out.box(-3.6f, 2.6f, -5.0f, 2.1f, 1.6f, 0.12f, "#FFDF9A", emissive = 0.5f, layer = DepthLayer.DISTANT)
        out.box(3.4f, 0.9f, -3.6f, 0.16f, 1.8f, 0.16f, "#2B2F3A", layer = DepthLayer.MIDGROUND)
        out.box(3.4f, 1.95f, -3.6f, 0.65f, 0.55f, 0.65f, "#FFE4A3", emissive = 0.7f, layer = DepthLayer.MIDGROUND)
    }

    private fun buildShop(out: MutableList<BoxPart>) {
        out.box(0f, -0.1f, 0f, 13f, 0.2f, 12f, "#4F5769", role = PartRole.GROUND)
        out.box(0f, 2.4f, -5.6f, 13f, 5.0f, 0.3f, "#2E374A", layer = DepthLayer.DISTANT, role = PartRole.BACKDROP)
        out.box(-6.3f, 2.4f, 0f, 0.3f, 5.0f, 12f, "#2B3345", layer = DepthLayer.MIDGROUND, role = PartRole.BACKDROP)
        out.box(6.3f, 2.4f, 0f, 0.3f, 5.0f, 12f, "#2B3345", layer = DepthLayer.MIDGROUND, role = PartRole.BACKDROP)
        out.box(0f, 0.55f, -3.2f, 4.4f, 1.1f, 1.1f, "#8E6342", layer = DepthLayer.MIDGROUND)
        val colors = listOf("#F16C78", "#35C98A", "#6485FF", "#F2B85B")
        for (i in 0..3) {
            val sx = -4.2f + i * 2.8f
            out.box(sx, 1.6f, -5.0f, 2.0f, 2.8f, 0.65f, "#3E4A61", layer = DepthLayer.DISTANT)
            out.box(sx, 2.3f, -4.75f, 1.2f, 0.5f, 0.35f, colors[i], layer = DepthLayer.DISTANT)
        }
    }

    private fun buildPark(out: MutableList<BoxPart>) {
        out.box(0f, -0.2f, 0f, 34f, 0.4f, 34f, "#428A54", role = PartRole.GROUND)
        out.box(0f, -0.02f, 0f, 3.6f, 0.08f, 24f, "#C4B195", role = PartRole.GROUND)
        out.box(5.6f, -0.01f, -4.5f, 5.5f, 0.1f, 4.5f, "#3CA2DC", emissive = 0.18f, role = PartRole.GROUND)
        out.box(-5.2f, 0.18f, -5.5f, 3.6f, 0.36f, 3.6f, "#A68A6E", layer = DepthLayer.DISTANT)
        out.box(-5.2f, 2.9f, -5.5f, 4.0f, 0.45f, 4.0f, "#7C4D3A", layer = DepthLayer.DISTANT)
        for ((dx, dz) in listOf(-1.5f to -1.5f, 1.5f to -1.5f, -1.5f to 1.5f, 1.5f to 1.5f)) {
            out.box(-5.2f + dx, 1.5f, -5.5f + dz, 0.25f, 2.6f, 0.25f, "#D9CBB8", layer = DepthLayer.DISTANT)
        }
        for ((tx, tz) in listOf(-6.2f to 1.8f, 6.2f to 1.5f, -3.0f to -10.0f, 3.2f to -10.5f)) {
            addTree(out, tx, tz)
        }
        addBench(out, -2.5f, -1.2f)
        addLampPost(out, 2.4f, -1.5f)
        // Perimeter low-poly hedges so the park never ends in an empty void
        out.box(-10.5f, 0.55f, -6.5f, 1.4f, 1.1f, 14.0f, "#2B6A3E", layer = DepthLayer.DISTANT, role = PartRole.STRUCTURE)
        out.box(10.5f, 0.55f, -6.5f, 1.4f, 1.1f, 14.0f, "#2B6A3E", layer = DepthLayer.DISTANT, role = PartRole.STRUCTURE)
        out.box(0f, 0.55f, -13.2f, 22.0f, 1.1f, 1.3f, "#255D36", layer = DepthLayer.BACKGROUND, role = PartRole.STRUCTURE)
        // Rolling distant hills on horizon
        out.box(-9.0f, 2.4f, -16.5f, 14.0f, 4.8f, 5.5f, "#3A7D4F", layer = DepthLayer.BACKGROUND, role = PartRole.BACKDROP)
        out.box(9.5f, 3.0f, -17.0f, 15.0f, 6.0f, 5.5f, "#336E45", layer = DepthLayer.BACKGROUND, role = PartRole.BACKDROP)
        // Decorative grass tufts
        for ((gx, gz) in listOf(-4.2f to 2.2f, 3.8f to 2.6f, -3.5f to -4.2f, 1.8f to -7.5f)) {
            out.box(gx, 0.14f, gz, 0.55f, 0.28f, 0.55f, "#54A85B", role = PartRole.DETAIL)
        }
    }

    private fun buildEmptyStage(out: MutableList<BoxPart>) {
        out.box(0f, -0.15f, 0f, 24f, 0.3f, 24f, "#1C2230", role = PartRole.GROUND)
    }

    private fun buildTrainStation(out: MutableList<BoxPart>) {
        out.box(0f, -0.2f, 0f, 34f, 0.4f, 28f, "#4B5260", role = PartRole.GROUND)
        out.box(0f, 0.02f, -3.5f, 34f, 0.08f, 3.6f, "#2A2E38", role = PartRole.GROUND)
        out.box(0f, 0.07f, -2.8f, 34f, 0.08f, 0.16f, "#9CA3AF", role = PartRole.DETAIL)
        out.box(0f, 0.07f, -4.2f, 34f, 0.08f, 0.16f, "#9CA3AF", role = PartRole.DETAIL)
        out.box(0f, 0.04f, -1.3f, 30f, 0.04f, 0.42f, "#F5B841", role = PartRole.DETAIL)
        // Platform shelter
        out.box(0f, 3.8f, -6.8f, 18f, 0.36f, 5.2f, "#2D4263", layer = DepthLayer.DISTANT, role = PartRole.BACKDROP)
        for (px in listOf(-7f, -2.5f, 2.5f, 7f)) {
            out.box(px, 1.9f, -6.2f, 0.32f, 3.8f, 0.32f, "#3A475A", layer = DepthLayer.DISTANT)
        }
        // Train cars in background
        out.box(-5.5f, 1.45f, -4.2f, 8.2f, 2.4f, 2.4f, "#3B82C4", layer = DepthLayer.MIDGROUND)
        out.box(3.4f, 1.45f, -4.2f, 8.2f, 2.4f, 2.4f, "#3B82C4", layer = DepthLayer.MIDGROUND)
        for (wx in listOf(-8f, -5.5f, -3f, 1f, 3.5f, 6f)) {
            out.box(wx, 1.75f, -2.96f, 1.5f, 0.9f, 0.08f, "#FFF3C4", emissive = 0.5f, layer = DepthLayer.MIDGROUND, role = PartRole.DETAIL)
        }
        out.box(0f, 3.2f, -8.8f, 4.6f, 0.9f, 0.18f, "#F59E0B", emissive = 0.65f, layer = DepthLayer.DISTANT)
        addBench(out, -4.5f, 1.5f)
        addBench(out, 4.5f, 1.5f)
        addLampPost(out, -7.2f, 1.8f)
        addLampPost(out, 7.2f, 1.8f)
    }

    private fun buildBusyBazaar(out: MutableList<BoxPart>) {
        out.box(0f, -0.2f, 0f, 34f, 0.4f, 34f, "#8C6F54", role = PartRole.GROUND)
        out.box(0f, -0.04f, 0f, 9f, 0.08f, 26f, "#B08F6A", role = PartRole.GROUND)
        val stallColors = listOf("#E63946", "#F4A261", "#2A9D8F", "#9B5DE5", "#E9C46A")
        for (i in -2..2) {
            val sx = i * 4.2f
            val col = stallColors[(i + 2) % stallColors.size]
            out.box(sx, 0.55f, -4.8f, 3.1f, 1.1f, 1.4f, "#7A5230", layer = DepthLayer.MIDGROUND)
            out.box(sx, 2.55f, -4.8f, 3.4f, 0.25f, 2.2f, col, layer = DepthLayer.MIDGROUND)
            out.box(sx - 1.35f, 1.3f, -5.2f, 0.18f, 2.6f, 0.18f, "#4F341E", layer = DepthLayer.MIDGROUND)
            out.box(sx + 1.35f, 1.3f, -5.2f, 0.18f, 2.6f, 0.18f, "#4F341E", layer = DepthLayer.MIDGROUND)
            out.box(sx, 1.28f, -4.6f, 2.2f, 0.35f, 0.8f, if (i % 2 == 0) "#FFB703" else "#52B788", layer = DepthLayer.MIDGROUND, role = PartRole.DETAIL)
        }
        out.box(0f, 3.8f, -10.5f, 22f, 7.6f, 4.0f, "#C98D63", layer = DepthLayer.BACKGROUND, role = PartRole.BACKDROP)
        out.box(0f, 4.6f, -3.5f, 18f, 0.12f, 0.12f, "#FFD166", emissive = 0.7f, layer = DepthLayer.MIDGROUND, role = PartRole.DETAIL)
        addLampPost(out, -5.2f, 1.8f)
        addLampPost(out, 5.2f, 1.8f)
    }

    private fun buildHospitalWard(out: MutableList<BoxPart>) {
        out.box(0f, -0.1f, 0f, 14f, 0.2f, 12f, "#DCE7EE", role = PartRole.GROUND)
        out.box(0f, 2.5f, -5.6f, 14f, 5.2f, 0.3f, "#EEF5F9", layer = DepthLayer.DISTANT, role = PartRole.BACKDROP)
        out.box(-6.8f, 2.5f, 0f, 0.3f, 5.2f, 12f, "#E2EEF4", layer = DepthLayer.MIDGROUND, role = PartRole.BACKDROP)
        out.box(6.8f, 2.5f, 0f, 0.3f, 5.2f, 12f, "#E2EEF4", layer = DepthLayer.MIDGROUND, role = PartRole.BACKDROP)
        // Medical red cross emblem
        out.box(0f, 3.4f, -5.4f, 0.38f, 1.3f, 0.12f, "#E63946", layer = DepthLayer.DISTANT)
        out.box(0f, 3.4f, -5.4f, 1.3f, 0.38f, 0.12f, "#E63946", layer = DepthLayer.DISTANT)
        // Hospital bed
        out.box(-3.2f, 0.42f, -3.6f, 2.8f, 0.55f, 1.4f, "#FFFFFF", layer = DepthLayer.MIDGROUND)
        out.box(-4.4f, 0.85f, -3.6f, 0.22f, 1.1f, 1.4f, "#94A3B8", layer = DepthLayer.MIDGROUND)
        out.box(-2.4f, 0.72f, -3.6f, 1.4f, 0.12f, 1.38f, "#48A9A6", layer = DepthLayer.MIDGROUND)
        // Heart monitor stand
        out.box(3.4f, 1.0f, -4.0f, 0.2f, 2.0f, 0.2f, "#64748B", layer = DepthLayer.MIDGROUND)
        out.box(3.4f, 1.8f, -3.9f, 1.1f, 0.85f, 0.25f, "#1E293B", layer = DepthLayer.MIDGROUND)
        out.box(3.4f, 1.8f, -3.76f, 0.9f, 0.62f, 0.04f, "#10B981", emissive = 0.75f, layer = DepthLayer.MIDGROUND)
    }

    private fun buildCourtroom(out: MutableList<BoxPart>) {
        out.box(0f, -0.1f, 0f, 15f, 0.2f, 13f, "#6E4D37", role = PartRole.GROUND)
        out.box(0f, 2.8f, -6.0f, 15f, 5.8f, 0.3f, "#4A3222", layer = DepthLayer.DISTANT, role = PartRole.BACKDROP)
        out.box(-7.2f, 2.8f, 0f, 0.3f, 5.8f, 13f, "#593C2A", layer = DepthLayer.MIDGROUND, role = PartRole.BACKDROP)
        out.box(7.2f, 2.8f, 0f, 0.3f, 5.8f, 13f, "#593C2A", layer = DepthLayer.MIDGROUND, role = PartRole.BACKDROP)
        // Judge's elevated bench
        out.box(0f, 0.9f, -4.2f, 5.6f, 1.8f, 1.8f, "#3B2618", layer = DepthLayer.MIDGROUND)
        out.box(0f, 1.85f, -4.2f, 5.9f, 0.16f, 2.0f, "#7A4E31", layer = DepthLayer.MIDGROUND)
        // Emblem plaque
        out.box(0f, 3.6f, -5.8f, 1.8f, 1.2f, 0.12f, "#D4AF37", emissive = 0.25f, layer = DepthLayer.DISTANT)
        // Counsel tables
        out.box(-3.6f, 0.45f, -1.0f, 2.4f, 0.9f, 1.1f, "#5E3D28", layer = DepthLayer.MIDGROUND)
        out.box(3.6f, 0.45f, -1.0f, 2.4f, 0.9f, 1.1f, "#5E3D28", layer = DepthLayer.MIDGROUND)
    }

    private fun buildBankVault(out: MutableList<BoxPart>) {
        out.box(0f, -0.1f, 0f, 14f, 0.2f, 12f, "#334155", role = PartRole.GROUND)
        out.box(0f, 2.7f, -5.6f, 14f, 5.6f, 0.4f, "#1E293B", layer = DepthLayer.DISTANT, role = PartRole.BACKDROP)
        out.box(-6.8f, 2.7f, 0f, 0.4f, 5.6f, 12f, "#273549", layer = DepthLayer.MIDGROUND, role = PartRole.BACKDROP)
        out.box(6.8f, 2.7f, 0f, 0.4f, 5.6f, 12f, "#273549", layer = DepthLayer.MIDGROUND, role = PartRole.BACKDROP)
        // Circular-inspired heavy vault door
        out.box(0f, 2.4f, -5.2f, 3.8f, 3.8f, 0.45f, "#64748B", layer = DepthLayer.DISTANT)
        out.box(0f, 2.4f, -4.92f, 2.8f, 2.8f, 0.22f, "#94A3B8", layer = DepthLayer.DISTANT)
        out.box(0f, 2.4f, -4.72f, 1.2f, 0.22f, 0.14f, "#D97706", emissive = 0.35f, layer = DepthLayer.DISTANT)
        out.box(0f, 2.4f, -4.72f, 0.22f, 1.2f, 0.14f, "#D97706", emissive = 0.35f, layer = DepthLayer.DISTANT)
        // Gold bar stacks
        for (gx in listOf(-4.0f, 4.0f)) {
            out.box(gx, 0.35f, -3.5f, 1.8f, 0.7f, 1.2f, "#F59E0B", emissive = 0.3f, layer = DepthLayer.MIDGROUND)
            out.box(gx, 0.85f, -3.5f, 1.2f, 0.32f, 0.8f, "#FCD34D", emissive = 0.4f, layer = DepthLayer.MIDGROUND)
        }
    }

    private fun buildShoppingMall(out: MutableList<BoxPart>) {
        out.box(0f, -0.1f, 0f, 18f, 0.2f, 16f, "#E5E7EB", role = PartRole.GROUND)
        out.box(0f, 0.02f, -2.5f, 6f, 0.04f, 12f, "#CBD5E1", role = PartRole.GROUND)
        out.box(0f, 3.2f, -7.2f, 18f, 6.6f, 0.4f, "#F3F4F6", layer = DepthLayer.DISTANT, role = PartRole.BACKDROP)
        // Upper balcony rail
        out.box(0f, 3.4f, -6.5f, 16f, 0.18f, 1.1f, "#94A3B8", layer = DepthLayer.DISTANT)
        out.box(0f, 3.9f, -6.0f, 16f, 0.8f, 0.08f, "#7DD3FC", emissive = 0.3f, layer = DepthLayer.DISTANT)
        // Colorful storefronts
        val stores = listOf("#F43F5E", "#3B82F6", "#10B981", "#F59E0B")
        stores.forEachIndexed { idx, col ->
            val sx = -5.6f + idx * 3.7f
            out.box(sx, 1.4f, -6.8f, 2.8f, 2.4f, 0.3f, col, emissive = 0.28f, layer = DepthLayer.DISTANT)
            out.box(sx, 2.8f, -6.6f, 3.0f, 0.45f, 0.4f, "#1E293B", layer = DepthLayer.DISTANT)
        }
        // Central planter & kiosk
        out.box(0f, 0.35f, -3.5f, 2.4f, 0.7f, 2.4f, "#64748B", layer = DepthLayer.MIDGROUND)
        out.box(0f, 1.1f, -3.5f, 1.6f, 1.2f, 1.6f, "#22C55E", layer = DepthLayer.MIDGROUND)
    }

    private fun buildCafeBakery(out: MutableList<BoxPart>) {
        out.box(0f, -0.1f, 0f, 13f, 0.2f, 12f, "#7C563C", role = PartRole.GROUND)
        out.box(0f, 2.5f, -5.6f, 13f, 5.2f, 0.3f, "#3F2E26", layer = DepthLayer.DISTANT, role = PartRole.BACKDROP)
        out.box(-6.3f, 2.5f, 0f, 0.3f, 5.2f, 12f, "#5C3D2E", layer = DepthLayer.MIDGROUND, role = PartRole.BACKDROP)
        out.box(6.3f, 2.5f, 0f, 0.3f, 5.2f, 12f, "#5C3D2E", layer = DepthLayer.MIDGROUND, role = PartRole.BACKDROP)
        // Menu board
        out.box(0f, 3.2f, -5.4f, 5.0f, 1.5f, 0.12f, "#1F2937", layer = DepthLayer.DISTANT)
        // Espresso counter
        out.box(0f, 0.55f, -3.8f, 6.4f, 1.1f, 1.3f, "#A47148", layer = DepthLayer.MIDGROUND)
        out.box(2.0f, 1.35f, -3.8f, 1.4f, 0.6f, 0.9f, "#9CA3AF", layer = DepthLayer.MIDGROUND)
        // Warm pendant lamps
        for (lx in listOf(-2.5f, 0f, 2.5f)) {
            out.box(lx, 3.8f, -2.5f, 0.45f, 0.45f, 0.45f, "#FFD166", emissive = 0.85f, layer = DepthLayer.MIDGROUND)
        }
        // Round cafe tables
        for (tx in listOf(-3.6f, 3.6f)) {
            out.box(tx, 0.72f, 1.2f, 1.3f, 0.12f, 1.3f, "#D4A373", layer = DepthLayer.MIDGROUND)
            out.box(tx, 0.36f, 1.2f, 0.22f, 0.72f, 0.22f, "#262B36", layer = DepthLayer.MIDGROUND)
        }
    }

    private fun buildTvNewsStudio(out: MutableList<BoxPart>) {
        out.box(0f, -0.1f, 0f, 15f, 0.2f, 13f, "#111827", role = PartRole.GROUND)
        out.box(0f, 0.02f, -1.5f, 8.2f, 0.12f, 5.2f, "#1E293B", role = PartRole.GROUND)
        out.box(0f, 2.6f, -6.0f, 15f, 5.4f, 0.3f, "#0F172A", layer = DepthLayer.DISTANT, role = PartRole.BACKDROP)
        // Curved-feel LED news wall
        out.box(0f, 2.7f, -5.7f, 9.6f, 3.1f, 0.18f, "#1D4ED8", emissive = 0.65f, layer = DepthLayer.DISTANT)
        out.box(0f, 2.7f, -5.58f, 8.8f, 2.4f, 0.08f, "#38BDF8", emissive = 0.5f, layer = DepthLayer.DISTANT)
        // Anchor desk
        out.box(0f, 0.58f, -1.8f, 4.4f, 1.16f, 1.2f, "#1E3A8A", layer = DepthLayer.MIDGROUND)
        out.box(0f, 1.18f, -1.8f, 4.6f, 0.12f, 1.35f, "#E2E8F0", emissive = 0.2f, layer = DepthLayer.MIDGROUND)
        // Studio neon trim
        out.box(-5.2f, 2.6f, -5.6f, 0.18f, 4.4f, 0.18f, "#EF4444", emissive = 0.9f, layer = DepthLayer.DISTANT)
        out.box(5.2f, 2.6f, -5.6f, 0.18f, 4.4f, 0.18f, "#EF4444", emissive = 0.9f, layer = DepthLayer.DISTANT)
    }

    private fun buildScienceLab(out: MutableList<BoxPart>) {
        out.box(0f, -0.1f, 0f, 14f, 0.2f, 12f, "#1E293B", role = PartRole.GROUND)
        out.box(0f, 2.6f, -5.6f, 14f, 5.4f, 0.3f, "#0F172A", layer = DepthLayer.DISTANT, role = PartRole.BACKDROP)
        out.box(-6.8f, 2.6f, 0f, 0.3f, 5.4f, 12f, "#172033", layer = DepthLayer.MIDGROUND, role = PartRole.BACKDROP)
        out.box(6.8f, 2.6f, 0f, 0.3f, 5.4f, 12f, "#172033", layer = DepthLayer.MIDGROUND, role = PartRole.BACKDROP)
        // Lab benches
        out.box(0f, 0.5f, -3.5f, 6.2f, 1.0f, 1.2f, "#334155", layer = DepthLayer.MIDGROUND)
        // Glowing specimen flasks & screens
        out.box(-1.6f, 1.35f, -3.5f, 0.5f, 0.7f, 0.5f, "#10B981", emissive = 0.85f, layer = DepthLayer.MIDGROUND)
        out.box(0f, 1.45f, -3.5f, 0.6f, 0.9f, 0.6f, "#38BDF8", emissive = 0.85f, layer = DepthLayer.MIDGROUND)
        out.box(1.6f, 1.3f, -3.5f, 0.5f, 0.6f, 0.5f, "#A855F7", emissive = 0.85f, layer = DepthLayer.MIDGROUND)
        out.box(0f, 3.0f, -5.4f, 5.4f, 2.0f, 0.14f, "#0EA5E9", emissive = 0.55f, layer = DepthLayer.DISTANT)
    }

    private fun buildLibrary(out: MutableList<BoxPart>) {
        out.box(0f, -0.1f, 0f, 14f, 0.2f, 12f, "#6B4423", role = PartRole.GROUND)
        out.box(0f, 0.02f, 0.2f, 5.4f, 0.04f, 3.8f, "#8B2635", role = PartRole.GROUND)
        out.box(0f, 2.9f, -5.6f, 14f, 6.0f, 0.3f, "#3D2618", layer = DepthLayer.DISTANT, role = PartRole.BACKDROP)
        val bookColors = listOf("#C1121F", "#219EBC", "#588157", "#FFB703", "#6D597A")
        for (i in -2..2) {
            val bx = i * 2.4f
            out.box(bx, 2.2f, -5.1f, 2.0f, 4.4f, 0.7f, "#5C3A21", layer = DepthLayer.DISTANT)
            for (row in 0..3) {
                out.box(bx, 0.9f + row * 0.95f, -4.72f, 1.7f, 0.42f, 0.18f, bookColors[(i + row + 6) % bookColors.size], layer = DepthLayer.DISTANT, role = PartRole.DETAIL)
            }
        }
        out.box(0f, 0.42f, -1.6f, 3.2f, 0.84f, 1.2f, "#4A2E1B", layer = DepthLayer.MIDGROUND)
        out.box(0f, 1.0f, -1.6f, 0.45f, 0.4f, 0.45f, "#10B981", emissive = 0.65f, layer = DepthLayer.MIDGROUND)
    }

    private fun buildCozyBedroom(out: MutableList<BoxPart>) {
        out.box(0f, -0.1f, 0f, 12f, 0.2f, 11f, "#A67C52", role = PartRole.GROUND)
        out.box(0f, 0.02f, 0.2f, 4.8f, 0.04f, 3.4f, "#E9C46A", role = PartRole.GROUND)
        out.box(0f, 2.4f, -5.2f, 12f, 5.0f, 0.3f, "#463F57", layer = DepthLayer.DISTANT, role = PartRole.BACKDROP)
        out.box(-5.8f, 2.4f, 0f, 0.3f, 5.0f, 11f, "#3D364D", layer = DepthLayer.MIDGROUND, role = PartRole.BACKDROP)
        out.box(5.8f, 2.4f, 0f, 0.3f, 5.0f, 11f, "#3D364D", layer = DepthLayer.MIDGROUND, role = PartRole.BACKDROP)
        // Bed
        out.box(-2.4f, 0.45f, -3.5f, 3.2f, 0.7f, 2.4f, "#FFFFFF", layer = DepthLayer.MIDGROUND)
        out.box(-2.4f, 0.56f, -3.1f, 3.25f, 0.48f, 1.7f, "#6C63FF", layer = DepthLayer.MIDGROUND)
        out.box(-2.4f, 1.05f, -4.75f, 3.3f, 1.2f, 0.24f, "#5C3D2E", layer = DepthLayer.MIDGROUND)
        // Nightstand & lamp
        out.box(0.4f, 0.36f, -4.2f, 0.9f, 0.72f, 0.9f, "#7F5539", layer = DepthLayer.MIDGROUND)
        out.box(0.4f, 0.95f, -4.2f, 0.48f, 0.45f, 0.48f, "#FFE08A", emissive = 0.85f, layer = DepthLayer.MIDGROUND)
        // Night window
        out.box(3.4f, 2.5f, -5.0f, 2.2f, 1.8f, 0.14f, "#1D3557", emissive = 0.4f, layer = DepthLayer.DISTANT)
    }

    private fun buildModernKitchen(out: MutableList<BoxPart>) {
        out.box(0f, -0.1f, 0f, 13f, 0.2f, 12f, "#E2E8F0", role = PartRole.GROUND)
        out.box(0f, 2.5f, -5.6f, 13f, 5.2f, 0.3f, "#F8FAFC", layer = DepthLayer.DISTANT, role = PartRole.BACKDROP)
        out.box(-6.3f, 2.5f, 0f, 0.3f, 5.2f, 12f, "#F1F5F9", layer = DepthLayer.MIDGROUND, role = PartRole.BACKDROP)
        out.box(6.3f, 2.5f, 0f, 0.3f, 5.2f, 12f, "#F1F5F9", layer = DepthLayer.MIDGROUND, role = PartRole.BACKDROP)
        // Counters & upper cabinets
        out.box(0f, 0.5f, -4.6f, 8.8f, 1.0f, 1.4f, "#334155", layer = DepthLayer.DISTANT)
        out.box(0f, 1.04f, -4.6f, 9.0f, 0.12f, 1.5f, "#FFFFFF", layer = DepthLayer.DISTANT)
        out.box(0f, 3.2f, -5.0f, 8.8f, 1.2f, 0.9f, "#475569", layer = DepthLayer.DISTANT)
        // Fridge
        out.box(-5.2f, 1.4f, -4.5f, 1.5f, 2.8f, 1.3f, "#CBD5E1", layer = DepthLayer.DISTANT)
        // Kitchen island
        out.box(0f, 0.48f, -1.6f, 3.8f, 0.96f, 1.5f, "#0EA5E9", layer = DepthLayer.MIDGROUND)
        out.box(0f, 1.0f, -1.6f, 4.1f, 0.12f, 1.7f, "#F8FAFC", layer = DepthLayer.MIDGROUND)
    }

    private fun buildParkFountain(out: MutableList<BoxPart>) {
        out.box(0f, -0.2f, 0f, 34f, 0.4f, 34f, "#459154", role = PartRole.GROUND)
        out.box(0f, -0.04f, 0f, 10f, 0.12f, 10f, "#C9C0B1", role = PartRole.GROUND)
        // Grand multi-tier fountain
        out.box(0f, 0.35f, -3.5f, 4.6f, 0.7f, 4.6f, "#A3AAB8", layer = DepthLayer.MIDGROUND)
        out.box(0f, 0.56f, -3.5f, 3.8f, 0.32f, 3.8f, "#38BDF8", emissive = 0.35f, layer = DepthLayer.MIDGROUND)
        out.box(0f, 1.35f, -3.5f, 0.9f, 1.6f, 0.9f, "#BCC3CF", layer = DepthLayer.MIDGROUND)
        out.box(0f, 2.2f, -3.5f, 2.0f, 0.28f, 2.0f, "#A3AAB8", layer = DepthLayer.MIDGROUND)
        out.box(0f, 2.5f, -3.5f, 0.65f, 0.6f, 0.65f, "#7DD3FC", emissive = 0.45f, layer = DepthLayer.MIDGROUND)
        for ((tx, tz) in listOf(-6.8f to 2.0f, 6.8f to 2.0f, -6.8f to -7.8f, 6.8f to -7.8f)) {
            addTree(out, tx, tz)
        }
        addBench(out, -3.6f, 1.6f)
        addBench(out, 3.6f, 1.6f)
        addLampPost(out, -4.6f, -3.5f)
        addLampPost(out, 4.6f, -3.5f)
    }

    private fun buildForestCampfire(out: MutableList<BoxPart>) {
        out.box(0f, -0.25f, 0f, 36f, 0.5f, 36f, "#264D34", role = PartRole.GROUND)
        out.box(0f, -0.02f, -1.8f, 6.0f, 0.08f, 6.0f, "#6E5840", role = PartRole.GROUND)
        // Campfire pit & glowing flames
        out.box(0f, 0.22f, -1.8f, 1.4f, 0.32f, 1.4f, "#5C6370", layer = DepthLayer.MIDGROUND)
        out.box(0f, 0.55f, -1.8f, 0.72f, 0.85f, 0.72f, "#F97316", emissive = 0.95f, layer = DepthLayer.MIDGROUND)
        out.box(0f, 0.95f, -1.8f, 0.42f, 0.65f, 0.42f, "#FDE047", emissive = 1.0f, layer = DepthLayer.MIDGROUND)
        // Log seats
        out.box(-2.2f, 0.28f, -1.8f, 0.65f, 0.56f, 2.2f, "#6B4423", layer = DepthLayer.MIDGROUND)
        out.box(2.2f, 0.28f, -1.8f, 0.65f, 0.56f, 2.2f, "#6B4423", layer = DepthLayer.MIDGROUND)
        // Tent
        out.box(-4.6f, 0.9f, -6.2f, 3.0f, 1.8f, 2.8f, "#E07A5F", layer = DepthLayer.DISTANT)
        out.box(-4.6f, 1.9f, -6.2f, 1.9f, 0.9f, 2.9f, "#F2CC8F", layer = DepthLayer.DISTANT)
        for ((tx, tz) in listOf(-7.5f to -2.0f, 7.5f to -2.2f, -5.8f to -10.5f, 0f to -11.5f, 5.8f to -10.2f, 3.2f to 2.2f)) {
            addPineTree(out, tx, tz)
        }
    }

    private fun buildMountainWaterfall(out: MutableList<BoxPart>) {
        out.box(0f, -0.25f, 0f, 38f, 0.5f, 38f, "#3B7A4B", role = PartRole.GROUND)
        out.box(0f, -0.02f, -3.5f, 9.0f, 0.12f, 7.0f, "#0EA5E9", emissive = 0.25f, role = PartRole.GROUND)
        // Cliff wall
        out.box(-6.8f, 4.5f, -12.5f, 8.5f, 9.0f, 6.0f, "#64748B", layer = DepthLayer.BACKGROUND, role = PartRole.BACKDROP)
        out.box(6.8f, 4.8f, -12.5f, 8.5f, 9.6f, 6.0f, "#5C6B82", layer = DepthLayer.BACKGROUND, role = PartRole.BACKDROP)
        out.box(0f, 4.2f, -13.2f, 6.5f, 8.4f, 5.0f, "#70829C", layer = DepthLayer.BACKGROUND, role = PartRole.BACKDROP)
        // Cascading waterfall ribbon
        out.box(0f, 4.2f, -10.5f, 3.2f, 8.4f, 0.4f, "#7DD3FC", emissive = 0.55f, layer = DepthLayer.BACKGROUND)
        out.box(0f, 0.28f, -9.8f, 4.2f, 0.55f, 1.4f, "#E0F2FE", emissive = 0.4f, layer = DepthLayer.DISTANT)
        addPineTree(out, -7.2f, 1.2f)
        addPineTree(out, 7.2f, 1.4f)
    }

    private fun buildBeachPier(out: MutableList<BoxPart>) {
        out.box(0f, -0.25f, 0f, 40f, 0.5f, 40f, "#0284C7", emissive = 0.15f, role = PartRole.GROUND)
        out.box(0f, -0.06f, 6.5f, 38f, 0.3f, 14f, "#F4D58D", role = PartRole.GROUND)
        // Wooden pier stretching over water
        out.box(0f, 0.28f, -4.5f, 5.0f, 0.22f, 14f, "#8D5B34", layer = DepthLayer.MIDGROUND)
        for (pz in listOf(-9f, -5f, -1f, 3f)) {
            out.box(-2.1f, -0.2f, pz, 0.3f, 1.1f, 0.3f, "#5C3A21", layer = DepthLayer.MIDGROUND)
            out.box(2.1f, -0.2f, pz, 0.3f, 1.1f, 0.3f, "#5C3A21", layer = DepthLayer.MIDGROUND)
        }
        // Beach umbrella & surfboard
        out.box(-6.0f, 1.2f, 2.5f, 0.16f, 2.4f, 0.16f, "#E2E8F0", layer = DepthLayer.MIDGROUND)
        out.box(-6.0f, 2.4f, 2.5f, 3.0f, 0.32f, 3.0f, "#EF4444", layer = DepthLayer.MIDGROUND)
        addLampPost(out, 2.2f, -4.5f)
    }

    private fun buildDesertRuins(out: MutableList<BoxPart>) {
        out.box(0f, -0.25f, 0f, 38f, 0.5f, 38f, "#D4A373", role = PartRole.GROUND)
        // Dunes
        out.box(-10.0f, 1.5f, -14.0f, 16.0f, 3.0f, 6.0f, "#C68B59", layer = DepthLayer.BACKGROUND, role = PartRole.BACKDROP)
        out.box(9.5f, 2.2f, -15.0f, 15.0f, 4.4f, 6.0f, "#B57B4C", layer = DepthLayer.BACKGROUND, role = PartRole.BACKDROP)
        // Ancient sandstone columns & arch
        for (cx in listOf(-4.2f, -1.8f, 1.8f, 4.2f)) {
            val h = if (cx == -1.8f || cx == 1.8f) 4.8f else 3.2f
            out.box(cx, h / 2f, -6.5f, 0.85f, h, 0.85f, "#E6CCB2", layer = DepthLayer.DISTANT)
        }
        out.box(0f, 5.0f, -6.5f, 5.2f, 0.72f, 1.1f, "#DDB892", layer = DepthLayer.DISTANT)
        // Ruined blocks
        out.box(4.8f, 0.4f, -1.8f, 1.2f, 0.8f, 1.0f, "#B08968", layer = DepthLayer.MIDGROUND)
        out.box(-5.2f, 0.35f, -2.2f, 1.0f, 0.7f, 1.1f, "#C89F7A", layer = DepthLayer.MIDGROUND)
    }

    private fun buildVillageFarm(out: MutableList<BoxPart>) {
        out.box(0f, -0.25f, 0f, 38f, 0.5f, 38f, "#5FA052", role = PartRole.GROUND)
        // Tilled crop rows
        for (rz in listOf(-1.2f, 0.6f, 2.4f)) {
            out.box(5.6f, 0.04f, rz, 6.5f, 0.14f, 0.85f, "#7A5230", role = PartRole.GROUND)
            out.box(5.6f, 0.28f, rz, 6.0f, 0.35f, 0.45f, "#84CC16", role = PartRole.DETAIL)
        }
        // Red barn
        out.box(-5.8f, 2.4f, -8.2f, 7.6f, 4.8f, 5.2f, "#B91C1C", layer = DepthLayer.DISTANT, role = PartRole.BACKDROP)
        out.box(-5.8f, 5.1f, -8.2f, 8.2f, 0.7f, 5.8f, "#4B5563", layer = DepthLayer.DISTANT)
        out.box(-5.8f, 1.4f, -5.55f, 2.4f, 2.8f, 0.16f, "#F8FAFC", layer = DepthLayer.DISTANT)
        // Silo
        out.box(0.2f, 3.2f, -8.8f, 2.4f, 6.4f, 2.4f, "#9CA3AF", layer = DepthLayer.DISTANT)
        addTree(out, -8.2f, 1.8f)
        addTree(out, 8.6f, -5.5f)
    }

    private fun buildHighwayBridge(out: MutableList<BoxPart>) {
        out.box(0f, -0.25f, 0f, 40f, 0.5f, 40f, "#1E293B", role = PartRole.GROUND)
        out.box(0f, -0.02f, 0f, 36f, 0.12f, 8.6f, "#334155", role = PartRole.GROUND)
        for (x in -12..12 step 3) {
            out.box(x.toFloat(), 0.06f, 0f, 1.6f, 0.02f, 0.24f, "#FBBF24", role = PartRole.DETAIL)
        }
        // Bridge steel towers & cables
        for (tx in listOf(-8.5f, 8.5f)) {
            out.box(tx, 5.5f, -5.2f, 0.9f, 11.0f, 0.9f, "#E11D48", layer = DepthLayer.DISTANT, role = PartRole.BACKDROP)
            out.box(tx, 5.5f, 5.2f, 0.9f, 11.0f, 0.9f, "#E11D48", layer = DepthLayer.FOREGROUND, role = PartRole.DETAIL)
        }
        out.box(0f, 0.65f, -4.6f, 36f, 0.9f, 0.45f, "#64748B", layer = DepthLayer.MIDGROUND)
        addCar(out, -3.5f, -1.8f, "#38BDF8", rotY = 90f)
        addLampPost(out, -4.0f, -4.6f)
        addLampPost(out, 4.0f, -4.6f)
    }

    private fun buildCyberpunkAlley(out: MutableList<BoxPart>) {
        out.box(0f, -0.15f, 0f, 30f, 0.3f, 30f, "#090D16", role = PartRole.GROUND)
        out.box(0f, 0.01f, 0f, 6.2f, 0.06f, 24f, "#111827", role = PartRole.GROUND)
        // Tight neon skyscraper walls
        out.box(-6.2f, 6.2f, -5.0f, 5.6f, 12.4f, 14.0f, "#141B2D", layer = DepthLayer.DISTANT, role = PartRole.BACKDROP)
        out.box(6.2f, 6.8f, -5.0f, 5.6f, 13.6f, 14.0f, "#171A33", layer = DepthLayer.DISTANT, role = PartRole.BACKDROP)
        out.box(0f, 7.2f, -12.5f, 10.0f, 14.4f, 4.0f, "#111625", layer = DepthLayer.BACKGROUND, role = PartRole.BACKDROP)
        // Bright neon signage
        out.box(-3.2f, 3.6f, -2.5f, 0.22f, 2.2f, 1.2f, "#EC4899", emissive = 0.95f, layer = DepthLayer.MIDGROUND)
        out.box(3.2f, 4.2f, -3.5f, 0.22f, 2.6f, 1.4f, "#06B6D4", emissive = 0.95f, layer = DepthLayer.MIDGROUND)
        out.box(-3.2f, 6.2f, -7.2f, 0.22f, 1.4f, 2.8f, "#8B5CF6", emissive = 0.9f, layer = DepthLayer.DISTANT)
        out.box(0f, 4.5f, -10.3f, 5.6f, 1.1f, 0.22f, "#22D3EE", emissive = 0.95f, layer = DepthLayer.BACKGROUND)
    }

    private fun buildMedievalCastle(out: MutableList<BoxPart>) {
        out.box(0f, -0.2f, 0f, 36f, 0.4f, 36f, "#3F5E4D", role = PartRole.GROUND)
        out.box(0f, -0.02f, 1.0f, 5.2f, 0.08f, 18f, "#8D8578", role = PartRole.GROUND)
        // Main stone keep & twin towers
        out.box(0f, 3.8f, -10.5f, 12.0f, 7.6f, 4.6f, "#78716C", layer = DepthLayer.BACKGROUND, role = PartRole.BACKDROP)
        out.box(-6.8f, 5.0f, -9.8f, 3.2f, 10.0f, 3.6f, "#57534E", layer = DepthLayer.BACKGROUND, role = PartRole.BACKDROP)
        out.box(6.8f, 5.0f, -9.8f, 3.2f, 10.0f, 3.6f, "#57534E", layer = DepthLayer.BACKGROUND, role = PartRole.BACKDROP)
        // Royal banners
        out.box(-6.8f, 6.2f, -7.9f, 1.1f, 2.6f, 0.14f, "#B91C1C", layer = DepthLayer.BACKGROUND)
        out.box(6.8f, 6.2f, -7.9f, 1.1f, 2.6f, 0.14f, "#B91C1C", layer = DepthLayer.BACKGROUND)
        // Gate arch
        out.box(0f, 1.9f, -8.1f, 3.4f, 3.8f, 0.35f, "#292524", layer = DepthLayer.BACKGROUND)
        // Torches
        out.box(-2.8f, 1.6f, -7.6f, 0.38f, 0.55f, 0.38f, "#F97316", emissive = 0.9f, layer = DepthLayer.DISTANT)
        out.box(2.8f, 1.6f, -7.6f, 0.38f, 0.55f, 0.38f, "#F97316", emissive = 0.9f, layer = DepthLayer.DISTANT)
    }

    private fun buildSpaceshipBridge(out: MutableList<BoxPart>) {
        out.box(0f, -0.1f, 0f, 16f, 0.2f, 14f, "#0F172A", role = PartRole.GROUND)
        out.box(0f, 0.02f, -1.5f, 8.0f, 0.06f, 8.0f, "#1E293B", role = PartRole.GROUND)
        // Wide starfield viewport
        out.box(0f, 2.9f, -6.2f, 13.0f, 3.2f, 0.2f, "#090D1F", emissive = 0.3f, layer = DepthLayer.DISTANT, role = PartRole.BACKDROP)
        out.box(-3.8f, 3.3f, -6.05f, 0.18f, 0.18f, 0.06f, "#E0F2FE", emissive = 1.0f, layer = DepthLayer.DISTANT, role = PartRole.DETAIL)
        out.box(2.4f, 3.7f, -6.05f, 0.22f, 0.22f, 0.06f, "#BAE6FD", emissive = 1.0f, layer = DepthLayer.DISTANT, role = PartRole.DETAIL)
        // Hull ribs
        out.box(-6.8f, 2.8f, -1.5f, 0.6f, 5.8f, 12.0f, "#334155", layer = DepthLayer.MIDGROUND)
        out.box(6.8f, 2.8f, -1.5f, 0.6f, 5.8f, 12.0f, "#334155", layer = DepthLayer.MIDGROUND)
        // Curved command consoles
        out.box(0f, 0.6f, -3.6f, 6.2f, 1.2f, 1.2f, "#1E293B", layer = DepthLayer.MIDGROUND)
        out.box(0f, 1.25f, -3.6f, 5.6f, 0.12f, 0.9f, "#22D3EE", emissive = 0.75f, layer = DepthLayer.MIDGROUND)
        // Captain's chair silhouette
        out.box(0f, 0.85f, -1.2f, 1.2f, 1.7f, 0.9f, "#475569", layer = DepthLayer.MIDGROUND)
        out.box(-6.4f, 2.2f, -3.0f, 0.14f, 3.6f, 0.14f, "#38BDF8", emissive = 0.9f, layer = DepthLayer.MIDGROUND)
        out.box(6.4f, 2.2f, -3.0f, 0.14f, 3.6f, 0.14f, "#38BDF8", emissive = 0.9f, layer = DepthLayer.MIDGROUND)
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
        out.box(x, 0.18f * s, z, 0.45f * s, 0.36f * s, 0.45f * s, "#2C3340", role = PartRole.DETAIL)
        out.box(x, 1.85f * s, z, 0.16f * s, 3.2f * s, 0.16f * s, "#3A4252", role = PartRole.DETAIL)
        out.box(x, 3.55f * s, z, 0.52f * s, 0.52f * s, 0.52f * s, "#FFE39E", emissive = 0.85f, role = PartRole.DETAIL)
    }

    private fun addTree(out: MutableList<BoxPart>, x: Float, z: Float, s: Float = 1f) {
        out.box(x, 0.9f * s, z, 0.48f * s, 1.8f * s, 0.48f * s, "#6E4B32")
        out.box(x, 2.25f * s, z, 1.85f * s, 1.35f * s, 1.85f * s, "#2F8A52")
        out.box(x, 3.15f * s, z, 1.25f * s, 0.95f * s, 1.25f * s, "#45AD68")
    }

    private fun addPineTree(out: MutableList<BoxPart>, x: Float, z: Float, s: Float = 1f) {
        out.box(x, 0.7f * s, z, 0.42f * s, 1.4f * s, 0.42f * s, "#5C3D28")
        out.box(x, 1.8f * s, z, 1.95f * s, 1.1f * s, 1.95f * s, "#245E40")
        out.box(x, 2.75f * s, z, 1.40f * s, 1.0f * s, 1.40f * s, "#2F7A52")
        out.box(x, 3.55f * s, z, 0.82f * s, 0.85f * s, 0.82f * s, "#3D9464")
    }

    private fun addBench(out: MutableList<BoxPart>, x: Float, z: Float) {
        out.box(x, 0.42f, z, 1.8f, 0.14f, 0.55f, "#8B6443", role = PartRole.DETAIL)
        out.box(x, 0.8f, z - 0.22f, 1.8f, 0.52f, 0.12f, "#7C583B", role = PartRole.DETAIL)
    }

    private fun addCar(out: MutableList<BoxPart>, x: Float, z: Float, bodyHex: String, s: Float = 1f, rotY: Float = 0f) {
        out.box(x, 0.52f * s, z, 1.7f * s, 0.62f * s, 3.3f * s, bodyHex, rotY = rotY)
        out.box(x, 1.05f * s, z - 0.15f * s, 1.48f * s, 0.52f * s, 1.75f * s, "#A7D4FA", emissive = 0.2f, rotY = rotY)
        if (rotY == 0f) {
            for ((wx, wz) in listOf(-0.85f to -1.0f, 0.85f to -1.0f, -0.85f to 1.0f, 0.85f to 1.0f)) {
                out.box(x + wx * s, 0.25f * s, z + wz * s, 0.22f * s, 0.48f * s, 0.48f * s, "#161A22", role = PartRole.DETAIL)
            }
            out.box(x - 0.52f * s, 0.55f * s, z + 1.66f * s, 0.35f * s, 0.2f * s, 0.08f * s, "#FFF0B3", emissive = 0.9f, role = PartRole.DETAIL)
            out.box(x + 0.52f * s, 0.55f * s, z + 1.66f * s, 0.35f * s, 0.2f * s, 0.08f * s, "#FFF0B3", emissive = 0.9f, role = PartRole.DETAIL)
        }
    }
}
