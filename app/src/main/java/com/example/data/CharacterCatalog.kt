package com.example.data

import com.example.model.AccessoryType
import com.example.model.CharacterPresetType
import com.example.model.CharacterProfile
import com.example.model.CharacterSpecies
import com.example.model.CharacterVoiceProfile
import com.example.model.EyeStyle
import com.example.model.HairStyle
import com.example.model.MouthStyle
import com.example.model.RigType

enum class CharacterCatalogCategory(val displayName: String) {
    ALL("All"),
    ANIMALS("Animals"),
    HEROES("Heroes"),
    PROFESSIONS("Professions"),
    FAMILY_KIDS("Family & Kids"),
    FANTASY_SCIFI("Fantasy & Sci-Fi"),
    COMEDY_VILLAINS("Comedy & Villains")
}

data class CharacterCatalogEntry(
    val id: String,
    val displayName: String,
    val scriptName: String,
    val subtitle: String,
    val category: CharacterCatalogCategory,
    val species: CharacterSpecies = CharacterSpecies.HUMAN,
    val presetType: CharacterPresetType = CharacterPresetType.CUSTOM,
    val primaryColorHex: String,
    val secondaryColorHex: String,
    val accentColorHex: String,
    val skinOrBellyHex: String,
    val hairOrManeHex: String,
    val shoesOrPawsHex: String = "#1B202C",
    val hairStyle: HairStyle = HairStyle.SHORT,
    val accessory: AccessoryType = AccessoryType.NONE,
    val eyeStyle: EyeStyle = EyeStyle.LARGE_CARTOON,
    val mouthStyle: MouthStyle = MouthStyle.SMILE_BAR,
    val scale: Float = 1.0f,
    val headScale: Float = 1.10f,
    val torsoWidth: Float = 1.0f,
    val limbLength: Float = 1.0f,
    val defaultTtsPitch: Float = 1.0f,
    val defaultTtsRate: Float = 1.0f
) {
    fun toCharacterProfile(
        resolvedName: String,
        x: Float,
        z: Float = 0.5f,
        rotationY: Float = 0f
    ): CharacterProfile {
        return CharacterProfile(
            name = resolvedName,
            alias = displayName,
            presetType = if (species.isAnimal) CharacterPresetType.ANIMAL else presetType,
            species = species,
            rigType = RigType.fromSpecies(species),
            x = x,
            z = z,
            rotationY = rotationY,
            scale = scale,
            headScale = headScale,
            torsoWidth = torsoWidth,
            limbLength = limbLength,
            skinColorHex = skinOrBellyHex,
            hairColorHex = hairOrManeHex,
            eyeColorHex = "#151A24",
            shirtColorHex = primaryColorHex,
            pantsColorHex = secondaryColorHex,
            shoesColorHex = shoesOrPawsHex,
            accessoryColorHex = accentColorHex,
            accentColorHex = accentColorHex,
            hairStyle = hairStyle,
            accessory = accessory,
            eyeStyle = eyeStyle,
            mouthStyle = mouthStyle,
            voiceProfile = CharacterVoiceProfile(
                ttsPitch = defaultTtsPitch,
                ttsSpeechRate = defaultTtsRate
            )
        )
    }
}

/**
 * Built-in offline library of 100+ pre-styled characters (75 human characters + 26 basic 3D animals = 101 total).
 * Ready to drop into any story scene with unique looks, proportions, and distinct offline TTS voice pitches.
 */
object CharacterCatalog {

    val ALL_ENTRIES: List<CharacterCatalogEntry> by lazy {
        ANIMALS + HEROES + PROFESSIONS + FAMILY_AND_KIDS + FANTASY_AND_SCIFI + COMEDY_AND_VILLAINS
    }

    // --- 26 Basic Animals (real 3D stylized animal rigs in OpenGL) ---
    private val ANIMALS: List<CharacterCatalogEntry> = listOf(
        animal("ani_dog", "Dog", "DOG", "Loyal Golden Pup", CharacterSpecies.DOG, "#D99B52", "#B57834", "#E63946", "#F7D9A8", "#8C5820", scale = 0.88f, pitch = 1.15f),
        animal("ani_cat", "Cat", "CAT", "Clever Tabby Cat", CharacterSpecies.CAT, "#E8924F", "#C46D2D", "#FFCAD4", "#FFF0DC", "#6E3A18", scale = 0.78f, pitch = 1.32f),
        animal("ani_lion", "Lion", "LION", "King of the Jungle", CharacterSpecies.LION, "#DFA344", "#B87C28", "#FFCB69", "#F5D99B", "#6B3814", scale = 1.14f, pitch = 0.72f),
        animal("ani_tiger", "Tiger", "TIGER", "Striped Forest Tiger", CharacterSpecies.TIGER, "#F07F2B", "#1E1F24", "#FFBF69", "#FFF3E0", "#1E1F24", scale = 1.12f, pitch = 0.78f),
        animal("ani_elephant", "Elephant", "ELEPHANT", "Gentle Giant", CharacterSpecies.ELEPHANT, "#7E8999", "#646E7D", "#F5F2E8", "#9CA6B5", "#545D6B", scale = 1.38f, pitch = 0.65f),
        animal("ani_horse", "Horse", "HORSE", "Fast Chestnut Horse", CharacterSpecies.HORSE, "#8F512E", "#6B381C", "#D9A441", "#B87A50", "#2A1A12", scale = 1.18f, pitch = 0.85f),
        animal("ani_cow", "Cow", "COW", "Friendly Dairy Cow", CharacterSpecies.COW, "#F4F6FA", "#23262E", "#F4A6B8", "#FFE2E8", "#3B3E47", scale = 1.12f, pitch = 0.82f),
        animal("ani_sheep", "Sheep", "SHEEP", "Fluffy Wool Sheep", CharacterSpecies.SHEEP, "#F5F5F2", "#D9D6CE", "#9AD1D4", "#3E3C3B", "#EAE8E1", scale = 0.90f, pitch = 1.24f),
        animal("ani_goat", "Goat", "GOAT", "Mountain Billy Goat", CharacterSpecies.GOAT, "#C9BFA8", "#8F8573", "#D8C9A9", "#E6DEC8", "#5E5548", scale = 0.92f, pitch = 1.18f),
        animal("ani_pig", "Pig", "PIG", "Cheerful Farm Pig", CharacterSpecies.PIG, "#F4A3B4", "#DB7C92", "#FFCAD4", "#FFC2D0", "#B55D72", scale = 0.88f, pitch = 1.22f),
        animal("ani_monkey", "Monkey", "MONKEY", "Playful Jungle Monkey", CharacterSpecies.MONKEY, "#8C522E", "#66371B", "#FFD166", "#E8BA8E", "#4A2712", scale = 0.90f, pitch = 1.38f),
        animal("ani_bear", "Bear", "BEAR", "Big Woodland Bear", CharacterSpecies.BEAR, "#6B442A", "#4D2F1C", "#C98A5B", "#A8744F", "#3B2214", scale = 1.24f, pitch = 0.68f),
        animal("ani_rabbit", "Rabbit", "RABBIT", "Fast White Bunny", CharacterSpecies.RABBIT, "#F2F4F8", "#D9DEE8", "#F7A8B8", "#FFE6EE", "#E2E6EF", scale = 0.76f, pitch = 1.45f),
        animal("ani_deer", "Deer", "DEER", "Forest Antler Deer", CharacterSpecies.DEER, "#B87A48", "#8F5A32", "#E6C79C", "#F2DEC2", "#5C3A20", scale = 1.08f, pitch = 1.06f),
        animal("ani_fox", "Fox", "FOX", "Clever Red Fox", CharacterSpecies.FOX, "#E6662A", "#BA4A1A", "#F7F8FA", "#FFF5EB", "#262328", scale = 0.86f, pitch = 1.12f),
        animal("ani_wolf", "Wolf", "WOLF", "Silver Pack Wolf", CharacterSpecies.WOLF, "#757E8F", "#535A68", "#CFD6E2", "#DCE2EB", "#393E4A", scale = 0.98f, pitch = 0.84f),
        animal("ani_panda", "Panda", "PANDA", "Bamboo Giant Panda", CharacterSpecies.PANDA, "#F5F7FA", "#1C1E24", "#52B788", "#FFFFFF", "#1C1E24", scale = 1.12f, pitch = 0.92f),
        animal("ani_giraffe", "Giraffe", "GIRAFFE", "Tall Savanna Giraffe", CharacterSpecies.GIRAFFE, "#F2BE4E", "#9E5E24", "#FFE08A", "#FAE09A", "#7A4216", scale = 1.24f, pitch = 0.96f),
        animal("ani_zebra", "Zebra", "ZEBRA", "Striped Plains Zebra", CharacterSpecies.ZEBRA, "#F2F4F8", "#1E222B", "#D9DFE8", "#FFFFFF", "#1E222B", scale = 1.12f, pitch = 1.04f),
        animal("ani_duck", "Duck", "DUCK", "Sunny Pond Duck", CharacterSpecies.DUCK, "#F7D147", "#E0B422", "#F27A24", "#FFF099", "#C49514", scale = 0.78f, pitch = 1.40f),
        animal("ani_chicken", "Chicken", "CHICKEN", "Farmyard Rooster", CharacterSpecies.CHICKEN, "#F5F3EE", "#D9D2C5", "#E63946", "#FFE8A3", "#E63946", scale = 0.76f, pitch = 1.36f),
        animal("ani_eagle", "Eagle", "EAGLE", "Sky Golden Eagle", CharacterSpecies.EAGLE, "#5E3C23", "#3E2616", "#F2B830", "#F7F7F5", "#F7F7F5", scale = 0.96f, pitch = 0.90f),
        animal("ani_penguin", "Penguin", "PENGUIN", "Antarctic Penguin", CharacterSpecies.PENGUIN, "#1E2430", "#141822", "#F29132", "#F5F8FC", "#1E2430", scale = 0.84f, pitch = 1.28f),
        animal("ani_owl", "Owl", "OWL", "Wise Night Owl", CharacterSpecies.OWL, "#8C6344", "#5E3F29", "#F4C44E", "#E6D2B8", "#4A301E", scale = 0.82f, pitch = 0.88f),
        animal("ani_frog", "Frog", "FROG", "Happy Pond Frog", CharacterSpecies.FROG, "#47B85B", "#2D8A40", "#FFD166", "#B9F28C", "#216B30", scale = 0.74f, pitch = 1.35f),
        animal("ani_turtle", "Turtle", "TURTLE", "Wise Shell Turtle", CharacterSpecies.TURTLE, "#3E7A4A", "#54A35E", "#D9B45A", "#7EC272", "#285232", scale = 0.82f, pitch = 0.76f)
    )

    // --- 15 Story Heroes & Main Leads ---
    private val HEROES: List<CharacterCatalogEntry> = listOf(
        human("hero_sheru", "Sheru", "SHERU", "Bold Street Leader", CharacterCatalogCategory.HEROES, CharacterPresetType.MALE, "#D9435A", "#222B3D", "#FFD166", "#E8B892", "#1B191C", HairStyle.SPIKY, AccessoryType.GLASSES, scale = 1.04f, pitch = 0.88f),
        human("hero_raju", "Raju", "RAJU", "Quick-Witted Sidekick", CharacterCatalogCategory.HEROES, CharacterPresetType.STUDENT, "#3C6EF2", "#26324A", "#56CCF2", "#E8B892", "#2C221E", HairStyle.CAP, AccessoryType.BACKPACK, scale = 0.96f, pitch = 1.15f),
        human("hero_priya", "Priya", "PRIYA", "Fearless Story Lead", CharacterCatalogCategory.HEROES, CharacterPresetType.FEMALE, "#9B78FF", "#282F47", "#FFCAD4", "#E6B48F", "#1B181A", HairStyle.BOB, AccessoryType.NONE, scale = 0.98f, pitch = 1.22f),
        human("hero_aarav", "Aarav", "AARAV", "Smart Urban Hero", CharacterCatalogCategory.HEROES, CharacterPresetType.MALE, "#2BB673", "#1F2A3A", "#FFD166", "#D89E72", "#231F20", HairStyle.SHORT, AccessoryType.NONE, scale = 1.02f, pitch = 0.95f),
        human("hero_meera", "Meera", "MEERA", "Kind Hearted Artist", CharacterCatalogCategory.HEROES, CharacterPresetType.FEMALE, "#F08C3A", "#2D3347", "#FFF1C9", "#E8B892", "#2E1E16", HairStyle.LONG, AccessoryType.GLASSES, scale = 0.96f, pitch = 1.25f),
        human("hero_kabir", "Kabir", "KABIR", "Cool Adventurer", CharacterCatalogCategory.HEROES, CharacterPresetType.MALE, "#00B8D9", "#1E2538", "#FFE28A", "#C48A62", "#1A191C", HairStyle.SPIKY, AccessoryType.BACKPACK, scale = 1.05f, pitch = 0.90f),
        human("hero_ananya", "Ananya", "ANANYA", "Tech Savvy Inventor", CharacterCatalogCategory.HEROES, CharacterPresetType.FEMALE, "#E05A6D", "#252C3F", "#9BF6FF", "#E8B892", "#241D20", HairStyle.BOB, AccessoryType.GLASSES, scale = 0.97f, pitch = 1.20f),
        human("hero_vikram", "Vikram", "VIKRAM", "Strong Protector", CharacterCatalogCategory.HEROES, CharacterPresetType.MALE, "#284B8C", "#1B2233", "#F2B85B", "#B87A52", "#1A1A1E", HairStyle.SHORT, AccessoryType.BADGE, scale = 1.10f, torsoWidth = 1.15f, pitch = 0.80f),
        human("hero_rohan", "Rohan", "ROHAN", "Energetic Sprinter", CharacterCatalogCategory.HEROES, CharacterPresetType.STUDENT, "#FF595E", "#232A38", "#FFCA3A", "#D89E72", "#2B201A", HairStyle.SPIKY, AccessoryType.NONE, scale = 0.98f, pitch = 1.08f),
        human("hero_diya", "Diya", "DIYA", "Bright Storyteller", CharacterCatalogCategory.HEROES, CharacterPresetType.FEMALE, "#35C98A", "#233042", "#FFE699", "#E8B892", "#1F1B1D", HairStyle.BOB, AccessoryType.NONE, scale = 0.95f, pitch = 1.28f),
        human("hero_arjun", "Arjun", "ARJUN", "Focused Strategist", CharacterCatalogCategory.HEROES, CharacterPresetType.MALE, "#4C5FD5", "#1F2638", "#A3B8FF", "#D89E72", "#1C1A1C", HairStyle.SHORT, AccessoryType.TIE, scale = 1.03f, pitch = 0.92f),
        human("hero_nisha", "Nisha", "NISHA", "Bold Investigator", CharacterCatalogCategory.HEROES, CharacterPresetType.FEMALE, "#C94A6A", "#222634", "#FFD166", "#C9926A", "#241B18", HairStyle.LONG, AccessoryType.NONE, scale = 0.99f, pitch = 1.18f),
        human("hero_dev", "Dev", "DEV", "Friendly Traveler", CharacterCatalogCategory.HEROES, CharacterPresetType.VILLAGER, "#C97B4B", "#3B312B", "#E9C46A", "#B87A52", "#2B2019", HairStyle.CAP, AccessoryType.BACKPACK, scale = 1.01f, pitch = 0.96f),
        human("hero_maya", "Maya", "MAYA", "Cheerful Explorer", CharacterCatalogCategory.HEROES, CharacterPresetType.FEMALE, "#2A9D8F", "#264653", "#E9C46A", "#F5D3B3", "#593822", HairStyle.BOB, AccessoryType.BACKPACK, scale = 0.96f, pitch = 1.24f),
        human("hero_leo", "Leo", "LEO", "Global Action Hero", CharacterCatalogCategory.HEROES, CharacterPresetType.MALE, "#3B82F6", "#1E293B", "#F59E0B", "#F5D3B3", "#B98B48", HairStyle.SPIKY, AccessoryType.NONE, scale = 1.06f, pitch = 0.89f)
    )

    // --- 20 Everyday & Professions ---
    private val PROFESSIONS: List<CharacterCatalogEntry> = listOf(
        human("prof_doctor", "Doctor", "DOCTOR", "Hospital Physician", CharacterCatalogCategory.PROFESSIONS, CharacterPresetType.BUSINESS, "#EAEFF7", "#2B3A52", "#35C98A", "#E8B892", "#231F20", HairStyle.SHORT, AccessoryType.BADGE, pitch = 0.94f),
        human("prof_nurse", "Nurse", "NURSE", "Caring Medic", CharacterCatalogCategory.PROFESSIONS, CharacterPresetType.FEMALE, "#56CCF2", "#2A4365", "#FFFFFF", "#F5D3B3", "#3B281E", HairStyle.BOB, AccessoryType.BADGE, pitch = 1.24f),
        human("prof_police", "Police Officer", "OFFICER", "City Law Keeper", CharacterCatalogCategory.PROFESSIONS, CharacterPresetType.POLICE, "#223B6B", "#1A2947", "#F2C94C", "#D89E72", "#1B191C", HairStyle.CAP, AccessoryType.BADGE, scale = 1.05f, pitch = 0.84f),
        human("prof_detective", "Detective", "DETECTIVE", "Mystery Solver", CharacterCatalogCategory.PROFESSIONS, CharacterPresetType.BUSINESS, "#8C6D4F", "#332B24", "#D9A441", "#E8B892", "#2B221D", HairStyle.SHORT, AccessoryType.HAT, pitch = 0.86f),
        human("prof_teacher", "Teacher", "TEACHER", "Kind Educator", CharacterCatalogCategory.PROFESSIONS, CharacterPresetType.FEMALE, "#6D5BD0", "#2A2F45", "#FFE28A", "#E8B892", "#2B1E18", HairStyle.BOB, AccessoryType.GLASSES, pitch = 1.18f),
        human("prof_professor", "Professor", "PROFESSOR", "Wise Scholar", CharacterCatalogCategory.PROFESSIONS, CharacterPresetType.BUSINESS, "#5C4D42", "#2E2926", "#E0B46B", "#E8B892", "#D9D9E0", HairStyle.SHORT, AccessoryType.GLASSES, pitch = 0.82f),
        human("prof_chef", "Chef", "CHEF", "Master Cook", CharacterCatalogCategory.PROFESSIONS, CharacterPresetType.CUSTOM, "#F5F7FA", "#232833", "#E63946", "#D89E72", "#2B2019", HairStyle.CAP, AccessoryType.TIE, torsoWidth = 1.12f, pitch = 0.92f),
        human("prof_baker", "Baker", "BAKER", "Sweet Pastry Chef", CharacterCatalogCategory.PROFESSIONS, CharacterPresetType.FEMALE, "#FFF0E0", "#6B4423", "#F08C3A", "#F5D3B3", "#6B4423", HairStyle.BOB, AccessoryType.NONE, pitch = 1.26f),
        human("prof_firefighter", "Firefighter", "FIREFIGHTER", "Rescue Hero", CharacterCatalogCategory.PROFESSIONS, CharacterPresetType.POLICE, "#C93338", "#2B2024", "#FFD166", "#D89E72", "#1B191C", HairStyle.CAP, AccessoryType.BADGE, scale = 1.07f, torsoWidth = 1.14f, pitch = 0.82f),
        human("prof_pilot", "Pilot", "PILOT", "Airline Captain", CharacterCatalogCategory.PROFESSIONS, CharacterPresetType.BUSINESS, "#1E2B44", "#151D30", "#F2C94C", "#E8B892", "#231F20", HairStyle.CAP, AccessoryType.TIE, pitch = 0.89f),
        human("prof_astronaut", "Astronaut", "ASTRONAUT", "Space Explorer", CharacterCatalogCategory.PROFESSIONS, CharacterPresetType.CUSTOM, "#EAEFF7", "#C5D0E0", "#FF6B35", "#F5D3B3", "#3B281E", HairStyle.CAP, AccessoryType.BACKPACK, scale = 1.05f, pitch = 0.96f),
        human("prof_engineer", "Engineer", "ENGINEER", "Builder & Designer", CharacterCatalogCategory.PROFESSIONS, CharacterPresetType.MALE, "#F2994A", "#2B3548", "#F2C94C", "#D89E72", "#1E1C1E", HairStyle.CAP, AccessoryType.NONE, pitch = 0.95f),
        human("prof_scientist", "Scientist", "SCIENTIST", "Lab Researcher", CharacterCatalogCategory.PROFESSIONS, CharacterPresetType.FEMALE, "#EBF2FA", "#32445C", "#00D2FF", "#F5D3B3", "#6B4423", HairStyle.LONG, AccessoryType.GLASSES, pitch = 1.16f),
        human("prof_mechanic", "Mechanic", "MECHANIC", "Garage Fixer", CharacterCatalogCategory.PROFESSIONS, CharacterPresetType.MALE, "#2E5B88", "#1F3954", "#F2B85B", "#B87A52", "#1B191C", HairStyle.CAP, AccessoryType.NONE, torsoWidth = 1.10f, pitch = 0.86f),
        human("prof_farmer", "Farmer", "FARMER", "Village Grower", CharacterCatalogCategory.PROFESSIONS, CharacterPresetType.VILLAGER, "#52A447", "#3A5A8C", "#E9C46A", "#B87A52", "#3B281E", HairStyle.SHORT, AccessoryType.HAT, pitch = 0.90f),
        human("prof_shopkeeper", "Shopkeeper", "SHOPKEEPER", "Local Store Owner", CharacterCatalogCategory.PROFESSIONS, CharacterPresetType.VILLAGER, "#D98850", "#38322E", "#FFD166", "#D89E72", "#231F20", HairStyle.SHORT, AccessoryType.NONE, torsoWidth = 1.08f, pitch = 0.98f),
        human("prof_delivery", "Delivery Rider", "DELIVERY", "Fast Courier", CharacterCatalogCategory.PROFESSIONS, CharacterPresetType.STUDENT, "#E63946", "#232A38", "#FFD166", "#D89E72", "#1B191C", HairStyle.CAP, AccessoryType.BACKPACK, pitch = 1.08f),
        human("prof_reporter", "News Reporter", "REPORTER", "TV Journalist", CharacterCatalogCategory.PROFESSIONS, CharacterPresetType.FEMALE, "#3C6EF2", "#1E2638", "#FF595E", "#E8B892", "#2C1D18", HairStyle.BOB, AccessoryType.BADGE, pitch = 1.18f),
        human("prof_lawyer", "Lawyer", "LAWYER", "Court Advocate", CharacterCatalogCategory.PROFESSIONS, CharacterPresetType.BUSINESS, "#1E222D", "#151820", "#FFFFFF", "#D89E72", "#1E1C1E", HairStyle.SHORT, AccessoryType.TIE, pitch = 0.88f),
        human("prof_musician", "Musician", "MUSICIAN", "Indie Guitarist", CharacterCatalogCategory.PROFESSIONS, CharacterPresetType.CUSTOM, "#8A4FFF", "#232333", "#FF5C93", "#E8B892", "#9B78FF", HairStyle.SPIKY, AccessoryType.GLASSES, pitch = 1.04f)
    )

    // --- 15 Students, Kids & Family ---
    private val FAMILY_AND_KIDS: List<CharacterCatalogEntry> = listOf(
        human("fam_college_guy", "College Guy", "COLLEGE_GUY", "Campus Friend", CharacterCatalogCategory.FAMILY_KIDS, CharacterPresetType.STUDENT, "#4A7DFF", "#273145", "#FFD166", "#E8B892", "#231F20", HairStyle.SPIKY, AccessoryType.BACKPACK, pitch = 1.04f),
        human("fam_college_girl", "College Girl", "COLLEGE_GIRL", "Campus Bestie", CharacterCatalogCategory.FAMILY_KIDS, CharacterPresetType.FEMALE, "#FF6B9D", "#2A3045", "#FFF0B3", "#E8B892", "#2C1E18", HairStyle.LONG, AccessoryType.BACKPACK, pitch = 1.26f),
        human("fam_school_boy", "School Boy", "SCHOOL_BOY", "Curious Student", CharacterCatalogCategory.FAMILY_KIDS, CharacterPresetType.STUDENT, "#EAEFF7", "#233554", "#D9435A", "#E8B892", "#1E1C1E", HairStyle.SHORT, AccessoryType.TIE, scale = 0.84f, headScale = 1.22f, pitch = 1.32f),
        human("fam_school_girl", "School Girl", "SCHOOL_GIRL", "Top Class Student", CharacterCatalogCategory.FAMILY_KIDS, CharacterPresetType.FEMALE, "#EAEFF7", "#233554", "#3C6EF2", "#E8B892", "#1E1C1E", HairStyle.BOB, AccessoryType.BACKPACK, scale = 0.82f, headScale = 1.22f, pitch = 1.38f),
        human("fam_skater", "Skater Kid", "SKATER", "Street Skateboarder", CharacterCatalogCategory.FAMILY_KIDS, CharacterPresetType.STUDENT, "#FF7F3F", "#252B3B", "#00D2FF", "#F5D3B3", "#6B4423", HairStyle.CAP, AccessoryType.NONE, scale = 0.88f, pitch = 1.24f),
        human("fam_gamer", "Gamer Kid", "GAMER", "Esports Champion", CharacterCatalogCategory.FAMILY_KIDS, CharacterPresetType.STUDENT, "#222638", "#181B28", "#00F5D4", "#F5D3B3", "#00D2FF", HairStyle.SPIKY, AccessoryType.GLASSES, scale = 0.90f, pitch = 1.20f),
        human("fam_athlete", "Sports Star", "ATHLETE", "Track Champion", CharacterCatalogCategory.FAMILY_KIDS, CharacterPresetType.MALE, "#2BB673", "#1A2E25", "#FFE28A", "#8C5435", "#1A181A", HairStyle.SHORT, AccessoryType.NONE, scale = 1.04f, pitch = 0.94f),
        human("fam_grandpa", "Grandpa", "GRANDPA", "Storytelling Elder", CharacterCatalogCategory.FAMILY_KIDS, CharacterPresetType.VILLAGER, "#A68A64", "#4A433B", "#E6CCB2", "#E8B892", "#D9D9E0", HairStyle.SHORT, AccessoryType.GLASSES, scale = 0.94f, pitch = 0.78f, rate = 0.88f),
        human("fam_grandma", "Grandma", "GRANDMA", "Warm Story Elder", CharacterCatalogCategory.FAMILY_KIDS, CharacterPresetType.FEMALE, "#C07AA8", "#423347", "#FFE6F2", "#E8B892", "#D9D9E0", HairStyle.BOB, AccessoryType.GLASSES, scale = 0.92f, pitch = 1.08f, rate = 0.90f),
        human("fam_dad", "Dad", "DAD", "Family Pillar", CharacterCatalogCategory.FAMILY_KIDS, CharacterPresetType.BUSINESS, "#3B5998", "#232B3A", "#C9D6EA", "#D89E72", "#26201E", HairStyle.SHORT, AccessoryType.NONE, scale = 1.06f, pitch = 0.84f),
        human("fam_mom", "Mom", "MOM", "Caring Super Mom", CharacterCatalogCategory.FAMILY_KIDS, CharacterPresetType.FEMALE, "#D96B43", "#3B2838", "#FFD166", "#E8B892", "#231B18", HairStyle.LONG, AccessoryType.NONE, scale = 0.98f, pitch = 1.18f),
        human("fam_uncle", "Uncle", "UNCLE", "Funny Relative", CharacterCatalogCategory.FAMILY_KIDS, CharacterPresetType.VILLAGER, "#E0A443", "#3B342B", "#FFF2CC", "#C48A62", "#2B2320", HairStyle.BALD, AccessoryType.GLASSES, torsoWidth = 1.14f, pitch = 0.86f),
        human("fam_auntie", "Auntie", "AUNTIE", "Neighborhood Star", CharacterCatalogCategory.FAMILY_KIDS, CharacterPresetType.FEMALE, "#2E9E7F", "#233F3A", "#FFD166", "#D89E72", "#1F1B1D", HairStyle.BOB, AccessoryType.NONE, pitch = 1.20f),
        human("fam_little_bro", "Little Brother", "LITTLE_BRO", "Playful Kid", CharacterCatalogCategory.FAMILY_KIDS, CharacterPresetType.STUDENT, "#38B6FF", "#283952", "#FFD166", "#E8B892", "#2A1F1A", HairStyle.SPIKY, AccessoryType.NONE, scale = 0.74f, headScale = 1.28f, pitch = 1.44f),
        human("fam_little_sis", "Little Sister", "LITTLE_SIS", "Curious Kid", CharacterCatalogCategory.FAMILY_KIDS, CharacterPresetType.FEMALE, "#FF85A1", "#3D2B42", "#FFF1A8", "#E8B892", "#2A1F1A", HairStyle.BOB, AccessoryType.NONE, scale = 0.74f, headScale = 1.28f, pitch = 1.48f)
    )

    // --- 15 Fantasy, Adventure & Sci-Fi ---
    private val FANTASY_AND_SCIFI: List<CharacterCatalogEntry> = listOf(
        human("fan_knight", "Knight", "KNIGHT", "Silver Armor Guard", CharacterCatalogCategory.FANTASY_SCIFI, CharacterPresetType.MALE, "#9BA4B5", "#4B5263", "#F2C94C", "#F5D3B3", "#3B281E", HairStyle.SHORT, AccessoryType.BADGE, scale = 1.08f, torsoWidth = 1.14f, pitch = 0.84f),
        human("fan_wizard", "Wizard", "WIZARD", "Arcane Spellcaster", CharacterCatalogCategory.FANTASY_SCIFI, CharacterPresetType.CUSTOM, "#4C3585", "#2A1E4D", "#FFD166", "#F5D3B3", "#D9D9E0", HairStyle.LONG, AccessoryType.HAT, pitch = 0.78f),
        human("fan_archer", "Forest Archer", "ARCHER", "Swift Ranger", CharacterCatalogCategory.FANTASY_SCIFI, CharacterPresetType.FEMALE, "#2D7A4D", "#233B2C", "#D9A441", "#F5D3B3", "#6B4423", HairStyle.BOB, AccessoryType.BACKPACK, pitch = 1.18f),
        human("fan_pirate", "Pirate Captain", "PIRATE", "Seven Seas Sailor", CharacterCatalogCategory.FANTASY_SCIFI, CharacterPresetType.MALE, "#9E2A2B", "#262226", "#F2C94C", "#D89E72", "#1B191C", HairStyle.LONG, AccessoryType.HAT, pitch = 0.80f),
        human("fan_ninja", "Shadow Ninja", "NINJA", "Stealth Warrior", CharacterCatalogCategory.FANTASY_SCIFI, CharacterPresetType.CUSTOM, "#1E222E", "#12151E", "#E63946", "#E8B892", "#14161D", HairStyle.SPIKY, AccessoryType.NONE, pitch = 0.92f),
        human("fan_samurai", "Samurai", "SAMURAI", "Honorable Blade", CharacterCatalogCategory.FANTASY_SCIFI, CharacterPresetType.MALE, "#B83B5E", "#232533", "#FFD166", "#F5D3B3", "#1A191C", HairStyle.BOB, AccessoryType.NONE, scale = 1.05f, pitch = 0.85f),
        human("fan_king", "Royal King", "KING", "Kingdom Ruler", CharacterCatalogCategory.FANTASY_SCIFI, CharacterPresetType.BUSINESS, "#8B1E3F", "#331826", "#FFD166", "#E8B892", "#D9D9E0", HairStyle.SHORT, AccessoryType.HAT, scale = 1.06f, pitch = 0.76f),
        human("fan_queen", "Royal Queen", "QUEEN", "Wise Monarch", CharacterCatalogCategory.FANTASY_SCIFI, CharacterPresetType.FEMALE, "#6B2D8C", "#2D183D", "#FFD166", "#E8B892", "#2B1E18", HairStyle.LONG, AccessoryType.HAT, pitch = 1.12f),
        human("fan_princess", "Princess", "PRINCESS", "Brave Royal Heir", CharacterCatalogCategory.FANTASY_SCIFI, CharacterPresetType.FEMALE, "#F472B6", "#6D2856", "#FDE047", "#F5D3B3", "#B98B48", HairStyle.LONG, AccessoryType.NONE, scale = 0.96f, pitch = 1.30f),
        human("fan_prince", "Prince", "PRINCE", "Noble Champion", CharacterCatalogCategory.FANTASY_SCIFI, CharacterPresetType.MALE, "#2563EB", "#1E293B", "#FACC15", "#E8B892", "#3B281E", HairStyle.SHORT, AccessoryType.BADGE, scale = 1.02f, pitch = 0.96f),
        human("fan_hacker", "Cyber Hacker", "HACKER", "Neon Tech Rebel", CharacterCatalogCategory.FANTASY_SCIFI, CharacterPresetType.CUSTOM, "#181C30", "#0E1120", "#00F5D4", "#E8B892", "#00D2FF", HairStyle.SPIKY, AccessoryType.GLASSES, pitch = 1.05f),
        human("fan_ranger", "Space Ranger", "RANGER", "Galaxy Guardian", CharacterCatalogCategory.FANTASY_SCIFI, CharacterPresetType.CUSTOM, "#00B8D9", "#1D283A", "#FF595E", "#D89E72", "#231F20", HairStyle.SHORT, AccessoryType.BADGE, scale = 1.04f, pitch = 0.92f),
        human("fan_robot", "Helper Bot", "ROBOT", "Friendly AI Droid", CharacterCatalogCategory.FANTASY_SCIFI, CharacterPresetType.CUSTOM, "#8D99AE", "#4A5568", "#00F5D4", "#CBD5E1", "#64748B", HairStyle.BALD, AccessoryType.BADGE, eyeStyle = EyeStyle.CLASSIC, mouthStyle = MouthStyle.BLOCKY, pitch = 1.18f, rate = 1.08f),
        human("fan_explorer", "Jungle Explorer", "EXPLORER", "Treasure Hunter", CharacterCatalogCategory.FANTASY_SCIFI, CharacterPresetType.VILLAGER, "#C2A16B", "#5C472E", "#E63946", "#D89E72", "#3B281E", HairStyle.SHORT, AccessoryType.HAT, pitch = 0.94f),
        human("fan_superhero", "Super Hero", "SUPERHERO", "City Defender", CharacterCatalogCategory.FANTASY_SCIFI, CharacterPresetType.MALE, "#2563EB", "#DC2626", "#FACC15", "#E8B892", "#1B191C", HairStyle.SPIKY, AccessoryType.BADGE, scale = 1.09f, torsoWidth = 1.16f, pitch = 0.86f)
    )

    // --- 10 Comedy & Villains ---
    private val COMEDY_AND_VILLAINS: List<CharacterCatalogEntry> = listOf(
        human("vil_boss", "Mafia Boss", "DON_BOSS", "Dramatic Crime Boss", CharacterCatalogCategory.COMEDY_VILLAINS, CharacterPresetType.BUSINESS, "#1C1F2B", "#12141C", "#E63946", "#D89E72", "#1B191C", HairStyle.SHORT, AccessoryType.HAT, scale = 1.08f, torsoWidth = 1.15f, pitch = 0.72f),
        human("vil_bandit", "Sneaky Bandit", "BANDIT", "Mischievous Thief", CharacterCatalogCategory.COMEDY_VILLAINS, CharacterPresetType.CUSTOM, "#3A3F52", "#222530", "#FF9F1C", "#D89E72", "#1B191C", HairStyle.CAP, AccessoryType.BACKPACK, pitch = 1.06f),
        human("vil_rival", "Street Rival", "RIVAL", "Flashy Challenger", CharacterCatalogCategory.COMEDY_VILLAINS, CharacterPresetType.MALE, "#B83B5E", "#232634", "#00D2FF", "#C48A62", "#B83B5E", HairStyle.SPIKY, AccessoryType.GLASSES, scale = 1.04f, pitch = 0.90f),
        human("vil_mad_sci", "Mad Scientist", "DR_CHAOS", "Wild Inventor", CharacterCatalogCategory.COMEDY_VILLAINS, CharacterPresetType.BUSINESS, "#E5E7EB", "#312E81", "#A855F7", "#F5D3B3", "#D9D9E0", HairStyle.SPIKY, AccessoryType.GLASSES, pitch = 1.12f, rate = 1.14f),
        human("vil_landlord", "Strict Landlord", "LANDLORD", "Rent Collector", CharacterCatalogCategory.COMEDY_VILLAINS, CharacterPresetType.VILLAGER, "#7F4F24", "#3D2B1F", "#F2C94C", "#D89E72", "#3B281E", HairStyle.BALD, AccessoryType.GLASSES, torsoWidth = 1.16f, pitch = 0.80f),
        human("vil_trickster", "Trickster", "TRICKSTER", "Clever Joker", CharacterCatalogCategory.COMEDY_VILLAINS, CharacterPresetType.CUSTOM, "#7B2CBF", "#240046", "#FF9E00", "#F5D3B3", "#9B78FF", HairStyle.SPIKY, AccessoryType.TIE, pitch = 1.24f),
        human("vil_prankster", "Prankster", "PRANKSTER", "Class Clown", CharacterCatalogCategory.COMEDY_VILLAINS, CharacterPresetType.STUDENT, "#FFCA3A", "#2B2D42", "#FF595E", "#E8B892", "#6B4423", HairStyle.CAP, AccessoryType.NONE, scale = 0.94f, pitch = 1.30f),
        human("vil_ghost_hunter", "Ghost Hunter", "HUNTER", "Spooky Seeker", CharacterCatalogCategory.COMEDY_VILLAINS, CharacterPresetType.CUSTOM, "#334155", "#1E293B", "#22C55E", "#F5D3B3", "#231F20", HairStyle.SHORT, AccessoryType.BACKPACK, pitch = 0.94f),
        human("vil_neighbor", "Grumpy Neighbor", "NEIGHBOR", "Always Complaining", CharacterCatalogCategory.COMEDY_VILLAINS, CharacterPresetType.VILLAGER, "#6B705C", "#3A3D33", "#DDB892", "#E8B892", "#B5B5C0", HairStyle.BALD, AccessoryType.NONE, pitch = 0.78f),
        human("vil_manager", "Bossy Manager", "MANAGER", "Deadline Chaser", CharacterCatalogCategory.COMEDY_VILLAINS, CharacterPresetType.BUSINESS, "#334155", "#1E293B", "#EF4444", "#E8B892", "#1E1C1E", HairStyle.SHORT, AccessoryType.TIE, pitch = 0.88f, rate = 1.12f)
    )

    private fun animal(
        id: String,
        displayName: String,
        scriptName: String,
        subtitle: String,
        species: CharacterSpecies,
        bodyHex: String,
        secondaryHex: String,
        accentHex: String,
        bellyHex: String,
        maneOrEarHex: String,
        scale: Float = 1.0f,
        pitch: Float = 1.0f
    ) = CharacterCatalogEntry(
        id = id,
        displayName = displayName,
        scriptName = scriptName,
        subtitle = subtitle,
        category = CharacterCatalogCategory.ANIMALS,
        species = species,
        presetType = CharacterPresetType.ANIMAL,
        primaryColorHex = bodyHex,
        secondaryColorHex = secondaryHex,
        accentColorHex = accentHex,
        skinOrBellyHex = bellyHex,
        hairOrManeHex = maneOrEarHex,
        shoesOrPawsHex = secondaryHex,
        scale = scale,
        headScale = 1.08f,
        defaultTtsPitch = pitch,
        defaultTtsRate = 1.02f
    )

    private fun human(
        id: String,
        displayName: String,
        scriptName: String,
        subtitle: String,
        category: CharacterCatalogCategory,
        presetType: CharacterPresetType,
        shirtHex: String,
        pantsHex: String,
        accentHex: String,
        skinHex: String,
        hairHex: String,
        hairStyle: HairStyle,
        accessory: AccessoryType,
        eyeStyle: EyeStyle = EyeStyle.LARGE_CARTOON,
        mouthStyle: MouthStyle = MouthStyle.SMILE_BAR,
        scale: Float = 1.0f,
        headScale: Float = 1.10f,
        torsoWidth: Float = 1.0f,
        pitch: Float = 1.0f,
        rate: Float = 1.0f
    ) = CharacterCatalogEntry(
        id = id,
        displayName = displayName,
        scriptName = scriptName,
        subtitle = subtitle,
        category = category,
        species = CharacterSpecies.HUMAN,
        presetType = presetType,
        primaryColorHex = shirtHex,
        secondaryColorHex = pantsHex,
        accentColorHex = accentHex,
        skinOrBellyHex = skinHex,
        hairOrManeHex = hairHex,
        hairStyle = hairStyle,
        accessory = accessory,
        eyeStyle = eyeStyle,
        mouthStyle = mouthStyle,
        scale = scale,
        headScale = headScale,
        torsoWidth = torsoWidth,
        defaultTtsPitch = pitch,
        defaultTtsRate = rate
    )
}
