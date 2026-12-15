package com.example.model

import java.util.UUID

// --- Animation Style, Toon & Outline Rendering System ---

enum class AnimationStyle(val displayName: String, val shortLabel: String, val subtitle: String) {
    LOW_POLY_3D(
        "Stylized Low-Poly 3D",
        "Low-Poly 3D",
        "Exaggerated blocky proportions, soft gradient shading & crisp color contrast"
    ),
    LAYERED_2_5D(
        "2.5D Layered Cutout",
        "2.5D Layered",
        "Multi-plane storybook parallax depth with independent foreground & background layers"
    ),
    CEL_TOON_3D(
        "Cel-Shaded Toon 3D",
        "Cel Toon",
        "Stepped cartoon color bands, crisp highlights & bold dark ink outlines"
    ),
    NOODLE_RIG(
        "Noodle-Rig Shorts",
        "Noodle-Rig",
        "Flat-white deadpan heads, dark-brown outlines, pear bodies, noodle limbs & reaction bubbles"
    ),
    SOFT_SMOOTH_3D(
        "Soft Smooth 3D",
        "Soft Smooth",
        "Matte clay-like shading, warm soft shadows & subtle squash-and-stretch bounce physics"
    ),
    STOP_MOTION_12FPS(
        "Stop-Motion 12fps",
        "Stop-Motion",
        "Smooth camera with stepped 12 FPS character motion for a handcrafted claymation look"
    ),
    NEON_GLOW_3D(
        "Neon Glow 3D",
        "Neon Glow",
        "Deep twilight ambient light, luminous edge accents, glowing eyes & bloom highlights"
    )
}

data class StyleRenderConfig(
    val animationStyle: AnimationStyle = AnimationStyle.LOW_POLY_3D,
    val outlinesEnabled: Boolean = true,
    val outlineThickness: Float = 1.0f,
    val outlineColorHex: String = "#12151E",
    val toonShadingIntensity: Float = 0.55f,
    val shadowIntensity: Float = 0.48f,
    val lightingIntensity: Float = 1.0f,
    val flatShadingEnabled: Boolean = false,
    val parallaxStrength: Float = 1.0f,
    val motionQuantizeFps: Int = 0,
    val eyeBlinkEnabled: Boolean = true,
    val dynamicEyebrowsEnabled: Boolean = true,
    val idleBreathingEnabled: Boolean = true
)

// --- Scene-Wide Professional Color Palette System ---

enum class SceneColorPalette(
    val displayName: String,
    val subtitle: String,
    val swatchHexes: List<String>
) {
    DEFAULT(
        "Studio Default",
        "Original balanced scene colors",
        listOf("#4B86D6", "#5C6370", "#3C6EF2", "#FFD166")
    ),
    CARTOON_BRIGHT(
        "Cartoon Bright",
        "Vibrant primary cartoon pop for Reels & Shorts",
        listOf("#38A3F1", "#57CC5B", "#FF595E", "#FFCA3A")
    ),
    PASTEL_STORYBOOK(
        "Pastel Storybook",
        "Soft illustrated picture-book harmony",
        listOf("#A0C4FF", "#B9E3C6", "#FFADAD", "#FFE5A5")
    ),
    CINEMATIC_CONTRAST(
        "Cinematic Contrast",
        "Teal shadows & warm amber filmic highlights",
        listOf("#16283B", "#2F3E46", "#E07A5F", "#F2CC8F")
    ),
    NEON_NIGHT(
        "Neon Night",
        "Deep midnight indigo with cyan & magenta accents",
        listOf("#0B0D26", "#1A1F3C", "#00E5FF", "#FF2E93")
    ),
    WARM_SUNSET(
        "Warm Sunset",
        "Golden hour coral sky & rich terracotta shadows",
        listOf("#FF7B54", "#6B4F4B", "#FFB26B", "#FFD56F")
    ),
    COOL_BLUE(
        "Cool Blue",
        "Crisp arctic cobalt, slate & icy highlights",
        listOf("#1E3A5F", "#3D5A80", "#56CCF2", "#E0FBFC")
    ),
    FANTASY_WORLD(
        "Fantasy World",
        "Enchanted violet skies, emerald hills & golden glow",
        listOf("#4A2C7A", "#2E7D6B", "#C77DFF", "#FFD166")
    )
}

// --- Environments & Lighting ---

enum class EnvironmentPreset(
    val displayName: String,
    val category: String,
    val defaultLighting: LightingPreset,
    val scriptAliases: List<String> = emptyList()
) {
    MODERN_CITY("Modern City", "City", LightingPreset.DAY, listOf("modern city", "city")),
    TOWN_SQUARE("Town Square", "Town", LightingPreset.SUNSET, listOf("small town", "town", "town square")),
    VILLAGE("Village", "Town", LightingPreset.DAY, listOf("village", "rural")),
    SCHOOL("School", "School", LightingPreset.DAY, listOf("school", "campus")),
    CLASSROOM("Classroom", "School", LightingPreset.INDOOR, listOf("classroom", "class")),
    OFFICE("Office", "Indoor", LightingPreset.INDOOR, listOf("office")),
    PARK("Park", "Outdoor", LightingPreset.DAY, listOf("park", "garden")),
    BASKETBALL_COURT("Basketball Court", "Outdoor", LightingPreset.SUNSET, listOf("basketball court", "basketball", "court")),
    HOUSE_INTERIOR("House Interior", "Indoor", LightingPreset.INDOOR, listOf("house interior", "house", "living room")),
    CITY_STREET("Street", "City", LightingPreset.NIGHT, listOf("city street", "street", "road")),
    SHOP("Shop", "Indoor", LightingPreset.INDOOR, listOf("shop", "store", "market")),
    MOUNTAIN("Mountain", "Outdoor", LightingPreset.DAY, listOf("mountain", "mountains", "hills")),
    POLICE_STATION("Police Station", "City", LightingPreset.DAY, listOf("police station", "police")),
    MANSION("Mansion", "Town", LightingPreset.SUNSET, listOf("mansion", "manor")),
    INDOOR_ROOM("Indoor Room", "Indoor", LightingPreset.INDOOR, listOf("indoor room", "room")),
    CUSTOM_EMPTY("Custom Empty", "Custom", LightingPreset.DAY, listOf("custom empty", "empty", "stage")),
    TRAIN_STATION("Train Station", "City", LightingPreset.DAY, listOf("train station", "station", "railway", "platform")),
    BUSY_BAZAAR("Busy Bazaar", "Town", LightingPreset.SUNSET, listOf("bazaar", "busy bazaar", "market stall")),
    HOSPITAL_WARD("Hospital Ward", "Indoor", LightingPreset.INDOOR, listOf("hospital", "hospital ward", "clinic")),
    COURTROOM("Courtroom", "Indoor", LightingPreset.INDOOR, listOf("courtroom", "court", "judge")),
    BANK_VAULT("Bank & Vault", "City", LightingPreset.INDOOR, listOf("bank", "vault", "bank vault")),
    SHOPPING_MALL("Shopping Mall", "Indoor", LightingPreset.INDOOR, listOf("mall", "shopping mall")),
    CAFE_BAKERY("Cafe & Bakery", "Indoor", LightingPreset.INDOOR, listOf("cafe", "bakery", "coffee shop")),
    TV_NEWS_STUDIO("TV News Studio", "Indoor", LightingPreset.INDOOR, listOf("news studio", "tv studio", "studio")),
    SCIENCE_LAB("Science Lab", "Indoor", LightingPreset.INDOOR, listOf("lab", "science lab", "laboratory")),
    LIBRARY("Library", "Indoor", LightingPreset.INDOOR, listOf("library", "books")),
    COZY_BEDROOM("Cozy Bedroom", "Indoor", LightingPreset.INDOOR, listOf("bedroom", "cozy bedroom")),
    MODERN_KITCHEN("Modern Kitchen", "Indoor", LightingPreset.INDOOR, listOf("kitchen", "modern kitchen")),
    PARK_FOUNTAIN("Park & Fountain", "Town", LightingPreset.DAY, listOf("fountain", "park fountain")),
    FOREST_CAMPFIRE("Forest & Campfire", "Nature", LightingPreset.NIGHT, listOf("forest", "campfire", "woods", "camp")),
    MOUNTAIN_WATERFALL("Mountain Waterfall", "Nature", LightingPreset.DAY, listOf("waterfall", "river")),
    BEACH_PIER("Beach & Pier", "Nature", LightingPreset.SUNSET, listOf("beach", "pier", "ocean", "shore")),
    DESERT_RUINS("Desert & Ruins", "Nature", LightingPreset.SUNSET, listOf("desert", "ruins", "sand dunes")),
    VILLAGE_FARM("Village Farm", "Town", LightingPreset.DAY, listOf("farm", "barn", "village farm")),
    HIGHWAY_BRIDGE("Highway & Bridge", "City", LightingPreset.SUNSET, listOf("highway", "bridge")),
    CYBERPUNK_ALLEY("Cyberpunk Alley", "Action & Sci-Fi", LightingPreset.NIGHT, listOf("cyberpunk", "neon alley", "alley")),
    MEDIEVAL_CASTLE("Medieval Castle", "Action & Sci-Fi", LightingPreset.SUNSET, listOf("castle", "medieval castle", "throne")),
    SPACESHIP_BRIDGE("Spaceship Bridge", "Action & Sci-Fi", LightingPreset.NIGHT, listOf("spaceship", "spaceship bridge", "starship"));

    companion object {
        fun fromScriptName(raw: String): EnvironmentPreset? {
            val normalized = raw.trim().lowercase().replace("_", " ").replace("-", " ")
            return entries.firstOrNull { env ->
                env.displayName.lowercase() == normalized ||
                    env.name.lowercase().replace("_", " ") == normalized ||
                    env.scriptAliases.any { it == normalized }
            }
        }
    }
}

enum class LightingPreset(val displayName: String) {
    DAY("Day"),
    SUNSET("Sunset"),
    NIGHT("Night"),
    OVERCAST("Overcast"),
    INDOOR("Indoor");

    companion object {
        fun fromScriptName(raw: String): LightingPreset? {
            val n = raw.trim().lowercase()
            return entries.firstOrNull { it.displayName.lowercase() == n || it.name.lowercase() == n }
        }
    }
}

enum class WeatherPreset(val displayName: String) {
    CLEAR("Clear"),
    CLOUDY("Cloudy"),
    OVERCAST("Overcast"),
    RAIN("Rain"),
    SNOW("Snow"),
    FOG("Fog"),
    GOLDEN_HAZE("Golden Haze"),
    NIGHT_MIST("Night Mist")
}

data class LightingConfig(
    val preset: LightingPreset = LightingPreset.SUNSET,
    val ambientIntensity: Float = 0.58f,
    val directionalIntensity: Float = 0.96f,
    val shadowIntensity: Float = 0.45f,
    val fogDensity: Float = 0.014f,
    val weather: WeatherPreset = WeatherPreset.GOLDEN_HAZE,
    val skyColorHex: String = "#2A2444",
    val skyTopColorHex: String? = null,
    val groundColorHex: String? = null,
    val backgroundColorHex: String? = null
)

enum class PropType(val displayName: String) {
    BENCH("Park Bench"),
    LAMP_POST("Street Lamp"),
    TREE("Blocky Tree"),
    CRATE("Wood Crate"),
    TABLE("Cafe Table"),
    CHAIR("Chair"),
    SIGNPOST("Signpost"),
    BARREL("Barrel"),
    CAR_BLOCK("Voxel Car"),
    FOUNTAIN("Plaza Fountain")
}

data class SceneProp(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: PropType,
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = 0f,
    val rotationY: Float = 0f,
    val scale: Float = 1f,
    val colorHex: String = "#8B6F47"
)

// --- Character Visual & Proportion Upgrade ---

enum class CharacterPresetType(val displayName: String) {
    MALE("Male"),
    FEMALE("Female"),
    BUSINESS("Business"),
    STUDENT("Student"),
    POLICE("Police"),
    VILLAGER("Villager"),
    ANIMAL("Animal"),
    CUSTOM("Custom")
}

enum class CharacterSpecies(val displayName: String, val isAnimal: Boolean = true) {
    HUMAN("Human", isAnimal = false),
    DOG("Dog"),
    CAT("Cat"),
    LION("Lion"),
    TIGER("Tiger"),
    ELEPHANT("Elephant"),
    HORSE("Horse"),
    COW("Cow"),
    SHEEP("Sheep"),
    GOAT("Goat"),
    PIG("Pig"),
    MONKEY("Monkey"),
    BEAR("Bear"),
    RABBIT("Rabbit"),
    DEER("Deer"),
    FOX("Fox"),
    WOLF("Wolf"),
    PANDA("Panda"),
    GIRAFFE("Giraffe"),
    ZEBRA("Zebra"),
    DUCK("Duck"),
    CHICKEN("Chicken"),
    EAGLE("Eagle"),
    PENGUIN("Penguin"),
    OWL("Owl"),
    FROG("Frog"),
    TURTLE("Turtle")
}

enum class RigType(val id: String, val displayName: String) {
    HUMANOID_R15("humanoid_r15", "Humanoid R15"),
    MONKEY("monkey", "Monkey"),
    QUADRUPED("quadruped", "Quadruped"),
    BIRD("bird", "Bird"),
    VEHICLE("vehicle", "Vehicle");

    companion object {
        fun fromSpecies(species: CharacterSpecies): RigType = when (species) {
            CharacterSpecies.HUMAN -> HUMANOID_R15
            CharacterSpecies.MONKEY -> MONKEY
            CharacterSpecies.DUCK,
            CharacterSpecies.CHICKEN,
            CharacterSpecies.EAGLE,
            CharacterSpecies.PENGUIN,
            CharacterSpecies.OWL -> BIRD
            else -> QUADRUPED
        }

        fun fromId(raw: String?): RigType? {
            if (raw.isNullOrBlank()) return null
            val n = raw.trim().lowercase().replace("-", "_").replace(" ", "_")
            return entries.firstOrNull { it.id == n || it.name.lowercase() == n }
        }
    }
}

enum class HeadProportionPreset(val displayName: String, val headScale: Float) {
    STANDARD("Stylized", 1.10f),
    CARTOON_BIG("Cartoon Big", 1.28f),
    HEROIC("Heroic", 0.96f),
    COMPACT("Compact", 0.88f)
}

enum class BodyProportionPreset(val displayName: String, val torsoWidth: Float, val limbLength: Float) {
    BALANCED("Balanced", 1.0f, 1.0f),
    CUTE_SHORT("Cute", 0.96f, 0.86f),
    ATHLETIC("Athletic", 1.18f, 1.08f),
    TALL_SLIM("Slim", 0.86f, 1.14f)
}

enum class EyeStyle(val displayName: String) {
    LARGE_CARTOON("Cartoon Glint"),
    CLASSIC("Classic Block"),
    EXPRESSIVE("Wide Expressive"),
    DOT("Minimal Dot")
}

enum class MouthStyle(val displayName: String) {
    SMILE_BAR("Cartoon"),
    BLOCKY("Classic Block"),
    COMPACT("Compact"),
    BOLD("Wide Bold")
}

enum class OutfitColorPreset(
    val displayName: String,
    val shirtHex: String,
    val pantsHex: String,
    val shoesHex: String,
    val accentHex: String
) {
    HERO_COBALT("Hero Cobalt", "#3C6EF2", "#222E46", "#151922", "#FFD166"),
    STREET_CRIMSON("Street Red", "#D9435A", "#252C3C", "#161922", "#FFE28A"),
    SUNSET_GOLD("Sunset Gold", "#F08C3A", "#2F364A", "#1C202B", "#FFF1C9"),
    EMERALD_CREW("Emerald Crew", "#2BB673", "#1F2D3A", "#131920", "#9BF6FF"),
    PASTEL_LAVENDER("Pastel Pop", "#9B78FF", "#3A4466", "#23293D", "#FFCAD4"),
    SCHOOL_NAVY("School Navy", "#284B8C", "#2A3142", "#171B24", "#FF6B6B"),
    NEON_CYBER("Neon Cyber", "#00B8D9", "#181C30", "#0E1120", "#FF2E93"),
    EARTH_RANGER("Village Earth", "#C97B4B", "#4A3C31", "#261E19", "#E9C46A")
}

// --- Pose & Animation Library ---

enum class AnimationEasing(val displayName: String) {
    EASE_IN_OUT("Ease In/Out"),
    SNAPPY_CARTOON("Snappy Cartoon"),
    HOLD("Hold Pose"),
    LINEAR("Linear")
}

enum class AnimationState(val displayName: String, val scriptAliases: List<String>) {
    IDLE("Idle", listOf("idle", "wait", "stop")),
    WALK("Walk", listOf("walk", "walking", "walks", "stroll", "strolling")),
    RUN("Run", listOf("run", "running", "runs", "sprint", "sprinting", "sprints", "dash", "dashing", "flee", "fleeing", "flees", "chase", "chasing")),
    JUMP("Jump", listOf("jump", "jumping", "jumps", "leap", "leaping", "leaps", "hop", "hopping", "bound")),
    SNATCH("Snatch", listOf("snatch", "snatching", "snatches", "grab", "grabbing", "grabs", "steal", "stealing", "steals", "swipe")),
    TALK("Talk", listOf("talk", "talking", "speak", "speaking")),
    WAVING("Wave", listOf("waving", "wave", "greet")),
    POINTING("Point", listOf("pointing", "point")),
    SITTING("Sit", listOf("sitting", "sit")),
    STANDING("Stand", listOf("standing", "stand")),
    SHOCKED("Surprised", listOf("shocked", "surprised", "gasp", "scared")),
    HAPPY("Happy", listOf("happy", "smile", "joy")),
    SAD("Sad", listOf("sad", "cry", "depressed")),
    THINKING("Thinking", listOf("thinking", "think", "ponder")),
    CELEBRATE("Celebrate", listOf("celebrate", "cheer", "victory")),
    LOOK_LEFT("Look Left", listOf("look left", "look_left")),
    LOOK_RIGHT("Look Right", listOf("look right", "look_right")),
    ANGRY("Angry", listOf("angry", "mad", "furious", "rage", "shout", "shouting", "shouts", "yell", "yelling", "yells")),
    CONFUSED("Confused", listOf("confused", "puzzled")),
    CONFIDENT("Confident", listOf("confident", "boss", "proud", "heroic"));

    companion object {
        fun fromScriptName(raw: String): AnimationState? {
            val n = raw.trim().lowercase().replace("_", " ").replace("-", " ")
            return entries.firstOrNull { anim ->
                anim.displayName.lowercase() == n ||
                    anim.name.lowercase().replace("_", " ") == n ||
                    anim.scriptAliases.any { it == n }
            }
        }
    }
}

data class PoseSequenceStep(
    val animation: AnimationState,
    val expression: FacialExpression? = null,
    val durationSec: Float = 1.4f,
    val easing: AnimationEasing = AnimationEasing.SNAPPY_CARTOON,
    val intensity: Float = 1.0f,
    val holdPose: Boolean = false
)

data class PoseSequencePreset(
    val id: String,
    val name: String,
    val description: String,
    val steps: List<PoseSequenceStep>
)

enum class FacialExpression(val displayName: String) {
    NEUTRAL("Neutral"),
    HAPPY("Happy"),
    ANGRY("Angry"),
    SAD("Sad"),
    SHOCKED("Surprised"),
    CONFUSED("Thinking"),
    CONFIDENT("Confident");

    companion object {
        fun fromScriptName(raw: String): FacialExpression? {
            val n = raw.trim().lowercase()
            return entries.firstOrNull {
                it.displayName.lowercase() == n ||
                    it.name.lowercase() == n ||
                    (n == "surprised" && it == SHOCKED) ||
                    (n == "thinking" && it == CONFUSED)
            }
        }
    }
}

enum class ReactionBubbleType(
    val displayName: String,
    val symbol: String,
    val scriptAliases: List<String> = emptyList()
) {
    NONE("None", "", listOf("none", "off", "clear")),
    EXCLAMATION("Alert (!)", "!", listOf("!", "exclamation", "alert", "shock", "bang", "surprised")),
    QUESTION("Confused (?)", "?", listOf("?", "question", "confused", "huh", "what", "thinking")),
    DOUBLE_EXCLAMATION("Panic (!!)", "!!", listOf("!!", "double exclamation", "double_exclamation", "panic", "omg")),
    HEART("Love", "❤️", listOf("heart", "love", "cute", "adore", "hearts")),
    LAUGH("Laugh", "😂", listOf("laugh", "lol", "haha", "funny", "laughing")),
    ANGER("Anger", "💢", listOf("anger", "angry", "mad", "vein", "furious")),
    SWEAT("Sweat", "💧", listOf("sweat", "nervous", "oops", "awkward", "drop")),
    IDEA("Idea", "💡", listOf("idea", "bulb", "aha", "eureka", "smart")),
    SPARKLES("Sparkles", "✨", listOf("sparkle", "sparkles", "shine", "magic", "wow"));

    companion object {
        fun fromScriptName(raw: String?): ReactionBubbleType? {
            if (raw.isNullOrBlank()) return null
            val n = raw.trim().lowercase().replace("_", " ").replace("-", " ")
            return entries.firstOrNull { b ->
                b.symbol == n ||
                    b.displayName.lowercase() == n ||
                    b.name.lowercase().replace("_", " ") == n ||
                    b.scriptAliases.any { it.replace("_", " ") == n }
            }
        }
    }
}

enum class HairStyle(val displayName: String) {
    SHORT("Short"),
    SPIKY("Spiky"),
    LONG("Long"),
    BOB("Bob"),
    CAP("Cap"),
    HELMET("Police Cap"),
    BALD("Bald"),
    PONYTAIL("Ponytail"),
    CURLY("Curly / Afro"),
    SIDE_PART("Side Part"),
    BUNS("Twin Buns"),
    TURBAN("Turban / Pagdi"),
    HEADBAND("Headband"),
    HOOD_UP("Hood Up")
}

enum class AccessoryType(val displayName: String) {
    NONE("None"),
    GLASSES("Glasses"),
    SUNGLASSES("Sunglasses"),
    CROWN("Crown"),
    BADGE("Badge"),
    BACKPACK("Backpack"),
    TIE("Necktie"),
    HAT("Fedora Hat"),
    SCARF("Scarf / Dupatta"),
    BOWTIE("Bowtie"),
    WATCH("Watch / Bracelet"),
    HEADPHONES("Headphones"),
    EARRINGS("Earrings"),
    FACE_MASK("Face Mask"),
    BELT("Utility Belt"),
    SHOULDER_BAG("Shoulder Bag")
}

enum class CharacterVoiceSource(val displayName: String) {
    UPLOADED("Uploaded Audio"),
    TTS_OFFLINE("On-Device TTS")
}

enum class VoiceGender(val displayName: String, val neuralHindiVoiceId: String) {
    AUTO("Auto", "hi-IN-MadhurNeural"),
    MALE("Male (Madhur)", "hi-IN-MadhurNeural"),
    FEMALE("Female (Swara)", "hi-IN-SwaraNeural")
}

data class CharacterVoiceProfile(
    val source: CharacterVoiceSource = CharacterVoiceSource.TTS_OFFLINE,
    val voiceAssetId: String? = null,
    val ttsVoiceName: String? = null,
    val ttsLanguageTag: String = "en-US",
    val voiceGender: VoiceGender = VoiceGender.AUTO,
    val ttsPitch: Float = 1.0f,
    val ttsSpeechRate: Float = 1.0f,
    val lastDialogueText: String = ""
)

data class CharacterProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val alias: String = "",
    val presetType: CharacterPresetType = CharacterPresetType.CUSTOM,
    val species: CharacterSpecies = CharacterSpecies.HUMAN,
    val rigType: RigType = RigType.HUMANOID_R15,
    val aliases: List<String> = emptyList(),
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = 0f,
    val rotationY: Float = 0f,
    val scale: Float = 1f,
    val headScale: Float = 1.10f,
    val torsoWidth: Float = 1f,
    val limbLength: Float = 1f,
    val skinColorHex: String = "#E8B892",
    val hairColorHex: String = "#231F20",
    val eyeColorHex: String = "#1B2430",
    val shirtColorHex: String = "#3A5AFE",
    val pantsColorHex: String = "#253042",
    val shoesColorHex: String = "#171B24",
    val accessoryColorHex: String = "#F2B85B",
    val accentColorHex: String = "#FFD166",
    val hairStyle: HairStyle = HairStyle.SHORT,
    val accessory: AccessoryType = AccessoryType.NONE,
    val accessories: List<AccessoryType> = emptyList(),
    val outfitTop: OutfitTopStyle = OutfitTopStyle.T_SHIRT,
    val outfitBottom: OutfitBottomStyle = OutfitBottomStyle.JEANS,
    val shoeStyle: ShoeStyle = ShoeStyle.SNEAKERS,
    val heldProp: HeldPropType = HeldPropType.NONE,
    val eyeStyle: EyeStyle = EyeStyle.LARGE_CARTOON,
    val mouthStyle: MouthStyle = MouthStyle.SMILE_BAR,
    val defaultAnimation: AnimationState = AnimationState.IDLE,
    val animationSpeed: Float = 1f,
    val expression: FacialExpression = FacialExpression.NEUTRAL,
    val reactionBubble: ReactionBubbleType = ReactionBubbleType.NONE,
    val voiceProfile: CharacterVoiceProfile = CharacterVoiceProfile(),
    val visible: Boolean = true
) {
    val resolvedRigType: RigType
        get() = if (rigType == RigType.HUMANOID_R15 && species != CharacterSpecies.HUMAN) {
            RigType.fromSpecies(species)
        } else {
            rigType
        }

    /**
     * Merges legacy single [accessory] with the new multi-accessory [accessories] list
     * so existing projects stay backward-compatible while allowing layered fashion.
     */
    val resolvedAccessories: List<AccessoryType>
        get() = buildList {
            if (accessory != AccessoryType.NONE) add(accessory)
            for (item in accessories) {
                if (item != AccessoryType.NONE && item !in this) add(item)
            }
        }
}

// --- Cinematic Camera System ---

enum class CameraPreset(val displayName: String, val scriptAliases: List<String>) {
    WIDE("Wide Establishing", listOf("wide", "wide shot", "ws", "wide establishing", "wide establishing shot", "two-shot", "two shot", "2-shot")),
    CLOSE_UP("Close-Up", listOf("close-up", "close up", "closeup", "cu")),
    DRAMATIC_LOW_ANGLE("Dramatic Low Angle", listOf("low angle", "dramatic low angle", "hero angle", "low angle push-in", "low-angle push-in", "low push in")),
    HIGH_ANGLE("High Angle", listOf("high angle", "top angle", "bird eye")),
    CHARACTER_FOLLOW("Character Follow", listOf("character follow", "follow character")),
    MEDIUM("Medium", listOf("medium", "medium shot", "ms")),
    MEDIUM_CLOSE_UP("Medium Close-up", listOf("medium close-up", "medium close up", "mcu")),
    EXTREME_WIDE("Extreme Wide", listOf("extreme wide", "ews")),
    EXTREME_CLOSE_UP("Extreme Close-up", listOf("extreme close-up", "extreme close up", "ecu")),
    OVER_THE_SHOULDER("Over-the-Shoulder", listOf("over-the-shoulder", "over the shoulder", "ots")),
    POV("Point of View", listOf("point of view", "pov")),
    TRACKING_SHOT("Tracking Shot", listOf("tracking", "tracking shot", "follow")),
    ESTABLISHING_SHOT("Establishing Shot", listOf("establishing", "establishing shot")),
    WHIP_PAN("Whip Pan", listOf("whip pan", "whip_pan", "whip", "swish pan", "snap pan")),
    DOLLY_ZOOM("Dolly Zoom", listOf("dolly zoom", "dolly_zoom", "vertigo", "vertigo effect", "zolly", "hitchcock")),
    CRANE_DOWN("Crane Down", listOf("crane down", "crane_down", "crane", "crane establish", "jib down")),
    DUTCH_TILT("Dutch Tilt", listOf("dutch tilt", "dutch_tilt", "dutch", "canted", "tilted"));

    companion object {
        fun fromScriptName(raw: String): CameraPreset? {
            val n = raw.trim().lowercase().replace("_", " ")
            return entries.firstOrNull { preset ->
                preset.displayName.lowercase() == n ||
                    preset.name.lowercase().replace("_", " ") == n ||
                    preset.scriptAliases.any { it == n }
            }
        }
    }
}

enum class CameraMovement(val displayName: String, val scriptAliases: List<String> = emptyList()) {
    STATIC("Static", listOf("static", "static camera")),
    SLOW_PUSH_IN("Slow Push-In", listOf("slow push-in", "slow push in", "push in", "quick push-in", "quick push in", "fast push-in")),
    SLOW_PULL_OUT("Slow Pull-Out", listOf("slow pull-out", "slow pull out", "pull out", "slow pull-back", "slow pull back", "pull back", "pull-back")),
    PAN_LEFT_TO_RIGHT("Left-to-Right Pan", listOf("left-to-right pan", "left to right pan", "slow pan", "pan", "gentle pan")),
    PAN_RIGHT_TO_LEFT("Right-to-Left Pan", listOf("right-to-left pan", "right to left pan")),
    ORBIT("Orbit", listOf("orbit")),
    FOLLOW_CHARACTER("Character Follow", listOf("follow character", "character follow")),
    ZOOM_IN("Zoom In", listOf("zoom in")),
    ZOOM_OUT("Zoom Out", listOf("zoom out")),
    PAN_LEFT("Pan Left", listOf("pan left")),
    PAN_RIGHT("Pan Right", listOf("pan right")),
    TILT_UP("Tilt Up", listOf("tilt up")),
    TILT_DOWN("Tilt Down", listOf("tilt down")),
    DOLLY_IN("Dolly In", listOf("dolly in")),
    DOLLY_OUT("Dolly Out", listOf("dolly out")),
    WHIP_PAN("Whip Pan", listOf("whip pan", "whip_pan", "whip", "swish pan", "snap pan")),
    DOLLY_ZOOM("Dolly Zoom", listOf("dolly zoom", "dolly_zoom", "vertigo", "vertigo effect", "zolly")),
    CRANE_DOWN("Crane Down", listOf("crane down", "crane_down", "crane", "jib down")),
    DUTCH_TILT("Dutch Tilt", listOf("dutch tilt", "dutch_tilt", "dutch", "canted"));

    companion object {
        fun fromScriptName(raw: String): CameraMovement? {
            val n = raw.trim().lowercase().replace("_", " ").replace("-", " ")
            return entries.firstOrNull { move ->
                move.displayName.lowercase().replace("-", " ") == n ||
                    move.name.lowercase().replace("_", " ") == n ||
                    move.scriptAliases.any { it.replace("-", " ") == n }
            }
        }
    }
}

data class CameraConfig(
    val preset: CameraPreset = CameraPreset.WIDE,
    val movement: CameraMovement = CameraMovement.STATIC,
    val targetCharacterName: String? = null,
    val orbitYawDeg: Float = 0f,
    val orbitPitchDeg: Float = 14f,
    val distance: Float = 8.5f,
    val fov: Float = 48f,
    val speed: Float = 1.0f,
    val zoom: Float = 1.0f,
    val durationSec: Float = 3.0f
)

enum class TrackType(val displayName: String) {
    SCENE("Scene"),
    CAMERA("Camera"),
    CHARACTER("Character"),
    DIALOGUE("Dialogue"),
    VFX("VFX"),
    SFX("SFX"),
    MUSIC("Music"),
    SUBTITLE("Subtitle"),
    TRANSITION("Transition")
}

enum class VfxType(val displayName: String, val scriptAliases: List<String>) {
    DUST("Dust Puffs", listOf("dust", "dust puff", "dust puffs", "dust_puffs", "smoke", "puff")),
    SWEAT("Sweat Drops", listOf("sweat", "sweat drop", "sweat drops", "sweat_drop", "nervous")),
    SPEED_LINES("Speed Lines", listOf("speed lines", "speed_lines", "speedlines", "dash", "motion lines", "anime lines")),
    SPARKS("Sparks", listOf("sparks", "spark", "flash", "electric", "impact"));

    companion object {
        fun fromScriptName(raw: String): VfxType? {
            val n = raw.trim().lowercase().replace("_", " ").replace("-", " ")
            return entries.firstOrNull { vfx ->
                vfx.displayName.lowercase() == n ||
                    vfx.name.lowercase().replace("_", " ") == n ||
                    vfx.scriptAliases.any { it.replace("_", " ") == n }
            }
        }
    }
}

enum class TransitionType(val displayName: String) {
    CUT("Cut"),
    FADE("Fade"),
    DIP_BLACK("Dip to Black")
}

data class TimelineEvent(
    val id: String = UUID.randomUUID().toString(),
    val trackType: TrackType,
    val label: String,
    val startTimeSec: Float,
    val durationSec: Float,
    val characterName: String? = null,
    val animation: AnimationState? = null,
    val expression: FacialExpression? = null,
    val easing: AnimationEasing = AnimationEasing.EASE_IN_OUT,
    val movementIntensity: Float = 1.0f,
    val holdPose: Boolean = false,
    val targetX: Float? = null,
    val targetY: Float? = null,
    val targetZ: Float? = null,
    val environment: EnvironmentPreset? = null,
    val lighting: LightingPreset? = null,
    val cameraPreset: CameraPreset? = null,
    val cameraMovement: CameraMovement? = null,
    val cameraTarget: String? = null,
    val cameraSpeed: Float = 1.0f,
    val cameraZoom: Float = 1.0f,
    val cameraRotationDeg: Float = 0f,
    val cameraFov: Float? = null,
    val audioFileName: String? = null,
    val subtitleText: String? = null,
    val vfxType: VfxType? = null,
    val reactionBubble: ReactionBubbleType? = null,
    val sfxPreset: String? = null,
    val transitionType: TransitionType? = null,
    val heldItem: String? = null,
    val sceneCharacters: List<String> = emptyList(),
    val volume: Float = 1f,
    val sourceLine: Int = 0
) {
    val endTimeSec: Float get() = startTimeSec + durationSec
}

enum class AudioCategory(val displayName: String) {
    VOICE("Voice"),
    SFX("SFX"),
    MUSIC("Music")
}

data class WordTiming(
    val word: String,
    val startMs: Long,
    val endMs: Long,
    val charStart: Int = 0,
    val charEnd: Int = 0
)

data class AudioAsset(
    val id: String = UUID.randomUUID().toString(),
    val fileName: String,
    val displayName: String,
    val category: AudioCategory,
    val localFilePath: String,
    val durationSec: Float = 2.5f,
    val durationMs: Long = 0L, // Exact trimmed audio duration in milliseconds
    val volume: Float = 1.0f,
    val playbackSpeed: Float = 1.0f,
    val startOffsetSec: Float = 0f,
    val trimStartSec: Float = 0f,
    val trimEndSec: Float = 0f, // 0 means full length
    val fadeInSec: Float = 0.05f,
    val fadeOutSec: Float = 0.08f,
    val muted: Boolean = false,
    val solo: Boolean = false,
    val assignedCharacterId: String? = null,
    val isTtsGenerated: Boolean = false,
    val generatedDialogueText: String? = null,
    val resolvedVoiceId: String? = null,
    val waveformPeaks: List<Float> = emptyList(),
    val amplitudeEnvelope: List<Float> = emptyList(), // 30 Hz (33ms) RMS samples for tight lip-sync
    val envelopeFps: Int = 20, // Legacy clips default to 20 Hz; newly analyzed clips store 30 Hz
    val wordTimings: List<WordTiming> = emptyList()
) {
    val exactDurationSec: Float
        get() = if (durationMs > 0L) durationMs / 1000f else durationSec

    val effectiveDurationSec: Float
        get() {
            val baseDur = exactDurationSec
            val end = if (trimEndSec > trimStartSec && trimEndSec <= baseDur) trimEndSec else baseDur
            return ((end - trimStartSec) / playbackSpeed.coerceIn(0.5f, 2f)).coerceAtLeast(0.15f)
        }
}

data class LipSyncSettings(
    val enabled: Boolean = true,
    val sensitivity: Float = 1.35f,
    val silenceThreshold: Float = 0.08f,
    val pauseBufferSec: Float = 0.25f
)

enum class SubtitleFontChoice(val displayName: String) {
    INTER("Inter / Sans"),
    DEVANAGARI("Noto Sans Devanagari (Hindi)"),
    GUJARATI("Noto Sans Gujarati"),
    MONO("JetBrains Mono")
}

enum class SubtitleAlignment(val displayName: String) {
    LEFT("Left"),
    CENTER("Center"),
    RIGHT("Right")
}

data class SubtitleStyle(
    val visible: Boolean = true,
    val font: SubtitleFontChoice = SubtitleFontChoice.DEVANAGARI,
    val fontSizeSp: Float = 18f,
    val textColorHex: String = "#FFFFFF",
    val bgColorHex: String = "#B80B0D12",
    val outlineEnabled: Boolean = true,
    val shadowEnabled: Boolean = true,
    val alignment: SubtitleAlignment = SubtitleAlignment.CENTER,
    val bottomMarginFraction: Float = 0.14f,
    val maxWidthFraction: Float = 0.88f,
    val lineSpacing: Float = 1.25f
)

data class LanguageVersion(
    val code: String,
    val displayName: String,
    val scriptText: String
)

enum class VideoQualityTier(
    val label: String,
    val shortBadge: String,
    val recommendedBitrateMbps: Float
) {
    HD_720P("HD 720p", "720p", 6f),
    FHD_1080P("Full HD 1080p", "1080p", 12f),
    QHD_2K("2K QHD", "2K", 22f),
    UHD_4K("4K UHD", "4K", 36f)
}

enum class ResolutionPreset(
    val displayName: String,
    val width: Int,
    val height: Int,
    val aspectLabel: String,
    val qualityTier: VideoQualityTier
) {
    HD_720_1280("720 × 1280 (9:16 Reels HD)", 720, 1280, "9:16", VideoQualityTier.HD_720P),
    FHD_1080_1920("1080 × 1920 (9:16 Reels FHD)", 1080, 1920, "9:16", VideoQualityTier.FHD_1080P),
    QHD_1440_2560("1440 × 2560 (9:16 Reels 2K)", 1440, 2560, "9:16", VideoQualityTier.QHD_2K),
    UHD_2160_3840("2160 × 3840 (9:16 Reels 4K)", 2160, 3840, "9:16", VideoQualityTier.UHD_4K),
    HD_1280_720("1280 × 720 (16:9 YouTube HD)", 1280, 720, "16:9", VideoQualityTier.HD_720P),
    FHD_1920_1080("1920 × 1080 (16:9 YouTube FHD)", 1920, 1080, "16:9", VideoQualityTier.FHD_1080P),
    QHD_2560_1440("2560 × 1440 (16:9 YouTube 2K)", 2560, 1440, "16:9", VideoQualityTier.QHD_2K),
    UHD_3840_2160("3840 × 2160 (16:9 YouTube 4K)", 3840, 2160, "16:9", VideoQualityTier.UHD_4K),
    SQ_1080_1080("1080 × 1080 (1:1 Square FHD)", 1080, 1080, "1:1", VideoQualityTier.FHD_1080P),
    SQ_2160_2160("2160 × 2160 (1:1 Square 4K)", 2160, 2160, "1:1", VideoQualityTier.UHD_4K);

    val aspectRatio: Float get() = width.toFloat() / height.toFloat()

    companion object {
        fun forAspectAndTier(aspectLabel: String, tier: VideoQualityTier): ResolutionPreset {
            return entries.firstOrNull { it.aspectLabel == aspectLabel && it.qualityTier == tier }
                ?: when (aspectLabel) {
                    "16:9" -> when (tier) {
                        VideoQualityTier.HD_720P -> HD_1280_720
                        VideoQualityTier.FHD_1080P -> FHD_1920_1080
                        VideoQualityTier.QHD_2K -> QHD_2560_1440
                        VideoQualityTier.UHD_4K -> UHD_3840_2160
                    }
                    "1:1" -> if (tier == VideoQualityTier.UHD_4K || tier == VideoQualityTier.QHD_2K) SQ_2160_2160 else SQ_1080_1080
                    else -> when (tier) {
                        VideoQualityTier.HD_720P -> HD_720_1280
                        VideoQualityTier.FHD_1080P -> FHD_1080_1920
                        VideoQualityTier.QHD_2K -> QHD_1440_2560
                        VideoQualityTier.UHD_4K -> UHD_2160_3840
                    }
                }
        }
    }
}

enum class PreviewQuality(val displayName: String, val renderScale: Float, val summary: String) {
    LOW("Low", 0.65f, "Minimal lighting, flat materials, basic outlines & fastest mobile FPS"),
    MEDIUM("Balanced", 0.85f, "Toon materials, moderate lighting, soft shadows & crisp outlines"),
    HIGH("High", 1.0f, "Rich lighting, specular cartoon highlights, full props & sharp outlines")
}

data class ExportSettings(
    val resolution: ResolutionPreset = ResolutionPreset.FHD_1080_1920,
    val fps: Int = 30,
    val videoBitrateMbps: Float = 12f,
    val audioBitrateKbps: Int = 192,
    val burnSubtitles: Boolean = true,
    val includeMusic: Boolean = true,
    val musicVolume: Float = 0.45f,
    val outputFileName: String = "story_reel_export"
)

enum class DiagnosticSeverity {
    ERROR,
    WARNING
}

data class ScriptDiagnostic(
    val lineNumber: Int,
    val severity: DiagnosticSeverity,
    val message: String,
    val snippet: String = ""
)

data class StoryProject(
    val schemaVersion: Int = 2,
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val description: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val activeEnvironment: EnvironmentPreset = EnvironmentPreset.TOWN_SQUARE,
    val lighting: LightingConfig = LightingConfig(),
    val styleConfig: StyleRenderConfig = StyleRenderConfig(),
    val colorPalette: SceneColorPalette = SceneColorPalette.DEFAULT,
    val props: List<SceneProp> = emptyList(),
    val proceduralObjects: List<ProceduralObject> = emptyList(),
    val characters: List<CharacterProfile> = emptyList(),
    val scriptText: String = "",
    val timelineEvents: List<TimelineEvent> = emptyList(),
    val audioAssets: List<AudioAsset> = emptyList(),
    val lipSyncSettings: LipSyncSettings = LipSyncSettings(),
    val subtitleStyle: SubtitleStyle = SubtitleStyle(),
    val activeLanguageCode: String = "hi",
    val languageVersions: List<LanguageVersion> = emptyList(),
    val cameraConfig: CameraConfig = CameraConfig(),
    val exportSettings: ExportSettings = ExportSettings(),
    val previewQuality: PreviewQuality = PreviewQuality.MEDIUM,
    val shadowsEnabled: Boolean = true,
    val audioMixSettings: StoryAudioMixSettings = StoryAudioMixSettings()
) {
    val totalDurationSec: Float
        get() = timelineEvents.maxOfOrNull { it.endTimeSec }?.let { (it + 0.6f).coerceAtLeast(4f) } ?: 6f
}
