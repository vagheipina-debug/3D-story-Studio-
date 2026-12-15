package com.example.data

import com.example.model.AccessoryType
import com.example.model.AnimationState
import com.example.model.CharacterMatchResult
import com.example.model.CharacterPresetType
import com.example.model.CharacterProfile
import com.example.model.CharacterSpecies
import com.example.model.CharacterVoiceProfile
import com.example.model.CharacterVoiceSource
import com.example.model.EyeStyle
import com.example.model.FacialExpression
import com.example.model.HairStyle
import com.example.model.MouthStyle
import com.example.model.ParsedCharacterCandidate
import com.example.model.RigType
import com.example.model.VoiceGender
import java.util.UUID
import kotlin.math.abs

/**
 * 100% offline parser & matcher for pasted character descriptions from external AI.
 * Scores descriptions against existing project actors and the 100+ built-in CharacterCatalog,
 * and builds a ready-to-edit custom CharacterProfile when no close match exists (or when requested).
 */
object CharacterTextMatcher {

    private val COLOR_HEX_MAP: List<Pair<String, String>> = listOf(
        "red" to "#D9435A",
        "crimson" to "#B83B5E",
        "maroon" to "#8B1E3F",
        "blue" to "#3C6EF2",
        "navy" to "#223B6B",
        "cobalt" to "#2563EB",
        "cyan" to "#00B8D9",
        "teal" to "#2A9D8F",
        "green" to "#2BB673",
        "emerald" to "#2E9E7F",
        "olive" to "#6B705C",
        "yellow" to "#F4C430",
        "gold" to "#E9B44C",
        "amber" to "#F08C3A",
        "orange" to "#F07F2B",
        "purple" to "#7B2CBF",
        "violet" to "#8A4FFF",
        "lavender" to "#9B78FF",
        "pink" to "#F472B6",
        "coral" to "#FF6B6B",
        "brown" to "#7F4F24",
        "tan" to "#C2A16B",
        "beige" to "#D8C9A9",
        "white" to "#EAEFF7",
        "silver" to "#9BA4B5",
        "gray" to "#64748B",
        "grey" to "#64748B",
        "black" to "#1E222E",
        "dark" to "#222530"
    )

    private val ROLE_SYNONYMS: Map<String, List<String>> = mapOf(
        "police" to listOf("cop", "officer", "inspector", "constable", "detective", "law", "uniform", "badge"),
        "doctor" to listOf("physician", "medic", "surgeon", "hospital", "coat"),
        "nurse" to listOf("medic", "care", "clinic", "hospital"),
        "teacher" to listOf("educator", "tutor", "school", "professor", "scholar", "mentor"),
        "scientist" to listOf("researcher", "lab", "inventor", "chemist", "nerdy", "glasses"),
        "chef" to listOf("cook", "kitchen", "baker", "restaurant", "pastry"),
        "student" to listOf("school", "college", "campus", "teen", "kid", "youth", "backpack"),
        "bandit" to listOf("thief", "robber", "burglar", "crook", "sneaky", "villain", "chor"),
        "boss" to listOf("mafia", "don", "leader", "crime", "villain", "rich", "strict", "manager"),
        "king" to listOf("royal", "ruler", "monarch", "crown", "palace"),
        "queen" to listOf("royal", "monarch", "crown", "palace"),
        "prince" to listOf("royal", "noble", "heir", "brave"),
        "princess" to listOf("royal", "heir", "gown", "pink"),
        "wizard" to listOf("mage", "magic", "spell", "sorcerer", "arcane"),
        "ninja" to listOf("stealth", "shadow", "assassin", "agile", "dark"),
        "knight" to listOf("armor", "sword", "guard", "warrior", "medieval"),
        "pirate" to listOf("captain", "sailor", "sea", "ship"),
        "robot" to listOf("droid", "android", "ai", "cyber", "metal", "bot", "tech"),
        "hacker" to listOf("cyber", "tech", "coder", "neon", "rebel"),
        "farmer" to listOf("village", "rural", "grower", "field", "countryside"),
        "shopkeeper" to listOf("vendor", "store", "market", "seller", "merchant", "halwai", "chaiwala"),
        "explorer" to listOf("adventurer", "hunter", "traveler", "treasure", "jungle"),
        "grandpa" to listOf("old", "elder", "grandfather", "wise", "dada", "nana", "senior"),
        "grandma" to listOf("old", "elder", "grandmother", "warm", "dadi", "nani", "senior"),
        "mom" to listOf("mother", "parent", "caring", "family", "maa", "mummy"),
        "dad" to listOf("father", "parent", "family", "papa"),
        "auntie" to listOf("aunt", "neighbor", "padma", "chachi", "mausi"),
        "uncle" to listOf("chacha", "mama", "relative", "funny"),
        "musician" to listOf("singer", "guitar", "artist", "indie", "music"),
        "reporter" to listOf("journalist", "news", "tv", "anchor", "press"),
        "lawyer" to listOf("advocate", "court", "suit", "legal"),
        "athlete" to listOf("sport", "runner", "player", "fitness", "fast", "strong"),
        "skater" to listOf("skateboard", "street", "cool", "cap"),
        "gamer" to listOf("esports", "gaming", "headset", "nerdy"),
        "prankster" to listOf("clown", "joker", "trickster", "funny", "comedy", "mischievous")
    )

    /**
     * Parses a single pasted character description block (key-value lines or prose sentence).
     */
    fun parseCharacterBlock(block: String, idPrefix: String = "char"): ParsedCharacterCandidate? {
        val cleanedLines = block.lines()
            .map { it.trim().removePrefix("-").removePrefix("*").removePrefix("•").trim() }
            .filter { it.isNotEmpty() }
        if (cleanedLines.isEmpty()) return null

        var name = ""
        var visual = ""
        var personality = ""
        var voice = ""
        val keywords = mutableListOf<String>()
        val extraText = mutableListOf<String>()

        for (line in cleanedLines) {
            val colonIdx = line.indexOf(':')
            if (colonIdx in 1..28) {
                val key = line.substring(0, colonIdx).trim().lowercase()
                    .replace(Regex("[*_`\\[\\]]"), "")
                val value = line.substring(colonIdx + 1).trim()
                when {
                    key in setOf("name", "character", "char", "actor", "role", "title") -> {
                        if (name.isBlank()) name = value
                        else extraText += value
                    }
                    key.contains("visual") || key.contains("style") || key.contains("look") ||
                        key.contains("appear") || key.contains("outfit") || key.contains("clothes") ||
                        key.contains("design") -> {
                        if (key.contains("voice")) {
                            voice = appendPhrase(voice, value)
                        } else {
                            visual = appendPhrase(visual, value)
                        }
                    }
                    key.contains("personal") || key.contains("trait") || key.contains("mood") ||
                        key.contains("vibe") || key.contains("bio") || key.contains("desc") -> {
                        personality = appendPhrase(personality, value)
                    }
                    key.contains("voice") || key.contains("tone") || key.contains("speech") ||
                        key.contains("accent") || key.contains("audio") || key.contains("pitch") -> {
                        voice = appendPhrase(voice, value)
                    }
                    key.contains("keyword") || key.contains("tag") || key.contains("species") ||
                        key.contains("type") -> {
                        keywords += value.split(Regex("[,;|/]+")).map { it.trim() }.filter { it.isNotEmpty() }
                    }
                    else -> {
                        // Support "Raju: Energetic boy in blue hoodie with backpack, cheerful voice"
                        if (name.isBlank() && !key.contains(' ') && value.length >= 4) {
                            name = line.substring(0, colonIdx).trim().replace(Regex("[*_`\\[\\]]"), "")
                            visual = appendPhrase(visual, value)
                        } else if (name.isBlank() && key.split(' ').size <= 3 && value.length >= 6) {
                            name = line.substring(0, colonIdx).trim().replace(Regex("[*_`\\[\\]]"), "")
                            visual = appendPhrase(visual, value)
                        } else {
                            extraText += line
                        }
                    }
                }
            } else {
                if (name.isBlank() && line.length in 2..32 && !line.contains('.')) {
                    name = line.removePrefix("#").trim().replace(Regex("[*_`]"), "")
                } else {
                    extraText += line
                }
            }
        }

        val combinedText = listOf(name, visual, personality, voice, keywords.joinToString(" "), extraText.joinToString(" "))
            .filter { it.isNotBlank() }
            .joinToString(" ")
        if (combinedText.isBlank()) return null

        if (name.isBlank()) {
            name = combinedText.split(Regex("\\s+")).take(2).joinToString(" ").ifBlank { "Custom Actor" }
        }
        // Strip parenthetical descriptors from name like "Cheeku (Mischievous Monkey)"
        val parenIdx = name.indexOf('(')
        if (parenIdx > 0) {
            val inner = name.substring(parenIdx + 1).substringBefore(')').trim()
            if (inner.isNotBlank()) keywords += inner.split(Regex("[,\\s]+")).filter { it.length >= 3 }
            name = name.substring(0, parenIdx).trim()
        }
        name = name.replace(Regex("[*_`\"]"), "").trim()

        val lowerAll = combinedText.lowercase()
        val speciesHint = detectSpecies(lowerAll)
        val genderHint = detectVoiceGender(voice.ifBlank { lowerAll })
        val colorHints = extractColorNames(visual.ifBlank { lowerAll })
        val hairHint = detectHairStyle(visual.ifBlank { lowerAll })
        val accessoryHint = detectAccessory(visual.ifBlank { lowerAll })
        val expressionHint = detectExpression(personality.ifBlank { lowerAll })

        val autoKeywords = buildSet {
            addAll(keywords.map { it.lowercase() })
            extractMeaningfulTokens(visual).forEach { add(it) }
            extractMeaningfulTokens(personality).forEach { add(it) }
            extractMeaningfulTokens(extraText.joinToString(" ")).forEach { add(it) }
        }.take(16)

        return ParsedCharacterCandidate(
            id = "${idPrefix}_${UUID.randomUUID().toString().take(8)}",
            rawName = name,
            visualStyle = visual.ifBlank { extraText.joinToString(", ").take(120) },
            personality = personality,
            voiceStyle = voice,
            keywords = autoKeywords,
            speciesHint = speciesHint,
            genderHint = genderHint,
            colorHints = colorHints,
            hairStyleHint = hairHint,
            accessoryHint = accessoryHint,
            expressionHint = expressionHint,
            rawText = block.trim()
        )
    }

    /**
     * Matches a parsed character description against existing project characters first,
     * then the built-in 100+ CharacterCatalog. Always includes a ready-to-use custom profile.
     */
    fun matchCandidate(
        candidate: ParsedCharacterCandidate,
        existingCharacters: List<CharacterProfile>,
        anchor: SpawnAnchor = SpawnAnchor(0f, 0.45f, 0f)
    ): CharacterMatchResult {
        val suggested = buildCustomProfileFromCandidate(candidate, anchor)
        val queryTokens = buildSet {
            extractMeaningfulTokens(candidate.rawName).forEach { add(it) }
            candidate.keywords.forEach { add(it.lowercase()) }
            extractMeaningfulTokens(candidate.visualStyle).forEach { add(it) }
            extractMeaningfulTokens(candidate.personality).forEach { add(it) }
            extractMeaningfulTokens(candidate.voiceStyle).forEach { add(it) }
            candidate.speciesHint?.let { add(it.name.lowercase()) }
        }

        // 1. Score existing project characters
        var bestExisting: CharacterProfile? = null
        var bestExistingScore = 0
        var bestExistingReasons = emptyList<String>()

        for (ch in existingCharacters) {
            val reasons = mutableListOf<String>()
            var score = 0
            val normCand = CharacterRegistry.normalizeKey(candidate.rawName)
            val normChar = CharacterRegistry.normalizeKey(ch.name)
            val normAlias = CharacterRegistry.normalizeKey(ch.alias)
            if (normCand == normChar || (normAlias.isNotEmpty() && normCand == normAlias) ||
                ch.aliases.any { CharacterRegistry.normalizeKey(it) == normCand }
            ) {
                score += 90
                reasons += "Exact name match"
            } else if (normCand.length >= 3 && (normChar.contains(normCand) || normCand.contains(normChar))) {
                score += 58
                reasons += "Similar name"
            }

            if (candidate.speciesHint != null && candidate.speciesHint == ch.species && candidate.speciesHint != CharacterSpecies.HUMAN) {
                score += 42
                reasons += "Same species (${ch.species.displayName})"
            }
            if (candidate.hairStyleHint != null && candidate.hairStyleHint == ch.hairStyle && ch.species == CharacterSpecies.HUMAN) {
                score += 10
                reasons += "Hair match"
            }
            if (candidate.accessoryHint != null && candidate.accessoryHint != AccessoryType.NONE && candidate.accessoryHint == ch.accessory) {
                score += 12
                reasons += "Accessory match"
            }
            if (score > bestExistingScore) {
                bestExistingScore = score
                bestExisting = ch
                bestExistingReasons = reasons
            }
        }

        if (bestExisting != null && bestExistingScore >= 60) {
            return CharacterMatchResult(
                candidate = candidate,
                existingMatch = bestExisting,
                catalogMatch = null,
                confidenceScore = bestExistingScore.coerceIn(0, 100),
                matchReasons = bestExistingReasons,
                suggestedCustomProfile = suggested
            )
        }

        // 2. Score built-in 100+ CharacterCatalog entries
        var bestCat: CharacterCatalogEntry? = null
        var bestCatScore = 0
        var bestCatReasons = emptyList<String>()

        for (entry in CharacterCatalog.ALL_ENTRIES) {
            var score = 0
            val reasons = mutableListOf<String>()
            val entryNameNorm = CharacterRegistry.normalizeKey(entry.displayName)
            val entryScriptNorm = CharacterRegistry.normalizeKey(entry.scriptName)
            val candNameNorm = CharacterRegistry.normalizeKey(candidate.rawName)

            if (candNameNorm == entryNameNorm || candNameNorm == entryScriptNorm) {
                score += 88
                reasons += "Direct library match"
            } else if (candNameNorm.length >= 3 && (entryNameNorm.contains(candNameNorm) || entryScriptNorm.contains(candNameNorm))) {
                score += 50
                reasons += "Name overlap"
            }

            // Species match (crucial for animals)
            if (candidate.speciesHint != null && candidate.speciesHint != CharacterSpecies.HUMAN) {
                if (entry.species == candidate.speciesHint) {
                    score += 65
                    reasons += "Species: ${entry.species.displayName}"
                } else if (entry.species.isAnimal) {
                    score -= 10
                }
            } else if (entry.species.isAnimal) {
                score -= 15
            }

            // Registry alias hit
            val regHit = CharacterRegistry.lookup(candidate.rawName)
            if (regHit != null && regHit.id == entry.id) {
                score += 55
                reasons += "Alias match"
            }

            // Keyword / role overlap
            val entryTokens = buildSet {
                extractMeaningfulTokens(entry.displayName).forEach { add(it) }
                extractMeaningfulTokens(entry.scriptName.replace("_", " ")).forEach { add(it) }
                extractMeaningfulTokens(entry.subtitle).forEach { add(it) }
                add(entry.presetType.name.lowercase())
                add(entry.category.displayName.lowercase())
                ROLE_SYNONYMS[entryScriptNorm]?.forEach { add(it) }
                ROLE_SYNONYMS[entryNameNorm]?.forEach { add(it) }
            }

            val overlap = queryTokens.intersect(entryTokens)
            if (overlap.isNotEmpty()) {
                val kwPoints = (overlap.size * 14).coerceAtMost(42)
                score += kwPoints
                reasons += "Matched: ${overlap.take(3).joinToString(", ")}"
            }

            // Visual attribute bonuses
            if (candidate.hairStyleHint != null && candidate.hairStyleHint == entry.hairStyle && !entry.species.isAnimal) {
                score += 10
                reasons += "${entry.hairStyle.displayName} hair"
            }
            if (candidate.accessoryHint != null && candidate.accessoryHint != AccessoryType.NONE && candidate.accessoryHint == entry.accessory) {
                score += 14
                reasons += "${entry.accessory.displayName}"
            }

            // Voice gender consistency
            val entryIsFemale = entry.presetType == CharacterPresetType.FEMALE || entry.defaultTtsPitch >= 1.18f
            val entryIsMale = entry.presetType == CharacterPresetType.MALE || entry.defaultTtsPitch <= 0.96f
            if (candidate.genderHint == VoiceGender.FEMALE && entryIsFemale) score += 8
            if (candidate.genderHint == VoiceGender.MALE && entryIsMale) score += 8

            if (score > bestCatScore) {
                bestCatScore = score
                bestCat = entry
                bestCatReasons = reasons
            }
        }

        // Prefer existing project match if it's close and beats catalog
        if (bestExisting != null && bestExistingScore >= bestCatScore && bestExistingScore >= 40) {
            return CharacterMatchResult(
                candidate = candidate,
                existingMatch = bestExisting,
                catalogMatch = null,
                confidenceScore = bestExistingScore.coerceIn(0, 100),
                matchReasons = bestExistingReasons,
                suggestedCustomProfile = suggested
            )
        }

        return CharacterMatchResult(
            candidate = candidate,
            existingMatch = if (bestExistingScore >= 40) bestExisting else null,
            catalogMatch = bestCat?.takeIf { bestCatScore >= 30 },
            confidenceScore = bestCatScore.coerceIn(0, 100),
            matchReasons = bestCatReasons.distinct().take(4),
            suggestedCustomProfile = suggested
        )
    }

    /**
     * Quickly builds a brand-new stylized CharacterProfile straight from a pasted AI description.
     */
    fun buildCustomProfileFromCandidate(
        candidate: ParsedCharacterCandidate,
        anchor: SpawnAnchor = SpawnAnchor(0f, 0.45f, 0f)
    ): CharacterProfile {
        val canonical = candidate.canonicalScriptName
        val hash = abs(canonical.hashCode())
        val lowerAll = listOf(candidate.rawName, candidate.visualStyle, candidate.personality, candidate.voiceStyle, candidate.keywords.joinToString(" "))
            .joinToString(" ")
            .lowercase()

        val species = candidate.speciesHint ?: CharacterSpecies.HUMAN
        val isAnimal = species.isAnimal
        val animalBase = if (isAnimal) CharacterCatalog.ALL_ENTRIES.firstOrNull { it.species == species } else null

        val primaryColor = candidate.colorHints.firstOrNull()?.let { colorNameToHex(it) }
            ?: animalBase?.primaryColorHex
            ?: listOf("#3C6EF2", "#D9435A", "#2BB673", "#F08C3A", "#9B78FF", "#00B8D9")[hash % 6]

        val secondaryColor = candidate.colorHints.getOrNull(1)?.let { colorNameToHex(it) }
            ?: animalBase?.secondaryColorHex
            ?: "#232B3D"

        val accentColor = candidate.colorHints.getOrNull(2)?.let { colorNameToHex(it) }
            ?: animalBase?.accentColorHex
            ?: "#FFD166"

        val voiceLower = candidate.voiceStyle.lowercase()
        val basePitch = when {
            voiceLower.contains("deep") || voiceLower.contains("bass") || voiceLower.contains("heavy") || voiceLower.contains("low") -> 0.80f
            voiceLower.contains("child") || voiceLower.contains("kid") || voiceLower.contains("high") || voiceLower.contains("squeak") -> 1.32f
            candidate.genderHint == VoiceGender.FEMALE -> 1.22f
            candidate.genderHint == VoiceGender.MALE -> 0.90f
            animalBase != null -> animalBase.defaultTtsPitch
            else -> 0.95f + (hash % 4) * 0.06f
        }.coerceIn(0.65f, 1.55f)

        val baseRate = when {
            voiceLower.contains("fast") || voiceLower.contains("energetic") || voiceLower.contains("hyper") || voiceLower.contains("excited") -> 1.12f
            voiceLower.contains("slow") || voiceLower.contains("calm") || voiceLower.contains("wise") || voiceLower.contains("elder") -> 0.88f
            else -> 1.0f
        }

        val scale = when {
            lowerAll.contains("giant") || lowerAll.contains("huge") || lowerAll.contains("tall") -> 1.14f
            lowerAll.contains("kid") || lowerAll.contains("child") || lowerAll.contains("small") || lowerAll.contains("tiny") -> 0.82f
            animalBase != null -> animalBase.scale
            else -> 1.0f
        }

        val torsoWidth = when {
            lowerAll.contains("strong") || lowerAll.contains("muscular") || lowerAll.contains("heavy") || lowerAll.contains("big") -> 1.15f
            lowerAll.contains("slim") || lowerAll.contains("thin") || lowerAll.contains("slender") -> 0.90f
            else -> 1.0f
        }

        val defaultAnim = when {
            lowerAll.contains("energetic") || lowerAll.contains("excited") || lowerAll.contains("cheerful") -> AnimationState.HAPPY
            lowerAll.contains("angry") || lowerAll.contains("grumpy") || lowerAll.contains("fierce") -> AnimationState.ANGRY
            lowerAll.contains("wise") || lowerAll.contains("smart") || lowerAll.contains("curious") -> AnimationState.THINKING
            lowerAll.contains("proud") || lowerAll.contains("boss") || lowerAll.contains("hero") -> AnimationState.CONFIDENT
            else -> AnimationState.IDLE
        }

        val presetType = when {
            isAnimal -> CharacterPresetType.ANIMAL
            lowerAll.contains("police") || lowerAll.contains("officer") || lowerAll.contains("cop") -> CharacterPresetType.POLICE
            lowerAll.contains("student") || lowerAll.contains("school") || lowerAll.contains("college") || lowerAll.contains("kid") -> CharacterPresetType.STUDENT
            lowerAll.contains("boss") || lowerAll.contains("doctor") || lowerAll.contains("lawyer") || lowerAll.contains("business") -> CharacterPresetType.BUSINESS
            lowerAll.contains("villager") || lowerAll.contains("farmer") -> CharacterPresetType.VILLAGER
            candidate.genderHint == VoiceGender.FEMALE -> CharacterPresetType.FEMALE
            candidate.genderHint == VoiceGender.MALE -> CharacterPresetType.MALE
            else -> CharacterPresetType.CUSTOM
        }

        val hairStyle = candidate.hairStyleHint ?: when {
            candidate.genderHint == VoiceGender.FEMALE -> HairStyle.BOB
            lowerAll.contains("police") -> HairStyle.HELMET
            lowerAll.contains("elder") || lowerAll.contains("bald") -> HairStyle.BALD
            else -> HairStyle.SHORT
        }

        val accessory = candidate.accessoryHint ?: when {
            lowerAll.contains("police") -> AccessoryType.BADGE
            lowerAll.contains("nerd") || lowerAll.contains("professor") || lowerAll.contains("scientist") -> AccessoryType.GLASSES
            lowerAll.contains("explorer") || lowerAll.contains("student") -> AccessoryType.BACKPACK
            else -> AccessoryType.NONE
        }

        val skinHex = animalBase?.skinOrBellyHex
            ?: listOf("#E8B892", "#D89E72", "#C9926A", "#F0C5A2")[hash % 4]

        val hairHex = when {
            lowerAll.contains("blonde") || lowerAll.contains("golden hair") -> "#C99A4E"
            lowerAll.contains("white hair") || lowerAll.contains("grey hair") || lowerAll.contains("silver hair") -> "#D9D9E0"
            lowerAll.contains("brown hair") -> "#593822"
            lowerAll.contains("red hair") -> "#9E3B2E"
            else -> animalBase?.hairOrManeHex ?: "#231F20"
        }

        val display = candidate.rawName.trim()
            .replace("_", " ")
            .ifBlank { canonical }

        return CharacterProfile(
            name = canonical,
            alias = display,
            presetType = presetType,
            species = species,
            rigType = RigType.fromSpecies(species),
            aliases = (listOf(canonical, display, candidate.rawName.trim()) + candidate.keywords.take(5))
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinctBy { it.lowercase() },
            x = anchor.x,
            z = anchor.z,
            rotationY = anchor.rotationY,
            scale = scale,
            torsoWidth = torsoWidth,
            skinColorHex = skinHex,
            hairColorHex = hairHex,
            shirtColorHex = primaryColor,
            pantsColorHex = secondaryColor,
            accentColorHex = accentColor,
            accessoryColorHex = accentColor,
            hairStyle = hairStyle,
            accessory = accessory,
            eyeStyle = EyeStyle.LARGE_CARTOON,
            mouthStyle = MouthStyle.SMILE_BAR,
            defaultAnimation = defaultAnim,
            expression = candidate.expressionHint ?: FacialExpression.NEUTRAL,
            voiceProfile = CharacterVoiceProfile(
                source = CharacterVoiceSource.TTS_OFFLINE,
                voiceGender = candidate.genderHint,
                ttsPitch = basePitch,
                ttsSpeechRate = baseRate
            )
        )
    }

    private fun detectSpecies(lower: String): CharacterSpecies? {
        for (species in CharacterSpecies.entries) {
            if (species == CharacterSpecies.HUMAN) continue
            val token = species.displayName.lowercase()
            if (Regex("""\b${Regex.escape(token)}\b""").containsMatchIn(lower)) {
                return species
            }
        }
        return when {
            lower.contains("puppy") || lower.contains("pup") -> CharacterSpecies.DOG
            lower.contains("kitty") || lower.contains("kitten") -> CharacterSpecies.CAT
            lower.contains("bunny") -> CharacterSpecies.RABBIT
            lower.contains("bandar") -> CharacterSpecies.MONKEY
            lower.contains("tortoise") -> CharacterSpecies.TURTLE
            lower.contains("rooster") || lower.contains("hen") -> CharacterSpecies.CHICKEN
            else -> null
        }
    }

    private fun detectVoiceGender(lower: String): VoiceGender {
        return when {
            Regex("""\b(female|woman|girl|lady|mother|mom|sister|aunt|auntie|queen|princess|swara|she|her)\b""").containsMatchIn(lower) ->
                VoiceGender.FEMALE
            Regex("""\b(male|man|boy|guy|father|dad|brother|uncle|king|prince|madhur|he|his|deep voice|baritone)\b""").containsMatchIn(lower) ->
                VoiceGender.MALE
            else -> VoiceGender.AUTO
        }
    }

    private fun extractColorNames(lower: String): List<String> {
        val hits = mutableListOf<Pair<Int, String>>()
        for ((name, _) in COLOR_HEX_MAP) {
            val match = Regex("""\b${Regex.escape(name)}\b""").find(lower)
            if (match != null) {
                hits += match.range.first to name
            }
        }
        return hits.sortedBy { it.first }.map { it.second }.distinct().take(4)
    }

    private fun colorNameToHex(name: String): String {
        return COLOR_HEX_MAP.firstOrNull { it.first == name.lowercase() }?.second ?: "#3C6EF2"
    }

    private fun detectHairStyle(lower: String): HairStyle? = when {
        lower.contains("spiky") || lower.contains("spike") || lower.contains("messy hair") -> HairStyle.SPIKY
        lower.contains("long hair") || lower.contains("ponytail") -> HairStyle.LONG
        lower.contains("bob") -> HairStyle.BOB
        lower.contains("police cap") || lower.contains("helmet") -> HairStyle.HELMET
        lower.contains("cap") || lower.contains("beanie") -> HairStyle.CAP
        lower.contains("bald") || lower.contains("no hair") -> HairStyle.BALD
        lower.contains("short hair") -> HairStyle.SHORT
        else -> null
    }

    private fun detectAccessory(lower: String): AccessoryType? = when {
        lower.contains("sunglasses") || lower.contains("shades") -> AccessoryType.SUNGLASSES
        lower.contains("glasses") || lower.contains("spectacles") -> AccessoryType.GLASSES
        lower.contains("crown") -> AccessoryType.CROWN
        lower.contains("badge") -> AccessoryType.BADGE
        lower.contains("backpack") || lower.contains("bag") -> AccessoryType.BACKPACK
        lower.contains("tie") || lower.contains("suit") -> AccessoryType.TIE
        lower.contains("hat") || lower.contains("fedora") -> AccessoryType.HAT
        else -> null
    }

    private fun detectExpression(lower: String): FacialExpression? = when {
        lower.contains("cheerful") || lower.contains("happy") || lower.contains("friendly") || lower.contains("joy") -> FacialExpression.HAPPY
        lower.contains("angry") || lower.contains("grumpy") || lower.contains("strict") || lower.contains("fierce") -> FacialExpression.ANGRY
        lower.contains("sad") || lower.contains("shy") || lower.contains("lonely") -> FacialExpression.SAD
        lower.contains("confident") || lower.contains("bold") || lower.contains("brave") || lower.contains("proud") -> FacialExpression.CONFIDENT
        lower.contains("curious") || lower.contains("smart") || lower.contains("wise") || lower.contains("thinking") -> FacialExpression.CONFUSED
        lower.contains("shocked") || lower.contains("surprised") || lower.contains("nervous") -> FacialExpression.SHOCKED
        else -> null
    }

    private fun extractMeaningfulTokens(text: String): List<String> {
        val stopWords = setOf(
            "the", "and", "with", "for", "from", "that", "this", "who", "has", "have",
            "wearing", "wears", "looks", "like", "very", "into", "style", "voice", "kind",
            "character", "actor", "man", "woman", "boy", "girl", "his", "her", "their"
        )
        return text.lowercase()
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length >= 3 && it !in stopWords }
            .distinct()
    }

    private fun appendPhrase(base: String, addition: String): String {
        val trimmed = addition.trim()
        if (trimmed.isEmpty()) return base
        return if (base.isBlank()) trimmed else "$base, $trimmed"
    }
}
