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
import kotlin.math.abs

/**
 * Unified 100+ character registry entry with explicit RigType, case-insensitive aliases,
 * and automatic profile instantiation for dynamic per-scene spawning.
 */
data class CharacterRegistryEntry(
    val id: String,
    val displayName: String,
    val scriptName: String,
    val rigType: RigType,
    val species: CharacterSpecies,
    val aliases: Set<String>,
    val catalogEntry: CharacterCatalogEntry
) {
    fun toCharacterProfile(
        resolvedName: String = scriptName,
        x: Float = 0f,
        z: Float = 0.5f,
        rotationY: Float = 0f,
        extraAliases: List<String> = emptyList()
    ): CharacterProfile {
        val mergedAliases = (aliases + extraAliases + listOf(displayName, scriptName, resolvedName))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
        return catalogEntry.toCharacterProfile(
            resolvedName = resolvedName,
            x = x,
            z = z,
            rotationY = rotationY
        ).copy(
            rigType = rigType,
            aliases = mergedAliases
        )
    }
}

data class SpawnAnchor(
    val x: Float,
    val z: Float,
    val rotationY: Float
)

data class ResolvedCastResult(
    val cast: List<CharacterProfile>,
    val newlySpawnedNames: List<String>,
    val fallbackNpcNames: List<String>
)

/**
 * Unified 100+ character registry & per-scene auto-spawner.
 * Replaces hardcoded 2-character assumptions with case-insensitive ID, name, and alias lookup
 * covering all 101+ catalog characters + named story cast + vehicles, each tagged with RigType
 * (humanoid_r15, monkey, quadruped, bird, vehicle) and clean default Villager/NPC fallback.
 */
object CharacterRegistry {

    // Rich story-friendly aliases mapped to canonical catalog IDs
    private val EXTRA_ALIASES_BY_ID: Map<String, List<String>> = mapOf(
        "ani_monkey" to listOf("CHEEKU", "CHIKU", "MONKEY", "BANDAR", "CHEEKU_MONKEY", "CHEEKU THE MONKEY", "MONKEY_CHEEKU"),
        "ani_dog" to listOf("PUPPY", "PUP", "TOMMY", "MOTI", "SHERA_DOG", "KUTTA"),
        "ani_cat" to listOf("KITTY", "BILLI", "MEOW", "WHISKERS"),
        "ani_lion" to listOf("SHER", "SIMBA", "KING_LION"),
        "ani_tiger" to listOf("BAGH", "TIGGY"),
        "ani_elephant" to listOf("HATHI", "APPU", "JUMBO"),
        "ani_cow" to listOf("GAI", "GAU"),
        "ani_parrot" to listOf("TOTA", "MITTHU"),
        "ani_duck" to listOf("BATAK", "DUCKY"),
        "ani_eagle" to listOf("BAAZ", "HAWK", "BIRD"),
        "ani_owl" to listOf("ULLU"),
        "ani_rabbit" to listOf("BUNNY", "KHARGOSH"),
        "ani_fox" to listOf("LOMDI"),
        "ani_bear" to listOf("BHALU"),
        "ani_horse" to listOf("GHODA"),
        "ani_frog" to listOf("MENDHAK"),
        "ani_turtle" to listOf("KACHHUA", "TORTOISE"),
        "vil_bandit" to listOf("THIEF", "CHOR", "ROBBER", "BURGLAR", "CROOK", "BANDIT"),
        "prof_police" to listOf("POLICE", "POLICE_OFFICER", "INSPECTOR", "CONSTABLE", "COP", "HAVALDAR", "OFFICER"),
        "fam_auntie" to listOf("AUNTIE_PADMA", "AUNTIE PADMA", "PADMA", "AUNTY", "AUNTY_PADMA", "AUNTIE", "MAUSI", "CHACHI"),
        "prof_shopkeeper" to listOf("HALWAI", "SHOPKEEPER", "VENDOR", "CHAIWALA", "SWEET_SELLER", "MITHAIWALA", "STALL_OWNER"),
        "fam_uncle" to listOf("UNCLE", "CHACHA", "MAMA", "SHARMA_UNCLE", "SHARMA_JI"),
        "fam_grandpa" to listOf("DADA", "DADAJI", "NANA", "GRANDFATHER", "ELDER"),
        "fam_grandma" to listOf("DADI", "DADIJI", "NANI", "GRANDMOTHER"),
        "fam_mom" to listOf("MAA", "MUMMY", "MOTHER"),
        "fam_dad" to listOf("PAPA", "FATHER", "BAAP"),
        "hero_sheru" to listOf("SHERU", "SHERU_BHAI"),
        "hero_raju" to listOf("RAJU", "RAJU_BHAI"),
        "hero_priya" to listOf("PRIYA"),
        "prof_delivery" to listOf("DELIVERY_BOY", "COURIER", "RIDER"),
        "vil_boss" to listOf("DON", "BOSS", "MAFIA")
    )

    // Dedicated vehicle rigs (so scripts referencing [AUTO_RICKSHAW], [POLICE_CAR], [SCOOTER] animate cleanly)
    private val VEHICLE_CATALOG_ENTRIES: List<Pair<CharacterCatalogEntry, List<String>>> = listOf(
        CharacterCatalogEntry(
            id = "veh_auto_rickshaw",
            displayName = "Auto Rickshaw",
            scriptName = "AUTO_RICKSHAW",
            subtitle = "City Yellow-Green Auto",
            category = CharacterCatalogCategory.PROFESSIONS,
            species = CharacterSpecies.HUMAN,
            presetType = CharacterPresetType.CUSTOM,
            primaryColorHex = "#F4C430",
            secondaryColorHex = "#1E7A4C",
            accentColorHex = "#FF6B35",
            skinOrBellyHex = "#242A36",
            hairOrManeHex = "#1B1E24",
            scale = 1.15f,
            defaultTtsPitch = 0.85f
        ) to listOf("AUTO", "RICKSHAW", "AUTO_RICKSHAW", "TUKTUK"),
        CharacterCatalogEntry(
            id = "veh_scooter",
            displayName = "Street Scooter",
            scriptName = "SCOOTER",
            subtitle = "Zippy Red Scooter",
            category = CharacterCatalogCategory.PROFESSIONS,
            species = CharacterSpecies.HUMAN,
            presetType = CharacterPresetType.CUSTOM,
            primaryColorHex = "#E63946",
            secondaryColorHex = "#2A3142",
            accentColorHex = "#FFD166",
            skinOrBellyHex = "#D9E2EC",
            hairOrManeHex = "#1E222B",
            scale = 0.92f,
            defaultTtsPitch = 1.05f
        ) to listOf("SCOOTER", "SCOOTY", "BIKE", "MOTORBIKE"),
        CharacterCatalogEntry(
            id = "veh_police_car",
            displayName = "Police Patrol Car",
            scriptName = "POLICE_CAR",
            subtitle = "City Patrol Cruiser",
            category = CharacterCatalogCategory.PROFESSIONS,
            species = CharacterSpecies.HUMAN,
            presetType = CharacterPresetType.POLICE,
            primaryColorHex = "#F5F7FA",
            secondaryColorHex = "#1D3557",
            accentColorHex = "#E63946",
            skinOrBellyHex = "#38BDF8",
            hairOrManeHex = "#141822",
            scale = 1.28f,
            defaultTtsPitch = 0.80f
        ) to listOf("POLICE_CAR", "CAR", "TAXI", "VAN", "VEHICLE", "BUS")
    )

    val ALL_ENTRIES: List<CharacterRegistryEntry> by lazy {
        val catalogEntries = CharacterCatalog.ALL_ENTRIES.map { cat ->
            val rig = RigType.fromSpecies(cat.species)
            val baseAliases = buildSet {
                add(cat.id)
                add(cat.scriptName)
                add(cat.displayName)
                add(cat.displayName.replace(" ", "_"))
                EXTRA_ALIASES_BY_ID[cat.id]?.forEach { add(it) }
            }
            CharacterRegistryEntry(
                id = cat.id,
                displayName = cat.displayName,
                scriptName = cat.scriptName,
                rigType = rig,
                species = cat.species,
                aliases = baseAliases,
                catalogEntry = cat
            )
        }
        val vehicleEntries = VEHICLE_CATALOG_ENTRIES.map { (cat, aliases) ->
            val merged = buildSet {
                add(cat.id)
                add(cat.scriptName)
                add(cat.displayName)
                add(cat.displayName.replace(" ", "_"))
                aliases.forEach { add(it) }
            }
            CharacterRegistryEntry(
                id = cat.id,
                displayName = cat.displayName,
                scriptName = cat.scriptName,
                rigType = RigType.VEHICLE,
                species = CharacterSpecies.HUMAN,
                aliases = merged,
                catalogEntry = cat
            )
        }
        catalogEntries + vehicleEntries
    }

    private val lookupMap: Map<String, CharacterRegistryEntry> by lazy {
        buildMap {
            for (entry in ALL_ENTRIES) {
                put(normalizeKey(entry.id), entry)
                put(normalizeKey(entry.scriptName), entry)
                put(normalizeKey(entry.displayName), entry)
                for (alias in entry.aliases) {
                    putIfAbsent(normalizeKey(alias), entry)
                }
            }
        }
    }

    /**
     * All searchable token keys sorted longest-first for reliable stage-note detection
     * (e.g. matching "AUNTIE_PADMA" or "cheeku the monkey" before shorter tokens).
     */
    val ALL_SEARCH_KEYS_DESC: List<String> by lazy {
        lookupMap.keys
            .filter { it.length >= 3 }
            .sortedByDescending { it.length }
    }

    fun normalizeKey(raw: String): String {
        return raw.trim()
            .lowercase()
            .replace("-", "_")
            .replace(Regex("\\s+"), "_")
            .replace(Regex("[^\\p{L}\\p{M}\\p{N}_]"), "")
            .trim('_')
    }

    fun toCanonicalScriptName(raw: String): String {
        val cleaned = raw.trim()
            .replace("-", "_")
            .replace(Regex("\\s+"), "_")
            .replace(Regex("[^\\p{L}\\p{M}\\p{N}_]"), "")
            .trim('_')
        return cleaned.uppercase().ifBlank { "NPC" }
    }

    /**
     * Case-insensitive lookup by ID, scriptName, displayName, or alias across all 100+ characters.
     */
    fun lookup(query: String): CharacterRegistryEntry? {
        val key = normalizeKey(query)
        if (key.isEmpty()) return null
        lookupMap[key]?.let { return it }

        // Handle possessive or descriptive suffix like "cheeku_the_monkey" or "raju's"
        val stripped = key
            .removeSuffix("_the_monkey")
            .removeSuffix("_monkey")
            .removeSuffix("_dog")
            .removeSuffix("_cat")
            .removeSuffix("s")
        if (stripped != key && stripped.length >= 3) {
            lookupMap[stripped]?.let { return it }
        }
        // Check if query contains a known species/role token like "auntie_padma" -> "auntie"
        val parts = key.split('_').filter { it.length >= 3 }
        for (part in parts) {
            lookupMap[part]?.let { return it }
        }
        return null
    }

    /**
     * Checks whether a character profile already in the project matches [query]
     * by name, display alias, or registered aliases (so "MONKEY" binds to already-spawned "CHEEKU").
     */
    fun matchExisting(query: String, existing: List<CharacterProfile>): CharacterProfile? {
        val key = normalizeKey(query)
        if (key.isEmpty()) return null

        // 1. Exact name / alias match
        existing.firstOrNull { ch ->
            normalizeKey(ch.name) == key ||
                (ch.alias.isNotBlank() && normalizeKey(ch.alias) == key) ||
                ch.aliases.any { normalizeKey(it) == key }
        }?.let { return it }

        // 2. Registry-equivalent match (e.g., CHEEKU already spawned -> "monkey" resolves to CHEEKU!)
        val regEntry = lookup(query)
        if (regEntry != null) {
            existing.firstOrNull { ch ->
                val chReg = lookup(ch.name) ?: ch.aliases.firstNotNullOfOrNull { lookup(it) }
                chReg != null && chReg.id == regEntry.id &&
                    // Only merge generic species/role alias ("monkey" -> CHEEKU), not two distinct named heroes
                    (key == normalizeKey(regEntry.scriptName) ||
                        key == normalizeKey(regEntry.displayName) ||
                        normalizeKey(ch.name) in regEntry.aliases.map(::normalizeKey))
            }?.let { return it }
        }
        return null
    }

    /**
     * Resolves [rawName] against existing cast -> 100+ CharacterRegistry -> default Villager/NPC fallback.
     * Never silently drops an unknown character.
     */
    fun resolveOrCreateProfile(
        rawName: String,
        existingCast: List<CharacterProfile>,
        anchor: SpawnAnchor
    ): Pair<CharacterProfile, Boolean> {
        matchExisting(rawName, existingCast)?.let { return it to false }

        val canonicalName = toCanonicalScriptName(rawName)
        val entry = lookup(rawName)
        if (entry != null) {
            val profile = entry.toCharacterProfile(
                resolvedName = canonicalName,
                x = anchor.x,
                z = anchor.z,
                rotationY = anchor.rotationY,
                extraAliases = listOf(rawName.trim())
            )
            return profile to true
        }

        // Clean fallback to deterministic Villager/NPC preset
        return createFallbackVillagerProfile(
            rawName = rawName,
            canonicalName = canonicalName,
            anchor = anchor
        ) to true
    }

    fun createFallbackVillagerProfile(
        rawName: String,
        canonicalName: String = toCanonicalScriptName(rawName),
        anchor: SpawnAnchor = SpawnAnchor(0f, 0.5f, 0f)
    ): CharacterProfile {
        val hash = abs(canonicalName.hashCode())
        val shirtPalette = listOf("#D97736", "#2E9E7F", "#4C6EF5", "#C94A6A", "#7C5CFF", "#E09F3E", "#2A9D8F")
        val pantsPalette = listOf("#2B3445", "#3A312A", "#222E46", "#313B4D", "#26332E")
        val skinPalette = listOf("#E8B892", "#D89E72", "#C9926A", "#F0C5A2")
        val hairStyles = listOf(HairStyle.SHORT, HairStyle.BOB, HairStyle.SPIKY, HairStyle.CAP)
        val display = rawName.trim()
            .replace("_", " ")
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
            .joinToString(" ") { w -> w.lowercase().replaceFirstChar { it.uppercase() } }
            .ifBlank { canonicalName }

        return CharacterProfile(
            name = canonicalName,
            alias = display,
            presetType = CharacterPresetType.VILLAGER,
            species = CharacterSpecies.HUMAN,
            rigType = RigType.HUMANOID_R15,
            aliases = listOf(canonicalName, display, rawName.trim()).distinctBy { it.lowercase() },
            x = anchor.x,
            z = anchor.z,
            rotationY = anchor.rotationY,
            scale = 0.98f,
            skinColorHex = skinPalette[hash % skinPalette.size],
            hairColorHex = "#231F20",
            shirtColorHex = shirtPalette[hash % shirtPalette.size],
            pantsColorHex = pantsPalette[hash % pantsPalette.size],
            shoesColorHex = "#1B202C",
            accentColorHex = "#FFD166",
            hairStyle = hairStyles[hash % hairStyles.size],
            accessory = AccessoryType.NONE,
            eyeStyle = EyeStyle.LARGE_CARTOON,
            mouthStyle = MouthStyle.SMILE_BAR,
            voiceProfile = CharacterVoiceProfile(
                ttsPitch = 0.92f + (hash % 5) * 0.06f,
                ttsSpeechRate = 1.0f
            )
        )
    }

    /**
     * Generates distinct non-overlapping spawn anchors across the 3D stage for [count] active characters.
     * Guarantees >= 1.35m spacing and natural facing angles toward center.
     */
    fun computeSpawnAnchors(count: Int): List<SpawnAnchor> {
        if (count <= 0) return emptyList()
        return when (count) {
            1 -> listOf(SpawnAnchor(x = 0f, z = 0.45f, rotationY = 0f))
            2 -> listOf(
                SpawnAnchor(x = -1.35f, z = 0.45f, rotationY = 26f),
                SpawnAnchor(x = 1.35f, z = 0.45f, rotationY = -26f)
            )
            3 -> listOf(
                SpawnAnchor(x = -2.10f, z = 0.55f, rotationY = 30f),
                SpawnAnchor(x = 0.0f, z = 0.15f, rotationY = 0f),
                SpawnAnchor(x = 2.10f, z = 0.55f, rotationY = -30f)
            )
            else -> List(count) { idx ->
                val row = idx / 4
                val col = idx % 4
                val rowSize = minOf(4, count - row * 4)
                val spacing = 1.65f
                val x = (col - (rowSize - 1) * 0.5f) * spacing
                val z = 0.55f - row * 1.35f
                val rotY = when {
                    x < -0.3f -> 24f
                    x > 0.3f -> -24f
                    else -> 0f
                }
                SpawnAnchor(x = x, z = z, rotationY = rotY)
            }
        }
    }

    /**
     * Picks the next non-overlapping spawn anchor given already-occupied character positions.
     */
    fun nextNonOverlappingAnchor(existing: List<CharacterProfile>, preferredRig: RigType = RigType.HUMANOID_R15): SpawnAnchor {
        val candidates = if (preferredRig == RigType.MONKEY || preferredRig == RigType.QUADRUPED || preferredRig == RigType.BIRD) {
            listOf(
                SpawnAnchor(-2.45f, 0.75f, 45f),
                SpawnAnchor(2.45f, 0.75f, -45f),
                SpawnAnchor(-1.60f, -0.55f, 28f),
                SpawnAnchor(1.60f, -0.55f, -28f),
                SpawnAnchor(0f, -0.95f, 0f)
            )
        } else {
            listOf(
                SpawnAnchor(-1.35f, 0.45f, 26f),
                SpawnAnchor(1.35f, 0.45f, -26f),
                SpawnAnchor(0f, 0.10f, 0f),
                SpawnAnchor(-2.65f, 0.35f, 34f),
                SpawnAnchor(2.65f, 0.35f, -34f),
                SpawnAnchor(-1.80f, -0.95f, 22f),
                SpawnAnchor(1.80f, -0.95f, -22f)
            )
        }
        val minDistSq = 1.20f * 1.20f
        for (cand in candidates) {
            val overlaps = existing.any { ch ->
                val dx = ch.x - cand.x
                val dz = ch.z - cand.z
                dx * dx + dz * dz < minDistSq
            }
            if (!overlaps) return cand
        }
        val idx = existing.size
        val side = if (idx % 2 == 0) -1f else 1f
        val ring = (idx / 2) + 1
        return SpawnAnchor(
            x = side * (1.45f + ring * 0.95f),
            z = 0.45f - (ring - 1) * 0.85f,
            rotationY = if (side < 0f) 28f else -28f
        )
    }

    /**
     * Ensures every existing CharacterProfile carries its resolved rigType and aliases.
     */
    fun enrichExistingProfiles(profiles: List<CharacterProfile>): List<CharacterProfile> {
        return profiles.map { ch ->
            val reg = lookup(ch.name)
            val resolvedRig = if (ch.rigType == RigType.HUMANOID_R15 && ch.species != CharacterSpecies.HUMAN) {
                RigType.fromSpecies(ch.species)
            } else if (ch.rigType == RigType.HUMANOID_R15 && reg != null && reg.rigType != RigType.HUMANOID_R15) {
                reg.rigType
            } else {
                ch.rigType
            }
            val mergedAliases = if (ch.aliases.isEmpty() && reg != null) {
                (reg.aliases + ch.name + ch.alias).filter { it.isNotBlank() }.distinctBy { it.lowercase() }
            } else {
                ch.aliases
            }
            if (resolvedRig != ch.rigType || mergedAliases != ch.aliases) {
                ch.copy(rigType = resolvedRig, aliases = mergedAliases)
            } else {
                ch
            }
        }
    }
}
