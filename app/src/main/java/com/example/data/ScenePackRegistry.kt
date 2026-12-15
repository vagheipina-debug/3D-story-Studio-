package com.example.data

import com.example.model.EnvironmentPreset
import com.example.model.LightingPreset
import com.example.model.PropType
import com.example.model.SceneCategory
import com.example.model.SceneComplexity
import com.example.model.SceneFilterMode
import com.example.model.ScenePackEntry
import com.example.model.SceneProp
import com.example.model.WeatherPreset

/**
 * Expandable modular Scene Pack Registry.
 * Ships with 50 curated scene presets spanning all 10 categories (preserving all existing worlds)
 * and supports registering 100+ additional environments dynamically at runtime via register().
 */
object ScenePackRegistry {

    private val customEntries = mutableListOf<ScenePackEntry>()

    private fun prop(
        name: String,
        type: PropType,
        x: Float,
        z: Float,
        colorHex: String = "#8B6F47",
        scale: Float = 1f,
        rotY: Float = 0f
    ) = SceneProp(
        id = "pack_${name.lowercase().replace(' ', '_')}_${x.toInt()}_${z.toInt()}",
        name = name,
        type = type,
        x = x,
        y = 0f,
        z = z,
        rotationY = rotY,
        scale = scale,
        colorHex = colorHex
    )

    val BUILTIN_ENTRIES: List<ScenePackEntry> = listOf(
        // --- 1. CITY & URBAN ---
        ScenePackEntry(
            id = "modern_city",
            name = "Modern City",
            description = "Sunlit skyline boulevard with glass towers, plaza lamps, and parked voxel cars.",
            category = SceneCategory.CITY_URBAN,
            basePreset = EnvironmentPreset.MODERN_CITY,
            defaultLighting = LightingPreset.DAY,
            defaultWeather = WeatherPreset.CLEAR,
            skyTopHex = "#1F6FEB", horizonHex = "#8FD3FE", groundHex = "#394150", accentHex = "#56CCF2",
            tags = listOf("skyline", "downtown", "urban", "modern")
        ),
        ScenePackEntry(
            id = "downtown_avenue",
            name = "Downtown Avenue",
            description = "Busy multi-block downtown district at golden sunset with lamps and street traffic.",
            category = SceneCategory.CITY_URBAN,
            basePreset = EnvironmentPreset.MODERN_CITY,
            defaultLighting = LightingPreset.SUNSET,
            defaultWeather = WeatherPreset.GOLDEN_HAZE,
            skyTopHex = "#3B1F4A", horizonHex = "#FF865E", groundHex = "#2D3342", accentHex = "#FBBF24",
            defaultProps = listOf(
                prop("Taxi", PropType.CAR_BLOCK, -3.2f, -2.0f, "#F59E0B"),
                prop("Street Lamp", PropType.LAMP_POST, 4.2f, -1.5f),
                prop("Bench", PropType.BENCH, 3.6f, 1.4f)
            ),
            tags = listOf("downtown", "avenue", "sunset", "traffic")
        ),
        ScenePackEntry(
            id = "city_rooftop",
            name = "City Rooftop",
            description = "Elevated urban rooftop terrace overlooking glowing towers under a starry night sky.",
            category = SceneCategory.CITY_URBAN,
            basePreset = EnvironmentPreset.CITY_STREET,
            defaultLighting = LightingPreset.NIGHT,
            defaultWeather = WeatherPreset.NIGHT_MIST,
            skyTopHex = "#070B1E", horizonHex = "#1E2A4A", groundHex = "#2A303D", accentHex = "#38BDF8",
            defaultProps = listOf(
                prop("Crate Stack", PropType.CRATE, -3.4f, -2.4f, "#475569"),
                prop("Rooftop Table", PropType.TABLE, 2.8f, -1.8f, "#334155"),
                prop("Chair", PropType.CHAIR, 3.8f, -1.8f, "#64748B")
            ),
            tags = listOf("rooftop", "skyline", "night", "terrace")
        ),
        ScenePackEntry(
            id = "city_street_night",
            name = "City Street (Night)",
            description = "Neon-lit night avenue ideal for mystery, thriller, and dramatic urban stories.",
            category = SceneCategory.CITY_URBAN,
            basePreset = EnvironmentPreset.CITY_STREET,
            defaultLighting = LightingPreset.NIGHT,
            defaultWeather = WeatherPreset.NIGHT_MIST,
            skyTopHex = "#0A1024", horizonHex = "#1F2B4D", groundHex = "#1C2029", accentHex = "#6485FF",
            tags = listOf("street", "night", "neon", "thriller")
        ),
        ScenePackEntry(
            id = "shopping_district",
            name = "Shopping District",
            description = "Vibrant commercial promenade with colorful shop fronts, benches, and trees.",
            category = SceneCategory.CITY_URBAN,
            basePreset = EnvironmentPreset.SHOPPING_MALL,
            defaultLighting = LightingPreset.DAY,
            defaultWeather = WeatherPreset.CLEAR,
            skyTopHex = "#3B82F6", horizonHex = "#BFDBFE", groundHex = "#CBD5E1", accentHex = "#F43F5E",
            defaultProps = listOf(
                prop("Signpost", PropType.SIGNPOST, -3.5f, -1.2f, "#F43F5E"),
                prop("Bench", PropType.BENCH, 3.5f, 1.0f, "#64748B")
            ),
            tags = listOf("shopping", "district", "retail", "city")
        ),
        ScenePackEntry(
            id = "highway_bridge",
            name = "City Bridge & Highway",
            description = "Suspension bridge highway deck at sunset with dramatic steel towers and lanes.",
            category = SceneCategory.CITY_URBAN,
            basePreset = EnvironmentPreset.HIGHWAY_BRIDGE,
            defaultLighting = LightingPreset.SUNSET,
            defaultWeather = WeatherPreset.GOLDEN_HAZE,
            skyTopHex = "#2A1B3D", horizonHex = "#E07A5F", groundHex = "#334155", accentHex = "#E11D48",
            tags = listOf("bridge", "highway", "road", "sunset")
        ),
        ScenePackEntry(
            id = "police_station",
            name = "Police Station",
            description = "Exterior city precinct with patrol cruiser, glowing beacon, and lamp posts.",
            category = SceneCategory.CITY_URBAN,
            basePreset = EnvironmentPreset.POLICE_STATION,
            defaultLighting = LightingPreset.DAY,
            defaultWeather = WeatherPreset.CLEAR,
            skyTopHex = "#1E3257", horizonHex = "#4C6894", groundHex = "#3A4150", accentHex = "#6485FF",
            tags = listOf("police", "precinct", "crime", "drama")
        ),

        // --- 2. TOWN & VILLAGE ---
        ScenePackEntry(
            id = "town_square",
            name = "Town Square",
            description = "Storybook cobblestone plaza with central fountain, clock tower, and cozy cafes.",
            category = SceneCategory.TOWN_VILLAGE,
            basePreset = EnvironmentPreset.TOWN_SQUARE,
            defaultLighting = LightingPreset.SUNSET,
            defaultWeather = WeatherPreset.GOLDEN_HAZE,
            skyTopHex = "#282047", horizonHex = "#D67054", groundHex = "#4F5768", accentHex = "#FFD685",
            tags = listOf("plaza", "fountain", "town", "classic")
        ),
        ScenePackEntry(
            id = "indian_village",
            name = "Indian Village",
            description = "Warm rural village with terracotta cottages, stone well, dirt lane, and green hills.",
            category = SceneCategory.TOWN_VILLAGE,
            basePreset = EnvironmentPreset.VILLAGE,
            defaultLighting = LightingPreset.DAY,
            defaultWeather = WeatherPreset.CLEAR,
            skyTopHex = "#3C8CE7", horizonHex = "#9AD9FA", groundHex = "#52A447", accentHex = "#D98850",
            defaultProps = listOf(
                prop("Village Sign", PropType.SIGNPOST, -3.2f, 0.8f, "#A16207"),
                prop("Clay Barrel", PropType.BARREL, 3.4f, -1.8f, "#B45309")
            ),
            tags = listOf("indian", "village", "gaon", "cottage")
        ),
        ScenePackEntry(
            id = "traditional_bazaar",
            name = "Traditional Bazaar",
            description = "Lively open-air market lined with bright fabric awnings, spices, and lanterns.",
            category = SceneCategory.TOWN_VILLAGE,
            basePreset = EnvironmentPreset.BUSY_BAZAAR,
            defaultLighting = LightingPreset.SUNSET,
            defaultWeather = WeatherPreset.GOLDEN_HAZE,
            skyTopHex = "#4B2840", horizonHex = "#E07A5F", groundHex = "#8C6F54", accentHex = "#F4A261",
            tags = listOf("bazaar", "market", "stalls", "india")
        ),
        ScenePackEntry(
            id = "small_town",
            name = "Small Town Lane",
            description = "Peaceful overcast small-town square with benches and storybook buildings.",
            category = SceneCategory.TOWN_VILLAGE,
            basePreset = EnvironmentPreset.TOWN_SQUARE,
            defaultLighting = LightingPreset.OVERCAST,
            defaultWeather = WeatherPreset.CLOUDY,
            skyTopHex = "#475569", horizonHex = "#94A3B8", groundHex = "#64748B", accentHex = "#E2E8F0",
            defaultProps = listOf(
                prop("Park Bench", PropType.BENCH, -2.8f, 1.4f, "#78350F"),
                prop("Oak Tree", PropType.TREE, 4.5f, 1.2f, "#15803D")
            ),
            tags = listOf("small town", "quiet", "cloudy")
        ),
        ScenePackEntry(
            id = "village_farm",
            name = "Village Farm",
            description = "Sunny farmland featuring a classic red barn, grain silo, and fresh crop rows.",
            category = SceneCategory.TOWN_VILLAGE,
            basePreset = EnvironmentPreset.VILLAGE_FARM,
            defaultLighting = LightingPreset.DAY,
            defaultWeather = WeatherPreset.CLEAR,
            skyTopHex = "#3B82F6", horizonHex = "#BFDBFE", groundHex = "#5FA052", accentHex = "#B91C1C",
            tags = listOf("farm", "barn", "crops", "rural")
        ),
        ScenePackEntry(
            id = "mansion_estate",
            name = "Grand Mansion",
            description = "Stately estate driveway with manicured hedges, columns, and warm evening windows.",
            category = SceneCategory.TOWN_VILLAGE,
            basePreset = EnvironmentPreset.MANSION,
            defaultLighting = LightingPreset.SUNSET,
            defaultWeather = WeatherPreset.GOLDEN_HAZE,
            skyTopHex = "#2B1F3F", horizonHex = "#C9785C", groundHex = "#2D593A", accentHex = "#E6D8C3",
            tags = listOf("mansion", "estate", "rich", "drama")
        ),

        // --- 3. NATURE & ADVENTURE ---
        ScenePackEntry(
            id = "park_meadow",
            name = "Sunny Park",
            description = "Lush green city park with winding walkway, pond, gazebo, and shade trees.",
            category = SceneCategory.NATURE_ADVENTURE,
            basePreset = EnvironmentPreset.PARK,
            defaultLighting = LightingPreset.DAY,
            defaultWeather = WeatherPreset.CLEAR,
            skyTopHex = "#3A7BD5", horizonHex = "#9BD4F5", groundHex = "#3A7B4B", accentHex = "#3CA2DC",
            tags = listOf("park", "trees", "meadow", "outdoor")
        ),
        ScenePackEntry(
            id = "park_fountain",
            name = "Park Fountain Plaza",
            description = "Grand multi-tier fountain plaza surrounded by benches, lamps, and flowering trees.",
            category = SceneCategory.NATURE_ADVENTURE,
            basePreset = EnvironmentPreset.PARK_FOUNTAIN,
            defaultLighting = LightingPreset.DAY,
            defaultWeather = WeatherPreset.CLEAR,
            skyTopHex = "#2F80ED", horizonHex = "#9CD4FA", groundHex = "#459154", accentHex = "#38BDF8",
            tags = listOf("fountain", "park", "plaza")
        ),
        ScenePackEntry(
            id = "tropical_beach",
            name = "Tropical Beach & Pier",
            description = "Golden sand shore with turquoise waves, wooden pier, and bright beach umbrella.",
            category = SceneCategory.NATURE_ADVENTURE,
            basePreset = EnvironmentPreset.BEACH_PIER,
            defaultLighting = LightingPreset.SUNSET,
            defaultWeather = WeatherPreset.CLEAR,
            skyTopHex = "#2D1B4E", horizonHex = "#F48C06", groundHex = "#0284C7", accentHex = "#F4D58D",
            tags = listOf("beach", "ocean", "pier", "tropical")
        ),
        ScenePackEntry(
            id = "pine_forest",
            name = "Pine Forest Campfire",
            description = "Quiet nighttime pine woods lit by a glowing campfire, tent, and log seating.",
            category = SceneCategory.NATURE_ADVENTURE,
            basePreset = EnvironmentPreset.FOREST_CAMPFIRE,
            defaultLighting = LightingPreset.NIGHT,
            defaultWeather = WeatherPreset.NIGHT_MIST,
            skyTopHex = "#0A1229", horizonHex = "#1E3A2F", groundHex = "#264D34", accentHex = "#F97316",
            tags = listOf("forest", "pine", "campfire", "camping")
        ),
        ScenePackEntry(
            id = "snow_village",
            name = "Snow Mountain Village",
            description = "Crisp winter alpine village framed by snow-capped peaks and frosty evergreen pines.",
            category = SceneCategory.NATURE_ADVENTURE,
            basePreset = EnvironmentPreset.MOUNTAIN,
            defaultLighting = LightingPreset.OVERCAST,
            defaultWeather = WeatherPreset.SNOW,
            skyTopHex = "#334155", horizonHex = "#CBD5E1", groundHex = "#E2E8F0", accentHex = "#93C5FD",
            defaultProps = listOf(
                prop("Snow Pine", PropType.TREE, -4.6f, 1.5f, "#E2E8F0"),
                prop("Wood Crate", PropType.CRATE, 3.6f, -1.6f, "#78350F")
            ),
            tags = listOf("snow", "winter", "village", "alpine")
        ),
        ScenePackEntry(
            id = "mountain_valley",
            name = "Mountain Valley",
            description = "Wide alpine valley with winding trail, clear blue lake, and cozy log cabin.",
            category = SceneCategory.NATURE_ADVENTURE,
            basePreset = EnvironmentPreset.MOUNTAIN,
            defaultLighting = LightingPreset.DAY,
            defaultWeather = WeatherPreset.CLEAR,
            skyTopHex = "#1D4E89", horizonHex = "#A2D2FF", groundHex = "#488B49", accentHex = "#EBF5FF",
            tags = listOf("mountain", "valley", "hiking", "lake")
        ),
        ScenePackEntry(
            id = "waterfall_cliff",
            name = "Mountain Waterfall",
            description = "Cascading waterfall plunging from rugged cliffside walls into a bright blue basin.",
            category = SceneCategory.NATURE_ADVENTURE,
            basePreset = EnvironmentPreset.MOUNTAIN_WATERFALL,
            defaultLighting = LightingPreset.DAY,
            defaultWeather = WeatherPreset.CLEAR,
            skyTopHex = "#1D4E89", horizonHex = "#A2D2FF", groundHex = "#3B7A4B", accentHex = "#7DD3FC",
            tags = listOf("waterfall", "cliff", "river", "nature")
        ),
        ScenePackEntry(
            id = "desert_oasis",
            name = "Desert Ruins & Oasis",
            description = "Warm sand dunes framing ancient sandstone arches and weathered temple stones.",
            category = SceneCategory.NATURE_ADVENTURE,
            basePreset = EnvironmentPreset.DESERT_RUINS,
            defaultLighting = LightingPreset.SUNSET,
            defaultWeather = WeatherPreset.GOLDEN_HAZE,
            skyTopHex = "#3B82C4", horizonHex = "#FBD38D", groundHex = "#D4A373", accentHex = "#E6CCB2",
            tags = listOf("desert", "oasis", "dunes", "ruins")
        ),
        ScenePackEntry(
            id = "jungle_expedition",
            name = "Dense Jungle",
            description = "Deep emerald canopy adventure stage with lush trees and misty horizon.",
            category = SceneCategory.NATURE_ADVENTURE,
            basePreset = EnvironmentPreset.FOREST_CAMPFIRE,
            defaultLighting = LightingPreset.DAY,
            defaultWeather = WeatherPreset.FOG,
            skyTopHex = "#14532D", horizonHex = "#4ADE80", groundHex = "#166534", accentHex = "#22C55E",
            defaultProps = listOf(
                prop("Jungle Tree", PropType.TREE, -3.8f, -1.5f, "#15803D", 1.25f),
                prop("Jungle Tree", PropType.TREE, 4.0f, -1.2f, "#16A34A", 1.15f),
                prop("Crate", PropType.CRATE, 2.2f, -2.5f, "#713F12")
            ),
            tags = listOf("jungle", "adventure", "fog", "trees")
        ),
        ScenePackEntry(
            id = "riverbank_trail",
            name = "Riverbank",
            description = "Calm riverside clearing with water reflections, soft morning haze, and benches.",
            category = SceneCategory.NATURE_ADVENTURE,
            basePreset = EnvironmentPreset.MOUNTAIN_WATERFALL,
            defaultLighting = LightingPreset.SUNSET,
            defaultWeather = WeatherPreset.RAIN,
            skyTopHex = "#1E3A5F", horizonHex = "#7DD3FC", groundHex = "#2E6F4E", accentHex = "#38BDF8",
            defaultProps = listOf(
                prop("River Bench", PropType.BENCH, -2.6f, 0.8f, "#7C583B"),
                prop("Lamp", PropType.LAMP_POST, 3.2f, -1.0f)
            ),
            tags = listOf("river", "riverbank", "rain", "peaceful")
        ),

        // --- 4. INDOOR & COMMERCIAL ---
        ScenePackEntry(
            id = "office_studio",
            name = "Modern Office",
            description = "Sleek executive workspace with glowing monitor desk, city glass wall, and bookcase.",
            category = SceneCategory.INDOOR_COMMERCIAL,
            basePreset = EnvironmentPreset.OFFICE,
            defaultLighting = LightingPreset.INDOOR,
            defaultWeather = WeatherPreset.CLEAR,
            skyTopHex = "#1A2233", horizonHex = "#2B3952", groundHex = "#394254", accentHex = "#6485FF",
            tags = listOf("office", "work", "corporate", "desk")
        ),
        ScenePackEntry(
            id = "cafe_bakery",
            name = "Cafe & Bakery",
            description = "Warm artisan coffee shop with espresso bar, round tables, and golden pendant lamps.",
            category = SceneCategory.INDOOR_COMMERCIAL,
            basePreset = EnvironmentPreset.CAFE_BAKERY,
            defaultLighting = LightingPreset.INDOOR,
            defaultWeather = WeatherPreset.CLEAR,
            skyTopHex = "#3F2E26", horizonHex = "#7C563C", groundHex = "#5C3D2E", accentHex = "#FFD166",
            tags = listOf("cafe", "bakery", "coffee", "restaurant")
        ),
        ScenePackEntry(
            id = "restaurant_dining",
            name = "Family Restaurant",
            description = "Cozy dining interior set up with warm lighting, tables, and chairs for dialogue.",
            category = SceneCategory.INDOOR_COMMERCIAL,
            basePreset = EnvironmentPreset.CAFE_BAKERY,
            defaultLighting = LightingPreset.INDOOR,
            defaultWeather = WeatherPreset.CLEAR,
            skyTopHex = "#451A03", horizonHex = "#92400E", groundHex = "#78350F", accentHex = "#FBBF24",
            defaultProps = listOf(
                prop("Dining Table", PropType.TABLE, -1.8f, -1.4f, "#92400E"),
                prop("Chair", PropType.CHAIR, -2.8f, -1.4f, "#B45309"),
                prop("Chair", PropType.CHAIR, -0.8f, -1.4f, "#B45309")
            ),
            tags = listOf("restaurant", "dining", "food", "indoor")
        ),
        ScenePackEntry(
            id = "supermarket_shop",
            name = "Supermarket",
            description = "Well-lit retail aisles with colorful product shelves and checkout counter.",
            category = SceneCategory.INDOOR_COMMERCIAL,
            basePreset = EnvironmentPreset.SHOP,
            defaultLighting = LightingPreset.INDOOR,
            defaultWeather = WeatherPreset.CLEAR,
            skyTopHex = "#222B3D", horizonHex = "#34415A", groundHex = "#4C5566", accentHex = "#35C98A",
            tags = listOf("supermarket", "shop", "grocery", "store")
        ),
        ScenePackEntry(
            id = "shopping_mall_atrium",
            name = "Shopping Mall Atrium",
            description = "Multi-level mall interior with glass balcony rails, storefronts, and planter kiosk.",
            category = SceneCategory.INDOOR_COMMERCIAL,
            basePreset = EnvironmentPreset.SHOPPING_MALL,
            defaultLighting = LightingPreset.INDOOR,
            defaultWeather = WeatherPreset.CLEAR,
            skyTopHex = "#94A3B8", horizonHex = "#E2E8F0", groundHex = "#CBD5E1", accentHex = "#3B82F6",
            tags = listOf("mall", "atrium", "shopping", "commercial")
        ),
        ScenePackEntry(
            id = "hospital_ward",
            name = "Hospital Ward",
            description = "Clean medical room with patient bed, heart monitor display, and cross emblem.",
            category = SceneCategory.INDOOR_COMMERCIAL,
            basePreset = EnvironmentPreset.HOSPITAL_WARD,
            defaultLighting = LightingPreset.INDOOR,
            defaultWeather = WeatherPreset.CLEAR,
            skyTopHex = "#94A3B8", horizonHex = "#CBD5E1", groundHex = "#DCE7EE", accentHex = "#48A9A6",
            tags = listOf("hospital", "clinic", "doctor", "medical")
        ),
        ScenePackEntry(
            id = "courtroom",
            name = "Courtroom",
            description = "Wood-paneled legal hall with elevated judge bench, emblem, and counsel tables.",
            category = SceneCategory.INDOOR_COMMERCIAL,
            basePreset = EnvironmentPreset.COURTROOM,
            defaultLighting = LightingPreset.INDOOR,
            defaultWeather = WeatherPreset.CLEAR,
            skyTopHex = "#2C1D16", horizonHex = "#4A3222", groundHex = "#6E4D37", accentHex = "#D4AF37",
            tags = listOf("courtroom", "judge", "law", "drama")
        ),
        ScenePackEntry(
            id = "bank_vault",
            name = "Bank Vault",
            description = "High-security steel vault featuring heavy door mechanism and gold bar stacks.",
            category = SceneCategory.INDOOR_COMMERCIAL,
            basePreset = EnvironmentPreset.BANK_VAULT,
            defaultLighting = LightingPreset.INDOOR,
            defaultWeather = WeatherPreset.CLEAR,
            skyTopHex = "#0F172A", horizonHex = "#1E293B", groundHex = "#334155", accentHex = "#F59E0B",
            tags = listOf("bank", "vault", "heist", "gold")
        ),
        ScenePackEntry(
            id = "hotel_lobby",
            name = "Hotel Lobby",
            description = "Grand modern lobby with warm reception lighting, rug, and seating area.",
            category = SceneCategory.INDOOR_COMMERCIAL,
            basePreset = EnvironmentPreset.HOUSE_INTERIOR,
            defaultLighting = LightingPreset.INDOOR,
            defaultWeather = WeatherPreset.CLEAR,
            skyTopHex = "#292524", horizonHex = "#57534E", groundHex = "#78716C", accentHex = "#F59E0B",
            defaultProps = listOf(
                prop("Reception Table", PropType.TABLE, 0f, -2.5f, "#D4AF37"),
                prop("Fountain", PropType.FOUNTAIN, 3.6f, -2.2f, "#94A3B8", 0.7f)
            ),
            tags = listOf("hotel", "lobby", "luxury", "indoor")
        ),
        ScenePackEntry(
            id = "cinema_hall",
            name = "Cinema Theater",
            description = "Darkened movie theater hall with glowing LED screen backdrop for premiere stories.",
            category = SceneCategory.INDOOR_COMMERCIAL,
            basePreset = EnvironmentPreset.TV_NEWS_STUDIO,
            defaultLighting = LightingPreset.NIGHT,
            defaultWeather = WeatherPreset.CLEAR,
            skyTopHex = "#09090B", horizonHex = "#18181B", groundHex = "#3F1D2E", accentHex = "#EF4444",
            tags = listOf("cinema", "theater", "movie", "screen")
        ),
        ScenePackEntry(
            id = "tv_news_studio",
            name = "TV News Studio",
            description = "Broadcast studio with bright LED news wall, anchor desk, and neon red studio trim.",
            category = SceneCategory.INDOOR_COMMERCIAL,
            basePreset = EnvironmentPreset.TV_NEWS_STUDIO,
            defaultLighting = LightingPreset.INDOOR,
            defaultWeather = WeatherPreset.CLEAR,
            skyTopHex = "#0A1024", horizonHex = "#1E3A8A", groundHex = "#111827", accentHex = "#38BDF8",
            tags = listOf("tv", "news", "broadcast", "studio")
        ),
        ScenePackEntry(
            id = "house_living_room",
            name = "House Living Room",
            description = "Bright welcoming family room with sofa, rug, coffee table, and sunny window.",
            category = SceneCategory.INDOOR_COMMERCIAL,
            basePreset = EnvironmentPreset.HOUSE_INTERIOR,
            defaultLighting = LightingPreset.INDOOR,
            defaultWeather = WeatherPreset.CLEAR,
            skyTopHex = "#463F57", horizonHex = "#7D6B7D", groundHex = "#8C6245", accentHex = "#E07A5F",
            tags = listOf("house", "living room", "home", "family")
        ),
        ScenePackEntry(
            id = "cozy_bedroom",
            name = "Cozy Bedroom",
            description = "Intimate bedroom set with bed, warm nightstand lamp, and deep twilight window.",
            category = SceneCategory.INDOOR_COMMERCIAL,
            basePreset = EnvironmentPreset.COZY_BEDROOM,
            defaultLighting = LightingPreset.INDOOR,
            defaultWeather = WeatherPreset.CLEAR,
            skyTopHex = "#1D3557", horizonHex = "#463F57", groundHex = "#A67C52", accentHex = "#FFE08A",
            tags = listOf("bedroom", "home", "cozy", "night")
        ),
        ScenePackEntry(
            id = "modern_kitchen",
            name = "Modern Kitchen",
            description = "Bright clean kitchen with blue center island, tiled floor, and full cabinetry.",
            category = SceneCategory.INDOOR_COMMERCIAL,
            basePreset = EnvironmentPreset.MODERN_KITCHEN,
            defaultLighting = LightingPreset.DAY,
            defaultWeather = WeatherPreset.CLEAR,
            skyTopHex = "#CBD5E1", horizonHex = "#F8FAFC", groundHex = "#E2E8F0", accentHex = "#0EA5E9",
            tags = listOf("kitchen", "cooking", "home", "modern")
        ),
        ScenePackEntry(
            id = "indoor_room",
            name = "Classic Indoor Room",
            description = "Minimal dramatic apartment room with purple sofa, floor lamp, and warm window.",
            category = SceneCategory.INDOOR_COMMERCIAL,
            basePreset = EnvironmentPreset.INDOOR_ROOM,
            defaultLighting = LightingPreset.INDOOR,
            defaultWeather = WeatherPreset.CLEAR,
            skyTopHex = "#252A38", horizonHex = "#383F52", groundHex = "#6D5440", accentHex = "#FFE29A",
            tags = listOf("room", "apartment", "indoor")
        ),

        // --- 5. FANTASY & MEDIEVAL ---
        ScenePackEntry(
            id = "medieval_castle",
            name = "Medieval Castle",
            description = "Fortress stone keep with twin watchtowers, royal crimson banners, and glowing torches.",
            category = SceneCategory.FANTASY_MEDIEVAL,
            basePreset = EnvironmentPreset.MEDIEVAL_CASTLE,
            defaultLighting = LightingPreset.SUNSET,
            defaultWeather = WeatherPreset.GOLDEN_HAZE,
            skyTopHex = "#1E293B", horizonHex = "#64748B", groundHex = "#3F5E4D", accentHex = "#B91C1C",
            tags = listOf("castle", "medieval", "kingdom", "knight")
        ),
        ScenePackEntry(
            id = "ancient_temple",
            name = "Ancient Temple",
            description = "Weathered sandstone temple colonnade bathed in mystic desert dusk.",
            category = SceneCategory.FANTASY_MEDIEVAL,
            basePreset = EnvironmentPreset.DESERT_RUINS,
            defaultLighting = LightingPreset.SUNSET,
            defaultWeather = WeatherPreset.FOG,
            skyTopHex = "#4C1D95", horizonHex = "#F59E0B", groundHex = "#B08968", accentHex = "#FDE047",
            tags = listOf("temple", "ancient", "ruins", "mystic")
        ),
        ScenePackEntry(
            id = "fantasy_kingdom",
            name = "Fantasy Kingdom",
            description = "Bright storybook castle courtyard framed by banners and sunlit sky.",
            category = SceneCategory.FANTASY_MEDIEVAL,
            basePreset = EnvironmentPreset.MEDIEVAL_CASTLE,
            defaultLighting = LightingPreset.DAY,
            defaultWeather = WeatherPreset.CLEAR,
            skyTopHex = "#2563EB", horizonHex = "#C4B5FD", groundHex = "#4ADE80", accentHex = "#A855F7",
            defaultProps = listOf(
                prop("Royal Fountain", PropType.FOUNTAIN, 0f, -2.5f, "#E2E8F0", 0.9f)
            ),
            tags = listOf("fantasy", "kingdom", "magic", "royal")
        ),
        ScenePackEntry(
            id = "magical_forest",
            name = "Magical Forest",
            description = "Enchanted twilight woodland shimmering with cool violet fog and glowing firelight.",
            category = SceneCategory.FANTASY_MEDIEVAL,
            basePreset = EnvironmentPreset.FOREST_CAMPFIRE,
            defaultLighting = LightingPreset.NIGHT,
            defaultWeather = WeatherPreset.FOG,
            skyTopHex = "#1E1B4B", horizonHex = "#6D28D9", groundHex = "#14532D", accentHex = "#C084FC",
            tags = listOf("magic", "forest", "enchanted", "glow")
        ),
        ScenePackEntry(
            id = "underground_cave",
            name = "Underground Cave",
            description = "Dark subterranean cavern accented with glowing mineral pools and stone props.",
            category = SceneCategory.FANTASY_MEDIEVAL,
            basePreset = EnvironmentPreset.BANK_VAULT,
            defaultLighting = LightingPreset.NIGHT,
            defaultWeather = WeatherPreset.NIGHT_MIST,
            skyTopHex = "#090D16", horizonHex = "#1E293B", groundHex = "#334155", accentHex = "#22D3EE",
            defaultProps = listOf(
                prop("Crate", PropType.CRATE, -3.2f, -1.8f, "#475569"),
                prop("Barrel", PropType.BARREL, 3.0f, -2.0f, "#57534E")
            ),
            tags = listOf("cave", "underground", "mystery", "dungeon")
        ),

        // --- 6. SCI-FI & FUTURISTIC ---
        ScenePackEntry(
            id = "spaceship_bridge",
            name = "Spaceship Bridge",
            description = "Command deck with starfield viewport, glowing cyan consoles, and captain's chair.",
            category = SceneCategory.SCIFI_FUTURISTIC,
            basePreset = EnvironmentPreset.SPACESHIP_BRIDGE,
            defaultLighting = LightingPreset.NIGHT,
            defaultWeather = WeatherPreset.CLEAR,
            skyTopHex = "#020617", horizonHex = "#0F172A", groundHex = "#1E293B", accentHex = "#22D3EE",
            tags = listOf("spaceship", "bridge", "starship", "scifi")
        ),
        ScenePackEntry(
            id = "cyberpunk_alley",
            name = "Cyberpunk Street",
            description = "Rain-soaked neon canyon lined with glowing magenta and cyan skyscraper signage.",
            category = SceneCategory.SCIFI_FUTURISTIC,
            basePreset = EnvironmentPreset.CYBERPUNK_ALLEY,
            defaultLighting = LightingPreset.NIGHT,
            defaultWeather = WeatherPreset.RAIN,
            skyTopHex = "#090D16", horizonHex = "#1E1B4B", groundHex = "#111827", accentHex = "#EC4899",
            tags = listOf("cyberpunk", "neon", "rain", "future")
        ),
        ScenePackEntry(
            id = "science_lab",
            name = "Sci-Fi Laboratory",
            description = "High-tech research chamber with illuminated specimen tanks and holo display.",
            category = SceneCategory.SCIFI_FUTURISTIC,
            basePreset = EnvironmentPreset.SCIENCE_LAB,
            defaultLighting = LightingPreset.INDOOR,
            defaultWeather = WeatherPreset.CLEAR,
            skyTopHex = "#0B1120", horizonHex = "#172554", groundHex = "#1E293B", accentHex = "#10B981",
            tags = listOf("lab", "science", "experiment", "tech")
        ),
        ScenePackEntry(
            id = "futuristic_city",
            name = "Futuristic Metropolis",
            description = "Sleek neon-accented tomorrow city soaring into a deep twilight horizon.",
            category = SceneCategory.SCIFI_FUTURISTIC,
            basePreset = EnvironmentPreset.MODERN_CITY,
            defaultLighting = LightingPreset.NIGHT,
            defaultWeather = WeatherPreset.NIGHT_MIST,
            skyTopHex = "#090D24", horizonHex = "#312E81", groundHex = "#1E293B", accentHex = "#22D3EE",
            tags = listOf("futuristic", "metropolis", "neon", "scifi")
        ),

        // --- 7. SPORTS & RECREATION ---
        ScenePackEntry(
            id = "basketball_court",
            name = "Basketball Arena",
            description = "Outdoor painted court with hoop backboard, bleachers, and perimeter lamps.",
            category = SceneCategory.SPORTS_RECREATION,
            basePreset = EnvironmentPreset.BASKETBALL_COURT,
            defaultLighting = LightingPreset.SUNSET,
            defaultWeather = WeatherPreset.GOLDEN_HAZE,
            skyTopHex = "#361F4D", horizonHex = "#E07A5F", groundHex = "#C86D4B", accentHex = "#3D85C6",
            tags = listOf("basketball", "court", "sports", "arena")
        ),
        ScenePackEntry(
            id = "cricket_stadium",
            name = "Cricket Ground",
            description = "Open green stadium pitch under bright afternoon lights for sports storytelling.",
            category = SceneCategory.SPORTS_RECREATION,
            basePreset = EnvironmentPreset.BASKETBALL_COURT,
            defaultLighting = LightingPreset.DAY,
            defaultWeather = WeatherPreset.CLEAR,
            skyTopHex = "#1D4ED8", horizonHex = "#93C5FD", groundHex = "#16A34A", accentHex = "#FBBF24",
            defaultProps = listOf(
                prop("Score Sign", PropType.SIGNPOST, -4.5f, -3.5f, "#1E40AF")
            ),
            tags = listOf("cricket", "stadium", "pitch", "india")
        ),
        ScenePackEntry(
            id = "football_ground",
            name = "Football Ground",
            description = "Vibrant turf stadium field framed by perimeter lamps and bright floodlights.",
            category = SceneCategory.SPORTS_RECREATION,
            basePreset = EnvironmentPreset.PARK,
            defaultLighting = LightingPreset.NIGHT,
            defaultWeather = WeatherPreset.CLEAR,
            skyTopHex = "#0F172A", horizonHex = "#1E3A8A", groundHex = "#15803D", accentHex = "#F8FAFC",
            defaultProps = listOf(
                prop("Floodlight", PropType.LAMP_POST, -5.0f, -3.8f),
                prop("Floodlight", PropType.LAMP_POST, 5.0f, -3.8f)
            ),
            tags = listOf("football", "soccer", "stadium", "turf")
        ),

        // --- 8. TRANSPORTATION ---
        ScenePackEntry(
            id = "train_station",
            name = "Railway Station",
            description = "Busy commuter platform with overhead canopy, yellow safety strip, and blue train.",
            category = SceneCategory.TRANSPORTATION,
            basePreset = EnvironmentPreset.TRAIN_STATION,
            defaultLighting = LightingPreset.SUNSET,
            defaultWeather = WeatherPreset.GOLDEN_HAZE,
            skyTopHex = "#1F2A44", horizonHex = "#5A6D8C", groundHex = "#4B5260", accentHex = "#F59E0B",
            tags = listOf("train", "railway", "station", "platform")
        ),
        ScenePackEntry(
            id = "metro_station",
            name = "Metro Station",
            description = "Modern underground-style metro platform with crisp lighting and sleek trains.",
            category = SceneCategory.TRANSPORTATION,
            basePreset = EnvironmentPreset.TRAIN_STATION,
            defaultLighting = LightingPreset.INDOOR,
            defaultWeather = WeatherPreset.CLEAR,
            skyTopHex = "#0F172A", horizonHex = "#1E293B", groundHex = "#CBD5E1", accentHex = "#06B6D4",
            tags = listOf("metro", "subway", "transit", "station")
        ),
        ScenePackEntry(
            id = "bus_station",
            name = "Bus Station",
            description = "Highway transit stop with shelter lamps, signage, and waiting benches.",
            category = SceneCategory.TRANSPORTATION,
            basePreset = EnvironmentPreset.HIGHWAY_BRIDGE,
            defaultLighting = LightingPreset.DAY,
            defaultWeather = WeatherPreset.CLOUDY,
            skyTopHex = "#334155", horizonHex = "#94A3B8", groundHex = "#475569", accentHex = "#F59E0B",
            defaultProps = listOf(
                prop("Stop Sign", PropType.SIGNPOST, -3.0f, -2.5f, "#F59E0B"),
                prop("Bench", PropType.BENCH, 2.5f, -2.2f, "#64748B")
            ),
            tags = listOf("bus", "stop", "transit", "station")
        ),

        // --- 9. EDUCATION ---
        ScenePackEntry(
            id = "school_campus",
            name = "School Campus",
            description = "Brick school building with front courtyard, flagpole, walkway, and shade trees.",
            category = SceneCategory.EDUCATION,
            basePreset = EnvironmentPreset.SCHOOL,
            defaultLighting = LightingPreset.DAY,
            defaultWeather = WeatherPreset.CLEAR,
            skyTopHex = "#2F67B8", horizonHex = "#8EC5F0", groundHex = "#42734A", accentHex = "#B55D4C",
            tags = listOf("school", "campus", "students", "education")
        ),
        ScenePackEntry(
            id = "classroom",
            name = "Classroom",
            description = "Classic bright classroom with green chalkboard, wall clock, desks, and windows.",
            category = SceneCategory.EDUCATION,
            basePreset = EnvironmentPreset.CLASSROOM,
            defaultLighting = LightingPreset.INDOOR,
            defaultWeather = WeatherPreset.CLEAR,
            skyTopHex = "#33415C", horizonHex = "#5C677D", groundHex = "#8F6B4E", accentHex = "#2E6F4E",
            tags = listOf("classroom", "teacher", "student", "chalkboard")
        ),
        ScenePackEntry(
            id = "library_hall",
            name = "Grand Library",
            description = "Quiet wood-lined study hall packed with colorful bookshelves and reading lamp.",
            category = SceneCategory.EDUCATION,
            basePreset = EnvironmentPreset.LIBRARY,
            defaultLighting = LightingPreset.INDOOR,
            defaultWeather = WeatherPreset.CLEAR,
            skyTopHex = "#2B1810", horizonHex = "#5C3A21", groundHex = "#6B4423", accentHex = "#10B981",
            tags = listOf("library", "books", "study", "school")
        ),

        // --- 10. SPECIAL ENVIRONMENTS ---
        ScenePackEntry(
            id = "custom_empty_stage",
            name = "Empty Studio Stage",
            description = "Clean dark minimal floor stage ideal for Procedural 3D Lab objects and promos.",
            category = SceneCategory.SPECIAL,
            basePreset = EnvironmentPreset.CUSTOM_EMPTY,
            defaultLighting = LightingPreset.NIGHT,
            defaultWeather = WeatherPreset.CLEAR,
            skyTopHex = "#121722", horizonHex = "#1D2434", groundHex = "#242B3B", accentHex = "#9B78FF",
            complexity = SceneComplexity.LOW,
            tags = listOf("empty", "stage", "studio", "minimal")
        )
    )

    fun allEntries(): List<ScenePackEntry> = BUILTIN_ENTRIES + customEntries

    fun register(entry: ScenePackEntry) {
        customEntries.removeAll { it.id == entry.id }
        customEntries.add(entry)
    }

    fun registerAll(entries: List<ScenePackEntry>) {
        entries.forEach { register(it) }
    }

    fun clearCustomEntries() {
        customEntries.clear()
    }

    fun findById(id: String): ScenePackEntry? = allEntries().firstOrNull { it.id == id }

    fun entriesByCategory(category: SceneCategory): List<ScenePackEntry> =
        allEntries().filter { it.category == category }

    fun filter(
        query: String,
        selectedCategory: SceneCategory?,
        filterMode: SceneFilterMode,
        favoriteIds: Set<String>,
        recentIds: List<String>
    ): List<ScenePackEntry> {
        val base = when (filterMode) {
            SceneFilterMode.ALL -> allEntries()
            SceneFilterMode.FAVORITES -> allEntries().filter { it.id in favoriteIds }
            SceneFilterMode.RECENT -> recentIds.mapNotNull { id -> findById(id) }
        }
        val byCat = if (selectedCategory != null) base.filter { it.category == selectedCategory } else base
        val q = query.trim().lowercase()
        if (q.isEmpty()) return byCat
        return byCat.filter { entry ->
            entry.name.lowercase().contains(q) ||
                entry.description.lowercase().contains(q) ||
                entry.category.displayName.lowercase().contains(q) ||
                entry.tags.any { it.lowercase().contains(q) }
        }
    }
}
