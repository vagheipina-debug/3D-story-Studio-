package com.example.model

enum class OutfitTopStyle(val displayName: String) {
    T_SHIRT("T-Shirt"),
    HOODIE("Hoodie"),
    JACKET("Jacket / Blazer"),
    KURTA("Kurta / Tunic"),
    UNIFORM("Uniform Shirt"),
    SUPERHERO_CAPE("Hero Cape"),
    SWEATER_VEST("Sweater Vest")
}

enum class OutfitBottomStyle(val displayName: String) {
    JEANS("Jeans"),
    SHORTS("Shorts"),
    SKIRT("Skirt / Lehenga"),
    TRADITIONAL_TROUSERS("Traditional"),
    CARGO_PANTS("Cargo Pants")
}

enum class ShoeStyle(val displayName: String) {
    SNEAKERS("Sneakers"),
    BOOTS("Boots"),
    FORMAL("Formal"),
    SANDALS("Sandals")
}

enum class HeldPropType(val displayName: String, val scriptAliases: List<String> = emptyList()) {
    NONE("None", listOf("none", "clear")),
    PHONE("Phone", listOf("phone", "mobile", "smartphone")),
    COFFEE_CUP("Coffee Cup", listOf("coffee", "cup", "tea", "chai", "mug")),
    UMBRELLA("Umbrella", listOf("umbrella", "chhatri")),
    MICROPHONE("Microphone", listOf("mic", "microphone")),
    BOOK("Book", listOf("book", "notebook", "diary")),
    BALL("Ball", listOf("ball", "football", "basketball")),
    SHOPPING_BAG("Shopping Bag", listOf("bag", "shopping bag", "tote")),
    SWORD_WAND("Sword / Wand", listOf("sword", "wand", "magic wand")),
    CAMERA("Camera", listOf("camera", "cam"))
}

enum class CameraTransitionType(val displayName: String) {
    CUT("Hard Cut"),
    CROSS_FADE("Cross-Fade"),
    WHIP_PAN("Whip-Pan")
}

enum class SubtitleStylePreset(
    val displayName: String,
    val primaryColorHex: String,
    val highlightColorHex: String,
    val outlineColorHex: String,
    val fontSizeSp: Float,
    val showBackgroundPill: Boolean
) {
    YOUTUBE_SHORTS_BOLD("Shorts Bold", "#FFFFFF", "#FFE600", "#111111", 24f, true),
    CLEAN_CINEMA("Clean Cinema", "#F8FAFC", "#7DD3FC", "#0F172A", 19f, false),
    COMIC_POP("Comic Pop", "#FFFBEB", "#FF4D6D", "#1E1B4B", 22f, true)
}

enum class OutfitPreset(
    val displayName: String,
    val top: OutfitTopStyle,
    val bottom: OutfitBottomStyle,
    val shoes: ShoeStyle,
    val shirtHex: String,
    val pantsHex: String,
    val shoesHex: String,
    val accentHex: String,
    val defaultAccessories: List<AccessoryType> = emptyList(),
    val defaultProp: HeldPropType = HeldPropType.NONE
) {
    SCHOOL_UNIFORM(
        "School Uniform",
        OutfitTopStyle.UNIFORM,
        OutfitBottomStyle.JEANS,
        ShoeStyle.FORMAL,
        "#E2E8F0",
        "#1E293B",
        "#111827",
        "#2563EB",
        listOf(AccessoryType.TIE, AccessoryType.BACKPACK),
        HeldPropType.BOOK
    ),
    CASUAL_STREETWEAR(
        "Streetwear",
        OutfitTopStyle.HOODIE,
        OutfitBottomStyle.CARGO_PANTS,
        ShoeStyle.SNEAKERS,
        "#EF4444",
        "#334155",
        "#F8FAFC",
        "#F59E0B",
        listOf(AccessoryType.HEADPHONES, AccessoryType.SUNGLASSES),
        HeldPropType.PHONE
    ),
    FESTIVE_TRADITIONAL(
        "Traditional",
        OutfitTopStyle.KURTA,
        OutfitBottomStyle.TRADITIONAL_TROUSERS,
        ShoeStyle.SANDALS,
        "#F97316",
        "#FEF3C7",
        "#78350F",
        "#FACC15",
        listOf(AccessoryType.SCARF, AccessoryType.EARRINGS),
        HeldPropType.NONE
    ),
    POLICE_OFFICER(
        "Police Officer",
        OutfitTopStyle.UNIFORM,
        OutfitBottomStyle.CARGO_PANTS,
        ShoeStyle.BOOTS,
        "#3B82F6",
        "#1E3A8A",
        "#0F172A",
        "#FACC15",
        listOf(AccessoryType.BADGE, AccessoryType.BELT),
        HeldPropType.MICROPHONE
    ),
    DETECTIVE_TRENCH(
        "Detective",
        OutfitTopStyle.JACKET,
        OutfitBottomStyle.JEANS,
        ShoeStyle.BOOTS,
        "#92400E",
        "#1F2937",
        "#111827",
        "#D97706",
        listOf(AccessoryType.HAT, AccessoryType.GLASSES),
        HeldPropType.COFFEE_CUP
    ),
    SPORTY(
        "Sporty",
        OutfitTopStyle.T_SHIRT,
        OutfitBottomStyle.SHORTS,
        ShoeStyle.SNEAKERS,
        "#10B981",
        "#0F172A",
        "#FACC15",
        "#FFFFFF",
        listOf(AccessoryType.WATCH),
        HeldPropType.BALL
    ),
    PARTY_ROYAL(
        "Party / Royal",
        OutfitTopStyle.SUPERHERO_CAPE,
        OutfitBottomStyle.SKIRT,
        ShoeStyle.FORMAL,
        "#8B5CF6",
        "#4C1D95",
        "#FACC15",
        "#FBBF24",
        listOf(AccessoryType.CROWN, AccessoryType.BOWTIE),
        HeldPropType.SWORD_WAND
    );

    fun applyTo(character: CharacterProfile): CharacterProfile {
        return character.copy(
            outfitTop = top,
            outfitBottom = bottom,
            shoeStyle = shoes,
            shirtColorHex = shirtHex,
            pantsColorHex = pantsHex,
            shoesColorHex = shoesHex,
            accentColorHex = accentHex,
            accessory = defaultAccessories.firstOrNull() ?: AccessoryType.NONE,
            accessories = defaultAccessories,
            heldProp = defaultProp
        )
    }
}
